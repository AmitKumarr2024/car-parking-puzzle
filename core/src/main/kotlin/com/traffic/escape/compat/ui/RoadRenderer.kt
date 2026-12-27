package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import kotlin.math.abs
import kotlin.math.hypot

data class RoadSurfaceQuad(
    val first: WorldPoint,
    val second: WorldPoint,
    val third: WorldPoint,
    val fourth: WorldPoint
)

data class RoadLaneMarking(val points: List<RoadCenterlinePoint>)

internal const val EAST_CROSSWALK_EXTENSION_SCREEN_RATIO = 0.046f
internal const val WEST_CROSSWALK_EXTENSION_SCREEN_RATIO = 0.03f
internal const val SIDE_CROSSWALK_STRIPE_COUNT = 5
internal const val SIDE_CROSSWALK_STRIPE_SPAN_RATIO = 0.85f
internal const val TOP_CROSSWALK_EXTENSION_SCREEN_RATIO = 0.004f
internal const val BOTTOM_CROSSWALK_EXTENSION_SCREEN_RATIO = 0.009f

object RoadSurfaceGeometry {
    fun connectorSurface(
        start: RoadCenterlinePoint,
        end: RoadCenterlinePoint,
        startWidth: Float,
        endWidth: Float
    ): RoadSurfaceQuad {
        require(startWidth > 0f && endWidth > 0f)
        val dx = end.x - start.x
        val dy = end.y - start.y
        val length = hypot(dx, dy)
        require(length > 0f)
        val normalX = -dy / length
        val normalY = dx / length
        val startHalfWidth = startWidth / 2f
        val endHalfWidth = endWidth / 2f
        return RoadSurfaceQuad(
            first = WorldPoint(start.x + normalX * startHalfWidth, start.y + normalY * startHalfWidth),
            second = WorldPoint(end.x + normalX * endHalfWidth, end.y + normalY * endHalfWidth),
            third = WorldPoint(end.x - normalX * endHalfWidth, end.y - normalY * endHalfWidth),
            fourth = WorldPoint(start.x - normalX * startHalfWidth, start.y - normalY * startHalfWidth)
        )
    }

    fun centerlineDashes(
        centerline: List<RoadCenterlinePoint>,
        roadWidth: Float
    ): List<RoadLaneMarking> {
        if (centerline.size < 2 || roadWidth <= 0f) return emptyList()

        val dashLength = roadWidth * LANE_DASH_LENGTH_RATIO
        val dashGap = roadWidth * LANE_DASH_GAP_RATIO
        val markings = mutableListOf<RoadLaneMarking>()
        var runStart: RoadCenterlinePoint? = null
        var runEnd: RoadCenterlinePoint? = null
        var horizontalRun: Boolean? = null
        var runDirection = 0

        fun finishRun() {
            val start = runStart
            val end = runEnd
            if (start != null && end != null) {
                val dx = end.x - start.x
                val dy = end.y - start.y
                val runLength = hypot(dx, dy)
                val dashCount = ((runLength + dashGap) / (dashLength + dashGap)).toInt()
                if (dashCount > 0) {
                    val patternLength = dashCount * dashLength + (dashCount - 1) * dashGap
                    val inset = (runLength - patternLength) / 2f
                    repeat(dashCount) { index ->
                        val dashStart = inset + index * (dashLength + dashGap)
                        markings += RoadLaneMarking(
                            listOf(
                                interpolate(start, end, dashStart / runLength),
                                interpolate(start, end, (dashStart + dashLength) / runLength)
                            )
                        )
                    }
                }
            }
            runStart = null
            runEnd = null
            horizontalRun = null
            runDirection = 0
        }

        centerline.zipWithNext().forEach { (start, end) ->
            val dx = end.x - start.x
            val dy = end.y - start.y
            val horizontal = when {
                abs(dy) <= STRAIGHT_SEGMENT_TOLERANCE && abs(dx) > STRAIGHT_SEGMENT_TOLERANCE -> true
                abs(dx) <= STRAIGHT_SEGMENT_TOLERANCE && abs(dy) > STRAIGHT_SEGMENT_TOLERANCE -> false
                else -> null
            }
            if (horizontal == null) {
                finishRun()
                return@forEach
            }
            val direction = if (if (horizontal) dx > 0f else dy > 0f) 1 else -1
            val currentEnd = runEnd
            val canExtend = currentEnd != null &&
                horizontalRun == horizontal &&
                runDirection == direction &&
                if (horizontal) {
                    abs(currentEnd.y - start.y) <= STRAIGHT_SEGMENT_TOLERANCE
                } else {
                    abs(currentEnd.x - start.x) <= STRAIGHT_SEGMENT_TOLERANCE
                }
            if (!canExtend) {
                finishRun()
                runStart = start
                horizontalRun = horizontal
                runDirection = direction
            }
            runEnd = end
        }
        finishRun()
        return markings
    }

