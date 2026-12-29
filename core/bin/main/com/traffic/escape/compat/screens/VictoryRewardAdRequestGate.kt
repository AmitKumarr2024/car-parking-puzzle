package com.traffic.escape.compat.screens

import com.traffic.escape.compat.ads.AdPlacement
import com.traffic.escape.compat.ads.RewardedAdResult
import java.util.concurrent.atomic.AtomicBoolean

internal class VictoryRewardAdRequestGate(
    private val showRewarded: (
        AdPlacement,
        (RewardedAdResult) -> Unit
    ) -> Unit,
    private val postToRenderThread: (() -> Unit) -> Unit,
    private val onResult: (Int, RewardedAdResult) -> Unit
) {
    private var activeMultiplier: Int? = null
    private var rewardClaimed = false

    val isInFlight: Boolean
        get() = synchronized(this) { activeMultiplier != null }

    val isClaimed: Boolean
        get() = synchronized(this) { rewardClaimed }

    fun request(multiplier: Int): Boolean {
        require(multiplier == 1 || multiplier == 3)
        val accepted = synchronized(this) {
            if (activeMultiplier != null || rewardClaimed) {
                false
            } else {
                activeMultiplier = multiplier
                true
            }
        }
        if (!accepted) return false

        val callbackDelivered = AtomicBoolean(false)
        showRewarded(AdPlacement.VICTORY_COIN_MULTIPLIER) { result ->
            if (!callbackDelivered.compareAndSet(false, true)) return@showRewarded
            postToRenderThread { complete(multiplier, result) }
        }
        return true
    }

    private fun complete(multiplier: Int, result: RewardedAdResult) {
        val accepted = synchronized(this) {
            if (activeMultiplier != multiplier) {
                false
            } else {
                activeMultiplier = null
                if (result == RewardedAdResult.REWARDED) rewardClaimed = true
                true
            }
        }
        if (accepted) onResult(multiplier, result)
    }
}

internal fun canNavigateFromVictory(
    rewardClaimed: Boolean,
    collectionAnimationComplete: Boolean
): Boolean = rewardClaimed && collectionAnimationComplete
