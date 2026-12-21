package com.traffic.escape.compat.ui

import kotlin.math.max
import kotlin.math.min

internal enum class GameplayHudFeature(
    val control: GameControl,
    val iconAssetPath: String,
    val title: String,
    val description: String
) {
    UNDO(
        GameControl.Undo,
        "ui/hud/gameplay-footer-undo.png",
        "Undo",
        "Reverts the previous valid move."
    ),
    CLEAR_PATH(
        GameControl.ClearPath,
        "ui/hud/gameplay-footer-clear-path.png",
        "Clear Path",
        "Shows the next solver move for your target car."
    ),
    SLOW_MOTION(
        GameControl.SlowMotion,
        "ui/hud/gameplay-footer-slow-motion.png",
        "Slow Motion",
        "Slows effects for 8 seconds; cars move normally."
    ),
    HINT(
        GameControl.Hint,
        "ui/hud/gameplay-footer-hint.png",
        "Hint",
        "Shows one valid next move without moving any cars."
    );

    companion object {
        fun fromControl(control: GameControl): GameplayHudFeature? =
            entries.firstOrNull { it.control == control }
    }
}

internal data class GameplayHudPopupContent(
    val feature: GameplayHudFeature,
    val costLabel: String,
    val availableLabel: String,
    val useEnabled: Boolean,
    val iconBadgeCount: Int? = null,
    val message: String? = null
)

internal data class GameplayHudPopupLayout(
    val panel: UiBounds,
    val icon: UiBounds,
    val featureIcon: UiBounds,
    val title: UiBounds,
    val description: UiBounds,
    val costRow: UiBounds,
    val availableRow: UiBounds,
    val message: UiBounds,
    val closeButton: UiBounds,
    val useButton: UiBounds
) {
    companion object {
        private const val POPUP_MAX_HEIGHT = 178f
        private const val USE_BUTTON_ASPECT_RATIO = 348f / 112f

        fun create(
            screenWidth: Float,
            screenHeight: Float,
            boardTop: Float,
            topHudBottom: Float
        ): GameplayHudPopupLayout {
            require(screenWidth > 0f && screenHeight > 0f)
            require(boardTop >= 0f && topHudBottom <= screenHeight && topHudBottom > boardTop)
            val margin = max(8f, screenWidth * 0.03f)
            val panelWidth = min(screenWidth - margin * 2f, min(440f, screenWidth * 0.96f))
            val verticalGap = max(6f, screenHeight * 0.008f)
            val boardClearance = max(verticalGap, screenHeight * 0.06f)
            val availableHeight = (topHudBottom - boardTop - boardClearance - verticalGap).coerceAtLeast(1f)
            val panelHeight = min(
                min(POPUP_MAX_HEIGHT, screenHeight * 0.205f),
                availableHeight
            )
            val panel = UiBounds(
                (screenWidth - panelWidth) / 2f,
                topHudBottom - verticalGap - panelHeight,
                panelWidth,
                panelHeight
            )
            val iconSize = min(86f, min(panelHeight * 0.42f, panelWidth * 0.22f))
            val textLeft = panel.left + panel.width * 0.30f
            val textRight = panel.right - panel.width * 0.055f
            val closeSize = min(42f, panelHeight * 0.22f)
            val rowGap = panel.width * 0.025f
            val rowWidth = ((panel.width * 0.9f - rowGap) / 2f).coerceAtLeast(1f)
            val rowHeight = min(34f, panelHeight * 0.18f)
            val useHeight = min(48f, panelHeight * 0.25f)
            val useWidth = min(min(190f, panel.width * 0.6f), useHeight * USE_BUTTON_ASPECT_RATIO)
            val iconBounds = UiBounds(
                panel.left + panel.width * 0.055f,
                panel.bottom + panelHeight * 0.5f,
                iconSize,
                iconSize
            )
            val iconInset = iconSize * 0.1f

            return GameplayHudPopupLayout(
                panel = panel,
                icon = iconBounds,
                featureIcon = UiBounds(
                    iconBounds.left + iconInset,
                    iconBounds.bottom + iconInset,
                    iconBounds.width - iconInset * 2f,
                    iconBounds.height - iconInset * 2f
                ),
                title = UiBounds(
                    textLeft,
                    panel.bottom + panelHeight * 0.81f,
                    (textRight - textLeft - closeSize - panel.width * 0.025f).coerceAtLeast(1f),
                    panelHeight * 0.14f
                ),
                description = UiBounds(
                    textLeft,
                    panel.bottom + panelHeight * 0.6f,
                    (textRight - textLeft).coerceAtLeast(1f),
                    panelHeight * 0.18f
                ),
                costRow = UiBounds(
                    panel.left + panel.width * 0.05f,
                    panel.bottom + panelHeight * 0.385f,
                    rowWidth,
                    rowHeight
                ),
                availableRow = UiBounds(
                    panel.left + panel.width * 0.05f + rowWidth + rowGap,
                    panel.bottom + panelHeight * 0.385f,
                    rowWidth,
                    rowHeight
                ),
                message = UiBounds(
                    panel.left + panel.width * 0.06f,
                    panel.bottom + panelHeight * 0.285f,
                    panel.width * 0.88f,
                    panelHeight * 0.08f
                ),
                closeButton = UiBounds(
                    panel.right - closeSize - panel.width * 0.035f,
                    panel.top - closeSize - panelHeight * 0.035f,
                    closeSize,
                    closeSize
                ),
                useButton = UiBounds(
                    (screenWidth - useWidth) / 2f,
                    panel.bottom + panelHeight * 0.02f,
                    useWidth,
                    useHeight
                )
            )
        }
    }
}