    fun crossingStripes(
        crossing: PedestrianCrossingMarking,
        stripeLengthScale: Float = crossing.stripeScale,
        stripeCount: Int = CROSSWALK_STRIPE_COUNT
    ): List<RoadSurfaceQuad> {
        require(stripeCount >= 2)
        val acrossX = -crossing.tangentY
        val acrossY = crossing.tangentX
        val halfRoadWidth = crossing.roadWidth / 2f
        val stripeHalfLength = maxOf(1f, stripeLengthScale * CROSSWALK_STRIPE_HALF_LENGTH_RATIO)
        val stripeSpacing = crossing.stripeScale * CROSSWALK_STRIPE_SPACING_RATIO
        return List(stripeCount) { index ->
            val offset = (index - (stripeCount - 1) / 2f) * stripeSpacing
            val centerX = crossing.centerX + crossing.tangentX * offset
            val centerY = crossing.centerY + crossing.tangentY * offset
            RoadSurfaceQuad(
                first = WorldPoint(
                    centerX - crossing.tangentX * stripeHalfLength - acrossX * halfRoadWidth,
                    centerY - crossing.tangentY * stripeHalfLength - acrossY * halfRoadWidth
                ),
                second = WorldPoint(
                    centerX + crossing.tangentX * stripeHalfLength - acrossX * halfRoadWidth,
                    centerY + crossing.tangentY * stripeHalfLength - acrossY * halfRoadWidth
                ),
                third = WorldPoint(
                    centerX + crossing.tangentX * stripeHalfLength + acrossX * halfRoadWidth,
                    centerY + crossing.tangentY * stripeHalfLength + acrossY * halfRoadWidth
                ),
                fourth = WorldPoint(
                    centerX - crossing.tangentX * stripeHalfLength + acrossX * halfRoadWidth,
                    centerY - crossing.tangentY * stripeHalfLength + acrossY * halfRoadWidth
                )
            )
        }
    }

    fun crossingStripesToSurfaceEdge(
        crossing: PedestrianCrossingMarking,
        surface: RoadSurfaceQuad,
        stripeCount: Int = CROSSWALK_STRIPE_COUNT,
        spanScale: Float = 1f
    ): List<RoadSurfaceQuad> {
        require(stripeCount >= 2)
        require(spanScale.isFinite() && spanScale > 0f && spanScale <= 1f)
        val tangent = crossing.tangentX to crossing.tangentY
        val centerAlongTangent =
            crossing.centerX * tangent.first + crossing.centerY * tangent.second
        val boardwardEdge = centerAlongTangent -
            crossingHalfExtent(crossing.roadWidth, crossing.stripeScale)
        val roadwardEdge = (
            (surface.second.x + surface.third.x) / 2f
                ) * tangent.first +
            ((surface.second.y + surface.third.y) / 2f) * tangent.second
        val stripeHalfLength =
            maxOf(1f, crossing.stripeScale * CROSSWALK_STRIPE_HALF_LENGTH_RATIO)
        val availableStripeSpan =
            roadwardEdge - boardwardEdge - stripeHalfLength * 2f
        require(availableStripeSpan > 0f) { "The road connector is too short for a zebra crossing." }
        val spacingScale = availableStripeSpan * spanScale /
            ((stripeCount - 1) * CROSSWALK_STRIPE_SPACING_RATIO)
        val alignedCenter = (boardwardEdge + roadwardEdge) / 2f
        val centerShift = alignedCenter - centerAlongTangent
        val shifted = crossing.copy(
            centerX = crossing.centerX + tangent.first * centerShift,
            centerY = crossing.centerY + tangent.second * centerShift,
            stripeScale = spacingScale
        )
        return crossingStripes(shifted, crossing.stripeScale, stripeCount)
    }

