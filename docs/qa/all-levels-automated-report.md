# Automated QA: Production Levels 1–30

**Run date:** 2026-12-19  
**Result:** 30 levels PASS for the checks listed below; 0 FAIL; 0 NOT TESTED in the per-level matrix. Scope limitations are listed separately and are not represented as passes.

## Summary

- Loaded the 30 production JSON files from `android/src/main/assets/levels/`. Their IDs, required fields, schema version, and 12-row × 8-column board shape passed catalog validation. Board validation and catalog tests cover vehicle footprint bounds, overlap, exit alignment, route connectivity, and declared optimal move counts.
- BFS found and replayed a valid full-clear solution for every level, matching each declared `optimalMoves` value. The search uses the production movement rules and a 250,000-state limit.
- Runtime road/departure-layout tests validate access routes for production vehicles and connected outlets. Added deterministic integration coverage for pedestrian clearance on every exit in each level's BFS solution, plus simultaneously available departures where the solution state supports them.
- HUD number formatting is covered for Level 1 through Level 30; the actual current `level.id` is supplied by gameplay rendering. Responsive layout tests include 720×1600.
- Full core test suite: **251 tests, 0 failures, 0 errors, 0 skipped**. `:core:build`: **PASS**.
- `.\scripts\build-android.ps1`: **PASS**. APK: `android/build/outputs/apk/debug/startup-loading-debug.apk`, 46,280,204 bytes, SHA-256 `2360EAAFEE8715D09E0C7C0E70BE6A433D80F74CFD2E136CF8B1207212848D8F`.
- No physical-device install or gameplay was performed for this QA run. No device screenshots were captured.

## Per-level results

`JSON` includes catalog schema/board/footprint checks; `Solvability` gives the shortest BFS action count; `Exits` covers alignment, route connectivity, and vehicle departures; `Pedestrian` covers the runtime-generated corridor/crossing simulation; `HUD` covers the level-number format.

| Level | JSON | Solvability | Exits | Pedestrian | HUD number | Result |
|---:|---|---|---|---|---|---|
| 01 | PASS | PASS (11 moves) | PASS | PASS | PASS (01) | PASS |
| 02 | PASS | PASS (2 moves) | PASS | PASS | PASS (02) | PASS |
| 03 | PASS | PASS (3 moves) | PASS | PASS | PASS (03) | PASS |
| 04 | PASS | PASS (4 moves) | PASS | PASS | PASS (04) | PASS |
| 05 | PASS | PASS (4 moves) | PASS | PASS | PASS (05) | PASS |
| 06 | PASS | PASS (3 moves) | PASS | PASS | PASS (06) | PASS |
| 07 | PASS | PASS (3 moves) | PASS | PASS | PASS (07) | PASS |
| 08 | PASS | PASS (4 moves) | PASS | PASS | PASS (08) | PASS |
| 09 | PASS | PASS (2 moves) | PASS | PASS | PASS (09) | PASS |
| 10 | PASS | PASS (4 moves) | PASS | PASS | PASS (10) | PASS |
| 11 | PASS | PASS (5 moves) | PASS | PASS | PASS (11) | PASS |
| 12 | PASS | PASS (5 moves) | PASS | PASS | PASS (12) | PASS |
| 13 | PASS | PASS (5 moves) | PASS | PASS | PASS (13) | PASS |
| 14 | PASS | PASS (5 moves) | PASS | PASS | PASS (14) | PASS |
| 15 | PASS | PASS (5 moves) | PASS | PASS | PASS (15) | PASS |
| 16 | PASS | PASS (5 moves) | PASS | PASS | PASS (16) | PASS |
| 17 | PASS | PASS (5 moves) | PASS | PASS | PASS (17) | PASS |
| 18 | PASS | PASS (5 moves) | PASS | PASS | PASS (18) | PASS |
| 19 | PASS | PASS (5 moves) | PASS | PASS | PASS (19) | PASS |
| 20 | PASS | PASS (5 moves) | PASS | PASS | PASS (20) | PASS |
| 21 | PASS | PASS (10 moves) | PASS | PASS | PASS (21) | PASS |
| 22 | PASS | PASS (10 moves) | PASS | PASS | PASS (22) | PASS |
| 23 | PASS | PASS (10 moves) | PASS | PASS | PASS (23) | PASS |
| 24 | PASS | PASS (10 moves) | PASS | PASS | PASS (24) | PASS |
| 25 | PASS | PASS (10 moves) | PASS | PASS | PASS (25) | PASS |
| 26 | PASS | PASS (10 moves) | PASS | PASS | PASS (26) | PASS |
| 27 | PASS | PASS (10 moves) | PASS | PASS | PASS (27) | PASS |
| 28 | PASS | PASS (10 moves) | PASS | PASS | PASS (28) | PASS |
| 29 | PASS | PASS (10 moves) | PASS | PASS | PASS (29) | PASS |
| 30 | PASS | PASS (10 moves) | PASS | PASS | PASS (30) | PASS |

