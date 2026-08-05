# ✅ Play Console Submission Walkthrough — PDF All Rounder v1.0.0

> Step-by-step checklist for uploading **PDF All Rounder** to Google Play.
> Tick boxes as you complete each step. All copy text lives in `PLAY_STORE_LISTING.md`;
> all graphics live in `store-assets/`.

> 📋 For the **Internal → Closed testing track** (exact tester steps, opt-in flow,
> paste-ready All Files Access justification), see **`PLAY_TESTING_CHECKLIST.md`**.

**Artifacts (all verified):**
- AAB: `app/build/outputs/bundle/release/app-release.aab` (94.6 MB, signed)
- Icon: `store-assets/app-icon-512.png` (512×512)
- Feature graphic: `store-assets/feature-graphic-1024x500.png` (1024×500)
- Screenshots: `store-assets/screenshots/screenshot-1..5.jpg` (1080×1920)
- Privacy policy: `docs/index.html` (hosted at your HTTPS URL)
- Permissions in merged manifest: MANAGE_EXTERNAL_STORAGE, READ/WRITE_EXTERNAL_STORAGE, CAMERA, INTERNET, USE_BIOMETRIC/USE_FINGERPRINT (+ ad/foreground-service from libraries)

---

## ☐ Step 0 — Pre-flight (before touching Play Console)

- [ ] Pay the one-time **$25 developer registration** at [play.google.com/console](https://play.google.com/console)
- [ ] **Host the privacy policy**: publish `docs/index.html` at a public HTTPS URL
      (GitHub Pages / Google Drive public link / personal domain) — required before submit
- [ ] Replace the **placeholder contact** in `docs/index.html` (your real email + policy URL)
- [ ] Replace **AdMob test IDs** with your real ones (optional for first upload; required before
      real-user rollout of ads): `AdIds.kt` + manifest `com.google.android.gms.ads.APPLICATION_ID`
- [ ] Open two tabs: Play Console + `PLAY_STORE_LISTING.md`

## ☐ Step 1 — Create the app

- [ ] Play Console → **All apps** → **Create app**
- [ ] App name: `PDF All Rounder: Edit & Read` (25/30 chars ✅)
- [ ] Default language: **English (United States)**
- [ ] Type: **App** · **Free**
- [ ] Tick the 3 declaration checkboxes
- [ ] **Create app**

## ☐ Step 2 — Store listing

Left menu → **Grow → Store presence → Store listing**

- [ ] **Title:** `PDF All Rounder: Edit & Read`
- [ ] **Short description:** `Read, edit, scan, merge & convert PDFs — fast, on-device and privacy-first.` (76/80 ✅)
- [ ] **Full description:** paste from `PLAY_STORE_LISTING.md` §1
- [ ] **App icon:** `store-assets/app-icon-512.png`
- [ ] **Feature graphic:** `store-assets/feature-graphic-1024x500.png`
- [ ] **Phone screenshots:** all 5 from `store-assets/screenshots/`
- [ ] **Category:** Productivity → Tools
- [ ] **Tags:** PDF, Document, Scanner, OCR
- [ ] **Contact email:** `dingdonggames@gmail.com`
- [ ] **Privacy policy URL:** your hosted `docs/index.html` URL
- [ ] **Website:** optional (GitHub Pages URL)

## ☐ Step 3 — Create first release + **opt into Play App Signing**

> ⚠️ On your FIRST release, Play Console asks you to opt into **Play App Signing**.
> This is mandatory for new apps. Google then manages your **App Signing Key**
> (the key that actually signs what users install); your local keystore becomes
> the **Upload Key** (used only to verify you when you upload). Keep BOTH safe.

- [ ] **Release → Testing → Closed testing → Create new release** (see Step 3b)
- [ ] When prompted, **opt into Play App Signing** (accept the key-upload wizard —
      it will ask for the upload key certificate; you can either export it from
      the keystore or let Play derive it from the AAB)
- [ ] Drag in `app-release.aab`
- [ ] Release notes: `Initial release — PDF reader, editor, scanner, converter, security & AI chat.`
- [ ] **Do NOT roll out to Production yet** — see Step 3b (Closed Testing first)

## ☐ Step 3a — Register fingerprints with API providers (Gemini)

> This app's only third-party API is the **Google Gemini AI chat** (optional
> feature, off by default). No Firebase, no Maps. If you plan to ship the AI
> chat with a live key, restrict that key to this app in Google AI Studio
> (aistudio.google.com → API key → restrictions) using the **App Signing Key**
> SHA-1 once available.

- [ ] In Play Console: **Test and release → App integrity → Play app signing**,
      copy the **App Signing Key certificate SHA-1** (this is Google's final
      signing key — what live devices see)
- [ ] In Google AI Studio, restrict your Gemini API key by app package
      (`com.pdfallrounder.app`) + the App Signing Key SHA-1
