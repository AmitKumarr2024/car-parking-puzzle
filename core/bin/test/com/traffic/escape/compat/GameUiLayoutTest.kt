package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameplayTopHudLayout
import com.traffic.escape.compat.ui.GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
import com.traffic.escape.compat.ui.nextCounterPulse
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.formatCoinBalance
import com.traffic.escape.compat.ui.formatHintBadgeCount
import com.traffic.escape.compat.ui.formatLevelNumber
import com.traffic.escape.compat.ui.coinBalanceRollOffsetRatio
import com.traffic.escape.compat.ui.HUD_COIN_BALANCE_ROLL_SECONDS
import com.traffic.escape.compat.ui.footerCountBadgeBounds
import com.traffic.escape.compat.ui.hintFooterCountBadgeBounds
import com.traffic.escape.compat.ui.fitHudTextScale
import com.traffic.escape.compat.ui.layoutHintMessageText
import com.traffic.escape.compat.ui.splitClearPathHintMessage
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
    fun `coin balance rolls upward on credit and downward on debit`() {
        assertTrue(coinBalanceRollOffsetRatio(1, 0f, motionEnabled = true) < 0f)
        assertTrue(coinBalanceRollOffsetRatio(-1, 0f, motionEnabled = true) > 0f)
        assertEquals(
            0f,
            coinBalanceRollOffsetRatio(1, HUD_COIN_BALANCE_ROLL_SECONDS, motionEnabled = true),
            0.001f
        )
        assertEquals(0f, coinBalanceRollOffsetRatio(1, 0f, motionEnabled = false))
    }

    @Test
    fun `footer count badges stay readable and anchored to each button corner`() {
        listOf(
            UiBounds(0f, 0f, 56f, 56f),
            UiBounds(32f, 8f, 44f, 44f),
            UiBounds(100f, 0f, 80f, 64f)
        ).forEach { button ->
            val badge = footerCountBadgeBounds(button, availableRightSpace = 8f)
            val badgeSize = minOf(button.width, button.height) * 0.32f

            assertEquals(badgeSize, badge.width, 0.001f)
            assertEquals(badgeSize, badge.height, 0.001f)
            assertTrue(badge.left + badge.width / 2f <= button.right + 0.001f)
            assertEquals(button.top + badgeSize * 0.1f, badge.bottom + badge.height / 2f, 0.001f)
            assertTrue(badge.left > button.left + button.width * 0.6f)
            assertTrue(badge.bottom > button.bottom + button.height * 0.6f)
            assertTrue(badge.right > button.right && badge.bottom < button.top)
            assertTrue(badge.right <= button.right + 8f)
        }
    }

    @Test
    fun `hint count badge is visible and slightly offset from the button corner`() {
        listOf(
            UiBounds(0f, 0f, 56f, 56f),
            UiBounds(32f, 8f, 44f, 44f),
            UiBounds(100f, 0f, 80f, 64f)
        ).forEach { button ->
            val badge = hintFooterCountBadgeBounds(button)
            val badgeSize = minOf(button.width, button.height) * 0.46f

            assertEquals(badgeSize, badge.width, 0.001f)
            assertEquals(badgeSize, badge.height, 0.001f)
            assertEquals(button.right + badgeSize * 0.15f, badge.right, 0.001f)
            assertEquals(button.top + badgeSize * 0.15f, badge.top, 0.001f)
            assertTrue(badge.left > button.left + button.width * 0.5f)
            assertTrue(badge.bottom > button.bottom + button.height * 0.5f)
        }
    }

    @Test
    fun `footer badges respect tight neighboring-control spacing`() {
        listOf(320f to 720f, 390f to 844f, 720f to 1600f).forEach { (width, height) ->
            val screen = GameLayout.create(width, height)
            val controls = GameControlsLayout.create(screen)
            val hud = GameHudLayout.create(screen, controls)
            val neighboringBounds = listOf(
                hud.undoButton to hud.clearPathButton.left,
                hud.clearPathButton to hud.coinBalance.left,
                hud.slowMotionButton to hud.hintButton.left,
                hud.hintButton to width
            )

            neighboringBounds.forEach { (button, nextLeft) ->
                val gap = (nextLeft - button.right).coerceAtLeast(0f)
                val badge = footerCountBadgeBounds(button, gap)
                assertTrue(badge.right <= nextLeft + 0.001f)
            }
        }
    }

    @Test
    fun `Galaxy M12 top HUD buttons have 48 pixel touch bounds`() {
        val controls = GameControlsLayout.create(720f, 1600f)

        assertEquals(48f, controls.pause.width, 0.001f)
        assertEquals(48f, controls.pause.height, 0.001f)
        assertEquals(48f, controls.restart.width, 0.001f)
        assertEquals(48f, controls.restart.height, 0.001f)
    }

    @Test
    fun `coin balance uses grouped full values then compact K and M values`() {
        assertEquals("0", formatCoinBalance(0))
        assertEquals("9,999", formatCoinBalance(9_999))
        assertEquals("10K", formatCoinBalance(10_000))
        assertEquals("12.5K", formatCoinBalance(12_500))
        assertEquals("25K", formatCoinBalance(25_000))
        assertEquals("999.9K", formatCoinBalance(999_949))
        assertEquals("1M", formatCoinBalance(999_950))
        assertEquals("1M", formatCoinBalance(1_000_000))
        assertEquals("1.5M", formatCoinBalance(1_500_000))
        assertEquals("0", formatCoinBalance(-1))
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
    fun `generated startup splash artwork is preloaded before the loading screen`() {
        val splash = UiAssetCatalog.sprite("startup-splash-screen")

        assertEquals("ui/splash/startup-splash-screen.png", splash.path)
        assertEquals(1024, splash.width)
        assertEquals(1536, splash.height)
        assertTrue(UiAssetCatalog.startupPreloadAssetPaths.contains(splash.path))
    }

    @Test
    fun `victory hero sprite is registered at high resolution`() {
        val hero = UiAssetCatalog.sprite("victory-hero")

        assertEquals("ui/victory/victory-hero.png", hero.path)
        assertEquals(768, hero.width)
        assertEquals(512, hero.height)
    }

    @Test
    fun `victory ribbon and results artwork are registered with their original proportions`() {
        val ribbon = UiAssetCatalog.sprite("victory-ribbon")
        val statistics = UiAssetCatalog.sprite("victory-stats-panel")
        val nextButton = UiAssetCatalog.sprite("victory-next-button")

        assertEquals("ui/victory/ribbon.png", ribbon.path)
        assertEquals(776f / 189f, ribbon.width.toFloat() / ribbon.height, 0.01f)
        assertEquals("ui/victory/stats-panel.png", statistics.path)
        assertEquals(772f / 222f, statistics.width.toFloat() / statistics.height, 0.01f)
        assertEquals("ui/victory/next-button.png", nextButton.path)
    }

    @Test
    fun `reference victory popup artwork is registered at its source dimensions`() {
        val popup = UiAssetCatalog.sprite("victory-popup-art")
        val oneStarPopup = UiAssetCatalog.sprite("victory-popup-art-1-star")
        val twoStarPopup = UiAssetCatalog.sprite("victory-popup-art-2-star")

        assertEquals(ScreenUi.VICTORY_POPUP_ART_PATH, popup.path)
        assertEquals(735, popup.width)
        assertEquals(1195, popup.height)
        assertEquals(ScreenUi.VICTORY_POPUP_ART_1_STAR_PATH, oneStarPopup.path)
        assertEquals(ScreenUi.VICTORY_POPUP_ART_2_STAR_PATH, twoStarPopup.path)
        assertEquals(popup.width, oneStarPopup.width)
        assertEquals(popup.height, oneStarPopup.height)
        assertEquals(popup.width, twoStarPopup.width)
        assertEquals(popup.height, twoStarPopup.height)
        assertEquals(
            "victory_ui_assets/victory_popup_clean_1_star.png",
            ScreenUi.victoryPopupArtworkPathForStars(1)
        )
        assertEquals(
            "victory_ui_assets/victory_popup_clean_2_star.png",
            ScreenUi.victoryPopupArtworkPathForStars(2)
        )
        assertEquals(
            "victory_ui_assets/victory_popup_clean.png",
            ScreenUi.victoryPopupArtworkPathForStars(3)
        )
    }

    @Test
    fun `victory time stat uses the packaged stopwatch image`() {
        val stopwatch = UiAssetCatalog.sprite("awards-icon-stopwatch")

        assertEquals(stopwatch.path, ScreenUi.VICTORY_CLOCK_ICON_PATH)
        assertEquals(85, stopwatch.width)
        assertEquals(99, stopwatch.height)
    }

    @Test
    fun `pause booster button artwork is registered`() {
        val boosters = UiAssetCatalog.sprite("pause-boosters-button")

        assertEquals("ui/pause/pause-boosters-button.png", boosters.path)
        assertEquals(950, boosters.width)
        assertEquals(200, boosters.height)
    }

    @Test
    fun `settings feature row uses the shared card artwork`() {
        val featureRow = UiAssetCatalog.sprite("settings-screen-feature-row")

        assertEquals("ui/settings/settings-screen-feature-row.png", featureRow.path)
        assertEquals(500, featureRow.width)
        assertEquals(78, featureRow.height)
        assertTrue(featureRow.path in UiAssetCatalog.assetPaths)
    }

    @Test
    fun `settings action rows use a packaged forward icon`() {
        val forwardIcon = UiAssetCatalog.sprite("settings-icon-forward")

        assertEquals("ui/icons/settings/forward.png", forwardIcon.path)
        assertEquals(100, forwardIcon.width)
        assertEquals(100, forwardIcon.height)
        assertTrue(forwardIcon.path in UiAssetCatalog.assetPaths)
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
    fun `hint message layout fits every line into the shared text area`() {
        val message = "Clear Path (4 moves): move target-car-identifier right 12 spaces to the exit"
        val maxWidth = 18f
        val maxHeight = 10f
        val lineHeight = 4f
        val messageLayout = layoutHintMessageText(
            message,
            maxWidth,
            maxHeight,
            lineHeight
        ) { it.length.toFloat() }

        assertTrue(messageLayout.lines.size > 1)
        assertEquals("Clear Path (4 moves)", messageLayout.heading)
        assertEquals(
            "Move target-car-identifier right 12 spaces to the exit",
            messageLayout.lines.joinToString(" ")
        )
        assertEquals(
            "Clear Path (4 moves): Move target-car-identifier right 12 spaces to the exit",
            "${messageLayout.heading}: ${messageLayout.lines.joinToString(" ")}"
        )
        val longestLine = (messageLayout.lines + messageLayout.heading!!).maxOf { it.length }
        assertTrue(longestLine * messageLayout.scale <= maxWidth + 0.001f)
        val totalLineCount = messageLayout.lines.size + 1
        assertTrue(
            messageLayout.lineAdvance * totalLineCount + messageLayout.headingGap <=
                maxHeight + 0.001f
        )
        assertTrue(messageLayout.scale < 1f)
    }

    @Test
    fun `only clear path instructions get a separate heading`() {
        val clearPathMessage = splitClearPathHintMessage(
            "Clear Path (5 moves): move h-lower-lane right 2 spaces"
        )
        val regularMessage = splitClearPathHintMessage("Blocked by another vehicle")

        assertEquals("Clear Path (5 moves)", clearPathMessage?.heading)
        assertEquals("Move h-lower-lane right 2 spaces", clearPathMessage?.instruction)
        assertEquals(null, regularMessage)
    }

    @Test
    fun `short hint layout preserves its preferred text scale`() {
        val messageLayout = layoutHintMessageText(
            "Blocked by another vehicle",
            maxWidth = 100f,
            maxHeight = 40f,
            lineHeight = 20f
        ) { it.length.toFloat() }

        assertEquals(listOf("Blocked by another vehicle"), messageLayout.lines)
        assertEquals(1f, messageLayout.scale)
        assertEquals(20f, messageLayout.lineAdvance)
        assertEquals(null, messageLayout.heading)
    }

    @Test
    fun `collision message panel scales to phone screen bounds`() {
        listOf(
            320f to 720f,
            360f to 640f,
            400f to 800f,
            411f to 915f,
            720f to 1600f
        ).forEach { (width, height) ->
            listOf(BoardSize(12, 12), BoardSize(12, 8)).forEach { boardSize ->
                val screen = GameLayout.create(width, height, boardSize)
                val controls = GameControlsLayout.create(screen)
                val panel = hintMessageBounds(screen, controls)
                val boardRoadBottom =
                    screen.boardBottom - height * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO

                assertTrue(panel.width <= width * 0.96f + 0.01f)
                assertTrue(panel.height <= height * 0.44f / 3f + 0.01f)
                assertEquals(3f, panel.width / panel.height, 0.001f)
                assertTrue(panel.left >= 0f && panel.right <= width)
                assertTrue(panel.bottom >= controls.footerButtons.maxOf { it.top } + height * 0.01f - 0.01f)
                assertTrue(panel.top < boardRoadBottom)
            }
        }

        val screen = GameLayout.create(411f, 915f, BoardSize(12, 8))
        val previousHeight = minOf(screen.screenWidth * 0.74f, screen.screenHeight * 0.35f) / 3f
        val panel = hintMessageBounds(screen, GameControlsLayout.create(screen))
        assertTrue(panel.width >= screen.screenWidth * 0.95f)
        assertTrue(panel.height > previousHeight)
        assertTrue(panel.bottom < screen.screenHeight * 0.17f)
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
                val board = UiBounds(
                    screen.boardLeft,
                    screen.boardBottom - height * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
                    screen.boardWidth,
                    screen.boardHeight
                )

                assertFalse(overlaps(board, hud.headerBounds), "Board overlaps the header at ${width}x$height.")
                hud.reservedBounds.forEach { reserved ->
                    assertFalse(overlaps(board, reserved), "Board overlaps $reserved at ${width}x$height.")
                }
                assertTrue(board.left >= 0f && board.right <= width)
                assertTrue(board.bottom >= 0f && board.top <= height)
                assertTrue(controls.pause.width >= 44f && controls.pause.height >= 44f)
                assertTrue(controls.restart.width >= 44f && controls.restart.height >= 44f)
                assertTrue(controls.undo.width >= 24f && controls.undo.height >= 24f)
                assertTrue(controls.hint.width >= 24f && controls.hint.height >= 24f)
            }
        }
    }

    @Test
    fun `gameplay HUD fits responsive screens with compact icon controls`() {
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

            assertEquals(controls.headerBounds, hud.headerBounds)
            assertEquals(width / 2f, hud.headerBounds.left + hud.headerBounds.width / 2f, 0.01f)
            assertEquals(height, hud.headerBounds.top, 0.01f)
            assertTrue(hud.headerBounds.left >= 0f && hud.headerBounds.right <= width)
            assertTrue(hud.headerBounds.width >= width * 0.94f)
            hud.reservedBounds.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(hud.levelValue.width > 0f)
            assertTrue(controls.pause.left + controls.pause.width / 2f < hud.movePanel.left)
            assertTrue(hud.movePanel.right <= hud.levelPanel.left + 0.01f)
            assertTrue(hud.levelPanel.right <= hud.carsPanel.left + 0.01f)
            assertTrue(hud.carsPanel.right < controls.restart.left + controls.restart.width / 2f)
            assertEquals(3, statusCards.size)
            assertEquals(hud.headerBounds.bottom, hud.levelPanel.bottom, 0.01f)
            assertTrue(hud.levelPanel.height > hud.movePanel.height)
            assertTrue(hud.movePanel.top <= hud.headerBounds.top + 0.01f)
            assertTrue(hud.carsPanel.top <= hud.headerBounds.top + 0.01f)
            assertEquals(hud.movePanel.height, hud.carsPanel.height, 0.01f)
            val topArtwork = GameplayTopHudLayout.create(hud.headerBounds)
            assertTrue(topArtwork.pauseArtwork.left >= -0.01f)
            assertTrue(topArtwork.restartArtwork.right <= width + 0.01f)
            assertTrue(hud.levelPanel.top <= height + 0.01f)
            assertTrue(hud.levelValue.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.levelValue.top <= hud.levelPanel.top)
            assertTrue(hud.movesIcon.right < hud.movesLabel.left + hud.movesLabel.width)
            assertTrue(hud.movesLabel.right < hud.movesValue.left)
            assertTrue(hud.carsIcon.right < hud.carsLabel.left + hud.carsLabel.width)
            assertTrue(hud.carsLabel.right < hud.carsValue.left)
            listOf(
                hud.movesIcon, hud.movesLabel, hud.movesValue, hud.carsIcon,
                hud.carsLabel, hud.carsValue, hud.levelValue
            ).forEach { bounds ->
                val panel = when (bounds) {
                    hud.movesIcon, hud.movesLabel, hud.movesValue -> hud.movePanel
                    hud.carsIcon, hud.carsLabel, hud.carsValue -> hud.carsPanel
                    else -> hud.levelPanel
                }
                assertTrue(panel.contains(bounds.left, bounds.bottom))
                assertTrue(panel.contains(bounds.right, bounds.top))
            }
            val separatePanels = listOf(
                hud.headerBounds,
                controls.undo,
                controls.clearPath,
                controls.slowMotion,
                controls.hint,
                controls.coinBalance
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
            assertTrue(hud.carsPanel.width >= width * 0.1f)
            assertTrue(statusCards.all { it.width >= width * 0.1f })
            assertTrue(statusCards.all { it.bottom > controls.undo.top })
            assertTrue(controls.undo.right < controls.hint.left)
            assertEquals(controls.undo.bottom, controls.hint.bottom, 0.01f)
            assertTrue(controls.undo.height >= 24f)
            assertEquals(controls.undo.width, controls.undo.height, 0.01f)
            assertTrue(controls.undo.bottom <= 3f)
            assertEquals(4, controls.footerButtons.size)
            assertTrue(controls.footerButtons.all { it.width == controls.undo.width })
            assertTrue(controls.footerButtons.zipWithNext().all { (first, second) ->
                first.right < second.left
            })
            assertTrue(controls.clearPath.right < controls.coinBalance.left)
            assertTrue(controls.coinBalance.right < controls.slowMotion.left)
            assertTrue(controls.slowMotion.right < controls.hint.left)
            assertTrue(controls.footerButtons.all { it.width >= 44f })
            if (width >= 400f) assertTrue(controls.footerButtons.all { it.width >= 56f })
            assertTrue(controls.coinBalance.width >= minOf(136f, width * 0.42f) * 0.9f)
            assertEquals(
                width / 2f,
                controls.coinBalance.left + controls.coinBalance.width / 2f,
                0.01f
            )
            assertEquals(
                width / 2f,
                (controls.undo.left + controls.hint.right) / 2f,
                0.01f
            )
            assertEquals(
                controls.clearPath.left - controls.undo.right,
                controls.coinBalance.left - controls.clearPath.right,
                0.01f
            )
            assertEquals(
                controls.slowMotion.left - controls.coinBalance.right,
                controls.hint.left - controls.slowMotion.right,
                0.01f
            )
            assertTrue(controls.coinPlus.left >= controls.coinBalance.left)
            assertTrue(controls.coinPlus.right <= controls.coinBalance.right)
            assertEquals(
                controls.undo.bottom + (controls.undo.height - controls.coinBalance.height) / 2f,
                controls.coinBalance.bottom,
                0.01f
            )
            listOf(controls.pause, controls.restart, controls.undo, controls.hint).forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(controls.pause.width >= 44f && controls.pause.height >= 44f)
            assertTrue(controls.restart.width >= 44f && controls.restart.height >= 44f)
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
            val topHud = GameplayTopHudLayout.create(controls.headerBounds)
            val expectedPause = topHud.pauseTouchTarget(controls.pause.width)
            val expectedRestart = topHud.restartTouchTarget(controls.restart.width)
            assertEquals(
                expectedPause.left + expectedPause.width / 2f,
                controls.pause.left + controls.pause.width / 2f,
                0.01f
            )
            assertEquals(
                expectedRestart.left + expectedRestart.width / 2f,
                controls.restart.left + controls.restart.width / 2f,
                0.01f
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
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.ClearPath,
                controls.activeControlAt(
                    controls.clearPath.left + controls.clearPath.width / 2f,
                    controls.clearPath.bottom + controls.clearPath.height / 2f
                )
            )
            assertEquals(
                com.traffic.escape.compat.ui.GameControl.SlowMotion,
                controls.activeControlAt(
                    controls.slowMotion.left + controls.slowMotion.width / 2f,
                    controls.slowMotion.bottom + controls.slowMotion.height / 2f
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

            assertTrue(hud.levelPanel.height > hud.movePanel.height)
            assertTrue(hud.levelValue.bottom >= hud.levelPanel.bottom)
            assertTrue(hud.levelValue.top <= hud.levelPanel.top)
            assertTrue(hud.movesValue.left >= hud.movePanel.left)
            assertTrue(hud.movesValue.right <= hud.movePanel.right)
            assertTrue(hud.carsValue.left >= hud.carsPanel.left)
            assertTrue(hud.carsValue.right <= hud.carsPanel.right)

            listOf(
                hud.levelValue.width * 0.95f to hud.levelValue.height * 0.92f,
                hud.movesValue.width * 0.92f to hud.movesValue.height * 0.92f,
                hud.carsValue.width * 0.92f to hud.carsValue.height * 0.92f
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
