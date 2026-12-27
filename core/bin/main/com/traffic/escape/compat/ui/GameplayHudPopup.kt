package com.traffic.escape.compat.ui

import kotlin.math.max
import kotlin.math.min

internal enum class GameplayHudFeature(
    val control: GameControl,
    val iconAssetPath: String,
    val title: String,
    val description: String,
    val useButtonAssetPath: String,
    val watchAdButtonAssetPath: String? = null
) {
    UNDO(
        GameControl.Undo,
        "ui/hud/gameplay-footer-undo.png",
        "Undo",
        "Reverts the previous valid move.",
        "ui/hud/gameplay-popup-undo-use.png"
    ),
    CLEAR_PATH(
        GameControl.ClearPath,
        "ui/hud/gameplay-footer-clear-path.png",
        "Clear Path",
        "Shows the next solver move for your target car.",
        "ui/hud/gameplay-popup-clear-path-use.png",
        "ui/hud/gameplay-popup-clear-path-ad.png"
    ),
    SLOW_MOTION(
        GameControl.SlowMotion,
        "ui/hud/gameplay-footer-slow-motion.png",
        "Slow Motion",
        "Slows visual effects temporarily; gameplay remains unchanged.",
        "ui/hud/gameplay-popup-slow-motion-use.png",
        "ui/hud/gameplay-popup-slow-motion-ad.png"
    ),
    HINT(
        GameControl.Hint,
        "ui/hud/gameplay-footer-hint.png",
        "Hint",
        "Shows one valid next move without moving any cars.",
        "ui/hud/gameplay-popup-hint-use.png",
        "ui/hud/gameplay-popup-hint-ad.png"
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
    val slowMotionDurationSeconds: Int? = null,
    val watchAdVisible: Boolean = false,
    val watchAdEnabled: Boolean = false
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
    override val useButton: UiBounds,
    val useCostText: UiBounds,
    val watchAdButton: UiBounds
) : GameplayFeaturePopupBounds {
    companion object {
        private const val PANEL_ASPECT_RATIO = 1.65f
        private const val INFO_BAR_ASPECT_RATIO = 963f / 119f
        private const val DIVIDER_ASPECT_RATIO = 30f / 143f
        private const val USE_BUTTON_ASPECT_RATIO = 2.65f
        private const val TITLE_ASPECT_RATIO = 441f / 86f
        private const val LIGHTNING_ASPECT_RATIO = 87f / 119f

        fun create(
            screenWidth: Float,
            screenHeight: Float,
            boardTop: Float,
            levelHudBottom: Float,
            bottomHudTop: Float,
            showWatchAdButton: Boolean = true
        ): GameplayHudPopupLayout {
            require(screenWidth > 0f && screenHeight > 0f)
            require(
                boardTop >= 0f &&
                    bottomHudTop >= 0f &&
                    levelHudBottom <= screenHeight &&
                    levelHudBottom > boardTop &&
                    levelHudBottom > bottomHudTop
            )

            val margin = max(8f, screenWidth * 0.045f)
            val panelWidth = min(screenWidth - margin * 2f, min(440f, screenWidth * 0.96f))
                .coerceAtLeast(1f)
            val panelTop = levelHudBottom
            val desiredPanelHeight = panelWidth / PANEL_ASPECT_RATIO
            val bottomHudGap = max(8f, screenHeight * 0.02f)
            val availablePanelHeight = panelTop - bottomHudTop - bottomHudGap
            val panelHeight = min(desiredPanelHeight, availablePanelHeight)
            require(panelHeight > 0f)
            val panel = UiBounds(
                (screenWidth - panelWidth) / 2f,
                panelTop - panelHeight,
                panelWidth,
                panelHeight
            )
            val contentHeight = panel.height
            val contentWidth = min(panel.width, contentHeight * PANEL_ASPECT_RATIO)
            val contentLeft = (screenWidth - contentWidth) / 2f

            val iconSize = min(contentWidth * 0.19f, contentHeight * 0.36f)
            val icon = UiBounds(
                contentLeft + contentWidth * 0.065f,
                panel.bottom + contentHeight * 0.55f,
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

            val dividerHeight = contentHeight * 0.32f
            val dividerWidth = dividerHeight * DIVIDER_ASPECT_RATIO
            val divider = UiBounds(
                contentLeft + contentWidth * 0.275f,
                panel.bottom + contentHeight * 0.59f,
                dividerWidth,
                dividerHeight
            )
            val titleWidth = contentWidth * 0.43f
            val titleHeight = titleWidth / TITLE_ASPECT_RATIO
            val title = UiBounds(
                contentLeft + contentWidth * 0.33f,
                panel.bottom + contentHeight * 0.77f,
                titleWidth,
                titleHeight
            )
            val descriptionHeight = contentHeight * 0.16f
            val description = UiBounds(
                contentLeft + contentWidth * 0.33f,
                panel.bottom + contentHeight * 0.59f,
                contentWidth * 0.59f,
                descriptionHeight
            )

            val infoWidth = contentWidth * 0.90f
            val infoHeight = infoWidth / INFO_BAR_ASPECT_RATIO
            val infoBar = UiBounds(
                contentLeft + contentWidth * 0.05f,
                panel.bottom + contentHeight * 0.36f,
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

            val closeSize = min(contentWidth * 0.095f, contentHeight * 0.19f)
            val closeButton = UiBounds(
                contentLeft + contentWidth - closeSize - contentWidth * 0.04f,
                panel.top - closeSize - contentHeight * 0.045f,
                closeSize,
                closeSize
            )
            val actionWidth = contentWidth * 0.46f
            val actionGap = contentWidth * 0.02f
            val actionHeight = actionWidth / USE_BUTTON_ASPECT_RATIO
            val actionBottom = panel.bottom + contentHeight * 0.018f
            val useButton = UiBounds(
                if (showWatchAdButton) {
                    screenWidth / 2f - actionGap / 2f - actionWidth
                } else {
                    screenWidth / 2f - actionWidth / 2f
                },
                actionBottom,
                actionWidth,
                actionHeight
            )
            val useCostText = if (showWatchAdButton) {
                UiBounds(
                    useButton.left + useButton.width * 0.34f,
                    useButton.bottom + useButton.height * 0.17f,
                    useButton.width * 0.66f,
                    useButton.height * 0.36f
                )
            } else {
                UiBounds(useButton.left, useButton.bottom, 0f, 0f)
            }
            val watchAdButton = if (showWatchAdButton) {
                UiBounds(
                    screenWidth / 2f + actionGap / 2f,
                    actionBottom,
                    actionWidth,
                    actionHeight
                )
            } else {
                UiBounds(screenWidth / 2f, panel.bottom, 0f, 0f)
            }
            val messageHeight = contentHeight * 0.045f
            val messageBottom = useButton.top +
                (infoBar.bottom - useButton.top - messageHeight) / 2f
            val message = UiBounds(
                contentLeft + contentWidth * 0.09f,
                messageBottom,
                contentWidth * 0.82f,
                messageHeight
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
                useButton = useButton,
                useCostText = useCostText,
                watchAdButton = watchAdButton
            )
        }
    }
}
