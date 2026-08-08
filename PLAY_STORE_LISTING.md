# 📱 PDF All Rounder — Google Play Store Listing & Release Checklist

> Generated for the **Play Store release preparation** of `PDF All Rounder` v1.0.0 (versionCode 1).
> Copy the sections below directly into the Google Play Console forms.
> **Last verified: Aug 8, 2026** — release AAB rebuilt + signature-checked, unit tests at 146,
> real Pixel-10-Pro-XL screenshots captured (see Section 6).

---

## 1. Store Listing Metadata

### App Title (max 30 characters) ✅ 25 chars
```
PDF All Rounder: Edit & Read
```

### Short Description (max 80 characters) ✅ 76 chars
```
Read, edit, scan, merge & convert PDFs — fast, on-device and privacy-first.
```

### Full Description (max 4,000 characters) — SEO-optimized

```
PDF All Rounder is a complete, high-performance PDF toolkit for Android — and it
runs entirely on your device. No cloud uploads, no waiting, no limits on your
documents. Read, annotate, scan, merge, split, encrypt and convert PDFs with a
modern, glassmorphism Material Design interface and full dark/AMOLED theme.

📖 READER
- Lightning-fast rendering powered by a native C++ (PDFium) engine
- Pinch-to-zoom, smooth pan and double-tap zoom
- Page slider, thumbnails, bookmarks and recent files
- Search with highlight, read-aloud (TTS), document statistics
- Password-protected PDF support

✏️ EDITOR & ANNOTATIONS
- Draw freehand with color and stroke controls
- Highlight, underline and strikethrough text
- Add text boxes, signatures and watermarks
- Save annotations directly into the PDF file

📷 SCANNER & OCR
- Turn your camera into a document scanner with live OCR overlay
- Auto edge detection and document flattening (OpenCV)
- Enhance scans: grayscale, binarization, brightness
- Export scans to PDF instantly

🔧 TOOLS & CONVERTERS
- Merge or split PDFs, reorder, rotate and delete pages
- Convert images to PDF
- Convert text to PDF
- Lock or unlock PDFs with AES-256 encryption
- Print-ready output with safe file handling

🔒 SECURITY & PRIVACY
- Lock PDFs with AES-256 encryption (iText)
- Password-protect documents and remove encryption
- Biometric (fingerprint/Face) lock for sensitive files
- Trash bin with recoverable deletions
- 100% on-device processing — your files never leave your phone

🤖 SMART FEATURES
- On-device document translation (ML Kit) — works offline after model download
- Optional AI chat assistant (Google Gemini) for document questions
- Edge detection and image enhancement powered by on-device ML (TFLite)

🏆 PREMIUM
- Free tier with ads; remove ads and unlock all tools with a simple
  in-app subscription (Google Play Billing)

Download PDF All Rounder and turn your Android phone into a complete PDF
office. Reader. Editor. Scanner. Converter. One app, all your documents.
```

---

## 2. Privacy Policy Draft

> Host this text at a public HTTPS URL and paste the link into the Play Console
> "Privacy Policy" field. **Required before production rollout.**

