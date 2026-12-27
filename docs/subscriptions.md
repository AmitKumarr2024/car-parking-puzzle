# Ad-Free Premium subscriptions

The Android app uses Google Play Billing for the `ad_free_premium` subscription
and accepts the `monthly` and `yearly` base plans. Product prices come from
Google Play `ProductDetails`; no price is stored in the app. A purchase is not
entitled until the backend verifies it with the Google Play Developer API.

## Google Play Console setup

1. Create the subscription product with ID `ad_free_premium`.
2. Add active auto-renewing base plans with IDs `monthly` and `yearly`, and
   configure availability, billing periods, taxes, and localized prices in
   Play Console.
3. Publish the app and subscription configuration to a testing track. Add
   license testers and verify both plans with a Play-installed build. Billing
   product queries and purchase flows are not fully testable from a sideloaded
   build or an unpublished product.
4. Enable the Google Play Android Developer API for the backend's Google Cloud
   project. Link its service account in Play Console and grant only the Play
   Console permissions needed to read subscription purchases and acknowledge
   them. Keep its credentials on the backend (prefer workload identity or
   Application Default Credentials); never package them in the APK.
5. Use the exact Android application ID `com.traffic.escape.compat` as the
   backend `ANDROID_PACKAGE_NAME`.

## Backend configuration and deployment

The standalone Node.js service is in `subscription-service/`. It requires
Node.js 22 or newer and a durable, private data directory. The included
`Dockerfile`, `compose.yaml`, and Caddy configuration run one API instance with
a persistent SQLite volume and automatic HTTPS. SQLite is intentionally
single-instance; use a transactional shared database before horizontally
scaling it.

Configure these environment variables on the backend:

| Variable | Purpose |
| --- | --- |
| `ANDROID_PACKAGE_NAME` | Exact Play package name, `com.traffic.escape.compat`. |
| `PUBLIC_BASE_URL` | Public HTTPS origin used for production deployment. |
| `PURCHASE_TOKEN_ENCRYPTION_KEY` | Random 32-byte key, encoded as 64 hex characters or Base64. |
| `PURCHASE_TOKEN_HASH_KEY` | A separate random 32-byte key, encoded as 64 hex characters or Base64. |
| `GOOGLE_APPLICATION_CREDENTIALS` | Optional path to a backend-only service-account credential file when workload identity is unavailable. |
| `SUBSCRIPTION_DB_PATH` | Optional path on persistent private storage; defaults under `subscription-service/data/`. |
| `PORT` | Optional listener port; defaults to `8080`. |

Generate independent keys on the backend host, store them in its secret manager,
and do not put their values in source control or the app. Keep a protected
backup of the encryption key: losing it makes stored purchase tokens
unrecoverable. For the supplied Docker deployment:

1. Copy `subscription-service\.env.example` to `subscription-service\.env` and
   replace every example value. The `.env`, `secrets/`, and `data/` paths are
   ignored by Git.
2. Generate two independent 32-byte keys on the host with
   `openssl rand -hex 32`; store them in the host's protected `.env` or secret
   manager, not in source control.
3. Put the Google Play service-account JSON at the protected path configured by
   `GOOGLE_PLAY_SERVICE_ACCOUNT_FILE`. The file is mounted as a container
   secret; it is never built into the image.
4. Point `PUBLIC_HOST` at this host's public DNS name and allow inbound TCP
   ports 80 and 443 (and UDP 443 for HTTP/3). Caddy obtains and renews the TLS
   certificate; the API is not exposed directly to the Internet.
5. Run `docker compose --env-file subscription-service\.env -f
   subscription-service\compose.yaml up -d --build` from the repository root.
   The API stores its SQLite database in the persistent `subscription_data`
   volume and exposes `/healthz` for container health checks. Back up the named
   volume and encryption key together.

The service exposes:

