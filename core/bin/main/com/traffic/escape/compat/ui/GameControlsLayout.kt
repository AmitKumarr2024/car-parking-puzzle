package com.traffic.escape.compat.ui

import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import kotlin.math.min

enum class GameControl {
    Pause,
    Restart,
    Undo,
    ClearPath,
    SlowMotion,
    Hint,
    DailyChallenges
}

data class GameControlsLayout(
    val topHud: UiBounds,
    val pause: UiBounds,
    val restart: UiBounds,
    val undo: UiBounds,
    val clearPath: UiBounds,
    val slowMotion: UiBounds,
    val hint: UiBounds,
    val coinBalance: UiBounds,
    val coinPlus: UiBounds
) {
    val footerButtons: List<UiBounds>
        get() = listOf(undo, clearPath, slowMotion, hint)

    fun activeControlAt(x: Float, y: Float): GameControl? =
        when {
            pause.contains(x, y) -> GameControl.Pause
            restart.contains(x, y) -> GameControl.Restart
            undo.contains(x, y) -> GameControl.Undo
            clearPath.contains(x, y) -> GameControl.ClearPath
            slowMotion.contains(x, y) -> GameControl.SlowMotion
            hint.contains(x, y) -> GameControl.Hint
            else -> null
        }

    companion object {
        fun create(width: Float, height: Float): GameControlsLayout =
            create(GameLayout.create(width, height))

        fun create(screen: GameLayout): GameControlsLayout {
            val width = screen.screenWidth
            val height = screen.screenHeight
            require(width > 0f && height > 0f) { "Screen dimensions must be positive." }
            val config = DeveloperUiConfigContext.current?.screen("gameplay")
            val margin = min(8f, width * 0.02f)
            val topMargin = min(6f, width * 0.015f)
            val footerBottom = min(2f, height * 0.005f).coerceAtLeast(1f)
            val baseFooterSize = min(56f, width * 0.16f)
            val baseCoinWidth = min(136f, width * 0.42f)
            val spacingScale = config?.spacingScale ?: 1f
            val availableFooterHalfWidth = width / 2f - margin
            val baseFooterGap = min(8f, width * 0.02f) * spacingScale
            val compactFooterGap = min(2.5f, width * 0.0075f) * spacingScale
            val footerGap = if (
                baseCoinWidth / 2f + 2f * baseFooterSize + 2f * baseFooterGap >
                availableFooterHalfWidth
            ) {
                maxOf(
                    compactFooterGap,
                    (availableFooterHalfWidth - baseCoinWidth / 2f - 2f * baseFooterSize) / 2f
                )
            } else {
                baseFooterGap
            }
            val minimumCoinWidth = baseCoinWidth * 0.9f
            val footerScale = min(
                1f,
                (availableFooterHalfWidth - 2f * footerGap - minimumCoinWidth / 2f) /
                    (2f * baseFooterSize)
            ).coerceAtLeast(0.5f)
            val footerSize = baseFooterSize * footerScale
            val coinWidth = min(
                baseCoinWidth,
                (availableFooterHalfWidth - 2f * footerGap - 2f * footerSize) * 2f
            )
            val coinHeight = min(52f, min(height * 0.068f, footerSize))
            val previousPauseSize = min(
                60f,
                min(width * 0.14f, height * 0.12f)
            ).coerceAtLeast(44f)
            val topHudSprite = UiAssetCatalog.sprite("gameplay-top-hud")
            val topHudAspectRatio = topHudSprite.width.toFloat() / topHudSprite.height
            val maxTopHudHeight = min(60f, min(height * 0.08f, previousPauseSize))
            val topHudWidth = min(
                (width - topMargin * 2f).coerceAtLeast(1f),
                maxTopHudHeight * topHudAspectRatio
            )
            val topHudHeight = topHudWidth / topHudAspectRatio
            val topHudBounds = config?.panels?.apply(UiBounds(
                (width - topHudWidth) / 2f,
                height - topMargin - topHudHeight,
                topHudWidth,
                topHudHeight
            )) ?: UiBounds(
                (width - topHudWidth) / 2f,
                height - topMargin - topHudHeight,
                topHudWidth,
                topHudHeight
            )
            val touchSize = min(44f, min(width, height))
            val touchBottom = (topHudBounds.bottom + (topHudBounds.height - touchSize) / 2f)
                .coerceIn(0f, height - touchSize)
            fun configured(bounds: UiBounds): UiBounds = config?.buttons?.apply(bounds) ?: bounds

            fun topButton(centerRatio: Float): UiBounds {
                val left = (topHudBounds.left + topHudBounds.width * centerRatio - touchSize / 2f)
                    .coerceIn(0f, width - touchSize)
                return configured(UiBounds(left, touchBottom, touchSize, touchSize))
            }

            fun leftFooter(index: Int): UiBounds = configured(
                UiBounds(
                    (width - coinWidth) / 2f - (2 - index) * (footerSize + footerGap),
                    footerBottom,
                    footerSize,
                    footerSize
                )
            )

            val coinBalance = UiBounds(
                (width - coinWidth) / 2f,
                footerBottom + (footerSize - coinHeight) / 2f,
                coinWidth,
                coinHeight
            )
            val coinPlusSize = coinHeight * 0.68f
            val coinPlus = UiBounds(
                coinBalance.right - coinHeight * 0.18f - coinPlusSize,
                coinBalance.bottom + (coinHeight - coinPlusSize) / 2f,
                coinPlusSize,
                coinPlusSize
            )
            fun rightFooter(index: Int): UiBounds = configured(
                UiBounds(
                    coinBalance.right + footerGap + index * (footerSize + footerGap),
                    footerBottom,
                    footerSize,
                    footerSize
                )
            )

            return GameControlsLayout(
                topHud = topHudBounds,
                pause = topButton(TOP_HUD_PAUSE_CENTER_X),
                restart = topButton(TOP_HUD_RESTART_CENTER_X),
                undo = leftFooter(0),
                clearPath = leftFooter(1),
                slowMotion = rightFooter(0),
                hint = rightFooter(1),
                coinBalance = coinBalance,
                coinPlus = coinPlus
            )
        }

        private const val TOP_HUD_PAUSE_CENTER_X = 0.059f
        private const val TOP_HUD_RESTART_CENTER_X = 0.946f
    }
}
