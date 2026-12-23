package com.traffic.escape.compat.screens

import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.VehicleSpriteLayout

internal object VehicleTouchGeometry {
    fun hitTest(
        engine: PuzzleEngine,
        state: BoardState,
        layout: GameLayout,
        logicalX: Float,
        logicalY: Float,
        renderedPositions: Map<String, RenderPosition> = emptyMap()
    ): String? {
        if (!logicalX.isFinite() || !logicalY.isFinite()) return null

        var closestVehicleId: String? = null
        var closestDistanceSquared = Float.POSITIVE_INFINITY
        for (index in engine.vehicles.indices) {
            val vehicle = engine.vehicles[index]
            if (engine.isVehicleCleared(state, vehicle.id) || vehicle.id in state.departingVehicleIds) {
                continue
            }

            val position = renderedPositions[vehicle.id]
            val row = position?.row ?: state.positions[index].row.toFloat()
            val column = position?.column ?: state.positions[index].column.toFloat()
            val horizontal = vehicle.orientation == Orientation.HORIZONTAL
            val footprintWidth = if (horizontal) vehicle.length * layout.cellSize else layout.cellSize
            val footprintHeight = if (horizontal) layout.cellSize else vehicle.length * layout.cellSize
            val centerX = layout.boardLeft + column * layout.cellSize + footprintWidth / 2f
            val centerY = layout.boardTop - row * layout.cellSize - footprintHeight / 2f
            val visibleFit = VehicleSpriteLayout.visibleFitForVehicle(
                vehicle,
                engine.level.targetVehicleId,
                layout.cellSize
            )
            if (logicalX >= centerX - visibleFit.width / 2f &&
                logicalX <= centerX + visibleFit.width / 2f &&
                logicalY >= centerY - visibleFit.height / 2f &&
                logicalY <= centerY + visibleFit.height / 2f
            ) {
                val distanceX = logicalX - centerX
                val distanceY = logicalY - centerY
                val distanceSquared = distanceX * distanceX + distanceY * distanceY
                if (distanceSquared < closestDistanceSquared) {
                    closestVehicleId = vehicle.id
                    closestDistanceSquared = distanceSquared
                }
            }
        }
        return closestVehicleId
    }

    fun axisCoordinate(
        vehicle: Vehicle,
        layout: GameLayout,
        logicalX: Float,
        logicalY: Float
    ): Float =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> (logicalX - layout.boardLeft) / layout.cellSize
            Orientation.VERTICAL -> (layout.boardTop - logicalY) / layout.cellSize
        }
}
