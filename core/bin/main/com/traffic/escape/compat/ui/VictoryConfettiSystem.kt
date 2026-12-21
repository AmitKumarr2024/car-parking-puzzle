package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import java.util.Random
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal enum class VictoryConfettiShape {
    RECTANGLE,
    RIBBON,
    STAR,
    DOT
}

internal class VictoryConfettiParticle {
    var active = false
    var x = 0f
    var y = 0f
    var age = 0f
    var highestY = 0f
    var velocityX = 0f
    var velocityY = 0f
    var rotation = 0f
    var rotationSpeed = 0f
    var size = 0f
    var colorIndex = 0
    var shape = VictoryConfettiShape.RECTANGLE
    var ambient = false
}

internal class VictoryConfettiSystem(
    private val maximumParticles: Int = 112
) {
    internal val particles = Array(maximumParticles) { VictoryConfettiParticle() }
    private val random = Random(0x5EED_1234L)
    private var elapsed = 0f
    private var nextBurstTime = 0f
    private var nextAmbientTime = AMBIENT_FIRST_DELAY_SECONDS
    private var burstRound = 0
    private val burstRounds = 4
    private val particlesPerCannonPerRound = 6
    private var viewportWidth = 0f
    private var viewportHeight = 0f

    internal val activeParticleCount: Int
        get() = particles.count(VictoryConfettiParticle::active)

    internal val hasFinishedLaunch: Boolean
        get() = burstRound >= burstRounds

    fun update(delta: Float, width: Float, height: Float) {
        if (viewportWidth != width || viewportHeight != height) reset()
        viewportWidth = width
        viewportHeight = height
        val safeDelta = delta.coerceIn(0f, 0.1f)
        elapsed += safeDelta
        while (burstRound < burstRounds && elapsed >= nextBurstTime) {
            spawnCornerBurst(width, height, left = true)
            spawnCornerBurst(width, height, left = false)
            burstRound++
            nextBurstTime += BURST_INTERVAL_SECONDS
        }
        while (elapsed >= nextAmbientTime) {
            spawnAmbientParticle(width, height)
            nextAmbientTime += AMBIENT_INTERVAL_SECONDS
        }
        val gravity = max(110f, height * GRAVITY_SCREEN_HEIGHTS_PER_SECOND_SQUARED)
        particles.forEach { particle ->
            if (!particle.active) return@forEach
            particle.age += safeDelta
            particle.velocityY -= gravity * safeDelta
            particle.x += particle.velocityX * safeDelta
            particle.y += particle.velocityY * safeDelta
            particle.highestY = max(particle.highestY, particle.y)
            particle.rotation += particle.rotationSpeed * safeDelta
            val margin = particle.size * 4f
            if (particle.y < -margin || particle.x < -margin || particle.x > width + margin ||
                particle.age >= MAX_PARTICLE_AGE_SECONDS
            ) {
                particle.active = false
            }
        }
    }

    fun draw(shapes: ShapeRenderer) {
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        particles.forEach { particle ->
            if (!particle.active) return@forEach
            shapes.color = COLORS[particle.colorIndex]
            when (particle.shape) {
                VictoryConfettiShape.RECTANGLE ->
                    drawRectangle(shapes, particle, particle.size, particle.size * 0.52f)
                VictoryConfettiShape.RIBBON -> {
                    drawRectangle(shapes, particle, particle.size * 0.52f, particle.size * 1.35f)
                    drawRectangle(
                        shapes,
                        particle,
                        particle.size * 0.52f,
                        particle.size * 0.62f,
                        particle.size * 0.42f
                    )
                }
                VictoryConfettiShape.STAR -> drawStar(shapes, particle)
                VictoryConfettiShape.DOT ->
                    shapes.circle(particle.x, particle.y, particle.size * 0.34f, 10)
            }
        }
        shapes.end()
    }

    fun reset() {
        particles.forEach { it.active = false }
        elapsed = 0f
        nextBurstTime = 0f
        nextAmbientTime = AMBIENT_FIRST_DELAY_SECONDS
        burstRound = 0
        viewportWidth = 0f
        viewportHeight = 0f
    }

    private fun spawnCornerBurst(width: Float, height: Float, left: Boolean) {
        repeat(particlesPerCannonPerRound) { index ->
            val particle = nextInactive() ?: return
            val towardCenter = if (left) 1f else -1f
            particle.active = true
            particle.x = if (left) width * 0.035f else width * 0.965f
            particle.y = height * 0.045f
            val spread = (random.nextFloat() - 0.5f) * 0.22f
            particle.velocityX = towardCenter * width * (0.13f + random.nextFloat() * 0.2f) +
                width * spread
            particle.velocityY = height * (1.5f + random.nextFloat() * 0.15f)
            particle.rotation = random.nextFloat() * 360f
            particle.rotationSpeed = (random.nextFloat() - 0.5f) * 520f
            particle.size = max(5f, min(width, height) * (0.01f + random.nextFloat() * 0.015f))
            particle.colorIndex = (burstRound + index + random.nextInt(COLORS.size)) % COLORS.size
            particle.shape = when ((burstRound + index) % 5) {
                0 -> VictoryConfettiShape.STAR
                1, 4 -> VictoryConfettiShape.RIBBON
                else -> VictoryConfettiShape.RECTANGLE
            }
            particle.ambient = false
            particle.age = 0f
            particle.highestY = particle.y
        }
    }

    private fun spawnAmbientParticle(width: Float, height: Float) {
        val particle = nextInactive() ?: return
        particle.active = true
        particle.ambient = true
        particle.x = width * (0.08f + random.nextFloat() * 0.84f)
        particle.y = height * 1.02f
        particle.velocityX = (random.nextFloat() - 0.5f) * width * 0.12f
        particle.velocityY = -height * (0.08f + random.nextFloat() * 0.1f)
        particle.rotation = random.nextFloat() * 360f
        particle.rotationSpeed = (random.nextFloat() - 0.5f) * 420f
        particle.size = max(4f, min(width, height) * (0.008f + random.nextFloat() * 0.008f))
        particle.colorIndex = random.nextInt(COLORS.size)
        particle.shape = when (random.nextInt(4)) {
            0 -> VictoryConfettiShape.STAR
            1 -> VictoryConfettiShape.DOT
            2 -> VictoryConfettiShape.RIBBON
            else -> VictoryConfettiShape.RECTANGLE
        }
        particle.age = 0f
        particle.highestY = particle.y
    }

    private fun nextInactive(): VictoryConfettiParticle? =
        particles.firstOrNull { !it.active }

    private fun drawRectangle(
        shapes: ShapeRenderer,
        particle: VictoryConfettiParticle,
        width: Float,
        height: Float,
        xOffset: Float = 0f
    ) {
        val radians = Math.toRadians(particle.rotation.toDouble())
        val offsetX = cos(radians).toFloat() * xOffset
        val offsetY = sin(radians).toFloat() * xOffset
        shapes.rect(
            particle.x - width / 2f + offsetX,
            particle.y - height / 2f + offsetY,
            width / 2f,
            height / 2f,
            width,
            height,
            1f,
            1f,
            particle.rotation
        )
    }

    private fun drawStar(shapes: ShapeRenderer, particle: VictoryConfettiParticle) {
        val angle = Math.toRadians(particle.rotation.toDouble())
        var index = 0
        while (index < 5) {
            val a1 = angle + index * Math.PI * 0.4
            val a2 = angle + (index + 1) * Math.PI * 0.4
            val innerA = angle + index * Math.PI * 0.4 + Math.PI * 0.2
            val outerRadius = particle.size * 0.62f
            val innerRadius = particle.size * 0.27f
            shapes.triangle(
                particle.x,
                particle.y,
                particle.x + cos(a1).toFloat() * outerRadius,
                particle.y + sin(a1).toFloat() * outerRadius,
                particle.x + cos(innerA).toFloat() * innerRadius,
                particle.y + sin(innerA).toFloat() * innerRadius
            )
            shapes.triangle(
                particle.x,
                particle.y,
                particle.x + cos(innerA).toFloat() * innerRadius,
                particle.y + sin(innerA).toFloat() * innerRadius,
                particle.x + cos(a2).toFloat() * outerRadius,
                particle.y + sin(a2).toFloat() * outerRadius
            )
            index++
        }
    }

    companion object {
        private const val BURST_INTERVAL_SECONDS = 0.085f
        private const val AMBIENT_FIRST_DELAY_SECONDS = 0.8f
        private const val AMBIENT_INTERVAL_SECONDS = 0.65f
        private const val GRAVITY_SCREEN_HEIGHTS_PER_SECOND_SQUARED = 1.35f
        private const val MAX_PARTICLE_AGE_SECONDS = 7f

        private val COLORS = arrayOf(
            Color.valueOf("FFD447"),
            Color.valueOf("FF5F68"),
            Color.valueOf("43D9D1"),
            Color.valueOf("5DAEFF"),
            Color.valueOf("B66CFF"),
            Color.valueOf("81E36B"),
            Color.WHITE
        )
    }
}
