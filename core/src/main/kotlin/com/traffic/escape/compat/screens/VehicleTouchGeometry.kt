package com.traffic.escape.compat.screens

import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.Viewport
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardState
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.WorldPoint
import com.traffic.escape.compat.ui.WorldProjection

internal object VehicleTouchGeometry {
    fun logicalPointFromScreen(
        viewport: Viewport,
        pointerWorld: Vector3,
        worldProjection: WorldProjection,
        screenX: Int,
        screenY: Int
    ): WorldPoint {
        pointerWorld.set(screenX.toFloat(), screenY.toFloat(), 0f)
        val world = viewport.unproject(pointerWorld)
        return worldProjection.unproject(world.x, world.y)
    }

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
            val bounds = hitBounds(
                vehicle,
                engine.level.targetVehicleId,
                layout,
                RenderPosition(row, column)
            )
            val center = layout.boardGeometry.vehicleCenter(vehicle, row, column)
            if (logicalX >= bounds.left - HIT_TEST_EPSILON &&
                logicalX <= bounds.right + HIT_TEST_EPSILON &&
                logicalY >= bounds.bottom - HIT_TEST_EPSILON &&
                logicalY <= bounds.top + HIT_TEST_EPSILON
            ) {
                val distanceX = logicalX - center.x
                val distanceY = logicalY - center.y
                val distanceSquared = distanceX * distanceX + distanceY * distanceY
                if (distanceSquared < closestDistanceSquared) {
                    closestVehicleId = vehicle.id
                    closestDistanceSquared = distanceSquared
                }
            }
        }
        return closestVehicleId
    }

    fun hitBounds(
        vehicle: Vehicle,
        targetVehicleId: String,
        layout: GameLayout,
        position: RenderPosition
    ): UiBounds {
        val center = layout.boardGeometry.vehicleCenter(
            vehicle,
            position.row,
            position.column
        )
        val visibleFit = VehicleSpriteLayout.visibleFitForVehicle(
            vehicle,
            targetVehicleId,
            layout.cellSize
        )
        return UiBounds(
            center.x - visibleFit.width / 2f,
            center.y - visibleFit.height / 2f,
            visibleFit.width,
            visibleFit.height
        )
    }

    fun axisCoordinate(
        vehicle: Vehicle,
        layout: GameLayout,
        logicalX: Float,
        logicalY: Float
    ): Float =
        layout.boardGeometry.axisCoordinate(vehicle.orientation, logicalX, logicalY)

    fun dragDeltaCells(
        vehicle: Vehicle,
        layout: GameLayout,
        startAxisCoordinate: Float,
        logicalX: Float,
        logicalY: Float
    ): Float = layout.boardGeometry.dragDeltaCells(
        vehicle.orientation,
        startAxisCoordinate,
        logicalX,
        logicalY
    )

    private const val HIT_TEST_EPSILON = 0.0001f
}
