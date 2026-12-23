package com.traffic.escape.compat.data

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue
import com.traffic.escape.compat.model.LevelDefinition
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

fun interface LiveEventClock {
    fun nowUtcMillis(): Long
}

object SystemLiveEventClock : LiveEventClock {
    override fun nowUtcMillis(): Long = System.currentTimeMillis()
}

sealed class LiveEventObjective {
    abstract val id: String
    abstract val description: String

    data class CompleteLevels(
        override val id: String,
        override val description: String,
        val target: Int
    ) : LiveEventObjective()

    data class CompleteLevel(
        override val id: String,
        override val description: String,
        val levelId: String
    ) : LiveEventObjective()

    data class CompleteLevelWithinMoves(
        override val id: String,
        override val description: String,
        val levelId: String,
        val targetMoves: Int
    ) : LiveEventObjective()

    data class EarnStars(
        override val id: String,
        override val description: String,
        val target: Int
    ) : LiveEventObjective()

    data class CompleteSequence(
        override val id: String,
        override val description: String,
        val levelIds: List<String>
    ) : LiveEventObjective()
}

data class LiveEventDefinition(
    val id: String,
    val title: String,
    val description: String,
    val startUtcMillis: Long,
    val endUtcMillis: Long,
    val levelIds: List<String>,
    val objectives: List<LiveEventObjective>,
    val rewardCoins: Int,
    val enabled: Boolean,
    val artworkAssetPath: String? = null,
    val themeAccentHex: String? = null
)

data class LiveEventLevelRecord(
    val bestMoves: Int,
    val bestStars: Int,
    val completedAtUtcMillis: Long
)

data class LiveEventCompletionRecord(
    val eventId: String,
    val levelId: String,
    val completionId: String,
    val moves: Int,
    val stars: Int,
    val completedAtUtcMillis: Long
)

data class LiveEventSnapshot(
    val version: Int = LiveEventRepository.CURRENT_VERSION,
    val levelRecords: Map<String, Map<String, LiveEventLevelRecord>> = emptyMap(),
    val completionLog: List<LiveEventCompletionRecord> = emptyList(),
    val processedCompletionIds: Set<Pair<String, String>> = emptySet(),
    val claimedEventIds: Set<String> = emptySet(),
    val pendingRewardEventIds: Set<String> = emptySet(),
    val lastObservedEpochMillis: Long? = null,
    val clockRollbackDetected: Boolean = false
)

interface LiveEventStore {
    fun load(): LiveEventSnapshot
    fun save(snapshot: LiveEventSnapshot)
}

enum class LiveEventStatus {
    UPCOMING,
    ACTIVE,
    COMPLETED,
    EXPIRED,
    UNAVAILABLE
}

data class LiveEventObjectiveProgress(
    val id: String,
    val description: String,
    val progress: Int,
    val target: Int,
    val complete: Boolean
)

data class LiveEventView(
    val definition: LiveEventDefinition,
    val status: LiveEventStatus,
    val completedLevelCount: Int,
    val completedLevelIds: Set<String>,
    val objectives: List<LiveEventObjectiveProgress>,
    val rewardClaimed: Boolean,
    val canClaimReward: Boolean,
    val remainingMillis: Long,
    val clockRollbackDetected: Boolean,
    val earnedStars: Int = 0,
    val availableStars: Int = 0
)

class LiveEventRunToken internal constructor(
    internal val tokenId: String,
    val eventId: String,
    val levelId: String,
    val startedAtUtcMillis: Long
)

enum class LiveEventCompletionStatus {
    RECORDED,
    DUPLICATE,
    RUN_NOT_ACTIVE
}

enum class LiveEventClaimStatus {
    CLAIMED,
    ALREADY_CLAIMED,
    OBJECTIVES_INCOMPLETE,
    EVENT_NOT_FOUND,
    WALLET_BALANCE_LIMIT
}

data class LiveEventCatalogLoadResult(
    val definitions: List<LiveEventDefinition>,
    val levels: List<LevelDefinition>,
    val errors: List<String>
)

