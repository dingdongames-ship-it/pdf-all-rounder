# Monitoring & Logging Plan

## Logging conventions

- Use `android.util.Log` with a stable per-class tag (`TrashBinVM`,
  `PDFReaderViewModel`, …). Prefer `Log.w`/`Log.e` for recoverable and fatal
  errors (existing precedent: `TrashBinViewModel` logs restore failures).
- Do not log document contents or paths that could be sensitive.
- Debug builds: verbose logging allowed. Release builds: R8 strips debug
  logging; keep warning/error paths.
- Debug builds also run StrictMode (thread + VM policies, `penaltyLog`) and
  LeakCanary — watch logcat for `StrictMode` violations and the LeakCanary
  notification during QA; fix before release.
- Release `mapping.txt` (AGP output at
  `app/build/outputs/mapping/release/mapping.txt`) must be uploaded with each
  release for stack-trace de-obfuscation.

## Post-launch monitoring (first release)

- **Crash reporting**: integrate Firebase Crashlytics before the production
  rollout (integration point: `PDFAllRounderApp` application class). Tag
  crashes with a version dimension (`versionCode`).
- **Play Console Android Vitals** thresholds (Google guidance):
  - ANR rate < 0.47% of daily sessions
  - Crash rate < 1.09% of daily sessions
- Review Vitals weekly after launch; address the top ANR/crash stack traces
  before feature work.

## Incident response

- **Severity 1** (data loss or crash on launch): hotfix release within 24 h;
  consider staged rollout hold (rollout paused at current %).
- **Severity 2** (feature broken for a subset): fix in the next weekly
  release; monitor Vitals delta.
- **Rollback**: release AABs are built by CI (`.github/workflows/build.yml`);
  keep the last good AAB artifact to re-upload if a rollout must be reverted.

## Known follow-ups

- Baseline-profile regeneration evidence (before/after cold-start numbers)
  to be committed with the profile — `specs/004-baseline-profiles`. Attempted
  on the API 37 preview emulator (Aug 2026): the benchmark harness's
  `GrantPermissionRule` fails there because `pm grant` for the app's
  `MANAGE_EXTERNAL_STORAGE` is rejected on the preview OS. Regenerate on a
  stable API 29–36 emulator (`:benchmark:connectedDebugAndroidTest`) or wire
  the `com.android.baselineprofile` Gradle plugin to get the
  `generateBaselineProfile` task. The committed starter profile remains safe
  for release builds in the meantime.
- UI smoke coverage of the library + file menu now runs in the JVM unit-test
  phase (`ReaderScreenSmokeTest`, Robolectric + Compose `createComposeRule`)
  — chosen over an instrumented test because Espresso's idle-wait breaks on
  API 33+ / preview emulators (`InputManager.getInstance` removed). The
  on-device smoke procedure is documented in
  `specs/003-page-preload-haptics/quickstart.md`.
