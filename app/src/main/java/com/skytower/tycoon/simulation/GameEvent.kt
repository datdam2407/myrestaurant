package com.skytower.tycoon.simulation

/** One-shot events produced by the simulation and consumed by the renderer (particles) / UI (toasts). */
sealed class GameEvent {
    data class IncomePopup(val floorIndex: Int, val slotIndex: Int, val amount: Double) : GameEvent()
    data class RoomCompleted(val roomId: Long, val floorIndex: Int, val slotIndex: Int, val upgraded: Boolean) : GameEvent()
    data class QuestRewarded(val coins: Int, val gems: Int, val xp: Int) : GameEvent()
    data class LevelUp(val newLevel: Int, val bonusGems: Int) : GameEvent()
    data class Spent(val floorIndex: Int, val slotIndex: Int, val amount: Double) : GameEvent()
}

/** XP / player level rules. */
object Progression {
    const val GEMS_PER_LEVEL_UP = 2

    fun xpForNextLevel(config: GameConfig, level: Int): Long {
        val e = config.economy
        return Math.round(e.xpBasePerLevel * Math.pow(e.xpLevelMultiplier, (level - 1).toDouble()))
    }

    /** Adds XP (xp is stored as progress inside the current level) and returns level-up events. */
    fun addXp(config: GameConfig, world: WorldState, amount: Long): List<GameEvent.LevelUp> {
        if (amount <= 0) return emptyList()
        val events = mutableListOf<GameEvent.LevelUp>()
        world.xp += amount
        while (world.xp >= xpForNextLevel(config, world.level)) {
            world.xp -= xpForNextLevel(config, world.level)
            world.level += 1
            world.gems += GEMS_PER_LEVEL_UP
            events += GameEvent.LevelUp(world.level, GEMS_PER_LEVEL_UP)
        }
        return events
    }
}

/** Spatial queries about the tower shared by quests, citizens and the renderer. */
object TowerQueries {
    const val ELEVATOR_ID = "elevator_shaft"

    private fun isWorkingElevator(room: Room?): Boolean =
        room != null && room.typeId == ELEVATOR_ID && room.isOperational

    /** Tallest contiguous vertical run of finished elevator shafts in a single slot column. */
    fun maxElevatorHeight(world: WorldState): Int {
        var best = 0
        val slots = world.floors.firstOrNull()?.slots?.size ?: 0
        for (s in 0 until slots) {
            var run = 0
            for (f in world.floors) { // floors are sorted bottom-up and contiguous
                if (isWorkingElevator(f.slots[s])) {
                    run++; if (run > best) best = run
                } else run = 0
            }
        }
        return best
    }

    /** Slot of a powered elevator column connecting both floors, or -1 if citizens must use stairs. */
    fun elevatorSlotConnecting(world: WorldState, fromFloor: Int, toFloor: Int): Int {
        val lo = minOf(fromFloor, toFloor)
        val hi = maxOf(fromFloor, toFloor)
        val slots = world.floors.firstOrNull()?.slots?.size ?: 0
        for (s in 0 until slots) {
            var ok = true
            for (fi in lo..hi) {
                val room = world.roomAt(fi, s)
                if (room == null || room.typeId != ELEVATOR_ID || room.status != RoomStatus.ACTIVE) { ok = false; break }
            }
            if (ok) return s
        }
        return -1
    }
}
