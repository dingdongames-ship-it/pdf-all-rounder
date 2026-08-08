# Research: Page Preload & Haptics

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-08-07

Phase 0 output. Resolves every decision the plan needed; grounded in the actual shipped code (constitution I). No `NEEDS CLARIFICATION` markers remain.

## R1 — Consolidate the reader onto a single ±2 preloader

- **Decision**: Remove the legacy ±1 `preloadAdjacentPages()` (and its two call sites inside `renderCurrentPage()` in `PDFReaderViewModel.kt`) so the only preloader is the existing ±2 `preloadNeighboringPages()`.
- **Rationale**: The reader currently runs two competing preloaders — `renderCurrentPage()` calls `preloadAdjacentPages()` (±1) on every render path, while `goToPage()` also launches `preloadNeighboringPages()` (±2). Both walk `isPageCached`/`cachePageBitmap` on the same synchronized cache, so the ±1 pass is pure duplicate work (FR-006: "no competing preparation for the same purpose"). The ±2 preloader strictly dominates ±1 — anything ±1 would prepare, ±2 already covers. Removing it eliminates redundant rendering, avoids racing renders of the same page, and simplifies the memory story.
- **Alternatives considered**: (a) Keep both but make ±1 skip if ±2 is pending — more state, same benefit, more complexity; (b) merge the loops into one function with a `radius` parameter — unnecessary indirection; deleting the ±1 path is the smallest correct diff.

## R2 — One shared synchronized LRU page-bitmap cache

- **Decision**: Extract the reader's `pageBitmapCache` behavior into a shared `LruPageBitmapCache` class (`presentation/viewmodel/LruPageBitmapCache.kt`), used by both `PDFReaderViewModel` and `PDFEditorViewModel`.
- **Rationale**: The reader's cache already implements the full required behavior — LRU ordering (`LinkedHashMap(accessOrder=true)`), fixed cap 5, `removeEldestEntry` recycling on eviction, `synchronized` accessors, and duplicate-loser recycling that never recycles the displayed frame. The editor's cache is a plain `LinkedHashMap` with **no recycle, no synchronization** — a real leak/race risk (FR-005, FR-006). Sharing one class (a) fixes the editor by giving it the reader's proven semantics, (b) guarantees the two VMs never diverge again, and (c) keeps the diff small (both VMs swap their map for the shared class). The class owns the native-render-loop touch points: get/contains/put, each synchronized on the map instance.
- **Alternatives considered**: (a) Copy the reader's accessor methods into the editor — duplicates logic, risks drift; (b) a generic `LruCache<K,V>` from `android.util` — no recycle callback, and its eviction is on a single thread only; (c) leave as-is — leaks bitmaps in the editor. Shared class wins.

## R3 — Generation-token abandonment for fast navigation

- **Decision**: Add a monotonically increasing `preloadGeneration: Int` counter to each view model. `goToPage()` increments it and passes the new token to `preloadNeighboringPages(centerPage, generation)`. Inside the preload loop, before each page render, check `if (generation != preloadGeneration) return@launch` — stale work from an old position abandons immediately (FR-003).
- **Rationale**: Today, flipping pages quickly queues several independent `viewModelScope.launch(Dispatchers.IO)` preload jobs; every one runs to completion, rendering pages the user has already left (wasted CPU, memory churn, and — with the cache — evictions that can recycle bitmaps another job is about to cache). A generation token is cheap, lock-free (read of an `Int` on the main thread vs. a stale job on IO is benign for this purpose), unit-testable, and needs no `Job` bookkeeping.
- **Alternatives considered**: (a) Keep a `Job?` reference and `cancel()` the previous preload in `goToPage()` — correct but cancellation inside a loop must check `isActive` anyway, and `Dispatchers.IO` render calls may not be cancellable mid-call; (b) `snapshotFlow` on current page driving a flatMapLatest — elegant but requires restructuring both VMs' navigation code; (c) debounce/throttle preload starts — adds latency to legitimately sequential reading. Generation token is the minimal correct fix.

## R4 — Zoom-scaled editor renders

- **Decision**: In `PDFEditorViewModel.preloadNeighboringPages()`, render at zoom scale like the reader: `w = (size.first * _zoom.value)`, `h = (size.second * _zoom.value)`, both `coerceAtLeast(1)`, instead of raw `size.first/size.second`.
- **Rationale**: The editor currently allocates full-page-size bitmaps (e.g. ~2.5 MB each at 600 dpi sources) for the ±2 preload while the display path renders at zoom scale. That multiplies peak memory ~4–9× for zero visual benefit, directly threatening SC-003 (no memory-pressure terminations on long documents). The reader already renders preloads at `_zoom.value`; aligning the editor removes the discrepancy.
- **Alternatives considered**: Render preloads at a fixed reduced resolution (e.g. 50%) — visually inferior on zoom; render at max zoom — still over-allocates. Zoom-scale matches what will actually be displayed (the preload is for instant flipping at the current zoom, re-rendered if the user zooms).