object LiveEventCatalog {
    fun load(
        configText: String,
        levels: List<LevelDefinition>,
        campaignLevelIds: Set<String>
    ): LiveEventCatalogLoadResult {
        val root = JsonReader().parse(configText)
        require(root.isObject) { "Live-event catalog must be a JSON object." }
        val schemaVersion = root.requiredInt("schemaVersion")
        require(schemaVersion == SUPPORTED_SCHEMA_VERSION) {
            "Unsupported live-event catalog schema version $schemaVersion."
        }
        val eventEntries = root.requiredArray("events")
        val errors = mutableListOf<String>()
        val duplicateLevelIds = levels.groupBy(LevelDefinition::id)
            .filterValues { it.size > 1 }
            .keys
        val uniqueLevels = levels.filter { it.id !in duplicateLevelIds }
        duplicateLevelIds.forEach { errors += "Duplicate event level ID '$it' was ignored." }
        val levelsById = uniqueLevels.associateBy(LevelDefinition::id)
        val eventIdOccurrences = eventEntries.mapNotNull { entry ->
            runCatching { entry.requiredString("id") }.getOrNull()
        }.groupingBy { it }.eachCount()
        val duplicateEventIds = eventIdOccurrences.filterValues { it > 1 }.keys
        duplicateEventIds.forEach { errors += "Duplicate live-event ID '$it' was ignored." }

        val parsed = eventEntries.mapNotNull { entry ->
            val hintedId = runCatching { entry.requiredString("id") }.getOrNull() ?: "unknown"
            if (hintedId in duplicateEventIds) return@mapNotNull null
            try {
                parseEvent(entry, levelsById, campaignLevelIds)
            } catch (failure: RuntimeException) {
                errors += "Live event '$hintedId' was ignored: ${failure.message ?: "invalid definition"}"
                null
            }
        }
        val duplicateEventLevelIds = parsed
            .flatMap { definition -> definition.levelIds.map { it to definition.id } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.distinct().size > 1 }
            .keys
        duplicateEventLevelIds.forEach {
            errors += "Event level ID '$it' is assigned to multiple events and was ignored."
        }
        val validDefinitions = parsed.filterNot { definition ->
            definition.levelIds.any { it in duplicateEventLevelIds }
        }
        val referencedLevelIds = validDefinitions.flatMapTo(mutableSetOf()) { it.levelIds }
        return LiveEventCatalogLoadResult(
            definitions = validDefinitions,
            levels = uniqueLevels.filter { it.id in referencedLevelIds },
            errors = errors
        )
    }

    private fun parseEvent(
        json: JsonValue,
        levelsById: Map<String, LevelDefinition>,
        campaignLevelIds: Set<String>
    ): LiveEventDefinition {
        val id = json.requiredString("id")
        require(id.isWalletIdentifier() && id.length <= MAX_EVENT_ID_LENGTH) {
            "event ID must be a short local identifier."
        }
        val title = json.requiredString("title").trim()
        val description = json.requiredString("description").trim()
        require(title.isNotEmpty() && title.length <= MAX_TEXT_LENGTH) { "title is empty or too long." }
        require(description.isNotEmpty() && description.length <= MAX_TEXT_LENGTH) {
            "description is empty or too long."
        }
        val startText = json.requiredString("startAtUtc")
        val endText = json.requiredString("endAtUtc")
        val start = parseUtcTimestamp(startText)
            ?: throw IllegalArgumentException("startAtUtc must use yyyy-MM-dd'T'HH:mm:ss'Z' in UTC.")
        val end = parseUtcTimestamp(endText)
            ?: throw IllegalArgumentException("endAtUtc must use yyyy-MM-dd'T'HH:mm:ss'Z' in UTC.")
        require(end > start) { "endAtUtc must be later than startAtUtc." }
        val levelIds = json.requiredArray("levelIds").map { it.asString() }
        require(levelIds.isNotEmpty() && levelIds.size <= MAX_EVENT_LEVELS) {
            "levelIds must contain between 1 and $MAX_EVENT_LEVELS entries."
        }
        require(levelIds.distinct().size == levelIds.size) { "levelIds contains duplicates." }
        levelIds.forEach { levelId ->
            require(levelId.isWalletIdentifier()) { "invalid event level ID '$levelId'." }
            require(levelId !in campaignLevelIds) {
                "event level '$levelId' reuses a campaign level ID."
            }
            require(levelId in levelsById) { "event level '$levelId' was not loaded or validated." }
        }
        val objectives = json.requiredArray("objectives").map { parseObjective(it, levelIds) }
        require(objectives.isNotEmpty() && objectives.size <= MAX_EVENT_OBJECTIVES) {
            "objectives must contain between 1 and $MAX_EVENT_OBJECTIVES entries."
        }
        require(objectives.map(LiveEventObjective::id).distinct().size == objectives.size) {
            "objective IDs must be unique within an event."
        }
        val reward = json.requiredObject("reward")
        require(reward.requiredString("type") == "COINS") { "only local coin rewards are supported." }
        val rewardCoins = reward.requiredInt("amount")
        require(rewardCoins in 1..MAX_EVENT_REWARD_COINS) {
            "coin reward must be between 1 and $MAX_EVENT_REWARD_COINS."
        }
        val enabledValue = json.get("enabled")
        require(enabledValue == null || enabledValue.isBoolean) { "enabled must be a boolean." }
        val artworkAssetPath = json.optionalString("artworkAssetPath")?.trim()?.also { path ->
            val parts = path.split('/')
            require(
                parts.size == 3 &&
                    parts[0] == "ui" &&
                    parts[1] == "live-events" &&
                    parts[2].isNotBlank() &&
                    '\\' !in path &&
                    parts[2] != "." &&
                    parts[2] != ".." &&
                    path.endsWith(".png", ignoreCase = true)
            ) {
                "artworkAssetPath must reference a PNG under ui/live-events/."
            }
        }
        val themeAccentHex = json.optionalString("themeAccentHex")?.trim()?.also { color ->
            require(color.matches(Regex("[0-9A-Fa-f]{6}"))) {
                "themeAccentHex must contain six hexadecimal digits."
            }
        }
        return LiveEventDefinition(
            id = id,
            title = title,
            description = description,
            startUtcMillis = start,
            endUtcMillis = end,
            levelIds = levelIds,
            objectives = objectives,
            rewardCoins = rewardCoins,
            enabled = enabledValue?.asBoolean() ?: true,
            artworkAssetPath = artworkAssetPath,
            themeAccentHex = themeAccentHex
        )
    }

