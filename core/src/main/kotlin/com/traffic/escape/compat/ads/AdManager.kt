package com.traffic.escape.compat.ads

import com.badlogic.gdx.Gdx
import com.traffic.escape.compat.subscription.NoSubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionEntitlementSource

enum class AdPlacement {
    DAILY_CHALLENGE_BONUS,
    VICTORY_COIN_MULTIPLIER,
    FREE_HINT,
    FREE_CLEAR_PATH,
    FREE_SLOW_MOTION
}

enum class BannerPlacement {
    DAILY_CHALLENGES,
    AWARDS
}

interface BannerAdsGateway {
    fun setActivePlacement(placement: BannerPlacement?)

    fun setAdsAllowed(allowed: Boolean) = Unit
}

object UnavailableBannerAdsGateway : BannerAdsGateway {
    override fun setActivePlacement(placement: BannerPlacement?) = Unit
}

data class AdConfiguration(
    val useDummyAds: Boolean,
    val adsEnabled: Boolean,
    val maximumRewardedAdsPerSession: Int = 8,
    val minimumRewardedIntervalMillis: Long = 60_000L,
    val placementSessionCaps: Map<AdPlacement, Int> = DEFAULT_PLACEMENT_CAPS,
    val interstitialFrequency: InterstitialFrequencyConfiguration =
        InterstitialFrequencyConfiguration()
) {
    init {
        require(maximumRewardedAdsPerSession >= 0)
        require(minimumRewardedIntervalMillis >= 0L)
        require(placementSessionCaps.values.all { it >= 0 })
    }

    fun sessionCap(placement: AdPlacement): Int =
        placementSessionCaps[placement] ?: maximumRewardedAdsPerSession

    companion object {
        val DEFAULT_PLACEMENT_CAPS: Map<AdPlacement, Int> = mapOf(
            AdPlacement.DAILY_CHALLENGE_BONUS to 1,
            AdPlacement.VICTORY_COIN_MULTIPLIER to 4,
            AdPlacement.FREE_HINT to 2,
            AdPlacement.FREE_CLEAR_PATH to 2,
            AdPlacement.FREE_SLOW_MOTION to 2
        )

        fun development(useDummyAds: Boolean = true): AdConfiguration =
            AdConfiguration(useDummyAds = useDummyAds, adsEnabled = true)

        fun production(adsEnabled: Boolean = true): AdConfiguration =
            AdConfiguration(useDummyAds = false, adsEnabled = adsEnabled)
    }
}

interface AdManager : DailyRewardAdsGateway {
    val isDummy: Boolean

    fun availability(placement: AdPlacement): RewardedAdAvailability

    fun showRewarded(placement: AdPlacement, onResult: (RewardedAdResult) -> Unit)

    fun recordSuccessfulLevelCompletion(completionId: String) = Unit

    fun interstitialAvailability(completionId: String): InterstitialAdAvailability =
        InterstitialAdAvailability.DISABLED

    fun showInterstitialBeforeNextLevel(
        completionId: String,
        onFinished: () -> Unit
    ): Boolean = false

    fun setBannerPlacement(placement: BannerPlacement?) = Unit

    fun close() = Unit

    override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) =
        showRewarded(AdPlacement.DAILY_CHALLENGE_BONUS, onResult)

    override fun showGameplayReward(onResult: (RewardedAdResult) -> Unit) =
        showRewarded(AdPlacement.VICTORY_COIN_MULTIPLIER, onResult)
}

fun AdManager.continueAfterOptionalInterstitial(
    rewardCollectionComplete: Boolean,
    completionId: String,
    onContinue: () -> Unit
): Boolean {
    if (!rewardCollectionComplete ||
        !showInterstitialBeforeNextLevel(completionId, onContinue)
    ) {
        onContinue()
        return false
    }
    return true
}