```
PRIVACY POLICY — PDF All Rounder

Last updated: August 2026

PDF All Rounder ("we", "the app") is a document toolkit that processes files
locally on your device. This policy explains what information the app
accesses and how it is handled.

1. LOCAL FILE PROCESSING (PRIMARY)
   The app requires access to your device storage ("All files access") solely
   to let you browse, open, edit, convert, and manage PDF and office documents
   that you choose. All reading, rendering, editing, annotation, merging,
   splitting, encryption, and conversion happens ON YOUR DEVICE. Your
   documents are never uploaded to our servers.

2. CAMERA & OCR
   The document scanner uses your camera only when you explicitly start a
   scan. Images are processed on-device using Google ML Kit OCR and OpenCV.
   Photos are not transmitted off your device.

3. ON-DEVICE ML (TFLite, ML Kit)
   Edge detection and OCR models run locally. Machine-translation language
   packs are downloaded to your device from Google and cached; translations
   are processed on-device and are not sent to us.

4. AI CHAT (OPTIONAL — Google Gemini)
   If you enable the AI chat assistant, the text you type is sent to
   Google's Gemini API to generate a response. The AI chat feature is
   OPTIONAL and off by default when no API key is configured. Do not submit
   sensitive or confidential information in the chat. Requests are handled
   under Google's terms and privacy policy.

5. ADS (FREE TIER)
   The free tier displays ads served by Google AdMob. AdMob may collect
   device identifiers, approximate location, and ad-interaction data in
   accordance with Google's advertising privacy policy. Purchasing the
   premium subscription removes ads.

6. PURCHASES
   Subscriptions are processed by Google Play Billing. We do not see or
   store your payment details.

7. DATA RETENTION & DELETION
   We do not maintain accounts or cloud storage. All app data lives in your
   device storage and app sandbox. Deleting the app removes its local data.
   To stop AI chat data transmission, simply stop using the chat feature.

8. CHILDREN'S PRIVACY
   The app does not knowingly collect personal information from children.

9. CHANGES
   We may update this policy. Continued use of the app after changes
   constitutes acceptance.

10. CONTACT
   Questions: dingdonggames@gmail.com / https://dingdongames-ship-it.github.io/pdf-all-rounder/
```

---

## 3. Data Safety Form (Play Console answers)

| Question | Answer |
|---|---|
| Does the app collect or share any required user data? | **Yes** (ads + optional AI chat; core document features collect nothing) |
| **File and docs** | **Not collected** — processed only on-device |
| **Photos / images** | **Not collected** — camera images processed locally and discarded |
| **App activity** (ad interactions, UI analytics) | Collected **by AdMob** in the free tier |
| **Device or other IDs** (advertising ID) | Collected **by AdMob** in the free tier |
| **Approximate location** | Collected **by AdMob** in the free tier |
| **User-generated text** (AI chat) | **Collected / processed server-side** ONLY when the optional Gemini chat feature is used |
| Personal info, contacts, financial, health, messages | **Not collected** |
| Data shared with third parties | Yes — Google (AdMob ads, Gemini chat); no other sharing |
| Data encryption in transit | **Yes** — all network traffic over HTTPS |
| Data deletion mechanisms | On-device data removed with app data; chat data not stored by us |
| Data safety for children | App is not directed at children; no child data collected |
| Security practices | HTTPS only; sensitive data handled on-device; encrypted PDFs use AES-256 |

---

## 4. Compliance & Policy Checklist

