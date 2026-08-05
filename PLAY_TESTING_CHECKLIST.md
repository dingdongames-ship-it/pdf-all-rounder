# 🧪 PDF All Rounder — Play Testing Track Checklist (Internal → Closed)

> Developer account: `dingdonggames@gmail.com` · App: **PDF All Rounder: Edit & Read** ·
> versionCode `1` / versionName `1.0.0` · Signed AAB:
> `app/build/outputs/bundle/release/app-release.aab` (94.6 MB)
>
> **Rule that applies to you:** personal developer accounts created **after Nov 13, 2023**
> must run a Closed Testing track with **≥ 12 opted-in testers continuously active for 14
> consecutive days** before Production access is granted. (Since Dec 11, 2024 the minimum is
> **12** testers, not 20.) The 14-day rule was **not** removed by the Aug 31, 2025 changes —
> that date only enforced target-API compliance. Your app targets API 36, already ahead of
> the Aug 31, 2026 deadline. ✅

---

## Part A — Internal Testing (do this first, ~30 minutes)

Purpose: verify the signed AAB installs and runs on real devices **before** any tester sees it.

1. Open [play.google.com/console](https://play.google.com/console) → **All apps** → **Create app**
   - Name: `PDF All Rounder: Edit & Read`
   - Default language: **English (United States)**
   - App or game: **App** · Free or paid: **Free**
   - Tick the 3 declarations (content guidelines, export laws, data safety) → **Create app**
2. Left menu → **Release → Testing → Internal testing** → **Create new release**
3. Under "App bundles", drag in `app/build/outputs/bundle/release/app-release.aab`
4. Release notes (v1.0.0): `Initial release — PDF reader, editor, scanner, converter, security & AI chat.`
5. Click **Review release** → then **Start rollout to Internal testing** (this is instant, no review)
6. **Testers tab** → create the **"Developer"** tester list → add **your own email** (`dingdonggames@gmail.com`)
7. Open the **opt-in link** on your phone (must be signed into the same Google account), accept,
   and install. **Verify:** launch, open a PDF, draw an annotation, save, force-stop, relaunch.

> ✅ If it installs and runs here, the bundle is good. If not, fix before inviting anyone.

---

## Part B — Closed Testing (the 14-day gate)

### Step 1 — Create the release
1. **Release → Testing → Closed testing** → **Create new track** → choose **Closed testing** track
2. **Create new release** → upload the **same** AAB (`app-release.aab`) → same release notes
3. On first release here, **opt into Play App Signing** (required). Your local keystore
   (`app/release-keystore.jks`) becomes the **Upload Key** — Google manages the App Signing Key.
   ⚠️ Back up the `.jks` + passwords; losing them permanently blocks future updates.

### Step 2 — Recruit ≥ 12 testers (the hard part)
1. **Testers tab** → **Create new tester list** → name it e.g. `Closed Testers v1`
2. Add **12+ distinct email addresses** (real people — friends, colleagues, communities like
   Reddit r/androidapps, Discord servers, XDA). **Avoid alt-accounts and bots** — Google
   detects them and can suspend the account.
3. Copy the **opt-in link** from the tester list → send it to each tester.
4. **Each tester must:** open the link → sign in with **their own Google account** → accept →
   **install from Play Store** → open the app.

### Step 3 — Hold the 14-day window ⚠️ rules that break the streak
- Testers must stay **≥ 12 for 14 consecutive days**. If someone uninstalls or opts out and
  the count drops below 12, **the clock resets** — re-invite replacements and start over.
- Google checks **real engagement**, not just installs. Push **2–3 small updates** during the
  window (bug fixes, polish) so telemetry shows active iteration — v1.0-sit-and-wait often
  gets rejected with "more testing required".

### Step 4 — Apply for production access
1. When the 14 days complete, **"Apply for Production"** appears in the dashboard.
2. Fill the **3-part questionnaire** honestly and specifically:
   - **About your test:** how testers were recruited, how they engaged (normal usage of reader/
     editor/scanner), feedback summary.
   - **About the app:** target audience (students, office workers, small-business users),
     core value (on-device, privacy-first PDF toolkit), first-year install estimate.
   - **Production readiness:** changes made from feedback + why you consider it stable.
3. Review typically takes **≤ 7 days**. Vague answers or unaddressed bugs → rejection; fix and
   re-apply.

---

## Part C — Store listing & policy forms (fill during the 14 days)

| Form | Where | What to paste |
|---|---|---|
| Store listing | **Grow → Store presence** | Copy from `PLAY_STORE_LISTING.md` §1 |
| App icon / feature graphic / screenshots | Store listing | `store-assets/app-icon-512.png`, `feature-graphic-1024x500.png`, `screenshots/*.jpg` |
| Contact email | Store listing | `dingdonggames@gmail.com` |
| Privacy policy URL | App content → Privacy policy | Your hosted `docs/index.html` HTTPS URL |
| Data Safety | App content → Data safety | Answers from `PLAY_STORE_LISTING.md` §3 |
| IARC content rating | App content → Content rating | Expect **Everyone** (no violence/mature content) |
| Target audience | App content → Target audience | 13+; disable ad personalization for children; complete US Privacy + GDPR consent via AdMob |
| **All files access** | App content → All files access | Paste the justification below |

### 📋 Paste-ready: All Files Access justification (MANAGE_EXTERNAL_STORAGE)

> **Why does your app need all files access?**
>
> PDF All Rounder is a local PDF document viewer, editor and converter. Users open,
> annotate, merge, split, encrypt and convert PDF and office documents that live anywhere
> on the device — Downloads, Documents, USB/OTG storage and SD cards. Android's scoped
> storage cannot reach these locations for a general-purpose document manager, so
> **All Files Access** is required to let users browse, open, edit and save their own
> documents in any folder they choose, including moving files to and from the built-in
> Trash bin for accidental-deletion recovery.
>
> All processing is **100% on-device**; files are never uploaded. The app does not
> collect, transmit or share document contents, and the permission is used strictly for
> the core file-management functions users explicitly request.
>
> **Use case classification:** Document/file manager

---

## Part D — After production access ✅

1. **Release → Production → Create new release** → same AAB → rollout.
2. Recommended: **Staged rollout** 10% → 25% → 50% → 100% to watch Android Vitals
   (ANR < 0.47%, crash < 1.09%) before full exposure.
3. Register the **App Signing Key SHA-1** (Play Console → App integrity → Play app signing)
   as an API-key restriction in Google AI Studio for the optional Gemini chat feature.

---

## Checklist (tick as you go)

- [ ] App created in Play Console
- [ ] Internal testing release uploaded + verified on own phone
- [ ] Play App Signing opted in (first closed-test release)
- [ ] 12+ testers invited via opt-in link
- [ ] 14 consecutive days held with ≥ 12 active testers
- [ ] 2–3 updates pushed during the window
- [ ] Store listing + Data Safety + IARC + All files access filled
- [ ] Privacy policy URL live and pasted
- [ ] "Apply for Production" submitted and approved
- [ ] Production rollout started (staged)
