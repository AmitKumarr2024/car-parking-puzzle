package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.NinePatch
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

internal fun footerCountBadgeBounds(
    button: UiBounds,
    availableRightSpace: Float = Float.POSITIVE_INFINITY
): UiBounds {
    val badgeSize = min(button.width, button.height) * 0.32f
    val radius = badgeSize / 2f
    val offset = badgeSize * 0.1f
    val rightOverhang = min(radius, availableRightSpace.coerceAtLeast(0f))
    val centerX = button.right - radius + rightOverhang
    return UiBounds(
        centerX - radius,
        button.top - radius + offset,
        badgeSize,
        badgeSize
    )
}

internal fun hintFooterCountBadgeBounds(button: UiBounds): UiBounds {
    val badgeSize = min(button.width, button.height) * 0.46f
    val offset = badgeSize * 0.15f
    return UiBounds(
        button.right - badgeSize + offset,
        button.top - badgeSize + offset,
        badgeSize,
        badgeSize
    )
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
    val headerBounds: UiBounds,
    val levelPanel: UiBounds,
    val movePanel: UiBounds,
    val carsPanel: UiBounds,
    val movesIcon: UiBounds,
    val movesLabel: UiBounds,
    val movesValue: UiBounds,
    val levelValue: UiBounds,
    val carsIcon: UiBounds,
    val carsLabel: UiBounds,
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
            headerBounds,
            undoButton,
            clearPathButton,
            slowMotionButton,
            hintButton,
            coinBalance,
            coinPlus
        )

    val roadClearanceBounds: List<UiBounds>
        get() = reservedBounds

    fun bottomHudTop(clearPathCharges: Int, slowMotionCharges: Int): Float {
        var top = maxOf(
            undoButton.top,
            clearPathButton.top,
            slowMotionButton.top,
            hintButton.top,
            coinBalance.top,
            coinPlus.top,
            hintFooterCountBadgeBounds(hintButton).top
        )
        if (clearPathCharges > 0) {
            top = max(
                top,
                footerCountBadgeBounds(
                    clearPathButton,
                    (coinBalance.left - clearPathButton.right).coerceAtLeast(0f)
                ).top
            )
        }
        if (slowMotionCharges > 0) {
            top = max(
                top,
                footerCountBadgeBounds(
                    slowMotionButton,
                    (hintButton.left - slowMotionButton.right).coerceAtLeast(0f)
                ).top
            )
        }
        return top
    }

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
            require(width > 0f && height > 0f)
            val movePanel = controls.movesPanel
            val levelPanel = controls.levelShield
            val carsPanel = controls.carsPanel
            fun centeredIcon(panel: UiBounds, widthRatio: Float): UiBounds {
                val size = min(panel.height * 0.52f, panel.width * widthRatio)
                return UiBounds(
                    panel.left + panel.width * 0.075f,
                    panel.bottom + (panel.height - size) / 2f,
                    size,
                    size
                )
            }
            val movesIcon = centeredIcon(movePanel, 0.2f)
            val movesLabel = UiBounds(
                movesIcon.right + movePanel.width * 0.025f,
                movePanel.bottom,
                movePanel.width * 0.43f,
                movePanel.height
            )
            val movesValue = UiBounds(
                movePanel.right - movePanel.width * 0.25f,
                movePanel.bottom + movePanel.height * 0.12f,
                movePanel.width * 0.21f,
                movePanel.height * 0.76f
            )
            val carsIcon = centeredIcon(carsPanel, 0.2f)
            val carsLabel = UiBounds(
                carsIcon.right + carsPanel.width * 0.015f,
                carsPanel.bottom,
                carsPanel.width * 0.31f,
                carsPanel.height
            )
            val carsValue = UiBounds(
                carsPanel.right - carsPanel.width * 0.39f,
                carsPanel.bottom + carsPanel.height * 0.12f,
                carsPanel.width * 0.35f,
                carsPanel.height * 0.76f
            )
            val levelValue = UiBounds(
                levelPanel.left + levelPanel.width * 0.3f,
                levelPanel.bottom + levelPanel.height * 0.58f,
                levelPanel.width * 0.4f,
                levelPanel.height * 0.28f
            )

            return GameHudLayout(
                headerBounds = controls.headerBounds,
                levelPanel = levelPanel,
                movePanel = movePanel,
                carsPanel = carsPanel,
                movesIcon = movesIcon,
                movesLabel = movesLabel,
                movesValue = movesValue,
                levelValue = levelValue,
                carsIcon = carsIcon,
                carsLabel = carsLabel,
                carsValue = carsValue,
                pauseButton = controls.pause,
                restartButton = controls.restart,
                undoButton = controls.undo,
                clearPathButton = controls.clearPath,
                slowMotionButton = controls.slowMotion,
                hintButton = controls.hint,
                coinBalance = controls.coinBalance,
                coinPlus = controls.coinPlus
            )
        }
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
internal const val HUD_COIN_BALANCE_ROLL_SECONDS = 0.36f
private const val HUD_COIN_BALANCE_ROLL_DISTANCE_RATIO = 0.14f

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

