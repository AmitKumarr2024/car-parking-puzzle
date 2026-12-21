package com.traffic.escape.compat

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.screens.clearPathStepMessage
import com.traffic.escape.compat.screens.visualEffectDelta
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.HintPlan
import com.traffic.escape.compat.solver.HintPlanner
import com.traffic.escape.compat.solver.HintUnavailableReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class HintPlannerTest {
    @Test
    fun `valid hints advance from a blocker move to the target exit`() {
        val level = solvableLevel()
        val engine = PuzzleEngine(level)
        val planner = HintPlanner()

        val firstHint = assertIs<HintPlan.Suggested>(planner.plan(level, engine.initialState))
        assertEquals(2, firstHint.remainingMoves)
        assertEquals("blocker", firstHint.move.vehicleId)
        assertIs<MoveResult.Success>(engine.applyMove(engine.initialState, firstHint.move))

        val afterBlockerMoves = assertIs<MoveResult.Success>(
            engine.applyMove(engine.initialState, Move("blocker", 1))
        ).state
        val finalHint = assertIs<HintPlan.Suggested>(planner.plan(level, afterBlockerMoves))
        assertEquals("target", finalHint.move.vehicleId)
        assertTrue(finalHint.move.escapes)
        assertEquals(ExitSide.RIGHT, finalHint.direction)
        assertIs<MoveResult.Success>(engine.applyMove(afterBlockerMoves, finalHint.move))
    }

    @Test
    fun `planner safely handles solved invalid unsolvable and search-limited boards`() {
        val level = solvableLevel()
        val engine = PuzzleEngine(level)
        assertEquals(
            HintPlan.AlreadySolved,
            HintPlanner().plan(level, engine.initialState.copy(targetEscaped = true))
        )

        val overlapping = engine.initialState.copy(
            positions = listOf(Position(2, 0), Position(2, 0))
        )
        assertEquals(
            HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD),
            HintPlanner().plan(level, overlapping)
        )

        val blockedLevel = LevelDefinition(
            id = "unavailable-hint",
            title = "Unavailable Hint",
            board = BoardSize(3, 3),
            exits = listOf(Exit(ExitSide.RIGHT, 1)),
            targetVehicleId = "target",
            vehicles = listOf(
                Vehicle("target", Orientation.HORIZONTAL, 2, 1, 0),
                Vehicle("blocker", Orientation.VERTICAL, 2, 0, 2)
            )
        )
        assertEquals(
            HintPlan.Unavailable(HintUnavailableReason.UNSOLVABLE),
            HintPlanner().plan(blockedLevel, PuzzleEngine(blockedLevel).initialState)
        )

        assertEquals(
            HintPlan.Unavailable(HintUnavailableReason.SEARCH_LIMIT),
            HintPlanner(BfsSolver(maxStates = 1)).plan(level, engine.initialState)
        )
        assertEquals(
            HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD),
            HintPlanner().plan(level, BoardState(positions = emptyList()))
        )
    }

    @Test
    fun `clear path text is advisory and slow motion scales visual effects only`() {
        val message = clearPathStepMessage(
            remainingMoves = 2,
            vehicleId = "blocker",
            direction = ExitSide.BOTTOM,
            move = Move("blocker", 1)
        )
        assertEquals("Clear Path (2 moves): move blocker down 1 space", message)
        assertEquals(1f, visualEffectDelta(1f, slowMotionActive = false))
        assertEquals(0.35f, visualEffectDelta(1f, slowMotionActive = true))
    }

    private fun solvableLevel() = LevelDefinition(
        id = "hint-planner-test",
        title = "Hint Planner Test",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 0),
            Vehicle("blocker", Orientation.VERTICAL, 2, 2, 3)
        )
    )
}
