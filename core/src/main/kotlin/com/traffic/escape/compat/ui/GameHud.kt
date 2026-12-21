package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.traffic.escape.compat.dev.DeveloperScreenUiConfig
import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import com.traffic.escape.compat.model.LevelCompletionStats
import java.text.NumberFormat
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal const val GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO = 0.027f

internal fun formatHintBadgeCount(count: Int): String {
    val safeCount = count.coerceAtLeast(0)
    return if (safeCount > 99) "99+" else safeCount.toString()
}

internal fun formatCoinBalance(balance: Int): String {
    val safeBalance = balance.coerceAtLeast(0)
    if (safeBalance < 10_000) {
        return NumberFormat.getIntegerInstance(Locale.US).format(safeBalance)
    }

    val divisor = if (safeBalance >= 1_000_000) 1_000_000 else 1_000
    if (divisor == 1_000 && safeBalance >= 999_950) return "1M"
    val suffix = if (divisor == 1_000_000) "M" else "K"
    val number = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 0
        maximumFractionDigits = 1
        isGroupingUsed = false
        roundingMode = RoundingMode.HALF_UP
    }.format(safeBalance.toDouble() / divisor)
    return "$number$suffix"
}

internal fun formatLevelNumber(levelId: String): String {
    val number = levelId.substringAfterLast('-', missingDelimiterValue = "").toIntOrNull()
    require(number != null && number > 0) { "Level ID '$levelId' must end with a positive level number." }
    return number.toString().padStart(2, '0')
}

data class GameHudLayout(
    val statusPanel: UiBounds,
    val topBar: UiBounds,
    val levelPanel: UiBounds,
    val levelColumn: UiBounds,
    val levelText: UiBounds,
    val movePanel: UiBounds,
    val carsPanel: UiBounds,
    val movesValue: UiBounds,
    val levelValue: UiBounds,
    val carsValue: UiBounds,
    val pauseButton: UiBounds,
    val undoButton: UiBounds,
    val clearPathButton: UiBounds,
    val slowMotionButton: UiBounds,
    val hintButton: UiBounds,
    val restartButton: UiBounds,
    val coinBalance: UiBounds,
    val coinPlus: UiBounds
) {
    val reservedBounds: List<UiBounds>
        get() = listOf(
            topBar,
            levelPanel,
            levelColumn,
            undoButton,
            clearPathButton,
            slowMotionButton,
            hintButton,
            coinBalance,
            coinPlus
        )

    val roadClearanceBounds: List<UiBounds>
        get() = reservedBounds

    companion object {
        fun create(screen: GameLayout, controls: GameControlsLayout): GameHudLayout =
            createLayout(screen.screenWidth, screen.screenHeight, controls)

        fun create(width: Float, height: Float, controls: GameControlsLayout): GameHudLayout =
            createLayout(width, height, controls)

        private fun createLayout(
            width: Float,
            height: Float,
            controls: GameControlsLayout
        ): GameHudLayout {
            val topBar = controls.topHud
            val topHudSprite = UiAssetCatalog.sprite("gameplay-top-hud")
            fun horizontalPanel(leftRatio: Float, rightRatio: Float) = UiBounds(
                topBar.left + topBar.width * leftRatio,
                topBar.bottom,
                topBar.width * (rightRatio - leftRatio),
                topBar.height
            )
            fun artworkRegion(left: Float, top: Float, right: Float, bottom: Float) = UiBounds(
                topBar.left + topBar.width * left / topHudSprite.width,
                topBar.bottom + topBar.height * (topHudSprite.height - bottom) / topHudSprite.height,
                topBar.width * (right - left) / topHudSprite.width,
                topBar.height * (bottom - top) / topHudSprite.height
            )

            val movePanel = horizontalPanel(0.125f, 0.365f)
            val levelPanelBounds = horizontalPanel(0.365f, 0.635f)
            val levelPanel = UiBounds(
                levelPanelBounds.left,
                topBar.bottom - topBar.height * LEVEL_COLUMN_BOTTOM_OFFSET_RATIO,
                levelPanelBounds.width,
                topBar.height * LEVEL_COLUMN_HEIGHT_SCALE
            )
            val levelColumnWidth = levelPanel.width * LEVEL_COLUMN_WIDTH_RATIO
            val levelColumn = UiBounds(
                topBar.left + (topBar.width - levelColumnWidth) / 2f,
                levelPanel.bottom,
                levelColumnWidth,
                levelPanel.height
            )
            val levelValue = UiBounds(
                levelColumn.left + levelColumn.width * 0.12f,
                levelColumn.bottom + levelColumn.height * 0.65f,
                levelColumn.width * 0.76f,
                levelColumn.height * 0.28f
            )
            val carsPanel = horizontalPanel(0.635f, 0.875f)
            val coinBalance = controls.coinBalance
            val coinPlus = controls.coinPlus

            return GameHudLayout(
                statusPanel = topBar,
                topBar = topBar,
                levelPanel = levelPanel,
                levelColumn = levelColumn,
                levelText = levelPanel,
                movePanel = movePanel,
                carsPanel = carsPanel,
                movesValue = artworkRegion(590f, 76f, 715f, 180f),
                levelValue = levelValue,
                carsValue = artworkRegion(1617f, 75f, 1806f, 181f),
                pauseButton = controls.pause,
                restartButton = controls.restart,
                undoButton = controls.undo,
                clearPathButton = controls.clearPath,
                slowMotionButton = controls.slowMotion,
                hintButton = controls.hint,
                coinBalance = coinBalance,
                coinPlus = coinPlus
            )
        }

        private const val LEVEL_COLUMN_HEIGHT_SCALE = 1.3f
        private const val LEVEL_COLUMN_BOTTOM_OFFSET_RATIO = 0.22f
        private const val LEVEL_COLUMN_WIDTH_RATIO = 0.84f
    }
}

