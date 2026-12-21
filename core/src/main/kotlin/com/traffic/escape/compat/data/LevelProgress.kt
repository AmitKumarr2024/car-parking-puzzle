package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

internal const val PROGRESS_PREFERENCES_NAME = "gridshift-progress"
internal const val PROGRESS_COIN_BALANCE_KEY = "coins"

interface LevelProgressStore {
    fun stars(levelId: String): Int
    fun saveStars(levelId: String, stars: Int)
    fun bestTimeMillis(levelId: String): Long
    fun saveBestTimeMillis(levelId: String, timeMillis: Long)
    fun bestMoves(levelId: String): Int
    fun saveBestMoves(levelId: String, moves: Int)
    fun currentLevelId(): String?
    fun saveCurrentLevelId(levelId: String)
    fun coinBalance(): Int
    fun saveCoinBalance(balance: Int)
    fun hasSeenPackUnlockCelebration(packId: String): Boolean
    fun savePackUnlockCelebrationSeen(packId: String)
}

class PreferencesLevelProgressStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PROGRESS_PREFERENCES_NAME)
) : LevelProgressStore {
    init {
        migrateAndRecover()
    }

    override fun stars(levelId: String): Int =
        preferences.getInteger(starsKey(levelId), 0).coerceIn(0, MAX_STARS)

    override fun saveStars(levelId: String, stars: Int) {
        require(stars in 0..MAX_STARS)
        preferences.putInteger(starsKey(levelId), stars)
        preferences.flush()
    }

    override fun bestTimeMillis(levelId: String): Long =
        preferences.getLong(bestTimeKey(levelId), 0L).coerceAtLeast(0L)

    override fun saveBestTimeMillis(levelId: String, timeMillis: Long) {
        require(timeMillis > 0L)
        preferences.putLong(bestTimeKey(levelId), timeMillis)
        preferences.flush()
    }

    override fun bestMoves(levelId: String): Int =
        preferences.getInteger(bestMovesKey(levelId), 0).coerceAtLeast(0)

    override fun saveBestMoves(levelId: String, moves: Int) {
        require(moves > 0)
        preferences.putInteger(bestMovesKey(levelId), moves)
        preferences.flush()
    }

    override fun currentLevelId(): String? =
        preferences.getString(CURRENT_LEVEL_KEY).takeIf(String::isNotBlank)

    override fun saveCurrentLevelId(levelId: String) {
        require(levelId.isNotBlank())
        preferences.putString(CURRENT_LEVEL_KEY, levelId)
        preferences.flush()
    }

    override fun coinBalance(): Int =
        preferences.getInteger(PROGRESS_COIN_BALANCE_KEY, 0).coerceAtLeast(0)

    override fun saveCoinBalance(balance: Int) {
        require(balance >= 0)
        preferences.putInteger(PROGRESS_COIN_BALANCE_KEY, balance)
        preferences.flush()
    }

    override fun hasSeenPackUnlockCelebration(packId: String): Boolean =
        preferences.getBoolean(packUnlockCelebrationKey(packId), false)

    override fun savePackUnlockCelebrationSeen(packId: String) {
        require(packId.isNotBlank())
        preferences.putBoolean(packUnlockCelebrationKey(packId), true)
        preferences.flush()
    }

    private fun starsKey(levelId: String) = "stars.$levelId"
    private fun bestTimeKey(levelId: String) = "best-time.$levelId"
    private fun bestMovesKey(levelId: String) = "best-moves.$levelId"
    private fun packUnlockCelebrationKey(packId: String) = "pack-unlock-celebrated.$packId"

    private fun migrateAndRecover() {
        val savedValues = preferences.get()
        val rawVersion = savedValues[SAVE_VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= LEGACY_SAVE_VERSION }
            ?: LEGACY_SAVE_VERSION
        check(version <= CURRENT_SAVE_VERSION) {
            "Progress save version $version is newer than supported version $CURRENT_SAVE_VERSION."
        }

        var changed = rawVersion != version || version != CURRENT_SAVE_VERSION
        savedValues.forEach { (key, value) ->
            when {
                key.startsWith(STARS_PREFIX) ->
                    changed = normalizeInteger(key, value, 0, MAX_STARS) || changed
                key.startsWith(BEST_MOVES_PREFIX) ->
                    changed = normalizePositiveInteger(key, value) || changed
                key.startsWith(BEST_TIME_PREFIX) ->
                    changed = normalizeLong(key, value) || changed
                key.startsWith(PACK_UNLOCK_CELEBRATED_PREFIX) && value !is Boolean -> {
                    preferences.remove(key)
                    changed = true
                }
            }
        }

        val rawCurrentLevel = savedValues[CURRENT_LEVEL_KEY]
        if (rawCurrentLevel != null && (rawCurrentLevel !is String || rawCurrentLevel.isBlank())) {
            preferences.remove(CURRENT_LEVEL_KEY)
            changed = true
        }

        val rawCoins = savedValues[PROGRESS_COIN_BALANCE_KEY]
        when (rawCoins) {
            null -> Unit
            is Int -> if (rawCoins < 0) {
                preferences.putInteger(PROGRESS_COIN_BALANCE_KEY, 0)
                changed = true
            }
            else -> {
                preferences.remove(PROGRESS_COIN_BALANCE_KEY)
                changed = true
            }
        }

        if (rawVersion != version) preferences.remove(SAVE_VERSION_KEY)
        if (version != CURRENT_SAVE_VERSION || rawVersion != version) {
            preferences.putInteger(SAVE_VERSION_KEY, CURRENT_SAVE_VERSION)
            changed = true
        }
        if (changed) preferences.flush()
    }

    private fun normalizeInteger(key: String, rawValue: Any?, minimum: Int, maximum: Int): Boolean {
        val value = rawValue as? Int
        if (value == null) {
            preferences.remove(key)
            return true
        }
        val normalized = value.coerceIn(minimum, maximum)
        if (normalized != value) preferences.putInteger(key, normalized)
        return normalized != value
    }

    private fun normalizeLong(key: String, rawValue: Any?): Boolean {
        val value = rawValue as? Long
        if (value == null || value <= 0L) {
            preferences.remove(key)
            return true
        }
        return false
    }

    private fun normalizePositiveInteger(key: String, rawValue: Any?): Boolean {
        val value = rawValue as? Int
        if (value == null || value <= 0) {
            preferences.remove(key)
            return true
        }
        return false
    }

    private companion object {
        const val SAVE_VERSION_KEY = "save-version"
        const val LEGACY_SAVE_VERSION = 0
        const val CURRENT_SAVE_VERSION = 1
        const val STARS_PREFIX = "stars."
        const val BEST_TIME_PREFIX = "best-time."
        const val BEST_MOVES_PREFIX = "best-moves."
        const val PACK_UNLOCK_CELEBRATED_PREFIX = "pack-unlock-celebrated."
        const val CURRENT_LEVEL_KEY = "current-level"
        const val MAX_STARS = 3
    }
}

