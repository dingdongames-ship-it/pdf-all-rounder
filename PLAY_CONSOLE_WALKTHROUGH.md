# ✅ Play Console Submission Walkthrough — PDF All Rounder v1.0.5

> Step-by-step checklist for uploading **PDF All Rounder** to Google Play.
> Tick boxes as you complete each step. All copy text lives in `PLAY_STORE_LISTING.md`;
> all graphics live in `store-assets/`.

> 📋 For the **Internal → Closed testing track** (exact tester steps, opt-in flow,
> paste-ready All Files Access justification), see **`PLAY_TESTING_CHECKLIST.md`**.

**Artifacts:**
- Build a fresh release AAB from current source. The existing AAB (dated Oct 23, 2026) predates pending reader/editor changes; rebuild and verify before upload.
- Icon: `store-assets/app-icon-512.png` (512×512)
- Feature graphic: `store-assets/feature-graphic-1024x500.png` (1024×500)
- Screenshots: `store-assets/screenshots/screenshot-1..5.jpg` (1080×1920)
- Privacy policy: `docs/index.html` (hosted at your HTTPS URL)
- Permissions in merged manifest: MANAGE_EXTERNAL_STORAGE, READ/WRITE_EXTERNAL_STORAGE, CAMERA, INTERNET, USE_BIOMETRIC/USE_FINGERPRINT (+ ad/foreground-service from libraries)

---

## Step 3a - No external AI API key required

The current document assistant processes PDF text locally and does not call Gemini or another cloud AI API. No AI API key or provider fingerprint setup is required.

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
- [ ] Encryption in transit: **Yes** (HTTPS)
- [ ] Data deletion: on-device deletion; no server-side document chat storage.
- [ ] Children: not directed at children

> ⚠️ Revisit after monetization: AdMob + Google UMP consent SDK may change these answers.

## ☐ Step 6 — All Files Access declaration (required for MANAGE_EXTERNAL_STORAGE)

**Policy → App content → All files access**

- [ ] Choose the **file management / document management** use case that matches the app; do not claim file transfer.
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
