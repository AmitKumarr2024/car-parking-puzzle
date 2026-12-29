package com.traffic.escape.compat.notifications

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import com.traffic.escape.compat.AndroidLauncher
import com.traffic.escape.compat.R
import com.traffic.escape.compat.notifications.LocalNotificationProgress
import com.traffic.escape.compat.notifications.LocalNotificationSettings

internal object NotificationPreferenceKeys {
    const val ENABLED = "enabled"
    const val DAILY_CHALLENGES = "daily-challenges"
    const val GAMEPLAY = "gameplay"
    const val STREAK = "streak"
    const val ACHIEVEMENTS = "achievements"
    const val REMINDER_HOUR = "reminder-hour"
    const val REMINDER_MINUTE = "reminder-minute"
}

internal object NotificationIconResources {
    val SMALL_ICON = R.mipmap.ic_launcher_foreground
    val LARGE_ICON = R.mipmap.ic_launcher
}

private object NotificationHostState {
    @Volatile
    var isInForeground: Boolean = false
}

private val NOTIFICATION_DELIVERY_LOCK = Any()

internal fun loadNotificationSettings(
    contains: (String) -> Boolean,
    getBoolean: (String, Boolean) -> Boolean,
    persistMissing: (Map<String, Any>) -> Unit
): LocalNotificationSettings {
    val defaults = LocalNotificationSettings(enabled = true)
    if (!contains(NotificationPreferenceKeys.ENABLED)) {
        persistMissing(mapOf(NotificationPreferenceKeys.ENABLED to defaults.enabled))
    }
    return LocalNotificationSettings(
        enabled = getBoolean(NotificationPreferenceKeys.ENABLED, defaults.enabled)
    )
}

internal class AndroidLocalNotificationManager(
    context: Context,
    private val permissionActivity: Activity? = null
) : com.traffic.escape.compat.notifications.LocalNotificationGateway {
    private val appContext = context.applicationContext
    private val store = AndroidNotificationStateStore(appContext)
    private val platform = AndroidNotificationPlatform(appContext, permissionActivity)
    private val coordinator = LocalNotificationCoordinator(store, platform)

    override val settings: LocalNotificationSettings
        get() = coordinator.settings

    override fun updateSettings(settings: LocalNotificationSettings) =
        coordinator.updateSettings(settings)

    override fun updateProgress(progress: LocalNotificationProgress) =
        coordinator.updateProgress(progress)

    override fun notifyDailyChallengeCompleted(eventId: String, description: String) =
        coordinator.notifyDailyChallengeCompleted(eventId, description)

    override fun notifyAchievementUnlocked(eventId: String, title: String, rewardCoins: Int) =
        coordinator.notifyAchievementUnlocked(eventId, title, rewardCoins)

    override fun notifyStreakMilestoneReached(eventId: String, streakDays: Int, rewardCoins: Int) =
        coordinator.notifyStreakMilestoneReached(eventId, streakDays, rewardCoins)

    override fun notifyCampaignMilestoneReached(eventId: String, completedLevels: Int) =
        coordinator.notifyCampaignMilestoneReached(eventId, completedLevels)

    fun onHostResume() {
        NotificationHostState.isInForeground = true
        coordinator.onHostResume()
    }

    fun onHostPause() {
        NotificationHostState.isInForeground = false
        coordinator.onHostPause()
    }

    fun restoreSchedule() = coordinator.refreshSchedule()

    fun deliverDailyReminders() = coordinator.deliverDailyReminders()
}