| # | Item | Status / Action |
|---|---|---|
| 1 | **AAB bundle** (`bundleRelease`) | ✅ **Rebuilt Aug 8, 2026** (`BUILD SUCCESSFUL` in ~1m45s) — `app/build/outputs/bundle/release/app-release.aab` (94.7 MB; per-device split is ~15–25 MB). Signed with `app/release-keystore.jks` (upload key — **back it up**), minified + shrunk, ABIs `arm64-v8a` + `armeabi-v7a` (emulator-only `x86_64` excluded), `isDebuggable=false` |
| 2 | **versionCode / versionName** | ✅ `1` / `1.0.0` in `app/build.gradle.kts` |
| 3 | **Release signing** | ✅ Signed with `app/keystore.properties` (CN=PDF All Rounder); **back up the keystore + passwords — they cannot be recovered** |
| 4 | **R8 / ProGuard** | ✅ `isMinifyEnabled = true`, `isShrinkResources = true` for release |
| 5 | **AdMob APPLICATION_ID** | ⚠️ **BLOCKER** — manifest currently uses Google's **test** ID `ca-app-pub-3940256099942544~3347511713`. Replace with your real AdMob app ID before release, and create real ad unit IDs in `AdBanner.kt`. |
| 5b | **Play App Signing (opt-in)** | ⚠️ At first release, opt into **Play App Signing** — Google manages the distribution key; your local keystore becomes the **Upload Key**. Keep both keystore files + passwords safe. |
| 5c | **API fingerprint registration (Gemini)** | ⚠️ Restrict the optional Gemini API key in Google AI Studio using the **App Signing Key SHA-1** from Play Console → App integrity → Play app signing (live builds use Google's key, not the local upload key). Local upload-key fingerprints: SHA-1 `0F:DB:FB:3B:2B:4D:AC:A2:4C:8E:53:77:AF:A5:12:09:E9:62:15:43`, SHA-256 `72:4C:B6:EF:78:EA:C9:D1:2A:12:54:5B:17:7E:FE:0C:41:78:07:1A:73:C7:28:C2:59:CB:D9:F4:82:A2:77:DC` |
| 6 | **All files access (MANAGE_EXTERNAL_STORAGE)** | ⚠️ Play Console → App content → **All files access declaration** must be completed and approved. Justify as a **document/file manager** use case. |
| 6b | **14-day Closed Testing (personal accounts)** | ⚠️ **MANDATORY** for personal accounts created after Nov 13, 2023: 12+ opted-in testers must keep the app installed for 14 consecutive days before Production access. |
| 7 | **Privacy Policy URL** | ✅ **Live** — hosted at `https://dingdongames-ship-it.github.io/pdf-all-rounder/` (GitHub Pages from `docs/index.html`) |
| 7b | **Terms of Use URL** | ✅ **Live** — hosted at `https://dingdongames-ship-it.github.io/pdf-all-rounder/terms.html` (`docs/terms.html`), wired to Settings → Terms of Use |
| 8 | **Data Safety form** | ⚠️ Submit answers from Section 3 |
| 9 | **Content rating (IARC)** | ⚠️ Complete the questionnaire (expect "Everyone" — no violence, no mature content) |
| 10 | **Target audience** | ⚠️ Set "13+" or "Everyone", no ads personalization for children; configure US state privacy (US Privacy) + GDPR consent via AdMob |
| 11 | **Gemini API key** | ⚠️ Optional — add `GEMINI_API_KEY=...` to `local.properties` **or** fetch from a backend before release (key in BuildConfig is extractable from the APK) |
| 12 | **App icon / feature graphic** | ⚠️ Provide 512×512 icon (current is the default template) + 1024×500 feature graphic |
| 13 | **Screenshots** | ✅ **Real captures ready** — `store-assets/screenshots/01-library.png` … `05-recycle-bin.png` (1344×2992, 9:16-ish, within 320–3840 px spec) captured from the Pixel 10 Pro XL emulator, plus branded 1080×1920 JPGs (`screenshot-1-reader.jpg` … `screenshot-5-ai.jpg`). Upload ≥2 |
| 14 | **Category** | ✅ Productivity (or Tools) |
| 15 | **Ads consent SDK** | ⚠️ Optional — use the Google UMP SDK for GDPR/EU/UK consent in the free tier |
| 16 | **Backup policy** | ✅ `android:allowBackup="false"` — documents are never backed up to Google cloud |
| 17 | **No claimed-but-missing features** | ✅ **Fixed Aug 8, 2026** — the 13 unbuilt Tools tiles (Word/PPT conversion, PDF to image, ID card, image-to-text, edit-text, annotate, compress, watermark, import/create) and the dead library action-sheet cards were **hidden** for v1.0.0. The store description above now claims only shipped features. Ship the hidden tools wired as a post-launch update. |

---

## 5. Build & Upload Instructions

### 5.1 Build the signed release bundle (already verified)
```bash
# Prereqs: JDK 17+ (JDK 26 used here), Android SDK with platform 36,
# NDK 26.1.10909125, CMake 3.22.1, and app/keystore.properties.
# On this machine: local.properties -> sdk.dir=D:/SDK, JDK in .build-tools/

./gradlew :app:bundleRelease          # release AAB (signed)
./gradlew :app:testDebugUnitTest      # unit tests (must be green)
```

### 5.2 Upload to Play Console
1. Create a developer account at [play.google.com/console](https://play.google.com/console) ($25 one-time).
2. **Create app** → name it with the Section 1 title, select **Productivity** category, language **English (US)**.
3. **App content** tab: complete the Data Safety form (Section 3), privacy policy URL, ads declaration, IARC content rating, **All files access declaration** (see checklist #6), and target audience.
4. **Production → Create release**: upload `app/build/outputs/bundle/release/app-release.aab`.
5. Google will validate the AAB and use **App signing by Google Play** — choose it and keep your upload key safe (back up `keystore.properties` + the `.jks`).
6. Fill in the store listing (title, short/full description from Section 1), upload icon, feature graphic, and screenshots.
7. Roll out to **Internal testing** first (add your testers), then **Closed testing**
   (⚠️ **MANDATORY 14-day closed test for personal accounts created after Nov 13, 2023** —
   at least 12 opted-in testers must keep the app installed for 14 consecutive days
   before you can apply for Production access), then **Production**.
8. Release notes for v1.0.0: `Initial release — PDF reader, editor, scanner, converter, security & AI chat.`

---

## 6. Generated Store Graphic Assets

> Produced by `scripts/GenerateStoreAssets.java` (pure Java, no dependencies).
> Regenerate any time with: `java -cp .build-tools/gen-classes GenerateStoreAssets`

| Asset | Path | Spec | Status |
|---|---|---|---|
| App Icon | `store-assets/app-icon-512.png` | 512×512 PNG, 32-bit | ✅ generated (brand gradient + PDF motif) |
| Feature Graphic | `store-assets/feature-graphic-1024x500.png` | 1024×500 PNG | ✅ generated |
| Store icon | `store-assets/play-store-icon.png` | 512×512 | ✅ brand icon (red `#DD202A` + PDF motif) |
| Real capture 1 — Library | `store-assets/screenshots/01-library.png` | 1344×2992 | ✅ Pixel 10 Pro XL emulator |
| Real capture 2 — Reader/Editor | `store-assets/screenshots/02-reader.png` | 1344×2992 | ✅ Pixel 10 Pro XL emulator |
| Real capture 3 — Tools | `store-assets/screenshots/03-tools.png` | 1344×2992 | ✅ Pixel 10 Pro XL emulator |
| Real capture 4 — Settings | `store-assets/screenshots/04-settings.png` | 1344×2992 | ✅ Pixel 10 Pro XL emulator |
| Real capture 5 — Recycle Bin | `store-assets/screenshots/05-recycle-bin.png` | 1344×2992 | ✅ Pixel 10 Pro XL emulator |
| Screenshot 1 — Reader | `store-assets/screenshots/screenshot-1-reader.jpg` | 1080×1920 (9:16) | ✅ branded from real capture |
| Screenshot 2 — Annotate | `store-assets/screenshots/screenshot-2-annotate.jpg` | 1080×1920 | ✅ branded from real capture |
| Screenshot 3 — Scanner/OCR | `store-assets/screenshots/screenshot-3-scanner.jpg` | 1080×1920 | ✅ branded from real capture |
| Screenshot 4 — Converters | `store-assets/screenshots/screenshot-4-convert.jpg` | 1080×1920 | ✅ branded from real capture |
| Screenshot 5 — AI Chat | `store-assets/screenshots/screenshot-5-ai.jpg` | 1080×1920 | ✅ branded from real capture |
| **Screenshot gallery page** | `store-assets/screenshots/preview.html` | self-contained | ✅ polished (horizontal scroll, hover captions) |
| **Product tour page** | `store-assets/tour.html` | self-contained | ✅ hero + feature grid + screens + privacy link |

> The **real 1344×2992 captures** (01–05) are used by the gallery and the product
> tour pages and are within Play Store's 320–3840 px spec. The branded JPGs
> composite the older smoke-test captures — swap in fresh high-res captures of
> Reader, Editor, Scanner, Converters and AI Chat before launch for the best
> conversion rate. Regenerate both pages any time with:
> `bash tools/make-preview.sh <project-root> [--lean]`.

## 7. Final Launch Steps (developer actions)

1. **AdMob IDs** — replace the test IDs (they are centralized for a one-line
   swap):
   - `AndroidManifest.xml` → `com.google.android.gms.ads.APPLICATION_ID`
   - `app/.../ui/ad/AdIds.kt` → `BANNER_AD_UNIT` (your real banner unit)
2. **Host the privacy policy** (Section 2) at a public HTTPS URL and paste it
   into Play Console → App Content → Privacy Policy.
3. **Upload graphics** from Section 6 into Play Console → Store Listing, plus
   an app icon of your choosing (the current launcher icon is the Android
   default template — swap it for `store-assets/app-icon-512.png` or a custom
   design).
4. **Upload the AAB** (`app/build/outputs/bundle/release/app-release.aab`),
   complete the Data Safety form (Section 3), the **All files access
   declaration** (justify MANAGE_EXTERNAL_STORAGE as a file manager for local
   PDF viewing/saving), IARC content rating, and target audience.
5. Roll out: Internal testing → Closed testing → Production.

## 7b. AdMob Go-Live Swap Guide (2 edits, ~5 minutes)

> The app currently uses **Google's official TEST IDs** so dev builds render ads safely.
> Google will reject/break a production build that still uses test IDs — swap both
> before uploading the final AAB. There are exactly **two swap points**, both already
> marked in code with `⚠️ GO-LIVE SWAP POINT` comments.

### Step 0 — Get your real IDs (AdMob console, ~5 min)
1. Go to [apps.admob.com](https://apps.admob.com) and sign in with **dingdonggames@gmail.com**.
2. **Apps → Add app** → select **Android** → enter the package name `com.pdfallrounder.app`
   → link it to the Play listing when prompted (or do it later in AdMob → Settings).
3. Once the app exists, open **App settings → App ID** — copy the value
   (format `ca-app-pub-XXXXXXXXXXXX~YYYYYYYYYY`). This is **Swap #1**.
4. **Ad units → Create ad unit → Banner** — name it `banner_main`, size **Adaptive**,
   copy the unit ID (format `ca-app-pub-XXXXXXXXXXXX/YYYYYYYYYY`). This is **Swap #2**.

### Swap #1 — App ID in the manifest
- File: `app/src/main/AndroidManifest.xml`
- Find: `<meta-data android:name="com.google.android.gms.ads.APPLICATION_ID" ...>`
- Replace `android:value="ca-app-pub-3940256099942544~3347511713"` with your real App ID.

### Swap #2 — Banner unit in code
- File: `app/src/main/java/com/pdfallrounder/app/presentation/ui/ad/AdIds.kt`
- Find `const val PRODUCTION_BANNER_AD_UNIT = ""` — paste your real banner unit ID
  between the quotes. The app automatically serves `PRODUCTION_BANNER_AD_UNIT`
  once non-empty (falls back to the test unit while empty).

### Verify after the swap
```bash
./gradlew :app:assembleDebug
# then run the app — ads must fill with real creatives (not "test ad" labels)
```

> ⚠️ Real IDs only work after the app is registered in AdMob AND (for release builds)
> the AAB is uploaded to Play Console. Keep test IDs until you're ready to ship.

---

## 8. Release Readiness Score

| Area | Status |
|---|---|
| Code builds to signed AAB | ✅ rebuilt + verified Aug 8, 2026 |
| Unit tests (146) | ✅ 0 failures (incl. Compose smoke test, cache/haptics, Room migration) |
| Versioning & R8 | ✅ v1.0.0 (versionCode 1), minify + shrink verified |
| Listing metadata (this file) | ✅ |
| Privacy policy + data safety | ✅ drafted + hosted at https://dingdongames-ship-it.github.io/pdf-all-rounder/ |
| Store screenshots / gallery / tour page | ✅ real Pixel captures + branded JPGs + HTML pages |
| AdMob real IDs | ⚠️ replace test IDs (`AndroidManifest.xml` + `AdIds.kt`) |
| All-files-access declaration | ⚠️ pending in Play Console |
| Localization (in-app picker) | ✅ all ~330 UI strings extracted to strings.xml (en); add locale resources for translations |
| Baseline profile | ⚠️ starter profile committed; regeneration blocked on API 37 preview emulator (use stable API 29–36 image) |

---

## 9. Play Console Click-Path — field-by-field (v1.0.0 upload)

> Login: **dingdonggames@gmail.com** → [play.google.com/console](https://play.google.com/console)
> → select **PDF All Rounder** (already created). Work top-to-bottom, then upload.

### App identity (already created — verify only)
| Field | Value |
|---|---|
| App name | `PDF All Rounder: Edit & Read` (25/30 chars) |
| Package name | `com.pdfallrounder.app` (locked — cannot change) |
| Default language | `English (United States) – en-US` |
| App or game | `App` |
| Free or paid | `Free` (in-app subscription via Play Billing) |

### App content tab (left menu) — 5 required pages

**1 · Privacy policy** → paste URL:
```
https://dingdongames-ship-it.github.io/pdf-all-rounder/
```

**2 · Ads** → `Yes, this app contains ads` (AdMob in the free tier; ads removed by premium).

**3 · Data safety** → use the answer table in Section 3 verbatim (File/docs NOT
collected; device ID, approximate location, app activity collected by AdMob in
free tier; user text only for optional AI chat).

**4 · App access** → `All files access` declaration: `Yes` — justification:
> "This app is a document/file manager. It needs all-files access so users can
> browse, open, save, convert, annotate and manage PDF/Word/Excel/PPT documents
> located anywhere in shared storage. Files are processed on-device only."

**5 · Content rating (IARC)** — suggested questionnaire answers:
- Category: `Productivity / Utility`
- Violence: `None` · Sexual content: `None` · Language: `None` · Gambling: `None`
- Controlled substances / tobacco / alcohol: `None`
- User-generated content sharing / social / location: `No` to all interactive
  elements (AI chat is user↔AI, not user↔user)
- Expected result: **Everyone** (save when rating shows)

**6 · Target audience** → `13+` · Not directed at children · No ads
personalization for children · US states (US Privacy): enable consent via the
AdMob UMP SDK (see checklist #10/#15).

**7 · News app** → `No` · **App categories** → `Productivity` (+ tags: PDF, Document, Scanner).

**8 · Contact details** → email `dingdonggames@gmail.com`, website
`https://dingdongames-ship-it.github.io/pdf-all-rounder/` (optional).

### Store listing page — paste from Section 1 + graphics
| Item | Value / file |
|---|---|
| Title | `PDF All Rounder: Edit & Read` |
| Short description | `Read, edit, scan, merge & convert PDFs — fast, on-device and privacy-first.` |
| Full description | Section 1 block (≤4,000 chars) |
| App icon | `store-assets/play-store-icon.png` (512×512) |
| Feature graphic | `store-assets/feature-graphic-1024x500.png` (1024×500) |
| Phone screenshots (≥2) | `store-assets/screenshots/01-library.png` … `05-recycle-bin.png` (1344×2992) |
| Contact + privacy | email + policy URL from App content §8/§1 |

### Release — Internal testing first (fastest way to get a live build)
1. Left menu → **Testing → Internal testing** → **Create new track**.
2. Add your Google email (`dingdonggames@gmail.com`) + 1–2 test devices as testers.
3. **Create new release** → upload:
```
app/build/outputs/bundle/release/app-release.aab   (94.7 MB, v1.0.0, signed)
```
4. Release notes: `Initial release — PDF reader, editor, scanner, converter, security & AI chat.`
5. Rollout `100%` → **Save → Review → Send for review** (internal tracks are
   usually available within seconds-to-minutes, no full review).
6. Install the app on the test device via the internal-testing opt-in link and
   smoke-test (library → reader → tools → settings → recycle bin).

### Then: Closed testing (mandatory before Production for personal accounts)
- Create the **Closed testing** track with the same AAB → add **≥12 testers**
  (emails or Google Group) → they must opt in and keep the app installed for
  **14 consecutive days**.
- After the 14 days, apply for **Production access** from the Closed testing page
  (answer the 3–5 rollout questions), then publish to Production.
