package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.min

internal object NotificationBadge {
    private const val DIAMETER_RATIO = 0.36f
    private const val CORNER_OFFSET_RATIO = 0.1f
    private const val MAX_TEXT_WIDTH_RATIO = 0.82f
    private const val MAX_TEXT_HEIGHT_RATIO = 0.66f
    private const val CIRCLE_SEGMENTS = 96

    private val outerColor = Color.valueOf("9B2425")
    private val faceColor = Color.valueOf("F32B38")
    private val glyphLayout = GlyphLayout()

    fun bounds(parent: UiBounds): UiBounds {
        require(parent.width > 0f && parent.height > 0f) {
            "Notification badge parent bounds must have positive dimensions."
        }
        val diameter = min(parent.width, parent.height) * DIAMETER_RATIO
        val offset = diameter * CORNER_OFFSET_RATIO
        return UiBounds(
            parent.right - diameter + offset,
            parent.top - diameter + offset,
            diameter,
            diameter
        )
    }

    fun formatCount(count: Int): String {
        val safeCount = count.coerceAtLeast(0)
        return if (safeCount > 99) "99+" else safeCount.toString()
    }

    fun draw(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        bounds: UiBounds,
        count: Int,
        unitsPerPixel: Float,
        textScale: Float = 1f
    ) {
        require(bounds.width > 0f && bounds.height > 0f) {
            "Notification badge bounds must have positive dimensions."
        }
        require(unitsPerPixel > 0f && textScale > 0f) {
            "Notification badge text scale and pixel size must be positive."
        }

        val radius = min(bounds.width, bounds.height) * 0.5f
        val centerX = bounds.left + bounds.width * 0.5f
        val centerY = bounds.bottom + bounds.height * 0.5f
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = outerColor
        shapes.circle(centerX, centerY, radius * 0.97f, CIRCLE_SEGMENTS)
        shapes.color = faceColor
        shapes.circle(centerX, centerY, radius * 0.84f, CIRCLE_SEGMENTS)
        shapes.end()

        check(!batch.isDrawing) { "Notification badges must be drawn between sprite batches." }
        val originalScaleX = font.data.scaleX
        val originalScaleY = font.data.scaleY
        val originalColor = font.color.cpy()
        try {
            val text = formatCount(count)
            font.data.setScale(originalScaleX * textScale, originalScaleY * textScale)
            glyphLayout.setText(font, text)
            val fitScale = min(
                (bounds.width * MAX_TEXT_WIDTH_RATIO / glyphLayout.width).coerceAtMost(1f),
                (bounds.height * MAX_TEXT_HEIGHT_RATIO / glyphLayout.height).coerceAtMost(1f)
            )
            font.data.setScale(
                originalScaleX * textScale * fitScale,
                originalScaleY * textScale * fitScale
            )
            glyphLayout.setText(font, text)

            val textX = centerX - glyphLayout.width * 0.5f
            val baselineY = centerY + glyphLayout.height * 0.5f
            val boldOffset = min(bounds.width, bounds.height) * 0.025f
            val pixelTextX = GameFont.snapToPixel(textX, unitsPerPixel)
            val pixelBaselineY = GameFont.snapToPixel(baselineY, unitsPerPixel)

            font.color = Color.WHITE
            batch.begin()
            font.draw(batch, text, pixelTextX - boldOffset, pixelBaselineY)
            font.draw(batch, text, pixelTextX + boldOffset, pixelBaselineY)
            font.draw(batch, text, pixelTextX, pixelBaselineY)
            batch.end()
        } finally {
            if (batch.isDrawing) batch.end()
            font.data.setScale(originalScaleX, originalScaleY)
            font.color = originalColor
        }
    }
}
