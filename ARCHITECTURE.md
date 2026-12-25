# NelTech Electric Pole Survey — System Architecture, Stack & AI Rebuild Blueprint

## 1. Project Description
**NelTech Electric Pole Survey** is an offline-first, bilingual (Tamil + English) field survey and asset-tagging system built for electric pole inspection. It runs identically across a **Web App** (GitHub Pages + Cloudflare Workers Assets), a **Standalone Google Apps Script Web App**, and a **Native Kotlin Android App**, writing all structured survey data, photos, QR payloads, and surveyor gift transactions directly into **Google Sheets** and **Google Drive**.

### Core Capabilities
- **1-Tap Quick Survey:** Captures GPS coordinates (`lat`, `lng`, `accuracy`), reverse-geocodes **Street, Area, Village, Pincode, and District** (all editable afterward), and assigns the next sequential Pole ID (`ecpo-1`, `ecpo-2`, `ecpo-3`…).
- **Visual Pole & Condition Selection:** Real reference images for Pole Types (`concrete`, `steel`, `lattice`, `wood`) and Conditions (`good`, `crack`, `tilted`, `critical`), multi-select purpose chips, 8 optional safety questions, Tamil voice notes, and 4 photo slots (`full`, `number`, `base`, `damage`).
- **Google Sheet & Drive Persistence:** Saves only `electric_pole` records into a 46-column sheet (`Electric Pole Surveys`) and uploads compressed JPEG/PNG photos into `<surveyId>_<poleId>` folders inside Google Drive.
- **Sheet-Backed QR Generation:** Builds a structured QR payload directly from the saved Google Sheet row (`buildQrDetailsFromSheetRow_`), embeds an in-sheet `IMAGE(...)` QR formula, renders scannable QR graphics on Web (`qr.js` Canvas + PNG download) and Android (ZXing bitmap + Share/Copy).
- **Surveyor "Gift" Wallet & Redemption:** Awards a random **₹0.20 – ₹1.00** (`20–100 paisa`) credit named `Gift` per unique submitted survey in the `Gift` ledger tab. At **₹100.00+**, unlocks Amazon/Flipkart order link saving directly in the Sheet.
- **Offline Queue & Auto-Sync:** Stores drafts and unsynced records locally (`localStorage` on Web, `SharedPreferences` on Android) for one-tap sync once back online.

---

## 2. CTO System Design

```mermaid
flowchart TD
  subgraph Clients["Field Client Applications"]
    AND["Kotlin Android App\n(Jetpack Compose + Material 3 + ZXing)"]
    WEB["Web App (Vanilla HTML/JS)\n(GitHub Pages / Cloudflare Assets)"]
    GASUI["Apps Script Embedded UI\n(apps-script/Index.html)"]
  end

  subgraph Edge["Edge API Gateway (Cloudflare)"]
    CFW["Cloudflare Worker\n(cloudflare/worker.js)"]
    CFSEC["Secret: env.APPS_SCRIPT_URL"]
    CFASSETS["Static Assets Binding\n(env.ASSETS -> ./web)"]
  end

  subgraph Geo["Location & Geocoding"]
    NOM["OpenStreetMap Nominatim\n(reverse?format=jsonv2)"]
    ANDGEO["Android LocationManager + Geocoder"]
  end

  subgraph Backend["Serverless Google Workspace Backend"]
    GAS["Google Apps Script Web App\n(apps-script/Code.gs)"]
    LOCK["LockService + PropertiesService\n(LAST_ECPO_NUM sequence)"]
    GSHEET["Google Spreadsheet\n('Electric Pole Surveys' & 'Gift')"]
    GDRIVE["Google Drive\n('Neltech Survey / Electric Pole')"]
  end

  AND -->|"HTTPS JSON"| CFW
  WEB -->|"HTTPS JSON"| CFW
  AND --> ANDGEO
  ANDGEO -.->|"Fallback"| NOM
  WEB --> NOM

  CFW --> CFSEC
  CFW --> CFASSETS
  CFW -->|"fetch(redirect:'follow')"| GAS
  GASUI -->|"google.script.run"| GAS

  GAS --> LOCK
  GAS --> GSHEET
  GAS --> GDRIVE
```

