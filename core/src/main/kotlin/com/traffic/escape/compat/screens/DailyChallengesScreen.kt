package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.audio.AudioCue
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.DailyAdBonusStatus
import com.traffic.escape.compat.data.DailyChallengeProgress
import com.traffic.escape.compat.data.DailyChallengeRepository
import com.traffic.escape.compat.data.DailyClaimStatus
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
    val claim: UiBounds
)

internal data class DailyChallengeScreenLayout(
    val titleBadge: UiBounds,
    val calendar: UiBounds,
    val topBack: UiBounds,
    val coinBalance: UiBounds,
    val coinText: UiBounds,
    val streak: UiBounds,
    val streakInfo: UiBounds,
    val milestoneTrack: UiBounds,
    val rows: List<DailyChallengeRowBounds>,
    val adBonus: UiBounds,
    val adGift: UiBounds,
    val adLabel: UiBounds,
    val back: UiBounds,
    val message: UiBounds
)

internal data class DailyChallengeRowDisplay(
    val progressLabel: String,
    val rewardAmount: String,
    val rewardLabel: String,
    val claimLabel: String,
    val progressFraction: Float,
    val claimEnabled: Boolean
)

internal fun dailyChallengeRowDisplay(challenge: DailyChallengeProgress): DailyChallengeRowDisplay {
    val target = challenge.definition.target
    val progress = challenge.progress.coerceIn(0, target)
    val claimEnabled = challenge.complete && !challenge.claimed
    return DailyChallengeRowDisplay(
        progressLabel = "PROGRESS: $progress / $target",
        rewardAmount = "+${challenge.definition.rewardCoins}",
        rewardLabel = "COINS",
        claimLabel = when {
            challenge.claimed -> "CLAIMED"
            challenge.complete -> "CLAIM"
            else -> "IN PROGRESS"
        },
        progressFraction = progress.toFloat() / target,
        claimEnabled = claimEnabled
    )
}

internal fun wrapDailyChallengeText(text: String, maxCharacters: Int): String {
    val words = text.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (words.isEmpty()) return ""
    val lines = mutableListOf<String>()
    var line = ""
    words.forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (line.isNotEmpty() && candidate.length > maxCharacters) {
            lines += line
            line = word
        } else {
            line = candidate
        }
    }
    if (line.isNotEmpty()) lines += line
    return lines.joinToString("\n")
}

