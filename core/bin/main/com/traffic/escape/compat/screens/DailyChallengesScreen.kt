package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.ads.AdManager
import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.ads.asAdManager
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.DailyAdBonusStatus
import com.traffic.escape.compat.data.DailyChallengeDay
import com.traffic.escape.compat.data.DailyChallengeProgress
import com.traffic.escape.compat.data.DailyChallengeRepository
import com.traffic.escape.compat.notifications.LocalNotificationGateway
import com.traffic.escape.compat.notifications.NoOpLocalNotificationGateway
import com.traffic.escape.compat.notifications.toLocalNotificationProgress
import com.traffic.escape.compat.data.DailyClaimStatus
import com.traffic.escape.compat.data.DailyChallengeType
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiHomeButtonStyle
import kotlin.math.max
import kotlin.math.min
import java.text.NumberFormat
import java.util.Locale

internal data class DailyChallengeRowBounds(
    val card: UiBounds,
    val icon: UiBounds,
    val leftSeparator: UiBounds,
    val title: UiBounds,
    val progressText: UiBounds,
    val progressBar: UiBounds,
    val rewardIcon: UiBounds,
    val rewardAmount: UiBounds,
    val rewardLabel: UiBounds,
    val rightSeparator: UiBounds,
    val claim: UiBounds,
    val claimTouch: UiBounds
)

internal data class DailyChallengeScreenLayout(
    val titleBadge: UiBounds,
    val calendar: UiBounds,
    val topBack: UiBounds,
    val topBackTouch: UiBounds,
    val coinBalance: UiBounds,
    val coinIcon: UiBounds,
    val coinPlus: UiBounds,
    val coinText: UiBounds,
    val streak: UiBounds,
    val streakFlame: UiBounds,
    val streakText: UiBounds,
    val streakInfo: UiBounds,
    val streakInfoTouch: UiBounds,
    val milestoneTrack: UiBounds,
    val milestoneGifts: List<UiBounds>,
    val milestoneLabels: List<UiBounds>,
    val rows: List<DailyChallengeRowBounds>,
    val adBonus: UiBounds,
    val adBonusTouch: UiBounds,
    val adGift: UiBounds,
    val adLabel: UiBounds,
    val back: UiBounds,
    val backTouch: UiBounds,
    val message: UiBounds
)

internal data class DailyChallengeRowDisplay(
    val progressLabel: String,
    val rewardAmount: String,
    val rewardLabel: String,
    val claimLabel: String,
    val progressFraction: Float,
    val claimEnabled: Boolean,
    val claimVisualState: DailyChallengeClaimVisualState
)

internal enum class DailyChallengeClaimVisualState {
    IN_PROGRESS,
    READY,
    CLAIMED
}

internal enum class DailyStreakMilestoneVisualState {
    CLAIMED,
    REACHED,
    LOCKED
}

internal fun dailyStreakMilestoneVisualState(
    streakCount: Int,
    milestone: Int,
    rewardClaimed: Boolean = false
): DailyStreakMilestoneVisualState {
    require(streakCount >= 0 && milestone > 0)
    return when {
        streakCount < milestone -> DailyStreakMilestoneVisualState.LOCKED
        rewardClaimed -> DailyStreakMilestoneVisualState.CLAIMED
        else -> DailyStreakMilestoneVisualState.REACHED
    }
}

internal fun dailyChallengeRowDisplay(challenge: DailyChallengeProgress): DailyChallengeRowDisplay {
    val target = challenge.definition.target
    val progress = challenge.progress.coerceIn(0, target)
    val claimEnabled = challenge.complete && !challenge.claimed
    val claimVisualState = when {
        challenge.claimed -> DailyChallengeClaimVisualState.CLAIMED
        claimEnabled -> DailyChallengeClaimVisualState.READY
        else -> DailyChallengeClaimVisualState.IN_PROGRESS
    }
    return DailyChallengeRowDisplay(
        progressLabel = "PROGRESS: $progress / $target",
        rewardAmount = "+${challenge.definition.rewardCoins}",
        rewardLabel = "COINS",
        claimLabel = when {
            claimVisualState == DailyChallengeClaimVisualState.CLAIMED -> "CLAIMED"
            claimVisualState == DailyChallengeClaimVisualState.READY -> "CLAIM"
            else -> "IN PROGRESS"
        },
        progressFraction = progress.toFloat() / target,
        claimEnabled = claimEnabled,
        claimVisualState = claimVisualState
    )
}

