package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import kotlin.math.min

internal data class GameplayTopHudLayout(
    val artwork: UiBounds,
    val movesCounter: UiBounds,
    val levelCounter: UiBounds,
    val carsCounter: UiBounds,
    val stars: UiBounds,
    val movesPanel: UiBounds,
    val levelShield: UiBounds,
    val carsPanel: UiBounds,
    val pauseArtwork: UiBounds,
    val restartArtwork: UiBounds
) {
    fun pauseTouchTarget(size: Float): UiBounds =
        centeredTouchTarget(pauseArtwork, size)

    fun restartTouchTarget(size: Float): UiBounds =
        centeredTouchTarget(restartArtwork, size)

    private fun centeredTouchTarget(artwork: UiBounds, size: Float): UiBounds {
        val centerX = (artwork.left + artwork.width / 2f)
            .coerceIn(size / 2f, this.artwork.right - size / 2f)
        val centerY = (artwork.bottom + artwork.height / 2f)
            .coerceIn(size / 2f, this.artwork.top - size / 2f)
        return UiBounds(centerX - size / 2f, centerY - size / 2f, size, size)
    }

    companion object {
        const val PAUSE_WIDTH = 267f
        const val MOVES_WIDTH = 524f
        const val LEVEL_WIDTH = 422f
        const val CARS_WIDTH = 519f
        const val RESTART_WIDTH = 298f
        const val PANEL_HEIGHT = 252f
        const val PANEL_HEIGHT_SCALE = 1.15f
        const val LEVEL_HEIGHT = 288f
        const val LEVEL_SCALE = 1.28f
        const val SOURCE_HEIGHT = LEVEL_HEIGHT * LEVEL_SCALE
        const val SOURCE_WIDTH =
            2f * (LEVEL_WIDTH * LEVEL_SCALE / 2f + CARS_WIDTH + RESTART_WIDTH)
        const val ASPECT_RATIO = SOURCE_WIDTH / SOURCE_HEIGHT
        const val BOARD_GAP_RATIO = 0.01f

        private fun sourceRegion(
            artwork: UiBounds,
            sourceWidth: Float,
            sourceHeight: Float,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float
        ): UiBounds = UiBounds(
            artwork.left + artwork.width * left / sourceWidth,
            artwork.bottom + artwork.height * (sourceHeight - bottom) / sourceHeight,
            artwork.width * (right - left) / sourceWidth,
            artwork.height * (bottom - top) / sourceHeight
        )

        fun create(availableBounds: UiBounds): GameplayTopHudLayout {
            val scale = min(
                availableBounds.width / SOURCE_WIDTH,
                availableBounds.height / SOURCE_HEIGHT
            )
            val width = SOURCE_WIDTH * scale
            val height = SOURCE_HEIGHT * scale
            val centerX = availableBounds.left + availableBounds.width / 2f
            val top = availableBounds.top
            val artwork = UiBounds(centerX - width / 2f, top - height, width, height)
            val levelWidth = LEVEL_WIDTH * LEVEL_SCALE * scale
            val levelHeight = LEVEL_HEIGHT * LEVEL_SCALE * scale
            val levelShield = UiBounds(centerX - levelWidth / 2f, top - levelHeight, levelWidth, levelHeight)
            val movesPanel = UiBounds(
                levelShield.left - MOVES_WIDTH * scale,
                top - PANEL_HEIGHT * PANEL_HEIGHT_SCALE * scale,
                MOVES_WIDTH * scale,
                PANEL_HEIGHT * PANEL_HEIGHT_SCALE * scale
            )
            val carsPanel = UiBounds(
                levelShield.right,
                top - PANEL_HEIGHT * PANEL_HEIGHT_SCALE * scale,
                CARS_WIDTH * scale,
                PANEL_HEIGHT * PANEL_HEIGHT_SCALE * scale
            )
            val pauseArtwork = UiBounds(
                movesPanel.left - PAUSE_WIDTH * scale,
                top - PANEL_HEIGHT * scale,
                PAUSE_WIDTH * scale,
                PANEL_HEIGHT * scale
            )
            val restartArtwork = UiBounds(
                carsPanel.right,
                top - PANEL_HEIGHT * scale,
                RESTART_WIDTH * scale,
                PANEL_HEIGHT * scale
            )

            return GameplayTopHudLayout(
                artwork = artwork,
                movesCounter = sourceRegion(
                    movesPanel, MOVES_WIDTH, PANEL_HEIGHT,
                    left = 154f, top = 96f, right = 370f, bottom = 190f
                ),
                levelCounter = sourceRegion(
                    levelShield, LEVEL_WIDTH, LEVEL_HEIGHT,
                    left = 100f, top = 40f, right = 322f, bottom = 149f
                ),
                carsCounter = sourceRegion(
                    carsPanel, CARS_WIDTH, PANEL_HEIGHT,
                    left = 129.5f, top = 96f, right = 389.5f, bottom = 190f
                ),
                stars = sourceRegion(
                    levelShield, LEVEL_WIDTH, LEVEL_HEIGHT,
                    left = 128f, top = 194f, right = 288f, bottom = 228f
                ),
                movesPanel = movesPanel,
                levelShield = levelShield,
                carsPanel = carsPanel,
                pauseArtwork = pauseArtwork,
                restartArtwork = restartArtwork
            )
        }

        fun availableBounds(
            width: Float,
            height: Float,
            margin: Float,
            topMargin: Float,
            boardTop: Float
        ): UiBounds {
            val artworkWidth = (width - margin * 2f).coerceAtLeast(1f)
            val safeBoardGap = maxOf(6f, height * BOARD_GAP_RATIO)
            val availableHeight = (height - topMargin - boardTop - safeBoardGap).coerceAtLeast(1f)
            val scale = min(artworkWidth / SOURCE_WIDTH, availableHeight / SOURCE_HEIGHT)
            val fittedWidth = SOURCE_WIDTH * scale
            val fittedHeight = SOURCE_HEIGHT * scale
            return UiBounds(
                (width - fittedWidth) / 2f,
                height - topMargin - fittedHeight,
                fittedWidth,
                fittedHeight
            )
        }
    }
}

