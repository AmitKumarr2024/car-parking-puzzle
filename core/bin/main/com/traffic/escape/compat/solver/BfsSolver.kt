package com.traffic.escape.compat.solver

import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Move

sealed interface SolverResult {
    val exploredStates: Int
    val expandedStates: Int
    val generatedMoves: Int

    data class Solved(
        val solution: List<Move>,
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int,
        val optimalSolutionCount: Int? = 1,
        val minimumRepositionCount: Int? = null
    ) : SolverResult

    data class Unsolvable(
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int
    ) : SolverResult

    data class SearchLimitExceeded(
        override val exploredStates: Int,
        override val expandedStates: Int,
        override val generatedMoves: Int,
        val limit: Int
    ) : SolverResult

    data class InvalidLevel(val errors: List<String>) : SolverResult {
        override val exploredStates = 0
        override val expandedStates = 0
        override val generatedMoves = 0
    }
}

object SolverStateKey {
    fun serialize(engine: PuzzleEngine, state: BoardState): String {
        require(state.positions.size == engine.vehicles.size) { "State does not match this level." }
        return buildString {
            append("target=").append(if (state.targetEscaped) '1' else '0')
            engine.vehicles.forEachIndexed { index, vehicle ->
                val position = state.positions[index]
                append('|')
                    .append(vehicle.id.length).append(':').append(vehicle.id)
                    .append('@').append(position.row).append(',').append(position.column)
                    .append(if (vehicle.id in state.clearedVehicleIds) '1' else '0')
                    .append(if (vehicle.id in state.departingVehicleIds) '1' else '0')
            }
            val knownIds = engine.vehicles.mapTo(mutableSetOf()) { it.id }
            state.clearedVehicleIds.filterNot(knownIds::contains).sorted().forEach {
                append("|unknown-cleared:").append(it.length).append(':').append(it)
            }
            state.departingVehicleIds.filterNot(knownIds::contains).sorted().forEach {
                append("|unknown-departing:").append(it.length).append(':').append(it)
            }
        }
    }
}

class BfsSolver(private val maxStates: Int = DEFAULT_MAX_STATES) {
    init {
        require(maxStates > 0) { "Search limit must be positive." }
    }

    fun solve(level: LevelDefinition, initialState: BoardState? = null): SolverResult {
        val validation = BoardValidator.validate(level)
        if (!validation.isValid) return SolverResult.InvalidLevel(validation.errors)

        val engine = PuzzleEngine(level)
        val start = initialState ?: engine.initialState
        val stateErrors = engine.validateState(start)
        if (stateErrors.isNotEmpty()) return SolverResult.InvalidLevel(stateErrors)
        if (engine.isLevelComplete(start)) {
            return SolverResult.Solved(emptyList(), 1, 0, 0, minimumRepositionCount = 0)
        }
        if (maxStates < 1) {
            return SolverResult.SearchLimitExceeded(0, 0, 0, maxStates)
        }

        val startKey = SolverStateKey.serialize(engine, start)
        val queue = ArrayDeque<String>()
        val nodes = linkedMapOf(
            startKey to SearchNode(
                start,
                previousKey = null,
                move = null,
                depth = 0,
                shortestPathCount = 1,
                minimumRepositionCount = 0
            )
        )
        queue.addLast(startKey)
        var expanded = 0
        var generated = 0
        var goalKey: String? = null
        var goalDepth: Int? = null
        val goalKeys = mutableSetOf<String>()
        var multiplicityComplete = true

        search@ while (queue.isNotEmpty()) {
            val currentKey = queue.removeFirst()
            val node = nodes.getValue(currentKey)
            if (goalDepth != null && node.depth >= goalDepth) continue
            val state = node.state
            val moves = availableMoves(engine, state)
            expanded++
            generated += moves.size

            for (move in moves) {
                val applied = engine.applyMove(state, move)
                if (applied !is MoveResult.Success) continue
                val next = applied.state
                val nextDepth = node.depth + 1
                val nextKey = SolverStateKey.serialize(engine, next)
                val existing = nodes[nextKey]
                if (existing != null) {
                    if (existing.depth == nextDepth) {
                        existing.shortestPathCount =
                            (existing.shortestPathCount + node.shortestPathCount).coerceAtMost(2)
                        val repositionCount = node.minimumRepositionCount + if (move.escapes) 0 else 1
                        if (repositionCount < existing.minimumRepositionCount) {
                            existing.minimumRepositionCount = repositionCount
                            existing.previousKey = currentKey
                            existing.move = move
                        }
                    }
                    continue
                }
                if (nodes.size >= maxStates) {
                    if (goalKey == null) {
                        return SolverResult.SearchLimitExceeded(nodes.size, expanded, generated, maxStates)
                    }
                    multiplicityComplete = false
                    break@search
                }
                nodes[nextKey] = SearchNode(
                    state = next,
                    previousKey = currentKey,
                    move = move,
                    depth = nextDepth,
                    shortestPathCount = node.shortestPathCount,
                    minimumRepositionCount = node.minimumRepositionCount + if (move.escapes) 0 else 1
                )
                if (engine.isLevelComplete(next)) {
                    if (goalKey == null) {
                        goalKey = nextKey
                        goalDepth = nextDepth
                    }
                    if (nextDepth == goalDepth) goalKeys += nextKey
                    continue
                }
                if (goalDepth == null || nextDepth < goalDepth) {
                    queue.addLast(nextKey)
                }
            }
        }
        val solvedKey = goalKeys.minByOrNull { nodes.getValue(it).minimumRepositionCount } ?: goalKey
        if (solvedKey != null) {
            val solution = reconstruct(startKey, solvedKey, nodes)
            verifySolution(engine, start, solution)
            val pathCount = goalKeys.sumOf { nodes.getValue(it).shortestPathCount }.coerceAtMost(2)
            return SolverResult.Solved(
                solution,
                nodes.size,
                expanded,
                generated,
                optimalSolutionCount = if (multiplicityComplete || pathCount >= 2) pathCount else null,
                minimumRepositionCount = nodes.getValue(solvedKey).minimumRepositionCount
                    .takeIf { multiplicityComplete }
            )
        }
        return SolverResult.Unsolvable(nodes.size, expanded, generated)
    }

