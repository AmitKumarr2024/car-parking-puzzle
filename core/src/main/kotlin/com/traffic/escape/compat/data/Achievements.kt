package com.traffic.escape.compat.data

import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.solver.DifficultyCategory
import com.traffic.escape.compat.solver.pedestrianDifficultyCategory
import kotlin.math.max

enum class AchievementType {
    COMPLETED_LEVELS,
    VEHICLES_EXITED,
    HARD_LEVELS_COMPLETED
}

data class AchievementDefinition(
    val id: String,
    val title: String,
    val description: String,
    val type: AchievementType,
    val target: Int,
    val rewardCoins: Int
) {
    init {
        require(id.isWalletIdentifier())
        require(title.isNotBlank() && description.isNotBlank())
        require(target > 0)
        require(rewardCoins > 0)
    }
}

data class AchievementSnapshot(
    val version: Int = AchievementRepository.CURRENT_VERSION,
    val completedLevelIds: Set<String> = emptySet(),
    val hardCompletedLevelIds: Set<String> = emptySet(),
    val processedEventIds: List<String> = emptyList(),
    val totalVehiclesExited: Long = 0L,
    val totalPlayTimeMillis: Long = 0L,
    val totalMoves: Long = 0L,
    val bestCompletionTimes: Map<String, Long> = emptyMap(),
    val unlockedAchievementIds: Set<String> = emptySet()
)

interface AchievementStore {
    fun load(): AchievementSnapshot
    fun save(snapshot: AchievementSnapshot)
}

data class PlayerStatistics(
    val completedLevels: Int,
    val totalVehiclesExited: Long,
    val totalPlayTimeMillis: Long,
    val totalMoves: Long,
    val bestCompletionTimes: Map<String, Long>
)

data class AchievementProgress(
    val definition: AchievementDefinition,
    val current: Int,
    val unlocked: Boolean
) {
    val complete: Boolean
        get() = current >= definition.target
}

data class AchievementUnlock(
    val achievement: AchievementDefinition,
    val coinsAwarded: Int
)

object AchievementCatalog {
    val definitions: List<AchievementDefinition> = listOf(
        AchievementDefinition(
            "achievement.levels.1",
            "First Arrival",
            "Complete 1 level",
            AchievementType.COMPLETED_LEVELS,
            1,
            5
        ),
        AchievementDefinition(
            "achievement.levels.10",
            "Regular Driver",
            "Complete 10 levels",
            AchievementType.COMPLETED_LEVELS,
            10,
            15
        ),
        AchievementDefinition(
            "achievement.levels.50",
            "Parking Expert",
            "Complete 50 levels",
            AchievementType.COMPLETED_LEVELS,
            50,
            50
        ),
        AchievementDefinition(
            "achievement.levels.100",
            "GridShift Master",
            "Complete all 100 levels",
            AchievementType.COMPLETED_LEVELS,
            100,
            100
        ),
        AchievementDefinition(
            "achievement.vehicles.10",
            "Open Lane",
            "Exit 10 vehicles",
            AchievementType.VEHICLES_EXITED,
            10,
            10
        ),
        AchievementDefinition(
            "achievement.vehicles.100",
            "Traffic Controller",
            "Exit 100 vehicles",
            AchievementType.VEHICLES_EXITED,
            100,
            25
        ),
        AchievementDefinition(
            "achievement.vehicles.500",
            "Road Legend",
            "Exit 500 vehicles",
            AchievementType.VEHICLES_EXITED,
            500,
            50
        ),
        AchievementDefinition(
            "achievement.hard.1",
            "Challenge Accepted",
            "Complete 1 hard level",
            AchievementType.HARD_LEVELS_COMPLETED,
            1,
            15
        ),
        AchievementDefinition(
            "achievement.hard.10",
            "Pressure Proof",
            "Complete 10 hard levels",
            AchievementType.HARD_LEVELS_COMPLETED,
            10,
            40
        )
    )

    init {
        require(definitions.map { it.id }.distinct().size == definitions.size)
    }
}

