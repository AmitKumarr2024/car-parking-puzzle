package com.traffic.escape.compat.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val VICTORY_STATS_ROW_INSET_RATIO = 0.14f
private const val VICTORY_HERO_ASPECT_RATIO = 1.5f
internal const val VICTORY_STAR_GAP_RATIO = 0.2f

internal data class VictoryScreenLayout(
    val stars: UiBounds,
    val hero: UiBounds,
    val titlePlate: UiBounds,
    val statistics: UiBounds,
    val reward: UiBounds,
    val rewardChoice: UiBounds,
    val keepCoins: UiBounds,
    val watchAd: UiBounds,
    val next: UiBounds,
    val replay: UiBounds,
    val levels: UiBounds,
    val message: UiBounds
) {
    val buttons: List<UiBounds>
        get() = listOf(next, replay, levels)
}

internal data class VictoryCelebrationMessage(val headline: String, val detail: String)

internal fun victoryScreenLayout(width: Float, height: Float): VictoryScreenLayout =
    portraitVictoryLayout(width, height)

internal fun victoryHeroFloatingBounds(
    bounds: UiBounds,
    elapsed: Float,
    reducedMotion: Boolean = false
): UiBounds {
    if (reducedMotion) return bounds
    val time = elapsed.coerceAtLeast(0f)
    val pulse = 1f + sin(time * 1.7f) * 0.015f
    val bob = sin(time * 1.35f) * bounds.height * 0.015f
    val width = bounds.width * pulse
    val height = bounds.height * pulse
    val centerX = bounds.left + bounds.width / 2f
    val centerY = bounds.bottom + bounds.height / 2f + bob
    return UiBounds(centerX - width / 2f, centerY - height / 2f, width, height)
}

internal fun victoryCelebrationMessage(
    stars: Int,
    moves: Int,
    previousBestMoves: Int
): VictoryCelebrationMessage {
    val headline = when (stars) {
        3 -> "Perfect parking!"
        2 -> "Great parking!"
        else -> "Nice finish!"
    }
    val detail = when {
        previousBestMoves <= 0 || moves < previousBestMoves -> "New personal best!"
        moves == previousBestMoves -> "You matched your best: $previousBestMoves moves!"
        else -> "Replay to beat $previousBestMoves moves!"
    }
    return VictoryCelebrationMessage(headline, detail)
}

internal fun victoryEntranceProgress(
    elapsed: Float,
    delay: Float,
    duration: Float,
    reducedMotion: Boolean = false
): Float = if (reducedMotion) 1f else ((elapsed - delay) / duration).coerceIn(0f, 1f)

internal fun formatVictoryTime(elapsedTimeMillis: Long): String {
    if (elapsedTimeMillis <= 0L) return "--"
    val elapsedSeconds = elapsedTimeMillis / 1_000L
    return "${elapsedSeconds / 60L}:${(elapsedSeconds % 60L).toString().padStart(2, '0')}"
}

internal fun victoryStatsRowHeight(panelHeight: Float, rowCount: Int): Float {
    require(rowCount > 0)
    val inset = panelHeight * VICTORY_STATS_ROW_INSET_RATIO
    return (panelHeight - inset * 2f) / rowCount
}

internal fun victoryStatsRowCenter(panelTop: Float, panelHeight: Float, rowCount: Int, rowIndex: Int): Float {
    require(rowIndex in 0 until rowCount)
    val inset = panelHeight * VICTORY_STATS_ROW_INSET_RATIO
    return panelTop - inset - victoryStatsRowHeight(panelHeight, rowCount) * (rowIndex + 0.5f)
}

internal fun victoryStatsDividerY(panelTop: Float, panelHeight: Float, rowCount: Int, dividerIndex: Int): Float {
    require(dividerIndex in 1 until rowCount)
    val inset = panelHeight * VICTORY_STATS_ROW_INSET_RATIO
    return panelTop - inset - victoryStatsRowHeight(panelHeight, rowCount) * dividerIndex
}

internal fun victoryBounceScale(progress: Float): Float {
    if (progress <= 0f) return 0f
    if (progress >= 1f) return 1f
    val overshoot = sin(progress * Math.PI).toFloat() * 0.16f
    return progress + overshoot
}