class LevelProgressRepository(private val store: LevelProgressStore) {
    fun stars(levelId: String): Int = store.stars(levelId).coerceIn(0, MAX_STARS)
    fun bestTimeMillis(levelId: String): Long = store.bestTimeMillis(levelId)
    fun bestMoves(levelId: String): Int = store.bestMoves(levelId).coerceAtLeast(0)

    fun coinBalance(): Int = store.coinBalance().coerceAtLeast(0)

    fun addCoins(amount: Int): Int {
        require(amount > 0) { "A coin reward must be positive." }
        val updatedBalance = Math.addExact(coinBalance(), amount)
        store.saveCoinBalance(updatedBalance)
        return updatedBalance
    }

    fun recordCompletion(levelId: String, stars: Int): Boolean {
        require(levelId.isNotBlank())
        require(stars in 1..MAX_STARS)
        val firstCompletion = store.stars(levelId) == 0
        store.saveStars(levelId, maxOf(stars, store.stars(levelId)))
        return firstCompletion
    }

    fun recordBestTime(levelId: String, timeMillis: Long): Long {
        require(levelId.isNotBlank())
        require(timeMillis > 0L)
        val previous = store.bestTimeMillis(levelId)
        val best = if (previous == 0L) timeMillis else minOf(previous, timeMillis)
        store.saveBestTimeMillis(levelId, best)
        return best
    }