    fun crossingStripeAvailableSpan(
        crossing: PedestrianCrossingMarking,
        surface: RoadSurfaceQuad
    ): Float {
        val tangent = crossing.tangentX to crossing.tangentY
        val centerAlongTangent = crossing.centerX * tangent.first + crossing.centerY * tangent.second
        val boardwardEdge = centerAlongTangent -
            crossingHalfExtent(crossing.roadWidth, crossing.stripeScale)
        val roadwardEdge =
            ((surface.second.x + surface.third.x) / 2f) * tangent.first +
                ((surface.second.y + surface.third.y) / 2f) * tangent.second
        val stripeHalfLength = maxOf(
            1f,
            crossing.stripeScale * CROSSWALK_STRIPE_HALF_LENGTH_RATIO
        )
        return roadwardEdge - boardwardEdge - stripeHalfLength * 2f
    }

    fun crossingSurface(
        crossing: PedestrianCrossingMarking,
        extensionTowardRoad: Float = 0f,
        roadStartWidth: Float = crossing.roadWidth,
        roadEndWidth: Float = crossing.roadWidth
    ): RoadSurfaceQuad {
        require(extensionTowardRoad.isFinite() && extensionTowardRoad >= 0f)
        require(roadStartWidth.isFinite() && roadStartWidth > 0f)
        require(roadEndWidth.isFinite() && roadEndWidth > 0f)
        val halfLength = crossingHalfExtent(crossing.roadWidth, crossing.stripeScale)
        val start = RoadCenterlinePoint(
            crossing.centerX - crossing.tangentX * halfLength,
            crossing.centerY - crossing.tangentY * halfLength
        )
        val end = RoadCenterlinePoint(
            crossing.centerX + crossing.tangentX * (halfLength + extensionTowardRoad),
            crossing.centerY + crossing.tangentY * (halfLength + extensionTowardRoad)
        )
        return connectorSurface(start, end, roadStartWidth, roadEndWidth)
    }

    fun crossingSurfaceToRoadEdge(
        crossing: PedestrianCrossingMarking,
        layout: GameLayout
    ): RoadSurfaceQuad {
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val roadInnerDistance = RoadEnvironmentLayout.roadCenterlineOffset(layout) -
            metrics.roadWidth / 2f - metrics.curbWidth
        val distanceFromBoard = when (crossing.exit.side) {
            ExitSide.LEFT -> layout.boardLeft - crossing.centerX
            ExitSide.RIGHT -> crossing.centerX - layout.boardRight
            ExitSide.TOP -> crossing.centerY - layout.boardTop
            ExitSide.BOTTOM -> layout.boardBottom - crossing.centerY
        }
        val extension = (
            roadInnerDistance -
                distanceFromBoard -
                crossingHalfExtent(crossing.roadWidth, crossing.stripeScale)
            ).coerceAtLeast(0f)
        val isSideCrossing =
            crossing.exit.side == ExitSide.LEFT || crossing.exit.side == ExitSide.RIGHT
        val connectorWidth = if (isSideCrossing) {
            layout.cellSize * SIDE_EXIT_OPENING_WIDTH_CELL_RATIO
        } else {
            crossing.roadWidth
        }
        return crossingSurface(crossing, extension, connectorWidth, connectorWidth)
    }

