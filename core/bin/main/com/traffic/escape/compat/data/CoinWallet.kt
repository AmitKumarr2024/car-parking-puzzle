package com.traffic.escape.compat.data

import kotlin.math.ceil

enum class CoinPurchase {
    HINT,
    CLEAR_PATH,
    SLOW_MOTION
}

enum class CoinTransactionKind {
    FIRST_COMPLETION_REWARD,
    REPLAY_COMPLETION_REWARD,
    THREE_STAR_BONUS,
    DAILY_CHALLENGE_REWARD,
    REWARDED_AD_REWARD,
    ACHIEVEMENT_REWARD,
    LIVE_EVENT_REWARD,
    HINT_SPEND,
    CLEAR_PATH_SPEND,
    SLOW_MOTION_SPEND
}

data class CoinCosts(
    val hint: Int = 10,
    val clearPath: Int = 30,
    val slowMotion: Int = 20
) {
    init {
        require(hint > 0 && clearPath > 0 && slowMotion > 0) {
            "Coin purchase costs must be positive."
        }
    }

    fun cost(purchase: CoinPurchase): Int = when (purchase) {
        CoinPurchase.HINT -> hint
        CoinPurchase.CLEAR_PATH -> clearPath
        CoinPurchase.SLOW_MOTION -> slowMotion
    }
}

data class CoinEconomyConfig(
    val firstClearCoinsPerVehicle: Int = 10,
    val replayRewardFraction: Double = 0.10,
    val threeStarPerformanceBonus: Int = 10,
    val costs: CoinCosts = CoinCosts()
) {
    init {
        require(firstClearCoinsPerVehicle > 0)
        require(replayRewardFraction.isFinite() && replayRewardFraction in 0.0..1.0)
        require(threeStarPerformanceBonus >= 0)
    }
}

data class CoinTransaction(
    val kind: CoinTransactionKind,
    val referenceId: String,
    val delta: Int,
    val balanceAfter: Int
) {
    init {
        require(referenceId.isWalletIdentifier())
        require(delta != 0)
        require(balanceAfter >= 0)
        val rewardTransaction = kind in setOf(
            CoinTransactionKind.FIRST_COMPLETION_REWARD,
            CoinTransactionKind.REPLAY_COMPLETION_REWARD,
            CoinTransactionKind.THREE_STAR_BONUS,
            CoinTransactionKind.DAILY_CHALLENGE_REWARD,
            CoinTransactionKind.REWARDED_AD_REWARD,
            CoinTransactionKind.ACHIEVEMENT_REWARD,
            CoinTransactionKind.LIVE_EVENT_REWARD
        )
        require(if (rewardTransaction) delta > 0 else delta < 0)
    }
}

data class CoinCompletionReward(
    val firstCompletion: Boolean,
    val baseCoins: Int,
    val performanceBonus: Int,
    val duplicate: Boolean
) {
    val totalCoins: Int
        get() = baseCoins + performanceBonus
}

data class CoinRewardResult(
    val awarded: Boolean,
    val duplicate: Boolean
)

enum class CoinSpendResult {
    SPENT,
    INSUFFICIENT_FUNDS,
    ALREADY_PROCESSED
}

data class CoinWalletSnapshot(
    val balance: Int,
    val firstCompletionRewardedLevels: Set<String>,
    val processedOperationIds: List<String>,
    val transactions: List<CoinTransaction>,
    val lifetimeCoinsEarned: Long = 0L
)

interface CoinWalletStore {
    fun load(): CoinWalletSnapshot
    fun save(snapshot: CoinWalletSnapshot)
}

