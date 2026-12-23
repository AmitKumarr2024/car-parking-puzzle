package com.traffic.escape.compat

import com.traffic.escape.compat.screens.GameplayInputTarget
import com.traffic.escape.compat.screens.PointerCapture
import com.traffic.escape.compat.screens.resolveGameplayInputTarget
import com.traffic.escape.compat.ui.GameControl
import com.traffic.escape.compat.ui.GameControlsLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameplayInputRoutingTest {
    @Test
    fun `vehicle takes priority over a HUD control under the same point`() {
        val controls = GameControlsLayout.create(400f, 800f)
        val x = controls.pause.left + controls.pause.width / 2f
        val y = controls.pause.bottom + controls.pause.height / 2f
        val control = controls.activeControlAt(x, y)

        assertEquals(
            GameplayInputTarget.Vehicle("car"),
            resolveGameplayInputTarget(control, "car")
        )
    }

    @Test
    fun `HUD control remains active when no vehicle is under the point`() {
        assertEquals(
            GameplayInputTarget.Control(GameControl.Pause),
            resolveGameplayInputTarget(GameControl.Pause, null)
        )
    }

    @Test
    fun `empty space does not resolve to a gameplay target`() {
        assertNull(resolveGameplayInputTarget(null, null))
        assertEquals(
            GameplayInputTarget.Vehicle("car"),
            resolveGameplayInputTarget(null, "car")
        )
    }

    @Test
    fun `pointer capture ignores extra pointers and releases only its owner`() {
        val capture = PointerCapture()

        assertTrue(capture.capture(4))
        assertFalse(capture.capture(7))
        assertTrue(capture.owns(4))
        assertFalse(capture.owns(7))
        assertFalse(capture.release(7))
        assertTrue(capture.isCaptured)
        assertTrue(capture.release(4))
        assertFalse(capture.isCaptured)
    }

    @Test
    fun `cancellation clears a captured pointer for screen transition and resume`() {
        val capture = PointerCapture()

        assertTrue(capture.capture(2))
        capture.cancel()

        assertFalse(capture.isCaptured)
        assertNull(capture.activePointerId)
        assertTrue(capture.capture(9))
        assertIs<GameplayInputTarget.Vehicle>(
            resolveGameplayInputTarget(GameControl.Restart, "underlying-car")
        )
    }
}
