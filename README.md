# NelTech Electric Pole Survey

Electric Pole Survey suite saving directly into **Google Spreadsheet** and **Google Drive** (Electric Pole surveys only), with a **Surveyor Gift Wallet** (₹0.20 – ₹1.00 random reward per submitted survey, unlocking Amazon / Flipkart orders at ₹100.00+ with order link saved to the Sheet).

## Components

1. **`apps-script/` (`Code.gs`, `Index.html`, `appsscript.json`)**
   - Bound to Spreadsheet ID `189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU`.
   - Uploads photos into Drive subfolder `Electric Pole` (`1AWfOhrKwyJMZCYc37oWKRxPuX6o5PriK`) under `Neltech Survey` (`1kvyeYnT4z9Up2Kn2lD1tsz9N7JKA651v`).
   - Maintains `Electric Pole Surveys` and `Gift` tabs.
   - `Index.html` embeds the full Web App directly inside Google Apps Script (`doGet()`).
2. **`web/` + `cloudflare/`**
   - Static Web App (`web/index.html`, `web/app.js`, `web/assets.js`) hosted on Cloudflare Workers Assets (`https://neltech-electric-pole-survey.neltech2021.workers.dev`) and GitHub Pages.
   - `cloudflare/worker.js` serves static assets and proxies `/api/survey`, `/api/gift`, `/api/gift/order`, and `/api/health` to the deployed Apps Script `/exec` URL (`env.APPS_SCRIPT_URL`).
3. **`android/` (Kotlin + Jetpack Compose)**
   - Package `com.neltech.polesurvey` (6-step survey, GPS capture, camera/gallery photo upload, offline pending sync queue, Gift Wallet & Amazon/Flipkart order link saver).
