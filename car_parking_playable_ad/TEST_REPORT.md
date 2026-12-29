# Test report

## Automated checks

- `npm test` — 10 tests passed. Covers authored-level bounds/overlaps, legal movement and blocker stopping, movement in both lane directions, a known complete solution, no premature victory, and screen-coordinate touch drags on 6×6 and 8×8 boards across portrait and landscape viewports.
- `npm run package` — validated 63 files, 2,332,558 bytes (2.22 MiB), CRC OK, `index.html` at the ZIP root, and the unused source sheet excluded; below the 5 MiB limit.
- Interactive browser flow — home, level selection, tutorial, game, pause/resume, five-move solve, victory, install fallback, replay/reset, and home navigation all worked. A separate run solved the puzzle in the intended 3 moves.
- Responsive browser checks — no document overflow at 320×568, 480×320, 1024×768, and 1280×720; the narrow victory layout also keeps all buttons within the viewport.
- Browser runtime — no JavaScript page errors or missing-asset error screen observed.

## Scope and limitations

- The single production puzzle is solvable in three moves: slide pink left, blue down, then red to the right edge.
- The puzzle has no failure condition, so there is no failure screen.
- Google Ads upload approval, account eligibility, and real Exit API destination behavior are not locally testable. The local missing-destination fallback was verified after disabling the API in the browser.
- The actual Play Store destination is not known and must be configured before release.
