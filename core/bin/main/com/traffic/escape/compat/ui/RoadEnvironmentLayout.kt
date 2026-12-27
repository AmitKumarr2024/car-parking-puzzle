package com.traffic.escape.compat.ui

import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class RoadSurfaceMetrics(
    val roadWidth: Float,
    val curbWidth: Float,
    val sidewalkWidth: Float
)

data class CityBlockBounds(
    val sidewalk: DecorationBounds,
    val pedestrianPath: DecorationBounds
)

data class RoadsideTilePlacement(
    val path: String,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val rotationDegrees: Float
) {
    val bounds: DecorationBounds
        get() {
            val angle = Math.toRadians(rotationDegrees.toDouble())
            val rotatedWidth = abs(cos(angle)).toFloat() * width +
                abs(sin(angle)).toFloat() * height
            val rotatedHeight = abs(sin(angle)).toFloat() * width +
                abs(cos(angle)).toFloat() * height
            return DecorationBounds(
                centerX - rotatedWidth / 2f,
                centerY - rotatedHeight / 2f,
                centerX + rotatedWidth / 2f,
                centerY + rotatedHeight / 2f
            )
        }
}

private data class SidewalkCornerSpec(
        val path: String,
        val connections: Set<RoadPort>,
        val centerX: Float,
        val centerY: Float
)

object RoadEnvironmentLayout {
    private const val ROAD_OFFSET_CELL_RATIO = 1.4f
    private const val ROAD_WIDTH_CELL_RATIO = 0.9f
    private const val CURB_WIDTH_CELL_RATIO = 0.05f
    private const val SIDEWALK_WIDTH_CELL_RATIO = 0.62f
    private const val EXIT_FLOWER_CLEARANCE_CELL_RATIO = 1.6f
    private const val FLOWER_SIDEWALK_TILE =
        "roads/environment/sidewalks/sidewalk-straight-flower.png"
    private const val OUTER_SIDE_EXIT_OPENING_WIDTH_CELL_RATIO = 4.8f
    private const val OUTER_RIGHT_EXIT_OPENING_WIDTH_CELL_RATIO = 4.8f
    private const val RIGHT_SIDE_EXIT_DROP_CELL_RATIO = 0.25f

    fun roadMetrics(layout: GameLayout): RoadSurfaceMetrics = RoadSurfaceMetrics(
        roadWidth = layout.cellSize * ROAD_WIDTH_CELL_RATIO,
        curbWidth = layout.cellSize * CURB_WIDTH_CELL_RATIO,
        sidewalkWidth = layout.cellSize * SIDEWALK_WIDTH_CELL_RATIO
    )

    fun roadCenterlineOffset(layout: GameLayout): Float =
        layout.cellSize * ROAD_OFFSET_CELL_RATIO

    fun sidewalkOuterCornerRadius(layout: GameLayout): Float {
        val metrics = roadMetrics(layout)
        return RoadNetworkLayout.perimeterCornerRadius(layout) +
            metrics.roadWidth / 2f +
            metrics.curbWidth +
            metrics.sidewalkWidth
    }

    fun perimeterRoadSurfaceBounds(layout: GameLayout): List<DecorationBounds> {
        val metrics = roadMetrics(layout)
        val roadRadius = metrics.roadWidth / 2f + metrics.curbWidth
        return RoadNetworkLayout.perimeterCenterline(layout).zipWithNext { start, end ->
            DecorationBounds(
                minOf(start.x, end.x) - roadRadius,
                minOf(start.y, end.y) - roadRadius,
                maxOf(start.x, end.x) + roadRadius,
                maxOf(start.y, end.y) + roadRadius
            )
        }
    }

    fun cityBounds(layout: GameLayout): CityBlockBounds {
        val metrics = roadMetrics(layout)
        val pedestrianOffset = roadCenterlineOffset(layout) +
            metrics.roadWidth / 2f + metrics.curbWidth + metrics.sidewalkWidth / 2f
        val pedestrianPath = DecorationBounds(
            layout.boardLeft - pedestrianOffset,
            layout.boardBottom - pedestrianOffset,
            layout.boardRight + pedestrianOffset,
            layout.boardTop + pedestrianOffset
        )
        return CityBlockBounds(
            sidewalk = pedestrianPath.expanded(metrics.sidewalkWidth / 2f),
            pedestrianPath = pedestrianPath
        )
    }

