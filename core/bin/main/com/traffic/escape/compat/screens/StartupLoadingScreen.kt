package com.traffic.escape.compat.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiBackdrop
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.loadingProgressShouldAdvance
import kotlin.math.min
import kotlin.math.max

data class StartupLoadingProgress(
    val assetProgress: Float,
    val preparationProgress: Float,
    val readinessProgress: Float,
    val errorMessage: String? = null
) {
    val isReady: Boolean
        get() = errorMessage == null &&
            assetProgress >= 1f &&
            preparationProgress >= 1f &&
            readinessProgress >= 1f
}

internal fun startupLoadingOverallProgress(progress: StartupLoadingProgress): Float {
    val overall = (
        progress.assetProgress.coerceIn(0f, 1f) * 0.4f +
            progress.preparationProgress.coerceIn(0f, 1f) * 0.4f +
            progress.readinessProgress.coerceIn(0f, 1f) * 0.2f
        ).coerceIn(0f, 1f)
    return overall.coerceAtMost(if (progress.errorMessage == null) 1f else 0.99f)
}

internal fun smoothStartupProgress(displayedProgress: Float, targetProgress: Float, delta: Float): Float {
    val current = displayedProgress.coerceIn(0f, 1f)
    val target = targetProgress.coerceIn(0f, 1f)
    val step = delta.coerceIn(0f, 0.1f)
    return if (target <= current) current else min(target, current + step)
}

internal fun advanceStartupBackdropAlpha(displayedAlpha: Float, delta: Float): Float =
    (displayedAlpha.coerceIn(0f, 1f) +
        delta.coerceIn(0f, 0.1f) / STARTUP_BACKDROP_FADE_SECONDS).coerceIn(0f, 1f)

internal fun startupLoadingShouldComplete(holdElapsedSeconds: Float, progress: StartupLoadingProgress): Boolean =
    progress.isReady && holdElapsedSeconds >= COMPLETION_HOLD_SECONDS

private const val COMPLETION_HOLD_SECONDS = 0.45f
private const val STARTUP_BACKDROP_FADE_SECONDS = 0.16f
private const val STARTUP_LOGO_ENTRANCE_SECONDS = 0.18f
private const val LOADING_LOGO_PATH = "ui/loading/logo.png"
private const val STARTUP_TAGLINE_PATH = "ui/startup/03_park_move_solve_banner.png"
private const val STARTUP_TITLE_PATH = "ui/startup/09_starting_up_text.png"
private const val STARTUP_LOAD_ICON_PATH = "ui/startup/10_load_assets_step.png"
private const val STARTUP_PREPARE_ICON_PATH = "ui/startup/11_prepare_game_step.png"
private const val STARTUP_READY_ICON_PATH = "ui/startup/12_ready_to_play_step.png"

