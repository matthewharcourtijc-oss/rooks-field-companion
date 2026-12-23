# Android standalone application — architecture decision

**Status:** Native Android project foundation committed; build, security and device acceptance pending.  
**Target:** Android OS only. First acceptance device: Samsung Galaxy S22.  
**Distribution:** Signed APK for direct installation initially; Play distribution is a separate future decision.

## Decision

Build Field Companion as a **native Android application in Kotlin**, using Jetpack Compose for the interface and Room over SQLite for persistent structured data. Do not ship the current static website inside a WebView as the finished product.

The existing web/PWA remains a reference implementation during the rewrite. Its content, workflows, visual identity and data model inform the native app, but the Android app must have its own native screens, database, media handling and lifecycle. It must launch directly from its app icon and operate without a hosted website, browser, service worker or network connection.

## Selected foundations

- **Language / platform:** Kotlin, Android SDK and standard Gradle project.
- **UI:** Jetpack Compose with Material 3 components, adapted to HARCOM's graphite, steel and orange identity.
- **Database:** AndroidX Room over SQLite, with explicit schema versions, migrations, foreign keys and DAO-level query boundaries.
- **Media:** app-private internal files for imported photos, diagrams and documents; database stores metadata and relative paths, not large binary payloads.
- **Bundled content:** read-only field articles, illustrations, icons and essential reference assets packaged as Android resources/assets.
- **Preferences:** DataStore for non-sensitive app preferences; structured operational records stay in Room.
- **Secrets:** Android Keystore-backed key management. Database and backup encryption must be selected and proven in a small build spike before sensitive-data migration.
- **Platform scope:** Android only. Do not add iOS, Electron or desktop targets.

## Data model

One app-owned Room database, with versioned migrations and foreign-key enforcement:

- `tasks`
- `notes`
- `mission_logs`
- `readiness_records`
- `equipment`
- `trips`
- `bookmarks`
- `media_assets` (metadata, content hash, MIME type, size, category and relative private-file path)
- `app_settings` only for structured settings that need relational integrity; ordinary preferences belong in DataStore.

Do not store large image/document binary payloads in SQLite. Store files in the app-private media directory and metadata/relationships in Room. Bundled reference media remains read-only in the APK; user-imported photos and documents are copied into app-private storage. Generate thumbnails for efficient browsing.

## Security and recovery

- SQLCipher for Android 4.22.0 is wired into Room 2 through `SupportOpenHelperFactory`; a random database key is wrapped by an AES-GCM key held in Android Keystore. Runtime proof and encrypted backup/restore tests remain mandatory.
- No silent fallback to plaintext if encryption is enabled for a release.
- Backups must be authenticated and encrypted independently of the live database. Provide an explicit user-controlled export password or recovery mechanism; do not make the only recovery key inaccessible after reinstall.
- Never log database keys, backup passwords, note contents or private file paths.
- Explain clearly that uninstalling the app removes app-private data unless the user has exported a backup.
- Include third-party licence notices and review encryption/export obligations before distribution.

## Migration and compatibility

The current web/PWA candidate and its IndexedDB stores are the source for migration. A native app cannot simply reach into the browser's origin storage as if it were its own Room database. Migration therefore needs an explicit, verifiable hand-off:

1. Add a versioned export format to the existing PWA for Tasks, Notes, Mission Logs, Readiness, Equipment, Trips and Bookmarks.
2. Let the native app import that export through Android's system document picker.
3. Validate schema, record limits, dates, IDs, relationships and attachment hashes before writing.
4. Import into Room in a transaction and copy media into app-private storage.
5. Compare per-store record counts and stable content hashes; report rejected or skipped records.
6. Keep the original PWA and its browser data untouched until the native import and a separate backup have both been verified.
7. Provide a documented rollback/re-import path; never auto-delete the old data.

The draft branch's Field Records IndexedDB store is an interim source format, not the final Android storage layer. Its equipment, trips and bookmarks must be included in migration.

## App behaviour

- Launch directly to native Android screens; no website URL, browser chrome or WebView dependency.
- Core functions, reference text, illustrations and user records work in airplane mode.
- Internet access is optional for external source links and deliberate update checks only.
- Use Android back navigation, edge-to-edge insets, share sheet and system photo/document picker where appropriate.
- Keep the HARCOM visual identity, but redesign navigation and screens for a native phone workflow.
- Do not request broad storage permissions when the system picker can grant access to selected files.

## Build and acceptance gates

1. Reproducible local debug and release APK builds from a clean checkout, without GitHub Actions.
2. APK installs and launches on the Galaxy S22.
3. First launch creates the database and private media folders.
4. CRUD and Room migrations pass automated tests, including interrupted migration and restore fault injection.
5. Import, view, rename, delete and backup/restore of photos and documents pass.
6. Airplane-mode test passes after installation.
7. Upgrade test preserves records and media across APK versions.
8. Backup recovery test passes after app-data reset/reinstall.
9. No secrets in logs, external website dependency or unexpected permissions.
10. Independent security/content review before release.

## Current status

The native Android project foundation now exists under `app/`, including a Room v2 database with a readiness-record migration, initial Compose screens, a searchable bundled article library, bounded atomic private media import, SQLCipher integration and Keystore-wrapped database key management. No successful Gradle build, APK, encryption runtime proof, encrypted backup/restore, PWA data migration or device acceptance is claimed complete. The existing web candidate remains separate and must not be merged or deployed as the finished Android application.
