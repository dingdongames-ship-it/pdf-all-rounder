# Play Console: All files access declaration

Where: Play Console → App content → **All files access permission** (or Policy → App content).

## Core functionality (paste into "Describe the core feature")

> PDF All Rounder is a document manager. Its main screen is a library that finds and lists
> every PDF, Word, Excel, PowerPoint, text and image file stored anywhere on the device, so
> users can open, rename, duplicate, move to trash, merge, split, compress, convert and share
> them from one place. Documents are saved by other apps (browsers, email, messaging and
> office apps) in many different folders, and Android's media APIs do not expose non-media
> files such as PDF and Office documents created by other apps. All files access is
> therefore needed to discover and manage those documents across shared storage.

## Why a narrower API is not enough

> The Storage Access Framework only grants access to individual files or folders the user
> picks each time. That works for opening one file (the app supports it as a fallback), but
> not for a library that must automatically show every document on the device and keep it
> up to date. MediaStore does not return PDF or Office files owned by other apps on
> Android 11 and later.

## Behaviour when the user declines (mention if asked)

> The permission is optional. A user who declines can still open any document with the
> system file picker ("Open a file instead") and continue using the reader, editor, scanner
> and tools ("Continue without access"); the library then lists only the documents they open.

## Video (if requested)

Record about 30 seconds on a phone: first launch → storage explanation screen → "Grant
Access" → system settings toggle → back to the library listing PDFs from Downloads and
WhatsApp folders → open, rename and share a file.
