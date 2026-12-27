package com.traffic.escape.compat.engine

import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.ContinuousPosition
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Move
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign

data class VehicleMotionPose(
    val vehicleId: String,
    val row: Float,
    val column: Float
)

data class VehicleMotionImpact(
    val movingVehicleId: String,
    val struckVehicleId: String? = null,
    val curbId: String? = null,
    val normalX: Float,
    val normalY: Float,
    val outcome: MovementOutcome = MovementOutcome.BLOCKED
)

data class VehicleMotionCompletion(
    val vehicleId: String,
    val move: Move?,
    val exitRequested: Boolean,
    val finalPosition: ContinuousPosition,
    val moved: Boolean,
    val exitDirection: Int? = null
) {
    val outcome: MovementOutcome
        get() = when {
            exitRequested -> MovementOutcome.EXITED
            moved -> MovementOutcome.MOVED
            else -> MovementOutcome.IGNORED
        }
}

data class VehicleMotionDiagnostics(
        val negativeLimitCells: Float,
        val positiveLimitCells: Float,
        val negativeBlockerId: String?,
        val positiveBlockerId: String?,
        val offsetCells: Float,
        val targetOffsetCells: Float,
        val reservedCells: Set<Position>,
        val exitRequested: Boolean,
        val released: Boolean
)

data class VehicleMovementTuning(
    val accelerationCellsPerSecondSquared: Float = 8f
) {
    init {
        require(accelerationCellsPerSecondSquared.isFinite() && accelerationCellsPerSecondSquared > 0f)
    }
}

