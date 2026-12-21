# Daily Challenges and Ads

## Local challenges and rewards

Daily challenges are selected from stable, data-driven definitions for the current local calendar date. Supported objectives include completing levels, exiting vehicles, finishing a level within a target time, and completing a level without a blocked move or rollback. Progress comes from gameplay events; rendering does not increment objectives. Event IDs, challenge claim IDs, and wallet operation IDs prevent duplicate progress and coin awards.

Challenge state, claim records, streak state, ad-bonus counts, and clock observations are stored locally in the existing Preferences-backed save area. Normal level progression, best results, wallet balance, and booster inventory remain separate existing records. A missed local calendar day breaks the streak; the next valid claim begins a new streak rather than filling missed days.

The clock is injectable for tests and uses the device's local calendar date and current time zone. A time-zone change is honored when the next date is observed. A detected backwards date/time observation retains the last observed local date to avoid immediately rolling daily state backwards. This is only a local consistency check: an offline app cannot authenticate time, detect every manual clock/time-zone change, or prove that a real 24-hour interval passed. A user who controls the device can bypass these checks. No server time, remote scheduling, or cloud validation is used.

Challenge rewards are optional and use the existing CoinWallet. The optional ad bonus defaults to 10 coins and one successful bonus claim per local date; the repository constructor allows the amount and daily limit to be configured. Daily challenges remain available without ads.

## AdMob and consent

Google Mobile Ads and UMP are confined to the Android module; core exposes only an ad gateway. The current configured SDK versions are Google Mobile Ads **24.9.0** and UMP **4.0.0**. Consent information is refreshed before ad initialization, and the SDK is initialized only when UMP permits ad requests. Settings exposes the UMP privacy-options form when UMP says it is required.

Debug builds use Google's test app ID `ca-app-pub-3940256099942544~3347511713` and rewarded unit ID `ca-app-pub-3940256099942544/5224354917`. Release builds use Gradle properties `ADMOB_APP_ID` and `ADMOB_REWARDED_AD_UNIT_ID`; ads are disabled if either value is blank. Never use production IDs for development or test runs.

The only ad format integrated is optional rewarded video. A reward is accepted only from the SDK's earned-reward callback and is guarded against duplicate callbacks. Closing an ad without earning a reward, ad load/show failure, unavailable ads, or unavailable consent does not deduct coins. A rewarded ad is offered only for the additional daily bonus; ordinary challenge rewards do not require an ad. There is no backend, custom ad server, analytics SDK, purchase flow, banner, or interstitial integration. Banners and interstitials were intentionally omitted to avoid overlap and unexpected interruption.

## Verification limits

The full core test suite covers date boundaries, time-zone changes, clock rollback, persistence/recovery, streak continuity/reset, duplicate events and claims, wallet integration, ad callback gating, unavailable-ad behavior, and responsive challenge layout. The Android debug APK compiles with Google's test IDs. Live ad loading/reward delivery, actual UMP consent/privacy forms, network/offline SDK behavior, and app pause/resume during ad playback have not been verified on a device. No connected device was installed or launched for the Phase 15 verification pass to avoid changing real player data.
