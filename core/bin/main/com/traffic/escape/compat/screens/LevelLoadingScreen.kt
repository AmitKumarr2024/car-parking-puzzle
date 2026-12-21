package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.GameFont
import com.traffic.escape.compat.ui.loadingProgressShouldAdvance
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal fun smoothLevelLoadingProgress(
    displayedProgress: Float,
    targetProgress: Float,
    delta: Float
): Float {
    val current = displayedProgress.coerceIn(0f, 1f)
    val target = targetProgress.coerceIn(0f, 1f)
    val step = delta.coerceIn(0f, 0.1f) * PROGRESS_SMOOTHING_RATE
    return if (target <= current) current else min(target, current + step)
}

internal fun levelLoadingShouldComplete(prepared: Boolean, visibleProgress: Float): Boolean =
    prepared && visibleProgress >= 1f

private const val PROGRESS_SMOOTHING_RATE = 1f
private const val LOGO_PATH = "ui/loading/logo.png"
private const val BOARD_PATH = "ui/loading/parking-board.png"
private const val PROGRESS_FRAME_PATH = "ui/loading/progress-frame.png"
private const val TIP_FRAME_PATH = "ui/loading/tip-frame.png"
private const val CAR_INDICATOR_PATH = "ui/loading/car-blue.png"
private const val LIGHTBULB_PATH = "ui/loading/lightbulb.png"
private const val FOLIAGE_PATH = "ui/loading/foliage.png"
private const val TRAFFIC_CONE_PATH = "ui/loading/traffic-cone.png"
private const val AMBIENT_GLOW_PATH = "ui/loading/ambient-glow.png"

private data class LoadingRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    val right: Float get() = x + width
    val top: Float get() = y + height
}