    fun recordBestMoves(levelId: String, moves: Int): Int {
        require(levelId.isNotBlank())
        require(moves > 0)
        val previous = store.bestMoves(levelId)
        val best = if (previous <= 0) moves else minOf(previous, moves)
        store.saveBestMoves(levelId, best)
        return best
    }

    fun isUnlocked(levelIds: List<String>, index: Int): Boolean =
        levelIds.getOrNull(index)?.let { isLevelUnlocked(it, levelIds) } ?: false

    fun isLevelUnlocked(levelId: String, levelIds: List<String>): Boolean {
        if (levelId !in levelIds) return false
        val levelNumber = LevelPackCatalog.levelNumber(levelId) ?: return false
        val pack = LevelPackCatalog.packForLevel(levelNumber) ?: return false
        return pack.requiredCompletedThrough?.let { milestone ->
            hasCompletedRange(levelIds, 1..milestone)
        } ?: true
    }

    fun packProgress(levelIds: List<String>): List<LevelPackProgress> =
        LevelPackCatalog.packs.map { pack ->
            val unlocked = pack.requiredCompletedThrough?.let { milestone ->
                hasCompletedRange(levelIds, 1..milestone)
            } ?: true
            LevelPackProgress(
                pack = pack,
                unlocked = unlocked,
                completedCount = completedCount(levelIds, pack.firstLevel..pack.lastLevel),
                progressTotal = pack.levelCount
            )
        }

    fun recommendedLevelId(levelIds: List<String>): String? =
        levelIds.sortedBy { LevelPackCatalog.levelNumber(it) ?: Int.MAX_VALUE }
            .firstOrNull { isLevelUnlocked(it, levelIds) && stars(it) == 0 }

    fun claimPackUnlockCelebration(
        levelIds: List<String>,
        newlyCompletedLevelId: String,
        completionWasNew: Boolean
    ): LevelPack? {
        if (!completionWasNew) return null
        val levelNumber = LevelPackCatalog.levelNumber(newlyCompletedLevelId) ?: return null
        val pack = LevelPackCatalog.packs.firstOrNull {
            it.requiredCompletedThrough == levelNumber
        } ?: return null
        if (!isLevelUnlocked("level-${pack.firstLevel}", levelIds)) return null
        if (store.hasSeenPackUnlockCelebration(pack.id)) return null
        store.savePackUnlockCelebrationSeen(pack.id)
        return pack
    }

    fun claimPackFiveUnlockCelebrationForExistingPlayers(levelIds: List<String>): LevelPack? {
        val pack = LevelPackCatalog.packs.firstOrNull { it.number == EXISTING_PLAYERS_PACK_NUMBER }
            ?: return null
        if (!isLevelUnlocked("level-${pack.firstLevel}", levelIds)) return null
        if (store.hasSeenPackUnlockCelebration(pack.id)) return null
        store.savePackUnlockCelebrationSeen(pack.id)
        return pack
    }

    private fun hasCompletedRange(levelIds: List<String>, range: IntRange): Boolean =
        range.all { levelNumber ->
            val levelId = "level-$levelNumber"
            levelId in levelIds && stars(levelId) > 0
        }

    private fun completedCount(levelIds: List<String>, range: IntRange): Int =
        range.count { levelNumber ->
            val levelId = "level-$levelNumber"
            levelId in levelIds && stars(levelId) > 0
        }

    fun currentLevelId(): String? = store.currentLevelId()

    fun selectLevel(levelId: String) {
        require(levelId.isNotBlank())
        store.saveCurrentLevelId(levelId)
    }

    companion object {
        private const val EXISTING_PLAYERS_PACK_NUMBER = 5

        fun starsForMoves(moves: Int, optimalMoves: Int): Int {
            require(moves > 0) { "A completed level must contain at least one move." }
            require(optimalMoves > 0) { "An optimal solution must contain at least one move." }
            require(moves >= optimalMoves) { "A completed level cannot beat its validated move optimum." }
            return when {
                moves <= optimalMoves -> 3
                moves <= optimalMoves + 2 -> 2
                else -> 1
            }
        }

        private const val MAX_STARS = 3
    }
}
