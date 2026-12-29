package com.traffic.escape.compat.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.traffic.escape.compat.settings.UiSettingsRepository
import com.traffic.escape.compat.ui.MIN_UI_TOUCH_TARGET
import com.traffic.escape.compat.ui.SETTINGS_ICON_ABOUT_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_BACK_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_CLOCK_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_GEAR_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_PRIVACY_PATH
import com.traffic.escape.compat.ui.SETTINGS_ICON_SOUND_PATH
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.UiBackdrop
import kotlin.math.max
import kotlin.math.min

internal data class PrivacyPolicyScreenLayout(
    val backButton: UiBounds,
    val panel: UiBounds,
    val content: UiBounds,
    val titleRibbon: UiBounds,
    val shieldEmblem: UiBounds,
    val updatedDate: UiBounds,
    val bottomDecoration: UiBounds,
    val scrollTrack: UiBounds,
    val textScale: Float,
    val lineHeight: Float,
    val scale: Float
)

internal fun privacyPolicyScreenLayout(width: Float, height: Float): PrivacyPolicyScreenLayout {
    require(width > 0f && height > 0f)
    val scale = min(width / 410f, height / 860f).coerceIn(0.7f, 1.3f)
    val panelWidth = min(width * 0.94f, 620f)
    val backSize = max(MIN_UI_TOUCH_TARGET, min(52f * scale, panelWidth * 0.16f))
    val shieldSize = (58f * scale).coerceIn(48f, 64f)
    val panelBottom = height * 0.035f
    val panelTop = min(height * 0.91f, height - max(backSize, shieldSize) - 12f * scale)
    val panel = UiBounds((width - panelWidth) / 2f, panelBottom, panelWidth, panelTop - panelBottom)
    val backButton = UiBounds(panel.left + 5f * scale, panel.top + 10f * scale, backSize, backSize)
    val titleRibbonWidth = min(panel.width * 0.76f, 370f * scale)
    val titleRibbonHeight = max(38f, 50f * scale)
    val titleRibbon = UiBounds(
        (width - titleRibbonWidth) / 2f,
        panel.top - 92f * scale,
        titleRibbonWidth,
        titleRibbonHeight
    )
    val shieldEmblem = UiBounds(
        (width - shieldSize) / 2f,
        panel.top + 8f * scale,
        shieldSize,
        shieldSize
    )
    val dateHeight = max(30f, 32f * scale)
    val dateWidth = min(panel.width * 0.72f, 350f * scale)
    val updatedDate = UiBounds(
        (width - dateWidth) / 2f,
        titleRibbon.bottom - 18f * scale - dateHeight,
        dateWidth,
        dateHeight
    )
    val footerHeight = min(panel.width * 130f / 440f, panel.height * 0.28f)
    val bottomDecoration = UiBounds(panel.left, panel.bottom, panel.width, footerHeight)
    val contentBottom = bottomDecoration.top + max(24f * scale, height * 0.045f)
    val contentTop = panel.top - min(185f * scale, panel.height * 0.43f)
    val horizontalInset = min(21f * scale, panel.width * 0.065f)
    val scrollTrackWidth = max(3f, 4f * scale)
    val scrollTrack = UiBounds(
        panel.right - 13f * scale - scrollTrackWidth,
        contentBottom,
        scrollTrackWidth,
        (contentTop - contentBottom).coerceAtLeast(80f)
    )
    val content = UiBounds(
        panel.left + horizontalInset,
        contentBottom,
        scrollTrack.left - 10f * scale - (panel.left + horizontalInset),
        (contentTop - contentBottom).coerceAtLeast(80f)
    )
    return PrivacyPolicyScreenLayout(
        backButton = backButton,
        panel = panel,
        content = content,
        titleRibbon = titleRibbon,
        shieldEmblem = shieldEmblem,
        updatedDate = updatedDate,
        bottomDecoration = bottomDecoration,
        scrollTrack = scrollTrack,
        textScale = 0.78f * scale.coerceIn(0.9f, 1.1f),
        lineHeight = max(18f, min(height * 0.026f, 25f)),
        scale = scale
    )
}

