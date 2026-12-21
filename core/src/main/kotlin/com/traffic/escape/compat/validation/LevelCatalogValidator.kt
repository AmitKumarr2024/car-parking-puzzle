package com.traffic.escape.compat.validation

import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDifficulty
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.DifficultyReport
import com.traffic.escape.compat.solver.LevelDifficultyAnalyzer
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RoadNetworkLayout

data class CatalogLevelAnalysis(
    val solution: List<Move>,
    val difficulty: DifficultyReport,
    val hasMultipleOptimalSolutions: Boolean?,
    val requiredRepositionCount: Int?,
    val repositionedVehicleIds: List<String>
)

data class LevelCatalogReport(
    val errors: List<String>,
    val warnings: List<String>,
    val analyses: Map<String, CatalogLevelAnalysis>
) {
    val isValid: Boolean
        get() = errors.isEmpty()
}

object LevelCatalogValidator {
    fun validate(
        levels: List<LevelDefinition>,
        minimumNonTrivialMoves: Int = 2,
        solver: BfsSolver = BfsSolver()
    ): LevelCatalogReport {
        require(minimumNonTrivialMoves > 0) { "Minimum solution threshold must be positive." }
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val analyses = linkedMapOf<String, CatalogLevelAnalysis>()

        if (levels.isEmpty()) errors += "Production level catalog is empty."
        levels.groupBy { it.id }.filterValues { it.size > 1 }.keys.sorted().forEach { id ->
            errors += "Duplicate level ID '$id'."
        }
        levels.groupBy(::layoutFingerprint).filterValues { it.size > 1 }.values.forEach { duplicates ->
            val ids = duplicates.map { it.id }.sorted()
            errors += "Duplicate level layouts: ${ids.joinToString()}."
        }

        levels.forEach { level ->
            val prefix = "Level '${level.id}': "
            if (level.board !in SUPPORTED_PRODUCTION_BOARDS) {
                errors += "${prefix}production board must use one of the supported row-by-column dimensions."
            }
            if (level.schemaVersion >= 6) {
                val expectedBoard = when (level.difficulty) {
                    LevelDifficulty.EASY -> BoardSize(rows = 6, columns = 6)
                    LevelDifficulty.MEDIUM -> BoardSize(rows = 6, columns = 8)
                    LevelDifficulty.HARD -> BoardSize(rows = 6, columns = 10)
                    null -> null
                }
                if (expectedBoard != null && level.board != expectedBoard) {
                    errors += "${prefix}${level.difficulty} difficulty requires a ${expectedBoard.rows}-row by ${expectedBoard.columns}-column board."
                }
            }
            if (level.schemaVersion < MIN_PRODUCTION_SCHEMA) {
                errors += "${prefix}production levels must use schema $MIN_PRODUCTION_SCHEMA or newer."
            }

            val structuralErrors = BoardValidator.validate(level).errors
            structuralErrors.forEach { errors += "$prefix$it" }
            if (structuralErrors.isNotEmpty()) return@forEach

            level.exits.filterNot { exit -> level.vehicles.any { vehicle -> vehicleUsesExitLane(vehicle.orientation, vehicle.row, vehicle.column, exit) } }
                .forEach { exit ->
                    errors += "${prefix}exit ${exit.side.name} ${exit.position} has no vehicle aligned to its lane."
                }
            if (!roadRoutesConnected(level)) {
                errors += "${prefix}one or more exits do not connect to every road outlet."
            }

            when (val result = solver.solve(level)) {
                is SolverResult.Solved -> {
                    if (level.optimalMoveCount != result.solution.size) {
                        errors += "${prefix}declared optimalMoves ${level.optimalMoveCount} does not match solver optimum ${result.solution.size}."
                    }
                    val difficulty = LevelDifficultyAnalyzer(solver).analyze(result)
                    if (level.difficulty != null && difficulty.difficulty.name != level.difficulty.name) {
                        errors += "${prefix}declared difficulty ${level.difficulty} does not match solver-derived difficulty ${difficulty.difficulty}."
                    }
                    if (level.schemaVersion >= 6 && result.optimalSolutionCount?.let { it >= 2 } != true) {
                        errors += "${prefix}must have at least two verified shortest solutions."
                    }
                    if (result.solution.size < minimumNonTrivialMoves) {
                        warnings += "${prefix}optimal solution (${result.solution.size}) is below the configured $minimumNonTrivialMoves-move triviality threshold."
                    }
                    analyses[level.id] = CatalogLevelAnalysis(
                        solution = result.solution,
                        difficulty = difficulty,
                        hasMultipleOptimalSolutions = result.optimalSolutionCount?.let { it > 1 },
                        requiredRepositionCount = result.minimumRepositionCount,
                        repositionedVehicleIds = result.solution
                            .filterNot { it.escapes }
                            .map { it.vehicleId }
                            .distinct()
                    )
                }
                is SolverResult.Unsolvable ->
                    errors += "${prefix}has no solution after exploring ${result.exploredStates} states."
                is SolverResult.SearchLimitExceeded ->
                    errors += "${prefix}solver state limit ${result.limit} was reached after ${result.exploredStates} states."
                is SolverResult.InvalidLevel ->
                    errors += "${prefix}solver rejected the level: ${result.errors.joinToString(" ")}"
            }
        }

        return LevelCatalogReport(errors.distinct(), warnings.distinct(), analyses)
    }

    private fun roadRoutesConnected(level: LevelDefinition): Boolean {
        val layout = GameLayout.create(720f, 1600f, level.board)
        val network = RoadNetworkLayout.create(level, layout)
        return network.openings.all { (exit, openingId) ->
            ExitSide.entries.all { side ->
                val outletId = network.outlets[side]
                outletId != null && network.isConnected(openingId, outletId)
            }
        }
    }

    private fun layoutFingerprint(level: LevelDefinition): String = buildString {
        append(level.board.rows).append('x').append(level.board.columns).append('|')
        append(level.exits.map { "${it.side}:${it.position}" }.sorted().joinToString(","))
        append('|')
        append(
            level.vehicles.map { vehicle ->
                listOf(
                    vehicle.orientation.name,
                    vehicle.length.toString(),
                    vehicle.row.toString(),
                    vehicle.column.toString(),
                    vehicle.frontSide.name,
                    (vehicle.id == level.targetVehicleId).toString()
                ).joinToString(":")
            }.sorted().joinToString(",")
        )
    }

    private fun vehicleUsesExitLane(
        orientation: Orientation,
        row: Int,
        column: Int,
        exit: Exit
    ): Boolean = when (exit.side) {
        ExitSide.LEFT, ExitSide.RIGHT -> orientation == Orientation.HORIZONTAL && row == exit.position
        ExitSide.TOP, ExitSide.BOTTOM -> orientation == Orientation.VERTICAL && column == exit.position
    }

    private const val MIN_PRODUCTION_SCHEMA = 5
    private val SUPPORTED_PRODUCTION_BOARDS = setOf(
        BoardSize(rows = 12, columns = 8),
        BoardSize(rows = 6, columns = 6),
        BoardSize(rows = 6, columns = 8),
        BoardSize(rows = 6, columns = 10)
    )
}
