package com.traffic.escape.compat.ads

data class InterstitialFrequencyConfiguration(
    val enabled: Boolean = true,
    val introductoryCompletedLevels: Int = 5,
    val completedLevelsBetweenAds: Int = 5,
    val minimumIntervalMillis: Long = 180_000L,
    val maximumImpressionsPerUtcDay: Int = 3,
    val minimumAfterRewardedMillis: Long = 120_000L
) {
    init {
        require(introductoryCompletedLevels >= 0)
        require(completedLevelsBetweenAds > 0)
        require(minimumIntervalMillis >= 0L)
        require(maximumImpressionsPerUtcDay >= 0)
        require(minimumAfterRewardedMillis >= 0L)
    }
}

data class InterstitialAdState(
    val completedLevels: Int = 0,
    val lastCountedCompletionId: String? = null,
    val lastConsideredCompletionId: String? = null,
    val lastInterstitialAtMillis: Long? = null,
    val lastRewardedAtMillis: Long? = null,
    val utcDayIndex: Long = Long.MIN_VALUE,
    val impressionsToday: Int = 0
)

interface InterstitialAdStateStore {
    fun load(): InterstitialAdState

    fun save(state: InterstitialAdState)
}

class InMemoryInterstitialAdStateStore(
    initialState: InterstitialAdState = InterstitialAdState()
) : InterstitialAdStateStore {
    private var state = initialState

    @Synchronized
    override fun load(): InterstitialAdState = state

    @Synchronized
    override fun save(state: InterstitialAdState) {
        this.state = state
    }
}

class InterstitialFrequencyPolicy(
    private val configuration: InterstitialFrequencyConfiguration,
    private val store: InterstitialAdStateStore,
    private val clockMillis: () -> Long
) {
    private var state = store.load().sanitized()

    @Synchronized
    fun recordLevelCompletion(completionId: String) {
        require(completionId.isNotBlank())
        if (state.lastCountedCompletionId == completionId) return
        state = state.copy(
            completedLevels = if (state.completedLevels == Int.MAX_VALUE) {
                Int.MAX_VALUE
            } else {
                state.completedLevels + 1
            },
            lastCountedCompletionId = completionId
        )
        store.save(state)
    }

    @Synchronized
    fun isEligible(completionId: String): Boolean {
        require(completionId.isNotBlank())
        refreshUtcDay()
        val completedAfterIntro =
            state.completedLevels - configuration.introductoryCompletedLevels
        return configuration.enabled &&
            completedAfterIntro >= configuration.completedLevelsBetweenAds &&
            completedAfterIntro % configuration.completedLevelsBetweenAds == 0 &&
            state.lastConsideredCompletionId != completionId &&
            state.impressionsToday < configuration.maximumImpressionsPerUtcDay &&
            hasElapsed(state.lastInterstitialAtMillis, configuration.minimumIntervalMillis) &&
            hasElapsed(state.lastRewardedAtMillis, configuration.minimumAfterRewardedMillis)
    }

    @Synchronized
    fun consumeOpportunity(completionId: String) {
        require(completionId.isNotBlank())
        state = state.copy(lastConsideredCompletionId = completionId)
        store.save(state)
    }

    @Synchronized
    fun recordInterstitialImpression() {
        refreshUtcDay()
        state = state.copy(
            lastInterstitialAtMillis = clockMillis(),
            impressionsToday = (state.impressionsToday + 1).coerceAtMost(Int.MAX_VALUE)
        )
        store.save(state)
    }

    @Synchronized
    fun recordRewardedPresentation() {
        state = state.copy(lastRewardedAtMillis = clockMillis())
        store.save(state)
    }

    @Synchronized
    fun canPresentRewarded(): Boolean =
        hasElapsed(
            state.lastInterstitialAtMillis,
            configuration.minimumAfterRewardedMillis
        )

    @Synchronized
    fun snapshot(): InterstitialAdState {
        refreshUtcDay()
        return state
    }

    private fun hasElapsed(lastAtMillis: Long?, requiredMillis: Long): Boolean {
        if (lastAtMillis == null) return true
        val now = clockMillis()
        return now >= lastAtMillis && now - lastAtMillis >= requiredMillis
    }

    private fun refreshUtcDay() {
        val now = clockMillis()
        val currentDay = Math.floorDiv(now, MILLIS_PER_DAY)
        if (state.utcDayIndex == Long.MIN_VALUE) {
            state = state.copy(utcDayIndex = currentDay)
            store.save(state)
        } else if (currentDay > state.utcDayIndex) {
            state = state.copy(utcDayIndex = currentDay, impressionsToday = 0)
            store.save(state)
        }
    }

    private fun InterstitialAdState.sanitized(): InterstitialAdState = copy(
        completedLevels = completedLevels.coerceAtLeast(0),
        impressionsToday = impressionsToday.coerceAtLeast(0)
    )

    private companion object {
        const val MILLIS_PER_DAY = 86_400_000L
    }
}

enum class InterstitialAdAvailability {
    LOADING,
    READY,
    UNAVAILABLE,
    DISABLED
}

enum class InterstitialAdResult {
    DISMISSED,
    UNAVAILABLE,
    FAILED
}

interface InterstitialAdsGateway {
    fun interstitialAvailability(): InterstitialAdAvailability

    fun showInterstitial(
        onImpression: () -> Unit,
        onFinished: (InterstitialAdResult) -> Unit
    )

    fun setInterstitialAdsAllowed(allowed: Boolean) = Unit
}

object UnavailableInterstitialAdsGateway : InterstitialAdsGateway {
    override fun interstitialAvailability(): InterstitialAdAvailability =
        InterstitialAdAvailability.DISABLED

    override fun showInterstitial(
        onImpression: () -> Unit,
        onFinished: (InterstitialAdResult) -> Unit
    ) {
        onFinished(InterstitialAdResult.UNAVAILABLE)
    }
}

internal fun shouldShowInterstitialAdLabel(
    nextAvailable: Boolean,
    rewardCollectionComplete: Boolean,
    victorySettled: Boolean,
    availability: InterstitialAdAvailability
): Boolean =
    nextAvailable &&
        rewardCollectionComplete &&
        victorySettled &&
        availability == InterstitialAdAvailability.READY
