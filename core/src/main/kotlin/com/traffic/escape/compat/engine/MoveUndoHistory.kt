package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState

internal data class MoveUndoSnapshot(
    val state: BoardState,
    val moves: Int
)

internal class MoveUndoHistory {
    private val snapshots = mutableListOf<MoveUndoSnapshot>()

    val canUndo: Boolean
        get() = snapshots.isNotEmpty()

    fun record(
        result: MoveResult,
        previousState: BoardState,
        movesBefore: Int,
        exitRequested: Boolean = false,
        isValidState: (BoardState) -> Boolean = { true }
    ) {
        require(movesBefore >= 0)
        if (result is MoveResult.Success && !result.move.escapes && !exitRequested) {
            check(isValidState(previousState)) { "Undo history cannot record an invalid previous state." }
            snapshots += MoveUndoSnapshot(previousState, movesBefore)
        }
    }

    fun peekLast(): MoveUndoSnapshot? = snapshots.lastOrNull()

    fun takeLast(isValidState: (BoardState) -> Boolean = { true }): MoveUndoSnapshot? {
        val snapshot = snapshots.lastOrNull() ?: return null
        if (!isValidState(snapshot.state)) return null
        snapshots.removeAt(snapshots.lastIndex)
        return snapshot
    }

    fun clear() {
        snapshots.clear()
    }
}

internal fun undoIsAllowed(
    hasValidHistory: Boolean,
    hasActiveExit: Boolean,
    hasActiveMovement: Boolean,
    levelComplete: Boolean
): Boolean = hasValidHistory && !hasActiveExit && !hasActiveMovement && !levelComplete