fun DailyRewardAdsGateway.asAdManager(
    configuration: AdConfiguration? = null
): AdManager {
    if (this is CappedAdManager) return this
    if (this === UnavailableDailyRewardAdsGateway) return this
    val selectedConfiguration = configuration ?: if (this is DummyAdManager) {
        AdConfiguration.development()
    } else {
        AdConfiguration.production()
    }
    return CappedAdManager(this, selectedConfiguration)
}

class CappedAdManager(
    private val delegate: DailyRewardAdsGateway,
    private val configuration: AdConfiguration,
    private val bannerAds: BannerAdsGateway = UnavailableBannerAdsGateway,
    private val subscription: SubscriptionEntitlementSource = NoSubscriptionEntitlement,
    private val interstitialAds: InterstitialAdsGateway =
        delegate as? InterstitialAdsGateway ?: UnavailableInterstitialAdsGateway,
    interstitialStateStore: InterstitialAdStateStore = InMemoryInterstitialAdStateStore(),
    wallClockMillis: () -> Long = System::currentTimeMillis,
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) : AdManager {
    private val placementCounts = mutableMapOf<AdPlacement, Int>()
    private var sessionCount = 0
    private var lastPresentationMillis: Long? = null
    private var activeBannerPlacement: BannerPlacement? = null
    private var effectiveBannerPlacement: BannerPlacement? = null
    private var lastAdsAllowed: Boolean? = null
    private var interstitialPresentationInProgress = false
    private var rewardedPresentationInProgress = false
    private val interstitialPolicy = InterstitialFrequencyPolicy(
        configuration.interstitialFrequency,
        interstitialStateStore,
        wallClockMillis
    )
    private val entitlementListener = subscription.addEntitlementListener {
        applyAdsPolicy()
    }

    init {
        applyAdsPolicy()
    }

    override val isDummy: Boolean
        get() = configuration.useDummyAds

    override fun availability(): RewardedAdAvailability {
        applyAdsPolicy()
        return synchronized(this) {
            if (!adsAllowedNow()) {
                RewardedAdAvailability.DISABLED
            } else if (interstitialPresentationInProgress ||
                rewardedPresentationInProgress
            ) {
                RewardedAdAvailability.UNAVAILABLE
            } else if (!interstitialPolicy.canPresentRewarded()) {
                RewardedAdAvailability.UNAVAILABLE
            } else if (AdPlacement.values().any(::canPresent)) {
                delegate.availability()
            } else {
                RewardedAdAvailability.UNAVAILABLE
            }
        }
    }

    override fun availability(placement: AdPlacement): RewardedAdAvailability {
        applyAdsPolicy()
        return synchronized(this) {
            if (!adsAllowedNow()) {
                RewardedAdAvailability.DISABLED
            } else if (interstitialPresentationInProgress ||
                rewardedPresentationInProgress
            ) {
                RewardedAdAvailability.UNAVAILABLE
            } else if (!interstitialPolicy.canPresentRewarded()) {
                RewardedAdAvailability.UNAVAILABLE
            } else if (!canPresent(placement)) {
                RewardedAdAvailability.UNAVAILABLE
            } else {
                delegate.availability()
            }
        }
    }

    override fun showRewarded(
        placement: AdPlacement,
        onResult: (RewardedAdResult) -> Unit
    ) {
        applyAdsPolicy()
        val allowed = synchronized(this) {
            if (!adsAllowedNow() ||
                interstitialPresentationInProgress ||
                rewardedPresentationInProgress ||
                delegate.availability() != RewardedAdAvailability.READY ||
                !interstitialPolicy.canPresentRewarded() ||
                !canPresent(placement)
            ) {
                false
            } else {
                sessionCount++
                placementCounts[placement] = (placementCounts[placement] ?: 0) + 1
                lastPresentationMillis = clockMillis()
                interstitialPolicy.recordRewardedPresentation()
                rewardedPresentationInProgress = true
                true
            }
        }
        if (!allowed) {
            onResult(RewardedAdResult.UNAVAILABLE)
            return
        }

        val callbackGate = RewardedAdCallbackGate { result ->
            synchronized(this) { rewardedPresentationInProgress = false }
            onResult(result)
        }
        val resultCallback: (RewardedAdResult) -> Unit = { result ->
            when (result) {
                RewardedAdResult.REWARDED -> callbackGate.onRewardEarned()
                RewardedAdResult.CLOSED_WITHOUT_REWARD -> callbackGate.onDismissed()
                RewardedAdResult.UNAVAILABLE -> callbackGate.onUnavailable()
                RewardedAdResult.FAILED -> callbackGate.onFailedToShow()
            }
        }
        try {
            when (placement) {
                AdPlacement.DAILY_CHALLENGE_BONUS ->
                    delegate.showDailyReward(resultCallback)
                else -> delegate.showGameplayReward(resultCallback)
            }
        } catch (failure: RuntimeException) {
            Gdx.app?.error("AdManager", "Reward provider failed for $placement.", failure)
            callbackGate.onFailedToShow()
        }
    }

    override fun recordSuccessfulLevelCompletion(completionId: String) {
        interstitialPolicy.recordLevelCompletion(completionId)
    }

    override fun interstitialAvailability(
        completionId: String
    ): InterstitialAdAvailability {
        applyAdsPolicy()
        return synchronized(this) {
            when {
                !adsAllowedNow() -> InterstitialAdAvailability.DISABLED
                interstitialPresentationInProgress || rewardedPresentationInProgress ||
                    !interstitialPolicy.isEligible(completionId) ->
                    InterstitialAdAvailability.UNAVAILABLE
                else -> interstitialAvailabilitySafely()
            }
        }
    }

    override fun showInterstitialBeforeNextLevel(
        completionId: String,
        onFinished: () -> Unit
    ): Boolean {
        applyAdsPolicy()
        val shouldShow = synchronized(this) {
            if (!adsAllowedNow() || interstitialPresentationInProgress ||
                rewardedPresentationInProgress ||
                !interstitialPolicy.isEligible(completionId)
            ) {
                false
            } else {
                interstitialPolicy.consumeOpportunity(completionId)
                if (interstitialAvailabilitySafely() !=
                    InterstitialAdAvailability.READY
                ) {
                    false
                } else {
                    interstitialPresentationInProgress = true
                    true
                }
            }
        }
        if (!shouldShow) return false

        val callbackGate = InterstitialCallbackGate(
            onImpressionAction = interstitialPolicy::recordInterstitialImpression,
            onFinishedAction = {
                synchronized(this) { interstitialPresentationInProgress = false }
                onFinished()
            }
        )
        try {
            interstitialAds.showInterstitial(
                onImpression = callbackGate::onImpression,
                onFinished = { callbackGate.onFinished() }
            )
        } catch (failure: RuntimeException) {
            Gdx.app?.error("AdManager", "Interstitial provider failed.", failure)
            callbackGate.onFinished()
        }
        return true
    }

    override fun setBannerPlacement(placement: BannerPlacement?) {
        synchronized(this) { activeBannerPlacement = placement }
        applyAdsPolicy()
    }

    override fun close() {
        entitlementListener.close()
    }

    override fun privacyOptionsRequired(): Boolean = delegate.privacyOptionsRequired()

    override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) =
        delegate.showPrivacyOptions(onDismissed)

    private fun canPresent(placement: AdPlacement): Boolean {
        if (sessionCount >= configuration.maximumRewardedAdsPerSession) return false
        if ((placementCounts[placement] ?: 0) >= configuration.sessionCap(placement)) return false
        val last = lastPresentationMillis ?: return true
        val now = clockMillis()
        return now >= last &&
            now - last >= configuration.minimumRewardedIntervalMillis
    }

    private fun interstitialAvailabilitySafely(): InterstitialAdAvailability =
        try {
            interstitialAds.interstitialAvailability()
        } catch (failure: RuntimeException) {
            Gdx.app?.error("AdManager", "Unable to read interstitial availability.", failure)
            InterstitialAdAvailability.UNAVAILABLE
        }

    private fun adsAllowedNow(): Boolean =
        configuration.adsEnabled &&
            !subscription.currentEntitlement.grantsAdFree()

    private fun applyAdsPolicy() {
        val allowed = adsAllowedNow()
        val (changed, placementChanged, placement) = synchronized(this) {
            val nextPlacement = activeBannerPlacement.takeIf { allowed }
            val nextAdsAllowed = lastAdsAllowed != allowed
            val nextPlacementChanged = effectiveBannerPlacement != nextPlacement
            lastAdsAllowed = allowed
            effectiveBannerPlacement = nextPlacement
            Triple(nextAdsAllowed, nextPlacementChanged, nextPlacement)
        }
        if (changed) {
            delegate.setAdsAllowed(allowed)
            if (interstitialAds !== delegate) {
                interstitialAds.setInterstitialAdsAllowed(allowed)
            }
            bannerAds.setAdsAllowed(allowed)
        }
        if (placementChanged) bannerAds.setActivePlacement(placement)
    }
}

