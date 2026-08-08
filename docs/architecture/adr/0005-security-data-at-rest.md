# ADR-0005 — Security: encrypted files, biometric gate, storage permission scope

- **Status:** Accepted
- **Date:** 2026-08-08
- **Applies to:** `data/repository/SecurityRepository.kt`, Settings UI,
  AndroidManifest

## Context

The app manages user documents on-device, some of which users may want to
protect. It also needs broad storage access to act as a file manager. The
app is offline-first: no account, no server-side data.

## Decision

- **Data at rest**: sensitive files are encrypted with
  `EncryptedFile` (AES-256-GCM, HKDF key) in `SecurityRepository`
  (`FileEncryptionScheme.AES256_GCM_HKDF_4KB`). Unprotected documents remain
  plaintext on user storage by design (they are the user's own files).
- **Access control**: Settings exposes a **biometric lock**
  ("Require fingerprint for locked files") plus a **security-question
  fallback** for password recovery of locked content.
- **Permission scope**: `MANAGE_EXTERNAL_STORAGE` is declared and requested
  because the core use case (scanning/indexing every PDF on external storage)
  cannot be fulfilled with scoped-storage permissions alone. Play Console
  declaration required (All-files-access). Least privilege applies to
  everything else: `CAMERA` (scanning), `INTERNET` (ads only).
- **No network data collection**: user documents never leave the device;
  AdMob serves ads only (test ad present in debug UI).

## Consequences

- **Good**: strong protection for user-selected sensitive files; biometric
  gate is optional (privacy-preserving defaults).
- **Cost**: `MANAGE_EXTERNAL_STORAGE` is a sensitive permission that needs
  explicit justification and review on Google Play; encryption adds a small
  per-open cost for locked files.
- **Compliance**: privacy policy (`docs/index.html`, GitHub Pages) documents
  local-only processing; Data Safety form declares no data collection beyond
  ads.