    private fun parseObjective(json: JsonValue, eventLevelIds: List<String>): LiveEventObjective {
        val id = json.requiredString("id")
        require(id.isWalletIdentifier() && id.length <= MAX_OBJECTIVE_ID_LENGTH) {
            "objective ID '$id' is invalid."
        }
        val description = json.requiredString("description").trim()
        require(description.isNotEmpty() && description.length <= MAX_TEXT_LENGTH) {
            "objective '$id' has an empty or overlong description."
        }
        val type = json.requiredString("type")
        return when (type) {
            "COMPLETE_LEVELS" -> {
                val target = json.requiredInt("target")
                require(target in 1..eventLevelIds.size) { "objective '$id' has an invalid level target." }
                LiveEventObjective.CompleteLevels(id, description, target)
            }
            "COMPLETE_LEVEL" -> {
                val levelId = json.requiredString("levelId")
                require(levelId in eventLevelIds) { "objective '$id' references an unknown event level." }
                LiveEventObjective.CompleteLevel(id, description, levelId)
            }
            "COMPLETE_LEVEL_WITHIN_MOVES" -> {
                val levelId = json.requiredString("levelId")
                val target = json.requiredInt("target")
                require(levelId in eventLevelIds && target > 0) {
                    "objective '$id' references an unknown level or invalid move target."
                }
                LiveEventObjective.CompleteLevelWithinMoves(id, description, levelId, target)
            }
            "EARN_STARS" -> {
                val target = json.requiredInt("target")
                require(target in 1..eventLevelIds.size * 3) {
                    "objective '$id' has an invalid star target."
                }
                LiveEventObjective.EarnStars(id, description, target)
            }
            "COMPLETE_SEQUENCE" -> {
                val sequence = json.requiredArray("levelIds").map { it.asString() }
                require(sequence.isNotEmpty() && sequence.all { it in eventLevelIds }) {
                    "objective '$id' has an invalid event-level sequence."
                }
                LiveEventObjective.CompleteSequence(id, description, sequence)
            }
            else -> throw IllegalArgumentException("objective '$id' uses unsupported type '$type'.")
        }
    }

    private fun parseUtcTimestamp(value: String): Long? {
        val format = UTC_TIMESTAMP_FORMAT.get()
        val position = ParsePosition(0)
        val date = format.parse(value, position) ?: return null
        if (position.index != value.length || format.format(date) != value) return null
        return date.time
    }

    private fun JsonValue.requiredObject(name: String): JsonValue =
        get(name)?.takeIf(JsonValue::isObject) ?: throw IllegalArgumentException("Missing object '$name'.")

