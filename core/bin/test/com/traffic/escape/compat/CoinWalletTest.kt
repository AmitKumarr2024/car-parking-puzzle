package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.ads.RewardedAdCallbackGate
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.data.CoinPurchase
import com.traffic.escape.compat.data.CoinSpendResult
import com.traffic.escape.compat.data.CoinTransactionKind
import com.traffic.escape.compat.data.CoinWallet
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.PreferencesCoinWalletStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoinWalletTest {
    @Test
    fun `level completion reward is fixed and idempotent for first clear and replay`() {
        val wallet = CoinWalletRepository(MemoryWalletStore())

        val first = wallet.awardLevelCompletion("level-1", "run-1", vehicleCount = 3, stars = 3)
        assertTrue(first.firstCompletion)
        assertEquals(100, first.baseCoins)
        assertEquals(10, first.performanceBonus)
        assertEquals(110, wallet.balance)
        assertEquals(110L, wallet.lifetimeCoinsEarned)

        val replay = wallet.awardLevelCompletion("level-1", "run-2", vehicleCount = 3, stars = 1)
        assertFalse(replay.firstCompletion)
        assertEquals(100, replay.baseCoins)
        assertEquals(0, replay.performanceBonus)
        assertEquals(210, wallet.balance)
        assertEquals(210L, wallet.lifetimeCoinsEarned)

        val duplicate = wallet.awardLevelCompletion("level-1", "run-2", vehicleCount = 3, stars = 3)
        assertTrue(duplicate.duplicate)
        assertEquals(210, wallet.balance)
        assertEquals(3, wallet.transactions.size)
        assertEquals(CoinTransactionKind.FIRST_COMPLETION_REWARD, wallet.transactions[0].kind)
        assertEquals(CoinTransactionKind.THREE_STAR_BONUS, wallet.transactions[1].kind)
        assertEquals(CoinTransactionKind.REPLAY_COMPLETION_REWARD, wallet.transactions[2].kind)
    }

    @Test
    fun `three star bonus is paid once per eligible run and survives repository recreation`() {
        val preferences = MemoryPreferences()
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))

        val firstRun = wallet.awardLevelCompletion("level-1", "run-first", 2, 3)
        val replay = wallet.awardLevelCompletion("level-1", "run-replay", 2, 3)
        val restored = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        val duplicateRetry = restored.awardLevelCompletion("level-1", "run-replay", 2, 3)

        assertEquals(10, firstRun.performanceBonus)
        assertEquals(10, replay.performanceBonus)
        assertTrue(duplicateRetry.duplicate)
        assertEquals(220, restored.balance)
        assertEquals(
            setOf("run-first-performance", "run-replay-performance"),
            restored.transactions
                .filter { it.kind == CoinTransactionKind.THREE_STAR_BONUS }
                .map { it.referenceId }
                .toSet()
        )
    }

    @Test
    fun `completion id stays idempotent after operation history rolls over and wallet restarts`() {
        val preferences = MemoryPreferences()
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        val completion = wallet.awardLevelCompletion("level-1", "durable-completion", 2, 3)
        assertEquals(10, completion.performanceBonus)

        repeat(CoinWallet.MAX_PROCESSED_OPERATION_IDS + 20) { index ->
                wallet.awardDailyReward(1, "daily-reward-$index")
        }
        val balanceBeforeDuplicate = wallet.balance
        val restored = CoinWalletRepository(PreferencesCoinWalletStore(preferences))

        assertTrue(restored.awardLevelCompletion("level-1", "durable-completion", 2, 3).duplicate)
        assertEquals(balanceBeforeDuplicate, restored.balance)
    }

    @Test
    fun `wallet migration preserves completion idempotency from retained transactions`() {
        val preferences = MemoryPreferences(
                mapOf(
                    "coin-wallet-version" to 2,
                    "coin-wallet-balance" to 110,
                    "coins" to 110,
                    "coin-wallet-transactions" to
                        "FIRST_COMPLETION_REWARD|legacy-completion|100|100\n" +
                            "THREE_STAR_BONUS|legacy-completion-performance|10|110"
                )
        )

        val restored = CoinWalletRepository(PreferencesCoinWalletStore(preferences))

        assertTrue(restored.awardLevelCompletion("level-1", "legacy-completion", 2, 3).duplicate)
        assertEquals(110, restored.balance)
        assertEquals(3, preferences.getInteger("coin-wallet-version"))
    }

    @Test
    fun `completion ad multiplier pays three times only after a unique reward callback`() {
        val store = MemoryWalletStore()
        val wallet = CoinWalletRepository(store)
        val completion = wallet.awardLevelCompletion("level-1", "run-1", vehicleCount = 2, stars = 3)
        val bonusCoins = Math.multiplyExact(completion.totalCoins, 2)
        var adBonus: com.traffic.escape.compat.data.CoinRewardResult? = null
        val rewardedAd = RewardedAdCallbackGate { result ->
            if (result == RewardedAdResult.REWARDED) {
                adBonus = wallet.awardRewardedAdBonus(bonusCoins, "run-1-x3")
            }
        }

        rewardedAd.onRewardEarned()
        rewardedAd.onRewardEarned()
        rewardedAd.onDismissed()

        val closedAd = RewardedAdCallbackGate { result ->
            if (result == RewardedAdResult.REWARDED) {
                wallet.awardRewardedAdBonus(bonusCoins, "run-1-closed-x3")
            }
        }
        closedAd.onDismissed()
        closedAd.onRewardEarned()

        assertTrue(adBonus?.awarded == true)
        assertEquals(completion.totalCoins * 3, wallet.balance)
        assertEquals(CoinTransactionKind.REWARDED_AD_REWARD, wallet.transactions.last().kind)

        val restored = CoinWalletRepository(store)
        assertEquals(completion.totalCoins * 3, restored.balance)
        assertTrue(restored.awardRewardedAdBonus(bonusCoins, "run-1-x3").duplicate)
        assertEquals(completion.totalCoins * 3, restored.balance)
    }

    @Test
    fun `completion reward preview is free and triple claim persists atomically`() {
        val store = MemoryWalletStore()
        val wallet = CoinWalletRepository(store)

        val preview = wallet.previewLevelCompletionReward("level-1", "run-1", 2, 3)
        assertEquals(110, preview.totalCoins)
        assertEquals(0, wallet.balance)
        assertTrue(wallet.transactions.isEmpty())

        val claimed = wallet.awardLevelCompletion(
            "level-1",
            "run-1",
            vehicleCount = 2,
            stars = 3,
            rewardMultiplier = 3
        )
        assertEquals(110, claimed.totalCoins)
        assertEquals(330, wallet.balance)
        assertEquals(
            listOf(
                CoinTransactionKind.FIRST_COMPLETION_REWARD,
                CoinTransactionKind.THREE_STAR_BONUS,
                CoinTransactionKind.REWARDED_AD_REWARD
            ),
            wallet.transactions.map { it.kind }
        )
        assertEquals(listOf(100, 10, 220), wallet.transactions.map { it.delta })

        val restored = CoinWalletRepository(store)
        assertTrue(restored.previewLevelCompletionReward("level-1", "run-1", 2, 3).duplicate)
        assertTrue(
            restored.awardLevelCompletion(
                "level-1",
                "run-1",
                vehicleCount = 2,
                stars = 3,
                rewardMultiplier = 3
            ).duplicate
        )
        assertEquals(330, restored.balance)
    }

    @Test
    fun `configured costs validate spending and insufficient funds do not mutate balance`() {
        val wallet = CoinWalletRepository(MemoryWalletStore(balance = 10))

        assertEquals(10, wallet.cost(CoinPurchase.HINT))
        assertEquals(CoinSpendResult.SPENT, wallet.spend(CoinPurchase.HINT, "hint-1"))
        assertEquals(0, wallet.balance)
        assertEquals(CoinSpendResult.ALREADY_PROCESSED, wallet.spend(CoinPurchase.HINT, "hint-1"))
        assertEquals(CoinSpendResult.INSUFFICIENT_FUNDS, wallet.spend(CoinPurchase.CLEAR_PATH, "path-1"))
        assertEquals(CoinSpendResult.INSUFFICIENT_FUNDS, wallet.spend(CoinPurchase.SLOW_MOTION, "slow-1"))
        assertEquals(0, wallet.balance)
        assertEquals(-10, wallet.transactions.last().delta)
    }

    @Test
    fun `hint and booster charges use their configured prices`() {
        val store = MemoryWalletStore(balance = 100)
        val wallet = CoinWalletRepository(store)

        assertEquals(CoinSpendResult.SPENT, wallet.spend(CoinPurchase.HINT, "hint-1"))
        assertEquals(CoinSpendResult.SPENT, wallet.spend(CoinPurchase.CLEAR_PATH, "path-1"))
        assertEquals(CoinSpendResult.SPENT, wallet.spend(CoinPurchase.SLOW_MOTION, "slow-1"))
        assertEquals(40, wallet.balance)
        assertEquals(listOf(-10, -30, -20), wallet.transactions.map { it.delta })
    }

    @Test
    fun `negative balances and invalid operations are rejected`() {
        assertFailsWith<IllegalArgumentException> { CoinWallet(initialBalance = -1) }
        assertFailsWith<IllegalArgumentException> {
            CoinWallet(initialBalance = 0).awardLevelCompletion("level-1", "run-1", 0, 3)
        }
        assertFailsWith<IllegalArgumentException> {
            CoinWallet(initialBalance = 0).spend(CoinPurchase.HINT, "not a valid id")
        }

        val overflow = CoinWallet(initialBalance = Int.MAX_VALUE)
        assertFailsWith<ArithmeticException> {
            overflow.awardLevelCompletion("level-1", "run-1", 1, 1)
        }
        assertEquals(Int.MAX_VALUE, overflow.balance)
    }

    @Test
    fun `transaction history is bounded`() {
        val wallet = CoinWalletRepository(MemoryWalletStore())
        repeat(CoinWallet.MAX_TRANSACTION_HISTORY + 10) { index ->
            wallet.awardLevelCompletion("level-$index", "run-$index", vehicleCount = 1, stars = 3)
        }
        assertEquals(CoinWallet.MAX_TRANSACTION_HISTORY, wallet.transactions.size)
        assertTrue(wallet.transactions.all { it.balanceAfter >= 0 })
    }

    @Test
    fun `legacy coins and completed levels migrate without changing progress`() {
        val preferences = MemoryPreferences(
            mapOf(
                "coins" to 57,
                "stars.level-1" to 3,
                "best-moves.level-1" to 12,
                "best-time.level-1" to 9000L,
                "current-level" to "level-4",
                "pack-unlock-celebrated.pack-1" to true
            )
        )

        val migrated = PreferencesCoinWalletStore(preferences).load()

        assertEquals(57, migrated.balance)
        assertEquals(setOf("level-1"), migrated.firstCompletionRewardedLevels)
        assertEquals(57, preferences.getInteger("coins"))
        assertEquals(3, preferences.getInteger("stars.level-1"))
        assertEquals(12, preferences.getInteger("best-moves.level-1"))
        assertEquals(9000L, preferences.getLong("best-time.level-1"))
        assertEquals("level-4", preferences.getString("current-level"))
        assertTrue(preferences.getBoolean("pack-unlock-celebrated.pack-1"))
        assertEquals(3, preferences.getInteger("coin-wallet-version"))
        assertEquals(57L, preferences.getLong("coin-wallet-lifetime-earned"))
    }

    @Test
    fun `corrupt wallet metadata recovers from legacy balance and preserves unrelated keys`() {
        val preferences = MemoryPreferences(
            mapOf(
                "coins" to 36,
                "coin-wallet-balance" to -8,
                "coin-wallet-first.level-1" to true,
                "coin-wallet-first.bad id" to false,
                "coin-wallet-operations" to "valid-op\ninvalid op\n",
                "coin-wallet-transactions" to "broken-record\nHINT_SPEND|hint-1|10|10",
                "stars.level-2" to 2,
                "best-moves.level-2" to 8,
                "best-time.level-2" to 7000L
            )
        )

        val repaired = PreferencesCoinWalletStore(preferences).load()

        assertEquals(36, repaired.balance)
        assertEquals(setOf("level-1", "level-2"), repaired.firstCompletionRewardedLevels)
        assertEquals(listOf("valid-op"), repaired.processedOperationIds)
        assertTrue(repaired.transactions.isEmpty())
        assertFalse(preferences.contains("coin-wallet-first.bad id"))
        assertEquals(2, preferences.getInteger("stars.level-2"))
        assertEquals(8, preferences.getInteger("best-moves.level-2"))
        assertEquals(7000L, preferences.getLong("best-time.level-2"))
        assertEquals(36, preferences.getInteger("coin-wallet-balance"))
    }

    @Test
    fun `wallet awards and spending persist across repository recreation`() {
        val preferences = MemoryPreferences(mapOf("coins" to 100))
        val first = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        first.awardLevelCompletion("level-1", "run-1", vehicleCount = 2, stars = 1)
        assertEquals(CoinSpendResult.SPENT, first.spend(CoinPurchase.HINT, "hint-1"))

        val restored = PreferencesCoinWalletStore(preferences).load()
        assertEquals(190, restored.balance)
        assertEquals(200L, restored.lifetimeCoinsEarned)
        assertEquals(setOf("level-1"), restored.firstCompletionRewardedLevels)
        assertEquals(listOf("run-1", "hint-1"), restored.processedOperationIds)
        assertEquals(listOf(100, -10), restored.transactions.map { it.delta })
    }

    @Test
    fun `corrupt or missing balances recover safely`() {
        val missing = PreferencesCoinWalletStore(MemoryPreferences()).load()
        assertEquals(0, missing.balance)

        val corrupt = PreferencesCoinWalletStore(
            MemoryPreferences(mapOf("coins" to "corrupt", "coin-wallet-balance" to "invalid"))
        ).load()
        assertEquals(0, corrupt.balance)
    }

    @Test
    fun `unsupported future wallet versions are not overwritten`() {
        val preferences = MemoryPreferences(
            mapOf(
                "coin-wallet-version" to 4,
                "coins" to 99
            )
        )

        assertFailsWith<IllegalStateException> { PreferencesCoinWalletStore(preferences) }
        assertEquals(99, preferences.getInteger("coins"))
        assertFalse(preferences.contains("coin-wallet-balance"))
    }

    private class MemoryWalletStore(
        balance: Int = 0
    ) : com.traffic.escape.compat.data.CoinWalletStore {
        private var value = com.traffic.escape.compat.data.CoinWalletSnapshot(balance, emptySet(), emptyList(), emptyList())
        override fun load() = value
        override fun save(snapshot: com.traffic.escape.compat.data.CoinWalletSnapshot) {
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
