package com.traffic.escape.compat.data

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

interface DailyClock {
    fun nowEpochMillis(): Long
    fun timeZone(): TimeZone
}

object SystemDailyClock : DailyClock {
    override fun nowEpochMillis(): Long = System.currentTimeMillis()

    override fun timeZone(): TimeZone = TimeZone.getDefault().clone() as TimeZone
}

enum class DailyChallengeType {
    LEVELS_COMPLETED,
    VEHICLES_EXITED,
    LEVEL_COMPLETED_WITHIN_TIME,
    LEVEL_COMPLETED_WITHOUT_OBSTRUCTION
}

data class DailyChallengeDefinition(
    val id: String,
    val type: DailyChallengeType,
    val target: Int,
    val rewardCoins: Int,
    val description: String,
    val targetTimeMillis: Long? = null
) {
    init {
        require(id.isWalletIdentifier() && id.length <= 100)
        require(target > 0)
        require(rewardCoins > 0)
        require(description.isNotBlank() && '|' !in description && '\n' !in description)
        require(
            if (type == DailyChallengeType.LEVEL_COMPLETED_WITHIN_TIME) {
                targetTimeMillis != null && targetTimeMillis > 0L
            } else {
                targetTimeMillis == null
            }
        )
    }
}

object DailyChallengeCatalog {
    fun forDate(localDate: String): List<DailyChallengeDefinition> {
        require(isDailyDate(localDate))
        return listOf(
            DailyChallengeDefinition(
                id = "daily-levels",
                type = DailyChallengeType.LEVELS_COMPLETED,
                target = 1,
                rewardCoins = 20,
                description = "Complete 1 level"
            ),
            DailyChallengeDefinition(
                id = "daily-vehicles",
                type = DailyChallengeType.VEHICLES_EXITED,
                target = 5,
                rewardCoins = 15,
                description = "Exit 5 vehicles"
            ),
            DailyChallengeDefinition(
                id = "daily-speed",
                type = DailyChallengeType.LEVEL_COMPLETED_WITHIN_TIME,
                target = 1,
                rewardCoins = 20,
                description = "Complete a level within 90 seconds",
                targetTimeMillis = 90_000L
            ),
            DailyChallengeDefinition(
                id = "daily-clear-run",
                type = DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION,
                target = 1,
                rewardCoins = 25,
                description = "Complete a level without a blocked move or rollback"
            )
        )
    }
}

data class DailyChallengeSnapshot(
    val version: Int = DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION,
    val activeDate: String? = null,
    val definitions: List<DailyChallengeDefinition> = emptyList(),
    val progress: Map<String, Int> = emptyMap(),
    val processedEventIds: Set<String> = emptySet(),
    val claimedRewardIds: Set<String> = emptySet(),
    val adBonusClaimsByDate: Map<String, Int> = emptyMap(),
    val streakCount: Int = 0,
    val lastStreakClaimDate: String? = null,
    val lastObservedDate: String? = null,
    val lastObservedTimeZoneId: String? = null,
    val lastObservedEpochMillis: Long? = null,
    val clockRollbackDetected: Boolean = false
)

interface DailyChallengeStore {
    fun load(): DailyChallengeSnapshot
    fun save(snapshot: DailyChallengeSnapshot)
}

data class DailyChallengeProgress(
    val definition: DailyChallengeDefinition,
    val progress: Int,
    val claimed: Boolean
) {
    val complete: Boolean
        get() = progress >= definition.target
}

data class DailyChallengeDay(
    val localDate: String,
    val challenges: List<DailyChallengeProgress>,
    val streakCount: Int,
    val adBonusClaimed: Boolean,
    val adBonusClaimsRemaining: Int,
    val clockRollbackDetected: Boolean
)

enum class DailyClaimStatus {
    CLAIMED,
    ALREADY_CLAIMED,
    OBJECTIVE_INCOMPLETE
}

data class DailyClaimResult(
    val status: DailyClaimStatus,
    val coinsAwarded: Int = 0
)

enum class DailyAdBonusStatus {
    AWARDED,
    ALREADY_CLAIMED,
    CHALLENGE_NOT_CLAIMED
}

