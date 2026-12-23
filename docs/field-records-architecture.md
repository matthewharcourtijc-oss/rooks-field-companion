# Field Records database — architecture and release gates

**Status:** Implemented on the draft release branch; runtime and device acceptance pending.  
**Database:** `harcom-field-records`, IndexedDB schema version 1.

## Purpose and boundaries

Field Records is the user's own structured data store. It is deliberately separate from:

- `harcom-field-knowledge`: bundled reference articles, sources, media and content-release metadata.
- Existing Tasks, Notes and Mission Log records: retained in their current protected storage and recovery path.
- Field Readiness: retained in its existing isolated store.
- Cache Storage: used only for the offline application shell and assets.

The records module must not access localStorage or the knowledge database. This change does not migrate, delete or rewrite existing personal records.

## Schema

| Object store | Key | Purpose |
|---|---|---|
| equipment | `id` | User's equipment inventory, quantity, category, condition and notes |
| trips | `id` | Trip title, dates, location label, route notes and check-in plan |
| bookmarks | `articleId` | References to locally installed knowledge articles |
| meta | `key` | Reserved for future schema metadata |

Records are structured objects, not URLs or remote documents. Bookmarks refer to an article identifier in the installed offline library; the article content remains in the knowledge database.

## Integrity and recovery

- Writes use short IndexedDB read/write transactions, requesting strict durability where supported and falling back to the browser default if the option is unavailable.
- Database version upgrades close older connections; a blocked upgrade reports that other app tabs must be closed.
- Exports read all three record stores in one read-only transaction to provide a consistent snapshot.
- Restore validates the complete input before opening a single write transaction. It then replaces only Equipment, Trip Plans and Bookmarks atomically.
- Invalid backup schema, excessive collection size, malformed fields and duplicate identifiers are rejected before any data is changed.
- A failed IndexedDB transaction is expected to roll back the transaction; this still needs runtime fault-injection coverage.

## Privacy and storage limits

This is device-local browser storage, not encrypted storage and not cloud synchronisation. The current export is plain JSON. The interface warns users not to store sensitive personal details and to protect exported files.

Browser storage can be cleared by the user, browser settings, profile removal or device loss. Persistent-storage permission can reduce automatic eviction where granted, but it is not a backup. Regular exports remain necessary. No promise is made that browser data is indestructible.

## Deliberately deferred

1. Migration of Tasks, Notes, Mission Logs or Readiness into IndexedDB. This requires a separately reviewed migration journal, verified export, rollback and S22 acceptance.
2. Encrypted unified backup. The current records export is explicitly plain JSON; do not describe it as encrypted.
3. Cross-device synchronisation or accounts.
4. Live route tracking, emergency dispatch or safety monitoring.
5. Signed knowledge updates until production signing keys and the trust pin are configured.

## Acceptance gates

- Run `node tests/field-records-runtime.mjs` with the pinned `fake-indexeddb` test dependency.
- Run the complete local suite in `docs/local-release-test.md`.
- Run the browser suite on a clean local origin and verify add/list/delete, bookmark/open/remove, export, valid restore and rejected restore.
- On the Samsung Galaxy S22, install the candidate, add sample kit and trip records, close/reopen, test Airplane mode, export the records file, clear only the test profile and verify restore.
- Confirm existing Tasks, Notes, Mission Log and Readiness data remain unchanged.
- Do not merge or deploy until all release gates pass and the separate content-safety review is complete.