    fun extendCrossingTowardRoad(
        crossing: PedestrianCrossingMarking,
        extension: Float
    ): PedestrianCrossingMarking {
        require(extension.isFinite() && extension >= 0f)
        if (extension == 0f) return crossing
        val expandedScale = crossing.stripeScale + extension
        val centerShift = crossingHalfExtent(crossing.roadWidth, expandedScale) -
            crossingHalfExtent(crossing.roadWidth, crossing.stripeScale)
        return crossing.copy(
            centerX = crossing.centerX + crossing.tangentX * centerShift,
            centerY = crossing.centerY + crossing.tangentY * centerShift,
            stripeScale = expandedScale
        )
    }

    fun crossingHalfExtent(roadWidth: Float, stripeScale: Float = roadWidth): Float =
        (CROSSWALK_STRIPE_COUNT - 1) / 2f * stripeScale * CROSSWALK_STRIPE_SPACING_RATIO +
            maxOf(1f, stripeScale * CROSSWALK_STRIPE_HALF_LENGTH_RATIO)

    fun crossingBounds(crossing: PedestrianCrossingMarking): DecorationBounds {
        val stripes = crossingStripes(crossing)
        return DecorationBounds(
            left = stripes.minOf { minOf(it.first.x, it.second.x, it.third.x, it.fourth.x) },
            bottom = stripes.minOf { minOf(it.first.y, it.second.y, it.third.y, it.fourth.y) },
            right = stripes.maxOf { maxOf(it.first.x, it.second.x, it.third.x, it.fourth.x) },
            top = stripes.maxOf { maxOf(it.first.y, it.second.y, it.third.y, it.fourth.y) }
        )
    }

    private fun interpolate(
        start: RoadCenterlinePoint,
        end: RoadCenterlinePoint,
        progress: Float
    ) = RoadCenterlinePoint(
        start.x + (end.x - start.x) * progress,
        start.y + (end.y - start.y) * progress
    )

    private const val STRAIGHT_SEGMENT_TOLERANCE = 0.001f
    private const val LANE_DASH_LENGTH_RATIO = 0.46f
    private const val LANE_DASH_GAP_RATIO = 0.32f
    internal const val CROSSWALK_STRIPE_COUNT = 5
    private const val CROSSWALK_STRIPE_HALF_LENGTH_RATIO = 0.055f
    private const val CROSSWALK_STRIPE_SPACING_RATIO = 0.22f
}

internal object RoadSurfacePalette {
    val GROUND = Color(0.12f, 0.34f, 0.13f, 1f)
    val ASPHALT = Color(0.08f, 0.105f, 0.13f, 1f)
    val LANE_MARKING = Color(0.96f, 0.82f, 0.43f, 0.94f)
    val CROSSWALK = Color(0.92f, 0.91f, 0.84f, 1f)
    val RIVER_GRASS_BANK = Color(0.24f, 0.48f, 0.16f, 1f)
    val RIVER_STONE_BANK = Color(0.48f, 0.47f, 0.39f, 1f)
    val RIVER_STONE = Color(0.67f, 0.65f, 0.54f, 1f)
    val RIVER_WATER = Color(0.08f, 0.53f, 0.78f, 1f)
    val RIVER_FLOW = Color(0.78f, 0.95f, 1f, 0.9f)
    val CONNECTOR_CURB = Color(0.58f, 0.57f, 0.53f, 1f)
}

private data class RoadSurfaceStrip(
    val centerline: List<RoadCenterlinePoint>,
    val roadWidth: Float,
    val curbWidth: Float
)