internal fun victoryStarPulse(elapsed: Float, starIndex: Int, reducedMotion: Boolean = false): Float =
    if (reducedMotion) 1f else 1f + sin(elapsed.coerceAtLeast(0f) * 2.7f + starIndex * 1.1f) * 0.025f

internal fun victoryStarRotation(elapsed: Float, starIndex: Int, reducedMotion: Boolean = false): Float =
    if (reducedMotion) 0f else sin(elapsed.coerceAtLeast(0f) * 1.8f + starIndex * 0.9f) * 2.2f

internal fun victoryStarTwinkle(elapsed: Float, starIndex: Int, reducedMotion: Boolean = false): Float =
    if (reducedMotion) 0f else (sin(elapsed.coerceAtLeast(0f) * 3.1f + starIndex * 1.7f) + 1f) * 0.5f

private fun portraitVictoryLayout(width: Float, height: Float): VictoryScreenLayout {
    val heroHeight = min(height * 0.23f, width * 0.56f)
    val heroWidth = heroHeight * VICTORY_HERO_ASPECT_RATIO
    val starHeight = min(height * 0.06f, width * 0.15f)
    val buttonHeight = max(MIN_UI_TOUCH_TARGET, min(60f, height * 0.075f))
    val navigationWidth = width * 0.92f
    val navigationGap = max(4f, width * 0.02f)
    val nextWidth = navigationWidth * 0.48f
    val secondaryWidth = (navigationWidth - nextWidth - navigationGap * 2f) / 2f
    val navigationLeft = (width - navigationWidth) / 2f
    val panelHeight = min(height * 0.23f, width * 0.58f)
    val titlePlateHeight = min(72f, height * 0.075f)
    val rewardHeight = min(height * 0.05f, width * 0.16f)
    val rewardChoiceHeight = max(100f, min(height * 0.16f, width * 0.64f))
    val rewardChoiceBottom = min(
        height * 0.16f,
        height * 0.34f - rewardChoiceHeight - max(4f, height * 0.01f)
    )
    val rewardChoiceWidth = width * 0.9f
    val rewardChoiceLeft = (width - rewardChoiceWidth) / 2f
    val choiceButtonHeight = max(MIN_UI_TOUCH_TARGET, min(56f, height * 0.08f))
    val choiceButtonBottom = rewardChoiceBottom + max(6f, height * 0.015f)
    val choiceButtonWidth = width * 0.4f
    return VictoryScreenLayout(
        stars = UiBounds(width * 0.07f, height * 0.67f, width * 0.86f, starHeight),
        hero = UiBounds(
            (width - heroWidth) / 2f,
            height * 0.73f,
            heroWidth,
            heroHeight
        ),
        titlePlate = UiBounds(width * 0.045f, height * 0.58f, width * 0.91f, titlePlateHeight),
        statistics = UiBounds(width * 0.09f, height * 0.34f, width * 0.82f, panelHeight),
        reward = UiBounds(
            (width - width * 0.62f) / 2f,
            height * 0.28f,
            width * 0.62f,
            rewardHeight
        ),
        rewardChoice = UiBounds(rewardChoiceLeft, rewardChoiceBottom, rewardChoiceWidth, rewardChoiceHeight),
        keepCoins = UiBounds(
            width * 0.08f,
            choiceButtonBottom,
            choiceButtonWidth,
            choiceButtonHeight
        ),
        watchAd = UiBounds(
            width * 0.52f,
            choiceButtonBottom,
            choiceButtonWidth,
            choiceButtonHeight
        ),
        next = UiBounds(
            navigationLeft,
            height * 0.065f,
            nextWidth,
            buttonHeight
        ),
        replay = UiBounds(
            navigationLeft + nextWidth + navigationGap,
            height * 0.065f,
            secondaryWidth,
            buttonHeight
        ),
        levels = UiBounds(
            navigationLeft + nextWidth + navigationGap * 2f + secondaryWidth,
            height * 0.065f,
            secondaryWidth,
            buttonHeight
        ),
        message = UiBounds(width * 0.08f, height * 0.005f, width * 0.84f, height * 0.06f)
    )
}