class CoinWallet internal constructor(
    snapshot: CoinWalletSnapshot,
    private val config: CoinEconomyConfig = CoinEconomyConfig()
) {
    constructor(
        initialBalance: Int = 0,
        previouslyCompletedLevelIds: Set<String> = emptySet(),
        config: CoinEconomyConfig = CoinEconomyConfig()
    ) : this(
        CoinWalletSnapshot(
            initialBalance,
            previouslyCompletedLevelIds,
            emptyList(),
            emptyList(),
            initialBalance.coerceAtLeast(0).toLong()
        ),
        config
    )

    private var currentBalance = snapshot.balance
    private var currentLifetimeCoinsEarned = snapshot.lifetimeCoinsEarned
    private val firstCompletionRewardedLevels =
        snapshot.firstCompletionRewardedLevels.toMutableSet()
    private val processedOperationIds =
        snapshot.processedOperationIds.distinct().takeLast(MAX_PROCESSED_OPERATION_IDS).toMutableList()
    private val transactionHistory =
        snapshot.transactions.takeLast(MAX_TRANSACTION_HISTORY).toMutableList()

    init {
        require(currentBalance >= 0)
        require(currentLifetimeCoinsEarned >= 0L)
        require(firstCompletionRewardedLevels.all(String::isWalletIdentifier))
        require(processedOperationIds.all(String::isWalletIdentifier))
    }

    val balance: Int
        get() = currentBalance

    val transactions: List<CoinTransaction>
        get() = transactionHistory.toList()

    val lifetimeCoinsEarned: Long
        get() = currentLifetimeCoinsEarned

    fun cost(purchase: CoinPurchase): Int = config.costs.cost(purchase)

    fun awardLevelCompletion(
        levelId: String,
        completionId: String,
        vehicleCount: Int,
        stars: Int
    ): CoinCompletionReward {
        require(levelId.isWalletIdentifier())
        require(completionId.isWalletIdentifier())
        require(vehicleCount > 0)
        require(stars in 1..3)
        if (completionId in processedOperationIds) {
            return CoinCompletionReward(false, 0, 0, duplicate = true)
        }

        val firstCompletion = levelId !in firstCompletionRewardedLevels
        val firstClearValue = Math.multiplyExact(vehicleCount, config.firstClearCoinsPerVehicle)
        val baseCoins = if (firstCompletion) {
            firstClearValue
        } else {
            ceil(firstClearValue * config.replayRewardFraction).toInt().coerceAtLeast(1)
        }
        val performanceBonus = if (stars == 3) config.threeStarPerformanceBonus else 0
        val balanceAfterBase = Math.addExact(currentBalance, baseCoins)
        val updatedBalance = Math.addExact(balanceAfterBase, performanceBonus)

        transactionHistory += CoinTransaction(
            if (firstCompletion) {
                CoinTransactionKind.FIRST_COMPLETION_REWARD
            } else {
                CoinTransactionKind.REPLAY_COMPLETION_REWARD
            },
            completionId,
            baseCoins,
            balanceAfterBase
        )
        if (performanceBonus > 0) {
            transactionHistory += CoinTransaction(
                CoinTransactionKind.THREE_STAR_BONUS,
                completionId,
                performanceBonus,
                updatedBalance
            )
        }
        currentBalance = updatedBalance
        currentLifetimeCoinsEarned =
            saturatedAdd(currentLifetimeCoinsEarned, (baseCoins + performanceBonus).toLong())
        if (firstCompletion) firstCompletionRewardedLevels += levelId
        rememberOperation(completionId)
        trimHistory()
        return CoinCompletionReward(firstCompletion, baseCoins, performanceBonus, duplicate = false)
    }

    fun spend(purchase: CoinPurchase, operationId: String): CoinSpendResult {
        require(operationId.isWalletIdentifier())
        val cost = config.costs.cost(purchase)
        if (operationId in processedOperationIds) return CoinSpendResult.ALREADY_PROCESSED
        if (currentBalance < cost) return CoinSpendResult.INSUFFICIENT_FUNDS

        currentBalance -= cost
        transactionHistory += CoinTransaction(
            when (purchase) {
                CoinPurchase.HINT -> CoinTransactionKind.HINT_SPEND
                CoinPurchase.CLEAR_PATH -> CoinTransactionKind.CLEAR_PATH_SPEND
                CoinPurchase.SLOW_MOTION -> CoinTransactionKind.SLOW_MOTION_SPEND
            },
            operationId,
            -cost,
            currentBalance
        )
        rememberOperation(operationId)
        trimHistory()
        return CoinSpendResult.SPENT
    }

    fun awardReward(amount: Int, operationId: String, kind: CoinTransactionKind): CoinRewardResult {
        require(amount > 0)
        require(operationId.isWalletIdentifier())
        require(kind == CoinTransactionKind.DAILY_CHALLENGE_REWARD ||
            kind == CoinTransactionKind.REWARDED_AD_REWARD ||
            kind == CoinTransactionKind.ACHIEVEMENT_REWARD ||
            kind == CoinTransactionKind.LIVE_EVENT_REWARD)
        if (operationId in processedOperationIds) return CoinRewardResult(awarded = false, duplicate = true)

        val updatedBalance = Math.addExact(currentBalance, amount)
        currentBalance = updatedBalance
        currentLifetimeCoinsEarned =
            saturatedAdd(currentLifetimeCoinsEarned, amount.toLong())
        transactionHistory += CoinTransaction(kind, operationId, amount, updatedBalance)
        rememberOperation(operationId)
        trimHistory()
        return CoinRewardResult(awarded = true, duplicate = false)
    }

    internal fun snapshot(): CoinWalletSnapshot = CoinWalletSnapshot(
        balance = currentBalance,
        firstCompletionRewardedLevels = firstCompletionRewardedLevels.toSet(),
        processedOperationIds = processedOperationIds.toList(),
        transactions = transactionHistory.toList(),
        lifetimeCoinsEarned = currentLifetimeCoinsEarned
    )

    private fun rememberOperation(operationId: String) {
        processedOperationIds += operationId
        while (processedOperationIds.size > MAX_PROCESSED_OPERATION_IDS) {
            processedOperationIds.removeAt(0)
        }
    }

    private fun trimHistory() {
        while (transactionHistory.size > MAX_TRANSACTION_HISTORY) {
            transactionHistory.removeAt(0)
        }
    }

    companion object {
        const val MAX_TRANSACTION_HISTORY = 50
        const val MAX_PROCESSED_OPERATION_IDS = 128

        private fun saturatedAdd(first: Long, second: Long): Long =
            if (second > Long.MAX_VALUE - first) Long.MAX_VALUE else first + second
    }
}

