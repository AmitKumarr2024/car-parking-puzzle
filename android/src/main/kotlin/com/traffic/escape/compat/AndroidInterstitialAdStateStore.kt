package com.traffic.escape.compat

import android.content.Context
import android.util.Log
import com.traffic.escape.compat.ads.InterstitialAdState
import com.traffic.escape.compat.ads.InterstitialAdStateStore

internal class AndroidInterstitialAdStateStore(context: Context) : InterstitialAdStateStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun load(): InterstitialAdState = InterstitialAdState(
        completedLevels = preferences.getInt(COMPLETED_LEVELS_KEY, 0),
        lastCountedCompletionId = preferences.getString(LAST_COMPLETION_KEY, null),
        lastConsideredCompletionId = preferences.getString(LAST_CONSIDERED_KEY, null),
        lastInterstitialAtMillis = readOptionalLong(LAST_INTERSTITIAL_KEY),
        lastRewardedAtMillis = readOptionalLong(LAST_REWARDED_KEY),
        utcDayIndex = preferences.getLong(UTC_DAY_KEY, Long.MIN_VALUE),
        impressionsToday = preferences.getInt(IMPRESSIONS_TODAY_KEY, 0)
    )

    @Synchronized
    override fun save(state: InterstitialAdState) {
        val editor = preferences.edit()
            .putInt(COMPLETED_LEVELS_KEY, state.completedLevels)
            .putLong(UTC_DAY_KEY, state.utcDayIndex)
            .putInt(IMPRESSIONS_TODAY_KEY, state.impressionsToday)
        putOptionalString(editor, LAST_COMPLETION_KEY, state.lastCountedCompletionId)
        putOptionalString(editor, LAST_CONSIDERED_KEY, state.lastConsideredCompletionId)
        putOptionalLong(editor, LAST_INTERSTITIAL_KEY, state.lastInterstitialAtMillis)
        putOptionalLong(editor, LAST_REWARDED_KEY, state.lastRewardedAtMillis)
        if (!editor.commit()) {
            Log.e(TAG, "Unable to persist interstitial frequency state.")
        }
    }

    private fun readOptionalLong(key: String): Long? =
        if (preferences.contains(key)) preferences.getLong(key, 0L) else null

    private fun putOptionalString(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: String?
    ) {
        if (value == null) editor.remove(key) else editor.putString(key, value)
    }

    private fun putOptionalLong(
        editor: android.content.SharedPreferences.Editor,
        key: String,
        value: Long?
    ) {
        if (value == null) editor.remove(key) else editor.putLong(key, value)
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-interstitial-frequency"
        const val COMPLETED_LEVELS_KEY = "completed-levels"
        const val LAST_COMPLETION_KEY = "last-completion-id"
        const val LAST_CONSIDERED_KEY = "last-considered-completion-id"
        const val LAST_INTERSTITIAL_KEY = "last-interstitial-at"
        const val LAST_REWARDED_KEY = "last-rewarded-at"
        const val UTC_DAY_KEY = "utc-day-index"
        const val IMPRESSIONS_TODAY_KEY = "impressions-today"
        const val TAG = "InterstitialFrequency"
    }
}