internal data class RoadCrossingGeometry(
    val surfaces: List<RoadSurfaceQuad>,
    val stripes: List<RoadSurfaceQuad>
)

internal fun roadCrossingGeometry(
    level: LevelDefinition,
    layout: GameLayout,
    worldProjection: WorldProjection? = null
): RoadCrossingGeometry {
    val crossings = PedestrianLayout.crossingMarkings(level, layout, worldProjection)
    val crossingExtensions = crossings.map { crossing ->
        val extension = when (crossing.exit.side) {
            ExitSide.TOP -> layout.screenHeight * TOP_CROSSWALK_EXTENSION_SCREEN_RATIO
            ExitSide.BOTTOM -> layout.screenHeight * BOTTOM_CROSSWALK_EXTENSION_SCREEN_RATIO
            ExitSide.LEFT -> layout.screenWidth * WEST_CROSSWALK_EXTENSION_SCREEN_RATIO
            ExitSide.RIGHT -> layout.screenWidth * EAST_CROSSWALK_EXTENSION_SCREEN_RATIO
        }
        crossing to extension
    }
    val roadAlignedCrossings = crossingExtensions.map { (crossing, extension) ->
        if (extension == 0f) crossing else RoadSurfaceGeometry.extendCrossingTowardRoad(crossing, extension)
    }
    val surfaces = roadAlignedCrossings.map { crossing ->
        when (crossing.exit.side) {
            ExitSide.LEFT, ExitSide.RIGHT ->
                RoadSurfaceGeometry.crossingSurfaceToRoadEdge(crossing, layout)
            ExitSide.TOP, ExitSide.BOTTOM -> RoadSurfaceGeometry.crossingSurface(crossing)
        }
    }
    val westReferenceCrossings = crossingExtensions.map { (crossing, _) ->
        if (crossing.exit.side != ExitSide.RIGHT) return@map null
        val westCrossing = crossing.copy(
            exit = crossing.exit.copy(side = ExitSide.LEFT),
            centerX = layout.boardLeft - (crossing.centerX - layout.boardRight),
            tangentX = -1f
        )
        westCrossing to RoadSurfaceGeometry.crossingSurfaceToRoadEdge(
            RoadSurfaceGeometry.extendCrossingTowardRoad(
                westCrossing,
                layout.screenWidth * WEST_CROSSWALK_EXTENSION_SCREEN_RATIO
            ),
            layout
        )
    }
    return RoadCrossingGeometry(
        surfaces = surfaces,
        stripes = crossingExtensions.zip(surfaces).flatMapIndexed { index, (alignment, surface) ->
            val crossing = alignment.first
            val stripeCount = when (crossing.exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> SIDE_CROSSWALK_STRIPE_COUNT
                ExitSide.TOP, ExitSide.BOTTOM -> RoadSurfaceGeometry.CROSSWALK_STRIPE_COUNT
            }
            val spanScale = when (crossing.exit.side) {
                ExitSide.LEFT -> SIDE_CROSSWALK_STRIPE_SPAN_RATIO
                ExitSide.RIGHT -> {
                    val (westCrossing, westSurface) =
                        requireNotNull(westReferenceCrossings[index])
                    val westSpan =
                        RoadSurfaceGeometry.crossingStripeAvailableSpan(westCrossing, westSurface)
                    val eastSpan =
                        RoadSurfaceGeometry.crossingStripeAvailableSpan(crossing, surface)
                    (SIDE_CROSSWALK_STRIPE_SPAN_RATIO * westSpan / eastSpan)
                        .coerceAtMost(1f)
                }
                ExitSide.TOP, ExitSide.BOTTOM -> 1f
            }
            RoadSurfaceGeometry.crossingStripesToSurfaceEdge(
                crossing,
                surface,
                stripeCount,
                spanScale
            )
        }
    )
}

