package com.traffic.escape.compat

import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.CoinWalletSnapshot
import com.traffic.escape.compat.data.CoinWalletStore
import com.traffic.escape.compat.data.VictoryRewardProgress
import com.traffic.escape.compat.data.VictoryRewardProgressRepository
import com.traffic.escape.compat.data.VictoryRewardProgressStage
import com.traffic.escape.compat.data.VictoryRewardProgressStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VictoryRewardProgressTest {
    @Test
    fun `rewarded payout stays pending until collection and survives repository recreation`() {
        val progressStore = MemoryProgressStore()
        val walletStore = MemoryWalletStore()
        val wallet = CoinWalletRepository(walletStore)
        val progress = VictoryRewardProgressRepository(progressStore)

        assertTrue(progress.markAdRewardPending("run-1"))
        assertEquals(VictoryRewardProgressStage.AD_REWARD_PENDING, progress.stage("run-1"))
        assertEquals(0, wallet.balance)

        val restoredProgress = VictoryRewardProgressRepository(progressStore)
        assertEquals(VictoryRewardProgressStage.AD_REWARD_PENDING, restoredProgress.stage("run-1"))
        assertTrue(restoredProgress.beginAdCollection("run-1"))
        val payout = wallet.awardLevelCompletion("level-1", "run-1", 2, 3, rewardMultiplier = 3)
        assertEquals(110, payout.totalCoins)
        assertEquals(330, wallet.balance)
        assertTrue(restoredProgress.markAdCollected("run-1"))

        val duplicatePayout = wallet.awardLevelCompletion(
            "level-1", "run-1", 2, 3, rewardMultiplier = 3
        )
        assertTrue(duplicatePayout.duplicate)
        assertEquals(330, wallet.balance)
        assertEquals(
            VictoryRewardProgressStage.AD_COLLECTED,
            VictoryRewardProgressRepository(progressStore).stage("run-1")
        )
    }

    @Test
    fun `normal and rewarded ad choices are mutually exclusive`() {
        val progress = VictoryRewardProgressRepository(MemoryProgressStore())

        assertTrue(progress.markNormalCollected("normal-run"))
        assertFalse(progress.markAdRewardPending("normal-run"))
        assertEquals(
            VictoryRewardProgressStage.NORMAL_COLLECTED,
            progress.stage("normal-run")
        )

        assertTrue(progress.markAdRewardPending("ad-run"))
        assertFalse(progress.markNormalCollected("ad-run"))
        assertEquals(
            VictoryRewardProgressStage.AD_REWARD_PENDING,
            progress.stage("ad-run")
        )
    }

    @Test
    fun `direct normal reward can only be collected once`() {
        val progressStore = MemoryProgressStore()
        val walletStore = MemoryWalletStore()
        val progress = VictoryRewardProgressRepository(progressStore)
        val wallet = CoinWalletRepository(walletStore)

        val payout = wallet.awardLevelCompletion(
            "level-1",
            "normal-run",
            2,
            3,
            rewardMultiplier = 1
        )
        assertEquals(110, payout.totalCoins)
        assertEquals(110, wallet.balance)
        assertTrue(progress.markNormalCollected("normal-run"))

        val duplicatePayout = wallet.awardLevelCompletion(
            "level-1",
            "normal-run",
            2,
            3,
            rewardMultiplier = 1
        )
        assertTrue(duplicatePayout.duplicate)
        assertEquals(110, wallet.balance)
        assertFalse(progress.markAdRewardPending("normal-run"))
        assertEquals(
            VictoryRewardProgressStage.NORMAL_COLLECTED,
            VictoryRewardProgressRepository(progressStore).stage("normal-run")
        )
    }

    private class MemoryProgressStore : VictoryRewardProgressStore {
        private var progress = VictoryRewardProgress()
        override fun load(): VictoryRewardProgress = progress
        override fun save(progress: VictoryRewardProgress) {
            this.progress = progress
        }
    }

    private class MemoryWalletStore : CoinWalletStore {
        private var snapshot = CoinWalletSnapshot(0, emptySet(), emptyList(), emptyList())
        override fun load(): CoinWalletSnapshot = snapshot
        override fun save(snapshot: CoinWalletSnapshot) {
            this.snapshot = snapshot
        }
    }
}
