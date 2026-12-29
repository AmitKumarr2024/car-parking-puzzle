package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.AchievementCatalog
import com.traffic.escape.compat.data.AchievementRepository
import com.traffic.escape.compat.data.AchievementSnapshot
import com.traffic.escape.compat.data.CoinTransactionKind
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.CoinWalletSnapshot
import com.traffic.escape.compat.data.CoinWalletStore
import com.traffic.escape.compat.data.PreferencesAchievementStore
import com.traffic.escape.compat.data.PreferencesCoinWalletStore
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.PedestrianArea
import com.traffic.escape.compat.model.PedestrianNavigationConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AchievementsTest {
    @Test
    fun `all achievements unlock once at their authoritative thresholds`() {
        val repository = AchievementRepository(
            store = MemoryAchievementStore(),
            coinWallet = CoinWalletRepository(MemoryWalletStore())
        )

        repeat(500) { index ->
            repository.recordVehicleExit("exit-$index")
        }
        assertEquals(130, AchievementCatalog.definitions.first {
            it.id == "achievement.levels.100"
        }.target)
        assertEquals("Complete all 130 levels", AchievementCatalog.definitions.first {
            it.id == "achievement.levels.100"
        }.description)
        repeat(130) { index ->
            repository.recordLevelCompletion(
                "complete-$index",
                level("level-${index + 1}", hard = index < 10),
                elapsedTimeMillis = 10_000L - index,
                moves = index + 1
            )
        }

        assertEquals(
            AchievementCatalog.definitions.map { it.id }.toSet(),
            repository.achievements.filter { it.unlocked }.map { it.definition.id }.toSet()
        )
        assertEquals(130, repository.statistics.completedLevels)
        assertEquals(500L, repository.statistics.totalVehiclesExited)
        assertEquals(1_291_615L, repository.statistics.totalPlayTimeMillis)
        assertEquals(8_515L, repository.statistics.totalMoves)
        assertEquals(9_871L, repository.statistics.bestCompletionTimes["level-130"])
        assertEquals(130, repository.statistics.bestCompletionTimes.size)
    }

    @Test
    fun `duplicate exits and completions do not change statistics or rewards`() {
        val wallet = CoinWalletRepository(MemoryWalletStore())
        val repository = AchievementRepository(MemoryAchievementStore(), wallet)

        repeat(10) {
            repository.recordVehicleExit("exit-$it")
        }
        val firstCompletion = repository.recordLevelCompletion(
            "complete-level-1",
            level("level-1", hard = true),
            15_000L,
            moves = 12
        )
        val balanceAfterUnlocks = wallet.balance
        val transactionCount = wallet.transactions.size
        val duplicateExit = repository.recordVehicleExit("exit-0")
        val duplicateCompletion = repository.recordLevelCompletion(
            "complete-level-1",
            level("level-1", hard = true),
            15_000L,
            moves = 12
        )

        assertTrue(firstCompletion.any { it.achievement.id == "achievement.levels.1" })
        assertTrue(firstCompletion.any { it.achievement.id == "achievement.hard.1" })
        assertTrue(duplicateExit.isEmpty())
        assertTrue(duplicateCompletion.isEmpty())
        assertEquals(10L, repository.statistics.totalVehiclesExited)
        assertEquals(1, repository.statistics.completedLevels)
        assertEquals(15_000L, repository.statistics.totalPlayTimeMillis)
        assertEquals(12L, repository.statistics.totalMoves)
        assertEquals(balanceAfterUnlocks, wallet.balance)
        assertEquals(transactionCount, wallet.transactions.size)
        assertEquals(3, wallet.transactions.count { it.kind == CoinTransactionKind.ACHIEVEMENT_REWARD })
    }

    @Test
    fun `achievement and wallet state persist across restart without duplicate rewards`() {
        val preferences = MemoryPreferences()
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        val store = PreferencesAchievementStore(preferences)
        val first = AchievementRepository(store, wallet)
        first.recordVehicleExit("exit-1")
        first.recordLevelCompletion("complete-1", level("level-1", hard = true), 12_500L, moves = 8)
        val expectedBalance = wallet.balance

        val restoredWallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        val restored = AchievementRepository(
            PreferencesAchievementStore(preferences),
            restoredWallet
        )
        val duplicate = restored.recordLevelCompletion(
            "complete-1",
            level("level-1", hard = true),
            12_500L,
            moves = 8
        )

        assertTrue(duplicate.isEmpty())
        assertEquals(1, restored.statistics.completedLevels)
        assertEquals(1L, restored.statistics.totalVehiclesExited)
        assertEquals(12_500L, restored.statistics.totalPlayTimeMillis)
        assertEquals(8L, restored.statistics.totalMoves)
        assertEquals(expectedBalance, restoredWallet.balance)
        assertEquals(expectedBalance.toLong(), restoredWallet.lifetimeCoinsEarned)
    }

    @Test
    fun `restart completes an achievement reward missed between event and unlock saves`() {
        val preferences = MemoryPreferences()
        val achievementStore = PreferencesAchievementStore(preferences)
        achievementStore.save(
            AchievementSnapshot(
                completedLevelIds = setOf("level-1"),
                processedEventIds = listOf("complete-level-1"),
                totalPlayTimeMillis = 9_000L
            )
        )
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))

        val recovered = AchievementRepository(achievementStore, wallet)
        val firstRecoveredBalance = wallet.balance
        val reopened = AchievementRepository(
            PreferencesAchievementStore(preferences),
            CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        )

        assertTrue(
            recovered.achievements.first {
                it.definition.id == "achievement.levels.1"
            }.unlocked
        )
        assertEquals(5, firstRecoveredBalance)
        assertEquals(
            setOf("achievement.levels.1"),
            reopened.achievements.filter { it.unlocked }.map { it.definition.id }.toSet()
        )
        assertEquals(5, preferences.getInteger("coin-wallet-balance"))
    }

    @Test
    fun `legacy progress migrates achievements without retroactive coin rewards`() {
        val preferences = MemoryPreferences()
        preferences.putInteger("stars.level-1", 3)
        preferences.putLong("best-time.level-1", 9_000L)
        assertEquals(3, preferences.getInteger("stars.level-1"), "initial preferences")
        val wallet = CoinWalletRepository(MemoryWalletStore(balance = 77))
        assertEquals(77, wallet.balance)
        val repository = AchievementRepository(
            PreferencesAchievementStore(preferences),
            wallet,
            legacyCompletedLevels = mapOf("level-1" to 11),
            legacyHardCompletedLevelIds = setOf("level-1"),
            legacyBestCompletionTimes = mapOf("level-1" to 9_000L)
        )

        assertEquals(1, repository.statistics.completedLevels)
        assertEquals(11L, repository.statistics.totalVehiclesExited)
        assertEquals(9_000L, repository.statistics.bestCompletionTimes["level-1"])
        assertEquals(77, wallet.balance)
        assertTrue(repository.achievements.first { it.definition.id == "achievement.levels.1" }.unlocked)
        assertTrue(repository.achievements.first { it.definition.id == "achievement.hard.1" }.unlocked)
        assertEquals(3, preferences.getInteger("stars.level-1"))
        assertEquals(9_000L, preferences.getLong("best-time.level-1"))
    }

    @Test
    fun `campaign achievement unlocked at the old hundred level target waits for level one thirty`() {
        val preferences = MemoryPreferences()
        val completedLevels = (1..100).mapTo(mutableSetOf()) { "level-$it" }
        val achievements = PreferencesAchievementStore(preferences)
        achievements.save(
            AchievementSnapshot(
                completedLevelIds = completedLevels,
                unlockedAchievementIds = setOf(
                    "achievement.levels.1",
                    "achievement.levels.10",
                    "achievement.levels.50",
                    "achievement.levels.100"
                )
            )
        )
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        wallet.awardAchievementReward(100, "reward-achievement.levels.100")

        val repository = AchievementRepository(achievements, wallet)
        assertFalse(repository.achievements.first {
            it.definition.id == "achievement.levels.100"
        }.unlocked)
        assertEquals(100, wallet.balance)

        for (levelNumber in 101..130) {
            repository.recordLevelCompletion(
                "complete-level-$levelNumber",
                level("level-$levelNumber", hard = false),
                elapsedTimeMillis = 10_000L,
                moves = 1
            )
        }

        assertTrue(repository.achievements.first {
            it.definition.id == "achievement.levels.100"
        }.unlocked)
        assertEquals(100, wallet.balance)
    }

    @Test
    fun `corrupt and partial achievement saves recover without resetting valid data`() {
        val preferences = MemoryPreferences(
            mapOf(
                "achievement-version" to 1,
                "achievement-completed-levels" to "level-1\ninvalid id\nlevel-2",
                "achievement-hard-completed-levels" to "level-2\nmissing-level",
                "achievement-events" to "valid-event\ninvalid event",
                "achievement-total-vehicles" to -5L,
                "achievement-total-play-time" to "broken",
                "achievement-total-moves" to "broken",
                "achievement-best-times" to "level-1|8000\nbroken",
                "achievement-unlocked" to "achievement.levels.1\nunknown",
                "stars.level-1" to 2
            )
        )
        val snapshot = PreferencesAchievementStore(preferences).load()

        assertEquals(setOf("level-1", "level-2"), snapshot.completedLevelIds)
        assertEquals(setOf("level-2"), snapshot.hardCompletedLevelIds)
        assertEquals(listOf("valid-event"), snapshot.processedEventIds)
        assertEquals(0L, snapshot.totalVehiclesExited)
        assertEquals(0L, snapshot.totalPlayTimeMillis)
        assertEquals(0L, snapshot.totalMoves)
        assertEquals(mapOf("level-1" to 8_000L), snapshot.bestCompletionTimes)
        assertEquals(setOf("achievement.levels.1"), snapshot.unlockedAchievementIds)
        assertEquals(2, preferences.getInteger("stars.level-1"))
        assertEquals(AchievementRepository.CURRENT_VERSION, preferences.getInteger("achievement-version"))
    }

    @Test
    fun `future achievement saves are rejected without overwrite`() {
        val preferences = MemoryPreferences(mapOf("achievement-version" to 3))

        assertThrows(IllegalStateException::class.java) {
            PreferencesAchievementStore(preferences)
                .load()
        }
        assertEquals(3, preferences.getInteger("achievement-version"))
        assertFalse(preferences.contains("achievement-completed-levels"))
    }

    private fun level(id: String, hard: Boolean) = LevelDefinition(
        id = id,
        title = id,
        board = BoardSize(),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = emptyList(),
        schemaVersion = 5,
        optimalMoveCount = 1,
        pedestrianNavigation = PedestrianNavigationConfig(
            populationLimit = if (hard) 3 else 1,
            randomSeed = 1L,
            minimumSpeedCellsPerSecond = 0.35f,
            maximumSpeedCellsPerSecond = 0.45f,
            spawnIntervalSeconds = 2.8f,
            walkableAreas = setOf(PedestrianArea.SIDEWALK),
            crossings = emptyList(),
            routes = emptyList()
        )
    )

    private class MemoryAchievementStore : com.traffic.escape.compat.data.AchievementStore {
        private var value = AchievementSnapshot()
        override fun load(): AchievementSnapshot = value
        override fun save(snapshot: AchievementSnapshot) {
            value = snapshot
        }
    }

    private class MemoryWalletStore(balance: Int = 0) : CoinWalletStore {
        private var value = CoinWalletSnapshot(
            balance = balance,
            firstCompletionRewardedLevels = emptySet(),
            processedOperationIds = emptyList(),
            transactions = emptyList()
        )
        override fun load() = value
        override fun save(snapshot: CoinWalletSnapshot) {
            value = snapshot
        }
    }

    private class MemoryPreferences(initialValues: Map<String, Any> = emptyMap()) : Preferences {
        private val values = initialValues.toMutableMap()
        override fun putBoolean(key: String, value: Boolean): Preferences = putValue(key, value)
        override fun putInteger(key: String, value: Int): Preferences = putValue(key, value)
        override fun putLong(key: String, value: Long): Preferences = putValue(key, value)
        override fun putFloat(key: String, value: Float): Preferences = putValue(key, value)
        override fun putString(key: String, value: String): Preferences = putValue(key, value)
        override fun put(values: MutableMap<String, *>): Preferences {
            values.forEach { (key, value) -> if (value != null) this.values[key] = value }
            return this
        }
        override fun getBoolean(key: String): Boolean = getBoolean(key, false)
        override fun getInteger(key: String): Int = getInteger(key, 0)
        override fun getLong(key: String): Long = getLong(key, 0L)
        override fun getFloat(key: String): Float = getFloat(key, 0f)
        override fun getString(key: String): String = getString(key, "")
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun getInteger(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getString(key: String, defValue: String): String = values[key] as? String ?: defValue
        override fun get(): MutableMap<String, *> = values.toMutableMap()
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun clear() = values.clear()
        override fun remove(key: String) {
            values.remove(key)
        }
        override fun flush() = Unit
        private fun putValue(key: String, value: Any): Preferences {
            values[key] = value
            return this
        }
    }
}
