package com.skytower.tycoon.engine

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.exp

/**
 * 2D camera with inertial panning and focal pinch-zoom (0.6x .. 2.0x).
 * Touch callbacks arrive on the UI thread while update()/apply() run on the game thread,
 * so every method is synchronized on the camera instance.
 *
 * Effective scale = baseScale * zoom, where baseScale makes the tower width fit the screen at zoom 1x.
 */
class Camera2D {
    var x = 0f; private set
    var y = 0f; private set
    var zoom = 1f; private set
    var viewportW = 1; private set
    var viewportH = 1; private set
    var baseScale = 1f; private set

    private var velX = 0f
    private var velY = 0f
    private var minX = -Float.MAX_VALUE
    private var minY = -Float.MAX_VALUE
    private var maxX = Float.MAX_VALUE
    private var maxY = Float.MAX_VALUE

    val scale: Float get() = baseScale * zoom

    @Synchronized
    fun setViewport(width: Int, height: Int, worldWidthToFit: Float) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        baseScale = viewportW / worldWidthToFit
        clamp()
    }

    @Synchronized
    fun setBounds(left: Float, top: Float, right: Float, bottom: Float) {
        minX = left; minY = top; maxX = right; maxY = bottom
        clamp()
    }

    @Synchronized
    fun lookAt(worldX: Float, worldY: Float) {
        x = worldX; y = worldY; velX = 0f; velY = 0f
        clamp()
    }

    // ---------------------------------------------------------------- coordinate conversion

    @Synchronized
    fun screenToWorldX(sx: Float): Float = (sx - viewportW / 2f) / scale + x

    @Synchronized
    fun screenToWorldY(sy: Float): Float = (sy - viewportH / 2f) / scale + y

    @Synchronized
    fun worldToScreenX(wx: Float): Float = (wx - x) * scale + viewportW / 2f

    @Synchronized
    fun worldToScreenY(wy: Float): Float = (wy - y) * scale + viewportH / 2f

    // ---------------------------------------------------------------- gestures

    @Synchronized
    fun stopInertia() {
        velX = 0f; velY = 0f
    }

    /** Drag by a screen-space delta (finger moved by dx, dy pixels). */
    @Synchronized
    fun panByScreen(dx: Float, dy: Float) {
        x -= dx / scale
        y -= dy / scale
        clamp()
    }

    /** Fling velocity in screen px/s from GestureDetector. */
    @Synchronized
    fun fling(vxScreen: Float, vyScreen: Float) {
        velX = -vxScreen / scale
        velY = -vyScreen / scale
    }

    /** Multiplies zoom by [factor] while keeping the world point under the focus pixel fixed. */
    @Synchronized
    fun zoomAt(factor: Float, focusX: Float, focusY: Float) {
        val beforeX = (focusX - viewportW / 2f) / scale + x
        val beforeY = (focusY - viewportH / 2f) / scale + y
        zoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        x = beforeX - (focusX - viewportW / 2f) / scale
        y = beforeY - (focusY - viewportH / 2f) / scale
        clamp()
    }

    // ---------------------------------------------------------------- frame

    @Synchronized
    fun update(dt: Float) {
        if (abs(velX) < 1f && abs(velY) < 1f) {
            velX = 0f; velY = 0f
            return
        }
        x += velX * dt
        y += velY * dt
        val decay = exp(-FRICTION * dt)
        velX *= decay
        velY *= decay
        val bx = x; val by = y
        clamp()
        if (bx != x) velX = 0f
        if (by != y) velY = 0f
    }

    /** Applies the world->screen transform. Caller must save()/restore() the canvas. */
    @Synchronized
    fun applyTo(canvas: Canvas) {
        canvas.translate(viewportW / 2f, viewportH / 2f)
        canvas.scale(scale, scale)
        canvas.translate(-x, -y)
    }

    /** Transform for a parallax layer: moves [factor] times as fast as the world. */
    @Synchronized
    fun applyParallax(canvas: Canvas, factor: Float, anchorX: Float, anchorY: Float) {
        canvas.translate(viewportW / 2f, viewportH / 2f)
        canvas.scale(scale, scale)
        canvas.translate(-(anchorX + (x - anchorX) * factor), -(anchorY + (y - anchorY) * factor))
    }

    private fun clamp() {
        val halfW = viewportW / 2f / scale
        val halfH = viewportH / 2f / scale
        x = if (maxX - minX <= halfW * 2) (minX + maxX) / 2f else x.coerceIn(minX + halfW, maxX - halfW)
        y = if (maxY - minY <= halfH * 2) (minY + maxY) / 2f else y.coerceIn(minY + halfH, maxY - halfH)
    }

    companion object {
        const val MIN_ZOOM = 0.6f
        const val MAX_ZOOM = 2.0f
        private const val FRICTION = 4.5f
    }
}
