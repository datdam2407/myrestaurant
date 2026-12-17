package com.skytower.tycoon.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dual-space particle effects:
 *  1. World-space floating income/spend/status text ("+29", "+214", "LV UP!") rising and fading.
 *  2. World-space pixel sparkles on room completion.
 *  3. Screen-space flying Stars & Gems arcing from screen center to Top-Left (Level Star) / Top-Right (Gems)
 *     when completing quests or leveling up.
 */
class ParticleSystem {

    private class FloatingText(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        var age: Float = 0f,
        val lifetime: Float = 1.4f,
        val vy: Float = -24f,
    )

    private class Spark(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val color: Int,
        val size: Float,
        var age: Float = 0f,
        val lifetime: Float = 0.7f,
    )

    enum class HudIcon { STAR, GEM, COIN }

    private class FlyingReward(
        val icon: HudIcon,
        val startX: Float,
        val startY: Float,
        val ctrlX: Float,
        val ctrlY: Float,
        val endX: Float,
        val endY: Float,
        var delay: Float,
        var age: Float = 0f,
        val duration: Float = 0.85f,
    )

    private val rnd = Random(13)
    private val texts = mutableListOf<FloatingText>()
    private val sparks = mutableListOf<Spark>()
    private val rewards = mutableListOf<FlyingReward>()

