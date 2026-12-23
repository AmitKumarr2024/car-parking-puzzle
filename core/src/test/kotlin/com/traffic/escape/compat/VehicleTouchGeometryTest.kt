package com.traffic.escape.compat

import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.screens.VehicleTouchGeometry
import com.traffic.escape.compat.ui.CarSpriteCatalog
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import com.traffic.escape.compat.ui.WorldProjection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleTouchGeometryTest {
    @Test
    fun `hit testing selects the visible horizontal or vertical vehicle sprite`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val vertical = engine.vehicles.single { it.id == "vertical" }
        val horizontalCenter = layout.boardLeft + (horizontal.column + horizontal.length / 2f) * layout.cellSize to
            layout.boardTop - (horizontal.row + 0.5f) * layout.cellSize
        val verticalCenter = layout.boardLeft + (vertical.column + 0.5f) * layout.cellSize to
            layout.boardTop - (vertical.row + vertical.length / 2f) * layout.cellSize

        assertEquals(
            "horizontal",
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                horizontalCenter.first,
                horizontalCenter.second
            )
        )
        assertEquals(
            "vertical",
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                verticalCenter.first,
                verticalCenter.second
            )
        )
    }

    @Test
    fun `visible sprite edges remain touchable in either orientation`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)

        listOf("horizontal", "vertical").forEach { vehicleId ->
            val vehicle = engine.vehicles.single { it.id == vehicleId }
            val visibleFit = VehicleSpriteLayout.visibleFitForVehicle(
                vehicle,
                engine.level.targetVehicleId,
                layout.cellSize
            )
            val footprintWidth =
                (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) *
                    layout.cellSize
            val footprintHeight =
                (if (vehicle.orientation == Orientation.VERTICAL) vehicle.length else 1) *
                    layout.cellSize
            val centerX = layout.boardLeft + vehicle.column * layout.cellSize + footprintWidth / 2f
            val centerY = layout.boardTop - vehicle.row * layout.cellSize - footprintHeight / 2f

            assertEquals(
                vehicleId,
                VehicleTouchGeometry.hitTest(
                    engine,
                    engine.initialState,
                    layout,
                    centerX + visibleFit.width / 2f,
                    centerY
                )
            )
            assertEquals(
                vehicleId,
                VehicleTouchGeometry.hitTest(
                    engine,
                    engine.initialState,
                    layout,
                    centerX,
                    centerY + visibleFit.height / 2f
                )
            )
        }
    }

    @Test
    fun `hit testing follows the interpolated position used to render a moving vehicle`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val vehicle = engine.vehicles.single { it.id == "horizontal" }
        val movedPosition = RenderPosition(vehicle.row.toFloat(), vehicle.column + 2f)
        val centerX = layout.boardLeft + (movedPosition.column + vehicle.length / 2f) * layout.cellSize
        val centerY = layout.boardTop - (movedPosition.row + 0.5f) * layout.cellSize

        assertNull(
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                centerX,
                centerY
            )
        )
        assertEquals(
            vehicle.id,
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                centerX,
                centerY,
                mapOf(vehicle.id to movedPosition)
            )
        )
    }

    @Test
    fun `hit testing rejects empty space and transparent sprite margins`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val centerX = layout.boardLeft + (horizontal.column + horizontal.length / 2f) * layout.cellSize
        val centerY = layout.boardTop - (horizontal.row + 0.5f) * layout.cellSize
        val fit = VehicleSpriteLayout.fitForVehicle(
            horizontal,
            engine.level.targetVehicleId,
            layout.cellSize
        )
        val outsideVisibleSpriteY = centerY + (fit.width + layout.cellSize) / 4f
        val emptyCell = layout.cellCenter(com.traffic.escape.compat.model.Position(0, 0))

        assertNull(
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                centerX,
                outsideVisibleSpriteY
            )
        )
        assertNull(
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                emptyCell.x,
                emptyCell.y
            )
        )
    }

    @Test
    fun `visible vehicle bounds exclude unused logical footprint space`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)

        listOf("horizontal", "vertical").forEach { vehicleId ->
            val vehicle = engine.vehicles.single { it.id == vehicleId }
            val visibleFit = VehicleSpriteLayout.visibleFitForVehicle(
                vehicle,
                engine.level.targetVehicleId,
                layout.cellSize
            )
            val footprintWidth =
                (if (vehicle.orientation == Orientation.HORIZONTAL) vehicle.length else 1) *
                    layout.cellSize
            val footprintHeight =
                (if (vehicle.orientation == Orientation.VERTICAL) vehicle.length else 1) *
                    layout.cellSize

            assertTrue(visibleFit.width < footprintWidth)
            assertTrue(visibleFit.height < footprintHeight)
        }
    }

    @Test
    fun `contact alignment closes adjacent bumpers without changing sprite proportions`() {
        val cases = listOf(
            ContactCase(
                Vehicle("first", Orientation.HORIZONTAL, 2, 1, 0),
                Vehicle("second", Orientation.HORIZONTAL, 3, 1, 2),
                contactAxisHorizontal = true
            ),
            ContactCase(
                Vehicle("first", Orientation.VERTICAL, 3, 0, 4),
                Vehicle("second", Orientation.VERTICAL, 2, 3, 4),
                contactAxisHorizontal = false
            ),
            ContactCase(
                Vehicle("first", Orientation.HORIZONTAL, 2, 1, 0),
                Vehicle("second", Orientation.VERTICAL, 3, 1, 2),
                contactAxisHorizontal = true
            )
        )

        cases.forEach { case ->
            val vehicles = listOf(case.first, case.second)
            val positions = vehicles.associate { it.id to RenderPosition(it.row.toFloat(), it.column.toFloat()) }
            val adjusted = VehicleSpriteLayout.contactAdjustedPositions(
                vehicles,
                "first",
                100f,
                positions,
                movingVehicleId = case.first.id
            )
            val firstFit = VehicleSpriteLayout.visibleFitForVehicle(case.first, "first", 100f)
            val secondFit = VehicleSpriteLayout.visibleFitForVehicle(case.second, "first", 100f)
            val firstFootprintLength = if (case.contactAxisHorizontal) {
                if (case.first.orientation == Orientation.HORIZONTAL) case.first.length else 1
            } else {
                if (case.first.orientation == Orientation.VERTICAL) case.first.length else 1
            }
            val secondFootprintLength = if (case.contactAxisHorizontal) {
                if (case.second.orientation == Orientation.HORIZONTAL) case.second.length else 1
            } else {
                if (case.second.orientation == Orientation.VERTICAL) case.second.length else 1
            }
            val firstAnchor = if (case.contactAxisHorizontal) {
                adjusted.getValue(case.first.id).column
            } else {
                adjusted.getValue(case.first.id).row
            }
            val secondAnchor = if (case.contactAxisHorizontal) {
                adjusted.getValue(case.second.id).column
            } else {
                adjusted.getValue(case.second.id).row
            }
            val firstCenter = firstAnchor + firstFootprintLength / 2f
            val secondCenter = secondAnchor + secondFootprintLength / 2f
            val firstVisibleLength = if (case.contactAxisHorizontal) firstFit.width else firstFit.height
            val secondVisibleLength = if (case.contactAxisHorizontal) secondFit.width else secondFit.height
            val visibleGap = secondCenter - secondVisibleLength / 200f -
                firstCenter - firstVisibleLength / 200f

            assertEquals(0f, visibleGap, 0.001f)
            if (case.first.orientation != case.second.orientation) {
                val firstCrossCenter = if (case.contactAxisHorizontal) {
                    adjusted.getValue(case.first.id).row +
                        (if (case.first.orientation == Orientation.HORIZONTAL) 0.5f else case.first.length / 2f)
                } else {
                    adjusted.getValue(case.first.id).column +
                        (if (case.first.orientation == Orientation.VERTICAL) 0.5f else case.first.length / 2f)
                }
                val secondCrossCenter = if (case.contactAxisHorizontal) {
                    adjusted.getValue(case.second.id).row +
                        (if (case.second.orientation == Orientation.HORIZONTAL) 0.5f else case.second.length / 2f)
                } else {
                    adjusted.getValue(case.second.id).column +
                        (if (case.second.orientation == Orientation.VERTICAL) 0.5f else case.second.length / 2f)
                }
                val firstCrossLength = if (case.contactAxisHorizontal) firstFit.height else firstFit.width
                val secondCrossLength = if (case.contactAxisHorizontal) secondFit.height else secondFit.width
                val adjustedCrossOverlap = minOf(
                    firstCrossCenter + firstCrossLength / 200f,
                    secondCrossCenter + secondCrossLength / 200f
                ) - maxOf(
                    firstCrossCenter - firstCrossLength / 200f,
                    secondCrossCenter - secondCrossLength / 200f
                )
                assertTrue(adjustedCrossOverlap > 0f)
            }
            listOf(case.first, case.second).forEach { vehicle ->
                val sprite = CarSpriteCatalog.skinFor(vehicle, "first").sprite
                val fit = VehicleSpriteLayout.fitForVehicle(vehicle, "first", 100f)
                assertEquals(
                    sprite.visibleBounds.width.toFloat() / sprite.visibleBounds.height,
                    fit.width / fit.height,
                    0.001f
                )
            }
        }
    }

    @Test
    fun `hit testing follows the rendered position when no car is being dragged`() {
        val engine = PuzzleEngine(perpendicularContactLevel())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val positions = engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to RenderPosition(
                engine.initialState.positions[index].row.toFloat(),
                engine.initialState.positions[index].column.toFloat()
            )
        }.toMap()
        val vehicle = engine.vehicles.first()
        val position = positions.getValue(vehicle.id)
        val centerX = layout.boardLeft + (position.column + vehicle.length / 2f) * layout.cellSize
        val centerY = layout.boardTop - (position.row + 0.5f) * layout.cellSize

        assertEquals(
            vehicle.id,
            VehicleTouchGeometry.hitTest(
                engine,
                engine.initialState,
                layout,
                centerX,
                centerY
            )
        )
    }

    @Test
    fun `contact alignment moves only the designated car and persists after drag`() {
        val engine = PuzzleEngine(perpendicularContactLevel())
        val positions = engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to RenderPosition(
                engine.initialState.positions[index].row.toFloat(),
                engine.initialState.positions[index].column.toFloat()
            )
        }.toMap()
        val adjusted = VehicleSpriteLayout.contactAdjustedPositions(
            engine.vehicles,
            engine.level.targetVehicleId,
            100f,
            positions,
            movingVehicleId = "left"
        )

        assertTrue(adjusted.getValue("left").column > positions.getValue("left").column)
        assertEquals(positions.getValue("left").row, adjusted.getValue("left").row)
        assertEquals(positions.getValue("right"), adjusted.getValue("right"))
        assertEquals(
            positions,
            VehicleSpriteLayout.contactAdjustedPositions(
                engine.vehicles,
                engine.level.targetVehicleId,
                100f,
                positions,
                movingVehicleId = null
            )
        )

        val approachingPositions = positions + mapOf(
            "left" to RenderPosition(2f, 1.5f),
            "right" to RenderPosition(2f, 4f)
        )
        assertEquals(
            approachingPositions,
            VehicleSpriteLayout.contactAdjustedPositions(
                engine.vehicles,
                engine.level.targetVehicleId,
                100f,
                approachingPositions,
                movingVehicleId = "left"
            )
        )

        val frozenLeft = adjusted.getValue("left")
        val leftOffset = RenderPosition(
            frozenLeft.row - positions.getValue("left").row,
            frozenLeft.column - positions.getValue("left").column
        )
        val positionsAfterAnotherMove = positions +
            ("right" to RenderPosition(3f, positions.getValue("right").column))
        val afterAnotherVehicleMoves = VehicleSpriteLayout.contactAdjustedPositions(
            engine.vehicles,
            engine.level.targetVehicleId,
            100f,
            positionsAfterAnotherMove,
            movingVehicleId = "right",
            pinnedContactOffsets = mapOf("left" to leftOffset)
        )
        assertEquals(
            RenderPosition(frozenLeft.row, frozenLeft.column),
            afterAnotherVehicleMoves.getValue("left")
        )
    }

    @Test
    fun `contact alignment closes both sprite insets without shifting the blocker`() {
        val moving = Vehicle("moving", Orientation.HORIZONTAL, 2, 2, 0)
        val blocker = Vehicle("blocker", Orientation.HORIZONTAL, 3, 2, 2)
        val vehicles = listOf(moving, blocker)
        val positions = mapOf(
            moving.id to RenderPosition(2f, 0f),
            blocker.id to RenderPosition(2f, 2f)
        )
        val cellSize = 100f
        val movingFit = VehicleSpriteLayout.visibleFitForVehicle(moving, moving.id, cellSize)
        val blockerFit = VehicleSpriteLayout.visibleFitForVehicle(blocker, moving.id, cellSize)
        val movingMargin = (moving.length - movingFit.width / cellSize) / 2f
        val blockerMargin = (blocker.length - blockerFit.width / cellSize) / 2f

        val aligned = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            moving.id,
            cellSize,
            positions,
            movingVehicleId = moving.id
        )
        val visualGapInCells = blocker.column -
            (aligned.getValue(moving.id).column + moving.length) +
            movingMargin + blockerMargin

        assertEquals(0f, visualGapInCells, 0.001f)
        assertEquals(positions.getValue(blocker.id), aligned.getValue(blocker.id))
    }

    @Test
    fun `contact alignment does not overlap a blocker that is already pinned to contact`() {
        val first = Vehicle("first", Orientation.VERTICAL, 2, 1, 1)
        val second = Vehicle("second", Orientation.VERTICAL, 2, 3, 1)
        val vehicles = listOf(first, second)
        val positions = vehicles.associate {
            it.id to RenderPosition(it.row.toFloat(), it.column.toFloat())
        }
        val firstAligned = VehicleSpriteLayout.contactAdjustedPosition(
            first,
            first.id,
            100f,
            vehicles,
            positions,
            preferredContactVehicleId = second.id
        )
        val firstOffset = RenderPosition(
            firstAligned.row - positions.getValue(first.id).row,
            firstAligned.column - positions.getValue(first.id).column
        )

        val aligned = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            first.id,
            100f,
            positions,
            movingVehicleId = second.id,
            pinnedContactOffsets = mapOf(first.id to firstOffset),
            preferredContactVehicleId = first.id
        )
        val firstFit = VehicleSpriteLayout.visibleFitForVehicle(first, first.id, 100f)
        val secondFit = VehicleSpriteLayout.visibleFitForVehicle(second, first.id, 100f)
        val firstStart = aligned.getValue(first.id).row +
            (first.length - firstFit.height / 100f) / 2f
        val firstEnd = firstStart + firstFit.height / 100f
        val secondStart = aligned.getValue(second.id).row +
            (second.length - secondFit.height / 100f) / 2f

        assertEquals(positions.getValue(second.id), aligned.getValue(second.id))
        assertEquals(0f, secondStart - firstEnd, 0.001f)
    }

    @Test
    fun `top green sprite visually reaches the blue blocker without changing its grid cell`() {
        val green = Vehicle("v-0-center", Orientation.VERTICAL, 2, 0, 4)
        val blue = Vehicle("h-5-east", Orientation.HORIZONTAL, 3, 2, 3)
        val vehicles = listOf(green, blue)
        val positions = vehicles.associate {
            it.id to RenderPosition(it.row.toFloat(), it.column.toFloat())
        }
        val adjusted = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            targetVehicleId = green.id,
            cellSize = 100f,
            positions = positions,
            movingVehicleId = green.id,
            preferredContactVehicleId = blue.id
        )
        val greenFit = VehicleSpriteLayout.visibleFitForVehicle(green, green.id, 100f)
        val blueFit = VehicleSpriteLayout.visibleFitForVehicle(blue, green.id, 100f)
        val greenEnd = adjusted.getValue(green.id).row +
            (green.length + greenFit.height / 100f) / 2f
        val blueStart = adjusted.getValue(blue.id).row +
            (1f - blueFit.height / 100f) / 2f

        assertEquals(positions.getValue(blue.id), adjusted.getValue(blue.id))
        assertEquals(0f, blueStart - greenEnd, 0.001f)
        assertEquals(0f, positions.getValue(green.id).row)
        assertTrue(adjusted.getValue(green.id).row > positions.getValue(green.id).row)
    }

    @Test
    fun `horizontal contact alignment does not shift the moving car into another row`() {
        val moving = Vehicle("moving", Orientation.HORIZONTAL, 2, 1, 1)
        val adjacent = Vehicle("adjacent", Orientation.HORIZONTAL, 2, 2, 1)
        val vehicles = listOf(moving, adjacent)
        val positions = vehicles.associate {
            it.id to RenderPosition(it.row.toFloat(), it.column.toFloat())
        }

        val adjusted = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            targetVehicleId = moving.id,
            cellSize = 100f,
            positions = positions,
            movingVehicleId = moving.id
        )

        assertEquals(positions.getValue(moving.id).row, adjusted.getValue(moving.id).row)
        assertEquals(positions.getValue(adjacent.id), adjusted.getValue(adjacent.id))
    }

    @Test
    fun `pinned contact offsets cannot move cars across their lanes`() {
        val horizontal = Vehicle("horizontal", Orientation.HORIZONTAL, 2, 1, 1)
        val vertical = Vehicle("vertical", Orientation.VERTICAL, 2, 3, 4)
        val vehicles = listOf(horizontal, vertical)
        val positions = vehicles.associate {
            it.id to RenderPosition(it.row.toFloat(), it.column.toFloat())
        }
        val offsets = mapOf(
            horizontal.id to RenderPosition(0.25f, 0.3f),
            vertical.id to RenderPosition(0.4f, 0.25f)
        )

        val adjusted = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            targetVehicleId = horizontal.id,
            cellSize = 100f,
            positions = positions,
            movingVehicleId = null,
            pinnedContactOffsets = offsets
        )

        assertEquals(positions.getValue(horizontal.id).row, adjusted.getValue(horizontal.id).row)
        assertEquals(positions.getValue(horizontal.id).column + 0.3f, adjusted.getValue(horizontal.id).column)
        assertEquals(positions.getValue(vertical.id).row + 0.4f, adjusted.getValue(vertical.id).row)
        assertEquals(positions.getValue(vertical.id).column, adjusted.getValue(vertical.id).column)
    }

    @Test
    fun `contact alignment follows the blocked side for a car between two blockers`() {
        val moving = Vehicle("moving", Orientation.VERTICAL, 3, 6, 1)
        val above = Vehicle("above", Orientation.HORIZONTAL, 2, 5, 0)
        val below = Vehicle("below", Orientation.VERTICAL, 3, 9, 1)
        val vehicles = listOf(moving, above, below)
        val positions = vehicles.associate {
            it.id to RenderPosition(it.row.toFloat(), it.column.toFloat())
        }

        assertEquals(
            positions.getValue(moving.id),
            VehicleSpriteLayout.contactAdjustedPosition(
                moving,
                moving.id,
                100f,
                vehicles,
                positions
            )
        )

        val alignedAbove = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            moving.id,
            100f,
            positions,
            movingVehicleId = moving.id,
            preferredContactVehicleId = above.id
        )
        val alignedBelow = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            moving.id,
            100f,
            positions,
            movingVehicleId = moving.id,
            preferredContactVehicleId = below.id
        )

        assertTrue(alignedAbove.getValue(moving.id).row < moving.row)
        assertTrue(alignedBelow.getValue(moving.id).row > moving.row)
        assertEquals(positions.getValue(above.id), alignedAbove.getValue(above.id))
        assertEquals(positions.getValue(below.id), alignedBelow.getValue(below.id))
    }

    @Test
    fun `axis coordinate uses horizontal x and vertical y displacement only`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val horizontal = engine.vehicles.single { it.id == "horizontal" }
        val vertical = engine.vehicles.single { it.id == "vertical" }
        val dx = 0.4f * layout.cellSize
        val dy = 0.3f * layout.cellSize
        val horizontalStart = layout.boardLeft to layout.boardTop
        val verticalStart = layout.boardLeft to layout.boardTop

        assertEquals(
            0.4f,
            VehicleTouchGeometry.axisCoordinate(
                horizontal,
                layout,
                horizontalStart.first + dx,
                horizontalStart.second + dy
            ) - VehicleTouchGeometry.axisCoordinate(
                horizontal,
                layout,
                horizontalStart.first,
                horizontalStart.second
            ),
            0.001f
        )
        assertEquals(
            -0.3f,
            VehicleTouchGeometry.axisCoordinate(
                vertical,
                layout,
                verticalStart.first + dx,
                verticalStart.second + dy
            ) - VehicleTouchGeometry.axisCoordinate(
                vertical,
                layout,
                verticalStart.first,
                verticalStart.second
            ),
            0.001f
        )
    }

    @Test
    fun `projection round trip preserves a touch on a rendered vehicle`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout),
            alignToBoard = true
        )
        val vehicle = engine.vehicles.single { it.id == "horizontal" }
        val x = layout.boardLeft + (vehicle.column + vehicle.length / 2f) * layout.cellSize
        val y = layout.boardTop - (vehicle.row + 0.5f) * layout.cellSize
        val screen = projection.project(x, y)
        val logical = projection.unproject(screen.x, screen.y)

        assertEquals(
            "horizontal",
            VehicleTouchGeometry.hitTest(engine, engine.initialState, layout, logical.x, logical.y)
        )
    }

    @Test
    fun `projection round trip preserves hit testing with scale and vertical translation`() {
        val engine = PuzzleEngine(level())
        val layout = GameLayout.create(720f, 1600f, engine.level.board)
        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout),
            alignToBoard = true
        ).translatedVertically(layout.cellSize * 0.37f)
        val vehicle = engine.vehicles.single { it.id == "horizontal" }
        val x = layout.boardLeft + (vehicle.column + vehicle.length / 2f) * layout.cellSize
        val y = layout.boardTop - (vehicle.row + 0.5f) * layout.cellSize
        val projected = projection.project(x, y)
        val logical = projection.unproject(projected.x, projected.y)

        assertEquals(
            vehicle.id,
            VehicleTouchGeometry.hitTest(engine, engine.initialState, layout, logical.x, logical.y)
        )
    }

    private fun level() = LevelDefinition(
        id = "vehicle-touch-test",
        title = "Vehicle Touch Test",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.LEFT, 1), Exit(ExitSide.TOP, 4)),
        targetVehicleId = "horizontal",
        vehicles = listOf(
            Vehicle("horizontal", Orientation.HORIZONTAL, 2, 1, 1, frontSide = ExitSide.LEFT),
            Vehicle("vertical", Orientation.VERTICAL, 2, 3, 4, frontSide = ExitSide.TOP)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private fun perpendicularContactLevel() = LevelDefinition(
        id = "perpendicular-contact-test",
        title = "Perpendicular Contact Test",
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.LEFT, 2), Exit(ExitSide.TOP, 2)),
        targetVehicleId = "left",
        vehicles = listOf(
            Vehicle("left", Orientation.HORIZONTAL, 2, 2, 0, frontSide = ExitSide.LEFT),
            Vehicle("right", Orientation.VERTICAL, 3, 2, 2, frontSide = ExitSide.TOP)
        ),
        schemaVersion = 3,
        optimalMoveCount = 1
    )

    private data class ContactCase(
        val first: Vehicle,
        val second: Vehicle,
        val contactAxisHorizontal: Boolean
    )
}
