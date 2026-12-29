# Google Ads playable setup

## Format and current requirements checked

Checked against Google's [HTML5/Playable ads for App campaigns](https://support.google.com/google-ads/answer/9981650?hl=en) guidance on 29 December 2026:

- ZIP upload, maximum 5 MB, up to 512 files.
- Responsive creative; portrait orientation is recommended for portrait ads.
- The `<meta name="ad.orientation" content="portrait">` tag is present. The standard 320×480 `ad.size` tag is also present.
- Files and images are packaged locally and referenced with relative paths.
- Sound is not enabled before user interaction (this creative does not play audio).
- Google's documented `exitapi.js` is included for the install button; the CTA calls `ExitApi.exit()` when that API is available.
- The local source sheet is not included in the ZIP. No other third-party scripts or network assets are used.
- Google's documentation says local storage methods are unsupported in Google Web Designer ads; this project does not use local storage.

Google may change specifications and validate eligibility at upload time. This implementation has not been submitted to or approved by Google Ads.

## Destination configuration — required before release

The actual Google Play listing was not available in the project. Do not publish with a guessed package ID or URL.

1. Replace the empty `storeUrl` in `js/ad/config.js` with the exact public `https://play.google.com/store/apps/details?id=...` listing URL.
2. Configure the same final destination in the Google Ads campaign/creative exit settings.
3. Confirm the listing is public and the app is available to the campaign's intended users.
4. Rebuild the ZIP and verify the destination and CTA on the uploaded/previewed creative.

In local testing, if Exit API is absent, the CTA uses the configured Google Play URL when available; without that configuration it displays an explicit setup message. This fallback is not evidence that Google Ads exit tracking works.

## Upload and validation

1. Run `npm test` and `npm run package` from this directory.
2. Check `dist/playable-ad.zip` is at most 5 MiB and has `index.html` at the ZIP root.
3. In an eligible Google Ads account, upload the ZIP to the App campaign's HTML5/Playable asset flow.
4. Review the current upload validator and preview for rejected files, layout issues, and CTA behavior.
5. Use the official Exit API behavior in the Google Ads preview or campaign environment; do not treat a local browser fallback as a verified exit.

Account eligibility and campaign approval depend on Google's current account and policy checks and cannot be established by this local project.