class DailyChallengeRepository(
    private val clock: DailyClock,
    private val store: DailyChallengeStore,
    private val coinWallet: CoinWalletRepository,
    val adBonusCoins: Int = DEFAULT_DAILY_AD_BONUS_COINS,
    val dailyAdBonusLimit: Int = DEFAULT_DAILY_AD_BONUS_LIMIT,
    private val definitionsForDate: (String) -> List<DailyChallengeDefinition> = DailyChallengeCatalog::forDate
) {
    private var state = store.load()

    init {
        require(adBonusCoins > 0)
        require(dailyAdBonusLimit >= 0)
        require(state.version == CURRENT_DAILY_CHALLENGE_VERSION) {
            "Daily challenge version ${state.version} is not supported."
        }
        synchronized(this) {
            refreshDate(forceObservation = true)
            val repaired = repairSnapshot(state)
            if (repaired != state) {
                state = repaired
                store.save(state)
            }
        }
    }

    @Synchronized
    fun today(): DailyChallengeDay {
        refreshDate(forceObservation = true)
        return toDailyChallengeDay(state)
    }

    @Synchronized
    fun recordVehicleExit(eventId: String): Boolean {
        require(eventId.isWalletIdentifier())
        refreshDate(forceObservation = true)
        if (eventId in state.processedEventIds) return false

        val updatedProgress = state.progress.toMutableMap()
        state.definitions
            .filter { it.type == DailyChallengeType.VEHICLES_EXITED }
            .forEach { definition ->
                updatedProgress[definition.id] =
                    ((updatedProgress[definition.id] ?: 0) + 1).coerceAtMost(definition.target)
            }
        state = state.copy(
            progress = updatedProgress,
            processedEventIds = state.processedEventIds + eventId
        )
        store.save(state)
        return true
    }

    @Synchronized
    fun recordLevelCompletion(
        eventId: String,
        elapsedTimeMillis: Long,
        withoutObstructionOrRollback: Boolean
    ): Boolean {
        require(eventId.isWalletIdentifier())
        require(elapsedTimeMillis >= 0L)
        refreshDate()
        if (eventId in state.processedEventIds) return false

        val updatedProgress = state.progress.toMutableMap()
        state.definitions.forEach { definition ->
            val qualifies = when (definition.type) {
                DailyChallengeType.LEVELS_COMPLETED -> true
                DailyChallengeType.VEHICLES_EXITED -> false
                DailyChallengeType.LEVEL_COMPLETED_WITHIN_TIME ->
                    elapsedTimeMillis > 0L && elapsedTimeMillis <= checkNotNull(definition.targetTimeMillis)
                DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION ->
                    withoutObstructionOrRollback
            }
            if (qualifies) {
                updatedProgress[definition.id] =
                    ((updatedProgress[definition.id] ?: 0) + 1).coerceAtMost(definition.target)
            }
        }
        state = state.copy(
            progress = updatedProgress,
            processedEventIds = state.processedEventIds + eventId
        )
        store.save(state)
        return true
    }

    @Synchronized
    fun claim(challengeId: String): DailyClaimResult {
        require(challengeId.isWalletIdentifier())
        val date = refreshDate(forceObservation = true)
        val definition = state.definitions.firstOrNull { it.id == challengeId }
            ?: return DailyClaimResult(DailyClaimStatus.OBJECTIVE_INCOMPLETE)
        val rewardId = claimRecordId(date, challengeId)
        if (rewardId in state.claimedRewardIds) {
            return DailyClaimResult(DailyClaimStatus.ALREADY_CLAIMED)
        }
        if ((state.progress[challengeId] ?: 0) < definition.target) {
            return DailyClaimResult(DailyClaimStatus.OBJECTIVE_INCOMPLETE)
        }

        val reward = coinWallet.awardDailyReward(
            amount = definition.rewardCoins,
            operationId = "daily-$date-$challengeId"
        )
        state = state.copy(
            claimedRewardIds = state.claimedRewardIds + rewardId,
            streakCount = nextStreakCount(state.streakCount, state.lastStreakClaimDate, date),
            lastStreakClaimDate = maxDailyDate(state.lastStreakClaimDate, date)
        )
        store.save(state)
        return DailyClaimResult(
            status = if (reward.duplicate) DailyClaimStatus.ALREADY_CLAIMED else DailyClaimStatus.CLAIMED,
            coinsAwarded = if (reward.duplicate) 0 else definition.rewardCoins
        )
    }

    @Synchronized
    fun canClaimAdBonus(): Boolean {
        val date = refreshDate()
        return (state.adBonusClaimsByDate[date] ?: 0) < dailyAdBonusLimit &&
            state.definitions.any { definition ->
                claimRecordId(date, definition.id) in state.claimedRewardIds
            }
    }

    @Synchronized
    fun claimAdBonus(): DailyAdBonusStatus {
        val date = refreshDate(forceObservation = true)
        val claimedCount = state.adBonusClaimsByDate[date] ?: 0
        if (claimedCount >= dailyAdBonusLimit) return DailyAdBonusStatus.ALREADY_CLAIMED
        if (state.definitions.none { claimRecordId(date, it.id) in state.claimedRewardIds }) {
            return DailyAdBonusStatus.CHALLENGE_NOT_CLAIMED
        }

        val reward = coinWallet.awardRewardedAdBonus(
            amount = adBonusCoins,
            operationId = "daily-ad-$date-${claimedCount + 1}"
        )
        state = state.copy(adBonusClaimsByDate = state.adBonusClaimsByDate + (date to claimedCount + 1))
        store.save(state)
        return if (reward.duplicate) DailyAdBonusStatus.ALREADY_CLAIMED else DailyAdBonusStatus.AWARDED
    }

    private fun refreshDate(forceObservation: Boolean = false): String {
        val now = clock.nowEpochMillis()
        val zone = clock.timeZone()
        val observedDate = localDate(now, zone)
        val previousZone = state.lastObservedTimeZoneId
        val sameZone = previousZone == null || previousZone == zone.id
        val wentBackwards = state.lastObservedEpochMillis?.let { now < it } == true
        val movedToEarlierDateInSameZone =
            sameZone && state.lastObservedDate?.let { observedDate < it } == true
        val rollback = wentBackwards || movedToEarlierDateInSameZone
        val effectiveDate = if (rollback) {
            state.lastObservedDate ?: state.activeDate ?: observedDate
        } else {
            observedDate
        }
        val observationChanged = forceObservation ||
            state.lastObservedDate == null ||
            state.lastObservedDate != effectiveDate ||
            state.lastObservedTimeZoneId != zone.id ||
            state.clockRollbackDetected != rollback

        var updated = state.copy(
            clockRollbackDetected = rollback,
            lastObservedDate = if (rollback) state.lastObservedDate ?: effectiveDate else effectiveDate,
            lastObservedTimeZoneId = if (rollback) previousZone else zone.id,
            lastObservedEpochMillis = if (rollback || !observationChanged) state.lastObservedEpochMillis else now,
            streakCount = when (state.lastStreakClaimDate?.let { daysBetween(it, effectiveDate) }) {
                null, 0L, 1L -> state.streakCount
                else -> 0
            }
        )
        if (updated.activeDate != effectiveDate) {
            val definitions = definitionsForDate(effectiveDate)
            validateDefinitions(definitions)
            updated = updated.copy(
                activeDate = effectiveDate,
                definitions = definitions,
                progress = definitions.associate { it.id to 0 },
                processedEventIds = emptySet()
            )
        }
        if (updated != state) {
            state = updated
            store.save(state)
        }
        return effectiveDate
    }

    private fun toDailyChallengeDay(snapshot: DailyChallengeSnapshot): DailyChallengeDay {
        val date = checkNotNull(snapshot.activeDate)
        return DailyChallengeDay(
            localDate = date,
            challenges = snapshot.definitions.map { definition ->
                DailyChallengeProgress(
                    definition = definition,
                    progress = (snapshot.progress[definition.id] ?: 0).coerceIn(0, definition.target),
                    claimed = claimRecordId(date, definition.id) in snapshot.claimedRewardIds
                )
            },
            streakCount = snapshot.streakCount,
            adBonusClaimed = (snapshot.adBonusClaimsByDate[date] ?: 0) >= dailyAdBonusLimit,
            adBonusClaimsRemaining =
                (dailyAdBonusLimit - (snapshot.adBonusClaimsByDate[date] ?: 0)).coerceAtLeast(0),
            clockRollbackDetected = snapshot.clockRollbackDetected
        )
    }

    private fun repairSnapshot(snapshot: DailyChallengeSnapshot): DailyChallengeSnapshot {
        val activeDate = snapshot.activeDate?.takeIf(::isDailyDate)
        val definitions = snapshot.definitions.takeIf(::validDefinitions).orEmpty()
        val effectiveDefinitions = if (activeDate == null) emptyList() else definitions
        val validIds = effectiveDefinitions.mapTo(mutableSetOf()) { it.id }
        val progress = snapshot.progress
            .filterKeys { it in validIds }
            .mapValues { (id, value) -> value.coerceIn(0, effectiveDefinitions.first { it.id == id }.target) }
        val lastDate = snapshot.lastObservedDate?.takeIf(::isDailyDate)
        val lastStreakDate = snapshot.lastStreakClaimDate?.takeIf(::isDailyDate)
        val timeZoneId = snapshot.lastObservedTimeZoneId?.takeIf {
            TimeZone.getTimeZone(it).id == it
        }
        return snapshot.copy(
            activeDate = activeDate,
            definitions = effectiveDefinitions,
            progress = progress,
            processedEventIds = snapshot.processedEventIds.filterTo(mutableSetOf(), String::isWalletIdentifier),
            claimedRewardIds = snapshot.claimedRewardIds.filterTo(mutableSetOf(), ::isClaimRecordId),
            adBonusClaimsByDate = snapshot.adBonusClaimsByDate
                .filter { (date, count) -> isDailyDate(date) && count >= 0 },
            streakCount = snapshot.streakCount.coerceAtLeast(0),
            lastStreakClaimDate = lastStreakDate,
            lastObservedDate = lastDate,
            lastObservedTimeZoneId = timeZoneId,
            lastObservedEpochMillis = snapshot.lastObservedEpochMillis?.takeIf { it >= 0L }
        )
    }

    private fun validateDefinitions(definitions: List<DailyChallengeDefinition>) {
        require(validDefinitions(definitions)) { "Daily challenge definitions must have unique valid IDs." }
    }

    private fun validDefinitions(definitions: List<DailyChallengeDefinition>): Boolean =
        definitions.isNotEmpty() &&
            definitions.map { it.id }.distinct().size == definitions.size

    private fun isClaimRecordId(value: String): Boolean {
        val fields = value.split('|')
        return fields.size == 2 && isDailyDate(fields[0]) && fields[1].isWalletIdentifier()
    }

    private fun claimRecordId(date: String, challengeId: String): String = "$date|$challengeId"

    companion object {
        const val DEFAULT_DAILY_AD_BONUS_COINS = 10
        const val DEFAULT_DAILY_AD_BONUS_LIMIT = 1
        const val CURRENT_DAILY_CHALLENGE_VERSION = 1

        private fun nextStreakCount(current: Int, previousDate: String?, claimDate: String): Int =
            when {
                previousDate == null -> 1
                claimDate == previousDate -> current
                daysBetween(previousDate, claimDate) == 1L -> Math.addExact(current, 1)
                else -> 1
            }

        private fun maxDailyDate(first: String?, second: String): String =
            if (first == null || second > first) second else first
    }
}

internal fun localDate(epochMillis: Long, timeZone: TimeZone): String {
    val calendar = GregorianCalendar(timeZone).apply { timeInMillis = epochMillis }
    return String.format(
        Locale.ROOT,
        "%04d-%02d-%02d",
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH)
    )
}

internal fun isDailyDate(value: String): Boolean {
    if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(value)) return false
    val fields = value.split('-').mapNotNull(String::toIntOrNull)
    if (fields.size != 3) return false
    return try {
        GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            isLenient = false
            clear()
            set(fields[0], fields[1] - 1, fields[2])
            timeInMillis
        }
        true
    } catch (_: IllegalArgumentException) {
        false
    }
}

internal fun daysBetween(first: String, second: String): Long {
    require(isDailyDate(first) && isDailyDate(second))
    val firstDay = dateOrdinal(first)
    val secondDay = dateOrdinal(second)
    return secondDay - firstDay
}

private fun dateOrdinal(value: String): Long {
    val fields = value.split('-').map(String::toInt)
    val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(fields[0], fields[1] - 1, fields[2])
    }
    return Math.floorDiv(calendar.timeInMillis, MILLIS_PER_DAY)
}

private const val MILLIS_PER_DAY = 86_400_000L
