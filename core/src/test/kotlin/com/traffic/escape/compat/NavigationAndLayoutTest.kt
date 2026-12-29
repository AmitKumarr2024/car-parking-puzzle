package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.LevelProgressStore
import com.traffic.escape.compat.data.LevelPackCatalog
import com.traffic.escape.compat.screens.LEVELS_PER_PAGE
import com.traffic.escape.compat.screens.LEVEL_SELECTION_COLUMNS
import com.traffic.escape.compat.screens.LEVEL_SELECTION_LOCKED_PREVIEW_ASPECT_RATIO
import com.traffic.escape.compat.screens.LEVEL_SELECTION_ROWS
import com.traffic.escape.compat.screens.levelSelectionLockedPreviewBounds
import com.traffic.escape.compat.screens.levelSelectionLockedPreviewContentLayout
import com.traffic.escape.compat.screens.selectedLevelOverlayLayout
import com.traffic.escape.compat.screens.levelSelectionPackTabBounds
import com.traffic.escape.compat.screens.levelSelectionGridLayout
import com.traffic.escape.compat.screens.levelSelectionPageAfter
import com.traffic.escape.compat.screens.levelSelectionPageCount
import com.traffic.escape.compat.screens.levelSelectionPageStart
import com.traffic.escape.compat.screens.NOTIFICATION_SETTINGS_ROW_COUNT
import com.traffic.escape.compat.screens.NOTIFICATION_SETTINGS_TOGGLE_COUNT
import com.traffic.escape.compat.screens.notificationSettingsRowBounds
import com.traffic.escape.compat.screens.notificationSettingsToggleBounds
import com.traffic.escape.compat.screens.SETTINGS_ROW_COUNT
import com.traffic.escape.compat.screens.settingsAudioSliderBounds
import com.traffic.escape.compat.screens.settingsPanelBounds
import com.traffic.escape.compat.screens.settingsRowBounds
import com.traffic.escape.compat.screens.settingsSubscriptionActionBounds
import com.traffic.escape.compat.screens.settingsSubscriptionPanelBounds
import com.traffic.escape.compat.screens.settingsToggleBounds
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.bannerPlacement
import com.traffic.escape.compat.ads.BannerPlacement
import com.traffic.escape.compat.screens.aboutScreenLayout
import com.traffic.escape.compat.screens.AWARDS_PER_PAGE
import com.traffic.escape.compat.screens.awardsProgressLayout
import com.traffic.escape.compat.screens.awardsScreenLayout
import com.traffic.escape.compat.screens.dispatchBackAction
import com.traffic.escape.compat.screens.homeScreenLayout
import com.traffic.escape.compat.screens.howToPlayInstruction
import com.traffic.escape.compat.screens.howToPlayScreenLayout
import com.traffic.escape.compat.screens.levelSelectionScreenLayout
import com.traffic.escape.compat.screens.pauseScreenLayout
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.settings.PreferencesUiSettingsStore
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.settings.UiSettings
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.screens.AboutScreenLayout
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.victoryStatsDividerY
import com.traffic.escape.compat.ui.victoryStatsRowCenter
import com.traffic.escape.compat.ui.victoryStatsRowHeight
import com.traffic.escape.compat.ui.victoryBounceScale
import com.traffic.escape.compat.ui.victoryCelebrationMessage
import com.traffic.escape.compat.ui.victoryEntranceProgress
import com.traffic.escape.compat.ui.formatVictoryTime
import com.traffic.escape.compat.ui.victoryHeroFloatingBounds
import com.traffic.escape.compat.ui.victoryCompactTransitionProgress
import com.traffic.escape.compat.ui.victoryScreenLayout
import com.traffic.escape.compat.ui.victoryCoinCollectionLayout
import com.traffic.escape.compat.ui.victoryCoinFlightPoint
import com.traffic.escape.compat.ui.VICTORY_POPUP_ART_WIDTH
import com.traffic.escape.compat.ui.VICTORY_POPUP_BOTTOM_CAP_HEIGHT
import com.traffic.escape.compat.ui.VICTORY_POPUP_COMPACT_CONNECTOR_RATIO
import com.traffic.escape.compat.ui.VICTORY_POPUP_COMPACT_CROP_END
import com.traffic.escape.compat.ui.VICTORY_POPUP_COMPACT_CROP_START
import com.traffic.escape.compat.ui.VICTORY_COIN_TRANSFER_DURATION
import com.traffic.escape.compat.ui.VICTORY_COLLECTION_ANIMATION_DURATION
import com.traffic.escape.compat.ui.VICTORY_COLLECTION_INTRO_DURATION
import com.traffic.escape.compat.ui.victoryCoinCollectionAnimationProgress
import com.traffic.escape.compat.ui.victoryCoinCounterDisplayBounds
import com.traffic.escape.compat.ui.victoryCoinCounterDigitCount
import com.traffic.escape.compat.ui.victoryCoinCounterFrame
import com.traffic.escape.compat.ui.victoryCoinCounterDigitTextBounds
import com.traffic.escape.compat.ui.victoryPopupArtworkSlices
import com.traffic.escape.compat.ui.victoryRewardAnimationStep
import com.traffic.escape.compat.ui.victoryStarPulse
import com.traffic.escape.compat.ui.victoryStarRotation
import com.traffic.escape.compat.ui.victoryStarTwinkle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationAndLayoutTest {
    @Test
    fun `daily challenges and awards routes request their banner placements only`() {
        assertEquals(
            BannerPlacement.DAILY_CHALLENGES,
            ScreenRoute.DAILY_CHALLENGES.bannerPlacement()
        )
        assertEquals(BannerPlacement.AWARDS, ScreenRoute.AWARDS.bannerPlacement())
        assertNull(ScreenRoute.HOME.bannerPlacement())
        assertNull(ScreenRoute.GAMEPLAY.bannerPlacement())
        assertNull(ScreenRoute.SETTINGS.bannerPlacement())
    }

    @Test
    fun `victory artwork layout preserves the reference composition and action bounds`() {
        listOf(
            320f to 568f,
            360f to 800f,
            400f to 800f,
            800f to 480f,
            720f to 1280f,
            720f to 1600f
        ).forEach { (width, height) ->
            val layout = victoryScreenLayout(width, height)
            listOf(
                layout.popup,
                layout.levelNumber,
                layout.carsParked,
                layout.movesUsed,
                layout.starRating,
                layout.rewardAmount,
                layout.keepCoins,
                layout.watchAd,
                layout.collectionPanel,
                layout.collectButton,
                layout.walletBalance,
                layout.home,
                layout.next,
                layout.levels
            ).forEach { item ->
                assertTrue(item.left >= 0f, "$item escaped the left edge of ${width}x$height")
                assertTrue(item.bottom >= 0f, "$item escaped the bottom edge of ${width}x$height")
                assertTrue(item.right <= width, "$item escaped the right edge of ${width}x$height")
                assertTrue(item.top <= height, "$item escaped the top edge of ${width}x$height")
            }
            assertEquals(
                735f / 1195f,
                layout.popup.width / layout.popup.height,
                0.001f
            )
            listOf(
                layout.levelNumber,
                layout.carsParked,
                layout.movesUsed,
                layout.starRating,
                layout.rewardAmount,
                layout.keepCoins,
                layout.watchAd,
                layout.collectionPanel,
                layout.collectButton,
                layout.home,
                layout.next,
                layout.levels
            ).forEach { item ->
                assertTrue(item.left >= layout.popup.left)
                assertTrue(item.right <= layout.popup.right)
                assertTrue(item.bottom >= layout.popup.bottom)
                assertTrue(item.top <= layout.popup.top)
            }
            listOf(
                layout.keepCoins,
                layout.watchAd,
                layout.home,
                layout.next,
                layout.levels
            ).forEach { control ->
                assertTrue(layout.collectionPanel.left <= control.left)
                assertTrue(layout.collectionPanel.right >= control.right)
                assertTrue(layout.collectionPanel.bottom <= control.bottom)
                assertTrue(layout.collectionPanel.top >= control.top)
            }
            assertEquals(layout.home.bottom, layout.next.bottom, 0.01f)
            assertEquals(layout.next.bottom, layout.levels.bottom, 0.01f)
            assertTrue(layout.home.right < layout.next.left)
            assertTrue(layout.next.right < layout.levels.left)
            assertTrue(layout.home.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(layout.next.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(layout.levels.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(layout.keepCoins.height >= MIN_UI_TOUCH_TARGET)
            assertTrue(layout.watchAd.height >= MIN_UI_TOUCH_TARGET)
            assertEquals(layout.keepCoins.width, layout.watchAd.width, 0.001f)
            assertEquals(layout.keepCoins.height, layout.watchAd.height, 0.001f)
            assertTrue(layout.keepCoins.right < layout.watchAd.left)
            assertTrue(layout.movesUsed.width >= layout.carsParked.width)
        }
    }

    @Test
    fun `victory compact transition removes reward area and moves navigation below statistics`() {
        listOf(320f to 568f, 400f to 800f, 800f to 480f, 720f to 1600f).forEach { (width, height) ->
            val initial = victoryScreenLayout(width, height)
            val halfway = victoryScreenLayout(width, height, compactProgress = 0.5f)
            val compact = victoryScreenLayout(width, height, compactProgress = 1f)

            assertTrue(halfway.home.bottom > initial.home.bottom)
            assertTrue(compact.home.bottom > halfway.home.bottom)
            assertEquals(initial.home.left, compact.home.left)
            assertEquals(initial.home.width, compact.home.width)
            assertTrue(compact.popup.height < initial.popup.height)
            assertEquals(initial.popup.top, compact.popup.top, 0.01f)
            val compactArtworkHeight =
                VICTORY_POPUP_COMPACT_CROP_END +
                    (VICTORY_POPUP_COMPACT_CROP_START - VICTORY_POPUP_COMPACT_CROP_END) *
                    VICTORY_POPUP_COMPACT_CONNECTOR_RATIO +
                    VICTORY_POPUP_BOTTOM_CAP_HEIGHT
            assertEquals(
                compactArtworkHeight * (compact.popup.width / VICTORY_POPUP_ART_WIDTH),
                compact.popup.height,
                0.01f
            )
            assertEquals(initial.levelNumber, compact.levelNumber)
            assertEquals(initial.carsParked, compact.carsParked)
            assertEquals(initial.movesUsed, compact.movesUsed)
            assertEquals(initial.starRating, compact.starRating)
            assertEquals(initial.rewardAmount, compact.rewardAmount)
            val layoutUnit = compact.popup.width / VICTORY_POPUP_ART_WIDTH
            assertEquals(
                20f * layoutUnit,
                compact.starRating.bottom - compact.compactReward.top,
                0.01f
            )
            assertEquals(150f * layoutUnit, compact.compactReward.height, 0.01f)
            assertTrue(compact.rewardAmount.left > compact.compactReward.left)
            assertTrue(compact.rewardAmount.right < compact.compactReward.right)
            assertTrue(compact.rewardAmount.top <= compact.compactReward.top)
            assertTrue(compact.rewardAmount.bottom >= compact.compactReward.bottom)
            assertTrue(compact.starRating.bottom > compact.compactReward.top)
            assertTrue(compact.compactReward.bottom > compact.home.top)
            listOf(compact.home, compact.next, compact.levels).forEach { bounds ->
                assertTrue(bounds.left >= compact.popup.left)
                assertTrue(bounds.right <= compact.popup.right)
                assertTrue(bounds.top <= compact.popup.top)
            }
            assertTrue(compact.home.right < compact.next.left)
            assertTrue(compact.next.right < compact.levels.left)
            assertEquals(
                compact.next.left - compact.home.right,
                compact.levels.left - compact.next.right,
                0.01f
            )
            assertTrue(compact.home.top < compact.starRating.bottom)
        }
    }

    @Test
    fun `victory popup preserves the full lower frame cap while compacting`() {
        val expanded = victoryPopupArtworkSlices(VICTORY_POPUP_COMPACT_CROP_START, scale = 1.25f)
        val compact = victoryPopupArtworkSlices(VICTORY_POPUP_COMPACT_CROP_END, scale = 1.25f)

        assertEquals(0, expanded.connectorSourceHeight)
        assertEquals(
            VICTORY_POPUP_BOTTOM_CAP_HEIGHT * 1.25f,
            expanded.bottomCapScreenHeight,
            0.001f
        )
        assertEquals(170, compact.connectorSourceHeight)
        assertEquals(13.6f * 1.25f, compact.connectorScreenHeight, 0.001f)
        assertEquals(expanded.bottomCapScreenHeight, compact.bottomCapScreenHeight, 0.001f)
    }

    @Test
    fun `coin collection source and wallet stay on screen across device shapes`() {
        listOf(
            320f to 568f,
            360f to 800f,
            400f to 800f,
            800f to 480f,
            720f to 1280f,
            720f to 1600f
        ).forEach { (width, height) ->
            val layout = victoryCoinCollectionLayout(width, height)
            listOf(
                layout.background,
                layout.frame,
                layout.source,
                layout.wallet,
                layout.walletOpening,
                layout.statusLabel,
                layout.counter
            ).forEach { bounds ->
                assertTrue(bounds.left >= 0f)
                assertTrue(bounds.bottom >= 0f)
                assertTrue(bounds.right <= width)
                assertTrue(bounds.top <= height)
            }
            assertTrue(layout.frame.left > 0f)
            assertTrue(layout.frame.bottom > 0f)
            assertTrue(layout.frame.right < width)
            assertTrue(layout.frame.top < height)
            assertTrue(layout.wallet.top < layout.source.bottom)
            assertTrue(layout.walletOpening.left >= layout.wallet.left)
            assertTrue(layout.walletOpening.right <= layout.wallet.right)
            assertTrue(layout.walletOpening.bottom >= layout.wallet.bottom)
            assertTrue(layout.walletOpening.top <= layout.wallet.top)
            assertTrue(layout.statusLabel.top < layout.wallet.bottom)
            assertTrue(
                layout.statusLabel.bottom >= layout.counter.top + minOf(width, height) * 0.02f
            )
            assertTrue(layout.counter.bottom >= layout.frame.bottom)
            assertTrue(layout.counter.right <= layout.frame.right)
        }
    }

    @Test
    fun `victory collection transition fades collection before navigation and panel shrink`() {
        val afterFade = victoryCompactTransitionProgress(0.2f)
        val duringNavigation = victoryCompactTransitionProgress(0.6f)
        val duringPanelShrink = victoryCompactTransitionProgress(0.95f)
        val complete = victoryCompactTransitionProgress(1.2f)

        assertEquals(1f, victoryCompactTransitionProgress(0f).collectionUiAlpha)
        assertEquals(0f, afterFade.collectionUiAlpha)
        assertTrue(afterFade.rewardSectionProgress > 0f)
        assertEquals(0f, afterFade.navigationProgress)
        assertTrue(duringNavigation.navigationProgress > 0f)
        assertEquals(0f, duringNavigation.panelBoundaryProgress)
        assertEquals(1f, duringPanelShrink.navigationProgress)
        assertTrue(duringPanelShrink.panelBoundaryProgress > 0f)
        assertEquals(1f, complete.navigationProgress)
        assertEquals(1f, complete.panelBoundaryProgress)
        assertEquals(0f, complete.collectionUiAlpha)
        assertEquals(
            1f,
            victoryCompactTransitionProgress(0f, reducedMotion = true).panelBoundaryProgress
        )
    }

    @Test
    fun `victory reward animation ignores long frames after rewarded ads`() {
        assertEquals(0f, victoryRewardAnimationStep(-1f))
        assertEquals(0.05f, victoryRewardAnimationStep(0.05f))
        assertEquals(0.1f, victoryRewardAnimationStep(12f))
    }

    @Test
    fun `victory coin animation sequences intro transfer rolling counter and hold`() {
        val introComplete = victoryCoinCollectionAnimationProgress(
            VICTORY_COLLECTION_INTRO_DURATION
        )
        val counterHalfway = victoryCoinCollectionAnimationProgress(
            VICTORY_COLLECTION_INTRO_DURATION + VICTORY_COIN_TRANSFER_DURATION / 2f
        )
        val counterThreeQuarter = victoryCoinCollectionAnimationProgress(
            VICTORY_COLLECTION_INTRO_DURATION + VICTORY_COIN_TRANSFER_DURATION * 0.75f
        )
        val transferComplete = victoryCoinCollectionAnimationProgress(
            VICTORY_COLLECTION_INTRO_DURATION + VICTORY_COIN_TRANSFER_DURATION
        )
        val sequenceComplete = victoryCoinCollectionAnimationProgress(
            VICTORY_COLLECTION_ANIMATION_DURATION
        )

        assertEquals(1f, introComplete.introProgress)
        assertEquals(0f, introComplete.coinTransferElapsed)
        assertFalse(introComplete.completionVisible)
        assertTrue(counterHalfway.counterProgress in 0.5f..1f)
        assertTrue(counterThreeQuarter.counterProgress > counterHalfway.counterProgress)
        assertTrue(
            counterThreeQuarter.counterProgress - counterHalfway.counterProgress <
                counterHalfway.counterProgress
        )
        assertEquals(1f, transferComplete.coinTransferProgress)
        assertEquals(1f, transferComplete.counterProgress)
        assertTrue(transferComplete.completionVisible)
        assertEquals(VICTORY_COIN_TRANSFER_DURATION, sequenceComplete.coinTransferElapsed)
        assertTrue(sequenceComplete.completionVisible)
        assertEquals(
            1f,
            victoryCoinCollectionAnimationProgress(0f, reducedMotion = true).counterProgress
        )
    }

    @Test
    fun `rolling coin counter supports small and large rewards and settles exactly`() {
        assertEquals(5, victoryCoinCounterDigitCount(0))
        assertEquals(5, victoryCoinCounterDigitCount(9))
        assertEquals(5, victoryCoinCounterDigitCount(487))
        assertEquals(7, victoryCoinCounterDigitCount(1_234_567))
        assertEquals(10, victoryCoinCounterDigitCount(Int.MAX_VALUE))

        val initial = victoryCoinCounterFrame(487, 0f)
        assertEquals(0, initial.currentAmount)
        assertEquals(1, initial.nextAmount)
        assertEquals(5, initial.digitCount)

        val rolling = victoryCoinCounterFrame(487, 0.5f)
        assertEquals(243, rolling.currentAmount)
        assertEquals(244, rolling.nextAmount)
        assertEquals(0.5f, rolling.digitProgress, 0.001f)

        val settled = victoryCoinCounterFrame(487, 1f)
        assertEquals(487, settled.currentAmount)
        assertEquals(487, settled.nextAmount)
        assertEquals(0f, settled.digitProgress)

        val large = victoryCoinCounterFrame(Int.MAX_VALUE, 1f)
        assertEquals(Int.MAX_VALUE, large.currentAmount)
        assertEquals(10, large.digitCount)
    }

    @Test
    fun `rolling counter widens for larger numbers while keeping symmetric side padding`() {
        val base = victoryCoinCollectionLayout(720f, 1600f).counter
        val fiveDigits = victoryCoinCounterDisplayBounds(base, 5, 720f)
        val sevenDigits = victoryCoinCounterDisplayBounds(base, 7, 720f)
        val tenDigits = victoryCoinCounterDisplayBounds(base, 10, 720f)

        assertEquals(base.width, fiveDigits.width)
        assertTrue(sevenDigits.width > fiveDigits.width)
        assertEquals(720f * 0.92f, tenDigits.width, 0.001f)
        assertEquals(720f / 2f, tenDigits.left + tenDigits.width / 2f, 0.001f)
        assertTrue(tenDigits.left + 0.001f >= 720f * 0.04f)
    }

    @Test
    fun `rolling counter digit text stays inside its window with vertical breathing room`() {
        listOf(
            UiBounds(10f, 20f, 50f, 40f),
            UiBounds(0f, 0f, 12f, 18f)
        ).forEach { cell ->
            val text = victoryCoinCounterDigitTextBounds(cell)

            assertTrue(text.left >= cell.left)
            assertTrue(text.right <= cell.right)
            assertTrue(text.bottom > cell.bottom)
            assertTrue(text.top < cell.top)
            assertTrue(text.height < cell.height)
        }
    }

    @Test
    fun `victory coins follow a curved perspective path into the wallet`() {
        val start = victoryCoinFlightPoint(100f, 200f, 400f, 0f, 0f, 0, 720f, 1600f)
        val middle = victoryCoinFlightPoint(100f, 200f, 400f, 0f, 0.5f, 0, 720f, 1600f)
        val end = victoryCoinFlightPoint(100f, 200f, 400f, 0f, 1f, 0, 720f, 1600f)

        assertEquals(100f, start.x)
        assertEquals(200f, start.y)
        assertEquals(0f, start.depth, 0.001f)
        assertTrue(middle.x > 250f)
        assertTrue(middle.y > 100f)
        assertEquals(1f, middle.depth, 0.001f)
        assertEquals(400f, end.x, 0.001f)
        assertEquals(0f, end.y, 0.001f)
        assertEquals(0f, end.depth, 0.001f)
    }

    @Test
    fun `victory hero floats without drifting from its center`() {
        val base = UiBounds(24f, 600f, 300f, 200f)
        val animated = victoryHeroFloatingBounds(base, 1.2f)

        assertTrue(animated.width > 0f)
        assertTrue(animated.height > 0f)
        assertEquals(base.left + base.width / 2f, animated.left + animated.width / 2f, 0.001f)
        assertTrue(animated.bottom != base.bottom)

        listOf(320f to 568f, 360f to 800f, 720f to 1280f).forEach { (width, height) ->
            listOf(0f, 0.8f, 1.6f, 3.2f).forEach { elapsed ->
                val floating = victoryHeroFloatingBounds(base, elapsed)
                assertTrue(floating.width > 0f)
                assertTrue(floating.height > 0f)
            }
        }
    }

    @Test
    fun `victory reduced motion skips entrance and hero movement`() {
        val bounds = UiBounds(24f, 600f, 300f, 200f)

        assertEquals(1f, victoryEntranceProgress(0f, 0.55f, 0.5f, reducedMotion = true))
        assertEquals(
            bounds,
            victoryHeroFloatingBounds(bounds, elapsed = 2f, reducedMotion = true)
        )
        assertEquals(0f, victoryEntranceProgress(0f, 0.55f, 0.5f))
    }

    @Test
    fun `victory time formats available durations and marks missing duration`() {
        assertEquals("--", formatVictoryTime(0L))
        assertEquals("--", formatVictoryTime(-1L))
        assertEquals("0:07", formatVictoryTime(7_999L))
        assertEquals("12:03", formatVictoryTime(723_000L))
    }

    @Test
    fun `victory message reflects stars and personal best`() {
        assertEquals(
            "Perfect parking!",
            victoryCelebrationMessage(3, 10, 10).headline
        )
        assertEquals(
            "New personal best!",
            victoryCelebrationMessage(3, 10, 0).detail
        )
        assertEquals(
            "New personal best!",
            victoryCelebrationMessage(3, 10, 11).detail
        )
        assertEquals(
            "You matched your best: 10 moves!",
            victoryCelebrationMessage(2, 10, 10).detail
        )
        assertEquals(
            "Replay to beat 8 moves!",
            victoryCelebrationMessage(1, 10, 8).detail
        )
    }

    @Test
    fun `victory entrances are sequential and bounce without negative scale`() {
        assertEquals(0f, victoryEntranceProgress(0.1f, 0.2f, 0.4f))
        assertEquals(0.5f, victoryEntranceProgress(0.4f, 0.2f, 0.4f))
        assertEquals(1f, victoryEntranceProgress(0.8f, 0.2f, 0.4f))
        assertEquals(0f, victoryBounceScale(0f))
        assertTrue(victoryBounceScale(0.5f) > 0.5f)
        assertEquals(1f, victoryBounceScale(1f))
    }

    @Test
    fun `earned victory stars pulse rotate and twinkle within restrained bounds`() {
        (0..2).forEach { index ->
            listOf(0f, 0.7f, 1.9f, 4.2f).forEach { elapsed ->
                assertTrue(victoryStarPulse(elapsed, index) in 0.974f..1.026f)
                assertTrue(victoryStarRotation(elapsed, index) in -2.201f..2.201f)
                assertTrue(victoryStarTwinkle(elapsed, index) in 0f..1f)
            }
            assertEquals(1f, victoryStarPulse(3f, index, reducedMotion = true))
            assertEquals(0f, victoryStarRotation(3f, index, reducedMotion = true))
            assertEquals(0f, victoryStarTwinkle(3f, index, reducedMotion = true))
        }
    }

    @Test
    fun `victory stats dividers sit between row labels`() {
        val panelTop = 240f
        val panelHeight = 180f
        val rowCount = 3

        (1 until rowCount).forEach { dividerIndex ->
            val dividerY = victoryStatsDividerY(panelTop, panelHeight, rowCount, dividerIndex)
            val upperRowCenter = victoryStatsRowCenter(panelTop, panelHeight, rowCount, dividerIndex - 1)
            val lowerRowCenter = victoryStatsRowCenter(panelTop, panelHeight, rowCount, dividerIndex)

            assertTrue(dividerY < upperRowCenter)
            assertTrue(dividerY > lowerRowCenter)
        }
    }

    @Test
    fun `Android back and escape dispatch the supplied screen action`() {
        var actions = 0
        val back: () -> Unit = { actions++; Unit }

        assertFalse(dispatchBackAction(7, 4, 27, back))
        assertTrue(dispatchBackAction(4, 4, 27, back))
        assertTrue(dispatchBackAction(27, 4, 27, back))
        assertEquals(2, actions)
    }

    @Test
    fun `navigation stack returns to the previous route and can reset home`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.LEVELS)
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)

        assertEquals(ScreenRoute.PAUSE, navigation.current)
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.GAMEPLAY, navigation.back())
        assertFalse(navigation.isGameplayPaused)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.SETTINGS)
        assertTrue(navigation.isGameplayPaused)
        navigation.goHome()
        assertEquals(ScreenRoute.HOME, navigation.current)
        assertEquals(ScreenRoute.HOME, navigation.back())
        assertEquals(null, navigation.previous)
    }

    @Test
    fun `cancelled level loading returns to the tutorial screen`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.TUTORIAL)
        navigation.navigate(ScreenRoute.LOADING)

        assertEquals(ScreenRoute.TUTORIAL, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
    }

    @Test
    fun `about screen returns to settings`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.SETTINGS)
        navigation.navigate(ScreenRoute.ABOUT)

        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.SETTINGS, navigation.back())
        assertTrue(navigation.isGameplayPaused)
    }

    @Test
    fun `about layout keeps branding content and footer aligned across aspect ratios`() {
        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            412f to 915f,
            720f to 1600f,
            800f to 480f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = aboutScreenLayout(width, height)

            assertAboutLayoutFits(layout, width, height)
            assertTrue(layout.gameIcon.left >= 0f && layout.gameIcon.right <= width)
            assertTrue(layout.gameIcon.bottom >= 0f && layout.gameIcon.top <= height)
            assertTrue(layout.gameIcon.bottom > layout.gameNameY)
            assertTrue(layout.gameNameY > layout.taglineY)
            assertTrue(layout.gameTitleRibbon.left >= 0f)
            assertTrue(layout.gameTitleRibbon.right <= width)
            assertTrue(layout.gameTitleRibbon.bottom > layout.taglineY)
            assertTrue(layout.taglineY > layout.content.top)
            assertTrue(layout.content.left >= layout.panel.left)
            assertTrue(layout.content.right <= layout.panel.right)
            assertTrue(layout.content.bottom > layout.panel.bottom)
            assertTrue(layout.content.top < layout.panel.top)
            assertTrue(layout.footerDecoration.left >= layout.panel.left)
            assertTrue(layout.footerDecoration.right <= layout.panel.right)
            assertTrue(layout.footerDecoration.bottom >= layout.panel.bottom)
            assertTrue(layout.footerDecoration.top < layout.content.bottom)
            assertTrue(layout.scrollTrack.left > layout.content.right)
            assertTrue(layout.scrollTrack.top <= layout.content.top)
            assertTrue(layout.scrollTrack.bottom >= layout.content.bottom)
        }
    }

    @Test
    fun `pause menu keeps its four aligned actions and bottom decoration clear across screen sizes`() {
        listOf(
            320f to 480f,
            320f to 568f,
            360f to 800f,
            720f to 1600f,
            800f to 480f,
            1280f to 720f
        ).forEach { (width, height) ->
            val pause = pauseScreenLayout(width, height)
            val actions = pause.buttons
            assertEquals(4, actions.size)
            assertTrue(pause.panel.left >= 0f && pause.panel.bottom >= 0f)
            assertTrue(pause.panel.right <= width && pause.panel.top <= height)
            assertTrue(pause.panel.height in (height * 0.55f)..(height * 0.60f))
            assertEquals(height * 0.12f, pause.panel.bottom, 0.01f)
            assertTrue(pause.header.left >= 0f && pause.header.bottom >= 0f)
            assertTrue(pause.header.right <= width && pause.header.top <= height)
            assertTrue(pause.header.bottom < pause.panel.top)
            assertTrue(actions.all { it.height >= MIN_UI_TOUCH_TARGET })
            assertTrue(actions.all { it.left >= pause.panel.left && it.right <= pause.panel.right })
            assertTrue(actions.all { it.bottom >= pause.panel.bottom && it.top <= pause.panel.top })
            assertTrue(actions.all { it.width == actions.first().width && it.height == actions.first().height })
            assertTrue(actions.all { it.left == actions.first().left })
            val buttonCenters = actions.map { it.bottom + it.height / 2f }
            val buttonSteps = buttonCenters.zipWithNext { first, second -> first - second }
            assertTrue(buttonSteps.all { it in (height * 0.098f)..(height * 0.103f) })
            assertTrue(
                actions.last().bottom - pause.panel.bottom >= pause.panel.height * 0.20f,
                "Home action leaves insufficient room for the panel's car decoration at ${width}x$height."
            )
            actions.indices.forEach { first ->
                (first + 1 until actions.size).forEach { second ->
                    val a = actions[first]
                    val b = actions[second]
                    assertTrue(
                        a.bottom >= b.top || b.bottom >= a.top,
                        "Pause actions $first and $second overlap at ${width}x$height."
                    )
                }
            }
        }
    }

    @Test
    fun `tall pause layout keeps the panel above the footer`() {
        listOf(360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = pauseScreenLayout(width, height)

            assertTrue(
                layout.panel.bottom >= height * 0.004f,
                "Pause panel covers the footer area at ${width}x$height."
            )
            assertTrue(layout.buttons.last().bottom > layout.panel.bottom)
        }
    }

    @Test
    fun `back routing preserves gameplay through pause settings and duplicate routes`() {
        val navigation = ScreenNavigation()
        navigation.navigate(ScreenRoute.LEVELS)
        navigation.navigate(ScreenRoute.GAMEPLAY)
        navigation.navigate(ScreenRoute.PAUSE)
        navigation.navigate(ScreenRoute.PAUSE)

        assertEquals(ScreenRoute.GAMEPLAY, navigation.previous)
        navigation.navigate(ScreenRoute.SETTINGS)
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.PAUSE, navigation.back())
        assertTrue(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.GAMEPLAY, navigation.back())
        assertFalse(navigation.isGameplayPaused)
        assertEquals(ScreenRoute.LEVELS, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
        assertEquals(ScreenRoute.HOME, navigation.back())
    }

    @Test
    fun `level completion preserves best stars and unlocks levels in the first pack by default`() {
        val store = MemoryLevelProgressStore()
        val progress = LevelProgressRepository(store)
        val levelIds = (1..100).map { "level-$it" }

        (0..29).forEach { assertTrue(progress.isUnlocked(levelIds, it)) }
        (30..99).forEach { assertFalse(progress.isUnlocked(levelIds, it)) }
        progress.recordCompletion("level-1", 2)
        progress.recordCompletion("level-1", 1)
        assertEquals(24_000L, progress.recordBestTime("level-1", 24_000L))
        assertEquals(24_000L, progress.recordBestTime("level-1", 31_000L))
        assertEquals(6, progress.recordBestMoves("level-1", 6))
        assertEquals(4, progress.recordBestMoves("level-1", 4))
        assertEquals(4, progress.recordBestMoves("level-1", 8))

        assertEquals(2, progress.stars("level-1"))
        assertEquals(24_000L, progress.bestTimeMillis("level-1"))
        assertEquals(4, progress.bestMoves("level-1"))
        assertTrue(progress.isUnlocked(levelIds, 1))
        assertEquals(3, LevelProgressRepository.starsForMoves(4, 4))
        assertEquals(2, LevelProgressRepository.starsForMoves(6, 4))
        assertEquals(1, LevelProgressRepository.starsForMoves(7, 4))
        assertFailsWith<IllegalArgumentException> {
            LevelProgressRepository.starsForMoves(3, 4)
        }
    }

    @Test
    fun `victory personal best message uses the prior best before saving the new result`() {
        val preferences = MemoryPreferences()
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        val firstPreviousBest = progress.bestMoves("level-1")
        val firstBest = progress.recordBestMoves("level-1", 10)

        assertEquals(10, firstBest)
        assertEquals(
            "New personal best!",
            victoryCelebrationMessage(3, 10, firstPreviousBest).detail
        )

        val previousBest = progress.bestMoves("level-1")
        val replayBest = progress.recordBestMoves("level-1", 12)
        assertEquals(10, replayBest)
        assertEquals(
            "Replay to beat 10 moves!",
            victoryCelebrationMessage(2, 12, previousBest).detail
        )
    }

    @Test
    fun `packs unlock only after every level in the exact milestone range is completed`() {
        val progress = LevelProgressRepository(MemoryLevelProgressStore())
        val levelIds = (1..130).map { "level-$it" }

        progress.selectLevel("level-30")
        assertFalse(progress.isLevelUnlocked("level-31", levelIds))
        (1..29).forEach { progress.recordCompletion("level-$it", 1) }
        assertFalse(progress.isLevelUnlocked("level-31", levelIds))
        val firstPackMilestone = progress.recordCompletion("level-30", 1)
        assertTrue(progress.isLevelUnlocked("level-31", levelIds))
        assertEquals(
            LevelPackCatalog.packs[1],
            progress.claimPackUnlockCelebration(levelIds, "level-30", firstPackMilestone)
        )

        (31..49).forEach { progress.recordCompletion("level-$it", 1) }
        assertFalse(progress.isLevelUnlocked("level-51", levelIds))
        val secondPackMilestone = progress.recordCompletion("level-50", 1)
        assertTrue(progress.isLevelUnlocked("level-51", levelIds))
        assertEquals(
            LevelPackCatalog.packs[2],
            progress.claimPackUnlockCelebration(levelIds, "level-50", secondPackMilestone)
        )

        (51..79).forEach { progress.recordCompletion("level-$it", 1) }
        assertFalse(progress.isLevelUnlocked("level-81", levelIds))
        val thirdPackMilestone = progress.recordCompletion("level-80", 1)
        assertTrue(progress.isLevelUnlocked("level-81", levelIds))
        assertEquals(
            LevelPackCatalog.packs[3],
            progress.claimPackUnlockCelebration(levelIds, "level-80", thirdPackMilestone)
        )

        (81..99).forEach { progress.recordCompletion("level-$it", 1) }
        val fourthPackMilestone = progress.recordCompletion("level-100", 1)
        assertTrue(progress.isLevelUnlocked("level-101", levelIds))
        assertEquals(
            LevelPackCatalog.packs[4],
            progress.claimPackUnlockCelebration(levelIds, "level-100", fourthPackMilestone)
        )
    }

    @Test
    fun `pack catalogue preserves existing ranges and adds the approved fifth range`() {
        val progress = LevelProgressRepository(MemoryLevelProgressStore())
        val levelIds = (1..130).map { "level-$it" }

        assertEquals(
            listOf(1..30, 31..50, 51..80, 81..100, 101..130),
            LevelPackCatalog.packs.map { it.firstLevel..it.lastLevel }
        )
        assertEquals(listOf(true, false, false, false, false), progress.packProgress(levelIds).map { it.unlocked })
        assertEquals(
            listOf(
                "0/30 levels completed",
                "0/20 levels completed",
                "0/30 levels completed",
                "0/20 levels completed",
                "0/30 levels completed"
            ),
            progress.packProgress(levelIds).map { it.progressLabel }
        )
    }

    @Test
    fun `pack progress counts only its own levels while locked and survives restart`() {
        val preferences = MemoryPreferences()
        val levelIds = (1..130).map { "level-$it" }
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        fun assertPackProgress(
            repository: LevelProgressRepository,
            completedCounts: List<Int>,
            unlockedPacks: List<Boolean>
        ) {
            val statuses = repository.packProgress(levelIds)
            assertEquals(completedCounts, statuses.map { it.completedCount })
            assertEquals(LevelPackCatalog.packs.map { it.levelCount }, statuses.map { it.progressTotal })
            assertEquals(unlockedPacks, statuses.map { it.unlocked })
            assertEquals(
                statuses.map { "${it.completedCount}/${it.pack.levelCount} levels completed" },
                statuses.map { it.progressLabel }
            )
        }

        assertPackProgress(progress, listOf(0, 0, 0, 0, 0), listOf(true, false, false, false, false))

        (1..5).forEach { progress.recordCompletion("level-$it", 1) }
        (31..33).forEach { progress.recordCompletion("level-$it", 1) }
        (51..54).forEach { progress.recordCompletion("level-$it", 1) }
        assertPackProgress(progress, listOf(5, 3, 4, 0, 0), listOf(true, false, false, false, false))

        val afterRestart = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        assertPackProgress(afterRestart, listOf(5, 3, 4, 0, 0), listOf(true, false, false, false, false))

        (6..30).forEach { afterRestart.recordCompletion("level-$it", 1) }
        assertPackProgress(afterRestart, listOf(30, 3, 4, 0, 0), listOf(true, true, false, false, false))

        (1..130).forEach { afterRestart.recordCompletion("level-$it", 1) }
        assertPackProgress(afterRestart, listOf(30, 20, 30, 20, 30), listOf(true, true, true, true, true))
    }

    @Test
    fun `existing completed users receive only the new pack five celebration once`() {
        val store = MemoryLevelProgressStore()
        val progress = LevelProgressRepository(store)
        val levelIds = (1..130).map { "level-$it" }
        (1..100).forEach { progress.recordCompletion("level-$it", 1) }

        assertTrue(progress.isLevelUnlocked("level-101", levelIds))
        assertEquals(
            LevelPackCatalog.packs[4],
            progress.claimPackFiveUnlockCelebrationForExistingPlayers(levelIds)
        )
        assertNull(progress.claimPackFiveUnlockCelebrationForExistingPlayers(levelIds))
        assertFalse(store.hasSeenPackUnlockCelebration("pack-2"))
        assertFalse(store.hasSeenPackUnlockCelebration("pack-3"))
        assertFalse(store.hasSeenPackUnlockCelebration("pack-4"))
    }

    @Test
    fun `missing an earlier completion keeps later packs locked`() {
        val progress = LevelProgressRepository(MemoryLevelProgressStore())
        val levelIds = (1..100).map { "level-$it" }

        (1..50).filterNot { it == 17 }.forEach {
            progress.recordCompletion("level-$it", 1)
        }

        assertFalse(progress.isLevelUnlocked("level-31", levelIds))
        assertFalse(progress.isLevelUnlocked("level-51", levelIds))
        assertFalse(progress.packProgress(levelIds)[1].unlocked)
        assertEquals("20/20 levels completed", progress.packProgress(levelIds)[1].progressLabel)
    }

    @Test
    fun `replaying a completed level neither inflates progress nor repeats its pack celebration`() {
        val store = MemoryLevelProgressStore()
        val progress = LevelProgressRepository(store)
        val levelIds = (1..100).map { "level-$it" }

        (1..29).forEach { progress.recordCompletion("level-$it", 1) }
        assertTrue(progress.recordCompletion("level-30", 2))
        assertEquals("pack-2", progress.claimPackUnlockCelebration(levelIds, "level-30", true)?.id)
        assertFalse(progress.recordCompletion("level-30", 3))
        assertEquals(3, progress.stars("level-30"))
        assertNull(progress.claimPackUnlockCelebration(levelIds, "level-30", false))
        assertEquals(30, progress.packProgress(levelIds)[0].completedCount)
    }

    @Test
    fun `existing first thirty level records unlock pack two and celebration state persists`() {
        val preferences = MemoryPreferences()
        val levelIds = (1..100).map { "level-$it" }
        val beforeRestart = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        val firstCompletionResults = (1..30).map { beforeRestart.recordCompletion("level-$it", 2) }
        beforeRestart.selectLevel("level-28")
        val packTwo = LevelPackCatalog.packs[1]
        assertEquals(
            packTwo,
            beforeRestart.claimPackUnlockCelebration(
                levelIds,
                "level-30",
                firstCompletionResults.last()
            )
        )

        val afterRestart = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        assertTrue(afterRestart.isLevelUnlocked("level-31", levelIds))
        assertEquals(30, afterRestart.packProgress(levelIds)[0].completedCount)
        assertEquals("level-28", afterRestart.currentLevelId())
        assertNull(afterRestart.claimPackUnlockCelebration(levelIds, "level-30", false))
    }

    @Test
    fun `saved coin balance survives level selection and repository recreation`() {
        val preferences = MemoryPreferences()
        preferences.putInteger("coins", 20)
        val initialProgress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        initialProgress.recordCompletion("level-1", 2)
        initialProgress.recordBestTime("level-1", 24_000L)
        initialProgress.recordBestMoves("level-1", 7)

        assertEquals(20, initialProgress.coinBalance())
        assertEquals(30, initialProgress.addCoins(10))
        initialProgress.selectLevel("level-1")

        val restartedProgress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        assertEquals(30, restartedProgress.coinBalance())
        assertEquals(2, restartedProgress.stars("level-1"))
        assertEquals(24_000L, restartedProgress.bestTimeMillis("level-1"))
        assertEquals(7, restartedProgress.bestMoves("level-1"))
        assertTrue(restartedProgress.isUnlocked(listOf("level-1", "level-2"), 1))
        assertEquals("level-1", preferences.getString("current-level"))
        assertEquals(30, preferences.getInteger("coins", 0))
    }

    @Test
    fun `legacy progress migrates without replacing valid records and repairs partial values`() {
        val preferences = MemoryPreferences().apply {
            putInteger("stars.level-1", 2)
            putString("stars.level-2", "damaged")
            putLong("best-time.level-1", 25_000L)
            putLong("best-time.level-2", -1L)
            putInteger("best-moves.level-1", 8)
            putString("best-moves.level-2", "damaged")
            putString("current-level", "level-1")
            putInteger("coins", -7)
            putBoolean("pack-unlock-celebrated.pack-2", true)
            putString("save-version", "damaged")
        }

        val progress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))

        assertEquals(2, progress.stars("level-1"))
        assertEquals(0, progress.stars("level-2"))
        assertEquals(25_000L, progress.bestTimeMillis("level-1"))
        assertEquals(0L, progress.bestTimeMillis("level-2"))
        assertEquals(8, progress.bestMoves("level-1"))
        assertEquals(0, progress.bestMoves("level-2"))
        assertEquals("level-1", progress.currentLevelId())
        assertEquals(0, progress.coinBalance())
        assertTrue(preferences.getBoolean("pack-unlock-celebrated.pack-2", false))
        assertEquals(1, preferences.getInteger("save-version", 0))
    }

    @Test
    fun `future progress save version is rejected without changing saved data`() {
        val preferences = MemoryPreferences().apply {
            putInteger("save-version", 2)
            putInteger("stars.level-1", 2)
        }

        assertFailsWith<IllegalStateException> {
            PreferencesLevelProgressStore(preferences)
        }
        assertEquals(2, preferences.getInteger("save-version", 0))
        assertEquals(2, preferences.getInteger("stars.level-1", 0))
    }

    @Test
    fun `coin balance defaults to zero without granting coins`() {
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(MemoryPreferences()))

        assertEquals(0, progress.coinBalance())
    }

    @Test
    fun `ui settings persist scale vibration and tutorial state`() {
        val preferences = MemoryPreferences()
        val repository = UiSettingsRepository(PreferencesUiSettingsStore(preferences))

        assertEquals(UiSettings(), repository.settings)
        repository.setVibrationEnabled(true)
        repository.setUiScale(1.15f)
        repository.markTutorialSeen()
        repository.setReducedMotionEnabled(true)
        repository.setParticleEffectsEnabled(false)

        assertEquals(
            UiSettings(
                vibrationEnabled = true,
                uiScale = 1.15f,
                tutorialSeen = true,
                reducedMotionEnabled = true,
                particleEffectsEnabled = false
            ),
            PreferencesUiSettingsStore(preferences).load()
        )
    }

    @Test
    fun `system reduced motion and saved user preference combine without changing defaults`() {
        var systemReducedMotion = false
        val repository = UiSettingsRepository(
            PreferencesUiSettingsStore(MemoryPreferences()),
            ReducedMotionPreference { systemReducedMotion }
        )

        assertFalse(repository.isReducedMotionEnabled())
        assertTrue(repository.settings.particleEffectsEnabled)
        systemReducedMotion = true
        assertTrue(repository.isReducedMotionEnabled())
        systemReducedMotion = false
        repository.setReducedMotionEnabled(true)
        assertTrue(repository.isReducedMotionEnabled())
        repository.setReducedMotionEnabled(false)
        assertFalse(repository.isReducedMotionEnabled())
    }

    @Test
    fun `ui scale is clamped to supported bounds`() {
        val repository = UiSettingsRepository(PreferencesUiSettingsStore(MemoryPreferences()))

        repository.setUiScale(5f)
        assertEquals(UiSettings.MAX_UI_SCALE, repository.settings.uiScale)
        repository.setUiScale(0f)
        assertEquals(UiSettings.MIN_UI_SCALE, repository.settings.uiScale)
    }

    @Test
    fun `settings controls fit without overlap in portrait layouts`() {
        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            400f to 800f,
            720f to 1600f
        )
            .forEach { (width, height) ->
                val panel = settingsPanelBounds(width, height)
                val rows = (0 until SETTINGS_ROW_COUNT).map { settingsRowBounds(it, width, height) }
                val sliders = (0..1).map { settingsAudioSliderBounds(it, width, height) }
                val toggles = (0..4).map { settingsToggleBounds(it, width, height) }
                assertTrue(rows.all {
                    it.left >= panel.left && it.right <= panel.right &&
                        it.bottom >= panel.bottom && it.top <= panel.top
                }, "Settings rows exceed the panel at ${width}x$height: $rows")
                assertTrue(
                    rows.zipWithNext().all { (upper, lower) ->
                        upper.bottom - lower.top in 0f..3.1f
                    },
                    "Settings card gaps are too large at ${width}x$height."
                )
                rows.indices.forEach { first ->
                    (first + 1 until rows.size).forEach { second ->
                        val a = rows[first]
                        val b = rows[second]
                        assertTrue(
                            a.right <= b.left || b.right <= a.left || a.top <= b.bottom || b.top <= a.bottom,
                            "Settings rows $first and $second overlap at ${width}x$height."
                        )
                    }
                }
                assertTrue(sliders.indices.all {
                    sliders[it].left >= rows[it].left && sliders[it].right < toggles[it].left &&
                        sliders[it].top <= rows[it].top && sliders[it].bottom >= rows[it].bottom
                }, "Audio sliders do not fit their rows at ${width}x$height.")
                assertTrue(toggles.indices.all {
                    toggles[it].left >= rows[it].left && toggles[it].right <= rows[it].right &&
                        toggles[it].bottom >= rows[it].bottom && toggles[it].top <= rows[it].top &&
                        toggles[it].width >= 44f && toggles[it].height >= 44f
                }, "Settings toggles do not fit their rows at ${width}x$height.")
            }
    }

    @Test
    fun `notification settings rows and controls align across screen sizes`() {
        listOf(
            320f to 400f,
            320f to 568f,
            360f to 800f,
            400f to 800f,
            720f to 1600f,
            800f to 400f
        ).forEach { (width, height) ->
            val panel = settingsPanelBounds(width, height)
            val rows = (0 until NOTIFICATION_SETTINGS_ROW_COUNT).map {
                notificationSettingsRowBounds(it, width, height)
            }
            val toggles = (0 until NOTIFICATION_SETTINGS_TOGGLE_COUNT).map {
                notificationSettingsToggleBounds(it, width, height)
            }

            assertTrue(rows.all {
                it.left >= panel.left && it.right <= panel.right &&
                    it.bottom >= panel.bottom && it.top <= panel.top
            }, "Notification rows exceed the panel at ${width}x$height: $rows")
            assertTrue(rows.all { it.height == rows.first().height },
                "Notification rows have inconsistent heights at ${width}x$height.")
            rows.zipWithNext().forEach { (upper, lower) ->
                assertTrue(upper.bottom >= lower.top,
                    "Notification rows overlap at ${width}x$height.")
                assertEquals(
                    rows.first().bottom - rows[1].top,
                    upper.bottom - lower.top,
                    0.01f,
                    "Notification row spacing is inconsistent at ${width}x$height."
                )
            }
            assertTrue(toggles.indices.all {
                val row = rows[it]
                val toggle = toggles[it]
                toggle.left >= row.left && toggle.right <= row.right &&
                    toggle.bottom >= row.bottom && toggle.top <= row.top &&
                    toggle.width >= MIN_UI_TOUCH_TARGET && toggle.height >= MIN_UI_TOUCH_TARGET
            }, "Notification switches do not fit their rows at ${width}x$height.")
        }
    }

    @Test
    fun `subscription actions fit inside the settings panel on small phones`() {
        listOf(320f to 400f, 320f to 568f, 360f to 800f, 720f to 1600f)
            .forEach { (width, height) ->
                val panel = settingsSubscriptionPanelBounds(width, height)
                val actions = (0..3).map {
                    settingsSubscriptionActionBounds(it, width, height)
                }
                assertTrue(actions.all {
                    it.left >= panel.left && it.right <= panel.right &&
                        it.bottom >= panel.bottom && it.top <= panel.top &&
                        it.width > 0f && it.height >= MIN_UI_TOUCH_TARGET
                }, "Subscription controls exceed the panel at ${width}x$height: $actions")
                actions.indices.forEach { first ->
                    (first + 1 until actions.size).forEach { second ->
                        val a = actions[first]
                        val b = actions[second]
                        assertTrue(
                            a.top <= b.bottom || b.top <= a.bottom,
                            "Subscription actions $first and $second overlap at ${width}x$height."
                        )
                    }
                }
            }
    }

    @Test
    fun `home elements fit without overlap in portrait layouts`() {
            listOf(320f to 480f, 320f to 568f, 360f to 800f, 400f to 800f, 720f to 1600f, 800f to 480f)
                .forEach { (width, height) ->
                    val layout = homeScreenLayout(width, height)
                    val elements = listOf(
                        layout.brand,
                        layout.walletBalance,
                        layout.awards,
                        layout.play,
                        layout.levels,
                        layout.tutorial,
                        layout.settings,
                        layout.about,
                        layout.rate,
                        layout.exit
                    )
                    assertTrue(elements.all {
                        it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                    }, "Home elements exceed the viewport at ${width}x$height: $elements")
                    assertTrue(layout.walletBalance.height >= MIN_UI_TOUCH_TARGET)
                    assertTrue(layout.awards.height >= MIN_UI_TOUCH_TARGET)
                    val horizontalSafeInset = maxOf(24f, width * 0.035f)
                    val topSafeInset = maxOf(18f, height * 0.02f)
                    assertTrue(layout.walletBalance.left >= horizontalSafeInset)
                    assertTrue(layout.awards.right <= width - horizontalSafeInset + 0.01f)
                    assertTrue(layout.walletBalance.top <= height - topSafeInset)
                    assertEquals(layout.walletBalance.bottom, layout.awards.bottom)
                    assertEquals(layout.walletBalance.height, layout.awards.height)
                    assertTrue(layout.walletBalance.width > layout.awards.width)
                    assertEquals(
                        maxOf(5f, width * 0.015f),
                        layout.awards.left - layout.walletBalance.right,
                        0.01f
                    )
                    listOf(
                        layout.walletCoinIcon,
                        layout.walletAmount,
                        layout.walletPlus
                    ).forEach { component ->
                        assertTrue(
                            component.left >= layout.walletBalance.left &&
                                component.right <= layout.walletBalance.right &&
                                component.bottom >= layout.walletBalance.bottom &&
                                component.top <= layout.walletBalance.top,
                            "Coin HUD content exceeds its pill at ${width}x$height."
                        )
                    }
                    listOf(layout.awardsTrophy, layout.awardsLabel).forEach { component ->
                        val parent = layout.awards
                        assertTrue(
                            component.left >= parent.left &&
                                component.right <= parent.right &&
                                component.bottom >= parent.bottom &&
                                component.top <= parent.top,
                            "HUD icon or label exceeds its button at ${width}x$height."
                        )
                    }
                    assertTrue(
                        layout.awardsTrophy.right <= layout.awardsLabel.left,
                        "Awards icon and label overlap at ${width}x$height."
                    )
                    assertTrue(
                        layout.awardsTrophy.left >= layout.awards.left &&
                            layout.awardsLabel.right <= layout.awards.right,
                        "Awards icon or label is cropped at ${width}x$height."
                    )
                    assertTrue(
                        layout.awardsLabel.width >= layout.awards.width * 0.45f,
                        "Awards label is too narrow at ${width}x$height."
                    )
                    assertEquals(
                        layout.walletBalance.bottom + layout.walletBalance.height / 2f,
                        layout.walletAmount.bottom + layout.walletAmount.height / 2f,
                        0.01f,
                        "Wallet balance text bounds are not vertically centered at ${width}x$height."
                    )
                    assertEquals(
                        layout.walletBalance.bottom + layout.walletBalance.height / 2f,
                        layout.walletPlus.bottom + layout.walletPlus.height / 2f,
                        0.01f,
                        "Wallet plus text bounds are not vertically centered at ${width}x$height."
                    )
                    assertEquals(
                        layout.awards.bottom + layout.awards.height / 2f,
                        layout.awardsLabel.bottom + layout.awardsLabel.height / 2f,
                        0.01f,
                        "Awards label is not vertically centered at ${width}x$height."
                    )
                    assertTrue(layout.brand.top <= layout.walletBalance.bottom)
                    val interactiveElements = listOf(
                        layout.walletBalance,
                        layout.awards,
                        layout.play,
                        layout.levels,
                        layout.tutorial,
                        layout.settings,
                        layout.about,
                        layout.rate,
                        layout.exit
                    )
                    interactiveElements.indices.forEach { first ->
                        (first + 1 until interactiveElements.size).forEach { second ->
                            val a = interactiveElements[first]
                            val b = interactiveElements[second]
                            assertTrue(
                                a.right <= b.left || b.right <= a.left || a.top <= b.bottom || b.top <= a.bottom,
                                "Home controls $first and $second overlap at ${width}x$height."
                            )
                        }
                    }
                    listOf(
                        layout.play,
                        layout.walletBalance,
                        layout.awards,
                        layout.levels,
                        layout.tutorial,
                        layout.about,
                        layout.rate,
                        layout.exit
                    ).forEach { element ->
                        assertTrue(
                            layout.brand.right <= element.left || element.right <= layout.brand.left ||
                                layout.brand.top <= element.bottom || element.top <= layout.brand.bottom,
                            "Home brand overlaps a content element at ${width}x$height."
                        )
                    }
                }
    }

    @Test
    fun `home settings button sits beside the single about button in the footer`() {
        listOf(320f to 568f, 360f to 800f, 400f to 800f, 720f to 1600f)
            .forEach { (width, height) ->
                val layout = homeScreenLayout(width, height)
                assertTrue(layout.settings.right <= layout.about.left)
                assertTrue(layout.settings.top <= layout.about.top)
                assertTrue(layout.settings.bottom >= layout.about.bottom)
                assertTrue(layout.settings.top < height * 0.2f)
            }

    }

    @Test
    fun `awards statistics rows and controls fit portrait and landscape layouts`() {
        listOf(
            320f to 568f,
            320f to 500f,
            320f to 460f,
            320f to 370f,
            360f to 800f,
            720f to 1600f,
            1280f to 720f
        ).forEach { (width, height) ->
            listOf(AWARDS_PER_PAGE, AWARDS_PER_PAGE - 1).forEach { rowCount ->
                val layout = awardsScreenLayout(width, height, rowCount)
                val bounds = listOf(
                    layout.headerLogo,
                    layout.backButton,
                    layout.achievementPanel,
                    layout.previous,
                    layout.back,
                    layout.next
                ) + layout.statisticCards + layout.achievementRows

                assertTrue(
                    bounds.all {
                        it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                    },
                    "Awards bounds exceed ${width}x$height."
                )
                assertTrue(
                    layout.headerLogo.right <= layout.backButton.left ||
                        layout.backButton.right <= layout.headerLogo.left ||
                        layout.headerLogo.top <= layout.backButton.bottom ||
                        layout.backButton.top <= layout.headerLogo.bottom,
                    "Awards logo overlaps the back control at ${width}x$height."
                )
                assertTrue(
                    layout.statisticCards.none {
                        it.left < layout.headerLogo.right &&
                            layout.headerLogo.left < it.right &&
                            it.bottom < layout.headerLogo.top &&
                            layout.headerLogo.bottom < it.top
                    },
                    "Awards logo overlaps a statistic card at ${width}x$height."
                )
                assertTrue(layout.achievementPanel.top <= layout.statisticCards.last().bottom)
                assertTrue(height - layout.headerLogo.top >= height * 0.02f)
                assertTrue(height - layout.backButton.top >= height * 0.02f)
                assertTrue(layout.achievementRows.all {
                    it.left >= layout.achievementPanel.left &&
                        it.right <= layout.achievementPanel.right &&
                        it.bottom >= layout.achievementPanel.bottom &&
                        it.top <= layout.achievementPanel.top &&
                        it.height > 0f
                })
                layout.achievementRows.forEach { row ->
                    val status = awardsProgressLayout(row)
                    val lockCenter = status.lockIcon.left + status.lockIcon.width / 2f
                    val labelCenter = status.progressLabel.left + status.progressLabel.width / 2f
                    val barCenter = status.progressBar.left + status.progressBar.width / 2f

                    assertEquals(lockCenter, labelCenter, 0.01f)
                    assertEquals(labelCenter, barCenter, 0.01f)
                    assertTrue(status.lockIcon.bottom >= row.bottom)
                    assertTrue(status.lockIcon.top <= row.top)
                    assertTrue(status.progressLabel.bottom >= row.bottom)
                    assertTrue(status.progressLabel.top <= status.lockIcon.bottom)
                    assertTrue(status.progressBar.bottom >= row.bottom)
                    assertTrue(status.progressBar.top <= status.progressLabel.bottom)
                }
                listOf(layout.previous, layout.back, layout.next).forEach {
                    assertTrue(it.left >= layout.achievementPanel.left)
                    assertTrue(it.right <= layout.achievementPanel.right)
                    assertTrue(it.bottom >= layout.achievementPanel.bottom)
                    assertTrue(it.top <= layout.achievementPanel.top)
                }
                assertTrue(layout.achievementRows.zipWithNext().all { (first, second) ->
                    second.top <= first.bottom
                })
                assertTrue(layout.pageIndicatorY in layout.achievementPanel.bottom..layout.achievementPanel.top)
                assertTrue(layout.previous.height >= MIN_UI_TOUCH_TARGET)
                assertTrue(layout.back.height >= MIN_UI_TOUCH_TARGET)
                assertTrue(layout.next.height >= MIN_UI_TOUCH_TARGET)
                assertTrue(layout.previous.right <= layout.back.left)
                assertTrue(layout.back.right <= layout.next.left)
            }
        }
    }

    @Test
    fun `awards artwork is registered as individual sprites`() {
        val requiredPaths = listOf(
            "ui/awards/awards-header.png",
            "ui/awards/top-back-button.png",
            "ui/awards/icon-target.png",
            "ui/awards/icon-star-gold.png",
            "ui/awards/icon-stopwatch.png",
            "ui/awards/icon-directions.png",
            "ui/awards/icon-calendar.png",
            "ui/awards/indicator-claimed.png",
            "ui/awards/indicator-locked.png",
            "ui/awards/progress-track.png",
            "ui/awards/progress-fill.png",
            "ui/awards/value-pill.png",
            "ui/awards/previous-button.png",
            "ui/awards/footer-back-button.png",
            "ui/awards/next-button.png"
        )

        assertTrue(requiredPaths.all { it in UiAssetCatalog.assetPaths })
        assertEquals(
            UiAssetCatalog.assetPaths.size,
            UiAssetCatalog.assetPaths.distinct().size
        )
    }

    @Test
    fun `how to play layout fits tutorial art text and controls on portrait screens`() {
        listOf(320f to 568f, 360f to 800f, 400f to 800f, 768f to 1280f, 720f to 1600f)
            .forEach { (width, height) ->
                val layout = howToPlayScreenLayout(width, height)
                val bounds = listOf(
                    layout.panel,
                    layout.header,
                    layout.backButton,
                    layout.illustration,
                    layout.instruction,
                    layout.undoButton,
                    layout.hintButton,
                    layout.completionTip,
                    layout.previousButton,
                    layout.nextButton,
                    layout.startButton
                )

                bounds.forEach {
                    assertTrue(it.left >= 0f && it.bottom >= 0f)
                    assertTrue(
                        it.right <= width && it.top <= height,
                        "How to Play content exceeds ${width}x$height: $it"
                    )
                }
                assertTrue(layout.illustration.top <= layout.header.bottom)
                assertTrue(layout.illustration.bottom >= layout.instruction.top)
                assertTrue(layout.instruction.bottom >= layout.undoButton.top)
                assertTrue(layout.undoButton.bottom >= layout.completionTip.top)
                assertEquals(layout.undoButton.bottom, layout.hintButton.bottom, 0.01f)
                assertTrue(layout.completionTip.bottom >= layout.startButton.top)
                assertTrue(layout.completionTip.bottom > layout.previousButton.top)
                assertTrue(layout.startButton.top < layout.previousButton.bottom)
                assertTrue(layout.startButton.width / layout.startButton.height in 4f..4.3f)
                assertTrue(layout.previousButton.right < width / 2f)
                assertTrue(layout.nextButton.left > width / 2f)
            }
    }

    @Test
    fun `how to play instructions stay concise and complete on every page`() {
        val instructions = (0..2).map(::howToPlayInstruction)

        instructions.forEach { instruction ->
            val lines = instruction.lines()
            assertEquals(2, lines.size)
            assertTrue(lines.all { it.length <= 36 })
        }
        assertTrue(instructions[0].contains("green car"))
        assertTrue(instructions[1].contains("blocking cars"))
        assertTrue(instructions[2].contains("Undo") && instructions[2].contains("Hint"))
    }

    @Test
    fun `fixed camera keeps board cells directly touchable in portrait`() {
        listOf(320f to 720f, 400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val cell = Position(5, 3)
            val center = layout.cellCenter(cell)
            val screenY = height - center.y
            val worldY = height - screenY

            assertEquals(cell, layout.boardPositionAt(center.x, center.y))
            assertEquals(cell, layout.boardPositionAt(center.x, worldY))
            assertTrue(layout.boardLeft >= 0f && layout.boardRight <= width)
            assertTrue(layout.boardBottom >= 0f && layout.boardTop <= height)
        }
    }

    @Test
    fun `fixed camera keeps the board and city sidewalk inside portrait screens`() {
        listOf(320f to 720f, 400f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val sidewalk = RoadEnvironmentLayout.cityBounds(layout).sidewalk
            assertTrue(
                sidewalk.left >= 0f && sidewalk.right <= width,
                "Sidewalk was clipped by the horizontal viewport at ${width}x$height: $sidewalk"
            )
            assertTrue(
                sidewalk.bottom >= 0f && sidewalk.top <= height,
                "Sidewalk was clipped by the vertical viewport at ${width}x$height: $sidewalk"
            )
        }
    }

    @Test
    fun `undo hint restart and pause controls remain inside the fixed gameplay viewport`() {
        listOf(360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(12, 8))
            val controls = GameControlsLayout.create(width, height)
            val gameplayControls = listOf(
                controls.pause,
                controls.restart,
                controls.undo,
                controls.hint
            )
            gameplayControls.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            assertTrue(controls.undo.right < controls.hint.left)
            assertTrue(controls.pause.right < controls.restart.left)
            assertTrue(controls.pause.bottom > controls.undo.top)
        }
    }

    @Test
    fun `level selection pages levels within each pack and supports all one hundred levels`() {
        assertEquals(LEVELS_PER_PAGE, LEVEL_SELECTION_COLUMNS * LEVEL_SELECTION_ROWS)
        assertEquals(3, LEVEL_SELECTION_COLUMNS)
        assertEquals(5, LEVEL_SELECTION_ROWS)
        assertEquals(15, LEVELS_PER_PAGE)
        assertEquals(1, levelSelectionPageCount(0))
        assertEquals(1, levelSelectionPageCount(1))
        assertEquals(2, levelSelectionPageCount(30))
        assertEquals(2, levelSelectionPageCount(20))
        assertEquals(7, levelSelectionPageCount(100))
        assertEquals(7, levelSelectionPageCount(101))
        assertEquals(15, levelSelectionPageStart(1))
        assertEquals(30, levelSelectionPageStart(2))
    }

    @Test
    fun `level selection grid keeps larger cards clear of pagination and touch controls`() {
        listOf(320f to 720f, 360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val screen = levelSelectionScreenLayout(width, height)
            val grid = levelSelectionGridLayout(width, height, LEVELS_PER_PAGE)
            val cards = grid.cards

            assertEquals(15, cards.size)
            assertTrue(grid.top < levelSelectionPackTabBounds(width, height).first().bottom)
            assertTrue(grid.bottom > screen.panel.bottom + screen.panel.height * 0.09f)
            assertTrue(cards.all {
                it.left >= 0f && it.bottom >= screen.panel.bottom &&
                    it.right <= width && it.top <= screen.panel.top
            })
            assertTrue(cards.all { it.height >= height * 0.085f })
            assertTrue(screen.previousPageButton.width >= MIN_UI_TOUCH_TARGET)
            assertTrue(screen.nextPageButton.width >= MIN_UI_TOUCH_TARGET)
            assertTrue(cards.none {
                it.left < screen.previousPageButton.right &&
                    it.right > screen.previousPageButton.left &&
                    it.bottom < screen.previousPageButton.top &&
                    it.top > screen.previousPageButton.bottom
            })
            assertTrue(cards.none {
                it.left < screen.nextPageButton.right &&
                    it.right > screen.nextPageButton.left &&
                    it.bottom < screen.nextPageButton.top &&
                    it.top > screen.nextPageButton.bottom
            })
            cards.forEachIndexed { index, first ->
                cards.drop(index + 1).forEach { second ->
                    assertTrue(
                        first.right <= second.left || second.right <= first.left ||
                            first.top <= second.bottom || second.top <= first.bottom
                    )
                }
            }
        }
    }

    @Test
    fun `level pack tabs and locked preview fit supported screen sizes`() {
        listOf(320f to 720f, 393f to 852f, 720f to 1600f, 1280f to 720f).forEach { (width, height) ->
            val panel = levelSelectionScreenLayout(width, height).panel
            val tabs = levelSelectionPackTabBounds(width, height)
            val preview = levelSelectionLockedPreviewBounds(panel)
            val content = levelSelectionLockedPreviewContentLayout(preview)

            assertEquals(5, tabs.size)
            assertTrue(tabs.all { it.left >= panel.left && it.right <= panel.right })
            assertTrue(tabs.all { it.bottom >= panel.bottom && it.top <= panel.top })
            assertTrue(tabs.all { it.width > 0f && it.height >= MIN_UI_TOUCH_TARGET })
            assertTrue(tabs.all { kotlin.math.abs(it.width - tabs.first().width) < 0.01f })
            assertTrue(tabs.all { kotlin.math.abs(it.height - tabs.first().height) < 0.01f })
            tabs.forEachIndexed { index, first ->
                tabs.drop(index + 1).forEach { second ->
                    assertTrue(first.right <= second.left || second.right <= first.left)
                }
            }
            assertTrue(preview.left >= panel.left && preview.right <= panel.right)
            assertTrue(preview.bottom >= panel.bottom && preview.top <= panel.top)
            assertEquals(
                LEVEL_SELECTION_LOCKED_PREVIEW_ASPECT_RATIO,
                preview.width / preview.height,
                0.01f
            )
            val contentBounds = listOf(
                content.title,
                content.rangeLabel,
                content.rangeValue,
                content.lock,
                content.requirementLabel,
                content.requiredRange,
                content.progressValue,
                content.progressLabel
            )
            assertTrue(contentBounds.all {
                it.left >= preview.left && it.right <= preview.right &&
                    it.bottom >= preview.bottom && it.top <= preview.top
            })
            assertEquals(
                preview.left + preview.width / 2f,
                content.title.left + content.title.width / 2f,
                0.01f
            )
            assertEquals(
                preview.left + preview.width / 2f,
                content.rangeLabel.left + content.rangeLabel.width / 2f,
                0.01f
            )
            assertEquals(
                preview.left + preview.width / 2f,
                content.rangeValue.left + content.rangeValue.width / 2f,
                0.01f
            )
            assertTrue(content.title.bottom > content.rangeLabel.top)
            assertTrue(content.rangeLabel.bottom > content.rangeValue.top)
            assertTrue(content.rangeValue.bottom > content.lock.top)
            assertTrue(content.lock.bottom > content.requirementLabel.top)
            assertTrue(content.requirementLabel.bottom > content.requiredRange.top)
            assertTrue(content.requiredRange.bottom > content.progressValue.top)
            assertTrue(content.progressValue.bottom > content.progressLabel.top)
        }
    }

    @Test
    fun `level selection controls fit portrait and landscape screens`() {
        listOf(
            320f to 568f,
            360f to 800f,
            768f to 1280f,
            800f to 450f,
            1280f to 720f,
            1600f to 900f
        ).forEach { (width, height) ->
            val layout = levelSelectionScreenLayout(width, height)
            val bounds = listOf(
                layout.header,
                layout.challenge,
                layout.panel,
                layout.prompt,
                layout.backButton,
                layout.previousPageButton,
                layout.nextPageButton
            )

            bounds.forEach {
                assertTrue(it.left >= 0f && it.bottom >= 0f)
                assertTrue(it.right <= width && it.top <= height)
            }
            assertTrue(layout.challenge.bottom >= layout.panel.top)
            assertTrue(layout.panel.bottom >= layout.prompt.top)
            if (height > width) {
                assertTrue(layout.panel.height >= height * 0.57f)
                assertTrue(layout.panel.bottom >= height * 0.12f)
                assertTrue(layout.prompt.bottom >= height * 0.04f)
            }
        }
    }

    @Test
    fun `selected level overlay preserves reference asset proportions across screen sizes`() {
        listOf(
            320f to 568f,
            360f to 800f,
            720f to 1600f,
            1280f to 720f
        ).forEach { (width, height) ->
            val layout = selectedLevelOverlayLayout(width, height)
            val content = listOf(
                layout.header,
                layout.preview,
                layout.objective,
                layout.playButton
            ) + layout.stars + layout.stats

            assertTrue(layout.panel.left >= 0f && layout.panel.bottom >= 0f)
            assertTrue(layout.panel.right <= width && layout.panel.top <= height)
            assertEquals(3, layout.stars.size)
            assertEquals(3, layout.stats.size)
            val numberBaselineRatio =
                (layout.numberBaselineY - layout.header.bottom) / layout.header.height
            assertTrue(numberBaselineRatio in 0.68f..0.80f)
            content.forEach { bounds ->
                assertTrue(bounds.left >= layout.panel.left && bounds.right <= layout.panel.right)
                assertTrue(bounds.bottom >= layout.panel.bottom && bounds.top <= layout.panel.top)
            }
            assertTrue(layout.closeButton.left >= 0f && layout.closeButton.bottom >= 0f)
            assertTrue(layout.closeButton.right <= width && layout.closeButton.top <= height)
            assertEquals(317f / 105f, layout.header.width / layout.header.height, 0.01f)
            assertEquals(504f / 150f, layout.preview.width / layout.preview.height, 0.01f)
            assertEquals(409f / 94f, layout.playButton.width / layout.playButton.height, 0.01f)
        }
    }

    @Test
    fun `level page arrows stay within the available page range`() {
        assertEquals(0, levelSelectionPageAfter(0, 5, -1))
        assertEquals(1, levelSelectionPageAfter(0, 5, 1))
        assertEquals(4, levelSelectionPageAfter(4, 5, 1))
        assertEquals(3, levelSelectionPageAfter(4, 5, -1))
    }

    private fun assertAboutLayoutFits(layout: AboutScreenLayout, width: Float, height: Float) {
        val bounds = listOf(
            layout.panel,
            layout.backButton,
            layout.gameIcon,
            layout.content
        )

        bounds.forEach {
            assertTrue(it.left >= 0f && it.bottom >= 0f, "About element starts outside the screen: $it")
            assertTrue(it.right <= width && it.top <= height, "About element ends outside the screen: $it")
        }
        assertTrue(layout.gameNameY in 0f..height)
        assertTrue(layout.taglineY in 0f..height)
    }

    private class MemoryLevelProgressStore : LevelProgressStore {
        private val savedStars = mutableMapOf<String, Int>()
        private val savedBestTimes = mutableMapOf<String, Long>()
        private val savedBestMoves = mutableMapOf<String, Int>()
        private var selectedLevel: String? = null
        private var savedCoins = 0
        private val celebratedPacks = mutableSetOf<String>()

        override fun stars(levelId: String): Int = savedStars[levelId] ?: 0

        override fun saveStars(levelId: String, stars: Int) {
            savedStars[levelId] = stars
        }

        override fun bestTimeMillis(levelId: String): Long = savedBestTimes[levelId] ?: 0L

        override fun saveBestTimeMillis(levelId: String, timeMillis: Long) {
            savedBestTimes[levelId] = timeMillis
        }

        override fun bestMoves(levelId: String): Int = savedBestMoves[levelId] ?: 0

        override fun saveBestMoves(levelId: String, moves: Int) {
            savedBestMoves[levelId] = moves
        }

        override fun currentLevelId(): String? = selectedLevel

        override fun saveCurrentLevelId(levelId: String) {
            selectedLevel = levelId
        }

        override fun coinBalance(): Int = savedCoins

        override fun saveCoinBalance(balance: Int) {
            savedCoins = balance
        }

        override fun hasSeenPackUnlockCelebration(packId: String): Boolean =
            packId in celebratedPacks

        override fun savePackUnlockCelebrationSeen(packId: String) {
            celebratedPacks += packId
        }
    }

    private class MemoryPreferences : Preferences {
        private val values = mutableMapOf<String, Any?>()

        override fun putBoolean(key: String, value: Boolean): Preferences = putValue(key, value)
        override fun putInteger(key: String, value: Int): Preferences = putValue(key, value)
        override fun putLong(key: String, value: Long): Preferences = putValue(key, value)
        override fun putFloat(key: String, value: Float): Preferences = putValue(key, value)
        override fun putString(key: String, value: String): Preferences = putValue(key, value)
        override fun put(values: MutableMap<String, *>): Preferences {
            this.values.putAll(values)
            return this
        }

        override fun getBoolean(key: String): Boolean = getBoolean(key, false)
        override fun getInteger(key: String): Int = getInteger(key, 0)
        override fun getLong(key: String): Long = getLong(key, 0L)
        override fun getFloat(key: String): Float = getFloat(key, 0f)
        override fun getString(key: String): String = getString(key, "")
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun getInteger(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getString(key: String, defValue: String): String = values[key] as? String ?: defValue
        override fun get(): MutableMap<String, *> = values.toMutableMap()
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun clear() = values.clear()
        override fun remove(key: String) {
            values.remove(key)
        }

        override fun flush() = Unit

        private fun putValue(key: String, value: Any): Preferences {
            values[key] = value
            return this
        }
    }
}
