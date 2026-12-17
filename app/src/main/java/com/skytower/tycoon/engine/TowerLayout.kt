package com.skytower.tycoon.engine

import com.skytower.tycoon.simulation.GameConfig
import com.skytower.tycoon.simulation.GameEvent
import com.skytower.tycoon.simulation.WorldState

/** What the game world (SurfaceView thread) needs from the app layer. Implemented by GameViewModel. */
interface WorldBridge {
    val world: WorldState
    val config: GameConfig

    /** Room type the player picked in the BUILD menu and is now placing, or null. */
    val placementTypeId: String?

    /** Next pending simulation event for particles, or null when drained. Thread-safe. */
    fun pollRenderEvent(): GameEvent?

    fun onEmptySlotTapped(floorIndex: Int, slotIndex: Int)
    fun onRoomTapped(roomId: Long)
    fun onCraneTapped()
    fun onDigTapped()
}

/**
 * World-space geometry of the tower in "art pixels" (1 unit = 1 pixel of the pixel-art grid at zoom 1x
 * before the device scale). Y grows downward; the ground line is y = 0, F1 sits just above it, B1 just below.
 */
object TowerLayout {
    const val SLOT_W = 96f
    const val FLOOR_H = 64f
    const val SLAB = 4f
    const val STAIR_W = 30f
    const val WALL = 6f
    const val ROOF_H = 18f
    const val CRANE_SIGN_W = 120f
    const val CRANE_SIGN_H = 34f
    const val SUBWAY_GAP = 26f
    const val SUBWAY_H = 54f
    const val MARGIN_X = 26f

    fun buildingLeft(): Float = 0f
    fun slotsLeft(): Float = STAIR_W
    fun buildingRight(slots: Int): Float = STAIR_W + slots * SLOT_W + WALL
    fun buildingCenterX(slots: Int): Float = buildingRight(slots) / 2f

    /** Top y of a floor (F1 index 0 -> -64, B1 index -1 -> 0). */
    fun floorTop(floorIndex: Int): Float = -(floorIndex + 1) * FLOOR_H
    fun floorBottom(floorIndex: Int): Float = floorTop(floorIndex) + FLOOR_H

    /** Walking line for citizens on a floor (top of the slab). */
    fun floorWalkY(floorIndex: Int): Float = floorBottom(floorIndex) - SLAB

    fun slotLeft(slotIndex: Int): Float = STAIR_W + slotIndex * SLOT_W
    fun slotCenterX(slotIndex: Int): Float = slotLeft(slotIndex) + SLOT_W / 2f
    fun stairCenterX(): Float = STAIR_W / 2f

    fun roofTop(world: WorldState): Float = floorTop(world.topFloorIndex) - ROOF_H

    fun craneSignRect(world: WorldState, slots: Int): FloatArray {
        val cx = buildingCenterX(slots)
        val bottom = roofTop(world) - 6f
        return floatArrayOf(cx - CRANE_SIGN_W / 2, bottom - CRANE_SIGN_H, cx + CRANE_SIGN_W / 2, bottom)
    }

    fun digSignRect(world: WorldState, slots: Int): FloatArray {
        val top = floorBottom(world.bottomFloorIndex) + 4f
        val right = buildingRight(slots)
        return floatArrayOf(right + 6f, top - 30f, right + 6f + 64f, top)
    }

    fun subwayTop(world: WorldState): Float = floorBottom(world.bottomFloorIndex) + SUBWAY_GAP
    fun subwayBottom(world: WorldState): Float = subwayTop(world) + SUBWAY_H

    /** Camera limits: a bit of sky above the crane, the subway at the bottom. */
    fun worldBounds(world: WorldState, slots: Int): FloatArray = floatArrayOf(
        -MARGIN_X - 140f,
        craneSignRect(world, slots)[1] - 220f,
        buildingRight(slots) + MARGIN_X + 140f,
        subwayBottom(world) + 90f,
    )

    sealed class Hit {
        data class Slot(val floorIndex: Int, val slotIndex: Int) : Hit()
        data object Crane : Hit()
        data object Dig : Hit()
    }

    fun hitTest(world: WorldState, wx: Float, wy: Float): Hit? {
        val slots = world.floors.first().slots.size
        val crane = craneSignRect(world, slots)
        if (wx in crane[0]..crane[2] && wy in crane[1]..crane[3]) return Hit.Crane
        val dig = digSignRect(world, slots)
        if (wx in dig[0]..dig[2] && wy in dig[1]..dig[3]) return Hit.Dig
        if (wx < slotsLeft() || wx >= slotsLeft() + slots * SLOT_W) return null
        for (f in world.floors) {
            if (wy >= floorTop(f.index) && wy < floorBottom(f.index)) {
                val slot = ((wx - slotsLeft()) / SLOT_W).toInt().coerceIn(0, slots - 1)
                return Hit.Slot(f.index, slot)
            }
        }
        return null
    }
}