### Key Architectural Decisions
1. **Single Source of Truth (`Code.gs`):** All mutations to Google Sheets, Google Drive, `ecpo-N` allocation, and the `Gift` ledger go through Apps Script under `LockService.getScriptLock()` (`30s`) so concurrent field submissions cannot collide on sequence numbers or double-credit Gift rewards.
2. **Edge Proxy Decoupling (`cloudflare/worker.js`):** Clients talk to Cloudflare (`/api/*`) rather than embedding the raw Apps Script `/exec` URL. Rotating or redeploying Apps Script only requires updating `APPS_SCRIPT_URL` in Cloudflare without rebuilding the Web App or Android APK.
3. **Zero-Cost Zero-Server Persistence:** Google Sheets acts as an auditable relational log + visual dashboard (with live `IMAGE(...)` QR formulas), while Google Drive stores structured per-pole photo folders.
4. **Offline-First Client Design:** Survey forms have zero mandatory fields and persist locally before network calls, guaranteeing zero field data loss in weak-signal zones.

---

## 3. Technology Stack

### Backend & Edge
| Layer | Technology | Implementation File(s) | Purpose |
| :--- | :--- | :--- | :--- |
| **Backend Runtime** | Google Apps Script (V8) | `apps-script/Code.gs`, `apps-script/Index.html` | HTTP `doGet` / `doPost`, locking, Sheet/Drive writes, QR payload builder |
| **Primary Database** | Google Sheets (`SpreadsheetApp`) | Sheet ID `189tQcG8aax78dRjsFhjVzHftUkYSn0N5wgCc4UVKMsU` | `Electric Pole Surveys` (46 cols) & `Gift` ledger (11 cols) |
| **Object Storage** | Google Drive (`DriveApp`) | Folder `1AWfOhrKwyJMZCYc37oWKRxPuX6o5PriK` | Per-survey photo folders (`<surveyId>_<poleId>`) |
| **State / Sequence** | `PropertiesService` + `LockService` | `apps-script/Code.gs` | Atomic `LAST_ECPO_NUM` counter & concurrency lock |
| **Edge Proxy & CDN** | Cloudflare Workers + Assets | `cloudflare/worker.js`, `cloudflare/cloudflare.config.ts` | CORS headers, redirect-following proxy, static hosting, secret injection |

### Client Applications
| Platform | Stack & Libraries | Key Files |
| :--- | :--- | :--- |
| **Web App** | Vanilla HTML5, CSS3, ES6 JavaScript, Canvas QR (`qr.js`), Browser Geolocation API, Nominatim API, Web Speech API (`ta-IN`), `localStorage` | `web/index.html`, `web/app.js`, `web/assets.js`, `web/qr.js` |
| **Android App** | Kotlin `2.3.20`, Jetpack Compose BOM `2026.03.01`, Material 3, AGP `9.0.1`, Gradle `9.1.0`, `compileSdk 36`, `minSdk 24`, JDK 17, ZXing Core `3.5.3`, Android `LocationManager` + `Geocoder`, `HttpURLConnection`, `SharedPreferences` | `android/app/build.gradle.kts`, `SurveyModels.kt`, `SurveyRepository.kt`, `MainScreenViewModel.kt`, `MainScreen.kt` |

---

## 4. API & Data Contracts

### Cloudflare Worker Routes -> Apps Script Actions
| Method & Worker Path | Apps Script Target | Purpose |
| :--- | :--- | :--- |
| `GET /api/health` | `doGet?action=ping` | Health check (`surveyType`, `sheetName`, `giftSheet`) |
| `GET /api/next-pole` | `doGet?action=nextPoleNumber` | Peek next `ecpo-N` Pole ID |
| `GET /api/survey-qr?id=<ID>` | `doGet?action=getSurveyDetails&id=<ID>` | Fetch saved Sheet row summary & QR string |
| `GET /api/gift?surveyor=<NAME>` | `doGet?action=giftSummary&surveyor=<NAME>` | Fetch Gift earned, redeemed, ₹ balance, recent transactions |
| `POST /api/survey` | `doPost` (`saveSurvey`) | Save/update `electric_pole` row, upload photos, credit ₹0.20–₹1.00 Gift, return QR |
| `POST /api/gift/order` | `doPost` (`action=placeGiftOrder`) | Redeem ₹100+ Gift balance with Amazon/Flipkart HTTPS order URL |

