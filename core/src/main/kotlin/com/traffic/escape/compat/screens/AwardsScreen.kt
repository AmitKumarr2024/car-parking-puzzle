package com.traffic.escape.compat.screens

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.data.AchievementProgress
import com.traffic.escape.compat.data.AchievementRepository
import com.traffic.escape.compat.data.AchievementType
import com.traffic.escape.compat.data.DailyChallengeRepository
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import kotlin.math.max
import kotlin.math.min

internal const val AWARDS_PER_PAGE = 5
private const val AWARDS_LOGO_ASPECT = 275f / 153f
private const val AWARDS_STAT_CARD_ASPECT = 3.55f

internal data class AwardsScreenLayout(
    val headerLogo: UiBounds,
    val backButton: UiBounds,
    val statisticCards: List<UiBounds>,
    val achievementPanel: UiBounds,
    val achievementRows: List<UiBounds>,
    val pageIndicatorY: Float,
    val previous: UiBounds,
    val next: UiBounds,
    val back: UiBounds
)

internal data class AwardsProgressLayout(
    val lockIcon: UiBounds,
    val progressLabel: UiBounds,
    val progressBar: UiBounds
)

internal fun awardsProgressLayout(row: UiBounds): AwardsProgressLayout {
    require(row.width > 0f && row.height > 0f)

    val columnLeft = row.left + row.width * 0.72f
    val columnWidth = row.width * 0.26f
    val centerX = columnLeft + columnWidth / 2f
    val lockWidth = min(row.height * 0.34f, row.width * 0.08f)
    val progressBarHeight = row.height * 0.24f
    return AwardsProgressLayout(
        lockIcon = UiBounds(
            centerX - lockWidth / 2f,
            row.bottom + row.height * 0.58f,
            lockWidth,
            row.height * 0.32f
        ),
        progressLabel = UiBounds(
            columnLeft,
            row.bottom + row.height * 0.31f,
            columnWidth,
            row.height * 0.22f
        ),
        progressBar = UiBounds(
            columnLeft,
            row.bottom + row.height * 0.035f,
            columnWidth,
            progressBarHeight
        )
    )
}

