# Quickstart: Page Preload & Haptics

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-08-07

Runnable validation guide. Proves the feature works end-to-end against the measurable outcomes in the spec (SC-001…SC-007). Implementation details live in `tasks.md`; data/contract details in [data-model.md](data-model.md), [contracts/preload.md](contracts/preload.md), [contracts/haptics.md](contracts/haptics.md).

## Prerequisites

- JDK 21, Android SDK (see `local.properties`), Gradle wrapper (`./gradlew`)
- No new dependencies to install (feature uses existing Compose + coroutines + PDFium renderer)
- For manual tests: a device/emulator with a haptic motor (most modern phones) and Android 7.0+ (minSdk 24)

## Build & unit verification

```bash
./gradlew :app:assembleDebug          # must compile with zero errors (constitution V)
./gradlew :app:testDebugUnitTest      # must pass with zero failures (constitution V)
./gradlew :app:bundleRelease          # release readiness (constitution V)
```

New unit tests (must pass):
- `LruPageBitmapCacheTest` — cap-5 eviction + recycle-on-evict, duplicate-put loser recycling, displayed-frame guard, concurrent access safety
- `HapticConfirmationTest` — success → exactly one `TextHandleMove`; failure → zero; once-per-committed-action
- Generation-token test — a stale preload generation aborts before its next render

## Manual validation matrix

| # | Scenario | Steps | Expected (spec SC) |
|---|---|---|---|
| 1 | Instant page turns | Open a 50-page PDF in the reader; turn forward and backward 50 times | 100% of turns show the target page with no blank/loading frame (**SC-001**) |
| 2 | Same in the editor | Open the same file in the editor; flip pages forward/backward | No blank frames; no jank (**SC-001, SC-007**) |
| 3 | Fast navigation abandons stale work | In a 500+ page doc, rapidly jump page 1 → 450 → 3 → 480 | App stays interactive; target page appears promptly; no churn after the last jump (**SC-002, FR-003**) |
| 4 | Bounded memory on long docs | Read a 500-page document end to end; watch memory (Android Studio Profiler / `dumpsys meminfo`) | 0 terminations/crashes from memory pressure; RSS stays bounded (**SC-003**) |
| 5 | Signature save confirmation | Tools → Signature → draw → Save | One light tick on successful save; zero ticks if save fails (e.g. empty) (**SC-004, FR-011**) |
| 6 | Page move confirmation | Page Manager → select page → Move Up/Down | One light tick per successful move (**SC-004, FR-008**) |
| 7 | Merge/split confirmation | MergeSplit → merge 2 PDFs; split a PDF | One light tick each on completion (not at press); no tick if the operation fails (**SC-004, FR-009/010/011**) |
| 8 | Failure never buzzes | Cause a merge/split failure; save a signature with no strokes | Zero success-style haptics; failure shown in snackbar/UI (**SC-004, FR-011**) |
| 9 | System settings respected | Device Settings → Sound → toggle off "Touch/vibration"; repeat 5–8 | Zero vibrations; all actions still complete normally (**SC-005, FR-012**) |
| 10 | No-hardware safety | Run on an emulator without haptics (or with them disabled) | No crash, no feedback, actions complete (**FR-014**) |
| 11 | Distinct feel | Perform any confirmation (5) and a press on another button | Confirmation is a light short tick, clearly different from the heavier press buzz (**SC-006, FR-013**) |
| 12 | Responsiveness regression check | Scroll, pinch-zoom, and page-turn the same doc pre/post change | No new jank vs. the pre-feature build (**SC-007**) |

## Interpreting results

- Unit suite green + rows 1–4 green → preload correctness (FR-001…FR-006) proven.
- Rows 5–11 green → haptics correctness (FR-007…FR-014) proven.
- Row 12 green → no interaction-responsiveness regression (SC-007).
- A 5-user usability pass with no "annoying/excessive feedback" comments closes SC-006.
