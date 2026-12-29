package com.traffic.escape.compat

import com.badlogic.gdx.Game
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.audio.AudioAssetCatalog
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.MusicTrack
import com.traffic.escape.compat.audio.PreferencesAudioSettingsStore
import com.traffic.escape.compat.ads.AdManager
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.UnavailableDailyRewardAdsGateway
import com.traffic.escape.compat.ads.asAdManager
import com.traffic.escape.compat.ads.continueAfterOptionalInterstitial
import com.traffic.escape.compat.data.BoosterInventoryRepository
import com.traffic.escape.compat.data.PreferencesBoosterInventoryStore
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.AchievementRepository
import com.traffic.escape.compat.data.AchievementCatalog
import com.traffic.escape.compat.data.PreferencesAchievementStore
import com.traffic.escape.compat.data.PreferencesCoinWalletStore
import com.traffic.escape.compat.data.CoinCompletionReward
import com.traffic.escape.compat.data.DailyChallengeRepository
import com.traffic.escape.compat.data.levelRunVehicleExitEventId
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.PreferencesDailyChallengeStore
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.data.SystemDailyClock
import com.traffic.escape.compat.data.LiveEventAssetLoader
import com.traffic.escape.compat.data.LiveEventDefinition
import com.traffic.escape.compat.data.LiveEventRepository
import com.traffic.escape.compat.data.LiveEventRunToken
import com.traffic.escape.compat.data.LiveEventCompletionStatus
import com.traffic.escape.compat.data.PreferencesLiveEventStore
import com.traffic.escape.compat.data.SystemLiveEventClock
import com.traffic.escape.compat.dev.DeveloperRuntime
import com.traffic.escape.compat.dev.PerformanceProfiler
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.screens.HomeScreen
import com.traffic.escape.compat.screens.DailyChallengesScreen
import com.traffic.escape.compat.screens.LiveEventsScreen
import com.traffic.escape.compat.screens.AboutAction
import com.traffic.escape.compat.screens.AboutActionHandler
import com.traffic.escape.compat.screens.AboutScreen
import com.traffic.escape.compat.screens.AwardsScreen
import com.traffic.escape.compat.screens.NoOpAboutActionHandler
import com.traffic.escape.compat.screens.LevelLoadingScreen
import com.traffic.escape.compat.screens.LevelSelectionScreen
import com.traffic.escape.compat.screens.PackUnlockScreen
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.screens.HowToPlayScreen
import com.traffic.escape.compat.screens.PauseScreen
import com.traffic.escape.compat.screens.PrivacyPolicyScreen
import com.traffic.escape.compat.screens.ScreenNavigation
import com.traffic.escape.compat.screens.ScreenRoute
import com.traffic.escape.compat.screens.SplashScreen
import com.traffic.escape.compat.screens.bannerPlacement
import com.traffic.escape.compat.screens.UiGameScreen
import com.traffic.escape.compat.screens.StartupLoadingScreen
import com.traffic.escape.compat.screens.StartupLoadingProgress
import com.traffic.escape.compat.screens.SettingsScreen
import com.traffic.escape.compat.screens.VictoryScreen
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.settings.PreferencesUiSettingsStore
import com.traffic.escape.compat.settings.NoReducedMotionPreference
import com.traffic.escape.compat.settings.ReducedMotionPreference
import com.traffic.escape.compat.subscription.SubscriptionManager
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.notifications.LocalNotificationGateway
import com.traffic.escape.compat.notifications.NoOpLocalNotificationGateway
import com.traffic.escape.compat.notifications.toLocalNotificationProgress
import com.traffic.escape.compat.ui.EffectAssetCatalog
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.EnvironmentSpriteCatalog
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiAssetCatalog
import java.util.concurrent.Executors
import java.util.UUID

private const val STARTUP_PREPARATION_STEPS = 5
private const val STARTUP_READINESS_STEPS = 2
private const val STARTUP_ASSET_UPDATE_BUDGET_MILLIS = 4
private val CAMPAIGN_NOTIFICATION_MILESTONES = setOf(1, 10, 30, 50, 80, 100, 130)