class AchievementRepository(
    private val store: AchievementStore,
    private val coinWallet: CoinWalletRepository,
    legacyCompletedLevels: Map<String, Int> = emptyMap(),
    legacyHardCompletedLevelIds: Set<String> = emptySet(),
    legacyBestCompletionTimes: Map<String, Long> = emptyMap(),
    private val definitions: List<AchievementDefinition> = AchievementCatalog.definitions
) {
    private var state = migrateLegacyData(
        store.load(),
        legacyCompletedLevels,
        legacyHardCompletedLevelIds,
        legacyBestCompletionTimes
    )

    init {
        require(state.version == CURRENT_VERSION)
        require(definitions.map { it.id }.distinct().size == definitions.size)
        store.save(state)
        unlockEligible(
            suppressRewards = state.processedEventIds.isEmpty() && legacyCompletedLevels.isNotEmpty()
        )
    }

    val statistics: PlayerStatistics
        @Synchronized get() = PlayerStatistics(
            completedLevels = state.completedLevelIds.size,
            totalVehiclesExited = state.totalVehiclesExited,
            totalPlayTimeMillis = state.totalPlayTimeMillis,
            totalMoves = state.totalMoves,
            bestCompletionTimes = state.bestCompletionTimes.toMap()
        )

    val achievements: List<AchievementProgress>
        @Synchronized get() = definitions.map { definition ->
            AchievementProgress(
                definition = definition,
                current = progressFor(definition.type),
                unlocked = definition.id in state.unlockedAchievementIds
            )
        }

    @Synchronized
    fun recordVehicleExit(eventId: String): List<AchievementUnlock> {
        require(eventId.isWalletIdentifier())
        if (eventId in state.processedEventIds) return emptyList()

        state = state.copy(
            processedEventIds = rememberEvent(eventId),
            totalVehiclesExited = saturatedAdd(state.totalVehiclesExited, 1L)
        )
        store.save(state)
        return unlockEligible()
    }

    @Synchronized
    fun recordLevelCompletion(
        eventId: String,
        level: LevelDefinition,
        elapsedTimeMillis: Long,
        moves: Int
    ): List<AchievementUnlock> {
        require(eventId.isWalletIdentifier())
        require(level.id.isWalletIdentifier())
        require(elapsedTimeMillis >= 0L)
        require(moves > 0)
        if (eventId in state.processedEventIds) return emptyList()

        val completed = state.completedLevelIds + level.id
        val isHard = pedestrianDifficultyCategory(level.pedestrianNavigation?.populationLimit) ==
            DifficultyCategory.HARD
        val hardCompleted = if (isHard) {
            state.hardCompletedLevelIds + level.id
        } else {
            state.hardCompletedLevelIds
        }
        val bestTimes = if (elapsedTimeMillis > 0L) {
            state.bestCompletionTimes + (
                level.id to minOf(
                    state.bestCompletionTimes[level.id] ?: Long.MAX_VALUE,
                    elapsedTimeMillis
                )
            )
        } else {
            state.bestCompletionTimes
        }
        state = state.copy(
            completedLevelIds = completed,
            hardCompletedLevelIds = hardCompleted,
            processedEventIds = rememberEvent(eventId),
            totalPlayTimeMillis = saturatedAdd(state.totalPlayTimeMillis, elapsedTimeMillis),
            totalMoves = saturatedAdd(state.totalMoves, moves.toLong()),
            bestCompletionTimes = bestTimes
        )
        store.save(state)
        return unlockEligible()
    }

    private fun unlockEligible(suppressRewards: Boolean = false): List<AchievementUnlock> {
        val unlocks = definitions.filter { definition ->
            definition.id !in state.unlockedAchievementIds &&
                progressFor(definition.type) >= definition.target
        }
        if (unlocks.isEmpty()) return emptyList()

        return unlocks.mapNotNull { definition ->
            val reward = if (suppressRewards) {
                null
            } else {
                coinWallet.awardAchievementReward(
                    definition.rewardCoins,
                    operationId = "reward-${definition.id}"
                )
            }
            state = state.copy(
                unlockedAchievementIds = state.unlockedAchievementIds + definition.id
            )
            store.save(state)
            if (reward?.awarded == true) {
                AchievementUnlock(definition, definition.rewardCoins)
            } else {
                null
            }
        }
    }

    private fun progressFor(type: AchievementType): Int = when (type) {
        AchievementType.COMPLETED_LEVELS -> state.completedLevelIds.size
        AchievementType.VEHICLES_EXITED -> state.totalVehiclesExited.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        AchievementType.HARD_LEVELS_COMPLETED -> state.hardCompletedLevelIds.size
    }

    private fun rememberEvent(eventId: String): List<String> =
        (state.processedEventIds + eventId).takeLast(MAX_PROCESSED_EVENT_IDS)

    companion object {
        const val CURRENT_VERSION = 2
        const val MAX_PROCESSED_EVENT_IDS = 4096

        fun migrateLegacyData(
            snapshot: AchievementSnapshot,
            legacyCompletedLevels: Map<String, Int>,
            legacyHardCompletedLevelIds: Set<String>,
            legacyBestCompletionTimes: Map<String, Long>
        ): AchievementSnapshot {
            val completed = snapshot.completedLevelIds + legacyCompletedLevels.keys
            val hardCompleted = snapshot.hardCompletedLevelIds +
                legacyHardCompletedLevelIds.intersect(completed)
            val legacyVehicles = legacyCompletedLevels.entries
                .fold(0L) { total, (_, count) ->
                    saturatedAdd(total, count.coerceAtLeast(0).toLong())
                }
            val bestTimes = buildMap {
                putAll(snapshot.bestCompletionTimes)
                legacyBestCompletionTimes.forEach { (id, time) ->
                    if (time > 0L) put(id, minOf(this[id] ?: Long.MAX_VALUE, time))
                }
            }
            return snapshot.copy(
                completedLevelIds = completed,
                hardCompletedLevelIds = hardCompleted,
                totalVehiclesExited = max(snapshot.totalVehiclesExited, legacyVehicles),
                bestCompletionTimes = bestTimes
            )
        }

        fun saturatedAdd(first: Long, second: Long): Long =
            if (second > Long.MAX_VALUE - first) Long.MAX_VALUE else first + second
    }

}
