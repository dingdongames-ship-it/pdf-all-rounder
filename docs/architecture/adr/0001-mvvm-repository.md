# ADR-0001 — MVVM + Repository with manual dependency injection

- **Status:** Accepted
- **Date:** 2026-08-08
- **Applies to:** app module, all features

## Context

PDF All Rounder is a single-process, offline-first Android app with a large
UI surface (20 screens) over local data (PDF documents, bookmarks, trash,
settings) and heavy native work (PDFium rendering, OpenCV scanning,
TensorFlow Lite AI features). We needed a structure that keeps screens thin,
makes the data pipeline unit-testable, and avoids a DI framework at this
scale.

## Decision

- **MVVM**: UI state lives in `presentation/viewmodel/*ViewModel` classes
  exposed as `StateFlow`; Compose screens (`presentation/ui/**`) are stateless
  and receive callbacks.
- **Repository pattern**: all persistence flows through
  `data/repository/PDFRepository.kt` (documents, bookmarks, trash) and
  `SecurityRepository` (encrypted files); screens never touch Room or files
  directly.
- **Manual DI**: singletons (e.g. `PDFDatabase.getInstance(context)`,
  `PDFFileIndexer`) are constructed in view models / MainActivity. No Hilt/Koin.
- **Unidirectional data flow**: `ViewModel → StateFlow → UI`; user actions
  are function calls back into the ViewModel.

## Consequences

- **Good**: 10 ViewModels are unit-testable with fake repositories
  (`app/src/test/.../viewmodel/*Test.kt`); screens are pure functions of
  state; the dependency graph is small enough that manual DI stays readable.
- **Cost**: wiring lives in `MainActivity` (three `ReaderScreen` call sites
  for file list / recent / bookmarks); a DI framework is a valid follow-up if
  the graph grows.
- **Rule**: file I/O never happens on the main thread — repositories and
  view models switch to `Dispatchers.IO` (see constitution Principle I/III).
