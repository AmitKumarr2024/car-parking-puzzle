package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.ScreenViewport
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.UUID
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.audio.MusicTrack
import com.traffic.escape.compat.dev.DeveloperScreenUiConfig
import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import com.traffic.escape.compat.data.BoosterInventoryRepository
import com.traffic.escape.compat.data.BoosterType
import com.traffic.escape.compat.data.CoinPurchase
import com.traffic.escape.compat.data.CoinSpendResult
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.engine.ClearanceTimer
import com.traffic.escape.compat.engine.LevelVictoryTrigger
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.MoveUndoHistory
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.TapExitController
import com.traffic.escape.compat.engine.TapExitResult
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.engine.undoIsAllowed
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelCompletionStats
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.solver.HintPlan
import com.traffic.escape.compat.solver.HintPlanner
import com.traffic.escape.compat.solver.HintUnavailableReason
import com.traffic.escape.compat.ui.BoardRenderer
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.CityDecorationRenderer
import com.traffic.escape.compat.ui.ElasticObstacleResponse
import com.traffic.escape.compat.ui.ExitDrivePath
import com.traffic.escape.compat.ui.ExitDriveSequence
import com.traffic.escape.compat.ui.ActiveExitDrive
import com.traffic.escape.compat.ui.ExitDriveSafety
import com.traffic.escape.compat.ui.ExitMotion
import com.traffic.escape.compat.ui.DrivePose
import com.traffic.escape.compat.ui.GameHud
import com.traffic.escape.compat.ui.GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GameFont
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameControl
import com.traffic.escape.compat.ui.GameplayHudFeature
import com.traffic.escape.compat.ui.GameplayHudPopupContent
import com.traffic.escape.compat.ui.GameplayHudPopupLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.SCREEN_FADE_DURATION_SECONDS
import com.traffic.escape.compat.ui.VehicleCollisionShake
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.TransformedSpriteBounds
import com.traffic.escape.compat.ui.PedestrianFrameSet
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.PedestrianRenderer
import com.traffic.escape.compat.ui.PedestrianVehicleObstacle
import com.traffic.escape.compat.ui.ParkingBoardGeometry
import com.traffic.escape.compat.ui.PreparedCityScene
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.RoadRenderer
import com.traffic.escape.compat.ui.VisualEffectsRenderer
import com.traffic.escape.compat.ui.VehicleVisualType
import com.traffic.escape.compat.ui.VehicleHint
import com.traffic.escape.compat.ui.VehicleHintDirection
import com.traffic.escape.compat.ui.screenFadeOverlayAlpha
import com.traffic.escape.compat.ui.AccessibilityControlRole
import com.traffic.escape.compat.ui.ScreenAccessibilityControl
import com.traffic.escape.compat.ui.ScreenAccessibilityRegistry

internal fun needsViewportRefresh(
    viewportWidth: Int,
    viewportHeight: Int,
    graphicsWidth: Int,
    graphicsHeight: Int
): Boolean = viewportWidth != graphicsWidth || viewportHeight != graphicsHeight

internal class HintBudget(private val capacity: Int = GameHud.MAX_HINTS_PER_LEVEL) {
    var remaining: Int = capacity
        private set

    init {
        require(capacity > 0)
    }

    fun consume(): Boolean {
        if (remaining == 0) return false
        remaining--
        return true
    }

    fun refill() {
        remaining = capacity
    }
}

internal const val SLOW_MOTION_EFFECT_SCALE = 0.35f

internal fun visualEffectDelta(delta: Float, slowMotionActive: Boolean): Float {
    require(delta >= 0f && delta.isFinite())
    return if (slowMotionActive) delta * SLOW_MOTION_EFFECT_SCALE else delta
}

internal fun clearPathStepMessage(
    remainingMoves: Int,
    vehicleId: String,
    direction: ExitSide,
    move: Move
): String {
    require(remainingMoves > 0)
    val directionText = when (direction) {
        ExitSide.LEFT -> "left"
        ExitSide.RIGHT -> "right"
        ExitSide.TOP -> "up"
        ExitSide.BOTTOM -> "down"
    }
    val instruction = if (move.escapes) {
        "move $vehicleId $directionText to the exit"
    } else {
        val distance = kotlin.math.abs(move.deltaCells)
        "move $vehicleId $directionText $distance ${if (distance == 1) "space" else "spaces"}"
    }
    return "Clear Path ($remainingMoves moves): $instruction"
}

