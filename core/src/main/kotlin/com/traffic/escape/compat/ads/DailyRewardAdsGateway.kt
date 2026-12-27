package com.traffic.escape.compat.ads

enum class RewardedAdAvailability {
    LOADING,
    READY,
    UNAVAILABLE,
    DISABLED
}

enum class RewardedAdResult {
    REWARDED,
    CLOSED_WITHOUT_REWARD,
    UNAVAILABLE,
    FAILED
}

class AdLoadRetryPolicy(
    private val initialDelayMillis: Long = 5_000L,
    private val maximumDelayMillis: Long = 300_000L
) {
    private var failureCount = 0

    init {
        require(initialDelayMillis > 0L)
        require(maximumDelayMillis >= initialDelayMillis)
    }

    @Synchronized
    fun nextDelayMillis(): Long {
        var delay = initialDelayMillis
        repeat(failureCount.coerceAtMost(MAX_BACKOFF_STEPS)) {
            delay = if (delay > maximumDelayMillis / 2L) {
                maximumDelayMillis
            } else {
                minOf(maximumDelayMillis, delay * 2L)
            }
        }
        failureCount = (failureCount + 1).coerceAtMost(MAX_BACKOFF_STEPS)
        return delay
    }

    @Synchronized
    fun reset() {
        failureCount = 0
    }

    private companion object {
        const val MAX_BACKOFF_STEPS = 32
    }
}

interface DailyRewardAdsGateway {
    fun availability(): RewardedAdAvailability
    fun showDailyReward(onResult: (RewardedAdResult) -> Unit)
    fun setAdsAllowed(allowed: Boolean) = Unit
    fun showGameplayReward(onResult: (RewardedAdResult) -> Unit) =
        showDailyReward(onResult)
    fun privacyOptionsRequired(): Boolean
    fun showPrivacyOptions(onDismissed: (Boolean) -> Unit)
}

object UnavailableDailyRewardAdsGateway : AdManager {
    override val isDummy: Boolean = false

    override fun availability(): RewardedAdAvailability = RewardedAdAvailability.DISABLED

    override fun availability(placement: AdPlacement): RewardedAdAvailability =
        RewardedAdAvailability.DISABLED

    override fun showRewarded(placement: AdPlacement, onResult: (RewardedAdResult) -> Unit) {
        onResult(RewardedAdResult.UNAVAILABLE)
    }

    override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) {
        onResult(RewardedAdResult.UNAVAILABLE)
    }

    override fun privacyOptionsRequired(): Boolean = false

    override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) {
        onDismissed(false)
    }
}

class RewardedAdCallbackGate(
    private val onResult: (RewardedAdResult) -> Unit
) {
    private var completed = false

    @Synchronized
    fun onRewardEarned() {
        if (completed) return
        completed = true
        onResult(RewardedAdResult.REWARDED)
    }

    @Synchronized
    fun onDismissed() {
        if (completed) return
        completed = true
        onResult(RewardedAdResult.CLOSED_WITHOUT_REWARD)
    }

    @Synchronized
    fun onFailedToShow() {
        if (completed) return
        completed = true
        onResult(RewardedAdResult.FAILED)
    }

    @Synchronized
    fun onUnavailable() {
        if (completed) return
        completed = true
        onResult(RewardedAdResult.UNAVAILABLE)
    }
}
