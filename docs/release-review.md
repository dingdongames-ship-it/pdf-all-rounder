# Release Review Crew — PDF All Rounder v1.0.0

> A role-based finalization review (crewAI-style): five specialist reviewers, each
> with a defined goal, consolidated into one verdict. Run Aug 8, 2026 after the
> localization pass, settings wiring, and release-AAB rebuild.
> Companion docs: `PLAY_STORE_LISTING.md` (submission) · `docs/architecture/*` (ADRs/NFRs).

## Crew verdict

**🟡 CONDITIONAL GO — code is shippable. Two conditions + two product decisions
are yours before the Play Console upload is a clean green.**

---

## 👷 1. Senior Android Engineer

**Goal:** architecture, build pipeline, code quality, maintainability.

| Check | Status | Evidence |
|---|---|---|
| Build (debug) | ✅ | `assembleDebug` green |
| Release build (R8) | ✅ | `bundleRelease` green, 94.7 MB, minify+shrink, `isDebuggable=false` |
| AGP 9 R-class | ✅ | explicit `import com.pdfallrounder.app.R` in all 21 screens (AGP 9 no longer auto-resolves) |
| Localization | ✅ | ~330 UI strings in `strings.xml`; language picker now functional |
| Navigation | ✅ | Settings rows wired to Trash/Language/Privacy/Share/Rate (`4eeded7`) |
| MVVM + Compose + Flow | ✅ | 10 ViewModels, StateFlow, Compose, edge-to-edge |
| No TODO/FIXME | ✅ | none in `app/src/main` |

**Notes:** single-module app (fine at this size). Detekt/Ktlint deferred to post-launch
with a baseline. No over-engineering introduced at the gate (YAGNI respected).

**Verdict: PASS.**

---

## 🔐 2. Security Reviewer

**Goal:** secrets, permissions, network security, data protection.

| Check | Status | Evidence |
|---|---|---|
| Secrets in repo | ✅ | `keystore.properties`, `*.jks`, `local.properties` gitignored; none tracked |
| Cleartext traffic | ✅ | `network_security_config.xml` — cleartext disabled app-wide |
| Encryption at rest (PDFs) | ✅ | AES-256 via iText; biometric gate on locked files |
| Permissions | ✅ | `MANAGE_EXTERNAL_STORAGE` declared + justified (file manager); JIT runtime permission requests; no background location/camera abuse |
| Backup policy | ✅ | `android:allowBackup="false"` |
| Signing | ✅ | release signed with `app/release-keystore.jks` (upload key) |
| Dependency hygiene | ✅ | no tracked credentials; Gemini key optional via `local.properties` (gitignored) |

**Notes:** certificate pinning N/A (no first-party APIs; AdMob/ML Kit over HTTPS).
Play Integrity + root detection deferred — app is offline-first with no server to
protect. Crashlytics needs the user's Firebase project (integration documented).

**Verdict: PASS.**

---

## 🧪 3. QA Lead

**Goal:** test coverage, regression risk, release confidence.

| Check | Status | Evidence |
|---|---|---|
| Unit tests | ✅ | **146 tests, 0 failures** (ViewModels, cache/haptics, summarizer, merge/split, Lru cache, HapticConfirmation) |
| UI smoke test | ✅ | Robolectric Compose test drives library + file menu (`Open/Share/Rename/Details/Move to Trash`) |
| Room migration test | ✅ | first instrumented test validates v5 schema |
| Lint | ✅ | `lintDebug` clean |
| Regression after localization | ✅ | full matrix re-run green after string extraction + R-import fix |

**Notes:** E2E instrumented suite deferred (Espresso idle-wait broken on API 33+ preview
emulators — Robolectric chosen deliberately). Baseline profile regeneration blocked on
API 37 preview image; starter profile committed.

**Verdict: PASS.**

---

## 📦 4. Release Manager

**Goal:** AAB, versioning, store assets, submission readiness.

| Check | Status | Evidence |
|---|---|---|
| AAB | ✅ | `app/build/outputs/bundle/release/app-release.aab` (94.7 MB, rebuilt after all changes) |
| Versioning | ✅ | versionCode 1 / versionName 1.0.0 |
| Store assets | ✅ | 512 icon, 1024×500 feature graphic, 5× real 1344×2992 screenshots + branded JPGs, gallery + tour pages |
| Privacy policy | ✅ | live at `https://dingdongames-ship-it.github.io/pdf-all-rounder/` |
| Data safety | ✅ | answers drafted (`PLAY_STORE_LISTING.md` §3) |
| Upload walkthrough | ✅ | field-by-field in `PLAY_STORE_LISTING.md` §9 |
| **AdMob IDs** | 🟡 | **Manifest now uses Google's official test APPLICATION_ID** (`ca-app-pub-3940256099942544~3347511713`). `AdIds.kt` has production BANNER_AD_UNIT (`ca-app-pub-8970544529928890/8911252079`). Before release: swap manifest APPLICATION_ID to real production ID from AdMob console. |

**Verdict: CONDITIONAL — GO once manifest APPLICATION_ID is swapped to production and the AAB is uploaded.**

---

## ⚖️ 5. Product / Compliance Officer

**Goal:** store description matches shipped functionality; review-risk mitigation.

| Check | Status | Evidence |
|---|---|---|
| Description ↔ functionality | ⚠️ | Store description promises Word/PPT extraction, Word export, compress, etc. — but **12 Tools tiles are inert** (ID card, Word to PDF, PDF to Word, PPT to PDF, PDF to Image/Long Image, Image to Text, Edit Text, Annotate, Compress, Add Watermark, Import/Create PDF). Engines partly exist (`OfficeTextExtractor`, `WordExportUtil`) but are not wired to the grid |
| Terms of Use | ⚠️ | not hosted (privacy only); Settings row inert |
| Settings residuals | ⚠️ | Telegram/FAQ/Feedback/Request features/Theme picker/Scan settings/Default reader rows inert (no real URLs/UI) |
| Target audience / IARC | ✅ | 13+, not for children, Everyone rating path documented |

**Verdict: RISK — the dead-tools-vs-description mismatch is the #1 review-rejection
vector. Decide before uploading (see below).**

---

## Final decision table (yours, "human in the loop")

| # | Decision | Recommendation | Blocks? |
|---|---|---|---|
| 1 | **Tools grid**: hide the 12 unbuilt tiles for v1.0.0, or ship as-is | **Hide** for launch; wire engines as v1.0.1 | Review risk only, not technical |
| 2 | **Terms of Use**: host a page or remove the row | Host a page on the same GitHub Pages site | Review risk only |
| 3 | **AdMob test IDs** → real IDs | Swap before release | 🔴 Yes — ads won't work in prod |
| 4 | Play Console upload + closed testing | Follow `PLAY_STORE_LISTING.md` §9 | 🔴 Yes — 12 testers × 14 days |

**Status: code-side final. All verification green. Awaiting decisions #1–#2 and your
console session for #3–#4.**