internal fun fitHudTextScale(
    measuredWidth: Float,
    measuredHeight: Float,
    maxWidth: Float,
    maxHeight: Float? = null
): Float {
    val widthScale = if (measuredWidth > maxWidth) maxWidth / measuredWidth else 1f
    val heightScale = maxHeight?.let {
        if (measuredHeight > it) it / measuredHeight else 1f
    } ?: 1f
    return min(widthScale, heightScale)
}

internal const val HUD_COUNTER_PULSE_SECONDS = 0.34f

internal fun nextCounterPulse(
    previous: Int?,
    current: Int,
    remaining: Float,
    delta: Float,
    motionEnabled: Boolean
): Float = when {
    !motionEnabled -> 0f
    previous == null -> 0f
    previous != current -> HUD_COUNTER_PULSE_SECONDS
    else -> max(0f, remaining - delta.coerceAtLeast(0f))
}

internal fun wrapHintMessage(
    text: String,
    maxWidth: Float,
    measureWidth: (String) -> Float
): List<String> {
    require(maxWidth > 0f) { "Hint message width must be positive." }
    val words = text.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
    if (words.isEmpty()) return emptyList()

    val lines = mutableListOf<String>()
    var line = ""
    words.forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (line.isNotEmpty() && measureWidth(candidate) > maxWidth) {
            lines += line
            line = word
        } else {
            line = candidate
        }
    }
    lines += line
    return lines
}

private const val HINT_MESSAGE_PANEL_WIDTH_RATIO = 0.74f
private const val HINT_MESSAGE_PANEL_ASPECT_RATIO = 3f

internal fun hintMessageBounds(screen: GameLayout): UiBounds {
    val width = min(screen.screenWidth * HINT_MESSAGE_PANEL_WIDTH_RATIO, screen.screenHeight * 0.35f)
    val height = width / HINT_MESSAGE_PANEL_ASPECT_RATIO
    return UiBounds(
        (screen.screenWidth - width) / 2f,
        screen.screenHeight * 0.17f,
        width,
        height
    )
}

