package com.traffic.escape.compat.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

enum class BoosterType {
    CLEAR_PATH,
    SLOW_MOTION
}

data class BoosterInventory(
    val clearPath: Int,
    val slowMotion: Int
) {
    init {
        require(clearPath in 0..MAX_BOOSTER_COUNT)
        require(slowMotion in 0..MAX_BOOSTER_COUNT)
    }

    fun count(type: BoosterType): Int = when (type) {
        BoosterType.CLEAR_PATH -> clearPath
        BoosterType.SLOW_MOTION -> slowMotion
    }

    internal fun withCount(type: BoosterType, count: Int): BoosterInventory =
        when (type) {
            BoosterType.CLEAR_PATH -> copy(clearPath = count)
            BoosterType.SLOW_MOTION -> copy(slowMotion = count)
        }

    companion object {
        const val STARTER_COUNT = 2
        const val MAX_BOOSTER_COUNT = 5
    }
}

interface BoosterInventoryStore {
    fun load(): BoosterInventory
    fun save(inventory: BoosterInventory)
}

class PreferencesBoosterInventoryStore(
    private val preferences: Preferences = Gdx.app.getPreferences(PREFERENCES_NAME)
) : BoosterInventoryStore {
    init {
        migrateAndRecover()
    }

    override fun load(): BoosterInventory = BoosterInventory(
        clearPath = preferences.getInteger(CLEAR_PATH_KEY, 0),
        slowMotion = preferences.getInteger(SLOW_MOTION_KEY, 0)
    )

    override fun save(inventory: BoosterInventory) {
        preferences.putInteger(CLEAR_PATH_KEY, inventory.clearPath)
        preferences.putInteger(SLOW_MOTION_KEY, inventory.slowMotion)
        preferences.putInteger(VERSION_KEY, CURRENT_VERSION)
        preferences.flush()
    }

    private fun migrateAndRecover() {
        val savedValues = preferences.get().toMap()
        val isFreshStore = savedValues.isEmpty()
        val rawVersion = savedValues[VERSION_KEY]
        val version = (rawVersion as? Int)?.takeIf { it >= LEGACY_VERSION } ?: LEGACY_VERSION
        check(version <= CURRENT_VERSION) {
            "Booster inventory version $version is newer than supported version $CURRENT_VERSION."
        }

        var changed = rawVersion != version || version != CURRENT_VERSION
        val clearPath = normalizeCount(savedValues[CLEAR_PATH_KEY], isFreshStore).also {
            if (savedValues[CLEAR_PATH_KEY] != it) changed = true
        }
        val slowMotion = normalizeCount(savedValues[SLOW_MOTION_KEY], isFreshStore).also {
            if (savedValues[SLOW_MOTION_KEY] != it) changed = true
        }

        if (changed) {
            preferences.putInteger(CLEAR_PATH_KEY, clearPath)
            preferences.putInteger(SLOW_MOTION_KEY, slowMotion)
            preferences.putInteger(VERSION_KEY, CURRENT_VERSION)
            preferences.flush()
        }
    }

    private fun normalizeCount(rawValue: Any?, isFreshStore: Boolean): Int = when {
        rawValue is Int -> rawValue.coerceIn(0, BoosterInventory.MAX_BOOSTER_COUNT)
        rawValue == null && isFreshStore -> BoosterInventory.STARTER_COUNT
        else -> 0
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-boosters"
        const val VERSION_KEY = "inventory-version"
        const val LEGACY_VERSION = 0
        const val CURRENT_VERSION = 1
        const val CLEAR_PATH_KEY = "clear-path"
        const val SLOW_MOTION_KEY = "slow-motion"
    }
}

class BoosterInventoryRepository(private val store: BoosterInventoryStore) {
    val inventory: BoosterInventory
        get() = store.load()

    fun count(type: BoosterType): Int = inventory.count(type)

    fun consume(type: BoosterType): Boolean {
        val current = inventory
        val count = current.count(type)
        if (count == 0) return false
        store.save(current.withCount(type, count - 1))
        return true
    }

    fun grant(type: BoosterType, amount: Int = 1): Int {
        require(amount > 0) { "A booster grant must be positive." }
        val current = inventory
        val count = current.count(type)
        val updated = (count.toLong() + amount).coerceAtMost(BoosterInventory.MAX_BOOSTER_COUNT.toLong()).toInt()
        store.save(current.withCount(type, updated))
        return updated - count
    }
}
