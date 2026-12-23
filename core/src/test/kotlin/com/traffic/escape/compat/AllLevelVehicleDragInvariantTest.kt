package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.VehicleMotionCompletion
import com.traffic.escape.compat.engine.VehicleMovementController
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.screens.VehicleTouchGeometry
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.RenderPosition
import com.traffic.escape.compat.ui.VehicleSpriteLayout
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AllLevelVehicleDragInvariantTest {
    @Test
    fun `every production vehicle preserves drag invariants in both directions`() {
        productionLevels().forEach { level ->
            val layout = GameLayout.create(720f, 1600f, level.board)

            level.vehicles.forEach { vehicle ->
                assertSidewaysPointerDoesNotChangeDragAxis(vehicle, layout)
                listOf(-0.1f, -0.5f, -100f, 0.1f, 0.5f, 100f).forEach { delta ->
                    val engine = PuzzleEngine(level)
                    val state = engine.initialState
                    val controller = VehicleMovementController(engine)
                    val initialPositions = engine.vehicles.mapIndexed { index, current ->
                        current.id to state.positions[index]
                    }.toMap()

                    assertTrue(
                        controller.begin(state, vehicle.id, maximumSpeedCellsPerSecond = 8f),
                        "${level.id}/${vehicle.id} could not begin a drag."
                    )
                    engine.vehicles.firstOrNull { it.id != vehicle.id }?.let { other ->
                        assertFalse(
                            controller.begin(state, other.id, maximumSpeedCellsPerSecond = 8f),
                            "${level.id}/${vehicle.id} changed selection to ${other.id} during its drag."
                        )
                    }
                    controller.dragTo(state, delta)
                    assertActiveMotionInvariants(
                        level,
                        engine,
                        state,
                        controller,
                        vehicle.id,
                        initialPositions,
                        layout
                    )

                    controller.release()
                    var completion: VehicleMotionCompletion? = null
                    repeat(240) {
                        if (completion == null) {
                            completion = controller.advance(1f / 60f)
                            if (completion == null) {
                                assertActiveMotionInvariants(
                                    level,
                                    engine,
                                    state,
                                    controller,
                                    vehicle.id,
                                    initialPositions,
                                    layout
                                )
                            }
                        }
                    }
                    val settled = assertNotNull(
                        completion,
                        "${level.id}/${vehicle.id} did not settle for delta $delta."
                    )
                    val finalState = if (settled.move == null) {
                        state
                    } else {
                        assertIs<MoveResult.Success>(
                            engine.applyMove(state, settled.move),
                            "${level.id}/${vehicle.id} produced an invalid snapped move for delta $delta."
                        ).state
                    }

                    assertTrue(engine.isValidState(finalState), "${level.id}/${vehicle.id} ended invalid.")
                    assertLaneAndOtherVehiclePositions(
                        level,
                        engine,
                        initialPositions,
                        finalState,
                        vehicle.id
                    )
                    if (!settled.exitRequested && !engine.isVehicleCleared(finalState, vehicle.id)) {
                        assertPinnedRenderInvariants(
                            level,
                            engine,
                            finalState,
                            vehicle.id,
                            layout
                        )
                    }
                }
            }
        }
    }

    private fun assertSidewaysPointerDoesNotChangeDragAxis(
        vehicle: com.traffic.escape.compat.model.Vehicle,
        layout: GameLayout
    ) {
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val footprintWidth = if (horizontal) vehicle.length else 1
        val footprintHeight = if (horizontal) 1 else vehicle.length
        val x = layout.boardLeft + (vehicle.column + footprintWidth / 2f) * layout.cellSize
        val y = layout.boardTop - (vehicle.row + footprintHeight / 2f) * layout.cellSize
        val before = VehicleTouchGeometry.axisCoordinate(vehicle, layout, x, y)
        val after = if (horizontal) {
            VehicleTouchGeometry.axisCoordinate(vehicle, layout, x, y + layout.cellSize * 2f)
        } else {
            VehicleTouchGeometry.axisCoordinate(vehicle, layout, x + layout.cellSize * 2f, y)
        }
        assertEquals(before, after, 0.0001f, "${vehicle.id} responded to sideways pointer movement.")
    }

    private fun assertActiveMotionInvariants(
        level: LevelDefinition,
        engine: PuzzleEngine,
        state: com.traffic.escape.compat.model.BoardState,
        controller: VehicleMovementController,
        movingVehicleId: String,
        initialPositions: Map<String, com.traffic.escape.compat.model.Position>,
        layout: GameLayout
    ) {
        assertEquals(movingVehicleId, controller.activeVehicleId, "${level.id} changed selection.")
        assertTrue(engine.isValidState(state), "${level.id} changed the saved state during drag.")
        val poses = controller.poses().associateBy { it.vehicleId }
        assertEquals(setOf(movingVehicleId), poses.keys, "${level.id} moved another car visually.")
        val positions = engine.vehicles.associate { vehicle ->
            val saved = initialPositions.getValue(vehicle.id)
            val pose = poses[vehicle.id]
            vehicle.id to RenderPosition(
                pose?.row ?: saved.row.toFloat(),
                pose?.column ?: saved.column.toFloat()
            )
        }
        val displayed = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles = engine.vehicles,
            targetVehicleId = level.targetVehicleId,
            cellSize = layout.cellSize,
            positions = positions,
            movingVehicleId = movingVehicleId
        )

        assertLaneAndOtherRenderedPositions(level, initialPositions, displayed, movingVehicleId)
        assertRenderedCarsInBoundsAndNotOverlapping(level, layout, displayed)
    }

    private fun assertLaneAndOtherVehiclePositions(
        level: LevelDefinition,
        engine: PuzzleEngine,
        initialPositions: Map<String, com.traffic.escape.compat.model.Position>,
        finalState: com.traffic.escape.compat.model.BoardState,
        movingVehicleId: String
    ) {
        engine.vehicles.forEachIndexed { index, vehicle ->
            val initial = initialPositions.getValue(vehicle.id)
            val final = finalState.positions[index]
            if (vehicle.orientation == Orientation.HORIZONTAL) {
                assertEquals(initial.row, final.row, "${level.id}/${vehicle.id} changed rows.")
            } else {
                assertEquals(initial.column, final.column, "${level.id}/${vehicle.id} changed columns.")
            }
            if (vehicle.id != movingVehicleId) {
                assertEquals(initial, final, "${level.id}/${vehicle.id} moved with another car.")
            }
        }
    }

    private fun assertLaneAndOtherRenderedPositions(
        level: LevelDefinition,
        initialPositions: Map<String, com.traffic.escape.compat.model.Position>,
        displayed: Map<String, RenderPosition>,
        movingVehicleId: String
    ) {
        level.vehicles.forEach { vehicle ->
            val initial = initialPositions.getValue(vehicle.id)
            val rendered = displayed.getValue(vehicle.id)
            if (vehicle.orientation == Orientation.HORIZONTAL) {
                assertEquals(initial.row.toFloat(), rendered.row, 0.0001f, "${level.id}/${vehicle.id} rendered in another row.")
            } else {
                assertEquals(initial.column.toFloat(), rendered.column, 0.0001f, "${level.id}/${vehicle.id} rendered in another column.")
            }
            if (vehicle.id != movingVehicleId) {
                assertEquals(
                    RenderPosition(initial.row.toFloat(), initial.column.toFloat()),
                    rendered,
                    "${level.id}/${vehicle.id} was visually displaced."
                )
            }
        }
    }

    private fun assertPinnedRenderInvariants(
        level: LevelDefinition,
        engine: PuzzleEngine,
        state: com.traffic.escape.compat.model.BoardState,
        movedVehicleId: String,
        layout: GameLayout
    ) {
        val positions = engine.vehicles.mapIndexed { index, vehicle ->
            vehicle.id to RenderPosition(
                state.positions[index].row.toFloat(),
                state.positions[index].column.toFloat()
            )
        }.toMap()
        val vehicles = engine.vehicles.filterNot { engine.isVehicleCleared(state, it.id) }
        val movedVehicle = vehicles.first { it.id == movedVehicleId }
        val adjusted = VehicleSpriteLayout.contactAdjustedPosition(
            movedVehicle,
            level.targetVehicleId,
            layout.cellSize,
            vehicles,
            positions
        )
        val original = positions.getValue(movedVehicleId)
        val pinnedOffsets = mapOf(
            movedVehicleId to RenderPosition(
                adjusted.row - original.row,
                adjusted.column - original.column
            )
        )
        val displayed = VehicleSpriteLayout.contactAdjustedPositions(
            vehicles,
            level.targetVehicleId,
            layout.cellSize,
            positions,
            movingVehicleId = null,
            pinnedContactOffsets = pinnedOffsets
        )

        val movedRendered = displayed.getValue(movedVehicleId)
        if (movedVehicle.orientation == Orientation.HORIZONTAL) {
            assertEquals(
                original.row,
                movedRendered.row,
                0.0001f,
                "${level.id}/$movedVehicleId pinned across rows."
            )
            assertEquals(adjusted.column, movedRendered.column, 0.0001f)
        } else {
            assertEquals(
                original.column,
                movedRendered.column,
                0.0001f,
                "${level.id}/$movedVehicleId pinned across columns."
            )
            assertEquals(adjusted.row, movedRendered.row, 0.0001f)
        }
        vehicles.filterNot { it.id == movedVehicleId }.forEach { other ->
            assertEquals(
                positions.getValue(other.id),
                displayed.getValue(other.id),
                "${level.id}/${other.id} moved visually when another car was pinned."
            )
        }
        assertRenderedCarsInBoundsAndNotOverlapping(level, layout, displayed)
    }

    private fun assertRenderedCarsInBoundsAndNotOverlapping(
        level: LevelDefinition,
        layout: GameLayout,
        positions: Map<String, RenderPosition>
    ) {
        val bounds = level.vehicles.map { vehicle ->
            val horizontal = vehicle.orientation == Orientation.HORIZONTAL
            val footprintWidth = if (horizontal) vehicle.length else 1
            val footprintHeight = if (horizontal) 1 else vehicle.length
            val position = positions.getValue(vehicle.id)
            val fit = VehicleSpriteLayout.visibleFitForVehicle(
                vehicle,
                level.targetVehicleId,
                layout.cellSize
            )
            val centerX = layout.boardLeft + (position.column + footprintWidth / 2f) * layout.cellSize
            val centerY = layout.boardTop - (position.row + footprintHeight / 2f) * layout.cellSize
            RenderBounds(
                left = centerX - fit.width / 2f,
                right = centerX + fit.width / 2f,
                bottom = centerY - fit.height / 2f,
                top = centerY + fit.height / 2f
            ).also { carBounds ->
                assertTrue(
                    carBounds.left >= layout.boardLeft - 0.01f &&
                        carBounds.right <= layout.boardRight + 0.01f &&
                        carBounds.bottom >= layout.boardBottom - 0.01f &&
                        carBounds.top <= layout.boardTop + 0.01f,
                    "${level.id}/${vehicle.id} rendered outside the board."
                )
            }
        }
        bounds.forEachIndexed { index, first ->
            for (otherIndex in index + 1 until bounds.size) {
                val second = bounds[otherIndex]
                val overlapX = minOf(first.right, second.right) - maxOf(first.left, second.left)
                val overlapY = minOf(first.top, second.top) - maxOf(first.bottom, second.bottom)
                assertFalse(
                    overlapX > 0.01f && overlapY > 0.01f,
                    "${level.id} rendered vehicles $index and $otherIndex overlapping."
                )
            }
        }
    }

    private fun productionLevels(): List<LevelDefinition> {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val directory = FileHandle(File(source.toURI()).parentFile)
        val levels = directory.list(".json")
            .filter { it.name().matches(Regex("level-\\d+\\.json")) }
            .map(LevelRepository()::load)
            .sortedBy { it.id.substringAfterLast('-').toInt() }
        assertEquals(130, levels.size, "The drag regression test must cover all production levels.")
        assertEquals((1..130).toList(), levels.map { it.id.substringAfterLast('-').toInt() })
        return levels
    }

    private data class RenderBounds(
        val left: Float,
        val right: Float,
        val bottom: Float,
        val top: Float
    )
}
