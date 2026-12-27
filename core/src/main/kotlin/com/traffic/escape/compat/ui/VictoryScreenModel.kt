package com.traffic.escape.compat.ui

import kotlin.math.min
import kotlin.math.sin

internal const val VICTORY_POPUP_ART_WIDTH = 735f
internal const val VICTORY_POPUP_ART_HEIGHT = 1195f
internal const val VICTORY_POPUP_COMPACT_CROP_START = 1120f
internal const val VICTORY_POPUP_COMPACT_CROP_END = 950f
internal const val VICTORY_POPUP_BOTTOM_CAP_HEIGHT = 75f
internal const val VICTORY_POPUP_COMPACT_CONNECTOR_RATIO = 0.08f
internal const val VICTORY_STATS_ROW_INSET_RATIO = 0.14f
internal const val VICTORY_REWARD_MAX_FRAME_STEP = 0.1f
internal const val VICTORY_COLLECTION_INTRO_DURATION = 0.7f
internal const val VICTORY_COIN_TRANSFER_DURATION = 2.4f
internal const val VICTORY_BALANCE_COUNT_DURATION = 1.2f
internal const val VICTORY_COLLECTION_HOLD_DURATION = 1.8f
internal const val VICTORY_COLLECTION_ANIMATION_DURATION =
    VICTORY_COLLECTION_INTRO_DURATION +
        VICTORY_COIN_TRANSFER_DURATION +
        VICTORY_COLLECTION_HOLD_DURATION
internal const val VICTORY_COMPACT_TRANSITION_DURATION = 1.2f

internal data class VictoryCoinCollectionLayout(
    val background: UiBounds,
    val banner: UiBounds,
    val source: UiBounds,
    val wallet: UiBounds,
    val walletOpening: UiBounds,
    val balancePanel: UiBounds,
    val walletIcon: UiBounds,
    val confirmation: UiBounds
)

internal data class VictoryCoinFlightPoint(
    val x: Float,
    val y: Float,
    val depth: Float
)

internal data class VictoryScreenLayout(
    val popup: UiBounds,
    val popupArtworkTopHeight: Float,
    val levelNumber: UiBounds,
    val carsParked: UiBounds,
    val movesUsed: UiBounds,
    val starRating: UiBounds,
    val rewardAmount: UiBounds,
    val compactReward: UiBounds,
    val keepCoins: UiBounds,
    val watchAd: UiBounds,
    val collectionPanel: UiBounds,
    val collectButton: UiBounds,
    val walletBalance: UiBounds,
    val home: UiBounds,
    val next: UiBounds,
    val levels: UiBounds
)

internal fun victoryInterstitialAdLabelBounds(nextButton: UiBounds): UiBounds {
    val width = nextButton.width * 0.24f
    val height = nextButton.height * 0.26f
    return UiBounds(
        nextButton.left + (nextButton.width - width) / 2f,
        nextButton.top + nextButton.height * 0.04f,
        width,
        height
    )
}

internal data class VictoryCompactTransitionProgress(
    val collectionUiAlpha: Float,
    val rewardSectionProgress: Float,
    val navigationProgress: Float,
    val panelBoundaryProgress: Float
)

internal data class VictoryCoinCollectionAnimationProgress(
    val introProgress: Float,
    val coinTransferElapsed: Float,
    val coinTransferProgress: Float,
    val balanceProgress: Float,
    val completionVisible: Boolean
)

internal fun victoryCoinCollectionAnimationProgress(
    elapsed: Float,
    reducedMotion: Boolean = false
): VictoryCoinCollectionAnimationProgress {
    if (reducedMotion) {
        return VictoryCoinCollectionAnimationProgress(
            introProgress = 1f,
            coinTransferElapsed = VICTORY_COIN_TRANSFER_DURATION,
            coinTransferProgress = 1f,
            balanceProgress = 1f,
            completionVisible = true
        )
    }

    fun easedProgress(value: Float): Float {
        val progress = value.coerceIn(0f, 1f)
        return progress * progress * (3f - 2f * progress)
    }

    val time = elapsed.coerceAtLeast(0f)
    val transferElapsed =
        (time - VICTORY_COLLECTION_INTRO_DURATION).coerceIn(0f, VICTORY_COIN_TRANSFER_DURATION)
    val balanceStart = VICTORY_COLLECTION_INTRO_DURATION +
        VICTORY_COIN_TRANSFER_DURATION -
        VICTORY_BALANCE_COUNT_DURATION
    return VictoryCoinCollectionAnimationProgress(
        introProgress = easedProgress(time / VICTORY_COLLECTION_INTRO_DURATION),
        coinTransferElapsed = transferElapsed,
        coinTransferProgress = easedProgress(transferElapsed / VICTORY_COIN_TRANSFER_DURATION),
        balanceProgress = easedProgress(
            (time - balanceStart) / VICTORY_BALANCE_COUNT_DURATION
        ),
        completionVisible = time >=
            VICTORY_COLLECTION_INTRO_DURATION + VICTORY_COIN_TRANSFER_DURATION
    )
}

