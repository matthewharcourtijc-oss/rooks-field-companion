# Field Companion — local database and photo library engineering plan

**Recorded:** 2026-12-24  
**Status:** architecture gap verified; implementation not yet started.

## Current implementation observed

- Tasks, notes and mission logs are persisted in browser `localStorage`, centred on the `harcom_data` key with legacy-key migration and additional recovery/corruption safeguards.
- Standard and password-encrypted export/import flows exist.
- The application is a single-page offline-first PWA with a service-worker app shell.
- Field-manual illustrations are embedded in the application. There is no user-owned offline photo library or IndexedDB media store in the inspected `main` branch.
- Browser local storage is not encrypted at rest. Encrypted backup export does not make the live browser database encrypted.

## Target outcome

Give the Field Companion its own durable local data layer and first-party offline photo library, without removing the current backup and recovery safeguards.

### Phase A — IndexedDB data layer

Database: `harcom_field_companion`, schema version 1.

Object stores:
- `records` — task, note and log records with stable IDs, type, timestamps and payload.
- `media` — image Blob, stable media ID, MIME type, byte size, dimensions, creation time and optional caption.
- `meta` — schema version, migration status and integrity metadata.

Requirements:
1. Use one transaction for related record/media writes.
2. Keep UI state independent of storage implementation.
3. Handle quota errors and blocked/failed upgrades explicitly.
4. Never silently discard existing `localStorage` data.
5. Do not delete legacy keys until migration read-back and record-count/content verification pass.
6. Keep export/import backward-compatible; add media as an optional archive section with explicit size limits.
7. Keep all operations local and offline; no analytics, remote image hosting, sync or new network permissions.

### Phase B — safe migration

1. Read and validate the existing `harcom_data` payload without modifying it.
2. Create the IndexedDB schema.
3. Import tasks, notes and logs in one transaction with stable IDs.
4. Read all records back and compare counts plus canonical content hashes.
5. Mark migration complete only after verification.
6. Retain the original localStorage payload as a rollback source for at least one successful app restart.
7. If any step fails, keep the old store authoritative and show a recoverable error; never perform a partial migration.

### Phase C — offline photo library

- Add a dedicated Photos section with capture/import from Android's system picker.
- Store original image bytes as IndexedDB Blobs; never turn user photos into remote URLs.
- Link photos to notes/log entries by media ID, not by embedding base64 in JSON.
- Generate small thumbnails locally; revoke temporary object URLs when cards are removed or the view closes.
- Validate MIME type, file signature, dimensions and size before storage.
- Provide explicit delete/export controls and clear storage/quota feedback.
- Keep field-manual diagrams separate from user-owned photos.

### Phase D — Android packaging

Keep the PWA usable offline while evaluating a lightweight Android wrapper or native shell. The Android build must use the same documented data/export semantics, request only required permissions, and be tested on the Samsung Galaxy S22 before being called install-ready.

## Acceptance criteria

- Existing tasks, notes and logs survive migration byte-for-byte at the canonical payload level.
- Migration can be interrupted and safely retried.
- A photo can be imported, viewed offline, linked to a note/log, exported and restored.
- No photo or record is uploaded to a server.
- Quota exhaustion and malformed media do not corrupt existing records.
- Backup/restore tests cover records plus media and older backups without media.
- The app clearly explains that IndexedDB is device-local browser storage and is not encrypted at rest unless a separate encryption layer is implemented and independently reviewed.

## Engineering guardrails

Do not replace the current storage code in one broad rewrite. Introduce the IndexedDB repository behind a narrow adapter, migrate in a separate verified step, then move each UI feature incrementally. Preserve existing transaction/recovery logic and run the full local validation suite after each batch. Do not use GitHub Actions while the allowance is exhausted.