    fun sidewalkSegments(layout: GameLayout): List<DecorationBounds> {
        val bounds = cityBounds(layout).sidewalk
        val width = roadMetrics(layout).sidewalkWidth
        val innerLeft = bounds.left + width
        val innerRight = bounds.right - width
        val innerBottom = bounds.bottom + width
        val innerTop = bounds.top - width
        return listOf(
            DecorationBounds(bounds.left, innerTop, bounds.right, bounds.top),
            DecorationBounds(bounds.left, bounds.bottom, bounds.right, innerBottom),
            DecorationBounds(bounds.left, bounds.bottom, innerLeft, bounds.top),
            DecorationBounds(innerRight, bounds.bottom, bounds.right, bounds.top)
        )
    }

    fun sidewalkDecorationTiles(
        layout: GameLayout,
        blockedBounds: List<DecorationBounds> = emptyList(),
        flowerFreeExitBounds: List<DecorationBounds> = emptyList()
    ): List<RoadsideTilePlacement> {
        val sidewalk = cityBounds(layout).sidewalk
        val thickness = roadMetrics(layout).sidewalkWidth
        val cornerExtent = sidewalkOuterCornerRadius(layout)
        val innerLeft = sidewalk.left + cornerExtent
        val innerRight = sidewalk.right - cornerExtent
        val innerBottom = sidewalk.bottom + cornerExtent
        val innerTop = sidewalk.top - cornerExtent
        val leftCurvePath = "roads/environment/sidewalks/sidewalk-curve-left.png"
        val rightCurvePath = "roads/environment/sidewalks/sidewalk-curve-right.png"
        return buildList {
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-flower.png",
                innerLeft,
                innerRight,
                sidewalk.top - thickness / 2f,
                thickness,
                0f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-shrub.png",
                innerLeft,
                innerRight,
                sidewalk.bottom + thickness / 2f,
                thickness,
                180f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-shrub.png",
                innerBottom,
                innerTop,
                sidewalk.left + thickness / 2f,
                thickness,
                90f
            )
            addStraightTiles(
                this,
                "roads/environment/sidewalks/sidewalk-straight-flower.png",
                innerBottom,
                innerTop,
                sidewalk.right - thickness / 2f,
                thickness,
                -90f
            )
            listOf(
                SidewalkCornerSpec(
                    leftCurvePath,
                    setOf(RoadPort.EAST, RoadPort.SOUTH),
                    sidewalk.left + cornerExtent / 2f,
                    sidewalk.top - cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    rightCurvePath,
                    setOf(RoadPort.WEST, RoadPort.SOUTH),
                    sidewalk.right - cornerExtent / 2f,
                    sidewalk.top - cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    leftCurvePath,
                    setOf(RoadPort.WEST, RoadPort.NORTH),
                    sidewalk.right - cornerExtent / 2f,
                    sidewalk.bottom + cornerExtent / 2f
                ),
                SidewalkCornerSpec(
                    rightCurvePath,
                    setOf(RoadPort.EAST, RoadPort.NORTH),
                    sidewalk.left + cornerExtent / 2f,
                    sidewalk.bottom + cornerExtent / 2f
                )
            ).forEach { corner ->
                addCornerTile(
                    this,
                    corner.path,
                    corner.centerX,
                    corner.centerY,
                    cornerExtent,
                    cornerExtent,
                    cornerRotationDegrees(corner.path, corner.connections)
                )
            }
        }.filterNot { tile ->
            blockedBounds.any(tile.bounds::intersects) ||
                (tile.path == FLOWER_SIDEWALK_TILE &&
                    flowerFreeExitBounds.any(tile.bounds::intersects))
        }
    }

    fun exitFlowerClearanceBounds(
        level: LevelDefinition,
        layout: GameLayout
    ): List<DecorationBounds> {
        val sidewalk = cityBounds(layout).sidewalk
        val thickness = roadMetrics(layout).sidewalkWidth
        val halfClearance = layout.cellSize * EXIT_FLOWER_CLEARANCE_CELL_RATIO / 2f
        return level.parkingAccesses.distinct().map { exit ->
            when (exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> {
                    val centerY = layout.boardTop - (exit.position + 0.5f) * layout.cellSize
                    if (exit.side == ExitSide.LEFT) {
                        DecorationBounds(
                            sidewalk.left,
                            centerY - halfClearance,
                            sidewalk.left + thickness,
                            centerY + halfClearance
                        )
                    } else {
                        DecorationBounds(
                            sidewalk.right - thickness,
                            centerY - halfClearance,
                            sidewalk.right,
                            centerY + halfClearance
                        )
                    }
                }
                ExitSide.TOP, ExitSide.BOTTOM -> {
                    val centerX = layout.boardLeft + (exit.position + 0.5f) * layout.cellSize
                    if (exit.side == ExitSide.TOP) {
                        DecorationBounds(
                            centerX - halfClearance,
                            sidewalk.top - thickness,
                            centerX + halfClearance,
                            sidewalk.top
                        )
                    } else {
                        DecorationBounds(
                            centerX - halfClearance,
                            sidewalk.bottom,
                            centerX + halfClearance,
                            sidewalk.bottom + thickness
                        )
                    }
                }
            }
        }
    }

    fun outerSideExitClearanceBounds(layout: GameLayout): List<DecorationBounds> {
        val sidewalk = cityBounds(layout).sidewalk
        val thickness = roadMetrics(layout).sidewalkWidth
        val halfLeftOpeningWidth =
            layout.cellSize * OUTER_SIDE_EXIT_OPENING_WIDTH_CELL_RATIO / 2f
        val halfRightOpeningWidth =
            layout.cellSize * OUTER_RIGHT_EXIT_OPENING_WIDTH_CELL_RATIO / 2f
        return listOf(
            DecorationBounds(
                sidewalk.left,
                outerSideExitCenterY(layout, ExitSide.LEFT) - halfLeftOpeningWidth,
                sidewalk.left + thickness,
                outerSideExitCenterY(layout, ExitSide.LEFT) + halfLeftOpeningWidth
            ),
            DecorationBounds(
                sidewalk.right - thickness,
                outerSideExitCenterY(layout, ExitSide.RIGHT) - halfRightOpeningWidth,
                sidewalk.right,
                outerSideExitCenterY(layout, ExitSide.RIGHT) + halfRightOpeningWidth
            )
        )
    }

    fun outerSideExitCenterY(layout: GameLayout, side: ExitSide): Float {
        val centerY = (layout.boardBottom + layout.boardTop) / 2f
        return when (side) {
            ExitSide.LEFT -> centerY
            ExitSide.RIGHT -> centerY - layout.cellSize * RIGHT_SIDE_EXIT_DROP_CELL_RATIO
            ExitSide.TOP, ExitSide.BOTTOM ->
                error("Outer side exit center is only defined for left and right outlets.")
        }
    }

    private fun cornerRotationDegrees(path: String, connections: Set<RoadPort>): Float {
        val rotation = (0..3)
            .map { it * 90 }
            .firstOrNull { degrees ->
                RoadTileCatalog.rotatedConnections(path, degrees) == connections
            }
            ?: error("No rotation of '$path' connects sidewalk ports $connections.")
        return if (rotation > 180) (rotation - 360).toFloat() else rotation.toFloat()
    }

    private fun addCornerTile(
        output: MutableList<RoadsideTilePlacement>,
        path: String,
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float
    ) {
        output += RoadsideTilePlacement(
            path,
            centerX,
            centerY,
            width,
            height,
            rotationDegrees
        )
    }

    private fun addStraightTiles(
        output: MutableList<RoadsideTilePlacement>,
        path: String,
        start: Float,
        end: Float,
        fixedCenter: Float,
        thickness: Float,
        rotationDegrees: Float
    ) {
        val sprite = EnvironmentSpriteCatalog.sprite(path)
        val scale = thickness / sprite.height
        val tileLength = sprite.width * scale
        val segmentLength = end - start
        if (segmentLength < tileLength || tileLength <= 0f) return
        val count = (segmentLength / tileLength).roundToInt().coerceAtLeast(1)
        val fittedTileLength = segmentLength / count
        repeat(count) { index ->
            val along = start + fittedTileLength * (index + 0.5f)
            val horizontal = rotationDegrees == 0f || abs(rotationDegrees) == 180f
            output += RoadsideTilePlacement(
                path = path,
                centerX = if (horizontal) along else fixedCenter,
                centerY = if (horizontal) fixedCenter else along,
                width = fittedTileLength,
                height = thickness,
                rotationDegrees = rotationDegrees
            )
        }

    }
}
