package com.traffic.escape.compat.notifications

import com.traffic.escape.compat.data.DailyChallengeDay
import com.traffic.escape.compat.data.DailyChallengeType

data class LocalNotificationSettings(
    val enabled: Boolean = false
)

data class LocalNotificationProgress(
    val localDate: String,
    val incompleteChallengeCount: Int,
    val gameplayCompleted: Boolean,
    val streakCount: Int,
    val streakClaimedToday: Boolean,
    val isActivelyPlaying: Boolean = false,
    val lastGameplayAtMillis: Long? = null
) {
    init {
        require(incompleteChallengeCount >= 0)
        require(streakCount >= 0)
        require(lastGameplayAtMillis == null || lastGameplayAtMillis >= 0L)
    }
}

fun DailyChallengeDay.toLocalNotificationProgress(): LocalNotificationProgress =
    LocalNotificationProgress(
        localDate = localDate,
        incompleteChallengeCount = challenges.count { !it.complete },
        gameplayCompleted = challenges.any {
            it.definition.type == DailyChallengeType.LEVELS_COMPLETED && it.progress > 0
        },
        streakCount = streakCount,
        streakClaimedToday = streakClaimedToday
    )

interface LocalNotificationGateway {
    val settings: LocalNotificationSettings

    fun updateSettings(settings: LocalNotificationSettings)
    fun updateProgress(progress: LocalNotificationProgress)
    fun notifyDailyChallengeCompleted(eventId: String, description: String)
    fun notifyAchievementUnlocked(eventId: String, title: String, rewardCoins: Int)
    fun notifyStreakMilestoneReached(eventId: String, streakDays: Int, rewardCoins: Int)
    fun notifyCampaignMilestoneReached(eventId: String, completedLevels: Int)
}

object NoOpLocalNotificationGateway : LocalNotificationGateway {
    override val settings: LocalNotificationSettings = LocalNotificationSettings()

    override fun updateSettings(settings: LocalNotificationSettings) = Unit
    override fun updateProgress(progress: LocalNotificationProgress) = Unit
    override fun notifyDailyChallengeCompleted(eventId: String, description: String) = Unit
    override fun notifyAchievementUnlocked(eventId: String, title: String, rewardCoins: Int) = Unit
    override fun notifyStreakMilestoneReached(eventId: String, streakDays: Int, rewardCoins: Int) = Unit
    override fun notifyCampaignMilestoneReached(eventId: String, completedLevels: Int) = Unit
}