    private fun JsonValue.requiredArray(name: String): List<JsonValue> {
        val value = get(name)?.takeIf(JsonValue::isArray)
            ?: throw IllegalArgumentException("Missing array '$name'.")
        return value.map { it }
    }

    private fun JsonValue.requiredString(name: String): String =
        get(name)?.takeIf(JsonValue::isString)?.asString()
            ?: throw IllegalArgumentException("Missing string '$name'.")

    private fun JsonValue.optionalString(name: String): String? {
        val value = get(name) ?: return null
        require(value.isString) { "'$name' must be a string." }
        return value.asString()
    }

    private fun JsonValue.requiredInt(name: String): Int =
        get(name)?.takeIf(JsonValue::isNumber)?.asInt()
            ?: throw IllegalArgumentException("Missing integer '$name'.")

    private const val SUPPORTED_SCHEMA_VERSION = 1
    private const val MAX_EVENT_ID_LENGTH = 72
    private const val MAX_OBJECTIVE_ID_LENGTH = 64
    private const val MAX_TEXT_LENGTH = 240
    private const val MAX_EVENT_LEVELS = 100
    private const val MAX_EVENT_OBJECTIVES = 16
    private const val MAX_EVENT_REWARD_COINS = 1_000_000
    private val UTC_TIMESTAMP_FORMAT = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
}

object LiveEventAssetLoader {
    fun load(
        configFile: FileHandle,
        levelsDirectory: FileHandle,
        campaignLevelIds: Set<String>,
        levelRepository: LevelRepository = LevelRepository()
    ): LiveEventCatalogLoadResult {
        val errors = mutableListOf<String>()
        val eventLevels = try {
            levelsDirectory.list(".json").mapNotNull { file ->
                try {
                    levelRepository.load(file)
                } catch (failure: RuntimeException) {
                    errors += "Event level '${file.name()}' was ignored: ${failure.message ?: "invalid level"}"
                    null
                }
            }
        } catch (failure: RuntimeException) {
            errors += "Event level directory was ignored: ${failure.message ?: "unavailable directory"}"
            emptyList()
        }
        return try {
            val result = LiveEventCatalog.load(
                configText = configFile.readString("UTF-8"),
                levels = eventLevels,
                campaignLevelIds = campaignLevelIds
            )
            result.copy(errors = errors + result.errors)
        } catch (failure: RuntimeException) {
            LiveEventCatalogLoadResult(
                definitions = emptyList(),
                levels = emptyList(),
                errors = errors + "Live-event catalog was ignored: ${failure.message ?: "invalid catalog"}"
            )
        }
    }
}