- `POST /api/subscription/verify` for initial and purchase-update verification.
- `GET /api/subscription/status` for re-verifying an existing token (the token
  is accepted only in the HTTPS `Authorization: Bearer` header).
- `POST /api/subscription/notifications` for authenticated RTDN push messages.

Configure the Android release endpoint using a Gradle property, for example:

```powershell
.\gradlew.bat -PSUBSCRIPTION_API_BASE_URL=https://subscriptions.example.com :android:assembleRelease
```

Do not use an HTTP endpoint in production. An empty endpoint disables purchase
verification; the client will not grant entitlement in that configuration.
The backend does not store game progress, coins, or a player account.

Release signing values are read from Gradle properties or environment
variables: `ANDROID_RELEASE_STORE_FILE`, `ANDROID_RELEASE_STORE_PASSWORD`,
`ANDROID_RELEASE_KEY_ALIAS`, and `ANDROID_RELEASE_KEY_PASSWORD`. Supply all four
from protected CI secrets or the user's private Gradle properties file. If all
are absent the release build is unsigned; a partial configuration or missing
keystore fails release validation. Never put keystores or signing passwords in
the repository.

## Real-time Developer Notifications

1. Configure a Google Cloud Pub/Sub topic for Play RTDN and grant the Play
   notification publisher permission to publish to it.
2. Create an authenticated push subscription targeting
   `https://<backend-host>/api/subscription/notifications`. Configure OIDC
   token authentication, its service-account email, and a stable audience.
3. Set `RTDN_AUDIENCE`, `RTDN_SERVICE_ACCOUNT_EMAIL`, and
   `RTDN_PUBSUB_SUBSCRIPTION_NAME` on the backend. The subscription name must
   exactly match the Pub/Sub request envelope's `subscription` value.
4. Send a Pub/Sub test notification, then test renewal, cancellation, grace
   period, hold, recovery, expiration, refund, and revocation using Play test
   accounts. The service uses each notification as a trigger to re-query
   Google Play; it does not trust the notification as the entitlement record.
   Failed processing returns a retryable server response.

The push endpoint validates Pub/Sub OIDC identity and subscription name.
Keep it behind HTTPS and configure reverse-proxy trust only when the service is
actually deployed behind a trusted proxy (`TRUST_PROXY=true`).

## Client behavior and offline policy

The app encrypts its last server-verified entitlement and a purchase-token hash
with an Android Keystore AES-GCM key. It never caches the raw token. Purchases
are queried through Billing on app launch/resume and after network recovery;
the backend is queried for authoritative entitlement state. Pending purchases
do not grant ad-free access, and cancellation retains benefits only through
the verified paid expiry.

When offline or when the backend is unavailable, a previous verified
entitlement remains usable only until its server-provided expiry. The client
does not extend expiry locally. At or after that time it removes ad-free
benefits and advertising may resume, even if the service cannot currently
verify whether a renewal occurred. A network failure is not treated as proof
of early expiry; a successful online Billing query with no matching purchase
clears the cached entitlement for that Play account. Refunds and revocations
cannot be detected immediately by an offline device.

The centralized ad manager gates rewarded, interstitial/app-open (if added),
and banner paths from the same entitlement source. Normal game rewards and
coin-based gameplay remain available regardless of subscription state.

## Verification still required before release

- Configure the product and both base plans in Play Console.
- Deploy the backend with durable storage, Google API access, secret-manager
  keys, HTTPS, and Pub/Sub RTDN.
- Set the release `SUBSCRIPTION_API_BASE_URL`.
- Run license tests from Play-distributed builds for both plans, cancellation,
  pending payment, restore/reinstall, account changes, renewal, expiry, and
  refund/revocation.
- Verify the actual service account permissions and RTDN delivery/retry path.

Automated backend tests use mocked Google Play API responses; they do not
validate a live Play Console product, real billing transaction, or production
backend credentials. Do not consider the subscription flow production-ready
until the manual tests above pass.
