package com.traffic.escape.compat.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack
import com.badlogic.gdx.utils.viewport.ScreenViewport
import com.badlogic.gdx.utils.Align
import com.traffic.escape.compat.dev.DeveloperScreenUiConfig
import com.traffic.escape.compat.dev.DeveloperTextAlignment
import com.traffic.escape.compat.dev.DeveloperUiConfigContext
import com.traffic.escape.compat.settings.UiSettingsRepository
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val SCREEN_FADE_DURATION_SECONDS = 0.18f
internal const val LOADING_PROGRESS_START_DELAY_SECONDS = 0.25f

internal fun loadingProgressShouldAdvance(elapsedSeconds: Float): Boolean =
    elapsedSeconds >= LOADING_PROGRESS_START_DELAY_SECONDS

internal fun screenFadeOverlayAlpha(elapsedSeconds: Float): Float =
    (1f - elapsedSeconds.coerceAtLeast(0f) / SCREEN_FADE_DURATION_SECONDS).coerceIn(0f, 1f)

internal fun coverImageBounds(
    viewportWidth: Float,
    viewportHeight: Float,
    textureWidth: Float,
    textureHeight: Float
): UiBounds {
    require(viewportWidth > 0f && viewportHeight > 0f && textureWidth > 0f && textureHeight > 0f) {
        "Viewport and texture dimensions must be positive."
    }

    val imageScale = max(viewportWidth / textureWidth, viewportHeight / textureHeight)
    val imageWidth = textureWidth * imageScale
    val imageHeight = textureHeight * imageScale
    return UiBounds(
        (viewportWidth - imageWidth) / 2f,
        (viewportHeight - imageHeight) / 2f,
        imageWidth,
        imageHeight
    )
}

enum class UiButtonStyle {
    GREEN,
    ORANGE,
    BLUE,
    RED,
    DISABLED
}

enum class UiButtonSymbol {
    NONE,
    PLAY,
    REPLAY,
    GRID,
    SETTINGS
}

enum class UiHomeButtonStyle {
    BLUE,
    PURPLE,
    METALLIC
}

enum class UiHomeGlyph {
    HOME,
    INFO,
    SETTINGS,
    GRID,
    HELP,
    ABOUT,
    STAR,
    GAMES,
    EXIT
}

enum class UiSettingGlyph {
    VIBRATION,
    SCALE,
    ORIENTATION,
    MOTION,
    PARTICLES,
    PREMIUM,
    NO_ADS,
    INFINITY,
    PRIVACY,
    ABOUT,
    NOTIFICATIONS,
    CLOCK
}

enum class UiAboutActionGlyph {
    RATING,
    SHARE,
    CONTACT
}

enum class UiBackdrop {
    CITY,
    HOME,
    HOME_SCENE,
    MODERN_MENU,
    SPLASH,
    LOADING,
    VICTORY,
    TUTORIAL
}

internal const val MIN_UI_TOUCH_TARGET = 44f

internal fun textFitScale(
    glyphWidth: Float,
    glyphHeight: Float,
    maxWidth: Float,
    maxHeight: Float
): Float {
    val widthFit = if (glyphWidth > maxWidth) maxWidth / glyphWidth else 1f
    val heightFit = if (glyphHeight > maxHeight) maxHeight / glyphHeight else 1f
    return min(widthFit, heightFit)
}

