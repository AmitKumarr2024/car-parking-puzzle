package com.traffic.escape.compat.ui

import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.assets.loaders.TextureLoader
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Texture

data class UiSprite(
    val id: String,
    val path: String,
    val width: Int,
    val height: Int
)

internal const val SETTINGS_ICON_GEAR_PATH = "ui/icons/settings/settings-gear.png"
internal const val SETTINGS_ICON_SOUND_PATH = "ui/icons/settings/sound.png"
internal const val SETTINGS_ICON_MUSIC_PATH = "ui/icons/settings/music.png"
internal const val SETTINGS_ICON_VIBRATION_PATH = "ui/icons/settings/vibration.png"
internal const val SETTINGS_ICON_NOTIFICATIONS_PATH = "ui/icons/settings/notifications.png"
internal const val SETTINGS_ICON_BACK_PATH = "ui/icons/settings/back.png"
internal const val SETTINGS_ICON_FORWARD_PATH = "ui/icons/settings/forward.png"
internal const val SETTINGS_ICON_REDUCED_MOTION_PATH = "ui/icons/settings/reduced-motion.png"
internal const val SETTINGS_ICON_PARTICLES_PATH = "ui/icons/settings/particles.png"
internal const val SETTINGS_ICON_PREMIUM_PATH = "ui/icons/settings/premium.png"
internal const val SETTINGS_ICON_PRIVACY_PATH = "ui/icons/settings/privacy.png"
internal const val SETTINGS_ICON_ABOUT_PATH = "ui/icons/settings/about.png"
internal const val SETTINGS_ICON_CLOCK_PATH = "ui/icons/settings/clock.png"
internal const val PREMIUM_ICON_NO_ADS_PATH = "ui/icons/premium/remove-ads.png"
internal const val PREMIUM_ICON_INFINITY_PATH = "ui/icons/premium/infinity.png"
internal const val PREMIUM_ICON_CROWN_PATH = "ui/icons/premium/crown.png"
internal const val PREMIUM_ICON_CROWN_GOLD_PATH = "ui/icons/premium/crown-gold.png"

