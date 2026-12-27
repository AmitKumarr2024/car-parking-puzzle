# Car movement invariants

- A horizontal vehicle must never change its logical row, and a vertical vehicle must never change its logical column.
- Convert pointer input from screen coordinates through the active GameScreen viewport and shared board geometry. Do not duplicate or approximate the screen-to-cell transform.
- A drag moves only the selected vehicle, one logical cell per cell of pointer movement along its lane, until a visible blocker or board edge. Every unobstructed cell must remain reachable in either direction.
- Hit-testing and drawing must use the same effective vehicle position. Do not apply bumper/contact offsets to a car during gameplay movement; any post-release lane-only visual adjustment must be explicit and covered by screen-path tests.
- On release, snap to the nearest legal cell and keep the drawn position aligned with the saved position. Do not reject a legal in-board drag candidate on release.
- Automated drag tests must start from screen coordinates and exercise the GameScreen touch path. Cover every production level, multiple board dimensions and screen aspect ratios, both movement directions, and assert axis invariance, no other-vehicle movement, no overlap, legal bounds, and settled render/state alignment.