private class AndroidNotificationStateStore(context: Context) : NotificationStateStore {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override fun loadSettings(): LocalNotificationSettings = loadNotificationSettings(
        contains = preferences::contains,
        getBoolean = preferences::getBoolean,
        persistMissing = { missing ->
            val editor = preferences.edit()
            missing.forEach { (key, value) ->
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    else -> error("Unsupported notification preference default for $key.")
                }
            }
            check(editor.commit()) { "Unable to persist default notification settings." }
        }
    )

    override fun hasRequestedNotificationPermission(): Boolean =
        preferences.getBoolean(KEY_PERMISSION_REQUESTED, false)

    override fun markNotificationPermissionRequested() {
        check(preferences.edit().putBoolean(KEY_PERMISSION_REQUESTED, true).commit()) {
            "Unable to persist notification permission request state."
        }
    }

    override fun saveSettings(settings: LocalNotificationSettings) {
        preferences.edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .apply()
    }

    override fun loadProgress(): LocalNotificationProgress? {
        val date = preferences.getString(KEY_PROGRESS_DATE, null) ?: return null
        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return null
        return LocalNotificationProgress(
            localDate = date,
            incompleteChallengeCount = preferences.getInt(KEY_INCOMPLETE_CHALLENGES, 0).coerceAtLeast(0),
            gameplayCompleted = preferences.getBoolean(KEY_GAMEPLAY_COMPLETED, false),
            streakCount = preferences.getInt(KEY_STREAK_COUNT, 0).coerceAtLeast(0),
            streakClaimedToday = preferences.getBoolean(KEY_STREAK_CLAIMED_TODAY, false),
            isActivelyPlaying = preferences.getBoolean(KEY_ACTIVELY_PLAYING, false),
            lastGameplayAtMillis = preferences.getLong(KEY_LAST_GAMEPLAY_AT, 0L).takeIf { it > 0L }
        )
    }

    override fun saveProgress(progress: LocalNotificationProgress) {
        preferences.edit()
            .putString(KEY_PROGRESS_DATE, progress.localDate)
            .putInt(KEY_INCOMPLETE_CHALLENGES, progress.incompleteChallengeCount)
            .putBoolean(KEY_GAMEPLAY_COMPLETED, progress.gameplayCompleted)
            .putInt(KEY_STREAK_COUNT, progress.streakCount)
            .putBoolean(KEY_STREAK_CLAIMED_TODAY, progress.streakClaimedToday)
            .putBoolean(KEY_ACTIVELY_PLAYING, progress.isActivelyPlaying)
            .let { editor ->
                progress.lastGameplayAtMillis?.let { editor.putLong(KEY_LAST_GAMEPLAY_AT, it) }
                    ?: editor.remove(KEY_LAST_GAMEPLAY_AT)
            }
            .apply()
    }

    override fun notificationId(eventKey: String, category: AppNotificationCategory): Int {
        val entry = eventEntries().firstOrNull { it.eventKey == eventKey }
        if (entry != null) return entry.id
        val usedIds = eventEntries().mapTo(mutableSetOf()) { it.id }
        var nextId = preferences.getInt(KEY_NEXT_EVENT_ID, FIRST_EVENT_NOTIFICATION_ID)
            .coerceAtLeast(FIRST_EVENT_NOTIFICATION_ID)
        while (nextId in usedIds) {
            check(nextId < Int.MAX_VALUE) { "Notification ID space is exhausted." }
            nextId += 1
        }
        check(nextId < Int.MAX_VALUE) { "Notification ID space is exhausted." }
        val allocated = EventEntry(category, nextId, eventKey)
        val entries = eventEntries() + allocated
        check(
            preferences.edit()
                .putString(KEY_EVENT_NOTIFICATION_IDS, entries.joinToString("\n") { it.encode() })
                .putInt(KEY_NEXT_EVENT_ID, nextId + 1)
                .commit()
        ) { "Unable to persist notification ID allocation." }
        return nextId
    }

    override fun wasEventDelivered(eventKey: String): Boolean =
        eventKey in preferences.getStringSet(KEY_DELIVERED_EVENTS, emptySet()).orEmpty()

    override fun markEventDelivered(eventKey: String) {
        val delivered = preferences.getStringSet(KEY_DELIVERED_EVENTS, emptySet()).orEmpty().toMutableSet()
        delivered += eventKey
        check(preferences.edit().putStringSet(KEY_DELIVERED_EVENTS, delivered).commit()) {
            "Unable to persist notification delivery state."
        }
    }

    override fun claimReminderNotification(eventKey: String, localDate: String): Boolean =
        synchronized(NOTIFICATION_DELIVERY_LOCK) {
            if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(localDate)) return@synchronized false
            val lastSentDate = preferences.getString(KEY_LAST_SENT_DATE, null)
            if (lastSentDate != null && localDate < lastSentDate) return@synchronized false
            val delivered = if (lastSentDate == localDate) {
                preferences.getStringSet(KEY_REMINDER_DELIVERED_EVENTS, emptySet()).orEmpty()
            } else {
                emptySet()
            }
            if (eventKey in delivered) return@synchronized false
            val count = if (lastSentDate == localDate) {
                preferences.getInt(KEY_DAILY_NOTIFICATION_COUNT, 0).coerceAtLeast(0)
            } else {
                0
            }
            if (count >= NotificationPolicy.DAILY_NOTIFICATION_LIMIT) return@synchronized false
            val updatedDelivered = delivered.toMutableSet().apply { add(eventKey) }
            check(
                preferences.edit()
                    .putString(KEY_LAST_SENT_DATE, localDate)
                    .putInt(KEY_DAILY_NOTIFICATION_COUNT, count + 1)
                    .putStringSet(KEY_REMINDER_DELIVERED_EVENTS, updatedDelivered)
                    .commit()
            ) { "Unable to persist notification delivery state." }
            true
        }

    override fun eventNotificationIds(category: AppNotificationCategory): List<Int> =
        eventEntries().filter { it.category == category }.map { it.id }

    private fun eventEntries(): List<EventEntry> =
        preferences.getString(KEY_EVENT_NOTIFICATION_IDS, "").orEmpty()
            .lineSequence()
            .filter(String::isNotBlank)
            .mapNotNull(EventEntry::decode)
            .toList()

    private data class EventEntry(
        val category: AppNotificationCategory,
        val id: Int,
        val eventKey: String
    ) {
        fun encode(): String = "${category.name}|$id|$eventKey"

        companion object {
            fun decode(value: String): EventEntry? {
                val fields = value.split('|', limit = 3)
                if (fields.size != 3) return null
                val category = AppNotificationCategory.entries.firstOrNull { it.name == fields[0] } ?: return null
                val id = fields[1].toIntOrNull()?.takeIf { it >= FIRST_EVENT_NOTIFICATION_ID } ?: return null
                if (!fields[2].matches(Regex("[A-Za-z0-9_.-]{1,128}"))) return null
                return EventEntry(category, id, fields[2])
            }
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-local-notifications"
        const val KEY_ENABLED = NotificationPreferenceKeys.ENABLED
        const val KEY_PROGRESS_DATE = "progress-date"
        const val KEY_INCOMPLETE_CHALLENGES = "incomplete-challenges"
        const val KEY_GAMEPLAY_COMPLETED = "gameplay-completed"
        const val KEY_ACTIVELY_PLAYING = "actively-playing"
        const val KEY_LAST_GAMEPLAY_AT = "last-gameplay-at"
        const val KEY_STREAK_COUNT = "streak-count"
        const val KEY_STREAK_CLAIMED_TODAY = "streak-claimed-today"
        const val KEY_DELIVERED_EVENTS = "delivered-events"
        const val KEY_EVENT_NOTIFICATION_IDS = "event-notification-ids"
        const val KEY_NEXT_EVENT_ID = "next-event-id"
        const val KEY_PERMISSION_REQUESTED = "permission-requested"
        const val KEY_LAST_SENT_DATE = "last-sent-date"
        const val KEY_DAILY_NOTIFICATION_COUNT = "daily-notification-count"
        const val KEY_REMINDER_DELIVERED_EVENTS = "reminder-delivered-events"
        const val FIRST_EVENT_NOTIFICATION_ID = 10_000
    }
}

