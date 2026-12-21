package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.BoosterInventory
import com.traffic.escape.compat.data.BoosterInventoryRepository
import com.traffic.escape.compat.data.BoosterType
import com.traffic.escape.compat.data.PreferencesBoosterInventoryStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BoosterInventoryTest {
    @Test
    fun `new local inventory grants starter charges and persists consumption`() {
        val preferences = MemoryPreferences()
        val store = PreferencesBoosterInventoryStore(preferences)
        assertEquals(BoosterInventory(2, 2), store.load())

        val repository = BoosterInventoryRepository(store)
        assertTrue(repository.consume(BoosterType.CLEAR_PATH))
        assertEquals(1, PreferencesBoosterInventoryStore(preferences).load().clearPath)
        assertEquals(2, PreferencesBoosterInventoryStore(preferences).load().slowMotion)
        assertTrue(repository.consume(BoosterType.CLEAR_PATH))
        assertFalse(repository.consume(BoosterType.CLEAR_PATH))
        assertEquals(0, PreferencesBoosterInventoryStore(preferences).load().clearPath)
    }

    @Test
    fun `partial and corrupt inventory data is repaired without restoring used charges`() {
        val preferences = MemoryPreferences(
            mapOf(
                "inventory-version" to 1,
                "clear-path" to 99,
                "slow-motion" to "corrupt"
            )
        )

        assertEquals(
            BoosterInventory(clearPath = BoosterInventory.MAX_BOOSTER_COUNT, slowMotion = 0),
            PreferencesBoosterInventoryStore(preferences).load()
        )
    }

    @Test
    fun `booster grants are capped and invalid grants are rejected`() {
        val repository = BoosterInventoryRepository(
            object : com.traffic.escape.compat.data.BoosterInventoryStore {
                private var saved = BoosterInventory(BoosterInventory.STARTER_COUNT, BoosterInventory.STARTER_COUNT)
                override fun load() = saved
                override fun save(inventory: BoosterInventory) {
                    saved = inventory
                }
            }
        )

        assertEquals(3, repository.grant(BoosterType.CLEAR_PATH, Int.MAX_VALUE))
        assertEquals(BoosterInventory.MAX_BOOSTER_COUNT, repository.count(BoosterType.CLEAR_PATH))
        assertFailsWith<IllegalArgumentException> { repository.grant(BoosterType.SLOW_MOTION, 0) }
    }

    private class MemoryPreferences(initialValues: Map<String, Any> = emptyMap()) : Preferences {
        private val values = initialValues.toMutableMap()

        override fun putBoolean(key: String, value: Boolean): Preferences = putValue(key, value)
        override fun putInteger(key: String, value: Int): Preferences = putValue(key, value)
        override fun putLong(key: String, value: Long): Preferences = putValue(key, value)
        override fun putFloat(key: String, value: Float): Preferences = putValue(key, value)
        override fun putString(key: String, value: String): Preferences = putValue(key, value)
        override fun put(values: MutableMap<String, *>): Preferences {
            values.forEach { (key, value) ->
                if (value != null) this.values[key] = value
            }
            return this
        }

        override fun getBoolean(key: String): Boolean = getBoolean(key, false)
        override fun getInteger(key: String): Int = getInteger(key, 0)
        override fun getLong(key: String): Long = getLong(key, 0L)
        override fun getFloat(key: String): Float = getFloat(key, 0f)
        override fun getString(key: String): String = getString(key, "")
        override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun getInteger(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getString(key: String, defValue: String): String = values[key] as? String ?: defValue
        override fun get(): MutableMap<String, *> = values.toMutableMap()
        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun clear() = values.clear()
        override fun remove(key: String) {
            values.remove(key)
        }

        override fun flush() = Unit

        private fun putValue(key: String, value: Any): Preferences {
            values[key] = value
            return this
        }
    }
}
