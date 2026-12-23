package com.traffic.escape.compat

import com.traffic.escape.compat.ui.HINT_ARROW_ANIMATION_PERIOD
import com.traffic.escape.compat.ui.hintArrowAnimationProgress
import com.traffic.escape.compat.ui.hintMotionLineStartDistance
import kotlin.test.Test
import kotlin.test.assertEquals

class HintArrowAnimationTest {
    @Test
    fun `motion lines progress slowly and repeat from the car`() {
        assertEquals(0f, hintArrowAnimationProgress(0f), 0.0001f)
        assertEquals(0.5f, hintArrowAnimationProgress(HINT_ARROW_ANIMATION_PERIOD / 2f), 0.0001f)
        assertEquals(0f, hintArrowAnimationProgress(HINT_ARROW_ANIMATION_PERIOD), 0.0001f)
    }

    @Test
    fun `four motion lines span the car to arrow tail path and loop forward`() {
        val pathLength = 1.04f
        val lineLength = 0.2f
        val lineSpacing = 0.28f

        assertEquals(0f, hintMotionLineStartDistance(0, 0f, pathLength, lineSpacing, lineLength), 0.0001f)
        assertEquals(0.84f, hintMotionLineStartDistance(3, 0f, pathLength, lineSpacing, lineLength), 0.0001f)
        assertEquals(0.28f, hintMotionLineStartDistance(0, 0.25f, pathLength, lineSpacing, lineLength), 0.0001f)
        assertEquals(0f, hintMotionLineStartDistance(3, 0.25f, pathLength, lineSpacing, lineLength), 0.0001f)
        assertEquals(0f, hintMotionLineStartDistance(0, 1f, pathLength, lineSpacing, lineLength), 0.0001f)
    }
}
