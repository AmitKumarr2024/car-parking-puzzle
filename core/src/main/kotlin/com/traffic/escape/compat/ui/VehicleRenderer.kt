package com.traffic.escape.compat.ui

import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.Vehicle
import kotlin.math.abs
import kotlin.math.min

internal data class SpriteFit(
    val width: Float,
    val height: Float
)

internal fun <T> spriteOrPlaceholder(spriteId: String, sprites: Map<String, T>, placeholder: T): T =
    sprites[spriteId] ?: placeholder

internal object VehicleSpriteLayout {
    fun fitForVehicle(vehicle: Vehicle, targetVehicleId: String, cellSize: Float): SpriteFit {
        val sourceBounds = CarSpriteCatalog.skinFor(vehicle, targetVehicleId).sprite.visibleBounds
        return fitForVehicle(
            vehicleLength = vehicle.length,
            cellSize = cellSize,
            sourceWidth = sourceBounds.width.toFloat(),
            sourceHeight = sourceBounds.height.toFloat()
        )
    }

    fun visibleFitForVehicle(vehicle: Vehicle, targetVehicleId: String, cellSize: Float): SpriteFit {
        val fit = fitForVehicle(vehicle, targetVehicleId, cellSize)
        return if (vehicle.orientation == Orientation.HORIZONTAL) {
            SpriteFit(fit.height, fit.width)
        } else {
            fit
        }
    }

    fun contactAdjustedPositions(
        vehicles: List<Vehicle>,
        targetVehicleId: String,
        cellSize: Float,
        positions: Map<String, RenderPosition>,
        movingVehicleId: String?,
        pinnedContactOffsets: Map<String, RenderPosition> = emptyMap(),
        preferredContactVehicleId: String? = null
    ): Map<String, RenderPosition> {
        val blockerPositions = vehicles.associate { vehicle ->
            val position = positions[vehicle.id] ?: RenderPosition(
                vehicle.row.toFloat(),
                vehicle.column.toFloat()
            )
            val pinnedOffset = pinnedContactOffsets[vehicle.id]
                ?.let { laneConstrainedOffset(vehicle, it) }
            vehicle.id to if (vehicle.id != movingVehicleId && pinnedOffset != null) {
                position.copy(
                    row = position.row + pinnedOffset.row,
                    column = position.column + pinnedOffset.column
                )
            } else {
                position
            }
        }
        return vehicles.associate { vehicle ->
            val position = blockerPositions.getValue(vehicle.id)
            val pinnedOffset = pinnedContactOffsets[vehicle.id]
                ?.let { laneConstrainedOffset(vehicle, it) }
            vehicle.id to when {
                vehicle.id == movingVehicleId && pinnedOffset != null -> position.copy(
                    row = position.row + pinnedOffset.row,
                    column = position.column + pinnedOffset.column
                )
                vehicle.id == movingVehicleId ->
                    contactAdjustedPosition(
                        vehicle,
                        targetVehicleId,
                        cellSize,
                        vehicles,
                        blockerPositions,
                        preferredContactVehicleId
                    )
                else -> position
            }
        }
    }

