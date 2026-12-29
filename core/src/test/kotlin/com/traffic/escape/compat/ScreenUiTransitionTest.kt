package com.traffic.escape.compat

import com.traffic.escape.compat.ui.SCREEN_FADE_DURATION_SECONDS
import com.traffic.escape.compat.ui.LOADING_PROGRESS_START_DELAY_SECONDS
import com.traffic.escape.compat.ui.coverImageBounds
import com.traffic.escape.compat.ui.loadingProgressShouldAdvance
import com.traffic.escape.compat.ui.screenFadeOverlayAlpha
import com.traffic.escape.compat.screens.levelLoadingShouldComplete
import com.traffic.escape.compat.screens.smoothLevelLoadingProgress
import com.traffic.escape.compat.screens.smoothStartupProgress
import com.traffic.escape.compat.screens.advanceStartupBackdropAlpha
import com.traffic.escape.compat.screens.splashShouldTransition
import com.traffic.escape.compat.screens.startupLoadingOverallProgress
import com.traffic.escape.compat.screens.startupLoadingShouldComplete
import com.traffic.escape.compat.screens.StartupLoadingProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenUiTransitionTest {
    @Test
    fun `screen fade completes over a short bounded interval`() {
        assertEquals(1f, screenFadeOverlayAlpha(0f))
        assertEquals(0.5f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS / 2f))
        assertEquals(0f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS))
        assertEquals(0f, screenFadeOverlayAlpha(SCREEN_FADE_DURATION_SECONDS * 2f))
        assertEquals(1f, screenFadeOverlayAlpha(-1f))
    }

    @Test
    fun `cover bounds preserve artwork aspect ratio and fill viewport`() {
        val bounds = coverImageBounds(390f, 844f, 1024f, 1536f)
        assertEquals(1024f / 1536f, bounds.width / bounds.height, 0.0001f)
        assertTrue(bounds.left <= 0f)
        assertTrue(bounds.right >= 390f)
        assertEquals(0f, bounds.bottom, 0.0001f)
        assertEquals(844f, bounds.top, 0.0001f)
    }

    @Test
    fun `splash transitions as soon as startup assets are ready without a fixed wait`() {
        assertFalse(splashShouldTransition(startupAssetsReady = false))
        assertTrue(splashShouldTransition(startupAssetsReady = true))
    }

    @Test
    fun `startup progress uses weighted completed work and never completes early`() {
        assertEquals(0f, startupLoadingOverallProgress(StartupLoadingProgress(0f, 0f, 0f)))
        assertEquals(
            0.2f,
            startupLoadingOverallProgress(StartupLoadingProgress(0.5f, 0f, 0f)),
            0.0001f
        )
        assertEquals(
            0.8f,
            startupLoadingOverallProgress(StartupLoadingProgress(1f, 1f, 0f)),
            0.0001f
        )
        assertEquals(
            1f,
            startupLoadingOverallProgress(StartupLoadingProgress(1.2f, 1f, 1f)),
            0.0001f
        )
        assertEquals(
            0.99f,
            startupLoadingOverallProgress(StartupLoadingProgress(1f, 1f, 1f, "load error")),
            0.0001f
        )
        assertFalse(loadingProgressShouldAdvance(0f))
        assertFalse(loadingProgressShouldAdvance(LOADING_PROGRESS_START_DELAY_SECONDS - 0.01f))
        assertTrue(loadingProgressShouldAdvance(LOADING_PROGRESS_START_DELAY_SECONDS))
        assertEquals(0f, smoothStartupProgress(0f, 1f, 0f))
        assertEquals(0.1f, smoothStartupProgress(0f, 0.8f, 0.1f), 0.0001f)
        assertEquals(0.1f, smoothStartupProgress(0f, 1f, 1f), 0.0001f)
        assertEquals(0.4f, smoothStartupProgress(0.4f, 0.2f, 0.1f), 0.0001f)
        assertFalse(startupLoadingShouldComplete(10f, StartupLoadingProgress(1f, 1f, 0f)))
        assertFalse(startupLoadingShouldComplete(10f, StartupLoadingProgress(1f, 1f, 1f, "load error")))
        assertFalse(startupLoadingShouldComplete(0.44f, StartupLoadingProgress(1f, 1f, 1f)))
        assertTrue(startupLoadingShouldComplete(0.45f, StartupLoadingProgress(1f, 1f, 1f)))
    }

    @Test
    fun `startup artwork fades in smoothly once it becomes available`() {
        assertEquals(0f, advanceStartupBackdropAlpha(0f, 0f))
        assertTrue(advanceStartupBackdropAlpha(0f, 1f / 60f) in 0f..0.11f)
        assertEquals(0.5f, advanceStartupBackdropAlpha(0.5f, 0f))
        assertEquals(1f, generateSequence(0f) { advanceStartupBackdropAlpha(it, 1f / 60f) }
            .drop(10)
            .first())
    }

    @Test
    fun `level loading progress advances from empty at a bounded rate`() {
        assertEquals(0f, smoothLevelLoadingProgress(0f, 1f, 0f))
        assertEquals(0.1f, smoothLevelLoadingProgress(0f, 1f, 0.1f), 0.0001f)
        assertEquals(0.4f, smoothLevelLoadingProgress(0.4f, 0.2f, 0.1f), 0.0001f)
        assertEquals(0.5f, smoothLevelLoadingProgress(0.4f, 1f, 1f))
        assertEquals(0.1f, smoothLevelLoadingProgress(0f, 1f, 0.25f))
        assertEquals(0.1f, smoothLevelLoadingProgress(0f, 1f, 1f))
    }

    @Test
    fun `level loading reaches visible completion before transition`() {
        assertFalse(levelLoadingShouldComplete(prepared = false, visibleProgress = 1f))
        assertFalse(levelLoadingShouldComplete(prepared = true, visibleProgress = 0.99f))
        assertTrue(levelLoadingShouldComplete(prepared = true, visibleProgress = 1f))
    }
}