class GameScreen(
    private val level: LevelDefinition,
    private val carTextures: Map<String, Texture>,
    private val effectTextures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture>,
    private val pedestrianFrames: PedestrianFrameSet,
    private val audioManager: GameAudioManager,
    private val uiTextures: Map<String, Texture>,
    private val boosterInventory: BoosterInventoryRepository,
    private val coinWallet: CoinWalletRepository,
    private val optimalMoveCount: Int,
    private val preparedScenes: List<PreparedCityScene>,
    private val onPauseRequest: () -> Unit,
    private val onVictory: (LevelCompletionStats) -> Unit,
    private val uiSettings: UiSettingsRepository,
    private var dailyRunId: String = UUID.randomUUID().toString(),
    private val onVehicleExited: (String) -> Unit = {},
    private val onDailyChallenges: () -> Unit = {}
) : ScreenAdapter() {
    private val engine = PuzzleEngine(level)
    private val moveCounter = MoveCounter()
    private val tapExitController = TapExitController(engine)
    private val vehicleMovementController = VehicleMovementController(engine)
    private val victoryTrigger = LevelVictoryTrigger()
    private val clearanceTimer = ClearanceTimer()
    private val hintBudget = HintBudget()
    private var nextCollisionAttemptId = 0L
    private var lastCollisionFeedbackAttemptId: Long? = null
    private val worldCamera = OrthographicCamera()
    private val uiCamera = OrthographicCamera()
    private val viewport = ScreenViewport(worldCamera)
    private val uiViewport = ScreenViewport(uiCamera)
    private val pointerWorld = Vector3()
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: com.badlogic.gdx.graphics.g2d.BitmapFont
    private lateinit var boardRenderer: BoardRenderer
    private lateinit var effectsRenderer: VisualEffectsRenderer
    private lateinit var roadRenderer: RoadRenderer
    private lateinit var cityRenderer: CityDecorationRenderer
    private lateinit var pedestrianRenderer: PedestrianRenderer
    private lateinit var hud: GameHud
    private lateinit var layout: GameLayout
    private lateinit var uiLayout: GameUiLayout
    private lateinit var controls: GameControlsLayout
    private lateinit var worldProjection: WorldProjection

    private var state: BoardState = engine.initialState
    private val undoHistory = MoveUndoHistory()
    private val renderPositions = engine.vehicles.associate { vehicle ->
        vehicle.id to RenderPosition(0f, 0f)
    }.toMutableMap()
    private val hiddenVehicleIds = mutableSetOf<String>()
    private val notifiedVehicleExitIds = mutableSetOf<String>()
    private val exitDrives = linkedMapOf<String, ActiveExit>()
    private val activeExitRenderOrder = mutableListOf<ActiveExit>()
    private val activeExitSafetyDrives = mutableListOf<ActiveExitDrive>()
    private val activeExitMotions = mutableListOf<ExitMotion>()
    private var warningWalkerIndex: Int? = null
    private val exitDriveYieldCheck: (ActiveExitDrive, DrivePose) -> Boolean = { drive, pose ->
        val walkerIndex = pedestrianRenderer.walkerNearVehicle(pose, drive.vehicle, layout.cellSize)
        if (walkerIndex != null) warningWalkerIndex = walkerIndex
        drive.pedestrianCrossing?.let(pedestrianRenderer::isCrossingOccupied) == true
    }
    private val collisionShake = VehicleCollisionShake()
    private val elasticObstacleResponse = ElasticObstacleResponse()
    private val winVisible: Boolean
        get() = victoryTrigger.isTriggered
    private var screenPaused = false
    private var hintText: String? = null
    private var vehicleHint: VehicleHint? = null
    private var hintTimer = 0f
    private var clearPathActive = false
    private var clearPathDirty = false
    private var slowMotionRemaining = 0f
    private var victoryNotificationPending = false
    private var experiencedObstructionOrRollback = false
    private var screenFadeElapsed = 0f
    private val transitionShade = Color(0f, 0f, 0f, 1f)
    private var pressedControl: GameControl? = null
    private var pressedControlInside = false
    private var selectedHudFeature: GameplayHudFeature? = null
    private var transitionHudFeature: GameplayHudFeature? = null
    private var hudPopupTransitionProgress = 0f
    private var popupMessage: String? = null
    private var popupTouchAction: PopupTouchAction? = null
    private var modalTouchCaptured = false
    private var gameInput: GameInput? = null
    private val hintExecutor: ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "hint-solver").apply { isDaemon = true }
        }
    @Volatile
    private var hintGeneration = 0L
    private var hintSearchState: BoardState? = null
    private var appliedDeveloperConfig: DeveloperScreenUiConfig? = null
    private var developerConfigInitialized = false

    init {
        require(optimalMoveCount > 0) { "A playable level must have a positive optimal move count." }
    }

    override fun show() {
        screenPaused = false
        screenFadeElapsed = 0f
        audioManager.playMusic(MusicTrack.GAMEPLAY)
        if (!::batch.isInitialized) {
            batch = SpriteBatch()
            shapes = ShapeRenderer()
            Gdx.gl.glEnable(GL20.GL_BLEND)
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            font = GameFont.create()
            font.data.setScale(GameFont.atlasScale(0.92f))
            roadRenderer = RoadRenderer(shapes)
            effectsRenderer = VisualEffectsRenderer(batch, effectTextures)
            cityRenderer = CityDecorationRenderer(batch, environmentTextures, shapes)
            pedestrianRenderer = PedestrianRenderer(batch, pedestrianFrames, shapes, font)
            boardRenderer = BoardRenderer(shapes, batch, carTextures)
            viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
            uiViewport.unitsPerPixel = viewport.unitsPerPixel
            hud = GameHud(batch, shapes, font, uiTextures, uiViewport.unitsPerPixel)
            resize(Gdx.graphics.width, Gdx.graphics.height)
        }
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.ESCAPE, true)
        val input = gameInput ?: GameInput().also { gameInput = it }
        Gdx.input.inputProcessor = input
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        uiViewport.update(width, height, true)
        val preparedScene = preparedScenes.firstOrNull {
            it.pixelWidth == width && it.pixelHeight == height
        } ?: CityDecorationLayout.prepare(
            level,
            width,
            height,
            Gdx.graphics.density.coerceAtLeast(1f)
        )
        layout = preparedScene.layout
        uiLayout = GameUiLayout.create(layout, Gdx.graphics.density.coerceAtLeast(1f))
        controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val sceneProjection = preparedScene.projection
        worldProjection = sceneProjection.translatedVertically(
            -layout.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
        )
        val decorations = cityRenderer.resize(
            level,
            layout,
            sceneProjection,
            preparedScene.roadBounds,
            preparedScene.placements
        )
        pedestrianRenderer.resize(level, layout, uiLayout, decorations, worldProjection)
        val worldMatrix = viewport.camera.combined.cpy().mul(worldProjection.matrix())
        val sceneMatrix = viewport.camera.combined.cpy().mul(sceneProjection.matrix())
        boardRenderer.projection = worldMatrix
        roadRenderer.projection = worldMatrix
        roadRenderer.backgroundProjection = viewport.camera.combined
        cityRenderer.projection = sceneMatrix
        cityRenderer.backgroundProjection = viewport.camera.combined
        pedestrianRenderer.projection = worldMatrix
        pedestrianRenderer.uiProjection = uiViewport.camera.combined
        if (::effectsRenderer.isInitialized) {
            effectsRenderer.projection = worldMatrix
            effectsRenderer.uiProjection = uiViewport.camera.combined
            effectsRenderer.resize(layout)
        }
        shapes.projectionMatrix = worldMatrix
        batch.projectionMatrix = worldMatrix
        roadRenderer.resize(level, layout, worldProjection)
        appliedDeveloperConfig = DeveloperUiConfigContext.current?.screen("gameplay")
        developerConfigInitialized = true
    }

    override fun render(delta: Float) {
        val graphicsWidth = Gdx.graphics.width
        val graphicsHeight = Gdx.graphics.height
        val developerConfig = DeveloperUiConfigContext.current?.screen("gameplay")
        if (!developerConfigInitialized || developerConfig != appliedDeveloperConfig) {
            resize(graphicsWidth, graphicsHeight)
        }
        if (needsViewportRefresh(viewport.screenWidth, viewport.screenHeight, graphicsWidth, graphicsHeight)) {
            resize(graphicsWidth, graphicsHeight)
        }
        val dt = delta.coerceAtMost(0.05f)
        updateAnimation(dt)
        advanceHudPopupTransition(dt)
        if (!screenPaused) clearanceTimer.advance(dt, winVisible)

        val backgroundColor = developerConfig?.backgroundColor?.let(Color::valueOf)
            ?: Color(0.94f, 0.97f, 1f, 1f)
        Gdx.gl.glClearColor(backgroundColor.r, backgroundColor.g, backgroundColor.b, backgroundColor.a)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        roadRenderer.update(dt)
        drawGameplayBackground()
        roadRenderer.drawRiverFlow()
        sortActiveExitRenderOrder()
        roadRenderer.drawDepartureConnections()
        pedestrianRenderer.update(
            dt,
            screenPaused || winVisible,
            activeExitRenderOrder
                .filter {
                    !it.sequence.isReturningToParking &&
                        it.isOnPedestrianCrossing &&
                        !pedestrianRenderer.isCrossingOccupied(it.pedestrianCrossing)
                }
                .map { it.pedestrianObstacle }
        )
        pedestrianRenderer.draw()
        hiddenVehicleIds.clear()
        engine.vehicles.forEach { vehicle ->
            if (engine.isVehicleCleared(state, vehicle.id) || vehicle.id in exitDrives) {
                hiddenVehicleIds += vehicle.id
            }
        }
        boardRenderer.draw(
            level = level,
            layout = layout,
            positions = renderedPositions(),
            hiddenVehicleIds = hiddenVehicleIds,
            collisionShake = collisionShake,
            elasticObstacleResponse = elasticObstacleResponse,
            hint = vehicleHint,
            selectedVehicleId = vehicleMovementController.activeVehicleId
        )
        effectsRenderer.decorativeEffectsEnabled =
            uiSettings.settings.particleEffectsEnabled && !uiSettings.isReducedMotionEnabled()
        effectsRenderer.draw(
            layout = layout,
            driveMotions = activeExitMotions
        )
        var activeIndex = 0
        while (activeIndex < activeExitRenderOrder.size) {
            val active = activeExitRenderOrder[activeIndex]
            boardRenderer.drawExitingVehicle(
                level,
                active.vehicleId,
                layout.cellSize,
                active.sequence.pose,
                collisionShake = collisionShake
            )
            activeIndex++
        }
        pedestrianRenderer.drawDialogue()
        batch.projectionMatrix = uiViewport.camera.combined
        shapes.projectionMatrix = uiViewport.camera.combined
        val reducedMotion = uiSettings.isReducedMotionEnabled()
        hud.setDecorativeMotionEnabled(!reducedMotion)
        hud.draw(
            level.id,
            moveCounter.moves,
            layout,
            controls,
            hintText,
            engine.clearedVehicleCount(state),
            engine.vehicles.size,
            undoEnabled = canUndoLastMove(),
            pressedControl = pressedControl.takeIf { pressedControlInside },
            uiScale = uiSettings.settings.uiScale,
            hintsRemaining = hintBudget.remaining,
            clearPathCharges = boosterInventory.count(BoosterType.CLEAR_PATH),
            slowMotionCharges = boosterInventory.count(BoosterType.SLOW_MOTION),
            delta = dt,
            coinBalance = coinWallet.balance,
            selectedFeature = selectedHudFeature ?: transitionHudFeature,
            popupContent = (selectedHudFeature ?: transitionHudFeature)?.let(::popupContent),
            clearPathActive = clearPathActive,
            slowMotionActive = slowMotionRemaining > 0f
        )
        if (winVisible) {
            hud.drawWinOverlay(completionStats(), layout, uiLayout)
            effectsRenderer.drawVictoryCelebration(uiLayout)
        }
        publishGameplayAccessibility()
        screenFadeElapsed = (screenFadeElapsed + dt).coerceAtMost(SCREEN_FADE_DURATION_SECONDS)
        val fadeAlpha = if (reducedMotion) {
            0f
        } else {
            screenFadeOverlayAlpha(screenFadeElapsed)
        }

        if (fadeAlpha > 0f) {
            transitionShade.a = fadeAlpha
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = transitionShade
            shapes.rect(0f, 0f, uiViewport.worldWidth, uiViewport.worldHeight)
            shapes.end()
        }
        if (victoryNotificationPending) {
            victoryNotificationPending = false
            onVictory(completionStats())
        }
    }

    private fun publishGameplayAccessibility() {
        val controlsForHud = GameHudLayout.create(layout, controls)
        val accessibleControls = mutableListOf<ScreenAccessibilityControl>()
        val selectedFeature = selectedHudFeature ?: transitionHudFeature
        if (selectedFeature != null) {
            val popup = popupLayout()
            val content = popupContent(selectedFeature)
            accessibleControls += ScreenAccessibilityControl(
                label = "${selectedFeature.title}. ${selectedFeature.description}. " +
                    "Cost: ${content.costLabel}. Available: ${content.availableLabel}.",
                bounds = popup.panel,
                role = AccessibilityControlRole.TEXT
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Use ${selectedFeature.title}",
                bounds = popup.useButton,
                enabled = selectedHudFeature != null &&
                    hudPopupTransitionProgress >= HUD_POPUP_TRANSITION_COMPLETE &&
                    content.useEnabled
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Close ${selectedFeature.title} details",
                bounds = popup.closeButton,
                enabled = selectedHudFeature != null &&
                    hudPopupTransitionProgress >= HUD_POPUP_TRANSITION_COMPLETE
            )
        } else if (winVisible) {
            accessibleControls += ScreenAccessibilityControl(
                label = "Level complete. ${engine.clearedVehicleCount(state)} of ${engine.vehicles.size} cars cleared.",
                bounds = gameplayBoardBounds(),
                role = AccessibilityControlRole.TEXT
            )
        } else {
            accessibleControls += ScreenAccessibilityControl(
                label = "Pause game",
                bounds = controlsForHud.pauseButton
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Restart level",
                bounds = controlsForHud.restartButton
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Moves ${moveCounter.moves}",
                bounds = controlsForHud.movePanel,
                role = AccessibilityControlRole.TEXT
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Level ${com.traffic.escape.compat.ui.formatLevelNumber(level.id)}",
                bounds = controlsForHud.levelPanel,
                role = AccessibilityControlRole.TEXT
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Cars cleared ${engine.clearedVehicleCount(state)} of ${engine.vehicles.size}",
                bounds = controlsForHud.carsPanel,
                role = AccessibilityControlRole.TEXT
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Undo details",
                bounds = controlsForHud.undoButton,
                enabled = canUndoLastMove()
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Clear Path details, ${boosterInventory.count(BoosterType.CLEAR_PATH)} charges",
                bounds = controlsForHud.clearPathButton,
                enabled = true
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Slow Motion details, ${boosterInventory.count(BoosterType.SLOW_MOTION)} charges",
                bounds = controlsForHud.slowMotionButton,
                enabled = slowMotionRemaining <= 0f
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Hint details, ${hintBudget.remaining} free uses remaining",
                bounds = controlsForHud.hintButton,
                enabled = true
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Coin balance ${coinWallet.balance}; Daily Challenges",
                bounds = controlsForHud.coinPlus,
                enabled = isCoinPlusInteractive()
            )
            accessibleControls += ScreenAccessibilityControl(
                label = "Puzzle board. Tap a vehicle, then drag it along its lane to clear the exit.",
                bounds = gameplayBoardBounds(),
                role = AccessibilityControlRole.TEXT
            )
            hintText?.let { message ->
                val hintBounds = com.traffic.escape.compat.ui.hintMessageBounds(layout)
                accessibleControls += ScreenAccessibilityControl(
                    label = "Hint: $message",
                    bounds = hintBounds,
                    role = AccessibilityControlRole.TEXT
                )
            }
        }
        ScreenAccessibilityRegistry.publish(
            accessibleControls,
            uiViewport.worldWidth,
            uiViewport.worldHeight
        )
    }

    private fun gameplayBoardBounds(): UiBounds =
        UiBounds(
            layout.boardLeft,
            layout.boardBottom - layout.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
            layout.boardWidth,
            layout.boardHeight
        )

    private fun drawGameplayBackground() {
        val texture = uiTextures[GAMEPLAY_BACKGROUND_PATH]
            ?: error("No loaded UI texture is mapped to '$GAMEPLAY_BACKGROUND_PATH'.")
        batch.projectionMatrix = uiViewport.camera.combined
        batch.begin()
        batch.color = Color.WHITE
        batch.draw(texture, 0f, 0f, uiViewport.worldWidth, uiViewport.worldHeight)
        batch.end()
    }

    override fun hide() {
        screenPaused = true
        gameInput?.cancelGesture()
        detachInputProcessor()
        collisionShake.reset()
    }

    override fun pause() {
        screenPaused = true
        gameInput?.cancelGesture()
        collisionShake.reset()
    }

    override fun resume() {
        gameInput?.cancelGesture()
        screenPaused = false
    }

    override fun dispose() {
        gameInput?.cancelGesture()
        vehicleMovementController.reset()
        exitDrives.keys.toList().forEach(audioManager::stopVehicleDrivingSound)
        hintGeneration++
        hintExecutor.shutdownNow()
        if (::font.isInitialized) font.dispose()
        if (::cityRenderer.isInitialized) cityRenderer.dispose()
        if (::boardRenderer.isInitialized) boardRenderer.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
    }

    private fun updateAnimation(delta: Float) {
        val stateBeforeUpdate = state
        collisionShake.advance(delta)
        elasticObstacleResponse.advance(delta)
        if (!screenPaused) {
            vehicleMovementController.advance(delta)?.let(::completeVehicleMotion)
        }
        warningWalkerIndex = null
        if (activeExitSafetyDrives.isNotEmpty()) {
            ExitDriveSafety.advance(
                activeExitSafetyDrives,
                delta,
                layout.cellSize,
                exitDriveYieldCheck
            )
        }
        pedestrianRenderer.setWarningWalker(warningWalkerIndex)
        var activeIndex = 0
        while (activeIndex < activeExitRenderOrder.size) {
            val active = activeExitRenderOrder[activeIndex]
            val vehicleId = active.vehicleId
            if (active.sequence.hasReturnedToParking) {
                experiencedObstructionOrRollback = true
                state = tapExitController.cancelExit(state, vehicleId)
                moveCounter.restore((moveCounter.moves - 1).coerceAtLeast(0))
                effectsRenderer.clearExitVehicle(vehicleId)
                collisionShake.clearVehicle(vehicleId)
                removeActiveExit(active)
                continue
            }
            if (active.sequence.hasLeftParking && !active.parkingCleared) {
                state = tapExitController.markDeparting(state, vehicleId)
                active.parkingCleared = true
            }
            if (active.sequence.isComplete) {
                if (!active.sequence.path.isSpriteOutsideViewport(
                        active.sequence.pose,
                        active.spriteFit.width,
                        active.spriteFit.height,
                        worldProjection,
                        layout.screenWidth,
                        layout.screenHeight
                    )
                ) {
                    active.sequence.advanceBeyondDestination(delta)
                    activeIndex++
                    continue
                }
                check(active.parkingCleared) {
                    "Vehicle '$vehicleId' completed its route without clearing the parking area."
                }
                effectsRenderer.clearExitVehicle(vehicleId)
                collisionShake.clearVehicle(vehicleId)
                state = tapExitController.completeExit(state, vehicleId)
                undoHistory.clear()
                if (notifiedVehicleExitIds.add(vehicleId)) {
                    audioManager.play(AudioCue.VEHICLE_EXIT)
                    onVehicleExited("$dailyRunId-exit-$vehicleId")
                }
                removeActiveExit(active)
                continue
            }
            activeIndex++
        }
        refreshActiveExitVisuals()
        if (victoryTrigger.tryTrigger(
                levelComplete = engine.isLevelComplete(state),
                hasActiveDepartures = activeExitRenderOrder.isNotEmpty()
            )
        ) {
            clearPathActive = false
            clearPathDirty = false
            vehicleHint = null
            hintText = null
            hintTimer = 0f
            audioManager.play(AudioCue.VICTORY)
            audioManager.playMusic(MusicTrack.VICTORY)
            victoryNotificationPending = true
        }
        val effectDelta = visualEffectDelta(delta, slowMotionRemaining > 0f)
        effectsRenderer.update(effectDelta, activeExitMotions, winVisible)
        slowMotionRemaining = (slowMotionRemaining - delta).coerceAtLeast(0f)
        if (state != stateBeforeUpdate && clearPathActive) clearPathDirty = true
        refreshClearPathIfReady()
        hintTimer = (hintTimer - delta).coerceAtLeast(0f)
        if (hintTimer == 0f && !clearPathActive) {
            hintText = null
            vehicleHint = null
        }
    }

    private fun detachInputProcessor() {
        val input = gameInput ?: return
        when (val current = Gdx.input.inputProcessor) {
            input -> Gdx.input.inputProcessor = null
            is InputMultiplexer -> {
                current.removeProcessor(input)
                if (current.processors.size == 0) Gdx.input.inputProcessor = null
            }
        }
    }

    private fun completionStats() = LevelCompletionStats(
        moves = moveCounter.moves,
        elapsedTimeMillis = clearanceTimer.elapsedMillis(),
        carsCleared = engine.clearedVehicleCount(state),
        withoutObstructionOrRollback = !experiencedObstructionOrRollback
    )

    private fun renderedPositions(): Map<String, RenderPosition> {
        engine.vehicles.forEachIndexed { index, vehicle ->
            val position = state.positions[index]
            val renderPosition = renderPositions.getValue(vehicle.id)
            renderPosition.row = position.row.toFloat()
            renderPosition.column = position.column.toFloat()
        }
        vehicleMovementController.poses().forEach { pose ->
            val renderPosition = renderPositions.getValue(pose.vehicleId)
            renderPosition.row = pose.row
            renderPosition.column = pose.column
        }
        return renderPositions
    }

    private fun screenToWorld(screenX: Int, screenY: Int): Vector3 {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        return viewport.unproject(pointerWorld)
    }

    private fun screenToUi(screenX: Int, screenY: Int): Vector3 {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        return uiViewport.unproject(pointerWorld)
    }

    private fun isCoinPlusInteractive(): Boolean {
        val panel = GameHudLayout.create(layout, controls).coinBalance
        return activeExitRenderOrder.none { active ->
            val bounds = TransformedSpriteBounds.calculate(
                active.sequence.pose,
                active.spriteFit.width,
                active.spriteFit.height,
                worldProjection
            )
            bounds.left < panel.right && bounds.right > panel.left &&
                bounds.bottom < panel.top && bounds.top > panel.bottom
        }
    }

    private fun activeGameControlAt(x: Float, y: Float): GameControl? {
        val coinPlus = GameHudLayout.create(layout, controls).coinPlus
        if (isCoinPlusInteractive() && coinPlus.contains(x, y)) return GameControl.DailyChallenges
        return controls.activeControlAt(x, y)
    }

    private fun resetLevel() {
        dismissFeaturePopup()
        dailyRunId = UUID.randomUUID().toString()
        notifiedVehicleExitIds.clear()
        experiencedObstructionOrRollback = false
        hintGeneration++
        hintSearchState = null
        hintBudget.refill()
        exitDrives.keys.toList().forEach(audioManager::stopVehicleDrivingSound)
        state = engine.initialState
        undoHistory.clear()
        vehicleMovementController.reset()
        moveCounter.reset()
        nextCollisionAttemptId = 0L
        lastCollisionFeedbackAttemptId = null
        clearanceTimer.reset()
        tapExitController.reset()
        exitDrives.clear()
        activeExitRenderOrder.clear()
        activeExitSafetyDrives.clear()
        activeExitMotions.clear()
        warningWalkerIndex = null
        collisionShake.reset()
        elasticObstacleResponse.reset()
        victoryTrigger.reset()
        victoryNotificationPending = false
        hintText = null
        vehicleHint = null
        hintTimer = 0f
        clearPathActive = false
        clearPathDirty = false
        slowMotionRemaining = 0f
        effectsRenderer.reset()
    }

    fun restartFromPause() {
        resetLevel()
    }

    private fun requestHint() {
        if (winVisible || engine.isLevelComplete(state)) {
            hintText = "Level already cleared"
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        if (exitDrives.isNotEmpty() || vehicleMovementController.activeVehicleId != null) {
            hintText = "Wait for cars to stop"
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        if (hintSearchState == state) {
            hintText = "Finding hint..."
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        clearPathActive = false
        clearPathDirty = false
        requestHintPlan(HintPurpose.SINGLE_HINT)
    }

    fun activateClearPathBooster() {
        if (winVisible || engine.isLevelComplete(state)) {
            hintText = "Level already cleared"
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        if (exitDrives.isNotEmpty() || vehicleMovementController.activeVehicleId != null) {
            hintText = "Wait for cars to stop"
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        if (clearPathActive) {
            clearPathDirty = true
            refreshClearPathIfReady()
            return
        }
        requestHintPlan(HintPurpose.CLEAR_PATH)
    }

    fun activateSlowMotionBooster() {
        if (slowMotionRemaining > 0f) {
            hintText = "Slow Motion is already active"
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        if (!boosterInventory.consume(BoosterType.SLOW_MOTION)) {
            when (coinWallet.spend(CoinPurchase.SLOW_MOTION, UUID.randomUUID().toString())) {
                CoinSpendResult.SPENT, CoinSpendResult.ALREADY_PROCESSED -> Unit
                CoinSpendResult.INSUFFICIENT_FUNDS -> {
                    hintText = "Need ${coinWallet.cost(CoinPurchase.SLOW_MOTION)} coins for Slow Motion"
                    hintTimer = HINT_DISPLAY_SECONDS
                    return
                }
            }
        }
        slowMotionRemaining = SLOW_MOTION_DURATION_SECONDS
        audioManager.play(AudioCue.BOOSTER_ACTIVATION)
        hintText = "Visual effects slowed for 8 seconds"
        hintTimer = HINT_DISPLAY_SECONDS
    }

    private fun requestHintPlan(purpose: HintPurpose) {
        if (hintSearchState == state) {
            hintText = "Finding hint..."
            vehicleHint = null
            hintTimer = HINT_DISPLAY_SECONDS
            return
        }
        val generation = ++hintGeneration
        val requestedState = state
        hintSearchState = requestedState
        vehicleHint = null
        hintText = if (purpose == HintPurpose.CLEAR_PATH) "Finding clear path..." else "Finding hint..."
        hintTimer = HINT_DISPLAY_SECONDS
        hintExecutor.execute {
            val result = HintPlanner().plan(level, requestedState)
            Gdx.app.postRunnable {
                if (generation != hintGeneration) return@postRunnable
                if (hintSearchState == requestedState) hintSearchState = null
                if (screenPaused || winVisible || requestedState != state) {
                    if (clearPathActive) clearPathDirty = true
                    return@postRunnable
                }
                hintTimer = HINT_DISPLAY_SECONDS
                when (result) {
                    is HintPlan.Suggested -> {
                        val activatingClearPath = purpose == HintPurpose.CLEAR_PATH && !clearPathActive
                        if (purpose == HintPurpose.SINGLE_HINT) {
                            if (hintBudget.remaining > 0) {
                                hintBudget.consume()
                            } else {
                                when (coinWallet.spend(CoinPurchase.HINT, UUID.randomUUID().toString())) {
                                    CoinSpendResult.SPENT, CoinSpendResult.ALREADY_PROCESSED -> Unit
                                    CoinSpendResult.INSUFFICIENT_FUNDS -> {
                                        hintText = "Need ${coinWallet.cost(CoinPurchase.HINT)} coins for a hint"
                                        vehicleHint = null
                                        return@postRunnable
                                    }
                                }
                            }
                        }
                        if (activatingClearPath &&
                            !boosterInventory.consume(BoosterType.CLEAR_PATH)
                        ) {
                            when (coinWallet.spend(CoinPurchase.CLEAR_PATH, UUID.randomUUID().toString())) {
                                CoinSpendResult.SPENT, CoinSpendResult.ALREADY_PROCESSED -> Unit
                                CoinSpendResult.INSUFFICIENT_FUNDS -> {
                                    hintText = "Need ${coinWallet.cost(CoinPurchase.CLEAR_PATH)} coins for Clear Path"
                                    vehicleHint = null
                                    return@postRunnable
                                }
                            }
                        }
                        if (purpose == HintPurpose.CLEAR_PATH) {
                            clearPathActive = true
                            if (activatingClearPath) audioManager.play(AudioCue.BOOSTER_ACTIVATION)
                        }
                        vehicleHint = VehicleHint(result.move.vehicleId, result.direction)
                        hintText = if (purpose == HintPurpose.CLEAR_PATH) {
                            clearPathStepMessage(
                                result.remainingMoves,
                                result.move.vehicleId,
                                result.direction,
                                result.move
                            )
                        } else {
                            clearPathStepMessage(
                                result.remainingMoves,
                                result.move.vehicleId,
                                result.direction,
                                result.move
                            ).removePrefix("Clear Path (${result.remainingMoves} moves): ")
                                .replaceFirstChar(Char::uppercase)
                        }
                    }
                    HintPlan.AlreadySolved -> {
                        clearPathActive = false
                        clearPathDirty = false
                        hintText = "Level already cleared"
                    }
                    is HintPlan.Unavailable -> {
                        if (purpose == HintPurpose.CLEAR_PATH) {
                            clearPathActive = false
                            clearPathDirty = false
                        }
                        hintText = when (result.reason) {
                            HintUnavailableReason.UNSOLVABLE -> "No solution found"
                            HintUnavailableReason.SEARCH_LIMIT -> "Hint search limit reached"
                            HintUnavailableReason.INVALID_BOARD -> "Hint unavailable"
                        }
                    }
                }
            }
        }
    }

    private fun refreshClearPathIfReady() {
        if (!clearPathActive || !clearPathDirty || hintSearchState != null ||
            exitDrives.isNotEmpty() || vehicleMovementController.activeVehicleId != null || winVisible
        ) return
        clearPathDirty = false
        requestHintPlan(HintPurpose.CLEAR_PATH)
    }

    private fun completeVehicleMotion(completion: com.traffic.escape.compat.engine.VehicleMotionCompletion) {
        completion.move?.let { move ->
            when (val applied = engine.applyMove(state, move)) {
                is com.traffic.escape.compat.engine.MoveResult.Success -> {
                    undoHistory.record(
                        applied,
                        state,
                        moveCounter.moves,
                        exitRequested = completion.exitRequested,
                        isValidState = engine::isValidState
                    )
                    state = applied.state
                    if (!completion.exitRequested) {
                        moveCounter.record(applied)
                        audioManager.play(AudioCue.VEHICLE_MOVED)
                    }
                }
                is com.traffic.escape.compat.engine.MoveResult.Failure -> {
                    error("Vehicle movement controller generated an illegal move: ${applied.reason}")
                }
            }
        }
        if (completion.exitRequested) {
            startVehicleExit(completion.vehicleId, completion.exitDirection)
        }
    }

    private fun canUndoLastMove(): Boolean =
        undoIsAllowed(
            hasValidHistory = undoHistory.peekLast()?.state?.let(engine::isValidState) == true,
            hasActiveExit = exitDrives.isNotEmpty(),
            hasActiveMovement = vehicleMovementController.activeVehicleId != null,
            levelComplete = winVisible
        )

    private fun undoLastMove() {
        if (!canUndoLastMove()) return
        val previous = undoHistory.takeLast(engine::isValidState) ?: return
        hintGeneration++
        hintSearchState = null
        state = previous.state
        moveCounter.restore(previous.moves)
        vehicleMovementController.reset()
        hintText = null
        vehicleHint = null
        hintTimer = 0f
    }

    private fun popupContent(feature: GameplayHudFeature): GameplayHudPopupContent {
        val clearPathCharges = boosterInventory.count(BoosterType.CLEAR_PATH)
        val slowMotionCharges = boosterInventory.count(BoosterType.SLOW_MOTION)
        val canStartAction = !winVisible &&
            !engine.isLevelComplete(state) &&
            exitDrives.isEmpty() &&
            vehicleMovementController.activeVehicleId == null &&
            hintSearchState == null
        val availability = when (feature) {
            GameplayHudFeature.UNDO -> {
                val canUndo = canUndoLastMove()
                PopupAvailability("FREE", if (canUndo) "READY" else "UNAVAILABLE", canUndo, 0)
            }
            GameplayHudFeature.CLEAR_PATH -> {
                val usesCharge = clearPathCharges > 0 || clearPathActive
                val price = coinWallet.cost(CoinPurchase.CLEAR_PATH)
                val cost = if (usesCharge) 0 else price
                PopupAvailability(
                    "$price COINS",
                    if (clearPathActive) "ACTIVE" else "$clearPathCharges CHARGES",
                    canStartAction && (usesCharge || coinWallet.balance >= cost),
                    cost
                )
            }
            GameplayHudFeature.SLOW_MOTION -> {
                val usesCharge = slowMotionCharges > 0
                val price = coinWallet.cost(CoinPurchase.SLOW_MOTION)
                val cost = if (usesCharge) 0 else price
                PopupAvailability(
                    "$price COINS",
                    if (slowMotionRemaining > 0f) "ACTIVE" else "$slowMotionCharges CHARGES",
                    canStartAction && slowMotionRemaining <= 0f &&
                        (usesCharge || coinWallet.balance >= cost),
                    cost
                )
            }
            GameplayHudFeature.HINT -> {
                val usesCharge = hintBudget.remaining > 0
                val price = coinWallet.cost(CoinPurchase.HINT)
                val cost = if (usesCharge) 0 else price
                PopupAvailability(
                    "$price COINS",
                    "${hintBudget.remaining} FREE USES",
                    canStartAction && (usesCharge || coinWallet.balance >= cost),
                    cost
                )
            }
        }
        val message = popupMessage ?: when {
            !availability.useEnabled && availability.requiredCost > 0 &&
                coinWallet.balance < availability.requiredCost ->
                "Need ${availability.requiredCost} coins"
            feature == GameplayHudFeature.UNDO && !availability.useEnabled -> "No valid move to undo"
            feature == GameplayHudFeature.SLOW_MOTION && slowMotionRemaining > 0f ->
                "Slow Motion is already active"
            !canStartActionFor(feature) -> "Wait for cars to stop"
            else -> null
        }
        return GameplayHudPopupContent(
            feature = feature,
            costLabel = availability.costLabel,
            availableLabel = availability.availableLabel,
            useEnabled = availability.useEnabled,
            iconBadgeCount = when (feature) {
                GameplayHudFeature.UNDO -> null
                GameplayHudFeature.CLEAR_PATH -> clearPathCharges.takeIf { it > 0 }
                GameplayHudFeature.SLOW_MOTION -> slowMotionCharges.takeIf { it > 0 }
                GameplayHudFeature.HINT -> hintBudget.remaining
            },
            message = message
        )
    }

    private data class PopupAvailability(
        val costLabel: String,
        val availableLabel: String,
        val useEnabled: Boolean,
        val requiredCost: Int
    )

    private fun canStartActionFor(feature: GameplayHudFeature): Boolean =
        feature == GameplayHudFeature.UNDO ||
            (!winVisible &&
                !engine.isLevelComplete(state) &&
                exitDrives.isEmpty() &&
                vehicleMovementController.activeVehicleId == null &&
                hintSearchState == null)

    private fun popupLayout(): GameplayHudPopupLayout {
        return GameplayHudPopupLayout.create(
            layout.screenWidth,
            layout.screenHeight,
            gameplayBoardBounds().top,
            controls.topHud.bottom
        )
    }

    private fun openFeaturePopup(control: GameControl) {
        val feature = GameplayHudFeature.fromControl(control) ?: return
        selectedHudFeature = feature
        transitionHudFeature = feature
        popupMessage = null
    }

    private fun dismissFeaturePopup() {
        selectedHudFeature = null
        popupMessage = null
    }

    private fun advanceHudPopupTransition(delta: Float) {
        val target = if (selectedHudFeature != null) 1f else 0f
        val step = (delta / HUD_POPUP_TRANSITION_DURATION_SECONDS).coerceAtLeast(0f)
        hudPopupTransitionProgress = if (target > hudPopupTransitionProgress) {
            (hudPopupTransitionProgress + step).coerceAtMost(target)
        } else {
            (hudPopupTransitionProgress - step).coerceAtLeast(target)
        }
        if (selectedHudFeature == null &&
            hudPopupTransitionProgress <= 0f
        ) {
            transitionHudFeature = null
        }
    }

    private fun activateSelectedFeature() {
        val feature = selectedHudFeature ?: return
        val content = popupContent(feature)
        if (!content.useEnabled) {
            popupMessage = content.message ?: "This feature is not available right now"
            return
        }
        when (feature) {
            GameplayHudFeature.UNDO -> {
                audioManager.play(AudioCue.BUTTON_CLICK)
                dismissFeaturePopup()
                undoLastMove()
            }
            GameplayHudFeature.CLEAR_PATH -> {
                audioManager.play(AudioCue.BUTTON_CLICK)
                dismissFeaturePopup()
                activateClearPathBooster()
            }
            GameplayHudFeature.SLOW_MOTION -> {
                audioManager.play(AudioCue.BUTTON_CLICK)
                dismissFeaturePopup()
                activateSlowMotionBooster()
            }
            GameplayHudFeature.HINT -> {
                audioManager.play(AudioCue.BUTTON_CLICK)
                dismissFeaturePopup()
                requestHint()
            }
        }
    }

    private fun startVehicleExit(vehicleId: String, requestedDirection: Int?) {
        when (val result = tapExitController.tap(state, vehicleId, requestedDirection)) {
            is TapExitResult.Started -> {
                val vehicle = engine.vehicles.first { it.id == vehicleId }
                val position = state.positions[engine.vehicles.indexOf(vehicle)]
                val path = ExitDrivePath.create(
                    level,
                    layout,
                    result.exit,
                    vehicle,
                    position,
                    worldProjection
                )
                val applied = engine.applyMove(state, result.move)
                check(applied is com.traffic.escape.compat.engine.MoveResult.Success) {
                    "Tap controller accepted an exit move the engine rejected."
                }
                // Keep occupancy until the departure animation clears the parking area.
                moveCounter.record(applied)
                val sequence = ExitDriveSequence(path, layout.cellSize * DRIVE_SPEED_CELLS_PER_SECOND)
                val crossing = checkNotNull(
                    PedestrianLayout.crossingMarkings(level, layout, worldProjection)
                        .firstOrNull { it.exit == result.exit }
                ) {
                    "No pedestrian crossing was found for exit '${result.exit}'."
                }
                val active = ActiveExit(
                    vehicleId = vehicleId,
                    vehicle = vehicle,
                    sequence = sequence,
                    pedestrianCrossing = crossing,
                    spriteFit = VehicleSpriteLayout.fitForVehicle(
                        vehicle,
                        level.targetVehicleId,
                        layout.cellSize
                    ),
                    cellSize = layout.cellSize
                )
                audioManager.startVehicleDrivingSound(vehicleId)
                exitDrives[vehicleId] = active
                activeExitRenderOrder += active
                activeExitSafetyDrives += active.safetyDrive
                activeExitMotions += active.motion
            }
            is TapExitResult.Blocked -> {
                experiencedObstructionOrRollback = true
                collisionShake.start(vehicleId)
                audioManager.play(AudioCue.INVALID_MOVE)
                hintText = "Blocked by another vehicle"
                vehicleHint = null
                hintTimer = COLLISION_FEEDBACK_SECONDS
            }
            is TapExitResult.Waiting -> {
                collisionShake.start(vehicleId)
            }
            TapExitResult.Ignored -> Unit
        }
    }

    private fun recordVehicleImpact(
        impact: com.traffic.escape.compat.engine.VehicleMotionImpact,
        attemptId: Long
    ) {
        experiencedObstructionOrRollback = true
        if (lastCollisionFeedbackAttemptId == attemptId) return
        lastCollisionFeedbackAttemptId = attemptId
        collisionShake.startImpact(
            impact.movingVehicleId,
            impact.struckVehicleId,
            impact.normalX,
            impact.normalY
        )
        hintText = "Blocked by another vehicle"
        vehicleHint = null
        hintTimer = COLLISION_FEEDBACK_SECONDS
        impact.curbId?.let { curbSide ->
            val side = ExitSide.valueOf(curbSide.uppercase())
            val motionPose = vehicleMovementController.pose(impact.movingVehicleId) ?: return@let
            val alongEdge = when (side) {
                ExitSide.LEFT, ExitSide.RIGHT ->
                    layout.boardTop - (motionPose.row + 0.5f) * layout.cellSize
                ExitSide.TOP, ExitSide.BOTTOM ->
                    layout.boardLeft + (motionPose.column + 0.5f) * layout.cellSize
            }
            ParkingBoardGeometry.curbSegmentId(level, layout, side, alongEdge)?.let { segmentId ->
                elasticObstacleResponse.start(segmentId, impact.normalX, impact.normalY)
            }
        }
        audioManager.play(AudioCue.VEHICLE_BUMP)
    }

    private fun maximumVehicleSpeed(vehicle: Vehicle): Float =
        when (CarSpriteCatalog.skinFor(vehicle, level.targetVehicleId).type) {
            VehicleVisualType.COMPACT, VehicleVisualType.HATCHBACK, VehicleVisualType.SPORTS -> 1.8f
            VehicleVisualType.SEDAN -> 1.5f
            VehicleVisualType.TAXI -> 1.5f
            VehicleVisualType.SUV, VehicleVisualType.PICKUP -> 1.3f
            VehicleVisualType.VAN -> 1.1f
        }

    private enum class PopupTouchAction {
        NONE,
        DISMISS,
        USE
    }

    private inner class GameInput : InputAdapter() {
        private val pointerCapture = PointerCapture()
        private var dragVehicleId: String? = null
        private var dragStartAxisCoordinate = 0f
        private var dragMovementStarted = false
        private var collisionAttemptId = 0L
        private var completionActionPressed = false

        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (button != 0) return false
            if (pointerCapture.isCaptured) return true
            val uiPoint = screenToUi(screenX, screenY)
            val selectedFeature = selectedHudFeature
            val popupFeature = selectedFeature ?: transitionHudFeature
            if (popupFeature != null) {
                if (!pointerCapture.capture(pointer)) return true
                modalTouchCaptured = true
                popupTouchAction = if (
                    selectedFeature != null &&
                    hudPopupTransitionProgress >= HUD_POPUP_TRANSITION_COMPLETE
                ) {
                    popupTouchActionAt(uiPoint.x, uiPoint.y)
                } else {
                    PopupTouchAction.NONE
                }
                return true
            }
            val control = activeGameControlAt(uiPoint.x, uiPoint.y)
            if (control != null) {
                if (!pointerCapture.capture(pointer)) return true
                pressedControl = control
                pressedControlInside = true
                return true
            }
            val world = screenToWorld(screenX, screenY)
            if (winVisible) {
                if (uiLayout.containsCompletionAction(world.x, world.y)) {
                    pointerCapture.capture(pointer)
                    completionActionPressed = true
                }
                return true
            }
            if (engine.isLevelComplete(state)) return true
            if (vehicleMovementController.isDragging) return true
            val logical = worldProjection.unproject(world.x, world.y)
            val vehicleId = when (
                val target = resolveGameplayInputTarget(
                    control,
                    VehicleTouchGeometry.hitTest(engine, state, layout, logical.x, logical.y)
                )
            ) {
                is GameplayInputTarget.Vehicle -> target.vehicleId
                is GameplayInputTarget.Control, null -> return false
            }
            if (vehicleMovementController.isMoving(vehicleId)) return true
            if (!pointerCapture.capture(pointer)) return true
            val vehicle = engine.vehicles.first { it.id == vehicleId }
            if (vehicleMovementController.begin(state, vehicleId, maximumVehicleSpeed(vehicle))) {
                dragVehicleId = vehicleId
                dragStartAxisCoordinate = VehicleTouchGeometry.axisCoordinate(
                    vehicle,
                    layout,
                    logical.x,
                    logical.y
                )
                dragMovementStarted = false
                nextCollisionAttemptId++
                collisionAttemptId = nextCollisionAttemptId
            } else {
                pointerCapture.cancel()
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (!pointerCapture.isCaptured) return false
            if (!pointerCapture.owns(pointer)) return true
            if (modalTouchCaptured) return true
            val control = pressedControl
            if (control != null) {
                val uiPoint = screenToUi(screenX, screenY)
                pressedControlInside = activeGameControlAt(uiPoint.x, uiPoint.y) == control
                return true
            }
            if (completionActionPressed) return true
            val vehicleId = dragVehicleId ?: return false
            val vehicle = engine.vehicles.first { it.id == vehicleId }
            val world = screenToWorld(screenX, screenY)
            val logical = worldProjection.unproject(world.x, world.y)
            val delta = VehicleTouchGeometry.axisCoordinate(
                vehicle,
                layout,
                logical.x,
                logical.y
            ) - dragStartAxisCoordinate
            if (!dragMovementStarted && kotlin.math.abs(delta) >= DRAG_START_THRESHOLD_CELLS) {
                clearanceTimer.start()
                dragMovementStarted = true
            }
            vehicleMovementController.dragTo(state, delta)?.let {
                recordVehicleImpact(it, collisionAttemptId)
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (!pointerCapture.isCaptured) return false
            if (!pointerCapture.owns(pointer)) return true
            if (button != 0) {
                cancelGesture()
                return true
            }
            if (modalTouchCaptured) {
                val feature = selectedHudFeature
                val actionOnDown = popupTouchAction
                val actionOnUp = feature?.takeIf {
                    hudPopupTransitionProgress >= HUD_POPUP_TRANSITION_COMPLETE
                }?.let {
                    val uiPoint = screenToUi(screenX, screenY)
                    popupTouchActionAt(uiPoint.x, uiPoint.y)
                }
                clearGestureState()
                if (actionOnDown == PopupTouchAction.DISMISS && actionOnUp == PopupTouchAction.DISMISS) {
                    dismissFeaturePopup()
                } else if (actionOnDown == PopupTouchAction.USE && actionOnUp == PopupTouchAction.USE) {
                    activateSelectedFeature()
                }
                return true
            }
            val control = pressedControl
            if (control != null) {
                val uiPoint = screenToUi(screenX, screenY)
                val shouldActivate = activeGameControlAt(uiPoint.x, uiPoint.y) == control
                clearGestureState()
                if (shouldActivate) {
                    if (control != GameControl.Undo || canUndoLastMove()) {
                        uiSettings.vibrateIfEnabled()
                    }
                    handleControlTouch(control)
                }
                return true
            }
            if (completionActionPressed) {
                val world = screenToWorld(screenX, screenY)
                val shouldActivate = uiLayout.containsCompletionAction(world.x, world.y)
                clearGestureState()
                if (shouldActivate) {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                return true
            }
            if (dragVehicleId != null) {
                if (dragMovementStarted) uiSettings.vibrateIfEnabled()
                vehicleMovementController.release()
            }
            clearGestureState()
            return true
        }

        override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (!pointerCapture.isCaptured) return false
            if (!pointerCapture.owns(pointer)) return true
            cancelGesture()
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if ((selectedHudFeature != null || transitionHudFeature != null) &&
                (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE)
            ) {
                dismissFeaturePopup()
                return true
            }
            return dispatchBackAction(keycode, Input.Keys.BACK, Input.Keys.ESCAPE, onPauseRequest)
        }

        fun cancelGesture() {
            if (dragVehicleId != null) vehicleMovementController.cancelDrag()
            clearGestureState()
        }

        private fun clearGestureState() {
            pointerCapture.cancel()
            pressedControl = null
            pressedControlInside = false
            completionActionPressed = false
            popupTouchAction = null
            modalTouchCaptured = false
            dragVehicleId = null
            dragMovementStarted = false
        }

        private fun popupTouchActionAt(x: Float, y: Float): PopupTouchAction {
            if (hudPopupTransitionProgress < HUD_POPUP_TRANSITION_COMPLETE) {
                return PopupTouchAction.NONE
            }
            val popup = popupLayout()
            return when {
                popup.closeButton.contains(x, y) -> PopupTouchAction.DISMISS
                popup.useButton.contains(x, y) -> PopupTouchAction.USE
                !popup.panel.contains(x, y) -> PopupTouchAction.DISMISS
                else -> PopupTouchAction.NONE
            }
        }

        private fun handleControlTouch(control: GameControl) {
            when (control) {
                GameControl.Pause -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    dismissFeaturePopup()
                    onPauseRequest()
                }
                GameControl.Restart -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    resetLevel()
                }
                GameControl.Undo, GameControl.ClearPath, GameControl.SlowMotion, GameControl.Hint -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    openFeaturePopup(control)
                }
                GameControl.DailyChallenges -> {
                    audioManager.play(AudioCue.BUTTON_CLICK)
                    onDailyChallenges()
                }
            }
        }
    }

    private class ActiveExit(
        val vehicleId: String,
        val vehicle: Vehicle,
        val sequence: ExitDriveSequence,
        val pedestrianCrossing: com.traffic.escape.compat.ui.PedestrianCrossingMarking,
        val spriteFit: com.traffic.escape.compat.ui.SpriteFit,
        private val cellSize: Float
    ) {
        val safetyDrive = ActiveExitDrive(vehicleId, vehicle, sequence, pedestrianCrossing)
        val motion = ExitMotion(vehicleId, vehicle, sequence.pose)
        val pedestrianObstacle = PedestrianVehicleObstacle(sequence.pose, vehicle, cellSize)
        val isOnPedestrianCrossing: Boolean
            get() = pedestrianCrossing.overlapsVehicle(sequence.pose, vehicle, cellSize)
        var parkingCleared = false
    }

    private fun removeActiveExit(active: ActiveExit) {
        audioManager.stopVehicleDrivingSound(active.vehicleId)
        exitDrives.remove(active.vehicleId)
        activeExitRenderOrder.remove(active)
        activeExitSafetyDrives.remove(active.safetyDrive)
        activeExitMotions.remove(active.motion)
    }

    private fun refreshActiveExitVisuals() {
        var index = 0
        while (index < activeExitRenderOrder.size) {
            val active = activeExitRenderOrder[index]
            active.motion.pose = active.sequence.pose
            active.pedestrianObstacle.pose = active.sequence.pose
            index++
        }

    }

    private fun sortActiveExitRenderOrder() {
        for (index in 1 until activeExitRenderOrder.size) {
            val active = activeExitRenderOrder[index]
            val depth = active.sequence.pose.x + active.sequence.pose.y
            var previousIndex = index - 1
            while (previousIndex >= 0) {
                val previous = activeExitRenderOrder[previousIndex]
                if (previous.sequence.pose.x + previous.sequence.pose.y >= depth) break
                activeExitRenderOrder[previousIndex + 1] = previous
                previousIndex--
            }
            activeExitRenderOrder[previousIndex + 1] = active
        }
    }

    private companion object {
        const val GAMEPLAY_BACKGROUND_PATH = "ui/hud/gameplay-background.png"
        const val DRIVE_SPEED_CELLS_PER_SECOND = 6f
        const val HINT_DISPLAY_SECONDS = 5f
        const val COLLISION_FEEDBACK_SECONDS = 2.2f
        const val HUD_POPUP_TRANSITION_DURATION_SECONDS = 0.24f
        const val HUD_POPUP_TRANSITION_COMPLETE = 1f
        const val DRAG_START_THRESHOLD_CELLS = 0.08f
        const val SLOW_MOTION_DURATION_SECONDS = 8f
    }

    private enum class HintPurpose {
        SINGLE_HINT,
        CLEAR_PATH
    }
}
