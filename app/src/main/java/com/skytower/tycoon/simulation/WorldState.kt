package com.skytower.tycoon.simulation

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * Operational state of a room.
 * UNDER_CONSTRUCTION = first build in progress (no income, no consumption).
 * Upgrades are tracked separately via [Room.isUpgrading] so the room keeps working meanwhile.
 */
@Serializable
enum class RoomStatus { UNDER_CONSTRUCTION, ACTIVE, NO_POWER, NO_WATER }

@Serializable
class Room(
    val id: Long,
    val typeId: String,
    val floorIndex: Int,
    val slotIndex: Int,
    /** Monotonic build order. Higher = newer; newest rooms lose power/water first. */
    val buildOrder: Long,
    var level: Int = 1,
    var status: RoomStatus = RoomStatus.UNDER_CONSTRUCTION,
    var isUpgrading: Boolean = false,
    /** Wall-clock millis; absolute timestamps make construction progress while the app is closed. */
    var constructionStartedAt: Long = 0L,
    var constructionEndsAt: Long = 0L,
    var lifetimeEarned: Double = 0.0,
) {
    /** Income accumulated since the last floating "+N" popup (visual only). */
    @Transient var pendingPopupIncome: Double = 0.0
    @Transient var popupTimer: Double = (id % 5).toDouble()

    val isConstructing: Boolean get() = status == RoomStatus.UNDER_CONSTRUCTION
    val isBusy: Boolean get() = isConstructing || isUpgrading
    val isOperational: Boolean get() = !isConstructing
}

@Serializable
class Floor(
    /** Negative = basement (-1 is B1), 0 = F1 (ground), 1 = F2 ... */
    val index: Int,
    val slots: MutableList<Room?>,
) {
    val label: String get() = if (index < 0) "B${-index}" else "F${index + 1}"
    val isBasement: Boolean get() = index < 0
}

/**
 * The entire mutable game state. All reads/writes from the simulation tick, UI actions and the
 * render thread must be wrapped in `synchronized(world.lock)`.
 * Derived stats (population, power, water, builders) are recomputed by [EconomyEngine.recomputeResources].
 */
@Serializable
class WorldState(
    var coins: Double,
    var gems: Int,
    var xp: Long = 0,
    var level: Int = 1,
    var population: Int = 0,
    var totalPower: Int = 0,
    var usedPower: Int = 0,
    var totalWater: Int = 0,
    var usedWater: Int = 0,
    var maxBuilders: Int = 1,
    var busyBuilders: Int = 0,
    /** Sorted bottom-up by [Floor.index]. */
    val floors: MutableList<Floor> = mutableListOf(),
    var nextRoomId: Long = 1,
    var questIndex: Int = 0,
    var lastSavedAt: Long = 0L,
    var totalCoinsEarned: Double = 0.0,
) {
    @Transient val lock = Any()

    val floorsAbove: Int get() = floors.count { it.index >= 0 }
    val basements: Int get() = floors.count { it.index < 0 }
    val topFloorIndex: Int get() = floors.maxOf { it.index }
    val bottomFloorIndex: Int get() = floors.minOf { it.index }

    fun floor(index: Int): Floor? = floors.firstOrNull { it.index == index }

    fun roomAt(floorIndex: Int, slotIndex: Int): Room? =
        floor(floorIndex)?.slots?.getOrNull(slotIndex)

    fun allRooms(): List<Room> = floors.flatMap { f -> f.slots.filterNotNull() }

    fun findRoom(id: Long): Room? = allRooms().firstOrNull { it.id == id }

    fun addFloor(index: Int, slotsPerFloor: Int) {
        if (floor(index) != null) return
        floors.add(Floor(index, MutableList(slotsPerFloor) { null }))
        floors.sortBy { it.index }
    }

    companion object {
        fun newGame(config: GameConfig, now: Long): WorldState {
            val e = config.economy
            val w = WorldState(
                coins = e.startingCoins,
                gems = e.startingGems,
                maxBuilders = e.startingBuilders,
                totalPower = e.startingBasePower,
                totalWater = e.startingBaseWater,
                lastSavedAt = now,
            )
            for (b in 1..e.startingBasements) w.addFloor(-b, e.slotsPerFloor)
            for (f in 0 until e.startingFloorsAbove) w.addFloor(f, e.slotsPerFloor)
            return w
        }
    }
}