class LiveEventRepository(
    definitions: List<LiveEventDefinition>,
    private val store: LiveEventStore,
    private val clock: LiveEventClock,
    private val coinWallet: CoinWalletRepository
) {
    private val definitionsById = definitions.associateBy(LiveEventDefinition::id)
    private val loadedSnapshot = store.load()
    private var snapshot = loadedSnapshot
    private val activeRuns = mutableMapOf<String, LiveEventRunToken>()

    init {
        require(definitionsById.size == definitions.size) { "Live-event IDs must be unique." }
        require(snapshot.version == CURRENT_VERSION)
        snapshot = sanitizeSnapshot(snapshot)
        if (snapshot != loadedSnapshot) store.save(snapshot)
    }

    @Synchronized
    fun events(): List<LiveEventView> {
        val now = observeTime()
        return definitionsById.values.map { view(it, now) }
    }

    @Synchronized
    fun event(eventId: String): LiveEventView? {
        val definition = definitionsById[eventId] ?: return null
        return view(definition, observeTime())
    }

    @Synchronized
    fun bestStars(eventId: String, levelId: String): Int {
        val definition = definitionsById[eventId]
            ?: error("Unknown live event '$eventId'.")
        require(levelId in definition.levelIds) {
            "Level '$levelId' does not belong to live event '$eventId'."
        }
        return snapshot.levelRecords[eventId]?.get(levelId)?.bestStars ?: 0
    }

    @Synchronized
    fun beginLevel(eventId: String, levelId: String): LiveEventRunToken? {
        val definition = definitionsById[eventId] ?: return null
        val now = observeTime()
        if (levelId !in definition.levelIds || status(definition, now) != LiveEventStatus.ACTIVE) return null
        val token = LiveEventRunToken(UUID.randomUUID().toString(), eventId, levelId, now)
        activeRuns[token.tokenId] = token
        return token
    }

    @Synchronized
    fun cancelRun(token: LiveEventRunToken) {
        if (activeRuns[token.tokenId] == token) activeRuns.remove(token.tokenId)
    }

    @Synchronized
    fun recordCompletion(
        token: LiveEventRunToken,
        completionId: String,
        moves: Int,
        stars: Int
    ): LiveEventCompletionStatus {
        require(completionId.isWalletIdentifier())
        require(moves > 0)
        require(stars in 1..3)
        val definition = definitionsById[token.eventId] ?: return LiveEventCompletionStatus.RUN_NOT_ACTIVE
        val completionKey = token.eventId to completionId
        if (completionKey in snapshot.processedCompletionIds) return LiveEventCompletionStatus.DUPLICATE
        if (activeRuns[token.tokenId] != token || token.levelId !in definition.levelIds) {
            return LiveEventCompletionStatus.RUN_NOT_ACTIVE
        }
        val now = observeTime()
        if (token.startedAtUtcMillis !in definition.startUtcMillis until definition.endUtcMillis) {
            return LiveEventCompletionStatus.RUN_NOT_ACTIVE
        }

        val currentRecords = snapshot.levelRecords[token.eventId].orEmpty()
        val oldRecord = currentRecords[token.levelId]
        val newRecord = LiveEventLevelRecord(
            bestMoves = minOf(oldRecord?.bestMoves ?: Int.MAX_VALUE, moves),
            bestStars = maxOf(oldRecord?.bestStars ?: 0, stars),
            completedAtUtcMillis = oldRecord?.completedAtUtcMillis?.let { minOf(it, now) } ?: now
        )
        val updatedRecords = currentRecords + (token.levelId to newRecord)
        val updatedLog = (snapshot.completionLog + LiveEventCompletionRecord(
            eventId = token.eventId,
            levelId = token.levelId,
            completionId = completionId,
            moves = moves,
            stars = stars,
            completedAtUtcMillis = now
        )).takeLast(MAX_COMPLETION_LOG_ENTRIES)
        val updated = snapshot.copy(
            levelRecords = snapshot.levelRecords + (token.eventId to updatedRecords),
            completionLog = updatedLog,
            processedCompletionIds = snapshot.processedCompletionIds + completionKey
        )
        persist(updated)
        activeRuns.remove(token.tokenId)
        return LiveEventCompletionStatus.RECORDED
    }

    @Synchronized
    fun claimReward(eventId: String): LiveEventClaimStatus {
        val definition = definitionsById[eventId] ?: return LiveEventClaimStatus.EVENT_NOT_FOUND
        observeTime()
        if (objectives(definition).all { it.complete }.not()) {
            return LiveEventClaimStatus.OBJECTIVES_INCOMPLETE
        }
        if (eventId in snapshot.claimedEventIds) return LiveEventClaimStatus.ALREADY_CLAIMED

        val pending = snapshot.copy(pendingRewardEventIds = snapshot.pendingRewardEventIds + eventId)
        persist(pending)
        val result = try {
            coinWallet.awardLiveEventReward(definition.rewardCoins, walletOperationId(eventId))
        } catch (_: ArithmeticException) {
            persist(snapshot.copy(pendingRewardEventIds = snapshot.pendingRewardEventIds - eventId))
            return LiveEventClaimStatus.WALLET_BALANCE_LIMIT
        }
        val claimed = snapshot.copy(
            pendingRewardEventIds = snapshot.pendingRewardEventIds - eventId,
            claimedEventIds = snapshot.claimedEventIds + eventId
        )
        persist(claimed)
        return if (result.awarded) LiveEventClaimStatus.CLAIMED else LiveEventClaimStatus.ALREADY_CLAIMED
    }

    @Synchronized
    fun recoverPendingRewardClaims(): List<String> {
        val errors = mutableListOf<String>()
        snapshot.pendingRewardEventIds.toList().forEach { eventId ->
            val definition = definitionsById[eventId] ?: return@forEach
            try {
                coinWallet.awardLiveEventReward(definition.rewardCoins, walletOperationId(eventId))
                persist(snapshot.copy(
                    pendingRewardEventIds = snapshot.pendingRewardEventIds - eventId,
                    claimedEventIds = snapshot.claimedEventIds + eventId
                ))
            } catch (_: ArithmeticException) {
                persist(snapshot.copy(pendingRewardEventIds = snapshot.pendingRewardEventIds - eventId))
                errors += "Could not finish reward claim for '$eventId': coin balance limit reached."
            } catch (failure: RuntimeException) {
                errors += "Could not finish reward claim for '$eventId': ${failure.message ?: "wallet error"}"
            }
        }
        return errors
    }

    @Synchronized
    fun clockRollbackDetected(): Boolean = snapshot.clockRollbackDetected

    private fun view(definition: LiveEventDefinition, now: Long): LiveEventView {
        val objectiveProgress = objectives(definition)
        val eventStatus = when {
            objectiveProgress.all { it.complete } -> LiveEventStatus.COMPLETED
            !definition.enabled -> LiveEventStatus.UNAVAILABLE
            now < definition.startUtcMillis -> LiveEventStatus.UPCOMING
            now < definition.endUtcMillis -> LiveEventStatus.ACTIVE
            else -> LiveEventStatus.EXPIRED
        }
        val eventRecords = snapshot.levelRecords[definition.id].orEmpty()
        val completedRecords = definition.levelIds.mapNotNull(eventRecords::get)
        val complete = objectiveProgress.all { it.complete }
        return LiveEventView(
            definition = definition,
            status = eventStatus,
            completedLevelCount = eventRecords.keys.count { it in definition.levelIds },
            completedLevelIds = eventRecords.keys.filterTo(mutableSetOf()) { it in definition.levelIds },
            objectives = objectiveProgress,
            rewardClaimed = definition.id in snapshot.claimedEventIds,
            canClaimReward = complete && definition.id !in snapshot.claimedEventIds,
            remainingMillis = when {
                now < definition.startUtcMillis -> definition.startUtcMillis - now
                now < definition.endUtcMillis -> definition.endUtcMillis - now
                else -> 0L
            },
            clockRollbackDetected = snapshot.clockRollbackDetected,
            earnedStars = completedRecords.sumOf(LiveEventLevelRecord::bestStars),
            availableStars = definition.levelIds.size * 3
        )
    }

    private fun objectives(definition: LiveEventDefinition): List<LiveEventObjectiveProgress> {
        val records = snapshot.levelRecords[definition.id].orEmpty()
        val completionOrder = snapshot.completionLog
            .asSequence()
            .filter { it.eventId == definition.id }
            .map(LiveEventCompletionRecord::levelId)
            .toList()
        return definition.objectives.map { objective ->
            val (progress, target) = when (objective) {
                is LiveEventObjective.CompleteLevels ->
                    records.keys.count { it in definition.levelIds } to objective.target
                is LiveEventObjective.CompleteLevel ->
                    (if (objective.levelId in records) 1 else 0) to 1
                is LiveEventObjective.CompleteLevelWithinMoves ->
                    (if ((records[objective.levelId]?.bestMoves ?: Int.MAX_VALUE) <= objective.targetMoves) 1 else 0) to 1
                is LiveEventObjective.EarnStars ->
                    records.values.sumOf(LiveEventLevelRecord::bestStars).coerceAtMost(objective.target) to objective.target
                is LiveEventObjective.CompleteSequence ->
                    sequenceProgress(completionOrder, objective.levelIds) to objective.levelIds.size
            }
            LiveEventObjectiveProgress(
                id = objective.id,
                description = objective.description,
                progress = progress,
                target = target,
                complete = progress >= target
            )
        }
    }

    private fun sequenceProgress(completionOrder: List<String>, sequence: List<String>): Int {
        var index = 0
        completionOrder.forEach { levelId ->
            if (levelId == sequence[index]) {
                index++
                if (index == sequence.size) return index
            }
        }
        return index
    }

    private fun status(definition: LiveEventDefinition, now: Long): LiveEventStatus {
        val complete = objectives(definition).all(LiveEventObjectiveProgress::complete)
        return when {
            complete -> LiveEventStatus.COMPLETED
            !definition.enabled -> LiveEventStatus.UNAVAILABLE
            now < definition.startUtcMillis -> LiveEventStatus.UPCOMING
            now < definition.endUtcMillis -> LiveEventStatus.ACTIVE
            else -> LiveEventStatus.EXPIRED
        }
    }

    private fun observeTime(): Long {
        val rawNow = clock.nowUtcMillis()
        require(rawNow >= 0L) { "Live-event clock returned a negative UTC timestamp." }
        val previous = snapshot.lastObservedEpochMillis
        val effectiveNow = maxOf(rawNow, previous ?: rawNow)
        val rollback = snapshot.clockRollbackDetected || (previous != null && rawNow < previous)
        val crossedScheduleBoundary = previous != null && definitionsById.values.any { definition ->
            status(definition, previous) != status(definition, effectiveNow)
        }
        if (
            previous == null ||
            effectiveNow - previous >= CLOCK_CHECKPOINT_INTERVAL_MS ||
            rollback != snapshot.clockRollbackDetected ||
            crossedScheduleBoundary
        ) {
            persist(snapshot.copy(
                lastObservedEpochMillis = effectiveNow,
                clockRollbackDetected = rollback
            ))
        }
        return effectiveNow
    }

    private fun sanitizeSnapshot(value: LiveEventSnapshot): LiveEventSnapshot {
        val validRecords = value.levelRecords.mapNotNull { (eventId, records) ->
            val event = definitionsById[eventId] ?: return@mapNotNull null
            val filtered = records.filter { (levelId, record) ->
                levelId in event.levelIds &&
                    record.bestMoves > 0 &&
                    record.bestStars in 1..3 &&
                    record.completedAtUtcMillis >= 0L
            }
            eventId to filtered
        }.toMap()
        val validLog = value.completionLog.filter { record ->
            definitionsById[record.eventId]?.levelIds?.contains(record.levelId) == true &&
                record.completionId.isWalletIdentifier() &&
                record.moves > 0 &&
                record.stars in 1..3 &&
                record.completedAtUtcMillis >= 0L
        }.takeLast(MAX_COMPLETION_LOG_ENTRIES)
        val validProcessed = value.processedCompletionIds.filterTo(mutableSetOf()) { (eventId, completionId) ->
            eventId.isWalletIdentifier() && completionId.isWalletIdentifier()
        }
        val validClaims = value.claimedEventIds.filterTo(mutableSetOf(), String::isWalletIdentifier)
        val validPending = value.pendingRewardEventIds.filterTo(mutableSetOf(), String::isWalletIdentifier)
        val validTime = value.lastObservedEpochMillis?.takeIf { it >= 0L }
        return value.copy(
            version = CURRENT_VERSION,
            levelRecords = validRecords,
            completionLog = validLog,
            processedCompletionIds = validProcessed,
            claimedEventIds = validClaims,
            pendingRewardEventIds = validPending,
            lastObservedEpochMillis = validTime
        )
    }

    private fun persist(updated: LiveEventSnapshot) {
        store.save(updated)
        snapshot = updated
    }

    private fun walletOperationId(eventId: String): String = "live-event-$eventId-reward"

    companion object {
        const val CURRENT_VERSION = 1
        private const val MAX_COMPLETION_LOG_ENTRIES = 4096
        private const val CLOCK_CHECKPOINT_INTERVAL_MS = 60_000L
    }
}

