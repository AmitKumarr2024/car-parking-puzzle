package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.MoveCounter
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.MovementOutcome
import com.traffic.escape.compat.engine.VehicleMotionCompletion
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.engine.undoIsAllowed
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.ContinuousPosition
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianNavigationConfig
import com.traffic.escape.compat.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleMovementControllerTest {
    @Test
    fun `one-cell in-board drag commits and increments the move counter exactly once`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)
        val counter = MoveCounter()

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.8f))
        controller.release()
        val completion = advanceUntilComplete(controller)
        val applied = engine.applyMove(engine.initialState, requireNotNull(completion.move))

        assertEquals(1, completion.move?.deltaCells)
        assertEquals(MovementOutcome.MOVED, completion.outcome)
        assertTrue(applied is MoveResult.Success)
        assertEquals(1, counter.record(applied))
        assertEquals(1, counter.moves)
        assertNull(controller.advance(1f / 60f))
    }

    @Test
    fun `sub-cell drag below the midpoint snaps back to its original grid cell`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.2f))
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertNull(completion.move)
        assertEquals(ContinuousPosition(1f, 1f), completion.finalPosition)
        assertEquals(MovementOutcome.IGNORED, completion.outcome)
        assertFalse(completion.moved)
    }

    @Test
    fun `fractional collision limit snaps to the nearest legal grid cell`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)
        val positions = engine.vehicles.associate { vehicle ->
            val initial = engine.initialState.positions[engine.vehicles.indexOf(vehicle)]
            vehicle.id to ContinuousPosition(initial.row.toFloat(), initial.column.toFloat())
        } + ("blocker" to ContinuousPosition(2f, 3.35f))

        assertTrue(
            controller.begin(
                engine.initialState,
                "car",
                maximumSpeedCellsPerSecond = 2f,
                positions = positions
            )
        )
        val impact = controller.dragTo(engine.initialState, 2f)
        assertEquals("blocker", impact?.struckVehicleId)
        assertEquals(1.35f, controller.pose()?.column ?: -1f, 0.001f)

        controller.release()
        val completion = advanceUntilComplete(controller)
        assertEquals(2f, completion.finalPosition.row)
        assertEquals(1f, completion.finalPosition.column, 0.001f)
        assertEquals(1, completion.move?.deltaCells)
    }

    @Test
    fun `top green car cannot reverse into the blue car occupying its next cell`() {
        val green = Vehicle("green", Orientation.VERTICAL, 2, 0, 4, ExitSide.TOP)
        val blue = Vehicle("blue", Orientation.HORIZONTAL, 3, 2, 3, ExitSide.LEFT)
        val engine = PuzzleEngine(
            LevelDefinition(
                id = "top-green-reverse",
                title = "Top Green Reverse",
                board = BoardSize(12, 8),
                exits = listOf(Exit(ExitSide.TOP, 4), Exit(ExitSide.LEFT, 2)),
                targetVehicleId = green.id,
                vehicles = listOf(green, blue),
                schemaVersion = 2
            )
        )
        val controller = VehicleMovementController(engine)

        assertEquals(0, engine.maxMovementDistance(engine.initialState, green.id, 1))
        assertTrue(controller.begin(engine.initialState, green.id, maximumSpeedCellsPerSecond = 2f))
        assertEquals("blue", controller.dragTo(engine.initialState, 0.8f)?.struckVehicleId)
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertFalse(completion.moved)
        assertNull(completion.move)
        assertEquals(ContinuousPosition(0f, 4f), completion.finalPosition)
        assertTrue(engine.isValidState(engine.initialState))
    }

    @Test
    fun `vertical negative drag snaps to the nearest grid cell`() {
        val engine = PuzzleEngine(verticalOpenLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, -0.65f))
        controller.release()

        val completion = advanceUntilComplete(controller)
        assertEquals(ContinuousPosition(0f, 1f), completion.finalPosition)
        assertEquals(-1, completion.move?.deltaCells)
        assertEquals(MovementOutcome.MOVED, completion.outcome)
    }

    @Test
    fun `drag follows a bounded fixed step and release commits a legal lane move`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 1.6f))
        assertTrue(requireNotNull(controller.pose()).column > 0f)
        assertEquals(1f, controller.pose()?.row)
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertEquals(2, completion.move?.deltaCells)
        val applied = engine.applyMove(engine.initialState, requireNotNull(completion.move))
        assertTrue(applied is MoveResult.Success)
        assertEquals(3, applied.state.positions.single().column)
    }

    @Test
    fun `vertical drag follows the finger without changing its column`() {
        val engine = PuzzleEngine(verticalOpenLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, 0.75f))
        val pose = requireNotNull(controller.pose())

        assertEquals(1f, pose.column)
        assertEquals(1.75f, pose.row, 0.001f)
        controller.release()
        val completion = advanceUntilComplete(controller)
        assertEquals(1, completion.move?.deltaCells)
    }

    @Test
    fun `negative drag moves a vehicle backward along its lane`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, -0.8f))
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertEquals(-1, completion.move?.deltaCells)
    }

    @Test
    fun `blocked vehicle impact identifies the struck car`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val impact = controller.dragTo(engine.initialState, 1.4f)

        assertNotNull(impact)
        assertEquals(MovementOutcome.BLOCKED, impact.outcome)
        assertEquals("blocker", impact.struckVehicleId)
        assertNull(impact.curbId)
        assertTrue(requireNotNull(controller.pose()).column <= 1f)
    }

    @Test
    fun `repeated blocked drag produces another impact only after contact clears`() {
        val engine = PuzzleEngine(blockedLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val firstImpact = assertNotNull(controller.dragTo(engine.initialState, 1.4f))
        assertNull(controller.dragTo(engine.initialState, 1.6f))
        assertNull(controller.dragTo(engine.initialState, 1.5f))
        assertNull(controller.dragTo(engine.initialState, 1f))
        val repeatedImpact = assertNotNull(controller.dragTo(engine.initialState, 1.4f))

        assertEquals(firstImpact.struckVehicleId, repeatedImpact.struckVehicleId)
    }

    @Test
    fun `released non-conflicting movements animate simultaneously`() {
        val engine = PuzzleEngine(nonConflictingLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 1.6f)
        controller.release()
        assertTrue(controller.isMoving("car"))
        assertFalse(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertTrue(controller.begin(engine.initialState, "target", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 1f)
        controller.release()
        assertEquals(setOf("car", "target"), controller.movingVehicleIds)
        assertFalse(
            undoIsAllowed(
                hasValidHistory = true,
                hasActiveExit = false,
                hasActiveMovement = controller.activeVehicleId != null,
                levelComplete = false
            )
        )

        val completions = mutableListOf<VehicleMotionCompletion>()
        repeat(240) {
            controller.advance(1f / 60f)?.let(completions::add)
            if (controller.movingVehicleIds.isNotEmpty()) {
                assertTrue(controller.movingVehicleIds.all { it in setOf("car", "target") })
                val poses = controller.poses().associateBy { it.vehicleId }
                assertEquals(controller.movingVehicleIds, poses.keys)
                poses["car"]?.let { assertEquals(0f, it.row, 0.001f) }
                poses["target"]?.let { assertEquals(2f, it.row, 0.001f) }
                assertTrue(engine.isValidState(engine.initialState))
            }
        }
        assertEquals(setOf("car", "target"), completions.map { it.vehicleId }.toSet())
        assertTrue(controller.movingVehicleIds.isEmpty())
        var state = engine.initialState
        completions.forEach { completion ->
            state = (engine.applyMove(state, requireNotNull(completion.move)) as MoveResult.Success).state
        }
        assertTrue(engine.isValidState(state))
        assertEquals(2, state.positions[engine.vehicles.indexOfFirst { it.id == "car" }].column)
        assertEquals(1, state.positions[engine.vehicles.indexOfFirst { it.id == "target" }].column)
        assertEquals(0, state.positions[engine.vehicles.indexOfFirst { it.id == "car" }].row)
        assertEquals(2, state.positions[engine.vehicles.indexOfFirst { it.id == "target" }].row)
    }

    @Test
    fun `conflicting in-flight routes block the new drag reservation`() {
        val engine = PuzzleEngine(crossingRoutesLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "target", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 2f)
        controller.release()
        assertTrue(controller.begin(engine.initialState, "vertical", maximumSpeedCellsPerSecond = 2f))

        val impact = controller.dragTo(engine.initialState, 2f)
        assertEquals("target", impact?.struckVehicleId)
        assertEquals(0f, controller.pose("vertical")?.row)
    }

    @Test
    fun `parking boundary impact identifies curb and valid exit drag stays eligible`() {
        val curbEngine = PuzzleEngine(curbLevel())
        val curbController = VehicleMovementController(curbEngine)
        assertTrue(curbController.begin(curbEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        val curbImpact = curbController.dragTo(curbEngine.initialState, 1.4f)
        assertEquals("right", curbImpact?.curbId)
        assertTrue(requireNotNull(curbController.pose()).column <= 2f)

        val exitEngine = PuzzleEngine(exitLevel())
        val exitController = VehicleMovementController(exitEngine)
        assertTrue(exitController.begin(exitEngine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(exitController.dragTo(exitEngine.initialState, 1.4f))
        exitController.release()
        val completion = advanceUntilComplete(exitController)

        assertTrue(completion.exitRequested)
        assertEquals(MovementOutcome.EXITED, completion.outcome)
        assertEquals(1, completion.move?.deltaCells)
        val moved = exitEngine.applyMove(exitEngine.initialState, requireNotNull(completion.move))
        assertTrue(moved is MoveResult.Success)
        assertTrue(exitEngine.canVehicleExit(moved.state, "car", exitEngine.level.exits.single()))
    }

    @Test
    fun `vehicle can drag backward to a reverse exit`() {
        val engine = PuzzleEngine(reverseExitLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        assertNull(controller.dragTo(engine.initialState, -1.4f))
        controller.release()
        val completion = advanceUntilComplete(controller)

        assertTrue(completion.exitRequested)
        assertEquals(-1, completion.exitDirection)
        assertEquals(-1, completion.move?.deltaCells)
        val moved = engine.applyMove(engine.initialState, requireNotNull(completion.move))
        assertTrue(moved is MoveResult.Success)
        assertTrue(engine.canVehicleExit(moved.state, "car", engine.level.exits.single()))
    }

    @Test
    fun `horizontal and vertical cars settle at the closest legal cell in both directions and at edges`() {
        val cases = listOf(
            ApproachCase(
                "horizontal-right",
                Vehicle("car", Orientation.HORIZONTAL, 2, 2, 0, ExitSide.LEFT),
                Vehicle("blocker", Orientation.VERTICAL, 2, 2, 4, ExitSide.TOP),
                direction = 1,
                expectedDistance = 2,
                expectedBlockerId = "blocker"
            ),
            ApproachCase(
                "horizontal-left",
                Vehicle("car", Orientation.HORIZONTAL, 3, 2, 3, ExitSide.RIGHT),
                Vehicle("blocker", Orientation.VERTICAL, 2, 2, 0, ExitSide.TOP),
                direction = -1,
                expectedDistance = 2,
                expectedBlockerId = "blocker"
            ),
            ApproachCase(
                "vertical-down",
                Vehicle("car", Orientation.VERTICAL, 3, 0, 2, ExitSide.TOP),
                Vehicle("blocker", Orientation.HORIZONTAL, 2, 4, 2, ExitSide.LEFT),
                direction = 1,
                expectedDistance = 1,
                expectedBlockerId = "blocker"
            ),
            ApproachCase(
                "vertical-up",
                Vehicle("car", Orientation.VERTICAL, 2, 3, 2, ExitSide.BOTTOM),
                Vehicle("blocker", Orientation.HORIZONTAL, 2, 0, 2, ExitSide.LEFT),
                direction = -1,
                expectedDistance = 2,
                expectedBlockerId = "blocker"
            ),
            ApproachCase(
                "horizontal-board-edge",
                Vehicle("car", Orientation.HORIZONTAL, 3, 2, 1, ExitSide.LEFT),
                blocker = null,
                direction = 1,
                expectedDistance = 2,
                expectedBlockerId = null
            ),
            ApproachCase(
                "vertical-board-edge",
                Vehicle("car", Orientation.VERTICAL, 2, 1, 2, ExitSide.BOTTOM),
                blocker = null,
                direction = -1,
                expectedDistance = 1,
                expectedBlockerId = null
            )
        )

        cases.forEach { case ->
            val moving = case.moving
            val exit = when (moving.orientation) {
                Orientation.HORIZONTAL -> Exit(moving.frontSide, moving.row)
                Orientation.VERTICAL -> Exit(moving.frontSide, moving.column)
            }
            val engine = PuzzleEngine(
                LevelDefinition(
                    id = case.id,
                    title = case.id,
                    board = BoardSize(6, 6),
                    exits = listOf(exit),
                    targetVehicleId = moving.id,
                    vehicles = listOfNotNull(moving, case.blocker),
                    schemaVersion = 2
                )
            )
            val state = engine.initialState
            val controller = VehicleMovementController(engine)

            assertEquals(
                case.expectedDistance,
                engine.maxMovementDistance(state, moving.id, case.direction),
                case.id
            )
            assertTrue(controller.begin(state, moving.id, maximumSpeedCellsPerSecond = 2f))
            val impact = controller.dragTo(
                state,
                case.direction * (case.expectedDistance + 0.6f)
            )
            if (case.expectedBlockerId != null) {
                assertEquals(case.expectedBlockerId, impact?.struckVehicleId, case.id)
            } else {
                val curbSide = if (moving.orientation == Orientation.HORIZONTAL) "right" else "top"
                assertEquals(curbSide, impact?.curbId, case.id)
            }

            controller.release()
            val completion = advanceUntilComplete(controller)
            assertEquals(case.direction * case.expectedDistance, completion.move?.deltaCells, case.id)
            val applied = engine.applyMove(state, requireNotNull(completion.move))
            assertTrue(applied is MoveResult.Success, case.id)
            assertTrue(engine.isValidState(applied.state), case.id)
        }
    }

    @Test
    fun `cancelled drag restores the original board state and permits another pointer`() {
        val engine = PuzzleEngine(openLevel())
        val controller = VehicleMovementController(engine)

        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
        controller.dragTo(engine.initialState, 0.8f)
        assertTrue(requireNotNull(controller.pose()).column > 1f)
        controller.cancelDrag()

        assertNull(controller.pose())
        assertFalse(controller.isDragging)
        assertNull(controller.advance(1f / 60f))
        assertTrue(controller.begin(engine.initialState, "car", maximumSpeedCellsPerSecond = 2f))
    }

    private fun advanceUntilComplete(controller: VehicleMovementController): VehicleMotionCompletion {
        repeat(240) {
            controller.advance(1f / 60f)?.let { return it }
        }
        error("Vehicle movement did not settle within the bounded test duration.")
    }

    private data class ApproachCase(
        val id: String,
        val moving: Vehicle,
        val blocker: Vehicle?,
        val direction: Int,
        val expectedDistance: Int,
        val expectedBlockerId: String?
    )

    private fun openLevel() = LevelDefinition(
        id = "open-lane",
        title = "Open Lane",
        board = BoardSize(4, 5),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT)
        ),
        schemaVersion = 2
    )

    private fun blockedLevel() = LevelDefinition(
        id = "blocked-lane",
        title = "Blocked Lane",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("blocker", Orientation.VERTICAL, 2, 2, 3)
        ),
        schemaVersion = 2
    )

    private fun curbLevel() = LevelDefinition(
        id = "curb-lane",
        title = "Curb Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun exitLevel() = LevelDefinition(
        id = "exit-lane",
        title = "Exit Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.RIGHT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.RIGHT)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun reverseExitLevel() = LevelDefinition(
        id = "reverse-exit-lane",
        title = "Reverse Exit Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.LEFT, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.RIGHT)
        ),
        schemaVersion = 5,
        optimalMoveCount = 1,
        pedestrianNavigation = PedestrianNavigationConfig(
            populationLimit = 0,
            randomSeed = 1L,
            minimumSpeedCellsPerSecond = 0.25f,
            maximumSpeedCellsPerSecond = 0.5f,
            spawnIntervalSeconds = 1f,
            walkableAreas = emptySet(),
            crossings = emptyList(),
            routes = emptyList()
        )
    )

    private fun verticalOpenLevel() = LevelDefinition(
        id = "vertical-open-lane",
        title = "Vertical Open Lane",
        board = BoardSize(4, 4),
        exits = listOf(Exit(ExitSide.BOTTOM, 1)),
        targetVehicleId = "car",
        vehicles = listOf(
            Vehicle("car", Orientation.VERTICAL, 2, 1, 1, frontSide = ExitSide.BOTTOM)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun nonConflictingLevel() = LevelDefinition(
        id = "parallel-lanes",
        title = "Parallel Lanes",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        )
    )

    private fun crossingRoutesLevel() = LevelDefinition(
        id = "crossing-routes",
        title = "Crossing Routes",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("vertical", Orientation.VERTICAL, 2, 0, 3)
        )
    )
}
