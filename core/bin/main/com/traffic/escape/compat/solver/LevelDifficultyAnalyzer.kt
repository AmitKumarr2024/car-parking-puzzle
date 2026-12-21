package com.traffic.escape.compat.solver

import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelDifficulty

enum class DifficultyCategory {
    EASY,
    MEDIUM,
    HARD,
    UNKNOWN
}

fun pedestrianDifficultyCategory(populationLimit: Int?): DifficultyCategory =
    when (populationLimit) {
        1 -> DifficultyCategory.EASY
        2 -> DifficultyCategory.MEDIUM
        3 -> DifficultyCategory.HARD
        else -> DifficultyCategory.UNKNOWN
    }

fun displayedDifficultyCategory(level: LevelDefinition): DifficultyCategory =
    when (level.difficulty) {
        LevelDifficulty.EASY -> DifficultyCategory.EASY
        LevelDifficulty.MEDIUM -> DifficultyCategory.MEDIUM
        LevelDifficulty.HARD -> DifficultyCategory.HARD
        null -> pedestrianDifficultyCategory(level.pedestrianNavigation?.populationLimit)
    }

data class DifficultyReport(
    val solvable: Boolean,
    val shortestSolutionMoves: Int?,
    val exploredStates: Int,
    val expandedStates: Int,
    val generatedMoves: Int,
    val averageAvailableMoves: Double,
    val requiredRepositionMoves: Int?,
    val difficulty: DifficultyCategory
)

class LevelDifficultyAnalyzer(private val solver: BfsSolver = BfsSolver()) {
    fun analyze(level: LevelDefinition): DifficultyReport = analyze(solver.solve(level))

    fun analyze(result: SolverResult): DifficultyReport {
        val solved = result as? SolverResult.Solved
        val average = if (result.expandedStates == 0) 0.0
        else result.generatedMoves.toDouble() / result.expandedStates
        val requiredRepositions = solved?.minimumRepositionCount
        val difficulty = when {
            solved == null -> DifficultyCategory.UNKNOWN
            requiredRepositions == null -> DifficultyCategory.UNKNOWN
            requiredRepositions >= 2 &&
                (result.exploredStates > HIGH_COMPLEXITY_STATE_THRESHOLD ||
                    (solved.solution.size > 8 && average > 7.0)) ->
                DifficultyCategory.HARD
            requiredRepositions > 0 || result.exploredStates > HIGH_COMPLEXITY_STATE_THRESHOLD ->
                DifficultyCategory.MEDIUM
            else -> DifficultyCategory.EASY
        }
        return DifficultyReport(
            solvable = solved != null,
            shortestSolutionMoves = solved?.solution?.size,
            exploredStates = result.exploredStates,
            expandedStates = result.expandedStates,
            generatedMoves = result.generatedMoves,
            averageAvailableMoves = average,
            requiredRepositionMoves = requiredRepositions,
            difficulty = difficulty
        )
    }

    private companion object {
        const val HIGH_COMPLEXITY_STATE_THRESHOLD = 8_000
    }
}
