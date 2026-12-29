import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.net.URI
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    kotlin("android")
}

val nativeConfigurations = mapOf(
    "armeabi-v7a" to configurations.create("nativesArmeabiV7a"),
    "arm64-v8a" to configurations.create("nativesArm64V8a"),
    "x86" to configurations.create("nativesX86"),
    "x86_64" to configurations.create("nativesX8664")
)
val packagedRoadAssets = layout.buildDirectory.dir("generated/roadAssets")
val packagedEnvironmentAssets = layout.buildDirectory.dir("generated/environmentAssets")
val packagedUiAssets = layout.buildDirectory.dir("generated/uiAssetsRedesign")
val packagedEffectAssets = layout.buildDirectory.dir("generated/effectAssets")
val packagedPedestrianAssets = layout.buildDirectory.dir("generated/pedestrianAssets")
val packagedAudioAssets = layout.buildDirectory.dir("generated/audioAssets")
val packagedFontAssets = layout.buildDirectory.dir("generated/fontAssets")
val packagedCarAssets = layout.buildDirectory.dir("generated/carAssets")
val googleTestAdMobPublisherId = "ca-app-pub-3940256099942544"
val googleTestAdMobAppId = "$googleTestAdMobPublisherId~3347511713"
val googleTestRewardedAdUnitId = "$googleTestAdMobPublisherId/5224354917"
val googleTestBannerAdUnitId = "$googleTestAdMobPublisherId/6300978111"
val googleTestInterstitialAdUnitId = "$googleTestAdMobPublisherId/1033173712"
val localAdMobProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.isFile) {
        localPropertiesFile.inputStream().use { stream -> load(stream) }
    }
}
fun releaseAdMobValue(name: String): String =
    providers.environmentVariable(name)
        .orElse(localAdMobProperties.getProperty(name, ""))
        .orElse("")
        .get()
        .trim()
val releaseAdMobAppId = releaseAdMobValue("ADMOB_APP_ID")
val releaseAdMobPublisherId = releaseAdMobValue("ADMOB_PUBLISHER_ID")
val releaseRewardedAdUnitId = releaseAdMobValue("ADMOB_REWARDED_AD_UNIT_ID")
val releaseBannerAdUnitId = releaseAdMobValue("ADMOB_BANNER_AD_UNIT_ID")
val releaseInterstitialAdUnitId = releaseAdMobValue("ADMOB_INTERSTITIAL_AD_UNIT_ID")
val adMobAppIdPattern = Regex("^ca-app-pub-[0-9]{16}~[0-9]{10}$")
val adMobAdUnitIdPattern = Regex("^ca-app-pub-[0-9]{16}/[0-9]{10}$")
val adMobPublisherIdPattern = Regex("^pub-([0-9]{16})$")
val adMobPublisherPattern = Regex("^ca-app-pub-([0-9]{16})[~/][0-9]{10}$")
val subscriptionApiBaseUrl = providers.gradleProperty("SUBSCRIPTION_API_BASE_URL")
    .orElse(providers.environmentVariable("SUBSCRIPTION_API_BASE_URL"))
    .orElse("")
    .get()
    .trim()
val localReleaseSigningProperties = Properties().apply {
    val signingPropertiesFile = project.file("keystore.properties")
    if (signingPropertiesFile.isFile) {
        signingPropertiesFile.inputStream().use { load(it) }
    }
}
fun releaseSigningValue(name: String): String =
    providers.gradleProperty(name)
        .orElse(providers.environmentVariable(name))
        .orElse(localReleaseSigningProperties.getProperty(name, ""))
        .orElse("")
        .get()
        .trim()
val releaseStoreFile = releaseSigningValue("ANDROID_RELEASE_STORE_FILE")
val releaseStorePassword = releaseSigningValue("ANDROID_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = releaseSigningValue("ANDROID_RELEASE_KEY_ALIAS")
val releaseKeyPassword = releaseSigningValue("ANDROID_RELEASE_KEY_PASSWORD")
val releaseSigningValues = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
)
val releaseSigningConfigured = releaseSigningValues.all(String::isNotBlank)
val releaseSigningPartiallyConfigured =
    releaseSigningValues.any(String::isNotBlank) && !releaseSigningConfigured
