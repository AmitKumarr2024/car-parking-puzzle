# Production Level Design: Levels 1–30

> This document records the original 30-level design and solver analysis. The production catalogue now contains 100 levels across four progressive packs; Levels 31–100 are distinct placement variations based on the verified cycle-puzzle templates. See [Progressive Level Packs](./level-packs.md). The table and difficulty distribution below describe Levels 1–30 only.

## Solver state and move semantics

- The serialized production board is 12 rows by 8 columns. Coordinates are zero-based `(row, column)`.
- A vehicle is identified by its stable level-local ID and has a horizontal or vertical orientation, length, and top-left/leading-cell position. Its occupied footprint is exactly `length` contiguous cells on its orientation axis.
- Board state contains every vehicle position, cleared/departing status, and target-escaped status. Occupancy is derived from the vehicle footprints; overlapping or out-of-bounds footprints are invalid.
- Exits are `(side, position)` pairs. Left/right exits align to a vehicle's row; top/bottom exits align to its column. Schema 5 supports a vehicle's aligned reverse-side exit where that exit is configured.
- The engine's connected perimeter road network routes a completed exit to the network outlet. The catalog validator checks connectivity for every configured exit.
- One solver action is either one legal in-board slide of any distance along the vehicle's axis, or one complete vehicle exit. A blocked attempted move is not a transition. A vehicle is removed from occupancy only after a successful exit; production victory requires every vehicle to exit.
- BFS uses canonical state serialization and the engine's legal transition rules, with a 250,000-state limit. Pedestrian movement is asynchronous and is not modeled as static puzzle occupancy; obstruction rollback/retry remains gameplay behavior.

## Solver analysis and acceptance

The original production catalog contains 30 JSON levels. Those 30 pass schema and footprint validation, no-overlap checks, unique ID/layout checks, connected-road validation, solvability checks, and exact `optimalMoves` comparison. No triviality warnings were emitted with the two-action floor. Every level has at least two shortest solutions; multiplicity is capped at two.

The solver's `minimumRepositionCount` is the minimum number of legal in-board slides among shortest solutions; the listed vehicle IDs are those repositioned in the selected shortest path. Explored-state counts are actual BFS work, not a difficulty estimate. Solver analysis still classifies puzzle structure using relocation dependency and explored-state complexity: EASY has no required reposition and no more than 8,000 explored states; MEDIUM has a reposition dependency or high state count; HARD requires at least two shortest-path repositions and high complexity (more than 8,000 explored states, or a long high-branching solution). The 8,000 threshold separates the largest exit-only catalog result (7,488 states) from the smallest hard result (8,727 states). The BFS limit is 250,000 states; the largest production search explored 59,215.

The in-game level-card tier is now driven only by active pedestrian population: one pedestrian is EASY, two are MEDIUM, and three are HARD. Counts preserve each level's prior solver-derived tier; the solver's structural metrics do not calculate the displayed label. Zebra-crossing count and placement remain unchanged and do not affect the tier.

`optimalMoves` is the solver-optimal number of actions, not expected human performance. Existing save-compatible scoring remains: 3 stars at the optimum, 2 stars at optimum +1 or +2, and 1 star at optimum +3 or more. All thresholds are achievable because BFS found and replayed the optimum. All 30 catalog entries were solver-verified after the redesign.

