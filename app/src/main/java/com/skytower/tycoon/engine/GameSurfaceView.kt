package com.skytower.tycoon.engine

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.skytower.tycoon.simulation.GameEvent

/**
 * Full-screen 60 FPS 2D game world hosted inside Jetpack Compose via AndroidView.
 * Handles inertial pan, focal pinch-to-zoom (0.6x..2.0x) and exact Screen -> World tap dispatch.
 */
@SuppressLint("ViewConstructor")
class GameSurfaceView(
    context: Context,
    private val bridge: WorldBridge,
) : SurfaceView(context), SurfaceHolder.Callback, GameLoopThread.Game {

    val camera = Camera2D()

    private val background = ParallaxBackground()
    private val towerRenderer = TowerRenderer()
    private val citizenAI = CitizenAI()
    private val particles = ParticleSystem()

    private val fpsPaint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.MONOSPACE
        textSize = 24f
        color = 0xAAFFFFFF.toInt()
    }

    private var loopThread: GameLoopThread? = null
    private var cameraInitialized = false
    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                camera.stopInertia()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                camera.zoomAt(detector.scaleFactor, detector.focusX, detector.focusY)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        },
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                camera.stopInertia()
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (!isScaling) {
                    camera.panByScreen(-distanceX, -distanceY)
                }
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float,
            ): Boolean {
                if (!isScaling) {
                    camera.fling(velocityX, velocityY)
                }
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                handleTap(e.x, e.y)
                return true
            }
        },
    )

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    /** Smoothly re-centers camera on a specific floor (used by My Rooms "FIX / Go" button). */
    fun focusOnFloor(floorIndex: Int) {
        val slots = synchronized(bridge.world.lock) { bridge.world.floors.firstOrNull()?.slots?.size ?: 4 }
        camera.lookAt(TowerLayout.buildingCenterX(slots), TowerLayout.floorTop(floorIndex) + TowerLayout.FLOOR_H / 2f)
    }

    private fun handleTap(screenX: Float, screenY: Float) {
        val wx = camera.screenToWorldX(screenX)
        val wy = camera.screenToWorldY(screenY)
        val hit: TowerLayout.Hit?
        val existingRoomId: Long?
        synchronized(bridge.world.lock) {
            hit = TowerLayout.hitTest(bridge.world, wx, wy)
            existingRoomId = if (hit is TowerLayout.Hit.Slot) {
                bridge.world.roomAt(hit.floorIndex, hit.slotIndex)?.id
            } else {
                null
            }
        }
        when (hit) {
            is TowerLayout.Hit.Slot -> {
                if (existingRoomId != null) {
                    Log.d(TAG, "Tapped room id=$existingRoomId at (${hit.floorIndex}, ${hit.slotIndex})")
                    bridge.onRoomTapped(existingRoomId)
                } else {
                    Log.d(TAG, "Tapped empty slot (${hit.floorIndex}, ${hit.slotIndex})")
                    bridge.onEmptySlotTapped(hit.floorIndex, hit.slotIndex)
                }
            }
            TowerLayout.Hit.Crane -> bridge.onCraneTapped()
            TowerLayout.Hit.Dig -> bridge.onDigTapped()
            null -> Unit
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        startLoopIfNeeded()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val slots = synchronized(bridge.world.lock) { bridge.world.floors.firstOrNull()?.slots?.size ?: 4 }
        val worldWidth = TowerLayout.buildingRight(slots) + TowerLayout.MARGIN_X * 2f
        camera.setViewport(width, height, worldWidth)
        updateCameraBounds()
        if (!cameraInitialized) {
            cameraInitialized = true
            camera.lookAt(TowerLayout.buildingCenterX(slots), -TowerLayout.FLOOR_H * 0.45f)
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        stopLoop()
    }

    private fun startLoopIfNeeded() {
        if (loopThread != null) return
        loopThread = GameLoopThread(holder, this).also { it.startLoop() }
    }

    fun stopLoop() {
        loopThread?.stopLoop()
        loopThread = null
    }

    private fun updateCameraBounds() {
        val b = synchronized(bridge.world.lock) {
            val slots = bridge.world.floors.firstOrNull()?.slots?.size ?: 4
            TowerLayout.worldBounds(bridge.world, slots)
        }
        camera.setBounds(b[0], b[1], b[2], b[3])
    }

    override fun update(dt: Float) {
        updateCameraBounds()
        camera.update(dt)
        background.update(dt)
        towerRenderer.update(dt)
        citizenAI.update(dt, bridge.world, bridge.config)
        drainEvents()
        particles.update(dt)
    }

    private fun drainEvents() {
        while (true) {
            val ev = bridge.pollRenderEvent() ?: break
            when (ev) {
                is GameEvent.IncomePopup -> {
                    val wx = TowerLayout.slotCenterX(ev.slotIndex)
                    val wy = TowerLayout.floorTop(ev.floorIndex) + 18f
                    particles.spawnFloatingText(wx, wy, "+${Math.round(ev.amount)}", 0xFFFFE066.toInt())
                }
                is GameEvent.Spent -> {
                    val wx = TowerLayout.slotCenterX(ev.slotIndex)
                    val wy = TowerLayout.floorTop(ev.floorIndex) + 20f
                    particles.spawnFloatingText(wx, wy, "-${Math.round(ev.amount)}", 0xFFFF7B7B.toInt())
                }
                is GameEvent.RoomCompleted -> {
                    val wx = TowerLayout.slotCenterX(ev.slotIndex)
                    val wy = TowerLayout.floorTop(ev.floorIndex) + TowerLayout.FLOOR_H * 0.5f
                    particles.spawnBuildBurst(wx, wy)
                    particles.spawnFloatingText(wx, wy - 12f, if (ev.upgraded) "LV UP!" else "DONE!", 0xFF66E28F.toInt())
                }
                is GameEvent.QuestRewarded -> {
                    particles.spawnQuestCelebration(camera.viewportW.toFloat(), camera.viewportH.toFloat(), 7, 6)
                }
                is GameEvent.LevelUp -> {
                    particles.spawnQuestCelebration(camera.viewportW.toFloat(), camera.viewportH.toFloat(), 10, 4)
                }
            }
        }
    }

    override fun draw(canvas: Canvas) {
        val slots: Int
        val now = System.currentTimeMillis()
        synchronized(bridge.world.lock) {
            slots = bridge.world.floors.firstOrNull()?.slots?.size ?: 4
            background.draw(canvas, camera, TowerLayout.buildingCenterX(slots))

            canvas.save()
            camera.applyTo(canvas)
            towerRenderer.draw(canvas, bridge.world, bridge.config, bridge.placementTypeId, now)
            citizenAI.draw(canvas)
            particles.drawWorld(canvas)
            canvas.restore()
        }

        // Screen-space celebration particles (stars & gems flying to HUD corners)
        particles.drawScreen(canvas)
    }

    companion object {
        private const val TAG = "GameSurfaceView"
    }
}
