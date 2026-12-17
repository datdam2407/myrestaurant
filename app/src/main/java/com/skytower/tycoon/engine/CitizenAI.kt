package com.skytower.tycoon.engine

import android.graphics.Canvas
import android.graphics.Paint
import com.skytower.tycoon.simulation.GameConfig
import com.skytower.tycoon.simulation.Room
import com.skytower.tycoon.simulation.RoomCategory
import com.skytower.tycoon.simulation.TowerQueries
import com.skytower.tycoon.simulation.WorldState
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Simulates lively pixel citizens (residents, office workers, builders) walking along floors,
 * taking working elevators or the left stairwell between floors, and hammering at active
 * construction sites.
 *
 * Runs strictly on the render/game loop thread; reads [WorldState] under `world.lock`.
 */
class CitizenAI(seed: Int = 42) {

    enum class Role { RESIDENT, WORKER, BUILDER }

    private enum class MovePhase {
        IDLE,
        WALK_TO_TRANSFER,
        USE_TRANSFER,
        WALK_TO_TARGET,
        WORKING,
    }

    private class Agent(
        val id: Int,
        val role: Role,
        var floorIndex: Int,
        var x: Float,
        var y: Float,
        val shirtColor: Int,
        val pantsColor: Int,
        val skinColor: Int,
        val speed: Float,
        var phase: MovePhase = MovePhase.IDLE,
        var idleTimer: Float = 0.5f,
        var targetFloor: Int = 0,
        var targetX: Float = 60f,
        var transferX: Float = TowerLayout.stairCenterX(),
        var usingElevator: Boolean = false,
        var assignedRoomId: Long? = null,
        var animTime: Float = 0f,
        var facing: Float = 1f,
    )

    private val rnd = Random(seed)
    private val agents = mutableListOf<Agent>()
    private val paint = pixelPaint()
    private var nextAgentId = 1
    private var syncTimer = 0f

    private val residentShirts = intArrayOf(
        0xFFE85D75.toInt(), 0xFF4CC9F0.toInt(), 0xFF52B788.toInt(),
        0xFFF4A261.toInt(), 0xFFA569BD.toInt(), 0xFFEC7063.toInt(),
    )
    private val workerShirts = intArrayOf(
        0xFF3A86FF.toInt(), 0xFF2B59C3.toInt(), 0xFF3D5A80.toInt(), 0xFF5E60CE.toInt(),
    )
    private val skinTones = intArrayOf(
        0xFFFFD6A5.toInt(), 0xFFF1C27D.toInt(), 0xFFE0AC69.toInt(), 0xFFC68642.toInt(),
    )

    fun update(dt: Float, world: WorldState, config: GameConfig) {
        syncTimer -= dt
        if (syncTimer <= 0f) {
            syncTimer = 0.4f
            syncPopulation(world, config)
        }

        // Snapshot minimal room info for pathing without holding lock during per-agent math.
        val busyRooms: Map<Long, Pair<Int, Int>>
        val walkableRooms: List<Pair<Int, Int>>
        val slotsPerFloor: Int
        synchronized(world.lock) {
            val all = world.allRooms()
            busyRooms = all.filter { it.isBusy }.associate { it.id to (it.floorIndex to it.slotIndex) }
            walkableRooms = all.filter { it.isOperational && it.typeId != TowerQueries.ELEVATOR_ID }
                .map { it.floorIndex to it.slotIndex }
            slotsPerFloor = world.floors.firstOrNull()?.slots?.size ?: 4
        }

        // Assign idle builders to any unassigned busy room.
        val assignedIds = agents.mapNotNull { it.assignedRoomId }.toMutableSet()
        for (a in agents) {
            if (a.role != Role.BUILDER) continue
            val currentRoom = a.assignedRoomId
            if (currentRoom != null && currentRoom !in busyRooms) {
                a.assignedRoomId = null
                a.phase = MovePhase.IDLE
                a.idleTimer = 0.3f
            }
            if (a.assignedRoomId == null) {
                val nextJob = busyRooms.keys.firstOrNull { it !in assignedIds }
                if (nextJob != null) {
                    assignedIds += nextJob
                    a.assignedRoomId = nextJob
                    val (fl, sl) = busyRooms.getValue(nextJob)
                    val destX = TowerLayout.slotCenterX(sl) + (rnd.nextFloat() - 0.5f) * 28f
                    beginTrip(a, fl, destX, world)
                }
            }
        }

        for (a in agents) {
            a.animTime += dt
            when (a.phase) {
                MovePhase.IDLE -> {
                    a.idleTimer -= dt
                    if (a.idleTimer <= 0f) {
                        pickNewDestination(a, world, walkableRooms, slotsPerFloor)
                    }
                }
                MovePhase.WALK_TO_TRANSFER -> {
                    if (moveHorizontal(a, a.transferX, dt)) {
                        a.phase = MovePhase.USE_TRANSFER
                    }
                }
                MovePhase.USE_TRANSFER -> {
                    val destY = TowerLayout.floorWalkY(a.targetFloor)
                    val vSpeed = if (a.usingElevator) 115f else 54f
                    val dy = destY - a.y
                    val step = vSpeed * dt
                    if (abs(dy) <= step) {
                        a.y = destY
                        a.floorIndex = a.targetFloor
                        a.phase = MovePhase.WALK_TO_TARGET
                    } else {
                        a.y += sign(dy) * step
                    }
                }
                MovePhase.WALK_TO_TARGET -> {
                    if (moveHorizontal(a, a.targetX, dt)) {
                        if (a.role == Role.BUILDER && a.assignedRoomId != null) {
                            a.phase = MovePhase.WORKING
                        } else {
                            a.phase = MovePhase.IDLE
                            a.idleTimer = 1.2f + rnd.nextFloat() * 3.0f
                        }
                    }
                }
                MovePhase.WORKING -> {
                    // Stay hammering until construction finishes (handled by check above).
                    if (a.assignedRoomId == null) {
                        a.phase = MovePhase.IDLE
                        a.idleTimer = 0.5f
                    }
                }
            }
        }
    }