class VehicleMovementController(
    private val engine: PuzzleEngine,
    private val tuning: VehicleMovementTuning = VehicleMovementTuning()
) {
    private val activeMotions = linkedMapOf<String, ActiveMotion>()
    private var draggingVehicleId: String? = null

    val activeVehicleId: String?
        get() = draggingVehicleId ?: activeMotions.keys.firstOrNull()

    val isDragging: Boolean
        get() = draggingVehicleId != null

    val movingVehicleIds: Set<String>
        get() = activeMotions.keys.toSet()

    val reservedCells: Set<Position>
        get() = activeMotions.values.flatMapTo(linkedSetOf()) { it.reservedCells }

    fun reservedCellsExcept(vehicleId: String): Set<Position> =
        activeMotions.values
            .filter { it.vehicle.id != vehicleId }
            .flatMapTo(linkedSetOf()) { it.reservedCells }

    fun isMoving(vehicleId: String): Boolean = vehicleId in activeMotions

    fun diagnostics(vehicleId: String): VehicleMotionDiagnostics? {
        val motion = activeMotions[vehicleId] ?: return null
        return VehicleMotionDiagnostics(
            negativeLimitCells = motion.negativeLimit,
            positiveLimitCells = motion.positiveLimit,
            negativeBlockerId = motion.negativeBlockerId,
            positiveBlockerId = motion.positiveBlockerId,
            offsetCells = motion.offset,
            targetOffsetCells = motion.targetOffset,
            reservedCells = motion.reservedCells.toSet(),
            exitRequested = motion.exitRequested,
            released = motion.released
        )
    }

    fun begin(state: BoardState, vehicleId: String, maximumSpeedCellsPerSecond: Float): Boolean =
        begin(
            state,
            vehicleId,
            maximumSpeedCellsPerSecond,
            continuousPositions(state)
        )

    fun begin(
        state: BoardState,
        vehicleId: String,
        maximumSpeedCellsPerSecond: Float,
        positions: Map<String, ContinuousPosition>
    ): Boolean {
        if (draggingVehicleId != null || !maximumSpeedCellsPerSecond.isFinite() ||
            maximumSpeedCellsPerSecond <= 0f || engine.isLevelComplete(state) ||
            vehicleId in activeMotions
        ) return false
        val index = engine.vehicles.indexOfFirst { it.id == vehicleId }
        if (index < 0 || engine.isVehicleCleared(state, vehicleId) ||
            vehicleId in state.departingVehicleIds
        ) return false
        val vehicle = engine.vehicles[index]
        val effectivePositions = positionsIncludingActiveMotions(state, positions)
        val origin = effectivePositions[vehicleId] ?: ContinuousPosition(
            state.positions[index].row.toFloat(),
            state.positions[index].column.toFloat()
        )
        val negativeLimit = movementLimit(state, vehicle, origin, -1, effectivePositions)
        val positiveLimit = movementLimit(state, vehicle, origin, 1, effectivePositions)
        val motion = ActiveMotion(
            vehicle = vehicle,
            originRow = origin.row,
            originColumn = origin.column,
            negativeLimit = negativeLimit.distance,
            positiveLimit = positiveLimit.distance,
            negativeBlockerId = negativeLimit.blockerId,
            positiveBlockerId = positiveLimit.blockerId,
            negativeAtBoundary = negativeLimit.atBoardBoundary,
            positiveAtBoundary = positiveLimit.atBoardBoundary,
            positionsAtBegin = effectivePositions,
            maximumSpeed = maximumSpeedCellsPerSecond
        )
        motion.reservedCells = routeCells(motion, 0f)
        if (reservationOwner(motion.reservedCells, vehicleId) != null) return false
        activeMotions[vehicleId] = motion
        draggingVehicleId = vehicleId
        return true
    }

    fun dragTo(state: BoardState, requestedDeltaCells: Float): VehicleMotionImpact? {
        val vehicleId = draggingVehicleId ?: return null
        val motion = activeMotions[vehicleId] ?: return null
        if (motion.released || !requestedDeltaCells.isFinite()) return null

        val direction = if (requestedDeltaCells < 0f) -1 else 1
        val limit = if (direction < 0) motion.negativeLimit else motion.positiveLimit
        val atBoardBoundary = if (direction < 0) {
            motion.negativeAtBoundary
        } else {
            motion.positiveAtBoundary
        }
        val clamped = requestedDeltaCells.coerceIn(
            -motion.negativeLimit,
            motion.positiveLimit
        )
        val beyondLimit = abs(requestedDeltaCells) > limit + EXIT_DRAG_OVERTRAVEL_CELLS
        val canExit = beyondLimit && atBoardBoundary &&
            canExitInDirection(state, motion, direction)
        val candidateRoute = routeCells(motion, clamped)
        val blockingVehicleId = reservationOwner(candidateRoute, vehicleId)
        if (blockingVehicleId != null) {
            return blockedImpact(motion, direction, blockingVehicleId)
        }

        motion.targetOffset = clamped
        motion.offset = clamped
        motion.velocity = 0f
        motion.accumulator = 0f
        motion.reservedCells = candidateRoute
        motion.exitRequested = canExit
        motion.exitDirection = if (canExit) direction else 0

        if (!beyondLimit || canExit) {
            motion.impactLatched = false
            return null
        }
        return blockedImpact(
            motion,
            direction,
            if (direction < 0) motion.negativeBlockerId else motion.positiveBlockerId
        )
    }

    fun release() {
        val vehicleId = draggingVehicleId ?: return
        val motion = activeMotions[vehicleId] ?: return
        if (motion.released) return
        motion.released = true
        motion.targetOffset = if (motion.exitRequested) {
            (motion.exitDirection * if (motion.exitDirection < 0) motion.negativeLimit else motion.positiveLimit)
                .toFloat()
        } else {
            snappedGridOffset(motion, motion.targetOffset)
        }
        motion.reservedCells = routeCells(motion, motion.targetOffset)
        draggingVehicleId = null
    }

    fun cancelDrag() {
        val vehicleId = draggingVehicleId ?: return
        activeMotions.remove(vehicleId)
        draggingVehicleId = null
    }

    fun advance(deltaSeconds: Float): VehicleMotionCompletion? {
        require(deltaSeconds >= 0f && deltaSeconds.isFinite())
        val frameStep = deltaSeconds.coerceAtMost(MAX_FRAME_STEP_SECONDS)
        activeMotions.values.forEach { motion ->
            motion.accumulator = (motion.accumulator + frameStep)
                .coerceAtMost(FIXED_STEP_SECONDS * MAX_CATCH_UP_STEPS)
            var steps = 0
            while (motion.accumulator >= FIXED_STEP_SECONDS && steps < MAX_CATCH_UP_STEPS) {
                simulateStep(motion, FIXED_STEP_SECONDS)
                motion.accumulator -= FIXED_STEP_SECONDS
                steps++
            }
        }

        val completed = activeMotions.values.firstOrNull { motion ->
            motion.released &&
                abs(motion.offset - motion.targetOffset) <= SETTLED_EPSILON &&
                abs(motion.velocity) <= SETTLED_EPSILON
        } ?: return null
        val deltaCells = completed.offset.roundToInt()
        val finalPosition = when (completed.vehicle.orientation) {
            Orientation.HORIZONTAL -> ContinuousPosition(
                completed.originRow,
                completed.originColumn + completed.offset
            )
            Orientation.VERTICAL -> ContinuousPosition(
                completed.originRow + completed.offset,
                completed.originColumn
            )
        }
        val moved = abs(completed.offset) > MOVEMENT_EPSILON
        val completion = VehicleMotionCompletion(
            vehicleId = completed.vehicle.id,
            move = deltaCells.takeIf { it != 0 }?.let { Move(completed.vehicle.id, it) },
            exitRequested = completed.exitRequested,
            finalPosition = finalPosition,
            moved = moved,
            exitDirection = completed.exitDirection.takeIf { completed.exitRequested }
        )
        activeMotions.remove(completed.vehicle.id)
        return completion
    }

    fun pose(): VehicleMotionPose? =
        (draggingVehicleId ?: activeMotions.keys.firstOrNull())?.let(::pose)

    fun pose(vehicleId: String): VehicleMotionPose? {
        val motion = activeMotions[vehicleId] ?: return null
        return when (motion.vehicle.orientation) {
            Orientation.HORIZONTAL -> VehicleMotionPose(
                motion.vehicle.id,
                motion.originRow.toFloat(),
                motion.originColumn + motion.offset
            )
            Orientation.VERTICAL -> VehicleMotionPose(
                motion.vehicle.id,
                motion.originRow + motion.offset,
                motion.originColumn.toFloat()
            )
        }
    }

    fun poses(): List<VehicleMotionPose> = activeMotions.keys.mapNotNull(::pose)

    fun reset() {
        activeMotions.clear()
        draggingVehicleId = null
    }

    private fun blockedImpact(
        motion: ActiveMotion,
        direction: Int,
        struckVehicleId: String?
    ): VehicleMotionImpact? {
        if (motion.impactLatched) return null
        motion.impactLatched = true
        val curbId = if (struckVehicleId == null) {
            when (motion.vehicle.orientation) {
                Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
                Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
            }.name.lowercase()
        } else {
            null
        }
        return VehicleMotionImpact(
            movingVehicleId = motion.vehicle.id,
            struckVehicleId = struckVehicleId,
            curbId = curbId,
            normalX = if (motion.vehicle.orientation == Orientation.HORIZONTAL) direction.toFloat() else 0f,
            normalY = if (motion.vehicle.orientation == Orientation.VERTICAL) -direction.toFloat() else 0f
        )
    }

    private fun routeCells(motion: ActiveMotion, targetOffset: Float): Set<Position> {
        val cells = linkedSetOf<Position>()
        val endRow = if (motion.vehicle.orientation == Orientation.HORIZONTAL) {
            motion.originRow + 1f
        } else {
            maxOf(motion.originRow, motion.originRow + targetOffset) + motion.vehicle.length
        }
        val startRow = if (motion.vehicle.orientation == Orientation.HORIZONTAL) {
            motion.originRow
        } else {
            minOf(motion.originRow, motion.originRow + targetOffset)
        }
        val endColumn = if (motion.vehicle.orientation == Orientation.HORIZONTAL) {
            maxOf(motion.originColumn, motion.originColumn + targetOffset) + motion.vehicle.length
        } else {
            motion.originColumn + 1f
        }
        val startColumn = if (motion.vehicle.orientation == Orientation.HORIZONTAL) {
            minOf(motion.originColumn, motion.originColumn + targetOffset)
        } else {
            motion.originColumn
        }
        for (row in floor(startRow).toInt()..(ceil(endRow - MOVEMENT_EPSILON).toInt() - 1)) {
            for (column in floor(startColumn).toInt()..
                (ceil(endColumn - MOVEMENT_EPSILON).toInt() - 1)
            ) {
                cells += Position(row, column)
            }
        }
        return cells
    }

    private fun reservationOwner(cells: Set<Position>, exceptVehicleId: String): String? =
        activeMotions.values.firstOrNull { motion ->
            motion.vehicle.id != exceptVehicleId && motion.reservedCells.any(cells::contains)
        }?.vehicle?.id

    private fun continuousPositions(state: BoardState): Map<String, ContinuousPosition> =
        engine.vehicles.mapIndexed { index, vehicle ->
            val position = state.positions[index]
            vehicle.id to ContinuousPosition(position.row.toFloat(), position.column.toFloat())
        }.toMap()

    private fun positionsIncludingActiveMotions(
        state: BoardState,
        positions: Map<String, ContinuousPosition>
    ): Map<String, ContinuousPosition> {
        val effectivePositions = engine.vehicles.mapIndexed { index, vehicle ->
            val fallback = state.positions[index]
            vehicle.id to (positions[vehicle.id] ?: ContinuousPosition(
                fallback.row.toFloat(),
                fallback.column.toFloat()
            ))
        }.toMap().toMutableMap()
        activeMotions.keys.forEach { vehicleId ->
            pose(vehicleId)?.let { motionPose ->
                effectivePositions[vehicleId] = ContinuousPosition(motionPose.row, motionPose.column)
            }
        }
        return effectivePositions
    }

    private fun movementLimit(
        state: BoardState,
        vehicle: Vehicle,
        origin: ContinuousPosition,
        direction: Int,
        positions: Map<String, ContinuousPosition>
    ): MovementLimit {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val ownAlongStart = if (horizontal) origin.column else origin.row
        val ownAlongSize = vehicle.length.toFloat()
        val ownCrossStart = if (horizontal) origin.row else origin.column
        val boardExtent = if (horizontal) engine.level.board.columns else engine.level.board.rows
        val boundaryDistance = if (direction > 0) {
            boardExtent - ownAlongStart - ownAlongSize
        } else {
            ownAlongStart
        }.coerceAtLeast(0f)
        var distance = boundaryDistance
        var blockerId: String? = null

        engine.vehicles.forEach { other ->
            if (other.id == vehicle.id || engine.isVehicleCleared(state, other.id) ||
                other.id in state.departingVehicleIds
            ) return@forEach
            val otherPosition = positions[other.id] ?: return@forEach
            val otherHorizontal = other.orientation == Orientation.HORIZONTAL
            val otherAlongStart = if (horizontal) otherPosition.column else otherPosition.row
            val otherAlongSize = when {
                horizontal && otherHorizontal -> other.length.toFloat()
                horizontal -> 1f
                otherHorizontal -> 1f
                else -> other.length.toFloat()
            }
            val otherCrossStart = if (horizontal) otherPosition.row else otherPosition.column
            val otherCrossSize = when {
                horizontal && otherHorizontal -> 1f
                horizontal -> other.length.toFloat()
                otherHorizontal -> other.length.toFloat()
                else -> 1f
            }
            val crossOverlap = minOf(ownCrossStart + 1f, otherCrossStart + otherCrossSize) -
                maxOf(ownCrossStart, otherCrossStart)
            if (crossOverlap <= MOVEMENT_EPSILON) return@forEach

            val gap = if (direction > 0) {
                otherAlongStart - (ownAlongStart + ownAlongSize)
            } else {
                ownAlongStart - (otherAlongStart + otherAlongSize)
            }
            val overlapsAlong = otherAlongStart < ownAlongStart + ownAlongSize - MOVEMENT_EPSILON &&
                otherAlongStart + otherAlongSize > ownAlongStart + MOVEMENT_EPSILON
            if (overlapsAlong) {
                distance = 0f
                blockerId = other.id
            } else if (gap >= -MOVEMENT_EPSILON && gap < distance - MOVEMENT_EPSILON) {
                distance = gap.coerceAtLeast(0f)
                blockerId = other.id
            }
        }

        return MovementLimit(
            distance = distance,
            blockerId = blockerId,
            atBoardBoundary = blockerId == null &&
                abs(distance - boundaryDistance) <= MOVEMENT_EPSILON
        )
    }

    private fun canExitInDirection(state: BoardState, motion: ActiveMotion, direction: Int): Boolean {
        val vehicle = motion.vehicle
        if (engine.isLevelComplete(state) || engine.isVehicleCleared(state, vehicle.id) ||
            vehicle.id in state.departingVehicleIds ||
            (engine.level.schemaVersion < 3 && vehicle.id != engine.level.targetVehicleId)
        ) return false
        val side = when (vehicle.orientation) {
            Orientation.HORIZONTAL -> if (direction < 0) ExitSide.LEFT else ExitSide.RIGHT
            Orientation.VERTICAL -> if (direction < 0) ExitSide.TOP else ExitSide.BOTTOM
        }
        if (engine.level.schemaVersion in 3..4 && vehicle.frontSide != side) return false
        val position = motion.positionsAtBegin[vehicle.id] ?: return false
        val crossCoordinate = if (vehicle.orientation == Orientation.HORIZONTAL) {
            position.row
        } else {
            position.column
        }
        if (engine.level.exits.none {
                it.side == side && abs(crossCoordinate - it.position) <= MOVEMENT_EPSILON
            }
        ) return false

        val movingHorizontal = vehicle.orientation == Orientation.HORIZONTAL
        val ownAlongStart = if (movingHorizontal) position.column else position.row
        val ownAlongEnd = ownAlongStart + vehicle.length
        val pathStart = if (direction > 0) ownAlongEnd else 0f
        val pathEnd = if (direction > 0) {
            engine.level.board.columns.toFloat()
        } else {
            ownAlongStart
        }
        return engine.vehicles.none { other ->
            if (other.id == vehicle.id || engine.isVehicleCleared(state, other.id) ||
                other.id in state.departingVehicleIds
            ) return@none false
            val otherPosition = motion.positionsAtBegin[other.id] ?: return@none false
            val otherHorizontal = other.orientation == Orientation.HORIZONTAL
            val otherAlongStart = if (movingHorizontal) otherPosition.column else otherPosition.row
            val otherAlongSize = when {
                movingHorizontal && otherHorizontal -> other.length.toFloat()
                movingHorizontal -> 1f
                otherHorizontal -> 1f
                else -> other.length.toFloat()
            }
            val otherCrossStart = if (movingHorizontal) otherPosition.row else otherPosition.column
            val otherCrossSize = when {
                movingHorizontal && otherHorizontal -> 1f
                movingHorizontal -> other.length.toFloat()
                otherHorizontal -> other.length.toFloat()
                else -> 1f
            }
            val crossOverlap = minOf(crossCoordinate + 1f, otherCrossStart + otherCrossSize) -
                maxOf(crossCoordinate, otherCrossStart)
            val alongOverlap = minOf(pathEnd, otherAlongStart + otherAlongSize) -
                maxOf(pathStart, otherAlongStart)
            crossOverlap > MOVEMENT_EPSILON && alongOverlap > MOVEMENT_EPSILON
        }
    }

    private fun simulateStep(motion: ActiveMotion, deltaSeconds: Float) {
        val error = motion.targetOffset - motion.offset
        if (abs(error) <= SETTLED_EPSILON) {
            motion.offset = motion.targetOffset
            motion.velocity = 0f
            return
        }
        val brakingSpeed = kotlin.math.sqrt(2f * tuning.accelerationCellsPerSecondSquared * abs(error))
        val desiredVelocity = error.sign * minOf(motion.maximumSpeed, brakingSpeed)
        val velocityChange = tuning.accelerationCellsPerSecondSquared * deltaSeconds
        motion.velocity = when {
            motion.velocity < desiredVelocity -> minOf(desiredVelocity, motion.velocity + velocityChange)
            motion.velocity > desiredVelocity -> maxOf(desiredVelocity, motion.velocity - velocityChange)
            else -> motion.velocity
        }
        val nextOffset = motion.offset + motion.velocity * deltaSeconds
        if ((motion.targetOffset - motion.offset).sign != (motion.targetOffset - nextOffset).sign) {
            motion.offset = motion.targetOffset
            motion.velocity = 0f
        } else {
            motion.offset = nextOffset
        }
    }

    private fun snappedGridOffset(motion: ActiveMotion, requestedOffset: Float): Float {
        val origin = when (motion.vehicle.orientation) {
            Orientation.HORIZONTAL -> motion.originColumn
            Orientation.VERTICAL -> motion.originRow
        }
        val targetPosition = origin + requestedOffset
        val lowerCell = floor(targetPosition)
        val fraction = targetPosition - lowerCell
        val nearestCell = if (abs(fraction - 0.5f) <= MOVEMENT_EPSILON) {
            lowerCell + if (requestedOffset < 0f) 0f else 1f
        } else {
            targetPosition.roundToInt().toFloat()
        }
        val minimumCell = ceil(origin - motion.negativeLimit - MOVEMENT_EPSILON)
        val maximumCell = floor(origin + motion.positiveLimit + MOVEMENT_EPSILON)
        if (minimumCell > maximumCell) return 0f
        return nearestCell.coerceIn(minimumCell, maximumCell) - origin
    }

    private class ActiveMotion(
        val vehicle: Vehicle,
        val originRow: Float,
        val originColumn: Float,
        val negativeLimit: Float,
        val positiveLimit: Float,
        val negativeBlockerId: String?,
        val positiveBlockerId: String?,
        val negativeAtBoundary: Boolean,
        val positiveAtBoundary: Boolean,
        val positionsAtBegin: Map<String, ContinuousPosition>,
        val maximumSpeed: Float
    ) {
        var accumulator = 0f
        var offset = 0f
        var velocity = 0f
        var targetOffset = 0f
        var exitRequested = false
        var exitDirection = 0
        var released = false
        var impactLatched = false
        var reservedCells: Set<Position> = emptySet()
    }

    private data class MovementLimit(
        val distance: Float,
        val blockerId: String?,
        val atBoardBoundary: Boolean
    )

    private companion object {
        const val MOVEMENT_EPSILON = 0.0001f
        const val FIXED_STEP_SECONDS = 1f / 120f
        const val MAX_FRAME_STEP_SECONDS = 0.1f
        const val MAX_CATCH_UP_STEPS = 12
        const val EXIT_DRAG_OVERTRAVEL_CELLS = 0.25f
        const val SETTLED_EPSILON = 0.001f
    }
}
