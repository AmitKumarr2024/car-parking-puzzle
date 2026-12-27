package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.DecorationBounds
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.HeavenRiverPath
import com.traffic.escape.compat.ui.HeavenRiverLayout
import com.traffic.escape.compat.ui.RiverFlowGeometry
import com.traffic.escape.compat.ui.RoadEnvironmentLayout
import com.traffic.escape.compat.ui.WorldProjection
import com.traffic.escape.compat.ui.WorldPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeavenRiverLayoutTest {
    @Test
    fun `flow samples follow the artwork curve instead of the generated layout path`() {
        val river = HeavenRiverPath(
            listOf(
                WorldPoint(0f, 0f),
                WorldPoint(1f, 2f),
                WorldPoint(2f, 0f)
            ),
            width = 1f,
            flowsLeft = false
        )
        val startY = RiverFlowGeometry.yAt(river, 0.25f, 2f, 1000f)
        val middleY = RiverFlowGeometry.yAt(river, 0.5f, 2f, 1000f)
        val endY = RiverFlowGeometry.yAt(river, 0.75f, 2f, 1000f)

        assertTrue(
            middleY < (startY + endY) / 2f - 20f,
            "The flow should follow the artwork's raised center rather than the layout path."
        )
    }

    @Test
    fun `flow centerlines match both river artwork contours across screen sizes`() {
        val expectedByDirection = mapOf(
            false to listOf(0.0616f, 0.091f, 0.0613f),
            true to listOf(0.8893f, 0.921f, 0.8822f)
        )
        val sampleArtworkX = listOf(0.25f, 0.5f, 0.75f)

        listOf(360f to 800f, 720f to 1600f, 800f to 1280f).forEach { (width, height) ->
            val rivers = HeavenRiverLayout.create(
                GameLayout.create(width, height, BoardSize(8, 12))
            )

            rivers.forEach { river ->
                sampleArtworkX.forEachIndexed { index, artworkX ->
                    val leftToRightProgress =
                        (width * artworkX - river.points.first().x) /
                            (river.points.last().x - river.points.first().x)
                    val progress = if (river.flowsLeft) 1f - leftToRightProgress else leftToRightProgress
                    val actualFromTop = 1f -
                        RiverFlowGeometry.yAt(river, progress, width, height) / height

                    assertEquals(
                        expectedByDirection.getValue(river.flowsLeft)[index],
                        actualFromTop,
                        0.002f,
                        "Unexpected flow centerline at x=$artworkX for ${width}x$height."
                    )
                }
            }
        }
    }

    @Test
    fun `river flow centerlines follow the background artwork curves`() {
        val width = 360f
        val height = 800f
        val rivers = HeavenRiverLayout.create(
            GameLayout.create(width, height, BoardSize(8, 12))
        )
        val topRiver = rivers.single { !it.flowsLeft }
        val bottomRiver = rivers.single { it.flowsLeft }

        assertTrue(
            topRiver.points[6].y > topRiver.points[12].y + height * 0.01f,
            "The upper river should dip toward the center of the painted artwork."
        )
        assertTrue(
            bottomRiver.points[6].y > bottomRiver.points[12].y + height * 0.01f,
            "The lower river should rise toward the center of the painted artwork."
        )
    }

    @Test
    fun `gameplay river layout includes the upper and footer rivers`() {
        val rivers = HeavenRiverLayout.create(
            GameLayout.create(720f, 1600f, BoardSize(8, 12))
        )

        assertTrue(rivers.size == 2 && rivers.any { !it.flowsLeft } && rivers.any { it.flowsLeft })
    }

    @Test
    fun `river bands stay visible outside the projected board and road network`() {
        listOf(360f to 800f, 720f to 1600f).forEach { (width, height) ->
            val layout = GameLayout.create(width, height, BoardSize(8, 12))
            val projection = WorldProjection.fit(
                WorldProjection.sceneBounds(layout),
                WorldProjection.safeViewport(width, height)
            )
            val rivers = HeavenRiverLayout.create(layout, projection)
            val roadBounds = RoadEnvironmentLayout.perimeterRoadSurfaceBounds(layout)
                .map(projection::project)
            val boardBounds = projection.project(
                DecorationBounds(layout.boardLeft, layout.boardBottom, layout.boardRight, layout.boardTop)
            )

            assertTrue(rivers.isNotEmpty(), "Expected a visible portrait river on ${width}x$height.")
            rivers.forEach { river ->
                assertTrue(river.points.size >= 8)
                assertTrue(river.width > 0f)
                assertTrue(
                    river.bounds.left >= 0f && river.bounds.bottom >= 0f &&
                        river.bounds.right <= width && river.bounds.top <= height,
                    "River must stay on-screen: ${river.bounds}."
                )
                assertTrue(
                    roadBounds.none(river.bounds::intersects),
                    "River must remain clear of the road network: ${river.bounds}."
                )
                assertTrue(
                    !boardBounds.intersects(river.bounds),
                    "River must remain clear of the parking board: ${river.bounds}."
                )
                assertTrue(
                    river.bounds.bottom >= layout.gameplayBounds.bottom - 0.01f &&
                        river.bounds.top <= layout.gameplayBounds.top + 0.01f,
                    "Portrait rivers must stay in the shared gameplay bounds: ${river.bounds}."
                )
            }
        }
    }
}
