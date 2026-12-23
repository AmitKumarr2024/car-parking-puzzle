package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import kotlin.math.cos
import kotlin.math.sin

internal fun drawGlossArcBand(
    shapes: ShapeRenderer,
    centerX: Float,
    centerY: Float,
    outerRadius: Float,
    innerRadius: Float,
    startDegrees: Float,
    sweepDegrees: Float,
    segments: Int,
    color: Color
) {
    shapes.color = color
    repeat(segments) { index ->
        val startAngle = Math.toRadians(
            (startDegrees + sweepDegrees * index / segments).toDouble()
        )
        val endAngle = Math.toRadians(
            (startDegrees + sweepDegrees * (index + 1) / segments).toDouble()
        )
        val startCos = cos(startAngle).toFloat()
        val startSin = sin(startAngle).toFloat()
        val endCos = cos(endAngle).toFloat()
        val endSin = sin(endAngle).toFloat()
        val outerStartX = centerX + outerRadius * startCos
        val outerStartY = centerY + outerRadius * startSin
        val outerEndX = centerX + outerRadius * endCos
        val outerEndY = centerY + outerRadius * endSin
        val innerStartX = centerX + innerRadius * startCos
        val innerStartY = centerY + innerRadius * startSin
        val innerEndX = centerX + innerRadius * endCos
        val innerEndY = centerY + innerRadius * endSin

        shapes.triangle(
            outerStartX,
            outerStartY,
            outerEndX,
            outerEndY,
            innerStartX,
            innerStartY
        )
        shapes.triangle(
            outerEndX,
            outerEndY,
            innerEndX,
            innerEndY,
            innerStartX,
            innerStartY
        )
    }
}
