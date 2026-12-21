# Progressive Level Packs

The production catalogue contains 130 levels, divided into five packs:

| Pack | Levels | Unlock requirement |
|---|---:|---|
| 1 | 1–30 | Available from the start |
| 2 | 31–50 | Complete every level from 1–30 |
| 3 | 51–80 | Complete every level from 1–50 |
| 4 | 81–100 | Complete every level from 1–80 |
| 5 | 101–130 | Complete every level from 1–100 |

Unlock status is derived from each level's existing saved star record. A level counts as completed when its saved star count is greater than zero; selecting or reaching a level does not count. Pack progress counts unique completed level IDs, so replaying a level cannot inflate the milestone. Existing `gridshift-progress` preferences and `stars.<level-id>` entries remain the source of truth; unlock state is not stored separately.

The level selector shows unlocked levels and completion state, highlights the next recommended uncompleted level, and presents locked packs with their range, prerequisite progress, and a lock state instead of playable level buttons. The game-start path independently rejects locked or unregistered level IDs.

When a first-time completion satisfies a pack milestone, the new pack's unlock celebration is claimed once and its seen flag is persisted in the existing preferences store. Continuing from the celebration returns to the victory screen. Replays and later menu visits do not show it again.

Levels 31–100 remain the original distinct 12-row × 8-column layouts. Their files and the existing four pack ranges and unlock requirements are unchanged.

Pack 5 uses schema version 6 and stores explicit difficulty metadata. Its 30 levels are divided into ten boards per tier: EASY uses 6 rows × 6 columns, MEDIUM uses 6 rows × 8 columns, and HARD uses 6 rows × 10 columns. The board dimensions are read from each level definition; older schema-5 levels continue using their existing dimensions and difficulty behavior. All Pack 5 levels are checked by the production catalog validator for structural validity, solver-verified optimal moves, connected exits, difficulty classification, and at least two shortest solutions.

Completing Levels 1–100 unlocks Pack 5. Existing players who had already completed those levels receive the Pack 5 unlock celebration once; previously seen pack celebrations are not replayed. Progress remains keyed by level ID in the existing preferences store, so the first 100 level records and wallet data are preserved.

## In-game difficulty and pedestrians

Levels 1–100 continue to show EASY, MEDIUM, or HARD from their configured active pedestrian population: one, two, or three pedestrians respectively. Pack 5 uses its explicit difficulty metadata instead. Its declared tier is validated against the solver analysis. The renderer applies `populationLimit` when selecting active pedestrian routes; crossing count or placement does not determine the displayed tier.

The first 30 levels' solver analysis and design notes are documented in [level-design-1-30.md](./level-design-1-30.md). Automated catalogue test results are recorded in [the all-levels QA report](../qa/all-levels-automated-report.md).
