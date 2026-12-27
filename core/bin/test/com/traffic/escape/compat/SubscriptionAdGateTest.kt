package com.traffic.escape.compat

import com.traffic.escape.compat.ads.AdConfiguration
import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.BannerAdsGateway
import com.traffic.escape.compat.ads.BannerPlacement
import com.traffic.escape.compat.ads.CappedAdManager
import com.traffic.escape.compat.ads.DailyRewardAdsGateway
import com.traffic.escape.compat.ads.InterstitialAdAvailability
import com.traffic.escape.compat.ads.InterstitialAdResult
import com.traffic.escape.compat.ads.InterstitialAdsGateway
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.subscription.MutableSubscriptionEntitlementSource
import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionEntitlementState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubscriptionAdGateTest {
    @Test
    fun `only verified supported unexpired states grant ad free access`() {
        val expiry = System.currentTimeMillis() + 60_000L
        val entitledStates = listOf(
            SubscriptionEntitlementState.ACTIVE,
            SubscriptionEntitlementState.IN_GRACE_PERIOD,
            SubscriptionEntitlementState.CANCELED_BUT_ACTIVE
        )

        entitledStates.forEach { state ->
            assertTrue(entitlement(state, expiry).grantsAdFree())
        }
        listOf(
            SubscriptionEntitlementState.EXPIRED,
            SubscriptionEntitlementState.ON_HOLD,
            SubscriptionEntitlementState.PAUSED,
            SubscriptionEntitlementState.PENDING,
            SubscriptionEntitlementState.UNKNOWN
        ).forEach { state ->
            assertFalse(entitlement(state, expiry).grantsAdFree())
        }
        assertFalse(entitlement(SubscriptionEntitlementState.ACTIVE, System.currentTimeMillis()).grantsAdFree())
        assertFalse(
            entitlement(SubscriptionEntitlementState.ACTIVE, expiry)
                .copy(productId = "other_product")
                .grantsAdFree()
        )
        assertFalse(
            entitlement(SubscriptionEntitlementState.ACTIVE, expiry)
                .copy(basePlanId = "unsupported")
                .grantsAdFree()
        )
        assertFalse(
            entitlement(SubscriptionEntitlementState.ACTIVE, expiry)
                .copy(lastVerifiedTimeMillis = null)
                .grantsAdFree()
        )
        assertFalse(
            entitlement(SubscriptionEntitlementState.ACTIVE, expiry)
                .copy(
                    lastVerifiedTimeMillis = System.currentTimeMillis() +
                        SubscriptionEntitlement.MAX_VERIFICATION_CLOCK_SKEW_MILLIS + 1L
                )
                .grantsAdFree()
        )
    }

    @Test
    fun `verified entitlement disables all ad paths and expiry restores the active banner`() {
        val source = MutableSubscriptionEntitlementSource()
        val rewarded = RecordingRewardedGateway()
        val banners = RecordingBannerGateway()
        val manager = CappedAdManager(
            rewarded,
            AdConfiguration.development(useDummyAds = false),
            bannerAds = banners,
            subscription = source
        ) { 100L }

        manager.setBannerPlacement(BannerPlacement.DAILY_CHALLENGES)
        source.update(
            entitlement(
                SubscriptionEntitlementState.ACTIVE,
                System.currentTimeMillis() + 60_000L
            )
        )

        assertFalse(rewarded.adsAllowed.last())
        assertEquals(null, banners.placements.last())
        assertEquals(
            RewardedAdAvailability.DISABLED,
            manager.availability(AdPlacement.FREE_HINT)
        )
        var result: RewardedAdResult? = null
        manager.showRewarded(AdPlacement.FREE_HINT) { result = it }
        assertEquals(RewardedAdResult.UNAVAILABLE, result)
        assertEquals(0, rewarded.presentations)

        source.update(
            entitlement(
                SubscriptionEntitlementState.EXPIRED,
                System.currentTimeMillis() - 1L
            )
        )

        assertTrue(rewarded.adsAllowed.last())
        assertEquals(BannerPlacement.DAILY_CHALLENGES, banners.placements.last())
        assertEquals(
            RewardedAdAvailability.READY,
            manager.availability(AdPlacement.FREE_HINT)
        )
        manager.close()
    }

    @Test
    fun `verified premium entitlement suppresses interstitial presentation`() {
        val source = MutableSubscriptionEntitlementSource()
        val interstitials = RecordingInterstitialGateway()
        val manager = CappedAdManager(
            RecordingRewardedGateway(),
            AdConfiguration.development(useDummyAds = false),
            subscription = source,
            interstitialAds = interstitials
        )
        repeat(10) { manager.recordSuccessfulLevelCompletion("completion-${it + 1}") }
        source.update(
            entitlement(
                SubscriptionEntitlementState.ACTIVE,
                System.currentTimeMillis() + 60_000L
            )
        )

        assertEquals(
            InterstitialAdAvailability.DISABLED,
            manager.interstitialAvailability("completion-10")
        )
        assertFalse(
            manager.showInterstitialBeforeNextLevel("completion-10") {}
        )
        assertEquals(0, interstitials.presentations)
        assertFalse(interstitials.adsAllowed)
        manager.close()
    }

    private fun entitlement(
        state: SubscriptionEntitlementState,
        expiryTimeMillis: Long
    ) = SubscriptionEntitlement(
        state = state,
        productId = SubscriptionEntitlement.PRODUCT_ID,
        basePlanId = SubscriptionEntitlement.MONTHLY_BASE_PLAN_ID,
        expiryTimeMillis = expiryTimeMillis,
        lastVerifiedTimeMillis = System.currentTimeMillis()
    )

    private class RecordingRewardedGateway : DailyRewardAdsGateway {
        val adsAllowed = mutableListOf<Boolean>()
        var presentations = 0

        override fun availability(): RewardedAdAvailability = RewardedAdAvailability.READY

        override fun showDailyReward(onResult: (RewardedAdResult) -> Unit) {
            presentations++
            onResult(RewardedAdResult.REWARDED)
        }

        override fun showGameplayReward(onResult: (RewardedAdResult) -> Unit) =
            showDailyReward(onResult)

        override fun setAdsAllowed(allowed: Boolean) {
            adsAllowed += allowed
        }

        override fun privacyOptionsRequired(): Boolean = false

        override fun showPrivacyOptions(onDismissed: (Boolean) -> Unit) =
            onDismissed(false)
    }

    private class RecordingBannerGateway : BannerAdsGateway {
        val placements = mutableListOf<BannerPlacement?>()

        override fun setActivePlacement(placement: BannerPlacement?) {
            placements += placement
        }
    }

    private class RecordingInterstitialGateway : InterstitialAdsGateway {
        var presentations = 0
        var adsAllowed = true

        override fun interstitialAvailability(): InterstitialAdAvailability =
            InterstitialAdAvailability.READY

        override fun showInterstitial(
            onImpression: () -> Unit,
            onFinished: (InterstitialAdResult) -> Unit
        ) {
            presentations++
            onFinished(InterstitialAdResult.DISMISSED)
        }

        override fun setInterstitialAdsAllowed(allowed: Boolean) {
            adsAllowed = allowed
        }
    }
}
