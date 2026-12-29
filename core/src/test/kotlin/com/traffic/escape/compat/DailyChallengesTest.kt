package com.traffic.escape.compat

import com.badlogic.gdx.Preferences
import com.traffic.escape.compat.ads.RewardedAdCallbackGate
import com.traffic.escape.compat.ads.RewardedAdAvailability
import com.traffic.escape.compat.ads.RewardedAdResult
import com.traffic.escape.compat.ads.UnavailableDailyRewardAdsGateway
import com.traffic.escape.compat.data.CoinTransactionKind
import com.traffic.escape.compat.data.CoinWalletRepository
import com.traffic.escape.compat.data.DailyAdBonusStatus
import com.traffic.escape.compat.data.DailyChallengeRepository
import com.traffic.escape.compat.data.levelRunVehicleExitEventId
import com.traffic.escape.compat.data.DailyChallengeDefinition
import com.traffic.escape.compat.data.DailyChallengeProgress
import com.traffic.escape.compat.data.DailyChallengeType
import com.traffic.escape.compat.data.DailyClock
import com.traffic.escape.compat.data.DailyClaimStatus
import com.traffic.escape.compat.data.PreferencesBoosterInventoryStore
import com.traffic.escape.compat.data.PreferencesCoinWalletStore
import com.traffic.escape.compat.data.PreferencesDailyChallengeStore
import com.traffic.escape.compat.data.PreferencesLevelProgressStore
import com.traffic.escape.compat.data.LevelProgressRepository
import com.traffic.escape.compat.data.BoosterInventoryRepository
import com.traffic.escape.compat.screens.DailyChallengeClaimVisualState
import com.traffic.escape.compat.screens.DailyStreakMilestoneVisualState
import com.traffic.escape.compat.screens.dailyStreakMilestoneVisualState
import com.traffic.escape.compat.screens.dailyChallengeRowDisplay
import com.traffic.escape.compat.screens.dailyChallengeTitleText
import com.traffic.escape.compat.screens.dailyChallengeScreenLayout
import com.traffic.escape.compat.screens.dailyAdBonusButtonLabel
import com.traffic.escape.compat.screens.wrapDailyChallengeText
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DailyChallengesTest {
    @Test
    fun `first claim requires completion and awards once through wallet`() {
        val clock = ManualDailyClock("2025-01-01")
        val preferences = MemoryPreferences()
        val repository = createRepository(clock, preferences)

        assertEquals(
            DailyClaimStatus.OBJECTIVE_INCOMPLETE,
            repository.claim("daily-levels").status
        )
        assertTrue(repository.recordLevelCompletion("run-1-complete", 30_000L, true))
        assertFalse(repository.recordLevelCompletion("run-1-complete", 30_000L, true))
        val claim = repository.claim("daily-levels")
        assertEquals(DailyClaimStatus.CLAIMED, claim.status)
        assertEquals(5, claim.streakCoinsAwarded)
        assertEquals(listOf(1), claim.streakMilestonesAwarded)
        assertEquals(DailyClaimStatus.ALREADY_CLAIMED, repository.claim("daily-levels").status)

        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        assertEquals(25, wallet.balance)
        assertEquals(CoinTransactionKind.DAILY_CHALLENGE_REWARD, wallet.transactions.first().kind)
        assertEquals(CoinTransactionKind.DAILY_CHALLENGE_REWARD, wallet.transactions.last().kind)
    }

    @Test
    fun `consecutive claims extend streak and missed calendar day resets it`() {
        val clock = ManualDailyClock("2025-01-01")
        val repository = createRepository(clock)

        completeAndClaimLevels(repository, "day-1")
        assertEquals(1, repository.today().streakCount)

        clock.advanceDays(1)
        completeAndClaimLevels(repository, "day-2")
        assertEquals(2, repository.today().streakCount)

        clock.advanceDays(2)
        assertEquals(0, repository.today().streakCount)
        completeAndClaimLevels(repository, "day-4")
        assertEquals(1, repository.today().streakCount)
    }

    @Test
    fun `date boundary resets daily progress`() {
        val clock = ManualDailyClock("2025-01-03", 23, 59, 59)
        val repository = createRepository(clock)
        repository.recordLevelCompletion("before-midnight", 20_000L, true)
        assertEquals(1, progress(repository, "daily-levels"))

        clock.advanceMillis(2_000L)
        val nextDay = repository.today()

        assertEquals("2025-01-04", nextDay.localDate)
        assertEquals(0, progress(nextDay, "daily-levels"))
    }

    @Test
    fun `timezone change follows the new local calendar date without rollback`() {
        val clock = ManualDailyClock("2025-06-02", 1, 0, 0)
        val repository = createRepository(clock)
        assertEquals("2025-06-02", repository.today().localDate)

        clock.setTimeZone("America/Los_Angeles")
        val changedZone = repository.today()

        assertEquals("2025-06-01", changedZone.localDate)
        assertFalse(changedZone.clockRollbackDetected)
    }

    @Test
    fun `clock rollback holds the last observed local date`() {
        val clock = ManualDailyClock("2025-03-05", 12)
        val repository = createRepository(clock)
        val observedDate = repository.today().localDate
        clock.setDate("2025-03-03", 12)

        val afterRollback = repository.today()

        assertEquals(observedDate, afterRollback.localDate)
        assertTrue(afterRollback.clockRollbackDetected)
    }

    @Test
    fun `progress claims streak and wallet survive app restart`() {
        val clock = ManualDailyClock("2025-04-10")
        val preferences = MemoryPreferences()
        val firstRun = createRepository(clock, preferences)
        firstRun.recordLevelCompletion("persisted-level-event", 40_000L, true)
        firstRun.recordVehicleExit("persisted-exit-event")
        val firstClaim = firstRun.claim("daily-levels")

        val restored = createRepository(clock, preferences)
        val day = restored.today()

        assertTrue(day.challenges.first { it.definition.id == "daily-levels" }.claimed)
        assertEquals(1, day.streakCount)
        assertEquals(setOf(1), day.claimedStreakMilestoneDays)
        assertEquals(1, progress(day, "daily-levels"))
        assertFalse(restored.recordLevelCompletion("persisted-level-event", 40_000L, true))
        val repeatedClaim = restored.claim("daily-levels")
        assertEquals(DailyClaimStatus.ALREADY_CLAIMED, repeatedClaim.status)
        assertEquals(0, repeatedClaim.streakCoinsAwarded)
        assertEquals(5, firstClaim.streakCoinsAwarded)
        assertEquals(25, CoinWalletRepository(PreferencesCoinWalletStore(preferences)).balance)
    }

    @Test
    fun `streak milestones pay configured amounts once and persist through the full week`() {
        val clock = ManualDailyClock("2025-04-20")
        val preferences = MemoryPreferences()
        val repository = createRepository(clock, preferences)
        val expectedRewards = mapOf(1 to 5, 3 to 15, 5 to 25, 7 to 50)

        for (day in 1..7) {
            val eventId = "milestone-day-$day"
            repository.recordLevelCompletion("$eventId-complete", 30_000L, true)
            val result = repository.claim("daily-levels")

            assertEquals(DailyClaimStatus.CLAIMED, result.status)
            assertEquals(expectedRewards[day] ?: 0, result.streakCoinsAwarded)
            assertEquals(expectedRewards[day]?.let { listOf(day) } ?: emptyList(), result.streakMilestonesAwarded)
            clock.advanceDays(1)
        }

        val restored = createRepository(clock, preferences)
        assertEquals(7, restored.today().streakCount)
        assertEquals(setOf(1, 3, 5, 7), restored.today().claimedStreakMilestoneDays)
        assertEquals(
            95,
            CoinWalletRepository(PreferencesCoinWalletStore(preferences)).transactions
                .filter { it.referenceId.startsWith("streak-") }
                .sumOf { it.delta }
        )
    }

    @Test
    fun `a genuinely new streak cycle can earn each milestone again`() {
        val clock = ManualDailyClock("2025-04-30")
        val preferences = MemoryPreferences()
        val repository = createRepository(clock, preferences)

        repository.recordLevelCompletion("cycle-one-complete", 30_000L, true)
        assertEquals(5, repository.claim("daily-levels").streakCoinsAwarded)
        assertEquals(0, repository.claim("daily-levels").streakCoinsAwarded)

        clock.advanceDays(2)
        assertEquals(0, repository.today().streakCount)
        repository.recordLevelCompletion("cycle-two-complete", 30_000L, true)
        val secondCycle = repository.claim("daily-levels")

        assertEquals(1, repository.today().streakCount)
        assertEquals(5, secondCycle.streakCoinsAwarded)
        assertEquals(1, secondCycle.streakMilestonesAwarded.single())
        assertEquals(
            10,
            CoinWalletRepository(PreferencesCoinWalletStore(preferences)).transactions
                .filter { it.referenceId.endsWith("-1") && it.referenceId.startsWith("streak-") }
                .sumOf { it.delta }
        )
    }

    @Test
    fun `time and clean run objectives require qualifying completion events`() {
        val repository = createRepository(ManualDailyClock("2025-05-01"))

        repository.recordLevelCompletion("slow-obstructed", 90_001L, false)
        assertEquals(0, progress(repository, "daily-speed"))
        assertEquals(0, progress(repository, "daily-clear-run"))
        repository.recordLevelCompletion("fast-obstructed", 90_000L, false)

        assertEquals(1, progress(repository, "daily-speed"))
        assertEquals(0, progress(repository, "daily-clear-run"))
        repository.recordLevelCompletion("fast-clean", 60_000L, true)
        assertEquals(1, progress(repository, "daily-clear-run"))
    }

    @Test
    fun `vehicle exits count only unique authoritative event ids`() {
        val repository = createRepository(ManualDailyClock("2025-05-02"))

        repeat(5) { index ->
            repository.recordVehicleExit(levelRunVehicleExitEventId("run-$index", "vehicle-1"))
        }
        assertFalse(repository.recordVehicleExit(levelRunVehicleExitEventId("run-0", "vehicle-1")))

        assertEquals(5, progress(repository, "daily-vehicles"))
    }

    @Test
    fun `ad bonus requires a claimed objective and is limited to one per day`() {
        val preferences = MemoryPreferences()
        val repository = createRepository(ManualDailyClock("2025-05-03"), preferences)
        assertFalse(repository.canClaimAdBonus())
        assertEquals(DailyAdBonusStatus.CHALLENGE_NOT_CLAIMED, repository.claimAdBonus())

        repository.recordLevelCompletion("ad-test-complete", 10_000L, true)
        repository.claim("daily-levels")
        assertTrue(repository.canClaimAdBonus())
        assertEquals(DailyAdBonusStatus.AWARDED, repository.claimAdBonus())
        assertEquals(DailyAdBonusStatus.ALREADY_CLAIMED, repository.claimAdBonus())

        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        assertEquals(35, wallet.balance)
        assertEquals(CoinTransactionKind.REWARDED_AD_REWARD, wallet.transactions.last().kind)
    }

    @Test
    fun `daily bonus button label reflects challenge and ad state without exposing dummy mode`() {
        val repository = createRepository(ManualDailyClock("2025-05-06"))

        fun label(
            isDummy: Boolean = true,
            availability: RewardedAdAvailability = RewardedAdAvailability.READY
        ) = dailyAdBonusButtonLabel(
            repository.today(),
            repository.canClaimAdBonus(),
            availability,
            isDummy,
            10
        )

        assertEquals("CLAIM A CHALLENGE FIRST", label())
        repository.recordLevelCompletion("footer-label-complete", 30_000L, true)
        assertEquals("CLAIM REWARD FIRST", label())
        assertEquals(DailyClaimStatus.CLAIMED, repository.claim("daily-levels").status)
        assertEquals("BONUS +10 COINS", label())
        assertEquals("WATCH AD +10", label(isDummy = false))
        assertEquals(
            "LOADING AD...",
            label(isDummy = false, availability = RewardedAdAvailability.LOADING)
        )

        assertEquals(DailyAdBonusStatus.AWARDED, repository.claimAdBonus())
        assertEquals("BONUS CLAIMED", label())
    }

    @Test
    fun `daily rewarded ad limit is configurable and persisted`() {
        val preferences = MemoryPreferences()
        val clock = ManualDailyClock("2025-05-04")
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        val repository = DailyChallengeRepository(
            clock = clock,
            store = PreferencesDailyChallengeStore(preferences),
            coinWallet = wallet,
            dailyAdBonusLimit = 2
        )
        repository.recordLevelCompletion("config-ad-complete", 20_000L, true)
        repository.claim("daily-levels")

        assertEquals(DailyAdBonusStatus.AWARDED, repository.claimAdBonus())
        assertEquals(DailyAdBonusStatus.AWARDED, repository.claimAdBonus())
        assertEquals(DailyAdBonusStatus.ALREADY_CLAIMED, repository.claimAdBonus())

        val restored = DailyChallengeRepository(
            clock = clock,
            store = PreferencesDailyChallengeStore(preferences),
            coinWallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences)),
            dailyAdBonusLimit = 2
        )
        assertTrue(restored.today().adBonusClaimed)
        assertEquals(0, restored.today().adBonusClaimsRemaining)
        assertEquals(45, CoinWalletRepository(PreferencesCoinWalletStore(preferences)).balance)
    }

    @Test
    fun `missing and corrupt daily saves recover without changing player progression or boosters`() {
        val missingPreferences = MemoryPreferences()
        val missing = createRepository(ManualDailyClock("2025-07-01"), missingPreferences)
        assertEquals(4, missing.today().challenges.size)
        assertEquals(0, CoinWalletRepository(PreferencesCoinWalletStore(missingPreferences)).balance)

        val preferences = MemoryPreferences(
            mapOf(
                "coins" to 83,
                "stars.level-7" to 3,
                "best-time.level-7" to 12_000L,
                "best-moves.level-7" to 8,
                "current-level" to "level-8",
                "clear-path" to 2,
                "slow-motion" to 1,
                "daily-challenges.version" to "corrupt",
                "daily-challenges.active-date" to "not-a-date",
                "daily-challenges.definitions" to "broken-record",
                "daily-challenges.progress" to "invalid|x",
                "daily-challenges.claims" to "invalid"
            )
        )
        val recovered = createRepository(ManualDailyClock("2025-07-02"), preferences)
        val progress = LevelProgressRepository(PreferencesLevelProgressStore(preferences))
        val boosters = BoosterInventoryRepository(PreferencesBoosterInventoryStore(preferences))

        assertEquals(83, CoinWalletRepository(PreferencesCoinWalletStore(preferences)).balance)
        assertEquals(3, progress.stars("level-7"))
        assertEquals(12_000L, progress.bestTimeMillis("level-7"))
        assertEquals(8, progress.bestMoves("level-7"))
        assertEquals("level-8", progress.currentLevelId())
        assertEquals(2, boosters.inventory.clearPath)
        assertEquals(1, boosters.inventory.slowMotion)
        assertEquals(4, recovered.today().challenges.size)
        assertEquals(DailyChallengeRepository.CURRENT_DAILY_CHALLENGE_VERSION, preferences.getInteger("daily-challenges.version"))
    }

    @Test
    fun `wallet awards still work when rewarded ads are unavailable`() {
        val preferences = MemoryPreferences()
        val repository = createRepository(ManualDailyClock("2025-08-01"), preferences)
        var result: RewardedAdResult? = null

        UnavailableDailyRewardAdsGateway.showDailyReward { result = it }
        repository.recordLevelCompletion("offline-complete", 15_000L, true)
        assertEquals(DailyClaimStatus.CLAIMED, repository.claim("daily-levels").status)

        assertEquals(RewardedAdResult.UNAVAILABLE, result)
        assertEquals(25, CoinWalletRepository(PreferencesCoinWalletStore(preferences)).balance)
    }

    @Test
    fun `reward callback gate grants once and never rewards a close without callback`() {
        val delivered = mutableListOf<RewardedAdResult>()
        val successfulAd = RewardedAdCallbackGate(delivered::add)
        successfulAd.onRewardEarned()
        successfulAd.onRewardEarned()
        successfulAd.onDismissed()

        val closedAd = RewardedAdCallbackGate(delivered::add)
        closedAd.onDismissed()
        closedAd.onRewardEarned()

        val failedAd = RewardedAdCallbackGate(delivered::add)
        failedAd.onFailedToShow()
        failedAd.onDismissed()

        assertEquals(
            listOf(
                RewardedAdResult.REWARDED,
                RewardedAdResult.CLOSED_WITHOUT_REWARD,
                RewardedAdResult.FAILED
            ),
            delivered
        )
    }

    @Test
    fun `daily challenge screen display reflects live progress and claim state`() {
        val definition = DailyChallengeDefinition(
            id = "daily-display-test",
            type = DailyChallengeType.LEVELS_COMPLETED,
            target = 5,
            rewardCoins = 25,
            description = "Complete five levels"
        )

        val zero = dailyChallengeRowDisplay(DailyChallengeProgress(definition, 0, claimed = false))
        assertEquals("PROGRESS: 0 / 5", zero.progressLabel)
        assertEquals("+25", zero.rewardAmount)
        assertEquals("COINS", zero.rewardLabel)
        assertEquals("IN PROGRESS", zero.claimLabel)
        assertEquals(0f, zero.progressFraction)
        assertFalse(zero.claimEnabled)
        assertEquals(DailyChallengeClaimVisualState.IN_PROGRESS, zero.claimVisualState)

        val partial = dailyChallengeRowDisplay(DailyChallengeProgress(definition, 2, claimed = false))
        assertEquals("PROGRESS: 2 / 5", partial.progressLabel)
        assertEquals(0.4f, partial.progressFraction)
        assertFalse(partial.claimEnabled)

        val complete = dailyChallengeRowDisplay(DailyChallengeProgress(definition, 5, claimed = false))
        assertEquals("PROGRESS: 5 / 5", complete.progressLabel)
        assertEquals("CLAIM", complete.claimLabel)
        assertEquals(1f, complete.progressFraction)
        assertTrue(complete.claimEnabled)
        assertEquals(DailyChallengeClaimVisualState.READY, complete.claimVisualState)

        val claimed = dailyChallengeRowDisplay(DailyChallengeProgress(definition, 5, claimed = true))
        assertEquals("CLAIMED", claimed.claimLabel)
        assertFalse(claimed.claimEnabled)
        assertEquals(DailyChallengeClaimVisualState.CLAIMED, claimed.claimVisualState)
    }

    @Test
    fun `long challenge descriptions wrap into readable lines without losing the goal`() {
        val description = "COMPLETE A LEVEL WITHOUT A BLOCKED MOVE OR ROLLBACK"

        val lines = wrapDailyChallengeText(
            description,
            24,
            preferredBreaksBefore = setOf("WITHOUT", "OR")
        ).lines()

        assertEquals(
            listOf("COMPLETE A LEVEL", "WITHOUT A BLOCKED MOVE", "OR ROLLBACK"),
            lines
        )
        assertEquals(description, lines.joinToString(" "))
        assertTrue(lines.all { it.length <= 24 })
    }

    @Test
    fun `daily bonus button labels stack cleanly for the footer button`() {
        assertEquals(
            listOf("CLAIM REWARD", "FIRST"),
            wrapDailyChallengeText("CLAIM REWARD FIRST", 14).lines()
        )
        assertEquals(
            listOf("CLAIM A", "CHALLENGE", "FIRST"),
            wrapDailyChallengeText("CLAIM A CHALLENGE FIRST", 14).lines()
        )
    }

    @Test
    fun `blocked move challenge title uses concise lines and preserves both conditions`() {
        val lines = dailyChallengeTitleText(
            type = DailyChallengeType.LEVEL_COMPLETED_WITHOUT_OBSTRUCTION,
            description = "Complete a level without a blocked move or rollback",
            maxCharacters = 24
        ).lines()

        assertEquals(
            listOf("COMPLETE A LEVEL", "NO BLOCKED MOVES", "OR ROLLBACKS"),
            lines
        )
        assertTrue(lines.all { it.length <= 24 })
    }

    @Test
    fun `streak milestones distinguish reached from locked rewards`() {
        assertEquals(
            DailyStreakMilestoneVisualState.REACHED,
            dailyStreakMilestoneVisualState(streakCount = 1, milestone = 1)
        )
        assertEquals(
            DailyStreakMilestoneVisualState.LOCKED,
            dailyStreakMilestoneVisualState(streakCount = 1, milestone = 3)
        )
        assertEquals(
            DailyStreakMilestoneVisualState.REACHED,
            dailyStreakMilestoneVisualState(streakCount = 3, milestone = 3)
        )
        assertEquals(
            DailyStreakMilestoneVisualState.CLAIMED,
            dailyStreakMilestoneVisualState(streakCount = 3, milestone = 3, rewardClaimed = true)
        )
        assertEquals(
            DailyStreakMilestoneVisualState.LOCKED,
            dailyStreakMilestoneVisualState(streakCount = 3, milestone = 5)
        )
    }

    @Test
    fun `daily challenge screen matches design coordinates and uniformly fits phone aspect ratios`() {
        val design = dailyChallengeScreenLayout(972f, 1619f, 4)

        assertEquals(32f, design.topBack.left)
        assertEquals(34f, 1619f - design.topBack.top)
        assertEquals(117f, design.topBack.width)
        assertEquals(82f, design.topBack.height)
        assertEquals(428f, design.calendar.left)
        assertEquals(2f, 1619f - design.calendar.top)
        assertEquals(6f, design.calendar.bottom - design.titleBadge.top)
        assertEquals(588f, design.coinBalance.left)
        assertEquals(358f, design.coinBalance.width)
        assertTrue(design.coinText.left - design.coinIcon.right >= 10f)
        assertTrue(design.coinPlus.left - design.coinText.right >= 10f)
        assertEquals(
            design.coinIcon.bottom + design.coinIcon.height / 2f,
            design.coinText.bottom + design.coinText.height / 2f
        )
        assertEquals(
            design.coinIcon.bottom + design.coinIcon.height / 2f,
            design.coinPlus.bottom + design.coinPlus.height / 2f
        )
        assertEquals(32f, 1619f - design.coinBalance.top)
        assertEquals(201f, design.titleBadge.left)
        assertEquals(112f, 1619f - design.titleBadge.top)
        assertEquals(570f, design.titleBadge.width)
        assertEquals(188f, design.titleBadge.height)
        assertEquals(7f, design.titleBadge.bottom - design.streak.top)
        assertEquals(189f, design.streak.left)
        assertEquals(307f, 1619f - design.streak.top)
        assertEquals(36f, design.milestoneTrack.left)
        assertEquals(393f, 1619f - design.milestoneTrack.top)
        assertEquals(190f, design.milestoneTrack.height)
        assertTrue(design.milestoneLabels.all { it.width == 128f && it.height == 94f })
        assertTrue(
            design.milestoneLabels.zipWithNext().all { (left, right) ->
                left.right < right.left
            }
        )
        assertEquals(listOf(597f, 785f, 973f, 1161f), design.rows.map { 1619f - it.card.top })
        assertTrue(design.rows.all { it.card.height == 176f })
        assertTrue(
            design.rows.zipWithNext().all { (topRow, bottomRow) ->
                (1619f - bottomRow.card.top) - (1619f - topRow.card.top) -
                    topRow.card.height == 12f
            }
        )
        assertEquals(22f, design.adBonus.left)
        assertEquals(1411f, 1619f - design.adBonus.top)
        assertEquals(546f, design.back.left)
        assertEquals(1411f, 1619f - design.back.top)

        listOf(
            320f to 568f,
            320f to 500f,
            320f to 460f,
            320f to 370f,
            360f to 800f,
            720f to 1280f,
            720f to 1600f,
            1280f to 720f
        ).forEach { (width, height) ->
            val target = if (width == 720f) 48f * 2.8f else 48f
            val layout = dailyChallengeScreenLayout(width, height, 4, target)
            val visibleBounds = listOf(
                layout.titleBadge,
                layout.calendar,
                layout.topBack,
                layout.coinBalance,
                layout.coinIcon,
                layout.coinPlus,
                layout.coinText,
                layout.streak,
                layout.streakFlame,
                layout.streakText,
                layout.streakInfo,
                layout.milestoneTrack,
                layout.adBonus,
                layout.adGift,
                layout.adLabel,
                layout.back,
                layout.message
            ) + layout.milestoneGifts + layout.milestoneLabels + layout.rows.flatMap { row ->
                listOf(
                    row.card,
                    row.icon,
                    row.leftSeparator,
                    row.title,
                    row.progressText,
                    row.progressBar,
                    row.rewardIcon,
                    row.rewardAmount,
                    row.rewardLabel,
                    row.rightSeparator,
                    row.claim
                )
            }
            visibleBounds.forEach { bounds ->
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            val touchBounds = listOf(
                layout.topBackTouch,
                layout.streakInfoTouch,
                layout.adBonusTouch,
                layout.backTouch
            ) + layout.rows.map { it.claimTouch }
            touchBounds.forEach { bounds ->
                assertTrue(bounds.width >= target && bounds.height >= target)
                assertTrue(bounds.left >= 0f && bounds.bottom >= 0f)
                assertTrue(bounds.right <= width && bounds.top <= height)
            }
            if (width to height in listOf(
                    320f to 568f,
                    360f to 800f,
                    720f to 1600f,
                    1280f to 720f
                )
            ) {
                touchBounds.forEachIndexed { index, bounds ->
                    touchBounds.drop(index + 1).forEach { other ->
                        assertFalse(
                            overlaps(bounds, other),
                            "Action touch targets overlap for $width x $height."
                        )
                    }
                }
            }
            layout.rows.forEach { row ->
                assertTrue(row.claimTouch.width >= target)
                assertTrue(row.claimTouch.height >= target)
                assertTrue(contains(row.card, row.icon))
                assertTrue(contains(row.card, row.leftSeparator))
                assertTrue(contains(row.card, row.title))
                assertTrue(contains(row.card, row.progressText))
                assertTrue(contains(row.card, row.progressBar))
                assertTrue(contains(row.card, row.rewardIcon))
                assertTrue(contains(row.card, row.rewardAmount))
                assertTrue(contains(row.card, row.rewardLabel))
                assertTrue(contains(row.card, row.rightSeparator))
                assertTrue(contains(row.card, row.claim))
                assertTrue(row.leftSeparator.right <= row.title.left)
                assertTrue(row.title.right <= row.rightSeparator.left)
                assertTrue(row.rightSeparator.right <= row.rewardIcon.left)
                assertTrue(row.rewardLabel.right <= row.claim.left)
                assertEquals(row.title.left, row.progressText.left)
                assertEquals(row.title.width, row.progressText.width)
                assertEquals(row.title.left, row.progressBar.left)
                assertEquals(row.title.width, row.progressBar.width)
                assertTrue(row.title.left - row.leftSeparator.right <= row.card.width * 0.007f)
                assertTrue(row.rightSeparator.left - row.title.right <= row.card.width * 0.007f)
            }
            assertFalse(overlaps(layout.titleBadge, layout.coinBalance))
            assertFalse(overlaps(layout.titleBadge, layout.topBack))
            assertEquals(layout.adBonus.height, layout.back.height)
            assertEquals(layout.adBonus.top, layout.back.top)
            assertTrue(layout.adBonus.right <= layout.back.left)
        }
    }

    private fun contains(container: com.traffic.escape.compat.ui.UiBounds, child: com.traffic.escape.compat.ui.UiBounds) =
        child.left >= container.left && child.right <= container.right &&
            child.bottom >= container.bottom && child.top <= container.top

    private fun overlaps(
        first: com.traffic.escape.compat.ui.UiBounds,
        second: com.traffic.escape.compat.ui.UiBounds
    ) = first.left < second.right && first.right > second.left &&
        first.bottom < second.top && first.top > second.bottom

    private fun createRepository(
        clock: ManualDailyClock,
        preferences: MemoryPreferences = MemoryPreferences()
    ): DailyChallengeRepository {
        val wallet = CoinWalletRepository(PreferencesCoinWalletStore(preferences))
        return DailyChallengeRepository(
            clock = clock,
            store = PreferencesDailyChallengeStore(preferences),
            coinWallet = wallet
        )
    }

    private fun completeAndClaimLevels(repository: DailyChallengeRepository, eventId: String) {
        repository.recordLevelCompletion("$eventId-complete", 30_000L, true)
        assertEquals(DailyClaimStatus.CLAIMED, repository.claim("daily-levels").status)
    }

    private fun progress(repository: DailyChallengeRepository, challengeId: String): Int =
        progress(repository.today(), challengeId)

    private fun progress(day: com.traffic.escape.compat.data.DailyChallengeDay, challengeId: String): Int =
        day.challenges.first { it.definition.id == challengeId }.progress

    private class ManualDailyClock(
        date: String,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0
    ) : DailyClock {
        private var currentTimeZone = TimeZone.getTimeZone("UTC")
        private var currentEpochMillis = dateMillis(date, hour, minute, second, currentTimeZone)

        override fun nowEpochMillis(): Long = currentEpochMillis

        override fun timeZone(): TimeZone = currentTimeZone.clone() as TimeZone

        fun setDate(date: String, hour: Int, minute: Int = 0, second: Int = 0) {
            currentEpochMillis = dateMillis(date, hour, minute, second, currentTimeZone)
        }

        fun setTimeZone(zoneId: String) {
            currentTimeZone = TimeZone.getTimeZone(zoneId)
        }

        fun advanceMillis(amount: Long) {
            currentEpochMillis += amount
        }

        fun advanceDays(days: Int) {
            advanceMillis(days * DAY_MILLIS)
        }

        private fun dateMillis(
            date: String,
            hour: Int,
            minute: Int,
            second: Int,
            zone: TimeZone
        ): Long {
            val fields = date.split('-').map(String::toInt)
            return GregorianCalendar(zone).apply {
                clear()
                set(fields[0], fields[1] - 1, fields[2], hour, minute, second)
            }.timeInMillis
        }
    }

    private class MemoryPreferences(initialValues: Map<String, Any> = emptyMap()) : Preferences {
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
        const val DAY_MILLIS = 86_400_000L
    }
}
