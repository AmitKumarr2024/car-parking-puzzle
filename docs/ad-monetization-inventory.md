# Ad Monetization Inventory

## Scope and current architecture

The game is an offline-first libGDX Android puzzle game. `TrafficEscapeGame` owns routing and wires centralized ad gateways into the core screens. `AndroidDailyRewardAds` owns the Google Mobile Ads rewarded-video SDK and UMP consent flow; `AndroidBannerAdsGateway` owns the single native adaptive banner view; core code sees only the ad-manager interfaces. Reward grants are handled by the wallet, booster, daily-challenge, and victory-progress repositories rather than by ad callbacks directly.

The current source already includes Google Mobile Ads and UMP dependencies, Google test IDs for debug, optional release IDs, UMP privacy options in Settings, and reward callback gating. This inventory records the current worktree behavior, including uncommitted source changes.

## Existing placement inventory, ranked by priority

| Priority | Placement / format | Exact entry points | Current behavior | Monetization and experience assessment |
|---|---|---|---|---|
| P1 | Victory coin multiplier / Rewarded | `TrafficEscapeGame.showVictory`; `VictoryScreen.requestTripleCoinReward`, `requestRewardedAd`, `handleRewardedAdResult`, `startRewardedCollection`; `VictoryRewardProgressRepository` | The player may collect the standard earned reward immediately or opt into 3× coins. The ad payout remains pending until the SDK confirms completion and the player collects it. | Highest-value fit: an explicit choice at a natural break, strong intent, no interruption of play, and no withholding of the base reward. Keep one offer per completion and reject duplicates. |
| P1 | Free Hint / Clear Path / Slow Motion / Rewarded | `GameScreen.popupContent`, `requestRewardedFeatureUse`, `activateSelectedFeature`; `GameplayHudPopup` | Each feature popup offers the normal charge/coin action and an optional ad-funded use. Undo is not ad-gated. An ad is requested only while gameplay is idle; use occurs only on the earned-reward callback. | Useful opt-in utility placement with repeat engagement. Bound exposure per session and provide the ordinary paid/charge action regardless of ad availability. Never present while a vehicle is moving or an exit animation is active. |
| P2 | Daily challenge bonus coins / Rewarded | `DailyChallengesScreen.showAdBonus`; `DailyChallengeRepository.canClaimAdBonus`, `claimAdBonus` | The player must first claim a normal challenge reward. One bonus can be claimed per local day; the wallet issues it only after a confirmed reward callback. | Natural low-friction return-session placement and modest repeat use. Existing daily cap is appropriate; do not increase reward or require an ad for ordinary challenge rewards. |

## Screen and journey audit

| Screen / journey | Relevant source locations and methods | Assessment |
|---|---|---|
| Startup, splash, and loading | `TrafficEscapeGame.create`, `render`, `startLevel`; `StartupLoadingScreen.render`, `LevelLoadingScreen.render` | No ads. Do not place App Open or interstitial ads here: initialization/loading latency and consent can delay the first puzzle, and cold-start ads risk interrupting the launch. |
| Home | `TrafficEscapeGame.createHomeScreen`; `HomeScreen.render` and its input handler | Current home has Play, Levels, wallet/daily challenges, awards, tutorial, settings, About, rate, and exit. A small anchored banner is technically possible only after reserving layout space and honoring safe areas; not implemented because this immersive screen has no existing banner-safe region and a persistent banner would compete with the main Play action. |
| Level selection and pack unlock | `TrafficEscapeGame.showLevels`, `PackUnlockScreen`; `LevelSelectionScreen.render` | No ads. The card grid, pack tabs, and selected-level overlay need the available screen area. Banners risk reducing card space or causing accidental taps; rewarded unlocks would undermine the explicit earned-progression economy. |
| Gameplay and gameplay popup | `TrafficEscapeGame.startLevel`; `GameScreen.canStartActionFor`, `requestRewardedFeatureUse`; `GameplayHudPopup` | Only the opt-in free-use rewards listed above. No banner, interstitial, or App Open ad during a run. There is no life count, move limit, or failure/second-chance flow. Blocked moves and interrupted exits are recoverable gameplay feedback, not failures to monetize. |
| Pause / resume | `TrafficEscapeGame.showPause`, `resumeGame`; `PauseScreen` | No ads. A pause overlay is a temporary interruption of an active run. Showing a full-screen ad on resume risks losing the player's context; boosters remain usable through the existing economy. |
| Victory and next/home/levels transitions | `TrafficEscapeGame.showVictory`; `VictoryScreen` | The 3× reward is already the best natural rewarded placement. Do not add an automatic interstitial on each completion. A capped interstitial after several clears could be experimentally evaluated later, but is not recommended for this short-session puzzle until retention data demonstrates tolerance. |
| Daily challenges and streaks | `TrafficEscapeGame.showDailyChallenges`; `DailyChallengesScreen.claimChallenge`, `showAdBonus`; `DailyChallengeRepository.claimAdBonus`; `ScreenRoute.DAILY_CHALLENGES` | Normal challenge rewards and streak progress are available without ads. The optional daily bonus remains rewarded-video only. A separate anchored adaptive banner uses a reserved Android row; the challenge layout scales into the remaining viewport. Do not add a second multiplier/wheel on the same screen. |
| Live events and event completion | `TrafficEscapeGame.showLiveEvents`, `showLiveEventVictory`; `LiveEventsScreen` reward claim handling | Event completion returns to the event screen and its local claimable coin reward is not ad-gated. Do not add a separate ad bonus until event retention and reward inflation are measured; the daily and victory offers already cover those moments. |
| Awards / achievements | `TrafficEscapeGame.showAwards`; `AwardsScreen`; `AchievementRepository`; `ScreenRoute.AWARDS` | Achievement unlocks and statistics remain earned progression with no ad-gated rewards. A native adaptive anchored banner is enabled in a separately reserved bottom row, without covering achievement cards, pager, or back controls. |
| Settings / privacy / About | `TrafficEscapeGame.showSettings`, `showAbout`; `SettingsScreen` | No banner. Keep the Privacy Options entry unobstructed for UMP. This low-engagement utility screen has little impression potential and an ad could interfere with a policy/privacy action. |
| App foreground/background | `AndroidLauncher.onResume`, `onDestroy`; `TrafficEscapeGame.pause`, `resume` | No App Open ads are shown. Resume can occur during or after an ad or while gameplay is preserved; app-open demand is not worth the risk of interrupting an active puzzle. |

