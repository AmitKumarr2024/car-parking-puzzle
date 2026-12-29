package com.traffic.escape.compat

import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.screens.VictoryRewardAdRequestGate
import com.traffic.escape.compat.screens.canNavigateFromVictory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VictoryRewardAdRequestGateTest {
    @Test
    fun `both reward choices request the same rewarded placement and claim once`() {
        listOf(1, 3).forEach { multiplier ->
            val requests = mutableListOf<AdPlacement>()
            val callbacks = mutableListOf<(RewardedAdResult) -> Unit>()
            val results = mutableListOf<Pair<Int, RewardedAdResult>>()
            val gate = VictoryRewardAdRequestGate(
                showRewarded = { placement, callback ->
                    requests += placement
                    callbacks += callback
                },
                postToRenderThread = { it() },
                onResult = { selectedMultiplier, result ->
                    results += selectedMultiplier to result
                }
            )

            assertTrue(gate.request(multiplier))
            assertEquals(listOf(AdPlacement.VICTORY_COIN_MULTIPLIER), requests)
            assertTrue(gate.isInFlight)
            callbacks.single()(RewardedAdResult.REWARDED)

            assertEquals(listOf(multiplier to RewardedAdResult.REWARDED), results)
            assertTrue(gate.isClaimed)
            assertFalse(gate.isInFlight)
            assertFalse(gate.request(if (multiplier == 1) 3 else 1))
            assertEquals(1, requests.size)
        }
    }

    @Test
    fun `unavailable failed and dismissed ads do not claim and permit retries`() {
        val callbacks = mutableListOf<(RewardedAdResult) -> Unit>()
        val results = mutableListOf<Pair<Int, RewardedAdResult>>()
        val gate = VictoryRewardAdRequestGate(
            showRewarded = { _, callback -> callbacks += callback },
            postToRenderThread = { it() },
            onResult = { multiplier, result -> results += multiplier to result }
        )
        val outcomes = listOf(
            RewardedAdResult.UNAVAILABLE,
            RewardedAdResult.FAILED,
            RewardedAdResult.CLOSED_WITHOUT_REWARD
        )

        outcomes.forEachIndexed { index, result ->
            assertTrue(gate.request(if (index % 2 == 0) 1 else 3))
            callbacks[index](result)
            assertFalse(gate.isClaimed)
            assertFalse(gate.isInFlight)
        }

        assertEquals(
            outcomes.mapIndexed { index, result ->
                (if (index % 2 == 0) 1 else 3) to result
            },
            results
        )
    }

    @Test
    fun `duplicate callbacks are ignored and handling is posted to render thread`() {
        val callbacks = mutableListOf<(RewardedAdResult) -> Unit>()
        val renderQueue = mutableListOf<() -> Unit>()
        val results = mutableListOf<Pair<Int, RewardedAdResult>>()
        val gate = VictoryRewardAdRequestGate(
            showRewarded = { _, callback -> callbacks += callback },
            postToRenderThread = { renderQueue += it },
            onResult = { multiplier, result -> results += multiplier to result }
        )

        assertTrue(gate.request(3))
        assertFalse(gate.request(1))
        callbacks.single()(RewardedAdResult.REWARDED)
        callbacks.single()(RewardedAdResult.FAILED)
        assertTrue(results.isEmpty())
        assertTrue(gate.isInFlight)

        renderQueue.single().invoke()
        assertEquals(listOf(3 to RewardedAdResult.REWARDED), results)
        assertTrue(gate.isClaimed)
    }

    @Test
    fun `victory navigation stays locked until the confirmed reward animation completes`() {
        assertFalse(canNavigateFromVictory(rewardClaimed = false, collectionAnimationComplete = false))
        assertFalse(canNavigateFromVictory(rewardClaimed = false, collectionAnimationComplete = true))
        assertFalse(canNavigateFromVictory(rewardClaimed = true, collectionAnimationComplete = false))
        assertTrue(canNavigateFromVictory(rewardClaimed = true, collectionAnimationComplete = true))
    }
}