internal fun victoryCompactTransitionProgress(
    elapsed: Float,
    reducedMotion: Boolean = false
): VictoryCompactTransitionProgress {
    if (reducedMotion) return VictoryCompactTransitionProgress(0f, 1f, 1f, 1f)

    fun stage(start: Float, end: Float): Float {
        val progress = ((elapsed - start) / (end - start)).coerceIn(0f, 1f)
        return progress * progress * (3f - 2f * progress)
    }

    return VictoryCompactTransitionProgress(
        collectionUiAlpha = 1f - stage(0f, 0.18f),
        rewardSectionProgress = stage(0.18f, 0.42f),
        navigationProgress = stage(0.42f, 0.82f),
        panelBoundaryProgress = stage(0.82f, VICTORY_COMPACT_TRANSITION_DURATION)
    )
}

internal data class VictoryCelebrationMessage(val headline: String, val detail: String)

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

internal fun victoryScreenLayout(
    width: Float,
    height: Float,
    compactProgress: Float = 0f,
    navigationProgress: Float = compactProgress
): VictoryScreenLayout {
    require(width > 0f && height > 0f)
    val compact = compactProgress.coerceIn(0f, 1f)
    val navigation = navigationProgress.coerceIn(0f, 1f)
    val scale = min(
        width * 0.96f / VICTORY_POPUP_ART_WIDTH,
        height * 0.86f / VICTORY_POPUP_ART_HEIGHT
    )
    val popupWidth = VICTORY_POPUP_ART_WIDTH * scale
    val fullPopupHeight = VICTORY_POPUP_ART_HEIGHT * scale
    val popupTop = (height + fullPopupHeight) / 2f
    val popupArtworkTopHeight =
        VICTORY_POPUP_COMPACT_CROP_START +
            (VICTORY_POPUP_COMPACT_CROP_END - VICTORY_POPUP_COMPACT_CROP_START) * compact
    val compressedConnectorHeight =
        (VICTORY_POPUP_COMPACT_CROP_START - popupArtworkTopHeight) *
            VICTORY_POPUP_COMPACT_CONNECTOR_RATIO
    val popupHeight =
        (popupArtworkTopHeight + compressedConnectorHeight + VICTORY_POPUP_BOTTOM_CAP_HEIGHT) * scale
    val popup = UiBounds(
        (width - popupWidth) / 2f,
        popupTop - popupHeight,
        popupWidth,
        popupHeight
    )

    fun sourceRect(x: Float, yFromTop: Float, rectWidth: Float, rectHeight: Float): UiBounds {
        val unit = popup.width / VICTORY_POPUP_ART_WIDTH
        return UiBounds(
            popup.left + x * unit,
            popup.top - (yFromTop + rectHeight) * unit,
            rectWidth * unit,
            rectHeight * unit
        )
    }

    return VictoryScreenLayout(
        popup = popup,
        popupArtworkTopHeight = popupArtworkTopHeight,
        levelNumber = sourceRect(286f, 424f, 64f, 42f),
        carsParked = sourceRect(500f, 498f, 82f, 42f),
        movesUsed = sourceRect(518f, 545f, 90f, 42f),
        starRating = sourceRect(496f, 592f, 142f, 48f),
        rewardAmount = sourceRect(376f, 718f, 220f, 68f),
        compactReward = sourceRect(95f, 660f, 545f, 150f),
        keepCoins = sourceRect(45f, 850f, 315f, 140f),
        watchAd = sourceRect(375f, 850f, 315f, 140f),
        collectionPanel = sourceRect(30f, 820f, 675f, 315f),
        collectButton = sourceRect(150f, 1002f, 435f, 95f),
        walletBalance = UiBounds(
            width * 0.43f,
            height * 0.028f,
            width * 0.16f,
            height * 0.05f
        ),
        home = sourceRect(60f, 997f - 157f * navigation, 164f, 131f),
        next = sourceRect(238.5f, 997f - 157f * navigation, 282f, 131f),
        levels = sourceRect(535f, 997f - 157f * navigation, 166f, 131f)
    )
}

