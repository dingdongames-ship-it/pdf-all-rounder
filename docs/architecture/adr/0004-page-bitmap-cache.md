# ADR-0004 — Synchronized LRU page-bitmap cache with recycle-on-evict

- **Status:** Accepted (hardening in progress — see `specs/003-page-preload-haptics`)
- **Date:** 2026-08-08
- **Applies to:** `presentation/viewmodel/PDFReaderViewModel.kt`,
  `PDFEditorViewModel.kt`, spec `003`

## Context

PDF page rendering is expensive and memory-heavy. Fast navigation must not
show blank frames, must not render duplicate pages, and must not leak native
bitmaps on long documents (500+ pages).

## Decision

- **Reader** keeps a **synchronized LRU cache capped at 5 rendered pages**,
  with **recycle-on-evict** (bitmap recycled before removal so native memory
  is returned), rendering on `Dispatchers.IO` at **zoom-scaled** resolution.
- **Preloading**: ±2 neighboring pages on background threads
  (`preloadNeighboringPages`). A single preload pipeline is the target state;
  the legacy ±1 `preloadAdjacentPages` pass is slated for removal
  (spec 003, FR-006 — no duplicate/competing preparation).
- **Cancellation**: fast navigation abandons stale preparation via a
  generation token so queued jobs for old pages never render (spec 003, FR-003).
- **Editor** is converging on the same shared cache semantics (spec 003:
  FR-004/005 — the editor cache must be synchronized and recycle-on-evict).
- The displayed frame is never recycled while on screen.

## Consequences

- **Good**: 100% of 50 consecutive page turns show no blank frame
  (SC-001 in spec 003); 0 memory-pressure terminations on a 500-page document
  (SC-003).
- **Cost**: memory is capped at 5 pages regardless of screen size; zoomed-out
  documents render at reduced resolution by design.
- **Contract**: see `specs/003-page-preload-haptics/contracts/preload.md`.
