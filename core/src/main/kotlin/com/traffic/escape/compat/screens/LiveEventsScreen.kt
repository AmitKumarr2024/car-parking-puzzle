package com.traffic.escape.compat.screens

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.data.LiveEventClaimStatus
import com.traffic.escape.compat.data.LiveEventRepository
import com.traffic.escape.compat.data.LiveEventStatus
import com.traffic.escape.compat.data.LiveEventView
import com.traffic.escape.compat.data.formatLiveEventDuration
import com.traffic.escape.compat.data.formatLiveEventUtc
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiHomeButtonStyle
import kotlin.math.max
import kotlin.math.min

private val UiBounds.centerX: Float
    get() = left + width / 2f

private val UiBounds.centerY: Float
    get() = bottom + height / 2f

internal enum class LiveEventCategory {
    ACTIVE,
    UPCOMING,
    EXPIRED
}

internal fun liveEventCategory(view: LiveEventView): LiveEventCategory =
    when (view.status) {
        LiveEventStatus.UPCOMING -> LiveEventCategory.UPCOMING
        LiveEventStatus.ACTIVE -> LiveEventCategory.ACTIVE
        LiveEventStatus.COMPLETED ->
            if (view.remainingMillis > 0L) LiveEventCategory.ACTIVE else LiveEventCategory.EXPIRED
        LiveEventStatus.EXPIRED, LiveEventStatus.UNAVAILABLE -> LiveEventCategory.EXPIRED
    }

internal data class LiveEventMetricLayout(
    val card: UiBounds,
    val icon: UiBounds
)

internal data class LiveEventsScreenLayout(
    val headerBadge: UiBounds,
    val back: UiBounds,
    val descriptionBanner: UiBounds,
    val tabs: List<UiBounds>,
    val tabSprites: List<UiBounds>,
    val tabIndicators: List<UiBounds>,
    val hasEventPages: Boolean,
    val panel: UiBounds,
    val titleY: Float,
    val statusBadge: UiBounds,
    val artwork: UiBounds,
    val metrics: List<LiveEventMetricLayout>,
    val startY: Float,
    val endY: Float,
    val countdownY: Float,
    val objectiveLabelY: Float,
    val progressBar: UiBounds,
    val objectiveRows: List<UiBounds>,
    val previousEvent: UiBounds,
    val nextEvent: UiBounds,
    val previousObjective: UiBounds,
    val nextObjective: UiBounds,
    val action: UiBounds,
    val actionSprite: UiBounds,
    val noticeY: Float,
    val footerY: Float
)

private data class LiveEventScreenPresentation(
    val eventId: String,
    val title: String,
    val startDate: String,
    val endDate: String,
    val countdown: String,
    val metricValues: List<String>,
    val objectivesSummary: String,
    val objectiveProgress: Float,
    val objectiveStateLabels: List<String>,
    val objectiveAccessibilityLabels: List<String>,
    val actionLabel: String,
    val accessibilityLabel: String
)

