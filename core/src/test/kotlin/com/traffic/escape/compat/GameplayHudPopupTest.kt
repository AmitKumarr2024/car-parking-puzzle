package com.traffic.escape.compat

import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.ui.GameControlsLayout
import com.traffic.escape.compat.ui.GameHudLayout
import com.traffic.escape.compat.ui.GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
import com.traffic.escape.compat.ui.GameLayout
import com.traffic.escape.compat.ui.GameplayHudPopupLayout
import com.traffic.escape.compat.ui.UiBounds
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameplayHudPopupTest {
    @Test
    fun `feature popups share the reference card and fit responsively`() {
        listOf(
            320f to 720f,
            360f to 640f,
            393f to 852f,
            411f to 914f,
            720f to 1600f
        ).forEach { (width, height) ->
            val screen = GameLayout.create(width, height, BoardSize(12, 8))
            val controls = GameControlsLayout.create(screen)
            val board = UiBounds(
                screen.boardLeft,
                screen.boardBottom - height * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
                screen.boardWidth,
                screen.boardHeight
            )
            val topHudBottom = GameHudLayout.create(screen, controls).levelPanel.bottom

            val popup = GameplayHudPopupLayout.create(width, height, board.top, topHudBottom)
            fun assertInside(inner: UiBounds, outer: UiBounds) {
                assertTrue(inner.left >= outer.left - 0.01f && inner.right <= outer.right + 0.01f)
                assertTrue(inner.bottom >= outer.bottom - 0.01f && inner.top <= outer.top + 0.01f)
            }

            assertTrue(popup.panel.left >= 0f && popup.panel.right <= width)
            assertTrue(popup.panel.bottom >= board.top + maxOf(6f, height * 0.06f) - 0.01f)
            assertTrue(popup.panel.top <= topHudBottom)
            assertTrue(popup.panel.bottom > controls.undo.top)
            assertTrue(popup.panel.bottom > controls.coinBalance.top)
            assertInside(popup.icon, popup.panel)
            assertInside(popup.chargeBadge, popup.panel)
            assertEquals(popup.chargeBadge.width, popup.chargeBadge.height, 0.001f)
            assertEquals(popup.icon.width * 0.46f, popup.chargeBadge.width, 0.001f)
            assertEquals(popup.icon.right, popup.chargeBadge.right, 0.001f)
            assertEquals(popup.icon.top, popup.chargeBadge.top, 0.001f)
            assertTrue(popup.panel.top - popup.chargeBadge.top >= popup.panel.height * 0.055f)
            assertInside(popup.divider, popup.panel)
            assertInside(popup.title, popup.panel)
            assertInside(popup.description, popup.panel)
            assertInside(popup.infoBar, popup.panel)
            assertTrue(popup.infoBar.left - popup.panel.left >= popup.panel.width * 0.049f)
            assertTrue(popup.panel.right - popup.infoBar.right >= popup.panel.width * 0.049f)
            assertInside(popup.coinIcon, popup.infoBar)
            assertTrue(popup.coinIcon.left - popup.infoBar.left >= popup.infoBar.width * 0.084f)
            assertInside(popup.infoDivider, popup.infoBar)
            assertInside(popup.availabilityIcon, popup.infoBar)
            assertInside(popup.costText, popup.infoBar)
            assertInside(popup.availableText, popup.infoBar)
            assertInside(popup.message, popup.panel)
            assertInside(popup.useButton, popup.panel)
            assertInside(popup.closeButton, popup.panel)
            assertEquals(popup.closeButton.width, popup.closeButton.height, 0.001f)
            assertTrue(popup.closeButton.left > popup.panel.left + popup.panel.width * 0.8f)
            assertTrue(popup.panel.right - popup.closeButton.right >= popup.panel.width * 0.039f)
            assertTrue(popup.panel.top - popup.closeButton.top >= popup.panel.height * 0.044f)
            assertTrue(popup.icon.right <= popup.divider.left)
            assertTrue(popup.title.left >= popup.divider.right)
            assertEquals(popup.title.left, popup.description.left, 0.001f)
            assertTrue(popup.title.right < popup.closeButton.left)
            assertTrue(popup.description.bottom > popup.infoBar.top)
            assertTrue(popup.costText.right < popup.infoDivider.left)
            assertTrue(popup.availableText.left > popup.infoDivider.right)
            assertTrue(popup.infoBar.right - popup.availableText.right >= popup.infoBar.width * 0.079f)
            assertTrue(popup.message.bottom > popup.useButton.top)
            assertTrue(popup.useButton.bottom - popup.panel.bottom >= popup.panel.height * 0.07f - 0.01f)
            assertTrue(abs(popup.panel.width / popup.panel.height - 940f / 500f) < 0.001f)
            assertTrue(abs(popup.useButton.width / popup.panel.width - 0.36f) < 0.001f)
            assertTrue(abs(popup.useButton.width / popup.useButton.height - 655f / 166f) < 0.001f)
        }
    }

    @Test
    fun `M12 popup uses the available space above the board without moving footer geometry`() {
        val screen = GameLayout.create(411f, 914f, BoardSize(12, 8))
        val controls = GameControlsLayout.create(screen)
        val originalHud = GameHudLayout.create(screen, controls)
        val boardTop =
            screen.boardTop - screen.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
        val popup = GameplayHudPopupLayout.create(
            screen.screenWidth,
            screen.screenHeight,
            boardTop,
            originalHud.levelPanel.bottom
        )

        assertTrue(popup.panel.height >= 100f)
        assertTrue(popup.panel.bottom > boardTop)
        assertTrue(popup.panel.top < originalHud.levelPanel.bottom)
        assertEquals(controls.coinBalance, originalHud.coinBalance)
        assertEquals(controls.coinPlus, originalHud.coinPlus)
        assertEquals(
            screen.boardTop - screen.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
            boardTop
        )
    }

    @Test
    fun `coin and four action hitboxes remain centered and non-overlapping`() {
        listOf(320f to 720f, 411f to 914f, 720f to 1600f).forEach { (width, height) ->
            val controls = GameControlsLayout.create(width, height)
            val originalCoin = controls.coinBalance
            val originalPlus = controls.coinPlus

            assertEquals(width / 2f, originalCoin.left + originalCoin.width / 2f, 0.01f)
            assertTrue(originalCoin.width > 100f || width < 400f)
            assertTrue(controls.undo.width == controls.undo.height)
            assertTrue(controls.footerButtons.size == 4)
            assertTrue(controls.footerButtons.all { it.width >= 44f })
            if (width >= 400f) {
                assertTrue(controls.footerButtons.all { it.width >= 56f })
            }
            assertTrue(controls.undo.right < controls.clearPath.left)
            assertTrue(controls.clearPath.right < originalCoin.left)
            assertTrue(originalCoin.right < controls.slowMotion.left)
            assertTrue(controls.slowMotion.right < controls.hint.left)
            assertEquals(
                width / 2f,
                (controls.undo.left + controls.hint.right) / 2f,
                0.01f
            )
            assertEquals(
                controls.clearPath.left - controls.undo.right,
                originalCoin.left - controls.clearPath.right,
                0.01f
            )
            assertEquals(
                controls.slowMotion.left - originalCoin.right,
                controls.hint.left - controls.slowMotion.right,
                0.01f
            )
            assertTrue(originalPlus.left >= originalCoin.left)
            assertTrue(originalPlus.right <= originalCoin.right)

            val hud = GameHudLayout.create(GameLayout.create(width, height), controls)
            val popup = GameplayHudPopupLayout.create(
                width,
                height,
                GameLayout.create(width, height).boardTop -
                    height * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
                hud.levelPanel.bottom
            )

            assertTrue(popup.panel.height > 0f)
            assertEquals(originalCoin, controls.coinBalance)
            assertEquals(originalPlus, controls.coinPlus)
        }
    }
}
