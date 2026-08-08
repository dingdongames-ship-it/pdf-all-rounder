# Implementation Plan: Page Preload & Haptics

**Branch**: `003-page-preload-haptics` | **Date**: 2026-08-07 | **Spec**: [spec.md](specs/003-page-preload-haptics/spec.md)

**Input**: Feature specification from `/specs/003-page-preload-haptics/spec.md`

**Note**: This is a **brownfield** plan. The feature is already partially implemented (see the spec's Assumptions: "a hardening pass over behavior that already exists"). Both view models already preload pages two positions out, and haptics already fire on several buttons. This plan documents the existing design, enumerates the exact gaps, and specifies the design decisions that close them under the ratified constitution v1.0.0.

## Summary

Primary requirement (spec): (1) page turns are always instant — pages up to two positions ahead and behind are prepared so navigation never shows a blank frame, while memory stays bounded on 500+ page documents and fast jumps abandon stale preparation; (2) completed actions (signature save, page move, merge, split) emit a subtle, distinct, completion-time tactile confirmation that never fires on failure and never annoys.

**Current state (implemented):**
- `PDFReaderViewModel.kt` — `preloadNeighboringPages()` (line ~372) renders **±2** at zoom scale on `Dispatchers.IO`; **also** `preloadAdjacentPages()` (line ~1400) renders **±1**, called from `renderCurrentPage()` — two competing preloaders per navigation. Page cache is a synchronized LRU (`pageBitmapCache`, cap **5**, `removeEldestEntry` recycles, `cachePageBitmap` recycles the losing duplicate and guards the displayed frame).
- `PDFEditorViewModel.kt` — `preloadNeighboringPages()` (line ~387) renders **±2** on `Dispatchers.IO` but at **full page size** (not zoom-scaled); `pageBitmapCache` is a plain LRU (cap 5) with **no recycle-on-evict and no synchronization**.
- Haptics — `LocalHapticFeedback.current` + `HapticFeedbackType.LongPress` at 4 press-time call sites: `SignatureScreen.kt` (Clear line 57, Save line 135), `PageManagerScreen.kt` (Move Up line 164, Move Down line 176), `MergeSplitScreen.kt` (Merge line 249, Split line 387). Signature Save fires haptics even when `saveSignatureToCache` returns null.

**Gap analysis (spec → code):**

| Spec item | Status | Gap work |
|---|---|---|
| FR-001 ±2 preparation both directions | ⚠️ | Reader runs ±2 **and** legacy ±1 (competing prep); editor ±2 exists but full-size renders. Consolidate to one ±2 preloader; zoom-scale the editor. |
| FR-002 prepared set stays current | ⚠️ | LRU caps bound the set; editor cache must recycle on evict. |
| FR-003 abandon stale prep, prioritize target | ❌ | No cancellation/generation token — stale ±2 jobs from old positions keep rendering. |
| FR-004 never block the current view | ⚠️ | Preload already on IO; verify all native render calls in the render path are off the main thread. |
| FR-005 bounded memory on long docs | ⚠️ | Reader OK (LRU-5 + recycle). Editor leaks bitmaps (no recycle) and over-allocates (full-size renders). |
| FR-006 no competing/duplicate prep | ❌ | Reader runs ±1 and ±2 simultaneously; editor cache access is unsynchronized (race between render + preload). |
| FR-007/008/009/010 completion haptics | ❌ | Haptics fire on **press** (`LongPress`), not on completion. |
| FR-011 no success haptic on failure | ❌ | Signature Save haptics even when save returns null. |
| FR-012 respect system settings; once per action | ⚠️ | Compose `LocalHapticFeedback` honors settings (good); need at-most-once-per-committed-action guards. |
| FR-013 distinct subtle feel | ❌ | All four use `LongPress` (heavy); confirmations must be light and distinct from press feedback. |
| FR-014 no crash without haptics hardware | ✅ | `LocalHapticFeedback` no-ops safely — no work. |

**Approach**: extract one shared, synchronized LRU page-bitmap cache (single source of truth for recycle + eviction) used by both view models; collapse the reader onto a single ±2 preloader; add a monotonically increasing preload **generation token** so fast navigation abandons stale preparation; zoom-scale editor renders; add a tiny `HapticConfirmation` helper emitting `HapticFeedbackType.TextHandleMove` (light tick) only on successful completion, with at-most-once guards. Add unit tests for the cache, the generation logic, and haptic gating. No new screens, no new dependencies.

## Technical Context

**Language/Version**: Kotlin (JVM target per `app/build.gradle.kts`), Jetpack Compose (BOM), Material 3, coroutines (kotlinx-coroutines-android)

**Primary Dependencies**: none new — uses the existing `androidx.compose.ui:hapticfeedback` (`HapticFeedbackType`) and existing coroutines + PDFium JNI renderer already in the view models

**Storage**: N/A (in-memory page bitmap cache only)

**Testing**: JUnit + `kotlinx-coroutines-test` (existing conventions, e.g. `MergeSplitViewModelTest`), pure-logic tests for the LRU cache and generation token

**Target Platform**: Android 7.0+ — `minSdk 24`, `targetSdk/compileSdk 36`

**Project Type**: mobile-app (single module, MVVM)

**Performance Goals**: 100% of page turns show no blank frame (SC-001); app stays interactive on 500-page jumps (SC-002); 0 memory-pressure terminations on end-to-end reads (SC-003); no interaction-responsiveness regression (SC-007)

**Constraints**: native PDFium handles must never be leaked (constitution III); rendering must stay off the main thread (constitution IV); haptics must respect the device system setting and never fire on failure (FR-011/012); minimal diff, reuse existing patterns (constitution II)

**Scale/Scope**: 2 view models + 3 screens touched; ~4 changed/new source files + 2 new test files

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Constitution **v1.0.0 ratified** (`.specify/memory/constitution.md`) — all five principles are enforceable:

- ✅ **I. Factual Grounding** — this plan references verified symbols/line numbers read from the actual sources (see Summary). No invented APIs.
- ✅ **II. Read Before Write** — target files were read before planning; implementation will follow the same rule; the design reuses the reader's proven cache pattern rather than inventing a new one.
- ✅ **III. Native & Memory Safety** — design guarantees bitmap recycling on eviction (extending the reader's existing recycle-on-evict to the editor) and never recycles the displayed frame; no changes to native PDFium handle lifetimes.
- ✅ **IV. Concurrency & Thread Safety** — all rendering stays on `Dispatchers.IO`; the shared cache is synchronized; the generation token bounds and abandons stale background work (bounded async per constitution IV).
- ✅ **V. Continuous Verification Loop** — implementation gate: `./gradlew :app:assembleDebug` + `./gradlew :app:testDebugUnitTest` to zero errors before completion.

No gate violations asserted; all five principles are satisfied by the design. Re-checked after Phase 1 below.

## Project Structure

### Documentation (this feature)

```text
specs/003-page-preload-haptics/
├── plan.md              # This file (__SPECKIT_COMMAND_PLAN__ command output)
├── research.md          # Phase 0 — design decisions (R1–R8)
├── data-model.md        # Phase 1 — LruPageBitmapCache, PreloadGeneration, HapticEvent
├── quickstart.md        # Phase 1 — validation guide
├── contracts/
│   ├── preload.md       # Phase 1 — PagePreloader contract
│   └── haptics.md       # Phase 1 — HapticConfirmation contract
└── tasks.md             # Phase 2 output (__SPECKIT_COMMAND_TASKS__ command - NOT created by plan)
```

### Source Code (repository root)

```text
app/src/main/java/com/pdfallrounder/app/
├── presentation/viewmodel/
│   ├── PDFReaderViewModel.kt          # existing — collapse onto single ±2 preloader; generation token
│   ├── PDFEditorViewModel.kt          # existing — use shared cache; zoom-scale renders; generation token
│   └── LruPageBitmapCache.kt          # NEW — shared synchronized LRU page cache (recycle-on-evict)
├── presentation/haptics/
│   └── HapticConfirmation.kt          # NEW — completion-time confirmation helper (TextHandleMove)
└── presentation/ui/
    ├── tools/SignatureScreen.kt       # existing — completion haptic on successful save only
    ├── pagemanager/PageManagerScreen.kt # existing — completion haptic on successful move
    └── merge/MergeSplitScreen.kt      # existing — completion haptic on merge/split success

app/src/test/java/com/pdfallrounder/app/presentation/
├── viewmodel/LruPageBitmapCacheTest.kt   # NEW — eviction, recycle, loser-duplicate, thread-safety
└── haptics/HapticConfirmationTest.kt     # NEW — gating: success → emit, failure → none, once-per-action
```

**Structure Decision**: single-module MVVM app. Reuse the reader's existing cache behavior by extracting it into a shared `LruPageBitmapCache` in `presentation/viewmodel/` (both VMs already live there); haptic gating logic is extracted into `presentation/haptics/HapticConfirmation` so it is unit-testable and reused by all three screens. No new modules, no new screens, no new dependencies.

## Complexity Tracking

> Filled ONLY if Constitution Check has violations that must be justified.

No violations asserted — all five constitution principles pass with the design. N/A.

## Phase 0 — Research

See `research.md` — resolves the design decisions: single-preloader consolidation, shared LRU cache, generation-token abandonment, zoom-scaled editor renders, haptic type + completion signal + at-most-once guarding, and the test strategy. No unresolved `NEEDS CLARIFICATION` markers remain.

## Phase 1 — Design

See:
- `data-model.md` — `LruPageBitmapCache`, `PreloadGeneration`, `HapticEvent` entities, fields, transitions, validation
- `contracts/preload.md` — the `prepareAround(centerPage, generation)` preload contract and cache invariants
- `contracts/haptics.md` — the `emitOnSuccess(action)` confirmation contract and failure gating
- `quickstart.md` — build/test commands and the manual validation matrix mapped to SC-001…SC-007

**Post-Phase-1 Constitution re-check**: unchanged — all five principles still pass. The design introduces no new dependencies, no architecture changes, and keeps all rendering off the main thread (IV), recycles bitmaps safely (III), and reuses existing patterns (II).
