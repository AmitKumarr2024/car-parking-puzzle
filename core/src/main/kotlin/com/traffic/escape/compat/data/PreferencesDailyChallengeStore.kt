package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import java.util.TimeZone

class PreferencesDailyChallengeStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PROGRESS_PREFERENCES_NAME)
) : DailyChallengeStore {
    override fun load(): DailyChallengeSnapshot {
        val saved = preferences.get()
        val rawVersion = saved[VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= LEGACY_VERSION } ?: LEGACY_VERSION
        check(version <= DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION) {
            "Daily challenge version $version is newer than supported version " +
                "${DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION}."
        }

        var repaired = rawVersion != DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION
        val date = readDate(saved[ACTIVE_DATE_KEY]).also { if (saved[ACTIVE_DATE_KEY] != null && it == null) repaired = true }
        val definitionsResult = readDefinitions(saved[DEFINITIONS_KEY])
        if (definitionsResult.second) repaired = true
        val progressResult = readProgress(saved[PROGRESS_KEY])
        if (progressResult.second) repaired = true
        val eventsResult = readIdentifiers(saved[EVENTS_KEY])
        if (eventsResult.second) repaired = true
        val claimsResult = readClaims(saved[CLAIMS_KEY])
        if (claimsResult.second) repaired = true
        val adClaimsResult = readAdClaims(saved[AD_CLAIMS_KEY])
        if (adClaimsResult.second) repaired = true

        val rawStreak = saved[STREAK_COUNT_KEY] as? Int
        val streak = rawStreak?.coerceAtLeast(0) ?: 0
        if (saved[STREAK_COUNT_KEY] != null && rawStreak != streak) repaired = true
        val streakDate = readDate(saved[STREAK_DATE_KEY])
        if (saved[STREAK_DATE_KEY] != null && streakDate == null) repaired = true
        val lastDate = readDate(saved[LAST_DATE_KEY])
        if (saved[LAST_DATE_KEY] != null && lastDate == null) repaired = true
        val zoneId = (saved[LAST_ZONE_KEY] as? String)?.takeIf {
            TimeZone.getTimeZone(it).id == it
        }
        if (saved[LAST_ZONE_KEY] != null && zoneId == null) repaired = true
        val rawInstant = saved[LAST_INSTANT_KEY] as? Long
        val lastInstant = rawInstant?.takeIf { it >= 0L }
        if (saved[LAST_INSTANT_KEY] != null && lastInstant == null) repaired = true
        val rollbackValue = saved[ROLLBACK_KEY]
        val rollback = rollbackValue as? Boolean ?: false
        if (rollbackValue != null && rollbackValue !is Boolean) repaired = true

        var snapshot = DailyChallengeSnapshot(
            version = DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION,
            activeDate = date,
            definitions = definitionsResult.first,
            progress = progressResult.first,
            processedEventIds = eventsResult.first,
            claimedRewardIds = claimsResult.first,
            adBonusClaimsByDate = adClaimsResult.first,
            streakCount = streak,
            lastStreakClaimDate = streakDate,
            lastObservedDate = lastDate,
            lastObservedTimeZoneId = zoneId,
            lastObservedEpochMillis = lastInstant,
            clockRollbackDetected = rollback
        )
        if (date == null || snapshot.definitions.isEmpty()) {
            snapshot = snapshot.copy(
                activeDate = null,
                definitions = emptyList(),
                progress = emptyMap(),
                processedEventIds = emptySet()
            )
            if (saved[ACTIVE_DATE_KEY] != null || definitionsResult.first.isNotEmpty()) repaired = true
        } else {
            val knownIds = snapshot.definitions.mapTo(mutableSetOf()) { it.id }
            val validProgress = snapshot.progress.filterKeys { it in knownIds }
            if (validProgress != snapshot.progress) repaired = true
            snapshot = snapshot.copy(progress = validProgress)
        }

        if (repaired) save(snapshot)
        return snapshot
    }

    override fun save(snapshot: DailyChallengeSnapshot) {
        require(snapshot.version == DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION)
        require(snapshot.activeDate == null || isDailyDate(snapshot.activeDate))
        require(snapshot.definitions.map { it.id }.distinct().size == snapshot.definitions.size)
        require(snapshot.progress.values.all { it >= 0 })
        require(snapshot.processedEventIds.all(String::isWalletIdentifier))
        require(snapshot.claimedRewardIds.all(::isClaimRecord))
        require(snapshot.adBonusClaimsByDate.all { (date, count) -> isDailyDate(date) && count >= 0 })
        require(snapshot.streakCount >= 0)
        require(snapshot.lastObservedEpochMillis == null || snapshot.lastObservedEpochMillis >= 0L)

        preferences.putInteger(VERSION_KEY, snapshot.version)
        putNullableString(ACTIVE_DATE_KEY, snapshot.activeDate)
        preferences.putString(DEFINITIONS_KEY, snapshot.definitions.joinToString("\n") { definition ->
            listOf(
                definition.id,
                definition.type.name,
                definition.target.toString(),
                definition.rewardCoins.toString(),
                definition.targetTimeMillis?.toString().orEmpty(),
                definition.description
            ).joinToString("|")
        })
        preferences.putString(PROGRESS_KEY, snapshot.progress.entries.joinToString("\n") { (id, value) ->
            "$id|$value"
        })
        preferences.putString(EVENTS_KEY, snapshot.processedEventIds.joinToString("\n"))
        preferences.putString(CLAIMS_KEY, snapshot.claimedRewardIds.joinToString("\n"))
        preferences.putString(AD_CLAIMS_KEY, snapshot.adBonusClaimsByDate.entries.joinToString("\n") { (date, count) ->
            "$date|$count"
        })
        preferences.putInteger(STREAK_COUNT_KEY, snapshot.streakCount)
        putNullableString(STREAK_DATE_KEY, snapshot.lastStreakClaimDate)
        putNullableString(LAST_DATE_KEY, snapshot.lastObservedDate)
        putNullableString(LAST_ZONE_KEY, snapshot.lastObservedTimeZoneId)
        if (snapshot.lastObservedEpochMillis == null) {
            preferences.remove(LAST_INSTANT_KEY)
        } else {
            preferences.putLong(LAST_INSTANT_KEY, snapshot.lastObservedEpochMillis)
        }
        preferences.putBoolean(ROLLBACK_KEY, snapshot.clockRollbackDetected)
        preferences.flush()
    }

    private fun readDefinitions(value: Any?): Pair<List<DailyChallengeDefinition>, Boolean> {
        if (value == null) return emptyList<DailyChallengeDefinition>() to false
        if (value !is String) return emptyList<DailyChallengeDefinition>() to true
        var repaired = false
        val definitions = value.split('\n').filter(String::isNotBlank).mapNotNull { line ->
            val fields = line.split('|')
            if (fields.size != 6) {
                repaired = true
                return@mapNotNull null
            }
            val type = try {
                DailyChallengeType.valueOf(fields[1])
            } catch (_: IllegalArgumentException) {
                repaired = true
                return@mapNotNull null
            }
            val target = fields[2].toIntOrNull()
            val reward = fields[3].toIntOrNull()
            val targetTime = fields[4].toLongOrNull()
            if (target == null || reward == null || (fields[4].isNotEmpty() && targetTime == null)) {
                repaired = true
                return@mapNotNull null
            }
            try {
                DailyChallengeDefinition(
                    id = fields[0],
                    type = type,
                    target = target,
                    rewardCoins = reward,
                    description = fields[5],
                    targetTimeMillis = targetTime
                )
            } catch (_: IllegalArgumentException) {
                repaired = true
                null
            }
        }
        val unique = definitions.distinctBy { it.id }
        if (unique.size != definitions.size) repaired = true
        return unique to repaired
    }

    private fun readProgress(value: Any?): Pair<Map<String, Int>, Boolean> {
        if (value == null) return emptyMap<String, Int>() to false
        if (value !is String) return emptyMap<String, Int>() to true
        var repaired = false
        val values = linkedMapOf<String, Int>()
        value.split('\n').filter(String::isNotBlank).forEach { line ->
            val fields = line.split('|')
            val count = fields.getOrNull(1)?.toIntOrNull()
            if (fields.size != 2 || !fields[0].isWalletIdentifier() || count == null || count < 0) {
                repaired = true
            } else if (values.put(fields[0], count) != null) {
                repaired = true
            }
        }
        return values to repaired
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

    private fun readClaims(value: Any?): Pair<Set<String>, Boolean> {
        if (value == null) return emptySet<String>() to false
        if (value !is String) return emptySet<String>() to true
        var repaired = false
        val entries = value.split('\n').filter(String::isNotBlank)
        val valid = entries.filter(::isClaimRecord).toSet()
        if (valid.size != entries.size) repaired = true
        return valid to repaired
    }

    private fun readAdClaims(value: Any?): Pair<Map<String, Int>, Boolean> {
        if (value == null) return emptyMap<String, Int>() to false
        if (value !is String) return emptyMap<String, Int>() to true
        var repaired = false
        val values = linkedMapOf<String, Int>()
        value.split('\n').filter(String::isNotBlank).forEach { line ->
            val fields = line.split('|')
            val count = fields.getOrNull(1)?.toIntOrNull()
            if (fields.size != 2 || !isDailyDate(fields[0]) || count == null || count <= 0) {
                repaired = true
            } else if (values.put(fields[0], count) != null) {
                repaired = true
            }
        }
        return values to repaired
    }

    private fun readDate(value: Any?): String? = (value as? String)?.takeIf(::isDailyDate)

    private fun putNullableString(key: String, value: String?) {
        if (value == null) preferences.remove(key) else preferences.putString(key, value)
    }

    private fun isClaimRecord(value: String): Boolean {
        val fields = value.split('|')
        return fields.size == 2 && isDailyDate(fields[0]) && fields[1].isWalletIdentifier()
    }

    private companion object {
        const val PREFIX = "daily-challenges."
        const val VERSION_KEY = "${PREFIX}version"
        const val ACTIVE_DATE_KEY = "${PREFIX}active-date"
        const val DEFINITIONS_KEY = "${PREFIX}definitions"
        const val PROGRESS_KEY = "${PREFIX}progress"
        const val EVENTS_KEY = "${PREFIX}events"
        const val CLAIMS_KEY = "${PREFIX}claims"
        const val AD_CLAIMS_KEY = "${PREFIX}ad-claims"
        const val STREAK_COUNT_KEY = "${PREFIX}streak-count"
        const val STREAK_DATE_KEY = "${PREFIX}streak-date"
        const val LAST_DATE_KEY = "${PREFIX}last-date"
        const val LAST_ZONE_KEY = "${PREFIX}last-zone"
        const val LAST_INSTANT_KEY = "${PREFIX}last-instant"
        const val ROLLBACK_KEY = "${PREFIX}clock-rollback"
        const val LEGACY_VERSION = 0
    }
}