internal object RiverFlowGeometry {
    fun xAt(river: HeavenRiverPath, progress: Float): Float {
        val position = progress.coerceIn(0f, 1f) * (river.points.size - 1)
        val index = position.toInt().coerceAtMost(river.points.lastIndex - 1)
        val fraction = position - index
        val startIndex = if (river.flowsLeft) river.points.lastIndex - index else index
        val endIndex = if (river.flowsLeft) startIndex - 1 else startIndex + 1
        val start = river.points[startIndex]
        val end = river.points[endIndex]
        return start.x + (end.x - start.x) * fraction
    }

    fun yAt(river: HeavenRiverPath, progress: Float, screenWidth: Float, screenHeight: Float): Float {
        val artworkX = (xAt(river, progress) / screenWidth).coerceIn(0f, 1f)
        val centerline = if (river.flowsLeft) BOTTOM_WATER_CENTERLINE else TOP_WATER_CENTERLINE
        val position = artworkX * (centerline.lastIndex)
        val index = position.toInt().coerceAtMost(centerline.lastIndex - 1)
        val fraction = position - index
        val start = centerline[index]
        val end = centerline[index + 1]
        val yFromTop = start + (end - start) * fraction
        return screenHeight * (1f - yFromTop)
    }

    private val TOP_WATER_CENTERLINE = listOf(
        0.100f, 0.0856f, 0.0653f, 0.0616f, 0.0747f, 0.0906f, 0.0910f,
        0.0780f, 0.0653f, 0.0613f, 0.0675f, 0.0856f, 0.100f
    )
    private val BOTTOM_WATER_CENTERLINE = listOf(
        0.914f, 0.8947f, 0.8853f, 0.8893f, 0.902f, 0.9163f, 0.921f,
        0.9134f, 0.8934f, 0.8822f, 0.8844f, 0.8997f, 0.914f
    )
}

class RoadRenderer(private val shapes: ShapeRenderer) {
    var projection: Matrix4 = Matrix4()
    var backgroundProjection: Matrix4 = Matrix4()
    private var screenWidth = 0f
    private var screenHeight = 0f
    private var roadStrips: List<RoadSurfaceStrip> = emptyList()
    private var perimeterLaneMarkings: List<RoadLaneMarking> = emptyList()
    private var laneMarkingWidth = 0f
    private var crossingSurfaces: List<RoadSurfaceQuad> = emptyList()
    private var crossingStripes: List<RoadSurfaceQuad> = emptyList()
    private var rivers: List<HeavenRiverPath> = emptyList()
    private var riverPhase = 0f

    fun resize(
        level: LevelDefinition,
        layout: GameLayout,
        worldProjection: WorldProjection? = null
    ) {
        screenWidth = layout.screenWidth
        screenHeight = layout.screenHeight
        rivers = HeavenRiverLayout.create(layout, worldProjection)
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val perimeterCenterline = RoadNetworkLayout.perimeterCenterline(layout)
        perimeterLaneMarkings = RoadSurfaceGeometry.centerlineDashes(
            perimeterCenterline,
            metrics.roadWidth
        )
        laneMarkingWidth = metrics.roadWidth * LANE_MARKING_WIDTH_RATIO
        roadStrips = buildList {
            add(
                RoadSurfaceStrip(
                    perimeterCenterline,
                    metrics.roadWidth,
                    metrics.curbWidth
                )
            )
        }.distinctBy { it.centerline to it.roadWidth }
        // The reconstructed background's road edges sit farther from the board than layout geometry.
        val crossingGeometry = roadCrossingGeometry(level, layout, worldProjection)
        crossingSurfaces = crossingGeometry.surfaces
        crossingStripes = crossingGeometry.stripes
    }

    fun update(delta: Float) {
        require(delta >= 0f)
        riverPhase = (riverPhase + delta * RIVER_FLOW_SPEED) % 1f
    }

    fun draw() {
        drawGround()
        drawRoadNetwork()
    }