private class InterstitialCallbackGate(
    private val onImpressionAction: () -> Unit,
    private val onFinishedAction: () -> Unit
) {
    private var impressionDelivered = false
    private var finished = false

    fun onImpression() {
        val shouldDeliver = synchronized(this) {
            if (finished || impressionDelivered) {
                false
            } else {
                impressionDelivered = true
                true
            }
        }
        if (shouldDeliver) onImpressionAction.invoke()
    }

    fun onFinished() {
        val shouldDeliver = synchronized(this) {
            if (finished) {
                false
            } else {
                finished = true
                true
            }
        }
        if (shouldDeliver) onFinishedAction.invoke()
    }
}

enum class DummyAdScenario {
    REWARDED,
    LOADING,
    NO_FILL,
    OFFLINE,
    LOAD_FAILURE,
    CLOSED_WITHOUT_REWARD,
    SHOW_FAILURE,
    DISABLED
}

class DummyAdManager(
    initialScenario: DummyAdScenario = DummyAdScenario.REWARDED
) : AdManager {
    override val isDummy: Boolean = true

    @Volatile
    var scenario: DummyAdScenario = initialScenario

    override fun availability(): RewardedAdAvailability = when (scenario) {
        DummyAdScenario.REWARDED,
        DummyAdScenario.CLOSED_WITHOUT_REWARD,
        DummyAdScenario.SHOW_FAILURE -> RewardedAdAvailability.READY
        DummyAdScenario.LOADING -> RewardedAdAvailability.LOADING
        DummyAdScenario.NO_FILL,
        DummyAdScenario.OFFLINE,
        DummyAdScenario.LOAD_FAILURE -> RewardedAdAvailability.UNAVAILABLE
        DummyAdScenario.DISABLED -> RewardedAdAvailability.DISABLED
    }

    override fun availability(placement: AdPlacement): RewardedAdAvailability = availability()

    override fun showRewarded(
        placement: AdPlacement,
        onResult: (RewardedAdResult) -> Unit
    ) =
        simulate(onResult)

    override fun privacyOptionsRequired(): Boolean = false

    override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) =
        onDismissed(false)

    private fun simulate(onResult: (RewardedAdResult) -> Unit) {
        val gate = RewardedAdCallbackGate(onResult)
        when (scenario) {
            DummyAdScenario.REWARDED -> gate.onRewardEarned()
            DummyAdScenario.CLOSED_WITHOUT_REWARD -> gate.onDismissed()
            DummyAdScenario.SHOW_FAILURE,
            DummyAdScenario.LOAD_FAILURE -> gate.onFailedToShow()
            DummyAdScenario.LOADING,
            DummyAdScenario.NO_FILL,
            DummyAdScenario.OFFLINE,
            DummyAdScenario.DISABLED -> gate.onUnavailable()
        }
    }
}