internal fun victoryCoinCollectionLayout(width: Float, height: Float): VictoryCoinCollectionLayout {
    require(width > 0f && height > 0f)
    val scale = min(width / 720f, height / 1600f)
    val bannerWidth = 684f * scale
    val bannerHeight = bannerWidth * 501f / 977f
    val bannerTop = 42f * scale
    val banner = UiBounds(
        (width - bannerWidth) / 2f,
        height - bannerTop - bannerHeight,
        bannerWidth,
        bannerHeight
    )
    val walletWidth = 700f * scale
    val walletHeight = walletWidth * 386f / 852f
    val walletTop = 760f * scale
    val wallet = UiBounds(
        (width - walletWidth) / 2f,
        height - walletTop - walletHeight,
        walletWidth,
        walletHeight
    )
    val panelWidth = 708f * scale
    val panelHeight = panelWidth * 305f / 975f
    val panelTop = 1_110f * scale
    val balancePanel = UiBounds(
        (width - panelWidth) / 2f,
        height - panelTop - panelHeight,
        panelWidth,
        panelHeight
    )
    val sourceSize = 42f * scale
    val sourceCenterY = banner.bottom - sourceSize * 1.15f
    val walletOpeningWidth = wallet.width * 0.43f
    val walletOpeningHeight = wallet.height * 0.2f
    val walletOpeningCenterY = wallet.bottom + wallet.height * 0.82f
    val confirmationWidth = 590f * scale
    val confirmationHeight = confirmationWidth * 167f / 757f
    val confirmationTop = 1_420f * scale
    val confirmation = UiBounds(
        (width - confirmationWidth) / 2f,
        height - confirmationTop - confirmationHeight,
        confirmationWidth,
        confirmationHeight
    )
    return VictoryCoinCollectionLayout(
        background = UiBounds(0f, 0f, width, height),
        banner = banner,
        source = UiBounds(
            width / 2f - sourceSize / 2f,
            sourceCenterY - sourceSize / 2f,
            sourceSize,
            sourceSize
        ),
        wallet = wallet,
        walletOpening = UiBounds(
            wallet.left + (wallet.width - walletOpeningWidth) / 2f,
            walletOpeningCenterY - walletOpeningHeight / 2f,
            walletOpeningWidth,
            walletOpeningHeight
        ),
        balancePanel = balancePanel,
        walletIcon = UiBounds(
            balancePanel.left + balancePanel.width * 179f / 975f,
            balancePanel.bottom + balancePanel.height * 156f / 305f,
            balancePanel.width * 130f / 975f,
            balancePanel.height * 110f / 305f
        ),
        confirmation = confirmation
    )
}

internal fun victoryCoinFlightPoint(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    progress: Float,
    coinIndex: Int,
    viewportWidth: Float,
    viewportHeight: Float
): VictoryCoinFlightPoint {
    val t = progress.coerceIn(0f, 1f)
    val inverse = 1f - t
    val side = if (coinIndex % 2 == 0) 1f else -1f
    val indexSpread = coinIndex.coerceAtLeast(0)
    val control1X = startX + viewportWidth * side * (0.12f + indexSpread * 0.008f)
    val control2X = endX - viewportWidth * side * (0.08f + indexSpread * 0.006f)
    val control1Y = startY + viewportHeight * (0.14f + indexSpread * 0.004f)
    val control2Y = endY + viewportHeight * (0.11f + indexSpread * 0.003f)
    fun cubic(start: Float, first: Float, second: Float, end: Float): Float =
        inverse * inverse * inverse * start +
            3f * inverse * inverse * t * first +
            3f * inverse * t * t * second +
            t * t * t * end

    val depth = sin(Math.PI.toFloat() * t).coerceIn(0f, 1f)
    return VictoryCoinFlightPoint(
        x = cubic(startX, control1X, control2X, endX) +
            side * depth * viewportWidth * (0.018f + indexSpread * 0.002f),
        y = cubic(startY, control1Y, control2Y, endY) +
            depth * viewportHeight * (0.035f + indexSpread * 0.004f),
        depth = depth
    )
}

internal fun victoryRewardAnimationStep(delta: Float): Float =
    delta.coerceIn(0f, VICTORY_REWARD_MAX_FRAME_STEP)

internal fun victoryPopupSourceRect(
    popup: UiBounds,
    x: Float,
    yFromTop: Float,
    width: Float,
    height: Float
): UiBounds {
    val unit = popup.width / VICTORY_POPUP_ART_WIDTH
    return UiBounds(
        popup.left + x * unit,
        popup.top - (yFromTop + height) * unit,
        width * unit,
        height * unit
    )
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
