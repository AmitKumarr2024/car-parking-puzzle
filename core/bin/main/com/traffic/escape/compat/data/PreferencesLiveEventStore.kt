package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

class PreferencesLiveEventStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PREFERENCES_NAME)
) : LiveEventStore {
    override fun load(): LiveEventSnapshot {
        val saved = preferences.get()
        val rawVersion = saved[VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= LEGACY_VERSION } ?: LEGACY_VERSION
        check(version <= LiveEventRepository.CURRENT_VERSION) {
            "Live-event save version $version is newer than supported version " +
                "${LiveEventRepository.CURRENT_VERSION}."
        }
        var repaired = rawVersion != LiveEventRepository.CURRENT_VERSION
        val records = readLevelRecords(saved[LEVEL_RECORDS_KEY])
        val log = readCompletionLog(saved[COMPLETION_LOG_KEY])
        val processed = readPairs(saved[PROCESSED_COMPLETIONS_KEY])
        val claims = readIdentifiers(saved[CLAIMED_EVENTS_KEY])
        val pending = readIdentifiers(saved[PENDING_REWARDS_KEY])
        if (records.second || log.second || processed.second || claims.second || pending.second) repaired = true
        val rawTime = saved[LAST_OBSERVED_TIME_KEY]
        val lastTime = (rawTime as? Long)?.takeIf { it >= 0L }
        if (rawTime != null && lastTime == null) repaired = true
        val rawRollback = saved[ROLLBACK_KEY]
        val rollback = rawRollback as? Boolean ?: false
        if (rawRollback != null && rawRollback !is Boolean) repaired = true

        val snapshot = LiveEventSnapshot(
            version = LiveEventRepository.CURRENT_VERSION,
            levelRecords = records.first,
            completionLog = log.first,
            processedCompletionIds = processed.first,
            claimedEventIds = claims.first,
            pendingRewardEventIds = pending.first,
            lastObservedEpochMillis = lastTime,
            clockRollbackDetected = rollback
        )
        if (repaired) save(snapshot)
        return snapshot
    }

    override fun save(snapshot: LiveEventSnapshot) {
        require(snapshot.version == LiveEventRepository.CURRENT_VERSION)
        require(snapshot.levelRecords.all { (eventId, records) ->
            eventId.isWalletIdentifier() && records.all { (levelId, record) ->
                levelId.isWalletIdentifier() &&
                    record.bestMoves > 0 &&
                    record.bestStars in 1..3 &&
                    record.completedAtUtcMillis >= 0L
            }
        })
        require(snapshot.completionLog.size <= MAX_COMPLETION_LOG_ENTRIES)
        require(snapshot.completionLog.all { record ->
            record.eventId.isWalletIdentifier() &&
                record.levelId.isWalletIdentifier() &&
                record.completionId.isWalletIdentifier() &&
                record.moves > 0 &&
                record.stars in 1..3 &&
                record.completedAtUtcMillis >= 0L
        })
        require(snapshot.processedCompletionIds.all { (eventId, completionId) ->
            eventId.isWalletIdentifier() && completionId.isWalletIdentifier()
        })
        require(snapshot.claimedEventIds.all(String::isWalletIdentifier))
        require(snapshot.pendingRewardEventIds.all(String::isWalletIdentifier))
        require(snapshot.lastObservedEpochMillis == null || snapshot.lastObservedEpochMillis >= 0L)

        preferences.putInteger(VERSION_KEY, snapshot.version)
        preferences.putString(LEVEL_RECORDS_KEY, snapshot.levelRecords.entries.joinToString("\n") { (eventId, records) ->
            records.entries.joinToString("\n") { (levelId, record) ->
                listOf(
                    eventId,
                    levelId,
                    record.bestMoves.toString(),
                    record.bestStars.toString(),
                    record.completedAtUtcMillis.toString()
                ).joinToString("|")
            }
        })
        preferences.putString(COMPLETION_LOG_KEY, snapshot.completionLog.joinToString("\n") { record ->
            listOf(
                record.eventId,
                record.levelId,
                record.completionId,
                record.moves.toString(),
                record.stars.toString(),
                record.completedAtUtcMillis.toString()
            ).joinToString("|")
        })
        preferences.putString(
            PROCESSED_COMPLETIONS_KEY,
            snapshot.processedCompletionIds.joinToString("\n") { (eventId, completionId) ->
                "$eventId|$completionId"
            }
        )
        preferences.putString(CLAIMED_EVENTS_KEY, snapshot.claimedEventIds.joinToString("\n"))
        preferences.putString(PENDING_REWARDS_KEY, snapshot.pendingRewardEventIds.joinToString("\n"))
        if (snapshot.lastObservedEpochMillis == null) {
            preferences.remove(LAST_OBSERVED_TIME_KEY)
        } else {
            preferences.putLong(LAST_OBSERVED_TIME_KEY, snapshot.lastObservedEpochMillis)
        }
        preferences.putBoolean(ROLLBACK_KEY, snapshot.clockRollbackDetected)
        preferences.flush()
    }

    private fun readLevelRecords(value: Any?): Pair<Map<String, Map<String, LiveEventLevelRecord>>, Boolean> {
        if (value == null) return emptyMap<String, Map<String, LiveEventLevelRecord>>() to false
        if (value !is String) return emptyMap<String, Map<String, LiveEventLevelRecord>>() to true
        var repaired = false
        val records = linkedMapOf<String, MutableMap<String, LiveEventLevelRecord>>()
        value.split('\n').filter(String::isNotBlank).forEach { line ->
            val fields = line.split('|')
            val moves = fields.getOrNull(2)?.toIntOrNull()
            val stars = fields.getOrNull(3)?.toIntOrNull()
            val completedAt = fields.getOrNull(4)?.toLongOrNull()
            if (
                fields.size != 5 ||
                !fields[0].isWalletIdentifier() ||
                !fields[1].isWalletIdentifier() ||
                moves == null || moves <= 0 ||
                stars == null || stars !in 1..3 ||
                completedAt == null || completedAt < 0L
            ) {
                repaired = true
                return@forEach
            }
            val eventRecords = records.getOrPut(fields[0], ::linkedMapOf)
            if (eventRecords.put(fields[1], LiveEventLevelRecord(moves, stars, completedAt)) != null) {
                repaired = true
            }
        }
        return records.mapValues { it.value.toMap() } to repaired
    }

    private fun readCompletionLog(value: Any?): Pair<List<LiveEventCompletionRecord>, Boolean> {
        if (value == null) return emptyList<LiveEventCompletionRecord>() to false
        if (value !is String) return emptyList<LiveEventCompletionRecord>() to true
        var repaired = false
        val entries = value.split('\n').filter(String::isNotBlank).mapNotNull { line ->
            val fields = line.split('|')
            val moves = fields.getOrNull(3)?.toIntOrNull()
            val stars = fields.getOrNull(4)?.toIntOrNull()
            val completedAt = fields.getOrNull(5)?.toLongOrNull()
            if (
                fields.size != 6 ||
                !fields[0].isWalletIdentifier() ||
                !fields[1].isWalletIdentifier() ||
                !fields[2].isWalletIdentifier() ||
                moves == null || moves <= 0 ||
                stars == null || stars !in 1..3 ||
                completedAt == null || completedAt < 0L
            ) {
                repaired = true
                return@mapNotNull null
            }
            LiveEventCompletionRecord(fields[0], fields[1], fields[2], moves, stars, completedAt)
        }
        if (entries.size > MAX_COMPLETION_LOG_ENTRIES) repaired = true
        return entries.takeLast(MAX_COMPLETION_LOG_ENTRIES) to repaired
    }

    private fun readPairs(value: Any?): Pair<Set<Pair<String, String>>, Boolean> {
        if (value == null) return emptySet<Pair<String, String>>() to false
        if (value !is String) return emptySet<Pair<String, String>>() to true
        var repaired = false
        val pairs = linkedSetOf<Pair<String, String>>()
        value.split('\n').filter(String::isNotBlank).forEach { line ->
            val fields = line.split('|')
            if (
                fields.size != 2 ||
                !fields[0].isWalletIdentifier() ||
                !fields[1].isWalletIdentifier() ||
                !pairs.add(fields[0] to fields[1])
            ) {
                repaired = true
            }
        }
        return pairs to repaired
    }

    private fun readIdentifiers(value: Any?): Pair<Set<String>, Boolean> {
        if (value == null) return emptySet<String>() to false
        if (value !is String) return emptySet<String>() to true
        var repaired = false
        val entries = value.split('\n').filter(String::isNotBlank)
        val valid = entries.filter(String::isWalletIdentifier).toSet()
        if (valid.size != entries.size) repaired = true
        return valid to repaired
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-live-events"
        const val PREFIX = "live-events."
        const val VERSION_KEY = "${PREFIX}version"
        const val LEVEL_RECORDS_KEY = "${PREFIX}level-records"
        const val COMPLETION_LOG_KEY = "${PREFIX}completion-log"
        const val PROCESSED_COMPLETIONS_KEY = "${PREFIX}processed-completions"
        const val CLAIMED_EVENTS_KEY = "${PREFIX}claimed-events"
        const val PENDING_REWARDS_KEY = "${PREFIX}pending-rewards"
        const val LAST_OBSERVED_TIME_KEY = "${PREFIX}last-observed-time"
        const val ROLLBACK_KEY = "${PREFIX}clock-rollback"
        const val LEGACY_VERSION = 0
        const val MAX_COMPLETION_LOG_ENTRIES = 4096
    }
}
