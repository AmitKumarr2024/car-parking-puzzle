package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

class PreferencesAchievementStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PROGRESS_PREFERENCES_NAME)
) : AchievementStore {
    override fun load(): AchievementSnapshot {
        val saved = preferences.get()
        val rawVersion = saved[VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= 0 } ?: 0
        check(version <= AchievementRepository.CURRENT_VERSION) {
            "Achievement save version $version is newer than supported version " +
                "${AchievementRepository.CURRENT_VERSION}."
        }

        var repaired = rawVersion != AchievementRepository.CURRENT_VERSION
        val completed = readIdentifiers(saved[COMPLETED_KEY]) { it }.also {
            if (it.second) repaired = true
        }.first
        val hardCompleted = readIdentifiers(saved[HARD_COMPLETED_KEY]) { it }.also {
            if (it.second) repaired = true
        }.first.filterTo(mutableSetOf()) { it in completed }
        val events = readIdentifiers(saved[EVENTS_KEY]) { it }.also {
            if (it.second) repaired = true
        }.first.distinct().takeLast(MAX_PROCESSED_EVENTS)
        val vehicles = readNonNegativeLong(saved[VEHICLES_KEY]).also {
            if (it.second) repaired = true
        }.first
        val playTime = readNonNegativeLong(saved[PLAY_TIME_KEY]).also {
            if (it.second) repaired = true
        }.first
        val totalMoves = readNonNegativeLong(saved[TOTAL_MOVES_KEY]).also {
            if (it.second) repaired = true
        }.first
        val bestTimes = readBestTimes(saved[BEST_TIMES_KEY]).also {
            if (it.second) repaired = true
        }.first
        val unlockedResult = readIdentifiers(saved[UNLOCKED_KEY]) { it }.also {
            if (it.second) repaired = true
        }
        val unlocked = unlockedResult.first.filterTo(mutableSetOf()) { id ->
            AchievementCatalog.definitions.any { it.id == id }
        }
        if (unlocked.size != unlockedResult.first.size) repaired = true

        val snapshot = AchievementSnapshot(
            completedLevelIds = completed,
            hardCompletedLevelIds = hardCompleted,
            processedEventIds = events,
            totalVehiclesExited = vehicles,
            totalPlayTimeMillis = playTime,
            totalMoves = totalMoves,
            bestCompletionTimes = bestTimes,
            unlockedAchievementIds = unlocked
        )
        if (repaired) save(snapshot)
        return snapshot
    }

    override fun save(snapshot: AchievementSnapshot) {
        require(snapshot.version == AchievementRepository.CURRENT_VERSION)
        require(snapshot.completedLevelIds.all(String::isWalletIdentifier))
        require(snapshot.hardCompletedLevelIds.all { it in snapshot.completedLevelIds })
        require(snapshot.processedEventIds.all(String::isWalletIdentifier))
        require(snapshot.totalVehiclesExited >= 0L)
        require(snapshot.totalPlayTimeMillis >= 0L)
        require(snapshot.totalMoves >= 0L)
        require(snapshot.bestCompletionTimes.all { (id, time) ->
            id.isWalletIdentifier() && time > 0L
        })
        require(snapshot.unlockedAchievementIds.all { id ->
            AchievementCatalog.definitions.any { it.id == id }
        })

        preferences.putInteger(VERSION_KEY, snapshot.version)
        preferences.putString(COMPLETED_KEY, snapshot.completedLevelIds.sorted().joinToString("\n"))
        preferences.putString(HARD_COMPLETED_KEY, snapshot.hardCompletedLevelIds.sorted().joinToString("\n"))
        preferences.putString(
            EVENTS_KEY,
            snapshot.processedEventIds.takeLast(MAX_PROCESSED_EVENTS).joinToString("\n")
        )
        preferences.putLong(VEHICLES_KEY, snapshot.totalVehiclesExited)
        preferences.putLong(PLAY_TIME_KEY, snapshot.totalPlayTimeMillis)
        preferences.putLong(TOTAL_MOVES_KEY, snapshot.totalMoves)
        preferences.putString(
            BEST_TIMES_KEY,
            snapshot.bestCompletionTimes.entries
                .sortedBy { it.key }
                .joinToString("\n") { (id, time) -> "$id|$time" }
        )
        preferences.putString(UNLOCKED_KEY, snapshot.unlockedAchievementIds.sorted().joinToString("\n"))
        preferences.flush()
    }

    private fun readIdentifiers(
        raw: Any?,
        normalize: (String) -> String
    ): Pair<Set<String>, Boolean> {
        if (raw == null) return emptySet<String>() to false
        if (raw !is String) return emptySet<String>() to true
        val values = raw.split('\n').filter(String::isNotEmpty)
        val valid = values.map(normalize).filterTo(linkedSetOf(), String::isWalletIdentifier)
        return valid to (values.size != valid.size)
    }

    private fun readNonNegativeLong(raw: Any?): Pair<Long, Boolean> {
        if (raw == null) return 0L to false
        val value = raw as? Long
        val recovered = value?.coerceAtLeast(0L)
        return (recovered ?: 0L) to (recovered == null || recovered != value)
    }

    private fun readBestTimes(raw: Any?): Pair<Map<String, Long>, Boolean> {
        if (raw == null) return emptyMap<String, Long>() to false
        if (raw !is String) return emptyMap<String, Long>() to true
        var repaired = false
        val values = linkedMapOf<String, Long>()
        raw.split('\n').filter(String::isNotEmpty).forEach { line ->
            val fields = line.split('|')
            val time = fields.getOrNull(1)?.toLongOrNull()
            if (fields.size != 2 || !fields[0].isWalletIdentifier() || time == null || time <= 0L) {
                repaired = true
                return@forEach
            }
            values[fields[0]] = minOf(values[fields[0]] ?: Long.MAX_VALUE, time)
        }
        return values to repaired
    }

    private companion object {
        const val MAX_PROCESSED_EVENTS = 4096
        const val VERSION_KEY = "achievement-version"
        const val COMPLETED_KEY = "achievement-completed-levels"
        const val HARD_COMPLETED_KEY = "achievement-hard-completed-levels"
        const val EVENTS_KEY = "achievement-events"
        const val VEHICLES_KEY = "achievement-total-vehicles"
        const val PLAY_TIME_KEY = "achievement-total-play-time"
        const val TOTAL_MOVES_KEY = "achievement-total-moves"
        const val BEST_TIMES_KEY = "achievement-best-times"
        const val UNLOCKED_KEY = "achievement-unlocked"
    }
}