internal class GameplayTopHud(
    private val batch: SpriteBatch,
    uiTextures: Map<String, Texture>
) {
    private val pauseTexture = texture(uiTextures, PAUSE_ART_PATH)
    private val movesTexture = texture(uiTextures, MOVES_ART_PATH)
    private val levelTexture = texture(uiTextures, LEVEL_ART_PATH)
    private val carsTexture = texture(uiTextures, CARS_ART_PATH)
    private val restartTexture = texture(uiTextures, RESTART_ART_PATH)
    private var cachedBounds: UiBounds? = null
    private var cachedLayout: GameplayTopHudLayout? = null

    fun draw(availableBounds: UiBounds): GameplayTopHudLayout {
        val layout = if (cachedBounds == availableBounds) {
            checkNotNull(cachedLayout)
        } else {
            GameplayTopHudLayout.create(availableBounds).also {
                cachedBounds = availableBounds
                cachedLayout = it
            }
        }
        batch.begin()
        batch.color = Color.WHITE
        drawTexture(pauseTexture, layout.pauseArtwork)
        drawTexture(movesTexture, layout.movesPanel)
        drawTexture(carsTexture, layout.carsPanel)
        drawTexture(restartTexture, layout.restartArtwork)
        drawTexture(levelTexture, layout.levelShield)
        batch.color = Color.WHITE
        batch.end()
        return layout
    }

    private fun drawTexture(texture: Texture, bounds: UiBounds) {
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
    }

    private fun texture(textures: Map<String, Texture>, path: String): Texture =
        textures[path] ?: error("No loaded UI texture is mapped to '$path'.")

    companion object {
        const val PAUSE_ART_PATH = "gameplay_top_hud_stacked/hud_pause.png"
        const val MOVES_ART_PATH = "gameplay_top_hud_stacked/hud_moves_dynamic.png"
        const val LEVEL_ART_PATH = "gameplay_top_hud_stacked/hud_level_dynamic.png"
        const val CARS_ART_PATH = "gameplay_top_hud_stacked/hud_cars_dynamic.png"
        const val RESTART_ART_PATH = "gameplay_top_hud_stacked/hud_restart.png"
        const val STAR_ART_PATH = "gameplay_top_hud_stacked/hud_level_star_fill.png"
        val ART_PATHS = setOf(
            PAUSE_ART_PATH, MOVES_ART_PATH, LEVEL_ART_PATH,
            CARS_ART_PATH, RESTART_ART_PATH, STAR_ART_PATH
        )
    }
}