class PrivacyPolicyScreen(
    textures: Map<String, Texture>,
    environmentTextures: Map<String, Texture>,
    uiSettings: UiSettingsRepository,
    private val onBack: () -> Unit,
    private val actionHandler: AboutActionHandler,
    private val privacyOptionsAvailable: Boolean = false,
    private val onPrivacyOptions: () -> Unit = {}
) : UiGameScreen(textures, environmentTextures, uiSettings = uiSettings) {
    private var contentItems: List<PrivacyPolicyItem> = emptyList()
    private var contentLayoutKey: List<Float> = emptyList()
    private var contentPrivacyOptionsAvailable = false
    private var scrollOffset = 0f
    private var gesturePointer = -1
    private var gestureStartY = 0f
    private var gestureStartScroll = 0f
    private var gestureMoved = false
    private var linkPressed = false
    private var feedback: String? = null
    private var googlePolicyLinkBounds: UiBounds? = null
    private var privacyOptionsBounds: UiBounds? = null

    private val layout: PrivacyPolicyScreenLayout
        get() = privacyPolicyScreenLayout(ui.viewport.worldWidth, ui.viewport.worldHeight)

    override val input: InputProcessor = object : InputAdapter() {
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            refreshContentItems()
            val point = ui.unproject(screenX, screenY)
            val current = layout
            return when {
                buttonContains(current.backButton, point.x, point.y) ->
                    pressButton(pointer, current.backButton, point.x, point.y)
                current.content.contains(point.x, point.y) -> {
                    gesturePointer = pointer
                    gestureStartY = point.y
                    gestureStartScroll = scrollOffset
                    gestureMoved = false
                    linkPressed = googlePolicyLinkBounds?.contains(point.x, point.y) == true ||
                        privacyOptionsBounds?.contains(point.x, point.y) == true
                    true
                }
                else -> false
            }
        }

        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
            if (pointer != gesturePointer || pointer != 0) return false
            val point = ui.unproject(screenX, screenY)
            if (kotlin.math.abs(point.y - gestureStartY) > SCROLL_START_THRESHOLD) {
                gestureMoved = true
            }
            if (gestureMoved) {
                scrollOffset = clampScroll(
                    gestureStartScroll + point.y - gestureStartY,
                    maximumScrollOffset()
                )
                linkPressed = false
            }
            return true
        }

        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
            if (pointer != 0 || button != 0) return false
            val point = ui.unproject(screenX, screenY)
            val releasedButton = releaseButton(pointer, point.x, point.y)
            if (releasedButton != null) uiSettings.vibrateIfEnabled()
            if (releasedButton == layout.backButton) {
                onBack()
            } else if (
                gesturePointer == pointer &&
                !gestureMoved &&
                linkPressed &&
                (googlePolicyLinkBounds?.contains(point.x, point.y) == true ||
                    privacyOptionsBounds?.contains(point.x, point.y) == true)
            ) {
                when {
                    googlePolicyLinkBounds?.contains(point.x, point.y) == true ->
                        openGooglePrivacyPolicy()
                    privacyOptionsBounds?.contains(point.x, point.y) == true -> {
                        feedback = null
                        onPrivacyOptions()
                    }
                }
            }
            gesturePointer = -1
            gestureMoved = false
            linkPressed = false
            return true
        }

        override fun scrolled(amountX: Float, amountY: Float): Boolean {
            refreshContentItems()
            scrollOffset = clampScroll(
                scrollOffset + amountY * layout.lineHeight * SCROLL_WHEEL_LINES,
                maximumScrollOffset()
            )
            return true
        }

        override fun keyDown(keycode: Int): Boolean = backKey(keycode, onBack)
    }

    override fun render(delta: Float) {
        refreshContentItems()
        val current = layout
        val maximumScroll = maximumScrollOffset()
        scrollOffset = clampScroll(scrollOffset, maximumScroll)
        googlePolicyLinkBounds = null
        privacyOptionsBounds = null

        ui.begin(backdrop = UiBackdrop.CITY)
        ui.drawDimOverlay(0.12f)
        drawPolicyPanel(current.panel, current.scale)
        ui.drawSprite(BOTTOM_DECORATION_ASSET, current.bottomDecoration)
        ui.drawFittedSpriteExact(
            SETTINGS_BACK_ASSET,
            current.backButton,
            pressed = buttonPressed(current.backButton)
        )
        val backIconSize = current.backButton.width * 0.58f
        ui.drawFittedSpriteExact(
            SETTINGS_ICON_BACK_PATH,
            UiBounds(
                current.backButton.left + (current.backButton.width - backIconSize) / 2f,
                current.backButton.bottom + (current.backButton.height - backIconSize) / 2f,
                backIconSize,
                backIconSize
            )
        )
        drawPolicyHeader(current)

        ui.drawClipped(current.content) {
            var top = current.content.top - CONTENT_TOP_INSET + scrollOffset
            contentItems.forEach { item ->
                val bottom = top - item.height
                if (bottom < current.content.top && top > current.content.bottom) {
                    when (item.kind) {
                        PrivacyPolicyItemKind.HEADING ->
                            drawSectionHeader(current, item, bottom)
                        PrivacyPolicyItemKind.PARAGRAPH -> ui.drawText(
                            item.text,
                            current.content.left + current.content.width / 2f,
                            bottom + item.height * 0.18f,
                            BODY_TEXT,
                            current.textScale,
                            current.content.width - current.scale * 6f,
                            item.height * 0.88f,
                            leftAligned = true
                        )
                        PrivacyPolicyItemKind.LINK -> {
                            val bounds = inlineActionBounds(current, bottom, item.height)
                            googlePolicyLinkBounds = bounds
                            drawInlineAction(
                                current,
                                bounds,
                                item.text,
                                SETTINGS_ICON_PRIVACY_PATH,
                                linkPressed && googlePolicyLinkBounds == bounds
                            )
                            ui.registerAccessibleButton(
                                "Open Google's Privacy Policy at ${PrivacyPolicyContent.GOOGLE_PRIVACY_POLICY_URL}",
                                bounds
                            )
                        }
                        PrivacyPolicyItemKind.PRIVACY_OPTIONS -> {
                            val bounds = inlineActionBounds(current, bottom, item.height)
                            privacyOptionsBounds = bounds
                            drawInlineAction(
                                current,
                                bounds,
                                item.text,
                                SETTINGS_ICON_GEAR_PATH,
                                linkPressed && privacyOptionsBounds == bounds
                            )
                            ui.registerAccessibleButton("Open Google ad privacy choices", bounds)
                        }
                    }
                }
                top = bottom - item.gapAfter
            }
        }
        if (maximumScroll > 0f) drawScrollIndicator(current, maximumScroll)
        if (!feedback.isNullOrBlank()) {
            ui.drawText(
                feedback.orEmpty(),
                current.panel.left + current.panel.width / 2f,
                current.content.bottom + 4f * current.scale,
                GOLD_TEXT,
                0.58f * current.scale,
                current.panel.width * 0.84f,
                maxHeight = 20f * current.scale
            )
        }
        ui.registerAccessibleButton("Back to Settings", current.backButton)
        ui.registerAccessibleText(accessibilityPolicyText(), current.content)
        ui.registerAccessibleText(
            "Last updated: ${PrivacyPolicyContent.LAST_UPDATED}",
            current.updatedDate
        )
        ui.finishFrame(delta)
    }

    private fun drawPolicyPanel(bounds: UiBounds, scale: Float) {
        val radius = min(bounds.height * 0.045f, 30f * scale)
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left, bounds.bottom - 5f * scale, bounds.width, bounds.height),
            PANEL_SHADOW,
            radius
        )
        ui.drawSolidRoundedRect(bounds, PANEL_GLOW, radius)
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left + 3f * scale,
                bounds.bottom + 3f * scale,
                bounds.width - 6f * scale,
                bounds.height - 6f * scale
            ),
            PANEL_EDGE,
            max(1f, radius - 2f * scale)
        )
        ui.drawSolidRoundedRect(
            UiBounds(
                bounds.left + 7f * scale,
                bounds.bottom + 7f * scale,
                bounds.width - 14f * scale,
                bounds.height - 14f * scale
            ),
            PANEL_FACE,
            max(1f, radius - 5f * scale)
        )
    }

    private fun drawPolicyHeader(current: PrivacyPolicyScreenLayout) {
        val shield = current.shieldEmblem
        ui.drawFittedSpriteExact(SETTINGS_ICON_PRIVACY_PATH, shield)
        val lockSize = shield.width * 0.36f
        ui.drawFittedSpriteExact(
            LOCK_ICON_PATH,
            UiBounds(
                shield.left + (shield.width - lockSize) / 2f,
                shield.bottom + shield.height * 0.27f,
                lockSize,
                lockSize
            )
        )

        val ribbon = current.titleRibbon
        val ribbonRadius = ribbon.height * 0.22f
        ui.drawSolidRoundedRect(
            UiBounds(ribbon.left - 4f * current.scale, ribbon.bottom - 3f * current.scale,
                ribbon.width + 8f * current.scale, ribbon.height + 2f * current.scale),
            GOLD_DARK,
            ribbonRadius
        )
        ui.drawSolidRoundedRect(ribbon, GOLD, ribbonRadius)
        ui.drawSolidRoundedRect(
            UiBounds(ribbon.left + 3f * current.scale, ribbon.bottom + 3f * current.scale,
                ribbon.width - 6f * current.scale, ribbon.height - 6f * current.scale),
            HEADER_FACE,
            max(1f, ribbonRadius - 2f * current.scale)
        )
        ui.drawTextCenteredInBounds(
            "PRIVACY POLICY",
            ribbon,
            color = Color.WHITE,
            fontScale = 1.12f * current.scale,
            maxWidth = ribbon.width * 0.88f,
            maxHeight = ribbon.height * 0.7f,
            bold = true,
        )

        val date = current.updatedDate
        ui.drawSolidRoundedRect(date, DATE_BORDER, date.height / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(date.left + 2f * current.scale, date.bottom + 2f * current.scale,
                date.width - 4f * current.scale, date.height - 4f * current.scale),
            DATE_FACE,
            date.height / 2f
        )
        val dateIconSize = (20f * current.scale).coerceIn(18f, 24f)
        val dateIconBounds = UiBounds(
            date.left + 8f * current.scale,
            date.bottom + (date.height - dateIconSize) / 2f,
            dateIconSize,
            dateIconSize
        )
        ui.drawFittedSpriteExact(CALENDAR_ICON_PATH, dateIconBounds)
        val textLeft = dateIconBounds.right + 6f * current.scale
        val textWidth = date.right - textLeft - 7f * current.scale
        ui.drawTextCenteredInBounds(
            "Last updated: ${PrivacyPolicyContent.LAST_UPDATED}",
            UiBounds(textLeft, date.bottom, textWidth, date.height),
            color = Color.WHITE,
            fontScale = 0.64f * current.scale,
            maxWidth = textWidth,
            maxHeight = date.height * 0.72f,
            bold = true
        )
    }

    private fun drawSectionHeader(
        current: PrivacyPolicyScreenLayout,
        item: PrivacyPolicyItem,
        bottom: Float
    ) {
        val scale = current.scale
        val bounds = UiBounds(current.content.left, bottom, current.content.width, item.height)
        val radius = bounds.height * 0.42f
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left, bounds.bottom - 2f * scale, bounds.width, bounds.height),
            PANEL_SHADOW,
            radius
        )
        ui.drawSolidRoundedRect(bounds, HEADER_BORDER, radius)
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + 2f * scale, bounds.bottom + 2f * scale,
                bounds.width - 4f * scale, bounds.height - 4f * scale),
            HEADER_FACE,
            max(1f, radius - 2f * scale)
        )
        val containerSize = min(bounds.height * 0.84f, 36f * scale)
        val iconSize = (23f * scale).coerceIn(20f, 26f)
        val iconContainer = UiBounds(
            bounds.left + 5f * scale,
            bounds.bottom + (bounds.height - containerSize) / 2f,
            containerSize,
            containerSize
        )
        ui.drawSolidRoundedRect(iconContainer, ICON_BORDER, containerSize / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(iconContainer.left + 2f * scale, iconContainer.bottom + 2f * scale,
                iconContainer.width - 4f * scale, iconContainer.height - 4f * scale),
            ICON_FACE,
            containerSize / 2f
        )
        ui.drawFittedSpriteExact(
            sectionIconPath(item.text),
            UiBounds(
                iconContainer.left + (containerSize - iconSize) / 2f,
                iconContainer.bottom + (containerSize - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        val textLeft = iconContainer.right + 8f * scale
        val textWidth = bounds.right - textLeft - 8f * scale
        ui.drawTextCenteredInBounds(
            item.text,
            UiBounds(textLeft, bounds.bottom, textWidth, bounds.height),
            color = GOLD_TEXT,
            fontScale = 1.05f * scale,
            maxWidth = textWidth,
            maxHeight = bounds.height * 0.76f,
            bold = true,
            leftAligned = true
        )
    }

    private fun sectionIconPath(heading: String): String = when (heading.substringBefore('.')) {
        "1", "7", "10" -> SETTINGS_ICON_ABOUT_PATH
        "2", "4" -> SETTINGS_ICON_PRIVACY_PATH
        "3" -> SETTINGS_ICON_SOUND_PATH
        "5" -> COIN_ICON_PATH
        "6" -> SETTINGS_ICON_GEAR_PATH
        "8" -> SETTINGS_ICON_GEAR_PATH
        "9" -> SETTINGS_ICON_CLOCK_PATH
        else -> SETTINGS_ICON_PRIVACY_PATH
    }

    private fun inlineActionBounds(
        current: PrivacyPolicyScreenLayout,
        bottom: Float,
        height: Float
    ) = UiBounds(
        current.content.left + 2f * current.scale,
        bottom + 2f * current.scale,
        current.content.width - 4f * current.scale,
        height - 4f * current.scale
    )

    private fun drawInlineAction(
        current: PrivacyPolicyScreenLayout,
        bounds: UiBounds,
        label: String,
        iconPath: String,
        pressed: Boolean
    ) {
        val scale = current.scale
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left, bounds.bottom - 2f * scale, bounds.width, bounds.height),
            PANEL_SHADOW,
            bounds.height / 2f
        )
        ui.drawSolidRoundedRect(bounds, ACTION_BORDER, bounds.height / 2f)
        ui.drawSolidRoundedRect(
            UiBounds(bounds.left + 2f * scale, bounds.bottom + 2f * scale,
                bounds.width - 4f * scale, bounds.height - 4f * scale),
            if (pressed) ACTION_PRESSED else ACTION_FACE,
            bounds.height / 2f
        )
        val iconSize = (22f * scale).coerceIn(20f, 26f)
        ui.drawFittedSpriteExact(
            iconPath,
            UiBounds(
                bounds.left + 9f * scale,
                bounds.bottom + (bounds.height - iconSize) / 2f,
                iconSize,
                iconSize
            )
        )
        val textLeft = bounds.left + 9f * scale + iconSize + 8f * scale
        val textWidth = bounds.right - textLeft - 8f * scale
        ui.drawTextCenteredInBounds(
            label,
            UiBounds(textLeft, bounds.bottom, textWidth, bounds.height),
            color = Color.WHITE,
            fontScale = 0.7f * scale,
            maxWidth = textWidth,
            maxHeight = bounds.height * 0.65f,
            bold = true,
            leftAligned = true
        )
    }

    private fun openGooglePrivacyPolicy() {
        feedback = null
        actionHandler.launch(AboutAction.GOOGLE_PRIVACY_POLICY) {
            Gdx.app.postRunnable {
                feedback = "Unable to open the link. Check your connection and try again."
            }
        }
    }

    private fun refreshContentItems() {
        val current = layout
        val key = listOf(
            current.content.width,
            current.lineHeight,
            current.textScale * uiSettings.settings.uiScale
        )
        if (key == contentLayoutKey &&
            contentPrivacyOptionsAvailable == privacyOptionsAvailable
        ) {
            return
        }
        contentLayoutKey = key
        contentPrivacyOptionsAvailable = privacyOptionsAvailable
        contentItems = buildPrivacyPolicyItems(
            current.content.width,
            current.textScale * uiSettings.settings.uiScale,
            current.lineHeight,
            includePrivacyOptions = privacyOptionsAvailable
        )
        scrollOffset = clampScroll(scrollOffset, maximumScrollOffset())
    }

    private fun maximumScrollOffset(): Float {
        val totalContentHeight = contentItems.sumOf { (it.height + it.gapAfter).toDouble() }.toFloat()
        return (totalContentHeight + CONTENT_TOP_INSET - layout.content.height).coerceAtLeast(0f)
    }

    private fun drawScrollIndicator(current: PrivacyPolicyScreenLayout, maximumScroll: Float) {
        val track = current.scrollTrack
        val trackWidth = track.width
        val thumbHeight = (track.height * track.height /
            (maximumScroll + track.height + CONTENT_TOP_INSET))
            .coerceIn(26f * current.scale, track.height)
        val travel = track.height - thumbHeight
        val thumbBottom = track.top - thumbHeight -
            travel * (scrollOffset / maximumScroll).coerceIn(0f, 1f)
        ui.drawSolidRoundedRect(track, SCROLL_TRACK_COLOR, trackWidth)
        ui.drawSolidRoundedRect(
            UiBounds(track.left - current.scale, thumbBottom, track.width + 2f * current.scale, thumbHeight),
            SCROLL_GLOW,
            trackWidth + 2f * current.scale
        )
        ui.drawSolidRoundedRect(
            UiBounds(track.left, thumbBottom, track.width, thumbHeight),
            SCROLL_THUMB_COLOR,
            trackWidth
        )
    }

    private fun accessibilityPolicyText(): String = buildString {
        append("Privacy Policy. Last updated ${PrivacyPolicyContent.LAST_UPDATED}. ")
        PrivacyPolicyContent.sections.forEach { section ->
            append(section.heading)
            append(". ")
            section.paragraphs.forEach { paragraph ->
                append(paragraph)
                append(' ')
            }
            if (section.linkLabel != null) {
                append("Google Privacy Policy: ")
                append(PrivacyPolicyContent.GOOGLE_PRIVACY_POLICY_URL)
                append(". ")
            }
        }
    }

    private fun clampScroll(value: Float, maximum: Float): Float =
        value.coerceIn(0f, maximum)

    private companion object {
        const val CONTENT_TOP_INSET = 12f
        const val SCROLL_START_THRESHOLD = 8f
        const val SCROLL_WHEEL_LINES = 3f
        const val SETTINGS_BACK_ASSET = "ui/settings/settings-screen-back-button-clean.png"
        const val BOTTOM_DECORATION_ASSET = "ui/settings/settings-screen-panel-footer.png"
        const val CALENDAR_ICON_PATH = "ui/daily-challenges/calendar-icon.png"
        const val COIN_ICON_PATH = "ui/icons/coin-icon.png"
        const val LOCK_ICON_PATH = "ui/icons/lock-icon.png"
        val PANEL_SHADOW = Color.valueOf("010816").also { it.a = 0.12f }
        val PANEL_GLOW = Color.valueOf("22C8FF").also { it.a = 0.1f }
        val PANEL_EDGE = Color.valueOf("0873C7").also { it.a = 0.18f }
        val PANEL_FACE = Color.valueOf("001E48").also { it.a = 0.22f }
        val GOLD = Color.valueOf("FFC83D")
        val GOLD_DARK = Color.valueOf("A76513")
        val GOLD_TEXT = Color.valueOf("FFD23F")
        val BODY_TEXT = Color.valueOf("F3F7FF")
        val DATE_BORDER = Color.valueOf("079AE7")
        val DATE_FACE = Color.valueOf("073D7C")
        val HEADER_BORDER = Color.valueOf("168BE0")
        val HEADER_FACE = Color.valueOf("073D7C")
        val ICON_BORDER = Color.valueOf("31C7FF")
        val ICON_FACE = Color.valueOf("064C8B")
        val ACTION_BORDER = Color.valueOf("1AB9F3")
        val ACTION_FACE = Color.valueOf("073D7C")
        val ACTION_PRESSED = Color.valueOf("0A3764")
        val SCROLL_TRACK_COLOR = Color.valueOf("1A5B91")
        val SCROLL_GLOW = Color.valueOf("1C9FE0")
        val SCROLL_THUMB_COLOR = Color.valueOf("FFC83D")
    }
}