private class AndroidNotificationPlatform(
    private val context: Context,
    private val permissionActivity: Activity?
) : NotificationPlatform {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    REMINDERS_CHANNEL_ID,
                    "Daily reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Optional daily puzzle, challenge, and streak reminders." }
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    ACHIEVEMENTS_CHANNEL_ID,
                    "Achievements",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Achievement and campaign progress updates." }
            )
        }
    }

    override fun canPostNotifications(): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || manager.areNotificationsEnabled())

    override fun isAppInForeground(): Boolean = NotificationHostState.isInForeground

    override fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        permissionActivity?.runOnUiThread {
            permissionActivity.requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST_CODE
            )
        }
    }

    override fun scheduleDailyReminder(triggerAtMillis: Long) {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            dailyReminderPendingIntent()
        )
    }

    override fun cancelDailyReminder() {
        alarmManager.cancel(dailyReminderPendingIntent())
    }

    override fun show(notification: AppNotification) {
        val channel = when (notification.category) {
            AppNotificationCategory.ACHIEVEMENT,
            AppNotificationCategory.CAMPAIGN_MILESTONE -> ACHIEVEMENTS_CHANNEL_ID
            else -> REMINDERS_CHANNEL_ID
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channel)
        } else {
            Notification.Builder(context).setPriority(Notification.PRIORITY_DEFAULT)
        }
        applyDismissibleReminderBehavior(
            setOngoing = { builder.setOngoing(it) },
            setAutoCancel = { builder.setAutoCancel(it) }
        )
        manager.notify(
            notification.id,
            builder
                .setSmallIcon(NotificationIconResources.SMALL_ICON)
                .setContentTitle(notification.title)
                .setContentText(notification.message)
                .setStyle(Notification.BigTextStyle().bigText(notification.message))
                .setContentIntent(contentPendingIntent(notification))
                .setLargeIcon(launcherIconBitmap())
                .build()
        )
    }

    override fun cancel(notificationId: Int) {
        manager.cancel(notificationId)
    }

    private fun dailyReminderPendingIntent(): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = ACTION_DAILY_REMINDER
            data = Uri.parse("gridshift://notifications/daily-reminder")
        }
        return PendingIntent.getBroadcast(
            context,
            DAILY_REMINDER_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun contentPendingIntent(notification: AppNotification): PendingIntent {
        val intent = Intent(context, notificationTapActivity()).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("gridshift://notifications/${Uri.encode(notification.eventKey)}")
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            notification.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun launcherIconBitmap(): Bitmap {
        val drawable = context.resources.getDrawable(
            NotificationIconResources.LARGE_ICON,
            context.theme
        )
        val width = drawable.intrinsicWidth.coerceAtLeast(1)
        val height = drawable.intrinsicHeight.coerceAtLeast(1)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
        }
    }

    private companion object {
        const val REMINDERS_CHANNEL_ID = "gridshift-daily-reminders"
        const val ACHIEVEMENTS_CHANNEL_ID = "gridshift-achievements"
        const val DAILY_REMINDER_REQUEST_CODE = 4100
    }
}

internal fun applyDismissibleReminderBehavior(
    setOngoing: (Boolean) -> Unit,
    setAutoCancel: (Boolean) -> Unit
) {
    setOngoing(false)
    setAutoCancel(true)
}

internal fun notificationTapActivity(): Class<AndroidLauncher> = AndroidLauncher::class.java

internal const val ACTION_DAILY_REMINDER =
    "com.traffic.escape.compat.DAILY_REMINDER"
internal const val NOTIFICATION_PERMISSION_REQUEST_CODE = 4105