internal fun dailyChallengeScreenLayout(
    width: Float,
    height: Float,
    challengeCount: Int
): DailyChallengeScreenLayout {
    require(width > 0f && height > 0f && challengeCount > 0)
    fun fromTop(left: Float, top: Float, itemWidth: Float, itemHeight: Float) =
        UiBounds(left, height - top - itemHeight, itemWidth, itemHeight)

    val margin = max(8f, width * 0.03f)
    val topRowTop = max(8f, height * 0.012f)
    val topBackSize = min(width * 0.13f, 90f).coerceAtLeast(min(width * 0.15f, MIN_UI_TOUCH_TARGET))
    val coinWidth = min(width * 0.31f, 224f).coerceAtLeast(min(width * 0.42f, 120f))
    val coinHeight = min(width * 0.074f, 56f).coerceAtLeast(40f)
    val titleWidth = min(width * 0.64f, min(523f, height * 0.20f * 523f / 143f))
    val titleHeight = titleWidth * 143f / 523f
    val titleTop = max(height * 0.045f, topRowTop + coinHeight + 4f)
    val calendarHeight = min(titleHeight * 0.70f, 94f).coerceAtLeast(min(titleHeight, 44f))
    val calendarWidth = calendarHeight * 110f / 122f
    val coinBalance = fromTop(width - margin - coinWidth, topRowTop, coinWidth, coinHeight)
    val coinIconSize = coinHeight * 0.56f
    val coinIcon = UiBounds(
        coinBalance.left + coinHeight * 0.20f,
        coinBalance.bottom + (coinHeight - coinIconSize) / 2f,
        coinIconSize,
        coinIconSize
    )
    val coinText = UiBounds(
        coinBalance.left + coinWidth * 0.31f,
        coinBalance.bottom + coinHeight * 0.16f,
        coinWidth * 0.64f,
        coinHeight * 0.68f
    )
    val titleBadge = fromTop((width - titleWidth) / 2f, titleTop, titleWidth, titleHeight)
    val calendar = fromTop(
        (width - calendarWidth) / 2f,
        max(2f, topRowTop * 0.42f),
        calendarWidth,
        calendarHeight
    )
    val topBack = fromTop(margin, topRowTop, topBackSize, topBackSize)

    val streakTop = titleTop + titleHeight + max(8f, height * 0.008f)
    val streakHeight = max(48f, min(width * 0.12f, height * 0.055f))
    val streakWidth = min(width * 0.62f, 440f).coerceAtLeast(min(width * 0.80f, 250f))
    val streak = fromTop((width - streakWidth) / 2f, streakTop, streakWidth, streakHeight)
    val infoSize = min(streakHeight, max(48f, streakHeight * 0.56f))
    val streakInfo = UiBounds(
        streak.left + streak.width * 0.88f - infoSize / 2f,
        streak.bottom + (streak.height - infoSize) / 2f,
        infoSize,
        infoSize
    )

    val milestoneWidth = min(width * 0.92f, 525f)
    val milestoneHeight = milestoneWidth * 116f / 525f
    val milestoneTop = streakTop + streakHeight - max(4f, height * 0.004f)
    val milestoneTrack = fromTop(
        (width - milestoneWidth) / 2f,
        milestoneTop,
        milestoneWidth,
        milestoneHeight
    )
    val firstRowTop = milestoneTop + milestoneHeight + max(5f, height * 0.012f)

    val footerBottom = max(12f, height * 0.025f)
    val footerHeight = min(116f, max(48f, min(width * 0.15f, height * 0.073f)))
    val footerTotalWidth = min(width - margin * 2f, height)
    val footerGap = max(8f, min(width * 0.02f, height * 0.02f))
    val footerWidth = (footerTotalWidth - footerGap) / 2f
    val footerLeft = (width - footerTotalWidth) / 2f
    val adBonus = UiBounds(footerLeft, footerBottom, footerWidth, footerHeight)
    val back = UiBounds(footerLeft + footerWidth + footerGap, footerBottom, footerWidth, footerHeight)
    val adIconSize = min(footerHeight * 0.58f, footerWidth * 0.22f)
    val adGift = UiBounds(
        adBonus.left + footerWidth * 0.08f,
        adBonus.bottom + (footerHeight - adIconSize) / 2f,
        adIconSize,
        adIconSize
    )
    val adLabel = UiBounds(
        adBonus.left + footerWidth * 0.27f,
        adBonus.bottom + footerHeight * 0.12f,
        footerWidth * 0.69f,
        footerHeight * 0.76f
    )
    val footerTop = height - footerBottom - footerHeight
    val messageHeight = min(36f, max(20f, height * 0.022f))
    val messageGap = max(6f, height * 0.01f)
    val messageTop = footerTop - messageHeight - messageGap
    val rowGap = max(5f, height * 0.008f)
    val rowMessageGap = max(6f, height * 0.008f)
    val availableRowHeight =
        (messageTop - rowMessageGap - firstRowTop - rowGap * (challengeCount - 1)) / challengeCount
    require(availableRowHeight > 0f) { "Daily Challenges content does not fit the screen." }
    val targetRowHeight = min(height * 0.115f, width * 0.30f)
    val rowHeight = min(targetRowHeight, availableRowHeight)
        .coerceAtLeast(min(MIN_UI_TOUCH_TARGET, availableRowHeight))
    val cardWidth = width - margin * 2f
    val rows = (0 until challengeCount).map { index ->
        val card = fromTop(
            margin,
            firstRowTop + index * (rowHeight + rowGap),
            cardWidth,
            rowHeight
        )
        val iconSize = min(rowHeight * 0.50f, cardWidth * 0.16f)
            .coerceAtLeast(min(rowHeight * 0.56f, 36f))
        val icon = UiBounds(
            card.left + rowHeight * 0.09f,
            card.bottom + (rowHeight - iconSize) / 2f,
            iconSize,
            iconSize
        )
        val separatorWidth = max(2f, rowHeight * 0.014f)
        val separatorHeight = rowHeight * 0.72f
        val separatorBottom = card.bottom + (rowHeight - separatorHeight) / 2f
        val leftSeparator = UiBounds(
            icon.right + rowHeight * 0.055f,
            separatorBottom,
            separatorWidth,
            separatorHeight
        )
        val claimHeight = min(
            rowHeight * 0.72f,
            max(min(MIN_UI_TOUCH_TARGET, rowHeight), height * 0.047f)
        )
        val claimWidth = min(cardWidth * 0.27f, claimHeight * 2.32f)
            .coerceAtLeast(min(cardWidth, MIN_UI_TOUCH_TARGET))
        val claim = UiBounds(
            card.right - rowHeight * 0.07f - claimWidth,
            card.bottom + (rowHeight - claimHeight) / 2f,
            claimWidth,
            claimHeight
        )
        val rewardWidth = min(cardWidth * 0.13f, max(32f, rowHeight * 0.50f))
        val rewardLeft = claim.left - rowHeight * 0.06f - rewardWidth
        val rightSeparator = UiBounds(
            rewardLeft - rowHeight * 0.04f - separatorWidth,
            separatorBottom,
            separatorWidth,
            separatorHeight
        )
        val reward = UiBounds(rewardLeft, card.bottom, rewardWidth, rowHeight)
        val textLeft = leftSeparator.right + rowHeight * 0.055f
        val textWidth = (rightSeparator.left - textLeft - rowHeight * 0.055f).coerceAtLeast(1f)
        val rewardIconSize = min(rowHeight * 0.22f, rewardWidth * 0.60f)
        DailyChallengeRowBounds(
            card = card,
            icon = icon,
            leftSeparator = leftSeparator,
            title = UiBounds(
                textLeft,
                card.bottom + rowHeight * 0.46f,
                textWidth,
                rowHeight * 0.48f
            ),
            progressText = UiBounds(
                textLeft,
                card.bottom + rowHeight * 0.25f,
                textWidth,
                rowHeight * 0.17f
            ),
            progressBar = UiBounds(
                textLeft,
                card.bottom + rowHeight * 0.11f,
                textWidth,
                max(6f, rowHeight * 0.085f)
            ),
            rewardIcon = UiBounds(
                reward.left + (reward.width - rewardIconSize) / 2f,
                card.bottom + rowHeight * 0.59f,
                rewardIconSize,
                rewardIconSize
            ),
            rewardAmount = UiBounds(
                reward.left,
                card.bottom + rowHeight * 0.30f,
                reward.width,
                rowHeight * 0.17f
            ),
            rewardLabel = UiBounds(
                reward.left,
                card.bottom + rowHeight * 0.13f,
                reward.width,
                rowHeight * 0.15f
            ),
            rightSeparator = rightSeparator,
            claim = claim
        )
    }
    return DailyChallengeScreenLayout(
        titleBadge = titleBadge,
        calendar = calendar,
        topBack = topBack,
        coinBalance = coinBalance,
        coinText = coinText,
        streak = streak,
        streakInfo = streakInfo,
        milestoneTrack = milestoneTrack,
        rows = rows,
        adBonus = adBonus,
        adGift = adGift,
        adLabel = adLabel,
        back = back,
        message = fromTop(margin, messageTop, width - margin * 2f, messageHeight)
    )
}

class DailyChallengesScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val challenges: DailyChallengeRepository,
    private val coinWallet: CoinWalletRepository,
    private val ads: DailyRewardAdsGateway,
    private val onBack: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var message: String? = null

    private val layout: DailyChallengeScreenLayout
        get() {
            val (width, height) = screenSize()
            return dailyChallengeScreenLayout(width, height, challenges.today().challenges.size)
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            (current.rows.map { it.claim } + current.topBack + current.streakInfo +
                current.adBonus + current.back)
                .firstOrNull { buttonContains(it, point.x, point.y) }
                ?.let { pressButton(pointer, it, point.x, point.y) }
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
        ui.drawFittedSpriteExact("ui/daily-challenges/title-badge.png", current.titleBadge)
        ui.drawFittedSpriteExact("ui/daily-challenges/calendar-icon.png", current.calendar)
        ui.drawFittedSpriteExact(
            "ui/daily-challenges/top-back-button.png",
            current.topBack,
            pressed = buttonPressed(current.topBack)
        )
        ui.drawNinePatchSprite(
            "ui/daily-challenges/coin-balance-pill.png",
            current.coinBalance,
            leftInset = 70,
            rightInset = 22,
            topInset = 22,
            bottomInset = 22
        )
        ui.drawText(
            "COINS $balanceText",
            current.coinText.left + current.coinText.width / 2f,
            current.coinText.bottom + current.coinText.height * 0.28f,
            color = Color.valueOf("102D50"),
            fontScale = 0.76f,
            maxWidth = current.coinText.width,
            maxHeight = current.coinText.height * 0.72f,
            bold = true
        )
        ui.registerAccessibleText("Coin balance: $balanceText coins", current.coinBalance)

        ui.drawSprite("ui/daily-challenges/streak-frame.png", current.streak)
        ui.drawText(
            "STREAK: ${day.streakCount} ${if (day.streakCount == 1) "DAY" else "DAYS"}",
            current.streak.left + current.streak.width * 0.53f,
            current.streak.bottom + current.streak.height * 0.54f,
            color = Color.WHITE,
            fontScale = 0.86f,
            maxWidth = current.streak.width * 0.55f,
            maxHeight = current.streak.height * 0.40f,
            bold = true
        )
        ui.registerAccessibleText(
            "Current streak: ${day.streakCount} day${if (day.streakCount == 1) "" else "s"}.",
            current.streak
        )
        ui.registerAccessibleButton("Daily streak information", current.streakInfo)
        ui.drawFittedSpriteExact("ui/daily-challenges/milestone-track.png", current.milestoneTrack)
        ui.registerAccessibleText(
            "Streak milestone markers: 1, 3, 5, and 7 days. Current streak: ${day.streakCount} days.",
            current.milestoneTrack
        )

        day.challenges.forEachIndexed { index, challenge ->
            val row = current.rows[index]
            val display = dailyChallengeRowDisplay(challenge)
            ui.drawNinePatchSprite(
                "ui/daily-challenges/challenge-face.png",
                row.card,
                leftInset = 38,
                rightInset = 38,
                topInset = 20,
                bottomInset = 20
            )
            ui.drawNinePatchSprite(
                "ui/daily-challenges/challenge-frame.png",
                row.card,
                leftInset = 28,
                rightInset = 28,
                topInset = 14,
                bottomInset = 14
            )
            ui.drawFittedSpriteExact(
                challengeIconPath(challenge),
                row.icon
            )
            ui.drawSprite("ui/daily-challenges/challenge-separator.png", row.leftSeparator)
            ui.drawSprite("ui/daily-challenges/challenge-separator.png", row.rightSeparator)

            val maxTitleCharacters = (row.title.width / ui.viewport.worldWidth * 68f)
                .toInt()
                .coerceIn(14, 34)
            val title = wrapDailyChallengeText(
                challenge.definition.description.uppercase(Locale.ROOT),
                maxTitleCharacters
            )
            ui.drawText(
                title,
                row.title.left + row.title.width / 2f,
                row.title.bottom + row.title.height * 0.90f,
                color = Color.WHITE,
                fontScale = 0.72f,
                maxWidth = row.title.width,
                maxHeight = row.title.height * 0.92f,
                bold = true
            )
            ui.drawText(
                display.progressLabel,
                row.progressText.left + row.progressText.width / 2f,
                row.progressText.bottom + row.progressText.height * 0.18f,
                color = Color.valueOf("8FEAFF"),
                fontScale = 0.62f,
                maxWidth = row.progressText.width,
                maxHeight = row.progressText.height * 0.78f,
                bold = true
            )
            ui.drawSprite("ui/daily-challenges/progress-track.png", row.progressBar)
            val fillWidth = row.progressBar.width * display.progressFraction
            if (fillWidth > 0f) {
                ui.drawSprite(
                    "ui/daily-challenges/progress-fill.png",
                    row.progressBar.copy(width = fillWidth)
                )
            }

            ui.drawFittedSpriteExact("ui/icons/coin-icon.png", row.rewardIcon)
            ui.drawText(
                display.rewardAmount,
                row.rewardAmount.left + row.rewardAmount.width / 2f,
                row.rewardAmount.bottom + row.rewardAmount.height * 0.18f,
                color = Color.WHITE,
                fontScale = 0.68f,
                maxWidth = row.rewardAmount.width,
                maxHeight = row.rewardAmount.height * 0.78f,
                bold = true
            )
            ui.drawText(
                display.rewardLabel,
                row.rewardLabel.left + row.rewardLabel.width / 2f,
                row.rewardLabel.bottom + row.rewardLabel.height * 0.50f,
                color = Color.valueOf("BFEFFF"),
                fontScale = 0.54f,
                maxWidth = row.rewardLabel.width,
                maxHeight = row.rewardLabel.height * 0.78f,
                bold = true
            )

            val claimEnabled = display.claimEnabled
            val claimTint = if (claimEnabled) Color.WHITE else Color.valueOf("B8C6B8")
            ui.drawNinePatchSprite(
                "ui/daily-challenges/claim-button.png",
                pressedBounds(row.claim, buttonPressed(row.claim)),
                leftInset = 25,
                rightInset = 25,
                topInset = 18,
                bottomInset = 18,
                tint = claimTint
            )
            ui.drawText(
                display.claimLabel,
                row.claim.left + row.claim.width / 2f,
                row.claim.bottom + row.claim.height * 0.37f,
                color = if (claimEnabled) Color.WHITE else Color.valueOf("ECF3ED"),
                fontScale = 0.68f,
                maxWidth = row.claim.width * 0.82f,
                maxHeight = row.claim.height * 0.50f,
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
                row.claim,
                enabled = claimEnabled
            )
        }

        val adAvailable = ads.availability() == RewardedAdAvailability.READY
        val canClaimAdBonus = challenges.canClaimAdBonus()
        val adLabel = when {
            day.adBonusClaimed -> "BONUS CLAIMED"
            !canClaimAdBonus -> "CLAIM A CHALLENGE FIRST"
            adAvailable -> if (day.adBonusClaimsRemaining == 1) {
                "WATCH AD  +${challenges.adBonusCoins}"
            } else {
                "WATCH x${day.adBonusClaimsRemaining}  +${challenges.adBonusCoins}"
            }
            ads.availability() == RewardedAdAvailability.LOADING -> "LOADING AD..."
            ads.availability() == RewardedAdAvailability.DISABLED -> "ADS DISABLED"
            else -> "AD UNAVAILABLE"
        }
        ui.drawHomeButton(
            current.adBonus,
            "",
            UiHomeButtonStyle.PURPLE,
            pressed = buttonPressed(current.adBonus)
        )
        ui.drawFittedSpriteExact("ui/daily-challenges/footer-gift.png", current.adGift)
        val maxAdLabelCharacters = (current.adLabel.width / ui.viewport.worldWidth * 70f)
            .toInt()
            .coerceIn(12, 30)
        ui.drawText(
            wrapDailyChallengeText(adLabel, maxAdLabelCharacters),
            current.adLabel.left + current.adLabel.width / 2f,
            current.adLabel.bottom + current.adLabel.height * 0.61f,
            color = Color.WHITE,
            fontScale = 0.75f,
            maxWidth = current.adLabel.width,
            maxHeight = current.adLabel.height * 0.72f,
            bold = true
        )
        ui.drawFittedSpriteExact(
            "ui/daily-challenges/footer-back.png",
            current.back,
            pressed = buttonPressed(current.back)
        )
        ui.registerAccessibleButton("Optional rewarded ad: $adLabel", current.adBonus, enabled = canClaimAdBonus &&
            !day.adBonusClaimed && adAvailable)
        ui.registerAccessibleButton("Back", current.topBack)
        ui.registerAccessibleButton("Back", current.back)

        val rollbackMessage = if (day.clockRollbackDetected) {
            "DEVICE DATE MOVED BACK; CHALLENGE DAY IS HELD"
        } else {
            null
        }
        val statusMessage = listOfNotNull(message, rollbackMessage).joinToString(" | ")
        if (statusMessage.isNotEmpty()) {
            ui.drawText(
                statusMessage,
                current.message.left + current.message.width / 2f,
                current.message.bottom + current.message.height * 0.24f,
                color = Color.WHITE,
                fontScale = 0.60f,
                maxWidth = current.message.width,
                maxHeight = current.message.height * 0.78f,
                bold = true
            )
        }
        ui.finishFrame(delta)
    }

    private fun challengeIconPath(challenge: DailyChallengeProgress): String =
        when (challenge.definition.type) {
            com.traffic.escape.compat.data.DailyChallengeType.LEVELS_COMPLETED ->
                "ui/daily-challenges/challenge-levels.png"
            com.traffic.escape.compat.data.DailyChallengeType.VEHICLES_EXITED ->
                "ui/daily-challenges/challenge-vehicles.png"
            com.traffic.escape.compat.data.DailyChallengeType.LEVEL_COMPLETED_WITHIN_TIME ->
                "ui/daily-challenges/challenge-time.png"
            com.traffic.escape.compat.data.DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION ->
                "ui/daily-challenges/challenge-clear.png"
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
        message = when (result.status) {
            DailyClaimStatus.CLAIMED -> "+${result.coinsAwarded} coins added"
            DailyClaimStatus.ALREADY_CLAIMED -> "Reward already claimed"
            DailyClaimStatus.OBJECTIVE_INCOMPLETE -> "Complete the objective to claim"
        }
    }

    private fun showAdBonus() {
        if (!challenges.canClaimAdBonus()) {
            message = "Claim a completed daily challenge first"
            return
        }
        message = when (ads.availability()) {
            RewardedAdAvailability.READY -> "Waiting for ad reward..."
            RewardedAdAvailability.LOADING -> "Ad is still loading"
            RewardedAdAvailability.UNAVAILABLE -> "Rewarded ad unavailable"
            RewardedAdAvailability.DISABLED -> "Ads are disabled"
        }
        if (ads.availability() != RewardedAdAvailability.READY) return

        ads.showDailyReward { result ->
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
