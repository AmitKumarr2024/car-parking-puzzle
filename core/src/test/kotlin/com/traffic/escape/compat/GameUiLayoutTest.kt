package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.nextCounterPulse
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.formatHintBadgeCount
import com.traffic.escape.compat.ui.formatLevelNumber
import com.traffic.escape.compat.ui.fitHudTextScale
import com.traffic.escape.compat.ui.textFitScale
import com.traffic.escape.compat.ui.hintMessageBounds
import com.traffic.escape.compat.ui.wrapHintMessage
import com.traffic.escape.compat.screens.HintBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameUiLayoutTest {
    @Test
    fun `hint budget runs out and refills when the level restarts`() {
        val budget = HintBudget()

        assertEquals(3, budget.remaining)
        assertTrue(budget.consume())
        assertTrue(budget.consume())
        assertTrue(budget.consume())
        assertEquals(0, budget.remaining)
        assertFalse(budget.consume())

        budget.refill()

        assertEquals(3, budget.remaining)
    }

    @Test
    fun `hint badge count formats single double and capped values`() {
        assertEquals("3", formatHintBadgeCount(3))
        assertEquals("10", formatHintBadgeCount(10))
        assertEquals("99", formatHintBadgeCount(99))
        assertEquals("99+", formatHintBadgeCount(100))
    }

    @Test
    fun `screen text scale fits both width and height without changing fitting text`() {
        assertEquals(1f, textFitScale(90f, 18f, 100f, 24f))
        assertEquals(0.5f, textFitScale(200f, 40f, 100f, 30f))
        assertEquals(0.25f, textFitScale(200f, 40f, 100f, 10f))
    }

    @Test
    fun `reduced motion suppresses decorative gameplay counter pulses`() {
        assertEquals(0f, nextCounterPulse(2, 3, 0.1f, 0.016f, motionEnabled = false))
        assertTrue(nextCounterPulse(2, 3, 0f, 0.016f, motionEnabled = true) > 0f)
        assertTrue(nextCounterPulse(2, 2, 0.2f, 0.05f, motionEnabled = true) > 0f)
    }

    @Test
    fun `gameplay level number uses the active level id from one through thirty`() {
        assertEquals("01", formatLevelNumber("level-1"))
        assertEquals("02", formatLevelNumber("level-2"))
        assertEquals("03", formatLevelNumber("level-3"))
        assertEquals("30", formatLevelNumber("level-30"))
        assertEquals(
            (1..100).map { it.toString().padStart(2, '0') },
            (1..100).map { formatLevelNumber("level-$it") }
        )
    }

    @Test
    fun `animated cloud sprite is available during splash preload`() {
        val cloud = UiAssetCatalog.sprite("animated-cloud")

        assertEquals("ui/clouds/animated-cloud.png", cloud.path)
        assertEquals(768, cloud.width)
        assertEquals(384, cloud.height)
        assertTrue(UiAssetCatalog.startupPreloadAssetPaths.contains(cloud.path))
    }

    @Test
    fun `victory hero sprite is registered at high resolution`() {
        val hero = UiAssetCatalog.sprite("victory-hero")

        assertEquals("ui/victory/victory-hero.png", hero.path)
        assertEquals(768, hero.width)
        assertEquals(512, hero.height)
    }

    @Test
    fun `victory time stat uses the packaged stopwatch image`() {
        val stopwatch = UiAssetCatalog.sprite("awards-icon-stopwatch")

        assertEquals(stopwatch.path, ScreenUi.VICTORY_CLOCK_ICON_PATH)
        assertEquals(85, stopwatch.width)
        assertEquals(99, stopwatch.height)
    }

    @Test
    fun `pause booster and coin button artwork is registered`() {
        val boosters = UiAssetCatalog.sprite("pause-boosters-button")
        val coin = UiAssetCatalog.sprite("pause-coin-button")

        assertEquals("ui/pause/pause-boosters-button.png", boosters.path)
        assertEquals("ui/pause/pause-coin-button.png", coin.path)
        assertEquals(950, boosters.width)
        assertEquals(200, boosters.height)
        assertEquals(950, coin.width)
        assertEquals(200, coin.height)
    }

    @Test
    fun `home hud button image backgrounds are registered`() {
        val expected = mapOf(
            "home-hud-wallet-background" to Triple(ScreenUi.HOME_HUD_WALLET_BACKGROUND_PATH, 1200, 392),
            "home-hud-events-button" to Triple(ScreenUi.HOME_HUD_EVENTS_BUTTON_PATH, 1000, 415),
            "home-hud-awards-button" to Triple(ScreenUi.HOME_HUD_AWARDS_BUTTON_PATH, 988, 413),
            "home-hud-plus-button" to Triple(ScreenUi.HOME_HUD_PLUS_BUTTON_PATH, 512, 512)
        )

        expected.forEach { (id, asset) ->
            val sprite = UiAssetCatalog.sprite(id)
            assertEquals(asset.first, sprite.path)
            assertEquals(asset.second, sprite.width)
            assertEquals(asset.third, sprite.height)
            assertTrue(sprite.path in UiAssetCatalog.assetPaths)
        }
    }

    @Test
    fun `hint messages wrap at word boundaries without losing text`() {
        val message = "Move the blocking vehicle aside before the target exits"
        val lines = wrapHintMessage(message, 14f) { it.length.toFloat() }

        assertTrue(lines.size > 1)
        assertTrue(lines.all { it.length <= 14 })
        assertEquals(message, lines.joinToString(" "))
    }

    @Test
    fun `short hint messages remain on one line`() {
        assertEquals(
            listOf("Finding hint..."),
            wrapHintMessage("Finding hint...", 24f) { it.length.toFloat() }
        )
    }

    @Test
    fun `collision message panel scales to phone screen bounds`() {
        listOf(320f to 720f, 400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val panel = hintMessageBounds(screen)

            assertTrue(panel.width <= width * 0.74f + 0.01f)
            assertTrue(panel.height <= height * 0.12f + 0.01f)
            assertEquals(3f, panel.width / panel.height, 0.001f)
            assertTrue(panel.left >= 0f && panel.right <= width)
            assertTrue(panel.bottom >= 0f && panel.top <= height)
        }
    }

    @Test
    fun `parking board stays clear of HUD and action hit regions in portrait`() {
        listOf(
            320f to 720f,
            360f to 640f,
            390f to 844f,
            411f to 915f,
            720f to 1600f
        ).forEach { (width, height) ->
            listOf(BoardSize(12, 12), BoardSize(12, 8)).forEach { boardSize ->
                val screen = GameLayout.create(width, height, boardSize)
                val controls = GameControlsLayout.create(width, height)
                val hud = GameHudLayout.create(screen, controls)
                val board = UiBounds(screen.boardLeft, screen.boardBottom, screen.boardWidth, screen.boardHeight)

                assertTrue(
                    hud.topBar.width >= width * 0.93f
                )
                assertFalse(overlaps(board, hud.topBar), "Board overlaps the unified HUD at ${width}x$height.")
                hud.reservedBounds.forEach { reserved ->
                    assertFalse(overlaps(board, reserved), "Board overlaps $reserved at ${width}x$height.")
                }
                assertTrue(board.left >= 0f && board.right <= width)
                assertTrue(board.bottom >= 0f && board.top <= height)
                assertTrue(controls.pause.width >= 44f && controls.pause.height >= 44f)
                assertTrue(controls.restart.width >= 44f && controls.restart.height >= 44f)
                assertTrue(controls.undo.width >= 44f && controls.undo.height >= 44f)
                assertTrue(controls.hint.width >= 44f && controls.hint.height >= 44f)
            }
        }
    }

    @Test
    fun `gameplay HUD fits responsive screens with only move level and car cards`() {
        listOf(
            360f to 640f,
            393f to 852f,
            320f to 720f,
            411f to 914f,
            480f to 800f,
            720f / 1.75f to 1600f / 1.75f
        ).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(screen, controls)
            val statusCards = listOf(hud.movePanel, hud.levelPanel, hud.carsPanel)

            assertEquals(controls.pause.left, hud.topBar.left)
            assertEquals(controls.restart.right, hud.topBar.right)
            assertEquals(controls.pause.bottom, hud.topBar.bottom)
            assertEquals(controls.pause.height, hud.topBar.height)
            assertTrue(hud.topBar.contains(
                controls.pause.left + controls.pause.width / 2f,
                controls.pause.bottom + controls.pause.height / 2f
            ))
            assertTrue(hud.topBar.contains(
                controls.restart.left + controls.restart.width / 2f,
                controls.restart.bottom + controls.restart.height / 2f
            ))
            assertEquals(
                hud.statusPanel.width,
                statusCards.fold(0f) { width, bounds -> width + bounds.width },
                0.01f
            )
            assertEquals(3, statusCards.size)
            hud.reservedBounds.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(hud.statusPanel.left > controls.pause.right)
            assertTrue(hud.statusPanel.right < controls.restart.left)
            assertEquals(width / 2f, hud.statusPanel.left + hud.statusPanel.width / 2f, 0.01f)
            assertTrue(hud.levelPanel.width <= width * 0.30f + 0.01f)
            assertTrue(hud.levelPanel.height < controls.pause.height)
            assertEquals(
                controls.pause.bottom + controls.pause.height / 2f,
                hud.statusPanel.bottom + hud.statusPanel.height / 2f,
                0.01f
            )
            assertTrue(hud.levelText.width > 0f)
            assertEquals(hud.levelPanel, hud.levelText)
            assertEquals(hud.statusPanel.left, hud.movePanel.left, 0.01f)
            assertEquals(hud.movePanel.right, hud.levelPanel.left, 0.01f)
            assertEquals(hud.levelPanel.right, hud.carsPanel.left, 0.01f)
            assertEquals(hud.statusPanel.right, hud.carsPanel.right, 0.01f)
            assertTrue(statusCards.all {
                it.bottom == hud.statusPanel.bottom && it.height == hud.statusPanel.height
            })
            val expectedStatusHeight = minOf(56f, height * 0.08f, controls.pause.height * 0.92f)
            assertEquals(expectedStatusHeight, hud.statusPanel.height, 0.01f)
            val separatePanels = listOf(
                hud.statusPanel,
                controls.pause, controls.restart, controls.undo, controls.hint
            )
            separatePanels.forEachIndexed { index, first ->
                separatePanels.drop(index + 1).forEach { second ->
                    assertTrue(
                        first.right <= second.left || first.left >= second.right ||
                            first.top <= second.bottom || first.bottom >= second.top,
                        "HUD panels must not overlap at ${width}x$height."
                    )
                }
            }
            assertTrue(
                hud.carsPanel.width >= width * 0.1f
            )
            assertTrue(statusCards.all { it.width >= width * 0.1f })
            assertTrue(statusCards.all { it.bottom > controls.undo.top })
            assertTrue(controls.undo.right < controls.hint.left)
            assertEquals(controls.undo.width, controls.hint.width, 0.01f)
            assertEquals(controls.undo.bottom, controls.hint.bottom, 0.01f)
            assertEquals(controls.undo.left, width - controls.hint.right, 0.01f)
            assertTrue(controls.undo.height >= 44f)
            val controlMargin = minOf(18f, width * 0.045f)
            val controlGap = minOf(14f, width * 0.04f)
            val availableActionWidth = (width - controlMargin * 2f - controlGap) / 2f
            val expectedActionHeight = minOf(56f, maxOf(44f, height * 0.075f))
            val expectedActionWidth = minOf(128f, availableActionWidth)
            assertEquals(expectedActionWidth, controls.undo.width, 0.01f)
            assertEquals(
                expectedActionHeight,
                controls.undo.height,
                0.01f
            )
            assertEquals(controls.undo.width, controls.hint.width, 0.01f)
            listOf(controls.pause, controls.restart, controls.undo, controls.hint).forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
                assertTrue(bounds.width >= 44f && bounds.height >= 44f)
            }
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Pause,
                controls.activeControlAt(
                    controls.pause.left + controls.pause.width / 2f,
                    controls.pause.bottom + controls.pause.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Restart,
                controls.activeControlAt(
                    controls.restart.left + controls.restart.width / 2f,
                    controls.restart.bottom + controls.restart.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Hint,
                controls.activeControlAt(
                    controls.hint.left + controls.hint.width / 2f,
                    controls.hint.bottom + controls.hint.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.Undo,
                controls.activeControlAt(
                    controls.undo.left + controls.undo.width / 2f,
                    controls.undo.bottom + controls.undo.height / 2f
                )
            )
            listOf(0f, 0.5f, 1f).forEach { x ->
                listOf(0f, 0.5f, 1f).forEach { y ->
                    assertEquals(
                        com.traffic.escape.compat.ui.GameControl.Undo,
                        controls.activeControlAt(
                            controls.undo.left + controls.undo.width * x,
                            controls.undo.bottom + controls.undo.height * y
                        )
                    )
                }
            }
        }
    }

    @Test
    fun `level moves and cars text stay inside their panels in portrait`() {
        listOf(400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(width, height)
            val hud = GameHudLayout.create(screen, controls)

            assertEquals(hud.levelPanel, hud.levelText)
            assertTrue(hud.levelText.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.levelText.top <= hud.levelPanel.top)

            listOf(
                hud.levelText.width * 0.95f to hud.levelText.height * 0.46f,
                hud.movePanel.width * 0.92f to hud.movePanel.height * 0.62f,
                hud.carsPanel.width * 0.92f to hud.carsPanel.height * 0.62f
            ).forEach { (maxTextWidth, maxTextHeight) ->
                listOf(28f to 20f, 84f to 30f, 136f to 32f).forEach { (measuredWidth, measuredHeight) ->
                    val scale = fitHudTextScale(
                        measuredWidth,
                        measuredHeight,
                        maxTextWidth,
                        maxTextHeight
                    )
                    assertTrue(measuredWidth * scale <= maxTextWidth + 0.01f)
                    assertTrue(measuredHeight * scale <= maxTextHeight + 0.01f)
                }
            }
        }
    }

    @Test
    fun `UI artwork preserves aspect and stays within portrait screens`() {
        listOf(400f to 800f, 720f to 1600f).forEach { (width, height) ->
            listOf(BoardSize(6, 6), BoardSize(12, 12), BoardSize(12, 8)).forEach { board ->
                listOf(1f, 2.5f).forEach { density ->
                    val screen = GameLayout.create(width, height, board)
                    val ui = GameUiLayout.create(screen, density)
                    val restartSprite = UiAssetCatalog.sprite("restart-button")
                    val hintMessageSprite = UiAssetCatalog.sprite("gameplay-hint-message-panel")

                    assertEquals(
                        restartSprite.width.toFloat() / restartSprite.height,
                        ui.restartButton.width / ui.restartButton.height,
                        0.0001f
                    )
                    assertEquals(3f, hintMessageSprite.width.toFloat() / hintMessageSprite.height, 0.0001f)
                    assertEquals(
                        430f / 488f,
                        ui.completionPanel.width / ui.completionPanel.height,
                        0.0001f
                    )
                    assertEquals(
                        225f / 230f,
                        ui.victoryBadge.width / ui.victoryBadge.height,
                        0.0001f
                    )
                    listOf(
                        ui.restartButton,
                        ui.completionPanel,
                        ui.victoryBadge
                    ).forEach { bounds ->
                        assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                        assertTrue(bounds.right <= width && bounds.top <= height)
                    }
                    assertTrue(ui.victoryBadge.bottom >= ui.completionPanel.top)
                    assertTrue(ui.completionActions.all {
                        it.left >= ui.completionPanel.left &&
                            it.right <= ui.completionPanel.right &&
                            it.bottom >= ui.completionPanel.bottom &&
                            it.top <= ui.completionPanel.top
                    })
                    ui.completionActions.forEach { action ->
                        assertTrue(
                            ui.containsCompletionAction(
                                action.left + action.width / 2f,
                                action.bottom + action.height / 2f
                            )
                        )
                    }
                    assertTrue(!ui.containsCompletionAction(0f, 0f))
                }
            }

        }
    }

    private fun overlaps(first: UiBounds, second: UiBounds): Boolean =
        first.left < second.right &&
            first.right > second.left &&
            first.bottom < second.top &&
            first.top > second.bottom
}
