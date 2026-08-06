# Feature Specification: Trash Bin Biometric Gate

**Feature Branch**: `002-trash-bin-biometric-gate`

**Created**: 2026-08-06

**Status**: Draft

**Input**: User description: "Trash Bin Biometric Gate — integrate the existing BiometricHelper into the Trash Bin file restoration flow to require fingerprint/face authentication before restoring protected documents."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Protected documents require authentication to restore (Priority: P1)

A user who deleted a protected document — one that requires a password to open, or one deleted while the app security lock was active — opens the Recycle Bin and taps restore. Before the file moves anywhere, the system asks them to authenticate with the device's fingerprint, face, or PIN. Only a successful authentication restores the file.

**Why this priority**: This is the entire point of the feature — protecting sensitive documents that were previously unprotected the moment they left the app's file list. Without it, a protected document silently becomes trivially recoverable by anyone holding the device.

**Independent Test**: Delete a protected document, open the Recycle Bin, tap restore → an authentication prompt appears and no file is moved until authentication succeeds. This story alone delivers the core security value and can ship first.

**Acceptance Scenarios**:

1. **Given** a protected document is in the Recycle Bin, **When** the user taps restore, **Then** an authentication prompt appears and the document remains in the trash until authentication succeeds.
2. **Given** the authentication prompt is showing, **When** the user authenticates successfully, **Then** the document is moved back to its original location.
3. **Given** a protected document is in the Recycle Bin, **When** the user authenticates successfully, **Then** the document's original contents are unchanged and it reappears in the app's document list.

---

### User Story 2 - Unprotected documents restore instantly (Priority: P1)

A user restores an ordinary, unprotected document from the Recycle Bin. The restore completes in a single tap with no authentication prompt, exactly as it does today.

**Why this priority**: The gate must never add friction to the 99% of restores that involve unprotected documents. This story defines the non-gated path and prevents the feature from degrading the common case.

**Independent Test**: Delete an unprotected document, open the Recycle Bin, tap restore → the document is restored immediately with no prompt. Testable independently of User Story 1.

**Acceptance Scenarios**:

1. **Given** an unprotected document is in the Recycle Bin, **When** the user taps restore, **Then** the document is restored immediately without any authentication prompt.
2. **Given** an unprotected document is in the Recycle Bin, **When** the user taps restore, **Then** no authentication prompt appears at any point during the restore.

---

### User Story 3 - Cancelled or failed authentication is safe and clearly explained (Priority: P2)

A user cancels the authentication prompt, or fails authentication (wrong finger, timeout, or a device error). Nothing is restored, nothing is lost, the document stays exactly where it was, and the user understands why the restore did not happen.

**Why this priority**: Silent failure is the current behavior and it is the most confusing possible outcome — the user taps restore, nothing happens, and they suspect a bug. This story turns the gate into something users can trust and recover from.

**Independent Test**: Attempt to restore a protected document and cancel the prompt → the document remains in the Recycle Bin and a brief, clear message explains the restore was not completed. Testable independently.

**Acceptance Scenarios**:

1. **Given** a protected document's authentication prompt is showing, **When** the user cancels it, **Then** the document stays in the Recycle Bin and is not moved, modified, or deleted.
2. **Given** a protected document's authentication prompt is showing, **When** authentication fails, **Then** the document stays in the Recycle Bin and the user is shown a clear message that the restore was not completed.
3. **Given** authentication has failed or been cancelled, **When** the user taps restore again, **Then** they are prompted again and can successfully restore after authenticating.

---

### User Story 4 - Documents trashed before this feature are still protected when the lock is on (Priority: P2)

The app gains protection tracking on documents that enter the Recycle Bin. Documents that are already in the Recycle Bin from an earlier version of the app have no recorded protection status. If the user has the app security lock enabled, those documents are treated as protected and require authentication to restore. If the lock is off, they restore without a prompt.

**Why this priority**: This closes the loophole where upgrading the app would silently expose previously trashed sensitive documents. It makes the feature safe to ship to existing installs without a migration that could guess wrong in either direction.

**Independent Test**: With the app security lock enabled, restore a document that was trashed before the feature shipped → an authentication prompt appears. With the lock disabled, the same restore has no prompt. Testable independently.

**Acceptance Scenarios**:

1. **Given** the user's app security lock is enabled, **When** they restore a document with unknown protection status (e.g., trashed by an earlier app version), **Then** an authentication prompt is required before the restore completes.
2. **Given** the user's app security lock is disabled, **When** they restore a document with unknown protection status, **Then** the restore completes without an authentication prompt.

---

### User Story 5 - Security never blocks browsing or permanent deletion (Priority: P3)

The biometric gate applies only to restoring protected documents. Viewing the Recycle Bin list and permanently deleting a document remain unaffected, so the security feature cannot be used to lock a user out of cleaning up their own trash.

**Why this priority**: Guards the feature's scope. Authentication on every trash action would be hostile to users and is not part of the request.

**Independent Test**: With the security lock enabled, open the Recycle Bin and permanently delete a document → no authentication prompt appears. Testable independently.