## R5 — Haptic type: `TextHandleMove` for confirmations

- **Decision**: Use `HapticFeedbackType.TextHandleMove` (a light, short tick) for all completion confirmations, replacing the press-time `LongPress` at the four call sites. `LongPress` remains available for press-like feedback but is no longer used for confirmations.
- **Rationale**: FR-013 requires confirmations to be "subtle and short rather than heavy" and "distinguishable from selection or press feedback." `LongPress` is a heavy buzz (press feedback); `TextHandleMove` is the light tick the spec describes. It is a standard Compose `HapticFeedbackType` constant (same enum the screens already import), so no new API surface, and `LocalHapticFeedback` honors the device's system haptics setting and silently no-ops without hardware (FR-012, FR-014) — verified usage pattern already present in all three screens.
- **Alternatives considered**: (a) `ContextClick` — a light thump, also viable, but the spec's "light tick" matches `TextHandleMove` better; (b) platform `Vibrator` — bypasses Compose settings-respecting path and needs a permission audit; (c) keep `LongPress` — violates FR-013's distinct-feel requirement. `TextHandleMove` wins.

## R6 — Completion signal for merge/split haptics

- **Decision**: Emit the merge/split confirmation from a `LaunchedEffect` keyed on the view-model completion state, gated on success: in `MergeSplitScreen.kt`, observe the existing merge/split completion signals (e.g. the `isMerging`/`isSplitting` state flipping back to false **with a success flag/path set**, per the actual `MergeSplitViewModel` state — the exact fields verified at implementation time per constitution I) and fire `emitOnSuccess` there. Move haptics **out of** the button `onClick`.
- **Rationale**: Merge/split are async (multi-second) operations; haptics fired at press (today) precede the result entirely, so a failed merge still "buzzes success" (FR-011). The confirmation belongs at completion, keyed on the operation's true outcome. Keying a `LaunchedEffect` on the completion transition gives exactly one emission per committed action (FR-012).
- **Alternatives considered**: (a) Fire in the ViewModel when the operation completes — couples a UI-feel concern into the VM and needs an event channel; (b) keep press-time — violates FR-011; (c) poll status — fragile. Completion-keyed `LaunchedEffect` in the composable is the cleanest UI-layer placement.

## R7 — At-most-once guard for direct actions

- **Decision**: For the synchronous actions (signature save, page move), emit the confirmation only on the true success branch: signature save → `if (signaturePath != null) emitOnSuccess(...)`; page move → emit only when the move actually executed (a valid selection was present and the move call was made). The buttons' existing `enabled` conditions already prevent re-entry during in-flight operations.
- **Rationale**: FR-012 ("at most one confirmation per committed action") and FR-011 (no haptic on failure). The current signature-save code fires haptics before knowing the save succeeded — the fix is to move the haptic after the null-check. Moves only execute when a selection exists, so gating on that branch is both correct and minimal.
- **Alternatives considered**: (a) A shared debounce/refcount helper — overkill for discrete button actions; (b) fire in the ViewModel — same coupling objection as R6. Inline branch gating is the minimal correct fix.

## R8 — Test strategy

- **Decision**: Unit-test the pure logic with JUnit + `kotlinx-coroutines-test`, mirroring existing conventions: `LruPageBitmapCacheTest` (cap eviction + recycle-on-evict, duplicate-put loser recycling, never-recycles-displayed-frame guard, synchronized concurrent access), `HapticConfirmationTest` (success → one emission, failure → zero, once-per-committed-action), and a preload-generation test (stale token aborts before rendering).
- **Rationale**: The cache and the generation token are pure, deterministic logic — ideal unit surfaces. Testing them directly satisfies SC-003/SC-004/SC-007 at the unit level; the render/haptic behavior itself is validated in the manual matrix (quickstart.md). No instrumentation harness needed.
- **Alternatives considered**: (a) Robolectric UI tests for haptics — `LocalHapticFeedback` is not meaningfully assertable and adds a heavy dependency; (b) VM-level `runTest` tests — valuable for the generation token, used where practical; (c) no tests — violates constitution V. Mixed unit + VM tests win.