internal fun wrapDailyChallengeText(
    text: String,
    maxCharacters: Int,
    preferredBreaksBefore: Set<String> = emptySet()
): String {
    val words = text.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (words.isEmpty()) return ""
    val lines = mutableListOf<String>()
    var line = ""
    words.forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        val preferredBreak = preferredBreaksBefore.any { it.equals(word, ignoreCase = true) }
        if (line.isNotEmpty() && (preferredBreak || candidate.length > maxCharacters)) {
            lines += line
            line = word
        } else {
            line = candidate
        }
    }
    if (line.isNotEmpty()) lines += line
    return lines.joinToString("\n")
}

internal fun dailyChallengeTitleText(
    type: DailyChallengeType,
    description: String,
    maxCharacters: Int
): String = if (type == DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION) {
    listOf("COMPLETE A LEVEL", "NO BLOCKED MOVES", "OR ROLLBACKS").joinToString("\n")
} else {
    wrapDailyChallengeText(description.uppercase(Locale.ROOT), maxCharacters)
}

internal fun dailyAdBonusButtonLabel(
    day: DailyChallengeDay,
    canClaimAdBonus: Boolean,
    adAvailability: RewardedAdAvailability,
    isDummy: Boolean,
    bonusCoins: Int
): String = when {
    day.adBonusClaimed -> "BONUS CLAIMED"
    !canClaimAdBonus && day.challenges.any { it.complete && !it.claimed } ->
        "CLAIM REWARD FIRST"
    !canClaimAdBonus -> "CLAIM A CHALLENGE FIRST"
    adAvailability == RewardedAdAvailability.READY && isDummy ->
        "BONUS +$bonusCoins COINS"
    adAvailability == RewardedAdAvailability.READY -> if (day.adBonusClaimsRemaining == 1) {
        "WATCH AD +$bonusCoins"
    } else {
        "WATCH x${day.adBonusClaimsRemaining} +$bonusCoins"
    }
    adAvailability == RewardedAdAvailability.LOADING -> "LOADING AD..."
    adAvailability == RewardedAdAvailability.DISABLED -> "ADS DISABLED"
    else -> "AD UNAVAILABLE"
}

private fun ScreenUi.drawRaisedDailyText(
    text: String,
    centerX: Float,
    baselineY: Float,
    color: Color,
    fontScale: Float,
    maxWidth: Float,
    maxHeight: Float,
    bold: Boolean = true,
    leftAligned: Boolean = false
) {
    val shadowOffset = max(0.75f, viewport.unitsPerPixel * 1.5f)
    drawText(
        text,
        centerX,
        baselineY - shadowOffset,
        color = Color.valueOf("06182F"),
        fontScale = fontScale,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        bold = bold,
        leftAligned = leftAligned
    )
    drawText(
        text,
        centerX,
        baselineY,
        color = color,
        fontScale = fontScale,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        bold = bold,
        leftAligned = leftAligned
    )
}

private fun ScreenUi.drawRaisedDailyTextCentered(
    text: String,
    bounds: UiBounds,
    color: Color,
    fontScale: Float,
    maxWidth: Float = bounds.width,
    maxHeight: Float = bounds.height,
    bold: Boolean = true,
    leftAligned: Boolean = false
) {
    val shadowOffset = max(0.75f, viewport.unitsPerPixel * 1.5f)
    drawTextCenteredInBounds(
        text,
        bounds.copy(bottom = bounds.bottom - shadowOffset),
        color = Color.valueOf("06182F"),
        fontScale = fontScale,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        bold = bold,
        leftAligned = leftAligned
    )
    drawTextCenteredInBounds(
        text,
        bounds,
        color = color,
        fontScale = fontScale,
        maxWidth = maxWidth,
        maxHeight = maxHeight,
        bold = bold,
        leftAligned = leftAligned
    )
}

