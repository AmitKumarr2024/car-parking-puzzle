package com.traffic.escape.compat.screens

import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.ScreenUi
import com.traffic.escape.compat.ui.UiAssetCatalog

internal fun splashShouldTransition(startupAssetsReady: Boolean): Boolean = startupAssetsReady

class SplashScreen(
    uiTextures: Map<String, Texture>,
    uiSettings: UiSettingsRepository,
    private val startupAssetsReady: () -> Boolean,
    private val onReady: () -> Unit
) : ScreenAdapter() {
    private val ui = ScreenUi(uiTextures, uiSettings = uiSettings, screenName = "splash")
    private val artworkPath = UiAssetCatalog.sprite("startup-splash-screen").path
    private var transitioned = false

    override fun render(delta: Float) {
        ui.begin(backdrop = null)
        val artworkDrawn = ui.drawCoverSpriteIfLoaded(artworkPath)
        ui.finishFrame(delta)

        if (!transitioned && artworkDrawn && splashShouldTransition(startupAssetsReady())) {
            transitioned = true
            onReady()
        }
    }

    override fun resize(width: Int, height: Int) = ui.resize(width, height)

    override fun dispose() = ui.dispose()
}