    fun contactAdjustedPosition(
        vehicle: Vehicle,
        targetVehicleId: String,
        cellSize: Float,
        vehicles: List<Vehicle>,
        positions: Map<String, RenderPosition>,
        preferredContactVehicleId: String? = null
    ): RenderPosition {
        require(cellSize > 0f)
        val position = positions[vehicle.id] ?: return RenderPosition(
            vehicle.row.toFloat(),
            vehicle.column.toFloat()
        )
        val ownFit = visibleFitForVehicle(vehicle, targetVehicleId, cellSize)
        val horizontal = vehicle.orientation == Orientation.HORIZONTAL
        val ownWidth = if (horizontal) vehicle.length.toFloat() else 1f
        val ownHeight = if (horizontal) 1f else vehicle.length.toFloat()
        val horizontalMargin = ((ownWidth - ownFit.width / cellSize) / 2f).coerceAtLeast(0f)
        val verticalMargin = ((ownHeight - ownFit.height / cellSize) / 2f).coerceAtLeast(0f)
        val horizontalContacts = mutableListOf<ContactCandidate>()
        val verticalContacts = mutableListOf<ContactCandidate>()

        vehicles.forEach { other ->
            if (other.id == vehicle.id) return@forEach
            if (preferredContactVehicleId != null &&
                other.id != preferredContactVehicleId
            ) return@forEach
            val otherPosition = positions[other.id] ?: return@forEach
            val otherHorizontal = other.orientation == Orientation.HORIZONTAL
            val otherWidth = if (otherHorizontal) other.length.toFloat() else 1f
            val otherHeight = if (otherHorizontal) 1f else other.length.toFloat()
            val otherFit = visibleFitForVehicle(other, targetVehicleId, cellSize)
            val otherHorizontalMargin =
                ((otherWidth - otherFit.width / cellSize) / 2f).coerceAtLeast(0f)
            val otherVerticalMargin =
                ((otherHeight - otherFit.height / cellSize) / 2f).coerceAtLeast(0f)

            val verticalOverlap = minOf(
                position.row + ownHeight,
                otherPosition.row + otherHeight
            ) - maxOf(position.row, otherPosition.row)
            if (verticalOverlap > CONTACT_ALIGNMENT_EPSILON_CELLS) {
                when {
                    otherPosition.column >= position.column + ownWidth -> {
                        addContact(
                            horizontalContacts,
                            direction = 1f,
                            gap = otherPosition.column - (position.column + ownWidth),
                            alongOffset = horizontalMargin + otherHorizontalMargin
                        )
                    }

                    position.column >= otherPosition.column + otherWidth -> {
                        addContact(
                            horizontalContacts,
                            direction = -1f,
                            gap = position.column - (otherPosition.column + otherWidth),
                            alongOffset = horizontalMargin + otherHorizontalMargin
                        )
                    }
                }
            }

            val horizontalOverlap = minOf(
                position.column + ownWidth,
                otherPosition.column + otherWidth
            ) - maxOf(position.column, otherPosition.column)
            if (horizontalOverlap > CONTACT_ALIGNMENT_EPSILON_CELLS) {
                when {
                    otherPosition.row >= position.row + ownHeight -> {
                        addContact(
                            verticalContacts,
                            direction = 1f,
                            gap = otherPosition.row - (position.row + ownHeight),
                            alongOffset = verticalMargin + otherVerticalMargin
                        )
                    }

                    position.row >= otherPosition.row + otherHeight -> {
                        addContact(
                            verticalContacts,
                            direction = -1f,
                            gap = position.row - (otherPosition.row + otherHeight),
                            alongOffset = verticalMargin + otherVerticalMargin
                        )
                    }
                }
            }
        }

        val horizontalAdjustment = if (horizontal) {
            contactAdjustment(horizontalContacts)
        } else {
            ContactAdjustment(0f)
        }
        val verticalAdjustment = if (horizontal) {
            ContactAdjustment(0f)
        } else {
            contactAdjustment(verticalContacts)
        }
        return position.copy(
            row = position.row + verticalAdjustment.alongOffset,
            column = position.column + horizontalAdjustment.alongOffset
        )
    }

    private fun laneConstrainedOffset(vehicle: Vehicle, offset: RenderPosition): RenderPosition =
        when (vehicle.orientation) {
            Orientation.HORIZONTAL -> RenderPosition(0f, offset.column)
            Orientation.VERTICAL -> RenderPosition(offset.row, 0f)
        }

    fun fitForVehicle(
        vehicleLength: Int,
        cellSize: Float,
        sourceWidth: Float,
        sourceHeight: Float
    ): SpriteFit {
        require(vehicleLength > 0)
        return fitForVehicle(
            maxWidth = cellSize * (1f - VEHICLE_INSET * 2f),
            maxHeight = vehicleLength * cellSize * (1f - VEHICLE_INSET * 2f),
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            vehicleLength = vehicleLength
        )
    }

    fun fit(maxWidth: Float, maxHeight: Float, sourceWidth: Float, sourceHeight: Float): SpriteFit {
        require(maxWidth > 0f && maxHeight > 0f && sourceWidth > 0f && sourceHeight > 0f)
        val scale = min(maxWidth / sourceWidth, maxHeight / sourceHeight)
        return SpriteFit(sourceWidth * scale, sourceHeight * scale)
    }

    fun fitForVehicle(
        maxWidth: Float,
        maxHeight: Float,
        sourceWidth: Float,
        sourceHeight: Float,
        vehicleLength: Int
    ): SpriteFit {
        require(vehicleLength > 0)
        return fit(maxWidth, maxHeight, sourceWidth, sourceHeight)
    }

    fun rotationForExit(exit: ExitSide): Float = when (exit) {
        ExitSide.RIGHT -> -90f
        ExitSide.LEFT -> 90f
        ExitSide.TOP -> 0f
        ExitSide.BOTTOM -> -180f
    }

    private const val VEHICLE_INSET = 0.025f
    private const val CONTACT_ALIGNMENT_EPSILON_CELLS = 0.0001f

    private fun addContact(
        contacts: MutableList<ContactCandidate>,
        direction: Float,
        gap: Float,
        alongOffset: Float
    ) {
        if (gap in 0f..CONTACT_ALIGNMENT_EPSILON_CELLS) {
            contacts += ContactCandidate(direction, gap, alongOffset)
        }
    }

    private fun contactAdjustment(contacts: List<ContactCandidate>): ContactAdjustment {
        val nearest = contacts.minByOrNull(ContactCandidate::gap) ?: return ContactAdjustment(0f)
        if (contacts.any {
                it.direction != nearest.direction &&
                    abs(it.gap - nearest.gap) <= CONTACT_ALIGNMENT_EPSILON_CELLS
            }
        ) return ContactAdjustment(0f)

        return ContactAdjustment(
            alongOffset = nearest.direction * nearest.alongOffset
        )
    }

    private data class ContactCandidate(
        val direction: Float,
        val gap: Float,
        val alongOffset: Float
    )

    private data class ContactAdjustment(val alongOffset: Float)
}

data class VehicleHint(
    val vehicleId: String,
    val direction: ExitSide
)

