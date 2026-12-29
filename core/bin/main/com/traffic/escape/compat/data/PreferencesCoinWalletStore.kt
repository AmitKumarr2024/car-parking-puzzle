package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

class PreferencesCoinWalletStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PROGRESS_PREFERENCES_NAME),
    previouslyCompletedLevelIds: Set<String> = emptySet()
) : CoinWalletStore {
    private val migratedCompletedLevelIds = previouslyCompletedLevelIds.filter(String::isWalletIdentifier).toSet()
    private var state = migrateAndRecover()

    override fun load(): CoinWalletSnapshot = state

    override fun save(snapshot: CoinWalletSnapshot) {
        require(snapshot.balance >= 0)
        require(snapshot.firstCompletionRewardedLevels.all(String::isWalletIdentifier))
        require(snapshot.processedCompletionIds.all(String::isWalletIdentifier))
        require(snapshot.processedOperationIds.all(String::isWalletIdentifier))
        require(snapshot.transactions.size <= CoinWallet.MAX_TRANSACTION_HISTORY)
        require(snapshot.lifetimeCoinsEarned >= 0L)

        preferences.putInteger(PROGRESS_COIN_BALANCE_KEY, snapshot.balance)
        preferences.putInteger(WALLET_BALANCE_KEY, snapshot.balance)
        preferences.putInteger(WALLET_VERSION_KEY, CURRENT_WALLET_VERSION)
        preferences.putLong(LIFETIME_EARNED_KEY, snapshot.lifetimeCoinsEarned)

        val firstRewardKeys = snapshot.firstCompletionRewardedLevels
            .mapTo(mutableSetOf()) { "$FIRST_REWARD_PREFIX$it" }
        preferences.get().keys
            .filter { it.startsWith(FIRST_REWARD_PREFIX) && it !in firstRewardKeys }
            .forEach(preferences::remove)
        snapshot.firstCompletionRewardedLevels.forEach {
            preferences.putBoolean("$FIRST_REWARD_PREFIX$it", true)
        }

        preferences.putString(
            OPERATIONS_KEY,
            snapshot.processedOperationIds.takeLast(CoinWallet.MAX_PROCESSED_OPERATION_IDS).joinToString("\n")
        )
        preferences.putString(COMPLETION_IDS_KEY, snapshot.processedCompletionIds.sorted().joinToString("\n"))
        preferences.putString(
            TRANSACTIONS_KEY,
            snapshot.transactions.takeLast(CoinWallet.MAX_TRANSACTION_HISTORY).joinToString("\n") {
                "${it.kind.name}|${it.referenceId}|${it.delta}|${it.balanceAfter}"
            }
        )
        preferences.flush()
        state = snapshot
    }

    private fun migrateAndRecover(): CoinWalletSnapshot {
        val savedValues = preferences.get().toMap()
        val rawVersion = savedValues[WALLET_VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= LEGACY_WALLET_VERSION }
            ?: LEGACY_WALLET_VERSION
        check(version <= CURRENT_WALLET_VERSION) {
            "Coin wallet version $version is newer than supported version $CURRENT_WALLET_VERSION."
        }
        var changed = rawVersion != CURRENT_WALLET_VERSION

        val legacyBalance = (savedValues[PROGRESS_COIN_BALANCE_KEY] as? Int)?.coerceAtLeast(0) ?: 0
        val storedWalletBalance = savedValues[WALLET_BALANCE_KEY] as? Int
        val balance = storedWalletBalance?.takeIf { it >= 0 } ?: legacyBalance
        if (storedWalletBalance != balance ||
            (savedValues[PROGRESS_COIN_BALANCE_KEY] as? Int) != balance
        ) {
            changed = true
        }

        val firstRewardedLevels = mutableSetOf<String>()
        savedValues.forEach { (key, value) ->
            if (!key.startsWith(FIRST_REWARD_PREFIX)) return@forEach
            val levelId = key.removePrefix(FIRST_REWARD_PREFIX)
            if (value == true && levelId.isWalletIdentifier()) {
                firstRewardedLevels += levelId
            } else {
                preferences.remove(key)
                changed = true
            }
        }
        val completedInLegacySave = savedValues.mapNotNull { (key, value) ->
            if (key.startsWith(STARS_PREFIX) && value is Int && value > 0) {
                key.removePrefix(STARS_PREFIX).takeIf(String::isWalletIdentifier)
            } else {
                null
            }
        }.toSet()
        if (firstRewardedLevels.addAll(migratedCompletedLevelIds + completedInLegacySave)) {
            changed = true
        }

        val (operationIds, operationsWereRepaired) = readOperationIds(savedValues[OPERATIONS_KEY])
        val (transactions, transactionsWereRepaired) = readTransactions(savedValues[TRANSACTIONS_KEY])
        if (operationsWereRepaired || transactionsWereRepaired) changed = true
        val (savedCompletionIds, completionIdsWereRepaired) =
            readCompletionIds(savedValues[COMPLETION_IDS_KEY])
        if (completionIdsWereRepaired) changed = true
        val completionIds = savedCompletionIds + transactions.asSequence()
            .filter {
                it.kind == CoinTransactionKind.FIRST_COMPLETION_REWARD ||
                    it.kind == CoinTransactionKind.REPLAY_COMPLETION_REWARD
            }
            .map { it.referenceId }
            .toSet()
        if (completionIds != savedCompletionIds) changed = true
        val recordedEarned = (savedValues[LIFETIME_EARNED_KEY] as? Long)?.takeIf { it >= 0L }
        val lifetimeCoinsEarned = recordedEarned ?: maxOf(
            balance.toLong(),
            transactions.asSequence().filter { it.delta > 0 }.sumOf { it.delta.toLong() }
        )
        if (savedValues[LIFETIME_EARNED_KEY] != lifetimeCoinsEarned) changed = true

        val recovered = CoinWalletSnapshot(
            balance = balance,
            firstCompletionRewardedLevels = firstRewardedLevels,
            processedOperationIds = operationIds,
            transactions = transactions,
            lifetimeCoinsEarned = lifetimeCoinsEarned,
            processedCompletionIds = completionIds
        )
        if (changed) save(recovered)
        return recovered
    }

    private fun readOperationIds(rawValue: Any?): Pair<List<String>, Boolean> {
        if (rawValue == null) return emptyList<String>() to false
        if (rawValue !is String) return emptyList<String>() to true
        val items = rawValue.split('\n').filter(String::isNotEmpty)
        val valid = items.filter(String::isWalletIdentifier).distinct()
            .takeLast(CoinWallet.MAX_PROCESSED_OPERATION_IDS)
        return valid to (items.size != valid.size)
    }

    private fun readCompletionIds(rawValue: Any?): Pair<Set<String>, Boolean> {
        if (rawValue == null) return emptySet<String>() to false
        if (rawValue !is String) return emptySet<String>() to true
        val items = rawValue.split('\n').filter(String::isNotEmpty)
        val valid = items.filter(String::isWalletIdentifier).toSet()
        return valid to (items.size != valid.size)
    }

    private fun readTransactions(rawValue: Any?): Pair<List<CoinTransaction>, Boolean> {
        if (rawValue == null) return emptyList<CoinTransaction>() to false
        if (rawValue !is String) return emptyList<CoinTransaction>() to true
        var repaired = false
        val transactions = rawValue.split('\n')
            .filter(String::isNotEmpty)
            .mapNotNull { line ->
                val fields = line.split('|')
                if (fields.size != 4) {
                    repaired = true
                    return@mapNotNull null
                }
                val kind = try {
                    CoinTransactionKind.valueOf(fields[0])
                } catch (_: IllegalArgumentException) {
                    repaired = true
                    return@mapNotNull null
                }
                val delta = fields[2].toIntOrNull()
                val balanceAfter = fields[3].toIntOrNull()
                if (delta == null || balanceAfter == null) {
                    repaired = true
                    return@mapNotNull null
                }
                try {
                    CoinTransaction(kind, fields[1], delta, balanceAfter)
                } catch (_: IllegalArgumentException) {
                    repaired = true
                    null
                }
            }
        val retained = transactions.takeLast(CoinWallet.MAX_TRANSACTION_HISTORY)
        if (retained.size != transactions.size) repaired = true
        return retained to repaired
    }

    private companion object {
        const val WALLET_VERSION_KEY = "coin-wallet-version"
        const val LEGACY_WALLET_VERSION = 0
        const val WALLET_BALANCE_KEY = "coin-wallet-balance"
        const val LIFETIME_EARNED_KEY = "coin-wallet-lifetime-earned"
        const val FIRST_REWARD_PREFIX = "coin-wallet-first."
        const val OPERATIONS_KEY = "coin-wallet-operations"
        const val COMPLETION_IDS_KEY = "coin-wallet-completions"
        const val TRANSACTIONS_KEY = "coin-wallet-transactions"
        const val STARS_PREFIX = "stars."
        const val CURRENT_WALLET_VERSION = 3
    }
}
