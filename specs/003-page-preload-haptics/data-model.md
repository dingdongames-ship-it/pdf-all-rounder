# Data Model: Page Preload & Haptics

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-08-07

Phase 1 output. Entities extracted from the spec (FR-001…FR-014) and the design decisions in research.md (R1–R8).

## Entity: Prepared-Page Store (`LruPageBitmapCache`)

The bounded set of rendered page bitmaps kept ready for instant display (spec Key Entity "Prepared-Page Store"; FR-002, FR-005, FR-006).

| Field | Type | Notes |
|---|---|---|
| `map` | `LinkedHashMap<Int, Bitmap>` | page index → bitmap; `accessOrder = true` (LRU) |
| `capacity` | `Int` | fixed = 5; does not scale with document length (FR-005) |
| lock | implicit | all reads/writes synchronized on the map instance |

**Validation rules** (from FR-002/005/006):
- At most `capacity` entries; inserting beyond capacity evicts the least-recently-used entry and **recycles its bitmap**.
- The currently displayed frame (`_pageBitmap.value` in each VM) MUST never be recycled — `put` recycles a replaced duplicate only if it is not the displayed bitmap.
- Concurrent preloaders MUST NOT corrupt the map (synchronized access) and MUST NOT leak (loser of a same-page race is recycled).

**State transitions**:
```
[empty] --get(miss)--> [no change]          (caller renders off-thread)
[any]   --get(hit)-->  touch LRU order
[any]   --put(page,b)--> if size <= cap: insert (LRU touch)
                         else: evict eldest (recycle) + insert
         --put(page,b) where page already present--> replace; recycle old iff old != displayed frame
```

## Entity: Preload Generation (`preloadGeneration`)

A monotonic token that lets fast navigation abandon stale preparation (FR-003; research R3).

| Field | Type | Notes |
|---|---|---|
| `preloadGeneration` | `Int` | per view model; incremented on every `goToPage()` |

**Validation rules** (FR-003):
- Each preload job captures the generation active when it was launched.
- Before rendering each page, the job compares its captured generation with the live value; a mismatch means a newer navigation happened → **abort immediately**.
- The target page itself is always rendered by `renderCurrentPage()` on the main-thread navigation path before/independently of preload — the current page is never starved by preload abandonment.

**State transitions**:
```
goToPage(page) -> generation += 1; launch preload(center=page, gen=generation)
preload loop   -> if gen != live: abort (return)
               -> else: render next neighbor in range
```

## Entity: Tactile Feedback Event (`HapticEvent`)

A one-shot confirmation emitted on action completion (spec Key Entity "Tactile Feedback Event"; FR-007…FR-013).

| Field | Type | Notes |
|---|---|---|
| `action` | enum `SIGNATURE_SAVE` \| `PAGE_MOVE` \| `MERGE_DONE` \| `SPLIT_DONE` | which committed action completed |
| `succeeded` | `Boolean` | true → emit light tick; false → no emission (FR-011) |
| `emitted` | `Boolean` (local) | at-most-once per committed action (FR-012) |

**Validation rules** (FR-011, FR-012, FR-013):
- Emitted with `HapticFeedbackType.TextHandleMove` (light tick), distinct from press feedback (FR-013).
- `succeeded == false` → zero emission; failure communicated visually instead (FR-011).
- At most one emission per committed action; buttons' `enabled` state prevents re-entry during in-flight operations (FR-012).
- Respects the device system haptics setting and no-ops without hardware — delegated to `LocalHapticFeedback` (FR-012, FR-014).

**State transitions**:
```
action commits -> succeeded? 
   |-> true  -> emit TextHandleMove once -> done
   |-> false -> no emission; visual error already shown -> done
```

## Relationships

```
PDFReaderViewModel ──uses──> LruPageBitmapCache (shared instance per VM)
PDFEditorViewModel ──uses──> LruPageBitmapCache
PDFReaderViewModel ──has──> preloadGeneration (int)
PDFEditorViewModel ──has──> preloadGeneration (int)
SignatureScreen / PageManagerScreen / MergeSplitScreen ──emit──> HapticEvent (via HapticConfirmation)
```