class StartupLoadingScreen(
    private val uiTextures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    carTextures: Map<String, Texture>,
    private val progress: () -> StartupLoadingProgress,
    uiSettings: UiSettingsRepository,
    private val onComplete: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(uiTextures, environmentTextures, carTextures, uiSettings, "startup-loading")
    private var elapsed = 0f
    private var displayedProgress = 0f
    private var backdropAlpha = 0f
    private var completionHoldElapsed = 0f
    private var completed = false

    override fun render(delta: Float) {
        val frameDelta = delta.coerceIn(0f, 0.1f)
        elapsed += frameDelta
        val startup = progress()
        val actualProgress = startupLoadingOverallProgress(startup)
        val frameProgress = displayedProgress
        if (startup.isReady && frameProgress >= 1f) {
            completionHoldElapsed += frameDelta
        }

        ui.begin(backdrop = if (backdropAlpha < 1f) UiBackdrop.LOADING else null)
        val width = ui.viewport.worldWidth
        val height = ui.viewport.worldHeight
        val backdropDrawn = ui.drawCoverSpriteIfLoaded(ScreenUi.HOME_SCENE_PATH, backdropAlpha)
        ui.drawDimOverlay(0.07f)

        val logoAspect = 552f / 243f
        val logoWidth = min(width * 0.82f, height * 0.19f * logoAspect)
        val logoHeight = logoWidth / logoAspect
        val logoScale = (elapsed / STARTUP_LOGO_ENTRANCE_SECONDS).coerceIn(0f, 1f)
        val fittedLogoWidth = logoWidth * logoScale
        val fittedLogoHeight = logoHeight * logoScale
        ui.drawFittedSpriteIfLoaded(
            LOADING_LOGO_PATH,
            UiBounds(
                (width - fittedLogoWidth) / 2f,
                height * 0.79f + (logoHeight - fittedLogoHeight) / 2f,
                fittedLogoWidth,
                fittedLogoHeight
            )
        )
        val taglineWidth = width * 0.78f
        val taglineHeight = min(height * 0.045f, taglineWidth * 59f / 479f)
        if (!ui.drawFittedSpriteIfLoaded(
                STARTUP_TAGLINE_PATH,
                UiBounds((width - taglineWidth) / 2f, height * 0.72f, taglineWidth, taglineHeight)
            )
        ) {
            ui.drawText(
                "PARK · MOVE · SOLVE",
                width / 2f,
                height * 0.755f,
                color = TAGLINE_COLOR,
                fontScale = min(width, height) * 0.00155f,
                maxWidth = width * 0.76f,
                maxHeight = height * 0.035f,
                bold = true
            )
        }

        ui.drawStartupGears(width / 2f, height * 0.425f, min(width * 0.105f, height * 0.05f), elapsed)
        val startupTitleWidth = width * 0.56f
        val startupTitleHeight = min(height * 0.065f, startupTitleWidth * 63f / 294f)
        val titleDrawn = startup.errorMessage == null && ui.drawFittedSpriteIfLoaded(
                STARTUP_TITLE_PATH,
                UiBounds(
                    (width - startupTitleWidth) / 2f,
                    height * 0.315f,
                    startupTitleWidth,
                    startupTitleHeight
                )
            )
        if (!titleDrawn) {
            ui.drawText(
                if (startup.errorMessage == null) "Starting Up..." else "Unable to Start",
                width / 2f,
                height * 0.345f,
                color = if (startup.errorMessage == null) Color.WHITE else ERROR_COLOR,
                fontScale = min(width, height) * 0.0032f,
                maxWidth = width * 0.78f,
                maxHeight = height * 0.06f,
                bold = true
            )
        }
        startup.errorMessage?.let {
            ui.drawText(
                it,
                width / 2f,
                height * 0.31f,
                color = Color.WHITE,
                fontScale = min(width, height) * 0.0018f,
                maxWidth = width * 0.82f,
                maxHeight = height * 0.045f
            )
        }

        val barWidth = width * 0.82f
        val barHeight = min(height * 0.065f, barWidth * 86f / 549f)
        val bar = UiBounds((width - barWidth) / 2f, height * 0.235f, barWidth, barHeight)
        ui.drawStartupProgressBar(bar, frameProgress)

        val stageY = height * 0.165f
        val firstStageX = width * 0.18f
        val secondStageX = width * 0.5f
        val thirdStageX = width * 0.82f
        val assetsDone = startup.assetProgress >= 1f
        val preparationDone = startup.preparationProgress >= 1f
        val readyDone = startup.readinessProgress >= 1f && startup.isReady
        ui.drawStartupStageConnector(
            firstStageX + width * 0.075f,
            thirdStageX - width * 0.075f,
            stageY,
            if (readyDone) 1f else if (preparationDone) 0.8f else if (assetsDone) 0.55f else 0.2f,
            elapsed
        )
        drawStartupStageIcon(
            firstStageX,
            stageY,
            width,
            STARTUP_LOAD_ICON_PATH,
            assetsDone,
            active = !assetsDone && startup.errorMessage == null,
            elapsed = elapsed
        )
        drawStartupStageIcon(
            secondStageX,
            stageY,
            width,
            STARTUP_PREPARE_ICON_PATH,
            preparationDone,
            active = assetsDone && !preparationDone && startup.errorMessage == null,
            elapsed = elapsed
        )
        drawStartupStageIcon(
            thirdStageX,
            stageY,
            width,
            STARTUP_READY_ICON_PATH,
            readyDone,
            active = preparationDone && !readyDone && startup.errorMessage == null,
            elapsed = elapsed
        )
        ui.drawText(
            "Load Assets",
            firstStageX,
            height * 0.101f,
            color = stageColor(assetsDone, !assetsDone && startup.errorMessage == null),
            fontScale = min(width, height) * 0.0015f,
            maxWidth = width * 0.29f,
            maxHeight = height * 0.035f,
            bold = true
        )
        ui.drawText(
            "Prepare Game",
            secondStageX,
            height * 0.101f,
            color = stageColor(preparationDone, assetsDone && !preparationDone && startup.errorMessage == null),
            fontScale = min(width, height) * 0.0015f,
            maxWidth = width * 0.3f,
            maxHeight = height * 0.035f,
            bold = true
        )
        ui.drawText(
            "Ready to Play",
            thirdStageX,
            height * 0.101f,
            color = stageColor(readyDone, preparationDone && !readyDone && startup.errorMessage == null),
            fontScale = min(width, height) * 0.0015f,
            maxWidth = width * 0.3f,
            maxHeight = height * 0.035f,
            bold = true
        )
        drawPoweredByBranding(width, height)
        ui.finishFrame(delta)

        if (loadingProgressShouldAdvance(elapsed)) {
            displayedProgress = smoothStartupProgress(frameProgress, actualProgress, frameDelta)
        }
        if (backdropDrawn) {
            backdropAlpha = advanceStartupBackdropAlpha(backdropAlpha, frameDelta)
        }
        if (!completed && startupLoadingShouldComplete(completionHoldElapsed, startup)) {
            completed = true
            onComplete()
        }
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    private fun stageColor(complete: Boolean, active: Boolean): Color =
        when {
            complete -> COMPLETE_COLOR
            active -> ACTIVE_COLOR
            else -> PENDING_COLOR
        }

    private fun drawPoweredByBranding(width: Float, height: Float) {
        val brandScale = min(width, height * 0.72f)
        val poweredByY = height * 0.075f
        val websiteY = height * 0.045f
        val shadowOffset = max(1.25f, height * 0.0015f)
        val ruleWidth = min(width * 0.12f, height * 0.045f)
        val ruleHeight = max(1.5f, height * 0.0045f)
        val ruleGap = width * 0.18f
        val ruleBottom = poweredByY - height * 0.005f - ruleHeight / 2f
        val leftRulePath = UiAssetCatalog.sprite("about-divider-left").path
        val rightRulePath = UiAssetCatalog.sprite("about-divider-right").path

        if (uiTextures.containsKey(leftRulePath)) {
            ui.drawTintedSprite(
                leftRulePath,
                UiBounds(width / 2f - ruleGap - ruleWidth / 2f, ruleBottom, ruleWidth, ruleHeight),
                POWERED_BY_COLOR
            )
        }
        if (uiTextures.containsKey(rightRulePath)) {
            ui.drawTintedSprite(
                rightRulePath,
                UiBounds(width / 2f + ruleGap - ruleWidth / 2f, ruleBottom, ruleWidth, ruleHeight),
                POWERED_BY_COLOR
            )
        }
        ui.drawText(
            "POWERED BY",
            width / 2f,
            poweredByY - shadowOffset,
            color = BRANDING_SHADOW_COLOR,
            fontScale = brandScale * 0.0017f,
            maxWidth = width * 0.5f,
            maxHeight = height * 0.024f,
            bold = true
        )
        ui.drawText(
            "POWERED BY",
            width / 2f,
            poweredByY,
            color = POWERED_BY_COLOR,
            fontScale = brandScale * 0.0017f,
            maxWidth = width * 0.5f,
            maxHeight = height * 0.024f,
            bold = true
        )
        ui.drawHomeBrandText(
            "dailyseeto.com",
            width / 2f,
            websiteY,
            Color.WHITE,
            brandScale * 0.003f,
            width * 0.72f,
            height * 0.027f
        )
    }

    private fun drawStartupStageIcon(
        centerX: Float,
        iconCenterY: Float,
        width: Float,
        iconPath: String,
        complete: Boolean,
        active: Boolean,
        elapsed: Float
    ) {
        val iconWidth = width * 0.19f
        val iconHeight = iconWidth * 0.9f
        val iconBounds = UiBounds(
            centerX - iconWidth / 2f,
            iconCenterY - iconHeight / 2f,
            iconWidth,
            iconHeight
        )
        if (!ui.drawFittedSpriteIfLoaded(iconPath, iconBounds)) {
            ui.drawStartupStatusIndicator(centerX, iconCenterY, iconWidth * 0.34f, active, complete, elapsed)
        }
    }

    private companion object {
        val TAGLINE_COLOR = Color.valueOf("FFF3C2")
        val ERROR_COLOR = Color.valueOf("FFD166")
        val COMPLETE_COLOR = Color.valueOf("8CFF9B")
        val ACTIVE_COLOR = Color.valueOf("7BEAFF")
        val PENDING_COLOR = Color.valueOf("C2CFDA")
        val POWERED_BY_COLOR = Color.valueOf("F6D779")
        val BRANDING_SHADOW_COLOR = Color(0.04f, 0.09f, 0.12f, 0.62f)
    }
}