    fun drawGround() {
        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = RoadSurfacePalette.GROUND
        shapes.rect(0f, 0f, screenWidth, screenHeight)
        shapes.end()
    }

    fun drawRoadNetwork() {
        drawRivers()

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        roadStrips.forEach { strip ->
            drawRoadStrip(
                strip.centerline,
                strip.roadWidth + strip.curbWidth * 2f,
                RoadSurfacePalette.ASPHALT
            )
        }
        drawLaneMarkings(perimeterLaneMarkings)
        shapes.end()
    }

    fun drawRiverFlow() {
        if (rivers.isEmpty()) return

        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        rivers.forEach(::drawRiverFlowStreaks)
        shapes.end()
    }

    private fun drawRivers() {
        if (rivers.isEmpty()) return

        shapes.projectionMatrix = backgroundProjection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        rivers.forEach(::drawRiver)
        shapes.end()
    }

    fun drawDepartureConnections() {
        if (crossingSurfaces.isEmpty()) return

        shapes.projectionMatrix = projection
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = RoadSurfacePalette.ASPHALT
        crossingSurfaces.forEach(::drawSurfaceQuad)
        drawCrossingMarkings()
        shapes.end()
    }

    private fun drawSurfaceQuad(quad: RoadSurfaceQuad) {
        shapes.triangle(
            quad.first.x, quad.first.y,
            quad.second.x, quad.second.y,
            quad.third.x, quad.third.y
        )
        shapes.triangle(
            quad.first.x, quad.first.y,
            quad.third.x, quad.third.y,
            quad.fourth.x, quad.fourth.y
        )
    }

    private fun drawLaneMarkings(markings: List<RoadLaneMarking>) {
        shapes.color = RoadSurfacePalette.LANE_MARKING
        markings.forEach { marking ->
            val points = marking.points
            for (index in 0 until points.lastIndex) {
                val start = points[index]
                val end = points[index + 1]
                shapes.rectLine(
                    start.x,
                    start.y,
                    end.x,
                    end.y,
                    laneMarkingWidth
                )
            }
        }
    }

    private fun drawCrossingMarkings() {
        shapes.color = RoadSurfacePalette.CROSSWALK
        crossingStripes.forEach { stripe ->
            shapes.triangle(
                stripe.first.x, stripe.first.y,
                stripe.second.x, stripe.second.y,
                stripe.third.x, stripe.third.y
            )
            shapes.triangle(
                stripe.first.x, stripe.first.y,
                stripe.third.x, stripe.third.y,
                stripe.fourth.x, stripe.fourth.y
            )
        }
    }

    private fun drawRiver(river: HeavenRiverPath) {
        drawRiverLine(river.points, river.width * RIVER_GRASS_BANK_WIDTH_RATIO, RoadSurfacePalette.RIVER_GRASS_BANK)
        drawRiverLine(river.points, river.width, RoadSurfacePalette.RIVER_STONE_BANK)
        drawRiverLine(river.points, river.width * RIVER_WATER_WIDTH_RATIO, RoadSurfacePalette.RIVER_WATER)
        drawRiverStones(river)
        drawRiverFlowStreaks(river)
    }

    private fun drawRiverFlowStreaks(river: HeavenRiverPath) {
        val strokeWidth = maxOf(1f, river.width * RIVER_FLOW_WIDTH_RATIO)
        repeat(RIVER_FLOW_STREAK_COUNT) { index ->
            val start = (riverPhase + index.toFloat() / RIVER_FLOW_STREAK_COUNT) % 1f
            val end = start + RIVER_FLOW_STREAK_LENGTH
            if (end <= 1f) {
                shapes.color = RoadSurfacePalette.RIVER_FLOW
                var previousX = RiverFlowGeometry.xAt(river, start)
                var previousY = RiverFlowGeometry.yAt(river, start, screenWidth, screenHeight)
                var segment = 1
                while (segment <= RIVER_FLOW_CURVE_SEGMENTS) {
                    val progress = start +
                        (end - start) * segment / RIVER_FLOW_CURVE_SEGMENTS
                    val x = RiverFlowGeometry.xAt(river, progress)
                    val y = RiverFlowGeometry.yAt(river, progress, screenWidth, screenHeight)
                    shapes.rectLine(previousX, previousY, x, y, strokeWidth)
                    previousX = x
                    previousY = y
                    segment++
                }
            }
        }
    }