object UiAssetCatalog {
    val sprites = listOf(
        UiSprite("splash-scene", "ui/brand/splash-scene.jpg", 1024, 1536),
        UiSprite("startup-splash-screen", "ui/splash/startup-splash-screen.png", 1024, 1536),
        UiSprite("splash-logo", "ui/splash/logo.png", 770, 501),
        UiSprite("splash-car", "ui/splash/red-sports-car.png", 738, 383),
        UiSprite("splash-parking-sign", "ui/splash/parking-sign.png", 160, 301),
        UiSprite("splash-cone-left", "ui/splash/traffic-cone-left.png", 161, 207),
        UiSprite("splash-cone-right", "ui/splash/traffic-cone-right.png", 137, 212),
        UiSprite("home-parking-scene", "ui/brand/home-parking-scene.png", 1024, 1536),
        UiSprite("loading-logo", "ui/loading/logo.png", 552, 243),
        UiSprite("loading-parking-board", "ui/loading/parking-board.png", 557, 326),
        UiSprite("loading-progress-frame", "ui/loading/progress-frame.png", 563, 105),
        UiSprite("loading-tip-frame", "ui/loading/tip-frame.png", 565, 120),
        UiSprite("loading-car-indicator", "ui/loading/car-blue.png", 190, 110),
        UiSprite("loading-lightbulb", "ui/loading/lightbulb.png", 135, 93),
        UiSprite("loading-foliage", "ui/loading/foliage.png", 210, 90),
        UiSprite("loading-traffic-cone", "ui/loading/traffic-cone.png", 142, 122),
        UiSprite("loading-ambient-glow", "ui/loading/ambient-glow.png", 208, 181),
        UiSprite("startup-gear-left", "ui/startup/02_gear_left.png", 65, 71),
        UiSprite("startup-gear-center", "ui/startup/02_gear_center.png", 84, 99),
        UiSprite("startup-gear-right", "ui/startup/02_gear_right.png", 66, 71),
        UiSprite("startup-tagline", "ui/startup/03_park_move_solve_banner.png", 479, 59),
        UiSprite("startup-starting-up", "ui/startup/09_starting_up_text.png", 294, 63),
        UiSprite("startup-load-assets", "ui/startup/10_load_assets_step.png", 97, 87),
        UiSprite("startup-prepare-game", "ui/startup/11_prepare_game_step.png", 94, 87),
        UiSprite("startup-ready-to-play", "ui/startup/12_ready_to_play_step.png", 97, 87),
        UiSprite("startup-progress-frame", "ui/startup/13_progress_bar_frame.png", 549, 86),
        UiSprite("startup-progress-fill", "ui/startup/14_progress_bar_fill.png", 388, 70),
        UiSprite("startup-checkmark", "ui/startup/checkmark.png", 40, 40),
        UiSprite("tutorial-background", "ui/tutorial/tutorial-background.png", 769, 1220),
        UiSprite("tutorial-panel", "ui/tutorial/tutorial-panel.png", 285, 394),
        UiSprite("tutorial-title-badge", "ui/tutorial/tutorial-title-badge.png", 315, 124),
        UiSprite("tutorial-checker-left", "ui/tutorial/tutorial-checker-left.png", 77, 43),
        UiSprite("tutorial-checker-right", "ui/tutorial/tutorial-checker-right.png", 80, 44),
        UiSprite("tutorial-instruction", "ui/tutorial/tutorial-instruction.png", 477, 94),
        UiSprite("tutorial-completion-tip", "ui/tutorial/tutorial-completion-tip.png", 395, 94),
        UiSprite("tutorial-board-reference", "ui/tutorial/tutorial-board-reference.png", 588, 371),
        UiSprite("tutorial-start-button", "ui/tutorial/tutorial-start-button.png", 840, 200),
        UiSprite("tutorial-tap-hand", "ui/tutorial/tutorial-tap-hand.png", 84, 96),
        UiSprite("tutorial-move-arrow", "ui/tutorial/tutorial-move-arrow.png", 140, 79),
        UiSprite("tutorial-button-previous", "ui/tutorial/tutorial-button-previous.png", 102, 90),
        UiSprite("tutorial-button-next", "ui/tutorial/tutorial-button-next.png", 103, 90),
        UiSprite("tutorial-dot-active", "ui/tutorial/tutorial-dot-active.png", 47, 48),
        UiSprite("tutorial-dot-inactive", "ui/tutorial/tutorial-dot-inactive.png", 49, 48),
        UiSprite("home-title", "ui/brand/home-title.png", 1536, 768),
        UiSprite("home-hud-calendar", "ui/home-hud/calendar-icon.png", 160, 180),
        UiSprite("home-hud-trophy", "ui/home-hud/trophy-star.png", 114, 110),
        UiSprite("home-hud-wallet-background", "ui/home-hud/wallet-background.png", 1200, 392),
        UiSprite("home-hud-events-button", "ui/home-hud/events-button.png", 1000, 415),
        UiSprite("home-hud-awards-button", "ui/home-hud/awards-button.png", 988, 413),
        UiSprite("home-hud-plus-button", "ui/home-hud/plus-button.png", 512, 512),
        UiSprite("home-info-button", "ui/buttons/home-info-button.png", 646, 648),
        UiSprite("home-settings-button", "ui/buttons/home-settings-button.png", 646, 648),
        UiSprite("splash-puzzle", "ui/brand/splash-puzzle.png", 640, 640),
        UiSprite("game-icon", "ui/brand/game-icon.png", 640, 640),
        UiSprite("restart-button", "ui/buttons/restart-button.png", 126, 132),
        UiSprite("hint-button", "ui/buttons/hint-button.png", 127, 133),
        UiSprite("pause-button", "ui/buttons/pause-button.png", 118, 133),
        UiSprite("gameplay-background", "ui/hud/gameplay-background.png", 720, 1600),
        UiSprite("gameplay-top-hud-pause", GameplayTopHud.PAUSE_ART_PATH, 267, 252),
        UiSprite("gameplay-top-hud-moves", GameplayTopHud.MOVES_ART_PATH, 524, 252),
        UiSprite("gameplay-top-hud-level", GameplayTopHud.LEVEL_ART_PATH, 422, 288),
        UiSprite("gameplay-top-hud-cars", GameplayTopHud.CARS_ART_PATH, 519, 252),
        UiSprite("gameplay-top-hud-restart", GameplayTopHud.RESTART_ART_PATH, 298, 252),
        UiSprite("gameplay-top-hud-star", GameplayTopHud.STAR_ART_PATH, 64, 44),
        UiSprite("gameplay-pause-button", "ui/hud/gameplay-pause-button.png", 274, 289),
        UiSprite("gameplay-restart-button", "ui/hud/gameplay-restart-button.png", 299, 289),
        UiSprite("gameplay-laurel-left", "ui/hud/gameplay-laurel-left.png", 40, 68),
        UiSprite("gameplay-laurel-right", "ui/hud/gameplay-laurel-right.png", 40, 68),
        UiSprite("gameplay-hint-message-panel", "ui/hud/gameplay-hint-message-panel.png", 2172, 724),
        UiSprite("gameplay-coin-icon", "ui/hud/gameplay-coin-icon.png", 134, 140),
        UiSprite("gameplay-plus-button", "ui/hud/gameplay-plus-button.png", 131, 130),
        UiSprite("gameplay-popup-panel", "ui/hud/gameplay-popup-panel.png", 806, 367),
        UiSprite("gameplay-popup-icon-frame", "ui/hud/gameplay-popup-icon-frame.png", 180, 167),
        UiSprite("gameplay-popup-cost-row", "ui/hud/gameplay-popup-cost-row.png", 327, 71),
        UiSprite("gameplay-popup-available-row", "ui/hud/gameplay-popup-available-row.png", 327, 67),
        UiSprite("gameplay-popup-use-button", "ui/hud/gameplay-popup-use-button.png", 348, 112),
        UiSprite("gameplay-popup-slow-motion-panel", "ui/hud/gameplay-popup-slow-motion-panel.png", 940, 500),
        UiSprite("gameplay-popup-slow-motion-title", "ui/hud/gameplay-popup-slow-motion-title.png", 441, 86),
        UiSprite("gameplay-popup-slow-motion-icon", "ui/hud/gameplay-popup-slow-motion-icon.png", 201, 201),
        UiSprite("gameplay-popup-coin-star", "ui/hud/gameplay-popup-coin-star.png", 104, 104),
        UiSprite("gameplay-popup-lightning", "ui/hud/gameplay-popup-lightning.png", 87, 119),
        UiSprite("gameplay-popup-info-bar", "ui/hud/gameplay-popup-info-bar.png", 963, 119),
        UiSprite("gameplay-popup-use-green", "ui/hud/gameplay-popup-use-green.png", 655, 166),
        UiSprite("gameplay-popup-use-blue", "ui/hud/gameplay-popup-use-blue.png", 655, 166),
        UiSprite("gameplay-popup-divider-cyan", "ui/hud/gameplay-popup-divider-cyan.png", 30, 143),
        UiSprite("gameplay-popup-hint-use", "ui/hud/gameplay-popup-hint-use.png", 527, 194),
        UiSprite("gameplay-popup-hint-ad", "ui/hud/gameplay-popup-hint-ad.png", 523, 217),
        UiSprite("gameplay-popup-clear-path-use", "ui/hud/gameplay-popup-clear-path-use.png", 505, 152),
        UiSprite("gameplay-popup-clear-path-ad", "ui/hud/gameplay-popup-clear-path-ad.png", 511, 167),
        UiSprite("gameplay-popup-slow-motion-use", "ui/hud/gameplay-popup-slow-motion-use.png", 528, 156),
        UiSprite("gameplay-popup-slow-motion-ad", "ui/hud/gameplay-popup-slow-motion-ad.png", 517, 167),
        UiSprite("gameplay-popup-undo-use", "ui/hud/gameplay-popup-undo-use.png", 524, 146),
        UiSprite("gameplay-footer-undo", "ui/hud/gameplay-footer-undo.png", 164, 170),
        UiSprite("gameplay-footer-clear-path", "ui/hud/gameplay-footer-clear-path.png", 171, 170),
        UiSprite("gameplay-footer-slow-motion", "ui/hud/gameplay-footer-slow-motion.png", 167, 170),
        UiSprite("gameplay-footer-hint", "ui/hud/gameplay-footer-hint.png", 165, 170),
        UiSprite("resume-button", "ui/buttons/resume-button.png", 120, 131),
        UiSprite("home-button", "ui/buttons/home-button.png", 113, 124),
        UiSprite("back-button", "ui/buttons/back-button.png", 112, 119),
        UiSprite("pause-panel", "ui/pause/pause-panel.png", 500, 640),
        UiSprite("pause-header", "ui/pause/pause-header.png", 475, 224),
        UiSprite("pause-resume-button", "ui/pause/pause-resume-button.png", 475, 100),
        UiSprite("pause-restart-button", "ui/pause/pause-restart-button.png", 475, 98),
        UiSprite("pause-settings-button", "ui/pause/pause-settings-button.png", 475, 97),
        UiSprite("pause-home-button", "ui/pause/pause-home-button.png", 475, 104),
        UiSprite("pause-boosters-button", "ui/pause/pause-boosters-button.png", 950, 200),
        UiSprite("home-play-button", "ui/buttons/home-play-button.png", 501, 158),
        UiSprite("home-play-arrow", "ui/buttons/home-play-arrow.png", 88, 96),
        UiSprite("home-levels-button", "ui/buttons/home-levels-button.png", 1077, 365),
        UiSprite("home-how-to-play-button", "ui/buttons/home-how-to-play-button.png", 1077, 365),
        UiSprite("home-about-button", "ui/buttons/home-about-button.png", 685, 500),
        UiSprite("home-rate-button", "ui/buttons/home-rate-button.png", 685, 500),
        UiSprite("home-exit-button", "ui/buttons/home-exit-button.png", 685, 500),
        UiSprite("play-button", "ui/buttons/play-button.png", 297, 140),
        UiSprite("counter-bar", "ui/hud/counter-bar.png", 681, 97),
        UiSprite("settings-icon", "ui/icons/settings-icon.png", 119, 129),
        UiSprite("coin-icon", "ui/icons/coin-icon.png", 112, 112),
        UiSprite("star-gold", "ui/icons/star-gold.png", 96, 94),
        UiSprite("star-silver", "ui/icons/star-silver.png", 91, 90),
        UiSprite("star-outline", "ui/icons/star-outline.png", 89, 89),
        UiSprite("trophy-icon", "ui/icons/trophy-icon.png", 159, 118),
        UiSprite("lock-icon", "ui/icons/lock-icon.png", 90, 108),
        UiSprite("sound-on-icon", "ui/icons/sound-on-icon.png", 92, 98),
        UiSprite("sound-off-icon", "ui/icons/sound-off-icon.png", 94, 97),
        UiSprite("music-on-icon", "ui/icons/music-on-icon.png", 92, 98),
        UiSprite("music-off-icon", "ui/icons/music-off-icon.png", 92, 97),
        UiSprite("settings-panel", "ui/settings/settings-panel.png", 400, 144),
        UiSprite("sound-settings-row", "ui/settings/sound-settings-row.png", 394, 66),
        UiSprite("music-settings-row", "ui/settings/music-settings-row.png", 394, 67),
        UiSprite("settings-screen-panel-top", "ui/settings/settings-screen-panel-top.png", 440, 160),
        UiSprite("settings-screen-panel-middle", "ui/settings/settings-screen-panel-middle.png", 440, 450),
        UiSprite("settings-screen-panel-footer", "ui/settings/settings-screen-panel-footer.png", 440, 130),
        UiSprite("settings-screen-header", "ui/settings/settings-screen-header.png", 425, 162),
        UiSprite("settings-screen-back-button", "ui/settings/settings-screen-back-button.png", 125, 118),
        UiSprite("settings-screen-back-button-clean", "ui/settings/settings-screen-back-button-clean.png", 125, 118),
        UiSprite("settings-screen-preferences", "ui/settings/settings-screen-preferences.png", 445, 56),
        UiSprite("settings-screen-sound-row", "ui/settings/settings-screen-sound-row.png", 500, 95),
        UiSprite("settings-screen-music-row", "ui/settings/settings-screen-music-row.png", 500, 90),
        UiSprite("settings-screen-vibration-row", "ui/settings/settings-screen-vibration-row.png", 500, 78),
        UiSprite("settings-screen-feature-row", "ui/settings/settings-screen-feature-row.png", 500, 78),
        UiSprite("settings-screen-privacy-row", "ui/settings/settings-screen-privacy-row.png", 500, 81),
        UiSprite("settings-screen-about-row", "ui/settings/settings-screen-about-row.png", 500, 86),
        UiSprite("settings-screen-switch-on", "ui/settings/settings-screen-switch-on.png", 145, 72),
        UiSprite("settings-screen-switch-off", "ui/settings/settings-screen-switch-off.png", 145, 70),
        UiSprite("settings-icon-gear", SETTINGS_ICON_GEAR_PATH, 100, 100),
        UiSprite("settings-icon-sound", SETTINGS_ICON_SOUND_PATH, 100, 100),
        UiSprite("settings-icon-music", SETTINGS_ICON_MUSIC_PATH, 100, 100),
        UiSprite("settings-icon-vibration", SETTINGS_ICON_VIBRATION_PATH, 100, 100),
        UiSprite("settings-icon-notifications", SETTINGS_ICON_NOTIFICATIONS_PATH, 100, 100),
        UiSprite("settings-icon-back", SETTINGS_ICON_BACK_PATH, 100, 100),
        UiSprite("settings-icon-forward", SETTINGS_ICON_FORWARD_PATH, 100, 100),
        UiSprite("settings-icon-reduced-motion", SETTINGS_ICON_REDUCED_MOTION_PATH, 100, 100),
        UiSprite("settings-icon-particles", SETTINGS_ICON_PARTICLES_PATH, 100, 100),
        UiSprite("settings-icon-premium", SETTINGS_ICON_PREMIUM_PATH, 100, 100),
        UiSprite("settings-icon-privacy", SETTINGS_ICON_PRIVACY_PATH, 100, 100),
        UiSprite("settings-icon-about", SETTINGS_ICON_ABOUT_PATH, 100, 100),
        UiSprite("settings-icon-clock", SETTINGS_ICON_CLOCK_PATH, 100, 100),
        UiSprite("premium-icon-no-ads", PREMIUM_ICON_NO_ADS_PATH, 100, 100),
        UiSprite("premium-icon-infinity", PREMIUM_ICON_INFINITY_PATH, 100, 100),
        UiSprite("premium-icon-crown", PREMIUM_ICON_CROWN_PATH, 100, 100),
        UiSprite("premium-icon-crown-gold", PREMIUM_ICON_CROWN_GOLD_PATH, 100, 100),
        UiSprite("about-background", "ui/about/about-background.png", 198, 330),
        UiSprite("about-panel", "ui/about/about-panel.png", 820, 1272),
        UiSprite("about-header", "ui/about/about-header.png", 205, 84),
        UiSprite("about-back-button", "ui/about/about-back-button.png", 75, 70),
        UiSprite("about-checker-left", "ui/about/about-checker-left.png", 88, 29),
        UiSprite("about-checker-right", "ui/about/about-checker-right.png", 88, 29),
        UiSprite("about-laurel-left", "ui/about/about-laurel-left.png", 54, 54),
        UiSprite("about-laurel-right", "ui/about/about-laurel-right.png", 42, 54),
        UiSprite("about-divider-left", "ui/about/about-divider-left.png", 77, 18),
        UiSprite("about-divider-right", "ui/about/about-divider-right.png", 77, 18),
        UiSprite("about-footer-decoration", "ui/about/about-footer-decoration.png", 312, 50),
        UiSprite("about-game-title", "ui/about/about-game-title.png", 382, 48),
        UiSprite("about-version-tag", "ui/about/about-version-tag.png", 115, 40),
        UiSprite("about-powered-by", "ui/about/about-powered-by.png", 202, 40),
        UiSprite("about-description-panel", "ui/about/about-description-panel.png", 386, 90),
        UiSprite("about-description-text", "ui/about/about-description-text.png", 336, 66),
        UiSprite("about-rate-button", "ui/about/about-rate-button.png", 381, 61),
        UiSprite("about-share-button", "ui/about/about-share-button.png", 381, 61),
        UiSprite("about-contact-button", "ui/about/about-contact-button.png", 381, 61),
        UiSprite("level-select-panel", "ui/level-select/panel.png", 230, 290),
        UiSprite("level-select-header", "ui/level-select/header.png", 291, 100),
        UiSprite("level-select-challenge-ready", "ui/level-select/challenge-ready.png", 288, 52),
        UiSprite("level-select-tap-to-play", "ui/level-select/tap-to-play.png", 302, 58),
        UiSprite("level-select-tile-background", "ui/level-select/tile-background.png", 104, 99),
        UiSprite("level-select-tile-background-tight", "ui/level-select/tile-background-tight.png", 95, 90),
        UiSprite("level-select-star-full-tight", "ui/level-select/star-full-tight.png", 43, 40),
        UiSprite("level-select-star-empty-tight", "ui/level-select/star-empty-tight.png", 42, 40),
        UiSprite("level-select-lock-tight", "ui/level-select/lock-tight.png", 34, 42),
        UiSprite("level-select-page-previous", "ui/level-select/page-previous.png", 63, 75),
        UiSprite("level-select-page-next", "ui/level-select/page-next.png", 64, 75),
        UiSprite("level-select-page-dots", "ui/level-select/page-dots.png", 124, 31),
        UiSprite("level-select-page-info", "ui/level-select/page-info.png", 157, 39),
        UiSprite("level-select-line-left", "ui/level-select/line-left.png", 84, 21),
        UiSprite("level-select-line-right", "ui/level-select/line-right.png", 82, 21),
        UiSprite("level-select-check-left", "ui/level-select/check-left.png", 98, 31),
        UiSprite("level-select-check-right", "ui/level-select/check-right.png", 92, 31),
        UiSprite("level-select-star-full", "ui/level-select/star-full.png", 54, 60),
        UiSprite("level-select-star-empty", "ui/level-select/star-empty.png", 56, 60),
        UiSprite("level-select-star-half", "ui/level-select/star-half.png", 58, 60),
        UiSprite("level-select-lock", "ui/level-select/lock.png", 51, 60),
        UiSprite("level-select-coin-balance-pill", "ui/level-select/coin-balance-pill.png", 215, 85),
        UiSprite("level-select-selected-header", "ui/level-select/selected-level-header.png", 317, 105),
        UiSprite("level-select-selected-preview", "ui/level-select/selected-level-preview.png", 504, 150),
        UiSprite("level-select-selected-stat-grid", "ui/level-select/selected-level-stat-grid.png", 147, 90),
        UiSprite("level-select-selected-stat-cars", "ui/level-select/selected-level-stat-cars.png", 139, 90),
        UiSprite(
            "level-select-selected-stat-best-moves",
            "ui/level-select/selected-level-stat-best-moves.png",
            148,
            90
        ),
        UiSprite("level-select-selected-objective", "ui/level-select/selected-level-objective.png", 449, 109),
        UiSprite("level-select-selected-play", "ui/level-select/selected-level-play.png", 409, 94),
        UiSprite("level-select-selected-star-full", "ui/level-select/selected-level-star-full.png", 61, 62),
        UiSprite("level-select-selected-star-empty", "ui/level-select/selected-level-star-empty.png", 64, 62),
        UiSprite("level-select-challenge-icon", "ui/level-select/challenge-icon.png", 59, 61),
        UiSprite("level-select-tap-icon", "ui/level-select/tap-icon.png", 62, 61),
        UiSprite("level-select-car-icon", "ui/level-select/car-icon.png", 75, 61),
        UiSprite("level-select-bush", "ui/level-select/bush.png", 80, 74),
        UiSprite("level-select-grass", "ui/level-select/grass.png", 82, 67),
        UiSprite("level-select-cloud", "ui/level-select/cloud.png", 77, 39),
        UiSprite("level-select-cloud-large", "ui/level-select/cloud-large.png", 96, 42),
        UiSprite("animated-cloud", "ui/clouds/animated-cloud.png", 768, 384),
        UiSprite("level-card-locked", "ui/level-cards/level-card-locked.png", 160, 202),
        UiSprite("level-card-unlocked-01", "ui/level-cards/level-card-unlocked-01.png", 158, 202),
        UiSprite("level-card-unlocked-02", "ui/level-cards/level-card-unlocked-02.png", 158, 202),
        UiSprite("level-complete-panel", "ui/panels/level-complete-panel.png", 430, 488),
        UiSprite("victory-badge", "ui/badges/victory-badge.png", 225, 230),
        UiSprite("victory-background", "ui/victory/background.png", 342, 407),
        UiSprite("victory-star-gold", "ui/victory/star-gold.png", 204, 206),
        UiSprite("victory-star-empty", "ui/victory/star-empty.png", 208, 205),
        UiSprite("victory-hero", "ui/victory/victory-hero.png", 768, 512),
        UiSprite("victory-ribbon", "ui/victory/ribbon.png", 776, 189),
        UiSprite("victory-stats-panel", "ui/victory/stats-panel.png", 772, 222),
        UiSprite("victory-next-button", "ui/victory/next-button.png", 575, 150),
        UiSprite("victory-trophy", "ui/victory/trophy.png", 302, 207),
        UiSprite("victory-flag-left", "ui/victory/flag-left.png", 156, 158),
        UiSprite("victory-flag-right", "ui/victory/flag-right.png", 157, 159),
        UiSprite("victory-laurel-left", "ui/victory/laurel-left.png", 162, 232),
        UiSprite("victory-laurel-right", "ui/victory/laurel-right.png", 163, 231),
        UiSprite("victory-collect-100-button", "ui/victory/collect-100-button.png", 1074, 479),
        UiSprite("victory-watch-ad-300-button", "ui/victory/watch-ad-300-button.png", 1074, 479),
        UiSprite("reward-coin-star", "ui/reward-collection/reward-coin-star.png", 803, 830),
        UiSprite("reward-wallet-star", "ui/reward-collection/reward-wallet-star.png", 1006, 914),
        UiSprite("victory-reward-panel", "victory_ui_assets/blue_panel_clean.png", 485, 125),
        UiSprite("victory-reward-coin-stack", "victory_ui_assets/coin_reward_clean.png", 188, 120),
        UiSprite("victory-nav-home", "victory_ui_assets/victory_nav_home_clean.png", 164, 131),
        UiSprite("victory-nav-next", "victory_ui_assets/victory_nav_next_clean.png", 282, 131),
        UiSprite("victory-nav-levels", "victory_ui_assets/victory_nav_levels_clean.png", 166, 131),
        UiSprite("victory-popup-art", "victory_ui_assets/victory_popup_dynamic.png", 735, 1195),
        UiSprite("victory-popup-art-1-star", "victory_ui_assets/victory_popup_dynamic_1_star.png", 735, 1195),
        UiSprite("victory-popup-art-2-star", "victory_ui_assets/victory_popup_dynamic_2_star.png", 735, 1195),
        UiSprite("victory-popup-clean", "victory_ui_assets/victory_popup_clean.png", 735, 1195),
        UiSprite("victory-popup-clean-1-star", "victory_ui_assets/victory_popup_clean_1_star.png", 735, 1195),
        UiSprite("victory-popup-clean-2-star", "victory_ui_assets/victory_popup_clean_2_star.png", 735, 1195),
        UiSprite("victory-moves-icon", "ui/victory/moves-icon.png", 231, 163),
        UiSprite("victory-best-moves-icon", "ui/victory/best-moves-icon.png", 217, 163),
        UiSprite("victory-car-icon", "ui/victory/car-icon.png", 212, 163),
        UiSprite("victory-play-icon", "ui/victory/play-icon.png", 117, 120),
        UiSprite("victory-replay-icon", "ui/victory/replay-icon.png", 127, 120),
        UiSprite("victory-levels-icon", "ui/victory/levels-icon.png", 127, 120),
        UiSprite("victory-cannon-left", "ui/victory/cannon-left.png", 96, 81),
        UiSprite("victory-cannon-right", "ui/victory/cannon-right.png", 97, 81),
        UiSprite("victory-rays", "ui/victory/rays.png", 120, 92),
        UiSprite("victory-center-glow", "ui/victory/center-glow.png", 94, 87),
        UiSprite("victory-sparkles", "ui/victory/sparkles.png", 87, 91),
        UiSprite("awards-header", "ui/awards/awards-header.png", 275, 153),
        UiSprite("awards-top-back-button", "ui/awards/top-back-button.png", 100, 95),
        UiSprite("awards-previous-button", "ui/awards/previous-button.png", 198, 70),
        UiSprite("awards-back-button", "ui/awards/footer-back-button.png", 229, 71),
        UiSprite("awards-next-button", "ui/awards/next-button.png", 206, 70),
        UiSprite("awards-stat-levels", "ui/awards/stat-levels.png", 292, 82),
        UiSprite("awards-stat-stars", "ui/awards/stat-stars.png", 277, 82),
        UiSprite("awards-stat-play-time", "ui/awards/stat-play-time.png", 292, 81),
        UiSprite("awards-stat-best-time", "ui/awards/stat-best-time.png", 278, 81),
        UiSprite("awards-stat-total-moves", "ui/awards/stat-total-moves.png", 293, 78),
        UiSprite("awards-stat-daily-streak", "ui/awards/stat-daily-streak.png", 285, 79),
        UiSprite("awards-row-gold", "ui/awards/achievement-row-gold.png", 748, 65),
        UiSprite("awards-row-blue", "ui/awards/achievement-row-blue.png", 748, 59),
        UiSprite("awards-icon-trophy", "ui/awards/icon-trophy.png", 98, 85),
        UiSprite("awards-icon-star-gold", "ui/awards/icon-star-gold.png", 81, 76),
        UiSprite("awards-icon-star-silver", "ui/awards/icon-star-silver.png", 81, 76),
        UiSprite("awards-icon-star-dark", "ui/awards/icon-star-dark.png", 80, 75),
        UiSprite("awards-icon-calendar", "ui/awards/icon-calendar.png", 96, 90),
        UiSprite("awards-icon-rocket", "ui/awards/icon-rocket.png", 92, 87),
        UiSprite("awards-icon-target", "ui/awards/icon-target.png", 93, 83),
        UiSprite("awards-icon-directions", "ui/awards/icon-directions.png", 98, 99),
        UiSprite("awards-icon-puzzle", "ui/awards/icon-puzzle.png", 100, 96),
        UiSprite("awards-icon-stopwatch", "ui/awards/icon-stopwatch.png", 85, 99),
        UiSprite("awards-indicator-claimed", "ui/awards/indicator-claimed.png", 70, 71),
        UiSprite("awards-indicator-locked", "ui/awards/indicator-locked.png", 60, 71),
        UiSprite("awards-progress-track", "ui/awards/progress-track.png", 176, 29),
        UiSprite("awards-progress-fill", "ui/awards/progress-fill.png", 69, 29),
        UiSprite("awards-value-pill", "ui/awards/value-pill.png", 147, 48),
        UiSprite("daily-title-badge", "ui/daily-challenges/title-badge.png", 523, 143),
        UiSprite("daily-calendar-icon", "ui/daily-challenges/calendar-icon.png", 110, 122),
        UiSprite("daily-top-back-button", "ui/daily-challenges/top-back-button.png", 114, 106),
        UiSprite("daily-coin-balance-pill", "ui/daily-challenges/coin-balance-pill.png", 262, 98),
        UiSprite("daily-streak-frame", "ui/daily-challenges/streak-frame.png", 428, 92),
        UiSprite("daily-milestone-track", "ui/daily-challenges/milestone-track.png", 525, 116),
        UiSprite("daily-challenge-frame", "ui/daily-challenges/challenge-frame.png", 844, 104),
        UiSprite("daily-challenge-face", "ui/daily-challenges/challenge-face.png", 844, 104),
        UiSprite("daily-challenge-levels", "ui/daily-challenges/challenge-levels.png", 87, 76),
        UiSprite("daily-challenge-vehicles", "ui/daily-challenges/challenge-vehicles.png", 97, 74),
        UiSprite("daily-challenge-time", "ui/daily-challenges/challenge-time.png", 88, 85),
        UiSprite("daily-challenge-clear", "ui/daily-challenges/challenge-clear.png", 94, 83),
        UiSprite("daily-challenge-separator", "ui/daily-challenges/challenge-separator.png", 10, 72),
        UiSprite("daily-progress-fill", "ui/daily-challenges/progress-fill.png", 296, 28),
        UiSprite("daily-progress-track", "ui/daily-challenges/progress-track.png", 296, 28),
        UiSprite("daily-claim-button", "ui/daily-challenges/claim-button.png", 162, 63),
        UiSprite("daily-footer-gift", "ui/daily-challenges/footer-gift.png", 92, 87),
        UiSprite("daily-footer-back", "ui/daily-challenges/footer-back.png", 357, 115),
        UiSprite("daily-title", "daily_challenge_assets/title_daily_challenges.png", 1353, 446),
        UiSprite("daily-calendar", "daily_challenge_assets/calendar_icon.png", 104, 104),
        UiSprite("daily-back-arrow", "daily_challenge_assets/btn_back_arrow.png", 117, 82),
        UiSprite("daily-wallet-coin", "daily_challenge_assets/coin_icon.png", 56, 54),
        UiSprite("daily-wallet-plus", "daily_challenge_assets/btn_plus.png", 55, 54),
        UiSprite("daily-info", "daily_challenge_assets/btn_info.png", 60, 56),
        UiSprite("daily-flame", "daily_challenge_assets/flame_icon.png", 93, 101),
        UiSprite("daily-gift-blue", "daily_challenge_assets/gift_blue.png", 102, 89),
        UiSprite("daily-gift-purple", "daily_challenge_assets/gift_purple.png", 104, 90),
        UiSprite("daily-gift-orange", "daily_challenge_assets/gift_orange.png", 102, 89),
        UiSprite("daily-gift-red", "daily_challenge_assets/gift_red.png", 104, 93),
        UiSprite("daily-icon-level", "daily_challenge_assets/icon_clipboard.png", 110, 114),
        UiSprite("daily-icon-vehicles", "daily_challenge_assets/icon_car_exit.png", 122, 95),
        UiSprite("daily-icon-timer", "daily_challenge_assets/icon_stopwatch.png", 108, 120),
        UiSprite("daily-icon-clear-run", "daily_challenge_assets/icon_cone.png", 117, 115),
        UiSprite("daily-back", "daily_challenge_assets/btn_back.png", 398, 133),
        UiSprite("live-events-header-badge", "ui/live-events/header-badge.png", 418, 236),
        UiSprite("live-events-description-banner", "ui/live-events/description-banner.png", 595, 132),
        UiSprite("live-events-back-button", "ui/live-events/back-button.png", 102, 100),
        UiSprite("live-events-active-status", "ui/live-events/status-live-now.png", 190, 65),
        UiSprite("live-events-upcoming-status", "ui/live-events/status-upcoming.png", 189, 68),
        UiSprite("live-events-expired-status", "ui/live-events/status-expired.png", 186, 71),
        UiSprite("live-events-target-icon", "ui/live-events/target-icon.png", 86, 97),
        UiSprite("live-events-star-icon", "ui/live-events/star-icon.png", 84, 92),
        UiSprite("live-events-gift-icon", "ui/live-events/gift-icon.png", 83, 96),
        UiSprite("live-events-coin-stack", "ui/live-events/coin-stack.png", 104, 86),
        UiSprite("live-events-play-button", "ui/live-events/play-event-button.png", 296, 100)
    )
    val assetPaths = sprites.map(UiSprite::path)