    private fun syncPopulation(world: WorldState, config: GameConfig) {
        val desiredBuilders: Int
        val desiredResidents: Int
        val desiredWorkers: Int
        val homeFloors = mutableListOf<Int>()
        val officeFloors = mutableListOf<Int>()
        synchronized(world.lock) {
            desiredBuilders = world.maxBuilders.coerceIn(1, 8)
            var homes = 0
            var offices = 0
            for (r in world.allRooms()) {
                if (!r.isOperational) continue
                val cat = config.roomType(r.typeId).category
                if (cat == RoomCategory.HOME) {
                    homes += 1
                    homeFloors += r.floorIndex
                } else if (cat == RoomCategory.OFFICE) {
                    offices += 1
                    officeFloors += r.floorIndex
                }
            }
            // Cap visual citizens so the tower looks lively without cluttering on huge towers.
            desiredResidents = (homes * 2).coerceAtMost(24)
            desiredWorkers = (offices * 2).coerceAtMost(20)
        }

        reconcileRole(Role.BUILDER, desiredBuilders) { 0 }
        reconcileRole(Role.RESIDENT, desiredResidents) { homeFloors.randomOrNull(rnd) ?: 0 }
        reconcileRole(Role.WORKER, desiredWorkers) { officeFloors.randomOrNull(rnd) ?: 0 }
    }

    private fun reconcileRole(role: Role, desired: Int, spawnFloor: () -> Int) {
        val current = agents.count { it.role == role }
        if (current < desired) {
            repeat(desired - current) {
                val fl = spawnFloor()
                val x = TowerLayout.slotsLeft() + 20f + rnd.nextFloat() * 240f
                val shirt = when (role) {
                    Role.BUILDER -> 0xFFFFB703.toInt()
                    Role.RESIDENT -> residentShirts[rnd.nextInt(residentShirts.size)]
                    Role.WORKER -> workerShirts[rnd.nextInt(workerShirts.size)]
                }
                val pants = if (role == Role.BUILDER) 0xFF2B4C7E.toInt() else 0xFF2C3545.toInt()
                agents += Agent(
                    id = nextAgentId++,
                    role = role,
                    floorIndex = fl,
                    x = x,
                    y = TowerLayout.floorWalkY(fl),
                    shirtColor = shirt,
                    pantsColor = pants,
                    skinColor = skinTones[rnd.nextInt(skinTones.size)],
                    speed = if (role == Role.BUILDER) 62f else 34f + rnd.nextFloat() * 14f,
                    idleTimer = rnd.nextFloat() * 1.5f,
                )
            }
        } else if (current > desired) {
            var toRemove = current - desired
            val it = agents.listIterator(agents.size)
            while (it.hasPrevious() && toRemove > 0) {
                val a = it.previous()
                if (a.role == role && a.assignedRoomId == null) {
                    it.remove()
                    toRemove--
                }
            }
        }
    }

    private fun pickNewDestination(
        a: Agent,
        world: WorldState,
        walkableRooms: List<Pair<Int, Int>>,
        slotsPerFloor: Int,
    ) {
        if (a.role == Role.BUILDER) {
            // Patrol near F1 or B1 while idle waiting for next build order.
            val targetFloor = if (rnd.nextFloat() < 0.35f) -1 else 0
            val destX = TowerLayout.slotsLeft() + 16f + rnd.nextFloat() * (slotsPerFloor * TowerLayout.SLOT_W - 32f)
            beginTrip(a, targetFloor, destX, world)
            return
        }

        if (walkableRooms.isNotEmpty() && rnd.nextFloat() < 0.8f) {
            val (fl, sl) = walkableRooms[rnd.nextInt(walkableRooms.size)]
            val destX = TowerLayout.slotLeft(sl) + 14f + rnd.nextFloat() * (TowerLayout.SLOT_W - 28f)
            beginTrip(a, fl, destX, world)
        } else {
            val destX = TowerLayout.slotsLeft() + 16f + rnd.nextFloat() * (slotsPerFloor * TowerLayout.SLOT_W - 32f)
            beginTrip(a, a.floorIndex, destX, world)
        }
    }

