package com.skytower.tycoon.simulation

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToLong

sealed class BuildResult {
    data class Success(val room: Room?) : BuildResult()
    data object NotEnoughCoins : BuildResult()
    data object NotEnoughGems : BuildResult()
    data object NoFreeBuilder : BuildResult()
    data object SlotOccupied : BuildResult()
    data object InvalidSlot : BuildResult()
    data object Locked : BuildResult()
    data object MaxLevel : BuildResult()
    data object Busy : BuildResult()
    data object MaxFloors : BuildResult()

    val ok: Boolean get() = this is Success
}

/**
 * Handles construction, upgrades, gem speed-ups, demolition and tower expansion.
 * Timers are absolute wall-clock timestamps, so constructions finish even while the app is closed.
 * Callers must hold `world.lock`.
 */
class BuilderManager(
    private val config: GameConfig,
    private val world: WorldState,
    private val economy: EconomyEngine,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val e get() = config.economy

    val freeBuilders: Int get() = world.maxBuilders - world.busyBuilders

    fun canPlace(typeId: String, floorIndex: Int, slotIndex: Int): Boolean {
        val type = config.roomTypeOrNull(typeId) ?: return false
        val floor = world.floor(floorIndex) ?: return false
        if (slotIndex !in floor.slots.indices || floor.slots[slotIndex] != null) return false
        return type.allowedOn(floorIndex)
    }

    fun startBuild(typeId: String, floorIndex: Int, slotIndex: Int): BuildResult {
        val type = config.roomTypeOrNull(typeId) ?: return BuildResult.InvalidSlot
        val floor = world.floor(floorIndex) ?: return BuildResult.InvalidSlot
        if (slotIndex !in floor.slots.indices) return BuildResult.InvalidSlot
        if (floor.slots[slotIndex] != null) return BuildResult.SlotOccupied
        if (!type.allowedOn(floorIndex)) return BuildResult.InvalidSlot
        if (world.level < type.unlockLevel) return BuildResult.Locked
        if (world.coins < type.buildCost) return BuildResult.NotEnoughCoins
        if (world.busyBuilders >= world.maxBuilders) return BuildResult.NoFreeBuilder

        val now = clock()
        val room = Room(
            id = world.nextRoomId++,
            typeId = typeId,
            floorIndex = floorIndex,
            slotIndex = slotIndex,
            buildOrder = world.nextRoomId,
            status = RoomStatus.UNDER_CONSTRUCTION,
            constructionStartedAt = now,
            constructionEndsAt = now + (type.buildTimeSec * 1000).roundToLong(),
        )
        world.coins -= type.buildCost
        floor.slots[slotIndex] = room
        economy.recomputeResources()
        return BuildResult.Success(room)
    }

    fun startUpgrade(roomId: Long): BuildResult {
        val room = world.findRoom(roomId) ?: return BuildResult.InvalidSlot
        val type = config.roomType(room.typeId)
        if (room.isBusy) return BuildResult.Busy
        if (room.level >= type.maxLevel) return BuildResult.MaxLevel
        val cost = economy.upgradeCost(type, room.level)
        if (world.coins < cost) return BuildResult.NotEnoughCoins
        if (world.busyBuilders >= world.maxBuilders) return BuildResult.NoFreeBuilder

        val now = clock()
        world.coins -= cost
        room.isUpgrading = true
        room.constructionStartedAt = now
        room.constructionEndsAt = now + (economy.upgradeTimeSec(type, room.level) * 1000).roundToLong()
        economy.recomputeResources()
        return BuildResult.Success(room)
    }

    fun remainingSec(room: Room, now: Long = clock()): Double =
        if (!room.isBusy) 0.0 else max(0.0, (room.constructionEndsAt - now) / 1000.0)

    fun totalSec(room: Room): Double =
        max(0.001, (room.constructionEndsAt - room.constructionStartedAt) / 1000.0)

    /** Gem cost to finish instantly: 1 gem per `gem_speedup_seconds_per_gem` (rounded up, min 1). */
    fun speedUpCost(roomId: Long): Int {
        val room = world.findRoom(roomId) ?: return 0
        if (!room.isBusy) return 0
        return max(1, ceil(remainingSec(room) / e.gemSpeedupSecondsPerGem).toInt())
    }

    fun speedUpWithGems(roomId: Long): BuildResult {
        val room = world.findRoom(roomId) ?: return BuildResult.InvalidSlot
        if (!room.isBusy) return BuildResult.Busy
        val cost = speedUpCost(roomId)
        if (world.gems < cost) return BuildResult.NotEnoughGems
        world.gems -= cost
        room.constructionEndsAt = clock()
        return BuildResult.Success(room)
    }

    /** Removes a room. Cancelling a first build refunds 100%, demolishing refunds `demolish_refund_rate`. */
    fun demolish(roomId: Long): Double {
        val room = world.findRoom(roomId) ?: return 0.0
        val type = config.roomType(room.typeId)
        val refund = if (room.isConstructing) type.buildCost else type.buildCost * e.demolishRefundRate
        world.floor(room.floorIndex)?.slots?.set(room.slotIndex, null)
        world.coins += refund
        economy.recomputeResources()
        return refund
    }

    fun buildFloor(): BuildResult {
        if (world.floorsAbove >= e.maxFloorsAbove) return BuildResult.MaxFloors
        val cost = economy.nextFloorCost()
        if (world.coins < cost) return BuildResult.NotEnoughCoins
        world.coins -= cost
        world.addFloor(world.topFloorIndex + 1, e.slotsPerFloor)
        return BuildResult.Success(null)
    }

    fun digBasement(): BuildResult {
        if (world.basements >= e.maxBasements) return BuildResult.MaxFloors
        val cost = economy.nextBasementCost()
        if (world.coins < cost) return BuildResult.NotEnoughCoins
        world.coins -= cost
        world.addFloor(world.bottomFloorIndex - 1, e.slotsPerFloor)
        return BuildResult.Success(null)
    }

    /** Finishes every construction whose timer elapsed. Returns completion events. */
    fun update(now: Long = clock()): List<GameEvent.RoomCompleted> {
        val done = mutableListOf<GameEvent.RoomCompleted>()
        for (room in world.allRooms()) {
            if (!room.isBusy || now < room.constructionEndsAt) continue
            val upgraded = room.isUpgrading
            if (upgraded) {
                room.isUpgrading = false
                room.level += 1
            } else {
                room.status = RoomStatus.ACTIVE // real status assigned by recomputeResources()
            }
            done += GameEvent.RoomCompleted(room.id, room.floorIndex, room.slotIndex, upgraded)
        }
        if (done.isNotEmpty()) economy.recomputeResources()
        return done
    }
}