    private val byId = sprites.associateBy(UiSprite::id)
    private val startupDecorationSpriteIds =
        listOf("startup-splash-screen", "about-divider-left", "about-divider-right", "animated-cloud")
    private val startupLoadingSpriteIds = listOf(
        "home-parking-scene",
        "loading-logo",
        "startup-gear-left",
        "startup-gear-center",
        "startup-gear-right",
        "startup-tagline",
        "startup-starting-up",
        "startup-load-assets",
        "startup-prepare-game",
        "startup-ready-to-play",
        "startup-progress-frame",
        "startup-progress-fill"
    )
    private val startupPreloadSpriteIds = (startupDecorationSpriteIds + startupLoadingSpriteIds).distinct()
    val startupPreloadAssetPaths = startupPreloadSpriteIds.mapTo(linkedSetOf()) { sprite(it).path }

    init {
        require(sprites.all { it.width > 0 && it.height > 0 })
        require(sprites.map(UiSprite::id).distinct().size == sprites.size)
        require(assetPaths.distinct().size == assetPaths.size)
    }

    fun sprite(id: String): UiSprite =
        byId[id] ?: error("Unknown UI sprite '$id'.")

    fun queueStartupPreload(manager: AssetManager) {
        startupPreloadSpriteIds.forEach { id -> queueSprite(manager, sprite(id)) }
    }