    fun blockingVehicles(level: LevelDefinition, state: BoardState, move: Move): List<String> =
        PuzzleEngine(level).blockingVehicles(state, move)

    private fun availableMoves(engine: PuzzleEngine, state: BoardState): List<Move> {
        if (engine.level.schemaVersion >= FLEXIBLE_EXIT_SCHEMA) {
            val exits = engine.exitMoves(state)
            // In all-vehicles-must-exit levels, an available exit only removes occupancy.
            // Taking it first cannot block a later move, so slides are unnecessary until
            // every currently available exit has been explored.
            if (exits.isNotEmpty()) return exits
        }
        val result = mutableListOf<Move>()
        engine.vehicles.forEach { vehicle ->
            listOf(1, -1).forEach { direction ->
                val max = engine.maxMovementDistance(state, vehicle.id, direction)
                for (distance in max downTo 1) {
                    result += Move(vehicle.id, direction * distance)
                }
            }
        }
        result += engine.exitMoves(state)
        return result
    }

    private fun reconstruct(
        startKey: String,
        goalKey: String,
        nodes: Map<String, SearchNode>
    ): List<Move> {
        val reversed = mutableListOf<Move>()
        var current = goalKey
        while (current != startKey) {
            val node = nodes[current] ?: error("Missing state while reconstructing solution.")
            reversed += node.move ?: error("Missing predecessor move while reconstructing solution.")
            current = node.previousKey ?: error("Missing predecessor while reconstructing solution.")
        }
        return reversed.asReversed()
    }

    private fun verifySolution(engine: PuzzleEngine, start: BoardState, solution: List<Move>) {
        var state = start
        solution.forEach { move ->
            val result = engine.applyMove(state, move)
            check(result is MoveResult.Success) {
                "Solver produced an invalid move '${move.vehicleId}' (${move.deltaCells} cells)."
            }
            state = result.state
        }
        check(engine.isLevelComplete(state)) { "Solver solution did not clear every required vehicle." }
    }

    private data class SearchNode(
        val state: BoardState,
        var previousKey: String?,
        var move: Move?,
        val depth: Int,
        var shortestPathCount: Int,
        var minimumRepositionCount: Int
    )

    private companion object {
        const val DEFAULT_MAX_STATES = 250_000
        const val FLEXIBLE_EXIT_SCHEMA = 5
    }
}
