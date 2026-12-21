package com.traffic.escape.compat.data

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue
import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDifficulty
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianAnchor
import com.traffic.escape.compat.model.PedestrianArea
import com.traffic.escape.compat.model.PedestrianCrossing
import com.traffic.escape.compat.model.PedestrianNavigationConfig
import com.traffic.escape.compat.model.PedestrianRouteDefinition
import com.traffic.escape.compat.model.Vehicle

class LevelRepository {
    fun loadAll(directory: FileHandle): List<LevelDefinition> {
        val levels = directory.list(".json")
            .map(::load)
        require(levels.isNotEmpty()) { "No level JSON files were found in '${directory.path()}'." }
        val duplicateIds = levels.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicateIds.isEmpty()) {
            "Duplicate level IDs in '${directory.path()}': ${duplicateIds.sorted().joinToString()}."
        }
        return levels.sortedWith(
            compareBy<LevelDefinition> {
                it.id.substringAfterLast('-').toIntOrNull() ?: Int.MAX_VALUE
            }.thenBy { it.id }
        )
    }

    fun load(file: FileHandle): LevelDefinition = parse(file.readString("UTF-8"))

    fun parse(jsonText: String): LevelDefinition {
        val root = JsonReader().parse(jsonText)
        val schemaVersion = root.requiredInt("schemaVersion")
        require(schemaVersion in MIN_SUPPORTED_SCHEMA_VERSION..SUPPORTED_SCHEMA_VERSION) {
            "Unsupported level schema version $schemaVersion."
        }
        val levelId = root.requiredString("levelId")
        val boardJson = root.requiredObject("board")
        val exits = if (schemaVersion == 1) {
            listOf(
                root.requiredObject("exit").let {
                    Exit(
                        side = it.requiredEnum("side", levelId),
                        index = it.requiredInt("index")
                    )
                }
            )
        } else {
            boardJson.requiredArray("exits").map { item ->
                Exit(
                    side = item.requiredEnum("side", levelId),
                    index = item.requiredInt("position")
                )
            }
        }
        require(exits.isNotEmpty()) { "Level must contain at least one exit." }
        val level = LevelDefinition(
            id = levelId,
            title = root.requiredString("title"),
            board = boardJson.let {
                BoardSize(
                    rows = it.requiredInt("rows"),
                    columns = it.requiredInt("columns")
                )
            },
            exits = exits,
            targetVehicleId = root.requiredString("targetVehicleId"),
            vehicles = root.requiredArray("vehicles").map { item ->
                Vehicle(
                    id = item.requiredString("id"),
                    orientation = item.requiredEnum("orientation", levelId),
                    length = item.requiredInt("length"),
                    row = item.requiredInt("row"),
                    column = item.requiredInt("column"),
                    frontSide = if (schemaVersion >= 3) {
                        item.requiredEnum("frontSide", levelId)
                    } else {
                        when (item.requiredEnum<Orientation>("orientation", levelId)) {
                            Orientation.HORIZONTAL -> ExitSide.RIGHT
                            Orientation.VERTICAL -> ExitSide.TOP
                        }
                    },
                    skinId = item.optionalString("skinId") ?: item.requiredString("id")
                )
            },
            schemaVersion = schemaVersion,
            optimalMoveCount = if (schemaVersion >= 3) root.requiredInt("optimalMoves") else null,
            pedestrianNavigation = if (schemaVersion >= 4) {
                parsePedestrianNavigation(root.requiredObject("pedestrianNavigation"), levelId)
            } else {
                null
            },
            difficulty = if (schemaVersion >= 6) {
                root.requiredEnum<LevelDifficulty>("difficulty", levelId)
            } else {
                null
            }
        )
        val validation = BoardValidator.validate(level)
        require(validation.isValid) {
            "Invalid level '${level.id}': ${validation.errors.joinToString(" ")}"
        }
        return level
    }

    private fun parsePedestrianNavigation(json: JsonValue, levelId: String): PedestrianNavigationConfig =
        PedestrianNavigationConfig(
            populationLimit = json.requiredInt("populationLimit"),
            randomSeed = json.requiredLong("randomSeed"),
            minimumSpeedCellsPerSecond = json.requiredFloat("minimumSpeedCellsPerSecond"),
            maximumSpeedCellsPerSecond = json.requiredFloat("maximumSpeedCellsPerSecond"),
            spawnIntervalSeconds = json.requiredFloat("spawnIntervalSeconds"),
            walkableAreas = json.requiredArray("walkableAreas")
                .map { parseEnum<PedestrianArea>("walkableAreas", it.asString(), levelId) }
                .toSet(),
            crossings = json.requiredArray("crossings").map { item ->
                PedestrianCrossing(
                    id = item.requiredString("id"),
                    side = item.requiredEnum("side", levelId),
                    fraction = item.requiredFloat("fraction")
                )
            },
            routes = json.requiredArray("routes").map { item ->
                PedestrianRouteDefinition(
                    id = item.requiredString("id"),
                    spawn = parsePedestrianAnchor(item.requiredObject("spawn"), levelId),
                    destination = parsePedestrianAnchor(item.requiredObject("destination"), levelId),
                    crossings = item.requiredArray("crossings").map { it.asString() }
                )
            }
        )

    private fun parsePedestrianAnchor(json: JsonValue, levelId: String): PedestrianAnchor =
        PedestrianAnchor(
            area = json.requiredEnum("area", levelId),
            side = json.requiredEnum("side", levelId),
            fraction = json.requiredFloat("fraction")
        )

    private inline fun <reified T : Enum<T>> JsonValue.requiredEnum(name: String, levelId: String): T =
        parseEnum(name, requiredString(name), levelId)

    private inline fun <reified T : Enum<T>> parseEnum(field: String, value: String, levelId: String): T =
        enumValues<T>().firstOrNull { it.name == value }
            ?: throw IllegalArgumentException("Level '$levelId' has invalid '$field' value '$value'.")

    private fun JsonValue.requiredObject(name: String): JsonValue =
        get(name)?.takeIf { it.isObject } ?: throw IllegalArgumentException("Missing or invalid object '$name'.")

    private fun JsonValue.requiredArray(name: String): List<JsonValue> {
        val array = get(name)?.takeIf { it.isArray }
            ?: throw IllegalArgumentException("Missing or invalid array '$name'.")
        return array.map { it }
    }

    private fun JsonValue.requiredString(name: String): String =
        get(name)?.takeIf { it.isString }?.asString()
            ?: throw IllegalArgumentException("Missing or invalid string '$name'.")

    private fun JsonValue.optionalString(name: String): String? =
        get(name)?.let { value ->
            value.takeIf { it.isString }?.asString()
                ?: throw IllegalArgumentException("Invalid string '$name'.")
        }

    private fun JsonValue.requiredInt(name: String): Int =
        get(name)?.takeIf { it.isNumber }?.asInt()
            ?: throw IllegalArgumentException("Missing or invalid integer '$name'.")

    private fun JsonValue.requiredLong(name: String): Long =
        get(name)?.takeIf { it.isNumber }?.asLong()
            ?: throw IllegalArgumentException("Missing or invalid integer '$name'.")

    private fun JsonValue.requiredFloat(name: String): Float =
        get(name)?.takeIf { it.isNumber }?.asFloat()
            ?: throw IllegalArgumentException("Missing or invalid number '$name'.")

    private companion object {
        const val MIN_SUPPORTED_SCHEMA_VERSION = 1
        const val SUPPORTED_SCHEMA_VERSION = 6
    }
}
