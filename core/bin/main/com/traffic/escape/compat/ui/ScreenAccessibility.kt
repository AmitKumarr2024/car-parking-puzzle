package com.traffic.escape.compat.ui

enum class AccessibilityControlRole {
    TEXT,
    BUTTON,
    SWITCH,
    SLIDER
}

data class ScreenAccessibilityControl(
    val label: String,
    val bounds: UiBounds,
    val role: AccessibilityControlRole = AccessibilityControlRole.BUTTON,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val value: Float? = null
)

data class ScreenAccessibilitySnapshot(
    val worldWidth: Float,
    val worldHeight: Float,
    val controls: List<ScreenAccessibilityControl>
) {
    fun controlIndexAtWorldPoint(x: Float, y: Float): Int? =
        controls.indices.lastOrNull { controls[it].bounds.contains(x, y) }
}

object ScreenAccessibilityRegistry {
    private val lock = Any()

    @Volatile
    private var current = ScreenAccessibilitySnapshot(1f, 1f, emptyList())
    private var changeListener: (() -> Unit)? = null

    fun snapshot(): ScreenAccessibilitySnapshot = current

    fun setChangeListener(listener: (() -> Unit)?) {
        synchronized(lock) {
            changeListener = listener
        }
        listener?.invoke()
    }

    fun publish(controls: List<ScreenAccessibilityControl>, worldWidth: Float, worldHeight: Float) {
        require(worldWidth > 0f && worldHeight > 0f) {
            "Accessibility viewport dimensions must be positive."
        }
        controls.forEach { control ->
            require(control.label.isNotBlank()) { "Accessibility labels must not be blank." }
            require(control.bounds.width > 0f && control.bounds.height > 0f) {
                "Accessibility control bounds must be positive."
            }
            require(control.value == null || control.value in 0f..1f) {
                "Accessibility slider values must be between zero and one."
            }
        }

        val listener = synchronized(lock) {
            val previous = current
            if (
                previous.worldWidth == worldWidth &&
                previous.worldHeight == worldHeight &&
                previous.controls == controls
            ) {
                return
            }
            current = ScreenAccessibilitySnapshot(worldWidth, worldHeight, controls.toList())
            changeListener
        }
        listener?.invoke()
    }
}
