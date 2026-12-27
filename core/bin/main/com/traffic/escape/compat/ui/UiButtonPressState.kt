package com.traffic.escape.compat.ui

class UiButtonPressState {
    private var activePointer = -1
    private var activeBounds: UiBounds? = null
    private var activeHitBounds: UiBounds? = null
    private var pointerInside = false

    fun press(
        pointer: Int,
        bounds: UiBounds,
        x: Float,
        y: Float,
        hitBounds: UiBounds = bounds
    ): Boolean {
        if (activeBounds != null || !hitBounds.contains(x, y)) return false
        activePointer = pointer
        activeBounds = bounds
        activeHitBounds = hitBounds
        pointerInside = true
        return true
    }

    fun drag(pointer: Int, x: Float, y: Float): Boolean {
        val bounds = activeHitBounds ?: return false
        if (pointer != activePointer) return false
        pointerInside = bounds.contains(x, y)
        return true
    }

    fun release(pointer: Int, x: Float, y: Float): UiBounds? {
        val bounds = activeBounds ?: return null
        if (pointer != activePointer) return null
        val hitBounds = activeHitBounds ?: return null
        val released = bounds.takeIf { pointerInside && hitBounds.contains(x, y) }
        cancel()
        return released
    }

    fun isPressed(bounds: UiBounds): Boolean =
        activeBounds == bounds && pointerInside

    fun cancel() {
        activePointer = -1
        activeBounds = null
        activeHitBounds = null
        pointerInside = false
    }
}