internal fun dailyChallengeScreenLayout(
    width: Float,
    height: Float,
    challengeCount: Int,
    minimumTouchTarget: Float = MIN_UI_TOUCH_TARGET
): DailyChallengeScreenLayout {
    require(width > 0f && height > 0f && challengeCount > 0)
    require(minimumTouchTarget > 0f)
    val scale = min(width / 972f, height / 1619f)
    val offsetX = (width - 972f * scale) / 2f
    val offsetY = (height - 1619f * scale) / 2f
    fun fromTop(left: Float, top: Float, itemWidth: Float, itemHeight: Float) =
        UiBounds(
            offsetX + left * scale,
            offsetY + 1619f * scale - (top + itemHeight) * scale,
            itemWidth * scale,
            itemHeight * scale
        )
    fun hitTarget(bounds: UiBounds): UiBounds {
        val targetWidth = max(bounds.width, minimumTouchTarget).coerceAtMost(width)
        val targetHeight = max(bounds.height, minimumTouchTarget).coerceAtMost(height)
        val left = (bounds.left + bounds.width / 2f - targetWidth / 2f)
            .coerceIn(0f, width - targetWidth)
        val bottom = (bounds.bottom + bounds.height / 2f - targetHeight / 2f)
            .coerceIn(0f, height - targetHeight)
        return UiBounds(left, bottom, targetWidth, targetHeight)
    }

    val topBack = fromTop(32f, 34f, 117f, 82f)
    val topBackTouch = hitTarget(topBack)
    val coinBalance = fromTop(588f, 32f, 358f, 72f)
    val coinIcon = fromTop(597f, 39f, 48f, 47f)
    val coinPlus = fromTop(891f, 39f, 48f, 47f)
    val coinText = fromTop(655f, 39f, 225f, 47f)
    val titleBadge = fromTop(201f, 112f, 570f, 188f)
    val calendar = fromTop(428f, 2f, 106f, 104f)
    val streak = fromTop(189f, 307f, 589f, 79f)
    val streakFlame = fromTop(184f, 282f, 93f, 101f)
    val streakInfo = fromTop(713f, 318f, 45f, 46f)
    val streakText = fromTop(286f, 319f, 424f, 49f)
    val streakInfoTouch = hitTarget(streakInfo)
    val milestoneTrack = fromTop(36f, 393f, 898f, 190f)
    val milestoneCenters = listOf(183f, 383f, 584f, 789f)
    val milestoneGifts = milestoneCenters.mapIndexed { index, centerX ->
        val size = if (index < 2) 94f else 96f
        fromTop(centerX - size / 2f, 402f, size, 84f)
    }
    val milestoneLabels = milestoneCenters.map { centerX ->
        fromTop(centerX - 64f, 486f, 128f, 94f)
    }
    val footerAd = fromTop(22f, 1411f, 499f, 133f)
    val footerBack = fromTop(546f, 1411f, 398f, 133f)
    val footerGift = fromTop(48f, 1433f, 82f, 82f)
    val footerLabel = fromTop(133f, 1422f, 365f, 102f)
    val footerTop = 1411f
    val message = fromTop(28f, 1350f, 916f, footerTop - 1350f - 8f)
    val cardPositions = if (challengeCount == 4) {
        listOf(597f, 785f, 973f, 1161f)
    } else {
        List(challengeCount) { index ->
            597f + (1161f - 597f) * index / (challengeCount - 1).coerceAtLeast(1)
        }
    }
    val rows = (0 until challengeCount).map { index ->
        val cardTop = cardPositions[index]
        val card = fromTop(27f, cardTop, 919f, 176f)
        val icon = fromTop(42f, cardTop + 28f, 112f, 120f)
        val separatorWidth = 4f
        val separatorHeight = 136f
        val leftSeparator = fromTop(193f, cardTop + 20f, separatorWidth, separatorHeight)
        val rightSeparator = fromTop(558f, cardTop + 20f, separatorWidth, separatorHeight)
        val textLeft = 203f
        val textWidth = 349f
        val claim = fromTop(707f, cardTop + 48f, 209f, 79f)
        DailyChallengeRowBounds(
            card = card,
            icon = icon,
            leftSeparator = leftSeparator,
            title = fromTop(textLeft, cardTop + 14f, textWidth, 97f),
            progressText = fromTop(textLeft, cardTop + 112f, textWidth, 28f),
            progressBar = fromTop(textLeft, cardTop + 144f, textWidth, 18f),
            rewardIcon = fromTop(600f, cardTop + 25f, 54f, 52f),
            rewardAmount = fromTop(572f, cardTop + 83f, 112f, 39f),
            rewardLabel = fromTop(572f, cardTop + 123f, 112f, 28f),
            rightSeparator = rightSeparator,
            claim = claim,
            claimTouch = hitTarget(claim)
        )
    }
    return DailyChallengeScreenLayout(
        titleBadge = titleBadge,
        calendar = calendar,
        topBack = topBack,
        topBackTouch = topBackTouch,
        coinBalance = coinBalance,
        coinIcon = coinIcon,
        coinPlus = coinPlus,
        coinText = coinText,
        streak = streak,
        streakFlame = streakFlame,
        streakText = streakText,
        streakInfo = streakInfo,
        streakInfoTouch = streakInfoTouch,
        milestoneTrack = milestoneTrack,
        milestoneGifts = milestoneGifts,
        milestoneLabels = milestoneLabels,
        rows = rows,
        adBonus = footerAd,
        adBonusTouch = hitTarget(footerAd),
        adGift = footerGift,
        adLabel = footerLabel,
        back = footerBack,
        backTouch = hitTarget(footerBack),
        message = message
    )
}

