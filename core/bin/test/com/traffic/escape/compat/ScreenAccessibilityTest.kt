package com.traffic.escape.compat

import com.traffic.escape.compat.ui.AccessibilityControlRole
import com.traffic.escape.compat.ui.ScreenAccessibilityControl
import com.traffic.escape.compat.ui.ScreenAccessibilityRegistry
import com.traffic.escape.compat.ui.ScreenAccessibilitySnapshot
import com.traffic.escape.compat.ui.UiBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ScreenAccessibilityTest {
    @Test
    fun `registry publishes labeled text buttons switches and slider values`() {
        val controls = listOf(
            ScreenAccessibilityControl(
                label = "Game status",
                bounds = UiBounds(0f, 0f, 100f, 20f),
                role = AccessibilityControlRole.TEXT
            ),
            ScreenAccessibilityControl(
                label = "Pause game",
                bounds = UiBounds(0f, 30f, 44f, 44f)
            ),
            ScreenAccessibilityControl(
                label = "Music",
                bounds = UiBounds(50f, 30f, 44f, 44f),
                role = AccessibilityControlRole.SWITCH,
                checked = true
            ),
            ScreenAccessibilityControl(
                label = "Music volume",
                bounds = UiBounds(0f, 80f, 100f, 44f),
                role = AccessibilityControlRole.SLIDER,
                value = 0.6f
            )
        )

        try {
            ScreenAccessibilityRegistry.publish(controls, 200f, 400f)

            val snapshot = ScreenAccessibilityRegistry.snapshot()
            assertEquals(200f, snapshot.worldWidth)
            assertEquals(400f, snapshot.worldHeight)
            assertEquals(controls, snapshot.controls)
        } finally {
            ScreenAccessibilityRegistry.publish(emptyList(), 1f, 1f)
        }
    }

    @Test
    fun `registry rejects blank labels and invalid slider values`() {
        assertFailsWith<IllegalArgumentException> {
            ScreenAccessibilityRegistry.publish(
                listOf(ScreenAccessibilityControl("", UiBounds(0f, 0f, 10f, 10f))),
                100f,
                100f
            )
        }
        assertFailsWith<IllegalArgumentException> {
            ScreenAccessibilityRegistry.publish(
                listOf(
                    ScreenAccessibilityControl(
                        "Volume",
                        UiBounds(0f, 0f, 10f, 10f),
                        role = AccessibilityControlRole.SLIDER,
                        value = 2f
                    )
                ),
                100f,
                100f
            )
        }
        ScreenAccessibilityRegistry.publish(emptyList(), 1f, 1f)
    }

    @Test
    fun `touch exploration hit testing selects the topmost control and ignores gaps`() {
        val snapshot = ScreenAccessibilitySnapshot(
            worldWidth = 100f,
            worldHeight = 100f,
            controls = listOf(
                ScreenAccessibilityControl("Background action", UiBounds(10f, 10f, 50f, 50f)),
                ScreenAccessibilityControl("Top action", UiBounds(20f, 20f, 30f, 30f))
            )
        )

        assertEquals(1, snapshot.controlIndexAtWorldPoint(30f, 30f))
        assertEquals(null, snapshot.controlIndexAtWorldPoint(80f, 80f))
    }
}
