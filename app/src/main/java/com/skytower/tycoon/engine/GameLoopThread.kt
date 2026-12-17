package com.skytower.tycoon.engine

import android.graphics.Canvas
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceHolder

/**
 * Fixed 60 FPS render/update loop. Each frame: measure deltaTime, update(), draw on a locked canvas,
 * then sleep for the remainder of the 16.67 ms budget. deltaTime is clamped to avoid huge jumps after
 * the app was paused or the thread was starved.
 */
class GameLoopThread(
    private val holder: SurfaceHolder,
    private val game: Game,
) : Thread("GameLoop") {

    interface Game {
        fun update(dt: Float)
        fun draw(canvas: Canvas)
    }

    @Volatile private var running = false

    /** Smoothed frames-per-second, readable from any thread (debug overlay). */
    @Volatile var fps = 0f
        private set

    fun startLoop() {
        running = true
        start()
    }

    fun stopLoop() {
        running = false
        interrupt()
        try {
            join(500)
        } catch (_: InterruptedException) {
        }
    }

    override fun run() {
        var last = System.nanoTime()
        while (running) {
            val frameStart = System.nanoTime()
            val dt = ((frameStart - last) / 1_000_000_000.0).toFloat().coerceIn(0f, MAX_DT)
            last = frameStart
            if (dt > 0f) fps = fps * 0.9f + (1f / dt) * 0.1f

            game.update(dt)

            var canvas: Canvas? = null
            try {
                canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) holder.lockHardwareCanvas() else holder.lockCanvas()
                if (canvas != null) game.draw(canvas)
            } catch (t: Throwable) {
                Log.e(TAG, "Frame failed", t)
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: IllegalStateException) {
                        // Surface was destroyed between lock and post.
                    }
                }
            }

            val elapsedMs = (System.nanoTime() - frameStart) / 1_000_000
            val sleepMs = FRAME_MS - elapsedMs
            if (sleepMs > 0) {
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                    if (!running) break
                }
            } else {
                SystemClock.sleep(0)
            }
        }
    }

    companion object {
        private const val TAG = "GameLoop"
        const val TARGET_FPS = 60
        private const val FRAME_MS = 1000L / TARGET_FPS
        private const val MAX_DT = 0.05f
    }
}
