package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

private const val CHARGE_BADGE_CIRCLE_SEGMENTS = 96

private val CHARGE_BADGE_OUTER_RIM = Color.valueOf("9B2425")
private val CHARGE_BADGE_FACE = Color.valueOf("F32B38")

internal fun drawChargeBadgeGraphic(shapes: ShapeRenderer, bounds: UiBounds) {
    val radius = minOf(bounds.width, bounds.height) * 0.5f
    val centerX = bounds.left + bounds.width * 0.5f
    val centerY = bounds.bottom + bounds.height * 0.5f

    shapes.begin(ShapeRenderer.ShapeType.Filled)
    shapes.color = CHARGE_BADGE_OUTER_RIM
    shapes.circle(centerX, centerY, radius * 0.97f, CHARGE_BADGE_CIRCLE_SEGMENTS)
    shapes.color = CHARGE_BADGE_FACE
    shapes.circle(centerX, centerY, radius * 0.84f, CHARGE_BADGE_CIRCLE_SEGMENTS)
    shapes.end()
}
