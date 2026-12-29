package com.traffic.escape.compat.notifications

import com.traffic.escape.compat.notifications.LocalNotificationProgress
import com.traffic.escape.compat.notifications.LocalNotificationSettings
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

internal enum class AppNotificationCategory {
    DAILY_CHALLENGE,
    GAMEPLAY,
    STREAK,
    ACHIEVEMENT,
    CHALLENGE_COMPLETED,
    CAMPAIGN_MILESTONE
}

internal data class AppNotification(
    val id: Int,
    val category: AppNotificationCategory,
    val title: String,
    val message: String,
    val eventKey: String
)

internal val REMINDER_NOTIFICATION_IDS = mapOf(
    AppNotificationCategory.DAILY_CHALLENGE to 4101,
    AppNotificationCategory.GAMEPLAY to 4102
)
internal interface NotificationPlatform {
    fun canPostNotifications(): Boolean
    fun isAppInForeground(): Boolean = false
    fun requestNotificationPermission()
    fun scheduleDailyReminder(triggerAtMillis: Long)
    fun cancelDailyReminder()
    fun show(notification: AppNotification)
    fun cancel(notificationId: Int)
}

internal interface NotificationStateStore {
    fun loadSettings(): LocalNotificationSettings
    fun saveSettings(settings: LocalNotificationSettings)
    fun hasRequestedNotificationPermission(): Boolean
    fun markNotificationPermissionRequested()
    fun loadProgress(): LocalNotificationProgress?
    fun saveProgress(progress: LocalNotificationProgress)
    fun notificationId(eventKey: String, category: AppNotificationCategory): Int
    fun wasEventDelivered(eventKey: String): Boolean
    fun markEventDelivered(eventKey: String)
    fun eventNotificationIds(category: AppNotificationCategory): List<Int>
    fun claimReminderNotification(eventKey: String, localDate: String): Boolean
}

internal class LocalNotificationCoordinator(
    private val store: NotificationStateStore,
    private val platform: NotificationPlatform,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val timeZone: () -> TimeZone = { TimeZone.getDefault() }
) : com.traffic.escape.compat.notifications.LocalNotificationGateway {
    override val settings: LocalNotificationSettings
        get() = store.loadSettings()

    override fun updateSettings(settings: LocalNotificationSettings) {
        val previous = this.settings
        if (previous == settings) return
        store.saveSettings(settings)
        if (previous.enabled && !settings.enabled) cancelAllNotifications()
        if (!previous.enabled && settings.enabled && !platform.canPostNotifications()) {
            store.markNotificationPermissionRequested()
            platform.requestNotificationPermission()
        }
        refreshSchedule()
    }

    override fun updateProgress(progress: LocalNotificationProgress) {
        val previous = store.loadProgress()
        store.saveProgress(
            progress.copy(
                lastGameplayAtMillis = progress.lastGameplayAtMillis ?: previous?.lastGameplayAtMillis
            )
        )
        refreshSchedule()
    }

    override fun notifyDailyChallengeCompleted(eventId: String, description: String) = Unit

    override fun notifyAchievementUnlocked(eventId: String, title: String, rewardCoins: Int) {
        require(rewardCoins >= 0)
    }

    override fun notifyStreakMilestoneReached(eventId: String, streakDays: Int, rewardCoins: Int) {
        require(streakDays > 0)
        require(rewardCoins > 0)
    }

    override fun notifyCampaignMilestoneReached(eventId: String, completedLevels: Int) {
        require(completedLevels > 0)
    }

    fun onHostResume() {
        refreshSchedule()
        if (settings.enabled &&
            !platform.canPostNotifications() &&
            !store.hasRequestedNotificationPermission()
        ) {
            store.markNotificationPermissionRequested()
            platform.requestNotificationPermission()
        }
    }

    fun onHostPause() {
        store.loadProgress()?.let { progress ->
            store.saveProgress(progress.copy(isActivelyPlaying = false))
        }
    }

    fun onGameplayActivityChanged(isActive: Boolean) {
        store.loadProgress()?.let { progress ->
            store.saveProgress(
                progress.copy(
                    isActivelyPlaying = isActive,
                    lastGameplayAtMillis = if (isActive) nowEpochMillis() else progress.lastGameplayAtMillis
                )
            )
        }
    }

    fun refreshSchedule() {
        val current = settings
        if (!current.enabled || !platform.canPostNotifications()) {
            platform.cancelDailyReminder()
            return
        }
        platform.scheduleDailyReminder(
            NotificationPolicy.nextReminderTime(nowEpochMillis(), timeZone())
        )
    }

    fun deliverDailyReminders() {
        val current = settings
        if (current.enabled &&
            platform.canPostNotifications() &&
            !platform.isAppInForeground()
        ) {
            val now = nowEpochMillis()
            val zone = timeZone()
            val progress = store.loadProgress()
            val today = NotificationPolicy.localDate(now, zone)
            val slot = NotificationPolicy.dueReminderSlot(now, zone)
            if (slot != null &&
                progress?.takeIf { it.localDate == today }?.isActivelyPlaying != true &&
                (slot != ReminderSlot.EVENING ||
                    !NotificationPolicy.playedAfterFirstReminder(progress, today, zone))
            ) {
                val reminder = NotificationPolicy.reminder(slot, today)
                if (store.claimReminderNotification(reminder.eventKey, today)) {
                    platform.show(reminder)
                }
            }
        }
        refreshSchedule()
    }

    private fun cancelAllNotifications() {
        REMINDER_NOTIFICATION_IDS.values.forEach(platform::cancel)
        AppNotificationCategory.values().forEach { category ->
            store.eventNotificationIds(category).forEach(platform::cancel)
        }
    }
}

