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

    val panelBottom = footerBottom + footerHeight + max(5f, height * 0.008f)
    val pageIndicatorY = panelBottom + max(9f, height * 0.014f)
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

        drawStatistic(0, current.statisticCards[0], "${statistics.completedLevels}/100")
        drawStatistic(1, current.statisticCards[1], "$totalStars/300")
        drawStatistic(2, current.statisticCards[2], formatDuration(statistics.totalPlayTimeMillis))
        drawStatistic(
            3,
            current.statisticCards[3],
            bestTime?.let(::formatDuration) ?: "--"
        )
        drawStatistic(4, current.statisticCards[4], statistics.totalMoves.toString())
        drawStatistic(
            5,
            current.statisticCards[5],
            "$streak DAY${if (streak == 1) "" else "S"}"
        )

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
            0.75f,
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
            "Levels completed: ${statistics.completedLevels} of 100",
            "Total stars: $totalStars of 300",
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

    private fun drawStatistic(index: Int, bounds: UiBounds, value: String) {
        val relativePlate = STAT_VALUE_PLATE_BOUNDS[index]
        val valuePlate = UiBounds(
            bounds.left + bounds.width * relativePlate.left,
            bounds.bottom + bounds.height * relativePlate.bottom,
            bounds.width * relativePlate.width,
            bounds.height * relativePlate.height
        )
        val valueCenterX = valuePlate.left + valuePlate.width / 2f
        ui.drawFittedSpriteExact(STATISTIC_SPRITE_PATHS[index], bounds)
        ui.drawSprite(AWARDS_VALUE_PILL_PATH, valuePlate)
        ui.drawText(
            value,
            valueCenterX,
            valuePlate.bottom + valuePlate.height * 0.49f,
            STAT_VALUE_COLOR,
            0.98f,
            valuePlate.width * 0.88f,
            valuePlate.height * 0.82f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
    }

    private fun drawAchievement(row: UiBounds, achievement: AchievementProgress) {
        val unlocked = achievement.unlocked
        ui.drawAwardsNinePatch(
            if (unlocked) AWARDS_ROW_GOLD_PATH else AWARDS_ROW_BLUE_PATH,
            row
        )

        val iconSize = min(row.height * 0.72f, row.width * 0.13f)
        val icon = UiBounds(
            row.left + row.width * 0.035f,
            row.bottom + (row.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
        ui.drawFittedSpriteExact(achievementIconPath(achievement), icon)

        val textWidth = row.width * 0.56f
        val textCenter = row.left + row.width * 0.19f + textWidth / 2f
        ui.drawText(
            achievementTitles.getValue(achievement.definition.id),
            textCenter,
            row.bottom + row.height * 0.57f,
            if (unlocked) GOLD_TITLE_COLOR else BLUE_TITLE_COLOR,
            0.88f,
            textWidth,
            row.height * 0.4f,
            bold = true,
            leftAligned = true,
            boldOffsetPixels = 1.6f
        )
        ui.drawText(
            achievement.definition.description,
            textCenter,
            row.bottom + row.height * 0.2f,
            if (unlocked) GOLD_DESCRIPTION_COLOR else BLUE_DESCRIPTION_COLOR,
            0.68f,
            textWidth,
            row.height * 0.34f,
            leftAligned = true
        )

        val statusCenter = row.left + row.width * 0.875f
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
            ui.drawText(
                "UNLOCKED",
                statusCenter,
                row.bottom + row.height * 0.24f,
                UNLOCKED_STATUS_COLOR,
                0.66f,
                row.width * 0.23f,
                row.height * 0.3f,
                bold = true,
                boldOffsetPixels = 1.6f
            )
        } else {
            val progress = achievement.current.coerceAtMost(achievement.definition.target)
            ui.drawFittedSpriteExact(
                AWARDS_LOCKED_PATH,
                UiBounds(
                    statusCenter - row.width * 0.04f,
                    row.bottom + row.height * 0.49f,
                    row.width * 0.08f,
                    row.height * 0.43f
                )
            )
            ui.drawText(
                "$progress/${achievement.definition.target}",
                statusCenter,
                row.bottom + row.height * 0.38f,
                LOCKED_STATUS_COLOR,
                0.66f,
                row.width * 0.22f,
                row.height * 0.3f,
                bold = true,
                boldOffsetPixels = 1.6f
            )
            ui.drawAwardsProgressBar(
                UiBounds(
                    row.left + row.width * 0.77f,
                    row.bottom + row.height * 0.13f,
                    row.width * 0.2f,
                    max(5f, row.height * 0.13f)
                ),
                progress.toFloat() / achievement.definition.target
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
        val STAT_VALUE_COLOR = Color.valueOf("18294A")
        val GOLD_TITLE_COLOR = Color.valueOf("51320B")
        val BLUE_TITLE_COLOR = Color.valueOf("10284A")
        val GOLD_DESCRIPTION_COLOR = Color.valueOf("654C2B")
        val BLUE_DESCRIPTION_COLOR = Color.valueOf("334B65")
        val UNLOCKED_STATUS_COLOR = Color.valueOf("26713B")
        val LOCKED_STATUS_COLOR = Color.valueOf("142B4C")
        val STATISTIC_SPRITE_PATHS = listOf(
            "ui/awards/stat-levels.png",
            "ui/awards/stat-stars.png",
            "ui/awards/stat-play-time.png",
            "ui/awards/stat-best-time.png",
            "ui/awards/stat-total-moves.png",
            "ui/awards/stat-daily-streak.png"
        )
        val STAT_VALUE_PLATE_BOUNDS = listOf(
            UiBounds(0.36f, 0.10f, 0.41f, 0.36f),
            UiBounds(0.39f, 0.10f, 0.44f, 0.38f),
            UiBounds(0.37f, 0.12f, 0.46f, 0.36f),
            UiBounds(0.39f, 0.12f, 0.47f, 0.36f),
            UiBounds(0.36f, 0.11f, 0.44f, 0.37f),
            UiBounds(0.39f, 0.12f, 0.46f, 0.36f)
        )
        const val AWARDS_HEADER_PATH = "ui/awards/awards-header.png"
        const val AWARDS_TOP_BACK_PATH = "ui/awards/top-back-button.png"
        const val AWARDS_VALUE_PILL_PATH = "ui/awards/value-pill.png"
        const val AWARDS_ROW_GOLD_PATH = "ui/awards/achievement-row-gold.png"
        const val AWARDS_ROW_BLUE_PATH = "ui/awards/achievement-row-blue.png"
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
