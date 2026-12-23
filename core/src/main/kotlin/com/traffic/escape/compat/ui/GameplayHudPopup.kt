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
        "Slows visual effects temporarily; gameplay remains unchanged."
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
    val message: String? = null,
    val description: String? = null,
    val slowMotionDurationSeconds: Int? = null
)

internal interface GameplayFeaturePopupBounds {
    val panel: UiBounds
    val closeButton: UiBounds
    val useButton: UiBounds
}

internal data class GameplayHudPopupLayout(
    override val panel: UiBounds,
    val icon: UiBounds,
    val chargeBadge: UiBounds,
    val divider: UiBounds,
    val title: UiBounds,
    val description: UiBounds,
    val infoBar: UiBounds,
    val coinIcon: UiBounds,
    val costText: UiBounds,
    val infoDivider: UiBounds,
    val availabilityIcon: UiBounds,
    val availableText: UiBounds,
    val message: UiBounds,
    override val closeButton: UiBounds,
    override val useButton: UiBounds
) : GameplayFeaturePopupBounds {
    companion object {
        private const val PANEL_ASPECT_RATIO = 940f / 500f
        private const val INFO_BAR_ASPECT_RATIO = 963f / 119f
        private const val DIVIDER_ASPECT_RATIO = 30f / 143f
        private const val USE_BUTTON_ASPECT_RATIO = 655f / 166f
        private const val TITLE_ASPECT_RATIO = 441f / 86f
        private const val LIGHTNING_ASPECT_RATIO = 87f / 119f

        fun create(
            screenWidth: Float,
            screenHeight: Float,
            boardTop: Float,
            topHudBottom: Float
        ): GameplayHudPopupLayout {
                require(screenWidth > 0f && screenHeight > 0f)
                require(boardTop >= 0f && topHudBottom <= screenHeight && topHudBottom > boardTop)

                val margin = max(8f, screenWidth * 0.03f)
                val verticalGap = max(6f, screenHeight * 0.008f)
                val boardClearance = max(verticalGap, screenHeight * 0.06f)
                val availableHeight =
                    (topHudBottom - boardTop - boardClearance - verticalGap).coerceAtLeast(1f)
                val maxPanelWidth = min(screenWidth - margin * 2f, min(440f, screenWidth * 0.96f))
                val panelWidth = min(maxPanelWidth, availableHeight * PANEL_ASPECT_RATIO)
                    .coerceAtLeast(1f)
                val panelHeight = panelWidth / PANEL_ASPECT_RATIO
                val panel = UiBounds(
                    (screenWidth - panelWidth) / 2f,
                    topHudBottom - verticalGap - panelHeight,
                    panelWidth,
                    panelHeight
                )

                val iconSize = min(panel.width * 0.19f, panel.height * 0.36f)
                val icon = UiBounds(
                    panel.left + panel.width * 0.065f,
                    panel.bottom + panel.height * 0.55f,
                    iconSize,
                    iconSize
                )
                val badgeSize = iconSize * 0.46f
                val chargeBadge = UiBounds(
                    icon.right - badgeSize,
                    icon.top - badgeSize,
                    badgeSize,
                    badgeSize
                )

                val dividerHeight = panel.height * 0.32f
                val dividerWidth = dividerHeight * DIVIDER_ASPECT_RATIO
                val divider = UiBounds(
                    panel.left + panel.width * 0.275f,
                    panel.bottom + panel.height * 0.59f,
                    dividerWidth,
                    dividerHeight
                )
                val titleWidth = panel.width * 0.43f
                val titleHeight = titleWidth / TITLE_ASPECT_RATIO
                val title = UiBounds(
                    panel.left + panel.width * 0.33f,
                    panel.bottom + panel.height * 0.77f,
                    titleWidth,
                    titleHeight
                )
                val description = UiBounds(
                    panel.left + panel.width * 0.33f,
                    panel.bottom + panel.height * 0.59f,
                    panel.width * 0.59f,
                    panel.height * 0.16f
                )

                val infoWidth = panel.width * 0.90f
                val infoHeight = infoWidth / INFO_BAR_ASPECT_RATIO
                val infoBar = UiBounds(
                    panel.left + panel.width * 0.05f,
                    panel.bottom + panel.height * 0.35f,
                    infoWidth,
                    infoHeight
                )
                val coinSize = infoBar.height * 0.70f
                val coinIcon = UiBounds(
                    infoBar.left + infoBar.width * 0.085f,
                    infoBar.bottom + (infoBar.height - coinSize) / 2f,
                    coinSize,
                    coinSize
                )
                val infoDividerHeight = infoBar.height * 0.68f
                val infoDividerWidth = infoDividerHeight * DIVIDER_ASPECT_RATIO
                val infoDivider = UiBounds(
                    infoBar.left + (infoBar.width - infoDividerWidth) / 2f,
                    infoBar.bottom + (infoBar.height - infoDividerHeight) / 2f,
                    infoDividerWidth,
                    infoDividerHeight
                )
                val costTextLeft = coinIcon.right + infoBar.width * 0.018f
                val costText = UiBounds(
                    costTextLeft,
                    infoBar.bottom,
                    infoDivider.left - infoBar.width * 0.025f - costTextLeft,
                    infoBar.height
                )
                val lightningHeight = infoBar.height * 0.72f
                val lightningWidth = lightningHeight * LIGHTNING_ASPECT_RATIO
                val availabilityIcon = UiBounds(
                    infoDivider.right + infoBar.width * 0.035f,
                    infoBar.bottom + (infoBar.height - lightningHeight) / 2f,
                    lightningWidth,
                    lightningHeight
                )
                val availableTextLeft = availabilityIcon.right + infoBar.width * 0.018f
                val availableText = UiBounds(
                    availableTextLeft,
                    infoBar.bottom,
                    infoBar.right - infoBar.width * 0.08f - availableTextLeft,
                    infoBar.height
                )

                val closeSize = min(panel.width * 0.095f, panel.height * 0.19f)
                val closeButton = UiBounds(
                    panel.right - closeSize - panel.width * 0.04f,
                    panel.top - closeSize - panel.height * 0.045f,
                    closeSize,
                    closeSize
                )
                val useWidth = panel.width * 0.36f
                val useHeight = useWidth / USE_BUTTON_ASPECT_RATIO
                val useButton = UiBounds(
                    (screenWidth - useWidth) / 2f,
                    panel.bottom + panel.height * 0.07f,
                    useWidth,
                    useHeight
                )
                val message = UiBounds(
                    panel.left + panel.width * 0.09f,
                    panel.bottom + panel.height * 0.285f,
                    panel.width * 0.82f,
                    panel.height * 0.045f
                )

                return GameplayHudPopupLayout(
                    panel = panel,
                    icon = icon,
                    chargeBadge = chargeBadge,
                    divider = divider,
                    title = title,
                    description = description,
                    infoBar = infoBar,
                    coinIcon = coinIcon,
                    costText = costText,
                    infoDivider = infoDivider,
                    availabilityIcon = availabilityIcon,
                    availableText = availableText,
                    message = message,
                    closeButton = closeButton,
                    useButton = useButton
                )
        }
    }
}
