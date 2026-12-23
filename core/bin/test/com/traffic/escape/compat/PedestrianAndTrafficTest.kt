package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.ui.CityDecorationLayout
import com.traffic.escape.compat.ui.CityDecorationPlacement
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameUiLayout
import com.traffic.escape.compat.ui.PedestrianAnimator
import com.traffic.escape.compat.ui.PedestrianAssetCatalog
import com.traffic.escape.compat.ui.PedestrianDirection
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.PedestrianMovementState
import com.traffic.escape.compat.ui.PedestrianCrossingMarking
import com.traffic.escape.compat.ui.PedestrianRoute
import com.traffic.escape.compat.ui.PedestrianSystem
import com.traffic.escape.compat.ui.PedestrianVehicleObstacle
import com.traffic.escape.compat.ui.PedestrianWalker
import com.traffic.escape.compat.ui.RoadCenterlinePoint
import com.traffic.escape.compat.ui.RoadDepartureLayout
import com.traffic.escape.compat.ui.RoadNetworkLayout
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.RoadSurfaceQuad
import com.traffic.escape.compat.ui.RoadSurfaceGeometry
import com.traffic.escape.compat.ui.roadCrossingGeometry
import com.traffic.escape.compat.ui.EAST_CROSSWALK_EXTENSION_SCREEN_RATIO
import com.traffic.escape.compat.ui.SIDE_EXIT_OPENING_WIDTH_CELL_RATIO
import com.traffic.escape.compat.ui.SIDE_CROSSWALK_STRIPE_COUNT
import com.traffic.escape.compat.ui.SIDE_CROSSWALK_STRIPE_SPAN_RATIO
import com.traffic.escape.compat.ui.WEST_CROSSWALK_EXTENSION_SCREEN_RATIO
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.DriveCollision
import com.traffic.escape.compat.ui.DrivePose
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PedestrianAndTrafficTest {
    @Test
    fun `shared driveway curb flares gently into the perimeter road`() {
        val surface = RoadSurfaceGeometry.connectorSurface(
            RoadCenterlinePoint(10f, 20f),
            RoadCenterlinePoint(10f, 40f),
            startWidth = 8f,
            endWidth = 12f
        )

        assertEquals(8f, kotlin.math.hypot(
            surface.first.x - surface.fourth.x,
            surface.first.y - surface.fourth.y
        ), 0.01f)
        assertEquals(12f, kotlin.math.hypot(
            surface.second.x - surface.third.x,
            surface.second.y - surface.third.y
        ), 0.01f)
    }

    @Test
    fun `pedestrian assets and animation support every manifest direction`() {
        assertEquals(8, PedestrianAssetCatalog.characterIds.size)
        assertEquals(8, PedestrianAssetCatalog.assetPaths.size)
        assertEquals(listOf(0, 1, 2, 3), PedestrianDirection.entries.map { it.rowIndex })

        val animator = PedestrianAnimator()
        PedestrianDirection.entries.forEach { direction ->
            animator.face(direction)
            assertEquals(direction, animator.direction)
            assertEquals(0, animator.frameIndex)
            animator.advance(0.06f)
            assertEquals(0, animator.frameIndex)
            animator.advance(0.06f)
            assertEquals(1, animator.frameIndex)
            animator.advance(PedestrianAssetCatalog.FRAME_DURATION_SECONDS * 3f)
            assertEquals(0, animator.frameIndex)
        }
    }

    @Test
    fun `walkers reverse deterministically cycle characters and respect pause`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 10f,
            endX = 100f,
            endY = 10f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        val system = PedestrianSystem(listOf(walker))

        system.setPaused(true)
        system.update(1f)
        assertEquals(0f, walker.x)
        assertEquals(PedestrianDirection.RIGHT, walker.animationDirection)

        system.setPaused(false)
        system.update(10f)
        assertEquals(100f, walker.x)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)
        assertEquals(1, walker.characterIndex)

        system.update(80f)
        assertEquals(1, walker.characterIndex)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)

        val verticalWalker = PedestrianWalker(
            route = route.copy(startX = 20f, startY = 0f, endX = 20f, endY = 100f),
            initialCharacterIndex = 0,
            speed = 10f
        )
        assertEquals(PedestrianDirection.UP, verticalWalker.animationDirection)
        verticalWalker.update(10f)
        assertEquals(PedestrianDirection.DOWN, verticalWalker.animationDirection)
    }

    @Test
    fun `pedestrian gait follows distance travelled and stops when blocked`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 10f,
            endX = 100f,
            endY = 10f,
            spriteWidth = 20f,
            spriteHeight = 20f
        )
        val slowWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        val fastWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 20f)

        slowWalker.update(0.5f)
        fastWalker.update(0.25f)

        assertEquals(5f, slowWalker.x, 0.001f)
        assertEquals(5f, fastWalker.x, 0.001f)
        assertEquals(slowWalker.frameIndex, fastWalker.frameIndex)
        assertTrue(slowWalker.frameIndex > 0)

        val blockedWalker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        blockedWalker.update(1f) { _, _ -> true }
        assertEquals(0f, blockedWalker.x, 0.001f)
        assertEquals(0, blockedWalker.frameIndex)
    }

    @Test
    fun `looping pedestrians turn with their connected footpath`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 0f,
            endX = 0f,
            endY = 0f,
            spriteWidth = 8f,
            spriteHeight = 12f,
            waypoints = listOf(0f to 0f, 10f to 0f, 10f to 10f, 0f to 10f, 0f to 0f),
            loops = true
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 9f)

        walker.update(0.2f)
        assertEquals(10f, walker.x, 0.001f)
        assertEquals(1f, walker.y, 0.001f)
        assertEquals(PedestrianDirection.UP, walker.animationDirection)

        walker.update(1f)
        assertEquals(9f, walker.x, 0.001f)
        assertEquals(10f, walker.y, 0.001f)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)
    }

    @Test
    fun `north sidewalk patrol walks right then returns left without stopping`() {
        val board = BoardSize(12, 12)
        val exits = listOf(Exit(ExitSide.TOP, 1), Exit(ExitSide.TOP, 10))
        val level = LevelDefinition(
            id = "north-patrol-test",
            title = "North Patrol Test",
            board = board,
            exits = exits,
            targetVehicleId = "left",
            vehicles = listOf(
                Vehicle("left", Orientation.VERTICAL, 2, 1, 1, ExitSide.TOP),
                Vehicle("right", Orientation.VERTICAL, 2, 1, 10, ExitSide.TOP)
            )
        )
        val layout = GameLayout.create(400f, 800f, board)
        val route = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            emptyList()
        ).single { it.crossingExits == exits.toSet() }
        val firstLeg = route.points[0] to route.points[1]
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f)
        val startX = walker.x

        assertTrue(firstLeg.second.first > firstLeg.first.first)
        assertEquals(firstLeg.first.second, firstLeg.second.second, 0.001f)
        assertEquals(PedestrianDirection.RIGHT, walker.animationDirection)
        assertTrue(route.points.zipWithNext().any { (start, end) ->
            end.first < start.first && abs(end.second - start.second) < 0.001f
        })

        walker.update(route.length / 20f + 0.1f)

        assertTrue(walker.x > startX)
        assertEquals(PedestrianDirection.LEFT, walker.animationDirection)
    }

    @Test
    fun `pedestrian routes stay in the green lane between parking and road`() {
        val screenSizes = listOf(320f to 720f, 400f to 800f, 720f to 1600f)
        for ((width, height) in screenSizes) {
            for (board in listOf(BoardSize(6, 6), BoardSize(8, 12), BoardSize(12, 8), BoardSize(12, 12))) {
                for (side in ExitSide.entries) {
                    val layout = GameLayout.create(width, height, board)
                    val level = levelFor(board, side)
                    val projection = WorldProjection.fit(
                        WorldProjection.sceneBounds(layout),
                        WorldProjection.safeViewport(width, height)
                    )
                    val decorations = CityDecorationLayout.create(level, layout, projection)
                    val routes = PedestrianLayout.create(
                        level,
                        layout,
                        GameUiLayout.create(layout, 1f),
                        decorations,
                        projection
                    )
                    val markings = PedestrianLayout.crossingMarkings(level, layout)
                    assertEquals(1, markings.size)
                    assertEquals(side, markings.single().exit.side)
                    if (routes.isEmpty()) continue
                    assertEquals(1, routes.size)
                    assertEquals(setOf(markings.single().exit), routes.single().crossingExits)
                    val boardBounds = DecorationBounds(
                        layout.boardLeft,
                        layout.boardBottom,
                        layout.boardRight,
                        layout.boardTop
                    )
                    val roadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)

                    routes.forEach { route ->
                        assertEquals(minOf(layout.cellSize * 0.7f, 64f), route.spriteHeight, 0.001f)
                        assertEquals(
                            route.spriteHeight * PedestrianAssetCatalog.FRAME_WIDTH /
                                PedestrianAssetCatalog.FRAME_HEIGHT,
                            route.spriteWidth,
                            0.001f
                        )
                        assertTrue(route.length > 0f)
                        assertTrue(route.points.size >= 2)
                        assertEquals(route.startX to route.startY, route.points.first())
                        assertEquals(route.endX to route.endY, route.points.last())
                        assertTrue(route.points.zipWithNext().all { (start, end) ->
                            kotlin.math.abs(start.first - end.first) < 0.01f ||
                                kotlin.math.abs(start.second - end.second) < 0.01f
                        })
                        val segmentBounds = route.points.zipWithNext().map { (start, end) ->
                            segmentBounds(start, end, route.spriteWidth, route.spriteHeight)
                        }
                        assertTrue(segmentBounds.all { !it.intersects(boardBounds) })
                        assertTrue(
                            segmentBounds.none { bounds -> roadBounds.any(bounds::intersects) },
                            "Pedestrian route $route enters the perimeter road for ${width}x$height, board=$board, exit=$side."
                        )
                        assertTrue(
                            decorations.filterNot(CityDecorationPlacement::isBackground)
                                .none { placement -> segmentBounds.any { it.intersects(placement.bounds) } }
                        )
                        segmentBounds.forEach { bounds ->
                            val projectedBounds = projection.project(bounds)
                            assertTrue(projectedBounds.left >= 0f && projectedBounds.bottom >= 0f)
                            assertTrue(projectedBounds.right <= width && projectedBounds.top <= height)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `pedestrian layout returns no walkers when every crossing is obstructed`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(12, 8))
        val level = levelFor(BoardSize(12, 8), ExitSide.RIGHT)
        val fullScreenBlocker = CityDecorationPlacement(
            path = "city/furniture/benches/bench-wooden.png",
            anchorX = layout.screenWidth / 2f,
            anchorY = layout.screenHeight / 2f,
            width = layout.screenWidth * 2f,
            height = layout.screenHeight * 2f,
            anchorRatioX = 0.5f,
            anchorRatioY = 0.5f
        )

        val routes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            listOf(fullScreenBlocker)
        )

        assertTrue(routes.isEmpty())
        assertEquals(0, PedestrianSystem(emptyList()).size)
    }

    @Test
    fun `pedestrian routes are deterministic and include every opening on the live board`() {
        val layout = GameLayout.create(400f, 800f, BoardSize(8, 12))
        val level = levelFor(BoardSize(8, 12), ExitSide.RIGHT)
        val decorations = CityDecorationLayout.create(level, layout)
        val ui = GameUiLayout.create(layout, 1f)

        val routes = PedestrianLayout.create(level, layout, ui, decorations)

        assertEquals(level.parkingAccesses.distinct().size, routes.size)
        assertEquals(routes, PedestrianLayout.create(level, layout, ui, decorations))
    }

    @Test
    fun `pedestrians yield only when their crossing occupies a moving vehicle`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 50f)
        val system = PedestrianSystem(listOf(walker))
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)

        val nearPose = DrivePose(50f, 50f, 0f)
        assertTrue(system.blocksVehicle(nearPose, vehicle, 30f))
        assertEquals(0, system.warningWalkerIndex(nearPose, vehicle, 30f))
        val approachingPose = DrivePose(50f, 90f, 0f)
        assertTrue(!system.blocksVehicle(approachingPose, vehicle, 30f))
        assertEquals(0, system.warningWalkerIndex(approachingPose, vehicle, 30f))
        assertTrue(!system.blocksVehicle(DrivePose(50f, 100f, 0f), vehicle, 30f))
        assertEquals(null, system.warningWalkerIndex(DrivePose(50f, 100f, 0f), vehicle, 30f))
    }

    @Test
    fun `pedestrian occupancy is scoped to its zebra crossing and clears after walking through`() {
        val exit = Exit(ExitSide.RIGHT, 4)
        val crossing = PedestrianCrossingMarking(
            exit = exit,
            centerX = 50f,
            centerY = 50f,
            tangentX = 1f,
            tangentY = 0f,
            roadWidth = 20f
        )
        val route = PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 10f,
            spriteHeight = 10f,
            crossingExits = setOf(exit)
        )
        val system = PedestrianSystem(
            listOf(PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 50f))
        )

        assertTrue(system.isCrossingOccupied(crossing))
        system.update(2f)
        assertTrue(!system.isCrossingOccupied(crossing))
    }

    @Test
    fun `pedestrians approach yield resume and finish a zebra crossing`() {
        val exit = Exit(ExitSide.RIGHT, 4)
        val crossing = PedestrianCrossingMarking(
            exit = exit,
            centerX = 100f,
            centerY = 50f,
            tangentX = 1f,
            tangentY = 0f,
            roadWidth = 20f,
            stripeScale = 20f
        )
        val route = PedestrianRoute(
            startX = 100f,
            startY = 0f,
            endX = 100f,
            endY = 200f,
            spriteWidth = 12f,
            spriteHeight = 16f,
            crossingExits = setOf(exit)
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 100f, initialDistance = 20f)
        val system = PedestrianSystem(listOf(walker), listOf(crossing))
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        val obstacle = PedestrianVehicleObstacle(DrivePose(100f, 50f, -90f), vehicle, 30f)

        system.update(0.1f)
        assertEquals(PedestrianMovementState.APPROACHING_CROSSING, walker.movementState)

        system.update(0.5f, listOf(obstacle))
        assertEquals(PedestrianMovementState.WAITING_FOR_VEHICLE, walker.movementState)
        assertTrue(walker.y < crossing.centerY)

        system.update(0.1f)
        assertEquals(PedestrianMovementState.RESUMING_WALK, walker.movementState)
        assertTrue(system.isCrossingOccupied(crossing))
        system.update(0.1f)
        assertEquals(PedestrianMovementState.CROSSING, walker.movementState)
        system.update(0.5f)
        assertTrue(!system.isCrossingOccupied(crossing))
        system.update(0.5f)
        assertEquals(PedestrianMovementState.WALKING, walker.movementState)
    }

    @Test
    fun `all production levels connect each exit crossing to a looping pedestrian corridor`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
        assertEquals(130, levels.size)

        levels.forEach { level ->
            val layout = GameLayout.create(720f, 1600f, level.board)
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
            )
            val decorations = CityDecorationLayout.create(level, layout, projection)
            val ui = GameUiLayout.create(layout, 1f)
            val crossings = PedestrianLayout.crossingMarkings(level, layout, projection)
            val routes = PedestrianLayout.create(level, layout, ui, decorations, projection)
            val routedExits = routes.flatMap { it.crossingExits }.toSet()

            assertEquals(level.exits.distinct().toSet(), crossings.map { it.exit }.toSet(), level.id)
            assertEquals(level.exits.distinct().toSet(), routedExits, level.id)
            routes.forEach { route ->
                assertTrue(route.loops, "${level.id} has a non-looping pedestrian route.")
                assertTrue(!route.bounds.intersects(
                    DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
                ), "${level.id} pedestrian route enters the parking slots.")
                val walker = PedestrianWalker(route, 0, speed = 20f)
                val system = PedestrianSystem(listOf(walker), crossings)
                val start = walker.x to walker.y
                system.update(route.length / 20f)
                assertEquals(start.first, walker.x, 0.01f, level.id)
                assertEquals(start.second, walker.y, 0.01f, level.id)
                assertTrue(walker.movementState != PedestrianMovementState.WAITING_FOR_VEHICLE, level.id)

                val visitedCrossings = mutableSetOf<Exit>()
                val clearedCrossings = mutableSetOf<Exit>()
                repeat(600) {
                    system.update(route.length / (20f * 300f))
                    route.crossingExits.forEach { exit ->
                        val crossing = crossings.single { it.exit == exit }
                        if (system.isCrossingOccupied(crossing)) {
                            visitedCrossings += exit
                        } else if (exit in visitedCrossings) {
                            clearedCrossings += exit
                        }
                    }
                }
                assertEquals(route.crossingExits, visitedCrossings, "${level.id} walker missed a crossing.")
                assertEquals(route.crossingExits, clearedCrossings, "${level.id} walker did not clear a crossing.")
            }
        }
    }

    @Test
    fun `pedestrian in the parallel sidewalk lane does not block a vehicle`() {
        val cellSize = 100f
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        val vehiclePose = DrivePose(50f, 140f, -90f)
        val walker = PedestrianWalker(
            route = com.traffic.escape.compat.ui.PedestrianRoute(
                startX = 0f,
                startY = 51f,
                endX = 100f,
                endY = 51f,
                spriteWidth = 52f,
                spriteHeight = 78f
            ),
            initialCharacterIndex = 0,
            speed = 10f,
            initialDistance = 50f
        )

        assertTrue(!PedestrianSystem(listOf(walker)).blocksVehicle(vehiclePose, vehicle, cellSize))
    }

    @Test
    fun `pedestrian stops before an active vehicle and resumes after it clears`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 200f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val walker = PedestrianWalker(route, initialCharacterIndex = 0, speed = 100f, initialDistance = 50f)
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)
        val obstacle = PedestrianVehicleObstacle(DrivePose(100f, 50f, -90f), vehicle, 30f)
        val system = PedestrianSystem(listOf(walker))

        system.update(0.5f, listOf(obstacle))

        assertTrue(walker.x < 69f, "walker x=${walker.x}")
        assertTrue(
            !DriveCollision.overlapsRectangle(
                obstacle.pose,
                vehicle,
                obstacle.cellSize,
                walker.x - route.spriteWidth / 2f,
                walker.y - route.spriteHeight / 2f,
                walker.x + route.spriteWidth / 2f,
                walker.y + route.spriteHeight / 2f
            )
        )

        system.update(1f)
        assertTrue(walker.x > 67f)
    }

    @Test
    fun `nearby warning identifies the closest pedestrian`() {
        val route = com.traffic.escape.compat.ui.PedestrianRoute(
            startX = 0f,
            startY = 50f,
            endX = 100f,
            endY = 50f,
            spriteWidth = 12f,
            spriteHeight = 16f
        )
        val system = PedestrianSystem(
            listOf(
                PedestrianWalker(route, initialCharacterIndex = 0, speed = 10f, initialDistance = 44f),
                PedestrianWalker(route, initialCharacterIndex = 1, speed = 10f, initialDistance = 52f)
            )
        )
        val vehicle = Vehicle("car", Orientation.HORIZONTAL, 2, 0, 0)

        assertEquals(1, system.warningWalkerIndex(DrivePose(50f, 50f, 0f), vehicle, 30f))
    }

    @Test
    fun `east and west crossings match the widened exit opening without a road end flare`() {
        val board = BoardSize(8, 8)
        val exits = listOf(Exit(ExitSide.LEFT, 3), Exit(ExitSide.RIGHT, 4))
        val vehicles = listOf(
            Vehicle("west", Orientation.HORIZONTAL, 2, 3, 0, ExitSide.LEFT),
            Vehicle("east", Orientation.HORIZONTAL, 2, 4, 6, ExitSide.RIGHT)
        )
        val level = LevelDefinition(
            id = "east-west-crossing-connection-test",
            title = "East/West Crossing Connection Test",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 5
        )
        val layout = GameLayout.create(720f, 1600f, board)
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val roadInnerDistance = RoadEnvironmentLayout.roadCenterlineOffset(layout) -
            metrics.roadWidth / 2f - metrics.curbWidth

        PedestrianLayout.crossingMarkings(level, layout).forEach { crossing ->
            val extension = layout.screenWidth * if (crossing.exit.side == ExitSide.LEFT) {
                WEST_CROSSWALK_EXTENSION_SCREEN_RATIO
            } else {
                EAST_CROSSWALK_EXTENSION_SCREEN_RATIO
            }
            val originalBounds = RoadSurfaceGeometry.crossingBounds(crossing)
            val extended = RoadSurfaceGeometry.extendCrossingTowardRoad(crossing, extension)
            val extendedBounds = RoadSurfaceGeometry.crossingBounds(extended)
            val boardFacingBefore = if (crossing.exit.side == ExitSide.LEFT) {
                originalBounds.right
            } else {
                originalBounds.left
            }
            val boardFacingAfter = if (crossing.exit.side == ExitSide.LEFT) {
                extendedBounds.right
            } else {
                extendedBounds.left
            }
            val roadFacingEdge = if (crossing.exit.side == ExitSide.LEFT) {
                extendedBounds.left
            } else {
                extendedBounds.right
            }
            assertEquals(boardFacingBefore, boardFacingAfter, 0.01f)
            assertTrue(
                if (crossing.exit.side == ExitSide.LEFT) {
                    originalBounds.left - roadFacingEdge >= extension * 0.95f
                } else {
                    roadFacingEdge - originalBounds.right >= extension * 0.95f
                }
            )

            val surface = RoadSurfaceGeometry.crossingSurfaceToRoadEdge(extended, layout)
            assertEquals(
                crossing.centerY,
                (surface.first.y + surface.fourth.y) / 2f,
                0.01f
            )
            val surfaceRoadEdge = if (crossing.exit.side == ExitSide.LEFT) {
                minOf(surface.first.x, surface.second.x, surface.third.x, surface.fourth.x)
            } else {
                maxOf(surface.first.x, surface.second.x, surface.third.x, surface.fourth.x)
            }
            val layoutRoadEdge = if (crossing.exit.side == ExitSide.LEFT) {
                layout.boardLeft - roadInnerDistance
            } else {
                layout.boardRight + roadInnerDistance
            }
            assertEquals(
                if (crossing.exit.side == ExitSide.LEFT) {
                    minOf(roadFacingEdge, layoutRoadEdge)
                } else {
                    maxOf(roadFacingEdge, layoutRoadEdge)
                },
                surfaceRoadEdge,
                0.01f
            )
            val roadStartWidth = kotlin.math.hypot(
                    surface.first.x - surface.fourth.x,
                    surface.first.y - surface.fourth.y
            )
            val roadEndWidth = kotlin.math.hypot(
                    surface.second.x - surface.third.x,
                    surface.second.y - surface.third.y
            )
            val expectedConnectorWidth =
                layout.cellSize * SIDE_EXIT_OPENING_WIDTH_CELL_RATIO
            assertEquals(expectedConnectorWidth, roadStartWidth, 0.01f)
            assertEquals(expectedConnectorWidth, roadEndWidth, 0.01f)
        }
    }

    @Test
    fun `crossing markings and walkers cover every parking opening`() {
        val board = BoardSize(8, 8)
        val exits = listOf(
            Exit(ExitSide.LEFT, 3),
            Exit(ExitSide.LEFT, 1),
            Exit(ExitSide.RIGHT, 4),
            Exit(ExitSide.RIGHT, 6),
            Exit(ExitSide.TOP, 2),
            Exit(ExitSide.TOP, 5),
            Exit(ExitSide.BOTTOM, 5),
            Exit(ExitSide.BOTTOM, 1)
        )
        val vehicles = listOf(
            Vehicle("west", Orientation.HORIZONTAL, 2, 3, 0, ExitSide.LEFT),
            Vehicle("east", Orientation.HORIZONTAL, 2, 4, 6, ExitSide.RIGHT),
            Vehicle("north", Orientation.VERTICAL, 2, 0, 2, ExitSide.TOP),
            Vehicle("south", Orientation.VERTICAL, 2, 6, 5, ExitSide.BOTTOM)
        )
        val level = LevelDefinition(
            id = "four-side-pedestrian-test",
            title = "Four-Side Pedestrian Test",
            board = board,
            exits = exits,
            targetVehicleId = vehicles.first().id,
            vehicles = vehicles,
            schemaVersion = 5
        )
        val layout = GameLayout.create(400f, 800f, board)
        val markings = PedestrianLayout.crossingMarkings(level, layout)
        val roadGeometry = roadCrossingGeometry(level, layout)
        assertEquals(markings.size, roadGeometry.surfaces.size)
        var stripeOffset = 0
        val sideStripeGaps = mutableMapOf<ExitSide, MutableList<Float>>()
        markings.forEachIndexed { index, crossing ->
            val baseStripes = RoadSurfaceGeometry.crossingStripes(crossing)
            val surface = roadGeometry.surfaces[index]
            val expectedStripeCount = when (crossing.exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> SIDE_CROSSWALK_STRIPE_COUNT
                ExitSide.TOP, ExitSide.BOTTOM -> RoadSurfaceGeometry.CROSSWALK_STRIPE_COUNT
            }
            val expectedSpanScale = when (crossing.exit.side) {
                ExitSide.LEFT, ExitSide.RIGHT -> SIDE_CROSSWALK_STRIPE_SPAN_RATIO
                ExitSide.TOP, ExitSide.BOTTOM -> 1f
            }
            val alignedStripeCount = RoadSurfaceGeometry.crossingStripesToSurfaceEdge(
                crossing,
                surface,
                expectedStripeCount,
                expectedSpanScale
            ).size
            val alignedStripes = roadGeometry.stripes.subList(
                stripeOffset,
                stripeOffset + alignedStripeCount
            )
            stripeOffset += alignedStripeCount
            val alongTangent: (RoadSurfaceQuad) -> List<Float> = { stripe ->
                listOf(stripe.first, stripe.second, stripe.third, stripe.fourth).map {
                    it.x * crossing.tangentX + it.y * crossing.tangentY
                }
            }
            val stripeCenters = alignedStripes.map { stripe ->
                alongTangent(stripe).average().toFloat()
            }
            val stripeGaps = stripeCenters.zipWithNext { first, second -> second - first }
            if (crossing.exit.side == ExitSide.LEFT || crossing.exit.side == ExitSide.RIGHT) {
                sideStripeGaps.getOrPut(crossing.exit.side) { mutableListOf() }
                    .add(stripeGaps.average().toFloat())
            }
            val baseExtents = baseStripes.flatMap(alongTangent)
            val alignedExtents = alignedStripes.flatMap(alongTangent)
            val baseRoadwardEdge = checkNotNull(baseExtents.maxOrNull())
            val baseBoardwardEdge = checkNotNull(baseExtents.minOrNull())
            val alignedBoardwardEdge = checkNotNull(alignedExtents.minOrNull())
            val surfaceRoadwardEdge =
                ((surface.second.x + surface.third.x) / 2f) * crossing.tangentX +
                    ((surface.second.y + surface.third.y) / 2f) * crossing.tangentY
            val baseStripeThickness = kotlin.math.hypot(
                baseStripes.first().second.x - baseStripes.first().first.x,
                baseStripes.first().second.y - baseStripes.first().first.y
            )
            val stripeHalfLength = baseStripeThickness / 2f
            alignedStripes.forEach { stripe ->
                assertEquals(
                    baseStripeThickness,
                    kotlin.math.hypot(
                        stripe.second.x - stripe.first.x,
                        stripe.second.y - stripe.first.y
                    ),
                    0.001f,
                    "Stripe thickness must match its crossing-specific scale."
                )
            }
            assertTrue(
                stripeGaps.maxOrNull()!! - stripeGaps.minOrNull()!! <= 0.001f,
                "Stripe gaps must remain uniform within each crossing."
            )
            assertEquals(expectedStripeCount, alignedStripes.size)
            val alignedRoadwardEdge = checkNotNull(alignedExtents.maxOrNull())
            assertTrue(
                alignedBoardwardEdge >= baseBoardwardEdge - 0.001f,
                "The zebra bars must not extend onto the parking board."
            )
            assertTrue(
                alignedRoadwardEdge <= surfaceRoadwardEdge + 0.001f,
                "The zebra bars must not extend onto the perimeter road."
            )
            val alignedSpan = stripeGaps.average().toFloat() * (expectedStripeCount - 1)
            val alignedCenter = (baseBoardwardEdge + surfaceRoadwardEdge) / 2f
            assertEquals(
                alignedCenter - alignedSpan / 2f - stripeHalfLength,
                alignedBoardwardEdge,
                0.001f
            )
            assertEquals(
                alignedCenter + alignedSpan / 2f + stripeHalfLength,
                alignedRoadwardEdge,
                0.001f
            )
            if (crossing.exit.side == ExitSide.LEFT || crossing.exit.side == ExitSide.RIGHT) {
                assertTrue(alignedBoardwardEdge > baseBoardwardEdge)
                assertTrue(alignedRoadwardEdge < surfaceRoadwardEdge)
            } else {
                assertEquals(baseBoardwardEdge, alignedBoardwardEdge, 0.001f)
                assertEquals(surfaceRoadwardEdge, alignedRoadwardEdge, 0.01f)
            }
            assertTrue(surfaceRoadwardEdge > baseRoadwardEdge)
        }
        assertEquals(
            sideStripeGaps.getValue(ExitSide.LEFT).average(),
            sideStripeGaps.getValue(ExitSide.RIGHT).average(),
            0.001,
            "East and West crossings must use consistent stripe spacing: $sideStripeGaps"
        )
        assertEquals(stripeOffset, roadGeometry.stripes.size)
        val routes = PedestrianLayout.create(
            level,
            layout,
            GameUiLayout.create(layout, 1f),
            emptyList()
        )

        assertEquals(ExitSide.entries.toSet(), markings.map { it.exit.side }.toSet())
        assertEquals(exits.size, markings.size)
        assertEquals(exits.toSet(), markings.map { it.exit }.toSet())
        val metrics = RoadEnvironmentLayout.roadMetrics(layout)
        val roadSurfaceHalfWidth = metrics.roadWidth / 2f + metrics.curbWidth
        val greenLaneDepth = RoadEnvironmentLayout.roadCenterlineOffset(layout) - roadSurfaceHalfWidth
        val centerDistance = greenLaneDepth / 2f
        val crossingWidth = roadSurfaceHalfWidth * 2f
        val boardBounds = DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
        markings.forEach { crossing ->
            when (crossing.exit.side) {
                ExitSide.LEFT -> {
                    assertEquals(-1f, crossing.tangentX)
                    assertEquals(0f, crossing.tangentY)
                }
                ExitSide.RIGHT -> {
                    assertEquals(1f, crossing.tangentX)
                    assertEquals(0f, crossing.tangentY)
                }
                ExitSide.TOP -> {
                    assertEquals(0f, crossing.tangentX)
                    assertEquals(1f, crossing.tangentY)
                }
                ExitSide.BOTTOM -> {
                    assertEquals(0f, crossing.tangentX)
                    assertEquals(-1f, crossing.tangentY)
                }
            }
            assertEquals(crossingWidth, crossing.roadWidth, 0.01f)
            assertEquals(greenLaneDepth, crossing.stripeScale, 0.01f)
            val expectedCenter = when (crossing.exit.side) {
                ExitSide.LEFT -> layout.boardLeft - centerDistance to
                    layout.boardTop - (crossing.exit.position + 0.5f) * layout.cellSize
                ExitSide.RIGHT -> layout.boardRight + centerDistance to
                    layout.boardTop - (crossing.exit.position + 0.5f) * layout.cellSize
                ExitSide.TOP -> layout.boardLeft + (crossing.exit.position + 0.5f) * layout.cellSize to
                    layout.boardTop + centerDistance
                ExitSide.BOTTOM -> layout.boardLeft + (crossing.exit.position + 0.5f) * layout.cellSize to
                    layout.boardBottom - centerDistance
            }
            assertEquals(expectedCenter.first, crossing.centerX, 0.01f)
            assertEquals(expectedCenter.second, crossing.centerY, 0.01f)
            val zebraBounds = RoadSurfaceGeometry.crossingBounds(crossing)
            assertTrue(crossing.centerX in zebraBounds.left..zebraBounds.right)
            assertTrue(crossing.centerY in zebraBounds.bottom..zebraBounds.top)
            if (crossing.exit.side == ExitSide.LEFT || crossing.exit.side == ExitSide.RIGHT) {
                val surface = RoadSurfaceGeometry.crossingSurfaceToRoadEdge(crossing, layout)
                val surfaceRoadEdge = when (crossing.exit.side) {
                    ExitSide.LEFT -> minOf(
                        surface.first.x,
                        surface.second.x,
                        surface.third.x,
                        surface.fourth.x
                    )
                    ExitSide.RIGHT -> maxOf(
                        surface.first.x,
                        surface.second.x,
                        surface.third.x,
                        surface.fourth.x
                    )
                    else -> error("Only East/West crossings are checked here.")
                }
                val expectedRoadEdge = when (crossing.exit.side) {
                    ExitSide.LEFT -> layout.boardLeft - greenLaneDepth
                    ExitSide.RIGHT -> layout.boardRight + greenLaneDepth
                    else -> error("Only East/West crossings are checked here.")
                }
                assertEquals(expectedRoadEdge, surfaceRoadEdge, 0.01f)
            }
            val halfExtent = RoadSurfaceGeometry.crossingHalfExtent(
                crossing.roadWidth,
                crossing.stripeScale
            )
            val distanceFromBoard = when (crossing.exit.side) {
                ExitSide.LEFT -> layout.boardLeft - crossing.centerX
                ExitSide.RIGHT -> crossing.centerX - layout.boardRight
                ExitSide.TOP -> crossing.centerY - layout.boardTop
                ExitSide.BOTTOM -> layout.boardBottom - crossing.centerY
            }
            assertTrue(distanceFromBoard - halfExtent in -0.01f..greenLaneDepth * 0.02f)
            assertTrue(
                greenLaneDepth - (distanceFromBoard + halfExtent) <= greenLaneDepth * 0.02f
            )
            assertTrue(
                !zebraBounds.intersects(boardBounds),
                "The ${crossing.exit.side} crossing must meet the parking opening without entering the grid."
            )
            assertTrue(
                RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout).none(zebraBounds::intersects),
                "The ${crossing.exit.side} crossing must meet the road edge without crossing into the lane."
            )
        }
        assertEquals(ExitSide.entries.size, routes.size)
        assertEquals(exits.toSet(), routes.flatMap { it.crossingExits }.toSet())
        routes.forEach { route ->
            val side = route.crossingExits.map { it.side }.distinct().single()
            assertEquals(exits.filter { it.side == side }.toSet(), route.crossingExits)
            assertTrue(route.loops)
            assertEquals(route.points.first(), route.points.last())
            assertTrue(route.points.zipWithNext().all { (start, end) ->
                kotlin.math.abs(start.first - end.first) < 0.01f ||
                    kotlin.math.abs(start.second - end.second) < 0.01f
            })
            assertTrue(!route.bounds.intersects(boardBounds), "Pedestrian entered the parking board: $route")
            route.crossingExits.forEach { exit ->
                val crossing = markings.single { it.exit == exit }
                val crossingSegment = route.points.zipWithNext().firstOrNull { (start, end) ->
                    if (side == ExitSide.LEFT || side == ExitSide.RIGHT) {
                        kotlin.math.abs(start.first - crossing.centerX) < 0.01f &&
                            kotlin.math.abs(end.first - crossing.centerX) < 0.01f &&
                            crossing.centerY in minOf(start.second, end.second)..maxOf(start.second, end.second)
                    } else {
                        kotlin.math.abs(start.second - crossing.centerY) < 0.01f &&
                            kotlin.math.abs(end.second - crossing.centerY) < 0.01f &&
                            crossing.centerX in minOf(start.first, end.first)..maxOf(start.first, end.first)
                    }
                }
                assertTrue(crossingSegment != null, "Walker route misses zebra crossing $exit.")
                assertTrue(
                    crossing.overlapsWalker(
                        crossing.centerX,
                        crossing.centerY,
                        route.spriteWidth,
                        route.spriteHeight
                    ),
                    "Walker route must occupy the zebra crossing for $exit."
                )
            }
        }

        val projection = WorldProjection.fit(
            WorldProjection.sceneBounds(layout),
            WorldProjection.safeViewport(layout.screenWidth, layout.screenHeight)
        )
        markings.forEach { crossing ->
            val stripes = RoadSurfaceGeometry.crossingStripes(crossing)
            assertEquals(5, stripes.size)
            stripes.forEach { stripe ->
                val alongX = stripe.second.x - stripe.first.x
                val alongY = stripe.second.y - stripe.first.y
                val acrossX = stripe.fourth.x - stripe.first.x
                val acrossY = stripe.fourth.y - stripe.first.y
                assertEquals(
                    0f,
                    alongX * acrossX + alongY * acrossY,
                    0.001f,
                    "Crosswalk bars must remain perpendicular to the road tangent."
                )
                assertEquals(
                    crossing.roadWidth,
                    kotlin.math.hypot(acrossX, acrossY),
                    0.001f,
                    "Crosswalk bars must span the full road width."
                )
            }
            val centerStripe = stripes[stripes.lastIndex / 2]
            val projectedStripeCenter = projection.project(
                (centerStripe.first.x + centerStripe.second.x +
                    centerStripe.third.x + centerStripe.fourth.x) / 4f,
                (centerStripe.first.y + centerStripe.second.y +
                    centerStripe.third.y + centerStripe.fourth.y) / 4f
            )
            val projectedCrossingCenter = projection.project(crossing.centerX, crossing.centerY)
            assertEquals(projectedCrossingCenter.x, projectedStripeCenter.x, 0.001f)
            assertEquals(projectedCrossingCenter.y, projectedStripeCenter.y, 0.001f)
        }
    }

    @Test
    fun `background alignment extends top and footer crossings only toward the road`() {
        val board = BoardSize(12, 8)
        val layout = GameLayout.create(720f, 1600f, board)
        val top = PedestrianLayout.crossingMarkings(levelFor(board, ExitSide.TOP), layout).single()
        val bottom = PedestrianLayout.crossingMarkings(levelFor(board, ExitSide.BOTTOM), layout).single()
        val topExtension = layout.screenHeight * 0.004f
        val bottomExtension = layout.screenHeight * 0.009f
        val topBefore = RoadSurfaceGeometry.crossingBounds(top)
        val topAfter = RoadSurfaceGeometry.crossingBounds(
            RoadSurfaceGeometry.extendCrossingTowardRoad(top, topExtension)
        )
        val bottomBefore = RoadSurfaceGeometry.crossingBounds(bottom)
        val bottomAfter = RoadSurfaceGeometry.crossingBounds(
            RoadSurfaceGeometry.extendCrossingTowardRoad(bottom, bottomExtension)
        )

        assertTrue(topAfter.top - topBefore.top >= topExtension * 0.97f)
        assertEquals(topBefore.bottom, topAfter.bottom, 0.001f)
        assertTrue(bottomBefore.bottom - bottomAfter.bottom >= bottomExtension * 0.97f)
        assertEquals(bottomBefore.top, bottomAfter.top, 0.001f)
    }

    private fun levelFor(board: BoardSize, side: ExitSide): LevelDefinition {
        val position = board.rows / 2
        val orientation = when (side) {
            ExitSide.LEFT, ExitSide.RIGHT -> Orientation.HORIZONTAL
            ExitSide.TOP, ExitSide.BOTTOM -> Orientation.VERTICAL
        }
        val target = when (orientation) {
            Orientation.HORIZONTAL -> Vehicle("target", orientation, 2, position, 1, side)
            Orientation.VERTICAL -> Vehicle("target", orientation, 2, 1, position, side)
        }
        return LevelDefinition(
            id = "pedestrian-layout-test",
            title = "Pedestrian Layout Test",
            board = board,
            exits = listOf(Exit(side, position)),
            targetVehicleId = target.id,
            vehicles = listOf(target)
        )
    }

    private fun segmentBounds(
        start: Pair<Float, Float>,
        end: Pair<Float, Float>,
        width: Float,
        height: Float
    ) = DecorationBounds(
        minOf(start.first, end.first) - width / 2f,
        minOf(start.second, end.second) - height / 2f,
        maxOf(start.first, end.first) + width / 2f,
        maxOf(start.second, end.second) + height / 2f
    )

}
