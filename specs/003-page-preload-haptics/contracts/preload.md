# Contract: PagePreloader

**Feature**: [spec.md](../spec.md) | **Plan**: [plan.md](../plan.md) | **Date**: 2026-08-07

Internal contract between the navigation path and the page-preparation machinery in `PDFReaderViewModel` and `PDFEditorViewModel`. Documented as the shared invariant both view models implement (FR-001…FR-006).

## Scope

Caller: `goToPage()` (both view models) · Callee: `preloadNeighboringPages()` · Shared store: `LruPageBitmapCache`

## Contract

```text
goToPage(page)
  1. preloadGeneration += 1                      // abandon any in-flight stale preparation (FR-003)
  2. renderCurrentPage(page)                     // target page first — never starved (FR-003/004)
  3. preloadNeighboringPages(center = page, generation = preloadGeneration)

preloadNeighboringPages(center, generation)
  neighbors = {center-2, center-1, center+1, center+2} ∩ [0, pageCount)     // FR-001
  for p in neighbors:
      if generation != preloadGeneration: return                            // stale → abandon (FR-003)
      if cache.contains(p): continue                                        // no duplicate prep (FR-006)
      size   = renderer.getPageSize(p)
      w, h   = (size * zoom).coerceAtLeast(1)                               // zoom-scale (R4)
      bitmap = renderer.renderPage(p, w, h)        // MUST run on Dispatchers.IO (IV)
      if bitmap != null: cache.put(p, bitmap)      // synchronized; recycles evicted/loser (III)
```

## Invariants

| # | Invariant | Source |
|---|---|---|
| I1 | Prepared range is exactly ±2 in both directions, clamped to the document | FR-001 |
| I2 | No page is prepared twice at the same position; duplicate-put races keep only one result and recycle the loser | FR-006 |
| I3 | The prepared set never exceeds the cache capacity (5) regardless of document length | FR-005 |
| I4 | The displayed frame is never recycled | FR-004, III |
| I5 | A generation mismatch aborts a preload before its next render | FR-003 |
| I6 | All rendering executes off the main thread | FR-004, IV |
| I7 | Only ONE preloader exists per view model (no competing ±1/±2 passes) | FR-006 |

## Failure semantics

- `renderer.getPageSize`/`renderPage` returning null or non-positive sizes: skip that page, continue (documented in the existing code paths).
- Render exception: propagate to the VM's existing error state; never corrupt the cache (synchronized put only after successful render).
- Process death mid-preload: nothing to clean up beyond the cache, which is process-local and garbage-collected with the VM.

## Out of scope

- Thumbnail cache (`thumbnailCache`, cap 20) — unchanged by this feature.
- Page re-render on zoom change (`setZoom` → `renderCurrentPage`) — unchanged.
