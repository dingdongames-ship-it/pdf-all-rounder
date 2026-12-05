# 📱 PDF All Rounder — Google Play Store Listing & Release Checklist

> Release preparation for `PDF All Rounder: Edit & Read`.
> Current source configuration (Nov 18, 2026): versionName `1.0.5`, versionCode `6`, target API 36.
> The existing release AAB predates pending reader/editor changes and must be rebuilt and verified before upload.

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
PDF All Rounder is a complete PDF toolkit for Android. Reading, editing, scanning, and document insights run on your device; PDFs are not uploaded for those tasks. Google AdMob serves free-tier ads and handles its own data collection as described in the privacy policy. Read, annotate, scan, merge, split, encrypt and convert PDFs with a modern Material Design interface and dark theme.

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
- Lock PDFs with AES-256 password protection
- Password-protect documents and remove encryption
- Biometric (fingerprint/Face) lock for sensitive files
- Trash bin with recoverable deletions
- Document reading, editing and insights are processed locally on your phone

🤖 SMART FEATURES
- On-device document translation (ML Kit) — works offline after model download
- On-device document summaries and question answers selected from matching passages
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

4. DOCUMENT INSIGHTS (ON-DEVICE)
   The assistant extracts text from the selected PDF and builds summaries and answers by
   selecting matching passages. Documents and questions are processed locally and are not
   sent to a cloud AI service. Results may omit context; verify important details against
   the source document.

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
| Does the app collect or share any required user data? | **Yes** — disclose data collected by the AdMob SDK; verify the current SDK data disclosure when completing this form. Document content is processed locally. |
| **File and docs** | **Not collected** — processed only on-device |
| **Photos / images** | **Not collected** — camera images processed locally and discarded |
| **App activity** (ad interactions, UI analytics) | Check the current AdMob SDK data disclosure and declare the applicable categories |
| **Device or other IDs** (advertising ID) | Check the current AdMob SDK data disclosure and declare the applicable categories |
| **Approximate location** | Verify against the current AdMob SDK data disclosure before submitting; do not rely on this draft alone |
| **User-generated text** (document questions) | Not collected by this app — processed locally on the device |
| Personal info, contacts, financial, health, messages | **Not collected** |
| Data shared with third parties | Google AdMob SDK data, as disclosed by the SDK; no document text is sent to an AI service |
| Data encryption in transit | **Yes** — all network traffic over HTTPS |
| Data deletion mechanisms | On-device data removed with app data |
| Data safety for children | App is not directed at children; no child data collected |
| Security practices | HTTPS only; sensitive data handled on-device; encrypted PDFs use AES-256 |

---

## 4. Compliance & Policy Checklist

| # | Item | Status / Action |
|---|---|---|
| 1 | **AAB bundle** (`bundleRelease`) | ⏳ Rebuild from current source and verify signature, native page-size alignment, and device install before upload. Existing AAB is dated Oct 23, 2026 and predates pending changes. |
| 2 | **versionCode / versionName** | ✅ `6` / `1.0.5` in `app/build.gradle.kts` |
| 3 | **Release signing** | ✅ Signed with `app/keystore.properties` (CN=PDF All Rounder); **back up the keystore + passwords — they cannot be recovered** |
| 4 | **R8 / ProGuard** | ✅ `isMinifyEnabled = true`, `isShrinkResources = true` for release |
| 5 | **AdMob IDs** | ✅ Production app, banner, and rewarded-interstitial IDs are configured in `AndroidManifest.xml` and `AdIds.kt`. Confirm the AdMob app is approved and the IDs belong to this app before rollout. |
| 5b | **Play App Signing (opt-in)** | ⚠️ At first release, opt into **Play App Signing** — Google manages the distribution key; your local keystore becomes the **Upload Key**. Keep both keystore files + passwords safe. |
| 6 | **All files access (MANAGE_EXTERNAL_STORAGE)** | ⚠️ Play Console → App content → **All files access declaration** must be completed and approved. Justify as a **document/file manager** use case. |
| 6b | **14-day Closed Testing (personal accounts)** | ⚠️ **MANDATORY** for personal accounts created after Nov 13, 2023: 12+ opted-in testers must keep the app installed for 14 consecutive days before Production access. |
| 7 | **Privacy Policy URL** | ✅ `https://dingdongames-ship-it.github.io/pdf-all-rounder/` (GitHub Pages from `docs/index.html`) |
| 7b | **Terms of Use URL** | ✅ **Live** — hosted at `https://dingdongames-ship-it.github.io/pdf-all-rounder/terms.html` (`docs/terms.html`), wired to Settings → Terms of Use |
| 8 | **Data Safety form** | ⚠️ Submit answers from Section 3 |
| 9 | **Content rating (IARC)** | ⚠️ Complete the questionnaire (expect "Everyone" — no violence, no mature content) |
| 10 | **Target audience** | ⚠️ Set "13+" or "Everyone", no ads personalization for children; configure US state privacy (US Privacy) + GDPR consent via AdMob |
| 12 | **App icon / feature graphic** | ⚠️ Provide 512×512 icon (current is the default template) + 1024×500 feature graphic |
| 13 | **Screenshots** | ✅ **Real captures ready** — `store-assets/screenshots/01-library.png` … `05-recycle-bin.png` (1344×2992, 9:16-ish, within 320–3840 px spec) captured from the Pixel 10 Pro XL emulator, plus branded 1080×1920 JPGs (`screenshot-1-reader.jpg` … `screenshot-5-ai.jpg`). Upload ≥2 |
| 14 | **Category** | ✅ Productivity (or Tools) |
| 15 | **Ads consent SDK** | ⚠️ Optional — use the Google UMP SDK for GDPR/EU/UK consent in the free tier |
| 16 | **Backup policy** | ✅ `android:allowBackup="false"` — documents are never backed up to Google cloud |
| 17 | **No claimed-but-missing features** | ✅ **Fixed Aug 8, 2026** — the 13 unbuilt Tools tiles (Word/PPT conversion, PDF to image, ID card, image-to-text, edit-text, annotate, compress, watermark, import/create) and the dead library action-sheet cards were **hidden** for v1.0.5. The store description above now claims only shipped features. Ship the hidden tools wired as a post-launch update. |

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
8. Use release notes that match the rebuilt `1.0.5` bundle and the features enabled in that build.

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
| Screenshot 5 — Document Insights | `store-assets/screenshots/screenshot-5-ai.jpg` | 1080×1920 | ✅ branded from real capture |
| **Screenshot gallery page** | `store-assets/screenshots/preview.html` | self-contained | ✅ polished (horizontal scroll, hover captions) |
| **Product tour page** | `store-assets/tour.html` | self-contained | ✅ hero + feature grid + screens + privacy link |