internal fun coinBalanceRollOffsetRatio(
    direction: Int,
    elapsed: Float,
    motionEnabled: Boolean
): Float {
    if (!motionEnabled || direction == 0) return 0f
    val progress = (elapsed / HUD_COIN_BALANCE_ROLL_SECONDS).coerceIn(0f, 1f)
    val easedProgress = progress * progress * (3f - 2f * progress)
    return -direction.coerceIn(-1, 1) *
        HUD_COIN_BALANCE_ROLL_DISTANCE_RATIO * (1f - easedProgress)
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

internal data class HintMessageTextLayout(
    val lines: List<String>,
    val scale: Float,
    val lineAdvance: Float,
    val heading: String? = null,
    val headingGap: Float = 0f
)

internal data class ClearPathHintMessage(
    val heading: String,
    val instruction: String
)

private val CLEAR_PATH_HINT_MESSAGE_PATTERN =
    Regex("^Clear Path \\((\\d+) moves\\):\\s*(.+)$", RegexOption.IGNORE_CASE)
private const val HINT_MESSAGE_HEADING_GAP_RATIO = 0.35f

internal fun splitClearPathHintMessage(text: String): ClearPathHintMessage? {
    val match = CLEAR_PATH_HINT_MESSAGE_PATTERN.matchEntire(text.trim()) ?: return null
    return ClearPathHintMessage(
        heading = "Clear Path (${match.groupValues[1]} moves)",
        instruction = match.groupValues[2].trim().replaceFirstChar(Char::uppercase)
    )
}

internal fun layoutHintMessageText(
    text: String,
    maxWidth: Float,
    maxHeight: Float,
    lineHeight: Float,
    measureWidth: (String) -> Float
): HintMessageTextLayout {
    require(maxWidth > 0f && maxHeight > 0f && lineHeight > 0f)
    val clearPathMessage = splitClearPathHintMessage(text)
    val lines = wrapHintMessage(clearPathMessage?.instruction ?: text, maxWidth, measureWidth)
    if (lines.isEmpty()) return HintMessageTextLayout(emptyList(), 1f, 0f)

    val heading = clearPathMessage?.heading
    val headingGapRatio = if (heading == null) 0f else HINT_MESSAGE_HEADING_GAP_RATIO
    val widestLine = max(
        lines.maxOf(measureWidth),
        heading?.let(measureWidth) ?: 0f
    )
    val widthScale = if (widestLine > maxWidth) maxWidth / widestLine else 1f
    val lineCount = lines.size + if (heading == null) 0 else 1
    val heightScale = maxHeight / (lineHeight * (lineCount + headingGapRatio))
    val scale = min(1f, min(widthScale, heightScale))
    val scaledLineAdvance = lineHeight * scale
    return HintMessageTextLayout(
        lines = lines,
        scale = scale,
        lineAdvance = scaledLineAdvance,
        heading = heading,
        headingGap = scaledLineAdvance * headingGapRatio
    )
}

private const val HINT_MESSAGE_PANEL_WIDTH_RATIO = 0.96f
private const val HINT_MESSAGE_PANEL_MAX_HEIGHT_RATIO = 0.44f
private const val HINT_MESSAGE_PANEL_ASPECT_RATIO = 3f
private const val HINT_MESSAGE_PANEL_BOTTOM_RATIO = 0.06f
private const val HINT_MESSAGE_FOOTER_CLEARANCE_RATIO = 0.01f
private const val HINT_MESSAGE_ROAD_CLEARANCE_RATIO = 0.006f

internal fun hintMessageBounds(screen: GameLayout, controls: GameControlsLayout): UiBounds {
    val requestedWidth = min(
        screen.screenWidth * HINT_MESSAGE_PANEL_WIDTH_RATIO,
        screen.screenHeight * HINT_MESSAGE_PANEL_MAX_HEIGHT_RATIO
    )
    val footerTop = controls.footerButtons.maxOf { it.top }
    val bottom = max(
        screen.screenHeight * HINT_MESSAGE_PANEL_BOTTOM_RATIO,
        footerTop + screen.screenHeight * HINT_MESSAGE_FOOTER_CLEARANCE_RATIO
    )
    val boardRoadBottom =
        screen.boardBottom - screen.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
    val safeTop = boardRoadBottom -
        max(4f, screen.screenHeight * HINT_MESSAGE_ROAD_CLEARANCE_RATIO)
    val height = min(
        requestedWidth / HINT_MESSAGE_PANEL_ASPECT_RATIO,
        (safeTop - bottom).coerceAtLeast(1f)
    )
    val width = height * HINT_MESSAGE_PANEL_ASPECT_RATIO
    return UiBounds(
        (screen.screenWidth - width) / 2f,
        bottom,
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
    private val gameplayTopHud = GameplayTopHud(batch, uiTextures)
    private var popupPanelNinePatch: NinePatch? = null
    private var popupPanelNinePatchScale: Float? = null
    private var uiScale = 1f
    private var cachedScreen: GameLayout? = null
    private var cachedControls: GameControlsLayout? = null
    private var cachedHudLayout: GameHudLayout? = null
    private var cachedConfig: DeveloperScreenUiConfig? = null
    private var animationTime = 0f
    private val coinFaceTint = Color()
    private var previousHintCount: Int? = null
    private var hintsPulse = 0f
    private var previousCoinBalance: Int? = null
    private var coinBalanceRollDirection = 0
    private var coinBalanceRollElapsed = HUD_COIN_BALANCE_ROLL_SECONDS
    private var decorativeMotionEnabled = true
    private val shieldVertices = FloatArray(18)
    private val shieldGradientColor = Color()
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
        earnedStars: Int = 0,
        selectedFeature: GameplayHudFeature? = null,
        popupContent: GameplayHudPopupContent? = null,
        clearPathActive: Boolean = false,
        slowMotionActive: Boolean = false
    ) {
        this.uiScale = (uiScale * (developerConfig?.fontScale ?: 1f)).coerceIn(0.5f, 2f)
        updateCounterAnimations(delta, hintsRemaining, coinBalance)
        val hud = layoutFor(screen, controls)
        drawReferenceHud(
            hud,
            screen,
            formatLevelNumber(levelId),
            moves,
            carsCleared,
            totalCars,
            earnedStars.coerceIn(0, 3),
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
            val hintBounds = hintMessageBounds(screen, controls)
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
        val maxTextHeight = bounds.height * HINT_MESSAGE_TEXT_HEIGHT_RATIO
        val messageLayout = try {
            layoutHintMessageText(
                message,
                maxWidth,
                maxTextHeight,
                font.data.lineHeight * originalScaleY * HINT_MESSAGE_FONT_SCALE * uiScale
            ) { candidate ->
                layout.setText(font, candidate)
                layout.width
            }
        } finally {
            font.data.setScale(originalScaleX, originalScaleY)
        }
        if (messageLayout.lines.isEmpty()) return

        val lineAdvance = messageLayout.lineAdvance
        val centerX = bounds.left + bounds.width * HINT_MESSAGE_CENTER_X_RATIO
        val centerY = bounds.bottom + bounds.height * HINT_MESSAGE_CENTER_Y_RATIO
        val lineCount = messageLayout.lines.size + if (messageLayout.heading == null) 0 else 1
        val blockHeight = lineAdvance * lineCount + messageLayout.headingGap
        var baselineY = centerY + blockHeight / 2f - lineAdvance / 2f
        val textBounds = UiBounds(
            centerX - maxWidth / 2f,
            bounds.bottom,
            maxWidth,
            bounds.height
        )
        messageLayout.heading?.let { heading ->
            drawRichTextLine(
                listOf(heading to HUD_COUNTER_GOLD),
                textBounds,
                baselineY,
                preferredScale = HINT_MESSAGE_FONT_SCALE * messageLayout.scale,
                maxHeight = lineAdvance,
                boldness = HINT_MESSAGE_BOLDNESS * 1.5f
            )
            baselineY -= lineAdvance + messageLayout.headingGap
        }
        val messageColor = if (messageLayout.heading == null) Color.WHITE else HUD_SHIELD_CYAN
        messageLayout.lines.forEach { line ->
            drawBoldFittedText(
                line,
                centerX,
                baselineY,
                messageColor,
                maxWidth,
                preferredScale = HINT_MESSAGE_FONT_SCALE * messageLayout.scale,
                maxHeight = lineAdvance,
                boldness = HINT_MESSAGE_BOLDNESS * if (messageLayout.heading == null) 1f else 1.35f
            )
            baselineY -= lineAdvance
        }
    }

    private fun drawReferenceHud(
        hud: GameHudLayout,
        screen: GameLayout,
        levelNumber: String,
        moves: Int,
        carsCleared: Int,
        totalCars: Int,
        earnedStars: Int,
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
        drawTopHud(
            hud,
            levelNumber,
            moves,
            carsCleared,
            totalCars,
            earnedStars
        )
        val popupFeature = selectedFeature ?: popupContent?.feature
        drawCoinBalancePanel(
            hud.coinBalance,
            hud.coinPlus,
            coinBalance,
            pressedControl == GameControl.DailyChallenges
        )
        if (popupContent != null && popupFeature != null) {
            val boardTop = screen.boardTop -
                screen.screenHeight * GAMEPLAY_BOARD_ROAD_ALIGNMENT_RATIO
            drawFeaturePopup(
                GameplayHudPopupLayout.create(
                    screen.screenWidth,
                    screen.screenHeight,
                    boardTop,
                    hud.levelPanel.bottom,
                    hud.bottomHudTop(clearPathCharges, slowMotionCharges),
                    showWatchAdButton = popupContent.watchAdVisible
                ),
                popupContent
            )
        }
        drawFooterControl(
            hud.undoButton,
            GameplayHudFeature.UNDO,
            pressedControl == GameControl.Undo,
            enabled = undoEnabled
        )
        drawFooterControl(
            hud.clearPathButton,
            GameplayHudFeature.CLEAR_PATH,
            pressedControl == GameControl.ClearPath,
            active = clearPathActive
        )
        drawFooterControl(
            hud.slowMotionButton,
            GameplayHudFeature.SLOW_MOTION,
            pressedControl == GameControl.SlowMotion,
            enabled = !slowMotionActive
        )
        drawFooterControl(
            hud.hintButton,
            GameplayHudFeature.HINT,
            pressedControl == GameControl.Hint,
            animationScale = 1f + (sin(animationTime * 2.8f).toFloat() + 1f) * HINT_IDLE_PULSE_SCALE
        )
        drawFooterCountBadge(
            hud.hintButton,
            hintsRemaining,
            hintsPulse,
            idlePulse = true,
            availableRightSpace = (screen.screenWidth - hud.hintButton.right).coerceAtLeast(0f),
            badgeBounds = hintFooterCountBadgeBounds(hud.hintButton)
        )
        if (clearPathCharges > 0) {
            drawFooterCountBadge(
                hud.clearPathButton,
                clearPathCharges,
                availableRightSpace = (hud.coinBalance.left - hud.clearPathButton.right).coerceAtLeast(0f)
            )
        }
        if (slowMotionCharges > 0) {
            drawFooterCountBadge(
                hud.slowMotionButton,
                slowMotionCharges,
                availableRightSpace = (hud.hintButton.left - hud.slowMotionButton.right).coerceAtLeast(0f)
            )
        }
    }

    private fun drawTopHud(
        hud: GameHudLayout,
        levelNumber: String,
        moves: Int,
        carsCleared: Int,
        totalCars: Int,
        earnedStars: Int
    ) {
        val topHud = gameplayTopHud.draw(hud.headerBounds)
        drawDynamicCounter(
            moves.toString(),
            topHud.movesCounter,
            centerRatio = 0.5f,
            baselineRatio = 0.95f,
            maxWidthRatio = 0.98f,
            pulse = 0f,
            preferredScale = 1.75f,
            maxHeightRatio = 0.96f
        )
        drawDynamicCounter(
            "$carsCleared/$totalCars",
            topHud.carsCounter,
            centerRatio = 0.5f,
            baselineRatio = 0.95f,
            maxWidthRatio = 0.98f,
            pulse = 0f,
            preferredScale = 1.7f,
            maxHeightRatio = 0.96f
        )
        drawDynamicCounter(
            levelNumber,
            topHud.levelCounter,
            centerRatio = 0.5f,
            baselineRatio = 0.98f,
            maxWidthRatio = 0.96f,
            pulse = 0f,
            preferredScale = 2.05f,
            maxHeightRatio = 0.9f
        )
        drawReferenceStars(earnedStars, topHud.stars)
    }

    private fun drawReferenceStars(count: Int, bounds: UiBounds) {
        val iconWidth = bounds.width / 3.2f
        val iconHeight = min(bounds.height, iconWidth * 44f / 64f)
        val gap = (bounds.width - iconWidth * 3f) / 2f
        repeat(3) { index ->
            val starBounds = UiBounds(
                bounds.left + index * (iconWidth + gap),
                bounds.bottom + (bounds.height - iconHeight) / 2f,
                iconWidth,
                iconHeight
            )
            if (index >= count.coerceIn(0, 3)) {
                drawHudSprite(GameplayTopHud.STAR_ART_PATH, starBounds, preserveAspectRatio = true)
                drawHudSprite(ScreenUi.STAR_OUTLINE_PATH, starBounds, preserveAspectRatio = true)
            }
        }
    }

    private fun drawHeaderPanel(bounds: UiBounds) {
        val glowPadding = max(unitsPerPixel * 2f, bounds.height * 0.055f)
        val glow = UiBounds(
            bounds.left - glowPadding,
            bounds.bottom - glowPadding * 0.55f,
            bounds.width + glowPadding * 2f,
            bounds.height + glowPadding * 1.1f
        )
        fillRoundRect(glow, glow.height * 0.34f, HUD_HEADER_GLOW)
        fillRoundRect(bounds, bounds.height * 0.34f, HUD_HEADER_BORDER)
        val innerInset = max(unitsPerPixel * 1.4f, bounds.height * 0.055f)
        val face = UiBounds(
            bounds.left + innerInset,
            bounds.bottom + innerInset,
            bounds.width - innerInset * 2f,
            bounds.height - innerInset * 2f
        )
        fillRoundRect(face, face.height * 0.34f, HUD_HEADER_FACE)
        val highlight = UiBounds(
            face.left + face.width * 0.08f,
            face.bottom + face.height * 0.68f,
            face.width * 0.84f,
            face.height * 0.16f
        )
        fillRoundRect(highlight, highlight.height * 0.5f, HUD_HEADER_HIGHLIGHT)
    }

    private fun drawShieldPanel(bounds: UiBounds) {
        val glowPadding = max(unitsPerPixel * 3f, bounds.height * 0.045f)
        drawShieldLayer(
            UiBounds(
                bounds.left - glowPadding,
                bounds.bottom - glowPadding,
                bounds.width + glowPadding * 2f,
                bounds.height + glowPadding * 2f
            ),
            insetX = 0f,
            insetY = 0f,
            HUD_SHIELD_GLOW,
            HUD_SHIELD_GLOW
        )
        drawShieldLayer(bounds, 0f, 0f, HUD_SHIELD_GOLD, HUD_SHIELD_GOLD_DARK)
        drawShieldLayer(
            bounds,
            insetX = 0.035f,
            insetY = 0.035f,
            HUD_SHIELD_CYAN,
            HUD_SHIELD_CYAN_DARK
        )
        drawShieldLayer(
            bounds,
            insetX = 0.075f,
            insetY = 0.075f,
            HUD_SHIELD_INTERIOR,
            HUD_SHIELD_INTERIOR_DARK
        )
        val highlight = UiBounds(
            bounds.left + bounds.width * 0.21f,
            bounds.bottom + bounds.height * 0.74f,
            bounds.width * 0.58f,
            bounds.height * 0.045f
        )
        fillRoundRect(highlight, highlight.height * 0.5f, HUD_SHIELD_HIGHLIGHT)
    }

    private fun drawShieldLayer(
        bounds: UiBounds,
        insetX: Float,
        insetY: Float,
        topColor: Color,
        bottomColor: Color
    ) {
        val xInset = bounds.width * insetX
        val yInset = bounds.height * insetY
        val left = bounds.left + xInset
        val right = bounds.right - xInset
        val bottom = bounds.bottom + yInset
        val top = bounds.top - yInset
        val points = shieldVertices
        val normalized = SHIELD_VERTICES
        for (index in normalized.indices step 2) {
            points[index] = left + (right - left) * normalized[index]
            points[index + 1] = bottom + (top - bottom) * normalized[index + 1]
        }
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height * 0.52f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (index in normalized.indices step 2) {
            val next = (index + 2) % normalized.size
            val averageY = (centerY + points[index + 1] + points[next + 1]) / 3f
            val blend = ((top - averageY) / (top - bottom)).coerceIn(0f, 1f)
            shieldGradientColor.set(topColor).lerp(bottomColor, blend)
            shapes.color = shieldGradientColor
            shapes.triangle(
                centerX,
                centerY,
                points[index],
                points[index + 1],
                points[next],
                points[next + 1]
            )
        }
        shapes.end()
    }

    private fun drawMovesCarIcon(bounds: UiBounds) {
        val lineEndX = bounds.left - bounds.width * 0.035f
        val lineWidth = max(unitsPerPixel, bounds.width * 0.045f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HUD_MOVES_MOTION
        val firstY = bounds.bottom + bounds.height * 0.32f
        val middleY = bounds.bottom + bounds.height * 0.5f
        val lastY = bounds.bottom + bounds.height * 0.68f
        shapes.rectLine(bounds.left - bounds.width * 0.2f, firstY, lineEndX, firstY, lineWidth)
        shapes.rectLine(bounds.left - bounds.width * 0.16f, middleY, lineEndX, middleY, lineWidth)
        shapes.rectLine(bounds.left - bounds.width * 0.12f, lastY, lineEndX, lastY, lineWidth)
        shapes.end()
        drawSpriteFit(HUD_CAR_ICON_PATH, bounds, Color.WHITE)
    }

    private fun drawFooterControl(
        bounds: UiBounds,
        feature: GameplayHudFeature,
        pressed: Boolean,
        enabled: Boolean = true,
        active: Boolean = false,
        animationScale: Float = 1f
    ) {
        val tint = when {
            !enabled -> HUD_DISABLED_FOOTER_TINT
            active -> HUD_ACTIVE_TINT
            else -> Color.WHITE
        }
        drawHudSprite(
            feature.iconAssetPath,
            bounds,
            pressed,
            tint,
            animationScale,
            preserveAspectRatio = true
        )
    }

    private fun drawCoinBalancePanel(panel: UiBounds, plus: UiBounds, balance: Int, pressed: Boolean) {
        val glowPadding = panel.height * 0.035f
        val glow = UiBounds(
            panel.left - glowPadding,
            panel.bottom - glowPadding,
            panel.width + glowPadding * 2f,
            panel.height + glowPadding * 2f
        )
        fillRoundRect(glow, glow.height * 0.5f, HUD_COIN_GLOW)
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
        val innerRingInset = panel.height * 0.048f
        val innerRing = UiBounds(
            panel.left + innerRingInset,
            panel.bottom + innerRingInset,
            panel.width - innerRingInset * 2f,
            panel.height - innerRingInset * 2f
        )
        fillRoundRect(innerRing, innerRing.height * 0.5f, HUD_COIN_INNER_RING)
        val faceInset = panel.height * 0.062f
        val face = UiBounds(
            panel.left + faceInset,
            panel.bottom + faceInset,
            panel.width - faceInset * 2f,
            panel.height - faceInset * 2f
        )
        val colorPulse = (sin(animationTime * 1.4f).toFloat() + 1f) * 0.5f
        coinFaceTint.set(
            0.22f + colorPulse * 0.04f,
            0.015f,
            0.43f + colorPulse * 0.09f,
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
        drawHudSprite(COIN_ICON_UI_PATH, coinIcon, preserveAspectRatio = true)
        drawHudSprite(PLUS_BUTTON_UI_PATH, plus, pressed, preserveAspectRatio = true)
        val textLeft = coinIcon.right + panel.width * 0.035f
        val textRight = plus.left - panel.height * 0.08f
        drawBoldFittedText(
            formatCoinBalance(balance),
            (textLeft + textRight) / 2f,
            panel.bottom + panel.height * (
                0.67f + coinBalanceRollOffsetRatio(
                    coinBalanceRollDirection,
                    coinBalanceRollElapsed,
                    decorativeMotionEnabled
                )
                ),
            Color.WHITE,
            (textRight - textLeft).coerceAtLeast(1f),
            preferredScale = 1.15f,
            maxHeight = panel.height * 0.68f,
            boldness = 0.8f
        )
    }

    private fun drawFeaturePopup(
        popup: GameplayHudPopupLayout,
        content: GameplayHudPopupContent
    ) {
        val panel = popup.panel
        val slowMotionDurationSeconds = content.slowMotionDurationSeconds
        drawPopupPanel(panel)
        val iconPath = if (content.feature == GameplayHudFeature.SLOW_MOTION) {
            SLOW_MOTION_POPUP_ICON_PATH
        } else {
            content.feature.iconAssetPath
        }
        drawPopupSpriteFit(iconPath, popup.icon)
        content.iconBadgeCount?.let { drawCountBadge(popup.chargeBadge, it) }
        drawPopupSpriteFit(POPUP_DIVIDER_CYAN_PATH, popup.divider, insetRatio = 0.03f)
        drawPopupTitle(popup.title, content.feature.title)
        if (content.feature == GameplayHudFeature.SLOW_MOTION) {
            val durationSeconds = slowMotionDurationSeconds
                ?: error("Slow Motion popup content must include its duration.")
            drawSlowMotionDescription(popup.description, durationSeconds)
        } else {
            drawPopupDescription(content.description ?: content.feature.description, popup.description)
        }
        drawPopupSpriteFit(
            POPUP_INFO_BAR_PATH,
            popup.infoBar,
            insetRatio = 0.05f
        )
        drawPopupSpriteFit(POPUP_COIN_ICON_PATH, popup.coinIcon)
        drawRichTextLine(
            listOf(
                "Cost: " to Color.WHITE,
                content.costLabel to HUD_COUNTER_GOLD
            ),
            popup.costText,
            popup.costText.bottom + popup.costText.height * 0.57f,
            preferredScale = 1f,
            maxHeight = popup.costText.height * 0.76f,
            boldness = 0.4f
        )
        drawPopupSpriteFit(POPUP_DIVIDER_CYAN_PATH, popup.infoDivider, insetRatio = 0.03f)
        drawPopupSpriteFit(POPUP_LIGHTNING_PATH, popup.availabilityIcon)
        drawRichTextLine(
            listOf(
                "Available: " to Color.WHITE,
                content.availableLabel to HUD_COUNTER_GOLD
            ),
            popup.availableText,
            popup.availableText.bottom + popup.availableText.height * 0.57f,
            preferredScale = 1f,
            maxHeight = popup.availableText.height * 0.76f,
            boldness = 0.4f
        )
        content.message?.let { message ->
            drawFittedText(
                message,
                popup.message.left + popup.message.width / 2f,
                popup.message.bottom + popup.message.height * 0.58f,
                HUD_POPUP_ERROR,
                popup.message.width,
                preferredScale = 0.88f,
                maxHeight = popup.message.height * 0.9f
            )
        }
        drawCloseButtonGraphic(shapes, popup.closeButton, pressed = false, unitsPerPixel)
        val useButtonPath = content.feature.useButtonAssetPath
        drawPopupSpriteFit(
            useButtonPath,
            popup.useButton,
            insetRatio = 0.01f,
            tint = if (content.useEnabled) Color.WHITE else HUD_DISABLED_TINT
        )
        if (content.watchAdVisible) {
            drawPopupUseCost(content.costLabel, popup.useCostText, content.useEnabled)
        }
        if (content.watchAdVisible) {
            val watchAdButtonPath = content.feature.watchAdButtonAssetPath
                ?: error("${content.feature.title} popup must provide a rewarded-ad button asset.")
            drawPopupAdButton(
                watchAdButtonPath,
                popup.watchAdButton,
                content.watchAdEnabled
            )
        }
    }

    private fun drawPopupPanel(bounds: UiBounds) {
        val texture = uiTextures[FEATURE_POPUP_PANEL_PATH]
            ?: error("No loaded UI texture is mapped to '$FEATURE_POPUP_PANEL_PATH'.")
        val scale = bounds.width / texture.width
        val ninePatch = popupPanelNinePatch?.takeIf { popupPanelNinePatchScale == scale }
            ?: NinePatch(
                texture,
                POPUP_PANEL_NINE_PATCH_SIDE_CAP,
                POPUP_PANEL_NINE_PATCH_SIDE_CAP,
                POPUP_PANEL_NINE_PATCH_TOP_CAP,
                POPUP_PANEL_NINE_PATCH_BOTTOM_CAP
            ).apply {
                scale(scale, scale)
            }.also {
                popupPanelNinePatch = it
                popupPanelNinePatchScale = scale
            }
        val leftInset = POPUP_PANEL_LEFT_ALPHA_INSET * scale
        val rightInset = POPUP_PANEL_RIGHT_ALPHA_INSET * scale
        val topInset = POPUP_PANEL_TOP_ALPHA_INSET * scale
        val bottomInset = POPUP_PANEL_BOTTOM_ALPHA_INSET * scale
        batch.begin()
        batch.color = Color.WHITE
        ninePatch.draw(
            batch,
            bounds.left - leftInset,
            bounds.bottom - bottomInset,
            bounds.width + leftInset + rightInset,
            bounds.height + topInset + bottomInset
        )
        batch.color = Color.WHITE
        batch.end()
    }

    private fun drawPopupUseCost(costLabel: String, bounds: UiBounds, enabled: Boolean) {
        val text = "($costLabel)"
        val centerX = bounds.left + bounds.width / 2f
        val baselineY = bounds.bottom + bounds.height * 0.62f
        val maxWidth = bounds.width * 0.96f
        val maxHeight = bounds.height * 0.85f
        val preferredScale = 0.9f
        drawFittedText(
            text,
            centerX,
            baselineY - unitsPerPixel * 0.75f,
            POPUP_USE_COST_SHADOW,
            maxWidth,
            preferredScale = preferredScale,
            maxHeight = maxHeight
        )
        drawBoldFittedText(
            text,
            centerX,
            baselineY,
            if (enabled) HUD_COUNTER_GOLD else HUD_DISABLED_TINT,
            maxWidth,
            preferredScale = preferredScale,
            maxHeight = maxHeight,
            boldness = 0.5f
        )
    }

    private fun drawPopupAdButton(path: String, bounds: UiBounds, enabled: Boolean) {
        drawPopupSpriteFit(
            path,
            bounds,
            insetRatio = 0.01f,
            tint = if (enabled) Color.WHITE else HUD_DISABLED_TINT
        )
    }

    private fun drawPopupTitle(bounds: UiBounds, title: String) {
        drawPopupSpriteFit(SLOW_MOTION_POPUP_TITLE_PATH, bounds, insetRatio = 0.03f)
        val centerX = bounds.left + bounds.width * 0.457f
        val baselineY = bounds.bottom + bounds.height * 0.65f
        val maxWidth = bounds.width * 0.72f
        val maxHeight = bounds.height * 0.62f
        for (radius in 1..2) {
            val offset = unitsPerPixel * radius.toFloat()
            val glow = if (radius == 1) POPUP_TITLE_GLOW_INNER else POPUP_TITLE_GLOW_OUTER
            for (xDirection in -1..1) {
                for (yDirection in -1..1) {
                    if (xDirection == 0 && yDirection == 0) continue
                    drawFittedText(
                        title,
                        centerX + xDirection * offset,
                        baselineY + yDirection * offset,
                        glow,
                        maxWidth,
                        preferredScale = 1.2f,
                        maxHeight = maxHeight
                    )
                }
            }
        }
        drawBoldFittedText(
            title,
            centerX,
            baselineY,
            Color.WHITE,
            maxWidth,
            preferredScale = 1.2f,
            maxHeight = maxHeight,
            boldness = 0.5f
        )
    }

    private fun drawPopupSpriteFit(
        path: String,
        bounds: UiBounds,
        insetRatio: Float = 0.04f,
        tint: Color = Color.WHITE
    ) {
        val insetX = bounds.width * insetRatio
        val insetY = bounds.height * insetRatio
        drawSpriteFit(
            path,
            UiBounds(
                bounds.left + insetX,
                bounds.bottom + insetY,
                bounds.width - insetX * 2f,
                bounds.height - insetY * 2f
            ),
            tint
        )
    }

    private fun drawCountBadge(bounds: UiBounds, count: Int, scale: Float = 1f) {
        drawChargeBadgeGraphic(shapes, bounds)
        val text = formatHintBadgeCount(count)
        val centerX = bounds.left + bounds.width / 2f
        val baselineY = bounds.bottom + bounds.height * BADGE_TEXT_BASELINE_RATIO
        val maxWidth = bounds.width * 0.74f
        val maxHeight = bounds.height * 0.55f
        val preferredScale = when (text.length) {
            1 -> 1.8f
            2 -> 1.5f
            else -> 1.25f
        } * scale
        drawFittedText(
            text,
            centerX,
            baselineY,
            Color.WHITE,
            maxWidth,
            preferredScale,
            maxHeight
        )
    }

    private fun drawSlowMotionDescription(bounds: UiBounds, durationSeconds: Int) {
        val lineHeight = bounds.height * 0.48f
        drawRichTextLine(
            listOf(
                "Slows visual effects for " to Color.WHITE,
                "$durationSeconds seconds," to HUD_COUNTER_GOLD
            ),
            bounds,
            bounds.bottom + bounds.height * 0.79f,
            preferredScale = 1.08f,
            maxHeight = lineHeight,
            boldness = 0.2f
        )
        drawFittedText(
            "then returns to normal.",
            bounds.left,
            bounds.bottom + bounds.height * 0.22f,
            Color.WHITE,
            bounds.width,
            preferredScale = 1.08f,
            maxHeight = lineHeight,
            leftAligned = true
        )
    }

    private fun drawRichTextLine(
        segments: List<Pair<String, Color>>,
        bounds: UiBounds,
        baselineY: Float,
        preferredScale: Float,
        maxHeight: Float,
        boldness: Float = 0.3f
    ) {
        if (segments.isEmpty()) return
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        val scaledPreferredScale = preferredScale * uiScale
        font.data.setScale(
            originalScaleX * scaledPreferredScale,
            originalScaleY * scaledPreferredScale
        )
        layout.setText(font, segments.joinToString(separator = "") { it.first })
        val fittedScale = fitHudTextScale(layout.width, layout.height, bounds.width, maxHeight)
        font.data.setScale(
            originalScaleX * scaledPreferredScale * fittedScale,
            originalScaleY * scaledPreferredScale * fittedScale
        )

        layout.setText(font, segments.joinToString(separator = "") { it.first })
        var x = bounds.left + (bounds.width - layout.width) / 2f
        val boldOffset = unitsPerPixel * boldness
        segments.forEach { (text, color) ->
            layout.setText(font, text)
            val segmentWidth = layout.width
            drawText(text, x - boldOffset, baselineY, color, leftAligned = true)
            drawText(text, x + boldOffset, baselineY, color, leftAligned = true)
            x += segmentWidth
        }
        font.data.setScale(originalScaleX, originalScaleY)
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

    private fun updateCounterAnimations(
        delta: Float,
        hintsRemaining: Int,
        coinBalance: Int
    ) {
        val elapsed = delta.coerceAtLeast(0f)
        animationTime = if (decorativeMotionEnabled) animationTime + elapsed else 0f
        hintsPulse = nextCounterPulse(
            previousHintCount,
            hintsRemaining,
            hintsPulse,
            elapsed,
            decorativeMotionEnabled
        )
            .also { previousHintCount = hintsRemaining }
        updateCoinBalanceRoll(elapsed, coinBalance)
    }

    private fun updateCoinBalanceRoll(delta: Float, balance: Int) {
        if (!decorativeMotionEnabled) {
            previousCoinBalance = balance
            coinBalanceRollDirection = 0
            coinBalanceRollElapsed = HUD_COIN_BALANCE_ROLL_SECONDS
            return
        }

        val previous = previousCoinBalance
        if (previous != null && previous != balance) {
            coinBalanceRollDirection = if (balance > previous) 1 else -1
            coinBalanceRollElapsed = 0f
        } else {
            coinBalanceRollElapsed =
                (coinBalanceRollElapsed + delta).coerceAtMost(HUD_COIN_BALANCE_ROLL_SECONDS)
            if (coinBalanceRollElapsed >= HUD_COIN_BALANCE_ROLL_SECONDS) {
                coinBalanceRollDirection = 0
            }
        }
        previousCoinBalance = balance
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
        idlePulse: Boolean = false,
        availableRightSpace: Float = Float.POSITIVE_INFINITY,
        badgeBounds: UiBounds? = null
    ) {
        val badge = badgeBounds ?: footerCountBadgeBounds(bounds, availableRightSpace)
        val idleScale = if (idlePulse && decorativeMotionEnabled) {
            1f + (sin(animationTime * 2.8f).toFloat() + 1f) * 0.01f
        } else {
            1f
        }
        drawCountBadge(badge, count, counterScale(pulse) * idleScale)
    }

    private fun drawHudSprite(
        path: String,
        bounds: UiBounds,
        pressed: Boolean = false,
        tint: Color = Color.WHITE,
        animationScale: Float = 1f,
        preserveAspectRatio: Boolean = false
    ) {
        val texture = uiTextures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val pressScale = (if (pressed) HUD_PRESS_SCALE else 1f) * animationScale
        val fitScale = min(bounds.width / texture.width, bounds.height / texture.height)
        val width = (if (preserveAspectRatio) texture.width * fitScale else bounds.width) * pressScale
        val height = (if (preserveAspectRatio) texture.height * fitScale else bounds.height) * pressScale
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
        queued.x = if (leftAligned) {
            GameFont.snapToPixel(centerX, unitsPerPixel)
        } else {
            GameFont.snapToPixel(centerX, unitsPerPixel) - layout.width / 2f
        }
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
        private const val HUD_CAR_ICON_PATH = "ui/victory/car-icon.png"
        private const val HINT_MESSAGE_PANEL_PATH = "ui/hud/gameplay-hint-message-panel.png"
        private const val COIN_ICON_UI_PATH = "ui/hud/gameplay-coin-icon.png"
        private const val PLUS_BUTTON_UI_PATH = "ui/hud/gameplay-plus-button.png"
        private const val FEATURE_POPUP_PANEL_PATH = "ui/hud/gameplay-popup-slow-motion-panel.png"
        private const val POPUP_PANEL_NINE_PATCH_SIDE_CAP = 80
        private const val POPUP_PANEL_NINE_PATCH_TOP_CAP = 60
        private const val POPUP_PANEL_NINE_PATCH_BOTTOM_CAP = 180
        private const val POPUP_PANEL_LEFT_ALPHA_INSET = 19f
        private const val POPUP_PANEL_RIGHT_ALPHA_INSET = 18f
        private const val POPUP_PANEL_TOP_ALPHA_INSET = 13f
        private const val POPUP_PANEL_BOTTOM_ALPHA_INSET = 11f
        private const val SLOW_MOTION_POPUP_TITLE_PATH = "ui/hud/gameplay-popup-slow-motion-title.png"
        private const val SLOW_MOTION_POPUP_ICON_PATH = "ui/hud/gameplay-popup-slow-motion-icon.png"
        private const val POPUP_COIN_ICON_PATH = "ui/hud/gameplay-popup-coin-star.png"
        private const val POPUP_LIGHTNING_PATH = "ui/hud/gameplay-popup-lightning.png"
        private const val POPUP_INFO_BAR_PATH = "ui/hud/gameplay-popup-info-bar.png"
        private const val POPUP_DIVIDER_CYAN_PATH = "ui/hud/gameplay-popup-divider-cyan.png"
        private const val BADGE_TEXT_BASELINE_RATIO = 0.78f
        private const val COUNTER_PULSE_SCALE = 0.2f
        private const val HINT_IDLE_PULSE_SCALE = 0.025f
        private const val HINT_MESSAGE_FONT_SCALE = 1.4f
        private const val HINT_MESSAGE_TEXT_WIDTH_RATIO = 0.7f
        private const val HINT_MESSAGE_TEXT_HEIGHT_RATIO = 0.5f
        private const val HINT_MESSAGE_CENTER_X_RATIO = 0.64f
        private const val HINT_MESSAGE_CENTER_Y_RATIO = 0.53f
        private const val HINT_MESSAGE_BOLDNESS = 0.3f
        private const val HUD_PRESS_SCALE = 0.94f
        private const val POPUP_DESCRIPTION_SCALE = 0.98f
        private val SHIELD_VERTICES = floatArrayOf(
            0.14f, 1f,
            0.86f, 1f,
            0.98f, 0.82f,
            0.96f, 0.56f,
            0.84f, 0.24f,
            0.5f, 0f,
            0.16f, 0.24f,
            0.04f, 0.56f,
            0.02f, 0.82f
        )
        val TEXT_COLOR = Color.valueOf("243542")
        val LABEL_COLOR = Color.valueOf("657986")
        val AMBER = Color.valueOf("9B661F")
        private val HUD_COUNTER_GOLD = Color.valueOf("FFCB05")
        private val POPUP_USE_COST_SHADOW = Color.valueOf("061A36")
        private val HUD_DISABLED_TINT = Color(0.74f, 0.79f, 0.84f, 1f)
        private val HUD_DISABLED_FOOTER_TINT = Color(0.88f, 0.78f, 0.98f, 1f)
        private val HUD_SELECTED_GOLD = Color.valueOf("FFC83D")
        private val HUD_COIN_SHADOW = Color(0.06f, 0.005f, 0.12f, 0.58f)
        private val HUD_COIN_GLOW = Color(0.56f, 0.12f, 1f, 0.2f)
        private val HUD_COIN_BEZEL = Color.valueOf("310653")
        private val HUD_COIN_BUTTON_RIM = Color.valueOf("A51BE0")
        private val HUD_COIN_INNER_RING = Color.valueOf("E8D4FF")
        private val HUD_HEADER_GLOW = Color(0.01f, 0.62f, 1f, 0.28f)
        private val HUD_HEADER_BORDER = Color.valueOf("13BFFF")
        private val HUD_HEADER_FACE = Color.valueOf("061B36")
        private val HUD_HEADER_HIGHLIGHT = Color(0.13f, 0.64f, 1f, 0.16f)
        private val HUD_SHIELD_GLOW = Color(1f, 0.57f, 0.08f, 0.27f)
        private val HUD_SHIELD_GOLD = Color.valueOf("FFD94A")
        private val HUD_SHIELD_GOLD_DARK = Color.valueOf("C98011")
        private val HUD_SHIELD_CYAN = Color.valueOf("53ECFF")
        private val HUD_SHIELD_CYAN_DARK = Color.valueOf("0892DB")
        private val HUD_SHIELD_INTERIOR = Color.valueOf("0B3974")
        private val HUD_SHIELD_INTERIOR_DARK = Color.valueOf("06172E")
        private val HUD_SHIELD_HIGHLIGHT = Color(0.3f, 0.85f, 1f, 0.18f)
        private val POPUP_TITLE_GLOW_INNER = Color(0.25f, 0.82f, 1f, 0.12f)
        private val POPUP_TITLE_GLOW_OUTER = Color(0.25f, 0.82f, 1f, 0.05f)
        private val HUD_ACTIVE_TINT = Color(0.8f, 1f, 0.82f, 1f)
        private val HUD_BUTTON_FILL = Color.valueOf("102943")
        private val HUD_POPUP_ACCENT = Color.valueOf("8EDFFF")
        private val HUD_POPUP_ERROR = Color.valueOf("FF7777")
        private val HUD_MOVES_MOTION = Color.valueOf("A7F2FF")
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
