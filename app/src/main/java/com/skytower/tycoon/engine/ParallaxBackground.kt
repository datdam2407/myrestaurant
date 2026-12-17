package com.skytower.tycoon.engine

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.random.Random

/**
 * Background layers drawn behind the tower:
 *  1. Sky: stepped (pixel-art) vertical bands in screen space.
 *  2. Clouds: very slow parallax (0.12) and slow horizontal drift.
 *  3. Far skyline (0.30) and near skyline (0.55) with lit windows.
 * Skyline bodies extend far below the ground line so vertical parallax never shows a gap;
 * the world layer (dirt, basement, subway) is drawn on top and hides them.
 */
class ParallaxBackground(seed: Int = 7) {

    private class Block(val x: Float, val w: Float, val h: Float, val color: Int, val windows: List<FloatArray>)
    private class Cloud(var x: Float, val y: Float, val w: Float, val speed: Float)

    private val paint = pixelPaint()
    private val skyBands = intArrayOf(
        0xFF3B6FD1.toInt(), 0xFF4A7FDA.toInt(), 0xFF5B90E2.toInt(), 0xFF6EA2E9.toInt(),
        0xFF84B4EF.toInt(), 0xFF9CC5F3.toInt(), 0xFFB6D6F6.toInt(), 0xFFCFE4F8.toInt(),
    )
    private val far: List<Block>
    private val near: List<Block>
    private val clouds: MutableList<Cloud>
    private var time = 0f

    init {
        val rnd = Random(seed)
        far = buildSkyline(rnd, 70f, 260f, intArrayOf(0xFF7F93BF.toInt(), 0xFF8A9DC6.toInt(), 0xFF7488B5.toInt()), 0.0f)
        near = buildSkyline(rnd, 50f, 190f, intArrayOf(0xFF566A99.toInt(), 0xFF4D5F8C.toInt(), 0xFF5F729F.toInt()), 0.35f)
        clouds = MutableList(9) {
            Cloud(rnd.nextFloat() * 3200f - 1500f, -420f + rnd.nextFloat() * 260f, 40f + rnd.nextFloat() * 70f, 4f + rnd.nextFloat() * 8f)
        }
    }

    private fun buildSkyline(rnd: Random, minH: Float, maxH: Float, colors: IntArray, windowChance: Float): List<Block> {
        val list = mutableListOf<Block>()
        var x = -1700f
        while (x < 2100f) {
            val w = 36f + rnd.nextInt(6) * 10f
            val h = minH + rnd.nextFloat() * (maxH - minH)
            val windows = mutableListOf<FloatArray>()
            if (windowChance > 0f) {
                var wy = -h + 8f
                while (wy < -10f) {
                    var wx = x + 6f
                    while (wx < x + w - 10f) {
                        if (rnd.nextFloat() < windowChance) windows += floatArrayOf(wx, wy)
                        wx += 10f
                    }
                    wy += 14f
                }
            }
            list += Block(x, w, h, colors[rnd.nextInt(colors.size)], windows)
            x += w + rnd.nextInt(3) * 6f
        }
        return list
    }

    fun update(dt: Float) {
        time += dt
        for (c in clouds) {
            c.x += c.speed * dt
            if (c.x > 2000f) c.x = -1800f
        }
    }

    fun draw(canvas: Canvas, camera: Camera2D, anchorX: Float) {
        // 1. Sky bands in screen space, nudged by camera height for a subtle sense of altitude.
        val h = camera.viewportH.toFloat()
        val w = camera.viewportW.toFloat()
        val bandH = h / skyBands.size
        val shift = ((-camera.y / 40f).toInt()).coerceIn(-2, 2)
        for (i in skyBands.indices) {
            paint.color = skyBands[(i + shift).coerceIn(0, skyBands.size - 1)]
            canvas.drawRect(0f, i * bandH, w, (i + 1) * bandH + 1f, paint)
        }

        // 2. Clouds.
        canvas.save()
        camera.applyParallax(canvas, 0.12f, anchorX, 0f)
        paint.color = 0xF2FFFFFF.toInt()
        for (c in clouds) {
            canvas.drawRect(c.x, c.y, c.x + c.w, c.y + 12f, paint)
            canvas.drawRect(c.x + c.w * 0.2f, c.y - 8f, c.x + c.w * 0.7f, c.y, paint)
            canvas.drawRect(c.x + c.w * 0.35f, c.y - 14f, c.x + c.w * 0.55f, c.y - 8f, paint)
        }
        canvas.restore()

        // 3. Skylines.
        drawSkyline(canvas, camera, far, 0.30f, anchorX, 0)
        drawSkyline(canvas, camera, near, 0.55f, anchorX, 0xFFFFE08A.toInt())
    }

    private fun drawSkyline(canvas: Canvas, camera: Camera2D, blocks: List<Block>, factor: Float, anchorX: Float, windowColor: Int) {
        canvas.save()
        camera.applyParallax(canvas, factor, anchorX, 0f)
        for (b in blocks) {
            paint.color = b.color
            canvas.drawRect(b.x, -b.h, b.x + b.w, 900f, paint)
            // Roof cap one shade lighter.
            paint.color = lighten(b.color, 0.12f)
            canvas.drawRect(b.x, -b.h, b.x + b.w, -b.h + 4f, paint)
            if (windowColor != 0) {
                paint.color = windowColor
                for (win in b.windows) canvas.drawRect(win[0], win[1], win[0] + 4f, win[1] + 6f, paint)
            }
        }
        canvas.restore()
    }
}

/** Paint configured for crisp pixel art: no anti-aliasing, no bitmap filtering, no dithering. */
fun pixelPaint(): Paint = Paint().apply {
    isAntiAlias = false
    isFilterBitmap = false
    isDither = false
    style = Paint.Style.FILL
}

fun lighten(color: Int, amount: Float): Int {
    val a = color ushr 24 and 0xFF
    val r = color shr 16 and 0xFF
    val g = color shr 8 and 0xFF
    val b = color and 0xFF
    fun ch(c: Int) = (c + (255 - c) * amount).toInt().coerceIn(0, 255)
    return (a shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

fun darken(color: Int, amount: Float): Int {
    val a = color ushr 24 and 0xFF
    val r = color shr 16 and 0xFF
    val g = color shr 8 and 0xFF
    val b = color and 0xFF
    fun ch(c: Int) = (c * (1f - amount)).toInt().coerceIn(0, 255)
    return (a shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

fun withAlpha(color: Int, alpha: Int): Int = (alpha.coerceIn(0, 255) shl 24) or (color and 0x00FFFFFF)