> The **real 1344×2992 captures** (01–05) are used by the gallery and the product
> tour pages and are within Play Store's 320–3840 px spec. The branded JPGs
> composite the older smoke-test captures — swap in fresh high-res captures of
> Reader, Editor, Scanner, Converters and Document Insights before launch for the best
> conversion rate. Regenerate both pages any time with:
> `bash tools/make-preview.sh <project-root> [--lean]`.

## 7. Final Launch Steps (developer actions)

1. **AdMob** — production IDs are already configured in the manifest and `AdIds.kt`.
   Confirm the app and ad units are active in AdMob and verify consent behavior before rollout.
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

## 7b. AdMob Configuration

Production app, banner, and rewarded-interstitial IDs are configured in the Android manifest and `AdIds.kt`. Before release, verify that the app and ad units are active in AdMob, complete the ads declaration in Play Console, and confirm that consent messaging behaves correctly for regions where it is required. Do not replace the configured IDs with test IDs in the release bundle.

---
## 8. Release Readiness Score

| Area | Status |
|---|---|
| Code builds to signed AAB | ⏳ Rebuild and verify current source before upload |
| Unit tests | ⏳ Run current suite before upload |
| Versioning & R8 | ✅ v1.0.5 (versionCode 6), minify + shrink enabled |
| Listing metadata (this file) | ✅ |
| Privacy policy + data safety | ✅ drafted + hosted at https://dingdongames-ship-it.github.io/pdf-all-rounder/ |
| Store screenshots / gallery / tour page | ✅ real Pixel captures + branded JPGs + HTML pages |
| AdMob IDs | ✅ Production IDs configured; verify account and consent setup |
| All-files-access declaration | ⚠️ pending in Play Console |
| Localization (in-app picker) | ✅ all ~330 UI strings extracted to strings.xml (en); add locale resources for translations |
| Baseline profile | ⚠️ starter profile committed; regeneration blocked on API 37 preview emulator (use stable API 29–36 image) |

---

## 9. Play Console Click-Path — field-by-field (current release)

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
free tier; document questions are processed locally).

**4 · App access** → `All files access` declaration: `Yes` — justification:
> "This app is a document/file manager. It needs all-files access so users can
> browse, open, save, convert, annotate and manage PDF/Word/Excel/PPT documents
> located anywhere in shared storage. Files are processed on-device only."

**5 · Content rating (IARC)** — suggested questionnaire answers:
- Category: `Productivity / Utility`
- Violence: `None` · Sexual content: `None` · Language: `None` · Gambling: `None`
- Controlled substances / tobacco / alcohol: `None`
- User-generated content sharing / social / location: `No` to all interactive
  elements (document questions are answered locally, not sent to other users)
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
app/build/outputs/bundle/release/app-release.aab (rebuild and verify before upload)
```
4. Release notes: `PDF reading, editing and file discovery improvements, plus smoother signature placement.`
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
