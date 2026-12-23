package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.CoinWalletSnapshot
import com.traffic.escape.compat.data.CoinWalletStore
import com.traffic.escape.compat.data.LiveEventAssetLoader
import com.traffic.escape.compat.data.LiveEventCatalog
import com.traffic.escape.compat.data.LiveEventClaimStatus
import com.traffic.escape.compat.data.LiveEventClock
import com.traffic.escape.compat.data.LiveEventCompletionStatus
import com.traffic.escape.compat.data.LiveEventDefinition
import com.traffic.escape.compat.data.LiveEventLevelRecord
import com.traffic.escape.compat.data.LiveEventRepository
import com.traffic.escape.compat.data.LiveEventSnapshot
import com.traffic.escape.compat.data.LiveEventStatus
import com.traffic.escape.compat.data.LiveEventStore
import com.traffic.escape.compat.data.PreferencesLiveEventStore
import com.traffic.escape.compat.data.CoinTransactionKind
import com.traffic.escape.compat.data.formatLiveEventDuration
import com.traffic.escape.compat.engine.BoardValidator
import com.traffic.escape.compat.data.LevelRepository
import com.traffic.escape.compat.model.BoardSize
import com.traffic.escape.compat.model.Exit
import com.traffic.escape.compat.model.ExitSide
import com.traffic.escape.compat.model.LevelDefinition
import com.traffic.escape.compat.model.LevelDifficulty
import com.traffic.escape.compat.model.Orientation
import com.traffic.escape.compat.model.PedestrianNavigationConfig
import com.traffic.escape.compat.model.Vehicle
import com.traffic.escape.compat.screens.liveEventsScreenLayout
import com.traffic.escape.compat.screens.LiveEventCategory
import com.traffic.escape.compat.screens.liveEventCategory
import com.traffic.escape.compat.solver.BfsSolver
import com.traffic.escape.compat.solver.SolverResult
import com.traffic.escape.compat.ui.UiAssetCatalog
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveEventsTest {
    @Test
    fun `catalog validates event references and parses the supported objective types`() {
        val result = catalog()
        val event = result.definitions.single()

        assertTrue(result.errors.isEmpty(), result.errors.joinToString("\n"))
        assertEquals(listOf("event-lane-a", "event-lane-b"), event.levelIds)
        assertEquals(5, event.objectives.size)
        assertEquals(50, event.rewardCoins)
        assertEquals("ui/live-events/winter-landscape.png", event.artworkAssetPath)
        assertEquals("32C9FF", event.themeAccentHex)
        assertEquals(setOf("event-lane-a", "event-lane-b"), result.levels.map { it.id }.toSet())
        assertEquals(emptyList(), catalog(invalidDate = true).definitions)
        assertTrue(catalog(invalidDate = true).errors.single().contains("startAtUtc"))
    }

    @Test
    fun `event presentation metadata rejects paths outside the event artwork directory`() {
        val result = LiveEventCatalog.load(
            configText = eventJson().replace(
                "ui/live-events/winter-landscape.png",
                "ui/live-events/../private.png"
            ),
            levels = listOf(eventLevel(LEVEL_A), eventLevel(LEVEL_B)),
            campaignLevelIds = setOf("level-1")
        )

        assertTrue(result.definitions.isEmpty())
        assertTrue(result.errors.single().contains("artworkAssetPath"))
    }

    @Test
    fun `event categories preserve schedule state for completed events`() {
        val active = repository(MutableClock(1_000L), MemoryEventStore()).events().single()

        assertEquals(LiveEventCategory.ACTIVE, liveEventCategory(active))
        assertEquals(
            LiveEventCategory.UPCOMING,
            liveEventCategory(active.copy(status = LiveEventStatus.UPCOMING))
        )
        assertEquals(
            LiveEventCategory.ACTIVE,
            liveEventCategory(active.copy(status = LiveEventStatus.COMPLETED, remainingMillis = 1L))
        )
        assertEquals(
            LiveEventCategory.EXPIRED,
            liveEventCategory(active.copy(status = LiveEventStatus.COMPLETED, remainingMillis = 0L))
        )
        assertEquals(
            LiveEventCategory.EXPIRED,
            liveEventCategory(active.copy(status = LiveEventStatus.UNAVAILABLE))
        )
    }

    @Test
    fun `live event presentation sprites are registered with their cleaned crop dimensions`() {
        val expected = mapOf(
            "live-events-header-badge" to (418 to 236),
            "live-events-active-status" to (190 to 65),
            "live-events-star-icon" to (84 to 92),
            "live-events-play-button" to (296 to 100)
        )

        expected.forEach { (id, dimensions) ->
            val sprite = UiAssetCatalog.sprite(id)
            assertEquals(dimensions.first, sprite.width)
            assertEquals(dimensions.second, sprite.height)
            assertTrue(sprite.path in UiAssetCatalog.assetPaths)
        }
    }

    @Test
    fun `event level uses the existing validator and BFS solver`() {
        val level = eventLevel("event-winter-lane-1")

        assertTrue(BoardValidator.validate(level).isValid)
        val solved = assertIs<SolverResult.Solved>(BfsSolver().solve(level))
        assertEquals(1, solved.solution.size)
        assertEquals(level.optimalMoveCount, solved.solution.size)
    }

    @Test
    fun `configured event and packaged event levels load through the production asset loader`() {
        val configFile = requireNotNull(javaClass.classLoader.getResource("events/live-events.json"))
        val levelFile = requireNotNull(javaClass.classLoader.getResource("events/levels/winter-lane-1.json"))
        val result = LiveEventAssetLoader.load(
            configFile = com.badlogic.gdx.files.FileHandle(File(configFile.toURI())),
            levelsDirectory = com.badlogic.gdx.files.FileHandle(File(levelFile.toURI()).parentFile),
            campaignLevelIds = setOf("level-1", "level-2")
        )

        assertTrue(result.errors.isEmpty(), result.errors.joinToString("\n"))
        assertEquals(listOf("winter-escape-2026"), result.definitions.map { it.id })
        val level = result.levels.single()
        assertEquals("event-winter-lane-1", level.id)
        assertEquals(1, assertIs<SolverResult.Solved>(BfsSolver().solve(level)).solution.size)
    }

    @Test
    fun `event schedule honors UTC start and end boundaries`() {
        val eventStore = MemoryEventStore()
        val clock = MutableClock(999L)
        val repository = repository(clock, eventStore)

        assertEquals(LiveEventStatus.UPCOMING, repository.events().single().status)
        assertEquals(null, repository.beginLevel(EVENT_ID, LEVEL_A))
        clock.now = 1_000L
        assertEquals(LiveEventStatus.ACTIVE, repository.events().single().status)
        assertNotNull(repository.beginLevel(EVENT_ID, LEVEL_A))
        clock.now = 1_999L
        assertEquals(LiveEventStatus.ACTIVE, repository.events().single().status)
        clock.now = 2_000L
        assertEquals(LiveEventStatus.EXPIRED, repository.events().single().status)
        assertEquals(null, repository.beginLevel(EVENT_ID, LEVEL_A))
    }

    @Test
    fun `clock rollback keeps the last observed UTC time after repository restart`() {
        val eventStore = MemoryEventStore(
            LiveEventSnapshot(lastObservedEpochMillis = 2_000L)
        )
        val first = repository(MutableClock(1_500L), eventStore)

        assertEquals(LiveEventStatus.EXPIRED, first.events().single().status)
        assertTrue(first.clockRollbackDetected())
        val restored = repository(MutableClock(1_100L), eventStore)
        assertEquals(LiveEventStatus.EXPIRED, restored.events().single().status)
        assertTrue(restored.clockRollbackDetected())
    }

    @Test
    fun `duplicate completions do not inflate objectives and rewards persist exactly once`() {
        val eventStore = MemoryEventStore()
        val walletStore = MemoryWalletStore()
        val clock = MutableClock(1_000L)
        val first = repository(clock, eventStore, walletStore)

        assertEquals(0, first.bestStars(EVENT_ID, LEVEL_B))
        val bRun = assertNotNull(first.beginLevel(EVENT_ID, LEVEL_B))
        assertEquals(
            LiveEventCompletionStatus.RECORDED,
            first.recordCompletion(bRun, "completion-b", moves = 4, stars = 2)
        )
        assertEquals(2, first.bestStars(EVENT_ID, LEVEL_B))
        assertEquals(
            LiveEventCompletionStatus.DUPLICATE,
            first.recordCompletion(bRun, "completion-b", moves = 1, stars = 3)
        )
        assertEquals(2, first.bestStars(EVENT_ID, LEVEL_B))
        complete(first, LEVEL_A, "completion-a", moves = 4, stars = 2)
        var view = first.events().single()
        assertEquals(2, view.completedLevelCount)
        assertEquals(4, view.earnedStars)
        assertEquals(6, view.availableStars)
        assertEquals(1, view.objectives.single { it.id == "complete-in-order" }.progress)
        assertEquals(false, view.canClaimReward)

        complete(first, LEVEL_A, "completion-a-retry", moves = 2, stars = 3)
        assertEquals(3, first.bestStars(EVENT_ID, LEVEL_A))
        complete(first, LEVEL_B, "completion-b-retry", moves = 3, stars = 2)
        view = first.events().single()
        assertEquals(LiveEventStatus.COMPLETED, view.status)
        assertEquals(5, view.earnedStars)
        assertTrue(view.objectives.all { it.complete })
        assertTrue(view.canClaimReward)

        val restored = repository(clock, eventStore, walletStore)
        assertEquals(LiveEventStatus.COMPLETED, restored.events().single().status)
        assertEquals(3, restored.bestStars(EVENT_ID, LEVEL_A))
        assertEquals(2, restored.bestStars(EVENT_ID, LEVEL_B))
        assertEquals(LiveEventClaimStatus.CLAIMED, restored.claimReward(EVENT_ID))
        assertEquals(LiveEventClaimStatus.ALREADY_CLAIMED, restored.claimReward(EVENT_ID))
        assertEquals(50, CoinWalletRepository(walletStore).balance)
        assertEquals(
            CoinTransactionKind.LIVE_EVENT_REWARD,
            CoinWalletRepository(walletStore).transactions.single().kind
        )
        assertTrue(CoinWalletRepository(walletStore).let { wallet ->
            walletStore.load().firstCompletionRewardedLevels.isEmpty() && wallet.balance == 50
        })
    }

    @Test
    fun `pending reward recovery is idempotent after a wallet save and event-store failure`() {
        val eventStore = MemoryEventStore()
        val walletStore = MemoryWalletStore()
        val clock = MutableClock(1_000L)
        val first = repository(clock, eventStore, walletStore)
        completeAllObjectives(first)
        eventStore.failOnSaveCall = eventStore.saveCalls + 2

        assertFailsWith<IllegalStateException> { first.claimReward(EVENT_ID) }
        assertEquals(50, CoinWalletRepository(walletStore).balance)
        val restored = repository(clock, eventStore, walletStore)
        assertTrue(restored.recoverPendingRewardClaims().isEmpty())
        assertEquals(50, CoinWalletRepository(walletStore).balance)
        assertEquals(true, restored.events().single().rewardClaimed)
    }

    @Test
    fun `coin balance overflow leaves reward unclaimed and never creates a negative balance`() {
        val eventStore = MemoryEventStore()
        val walletStore = MemoryWalletStore(Int.MAX_VALUE)
        val clock = MutableClock(1_000L)
        val repository = repository(clock, eventStore, walletStore)
        completeAllObjectives(repository)

        assertEquals(LiveEventClaimStatus.WALLET_BALANCE_LIMIT, repository.claimReward(EVENT_ID))
        assertEquals(Int.MAX_VALUE, CoinWalletRepository(walletStore).balance)
        assertTrue(eventStore.load().pendingRewardEventIds.isEmpty())
        assertEquals(false, repository.events().single().rewardClaimed)
    }

    @Test
    fun `an event level started before expiry can finish without interrupting gameplay`() {
        val clock = MutableClock(1_999L)
        val eventStore = MemoryEventStore()
        val repository = repository(clock, eventStore)
        val token = assertNotNull(repository.beginLevel(EVENT_ID, LEVEL_A))

        clock.now = 2_000L
        assertEquals(
            LiveEventCompletionStatus.RECORDED,
            repository.recordCompletion(token, "completion-after-expiry", moves = 1, stars = 3)
        )
        assertEquals(1, repository.events().single().completedLevelCount)
        assertEquals(LiveEventStatus.EXPIRED, repository.events().single().status)
        assertEquals(LiveEventClaimStatus.OBJECTIVES_INCOMPLETE, repository.claimReward(EVENT_ID))
    }

    @Test
    fun `persistence migration and corruption recovery preserve campaign preferences`() {
        val preferences = MemoryPreferences(
            mapOf(
                "live-events.version" to 0,
                "live-events.level-records" to "broken|event-lane|NaN|4|time",
                "stars.level-1" to 3
            )
        )
        val migrated = PreferencesLiveEventStore(preferences).load()

        assertEquals(LiveEventRepository.CURRENT_VERSION, migrated.version)
        assertTrue(migrated.levelRecords.isEmpty())
        assertEquals(3, preferences.getInteger("stars.level-1"))
        assertEquals(LiveEventRepository.CURRENT_VERSION, preferences.getInteger("live-events.version"))
        preferences.putInteger("live-events.version", LiveEventRepository.CURRENT_VERSION + 1)
        assertFailsWith<IllegalStateException> { PreferencesLiveEventStore(preferences).load() }
        assertEquals(3, preferences.getInteger("stars.level-1"))
    }

    @Test
    fun `event screen layouts fit portrait and landscape viewports`() {
        listOf(320f to 480f, 360f to 800f, 720f to 1600f, 1280f to 720f)
            .forEach { (width, height) ->
                val layout = liveEventsScreenLayout(
                    width,
                    height,
                    objectiveCount = 12,
                    hasEventPages = true
                )
                val allBounds = listOf(
                    layout.headerBadge,
                    layout.back,
                    layout.descriptionBanner,
                    layout.panel,
                    layout.statusBadge,
                    layout.artwork,
                    layout.progressBar,
                    layout.previousEvent,
                    layout.nextEvent,
                    layout.previousObjective,
                    layout.nextObjective,
                    layout.action,
                    layout.actionSprite
                ) + layout.tabs + layout.tabSprites + layout.tabIndicators +
                    layout.metrics.flatMap { listOf(it.card, it.icon) } +
                    layout.objectiveRows
                assertTrue(allBounds.all {
                    it.left >= 0f && it.bottom >= 0f && it.right <= width && it.top <= height
                }, "Event UI bounds exceed ${width}x$height.")
                assertTrue(layout.back.width >= 44f && layout.back.height >= 44f)
                assertTrue(layout.tabs.all { it.width >= 44f && it.height >= 44f })
                assertTrue(layout.action.width >= 44f && layout.action.height >= 44f)
                assertTrue(layout.actionSprite.left >= layout.action.left)
                assertTrue(layout.actionSprite.right <= layout.action.right)
                assertTrue(layout.actionSprite.bottom >= layout.action.bottom)
                assertTrue(layout.actionSprite.top <= layout.action.top)
                assertTrue(layout.descriptionBanner.bottom < layout.headerBadge.bottom)
                assertTrue(layout.tabs.last().top < layout.descriptionBanner.bottom)
                assertTrue(layout.panel.top < layout.tabs.first().bottom)
                assertTrue(layout.noticeY in layout.action.top..layout.panel.bottom)
                assertTrue(layout.footerY >= height * 0.05f)
                assertTrue(layout.objectiveRows.zipWithNext().all { (first, second) ->
                    first.top <= second.bottom
                }, "Objective rows overlap at ${width}x$height.")
            }
    }

    @Test
    fun `remaining duration uses bounded nonnegative values`() {
        assertEquals("1D 1H", formatLiveEventDuration(25 * 60 * 60 * 1_000L))
        assertEquals("2H 5M", formatLiveEventDuration(125 * 60 * 1_000L))
        assertEquals("0M", formatLiveEventDuration(-1L))
    }

    private fun complete(
        repository: LiveEventRepository,
        levelId: String,
        completionId: String,
        moves: Int,
        stars: Int
    ) {
        val token = assertNotNull(repository.beginLevel(EVENT_ID, levelId))
        assertEquals(
            LiveEventCompletionStatus.RECORDED,
            repository.recordCompletion(token, completionId, moves, stars)
        )
    }

    private fun completeAllObjectives(repository: LiveEventRepository) {
        complete(repository, LEVEL_B, "all-b-first", moves = 4, stars = 2)
        complete(repository, LEVEL_A, "all-a-first", moves = 4, stars = 2)
        complete(repository, LEVEL_A, "all-a-retry", moves = 2, stars = 3)
        complete(repository, LEVEL_B, "all-b-retry", moves = 3, stars = 2)
    }

    private fun repository(
        clock: MutableClock,
        eventStore: MemoryEventStore,
        walletStore: MemoryWalletStore = MemoryWalletStore()
    ) = LiveEventRepository(
        definitions = catalog().definitions,
        store = eventStore,
        clock = clock,
        coinWallet = CoinWalletRepository(walletStore)
    )

    private fun catalog(invalidDate: Boolean = false) = LiveEventCatalog.load(
        configText = eventJson(invalidDate),
        levels = listOf(eventLevel(LEVEL_A), eventLevel(LEVEL_B)),
        campaignLevelIds = setOf("level-1")
    )

    private fun eventJson(invalidDate: Boolean = false) = """
        {
          "schemaVersion": 1,
          "events": [{
            "id": "$EVENT_ID",
            "title": "Test Event",
            "description": "Complete the event levels.",
            "artworkAssetPath": "ui/live-events/winter-landscape.png",
            "themeAccentHex": "32C9FF",
            "startAtUtc": "${if (invalidDate) "not-a-date" else "1970-01-01T00:00:01Z"}",
            "endAtUtc": "1970-01-01T00:00:02Z",
            "enabled": true,
            "levelIds": ["$LEVEL_A", "$LEVEL_B"],
            "objectives": [
              {"id":"complete-two","type":"COMPLETE_LEVELS","target":2,"description":"Complete both levels"},
              {"id":"clear-first","type":"COMPLETE_LEVEL","levelId":"$LEVEL_A","description":"Clear the first level"},
              {"id":"move-target","type":"COMPLETE_LEVEL_WITHIN_MOVES","levelId":"$LEVEL_A","target":2,"description":"Clear in two moves"},
              {"id":"earn-stars","type":"EARN_STARS","target":4,"description":"Earn four stars"},
              {"id":"complete-in-order","type":"COMPLETE_SEQUENCE","levelIds":["$LEVEL_A","$LEVEL_B"],"description":"Complete the ordered sequence"}
            ],
            "reward": {"type":"COINS","amount":50}
          }]
        }
    """.trimIndent()

    private fun eventLevel(id: String) = LevelDefinition(
        id = id,
        title = id,
        board = BoardSize(6, 6),
        exits = listOf(Exit(ExitSide.RIGHT, 2)),
        targetVehicleId = "target",
        vehicles = listOf(
            Vehicle("target", Orientation.HORIZONTAL, 2, 2, 3, ExitSide.RIGHT)
        ),
        schemaVersion = 6,
        optimalMoveCount = 1,
        pedestrianNavigation = PedestrianNavigationConfig(
            populationLimit = 0,
            randomSeed = 1,
            minimumSpeedCellsPerSecond = 0.35f,
            maximumSpeedCellsPerSecond = 0.45f,
            spawnIntervalSeconds = 2.8f,
            walkableAreas = emptySet(),
            crossings = emptyList(),
            routes = emptyList()
        ),
        difficulty = LevelDifficulty.EASY
    )

    private class MutableClock(var now: Long) : LiveEventClock {
        override fun nowUtcMillis(): Long = now
    }

    private class MemoryEventStore(
        private var value: LiveEventSnapshot = LiveEventSnapshot()
    ) : LiveEventStore {
        var saveCalls: Int = 0
            private set
        var failOnSaveCall: Int? = null

        override fun load() = value
        override fun save(snapshot: LiveEventSnapshot) {
            saveCalls++
            if (saveCalls == failOnSaveCall) throw IllegalStateException("simulated event-store failure")
            value = snapshot
        }
    }

    private class MemoryWalletStore(balance: Int = 0) : CoinWalletStore {
        private var value = CoinWalletSnapshot(balance, emptySet(), emptyList(), emptyList())
        override fun load() = value
        override fun save(snapshot: CoinWalletSnapshot) {
            value = snapshot
        }
    }

    private class MemoryPreferences(initialValues: Map<String, Any>) : Preferences {
        private val values = initialValues.toMutableMap()

        override fun putBoolean(key: String, value: Boolean): Preferences = putValue(key, value)
        override fun putInteger(key: String, value: Int): Preferences = putValue(key, value)
        override fun putLong(key: String, value: Long): Preferences = putValue(key, value)
        override fun putFloat(key: String, value: Float): Preferences = putValue(key, value)
        override fun putString(key: String, value: String): Preferences = putValue(key, value)
        override fun put(values: MutableMap<String, *>): Preferences {
            values.forEach { (key, value) -> if (value != null) this.values[key] = value }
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

    private companion object {
        const val EVENT_ID = "test-live-event"
        const val LEVEL_A = "event-lane-a"
        const val LEVEL_B = "event-lane-b"
    }
}
