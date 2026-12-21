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

interface DailyRewardAdsGateway {
    fun availability(): RewardedAdAvailability
    fun showDailyReward(onResult: (RewardedAdResult) -> Unit)
    fun privacyOptionsRequired(): Boolean
    fun showPrivacyOptions(onDismissed: (Boolean) -> Unit)
}

object UnavailableDailyRewardAdsGateway : DailyRewardAdsGateway {
    override fun availability(): RewardedAdAvailability = RewardedAdAvailability.DISABLED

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
}