internal fun liveEventsScreenLayout(
    width: Float,
    height: Float,
    objectiveCount: Int,
    hasEventPages: Boolean
): LiveEventsScreenLayout {
    require(width > 0f && height > 0f)
    require(objectiveCount >= 0)

    val scale = min(width / 720f, height / 1600f).coerceAtLeast(0.3f)
    val margin = max(8f, width * 0.05f)
    val headerWidth = min(width * 0.58f, 418f * scale)
    val headerHeight = headerWidth * 236f / 418f
    val header = UiBounds(
        (width - headerWidth) / 2f,
        min(height * 0.93f, height - headerHeight / 2f - max(4f, height * 0.01f)) - headerHeight / 2f,
        headerWidth,
        headerHeight
    )
    val backSize = max(MIN_UI_TOUCH_TARGET, min(66f * scale, width * 0.16f))
    val back = UiBounds(margin, header.centerY - backSize / 2f, backSize, backSize)

    val descriptionWidth = min(width * 0.88f, 595f * scale)
    val descriptionHeight = descriptionWidth * 132f / 595f
    val descriptionCenterY = min(
        height * 0.81f,
        header.bottom - descriptionHeight / 2f - max(6f, height * 0.012f)
    )
    val description = UiBounds(
        (width - descriptionWidth) / 2f,
        descriptionCenterY - descriptionHeight / 2f,
        descriptionWidth,
        descriptionHeight
    )

    val tabGap = max(4f, 12f * scale)
    val tabVisualWidth = min(
        (width - margin * 2f - tabGap * 2f) / 3f,
        190f * scale
    )
    val tabVisualHeight = tabVisualWidth * 74f / 190f
    val tabTouchHeight = max(MIN_UI_TOUCH_TARGET, tabVisualHeight)
    val tabWidth = max(MIN_UI_TOUCH_TARGET, tabVisualWidth)
    val tabGroupWidth = tabWidth * 3f + tabGap * 2f
    val tabCenterY = min(
        height * 0.735f,
        description.bottom - tabTouchHeight / 2f - max(4f, 8f * scale)
    )
    val tabs = (0 until 3).map { index ->
        UiBounds(
            (width - tabGroupWidth) / 2f + index * (tabWidth + tabGap),
            tabCenterY - tabTouchHeight / 2f,
            tabWidth,
            tabTouchHeight
        )
    }
    val tabSprites = tabs.map { bounds ->
        val spriteWidth = min(bounds.width, tabVisualWidth)
        val spriteHeight = spriteWidth * 74f / 190f
        UiBounds(
            bounds.centerX - spriteWidth / 2f,
            bounds.centerY - spriteHeight / 2f,
            spriteWidth,
            spriteHeight
        )
    }
    val tabIndicators = tabs.map { bounds ->
        val indicatorWidth = bounds.width * 0.42f
        val indicatorHeight = max(2f, 4f * scale)
        UiBounds(
            bounds.centerX - indicatorWidth / 2f,
            bounds.bottom - indicatorHeight / 2f,
            indicatorWidth,
            indicatorHeight
        )
    }

    val panelTop = min(height * 0.69f, tabs.first().bottom - max(6f, 12f * scale))
    val panelBottom = height * 0.22f
    val panel = UiBounds(margin, panelBottom, width - margin * 2f, panelTop - panelBottom)
    val panelHeight = panel.height.coerceAtLeast(1f)
    val titleY = panel.top - max(22f, panelHeight * 0.06f)

    val statusWidth = min(panel.width * 0.31f, 190f * scale)
    val statusHeight = statusWidth * 65f / 190f
    val statusBadge = UiBounds(
        panel.centerX - statusWidth / 2f,
        panel.top - panelHeight * 0.14f - statusHeight / 2f,
        statusWidth,
        statusHeight
    )

    val artworkHeight = min(210f * scale, panelHeight * 0.28f)
    val artworkWidth = min(panel.width * 0.82f, artworkHeight * 490f / 217f)
    val artwork = UiBounds(
        panel.centerX - artworkWidth / 2f,
        panel.top - panelHeight * 0.35f - artworkHeight / 2f,
        artworkWidth,
        artworkHeight
    )

    val metricHeight = max(36f, min(100f * scale, panelHeight * 0.14f))
    val metricGap = max(5f, 10f * scale)
    val metricPadding = panel.width * 0.035f
    val metricWidth = (
        panel.width - metricPadding * 2f - metricGap * 3f
        ) / 4f
    val metricBottom = panel.top - panelHeight * 0.55f - metricHeight / 2f
    val metrics = (0 until 4).map { index ->
        val card = UiBounds(
            panel.left + metricPadding + index * (metricWidth + metricGap),
            metricBottom,
            metricWidth,
            metricHeight
        )
        val iconSize = min(card.height * 0.36f, 39f * scale)
        LiveEventMetricLayout(
            card = card,
            icon = UiBounds(
                card.centerX - iconSize / 2f,
                card.bottom + card.height * 0.57f,
                iconSize,
                iconSize
            )
        )
    }

    val startY = panel.top - panelHeight * 0.65f
    val endY = panel.top - panelHeight * 0.68f
    val countdownY = panel.top - panelHeight * 0.72f
    val rowHeight = max(34f, min(48f, 48f * scale))
    val rowGap = max(4f, 7f * scale)
    val objectiveBudget = panelHeight * 0.30f
    val objectiveOverhead = max(40f, 60f * scale)
    val maxObjectiveRows = (
        (objectiveBudget - objectiveOverhead) / (rowHeight + rowGap)
        ).toInt().coerceIn(0, 2)
    val visibleObjectives = min(objectiveCount, maxObjectiveRows)
    val objectiveRows = (0 until visibleObjectives).map { index ->
        val rowWidth = (panel.width - 112f * scale).coerceAtLeast(MIN_UI_TOUCH_TARGET)
        UiBounds(
            panel.centerX - rowWidth / 2f,
            panel.bottom + 12f * scale + index * (rowHeight + rowGap),
            rowWidth,
            rowHeight
        )
    }
    val objectiveAreaTop = objectiveRows.lastOrNull()?.top ?: panel.bottom + 12f * scale
    val objectiveLabelY = objectiveAreaTop + max(14f, 18f * scale)
    val progressHeight = max(8f, 12f * scale)
    val progressBar = UiBounds(
        panel.left + panel.width * 0.15f,
        objectiveLabelY - max(30f, 38f * scale),
        panel.width * 0.70f,
        progressHeight
    )

    val pagerSize = max(MIN_UI_TOUCH_TARGET, min(56f * scale, panel.width * 0.12f))
    val previousEvent = UiBounds(
        panel.left + max(4f, 8f * scale),
        artwork.centerY - pagerSize / 2f,
        pagerSize,
        pagerSize
    )
    val nextEvent = UiBounds(
        panel.right - max(4f, 8f * scale) - pagerSize,
        artwork.centerY - pagerSize / 2f,
        pagerSize,
        pagerSize
    )
    val objectivePager = UiBounds(
        panel.left + max(4f, 8f * scale),
        objectiveRows.firstOrNull()?.centerY?.minus(pagerSize / 2f)
            ?: panel.bottom + 12f * scale,
        pagerSize,
        pagerSize
    )
    val objectiveNextPager = UiBounds(
        panel.right - max(4f, 8f * scale) - pagerSize,
        objectivePager.bottom,
        pagerSize,
        pagerSize
    )

    val actionHeight = max(MIN_UI_TOUCH_TARGET, 100f * scale)
    val actionWidth = min(width * 0.48f, 296f * scale)
    val actionCenterY = min(
        height * 0.16f,
        panel.bottom - actionHeight / 2f - max(6f, 8f * scale)
    )
    val action = UiBounds(
        (width - actionWidth) / 2f,
        actionCenterY - actionHeight / 2f,
        actionWidth,
        actionHeight
    )
    val actionSpriteHeight = actionWidth * 100f / 296f
    val actionSprite = UiBounds(
        action.centerX - actionWidth / 2f,
        action.centerY - actionSpriteHeight / 2f,
        actionWidth,
        actionSpriteHeight
    )
    val noticeY = (panel.bottom + action.top) / 2f

    return LiveEventsScreenLayout(
        headerBadge = header,
        back = back,
        descriptionBanner = description,
        tabs = tabs,
        tabSprites = tabSprites,
        tabIndicators = tabIndicators,
        hasEventPages = hasEventPages,
        panel = panel,
        titleY = titleY,
        statusBadge = statusBadge,
        artwork = artwork,
        metrics = metrics,
        startY = startY,
        endY = endY,
        countdownY = countdownY,
        objectiveLabelY = objectiveLabelY,
        progressBar = progressBar,
        objectiveRows = objectiveRows,
        previousEvent = previousEvent,
        nextEvent = nextEvent,
        previousObjective = objectivePager,
        nextObjective = objectiveNextPager,
        action = action,
        actionSprite = actionSprite,
        noticeY = noticeY,
        footerY = max(20f, height * 0.075f)
    )
}

class LiveEventsScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    private val events: LiveEventRepository,
    private val levels: Map<String, LevelDefinition>,
    selectedEventId: String?,
    private val notice: String?,
    private val onBack: () -> Unit,
    private val onPlayEvent: (String, String) -> Unit,
    uiSettings: UiSettingsRepository
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var selectedCategory = LiveEventCategory.ACTIVE
    private var selectedId = selectedEventId
    private var eventIndex = 0
    private var objectivePage = 0
    private var message = notice
    private var refreshTimer = 0f
    private var currentAccent = Color.valueOf(DEFAULT_EVENT_ACCENT)
    private var presentation: LiveEventScreenPresentation? = null
    private var activeEventCount = 0
    private var upcomingEventCount = 0
    private var expiredEventCount = 0
    private var categoryAccessibilityLabels = emptyList<String>()
    private var eventViews: List<LiveEventView> = emptyList()
    private var categoryEvents: List<LiveEventView> = emptyList()
    private var cachedLayout: LiveEventsScreenLayout? = null
    private var cachedWidth = -1f
    private var cachedHeight = -1f
    private var cachedObjectiveCount = -1
    private var cachedHasEventPages = false

    init {
        refreshEventViews()
    }

    private fun currentEvent(): LiveEventView? {
        val id = selectedId
        return if (id == null) {
            categoryEvents.getOrNull(eventIndex)
        } else {
            eventViews.firstOrNull { it.definition.id == id }
        }
    }

    private fun currentLayout(): LiveEventsScreenLayout {
        val (width, height) = screenSize()
        val objectiveCount = currentEvent()?.objectives?.size ?: 0
        val hasEventPages = categoryEvents.size > 1
        if (
            cachedLayout == null ||
            cachedWidth != width ||
            cachedHeight != height ||
            cachedObjectiveCount != objectiveCount ||
            cachedHasEventPages != hasEventPages
        ) {
            cachedWidth = width
            cachedHeight = height
            cachedObjectiveCount = objectiveCount
            cachedHasEventPages = hasEventPages
            cachedLayout = liveEventsScreenLayout(width, height, objectiveCount, hasEventPages)
            objectivePage = objectivePage.coerceIn(0, objectivePageCount(cachedLayout!!) - 1)
        }
        return cachedLayout!!
    }

    private fun objectivePageCount(layout: LiveEventsScreenLayout): Int {
        val objectiveCount = currentEvent()?.objectives?.size ?: 0
        val pageSize = layout.objectiveRows.size
        return if (pageSize == 0) 1 else (objectiveCount + pageSize - 1) / pageSize
    }

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val current = currentLayout()
            val pressed = when {
                buttonContains(current.back, point.x, point.y) -> current.back
                current.tabs.firstOrNull { buttonContains(it, point.x, point.y) } != null ->
                    current.tabs.first { buttonContains(it, point.x, point.y) }
                selectedId == null && categoryEvents.size > 1 &&
                    buttonContains(current.previousEvent, point.x, point.y) -> current.previousEvent
                selectedId == null && categoryEvents.size > 1 &&
                    buttonContains(current.nextEvent, point.x, point.y) -> current.nextEvent
                selectedId != null && categoryEvents.size > 1 &&
                    buttonContains(current.previousEvent, point.x, point.y) -> current.previousEvent
                selectedId != null && categoryEvents.size > 1 &&
                    buttonContains(current.nextEvent, point.x, point.y) -> current.nextEvent
                selectedId != null && objectivePage > 0 &&
                    buttonContains(current.previousObjective, point.x, point.y) -> current.previousObjective
                selectedId != null && objectivePage < objectivePageCount(current) - 1 &&
                    buttonContains(current.nextObjective, point.x, point.y) -> current.nextObjective
                buttonContains(current.action, point.x, point.y) -> current.action
                else -> null
            }
            if (pressed != null) pressButton(pointer, pressed, point.x, point.y)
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
            val released = releaseButton(pointer, point.x, point.y) ?: return true
            uiSettings.vibrateIfEnabled()
            val current = currentLayout()
            when {
                released == current.back -> {
                    if (selectedId != null) {
                        selectedId = null
                        objectivePage = 0
                    } else {
                        onBack()
                    }
                }
                current.tabs.indexOf(released) >= 0 -> {
                    selectedCategory = CATEGORY_ORDER[current.tabs.indexOf(released)]
                    eventIndex = 0
                    selectedId = null
                    objectivePage = 0
                    message = null
                    refreshEventViews()
                }
                released == current.previousEvent -> moveEvent(-1)
                released == current.nextEvent -> moveEvent(1)
                released == current.previousObjective ->
                    objectivePage = (objectivePage - 1).coerceAtLeast(0)
                released == current.nextObjective ->
                    objectivePage = (objectivePage + 1).coerceAtMost(objectivePageCount(current) - 1)
                released == current.action -> {
                    if (selectedId == null) {
                        selectedId = currentEvent()?.definition?.id
                        objectivePage = 0
                    } else {
                        handleAction()
                    }
                }
            }
            cachedLayout = null
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode) {
            if (selectedId != null) {
                selectedId = null
                objectivePage = 0
                cachedLayout = null
            } else {
                onBack()
            }
        }
    }

    override fun render(delta: Float) {
        refreshTimer += delta
        if (refreshTimer >= 1f) {
            refreshTimer %= 1f
            refreshEventViews()
        }
        val current = currentLayout()
        val view = currentEvent()
        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawDimOverlay(0.10f)
        ui.drawFittedSpriteExact(LIVE_EVENTS_HEADER, current.headerBadge)
        ui.drawFittedSpriteExact(LIVE_EVENTS_BACK, current.back, buttonPressed(current.back))
        ui.drawFittedSpriteExact(LIVE_EVENTS_DESCRIPTION, current.descriptionBanner)
        drawTabs(current)
        ui.drawLevelSelectPanel(current.panel)
        if (view == null) {
            drawEmptyCategory(current)
        } else {
            drawEventContent(current, view)
        }
        drawAction(current, view)
        drawNotice(current)
        ui.drawText(
            "COMPLETE EVENT OBJECTIVES TO EARN REWARDS",
            ui.viewport.worldWidth / 2f,
            current.footerY,
            color = Color.WHITE,
            fontScale = 0.54f,
            maxWidth = ui.viewport.worldWidth * 0.86f,
            maxHeight = max(16f, ui.viewport.worldHeight * 0.026f),
            bold = true
        )
        registerAccessibility(current, view)
        ui.finishFrame(delta)
    }

    private fun drawTabs(current: LiveEventsScreenLayout) {
        current.tabs.forEachIndexed { index, bounds ->
            ui.drawFittedSpriteExact(TAB_SPRITE_PATHS[index], current.tabSprites[index])
            if (CATEGORY_ORDER[index] == selectedCategory) {
                ui.drawLiveEventTabIndicator(current.tabIndicators[index], currentAccent)
            }
        }
    }

    private fun drawEmptyCategory(current: LiveEventsScreenLayout) {
        val title = when (selectedCategory) {
            LiveEventCategory.ACTIVE -> "NO ACTIVE EVENTS"
            LiveEventCategory.UPCOMING -> "NO UPCOMING EVENTS"
            LiveEventCategory.EXPIRED -> "NO EXPIRED EVENTS"
        }
        ui.drawText(
            title,
            current.panel.centerX,
            current.panel.centerY + current.panel.height * 0.06f,
            color = currentAccent,
            fontScale = 0.9f,
            maxWidth = current.panel.width * 0.84f,
            maxHeight = current.panel.height * 0.1f,
            bold = true
        )
        ui.drawText(
            "EVENTS WILL APPEAR HERE WHEN AVAILABLE",
            current.panel.centerX,
            current.panel.centerY - current.panel.height * 0.02f,
            color = Color.WHITE,
            fontScale = 0.62f,
            maxWidth = current.panel.width * 0.82f,
            maxHeight = current.panel.height * 0.08f
        )
    }

    private fun drawEventContent(current: LiveEventsScreenLayout, view: LiveEventView) {
        val event = view.definition
        val display = presentation(view)
        ui.drawText(
            display.title,
            current.panel.centerX,
            current.titleY,
            color = Color.WHITE,
            fontScale = 0.86f,
            maxWidth = current.panel.width * 0.84f,
            maxHeight = current.panel.height * 0.075f,
            bold = true
        )
        drawStatus(current, view)
        drawArtwork(current, event.artworkAssetPath, display.title)
        current.metrics.forEachIndexed { index, metric ->
        ui.drawHomeButton(metric.card, "", UiHomeButtonStyle.BLUE, compact = true)
        ui.drawFittedSpriteExact(METRIC_ICON_PATHS[index], metric.icon)
            ui.drawText(
            display.metricValues[index],
                metric.card.centerX,
                metric.card.bottom + metric.card.height * 0.36f,
                color = Color.WHITE,
                fontScale = 0.68f,
                maxWidth = metric.card.width * 0.88f,
                maxHeight = metric.card.height * 0.25f,
                bold = true
            )
            ui.drawText(
                METRIC_LABELS[index],
                metric.card.centerX,
                metric.card.bottom + metric.card.height * 0.11f,
                color = currentAccent,
                fontScale = 0.48f,
                maxWidth = metric.card.width * 0.9f,
                maxHeight = metric.card.height * 0.18f,
                bold = true
            )
        }

        ui.drawText(
            "START  ${display.startDate}",
            current.panel.centerX,
            current.startY,
            color = Color.WHITE,
            fontScale = 0.61f,
            maxWidth = current.panel.width * 0.9f,
            maxHeight = current.panel.height * 0.04f
        )
        ui.drawText(
            "END  ${display.endDate}",
            current.panel.centerX,
            current.endY,
            color = Color.WHITE,
            fontScale = 0.54f,
            maxWidth = current.panel.width * 0.9f,
            maxHeight = current.panel.height * 0.04f
        )
        ui.drawText(
            display.countdown,
            current.panel.centerX,
            current.countdownY,
            color = currentAccent,
            fontScale = 0.66f,
            maxWidth = current.panel.width * 0.9f,
            maxHeight = current.panel.height * 0.045f,
            bold = true
        )

        if (current.objectiveRows.isNotEmpty()) {
            ui.drawText(
                display.objectivesSummary,
                current.panel.centerX,
                current.objectiveLabelY,
                color = Color.WHITE,
                fontScale = 0.62f,
                maxWidth = current.panel.width * 0.75f,
                maxHeight = current.panel.height * 0.04f,
                bold = true
            )
            ui.drawLiveEventProgressBar(
                current.progressBar,
                display.objectiveProgress,
                currentAccent
            )
            drawObjectiveRows(current, view)
        } else {
            ui.drawText(
                "OBJECTIVES  ${view.objectives.count { it.complete }}/${view.objectives.size}",
                current.panel.centerX,
                current.objectiveLabelY,
                color = Color.WHITE,
                fontScale = 0.62f,
                maxWidth = current.panel.width * 0.8f,
                maxHeight = current.panel.height * 0.05f,
                bold = true
            )
        }
        drawEventPager(current)
    }

    private fun drawStatus(current: LiveEventsScreenLayout, view: LiveEventView) {
        val path = when (view.status) {
            LiveEventStatus.ACTIVE -> LIVE_EVENTS_ACTIVE
            LiveEventStatus.UPCOMING -> LIVE_EVENTS_UPCOMING
            LiveEventStatus.EXPIRED -> LIVE_EVENTS_EXPIRED
            LiveEventStatus.COMPLETED, LiveEventStatus.UNAVAILABLE -> null
        }
        if (path != null) {
            ui.drawFittedSpriteExact(path, current.statusBadge)
            return
        }
        val label = if (view.status == LiveEventStatus.COMPLETED) "COMPLETED" else "UNAVAILABLE"
        ui.drawHomeButton(
            current.statusBadge,
            label,
            if (view.status == LiveEventStatus.COMPLETED) {
                UiHomeButtonStyle.METALLIC
            } else {
                UiHomeButtonStyle.BLUE
            }
        )
    }

    private fun drawArtwork(current: LiveEventsScreenLayout, artworkPath: String?, title: String) {
        val textureAvailable = artworkPath != null && textures.containsKey(artworkPath)
        if (textureAvailable) {
            ui.drawFittedSpriteExact(artworkPath!!, current.artwork)
        } else {
            ui.drawHomeButton(current.artwork, "", UiHomeButtonStyle.BLUE)
            ui.drawText(
                title,
                current.artwork.centerX,
                current.artwork.centerY,
                color = Color.WHITE,
                fontScale = 0.76f,
                maxWidth = current.artwork.width * 0.8f,
                maxHeight = current.artwork.height * 0.35f,
                bold = true
            )
            ui.drawText(
                "EVENT ARTWORK",
                current.artwork.centerX,
                current.artwork.bottom + current.artwork.height * 0.2f,
                color = currentAccent,
                fontScale = 0.52f,
                maxWidth = current.artwork.width * 0.8f,
                maxHeight = current.artwork.height * 0.2f
            )
        }
    }

    private fun drawObjectiveRows(current: LiveEventsScreenLayout, view: LiveEventView) {
        val pageSize = current.objectiveRows.size
        val start = objectivePage * pageSize
        val display = presentation(view)
        current.objectiveRows.forEachIndexed { index, row ->
            val objective = view.objectives.getOrNull(start + index) ?: return@forEachIndexed
            ui.drawHomeButton(row, "", UiHomeButtonStyle.BLUE, compact = true)
            ui.drawText(
                objective.description,
                row.left + row.width * 0.42f,
                row.centerY,
                color = Color.WHITE,
                fontScale = 0.56f,
                maxWidth = row.width * 0.72f,
                maxHeight = row.height * 0.72f,
                leftAligned = true
            )
            ui.drawText(
                display.objectiveStateLabels[start + index],
                row.left + row.width * 0.92f,
                row.centerY,
                color = currentAccent,
                fontScale = 0.54f,
                maxWidth = row.width * 0.16f,
                maxHeight = row.height * 0.72f,
                rightAligned = true,
                bold = objective.complete
            )
            ui.registerAccessibleText(
                display.objectiveAccessibilityLabels[start + index],
                row
            )
        }
        if (objectivePageCount(current) > 1) {
            ui.drawModernButton(
                current.previousObjective,
                "<",
                primary = objectivePage > 0,
                pressed = buttonPressed(current.previousObjective),
                enabled = objectivePage > 0
            )
            ui.drawModernButton(
                current.nextObjective,
                ">",
                primary = objectivePage < objectivePageCount(current) - 1,
                pressed = buttonPressed(current.nextObjective),
                enabled = objectivePage < objectivePageCount(current) - 1
            )
            ui.registerAccessibleButton("Previous objective page", current.previousObjective, objectivePage > 0)
            ui.registerAccessibleButton(
                "Next objective page",
                current.nextObjective,
                objectivePage < objectivePageCount(current) - 1
            )
        }
    }

    private fun drawEventPager(current: LiveEventsScreenLayout) {
        if (!current.hasEventPages) return
        ui.drawModernButton(
            current.previousEvent,
            "<",
            primary = eventIndex > 0,
            pressed = buttonPressed(current.previousEvent),
            enabled = eventIndex > 0
        )
        ui.drawModernButton(
            current.nextEvent,
            ">",
            primary = eventIndex < categoryEvents.lastIndex,
            pressed = buttonPressed(current.nextEvent),
            enabled = eventIndex < categoryEvents.lastIndex
        )
        ui.registerAccessibleButton("Previous event", current.previousEvent, eventIndex > 0)
        ui.registerAccessibleButton("Next event", current.nextEvent, eventIndex < categoryEvents.lastIndex)
    }

    private fun drawAction(current: LiveEventsScreenLayout, view: LiveEventView?) {
        val label = if (selectedId == null) {
            "VIEW EVENT"
        } else {
            view?.let(::presentation)?.actionLabel ?: "EVENT UNAVAILABLE"
        }
        val enabled = if (selectedId == null) {
            view != null
        } else {
            view != null && (view.canClaimReward || view.status == LiveEventStatus.ACTIVE)
        }
        if (enabled && label == "PLAY EVENT") {
            ui.drawFittedSpriteExact(LIVE_EVENTS_PLAY, current.actionSprite, buttonPressed(current.action))
        } else if (enabled && selectedId == null) {
            ui.drawHomeHudButton(current.action, UiHomeButtonStyle.BLUE, buttonPressed(current.action))
            ui.drawText(
                label,
                current.action.centerX,
                current.action.bottom + current.action.height * 0.44f,
                color = Color.WHITE,
                fontScale = 0.76f,
                maxWidth = current.action.width * 0.84f,
                maxHeight = current.action.height * 0.58f,
                bold = true
            )
        } else if (enabled && view?.canClaimReward == true) {
            ui.drawHomeButton(
                current.action,
                "",
                UiHomeButtonStyle.METALLIC,
                pressed = buttonPressed(current.action)
            )
            ui.drawText(
                label,
                current.action.centerX,
                current.action.bottom + current.action.height * 0.44f,
                color = Color.WHITE,
                fontScale = 0.72f,
                maxWidth = current.action.width * 0.84f,
                maxHeight = current.action.height * 0.58f,
                bold = true
            )
        } else {
            ui.drawModernButton(
                current.action,
                label,
                primary = enabled,
                pressed = buttonPressed(current.action),
                enabled = enabled
            )
        }
        ui.registerAccessibleButton(label, current.action, enabled)
    }

    private fun drawNotice(current: LiveEventsScreenLayout) {
        val displayMessage = message ?: if (currentEvent()?.clockRollbackDetected == true) {
            "DEVICE CLOCK CHANGE DETECTED; EVENT TIME IS HELD SAFELY"
        } else {
            null
        } ?: return
        ui.drawText(
            displayMessage,
            ui.viewport.worldWidth / 2f,
            current.noticeY,
            color = Color.valueOf("FFE082"),
            fontScale = 0.54f,
            maxWidth = current.panel.width * 0.9f,
            maxHeight = max(18f, ui.viewport.worldHeight * 0.035f),
            bold = true
        )
    }

    private fun registerAccessibility(current: LiveEventsScreenLayout, view: LiveEventView?) {
        ui.registerAccessibleButton(
            if (selectedId == null) "Back to home" else "Back to event list",
            current.back
        )
        current.tabs.forEachIndexed { index, bounds ->
            ui.registerAccessibleButton(
                categoryAccessibilityLabels[index],
                bounds
            )
        }
        view?.let { ui.registerAccessibleText(presentation(it).accessibilityLabel, current.panel) }
    }

    private fun buildPresentation(view: LiveEventView): LiveEventScreenPresentation {
        val event = view.definition
        val completeObjectives = view.objectives.count { it.complete }
        val objectiveTotal = view.objectives.size
        val metricValues = listOf(
            "${view.completedLevelCount}/${event.levelIds.size}",
            "$completeObjectives/$objectiveTotal",
            "${view.earnedStars}/${view.availableStars}",
            event.rewardCoins.toString()
        )
        val objectiveStates = view.objectives.map { objective ->
            if (objective.complete) "DONE" else "${objective.progress}/${objective.target}"
        }
        val objectiveAccessibility = view.objectives.map { objective ->
            "${objective.description}. Progress ${objective.progress} of ${objective.target}. " +
                if (objective.complete) "Complete." else "Incomplete."
        }
        val actionText = when {
            view.rewardClaimed -> "REWARD CLAIMED"
            view.canClaimReward -> "CLAIM ${event.rewardCoins} COINS"
            view.status == LiveEventStatus.ACTIVE -> "PLAY EVENT"
            view.status == LiveEventStatus.UPCOMING -> "EVENT UPCOMING"
            view.status == LiveEventStatus.COMPLETED -> "EVENT COMPLETE"
            view.status == LiveEventStatus.UNAVAILABLE -> "EVENT UNAVAILABLE"
            else -> "EVENT EXPIRED"
        }
        return LiveEventScreenPresentation(
            eventId = event.id,
            title = event.title.uppercase(),
            startDate = formatLiveEventUtc(event.startUtcMillis),
            endDate = formatLiveEventUtc(event.endUtcMillis),
            countdown = countdownText(view),
            metricValues = metricValues,
            objectivesSummary = "OBJECTIVES  $completeObjectives/$objectiveTotal",
            objectiveProgress = if (objectiveTotal == 0) 0f else completeObjectives.toFloat() / objectiveTotal,
            objectiveStateLabels = objectiveStates,
            objectiveAccessibilityLabels = objectiveAccessibility,
            actionLabel = actionText,
            accessibilityLabel = "${event.title}. ${event.description}. " +
                "${view.completedLevelCount} of ${event.levelIds.size} event levels complete. " +
                "${view.earnedStars} of ${view.availableStars} stars earned. " +
                "$completeObjectives of $objectiveTotal objectives complete."
        )
    }

    private fun presentation(view: LiveEventView): LiveEventScreenPresentation =
        presentation?.takeIf { it.eventId == view.definition.id } ?: buildPresentation(view).also {
            presentation = it
        }

    private fun countdownText(view: LiveEventView): String {
        val prefix = when (view.status) {
            LiveEventStatus.UPCOMING -> "STARTS IN"
            LiveEventStatus.ACTIVE -> "TIME LEFT"
            LiveEventStatus.COMPLETED ->
                if (view.remainingMillis > 0L) "EVENT ENDS IN" else "EVENT COMPLETE"
            LiveEventStatus.EXPIRED -> "EVENT EXPIRED"
            LiveEventStatus.UNAVAILABLE -> "EVENT UNAVAILABLE"
        }
        val duration = when {
            view.status == LiveEventStatus.UPCOMING || view.status == LiveEventStatus.ACTIVE ||
                (view.status == LiveEventStatus.COMPLETED && view.remainingMillis > 0L) ->
                formatLiveEventDuration(view.remainingMillis)
            else -> null
        }
        val clockNote = if (view.clockRollbackDetected) "  |  CLOCK HELD" else ""
        return if (duration == null) "$prefix$clockNote" else "$prefix  $duration$clockNote"
    }

    private fun handleAction() {
        val selected = currentEvent() ?: return
        when {
            selected.canClaimReward -> {
                message = when (events.claimReward(selected.definition.id)) {
                    LiveEventClaimStatus.CLAIMED -> "REWARD ADDED TO YOUR COIN WALLET"
                    LiveEventClaimStatus.ALREADY_CLAIMED -> "THIS EVENT REWARD WAS ALREADY CLAIMED"
                    LiveEventClaimStatus.OBJECTIVES_INCOMPLETE -> "COMPLETE ALL OBJECTIVES FIRST"
                    LiveEventClaimStatus.EVENT_NOT_FOUND -> "EVENT IS NO LONGER AVAILABLE"
                    LiveEventClaimStatus.WALLET_BALANCE_LIMIT -> "COIN WALLET BALANCE LIMIT REACHED"
                }
                refreshEventViews()
            }
            selected.status == LiveEventStatus.ACTIVE -> {
                val nextLevelId = selected.definition.levelIds.firstOrNull {
                    it !in selected.completedLevelIds
                } ?: selected.definition.levelIds.firstOrNull()
                if (nextLevelId == null || levels[nextLevelId] == null) {
                    message = "EVENT LEVEL UNAVAILABLE"
                } else {
                    onPlayEvent(selected.definition.id, nextLevelId)
                }
            }
        }
    }

    private fun moveEvent(direction: Int) {
        eventIndex = (eventIndex + direction).coerceIn(0, categoryEvents.lastIndex)
        if (selectedId != null) selectedId = categoryEvents[eventIndex].definition.id
        objectivePage = 0
        message = null
        refreshEventViews()
    }

    private fun refreshEventViews() {
        val previousId = selectedId ?: categoryEvents.getOrNull(eventIndex)?.definition?.id
        eventViews = events.events()
        activeEventCount = 0
        upcomingEventCount = 0
        expiredEventCount = 0
        eventViews.forEach { view ->
            when (liveEventCategory(view)) {
                LiveEventCategory.ACTIVE -> activeEventCount++
                LiveEventCategory.UPCOMING -> upcomingEventCount++
                LiveEventCategory.EXPIRED -> expiredEventCount++
            }
        }
        selectedId?.let { id ->
            eventViews.firstOrNull { it.definition.id == id }?.let {
                selectedCategory = liveEventCategory(it)
            }
        }
        categoryEvents = eventViews.filter { liveEventCategory(it) == selectedCategory }
        if (selectedId != null) {
            val selectedIndex = categoryEvents.indexOfFirst { it.definition.id == selectedId }
            if (selectedIndex >= 0) {
                eventIndex = selectedIndex
            } else {
                selectedId = null
            }
        }
        if (selectedId == null) {
            val previousIndex = previousId?.let { id ->
                categoryEvents.indexOfFirst { it.definition.id == id }
            } ?: -1
            eventIndex = if (previousIndex >= 0) {
                previousIndex
            } else if (categoryEvents.isEmpty()) {
                0
            } else {
                eventIndex.coerceIn(0, categoryEvents.lastIndex)
            }
        }
        val current = currentEvent()
        currentAccent = current?.definition?.themeAccentHex?.let { Color.valueOf(it) }
            ?: Color.valueOf(DEFAULT_EVENT_ACCENT)
        presentation = current?.let(::buildPresentation)
        categoryAccessibilityLabels = listOf(
            "Active events, $activeEventCount events",
            "Upcoming events, $upcomingEventCount events",
            "Expired events, $expiredEventCount events"
        )
        cachedLayout = null
    }

    companion object {
        private const val DEFAULT_EVENT_ACCENT = "32C9FF"
        private const val LIVE_EVENTS_HEADER = "ui/live-events/header-badge.png"
        private const val LIVE_EVENTS_BACK = "ui/live-events/back-button.png"
        private const val LIVE_EVENTS_DESCRIPTION = "ui/live-events/description-banner.png"
        private const val LIVE_EVENTS_ACTIVE = "ui/live-events/status-live-now.png"
        private const val LIVE_EVENTS_UPCOMING = "ui/live-events/status-upcoming.png"
        private const val LIVE_EVENTS_EXPIRED = "ui/live-events/status-expired.png"
        private const val LIVE_EVENTS_TARGET = "ui/live-events/target-icon.png"
        private const val LIVE_EVENTS_STAR = "ui/live-events/star-icon.png"
        private const val LIVE_EVENTS_GIFT = "ui/live-events/gift-icon.png"
        private const val LIVE_EVENTS_COINS = "ui/live-events/coin-stack.png"
        private const val LIVE_EVENTS_PLAY = "ui/live-events/play-event-button.png"
        private val CATEGORY_ORDER = arrayOf(
            LiveEventCategory.ACTIVE,
            LiveEventCategory.UPCOMING,
            LiveEventCategory.EXPIRED
        )
        private val TAB_SPRITE_PATHS = arrayOf(
            LIVE_EVENTS_ACTIVE,
            LIVE_EVENTS_UPCOMING,
            LIVE_EVENTS_EXPIRED
        )
        private val METRIC_ICON_PATHS = arrayOf(
            LIVE_EVENTS_TARGET,
            LIVE_EVENTS_GIFT,
            LIVE_EVENTS_STAR,
            LIVE_EVENTS_COINS
        )
        private val METRIC_LABELS = arrayOf("LEVELS", "GOALS", "STARS", "COINS")
    }
}
