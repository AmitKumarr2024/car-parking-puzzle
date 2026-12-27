package com.traffic.escape.compat

import com.traffic.escape.compat.ads.InMemoryInterstitialAdStateStore
import com.traffic.escape.compat.ads.InterstitialAdAvailability
import com.traffic.escape.compat.ads.InterstitialFrequencyConfiguration
import com.traffic.escape.compat.ads.InterstitialFrequencyPolicy
import com.traffic.escape.compat.ads.shouldShowInterstitialAdLabel
import com.traffic.escape.compat.ui.UiBounds
import com.traffic.escape.compat.ui.victoryInterstitialAdLabelBounds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InterstitialAdPolicyTest {
    @Test
    fun `first impression follows five introductory and five eligible completions`() {
        val policy = newPolicy()

        repeat(9) { index ->
            val completionId = "completion-${index + 1}"
            policy.recordLevelCompletion(completionId)
            assertFalse(policy.isEligible(completionId))
        }
        policy.recordLevelCompletion("completion-10")

        assertTrue(policy.isEligible("completion-10"))
        policy.consumeOpportunity("completion-10")
        assertFalse(policy.isEligible("completion-10"))
    }

    @Test
    fun `minimum interval and rewarded cooldown gate the next opportunity`() {
        var now = 1_000_000L
        val policy = newPolicy(clock = { now })
        completeThrough(policy, 10)
        assertTrue(policy.isEligible("completion-10"))
        policy.consumeOpportunity("completion-10")
        policy.recordInterstitialImpression()

        completeThrough(policy, 15)
        now += 179_999L
        assertFalse(policy.isEligible("completion-15"))
        now += 1L
        policy.recordRewardedPresentation()
        assertFalse(policy.isEligible("completion-15"))
        now += 119_999L
        assertFalse(policy.isEligible("completion-15"))
        now += 1L

        assertTrue(policy.isEligible("completion-15"))
    }

    @Test
    fun `daily cap survives restart and resets on the next UTC day`() {
        var now = 10_000L
        val store = InMemoryInterstitialAdStateStore()
        var policy = newPolicy(store, { now })
        listOf(10, 15, 20).forEach { count ->
            completeThrough(policy, count)
            val completionId = "completion-$count"
            assertTrue(policy.isEligible(completionId))
            policy.consumeOpportunity(completionId)
            policy.recordInterstitialImpression()
            now += 180_000L
            policy = newPolicy(store, { now })
        }

        completeThrough(policy, 25)
        assertFalse(policy.isEligible("completion-25"))
        assertEquals(3, policy.snapshot().impressionsToday)

        now = 86_400_000L + 1L
        assertTrue(policy.isEligible("completion-25"))
        assertEquals(0, policy.snapshot().impressionsToday)
    }

    @Test
    fun `duplicate completions and opportunities remain deduplicated after recreation`() {
        val store = InMemoryInterstitialAdStateStore()
        val policy = newPolicy(store)
        completeThrough(policy, 10)
        policy.recordLevelCompletion("completion-10")
        assertEquals(10, policy.snapshot().completedLevels)
        assertTrue(policy.isEligible("completion-10"))

        policy.consumeOpportunity("completion-10")
        val restored = newPolicy(store)
        assertFalse(restored.isEligible("completion-10"))
        assertEquals(10, restored.snapshot().completedLevels)
    }

    @Test
    fun `ad label is restricted to a ready ad and settled eligible victory`() {
        assertTrue(
            shouldShowInterstitialAdLabel(
                nextAvailable = true,
                rewardCollectionComplete = true,
                victorySettled = true,
                availability = InterstitialAdAvailability.READY
            )
        )
        listOf(
            Triple(false, true, true),
            Triple(true, false, true),
            Triple(true, true, false)
        ).forEach { (next, collected, settled) ->
            assertFalse(
                shouldShowInterstitialAdLabel(
                    next,
                    collected,
                    settled,
                    InterstitialAdAvailability.READY
                )
            )
        }
        listOf(
            InterstitialAdAvailability.LOADING,
            InterstitialAdAvailability.UNAVAILABLE,
            InterstitialAdAvailability.DISABLED
        ).forEach { availability ->
            assertFalse(
                shouldShowInterstitialAdLabel(true, true, true, availability)
            )
        }
    }

    @Test
    fun `ad label bounds stay outside the next button hitbox`() {
        val nextButton = UiBounds(20f, 30f, 80f, 40f)
        val label = victoryInterstitialAdLabelBounds(nextButton)

        assertTrue(label.bottom >= nextButton.top)
        assertTrue(label.left >= nextButton.left)
        assertTrue(label.right <= nextButton.right)
        assertTrue(label.width < nextButton.width)
    }

    private fun newPolicy(
        store: InMemoryInterstitialAdStateStore = InMemoryInterstitialAdStateStore(),
        clock: () -> Long = { 1_000_000L }
    ) = InterstitialFrequencyPolicy(
        InterstitialFrequencyConfiguration(),
        store,
        clock
    )

    private fun completeThrough(policy: InterstitialFrequencyPolicy, count: Int) {
        val alreadyCompleted = policy.snapshot().completedLevels
        for (number in alreadyCompleted + 1..count) {
            policy.recordLevelCompletion("completion-$number")
        }
    }
}