fun formatLiveEventUtc(epochMillis: Long): String {
    val format = SimpleDateFormat("MMM d, yyyy HH:mm 'UTC'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return format.format(Date(epochMillis))
}

fun formatLiveEventDuration(durationMillis: Long): String {
    val totalMinutes = (durationMillis.coerceAtLeast(0L) / 60_000L)
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "${days}D ${hours}H"
        totalMinutes >= 60 -> "${totalMinutes / 60}H ${minutes}M"
        else -> "${minutes}M"
    }
}

private fun JsonValue.requiredObject(name: String): JsonValue =
    get(name)?.takeIf(JsonValue::isObject) ?: throw IllegalArgumentException("Missing object '$name'.")

private fun JsonValue.requiredArray(name: String): List<JsonValue> {
    val value = get(name)?.takeIf(JsonValue::isArray)
        ?: throw IllegalArgumentException("Missing array '$name'.")
    return value.map { it }
}

private fun JsonValue.requiredString(name: String): String =
    get(name)?.takeIf(JsonValue::isString)?.asString()
        ?: throw IllegalArgumentException("Missing string '$name'.")

private fun JsonValue.requiredInt(name: String): Int =
    get(name)?.takeIf(JsonValue::isNumber)?.asInt()
        ?: throw IllegalArgumentException("Missing integer '$name'.")