class GameHud(
    private val batch: SpriteBatch,
    private val shapes: ShapeRenderer,
    private val font: BitmapFont,
    private val uiTextures: Map<String, Texture>,
    private val unitsPerPixel: Float = 1f
) {
    private val layout = GlyphLayout()
    private val queuedText = ArrayList<QueuedText>(24)
    private var queuedTextCount = 0
    private var uiScale = 1f
    private var cachedScreen: GameLayout? = null
    private var cachedControls: GameControlsLayout? = null
    private var cachedHudLayout: GameHudLayout? = null
    private var cachedConfig: DeveloperScreenUiConfig? = null
    private var animationTime = 0f
    private val coinFaceTint = Color()
    private var previousMoves: Int? = null
    private var previousCarsCleared: Int? = null
    private var previousHintCount: Int? = null
    private var movesPulse = 0f
    private var carsPulse = 0f
    private var hintsPulse = 0f
    private var decorativeMotionEnabled = true
    private val developerConfig: DeveloperScreenUiConfig?
        get() = DeveloperUiConfigContext.current?.screen("gameplay")

    fun setDecorativeMotionEnabled(enabled: Boolean) {
        decorativeMotionEnabled = enabled
    }

    internal fun draw(
        levelId: String,
        moves: Int,
        screen: GameLayout,
        controls: GameControlsLayout,
        hint: String?,
        carsCleared: Int,
        totalCars: Int,
        undoEnabled: Boolean = false,
        pressedControl: GameControl? = null,
        uiScale: Float = 1f,
        hintsRemaining: Int = MAX_HINTS_PER_LEVEL,
        clearPathCharges: Int = 0,
        slowMotionCharges: Int = 0,
        delta: Float = 0f,
        coinBalance: Int = 0,
        selectedFeature: GameplayHudFeature? = null,
        popupContent: GameplayHudPopupContent? = null,
        clearPathActive: Boolean = false,
        slowMotionActive: Boolean = false
    ) {
        this.uiScale = (uiScale * (developerConfig?.fontScale ?: 1f)).coerceIn(0.5f, 2f)
        updateCounterAnimations(delta, moves, carsCleared, hintsRemaining)
        val hud = layoutFor(screen, controls)
        drawReferenceHud(
            hud,
            screen,
            formatLevelNumber(levelId),
            moves,
            carsCleared,
            totalCars,
            undoEnabled,
            pressedControl,
            hintsRemaining,
            clearPathCharges,
            slowMotionCharges,
            coinBalance,
            selectedFeature,
            popupContent,
            clearPathActive,
            slowMotionActive
        )
        if (hint != null && popupContent == null) {
            val hintBounds = hintMessageBounds(screen)
            drawHudSprite(HINT_MESSAGE_PANEL_PATH, hintBounds)
            drawHintMessage(hint, hintBounds)
        }
        flushText()
    }

    private fun drawHintMessage(message: String, bounds: UiBounds) {
        val maxWidth = bounds.width * HINT_MESSAGE_TEXT_WIDTH_RATIO
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        font.data.setScale(
            originalScaleX * HINT_MESSAGE_FONT_SCALE * uiScale,
            originalScaleY * HINT_MESSAGE_FONT_SCALE * uiScale
        )
        val lines = try {
            wrapHintMessage(message, maxWidth) { candidate ->
                layout.setText(font, candidate)
                layout.width
            }
        } finally {
            font.data.setScale(originalScaleX, originalScaleY)
        }
        if (lines.isEmpty()) return

        val maxTextHeight = bounds.height * HINT_MESSAGE_TEXT_HEIGHT_RATIO
        val lineAdvance = min(
            font.data.lineHeight * originalScaleY * HINT_MESSAGE_FONT_SCALE * uiScale,
            maxTextHeight / lines.size
        )
        val centerX = bounds.left + bounds.width * HINT_MESSAGE_CENTER_X_RATIO
        val centerY = bounds.bottom + bounds.height * HINT_MESSAGE_CENTER_Y_RATIO
        val firstBaseline = centerY + lineAdvance * (lines.size - 1) / 2f
        val lineMaxHeight = maxTextHeight / lines.size
        lines.forEachIndexed { index, line ->
            drawBoldFittedText(
                line,
                centerX,
                firstBaseline - lineAdvance * index,
                Color.WHITE,
                maxWidth,
                preferredScale = HINT_MESSAGE_FONT_SCALE,
                maxHeight = lineMaxHeight,
                boldness = HINT_MESSAGE_BOLDNESS
            )
        }
    }

    private fun drawReferenceHud(
        hud: GameHudLayout,
        screen: GameLayout,
        levelNumber: String,
        moves: Int,
        carsCleared: Int,
        totalCars: Int,
        undoEnabled: Boolean,
        pressedControl: GameControl?,
        hintsRemaining: Int,
        clearPathCharges: Int,
        slowMotionCharges: Int,
        coinBalance: Int,
        selectedFeature: GameplayHudFeature?,
        popupContent: GameplayHudPopupContent?,
        clearPathActive: Boolean,
        slowMotionActive: Boolean
    ) {
        drawHudSprite(TOP_HUD_PATH, hud.topBar)
        drawLevelColumn(hud.levelColumn, hud.levelValue, levelNumber)
        val popupFeature = selectedFeature ?: popupContent?.feature
        val popup = if (popupContent != null && popupFeature != null) {
            GameplayHudPopupLayout.create(
                screen.screenWidth,
                screen.screenHeight,
                screen.boardTop - screen.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO,
                hud.levelPanel.bottom
            )
        } else {
            null
        }
        drawDynamicCounter(
            moves.toString(),
            hud.movesValue,
            0.5f,
            0.85f,
            0.96f,
            movesPulse,
            preferredScale = 2f,
            maxHeightRatio = 0.92f
        )
        drawDynamicCounter(
            "$carsCleared/$totalCars",
            hud.carsValue,
            0.5f,
            0.85f,
            0.96f,
            carsPulse,
            preferredScale = 1.9f,
            maxHeightRatio = 0.92f
        )
        drawCoinBalancePanel(
            hud.coinBalance,
            hud.coinPlus,
            coinBalance,
            pressedControl == GameControl.DailyChallenges
        )
        if (popup != null && popupContent != null) {
            drawFeaturePopup(popup, popupContent)
        }
        drawFooterControl(
            hud.undoButton,
            GameplayHudFeature.UNDO,
            popupFeature,
            pressedControl == GameControl.Undo,
            enabled = undoEnabled
        )
        drawFooterControl(
            hud.clearPathButton,
            GameplayHudFeature.CLEAR_PATH,
            popupFeature,
            pressedControl == GameControl.ClearPath,
            active = clearPathActive
        )
        drawFooterControl(
            hud.slowMotionButton,
            GameplayHudFeature.SLOW_MOTION,
            popupFeature,
            pressedControl == GameControl.SlowMotion,
            enabled = !slowMotionActive
        )
        drawFooterControl(
            hud.hintButton,
            GameplayHudFeature.HINT,
            popupFeature,
            pressedControl == GameControl.Hint,
            animationScale = 1f + (sin(animationTime * 2.8f).toFloat() + 1f) * HINT_IDLE_PULSE_SCALE
        )
        drawFooterCountBadge(hud.hintButton, hintsRemaining, hintsPulse, idlePulse = true)
        if (clearPathCharges > 0) drawFooterCountBadge(hud.clearPathButton, clearPathCharges)
        if (slowMotionCharges > 0) drawFooterCountBadge(hud.slowMotionButton, slowMotionCharges)
    }

    private fun drawFooterControl(
        bounds: UiBounds,
        feature: GameplayHudFeature,
        selectedFeature: GameplayHudFeature?,
        pressed: Boolean,
        enabled: Boolean = true,
        active: Boolean = false,
        animationScale: Float = 1f
    ) {
        val selected = selectedFeature == feature
        if (selected && feature != GameplayHudFeature.CLEAR_PATH) {
            val glow = UiBounds(
                bounds.left - unitsPerPixel * 2f,
                bounds.bottom - unitsPerPixel * 2f,
                bounds.width + unitsPerPixel * 4f,
                bounds.height + unitsPerPixel * 4f
            )
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            fillRoundRectGeometry(glow, min(glow.width, glow.height) * 0.25f, HUD_SELECTION_GLOW)
            shapes.end()
        }
        val tint = when {
            !enabled -> HUD_DISABLED_TINT
            active -> HUD_ACTIVE_TINT
            else -> Color.WHITE
        }
        if (feature == GameplayHudFeature.CLEAR_PATH) {
            val inset = bounds.width * 0.08f
            drawHudSprite(POPUP_ICON_FRAME_PATH, bounds, pressed, tint, animationScale)
            drawHudSprite(
                feature.iconAssetPath,
                UiBounds(bounds.left + inset, bounds.bottom + inset, bounds.width - 2f * inset, bounds.height - 2f * inset),
                pressed,
                tint,
                animationScale
            )
        } else {
            drawHudSprite(feature.iconAssetPath, bounds, pressed, tint, animationScale)
        }
    }

    private fun drawCoinBalancePanel(panel: UiBounds, plus: UiBounds, balance: Int, pressed: Boolean) {
        val shadow = UiBounds(
            panel.left,
            panel.bottom - panel.height * 0.045f,
            panel.width,
            panel.height
        )
        fillRoundRect(shadow, shadow.height * 0.5f, HUD_COIN_SHADOW)
        fillRoundRect(panel, panel.height * 0.5f, HUD_COIN_BEZEL)
        val trimInset = panel.height * 0.024f
        val trim = UiBounds(
            panel.left + trimInset,
            panel.bottom + trimInset,
            panel.width - trimInset * 2f,
            panel.height - trimInset * 2f
        )
        fillRoundRect(trim, trim.height * 0.5f, HUD_COIN_BUTTON_RIM)
        val faceInset = panel.height * 0.06f
        val face = UiBounds(
            panel.left + faceInset,
            panel.bottom + faceInset,
            panel.width - faceInset * 2f,
            panel.height - faceInset * 2f
        )
        val colorPulse = (sin(animationTime * 1.4f).toFloat() + 1f) * 0.5f
        coinFaceTint.set(
            0.02f,
            0.49f + colorPulse * 0.035f,
            0.68f + colorPulse * 0.05f,
            1f
        )
        fillRoundRect(face, face.height * 0.5f, coinFaceTint)

        val coinSize = min(panel.height * 0.78f, panel.width * 0.2f)
        val coinIcon = UiBounds(
            panel.left + panel.width * 0.085f,
            panel.bottom + (panel.height - coinSize) / 2f,
            coinSize,
            coinSize
        )
        drawHudSprite(COIN_ICON_UI_PATH, coinIcon)
        drawHudSprite(PLUS_BUTTON_UI_PATH, plus, pressed)
        val textLeft = coinIcon.right + panel.width * 0.035f
        val textRight = plus.left - panel.height * 0.08f
        drawBoldFittedText(
            formatCoinBalance(balance),
            (textLeft + textRight) / 2f,
            panel.bottom + panel.height * 0.67f,
            Color.WHITE,
            (textRight - textLeft).coerceAtLeast(1f),
            preferredScale = 1.15f,
            maxHeight = panel.height * 0.68f,
            boldness = 0.8f
        )
    }

    private fun drawLevelColumn(panel: UiBounds, value: UiBounds, levelNumber: String) {
        val glowPadding = panel.height * 0.025f
        fillRoundRect(
            UiBounds(
                panel.left - glowPadding,
                panel.bottom,
                panel.width + glowPadding * 2f,
                panel.height
            ),
            panel.height * 0.24f,
            HUD_LEVEL_GLOW
        )
        fillRoundRect(panel, panel.height * 0.24f, HUD_LEVEL_BORDER)
        val inset = max(unitsPerPixel, panel.height * 0.035f)
        val interior = UiBounds(
            panel.left + inset,
            panel.bottom + inset,
            panel.width - inset * 2f,
            panel.height - inset * 2f
        )
        fillRoundRect(interior, panel.height * 0.2f, HUD_LEVEL_INTERIOR)
        drawBoldFittedText(
            "LEVEL",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.49f,
            Color.WHITE,
            panel.width * 0.74f,
            preferredScale = 0.9f,
            maxHeight = panel.height * 0.19f,
            boldness = 0.4f
        )
        drawDynamicCounter(
            levelNumber,
            value,
            0.5f,
            0.62f,
            0.94f,
            0f,
            preferredScale = 2.5f,
            maxHeightRatio = 1.05f
        )
        drawStars(
            3,
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.15f,
            min(panel.height * 0.16f, panel.width * 0.16f)
        )
    }

    private fun drawFeaturePopup(
        popup: GameplayHudPopupLayout,
        content: GameplayHudPopupContent
    ) {
        val panel = popup.panel
        drawHudSprite(POPUP_PANEL_PATH, panel)
        drawHudSprite(POPUP_ICON_FRAME_PATH, popup.icon)
        drawSpriteFit(content.feature.iconAssetPath, popup.featureIcon)
        content.iconBadgeCount?.let { drawFooterCountBadge(popup.featureIcon, it) }
        val dividerX = popup.icon.right + panel.width * 0.025f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HUD_CYAN
        shapes.rect(
            dividerX,
            popup.description.bottom,
            max(unitsPerPixel * 1.5f, panel.width * 0.0025f),
            popup.title.top - popup.description.bottom
        )
        shapes.end()

        drawBoldFittedText(
            content.feature.title,
            popup.title.left,
            popup.title.bottom + popup.title.height * 0.22f,
            Color.WHITE,
            popup.title.width,
            preferredScale = 1.08f,
            maxHeight = popup.title.height * 0.92f,
            boldness = 0.5f,
            leftAligned = true
        )
        drawPopupDescription(content.feature.description, popup.description)
        drawHudSprite(POPUP_COST_ROW_PATH, popup.costRow)
        drawHudSprite(POPUP_AVAILABLE_ROW_PATH, popup.availableRow)
        drawBoldFittedText(
            "COST: ${content.costLabel}",
            popup.costRow.left + popup.costRow.width / 2f,
            popup.costRow.bottom + popup.costRow.height * 0.57f,
            HUD_SELECTED_GOLD,
            popup.costRow.width * 0.92f,
            preferredScale = 0.9f,
            maxHeight = popup.costRow.height * 0.76f,
            boldness = 0.3f
        )
        drawBoldFittedText(
            "AVAILABLE: ${content.availableLabel}",
            popup.availableRow.left + popup.availableRow.width / 2f,
            popup.availableRow.bottom + popup.availableRow.height * 0.57f,
            HUD_POPUP_ACCENT,
            popup.availableRow.width * 0.92f,
            preferredScale = 0.9f,
            maxHeight = popup.availableRow.height * 0.76f,
            boldness = 0.3f
        )
        content.message?.let { message ->
            drawFittedText(
                message,
                popup.message.left + popup.message.width / 2f,
                popup.message.bottom + popup.message.height * 0.58f,
                HUD_POPUP_ERROR,
                popup.message.width,
                preferredScale = 0.95f,
                maxHeight = popup.message.height * 0.82f
            )
        }

        drawHudSprite(POPUP_CLOSE_PATH, popup.closeButton)
        drawHudSprite(
            POPUP_USE_PATH,
            popup.useButton,
            tint = if (content.useEnabled) Color.WHITE else HUD_DISABLED_TINT
        )
    }

    private fun drawPopupDescription(text: String, bounds: UiBounds) {
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        font.data.setScale(
            originalScaleX * POPUP_DESCRIPTION_SCALE * uiScale,
            originalScaleY * POPUP_DESCRIPTION_SCALE * uiScale
        )
        val lines = try {
            wrapHintMessage(text, bounds.width) { candidate ->
                layout.setText(font, candidate)
                layout.width
            }
        } finally {
            font.data.setScale(originalScaleX, originalScaleY)
        }
        if (lines.isEmpty()) return
        val lineAdvance = bounds.height / lines.size
        val firstBaseline = bounds.bottom + bounds.height / 2f +
            lineAdvance * (lines.size - 1) / 2f
        lines.forEachIndexed { index, line ->
            drawFittedText(
                line,
                bounds.left,
                firstBaseline - lineAdvance * index,
                Color.WHITE,
                bounds.width,
                preferredScale = POPUP_DESCRIPTION_SCALE,
                maxHeight = lineAdvance,
                leftAligned = true
            )
        }
    }

    private fun updateCounterAnimations(delta: Float, moves: Int, carsCleared: Int, hintsRemaining: Int) {
        val elapsed = delta.coerceAtLeast(0f)
        animationTime = if (decorativeMotionEnabled) animationTime + elapsed else 0f
        movesPulse = nextCounterPulse(
            previousMoves,
            moves,
            movesPulse,
            elapsed,
            decorativeMotionEnabled
        ).also { previousMoves = moves }
        carsPulse = nextCounterPulse(
            previousCarsCleared,
            carsCleared,
            carsPulse,
            elapsed,
            decorativeMotionEnabled
        )
            .also { previousCarsCleared = carsCleared }
        hintsPulse = nextCounterPulse(
            previousHintCount,
            hintsRemaining,
            hintsPulse,
            elapsed,
            decorativeMotionEnabled
        )
            .also { previousHintCount = hintsRemaining }
    }

    private fun counterScale(remaining: Float): Float {
        val progress = (remaining / HUD_COUNTER_PULSE_SECONDS).coerceIn(0f, 1f)
        return 1f + COUNTER_PULSE_SCALE * progress * progress
    }

    private fun drawDynamicCounter(
        text: String,
        bounds: UiBounds,
        centerRatio: Float,
        baselineRatio: Float,
        maxWidthRatio: Float,
        pulse: Float,
        preferredScale: Float,
        maxHeightRatio: Float = 0.62f
    ) {
        val horizontalPadding = bounds.width * 0.04f
        drawBoldFittedText(
            text,
            bounds.left + bounds.width * centerRatio,
            bounds.bottom + bounds.height * (baselineRatio + 0.05f),
            HUD_COUNTER_GOLD,
            bounds.width * maxWidthRatio - horizontalPadding * 2f,
            preferredScale * counterScale(pulse),
            bounds.height * maxHeightRatio,
            boldness = 1f
        )
    }

    private fun drawFooterCountBadge(
        bounds: UiBounds,
        count: Int,
        pulse: Float = 0f,
        idlePulse: Boolean = false
    ) {
        val centerX = bounds.left + bounds.width * 0.78f
        val centerY = bounds.bottom + bounds.height * 0.81f
        val radius = min(bounds.width * 0.2f, bounds.height * 0.2f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HINT_BADGE_CENTER
        shapes.circle(centerX, centerY, radius, 40)
        shapes.end()
        val idleScale = if (idlePulse && decorativeMotionEnabled) {
            1f + (sin(animationTime * 2.8f).toFloat() + 1f) * 0.01f
        } else {
            1f
        }
        val countText = formatHintBadgeCount(count)
        val preferredScale = when (countText.length) {
            1 -> 1.8f
            2 -> 1.5f
            else -> 1.25f
        }
        drawBoldFittedText(
            countText,
            centerX,
            centerY + radius * 0.3f,
            Color.WHITE,
            radius * 1.55f,
            counterScale(pulse) * idleScale * preferredScale,
            radius * 1.25f,
            boldness = 1f
        )
    }

    private fun drawHudSprite(
        path: String,
        bounds: UiBounds,
        pressed: Boolean = false,
        tint: Color = Color.WHITE,
        animationScale: Float = 1f
    ) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val pressScale = (if (pressed) HUD_PRESS_SCALE else 1f) * animationScale
        val width = bounds.width * pressScale
        val height = bounds.height * pressScale
        batch.begin()
        batch.color = tint
        batch.draw(
            texture,
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
        batch.color = Color.WHITE
        batch.end()
    }

    private fun layoutFor(screen: GameLayout, controls: GameControlsLayout): GameHudLayout {
        val config = developerConfig
        if (cachedScreen != screen || cachedControls != controls || cachedConfig != config) {
            cachedScreen = screen
            cachedControls = controls
            cachedConfig = config
            cachedHudLayout = GameHudLayout.create(screen, controls)
        }
        return cachedHudLayout
            ?: error("The HUD layout has not been initialized.")
    }

    fun drawWinOverlay(stats: LevelCompletionStats, screen: GameLayout, ui: GameUiLayout) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.91f, 0.95f, 0.97f, 0.88f)
        shapes.rect(0f, 0f, screen.screenWidth, screen.screenHeight)
        shapes.end()
        val panel = ui.completionPanel
        drawHudPanel(panel)
        drawStars(3, panel.left + panel.width / 2f, panel.top - panel.height * 0.16f, min(34f, panel.height * 0.12f))
        val banner = UiBounds(
            panel.left + panel.width * 0.1f,
            panel.bottom + panel.height * 0.62f,
            panel.width * 0.8f,
            panel.height * 0.16f
        )
        fillRoundRect(banner, banner.height * 0.35f, VICTORY_RED)
        drawText("LEVEL COMPLETE", banner.left + banner.width / 2f, banner.bottom + banner.height * 0.32f, Color.WHITE)
        drawText(
            "MOVES ${stats.moves}  CARS ${stats.carsCleared}",
            panel.left + panel.width / 2f,
            panel.bottom + panel.height * 0.39f,
            TEXT_COLOR
        )
        flushText()
    }

    private fun drawText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        leftAligned: Boolean = false
    ) {
        layout.setText(font, text)
        val queued = if (queuedTextCount < queuedText.size) {
            queuedText[queuedTextCount]
        } else {
            QueuedText().also(queuedText::add)
        }
        queued.text = text
        queued.x = GameFont.snapToPixel(
            if (leftAligned) centerX else centerX - layout.width / 2f,
            unitsPerPixel
        )
        queued.y = GameFont.snapToPixel(baselineY, unitsPerPixel)
        queued.color = color
        queued.scaleX = font.data.scaleX
        queued.scaleY = font.data.scaleY
        queuedTextCount++
    }

    private fun flushText() {
        if (queuedTextCount == 0) return
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        batch.begin()
        repeat(queuedTextCount) { index ->
            val text = queuedText[index]
            font.data.setScale(text.scaleX, text.scaleY)
            font.color = text.color
            font.draw(batch, text.text, text.x, text.y)
        }
        batch.end()
        font.data.setScale(originalScaleX, originalScaleY)
        font.color = Color.WHITE
        queuedTextCount = 0
    }

    private fun drawFittedText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        maxWidth: Float,
        preferredScale: Float = 1f,
        maxHeight: Float? = null,
        leftAligned: Boolean = false
    ) {
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        val scaledPreferredScale = preferredScale * uiScale
        font.data.setScale(originalScaleX * scaledPreferredScale, originalScaleY * scaledPreferredScale)
        layout.setText(font, text)
        val scale = fitHudTextScale(layout.width, layout.height, maxWidth, maxHeight)
        font.data.setScale(
            originalScaleX * scaledPreferredScale * scale,
            originalScaleY * scaledPreferredScale * scale
        )
        drawText(text, centerX, baselineY, color, leftAligned)
        font.data.setScale(originalScaleX, originalScaleY)
    }

    private fun drawBoldFittedText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        maxWidth: Float,
        preferredScale: Float = 1f,
        maxHeight: Float? = null,
        boldness: Float = 0.45f,
        leftAligned: Boolean = false
    ) {
        val offset = unitsPerPixel * boldness
        drawFittedText(
            text,
            centerX - offset,
            baselineY,
            color,
            maxWidth,
            preferredScale,
            maxHeight,
            leftAligned
        )
        drawFittedText(
            text,
            centerX + offset,
            baselineY,
            color,
            maxWidth,
            preferredScale,
            maxHeight,
            leftAligned
        )
    }

    private fun drawSpriteFit(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = uiTextures[path]
            ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = minOf(bounds.width / texture.width, bounds.height / texture.height)
        val spriteWidth = texture.width * spriteScale
        val spriteHeight = texture.height * spriteScale
        batch.begin()
        batch.color = tint
        batch.draw(
            texture,
            bounds.left + (bounds.width - spriteWidth) / 2f,
            bounds.bottom + (bounds.height - spriteHeight) / 2f,
            spriteWidth,
            spriteHeight
        )
        batch.color = Color.WHITE
        batch.end()
    }

    private fun drawSpriteFit(path: String, bounds: UiBounds) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val scale = minOf(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * scale
        val height = texture.height * scale
        drawSprite(
            path,
            UiBounds(
                bounds.left + (bounds.width - width) / 2f,
                bounds.bottom + (bounds.height - height) / 2f,
                width,
                height
            )
        )
    }

    private fun drawSprite(path: String, bounds: UiBounds) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.end()
    }

    private fun drawHudPanel(
        bounds: UiBounds,
        borderColor: Color = BUTTON_BORDER,
        borderThickness: Float = 2f,
        fillColor: Color = PANEL_COLOR,
        pressed: Boolean = false
    ) {
        val radius = min(bounds.height * 0.16f, bounds.width * 0.12f) *
            (developerConfig?.borderRadiusScale ?: 1f)
        val inset = borderThickness.coerceAtMost(min(bounds.width, bounds.height) / 2f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(
            UiBounds(bounds.left, bounds.bottom - if (pressed) 1f else 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRectGeometry(bounds, radius, configuredButtonColor(borderColor))
        fillRoundRectGeometry(
            UiBounds(bounds.left + inset, bounds.bottom + inset, bounds.width - inset * 2f, bounds.height - inset * 2f),
            max(1f, radius - inset),
            if (pressed) configuredButtonColor(BUTTON_PRESSED_COLOR) else configuredPanelColor(fillColor)
        )
        shapes.end()
    }

    private fun configuredButtonColor(fallback: Color): Color =
        developerConfig?.buttonColor?.let(Color::valueOf) ?: fallback

    private fun configuredPanelColor(fallback: Color): Color =
        developerConfig?.panelColor?.let(Color::valueOf) ?: fallback

    private fun drawStars(count: Int, centerX: Float, centerY: Float, size: Float) {
        val iconWidth = size * 1.02f
        val gap = size * 0.08f
        val total = iconWidth * 3f + gap * 2f
        repeat(3) { index ->
            val path = if (index < count.coerceIn(0, 3)) ScreenUi.STAR_GOLD_PATH else ScreenUi.STAR_OUTLINE_PATH
            drawSpriteFit(
                path,
                UiBounds(centerX - total / 2f + index * (iconWidth + gap), centerY - size / 2f, iconWidth, size)
            )
        }
    }

    private fun fillRoundRect(bounds: UiBounds, requestedRadius: Float, color: Color) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        fillRoundRectGeometry(bounds, requestedRadius, color)
        shapes.end()
    }

    private fun fillRoundRectGeometry(bounds: UiBounds, requestedRadius: Float, color: Color) {
        val radius = min(requestedRadius, min(bounds.width, bounds.height) / 2f).coerceAtLeast(0f)
        shapes.color = color
        shapes.rect(bounds.left + radius, bounds.bottom, max(0f, bounds.width - radius * 2f), bounds.height)
        shapes.rect(bounds.left, bounds.bottom + radius, bounds.width, max(0f, bounds.height - radius * 2f))
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.bottom + radius, radius, 20)
        shapes.circle(bounds.right - radius, bounds.top - radius, radius, 20)
        shapes.circle(bounds.left + radius, bounds.top - radius, radius, 20)
    }

    private class QueuedText {
        var text: String = ""
        var x = 0f
        var y = 0f
        var color = Color.WHITE
        var scaleX = 1f
        var scaleY = 1f
    }

    companion object {
        const val MAX_HINTS_PER_LEVEL = 3
        private const val TOP_HUD_PATH = "ui/hud/gameplay-top-hud.png"
        private const val HINT_MESSAGE_PANEL_PATH = "ui/hud/gameplay-hint-message-panel.png"
        private const val COIN_ICON_UI_PATH = "ui/hud/gameplay-coin-icon.png"
        private const val PLUS_BUTTON_UI_PATH = "ui/hud/gameplay-plus-button.png"
        private const val POPUP_PANEL_PATH = "ui/hud/gameplay-popup-panel.png"
        private const val POPUP_ICON_FRAME_PATH = "ui/hud/gameplay-popup-icon-frame.png"
        private const val POPUP_CLOSE_PATH = "ui/hud/gameplay-popup-close.png"
        private const val POPUP_COST_ROW_PATH = "ui/hud/gameplay-popup-cost-row.png"
        private const val POPUP_AVAILABLE_ROW_PATH = "ui/hud/gameplay-popup-available-row.png"
        private const val POPUP_USE_PATH = "ui/hud/gameplay-popup-use-button.png"
        private const val COUNTER_PULSE_SCALE = 0.2f
        private const val HINT_IDLE_PULSE_SCALE = 0.025f
        private const val HINT_MESSAGE_FONT_SCALE = 0.95f
        private const val HINT_MESSAGE_TEXT_WIDTH_RATIO = 0.68f
        private const val HINT_MESSAGE_TEXT_HEIGHT_RATIO = 0.62f
        private const val HINT_MESSAGE_CENTER_X_RATIO = 0.65f
        private const val HINT_MESSAGE_CENTER_Y_RATIO = 0.53f
        private const val HINT_MESSAGE_BOLDNESS = 0.3f
        private const val HUD_PRESS_SCALE = 0.94f
        private const val POPUP_DESCRIPTION_SCALE = 0.98f
        val TEXT_COLOR = Color.valueOf("243542")
        val LABEL_COLOR = Color.valueOf("657986")
        val AMBER = Color.valueOf("9B661F")
        private val HUD_COUNTER_GOLD = Color.valueOf("FFCB05")
        private val HUD_DISABLED_TINT = Color(0.74f, 0.79f, 0.84f, 1f)
        private val HUD_SELECTED_GOLD = Color.valueOf("FFC83D")
        private val HUD_COIN_SHADOW = Color(0.005f, 0.035f, 0.08f, 0.55f)
        private val HUD_COIN_BEZEL = Color.valueOf("07527D")
        private val HUD_COIN_BUTTON_RIM = Color.valueOf("D89F35")
        private val HUD_LEVEL_GLOW = Color(0.04f, 0.63f, 1f, 0.2f)
        private val HUD_LEVEL_BORDER = Color.valueOf("128DE5")
        private val HUD_LEVEL_INTERIOR = Color.valueOf("061C38")
        private val HUD_SELECTION_GLOW = Color(1f, 0.74f, 0.12f, 0.34f)
        private val HUD_CYAN = Color.valueOf("19C7FF")
        private val HUD_ACTIVE_TINT = Color(0.8f, 1f, 0.82f, 1f)
        private val HUD_BUTTON_FILL = Color.valueOf("102943")
        private val HUD_POPUP_ACCENT = Color.valueOf("8EDFFF")
        private val HUD_POPUP_ERROR = Color.valueOf("FF7777")
        private val HINT_BADGE_CENTER = Color.valueOf("F22D24")
        val LABEL_DISABLED = Color.valueOf("87949D")
        val BUTTON_COLOR = Color.valueOf("247F79")
        val BUTTON_BORDER = Color.valueOf("1C6A65")
        val BUTTON_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.16f)
        val BUTTON_DISABLED = Color.valueOf("E1E7EC")
        val PANEL_COLOR = Color.valueOf("FFFFFF")
        val STATUS_PANEL_COLOR = Color.valueOf("F6F9FB")
        private val BUTTON_PRESSED_COLOR = Color.valueOf("E5F0F0")
        val VICTORY_RED = Color(0.92f, 0.18f, 0.26f, 1f)
    }
}
