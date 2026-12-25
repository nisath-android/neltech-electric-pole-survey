# NelTech Electric Pole Survey

Offline-first bilingual (Tamil + English) **Electric Pole Field Survey & Asset Tagging** platform backed by **Google Sheets**, **Google Drive**, **Google Apps Script**, **Cloudflare Workers**, **GitHub Pages**, and a **Native Kotlin Android App**.

> Full CTO System Design, Architecture Diagrams, Data Schemas, CI/CD Flow, and AI Rebuild Prompt: see [ARCHITECTURE.md](./ARCHITECTURE.md).

## Live Links
- **Cloudflare Web App + API Proxy:** https://neltech-electric-pole-survey.neltech2021.workers.dev/
- **GitHub Pages Web App:** https://nisath-android.github.io/neltech-electric-pole-survey/
- **Apps Script Web App:** https://script.google.com/macros/s/AKfycbzLPhjhgEapIWepJ-eMSvwIBbhA4K7_AeeBFJoIpvURZHXp1MFt_xh_ji1ymyJRCbvo4w/exec
- **Latest Android APK (Automated CI Release):** https://github.com/nisath-android/neltech-electric-pole-survey/releases/download/latest/neltech-electric-pole-survey-debug.apk

## Repository Components

1. **`apps-script/` (`Code.gs`, `Index.html`, `appsscript.json`)**
   - Bound to Spreadsheet ID `189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU` (`Electric Pole Surveys` & `Gift` tabs).
   - Uploads photos into Drive subfolder `Electric Pole` (`1AWfOhrKwyJMZCYc37oWKRxPuX6o5PriK`) under `Neltech Survey` (`1kvyeYnT4z9Up2Kn2lD1tsz9N7JKA651v`).
   - Allocates sequential Pole IDs (`ecpo-1`, `ecpo-2`, `ecpo-3`…), computes random ₹0.20–₹1.00 `Gift` rewards, tracks Amazon/Flipkart redemptions at ₹100+, and generates Sheet-backed QR payloads + `IMAGE(...)` formulas.

2. **`web/` + `cloudflare/`**
   - Static Web App (`web/index.html`, `web/app.js`, `web/assets.js`, `web/qr.js`) hosted on Cloudflare Workers Assets & GitHub Pages.
   - Features 1-tap **Quick Survey** (GPS + Nominatim reverse geocoding into editable Street/Area/Village/Pincode/District + auto `ecpo-N`), visual pole selection, Tamil voice input, Canvas QR PNG download/copy, offline storage, and Gift wallet.
   - `cloudflare/worker.js` proxies `/api/health`, `/api/next-pole`, `/api/survey-qr`, `/api/gift`, `/api/gift/order`, and `/api/survey` to Secret `env.APPS_SCRIPT_URL`.

3. **`android/` (Kotlin + Jetpack Compose + Material 3)**
   - Package `com.neltech.polesurvey`: 6-step survey + Quick Survey, `LocationManager` + `Geocoder`/Nominatim autofill, camera/gallery upload, ZXing QR generation, offline sync queue, and Gift Wallet.

4. **`.github/workflows/`**
   - `pages.yml`: Auto-deploys `./web` to GitHub Pages on push to `main`.
   - `android-apk.yml`: Auto-builds `app-debug.apk` on Android changes and updates GitHub Release `latest`.
