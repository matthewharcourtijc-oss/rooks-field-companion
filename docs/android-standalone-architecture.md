# Android standalone application — architecture decision

**Status:** Approved direction; implementation not yet complete.  
**Target:** Android OS only. First acceptance device: Samsung Galaxy S22.  
**Distribution:** Signed APK for direct installation initially; Play distribution is a separate future decision.

## Decision

Convert Field Companion into an installable Android application using **Capacitor 9** as the Android runtime around the existing interface, with a dedicated native SQLite database and app-private media storage.

This is not a website shortcut: the APK must contain the complete application shell and bundled reference library. The Android app must launch without a hosted website, browser tab, network connection or service-worker install step. Capacitor is the migration bridge that preserves the existing interface while allowing Android-native storage and device APIs. A later fully native UI rewrite is not required to deliver the standalone Android product.

## Selected foundations

- **Android runtime:** Capacitor Android 9; Android project generated and maintained as a standard Gradle project.
- **Database:** `@capacitor-community/sqlite` 9 with SQLCipher encryption on Android. Pin exact compatible package versions in the lockfile after the first reproducible build.
- **Files:** Capacitor Filesystem, using the app-private `DATA` directory for user imports and generated media. Do not use public shared storage as the default.
- **Bundled content:** read-only field articles, illustrations, icons and essential reference assets packaged inside the APK.
- **Build:** explicit static-asset staging into `www/`, then Capacitor sync/build. The current repository has no package.json or separate web build directory, so this packaging step is a required foundation rather than assuming an existing frontend build.
- **Platform scope:** Android only. Do not add iOS, Electron or desktop targets.

## Data model

One app-owned database, with versioned migrations and foreign-key enforcement:

- `tasks`
- `notes`
- `mission_logs`
- `readiness_records`
- `equipment`
- `trips`
- `bookmarks`
- `media_assets` (metadata, content hash, MIME type, size, category and relative private-file path)
- `app_settings`
- `schema_migrations`

Do not store large image/document binary payloads in SQLite. Store files in the app-private media directory and metadata/relationships in SQLite. Bundled reference media remains read-only in the APK; user-imported photos and documents are copied into app-private storage. Generate thumbnails for efficient browsing.

## Security and recovery

- Enable SQLCipher encryption; do not silently fall back to plaintext on Android.
- Generate a per-install database secret and protect it using Android Keystore-backed key management. Validate the exact plugin/key lifecycle before enabling production data migration.
- Backups must be authenticated and encrypted independently of the live database. Provide an explicit user-controlled export password or recovery mechanism; do not make the only recovery key inaccessible when an app is reinstalled.
- Never log database keys, backup passwords, note contents or private file paths.
- Explain clearly that uninstalling the app removes app-private data unless the user has exported a backup.
- Include third-party licence notices, including SQLCipher's required notice and any encryption/export compliance review before distribution.

## Migration and compatibility

The current web/PWA candidate and its IndexedDB stores are the source for migration. Migration must be additive and recoverable:

1. Detect existing legacy stores without changing them.
2. Export and validate each source dataset.
3. Import into a new SQLite schema inside a transaction.
4. Compare per-store record counts and stable content hashes.
5. Verify attachments/media references and bookmark targets.
6. Record a migration-complete marker only after all checks pass.
7. Keep the old stores untouched for at least one successful app upgrade and backup cycle; never auto-delete the source data.

The existing draft PR's Field Records IndexedDB database is a useful interim implementation, not the final Android storage layer. It must be migrated into SQLite without losing equipment, trips or bookmarks.

## App behaviour

- Launch directly to the app's native entry point; no website URL or browser chrome.
- Core functions, reference text, illustrations and user records work in airplane mode.
- Internet access is optional for external source links and deliberate update checks only.
- Use Android back navigation, status/navigation bar insets, share sheet and system file/photo picker where appropriate.
- Keep the existing HARCOM visual identity, but redesign navigation and screens for a native-feeling phone workflow rather than merely shrinking a website.
- Do not request broad storage permissions when the system picker can grant access to selected files.

## Build and acceptance gates

1. Reproducible local APK build from a clean checkout, without GitHub Actions.
2. APK installs and launches on the Galaxy S22.
3. First launch creates the encrypted database and private media folders.
4. CRUD and migrations pass automated tests, including interrupted migration and restore fault injection.
5. Import, view, rename, delete and backup/restore of photos and documents pass.
6. Airplane-mode test passes after installation.
7. Upgrade test preserves records and media across APK versions.
8. Backup recovery test passes after app-data reset/reinstall.
9. No plaintext fallback, secrets in logs, external website dependency or unexpected permissions.
10. Independent security/content review before release.

## Current status

This file records the approved architecture only. No Android project, APK, database migration or device acceptance is claimed complete. The existing web candidate remains separate and must not be merged or deployed as the finished Android application.
