package com.traffic.escape.compat

import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiButtonPressState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UiButtonPressStateTest {
    @Test
    fun `expanded touch bounds activate their associated visual control`() {
        val state = UiButtonPressState()
        val visualBounds = UiBounds(20f, 30f, 60f, 28f)
        val touchBounds = UiBounds(0f, 0f, 100f, 88f)

        assertTrue(state.press(0, visualBounds, 10f, 40f, touchBounds))
        assertTrue(state.isPressed(visualBounds))
        assertTrue(state.drag(0, 11f, 41f))
        assertEquals(visualBounds, state.release(0, 11f, 41f))
        assertFalse(state.isPressed(visualBounds))
    }

    @Test
    fun `button activates only when the original pointer releases inside its target`() {
        val state = UiButtonPressState()
        val bounds = UiBounds(10f, 20f, 44f, 44f)

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertTrue(state.isPressed(bounds))
        assertTrue(state.drag(0, 60f, 30f))
        assertFalse(state.isPressed(bounds))
        assertNull(state.release(0, 60f, 30f))

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertTrue(state.drag(0, 60f, 30f))
        assertTrue(state.drag(0, 20f, 30f))
        assertEquals(bounds, state.release(0, 20f, 30f))
        assertFalse(state.isPressed(bounds))
    }

    @Test
    fun `button ignores another pointer and does not replace an active press`() {
        val state = UiButtonPressState()
        val bounds = UiBounds(10f, 20f, 44f, 44f)

        assertTrue(state.press(0, bounds, 20f, 30f))
        assertFalse(state.press(1, bounds, 20f, 30f))
        assertFalse(state.drag(1, 20f, 30f))
        assertNull(state.release(1, 20f, 30f))
        assertTrue(state.isPressed(bounds))
        assertEquals(bounds, state.release(0, 20f, 30f))
    }
}