val validateReleaseAdMobIds by tasks.registering {
    doLast {
        val configuredIds = listOf(
            releaseAdMobAppId,
            releaseRewardedAdUnitId,
            releaseBannerAdUnitId,
            releaseInterstitialAdUnitId
        )
        if (configuredIds.any(String::isBlank)) {
            val missingIds = listOf(
                "ADMOB_APP_ID" to releaseAdMobAppId,
                "ADMOB_PUBLISHER_ID" to releaseAdMobPublisherId,
                "ADMOB_REWARDED_AD_UNIT_ID" to releaseRewardedAdUnitId,
                "ADMOB_BANNER_AD_UNIT_ID" to releaseBannerAdUnitId,
                "ADMOB_INTERSTITIAL_AD_UNIT_ID" to releaseInterstitialAdUnitId
            ).filter { (_, value) -> value.isBlank() }.map { (name, _) -> name }
            throw GradleException(
                "Missing required Release AdMob IDs: ${missingIds.joinToString()}. " +
                    "Get ADMOB_PUBLISHER_ID from your AdMob account details, " +
                    "ADMOB_APP_ID from AdMob Console > Apps > your app > App settings, " +
                    "get rewarded, banner, and interstitial IDs from Apps > your app > Ad units. " +
                    "Set them in root local.properties or as secure environment variables. " +
                    "Google test IDs are not valid for release."
            )
        }
        if (configuredIds.any { it.startsWith(googleTestAdMobPublisherId) }) {
            throw GradleException("Google test AdMob IDs must not be used in release builds.")
        }
        val expectedPublisherId = adMobPublisherIdPattern
            .matchEntire(releaseAdMobPublisherId)
            ?.groupValues
            ?.get(1)
            ?: throw GradleException("The release AdMob Publisher ID is malformed.")
        if (releaseAdMobAppId.isNotBlank() && !adMobAppIdPattern.matches(releaseAdMobAppId)) {
            throw GradleException("The release AdMob App ID is malformed.")
        }
        if (releaseRewardedAdUnitId.isNotBlank() &&
            !adMobAdUnitIdPattern.matches(releaseRewardedAdUnitId)
        ) {
            throw GradleException("The release rewarded Ad Unit ID is malformed.")
        }
        if (releaseBannerAdUnitId.isNotBlank() &&
            !adMobAdUnitIdPattern.matches(releaseBannerAdUnitId)
        ) {
            throw GradleException("The release banner Ad Unit ID is malformed.")
        }
        if (releaseInterstitialAdUnitId.isNotBlank() &&
            !adMobAdUnitIdPattern.matches(releaseInterstitialAdUnitId)
        ) {
            throw GradleException("The release interstitial Ad Unit ID is malformed.")
        }
        val publishers = configuredIds
            .filter(String::isNotBlank)
            .mapNotNull { adMobPublisherPattern.matchEntire(it)?.groupValues?.get(1) }
            .toSet()
        if (publishers.size > 1 || publishers.any { it != expectedPublisherId }) {
            throw GradleException(
                "Release AdMob IDs must match the configured ADMOB_PUBLISHER_ID."
            )
        }
        if (subscriptionApiBaseUrl.isNotBlank()) {
            val endpoint = try {
                URI(subscriptionApiBaseUrl)
            } catch (_: java.net.URISyntaxException) {
                null
            }
            if (endpoint?.scheme != "https" || endpoint.host.isNullOrBlank()) {
                throw GradleException("The release subscription endpoint must be a valid HTTPS URL.")
            }
        }
    }
}

