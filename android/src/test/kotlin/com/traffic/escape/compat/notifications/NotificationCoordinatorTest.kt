package com.traffic.escape.compat.notifications

import com.traffic.escape.compat.AndroidLauncher
import com.traffic.escape.compat.R
import com.traffic.escape.compat.notifications.LocalNotificationProgress
import com.traffic.escape.compat.notifications.LocalNotificationSettings
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NotificationCoordinatorTest {
    @Test
    fun `new installs schedule the noon and seven pm opportunities`() {
        val store = MemoryNotificationStateStore()
        var now = date("2025-06-01", 10)
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { now }

        manager.onHostResume()
        assertEquals(LocalNotificationSettings(enabled = true), manager.settings)
        assertEquals(date("2025-06-01", 12), platform.scheduledAt)
        assertTrue(platform.notifications.isEmpty())

        now = date("2025-06-01", 12)
        manager.deliverDailyReminders()
        assertEquals(date("2025-06-01", 19), platform.scheduledAt)

        now = date("2025-06-01", 19)
        manager.deliverDailyReminders()
        assertEquals(date("2025-06-02", 12), platform.scheduledAt)
    }

    @Test
    fun `settings upgrade preserves existing preferences`() {
        val preferences = mutableMapOf<String, Any>(
            NotificationPreferenceKeys.ENABLED to false,
            NotificationPreferenceKeys.DAILY_CHALLENGES to false,
            NotificationPreferenceKeys.GAMEPLAY to true,
            NotificationPreferenceKeys.STREAK to false,
            NotificationPreferenceKeys.ACHIEVEMENTS to false,
            NotificationPreferenceKeys.REMINDER_HOUR to 8,
            NotificationPreferenceKeys.REMINDER_MINUTE to 45
        )
        val original = preferences.toMap()
        val settings = loadSettings(preferences)

        assertEquals(LocalNotificationSettings(enabled = false), settings)
        assertEquals(original, preferences)
    }

    @Test
    fun `first install persists only the master toggle and defaults it to on`() {
        val preferences = mutableMapOf<String, Any>()

        val settings = loadSettings(preferences)

        assertEquals(LocalNotificationSettings(enabled = true), settings)
        assertEquals(mapOf<String, Any>(NotificationPreferenceKeys.ENABLED to true), preferences)
    }

    @Test
    fun `global daily cap is shared by both reminder categories`() {
        val store = MemoryNotificationStateStore()
        var now = date("2025-06-01", 12)
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { now }

        manager.deliverDailyReminders()
        assertEquals(AppNotificationCategory.DAILY_CHALLENGE, platform.notifications.single().category)

        now = date("2025-06-01", 19)
        manager.deliverDailyReminders()
        assertEquals(AppNotificationCategory.GAMEPLAY, platform.notifications[1].category)

        now = date("2025-06-01", 19, 30)
        manager.deliverDailyReminders()
        assertEquals(2, platform.notifications.size)
        assertEquals(2, store.dailyCount)
        assertFalse(store.claimReminderNotification("achievement-reminder-2025-06-01", "2025-06-01"))
    }

    @Test
    fun `duplicate alarm delivery and coordinator restart do not spend another daily slot`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val now = date("2025-06-01", 12)

        coordinator(store, platform) { now }.deliverDailyReminders()
        coordinator(store, platform) { now }.deliverDailyReminders()

        assertEquals(1, platform.notifications.size)
        assertEquals(1, store.dailyCount)
    }

    @Test
    fun `dismissed reminder leaves preferences counters and future schedule unchanged`() {
        val store = MemoryNotificationStateStore()
        var now = date("2025-06-01", 12)
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { now }

        manager.deliverDailyReminders()
        val eveningReminder = platform.scheduledAt
        assertEquals(date("2025-06-01", 19), eveningReminder)
        assertEquals(1, store.dailyCount)

        platform.dismiss(4101)
        manager.deliverDailyReminders()

        assertTrue(platform.notifications.isEmpty())
        assertTrue(manager.settings.enabled)
        assertEquals(1, store.dailyCount)
        assertEquals(eveningReminder, platform.scheduledAt)

        now = date("2025-06-01", 19)
        manager.deliverDailyReminders()
        assertEquals(2, store.dailyCount)
        assertEquals(AppNotificationCategory.GAMEPLAY, platform.notifications.single().category)
    }

    @Test
    fun `reminders are swipe dismissible and open the game when tapped`() {
        var ongoing: Boolean? = null
        var autoCancel: Boolean? = null

        applyDismissibleReminderBehavior(
            setOngoing = { ongoing = it },
            setAutoCancel = { autoCancel = it }
        )

        assertFalse(checkNotNull(ongoing))
        assertTrue(checkNotNull(autoCancel))
        assertEquals(AndroidLauncher::class.java, notificationTapActivity())
    }

    @Test
    fun `playing after the first reminder skips the evening reminder`() {
        val store = MemoryNotificationStateStore()
        var now = date("2025-06-01", 12)
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { now }

        manager.deliverDailyReminders()
        manager.updateProgress(
            progress("2025-06-01").copy(lastGameplayAtMillis = date("2025-06-01", 13))
        )
        now = date("2025-06-01", 19)
        manager.deliverDailyReminders()

        assertEquals(1, platform.notifications.size)
        assertEquals(1, store.dailyCount)
    }

    @Test
    fun `after noon gameplay suppression survives coordinator restart`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        coordinator(store, platform) { date("2025-06-01", 12) }
            .updateProgress(
                progress("2025-06-01").copy(lastGameplayAtMillis = date("2025-06-01", 13))
            )

        coordinator(store, platform) { date("2025-06-01", 19) }.deliverDailyReminders()

        assertTrue(platform.notifications.isEmpty())
        assertEquals(0, store.dailyCount)
    }

    @Test
    fun `active gameplay and foreground app suppress scheduled reminders`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 12) }

        manager.updateProgress(progress("2025-06-01").copy(isActivelyPlaying = true))
        manager.deliverDailyReminders()
        assertTrue(platform.notifications.isEmpty())

        manager.updateProgress(progress("2025-06-01").copy(isActivelyPlaying = false))
        platform.appInForeground = true
        manager.deliverDailyReminders()
        assertTrue(platform.notifications.isEmpty())

        platform.appInForeground = false
        manager.deliverDailyReminders()
        assertEquals(1, platform.notifications.size)
    }

    @Test
    fun `daily cap resets on a later local date but does not roll back with the clock`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        var now = date("2025-06-01", 12)
        val manager = coordinator(store, platform) { now }

        manager.deliverDailyReminders()
        now = date("2025-06-01", 19)
        manager.deliverDailyReminders()
        now = date("2025-06-02", 12)
        manager.deliverDailyReminders()
        assertEquals(3, platform.notifications.size)
        assertEquals(1, store.dailyCount)

        now = date("2025-06-01", 12)
        manager.deliverDailyReminders()
        assertEquals(3, platform.notifications.size)
        assertEquals(1, store.dailyCount)
    }

    @Test
    fun `reboot restoration and permission grant only reschedule future reminders`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform(permissionGranted = false)
        val now = date("2025-06-01", 12)
        val manager = coordinator(store, platform) { now }

        manager.onHostResume()
        assertTrue(platform.notifications.isEmpty())
        assertEquals(1, platform.permissionRequestCount)

        platform.permissionGranted = true
        manager.onHostResume()
        assertTrue(platform.notifications.isEmpty())
        assertEquals(date("2025-06-01", 19), platform.scheduledAt)

        coordinator(store, platform) { now }.onHostResume()
        assertTrue(platform.notifications.isEmpty())
    }

    @Test
    fun `notification event callbacks never send extra category notifications`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 10) }

        manager.notifyDailyChallengeCompleted("challenge-1", "Complete a level")
        manager.notifyAchievementUnlocked("achievement-1", "First Arrival", 5)
        manager.notifyStreakMilestoneReached("streak-1", 1, 5)
        manager.notifyCampaignMilestoneReached("campaign-1", 10)

        assertTrue(platform.notifications.isEmpty())
        assertEquals(0, store.dailyCount)
    }

    @Test
    fun `disabled notifications never schedule or deliver reminders`() {
        val store = MemoryNotificationStateStore(
            settings = LocalNotificationSettings(enabled = false)
        )
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 12) }

        manager.onHostResume()
        manager.deliverDailyReminders()

        assertEquals(0, platform.scheduleCount)
        assertEquals(0, platform.notifications.size)
        assertEquals(0, store.dailyCount)
    }

    @Test
    fun `missed reminder is skipped without a catch-up delivery`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 19, 30) }

        manager.deliverDailyReminders()

        assertTrue(platform.notifications.isEmpty())
        assertEquals(date("2025-06-02", 12), platform.scheduledAt)
    }

    @Test
    fun `default reminder messages and icons identify the parking game`() {
        val noon = NotificationPolicy.reminder(ReminderSlot.FIRST, "2025-06-01")
        val evening = NotificationPolicy.reminder(ReminderSlot.EVENING, "2025-06-01")

        assertEquals(
            "Your parking challenge is waiting! Come back and clear the traffic.",
            noon.message
        )
        assertEquals(
            "Ready for another parking challenge? Your next level is waiting!",
            evening.message
        )
        assertEquals(R.mipmap.ic_launcher_foreground, NotificationIconResources.SMALL_ICON)
        assertEquals(R.mipmap.ic_launcher, NotificationIconResources.LARGE_ICON)
    }

    @Test
    fun `fixed daily schedule follows the local timezone`() {
        val now = date("2025-01-01", 10)
        val utc = TimeZone.getTimeZone("UTC")
        val losAngeles = TimeZone.getTimeZone("America/Los_Angeles")

        val utcAlarm = NotificationPolicy.nextReminderTime(now, utc)
        val pacificAlarm = NotificationPolicy.nextReminderTime(now, losAngeles)

        assertEquals(12, GregorianCalendar(utc).apply { timeInMillis = utcAlarm }.get(Calendar.HOUR_OF_DAY))
        assertEquals(
            12,
            GregorianCalendar(losAngeles).apply { timeInMillis = pacificAlarm }.get(Calendar.HOUR_OF_DAY)
        )
        assertNotEquals(utcAlarm, pacificAlarm)
    }

    @Test
    fun `switching master notifications off cancels alarms and on resumes only a future slot`() {
        val store = MemoryNotificationStateStore(
            settings = LocalNotificationSettings(enabled = true)
        )
        val platform = FakeNotificationPlatform()
        var now = date("2025-06-01", 10)
        val manager = coordinator(store, platform) { now }

        manager.onHostResume()
        assertEquals(date("2025-06-01", 12), platform.scheduledAt)

        manager.updateSettings(manager.settings.copy(enabled = false))
        assertFalse(manager.settings.enabled)
        assertEquals(null, platform.scheduledAt)
        assertTrue(platform.cancelledNotificationIds.containsAll(listOf(4101, 4102)))

        now = date("2025-06-01", 14)
        manager.updateSettings(manager.settings.copy(enabled = true))

        assertTrue(platform.notifications.isEmpty())
        assertEquals(date("2025-06-01", 19), platform.scheduledAt)
    }

    @Test
    fun `missed noon opportunity is skipped after the delivery grace period`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 12, 16) }

        manager.deliverDailyReminders()

        assertTrue(platform.notifications.isEmpty())
        assertEquals(date("2025-06-01", 19), platform.scheduledAt)
    }

    @Test
    fun `gameplay before noon does not suppress the first fixed reminder`() {
        val store = MemoryNotificationStateStore()
        val platform = FakeNotificationPlatform()
        val manager = coordinator(store, platform) { date("2025-06-01", 12) }
        manager.updateProgress(
            progress("2025-06-01").copy(lastGameplayAtMillis = date("2025-06-01", 10))
        )

        manager.deliverDailyReminders()

        assertEquals(AppNotificationCategory.DAILY_CHALLENGE, platform.notifications.single().category)
    }

    private fun coordinator(
        store: MemoryNotificationStateStore,
        platform: FakeNotificationPlatform,
        now: () -> Long
    ) = LocalNotificationCoordinator(
        store,
        platform,
        nowEpochMillis = now,
        timeZone = { TimeZone.getTimeZone("UTC") }
    )

    private fun loadSettings(preferences: MutableMap<String, Any>): LocalNotificationSettings =
        loadNotificationSettings(
            preferences::containsKey,
            { key, default -> preferences[key] as? Boolean ?: default },
            preferences::putAll
        )

    private fun progress(date: String) = LocalNotificationProgress(
        localDate = date,
        incompleteChallengeCount = 4,
        gameplayCompleted = false,
        streakCount = 0,
        streakClaimedToday = false
    )

    private fun date(day: String, hour: Int, minute: Int = 0): Long {
        val fields = day.split('-').map(String::toInt)
        return GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(fields[0], fields[1] - 1, fields[2], hour, minute, 0)
        }.timeInMillis
    }

    private class MemoryNotificationStateStore(
        settings: LocalNotificationSettings = LocalNotificationSettings(enabled = true)
    ) : NotificationStateStore {
        private var savedSettings = settings
        private var savedProgress: LocalNotificationProgress? = null
        private val ids = mutableMapOf<String, Pair<AppNotificationCategory, Int>>()
        private val delivered = mutableSetOf<String>()
        private var permissionRequestAttempted = false
        private var lastSentDate: String? = null
        var dailyCount: Int = 0
            private set
        private var nextId = 10_000

        override fun loadSettings() = savedSettings
        override fun saveSettings(settings: LocalNotificationSettings) {
            savedSettings = settings
        }

        override fun hasRequestedNotificationPermission() = permissionRequestAttempted
        override fun markNotificationPermissionRequested() {
            permissionRequestAttempted = true
        }

        override fun loadProgress() = savedProgress
        override fun saveProgress(progress: LocalNotificationProgress) {
            savedProgress = progress
        }

        override fun notificationId(eventKey: String, category: AppNotificationCategory): Int =
            ids.getOrPut(eventKey) { category to nextId++ }.second

        override fun wasEventDelivered(eventKey: String) = eventKey in delivered
        override fun markEventDelivered(eventKey: String) {
            delivered += eventKey
        }

        override fun eventNotificationIds(category: AppNotificationCategory): List<Int> =
            ids.values.filter { it.first == category }.map { it.second }

        override fun claimReminderNotification(eventKey: String, localDate: String): Boolean {
            if (eventKey in delivered) return false
            if (lastSentDate != null && localDate < checkNotNull(lastSentDate)) return false
            dailyCount = if (lastSentDate == localDate) dailyCount else 0
            if (dailyCount >= NotificationPolicy.DAILY_NOTIFICATION_LIMIT) return false
            delivered += eventKey
            lastSentDate = localDate
            dailyCount += 1
            return true
        }
    }

    private class FakeNotificationPlatform(
        var permissionGranted: Boolean = true
    ) : NotificationPlatform {
        val notifications = mutableListOf<AppNotification>()
        val cancelledNotificationIds = mutableListOf<Int>()
        var scheduledAt: Long? = null
        var scheduleCount = 0
        var cancelScheduleCount = 0
        var permissionRequestCount = 0
        var appInForeground = false

        override fun canPostNotifications() = permissionGranted
        override fun isAppInForeground() = appInForeground
        override fun requestNotificationPermission() {
            permissionRequestCount += 1
        }

        override fun scheduleDailyReminder(triggerAtMillis: Long) {
            scheduledAt = triggerAtMillis
            scheduleCount += 1
        }

        override fun cancelDailyReminder() {
            scheduledAt = null
            cancelScheduleCount += 1
        }

        override fun show(notification: AppNotification) {
            notifications += notification
        }

        override fun cancel(notificationId: Int) {
            cancelledNotificationIds += notificationId
        }

        fun dismiss(notificationId: Int) {
            notifications.removeAll { it.id == notificationId }
        }
    }
}