class CoinWalletRepository(
    private val store: CoinWalletStore,
    private val config: CoinEconomyConfig = CoinEconomyConfig()
) {
    private val wallet = CoinWallet(store.load(), config)

    val balance: Int
        @Synchronized get() = wallet.balance

    val transactions: List<CoinTransaction>
        @Synchronized get() = wallet.transactions

    val lifetimeCoinsEarned: Long
        @Synchronized get() = wallet.lifetimeCoinsEarned

    fun cost(purchase: CoinPurchase): Int = config.costs.cost(purchase)

    @Synchronized
    fun awardLevelCompletion(
        levelId: String,
        completionId: String,
        vehicleCount: Int,
        stars: Int
    ): CoinCompletionReward {
        val reward = wallet.awardLevelCompletion(levelId, completionId, vehicleCount, stars)
        if (!reward.duplicate) store.save(wallet.snapshot())
        return reward
    }

    @Synchronized
    fun spend(purchase: CoinPurchase, operationId: String): CoinSpendResult {
        val result = wallet.spend(purchase, operationId)
        if (result == CoinSpendResult.SPENT) store.save(wallet.snapshot())
        return result
    }

    @Synchronized
    fun awardDailyReward(amount: Int, operationId: String): CoinRewardResult =
        awardReward(amount, operationId, CoinTransactionKind.DAILY_CHALLENGE_REWARD)

    @Synchronized
    fun awardRewardedAdBonus(amount: Int, operationId: String): CoinRewardResult =
        awardReward(amount, operationId, CoinTransactionKind.REWARDED_AD_REWARD)

    @Synchronized
    fun awardAchievementReward(amount: Int, operationId: String): CoinRewardResult =
        awardReward(amount, operationId, CoinTransactionKind.ACHIEVEMENT_REWARD)

    @Synchronized
    fun awardLiveEventReward(amount: Int, operationId: String): CoinRewardResult =
        awardReward(amount, operationId, CoinTransactionKind.LIVE_EVENT_REWARD)

    @Synchronized
    private fun awardReward(
        amount: Int,
        operationId: String,
        kind: CoinTransactionKind
    ): CoinRewardResult {
        val reward = wallet.awardReward(amount, operationId, kind)
        store.save(wallet.snapshot())
        return reward
    }
}

internal fun String.isWalletIdentifier(): Boolean =
    length in 1..128 && all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
