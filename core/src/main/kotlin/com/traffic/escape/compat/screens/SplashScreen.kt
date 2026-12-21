package com.traffic.escape.compat.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiAssetCatalog
import com.traffic.escape.compat.ui.UiBounds
import kotlin.math.max
import kotlin.math.min

internal const val MINIMUM_SPLASH_SECONDS = 4.5f

internal fun splashShouldTransition(elapsedSeconds: Float, splashArtworkReady: Boolean = true): Boolean =
    splashArtworkReady && elapsedSeconds >= MINIMUM_SPLASH_SECONDS

class SplashScreen(
    private val uiTextures: Map<String, Texture>,
    private val uiSettings: UiSettingsRepository,
    private val splashArtworkReady: () -> Boolean,
    private val onReady: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(
        textures = uiTextures,
        uiSettings = uiSettings,
        screenName = "splash"
    )
    private val iconTint = Color.WHITE.cpy()
    private val titleTint = Color.WHITE.cpy()
    private val titleAccentTint = Color.WHITE.cpy()
    private val brandingTint = Color.WHITE.cpy()
    private val brandingRuleTint = Color.WHITE.cpy()
    private val websiteTint = Color.WHITE.cpy()
    private var elapsed = 0f
    private var transitioned = false

    override fun render(delta: Float) {
        elapsed += delta.coerceIn(0f, 0.1f)
        val layout = calculateLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

        ui.begin(background = Color.BLACK, backdrop = null)
        val iconAlpha = (elapsed / ICON_FADE_SECONDS).coerceIn(0f, 1f)
        val iconPath = UiAssetCatalog.sprite("game-icon").path
        if (iconAlpha > 0f && uiTextures.containsKey(iconPath)) {
            iconTint.set(Color.WHITE)
            iconTint.a = iconAlpha
            ui.drawTintedSprite(iconPath, layout.icon, iconTint)
        }

        titleTint.set(Color.WHITE)
        titleTint.a = iconAlpha
        ui.drawText(
            "CAR PARKING",
            ui.viewport.worldWidth / 2f,
            layout.titlePrimaryY,
            color = titleTint,
            fontScale = 1.24f,
            maxWidth = ui.viewport.worldWidth * 0.88f,
            maxHeight = ui.viewport.worldHeight * 0.06f,
            bold = true
        )
        titleAccentTint.set(TITLE_ACCENT_COLOR)
        titleAccentTint.a = iconAlpha
        ui.drawText(
            "PUZZLE",
            ui.viewport.worldWidth / 2f,
            layout.titleSecondaryY,
            color = titleAccentTint,
            fontScale = 1.08f,
            maxWidth = ui.viewport.worldWidth * 0.68f,
            maxHeight = ui.viewport.worldHeight * 0.055f,
            bold = true
        )

        val brandingAlpha = (
            (elapsed - BRANDING_DELAY_SECONDS) / BRANDING_FADE_SECONDS
            ).coerceIn(0f, 1f)
        brandingTint.set(POWERED_BY_COLOR)
        brandingTint.a = brandingAlpha
        drawBrandingRules(layout, brandingAlpha)
        ui.drawText(
            "POWERED BY",
            ui.viewport.worldWidth / 2f,
            layout.poweredByY,
            color = brandingTint,
            fontScale = 0.7f,
            maxWidth = ui.viewport.worldWidth * 0.5f,
            maxHeight = ui.viewport.worldHeight * 0.035f,
            bold = true
        )

        websiteTint.set(Color.WHITE)
        websiteTint.a = brandingAlpha
        ui.drawText(
            "dailyseeto.com",
            ui.viewport.worldWidth / 2f,
            layout.websiteY,
            color = websiteTint,
            fontScale = 1.12f,
            maxWidth = ui.viewport.worldWidth * 0.72f,
            maxHeight = ui.viewport.worldHeight * 0.055f,
            bold = true
        )

        ui.finishFrame(delta)
        if (!transitioned && splashShouldTransition(elapsed, splashArtworkReady())) {
            transitioned = true
            onReady()
        }
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()

    private fun drawBrandingRules(layout: SplashLayout, alpha: Float) {
        if (alpha <= 0f) return
        brandingRuleTint.set(POWERED_BY_COLOR)
        brandingRuleTint.a = alpha
        val leftPath = UiAssetCatalog.sprite("about-divider-left").path
        if (uiTextures.containsKey(leftPath)) {
            ui.drawTintedSprite(leftPath, layout.leftBrandRule, brandingRuleTint)
        }
        val rightPath = UiAssetCatalog.sprite("about-divider-right").path
        if (uiTextures.containsKey(rightPath)) {
            ui.drawTintedSprite(rightPath, layout.rightBrandRule, brandingRuleTint)
        }
    }

    private fun calculateLayout(width: Float, height: Float): SplashLayout {
        val iconSize = min(width * 0.38f, height * 0.19f)
        val ruleWidth = min(width * 0.14f, height * 0.05f)
        val ruleHeight = max(2f, height * 0.006f)
        val ruleGap = width * 0.23f
        val ruleY = height * 0.18f - ruleHeight / 2f
        return SplashLayout(
            icon = UiBounds((width - iconSize) / 2f, height * 0.56f, iconSize, iconSize),
            titlePrimaryY = height * 0.505f,
            titleSecondaryY = height * 0.465f,
            poweredByY = height * 0.18f,
            websiteY = height * 0.135f,
            leftBrandRule = UiBounds(width / 2f - ruleGap - ruleWidth / 2f, ruleY, ruleWidth, ruleHeight),
            rightBrandRule = UiBounds(width / 2f + ruleGap - ruleWidth / 2f, ruleY, ruleWidth, ruleHeight)
        )
    }

    private data class SplashLayout(
        val icon: UiBounds,
        val titlePrimaryY: Float,
        val titleSecondaryY: Float,
        val poweredByY: Float,
        val websiteY: Float,
        val leftBrandRule: UiBounds,
        val rightBrandRule: UiBounds
    )

    private companion object {
        const val ICON_FADE_SECONDS = 0.65f
        const val BRANDING_DELAY_SECONDS = 0.35f
        const val BRANDING_FADE_SECONDS = 0.55f
        val POWERED_BY_COLOR = Color.valueOf("F6D779")
        val TITLE_ACCENT_COLOR = Color.valueOf("F6D779")
    }
}
