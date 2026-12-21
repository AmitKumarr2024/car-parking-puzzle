package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.ads.UnavailableDailyRewardAdsGateway
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.data.LevelPack
import com.traffic.escape.compat.data.LevelPackCatalog
import com.traffic.escape.compat.data.LevelPackProgress
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.CoinPurchase
import com.traffic.escape.compat.data.CoinCompletionReward
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.AchievementUnlock
import com.traffic.escape.compat.data.LiveEventView
import com.traffic.escape.compat.data.LiveEventStatus
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.displayedDifficultyCategory
import com.traffic.escape.compat.settings.NoReducedMotionPreference
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiAboutActionGlyph
import com.traffic.escape.compat.ui.UiButtonStyle
import com.traffic.escape.compat.ui.UiButtonSymbol
import com.traffic.escape.compat.ui.LevelCardState
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.UiButtonPressState
import com.traffic.escape.compat.ui.UiHomeButtonStyle
import com.traffic.escape.compat.ui.UiHomeGlyph
import com.traffic.escape.compat.ui.UiSettingGlyph
import com.traffic.escape.compat.ui.VictoryScreenLayout
import com.traffic.escape.compat.ui.VICTORY_STATS_ROW_INSET_RATIO
import com.traffic.escape.compat.ui.VICTORY_STAR_GAP_RATIO
import com.traffic.escape.compat.ui.victoryCelebrationMessage
import com.traffic.escape.compat.ui.victoryEntranceProgress
import com.traffic.escape.compat.ui.formatVictoryTime
import com.traffic.escape.compat.ui.victoryHeroFloatingBounds
import com.traffic.escape.compat.ui.victoryStatsRowCenter
import com.traffic.escape.compat.ui.victoryStatsRowHeight
import com.traffic.escape.compat.ui.victoryScreenLayout
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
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

    protected fun pressButton(pointer: Int, bounds: UiBounds, x: Float, y: Float): Boolean {
        val configuredBounds = ui.configuredButtonBounds(bounds)
        if (!buttonPressState.press(pointer, configuredBounds, x, y)) return false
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
    val liveEvents: UiBounds,
    val liveEventsCalendar: UiBounds,
    val liveEventsLabel: UiBounds,
    val liveEventsNotification: UiBounds,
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
    val availableHudWidth = (width - horizontalSafeInset * 2f - hudGap * 2f)
        .coerceAtLeast(MIN_UI_TOUCH_TARGET * 3f)
    val walletWidth = availableHudWidth * 0.40f
    val liveEventsWidth = availableHudWidth * 0.29f
    val awardsWidth = availableHudWidth - walletWidth - liveEventsWidth
    val walletHeight = max(MIN_UI_TOUCH_TARGET, min(min(width * 0.12f, height * 0.05f), 90f))
    val walletBottom = height - topSafeInset - walletHeight
    val walletBalance = UiBounds(horizontalSafeInset, walletBottom, walletWidth, walletHeight)
    val liveEvents = UiBounds(walletBalance.right + hudGap, walletBottom, liveEventsWidth, walletHeight)
    val awards = UiBounds(liveEvents.right + hudGap, walletBottom, awardsWidth, walletHeight)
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
    val calendarSize = min(liveEvents.height * 0.58f, liveEvents.width * 0.29f)
    val liveEventsCalendar = UiBounds(
        liveEvents.left + liveEvents.width * 0.08f,
        liveEvents.bottom + (liveEvents.height - calendarSize) / 2f,
        calendarSize,
        calendarSize
    )
    val eventNotificationSize = min(walletHeight * 0.25f, 26f)
    val liveEventsLabelLeft = liveEventsCalendar.right + liveEvents.width * 0.05f
    val liveEventsLabelRight = liveEvents.right -
        max(liveEvents.width * 0.05f, eventNotificationSize * 1.1f + liveEvents.width * 0.02f)
    val liveEventsLabel = UiBounds(
        liveEventsLabelLeft,
        liveEvents.bottom,
        (liveEventsLabelRight - liveEventsLabelLeft).coerceAtLeast(1f),
        liveEvents.height
    )
    val liveEventsNotification = UiBounds(
        liveEvents.right - eventNotificationSize * 0.78f,
        liveEvents.bottom + liveEvents.height * 0.82f,
        eventNotificationSize,
        eventNotificationSize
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
        liveEvents = liveEvents,
        liveEventsCalendar = liveEventsCalendar,
        liveEventsLabel = liveEventsLabel,
        liveEventsNotification = liveEventsNotification,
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

internal fun homeEventNotificationVisible(events: Iterable<LiveEventView>): Boolean =
    events.any {
        it.status == LiveEventStatus.ACTIVE ||
            (it.status == LiveEventStatus.COMPLETED && it.canClaimReward)
    }

private const val HOME_EVENT_STATUS_REFRESH_SECONDS = 1f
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
    private val onAwards: () -> Unit = {},
    private val onLiveEvents: () -> Unit = {},
    private val liveEventViews: () -> Iterable<LiveEventView> = { emptyList() }
) : UiGameScreen(textures, environmentTextures, carTextures, uiSettings) {
    private var layout = homeScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)
    private val coinBalanceFormatter = NumberFormat.getIntegerInstance(Locale.US)
    private var eventStatusRefreshElapsed = HOME_EVENT_STATUS_REFRESH_SECONDS
    private var showLiveEventNotification = false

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
                layout.liveEvents,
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
                layout.liveEvents -> onLiveEvents()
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
        eventStatusRefreshElapsed += delta
        if (eventStatusRefreshElapsed >= HOME_EVENT_STATUS_REFRESH_SECONDS) {
            showLiveEventNotification = homeEventNotificationVisible(liveEventViews())
            eventStatusRefreshElapsed = 0f
        }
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
            layout.liveEvents,
            ScreenUi.HOME_HUD_EVENTS_BUTTON_PATH,
            buttonPressed(layout.liveEvents)
        )
        ui.drawFittedSpriteExact("ui/home-hud/calendar-icon.png", layout.liveEventsCalendar)
        ui.drawHomeHudText(
            "EVENTS",
            layout.liveEventsLabel,
            fontScaleFactor = 0.96f,
            baselineRatio = HOME_HUD_TEXT_BASELINE_RATIO,
            italic = true
        )
        if (showLiveEventNotification) ui.drawHomeHudNotification(layout.liveEventsNotification)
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
        ui.registerAccessibleButton(
            if (showLiveEventNotification) "Live Events, event or reward available" else "Live Events",
            layout.liveEvents
        )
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
        val selectedId = recommendedId ?: progress.currentLevelId()
        return levels.firstOrNull { it.id == selectedId && progress.isLevelUnlocked(it.id, levelIds) }
            ?: levels.lastOrNull { progress.isLevelUnlocked(it.id, levelIds) }
    }

    override fun render(delta: Float) {
        ui.begin(backdrop = UiBackdrop.CITY)
        val (width, height) = screenSize()
        animationElapsed = (animationElapsed + animationDelta(delta)) % 5.4f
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
        packStatuses.forEachIndexed { index, status ->
            drawPackTab(
                packTabBounds[index],
                status,
                selected = index == selectedPackIndex,
                glowAlpha = glowAlpha
            )
        }
        repeat(levelsOnPage) { slot ->
            val bounds = cardBounds(slot)
            val index = levelSelectionPageStart(currentPage) + slot
            val level = packLevels.getOrNull(index) ?: return@repeat
            val recommended = level.id == progress.recommendedLevelId(levelIds)
            val current = recommended || level.id == progress.currentLevelId()
            val cardState = when {
                current -> LevelCardState.CURRENT
                progress.stars(level.id) > 0 -> LevelCardState.COMPLETED
                else -> LevelCardState.UNLOCKED
            }
            val pulse = if (recommended) {
                1f + 0.025f * sin(animationElapsed * 6.2831855f / 2.4f)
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
                LevelPackCatalog.levelNumber(level.id) ?: return@repeat,
                progress.stars(level.id),
                cardState,
                glowAlpha,
                pressed = buttonPressed(bounds),
                recommended = recommended,
                difficultyLabel = displayedDifficultyCategory(level)
                    .takeUnless { it == DifficultyCategory.UNKNOWN }?.name
            )
            val levelNumber = LevelPackCatalog.levelNumber(level.id) ?: return@repeat
            val completedStars = progress.stars(level.id)
            val unlocked = progress.isLevelUnlocked(level.id, levelIds)
            ui.registerAccessibleButton(
                "Level $levelNumber, $completedStars stars${if (unlocked) "" else ", locked"}",
                bounds,
                enabled = unlocked
            )
        }
        if (!selectedPackStatus.unlocked) {
            drawLockedPackPreview(selectedPackStatus, glowAlpha)
        }
        val promptPulse = 1f + 0.045f * sin(animationElapsed * 4.65f)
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
        val recommendedNumber = levelForRecommendedPlay()?.id?.let(LevelPackCatalog::levelNumber)
        ui.registerAccessibleButton(
            recommendedNumber?.let { "Play recommended level $it" } ?: "Play selected level",
            promptBounds,
            enabled = recommendedNumber != null
        )
        if (pageCount > 1) {
            ui.drawFittedSpriteExact(
                LEVEL_SELECT_PREVIOUS,
                previousPageButton,
                pressed = buttonPressed(previousPageButton)
            )
            val paginationY = panelBounds.bottom + panelBounds.height * 0.07f
            ui.drawPageDots(
                width * 0.39f,
                paginationY,
                pageCount,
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
                enabled = currentPage < pageCount - 1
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
            val pageEnd = min((currentPage + 1) * LEVELS_PER_PAGE, packLevels.size)
            val pageTotalLabel = packLevels.size.toString()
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
        selectedLevel?.let(::drawSelectedLevelOverlay)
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
        val numberY = overlay.header.bottom + overlay.header.height * 0.49f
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
        ui.drawFittedSpriteExact(LEVEL_SELECT_SELECTED_CLOSE, overlay.closeButton)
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
        ui.drawFittedSpriteExact(tile, bounds, pressed = buttonPressed(bounds))
        if (selected) {
            ui.drawTintedSprite(tile, bounds, Color(1f, 0.83f, 0.32f, glowAlpha * 0.48f))
        }
        val pack = status.pack
        val centerX = bounds.left + bounds.width / 2f
        val titleY = bounds.bottom + bounds.height * 0.69f
        ui.drawText(
            "PACK",
            centerX - bounds.width * 0.16f,
            titleY,
            Color.WHITE,
            0.76f,
            bounds.width * 0.52f,
            bounds.height * 0.38f
        )
        ui.drawText(
            pack.number.toString(),
            centerX + bounds.width * 0.24f,
            titleY,
            Color.WHITE,
            0.94f,
            bounds.width * 0.22f,
            bounds.height * 0.44f,
            bold = true,
            boldOffsetPixels = 2.2f
        )
        val progressLabel = "${status.completedCount} / ${status.progressTotal}"
        ui.drawText(
            progressLabel,
            centerX - if (status.unlocked) 0f else bounds.width * 0.055f,
            bounds.bottom + bounds.height * 0.3f,
            Color.WHITE,
            0.9f,
            bounds.width * if (status.unlocked) 0.82f else 0.67f,
            bounds.height * 0.42f,
            bold = true,
            boldOffsetPixels = 2.2f
        )
        if (!status.unlocked) {
            val lockSize = min(bounds.width * 0.18f, bounds.height * 0.34f)
            ui.drawFittedSpriteExact(
                "ui/level-select/lock-tight.png",
                UiBounds(
                    bounds.right - lockSize - bounds.width * 0.045f,
                    bounds.bottom + (bounds.height - lockSize) / 2f,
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
        const val LEVEL_SELECT_SELECTED_CLOSE = "ui/level-select/selected-level-close.png"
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
    val tabHeight = min(height * 0.055f, panel.height * 0.15f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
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
internal const val LEVEL_SELECTION_GRID_WIDTH_RATIO = 0.83f
internal const val LEVEL_SELECTION_GRID_TOP_RATIO = 0.83f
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
    val buttons: List<UiBounds>,
    val boosterButton: UiBounds,
    val walletBalance: UiBounds
)

internal data class PauseBoosterMenuLayout(
    val clearPath: UiBounds,
    val slowMotion: UiBounds,
    val back: UiBounds
) {
    val buttons: List<UiBounds>
        get() = listOf(clearPath, slowMotion, back)
}

internal fun pauseScreenLayout(width: Float, height: Float): PauseScreenLayout {
    require(width > 0f && height > 0f)

    val tallPortrait = height / width >= 1.8f
    val panelWidth = min(width * 0.86f, height * 0.42f)
    val naturalPanelHeight = panelWidth / PAUSE_PANEL_ASPECT_RATIO
    val panelHeightRatio = if (tallPortrait) PAUSE_TALL_PANEL_HEIGHT_RATIO else PAUSE_PANEL_HEIGHT_RATIO
    val panelHeight = min(height * 0.80f, max(naturalPanelHeight, height * panelHeightRatio))
    val panelTop = height * 0.80f
    val panel = UiBounds(
        (width - panelWidth) / 2f,
        panelTop - panelHeight,
        panelWidth,
        panelHeight
    )
    val headerWidth = min(width * 0.76f, panel.width * 0.94f)
    val headerHeight = headerWidth / PAUSE_HEADER_ASPECT_RATIO
    val header = UiBounds(
        (width - headerWidth) / 2f,
        panel.top + headerHeight * 0.46f - headerHeight / 2f,
        headerWidth,
        headerHeight
    )
    val buttonWidth = panelWidth * 0.84f
    val buttonHeight = max(
        MIN_UI_TOUCH_TARGET,
        min(height * 0.083f, buttonWidth / PAUSE_BUTTON_ASPECT_RATIO)
    )
    val buttonStep = max(
        buttonHeight + height * 0.015f,
        height * if (tallPortrait) PAUSE_TALL_BUTTON_STEP_RATIO else PAUSE_BUTTON_STEP_RATIO
    )
    val firstButtonCenterY = height * if (tallPortrait) PAUSE_TALL_FIRST_BUTTON_CENTER_RATIO
    else PAUSE_FIRST_BUTTON_CENTER_RATIO
    val buttons = (0..3).map { index ->
        val centerY = firstButtonCenterY - index * buttonStep
        UiBounds(
            (width - buttonWidth) / 2f,
            centerY - buttonHeight / 2f,
            buttonWidth,
            buttonHeight
        )
    }
    val boosterCenterY = firstButtonCenterY - buttons.size * buttonStep
    val boosterButton = UiBounds(
        (width - buttonWidth) / 2f,
        boosterCenterY - buttonHeight / 2f,
        buttonWidth,
        buttonHeight
    )
    val walletHeight = max(28f, min(44f, height * if (tallPortrait) 0.045f else 0.055f))
    val walletWidth = min(min(panel.width * 0.60f, 300f), walletHeight * PAUSE_BUTTON_ASPECT_RATIO)
    val walletBottom = if (tallPortrait) {
        max(
            panel.bottom + panel.height * PAUSE_FOOTER_CAR_CLEARANCE_RATIO,
            boosterButton.bottom - walletHeight - max(8f, height * PAUSE_WALLET_BUTTON_GAP_RATIO)
        )
    } else {
        panel.bottom + max(6f, height * 0.02f)
    }
    val walletBalance = UiBounds(
        (width - walletWidth) / 2f,
        walletBottom,
        walletWidth,
        walletHeight
    )
    return PauseScreenLayout(panel, header, buttons, boosterButton, walletBalance)
}

internal fun pauseBoosterMenuLayout(width: Float, height: Float): PauseBoosterMenuLayout {
    require(width > 0f && height > 0f)
    val pause = pauseScreenLayout(width, height)
    val tallPortrait = height / width >= 1.8f
    val buttonHeight = max(MIN_UI_TOUCH_TARGET, min(56f, height * 0.075f))
    val buttonWidth = pause.panel.width * 0.78f
    fun button(centerY: Float) = UiBounds(
        (width - buttonWidth) / 2f,
        centerY - buttonHeight / 2f,
        buttonWidth,
        buttonHeight
    )
    return PauseBoosterMenuLayout(
        clearPath = button(height * if (tallPortrait) 0.57f else 0.52f),
        slowMotion = button(height * if (tallPortrait) 0.48f else 0.42f),
        back = button(height * if (tallPortrait) 0.39f else 0.28f)
    )
}

private const val PAUSE_PANEL_ASPECT_RATIO = 500f / 640f
private const val PAUSE_HEADER_ASPECT_RATIO = 475f / 250f
private const val PAUSE_BUTTON_ASPECT_RATIO = 475f / 100f
private const val PAUSE_PANEL_HEIGHT_RATIO = 0.72f
private const val PAUSE_TALL_PANEL_HEIGHT_RATIO = 0.66f
private const val PAUSE_FIRST_BUTTON_CENTER_RATIO = 0.72f
private const val PAUSE_TALL_FIRST_BUTTON_CENTER_RATIO = 0.72f
private const val PAUSE_BUTTON_STEP_RATIO = 0.105f
private const val PAUSE_TALL_BUTTON_STEP_RATIO = 0.085f
private const val PAUSE_FOOTER_CAR_CLEARANCE_RATIO = 0.20f
private const val PAUSE_WALLET_BUTTON_GAP_RATIO = 0.008f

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
    private val boosterInventory: com.traffic.escape.compat.data.BoosterInventory,
    private val coinWallet: CoinWalletRepository,
    private val onResume: () -> Unit,
    private val onRestart: () -> Unit,
    private val onSettings: () -> Unit,
    private val onHome: () -> Unit,
    private val onClearPath: () -> Unit,
    private val onSlowMotion: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var pauseLightElapsed = 0f
    private var showingBoosters = false
    private var boosterMessage: String? = null

    private val layout: PauseScreenLayout
        get() {
            val (width, height) = screenSize()
            return pauseScreenLayout(width, height)
        }

    private val boosterLayout: PauseBoosterMenuLayout
        get() {
            val (width, height) = screenSize()
            return pauseBoosterMenuLayout(width, height)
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
            if (showingBoosters) {
                when (released) {
                    boosterLayout.clearPath -> {
                        onClearPath()
                    }
                    boosterLayout.slowMotion -> {
                        onSlowMotion()
                    }
                    boosterLayout.back -> {
                        showingBoosters = false
                        boosterMessage = null
                    }
                }
            } else {
                when (released) {
                    currentLayout.buttons[0] -> onResume()
                    currentLayout.buttons[1] -> onRestart()
                    currentLayout.buttons[2] -> onSettings()
                    currentLayout.buttons[3] -> onHome()
                    currentLayout.boosterButton -> {
                        showingBoosters = true
                        boosterMessage = null
                    }
                }
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (showingBoosters && (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE)) {
                showingBoosters = false
                boosterMessage = null
                return true
            }
            return backKey(keycode, onResume)
        }
    }

    private fun activeButtons(): List<UiBounds> =
        if (showingBoosters) boosterLayout.buttons else layout.buttons + layout.boosterButton

    override fun render(delta: Float) {
        pauseLightElapsed = (pauseLightElapsed + animationDelta(delta)) % PAUSE_LIGHT_CYCLE_SECONDS
        val lightPulse =
            (sin(pauseLightElapsed * Math.PI.toFloat() * 2f / PAUSE_LIGHT_CYCLE_SECONDS).toFloat() + 1f) / 2f
        ui.begin(backdrop = UiBackdrop.SPLASH)
        ui.drawDimOverlay(PAUSE_DIM_BASE_ALPHA + lightPulse * PAUSE_DIM_PULSE_ALPHA)
        val currentLayout = layout
        ui.drawSprite(PAUSE_PANEL_PATH, currentLayout.panel)
        ui.drawFittedSpriteExact(PAUSE_HEADER_PATH, currentLayout.header)
        drawCoinBalance(
            ui,
            currentLayout.walletBalance,
            coinWallet.balance.toString(),
            pressed = false,
            backgroundPath = PAUSE_COIN_BUTTON_PATH
        )

        if (showingBoosters) {
            val actions = boosterLayout
            val tallPortrait = ui.viewport.worldHeight / ui.viewport.worldWidth >= 1.8f
            ui.drawText(
                "STARTERS FIRST",
                ui.viewport.worldWidth / 2f,
                if (tallPortrait) {
                    ui.viewport.worldHeight * 0.68f
                } else {
                    currentLayout.panel.top - currentLayout.panel.height * 0.27f
                },
                fontScale = 1.05f,
                maxWidth = currentLayout.panel.width * 0.82f,
                bold = true
            )
            ui.drawModernButton(
                actions.clearPath,
                "CLEAR PATH x${boosterInventory.clearPath} / " +
                    "${coinWallet.cost(CoinPurchase.CLEAR_PATH)} COINS",
                pressed = buttonPressed(actions.clearPath),
                enabled = true
            )
            ui.drawModernButton(
                actions.slowMotion,
                "SLOW MOTION x${boosterInventory.slowMotion} / " +
                    "${coinWallet.cost(CoinPurchase.SLOW_MOTION)} COINS",
                pressed = buttonPressed(actions.slowMotion),
                enabled = true
            )
            ui.drawModernButton(
                actions.back,
                "BACK",
                pressed = buttonPressed(actions.back)
            )
            boosterMessage?.let { message ->
                ui.drawText(
                    message,
                    ui.viewport.worldWidth / 2f,
                    max(12f, currentLayout.panel.bottom - 20f),
                    maxWidth = currentLayout.panel.width * 0.82f,
                    bold = true
                )
            }
            ui.registerAccessibleButton(
                "Clear path booster, ${boosterInventory.clearPath} remaining",
                actions.clearPath
            )
            ui.registerAccessibleButton(
                "Slow motion booster, ${boosterInventory.slowMotion} remaining",
                actions.slowMotion
            )
            ui.registerAccessibleButton("Back to pause menu", actions.back)
        } else {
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
            ui.drawPauseBoosterButton(
                currentLayout.boosterButton,
                pressed = buttonPressed(currentLayout.boosterButton)
            )
            ui.registerAccessibleButton("Resume game", currentLayout.buttons[0])
            ui.registerAccessibleButton("Restart level", currentLayout.buttons[1])
            ui.registerAccessibleButton("Settings", currentLayout.buttons[2])
            ui.registerAccessibleButton("Return to Home", currentLayout.buttons[3])
            ui.registerAccessibleButton("Open boosters", currentLayout.boosterButton)
        }
        ui.finishFrame(delta)
    }

    private companion object {
        const val PAUSE_PANEL_PATH = "ui/pause/pause-panel.png"
        const val PAUSE_HEADER_PATH = "ui/pause/pause-header.png"
        const val PAUSE_BACK_BUTTON_PATH = "ui/about/about-back-button.png"
        const val PAUSE_RESUME_BUTTON_PATH = "ui/pause/pause-resume-button.png"
        const val PAUSE_RESTART_BUTTON_PATH = "ui/pause/pause-restart-button.png"
        const val PAUSE_SETTINGS_BUTTON_PATH = "ui/pause/pause-settings-button.png"
        const val PAUSE_HOME_BUTTON_PATH = "ui/pause/pause-home-button.png"
        const val PAUSE_COIN_BUTTON_PATH = "ui/pause/pause-coin-button.png"
        const val PAUSE_LIGHT_CYCLE_SECONDS = 12f
        const val PAUSE_DIM_BASE_ALPHA = 0.16f
        const val PAUSE_DIM_PULSE_ALPHA = 0.045f
    }
}

private const val COIN_ICON_PATH = "ui/icons/coin-icon.png"
private val COIN_BALANCE_TEXT_SHADOW = Color(0.01f, 0.03f, 0.06f, 0.65f)

class VictoryScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val completion: LevelCompletionStats,
    private val stars: Int,
    private val bestMoves: Int,
    previousBestMoves: Int,
    private val nextAvailable: Boolean,
    private val onReplay: () -> Unit,
    private val onNext: () -> Unit,
    private val onLevels: () -> Unit,
    uiSettings: UiSettingsRepository,
    private val ads: DailyRewardAdsGateway,
    private val coinWallet: CoinWalletRepository,
    private val completionId: String,
    effectTextures: Map<String, Texture> = emptyMap(),
    private val coinReward: CoinCompletionReward = CoinCompletionReward(false, 0, 0, false),
    private val achievementUnlocks: List<AchievementUnlock> = emptyList(),
    private val reducedMotionPreference: ReducedMotionPreference = NoReducedMotionPreference
) : UiGameScreen(
    textures,
    environmentTextures,
    uiSettings = uiSettings,
    effectTextures = effectTextures
) {
    private var elapsed = 0f
    private val victoryLabelTint = Color.WHITE.cpy()
    private val victoryValueTint = VICTORY_GOLD.cpy()
    private val celebrationMessage = victoryCelebrationMessage(stars, completion.moves, previousBestMoves)
    private val hasCoinChoice = coinReward.totalCoins > 0 && !coinReward.duplicate
    private var coinChoiceResolved = !hasCoinChoice
    private var coinAdPending = false
    private var coinAdBonus = 0
    private var coinChoiceFeedback: String? = null
    private var coinChoiceStatusMessage: String? = null
    private val layout: VictoryScreenLayout
        get() = victoryScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)
    private val buttons: List<UiBounds>
        get() = layout.buttons

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            if (shouldShowCoinChoice()) {
                if (!coinAdPending && buttonContains(current.keepCoins, point.x, point.y)) {
                    pressButton(pointer, current.keepCoins, point.x, point.y)
                } else if (
                    !coinAdPending &&
                    ads.availability() == RewardedAdAvailability.READY &&
                    buttonContains(current.watchAd, point.x, point.y)
                ) {
                    pressButton(pointer, current.watchAd, point.x, point.y)
                }
            }
            if (!coinAdPending) {
                buttons.forEachIndexed { index, bounds ->
                    if ((index != 0 || nextAvailable) && buttonContains(bounds, point.x, point.y)) {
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
                current.keepCoins -> keepStandardCoins()
                current.watchAd -> requestTripleCoinReward()
                buttons[0] -> if (!coinAdPending && nextAvailable) onNext()
                buttons[1] -> if (!coinAdPending) onReplay()
                buttons[2] -> if (!coinAdPending) onLevels()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onLevels)
    }

    override fun render(delta: Float) {
        elapsed += delta.coerceAtLeast(0f)
        val reducedMotion = reducedMotionPreference.isReducedMotionEnabled() ||
            uiSettings.isReducedMotionEnabled()
        ui.begin(backdrop = UiBackdrop.VICTORY)
        val current = layout
        ui.drawVictoryHeroGlow(
            current.hero.left + current.hero.width / 2f,
            current.hero.bottom + current.hero.height / 2f,
            current.hero.height * 0.58f
        )
        if (!reducedMotion) ui.updateAndDrawVictoryConfetti(delta)
        val trophyProgress = victoryEntranceProgress(elapsed, 0.35f, 0.5f, reducedMotion)
        ui.drawVictorySprite(
            ScreenUi.VICTORY_HERO_PATH,
            victoryHeroFloatingBounds(current.hero, elapsed, reducedMotion),
            trophyProgress
        )
        drawVictoryStars(ui, current, stars, elapsed, reducedMotion)
        val titleProgress = victoryEntranceProgress(elapsed, 0.55f, 0.5f, reducedMotion)
        ui.drawVictoryBanner(current.titlePlate, "LEVEL COMPLETE!", titleProgress)
        val rows = listOf(
            VictoryStat("MOVES", completion.moves.toString(), ScreenUi.VICTORY_MOVES_ICON_PATH),
            VictoryStat("BEST MOVES", bestMoves.toString(), ScreenUi.VICTORY_BEST_MOVES_ICON_PATH),
            VictoryStat("TIME", formatVictoryTime(completion.elapsedTimeMillis), ScreenUi.VICTORY_CLOCK_ICON_PATH),
            VictoryStat("CARS CLEARED", completion.carsCleared.toString(), ScreenUi.VICTORY_CAR_ICON_PATH)
        )
        val panelProgress = victoryEntranceProgress(elapsed, 0.8f, 0.55f, reducedMotion)
        ui.drawVictoryResultsPanel(current.statistics, rows.size, panelProgress)
        if (shouldShowCoinChoice()) {
            val availability = ads.availability()
            val watchLabel = when {
                coinAdPending -> "WAITING"
                availability == RewardedAdAvailability.READY -> "WATCH AD x3"
                availability == RewardedAdAvailability.LOADING -> "LOADING"
                availability == RewardedAdAvailability.UNAVAILABLE -> "UNAVAILABLE"
                else -> "ADS OFF"
            }
            ui.drawVictoryCoinChoicePanel(
                current.rewardChoice,
                coinReward.totalCoins,
                coinChoiceStatus(availability),
                panelProgress
            )
            ui.drawVictoryActionButton(
                current.keepCoins,
                "TAKE COINS",
                COIN_ICON_PATH,
                buttonPressed(current.keepCoins),
                panelProgress,
                enabled = !coinAdPending
            )
            ui.drawVictoryActionButton(
                current.watchAd,
                watchLabel,
                ScreenUi.VICTORY_PLAY_ICON_PATH,
                buttonPressed(current.watchAd),
                panelProgress,
                enabled = !coinAdPending && availability == RewardedAdAvailability.READY
            )
        } else {
            ui.drawVictoryCoinReward(
                current.reward,
                Math.addExact(coinReward.totalCoins, coinAdBonus),
                panelProgress
            )
        }
        val rowInset = current.statistics.height * VICTORY_STATS_ROW_INSET_RATIO
        val rowHeight = victoryStatsRowHeight(current.statistics.height, rows.size)
        rows.forEachIndexed { index, stat ->
            val rowCenter = victoryStatsRowCenter(
                current.statistics.top,
                current.statistics.height,
                rows.size,
                index
            )
            val baseline = rowCenter - rowHeight * 0.1f
            val iconBounds = UiBounds(
                current.statistics.left + current.statistics.width * 0.055f,
                rowCenter - rowHeight * 0.46f,
                rowHeight * 1.1f,
                rowHeight * 0.92f
            )
            ui.drawFittedSprite(stat.iconPath, iconBounds)
            victoryLabelTint.set(Color.WHITE)
            victoryLabelTint.a = panelProgress
            victoryValueTint.set(VICTORY_GOLD)
            victoryValueTint.a = panelProgress
            ui.drawText(
                stat.label,
                current.statistics.left + current.statistics.width * 0.485f,
                baseline,
                victoryLabelTint,
                1.4f,
                current.statistics.width * 0.49f,
                rowHeight * 0.82f,
                bold = true,
                leftAligned = true,
                boldOffsetPixels = 1.6f
            )
            ui.drawText(
                stat.value,
                current.statistics.left + current.statistics.width * 0.82f,
                baseline,
                victoryValueTint,
                1.58f,
                current.statistics.width * 0.16f,
                rowHeight * 0.82f,
                bold = true,
                rightAligned = true,
                boldOffsetPixels = 1.6f
            )
        }
        val actionsProgress = victoryEntranceProgress(elapsed, 1.05f, 0.45f, reducedMotion)
        ui.drawVictoryPrimaryButton(
            buttons[0],
            if (nextAvailable) "NEXT LEVEL" else "ALL LEVELS COMPLETE",
            enabled = nextAvailable && !coinAdPending,
            pressed = buttonPressed(buttons[0]),
            attention = if (nextAvailable && !reducedMotion && !coinAdPending) {
                (sin(elapsed * 2.6f) + 1f) * 0.5f
            } else {
                0f
            },
            alpha = actionsProgress
        )
        ui.drawVictoryActionButton(
            buttons[1],
            "REPLAY",
            ScreenUi.VICTORY_REPLAY_ICON_PATH,
            buttonPressed(buttons[1]),
            actionsProgress,
            enabled = !coinAdPending
        )
        ui.drawVictoryActionButton(
            buttons[2],
            "LEVELS",
            ScreenUi.VICTORY_LEVELS_ICON_PATH,
            buttonPressed(buttons[2]),
            actionsProgress,
            enabled = !coinAdPending
        )
        if (shouldShowCoinChoice()) {
            val availability = ads.availability()
            ui.registerAccessibleButton(
                "Take ${coinReward.totalCoins} coins",
                current.keepCoins,
                enabled = !coinAdPending
            )
            ui.registerAccessibleButton(
                "Watch an optional ad for triple coins",
                current.watchAd,
                enabled = !coinAdPending && availability == RewardedAdAvailability.READY
            )
        }
        ui.registerAccessibleButton(
            if (nextAvailable) "Next level" else "All levels complete",
            buttons[0],
            enabled = nextAvailable && !coinAdPending
        )
        ui.registerAccessibleButton("Replay level", buttons[1], enabled = !coinAdPending)
        ui.registerAccessibleButton("Return to levels", buttons[2], enabled = !coinAdPending)
        if (!reducedMotion) ui.drawVictoryCannons()
        val messageProgress = victoryEntranceProgress(elapsed, 1.5f, 0.5f, reducedMotion)
        ui.drawVictoryResultsPanel(current.message, rowCount = 0, alpha = messageProgress)
        ui.drawVictoryMessage(
            current.message,
            coinChoiceFeedback
                ?: if (achievementUnlocks.isNotEmpty()) "ACHIEVEMENT UNLOCKED!" else celebrationMessage.headline,
            achievementMessage(),
            messageProgress
        )
        ui.finishFrame(delta, reducedMotion)
    }

    override fun hide() {
        ui.resetVictoryConfetti()
        super.hide()
    }

    private fun achievementMessage(): String {
        if (achievementUnlocks.isEmpty()) return celebrationMessage.detail
        val names = achievementUnlocks.joinToString(" + ") { it.achievement.title }
        val achievementCoins = achievementUnlocks.sumOf { it.coinsAwarded }
        return "$names${if (achievementCoins > 0) "  +$achievementCoins ACHIEVEMENT COINS" else ""}"
    }

    private fun shouldShowCoinChoice(): Boolean = hasCoinChoice && !coinChoiceResolved

    private fun coinChoiceStatus(availability: RewardedAdAvailability): String {
        coinChoiceStatusMessage?.let { return it }
        return when {
            coinAdPending -> "WAITING FOR REWARDED AD"
            availability == RewardedAdAvailability.READY -> "OPTIONAL AD FOR 3X TOTAL"
            availability == RewardedAdAvailability.LOADING -> "LOADING AD; BASE COINS ARE YOURS"
            availability == RewardedAdAvailability.UNAVAILABLE -> "AD UNAVAILABLE; BASE COINS ARE YOURS"
            else -> "ADS OFF; BASE COINS ARE YOURS"
        }
    }

    private fun keepStandardCoins() {
        if (!shouldShowCoinChoice() || coinAdPending) return
        coinChoiceResolved = true
        coinChoiceFeedback = "BASE COINS KEPT"
        coinChoiceStatusMessage = null
    }

    private fun requestTripleCoinReward() {
        if (!shouldShowCoinChoice() || coinAdPending) return
        val availability = ads.availability()
        if (availability != RewardedAdAvailability.READY) {
            coinChoiceStatusMessage = when (availability) {
                RewardedAdAvailability.LOADING -> "AD STILL LOADING; BASE COINS ARE YOURS"
                RewardedAdAvailability.UNAVAILABLE -> "AD UNAVAILABLE; BASE COINS ARE YOURS"
                RewardedAdAvailability.DISABLED -> "ADS OFF; BASE COINS ARE YOURS"
                RewardedAdAvailability.READY -> return
            }
            return
        }

        coinAdPending = true
        coinChoiceStatusMessage = null
        ads.showDailyReward { result ->
            Gdx.app.postRunnable { handleTripleCoinAdResult(result) }
        }
    }

    private fun handleTripleCoinAdResult(result: RewardedAdResult) {
        if (!coinAdPending) return
        coinAdPending = false
        when (result) {
            RewardedAdResult.REWARDED -> {
                val bonusCoins = Math.multiplyExact(coinReward.totalCoins, 2)
                val bonus = coinWallet.awardRewardedAdBonus(bonusCoins, "$completionId-x3")
                coinChoiceResolved = true
                if (bonus.awarded) {
                    coinAdBonus = bonusCoins
                    coinChoiceFeedback = "3X COINS AWARDED"
                    playAudioCue(AudioCue.COIN_REWARD)
                } else {
                    coinChoiceFeedback = "3X BONUS ALREADY CLAIMED"
                }
                coinChoiceStatusMessage = null
            }
            RewardedAdResult.CLOSED_WITHOUT_REWARD ->
                coinChoiceStatusMessage = "AD CLOSED; BASE COINS ARE YOURS"
            RewardedAdResult.UNAVAILABLE ->
                coinChoiceStatusMessage = "AD UNAVAILABLE; BASE COINS ARE YOURS"
            RewardedAdResult.FAILED ->
                coinChoiceStatusMessage = "AD FAILED; BASE COINS ARE YOURS"
        }
    }

    private data class VictoryStat(val label: String, val value: String, val iconPath: String)

    private fun drawVictoryStars(
        ui: ScreenUi,
        layout: VictoryScreenLayout,
        earned: Int,
        elapsed: Float,
        reducedMotion: Boolean
    ) {
        val slotWidth = min(layout.stars.height, layout.stars.width / (3f + 2f * VICTORY_STAR_GAP_RATIO))
        val gap = slotWidth * VICTORY_STAR_GAP_RATIO
        val total = slotWidth * 3f + gap * 2f
        val starElapsed = if (reducedMotion) 0f else elapsed
        repeat(3) { index ->
            val bounds = UiBounds(
                layout.stars.left + (layout.stars.width - total) / 2f + index * (slotWidth + gap),
                layout.stars.bottom,
                slotWidth,
                slotWidth
            )
            ui.drawVictoryStarSlot(
                bounds,
                index < earned,
                victoryEntranceProgress(elapsed, index * 0.13f, 0.45f, reducedMotion),
                starElapsed,
                index,
                reducedMotion
            )
        }
    }

    companion object {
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
    private val onAbout: () -> Unit = {},
    private val ads: DailyRewardAdsGateway = UnavailableDailyRewardAdsGateway
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private enum class InfoPage {
        Privacy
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
    private val privacyAboutButtons: List<UiBounds>
        get() = listOf(rowBounds(5), rowBounds(6))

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
            when {
                buttonContains(backButton, point.x, point.y) ->
                    pressButton(pointer, backButton, point.x, point.y)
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
                privacyAboutButtons.any { buttonContains(it, point.x, point.y) } -> {
                    val bounds = privacyAboutButtons.first { buttonContains(it, point.x, point.y) }
                    pressButton(pointer, bounds, point.x, point.y)
                }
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
                released == privacyAboutButtons[0] -> {
                    if (ads.privacyOptionsRequired()) {
                        ads.showPrivacyOptions {}
                    } else {
                        infoPage = InfoPage.Privacy
                    }
                }
                released == privacyAboutButtons[1] -> onAbout()
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode) {
            if (infoPage == null) onBack() else infoPage = null
        }
    }

    private fun setVolume(bounds: UiBounds, x: Float, apply: (Float) -> Unit) {
        apply(((x - bounds.left) / bounds.width).coerceIn(0f, 1f))
    }

    override fun render(delta: Float) {
        renderReferenceSettings(delta)
    }

    private fun renderReferenceSettings(delta: Float) {
        settingsAnimationElapsed = (settingsAnimationElapsed + animationDelta(delta)) % SETTINGS_LIGHT_CYCLE
        val pulse = 0.5f + 0.5f * sin(settingsAnimationElapsed * TWO_PI / SETTINGS_LIGHT_CYCLE)
        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawDimOverlay(0.10f + pulse * 0.04f)
        drawSettingsPanelSlices()
        if (infoPage == null) {
            ui.drawFittedSpriteExact(SETTINGS_HEADER_ASSET, settingsHeaderBounds())
            headerPulseTint.a = 0.025f + pulse * 0.06f
            ui.drawTintedSprite(SETTINGS_HEADER_ASSET, settingsHeaderBounds(), headerPulseTint)
            ui.drawFittedSpriteExact(SETTINGS_PREFERENCES_ASSET, settingsPreferencesBounds())
        } else {
            ui.drawText(
                "PRIVACY",
                ui.viewport.worldWidth / 2f,
                ui.viewport.worldHeight * 0.86f,
                GOLD,
                1.05f,
                ui.viewport.worldWidth * 0.7f
            )
        }
        ui.drawFittedSpriteExact(SETTINGS_BACK_ASSET, backButton, pressed = buttonPressed(backButton))
        if (infoPage != null) {
            drawInfoPage(infoPage!!, panel)
            ui.registerAccessibleButton("Close privacy details", backButton)
            ui.registerAccessibleText(
                "Progress and preferences are stored locally on this device. " +
                    "The game does not request account sign-in or network access.",
                panel
            )
            ui.finishFrame(delta)
            return
        }

        val settings = audioManager.settings
        for (index in 0 until SETTINGS_ROW_COUNT) {
            val bounds = rowBounds(index)
            when (index) {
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
                else -> ui.drawSprite(
                    SETTINGS_ROW_ASSETS[if (index <= 2) index else index - 2],
                    bounds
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
        ui.registerAccessibleButton("Privacy options", privacyAboutButtons[0])
        ui.registerAccessibleButton("About the game", privacyAboutButtons[1])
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
        ui.drawSettingsSlider(volumeSlider, volume, pressed = activeSlider == volumeSlider)
        drawAssetSwitch(enabled, toggle)
    }

    private fun drawAssetSwitch(enabled: Boolean, toggle: UiBounds) {
        ui.drawFittedSpriteExact(
            if (enabled) SETTINGS_SWITCH_ON_ASSET else SETTINGS_SWITCH_OFF_ASSET,
            ui.configuredButtonBounds(toggle),
            pressed = buttonPressed(toggle)
        )
    }

    private fun drawInfoPage(page: InfoPage, contentPanel: UiBounds) {
        val centerX = contentPanel.left + contentPanel.width / 2f
        val maxWidth = contentPanel.width * 0.84f
        val lines = when (page) {
            InfoPage.Privacy -> listOf(
                "Progress and preferences are stored",
                "locally on this device.",
                "This game does not request account sign-in",
                "or network access."
            )
        }
        val firstY = contentPanel.bottom + contentPanel.height * 0.69f
        lines.forEachIndexed { index, line ->
            ui.drawText(
                line,
                centerX,
                firstY - index * contentPanel.height * 0.12f,
                if (index == 0) GOLD else WHITE,
                if (index == 0) 0.9f else 0.78f,
                maxWidth
            )
        }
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
        const val SETTINGS_BACK_ASSET = "ui/settings/settings-screen-back-button.png"
        const val SETTINGS_PREFERENCES_ASSET = "ui/settings/settings-screen-preferences.png"
        const val SETTINGS_SWITCH_ON_ASSET = "ui/settings/settings-screen-switch-on.png"
        const val SETTINGS_SWITCH_OFF_ASSET = "ui/settings/settings-screen-switch-off.png"
        val SETTINGS_ROW_ASSETS = listOf(
            "ui/settings/settings-screen-sound-row.png",
            "ui/settings/settings-screen-music-row.png",
            "ui/settings/settings-screen-vibration-row.png",
            "ui/settings/settings-screen-privacy-row.png",
            "ui/settings/settings-screen-about-row.png"
        )
    }
}

internal const val SETTINGS_ROW_COUNT = 7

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
    val gap = if (expandedLayout) {
        15.5f
    } else {
        max(4f, min(16f, panel.height * 0.02f))
    }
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
    val heights = listOf(audio, audio, regular, regular, regular, regular, regular)
    val contentHeight = heights.sum() + gap * (SETTINGS_ROW_COUNT - 1)
    val firstTop = max(height * if (expandedLayout) 0.80f else 0.81f, panel.bottom + contentHeight)
    val offset = (0 until index).fold(0f) { total, row -> total + heights[row] + gap }
    return UiBounds(
        panel.left + 12f,
        firstTop - offset - heights[index],
        panel.width - 24f,
        heights[index]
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
    val header: UiBounds,
    val backButton: UiBounds,
    val checkers: List<UiBounds>,
    val gameIcon: UiBounds,
    val gameTitle: UiBounds,
    val laurels: List<UiBounds>,
    val versionTag: UiBounds,
    val poweredBy: UiBounds,
    val dividers: List<UiBounds>,
    val descriptionPanel: UiBounds,
    val descriptionText: UiBounds,
    val actions: List<UiBounds>,
    val footer: UiBounds
)

internal fun aboutScreenLayout(width: Float, height: Float): AboutScreenLayout {
    require(width > 0f && height > 0f)

    fun centered(boxWidth: Float, boxHeight: Float, centerX: Float, centerY: Float) =
        UiBounds(centerX - boxWidth / 2f, centerY - boxHeight / 2f, boxWidth, boxHeight)

    fun descriptionText(description: UiBounds): UiBounds {
        val textWidth = min(description.width * 0.9f, description.height * (336f / 66f) * 0.9f)
        val textHeight = textWidth / (336f / 66f)
        return centered(
            textWidth,
            textHeight,
            description.left + description.width / 2f,
            description.bottom + description.height / 2f
        )
    }

    val panel = UiBounds(width * 0.07f, height * 0.035f, width * 0.86f, height * 0.92f)
    val headerWidth = min(width * 0.46f, panel.width * 0.55f)
    val headerHeight = headerWidth / (205f / 84f)
    val iconSize = min(width * 0.38f, height * 0.18f)
    val titleWidth = panel.width * 0.72f
    val titleHeight = titleWidth / (382f / 48f)
    val title = centered(titleWidth, titleHeight, width / 2f, height * 0.66f)
    val laurelWidth = min(panel.width * 0.06f, height * 0.05f)
    val laurelGap = width * 0.012f
    val versionWidth = min(width * 0.30f, panel.width * 0.38f)
    val poweredWidth = panel.width * 0.68f
    val poweredHeight = min(height * 0.045f, panel.height * 0.06f)
    val descriptionWidth = panel.width * 0.88f
    val descriptionHeight = min(height * 0.16f, panel.height * 0.18f)
    val description = UiBounds(
        (width - descriptionWidth) / 2f,
        height * 0.43f - descriptionHeight / 2f,
        descriptionWidth,
        descriptionHeight
    )
    val actionWidth = panel.width * 0.84f
    val actionHeight = max(MIN_UI_TOUCH_TARGET, min(height * 0.065f, panel.height * 0.085f))
    val actionGap = max(8f, min(height * 0.015f, panel.height * 0.025f))
    val actionBottom = height * 0.06f
    val footerWidth = min(panel.width * 0.64f, width * 0.64f)
    val backSize = min(width * 0.115f, 54f).coerceAtLeast(MIN_UI_TOUCH_TARGET)
    val checkerWidth = min(width * 0.20f, panel.width * 0.30f)
    val poweredBy = centered(poweredWidth, poweredHeight, width / 2f, height * 0.55f)
    return AboutScreenLayout(
        panel = panel,
        header = centered(headerWidth, headerHeight, width / 2f, height * 0.92f),
        backButton = UiBounds(
            width * 0.045f,
            height - backSize - 12f,
            backSize,
            backSize
        ),
        checkers = listOf(
            centered(
                checkerWidth,
                checkerWidth / (88f / 29f),
                panel.left + panel.width * 0.11f,
                height * 0.90f
            ),
            centered(
                checkerWidth,
                checkerWidth / (88f / 29f),
                panel.right - panel.width * 0.11f,
                height * 0.90f
            )
        ),
        gameIcon = centered(iconSize, iconSize, width / 2f, height * 0.78f),
        gameTitle = title,
        laurels = listOf(
            centered(laurelWidth, laurelWidth, title.left - laurelWidth / 2f - laurelGap, height * 0.67f),
            centered(laurelWidth, laurelWidth, title.right + laurelWidth / 2f + laurelGap, height * 0.67f)
        ),
        versionTag = centered(versionWidth, versionWidth / (115f / 40f), width / 2f, height * 0.605f),
        poweredBy = poweredBy,
        dividers = listOf(
            centered(
                min(width * 0.10f, panel.width * 0.12f),
                min(width * 0.10f, panel.width * 0.12f) / (77f / 18f),
                panel.left + panel.width * 0.06f,
                poweredBy.bottom + poweredBy.height / 2f
            ),
            centered(
                min(width * 0.10f, panel.width * 0.12f),
                min(width * 0.10f, panel.width * 0.12f) / (77f / 18f),
                panel.right - panel.width * 0.06f,
                poweredBy.bottom + poweredBy.height / 2f
            )
        ),
        descriptionPanel = description,
        descriptionText = descriptionText(description),
        actions = (0..2).map { index ->
            val rowFromBottom = 2 - index
            UiBounds(
                panel.left + panel.width * 0.08f,
                actionBottom + rowFromBottom * (actionHeight + actionGap),
                actionWidth,
                actionHeight
            )
        },
        footer = centered(
            footerWidth,
            footerWidth / (312f / 50f),
            width / 2f,
            height * 0.03f
        )
    )
}

class AboutScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    uiSettings: UiSettingsRepository,
    private val actionHandler: AboutActionHandler,
    private val onBack: () -> Unit,
    private val versionName: String = "1.0.0",
    private val developerCredit: String = "dailyseeto.com"
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var feedback: String? = null
    private var animationElapsed = 0f
    private val headerPulseTint = Color.WHITE.cpy()

    private val layout: AboutScreenLayout
        get() = aboutScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    private val panel: UiBounds
        get() = layout.panel

    private val backButton: UiBounds
        get() = layout.backButton

    private val actionButtons: List<UiBounds>
        get() = layout.actions

    private val actionDefinitions = listOf(
        Triple(AboutAction.RATE, "RATE US", UiAboutActionGlyph.RATING),
        Triple(AboutAction.SHARE, "SHARE GAME", UiAboutActionGlyph.SHARE),
        Triple(AboutAction.CONTACT, "CONTACT US", UiAboutActionGlyph.CONTACT)
    )

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            (listOf(backButton) + actionButtons)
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
            when {
                released == backButton -> onBack()
                released != null && released in actionButtons -> launchAction(actionButtons.indexOf(released))
            }
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    private fun launchAction(index: Int) {
        val (action) = actionDefinitions[index]
        feedback = null
        actionHandler.launch(action) {
            val message = when (action) {
                AboutAction.RATE -> "Google Play and browser are unavailable."
                AboutAction.SHARE -> "No app is available to share."
                AboutAction.CONTACT -> "Contact method is unavailable."
            }
            Gdx.app.postRunnable { feedback = message }
        }
    }

    override fun render(delta: Float) {
        animationElapsed = (animationElapsed + animationDelta(delta)) % ABOUT_LIGHT_CYCLE
        val pulse = 0.5f + 0.5f * sin(animationElapsed * ABOUT_TWO_PI / ABOUT_LIGHT_CYCLE)
        val screen = layout
        ui.begin(backdrop = UiBackdrop.CITY)
        check(ui.drawCoverSpriteIfLoaded(ABOUT_BACKGROUND_ASSET)) {
            "Missing About screen background."
        }
        ui.drawDimOverlay(0.025f + pulse * 0.025f)
        ui.drawSprite(ABOUT_PANEL_ASSET, screen.panel)
        screen.checkers.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(CHECKER_ASSETS[index], bounds)
        }
        ui.drawFittedSpriteExact(ABOUT_HEADER_ASSET, screen.header)
        headerPulseTint.a = 0.025f + pulse * 0.065f
        ui.drawTintedSprite(ABOUT_HEADER_ASSET, screen.header, headerPulseTint)
        ui.drawFittedSpriteExact(ABOUT_BACK_ASSET, screen.backButton, pressed = buttonPressed(backButton))
        ui.drawSprite(ABOUT_GAME_ICON_ASSET, screen.gameIcon)
        ui.drawFittedSpriteExact(ABOUT_GAME_TITLE_ASSET, screen.gameTitle)
        screen.laurels.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(LAUREL_ASSETS[index], bounds)
        }
        ui.drawPillButton(
            screen.versionTag,
            "v${versionName.trim().removePrefix("v")}",
            UiButtonStyle.BLUE,
            glossy = true
        )
        ui.drawText(
            "Powered by ${developerCredit.trim()}",
            screen.poweredBy.left + screen.poweredBy.width / 2f,
            screen.poweredBy.bottom + screen.poweredBy.height * 0.30f,
            Color.WHITE,
            0.78f,
            screen.poweredBy.width,
            screen.poweredBy.height * 0.88f
        )
        ui.registerAccessibleText(
            "Game version ${versionName.trim().removePrefix("v")}.",
            screen.versionTag
        )
        ui.registerAccessibleText("Powered by ${developerCredit.trim()}.", screen.poweredBy)
        screen.dividers.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(DIVIDER_ASSETS[index], bounds)
        }
        ui.drawSprite(ABOUT_DESCRIPTION_PANEL_ASSET, screen.descriptionPanel)
        ui.drawFittedSpriteExact(ABOUT_DESCRIPTION_TEXT_ASSET, screen.descriptionText)
        ui.drawFittedSpriteExact(ABOUT_FOOTER_ASSET, screen.footer)
        val actions = actionButtons
        actions.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(
                ACTION_ASSETS[index],
                bounds,
                pressed = buttonPressed(bounds)
            )
        }
        ui.registerAccessibleButton("Back to Home", screen.backButton)
        actions.forEachIndexed { index, bounds ->
            val label = when (actionDefinitions[index].first) {
                AboutAction.RATE -> "Rate the game"
                AboutAction.SHARE -> "Share the game"
                AboutAction.CONTACT -> "Contact the developers"
            }
            ui.registerAccessibleButton(label, bounds)
        }
        feedback?.let {
            ui.drawText(
                it,
                ui.viewport.worldWidth / 2f,
                screen.descriptionPanel.bottom + screen.descriptionPanel.height * 0.15f,
                FEEDBACK_GOLD,
                0.62f,
                panel.width * 0.84f,
                maxHeight = 28f
            )
        }
        ui.finishFrame(delta)
    }

    private companion object {
        const val ABOUT_LIGHT_CYCLE = 6.5f
        const val ABOUT_TWO_PI = 6.2831855f
        const val ABOUT_BACKGROUND_ASSET = "ui/about/about-background.png"
        const val ABOUT_PANEL_ASSET = "ui/about/about-panel.png"
        const val ABOUT_HEADER_ASSET = "ui/about/about-header.png"
        const val ABOUT_BACK_ASSET = "ui/about/about-back-button.png"
        const val ABOUT_GAME_ICON_ASSET = "ui/brand/game-icon.png"
        const val ABOUT_GAME_TITLE_ASSET = "ui/about/about-game-title.png"
        const val ABOUT_DESCRIPTION_PANEL_ASSET = "ui/about/about-description-panel.png"
        const val ABOUT_DESCRIPTION_TEXT_ASSET = "ui/about/about-description-text.png"
        const val ABOUT_FOOTER_ASSET = "ui/about/about-footer-decoration.png"
        val FEEDBACK_GOLD = Color.valueOf("FFE38A")
        val CHECKER_ASSETS = listOf(
            "ui/about/about-checker-left.png",
            "ui/about/about-checker-right.png"
        )
        val LAUREL_ASSETS = listOf(
            "ui/about/about-laurel-left.png",
            "ui/about/about-laurel-right.png"
        )
        val DIVIDER_ASSETS = listOf(
            "ui/about/about-divider-left.png",
            "ui/about/about-divider-right.png"
        )
        val ACTION_ASSETS = listOf(
            "ui/about/about-rate-button.png",
            "ui/about/about-share-button.png",
            "ui/about/about-contact-button.png"
        )
    }
}