    private fun beginTrip(a: Agent, targetFloor: Int, targetX: Float, world: WorldState) {
        a.targetFloor = targetFloor
        a.targetX = targetX
        if (a.floorIndex == targetFloor) {
            a.phase = MovePhase.WALK_TO_TARGET
            return
        }
        val elevSlot = synchronized(world.lock) {
            TowerQueries.elevatorSlotConnecting(world, a.floorIndex, targetFloor)
        }
        if (elevSlot >= 0) {
            a.usingElevator = true
            a.transferX = TowerLayout.slotCenterX(elevSlot)
        } else {
            a.usingElevator = false
            a.transferX = TowerLayout.stairCenterX()
        }
        a.phase = MovePhase.WALK_TO_TRANSFER
    }

    private fun moveHorizontal(a: Agent, targetX: Float, dt: Float): Boolean {
        val dx = targetX - a.x
        val step = a.speed * dt
        if (abs(dx) <= step) {
            a.x = targetX
            return true
        }
        a.facing = sign(dx)
        a.x += a.facing * step
        return false
    }

    fun draw(canvas: Canvas) {
        for (a in agents) {
            drawAgent(canvas, a)
        }
    }

    private fun drawAgent(canvas: Canvas, a: Agent) {
        val isMoving = a.phase == MovePhase.WALK_TO_TRANSFER || a.phase == MovePhase.WALK_TO_TARGET
        val bob = if (isMoving) abs(sin(a.animTime * 11f)) * 1.8f else 0f
        val legSwing = if (isMoving) sin(a.animTime * 11f) * 2f else 0f

        val cx = a.x
        val footY = a.y

        // Shadow
        paint.color = 0x55000000
        canvas.drawRect(cx - 4f, footY - 1.5f, cx + 4f, footY + 0.5f, paint)

        // Legs (2 pixel legs with alternating stride)
        paint.color = a.pantsColor
        canvas.drawRect(cx - 3f + legSwing * 0.5f, footY - 6f, cx - 0.5f + legSwing * 0.5f, footY, paint)
        canvas.drawRect(cx + 0.5f - legSwing * 0.5f, footY - 6f, cx + 3f - legSwing * 0.5f, footY, paint)

        // Torso
        paint.color = a.shirtColor
        canvas.drawRect(cx - 3.5f, footY - 13f - bob, cx + 3.5f, footY - 6f - bob, paint)

        // Head
        paint.color = a.skinColor
        canvas.drawRect(cx - 3f, footY - 18f - bob, cx + 3f, footY - 13f - bob, paint)

        // Eyes
        paint.color = 0xFF1A1A2E.toInt()
        val eyeX = cx + a.facing * 1.2f
        canvas.drawRect(eyeX - 0.6f, footY - 16f - bob, eyeX + 0.6f, footY - 14.8f - bob, paint)

        if (a.role == Role.BUILDER) {
            // Yellow safety hard-hat
            paint.color = 0xFFFFD60A.toInt()
            canvas.drawRect(cx - 4f, footY - 20.5f - bob, cx + 4f, footY - 17.5f - bob, paint)
            paint.color = 0xFFE5A100.toInt()
            canvas.drawRect(cx - 4.5f, footY - 18.2f - bob, cx + 4.5f, footY - 17.2f - bob, paint)

            // Hammering animation when working on a construction site
            if (a.phase == MovePhase.WORKING) {
                val swing = sin(a.animTime * 14f)
                val hx = cx + 5f * a.facing
                val hy = footY - 12f + swing * 4f
                paint.color = 0xFF8B5A2B.toInt()
                canvas.drawRect(cx + 2f * a.facing, footY - 11f, hx, hy, paint)
                paint.color = 0xFFCFD8DC.toInt()
                canvas.drawRect(hx - 2.5f, hy - 2f, hx + 2.5f, hy + 1.5f, paint)
                // Occasional yellow spark at bottom of hammer swing
                if (swing > 0.7f) {
                    paint.color = 0xFFFFF176.toInt()
                    canvas.drawRect(hx - 1f, hy + 2f, hx + 1.5f, hy + 4.5f, paint)
                }
            }
        } else if (a.role == Role.WORKER) {
            // Small dark tie & briefcase
            paint.color = 0xFFE63946.toInt()
            canvas.drawRect(cx - 0.7f, footY - 12f - bob, cx + 0.7f, footY - 8.5f - bob, paint)
            paint.color = 0xFF4A3525.toInt()
            canvas.drawRect(cx + a.facing * 3.5f, footY - 8.5f - bob, cx + a.facing * 6.5f, footY - 5.5f - bob, paint)
        } else {
            // Hair cap for residents
            paint.color = 0xFF3E2723.toInt()
            canvas.drawRect(cx - 3.2f, footY - 19.2f - bob, cx + 3.2f, footY - 17.5f - bob, paint)
        }
    }
}
