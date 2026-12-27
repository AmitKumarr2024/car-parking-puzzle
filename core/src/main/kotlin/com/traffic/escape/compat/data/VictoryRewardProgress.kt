package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

enum class VictoryRewardProgressStage {
    AVAILABLE,
    NORMAL_AD_REWARD_PENDING,
    NORMAL_AD_COLLECTION_IN_PROGRESS,
    AD_REWARD_PENDING,
    AD_COLLECTION_IN_PROGRESS,
    NORMAL_COLLECTED,
    AD_COLLECTED
}

data class VictoryRewardProgress(
    val completionId: String? = null,
    val stage: VictoryRewardProgressStage = VictoryRewardProgressStage.AVAILABLE
)

interface VictoryRewardProgressStore {
    fun load(): VictoryRewardProgress
    fun save(progress: VictoryRewardProgress)
}

class PreferencesVictoryRewardProgressStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PROGRESS_PREFERENCES_NAME)
) : VictoryRewardProgressStore {
    override fun load(): VictoryRewardProgress {
        val values = preferences.get()
        val completionId = (values[COMPLETION_ID_KEY] as? String)
            ?.takeIf(String::isWalletIdentifier)
            ?: return VictoryRewardProgress()
        val stage = VictoryRewardProgressStage.values().firstOrNull {
            it.name == values[STAGE_KEY]
        } ?: return VictoryRewardProgress()
        return VictoryRewardProgress(completionId, stage)
    }

    override fun save(progress: VictoryRewardProgress) {
        val completionId = requireNotNull(progress.completionId)
        require(completionId.isWalletIdentifier())
        preferences.putString(COMPLETION_ID_KEY, completionId)
        preferences.putString(STAGE_KEY, progress.stage.name)
        preferences.flush()
    }

    private companion object {
        const val COMPLETION_ID_KEY = "victory-reward-completion-id"
        const val STAGE_KEY = "victory-reward-stage"
    }
}

class VictoryRewardProgressRepository(
    private val store: VictoryRewardProgressStore
) {
    @Synchronized
    fun stage(completionId: String): VictoryRewardProgressStage {
        require(completionId.isWalletIdentifier())
        return store.load()
            .takeIf { it.completionId == completionId }
            ?.stage
            ?: VictoryRewardProgressStage.AVAILABLE
    }

    @Synchronized
    fun markAdRewardPending(completionId: String): Boolean =
        transition(
            completionId,
            setOf(VictoryRewardProgressStage.AVAILABLE),
            VictoryRewardProgressStage.AD_REWARD_PENDING
        )

    @Synchronized
    fun markNormalAdRewardPending(completionId: String): Boolean =
        transition(
            completionId,
            setOf(VictoryRewardProgressStage.AVAILABLE),
            VictoryRewardProgressStage.NORMAL_AD_REWARD_PENDING
        )

    @Synchronized
    fun beginAdCollection(completionId: String): Boolean =
        transition(
            completionId,
            setOf(VictoryRewardProgressStage.AD_REWARD_PENDING),
            VictoryRewardProgressStage.AD_COLLECTION_IN_PROGRESS,
            allowCurrent = true
        )

    @Synchronized
    fun beginNormalAdCollection(completionId: String): Boolean =
        transition(
            completionId,
            setOf(VictoryRewardProgressStage.NORMAL_AD_REWARD_PENDING),
            VictoryRewardProgressStage.NORMAL_AD_COLLECTION_IN_PROGRESS,
            allowCurrent = true
        )

    @Synchronized
    fun markNormalCollected(completionId: String): Boolean =
        transition(
            completionId,
            setOf(VictoryRewardProgressStage.AVAILABLE),
            VictoryRewardProgressStage.NORMAL_COLLECTED,
            allowCurrent = true
        )

    @Synchronized
    fun markAdCollected(completionId: String): Boolean =
        transition(
            completionId,
            setOf(
                VictoryRewardProgressStage.AD_REWARD_PENDING,
                VictoryRewardProgressStage.AD_COLLECTION_IN_PROGRESS
            ),
            VictoryRewardProgressStage.AD_COLLECTED,
            allowCurrent = true
        )

    @Synchronized
    fun markNormalAdCollected(completionId: String): Boolean =
        transition(
            completionId,
            setOf(
                VictoryRewardProgressStage.NORMAL_AD_REWARD_PENDING,
                VictoryRewardProgressStage.NORMAL_AD_COLLECTION_IN_PROGRESS
            ),
            VictoryRewardProgressStage.NORMAL_COLLECTED,
            allowCurrent = true
        )

    private fun transition(
        completionId: String,
        allowedFrom: Set<VictoryRewardProgressStage>,
        destination: VictoryRewardProgressStage,
        allowCurrent: Boolean = false
    ): Boolean {
        require(completionId.isWalletIdentifier())
        val current = stage(completionId)
        if (allowCurrent && current == destination) return true
        if (current !in allowedFrom) return false
        store.save(VictoryRewardProgress(completionId, destination))
        return true
    }
}