internal object VehicleHintDirection {
    fun forMove(orientation: Orientation, deltaCells: Int): ExitSide {
        require(deltaCells != 0)
        return when (orientation) {
            Orientation.HORIZONTAL -> if (deltaCells > 0) ExitSide.RIGHT else ExitSide.LEFT
            Orientation.VERTICAL -> if (deltaCells > 0) ExitSide.BOTTOM else ExitSide.TOP
        }
    }
}

class VehicleRenderer(
    private val batch: SpriteBatch,
    carTextures: Map<String, Texture>
) {
    private val placeholderTexture = createPlaceholderTexture()
    private val placeholderRegion = TextureRegion(placeholderTexture)
    private val spriteRegions = CarSpriteCatalog.skins.mapNotNull { skin ->
        val sprite = CarSpriteCatalog.spriteFor(skin.id, carTextures.keys) ?: return@mapNotNull null
        val texture = carTextures.getValue(sprite.path)
        check(texture.width == sprite.width && texture.height == sprite.height) {
            "Car texture '${sprite.path}' dimensions do not match its catalog."
        }
        skin.id to TextureRegion(
            texture,
            sprite.visibleBounds.x,
            sprite.visibleBounds.y,
            sprite.visibleBounds.width,
            sprite.visibleBounds.height
        )
    }.toMap()

    fun dispose() {
        placeholderTexture.dispose()
    }

    fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        position: RenderPosition,
        layout: GameLayout,
        targetFacingExit: ExitSide? = null,
        collisionShake: VehicleCollisionShake? = null
    ) {
        val center = layout.boardGeometry.vehicleCenter(
            vehicle,
            position.row,
            position.column
        )
        val facing = if (vehicle.id == targetVehicleId) targetFacingExit ?: vehicle.frontSide else vehicle.frontSide
        drawSprite(
            vehicle,
            targetVehicleId,
            center.x,
            center.y,
            layout.cellSize,
            VehicleSpriteLayout.rotationForExit(facing),
            collisionShake?.horizontalOffsetFor(vehicle.id, layout.cellSize) ?: 0f,
            collisionShake?.verticalOffsetFor(vehicle.id, layout.cellSize) ?: 0f
        )
    }

    fun drawAnimatedSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        rotationDegrees: Float,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        drawSprite(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            rotationDegrees,
            offsetX,
            offsetY
        )
    }

    fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        facing: ExitSide = vehicle.frontSide,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ) {
        drawSprite(
            vehicle,
            targetVehicleId,
            centerX,
            centerY,
            cellSize,
            VehicleSpriteLayout.rotationForExit(facing),
            offsetX,
            offsetY
        )
    }

    private fun drawSprite(
        vehicle: Vehicle,
        targetVehicleId: String,
        centerX: Float,
        centerY: Float,
        cellSize: Float,
        rotationDegrees: Float,
        offsetX: Float,
        offsetY: Float
    ) {
        val skin = CarSpriteCatalog.skinFor(vehicle, targetVehicleId)
        val region = spriteOrPlaceholder(skin.id, spriteRegions, placeholderRegion)
        val fit = VehicleSpriteLayout.fitForVehicle(vehicle, targetVehicleId, cellSize)
        batch.draw(
            region,
            centerX + offsetX - fit.width / 2f,
            centerY + offsetY - fit.height / 2f,
            fit.width / 2f,
            fit.height / 2f,
            fit.width,
            fit.height,
            1f,
            1f,
            rotationDegrees
        )
    }

    private companion object {
        fun createPlaceholderTexture(): Texture {
            val pixmap = Pixmap(64, 96, Pixmap.Format.RGBA8888)
            pixmap.setColor(0f, 0f, 0f, 0f)
            pixmap.fill()

            pixmap.setColor(0.08f, 0.1f, 0.13f, 1f)
            pixmap.fillRectangle(5, 23, 12, 17)
            pixmap.fillRectangle(47, 23, 12, 17)
            pixmap.fillRectangle(5, 62, 12, 17)
            pixmap.fillRectangle(47, 62, 12, 17)

            pixmap.setColor(0.13f, 0.2f, 0.27f, 1f)
            pixmap.fillRectangle(17, 7, 30, 82)
            pixmap.fillCircle(32, 13, 15)
            pixmap.fillCircle(32, 83, 15)

            pixmap.setColor(0.3f, 0.48f, 0.59f, 1f)
            pixmap.fillRectangle(20, 52, 24, 19)
            pixmap.fillRectangle(20, 24, 24, 12)

            pixmap.setColor(0.95f, 0.82f, 0.5f, 1f)
            pixmap.fillRectangle(20, 82, 7, 3)
            pixmap.fillRectangle(37, 82, 7, 3)
            pixmap.setColor(0.85f, 0.25f, 0.24f, 1f)
            pixmap.fillRectangle(20, 11, 7, 3)
            pixmap.fillRectangle(37, 11, 7, 3)

            return try {
                Texture(pixmap)
            } finally {
                pixmap.dispose()
            }
        }
    }
}

data class RenderPosition(var row: Float, var column: Float)
