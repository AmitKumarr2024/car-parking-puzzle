# Level Select Reference Asset Mapping

The supplied transparent PNG sheet (`Pasted Image.png`, 1152 × 768) was used as the source for the new selected-level artwork. Crops preserve the source pixels and alpha channel; no complete sheet is packaged.

## Extracted Assets

Coordinates are half-open source rectangles: `(left, top)–(right, bottom)`.

| Component | PNG | Source rectangle | Output size | Preparation |
|---|---|---:|---:|---|
| Coin balance pill | `coin-balance-pill.png` | `(545, 39)–(760, 124)` | 215 × 85 | Cleared example text; runtime draws the live wallet balance. |
| Level number and laurel header | `selected-level-header.png` | `(532, 221)–(849, 326)` | 317 × 105 | Cleared the example `05`; runtime draws the selected level number. |
| Parking preview | `selected-level-preview.png` | `(526, 324)–(1030, 474)` | 504 × 150 | Preserved as supplied, including transparency. |
| Grid-size stat card | `selected-level-stat-grid.png` | `(546, 473)–(693, 563)` | 147 × 90 | Replaced example `6 × 6` with the card face; runtime draws board dimensions. |
| Cars stat card | `selected-level-stat-cars.png` | `(700, 473)–(839, 563)` | 139 × 90 | Replaced example `8` with the card face; runtime draws the vehicle count. |
| Best-moves stat card | `selected-level-stat-best-moves.png` | `(849, 473)–(997, 563)` | 148 × 90 | Replaced example `18` with the card face; runtime draws the saved best or an empty marker. |
| Objective panel | `selected-level-objective.png` | `(543, 561)–(992, 670)` | 449 × 109 | Generic objective copy is retained. |
| Play Level button | `selected-level-play.png` | `(565, 668)–(974, 762)` | 409 × 94 | Generic button artwork and label are retained. |
| Close button | `selected-level-close.png` | `(1066, 238)–(1142, 318)` | 76 × 80 | Preserved as supplied. |
| Earned star | `selected-level-star-full.png` | `(877, 251)–(938, 313)` | 61 × 62 | Preserved as supplied. |
| Unfilled star | `selected-level-star-empty.png` | `(985, 251)–(1049, 313)` | 64 × 62 | Preserved as supplied. |

## Reused Project Assets

| Reference component | Existing project asset or renderer |
|---|---|
| Back button | `ui/about/about-back-button.png` |
| Centered Level Select logo | `ui/level-select/header.png` |
| Challenge Ready banner | `ui/level-select/challenge-ready.png` |
| Pack tab faces and locks | `ui/level-select/tile-background-tight.png`, `ui/level-select/lock-tight.png`; pack labels and completion counts remain dynamic. |
| Main grid and selected-level panel | `ui/level-select/panel.png`, rendered with the existing nine-patch helper. |
| Level cards | Existing `LevelSelectionScreen` card renderer, `ui/level-select/tile-background-tight.png`, and the existing full/empty tight stars and lock. |
| Previous/next arrows | `ui/level-select/page-previous.png`, `ui/level-select/page-next.png` |
| Pagination | Existing page-dot renderer and `ui/level-select/page-info.png`; page text remains dynamic. |
| Bottom instruction | `ui/level-select/tap-to-play.png` |

The stats bind to the selected `LevelDefinition` and `LevelProgressRepository`: board rows/columns, vehicle count, saved best moves, and earned stars. The wallet pill reads the existing `CoinWalletRepository`. No reference sample value is used as player or level data.

All extracted PNGs are registered through `UiAssetCatalog`; the Android asset-copy task already includes `ui/level-select/*.png`.