### Google Sheet Schemas
- **`Electric Pole Surveys` (46 Columns):**
  `Survey ID`, `Status`, `Surveyor`, `Gift (INR)`, `Created At`, `Updated At`, `District`, `Local Body`, `Taluk`, `Ward`, `Street`, `Area`, `Village`, `Pincode`, `Landmark`, `Pole ID`, `No Pole ID Marked`, `Pole Number Present`, `Latitude`, `Longitude`, `GPS Accuracy (m)`, `Location Source`, `Map Link`, `Pole Type`, `Purpose`, `Estimated Height (m)`, `Installation Date`, `Current Condition`, `Street Light Present`, `Street Light Working`, `Visible Cracks`, `Visible Rust`, `Pole Leaning`, `Tree Branch Obstruction`, `Base Damage`, `Replacement Assessment`, `Last Inspection Date`, `Maintenance Status`, `Notes`, `Drive Photo Folder`, `Photo: Full Pole`, `Photo: Pole Number`, `Photo: Base Condition`, `Photo: Damage`, `QR Data`, `QR Code`.
- **`Gift` (11 Columns):**
  `Transaction ID`, `Timestamp`, `Surveyor`, `Reward Name`, `Entry Type`, `Survey ID`, `Platform`, `Amount (INR)`, `Balance (INR)`, `Order Link`, `Notes`.

---

## 5. Deployment & CI/CD Flow

```mermaid
flowchart LR
  DEV["Developer / git push main"] --> GH["GitHub Repository\nnisath-android/neltech-electric-pole-survey"]

  GH -->|"pages.yml"| GHP["GitHub Pages\nStatic Web App (./web)"]
  GH -->|"Cloudflare Workers Builds"| CF["Cloudflare Worker\nnpx wrangler deploy --assets web\n+ Secret APPS_SCRIPT_URL"]
  GH -->|"android-apk.yml\n(android/** changes)"| APK["GitHub Actions Gradle Build\nassembleDebug -> Artifact\n+ Release tag 'latest'"]

  GAS["Google Apps Script Project\nCode.gs + Index.html"] -->|"Manual Web App Deploy\n(Execute as Me / Anyone)"| EXEC["Apps Script /exec URL"]
  EXEC -.->|"Stored as Secret"| CF
```

### Live Production Endpoints
- **Cloudflare App & API Proxy:** https://neltech-electric-pole-survey.neltech2021.workers.dev/
- **GitHub Pages Web App:** https://nisath-android.github.io/neltech-electric-pole-survey/
- **Google Apps Script `/exec`:** https://script.google.com/macros/s/AKfycbzLPhjhgEapIWepJ-eMSvwIBbhA4K7_AeeBFJoIpvURZHXp1MFt_xh_ji1ymyJRCbvo4w/exec
- **Latest Android APK (GitHub Release):** https://github.com/nisath-android/neltech-electric-pole-survey/releases/download/latest/neltech-electric-pole-survey-debug.apk

---

## 6. Copy-Paste Master Prompt (Rebuild From Scratch With Another AI Agent)