val validateReleaseSigning by tasks.registering {
    doLast {
        if (releaseSigningPartiallyConfigured) {
            throw GradleException(
                "Release signing needs all four ANDROID_RELEASE_* values or none of them."
            )
        }
        if (!releaseSigningConfigured) {
            throw GradleException(
                "Release signing is not configured. Set ANDROID_RELEASE_STORE_FILE, " +
                    "ANDROID_RELEASE_STORE_PASSWORD, ANDROID_RELEASE_KEY_ALIAS, and " +
                    "ANDROID_RELEASE_KEY_PASSWORD in Gradle properties, environment variables, " +
                    "or android/keystore.properties."
            )
        }
        if (releaseSigningConfigured && !file(releaseStoreFile).isFile) {
            throw GradleException("The configured release keystore file does not exist.")
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateReleaseAdMobIds)
    dependsOn(validateReleaseSigning)
}

fun buildConfigLiteral(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val copyRoadAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include("roads/**/*.png")
    }
    into(packagedRoadAssets)
}
val copyCarAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "cars/compact/*.png",
            "cars/hatchback/*.png",
            "cars/sedan/*.png",
            "cars/sports/*.png",
            "cars/suv/*.png",
            "cars/taxi/*.png",
            "cars/van/*.png"
        )
    }
    into(packagedCarAssets)
}
val copyEnvironmentAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "city/buildings/cafe/cafe-building.png",
            "city/buildings/convenience-store/convenience-store.png",
            "city/buildings/apartment/apartment-building.png",
            "city/buildings/office/office-building.png",
            "city/streetlights/streetlight-classic.png",
            "city/streetlights/streetlight-single-arm.png",
            "city/streetlights/streetlight-double-arm.png",
            "city/furniture/benches/bench-wooden.png",
            "city/furniture/trash-bins/trash-bin-green.png",
            "city/traffic-signs/sign-parking.png",
            "city/infrastructure/fences/fences/fence-metal.png",
            "city/infrastructure/fences/fences/fence-stone.png",
            "city/infrastructure/fences/fences/fence-wooden.png",
            "city/infrastructure/hedges/hedge-roadside.png",
            "city/infrastructure/road-barriers/road-barriers/road-barrier-red-white.png",
            "city/decorations/flower-planters/flower-planter-pink.png",
            "nature/trees/*.png",
            "nature/bushes/*.png",
            "nature/grass/*.png",
            "nature/flower-beds/*.png",
            "nature/gardens/*.png",
            "nature/decorative-plants/plant-broad-leaf-green.png"
        )
    }
    into(packagedEnvironmentAssets)
}
val copyUiAssets by tasks.registering(Sync::class) {
    from(rootProject.file("assets")) {
        include(
            "ui/brand/splash-scene.jpg",
            "ui/brand/home-parking-scene.png",
            "ui/brand/home-title.png",
            "ui/home-hud/*.png",
            "ui/clouds/animated-cloud.png",
            "ui/buttons/home-info-button.png",
            "ui/buttons/home-settings-button.png",
            "ui/brand/splash-puzzle.png",
            "ui/brand/game-icon.png",
            "ui/buttons/restart-button.png",
            "ui/buttons/hint-button.png",
            "ui/buttons/pause-button.png",
            "ui/hud/gameplay-background.png",
            "gameplay_top_hud_stacked/hud_pause.png",
            "gameplay_top_hud_stacked/hud_moves_dynamic.png",
            "gameplay_top_hud_stacked/hud_level_dynamic.png",
            "gameplay_top_hud_stacked/hud_cars_dynamic.png",
            "gameplay_top_hud_stacked/hud_restart.png",
            "gameplay_top_hud_stacked/hud_level_star_fill.png",
            "ui/hud/gameplay-pause-button.png",
            "ui/hud/gameplay-restart-button.png",
            "ui/hud/gameplay-laurel-left.png",
            "ui/hud/gameplay-laurel-right.png",
            "ui/hud/gameplay-undo-button.png",
            "ui/hud/gameplay-hint-button.png",
            "ui/hud/gameplay-hint-message-panel.png",
            "ui/hud/gameplay-coin-panel.png",
            "ui/hud/gameplay-coin-icon.png",
            "ui/hud/gameplay-plus-button.png",
            "ui/hud/gameplay-popup-panel.png",
            "ui/hud/gameplay-popup-icon-frame.png",
            "ui/hud/gameplay-popup-cost-row.png",
            "ui/hud/gameplay-popup-available-row.png",
            "ui/hud/gameplay-popup-use-button.png",
            "ui/hud/gameplay-popup-slow-motion-panel.png",
            "ui/hud/gameplay-popup-slow-motion-title.png",
            "ui/hud/gameplay-popup-slow-motion-icon.png",
            "ui/hud/gameplay-popup-coin-star.png",
            "ui/hud/gameplay-popup-lightning.png",
            "ui/hud/gameplay-popup-info-bar.png",
            "ui/hud/gameplay-popup-use-green.png",
            "ui/hud/gameplay-popup-use-blue.png",
            "ui/hud/gameplay-popup-divider-cyan.png",
            "ui/hud/gameplay-popup-hint-use.png",
            "ui/hud/gameplay-popup-hint-ad.png",
            "ui/hud/gameplay-popup-clear-path-use.png",
            "ui/hud/gameplay-popup-clear-path-ad.png",
            "ui/hud/gameplay-popup-slow-motion-use.png",
            "ui/hud/gameplay-popup-slow-motion-ad.png",
            "ui/hud/gameplay-popup-undo-use.png",
            "ui/hud/gameplay-footer-undo.png",
            "ui/hud/gameplay-footer-clear-path.png",
            "ui/hud/gameplay-footer-slow-motion.png",
            "ui/hud/gameplay-footer-hint.png",
            "ui/buttons/resume-button.png",
            "ui/buttons/home-button.png",
            "ui/buttons/back-button.png",
            "ui/pause/pause-panel.png",
            "ui/pause/pause-header.png",
            "ui/pause/pause-resume-button.png",
            "ui/pause/pause-restart-button.png",
            "ui/pause/pause-settings-button.png",
            "ui/pause/pause-home-button.png",
            "ui/pause/pause-boosters-button.png",
            "ui/buttons/home-play-button.png",
            "ui/buttons/home-play-arrow.png",
            "ui/buttons/home-levels-button.png",
            "ui/buttons/home-how-to-play-button.png",
            "ui/buttons/home-about-button.png",
            "ui/buttons/home-rate-button.png",
            "ui/buttons/home-exit-button.png",
            "ui/buttons/play-button.png",
            "ui/hud/counter-bar.png",
            "ui/icons/settings-icon.png",
            "ui/icons/coin-icon.png",
            "ui/icons/star-gold.png",
            "ui/icons/star-silver.png",
            "ui/icons/star-outline.png",
            "ui/icons/trophy-icon.png",
            "ui/icons/lock-icon.png",
            "ui/icons/sound-on-icon.png",
            "ui/icons/sound-off-icon.png",
            "ui/icons/music-on-icon.png",
            "ui/icons/music-off-icon.png",
            "ui/settings/settings-panel.png",
            "ui/settings/sound-settings-row.png",
            "ui/settings/music-settings-row.png",
            "ui/settings/settings-screen-panel-top.png",
            "ui/settings/settings-screen-panel-middle.png",
            "ui/settings/settings-screen-panel-footer.png",
            "ui/settings/settings-screen-header.png",
            "ui/settings/settings-screen-back-button.png",
            "ui/settings/settings-screen-back-button-clean.png",
            "ui/settings/settings-screen-preferences.png",
            "ui/settings/settings-screen-sound-row.png",
            "ui/settings/settings-screen-music-row.png",
            "ui/settings/settings-screen-vibration-row.png",
            "ui/settings/settings-screen-feature-row.png",
            "ui/settings/settings-screen-privacy-row.png",
            "ui/settings/settings-screen-about-row.png",
            "ui/settings/settings-screen-switch-on.png",
            "ui/settings/settings-screen-switch-off.png",
            "ui/icons/settings/settings-gear.png",
            "ui/icons/settings/sound.png",
            "ui/icons/settings/music.png",
            "ui/icons/settings/vibration.png",
            "ui/icons/settings/notifications.png",
            "ui/icons/settings/back.png",
            "ui/icons/settings/forward.png",
            "ui/icons/settings/reduced-motion.png",
            "ui/icons/settings/particles.png",
            "ui/icons/settings/premium.png",
            "ui/icons/settings/privacy.png",
            "ui/icons/settings/about.png",
            "ui/icons/settings/clock.png",
            "ui/icons/premium/remove-ads.png",
            "ui/icons/premium/infinity.png",
            "ui/icons/premium/crown.png",
            "ui/icons/premium/crown-gold.png",
            "ui/about/about-background.png",
            "ui/about/about-panel.png",
            "ui/about/about-header.png",
            "ui/about/about-back-button.png",
            "ui/about/about-checker-left.png",
            "ui/about/about-checker-right.png",
            "ui/about/about-laurel-left.png",
            "ui/about/about-laurel-right.png",
            "ui/about/about-divider-left.png",
            "ui/about/about-divider-right.png",
            "ui/about/about-footer-decoration.png",
            "ui/about/about-game-title.png",
            "ui/about/about-version-tag.png",
            "ui/about/about-powered-by.png",
            "ui/about/about-description-panel.png",
            "ui/about/about-description-text.png",
            "ui/about/about-rate-button.png",
            "ui/about/about-share-button.png",
            "ui/about/about-contact-button.png",
            "ui/tutorial/*.png",
            "ui/level-select/*.png",
            "victory_ui_assets/victory_popup_dynamic.png",
            "victory_ui_assets/victory_popup_dynamic_1_star.png",
            "victory_ui_assets/victory_popup_dynamic_2_star.png",
            "victory_ui_assets/victory_popup_clean.png",
            "victory_ui_assets/victory_popup_clean_1_star.png",
            "victory_ui_assets/victory_popup_clean_2_star.png",
            "victory_ui_assets/blue_panel_clean.png",
            "victory_ui_assets/coin_reward_clean.png",
            "victory_ui_assets/victory_nav_home_clean.png",
            "victory_ui_assets/victory_nav_next_clean.png",
            "victory_ui_assets/victory_nav_levels_clean.png",
            "ui/level-cards/level-card-locked.png",
            "ui/level-cards/level-card-unlocked-01.png",
            "ui/level-cards/level-card-unlocked-02.png",
            "ui/panels/level-complete-panel.png",
            "ui/badges/victory-badge.png",
            "ui/victory/*.png",
            "ui/reward-collection/*.png",
            "ui/loading/logo.png",
            "ui/loading/parking-board.png",
            "ui/loading/progress-frame.png",
            "ui/loading/tip-frame.png",
            "ui/loading/car-blue.png",
            "ui/loading/lightbulb.png",
            "ui/loading/foliage.png",
            "ui/loading/traffic-cone.png",
            "ui/loading/ambient-glow.png",
            "ui/startup/*.png",
            "ui/splash/*.png",
            "ui/awards/*.png",
            "ui/daily-challenges/*.png",
            "daily_challenge_assets/*.png",
            "ui/live-events/*.png"
        )
    }
    into(packagedUiAssets)
}
val copyEffectAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "effects/exits/exit-left.png",
            "effects/exits/exit-right.png",
            "effects/exits/exit-top.png",
            "effects/exits/exit-bottom.png",
            "effects/motion/speed-trails/speed-trail-red.png",
            "effects/motion/speed-trails/speed-trail-blue.png",
            "effects/motion/tire-skids/tire-skid-curve-01.png",
            "effects/particles/dust/dust-cloud-small.png",
            "effects/exit-glow/green-exit-energy-gate.png",
            "effects/celebration/confetti-burst.png",
            "effects/particles/confetti/curved-ribbon-particles.png",
            "effects/particles/stars/golden-star-cluster.png",
            "effects/celebration/golden-star-trail.png",
            "effects/celebration/golden-celebration-burst.png"
        )
    }
    into(packagedEffectAssets)
}
val copyPedestrianAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include("characters/pedestrians/*/spritesheet.png")
    }
    into(packagedPedestrianAssets)
}
val copyAudioAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets")) {
        include(
            "audio/music/Main menu music.mp3",
            "audio/music/Gameplay background music.mp3",
            "audio/music/Victory music.mp3",
            "audio/sfx/Button click.mp3",
            "audio/sfx/Car movement.mp3",
            "audio/sfx/Invalid move.mp3",
            "audio/sfx/car acceleration.mp3",
            "audio/sfx/Car collision.mp3",
            "audio/sfx/Car exit.mp3",
            "audio/sfx/Level complete.mp3",
            "audio/sfx/Star reward.mp3",
            "audio/sfx/Coin collection.mp3",
            "audio/sfx/Hint activation.mp3"
        )
    }
    into(packagedAudioAssets)
}
val copyFontAssets by tasks.registering(Copy::class) {
    from(rootProject.file("assets/fonts")) {
        include("NotoSans-VF.ttf", "OFL.txt")
        into("fonts")
    }
    into(packagedFontAssets)
}

