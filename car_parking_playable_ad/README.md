# Car Parking Puzzle — playable ad

A self-contained portrait HTML5 playable built with HTML, CSS, Canvas 2D, and vanilla JavaScript. It includes a short traffic puzzle, touch/mouse drag input, pause/restart, a win screen, and a Google Ads Exit API hook.

## Project layout

- `index.html` — screens, controls, responsive-ad metadata, and Exit API include.
- `css/` — base, layout, components, screens, and motion styles.
- `js/` — application state, screen/UI controllers, Canvas puzzle engine, and ad exit handling.
- `assets/` — graphics copied from the downloaded playable-ad art bundle; no Android assets are referenced.
- `tests/` — dependency-free movement, collision, level, and screen-coordinate drag tests.
- `scripts/package.py` — creates the production ZIP at `dist/playable-ad.zip`.
- `ASSET_CATALOG.md`, `TEST_REPORT.md`, `GOOGLE_ADS_SETUP.md` — asset, validation, and release notes.

## Run locally

From this directory, serve the files over HTTP (ES modules and image paths should be tested over HTTP, not `file://`):

```powershell
python -m http.server 8000
```

Open `http://localhost:8000/`. The Google Ads Exit API is not available in ordinary local testing; the install button reports the missing Play Store destination instead of inventing a URL.

## Test and package

```powershell
npm test
npm run package
```

The ZIP contains `index.html` at its root, local CSS/JavaScript, and the ad's local image library. The 1536×1024 source sheet is retained under `assets/source/` for project reference but excluded from the ZIP because it is not used at runtime. The packaging script fails if the ZIP exceeds 5 MiB.

## Release configuration

Set the actual public Google Play listing URL in `js/ad/config.js` and configure the matching final URL in Google Ads. The listing URL and account eligibility were not present in the workspace, so they remain release requirements. See [GOOGLE_ADS_SETUP.md](./GOOGLE_ADS_SETUP.md).