## Findings and coverage details

### Level definitions and puzzle solutions

The production catalog validator enforces the 12×8 board, schema version 5 or newer, structural validity, aligned exits, connected road routes, solvability, and exact agreement between BFS and `optimalMoves`. The existing repository tests load and replay the complete catalog. No level is unsolvable or has an invalid declared optimum.

Level 2 is intentionally a two-vehicle tutorial, not an incomplete board. Its two vehicles have valid connected exits and BFS completes it in two actions. The existing Level 2 repository test preserves that intended design; no vehicles or level JSON were changed.

No exact duplicate layouts were reported. A structural similarity probe ranked Levels 22 and 25 highest: they share 7 of 9 distinct vehicle-placement features and all 7 exits (weighted score 0.822 using 80% placement Jaccard and 20% exit Jaccard). They differ in one non-target horizontal blocker’s position/length. The design notes describe a shared paired-cycle theme, and the project has no defined similarity threshold, so this is a review candidate rather than a failure.

### Pedestrian and vehicle coordination

`ExitDrivePathTest` now simulates each production level's BFS solution exits with a pedestrian occupying the generated exit crossing. The vehicle waits, the pedestrian simulation clears the crossing, and the departure completes. A second all-level test exercises concurrent exits whenever the chosen solution state makes multiple exits available. Deterministic regressions cover yielding/resuming, crossing clearance, a complete rollback after a prolonged block, three successive retries after restoration, and queued departures.

**Important scope distinction:** production JSON `pedestrianNavigation` values are parsed and structurally validated, but the current runtime does not consume those declarations. Runtime walkers are created from generated `PedestrianLayout` routes, and those generated routes are what the all-level pedestrian simulations exercise. Executing the JSON-declared spawn/route semantics is therefore **NOT TESTED** for all 30 levels; the table's pedestrian PASS refers only to the current runtime-generated corridors.

The previously fixed crossing deadlock root cause was a walker pacing along the vehicle exit axis inside the crosswalk occupancy bounds. The runtime route now crosses exit lanes transversely and patrols the board-side sidewalk, allowing a clear interval. This QA pass added regression coverage and did not change gameplay implementation or level data.

### HUD and lifecycle

Automated tests cover formatting IDs `level-1` through `level-30` as `01`–`30`, and responsive HUD bounds at 720×1600. Gameplay rendering reads the active level ID. Automated screen-render assertions do **not** independently exercise HUD updates on level entry, restart, pause/resume, or loading transitions; rendered label/number/star pixel overlap is also not covered by a screenshot/golden test. Those lifecycle and pixel-level checks are **NOT TESTED** in this run.

### Regression and builds

The complete core suite passed: 251 tests, no failures, errors, or skips. This includes puzzle movement/exit and progress tests, level catalog/BFS checks, pedestrian/traffic tests, HUD formatting/layout tests, and the new all-level exit/crossing simulations. The core build and the existing isolated Android build workflow both succeeded.

Physical device results: **NOT TESTED**. The successful Android build is not evidence of installation or gameplay on a Galaxy M12.

## Files changed for this QA task

- `core/src/test/kotlin/com/traffic/escape/compat/ExitDrivePathTest.kt` — all-level crossing-clearance and concurrent-departure integration tests.
- `docs/qa/all-levels-automated-report.md` — this report.
- `DEVELOPMENT_STATUS.md` and `CHANGELOG.md` — verified test/build results and limitations.