    private fun drawRiverStones(river: HeavenRiverPath) {
        shapes.color = RoadSurfacePalette.RIVER_STONE
        var index = 2
        while (index < river.points.lastIndex) {
            val previous = river.points[index - 1]
            val next = river.points[index + 1]
            val center = river.points[index]
            val dx = next.x - previous.x
            val dy = next.y - previous.y
            val length = maxOf(0.001f, kotlin.math.hypot(dx, dy))
            val side = if (index % 2 == 0) 1f else -1f
            val offset = river.width * RIVER_STONE_OFFSET_RATIO * side
            shapes.circle(
                center.x - dy / length * offset,
                center.y + dx / length * offset,
                maxOf(1f, river.width * RIVER_STONE_RADIUS_RATIO)
            )
            index += RIVER_STONE_SPACING_POINTS
        }
    }

    private fun drawRiverLine(points: List<WorldPoint>, width: Float, color: Color) {
        shapes.color = color
        for (index in 0 until points.lastIndex) {
            val start = points[index]
            val end = points[index + 1]
            shapes.rectLine(start.x, start.y, end.x, end.y, width)
        }
        val radius = width / 2f
        points.forEach { point ->
            shapes.circle(point.x, point.y, radius, ROUND_JOIN_SEGMENTS)
        }
    }

    private fun drawRoadStrip(
        points: List<RoadCenterlinePoint>,
        roadWidth: Float,
        color: Color
    ) {
        val halfWidth = roadWidth / 2f

        shapes.color = color
        for (index in 0 until points.lastIndex) {
            val start = points[index]
            val end = points[index + 1]
            val dx = end.x - start.x
            val dy = end.y - start.y
            val length = hypot(dx, dy)
            if (length <= 0.0001f) continue
            val normalX = -dy / length * halfWidth
            val normalY = dx / length * halfWidth

            val startLeftX = start.x + normalX
            val startLeftY = start.y + normalY
            val startRightX = start.x - normalX
            val startRightY = start.y - normalY
            val endLeftX = end.x + normalX
            val endLeftY = end.y + normalY
            val endRightX = end.x - normalX
            val endRightY = end.y - normalY
            shapes.triangle(
                startLeftX, startLeftY,
                startRightX, startRightY,
                endLeftX, endLeftY
            )
            shapes.triangle(
                startRightX, startRightY,
                endRightX, endRightY,
                endLeftX, endLeftY
            )
        }
        points.forEach { point ->
            shapes.circle(point.x, point.y, halfWidth, ROUND_JOIN_SEGMENTS)
        }
    }

    private companion object {
        const val ROUND_JOIN_SEGMENTS = 24
        const val RIVER_FLOW_SPEED = 0.2f
        const val RIVER_FLOW_STREAK_COUNT = 4
        const val RIVER_FLOW_STREAK_LENGTH = 0.055f
        const val RIVER_FLOW_CURVE_SEGMENTS = 8
        const val RIVER_FLOW_WIDTH_RATIO = 0.075f
        const val RIVER_GRASS_BANK_WIDTH_RATIO = 1.4f
        const val RIVER_WATER_WIDTH_RATIO = 0.72f
        const val RIVER_STONE_OFFSET_RATIO = 0.46f
        const val RIVER_STONE_RADIUS_RATIO = 0.075f
        const val RIVER_STONE_SPACING_POINTS = 3
        const val LANE_MARKING_WIDTH_RATIO = 0.065f
    }
}