```markdown
Act as a Principal Full-Stack Architect, Android Kotlin Engineer, and DevOps Lead. Build the complete **NelTech Electric Pole Survey** platform from scratch in a clean monorepo:
1. Google Apps Script Backend (`apps-script/Code.gs` + bundled `apps-script/Index.html`)
2. Cloudflare Worker Edge Proxy + Static Hosting (`cloudflare/worker.js`, `cloudflare/cloudflare.config.ts`)
3. Offline-First Web App (`web/index.html`, `web/app.js`, `web/assets.js`, `web/qr.js`)
4. Native Kotlin Android App (`android/` using Jetpack Compose + Material 3)
5. GitHub Actions CI/CD (`.github/workflows/pages.yml`, `.github/workflows/android-apk.yml`)

### Requirements
1. **Strict Scope & Storage (Google Sheets + Drive)**
   - Accept only `surveyType === "electric_pole"` surveys.
   - Save records to Google Spreadsheet `<SPREADSHEET_ID>`, tab `"Electric Pole Surveys"` (46 columns including `QR Data` and `=IMAGE(...)` `QR Code` formula).
   - Upload up to 4 compressed JPEG photos (`full`, `number`, `base`, `damage`) into per-survey subfolders (`<surveyId>_<poleId>`) inside Google Drive folder `<DRIVE_FOLDER_ID>`.
   - All survey questions must remain optional (never block submission on empty fields).

2. **Quick Survey & Auto Location**
   - Provide a prominent **Quick Survey** button in both Web and Android UIs.
   - Clicking Quick Survey captures current GPS (`lat`, `lng`, `accuracy`), reverse-geocodes into `street`, `area`, `village`, `pincode`, and `district` (Nominatim on Web; Android `Geocoder` + Nominatim fallback on Android), and fills editable inputs automatically.
   - Auto-increment Electricity Pole Name sequentially (`ecpo-1`, `ecpo-2`, `ecpo-3`...) backed by `PropertiesService` + sheet scan on Apps Script (`action=nextPoleNumber`) with local offline fallback, while keeping Pole ID editable or skippable (`No Pole ID`).

3. **Visual UI & Sheet-Backed QR Code Generation**
   - Bilingual Tamil + English labels across a 6-step survey wizard (Basic Details, GPS, Pole Type & Purpose, Condition & Checklist, Photos & Notes, Review & Submit).
   - Display pole-type visual reference cards (Concrete, Steel, Lattice, Wooden) in Quick Survey and Step 3, condition visuals, and Tamil speech-to-text notes on Web.
   - After submit and from Saved History, generate and display a scannable QR built from the saved Google Spreadsheet row details (row number, Sheet deep-link, Pole ID, address, GPS, condition, surveyor). Support PNG download and copy on Web (`qr.js` Canvas) and ZXing bitmap + share/copy on Android.

4. **Surveyor "Gift" Wallet & ₹100 Redemption**
   - On every unique `submitted` survey, atomically credit a random reward between ₹0.20 and ₹1.00 (`20–100 paisa`) under Reward Name `"Gift"` in the `"Gift"` sheet tab (idempotent per Survey ID via `LockService`).
   - Show live Gift wallet balance and ₹100 progress bar on Web and Android.
   - Once balance >= ₹100, unlock Amazon / Flipkart order redemption (`action=placeGiftOrder`), validate HTTPS order URL, deduct redeemed amount, and save the order link in the `"Gift"` sheet tab.

5. **API Proxy, Sync & CI/CD**
   - Cloudflare Worker serves `./web` assets and proxies `/api/health`, `/api/next-pole`, `/api/survey-qr`, `/api/gift`, `/api/gift/order`, and `/api/survey` to secret `env.APPS_SCRIPT_URL` with CORS headers and `redirect: 'follow'`.
   - Web and Android default to the Cloudflare Worker endpoint, allow endpoint testing/override in Settings, store offline drafts/pending records locally, and sync pending records on demand.
   - `.github/workflows/pages.yml` deploys `./web` to GitHub Pages on `main`.
   - `.github/workflows/android-apk.yml` builds `assembleDebug` on `main` (JDK 17, runner Android SDK licenses, Google Maven Central mirror in `android/settings.gradle.kts` to prevent Maven 429s, `--max-workers=2` + retry), uploads workflow artifact, and publishes/clobbers GitHub Release `latest`.
   - Connect Cloudflare Workers Builds on `main` with `npx wrangler deploy --name <worker> --assets web --compatibility-date 2026-01-01 --keep-vars cloudflare/worker.js`.
```