private fun ScreenUi.drawDailyClaimButton(
    bounds: UiBounds,
    state: DailyChallengeClaimVisualState
) {
    val buttonBounds = bounds
    val radius = buttonBounds.height / 2f
    val colors = when (state) {
        DailyChallengeClaimVisualState.READY -> listOf(
            "20510E", "865B00", "FFE35A", "56C531", "168F27"
        )
        DailyChallengeClaimVisualState.CLAIMED -> listOf(
            "253344", "556878", "C0CAD1", "82919D", "748391"
        )
        DailyChallengeClaimVisualState.IN_PROGRESS -> listOf(
            "1D3042", "465B6E", "92A5B5", "667C90", "596F83"
        )
    }
    fun inset(amount: Float) = UiBounds(
        buttonBounds.left + amount,
        buttonBounds.bottom + amount,
        buttonBounds.width - amount * 2f,
        buttonBounds.height - amount * 2f
    )
    drawSolidRoundedRect(
        buttonBounds.copy(bottom = buttonBounds.bottom - max(2f, buttonBounds.height * 0.06f)),
        Color.valueOf(colors[0]),
        radius
    )
    drawSolidRoundedRect(buttonBounds, Color.valueOf(colors[1]), radius)
    drawSolidRoundedRect(inset(2f), Color.valueOf(colors[2]), max(1f, radius - 2f))
    drawSolidRoundedRect(inset(5f), Color.valueOf(colors[3]), max(1f, radius - 5f))
    val face = inset(8f)
    drawSolidRoundedRect(face, Color.valueOf(colors[4]), max(1f, radius - 8f))
}

class DailyChallengesScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val challenges: DailyChallengeRepository,
    private val coinWallet: CoinWalletRepository,
    ads: DailyRewardAdsGateway,
    private val onBack: () -> Unit,
    uiSettings: UiSettingsRepository,
    private val localNotificationGateway: LocalNotificationGateway = NoOpLocalNotificationGateway
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private val adManager: AdManager = ads.asAdManager()
    private var message: String? = null

    private val layout: DailyChallengeScreenLayout
        get() {
            val (width, height) = screenSize()
            return dailyChallengeScreenLayout(
                width,
                height,
                challenges.today().challenges.size,
                minimumTouchTarget = 48f * Gdx.graphics.density
            )
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            val day = challenges.today()
            val actionableButtons = buildList {
                add(current.topBack to current.topBackTouch)
                add(current.streakInfo to current.streakInfoTouch)
                add(current.back to current.backTouch)
                current.rows.zip(day.challenges).forEach { (row, challenge) ->
                    if (dailyChallengeRowDisplay(challenge).claimEnabled) {
                        add(row.claim to row.claimTouch)
                    }
                }
                if (challenges.canClaimAdBonus() &&
                    adManager.availability(AdPlacement.DAILY_CHALLENGE_BONUS) ==
                        RewardedAdAvailability.READY
                ) {
                    add(current.adBonus to current.adBonusTouch)
                }
            }
            actionableButtons.firstOrNull { (_, hitBounds) ->
                ui.configuredButtonBounds(hitBounds).contains(point.x, point.y)
            }?.let { (bounds, hitBounds) ->
                pressButton(pointer, bounds, point.x, point.y, hitBounds)
            }
            return true
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            return buttonPressState.drag(pointer, point.x, point.y)
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val released = releaseButton(pointer, point.x, point.y)
            val current = layout
            val rowIndex = current.rows.indexOfFirst { it.claim == released }
            when {
                rowIndex >= 0 -> claimChallenge(challenges.today().challenges[rowIndex].definition.id)
                released == current.topBack || released == current.back -> onBack()
                released == current.streakInfo ->
                    message = "Claim a completed daily challenge each day to grow your streak."
                released == current.adBonus -> showAdBonus()
            }
            if (released != null) uiSettings.vibrateIfEnabled()
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        val current = layout
        val day = challenges.today()
        val balanceText = NumberFormat.getIntegerInstance(Locale.US).format(coinWallet.balance)
        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawFittedSpriteExact("daily_challenge_assets/title_daily_challenges.png", current.titleBadge)
        ui.drawFittedSpriteExact("daily_challenge_assets/calendar_icon.png", current.calendar)
        ui.drawFittedSpriteExact(
            "daily_challenge_assets/btn_back_arrow.png",
            current.topBack,
            pressed = buttonPressed(current.topBack)
        )
        ui.drawDailyChallengePanel(
            current.coinBalance,
            goldBorder = true,
            borderThickness = 4f
        )
        ui.drawFittedSpriteExact("daily_challenge_assets/coin_icon.png", current.coinIcon)
        ui.drawRaisedDailyTextCentered(
            "COINS $balanceText",
            current.coinText,
            color = Color.WHITE,
            fontScale = 0.88f,
            maxWidth = current.coinText.width,
            maxHeight = current.coinText.height,
            bold = true
        )
        ui.drawFittedSpriteExact("daily_challenge_assets/btn_plus.png", current.coinPlus)
        ui.registerAccessibleText("Coin balance: $balanceText coins", current.coinBalance)

        ui.drawDailyChallengePanel(current.streak, goldBorder = true)
        ui.drawFittedSpriteExact("daily_challenge_assets/flame_icon.png", current.streakFlame)
        ui.drawRaisedDailyTextCentered(
            "STREAK: ${day.streakCount} ${if (day.streakCount == 1) "DAY" else "DAYS"}",
            current.streakText,
            color = Color.WHITE,
            fontScale = 1.08f,
            maxWidth = current.streakText.width,
            maxHeight = current.streakText.height * 0.88f,
            bold = true
        )
        ui.drawFittedSpriteExact(
            "daily_challenge_assets/btn_info.png",
            current.streakInfo,
            pressed = buttonPressed(current.streakInfo)
        )
        ui.registerAccessibleText(
            "Current streak: ${day.streakCount} day${if (day.streakCount == 1) "" else "s"}.",
            current.streak
        )
        ui.registerAccessibleButton("Daily streak information", current.streakInfoTouch)
        ui.drawDailyChallengePanel(current.milestoneTrack)
        ui.drawSolidRoundedRect(
            UiBounds(
                current.milestoneTrack.left + current.milestoneTrack.width * 0.045f,
                current.milestoneTrack.bottom + current.milestoneTrack.height * 0.545f,
                current.milestoneTrack.width * 0.91f,
                max(4f, current.milestoneTrack.height * 0.075f)
            ),
            Color.valueOf("FFC72C")
        )
        val milestoneGiftPaths = listOf(
            "daily_challenge_assets/gift_blue.png",
            "daily_challenge_assets/gift_purple.png",
            "daily_challenge_assets/gift_orange.png",
            "daily_challenge_assets/gift_red.png"
        )
        val milestoneRewards = DailyChallengeRepository.STREAK_MILESTONE_REWARDS
        milestoneRewards.forEachIndexed { index, milestoneReward ->
            val milestone = milestoneReward.streakDays
            val milestoneState = dailyStreakMilestoneVisualState(
                day.streakCount,
                milestone,
                rewardClaimed = milestone in day.claimedStreakMilestoneDays
            )
            val statusLabel = when (milestoneState) {
                DailyStreakMilestoneVisualState.CLAIMED -> "DONE"
                DailyStreakMilestoneVisualState.REACHED -> "READY"
                DailyStreakMilestoneVisualState.LOCKED -> "LOCKED"
            }
            val gift = current.milestoneGifts[index]
            ui.drawFittedSpriteExact(
                milestoneGiftPaths[index],
                gift,
                tint = if (milestoneState == DailyStreakMilestoneVisualState.LOCKED) {
                    Color.valueOf("AAB8C8")
                } else {
                    Color.WHITE
                }
            )
            if (milestoneState != DailyStreakMilestoneVisualState.REACHED) {
                val badgeWidth = gift.width * 0.30f
                val badgeHeight = badgeWidth * 71f / 60f
                val badgePath = if (milestoneState == DailyStreakMilestoneVisualState.LOCKED) {
                    "ui/awards/indicator-locked.png"
                } else {
                    "ui/awards/indicator-claimed.png"
                }
                ui.drawFittedSpriteExact(
                    badgePath,
                    UiBounds(
                        gift.right - badgeWidth * 0.92f,
                        gift.top - badgeHeight * 0.90f,
                        badgeWidth,
                        badgeHeight
                    )
                )
            }
            val label = current.milestoneLabels[index]
            val centerX = label.left + label.width / 2f
            ui.drawRaisedDailyText(
                "$milestone DAY",
                centerX,
                label.bottom + label.height * 0.68f,
                color = Color.valueOf("FFF1C0"),
                fontScale = 0.72f,
                maxWidth = label.width - 8f,
                maxHeight = label.height * 0.28f,
                bold = true
            )
            ui.drawRaisedDailyText(
                "+${milestoneReward.rewardCoins} COINS",
                centerX,
                label.bottom + label.height * 0.30f,
                color = Color.valueOf("FFF1C0"),
                fontScale = 0.64f,
                maxWidth = label.width - 8f,
                maxHeight = label.height * 0.25f,
                bold = true
            )
            ui.registerAccessibleText(
                "$milestone days, ${milestoneReward.rewardCoins} coins, $statusLabel",
                label
            )
        }
        ui.registerAccessibleText(
            "Current streak: ${day.streakCount} days. Milestones: " +
                milestoneRewards.joinToString("; ") { milestoneReward ->
                    val milestone = milestoneReward.streakDays
                    val status = when (dailyStreakMilestoneVisualState(
                        day.streakCount,
                        milestone,
                        rewardClaimed = milestone in day.claimedStreakMilestoneDays
                    )) {
                        DailyStreakMilestoneVisualState.CLAIMED -> "claimed"
                        DailyStreakMilestoneVisualState.REACHED -> "reached"
                        DailyStreakMilestoneVisualState.LOCKED -> "locked"
                    }
                    "$milestone days: ${milestoneReward.rewardCoins} coins, $status"
                },
            current.milestoneTrack
        )

        day.challenges.forEachIndexed { index, challenge ->
            val row = current.rows[index]
            val display = dailyChallengeRowDisplay(challenge)
            ui.drawDailyChallengePanel(row.card, goldBorder = true)
            val iconPath = when (challenge.definition.type) {
                DailyChallengeType.LEVELS_COMPLETED -> "daily_challenge_assets/icon_clipboard.png"
                DailyChallengeType.VEHICLES_EXITED -> "daily_challenge_assets/icon_car_exit.png"
                DailyChallengeType.LEVEL_COMPLETED_WITHIN_TIME -> "daily_challenge_assets/icon_stopwatch.png"
                DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION -> "daily_challenge_assets/icon_cone.png"
            }
            ui.drawFittedSpriteExact(iconPath, row.icon)
            ui.drawFittedSpriteExact("ui/daily-challenges/challenge-separator.png", row.leftSeparator)
            ui.drawFittedSpriteExact("ui/daily-challenges/challenge-separator.png", row.rightSeparator)

            val maxTitleCharacters = (row.title.width / ui.viewport.worldWidth * 60f)
                .toInt()
                .coerceIn(14, 24)
            val title = dailyChallengeTitleText(
                type = challenge.definition.type,
                description = challenge.definition.description,
                maxCharacters = maxTitleCharacters
            )
            if (challenge.definition.type == DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION) {
                val titleWidth = min(
                    row.title.width,
                    row.rightSeparator.left - row.title.left - 6f
                )
                val titleArea = row.title.copy(
                    bottom = row.title.bottom + 5f,
                    height = row.title.height - 13f
                )
                val titleLines = title.lines()
                val lineHeight = titleArea.height / titleLines.size
                titleLines.forEachIndexed { lineIndex, line ->
                    ui.drawRaisedDailyTextCentered(
                        line,
                        titleArea.copy(
                            bottom = titleArea.bottom + (titleLines.size - lineIndex - 1) * lineHeight,
                            height = lineHeight
                        ),
                        color = Color.WHITE,
                        fontScale = 0.68f,
                        maxWidth = titleWidth,
                        maxHeight = lineHeight,
                        bold = true
                    )
                }
            } else {
                val titleArea = row.title.copy(
                    bottom = row.title.bottom + 5f,
                    height = row.title.height - 13f
                )
                ui.drawRaisedDailyTextCentered(
                    title,
                    titleArea,
                    color = Color.WHITE,
                    fontScale = 0.92f,
                    maxWidth = titleArea.width,
                    maxHeight = titleArea.height,
                    bold = true,
                    leftAligned = false
                )
            }
            ui.drawRaisedDailyTextCentered(
                display.progressLabel,
                row.progressText,
                color = Color.WHITE,
                fontScale = 0.68f,
                maxWidth = row.progressText.width,
                maxHeight = row.progressText.height,
                bold = true
            )
            ui.drawProgressBar(row.progressBar, display.progressFraction)

            ui.drawFittedSpriteExact("daily_challenge_assets/coin_icon.png", row.rewardIcon)
            ui.drawRaisedDailyTextCentered(
                display.rewardAmount,
                row.rewardAmount,
                color = Color.WHITE,
                fontScale = 0.72f,
                maxWidth = row.rewardAmount.width,
                maxHeight = row.rewardAmount.height,
                bold = true
            )
            ui.drawRaisedDailyTextCentered(
                display.rewardLabel,
                row.rewardLabel,
                color = Color.valueOf("BFEFFF"),
                fontScale = 0.58f,
                maxWidth = row.rewardLabel.width,
                maxHeight = row.rewardLabel.height,
                bold = true
            )

            val claimEnabled = display.claimEnabled
            ui.drawDailyClaimButton(
                pressedBounds(row.claim, buttonPressed(row.claim)),
                display.claimVisualState
            )
            ui.drawRaisedDailyTextCentered(
                display.claimLabel,
                row.claim,
                color = if (claimEnabled) Color.WHITE else Color.valueOf("E3EBF0"),
                fontScale = 0.76f,
                maxWidth = row.claim.width * 0.90f,
                maxHeight = row.claim.height,
                bold = true
            )

            val challengeState = when {
                challenge.claimed -> "claimed"
                challenge.complete -> "ready to claim"
                else -> "in progress"
            }
            ui.registerAccessibleText(
                "${challenge.definition.description}. Progress ${challenge.progress} of " +
                    "${challenge.definition.target}. Reward ${challenge.definition.rewardCoins} coins. " +
                    challengeState,
                row.card
            )
            ui.registerAccessibleButton(
                "${challenge.definition.description}: $challengeState",
                row.claimTouch,
                enabled = claimEnabled
            )
        }

        val adAvailability = adManager.availability(AdPlacement.DAILY_CHALLENGE_BONUS)
        val adAvailable = adAvailability == RewardedAdAvailability.READY
        val canClaimAdBonus = challenges.canClaimAdBonus()
        val adLabel = dailyAdBonusButtonLabel(
            day,
            canClaimAdBonus,
            adAvailability,
            adManager.isDummy,
            challenges.adBonusCoins
        )
        val adBonusEnabled = canClaimAdBonus && adAvailable && !day.adBonusClaimed
        ui.drawHomeButton(
            current.adBonus,
            "",
            UiHomeButtonStyle.PURPLE,
            pressed = buttonPressed(current.adBonus)
        )
        ui.drawFittedSpriteExact("daily_challenge_assets/gift_red.png", current.adGift)
        val adLabelLines = wrapDailyChallengeText(adLabel, 14).lines()
        val adLineStep = current.adLabel.height / (adLabelLines.size + 1)
        val adLabelCenterX = current.adLabel.left + current.adLabel.width / 2f
        adLabelLines.forEachIndexed { index, line ->
            val baselineY = current.adLabel.bottom + current.adLabel.height * 0.62f +
                ((adLabelLines.size - 1) / 2f - index) * adLineStep
            ui.drawRaisedDailyText(
                line,
                adLabelCenterX,
                baselineY,
                color = if (adBonusEnabled) Color.WHITE else Color.valueOf("E6DFF0"),
                fontScale = 1.08f,
                maxWidth = Float.MAX_VALUE,
                maxHeight = adLineStep * 0.9f,
                bold = true
            )
        }
        ui.drawFittedSpriteExact(
            "daily_challenge_assets/btn_back.png",
            current.back,
            pressed = buttonPressed(current.back)
        )
        ui.registerAccessibleButton(
            "Daily bonus: $adLabel",
            current.adBonusTouch,
            enabled = adBonusEnabled
        )
        ui.registerAccessibleButton("Back", current.topBackTouch)
        ui.registerAccessibleButton("Back", current.backTouch)

        val rollbackMessage = if (day.clockRollbackDetected) {
            "DEVICE DATE MOVED BACK; CHALLENGE DAY IS HELD"
        } else {
            null
        }
        val statusMessage = listOfNotNull(message, rollbackMessage).joinToString(" | ")
        if (statusMessage.isNotEmpty()) {
            ui.drawRaisedDailyText(
                wrapDailyChallengeText(statusMessage, 72),
                current.message.left + current.message.width / 2f,
                current.message.bottom + current.message.height * 0.22f,
                color = Color.WHITE,
                fontScale = 0.62f,
                maxWidth = current.message.width,
                maxHeight = current.message.height * 0.78f,
                bold = true
            )
        }
        ui.finishFrame(delta)
    }

    private fun pressedBounds(bounds: UiBounds, pressed: Boolean): UiBounds {
        if (!pressed) return bounds
        val scale = 0.97f
        val width = bounds.width * scale
        val height = bounds.height * scale
        return UiBounds(
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
    }

    private fun claimChallenge(challengeId: String) {
        val result = challenges.claim(challengeId)
        if (result.status == DailyClaimStatus.CLAIMED) playAudioCue(AudioCue.COIN_REWARD)
        val day = challenges.today()
        result.streakMilestonesAwarded.forEach { streakDays ->
            val rewardCoins = DailyChallengeRepository.STREAK_MILESTONE_REWARDS
                .first { it.streakDays == streakDays }
                .rewardCoins
            localNotificationGateway.notifyStreakMilestoneReached(
                "${day.localDate}-day-$streakDays",
                streakDays,
                rewardCoins
            )
        }
        localNotificationGateway.updateProgress(day.toLocalNotificationProgress())
        message = when (result.status) {
            DailyClaimStatus.CLAIMED -> if (result.streakCoinsAwarded > 0) {
                "+${result.coinsAwarded} challenge coins + ${result.streakCoinsAwarded} streak coins added"
            } else {
                "+${result.coinsAwarded} coins added"
            }
            DailyClaimStatus.ALREADY_CLAIMED -> if (result.streakCoinsAwarded > 0) {
                "Reward already claimed; +${result.streakCoinsAwarded} streak coins added"
            } else {
                "Reward already claimed"
            }
            DailyClaimStatus.OBJECTIVE_INCOMPLETE -> "Complete the objective to claim"
        }
    }

    private fun showAdBonus() {
        if (!challenges.canClaimAdBonus()) {
            message = "Claim a completed daily challenge first"
            return
        }
        val placement = AdPlacement.DAILY_CHALLENGE_BONUS
        message = when (adManager.availability(placement)) {
            RewardedAdAvailability.READY -> "Waiting for ad reward..."
            RewardedAdAvailability.LOADING -> "Ad is still loading"
            RewardedAdAvailability.UNAVAILABLE -> "Rewarded ad unavailable"
            RewardedAdAvailability.DISABLED -> "Ads are disabled"
        }
        if (adManager.availability(placement) != RewardedAdAvailability.READY) return

        adManager.showRewarded(placement) { result ->
            Gdx.app.postRunnable {
                message = when (result) {
                    RewardedAdResult.REWARDED -> when (challenges.claimAdBonus()) {
                        DailyAdBonusStatus.AWARDED -> {
                            playAudioCue(AudioCue.COIN_REWARD)
                            "+${challenges.adBonusCoins} bonus coins added"
                        }
                        DailyAdBonusStatus.ALREADY_CLAIMED -> "Today's ad bonus was already claimed"
                        DailyAdBonusStatus.CHALLENGE_NOT_CLAIMED -> "Claim a challenge before the ad bonus"
                    }
                    RewardedAdResult.CLOSED_WITHOUT_REWARD -> "Ad closed without a reward"
                    RewardedAdResult.UNAVAILABLE -> "Rewarded ad unavailable"
                    RewardedAdResult.FAILED -> "Ad failed; no coins were deducted"
                }
            }
        }
    }
}