class ScreenUi(
    private val textures: Map<String, Texture>,
    private val environmentTextures: Map<String, Texture> = emptyMap(),
    private val carTextures: Map<String, Texture> = emptyMap(),
    private val uiSettings: UiSettingsRepository,
    private val screenName: String = "default",
    private val effectTextures: Map<String, Texture> = emptyMap()
) {
    private class LevelSelectRoundedRectCommand {
        var left = 0f
        var bottom = 0f
        var width = 0f
        var height = 0f
        var radius = 0f
        val color = Color.WHITE.cpy()
    }

    private class LevelSelectSpriteCommand {
        var path = ""
        var left = 0f
        var bottom = 0f
        var width = 0f
        var height = 0f
        val tint = Color.WHITE.cpy()
    }

    private class LevelSelectTextCommand {
        var text = ""
        var centerX = 0f
        var baselineY = 0f
        val color = Color.WHITE.cpy()
        var fontScale = 1f
        var maxWidth = 0f
        var maxHeight = 0f
        var italicShear = 0f
        var bold = false
        var leftAligned = false
        var rightAligned = false
        var boldOffsetPixels = 1.2f
    }

    val viewport = ScreenViewport()
    private val batch = SpriteBatch()
    private val shapes = ShapeRenderer()
    private val font = GameFont.create()
    private val glyphs = GlyphLayout()
    private val levelSelectRoundedRects = mutableListOf<LevelSelectRoundedRectCommand>()
    private val levelSelectBackgroundSprites = mutableListOf<LevelSelectSpriteCommand>()
    private val levelSelectSprites = mutableListOf<LevelSelectSpriteCommand>()
    private val levelSelectTexts = mutableListOf<LevelSelectTextCommand>()
    private var levelSelectRoundedRectCount = 0
    private var levelSelectBackgroundSpriteCount = 0
    private var levelSelectSpriteCount = 0
    private var levelSelectTextCount = 0
    private val italicTextTransform = Matrix4()
    private val savedTextTransform = Matrix4()
    private val pointer = Vector3()
    private val levelSelectPanelPatch by lazy {
        NinePatch(textures.getValue("ui/level-select/panel.png"), 30, 30, 30, 30)
    }
    private val tutorialPanelPatch by lazy {
        NinePatch(textures.getValue(TUTORIAL_PANEL_PATH), 40, 40, 40, 40)
    }
    private var transitionElapsed = 0f
    private var homeAnimationElapsed = 0f
    private var cityAmbientElapsed = 0.0
    private var victoryBackdropSource: Texture? = null
    private var victoryBackdropRegion: TextureRegion? = null
    private val homePlayArrowRegion by lazy {
        val texture = textures[HOME_PLAY_ARROW_PATH]
            ?: error("No loaded UI texture is mapped to '$HOME_PLAY_ARROW_PATH'.")
        TextureRegion(texture)
    }
    private val homePlayArrowMirroredRegion by lazy {
        TextureRegion(homePlayArrowRegion).apply { flip(true, false) }
    }
    private val homePlayArrowTint = Color.WHITE.cpy()
    private val victoryConfetti = VictoryConfettiSystem()
    private val victoryTint = Color.WHITE.cpy()
    private val coinCollectionTint = Color.WHITE.cpy()
    private val victoryPopupStateTint = Color.BLACK.cpy()
    private val victoryPopupPatchTint = Color()
    private val victoryPopupPatchRegions = mutableMapOf<String, TextureRegion>()
    private val victoryPopupArtworkRegions = mutableMapOf<String, TextureRegion>()
    private val startupTint = Color.WHITE.cpy()
    private val splashBrandTint = Color.WHITE.cpy()
    private val coverSpriteTint = Color.WHITE.cpy()
    private val accessibilityControls = mutableListOf<ScreenAccessibilityControl>()
    private val startupGearRegions = mutableMapOf<String, TextureRegion>()
    private val awardsNinePatches = mutableMapOf<String, NinePatch>()
    private val customNinePatches = mutableMapOf<String, NinePatch>()
    private val awardsPanelShadow = Color.valueOf("061126")
    private val awardsPanelBorder = Color.valueOf("19DDF4")
    private val awardsPanelFace = Color.valueOf("071B38")
    private val awardsPanelHighlight = Color.valueOf("15365C")
    private val awardsUnlockedPillBorder = Color.valueOf("0B7D32")
    private val awardsUnlockedPillFace = Color.valueOf("18A842")
    private val awardsCardShadow = Color(0.02f, 0.08f, 0.16f, 0.32f)
    private val awardsStatisticBorder = Color.valueOf("1779B2")
    private val awardsStatisticFace = Color.valueOf("E5F5FF")
    private val awardsStatisticHighlight = Color.valueOf("F7FCFF")
    private val awardsUnlockedBorder = Color.valueOf("E0A91B")
    private val awardsUnlockedFace = Color.valueOf("FFF0A0")
    private val awardsUnlockedHighlight = Color.valueOf("FFFBE7")
    private val awardsLockedBorder = Color.valueOf("168CC4")
    private val awardsLockedFace = Color.valueOf("DDF3FF")
    private val awardsLockedHighlight = Color.valueOf("F5FBFF")
    private val transitionShade = Color(0f, 0f, 0f, 1f)
    private val levelSelectPulseTint = Color(0.10f, 0.54f, 0.36f, 0f)
    private val scale: Float
        get() = min(viewport.worldWidth / 360f, viewport.worldHeight / 700f)
            .coerceIn(0.75f, 1.4f)
    private val developerConfig: DeveloperScreenUiConfig?
        get() = DeveloperUiConfigContext.current?.screen(screenName)

    init {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        viewport.unitsPerPixel = 1f / Gdx.graphics.density.coerceAtLeast(1f)
        resize(Gdx.graphics.width, Gdx.graphics.height)
    }

    fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        batch.projectionMatrix = viewport.camera.combined
        shapes.projectionMatrix = viewport.camera.combined
    }

    fun unproject(screenX: Int, screenY: Int): Vector3 =
        viewport.unproject(pointer.set(screenX.toFloat(), screenY.toFloat(), 0f))

    fun begin(background: Color = BACKGROUND, backdrop: UiBackdrop? = UiBackdrop.CITY) {
        accessibilityControls.clear()
        val configuredBackground = developerConfig?.backgroundColor?.let(Color::valueOf) ?: background
        Gdx.gl.glClearColor(
            configuredBackground.r,
            configuredBackground.g,
            configuredBackground.b,
            configuredBackground.a
        )
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        if (backdrop != null) drawCityBackdrop(backdrop)
    }

    fun drawDimOverlay(alpha: Float, tint: Color = DIM_OVERLAY_COLOR) {
        val blendingEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        splashBrandTint.set(tint)
        splashBrandTint.a = alpha.coerceIn(0f, 1f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = splashBrandTint
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
        if (!blendingEnabled) Gdx.gl.glDisable(GL20.GL_BLEND)
    }

    fun drawVictoryGameplayBackdrop(texture: Texture, shadeAlpha: Float) {
        if (victoryBackdropSource !== texture) {
            victoryBackdropSource = texture
            victoryBackdropRegion = TextureRegion(texture).apply { flip(false, true) }
        }
        val bounds = coverImageBounds(
            viewport.worldWidth,
            viewport.worldHeight,
            texture.width.toFloat(),
            texture.height.toFloat()
        )
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        batch.color = Color.WHITE
        batch.draw(checkNotNull(victoryBackdropRegion), bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        endBatch()
        drawDimOverlay(shadeAlpha, Color.BLACK)
    }

    fun drawVictoryPopupArtwork(
        bounds: UiBounds,
        alpha: Float = 1f,
        earnedStars: Int = 3,
        topSourceHeight: Float = VICTORY_POPUP_ART_HEIGHT
    ) {
        val path = victoryPopupArtworkPathForStars(earnedStars)
        val texture = textures[path]
            ?: error("No loaded UI texture is mapped to '$path'.")
        val bottomCapSourceY = VICTORY_POPUP_COMPACT_CROP_START.toInt()
        val bottomCapHeight = VICTORY_POPUP_BOTTOM_CAP_HEIGHT.toInt()
        if (topSourceHeight >= texture.height) {
            drawVictoryImage(path, bounds, alpha)
            return
        }
        val scale = bounds.width / texture.width
        val slices = victoryPopupArtworkSlices(topSourceHeight, scale)
        val topRegion = victoryPopupArtworkRegions.getOrPut(path) { TextureRegion(texture) }
        topRegion.setRegion(
            0f,
            0f,
            1f,
            slices.topSourceHeight.toFloat() / texture.height
        )
        val connector = if (slices.connectorSourceHeight > 0) {
            victoryPopupArtworkRegions.getOrPut("$path#compact-connector") {
                TextureRegion(texture)
            }.apply {
                setRegion(
                    0,
                    slices.topSourceHeight,
                    texture.width,
                    slices.connectorSourceHeight
                )
            }
        } else {
            null
        }
        val bottomCap = victoryPopupArtworkRegions.getOrPut("$path#compact-bottom-cap") {
            TextureRegion(texture)
        }.apply {
            setRegion(0, bottomCapSourceY, texture.width, bottomCapHeight)
        }
        victoryTint.set(Color.WHITE)
        victoryTint.a *= alpha.coerceIn(0f, 1f)
        batch.begin()
        batch.color = victoryTint
        batch.draw(
            topRegion,
            bounds.left,
            bounds.bottom + slices.bottomCapScreenHeight + slices.connectorScreenHeight,
            bounds.width,
            slices.topSourceHeight * scale
        )
        if (connector != null) {
            batch.draw(
                connector,
                bounds.left,
                bounds.bottom + slices.bottomCapScreenHeight,
                bounds.width,
                slices.connectorScreenHeight
            )
        }
        batch.draw(
            bottomCap,
            bounds.left,
            bounds.bottom,
            bounds.width,
            slices.bottomCapScreenHeight
        )
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawVictoryPopupArtworkPatch(
        bounds: UiBounds,
        patchId: String,
        sourceX: Int,
        sourceY: Int,
        sourceWidth: Int,
        sourceHeight: Int,
        enabled: Boolean = true,
        pressed: Boolean = false
    ) {
        val texture = textures[VICTORY_POPUP_ART_PATH]
            ?: error("No loaded UI texture is mapped to '$VICTORY_POPUP_ART_PATH'.")
        val regionKey = "compact-navigation-$patchId"
        val region = victoryPopupPatchRegions.getOrPut(regionKey) {
            TextureRegion(texture, sourceX, sourceY, sourceWidth, sourceHeight)
        }
        victoryTint.set(Color.WHITE)
        if (!enabled) victoryTint.mul(0.82f)
        if (pressed) victoryTint.mul(0.82f)
        batch.begin()
        batch.color = victoryTint
        batch.draw(region, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawVictoryPopupPatch(
        popup: UiBounds,
        patchId: String,
        destinationX: Int,
        destinationY: Int,
        destinationWidth: Int,
        destinationHeight: Int,
        sourceX: Int,
        sourceY: Int,
        sourceWidth: Int,
        sourceHeight: Int
    ) {
        val texture = textures[VICTORY_POPUP_ART_PATH]
            ?: error("No loaded UI texture is mapped to '$VICTORY_POPUP_ART_PATH'.")
        val region = victoryPopupPatchRegions.getOrPut(patchId) {
            TextureRegion(
                texture,
                sourceX,
                sourceY,
                sourceWidth,
                sourceHeight
            )
        }
        val bounds = victoryPopupSourceRect(
            popup,
            destinationX.toFloat(),
            destinationY.toFloat(),
            destinationWidth.toFloat(),
            destinationHeight.toFloat()
        )
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        batch.color = Color.WHITE
        batch.draw(region, bounds.left, bounds.bottom, bounds.width, bounds.height)
        endBatch()
    }

    fun drawVictoryPopupSolidPatch(
        bounds: UiBounds,
        red: Float,
        green: Float,
        blue: Float,
        alpha: Float = 1f,
        cornerRadius: Float = 0f
    ) {
        victoryPopupPatchTint.set(red, green, blue, alpha.coerceIn(0f, 1f))
        if (cornerRadius > 0f) {
            fillRoundRect(bounds, cornerRadius, victoryPopupPatchTint)
            return
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = victoryPopupPatchTint
        shapes.rect(bounds.left, bounds.bottom, bounds.width, bounds.height)
        shapes.end()
    }

    fun drawVictoryPopupStars(popup: UiBounds, earnedStars: Int) {
        require(earnedStars in 1..3)
        repeat(3) { index ->
            val bounds = victoryPopupSourceRect(
                popup,
                500f + index * 45f,
                594f,
                40f,
                42f
            )
            drawVictoryImage(
                if (index < earnedStars) VICTORY_STAR_GOLD_PATH else VICTORY_STAR_EMPTY_PATH,
                bounds
            )
        }
    }

    fun drawVictoryPopupButtonState(bounds: UiBounds, enabled: Boolean, pressed: Boolean) {
        if (enabled && !pressed) return
        victoryPopupStateTint.set(0.01f, 0.025f, 0.06f, if (enabled) 0.2f else 0.48f)
        fillRoundRect(bounds, bounds.height * 0.18f, victoryPopupStateTint)
        if (pressed) {
            victoryPopupStateTint.set(Color.WHITE)
            victoryPopupStateTint.a = 0.1f
            fillRoundRect(
                UiBounds(
                    bounds.left + bounds.width * 0.08f,
                    bounds.bottom + bounds.height * 0.12f,
                    bounds.width * 0.84f,
                    bounds.height * 0.76f
                ),
                bounds.height * 0.14f,
                victoryPopupStateTint
            )
        }
    }

    fun finishFrame(delta: Float, reducedMotion: Boolean = false) {
        val motionReduced = reducedMotion || uiSettings.isReducedMotionEnabled()
        val animationDelta = if (motionReduced) 0f else delta.coerceAtLeast(0f)
        homeAnimationElapsed = (homeAnimationElapsed + animationDelta) %
            HOME_ANIMATION_LOOP_SECONDS
        cityAmbientElapsed += animationDelta.coerceIn(0f, 0.1f).toDouble()
        transitionElapsed = if (motionReduced) {
            SCREEN_FADE_DURATION_SECONDS
        } else {
            (transitionElapsed + animationDelta)
                .coerceAtMost(SCREEN_FADE_DURATION_SECONDS)
        }
        ScreenAccessibilityRegistry.publish(
            accessibilityControls,
            viewport.worldWidth,
            viewport.worldHeight
        )
        val alpha = screenFadeOverlayAlpha(transitionElapsed)
        if (alpha <= 0f) return

        transitionShade.a = alpha
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = transitionShade
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
    }

    fun updateAndDrawVictoryConfetti(delta: Float) {
        if (!uiSettings.settings.particleEffectsEnabled || uiSettings.isReducedMotionEnabled()) {
            victoryConfetti.reset()
            return
        }
        victoryConfetti.update(delta, viewport.worldWidth, viewport.worldHeight)
        victoryConfetti.draw(shapes)
    }

    fun resetVictoryConfetti() = victoryConfetti.reset()

    fun registerAccessibleButton(label: String, bounds: UiBounds, enabled: Boolean = true) {
        registerAccessibilityControl(
            ScreenAccessibilityControl(
                label = label,
                bounds = configuredButtonBounds(bounds),
                enabled = enabled
            )
        )
    }

    fun registerAccessibleText(label: String, bounds: UiBounds) {
        registerAccessibilityControl(
            ScreenAccessibilityControl(
                label = label,
                bounds = bounds,
                role = AccessibilityControlRole.TEXT,
                enabled = true
            )
        )
    }

    fun registerAccessibleSwitch(label: String, bounds: UiBounds, checked: Boolean, enabled: Boolean = true) {
        registerAccessibilityControl(
            ScreenAccessibilityControl(
                label = label,
                bounds = configuredButtonBounds(bounds),
                role = AccessibilityControlRole.SWITCH,
                enabled = enabled,
                checked = checked
            )
        )
    }

    fun registerAccessibleSlider(label: String, bounds: UiBounds, value: Float, enabled: Boolean = true) {
        registerAccessibilityControl(
            ScreenAccessibilityControl(
                label = label,
                bounds = configuredButtonBounds(bounds),
                role = AccessibilityControlRole.SLIDER,
                enabled = enabled,
                value = value.coerceIn(0f, 1f)
            )
        )
    }

    private fun registerAccessibilityControl(control: ScreenAccessibilityControl) {
        if (control.label.isNotBlank() && control.bounds.width > 0f && control.bounds.height > 0f) {
            accessibilityControls += control
        }
    }

    fun drawVictoryHeroGlow(centerX: Float, centerY: Float, radius: Float) {
        val rays = textures[VICTORY_RAYS_PATH]
        val centerGlow = textures[VICTORY_CENTER_GLOW_PATH]
        if (rays != null && centerGlow != null) {
            val raysWidth = min(viewport.worldWidth * 0.96f, radius * 3f)
            val raysHeight = raysWidth * rays.height / rays.width
            drawVictoryImage(
                VICTORY_RAYS_PATH,
                UiBounds(centerX - raysWidth / 2f, centerY - raysHeight / 2f, raysWidth, raysHeight),
                alpha = 0.22f
            )
            val glowWidth = min(viewport.worldWidth * 0.58f, radius * 1.65f)
            val glowHeight = glowWidth * centerGlow.height / centerGlow.width
            drawVictoryImage(
                VICTORY_CENTER_GLOW_PATH,
                UiBounds(centerX - glowWidth / 2f, centerY - glowHeight / 2f, glowWidth, glowHeight),
                alpha = 0.32f
            )
            return
        }
        val burst = effectTextures[GOLDEN_CELEBRATION_BURST_PATH]
        if (burst != null) {
            val width = min(viewport.worldWidth * 0.96f, radius * 3f)
            val height = width * burst.height / burst.width
            victoryTint.set(Color.WHITE)
            victoryTint.a = 0.22f
            batch.begin()
            batch.color = victoryTint
            batch.draw(
                burst,
                centerX - width / 2f,
                centerY - height / 2f,
                width,
                height
            )
            batch.color = Color.WHITE
            endBatch()
            return
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(7) { index ->
            val fraction = index.toFloat() / 6f
            victoryTint.set(VICTORY_GLOW)
            victoryTint.a = VICTORY_GLOW.a * (1f - fraction) * 0.5f
            shapes.color = victoryTint
            shapes.circle(centerX, centerY, radius * (0.18f + fraction * 0.82f), 48)
        }
        shapes.end()
    }

    fun drawVictoryMovesIcon(bounds: UiBounds) {
        val radius = bounds.height * 0.28f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 1f, bounds.width, bounds.height),
            radius,
            VICTORY_MOVE_SHADOW
        )
        fillRoundRect(bounds, radius, VICTORY_MOVE_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            VICTORY_MOVE_FACE
        )
        val centerY = bounds.bottom + bounds.height / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color.WHITE
        shapes.rect(
            bounds.left + bounds.width * 0.28f,
            centerY - bounds.height * 0.07f,
            bounds.width * 0.44f,
            bounds.height * 0.14f
        )
        shapes.triangle(
            bounds.left + bounds.width * 0.12f,
            centerY,
            bounds.left + bounds.width * 0.34f,
            centerY + bounds.height * 0.25f,
            bounds.left + bounds.width * 0.34f,
            centerY - bounds.height * 0.25f
        )
        shapes.triangle(
            bounds.right - bounds.width * 0.12f,
            centerY,
            bounds.right - bounds.width * 0.34f,
            centerY + bounds.height * 0.25f,
            bounds.right - bounds.width * 0.34f,
            centerY - bounds.height * 0.25f
        )
        shapes.end()
    }

    fun drawVictoryClockIcon(bounds: UiBounds) {
        val radius = min(bounds.width, bounds.height) * 0.42f
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = VICTORY_BUTTON_GOLD
        shapes.circle(centerX, centerY, radius, 24)
        shapes.color = VICTORY_BLUE_FACE
        shapes.circle(centerX, centerY, radius * 0.78f, 24)
        shapes.color = VICTORY_BUTTON_GOLD
        shapes.rectLine(
            centerX,
            centerY,
            centerX,
            centerY + radius * 0.46f,
            max(1.5f, radius * 0.16f)
        )
        shapes.rectLine(
            centerX,
            centerY,
            centerX + radius * 0.36f,
            centerY,
            max(1.5f, radius * 0.16f)
        )
        shapes.end()
    }

    fun drawVictoryCannons() {
        if (victoryConfetti.hasFinishedLaunch) return

        val width = viewport.worldWidth
        val height = viewport.worldHeight
        val leftCannon = textures[VICTORY_CANNON_LEFT_PATH]
        val rightCannon = textures[VICTORY_CANNON_RIGHT_PATH]
        if (leftCannon != null && rightCannon != null) {
            val size = min(width * 0.22f, min(width, height) * 0.18f)
            val leftHeight = size * leftCannon.height / leftCannon.width
            val rightHeight = size * rightCannon.height / rightCannon.width
            val insetX = width * 0.02f
            val insetY = height * 0.01f
            drawVictoryImage(
                VICTORY_CANNON_LEFT_PATH,
                UiBounds(insetX, insetY, size, leftHeight)
            )
            drawVictoryImage(
                VICTORY_CANNON_RIGHT_PATH,
                UiBounds(width - insetX - size, insetY, size, rightHeight)
            )
            return
        }
        val size = min(width, height) * 0.16f
        val insetX = size * 0.12f
        val insetY = size * 0.08f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawVictoryCannon(shapes, insetX, insetY, size, 1f)
        drawVictoryCannon(shapes, width - insetX, insetY, size, -1f)
        shapes.end()
    }

    fun drawVictoryStarSlot(
        bounds: UiBounds,
        earned: Boolean,
        progress: Float,
        elapsed: Float,
        starIndex: Int,
        reducedMotion: Boolean = false
    ) {
        val entrance = victoryBounceScale(progress)
        if (entrance <= 0f) return
        val pulse = if (earned) victoryStarPulse(elapsed, starIndex, reducedMotion) else 1f
        val radius = min(bounds.width, bounds.height) * 0.43f * entrance * pulse
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val rotation = if (earned) victoryStarRotation(elapsed, starIndex, reducedMotion) else 0f
        val alpha = progress.coerceIn(0f, 1f)

        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (earned) {
            victoryTint.set(VICTORY_STAR_GLOW)
            victoryTint.a *= alpha * 0.42f
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 1.12f, rotation)

            victoryTint.set(VICTORY_STAR_EARNED_EDGE)
            victoryTint.a *= alpha
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 1.02f, rotation)

            victoryTint.set(VICTORY_STAR_GOLD)
            victoryTint.a *= alpha
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 0.95f, rotation)

            victoryTint.set(VICTORY_STAR_HIGHLIGHT)
            victoryTint.a *= alpha * 0.72f
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 0.69f, rotation)

            val twinkle = victoryStarTwinkle(elapsed, starIndex, reducedMotion)
            victoryTint.set(Color.WHITE)
            victoryTint.a = alpha * (0.22f + twinkle * 0.7f)
            shapes.color = victoryTint
            shapes.circle(
                centerX + radius * 0.34f,
                centerY + radius * 0.32f,
                radius * (0.025f + twinkle * 0.025f),
                12
            )
        } else {
            victoryTint.set(VICTORY_STAR_SHADOW)
            victoryTint.a *= alpha
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 1.04f, rotation)

            victoryTint.set(VICTORY_STAR_EMPTY)
            victoryTint.a *= alpha
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 0.94f, rotation)

            victoryTint.set(VICTORY_STAR_EMPTY_HIGHLIGHT)
            victoryTint.a *= alpha * 0.72f
            shapes.color = victoryTint
            drawVictoryStar(centerX, centerY, radius * 0.69f, rotation)
        }
        shapes.end()
    }

    private fun drawVictoryStar(centerX: Float, centerY: Float, radius: Float, rotation: Float) {
        val rotationRadians = Math.toRadians(rotation.toDouble())
        var previousX = centerX + cos(rotationRadians - Math.PI / 2.0).toFloat() * radius
        var previousY = centerY + sin(rotationRadians - Math.PI / 2.0).toFloat() * radius
        for (index in 1..10) {
            val angle = rotationRadians - Math.PI / 2.0 + index * Math.PI / 5.0
            val pointRadius = if (index % 2 == 0) radius else radius * 0.46f
            val pointX = centerX + cos(angle).toFloat() * pointRadius
            val pointY = centerY + sin(angle).toFloat() * pointRadius
            shapes.triangle(centerX, centerY, previousX, previousY, pointX, pointY)
            previousX = pointX
            previousY = pointY
        }
    }

    private fun drawVictoryImage(
        path: String,
        bounds: UiBounds,
        alpha: Float = 1f,
        pressed: Boolean = false,
        enabled: Boolean = true,
        tint: Color = Color.WHITE,
        region: TextureRegion? = null
    ): Boolean {
        val texture = textures[path] ?: return false
        victoryTint.set(tint)
        if (!enabled) victoryTint.mul(0.82f)
        if (pressed) victoryTint.mul(0.82f)
        victoryTint.a *= alpha.coerceIn(0f, 1f)
        batch.begin()
        batch.color = victoryTint
        if (region == null) {
            batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        } else {
            batch.draw(region, bounds.left, bounds.bottom, bounds.width, bounds.height)
        }
        batch.color = Color.WHITE
        endBatch()
        return true
    }

    private fun drawVictoryImageFitted(
        path: String,
        bounds: UiBounds,
        alpha: Float = 1f,
        pressed: Boolean = false,
        enabled: Boolean = true
    ): Boolean {
        val texture = textures[path] ?: return false
        val region = TextureRegion(texture)
        val sourceWidth = region.regionWidth.toFloat()
        val sourceHeight = region.regionHeight.toFloat()
        val imageScale = min(bounds.width / sourceWidth, bounds.height / sourceHeight)
        val imageWidth = sourceWidth * imageScale
        val imageHeight = sourceHeight * imageScale
        return drawVictoryImage(
            path,
            UiBounds(
                bounds.left + (bounds.width - imageWidth) / 2f,
                bounds.bottom + (bounds.height - imageHeight) / 2f,
                imageWidth,
                imageHeight
            ),
            alpha,
            pressed,
            enabled,
            region = region
        )
    }

    fun drawVictorySprite(path: String, bounds: UiBounds, progress: Float) {
        val scale = victoryBounceScale(progress)
        if (scale <= 0f) return
        victoryTint.set(Color.WHITE)
        victoryTint.a = progress.coerceIn(0f, 1f)
        drawTintedSprite(path, scaledBounds(bounds, scale), victoryTint)
    }

    fun drawVictoryBanner(
        bounds: UiBounds,
        title: String,
        progress: Float,
        subtitle: String = "CHALLENGE CLEARED",
        ribbonArtwork: Boolean = false
    ) {
        val alpha = progress.coerceIn(0f, 1f)
        if (alpha <= 0f) return
        val drop = (1f - alpha) * bounds.height * 0.45f
        val visual = scaledBounds(
            UiBounds(bounds.left, bounds.bottom + drop, bounds.width, bounds.height),
            0.8f + alpha * 0.2f
        )
        drawVictoryTitlePlate(visual, title, subtitle, alpha, ribbonArtwork)
    }

    fun drawVictoryRewardOptionButton(
        bounds: UiBounds,
        artworkPath: String,
        pressed: Boolean,
        enabled: Boolean,
        alpha: Float = 1f
    ) {
        check(
            drawVictoryImageFitted(
                artworkPath,
                scaledBounds(bounds, if (pressed) 0.96f else 1f),
                alpha = alpha,
                pressed = pressed,
                enabled = enabled
            )
        ) { "No loaded UI texture is mapped to '$artworkPath'." }
    }

    fun drawVictoryNavigationButton(
        bounds: UiBounds,
        artworkPath: String,
        enabled: Boolean,
        pressed: Boolean
    ) {
        check(
            drawVictoryImage(
                artworkPath,
                scaledBounds(bounds, if (pressed) 0.96f else 1f),
                pressed = pressed,
                enabled = enabled
            )
        ) { "No loaded UI texture is mapped to '$artworkPath'." }
    }

    fun drawVictoryCoinCollectionBackdrop(frame: UiBounds, elapsed: Float, alpha: Float = 1f) {
        val width = viewport.worldWidth
        val height = viewport.worldHeight
        val centerX = width / 2f
        val lightCenterY = height * 0.59f
        val pulse = 0.88f + (sin(elapsed * 1.8f) + 1f) * 0.06f
        val frameRadius = min(frame.width * 0.095f, frame.height * 0.045f)
        for (layer in 3 downTo 1) {
            val spread = width * 0.004f * layer
            coinCollectionTint.set(0.05f, 0.72f, 1f, alpha.coerceIn(0f, 1f) * (0.035f + 0.018f * pulse))
            fillRoundRect(
                UiBounds(frame.left - spread, frame.bottom - spread, frame.width + spread * 2f, frame.height + spread * 2f),
                frameRadius + spread,
                coinCollectionTint
            )
        }
        coinCollectionTint.set(COLLECTION_FRAME_BLUE)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f) * 0.94f
        fillRoundRect(frame, frameRadius, coinCollectionTint)
        val borderInset = max(viewport.unitsPerPixel * 2f, min(frame.width, frame.height) * 0.008f)
        coinCollectionTint.set(COLLECTION_FRAME_HIGHLIGHT)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f) * 0.96f
        fillRoundRect(
            UiBounds(frame.left + borderInset, frame.bottom + borderInset, frame.width - borderInset * 2f, frame.height - borderInset * 2f),
            frameRadius - borderInset,
            coinCollectionTint
        )
        coinCollectionTint.set(COLLECTION_FRAME_FACE)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        fillRoundRect(
            UiBounds(frame.left + borderInset * 2.2f, frame.bottom + borderInset * 2.2f, frame.width - borderInset * 4.4f, frame.height - borderInset * 4.4f),
            frameRadius - borderInset * 2f,
            coinCollectionTint
        )
        val content = UiBounds(
            frame.left + borderInset * 2.2f,
            frame.bottom + borderInset * 2.2f,
            frame.width - borderInset * 4.4f,
            frame.height - borderInset * 4.4f
        )
        drawClipped(content) {
            shapes.projectionMatrix = viewport.camera.combined
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            for (layer in 9 downTo 1) {
                val radius = min(width * 0.78f, height * 0.54f) * (0.18f + layer * 0.095f)
                shapes.color.set(0.015f, 0.28f, 0.62f, alpha.coerceIn(0f, 1f) * 0.012f * (10 - layer))
                shapes.circle(centerX, lightCenterY, radius, 64)
            }
            for (ray in 0 until 24) {
                val angle = (ray * 15f + 6f) * Math.PI.toFloat() / 180f
                val rayLength = min(width * 0.86f, height * 0.56f) * (0.78f + (ray % 4) * 0.07f)
                val halfWidth = rayLength * if (ray % 2 == 0) 0.018f else 0.008f
                val endX = centerX + cos(angle) * rayLength
                val endY = lightCenterY + sin(angle) * rayLength
                shapes.color.set(0.06f, 0.36f, 0.76f, alpha.coerceIn(0f, 1f) * 0.035f)
                shapes.triangle(
                    centerX,
                    lightCenterY,
                    endX - sin(angle) * halfWidth,
                    endY + cos(angle) * halfWidth,
                    endX + sin(angle) * halfWidth,
                    endY - cos(angle) * halfWidth
                )
            }
            for (sparkle in COLLECTION_SPARKLES.indices) {
                val data = COLLECTION_SPARKLES[sparkle]
                val sparklePulse = 0.35f + (sin(elapsed * data[4] + data[3]) + 1f) * 0.32f
                val x = width * data[0]
                val y = height * data[1]
                val size = min(width, height) * data[2] * sparklePulse
                shapes.color.set(1f, 0.86f, 0.36f, alpha.coerceIn(0f, 1f) * sparklePulse * 0.75f)
                shapes.circle(x, y, size * 0.24f, 16)
                shapes.rect(x - size * 0.06f, y - size * 0.6f, size * 0.12f, size * 1.2f)
                shapes.rect(x - size * 0.6f, y - size * 0.06f, size * 1.2f, size * 0.12f)
            }
            shapes.end()
        }
    }

    fun drawVictoryCoinCollectionCoin(bounds: UiBounds, elapsed: Float, alpha: Float = 1f) {
        val path = "ui/reward-collection/reward-coin-star.png"
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val pulse = 1f + sin(elapsed * 2.2f) * 0.018f
        val size = bounds.width * pulse
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f + sin(elapsed * 1.4f) * bounds.height * 0.018f
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (layer in 7 downTo 1) {
            shapes.color.set(1f, 0.58f, 0.04f, alpha.coerceIn(0f, 1f) * 0.012f * (8 - layer))
            shapes.circle(centerX, centerY, bounds.width * (0.25f + layer * 0.1f), 48)
        }
        shapes.end()
        val visual = UiBounds(
            bounds.left + (bounds.width - size) / 2f,
            centerY - size / 2f,
            size,
            size
        )
        drawCoinCollectionTexture(texture, visual, alpha, sin(elapsed * 1.1f) * 2.2f)
    }

    fun drawVictoryCoinCollectionWallet(bounds: UiBounds, pulse: Float, alpha: Float = 1f) {
        val path = "ui/reward-collection/reward-wallet-star.png"
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val amount = pulse.coerceIn(0f, 1f)
        drawCoinCollectionTexture(texture, scaledBounds(bounds, 1f + amount * 0.035f), alpha, 0f)
    }

    fun drawVictoryCoinCollectionFlyingCoin(bounds: UiBounds, alpha: Float, rotationDegrees: Float, horizontalScale: Float) {
        val path = "ui/reward-collection/reward-coin-star.png"
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        drawCoinCollectionTexture(texture, bounds, alpha, rotationDegrees, horizontalScale)
    }

    fun drawVictoryCoinCollectionStatus(bounds: UiBounds, alpha: Float = 1f) {
        if (alpha <= 0f) return
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height * 0.43f
        val text = "COLLECTING COINS..."
        coinCollectionTint.set(COLLECTION_TEXT_SHADOW)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            text,
            centerX,
            centerY - viewport.unitsPerPixel,
            coinCollectionTint,
            scale * 1.35f,
            bounds.width * 0.96f,
            bounds.height * 0.88f,
            bold = true,
            boldOffsetPixels = 1f
        )
        coinCollectionTint.set(Color.WHITE)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            text,
            centerX,
            centerY,
            coinCollectionTint,
            scale * 1.35f,
            bounds.width * 0.96f,
            bounds.height * 0.88f,
            bold = true,
            boldOffsetPixels = 1.2f
        )
    }

    fun drawVictoryCoinCollectionCounter(
        bounds: UiBounds,
        reward: Int,
        progress: Float,
        alpha: Float = 1f
    ) {
        require(reward >= 0) { "Victory coin reward cannot be negative." }
        if (alpha <= 0f) return
        val frame = victoryCoinCounterFrame(reward, progress)
        val displayBounds = victoryCoinCounterDisplayBounds(
            bounds,
            frame.digitCount,
            viewport.worldWidth
        )
        val currentDigits = frame.currentAmount.toString().padStart(frame.digitCount, '0')
        val nextDigits = frame.nextAmount.toString().padStart(frame.digitCount, '0')
        val cellGap = displayBounds.height * 0.08f
        val sideInset = displayBounds.width * 0.035f
        val availableWidth = displayBounds.width - sideInset * 2f - cellGap * (frame.digitCount - 1)
        val cellWidth = availableWidth / frame.digitCount
        for (index in 0 until frame.digitCount) {
            val cell = UiBounds(
                displayBounds.left + sideInset + index * (cellWidth + cellGap),
                displayBounds.bottom + displayBounds.height * 0.05f,
                cellWidth,
                displayBounds.height * 0.9f
            )
            val offset = cell.height * frame.digitProgress
            drawClipped(cell) {
                drawDigitWheel(currentDigits[index], nextDigits[index], cell, offset, alpha)
            }
        }
    }

    private fun drawDigitWheel(current: Char, next: Char, cell: UiBounds, offset: Float, alpha: Float) {
        if (current == next) {
            drawCoinCounterDigit(current, cell, alpha)
            return
        }
        drawCoinCounterDigit(
            current,
            UiBounds(cell.left, cell.bottom + offset, cell.width, cell.height),
            alpha
        )
        drawCoinCounterDigit(
            next,
            UiBounds(cell.left, cell.bottom + offset - cell.height, cell.width, cell.height),
            alpha
        )
    }

    private fun drawCoinCounterDigit(digit: Char, bounds: UiBounds, alpha: Float) {
        val textBounds = victoryCoinCounterDigitTextBounds(bounds)
        coinCollectionTint.set(COLLECTION_DIGIT_SHADOW)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        drawTextCenteredInBounds(
            digit.toString(),
            UiBounds(textBounds.left, textBounds.bottom - viewport.unitsPerPixel, textBounds.width, textBounds.height),
            coinCollectionTint,
            fontScale = scale * 2.9f,
            maxWidth = textBounds.width * 0.94f,
            maxHeight = textBounds.height,
            bold = true
        )
        coinCollectionTint.set(COLLECTION_DIGIT_GOLD)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        drawTextCenteredInBounds(
            digit.toString(),
            textBounds,
            coinCollectionTint,
            fontScale = scale * 2.9f,
            maxWidth = textBounds.width * 0.94f,
            maxHeight = textBounds.height,
            bold = true
        )
    }

    private fun drawCoinCollectionTexture(
        texture: Texture,
        bounds: UiBounds,
        alpha: Float,
        rotationDegrees: Float,
        horizontalScale: Float = 1f
    ) {
        coinCollectionTint.set(Color.WHITE)
        coinCollectionTint.a = alpha.coerceIn(0f, 1f)
        batch.begin()
        batch.color = coinCollectionTint
        batch.draw(
            texture,
            bounds.left,
            bounds.bottom,
            bounds.width / 2f,
            bounds.height / 2f,
            bounds.width,
            bounds.height,
            horizontalScale.coerceAtLeast(0.05f),
            1f,
            rotationDegrees,
            0,
            0,
            texture.width,
            texture.height,
            false,
            false
        )
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawVictoryCoinReward(
        bounds: UiBounds,
        amountBounds: UiBounds,
        coins: Int,
        alpha: Float = 1f
    ) {
        require(coins >= 0) { "Victory coin reward cannot be negative." }
        if (coins == 0 || alpha <= 0f) return

        check(drawVictoryImage(VICTORY_REWARD_PANEL_PATH, bounds, alpha)) {
            "No loaded UI texture is mapped to '$VICTORY_REWARD_PANEL_PATH'."
        }
        check(
            drawVictoryImageFitted(
                VICTORY_REWARD_STACK_PATH,
                UiBounds(
                    bounds.left + bounds.width * 0.06f,
                    bounds.bottom + bounds.height * 0.08f,
                    bounds.width * 0.38f,
                    bounds.height * 0.84f
                ),
                alpha = alpha
            )
        ) {
            "No loaded UI texture is mapped to '$VICTORY_REWARD_STACK_PATH'."
        }
        val titleCenterX = amountBounds.left + amountBounds.width / 2f
        val titleY = bounds.bottom + bounds.height * 0.74f
        victoryTint.set(Color.valueOf("06183B"))
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "YOUR REWARD",
            titleCenterX,
            titleY - scale * 0.035f,
            victoryTint,
            scale * 1.02f,
            amountBounds.width,
            amountBounds.height * 0.35f,
            bold = true,
            boldOffsetPixels = 2f
        )
        victoryTint.set(Color.WHITE)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "YOUR REWARD",
            titleCenterX,
            titleY,
            victoryTint,
            scale * 1.02f,
            amountBounds.width,
            amountBounds.height * 0.35f,
            bold = true,
            boldOffsetPixels = 1.5f
        )
        victoryTint.set(Color.valueOf("681405"))
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "+$coins COINS",
            titleCenterX,
            amountBounds.bottom + amountBounds.height * 0.55f - scale * 0.04f,
            victoryTint,
            scale * 1.46f,
            amountBounds.width,
            amountBounds.height * 0.76f,
            bold = true,
            boldOffsetPixels = 2f
        )
        victoryTint.set(VICTORY_BUTTON_GOLD)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "+$coins COINS",
            titleCenterX,
            amountBounds.bottom + amountBounds.height * 0.55f,
            victoryTint,
            scale * 1.46f,
            amountBounds.width,
            amountBounds.height * 0.76f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
    }

    fun drawVictoryPopupPanel(bounds: UiBounds) {
        drawVictoryButtonFrame(bounds, VICTORY_RESULTS_FACE, 1f)
    }

    fun drawVictoryWalletBalance(bounds: UiBounds, balanceText: String) {
        val radius = min(bounds.height * 0.36f, 14f)
        victoryTint.set(VICTORY_BLUE_SHADOW)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            victoryTint
        )
        victoryTint.set(Color.valueOf("101C35"))
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            victoryTint
        )
        victoryTint.set(Color.WHITE)
        drawText(
            balanceText,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.3f,
            victoryTint,
            scale * 1.3f,
            bounds.width * 0.96f,
            bounds.height * 0.82f,
            bold = true,
            boldOffsetPixels = 1.2f
        )
    }

    fun drawVictoryCoinChoicePanel(bounds: UiBounds, coins: Int, status: String, alpha: Float = 1f) {
        require(coins > 0) { "Victory coin choice requires a positive reward." }
        if (alpha <= 0f) return

        drawVictoryButtonFrame(bounds, VICTORY_RESULTS_FACE, alpha)
        val iconSize = min(bounds.height * 0.28f, bounds.width * 0.12f)
        drawVictoryImage(
            VICTORY_COIN_PATH,
            UiBounds(
                bounds.left + bounds.width * 0.15f,
                bounds.bottom + bounds.height * 0.77f - iconSize / 2f,
                iconSize,
                iconSize
            ),
            alpha = alpha,
            tint = VICTORY_BUTTON_GOLD
        )
        victoryTint.set(Color.WHITE)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "YOUR REWARD",
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.94f,
            victoryTint,
            scale * 0.92f,
            bounds.width * 0.9f,
            bounds.height * 0.18f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(VICTORY_BUTTON_GOLD)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            "+$coins COINS",
            bounds.left + bounds.width * 0.63f,
            bounds.bottom + bounds.height * 0.77f,
            victoryTint,
            scale * 1.24f,
            bounds.width * 0.7f,
            bounds.height * 0.2f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(Color.WHITE)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        drawText(
            status,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.6f,
            victoryTint,
            scale * 0.92f,
            bounds.width * 0.9f,
            bounds.height * 0.2f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
    }

    private fun drawVictoryTitlePlate(
        bounds: UiBounds,
        title: String,
        subtitle: String,
        alpha: Float,
        ribbonArtwork: Boolean
    ) {
        if (ribbonArtwork) {
            check(drawVictoryImage(VICTORY_RIBBON_PATH, bounds, alpha)) {
                "No loaded UI texture is mapped to '$VICTORY_RIBBON_PATH'."
            }
        } else {
            drawVictoryButtonFrame(bounds, VICTORY_RESULTS_FACE, alpha)
        }
        val centerX = bounds.left + bounds.width / 2f
        victoryTint.set(VICTORY_TITLE_OVERLINE)
        victoryTint.a = alpha
        drawText(
            subtitle,
            centerX,
            bounds.bottom + bounds.height * 0.72f,
            victoryTint,
            scale * 0.66f,
            bounds.width * 0.86f,
            bounds.height * 0.32f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(VICTORY_TITLE_SHADOW)
        victoryTint.a = alpha
        drawText(
            title,
            centerX,
            bounds.bottom + bounds.height * 0.43f - max(1f, bounds.height * 0.035f),
            victoryTint,
            scale * 1.5f,
            bounds.width * 0.9f,
            bounds.height * 0.54f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(VICTORY_TITLE_TEXT)
        victoryTint.a = alpha
        drawText(
            title,
            centerX,
            bounds.bottom + bounds.height * 0.43f,
            victoryTint,
            scale * 1.5f,
            bounds.width * 0.9f,
            bounds.height * 0.54f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
    }

    fun drawVictoryActionButton(
        bounds: UiBounds,
        label: String,
        iconPath: String,
        pressed: Boolean,
        alpha: Float = 1f,
        enabled: Boolean = true
    ) {
        val configured = configuredButtonBounds(bounds)
        val visual = scaledBounds(configured, if (pressed) 0.96f else 1f)
        drawVictoryButtonFrame(
            visual,
            when {
                !enabled -> VICTORY_ACTION_DISABLED
                pressed -> VICTORY_ACTION_PRESSED
                else -> VICTORY_ACTION_FACE
            },
            alpha,
            pressed
        )
        val iconSize = min(visual.height * 0.48f, visual.width * 0.18f)
        drawVictoryImage(
            iconPath,
            UiBounds(
                visual.left + visual.width * 0.13f,
                visual.bottom + (visual.height - iconSize) / 2f,
                iconSize,
                iconSize
            ),
            alpha = alpha * if (enabled) 1f else 0.62f,
            pressed = pressed,
            tint = if (enabled) VICTORY_BUTTON_GOLD else VICTORY_DISABLED_TEXT
        )
        victoryTint.set(if (enabled) Color.WHITE else VICTORY_DISABLED_TEXT)
        victoryTint.a = alpha.coerceIn(0f, 1f)
        val labelLeft = visual.left + visual.width * 0.35f
        val labelWidth = visual.width * 0.6f
        drawText(
            label,
            labelLeft + labelWidth / 2f,
            visual.bottom + visual.height * 0.5f,
            victoryTint,
            scale * 1.3f,
            labelWidth,
            visual.height * 0.72f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
    }

    private fun drawVictoryButtonFrame(
        bounds: UiBounds,
        face: Color,
        alpha: Float,
        pressed: Boolean = false
    ) {
        val visibleAlpha = alpha.coerceIn(0f, 1f)
        val radius = min(bounds.height * 0.2f, 12f) * (developerConfig?.borderRadiusScale ?: 1f)
        victoryTint.set(VICTORY_BLUE_SHADOW)
        victoryTint.a *= visibleAlpha
        fillRoundRect(
            UiBounds(
                bounds.left,
                bounds.bottom - if (pressed) 1f else max(1.5f, bounds.height * 0.035f),
                bounds.width,
                bounds.height
            ),
            radius,
            victoryTint
        )
        victoryTint.set(VICTORY_BUTTON_GOLD)
        victoryTint.a *= visibleAlpha
        fillRoundRect(bounds, radius, victoryTint)
        victoryTint.set(face)
        victoryTint.a *= visibleAlpha
        fillRoundRect(
            UiBounds(bounds.left + 2.5f, bounds.bottom + 2.5f, bounds.width - 5f, bounds.height - 5f),
            max(1f, radius - 2f),
            victoryTint
        )
    }

    fun drawVictoryMessage(bounds: UiBounds, headline: String, detail: String, alpha: Float) {
        val visibleAlpha = alpha.coerceIn(0f, 1f)
        val headlineBaseline = bounds.bottom + bounds.height * 0.68f
        val detailBaseline = bounds.bottom + bounds.height * 0.22f
        victoryTint.set(VICTORY_MESSAGE_GLOW)
        victoryTint.a *= visibleAlpha * 0.24f
        drawText(
            headline,
            bounds.left + bounds.width / 2f,
            headlineBaseline - 1.2f,
            victoryTint,
            scale * 1.3f,
            bounds.width * 0.94f,
            bounds.height * 0.5f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(VICTORY_BUTTON_GOLD)
        victoryTint.a = visibleAlpha
        drawText(
            headline,
            bounds.left + bounds.width / 2f,
            headlineBaseline,
            victoryTint,
            scale * 1.3f,
            bounds.width * 0.94f,
            bounds.height * 0.5f,
            bold = true,
            boldOffsetPixels = 1.6f
        )
        victoryTint.set(VICTORY_MESSAGE_GLOW)
        victoryTint.a *= visibleAlpha * 0.24f
        drawText(
            detail,
            bounds.left + bounds.width / 2f,
            detailBaseline - 1f,
            victoryTint,
            scale * 1.04f,
            bounds.width * 0.96f,
            bounds.height * 0.45f
        )
        victoryTint.set(Color.WHITE)
        victoryTint.a = visibleAlpha
        drawText(
            detail,
            bounds.left + bounds.width / 2f,
            detailBaseline,
            victoryTint,
            scale * 1.04f,
            bounds.width * 0.96f,
            bounds.height * 0.45f
        )
    }

    fun drawVictoryPrimaryButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean,
        pressed: Boolean,
        attention: Float,
        alpha: Float = 1f,
        compact: Boolean = false,
        labelScale: Float? = null,
        labelBaselineRatio: Float = 0.5f
    ) {
        val configured = configuredButtonBounds(bounds)
        val visual = scaledBounds(
            configured,
            (1f + attention * 0.018f) * if (pressed) 0.96f else 1f
        )
        val face = when {
            !enabled -> VICTORY_GREEN_DISABLED
            pressed -> VICTORY_GREEN_PRESSED
            else -> VICTORY_GREEN_FACE
        }
        if (enabled && !compact) {
            check(drawVictoryImageFitted(VICTORY_NEXT_BUTTON_PATH, visual, alpha, pressed)) {
                "No loaded UI texture is mapped to '$VICTORY_NEXT_BUTTON_PATH'."
            }
        } else {
            drawVictoryButtonFrame(visual, face, alpha, pressed)
        }
        val textColor = if (enabled) Color.WHITE else VICTORY_DISABLED_TEXT
        victoryTint.set(textColor)
        victoryTint.a *= alpha.coerceIn(0f, 1f)
        val labelLeft: Float
        val labelWidth: Float
        if (enabled) {
            val iconSize = visual.height * if (compact) 0.34f else 0.5f
            drawVictoryImage(
                VICTORY_PLAY_ICON_PATH,
                UiBounds(
                    visual.left + visual.width * 0.13f,
                    visual.bottom + (visual.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                ),
                alpha = alpha,
                pressed = pressed,
                tint = VICTORY_BUTTON_GOLD
            )
            labelLeft = visual.left + visual.width * if (compact) 0.25f else 0.29f
            labelWidth = visual.width * if (compact) 0.7f else 0.68f
        } else {
            labelLeft = visual.left + visual.width * 0.05f
            labelWidth = visual.width * 0.9f
        }
        drawText(
            label,
            labelLeft + labelWidth / 2f,
            visual.bottom + visual.height * labelBaselineRatio,
            victoryTint,
            scale * (labelScale ?: if (compact) 1.02f else 1.3f),
            labelWidth,
            visual.height * if (compact) 0.5f else 0.72f,
            bold = true,
            boldOffsetPixels = 1.2f
        )
    }

    fun drawLoadingIndicator(centerX: Float, centerY: Float, radius: Float, elapsed: Float) {
        val segments = 12
        val phase = (elapsed.coerceAtLeast(0f) * LOADING_ROTATIONS_PER_SECOND) % 1f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(segments) { index ->
            val angle = (phase - index.toFloat() / segments) * Math.PI * 2.0
            val trail = (1f - index.toFloat() / segments).coerceIn(0.18f, 1f)
            transitionShade.set(GOLD).a = trail
            shapes.color = transitionShade
            shapes.circle(
                centerX + cos(angle).toFloat() * radius,
                centerY + sin(angle).toFloat() * radius,
                radius * 0.13f,
                12
            )
        }
        shapes.end()
    }

    private fun drawTutorialBackdrop() {
        check(drawCoverSpriteIfLoaded(TUTORIAL_BACKGROUND_PATH)) {
            "No loaded UI texture is mapped to '$TUTORIAL_BACKGROUND_PATH'."
        }
    }

    private fun drawTutorialArrow(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        thickness: Float,
        animationTime: Float
    ) {
        val texture = textures[TUTORIAL_ARROW_PATH]
            ?: error("No loaded UI texture is mapped to '$TUTORIAL_ARROW_PATH'.")
        val pulse = 0.96f + 0.08f * (0.5f + 0.5f * sin(animationTime * 3f))
        val dx = endX - startX
        val dy = endY - startY
        val length = sqrt(dx * dx + dy * dy) * pulse
        val height = max(thickness * 1.8f, length * texture.height / texture.width)
        val rotation = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val centerX = (startX + endX) / 2f
        val centerY = (startY + endY) / 2f
        batch.begin()
        batch.color = Color(1f, 1f, 1f, 0.86f + 0.14f * pulse)
        batch.draw(
            TextureRegion(texture),
            centerX - length / 2f,
            centerY - height / 2f,
            length / 2f,
            height / 2f,
            length,
            height,
            1f,
            1f,
            rotation
        )
        batch.color = Color.WHITE
        endBatch()
    }

    private fun drawTutorialHand(centerX: Float, tipY: Float, cellHeight: Float) {
        val texture = textures[TUTORIAL_HAND_PATH]
            ?: error("No loaded UI texture is mapped to '$TUTORIAL_HAND_PATH'.")
        val handWidth = cellHeight * 0.72f
        val handHeight = handWidth * texture.height / texture.width
        drawSpriteFit(
            TUTORIAL_HAND_PATH,
            UiBounds(centerX - handWidth / 2f, tipY - handHeight * 0.9f, handWidth, handHeight)
        )
    }

    private fun drawTutorialCar(path: String, bounds: UiBounds, rotation: Float) {
        val texture = carTextures[path] ?: error("No loaded car texture is mapped to '$path'.")
        val rotated = rotation % 180f != 0f
        val visualWidth = if (rotated) texture.height.toFloat() else texture.width.toFloat()
        val visualHeight = if (rotated) texture.width.toFloat() else texture.height.toFloat()
        val spriteScale = min(bounds.width / visualWidth, bounds.height / visualHeight)
        val spriteWidth = texture.width * spriteScale
        val spriteHeight = texture.height * spriteScale
        val left = bounds.left + (bounds.width - spriteWidth) / 2f
        val bottom = bounds.bottom + (bounds.height - spriteHeight) / 2f
        batch.begin()
        batch.draw(
            texture,
            left,
            bottom,
            spriteWidth / 2f,
            spriteHeight / 2f,
            spriteWidth,
            spriteHeight,
            1f,
            1f,
            rotation,
            0,
            0,
            texture.width,
            texture.height,
            false,
            false
        )
        endBatch()
    }

    fun drawLoadingBar(bounds: UiBounds, elapsed: Float) {
        fillRoundRect(bounds, bounds.height / 2f, BUTTON_BORDER)
        val inset = max(1f, bounds.height * 0.16f)
        val track = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(track, track.height / 2f, BUTTON_SHADOW)
        val segmentWidth = track.width * 0.34f
        val travel = (track.width - segmentWidth).coerceAtLeast(0f)
        val phase = (elapsed.coerceAtLeast(0f) * 0.7f) % 2f
        val position = if (phase <= 1f) phase else 2f - phase
        fillRoundRect(
            UiBounds(track.left + travel * position, track.bottom, segmentWidth, track.height),
            track.height / 2f,
            GREEN_FACE
        )
    }

    fun drawTutorialPanel(bounds: UiBounds) {
        batch.begin()
        tutorialPanelPatch.draw(batch, bounds.left, bounds.bottom, bounds.width, bounds.height)
        endBatch()
    }

    fun drawTutorialHeader(bounds: UiBounds) {
        val badgeWidth = min(min(bounds.width * 0.74f, 360f), bounds.height * 315f / 124f)
        val badgeHeight = badgeWidth * 124f / 315f
        val badge = UiBounds(
            bounds.left + (bounds.width - badgeWidth) / 2f,
            bounds.bottom + (bounds.height - badgeHeight) / 2f,
            badgeWidth,
            badgeHeight
        )
        val checkerHeight = badgeHeight * 0.27f
        val leftCheckerWidth = checkerHeight * 77f / 43f
        val rightCheckerWidth = checkerHeight * 80f / 44f
        drawFittedSpriteExact(
            TUTORIAL_CHECKER_LEFT_PATH,
            UiBounds(
                badge.left - leftCheckerWidth * 0.84f,
                badge.bottom + (badgeHeight - checkerHeight) / 2f,
                leftCheckerWidth,
                checkerHeight
            )
        )
        drawFittedSpriteExact(
            TUTORIAL_CHECKER_RIGHT_PATH,
            UiBounds(
                badge.right - rightCheckerWidth * 0.16f,
                badge.bottom + (badgeHeight - checkerHeight) / 2f,
                rightCheckerWidth,
                checkerHeight
            )
        )
        drawFittedSpriteExact(TUTORIAL_TITLE_BADGE_PATH, badge)
    }

    fun drawTutorialBackButton(bounds: UiBounds, pressed: Boolean) {
        drawFittedSpriteExact(TUTORIAL_PREVIOUS_BUTTON_PATH, bounds, pressed)
    }

    fun drawTutorialInstruction(bounds: UiBounds, text: String) {
        val radius = min(bounds.height * 0.26f, 14f)
        fillRoundRect(
            UiBounds(bounds.left - 2f, bounds.bottom - 2f, bounds.width + 4f, bounds.height + 4f),
            radius + 2f,
            TUTORIAL_TIP_GLOW
        )
        fillRoundRect(bounds, radius, TUTORIAL_TIP_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            TUTORIAL_TIP_FACE
        )
        val highlights = listOf(
            "green car" to TUTORIAL_TEXT_GREEN,
            "exit" to TUTORIAL_TEXT_YELLOW,
            "Undo" to TUTORIAL_TEXT_GREEN,
            "Hint" to TUTORIAL_TEXT_YELLOW
        )
        fun styledRuns(line: String): List<Pair<String, Color>> {
            val runs = mutableListOf<Pair<String, Color>>()
            var cursor = 0
            while (cursor < line.length) {
                val next = highlights.mapNotNull { (phrase, color) ->
                    val start = line.indexOf(phrase, cursor, ignoreCase = true)
                    if (start >= 0) Triple(start, phrase, color) else null
                }.minByOrNull { it.first }
                if (next == null) {
                    runs += line.substring(cursor) to Color.WHITE
                    break
                }
                if (next.first > cursor) {
                    runs += line.substring(cursor, next.first) to Color.WHITE
                }
                val end = next.first + next.second.length
                runs += line.substring(next.first, end) to next.third
                cursor = end
            }
            return runs
        }

        val lines = text.split('\n').map(::styledRuns)
        val oldScaleX = font.data.scaleX
        val oldScaleY = font.data.scaleY
        val config = developerConfig
        val effectiveScale = scale * TUTORIAL_INSTRUCTION_FONT_SCALE *
            uiSettings.settings.uiScale * (config?.fontScale ?: 1f)
        font.data.setScale(GameFont.atlasScale(effectiveScale))
        glyphs.setText(font, text)
        val maxWidth = bounds.width * 0.9f
        val maxHeight = bounds.height * 0.7f
        val fit = min(
            min(1f, maxWidth / glyphs.width),
            min(1f, maxHeight / glyphs.height)
        )
        font.data.setScale(GameFont.atlasScale(effectiveScale * fit))
        val styleScale = TUTORIAL_INSTRUCTION_FONT_SCALE / 0.75f
        val boldOffset = viewport.unitsPerPixel * 0.55f * styleScale
        val shadowOffset = viewport.unitsPerPixel * 1.5f * styleScale
        val lineMetrics = lines.map { line ->
            val runWidths = line.map { (part, _) ->
                glyphs.setText(font, part)
                glyphs.width
            }
            runWidths to runWidths.sum()
        }
        val lineHeight = font.data.lineHeight
        val baselineOffset = (font.data.capHeight + font.data.descent) / 2f
        val baselineY = bounds.bottom + bounds.height / 2f +
            lineHeight * lines.lastIndex / 2f - baselineOffset + bounds.height * 0.14f
        font.data.setScale(oldScaleX, oldScaleY)
        val fittedTextScale = scale * TUTORIAL_INSTRUCTION_FONT_SCALE * fit
        lines.forEachIndexed { lineIndex, line ->
            val (runWidths, lineWidth) = lineMetrics[lineIndex]
            val textX = bounds.left + (bounds.width - lineWidth) / 2f
            var x = GameFont.snapToPixel(textX, viewport.unitsPerPixel)
            val lineY = baselineY - lineIndex * lineHeight
            line.forEachIndexed { runIndex, (part, color) ->
                val runWidth = runWidths[runIndex]
                val centerX = x + runWidth / 2f
                drawText(
                    part,
                    centerX + shadowOffset,
                    lineY - shadowOffset,
                    TUTORIAL_TIP_FACE,
                    fittedTextScale,
                    runWidth,
                    maxHeight,
                    TUTORIAL_TEXT_ITALIC_SHEAR
                )
                drawText(
                    part,
                    centerX - boldOffset,
                    lineY,
                    color,
                    fittedTextScale,
                    runWidth,
                    maxHeight,
                    TUTORIAL_TEXT_ITALIC_SHEAR
                )
                drawText(
                    part,
                    centerX,
                    lineY,
                    color,
                    fittedTextScale,
                    runWidth,
                    maxHeight,
                    TUTORIAL_TEXT_ITALIC_SHEAR
                )
                drawText(
                    part,
                    centerX + boldOffset,
                    lineY,
                    color,
                    fittedTextScale,
                    runWidth,
                    maxHeight,
                    TUTORIAL_TEXT_ITALIC_SHEAR
                )
                x += runWidth
            }
        }
        font.color = Color.WHITE
    }

    fun drawTutorialControlButton(
        bounds: UiBounds,
        label: String,
        iconPath: String,
        pressed: Boolean = false
    ) {
        drawHomeButton(bounds, "", UiHomeButtonStyle.BLUE, pressed = pressed)
        val button = homeImageButtonBounds(bounds, pressed)
        val iconSize = min(button.height * 0.52f, button.width * 0.22f)
        val icon = UiBounds(
            button.left + button.width * 0.12f,
            button.bottom + (button.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
        drawFittedSprite(iconPath, icon)
        val labelCenterX = button.left + button.width * 0.61f
        val baselineY = button.bottom + button.height * 0.46f
        drawText(
            label,
            labelCenterX,
            baselineY - 1f,
            TUTORIAL_TIP_FACE,
            scale * 0.78f,
            button.width * 0.67f,
            button.height * 0.55f
        )
        drawText(
            label,
            labelCenterX,
            baselineY,
            Color.WHITE,
            scale * 0.78f,
            button.width * 0.67f,
            button.height * 0.55f
        )
    }

    fun drawTutorialCompletionTip(bounds: UiBounds) {
        drawFittedSpriteExact(TUTORIAL_COMPLETION_TIP_PATH, bounds)
    }

    fun drawTutorialStartButton(bounds: UiBounds, pressed: Boolean) {
        val button = configuredButtonBounds(bounds)
        val visualBounds = if (pressed) {
            UiBounds(button.left, button.bottom - 1.5f, button.width, button.height)
        } else {
            button
        }
        drawFittedSpriteExact(TUTORIAL_START_BUTTON_PATH, visualBounds, pressed)
    }

    fun drawTutorialNavigationButton(
        bounds: UiBounds,
        forward: Boolean,
        enabled: Boolean,
        pressed: Boolean
    ) {
        val button = configuredButtonBounds(bounds)
        val path = if (forward) TUTORIAL_NEXT_BUTTON_PATH else TUTORIAL_PREVIOUS_BUTTON_PATH
        val tint = if (enabled) Color.WHITE else TUTORIAL_NAV_DISABLED
        drawTintedSprite(path, button, if (pressed && enabled) PRESSED_ICON_TINT else tint)
    }

    fun drawTutorialIllustration(bounds: UiBounds, page: Int, animationTime: Float = 0f) {
        require(page in 0..2)
        if (page == 0) {
            drawFittedSpriteExact(TUTORIAL_BOARD_REFERENCE_PATH, bounds)
            return
        }
        val columns = 6
        val rows = 4
        val cell = min(bounds.width / columns, bounds.height / rows)
        val boardWidth = cell * columns
        val boardHeight = cell * rows
        val board = UiBounds(
            bounds.left + (bounds.width - boardWidth) / 2f,
            bounds.bottom + (bounds.height - boardHeight) / 2f,
            boardWidth,
            boardHeight
        )
        val radius = min(cell * 0.18f, 18f)
        fillRoundRect(
            UiBounds(board.left - 4f, board.bottom - 4f, board.width + 8f, board.height + 8f),
            radius + 4f,
            TUTORIAL_BOARD_GLOW
        )
        fillRoundRect(UiBounds(board.left, board.bottom - 3f, board.width, board.height), radius, BUTTON_SHADOW)
        fillRoundRect(board, radius, TUTORIAL_BOARD_BORDER)
        val surface = UiBounds(board.left + 4f, board.bottom + 4f, board.width - 8f, board.height - 8f)
        fillRoundRect(surface, radius * 0.8f, TUTORIAL_BOARD_SURFACE)
        val cellWidth = surface.width / columns
        val cellHeight = surface.height / rows
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = TUTORIAL_BOARD_GRID
        for (column in 1 until columns) {
            val x = surface.left + cellWidth * column
            shapes.line(x, surface.bottom, x, surface.top)
        }
        for (row in 1 until rows) {
            val y = surface.bottom + cellHeight * row
            shapes.line(surface.left, y, surface.right, y)
        }
        shapes.end()

        fun drawCar(column: Int, row: Int, length: Int, horizontal: Boolean, path: String) {
            val carBounds = if (horizontal) {
                UiBounds(
                    surface.left + cellWidth * (column + 0.06f),
                    surface.bottom + cellHeight * (row + 0.09f),
                    cellWidth * (length - 0.12f),
                    cellHeight * 0.82f
                )
            } else {
                UiBounds(
                    surface.left + cellWidth * (column + 0.09f),
                    surface.bottom + cellHeight * (row + 0.06f),
                    cellWidth * 0.82f,
                    cellHeight * (length - 0.12f)
                )
            }
            drawTutorialCar(path, carBounds, if (horizontal) 90f else 0f)
        }

        drawCar(2, 1, 2, true, TUTORIAL_TARGET_CAR_PATH)
        if (page == 2) {
            drawCar(0, 0, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(5, 2, 2, false, TUTORIAL_HORIZONTAL_CAR_PATH)
            drawCar(3, 0, 2, true, TUTORIAL_HORIZONTAL_CAR_PATH)
        } else {
            drawCar(0, 0, 2, true, TUTORIAL_HORIZONTAL_CAR_PATH)
            drawCar(4, 0, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(5, 1, 2, false, TUTORIAL_VERTICAL_CAR_PATH)
            drawCar(2, 3, 2, true, TUTORIAL_ALT_CAR_PATH)
        }

        val targetCenterX = surface.left + cellWidth * 3f
        val targetCenterY = surface.bottom + cellHeight * 1.5f
        if (page == 0) {
            drawTutorialArrow(
                targetCenterX + cellWidth * 0.45f,
                targetCenterY + cellHeight * 0.35f,
                targetCenterX + cellWidth * 1.55f,
                targetCenterY + cellHeight * 0.35f,
                cellHeight * 0.12f,
                animationTime
            )
            val handOffsetX = sin(animationTime * 1.8f) * cellWidth * 0.09f
            val handOffsetY = sin(animationTime * 3.2f) * cellHeight * 0.09f
            drawTutorialHand(
                targetCenterX + handOffsetX,
                surface.bottom + cellHeight * 1.03f + handOffsetY,
                cellHeight
            )
        } else if (page == 1) {
            drawTutorialArrow(
                surface.left + cellWidth * 1.2f,
                surface.bottom + cellHeight * 0.42f,
                surface.left + cellWidth * 0.25f,
                surface.bottom + cellHeight * 0.42f,
                cellHeight * 0.12f,
                animationTime
            )
            drawTutorialArrow(
                surface.left + cellWidth * 5.55f,
                surface.bottom + cellHeight * 0.25f,
                surface.left + cellWidth * 5.55f,
                surface.bottom + cellHeight * 1.18f,
                cellHeight * 0.12f,
                animationTime + 0.8f
            )
        } else {
            drawTutorialArrow(
                targetCenterX + cellWidth * 0.45f,
                targetCenterY,
                surface.right - cellWidth * 0.08f,
                targetCenterY,
                cellHeight * 0.16f,
                animationTime
            )
        }
    }

    fun drawTutorialProgressDots(centerX: Float, centerY: Float, count: Int, activeIndex: Int) {
        require(count > 0 && activeIndex in 0 until count)
        val diameter = min(24f, max(16f, viewport.worldHeight * 0.03f))
        val spacing = diameter * 1.45f
        val startX = centerX - spacing * (count - 1) / 2f
        repeat(count) { index ->
            val path = if (index == activeIndex) TUTORIAL_DOT_ACTIVE_PATH else TUTORIAL_DOT_INACTIVE_PATH
            drawFittedSpriteExact(
                path,
                UiBounds(startX + index * spacing - diameter / 2f, centerY - diameter / 2f, diameter, diameter)
            )
        }
    }

    private fun drawRibbon(bounds: UiBounds, title: String, border: Color, face: Color, tail: Color) {
        val tailWidth = bounds.width * 0.1f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = tail
        shapes.triangle(
            bounds.left + tailWidth,
            bounds.bottom + bounds.height * 0.75f,
            bounds.left - tailWidth * 0.55f,
            bounds.bottom + bounds.height * 0.46f,
            bounds.left + tailWidth,
            bounds.bottom + bounds.height * 0.12f
        )
        shapes.triangle(
            bounds.right - tailWidth,
            bounds.bottom + bounds.height * 0.75f,
            bounds.right + tailWidth * 0.55f,
            bounds.bottom + bounds.height * 0.46f,
            bounds.right - tailWidth,
            bounds.bottom + bounds.height * 0.12f
        )
        shapes.end()
        val radius = min(bounds.height * 0.28f, 20f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 4f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, border)
        fillRoundRect(
            UiBounds(bounds.left + 3f, bounds.bottom + 3f, bounds.width - 6f, bounds.height - 6f),
            max(1f, radius - 3f),
            face
        )
        drawText(
            title,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.63f,
            Color.WHITE,
            scale * 1.02f,
            bounds.width * 0.78f
        )
    }

    fun drawParkingPreview(bounds: UiBounds, carPath: String) {
        val radius = min(bounds.height * 0.12f, bounds.width * 0.12f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        val lot = UiBounds(
            bounds.left + 2f,
            bounds.bottom + 2f,
            bounds.width - 4f,
            bounds.height - 4f
        )
        fillRoundRect(lot, max(1f, radius - 2f), CITY_ROAD)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CITY_GROUND
        shapes.rect(lot.left, lot.bottom, lot.width * 0.13f, lot.height)
        shapes.rect(lot.right - lot.width * 0.13f, lot.bottom, lot.width * 0.13f, lot.height)
        shapes.color = LANE_MARKING
        shapes.rect(lot.left + lot.width * 0.13f, lot.bottom + lot.height * 0.13f, lot.width * 0.74f, max(1.5f, lot.height * 0.018f))
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color(1f, 0.96f, 0.79f, 1f)
        val bayTop = lot.top - lot.height * 0.12f
        val bayBottom = lot.bottom + lot.height * 0.16f
        listOf(0.31f, 0.69f).forEach { fraction ->
            val x = lot.left + lot.width * fraction
            shapes.line(x, bayBottom, x, bayTop)
        }
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_RED
        shapes.triangle(
            lot.left + lot.width * 0.15f,
            lot.bottom + lot.height * 0.67f,
            lot.left + lot.width * 0.22f,
            lot.bottom + lot.height * 0.67f,
            lot.left + lot.width * 0.185f,
            lot.bottom + lot.height * 0.83f
        )
        shapes.triangle(
            lot.right - lot.width * 0.22f,
            lot.bottom + lot.height * 0.67f,
            lot.right - lot.width * 0.15f,
            lot.bottom + lot.height * 0.67f,
            lot.right - lot.width * 0.185f,
            lot.bottom + lot.height * 0.83f
        )
        shapes.end()

        drawCarSprite(carPath, UiBounds(
            lot.left + lot.width * 0.39f,
            lot.bottom + lot.height * 0.12f,
            lot.width * 0.22f,
            lot.height * 0.76f
        ))
    }

    fun drawLoadingIllustration(bounds: UiBounds, carPath: String) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - bounds.height * 0.04f, bounds.width, bounds.height),
            bounds.height * 0.12f,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, bounds.height * 0.12f, HEDGE_DARK)
        val hedgeHeight = bounds.height * 0.12f
        batch.begin()
        drawEnvironment(
            "city/infrastructure/hedges/hedge-roadside.png",
            UiBounds(bounds.left + bounds.width * 0.08f, bounds.bottom + bounds.height * 0.82f,
                bounds.width * 0.84f, hedgeHeight)
        )
        drawEnvironment(
            "city/infrastructure/hedges/hedge-roadside.png",
            UiBounds(bounds.left + bounds.width * 0.08f, bounds.bottom + bounds.height * 0.06f,
                bounds.width * 0.84f, hedgeHeight)
        )
        endBatch()
        fillRoundRect(
            UiBounds(
                bounds.left + bounds.width * 0.09f,
                bounds.bottom + bounds.height * 0.13f,
                bounds.width * 0.82f,
                bounds.height * 0.72f
            ),
            bounds.height * 0.06f,
            PARKING_BORDER
        )
        val lot = UiBounds(
            bounds.left + bounds.width * 0.105f,
            bounds.bottom + bounds.height * 0.15f,
            bounds.width * 0.79f,
            bounds.height * 0.68f
        )
        fillRoundRect(lot, bounds.height * 0.05f, PARKING_ASPHALT)

        val bayLeft = lot.left + lot.width * 0.2f
        val bayRight = lot.right - lot.width * 0.2f
        val bayBottom = lot.bottom + lot.height * 0.12f
        val bayTop = lot.top - lot.height * 0.12f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.93f, 0.97f, 1f, 0.92f)
        shapes.rect(bayLeft, bayBottom, max(1.5f, lot.width * 0.012f), bayTop - bayBottom)
        shapes.rect(bayRight - max(1.5f, lot.width * 0.012f), bayBottom,
            max(1.5f, lot.width * 0.012f), bayTop - bayBottom)
        shapes.rect(bayLeft, bayTop - max(1.5f, lot.width * 0.012f),
            bayRight - bayLeft, max(1.5f, lot.width * 0.012f))
        shapes.end()

        val carHeight = min(lot.height * 0.62f, lot.width * 0.58f)
        val carWidth = carHeight * carAspectRatio(carPath)
        val carCenterX = lot.left + lot.width * 0.48f
        val carCenterY = lot.bottom + lot.height * 0.48f
        val car = carTextures[carPath]
        if (car != null) {
            val rotation = 34f
            batch.begin()
            batch.draw(
                car,
                carCenterX - carWidth / 2f,
                carCenterY - carHeight / 2f,
                carWidth / 2f,
                carHeight / 2f,
                carWidth,
                carHeight,
                1f,
                1f,
                rotation,
                0,
                0,
                car.width,
                car.height,
                false,
                false
            )
            endBatch()
        } else {
            drawLoadingCarFallback(carCenterX, carCenterY, carWidth, carHeight, 34f)
        }

        drawTrafficCone(lot.left + lot.width * 0.13f, lot.bottom + lot.height * 0.68f, lot.height * 0.2f)
        drawTrafficCone(lot.right - lot.width * 0.13f, lot.bottom + lot.height * 0.68f, lot.height * 0.2f)
        drawParkingSign(
            bounds.left + bounds.width * 0.77f,
            bounds.bottom + bounds.height * 0.48f,
            min(bounds.width * 0.13f, bounds.height * 0.24f)
        )
    }

    fun drawProgressBar(bounds: UiBounds, progress: Float) {
        val radius = bounds.height / 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, PROGRESS_BORDER)
        val inset = max(2f, bounds.height * 0.16f)
        val track = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(track, track.height / 2f, PROGRESS_TRACK)
        val fillWidth = track.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, track.bottom, fillWidth, track.height),
                track.height / 2f,
                GREEN_FACE
            )
            fillRoundRect(
                UiBounds(
                    track.left + track.height * 0.2f,
                    track.bottom + track.height * 0.55f,
                    (fillWidth - track.height * 0.4f).coerceAtLeast(0f),
                    track.height * 0.16f
                ),
                track.height * 0.08f,
                GREEN_HIGHLIGHT
            )
        }
    }

    fun drawLiveEventProgressBar(bounds: UiBounds, progress: Float, accent: Color) {
        val radius = bounds.height / 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, PROGRESS_BORDER)
        val inset = max(2f, bounds.height * 0.16f)
        val track = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(track, track.height / 2f, PROGRESS_TRACK)
        val fillWidth = track.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, track.bottom, fillWidth, track.height),
                track.height / 2f,
                accent
            )
        }
    }

    fun drawLiveEventTabIndicator(bounds: UiBounds, accent: Color) {
        fillRoundRect(bounds, bounds.height / 2f, accent)
    }

    fun drawStartupProgressBar(bounds: UiBounds, progress: Float) {
        val radius = bounds.height / 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - bounds.height * 0.12f, bounds.width, bounds.height),
            radius,
            STARTUP_BAR_SHADOW
        )
        fillRoundRect(bounds, radius, STARTUP_BAR_SHADOW)
        val insetX = max(3f, bounds.width * 0.05f)
        val insetY = max(3f, bounds.height * 0.23f)
        val track = UiBounds(
            bounds.left + insetX,
            bounds.bottom + insetY,
            bounds.width - insetX * 2f,
            bounds.height - insetY * 2f
        )
        fillRoundRect(track, track.height / 2f, STARTUP_BAR_TRACK)
        if (textures.containsKey(STARTUP_PROGRESS_FRAME_PATH)) {
            drawFittedSpriteExact(STARTUP_PROGRESS_FRAME_PATH, bounds)
        }
        val fillWidth = track.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            val fillTexture = textures[STARTUP_PROGRESS_FILL_PATH]
            if (fillTexture != null) {
                val sourceWidth = (fillTexture.width * progress.coerceIn(0f, 1f))
                    .roundToInt()
                    .coerceIn(1, fillTexture.width)
                batch.begin()
                batch.draw(
                    fillTexture,
                    track.left,
                    track.bottom,
                    fillWidth,
                    track.height,
                    0,
                    0,
                    sourceWidth,
                    fillTexture.height,
                    false,
                    false
                )
                endBatch()
            } else {
                fillRoundRect(
                    UiBounds(track.left, track.bottom, fillWidth, track.height),
                    track.height / 2f,
                    STARTUP_BAR_FILL
                )
            }
        }
    }

    fun drawStartupGears(centerX: Float, centerY: Float, size: Float, elapsed: Float) {
        val left = textures[STARTUP_GEAR_LEFT_PATH]
        val center = textures[STARTUP_GEAR_CENTER_PATH]
        val right = textures[STARTUP_GEAR_RIGHT_PATH]
        if (left != null && center != null && right != null) {
            val leftWidth = size * 0.58f
            val centerWidth = size * 0.84f
            val rightWidth = size * 0.55f
            batch.begin()
            drawStartupGearSprite(STARTUP_GEAR_LEFT_PATH, left, centerX - size * 0.62f, centerY - size * 0.12f, leftWidth, elapsed * 42f)
            drawStartupGearSprite(STARTUP_GEAR_CENTER_PATH, center, centerX, centerY + size * 0.04f, centerWidth, -elapsed * 32f)
            drawStartupGearSprite(STARTUP_GEAR_RIGHT_PATH, right, centerX + size * 0.62f, centerY - size * 0.12f, rightWidth, elapsed * 48f)
            endBatch()
            return
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        drawStartupGear(centerX - size * 0.55f, centerY - size * 0.18f, size * 0.34f, elapsed * 1.2f)
        drawStartupGear(centerX, centerY + size * 0.08f, size * 0.46f, -elapsed * 0.85f)
        drawStartupGear(centerX + size * 0.55f, centerY - size * 0.18f, size * 0.31f, elapsed * 1.35f)
        shapes.end()
    }

    fun drawStartupStageConnector(
        leftX: Float,
        rightX: Float,
        centerY: Float,
        progress: Float,
        elapsed: Float
    ) {
        val width = (rightX - leftX).coerceAtLeast(0f)
        if (width <= 0f) return
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        startupTint.set(STARTUP_CYAN)
        startupTint.a = 0.22f + (kotlin.math.sin(elapsed * 2.8f) * 0.05f)
        shapes.color = startupTint
        shapes.rect(leftX, centerY - 2f, width, 4f)
        shapes.color = STARTUP_CYAN
        shapes.rect(leftX, centerY - 0.8f, width * progress.coerceIn(0f, 1f), 1.6f)
        shapes.end()
    }

    fun drawStartupStatusIndicator(
        centerX: Float,
        centerY: Float,
        radius: Float,
        active: Boolean,
        complete: Boolean,
        elapsed: Float
    ) {
        val tint = when {
            complete -> STARTUP_GREEN
            active -> STARTUP_CYAN
            else -> STARTUP_PENDING
        }
        val pulse = if (active) 1f + kotlin.math.sin(elapsed * 3.2f) * 0.045f else 1f
        startupTint.set(tint)
        startupTint.a = if (active) 0.7f + kotlin.math.sin(elapsed * 3.2f) * 0.15f else 1f
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = startupTint
        shapes.circle(centerX, centerY, radius * pulse, 32)
        shapes.end()

        if (complete) {
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = STARTUP_GREEN
            shapes.circle(centerX, centerY, radius * 0.72f, 24)
            shapes.end()
            shapes.begin(ShapeRenderer.ShapeType.Line)
            shapes.color = Color.WHITE
            shapes.line(centerX - radius * 0.34f, centerY, centerX - radius * 0.08f, centerY - radius * 0.25f)
            shapes.line(centerX - radius * 0.08f, centerY - radius * 0.25f, centerX + radius * 0.38f, centerY + radius * 0.34f)
            shapes.end()
        }
    }

    private fun drawStartupGearSprite(
        path: String,
        texture: Texture,
        centerX: Float,
        centerY: Float,
        width: Float,
        rotation: Float
    ) {
        val height = width * texture.height / texture.width
        val region = startupGearRegions.getOrPut(path) { TextureRegion(texture) }
        batch.draw(
            region,
            centerX - width / 2f,
            centerY - height / 2f,
            width / 2f,
            height / 2f,
            width,
            height,
            1f,
            1f,
            rotation
        )
    }

    private fun drawStartupGear(centerX: Float, centerY: Float, radius: Float, rotation: Float) {
        val toothRadius = radius * 0.82f
        val toothSize = radius * 0.4f
        shapes.color = STARTUP_GEAR
        repeat(8) { index ->
            val angle = rotation + index * Math.PI.toFloat() / 4f
            val x = centerX + kotlin.math.cos(angle) * toothRadius - toothSize / 2f
            val y = centerY + kotlin.math.sin(angle) * toothRadius - toothSize / 2f
            shapes.rect(x, y, toothSize, toothSize)
        }
        shapes.circle(centerX, centerY, radius * 0.76f, 24)
        shapes.color = STARTUP_GEAR_HOLE
        shapes.circle(centerX, centerY, radius * 0.34f, 20)
    }

    fun drawCelebrationStars(count: Int, centerX: Float, centerY: Float, size: Float, maxWidth: Float, elapsed: Float) {
        val pulse = 1f + sin(elapsed * 3.2f) * 0.055f
        drawStars(count, centerX, centerY, size * pulse, maxWidth)
    }

    fun drawVictoryConfetti(elapsed: Float) {
        val width = viewport.worldWidth
        val height = viewport.worldHeight
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(VICTORY_CONFETTI_COUNT) { index ->
            val phase = (elapsed * 0.22f + index * 0.173f) % 1f
            val x = width * ((index * 0.618f) % 1f) +
                sin(elapsed * 1.7f + index) * width * 0.018f
            val y = height * (1f - phase)
            val pieceWidth = width * 0.014f
            val pieceHeight = height * 0.014f
            shapes.color = VICTORY_CONFETTI_COLORS[index % VICTORY_CONFETTI_COLORS.size]
            if (index % 2 == 0) {
                shapes.rect(x, y, pieceWidth, pieceHeight)
            } else {
                shapes.triangle(x, y, x + pieceWidth, y, x + pieceWidth * 0.5f, y + pieceHeight)
            }
        }
        shapes.end()
    }

    fun drawSplashCar(bounds: UiBounds, bodyColor: Color = FRONT_CAR_RED) {
        val shadow = UiBounds(
            bounds.left + bounds.width * 0.08f,
            bounds.bottom - bounds.height * 0.015f,
            bounds.width * 0.84f,
            bounds.height * 0.16f
        )
        fillRoundRect(shadow, shadow.height * 0.5f, PROMO_SHADOW)

        val wheelWidth = bounds.width * 0.14f
        val wheelHeight = bounds.height * 0.42f
        val wheelY = bounds.bottom + bounds.height * 0.2f
        fillRoundRect(
            UiBounds(bounds.left + bounds.width * 0.02f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )
        fillRoundRect(
            UiBounds(bounds.right - bounds.width * 0.16f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )

        val body = UiBounds(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.04f,
            bounds.width * 0.86f,
            bounds.height * 0.88f
        )
        fillRoundRect(body, bounds.height * 0.28f, FRONT_CAR_OUTLINE)
        fillRoundRect(
            UiBounds(
                body.left + bounds.width * 0.012f,
                body.bottom + bounds.height * 0.018f,
                body.width - bounds.width * 0.024f,
                body.height - bounds.height * 0.04f
            ),
            bounds.height * 0.25f,
            bodyColor
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.12f,
                body.bottom + body.height * 0.22f,
                body.width * 0.76f,
                body.height * 0.4f
            ),
            bounds.height * 0.1f,
            bodyColor.cpy().lerp(Color.WHITE, 0.15f)
        )

        val windshieldLeft = body.left + body.width * 0.26f
        val windshieldRight = body.right - body.width * 0.26f
        val windshieldBottom = body.bottom + body.height * 0.64f
        val windshieldTop = body.bottom + body.height * 0.88f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = FRONT_CAR_GLASS
        shapes.triangle(
            windshieldLeft,
            windshieldBottom,
            windshieldRight,
            windshieldBottom,
            body.left + body.width * 0.62f,
            windshieldTop
        )
        shapes.triangle(
            windshieldLeft,
            windshieldBottom,
            body.left + body.width * 0.62f,
            windshieldTop,
            body.left + body.width * 0.38f,
            windshieldTop
        )
        shapes.color = FRONT_CAR_GLASS_HIGHLIGHT
        shapes.triangle(
            body.left + body.width * 0.31f,
            windshieldBottom + body.height * 0.025f,
            body.left + body.width * 0.37f,
            windshieldBottom + body.height * 0.025f,
            body.left + body.width * 0.45f,
            windshieldTop - body.height * 0.025f
        )
        shapes.end()

        val lampWidth = body.width * 0.17f
        val lampHeight = body.height * 0.105f
        val lampY = body.bottom + body.height * 0.34f
        fillRoundRect(
            UiBounds(body.left + body.width * 0.08f, lampY, lampWidth, lampHeight),
            lampHeight * 0.45f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(body.right - body.width * 0.25f, lampY, lampWidth, lampHeight),
            lampHeight * 0.45f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.34f,
                body.bottom + body.height * 0.12f,
                body.width * 0.32f,
                body.height * 0.115f
            ),
            body.height * 0.035f,
            FRONT_CAR_GRILLE
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.4f,
                body.bottom + body.height * 0.075f,
                body.width * 0.2f,
                max(1.5f, body.height * 0.018f)
            ),
            body.height * 0.01f,
            FRONT_CAR_CHROME
        )
    }

    fun drawSplashCarAsset(path: String, bounds: UiBounds) {
        val shadow = UiBounds(
            bounds.left + bounds.width * 0.12f,
            bounds.bottom + bounds.height * 0.035f,
            bounds.width * 0.76f,
            max(2f, bounds.height * 0.09f)
        )
        fillRoundRect(shadow, shadow.height * 0.5f, PROMO_SHADOW)
        drawCarSprite(path, bounds)
    }

    fun drawRearMenuCar(bounds: UiBounds) {
        fillRoundRect(
            UiBounds(
                bounds.left + bounds.width * 0.08f,
                bounds.bottom - bounds.height * 0.03f,
                bounds.width * 0.84f,
                bounds.height * 0.16f
            ),
            bounds.height * 0.08f,
            PROMO_SHADOW
        )
        val wheelWidth = bounds.width * 0.14f
        val wheelHeight = bounds.height * 0.4f
        val wheelY = bounds.bottom + bounds.height * 0.18f
        fillRoundRect(
            UiBounds(bounds.left + bounds.width * 0.02f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )
        fillRoundRect(
            UiBounds(bounds.right - bounds.width * 0.16f, wheelY, wheelWidth, wheelHeight),
            wheelWidth * 0.34f,
            PROMO_WHEEL
        )

        val body = UiBounds(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.04f,
            bounds.width * 0.86f,
            bounds.height * 0.9f
        )
        fillRoundRect(body, bounds.height * 0.24f, FRONT_CAR_OUTLINE)
        fillRoundRect(
            UiBounds(
                body.left + bounds.width * 0.012f,
                body.bottom + bounds.height * 0.02f,
                body.width - bounds.width * 0.024f,
                body.height - bounds.height * 0.045f
            ),
            bounds.height * 0.21f,
            FRONT_CAR_RED
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.26f,
                body.bottom + body.height * 0.61f,
                body.width * 0.48f,
                body.height * 0.22f
            ),
            bounds.height * 0.12f,
            FRONT_CAR_GLASS
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.31f,
                body.bottom + body.height * 0.78f,
                body.width * 0.38f,
                max(1.5f, bounds.height * 0.025f)
            ),
            bounds.height * 0.015f,
            FRONT_CAR_GLASS_HIGHLIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.18f,
                body.bottom + body.height * 0.37f,
                body.width * 0.64f,
                body.height * 0.15f
            ),
            bounds.height * 0.04f,
            FRONT_CAR_HOOD
        )
        val lightWidth = body.width * 0.14f
        val lightHeight = body.height * 0.16f
        fillRoundRect(
            UiBounds(body.left + body.width * 0.08f, body.bottom + body.height * 0.2f,
                lightWidth, lightHeight),
            lightHeight * 0.32f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(body.right - body.width * 0.22f, body.bottom + body.height * 0.2f,
                lightWidth, lightHeight),
            lightHeight * 0.32f,
            FRONT_CAR_LIGHT
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.39f,
                body.bottom + body.height * 0.17f,
                body.width * 0.22f,
                body.height * 0.1f
            ),
            bounds.height * 0.025f,
            FRONT_CAR_CHROME
        )
        fillRoundRect(
            UiBounds(
                body.left + body.width * 0.12f,
                body.bottom + body.height * 0.08f,
                body.width * 0.76f,
                max(1.5f, bounds.height * 0.025f)
            ),
            bounds.height * 0.012f,
            FRONT_CAR_CHROME
        )
    }

    fun drawTitle(title: String, subtitle: String? = null) {
        val width = min(viewport.worldWidth * 0.58f, 260f)
        val height = min(viewport.worldHeight * 0.09f, 58f)
        drawHeaderPill(
            title,
            UiBounds(
                (viewport.worldWidth - width) / 2f,
                viewport.worldHeight * 0.89f,
                width,
                height
            )
        )
        if (subtitle != null) {
            drawText(subtitle, viewport.worldWidth / 2f, viewport.worldHeight * 0.81f, MUTED, scale)
        }
    }

    private fun drawVictoryBackdrop(width: Float, height: Float) {
        check(drawCoverSpriteIfLoaded(VICTORY_SCENE_PATH)) {
            "No loaded UI texture is mapped to '$VICTORY_SCENE_PATH'."
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = VICTORY_BACKDROP_TINT
        shapes.rect(0f, 0f, width, height)
        shapes.end()
    }

    fun drawHeaderPill(title: String, bounds: UiBounds) {
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            min(bounds.height * 0.16f, 9f),
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, min(bounds.height * 0.16f, 9f), BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            min(bounds.height * 0.14f, 7f),
            HEADER_FACE
        )
        drawText(
            title,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.46f,
            MENU_TEXT,
            scale * 1.05f,
            bounds.width * 0.88f,
            bounds.height * 0.55f
        )
    }

    fun drawBrandLogo(centerX: Float, bottom: Float, width: Float) {
        val size = min(width * 0.52f, viewport.worldHeight * 0.2f)
        val bounds = UiBounds(centerX - size / 2f, bottom, size, size)
        if (textures.containsKey(GAME_ICON_PATH)) {
            drawGameIcon(bounds)
        } else {
            drawText(
                "CAR PARKING PUZZLE",
                centerX,
                bottom + size * 0.5f,
                MENU_TEXT,
                scale * 1.05f,
                size * 1.25f,
                size * 0.42f
            )
        }
    }

    fun drawGameIcon(bounds: UiBounds) {
        drawFittedSpriteExact(GAME_ICON_PATH, bounds)
    }

    fun drawSettingsRow(bounds: UiBounds) {
        val radius = min(bounds.height * 0.12f, 8f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 1.5f, bounds.width, bounds.height),
            radius,
            SETTINGS_ROW_SHADOW
        )
        fillRoundRect(bounds, radius, SETTINGS_ROW_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            SETTINGS_ROW_FACE
        )
    }

    fun drawSettingsFeatureRow(
        bounds: UiBounds,
        label: String,
        glyph: UiSettingGlyph,
        showActionIndicator: Boolean = false,
        labelCenterXRatio: Float = 0.5f,
        labelWidthRatio: Float = 0.5f,
        labelScale: Float = 0.90f
    ) {
        val centerY = drawSettingsFeatureCard(bounds)
        drawSettingsRowIcon(bounds, glyph)
        drawSettingsRowLabel(
            bounds,
            label,
            labelCenterXRatio = labelCenterXRatio,
            labelWidthRatio = labelWidthRatio,
            labelScale = labelScale
        )
        if (showActionIndicator) {
            val indicatorSize = min(bounds.height * 0.48f, 28f)
            val centerX = bounds.right - bounds.width * 0.08f
            drawFittedSpriteExact(
                SETTINGS_ICON_FORWARD_PATH,
                UiBounds(
                    centerX - indicatorSize / 2f,
                    centerY - indicatorSize / 2f,
                    indicatorSize,
                    indicatorSize
                )
            )
        }
    }

    fun drawSettingsRowLabel(
        bounds: UiBounds,
        label: String,
        labelCenterXRatio: Float = 0.5f,
        labelWidthRatio: Float = 0.5f,
        labelScale: Float = 0.90f,
        labelBaselineRatio: Float = 0.5f
    ) {
        val labelCenterX = bounds.left + bounds.width * labelCenterXRatio
        val baselineY = bounds.bottom + bounds.height * labelBaselineRatio
        val labelWidth = bounds.width * labelWidthRatio
        val labelHeight = bounds.height * 0.54f
        val textScale = scale * labelScale
        val shadowOffset = viewport.unitsPerPixel
        drawText(
            label,
            labelCenterX,
            baselineY - shadowOffset,
            SETTINGS_ROW_TEXT_SHADOW,
            textScale,
            labelWidth,
            labelHeight,
            bold = true,
            leftAligned = true,
            boldOffsetPixels = 0.65f
        )
        drawText(
            label,
            labelCenterX,
            baselineY,
            Color.WHITE,
            textScale,
            labelWidth,
            labelHeight,
            bold = true,
            leftAligned = true,
            boldOffsetPixels = 0.65f
        )
        registerAccessibleText(label, bounds)
    }

    fun drawSettingsRowIcon(bounds: UiBounds, glyph: UiSettingGlyph) {
        val iconSize = min(bounds.height * 0.94f, 50f)
        val centerX = bounds.left + bounds.width * 0.1f
        val centerY = bounds.bottom + bounds.height / 2f
        val iconBounds = UiBounds(centerX - iconSize / 2f, centerY - iconSize / 2f, iconSize, iconSize)
        drawSettingsIcon(iconBounds, glyph)
    }

    fun drawSettingsRowAssetIcon(bounds: UiBounds, path: String) {
        val iconSize = min(bounds.height * 0.94f, 50f)
        val centerX = bounds.left + bounds.width * 0.1f
        val centerY = bounds.bottom + bounds.height / 2f
        drawFittedSpriteExact(
            path,
            UiBounds(centerX - iconSize / 2f, centerY - iconSize / 2f, iconSize, iconSize)
        )
    }

    fun drawSettingsIcon(bounds: UiBounds, glyph: UiSettingGlyph) {
        val path = when (glyph) {
            UiSettingGlyph.VIBRATION -> SETTINGS_ICON_VIBRATION_PATH
            UiSettingGlyph.MOTION -> SETTINGS_ICON_REDUCED_MOTION_PATH
            UiSettingGlyph.PARTICLES -> SETTINGS_ICON_PARTICLES_PATH
            UiSettingGlyph.PREMIUM -> SETTINGS_ICON_PREMIUM_PATH
            UiSettingGlyph.PRIVACY -> SETTINGS_ICON_PRIVACY_PATH
            UiSettingGlyph.ABOUT -> SETTINGS_ICON_ABOUT_PATH
            UiSettingGlyph.NOTIFICATIONS -> SETTINGS_ICON_NOTIFICATIONS_PATH
            UiSettingGlyph.CLOCK -> SETTINGS_ICON_CLOCK_PATH
            UiSettingGlyph.NO_ADS,
            UiSettingGlyph.INFINITY,
            UiSettingGlyph.SCALE,
            UiSettingGlyph.ORIENTATION -> null
        }
        if (path == null) {
            drawSettingsGlyph(bounds, glyph)
        } else {
            drawFittedSpriteExact(path, bounds)
        }
    }

    private fun drawSettingsFeatureCard(bounds: UiBounds): Float {
        drawSprite(SETTINGS_FEATURE_ROW_TEMPLATE, bounds)
        return bounds.bottom + bounds.height / 2f
    }

    fun drawSettingsSwitch(
        bounds: UiBounds,
        enabled: Boolean,
        pressed: Boolean = false,
        accessibilityLabel: String? = null
    ) {
        accessibilityLabel?.let { registerAccessibleSwitch(it, bounds, enabled) }
        val trackWidth = min(bounds.width * 0.78f, bounds.height * 1.12f)
        val trackHeight = min(bounds.height * 0.64f, trackWidth * 0.6f)
        val track = UiBounds(
            bounds.left + (bounds.width - trackWidth) / 2f,
            bounds.bottom + (bounds.height - trackHeight) / 2f,
            trackWidth,
            trackHeight
        )
        fillRoundRect(
            UiBounds(track.left, track.bottom - 1f, track.width, track.height),
            trackHeight / 2f,
            BUTTON_SHADOW
        )
        fillRoundRect(
            track,
            trackHeight / 2f,
            when {
                enabled && pressed -> PRESSED_GREEN_FACE
                enabled -> GREEN_FACE
                else -> SETTINGS_SWITCH_OFF
            }
        )
        val knobRadius = trackHeight * 0.37f
        val knobX = if (enabled) track.right - knobRadius * 1.45f else track.left + knobRadius * 1.45f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(knobX, track.bottom + trackHeight / 2f - 1f, knobRadius)
        shapes.color = Color(0.96f, 0.98f, 1f, 1f)
        shapes.circle(knobX, track.bottom + trackHeight / 2f, knobRadius)
        shapes.end()
    }

    fun drawSettingsGlyph(bounds: UiBounds, glyph: UiSettingGlyph) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val strokeWidth = max(2f, bounds.width * 0.06f)
        when (glyph) {
            UiSettingGlyph.SCALE -> {
                drawText("A", centerX - bounds.width * 0.11f, centerY - bounds.height * 0.11f, GOLD, scale * 0.62f)
                drawText("A", centerX + bounds.width * 0.16f, centerY + bounds.height * 0.12f, MENU_TEXT, scale * 0.86f)
            }
            UiSettingGlyph.VIBRATION -> {
                val phoneWidth = bounds.width * 0.28f
                val phoneHeight = bounds.height * 0.62f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rect(centerX - phoneWidth / 2f, centerY - phoneHeight / 2f, phoneWidth, phoneHeight)
                repeat(2) { sideIndex ->
                    val side = if (sideIndex == 0) -1f else 1f
                    val xBase = centerX + side * phoneWidth / 2f
                    repeat(3) { segment ->
                        val y1 = centerY - phoneHeight * 0.28f + segment * phoneHeight * 0.28f
                        val y2 = y1 + phoneHeight * 0.14f
                        val offset = bounds.width * (0.08f + segment % 2 * 0.04f)
                        shapes.line(
                            xBase + side * offset,
                            y1,
                            xBase + side * (offset + bounds.width * 0.04f),
                            y2
                        )
                    }
                }
                shapes.end()
            }
            UiSettingGlyph.ORIENTATION -> {
                val phoneWidth = bounds.width * 0.28f
                val phoneHeight = bounds.height * 0.58f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.rect(centerX - phoneWidth * 0.78f, centerY - phoneHeight / 2f, phoneWidth * 0.58f, phoneHeight)
                shapes.rect(centerX + phoneWidth * 0.2f, centerY - phoneHeight * 0.32f, phoneHeight * 0.58f, phoneWidth * 0.64f)
                shapes.end()
            }
            UiSettingGlyph.MOTION -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                val left = centerX - bounds.width * 0.28f
                repeat(3) { index ->
                    val y = centerY + (1 - index) * bounds.height * 0.2f
                    val startX = left + index * bounds.width * 0.07f
                    shapes.rectLine(startX, y, centerX + bounds.width * 0.12f, y, strokeWidth)
                }
                shapes.rectLine(
                    centerX + bounds.width * 0.12f,
                    centerY + bounds.height * 0.2f,
                    centerX + bounds.width * 0.24f,
                    centerY,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX + bounds.width * 0.24f,
                    centerY,
                    centerX + bounds.width * 0.12f,
                    centerY - bounds.height * 0.2f,
                    strokeWidth
                )
                shapes.end()
            }
            UiSettingGlyph.PARTICLES -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rectLine(
                    centerX,
                    centerY - bounds.height * 0.26f,
                    centerX,
                    centerY + bounds.height * 0.26f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX - bounds.width * 0.22f,
                    centerY,
                    centerX + bounds.width * 0.22f,
                    centerY,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX - bounds.width * 0.15f,
                    centerY - bounds.height * 0.18f,
                    centerX + bounds.width * 0.15f,
                    centerY + bounds.height * 0.18f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX - bounds.width * 0.15f,
                    centerY + bounds.height * 0.18f,
                    centerX + bounds.width * 0.15f,
                    centerY - bounds.height * 0.18f,
                    strokeWidth
                )
                shapes.end()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.circle(
                    centerX - bounds.width * 0.28f,
                    centerY + bounds.height * 0.22f,
                    strokeWidth
                )
                shapes.circle(
                    centerX + bounds.width * 0.27f,
                    centerY - bounds.height * 0.2f,
                    strokeWidth
                )
                shapes.end()
            }
            UiSettingGlyph.PREMIUM -> {
                val left = centerX - bounds.width * 0.26f
                val right = centerX + bounds.width * 0.26f
                val base = centerY - bounds.height * 0.2f
                val crown = centerY + bounds.height * 0.08f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rectLine(left, base, left + bounds.width * 0.05f, crown, strokeWidth)
                shapes.rectLine(
                    left + bounds.width * 0.05f,
                    crown,
                    centerX,
                    centerY - bounds.height * 0.02f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX,
                    centerY - bounds.height * 0.02f,
                    right - bounds.width * 0.05f,
                    crown,
                    strokeWidth
                )
                shapes.rectLine(right - bounds.width * 0.05f, crown, right, base, strokeWidth)
                shapes.rectLine(left, base, right, base, strokeWidth)
                shapes.rectLine(
                    left + bounds.width * 0.04f,
                    base - bounds.height * 0.08f,
                    right - bounds.width * 0.04f,
                    base - bounds.height * 0.08f,
                    strokeWidth
                )
                shapes.end()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.circle(left + bounds.width * 0.05f, crown, strokeWidth, 12)
                shapes.circle(centerX, centerY - bounds.height * 0.02f, strokeWidth, 12)
                shapes.circle(right - bounds.width * 0.05f, crown, strokeWidth, 12)
                shapes.end()
            }
            UiSettingGlyph.PRIVACY -> {
                val left = centerX - bounds.width * 0.25f
                val right = centerX + bounds.width * 0.25f
                val top = centerY + bounds.height * 0.3f
                val shoulder = centerY + bounds.height * 0.12f
                val bottom = centerY - bounds.height * 0.32f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rectLine(left, top, centerX, top + bounds.height * 0.06f, strokeWidth)
                shapes.rectLine(centerX, top + bounds.height * 0.06f, right, top, strokeWidth)
                shapes.rectLine(left, top, left, shoulder, strokeWidth)
                shapes.rectLine(right, top, right, shoulder, strokeWidth)
                shapes.rectLine(left, shoulder, centerX, bottom, strokeWidth)
                shapes.rectLine(centerX, bottom, right, shoulder, strokeWidth)
                shapes.end()
            }
            UiSettingGlyph.ABOUT -> {
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = GOLD
                shapes.circle(centerX, centerY, bounds.width * 0.29f, 24)
                shapes.line(centerX, centerY - bounds.height * 0.16f, centerX, centerY + bounds.height * 0.05f)
                shapes.end()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = GOLD
                shapes.circle(centerX, centerY + bounds.height * 0.17f, bounds.width * 0.035f, 12)
                shapes.end()
            }
            UiSettingGlyph.NOTIFICATIONS -> {
                val halfWidth = bounds.width * 0.24f
                val top = centerY + bounds.height * 0.23f
                val bottom = centerY - bounds.height * 0.2f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rectLine(
                    centerX - halfWidth,
                    bottom,
                    centerX - halfWidth,
                    centerY + bounds.height * 0.02f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX - halfWidth,
                    centerY + bounds.height * 0.02f,
                    centerX - halfWidth * 0.7f,
                    top,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX - halfWidth * 0.7f,
                    top,
                    centerX + halfWidth * 0.7f,
                    top,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX + halfWidth * 0.7f,
                    top,
                    centerX + halfWidth,
                    centerY + bounds.height * 0.02f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX + halfWidth,
                    centerY + bounds.height * 0.02f,
                    centerX + halfWidth,
                    bottom,
                    strokeWidth
                )
                shapes.rectLine(centerX - halfWidth, bottom, centerX + halfWidth, bottom, strokeWidth)
                shapes.end()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.circle(centerX, top + bounds.height * 0.07f, strokeWidth, 12)
                shapes.circle(centerX, bottom - bounds.height * 0.035f, strokeWidth, 12)
                shapes.end()
            }
            UiSettingGlyph.CLOCK -> {
                val radius = bounds.width * 0.29f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.circle(centerX, centerY, radius, 24)
                shapes.color = SETTINGS_FEATURE_FACE_BOTTOM
                shapes.circle(centerX, centerY, radius - strokeWidth, 24)
                shapes.color = SETTINGS_FEATURE_ICON
                shapes.rectLine(
                    centerX,
                    centerY,
                    centerX,
                    centerY + bounds.height * 0.16f,
                    strokeWidth
                )
                shapes.rectLine(
                    centerX,
                    centerY,
                    centerX + bounds.width * 0.15f,
                    centerY,
                    strokeWidth
                )
                shapes.circle(centerX, centerY, strokeWidth * 0.6f, 12)
                shapes.end()
            }
            UiSettingGlyph.NO_ADS -> {
                val radius = min(bounds.width, bounds.height) * 0.38f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = SUBSCRIPTION_ICON_RED
                shapes.circle(centerX, centerY, radius, 32)
                shapes.line(
                    centerX - radius * 0.72f,
                    centerY + radius * 0.72f,
                    centerX + radius * 0.72f,
                    centerY - radius * 0.72f
                )
                shapes.end()
                drawText(
                    "AD",
                    centerX,
                    centerY - bounds.height * 0.08f,
                    Color.WHITE,
                    scale * 0.34f,
                    bounds.width * 0.62f,
                    bounds.height * 0.34f,
                    bold = true,
                    boldOffsetPixels = 0.4f
                )
            }
            UiSettingGlyph.INFINITY -> {
                val halfWidth = bounds.width * 0.35f
                val halfHeight = bounds.height * 0.22f
                val segments = 48
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = GOLD
                repeat(segments) { index ->
                    val startAngle = index * SUBSCRIPTION_TWO_PI / segments
                    val endAngle = (index + 1) * SUBSCRIPTION_TWO_PI / segments
                    shapes.rectLine(
                        centerX + halfWidth * sin(startAngle),
                        centerY + halfHeight * sin(startAngle * 2f),
                        centerX + halfWidth * sin(endAngle),
                        centerY + halfHeight * sin(endAngle * 2f),
                        strokeWidth
                    )
                }
                shapes.end()
            }
        }
    }

    fun drawSettingsAction(
        bounds: UiBounds,
        label: String,
        pressed: Boolean = false,
        glyph: UiSettingGlyph? = null
    ) {
        registerAccessibleButton(label, bounds)
        drawSettingsRow(bounds)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(bounds.height * 0.24f, 10f),
                PRESSED_BLUE_FACE
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.46f
        glyph?.let {
            val iconSize = min(bounds.height * 0.58f, 30f)
            drawSettingsIcon(
                UiBounds(bounds.left + bounds.width * 0.08f, centerY - iconSize / 2f, iconSize, iconSize),
                it
            )
        }
        drawText(label, bounds.left + bounds.width * 0.42f, centerY, MENU_TEXT, scale * 0.84f, bounds.width * 0.62f)
        drawText(">", bounds.right - bounds.width * 0.1f, centerY, GOLD, scale * 0.95f, bounds.width * 0.12f)
    }

    fun drawAboutAction(
        bounds: UiBounds,
        label: String,
        glyph: UiAboutActionGlyph,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        drawSettingsRow(bounds)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(bounds.height * 0.24f, 10f),
                PRESSED_BLUE_FACE
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.46f
        val iconSize = min(bounds.height * 0.58f, 32f)
        val icon = UiBounds(bounds.left + bounds.width * 0.08f, centerY - iconSize / 2f, iconSize, iconSize)
        if (glyph == UiAboutActionGlyph.RATING) {
            drawFittedSprite(STAR_GOLD_PATH, icon)
        } else {
            val centerX = icon.left + icon.width / 2f
            shapes.begin(ShapeRenderer.ShapeType.Line)
            shapes.color = GOLD
            when (glyph) {
                UiAboutActionGlyph.SHARE -> {
                    val left = icon.left + icon.width * 0.22f
                    val right = icon.right - icon.width * 0.22f
                    val top = icon.bottom + icon.height * 0.78f
                    val bottom = icon.bottom + icon.height * 0.22f
                    val middleX = icon.left + icon.width * 0.5f
                    val middleY = icon.bottom + icon.height * 0.5f
                    shapes.line(left, bottom, middleX, middleY)
                    shapes.line(left, top, middleX, middleY)
                    shapes.line(middleX, middleY, right, bottom)
                    shapes.circle(left, bottom, icon.width * 0.12f, 16)
                    shapes.circle(left, top, icon.width * 0.12f, 16)
                    shapes.circle(right, bottom, icon.width * 0.12f, 16)
                }
                UiAboutActionGlyph.CONTACT -> {
                    val inset = icon.width * 0.12f
                    shapes.rect(
                        icon.left + inset,
                        icon.bottom + icon.height * 0.22f,
                        icon.width - inset * 2f,
                        icon.height * 0.56f
                    )
                    shapes.line(
                        icon.left + inset,
                        icon.bottom + icon.height * 0.75f,
                        centerX,
                        icon.bottom + icon.height * 0.48f
                    )
                    shapes.line(
                        centerX,
                        icon.bottom + icon.height * 0.48f,
                        icon.right - inset,
                        icon.bottom + icon.height * 0.75f
                    )
                }
                UiAboutActionGlyph.RATING -> Unit
            }
            shapes.end()
        }
        drawText(label, bounds.left + bounds.width * 0.42f, centerY, MENU_TEXT, scale * 0.84f, bounds.width * 0.62f)
        drawText(">", bounds.right - bounds.width * 0.1f, centerY, GOLD, scale * 0.95f, bounds.width * 0.12f)
    }

    private fun drawBrandText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        fontScale: Float,
        maxWidth: Float,
        maxHeight: Float
    ) {
        drawText(text, centerX - 0.8f, baselineY, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX + 0.8f, baselineY, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY - 0.8f, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY + 0.8f, BRAND_TEXT_SHADOW, fontScale, maxWidth, maxHeight)
        drawText(text, centerX, baselineY, color, fontScale, maxWidth, maxHeight)
    }

    fun drawButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean = true,
        spritePath: String? = null,
        pressed: Boolean = false
    ) {
        drawPillButton(
            bounds,
            label,
            if (enabled) UiButtonStyle.BLUE else UiButtonStyle.DISABLED,
            iconPath = spritePath,
            enabled = enabled,
            pressed = pressed
        )
    }

    fun drawPillButton(
        bounds: UiBounds,
        label: String,
        style: UiButtonStyle,
        symbol: UiButtonSymbol = UiButtonSymbol.NONE,
        iconPath: String? = null,
        enabled: Boolean = true,
        pressed: Boolean = false,
        glossy: Boolean = false,
        victoryStyle: Boolean = false,
        boldLabel: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val face = when {
            !enabled -> DISABLED_FACE
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            victoryStyle && pressed -> VICTORY_BLUE_PRESSED
            victoryStyle -> VICTORY_BLUE_FACE
            pressed && style == UiButtonStyle.GREEN -> PRESSED_GREEN_FACE
            pressed && style == UiButtonStyle.ORANGE -> PRESSED_ORANGE_FACE
            pressed && style == UiButtonStyle.RED -> PRESSED_RED_FACE
            pressed -> PRESSED_BLUE_FACE
            style == UiButtonStyle.GREEN -> GREEN_FACE
            style == UiButtonStyle.ORANGE -> ORANGE_FACE
            style == UiButtonStyle.BLUE -> BLUE_FACE
            style == UiButtonStyle.RED -> RED_FACE
            else -> DISABLED_FACE
        }
        val radius = min(bounds.height * 0.16f, 10f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(
                bounds.left,
                bounds.bottom - if (pressed) 1f else max(1.5f, bounds.height * 0.035f),
                bounds.width,
                bounds.height
            ),
            radius,
            if (victoryStyle) VICTORY_BLUE_SHADOW else BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, if (victoryStyle) VICTORY_BLUE_BORDER else BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            face
        )
        if (glossy) {
            val glossColor = (if (victoryStyle) VICTORY_BLUE_HIGHLIGHT else when (style) {
                    UiButtonStyle.GREEN -> GREEN_HIGHLIGHT
                    UiButtonStyle.ORANGE -> ORANGE_HIGHLIGHT
                    UiButtonStyle.BLUE -> BLUE_HIGHLIGHT
                    UiButtonStyle.RED -> RED_HIGHLIGHT
                    UiButtonStyle.DISABLED -> DISABLED_FACE
                }).cpy().also { it.a *= 0.42f }
            fillRoundRect(
                UiBounds(
                    bounds.left + bounds.width * 0.06f,
                    bounds.bottom + bounds.height * 0.75f,
                    bounds.width * 0.88f,
                    bounds.height * 0.07f
                ),
                min(radius * 0.6f, bounds.height * 0.04f),
                glossColor
            )
        }
        val hasIcon = symbol != UiButtonSymbol.NONE || iconPath != null
        val iconScale = if (iconPath == null) uiSettings.settings.uiScale else 1f
        val iconSize = min(bounds.height * 0.58f, bounds.width * 0.2f) * iconScale
        val iconBox = UiBounds(
            bounds.left + bounds.width * 0.12f,
            bounds.bottom + (bounds.height - iconSize) / 2f,
            iconSize,
            iconSize
        )
        if (iconPath != null) {
            drawFittedSprite(iconPath, iconBox)
        } else if (symbol != UiButtonSymbol.NONE) {
            drawSymbol(symbol, iconBox, SYMBOL_COLOR)
        }
        drawText(
            label,
            bounds.left + bounds.width * if (hasIcon) 0.61f else 0.5f,
            bounds.bottom + bounds.height * 0.46f,
            if (enabled) Color.WHITE else MUTED,
            scale * 0.95f,
            maxWidth = bounds.width * if (hasIcon) 0.67f else 0.88f,
            maxHeight = bounds.height * 0.55f,
            bold = boldLabel
        )
    }

    fun drawCircleButton(
        bounds: UiBounds,
        label: String,
        enabled: Boolean = true,
        pressed: Boolean = false,
        style: UiButtonStyle = UiButtonStyle.BLUE
    ) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(bounds.width, bounds.height) / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(bounds.left + radius, bounds.bottom + radius - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius)
        shapes.color = when {
            !enabled -> DISABLED_FACE
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            pressed && style == UiButtonStyle.GREEN -> PRESSED_GREEN_FACE
            pressed && style == UiButtonStyle.ORANGE -> PRESSED_ORANGE_FACE
            pressed && style == UiButtonStyle.RED -> PRESSED_RED_FACE
            pressed -> PRESSED_BLUE_FACE
            style == UiButtonStyle.GREEN -> GREEN_FACE
            style == UiButtonStyle.ORANGE -> ORANGE_FACE
            style == UiButtonStyle.RED -> RED_FACE
            else -> BLUE_FACE
        }
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius * 0.86f)
        shapes.end()
        drawText(
            label,
            bounds.left + radius,
            bounds.bottom + radius - bounds.height * 0.1f,
            Color.WHITE,
            scale * 0.9f,
            maxHeight = bounds.height * 0.55f
        )
    }

    fun drawCloseButton(bounds: UiBounds, pressed: Boolean = false) {
        drawCloseButtonGraphic(
            shapes,
            configuredButtonBounds(bounds),
            pressed,
            viewport.unitsPerPixel
        )
    }

    fun drawBackButton(bounds: UiBounds, pressed: Boolean = false) {
        drawFittedSpriteExact("ui/buttons/back-button.png", configuredButtonBounds(bounds), pressed)
    }

    fun drawProfileButton(bounds: UiBounds, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(bounds.width, bounds.height) / 2f
        val centerX = bounds.left + radius
        val centerY = bounds.bottom + radius
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(centerX, centerY - 2f, radius)
        shapes.color = BUTTON_BORDER
        shapes.circle(centerX, centerY, radius)
        shapes.color = if (pressed) PRESSED_BLUE_FACE else BLUE_FACE
        shapes.circle(centerX, centerY, radius * 0.86f)
        shapes.color = Color.WHITE
        shapes.circle(centerX, centerY + radius * 0.2f, radius * 0.19f, 20)
        shapes.end()
        fillRoundRect(
            UiBounds(
                centerX - radius * 0.42f,
                centerY - radius * 0.53f,
                radius * 0.84f,
                radius * 0.38f
            ),
            radius * 0.19f,
            Color.WHITE
        )
    }

    fun drawLevelSelectPageInfo(bounds: UiBounds) {
        val inset = bounds.height * 0.06f
        fillRoundRect(bounds, bounds.height / 2f, PAUSE_PANEL_NEON_BORDER)
        val faceBounds = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(
            faceBounds,
            faceBounds.height / 2f,
            PAUSE_PANEL_FACE
        )
    }

    fun drawPageDots(
        centerX: Float,
        centerY: Float,
        pageCount: Int,
        currentPage: Int,
        dotSpacing: Float = 12f,
        dotRadius: Float = 4f
    ) {
        val visibleCount = min(pageCount, 5)
        val start = (currentPage - visibleCount / 2).coerceIn(0, max(0, pageCount - visibleCount))
        val firstX = centerX - (visibleCount - 1) * dotSpacing / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(visibleCount) { index ->
            shapes.color = if (index + start == currentPage) GOLD else PAGE_DOT
            shapes.circle(
                firstX + index * dotSpacing,
                centerY,
                if (index + start == currentPage) dotRadius else dotRadius * 0.75f,
                16
            )
        }
        shapes.end()
    }

    fun drawLevelCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val locked = state == LevelCardState.LOCKED
        val accent = when (state) {
            LevelCardState.CURRENT -> GOLD
            LevelCardState.COMPLETED -> GREEN_FACE
            LevelCardState.UNLOCKED -> BUTTON_BORDER
            LevelCardState.LOCKED -> LOCKED_BORDER
        }
        val radius = min(bounds.height * 0.07f, 9f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, accent)
        val insetX = max(1.5f, bounds.width * 0.035f)
        val insetY = max(1.5f, bounds.height * 0.025f)
        val inner = UiBounds(
            bounds.left + insetX,
            bounds.bottom + insetY,
            bounds.width - insetX * 2f,
            bounds.height - insetY * 2f
        )
        val face = when {
            locked -> CARD_GREY
            pressed -> PRESSED_CARD_BLUE
            else -> CARD_BLUE
        }
        fillRoundRect(inner, min(radius * 0.7f, 6f), face)
        val centerX = inner.left + inner.width / 2f
        drawText(
            "LEVEL",
            centerX,
            inner.bottom + inner.height * 0.82f,
            MUTED,
            scale * 0.62f,
            maxWidth = inner.width * 0.82f,
            maxHeight = inner.height * 0.15f
        )
        drawText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            inner.bottom + inner.height * 0.53f,
            if (locked) CARD_LOCK_TEXT else MENU_TEXT,
            scale * 1.25f,
            maxWidth = inner.width * 0.82f,
            maxHeight = inner.height * 0.34f
        )
        if (locked) {
            drawFittedSprite(
                LOCK_PATH,
                UiBounds(
                    inner.left + inner.width * 0.34f,
                    inner.bottom + inner.height * 0.12f,
                    inner.width * 0.32f,
                    inner.height * 0.22f
                )
            )
        } else {
            drawStars(
                stars,
                centerX,
                inner.bottom + inner.height * 0.17f,
                min(inner.height * 0.18f, 24f),
                inner.width * 0.86f
            )
        }
    }

    fun drawPanel(bounds: UiBounds, fillAlpha: Float = 1f) {
        val bounds = configuredPanelBounds(bounds)
        val radius = min(bounds.height * 0.035f, 9f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            BUTTON_SHADOW
        )
        fillRoundRect(bounds, radius, BUTTON_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 1f),
            configuredPanelColor()?.also { it.a = fillAlpha.coerceIn(0f, 1f) }
                ?: PANEL_COLOR.cpy().also { it.a = fillAlpha.coerceIn(0f, 1f) }
        )
    }

    fun drawModernPanel(bounds: UiBounds, fillAlpha: Float = 0.94f, accent: Boolean = false) {
        drawModernPanelRaw(configuredPanelBounds(bounds), fillAlpha, accent)
    }

    fun drawSolidRoundedRect(
        bounds: UiBounds,
        color: Color,
        radius: Float = bounds.height / 2f
    ) {
        fillRoundRect(bounds, radius, color)
    }

    fun drawClipped(bounds: UiBounds, draw: () -> Unit) {
        val scissor = Rectangle()
        ScissorStack.calculateScissors(
            viewport.camera,
            batch.transformMatrix,
            Rectangle(bounds.left, bounds.bottom, bounds.width, bounds.height),
            scissor
        )
        if (!ScissorStack.pushScissors(scissor)) return
        try {
            draw()
        } finally {
            ScissorStack.popScissors()
        }
    }

    fun drawSplashBrandBadge(bounds: UiBounds, alpha: Float, sweep: Float) {
        val visibleAlpha = alpha.coerceIn(0f, 1f)
        if (visibleAlpha <= 0f) return

        val radius = bounds.height * 0.5f
        splashBrandTint.set(SPLASH_BRAND_BORDER)
        splashBrandTint.a *= visibleAlpha
        fillRoundRect(bounds, radius, splashBrandTint)
        splashBrandTint.set(SPLASH_BRAND_FACE)
        splashBrandTint.a *= visibleAlpha
        fillRoundRect(
            UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
            max(1f, radius - 2f),
            splashBrandTint
        )

        val globeRadius = bounds.height * 0.22f
        val globeCenterX = bounds.left + bounds.height * 0.48f
        val globeCenterY = bounds.bottom + bounds.height * 0.5f
        splashBrandTint.set(SPLASH_BRAND_GOLD)
        splashBrandTint.a *= visibleAlpha
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = splashBrandTint
        shapes.circle(globeCenterX, globeCenterY, globeRadius, 24)
        shapes.ellipse(
            globeCenterX - globeRadius * 0.38f,
            globeCenterY - globeRadius,
            globeRadius * 0.76f,
            globeRadius * 2f,
            18
        )
        shapes.ellipse(
            globeCenterX - globeRadius,
            globeCenterY - globeRadius * 0.34f,
            globeRadius * 2f,
            globeRadius * 0.68f,
            18
        )
        shapes.line(
            globeCenterX - globeRadius * 0.88f,
            globeCenterY,
            globeCenterX + globeRadius * 0.88f,
            globeCenterY
        )
        shapes.end()

        val sweepWidth = bounds.width * 0.16f
        val sweepX = bounds.left + (bounds.width - sweepWidth) * sweep.coerceIn(0f, 1f)
        splashBrandTint.set(SPLASH_BRAND_SWEEP)
        splashBrandTint.a *= visibleAlpha
        fillRoundRect(
            UiBounds(
                sweepX,
                bounds.top - max(1f, bounds.height * 0.025f),
                sweepWidth,
                max(1f, bounds.height * 0.025f)
            ),
            bounds.height * 0.02f,
            splashBrandTint
        )

        splashBrandTint.set(Color.WHITE)
        splashBrandTint.a = visibleAlpha
        val textLeft = globeCenterX + globeRadius + bounds.height * 0.18f
        val textRight = bounds.right - bounds.height * 0.24f
        drawText(
            "dailyseeto.com",
            (textLeft + textRight) * 0.5f,
            bounds.bottom + bounds.height * 0.62f,
            color = splashBrandTint,
            fontScale = 1.05f,
            maxWidth = textRight - textLeft,
            maxHeight = bounds.height * 0.68f,
            bold = true
        )
    }

    fun drawVictoryResultsPanel(
        bounds: UiBounds,
        rowCount: Int,
        alpha: Float = 1f,
        artworkPath: String? = null
    ) {
        val panel = configuredPanelBounds(bounds)
        val visibleAlpha = alpha.coerceIn(0f, 1f)
        val radius = min(18f, panel.height * 0.1f) * (developerConfig?.borderRadiusScale ?: 1f)
        val artwork = artworkPath?.let { path ->
            textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        }
        val artworkAspectRatio = artwork?.let { it.width.toFloat() / it.height }
        val panelAspectRatio = panel.width / panel.height
        val useArtwork = artworkAspectRatio != null &&
            panelAspectRatio in artworkAspectRatio * 0.9f..artworkAspectRatio * 1.1f
        if (useArtwork) {
            val path = artworkPath ?: error("Victory panel artwork path is missing.")
            check(drawVictoryImageFitted(path, panel, visibleAlpha)) {
                "No loaded UI texture is mapped to '$path'."
            }
        } else {
            victoryTint.set(VICTORY_RESULTS_SHADOW)
            victoryTint.a *= visibleAlpha
            fillRoundRect(
                UiBounds(panel.left, panel.bottom - 3f, panel.width, panel.height),
                radius,
                victoryTint
            )
            victoryTint.set(VICTORY_RESULTS_BORDER)
            victoryTint.a *= visibleAlpha
            fillRoundRect(panel, radius, victoryTint)
            victoryTint.set(VICTORY_RESULTS_FACE)
            victoryTint.a *= visibleAlpha
            fillRoundRect(
                UiBounds(panel.left + 2.5f, panel.bottom + 2.5f, panel.width - 5f, panel.height - 5f),
                max(1f, radius - 2f),
                victoryTint
            )
        }
        if (rowCount <= 1) return
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        victoryTint.set(VICTORY_RESULTS_DIVIDER)
        victoryTint.a *= alpha.coerceIn(0f, 1f)
        shapes.color = victoryTint
        repeat(rowCount - 1) { index ->
            val y = victoryStatsDividerY(panel.top, panel.height, rowCount, index + 1)
            shapes.rect(
                panel.left + panel.width * 0.075f,
                y,
                panel.width * 0.85f,
                max(1f, viewport.unitsPerPixel)
            )
        }
        shapes.end()
    }

    private fun drawModernPanelRaw(bounds: UiBounds, fillAlpha: Float = 0.94f, accent: Boolean = false) {
        val radius = min(14f, bounds.height * 0.12f) * (developerConfig?.borderRadiusScale ?: 1f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            MENU_SHADOW
        )
        fillRoundRect(bounds, radius, if (accent) MENU_ACCENT else MENU_BORDER)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            configuredPanelColor()?.also { it.a = fillAlpha.coerceIn(0f, 1f) }
                ?: MENU_PANEL.cpy().also { it.a = fillAlpha.coerceIn(0f, 1f) }
        )
    }

    fun drawModernButton(
        bounds: UiBounds,
        label: String,
        primary: Boolean = false,
        pressed: Boolean = false,
        enabled: Boolean = true
    ) {
        val bounds = configuredButtonBounds(bounds)
        val radius = min(9f, bounds.height * 0.15f) * (developerConfig?.borderRadiusScale ?: 1f)
        val border = when {
            !enabled -> MENU_BORDER
            primary -> MENU_ACCENT_BORDER
            else -> MENU_BORDER
        }
        val face = when {
            !enabled -> MENU_DISABLED
            developerConfig?.buttonColor != null -> Color.valueOf(developerConfig?.buttonColor.orEmpty())
                .also { if (pressed) it.mul(0.86f) }
            primary && pressed -> MENU_ACCENT_PRESSED
            primary -> MENU_ACCENT
            pressed -> MENU_PANEL_PRESSED
            else -> MENU_PANEL
        }
        val shadowDepth = if (pressed) 1f else 2f
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - shadowDepth, bounds.width, bounds.height),
            radius,
            MENU_SHADOW
        )
        fillRoundRect(bounds, radius, border)
        fillRoundRect(
            UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
            max(1f, radius - 1.5f),
            face
        )
        if (primary && enabled && !pressed) {
            val highlightHeight = min(2f, bounds.height * 0.025f)
            fillRoundRect(
                UiBounds(
                    bounds.left + bounds.width * 0.08f,
                    bounds.bottom + bounds.height * 0.78f,
                    bounds.width * 0.84f,
                    highlightHeight
                ),
                highlightHeight / 2f,
                MENU_ACCENT_HIGHLIGHT
            )
        }
        drawText(
            label,
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.46f,
            when {
                !enabled -> MENU_MUTED
                primary -> MENU_INK
                else -> MENU_TEXT
            },
            scale * if (label.length <= 2) 1.05f else 0.88f,
            bounds.width * 0.84f,
            bounds.height * 0.58f
        )
    }

    fun drawHomeBrandPlate(bounds: UiBounds) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeSlantedRibbon(bounds, 0f, -2f)
        shapes.color = HOME_BRAND_BORDER
        fillHomeSlantedRibbon(bounds, 0f, 0f)
        shapes.color = HOME_BRAND_PLATE
        fillHomeSlantedRibbon(bounds, 2f, 1f)
        shapes.color = HOME_BRAND_GLOSS
        shapes.rect(bounds.left + bounds.width * 0.18f, bounds.top - 2.5f, bounds.width * 0.64f, 1.2f)
        shapes.end()
    }

    fun drawHomeBrandRibbon(bounds: UiBounds) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeSlantedRibbon(bounds, 0f, -1.5f)
        shapes.color = HOME_BRAND_RIBBON_BORDER
        fillHomeSlantedRibbon(bounds, 0f, 0f)
        shapes.color = HOME_BRAND_RIBBON
        fillHomeSlantedRibbon(bounds, 2f, 1f)
        shapes.color = HOME_BRAND_RIBBON_GLOSS
        shapes.rect(
            bounds.left + bounds.width * 0.16f,
            bounds.bottom + bounds.height * 0.77f,
            bounds.width * 0.68f,
            max(1f, bounds.height * 0.035f)
        )
        shapes.end()
    }

    fun drawHomeParkingBadge(bounds: UiBounds) {
        val radius = min(bounds.width * 0.2f, bounds.height * 0.2f)
        val inset = max(1.5f, min(bounds.width, bounds.height) * 0.035f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left + 1f, bounds.bottom - 2f, bounds.width, bounds.height, radius)
        shapes.color = HOME_PARKING_BADGE_BORDER
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f,
            max(1f, radius - inset),
            HOME_PARKING_BLUE_BOTTOM,
            HOME_PARKING_BLUE_TOP
        )
        shapes.color = HOME_PARKING_BADGE_GLOSS
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.16f,
            bounds.bottom + bounds.height * 0.84f,
            bounds.width * 0.68f,
            max(1f, bounds.height * 0.035f),
            radius * 0.2f
        )
        shapes.end()
        val stroke = bounds.width * 0.115f
        val x = bounds.left + bounds.width * 0.22f
        val y = bounds.bottom + bounds.height * 0.15f
        val width = bounds.width * 0.56f
        val height = bounds.height * 0.7f
        val shadowOffset = max(0.6f, viewport.unitsPerPixel)
        val pRadius = stroke * 0.24f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_BRAND_SHADOW
        fillHomeRoundRect(x + shadowOffset, y - shadowOffset, stroke, height, pRadius)
        fillHomeRoundRect(
            x + shadowOffset,
            y + height * 0.68f - shadowOffset,
            width,
            stroke,
            pRadius
        )
        fillHomeRoundRect(
            x + width * 0.76f + shadowOffset,
            y + height * 0.43f - shadowOffset,
            stroke,
            height * 0.28f,
            pRadius
        )
        fillHomeRoundRect(
            x + shadowOffset,
            y + height * 0.42f - shadowOffset,
            width * 0.88f,
            stroke,
            pRadius
        )
        shapes.color = Color.WHITE
        fillHomeRoundRect(x, y, stroke, height, pRadius)
        fillHomeRoundRect(x, y + height * 0.68f, width, stroke, pRadius)
        fillHomeRoundRect(x + width * 0.76f, y + height * 0.43f, stroke, height * 0.28f, pRadius)
        fillHomeRoundRect(x, y + height * 0.42f, width * 0.88f, stroke, pRadius)
        shapes.end()
    }

    fun drawHomeTrafficCone(bounds: UiBounds) {
        val centerX = bounds.left + bounds.width / 2f
        val baseY = bounds.bottom + bounds.height * 0.12f
        val topY = bounds.bottom + bounds.height * 0.96f
        val halfBase = bounds.width * 0.39f
        val stripeBottomY = bounds.bottom + bounds.height * 0.36f
        val stripeTopY = bounds.bottom + bounds.height * 0.51f
        val sideSpan = topY - baseY
        val stripeBottomHalf = halfBase * (topY - stripeBottomY) / sideSpan
        val stripeTopHalf = halfBase * (topY - stripeTopY) / sideSpan

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_CONE_SHADOW
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.04f,
            bounds.bottom,
            bounds.width * 0.92f,
            bounds.height * 0.13f,
            bounds.height * 0.06f
        )
        shapes.color = HOME_CONE_ORANGE
        shapes.triangle(centerX, topY, centerX - halfBase, baseY, centerX + halfBase, baseY)
        shapes.color = HOME_CONE_WHITE
        shapes.triangle(
            centerX - stripeBottomHalf,
            stripeBottomY,
            centerX + stripeBottomHalf,
            stripeBottomY,
            centerX + stripeTopHalf,
            stripeTopY
        )
        shapes.triangle(
            centerX - stripeBottomHalf,
            stripeBottomY,
            centerX + stripeTopHalf,
            stripeTopY,
            centerX - stripeTopHalf,
            stripeTopY
        )
        shapes.end()
    }

    fun drawHomeBrandText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        fontScale: Float,
        maxWidth: Float,
        maxHeight: Float
    ) {
        val shadowOffset = max(0.65f, viewport.unitsPerPixel)
        val weightOffset = max(0.75f, viewport.unitsPerPixel * 1.25f)
        drawText(
            text,
            centerX + shadowOffset,
            baselineY - shadowOffset,
            HOME_BRAND_SHADOW,
            fontScale,
            maxWidth,
            maxHeight,
            HOME_BRAND_ITALIC_SHEAR
        )
        drawText(text, centerX - weightOffset, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
        drawText(text, centerX + weightOffset, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
        drawText(text, centerX, baselineY, color, fontScale, maxWidth, maxHeight, HOME_BRAND_ITALIC_SHEAR)
    }

    fun drawHomeStatsPanel(
        bounds: UiBounds,
        personalBestLevel: Int?,
        starsEarned: Int,
        totalStars: Int
    ) {
        val radius = min(bounds.height * 0.22f, 20f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height, radius)
        shapes.color = HOME_PANEL_BORDER
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + 1.5f,
            bounds.bottom + 1.5f,
            bounds.width - 3f,
            bounds.height - 3f,
            radius - 1.5f,
            HOME_PANEL,
            HOME_PANEL_TOP
        )
        shapes.color = HOME_PANEL_HIGHLIGHT
        shapes.rect(bounds.left + radius, bounds.top - 2f, bounds.width - radius * 2f, 1.2f)
        shapes.color = HOME_PANEL_DIVIDER
        shapes.rect(
            bounds.left + bounds.width * 0.5f,
            bounds.bottom + bounds.height * 0.18f,
            1f,
            bounds.height * 0.64f
        )
        shapes.end()

        val iconSize = min(bounds.height * 0.52f, 36f)
        val iconY = bounds.bottom + (bounds.height - iconSize) / 2f
        drawFittedSprite(
            TROPHY_ICON_PATH,
            UiBounds(bounds.left + bounds.width * 0.055f, iconY, iconSize, iconSize)
        )
        drawFittedSprite(
            STAR_GOLD_PATH,
            UiBounds(bounds.left + bounds.width * 0.535f, iconY, iconSize, iconSize)
        )

        val leftCenter = bounds.left + bounds.width * 0.33f
        val rightCenter = bounds.left + bounds.width * 0.82f
        val labelY = bounds.bottom + bounds.height * 0.68f
        val valueY = bounds.bottom + bounds.height * 0.31f
        val groupWidth = bounds.width * 0.31f
        drawText("Personal Best", leftCenter, labelY, HOME_MUTED, scale * 0.68f, groupWidth)
        drawText(
            personalBestLevel?.let { "Level $it" } ?: "No record",
            leftCenter,
            valueY,
            HOME_GOLD,
            scale * 0.92f,
            groupWidth,
            bounds.height * 0.28f
        )
        drawText("Stars Earned", rightCenter, labelY, HOME_MUTED, scale * 0.68f, groupWidth)
        drawText(
            "$starsEarned / $totalStars",
            rightCenter,
            valueY,
            HOME_GOLD,
            scale * 0.92f,
            groupWidth,
            bounds.height * 0.28f
        )
    }

    fun drawHomePlayButton(bounds: UiBounds, pressed: Boolean = false) {
        val pressedBounds = homeImageButtonBounds(bounds, pressed)
        drawSpriteFit(HOME_PLAY_BUTTON_PATH, pressedBounds)
        drawHomePlayChevrons(pressedBounds)
    }

    fun drawHomeImageButton(bounds: UiBounds, path: String, pressed: Boolean = false) {
        drawSpriteFit(path, homeImageButtonBounds(bounds, pressed))
    }

    fun drawHomeHudImageButton(bounds: UiBounds, path: String, pressed: Boolean = false) {
        drawSprite(path, homeImageButtonBounds(bounds, pressed))
    }

    private fun homeImageButtonBounds(bounds: UiBounds, pressed: Boolean): UiBounds {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        return UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
    }

    fun drawCoinBalanceButton(bounds: UiBounds, pressed: Boolean = false) {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        val bounds = UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
        val radius = min(bounds.height / 2f, bounds.width / 2f)
        val glow = max(1f, bounds.height * 0.025f)
        val rim = max(1.5f, bounds.height * 0.035f)
        val faceInset = rim + 1f

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_HUD_CYAN_GLOW
        fillHomeRoundRect(
            bounds.left - glow,
            bounds.bottom - glow,
            bounds.width + glow * 2f,
            bounds.height + glow * 2f,
            radius + glow
        )
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(
            bounds.left,
            bounds.bottom - if (pressed) 1f else 3f,
            bounds.width,
            bounds.height,
            radius
        )
        shapes.color = HOME_BLUE_BORDER
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + faceInset,
            bounds.bottom + faceInset,
            bounds.width - faceInset * 2f,
            bounds.height - faceInset * 2f,
            radius - faceInset,
            HOME_BLUE_FACE,
            if (pressed) HOME_BLUE_PRESSED else HOME_BLUE_HIGHLIGHT
        )
        shapes.color = HOME_HUD_WALLET_GLOSS
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.08f,
            bounds.bottom + bounds.height * 0.72f,
            bounds.width * 0.84f,
            bounds.height * 0.07f,
            bounds.height * 0.06f
        )
        shapes.end()
    }

    fun drawHomeHudButton(bounds: UiBounds, style: UiHomeButtonStyle, pressed: Boolean = false) {
        require(style == UiHomeButtonStyle.BLUE || style == UiHomeButtonStyle.PURPLE)
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        val button = UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
        val awardsStyle = style == UiHomeButtonStyle.PURPLE
        val radius = min(button.height * 0.24f, button.width * 0.20f)
        val glow = max(1f, button.height * 0.025f)
        val outerRim = max(1.5f, button.height * 0.04f)
        val faceInset = outerRim + 1f
        val glowColor = if (awardsStyle) HOME_HUD_PURPLE_GLOW else HOME_HUD_CYAN_GLOW
        val outerColor = if (awardsStyle) HOME_PURPLE_BORDER else HOME_BLUE_BORDER
        val faceTop = if (awardsStyle) HOME_PURPLE_HIGHLIGHT else HOME_BLUE_HIGHLIGHT
        val faceBottom = when {
            awardsStyle && pressed -> HOME_PURPLE_PRESSED
            pressed -> HOME_BLUE_PRESSED
            awardsStyle -> HOME_PURPLE_FACE
            else -> HOME_BLUE_FACE
        }
        val glossColor = if (awardsStyle) HOME_HUD_PURPLE_GLOSS else HOME_HUD_BLUE_GLOSS

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = glowColor
        fillHomeRoundRect(
            button.left - glow * 0.55f,
            button.bottom - glow * 0.3f,
            button.width + glow * 1.1f,
            button.height + glow * 0.7f,
            radius + glow * 0.55f
        )
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(
            button.left,
            button.bottom - max(2f, button.height * 0.045f),
            button.width,
            button.height,
            radius
        )
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(button.left, button.bottom, button.width, button.height, radius)
        shapes.color = outerColor
        fillHomeRoundRect(
            button.left + 1.5f,
            button.bottom + 1.5f,
            button.width - 3f,
            button.height - 3f,
            max(1f, radius - 1.5f)
        )
        fillHomeGradientRoundRect(
            button.left + faceInset,
            button.bottom + faceInset,
            button.width - faceInset * 2f,
            button.height - faceInset * 2f,
            max(1f, radius - faceInset),
            faceBottom,
            faceTop
        )
        shapes.color = glossColor
        fillHomeRoundRect(
            button.left + button.width * 0.09f,
            button.bottom + button.height * 0.86f,
            button.width * 0.82f,
            max(1f, button.height * 0.018f),
            max(1f, radius * 0.35f)
        )
        shapes.end()
    }

    fun drawHomeHudText(
        text: String,
        bounds: UiBounds,
        fontScaleFactor: Float,
        baselineRatio: Float = 0.48f,
        italic: Boolean = false
    ) {
        val centerX = bounds.left + bounds.width / 2f
        val baselineY = bounds.bottom + bounds.height * baselineRatio
        val textScale = scale * fontScaleFactor
        val shear = if (italic) HOME_ACTION_ITALIC_SHEAR else 0f
        drawText(
            text,
            centerX + 1.2f,
            baselineY - 1.8f,
            HOME_BUTTON_TEXT_SHADOW,
            textScale,
            bounds.width,
            bounds.height,
            italicShear = shear,
            bold = true
        )
        drawText(
            text,
            centerX,
            baselineY,
            Color.WHITE,
            textScale,
            bounds.width,
            bounds.height,
            italicShear = shear,
            bold = true
        )
    }

    fun drawHomeHudNotification(bounds: UiBounds) {
        val diameter = min(min(bounds.width, bounds.height), 28f)
        val radius = diameter * 0.5f
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        shapes.circle(
            centerX + radius * 0.12f,
            centerY - radius * 0.18f,
            radius * 1.08f,
            HOME_ROUNDED_CORNER_SEGMENTS
        )
        shapes.color = HOME_HUD_BADGE_RIM
        shapes.circle(centerX, centerY, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.color = HOME_HUD_BADGE_RED
        shapes.circle(centerX, centerY, radius * 0.82f, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.color = HOME_HUD_BADGE_GLOSS
        shapes.circle(
            centerX - radius * 0.27f,
            centerY + radius * 0.30f,
            radius * 0.22f,
            HOME_ROUNDED_CORNER_SEGMENTS
        )
        shapes.end()
    }

    fun drawPauseBoosterButton(bounds: UiBounds, pressed: Boolean = false) {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        val button = UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
        drawFittedSpriteExact(PAUSE_BOOSTERS_BUTTON_PATH, button, pressed)
        val iconSize = min(button.height * 0.72f, button.width * 0.18f)
        val iconLeft = button.left + button.width * 0.13f
        val iconBottom = button.bottom + (button.height - iconSize) / 2f
        val glyphInset = iconSize * 0.13f
        drawHomeGlyph(
            UiBounds(
                iconLeft + glyphInset,
                iconBottom + glyphInset,
                iconSize - glyphInset * 2f,
                iconSize - glyphInset * 2f
            ),
            UiHomeGlyph.GAMES
        )
        val labelLeft = iconLeft + iconSize + button.width * 0.035f
        val labelRight = button.right - button.width * 0.04f
        val labelCenterX = (labelLeft + labelRight) / 2f
        val labelCenterY = button.bottom + button.height * 0.49f
        val labelWidth = labelRight - labelLeft
        val labelHeight = button.height * 0.58f
        drawText(
            "BOOSTERS",
            labelCenterX + 1.2f,
            labelCenterY - 1.5f,
            HOME_BUTTON_TEXT_SHADOW,
            scale * 1.04f,
            labelWidth,
            labelHeight,
            bold = true
        )
        drawText(
            "BOOSTERS",
            labelCenterX,
            labelCenterY,
            Color.WHITE,
            scale * 1.04f,
            labelWidth,
            labelHeight,
            bold = true
        )
    }

    fun drawHomeButton(
        bounds: UiBounds,
        label: String,
        style: UiHomeButtonStyle,
        glyph: UiHomeGlyph? = null,
        pressed: Boolean = false,
        compact: Boolean = false
    ) {
        val configuredBounds = configuredButtonBounds(bounds)
        val pressScale = if (pressed) 0.97f else 1f
        val bounds = UiBounds(
            configuredBounds.left + configuredBounds.width * (1f - pressScale) / 2f,
            configuredBounds.bottom + configuredBounds.height * (1f - pressScale) / 2f,
            configuredBounds.width * pressScale,
            configuredBounds.height * pressScale
        )
        val radius = when {
            compact -> min(bounds.height * 0.27f, 22f)
            style == UiHomeButtonStyle.METALLIC -> min(bounds.height * 0.2f, 24f)
            else -> min(bounds.height * 0.36f, 24f)
        }
        val border: Color
        val face: Color
        val pressedFace: Color
        val highlight: Color
        val gradientTop: Color
        val textColor: Color
        when (style) {
            UiHomeButtonStyle.BLUE -> {
                border = HOME_BLUE_BORDER
                face = HOME_BLUE_FACE
                pressedFace = HOME_BLUE_PRESSED
                highlight = HOME_BLUE_HIGHLIGHT
                gradientTop = highlight
                textColor = Color.WHITE
            }
            UiHomeButtonStyle.PURPLE -> {
                border = HOME_PURPLE_BORDER
                face = HOME_PURPLE_FACE
                pressedFace = HOME_PURPLE_PRESSED
                highlight = HOME_PURPLE_HIGHLIGHT
                gradientTop = highlight
                textColor = Color.WHITE
            }
            UiHomeButtonStyle.METALLIC -> {
                border = HOME_METAL_BORDER
                face = HOME_METAL_FACE
                pressedFace = HOME_METAL_PRESSED
                highlight = HOME_METAL_HIGHLIGHT
                gradientTop = HOME_METAL_TOP_FACE
                textColor = Color.WHITE
            }
        }

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = HOME_SHADOW
        fillHomeRoundRect(bounds.left, bounds.bottom - if (pressed) 1f else 3f, bounds.width, bounds.height, radius)
        shapes.color = border
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        val inset = 2f
        if (pressed) {
            shapes.color = pressedFace
            fillHomeRoundRect(
                bounds.left + inset,
                bounds.bottom + inset,
                bounds.width - inset * 2f,
                bounds.height - inset * 2f,
                max(1f, radius - inset)
            )
        } else {
            fillHomeGradientRoundRect(
                bounds.left + inset,
                bounds.bottom + inset,
                bounds.width - inset * 2f,
                bounds.height - inset * 2f,
                max(1f, radius - inset),
                face,
                gradientTop
            )
        }
        shapes.color = highlight
        fillHomeRoundRect(
            bounds.left + bounds.width * 0.07f,
            bounds.bottom + bounds.height * 0.78f,
            bounds.width * 0.86f,
            max(1f, bounds.height * 0.045f),
            max(1f, radius * 0.35f)
        )
        shapes.end()

        glyph?.let {
            val iconSize = when {
                label.isBlank() -> min(bounds.width, bounds.height) * 0.58f
                compact -> min(bounds.height * 0.39f, bounds.width * 0.38f)
                else -> min(bounds.height * 0.46f, bounds.width * 0.22f)
            }
            val iconBounds = if (compact) {
                UiBounds(
                    bounds.left + (bounds.width - iconSize) / 2f,
                    bounds.bottom + bounds.height * 0.52f,
                    iconSize,
                    iconSize
                )
            } else if (label.isBlank()) {
                UiBounds(
                    bounds.left + (bounds.width - iconSize) / 2f,
                    bounds.bottom + (bounds.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                )
            } else {
                UiBounds(
                    bounds.left + bounds.width * 0.12f,
                    bounds.bottom + (bounds.height - iconSize) / 2f,
                    iconSize,
                    iconSize
                )
            }
            drawHomeGlyph(iconBounds, it)
        }
        if (label.isNotBlank()) {
            val labelCenter = bounds.left + bounds.width * when {
                compact || glyph == null -> 0.5f
                else -> 0.66f
            }
            val labelY = bounds.bottom + if (compact) bounds.height * 0.17f else bounds.height * 0.45f
            val labelScale = scale * if (compact) 0.58f else 0.95f
            val labelWidth = bounds.width * when {
                compact -> 0.94f
                glyph == null -> 0.88f
                else -> 0.60f
            }
            val labelHeight = bounds.height * if (compact) 0.3f else 0.58f
            val textShadow = HOME_BUTTON_TEXT_SHADOW
            val labelShear = if (compact) 0f else HOME_ACTION_ITALIC_SHEAR
            drawText(
                label,
                labelCenter + 1.4f,
                labelY - 1.8f,
                textShadow,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
            drawText(
                label,
                labelCenter - 0.7f,
                labelY + 0.5f,
                textShadow,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
            drawText(
                label,
                labelCenter,
                labelY,
                textColor,
                labelScale,
                labelWidth,
                labelHeight,
                labelShear
            )
        }
    }

    fun drawDailyChallengePanel(
        bounds: UiBounds,
        goldBorder: Boolean = false,
        borderThickness: Float? = null
    ) {
        val radius = min(bounds.height * 0.28f, 24f)
        require(borderThickness == null || borderThickness > 0f)
        val borderWidth = borderThickness ?: max(6f, min(bounds.height * 0.065f, 12f))
        val outerInset = borderThickness?.div(3f) ?: 2f
        val middleInset = borderThickness?.times(2f / 3f) ?: 5f
        val innerInset = borderThickness ?: 8f
        val gold = goldBorder
        val outerBottom = Color.valueOf(if (gold) "8B3D08" else "005B80")
        val outerTop = Color.valueOf(if (gold) "FFD85B" else "A2F7FF")
        val rimBottom = Color.valueOf(if (gold) "D2760B" else "0788B2")
        val rimTop = Color.valueOf(if (gold) "FFF7B7" else "E4FFFF")
        val innerBottom = Color.valueOf(if (gold) "F2A41B" else "11C7EB")
        val innerTop = Color.valueOf(if (gold) "FFF1A1" else "8AF2FF")
        val faceBottom = Color.valueOf(if (gold) "06264F" else "062A55")
        val faceTop = Color.valueOf(if (gold) "124B7B" else "0B4770")
        val face = UiBounds(
            bounds.left + borderWidth,
            bounds.bottom + borderWidth,
            bounds.width - borderWidth * 2f,
            bounds.height - borderWidth * 2f
        )

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color.valueOf("04152B")
        fillHomeRoundRect(
            bounds.left,
            bounds.bottom - max(3f, bounds.height * 0.035f),
            bounds.width,
            bounds.height,
            radius
        )
        shapes.color = outerBottom
        fillHomeRoundRect(bounds.left, bounds.bottom, bounds.width, bounds.height, radius)
        fillHomeGradientRoundRect(
            bounds.left + outerInset,
            bounds.bottom + outerInset,
            bounds.width - outerInset * 2f,
            bounds.height - outerInset * 2f,
            max(1f, radius - outerInset),
            outerBottom,
            outerTop
        )
        fillHomeGradientRoundRect(
            bounds.left + middleInset,
            bounds.bottom + middleInset,
            bounds.width - middleInset * 2f,
            bounds.height - middleInset * 2f,
            max(1f, radius - middleInset),
            rimBottom,
            rimTop
        )
        fillHomeGradientRoundRect(
            bounds.left + innerInset,
            bounds.bottom + innerInset,
            bounds.width - innerInset * 2f,
            bounds.height - innerInset * 2f,
            max(1f, radius - innerInset),
            innerBottom,
            innerTop
        )
        fillHomeGradientRoundRect(
            face.left,
            face.bottom,
            face.width,
            face.height,
            max(1f, radius - borderWidth),
            faceBottom,
            faceTop
        )
        shapes.end()
    }

    private fun drawHomePlayChevrons(bounds: UiBounds) {
        val availableSideSpace = min(bounds.left, viewport.worldWidth - bounds.right).coerceAtLeast(0f)
        if (availableSideSpace <= 0f) return
        val sideGap = min(max(3f, bounds.width * 0.025f), availableSideSpace * 0.1f)
        val arrowWidth = min(bounds.height * 0.42f, (availableSideSpace - sideGap) * 0.76f)
        if (arrowWidth <= 0f) return
        val arrowHeight = arrowWidth * homePlayArrowRegion.regionHeight / homePlayArrowRegion.regionWidth
        val centerY = bounds.bottom + bounds.height / 2f
        val leftX = bounds.left - sideGap - arrowWidth
        val rightX = bounds.right + sideGap
        val cyclePhase = (homeAnimationElapsed % HOME_PLAY_CHEVRON_CYCLE_SECONDS) /
            HOME_PLAY_CHEVRON_CYCLE_SECONDS
        val easedProgress = cyclePhase * cyclePhase * cyclePhase *
            (cyclePhase * (cyclePhase * 6f - 15f) + 10f)
        val travel = min(arrowWidth * 0.3f, sideGap + arrowWidth * 0.1f)
        val alpha = sin(cyclePhase * Math.PI.toFloat()).coerceIn(0f, 1f)

        homePlayArrowTint.set(Color.WHITE)
        homePlayArrowTint.a = alpha
        batch.begin()
        batch.color = homePlayArrowTint
        batch.draw(
            homePlayArrowRegion,
            leftX + travel * easedProgress,
            centerY - arrowHeight / 2f,
            arrowWidth,
            arrowHeight
        )
        batch.draw(
            homePlayArrowMirroredRegion,
            rightX - travel * easedProgress,
            centerY - arrowHeight / 2f,
            arrowWidth,
            arrowHeight
        )
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawHomeIconButton(bounds: UiBounds, glyph: UiHomeGlyph, pressed: Boolean = false) {
        drawHomeButton(bounds, "", UiHomeButtonStyle.METALLIC, glyph, pressed)
    }

    private fun drawHomeGlyph(bounds: UiBounds, glyph: UiHomeGlyph) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val size = min(bounds.width, bounds.height)
        when (glyph) {
            UiHomeGlyph.HOME -> {
                val halfWidth = size * 0.38f
                val roofY = centerY + size * 0.08f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                shapes.triangle(
                    centerX - halfWidth,
                    roofY,
                    centerX + halfWidth,
                    roofY,
                    centerX,
                    centerY + size * 0.42f
                )
                shapes.rect(
                    centerX - halfWidth * 0.72f,
                    centerY - size * 0.36f,
                    halfWidth * 1.44f,
                    size * 0.45f
                )
                shapes.color = HOME_PURPLE_FACE
                shapes.rect(
                    centerX - size * 0.08f,
                    centerY - size * 0.36f,
                    size * 0.16f,
                    size * 0.22f
                )
                shapes.end()
            }
            UiHomeGlyph.INFO, UiHomeGlyph.ABOUT ->
                drawSettingsGlyph(bounds, UiSettingGlyph.ABOUT)
            UiHomeGlyph.SETTINGS -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = HOME_GOLD
                repeat(8) { index ->
                    val angle = Math.toRadians(index * 45.0)
                    shapes.circle(
                        centerX + kotlin.math.cos(angle).toFloat() * size * 0.32f,
                        centerY + kotlin.math.sin(angle).toFloat() * size * 0.32f,
                        size * 0.11f,
                        12
                    )
                }
                shapes.circle(centerX, centerY, size * 0.32f, 24)
                shapes.color = HOME_METAL_FACE
                shapes.circle(centerX, centerY, size * 0.13f, 20)
                shapes.end()
            }
            UiHomeGlyph.GRID -> {
                val cell = size * 0.34f
                val gap = size * 0.12f
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                repeat(2) { row ->
                    repeat(2) { column ->
                        fillHomeRoundRect(
                            centerX - cell - gap / 2f + column * (cell + gap),
                            centerY - cell - gap / 2f + row * (cell + gap),
                            cell,
                            cell,
                            size * 0.08f
                        )
                    }
                }
                shapes.end()
            }
            UiHomeGlyph.HELP -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                shapes.circle(centerX, centerY, size * 0.43f, 32)
                shapes.end()
                drawText("?", centerX, centerY - size * 0.08f, HOME_PURPLE_FACE, scale * 1.35f, size * 0.72f, size * 0.82f)
            }
            UiHomeGlyph.STAR -> drawFittedSprite(VICTORY_STAR_GOLD_PATH, bounds)
            UiHomeGlyph.GAMES -> {
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                shapes.color = Color.WHITE
                fillHomeRoundRect(
                    bounds.left + size * 0.1f,
                    centerY - size * 0.22f,
                    size * 0.8f,
                    size * 0.44f,
                    size * 0.19f
                )
                shapes.color = HOME_METAL_FACE
                shapes.rect(centerX - size * 0.25f, centerY - size * 0.045f, size * 0.3f, size * 0.09f)
                shapes.rect(centerX - size * 0.145f, centerY - size * 0.15f, size * 0.09f, size * 0.3f)
                shapes.color = HOME_BLUE_FACE
                shapes.circle(centerX + size * 0.22f, centerY + size * 0.08f, size * 0.055f, 12)
                shapes.circle(centerX + size * 0.34f, centerY - size * 0.08f, size * 0.055f, 12)
                shapes.end()
            }
            UiHomeGlyph.EXIT -> {
                val radius = size * 0.34f
                shapes.begin(ShapeRenderer.ShapeType.Line)
                shapes.color = Color.WHITE
                var previousX = centerX + kotlin.math.cos(Math.toRadians(135.0)).toFloat() * radius
                var previousY = centerY + kotlin.math.sin(Math.toRadians(135.0)).toFloat() * radius
                repeat(18) { index ->
                    val angle = Math.toRadians(135.0 + (index + 1) * 15.0)
                    val nextX = centerX + kotlin.math.cos(angle).toFloat() * radius
                    val nextY = centerY + kotlin.math.sin(angle).toFloat() * radius
                    shapes.line(previousX, previousY, nextX, nextY)
                    previousX = nextX
                    previousY = nextY
                }
                shapes.line(centerX, centerY + size * 0.05f, centerX, centerY + size * 0.44f)
                shapes.end()
            }
        }
    }

    private fun fillHomeRoundRect(x: Float, y: Float, width: Float, height: Float, requestedRadius: Float) {
        val radius = min(requestedRadius, min(width, height) / 2f).coerceAtLeast(0f)
        shapes.rect(x + radius, y, max(0f, width - radius * 2f), height)
        shapes.rect(x, y + radius, width, max(0f, height - radius * 2f))
        shapes.circle(x + radius, y + radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + width - radius, y + radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + width - radius, y + height - radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
        shapes.circle(x + radius, y + height - radius, radius, HOME_ROUNDED_CORNER_SEGMENTS)
    }

    private fun fillHomeSlantedRibbon(bounds: UiBounds, inset: Float, yOffset: Float) {
        val left = bounds.left + inset
        val bottom = bounds.bottom + inset + yOffset
        val width = bounds.width - inset * 2f
        val height = bounds.height - inset * 2f
        val slant = min(width * 0.13f, height * 0.44f)
        shapes.triangle(left + slant, bottom, left + width, bottom, left + width - slant, bottom + height)
        shapes.triangle(left + slant, bottom, left + width - slant, bottom + height, left, bottom + height)
    }

    private fun fillHomeGradientRoundRect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        requestedRadius: Float,
        bottomColor: Color,
        topColor: Color
    ) {
        val radius = min(requestedRadius, min(width, height) / 2f).coerceAtLeast(0f)
        val pixelHeight = height / viewport.unitsPerPixel.coerceAtLeast(0.01f)
        val steps = max(HOME_BUTTON_GRADIENT_STEPS, pixelHeight.toInt())
        val stripHeight = height / steps
        repeat(steps) { index ->
            val fraction = (index + 0.5f) / steps
            val edgeDistance = min(fraction * height, (1f - fraction) * height)
            val cornerDepth = (radius - edgeDistance).coerceAtLeast(0f)
            val inset = if (cornerDepth == 0f) {
                0f
            } else {
                radius - sqrt((radius * radius - cornerDepth * cornerDepth).coerceAtLeast(0f))
            }
            shapes.color.set(
                bottomColor.r + (topColor.r - bottomColor.r) * fraction,
                bottomColor.g + (topColor.g - bottomColor.g) * fraction,
                bottomColor.b + (topColor.b - bottomColor.b) * fraction,
                bottomColor.a + (topColor.a - bottomColor.a) * fraction
            )
            shapes.rect(
                x + inset,
                y + index * stripHeight,
                width - inset * 2f,
                stripHeight + 0.5f
            )
        }
    }

    fun drawModernLevelCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        pressed: Boolean = false
    ) {
        val bounds = configuredButtonBounds(bounds)
        val locked = state == LevelCardState.LOCKED
        val accent = when (state) {
            LevelCardState.CURRENT -> true
            LevelCardState.COMPLETED -> false
            LevelCardState.UNLOCKED -> false
            LevelCardState.LOCKED -> false
        }
        drawModernPanelRaw(bounds, fillAlpha = if (locked) 0.68f else 0.98f, accent = accent)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 2f, bounds.bottom + 2f, bounds.width - 4f, bounds.height - 4f),
                min(12f, bounds.height * 0.1f),
                MENU_PANEL_PRESSED
            )
        }
        val centerX = bounds.left + bounds.width / 2f
        val status = when (state) {
            LevelCardState.CURRENT -> "CURRENT"
            LevelCardState.COMPLETED -> "CLEARED"
            LevelCardState.UNLOCKED -> "READY"
            LevelCardState.LOCKED -> "LOCKED"
        }
        val numberColor = when (state) {
            LevelCardState.CURRENT -> MENU_ACCENT
            LevelCardState.COMPLETED -> MENU_SUCCESS
            LevelCardState.UNLOCKED -> MENU_TEXT
            LevelCardState.LOCKED -> MENU_MUTED
        }
        drawText(
            "LEVEL",
            centerX,
            bounds.bottom + bounds.height * 0.8f,
            MENU_MUTED,
            scale * 0.68f,
            bounds.width * 0.78f,
            bounds.height * 0.15f
        )
        drawText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            bounds.bottom + bounds.height * 0.5f,
            numberColor,
            scale * 1.5f,
            bounds.width * 0.82f,
            bounds.height * 0.38f
        )
        drawText(
            status,
            centerX,
            bounds.bottom + bounds.height * 0.29f,
            if (locked) MENU_MUTED else MENU_TEXT,
            scale * 0.62f,
            bounds.width * 0.8f,
            bounds.height * 0.14f
        )
        drawStars(
            stars,
            centerX,
            bounds.bottom + bounds.height * 0.12f,
            min(bounds.height * 0.15f, 22f),
            bounds.width * 0.82f,
            muted = locked
        )
    }

    fun drawLevelSelectCard(
        bounds: UiBounds,
        levelNumber: Int,
        stars: Int,
        state: LevelCardState,
        glowAlpha: Float,
        pressed: Boolean = false,
        recommended: Boolean = false,
        difficultyLabel: String? = null
    ) {
        val locked = state == LevelCardState.LOCKED
        val cardPath = "ui/level-select/tile-background-tight.png"
        queueLevelSelectBackgroundSprite(cardPath, bounds, pressed = pressed)
        if (state == LevelCardState.CURRENT) {
            levelSelectPulseTint.a = glowAlpha * 0.35f
            queueLevelSelectBackgroundSprite(cardPath, bounds, tint = levelSelectPulseTint)
        }
        val faceInsetX = bounds.width * 0.08f
        val faceInsetY = bounds.height * 0.08f
        val faceBounds = UiBounds(
            bounds.left + faceInsetX,
            bounds.bottom + faceInsetY,
            bounds.width - faceInsetX * 2f,
            bounds.height - faceInsetY * 2f
        )
        val faceColor = when (state) {
            LevelCardState.CURRENT -> LEVEL_SELECT_CURRENT_FACE
            LevelCardState.COMPLETED, LevelCardState.UNLOCKED -> LEVEL_SELECT_COMPLETE_FACE
            LevelCardState.LOCKED -> LEVEL_SELECT_LOCKED_FACE
        }
        queueLevelSelectRoundedRect(faceBounds, faceBounds.height * 0.08f, faceColor)
        val centerX = bounds.left + bounds.width / 2f
        queueLevelSelectText(
            levelNumber.toString().padStart(2, '0'),
            centerX,
            bounds.bottom + bounds.height * 0.79f,
            Color.WHITE,
            scale * 1.20f,
            bounds.width * 0.68f,
            bounds.height * 0.28f
        )
        difficultyLabel?.let {
            queueLevelSelectText(
                it,
                centerX,
                bounds.bottom + bounds.height * 0.56f,
                Color.valueOf("E1EBF7"),
                scale * 0.62f,
                bounds.width * 0.90f,
                bounds.height * 0.10f,
            )
        }
        if (recommended) {
            val badgeWidth = bounds.width * 0.34f
            val badgeHeight = bounds.height * 0.15f
            val badge = UiBounds(
                bounds.right - badgeWidth - bounds.width * 0.045f,
                bounds.top - badgeHeight - bounds.height * 0.07f,
                badgeWidth,
                badgeHeight
            )
            val badgeRadius = badgeHeight * 0.38f
            queueLevelSelectRoundedRect(
                UiBounds(badge.left, badge.bottom - bounds.height * 0.01f, badge.width, badge.height),
                badgeRadius,
                Color.valueOf("A66A12")
            )
            queueLevelSelectRoundedRect(badge, badgeRadius, Color.valueOf("FFD34A"))
            queueLevelSelectText(
                "NEXT",
                badge.left + badge.width / 2f,
                badge.bottom + badge.height * 0.50f,
                Color.valueOf("56390B"),
                scale * 0.50f,
                badge.width * 0.92f,
                badge.height * 0.84f
            )
        }
        if (locked) {
            queueLevelSelectSprite(
                "ui/level-select/lock-tight.png",
                UiBounds(
                    centerX - bounds.width * 0.135f,
                    bounds.bottom + bounds.height * 0.08f,
                    bounds.width * 0.27f,
                    bounds.height * 0.26f
                )
            )
        } else {
            val starSize = min(bounds.width * 0.23f, bounds.height * 0.28f)
            val starGap = starSize * 0.14f
            val starsWidth = starSize * 3f + starGap * 2f
            val firstStarX = centerX - starsWidth / 2f
            repeat(3) { starIndex ->
                val starPath = if (starIndex < stars) {
                    "ui/level-select/star-full-tight.png"
                } else {
                    "ui/level-select/star-empty-tight.png"
                }
                queueLevelSelectSprite(
                    starPath,
                    UiBounds(
                        firstStarX + starIndex * (starSize + starGap),
                        bounds.bottom + bounds.height * 0.08f,
                        starSize,
                        starSize
                    )
                )
            }
        }

    }

    fun flushLevelSelectCardLayers() {
        drawQueuedLevelSelectSprites(levelSelectBackgroundSprites, levelSelectBackgroundSpriteCount)
        levelSelectBackgroundSpriteCount = 0

        if (levelSelectRoundedRectCount > 0) {
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            for (index in 0 until levelSelectRoundedRectCount) {
                val command = levelSelectRoundedRects[index]
                shapes.color = command.color
                drawRoundedRectGeometry(
                    command.left,
                    command.bottom,
                    command.width,
                    command.height,
                    command.radius
                )
            }
            shapes.end()
            levelSelectRoundedRectCount = 0
        }

        drawQueuedLevelSelectSprites(levelSelectSprites, levelSelectSpriteCount)
        levelSelectSpriteCount = 0
    }

    fun flushLevelSelectText() {
        if (levelSelectTextCount > 0) {
            val oldScaleX = font.data.scaleX
            val oldScaleY = font.data.scaleY
            val oldColor = font.color.cpy()
            val config = developerConfig
            val uiScale = uiSettings.settings.uiScale
            batch.begin()
            for (index in 0 until levelSelectTextCount) {
                val command = levelSelectTexts[index]
                val effectiveScale = command.fontScale * uiScale * (config?.fontScale ?: 1f)
                font.data.setScale(GameFont.atlasScale(effectiveScale))
                glyphs.setText(font, command.text)
                val heightLimit = if (command.maxHeight == Float.MAX_VALUE) {
                    max(viewport.worldHeight * 0.08f, 16f)
                } else {
                    command.maxHeight
                }
                val fit = textFitScale(
                    glyphs.width,
                    glyphs.height,
                    command.maxWidth,
                    heightLimit
                )
                if (fit < 1f) {
                    font.data.setScale(GameFont.atlasScale(effectiveScale * fit))
                    glyphs.setText(font, command.text)
                }
                val containerWidth = command.maxWidth
                    .takeIf { it.isFinite() && it < Float.MAX_VALUE } ?: glyphs.width
                val textX = when {
                    command.leftAligned ->
                        command.centerX - containerWidth / 2f
                    command.rightAligned ->
                        command.centerX + containerWidth / 2f - glyphs.width
                    config?.textAlignment == DeveloperTextAlignment.LEFT ->
                        command.centerX - containerWidth / 2f
                    config?.textAlignment == DeveloperTextAlignment.RIGHT ->
                        command.centerX + containerWidth / 2f - glyphs.width
                    else ->
                        command.centerX - glyphs.width / 2f
                }
                val x = GameFont.snapToPixel(textX, viewport.unitsPerPixel)
                val y = GameFont.snapToPixel(command.baselineY, viewport.unitsPerPixel)
                if (command.italicShear != 0f) {
                    savedTextTransform.set(batch.transformMatrix)
                    italicTextTransform.set(savedTextTransform)
                    val transformValues = italicTextTransform.`val`
                    transformValues[Matrix4.M01] += command.italicShear
                    transformValues[Matrix4.M03] -= command.italicShear * y
                    batch.setTransformMatrix(italicTextTransform)
                }
                font.color = command.color
                if (command.bold) {
                    val weightOffset = viewport.unitsPerPixel * command.boldOffsetPixels
                    font.draw(batch, command.text, x - weightOffset, y)
                    font.draw(batch, command.text, x + weightOffset, y)
                }
                font.draw(batch, command.text, x, y)
                if (command.italicShear != 0f) {
                    batch.setTransformMatrix(savedTextTransform)
                }
            }
            endBatch()
            font.color = oldColor
            font.data.setScale(oldScaleX, oldScaleY)
            levelSelectTextCount = 0
        }
    }

    fun queueLevelSelectBackgroundSprite(
        path: String,
        bounds: UiBounds,
        pressed: Boolean = false,
        tint: Color = Color.WHITE
    ) {
        queueLevelSelectSprite(
            levelSelectBackgroundSprites,
            path,
            bounds,
            if (pressed) PRESSED_ICON_TINT else tint
        )
    }

    fun queueLevelSelectForegroundSprite(
        path: String,
        bounds: UiBounds,
        tint: Color = Color.WHITE
    ) {
        queueLevelSelectSprite(levelSelectSprites, path, bounds, tint)
    }

    private fun queueLevelSelectRoundedRect(bounds: UiBounds, radius: Float, color: Color) {
        if (levelSelectRoundedRectCount == levelSelectRoundedRects.size) {
            levelSelectRoundedRects += LevelSelectRoundedRectCommand()
        }
        val command = levelSelectRoundedRects[levelSelectRoundedRectCount++]
        command.left = bounds.left
        command.bottom = bounds.bottom
        command.width = bounds.width
        command.height = bounds.height
        command.radius = radius
        command.color.set(color)
    }

    private fun queueLevelSelectSprite(path: String, bounds: UiBounds) {
        queueLevelSelectSprite(levelSelectSprites, path, bounds, Color.WHITE)
    }

    private fun queueLevelSelectSprite(
        commands: MutableList<LevelSelectSpriteCommand>,
        path: String,
        bounds: UiBounds,
        tint: Color
    ) {
        val commandCount = if (commands === levelSelectBackgroundSprites) {
            levelSelectBackgroundSpriteCount
        } else {
            levelSelectSpriteCount
        }
        if (commandCount == commands.size) {
            commands += LevelSelectSpriteCommand()
        }
        val command = commands[commandCount]
        if (commands === levelSelectBackgroundSprites) {
            levelSelectBackgroundSpriteCount++
        } else {
            levelSelectSpriteCount++
        }
        command.path = path
        command.left = bounds.left
        command.bottom = bounds.bottom
        command.width = bounds.width
        command.height = bounds.height
        command.tint.set(tint)
    }

    private fun drawQueuedLevelSelectSprites(
        commands: List<LevelSelectSpriteCommand>,
        commandCount: Int
    ) {
        if (commandCount == 0) return
        batch.begin()
        for (index in 0 until commandCount) {
            val command = commands[index]
            val texture = textures[command.path]
                ?: error("No loaded UI texture is mapped to '${command.path}'.")
            batch.color = command.tint
            drawTextureFit(
                texture,
                UiBounds(command.left, command.bottom, command.width, command.height)
            )
        }
        batch.color = Color.WHITE
        endBatch()
    }

    fun queueLevelSelectText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color,
        fontScale: Float,
        maxWidth: Float,
        maxHeight: Float,
        italicShear: Float = 0f,
        bold: Boolean = false,
        leftAligned: Boolean = false,
        rightAligned: Boolean = false,
        boldOffsetPixels: Float = 1.2f
    ) {
        if (levelSelectTextCount == levelSelectTexts.size) {
            levelSelectTexts += LevelSelectTextCommand()
        }
        val command = levelSelectTexts[levelSelectTextCount++]
        command.text = text
        command.centerX = centerX
        command.baselineY = baselineY
        command.color.set(color)
        command.fontScale = fontScale
        command.maxWidth = maxWidth
        command.maxHeight = maxHeight
        command.italicShear = italicShear
        command.bold = bold
        command.leftAligned = leftAligned
        command.rightAligned = rightAligned
        command.boldOffsetPixels = boldOffsetPixels
    }

    private fun drawRoundedRectGeometry(
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        requestedRadius: Float
    ) {
        val radius = min(requestedRadius, min(width, height) / 2f).coerceAtLeast(0f)
        shapes.rect(left + radius, bottom, max(0f, width - radius * 2f), height)
        shapes.rect(left, bottom + radius, width, max(0f, height - radius * 2f))
        shapes.circle(left + radius, bottom + radius, radius, 24)
        shapes.circle(left + width - radius, bottom + radius, radius, 24)
        shapes.circle(left + width - radius, bottom + height - radius, radius, 24)
        shapes.circle(left + radius, bottom + height - radius, radius, 24)
    }

    fun drawLevelSelectPanel(bounds: UiBounds) {
        drawNinePatch(levelSelectPanelPatch, bounds, Color.WHITE)
    }

    fun drawModernSwitch(bounds: UiBounds, enabled: Boolean, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val trackWidth = min(bounds.width * 0.78f, bounds.height * 1.15f)
        val trackHeight = min(bounds.height * 0.62f, trackWidth * 0.58f)
        val track = UiBounds(
            bounds.left + (bounds.width - trackWidth) / 2f,
            bounds.bottom + (bounds.height - trackHeight) / 2f,
            trackWidth,
            trackHeight
        )
        fillRoundRect(
            track,
            trackHeight / 2f,
            if (enabled) developerConfig?.buttonColor?.let(Color::valueOf) ?: MENU_ACCENT else MENU_TRACK
        )
        val knobRadius = trackHeight * 0.36f
        val knobX = if (enabled) track.right - knobRadius * 1.45f else track.left + knobRadius * 1.45f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = MENU_SHADOW
        shapes.circle(knobX, track.bottom + trackHeight / 2f - 1f, knobRadius)
        shapes.color = if (pressed) MENU_PANEL_PRESSED else MENU_PANEL
        shapes.circle(knobX, track.bottom + trackHeight / 2f, knobRadius)
        shapes.end()
    }

    fun drawModernSlider(bounds: UiBounds, value: Float, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(track, bounds.height / 2f, MENU_TRACK)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                developerConfig?.buttonColor?.let(Color::valueOf) ?: MENU_ACCENT
            )
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = MENU_SHADOW
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * if (pressed) 1.05f else 0.9f,
            24
        )
        shapes.color = MENU_PANEL
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * 0.62f,
            24
        )
        shapes.end()
    }

    fun drawSettingsSlider(
        bounds: UiBounds,
        value: Float,
        pressed: Boolean = false,
        enabled: Boolean = true,
        accessibilityLabel: String? = null
    ) {
        accessibilityLabel?.let { registerAccessibleSlider(it, bounds, value) }
        val bounds = configuredButtonBounds(bounds)
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(
            track,
            bounds.height / 2f,
            if (enabled) SETTINGS_SLIDER_TRACK else SETTINGS_SLIDER_DISABLED_TRACK
        )
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                if (enabled) SETTINGS_SLIDER_FILL else SETTINGS_SLIDER_DISABLED_FILL
            )
        }
        val thumbX = track.left + fillWidth
        val thumbY = bounds.bottom + bounds.height / 2f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = SETTINGS_SLIDER_SHADOW
        shapes.circle(thumbX, thumbY, bounds.height * if (pressed) 1.08f else 0.96f, 24)
        shapes.color = if (enabled) SETTINGS_SLIDER_RIM else SETTINGS_SLIDER_DISABLED_RIM
        shapes.circle(thumbX, thumbY, bounds.height * 0.78f, 24)
        shapes.color = if (enabled) SETTINGS_SLIDER_THUMB else SETTINGS_SLIDER_DISABLED_THUMB
        shapes.circle(thumbX, thumbY, bounds.height * 0.58f, 24)
        shapes.end()
    }

    fun drawModernActionRow(bounds: UiBounds, label: String, pressed: Boolean = false) {
        val bounds = configuredButtonBounds(bounds)
        drawModernPanelRaw(bounds, fillAlpha = if (pressed) 1f else 0.94f)
        if (pressed) {
            fillRoundRect(
                UiBounds(bounds.left + 1.5f, bounds.bottom + 1.5f, bounds.width - 3f, bounds.height - 3f),
                min(12f, bounds.height * 0.16f),
                MENU_PANEL_PRESSED
            )
        }
        val centerY = bounds.bottom + bounds.height * 0.43f
        drawText(
            label,
            bounds.left + bounds.width * 0.42f,
            centerY,
            MENU_TEXT,
            scale * 0.84f,
            bounds.width * 0.66f
        )
        drawText(
            ">",
            bounds.right - bounds.width * 0.1f,
            centerY,
            MENU_ACCENT,
            scale * 0.95f,
            bounds.width * 0.12f
        )
    }

    fun drawScrim(alpha: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0.01f, 0.035f, 0.07f, alpha.coerceIn(0f, 1f))
        shapes.rect(0f, 0f, viewport.worldWidth, viewport.worldHeight)
        shapes.end()
    }

    fun drawPaperPanel(bounds: UiBounds) {
        drawPanel(bounds)
    }

    fun drawCarSprite(path: String, bounds: UiBounds) {
        val texture = carTextures[path] ?: error("No loaded car texture is mapped to '$path'.")
        batch.begin()
        drawTextureFit(texture, bounds)
        endBatch()
    }

    fun drawSlider(bounds: UiBounds, value: Float, pressed: Boolean = false) {
        val radius = bounds.height * 1.2f
        val track = UiBounds(
            bounds.left + radius,
            bounds.bottom,
            (bounds.width - radius * 2f).coerceAtLeast(0f),
            bounds.height
        )
        val fillWidth = track.width * value.coerceIn(0f, 1f)
        fillRoundRect(track, bounds.height / 2f, BUTTON_SHADOW)
        if (fillWidth > 0f) {
            fillRoundRect(
                UiBounds(track.left, bounds.bottom, fillWidth, bounds.height),
                bounds.height / 2f,
                GREEN_FACE
            )
        }
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON_SHADOW
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * if (pressed) 1.05f else 0.9f,
            24
        )
        shapes.color = Color.WHITE
        shapes.circle(
            track.left + fillWidth,
            bounds.bottom + bounds.height / 2f,
            bounds.height * 0.62f,
            24
        )
        shapes.end()
    }

    fun drawText(
        text: String,
        centerX: Float,
        baselineY: Float,
        color: Color = MENU_TEXT,
        fontScale: Float = scale,
        maxWidth: Float = Float.MAX_VALUE,
        maxHeight: Float = Float.MAX_VALUE,
        italicShear: Float = 0f,
        bold: Boolean = false,
        leftAligned: Boolean = false,
        rightAligned: Boolean = false,
        boldOffsetPixels: Float = 1.2f,
        centerAligned: Boolean = false
    ) {
        val oldX = font.data.scaleX
        val oldY = font.data.scaleY
        val config = developerConfig
        val effectiveScale = fontScale * uiSettings.settings.uiScale * (config?.fontScale ?: 1f)
        font.data.setScale(GameFont.atlasScale(effectiveScale))
        glyphs.setText(font, text)
        val heightLimit = if (maxHeight == Float.MAX_VALUE) max(viewport.worldHeight * 0.08f, 16f) else maxHeight
        val fit = textFitScale(glyphs.width, glyphs.height, maxWidth, heightLimit)
        if (fit < 1f) {
            font.data.setScale(GameFont.atlasScale(effectiveScale * fit))
            glyphs.setText(font, text)
        }
        val containerWidth = maxWidth.takeIf { it.isFinite() && it < Float.MAX_VALUE } ?: glyphs.width
        val textX = when {
            leftAligned ->
                centerX - containerWidth / 2f
            rightAligned ->
                centerX + containerWidth / 2f - glyphs.width
            centerAligned ->
                centerX - glyphs.width / 2f
            config?.textAlignment == DeveloperTextAlignment.LEFT ->
                centerX - containerWidth / 2f
            config?.textAlignment == DeveloperTextAlignment.RIGHT ->
                centerX + containerWidth / 2f - glyphs.width
            else -> centerX - glyphs.width / 2f
        }
        val x = GameFont.snapToPixel(textX, viewport.unitsPerPixel)
        val y = GameFont.snapToPixel(baselineY, viewport.unitsPerPixel)
        if (italicShear != 0f) {
            savedTextTransform.set(batch.transformMatrix)
            italicTextTransform.set(savedTextTransform)
            val transformValues = italicTextTransform.`val`
            transformValues[Matrix4.M01] += italicShear
            transformValues[Matrix4.M03] -= italicShear * y
            batch.setTransformMatrix(italicTextTransform)
        }
        batch.begin()
        font.color = color
        if (bold) {
            val weightOffset = viewport.unitsPerPixel * boldOffsetPixels
            font.draw(batch, text, x - weightOffset, y)
            font.draw(batch, text, x + weightOffset, y)
        }
        font.draw(batch, text, x, y)
        endBatch()
        if (italicShear != 0f) batch.setTransformMatrix(savedTextTransform)
        font.data.setScale(oldX, oldY)
    }

    fun drawTextCenteredInBounds(
        text: String,
        bounds: UiBounds,
        color: Color = MENU_TEXT,
        fontScale: Float = scale,
        maxWidth: Float = bounds.width,
        maxHeight: Float = bounds.height,
        bold: Boolean = false,
        leftAligned: Boolean = false,
        centerAligned: Boolean = false
    ) {
        val oldX = font.data.scaleX
        val oldY = font.data.scaleY
        val config = developerConfig
        val effectiveScale = fontScale * uiSettings.settings.uiScale * (config?.fontScale ?: 1f)
        font.data.setScale(GameFont.atlasScale(effectiveScale))
        glyphs.setText(font, text)
        val fit = textFitScale(glyphs.width, glyphs.height, maxWidth, maxHeight)
        if (fit < 1f) {
            font.data.setScale(GameFont.atlasScale(effectiveScale * fit))
        }
        val lineCount = text.count { it == '\n' } + 1
        val lineBaselineOffset = font.data.lineHeight * (lineCount - 1) / 2f
        font.data.setScale(oldX, oldY)
        drawText(
            text = text,
            centerX = bounds.left + bounds.width / 2f,
            baselineY = bounds.bottom + bounds.height * 0.65f + lineBaselineOffset,
            color = color,
            fontScale = fontScale,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            bold = bold,
            leftAligned = leftAligned,
            centerAligned = centerAligned
        )
    }

    fun drawSprite(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        batch.begin()
        batch.color = tint
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawSpriteRegion(
        path: String,
        bounds: UiBounds,
        sourceLeft: Float,
        sourceTop: Float,
        sourceWidth: Float,
        sourceHeight: Float,
        tint: Color = Color.WHITE
    ) {
        require(
            sourceLeft >= 0f && sourceTop >= 0f &&
                sourceWidth > 0f && sourceHeight > 0f &&
                sourceLeft + sourceWidth <= 1f && sourceTop + sourceHeight <= 1f
        )
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val u = sourceLeft
        val u2 = sourceLeft + sourceWidth
        val v = sourceTop + sourceHeight
        val v2 = sourceTop
        batch.begin()
        batch.color = tint
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height, u, v, u2, v2)
        batch.color = Color.WHITE
        endBatch()
    }

    private fun endBatch() {
        batch.end()
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun drawNinePatch(patch: NinePatch, bounds: UiBounds, tint: Color) {
        batch.begin()
        batch.color = tint
        patch.draw(batch, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        endBatch()
    }

    fun drawNinePatchSprite(
        path: String,
        bounds: UiBounds,
        leftInset: Int,
        rightInset: Int,
        topInset: Int,
        bottomInset: Int,
        tint: Color = Color.WHITE
    ) {
        require(leftInset >= 0 && rightInset >= 0 && topInset >= 0 && bottomInset >= 0)
        val key = "$path:$leftInset:$rightInset:$topInset:$bottomInset"
        val patch = customNinePatches.getOrPut(key) {
            val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
            require(leftInset + rightInset <= texture.width && topInset + bottomInset <= texture.height) {
                "Nine-patch insets exceed the dimensions of '$path'."
            }
            NinePatch(texture, leftInset, rightInset, topInset, bottomInset)
        }
        drawNinePatch(patch, bounds, tint)
    }

    fun configuredButtonBounds(bounds: UiBounds): UiBounds =
        developerConfig?.buttons?.apply(bounds) ?: bounds

    fun configuredPanelBounds(bounds: UiBounds): UiBounds =
        developerConfig?.panels?.apply(bounds) ?: bounds

    fun spacingScale(): Float = developerConfig?.spacingScale ?: 1f

    private fun configuredPanelColor(): Color? =
        developerConfig?.panelColor?.let(Color::valueOf)

    private fun drawSpriteFit(path: String, bounds: UiBounds, tint: Color = Color.WHITE) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = min(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * spriteScale
        val height = texture.height * spriteScale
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
        endBatch()
    }

    fun drawFittedSprite(path: String, box: UiBounds, pressed: Boolean = false) {
        val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
        val spriteScale = min(box.width / texture.width, box.height / texture.height) *
            uiSettings.settings.uiScale
        val width = texture.width * spriteScale
        val height = texture.height * spriteScale
        val spriteBounds = UiBounds(
            box.left + (box.width - width) / 2f,
            box.bottom + (box.height - height) / 2f,
            width,
            height
        )
        if (pressed) {
            batch.begin()
            batch.color = PRESSED_ICON_TINT
            batch.draw(texture, spriteBounds.left, spriteBounds.bottom, spriteBounds.width, spriteBounds.height)
            batch.color = Color.WHITE
            endBatch()
        } else {
            drawSprite(path, spriteBounds)
        }
    }

    fun drawFittedSpriteExact(
        path: String,
        bounds: UiBounds,
        pressed: Boolean = false,
        tint: Color = Color.WHITE
    ) {
        drawSpriteFit(path, bounds, if (pressed) PRESSED_ICON_TINT else tint)
    }

    fun drawAwardsNinePatch(path: String, bounds: UiBounds) {
        var patch = awardsNinePatches[path]
        if (patch == null) {
            val horizontalInset = when (path) {
                "ui/awards/achievement-row-blue.png",
                "ui/awards/achievement-row-gold.png" -> 18
                "ui/awards/progress-track.png" -> 12
                "ui/awards/value-pill.png" -> 18
                else -> error("Unsupported Awards nine-patch '$path'.")
            }
            val verticalInset = when (path) {
                "ui/awards/achievement-row-blue.png",
                "ui/awards/achievement-row-gold.png",
                "ui/awards/value-pill.png" -> 10
                "ui/awards/progress-track.png" -> 12
                else -> error("Unsupported Awards nine-patch '$path'.")
            }
            val texture = textures[path] ?: error("No loaded UI texture is mapped to '$path'.")
            patch = NinePatch(texture, horizontalInset, horizontalInset, verticalInset, verticalInset)
            awardsNinePatches[path] = patch
        }
        drawNinePatch(patch, bounds, Color.WHITE)
    }

    fun drawAwardsProgressBar(bounds: UiBounds, progress: Float) {
        drawAwardsNinePatch("ui/awards/progress-track.png", bounds)
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction <= 0f) return
        val fillWidth = max(bounds.height, bounds.width * fraction).coerceAtMost(bounds.width)
        drawSprite(
            "ui/awards/progress-fill.png",
            UiBounds(bounds.left, bounds.bottom, fillWidth, bounds.height)
        )
    }

    fun drawAwardsContainer(bounds: UiBounds) {
        val radius = min(bounds.height * 0.045f, 16f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 3f, bounds.width, bounds.height),
            radius,
            awardsPanelShadow
        )
        fillRoundRect(bounds, radius, awardsPanelBorder)
        val face = UiBounds(
            bounds.left + 2f,
            bounds.bottom + 2f,
            bounds.width - 4f,
            bounds.height - 4f
        )
        fillRoundRect(face, max(1f, radius - 2f), awardsPanelFace)
        fillRoundRect(
            UiBounds(
                face.left + 8f,
                face.top - 5f,
                face.width - 16f,
                2f
            ),
            1f,
            awardsPanelHighlight
        )
    }

    fun drawAwardsStatisticCard(bounds: UiBounds) {
        drawAwardsCard(
            bounds,
            awardsStatisticBorder,
            awardsStatisticFace,
            awardsStatisticHighlight
        )
    }

    fun drawAwardsAchievementCard(bounds: UiBounds, unlocked: Boolean) {
        drawAwardsCard(
            bounds,
            if (unlocked) awardsUnlockedBorder else awardsLockedBorder,
            if (unlocked) awardsUnlockedFace else awardsLockedFace,
            if (unlocked) awardsUnlockedHighlight else awardsLockedHighlight
        )
    }

    fun drawAwardsUnlockedPill(bounds: UiBounds) {
        val inset = min(1.5f, bounds.height * 0.08f)
        fillRoundRect(bounds, bounds.height / 2f, awardsUnlockedPillBorder)
        fillRoundRect(
            UiBounds(
                bounds.left + inset,
                bounds.bottom + inset,
                bounds.width - inset * 2f,
                bounds.height - inset * 2f
            ),
            bounds.height / 2f - inset,
            awardsUnlockedPillFace
        )
    }

    private fun drawAwardsCard(
        bounds: UiBounds,
        borderColor: Color,
        faceColor: Color,
        highlightColor: Color
    ) {
        val radius = min(bounds.height * 0.18f, 16f)
        fillRoundRect(
            UiBounds(bounds.left, bounds.bottom - 2f, bounds.width, bounds.height),
            radius,
            awardsCardShadow
        )
        fillRoundRect(bounds, radius, borderColor)
        val inset = min(2f, bounds.height * 0.04f)
        val face = UiBounds(
            bounds.left + inset,
            bounds.bottom + inset,
            bounds.width - inset * 2f,
            bounds.height - inset * 2f
        )
        fillRoundRect(face, max(1f, radius - inset), faceColor)
        fillRoundRect(
            UiBounds(
                face.left + radius * 0.6f,
                face.top - max(3f, face.height * 0.08f),
                face.width - radius * 1.2f,
                max(1f, face.height * 0.025f)
            ),
            1f,
            highlightColor
        )
    }

    fun drawTintedSprite(path: String, bounds: UiBounds, tint: Color) {
        drawSpriteFit(path, bounds, tint)
    }

    fun drawFittedSpriteIfLoaded(path: String, bounds: UiBounds): Boolean {
        if (textures[path] == null) return false
        drawSpriteFit(path, bounds)
        return true
    }

    fun drawCoverSpriteIfLoaded(path: String, alpha: Float = 1f): Boolean {
        val texture = textures[path] ?: return false
        val bounds = coverImageBounds(
            viewport.worldWidth,
            viewport.worldHeight,
            texture.width.toFloat(),
            texture.height.toFloat()
        )
        batch.begin()
        coverSpriteTint.set(Color.WHITE)
        coverSpriteTint.a = alpha.coerceIn(0f, 1f)
        batch.color = coverSpriteTint
        batch.draw(texture, bounds.left, bounds.bottom, bounds.width, bounds.height)
        batch.color = Color.WHITE
        endBatch()
        return true
    }

    fun drawStars(
        count: Int,
        centerX: Float,
        centerY: Float,
        size: Float,
        maxWidth: Float = Float.MAX_VALUE,
        muted: Boolean = false
    ) {
        val iconSize = min(size, maxWidth / 3f)
        val gold = textures[STAR_GOLD_PATH] ?: error("Missing star texture.")
        val outline = textures[STAR_OUTLINE_PATH] ?: error("Missing star texture.")
        val silver = textures[STAR_SILVER_PATH] ?: error("Missing silver star texture.")
        val gap = iconSize * 0.18f
        val width = iconSize * maxOf(gold.width.toFloat() / gold.height, outline.width.toFloat() / outline.height)
        val total = width * 3f + gap * 2f
        repeat(3) { index ->
            val path = when {
                index < count -> STAR_GOLD_PATH
                muted -> STAR_SILVER_PATH
                else -> STAR_OUTLINE_PATH
            }
            drawFittedSprite(
                path,
                UiBounds(centerX - total / 2f + index * (width + gap), centerY - iconSize / 2f, width, iconSize)
            )
        }
    }

    fun dispose() {
        victoryConfetti.reset()
        batch.dispose()
        shapes.dispose()
        font.dispose()
    }

    private fun scaledBounds(bounds: UiBounds, scale: Float): UiBounds {
        val width = bounds.width * scale
        val height = bounds.height * scale
        return UiBounds(
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
    }

    private fun drawVictoryCannon(
        renderer: ShapeRenderer,
        anchorX: Float,
        anchorY: Float,
        size: Float,
        direction: Float
    ) {
        val bodyWidth = size * 0.34f
        val bodyLength = size * 0.82f
        val centerX = anchorX + direction * size * 0.28f
        val centerY = anchorY + size * 0.2f
        val bodyX = centerX - bodyWidth / 2f
        val bodyY = centerY - bodyLength / 2f
        val angle = -direction * 43f
        val originX = bodyWidth / 2f
        val originY = bodyLength / 2f
        renderer.color = VICTORY_CANNON_SHADOW
        renderer.rect(
            bodyX - size * 0.025f,
            bodyY - size * 0.025f,
            originX + size * 0.025f,
            originY + size * 0.025f,
            bodyWidth + size * 0.05f,
            bodyLength + size * 0.05f,
            1f,
            1f,
            angle
        )
        renderer.color = Color.WHITE
        renderer.rect(bodyX, bodyY, originX, originY, bodyWidth, bodyLength, 1f, 1f, angle)
        val stripeHeight = bodyLength / 5f
        repeat(5) { index ->
            if (index % 2 == 0) {
                renderer.color = VICTORY_CANNON_RED
                renderer.rect(
                    bodyX,
                    bodyY + index * stripeHeight,
                    originX,
                    originY - index * stripeHeight,
                    bodyWidth,
                    stripeHeight,
                    1f,
                    1f,
                    angle
                )
            }
        }
        val radians = Math.toRadians(angle.toDouble())
        val mouthX = centerX - sin(radians).toFloat() * bodyLength / 2f
        val mouthY = centerY + cos(radians).toFloat() * bodyLength / 2f
        renderer.color = VICTORY_CANNON_GOLD
        renderer.circle(mouthX, mouthY, size * 0.2f, 20)
        renderer.color = VICTORY_CANNON_RED
        renderer.circle(mouthX, mouthY, size * 0.15f, 20)
        renderer.color = VICTORY_CANNON_MOUTH
        renderer.circle(mouthX, mouthY, size * 0.1f, 20)
    }

    private fun drawCityBackdrop(backdrop: UiBackdrop) {
        val width = viewport.worldWidth
        val height = viewport.worldHeight
        if (backdrop == UiBackdrop.HOME_SCENE) {
            drawHomeSceneBackdrop()
            return
        }
        if (backdrop == UiBackdrop.MODERN_MENU) {
            drawModernMenuBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.VICTORY) {
            drawVictoryBackdrop(width, height)
            return
        }
        if (backdrop == UiBackdrop.TUTORIAL) {
            drawTutorialBackdrop()
            return
        }
        if (backdrop == UiBackdrop.LOADING) {
            drawLoadingBackdrop(width, height)
            return
        }
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = if (backdrop == UiBackdrop.SPLASH) SPLASH_SKY_TOP else CITY_SKY
        shapes.rect(0f, height * 0.39f, width, height * 0.61f)
        if (backdrop == UiBackdrop.SPLASH) {
            repeat(SPLASH_SKY_GRADIENT_STEPS) { index ->
                val fraction = (index + 1f) / SPLASH_SKY_GRADIENT_STEPS
                val bottom = height * (0.39f + 0.61f * index / SPLASH_SKY_GRADIENT_STEPS)
                val top = height * (0.39f + 0.61f * (index + 1) / SPLASH_SKY_GRADIENT_STEPS)
                splashBrandTint.set(SPLASH_SKY_BOTTOM).lerp(SPLASH_SKY_TOP, fraction)
                shapes.color = splashBrandTint
                shapes.rect(0f, bottom, width, top - bottom + 1f)
            }
        }
        shapes.color = if (backdrop == UiBackdrop.SPLASH) SPLASH_HORIZON else CITY_HORIZON
        val horizonBottom = if (backdrop == UiBackdrop.SPLASH) height * 0.36f else height * 0.34f
        val horizonHeight = if (backdrop == UiBackdrop.SPLASH) height * 0.06f else height * 0.09f
        shapes.rect(0f, horizonBottom, width, horizonHeight)
        shapes.color = if (backdrop == UiBackdrop.SPLASH) SPLASH_GROUND else CITY_GROUND
        shapes.rect(0f, 0f, width, height * 0.38f)
        shapes.end()
        if (backdrop == UiBackdrop.SPLASH) {
            drawSplashRoad(width, height)
        } else {
            drawCityRoad(width, height)
        }
        drawAnimatedClouds(backdrop, width, height)

        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        drawEnvironment(
            "city/buildings/cafe/cafe-building.png",
            UiBounds(-width * 0.04f, height * 0.38f, width * 0.34f, height * 0.28f)
        )
        drawEnvironment(
            "city/buildings/apartment/apartment-building.png",
            UiBounds(width * 0.08f, height * 0.42f, width * 0.28f, height * 0.24f)
        )
        drawEnvironment(
            "city/buildings/office/office-building.png",
            UiBounds(width * 0.66f, height * 0.39f, width * 0.36f, height * 0.29f)
        )
        drawEnvironment(
            "city/buildings/convenience-store/convenience-store.png",
            UiBounds(width * 0.73f, height * 0.42f, width * 0.28f, height * 0.23f)
        )
        drawEnvironment(
            "nature/trees/tree-green-leafy.png",
            UiBounds(-width * 0.08f, height * 0.43f, width * 0.34f, height * 0.34f)
        )
        drawEnvironment(
            "nature/trees/tree-pink-flowering.png",
            UiBounds(width * 0.77f, height * 0.42f, width * 0.32f, height * 0.34f)
        )
        drawEnvironment(
            "nature/bushes/bush-pink-flowering.png",
            UiBounds(width * 0.02f, height * 0.28f, width * 0.27f, height * 0.18f)
        )
        drawEnvironment(
            "nature/bushes/bush-yellow-green-ornamental.png",
            UiBounds(width * 0.71f, height * 0.28f, width * 0.27f, height * 0.18f)
        )
        drawEnvironment(
            "nature/flower-beds/flower-bed-purple.png",
            UiBounds(0f, height * 0.34f, width * 0.37f, height * 0.09f)
        )
        drawEnvironment(
            "nature/flower-beds/flower-bed-purple.png",
            UiBounds(width * 0.63f, height * 0.34f, width * 0.37f, height * 0.09f)
        )
        if (backdrop == UiBackdrop.SPLASH) {
            drawEnvironment(
                "nature/trees/tree-green-leafy.png",
                UiBounds(-width * 0.2f, height * 0.79f, width * 0.4f, height * 0.23f)
            )
            drawEnvironment(
                "nature/trees/tree-green-leafy.png",
                UiBounds(width * 0.8f, height * 0.79f, width * 0.4f, height * 0.23f)
            )
            drawEnvironment(
                "nature/bushes/bush-dense-green.png",
                UiBounds(-width * 0.04f, height * 0.005f, width * 0.28f, height * 0.12f)
            )
            drawEnvironment(
                "nature/bushes/bush-dense-green.png",
                UiBounds(width * 0.76f, height * 0.005f, width * 0.28f, height * 0.12f)
            )
        }
        endBatch()
        if (backdrop == UiBackdrop.HOME) {
            if (carTextures.containsKey(HOME_CAR_PATH)) {
                drawCarSprite(
                    HOME_CAR_PATH,
                    UiBounds(width * 0.22f, height * 0.015f, width * 0.56f, height * 0.29f)
                )
            } else {
                drawPromoCar(UiBounds(width * 0.35f, height * 0.02f, width * 0.3f, height * 0.2f))
            }
        }
    }

    private fun drawModernMenuBackdrop(width: Float, height: Float) {
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(MENU_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (MENU_GRADIENT_STEPS - 1)
            val bottom = height * index / MENU_GRADIENT_STEPS
            val top = height * (index + 1) / MENU_GRADIENT_STEPS
            shapes.color = MENU_BG_BOTTOM.cpy().lerp(MENU_BG_TOP, fraction)
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        shapes.color = MENU_ACCENT_GLOW
        shapes.rect(width * 0.08f, height * 0.08f, width * 0.14f, 1.5f)
        shapes.rect(width * 0.78f, height * 0.91f, width * 0.14f, 1.5f)
        shapes.end()
    }

    private fun drawHomeSceneBackdrop() {
        check(drawCoverSpriteIfLoaded(HOME_SCENE_PATH)) {
            "No loaded UI texture is mapped to '$HOME_SCENE_PATH'."
        }
    }

    private fun drawCityRoad(width: Float, height: Float) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CITY_ROAD
        shapes.triangle(width * 0.08f, 0f, width * 0.92f, 0f, width * 0.62f, height * 0.4f)
        shapes.triangle(width * 0.08f, 0f, width * 0.62f, height * 0.4f, width * 0.38f, height * 0.4f)
        shapes.color = CITY_SIDEWALK
        shapes.triangle(0f, 0f, width * 0.08f, 0f, width * 0.38f, height * 0.4f)
        shapes.triangle(0f, 0f, width * 0.38f, height * 0.4f, width * 0.3f, height * 0.4f)
        shapes.triangle(width * 0.92f, 0f, width, 0f, width * 0.7f, height * 0.4f)
        shapes.triangle(width * 0.92f, 0f, width * 0.7f, height * 0.4f, width * 0.62f, height * 0.4f)
        shapes.color = LANE_MARKING
        shapes.rect(width * 0.495f, height * 0.02f, width * 0.01f, height * 0.08f)
        shapes.rect(width * 0.495f, height * 0.14f, width * 0.01f, height * 0.08f)
        shapes.rect(width * 0.495f, height * 0.26f, width * 0.01f, height * 0.08f)
        shapes.end()
    }

    private fun drawSplashRoad(width: Float, height: Float) {
        val roadTop = height * 0.4f
        fun center(t: Float) = width * 0.5f + sin(t * Math.PI).toFloat() * width * 0.09f
        fun roadWidth(t: Float) = width * (0.9f - 0.58f * t)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = SPLASH_SIDEWALK
        shapes.triangle(0f, 0f, width * 0.08f, 0f, width * 0.38f, roadTop)
        shapes.triangle(width * 0.92f, 0f, width, 0f, width * 0.62f, roadTop)
        shapes.color = SPLASH_ROAD
        repeat(SPLASH_ROAD_SEGMENTS) { index ->
            val near = index.toFloat() / SPLASH_ROAD_SEGMENTS
            val far = (index + 1f) / SPLASH_ROAD_SEGMENTS
            val nearLeft = center(near) - roadWidth(near) / 2f
            val nearRight = center(near) + roadWidth(near) / 2f
            val farLeft = center(far) - roadWidth(far) / 2f
            val farRight = center(far) + roadWidth(far) / 2f
            val nearY = roadTop * near
            val farY = roadTop * far
            shapes.triangle(nearLeft, nearY, nearRight, nearY, farRight, farY)
            shapes.triangle(nearLeft, nearY, farRight, farY, farLeft, farY)
        }
        shapes.color = SPLASH_LANE_MARKING
        repeat(SPLASH_MARKING_COUNT) { index ->
            val t = 0.72f + index * 0.047f
            val nextT = t + 0.028f
            val markingWidth = max(1.5f, roadWidth(t) * 0.018f)
            val startX = center(t)
            val endX = center(nextT)
            val startY = roadTop * t
            val endY = roadTop * nextT
            shapes.triangle(
                startX - markingWidth / 2f,
                startY,
                startX + markingWidth / 2f,
                startY,
                endX + markingWidth / 2f,
                endY
            )
            shapes.triangle(
                startX - markingWidth / 2f,
                startY,
                endX + markingWidth / 2f,
                endY,
                endX - markingWidth / 2f,
                endY
            )
        }
        shapes.end()
    }

    private fun drawLoadingBackdrop(width: Float, height: Float) {
        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        repeat(LOADING_SKY_GRADIENT_STEPS) { index ->
            val fraction = index.toFloat() / (LOADING_SKY_GRADIENT_STEPS - 1)
            val bottom = height * index / LOADING_SKY_GRADIENT_STEPS
            val top = height * (index + 1) / LOADING_SKY_GRADIENT_STEPS
            shapes.color = LOADING_SKY_BOTTOM.cpy().lerp(LOADING_SKY_TOP, fraction)
            shapes.rect(0f, bottom, width, top - bottom + 1f)
        }
        val rayCenterX = width * 0.5f
        val rayCenterY = height * 0.68f
        val rayRadiusX = width * 0.82f
        val rayRadiusY = height * 0.34f
        repeat(LOADING_RAY_COUNT) { index ->
            val startAngle = index * Math.PI * 2.0 / LOADING_RAY_COUNT
            val endAngle = (index + 1) * Math.PI * 2.0 / LOADING_RAY_COUNT
            val startX = (rayCenterX + cos(startAngle).toFloat() * rayRadiusX).coerceIn(0f, width)
            val startY = (rayCenterY + sin(startAngle).toFloat() * rayRadiusY)
                .coerceIn(height * 0.34f, height)
            val endX = (rayCenterX + cos(endAngle).toFloat() * rayRadiusX).coerceIn(0f, width)
            val endY = (rayCenterY + sin(endAngle).toFloat() * rayRadiusY)
                .coerceIn(height * 0.34f, height)
            if (index % 2 == 0) {
                shapes.color = LOADING_RAY
                shapes.triangle(rayCenterX, rayCenterY, startX, startY, endX, endY)
            }
        }
        shapes.color = LOADING_HORIZON
        shapes.rect(0f, height * 0.31f, width, height * 0.13f)

        val skylineBase = height * 0.3f
        val skyline = listOf(
            0.00f to 0.16f, 0.08f to 0.23f, 0.19f to 0.18f, 0.29f to 0.28f,
            0.43f to 0.2f, 0.53f to 0.31f, 0.68f to 0.22f, 0.78f to 0.27f,
            0.91f to 0.19f
        )
        skyline.forEachIndexed { index, (left, buildingHeight) ->
            shapes.color = if (index % 2 == 0) LOADING_CITY_BLUE else LOADING_CITY_LIGHT
            val buildingWidth = width * if (index % 3 == 0) 0.12f else 0.1f
            shapes.rect(width * left, skylineBase, buildingWidth, height * buildingHeight)
            shapes.color = LOADING_CITY_WINDOW
            val windowSize = max(1f, width * 0.009f)
            repeat(2) { row ->
                repeat(2) { column ->
                    shapes.rect(
                        width * left + buildingWidth * (0.28f + column * 0.38f),
                        skylineBase + height * (0.04f + row * 0.06f),
                        windowSize,
                        windowSize * 1.2f
                    )
                }
            }
        }
        shapes.color = LOADING_GROUND
        shapes.rect(0f, 0f, width, height * 0.32f)
        shapes.color = LOADING_GROUND_LIGHT
        shapes.rect(0f, height * 0.27f, width, height * 0.035f)
        shapes.end()

        drawCloud(width * 0.15f, height * 0.92f, width * 0.18f)
        drawCloud(width * 0.83f, height * 0.96f, width * 0.16f)
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        drawEnvironment(
            "nature/trees/tree-green-leafy.png",
            UiBounds(-width * 0.07f, height * 0.22f, width * 0.27f, height * 0.3f)
        )
        drawEnvironment(
            "nature/trees/tree-light-green.png",
            UiBounds(width * 0.81f, height * 0.22f, width * 0.27f, height * 0.3f)
        )
        drawEnvironment(
            "nature/bushes/bush-dense-green.png",
            UiBounds(width * 0.02f, height * 0.18f, width * 0.3f, height * 0.2f)
        )
        drawEnvironment(
            "nature/bushes/bush-pink-flowering.png",
            UiBounds(width * 0.7f, height * 0.18f, width * 0.3f, height * 0.2f)
        )
        endBatch()
    }

    private fun carAspectRatio(path: String): Float {
        val car = carTextures[path] ?: return 0.67f
        return car.width.toFloat() / car.height
    }

    private fun drawLoadingCarFallback(
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        rotationDegrees: Float
    ) {
        val angle = Math.toRadians(rotationDegrees.toDouble())
        val cosAngle = cos(angle).toFloat()
        val sinAngle = sin(angle).toFloat()

        fun drawPart(offsetX: Float, offsetY: Float, partWidth: Float, partHeight: Float, color: Color) {
            val partCenterX = centerX + offsetX * cosAngle - offsetY * sinAngle
            val partCenterY = centerY + offsetX * sinAngle + offsetY * cosAngle
            val halfWidth = partWidth / 2f
            val halfHeight = partHeight / 2f

            fun point(x: Float, y: Float): Pair<Float, Float> =
                (partCenterX + x * cosAngle - y * sinAngle) to
                    (partCenterY + x * sinAngle + y * cosAngle)

            val bottomLeft = point(-halfWidth, -halfHeight)
            val bottomRight = point(halfWidth, -halfHeight)
            val topRight = point(halfWidth, halfHeight)
            val topLeft = point(-halfWidth, halfHeight)
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            shapes.color = color
            shapes.triangle(bottomLeft.first, bottomLeft.second, bottomRight.first, bottomRight.second,
                topRight.first, topRight.second)
            shapes.triangle(bottomLeft.first, bottomLeft.second, topRight.first, topRight.second,
                topLeft.first, topLeft.second)
            shapes.end()
        }

        drawPart(0f, 0f, width, height, Color.valueOf("C88A14"))
        drawPart(0f, 0f, width * 0.88f, height * 0.92f, Color.valueOf("FFD438"))
        drawPart(0f, height * 0.18f, width * 0.65f, height * 0.24f, FRONT_CAR_GLASS)
        drawPart(0f, -height * 0.31f, width * 0.72f, height * 0.06f, FRONT_CAR_OUTLINE)
    }

    fun drawTrafficCone(bounds: UiBounds) {
        val height = min(bounds.height, bounds.width / 0.8f)
        drawTrafficCone(bounds.left + bounds.width / 2f, bounds.bottom, height)
    }

    private fun drawTrafficCone(centerX: Float, bottomY: Float, height: Float) {
        val width = height * 0.72f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_WHEEL
        shapes.rect(centerX - width * 0.55f, bottomY, width * 1.1f, height * 0.1f)
        shapes.color = ORANGE_FACE
        shapes.triangle(
            centerX - width * 0.4f,
            bottomY + height * 0.08f,
            centerX + width * 0.4f,
            bottomY + height * 0.08f,
            centerX,
            bottomY + height
        )
        shapes.color = Color.WHITE
        shapes.triangle(
            centerX - width * 0.21f,
            bottomY + height * 0.48f,
            centerX + width * 0.21f,
            bottomY + height * 0.48f,
            centerX,
            bottomY + height * 0.62f
        )
        shapes.end()
    }

    private fun drawParkingSign(centerX: Float, centerY: Float, size: Float) {
        val sign = UiBounds(centerX - size / 2f, centerY, size, size)
        fillRoundRect(
            UiBounds(centerX - size * 0.06f, centerY - size * 0.38f, size * 0.12f, size * 0.4f),
            size * 0.04f,
            BUTTON_SHADOW
        )
        fillRoundRect(sign, size * 0.18f, Color.WHITE)
        fillRoundRect(
            UiBounds(sign.left + size * 0.1f, sign.bottom + size * 0.1f, size * 0.8f, size * 0.8f),
            size * 0.13f,
            PARKING_SIGN_BLUE
        )
        drawText(
            "P",
            centerX,
            centerY + size * 0.34f,
            Color.WHITE,
            scale * 1.2f,
            size * 0.65f,
            size * 0.65f
        )
    }

    fun drawParkingSign(bounds: UiBounds) {
        val parkingSign = environmentTextures["city/traffic-signs/sign-parking.png"]
        if (parkingSign != null) {
            batch.begin()
            drawTextureFit(parkingSign, bounds)
            endBatch()
            return
        }
        val size = min(bounds.width, bounds.height * 0.8f)
        drawParkingSign(
            bounds.left + bounds.width / 2f,
            bounds.bottom + bounds.height * 0.1f,
            size
        )
    }

    private fun drawEnvironment(path: String, bounds: UiBounds) {
        val texture = environmentTextures[path] ?: return
        drawTextureFit(texture, bounds)
    }

    private fun drawCloud(centerX: Float, centerY: Float, width: Float) {
        val height = width * 0.38f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = CLOUD_COLOR
        shapes.rect(centerX - width * 0.34f, centerY - height * 0.22f, width * 0.68f, height * 0.42f)
        shapes.circle(centerX - width * 0.2f, centerY, height * 0.28f, 20)
        shapes.circle(centerX, centerY + height * 0.12f, height * 0.42f, 20)
        shapes.circle(centerX + width * 0.22f, centerY - height * 0.02f, height * 0.3f, 20)
        shapes.end()
    }

    private fun drawAnimatedClouds(backdrop: UiBackdrop, width: Float, height: Float) {
        val cloudTexture = textures[CLOUD_SPRITE_PATH] ?: return
        val splash = backdrop == UiBackdrop.SPLASH
        batch.projectionMatrix = viewport.camera.combined
        batch.begin()
        drawAnimatedCloud(cloudTexture, 0.10f, 0.16f, if (splash) 0.76f else 0.91f, 0.55f, width, height)
        drawAnimatedCloud(cloudTexture, 0.38f, 0.13f, if (splash) 0.90f else 0.98f, 0.82f, width, height)
        drawAnimatedCloud(cloudTexture, 0.66f, 0.19f, if (splash) 0.80f else 0.84f, 1.15f, width, height)
        drawAnimatedCloud(cloudTexture, 0.93f, 0.15f, if (splash) 0.93f else 0.95f, 0.68f, width, height)
        batch.end()
    }

    private fun drawAnimatedCloud(
        texture: Texture,
        initialFraction: Float,
        widthFraction: Float,
        heightFraction: Float,
        speedMultiplier: Float,
        viewportWidth: Float,
        viewportHeight: Float
    ) {
        val cloudWidth = viewportWidth * widthFraction
        val cloudHeight = cloudWidth * ANIMATED_CLOUD_HEIGHT_RATIO
        val centerX = animatedCloudCenterX(initialFraction, cloudWidth, viewportWidth, speedMultiplier)
        val centerY = viewportHeight * heightFraction
        batch.draw(
            texture,
            centerX - cloudWidth / 2f,
            centerY - cloudHeight / 2f,
            cloudWidth,
            cloudHeight
        )
    }

    private fun animatedCloudCenterX(
        initialFraction: Float,
        cloudWidth: Float,
        viewportWidth: Float,
        speedMultiplier: Float
    ): Float {
        val cloudFraction = cloudWidth / viewportWidth
        val cycleWidth = 1f + cloudFraction
        val start = initialFraction + cloudFraction / 2f
        val drift = (
            cityAmbientElapsed * CITY_CLOUD_DRIFT_SPEED * speedMultiplier
        ).rem(cycleWidth.toDouble()).toFloat()
        return ((start + drift) % cycleWidth - cloudFraction / 2f) * viewportWidth
    }

    private fun drawPromoCar(bounds: UiBounds) {
        val centerX = bounds.left + bounds.width / 2f
        val centerY = bounds.bottom + bounds.height / 2f
        val bodyWidth = bounds.width * PROMO_BODY_WIDTH_RATIO
        val bodyHeight = bounds.height * PROMO_BODY_LENGTH_RATIO
        val left = centerX - bodyWidth / 2f
        val bottom = centerY - bodyHeight / 2f

        shapes.projectionMatrix = viewport.camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = PROMO_SHADOW
        shapes.rect(left - bounds.width * PROMO_SHADOW_GROWTH, bottom - bounds.height * PROMO_SHADOW_OFFSET,
            bodyWidth + bounds.width * PROMO_SHADOW_GROWTH * 2f,
            bodyHeight + bounds.height * PROMO_SHADOW_GROWTH)
        shapes.color = PROMO_WHEEL
        val wheelWidth = bodyWidth * PROMO_WHEEL_WIDTH_RATIO
        val wheelHeight = bodyHeight * PROMO_WHEEL_LENGTH_RATIO
        val wheelX = left - wheelWidth * PROMO_WHEEL_OVERHANG
        val wheelY = bottom + bodyHeight * PROMO_WHEEL_AXLE_RATIO
        shapes.rect(wheelX, wheelY, wheelWidth, wheelHeight)
        shapes.rect(wheelX + bodyWidth, wheelY, wheelWidth, wheelHeight)
        shapes.rect(wheelX, bottom + bodyHeight * (1f - PROMO_WHEEL_AXLE_RATIO) - wheelHeight,
            wheelWidth, wheelHeight)
        shapes.rect(wheelX + bodyWidth, bottom + bodyHeight * (1f - PROMO_WHEEL_AXLE_RATIO) - wheelHeight,
            wheelWidth, wheelHeight)
        shapes.color = PROMO_RED
        shapes.rect(left, bottom, bodyWidth, bodyHeight)
        shapes.color = PROMO_GLASS
        shapes.rect(
            left + bodyWidth * PROMO_WINDOW_INSET,
            bottom + bodyHeight * PROMO_REAR_WINDOW_Y,
            bodyWidth * (1f - PROMO_WINDOW_INSET * 2f),
            bodyHeight * PROMO_WINDOW_LENGTH
        )
        shapes.rect(
            left + bodyWidth * PROMO_WINDOW_INSET,
            bottom + bodyHeight * PROMO_FRONT_WINDOW_Y,
            bodyWidth * (1f - PROMO_WINDOW_INSET * 2f),
            bodyHeight * PROMO_WINDOW_LENGTH
        )
        shapes.color = PROMO_LIGHT
        val lampWidth = bodyWidth * PROMO_LAMP_WIDTH
        shapes.rect(left + bodyWidth * PROMO_LAMP_X, bottom + bodyHeight * PROMO_FRONT_LAMP_Y,
            lampWidth, bodyHeight * PROMO_LAMP_LENGTH)
        shapes.rect(left + bodyWidth * (1f - PROMO_LAMP_X) - lampWidth,
            bottom + bodyHeight * PROMO_FRONT_LAMP_Y, lampWidth, bodyHeight * PROMO_LAMP_LENGTH)
        shapes.end()
    }

    private fun drawTextureFit(texture: Texture, bounds: UiBounds) {
        val factor = min(bounds.width / texture.width, bounds.height / texture.height)
        val width = texture.width * factor
        val height = texture.height * factor
        batch.draw(
            texture,
            bounds.left + (bounds.width - width) / 2f,
            bounds.bottom + (bounds.height - height) / 2f,
            width,
            height
        )
    }

    private fun fillRoundRect(bounds: UiBounds, requestedRadius: Float, color: Color) {
        val radius = min(requestedRadius, min(bounds.width, bounds.height) / 2f).coerceAtLeast(0f)
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        shapes.rect(bounds.left + radius, bounds.bottom, max(0f, bounds.width - radius * 2f), bounds.height)
        shapes.rect(bounds.left, bounds.bottom + radius, bounds.width, max(0f, bounds.height - radius * 2f))
        shapes.circle(bounds.left + radius, bounds.bottom + radius, radius, 24)
        shapes.circle(bounds.right - radius, bounds.bottom + radius, radius, 24)
        shapes.circle(bounds.right - radius, bounds.top - radius, radius, 24)
        shapes.circle(bounds.left + radius, bounds.top - radius, radius, 24)
        shapes.end()
    }

    private fun drawSymbol(symbol: UiButtonSymbol, bounds: UiBounds, color: Color) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = color
        when (symbol) {
            UiButtonSymbol.PLAY -> shapes.triangle(
                bounds.left + bounds.width * 0.25f,
                bounds.bottom + bounds.height * 0.12f,
                bounds.left + bounds.width * 0.25f,
                bounds.top - bounds.height * 0.12f,
                bounds.right - bounds.width * 0.12f,
                bounds.bottom + bounds.height / 2f
            )
            UiButtonSymbol.REPLAY -> {
                val centerX = bounds.left + bounds.width / 2f
                val centerY = bounds.bottom + bounds.height / 2f
                val radius = min(bounds.width, bounds.height) * 0.4f
                shapes.circle(centerX, centerY, radius, 24)
                shapes.color = VICTORY_BLUE_FACE
                shapes.circle(centerX, centerY, radius * 0.62f, 24)
                shapes.rect(
                    centerX + radius * 0.12f,
                    centerY + radius * 0.22f,
                    radius * 0.95f,
                    radius * 0.62f
                )
                shapes.color = color
                shapes.triangle(
                    centerX + radius * 0.06f,
                    centerY + radius * 0.84f,
                    centerX + radius * 0.92f,
                    centerY + radius * 0.76f,
                    centerX + radius * 0.48f,
                    centerY + radius * 0.2f
                )
            }
            UiButtonSymbol.GRID -> {
                val gap = bounds.width * 0.1f
                val side = (bounds.width - gap * 4f) / 3f
                repeat(3) { row ->
                    repeat(3) { column ->
                        shapes.rect(
                            bounds.left + gap + column * (side + gap),
                            bounds.bottom + gap + row * (side + gap),
                            side,
                            side
                        )
                    }
                }
            }
            UiButtonSymbol.SETTINGS -> {
                val centerX = bounds.left + bounds.width / 2f
                val centerY = bounds.bottom + bounds.height / 2f
                val tooth = bounds.width * 0.18f
                repeat(8) { index ->
                    val angle = Math.toRadians(index * 45.0)
                    shapes.circle(
                        centerX + cos(angle).toFloat() * bounds.width * 0.29f,
                        centerY + sin(angle).toFloat() * bounds.height * 0.29f,
                        tooth / 2f,
                        12
                    )
                }
                shapes.circle(centerX, centerY, bounds.width * 0.32f, 24)
                shapes.color = BLUE_FACE
                shapes.circle(centerX, centerY, bounds.width * 0.12f, 24)
            }
            UiButtonSymbol.NONE -> Unit
        }
        shapes.end()
    }

    companion object {
        private const val VICTORY_CONFETTI_COUNT = 48
        private val COLLECTION_SPARKLES = arrayOf(
            floatArrayOf(0.20f, 0.84f, 0.008f, 0.2f, 2.7f),
            floatArrayOf(0.79f, 0.76f, 0.012f, 1.7f, 2.1f),
            floatArrayOf(0.24f, 0.60f, 0.006f, 2.1f, 3.4f),
            floatArrayOf(0.76f, 0.54f, 0.008f, 0.8f, 2.4f),
            floatArrayOf(0.18f, 0.35f, 0.009f, 2.9f, 1.9f),
            floatArrayOf(0.82f, 0.32f, 0.007f, 1.2f, 3.1f)
        )
        private val COLLECTION_FRAME_BLUE = Color.valueOf("00BFFF")
        private val COLLECTION_FRAME_HIGHLIGHT = Color.valueOf("B8F4FF")
        private val COLLECTION_FRAME_FACE = Color.valueOf("061633")
        private val COLLECTION_DIGIT_SHADOW = Color.valueOf("502704")
        private val COLLECTION_DIGIT_GOLD = Color.valueOf("FFC943")
        private val COLLECTION_TEXT_SHADOW = Color.valueOf("092B68")
        private const val GOLDEN_CELEBRATION_BURST_PATH =
            "effects/celebration/golden-celebration-burst.png"
        private const val VICTORY_SCENE_PATH = "ui/victory/background.png"
        private const val STARTUP_PROGRESS_FRAME_PATH = "ui/startup/13_progress_bar_frame.png"
        private const val STARTUP_PROGRESS_FILL_PATH = "ui/startup/14_progress_bar_fill.png"
        private const val STARTUP_GEAR_LEFT_PATH = "ui/startup/02_gear_left.png"
        private const val STARTUP_GEAR_CENTER_PATH = "ui/startup/02_gear_center.png"
        private const val STARTUP_GEAR_RIGHT_PATH = "ui/startup/02_gear_right.png"
        private const val LOADING_ROTATIONS_PER_SECOND = 0.8f
        private const val SPLASH_SKY_GRADIENT_STEPS = 96
        private const val SPLASH_ROAD_SEGMENTS = 18
        private const val SPLASH_MARKING_COUNT = 5
        private const val LOADING_SKY_GRADIENT_STEPS = 16
        private const val LOADING_RAY_COUNT = 24
        const val STAR_GOLD_PATH = "ui/icons/star-gold.png"
        const val STAR_OUTLINE_PATH = "ui/icons/star-outline.png"
        const val STAR_SILVER_PATH = "ui/icons/star-silver.png"
        const val LOCK_PATH = "ui/icons/lock-icon.png"
        const val MUSIC_ON_PATH = "ui/icons/music-on-icon.png"
        const val MUSIC_OFF_PATH = "ui/icons/music-off-icon.png"
        const val SOUND_ON_PATH = "ui/icons/sound-on-icon.png"
        const val SOUND_OFF_PATH = "ui/icons/sound-off-icon.png"
        const val SOUND_SETTINGS_ROW_PATH = "ui/settings/sound-settings-row.png"
        const val MUSIC_SETTINGS_ROW_PATH = "ui/settings/music-settings-row.png"
        const val SETTINGS_PANEL_PATH = "ui/settings/settings-panel.png"
        const val COUNTER_BAR_PATH = "ui/hud/counter-bar.png"
        const val TROPHY_ICON_PATH = "ui/icons/trophy-icon.png"
        const val VICTORY_STAR_GOLD_PATH = "ui/victory/star-gold.png"
        const val VICTORY_STAR_EMPTY_PATH = "ui/victory/star-empty.png"
        internal fun victoryPopupArtworkPathForStars(earnedStars: Int): String {
            require(earnedStars in 1..3) { "Victory star count must be between 1 and 3." }
            return when (earnedStars) {
                1 -> VICTORY_POPUP_CLEAN_1_STAR_PATH
                2 -> VICTORY_POPUP_CLEAN_2_STAR_PATH
                else -> VICTORY_POPUP_CLEAN_PATH
            }
        }
        const val VICTORY_HERO_PATH = "ui/victory/victory-hero.png"
        const val VICTORY_RIBBON_PATH = "ui/victory/ribbon.png"
        const val VICTORY_STATS_PANEL_PATH = "ui/victory/stats-panel.png"
        const val VICTORY_NEXT_BUTTON_PATH = "ui/victory/next-button.png"
        const val VICTORY_POPUP_ART_PATH = "victory_ui_assets/victory_popup_dynamic.png"
        const val VICTORY_POPUP_ART_1_STAR_PATH =
            "victory_ui_assets/victory_popup_dynamic_1_star.png"
        const val VICTORY_POPUP_ART_2_STAR_PATH =
            "victory_ui_assets/victory_popup_dynamic_2_star.png"
        private const val VICTORY_POPUP_CLEAN_PATH =
            "victory_ui_assets/victory_popup_clean.png"
        private const val VICTORY_POPUP_CLEAN_1_STAR_PATH =
            "victory_ui_assets/victory_popup_clean_1_star.png"
        private const val VICTORY_POPUP_CLEAN_2_STAR_PATH =
            "victory_ui_assets/victory_popup_clean_2_star.png"
        private const val VICTORY_REWARD_PANEL_PATH = "victory_ui_assets/blue_panel_clean.png"
        private const val VICTORY_REWARD_STACK_PATH = "victory_ui_assets/coin_reward_clean.png"
        const val VICTORY_TROPHY_PATH = "ui/victory/trophy.png"
        const val VICTORY_FLAG_LEFT_PATH = "ui/victory/flag-left.png"
        const val VICTORY_FLAG_RIGHT_PATH = "ui/victory/flag-right.png"
        const val VICTORY_LAUREL_LEFT_PATH = "ui/victory/laurel-left.png"
        const val VICTORY_LAUREL_RIGHT_PATH = "ui/victory/laurel-right.png"
        const val VICTORY_MOVES_ICON_PATH = "ui/victory/moves-icon.png"
        const val VICTORY_BEST_MOVES_ICON_PATH = "ui/victory/best-moves-icon.png"
        const val VICTORY_CAR_ICON_PATH = "ui/victory/car-icon.png"
        const val VICTORY_CLOCK_ICON_PATH = "ui/awards/icon-stopwatch.png"
        private const val VICTORY_COIN_PATH = "ui/icons/coin-icon.png"
        const val VICTORY_PLAY_ICON_PATH = "ui/victory/play-icon.png"
        const val VICTORY_REPLAY_ICON_PATH = "ui/victory/replay-icon.png"
        const val VICTORY_LEVELS_ICON_PATH = "ui/victory/levels-icon.png"
        const val VICTORY_CANNON_LEFT_PATH = "ui/victory/cannon-left.png"
        const val VICTORY_CANNON_RIGHT_PATH = "ui/victory/cannon-right.png"
        const val VICTORY_RAYS_PATH = "ui/victory/rays.png"
        const val VICTORY_CENTER_GLOW_PATH = "ui/victory/center-glow.png"
        const val VICTORY_SPARKLES_PATH = "ui/victory/sparkles.png"
        const val GAME_ICON_PATH = "ui/brand/game-icon.png"
        const val HOME_SCENE_PATH = "ui/brand/home-parking-scene.png"
        const val HOME_TITLE_PATH = "ui/brand/home-title.png"
        const val HOME_HUD_WALLET_BACKGROUND_PATH = "ui/home-hud/wallet-background.png"
        const val HOME_HUD_EVENTS_BUTTON_PATH = "ui/home-hud/events-button.png"
        const val HOME_HUD_AWARDS_BUTTON_PATH = "ui/home-hud/awards-button.png"
        const val HOME_HUD_PLUS_BUTTON_PATH = "ui/home-hud/plus-button.png"
        const val HOME_INFO_BUTTON_PATH = "ui/buttons/home-info-button.png"
        const val HOME_SETTINGS_BUTTON_PATH = "ui/buttons/home-settings-button.png"
        const val HOME_PLAY_BUTTON_PATH = "ui/buttons/home-play-button.png"
        const val HOME_PLAY_ARROW_PATH = "ui/buttons/home-play-arrow.png"
        const val HOME_LEVELS_BUTTON_PATH = "ui/buttons/home-levels-button.png"
        const val HOME_HOW_TO_PLAY_BUTTON_PATH = "ui/buttons/home-how-to-play-button.png"
        const val HOME_ABOUT_BUTTON_PATH = "ui/buttons/home-about-button.png"
        const val HOME_RATE_BUTTON_PATH = "ui/buttons/home-rate-button.png"
        const val HOME_EXIT_BUTTON_PATH = "ui/buttons/home-exit-button.png"
        private const val PAUSE_BOOSTERS_BUTTON_PATH = "ui/pause/pause-boosters-button.png"
        const val TUTORIAL_BACKGROUND_PATH = "ui/tutorial/tutorial-background.png"
        const val TUTORIAL_PANEL_PATH = "ui/tutorial/tutorial-panel.png"
        const val TUTORIAL_TITLE_BADGE_PATH = "ui/tutorial/tutorial-title-badge.png"
        const val TUTORIAL_CHECKER_LEFT_PATH = "ui/tutorial/tutorial-checker-left.png"
        const val TUTORIAL_CHECKER_RIGHT_PATH = "ui/tutorial/tutorial-checker-right.png"
        const val TUTORIAL_INSTRUCTION_PATH = "ui/tutorial/tutorial-instruction.png"
        const val TUTORIAL_COMPLETION_TIP_PATH = "ui/tutorial/tutorial-completion-tip.png"
        const val TUTORIAL_BOARD_REFERENCE_PATH = "ui/tutorial/tutorial-board-reference.png"
        const val TUTORIAL_START_BUTTON_PATH = "ui/tutorial/tutorial-start-button.png"
        const val TUTORIAL_HAND_PATH = "ui/tutorial/tutorial-tap-hand.png"
        const val TUTORIAL_ARROW_PATH = "ui/tutorial/tutorial-move-arrow.png"
        const val TUTORIAL_PREVIOUS_BUTTON_PATH = "ui/tutorial/tutorial-button-previous.png"
        const val TUTORIAL_NEXT_BUTTON_PATH = "ui/tutorial/tutorial-button-next.png"
        const val TUTORIAL_DOT_ACTIVE_PATH = "ui/tutorial/tutorial-dot-active.png"
        const val TUTORIAL_DOT_INACTIVE_PATH = "ui/tutorial/tutorial-dot-inactive.png"
        const val LEVEL_CARD_LOCKED_PATH = "ui/level-cards/level-card-locked.png"
        const val LEVEL_CARD_UNLOCKED_01_PATH = "ui/level-cards/level-card-unlocked-01.png"
        const val LEVEL_CARD_UNLOCKED_02_PATH = "ui/level-cards/level-card-unlocked-02.png"
        const val LEVEL_COMPLETE_PANEL_PATH = "ui/panels/level-complete-panel.png"
        const val VICTORY_BADGE_PATH = "ui/badges/victory-badge.png"
        const val PUZZLE_BOARD_PATH = "ui/brand/splash-puzzle.png"
        const val LOADING_CAR_PATH = "cars/taxi/yellow-taxi.png"
        const val HOME_CAR_PATH = "cars/sedan/red-sedan.png"
        private const val TUTORIAL_TARGET_CAR_PATH = "cars/sedan/green-sedan.png"
        private const val TUTORIAL_HORIZONTAL_CAR_PATH = "cars/sports/purple-sports.png"
        private const val TUTORIAL_VERTICAL_CAR_PATH = "cars/sedan/blue-sedan.png"
        private const val TUTORIAL_ALT_CAR_PATH = "cars/sports/orange-striped-sports.png"

        private val BACKGROUND = Color.valueOf("F3F6F8")
        private val DIM_OVERLAY_COLOR = Color(0f, 0f, 0f, 0f)
        private val MENU_BG_BOTTOM = Color.valueOf("EEF3F6")
        private val MENU_BG_TOP = Color.valueOf("FCFDFE")
        private val MENU_PANEL = Color.valueOf("FFFFFF")
        private val MENU_PANEL_PRESSED = Color.valueOf("EAF1F4")
        private val MENU_BORDER = Color.valueOf("D5E0E7")
        private val LEVEL_SELECT_CURRENT_FACE = Color.valueOf("145B45")
        private val LEVEL_SELECT_COMPLETE_FACE = Color.valueOf("002665")
        private val LEVEL_SELECT_LOCKED_FACE = Color.valueOf("112E56")
        private val MENU_ACCENT = Color.valueOf("247F79")
        private val MENU_ACCENT_BORDER = Color.valueOf("155D59")
        private val MENU_ACCENT_HIGHLIGHT = Color.valueOf("75C9BF")
        private val MENU_ACCENT_PRESSED = Color.valueOf("175F5A")
        private val MENU_ACCENT_GLOW = Color(0.14f, 0.52f, 0.49f, 0.07f)
        private val SETTINGS_SLIDER_TRACK = Color.valueOf("08264C")
        private val SETTINGS_SLIDER_FILL = Color.valueOf("76D317")
        private val SETTINGS_SLIDER_DISABLED_TRACK = Color.valueOf("203852")
        private val SETTINGS_SLIDER_DISABLED_FILL = Color.valueOf("65798D")
        private val SETTINGS_SLIDER_DISABLED_RIM = Color.valueOf("8292A0")
        private val SETTINGS_SLIDER_DISABLED_THUMB = Color.valueOf("C5CDD3")
        private val SETTINGS_SLIDER_SHADOW = Color.valueOf("06172E")
        private val SETTINGS_SLIDER_RIM = Color.valueOf("B8C6D5")
        private val SETTINGS_SLIDER_THUMB = Color.valueOf("F5F8FC")
        private val MENU_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.14f)
        private val MENU_INK = Color.valueOf("FFFFFF")
        private val MENU_TEXT = Color.valueOf("243542")
        private val MENU_MUTED = Color.valueOf("657986")
        private val MENU_TRACK = Color.valueOf("DDE6EB")
        private val MENU_DISABLED = Color.valueOf("E8EDF1")
        private val MENU_SUCCESS = Color.valueOf("38835B")
        private const val MENU_GRADIENT_STEPS = 32
        private const val HOME_BUTTON_GRADIENT_STEPS = 64
        private const val HOME_ROUNDED_CORNER_SEGMENTS = 64
        private val HOME_SHADOW = Color(0.01f, 0.03f, 0.07f, 0.78f)
        private val HOME_BRAND_BORDER = Color.valueOf("273B4B")
        private val PAUSE_PANEL_GLOW = Color(0f, 0.70f, 1f, 0.22f)
        private val PAUSE_PANEL_NEON_BORDER = Color.valueOf("00CFFF")
        private val PAUSE_PANEL_FACE = Color.valueOf("062653")
        private val HOME_BRAND_PLATE = Color(0.012f, 0.021f, 0.032f, 0.94f)
        private val HOME_BRAND_GLOSS = Color(0.78f, 0.87f, 0.94f, 0.38f)
        private val HOME_BRAND_SHADOW = Color.valueOf("081521")
        private const val HOME_BRAND_ITALIC_SHEAR = 0.16f
        private const val HOME_ACTION_ITALIC_SHEAR = 0.12f
        private val HOME_PANEL_BORDER = Color.valueOf("4099C6")
        private val HOME_PANEL = Color.valueOf("102B43")
        private val HOME_PANEL_TOP = Color.valueOf("1A4D6C")
        private val HOME_PANEL_HIGHLIGHT = Color(0.61f, 0.86f, 1f, 0.34f)
        private val HOME_PANEL_DIVIDER = Color(0.48f, 0.75f, 0.91f, 0.42f)
        private val HOME_MUTED = Color.valueOf("C5D8E7")
        private val HOME_GOLD = Color.valueOf("FFD34D")
        private const val HOME_ANIMATION_LOOP_SECONDS = 3.2f
        private const val HOME_PLAY_CHEVRON_CYCLE_SECONDS = 1.6f
        private val HOME_BUTTON_TEXT_SHADOW = Color(0.01f, 0.03f, 0.06f, 0.65f)
        private val HOME_BLUE_BORDER = Color.valueOf("075B99")
        private val HOME_BLUE_FACE = Color.valueOf("075AA5")
        private val HOME_BLUE_PRESSED = Color.valueOf("075991")
        private val HOME_BLUE_HIGHLIGHT = Color.valueOf("46C8F6")
        private val HOME_PURPLE_BORDER = Color.valueOf("4D0A93")
        private val HOME_PURPLE_FACE = Color.valueOf("5D12A7")
        private val HOME_PURPLE_PRESSED = Color.valueOf("5D1297")
        private val HOME_PURPLE_HIGHLIGHT = Color.valueOf("D348FF")
        private val HOME_HUD_CYAN_GLOW = Color(0f, 0.78f, 1f, 0.18f)
        private val HOME_HUD_PURPLE_GLOW = Color(0.82f, 0.18f, 1f, 0.16f)
        private val HOME_HUD_BLUE_GLOSS = Color(0.82f, 0.97f, 1f, 0.42f)
        private val HOME_HUD_PURPLE_GLOSS = Color(1f, 0.82f, 1f, 0.42f)
        private val HOME_HUD_WALLET_GLOSS = Color(0.78f, 0.87f, 0.94f, 0.20f)
        private val HOME_HUD_BADGE_RIM = Color.valueOf("FFD8DF")
        private val HOME_HUD_BADGE_RED = Color.valueOf("F31B42")
        private val HOME_HUD_BADGE_GLOSS = Color(1f, 1f, 1f, 0.88f)
        private val HOME_METAL_BORDER = Color.valueOf("536D82")
        private val HOME_METAL_FACE = Color.valueOf("0C1B2B")
        private val HOME_METAL_TOP_FACE = Color.valueOf("24394E")
        private val HOME_METAL_PRESSED = Color.valueOf("203E56")
        private val HOME_METAL_HIGHLIGHT = Color(0.74f, 0.88f, 0.98f, 0.42f)
        private val HOME_BRAND_RIBBON_BORDER = Color.valueOf("B94D00")
        private val HOME_BRAND_RIBBON = Color.valueOf("FFC21A")
        private val HOME_BRAND_RIBBON_GLOSS = Color(1f, 0.97f, 0.72f, 0.72f)
        private val HOME_PARKING_BADGE_BORDER = Color.valueOf("EAF4FF")
        private val HOME_PARKING_BLUE_BOTTOM = Color.valueOf("0751A5")
        private val HOME_PARKING_BLUE_TOP = Color.valueOf("1786F5")
        private val HOME_PARKING_BADGE_GLOSS = Color(1f, 1f, 1f, 0.66f)
        private val HOME_CONE_ORANGE = Color.valueOf("F15A16")
        private val HOME_CONE_WHITE = Color.valueOf("FFF4E7")
        private val HOME_CONE_SHADOW = Color.valueOf("243544")
        private val BLUE_FACE = Color.valueOf("1C6076")
        private val GREEN_FACE = Color.valueOf("19836A")
        private val ORANGE_FACE = Color.valueOf("C87935")
        private val RED_FACE = Color.valueOf("B84B4F")
        private val PRESSED_BLUE_FACE = Color.valueOf("17495B")
        private val PRESSED_GREEN_FACE = Color.valueOf("12644F")
        private val PRESSED_ORANGE_FACE = Color.valueOf("A9602B")
        private val PRESSED_RED_FACE = Color.valueOf("923C40")
        private val PRESSED_ICON_TINT = Color(0.76f, 0.82f, 0.88f, 1f)
        private val DISABLED_FACE = Color(0.24f, 0.31f, 0.4f, 1f)
        private val PANEL_COLOR = Color.valueOf("FFFFFF")
        private val HEADER_FACE = Color.valueOf("FFFFFF")
        private val BUTTON_BORDER = GameHud.BUTTON_BORDER
        private val BUTTON_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.14f)
        private val SYMBOL_COLOR = Color.WHITE
        private val BRAND_SHADOW = Color(0.03f, 0.12f, 0.24f, 0.88f)
        private val BRAND_TEXT_SHADOW = Color(0.01f, 0.045f, 0.1f, 1f)
        private val GREEN_HIGHLIGHT = Color(0.14f, 0.73f, 0.28f, 1f)
        private val ORANGE_HIGHLIGHT = Color(0.98f, 0.55f, 0.14f, 1f)
        private val BLUE_HIGHLIGHT = Color(0.14f, 0.53f, 0.88f, 1f)
        private val RED_HIGHLIGHT = Color(0.85f, 0.18f, 0.22f, 1f)
        private val PROMO_SHADOW = Color(0.02f, 0.08f, 0.12f, 0.5f)
        private val PROMO_WHEEL = Color(0.035f, 0.055f, 0.075f, 1f)
        private val PROMO_RED = Color(0.84f, 0.16f, 0.2f, 1f)
        private val PROMO_GLASS = Color(0.16f, 0.31f, 0.43f, 1f)
        private val PROMO_LIGHT = Color(1f, 0.91f, 0.62f, 1f)
        private val FRONT_CAR_OUTLINE = Color.valueOf("70202A")
        private val FRONT_CAR_RED = Color.valueOf("D92532")
        private val FRONT_CAR_HOOD = Color.valueOf("F13A43")
        private val FRONT_CAR_GLASS = Color.valueOf("142F45")
        private val FRONT_CAR_GLASS_HIGHLIGHT = Color.valueOf("4E829D")
        private val FRONT_CAR_LIGHT = Color.valueOf("FFF0B1")
        private val FRONT_CAR_GRILLE = Color.valueOf("1A2630")
        private val FRONT_CAR_CHROME = Color.valueOf("B7D6E4")
        const val PROMO_BODY_WIDTH_RATIO = 0.42f
        const val PROMO_BODY_LENGTH_RATIO = 0.88f
        const val PROMO_SHADOW_GROWTH = 0.025f
        const val PROMO_SHADOW_OFFSET = 0.02f
        const val PROMO_WHEEL_WIDTH_RATIO = 0.14f
        const val PROMO_WHEEL_LENGTH_RATIO = 0.15f
        const val PROMO_WHEEL_OVERHANG = 0.72f
        const val PROMO_WHEEL_AXLE_RATIO = 0.25f
        const val PROMO_WINDOW_INSET = 0.16f
        const val PROMO_REAR_WINDOW_Y = 0.17f
        const val PROMO_FRONT_WINDOW_Y = 0.58f
        const val PROMO_WINDOW_LENGTH = 0.21f
        const val PROMO_LAMP_WIDTH = 0.14f
        const val PROMO_LAMP_X = 0.21f
        const val PROMO_FRONT_LAMP_Y = 0.89f
        const val PROMO_LAMP_LENGTH = 0.055f
        private val PARKING_SIGN_BLUE = Color(0.02f, 0.32f, 0.75f, 1f)
        private val CARD_BLUE = Color.valueOf("F7FAFC")
        private val PRESSED_CARD_BLUE = Color.valueOf("E8F0F4")
        private val CARD_GREY = Color.valueOf("EDF1F4")
        private val LOCKED_BORDER = Color.valueOf("C7D2D9")
        private val CARD_LOCK_TEXT = Color.valueOf("657986")
        private val CARD_NUMBER_COLOR = Color.valueOf("102D46")
        private val SETTINGS_ROW_SHADOW = Color(0.12f, 0.19f, 0.25f, 0.12f)
        private val SETTINGS_ROW_BORDER = Color.valueOf("D5E0E7")
        private val SETTINGS_ROW_FACE = Color.valueOf("FFFFFF")
        private val SETTINGS_ROW_TEXT_SHADOW = Color.valueOf("07194B")
        private const val SETTINGS_FEATURE_ROW_TEMPLATE = "ui/settings/settings-screen-feature-row.png"
        private val SETTINGS_FEATURE_FACE_BOTTOM = Color.valueOf("07194B")
        private val SETTINGS_FEATURE_ICON = Color.valueOf("FFD438")
        private val SUBSCRIPTION_ICON_RED = Color.valueOf("FF5364")
        private const val SUBSCRIPTION_TWO_PI = 6.2831855f
        private val SETTINGS_SWITCH_OFF = Color.valueOf("C8D2DA")
        private val GOLD = Color.valueOf("9B661F")
        private val TITLE = Color.valueOf("1D6269")
        private val MUTED = Color.valueOf("657986")
        private val VICTORY_BACKDROP_TINT = Color(0.008f, 0.018f, 0.045f, 0.52f)
        private val VICTORY_GLOW = Color(1f, 0.72f, 0.12f, 0.07f)
        private val VICTORY_MESSAGE_GLOW = Color.valueOf("FFEAA1")
        private val VICTORY_BUTTON_GOLD = Color.valueOf("D7B35A")
        private val VICTORY_GREEN_FACE = Color.valueOf("188044")
        private val VICTORY_GREEN_PRESSED = Color.valueOf("126536")
        private val VICTORY_GREEN_DISABLED = Color.valueOf("355B4A")
        private val VICTORY_DISABLED_TEXT = Color.valueOf("D4DEE4")
        private val VICTORY_ACTION_FACE = Color.valueOf("123B63")
        private val VICTORY_ACTION_PRESSED = Color.valueOf("0C2E4C")
        private val VICTORY_ACTION_DISABLED = Color.valueOf("253747")
        private val VICTORY_BLUE_SHADOW = Color.valueOf("052451")
        private val VICTORY_BLUE_BORDER = Color.valueOf("22DBFF")
        private val VICTORY_BLUE_FACE = Color.valueOf("0756C6")
        private val VICTORY_BLUE_PRESSED = Color.valueOf("06429A")
        private val VICTORY_BLUE_HIGHLIGHT = Color.valueOf("58EAFF")
        private val VICTORY_MOVE_SHADOW = Color.valueOf("03275A")
        private val VICTORY_MOVE_BORDER = Color.valueOf("24DFFF")
        private val VICTORY_MOVE_FACE = Color.valueOf("0873D1")
        private val VICTORY_CANNON_SHADOW = Color(0.04f, 0.03f, 0.12f, 0.55f)
        private val VICTORY_CANNON_GOLD = Color.valueOf("FFD847")
        private val VICTORY_CANNON_RED = Color.valueOf("F2344A")
        private val VICTORY_CANNON_MOUTH = Color.valueOf("301021")
        private val VICTORY_CONFETTI_COLORS = arrayOf(
            Color.valueOf("FFD44A"),
            Color.valueOf("FF684D"),
            Color.valueOf("42D7F5"),
            Color.valueOf("5BE17A"),
            Color.valueOf("F06BD5")
        )
        private val VICTORY_RESULTS_SHADOW = Color(0.02f, 0.08f, 0.15f, 0.38f)
        private val VICTORY_RESULTS_BORDER = Color.valueOf("D7B35A")
        private val VICTORY_RESULTS_FACE = Color.valueOf("08233F")
        private val VICTORY_RESULTS_DIVIDER = Color(0.78f, 0.82f, 0.88f, 0.22f)
        private val VICTORY_STAR_GLOW = Color(1f, 0.74f, 0.2f, 0.22f)
        private val VICTORY_STAR_SHADOW = Color.valueOf("071A2E")
        private val VICTORY_STAR_EARNED_EDGE = Color.valueOf("80520B")
        private val VICTORY_STAR_GOLD = Color.valueOf("E8AA20")
        private val VICTORY_STAR_HIGHLIGHT = Color.valueOf("FFE28A")
        private val VICTORY_STAR_EMPTY = Color.valueOf("354F6B")
        private val VICTORY_STAR_EMPTY_HIGHLIGHT = Color.valueOf("58728D")
        private val VICTORY_TITLE_OVERLINE = Color.valueOf("8FE4F2")
        private val VICTORY_TITLE_SHADOW = Color.valueOf("06162C")
        private val VICTORY_TITLE_TEXT = Color.valueOf("FFF2C8")
        private val TUTORIAL_TIP_GLOW = Color(0.02f, 0.72f, 1f, 0.24f)
        private val TUTORIAL_TIP_BORDER = Color.valueOf("29BFFF")
        private val TUTORIAL_TIP_FACE = Color.valueOf("072D68")
        private val TUTORIAL_TEXT_GREEN = Color.valueOf("65F52B")
        private val TUTORIAL_TEXT_YELLOW = Color.valueOf("FFD629")
        private const val TUTORIAL_TEXT_ITALIC_SHEAR = 0.12f
        private const val TUTORIAL_INSTRUCTION_FONT_SCALE = 1f
        private val TUTORIAL_START_SHADOW = Color.valueOf("042E32")
        private val TUTORIAL_START_GLOW = Color(0.48f, 1f, 0.02f, 0.24f)
        private val TUTORIAL_START_BORDER = Color.valueOf("B1FF00")
        private val TUTORIAL_START_FACE = Color.valueOf("16B900")
        private val TUTORIAL_START_PRESSED = Color.valueOf("0E9400")
        private val TUTORIAL_START_HIGHLIGHT = Color.valueOf("77FF28")
        private val TUTORIAL_NAV_DISABLED = Color.valueOf("9CB0C7")
        private val TUTORIAL_BOARD_GLOW = Color(0.02f, 0.78f, 1f, 0.42f)
        private val TUTORIAL_BOARD_BORDER = Color.valueOf("3DCFFF")
        private val TUTORIAL_BOARD_SURFACE = Color.valueOf("1A2E4E")
        private val TUTORIAL_BOARD_GRID = Color(0.72f, 0.89f, 1f, 0.44f)
        private val CITY_SKY = Color(0.3f, 0.68f, 0.89f, 1f)
        private val SPLASH_SKY_TOP = Color.valueOf("09285E")
        private val SPLASH_SKY_BOTTOM = Color.valueOf("F5B079")
        private val SPLASH_HORIZON = Color.valueOf("D98778")
        private val SPLASH_GROUND = Color.valueOf("102B57")
        private val SPLASH_ROAD = Color.valueOf("172844")
        private val SPLASH_SIDEWALK = Color.valueOf("526581")
        private val SPLASH_LANE_MARKING = Color.valueOf("F8E3B5")
        private val SPLASH_BRAND_BORDER = Color.valueOf("F4CB4B")
        private val SPLASH_BRAND_FACE = Color.valueOf("082857")
        private val SPLASH_BRAND_GOLD = Color.valueOf("FFE28A")
        private val SPLASH_BRAND_SWEEP = Color(1f, 0.94f, 0.72f, 0.9f)
        private val LOADING_SKY_TOP = Color.valueOf("EAF3F8")
        private val LOADING_SKY_BOTTOM = Color.valueOf("FBFDFE")
        private val LOADING_RAY = Color(0.2f, 0.54f, 0.64f, 0.035f)
        private val LOADING_HORIZON = Color.valueOf("DCEAF1")
        private val LOADING_CITY_BLUE = Color.valueOf("CFDDE5")
        private val LOADING_CITY_LIGHT = Color.valueOf("E0EAF0")
        private val LOADING_CITY_WINDOW = Color.valueOf("F5D58B")
        private val LOADING_GROUND = Color.valueOf("39A947")
        private val LOADING_GROUND_LIGHT = Color.valueOf("76C85C")
        private val HEDGE_DARK = Color.valueOf("20763E")
        private val PARKING_BORDER = Color.valueOf("F5FBFF")
        private val PARKING_ASPHALT = Color.valueOf("4B5962")
        private val STARTUP_BAR_SHADOW = Color(0.01f, 0.08f, 0.18f, 0.85f)
        private val STARTUP_BAR_TRACK = Color(0.015f, 0.075f, 0.16f, 0.96f)
        private val STARTUP_BAR_FILL = Color.valueOf("FFC928")
        private val STARTUP_GEAR = Color.valueOf("FFD02F")
        private val STARTUP_GEAR_HOLE = Color.valueOf("073B68")
        private val STARTUP_CYAN = Color.valueOf("48DFFF")
        private val STARTUP_GREEN = Color.valueOf("42E36D")
        private val STARTUP_PENDING = Color.valueOf("91A4B5")
        private val PROGRESS_BORDER = Color.valueOf("C9D8E1")
        private val PROGRESS_TRACK = Color.valueOf("E7EEF2")
        private val CLOUD_COLOR = Color(1f, 1f, 1f, 0.62f)
        private const val CLOUD_SPRITE_PATH = "ui/clouds/animated-cloud.png"
        private const val ANIMATED_CLOUD_HEIGHT_RATIO = 0.5f
        private const val CITY_CLOUD_DRIFT_SPEED = 0.012f
        private val CITY_HORIZON = Color(0.63f, 0.8f, 0.67f, 1f)
        private val CITY_GROUND = Color(0.27f, 0.55f, 0.25f, 1f)
        private val CITY_ROAD = Color(0.2f, 0.23f, 0.28f, 1f)
        private val CITY_SIDEWALK = Color(0.65f, 0.67f, 0.58f, 1f)
        private val LANE_MARKING = Color(0.94f, 0.92f, 0.72f, 1f)
        private val PAGE_DOT = Color(0.78f, 0.86f, 0.91f, 1f)
    }
}

enum class LevelCardState {
    COMPLETED,
    CURRENT,
    UNLOCKED,
    LOCKED
}
