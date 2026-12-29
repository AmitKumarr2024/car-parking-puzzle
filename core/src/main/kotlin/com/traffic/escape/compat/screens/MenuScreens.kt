package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.ads.AdManager
import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.InterstitialAdAvailability
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.ads.UnavailableDailyRewardAdsGateway
import com.traffic.escape.compat.ads.asAdManager
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.data.LevelPack
import com.traffic.escape.compat.data.LevelPackCatalog
import com.traffic.escape.compat.data.LevelPackProgress
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.CoinCompletionReward
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.CoinTransactionKind
import com.traffic.escape.compat.data.AchievementUnlock
import com.traffic.escape.compat.data.PreferencesVictoryRewardProgressStore
import com.traffic.escape.compat.data.VictoryRewardProgressRepository
import com.traffic.escape.compat.data.VictoryRewardProgressStage
import com.traffic.escape.compat.notifications.LocalNotificationGateway
import com.traffic.escape.compat.notifications.LocalNotificationSettings
import com.traffic.escape.compat.notifications.NoOpLocalNotificationGateway
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.displayedDifficultyCategory
import com.traffic.escape.compat.settings.NoReducedMotionPreference
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionManager
import com.traffic.escape.compat.ui.PremiumSubscriptionRenderer
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.formatCoinBalance
import com.traffic.escape.compat.ui.UiButtonSymbol
import com.traffic.escape.compat.ui.LevelCardState
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.UiButtonPressState
import com.traffic.escape.compat.ui.UiHomeButtonStyle
import com.traffic.escape.compat.ui.UiHomeGlyph
import com.traffic.escape.compat.ui.UiSettingGlyph
import com.traffic.escape.compat.ui.SETTINGS_ICON_BACK_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_ABOUT_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_GEAR_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_NOTIFICATIONS_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_SOUND_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_MUSIC_PATH
import com.traffic.escape.compat.ui.isSubscriptionOperationBusy
import com.traffic.escape.compat.ui.premiumSubscriptionLayout
import com.traffic.escape.compat.ui.selectedSubscriptionBasePlanId
import com.traffic.escape.compat.ui.VictoryScreenLayout
import com.traffic.escape.compat.ui.VictoryCompactTransitionProgress
import com.traffic.escape.compat.ui.VICTORY_COIN_TRANSFER_DURATION
import com.traffic.escape.compat.ui.VICTORY_COLLECTION_INTRO_DURATION
import com.traffic.escape.compat.ui.VICTORY_COLLECTION_ANIMATION_DURATION
import com.traffic.escape.compat.ui.VICTORY_COMPACT_TRANSITION_DURATION
import com.traffic.escape.compat.ui.victoryCompactTransitionProgress
import com.traffic.escape.compat.ui.victoryCoinCollectionAnimationProgress
import com.traffic.escape.compat.ui.victoryEntranceProgress
import com.traffic.escape.compat.ui.victoryBounceScale
import com.traffic.escape.compat.ui.victoryPopupSourceRect
import com.traffic.escape.compat.ui.victoryHeroFloatingBounds
import com.traffic.escape.compat.ui.victoryScreenLayout
import com.traffic.escape.compat.ui.victoryInterstitialAdLabelBounds
import com.traffic.escape.compat.ads.shouldShowInterstitialAdLabel
import com.traffic.escape.compat.ui.victoryCoinCollectionLayout
import com.traffic.escape.compat.ui.victoryCoinFlightPoint
import com.traffic.escape.compat.ui.victoryRewardAnimationStep
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

abstract class UiGameScreen(
    protected val textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture> = emptyMap(),
    carTextures: Map<String, Texture> = emptyMap(),
    protected val uiSettings: UiSettingsRepository,
    effectTextures: Map<String, Texture> = emptyMap()
) : ScreenAdapter() {
    protected val ui = ScreenUi(
        textures,
        environmentTextures,
        carTextures,
        uiSettings,
        developerScreenName(),
        effectTextures
    )
    protected val buttonPressState = UiButtonPressState()
    private var screenAudioManager: GameAudioManager? = null
    private var activeOriginalButton: UiBounds? = null
    protected abstract val input: InputProcessor

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.ESCAPE, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        buttonPressState.cancel()
        activeOriginalButton = null
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    internal fun attachAudioManager(manager: GameAudioManager) {
        screenAudioManager = manager
    }

    protected fun playAudioCue(cue: AudioCue) {
        screenAudioManager?.play(cue)
    }

    protected fun backKey(keycode: Int, action: () -> Unit): Boolean {
        return dispatchBackAction(keycode, Input.Keys.BACK, Input.Keys.ESCAPE, action)
    }

    protected fun screenSize() = ui.viewport.worldWidth to ui.viewport.worldHeight

    protected fun animationDelta(delta: Float): Float =
        if (uiSettings.isReducedMotionEnabled()) 0f else delta.coerceIn(0f, 0.1f)

    protected fun buttonContains(bounds: UiBounds, x: Float, y: Float): Boolean =
        ui.configuredButtonBounds(bounds).contains(x, y)

    protected fun pressButton(
        pointer: Int,
        bounds: UiBounds,
        x: Float,
        y: Float,
        hitBounds: UiBounds = bounds
    ): Boolean {
        val configuredBounds = ui.configuredButtonBounds(bounds)
        if (!buttonPressState.press(
                pointer,
                configuredBounds,
                x,
                y,
                ui.configuredButtonBounds(hitBounds)
            )
        ) return false
        activeOriginalButton = bounds
        screenAudioManager?.play(AudioCue.BUTTON_CLICK)
        return true
    }

    protected fun releaseButton(pointer: Int, x: Float, y: Float): UiBounds? {
        if (buttonPressState.release(pointer, x, y) == null) {
            activeOriginalButton = null
            return null
        }
        return activeOriginalButton.also { activeOriginalButton = null }
    }

    protected fun buttonPressed(bounds: UiBounds): Boolean =
        buttonPressState.isPressed(ui.configuredButtonBounds(bounds))

    protected fun centeredButton(index: Int, count: Int, width: Float, height: Float): UiBounds {
        val (screenWidth, screenHeight) = screenSize()
        val step = height * 1.28f * ui.spacingScale()
        val firstCenterY = screenHeight * 0.51f + step * (count - 1) / 2f
        return UiBounds(
            left = (screenWidth - width) / 2f,
            bottom = firstCenterY - index * step - height / 2f,
            width = width,
            height = height
        )
    }

    private fun developerScreenName(): String =
        javaClass.simpleName
            .removeSuffix("Screen")
            .replace(Regex("([a-z0-9])([A-Z])"), "\$1-\$2")
            .lowercase()
            .ifBlank { "default" }

    companion object {
        val WHITE = Color.valueOf("243542")
        val GOLD = Color.valueOf("9B661F")
        val MUTED = Color.valueOf("657986")
        val LOCK_ICON = "ui/icons/lock-icon.png"
        val STAR_GOLD = "ui/icons/star-gold.png"
        val STAR_OUTLINE = "ui/icons/star-outline.png"
    }
}

internal data class HomeScreenLayout(
    val brand: UiBounds,
    val walletBalance: UiBounds,
    val walletCoinIcon: UiBounds,
    val walletAmount: UiBounds,
    val walletPlus: UiBounds,
    val awards: UiBounds,
    val awardsTrophy: UiBounds,
    val awardsLabel: UiBounds,
    val settings: UiBounds,
    val play: UiBounds,
    val levels: UiBounds,
    val tutorial: UiBounds,
    val about: UiBounds,
    val rate: UiBounds,
    val exit: UiBounds
)

internal fun homeScreenLayout(width: Float, height: Float): HomeScreenLayout {
    require(width > 0f && height > 0f)
    val margin = width * 0.04f
    val footerGap = max(4f, width * 0.014f)
    val footerButtonCount = 4
    val footerHeight = max(MIN_UI_TOUCH_TARGET, min(82f, height * 0.102f))
    val footerWidth = (width - margin * 2f - footerGap * (footerButtonCount - 1)) / footerButtonCount
    val footerY = max(8f, height * 0.06f)
    val footerButtons = (0 until footerButtonCount).map { index ->
        UiBounds(margin + index * (footerWidth + footerGap), footerY, footerWidth, footerHeight)
    }

    val sectionGap = max(8f, height * 0.025f)
    val secondaryMargin = width * 0.03f
    val secondaryButtonGap = max(7f, width * 0.02f)
    val secondaryWidth = (width - secondaryMargin * 2f - secondaryButtonGap) / 2f
    val secondaryHeight = max(
        MIN_UI_TOUCH_TARGET,
        min(112f, min(height * 0.075f, secondaryWidth / HOME_SECONDARY_BUTTON_ASPECT_RATIO))
    )
    val secondaryY = footerY + footerHeight + sectionGap
    val playWidth = min(width * 0.8f, 560f)
    val playHeight = max(MIN_UI_TOUCH_TARGET, min(height * 0.11f, playWidth / HOME_PLAY_BUTTON_ASPECT_RATIO))
    val playY = secondaryY + secondaryHeight + height * 0.033f
    val brandGap = max(8f, height * 0.0125f)
    val horizontalSafeInset = max(24f, width * 0.035f)
    val topSafeInset = max(18f, height * 0.02f)
    val hudGap = max(5f, width * 0.015f)
    val hudContentWidth = (width - horizontalSafeInset * 2f - hudGap)
        .coerceAtLeast(MIN_UI_TOUCH_TARGET * 2f)
    val walletWidth = hudContentWidth * 0.56f
    val awardsWidth = hudContentWidth - walletWidth
    val walletHeight = max(MIN_UI_TOUCH_TARGET, min(min(width * 0.12f, height * 0.05f), 90f))
    val walletBottom = height - topSafeInset - walletHeight
    val walletBalance = UiBounds(horizontalSafeInset, walletBottom, walletWidth, walletHeight)
    val awards = UiBounds(walletBalance.right + hudGap, walletBottom, awardsWidth, walletHeight)
    val coinIconSize = min(walletHeight * 0.78f, walletWidth * 0.24f)
    val walletCoinIcon = UiBounds(
        walletBalance.left + walletWidth * 0.04f,
        walletBottom + (walletHeight - coinIconSize) / 2f,
        coinIconSize,
        coinIconSize
    )
    val plusSize = min(walletHeight * 0.48f, walletWidth * 0.16f)
    val walletPlus = UiBounds(
        walletBalance.right - walletHeight * 0.055f - plusSize,
        walletBottom + (walletHeight - plusSize) / 2f,
        plusSize,
        plusSize
    )
    val walletAmountLeft = walletCoinIcon.right + walletHeight * 0.10f
    val walletAmountRight = walletPlus.left - walletHeight * 0.10f
    val walletAmount = UiBounds(
        walletAmountLeft,
        walletBottom,
        (walletAmountRight - walletAmountLeft).coerceAtLeast(1f),
        walletHeight
    )
    val trophyHeight = min(walletHeight * 0.52f, awards.width * 0.26f)
    val trophyWidth = trophyHeight * 1.04f
    val awardsTrophy = UiBounds(
        awards.left + awards.width * 0.20f - trophyWidth / 2f,
        awards.bottom + (walletHeight - trophyHeight) / 2f,
        trophyWidth,
        trophyHeight
    )
    val awardsLabelLeft = awardsTrophy.right + awards.width * 0.06f
    val awardsLabelRight = awards.right - awards.width * 0.06f
    val awardsLabel = UiBounds(
        awardsLabelLeft,
        awards.bottom,
        (awardsLabelRight - awardsLabelLeft).coerceAtLeast(1f),
        walletHeight
    )
    val brandBottom = playY + playHeight + sectionGap
    val brandTopLimit = walletBottom - brandGap
    val maxBrandHeight = (brandTopLimit - brandBottom).coerceAtLeast(0f)
    val brandHeight = min(min(width * 0.55f, height * 0.25f), maxBrandHeight)
    val preferredBrandY = max(brandBottom, height * 0.72f)
    val brandY = min(preferredBrandY, brandTopLimit - brandHeight).coerceAtLeast(brandBottom)
    val brandWidth = min(width * 0.84f, brandHeight * 2f)

    return HomeScreenLayout(
        brand = UiBounds((width - brandWidth) / 2f, brandY, brandWidth, brandHeight),
        walletBalance = walletBalance,
        walletCoinIcon = walletCoinIcon,
        walletAmount = walletAmount,
        walletPlus = walletPlus,
        awards = awards,
        awardsTrophy = awardsTrophy,
        awardsLabel = awardsLabel,
        settings = footerButtons[0],
        play = UiBounds((width - playWidth) / 2f, playY, playWidth, playHeight),
        levels = UiBounds(secondaryMargin, secondaryY, secondaryWidth, secondaryHeight),
        tutorial = UiBounds(
            secondaryMargin + secondaryWidth + secondaryButtonGap,
            secondaryY,
            secondaryWidth,
            secondaryHeight
        ),
        about = footerButtons[1],
        rate = footerButtons[2],
        exit = footerButtons[3]
    )
}

private const val HOME_PLAY_BUTTON_ASPECT_RATIO = 501f / 158f
private const val HOME_SECONDARY_BUTTON_ASPECT_RATIO = 1077f / 365f
private const val HOME_HUD_TEXT_BASELINE_RATIO = 0.65f

class HomeScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onPlay: () -> Unit,
    private val onLevels: () -> Unit,
    private val onSettings: () -> Unit,
    private val onExit: () -> Unit,
    private val onHowToPlay: () -> Unit,
    private val onAbout: () -> Unit,
    private val onRateUs: () -> Unit,
    uiSettings: UiSettingsRepository,
    carTextures: Map<String, Texture> = emptyMap(),
    private val coinWallet: CoinWalletRepository,
    private val onDailyChallenges: () -> Unit = {},
    private val onAwards: () -> Unit = {}
) : UiGameScreen(textures, environmentTextures, carTextures, uiSettings) {
    private var layout = homeScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)
    private val coinBalanceFormatter = NumberFormat.getIntegerInstance(Locale.US)

    override fun resize(width: Int, height: Int) {
        super.resize(width, height)
        layout = homeScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val layout = layout
            listOf(
                layout.play,
                layout.levels,
                layout.walletBalance,
                layout.awards,
                layout.tutorial,
                layout.settings,
                layout.about,
                layout.rate,
                layout.exit
            )
                .firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            val layout = layout
            when (released) {
                layout.play -> onPlay()
                layout.levels -> onLevels()
                layout.walletBalance -> onDailyChallenges()
                layout.awards -> onAwards()
                layout.tutorial -> onHowToPlay()
                layout.about -> onAbout()
                layout.settings -> onSettings()
                layout.rate -> onRateUs()
                layout.exit -> onExit()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onExit)
    }

    override fun render(delta: Float) {
        val layout = layout
        ui.begin(backdrop = UiBackdrop.HOME_SCENE)
        drawHomeBrand(layout.brand)
        val balance = coinBalanceFormatter.format(coinWallet.balance)
        val coinPressed = buttonPressed(layout.walletBalance)
        ui.drawHomeHudImageButton(
            layout.walletBalance,
            ScreenUi.HOME_HUD_WALLET_BACKGROUND_PATH,
            coinPressed
        )
        ui.drawFittedSpriteExact(COIN_ICON_PATH, layout.walletCoinIcon, coinPressed)
        ui.drawHomeHudText(
            balance,
            layout.walletAmount,
            fontScaleFactor = 1.08f,
            baselineRatio = HOME_HUD_TEXT_BASELINE_RATIO
        )
        ui.drawHomeImageButton(
            layout.walletPlus,
            ScreenUi.HOME_HUD_PLUS_BUTTON_PATH,
            coinPressed
        )
        ui.drawHomeHudImageButton(
            layout.awards,
            ScreenUi.HOME_HUD_AWARDS_BUTTON_PATH,
            buttonPressed(layout.awards)
        )
        ui.drawFittedSpriteExact("ui/home-hud/trophy-star.png", layout.awardsTrophy)
        ui.drawHomeHudText(
            "AWARDS",
            layout.awardsLabel,
            fontScaleFactor = 0.95f,
            baselineRatio = HOME_HUD_TEXT_BASELINE_RATIO,
            italic = true
        )
        ui.drawHomePlayButton(
            layout.play,
            pressed = buttonPressed(layout.play)
        )
        ui.drawHomeImageButton(
            layout.levels,
            ScreenUi.HOME_LEVELS_BUTTON_PATH,
            buttonPressed(layout.levels)
        )
        ui.drawHomeImageButton(
            layout.tutorial,
            ScreenUi.HOME_HOW_TO_PLAY_BUTTON_PATH,
            buttonPressed(layout.tutorial)
        )
        ui.drawHomeImageButton(
            layout.settings,
            ScreenUi.HOME_SETTINGS_BUTTON_PATH,
            buttonPressed(layout.settings)
        )
        ui.drawHomeImageButton(
            layout.about,
            ScreenUi.HOME_ABOUT_BUTTON_PATH,
            buttonPressed(layout.about)
        )
        ui.drawHomeImageButton(
            layout.rate,
            ScreenUi.HOME_RATE_BUTTON_PATH,
            buttonPressed(layout.rate)
        )
        ui.drawHomeImageButton(
            layout.exit,
            ScreenUi.HOME_EXIT_BUTTON_PATH,
            buttonPressed(layout.exit)
        )
        ui.registerAccessibleButton("Daily coins, balance $balance", layout.walletBalance)
        ui.registerAccessibleButton("Awards", layout.awards)
        ui.registerAccessibleButton("Play", layout.play)
        ui.registerAccessibleButton("Levels", layout.levels)
        ui.registerAccessibleButton("How to Play", layout.tutorial)
        ui.registerAccessibleButton("Settings", layout.settings)
        ui.registerAccessibleButton("About", layout.about)
        ui.registerAccessibleButton("Rate us", layout.rate)
        ui.registerAccessibleButton("Exit game", layout.exit)
        ui.finishFrame(delta)
    }

    private fun drawHomeBrand(bounds: UiBounds) {
        ui.drawFittedSpriteExact(ScreenUi.HOME_TITLE_PATH, bounds)
    }

}

class LevelSelectionScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val levels: List<LevelDefinition>,
    private val progress: LevelProgressRepository,
    private val onSelect: (LevelDefinition) -> Unit,
    private val onBack: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var currentPage = 0
    private var pressedCardIndex: Int? = null
    private var pressedPackIndex: Int? = null
    private var selectedLevelId: String? = null
    private var animationElapsed = 0f
    private var recommendedPulseElapsed = 0.0
    private var promptPulseElapsed = 0.0
    private val levelIds = levels.map(LevelDefinition::id)
    private var selectedPackIndex = progress.recommendedLevelId(levelIds)
        ?.let(LevelPackCatalog::levelNumber)
        ?.let(LevelPackCatalog::packForLevel)
        ?.let(LevelPackCatalog.packs::indexOf)
        ?.takeIf { it >= 0 }
        ?: 0
    private val selectedPack: LevelPack
        get() = LevelPackCatalog.packs[selectedPackIndex]
    private val packStatuses: List<LevelPackProgress>
        get() = progress.packProgress(levelIds)
    private val selectedPackStatus: LevelPackProgress
        get() = packStatuses[selectedPackIndex]
    private val packLevels: List<LevelDefinition>
        get() = levels.filter { level ->
            LevelPackCatalog.levelNumber(level.id) in selectedPack.firstLevel..selectedPack.lastLevel
        }.sortedBy { LevelPackCatalog.levelNumber(it.id) }
    private val pageCount: Int
        get() = levelSelectionPageCount(if (selectedPackStatus.unlocked) packLevels.size else 0)
    private val levelsOnPage: Int
        get() = if (selectedPackStatus.unlocked) {
            (packLevels.size - levelSelectionPageStart(currentPage)).coerceIn(0, LEVELS_PER_PAGE)
        } else {
            0
        }
    private val screenLayout: LevelSelectionScreenLayout
        get() {
            val (width, height) = screenSize()
            return levelSelectionScreenLayout(width, height)
        }
    private val headerBounds: UiBounds
        get() = screenLayout.header
    private val challengeBounds: UiBounds
        get() = screenLayout.challenge
    private val panelBounds: UiBounds
        get() = screenLayout.panel
    private val promptBounds: UiBounds
        get() = screenLayout.prompt
    private val backButton: UiBounds
        get() = screenLayout.backButton
    private val gridLayout: LevelSelectionGridLayout
        get() = levelSelectionGridLayout(
            ui.viewport.worldWidth,
            ui.viewport.worldHeight,
            levelsOnPage
        )
    private val gridTop: Float
        get() = gridLayout.top
    private val gridBottom: Float
        get() = gridLayout.bottom
    private val previousPageButton: UiBounds
        get() = screenLayout.previousPageButton
    private val nextPageButton: UiBounds
        get() = screenLayout.nextPageButton
    private val packTabBounds: List<UiBounds>
        get() {
            val (width, height) = screenSize()
            return levelSelectionPackTabBounds(width, height)
        }
    private val lockedPreviewBounds: UiBounds
        get() = levelSelectionLockedPreviewBounds(panelBounds)
    private val selectedLevel: LevelDefinition?
        get() = selectedLevelId?.let { id -> levels.firstOrNull { it.id == id } }

    private fun cardBounds(slot: Int): UiBounds = gridLayout.cards[slot]

    private fun cardAt(x: Float, y: Float): Pair<Int, UiBounds>? {
        if (y !in gridBottom..gridTop) return null
        val pageStart = levelSelectionPageStart(currentPage)
        for (slot in 0 until levelsOnPage) {
            val bounds = cardBounds(slot)
            if (buttonContains(bounds, x, y)) return (pageStart + slot) to bounds
        }
        return null
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (selectedLevelId != null) {
                val overlay = selectedLevelOverlayLayout(
                    ui.viewport.worldWidth,
                    ui.viewport.worldHeight
                )
                when {
                    buttonContains(overlay.closeButton, point.x, point.y) -> {
                        pressButton(pointer, overlay.closeButton, point.x, point.y)
                        return true
                    }
                    buttonContains(overlay.playButton, point.x, point.y) -> {
                        pressButton(pointer, overlay.playButton, point.x, point.y)
                        return true
                    }
                    else -> return true
                }
            }
            if (buttonContains(backButton, point.x, point.y)) {
                pressButton(pointer, backButton, point.x, point.y)
                return true
            }
            if (buttonContains(promptBounds, point.x, point.y)) {
                pressButton(pointer, promptBounds, point.x, point.y)
                return true
            }
            packTabBounds.forEachIndexed { index, bounds ->
                if (buttonContains(bounds, point.x, point.y)) {
                    pressedPackIndex = index
                    pressButton(pointer, bounds, point.x, point.y)
                    return true
                }
            }
            when {
                currentPage > 0 && buttonContains(previousPageButton, point.x, point.y) -> {
                    pressButton(pointer, previousPageButton, point.x, point.y)
                    return true
                }
                currentPage < pageCount - 1 && buttonContains(nextPageButton, point.x, point.y) -> {
                    pressButton(pointer, nextPageButton, point.x, point.y)
                    return true
                }
            }
            pressedCardIndex = null
            pressedPackIndex = null
            val card = cardAt(point.x, point.y)
            val levelIndex = card?.first
            if (
                levelIndex != null &&
                levelIndex in packLevels.indices &&
                progress.isLevelUnlocked(packLevels[levelIndex].id, levelIds)
            ) {
                pressedCardIndex = levelIndex
                pressButton(pointer, card.second, point.x, point.y)
            }
            return point.y in gridBottom..gridTop
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val pressedIndex = pressedCardIndex
            val pressedPack = pressedPackIndex
            val selectedId = selectedLevelId
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            pressedCardIndex = null
            pressedPackIndex = null
            when {
                selectedId != null && released == selectedLevelOverlayLayout(
                    ui.viewport.worldWidth,
                    ui.viewport.worldHeight
                ).closeButton -> selectedLevelId = null
                selectedId != null && released == selectedLevelOverlayLayout(
                    ui.viewport.worldWidth,
                    ui.viewport.worldHeight
                ).playButton -> levels.firstOrNull { it.id == selectedId }
                    ?.takeIf { progress.isLevelUnlocked(it.id, levelIds) }
                    ?.let(onSelect)
                selectedId != null -> Unit
                released == backButton -> onBack()
                pressedPack != null && packTabBounds.getOrNull(pressedPack) == released -> {
                    selectedPackIndex = pressedPack
                    currentPage = 0
                }
                released == previousPageButton ->
                    currentPage = levelSelectionPageAfter(currentPage, pageCount, -1)
                released == nextPageButton ->
                    currentPage = levelSelectionPageAfter(currentPage, pageCount, 1)
                released == promptBounds -> {
                    levelForRecommendedPlay()?.let(onSelect)
                }
                released != null && pressedIndex != null && pressedIndex in packLevels.indices &&
                    progress.isLevelUnlocked(packLevels[pressedIndex].id, levelIds) ->
                    selectedLevelId = packLevels[pressedIndex].id
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (selectedLevelId != null && (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE)) {
                selectedLevelId = null
                return true
            }
            return backKey(keycode, onBack)
        }
    }

    private fun levelForRecommendedPlay(): LevelDefinition? {
        val recommendedId = progress.recommendedLevelId(levelIds)
        val currentLevelId = if (recommendedId == null) progress.currentLevelId() else null
        return levelForRecommendedPlay(recommendedId, currentLevelId)
    }

    private fun levelForRecommendedPlay(recommendedId: String?, currentLevelId: String?): LevelDefinition? {
        val selectedId = recommendedId ?: currentLevelId
        return levels.firstOrNull { it.id == selectedId && progress.isLevelUnlocked(it.id, levelIds) }
            ?: levels.lastOrNull { progress.isLevelUnlocked(it.id, levelIds) }
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.CITY)
        val (width, height) = screenSize()
        val frameDelta = animationDelta(delta)
        animationElapsed = (animationElapsed + frameDelta) % 5.4f
        recommendedPulseElapsed += frameDelta.toDouble()
        promptPulseElapsed += frameDelta.toDouble()
        val currentPackStatuses = progress.packProgress(levelIds)
        val currentPackStatus = currentPackStatuses[selectedPackIndex]
        val visiblePackLevels = packLevels
        val visiblePageCount = levelSelectionPageCount(
            if (currentPackStatus.unlocked) visiblePackLevels.size else 0
        )
        val visibleLevelsOnPage = if (currentPackStatus.unlocked) {
            (visiblePackLevels.size - levelSelectionPageStart(currentPage)).coerceIn(0, LEVELS_PER_PAGE)
        } else {
            0
        }
        val currentGridLayout = levelSelectionGridLayout(
            ui.viewport.worldWidth,
            ui.viewport.worldHeight,
            visibleLevelsOnPage
        )
        val recommendedId = progress.recommendedLevelId(levelIds)
        val currentLevelId = progress.currentLevelId()
        val recommendedLevel = levelForRecommendedPlay(recommendedId, currentLevelId)
        val glowAlpha = 0.08f + (0.5f + 0.5f * sin(animationElapsed * 6.2831855f / 5.4f)) * 0.20f
        ui.drawDimOverlay(0.18f)
        ui.drawLevelSelectPanel(panelBounds)
        ui.drawFittedSpriteExact(LEVEL_SELECT_HEADER, headerBounds)
        ui.drawFittedSpriteExact(LEVEL_SELECT_CHALLENGE, challengeBounds)
        ui.drawTintedSprite(
            LEVEL_SELECT_HEADER,
            headerBounds,
            Color(1f, 0.88f, 0.3f, glowAlpha)
        )
        val checkerWidth = headerBounds.width * 0.12f
        val rightCheckerWidth = headerBounds.width * 0.12f
        val checkerHeight = headerBounds.height * 0.22f
        val checkerBottom = headerBounds.bottom + headerBounds.height * 0.2f
        val checkerGap = headerBounds.width * 0.02f
        val leftCheckerBounds = UiBounds(
            headerBounds.left - checkerWidth - checkerGap,
            checkerBottom,
            checkerWidth,
            checkerHeight
        )
        val rightCheckerBounds = UiBounds(
            headerBounds.right + checkerGap,
            checkerBottom,
            rightCheckerWidth,
            checkerHeight
        )
        ui.drawFittedSpriteExact(LEVEL_SELECT_CHECK_LEFT, leftCheckerBounds)
        ui.drawFittedSpriteExact(LEVEL_SELECT_CHECK_RIGHT, rightCheckerBounds)
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_BACK_BUTTON,
            backButton,
            pressed = buttonPressed(backButton)
        )
        ui.registerAccessibleButton("Back to Home", backButton)
        currentPackStatuses.forEachIndexed { index, status ->
            drawPackTab(
                packTabBounds[index],
                status,
                selected = index == selectedPackIndex,
                glowAlpha = glowAlpha
            )
        }
        repeat(visibleLevelsOnPage) { slot ->
            val bounds = currentGridLayout.cards[slot]
            val index = levelSelectionPageStart(currentPage) + slot
            val level = visiblePackLevels.getOrNull(index) ?: return@repeat
            val levelNumber = LevelPackCatalog.levelNumber(level.id) ?: return@repeat
            val completedStars = progress.stars(level.id)
            val unlocked = progress.isLevelUnlocked(level.id, levelIds)
            val recommended = level.id == recommendedId
            val current = recommended || level.id == currentLevelId
            val cardState = when {
                current -> LevelCardState.CURRENT
                completedStars > 0 -> LevelCardState.COMPLETED
                else -> LevelCardState.UNLOCKED
            }
            val pulse = if (recommended) {
                1f + 0.025f * sin(recommendedPulseElapsed * Math.PI * 2.0 / 2.4).toFloat()
            } else {
                1f
            }
            val animatedBounds = UiBounds(
                bounds.left - bounds.width * (pulse - 1f) / 2f,
                bounds.bottom - bounds.height * (pulse - 1f) / 2f,
                bounds.width * pulse,
                bounds.height * pulse
            )
            ui.drawLevelSelectCard(
                animatedBounds,
                levelNumber,
                completedStars,
                cardState,
                glowAlpha,
                pressed = buttonPressed(bounds),
                recommended = recommended,
                difficultyLabel = displayedDifficultyCategory(level)
                    .takeUnless { it == DifficultyCategory.UNKNOWN }?.name
            )
            ui.registerAccessibleButton(
                "Level $levelNumber, $completedStars stars${if (unlocked) "" else ", locked"}",
                bounds,
                enabled = unlocked
            )
        }
        ui.flushLevelSelectCardLayers()
        ui.flushLevelSelectText()
        if (!currentPackStatus.unlocked) {
            drawLockedPackPreview(currentPackStatus, glowAlpha)
        }
        val promptPulse = 1f + 0.045f * sin(promptPulseElapsed * 4.65).toFloat()
        val animatedPromptBounds = UiBounds(
            promptBounds.left + promptBounds.width * (1f - promptPulse) / 2f,
            promptBounds.bottom + promptBounds.height * (1f - promptPulse) / 2f,
            promptBounds.width * promptPulse,
            promptBounds.height * promptPulse
        )
        ui.drawFittedSpriteExact(
            LEVEL_SELECT_TAP_PROMPT,
            animatedPromptBounds,
            pressed = buttonPressed(promptBounds)
        )
        val recommendedNumber = recommendedLevel?.id?.let(LevelPackCatalog::levelNumber)
        ui.registerAccessibleButton(
            recommendedNumber?.let { "Play recommended level $it" } ?: "Play selected level",
            promptBounds,
            enabled = recommendedNumber != null
        )
        if (visiblePageCount > 1) {
            ui.drawFittedSpriteExact(
                LEVEL_SELECT_PREVIOUS,
                previousPageButton,
                pressed = buttonPressed(previousPageButton)
            )
            val paginationY = panelBounds.bottom + panelBounds.height * 0.07f
            ui.drawPageDots(
                width * 0.39f,
                paginationY,
                visiblePageCount,
                currentPage,
                dotSpacing = width * 0.05f,
                dotRadius = width * 0.010f
            )
            ui.drawFittedSpriteExact(
                LEVEL_SELECT_NEXT,
                nextPageButton,
                pressed = buttonPressed(nextPageButton)
            )
            ui.registerAccessibleButton(
                "Previous levels page",
                previousPageButton,
                enabled = currentPage > 0
            )
            ui.registerAccessibleButton(
                "Next levels page",
                nextPageButton,
                enabled = currentPage < visiblePageCount - 1
            )
            val pageInfoWidth = width * 0.25f
            val pageInfoHeight = height * 0.04f
            val pageInfoBounds = UiBounds(
                width * 0.60f - pageInfoWidth / 2f,
                paginationY - pageInfoHeight / 2f,
                pageInfoWidth,
                pageInfoHeight
            )
            ui.drawLevelSelectPageInfo(pageInfoBounds)
            val pageStart = currentPage * LEVELS_PER_PAGE + 1
            val pageEnd = min((currentPage + 1) * LEVELS_PER_PAGE, visiblePackLevels.size)
            val pageTotalLabel = visiblePackLevels.size.toString()
            val pageTextY = pageInfoBounds.bottom + pageInfoBounds.height * 0.63f
            ui.drawText(
                "$pageStart-$pageEnd of $pageTotalLabel",
                pageInfoBounds.left + pageInfoWidth / 2f,
                pageTextY,
                Color.WHITE,
                1.05f,
                pageInfoWidth * 0.9f,
                pageInfoHeight * 0.74f,
                bold = true,
                boldOffsetPixels = 1.6f
            )
        }
        if (selectedLevel != null) {
            drawSelectedLevelOverlay(checkNotNull(selectedLevel))
        }
        ui.finishFrame(delta)
    }

    private fun drawSelectedLevelOverlay(level: LevelDefinition) {
        val overlay = selectedLevelOverlayLayout(
            ui.viewport.worldWidth,
            ui.viewport.worldHeight
        )
        val levelNumber = checkNotNull(LevelPackCatalog.levelNumber(level.id)) {
            "Selected level '${level.id}' is not part of the level pack catalog."
        }
        ui.drawDimOverlay(0.43f)
        ui.drawLevelSelectPanel(overlay.panel)
        ui.drawFittedSpriteExact(LEVEL_SELECT_SELECTED_HEADER, overlay.header)
        val numberLabel = levelNumber.toString().padStart(2, '0')
        val numberX = overlay.header.left + overlay.header.width * 0.72f
        val numberY = overlay.numberBaselineY
        ui.drawText(
            numberLabel,
            numberX + 1f,
            numberY - 1f,
            color = Color.valueOf("573912"),
            fontScale = 1.7f,
            maxWidth = overlay.header.width * 0.25f,
            maxHeight = overlay.header.height * 0.52f,
            bold = true
        )
        ui.drawText(
            numberLabel,
            numberX,
            numberY,
            color = Color.valueOf("FFC438"),
            fontScale = 1.7f,
            maxWidth = overlay.header.width * 0.25f,
            maxHeight = overlay.header.height * 0.52f,
            bold = true
        )
        val earnedStars = progress.stars(level.id).coerceIn(0, overlay.stars.size)
        overlay.stars.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(
                if (index < earnedStars) LEVEL_SELECT_SELECTED_STAR_FULL else LEVEL_SELECT_SELECTED_STAR_EMPTY,
                bounds
            )
        }
        ui.drawFittedSpriteExact(LEVEL_SELECT_SELECTED_PREVIEW, overlay.preview)
        val bestMoves = progress.bestMoves(level.id).takeIf { it > 0 }?.toString() ?: "--"
        drawSelectedLevelStat(
            LEVEL_SELECT_SELECTED_STAT_GRID,
            overlay.stats[0],
            "${level.board.rows}×${level.board.columns}"
        )
        drawSelectedLevelStat(
            LEVEL_SELECT_SELECTED_STAT_CARS,
            overlay.stats[1],
            level.vehicles.size.toString()
        )
        drawSelectedLevelStat(
            LEVEL_SELECT_SELECTED_STAT_BEST_MOVES,
            overlay.stats[2],
            bestMoves
        )
        ui.drawFittedSpriteExact(LEVEL_SELECT_SELECTED_OBJECTIVE, overlay.objective)
        ui.drawFittedSpriteExact(LEVEL_SELECT_SELECTED_PLAY, overlay.playButton)
        ui.drawCloseButton(overlay.closeButton, buttonPressed(overlay.closeButton))
        ui.registerAccessibleText(
            "Level $levelNumber, ${level.board.rows} by ${level.board.columns} grid, " +
                "${level.vehicles.size} cars, best moves $bestMoves, $earnedStars stars",
            overlay.panel
        )
        ui.registerAccessibleButton("Close level $levelNumber details", overlay.closeButton)
        ui.registerAccessibleButton("Play level $levelNumber", overlay.playButton)
    }

    private fun drawSelectedLevelStat(path: String, bounds: UiBounds, value: String) {
        ui.drawFittedSpriteExact(path, bounds)
        val centerX = bounds.left + bounds.width / 2f
        val baselineY = bounds.bottom + bounds.height * 0.16f
        ui.drawText(
            value,
            centerX + 1f,
            baselineY + bounds.height * 0.12f - 1f,
            color = Color.valueOf("24364a"),
            fontScale = 1.05f,
            maxWidth = bounds.width * 0.82f,
            maxHeight = bounds.height * 0.32f,
            bold = true
        )
        ui.drawText(
            value,
            centerX,
            baselineY + bounds.height * 0.12f,
            color = Color.WHITE,
            fontScale = 1.05f,
            maxWidth = bounds.width * 0.82f,
            maxHeight = bounds.height * 0.32f,
            bold = true
        )
    }

    private fun drawPackTab(
        bounds: UiBounds,
        status: LevelPackProgress,
        selected: Boolean,
        glowAlpha: Float
    ) {
        val tile = "ui/level-select/tile-background-tight.png"
        ui.queueLevelSelectBackgroundSprite(
            tile,
            bounds,
            pressed = buttonPressed(bounds)
        )
        if (selected) {
            ui.queueLevelSelectBackgroundSprite(
                tile,
                bounds,
                tint = Color(1f, 0.83f, 0.32f, glowAlpha * 0.48f)
            )
        }
        val pack = status.pack
        val centerX = bounds.left + bounds.width / 2f
        val titleY = bounds.bottom + bounds.height * 0.67f
        ui.queueLevelSelectText(
            "PACK ${pack.number}",
            centerX,
            titleY,
            Color.WHITE,
            0.78f,
            bounds.width * 0.78f,
            bounds.height * 0.34f,
            bold = true,
            boldOffsetPixels = 1.2f
        )
        val progressLabel = "${status.completedCount} / ${status.progressTotal}"
        ui.queueLevelSelectText(
            progressLabel,
            centerX,
            bounds.bottom + bounds.height * 0.29f,
            Color.WHITE,
            0.78f,
            bounds.width * 0.82f,
            bounds.height * 0.32f,
            bold = true,
            boldOffsetPixels = 1.2f
        )
        if (!status.unlocked) {
            val lockSize = min(bounds.width * 0.22f, bounds.height * 0.34f)
            ui.queueLevelSelectForegroundSprite(
                "ui/level-select/lock-tight.png",
                UiBounds(
                    bounds.right - lockSize - bounds.width * 0.06f,
                    bounds.top - lockSize - bounds.height * 0.02f,
                    lockSize,
                    lockSize
                )
            )
        }
        ui.registerAccessibleButton(
            "Pack ${pack.number}, levels ${pack.firstLevel} to ${pack.lastLevel}${if (status.unlocked) "" else ", locked"}",
            bounds
        )
    }

    private fun drawLockedPackPreview(status: LevelPackProgress, glowAlpha: Float) {
        val bounds = lockedPreviewBounds
        val preview = "ui/level-select/tile-background-tight.png"
        ui.drawFittedSpriteExact(preview, bounds)
        ui.drawTintedSprite(preview, bounds, Color(1f, 0.82f, 0.32f, glowAlpha * 0.35f))
        val content = levelSelectionLockedPreviewContentLayout(bounds)
        val pack = status.pack
        val requiredThrough = checkNotNull(pack.requiredCompletedThrough)
        fun drawLine(row: UiBounds, text: String, color: Color, fontScale: Float, bold: Boolean = false) {
            ui.drawText(
                text,
                row.left + row.width / 2f,
                row.bottom + row.height / 2f,
                color,
                fontScale,
                row.width,
                row.height,
                bold = bold,
                boldOffsetPixels = 2.2f
            )
        }
        drawLine(content.title, "PACK ${pack.number} LOCKED", Color.WHITE, 0.95f, bold = true)
        drawLine(content.rangeLabel, "LEVELS", Color.WHITE, 0.72f)
        drawLine(
            content.rangeValue,
            "${pack.firstLevel.toString().padStart(2, '0')} - ${pack.lastLevel}",
            GOLD,
            0.88f,
            bold = true
        )
        ui.drawFittedSpriteExact("ui/level-select/lock-tight.png", content.lock)
        drawLine(content.requirementLabel, "COMPLETE ALL LEVELS", Color.WHITE, 0.70f)
        drawLine(content.requiredRange, "1 - $requiredThrough", GOLD, 0.92f, bold = true)
        drawLine(
            content.progressValue,
            "${status.completedCount} / ${status.progressTotal}",
            Color.WHITE,
            0.9f,
            bold = true
        )
        drawLine(content.progressLabel, "LEVELS COMPLETED", Color.WHITE, 0.62f)
    }

    private companion object {
        const val LEVEL_SELECT_BACK_BUTTON = "ui/about/about-back-button.png"
        const val LEVEL_SELECT_HEADER = "ui/level-select/header.png"
        const val LEVEL_SELECT_CHALLENGE = "ui/level-select/challenge-ready.png"
        const val LEVEL_SELECT_TAP_PROMPT = "ui/level-select/tap-to-play.png"
        const val LEVEL_SELECT_PREVIOUS = "ui/level-select/page-previous.png"
        const val LEVEL_SELECT_NEXT = "ui/level-select/page-next.png"
        const val LEVEL_SELECT_CHECK_LEFT = "ui/level-select/check-left.png"
        const val LEVEL_SELECT_CHECK_RIGHT = "ui/level-select/check-right.png"
        const val LEVEL_SELECT_LINE_LEFT = "ui/level-select/line-left.png"
        const val LEVEL_SELECT_LINE_RIGHT = "ui/level-select/line-right.png"
        const val LEVEL_SELECT_SELECTED_HEADER = "ui/level-select/selected-level-header.png"
        const val LEVEL_SELECT_SELECTED_PREVIEW = "ui/level-select/selected-level-preview.png"
        const val LEVEL_SELECT_SELECTED_STAT_GRID = "ui/level-select/selected-level-stat-grid.png"
        const val LEVEL_SELECT_SELECTED_STAT_CARS = "ui/level-select/selected-level-stat-cars.png"
        const val LEVEL_SELECT_SELECTED_STAT_BEST_MOVES =
            "ui/level-select/selected-level-stat-best-moves.png"
        const val LEVEL_SELECT_SELECTED_OBJECTIVE = "ui/level-select/selected-level-objective.png"
        const val LEVEL_SELECT_SELECTED_PLAY = "ui/level-select/selected-level-play.png"
        const val LEVEL_SELECT_SELECTED_STAR_FULL = "ui/level-select/selected-level-star-full.png"
        const val LEVEL_SELECT_SELECTED_STAR_EMPTY = "ui/level-select/selected-level-star-empty.png"
    }
}

