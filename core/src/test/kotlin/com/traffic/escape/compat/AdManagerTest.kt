package com.traffic.escape.compat

import com.traffic.escape.compat.ads.AdConfiguration
import com.traffic.escape.compat.ads.AdLoadRetryPolicy
import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.BannerAdsGateway
import com.traffic.escape.compat.ads.BannerPlacement
import com.traffic.escape.compat.ads.CappedAdManager
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.DummyAdManager
import com.traffic.escape.compat.ads.DummyAdScenario
import com.traffic.escape.compat.ads.InterstitialAdAvailability
import com.traffic.escape.compat.ads.InterstitialAdResult
import com.traffic.escape.compat.ads.InMemoryInterstitialAdStateStore
import com.traffic.escape.compat.ads.InterstitialAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.ads.asAdManager
import com.traffic.escape.compat.ads.continueAfterOptionalInterstitial
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdManagerTest {
    @Test
    fun `placement caps and cooldown prevent repeated rewarded requests`() {
        var now = 10_000L
        val gateway = RecordingAdGateway()
        val manager = CappedAdManager(
            gateway,
            AdConfiguration(
                useDummyAds = false,
                adsEnabled = true,
                maximumRewardedAdsPerSession = 3,
                minimumRewardedIntervalMillis = 100L,
                placementSessionCaps = mapOf(
                    AdPlacement.DAILY_CHALLENGE_BONUS to 1,
                    AdPlacement.FREE_HINT to 1
                )
            )
        ) { now }

        assertEquals(
            RewardedAdAvailability.READY,
            manager.availability(AdPlacement.DAILY_CHALLENGE_BONUS)
        )
        manager.showRewarded(AdPlacement.DAILY_CHALLENGE_BONUS) {}
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )

        now += 100L
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.DAILY_CHALLENGE_BONUS)
        )
        assertEquals(
            RewardedAdAvailability.READY,
            manager.availability(AdPlacement.FREE_HINT)
        )
        manager.showRewarded(AdPlacement.FREE_HINT) {}

        now += 100L
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )
        assertEquals(2, gateway.presentations)
    }

    @Test
    fun `global session cap blocks placements after successful presentations`() {
        val gateway = RecordingAdGateway()
        val manager = CappedAdManager(
            gateway,
            AdConfiguration(
                useDummyAds = false,
                adsEnabled = true,
                maximumRewardedAdsPerSession = 1,
                minimumRewardedIntervalMillis = 0L
            )
        ) { 1L }

        manager.showRewarded(AdPlacement.VICTORY_COIN_MULTIPLIER) {}

        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )
        var result: RewardedAdResult? = null
        manager.showRewarded(AdPlacement.FREE_HINT) { result = it }
        assertEquals(RewardedAdResult.UNAVAILABLE, result)
        assertEquals(1, gateway.presentations)
    }

    @Test
    fun `only first rewarded callback is forwarded`() {
        val gateway = RecordingAdGateway().apply { duplicateCallbacks = true }
        val manager = CappedAdManager(
            gateway,
            AdConfiguration.development(useDummyAds = false)
        ) { 100L }
        val results = mutableListOf<RewardedAdResult>()

        manager.showRewarded(AdPlacement.FREE_HINT, results::add)

        assertEquals(listOf(RewardedAdResult.REWARDED), results)
    }

    @Test
    fun `dummy provider simulates loading no fill failure and earned reward`() {
        val dummy = DummyAdManager(DummyAdScenario.LOADING)
        val manager = CappedAdManager(
            dummy,
            AdConfiguration.development()
        ) { 100L }

        assertTrue(manager.isDummy)
        assertEquals(
            RewardedAdAvailability.LOADING,
            manager.availability(AdPlacement.FREE_HINT)
        )

        dummy.scenario = DummyAdScenario.NO_FILL
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )

        dummy.scenario = DummyAdScenario.OFFLINE
        var offlineResult: RewardedAdResult? = null
        manager.showRewarded(AdPlacement.FREE_HINT) { offlineResult = it }
        assertEquals(RewardedAdResult.UNAVAILABLE, offlineResult)

        dummy.scenario = DummyAdScenario.LOAD_FAILURE
        var failureResult: RewardedAdResult? = null
        dummy.showDailyReward { failureResult = it }
        assertEquals(RewardedAdResult.FAILED, failureResult)

        dummy.scenario = DummyAdScenario.REWARDED
        var earnedResult: RewardedAdResult? = null
        manager.showRewarded(AdPlacement.FREE_HINT) { earnedResult = it }
        assertEquals(RewardedAdResult.REWARDED, earnedResult)
    }

    @Test
    fun `offline and unavailable outcomes preserve fallback and recover when ads become ready`() {
        val dummy = DummyAdManager(DummyAdScenario.OFFLINE)
        val manager = CappedAdManager(
            dummy,
            AdConfiguration(
                useDummyAds = true,
                adsEnabled = true,
                maximumRewardedAdsPerSession = 10,
                minimumRewardedIntervalMillis = 0L,
                placementSessionCaps = AdPlacement.values().associateWith { 10 }
            )
        ) { 100L }

        listOf(DummyAdScenario.OFFLINE, DummyAdScenario.NO_FILL, DummyAdScenario.LOAD_FAILURE)
            .forEach { scenario ->
                dummy.scenario = scenario
                var result: RewardedAdResult? = null
                manager.showRewarded(AdPlacement.FREE_HINT) { result = it }
                assertEquals(RewardedAdResult.UNAVAILABLE, result, "$scenario must not reward")
            }

        val expectedResults = mapOf(
            DummyAdScenario.SHOW_FAILURE to RewardedAdResult.FAILED,
            DummyAdScenario.CLOSED_WITHOUT_REWARD to RewardedAdResult.CLOSED_WITHOUT_REWARD,
            DummyAdScenario.REWARDED to RewardedAdResult.REWARDED
        )
        expectedResults.forEach { (scenario, expected) ->
            dummy.scenario = scenario
            var result: RewardedAdResult? = null
            manager.showRewarded(AdPlacement.FREE_HINT) { result = it }
            assertEquals(expected, result, "$scenario result")
        }

        dummy.scenario = DummyAdScenario.OFFLINE
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )
        dummy.scenario = DummyAdScenario.REWARDED
        assertEquals(
            RewardedAdAvailability.READY,
            manager.availability(AdPlacement.FREE_HINT)
        )
        var recoveredResult: RewardedAdResult? = null
        manager.showRewarded(AdPlacement.FREE_HINT) { recoveredResult = it }
        assertEquals(RewardedAdResult.REWARDED, recoveredResult)
    }

    @Test
    fun `load retry backoff is bounded and resets after recovery`() {
        val policy = AdLoadRetryPolicy(initialDelayMillis = 5L, maximumDelayMillis = 20L)

        assertEquals(5L, policy.nextDelayMillis())
        assertEquals(10L, policy.nextDelayMillis())
        assertEquals(20L, policy.nextDelayMillis())
        assertEquals(20L, policy.nextDelayMillis())

        policy.reset()

        assertEquals(5L, policy.nextDelayMillis())
    }

    @Test
    fun `ad-disabled configuration never requests an ad or grants a reward`() {
        val gateway = RecordingAdGateway()
        val manager = CappedAdManager(
            gateway,
            AdConfiguration.production(adsEnabled = false)
        ) { 100L }
        var result: RewardedAdResult? = null

        manager.showRewarded(AdPlacement.VICTORY_COIN_MULTIPLIER) { result = it }

        assertFalse(manager.isDummy)
        assertEquals(RewardedAdAvailability.DISABLED, manager.availability())
        assertEquals(RewardedAdResult.UNAVAILABLE, result)
        assertEquals(0, gateway.presentations)
    }

    @Test
    fun `banner placement changes are deduplicated and cleared on other screens`() {
        val banners = RecordingBannerGateway()
        val manager = CappedAdManager(
            RecordingAdGateway(),
            AdConfiguration.development(),
            bannerAds = banners
        )

        manager.setBannerPlacement(BannerPlacement.DAILY_CHALLENGES)
        manager.setBannerPlacement(BannerPlacement.DAILY_CHALLENGES)
        manager.setBannerPlacement(BannerPlacement.AWARDS)
        manager.setBannerPlacement(null)
        manager.setBannerPlacement(null)

        assertEquals(
            listOf(
                BannerPlacement.DAILY_CHALLENGES,
                BannerPlacement.AWARDS,
                null
            ),
            banners.placements
        )
    }

    @Test
    fun `disabled ads clear and do not expose banner placements`() {
        val banners = RecordingBannerGateway()
        val manager = CappedAdManager(
            RecordingAdGateway(),
            AdConfiguration.production(adsEnabled = false),
            bannerAds = banners
        )

        manager.setBannerPlacement(BannerPlacement.AWARDS)

        assertTrue(banners.placements.isEmpty())
    }

    @Test
    fun `next level waits for eligible interstitial dismissal only after reward collection`() {
        val interstitials = RecordingInterstitialGateway()
        val interstitialState = InMemoryInterstitialAdStateStore()
        var now = 1_000_000L
        val manager = CappedAdManager(
            RecordingAdGateway(),
            AdConfiguration.development(useDummyAds = false),
            interstitialAds = interstitials,
            interstitialStateStore = interstitialState,
            wallClockMillis = { now }
        )
        repeat(10) { manager.recordSuccessfulLevelCompletion("completion-${it + 1}") }
        var continued = 0

        assertFalse(
            manager.continueAfterOptionalInterstitial(
                rewardCollectionComplete = false,
                completionId = "completion-10"
            ) { continued++ }
        )
        assertEquals(0, interstitials.presentations)
        assertEquals(1, continued)

        assertTrue(
            manager.continueAfterOptionalInterstitial(
                rewardCollectionComplete = true,
                completionId = "completion-10"
            ) { continued++ }
        )
        assertEquals(1, interstitials.presentations)
        assertEquals(1, continued)

        repeat(5) { manager.recordSuccessfulLevelCompletion("completion-${it + 11}") }
        now += 180_000L
        assertEquals(
            InterstitialAdAvailability.UNAVAILABLE,
            manager.interstitialAvailability("completion-15")
        )
        assertFalse(manager.showInterstitialBeforeNextLevel("completion-15") {})
        assertEquals(1, interstitials.presentations)
        interstitials.impression()
        interstitials.impression()
        interstitials.finish()
        interstitials.finish()

        assertEquals(1, interstitialState.load().impressionsToday)
        assertEquals(2, continued)
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )
        now += 120_000L
        assertEquals(
            RewardedAdAvailability.READY,
            manager.availability(AdPlacement.FREE_HINT)
        )
        now += 180_000L
        assertEquals(
            InterstitialAdAvailability.READY,
            manager.interstitialAvailability("completion-15")
        )
    }

    @Test
    fun `unavailable interstitial continues immediately without waiting`() {
        val interstitials = RecordingInterstitialGateway(
            InterstitialAdAvailability.UNAVAILABLE
        )
        val manager = CappedAdManager(
            RecordingAdGateway(),
            AdConfiguration.development(useDummyAds = false),
            interstitialAds = interstitials,
            wallClockMillis = { 1_000_000L }
        )
        repeat(10) { manager.recordSuccessfulLevelCompletion("completion-${it + 1}") }
        var continued = 0

        assertFalse(
            manager.continueAfterOptionalInterstitial(
                rewardCollectionComplete = true,
                completionId = "completion-10"
            ) { continued++ }
        )

        assertEquals(1, continued)
        assertEquals(0, interstitials.presentations)
    }

    @Test
    fun `privacy options requirement and form result are delegated to the provider`() {
        val gateway = RecordingAdGateway().apply {
            privacyOptionsAreRequired = true
            privacyFormResult = true
        }
        val manager = CappedAdManager(
            gateway,
            AdConfiguration.development(useDummyAds = false)
        ) { 100L }
        var dismissedSuccessfully: Boolean? = null

        assertTrue(manager.privacyOptionsRequired())
        manager.showPrivacyOptions { dismissedSuccessfully = it }

        assertEquals(1, gateway.privacyOptionsPresentations)
        assertEquals(true, dismissedSuccessfully)
    }

    @Test
    fun `raw dummy gateway is centrally capped and visibly identified`() {
        val manager = DummyAdManager().asAdManager()

        assertTrue(manager.isDummy)
        manager.showRewarded(AdPlacement.DAILY_CHALLENGE_BONUS) {}
        assertEquals(
            RewardedAdAvailability.UNAVAILABLE,
            manager.availability(AdPlacement.FREE_HINT)
        )
    }

    private class RecordingAdGateway : DailyRewardAdsGateway {
        var presentations = 0
        var duplicateCallbacks = false
        var privacyOptionsAreRequired = false
        var privacyFormResult = false
        var privacyOptionsPresentations = 0
        var currentAvailability = RewardedAdAvailability.READY

        override fun availability(): RewardedAdAvailability = currentAvailability

        override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) =
            present(onResult)

        override fun showGameplayReward(onResult: (RewardedAdResult) -> Unit) =
            present(onResult)

        override fun privacyOptionsRequired(): Boolean = privacyOptionsAreRequired

        override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) {
            privacyOptionsPresentations++
            onDismissed(privacyFormResult)
        }

        private fun present(onResult: (RewardedAdResult) -> Unit) {
            presentations++
            onResult(RewardedAdResult.REWARDED)
            if (duplicateCallbacks) {
                onResult(RewardedAdResult.FAILED)
                onResult(RewardedAdResult.REWARDED)
            }
        }
    }

    private class RecordingBannerGateway : BannerAdsGateway {
        val placements = mutableListOf<BannerPlacement?>()

        override fun setActivePlacement(placement: BannerPlacement?) {
            placements += placement
            }
    }

    private class RecordingInterstitialGateway(
        var currentAvailability: InterstitialAdAvailability =
            InterstitialAdAvailability.READY
    ) : InterstitialAdsGateway {
        var presentations = 0
        private var impressionCallback: (() -> Unit)? = null
        private var finishedCallback: ((InterstitialAdResult) -> Unit)? = null

        override fun interstitialAvailability(): InterstitialAdAvailability =
            currentAvailability

        override fun showInterstitial(
            onImpression: () -> Unit,
            onFinished: (InterstitialAdResult) -> Unit
        ) {
            presentations++
            impressionCallback = onImpression
            finishedCallback = onFinished
        }

        fun impression() {
            impressionCallback?.invoke()
        }

        fun finish() {
            finishedCallback?.invoke(InterstitialAdResult.DISMISSED)
        }
    }
}