class TrafficEscapeGame(
    private val aboutActionHandler: AboutActionHandler = NoOpAboutActionHandler,
    private val developmentToolsEnabled: Boolean = false,
    private val aboutVersionName: String = "1.0.0",
    private val aboutDeveloperCredit: String = "dailyseeto.com",
    private val dailyAds: DailyRewardAdsGateway = UnavailableDailyRewardAdsGateway,
    private val reducedMotionPreference: ReducedMotionPreference = NoReducedMotionPreference,
    private val subscriptionManager: SubscriptionManager? = null,
    private val localNotificationGateway: LocalNotificationGateway = NoOpLocalNotificationGateway,
    private val developerSupportEmail: String = "[DEVELOPER_SUPPORT_EMAIL]",
    private val performanceProfiler: PerformanceProfiler? = null
) : Game() {
    private val adManager: AdManager = dailyAds.asAdManager()
    private lateinit var assetManager: AssetManager
    private lateinit var effectTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private lateinit var carTextures: Map<String, Texture>
    private lateinit var environmentTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private val startupEnvironmentTextures = mutableMapOf<String, Texture>()
    private val startupCarTextures = mutableMapOf<String, Texture>()
    private val startupUiTextures = mutableMapOf<String, Texture>()
    private lateinit var pedestrianFrames: PedestrianFrameSet
    private lateinit var uiTextures: Map<String, com.badlogic.gdx.graphics.Texture>
    private var queuedCarSpritePaths: Set<String> = emptySet()
    private var liveEventArtworkPaths: Set<String> = emptySet()
    private lateinit var levels: List<LevelDefinition>
    private lateinit var progress: LevelProgressRepository
    private lateinit var boosterInventory: BoosterInventoryRepository
    private lateinit var coinWallet: CoinWalletRepository
    private lateinit var dailyChallenges: DailyChallengeRepository
    private lateinit var achievements: AchievementRepository
    private lateinit var liveEvents: LiveEventRepository
    private var liveEventDefinitions: List<LiveEventDefinition> = emptyList()
    private var liveEventLevels: Map<String, LevelDefinition> = emptyMap()
    private var activeLiveEventRun: LiveEventRunToken? = null
    private val navigation = ScreenNavigation()
    private val layoutExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "city-layout-worker").apply { isDaemon = true }
    }
    private var gameplayScreen: GameScreen? = null
    private var victoryBackdrop: Texture? = null
    private var preparedGameplayScreen: GameScreen? = null
    @Volatile
    private var preparationGeneration = 0L
    @Volatile
    private var preparationPending = false
    @Volatile
    private var levelPreparationProgress = 0f
    private var startupAssetsLoaded = false
    private var startupInitialized = false
    private var startupLoadingStarted = false
    private var startupAssetsQueued = false
    private var deferStartupAssetQueue = false
    private var deferStartupAssetUpdate = false
    private var startupPreparationStep = 0
    private var startupReadinessStep = 0
    private var startupLevelLoadStarted = false
    private var startupFailureMessage: String? = null
    private var preparedStartupHomeScreen: HomeScreen? = null
    lateinit var audioManager: GameAudioManager
        private set
    private lateinit var uiSettings: UiSettingsRepository
    private var developerRuntime: DeveloperRuntime? = null

    override fun create() {
        performanceProfiler?.start()
        if (developmentToolsEnabled) developerRuntime = DeveloperRuntime()
        assetManager = AssetManager()
        uiSettings = UiSettingsRepository(PreferencesUiSettingsStore(), reducedMotionPreference)
        UiAssetCatalog.queueStartupPreload(assetManager)
        showScreen(
            ScreenRoute.HOME,
            SplashScreen(
                uiTextures = visibleTextures(startupUiTextures),
                uiSettings = uiSettings,
                startupAssetsReady = {
                    UiAssetCatalog.startupPreloadAssetPaths.all(startupUiTextures::containsKey)
                },
                onReady = ::beginStartupLoading
            ),
            push = false
        )
    }

    private fun showLiveEvents(
        selectedEventId: String? = null,
        notice: String? = null,
        push: Boolean = true
    ) {
        showScreen(
            ScreenRoute.LIVE_EVENTS,
            LiveEventsScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                events = liveEvents,
                levels = liveEventLevels,
                selectedEventId = selectedEventId,
                notice = notice,
                onBack = { returnToPreviousRoute() },
                onPlayEvent = ::startLiveEventLevel,
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun beginStartupLoading() {
        startupLoadingStarted = true
        startupAssetsLoaded = false
        startupAssetsQueued = false
        deferStartupAssetUpdate = true
        deferStartupAssetQueue = true
        showScreen(
            ScreenRoute.LOADING,
            StartupLoadingScreen(
                uiTextures = visibleTextures(startupUiTextures),
                environmentTextures = visibleTextures(startupEnvironmentTextures),
                carTextures = visibleTextures(startupCarTextures),
                progress = ::startupLoadingProgress,
                uiSettings = uiSettings,
                onComplete = { showHome(push = false) }
            ),
            push = false
        )
    }

    private fun queueStartupResources() {
        if (startupAssetsQueued) return
        startupAssetsQueued = true
        try {
            UiAssetCatalog.queue(assetManager, UiAssetCatalog.startupPreloadAssetPaths)
            liveEventArtworkPaths = UiAssetCatalog.discoverAdditionalTexturePaths(
                Gdx.files.internal("ui/live-events")
            )
            UiAssetCatalog.queueAdditionalTextures(assetManager, liveEventArtworkPaths)
            AudioAssetCatalog.queue(assetManager)
            queuedCarSpritePaths = CarSpriteCatalog.queue(assetManager) { path ->
                Gdx.files.internal(path).exists().also { available ->
                    if (!available) {
                        Gdx.app.error(
                            "CarSpriteCatalog",
                            "Missing car sprite '$path'; a placeholder will be rendered."
                        )
                    }
                }
            }
            EffectAssetCatalog.queue(assetManager)
            EnvironmentSpriteCatalog.queue(assetManager)
            PedestrianAssetCatalog.queue(assetManager)
        } catch (failure: RuntimeException) {
            failStartup("Failed to queue startup resources.", failure)
        }
    }

    private fun startupLoadingProgress() = StartupLoadingProgress(
        assetProgress = if (startupAssetsLoaded) 1f else assetManager.progress,
        preparationProgress = (startupPreparationStep / STARTUP_PREPARATION_STEPS.toFloat()).coerceIn(0f, 1f),
        readinessProgress = (startupReadinessStep / STARTUP_READINESS_STEPS.toFloat()).coerceIn(0f, 1f),
        errorMessage = startupFailureMessage
    )

    private fun advanceStartupInitialization() {
        if (startupFailureMessage != null || !startupAssetsLoaded) return
        try {
            when {
                startupPreparationStep < STARTUP_PREPARATION_STEPS ->
                    prepareStartupStep(startupPreparationStep)
                startupReadinessStep < STARTUP_READINESS_STEPS ->
                    prepareStartupReadinessStep(startupReadinessStep)
            }
        } catch (failure: RuntimeException) {
            failStartup("Startup initialization failed.", failure)
        }
    }

    private fun prepareStartupStep(step: Int) {
        if (step == 3) {
            if (!startupLevelLoadStarted) {
                startupLevelLoadStarted = true
                val generation = preparationGeneration
                layoutExecutor.execute {
                    try {
                        val levelRepository = LevelRepository()
                        val loadedLevels = levelRepository.loadAll(Gdx.files.internal("levels"))
                        val loadedEvents = LiveEventAssetLoader.load(
                            configFile = Gdx.files.internal("events/live-events.json"),
                            levelsDirectory = Gdx.files.internal("events/levels"),
                            campaignLevelIds = loadedLevels.mapTo(mutableSetOf(), LevelDefinition::id),
                            levelRepository = levelRepository
                        )
                        Gdx.app.postRunnable {
                            if (
                                generation == preparationGeneration &&
                                startupFailureMessage == null &&
                                startupPreparationStep == step
                            ) {
                                levels = loadedLevels
                                liveEventDefinitions = loadedEvents.definitions
                                liveEventLevels = loadedEvents.levels.associateBy(LevelDefinition::id)
                                loadedEvents.errors.forEach { error ->
                                    Gdx.app.error("LiveEvents", error)
                                }
                                startupPreparationStep++
                            }
                        }
                    } catch (failure: RuntimeException) {
                        Gdx.app.postRunnable {
                            if (generation == preparationGeneration) {
                                failStartup("Failed to load level data.", failure)
                            }
                        }
                    }
                }
            }
            return
        }
        when (step) {
            0 -> audioManager = GameAudioManager(assetManager, PreferencesAudioSettingsStore())
            1 -> {
                carTextures = visibleTextures(CarSpriteCatalog.loadedTextures(assetManager, queuedCarSpritePaths))
                effectTextures = visibleTextures(EffectAssetCatalog.loadedTextures(assetManager))
                environmentTextures = visibleTextures(EnvironmentSpriteCatalog.loadedTextures(assetManager))
                uiTextures = visibleTextures(
                    UiAssetCatalog.loadedTextures(assetManager) +
                        UiAssetCatalog.loadedAdditionalTextures(assetManager, liveEventArtworkPaths)
                )
            }
            2 -> {
                val pedestrianTextures = visibleTextures(PedestrianAssetCatalog.loadedTextures(assetManager))
                pedestrianFrames = developerRuntime?.textureOverrides?.pedestrianFrames(pedestrianTextures)
                    ?: PedestrianAssetCatalog.frameRegions(pedestrianTextures)
            }
            4 -> {
                check(levels.isNotEmpty()) { "No playable levels were loaded." }
                progress = LevelProgressRepository(PreferencesLevelProgressStore())
                coinWallet = CoinWalletRepository(
                    PreferencesCoinWalletStore(
                        previouslyCompletedLevelIds = levels
                            .filter { progress.stars(it.id) > 0 }
                            .map { it.id }
                            .toSet()
                    )
                )
                liveEvents = LiveEventRepository(
                    definitions = liveEventDefinitions,
                    store = PreferencesLiveEventStore(),
                    clock = SystemLiveEventClock,
                    coinWallet = coinWallet
                )
                liveEvents.recoverPendingRewardClaims().forEach { error ->
                    Gdx.app.error("LiveEvents", error)
                }
                dailyChallenges = DailyChallengeRepository(
                    clock = SystemDailyClock,
                    store = PreferencesDailyChallengeStore(),
                    coinWallet = coinWallet
                )
                localNotificationGateway.updateProgress(
                    dailyChallenges.today().toLocalNotificationProgress()
                )
                achievements = AchievementRepository(
                    store = PreferencesAchievementStore(),
                    coinWallet = coinWallet,
                    legacyCompletedLevels = levels
                        .filter { progress.stars(it.id) > 0 }
                        .associate { it.id to it.vehicles.size },
                    legacyHardCompletedLevelIds = levels
                        .filter {
                            progress.stars(it.id) > 0 &&
                                it.pedestrianNavigation?.populationLimit == 3
                        }
                        .map { it.id }
                        .toSet(),
                    legacyBestCompletionTimes = levels
                        .associate { it.id to progress.bestTimeMillis(it.id) }
                        .filterValues { it > 0L },
                    definitions = AchievementCatalog.forCampaignLevelCount(levels.size)
                )
                boosterInventory = BoosterInventoryRepository(PreferencesBoosterInventoryStore())
                startupInitialized = true
            }
            else -> error("Unknown startup preparation step '$step'.")
        }
        startupPreparationStep++
    }

    private fun prepareStartupReadinessStep(step: Int) {
        when (step) {
            0 -> {
                check(assetManager.isFinished()) { "Startup assets are not fully loaded." }
                check(::audioManager.isInitialized) { "Audio manager was not initialized." }
                check(::uiTextures.isInitialized && uiTextures.containsKey(ScreenUi.HOME_SCENE_PATH)) {
                    "The home screen artwork is unavailable."
                }
                check(startupInitialized && levels.isNotEmpty()) {
                    "Gameplay resources are not ready."
                }
            }
            1 -> preparedStartupHomeScreen = createHomeScreen()
            else -> error("Unknown startup readiness step '$step'.")
        }
        startupReadinessStep++
    }

    private fun failStartup(message: String, failure: RuntimeException) {
        if (startupFailureMessage != null) return
        startupFailureMessage = "Startup could not finish. Please close and reopen the game."
        Gdx.app.error("StartupLoading", message, failure)
    }

    override fun dispose() {
        performanceProfiler?.dispose()
        preparationGeneration++
        preparationPending = false
        activeLiveEventRun?.let(liveEvents::cancelRun)
        activeLiveEventRun = null
        layoutExecutor.shutdownNow()
        preparedStartupHomeScreen?.dispose()
        preparedStartupHomeScreen = null
        screen?.dispose()
        if (gameplayScreen !== screen) gameplayScreen?.dispose()
        preparedGameplayScreen?.dispose()
        preparedGameplayScreen = null
        releaseVictoryBackdrop()
        developerRuntime?.dispose()
        developerRuntime = null
        if (::audioManager.isInitialized) audioManager.dispose()
        if (::assetManager.isInitialized) assetManager.dispose()
    }

    override fun render() {
        val frameStartNanos = performanceProfiler?.beginFrame()
        if (deferStartupAssetUpdate) {
            deferStartupAssetUpdate = false
        } else if (
            ::assetManager.isInitialized &&
            !startupAssetsLoaded &&
            startupFailureMessage == null
        ) {
            try {
                startupAssetsLoaded = assetManager.update(STARTUP_ASSET_UPDATE_BUDGET_MILLIS)
                updateStartupEnvironmentTextures()
            } catch (failure: RuntimeException) {
                failStartup("Failed to load startup resources.", failure)
            }
        }
        if (::audioManager.isInitialized) audioManager.update(Gdx.graphics.deltaTime.coerceAtMost(0.05f))
        developerRuntime?.let {
            it.processPendingChanges()
            it.installInputProcessor()
        }
        super.render()
        if (startupLoadingStarted && !startupAssetsQueued && startupFailureMessage == null) {
            if (deferStartupAssetQueue) {
                deferStartupAssetQueue = false
            } else {
                queueStartupResources()
            }
        }
        if (startupLoadingStarted) advanceStartupInitialization()
        developerRuntime?.renderOverlay(screen?.javaClass?.simpleName ?: "Unknown")
        if (frameStartNanos != null) {
            performanceProfiler?.endFrame(
                screen?.javaClass?.simpleName ?: "Unknown",
                frameStartNanos
            )
        }
    }

    override fun pause() {
        performanceProfiler?.pause()
        super.pause()
        if (::audioManager.isInitialized) audioManager.pause()
    }

    override fun resume() {
        super.resume()
        performanceProfiler?.resume()
        if (::audioManager.isInitialized) audioManager.resume()
    }

    private fun showHome(push: Boolean = true) {
        audioManager.playMusic(MusicTrack.HOME)
        audioManager.resumeMusic()
        activeLiveEventRun?.let(liveEvents::cancelRun)
        activeLiveEventRun = null
        val oldGame = gameplayScreen
        gameplayScreen = null
        if (oldGame != null && oldGame !== screen) oldGame.dispose()
        if (push) navigation.goHome()
        val packUnlock = progress.claimPackFiveUnlockCelebrationForExistingPlayers(levels.map { it.id })
        if (packUnlock != null) {
            audioManager.play(AudioCue.LEVEL_COMPLETE)
            showScreen(
                ScreenRoute.PACK_UNLOCK,
                PackUnlockScreen(
                    visibleTextures(uiTextures),
                    visibleTextures(environmentTextures),
                    packUnlock,
                    onContinue = { showHome(push = false) },
                    uiSettings = uiSettings,
                    effectTextures = visibleTextures(effectTextures)
                ),
                push = false
            )
            return
        }
        val home = preparedStartupHomeScreen ?: createHomeScreen()
        preparedStartupHomeScreen = null
        showScreen(ScreenRoute.HOME, home, push = false)
    }

    private fun createHomeScreen(): HomeScreen =
        HomeScreen(
            visibleTextures(uiTextures),
            visibleTextures(environmentTextures),
            onPlay = {
                if (uiSettings.settings.tutorialSeen) openCurrentLevel() else showTutorial()
            },
            onLevels = { showLevels() },
            onDailyChallenges = { showDailyChallenges() },
            onAwards = { showAwards() },
            onSettings = { showSettings() },
            onExit = { Gdx.app.exit() },
            onHowToPlay = { showTutorial() },
            onAbout = { showAbout() },
            onRateUs = {
                aboutActionHandler.launch(AboutAction.RATE) {
                    Gdx.app.postRunnable { showAbout() }
                }
            },
            uiSettings = uiSettings,
            carTextures = carTextures,
            coinWallet = coinWallet
        )

    private fun showDailyChallenges(push: Boolean = true, preserveGameplay: Boolean = false) {
        showScreen(
            ScreenRoute.DAILY_CHALLENGES,
            DailyChallengesScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                challenges = dailyChallenges,
                coinWallet = coinWallet,
                ads = adManager,
                onBack = { returnToPreviousRoute() },
                uiSettings = uiSettings,
                localNotificationGateway = localNotificationGateway
            ),
            push,
            preserveGameplay
        )
    }

    private fun showAwards(push: Boolean = true) {
        showScreen(
            ScreenRoute.AWARDS,
            AwardsScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                achievements,
                dailyChallenges,
                totalStars = levels.sumOf { progress.stars(it.id) },
                campaignLevelCount = levels.size,
                onBack = { returnToPreviousRoute() },
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun showLevels(push: Boolean = true) {
        if (!navigation.isGameplayPaused) audioManager.playMusic(MusicTrack.HOME)
        showScreen(
            ScreenRoute.LEVELS,
            LevelSelectionScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                levels,
                progress,
                onSelect = { startLevel(it) },
                onBack = { returnToPreviousRoute() },
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun showTutorial(push: Boolean = true) {
        uiSettings.markTutorialSeen()
        showScreen(
            ScreenRoute.TUTORIAL,
            HowToPlayScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                visibleTextures(carTextures),
                onBack = { returnToPreviousRoute() },
                onStartPlaying = { openCurrentLevel() },
                uiSettings = uiSettings
            ),
            push
        )
    }

    private fun showSettings(push: Boolean = true) {
        showScreen(
            ScreenRoute.SETTINGS,
            SettingsScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                audioManager,
                uiSettings,
                onBack = { returnToPreviousRoute() },
                subscriptionManager = subscriptionManager,
                localNotificationGateway = localNotificationGateway,
                onPrivacyPolicy = { showPrivacyPolicy() }
            ),
            push
        )
    }

    private fun showPrivacyPolicy(push: Boolean = true) {
        showScreen(
            ScreenRoute.PRIVACY_POLICY,
            PrivacyPolicyScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                uiSettings,
                onBack = { returnToPreviousRoute() },
                actionHandler = aboutActionHandler,
                privacyOptionsAvailable = adManager.privacyOptionsRequired(),
                onPrivacyOptions = { adManager.showPrivacyOptions {} }
            ),
            push
        )
    }

    private fun showAbout(push: Boolean = true) {
        showScreen(
            ScreenRoute.ABOUT,
            AboutScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                uiSettings,
                aboutActionHandler,
                onBack = { returnToPreviousRoute() },
                supportEmail = developerSupportEmail
            ),
            push
        )
    }

    private fun showPause(push: Boolean = true) {
        audioManager.pauseMusic()
        audioManager.pauseDrivingSound()
        showScreen(
            ScreenRoute.PAUSE,
            PauseScreen(
                visibleTextures(uiTextures),
                visibleTextures(environmentTextures),
                onResume = { resumeGame() },
                onRestart = {
                    resumeGame()
                    gameplayScreen?.restartFromPause()
                },
                onSettings = { showSettings() },
                onHome = { showHome() },
                uiSettings = uiSettings
            ),
            push,
            preserveGameplay = true
        )
    }

    private fun resumeGame() {
        val game = gameplayScreen ?: return showHome()
        navigation.back()
        audioManager.resume()
        audioManager.resumeMusic()
        audioManager.resumeDrivingSound()
        showScreen(ScreenRoute.GAMEPLAY, game, push = false, preserveGameplay = true)
    }

    private fun openCurrentLevel() {
        val current = progress.currentLevelId()
        val index = levels.indexOfFirst { it.id == current }
        val selected = if (index >= 0 && progress.isUnlocked(levels.map { it.id }, index)) {
            levels[index]
        } else {
            levels.first()
        }
        startLevel(selected)
    }

    private fun startLiveEventLevel(eventId: String, levelId: String) {
        if (preparationPending) return
        val level = liveEventLevels[levelId]
        if (level == null) {
            Gdx.app.error("LiveEvents", "Event '$eventId' references an unavailable level '$levelId'.")
            showLiveEvents(eventId, "EVENT LEVEL UNAVAILABLE")
            return
        }
        val runToken = liveEvents.beginLevel(eventId, levelId)
        if (runToken == null) {
            showLiveEvents(eventId, "THIS EVENT LEVEL IS NOT AVAILABLE")
            return
        }
        startLevel(level, runToken)
    }

    private fun startLevel(level: LevelDefinition, eventRun: LiveEventRunToken? = null) {
        check(startupAssetsLoaded && startupInitialized) {
            "Cannot start a level before startup assets are loaded."
        }
        if (eventRun == null) {
            val levelIndex = levels.indexOfFirst { it.id == level.id }
            check(levelIndex >= 0 && progress.isUnlocked(levels.map { it.id }, levelIndex)) {
                "Cannot start locked or unregistered level '${level.id}'."
            }
        } else {
            check(eventRun.levelId == level.id && liveEventLevels[level.id] == level) {
                "Event run token does not match registered event level '${level.id}'."
            }
        }
        if (preparationPending) {
            eventRun?.let(liveEvents::cancelRun)
            return
        }
        activeLiveEventRun = eventRun
        val generation = preparationGeneration + 1
        preparationGeneration = generation
        preparationPending = true
        levelPreparationProgress = 0f
        val pixelWidth = Gdx.graphics.width.coerceAtLeast(1)
        val pixelHeight = Gdx.graphics.height.coerceAtLeast(1)
        val density = Gdx.graphics.density.coerceAtLeast(1f)
        val pushLoading = navigation.current != ScreenRoute.VICTORY
        val completionId = UUID.randomUUID().toString()
        val viewportSizes = listOf(pixelWidth to pixelHeight)

        val loadingScreen = LevelLoadingScreen(
            visibleTextures(uiTextures),
            visibleTextures(environmentTextures),
            onCancel = { cancelLevelPreparation(generation) },
            uiSettings = uiSettings,
            carTextures = visibleTextures(carTextures),
            progress = { levelPreparationProgress },
            onComplete = {
                if (generation == preparationGeneration && preparationPending) {
                    val game = checkNotNull(preparedGameplayScreen) {
                        "Level loading completed before gameplay was prepared."
                    }
                    preparedGameplayScreen = null
                    preparationPending = false
                    gameplayScreen = game
                    showScreen(ScreenRoute.GAMEPLAY, game, push = false)
                }
            }
        )
        Gdx.app.postRunnable {
            if (generation != preparationGeneration || !preparationPending) return@postRunnable
            showScreen(ScreenRoute.LOADING, loadingScreen, push = pushLoading)
        }

        layoutExecutor.execute {
            try {
                updateLevelPreparationProgress(generation, 0.08f)
                val optimalMoves = level.optimalMoveCount ?: when (val result = BfsSolver().solve(level)) {
                    is SolverResult.Solved -> result.solution.size
                    else -> error("Level '${level.id}' has no verified solution: $result")
                }
                check(optimalMoves > 0) { "Level '${level.id}' has an empty solution." }
                updateLevelPreparationProgress(generation, 0.55f)
                val preparedScenes = viewportSizes.mapIndexed { index, (width, height) ->
                    val scene = CityDecorationLayout.prepare(level, width, height, density)
                    updateLevelPreparationProgress(
                        generation,
                        0.55f + 0.4f * (index + 1f) / viewportSizes.size
                    )
                    scene
                }
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration || !preparationPending) return@postRunnable
                        updateLevelPreparationProgress(generation, 1f)
                        if (eventRun == null) progress.selectLevel(level.id)
                        val game = GameScreen(
                            level = level,
                            carTextures = visibleTextures(carTextures),
                            effectTextures = visibleTextures(effectTextures),
                            environmentTextures = visibleTextures(environmentTextures),
                            pedestrianFrames = pedestrianFrames,
                            audioManager = audioManager,
                            uiTextures = visibleTextures(uiTextures),
                            boosterInventory = boosterInventory,
                            coinWallet = coinWallet,
                            optimalMoveCount = optimalMoves,
                            earnedStars = if (eventRun == null) {
                                progress.stars(level.id)
                            } else {
                                liveEvents.bestStars(eventRun.eventId, level.id)
                            },
                            preparedScenes = preparedScenes,
                            onPauseRequest = { showPause() },
                            onVictory = { completion ->
                                if (eventRun == null) {
                                    showVictory(level, completion, optimalMoves, completionId)
                                } else {
                                    showLiveEventVictory(eventRun, completion, optimalMoves, completionId)
                                }
                            },
                            uiSettings = uiSettings,
                            dailyRunId = completionId,
                            rewardedAds = adManager,
                            onDailyChallenges = { showDailyChallenges(preserveGameplay = true) },
                            onVehicleExited = if (eventRun == null) {
                                { vehicleId ->
                                    val exitEventId = levelRunVehicleExitEventId(completionId, vehicleId)
                                    val completedChallengesBefore = dailyChallenges.today().challenges
                                        .filter { it.complete }
                                        .mapTo(mutableSetOf()) { it.definition.id }
                                    dailyChallenges.recordVehicleExit(exitEventId)
                                    notifyNewDailyChallenges(completedChallengesBefore)
                                    notifyAchievementUnlocks(
                                        exitEventId,
                                        achievements.recordVehicleExit(exitEventId)
                                    )
                                }
                            } else {
                                {}
                            }
                        )
                        preparedGameplayScreen = game
                        updateLevelPreparationProgress(generation, 1f)
                        loadingScreen.markPrepared()
                    }
                }
            } catch (failure: Exception) {
                if (!layoutExecutor.isShutdown) {
                    Gdx.app.postRunnable {
                        if (generation != preparationGeneration) return@postRunnable
                        eventRun?.let(liveEvents::cancelRun)
                        if (activeLiveEventRun == eventRun) activeLiveEventRun = null
                        preparationPending = false
                        levelPreparationProgress = 0f
                        Gdx.app.error(
                            "TrafficEscapeGame",
                            "Failed to prepare level '${level.id}'.",
                            failure
                        )
                        (screen as? LevelLoadingScreen)?.showError()
                    }
                }
            }
        }
    }

    private fun cancelLevelPreparation(generation: Long) {
        if (generation != preparationGeneration) return
        preparationGeneration++
        preparationPending = false
        levelPreparationProgress = 0f
        preparedGameplayScreen?.dispose()
        preparedGameplayScreen = null
        Gdx.app.postRunnable {
            if (navigation.current == ScreenRoute.LOADING) returnToPreviousRoute()
        }
    }

    private fun updateLevelPreparationProgress(generation: Long, progressValue: Float) {
        if (generation == preparationGeneration && preparationPending) {
            levelPreparationProgress = progressValue.coerceIn(0f, 1f)
        }
    }

    private fun showVictory(
        level: LevelDefinition,
        completion: com.traffic.escape.compat.model.LevelCompletionStats,
        optimalMoves: Int,
        completionId: String
    ) {
        adManager.recordSuccessfulLevelCompletion(completionId)
        val capturedBackdrop = checkNotNull(gameplayScreen?.takeVictoryBackdrop()) {
            "The completed gameplay frame was not captured for the victory screen."
        }
        releaseVictoryBackdrop()
        victoryBackdrop = capturedBackdrop
        val completedChallengesBefore = dailyChallenges.today().challenges
            .filter { it.complete }
            .mapTo(mutableSetOf()) { it.definition.id }
        dailyChallenges.recordLevelCompletion(
            eventId = "$completionId-complete",
            elapsedTimeMillis = completion.elapsedTimeMillis,
            withoutObstructionOrRollback = completion.withoutObstructionOrRollback
        )
        notifyNewDailyChallenges(completedChallengesBefore)
        val stars = LevelProgressRepository.starsForMoves(completion.moves, optimalMoves)
        val previousBestMoves = progress.bestMoves(level.id)
        val coinReward = coinWallet.previewLevelCompletionReward(
            levelId = level.id,
            completionId = completionId,
            vehicleCount = level.vehicles.size,
            stars = stars
        )
        val newlyCompleted = progress.recordCompletion(level.id, stars)
        val packUnlock = progress.claimPackUnlockCelebration(
            levels.map { it.id },
            level.id,
            completionWasNew = newlyCompleted
        )
        progress.recordBestMoves(level.id, completion.moves)
        if (completion.elapsedTimeMillis > 0L) {
            progress.recordBestTime(level.id, completion.elapsedTimeMillis)
        }
        val achievementUnlocks = achievements.recordLevelCompletion(
            "$completionId-complete",
            level,
            completion.elapsedTimeMillis,
            completion.moves
        )
        notifyAchievementUnlocks(completionId, achievementUnlocks)
        val completedLevelCount = achievements.statistics.completedLevels
        if (newlyCompleted && completedLevelCount in CAMPAIGN_NOTIFICATION_MILESTONES) {
            localNotificationGateway.notifyCampaignMilestoneReached(
                "$completionId-$completedLevelCount",
                completedLevelCount
            )
        }
        val currentIndex = levels.indexOfFirst { it.id == level.id }
        val next = levels.getOrNull(currentIndex + 1)?.takeIf {
            progress.isUnlocked(levels.map { candidate -> candidate.id }, currentIndex + 1)
        }
        gameplayScreen = null
        navigation.replace(ScreenRoute.VICTORY)
        val victoryScreen = VictoryScreen(
            visibleTextures(uiTextures),
            visibleTextures(environmentTextures),
            completion,
            stars,
            previousBestMoves,
            levelNumber = currentIndex + 1,
            levelId = level.id,
            totalCars = level.vehicles.size,
            nextAvailable = next != null,
            onHome = { showHome(push = false) },
            onNext = { rewardCollectionComplete ->
                adManager.continueAfterOptionalInterstitial(
                    rewardCollectionComplete = rewardCollectionComplete,
                    completionId = completionId
                ) {
                    Gdx.app.postRunnable { next?.let(::startLevel) }
                }
            },
            onLevels = { showLevels() },
            uiSettings = uiSettings,
            ads = adManager,
            coinWallet = coinWallet,
            completionId = completionId,
            effectTextures = visibleTextures(effectTextures),
            coinReward = coinReward,
            achievementUnlocks = achievementUnlocks,
            reducedMotionPreference = reducedMotionPreference,
            gameplayBackdrop = capturedBackdrop
        )
        if (packUnlock != null) {
            audioManager.play(AudioCue.LEVEL_COMPLETE)
            showScreen(
                ScreenRoute.PACK_UNLOCK,
                PackUnlockScreen(
                    visibleTextures(uiTextures),
                    visibleTextures(environmentTextures),
                    packUnlock,
                    onContinue = {
                        showScreen(ScreenRoute.VICTORY, victoryScreen, push = false)
                    },
                    uiSettings = uiSettings,
                    effectTextures = visibleTextures(effectTextures)
                ),
                push = false
            )
        } else {
            showScreen(
                ScreenRoute.VICTORY,
                victoryScreen,
                push = false
            )
        }
    }

    private fun showLiveEventVictory(
        runToken: LiveEventRunToken,
        completion: com.traffic.escape.compat.model.LevelCompletionStats,
        optimalMoves: Int,
        completionId: String
    ) {
        val stars = LevelProgressRepository.starsForMoves(completion.moves, optimalMoves)
        val result = liveEvents.recordCompletion(
            token = runToken,
            completionId = completionId,
            moves = completion.moves,
            stars = stars
        )
        activeLiveEventRun = null
        gameplayScreen = null
        val notice = when (result) {
            LiveEventCompletionStatus.RECORDED -> "EVENT PROGRESS SAVED"
            LiveEventCompletionStatus.DUPLICATE -> "EVENT COMPLETION ALREADY SAVED"
            LiveEventCompletionStatus.RUN_NOT_ACTIVE -> "EVENT PROGRESS COULD NOT BE SAVED"
        }
        showLiveEvents(
            selectedEventId = runToken.eventId,
            notice = notice,
            push = false
        )
    }

    private fun returnToPreviousRoute() {
        when (navigation.back()) {
            ScreenRoute.HOME -> showHome(push = false)
            ScreenRoute.DAILY_CHALLENGES -> showHome(push = false)
            ScreenRoute.LIVE_EVENTS -> showLiveEvents(push = false)
            ScreenRoute.AWARDS -> showAwards(push = false)
            ScreenRoute.LEVELS -> showLevels(push = false)
            ScreenRoute.TUTORIAL -> showTutorial(push = false)
            ScreenRoute.ABOUT -> showAbout(push = false)
            ScreenRoute.PRIVACY_POLICY -> showSettings(push = false)
            ScreenRoute.PAUSE -> showPause(push = false)
            ScreenRoute.GAMEPLAY -> {
                audioManager.resume()
                audioManager.resumeMusic()
                audioManager.resumeDrivingSound()
                gameplayScreen?.let { showScreen(ScreenRoute.GAMEPLAY, it, push = false, preserveGameplay = true) }
                    ?: showHome(push = false)
            }

            ScreenRoute.VICTORY -> showHome(push = false)
            ScreenRoute.PACK_UNLOCK -> showLevels(push = false)
            ScreenRoute.SETTINGS -> showSettings(push = false)
            ScreenRoute.LOADING -> showHome(push = false)
        }
    }

    private fun notifyNewDailyChallenges(previouslyCompletedIds: Set<String>) {
        val day = dailyChallenges.today()
        day.challenges
            .filter { it.complete && it.definition.id !in previouslyCompletedIds }
            .forEach { challenge ->
                localNotificationGateway.notifyDailyChallengeCompleted(
                    "challenge-${day.localDate}-${challenge.definition.id}",
                    challenge.definition.description
                )
            }
        localNotificationGateway.updateProgress(day.toLocalNotificationProgress())
    }

    private fun notifyAchievementUnlocks(
        eventId: String,
        unlocks: List<com.traffic.escape.compat.data.AchievementUnlock>
    ) {
        unlocks.forEach { unlock ->
            localNotificationGateway.notifyAchievementUnlocked(
                "$eventId-${unlock.achievement.id}",
                unlock.achievement.title,
                unlock.coinsAwarded
            )
        }
    }

    private fun showScreen(
        route: ScreenRoute,
        next: com.badlogic.gdx.Screen,
        push: Boolean,
        preserveGameplay: Boolean = false
    ) {
        val previousRoute = navigation.current
        if (
            route != ScreenRoute.VICTORY &&
            route != ScreenRoute.PACK_UNLOCK &&
            (previousRoute == ScreenRoute.VICTORY || previousRoute == ScreenRoute.PACK_UNLOCK)
        ) {
            releaseVictoryBackdrop()
        }
        if (push) navigation.navigate(route) else navigation.replace(route)
        val previous = screen
        if (::audioManager.isInitialized && next is UiGameScreen) {
            next.attachAudioManager(audioManager)
        }
        setScreen(next)
        performanceProfiler?.screenRequested(route.name, next.javaClass.simpleName)
        adManager.setBannerPlacement(route.bannerPlacement())
        if (::dailyChallenges.isInitialized) {
            val progress = dailyChallenges.today().toLocalNotificationProgress()
            localNotificationGateway.updateProgress(
                progress.copy(
                    isActivelyPlaying = route == ScreenRoute.GAMEPLAY,
                    lastGameplayAtMillis = if (route == ScreenRoute.GAMEPLAY) {
                        System.currentTimeMillis()
                    } else {
                        null
                    }
                )
            )
        }
        if (previous != null && previous !== next && !(preserveGameplay && previous === gameplayScreen)) {
            previous.dispose()
        }
    }

    private fun releaseVictoryBackdrop() {
        victoryBackdrop?.dispose()
        victoryBackdrop = null
    }

    private fun updateStartupEnvironmentTextures() {
        EnvironmentSpriteCatalog.sprites.forEach { sprite ->
            if (
                !startupEnvironmentTextures.containsKey(sprite.path) &&
                assetManager.isLoaded(sprite.path, Texture::class.java)
            ) {
                startupEnvironmentTextures[sprite.path] = assetManager.get(sprite.path, Texture::class.java)
            }
        }
        queuedCarSpritePaths.forEach { path ->
            if (
                !startupCarTextures.containsKey(path) &&
                assetManager.isLoaded(path, Texture::class.java)
            ) {
                startupCarTextures[path] = assetManager.get(path, Texture::class.java)
            }
        }
        UiAssetCatalog.sprites.forEach { sprite ->
            if (
                !startupUiTextures.containsKey(sprite.path) &&
                assetManager.isLoaded(sprite.path, Texture::class.java)
            ) {
                startupUiTextures[sprite.path] = assetManager.get(sprite.path, Texture::class.java)
            }
        }
    }

    private fun visibleTextures(textures: Map<String, Texture>): Map<String, Texture> =
        developerRuntime?.textureOverrides?.wrap(textures) ?: textures
}