internal data class LevelSelectionScreenLayout(
    val header: UiBounds,
    val challenge: UiBounds,
    val panel: UiBounds,
    val prompt: UiBounds,
    val backButton: UiBounds,
    val previousPageButton: UiBounds,
    val nextPageButton: UiBounds
)

internal fun levelSelectionScreenLayout(width: Float, height: Float): LevelSelectionScreenLayout {
    require(width > 0f && height > 0f)
    val landscape = width > height
    val headerWidth = if (landscape) {
        min(width * 0.30f, height * 0.45f)
    } else {
        min(width * 0.54f, height * 0.55f)
    }
    val headerHeight = headerWidth * (100f / 291f)
    val headerBottom = height - headerHeight - max(12f, height * 0.01f)
    val headerLeft = (width - headerWidth) / 2f
    val bannerWidth = if (landscape) {
        min(width * 0.38f, height * 0.34f)
    } else {
        min(width * 0.52f, height * 0.70f)
    }
    val bannerHeight = bannerWidth * (52f / 288f)
    val challengeGap = max(4f, height * 0.012f)
    val panel = if (landscape) {
        UiBounds(width * 0.14f, height * 0.10f, width * 0.72f, height * 0.62f)
    } else {
        val panelBottom = height * if (height < 680f) 0.16f else 0.12f
        val desiredPanelHeight = height * if (height < 680f) 0.62f else 0.71f
        val maximumPanelTop = headerBottom - bannerHeight - challengeGap * 2f
        val panelHeight = min(
            desiredPanelHeight,
            (maximumPanelTop - panelBottom).coerceAtLeast(height * 0.5f)
        )
        UiBounds(width * 0.06f, panelBottom, width * 0.88f, panelHeight)
    }
    val challengeBottom = if (landscape) {
        max(
            panel.top + height * 0.01f,
            min(height * 0.82f, headerBottom - bannerHeight - height * 0.01f)
        )
    } else {
        val lowerBound = panel.top + challengeGap
        val upperBound = headerBottom - bannerHeight - challengeGap
        (lowerBound + upperBound) / 2f
    }
    val promptWidth = if (landscape) {
        min(width * 0.38f, height * 0.42f)
    } else {
        min(width * 0.60f, height * 0.54f)
    }
    val promptHeight = promptWidth * (58f / 302f)
    val promptBottom = height * if (landscape) 0.015f else 0.045f
    val backButtonSize = min(width * 0.14f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
    val pageButtonSize = min(48f, height * 0.12f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
    val pageButtonBottom = panel.bottom + panel.height * 0.46f
    return LevelSelectionScreenLayout(
        header = UiBounds(
            headerLeft,
            headerBottom,
            headerWidth,
            headerHeight
        ),
        challenge = UiBounds(
            (width - bannerWidth) / 2f,
            challengeBottom,
            bannerWidth,
            bannerHeight
        ),
        panel = panel,
        prompt = UiBounds((width - promptWidth) / 2f, promptBottom, promptWidth, promptHeight),
        backButton = UiBounds(
            12f,
            height - backButtonSize - max(12f, height * 0.02f),
            backButtonSize,
            backButtonSize
        ),
        previousPageButton = UiBounds(width * 0.015f, pageButtonBottom, pageButtonSize, pageButtonSize),
        nextPageButton = UiBounds(
            width - pageButtonSize - width * 0.015f,
            pageButtonBottom,
            pageButtonSize,
            pageButtonSize
        )
    )
}

internal data class SelectedLevelOverlayLayout(
    val panel: UiBounds,
    val header: UiBounds,
    val numberBaselineY: Float,
    val stars: List<UiBounds>,
    val preview: UiBounds,
    val stats: List<UiBounds>,
    val objective: UiBounds,
    val playButton: UiBounds,
    val closeButton: UiBounds
)

internal fun selectedLevelOverlayLayout(width: Float, height: Float): SelectedLevelOverlayLayout {
    require(width > 0f && height > 0f)
    val landscape = width > height
    val panelWidth = min(
        width * if (landscape) 0.58f else 0.80f,
        height * (if (landscape) 0.90f else 0.62f) / 1.2f
    )
    val panelHeight = panelWidth * 1.2f
    val panel = UiBounds(
        (width - panelWidth) / 2f,
        (height - panelHeight) / 2f + height * if (landscape) 0f else 0.04f,
        panelWidth,
        panelHeight
    )
    val topInset = panel.height * 0.02f
    val gap = panel.height * 0.006f
    var cursorTop = panel.top - topInset

    fun centeredItem(itemWidth: Float, itemHeight: Float): UiBounds {
        cursorTop -= itemHeight
        val bounds = UiBounds(
            panel.left + (panel.width - itemWidth) / 2f,
            cursorTop,
            itemWidth,
            itemHeight
        )
        cursorTop = bounds.bottom - gap
        return bounds
    }

    val headerWidth = panel.width * 0.52f
    val header = centeredItem(headerWidth, headerWidth * (105f / 317f))
    val starSize = panel.width * 0.095f
    val starBounds = listOf(61f / 62f, 64f / 62f, 61f / 62f).map { ratio ->
        UiBounds(0f, 0f, starSize * ratio, starSize)
    }
    val starGap = panel.width * 0.012f
    val starsWidth = starBounds.sumOf { it.width.toDouble() }.toFloat() + starGap * 2f
    cursorTop -= starSize
    val starsBottom = cursorTop
    var starLeft = panel.left + (panel.width - starsWidth) / 2f
    val stars = starBounds.map { size ->
        UiBounds(starLeft, starsBottom, size.width, size.height).also {
            starLeft += size.width + starGap
        }
    }
    cursorTop = starsBottom - gap

    val previewWidth = panel.width * 0.94f
    val preview = centeredItem(previewWidth, previewWidth * (150f / 504f))
    val statHeight = panel.width * 0.185f
    val statRatios = listOf(147f / 90f, 139f / 90f, 148f / 90f)
    val statWidths = statRatios.map { statHeight * it }
    val statGap = panel.width * 0.012f
    val totalStatsWidth = statWidths.sum() + statGap * (statWidths.size - 1)
    cursorTop -= statHeight
    val statsBottom = cursorTop
    var statLeft = panel.left + (panel.width - totalStatsWidth) / 2f
    val stats = statWidths.map { statWidth ->
        UiBounds(statLeft, statsBottom, statWidth, statHeight).also {
            statLeft += statWidth + statGap
        }
    }
    cursorTop = statsBottom - gap

    val objectiveWidth = panel.width * 0.90f
    val objective = centeredItem(objectiveWidth, objectiveWidth * (109f / 449f))
    val playWidth = panel.width * 0.68f
    val playButton = centeredItem(playWidth, playWidth * (94f / 409f))
    val closeWidth = panel.width * 0.12f
    val closeHeight = closeWidth * (80f / 76f)
    val closeButton = UiBounds(
        panel.right - closeWidth * 0.88f,
        panel.top - closeHeight * 0.55f,
        closeWidth,
        closeHeight
    )
    return SelectedLevelOverlayLayout(
        panel = panel,
        header = header,
        numberBaselineY = header.bottom + header.height * 0.74f,
        stars = stars,
        preview = preview,
        stats = stats,
        objective = objective,
        playButton = playButton,
        closeButton = closeButton
    )
}

internal fun levelSelectionPackTabBounds(width: Float, height: Float): List<UiBounds> {
    require(width > 0f && height > 0f)
    val panel = levelSelectionScreenLayout(width, height).panel
    val gap = max(3f, width * 0.012f)
    val totalWidth = panel.width * 0.94f
    val tabWidth = (totalWidth - gap * (LevelPackCatalog.packs.size - 1)) / LevelPackCatalog.packs.size
    val tabHeight = min(height * 0.065f, panel.height * 0.15f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
    val left = panel.left + (panel.width - totalWidth) / 2f
    val bottom = panel.top - tabHeight - max(4f, height * 0.006f)
    return LevelPackCatalog.packs.indices.map { index ->
        UiBounds(left + index * (tabWidth + gap), bottom, tabWidth, tabHeight)
    }
}

internal const val LEVEL_SELECTION_LOCKED_PREVIEW_ASPECT_RATIO = 95f / 90f

internal fun levelSelectionLockedPreviewBounds(panel: UiBounds): UiBounds {
    val width = min(
        panel.width * 0.88f,
        panel.height * 0.60f * LEVEL_SELECTION_LOCKED_PREVIEW_ASPECT_RATIO
    )
    val height = width / LEVEL_SELECTION_LOCKED_PREVIEW_ASPECT_RATIO
    val centerY = panel.bottom + panel.height * 0.42f
    return UiBounds(
        panel.left + (panel.width - width) / 2f,
        centerY - height / 2f,
        width,
        height
    )
}

internal data class LevelSelectionLockedPreviewContentLayout(
    val title: UiBounds,
    val rangeLabel: UiBounds,
    val rangeValue: UiBounds,
    val lock: UiBounds,
    val requirementLabel: UiBounds,
    val requiredRange: UiBounds,
    val progressValue: UiBounds,
    val progressLabel: UiBounds
)

internal fun levelSelectionLockedPreviewContentLayout(bounds: UiBounds): LevelSelectionLockedPreviewContentLayout {
    require(bounds.width > 0f && bounds.height > 0f)
    fun row(centerXRatio: Float, centerYRatio: Float, widthRatio: Float, heightRatio: Float): UiBounds {
        val rowWidth = bounds.width * widthRatio
        val rowHeight = bounds.height * heightRatio
        return UiBounds(
            bounds.left + bounds.width * centerXRatio - rowWidth / 2f,
            bounds.bottom + bounds.height * centerYRatio - rowHeight / 2f,
            rowWidth,
            rowHeight
        )
    }

    val lockSize = min(bounds.width * 0.16f, bounds.height * 0.20f)
    return LevelSelectionLockedPreviewContentLayout(
        title = row(0.5f, 0.82f, 0.9f, 0.08f),
        rangeLabel = row(0.5f, 0.72f, 0.92f, 0.06f),
        rangeValue = row(0.5f, 0.64f, 0.84f, 0.075f),
        lock = UiBounds(
            bounds.left + (bounds.width - lockSize) / 2f,
            bounds.bottom + bounds.height * 0.5f - lockSize / 2f,
            lockSize,
            lockSize
        ),
        requirementLabel = row(0.5f, 0.36f, 0.92f, 0.07f),
        requiredRange = row(0.5f, 0.275f, 0.70f, 0.06f),
        progressValue = row(0.5f, 0.21f, 0.84f, 0.06f),
        progressLabel = row(0.5f, 0.14f, 0.92f, 0.05f)
    )
}

internal const val LEVELS_PER_PAGE = 15
internal const val LEVEL_SELECTION_COLUMNS = 3
internal const val LEVEL_SELECTION_ROWS = 5
internal const val LEVEL_SELECTION_GRID_WIDTH_RATIO = 0.88f
internal const val LEVEL_SELECTION_GRID_TOP_RATIO = 0.87f
internal const val LEVEL_SELECTION_GRID_BOTTOM_RATIO = 0.10f

internal data class LevelSelectionGridLayout(
    val top: Float,
    val bottom: Float,
    val cards: List<UiBounds>
)

internal fun levelSelectionGridLayout(
    width: Float,
    height: Float,
    levelsOnPage: Int
): LevelSelectionGridLayout {
    require(width > 0f && height > 0f)
    require(levelsOnPage in 0..LEVELS_PER_PAGE)

    val screen = levelSelectionScreenLayout(width, height)
    val panel = screen.panel
    val gridTop = panel.bottom + panel.height * LEVEL_SELECTION_GRID_TOP_RATIO
    val gridBottom = panel.bottom + panel.height * LEVEL_SELECTION_GRID_BOTTOM_RATIO
    val columns = levelsOnPage.coerceIn(1, LEVEL_SELECTION_COLUMNS)
    val rows = if (levelsOnPage == 0) 1 else (levelsOnPage + columns - 1) / columns
    val cardAspectRatio = 1f
    val columnGap = max(4f, min(8f, width * 0.02f))
    val pageControlClearance = screen.previousPageButton.right + columnGap
    val availableGridWidth = min(
        width * LEVEL_SELECTION_GRID_WIDTH_RATIO,
        width - pageControlClearance * 2f
    ).coerceAtLeast(0f)
    val widthLimitedHeight =
        (availableGridWidth - (columns - 1) * columnGap) / (columns * cardAspectRatio)
    val baseRowGap = max(4f, min(8f, height * 0.02f))
    val rowGap = if (rows <= 1) {
        baseRowGap
    } else {
        val availableGap = (gridTop - gridBottom - rows * widthLimitedHeight) / (rows - 1)
        max(baseRowGap, min(widthLimitedHeight * 0.85f, availableGap.coerceAtLeast(0f)))
    }
    val heightLimitedHeight = (gridTop - gridBottom - rowGap * (rows - 1)) / rows
    val preferredHeight = height * if (levelsOnPage <= 2) 0.24f else 0.115f
    val cardHeight = min(widthLimitedHeight, min(heightLimitedHeight, preferredHeight))
    val cardWidth = cardHeight * cardAspectRatio
    val gridContentHeight = rows * cardHeight + (rows - 1) * rowGap
    val firstRowTop = (gridTop + gridBottom + gridContentHeight) / 2f
    val cards = (0 until levelsOnPage).map { slot ->
        val row = slot / columns
        val column = slot % columns
        val rowStart = row * columns
        val itemsInRow = min(columns, levelsOnPage - rowStart)
        val rowWidth = itemsInRow * cardWidth + (itemsInRow - 1) * columnGap
        val rowLeft = (width - rowWidth) / 2f
        val top = firstRowTop - row * (cardHeight + rowGap)
        UiBounds(rowLeft + column * (cardWidth + columnGap), top - cardHeight, cardWidth, cardHeight)
    }
    return LevelSelectionGridLayout(gridTop, gridBottom, cards)
}

internal fun levelSelectionPageCount(levelCount: Int): Int {
    require(levelCount >= 0)
    val requiredPages = (levelCount + LEVELS_PER_PAGE - 1) / LEVELS_PER_PAGE
    return max(1, requiredPages)
}

internal fun levelSelectionPageStart(pageIndex: Int): Int {
    require(pageIndex >= 0)
    return pageIndex * LEVELS_PER_PAGE
}

internal fun levelSelectionPageAfter(currentPage: Int, pageCount: Int, direction: Int): Int {
    require(pageCount > 0)
    require(currentPage in 0 until pageCount)
    require(direction == -1 || direction == 1)
    return (currentPage + direction).coerceIn(0, pageCount - 1)
}

internal data class HowToPlayScreenLayout(
    val panel: UiBounds,
    val header: UiBounds,
    val backButton: UiBounds,
    val illustration: UiBounds,
    val instruction: UiBounds,
    val undoButton: UiBounds,
    val hintButton: UiBounds,
    val completionTip: UiBounds,
    val previousButton: UiBounds,
    val nextButton: UiBounds,
    val startButton: UiBounds,
    val progressCenterY: Float
)

internal fun howToPlayScreenLayout(width: Float, height: Float): HowToPlayScreenLayout {
    require(width > 0f && height > 0f)
    val panel = UiBounds(width * 0.04f, height * 0.06f, width * 0.92f, height * 0.88f)
    val headerWidth = min(width * 0.86f, 420f)
    val badgeWidth = min(headerWidth * 0.74f, 360f)
    val headerHeight = badgeWidth * 124f / 315f
    val header = UiBounds((width - headerWidth) / 2f, height * 0.82f, headerWidth, headerHeight)
    val backSize = max(MIN_UI_TOUCH_TARGET, min(56f, min(width * 0.13f, height * 0.08f)))
    val backButton = UiBounds(
        width * 0.055f,
        height - backSize - height * 0.025f,
        backSize,
        backSize
    )
    val boardWidth = min(width * 0.84f, height * 0.47f)
    val boardHeight = boardWidth * 2f / 3f
    val boardTop = height * 0.82f
    val illustration = UiBounds(
        (width - boardWidth) / 2f,
        boardTop - boardHeight,
        boardWidth,
        boardHeight
    )
    val navigationSize = max(MIN_UI_TOUCH_TARGET, min(56f, height * 0.06f))
    val navigationBottom = height * 0.17f
    val verticalGap = max(6f, height * 0.01f)
    val tipHeight = max(44f, min(min(94f, width * 0.84f * 94f / 395f), height * 0.09f))
    val tipWidth = tipHeight * 395f / 94f
    val completionTip = UiBounds(
        (width - tipWidth) / 2f,
        navigationBottom + navigationSize + verticalGap,
        tipWidth,
        tipHeight
    )
    val controlHeight = max(32f, min(56f, height * 0.055f))
    val controlWidth = min(width * 0.34f, controlHeight * 4f)
    val controlGap = width * 0.06f
    val controlsBottom = completionTip.top + verticalGap
    val controlsLeft = (width - controlWidth * 2f - controlGap) / 2f
    val undoButton = UiBounds(controlsLeft, controlsBottom, controlWidth, controlHeight)
    val hintButton = UiBounds(
        controlsLeft + controlWidth + controlGap,
        controlsBottom,
        controlWidth,
        controlHeight
    )
    val instructionHeight = max(40f, min(94f, height * 0.08f))
    val instruction = UiBounds(
        width * 0.05f,
        undoButton.top + verticalGap,
        width * 0.9f,
        instructionHeight
    )
    val previousButton = UiBounds(width * 0.06f, navigationBottom, navigationSize, navigationSize)
    val nextButton = UiBounds(width - previousButton.left - navigationSize, navigationBottom,
        navigationSize, navigationSize)
    val startHeight = max(MIN_UI_TOUCH_TARGET, min(58f, height * 0.07f))
    val startBottom = height * 0.075f
    val startWidth = min(width * 0.64f, startHeight * 4.2f)
    val startButton = UiBounds((width - startWidth) / 2f, startBottom, startWidth, startHeight)

    return HowToPlayScreenLayout(
        panel = panel,
        header = header,
        backButton = backButton,
        illustration = illustration,
        instruction = instruction,
        undoButton = undoButton,
        hintButton = hintButton,
        completionTip = completionTip,
        previousButton = previousButton,
        nextButton = nextButton,
        startButton = startButton,
        progressCenterY = navigationBottom + navigationSize / 2f
    )
}

internal fun howToPlayInstruction(page: Int): String {
    require(page in 0..2)
    return when (page) {
        0 -> "Slide cars to clear a path,\nthen move the green car to the exit."
        1 -> "Move blocking cars aside,\nthen move the green car to the exit."
        else -> "Use Undo to reverse a move.\nUse Hint if you get stuck."
    }
}

class HowToPlayScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val onBack: () -> Unit,
    private val onStartPlaying: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, carTextures, uiSettings) {
    private var currentPage = 0
    private var animationElapsed = 0f
    private val layout: HowToPlayScreenLayout
        get() = howToPlayScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val layout = layout
            when {
                buttonContains(layout.backButton, point.x, point.y) ->
                    pressButton(pointer, layout.backButton, point.x, point.y)
                buttonContains(layout.previousButton, point.x, point.y) && currentPage > 0 ->
                    pressButton(pointer, layout.previousButton, point.x, point.y)
                buttonContains(layout.nextButton, point.x, point.y) && currentPage < PAGE_COUNT - 1 ->
                    pressButton(pointer, layout.nextButton, point.x, point.y)
                currentPage == PAGE_COUNT - 1 && buttonContains(layout.startButton, point.x, point.y) ->
                    pressButton(pointer, layout.startButton, point.x, point.y)
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            val layout = layout
            when (released) {
                layout.backButton -> onBack()
                layout.previousButton -> currentPage = (currentPage - 1).coerceAtLeast(0)
                layout.nextButton -> currentPage = (currentPage + 1).coerceAtMost(PAGE_COUNT - 1)
                layout.startButton -> if (currentPage == PAGE_COUNT - 1) onStartPlaying()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.TUTORIAL)
        val width = ui.viewport.worldWidth
        val layout = layout
        animationElapsed = (animationElapsed + animationDelta(delta)) % 6f
        ui.drawTutorialPanel(layout.panel)
        ui.drawTutorialHeader(layout.header)
        ui.drawTutorialBackButton(layout.backButton, pressed = buttonPressed(layout.backButton))
        ui.drawTutorialIllustration(layout.illustration, currentPage, animationElapsed)
        ui.drawTutorialInstruction(layout.instruction, howToPlayInstruction(currentPage))
        if (currentPage == PAGE_COUNT - 1) {
            ui.drawTutorialControlButton(
                layout.undoButton,
                "UNDO",
                "ui/buttons/restart-button.png"
            )
            ui.drawTutorialControlButton(
                layout.hintButton,
                "HINT",
                "ui/buttons/hint-button.png"
            )
        }
        ui.drawTutorialCompletionTip(layout.completionTip)
        if (currentPage == PAGE_COUNT - 1) {
            ui.drawTutorialStartButton(
                layout.startButton,
                pressed = buttonPressed(layout.startButton)
            )
        }
        ui.drawTutorialNavigationButton(
            layout.previousButton,
            forward = false,
            enabled = currentPage > 0,
            pressed = buttonPressed(layout.previousButton)
        )
        ui.drawTutorialProgressDots(width / 2f, layout.progressCenterY, PAGE_COUNT, currentPage)
        ui.drawTutorialNavigationButton(
            layout.nextButton,
            forward = true,
            enabled = currentPage < PAGE_COUNT - 1,
            pressed = buttonPressed(layout.nextButton)
        )
        ui.registerAccessibleButton("Back", layout.backButton)
        ui.registerAccessibleButton(
            "Previous instructions page",
            layout.previousButton,
            enabled = currentPage > 0
        )
        ui.registerAccessibleButton(
            "Next instructions page",
            layout.nextButton,
            enabled = currentPage < PAGE_COUNT - 1
        )
        if (currentPage == PAGE_COUNT - 1) {
            ui.registerAccessibleButton("Start playing", layout.startButton)
        }
        ui.registerAccessibleText(
            "Instruction ${currentPage + 1} of $PAGE_COUNT: ${howToPlayInstruction(currentPage)}",
            layout.instruction
        )
        ui.finishFrame(delta)
    }

    private companion object {
        const val PAGE_COUNT = 3
    }
}

internal data class PauseScreenLayout(
    val panel: UiBounds,
    val header: UiBounds,
    val buttons: List<UiBounds>
)

internal fun pauseScreenLayout(width: Float, height: Float): PauseScreenLayout {
    require(width > 0f && height > 0f)

    val panelWidth = min(width * 0.99f, height * 0.52f)
    val naturalPanelHeight = panelWidth / PAUSE_PANEL_ASPECT_RATIO
    val headerWidth = min(width * 0.94f, panelWidth * 0.94f)
    val headerHeight = headerWidth / PAUSE_HEADER_ASPECT_RATIO
    val panelBottom = height * PAUSE_PANEL_BOTTOM_RATIO
    val panelHeight = min(naturalPanelHeight, height * PAUSE_PANEL_HEIGHT_RATIO)
    val panel = UiBounds(
        (width - panelWidth) / 2f,
        panelBottom,
        panelWidth,
        panelHeight
    )
    val headerBottom = min(
        panel.top - height * PAUSE_HEADER_PANEL_GAP_RATIO,
        height - headerHeight - height * PAUSE_PANEL_TOP_INSET_RATIO
    )
    val header = UiBounds(
        (width - headerWidth) / 2f,
        headerBottom,
        headerWidth,
        headerHeight
    )
    val buttonWidth = panelWidth * 0.90f
    val buttonHeight = max(
        MIN_UI_TOUCH_TARGET,
        min(height * PAUSE_BUTTON_HEIGHT_RATIO, buttonWidth / PAUSE_BUTTON_ASPECT_RATIO)
    )
    val buttonStep = max(
        buttonHeight + height * PAUSE_BUTTON_GAP_RATIO,
        height * PAUSE_BUTTON_STEP_RATIO
    )
    val firstButtonCenterY = panel.top - panel.height * PAUSE_FIRST_BUTTON_TOP_INSET_RATIO
    val buttons = (0..3).map { index ->
        val centerY = firstButtonCenterY - index * buttonStep
        UiBounds(
            (width - buttonWidth) / 2f,
            centerY - buttonHeight / 2f,
            buttonWidth,
            buttonHeight
        )
    }
    return PauseScreenLayout(panel, header, buttons)
}

private const val PAUSE_PANEL_ASPECT_RATIO = 500f / 640f
private const val PAUSE_HEADER_ASPECT_RATIO = 475f / 224f
private const val PAUSE_BUTTON_ASPECT_RATIO = 475f / 100f
private const val PAUSE_PANEL_HEIGHT_RATIO = 0.60f
private const val PAUSE_PANEL_BOTTOM_RATIO = 0.12f
private const val PAUSE_PANEL_TOP_INSET_RATIO = 0.015f
private const val PAUSE_HEADER_PANEL_GAP_RATIO = 0.02f
private const val PAUSE_BUTTON_HEIGHT_RATIO = 0.105f
private const val PAUSE_BUTTON_GAP_RATIO = 0.002f
private const val PAUSE_FIRST_BUTTON_TOP_INSET_RATIO = 0.19f
private const val PAUSE_BUTTON_STEP_RATIO = 0.10f

private fun drawCoinBalance(
    ui: ScreenUi,
    bounds: UiBounds,
    label: String,
    pressed: Boolean,
    backgroundPath: String? = null,
    compactHome: Boolean = false
) {
    val configuredBounds = ui.configuredButtonBounds(bounds)
    val pressScale = if (pressed) 0.97f else 1f
    val visibleBounds = UiBounds(
        configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
        configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
        configuredBounds.width * pressScale,
        configuredBounds.height * pressScale
    )
    val iconBounds = if (backgroundPath == null && compactHome) {
        ui.drawCoinBalanceButton(bounds, pressed)
        val iconSize = min(visibleBounds.height * 0.82f, 36f)
        UiBounds(
            visibleBounds.left + visibleBounds.height * 0.08f,
            visibleBounds.bottom + (visibleBounds.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
    } else if (backgroundPath == null) {
        ui.drawCoinBalanceButton(bounds, pressed)
        val iconFrameSize = visibleBounds.height * 0.86f
        val iconFrame = UiBounds(
            visibleBounds.left + visibleBounds.height * 0.09f,
            visibleBounds.bottom + (visibleBounds.height - iconFrameSize) / 2f,
            iconFrameSize,
            iconFrameSize
        )
        ui.drawHomeButton(
            iconFrame,
            "",
            UiHomeButtonStyle.BLUE,
            pressed = pressed,
            compact = true
        )
        val iconSize = min(visibleBounds.height * 0.68f, 30f)
        UiBounds(
            iconFrame.left + (iconFrame.width - iconSize) / 2f,
            iconFrame.bottom + (iconFrame.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
    } else {
        ui.drawFittedSpriteExact(backgroundPath, visibleBounds, pressed)
        val iconSize = min(visibleBounds.height * 0.52f, 30f)
        val iconCenterX = visibleBounds.left + visibleBounds.width * 0.195f
        val iconCenterY = visibleBounds.bottom + visibleBounds.height * 0.5f
        UiBounds(
            iconCenterX - iconSize / 2f,
            iconCenterY - iconSize / 2f,
            iconSize,
            iconSize
        )
    }
    ui.drawFittedSpriteExact(COIN_ICON_PATH, iconBounds, pressed)
    val textLeft = if (backgroundPath == null && compactHome) {
        iconBounds.right + visibleBounds.height * 0.08f
    } else if (backgroundPath == null) {
        visibleBounds.left + visibleBounds.height * 1.01f
    } else {
        visibleBounds.left + visibleBounds.width * 0.36f
    }
    val textWidth = if (backgroundPath == null) {
        max(1f, visibleBounds.right - textLeft - visibleBounds.height * 0.08f)
    } else {
        visibleBounds.width * 0.58f
    }
    val textCenterX = textLeft + textWidth / 2f
    val textBaseline = visibleBounds.bottom + visibleBounds.height *
        if (backgroundPath != null) 0.66f else 0.5f
    val textScale = if (backgroundPath != null) {
        if (label.length <= 6) 1.16f else 0.96f
    } else {
        if (label.length <= 6) 1.08f else 0.88f
    }
    ui.drawText(
        label,
        textCenterX + 1f,
        textBaseline - 1f,
        color = COIN_BALANCE_TEXT_SHADOW,
        fontScale = textScale,
        maxWidth = textWidth,
        maxHeight = visibleBounds.height * 0.6f,
        bold = true
    )
    ui.drawText(
        label,
        textCenterX,
        textBaseline,
        color = Color.WHITE,
        fontScale = textScale,
        maxWidth = textWidth,
        maxHeight = visibleBounds.height * 0.6f,
        bold = true
    )
}
class PauseScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val onResume: () -> Unit,
    private val onRestart: () -> Unit,
    private val onSettings: () -> Unit,
    private val onHome: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var pauseLightElapsed = 0f

    private val layout: PauseScreenLayout
        get() {
            val (width, height) = screenSize()
            return pauseScreenLayout(width, height)
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            activeButtons()
                .firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            val currentLayout = layout
            when (released) {
                currentLayout.buttons[0] -> onResume()
                currentLayout.buttons[1] -> onRestart()
                currentLayout.buttons[2] -> onSettings()
                currentLayout.buttons[3] -> onHome()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            return backKey(keycode, onResume)
        }
    }

    private fun activeButtons(): List<UiBounds> = layout.buttons

    override fun render(delta: Float) {
        pauseLightElapsed = (pauseLightElapsed + animationDelta(delta)) % PAUSE_LIGHT_CYCLE_SECONDS
        val lightPulse =
            (sin(pauseLightElapsed * Math.PI.toFloat() * 2f / PAUSE_LIGHT_CYCLE_SECONDS).toFloat() + 1f) / 2f
        ui.begin(backdrop = UiBackdrop.SPLASH)
        ui.drawDimOverlay(PAUSE_DIM_BASE_ALPHA + lightPulse * PAUSE_DIM_PULSE_ALPHA)
        val currentLayout = layout
        ui.drawSprite(PAUSE_PANEL_PATH, currentLayout.panel)
        ui.drawFittedSpriteExact(PAUSE_HEADER_PATH, currentLayout.header)

        listOf(
            PAUSE_RESUME_BUTTON_PATH,
            PAUSE_RESTART_BUTTON_PATH,
            PAUSE_SETTINGS_BUTTON_PATH,
            PAUSE_HOME_BUTTON_PATH
        ).forEachIndexed { index, path ->
            ui.drawFittedSpriteExact(
                path,
                ui.configuredButtonBounds(currentLayout.buttons[index]),
                buttonPressed(currentLayout.buttons[index])
            )
        }
        ui.registerAccessibleButton("Resume game", currentLayout.buttons[0])
        ui.registerAccessibleButton("Restart level", currentLayout.buttons[1])
        ui.registerAccessibleButton("Settings", currentLayout.buttons[2])
        ui.registerAccessibleButton("Return to Home", currentLayout.buttons[3])
        ui.finishFrame(delta)
    }

    private companion object {
        const val PAUSE_PANEL_PATH = "ui/pause/pause-panel.png"
        const val PAUSE_HEADER_PATH = "ui/pause/pause-header.png"
        const val PAUSE_RESUME_BUTTON_PATH = "ui/pause/pause-resume-button.png"
        const val PAUSE_RESTART_BUTTON_PATH = "ui/pause/pause-restart-button.png"
        const val PAUSE_SETTINGS_BUTTON_PATH = "ui/pause/pause-settings-button.png"
        const val PAUSE_HOME_BUTTON_PATH = "ui/pause/pause-home-button.png"
        const val PAUSE_LIGHT_CYCLE_SECONDS = 12f
        const val PAUSE_DIM_BASE_ALPHA = 0.16f
        const val PAUSE_DIM_PULSE_ALPHA = 0.045f
    }
}

private const val COIN_ICON_PATH = "ui/icons/coin-icon.png"
private val COIN_BALANCE_TEXT_SHADOW = Color(0.01f, 0.03f, 0.06f, 0.65f)

private enum class VictoryRewardUiState {
    INITIAL,
    AD_SHOWING,
    AWAITING_COLLECTION,
    COLLECTING,
    SHUTTER_COLLAPSING,
    COMPACT_VICTORY
}

class VictoryScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val completion: LevelCompletionStats,
    private val stars: Int,
    previousBestMoves: Int,
    private val levelNumber: Int,
    private val levelId: String,
    private val totalCars: Int,
    private val nextAvailable: Boolean,
    private val onHome: () -> Unit,
    private val onNext: (rewardCollectionComplete: Boolean) -> Unit,
    private val onLevels: () -> Unit,
    uiSettings: UiSettingsRepository,
    ads: DailyRewardAdsGateway,
    private val coinWallet: CoinWalletRepository,
    private val completionId: String,
    effectTextures: Map<String, Texture> = emptyMap(),
    private val coinReward: CoinCompletionReward = CoinCompletionReward(false, 0, 0, false),
    private val rewardProgress: VictoryRewardProgressRepository =
        VictoryRewardProgressRepository(PreferencesVictoryRewardProgressStore()),
    private val achievementUnlocks: List<AchievementUnlock> = emptyList(),
    private val reducedMotionPreference: ReducedMotionPreference = NoReducedMotionPreference,
    private val gameplayBackdrop: Texture? = null
) : UiGameScreen(
    textures,
    environmentTextures,
    uiSettings = uiSettings,
    effectTextures = effectTextures
) {
    private val adManager: AdManager = ads.asAdManager()
    private var elapsed = 0f
    private val hasCoinChoice = coinReward.totalCoins > 0 && !coinReward.duplicate
    private var rewardState = VictoryRewardUiState.INITIAL
    private var rewardStateElapsed = 0f
    private var collectedRewardAmount = coinReward.totalCoins
    private var selectedRewardMultiplier = 1
    private var collectionStartingBalance = coinWallet.balance
    private var coinChoiceStatusMessage: String? = null
    private val compactTransition: VictoryCompactTransitionProgress
        get() = when (rewardState) {
            VictoryRewardUiState.SHUTTER_COLLAPSING ->
                victoryCompactTransitionProgress(
                    rewardStateElapsed,
                    reducedMotionPreference.isReducedMotionEnabled() ||
                        uiSettings.isReducedMotionEnabled()
                )
            VictoryRewardUiState.COMPACT_VICTORY ->
                VictoryCompactTransitionProgress(0f, 1f, 1f, 1f)
            else -> VictoryCompactTransitionProgress(1f, 0f, 0f, 0f)
        }
    private val layout: VictoryScreenLayout
        get() {
            val transition = compactTransition
            return victoryScreenLayout(
                ui.viewport.worldWidth,
                ui.viewport.worldHeight,
                compactProgress = transition.panelBoundaryProgress,
                navigationProgress = transition.navigationProgress
            )
        }

    init {
        require(levelNumber > 0)
        require(totalCars > 0)
        restoreRewardState()
        if (adManager.isDummy && shouldShowCoinChoice()) {
            coinChoiceStatusMessage = "DUMMY TEST AD - NO REAL AD WILL BE SHOWN"
        }
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            if (rewardState == VictoryRewardUiState.INITIAL && shouldShowCoinChoice()) {
                if (buttonContains(current.keepCoins, point.x, point.y)) {
                    pressButton(pointer, current.keepCoins, point.x, point.y)
                } else if (
                    adManager.availability(AdPlacement.VICTORY_COIN_MULTIPLIER) ==
                        RewardedAdAvailability.READY &&
                    buttonContains(current.watchAd, point.x, point.y)
                ) {
                    pressButton(pointer, current.watchAd, point.x, point.y)
                }
            } else if (
                rewardState == VictoryRewardUiState.AWAITING_COLLECTION &&
                buttonContains(current.collectButton, point.x, point.y)
            ) {
                pressButton(pointer, current.collectButton, point.x, point.y)
            }
            if (!navigationBlocked()) {
                listOf(current.home, current.next, current.levels).forEachIndexed { index, bounds ->
                    if ((index != 1 || nextAvailable) && buttonContains(bounds, point.x, point.y)) {
                        pressButton(pointer, bounds, point.x, point.y)
                    }
                }
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when (released) {
                current.keepCoins -> if (rewardState == VictoryRewardUiState.INITIAL) {
                    collectStandardReward()
                }
                current.watchAd -> if (rewardState == VictoryRewardUiState.INITIAL) requestTripleCoinReward()
                current.home -> if (!navigationBlocked()) onHome()
                current.next -> if (!navigationBlocked() && nextAvailable) {
                    onNext(isRewardCollectionComplete())
                }
                current.levels -> if (!navigationBlocked()) onLevels()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onLevels)
    }

    override fun render(delta: Float) {
        elapsed += delta.coerceAtLeast(0f)
        val reducedMotion = reducedMotionPreference.isReducedMotionEnabled() ||
            uiSettings.isReducedMotionEnabled()
        advanceRewardState(delta, reducedMotion)
        if (rewardState == VictoryRewardUiState.COLLECTING) {
            drawCoinCollectionScreen(delta, reducedMotion)
            return
        }
        ui.begin(backdrop = UiBackdrop.VICTORY)
        val current = layout
        if (!reducedMotion) ui.updateAndDrawVictoryConfetti(delta)
        val popupProgress = victoryEntranceProgress(elapsed, 0f, 0.42f, reducedMotion)
        val popupScale = victoryBounceScale(popupProgress)
        val popupWidth = current.popup.width * popupScale
        val popupHeight = current.popup.height * popupScale
        val popupVisual = UiBounds(
            current.popup.left + (current.popup.width - popupWidth) / 2f,
            current.popup.bottom + (current.popup.height - popupHeight) / 2f,
            popupWidth,
            popupHeight
        )
        ui.drawVictoryPopupArtwork(
            popupVisual,
            alpha = popupProgress,
            earnedStars = stars,
            topSourceHeight = current.popupArtworkTopHeight
        )
        drawPopupText(
            current.levelNumber,
            levelNumber.toString().padStart(2, '0'),
            VICTORY_GOLD,
            fontScale = 1.32f,
            baselineRatio = 0.85f
        )
        val parkedText = "${completion.carsCleared} / $totalCars"
        drawPopupText(
            current.carsParked,
            parkedText,
            Color.WHITE,
            fontScale = 1.18f,
            baselineRatio = 0.85f
        )
        drawPopupText(
            current.movesUsed,
            completion.moves.toString(),
            Color.WHITE,
            fontScale = 1.18f,
            baselineRatio = 0.85f
        )
        if (stars != 3) {
            ui.drawVictoryPopupPatch(
                popupVisual, "star-rating", 496, 592, 142, 48, 382, 592, 100, 48
            )
            ui.drawVictoryPopupStars(popupVisual, stars)
        }
        if (rewardState == VictoryRewardUiState.INITIAL ||
            rewardState == VictoryRewardUiState.AD_SHOWING ||
            rewardState == VictoryRewardUiState.AWAITING_COLLECTION
        ) {
            ui.drawVictoryCoinReward(
                current.compactReward,
                current.rewardAmount,
                coinReward.totalCoins,
                alpha = popupProgress
            )
        }
        val availability = adManager.availability(AdPlacement.VICTORY_COIN_MULTIPLIER)
        when (rewardState) {
            VictoryRewardUiState.INITIAL -> drawInitialRewardControls(current, availability)
            VictoryRewardUiState.AD_SHOWING -> drawAdShowingState(current)
            VictoryRewardUiState.AWAITING_COLLECTION -> drawInitialRewardControls(current, availability)
            VictoryRewardUiState.COLLECTING -> Unit
            VictoryRewardUiState.SHUTTER_COLLAPSING,
            VictoryRewardUiState.COMPACT_VICTORY -> drawCompactState(current)
        }
        val rewardCollectionComplete = isRewardCollectionComplete()
        val victorySettled = rewardState == VictoryRewardUiState.COMPACT_VICTORY ||
            (!hasCoinChoice &&
                victoryEntranceProgress(elapsed, 0f, 0.42f, reducedMotion) >= 1f)
        val interstitialLabelVisible = shouldShowInterstitialAdLabel(
            nextAvailable = nextAvailable,
            rewardCollectionComplete = rewardCollectionComplete,
            victorySettled = victorySettled,
            availability = if (nextAvailable && rewardCollectionComplete && victorySettled) {
                adManager.interstitialAvailability(completionId)
            } else {
                InterstitialAdAvailability.UNAVAILABLE
            }
        )
        if (interstitialLabelVisible) {
            val labelBounds = victoryInterstitialAdLabelBounds(current.next)
            ui.drawText(
                "Ad",
                labelBounds.left + labelBounds.width / 2f,
                labelBounds.bottom + labelBounds.height * 0.3f,
                Color.LIGHT_GRAY,
                0.8f,
                labelBounds.width,
                labelBounds.height,
                bold = true
            )
        }
        ui.registerAccessibleButton(
            when {
                !nextAvailable -> "All levels complete"
                interstitialLabelVisible ->
                    "Next level. A short advertisement may appear before the next level."
                else -> "Next level"
            },
            current.next,
            enabled = nextAvailable && !navigationBlocked()
        )
        ui.registerAccessibleButton("Return home", current.home, enabled = !navigationBlocked())
        ui.registerAccessibleButton("Return to levels", current.levels, enabled = !navigationBlocked())
        ui.finishFrame(delta, reducedMotion)
    }

    override fun hide() {
        ui.resetVictoryConfetti()
        super.hide()
    }

    private fun shouldShowCoinChoice(): Boolean =
        hasCoinChoice && rewardState == VictoryRewardUiState.INITIAL

    private fun isRewardCollectionComplete(): Boolean =
        !hasCoinChoice ||
            rewardProgress.stage(completionId) == VictoryRewardProgressStage.NORMAL_COLLECTED ||
            rewardProgress.stage(completionId) == VictoryRewardProgressStage.AD_COLLECTED

    private fun collectStandardReward() {
        if (!shouldShowCoinChoice()) return
        collectionStartingBalance = coinWallet.balance
        val reward = coinWallet.awardLevelCompletion(
            levelId = levelId,
            completionId = completionId,
            vehicleCount = totalCars,
            stars = stars,
            rewardMultiplier = 1
        )
        if (reward.duplicate) {
            restoreDuplicateReward()
            return
        }
        collectedRewardAmount = reward.totalCoins
        if (!rewardProgress.markNormalCollected(completionId)) {
            restoreRewardState()
            return
        }
        selectedRewardMultiplier = 1
        coinChoiceStatusMessage = null
        playAudioCue(AudioCue.COIN_REWARD)
        transitionRewardState(VictoryRewardUiState.COLLECTING)
    }

    private fun requestTripleCoinReward() {
        requestRewardedAd(3)
    }

    private fun requestRewardedAd(multiplier: Int) {
        if (!shouldShowCoinChoice()) return
        val availability = adManager.availability(AdPlacement.VICTORY_COIN_MULTIPLIER)
        if (availability != RewardedAdAvailability.READY) {
            coinChoiceStatusMessage = when (availability) {
                RewardedAdAvailability.LOADING -> "AD STILL LOADING"
                RewardedAdAvailability.UNAVAILABLE -> "AD UNAVAILABLE"
                RewardedAdAvailability.DISABLED -> "ADS OFF"
                RewardedAdAvailability.READY -> return
            }
            return
        }

        transitionRewardState(VictoryRewardUiState.AD_SHOWING)
        selectedRewardMultiplier = multiplier
        coinChoiceStatusMessage = null
        adManager.showRewarded(AdPlacement.VICTORY_COIN_MULTIPLIER) { result ->
            Gdx.app.postRunnable { handleRewardedAdResult(result, multiplier) }
        }
    }

    private fun handleRewardedAdResult(result: RewardedAdResult, multiplier: Int) {
        if (rewardState != VictoryRewardUiState.AD_SHOWING) return
        when (result) {
            RewardedAdResult.REWARDED -> {
                val pendingSaved = if (multiplier == 1) {
                    rewardProgress.markNormalAdRewardPending(completionId)
                } else {
                    rewardProgress.markAdRewardPending(completionId)
                }
                if (pendingSaved) {
                    startRewardedCollection(multiplier, alreadyInProgress = false)
                } else {
                    restoreRewardState()
                }
            }
            RewardedAdResult.CLOSED_WITHOUT_REWARD -> restoreAfterUnrewardedAd("AD CLOSED - NO REWARD")
            RewardedAdResult.UNAVAILABLE -> restoreAfterUnrewardedAd("AD UNAVAILABLE")
            RewardedAdResult.FAILED -> restoreAfterUnrewardedAd("AD FAILED - NO REWARD")
        }
    }

    private fun startRewardedCollection(multiplier: Int, alreadyInProgress: Boolean) {
        val collectionStarted = when {
            multiplier == 1 && alreadyInProgress -> true
            multiplier == 1 -> rewardProgress.beginNormalAdCollection(completionId)
            alreadyInProgress -> true
            else -> rewardProgress.beginAdCollection(completionId)
        }
        if (!collectionStarted) {
            restoreRewardState()
            return
        }
        selectedRewardMultiplier = multiplier
        collectionStartingBalance = coinWallet.balance
        val reward = coinWallet.awardLevelCompletion(
            levelId = levelId,
            completionId = completionId,
            vehicleCount = totalCars,
            stars = stars,
            rewardMultiplier = multiplier
        )
        collectedRewardAmount = if (reward.duplicate) {
            awardedCompletionCoins().takeIf { it > 0 }
                ?: Math.multiplyExact(NORMAL_VICTORY_REWARD, multiplier)
        } else {
            Math.multiplyExact(reward.totalCoins, multiplier)
        }
        if (reward.duplicate) {
            collectionStartingBalance =
                (coinWallet.balance - collectedRewardAmount).coerceAtLeast(0)
        }
        if (multiplier == 1) {
            rewardProgress.markNormalAdCollected(completionId)
        } else {
            rewardProgress.markAdCollected(completionId)
        }
        coinChoiceStatusMessage = null
        playAudioCue(AudioCue.COIN_REWARD)
        transitionRewardState(VictoryRewardUiState.COLLECTING)
    }

    private fun restoreAfterUnrewardedAd(message: String) {
        coinChoiceStatusMessage = message
        transitionRewardState(VictoryRewardUiState.INITIAL)
    }

    private fun restoreRewardState() {
        if (coinReward.duplicate) {
            restoreDuplicateReward()
            return
        }
        when (rewardProgress.stage(completionId)) {
            VictoryRewardProgressStage.AVAILABLE -> Unit
            VictoryRewardProgressStage.NORMAL_AD_REWARD_PENDING -> {
                startRewardedCollection(1, alreadyInProgress = false)
            }
            VictoryRewardProgressStage.NORMAL_AD_COLLECTION_IN_PROGRESS -> {
                startRewardedCollection(1, alreadyInProgress = true)
            }
            VictoryRewardProgressStage.AD_REWARD_PENDING -> {
                startRewardedCollection(3, alreadyInProgress = false)
            }
            VictoryRewardProgressStage.AD_COLLECTION_IN_PROGRESS -> {
                startRewardedCollection(3, alreadyInProgress = true)
            }
            VictoryRewardProgressStage.NORMAL_COLLECTED -> {
                collectedRewardAmount = coinReward.totalCoins
                transitionRewardState(VictoryRewardUiState.COMPACT_VICTORY)
            }
            VictoryRewardProgressStage.AD_COLLECTED -> {
                collectedRewardAmount = Math.multiplyExact(coinReward.totalCoins, 3)
                transitionRewardState(VictoryRewardUiState.COMPACT_VICTORY)
            }
        }
    }

    private fun restoreDuplicateReward() {
        val hasAdBonus = coinWallet.transactions.any {
            it.referenceId == "$completionId-x3" &&
                it.kind == CoinTransactionKind.REWARDED_AD_REWARD
        }
        collectedRewardAmount = awardedCompletionCoins().takeIf { it > 0 }
            ?: if (hasAdBonus) Math.multiplyExact(NORMAL_VICTORY_REWARD, 3)
            else NORMAL_VICTORY_REWARD
        if (hasAdBonus) {
            rewardProgress.markAdCollected(completionId)
        } else {
            rewardProgress.markNormalCollected(completionId)
        }
        transitionRewardState(VictoryRewardUiState.COMPACT_VICTORY)
    }

    private fun awardedCompletionCoins(): Int = coinWallet.transactions
        .asSequence()
        .filter {
            it.referenceId == completionId ||
                it.referenceId == "$completionId-performance" ||
                it.referenceId == "$completionId-x3"
        }
        .sumOf { it.delta }
        .coerceAtLeast(0)

    private fun advanceRewardState(delta: Float, reducedMotion: Boolean) {
        val step = victoryRewardAnimationStep(delta)
        rewardStateElapsed += step
        when (rewardState) {
            VictoryRewardUiState.COLLECTING ->
                if (reducedMotion ||
                    rewardStateElapsed >= VICTORY_COLLECTION_ANIMATION_DURATION
                ) {
                    transitionRewardState(VictoryRewardUiState.SHUTTER_COLLAPSING)
                }
            VictoryRewardUiState.SHUTTER_COLLAPSING ->
                if (reducedMotion ||
                    rewardStateElapsed >= VICTORY_COMPACT_TRANSITION_DURATION
                ) {
                    transitionRewardState(VictoryRewardUiState.COMPACT_VICTORY)
                }
            else -> Unit
        }
    }

    private fun transitionRewardState(destination: VictoryRewardUiState) {
        rewardState = destination
        rewardStateElapsed = 0f
    }

    private fun displayedRewardAmount(): Int =
        if (rewardState == VictoryRewardUiState.SHUTTER_COLLAPSING ||
            rewardState == VictoryRewardUiState.COMPACT_VICTORY
        ) {
            collectedRewardAmount
        } else {
            coinReward.totalCoins
        }

    private fun navigationBlocked(): Boolean = rewardState in setOf(
        VictoryRewardUiState.AD_SHOWING,
        VictoryRewardUiState.AWAITING_COLLECTION,
        VictoryRewardUiState.COLLECTING,
        VictoryRewardUiState.SHUTTER_COLLAPSING
    )

    private fun drawInitialRewardControls(
        current: VictoryScreenLayout,
        availability: RewardedAdAvailability
    ) {
        val normalRewardEnabled = shouldShowCoinChoice()
        val adRewardEnabled = normalRewardEnabled &&
            availability == RewardedAdAvailability.READY
        ui.drawVictoryRewardOptionButton(
            current.keepCoins,
            "ui/victory/collect-100-button.png",
            pressed = buttonPressed(current.keepCoins),
            enabled = normalRewardEnabled
        )
        ui.drawVictoryRewardOptionButton(
            current.watchAd,
            "ui/victory/watch-ad-300-button.png",
            pressed = buttonPressed(current.watchAd),
            enabled = adRewardEnabled
        )
        drawCompactNavigationButton(
            current.home,
            "victory_ui_assets/victory_nav_home_clean.png",
            enabled = true
        )
        drawCompactNavigationButton(
            current.next,
            "victory_ui_assets/victory_nav_next_clean.png",
            enabled = nextAvailable
        )
        drawCompactNavigationButton(
            current.levels,
            "victory_ui_assets/victory_nav_levels_clean.png",
            enabled = true
        )
        if (coinChoiceStatusMessage != null) {
            val statusBounds = victoryPopupSourceRect(layout.popup, 354f, 817f, 185f, 30f)
            ui.drawVictoryPopupSolidPatch(statusBounds, 0.025f, 0.075f, 0.16f, 0.96f)
            ui.drawText(
                coinChoiceStatusMessage!!.uppercase(),
                statusBounds.left + statusBounds.width / 2f,
                statusBounds.bottom + statusBounds.height * 0.3f,
                Color.WHITE,
                0.64f,
                statusBounds.width,
                statusBounds.height,
                bold = true
            )
        }
        if (shouldShowCoinChoice()) {
            ui.registerAccessibleButton(
                "Collect ${coinReward.totalCoins} coins",
                current.keepCoins,
                enabled = normalRewardEnabled
            )
            ui.registerAccessibleButton(
                if (adManager.isDummy) {
                    "Watch a dummy test ad for ${Math.multiplyExact(coinReward.totalCoins, 3)} coins"
                } else {
                    "Watch a rewarded ad for ${Math.multiplyExact(coinReward.totalCoins, 3)} coins"
                },
                current.watchAd,
                enabled = adRewardEnabled
            )
        }
    }

    private fun drawAdShowingState(current: VictoryScreenLayout) {
        ui.drawVictoryPopupSolidPatch(current.popup, 0.005f, 0.015f, 0.045f, 0.72f)
        val modalWidth = current.popup.width * 0.78f
        val modalHeight = current.popup.height * 0.32f
        val modal = UiBounds(
            current.popup.left + (current.popup.width - modalWidth) / 2f,
            current.popup.bottom + (current.popup.height - modalHeight) / 2f,
            modalWidth,
            modalHeight
        )
        ui.drawVictoryPopupSolidPatch(modal, 0.01f, 0.08f, 0.17f, 0.98f)
        ui.drawText(
            "WATCHING REWARDED AD...",
            modal.left + modal.width / 2f,
            modal.bottom + modal.height * 0.64f,
            Color.WHITE,
            1.02f,
            modal.width * 0.92f,
            modal.height * 0.24f,
            bold = true
        )
        ui.drawLoadingBar(
            UiBounds(
                modal.left + modal.width * 0.22f,
                modal.bottom + modal.height * 0.24f,
                modal.width * 0.56f,
                max(5f, modal.height * 0.08f)
            ),
            elapsed
        )
    }

    private fun drawCoinCollectionScreen(delta: Float, reducedMotion: Boolean) {
        val width = ui.viewport.worldWidth
        val height = ui.viewport.worldHeight
        val collection = victoryCoinCollectionLayout(width, height)
        val animation = victoryCoinCollectionAnimationProgress(
            rewardStateElapsed,
            reducedMotion
        )
        val confirmedRewardAmount = coinWallet.balance - collectionStartingBalance
        check(confirmedRewardAmount == collectedRewardAmount) {
            "The persisted wallet delta does not match the confirmed Victory reward."
        }
        val holdFadeStart =
            VICTORY_COLLECTION_ANIMATION_DURATION - COLLECTION_FADE_OUT_DURATION
        val outroFade = if (reducedMotion) {
            1f
        } else {
            1f - ((rewardStateElapsed - holdFadeStart) / COLLECTION_FADE_OUT_DURATION)
                .coerceIn(0f, 1f)
        }
        val fade = animation.introProgress * outroFade
        ui.begin(background = COLLECTION_BACKGROUND, backdrop = null)
        ui.drawVictoryCoinCollectionBackdrop(collection.frame, rewardStateElapsed, fade)
        val transferEnd = VICTORY_COLLECTION_INTRO_DURATION +
            VICTORY_COIN_TRANSFER_DURATION
        val arrivalPulse = if (reducedMotion) {
            0f
        } else if (rewardStateElapsed >= transferEnd) {
            (1f - (rewardStateElapsed - transferEnd) / WALLET_CONFIRMATION_PULSE_DURATION)
                .coerceIn(0f, 1f)
        } else {
            ((sin(rewardStateElapsed * Math.PI.toFloat() * 4f) + 1f) * 0.5f) *
                animation.coinTransferProgress
        }
        val walletPulse = (arrivalPulse + (sin(rewardStateElapsed * 3f) + 1f) * 0.04f)
            .coerceIn(0f, 1f)
        ui.drawVictoryCoinCollectionCoin(collection.source, rewardStateElapsed, fade)
        ui.drawVictoryCoinCollectionWallet(collection.wallet, walletPulse, alpha = fade)
        drawCoinFlight(
            collection.source,
            collection.walletOpening,
            animation.coinTransferElapsed,
            VICTORY_COIN_TRANSFER_DURATION,
            coinCount = 4
        )
        ui.drawVictoryCoinCollectionStatus(collection.statusLabel, alpha = fade)
        ui.drawVictoryCoinCollectionCounter(
            collection.counter,
            confirmedRewardAmount,
            animation.counterProgress,
            alpha = fade
        )
        ui.finishFrame(delta, reducedMotion)
    }

    private fun drawCompactState(current: VictoryScreenLayout) {
        val transition = compactTransition
        val reward = current.compactReward
        val rewardProgress = transition.rewardSectionProgress
        val rewardScale = 0.9f + 0.1f * rewardProgress
        val rewardVisual = UiBounds(
            reward.left + reward.width * (1f - rewardScale) / 2f,
            reward.bottom + reward.height * (1f - rewardScale) / 2f,
            reward.width * rewardScale,
            reward.height * rewardScale
        )
        ui.drawVictoryCoinReward(
            rewardVisual,
            current.rewardAmount,
            displayedRewardAmount(),
            alpha = rewardProgress
        )
        drawCompactNavigationButton(
            current.home,
            "victory_ui_assets/victory_nav_home_clean.png",
            enabled = true
        )
        drawCompactNavigationButton(
            current.next,
            "victory_ui_assets/victory_nav_next_clean.png",
            enabled = nextAvailable
        )
        drawCompactNavigationButton(
            current.levels,
            "victory_ui_assets/victory_nav_levels_clean.png",
            enabled = true
        )
    }

    private fun drawCompactNavigationButton(
        bounds: UiBounds,
        artworkPath: String,
        enabled: Boolean
    ) {
        ui.drawVictoryNavigationButton(
            bounds,
            artworkPath,
            enabled = enabled,
            pressed = buttonPressed(bounds)
        )
    }

    private fun drawCoinFlight(
        source: UiBounds,
        destination: UiBounds,
        elapsed: Float,
        duration: Float,
        coinCount: Int
    ) {
        val startX = source.left + source.width / 2f
        val startY = source.bottom + source.height / 2f
        val endX = destination.left + destination.width / 2f
        val endY = destination.bottom + destination.height / 2f
        val size = max(
            10f,
            min(ui.viewport.worldWidth * 0.085f, ui.viewport.worldHeight * 0.045f)
        )
        repeat(coinCount) { index ->
            val stagger = index * duration * 0.14f
            val progress = ((elapsed - stagger) / (duration - stagger)).coerceIn(0f, 1f)
            if (elapsed < stagger || elapsed > duration) return@repeat
            val side = if (index % 2 == 0) 1f else -1f
            val point = victoryCoinFlightPoint(
                startX,
                startY,
                endX,
                endY,
                progress,
                index,
                ui.viewport.worldWidth,
                ui.viewport.worldHeight
            )
            val shrink = ((progress - 0.84f) / 0.16f).coerceIn(0f, 1f)
            val perspectiveScale = 0.62f + point.depth * 0.52f - progress * 0.22f
            val visualSize = size * perspectiveScale * (1f - shrink * 0.42f)
            val coinBounds = UiBounds(
                point.x - visualSize / 2f,
                point.y - visualSize / 2f,
                visualSize,
                visualSize
            )
            val alpha = (progress * 7f).coerceIn(0f, 1f) *
                (1f - ((progress - 0.9f) / 0.1f).coerceIn(0f, 1f))
            val flip = 0.22f + abs(
                cos(progress * Math.PI.toFloat() * 2f + index * 0.76f)
            ) * 0.78f
            ui.drawVictoryCoinCollectionFlyingCoin(
                coinBounds,
                alpha,
                rotationDegrees = side * progress * (250f + index * 24f),
                horizontalScale = flip
            )
        }
    }

    private fun drawPopupText(
        bounds: UiBounds,
        text: String,
        color: Color,
        fontScale: Float,
        baselineRatio: Float = 0.3f
    ) {
        ui.drawText(
            text,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * baselineRatio,
            color,
            fontScale,
            bounds.width,
            bounds.height,
            bold = true,
            boldOffsetPixels = 1.4f
        )
    }

    companion object {
        private const val NORMAL_VICTORY_REWARD = 100
        private const val COLLECTION_FADE_OUT_DURATION = 0.18f
        private const val WALLET_CONFIRMATION_PULSE_DURATION = 0.42f
        private val COLLECTION_BACKGROUND = Color.valueOf("030D24")
        private val VICTORY_GOLD = Color.valueOf("F0C75E")
    }
}

internal data class PackUnlockScreenLayout(
    val panel: UiBounds,
    val hero: UiBounds,
    val title: UiBounds,
    val range: UiBounds,
    val message: UiBounds,
    val continueButton: UiBounds
)

internal fun packUnlockScreenLayout(width: Float, height: Float): PackUnlockScreenLayout {
    require(width > 0f && height > 0f)
    val panelWidth = min(width * 0.9f, height * 0.62f)
    val panelHeight = min(height * 0.76f, panelWidth * 1.35f)
    val panel = UiBounds(
        (width - panelWidth) / 2f,
        (height - panelHeight) / 2f,
        panelWidth,
        panelHeight
    )
    val heroWidth = min(panelWidth * 0.36f, panelHeight * 0.23f)
    val heroHeight = heroWidth * (512f / 768f)
    val centerX = width / 2f
    return PackUnlockScreenLayout(
        panel = panel,
        hero = UiBounds(
            centerX - heroWidth / 2f,
            panel.bottom + panelHeight * 0.62f,
            heroWidth,
            heroHeight
        ),
        title = UiBounds(
            panel.left + panelWidth * 0.07f,
            panel.bottom + panelHeight * 0.48f,
            panelWidth * 0.86f,
            panelHeight * 0.11f
        ),
        range = UiBounds(
            panel.left + panelWidth * 0.07f,
            panel.bottom + panelHeight * 0.36f,
            panelWidth * 0.86f,
            panelHeight * 0.09f
        ),
        message = UiBounds(
            panel.left + panelWidth * 0.08f,
            panel.bottom + panelHeight * 0.24f,
            panelWidth * 0.84f,
            panelHeight * 0.08f
        ),
        continueButton = UiBounds(
            panel.left + panelWidth * 0.12f,
            panel.bottom + panelHeight * 0.07f,
            panelWidth * 0.76f,
            max(MIN_UI_TOUCH_TARGET, panelHeight * 0.105f)
        )
    )
}

class PackUnlockScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val pack: LevelPack,
    private val onContinue: () -> Unit,
    uiSettings: UiSettingsRepository,
    effectTextures: Map<String, Texture> = emptyMap()
) : UiGameScreen(
    textures,
    environmentTextures,
    uiSettings = uiSettings,
    effectTextures = effectTextures
) {
    private var elapsed = 0f
    private val layout: PackUnlockScreenLayout
        get() {
            val (width, height) = screenSize()
            return packUnlockScreenLayout(width, height)
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val bounds = layout.continueButton
            if (buttonContains(bounds, point.x, point.y)) {
                pressButton(pointer, bounds, point.x, point.y)
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val buttonBounds = layout.continueButton
            val released = releaseButton(pointer, point.x, point.y)
            if (released == buttonBounds) {
                uiSettings.vibrateIfEnabled()
                onContinue()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onContinue)
    }

    override fun render(delta: Float) {
        elapsed += animationDelta(delta)
        val reducedMotion = uiSettings.isReducedMotionEnabled()
        ui.begin(backdrop = UiBackdrop.VICTORY)
        val current = layout
        val entrance = victoryEntranceProgress(elapsed, 0.1f, 0.65f, reducedMotion)
        ui.updateAndDrawVictoryConfetti(delta)
        ui.drawVictoryResultsPanel(current.panel, rowCount = 0, alpha = entrance)
        ui.drawVictoryHeroGlow(
            current.hero.left + current.hero.width / 2f,
            current.hero.bottom + current.hero.height / 2f,
            current.hero.height * 0.65f
        )
        ui.drawVictorySprite(
            ScreenUi.VICTORY_HERO_PATH,
            victoryHeroFloatingBounds(current.hero, elapsed, reducedMotion),
            entrance
        )
        ui.drawVictoryBanner(current.title, "PACK ${pack.number} UNLOCKED!", entrance)
        ui.drawText(
            "LEVELS ${pack.firstLevel.toString().padStart(2, '0')}–${pack.lastLevel}",
            current.range.left + current.range.width / 2f,
            current.range.bottom + current.range.height * 0.58f,
            Color.valueOf("FFE28A"),
            1.08f,
            current.range.width * 0.92f,
            current.range.height * 0.78f,
            bold = true
        )
        ui.drawText(
            "A new set of parking challenges is ready.",
            current.message.left + current.message.width / 2f,
            current.message.bottom + current.message.height * 0.58f,
            Color.WHITE,
            0.8f,
            current.message.width * 0.94f,
            current.message.height * 0.84f
        )
        ui.drawVictoryPrimaryButton(
            current.continueButton,
            "CONTINUE",
            enabled = true,
            pressed = buttonPressed(current.continueButton),
            attention = if (reducedMotion) 0f else (sin(elapsed * 2.6f) + 1f) * 0.5f,
            alpha = entrance
        )
        ui.registerAccessibleButton(
            "Continue to level ${pack.firstLevel}",
            current.continueButton
        )
        ui.finishFrame(delta)
    }
}

class SettingsScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val audioManager: GameAudioManager,
    uiSettings: UiSettingsRepository,
    private val onBack: () -> Unit,
    private val subscriptionManager: SubscriptionManager? = null,
    private val localNotificationGateway: LocalNotificationGateway = NoOpLocalNotificationGateway,
    private val onPrivacyPolicy: () -> Unit = {}
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private enum class InfoPage {
        Subscription,
        Notifications
    }

    private var settingsAnimationElapsed = 0f
    private val headerPulseTint = Color.WHITE.cpy()

    private val backButton: UiBounds
        get() {
            val width = ui.viewport.worldWidth
            val height = ui.viewport.worldHeight
            val size = min(width * 0.14f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
            return UiBounds(12f, height - size - 12f, size, size)
        }
    private val panel: UiBounds
        get() = settingsPanelBounds(ui.viewport.worldWidth, ui.viewport.worldHeight)
    private var infoPage: InfoPage? = null
    private var activeSlider: UiBounds? = null
    private var premiumSubscriptionScrollOffset = 0f
    private var premiumSubscriptionSelectedPlanId: String? = null
    private var premiumSubscriptionAnimationElapsed = 0f
    private var premiumScrollPointerStartY: Float? = null
    private var premiumScrollStartOffset = 0f
    private var premiumScrollPointerActive = false
    private var premiumPointerDidScroll = false

    private fun rowBounds(index: Int): UiBounds {
        return settingsRowBounds(index, ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    private fun toggleBounds(index: Int): UiBounds {
        return settingsToggleBounds(index, ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    private val musicToggle: UiBounds get() = toggleBounds(1)
    private val sfxToggle: UiBounds get() = toggleBounds(0)
    private val vibrationToggle: UiBounds get() = toggleBounds(2)
    private val reducedMotionToggle: UiBounds get() = toggleBounds(3)
    private val particleEffectsToggle: UiBounds get() = toggleBounds(4)
    private val musicVolumeSlider: UiBounds get() = audioVolumeSlider(1)
    private val sfxVolumeSlider: UiBounds get() = audioVolumeSlider(0)
    private val privacyEntry: UiBounds
        get() = rowBounds(6)
    private val subscriptionEntry: UiBounds
        get() = rowBounds(5)
    private val notificationsEntry: UiBounds
        get() = rowBounds(7)
    private val notificationToggles: List<UiBounds>
        get() = (0 until NOTIFICATION_SETTINGS_TOGGLE_COUNT).map {
            notificationSettingsToggleBounds(it, ui.viewport.worldWidth, ui.viewport.worldHeight)
        }
    private fun audioVolumeSlider(index: Int): UiBounds {
        return settingsAudioSliderBounds(index, ui.viewport.worldWidth, ui.viewport.worldHeight)
    }

    private fun sliderTouchBounds(bounds: UiBounds): UiBounds {
        val height = max(MIN_UI_TOUCH_TARGET, bounds.height)
        return UiBounds(bounds.left, bounds.bottom + (bounds.height - height) / 2f, bounds.width, height)
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (infoPage == InfoPage.Subscription) {
                handlePremiumSubscriptionTouchDown(pointer, point.x, point.y)
                return true
            }
            when {
                buttonContains(backButton, point.x, point.y) ->
                    pressButton(pointer, backButton, point.x, point.y)
                infoPage == InfoPage.Notifications &&
                    notificationToggles.any { buttonContains(it, point.x, point.y) } -> {
                    val bounds = notificationToggles.first { buttonContains(it, point.x, point.y) }
                    pressButton(pointer, bounds, point.x, point.y)
                }
                infoPage != null -> Unit
                buttonContains(musicToggle, point.x, point.y) ->
                    pressButton(pointer, musicToggle, point.x, point.y)
                buttonContains(sfxToggle, point.x, point.y) ->
                    pressButton(pointer, sfxToggle, point.x, point.y)
                buttonContains(vibrationToggle, point.x, point.y) ->
                    pressButton(pointer, vibrationToggle, point.x, point.y)
                buttonContains(reducedMotionToggle, point.x, point.y) ->
                    pressButton(pointer, reducedMotionToggle, point.x, point.y)
                buttonContains(particleEffectsToggle, point.x, point.y) ->
                    pressButton(pointer, particleEffectsToggle, point.x, point.y)
                buttonContains(notificationsEntry, point.x, point.y) ->
                    pressButton(pointer, notificationsEntry, point.x, point.y)
                buttonContains(subscriptionEntry, point.x, point.y) ->
                    pressButton(pointer, subscriptionEntry, point.x, point.y)
                buttonContains(privacyEntry, point.x, point.y) ->
                    pressButton(pointer, privacyEntry, point.x, point.y)
                buttonContains(sliderTouchBounds(musicVolumeSlider), point.x, point.y) -> {
                    activeSlider = musicVolumeSlider
                    setVolume(musicVolumeSlider, point.x) { audioManager.setMusicVolume(it) }
                }
                buttonContains(sliderTouchBounds(sfxVolumeSlider), point.x, point.y) -> {
                    activeSlider = sfxVolumeSlider
                    setVolume(sfxVolumeSlider, point.x) { audioManager.setSfxVolume(it) }
                }
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            if (infoPage == InfoPage.Subscription) {
                handlePremiumSubscriptionTouchDragged(pointer, screenX, screenY)
                return true
            }
            val slider = activeSlider ?: return false
            val x = ui.unproject(screenX, screenY).x
            when (slider) {
                musicVolumeSlider -> setVolume(slider, x) { audioManager.setMusicVolume(it) }
                sfxVolumeSlider -> setVolume(slider, x) { audioManager.setSfxVolume(it) }
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            activeSlider = null
            if (released != null) uiSettings.vibrateIfEnabled()
            if (infoPage == InfoPage.Subscription) {
                handlePremiumSubscriptionTouchUp(released)
                return true
            }
            when {
                released == backButton -> {
                    if (infoPage == null) onBack() else infoPage = null
                }
                released == musicToggle ->
                    audioManager.setMusicEnabled(!audioManager.settings.musicEnabled)
                released == sfxToggle ->
                    audioManager.setSfxEnabled(!audioManager.settings.sfxEnabled)
                released == vibrationToggle ->
                    uiSettings.setVibrationEnabled(!uiSettings.settings.vibrationEnabled)
                released == reducedMotionToggle ->
                    uiSettings.setReducedMotionEnabled(!uiSettings.settings.reducedMotionEnabled)
                released == particleEffectsToggle ->
                    uiSettings.setParticleEffectsEnabled(!uiSettings.settings.particleEffectsEnabled)
                released == notificationToggles[0] ->
                    updateNotificationSettings { copy(enabled = !enabled) }
                released == notificationsEntry && infoPage == null -> infoPage = InfoPage.Notifications
                released == privacyEntry && infoPage == null -> onPrivacyPolicy()
                released == subscriptionEntry -> openSubscriptionPage()
            }
            return true
        }

        override fun scrolled(amountX: Float, amountY: Float): Boolean {
            if (infoPage != InfoPage.Subscription) return false
            val layout = currentPremiumSubscriptionLayout()
            premiumSubscriptionScrollOffset =
                (layout.scrollOffset + amountY * layout.scale * 48f)
                    .coerceIn(0f, layout.maxScrollOffset)
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode) {
            if (infoPage == null) onBack() else infoPage = null
        }
    }

    private fun currentPremiumSubscriptionLayout() = premiumSubscriptionLayout(
        ui.viewport.worldWidth,
        ui.viewport.worldHeight,
        premiumSubscriptionScrollOffset
    )

    private fun openSubscriptionPage() {
        premiumSubscriptionScrollOffset = 0f
        infoPage = InfoPage.Subscription
        subscriptionManager?.refresh()
        syncPremiumSubscriptionSelection()
    }

    private fun syncPremiumSubscriptionSelection() {
        val state = subscriptionManager?.uiState
        premiumSubscriptionSelectedPlanId = selectedSubscriptionBasePlanId(
            premiumSubscriptionSelectedPlanId,
            state?.offers.orEmpty(),
            state?.entitlement ?: SubscriptionEntitlement()
        )
    }

    private fun handlePremiumSubscriptionTouchDown(pointer: Int, x: Float, y: Float) {
        val layout = currentPremiumSubscriptionLayout()
        premiumScrollPointerStartY = y
        premiumScrollStartOffset = layout.scrollOffset
        premiumScrollPointerActive = layout.scrollViewport.contains(x, y)
        premiumPointerDidScroll = false
        val state = subscriptionManager?.uiState
        syncPremiumSubscriptionSelection()
        val offers = state?.offers.orEmpty()
        val operationBusy = state?.let { isSubscriptionOperationBusy(it.operation) } ?: false
        val premiumActive = state?.entitlement?.grantsAdFree() == true
        val selectedOfferAvailable = offers.any {
            it.basePlanId == premiumSubscriptionSelectedPlanId
        }
        val targets = buildList {
            add(layout.backButton)
            add(layout.closeButton)
            if (premiumScrollPointerActive) {
                if (offers.any { it.basePlanId == SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID }) {
                    add(layout.monthlyPlan)
                }
                if (offers.any { it.basePlanId == SubscriptionEntitlement.YEARLY_BASE_PLAN_ID }) {
                    add(layout.yearlyPlan)
                }
                if (subscriptionManager != null && selectedOfferAvailable &&
                    !operationBusy && !premiumActive
                ) {
                    add(layout.subscribeButton)
                }
                if (subscriptionManager != null && !operationBusy) add(layout.restoreButton)
                if (subscriptionManager != null) add(layout.manageButton)
            }
        }
        val target = targets.firstOrNull {
            (it == layout.backButton || it == layout.closeButton ||
                layout.scrollViewport.contains(x, y)) &&
                buttonContains(it, x, y)
        }
        target?.let { pressButton(pointer, it, x, y) }
    }

    private fun handlePremiumSubscriptionTouchDragged(pointer: Int, screenX: Int, screenY: Int) {
        if (!premiumScrollPointerActive) return
        val startY = premiumScrollPointerStartY ?: return
        val point = ui.unproject(screenX, screenY)
        val layout = currentPremiumSubscriptionLayout()
        if (!premiumPointerDidScroll &&
            kotlin.math.abs(point.y - startY) > 8f * layout.scale
        ) {
            premiumPointerDidScroll = true
            buttonPressState.cancel()
        }
        if (premiumPointerDidScroll) {
            premiumSubscriptionScrollOffset =
                (premiumScrollStartOffset + point.y - startY)
                    .coerceIn(0f, layout.maxScrollOffset)
        }
    }

    private fun handlePremiumSubscriptionTouchUp(released: UiBounds?) {
        val layout = currentPremiumSubscriptionLayout()
        val state = subscriptionManager?.uiState
        syncPremiumSubscriptionSelection()
        val offers = state?.offers.orEmpty()
        if (!premiumPointerDidScroll) {
            when (released) {
                layout.backButton, layout.closeButton -> infoPage = null
                layout.monthlyPlan -> {
                    if (offers.any { it.basePlanId == SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID }) {
                        premiumSubscriptionSelectedPlanId =
                            SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID
                    }
                }
                layout.yearlyPlan -> {
                    if (offers.any { it.basePlanId == SubscriptionEntitlement.YEARLY_BASE_PLAN_ID }) {
                        premiumSubscriptionSelectedPlanId =
                            SubscriptionEntitlement.YEARLY_BASE_PLAN_ID
                    }
                }
                layout.subscribeButton -> {
                    val busy = state?.let { isSubscriptionOperationBusy(it.operation) } ?: true
                    val premiumActive = state?.entitlement?.grantsAdFree() == true
                    val selectedAvailable = offers.any {
                        it.basePlanId == premiumSubscriptionSelectedPlanId
                    }
                    if (subscriptionManager != null && !busy && !premiumActive && selectedAvailable) {
                        premiumSubscriptionSelectedPlanId?.let(subscriptionManager::purchase)
                    }
                }
                layout.restoreButton -> {
                    val busy = state?.let { isSubscriptionOperationBusy(it.operation) } ?: true
                    if (subscriptionManager != null && !busy) {
                        subscriptionManager.restorePurchases()
                    }
                }
                layout.manageButton -> subscriptionManager?.openSubscriptionManagement()
            }
        }
        premiumScrollPointerStartY = null
        premiumScrollPointerActive = false
        premiumPointerDidScroll = false
    }

    private fun setVolume(bounds: UiBounds, x: Float, apply: (Float) -> Unit) {
        apply(((x - bounds.left) / bounds.width).coerceIn(0f, 1f))
    }

    private fun updateNotificationSettings(update: LocalNotificationSettings.() -> LocalNotificationSettings) {
        localNotificationGateway.updateSettings(localNotificationGateway.settings.update())
    }

    private fun drawNotificationSettings() {
        val current = localNotificationGateway.settings
        val masterRow = notificationSettingsRowBounds(0, ui.viewport.worldWidth, ui.viewport.worldHeight)
        val scheduleRow = notificationSettingsRowBounds(1, ui.viewport.worldWidth, ui.viewport.worldHeight)
        ui.drawSettingsFeatureRow(
            masterRow,
            "MASTER NOTIFICATIONS",
            UiSettingGlyph.NOTIFICATIONS,
            labelScale = 0.90f
        )
        drawAssetSwitch(current.enabled, notificationToggles[0])
        ui.registerAccessibleSwitch("MASTER NOTIFICATIONS", notificationToggles[0], current.enabled)
        ui.drawSettingsFeatureRow(
            scheduleRow,
            "12:00 PM / 7:00 PM LOCAL TIME",
            UiSettingGlyph.CLOCK,
            labelCenterXRatio = 0.61f,
            labelWidthRatio = 0.72f,
            labelScale = 0.84f
        )
        ui.registerAccessibleText(
            "Automatic daily reminders at 12:00 PM and 7:00 PM local time. No reminders while the game is open.",
            scheduleRow
        )
    }

    override fun render(delta: Float) {
        renderReferenceSettings(delta)
    }

    private fun renderReferenceSettings(delta: Float) {
        settingsAnimationElapsed = (settingsAnimationElapsed + animationDelta(delta)) % SETTINGS_LIGHT_CYCLE
        val pulse = 0.5f + 0.5f * sin(settingsAnimationElapsed * TWO_PI / SETTINGS_LIGHT_CYCLE)
        ui.begin(backdrop = UiBackdrop.CITY)
        if (infoPage == InfoPage.Subscription) {
            ui.drawDimOverlay(0.72f)
            drawPremiumSubscriptionPage(delta)
            ui.finishFrame(delta)
            return
        }
        ui.drawDimOverlay(0.10f + pulse * 0.04f)
        drawSettingsPanelSlices()
        if (infoPage == null) {
            val header = settingsHeaderBounds()
            ui.drawFittedSpriteExact(SETTINGS_HEADER_ASSET, header)
            headerPulseTint.a = 0.025f + pulse * 0.06f
            ui.drawTintedSprite(SETTINGS_HEADER_ASSET, header, headerPulseTint)
            val gearSize = header.height * 0.42f
            val gearCenterY = header.bottom + header.height * 0.76f
            ui.drawFittedSpriteExact(
                SETTINGS_ICON_GEAR_PATH,
                UiBounds(
                    header.left + (header.width - gearSize) / 2f,
                    gearCenterY - gearSize / 2f,
                    gearSize,
                    gearSize
                )
            )
            ui.drawFittedSpriteExact(SETTINGS_PREFERENCES_ASSET, settingsPreferencesBounds())
        } else {
            ui.drawText(
                when (infoPage) {
                    InfoPage.Notifications -> "NOTIFICATIONS"
                    else -> "AD-FREE PREMIUM"
                },
                ui.viewport.worldWidth / 2f,
                ui.viewport.worldHeight * 0.86f,
                GOLD,
                1.05f,
                ui.viewport.worldWidth * 0.7f
            )
        }
        ui.drawFittedSpriteExact(SETTINGS_BACK_ASSET, backButton, pressed = buttonPressed(backButton))
        val backIconSize = min(backButton.width * 0.64f, 36f)
        ui.drawFittedSpriteExact(
            SETTINGS_ICON_BACK_PATH,
            UiBounds(
                backButton.left + (backButton.width - backIconSize) / 2f,
                backButton.bottom + (backButton.height - backIconSize) / 2f,
                backIconSize,
                backIconSize
            )
        )
        if (infoPage != null) {
            if (infoPage == InfoPage.Notifications) {
                drawNotificationSettings()
                ui.registerAccessibleText(
                    "Manage automatic local reminders. Notifications never grant rewards.",
                    panel
                )
            }
            ui.registerAccessibleButton("Back to settings", backButton)
            ui.finishFrame(delta)
            return
        }

        val settings = audioManager.settings
        for (index in 0 until SETTINGS_ROW_COUNT) {
            val bounds = rowBounds(index)
            when (index) {
                0, 1, 2 -> {
                    ui.drawSprite(SETTINGS_ROW_ASSETS[index], bounds)
                    ui.drawSettingsRowLabel(
                        bounds,
                        when (index) {
                            0 -> "SOUND EFFECTS"
                            1 -> "MUSIC"
                            else -> "VIBRATION"
                        },
                        labelBaselineRatio = if (index < 2) 0.68f else 0.5f
                    )
                    when (index) {
                        0 -> ui.drawSettingsRowAssetIcon(bounds, SETTINGS_ICON_SOUND_PATH)
                        1 -> ui.drawSettingsRowAssetIcon(bounds, SETTINGS_ICON_MUSIC_PATH)
                        2 -> ui.drawSettingsRowIcon(bounds, UiSettingGlyph.VIBRATION)
                    }
                }
                3 -> ui.drawSettingsFeatureRow(
                    bounds,
                    "REDUCED MOTION",
                    UiSettingGlyph.MOTION
                )
                4 -> ui.drawSettingsFeatureRow(
                    bounds,
                    "PARTICLE EFFECTS",
                    UiSettingGlyph.PARTICLES
                )
                5 -> ui.drawSettingsFeatureRow(
                    bounds,
                    "AD-FREE PREMIUM",
                    UiSettingGlyph.PREMIUM,
                    showActionIndicator = true
                )
                6 -> ui.drawSettingsFeatureRow(
                    bounds,
                    "PRIVACY",
                    UiSettingGlyph.PRIVACY,
                    showActionIndicator = true
                )
                7 -> ui.drawSettingsFeatureRow(
                    bounds,
                    "NOTIFICATIONS",
                    UiSettingGlyph.NOTIFICATIONS,
                    showActionIndicator = true
                )
            }
        }
        drawAssetAudioControls(settings.sfxEnabled, sfxToggle, sfxVolumeSlider, settings.sfxVolume)
        drawAssetAudioControls(
            settings.musicEnabled,
            musicToggle,
            musicVolumeSlider,
            settings.musicVolume
        )
        drawAssetSwitch(uiSettings.settings.vibrationEnabled, vibrationToggle)
        drawAssetSwitch(uiSettings.settings.reducedMotionEnabled, reducedMotionToggle)
        drawAssetSwitch(uiSettings.settings.particleEffectsEnabled, particleEffectsToggle)
        ui.registerAccessibleButton("Back to Home", backButton)
        ui.registerAccessibleSwitch("Music", musicToggle, settings.musicEnabled)
        ui.registerAccessibleSwitch("Sound effects", sfxToggle, settings.sfxEnabled)
        ui.registerAccessibleSwitch(
            "Vibration",
            vibrationToggle,
            uiSettings.settings.vibrationEnabled
        )
        ui.registerAccessibleSwitch(
            "Reduced motion",
            reducedMotionToggle,
            uiSettings.settings.reducedMotionEnabled
        )
        ui.registerAccessibleSwitch(
            "Particle effects",
            particleEffectsToggle,
            uiSettings.settings.particleEffectsEnabled
        )
        ui.registerAccessibleSlider("Music volume", sliderTouchBounds(musicVolumeSlider), settings.musicVolume)
        ui.registerAccessibleSlider("Sound effects volume", sliderTouchBounds(sfxVolumeSlider), settings.sfxVolume)
        ui.registerAccessibleButton("Ad-Free Premium subscription", subscriptionEntry)
        ui.registerAccessibleButton("Privacy and policy information", privacyEntry)
        ui.registerAccessibleButton("Notification settings", notificationsEntry)
        ui.finishFrame(delta)
    }

    private fun drawSettingsPanelSlices() {
        val frame = panel
        val capHeight = frame.width * SETTINGS_PANEL_CAP_RATIO
        val footerHeight = frame.width * SETTINGS_PANEL_FOOTER_RATIO
        val middleHeight = (frame.height - capHeight - footerHeight).coerceAtLeast(1f)
        ui.drawSprite(
            SETTINGS_PANEL_FOOTER_ASSET,
            UiBounds(frame.left, frame.bottom, frame.width, footerHeight)
        )
        ui.drawSprite(
            SETTINGS_PANEL_MIDDLE_ASSET,
            UiBounds(frame.left, frame.bottom + footerHeight, frame.width, middleHeight)
        )
        ui.drawSprite(
            SETTINGS_PANEL_TOP_ASSET,
            UiBounds(frame.left, frame.top - capHeight, frame.width, capHeight)
        )
    }

    private fun settingsHeaderBounds(): UiBounds {
        val screenWidth = ui.viewport.worldWidth
        val screenHeight = ui.viewport.worldHeight
        val width = min(screenWidth * 0.61f, panel.width * 0.78f)
        val height = width / SETTINGS_HEADER_ASPECT
        return UiBounds(
            (screenWidth - width) / 2f,
            screenHeight * 0.92f - height / 2f,
            width,
            height
        )
    }

    private fun settingsPreferencesBounds(): UiBounds {
        val screenWidth = ui.viewport.worldWidth
        val screenHeight = ui.viewport.worldHeight
        val width = min(screenWidth * 0.76f, panel.width * 0.9f)
        val height = width / SETTINGS_PREFERENCES_ASPECT
        return UiBounds(
            (screenWidth - width) / 2f,
            screenHeight * 0.82f - height / 2f,
            width,
            height
        )
    }

    private fun drawAssetAudioControls(
        enabled: Boolean,
        toggle: UiBounds,
        volumeSlider: UiBounds,
        volume: Float
    ) {
        ui.drawSettingsSlider(
            volumeSlider,
            volume,
            pressed = activeSlider == volumeSlider,
            enabled = enabled
        )
        drawAssetSwitch(enabled, toggle)
    }

    private fun drawAssetSwitch(enabled: Boolean, toggle: UiBounds) {
        ui.drawFittedSpriteExact(
            if (enabled) SETTINGS_SWITCH_ON_ASSET else SETTINGS_SWITCH_OFF_ASSET,
            ui.configuredButtonBounds(toggle),
            pressed = buttonPressed(toggle)
        )
    }

    private fun drawPremiumSubscriptionPage(delta: Float) {
        premiumSubscriptionAnimationElapsed =
            (premiumSubscriptionAnimationElapsed + animationDelta(delta)) % SETTINGS_LIGHT_CYCLE
        val layout = currentPremiumSubscriptionLayout()
        premiumSubscriptionScrollOffset = layout.scrollOffset
        val state = subscriptionManager?.uiState
        syncPremiumSubscriptionSelection()
        val targets = setOf(
            layout.backButton,
            layout.closeButton,
            layout.monthlyPlan,
            layout.yearlyPlan,
            layout.subscribeButton,
            layout.restoreButton,
            layout.manageButton
        )
        PremiumSubscriptionRenderer.draw(
            ui = ui,
            layout = layout,
            state = state,
            selectedBasePlanId = premiumSubscriptionSelectedPlanId,
            managerAvailable = subscriptionManager != null,
            animationElapsed = premiumSubscriptionAnimationElapsed,
            pressedBounds = targets.filterTo(mutableSetOf()) { buttonPressed(it) }
        )
    }

    private companion object {
        const val SETTINGS_LIGHT_CYCLE = 7.5f
        const val TWO_PI = 6.2831855f
        const val SETTINGS_PANEL_CAP_RATIO = 160f / 440f
        const val SETTINGS_PANEL_FOOTER_RATIO = 130f / 440f
        const val SETTINGS_HEADER_ASPECT = 425f / 162f
        const val SETTINGS_PREFERENCES_ASPECT = 445f / 56f
        const val SETTINGS_PANEL_TOP_ASSET = "ui/settings/settings-screen-panel-top.png"
        const val SETTINGS_PANEL_MIDDLE_ASSET = "ui/settings/settings-screen-panel-middle.png"
        const val SETTINGS_PANEL_FOOTER_ASSET = "ui/settings/settings-screen-panel-footer.png"
        const val SETTINGS_HEADER_ASSET = "ui/settings/settings-screen-header.png"
        const val SETTINGS_BACK_ASSET = "ui/settings/settings-screen-back-button-clean.png"
        const val SETTINGS_PREFERENCES_ASSET = "ui/settings/settings-screen-preferences.png"
        const val SETTINGS_SWITCH_ON_ASSET = "ui/settings/settings-screen-switch-on.png"
        const val SETTINGS_SWITCH_OFF_ASSET = "ui/settings/settings-screen-switch-off.png"
        val SETTINGS_ROW_ASSETS = listOf(
            "ui/settings/settings-screen-sound-row.png",
            "ui/settings/settings-screen-music-row.png",
            "ui/settings/settings-screen-vibration-row.png"
        )
    }
}

internal const val SETTINGS_ROW_COUNT = 8
internal const val NOTIFICATION_SETTINGS_ROW_COUNT = 2
internal const val NOTIFICATION_SETTINGS_TOGGLE_COUNT = 1

internal fun settingsPanelBounds(width: Float, height: Float): UiBounds {
    require(width > 0f && height > 0f)

    val expandedLayout = height >= 700f
    val bottom = height * if (expandedLayout) 0.10f else 0.04f
    return UiBounds(width * 0.05f, bottom, width * 0.90f, height * 0.96f - bottom)
}

internal fun settingsRowBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0 until SETTINGS_ROW_COUNT)
    require(width > 0f && height > 0f)

    val panel = settingsPanelBounds(width, height)
    val expandedLayout = height >= 700f
    val maximumGap = if (expandedLayout) 3f else max(2f, min(3f, panel.height * 0.008f))
    val regular = max(
        if (expandedLayout) 48f else MIN_UI_TOUCH_TARGET,
        min(
            if (expandedLayout) 66f else 62f,
            panel.height * if (expandedLayout) 0.083f else 0.075f
        )
    )
    val audio = max(
        if (expandedLayout) 48f else MIN_UI_TOUCH_TARGET,
        min(
            if (expandedLayout) 68f else 66f,
            panel.height * if (expandedLayout) 0.092f else 0.08f
        )
    )
    val heights = listOf(audio, audio, regular, regular, regular, regular, regular, regular)
    val gap = min(
        maximumGap,
        (panel.height - heights.sum()).coerceAtLeast(0f) / (SETTINGS_ROW_COUNT - 1)
    )
    val contentHeight = heights.sum() + gap * (SETTINGS_ROW_COUNT - 1)
    val firstTop = max(
        height * if (expandedLayout) 0.804f else 0.81f,
        panel.bottom + contentHeight
    ).coerceAtMost(panel.top)
    val offset = (0 until index).fold(0f) { total, row -> total + heights[row] + gap }
    val bottom = (firstTop - offset - heights[index]).coerceAtLeast(panel.bottom)
    val top = (bottom + heights[index]).coerceAtMost(panel.top)
    return UiBounds(
        panel.left + 12f,
        bottom,
        panel.width - 24f,
        top - bottom
    )
}

internal fun notificationSettingsRowBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0 until NOTIFICATION_SETTINGS_ROW_COUNT)
    require(width > 0f && height > 0f)

    val firstRow = settingsRowBounds(0, width, height)
    val secondRow = settingsRowBounds(1, width, height)
    val rowHeight = settingsRowBounds(2, width, height).height
    val gap = (firstRow.bottom - secondRow.top).coerceAtLeast(0f)
    val top = firstRow.top - index * (rowHeight + gap)
    return UiBounds(firstRow.left, top - rowHeight, firstRow.width, rowHeight)
}

internal fun notificationSettingsToggleBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0 until NOTIFICATION_SETTINGS_TOGGLE_COUNT)
    val row = notificationSettingsRowBounds(index, width, height)
    val toggleWidth = row.width * 0.22f
    val toggleHeight = max(MIN_UI_TOUCH_TARGET, row.height * 0.68f)
    return UiBounds(
        row.left + row.width * 0.76f,
        row.bottom + (row.height - toggleHeight) / 2f,
        toggleWidth,
        toggleHeight
    )
}

internal fun settingsSubscriptionPanelBounds(width: Float, height: Float): UiBounds {
    require(width > 0f && height > 0f)
    val panelWidth = min(width * 0.88f, 460f)
    val panelHeight = min(height * 0.84f, 560f)
    return UiBounds(
        (width - panelWidth) / 2f,
        (height - panelHeight) / 2f,
        panelWidth,
        panelHeight
    )
}

internal fun settingsSubscriptionActionBounds(
    index: Int,
    width: Float,
    screenHeight: Float
): UiBounds {
    require(index in 0..3)
    val panel = settingsSubscriptionPanelBounds(width, screenHeight)
    val actionHeight = max(MIN_UI_TOUCH_TARGET, panel.height * 0.09f)
    val gap = max(5f, panel.height * 0.02f)
    val firstBottom = panel.bottom + panel.height * 0.68f - actionHeight
    return UiBounds(
        panel.left + panel.width * 0.08f,
        firstBottom - index * (actionHeight + gap),
        panel.width * 0.84f,
        actionHeight
    )
}

internal fun settingsToggleBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0..4)
    val row = settingsRowBounds(index, width, height)
    val toggleWidth = row.width * 0.22f
    val toggleHeight = max(MIN_UI_TOUCH_TARGET, row.height * 0.68f)
    val left = row.left + row.width * 0.76f
    return UiBounds(left, row.bottom + (row.height - toggleHeight) / 2f, toggleWidth, toggleHeight)
}

internal fun settingsAudioSliderBounds(index: Int, width: Float, height: Float): UiBounds {
    require(index in 0..1)
    val row = settingsRowBounds(index, width, height)
    return UiBounds(
        row.left + row.width * 0.23f,
        row.bottom + row.height * 0.32f,
        row.width * 0.52f,
        max(4f, row.height * 0.12f)
    )
}

internal data class AboutScreenLayout(
    val panel: UiBounds,
    val backButton: UiBounds,
    val gameIcon: UiBounds,
    val gameTitleRibbon: UiBounds,
    val gameNameY: Float,
    val taglineY: Float,
    val content: UiBounds,
    val footerDecoration: UiBounds,
    val scrollTrack: UiBounds,
    val textScale: Float,
    val lineHeight: Float,
    val scale: Float
)

internal fun aboutScreenLayout(width: Float, height: Float): AboutScreenLayout {
    require(width > 0f && height > 0f)
    val scale = min(width / 410f, height / 860f).coerceIn(0.7f, 1.3f)
    val backSize = max(MIN_UI_TOUCH_TARGET, min(52f * scale, width * 0.14f))
    val panelWidth = min(width * 0.94f, 620f)
    val panelBottom = height * 0.035f
    val panelTop = min(height * 0.91f, height - backSize - 12f * scale)
    val panel = UiBounds((width - panelWidth) / 2f, panelBottom, panelWidth, panelTop - panelBottom)
    val logoSize = min(min(width * 0.19f, height * 0.13f), 82f * scale)
        .coerceAtLeast(42f * scale)
    val gameIcon = UiBounds(width / 2f - logoSize / 2f, height * 0.86f, logoSize, logoSize)
    val titleWidth = min(panel.width * 0.84f, 382f * scale)
    val titleHeight = titleWidth * (48f / 382f)
    val titleRibbon = UiBounds(
        (width - titleWidth) / 2f,
        height * 0.765f,
        titleWidth,
        titleHeight
    )
    val taglineY = height * 0.715f
    val footerWidth = min(panel.width * 0.84f, 312f * scale)
    val footerHeight = footerWidth / (312f / 50f)
    val footerDecoration = UiBounds(
        (width - footerWidth) / 2f,
        panel.bottom + 6f * scale,
        footerWidth,
        footerHeight
    )
    val contentBottom = footerDecoration.top + max(14f * scale, height * 0.025f)
    val contentTop = min(
        panel.top - min(210f * scale, panel.height * 0.25f),
        taglineY - max(24f * scale, height * 0.035f)
    )
    val contentInset = min(28f * scale, panel.width * 0.075f)
    val scrollTrackWidth = max(3f, 4f * scale)
    val scrollTrack = UiBounds(
        panel.right - 19f * scale - scrollTrackWidth,
        contentBottom,
        scrollTrackWidth,
        (contentTop - contentBottom).coerceAtLeast(70f)
    )
    return AboutScreenLayout(
        panel = panel,
        backButton = UiBounds(
            width * 0.045f,
            height - backSize - 12f * scale,
            backSize,
            backSize
        ),
        gameIcon = gameIcon,
        gameTitleRibbon = titleRibbon,
        gameNameY = titleRibbon.bottom + titleRibbon.height * 0.23f,
        taglineY = taglineY,
        content = UiBounds(
            panel.left + contentInset,
            contentBottom,
            scrollTrack.left - 10f * scale - (panel.left + contentInset),
            (contentTop - contentBottom).coerceAtLeast(70f)
        ),
        footerDecoration = footerDecoration,
        scrollTrack = scrollTrack,
        textScale = 0.84f * scale.coerceIn(0.9f, 1.1f),
        lineHeight = max(16f, min(height * 0.026f, 25f)),
        scale = scale
    )
}

class AboutScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    uiSettings: UiSettingsRepository,
    private val actionHandler: AboutActionHandler,
    private val onBack: () -> Unit,
    private val supportEmail: String = "[DEVELOPER_SUPPORT_EMAIL]"
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var contentItems: List<AboutContentItem> = emptyList()
    private var contentLayoutKey: List<Float> = emptyList()
    private var scrollOffset = 0f
    private var gesturePointer = -1
    private var gestureStartY = 0f
    private var gestureStartScroll = 0f
    private var gestureMoved = false
    private var pressedAction: AboutContentAction? = null
    private var feedback: String? = null
    private var glowElapsed = 0f
    private val panelGlowTint = ABOUT_PANEL_GLOW.cpy()
    private val actionBounds = mutableMapOf<AboutContentAction, UiBounds>()

    private val layout: AboutScreenLayout
        get() = aboutScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            refreshContentItems()
            val point = ui.unproject(screenX, screenY)
            val current = layout
            return when {
                buttonContains(current.backButton, point.x, point.y) ->
                    pressButton(pointer, current.backButton, point.x, point.y)
                current.content.contains(point.x, point.y) -> {
                    gesturePointer = pointer
                    gestureStartY = point.y
                    gestureStartScroll = scrollOffset
                    gestureMoved = false
                    pressedAction = actionBounds.entries
                        .firstOrNull { (_, bounds) -> buttonContains(bounds, point.x, point.y) }
                        ?.key
                    true
                }
                else -> false
            }
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != gesturePointer || pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (kotlin.math.abs(point.y - gestureStartY) > SCROLL_START_THRESHOLD) {
                gestureMoved = true
            }
            if (gestureMoved) {
                scrollOffset = clampScroll(
                    gestureStartScroll + point.y - gestureStartY,
                    maximumScrollOffset()
                )
                pressedAction = null
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            val released = releaseButton(pointer, point.x, point.y)
            if (released != null) uiSettings.vibrateIfEnabled()
            when {
                released == current.backButton -> onBack()
                gesturePointer == pointer &&
                    !gestureMoved &&
                    pressedAction?.let { actionBounds[it]?.let { bounds ->
                        buttonContains(bounds, point.x, point.y)
                    } } == true -> {
                    uiSettings.vibrateIfEnabled()
                    activate(checkNotNull(pressedAction))
                }
            }
            gesturePointer = -1
            gestureMoved = false
            pressedAction = null
            return true
        }

        override fun scrolled(amountX: Float, amountY: Float): Boolean {
            refreshContentItems()
            scrollOffset = clampScroll(
                scrollOffset + amountY * layout.lineHeight * SCROLL_WHEEL_LINES,
                maximumScrollOffset()
            )
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    private fun activate(action: AboutContentAction) {
        feedback = null
        val externalAction = when (action) {
            AboutContentAction.CONTACT -> AboutAction.CONTACT
            AboutContentAction.RATE -> AboutAction.RATE
            AboutContentAction.SHARE -> AboutAction.SHARE
        }
        actionHandler.launch(externalAction) {
            val message = when (externalAction) {
                AboutAction.RATE -> "Google Play and browser are unavailable."
                AboutAction.SHARE -> "No app is available to share."
                AboutAction.CONTACT -> "No email app is available."
                AboutAction.GOOGLE_PRIVACY_POLICY -> "The link could not be opened."
            }
            Gdx.app.postRunnable { feedback = message }
        }
    }

    override fun render(delta: Float) {
        refreshContentItems()
        val screen = layout
        val maximumScroll = maximumScrollOffset()
        scrollOffset = clampScroll(scrollOffset, maximumScroll)
        actionBounds.clear()

        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawDimOverlay(0.06f)
        drawAboutPanel(screen, delta)
        drawAboutBackButtonBacking(screen)
        ui.drawFittedSpriteExact(ABOUT_BACK_ASSET, screen.backButton, pressed = buttonPressed(screen.backButton))
        val backIconSize = screen.backButton.width * 0.6f
        ui.drawFittedSpriteExact(
            SETTINGS_ICON_BACK_PATH,
            UiBounds(
                screen.backButton.left + (screen.backButton.width - backIconSize) / 2f,
                screen.backButton.bottom + (screen.backButton.height - backIconSize) / 2f,
                backIconSize,
                backIconSize
            )
        )
        drawAboutBranding(screen)

        ui.drawClipped(screen.content) {
            var top = screen.content.top - CONTENT_TOP_INSET * screen.scale + scrollOffset
            contentItems.forEach { item ->
                val bottom = top - item.height
                if (bottom < screen.content.top && top > screen.content.bottom) {
                    when (item.kind) {
                        AboutContentItemKind.HEADING ->
                            drawAboutSectionHeader(screen, item, bottom)
                        AboutContentItemKind.PARAGRAPH ->
                            drawAboutParagraph(screen, item, bottom)
                        AboutContentItemKind.ACTION -> {
                            val bounds = UiBounds(
                                screen.content.left,
                                bottom,
                                screen.content.width - SCROLLBAR_MARGIN * screen.scale,
                                item.height
                            )
                            val action = checkNotNull(item.action)
                            actionBounds[action] = bounds
                            drawAboutActionButton(screen, item, bounds, pressedAction == action)
                            ui.registerAccessibleButton(item.text, bounds)
                        }
                    }
                }
                top = bottom - item.gapAfter
            }
        }
        if (maximumScroll > 0f) drawScrollIndicator(screen, maximumScroll)
        drawAboutFooter(screen)
        feedback?.let {
            ui.drawText(
                it,
                screen.panel.left + screen.panel.width / 2f,
                screen.footerDecoration.top +
                    (screen.content.bottom - screen.footerDecoration.top) / 2f,
                ABOUT_GOLD,
                0.62f * screen.scale,
                screen.panel.width * 0.84f,
                (screen.content.bottom - screen.footerDecoration.top)
                    .coerceAtLeast(12f * screen.scale),
                bold = true
            )
        }
        ui.registerAccessibleButton("Back to previous screen", screen.backButton)
        ui.registerAccessibleText(accessibilityAboutText(), screen.content)
        ui.finishFrame(delta)
    }

    private fun drawAboutPanel(current: AboutScreenLayout, delta: Float) {
        val reducedMotion = uiSettings.isReducedMotionEnabled()
        if (!reducedMotion) {
            glowElapsed = (glowElapsed + delta.coerceIn(0f, 0.05f)) % PANEL_GLOW_PERIOD
        }
        panelGlowTint.a = if (reducedMotion) {
            PANEL_GLOW_MIN_ALPHA
        } else {
            PANEL_GLOW_MIN_ALPHA +
                PANEL_GLOW_PULSE_ALPHA *
                    (0.5f + 0.5f * sin(glowElapsed * PANEL_GLOW_TWO_PI / PANEL_GLOW_PERIOD))
        }
        val glowInset = 4f * current.scale
        val shadow = UiBounds(
            current.panel.left - glowInset,
            current.panel.bottom - glowInset,
            current.panel.width + glowInset * 2f,
            current.panel.height + glowInset * 2f
        )
        val radius = min(shadow.height * 0.045f, 34f * current.scale)
        ui.drawSolidRoundedRect(
            UiBounds(shadow.left, shadow.bottom - 4f * current.scale, shadow.width, shadow.height),
            ABOUT_PANEL_SHADOW,
            radius
        )
        ui.drawSolidRoundedRect(shadow, panelGlowTint, radius)
        ui.drawSprite(ABOUT_PANEL_ASSET, current.panel)
    }

    private fun drawAboutBranding(current: AboutScreenLayout) {
        val scale = current.scale
        val icon = current.gameIcon
        val laurelWidth = icon.width * 0.42f
        val laurelHeight = icon.height * 0.68f
        ui.drawFittedSpriteExact(
            ABOUT_LAUREL_LEFT_ASSET,
            UiBounds(icon.left - laurelWidth * 0.62f, icon.bottom - laurelHeight * 0.05f,
                laurelWidth, laurelHeight)
        )
        ui.drawFittedSpriteExact(
            ABOUT_LAUREL_RIGHT_ASSET,
            UiBounds(icon.right - laurelWidth * 0.38f, icon.bottom - laurelHeight * 0.05f,
                laurelWidth, laurelHeight)
        )
        val frameInset = 4f * scale
        val frame = UiBounds(
            icon.left - frameInset,
            icon.bottom - frameInset,
            icon.width + frameInset * 2f,
            icon.height + frameInset * 2f
        )
        ui.drawSolidRoundedRect(
            UiBounds(frame.left, frame.bottom - 3f * scale, frame.width, frame.height),
            ABOUT_LOGO_SHADOW,
            frame.height * 0.22f
        )
        ui.drawSolidRoundedRect(frame, ABOUT_GOLD, frame.height * 0.22f)
        ui.drawSolidRoundedRect(
            UiBounds(frame.left + 2f * scale, frame.bottom + 2f * scale,
                frame.width - 4f * scale, frame.height - 4f * scale),
            ABOUT_CYAN_GLOW,
            frame.height * 0.2f
        )
        ui.drawFittedSpriteExact(ABOUT_GAME_ICON_ASSET, icon)

        ui.drawFittedSpriteExact(ABOUT_GAME_TITLE_ASSET, current.gameTitleRibbon)
        ui.drawText(
            AboutScreenContent.TAGLINE,
            ui.viewport.worldWidth / 2f,
            current.taglineY,
            Color.WHITE,
            0.82f * scale,
            ui.viewport.worldWidth * 0.84f,
            26f * scale,
            bold = true,
            boldOffsetPixels = 0.45f
        )
        ui.drawSolidRoundedRect(
            UiBounds(
                ui.viewport.worldWidth * 0.24f,
                current.taglineY - 12f * scale,
                ui.viewport.worldWidth * 0.52f,
                max(1.2f, 1.6f * scale)
            ),
            ABOUT_CYAN_GLOW,
            scale
        )
    }

    private fun drawAboutFooter(current: AboutScreenLayout) {
        ui.drawSolidRoundedRect(
            UiBounds(
                current.panel.left + current.panel.width * 0.12f,
                current.footerDecoration.top + current.scale * 3f,
                current.panel.width * 0.76f,
                max(1.5f, current.scale * 2f)
            ),
            ABOUT_CYAN_GLOW,
            current.scale
        )
        ui.drawFittedSpriteExact(ABOUT_FOOTER_ASSET, current.footerDecoration)
    }

    private fun drawAboutBackButtonBacking(current: AboutScreenLayout) {
        val bounds = current.backButton
        val scale = current.scale
        val radius = bounds.width * 0.25f
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left - 3f * scale,
                bounds.bottom - 3f * scale,
                bounds.width + 6f * scale,
                bounds.height + 6f * scale
            ),
            ABOUT_BUTTON_GLOW,
            radius
        )
        ui.drawSolidRoundedRect(bounds, ABOUT_HEADER_BORDER, radius)
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left + 2f * scale,
                bounds.bottom + 2f * scale,
                bounds.width - 4f * scale,
                bounds.height - 4f * scale
            ),
            ABOUT_HEADER_FACE,
            radius - 2f * scale
        )
    }

    private fun drawAboutSectionHeader(
        current: AboutScreenLayout,
        item: AboutContentItem,
        bottom: Float
    ) {
        val scale = current.scale
        val bounds = UiBounds(
            current.content.left,
            bottom,
            current.content.width - SCROLLBAR_MARGIN * scale,
            item.height
        )
        val radius = min(bounds.height * 0.22f, 10f * scale)
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left - 2f * scale,
                bounds.bottom - 2f * scale,
                bounds.width + 4f * scale,
                bounds.height + 4f * scale
            ),
            ABOUT_BUTTON_GLOW,
            radius + 2f * scale
        )
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left, bounds.bottom - 2f * scale, bounds.width, bounds.height),
            ABOUT_HEADER_SHADOW,
            radius
        )
        ui.drawSolidRoundedRect(bounds, ABOUT_HEADER_BORDER, radius)
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + 2f * scale, bounds.bottom + 2f * scale,
                bounds.width - 4f * scale, bounds.height - 4f * scale),
            ABOUT_HEADER_FACE,
            max(1f, radius - 2f * scale)
        )
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + bounds.width * 0.1f, bounds.top - bounds.height * 0.17f,
                bounds.width * 0.8f, max(1f, bounds.height * 0.06f)),
            ABOUT_HEADER_HIGHLIGHT,
            bounds.height * 0.03f
        )
        val iconContainerSize = min(bounds.height * 0.84f, 38f * scale)
        val iconSize = (24f * scale).coerceIn(20f, 26f)
        val iconContainer = UiBounds(
            bounds.left + 5f * scale,
            bounds.bottom + (bounds.height - iconContainerSize) / 2f,
            iconContainerSize,
            iconContainerSize
        )
        ui.drawSolidRoundedRect(iconContainer, ABOUT_ICON_BORDER, iconContainerSize / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(iconContainer.left + 2f * scale, iconContainer.bottom + 2f * scale,
                iconContainer.width - 4f * scale, iconContainer.height - 4f * scale),
            ABOUT_ICON_FACE,
            iconContainerSize / 2f
        )
        ui.drawFittedSpriteExact(
            aboutSectionIconPath(item.text),
            UiBounds(
                iconContainer.left + (iconContainerSize - iconSize) / 2f,
                iconContainer.bottom + (iconContainerSize - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        val textLeft = iconContainer.right + 8f * scale
        val textWidth = bounds.right - textLeft - 8f * scale
        ui.drawTextCenteredInBounds(
            item.text,
            UiBounds(
                textLeft,
                bounds.bottom + bounds.height * 0.15f,
                textWidth,
                bounds.height * 0.7f
            ),
            color = ABOUT_GOLD,
            fontScale = 0.96f * scale,
            maxWidth = textWidth,
            maxHeight = bounds.height * 0.7f,
            bold = true,
            leftAligned = true,
        )
    }

    private fun drawAboutParagraph(current: AboutScreenLayout, item: AboutContentItem, bottom: Float) {
        val scale = current.scale
        val leftInset = if (item.isBullet) 29f * scale else 8f * scale
        val left = current.content.left + leftInset
        val width = current.content.right - SCROLLBAR_MARGIN * scale - left
        if (item.showBulletMarker) {
            val markerSize = (18f * scale).coerceIn(16f, 22f)
            ui.drawTintedSprite(
                ABOUT_CHECKMARK_ASSET,
                UiBounds(
                    current.content.left + 5f * scale,
                    bottom + (item.height - markerSize) / 2f,
                    markerSize,
                    markerSize
                ),
                ABOUT_CHECK_TINT
            )
        }
        ui.drawTextCenteredInBounds(
            item.text,
            UiBounds(left, bottom, width, item.height),
            color = ABOUT_TEXT,
            fontScale = current.textScale,
            maxWidth = width,
            maxHeight = item.height,
            leftAligned = true
        )
    }

    private fun drawAboutActionButton(
        current: AboutScreenLayout,
        item: AboutContentItem,
        bounds: UiBounds,
        pressed: Boolean
    ) {
        val inset = 2f * current.scale
        val buttonBounds = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        when (checkNotNull(item.action)) {
            AboutContentAction.CONTACT ->
                ui.drawFittedSpriteExact(ABOUT_CONTACT_ACTION_ASSET, buttonBounds, pressed)
            AboutContentAction.RATE ->
                ui.drawFittedSpriteExact(ABOUT_RATE_ACTION_ASSET, buttonBounds, pressed)
            AboutContentAction.SHARE ->
                ui.drawFittedSpriteExact(ABOUT_SHARE_ACTION_ASSET, buttonBounds, pressed)
        }
    }

    private fun aboutSectionIconPath(heading: String): String = when (heading) {
        "About the Game" -> SETTINGS_ICON_ABOUT_PATH
        "Key Features" -> ABOUT_STAR_ASSET
        else -> ABOUT_CHECKMARK_ASSET
    }

    private fun refreshContentItems() {
        val current = layout
        val key = listOf(
            current.content.width,
            current.lineHeight,
            current.textScale * uiSettings.settings.uiScale
        )
        if (key == contentLayoutKey) return
        contentLayoutKey = key
        contentItems = buildAboutContentItems(
            AboutScreenContent.sections(supportEmail),
            current.content.width - SCROLLBAR_MARGIN * current.scale,
            current.textScale * uiSettings.settings.uiScale,
            current.lineHeight
        )
        scrollOffset = clampScroll(scrollOffset, maximumScrollOffset())
    }

    private fun maximumScrollOffset(): Float {
        val totalContentHeight = contentItems.sumOf { (it.height + it.gapAfter).toDouble() }.toFloat()
        return (
            totalContentHeight + CONTENT_TOP_INSET * layout.scale - layout.content.height
        ).coerceAtLeast(0f)
    }

    private fun drawScrollIndicator(current: AboutScreenLayout, maximumScroll: Float) {
        val track = current.scrollTrack
        val thumbHeight = (track.height * track.height /
            (maximumScroll + track.height + CONTENT_TOP_INSET * current.scale))
            .coerceIn(26f, track.height)
        val travel = track.height - thumbHeight
        val thumbBottom = track.top - thumbHeight -
            travel * (scrollOffset / maximumScroll).coerceIn(0f, 1f)
        ui.drawSolidRoundedRect(track, ABOUT_SCROLL_TRACK, track.width)
        ui.drawSolidRoundedRect(
            UiBounds(track.left, thumbBottom, track.width, thumbHeight),
            ABOUT_SCROLL_THUMB,
            track.width
        )
    }

    private fun accessibilityAboutText(): String = buildString {
        append("${AboutScreenContent.GAME_NAME}. ${AboutScreenContent.TAGLINE}. ")
        AboutScreenContent.sections(supportEmail).forEach { section ->
            append(section.heading)
            if (section.heading.isNotEmpty()) append(". ")
            section.paragraphs.forEach { paragraph ->
                append(paragraph)
                append(' ')
            }
            section.actions.forEach { action ->
                append(action.label)
                append(". ")
            }
        }
    }

    private fun clampScroll(value: Float, maximum: Float): Float =
        value.coerceIn(0f, maximum)

    private companion object {
        const val CONTENT_TOP_INSET = 12f
        const val SCROLL_START_THRESHOLD = 8f
        const val SCROLL_WHEEL_LINES = 3f
        const val SCROLLBAR_MARGIN = 10f
        const val PANEL_GLOW_PERIOD = 4.8f
        const val PANEL_GLOW_MIN_ALPHA = 0.045f
        const val PANEL_GLOW_PULSE_ALPHA = 0.025f
        const val PANEL_GLOW_TWO_PI = 6.2831855f
        const val ABOUT_BACK_ASSET = "ui/settings/settings-screen-back-button-clean.png"
        const val ABOUT_PANEL_ASSET = "ui/about/about-panel.png"
        const val ABOUT_FOOTER_ASSET = "ui/about/about-footer-decoration.png"
        const val ABOUT_LAUREL_LEFT_ASSET = "ui/about/about-laurel-left.png"
        const val ABOUT_LAUREL_RIGHT_ASSET = "ui/about/about-laurel-right.png"
        const val ABOUT_GAME_TITLE_ASSET = "ui/about/about-game-title.png"
        const val ABOUT_GAME_ICON_ASSET = "ui/brand/game-icon.png"
        const val ABOUT_CONTACT_ACTION_ASSET = "ui/about/about-contact-button.png"
        const val ABOUT_RATE_ACTION_ASSET = "ui/about/about-rate-button.png"
        const val ABOUT_SHARE_ACTION_ASSET = "ui/about/about-share-button.png"
        const val ABOUT_STAR_ASSET = "ui/icons/star-gold.png"
        const val ABOUT_CHECKMARK_ASSET = "ui/startup/checkmark.png"
        val ABOUT_GOLD = Color.valueOf("FFD34D")
        val ABOUT_TEXT = Color.valueOf("F4F7FF")
        val ABOUT_SCROLL_TRACK = Color.valueOf("1468A8")
        val ABOUT_SCROLL_THUMB = Color.valueOf("FFD34D")
        val ABOUT_PANEL_SHADOW = Color(0.005f, 0.025f, 0.08f, 0.82f)
        val ABOUT_PANEL_GLOW = Color(0.02f, 0.72f, 1f, PANEL_GLOW_MIN_ALPHA)
        val ABOUT_CYAN_GLOW = Color(0.05f, 0.78f, 1f, 0.88f)
        val ABOUT_BUTTON_GLOW = Color(0.05f, 0.78f, 1f, 0.18f)
        val ABOUT_LOGO_SHADOW = Color(0.005f, 0.03f, 0.1f, 0.8f)
        val ABOUT_HEADER_SHADOW = Color(0.005f, 0.025f, 0.08f, 0.68f)
        val ABOUT_HEADER_BORDER = Color.valueOf("1CAEFF")
        val ABOUT_HEADER_FACE = Color.valueOf("063C78")
        val ABOUT_HEADER_HIGHLIGHT = Color(0.62f, 0.9f, 1f, 0.22f)
        val ABOUT_ICON_BORDER = Color.valueOf("4CCFFF")
        val ABOUT_ICON_FACE = Color.valueOf("0B3972")
        val ABOUT_CHECK_TINT = Color.valueOf("FFD34D")
    }
}