- [ ] **Your local upload key fingerprints** (for reference / dev builds —
      they will NOT match the production App Signing Key):
      - SHA-1:   `0F:DB:FB:3B:2B:4D:AC:A2:4C:8E:53:77:AF:A5:12:09:E9:62:15:43`
      - SHA-256: `72:4C:B6:EF:78:EA:C9:D1:2A:12:54:5B:17:7E:FE:0C:41:78:07:1A:73:C7:28:C2:59:CB:D9:F4:82:A2:77:DC`

## ☐ Step 3b — 14-day Closed Testing (MANDATORY for personal accounts created after Nov 13, 2023)

> Complete Step 3a's Play App Signing opt-in here — it happens at this first
> release.

> ⚠️ Personal (individual) developer accounts can no longer publish directly to
> Production. You must first run a **Closed Testing** release with **at least 12
> opted-in testers** who keep the app installed for **14 consecutive days**, then
> apply for Production access.

- [ ] **Testing → Closed testing → Create new release**
- [ ] Upload the same `app-release.aab` (or an earlier build)
- [ ] **Testers → Create email list** → add **12+ tester emails** (friends/colleagues; they must accept the invite email and install via the Play link)
- [ ] Roll out the closed test, then ask every tester to **open the app at least once per day** and keep it installed for **14 consecutive days**
- [ ] Collect feedback: screenshots of crashes, feature requests, device list
- [ ] After day 14 with 12+ active testers: Play Console shows the **“Apply for production access”** prompt → summarize tester feedback and submit
- [ ] Await Google review of the production-access application (usually 1–7 days)

## ☐ Step 3c — Promote to Production (after production access is granted)

- [ ] **Release → Production → Create new release** (promote the tested AAB or upload the final one)
- [ ] **Review release** → **Start rollout to Production (100%)**
- [ ] App enters final Google review before going live

## ☐ Step 4 — Content rating (IARC)

- [ ] **Policy → App content → Content ratings**
- [ ] Violence / Sexuality / Profanity / Substances / Gambling: **None**
- [ ] Submit questionnaire (expect result: **Everyone**)

## ☐ Step 5 — Data safety form

**Policy → App content → Data safety**

- [ ] Declare **No data collected/shared** for: location, personal info, financial, health, messages, photos/videos (camera + OCR are on-device)
- [ ] **Files & docs:** Not collected (processed locally)
- [ ] **Device IDs / ad interactions:** collected by **AdMob** in free tier → declare when ads go live
- [ ] **User-generated text (AI chat):** collected/processed server-side **only** when optional Gemini chat is used
- [ ] Encryption in transit: **Yes** (HTTPS)
- [ ] Data deletion: on-device deletion; chat not stored by us
- [ ] Children: not directed at children

> ⚠️ Revisit after monetization: AdMob + Google UMP consent SDK may change these answers.

## ☐ Step 6 — All Files Access declaration (required for MANAGE_EXTERNAL_STORAGE)

**Policy → App content → All files access**

- [ ] Categories: tick **File managers** + **File transfer**
- [ ] Purpose: file management is the app's primary function
- [ ] Use case statement — use the ~120-word justification:

> "PDF All Rounder is a document manager. Its core function is reading, editing, annotating,
> merging, splitting, converting, and securely storing PDF files anywhere on the user's storage,
> including files the app did not create. Full storage access (MANAGE_EXTERNAL_STORAGE) is
> required because the app must open PDFs from any location (Downloads, Documents, SD card,
> email attachments), edit and re-save them in place, and allow users to locate documents in
> nested folders without re-importing them into a private app sandbox. Restricting access to a
> scoped sandbox would break opening and editing existing PDFs and would prevent the trash-bin
> restore and document conversion features from working. The app only ever modifies PDF files
> the user explicitly opens or creates; it never modifies other file types, and all processing
> is local on the device."

- [ ] Record 30-second phone video: opening + editing a PDF in the app

## ☐ Step 7 — Final checks & submit

- [ ] **Advertising ID** declaration (Policy → App content): "No" for now, "Yes" after AdMob live
- [ ] Release dashboard shows **no blockers**
- [ ] **Send for review** (first review: hours to ~7 days)

---

## Quick reference — file locations

| Item | Path |
|---|---|
| Release AAB | `app/build/outputs/bundle/release/app-release.aab` |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |
| Privacy policy (HTML) | `docs/index.html` |
| Listing copy | `PLAY_STORE_LISTING.md` |
| Icon / feature graphic | `store-assets/app-icon-512.png` · `store-assets/feature-graphic-1024x500.png` |
| Screenshots | `store-assets/screenshots/screenshot-{1..5}-*.jpg` |
| Keystore (BACK UP!) | `app/release-keystore.jks` + `app/keystore.properties` |
