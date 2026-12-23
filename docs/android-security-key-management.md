# Database encryption and recovery decision

**Status:** SQLCipher and Keystore key wrapping are implemented in source; proof-of-capability and encrypted backup/restore remain pending.  
**Applies to:** native Android app only.  
**Release rule:** do not migrate real personal records or distribute a user-data build until encryption and recovery tests pass.

## Database engine

Use SQLCipher for Android Community Edition with Room 2 integration for the current Room 2.8.x project.

- SQLCipher for Android is pinned to stable 4.22.0; do not adopt the 5.0 release candidate in a production build.
- Use the current `net.zetetic:sqlcipher-android` artifact and the matching `androidx.sqlite` API version from the official SQLCipher integration guide.
- Load the native library before opening the encrypted database.
- Connect Room 2 through SQLCipher's `SupportOpenHelperFactory` (implemented in `FieldDatabase`).
- Keep the existing Room schema migrations; schema migration and encryption are separate concerns.
- Pin versions and verify the exact dependency graph in a clean Android build before adoption.

Official integration reference: https://github.com/sqlcipher/sqlcipher-android

The native source now opens the Room database through SQLCipher and obtains its key from the Keystore-wrapped key manager. However, no APK has been built and no Android runtime test has proved that the database is encrypted. Treat encryption as unverified until the instrumentation test, raw-file inspection, key-loss handling and recovery tests pass. Do not enter sensitive records into an unverified build. If any future test installation contains plaintext records that must be preserved, implement and test a one-time plaintext-to-encrypted migration rather than silently replacing the file.

## Key hierarchy

- Generate a cryptographically random database key on first launch.
- Wrap that key using an AES-GCM key generated and held by Android Keystore (implemented in `DatabaseKeyStore`).
- Store only the wrapped database key in app-private, non-backed-up storage.
- Never hard-code a passphrase, store a raw database key in preferences, or log key material.
- Treat Keystore invalidation, device migration and app reinstall as explicit recovery states; fail closed rather than silently opening plaintext SQLite.

## Backup and restore

A local Keystore key alone cannot recover data after uninstall or device loss. Backups therefore need a separate user-controlled recovery secret.

- Export a consistent database snapshot and private media files.
- Encrypt and authenticate the backup independently of SQLCipher using a password-derived key with a reviewed, memory-hard KDF and a unique random salt/nonce.
- Include a versioned manifest, database schema version, media hashes, sizes and record counts.
- Verify authentication and all hashes before importing anything.
- Restore transactionally; stage files first, then commit the database and media together as far as the platform permits.
- Never delete the old database or source backup on a failed restore.
- Explain clearly that losing the recovery secret means the encrypted backup cannot be recovered.

## Required proof tests

1. New install creates an encrypted database; raw file inspection cannot read SQLite table names or records.
2. Wrong key and corrupted database fail closed with a recoverable error state.
3. Keystore-backed key survives process death and normal device restart.
4. Keystore invalidation is detected and never triggers plaintext fallback.
5. Encrypted backup restores after app-data reset/reinstall using only the recovery secret.
6. Wrong password, modified manifest, altered media and truncated backup are rejected before import.
7. Restore failure leaves the existing app data intact.
8. Room schema migrations work while the database is encrypted.
9. Airplane-mode operation works after installation.
10. Logs and crash reports contain no keys, passwords, note contents or private media paths.

## Important current limitation

SQLCipher database wiring and Keystore key wrapping are now implemented in source, but no Android build or runtime proof has been completed. Encrypted backup and restore are not implemented. This document and source code are not proof of security. Keep the alpha database free of sensitive personal information until all proof tests pass.