    fun queue(manager: AssetManager, excludedPaths: Set<String> = emptySet()) {
        sprites.filterNot { it.path in excludedPaths }.forEach { sprite ->
            queueSprite(manager, sprite)
        }
    }

    fun discoverAdditionalTexturePaths(directory: FileHandle): Set<String> {
        if (!directory.exists()) return emptySet()
        return directory.list()
            .asSequence()
            .filter { it.exists() && !it.isDirectory && it.extension().equals("png", ignoreCase = true) }
            .map(FileHandle::path)
            .filterNot { it in assetPaths }
            .toSortedSet()
    }

    fun queueAdditionalTextures(manager: AssetManager, paths: Set<String>) {
        paths.forEach { path ->
            require(path.startsWith("ui/live-events/") && path.endsWith(".png", ignoreCase = true)) {
                "Additional event texture '$path' must be a PNG under ui/live-events/."
            }
            queueTexture(manager, path)
        }
    }

    fun loadedAdditionalTextures(manager: AssetManager, paths: Set<String>): Map<String, Texture> =
        paths.associateWith { path ->
            check(manager.isLoaded(path, Texture::class.java)) {
                "Additional event texture '$path' was not loaded."
            }
            manager.get(path, Texture::class.java).also { texture ->
                check(texture.width > 0 && texture.height > 0) {
                    "Additional event texture '$path' has invalid dimensions."
                }
            }
        }

    private fun queueSprite(manager: AssetManager, sprite: UiSprite) {
        queueTexture(manager, sprite.path)
    }

    private fun queueTexture(manager: AssetManager, path: String) {
        val isGameplayTopHud = path in GameplayTopHud.ART_PATHS
        val parameters = TextureLoader.TextureParameter().apply {
            genMipMaps = isGameplayTopHud
            minFilter = if (isGameplayTopHud) {
                Texture.TextureFilter.MipMapLinearLinear
            } else {
                Texture.TextureFilter.Linear
            }
            magFilter = Texture.TextureFilter.Linear
            wrapU = Texture.TextureWrap.ClampToEdge
            wrapV = Texture.TextureWrap.ClampToEdge
        }
        manager.load(path, Texture::class.java, parameters)
    }

    fun loadedTextures(manager: AssetManager): Map<String, Texture> =
        sprites.associate { sprite ->
            check(manager.isLoaded(sprite.path, Texture::class.java)) {
                "UI texture '${sprite.path}' was not loaded."
            }
            val texture = manager.get(sprite.path, Texture::class.java)
            check(texture.width == sprite.width && texture.height == sprite.height) {
                "UI texture '${sprite.path}' dimensions do not match its manifest."
            }
            sprite.path to texture
        }
}
