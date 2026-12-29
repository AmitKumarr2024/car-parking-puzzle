# Asset catalog

All art below is the downloaded standalone playable-ad asset library copied into this project. No PNG/JPG/SVG/font/audio asset from the Android project is referenced. Dimensions are source pixel dimensions.

Canvas sprites are rendered at a consistent approximately 1.87:1 length-to-width footprint, and vehicles in the playable level use two-cell lengths to avoid stretched long-car proportions.

## Cars — `assets/cars/`

| File | Dimensions | Purpose and use |
| --- | ---: | --- |
| `car_blue_top.png` | 128 × 234 | Blue vertical vehicle sprite on the Canvas board. |
| `car_green_top.png` | 128 × 234 | Green vertical vehicle sprite on the Canvas board. |
| `car_orange_top.png` | 148 × 234 | Orange horizontal vehicle sprite, rotated in Canvas. |
| `car_pink_top.png` | 128 × 234 | Pink horizontal blocking vehicle, rotated in Canvas. |
| `car_purple_top.png` | 128 × 234 | Purple vertical vehicle sprite on the Canvas board. |
| `car_red_top.png` | 137 × 234 | Red target vehicle, rotated in Canvas and used for the exit objective. |
| `car_yellow_top.png` | 129 × 234 | Yellow horizontal vehicle, rotated in Canvas. |

## Background and environment — `assets/backgrounds/`

| File | Dimensions | Purpose and use |
| --- | ---: | --- |
| `bush.png` | 130 × 100 | Decorative landscaping around the Canvas board. |
| `hedge.png` | 154 × 76 | Decorative hedge above the Canvas board. |
| `parking_lot_empty.png` | 300 × 238 | Home-screen background. |
| `parking_lot_with_cars.png` | 322 × 238 | Level-selection preview card. |
| `rocks.png` | 140 × 96 | Decorative landscaping around the Canvas board. |
| `road_corner_tile.png` | 146 × 129 | Optional environment tile retained for additional levels. |
| `road_end_tile.png` | 142 × 127 | Optional environment tile retained for additional levels. |
| `road_intersection_tile.png` | 156 × 144 | Optional environment tile retained for additional levels. |
| `road_straight_tile.png` | 134 × 127 | Optional environment tile retained for additional levels. |
| `street_lamp.png` | 95 × 110 | Decorative landscaping beside the Canvas board. |

## Interface — `assets/ui/`

| File | Dimensions | Purpose and use |
| --- | ---: | --- |
| `button_home.png` | 242 × 110 | Home navigation and victory-screen home action. |
| `button_install_now.png` | 367 × 110 | Prominent victory-screen install call to action. |
| `button_next.png` | 246 × 110 | Level-selection continue action. |
| `button_play.png` | 388 × 110 | Home-screen Play action. |
| `button_replay.png` | 256 × 110 | Victory-screen replay action. |
| `hud_cars_counter.png` | 217 × 100 | HUD art for future level variants. |
| `hud_level_badge.png` | 158 × 126 | Level indicator on selection and gameplay screens. |
| `hud_moves_counter.png` | 240 × 100 | Optional static counter art; the game uses live HTML moves so its sample value is not shown. |
| `icon_help.png` | 104 × 99 | Optional help control art. |
| `icon_info.png` | 104 × 99 | Optional information control art. |
| `icon_music.png` | 104 × 99 | Optional music control art. |
| `icon_pause.png` | 104 × 99 | Gameplay pause action. |
| `icon_play.png` | 104 × 99 | Optional play/resume control art. |
| `icon_settings.png` | 106 × 99 | Optional settings control art. |
| `icon_sound_off.png` | 104 × 99 | Optional muted-sound control art. |
| `icon_sound_on.png` | 104 × 99 | Optional sound control art. |
| `logo_car_parking_puzzle.png` | 536 × 238 | Home-screen game branding. |
| `panel_how_to_play.png` | 403 × 288 | Tutorial visual. |
| `panel_level_failed.png` | 348 × 272 | Retained art; no failure screen is used because this puzzle has no failure condition. |
| `panel_paused.png` | 360 × 288 | Pause overlay art; transparent, accessible hit areas activate the three depicted controls without duplicating their labels. |
| `panel_victory.png` | 386 × 294 | Victory stars and banner; the lower, unimplemented `+300` reward area is cropped from view. |
| `parking_exit_marker.png` | 140 × 127 | Canvas exit marker and gameplay footer icon. |
| `parking_sign.png` | 92 × 96 | Optional environment sign. |
| `road_barrier.png` | 146 × 76 | Optional environment decoration. |
| `traffic_cone.png` | 110 × 100 | Optional environment decoration. |

## Source reference — `assets/source/`

| File | Dimensions | Purpose and use |
| --- | ---: | --- |
| `source_asset_sheet.png` | 1536 × 1024 | Downloaded art reference sheet; not loaded by the game and excluded from the production ZIP. |
