package com.traffic.escape.compat.solver

import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation

internal sealed interface HintPlan {
    data class Suggested(
        val move: Move,
        val direction: ExitSide,
        val remainingMoves: Int
    ) : HintPlan

    data object AlreadySolved : HintPlan

    data class Unavailable(val reason: HintUnavailableReason) : HintPlan
}

internal enum class HintUnavailableReason {
    UNSOLVABLE,
    SEARCH_LIMIT,
    INVALID_BOARD
}

internal class HintPlanner(
    private val solver: BfsSolver = BfsSolver()
) {
    fun plan(level: LevelDefinition, state: BoardState): HintPlan {
        return when (val result = solver.solve(level, state)) {
            is SolverResult.Solved -> {
                val move = result.solution.firstOrNull() ?: return HintPlan.AlreadySolved
                val engine = PuzzleEngine(level)
                if (engine.applyMove(state, move) !is MoveResult.Success) {
                    return HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD)
                }
                val vehicle = engine.vehicles.firstOrNull { it.id == move.vehicleId }
                    ?: return HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD)
                val direction = if (move.escapes) {
                    engine.exitForMove(state, move)?.side
                        ?: return HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD)
                } else {
                    when (vehicle.orientation) {
                        Orientation.HORIZONTAL -> if (move.deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
                        Orientation.VERTICAL -> if (move.deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
                    }
                }
                HintPlan.Suggested(move, direction, result.solution.size)
            }
            is SolverResult.Unsolvable -> HintPlan.Unavailable(HintUnavailableReason.UNSOLVABLE)
            is SolverResult.SearchLimitExceeded -> HintPlan.Unavailable(HintUnavailableReason.SEARCH_LIMIT)
            is SolverResult.InvalidLevel -> HintPlan.Unavailable(HintUnavailableReason.INVALID_BOARD)
        }
    }
}