| # | Level | Difficulty | Intended mechanic / dependency | Vehicles / occupied cells | Optimal | Minimum reposition(s) in selected shortest solution | Explored states | Stars (3 / 2 / 1) | Multiple shortest |
|---:|---|---|---|---:|---:|---|---:|---|---|
| 1 | Level 1 | EASY | Practice selecting among open exits; high car count does not create a blocker dependency. | 11 / 28 | 11 | 0 | 7,488 | 11 / 12–13 / 14+ | Yes |
| 2 | Open the West Lane | EASY | First horizontal exit and alternate side route. | 2 / 4 | 2 | 0 | 9 | 2 / 3–4 / 5+ | Yes |
| 3 | Two-Way Junction | EASY | Compare a clear route with an obstructed side lane. | 3 / 8 | 3 | 0 | 21 | 3 / 4–5 / 6+ | Yes |
| 4 | Northbound Queue | EASY | Introduce a vertical target and mixed orientations. | 4 / 11 | 4 | 0 | 64 | 4 / 5–6 / 7+ | Yes |
| 5 | Clear the Crossing | EASY | Select a compatible exit lane for a horizontal vehicle. | 4 / 10 | 4 | 0 | 72 | 4 / 5–6 / 7+ | Yes |
| 6 | Split the Queue | EASY | Practice choosing among horizontal and vertical exits. | 3 / 8 | 3 | 0 | 21 | 3 / 4–5 / 6+ | Yes |
| 7 | Two-Car Merge | EASY | Recognize a local row conflict and use an alternative exit. | 3 / 7 | 3 | 0 | 16 | 3 / 4–5 / 6+ | Yes |
| 8 | Southbound Crossing | EASY | Introduce a vertical departure through a lower gate. | 4 / 11 | 4 | 0 | 55 | 4 / 5–6 / 7+ | Yes |
| 9 | East Exit Block | EASY | Use a compact board to compare two exit directions. | 2 / 6 | 2 | 0 | 8 | 2 / 3–4 / 5+ | Yes |
| 10 | Cross-Lane Sweep | EASY | Practice route selection with mixed orientations. | 4 / 10 | 4 | 0 | 44 | 4 / 5–6 / 7+ | Yes |
| 11 | West Gate Cycle | MEDIUM | Move the lower horizontal blocker to release a west-side exit cycle. | 4 / 11 | 5 | 1: `h-lower-lane` | 274 | 5 / 6–7 / 8+ | Yes |
| 12 | Vertical Gate Cycle | MEDIUM | Move the north horizontal blocker to release a vertical target. | 4 / 12 | 5 | 1: `h-north-lane` | 111 | 5 / 6–7 / 8+ | Yes |
| 13 | Upper Lane Loop | MEDIUM | Break an upper horizontal exit loop with a lower-lane slide. | 4 / 11 | 5 | 1: `h-lower-lane` | 122 | 5 / 6–7 / 8+ | Yes |
| 14 | Southbound Circuit | MEDIUM | Clear the target's south route by repositioning the upper blocker. | 4 / 11 | 5 | 1: `h-upper-lane` | 262 | 5 / 6–7 / 8+ | Yes |
| 15 | Short-Lane Switch | MEDIUM | Use a short horizontal blocker to open a vertical exit chain. | 4 / 10 | 5 | 1: `h-lower-lane` | 254 | 5 / 6–7 / 8+ | Yes |
| 16 | Offset Release | MEDIUM | Clear the offset target lane with one lower-row reposition. | 4 / 10 | 5 | 1: `h-lower-lane` | 226 | 5 / 6–7 / 8+ | Yes |
| 17 | Tight Right Turn | MEDIUM | Temporarily reposition the target before its eventual exit. | 4 / 10 | 5 | 1: `target` | 226 | 5 / 6–7 / 8+ | Yes |
| 18 | Long Target Loop | MEDIUM | Use a length-three target in a four-vehicle dependency cycle. | 4 / 11 | 5 | 1: `h-lower-lane` | 171 | 5 / 6–7 / 8+ | Yes |
| 19 | Lower Vertical Loop | MEDIUM | Move the lower row to open the vertical target's south route. | 4 / 12 | 5 | 1: `h-lower-lane` | 234 | 5 / 6–7 / 8+ | Yes |
| 20 | Reverse Lane Loop | MEDIUM | Reverse the exit direction while retaining one required blocker move. | 4 / 12 | 5 | 1: `h-lower-lane` | 234 | 5 / 6–7 / 8+ | Yes |
| 21 | Twin Exit Loops | HARD | Plan two independent horizontal cycles; relocate both release vehicles. | 8 / 22 | 10 | 2: `h-lower-lane`, `target-east` | 37,193 | 10 / 11–12 / 13+ | Yes |
| 22 | Wide West Cycle | HARD | A longer west target changes the first cycle's lane geometry. | 8 / 23 | 10 | 2: `h-lower-lane`, `target-east` | 28,203 | 10 / 11–12 / 13+ | Yes |
| 23 | Extended Eastbound Loop | HARD | Add a length-three east target and an offset upper blocker dependency. | 8 / 22 | 10 | 2: `h-lower-lane`, `v-upper-lane` | 37,929 | 10 / 11–12 / 13+ | Yes |
| 24 | Narrow East Bridge | HARD | Shorten the connecting horizontal bridge in the second cycle. | 8 / 21 | 10 | 2: `h-lower-lane`, `h-bridge` | 56,334 | 10 / 11–12 / 13+ | Yes |
| 25 | Double Wide Release | HARD | Pair two longer targets and offset their release lanes. | 8 / 24 | 10 | 2: `h-lower-lane`, `v-upper-lane` | 21,607 | 10 / 11–12 / 13+ | Yes |
| 26 | Mixed Axis Crossing | HARD | Solve independent horizontal and vertical cycles in different board regions. | 8 / 22 | 10 | 2: `v-east-lane`, `h-lower-lane` | 59,215 | 10 / 11–12 / 13+ | Yes |
| 27 | Long West and East Loops | HARD | Combine a longer west target with a shifted vertical cycle. | 8 / 22 | 10 | 2: `v-east-lane`, `h-lower-lane` | 59,146 | 10 / 11–12 / 13+ | Yes |
| 28 | Lower Crosswind | HARD | Pair a right-side horizontal cycle with a lower vertical cycle. | 8 / 23 | 10 | 2: `target-vertical`, `v-exit-blocker` | 12,363 | 10 / 11–12 / 13+ | Yes |
| 29 | Midboard and Lower Relay | HARD | Couple an upper horizontal cycle to a lower vertical cycle. | 8 / 23 | 10 | 2: `h-bridge`, `h-lower-crossing` | 8,727 | 10 / 11–12 / 13+ | Yes |
| 30 | Reversed Midboard Relay | HARD | Reverse the paired cycles and vary the target/blocker footprints. | 8 / 20 | 10 | 2: `h-bridge`, `h-lower-crossing` | 13,058 | 10 / 11–12 / 13+ | Yes |

### Phase 10 disposition

Tasks 83–88 and 90–93 are complete against the tested assets. Task 89 was intentionally skipped because a generator is optional and handcrafted, solver-verified production levels were the priority. Difficulty distribution is 10 EASY, 10 MEDIUM, and 10 HARD. The first 10 levels teach exit choice without forced repositioning, levels 11–20 require one relocation in varied horizontal/vertical cycles, and levels 21–30 require two relocations across paired cycles, including mixed-axis designs. The catalog has no exact duplicate layouts under the ID-independent fingerprint and no deadlocks or invalid levels. The hard set shares the paired-cycle theme by design; later variety can come from independent mechanics, but it does not undermine the tested progression. No physical-device playtest was performed for this solver/level-design work.
