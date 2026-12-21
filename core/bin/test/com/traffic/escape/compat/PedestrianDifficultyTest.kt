package com.traffic.escape.compat

import com.badlogic.gdx.files.FileHandle
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelDifficulty
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.displayedDifficultyCategory
import com.traffic.escape.compat.solver.pedestrianDifficultyCategory
import com.traffic.escape.compat.ui.PedestrianLayout
import com.traffic.escape.compat.ui.PedestrianRoute
import com.traffic.escape.compat.validation.LevelCatalogValidator
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PedestrianDifficultyTest {
    @Test
    fun `pedestrian population alone selects the displayed difficulty category`() {
        assertEquals(DifficultyCategory.EASY, pedestrianDifficultyCategory(1))
        assertEquals(DifficultyCategory.MEDIUM, pedestrianDifficultyCategory(2))
        assertEquals(DifficultyCategory.HARD, pedestrianDifficultyCategory(3))
        assertEquals(DifficultyCategory.UNKNOWN, pedestrianDifficultyCategory(null))
        assertEquals(DifficultyCategory.UNKNOWN, pedestrianDifficultyCategory(0))
        assertEquals(DifficultyCategory.UNKNOWN, pedestrianDifficultyCategory(4))
    }

    @Test
    fun `explicit difficulty overrides legacy pedestrian population metadata`() {
        val level = productionLevels().first()

        assertEquals(DifficultyCategory.EASY, displayedDifficultyCategory(level))
        assertEquals(
            DifficultyCategory.HARD,
            displayedDifficultyCategory(level.copy(difficulty = LevelDifficulty.HARD))
        )
    }

    @Test
    fun `configured population limits active pedestrian routes`() {
        val routes = List(4) { index ->
            PedestrianRoute(
                startX = index.toFloat(),
                startY = 0f,
                endX = index.toFloat(),
                endY = 10f,
                spriteWidth = 1f,
                spriteHeight = 1f
            )
        }
        val level = productionLevels().first()
        val configuration = requireNotNull(level.pedestrianNavigation)

        assertEquals(1, PedestrianLayout.activeRoutes(levelWithPopulation(level, 1), routes).size)
        assertEquals(2, PedestrianLayout.activeRoutes(levelWithPopulation(level, 2), routes).size)
        assertEquals(3, PedestrianLayout.activeRoutes(levelWithPopulation(level, 3), routes).size)
        assertEquals(
            routes.size,
            PedestrianLayout.activeRoutes(level.copy(pedestrianNavigation = null), routes).size
        )
    }

    @Test
    fun `production pedestrian limits match existing solver difficulty across all levels`() {
        val levels = productionLevels()
        val report = LevelCatalogValidator.validate(levels)
        assertTrue(report.isValid, report.errors.joinToString("\n"))

        val mismatches = levels.mapNotNull { level ->
            val category = report.analyses.getValue(level.id).difficulty.difficulty
            val expectedLimit = when (category) {
                DifficultyCategory.EASY -> 1
                DifficultyCategory.MEDIUM -> 2
                DifficultyCategory.HARD -> 3
                DifficultyCategory.UNKNOWN -> return@mapNotNull "${level.id}: solver returned UNKNOWN"
            }
            val actualLimit = level.pedestrianNavigation?.populationLimit
            if (actualLimit == expectedLimit) null
            else "${level.id}: $category expects $expectedLimit, found $actualLimit"
        }

        assertTrue(mismatches.isEmpty(), mismatches.joinToString("; "))
    }

    private fun levelWithPopulation(
        level: LevelDefinition,
        populationLimit: Int
    ) = level.copy(
        pedestrianNavigation = requireNotNull(level.pedestrianNavigation)
            .copy(populationLimit = populationLimit)
    )

    private fun productionLevels() =
        LevelRepository().loadAll(
            FileHandle(
                File(
                    requireNotNull(javaClass.classLoader.getResource("level-1.json")).toURI()
                ).parentFile
            )
        )
}
