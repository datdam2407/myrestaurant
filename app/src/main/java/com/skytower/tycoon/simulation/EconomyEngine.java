package com.skytower.tycoon.simulation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure resource/economy math for the tower. Written in Java on purpose (hot path, no allocations
 * besides one sorted list per recompute) and free of Android dependencies so it is unit-testable.
 *
 * Balancing formulas (see README):
 *  income(level)       = base_income_per_min * upgrade_income_multiplier^(level-1)
 *  upgradeCost(level)  = build_cost * upgrade_cost_multiplier^level          (cost to go level -> level+1)
 *  upgradeTime(level)  = build_time_sec * upgrade_time_multiplier^level
 *  supplyOutput(level) = floor(delta * upgrade_income_multiplier^(level-1))  (generators / pumps)
 *  floorCost(n)        = floor_base_cost * floor_cost_multiplier^(floorsAbove - starting_floors_above)
 *  offline             = incomePerSec * min(elapsed, offline_max_hours) * offline_earnings_rate
 *
 * Callers must hold {@code world.getLock()}.
 */
public final class EconomyEngine {

    /** Notified every {@code income_popup_interval_sec} per room with the coins it produced. */
    public interface IncomeListener {
        void onIncome(Room room, double amount);
    }

    private final GameConfig config;
    private final WorldState world;
    private final EconomyConstants constants;

    public EconomyEngine(GameConfig config, WorldState world) {
        this.config = config;
        this.world = world;
        this.constants = config.getEconomy();
    }

    // ------------------------------------------------------------------ formulas

    public static double levelMultiplier(double multiplier, int level) {
        return Math.pow(multiplier, Math.max(0, level - 1));
    }

    public double incomePerMinute(RoomType type, int level) {
        return type.getBaseIncomePerMin() * levelMultiplier(type.getUpgradeIncomeMultiplier(), level);
    }

    public double incomePerMinute(Room room) {
        return incomePerMinute(config.roomType(room.getTypeId()), room.getLevel());
    }

    public int supplyOutput(int baseDelta, RoomType type, int level) {
        return (int) Math.floor(baseDelta * levelMultiplier(type.getUpgradeIncomeMultiplier(), level) + 1e-9);
    }

    public double upgradeCost(RoomType type, int currentLevel) {
        return Math.round(type.getBuildCost() * Math.pow(type.getUpgradeCostMultiplier(), currentLevel));
    }

    public double upgradeTimeSec(RoomType type, int currentLevel) {
        return type.getBuildTimeSec() * Math.pow(constants.getUpgradeTimeMultiplier(), currentLevel);
    }

    public double nextFloorCost() {
        int extra = Math.max(0, world.getFloorsAbove() - constants.getStartingFloorsAbove());
        return Math.round(constants.getFloorBaseCost() * Math.pow(constants.getFloorCostMultiplier(), extra));
    }

    public double nextBasementCost() {
        int extra = Math.max(0, world.getBasements() - constants.getStartingBasements());
        return Math.round(constants.getBasementBaseCost() * Math.pow(constants.getBasementCostMultiplier(), extra));
    }

    // ------------------------------------------------------------------ resources

    /**
     * Recomputes population, builders, power and water, then assigns ACTIVE / NO_POWER / NO_WATER.
     * Allocation is oldest-first (by buildOrder): when supply is short, the NEWEST consumers are the
     * ones switched off. A water pump only produces water while it is itself powered.
     */
    public void recomputeResources() {
        List<Room> rooms = new ArrayList<>(world.allRooms());
        rooms.sort(Comparator.comparingLong(Room::getBuildOrder));

        int population = 0;
        int maxBuilders = constants.getStartingBuilders();
        int busyBuilders = 0;
        int totalPower = constants.getStartingBasePower();
        int powerDemand = 0;

        for (Room r : rooms) {
            if (r.isBusy()) busyBuilders++;
            if (r.isConstructing()) continue;
            RoomType t = config.roomType(r.getTypeId());
            population += t.getPopulationDelta();
            maxBuilders += t.getBuilderDelta() * r.getLevel();
            if (t.getPowerDelta() > 0) totalPower += supplyOutput(t.getPowerDelta(), t, r.getLevel());
            else powerDemand += -t.getPowerDelta();
        }

        // Pass 2: power allocation, oldest first.
        boolean[] powered = new boolean[rooms.size()];
        int powerLeft = totalPower;
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            if (r.isConstructing()) continue;
            int need = Math.max(0, -config.roomType(r.getTypeId()).getPowerDelta());
            if (need <= powerLeft) {
                powerLeft -= need;
                powered[i] = true;
            }
        }

