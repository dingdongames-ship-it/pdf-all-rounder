# ADR-0006 — Trash (recycle bin) lifecycle with cross-filesystem-safe moves

- **Status:** Accepted
- **Date:** 2026-08-08
- **Applies to:** `presentation/viewmodel/FileListViewModel.kt`,
  `TrashBinViewModel.kt`, `TrashEntity`

## Context

"Move to Trash" must be recoverable for 30 days. Trash storage lives in
app-internal storage (`filesDir/.trash`) while source documents live on
external storage (`/sdcard/Download/...`). `File.renameTo` **fails across
filesystems** (external FUSE mount → internal `/data`), which historically
silently degraded trash to index-only removal.

## Decision

- **Move**: `copyTo(trashFile, overwrite = true)` then `delete()` the
  source — safe across filesystems; success is determined by the `delete()`
  result. On failure the entry is removed from the index (fallback) rather
  than leaving a dangling row.
- **Restore**: `copyTo(originalPath)` then delete the trash copy — only the
  trash row is removed when both succeed; a failed delete keeps the row so
  the copy is never orphaned permanently.
- **Permanent delete**: removes the trash file, then the row.
- **Retention**: entries expire after 30 days; `purgeExpiredTrash()` deletes
  expired files + rows (`trashDao.getExpired/deleteExpired`).
- **Naming**: trash files are prefixed with `System.currentTimeMillis()` to
  avoid collisions.

## Consequences

- **Good**: verified on-device — file physically leaves Download, appears in
  Recycle Bin ("29 days left"), restore returns it byte-identical.
- **Good**: no orphaned trash copies after restore failures.
- **Cost**: move is a copy (2× I/O) instead of a rename; acceptable for the
  30-day window. Disk usage counted against the app's internal storage.
