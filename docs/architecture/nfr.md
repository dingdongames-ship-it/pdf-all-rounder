# Non-Functional Requirements (NFRs)

Platform facts: `compileSdk 36`, `targetSdk 36`, `minSdk 24`, Kotlin 2.3.10,
AGP 9.3.1, Gradle 9.6.1, `versionCode 1` / `versionName 1.0.0`.

## Performance

| NFR | Budget | Source / status |
|---|---|---|
| Cold start (median) | ≤ 2.5 s; ≥ 20% improvement vs no-profile | `specs/004-baseline-profiles` (SC-001) |
| Page turns (reader) | 100% of 50 consecutive turns show no blank frame | `specs/003` SC-001 |
| Long documents | 0 memory-pressure terminations on a 500-page PDF | `specs/003` SC-003 |
| Rendering | pages render off the main thread (`Dispatchers.IO`) | ADR-0004 |
| Memory | page-bitmap cache capped at 5 pages, recycle-on-evict | ADR-0004 |
| Baseline profile | shipped `baseline-prof.txt` is a 16-line starter; regenerate per release | `specs/004` FR-002 |

## Security

- Sensitive files: AES-256-GCM at rest (`EncryptedFile`) — ADR-0005.
- Biometric gate + security-question fallback for locked files.
- 16 KB page-size alignment for all `.so` files (Android 15+ requirement).
- R8 minification + resource shrinking enabled on release builds; AGP emits
  `build/outputs/mapping/release/mapping.txt` for crash de-obfuscation (upload
  with each release AAB).
- Cleartext network traffic disabled app-wide (`network_security_config.xml`);
  the only network egress is AdMob/ML Kit downloads, both HTTPS.
- Debug-only hardening: StrictMode (thread + VM policy, `penaltyLog`) and
  LeakCanary catch main-thread I/O and context leaks before release.

## Accessibility & localization

- Compose UI with Material3; interactive icons carry `contentDescription`
  (library cards, file menu).
- **Status (Aug 8, 2026)**: all ~330 user-facing UI strings are extracted into
  `res/values/strings.xml` (English default locale) — the in-app language picker
  can now localize. What remains is adding per-locale `values-<lang>/strings.xml`
  resources (via Google Play's translation service or manual PRs). Log tags,
  native language names, date formats, and ViewModel result strings (matched
  via `startsWith`) stay hardcoded by design.
  (dedicated follow-up).

## Privacy & compliance

- Offline-first; documents never leave the device. No account system.
- Ads via AdMob (`play-services-ads`); `INTERNET` permission used for ads only.
- `MANAGE_EXTERNAL_STORAGE` declared for full-library indexing — requires
  Play Console "All files access" declaration and justification.
- Privacy policy: `docs/index.html`, hosted on GitHub Pages.
- Target API 36; data-safety form in progress in Play Console.

## Availability & reliability

- Single local database (`pdf_all_rounder.db`) with destructive-migration
  fallback pre-release; explicit migrations required from first production
  release (ADR-0002).
- Trash retention: 30 days with purge-on-expiry (ADR-0006).

## Scalability (N/A notes)

- Single-device, offline architecture: "scalability" is device-local
  (document count, page count). Budgets above cover the realistic ceiling
  (500-page documents, thousands of indexed files).
- No server components; nothing to horizontally scale.