        // Pass 3: water supply comes only from powered producers.
        int totalWater = constants.getStartingBaseWater();
        int waterDemand = 0;
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            if (r.isConstructing()) continue;
            RoomType t = config.roomType(r.getTypeId());
            if (t.getWaterDelta() > 0) {
                if (powered[i]) totalWater += supplyOutput(t.getWaterDelta(), t, r.getLevel());
            } else {
                waterDemand += -t.getWaterDelta();
            }
        }

        // Pass 4: water allocation among powered rooms, oldest first, and final status.
        int waterLeft = totalWater;
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            if (r.isConstructing()) continue;
            if (!powered[i]) {
                r.setStatus(RoomStatus.NO_POWER);
                continue;
            }
            int need = Math.max(0, -config.roomType(r.getTypeId()).getWaterDelta());
            if (need <= waterLeft) {
                waterLeft -= need;
                r.setStatus(RoomStatus.ACTIVE);
            } else {
                r.setStatus(RoomStatus.NO_WATER);
            }
        }

        world.setPopulation(population);
        world.setMaxBuilders(maxBuilders);
        world.setBusyBuilders(busyBuilders);
        world.setTotalPower(totalPower);
        world.setUsedPower(powerDemand);
        world.setTotalWater(totalWater);
        world.setUsedWater(waterDemand);
    }

    // ------------------------------------------------------------------ income

    public double totalIncomePerSecond() {
        double total = 0;
        for (Room r : world.allRooms()) {
            if (r.getStatus() == RoomStatus.ACTIVE) total += incomePerMinute(r) / 60.0;
        }
        return total;
    }

    /** Adds income for {@code dtSec} seconds (called once per second). Returns coins added. */
    public double tick(double dtSec, IncomeListener listener) {
        double interval = constants.getIncomePopupIntervalSec();
        double total = 0;
        for (Room r : world.allRooms()) {
            if (r.getStatus() != RoomStatus.ACTIVE) continue;
            double perSec = incomePerMinute(r) / 60.0;
            if (perSec <= 0) continue;
            double earned = perSec * dtSec;
            total += earned;
            r.setLifetimeEarned(r.getLifetimeEarned() + earned);
            r.setPendingPopupIncome(r.getPendingPopupIncome() + earned);
            r.setPopupTimer(r.getPopupTimer() + dtSec);
            if (r.getPopupTimer() >= interval) {
                r.setPopupTimer(r.getPopupTimer() - interval);
                if (listener != null && r.getPendingPopupIncome() >= 1) {
                    listener.onIncome(r, r.getPendingPopupIncome());
                }
                r.setPendingPopupIncome(0);
            }
        }
        world.setCoins(world.getCoins() + total);
        world.setTotalCoinsEarned(world.getTotalCoinsEarned() + total);
        return total;
    }

    /** Coins earned while the app was closed, using the current wall clock. Does not mutate state. */
    public double calculateOfflineEarnings(long lastSavedTimestamp) {
        return calculateOfflineEarnings(lastSavedTimestamp, System.currentTimeMillis());
    }

    public double calculateOfflineEarnings(long lastSavedTimestamp, long now) {
        long elapsedMs = now - lastSavedTimestamp;
        if (lastSavedTimestamp <= 0 || elapsedMs <= 0) return 0;
        double seconds = Math.min(elapsedMs / 1000.0, constants.getOfflineMaxHours() * 3600.0);
        return Math.floor(totalIncomePerSecond() * seconds * constants.getOfflineEarningsRate());
    }
}
