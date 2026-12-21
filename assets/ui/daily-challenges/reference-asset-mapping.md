# Daily Challenges Reference Asset Mapping

The standalone components below were cropped from the user-provided transparent UI sheet (`Pasted Image 2.png`, 1152 x 768). Crop coordinates use `[left, top, right, bottom)` pixel bounds.

| Asset | Source crop | Treatment / use |
| --- | --- | --- |
| `title-badge.png` | `[315, 0, 838, 143)` | Static title and laurel badge. |
| `calendar-icon.png` | `[190, 0, 300, 122)` | Decorative calendar/checkmark above the title. |
| `top-back-button.png` | `[51, 13, 165, 119)` | Top-left back control. |
| `coin-balance-pill.png` | `[848, 10, 1110, 108)` | Sample balance text removed; current balance is drawn from `CoinWalletRepository`. |
| `streak-frame.png` | `[95, 132, 523, 224)` | Sample streak text reconstructed from adjacent background pixels; flame and information icon remain. |
| `milestone-track.png` | `[537, 129, 1062, 245)` | Complete fixed 1/3/5/7-day gift-track component; streak count remains live. |
| `challenge-frame.png` | `[153, 243, 997, 347)` | Inner content cleared; live card content is rendered separately over the frame. |
| `challenge-face.png` | Same as `challenge-frame.png` | Rounded glossy navy gradient face, rendered under the reference frame and live card content. |
| `challenge-levels.png` | `[201, 257, 288, 333)` | Complete-level illustration; source panel background removed. |
| `challenge-vehicles.png` | `[194, 356, 291, 430)` | Vehicle-exit illustration; source panel background removed. |
| `challenge-time.png` | `[200, 453, 288, 538)` | Timed-level illustration; source panel background removed. |
| `challenge-clear.png` | `[198, 554, 292, 637)` | Clear-run illustration; source panel background removed. |
| `challenge-separator.png` | `[306, 260, 316, 332)` | Cyan divider between card content columns. |
| `progress-fill.png` | `[331, 303, 627, 331)` | Glossy green bar, drawn to the live progress fraction. |
| `progress-track.png` | Same as `progress-fill.png` | Recolored to a dark blue track while preserving the original alpha and silhouette. |
| `claim-button.png` | `[794, 265, 956, 328)` | Sample `CLAIM` lettering removed; claim state is rendered from challenge progress. |
| `footer-gift.png` | `[218, 669, 310, 756)` | Gift illustration separated from its purple button face. |
| `footer-back.png` | `[604, 653, 961, 768)` | Static footer back button. |

`ui/icons/coin-icon.png` is reused for challenge reward amounts. The wallet pill and claim button use nine-patch rendering so their rounded edges remain proportionate at responsive sizes. No campaign, challenge, streak, reward, or persistence rules are encoded in these image assets.
