package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.GameLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BoardGeometryTest {
    @Test
    fun `grid boundaries vehicle footprints and lane coordinates share responsive board geometry`() {
        val boards = listOf(
            BoardSize(6, 6),
            BoardSize(10, 7),
            BoardSize(14, 9),
            BoardSize(12, 8)
        )
        val screens = listOf(
            Screen(360f, 800f, 1f),
            Screen(720f, 1600f, 2f),
            Screen(1200f, 1600f, 2f),
            Screen(1600f, 900f, 2f)
        )

        boards.forEach { board ->
            screens.forEach { screen ->
                val layout = GameLayout.create(
                    screen.widthPixels / screen.density,
                    screen.heightPixels / screen.density,
                    board
                )
                val geometry = layout.boardGeometry

                for (column in 0..board.columns) {
                    assertEquals(
                        layout.boardLeft + column * layout.cellSize,
                        geometry.verticalGridLineX(column),
                        0.0001f
                    )
                }
                for (row in 0..board.rows) {
                    assertEquals(
                        layout.boardTop - row * layout.cellSize,
                        geometry.horizontalGridLineY(row),
                        0.0001f
                    )
                }
                for (row in 0 until board.rows) {
                    for (column in 0 until board.columns) {
                        val position = Position(row, column)
                        val center = geometry.cellCenter(position)
                        assertEquals(position, geometry.cellAt(center.x, center.y))
                        assertEquals(center, layout.cellCenter(position))
                    }
                }

                val horizontal = Vehicle(
                    "horizontal",
                    Orientation.HORIZONTAL,
                    2,
                    board.rows - 1,
                    0
                )
                assertOneCellLaneDelta(geometry, horizontal, horizontal.row.toFloat(), 0f)

                val vertical = Vehicle(
                    "vertical",
                    Orientation.VERTICAL,
                    2,
                    0,
                    board.columns - 1
                )
                assertOneCellLaneDelta(
                    geometry,
                    vertical,
                    0f,
                    vertical.column.toFloat()
                )

                val horizontalBounds = geometry.vehicleFootprint(
                    horizontal,
                    horizontal.row.toFloat(),
                    horizontal.column.toFloat()
                )
                val horizontalCenter = geometry.vehicleCenter(
                    horizontal,
                    horizontal.row.toFloat(),
                    horizontal.column.toFloat()
                )
                assertEquals(horizontalBounds.left + horizontalBounds.width / 2f, horizontalCenter.x)
                assertEquals(horizontalBounds.bottom + horizontalBounds.height / 2f, horizontalCenter.y)

                val verticalBounds = geometry.vehicleFootprint(
                    vertical,
                    vertical.row.toFloat(),
                    vertical.column.toFloat()
                )
                val verticalCenter = geometry.vehicleCenter(
                    vertical,
                    vertical.row.toFloat(),
                    vertical.column.toFloat()
                )
                assertEquals(verticalBounds.left + verticalBounds.width / 2f, verticalCenter.x)
                assertEquals(verticalBounds.bottom + verticalBounds.height / 2f, verticalCenter.y)
            }
        }
    }

    @Test
    fun `cell lookup excludes the outer right and top boundaries`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(6, 6))
        val geometry = layout.boardGeometry

        assertNotNull(geometry.cellAt(layout.boardLeft, layout.boardBottom))
        assertNull(geometry.cellAt(geometry.right, layout.boardBottom))
        assertNull(geometry.cellAt(layout.boardLeft, geometry.top))
    }

    private fun assertOneCellLaneDelta(
        geometry: com.traffic.escape.compat.ui.BoardGeometry,
        vehicle: Vehicle,
        row: Float,
        column: Float
    ) {
        val center = geometry.vehicleCenter(vehicle, row, column)
        val start = geometry.axisCoordinate(vehicle.orientation, center.x, center.y)
        val positive = geometry.dragDeltaCells(
            vehicle.orientation,
            start,
            center.x + if (vehicle.orientation == Orientation.HORIZONTAL) geometry.cellSize else 0f,
            center.y - if (vehicle.orientation == Orientation.VERTICAL) geometry.cellSize else 0f
        )
        val negative = geometry.dragDeltaCells(
            vehicle.orientation,
            start,
            center.x - if (vehicle.orientation == Orientation.HORIZONTAL) geometry.cellSize else 0f,
            center.y + if (vehicle.orientation == Orientation.VERTICAL) geometry.cellSize else 0f
        )

        assertEquals(1f, positive, 0.0001f)
        assertEquals(-1f, negative, 0.0001f)
    }

    private data class Screen(
        val widthPixels: Float,
        val heightPixels: Float,
        val density: Float
    )
}
