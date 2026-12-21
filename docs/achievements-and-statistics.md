# Achievements and Player Statistics

## Authoritative data

Achievements and statistics are local-only and are updated from finalized gameplay events. A vehicle is counted after its completed exit route leaves the parking/viewport path; a level completion is counted only by the existing Victory event. Rendering callbacks do not update statistics. Persisted event IDs suppress repeated callbacks, and achievement rewards use the existing wallet's operation IDs.

Completed level count is unique by level ID. Vehicle exits include replays because each finalized exit is a separate gameplay event. Total play time sums active completed-run time from `LevelCompletionStats`; abandoned/interrupted run time is not added because the game has no authoritative completed timer event for that run. Best completion times are the minimum positive time per level and mirror the existing progress records.

Total moves are accumulated once from the authoritative finalized level-completion event. Historical move counts cannot be reconstructed from existing saves, so migrated profiles start at zero and show only moves recorded after the update.

Coins earned come from the existing wallet's persisted lifetime-earned counter. Spending does not reduce that statistic. Daily streak is read from the existing Daily Challenge repository rather than copied into a second streak system.

## Stable achievement IDs

These IDs are source-of-truth identifiers and are reserved for possible future Google Play Games mappings. No Play Games SDK or network synchronization is present.

| ID | Condition | Reward |
|---|---|---:|
| `achievement.levels.1` | Complete 1 level | 5 coins |
| `achievement.levels.10` | Complete 10 levels | 15 coins |
| `achievement.levels.50` | Complete 50 levels | 50 coins |
| `achievement.levels.100` | Complete 100 levels | 100 coins |
| `achievement.vehicles.10` | Exit 10 vehicles | 10 coins |
| `achievement.vehicles.100` | Exit 100 vehicles | 25 coins |
| `achievement.vehicles.500` | Exit 500 vehicles | 50 coins |
| `achievement.hard.1` | Complete 1 hard level | 15 coins |
| `achievement.hard.10` | Complete 10 hard levels | 40 coins |

The existing pedestrian-count tier is used for hard-level detection. Collision, obstruction, rollback, time punishment, and failure events are not achievement conditions. Existing level, daily challenge, ad, and booster reward amounts are unchanged.

## Persistence and migration

Achievement save version 2 stores unique completed levels, hard-level completions, processed event IDs, exited-vehicle count, completed-run play time, best times, total moves, and unlocked IDs in `gridshift-progress` Preferences. Version-1 saves migrate with `totalMoves = 0`; invalid fields are repaired independently. Future unsupported versions are rejected without overwriting valid data.

At first migration, saved level stars provide completed-level IDs and existing best-time keys provide best times. A conservatively backfilled historical vehicle total counts the packaged vehicle set once for each already-completed level. These migrated milestones unlock without granting retroactive coins, preserving the player's existing balance. Historical run time cannot be reconstructed and begins at zero for new tracking.

Wallet save version 2 adds `coin-wallet-lifetime-earned`. When upgrading a version-0/1 wallet that has no exact lifetime field, migration uses the greater of the current balance and retained positive transaction history as a conservative baseline. Because old transaction history is bounded, the pre-Phase-16 total may be incomplete; all earnings after this migration are accumulated exactly.

## UI

Home provides an Awards entry. The Awards screen uses ScreenUi with the supplied Awards artwork and a responsive layout. It shows six live statistics and paged locked/unlocked achievements with current progress, while preserving the existing achievement names and IDs. Victory displays a newly unlocked achievement and its one-time coin reward. The added artwork is local-only; no monetization surface, analytics, backend, cloud save, or Google Play Games SDK was introduced.