internal fun awardsScreenLayout(
    width: Float,
    height: Float,
    rowCount: Int
): AwardsScreenLayout {
    require(width > 0f && height > 0f)
    require(rowCount in 1..AWARDS_PER_PAGE)

    val contentWidth = min(width, height * 0.58f)
    val contentLeft = (width - contentWidth) / 2f
    val sideMargin = max(8f, contentWidth * 0.035f)
    val topSafeArea = max(8f, height * 0.025f)
    val logoWidth = min(contentWidth * 0.42f, height * 0.18f * AWARDS_LOGO_ASPECT)
    val logoHeight = logoWidth / AWARDS_LOGO_ASPECT
    val logoBottom = height - topSafeArea - logoHeight
    val headerLogo = UiBounds(
        (width - logoWidth) / 2f,
        logoBottom,
        logoWidth,
        logoHeight
    )
    val backSize = max(MIN_UI_TOUCH_TARGET, min(contentWidth * 0.14f, height * 0.08f))
    val backButton = UiBounds(
        contentLeft + sideMargin,
        height - topSafeArea - backSize,
        backSize,
        backSize
    )

    val statisticGapX = max(5f, contentWidth * 0.02f)
    val statisticWidth = (contentWidth - sideMargin * 2f - statisticGapX) / 2f
    val statisticHeight = max(30f, min(statisticWidth / AWARDS_STAT_CARD_ASPECT, height * 0.075f))
    val statisticGapY = max(6f, height * 0.012f)
    val statisticsTop = min(
        height * 0.88f,
        logoBottom - max(8f, height * 0.015f)
    )
    val statistics = List(6) { index ->
        val column = index % 2
        val row = index / 2
        UiBounds(
            contentLeft + sideMargin + column * (statisticWidth + statisticGapX),
            statisticsTop - statisticHeight - row * (statisticHeight + statisticGapY),
            statisticWidth,
            statisticHeight
        )
    }

    val footerBottom = max(8f, height * 0.035f)
    val footerHeight = max(MIN_UI_TOUCH_TARGET, min(contentWidth * 0.12f, height * 0.09f))
    val footerGap = max(4f, contentWidth * 0.02f)
    val footerWidth = (contentWidth - sideMargin * 2f - footerGap * 2f) / 3f
    val previous = UiBounds(contentLeft + sideMargin, footerBottom, footerWidth, footerHeight)
    val back = UiBounds(
        previous.right + footerGap,
        footerBottom,
        footerWidth,
        footerHeight
    )
    val next = UiBounds(
        back.right + footerGap,
        footerBottom,
        footerWidth,
        footerHeight
    )

    val footerTop = footerBottom + footerHeight
    val panelBottom = max(8f, footerBottom - max(6f, height * 0.012f))
    val pageIndicatorY = footerTop + max(9f, height * 0.014f)
    val rowsBottom = pageIndicatorY + max(8f, height * 0.013f)
    val panelTop = statistics.last().bottom - max(8f, height * 0.014f)
    val panelPadding = max(8f, contentWidth * 0.025f)
    val rowGap = max(5f, height * 0.01f)
    val availableRowHeight = (
        panelTop - rowsBottom - panelPadding * 2f - rowGap * (rowCount - 1)
        ) / rowCount
    val rowHeight = availableRowHeight.coerceAtLeast(0f)
    val panel = UiBounds(
        contentLeft + sideMargin,
        panelBottom,
        contentWidth - sideMargin * 2f,
        panelTop - panelBottom
    )
    val rows = List(rowCount) { index ->
        UiBounds(
            panel.left + panelPadding,
            panelTop - panelPadding - rowHeight - index * (rowHeight + rowGap),
            panel.width - panelPadding * 2f,
            rowHeight
        )
    }

    return AwardsScreenLayout(
        headerLogo = headerLogo,
        backButton = backButton,
        statisticCards = statistics,
        achievementPanel = panel,
        achievementRows = rows,
        pageIndicatorY = pageIndicatorY,
        previous = previous,
        next = next,
        back = back
    )
}

class AwardsScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val achievements: AchievementRepository,
    private val dailyChallenges: DailyChallengeRepository,
    private val totalStars: Int,
    private val campaignLevelCount: Int,
    private val onBack: () -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var page = 0
    private var cachedLayoutWidth = Float.NaN
    private var cachedLayoutHeight = Float.NaN
    private var cachedLayoutRows = 0
    private var cachedLayout: AwardsScreenLayout? = null
    private val achievementCount = achievements.achievements.size
    private val pageCount = (achievementCount + AWARDS_PER_PAGE - 1) / AWARDS_PER_PAGE
    private val achievementTitles = achievements.achievements.associate {
        it.definition.id to it.definition.title.uppercase()
    }

    private val layout: AwardsScreenLayout
        get() {
            val width = ui.viewport.worldWidth
            val height = ui.viewport.worldHeight
            val rowCount = min(
                AWARDS_PER_PAGE,
                achievementCount - page * AWARDS_PER_PAGE
            ).coerceAtLeast(1)
            if (
                cachedLayout == null ||
                cachedLayoutWidth != width ||
                cachedLayoutHeight != height ||
                cachedLayoutRows != rowCount
            ) {
                cachedLayout = awardsScreenLayout(width, height, rowCount)
                cachedLayoutWidth = width
                cachedLayoutHeight = height
                cachedLayoutRows = rowCount
            }
            return checkNotNull(cachedLayout)
        }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = layout
            listOf(current.previous, current.next, current.back, current.backButton)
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
            when (released) {
                current.previous -> page = (page - 1).coerceAtLeast(0)
                current.next -> page = (page + 1).coerceAtMost(pageCount - 1)
                current.back, current.backButton -> onBack()
            }
            if (released != null) uiSettings.vibrateIfEnabled()
            return true
        }

        override fun keyDown(keycode: Int): Boolean {
            if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                onBack()
                return true
            }
            return false
        }
    }

    override fun render(delta: Float) {
        val current = layout
        val statistics = achievements.statistics
        val bestTime = statistics.bestCompletionTimes.values.minOrNull()
        val streak = dailyChallenges.today().streakCount

        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawAwardsContainer(current.achievementPanel)
        ui.drawFittedSpriteExact(AWARDS_HEADER_PATH, current.headerLogo)
        ui.drawFittedSpriteExact(
            AWARDS_TOP_BACK_PATH,
            current.backButton,
            pressed = buttonPressed(current.backButton)
        )

        val maximumStars = campaignLevelCount * LevelProgressRepository.MAX_STARS
        val statisticValues = listOf(
            "${statistics.completedLevels}/$campaignLevelCount",
            "$totalStars/$maximumStars",
            formatDuration(statistics.totalPlayTimeMillis),
            bestTime?.let(::formatDuration) ?: "--",
            statistics.totalMoves.toString(),
            "$streak DAY${if (streak == 1) "" else "S"}"
        )
        statisticValues.forEachIndexed { index, value ->
            drawStatistic(
                current.statisticCards[index],
                STATISTIC_LABELS[index],
                value,
                STATISTIC_ICON_PATHS[index]
            )
        }

        val all = achievements.achievements
        val firstVisible = page * AWARDS_PER_PAGE
        val visibleCount = min(AWARDS_PER_PAGE, all.size - firstVisible)
        repeat(visibleCount) { index ->
            drawAchievement(current.achievementRows[index], all[firstVisible + index])
        }

        ui.drawText(
            "${page + 1} / $pageCount",
            current.achievementPanel.left + current.achievementPanel.width / 2f,
            current.pageIndicatorY,
            Color.WHITE,
            0.85f,
            current.achievementPanel.width * 0.5f,
            maxHeight = current.achievementPanel.height * 0.08f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        ui.drawFittedSpriteExact(
            AWARDS_PREVIOUS_PATH,
            current.previous,
            pressed = buttonPressed(current.previous)
        )
        ui.drawFittedSpriteExact(
            AWARDS_BACK_PATH,
            current.back,
            pressed = buttonPressed(current.back)
        )
        ui.drawFittedSpriteExact(
            AWARDS_NEXT_PATH,
            current.next,
            pressed = buttonPressed(current.next)
        )
        val statLabels = listOf(
            "Levels completed: ${statistics.completedLevels} of $campaignLevelCount",
            "Total stars: $totalStars of $maximumStars",
            "Total play time: ${formatDuration(statistics.totalPlayTimeMillis)}",
            "Best completion time: ${bestTime?.let(::formatDuration) ?: "not recorded"}",
            "Total moves: ${statistics.totalMoves}",
            "Daily streak: ${streak} day${if (streak == 1) "" else "s"}"
        )
        current.statisticCards.forEachIndexed { index, bounds ->
            ui.registerAccessibleText(statLabels[index], bounds)
        }
        repeat(visibleCount) { index ->
            val achievement = all[firstVisible + index]
            val progress = achievement.current.coerceAtMost(achievement.definition.target)
            ui.registerAccessibleText(
                "${achievement.definition.title}. ${achievement.definition.description}. " +
                    if (achievement.unlocked) {
                        "Unlocked."
                    } else {
                        "Progress $progress of ${achievement.definition.target}."
                    },
                current.achievementRows[index]
            )
        }
        ui.registerAccessibleButton("Back to Home", current.backButton)
        ui.registerAccessibleButton("Back to Home", current.back)
        ui.registerAccessibleButton("Previous awards page", current.previous, enabled = page > 0)
        ui.registerAccessibleButton(
            "Next awards page",
            current.next,
            enabled = page < pageCount - 1
        )
        ui.finishFrame(delta)
    }

    private fun drawStatistic(
        bounds: UiBounds,
        label: String,
        value: String,
        iconPath: String
    ) {
        ui.drawAwardsStatisticCard(bounds)
        val iconSize = min(bounds.height * 0.58f, bounds.width * 0.22f)
        ui.drawFittedSpriteExact(
            iconPath,
            UiBounds(
                bounds.left + bounds.width * 0.055f,
                bounds.bottom + (bounds.height - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        val textLeft = bounds.left + bounds.width * 0.34f
        val textWidth = bounds.width * 0.61f
        val labelLines = label.split('\n')
        labelLines.forEachIndexed { index, line ->
            ui.drawText(
                line,
                textLeft + textWidth / 2f,
                bounds.bottom + bounds.height * (if (labelLines.size == 1) 0.72f else 0.84f - index * 0.22f),
                STAT_LABEL_COLOR,
                0.78f,
                textWidth,
                bounds.height * 0.23f,
                bold = true,
                boldOffsetPixels = 1.4f,
                centerAligned = true
            )
        }
        val valuePlate = UiBounds(
            textLeft + textWidth * 0.05f,
            bounds.bottom + bounds.height * 0.08f,
            textWidth * 0.88f,
            bounds.height * 0.42f
        )
        ui.drawSprite(AWARDS_VALUE_PILL_PATH, valuePlate)
        ui.drawTextCenteredInBounds(
            text = value,
            bounds = valuePlate,
            color = STAT_VALUE_COLOR,
            fontScale = 0.9f,
            maxWidth = valuePlate.width * 0.88f,
            maxHeight = valuePlate.height * 0.82f,
            bold = true,
            centerAligned = true
        )
    }

    private fun drawAchievement(row: UiBounds, achievement: AchievementProgress) {
        val unlocked = achievement.unlocked
        ui.drawAwardsAchievementCard(row, unlocked)

        val iconSize = min(row.height * 0.72f, row.width * 0.13f)
        val icon = UiBounds(
            row.left + row.width * 0.035f,
            row.bottom + (row.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
        ui.drawFittedSpriteExact(achievementIconPath(achievement), icon)

        val textWidth = row.width * 0.52f
        val textCenter = row.left + row.width * 0.19f + textWidth / 2f
        ui.drawText(
            achievementTitles.getValue(achievement.definition.id),
            textCenter,
            row.bottom + row.height * 0.64f,
            if (unlocked) GOLD_TITLE_COLOR else BLUE_TITLE_COLOR,
            0.82f,
            textWidth,
            row.height * 0.3f,
            bold = true,
            leftAligned = true,
            boldOffsetPixels = 1.6f
        )
        ui.drawText(
            achievement.definition.description,
            textCenter,
            row.bottom + row.height * 0.29f,
            if (unlocked) GOLD_DESCRIPTION_COLOR else BLUE_DESCRIPTION_COLOR,
            0.7f,
            textWidth,
            row.height * 0.22f,
            leftAligned = true
        )

        val statusCenter = row.left + row.width * 0.86f
        if (unlocked) {
            val indicatorSize = min(row.height * 0.42f, row.width * 0.08f)
            ui.drawFittedSpriteExact(
                AWARDS_CLAIMED_PATH,
                UiBounds(
                    statusCenter - indicatorSize / 2f,
                    row.bottom + row.height * 0.51f,
                    indicatorSize,
                    indicatorSize
                )
            )
            val statusBounds = UiBounds(
                row.left + row.width * 0.72f,
                row.bottom + row.height * 0.12f,
                row.width * 0.28f,
                row.height * 0.25f
            )
            ui.drawAwardsUnlockedPill(statusBounds)
            ui.drawText(
                "UNLOCKED",
                statusCenter,
                statusBounds.bottom + statusBounds.height * 0.64f,
                Color.WHITE,
                0.74f,
                statusBounds.width * 0.92f,
                statusBounds.height * 0.78f,
                bold = true,
                boldOffsetPixels = 1.6f
            )
        } else {
            val progress = achievement.current.coerceAtMost(achievement.definition.target)
            val statusLayout = awardsProgressLayout(row)
            ui.drawFittedSpriteExact(
                AWARDS_LOCKED_PATH,
                statusLayout.lockIcon
            )
            ui.drawAwardsProgressBar(
                statusLayout.progressBar,
                progress.toFloat() / achievement.definition.target
            )
            ui.drawText(
                "$progress/${achievement.definition.target}",
                statusLayout.progressLabel.left + statusLayout.progressLabel.width / 2f,
                statusLayout.progressLabel.bottom + statusLayout.progressLabel.height * 0.5f,
                LOCKED_STATUS_COLOR,
                0.72f,
                statusLayout.progressLabel.width,
                statusLayout.progressLabel.height,
                bold = true,
                boldOffsetPixels = 1.6f
            )
        }
    }

    private fun achievementIconPath(achievement: AchievementProgress): String =
        when (achievement.definition.type) {
            AchievementType.COMPLETED_LEVELS ->
                if (achievement.definition.target >= 50) AWARDS_PUZZLE_ICON_PATH
                else AWARDS_TROPHY_ICON_PATH
            AchievementType.VEHICLES_EXITED ->
                if (achievement.definition.target >= 100) AWARDS_ROCKET_ICON_PATH
                else AWARDS_DIRECTIONS_ICON_PATH
            AchievementType.HARD_LEVELS_COMPLETED ->
                if (achievement.definition.target == 1) AWARDS_TARGET_ICON_PATH
                else AWARDS_PUZZLE_ICON_PATH
        }

    private fun formatDuration(millis: Long): String {
        val totalSeconds = millis / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    private companion object {
        val STAT_LABEL_COLOR = Color.valueOf("24415F")
        val STAT_VALUE_COLOR = Color.valueOf("142F50")
        val GOLD_TITLE_COLOR = Color.valueOf("51320B")
        val BLUE_TITLE_COLOR = Color.valueOf("10284A")
        val GOLD_DESCRIPTION_COLOR = Color.valueOf("654C2B")
        val BLUE_DESCRIPTION_COLOR = Color.valueOf("334B65")
        val LOCKED_STATUS_COLOR = Color.valueOf("142B4C")
        val STATISTIC_LABELS = listOf(
            "LEVELS COMPLETED",
            "TOTAL STARS",
            "PLAY TIME",
            "BEST TIME",
            "TOTAL MOVES",
            "DAILY STREAK"
        )
        val STATISTIC_ICON_PATHS = listOf(
            AWARDS_TARGET_ICON_PATH,
            "ui/awards/icon-star-gold.png",
            "ui/awards/icon-stopwatch.png",
            "ui/awards/icon-stopwatch.png",
            AWARDS_DIRECTIONS_ICON_PATH,
            "ui/awards/icon-calendar.png"
        )
        const val AWARDS_HEADER_PATH = "ui/awards/awards-header.png"
        const val AWARDS_TOP_BACK_PATH = "ui/awards/top-back-button.png"
        const val AWARDS_VALUE_PILL_PATH = "ui/awards/value-pill.png"
        const val AWARDS_CLAIMED_PATH = "ui/awards/indicator-claimed.png"
        const val AWARDS_LOCKED_PATH = "ui/awards/indicator-locked.png"
        const val AWARDS_PREVIOUS_PATH = "ui/awards/previous-button.png"
        const val AWARDS_BACK_PATH = "ui/awards/footer-back-button.png"
        const val AWARDS_NEXT_PATH = "ui/awards/next-button.png"
        const val AWARDS_TROPHY_ICON_PATH = "ui/awards/icon-trophy.png"
        const val AWARDS_DIRECTIONS_ICON_PATH = "ui/awards/icon-directions.png"
        const val AWARDS_ROCKET_ICON_PATH = "ui/awards/icon-rocket.png"
        const val AWARDS_TARGET_ICON_PATH = "ui/awards/icon-target.png"
        const val AWARDS_PUZZLE_ICON_PATH = "ui/awards/icon-puzzle.png"
    }
}