android {
    namespace = "com.traffic.escape.compat"
    buildFeatures {
        buildConfig = true
    }
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.traffic.escape.compat"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
        buildConfigField("String", "DEVELOPER_CREDIT", "\"dailyseeto.com\"")
        buildConfigField("boolean", "ADMOB_USE_DUMMY_ADS", "false")
        buildConfigField("boolean", "PERFORMANCE_PROFILING", "false")
        buildConfigField(
            "String",
            "SUBSCRIPTION_API_BASE_URL",
            buildConfigLiteral(subscriptionApiBaseUrl)
        )
        manifestPlaceholders["admobAppId"] = ""
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("releaseFromEnvironment") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            manifestPlaceholders["admobAppId"] = googleTestAdMobAppId
            buildConfigField(
                "String",
                "ADMOB_APP_ID",
                buildConfigLiteral(googleTestAdMobAppId)
            )
            buildConfigField(
                "String",
                "ADMOB_REWARDED_AD_UNIT_ID",
                buildConfigLiteral(googleTestRewardedAdUnitId)
            )
            buildConfigField(
                "String",
                "ADMOB_BANNER_AD_UNIT_ID",
                buildConfigLiteral(googleTestBannerAdUnitId)
            )
            buildConfigField(
                "String",
                "ADMOB_INTERSTITIAL_AD_UNIT_ID",
                buildConfigLiteral(googleTestInterstitialAdUnitId)
            )
        }
        create("profiling") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".profiling"
            versionNameSuffix = "-profiling"
            isDebuggable = false
            manifestPlaceholders["admobAppId"] = ""
            buildConfigField("boolean", "ADMOB_USE_DUMMY_ADS", "true")
            buildConfigField("boolean", "PERFORMANCE_PROFILING", "true")
            buildConfigField("String", "ADMOB_APP_ID", buildConfigLiteral(""))
            buildConfigField("String", "ADMOB_REWARDED_AD_UNIT_ID", buildConfigLiteral(""))
            buildConfigField("String", "ADMOB_BANNER_AD_UNIT_ID", buildConfigLiteral(""))
            buildConfigField("String", "ADMOB_INTERSTITIAL_AD_UNIT_ID", buildConfigLiteral(""))
        }
        getByName("release") {
            manifestPlaceholders["admobAppId"] = releaseAdMobAppId
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("releaseFromEnvironment")
            }
            buildConfigField("String", "ADMOB_APP_ID", buildConfigLiteral(releaseAdMobAppId))
            buildConfigField("String", "ADMOB_REWARDED_AD_UNIT_ID", buildConfigLiteral(releaseRewardedAdUnitId))
            buildConfigField("String", "ADMOB_BANNER_AD_UNIT_ID", buildConfigLiteral(releaseBannerAdUnitId))
            buildConfigField("String", "ADMOB_INTERSTITIAL_AD_UNIT_ID", buildConfigLiteral(releaseInterstitialAdUnitId))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").apply {
        assets.srcDir(packagedRoadAssets)
        assets.srcDir(packagedCarAssets)
        assets.srcDir(packagedEnvironmentAssets)
        assets.srcDir(packagedUiAssets)
        assets.srcDir(packagedEffectAssets)
        assets.srcDir(packagedPedestrianAssets)
        assets.srcDir(packagedAudioAssets)
        assets.srcDir(packagedFontAssets)
        jniLibs.srcDir(layout.buildDirectory.dir("generated/jniLibs"))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-android:1.14.2")
    implementation("com.android.billingclient:billing-ktx:9.2.1")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    testImplementation(kotlin("test-junit5"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")

    nativeConfigurations.forEach { (abi, configuration) ->
        add(configuration.name, "com.badlogicgames.gdx:gdx-platform:1.14.2:natives-$abi")
        add(configuration.name, "com.badlogicgames.gdx:gdx-freetype-platform:1.14.2:natives-$abi")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }
}

val copyAndroidNatives by tasks.registering(Copy::class) {
    nativeConfigurations.forEach { (abi, configuration) ->
        from(provider { configuration.files.map { zipTree(it) } }) {
            include("*.so")
            into(abi)
        }
    }
    into(layout.buildDirectory.dir("generated/jniLibs"))
}

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) {
        dependsOn(copyAndroidNatives)
    }
}

