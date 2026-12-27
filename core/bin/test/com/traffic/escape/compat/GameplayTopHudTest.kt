package com.traffic.escape.compat

import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameplayTopHud
import com.traffic.escape.compat.ui.GameplayTopHudLayout
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.formatLevelNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameplayTopHudTest {
    @Test
    fun `stacked artwork fits responsive layouts without clipping or overlap`() {
        listOf(
            320f to 720f,
            390f to 844f,
            720f to 1600f,
            900f to 500f
        ).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(screen)
            val hud = GameplayTopHudLayout.create(controls.headerBounds)
            val scale = hud.pauseArtwork.width / GameplayTopHudLayout.PAUSE_WIDTH
            val groups = listOf(
                hud.pauseArtwork,
                hud.movesPanel,
                hud.levelShield,
                hud.carsPanel,
                hud.restartArtwork
            )

            assertEquals(width / 2f, hud.levelShield.left + hud.levelShield.width / 2f, 0.01f)
            assertEquals(
                hud.movesPanel.left + hud.movesPanel.width / 2f,
                hud.movesCounter.left + hud.movesCounter.width / 2f,
                0.01f
            )
            assertEquals(
                hud.levelShield.left + hud.levelShield.width / 2f,
                hud.levelCounter.left + hud.levelCounter.width / 2f,
                0.01f
            )
            assertEquals(
                hud.carsPanel.left + hud.carsPanel.width / 2f,
                hud.carsCounter.left + hud.carsCounter.width / 2f,
                0.01f
            )
            assertEquals(height, hud.levelShield.top, 0.01f)
            assertEquals(
                GameplayTopHudLayout.ASPECT_RATIO,
                hud.artwork.width / hud.artwork.height,
                0.001f
            )
            assertEquals(
                GameplayTopHudLayout.PAUSE_WIDTH / GameplayTopHudLayout.PANEL_HEIGHT,
                hud.pauseArtwork.width / hud.pauseArtwork.height,
                0.001f
            )
            assertEquals(
                GameplayTopHudLayout.LEVEL_WIDTH / GameplayTopHudLayout.LEVEL_HEIGHT,
                hud.levelShield.width / hud.levelShield.height,
                0.001f
            )
            assertEquals(
                GameplayTopHudLayout.PANEL_HEIGHT * GameplayTopHudLayout.PANEL_HEIGHT_SCALE * scale,
                hud.movesPanel.height,
                0.01f
            )
            assertEquals(hud.movesPanel.height, hud.carsPanel.height, 0.01f)
            groups.forEach { bounds ->
                assertTrue(bounds.left >= -0.01f)
                assertTrue(bounds.right <= width + 0.01f)
                assertTrue(bounds.bottom >= screen.boardTop + maxOf(6f, height * 0.01f) - 0.01f)
            }
            groups.zipWithNext().forEach { (left, right) ->
                assertTrue(left.right <= right.left + 0.01f)
            }
            assertTrue(hud.artwork.left >= 0f)
            assertTrue(hud.artwork.right <= width)
            assertTrue(hud.artwork.bottom >= screen.boardTop + maxOf(6f, height * 0.01f) - 0.01f)
            listOf(hud.movesCounter to hud.movesPanel, hud.levelCounter to hud.levelShield,
                hud.carsCounter to hud.carsPanel, hud.stars to hud.levelShield).forEach {
                (inner, outer) ->
                assertTrue(inner.left >= outer.left)
                assertTrue(inner.right <= outer.right)
                assertTrue(inner.bottom >= outer.bottom)
                assertTrue(inner.top <= outer.top)
            }
            listOf(controls.pause, controls.restart).forEach { target ->
                assertTrue(target.left >= 0f && target.right <= width)
                assertTrue(target.bottom >= 0f && target.top <= height)
                assertTrue(target.width >= 44f && target.height >= 44f)
            }
            assertTrue(controls.pause.right < controls.restart.left)
        }
    }

    @Test
    fun `dynamic level numbers retain all digits`() {
        assertEquals("03", formatLevelNumber("level-3"))
        assertEquals("101", formatLevelNumber("level-101"))
        assertEquals("130", formatLevelNumber("level-130"))
    }

    @Test
    fun `stacked HUD assets are registered with original dimensions`() {
        val expected = listOf(
            Triple("gameplay-top-hud-pause", GameplayTopHud.PAUSE_ART_PATH, 267 to 252),
            Triple("gameplay-top-hud-moves", GameplayTopHud.MOVES_ART_PATH, 524 to 252),
            Triple("gameplay-top-hud-level", GameplayTopHud.LEVEL_ART_PATH, 422 to 288),
            Triple("gameplay-top-hud-cars", GameplayTopHud.CARS_ART_PATH, 519 to 252),
            Triple("gameplay-top-hud-restart", GameplayTopHud.RESTART_ART_PATH, 298 to 252),
            Triple("gameplay-top-hud-star", GameplayTopHud.STAR_ART_PATH, 64 to 44)
        )

        expected.forEach { (id, path, size) ->
            val sprite = UiAssetCatalog.sprite(id)
            assertEquals(path, sprite.path)
            assertEquals(size.first, sprite.width)
            assertEquals(size.second, sprite.height)
        }
        assertEquals(6, GameplayTopHud.ART_PATHS.size)
        assertTrue(GameplayTopHud.ART_PATHS.none { it.contains("top_complete") })
    }
}
