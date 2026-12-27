package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.Viewport
import com.traffic.escape.compat.audio.AudioSettings
import com.traffic.escape.compat.audio.AudioSettingsStore
import com.traffic.escape.compat.audio.GameAudioManager
import com.traffic.escape.compat.data.BoosterInventory
import com.traffic.escape.compat.data.BoosterInventoryRepository
import com.traffic.escape.compat.data.BoosterInventoryStore
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.CoinWalletSnapshot
import com.traffic.escape.compat.data.CoinWalletStore
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.screens.GameScreen
import com.traffic.escape.compat.screens.GameplayInputTarget
import com.traffic.escape.compat.screens.VehicleTouchGeometry
import com.traffic.escape.compat.screens.resolveGameplayInputTarget
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.WorldPoint
import com.traffic.escape.compat.settings.UiSettings
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.settings.UiSettingsStore
import kotlin.math.roundToInt
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleDragScreenPathTest {
    @Test
    fun `level 21 GameScreen drag keeps the drawn car with its pointer-constrained pose`() {
        val level = productionLevels().single { it.id == "level-21" }
        val engine = PuzzleEngine(level)
        val initialState = engine.initialState
        val screen = gameScreenForInputTest(level)
        try {
            val prepared = CityDecorationLayout.prepare(level, SCREEN_WIDTH, SCREEN_HEIGHT, 1f)
            val layout = prepared.layout
            val projection = prepared.projection.translatedVertically(
                -layout.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
            )
            val viewport = TestViewport(SCREEN_WIDTH, SCREEN_HEIGHT)
            val uiViewport = TestViewport(SCREEN_WIDTH, SCREEN_HEIGHT)
            screen.configureInputGeometryForTest(
                viewport,
                uiViewport,
                SCREEN_WIDTH,
                SCREEN_HEIGHT,
                1f
            )
            val input = screen.createInputProcessorForTest()
            val vehicle = level.vehicles.single { it.id == "v-upper-lane" }
            val center = layout.boardGeometry.vehicleCenter(vehicle, 4f, 6f)
            val start = screenPoint(
                viewport,
                projection,
                WorldPoint(center.x, center.y)
            )
            val end = start.first to start.second - 55
            val logicalStart = VehicleTouchGeometry.logicalPointFromScreen(
                viewport,
                Vector3(),
                projection,
                start.first,
                start.second
            )
            val logicalEnd = VehicleTouchGeometry.logicalPointFromScreen(
                viewport,
                Vector3(),
                projection,
                end.first,
                end.second
            )
            val pointerDeltaCells = VehicleTouchGeometry.dragDeltaCells(
                vehicle,
                layout,
                VehicleTouchGeometry.axisCoordinate(
                    vehicle,
                    layout,
                    logicalStart.x,
                    logicalStart.y
                ),
                logicalEnd.x,
                logicalEnd.y
            )
            assertEquals(-1f, pointerDeltaCells, 0.02f)

            assertTrue(input.touchDown(start.first, start.second, 0, 0))
            assertTrue(input.touchDragged(end.first, end.second, 0))

            val drawn = screen.renderedPositionsForTest().getValue(vehicle.id)
            assertEquals(
                3f,
                drawn.row,
                0.001f,
                "The moving car's contact alignment displaced its drawn position from the GameScreen drag pose."
            )
            assertEquals(6f, drawn.column, 0.001f)
            assertTrue(input.touchUp(end.first, end.second, 0, 0))
            var settled = false
            repeat(240) {
                if (!settled) settled = screen.advanceVehicleMotionForTest(1f / 60f)
            }
            assertTrue(settled, "GameScreen did not finish the released drag.")

            val finalState = screen.savedBoardStateForTest()
            val vehicleIndex = engine.vehicles.indexOfFirst { it.id == vehicle.id }
            assertEquals(Position(3, 6), finalState.positions[vehicleIndex])
            assertTrue(engine.isValidState(finalState))
            engine.vehicles.forEachIndexed { index, other ->
                if (other.id != vehicle.id) {
                    assertEquals(initialState.positions[index], finalState.positions[index])
                }
            }
            val settledDrawn = screen.renderedPositionsForTest().getValue(vehicle.id)
            assertEquals(finalState.positions[vehicleIndex].row.toFloat(), settledDrawn.row)
            assertEquals(finalState.positions[vehicleIndex].column.toFloat(), settledDrawn.column)
        } finally {
            screen.dispose()
        }
    }

    @Test
    fun `same screen drag distance selects and moves top and bottom cars equally`() {
        val level = twoRegionDragLevel()
        val prepared = CityDecorationLayout.prepare(level, SCREEN_WIDTH, SCREEN_HEIGHT, 1f)
        val layout = prepared.layout
        val projection = prepared.projection.translatedVertically(
            -layout.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
        )
        val viewport = TestViewport(SCREEN_WIDTH, SCREEN_HEIGHT)
        val uiViewport = TestViewport(SCREEN_WIDTH, SCREEN_HEIGHT)
        val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
        val pairs = listOf(
            "h-top" to "h-bottom",
            "v-top" to "v-bottom"
        )

        pairs.forEach { (topId, bottomId) ->
            val top = level.vehicles.first { it.id == topId }
            val bottom = level.vehicles.first { it.id == bottomId }
            listOf(-1, 1).forEach { direction ->
                val topResult = runScreenGesture(
                    level,
                    top,
                    direction,
                    viewport,
                    uiViewport,
                    projection,
                    controls,
                    layout
                )
                val bottomResult = runScreenGesture(
                    level,
                    bottom,
                    direction,
                    viewport,
                    uiViewport,
                    projection,
                    controls,
                    layout
                )

                println(
                    "SCREEN_DRAG orientation=${top.orientation} direction=$direction " +
                        "top=$topResult bottom=$bottomResult"
                )
                assertEquals(
                    topResult.dragDeltaCells,
                    bottomResult.dragDeltaCells,
                    0.02f,
                    "Equal screen drags produced different logical deltas: top=$topResult bottom=$bottomResult"
                )
                assertEquals(
                    direction,
                    topResult.snappedDeltaCells,
                    "Top car did not snap in the requested direction: $topResult"
                )
                assertEquals(
                    direction,
                    bottomResult.snappedDeltaCells,
                    "Bottom car did not snap in the requested direction: $bottomResult"
                )
                assertTrue(topResult.negativeLimitCells > 0.5f && topResult.positiveLimitCells > 0.5f)
                assertTrue(bottomResult.negativeLimitCells > 0.5f && bottomResult.positiveLimitCells > 0.5f)
            }
        }
    }

    @Test
    fun `screen drags reach each lane limit on every level board size and screen ratio`() {
        val screens = listOf(
            ScreenSpec(360, 800, 1f),
            ScreenSpec(720, 1440, 2f),
            ScreenSpec(1080, 1920, 3f)
        )
        val levels = productionLevels() + listOf(
            BoardSize(6, 6),
            BoardSize(10, 7),
            BoardSize(14, 9)
        ).flatMap(::laneCoverageLevels)

        levels.forEach { level ->
            screens.forEach { screen ->
                val prepared = CityDecorationLayout.prepare(
                    level,
                    screen.widthPixels,
                    screen.heightPixels,
                    screen.density
                )
                val layout = prepared.layout
                val projection = prepared.projection.translatedVertically(
                    -layout.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
                )
                val viewport = TestViewport(
                    screen.widthPixels,
                    screen.heightPixels,
                    screen.density
                )
                val uiViewport = TestViewport(
                    screen.widthPixels,
                    screen.heightPixels,
                    screen.density
                )
                val controls = GameControlsLayout.create(layout.screenWidth, layout.screenHeight)
                val geometry = layout.boardGeometry

                level.vehicles.forEach { vehicle ->
                    listOf(-1, 1).forEach { direction ->
                        val engine = PuzzleEngine(level)
                        val state = engine.initialState
                        val index = engine.vehicles.indexOfFirst { it.id == vehicle.id }
                        val origin = state.positions[index]
                        val center = geometry.vehicleCenter(
                            vehicle,
                            origin.row.toFloat(),
                            origin.column.toFloat()
                        )
                        val screenDown = screenPoint(
                            viewport,
                            projection,
                            WorldPoint(center.x, center.y)
                        )
                        val logicalDown = VehicleTouchGeometry.logicalPointFromScreen(
                            viewport,
                            Vector3(),
                            projection,
                            screenDown.first,
                            screenDown.second
                        )
                        val uiDown = uiViewport.unproject(
                            Vector3(screenDown.first.toFloat(), screenDown.second.toFloat(), 0f)
                        )
                        assertNull(
                            controls.activeControlAt(uiDown.x, uiDown.y),
                            "${level.id}/${vehicle.id} at $screen routed to a HUD control."
                        )
                        val selectedVehicleId = VehicleTouchGeometry.hitTest(
                            engine,
                            state,
                            layout,
                            logicalDown.x,
                            logicalDown.y
                        )
                        assertEquals(vehicle.id, selectedVehicleId, "${level.id} hit test at $screen.")
                        assertTrue(
                            VehicleTouchGeometry.hitBounds(
                                vehicle,
                                level.targetVehicleId,
                                layout,
                                RenderPosition(origin.row.toFloat(), origin.column.toFloat())
                            ).contains(logicalDown.x, logicalDown.y),
                            "${level.id}/${vehicle.id} drawn and hit bounds diverged at $screen."
                        )

                        val controller = VehicleMovementController(engine)
                        assertTrue(
                            controller.begin(
                                state,
                                vehicle.id,
                                maximumSpeedCellsPerSecond = 8f
                            ),
                            "${level.id}/${vehicle.id} could not begin at $screen."
                        )
                        assertEquals(vehicle.id, controller.activeVehicleId)
                        val diagnostics = assertNotNull(controller.diagnostics(vehicle.id))
                        val expectedNegativeLimit =
                            engine.maxMovementDistance(state, vehicle.id, -1).toFloat()
                        val expectedPositiveLimit =
                            engine.maxMovementDistance(state, vehicle.id, 1).toFloat()
                        assertEquals(
                            expectedNegativeLimit,
                            diagnostics.negativeLimitCells,
                            0.001f,
                            "${level.id}/${vehicle.id} negative limit at $screen."
                        )
                        assertEquals(
                            expectedPositiveLimit,
                            diagnostics.positiveLimitCells,
                            0.001f,
                            "${level.id}/${vehicle.id} positive limit at $screen."
                        )
                        val limit = if (direction < 0) {
                            expectedNegativeLimit
                        } else {
                            expectedPositiveLimit
                        }
                        val requestedCells = direction * if (limit == 0f) 0.1f else limit
                        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
                        val screenDrag = screenPoint(
                            viewport,
                            projection,
                            WorldPoint(
                                center.x + if (horizontal) requestedCells * geometry.cellSize else 0f,
                                center.y - if (horizontal) 0f else requestedCells * geometry.cellSize
                            )
                        )
                        val logicalDrag = VehicleTouchGeometry.logicalPointFromScreen(
                            viewport,
                            Vector3(),
                            projection,
                            screenDrag.first,
                            screenDrag.second
                        )
                        val startAxis = VehicleTouchGeometry.axisCoordinate(
                            vehicle,
                            layout,
                            logicalDown.x,
                            logicalDown.y
                        )
                        val deltaCells = VehicleTouchGeometry.dragDeltaCells(
                            vehicle,
                            layout,
                            startAxis,
                            logicalDrag.x,
                            logicalDrag.y
                        )
                        val screenCellPixels =
                            geometry.cellSize * projection.fitScale * screen.density
                        val pixelRoundingTolerance = 1.1f / screenCellPixels + 0.002f
                        assertEquals(
                            requestedCells,
                            deltaCells,
                            pixelRoundingTolerance,
                            "${level.id}/${vehicle.id} screen delta at $screen."
                        )

                        controller.dragTo(state, deltaCells)
                        assertEquals(vehicle.id, controller.activeVehicleId)
                        val dragDiagnostics = assertNotNull(controller.diagnostics(vehicle.id))
                        assertFalse(
                            dragDiagnostics.exitRequested,
                            "${level.id}/${vehicle.id} unexpectedly requested an exit at $screen."
                        )
                        val pose = assertNotNull(controller.pose(vehicle.id))
                        val expectedOffset = if (limit == 0f) 0f else direction * limit
                        val roundedCandidate = state.copy(
                            positions = engine.vehicles.mapIndexed { vehicleIndex, current ->
                                val saved = state.positions[vehicleIndex]
                                if (current.id != vehicle.id) {
                                    saved
                                } else if (horizontal) {
                                    Position(saved.row, (saved.column + expectedOffset).roundToInt())
                                } else {
                                    Position((saved.row + expectedOffset).roundToInt(), saved.column)
                                }
                            }
                        )
                        assertTrue(
                            engine.isValidState(roundedCandidate),
                            "${level.id}/${vehicle.id} rejected a legal in-board drag candidate at $screen."
                        )
                        if (horizontal) {
                            assertEquals(origin.row.toFloat(), pose.row)
                        } else {
                            assertEquals(origin.column.toFloat(), pose.column)
                        }
                        val occupiedByOthers = engine.occupiedCells(state)
                            .filterValues { it != vehicle.id }
                            .keys
                        assertTrue(
                            dragDiagnostics.reservedCells.intersect(occupiedByOthers).isEmpty(),
                            "${level.id}/${vehicle.id} reserved a blocker cell at $screen."
                        )

                        controller.release()
                        var completion = null as com.traffic.escape.compat.engine.VehicleMotionCompletion?
                        repeat(240) {
                            if (completion == null) completion = controller.advance(1f / 60f)
                        }
                        val settled = assertNotNull(
                            completion,
                            "${level.id}/${vehicle.id} did not settle at $screen."
                        )
                        assertFalse(settled.exitRequested)
                        val expectedMove = if (limit == 0f) 0 else direction * limit.toInt()
                        assertEquals(expectedMove, settled.move?.deltaCells ?: 0)
                        val finalState = if (settled.move == null) {
                            state
                        } else {
                            assertIs<MoveResult.Success>(
                                engine.applyMove(state, settled.move),
                                "${level.id}/${vehicle.id} failed release validation at $screen."
                            ).state
                        }
                        assertTrue(engine.isValidState(finalState))
                        engine.vehicles.forEachIndexed { vehicleIndex, current ->
                            val initial = state.positions[vehicleIndex]
                            val final = finalState.positions[vehicleIndex]
                            if (current.id == vehicle.id) {
                                if (horizontal) {
                                    assertEquals(initial.row, final.row)
                                    assertEquals(expectedMove, final.column - initial.column)
                                } else {
                                    assertEquals(initial.column, final.column)
                                    assertEquals(expectedMove, final.row - initial.row)
                                }
                            } else {
                                assertEquals(initial, final, "${level.id}/${current.id} moved with ${vehicle.id}.")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun runScreenGesture(
        level: LevelDefinition,
        vehicle: Vehicle,
        direction: Int,
        viewport: Viewport,
        uiViewport: Viewport,
        projection: com.traffic.escape.compat.ui.WorldProjection,
        controls: GameControlsLayout,
        layout: com.traffic.escape.compat.ui.GameLayout
    ): ScreenDragResult {
        val engine = PuzzleEngine(level)
        val state = engine.initialState
        val controller = VehicleMovementController(engine)
        val positions = engine.vehicles.mapIndexed { index, current ->
            current.id to com.traffic.escape.compat.ui.RenderPosition(
                state.positions[index].row.toFloat(),
                state.positions[index].column.toFloat()
            )
        }.toMap()
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val footprintWidth = if (horizontal) vehicle.length else 1
        val footprintHeight = if (horizontal) 1 else vehicle.length
        val logicalDown = WorldPoint(
            layout.boardLeft + (vehicle.column + footprintWidth / 2f) * layout.cellSize,
            layout.boardTop - (vehicle.row + footprintHeight / 2f) * layout.cellSize
        )
        val downScreen = screenPoint(viewport, projection, logicalDown)
        val downLogical = VehicleTouchGeometry.logicalPointFromScreen(
            viewport,
            Vector3(),
            projection,
            downScreen.first,
            downScreen.second
        )
        val uiDown = uiViewport.unproject(
            Vector3(downScreen.first.toFloat(), downScreen.second.toFloat(), 0f)
        )
        val control = controls.activeControlAt(uiDown.x, uiDown.y)
        val hitVehicle = VehicleTouchGeometry.hitTest(
            engine,
            state,
            layout,
            downLogical.x,
            downLogical.y,
            positions
        )
        val target = resolveGameplayInputTarget(control, hitVehicle)
        val selected = assertIs<GameplayInputTarget.Vehicle>(target).vehicleId
        assertEquals(vehicle.id, selected, "Screen touch selected the wrong hit rectangle.")
        val hitBounds = VehicleTouchGeometry.hitBounds(
            vehicle,
            level.targetVehicleId,
            layout,
            positions.getValue(vehicle.id)
        )
        assertTrue(hitBounds.contains(downLogical.x, downLogical.y))

        assertTrue(
            controller.begin(
                state,
                selected,
                maximumSpeedCellsPerSecond = 2f,
                positions = engine.vehicles.mapIndexed { index, current ->
                    current.id to com.traffic.escape.compat.model.ContinuousPosition(
                        state.positions[index].row.toFloat(),
                        state.positions[index].column.toFloat()
                    )
                }.toMap()
            )
        )
        val startAxis = VehicleTouchGeometry.axisCoordinate(
            vehicle,
            layout,
            downLogical.x,
            downLogical.y
        )
        val dragScreen =
            (downScreen.first + if (horizontal) direction * DRAGGED_PIXELS else 0) to
                (downScreen.second + if (horizontal) 0 else direction * DRAGGED_PIXELS)
        val dragLogical = VehicleTouchGeometry.logicalPointFromScreen(
            viewport,
            Vector3(),
            projection,
            dragScreen.first,
            dragScreen.second
        )
        val dragDeltaCells = VehicleTouchGeometry.dragDeltaCells(
            vehicle,
            layout,
            startAxis,
            dragLogical.x,
            dragLogical.y
        )
        controller.dragTo(state, dragDeltaCells)

        val touchUpScreen =
            (downScreen.first + if (horizontal) direction * FINAL_PIXELS else 0) to
                (downScreen.second + if (horizontal) 0 else direction * FINAL_PIXELS)
        val touchUpLogical = VehicleTouchGeometry.logicalPointFromScreen(
            viewport,
            Vector3(),
            projection,
            touchUpScreen.first,
            touchUpScreen.second
        )
        val touchUpDeltaCells = VehicleTouchGeometry.dragDeltaCells(
            vehicle,
            layout,
            startAxis,
            touchUpLogical.x,
            touchUpLogical.y
        )
        controller.dragTo(state, touchUpDeltaCells)
        val diagnostics = assertNotNull(controller.diagnostics(vehicle.id))
        val pose = assertNotNull(controller.pose(vehicle.id))
        val dragState = state.copy(
            positions = engine.vehicles.mapIndexed { index, current ->
                val saved = state.positions[index]
                if (current.id == vehicle.id) {
                    Position(pose.row.roundToInt(), pose.column.roundToInt())
                } else {
                    saved
                }
            }
        )
        val validWhileDragging = engine.isValidState(dragState)
        assertTrue(validWhileDragging, "The rounded in-board drag candidate must be valid.")
        assertTrue(!diagnostics.exitRequested, "The screen-space test must not start an exit.")
        controller.release()

        var completion = null as com.traffic.escape.compat.engine.VehicleMotionCompletion?
        repeat(240) {
            if (completion == null) completion = controller.advance(1f / 60f)
        }
        val settled = assertNotNull(completion, "${vehicle.id} did not settle.")
        val finalState = if (settled.move == null) {
            state
        } else {
            assertIs<MoveResult.Success>(engine.applyMove(state, settled.move)).state
        }
        assertTrue(engine.isValidState(finalState))
        return ScreenDragResult(
            dragDeltaCells = dragDeltaCells,
            touchUpDeltaCells = touchUpDeltaCells,
            snappedDeltaCells = settled.move?.deltaCells ?: 0,
            negativeLimitCells = diagnostics.negativeLimitCells,
            positiveLimitCells = diagnostics.positiveLimitCells,
            negativeBlockerId = diagnostics.negativeBlockerId,
            positiveBlockerId = diagnostics.positiveBlockerId,
            reservedCells = diagnostics.reservedCells,
            isValidStateWhileDragging = validWhileDragging,
            exitRequested = diagnostics.exitRequested,
            screenDown = downScreen,
            screenDragged = dragScreen,
            screenUp = touchUpScreen,
            logicalDown = downLogical,
            logicalDragged = dragLogical,
            logicalUp = touchUpLogical
        )
    }

    private fun screenPoint(
        viewport: Viewport,
        projection: com.traffic.escape.compat.ui.WorldProjection,
        point: WorldPoint
    ): Pair<Int, Int> {
        val projected = projection.project(point.x, point.y)
        val screen = viewport.project(Vector3(projected.x, projected.y, 0f))
        return screen.x.roundToInt() to screen.y.roundToInt()
    }

    private fun gameScreenForInputTest(level: LevelDefinition): GameScreen = GameScreen(
        level = level,
        carTextures = emptyMap(),
        effectTextures = emptyMap(),
        environmentTextures = emptyMap(),
        pedestrianFrames = emptyMap(),
        audioManager = GameAudioManager(
            emptyMap(),
            emptyMap(),
            object : AudioSettingsStore {
                override fun load() = AudioSettings(sfxEnabled = false)
                override fun save(settings: AudioSettings) = Unit
            }
        ),
        uiTextures = emptyMap(),
        boosterInventory = BoosterInventoryRepository(
            object : BoosterInventoryStore {
                override fun load() = BoosterInventory(0, 0)
                override fun save(inventory: BoosterInventory) = Unit
            }
        ),
        coinWallet = CoinWalletRepository(
            object : CoinWalletStore {
                override fun load() = CoinWalletSnapshot(0, emptySet(), emptyList(), emptyList())
                override fun save(snapshot: CoinWalletSnapshot) = Unit
            }
        ),
        optimalMoveCount = 1,
        earnedStars = 0,
        preparedScenes = emptyList(),
        onPauseRequest = {},
        onVictory = {},
        uiSettings = UiSettingsRepository(
            object : UiSettingsStore {
                override fun load() = UiSettings()
                override fun save(settings: UiSettings) = Unit
            }
        )
    )

    private fun productionLevels(): List<LevelDefinition> {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val directory = FileHandle(File(source.toURI()).parentFile)
        val levels = directory.list(".json")
            .filter { it.name().matches(Regex("level-\\d+\\.json")) }
            .map(LevelRepository()::load)
            .sortedBy { it.id.substringAfterLast('-').toInt() }
        assertEquals((1..130).toList(), levels.map { it.id.substringAfterLast('-').toInt() })
        return levels
    }

    private fun laneCoverageLevels(board: BoardSize): List<LevelDefinition> =
        buildList {
            repeat(board.rows) { row ->
                val id = "horizontal-${board.rows}x${board.columns}-$row"
                add(
                    LevelDefinition(
                        id = id,
                        title = id,
                        board = board,
                        exits = listOf(Exit(ExitSide.RIGHT, row)),
                        targetVehicleId = id,
                        vehicles = listOf(
                            Vehicle(id, Orientation.HORIZONTAL, 2, row, 0)
                        ),
                        schemaVersion = 2
                    )
                )
            }
            repeat(board.columns) { column ->
                val id = "vertical-${board.rows}x${board.columns}-$column"
                add(
                    LevelDefinition(
                        id = id,
                        title = id,
                        board = board,
                        exits = listOf(Exit(ExitSide.BOTTOM, column)),
                        targetVehicleId = id,
                        vehicles = listOf(
                            Vehicle(id, Orientation.VERTICAL, 2, 0, column, ExitSide.BOTTOM)
                        ),
                        schemaVersion = 2
                    )
                )
            }
        }

    private data class ScreenSpec(
        val widthPixels: Int,
        val heightPixels: Int,
        val density: Float
    )

    private class TestViewport(
        private val width: Int,
        private val height: Int,
        private val density: Float = 1f
    ) : Viewport() {
        init {
            setWorldSize(width / density, height / density)
            setScreenBounds(0, 0, width, height)
        }

        override fun apply(centerCamera: Boolean) = Unit

        override fun unproject(screenCoords: Vector3): Vector3 {
            screenCoords.x =
                (screenCoords.x - screenX) * worldWidth / screenWidth
            screenCoords.y =
                (height - screenCoords.y - screenY) * worldHeight / screenHeight
            return screenCoords
        }

        override fun project(worldCoords: Vector3): Vector3 {
            worldCoords.x = screenX + worldCoords.x * screenWidth / worldWidth
            worldCoords.y = height - screenY - worldCoords.y * screenHeight / worldHeight
            return worldCoords
        }
    }

    private fun twoRegionDragLevel() = LevelDefinition(
        id = "screen-space-drag-regions",
        title = "Screen Space Drag Regions",
        board = BoardSize(12, 8),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "h-top",
        vehicles = listOf(
            Vehicle("h-top", Orientation.HORIZONTAL, 2, 2, 3, ExitSide.RIGHT),
            Vehicle("h-bottom", Orientation.HORIZONTAL, 2, 9, 3),
            Vehicle("v-top", Orientation.VERTICAL, 2, 2, 0),
            Vehicle("v-bottom", Orientation.VERTICAL, 2, 8, 7)
        ),
        schemaVersion = 2
    )

    private data class ScreenDragResult(
        val dragDeltaCells: Float,
        val touchUpDeltaCells: Float,
        val snappedDeltaCells: Int,
        val negativeLimitCells: Float,
        val positiveLimitCells: Float,
        val negativeBlockerId: String?,
        val positiveBlockerId: String?,
        val reservedCells: Set<Position>,
        val isValidStateWhileDragging: Boolean,
        val exitRequested: Boolean,
        val screenDown: Pair<Int, Int>,
        val screenDragged: Pair<Int, Int>,
        val screenUp: Pair<Int, Int>,
        val logicalDown: WorldPoint,
        val logicalDragged: WorldPoint,
        val logicalUp: WorldPoint
    )

    private companion object {
        const val SCREEN_WIDTH = 720
        const val SCREEN_HEIGHT = 1600
        const val DRAGGED_PIXELS = 24
        const val FINAL_PIXELS = 40
    }
}
