# ADR-0002 — Room persistence, schema exports, migration policy

- **Status:** Accepted
- **Date:** 2026-08-08
- **Applies to:** `app/src/main/java/com/pdfallrounder/app/data/local/db/`

## Context

The app stores its index of documents, per-document bookmarks, and trash
metadata locally. The schema must evolve safely after release, and changes
must be verifiable.

## Decision

- **Room (SQLite)** with three entities:
  - `PDFDocumentEntity` — indexed files (`pdf_documents`, PK auto id)
  - `BookmarkEntity` — per-document page bookmarks keyed by document path
  - `TrashEntity` — recycle-bin entries (`originalPath`, `trashPath`,
    `fileName`, `fileSizeBytes`, expiry timestamp)
- **Schema exports are on**: `@Database(version = 5, exportSchema = true)`
  and KSP writes JSON schemas to `app/schemas/` (already committed, e.g.
  `.../PDFDatabase/5.json`) — this enables `MigrationTestHelper`-based
  migration tests in the future.
- **Migration policy**:
  - **Pre-release (current):** `fallbackToDestructiveMigration()` is
    acceptable — every release to date has been compatible with data loss.
  - **From v6 onward / first production release:** every schema change MUST
    ship an explicit `Migration` object + `addMigrations(...)` and remove the
    destructive fallback. `versionCode` bumps accompany schema changes.
- **No foreign keys between the three tables** today (bookmarks reference
  paths as strings). Relationships are enforced in the repository layer;
  consider FK constraints if referential integrity becomes a requirement.

## Consequences

- **Good**: Room + `Flow` gives reactive queries (`getAllFlow`,
  `getFavoritesFlow`, `allTrashFlow`) with no manual change propagation.
- **Good**: committed schema JSONs make migration tests feasible.
- **Cost**: destructive migration currently loses bookmark/trash metadata on
  upgrade; this is a deliberate pre-release trade-off, documented here so the
  first production release switches to explicit migrations.