internal enum class ReminderSlot(val hour: Int, val minute: Int, val id: Int) {
    FIRST(12, 0, 4101),
    EVENING(19, 0, 4102)
}

internal object NotificationPolicy {
    const val DAILY_NOTIFICATION_LIMIT = 2
    const val DELIVERY_GRACE_MILLIS = 15 * 60 * 1000L

    fun nextReminderTime(nowEpochMillis: Long, timeZone: TimeZone): Long {
        val today = GregorianCalendar(timeZone).apply { timeInMillis = nowEpochMillis }
        val opportunities = reminderOpportunities(today)
        opportunities.firstOrNull { (_, scheduledAt) -> scheduledAt > nowEpochMillis }
            ?.second
            ?.let { return it }
        val tomorrow = (today.clone() as GregorianCalendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return reminderOpportunities(tomorrow).first().second
    }

    fun dueReminderSlot(nowEpochMillis: Long, timeZone: TimeZone): ReminderSlot? {
        val today = GregorianCalendar(timeZone).apply { timeInMillis = nowEpochMillis }
        val candidates = reminderOpportunities(today)
        return candidates.lastOrNull { (_, scheduledAt) ->
            nowEpochMillis >= scheduledAt &&
                nowEpochMillis < scheduledAt + DELIVERY_GRACE_MILLIS
        }?.first
    }

    fun playedAfterFirstReminder(
        progress: LocalNotificationProgress?,
        localDate: String,
        timeZone: TimeZone
    ): Boolean {
        val playedAt = progress?.lastGameplayAtMillis ?: return false
        if (localDate(playedAt, timeZone) != localDate) return false
        val playedCalendar = GregorianCalendar(timeZone).apply { timeInMillis = playedAt }
        return playedCalendar.get(Calendar.HOUR_OF_DAY) >= ReminderSlot.FIRST.hour
    }

    private fun reminderOpportunities(calendar: Calendar): List<Pair<ReminderSlot, Long>> =
        ReminderSlot.values().map { slot ->
            slot to reminderTime(calendar, slot.hour, slot.minute)
        }
            .sortedBy { it.second }

    fun reminder(slot: ReminderSlot, localDate: String): AppNotification =
        when (slot) {
            ReminderSlot.FIRST -> AppNotification(
                slot.id,
                AppNotificationCategory.DAILY_CHALLENGE,
                "Car Parking Puzzle",
                "Your parking challenge is waiting! Come back and clear the traffic.",
                "reminder-$localDate-first"
            )
            ReminderSlot.EVENING -> AppNotification(
                slot.id,
                AppNotificationCategory.GAMEPLAY,
                "Car Parking Puzzle",
                "Ready for another parking challenge? Your next level is waiting!",
                "reminder-$localDate-evening"
            )
        }

    fun localDate(nowEpochMillis: Long, timeZone: TimeZone): String =
        GregorianCalendar(timeZone).apply { timeInMillis = nowEpochMillis }.let { calendar ->
            String.format(
                Locale.ROOT,
                "%04d-%02d-%02d",
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH)
            )
        }

    private fun reminderTime(calendar: Calendar, hour: Int, minute: Int): Long =
        (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

}
