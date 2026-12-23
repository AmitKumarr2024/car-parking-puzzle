package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

private const val CLOSE_BUTTON_CIRCLE_SEGMENTS = 64
private const val CLOSE_BUTTON_CAP_SEGMENTS = 24

private val CLOSE_BUTTON_OUTER_RIM = Color.valueOf("0B2942")
private val CLOSE_BUTTON_RIM = Color.valueOf("17CFF2")
private val CLOSE_BUTTON_FACE = Color.valueOf("E92D3B")
private val CLOSE_BUTTON_PRESSED_FACE = Color.valueOf("D52737")

internal fun drawCloseButtonGraphic(
    shapes: ShapeRenderer,
    bounds: UiBounds,
    pressed: Boolean,
    unitsPerPixel: Float = 1f
) {
    val radius = minOf(bounds.width, bounds.height) * 0.5f
    val centerX = bounds.left + bounds.width * 0.5f
    val baseCenterY = bounds.bottom + bounds.height * 0.5f
    val centerY = baseCenterY - if (pressed) radius * 0.045f else 0f
    val crossThickness = minOf(radius * 0.22f, maxOf(radius * 0.17f, unitsPerPixel * 1.8f))
    val crossLength = radius * 0.84f

    shapes.begin(ShapeRenderer.ShapeType.Filled)
    shapes.color = CLOSE_BUTTON_OUTER_RIM
    shapes.circle(centerX, centerY, radius * 0.97f, CLOSE_BUTTON_CIRCLE_SEGMENTS)
    shapes.color = CLOSE_BUTTON_RIM
    shapes.circle(centerX, centerY, radius * 0.85f, CLOSE_BUTTON_CIRCLE_SEGMENTS)
    shapes.color = if (pressed) CLOSE_BUTTON_PRESSED_FACE else CLOSE_BUTTON_FACE
    shapes.circle(centerX, centerY, radius * 0.72f, CLOSE_BUTTON_CIRCLE_SEGMENTS)

    shapes.color = Color.WHITE
    drawCloseCross(shapes, centerX, centerY, crossLength, crossThickness * 0.76f)
    shapes.end()
}

private fun drawCloseCross(
    shapes: ShapeRenderer,
    centerX: Float,
    centerY: Float,
    length: Float,
    thickness: Float
) {
    val left = centerX - length * 0.5f
    val bottom = centerY - thickness * 0.5f
    val originX = length * 0.5f
    val originY = thickness * 0.5f
    shapes.rect(left, bottom, originX, originY, length, thickness, 1f, 1f, 45f)
    shapes.rect(left, bottom, originX, originY, length, thickness, 1f, 1f, -45f)
    val capOffset = length * 0.5f * 0.70710677f
    val capRadius = thickness * 0.5f
    shapes.circle(centerX - capOffset, centerY - capOffset, capRadius, CLOSE_BUTTON_CAP_SEGMENTS)
    shapes.circle(centerX - capOffset, centerY + capOffset, capRadius, CLOSE_BUTTON_CAP_SEGMENTS)
    shapes.circle(centerX + capOffset, centerY - capOffset, capRadius, CLOSE_BUTTON_CAP_SEGMENTS)
    shapes.circle(centerX + capOffset, centerY + capOffset, capRadius, CLOSE_BUTTON_CAP_SEGMENTS)
}
