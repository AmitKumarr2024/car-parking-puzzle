# Production Launch and Physical-Device Checklist

This checklist distinguishes build-time verification from tests that require
real Google services, credentials, or a device. No live purchases or production
ad requests are performed by automated tests.

## Build configuration

- [ ] Build Debug with Google's official test AdMob IDs:
  `.\gradlew.bat :android:assembleDebug`
- [ ] Put all four production AdMob IDs (`ADMOB_APP_ID`,
  `ADMOB_BANNER_AD_UNIT_ID`, `ADMOB_REWARDED_AD_UNIT_ID`, and
  `ADMOB_INTERSTITIAL_AD_UNIT_ID`) in the ignored root `local.properties` or
  protected environment variables. Environment variables take precedence.
  Release validation rejects missing, malformed, mismatched, and Google test
  IDs. Do not commit production IDs.
- [ ] Set `SUBSCRIPTION_API_BASE_URL` to the deployed HTTPS endpoint.
- [ ] Provide all four `ANDROID_RELEASE_*` signing values from protected
  environment variables or private Gradle properties, then build:
  `.\gradlew.bat :android:assembleRelease :android:bundleRelease`
- [ ] Verify signing with `apksigner verify --verbose --print-certs <apk>` and
  `jarsigner -verify -verbose -certs <aab>`. Do not export private signing
  material to this repository.

## Physical device: ads and consent

Use a debug build with Google's official test units, never production ad units.
Reset UMP consent between test cases using the SDK's test-device controls; do
not repeatedly clear application data on a production account.

- [ ] Fresh install with network: consent information updates, required form is
  presented, and ad requests wait until UMP permits them.
- [ ] Deny/limit consent where offered: verify requests follow UMP's
  `canRequestAds()` result and gameplay remains available.
- [ ] Open Settings privacy options when UMP marks them required; dismiss and
  reopen the form and verify the game remains responsive.
- [ ] Launch offline, open Daily Challenges/Awards, then restore connectivity:
  no ad request occurs offline; consent and ad loads recover without duplicate
  banners.
- [ ] Use an invalid/no-fill test response or Ad Inspector to check the reserved
  banner slot, retry backoff, resize/orientation handling, and screen exit
  teardown.
- [ ] Pause/resume and background/foreground the app while a banner is visible
  and while a rewarded ad is open; verify no duplicate view, overlapping
  fullscreen, or active-game interruption.
- [ ] Complete a rewarded placement, close without earning, force a show/load
  failure, and exercise duplicate callback test hooks. Confirm rewards are
  granted once, only after the SDK reward callback.
- [ ] Confirm ordinary Collect still grants exactly 100 coins and remains
  independent of the separate Watch Ad 300 flow.

## Physical device: Play Billing and premium

Install from a Play internal-testing track with `ad_free_premium` and both
`monthly`/`yearly` base plans configured. Sideloaded builds cannot establish
all real Billing behavior.

- [ ] Query localized monthly/yearly prices, start each purchase, and verify
  pending, cancelled, and successful purchase UI outcomes.
- [ ] Confirm backend verification precedes premium activation and that a valid
  purchase is acknowledged.
- [ ] Restore after reinstall and on a second device using the same Play
  account; confirm one authoritative entitlement and no duplicate reward.
- [ ] Test renewal, cancellation while still entitled, grace period, account
  hold, recovery, pause, expiry, refund, and revocation through Play license
  testing and authenticated RTDN.
- [ ] Confirm premium activation immediately removes banner views and blocks
  rewarded requests; confirm ads return only after authoritative expiry or
  verified non-entitlement.
- [ ] Repeat entitlement checks offline before and after the server-verified
  expiry. Offline cache must not extend expiry.

## Backend and RTDN

- [ ] Deploy with a durable `subscription_data` volume, HTTPS Caddy endpoint,
  protected encryption/hash keys, and backend-only Play service credentials.
- [ ] Confirm `/healthz` is healthy and direct public access to port 8080 is
  unavailable.
- [ ] Configure Pub/Sub push OIDC audience/email and exact subscription name;
  verify unauthenticated requests are rejected and duplicate messages are
  idempotent.
- [ ] Back up the SQLite volume and encryption key together; verify a restore
  procedure before accepting purchases.