## New opportunities considered

1. **Capped rewarded exposure:** centralize the existing three contexts and enforce per-session limits plus a minimum interval so repeated booster use cannot turn into back-to-back ads. This is the only new implementation recommended now.
2. **Interstitial at level transitions:** potentially generates more impressions but directly interrupts a puzzle loop. Defer until a retention experiment supports it; never show on every level, during active gameplay, or over another fullscreen ad.
3. **Awards and Daily Challenges banners:** implemented as optional adaptive anchored native banners in a dedicated Android row below the resized libGDX view. The host respects safe insets and Activity lifecycle, waits for UMP/SDK readiness, and uses a visible no-impression dummy view in development. Home/level-select/settings banners remain deferred because their primary actions, dense grids, or privacy controls have greater UX risk.
4. **App Open:** rejected for now because foreground resumes may return to gameplay and startup should remain responsive.
5. **Daily multiplier/wheel, event bonus, chapter bonus, rewarded unlock, free recharge, extra moves, and second chance:** not added. There is no separate chapter, life, or move-limit failure system, and the existing daily and victory bonuses already cover optional extra currency. Adding these would create reward inflation or duplicate existing ad opportunities without evidence of player demand.

## Implementation and policy guardrails

- Ad requests must go through the central manager and configuration; screens never call the Android SDK.
- Every Debug build uses Google's official test App, Banner, Rewarded, and Interstitial IDs. Release App/Unit IDs come from the ignored root `local.properties` or environment variables; Release validation requires all four and rejects missing, malformed, mismatched-publisher, or Google test IDs. Production IDs are never part of Debug configuration.
- Gate all reward effects on a confirmed rewarded callback; treat close, load failure, no-fill, offline, disabled, and duplicate callbacks as no reward.
- Keep normal rewards, coin purchases, stored booster charges, challenge claims, and gameplay available if ads are disabled or unavailable.
- Never show an ad while a level is actively running or overlap fullscreen formats. Interstitials are limited to an eligible Victory → Next Level transition after reward collection; keep the completion cadence, cooldown, daily cap, premium suppression, and readiness-only label.
- Keep UMP consent and Settings privacy-options access in the Android adapter. Do not request ads until consent permits it.
- Revenue is not guaranteed. Validate placements with impression/fill/completion and retention metrics before raising caps or introducing new formats.

## Rollout guidance

Use the debug dummy manager for local flow and reward-integrity testing. For AdMob integration tests, use only Google's published test app/unit IDs. Configure release IDs through Gradle properties or a protected CI secret store, verify a release build with IDs omitted disables requests, and only then provide production IDs in the store build pipeline. Validate consent, no-fill/offline recovery, app pause/resume, and callback ordering on a test device before release.
