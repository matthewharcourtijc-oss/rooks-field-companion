# Native encrypted backup and recovery architecture

**Status:** design gate; implementation intentionally blocked pending local Android build/API verification.  
**Scope:** native Android application only. The existing PWA and its data stores are out of scope and must remain untouched.

## Security objective

A user must be able to move their Field Companion records and private media to a replacement Android phone without relying on the original phone's Android Keystore. A backup must be confidential and tamper-evident. A failed export or restore must not destroy the current working data.

The native app is not safe for sensitive records until SQLCipher, key lifecycle and recovery have passed the acceptance tests in `android-build-and-test.md`.

## Key hierarchy

There are two independent secrets with different jobs:

1. **Database key:** random 256-bit key used only by SQLCipher. It is wrapped by a non-exportable AES-GCM Android Keystore key on the current device. It is never exported in plaintext and the old device's wrapped-key file is never restored to a new device.
2. **Backup recovery secret:** user-created passphrase used only to derive the backup encryption key. It must be entered during export and again during restore. It must never be stored in preferences, logs, analytics or the backup in recoverable form.

On restore, generate a fresh random database key for the destination installation, encrypt the restored database with that key, and wrap it using the destination phone's own Android Keystore key. This avoids making a device-bound key portable.

## Backup container

Use a documented, versioned binary container rather than extracting an arbitrary ZIP archive.

The format must contain:
- fixed magic bytes and a format version;
- KDF identifier and bounded KDF parameters;
- a fresh cryptographically random salt;
- a fresh nonce suitable for the selected AEAD;
- authenticated header fields, including format version and declared payload length;
- one encrypted payload containing a consistent database snapshot and media entries;
- a manifest inside the authenticated payload containing database schema version, entry names, byte lengths, SHA-256 hashes, media metadata and per-table record counts.

**KDF investigation (2026-12-23):** Signal's Android Argon2 wrapper exposes Argon2id but is GPL-3.0; do not add it without an explicit project-wide licensing decision. Bouncy Castle's Java lightweight API exposes `Argon2BytesGenerator` and `Argon2Parameters`, is published for Java 8+ and uses the permissive Bouncy Castle licence. It is the preferred candidate for a small prototype, subject to confirming the exact artifact/version, Android runtime compatibility, official Argon2 test vectors and S22 memory/time cost. No KDF dependency has been added and no security claim is made yet.

Never silently downgrade KDF strength based on device speed.

Use AES-256-GCM or another reviewed authenticated-encryption construction supported by the selected crypto provider. Authenticate the complete header as associated data. Reject unknown versions, unknown algorithms, invalid parameter ranges, oversized declared lengths and truncated input before allocating large buffers. Never reuse a nonce with the same derived key.

## Consistent snapshot requirements

Do not copy the live database file with ordinary file I/O while Room/SQLCipher may have an open connection or WAL activity. A correct implementation must:
1. serialize export against writes using an app-level maintenance gate;
2. use a documented SQLCipher/SQLite backup or checkpoint-and-close procedure supported by the exact dependency versions in the project;
3. include every required database sidecar only if the chosen documented snapshot procedure requires it;
4. verify the snapshot can be opened using the intended SQLCipher key in an isolated test database;
5. include all referenced private media and verify each file against its recorded size and SHA-256;
6. release the maintenance gate and reopen normal app access even after failure.

**Verified dependency finding (2026-12-23):** SQLCipher for Android 4.22.0 explicitly registers `sqlcipher_export()` at connection initialization, and its upstream release notes describe this as available on all connections. SQLCipher's SQLite backup API is not supported for encrypted databases. The upstream Android README documents both the `SQLiteDatabase` API and Room 2's `SupportOpenHelperFactory`. Therefore the implementation investigation should centre on a controlled `sqlcipher_export()` into a private staging database, not SQLite's backup API and not a blind copy of the live DB file. The exact SQL statements, attach-key handling, close/checkpoint ordering and re-open behaviour still require an isolated Android instrumentation test against the pinned AAR before production use.

Do not invent SQLCipher method names or assume Room exposes a safe raw-file snapshot API. Verify exact API signatures and behaviour against the pinned library before writing this layer.

## Export sequence