**Acceptance Scenarios**:

1. **Given** the security lock is enabled, **When** the user opens the Recycle Bin, **Then** they can browse the list without any authentication prompt.
2. **Given** the security lock is enabled, **When** the user permanently deletes a document, **Then** no authentication prompt is required (only the existing confirmation dialog).
3. **Given** a protected document's authentication prompt is showing, **When** the user backgrounds the app, **Then** the prompt is dismissed and the document remains safely in the Recycle Bin with no restore and no crash.

---

### Edge Cases

- The user double-taps restore on a protected document: only one authentication prompt appears and only one restore can occur.
- No authentication method is available on the device (no fingerprint/face enrolled, no PIN/pattern/password set): restoring a protected or unknown-status document is refused with a clear explanation — it must never silently bypass the gate.
- The device has no authentication method available and the user is restoring an unprotected document: the restore proceeds normally (the gate only applies to protected or unknown-status documents).
- The document's original location no longer exists (folder deleted, storage removed): the restore fails gracefully, the document stays in the Recycle Bin, and the user is informed.
- A document in the Recycle Bin reaches its expiry date while the user is mid-authentication: the restore either completes on success or the entry is shown as no longer available — it must never half-restore.
- The app is updated from a version without protection tracking: all pre-existing Recycle Bin entries have unknown status and follow the User Story 4 rules.
- Biometric enrollment is removed while the user is on the Recycle Bin screen: protected/unknown-status restores fail closed per the no-method rule above.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST record, at the moment a document enters the Recycle Bin, whether that document is protected — defined as requiring a password to open, or being deleted while the user's app security lock was enabled.
- **FR-002**: System MUST require successful device authentication before completing a restore of a protected document.
- **FR-003**: System MUST NOT require authentication to restore an unprotected document.
- **FR-004**: When authentication is cancelled or fails, System MUST NOT move, modify, or delete the document, and MUST leave it unchanged in the Recycle Bin.
- **FR-005**: System MUST clearly inform the user that authentication is required before the prompt, and MUST explain when a restore was not completed due to cancellation or failure.
- **FR-006**: For documents whose protection status is unknown (e.g., trashed before this feature existed), System MUST require authentication whenever the user's app security lock is enabled, and MUST NOT silently treat them as unprotected.
- **FR-007**: When no authentication method is available on the device, System MUST NOT bypass the gate for protected or unknown-status documents; it MUST refuse the restore and explain why (fail closed).
- **FR-008**: System MUST NOT require authentication to view the Recycle Bin list or to permanently delete a document.
- **FR-009**: A successful authenticated restore MUST return the document to its original location with its contents intact.
- **FR-010**: The restore MUST NOT alter the document's own protection (e.g., a password requirement must survive the restore unchanged).
- **FR-011**: System MUST handle duplicate restore taps by issuing at most one authentication prompt and one restore per document.

### Key Entities *(include if feature involves data)*

- **Recycle Bin Entry**: A trashed document with its original location, trash location, deletion and expiry timestamps, plus a new **protection status** attribute (protected / unprotected / unknown) recorded when it entered the bin.
- **Document**: The file being restored; its own password protection is a property of the file and is never modified by restore.
- **Authentication Outcome**: The result of the device authentication prompt (success / cancelled / failed / unavailable), used to decide whether the restore proceeds and what the user is told.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of restore attempts on protected documents present an authentication prompt before any file movement.
- **SC-002**: 0% of restore attempts on unprotected documents present an authentication prompt.
- **SC-003**: 100% of successfully authenticated restores complete with the document back at its original location and contents intact.
- **SC-004**: 0% of cancelled or failed authentication attempts result in a moved, modified, or deleted document.
- **SC-005**: A protected restore completes — from tapping restore to the document being back in place — in under 5 seconds including authentication.
- **SC-006**: 100% of unknown-status documents are gated whenever the user's app security lock is enabled.
- **SC-007**: 100% of refused restores (no authentication method available) are accompanied by a user-visible explanation.
- **SC-008**: 0% of restores silently fail: every cancelled, failed, or refused restore produces user-visible feedback.

## Assumptions

- Protection status is decided once, when the document enters the Recycle Bin: a document is protected if it requires a password to open OR the user's security lock was enabled at that moment. It is not re-evaluated at restore time.
- Documents trashed by earlier versions of the app have unknown protection status and are governed by FR-006 (fail closed when the lock is on, unprotected otherwise).
- In v1, each protected restore triggers its own authentication prompt; there is no session caching and no batch restore (the current Recycle Bin restores one document at a time).
- The authentication prompt is the device's standard fingerprint / face / PIN / pattern flow — no new or custom credentials are introduced.
- Permanently deleting a document and browsing the Recycle Bin are intentionally not gated (FR-008), matching the existing single confirmation dialog for deletion.
- The feature does not change what happens to the document's own password: a password-protected PDF stays password-protected in and out of the Recycle Bin.
- This feature builds on the app's existing device-authentication capability; no new hardware or platform dependency is required beyond what the app already uses for its security lock.