    private val fillPaint = pixelPaint()
    private val textPaint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        textSize = 11f
    }
    private val strokePaint = Paint(textPaint).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f
        color = 0xFF0E1630.toInt()
    }

    fun spawnFloatingText(wx: Float, wy: Float, text: String, color: Int) {
        if (texts.size > 60) texts.removeAt(0)
        texts += FloatingText(
            x = wx + (rnd.nextFloat() - 0.5f) * 16f,
            y = wy,
            text = text,
            color = color,
        )
    }

    fun spawnBuildBurst(wx: Float, wy: Float) {
        val colors = intArrayOf(0xFFFFD54A.toInt(), 0xFF66E28F.toInt(), 0xFFFFFFFF.toInt(), 0xFF56CCF2.toInt())
        repeat(14) {
            val angle = rnd.nextFloat() * (2f * PI.toFloat())
            val speed = 28f + rnd.nextFloat() * 55f
            sparks += Spark(
                x = wx,
                y = wy,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed - 25f,
                color = colors[it % colors.size],
                size = 2.5f + rnd.nextFloat() * 2.5f,
                lifetime = 0.45f + rnd.nextFloat() * 0.35f,
            )
        }
    }

    /** Launches stars toward Top-Left Level Star and gems/coins toward Top-Right HUD counters. */
    fun spawnQuestCelebration(viewportW: Float, viewportH: Float, starCount: Int = 7, gemCount: Int = 6) {
        val cx = viewportW * 0.5f
        val cy = viewportH * 0.45f

        val starEndX = viewportW * 0.09f
        val starEndY = viewportH * 0.055f
        repeat(starCount) { i ->
            rewards += FlyingReward(
                icon = HudIcon.STAR,
                startX = cx + (rnd.nextFloat() - 0.5f) * 90f,
                startY = cy + (rnd.nextFloat() - 0.5f) * 60f,
                ctrlX = cx - 90f + (rnd.nextFloat() - 0.5f) * 120f,
                ctrlY = cy - 110f + (rnd.nextFloat() - 0.5f) * 80f,
                endX = starEndX,
                endY = starEndY,
                delay = i * 0.06f,
            )
        }

        val gemEndX = viewportW * 0.88f
        val gemEndY = viewportH * 0.055f
        repeat(gemCount) { i ->
            rewards += FlyingReward(
                icon = HudIcon.GEM,
                startX = cx + (rnd.nextFloat() - 0.5f) * 90f,
                startY = cy + (rnd.nextFloat() - 0.5f) * 60f,
                ctrlX = cx + 90f + (rnd.nextFloat() - 0.5f) * 120f,
                ctrlY = cy - 110f + (rnd.nextFloat() - 0.5f) * 80f,
                endX = gemEndX,
                endY = gemEndY,
                delay = i * 0.065f,
            )
        }

        val coinEndX = viewportW * 0.64f
        val coinEndY = viewportH * 0.055f
        repeat(6) { i ->
            rewards += FlyingReward(
                icon = HudIcon.COIN,
                startX = cx + (rnd.nextFloat() - 0.5f) * 80f,
                startY = cy + (rnd.nextFloat() - 0.5f) * 50f,
                ctrlX = cx + (rnd.nextFloat() - 0.5f) * 140f,
                ctrlY = cy - 90f,
                endX = coinEndX,
                endY = coinEndY,
                delay = i * 0.05f,
            )
        }
    }

    fun update(dt: Float) {
        val tIt = texts.iterator()
        while (tIt.hasNext()) {
            val t = tIt.next()
            t.age += dt
            t.y += t.vy * dt
            if (t.age >= t.lifetime) tIt.remove()
        }

        val sIt = sparks.iterator()
        while (sIt.hasNext()) {
            val s = sIt.next()
            s.age += dt
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.vy += 120f * dt // gravity
            if (s.age >= s.lifetime) sIt.remove()
        }

        val rIt = rewards.iterator()
        while (rIt.hasNext()) {
            val r = rIt.next()
            if (r.delay > 0f) {
                r.delay -= dt
            } else {
                r.age += dt
                if (r.age >= r.duration) rIt.remove()
            }
        }
    }

    /** Drawn while camera transform is active. */
    fun drawWorld(canvas: Canvas) {
        for (s in sparks) {
            val alpha = ((1f - s.age / s.lifetime) * 255).toInt().coerceIn(0, 255)
            fillPaint.color = withAlpha(s.color, alpha)
            canvas.drawRect(s.x, s.y, s.x + s.size, s.y + s.size, fillPaint)
        }
        for (t in texts) {
            val progress = (t.age / t.lifetime).coerceIn(0f, 1f)
            val alpha = ((1f - progress.pow(1.6f)) * 255).toInt().coerceIn(0, 255)
            strokePaint.alpha = alpha
            textPaint.color = withAlpha(t.color, alpha)
            canvas.drawText(t.text, t.x, t.y, strokePaint)
            canvas.drawText(t.text, t.x, t.y, textPaint)
        }
    }

    /** Drawn in screen coordinates after camera.restore(). */
    fun drawScreen(canvas: Canvas) {
        for (r in rewards) {
            if (r.delay > 0f) continue
            val u = (r.age / r.duration).coerceIn(0f, 1f)
            // Ease-in-out cubic along quadratic Bezier curve.
            val t = u * u * (3f - 2f * u)
            val inv = 1f - t
            val x = inv * inv * r.startX + 2 * inv * t * r.ctrlX + t * t * r.endX
            val y = inv * inv * r.startY + 2 * inv * t * r.ctrlY + t * t * r.endY
            val size = (22f * (1f - 0.35f * u)).coerceAtLeast(10f)

            when (r.icon) {
                HudIcon.STAR -> drawPixelStar(canvas, x, y, size)
                HudIcon.GEM -> drawPixelGem(canvas, x, y, size)
                HudIcon.COIN -> drawPixelCoin(canvas, x, y, size * 0.85f)
            }
        }
    }

    private fun drawPixelStar(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val h = s * 0.5f
        fillPaint.color = 0xFF0E1630.toInt()
        canvas.drawRect(cx - h * 0.55f, cy - h - 2f, cx + h * 0.55f, cy + h + 2f, fillPaint)
        canvas.drawRect(cx - h - 2f, cy - h * 0.55f, cx + h + 2f, cy + h * 0.55f, fillPaint)
        fillPaint.color = 0xFFFFD54A.toInt()
        canvas.drawRect(cx - h * 0.4f, cy - h, cx + h * 0.4f, cy + h, fillPaint)
        canvas.drawRect(cx - h, cy - h * 0.4f, cx + h, cy + h * 0.4f, fillPaint)
        fillPaint.color = 0xFFFFF59D.toInt()
        canvas.drawRect(cx - h * 0.25f, cy - h * 0.25f, cx + h * 0.25f, cy + h * 0.25f, fillPaint)
    }

    private fun drawPixelGem(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val h = s * 0.5f
        fillPaint.color = 0xFF0E1630.toInt()
        canvas.drawRect(cx - h * 0.7f - 2f, cy - h * 0.5f - 2f, cx + h * 0.7f + 2f, cy + h * 0.5f + 2f, fillPaint)
        fillPaint.color = 0xFF29D3FF.toInt()
        canvas.drawRect(cx - h * 0.45f, cy - h, cx + h * 0.45f, cy + h, fillPaint)
        canvas.drawRect(cx - h * 0.8f, cy - h * 0.4f, cx + h * 0.8f, cy + h * 0.4f, fillPaint)
        fillPaint.color = 0xFFB8F3FF.toInt()
        canvas.drawRect(cx - h * 0.35f, cy - h * 0.65f, cx, cy - h * 0.1f, fillPaint)
    }

    private fun drawPixelCoin(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val h = s * 0.5f
        fillPaint.color = 0xFF7A4E00.toInt()
        canvas.drawRect(cx - h, cy - h, cx + h, cy + h, fillPaint)
        fillPaint.color = 0xFFFFC107.toInt()
        canvas.drawRect(cx - h + 3f, cy - h + 3f, cx + h - 3f, cy + h - 3f, fillPaint)
        fillPaint.color = 0xFFFFF176.toInt()
        canvas.drawRect(cx - 2f, cy - h + 5f, cx + 2f, cy + h - 5f, fillPaint)
    }
}
