package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.engine.PuzzleEngine
import com.traffic.escape.compat.engine.MoveResult
import com.traffic.escape.compat.model.LevelDifficulty
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianArea
import com.traffic.escape.compat.model.Position
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.validation.LevelCatalogValidator
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LevelRepositoryTest {
    @Test
    fun `parses and validates json level definition`() {
        val level = LevelRepository().parse(LEVEL_JSON)
        assertEquals("level-1", level.id)
        assertEquals(2, level.vehicles.size)
        assertEquals(1, level.schemaVersion)
        assertEquals(1, level.exits.size)
    }

    @Test
    fun `every packaged source level has valid unique placement and a BFS solution`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        assertTrue(levels.isNotEmpty())
        val configurations = levels.map(::configuration)
        assertEquals(configurations.size, configurations.distinct().size, "Duplicate level configurations were found.")
        levels.forEach { level ->
            val result = BfsSolver().solve(level)
            val solved = assertIs<SolverResult.Solved>(result, "Level '${level.id}' must be solvable.")
            level.optimalMoveCount?.let { expected ->
                assertEquals(expected, solved.solution.size, "Level '${level.id}' optimal count must be verified.")
            }
        }
    }

    @Test
    fun `production catalog validator accepts all packaged levels`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))

        assertEquals(130, levels.size)
        assertEquals(390, levels.size * LevelProgressRepository.MAX_STARS)
        assertEquals(
            (1..130).toList(),
            levels.map { it.id.substringAfterLast('-').toInt() },
            "The production catalogue must contain every numbered level from 1 through 130."
        )
        val report = LevelCatalogValidator.validate(levels)

        assertTrue(report.isValid, report.errors.joinToString("\n"))
        assertEquals(130, report.analyses.size)
        assertTrue(report.warnings.isEmpty(), report.warnings.joinToString("\n"))
        val levelsByNumber = levels.associateBy { it.id.substringAfterLast('-').toInt() }
        for (number in 1..10) {
            assertEquals(
                DifficultyCategory.EASY,
                report.analyses.getValue(levelsByNumber.getValue(number).id).difficulty.difficulty
            )
        }
        for (number in 11..20) {
            val analysis = report.analyses.getValue(levelsByNumber.getValue(number).id)
            assertEquals(DifficultyCategory.MEDIUM, analysis.difficulty.difficulty)
            assertEquals(1, analysis.requiredRepositionCount)
        }
        for (number in 21..30) {
            val analysis = report.analyses.getValue(levelsByNumber.getValue(number).id)
            assertEquals(DifficultyCategory.HARD, analysis.difficulty.difficulty)
            assertEquals(2, analysis.requiredRepositionCount)
        }
    }

    @Test
    fun `level two is the verified two-car two-exit tutorial`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
            .single { it.id == "level-2" }
        val engine = PuzzleEngine(level)
        val solution = assertIs<SolverResult.Solved>(BfsSolver().solve(level)).solution

        assertEquals(2, level.vehicles.size)
        assertEquals(2, solution.size)
        assertTrue(solution.all { it.escapes })
        assertEquals(level.vehicles.map { it.id }.toSet(), solution.map { it.vehicleId }.toSet())
        var state = engine.initialState
        solution.forEach { move ->
            val vehicle = level.vehicles.single { it.id == move.vehicleId }
            assertTrue(
                level.exits.any { exit ->
                    exit.side == vehicle.frontSide &&
                        engine.canVehicleExit(state, vehicle.id, exit)
                },
                "Vehicle '${vehicle.id}' must have an available exit on its declared front side."
            )
            assertTrue(engine.exitForMove(state, move) != null)
            state = assertIs<MoveResult.Success>(engine.applyMove(state, move)).state
        }
        assertTrue(engine.isLevelComplete(state))
    }

    @Test
    fun `current level keeps its 8 by 12 board and logical vehicle footprints`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json")) {
            "Packaged level source files must be available to core tests."
        }
        val levels = LevelRepository().loadAll(FileHandle(File(source.toURI()).parentFile))
        val level = levels.single { it.id == "level-1" }
        val engine = PuzzleEngine(level)
        val occupied = engine.occupiedCells(engine.initialState)

        assertEquals(12, level.board.rows)
        assertEquals(8, level.board.columns)
        assertEquals(level.vehicles.sumOf { it.length }, occupied.size)
        level.vehicles.forEach { vehicle ->
            repeat(vehicle.length) { offset ->
                val cell = when (vehicle.orientation) {
                    Orientation.HORIZONTAL -> Position(vehicle.row, vehicle.column + offset)
                    Orientation.VERTICAL -> Position(vehicle.row + offset, vehicle.column)
                }
                assertEquals(vehicle.id, occupied[cell], "Incorrect occupied footprint for '${vehicle.id}'.")
                assertTrue(cell.row in 0 until level.board.rows)
                assertTrue(cell.column in 0 until level.board.columns)
            }
        }
    }

    @Test
    fun `parses schema version two exits from board configuration`() {
        val level = LevelRepository().parse(LEVEL_V2_JSON)
        assertEquals(2, level.schemaVersion)
        assertEquals(8, level.board.rows)
        assertEquals(listOf("LEFT", "RIGHT", "TOP", "BOTTOM"), level.exits.map { it.side.name })
        assertEquals(listOf(4, 4, 2, 6), level.exits.map { it.position })
    }

    @Test
    fun `parses explicit front sides in schema version three`() {
        val json = LEVEL_V2_JSON
            .replace("\"schemaVersion\": 2", "\"schemaVersion\": 3")
            .replace("\"title\": \"Four Exits\",", "\"title\": \"Four Exits\",\n              \"optimalMoves\": 1,")
            .replace("\"row\": 4, \"column\": 2", "\"row\": 4, \"column\": 2, \"frontSide\": \"RIGHT\"")
        val level = LevelRepository().parse(json)
        assertEquals(3, level.schemaVersion)
        assertEquals(1, level.optimalMoveCount)
        assertEquals("RIGHT", level.vehicles.single().frontSide.name)
    }

    @Test
    fun `parses schema six difficulty without reinterpreting existing row and column values`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val json = FileHandle(File(source.toURI())).readString("UTF-8")
            .replaceFirst("\"schemaVersion\": 5", "\"schemaVersion\": 6")
            .replaceFirst("\"title\": \"Level 1\",", "\"title\": \"Level 1\",\n  \"difficulty\": \"EASY\",")

        val level = LevelRepository().parse(json)

        assertEquals(12, level.board.rows)
        assertEquals(8, level.board.columns)
        assertEquals(LevelDifficulty.EASY, level.difficulty)
    }

    @Test
    fun `parses configured pedestrian routes crossings and bounds`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val navigation = requireNotNull(level.pedestrianNavigation)

        assertEquals(5, level.schemaVersion)
        assertEquals(1, navigation.populationLimit)
        assertEquals(442L, navigation.randomSeed)
        assertEquals(setOf(PedestrianArea.SIDEWALK, PedestrianArea.PARKING_CORRIDOR), navigation.walkableAreas)
        assertEquals(listOf("west-midblock", "east-midblock"), navigation.routes.single().crossings)
    }

    @Test
    fun `rejects pedestrian route whose configured crossings do not reach its destination`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val navigation = requireNotNull(level.pedestrianNavigation)
        val invalidRoute = navigation.routes.single().copy(crossings = listOf("west-midblock"))
        val validation = com.traffic.escape.compat.engine.BoardValidator.validate(
            level.copy(pedestrianNavigation = navigation.copy(routes = listOf(invalidRoute)))
        )

        assertTrue(validation.errors.any { it.contains("crossing count does not connect") })
    }

    @Test
    fun `parses optional vehicle skin ids and defaults them to stable vehicle ids`() {
        val json = LEVEL_JSON.replace(
            "\"id\": \"target\", \"orientation\": \"HORIZONTAL\"",
            "\"id\": \"target\", \"skinId\": \"sedan.red\", \"orientation\": \"HORIZONTAL\""
        )
        val level = LevelRepository().parse(json)
        assertEquals("sedan.red", level.vehicles.first().skinId)
        assertEquals("blocker", level.vehicles.last().skinId)
    }

    @Test
    fun `loads level files in numeric order and ignores non-json files`() {
        val directory = Files.createTempDirectory("gridshift-levels").toFile()
        try {
            directory.resolve("level-10.json").writeText(LEVEL_V2_JSON.replace("four-exits", "level-10"))
            directory.resolve("level-2.json").writeText(LEVEL_JSON.replace("level-1", "level-2"))
            directory.resolve("notes.txt").writeText("not a level")

            val levels = LevelRepository().loadAll(FileHandle(directory))

            assertEquals(listOf("level-2", "level-10"), levels.map { it.id })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `rejects invalid level data with validation details`() {
        val invalid = LEVEL_JSON.replace("\"column\": 3", "\"column\": 1")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(invalid)
        }
        assertTrue(error.message?.contains("overlap") == true)
    }

    @Test
    fun `reports duplicate layouts and configurable trivial-solution warnings`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val level = LevelRepository().load(FileHandle(File(source.toURI())))
        val duplicate = level.copy(id = "level-copy", title = "Renamed Duplicate")
        val duplicateReport = LevelCatalogValidator.validate(listOf(level, duplicate))
        assertTrue(duplicateReport.errors.any { "Duplicate level layouts" in it })

        val target = level.vehicles.single { it.id == level.targetVehicleId }
        val trivial = level.copy(
            id = "level-trivial",
            title = "One Car",
            exits = listOf(com.traffic.escape.compat.model.Exit(com.traffic.escape.compat.model.ExitSide.RIGHT, 2)),
            vehicles = listOf(target),
            optimalMoveCount = 1
        )
        val trivialReport = LevelCatalogValidator.validate(
            listOf(trivial),
            minimumNonTrivialMoves = 2
        )
        assertTrue(trivialReport.isValid)
        assertTrue(trivialReport.warnings.any { "below the configured 2-move" in it })
        assertEquals(1, trivialReport.analyses.getValue(trivial.id).solution.size)
    }

    @Test
    fun `catalog reports unused exits and incorrect declared optimum`() {
        val source = requireNotNull(javaClass.classLoader.getResource("level-1.json"))
        val production = LevelRepository().load(FileHandle(File(source.toURI())))
        val target = production.vehicles.single { it.id == production.targetVehicleId }
        val singleVehicle = production.copy(
            id = "single-vehicle",
            exits = listOf(com.traffic.escape.compat.model.Exit(com.traffic.escape.compat.model.ExitSide.RIGHT, 2)),
            vehicles = listOf(target),
            optimalMoveCount = 1
        )

        val unusedExit = singleVehicle.copy(
            id = "unused-exit",
            exits = singleVehicle.exits + com.traffic.escape.compat.model.Exit(
                com.traffic.escape.compat.model.ExitSide.LEFT,
                9
            )
        )
        val wrongOptimum = singleVehicle.copy(id = "wrong-optimum", optimalMoveCount = 2)

        val report = LevelCatalogValidator.validate(listOf(unusedExit, wrongOptimum))

        assertTrue(report.errors.any { "exit LEFT 9 has no vehicle aligned" in it })
        assertTrue(report.errors.any { "declared optimalMoves 2 does not match solver optimum 1" in it })
    }

    @Test
    fun `reports invalid enum values with their level id`() {
        val invalid = LEVEL_JSON.replace("\"orientation\": \"HORIZONTAL\"", "\"orientation\": \"DIAGONAL\"")
        val error = assertFailsWith<IllegalArgumentException> { LevelRepository().parse(invalid) }

        assertTrue(error.message?.contains("level-1") == true)
        assertTrue(error.message?.contains("orientation") == true)
        assertTrue(error.message?.contains("DIAGONAL") == true)
    }

    @Test
    fun `rejects unsupported level schema versions`() {
        val unsupported = LEVEL_JSON.replace("\"schemaVersion\": 1", "\"schemaVersion\": 7")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(unsupported)
        }
        assertTrue(error.message?.contains("Unsupported level schema version") == true)
    }

    @Test
    fun `rejects schema version two exit positions outside the board`() {
        val invalid = LEVEL_V2_JSON.replace("\"position\": 6", "\"position\": 8")
        val error = assertFailsWith<IllegalArgumentException> {
            LevelRepository().parse(invalid)
        }
        assertTrue(error.message?.contains("position is outside") == true)
    }

    private fun configuration(level: com.traffic.escape.compat.model.LevelDefinition): String =
        buildString {
            append("${level.board.rows}x${level.board.columns}|")
            append(level.exits.map { "${it.side}:${it.position}" }.sorted().joinToString(","))
            append("|")
            append(
                level.vehicles
                    .map { "${it.orientation}:${it.length}:${it.row}:${it.column}:${it.id == level.targetVehicleId}" }
                    .sorted()
                    .joinToString(",")
            )
        }

    private companion object {
        const val LEVEL_JSON = """
            {
              "schemaVersion": 1,
              "levelId": "level-1",
              "title": "Level 1",
              "board": {"rows": 6, "columns": 6},
              "exit": {"side": "RIGHT", "index": 2},
              "targetVehicleId": "target",
              "vehicles": [
                {"id": "target", "orientation": "HORIZONTAL", "length": 2, "row": 2, "column": 0},
                {"id": "blocker", "orientation": "VERTICAL", "length": 2, "row": 2, "column": 3}
              ]
            }
        """

        const val LEVEL_V2_JSON = """
            {
              "schemaVersion": 2,
              "levelId": "four-exits",
              "title": "Four Exits",
              "board": {
                "rows": 8,
                "columns": 8,
                "exits": [
                  {"side": "LEFT", "position": 4},
                  {"side": "RIGHT", "position": 4},
                  {"side": "TOP", "position": 2},
                  {"side": "BOTTOM", "position": 6}
                ]
              },
              "targetVehicleId": "target",
              "vehicles": [
                {"id": "target", "orientation": "HORIZONTAL", "length": 2, "row": 4, "column": 2}
              ]
            }
        """
    }
}