1. User explicitly chooses **Create encrypted backup** and selects a destination through Android's Storage Access Framework.
2. Explain that the recovery passphrase is not recoverable by HARCOM and losing it makes the backup unusable.
3. Obtain the passphrase without logging or persisting it; enforce a documented minimum length and confirm entry.
4. Create a consistent temporary snapshot and media manifest in app-private cache.
5. Validate record/media references, sizes, counts and hashes.
6. Derive the backup key using the selected KDF and fresh salt; encrypt the container with authenticated encryption.
7. Stream the completed container to the selected destination using a temporary/replace-safe strategy where the provider supports it. Report success only after flush/close succeeds.
8. Clear mutable secret/key buffers where practical and remove temporary plaintext snapshot material in a finally block.
9. Never delete user data as part of export.

## Restore sequence

Restore is a destructive operation and requires a separate confirmation naming the destination app's current data replacement.

1. User selects a backup through the system document picker and enters the recovery passphrase.
2. Parse and bound-check the header before expensive work; reject unsupported format/KDF parameters and impossible lengths.
3. Authenticate and decrypt to an app-private staging area. Wrong passwords, tampering and truncation must fail here.
4. Validate the complete manifest, every path, entry count, expanded size, hashes, record counts and database schema version. Reject absolute paths, parent traversal, duplicate names, unexpected files, symbolic links and path separators outside the defined format.
5. Validate the staged database by opening it in an isolated SQLCipher test location, running integrity checks and verifying expected tables/schema. Do not open it over the live database.
6. Ask for explicit final confirmation only after validation succeeds.
7. Close Room and enter maintenance mode. Preserve the current database, key metadata and media directory as a rollback set; never overwrite in place.
8. Generate a fresh destination database key and wrap it with the destination Keystore. Re-encrypt the staged logical database using that key if the backup payload is not already encrypted for the destination key.
9. Promote staged database and media using same-filesystem atomic renames where available. Because database and media cannot be swapped as one filesystem transaction, maintain a durable restore journal with phases and recovery behaviour.
10. Reopen the database, validate counts and media references, then mark the restore journal committed and remove rollback material only after success.
11. If any phase fails, recover the prior database, wrapped key and media set from the rollback set before allowing normal use. If recovery cannot be proven, fail closed and preserve all staged/rollback material for manual recovery.

## Crash recovery journal

The restore journal must contain only a random operation ID, format/version, phase enum, bounded relative staging/rollback directory names and non-secret timestamps. It must never contain passwords, derived keys, database keys, note text or original document URIs.

On app startup, inspect an incomplete journal before opening the normal database. Resume a deterministic rollback or completion path based on the last durable phase. Unknown/corrupt journal state must block normal writes and preserve all files for recovery; it must not trigger automatic deletion.

## Limits and abuse resistance

Initial limits must be explicit and tested:
- maximum backup container size;
- maximum database snapshot size;
- maximum media entry count;
- maximum individual media size and aggregate media size;
- maximum manifest size and path length;
- maximum KDF memory/iteration parameters accepted from a backup;
- bounded streaming buffers and no unbounded in-memory archive assembly.

The values must be chosen against realistic S22 storage/memory limits and written into the format specification. A backup must not be able to request arbitrary KDF work or disk expansion.

## Required tests before release

- Correct passphrase round-trip on the same device.
- Correct passphrase restore into a fresh isolated app context with a different Keystore key.
- Wrong passphrase, modified header, modified ciphertext, truncated file and unsupported version rejected.
- Invalid KDF parameters rejected before derivation.
- Duplicate entries, path traversal, oversized entries, excessive entry count and malformed manifest rejected.
- Database snapshot during active writes produces a consistent restore with no missing committed records.
- Media hashes and record references match after restore.
- Failure injected at every restore journal phase; previous data remains usable or recovery blocks safely without deleting evidence.
- Process kill and device restart during export and restore.
- Low-storage and destination-provider write failures.
- Secret material is absent from logs and persistent preferences.
- A second restore does not overwrite user data without a fresh explicit confirmation.

## Deliberate non-goals

- No cloud account, server upload or automatic background export.
- No silent backup or restore.
- No migration or modification of the existing PWA.
- No promise that a forgotten recovery passphrase can be reset.
- No implementation based on unverified SQLCipher/Room API assumptions.

## Current status

This document remains an architecture decision and implementation gate for encrypted backup/restore. No encrypted backup or restore code is claimed to exist. The SQLCipher investigation has narrowed the snapshot approach to a controlled `sqlcipher_export()` staging flow; the SQLite backup API is not suitable for encrypted databases. The KDF candidate is Bouncy Castle Argon2id, pending Android runtime and performance verification. The next implementation step is to build and run the pinned project locally, prove the export flow and KDF on Android, then implement the format and crash-safe restore journal with isolated instrumentation tests.