class LevelLoadingScreen(
    uiTextures: Map<String, Texture>,
    @Suppress("UNUSED_PARAMETER") environmentTextures: Map<String, Texture>,
    private val onCancel: () -> Unit,
    uiSettings: UiSettingsRepository,
    @Suppress("UNUSED_PARAMETER") carTextures: Map<String, Texture> = emptyMap(),
    private val progress: () -> Float,
    private val onComplete: () -> Unit
) : ScreenAdapter() {
    private val viewport = ScreenViewport()
    private val batch = SpriteBatch()
    private val shapes = ShapeRenderer()
    private val font = GameFont.create()
    private val glyphLayout = GlyphLayout()
    private val logo = uiTextures.getValue(LOGO_PATH)
    private val board = uiTextures.getValue(BOARD_PATH)
    private val progressFrame = uiTextures.getValue(PROGRESS_FRAME_PATH)
    private val tipFrame = uiTextures.getValue(TIP_FRAME_PATH)
    private val carIndicator = uiTextures.getValue(CAR_INDICATOR_PATH)
    private val lightbulb = uiTextures.getValue(LIGHTBULB_PATH)
    private val foliage = uiTextures.getValue(FOLIAGE_PATH)
    private val trafficCone = uiTextures.getValue(TRAFFIC_CONE_PATH)
    private val ambientGlow = uiTextures.getValue(AMBIENT_GLOW_PATH)
    private val uiScale = uiSettings.settings.uiScale
    private val tint = Color.WHITE.cpy()
    private val gradientColor = Color.WHITE.cpy()
    private val tips = listOf(
        "Clear the way for the red car to reach the exit!",
        "Move blocking cars before guiding the target to the exit.",
        "Plan each move to keep the parking lane clear."
    )
    private var failed = false
    private var displayedProgress = 0f
    private var elapsed = 0f
    private var prepared = false
    private var completed = false

    private val input: InputProcessor = object : InputAdapter() {
        override fun keyDown(keycode: Int): Boolean =
            dispatchBackAction(keycode, Input.Keys.BACK, Input.Keys.ESCAPE, onCancel)
    }

    init {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
        resize(Gdx.graphics.width, Gdx.graphics.height)
    }

    override fun show() {
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.setCatchKey(Input.Keys.ESCAPE, true)
        Gdx.input.inputProcessor = input
    }

    override fun hide() {
        if (Gdx.input.inputProcessor === input) Gdx.input.inputProcessor = null
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        batch.projectionMatrix = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
    }

    override fun render(delta: Float) {
        val frameDelta = delta.coerceIn(0f, 0.1f)
        elapsed += frameDelta
        val frameProgress = displayedProgress
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        val width = viewport.worldWidth
        val height = viewport.worldHeight
        val landscape = width >= height * LANDSCAPE_ASPECT_RATIO
        val layout = if (landscape) landscapeLayout(width, height) else portraitLayout(width, height)
        drawBackground(width, height, landscape)
        drawDecorations(layout, width, height, landscape)
        drawMainArtwork(layout)
        drawPanelFrames(layout)
        drawPanelFaces(layout)
        drawForegroundText(layout)

        if (!failed && loadingProgressShouldAdvance(elapsed)) {
            displayedProgress = smoothLevelLoadingProgress(frameProgress, progress(), frameDelta)
        }
        if (!completed && levelLoadingShouldComplete(prepared, frameProgress)) {
            completed = true
            onComplete()
        }
    }

    fun showError() {
        failed = true
    }

    fun markPrepared() {
        prepared = true
    }

    override fun dispose() {
        batch.dispose()
        shapes.dispose()
        font.dispose()
    }

    private fun portraitLayout(width: Float, height: Float): LoadingLayout {
        val contentHeight = min(height * 0.94f, width * PORTRAIT_COMPOSITION_ASPECT)
        val verticalOffset = (height - contentHeight) / 2f
        val contentWidth = min(width * 0.88f, contentHeight * 0.92f)
        val logoAspect = logo.width.toFloat() / logo.height
        val boardAspect = board.width.toFloat() / board.height
        val logoWidth = min(contentWidth, contentHeight * 0.20f * logoAspect)
        val logoHeight = logoWidth / logoAspect
        val boardWidth = min(contentWidth, contentHeight * 0.32f * boardAspect)
        val boardHeight = boardWidth / boardAspect
        val progressAspect = progressFrame.width.toFloat() / progressFrame.height
        val tipAspect = tipFrame.width.toFloat() / tipFrame.height
        val tipWidth = min(contentWidth, contentHeight * 0.14f * tipAspect)
        val tipHeight = tipWidth / tipAspect
        val progressWidth = min(contentWidth, contentHeight * 0.14f * progressAspect)
        val progressHeight = progressWidth / progressAspect
        val tipBottom = verticalOffset + contentHeight * 0.005f
        val progressBottom = max(
            verticalOffset + contentHeight * 0.14f,
            tipBottom + tipHeight + contentHeight * 0.012f
        )
        val titleSize = min(width * 0.06f, contentHeight * 0.046f) * uiScale * TITLE_FONT_SCALE
        val boardTop = verticalOffset + contentHeight * 0.68f
        val boardBottom = boardTop - boardHeight
        val titleBaseline = min(verticalOffset + contentHeight * 0.32f, boardBottom - titleSize * 1.5f)
        return LoadingLayout(
            logo = centeredRect(width / 2f, verticalOffset + contentHeight * 0.72f + logoHeight / 2f,
                logoWidth, logoHeight),
            board = centeredRect(width / 2f, boardTop - boardHeight / 2f, boardWidth, boardHeight),
            titleCenterX = width / 2f,
            titleBaseline = titleBaseline,
            titleSize = titleSize,
            titleMaxWidth = contentWidth * 0.96f,
            progress = centeredRect(width / 2f, progressBottom + progressHeight / 2f, progressWidth, progressHeight),
            tip = centeredRect(width / 2f, tipBottom + tipHeight / 2f, tipWidth, tipHeight)
        )
    }

    private fun landscapeLayout(width: Float, height: Float): LoadingLayout {
        val panelLeft = width * 0.55f
        val panelWidth = width * 0.41f
        val logoAspect = logo.width.toFloat() / logo.height
        val boardAspect = board.width.toFloat() / board.height
        val logoWidth = min(width * 0.44f, height * 0.21f * logoAspect)
        val logoHeight = logoWidth / logoAspect
        val boardWidth = min(width * 0.44f, height * 0.44f * boardAspect)
        val boardHeight = boardWidth / boardAspect
        val progressAspect = progressFrame.width.toFloat() / progressFrame.height
        val tipAspect = tipFrame.width.toFloat() / tipFrame.height
        val progressWidth = min(panelWidth, height * 0.18f * progressAspect)
        val progressHeight = progressWidth / progressAspect
        val tipWidth = min(panelWidth, height * 0.23f * tipAspect)
        val tipHeight = tipWidth / tipAspect
        val titleSize = min(panelWidth * 0.075f, height * 0.09f) * uiScale * TITLE_FONT_SCALE
        return LoadingLayout(
            logo = centeredRect(width * 0.27f, height * 0.72f + logoHeight / 2f, logoWidth, logoHeight),
            board = centeredRect(width * 0.27f, height * 0.68f - boardHeight / 2f, boardWidth, boardHeight),
            titleCenterX = panelLeft + panelWidth / 2f,
            titleBaseline = height * 0.75f,
            titleSize = titleSize,
            titleMaxWidth = panelWidth * 0.96f,
            progress = LoadingRect(panelLeft, height * 0.46f, progressWidth, progressHeight),
            tip = LoadingRect(panelLeft, height * 0.10f, tipWidth, tipHeight)
        )
    }

    private fun drawBackground(width: Float, height: Float, landscape: Boolean) {
        Gdx.gl.glClearColor(BACKGROUND_BOTTOM.r, BACKGROUND_BOTTOM.g, BACKGROUND_BOTTOM.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(BACKGROUND_BANDS) { index ->
            val fraction = index.toFloat() / (BACKGROUND_BANDS - 1)
            gradientColor.set(
                BACKGROUND_BOTTOM.r + (BACKGROUND_TOP.r - BACKGROUND_BOTTOM.r) * fraction,
                BACKGROUND_BOTTOM.g + (BACKGROUND_TOP.g - BACKGROUND_BOTTOM.g) * fraction,
                BACKGROUND_BOTTOM.b + (BACKGROUND_TOP.b - BACKGROUND_BOTTOM.b) * fraction,
                1f
            )
            shapes.color = gradientColor
            val bandHeight = height / BACKGROUND_BANDS
            shapes.rect(0f, bandHeight * index, width, bandHeight + 1f)
        }

        val roadHeight = height * if (landscape) 0.10f else 0.11f
        shapes.color = ROAD_COLOR
        shapes.rect(0f, 0f, width, roadHeight)
        shapes.color = ROAD_MARKING_COLOR
        val parkingBayHeight = roadHeight * 0.60f
        val bayY = roadHeight * 0.12f
        repeat(if (landscape) 7 else 5) { index ->
            val x = width * (0.08f + index * if (landscape) 0.13f else 0.19f)
            shapes.rect(x, bayY, max(1.5f, width * 0.008f), parkingBayHeight)
        }

        drawCitySilhouette(width, height, roadHeight)
        drawLightRays(width, height, landscape)
        shapes.end()
    }

    private fun drawCitySilhouette(width: Float, height: Float, roadHeight: Float) {
        val buildings = listOf(
            Building(0.02f, 0.15f, 0.075f),
            Building(0.12f, 0.12f, 0.09f),
            Building(0.25f, 0.10f, 0.07f),
            Building(0.68f, 0.11f, 0.08f),
            Building(0.80f, 0.14f, 0.085f),
            Building(0.92f, 0.10f, 0.07f)
        )
        buildings.forEachIndexed { index, building ->
            val x = width * building.left
            val buildingWidth = width * building.width
            val buildingHeight = height * building.height
            val bottom = height * 0.46f
            shapes.color = if (index % 2 == 0) BUILDING_BLUE else BUILDING_INDIGO
            shapes.rect(x, bottom, buildingWidth, buildingHeight)
            shapes.color = BUILDING_WINDOW
            val columns = max(1, (buildingWidth / max(width * 0.025f, 1f)).toInt())
            val rows = max(1, (buildingHeight / max(height * 0.035f, 1f)).toInt())
            repeat(columns) { column ->
                repeat(rows) { row ->
                    val windowX = x + buildingWidth * (0.18f + column * 0.55f / columns)
                    val windowY = bottom + buildingHeight * (0.12f + row * 0.68f / rows)
                    shapes.rect(windowX, windowY, max(1f, buildingWidth * 0.12f), max(1f, height * 0.008f))
                }
            }
        }
    }

    private fun drawLightRays(width: Float, height: Float, landscape: Boolean) {
        val centerX = if (landscape) width * 0.27f else width * 0.5f
        val centerY = height * 0.77f
        repeat(9) { index ->
            val offset = index - 4
            val drift = sin(elapsed * 0.18f + index * 0.72f) * width * 0.012f
            val rayColor = if (index % 2 == 0) WARM_RAY else COOL_RAY
            tint.set(rayColor)
            tint.a = if (index % 2 == 0) 0.075f else 0.06f
            shapes.color = tint
            val left = centerX + width * (offset * 0.065f) + drift
            val right = left + width * 0.045f
            shapes.triangle(centerX, centerY, left, height, right, height)
        }
    }

    private fun drawDecorations(layout: LoadingLayout, width: Float, height: Float, landscape: Boolean) {
        batch.begin()
        drawSprite(
            ambientGlow,
            fittedRect(
                ambientGlow,
                width / 2f,
                height * 0.10f,
                width * if (landscape) 0.24f else 0.48f,
                height * if (landscape) 0.22f else 0.24f
            ),
            alpha = 0.13f
        )

        val foliageWidth = min(width * 0.20f, height * 0.14f * foliage.width / foliage.height)
        val foliageHeight = foliageWidth * foliage.height / foliage.width
        if (landscape) {
            drawSprite(foliage, LoadingRect(width * 0.015f, height * 0.11f, foliageWidth, foliageHeight), 0.82f)
            drawSprite(foliage, LoadingRect(width * 0.79f, height * 0.11f, foliageWidth, foliageHeight), 0.82f)
        } else {
            drawSprite(foliage, LoadingRect(-width * 0.04f, height * 0.80f, foliageWidth, foliageHeight), 0.78f)
            drawSprite(foliage, LoadingRect(width * 0.82f, height * 0.79f, foliageWidth, foliageHeight), 0.78f)
        }

        val coneWidth = min(width * 0.105f, height * 0.10f * trafficCone.width / trafficCone.height)
        val coneHeight = coneWidth * trafficCone.height / trafficCone.width
        if (!landscape) {
            drawSprite(
                trafficCone,
                LoadingRect(width * 0.005f, layout.board.y + height * 0.02f, coneWidth, coneHeight),
                0.92f
            )
            drawSprite(
                trafficCone,
                LoadingRect(width * 0.89f, layout.board.y + height * 0.02f, coneWidth, coneHeight),
                0.92f
            )
        }
        batch.end()
    }

    private fun drawMainArtwork(layout: LoadingLayout) {
        val entrance = smoothEntrance(elapsed / LOGO_ENTRANCE_SECONDS)
        val floatOffset = sin(elapsed * BOARD_FLOAT_RATE) * viewport.worldHeight * BOARD_FLOAT_AMOUNT
        val boardBounds = LoadingRect(layout.board.x, layout.board.y + floatOffset, layout.board.width, layout.board.height)

        batch.begin()
        drawScaledSprite(logo, layout.logo, entrance, 0.93f + 0.07f * entrance)
        drawScaledSprite(board, boardBounds, entrance, 0.97f + 0.03f * entrance)
        batch.end()
    }

    private fun drawPanelFrames(layout: LoadingLayout) {
        val alpha = smoothEntrance((elapsed - PANEL_FADE_DELAY) / PANEL_FADE_SECONDS)
        batch.begin()
        drawSprite(progressFrame, layout.progress, alpha)
        drawSprite(tipFrame, layout.tip, alpha)
        batch.end()
    }

    private fun drawPanelFaces(layout: LoadingLayout) {
        val alpha = smoothEntrance((elapsed - PANEL_FADE_DELAY) / PANEL_FADE_SECONDS)
        val bar = layout.progress
        val tip = layout.tip
        val face = LoadingRect(
            bar.x + bar.width * 0.045f,
            bar.y + bar.height * 0.17f,
            bar.width * 0.91f,
            bar.height * 0.66f
        )
        val track = LoadingRect(
            bar.x + bar.width * 0.075f,
            bar.y + bar.height * 0.24f,
            bar.width * 0.72f,
            bar.height * 0.52f
        )
        val fillWidth = track.width * displayedProgress.coerceIn(0f, 1f)
        val tipFace = LoadingRect(
            tip.x + tip.width * 0.04f,
            tip.y + tip.height * 0.14f,
            tip.width * 0.92f,
            tip.height * 0.72f
        )

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawRoundRect(face, face.height * 0.48f, TRACK_COLOR, alpha)
        drawRoundRect(track, track.height * 0.5f, PROGRESS_TRACK_COLOR, alpha)
        if (fillWidth > 0f) {
            val fill = LoadingRect(track.x, track.y, fillWidth, track.height)
            drawRoundRect(fill, fill.height * 0.5f, PROGRESS_FILL_COLOR, alpha)
            drawProgressStripes(fill, alpha)
            drawRoundRect(
                LoadingRect(fill.x + fill.width * 0.13f, fill.y + fill.height * 0.63f,
                    fill.width * 0.72f, fill.height * 0.10f),
                fill.height * 0.05f,
                PROGRESS_HIGHLIGHT_COLOR,
                alpha * 0.66f
            )
        }
        drawRoundRect(tipFace, tipFace.height * 0.28f, TIP_FACE_COLOR, alpha)
        shapes.end()
    }

    private fun drawProgressStripes(bounds: LoadingRect, alpha: Float) {
        val stripeWidth = bounds.height * 0.34f
        val slant = bounds.height * 0.33f
        val step = bounds.height * 0.78f
        var left = bounds.x + bounds.height * 0.42f
        val rightLimit = bounds.right - bounds.height * 0.42f
        tint.set(STRIPE_COLOR)
        tint.a = alpha * 0.58f
        shapes.color = tint
        while (left + stripeWidth <= rightLimit) {
            val bottomLeft = left
            val bottomRight = left + stripeWidth
            val topLeft = left + slant
            val topRight = left + stripeWidth + slant
            shapes.triangle(bottomLeft, bounds.y + bounds.height * 0.10f,
                bottomRight, bounds.y + bounds.height * 0.10f,
                topRight, bounds.y + bounds.height * 0.90f)
            shapes.triangle(bottomLeft, bounds.y + bounds.height * 0.10f,
                topRight, bounds.y + bounds.height * 0.90f,
                topLeft, bounds.y + bounds.height * 0.90f)
            left += step
        }
    }

    private fun drawForegroundText(layout: LoadingLayout) {
        val panelAlpha = smoothEntrance((elapsed - PANEL_FADE_DELAY) / PANEL_FADE_SECONDS)
        val titlePulse = 1f + sin(elapsed * TITLE_PULSE_RATE) * TITLE_PULSE_AMOUNT
        batch.begin()

        val indicatorWidth = min(layout.progress.width * 0.14f, layout.progress.height * 0.62f *
            carIndicator.width / carIndicator.height)
        val indicatorHeight = indicatorWidth * carIndicator.height / carIndicator.width
        val indicatorX = layout.progress.x + layout.progress.width * 0.86f +
            sin(elapsed * CAR_INDICATOR_RATE) * layout.progress.width * 0.003f
        drawSprite(
            carIndicator,
            centeredRect(indicatorX, layout.progress.y + layout.progress.height * 0.51f,
                indicatorWidth, indicatorHeight),
            panelAlpha
        )

        val bulbWidth = min(layout.tip.height * 0.58f, layout.tip.width * 0.14f)
        val bulbHeight = bulbWidth * lightbulb.height / lightbulb.width
        val bulbScale = 1f + sin(elapsed * BULB_PULSE_RATE) * BULB_PULSE_AMOUNT
        val bulbCenterX = layout.tip.x + layout.tip.width * 0.13f
        val bulbCenterY = layout.tip.y + layout.tip.height * 0.52f
        drawScaledSprite(
            lightbulb,
            centeredRect(bulbCenterX, bulbCenterY, bulbWidth, bulbHeight),
            panelAlpha,
            bulbScale
        )

        if (failed) {
            drawLoadingTitle(
                "Level ",
                "couldn't load",
                layout.titleCenterX,
                layout.titleBaseline,
                layout.titleSize,
                layout.titleMaxWidth,
                panelAlpha,
                titlePulse
            )
            drawTipText("Press Back to return and try again.", layout.tip, panelAlpha)
        } else {
            drawLoadingTitle(
                "Loading ",
                "Level...",
                layout.titleCenterX,
                layout.titleBaseline,
                layout.titleSize,
                layout.titleMaxWidth,
                1f,
                titlePulse
            )
            val tipIndex = (elapsed / TIP_ROTATION_SECONDS).toInt() % tips.size
            drawTipText(tips[tipIndex], layout.tip, panelAlpha)
        }
        batch.end()
    }

    private fun drawLoadingTitle(
        first: String,
        second: String,
        centerX: Float,
        baseline: Float,
        fontSize: Float,
        maxWidth: Float,
        alpha: Float,
        pulse: Float
    ) {
        val requestedFontSize = fontSize * pulse
        setFontSize(requestedFontSize)
        glyphLayout.setText(font, first)
        var firstWidth = glyphLayout.width
        glyphLayout.setText(font, second)
        var secondWidth = glyphLayout.width
        val fitScale = min(1f, maxWidth / (firstWidth + secondWidth).coerceAtLeast(1f))
        if (fitScale < 1f) {
            setFontSize(requestedFontSize * fitScale)
            glyphLayout.setText(font, first)
            firstWidth = glyphLayout.width
            glyphLayout.setText(font, second)
            secondWidth = glyphLayout.width
        }
        val x = centerX - (firstWidth + secondWidth) / 2f
        val boldOffset = viewport.unitsPerPixel * 0.7f
        tint.set(TEXT_SHADOW)
        tint.a = alpha * 0.9f
        font.color = tint
        font.draw(batch, first, x + 1f, baseline - 1f)
        font.draw(batch, second, x + firstWidth + 1f, baseline - 1f)
        tint.set(Color.WHITE)
        tint.a = alpha
        font.color = tint
        font.draw(batch, first, x - boldOffset, baseline)
        font.draw(batch, first, x + boldOffset, baseline)
        font.draw(batch, first, x, baseline)
        font.draw(batch, second, x + firstWidth - boldOffset, baseline)
        font.draw(batch, second, x + firstWidth + boldOffset, baseline)
        font.draw(batch, second, x + firstWidth, baseline)
        font.color = Color.WHITE
    }

    private fun drawTipText(text: String, panel: LoadingRect, alpha: Float) {
        val textLeft = panel.x + panel.width * 0.27f
        val textRight = panel.right - panel.width * 0.055f
        val maxWidth = (textRight - textLeft).coerceAtLeast(1f)
        val fontSize = min(panel.height * 0.29f, maxWidth * 0.064f) * uiScale
        setFontSize(fontSize)
        val lines = wrapTip(text, maxWidth, fontSize)
        val lineHeight = max(font.lineHeight * 0.84f, fontSize * 0.85f)
        val firstBaseline = panel.y + panel.height / 2f +
            (lines.size - 1) * lineHeight / 2f - font.capHeight * 0.22f
        lines.forEachIndexed { index, line ->
            val prefix = if (index == 0) "Tip: " else ""
            glyphLayout.setText(font, prefix)
            val prefixWidth = glyphLayout.width
            glyphLayout.setText(font, line)
            val lineWidth = prefixWidth + glyphLayout.width
            var x = (textLeft + textRight - lineWidth) / 2f
            tint.set(TEXT_SHADOW)
            tint.a = alpha * 0.82f
            font.color = tint
            font.draw(batch, prefix, x + 0.8f, firstBaseline - index * lineHeight - 0.8f)
            font.draw(batch, line, x + prefixWidth + 0.8f, firstBaseline - index * lineHeight - 0.8f)
            tint.set(TIP_HIGHLIGHT)
            tint.a = alpha
            font.color = tint
            font.draw(batch, prefix, x, firstBaseline - index * lineHeight)
            x += prefixWidth
            tint.set(Color.WHITE)
            tint.a = alpha
            font.color = tint
            font.draw(batch, line, x, firstBaseline - index * lineHeight)
        }
        font.color = Color.WHITE
    }

    private fun wrapTip(text: String, maxWidth: Float, fontSize: Float): List<String> {
        setFontSize(fontSize)
        val lines = mutableListOf<String>()
        var current = ""
        text.split(' ').forEach { word ->
            val candidate = if (current.isEmpty()) word else "$current $word"
            val prefix = if (lines.isEmpty()) "Tip: " else ""
            glyphLayout.setText(font, prefix + candidate)
            if (current.isNotEmpty() && glyphLayout.width > maxWidth) {
                lines += current
                current = word
            } else {
                current = candidate
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines
    }

    private fun drawRoundRect(rect: LoadingRect, radius: Float, color: Color, alpha: Float) {
        tint.set(color)
        tint.a = alpha
        shapes.color = tint
        val cornerRadius = min(radius, min(rect.width, rect.height) / 2f)
        shapes.rect(rect.x + cornerRadius, rect.y, rect.width - cornerRadius * 2f, rect.height)
        shapes.rect(rect.x, rect.y + cornerRadius, rect.width, rect.height - cornerRadius * 2f)
        shapes.circle(rect.x + cornerRadius, rect.y + cornerRadius, cornerRadius, 20)
        shapes.circle(rect.right - cornerRadius, rect.y + cornerRadius, cornerRadius, 20)
        shapes.circle(rect.x + cornerRadius, rect.top - cornerRadius, cornerRadius, 20)
        shapes.circle(rect.right - cornerRadius, rect.top - cornerRadius, cornerRadius, 20)
    }

    private fun drawSprite(texture: Texture, bounds: LoadingRect, alpha: Float) {
        tint.set(Color.WHITE)
        tint.a = alpha.coerceIn(0f, 1f)
        batch.color = tint
        batch.draw(texture, bounds.x, bounds.y, bounds.width, bounds.height)
    }

    private fun drawScaledSprite(texture: Texture, bounds: LoadingRect, alpha: Float, scale: Float) {
        val width = bounds.width * scale
        val height = bounds.height * scale
        drawSprite(
            texture,
            centeredRect(bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f, width, height),
            alpha
        )
    }

    private fun setFontSize(size: Float) {
        val logicalScale = size.coerceAtLeast(1f) / GameFont.BASE_LOGICAL_SIZE
        font.data.setScale(GameFont.atlasScale(logicalScale))
    }

    private fun centeredRect(centerX: Float, centerY: Float, width: Float, height: Float) =
        LoadingRect(centerX - width / 2f, centerY - height / 2f, width, height)

    private fun fittedRect(texture: Texture, centerX: Float, centerY: Float, maxWidth: Float, maxHeight: Float): LoadingRect {
        val scale = min(maxWidth / texture.width, maxHeight / texture.height)
        return centeredRect(centerX, centerY, texture.width * scale, texture.height * scale)
    }

    private fun smoothEntrance(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private data class Building(val left: Float, val height: Float, val width: Float)

    private data class LoadingLayout(
        val logo: LoadingRect,
        val board: LoadingRect,
        val titleCenterX: Float,
        val titleBaseline: Float,
        val titleSize: Float,
        val titleMaxWidth: Float,
        val progress: LoadingRect,
        val tip: LoadingRect
    )

    private companion object {
        const val LANDSCAPE_ASPECT_RATIO = 1.18f
        const val PORTRAIT_COMPOSITION_ASPECT = 1.7f
        const val TITLE_FONT_SCALE = 1.22f
        const val BACKGROUND_BANDS = 48
        const val LOGO_ENTRANCE_SECONDS = 0.55f
        const val PANEL_FADE_DELAY = 0.16f
        const val PANEL_FADE_SECONDS = 0.48f
        const val BOARD_FLOAT_RATE = 1.25f
        const val BOARD_FLOAT_AMOUNT = 0.006f
        const val TITLE_PULSE_RATE = 3.2f
        const val TITLE_PULSE_AMOUNT = 0.022f
        const val CAR_INDICATOR_RATE = 1.7f
        const val BULB_PULSE_RATE = 2.4f
        const val BULB_PULSE_AMOUNT = 0.04f
        const val TIP_ROTATION_SECONDS = 5f

        val BACKGROUND_BOTTOM = Color.valueOf("06163F")
        val BACKGROUND_TOP = Color.valueOf("0756A5")
        val ROAD_COLOR = Color.valueOf("0A2555")
        val ROAD_MARKING_COLOR = Color(0.66f, 0.82f, 1f, 0.42f)
        val BUILDING_BLUE = Color(0.025f, 0.09f, 0.25f, 0.35f)
        val BUILDING_INDIGO = Color(0.035f, 0.075f, 0.21f, 0.38f)
        val BUILDING_WINDOW = Color(1f, 0.79f, 0.31f, 0.25f)
        val WARM_RAY = Color.valueOf("FFD355")
        val COOL_RAY = Color.valueOf("57C8FF")
        val TRACK_COLOR = Color.valueOf("052657")
        val PROGRESS_TRACK_COLOR = Color.valueOf("07346D")
        val PROGRESS_FILL_COLOR = Color.valueOf("FFB510")
        val PROGRESS_HIGHLIGHT_COLOR = Color.valueOf("FFE775")
        val STRIPE_COLOR = Color.valueOf("FFF08A")
        val TIP_FACE_COLOR = Color.valueOf("06255F")
        val TEXT_SHADOW = Color.valueOf("031331")
        val TIP_HIGHLIGHT = Color.valueOf("FFD328")
    }
}
