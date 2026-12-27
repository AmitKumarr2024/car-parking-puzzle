package com.traffic.escape.compat.ui

import com.badlogic.gdx.math.Vector2
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle

data class BoardCellCoordinates(
    val row: Float,
    val column: Float
)

data class BoardGeometry(
    val left: Float,
    val bottom: Float,
    val cellSize: Float,
    val board: BoardSize
) {
    val right: Float
        get() = left + board.columns * cellSize

    val top: Float
        get() = bottom + board.rows * cellSize

    init {
        require(left.isFinite() && bottom.isFinite()) { "Board origin must be finite." }
        require(cellSize.isFinite() && cellSize > 0f) { "Cell size must be positive and finite." }
        require(board.rows > 0 && board.columns > 0) { "Board dimensions must be positive." }
    }

    fun verticalGridLineX(column: Int): Float {
        require(column in 0..board.columns) { "Grid column is outside the board." }
        return left + column * cellSize
    }

    fun horizontalGridLineY(rowFromTop: Int): Float {
        require(rowFromTop in 0..board.rows) { "Grid row is outside the board." }
        return top - rowFromTop * cellSize
    }

    fun cellCenter(position: Position): Vector2 {
        require(position.row in 0 until board.rows && position.column in 0 until board.columns) {
            "Cell position is outside the board."
        }
        return Vector2(
            verticalGridLineX(position.column) + cellSize / 2f,
            horizontalGridLineY(position.row) - cellSize / 2f
        )
    }

    fun cellCoordinatesAt(x: Float, y: Float): BoardCellCoordinates =
        BoardCellCoordinates(
            row = (top - y) / cellSize,
            column = (x - left) / cellSize
        )

    fun cellAt(x: Float, y: Float): Position? {
        if (!x.isFinite() || !y.isFinite() ||
            x < left || x >= right || y < bottom || y >= top
        ) return null
        val coordinates = cellCoordinatesAt(x, y)
        return Position(coordinates.row.toInt(), coordinates.column.toInt())
    }

    fun vehicleFootprint(vehicle: Vehicle, row: Float, column: Float): UiBounds {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val widthCells = if (horizontal) vehicle.length.toFloat() else 1f
        val heightCells = if (horizontal) 1f else vehicle.length.toFloat()
        return UiBounds(
            left = left + column * cellSize,
            bottom = top - (row + heightCells) * cellSize,
            width = widthCells * cellSize,
            height = heightCells * cellSize
        )
    }

    fun vehicleCenter(vehicle: Vehicle, row: Float, column: Float): Vector2 {
        val footprint = vehicleFootprint(vehicle, row, column)
        return Vector2(
            footprint.left + footprint.width / 2f,
            footprint.bottom + footprint.height / 2f
        )
    }

    fun axisCoordinate(orientation: Orientation, x: Float, y: Float): Float =
        when (orientation) {
            Orientation.HORIZONTAL -> (x - left) / cellSize
            Orientation.VERTICAL -> (top - y) / cellSize
        }

    fun dragDeltaCells(
        orientation: Orientation,
        startAxisCoordinate: Float,
        x: Float,
        y: Float
    ): Float = axisCoordinate(orientation, x, y) - startAxisCoordinate
}