tasks.named("preBuild").configure {
    dependsOn(copyRoadAssets)
    dependsOn(copyCarAssets)
    dependsOn(copyEnvironmentAssets)
    dependsOn(copyUiAssets)
    dependsOn(copyEffectAssets)
    dependsOn(copyPedestrianAssets)
    dependsOn(copyAudioAssets)
    dependsOn(copyFontAssets)
}

fun registerAndroidSourceAssetVerification(variant: String) {
    val sourceAssets = layout.projectDirectory.dir("src/main/assets").asFile
    val apkDirectory = layout.buildDirectory.dir("outputs/apk/${variant.lowercase()}")
    val verificationTask = tasks.register("verify${variant}AndroidSourceAssets") {
        inputs.dir(sourceAssets)
        inputs.dir(apkDirectory)
        doLast {
            val expectedEntries = fileTree(sourceAssets).files.map { source ->
                "assets/${source.relativeTo(sourceAssets).path.replace(File.separatorChar, '/')}"
            }.toSet()
            if (expectedEntries.isEmpty()) {
                throw GradleException("No Android source assets were found in '$sourceAssets'.")
            }

            val apkFiles = apkDirectory.get().asFile.listFiles { file ->
                file.isFile && file.extension.equals("apk", ignoreCase = true)
            }?.toList().orEmpty()
            if (apkFiles.size != 1) {
                throw GradleException(
                    "Expected one $variant APK in '${apkDirectory.get().asFile}', found ${apkFiles.size}."
                )
            }

            val packagedEntries = ZipFile(apkFiles.single()).use { archive ->
                val entries = mutableSetOf<String>()
                val contents = archive.entries()
                while (contents.hasMoreElements()) {
                    entries += contents.nextElement().name
                }
                entries
            }
            val missingEntries = expectedEntries - packagedEntries
            if (missingEntries.isNotEmpty()) {
                throw GradleException(
                    "${apkFiles.single().name} is missing ${missingEntries.size} Android source assets: " +
                        missingEntries.sorted().take(5).joinToString()
                )
            }
            logger.lifecycle("Verified ${expectedEntries.size} Android source assets in ${apkFiles.single().name}.")
        }
    }
    tasks.matching { it.name == "assemble$variant" }.configureEach {
        finalizedBy(verificationTask)
    }
}

registerAndroidSourceAssetVerification("Debug")
registerAndroidSourceAssetVerification("Release")
