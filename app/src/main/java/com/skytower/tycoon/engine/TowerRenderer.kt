package com.skytower.tycoon.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.skytower.tycoon.simulation.Floor
import com.skytower.tycoon.simulation.GameConfig
import com.skytower.tycoon.simulation.Room
import com.skytower.tycoon.simulation.RoomStatus
import com.skytower.tycoon.simulation.TowerQueries
import com.skytower.tycoon.simulation.WorldState
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin

/**
 * Crisp pixel-art placeholder renderer for the vertical tower, underground layers,
 * animated subway train at the bottom, room interiors, construction scaffolding and alerts.
 */
class TowerRenderer {

    private val paint = pixelPaint()
    private val labelPaint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 9f
    }

    private var animTime = 0f
    private var trainX = -500f

    fun update(dt: Float) {
        animTime += dt
        trainX += 115f * dt
        if (trainX > 950f) trainX = -650f
    }

    fun draw(
        canvas: Canvas,
        world: WorldState,
        config: GameConfig,
        placementTypeId: String?,
        now: Long,
    ) {
        val slots = world.floors.firstOrNull()?.slots?.size ?: 4
        val left = TowerLayout.buildingLeft()
        val right = TowerLayout.buildingRight(slots)
        val subwayTop = TowerLayout.subwayTop(world)
        val subwayBottom = TowerLayout.subwayBottom(world)

        // 1. Underground earth & bedrock beneath ground level (y >= 0).
        drawUndergroundAndStreet(canvas, left, right, subwayTop, subwayBottom)

        // 2. Subway tunnel and moving pixel train at the bottom.
        drawSubway(canvas, subwayTop, subwayBottom)

        // 3. Tower outer masonry shell.
        val roofTop = TowerLayout.roofTop(world)
        val towerBottom = TowerLayout.floorBottom(world.bottomFloorIndex)
        paint.color = 0xFF232C42.toInt()
        canvas.drawRect(left - 3f, roofTop, right + 3f, towerBottom + 4f, paint)

        // Roof parapet & antenna
        paint.color = 0xFF394664.toInt()
        canvas.drawRect(left - 5f, roofTop, right + 5f, roofTop + TowerLayout.ROOF_H, paint)
        paint.color = 0xFF536386.toInt()
        canvas.drawRect(left - 5f, roofTop, right + 5f, roofTop + 4f, paint)

        // Crane sign button on roof (+ Floor)
        drawCraneSign(canvas, world, config, slots)

        // Dig basement button beside bottom basement
        drawDigSign(canvas, world, config, slots)

        // 4. Draw each floor (stairwell + 4 slots).
        for (floor in world.floors) {
            drawFloor(canvas, floor, config, placementTypeId, now)
        }

        // 5. Animated elevator car inside any active multi-floor elevator column.
        drawElevatorCars(canvas, world, slots)
    }

    private fun drawUndergroundAndStreet(
        canvas: Canvas,
        buildingLeft: Float,
        buildingRight: Float,
        subwayTop: Float,
        subwayBottom: Float,
    ) {
        // Sidewalk + asphalt street at y = 0
        paint.color = 0xFF4F5D75.toInt()
        canvas.drawRect(-1400f, -10f, 1800f, 0f, paint)
        paint.color = 0xFF8D99AE.toInt()
        canvas.drawRect(-1400f, -12f, 1800f, -9f, paint)

        // Grass strips left and right of tower
        paint.color = 0xFF4EA858.toInt()
        canvas.drawRect(-1400f, -14f, buildingLeft - 6f, -10f, paint)
        canvas.drawRect(buildingRight + 6f, -14f, 1800f, -10f, paint)

        // Soil strata below y = 0
        paint.color = 0xFF5C4033.toInt()
        canvas.drawRect(-1400f, 0f, 1800f, 34f, paint)
        paint.color = 0xFF473128.toInt()
        canvas.drawRect(-1400f, 34f, 1800f, subwayTop, paint)
        paint.color = 0xFF2B2230.toInt()
        canvas.drawRect(-1400f, subwayBottom, 1800f, subwayBottom + 400f, paint)

        // Subtle pixel rocks in soil
        paint.color = 0xFF3A2720.toInt()
        var rx = -600f
        while (rx < 1100f) {
            canvas.drawRect(rx, 14f, rx + 10f, 20f, paint)
            canvas.drawRect(rx + 28f, 48f, rx + 42f, 56f, paint)
            rx += 95f
        }
    }

    private fun drawSubway(canvas: Canvas, top: Float, bottom: Float) {
        // Dark tunnel cavity
        paint.color = 0xFF141824.toInt()
        canvas.drawRect(-1400f, top, 1800f, bottom, paint)
        // Concrete arches / pillars
        paint.color = 0xFF283044.toInt()
        canvas.drawRect(-1400f, top, 1800f, top + 6f, paint)
        canvas.drawRect(-1400f, bottom - 8f, 1800f, bottom, paint)
        var px = -600f
        while (px < 1200f) {
            canvas.drawRect(px, top + 6f, px + 8f, bottom - 8f, paint)
            // Warm tunnel lamp between pillars
            paint.color = 0xFFFFD54A.toInt()
            canvas.drawRect(px + 38f, top + 7f, px + 46f, top + 10f, paint)
            paint.color = 0xFF283044.toInt()
            px += 84f
        }

        // Rails
        paint.color = 0xFF7D8597.toInt()
        canvas.drawRect(-1400f, bottom - 11f, 1800f, bottom - 8f, paint)

        // Moving 3-car pixel subway train
        val carW = 86f
        val carH = 26f
        val carTop = bottom - 11f - carH
        for (c in 0..2) {
            val cx = trainX - c * (carW + 6f)
            // Body
            paint.color = 0xFFD9E2EC.toInt()
            canvas.drawRect(cx, carTop, cx + carW, carTop + carH, paint)
            // Teal transit stripe
            paint.color = 0xFF00B4D8.toInt()
            canvas.drawRect(cx, carTop + 16f, cx + carW, carTop + 21f, paint)
            // Roof
            paint.color = 0xFF829AB1.toInt()
            canvas.drawRect(cx + 2f, carTop - 2f, cx + carW - 2f, carTop + 2f, paint)
            // Lit windows
            paint.color = 0xFFFFF3B0.toInt()
            for (w in 0..3) {
                val wx = cx + 8f + w * 19f
                canvas.drawRect(wx, carTop + 5f, wx + 13f, carTop + 13f, paint)
            }
            // Headlight on lead car
            if (c == 0) {
                paint.color = 0xFFFFF59D.toInt()
                canvas.drawRect(cx + carW - 2f, carTop + 16f, cx + carW + 3f, carTop + 21f, paint)
                paint.color = 0x44FFF59D
                canvas.drawRect(cx + carW + 3f, carTop + 12f, cx + carW + 46f, carTop + 25f, paint)
            }
        }
    }

    private fun drawCraneSign(canvas: Canvas, world: WorldState, config: GameConfig, slots: Int) {
        if (world.floorsAbove >= config.economy.maxFloorsAbove) return
        val rect = TowerLayout.craneSignRect(world, slots)
        val cx = (rect[0] + rect[2]) / 2f

        // Yellow crane mast behind sign
        paint.color = 0xFFE5A100.toInt()
        canvas.drawRect(cx - 5f, rect[3] - 2f, cx + 5f, TowerLayout.roofTop(world) + 2f, paint)

        // Sign board
        paint.color = 0xFF1A2744.toInt()
        canvas.drawRect(rect[0], rect[1], rect[2], rect[3], paint)
        paint.color = 0xFFFFC107.toInt()
        canvas.drawRect(rect[0], rect[1], rect[2], rect[1] + 4f, paint)
        canvas.drawRect(rect[0], rect[3] - 3f, rect[2], rect[3], paint)

        labelPaint.color = 0xFFFFE066.toInt()
        labelPaint.textSize = 9.5f
        canvas.drawText("+ FLOOR F${world.floorsAbove + 1}", cx, rect[1] + 15f, labelPaint)
        val extra = max(0, world.floorsAbove - config.economy.startingFloorsAbove)
        val cost = Math.round(config.economy.floorBaseCost * Math.pow(config.economy.floorCostMultiplier, extra.toDouble()))
        labelPaint.color = if (world.coins >= cost) 0xFF66E28F.toInt() else 0xFFFF7B7B.toInt()
        labelPaint.textSize = 8.5f
        canvas.drawText("$${formatCompact(cost.toDouble())}", cx, rect[1] + 27f, labelPaint)
    }

    private fun drawDigSign(canvas: Canvas, world: WorldState, config: GameConfig, slots: Int) {
        if (world.basements >= config.economy.maxBasements) return
        val rect = TowerLayout.digSignRect(world, slots)
        val cx = (rect[0] + rect[2]) / 2f
        paint.color = 0xFF2E1E47.toInt()
        canvas.drawRect(rect[0], rect[1], rect[2], rect[3], paint)
        paint.color = 0xFFB07CFF.toInt()
        canvas.drawRect(rect[0], rect[1], rect[2], rect[1] + 3f, paint)

        labelPaint.color = 0xFFE0C3FC.toInt()
        labelPaint.textSize = 8.5f
        canvas.drawText("+ B${world.basements + 1}", cx, rect[1] + 13f, labelPaint)
        val extra = max(0, world.basements - config.economy.startingBasements)
        val cost = Math.round(config.economy.basementBaseCost * Math.pow(config.economy.basementCostMultiplier, extra.toDouble()))
        labelPaint.color = if (world.coins >= cost) 0xFF66E28F.toInt() else 0xFFFF7B7B.toInt()
        canvas.drawText("$${formatCompact(cost.toDouble())}", cx, rect[1] + 24f, labelPaint)
    }

    private fun drawFloor(
        canvas: Canvas,
        floor: Floor,
        config: GameConfig,
        placementTypeId: String?,
        now: Long,
    ) {
        val top = TowerLayout.floorTop(floor.index)
        val bottom = TowerLayout.floorBottom(floor.index)
        val innerBottom = bottom - TowerLayout.SLAB

        // Left stairwell shaft
        paint.color = if (floor.isBasement) 0xFF2C2338.toInt() else 0xFF2B3449.toInt()
        canvas.drawRect(0f, top, TowerLayout.STAIR_W, innerBottom, paint)
        // Pixel stair steps
        paint.color = 0xFF6B7794.toInt()
        for (step in 0..5) {
            val sx = 4f + step * 3.5f
            val sy = innerBottom - (step + 1) * 9f
            canvas.drawRect(sx, sy, sx + 7f, sy + 3f, paint)
        }
        // Floor label badge (F1, F2, B1)
        labelPaint.color = if (floor.isBasement) 0xFFC792EA.toInt() else 0xFF93C5FD.toInt()
        labelPaint.textSize = 8.5f
        canvas.drawText(floor.label, TowerLayout.STAIR_W / 2f, top + 12f, labelPaint)

        // Floor slab
        paint.color = if (floor.isBasement) 0xFF3E3152.toInt() else 0xFF475573.toInt()
        canvas.drawRect(0f, innerBottom, TowerLayout.buildingRight(floor.slots.size), bottom, paint)

        // Slots
        for (slotIdx in floor.slots.indices) {
            val sx = TowerLayout.slotLeft(slotIdx)
            val room = floor.slots[slotIdx]
            if (room == null) {
                drawEmptySlot(canvas, sx, top, innerBottom, floor, config, placementTypeId)
            } else {
                drawRoom(canvas, sx, top, innerBottom, room, config, now)
            }
            // Thin vertical divider between slots
            paint.color = 0xFF1D2436.toInt()
            canvas.drawRect(sx, top, sx + 2f, innerBottom, paint)
        }
    }

    private fun drawEmptySlot(
        canvas: Canvas,
        sx: Float,
        top: Float,
        bottom: Float,
        floor: Floor,
        config: GameConfig,
        placementTypeId: String?,
    ) {
        val w = TowerLayout.SLOT_W
        val h = bottom - top
        val isBasement = floor.isBasement
        val placementType = placementTypeId?.let { config.roomTypeOrNull(it) }
        val highlight = placementType != null && placementType.allowedOn(floor.index)

        // Slot backdrop
        paint.color = when {
            highlight -> if (isBasement) 0xFF3B285C.toInt() else 0xFF1F423B.toInt()
            isBasement -> 0xFF261E36.toInt()
            else -> 0xFF202A3E.toInt()
        }
        canvas.drawRect(sx + 2f, top + 1f, sx + w - 1f, bottom, paint)

        // Subtle inner dashed frame when placing
        if (highlight) {
            val pulse = (140 + 95 * sin(animTime * 6f)).toInt().coerceIn(80, 255)
            val borderCol = if (isBasement) 0xFFBD7BFF.toInt() else 0xFF4ADE80.toInt()
            paint.color = withAlpha(borderCol, pulse)
            canvas.drawRect(sx + 4f, top + 3f, sx + w - 3f, top + 5f, paint)
            canvas.drawRect(sx + 4f, bottom - 3f, sx + w - 3f, bottom - 1f, paint)
            canvas.drawRect(sx + 4f, top + 3f, sx + 6f, bottom - 1f, paint)
            canvas.drawRect(sx + w - 5f, top + 3f, sx + w - 3f, bottom - 1f, paint)
        }

        // "+" button: green for above-ground floors, purple for basement floors.
        val cx = sx + w / 2f
        val cy = top + h / 2f
        val plusColor = if (isBasement) 0xFFB87BFF.toInt() else 0xFF4ADE80.toInt()
        val boxColor = if (isBasement) 0xFF392754.toInt() else 0xFF1E3A34.toInt()

        paint.color = boxColor
        canvas.drawRect(cx - 13f, cy - 13f, cx + 13f, cy + 13f, paint)
        paint.color = plusColor
        canvas.drawRect(cx - 8f, cy - 2f, cx + 8f, cy + 2f, paint)
        canvas.drawRect(cx - 2f, cy - 8f, cx + 2f, cy + 8f, paint)
    }

    private fun drawRoom(
        canvas: Canvas,
        sx: Float,
        top: Float,
        bottom: Float,
        room: Room,
        config: GameConfig,
        now: Long,
    ) {
        val w = TowerLayout.SLOT_W
        val type = config.roomType(room.typeId)
        val baseColor = parseHexColor(type.colorHex)

        if (room.isConstructing) {
            // Construction scaffolding backdrop
            paint.color = 0xFF2B2D38.toInt()
            canvas.drawRect(sx + 2f, top + 1f, sx + w - 1f, bottom, paint)
            // Wooden scaffolding poles
            paint.color = 0xFFC68B59.toInt()
            canvas.drawRect(sx + 10f, top + 4f, sx + 14f, bottom, paint)
            canvas.drawRect(sx + w - 14f, top + 4f, sx + w - 10f, bottom, paint)
            canvas.drawRect(sx + 8f, top + 24f, sx + w - 8f, top + 28f, paint)
            // Hazard tape
            paint.color = 0xFFFFC107.toInt()
            canvas.drawRect(sx + 4f, bottom - 7f, sx + w - 4f, bottom - 2f, paint)
            paint.color = 0xFF1A1A1A.toInt()
            var hx = sx + 6f
            while (hx < sx + w - 10f) {
                canvas.drawRect(hx, bottom - 7f, hx + 6f, bottom - 2f, paint)
                hx += 14f
            }
            drawProgressBar(canvas, sx, top, w, room, now, "BUILDING")
            return
        }

        // Room wall background
        val wallColor = if (room.status == RoomStatus.ACTIVE) darken(baseColor, 0.45f) else 0xFF252836.toInt()
        paint.color = wallColor
        canvas.drawRect(sx + 2f, top + 1f, sx + w - 1f, bottom, paint)

        // Top ceiling trim strip in room's signature color
        paint.color = if (room.status == RoomStatus.ACTIVE) baseColor else darken(baseColor, 0.55f)
        canvas.drawRect(sx + 2f, top + 1f, sx + w - 1f, top + 7f, paint)

        // Category-specific pixel furniture placeholders
        drawRoomFurniture(canvas, sx, top, bottom, w, room.typeId, room.status == RoomStatus.ACTIVE)

        // Room level badge top-left
        paint.color = 0xCC0E1630.toInt()
        canvas.drawRect(sx + 4f, top + 9f, sx + 28f, top + 20f, paint)
        labelPaint.color = 0xFFFFE066.toInt()
        labelPaint.textSize = 7.5f
        canvas.drawText("Lv.${room.level}", sx + 16f, top + 17.5f, labelPaint)

        // Room short title bottom-right
        labelPaint.color = 0xDDFFFFFF.toInt()
        labelPaint.textSize = 7f
        canvas.drawText(type.name.take(12), sx + w * 0.55f, top + 17.5f, labelPaint)

        // Upgrade overlay if upgrading in place
        if (room.isUpgrading) {
            drawProgressBar(canvas, sx, top, w, room, now, "UPGRADING")
        }

        // Alert badge if missing power or water (blinking red warning icon)
        if (room.status == RoomStatus.NO_POWER || room.status == RoomStatus.NO_WATER) {
            val blink = sin(animTime * 8f) > -0.2f
            if (blink) {
                val cx = sx + w / 2f
                val cy = top + 34f
                paint.color = 0xFFE53935.toInt()
                canvas.drawRect(cx - 18f, cy - 10f, cx + 18f, cy + 10f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                labelPaint.color = 0xFFFFFFFF.toInt()
                labelPaint.textSize = 8f
                val tag = if (room.status == RoomStatus.NO_POWER) "⚡ OFF" else "💧 OFF"
                canvas.drawText(tag, cx, cy + 3f, labelPaint)
            }
        }
    }

    private fun drawRoomFurniture(
        canvas: Canvas,
        sx: Float,
        top: Float,
        bottom: Float,
        w: Float,
        typeId: String,
        lit: Boolean,
    ) {
        val windowCol = if (lit) 0xFFFFF1A8.toInt() else 0xFF3A4154.toInt()
        when (typeId) {
            "studio", "apartment" -> {
                // Window
                paint.color = windowCol
                canvas.drawRect(sx + 62f, top + 22f, sx + 84f, top + 38f, paint)
                // Bed
                paint.color = 0xFF8D5B4C.toInt()
                canvas.drawRect(sx + 10f, bottom - 12f, sx + 44f, bottom, paint)
                paint.color = 0xFFE76F51.toInt()
                canvas.drawRect(sx + 14f, bottom - 14f, sx + 42f, bottom - 7f, paint)
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawRect(sx + 12f, bottom - 16f, sx + 22f, bottom - 12f, paint)
                // Floor lamp
                if (typeId == "apartment") {
                    paint.color = 0xFF457B9D.toInt()
                    canvas.drawRect(sx + 54f, bottom - 14f, sx + 82f, bottom, paint)
                }
            }
            "small_office", "tech_startup" -> {
                // Desks + glowing monitors
                for (d in 0..1) {
                    val dx = sx + 12f + d * 40f
                    paint.color = 0xFF9C7A54.toInt()
                    canvas.drawRect(dx, bottom - 10f, dx + 30f, bottom, paint)
                    paint.color = if (lit) (if (typeId == "tech_startup") 0xFF38BDF8.toInt() else 0xFF90E0EF.toInt()) else 0xFF334155.toInt()
                    canvas.drawRect(dx + 7f, bottom - 20f, dx + 23f, bottom - 11f, paint)
                }
            }
            "diesel_generator" -> {
                // Generator chassis + exhaust pipe + blinking green LED
                paint.color = 0xFFD4A017.toInt()
                canvas.drawRect(sx + 18f, bottom - 24f, sx + 78f, bottom, paint)
                paint.color = 0xFF333A48.toInt()
                canvas.drawRect(sx + 24f, bottom - 18f, sx + 54f, bottom - 6f, paint)
                paint.color = 0xFF6B7280.toInt()
                canvas.drawRect(sx + 66f, top + 18f, sx + 74f, bottom - 24f, paint)
                if (lit && sin(animTime * 9f) > 0f) {
                    paint.color = 0xFF4ADE80.toInt()
                    canvas.drawRect(sx + 60f, bottom - 18f, sx + 66f, bottom - 12f, paint)
                }
            }
            "water_pump" -> {
                // Blue water tank + steel pipes
                paint.color = 0xFF0EA5E9.toInt()
                canvas.drawRect(sx + 20f, bottom - 28f, sx + 64f, bottom, paint)
                paint.color = 0xFF7DD3FC.toInt()
                canvas.drawRect(sx + 24f, bottom - 24f, sx + 32f, bottom - 6f, paint)
                paint.color = 0xFF94A3B8.toInt()
                canvas.drawRect(sx + 64f, bottom - 16f, sx + 84f, bottom - 10f, paint)
                canvas.drawRect(sx + 76f, top + 16f, sx + 82f, bottom - 10f, paint)
            }
            "crew_room" -> {
                // Tool lockers & yellow helmets
                for (i in 0..2) {
                    val lx = sx + 14f + i * 24f
                    paint.color = 0xFF7C4D34.toInt()
                    canvas.drawRect(lx, bottom - 26f, lx + 18f, bottom, paint)
                    paint.color = 0xFFFFD60A.toInt()
                    canvas.drawRect(lx + 4f, bottom - 31f, lx + 14f, bottom - 26f, paint)
                }
            }
            TowerQueries.ELEVATOR_ID -> {
                // Metallic shaft rails & elevator doors
                paint.color = 0xFF3B4354.toInt()
                canvas.drawRect(sx + 22f, top + 7f, sx + w - 22f, bottom, paint)
                paint.color = 0xFF94A3B8.toInt()
                canvas.drawRect(sx + 26f, top + 14f, sx + w / 2f - 1f, bottom, paint)
                canvas.drawRect(sx + w / 2f + 1f, top + 14f, sx + w - 26f, bottom, paint)
                // Indicator arrow
                paint.color = if (lit) 0xFF4ADE80.toInt() else 0xFFE53935.toInt()
                canvas.drawRect(sx + w / 2f - 4f, top + 9f, sx + w / 2f + 4f, top + 12f, paint)
            }
        }
    }

    private fun drawElevatorCars(canvas: Canvas, world: WorldState, slots: Int) {
        for (s in 0 until slots) {
            val elevFloors = world.floors.filter { f ->
                val r = f.slots[s]
                r != null && r.typeId == TowerQueries.ELEVATOR_ID && r.status == RoomStatus.ACTIVE
            }.map { it.index }
            if (elevFloors.size < 2) continue

            val minF = elevFloors.min()
            val maxF = elevFloors.max()
            val t = (sin(animTime * 0.9f + s) + 1f) * 0.5f
            val minY = TowerLayout.floorTop(maxF) + 12f
            val maxY = TowerLayout.floorBottom(minF) - TowerLayout.SLAB - 26f
            val cy = minY + (maxY - minY) * t
            val cx = TowerLayout.slotCenterX(s)

            // Cable
            paint.color = 0xFFCBD5E1.toInt()
            canvas.drawRect(cx - 1f, TowerLayout.floorTop(maxF) + 7f, cx + 1f, cy, paint)
            // Illuminated car
            paint.color = 0xFFFFE066.toInt()
            canvas.drawRect(cx - 12f, cy, cx + 12f, cy + 22f, paint)
            paint.color = 0xFF1E293B.toInt()
            canvas.drawRect(cx - 9f, cy + 4f, cx + 9f, cy + 16f, paint)
        }
    }

    private fun drawProgressBar(
        canvas: Canvas,
        sx: Float,
        top: Float,
        w: Float,
        room: Room,
        now: Long,
        label: String,
    ) {
        val total = max(1L, room.constructionEndsAt - room.constructionStartedAt)
        val elapsed = (now - room.constructionStartedAt).coerceIn(0L, total)
        val frac = elapsed.toFloat() / total.toFloat()
        val remSec = ceil(max(0L, room.constructionEndsAt - now) / 1000.0).toInt()

        val barLeft = sx + 10f
        val barRight = sx + w - 10f
        val barTop = top + 30f
        paint.color = 0xDD0E1630.toInt()
        canvas.drawRect(barLeft - 2f, barTop - 11f, barRight + 2f, barTop + 12f, paint)
        paint.color = 0xFF1F2B46.toInt()
        canvas.drawRect(barLeft, barTop + 1f, barRight, barTop + 9f, paint)
        paint.color = 0xFF4ADE80.toInt()
        canvas.drawRect(barLeft, barTop + 1f, barLeft + (barRight - barLeft) * frac, barTop + 9f, paint)

        labelPaint.color = 0xFFFFFFFF.toInt()
        labelPaint.textSize = 7.5f
        canvas.drawText("$label ${remSec}s", sx + w / 2f, barTop - 2f, labelPaint)
    }

    private fun parseHexColor(hex: String): Int = try {
        Color.parseColor(hex)
    } catch (_: Throwable) {
        0xFF607D8B.toInt()
    }

    private fun formatCompact(v: Double): String = when {
        v >= 1_000_000 -> String.format("%.1fM", v / 1_000_000)
        v >= 1_000 -> String.format("%.1fK", v / 1_000)
        else -> v.toLong().toString()
    }
}
