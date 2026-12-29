# Final Android Release Build Record

**Build date:** 2026-12-29
**Purpose:** Record the verified release build outcome and follow-up items.
**Scope:** Local build and artifact checks only; this is not Google Play publication approval.

## Build and artifact

| Check | Result |
| --- | --- |
| `:core:test --rerun-tasks` | Passed; Gradle build successful, exit code 0 |
| `:android:validateReleaseAdMobIds` | Passed |
| `:android:validateReleaseSigning` | Passed |
| `:android:bundleRelease` | Passed; Gradle build successful, exit code 0 |
| Bundle format validation | Passed with official bundletool 1.18.1 |
| AAB signature integrity | `jarsigner -verify` succeeded; exit code 0 |
| `git diff --check` | Passed |

- **Artifact:** `android/build/outputs/bundle/release/android-release.aab`
- **Size:** 73,650,266 bytes (70.24 MiB)
- **Manifest:** package `com.traffic.escape.compat`, version code `1`, version name `1.0.0`.
- **Ad configuration:** Manifest App ID matched the local release configuration; release ad-unit values were present in the bundle and Google test AdMob IDs were absent. The manifest was not debuggable.
- **Signing configuration:** Gradle used the existing external release JKS through ignored local signing properties. No password, private key, or production ad ID is recorded here.
- **Packaging check:** No `local.properties`, `android/keystore.properties`, JKS, or other local keystore files were present in the AAB.

## Warnings and follow-up

1. **Certificate trust-chain warning:** `jarsigner` reported `PKIX path building failed` while checking the signing certificate chain. The bundle signature itself verified and the signer identity matched the configured release identity. Before upload, compare the signing certificate with the upload certificate registered in Play Console and confirm the chain warning is expected; do not replace the JKS just to silence this warning.
2. **Gradle configuration-time resolution:** Gradle warned that `nativesX8664`, `nativesX86`, `nativesArm64V8a`, and `nativesArmeabiV7a` configurations were resolved during configuration. This did not fail the build; consider configuration-avoidance improvements separately.
3. **Deprecated Android APIs:** Non-blocking Kotlin compiler warnings were reported in `AndroidAccessibilityHost.kt`, `AndroidBannerAdsGateway.kt`, `AndroidLauncher.kt`, `AndroidLocalNotifications.kt`, and `GameScreen.kt` (`getFrameBufferPixmap`). Review these during future dependency/API maintenance.
4. **Bundletool invocation:** The cached Gradle `bundletool-1.18.1.jar` is a library JAR without a main manifest entry and cannot be run directly with `java -jar`. The official `bundletool-all` CLI was used for validation; its temporary download was removed.

## Not covered

This record does not cover physical-device visual acceptance, Play Console policy declarations, track eligibility, or publication. The AAB build and local checks alone do not establish production release readiness.
