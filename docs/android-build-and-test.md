# Native Android build and test

## Project state

The standalone Android project is on branch `native/android-app` and is proposed in draft PR #31. It is a native Kotlin/Jetpack Compose application, not a WebView wrapper.

## Implemented foundation

- Native launcher activity, HARCOM graphite/orange palette and adaptive launcher icon.
- Room database with equipment, trips, notes, tasks, mission logs, readiness records, bookmarks and media metadata.
- Room schema export configured under `app/schemas`.
- SQLCipher for Android 4.22.0 is wired into Room 2 through `SupportOpenHelperFactory`.
- A random 256-bit database key is wrapped with AES-GCM using a non-exportable Android Keystore key; the wrapped key is stored in `noBackupFilesDir`.
- Android Auto Backup is disabled so an unencrypted database cannot be restored without its protected key.
- Explicit Room 1-to-2 migration adding readiness records.
- Native Equipment, Trips and Notes screens; Records screen for task checklists, mission logs and readiness checks; Library supports saved-article bookmarks and a saved-only filter. The bottom bar keeps four primary destinations and groups Trips, Notes and Media under More to avoid squeezing seven tabs onto a phone. The Records screen renders at most the newest 100 tasks, logs and readiness checks at once so large imports do not compose thousands of rows.
- PWA standard-JSON backup importer for existing tasks, notes and mission logs. It validates file size, record counts, IDs, text and timestamps before showing a confirmation dialog; imports are transactional and matching imported IDs are skipped rather than overwritten.
- Searchable offline library using 48 UK-first articles, 18 categories and 48 source records bundled into Android assets; users can save/remove bookmarks and filter to saved articles.
- Seven original SVG field illustrations copied into APK assets; article details render the bundled diagrams through AndroidSVG 1.4 (Apache-2.0), without a WebView or external resource loading. The upstream Apache licence text is included in `app/src/main/assets/third-party/ANDROIDSVG-LICENSE.txt`.
- Private photo/document import using Android's system document picker.
- Imports are capped at 25 MB, streamed into a temporary file, SHA-256 hashed, synced and renamed into place before Room metadata is saved.
- Failed imports and failed metadata writes remove their partial/final files; the media screen reconciles orphaned/missing records on open.
- Image previews are decoded at bounded resolution to reduce memory pressure.
- Media list, bounded raster-image previews, first-page PDF previews and capped plain-text previews; PDF/text can also be opened externally through Android's document handlers.
- Media files can be opened by compatible Android apps through a non-exported FileProvider scoped only to `files/media/`; the app verifies file size and SHA-256 before granting read access.
- Media deletion canonicalises and confines the target path to the private media directory; instrumentation coverage checks tampering and path traversal rejection.
- Media preview bitmaps are released when their list item leaves composition.

## Build

Open the repository root in Android Studio, check out `native/android-app`, and allow Gradle sync to complete.

The project currently has no checked-in Gradle wrapper scripts or wrapper JAR. The build is pinned to Android Gradle Plugin 8.11.1 with Kotlin Gradle Plugin 2.2.21; Kotlin's published compatibility table lists AGP 8.11.1 as the upper fully supported AGP for Kotlin 2.2.21. Use Gradle 8.13 (the minimum for AGP 8.11.x) and JDK 17. Android Studio's Gradle JDK must also be set to JDK 17 or newer. Generate and verify the standard Gradle wrapper before relying on command-line builds:

```bash
./gradlew :app:assembleDebug
```

Expected APK output after a successful build:

```
app/build/outputs/apk/debug/app-debug.apk
```

**No APK has yet been built.** The current development environment has not provided a verified Android SDK/Gradle build, so compilation and Room code generation remain unverified. The toolchain pin is a compatibility correction based on the published Kotlin/Android/Gradle compatibility tables; it is not a substitute for a real build.

## Backup and recovery design gate\n\nThe architecture and failure model are recorded in `docs/android-encrypted-backup-architecture.md`. This is design documentation only: no native encrypted backup/restore implementation exists yet. The design explicitly blocks implementation until the pinned SQLCipher snapshot API and Android-compatible KDF are verified on a real local build.\n\n## Verification status

- **Committed:** native project foundation, Room v2 source, readiness entity/DAO, explicit 1-to-2 migration, schema export configuration, SQLCipher Room integration, Keystore-wrapped database key manager, instrumentation tests for isolated encrypted Room access (including close/reopen persistence), PWA import validation, offline SVG parsing/rendering and private-media integrity/path-confinement, bounded PDF rendering and capped text preview, Compose screens for equipment/trips/notes/tasks/mission logs/readiness, saved-article bookmarks, bundled offline library and illustrations, bounded atomic media import, orphan reconciliation, downsampled previews, verified FileProvider open flow, path-confined deletion and AndroidSVG rendering source.
- **Static checks only:** bundled JSON was parsed previously (48 articles, 18 categories, 48 source records); the malformed escaped import separators in the initial activity source have been repaired.
- **Not yet verified:** Gradle sync, Kotlin compilation, Room KAPT code generation, schema JSON generation, execution of instrumentation tests, APK assembly, emulator tests and physical Samsung Galaxy S22 installation.
- **Implemented but not yet verified:** SQLCipher database encryption and Keystore-wrapped key management. The instrumentation test checks the encrypted file header and a close/reopen persistence cycle, but has not been run.
- **Not yet implemented:** native encrypted backup/restore and thumbnail generation. SVG rendering, media FileProvider opening, bounded PDF preview and capped text preview are wired in source but have not been compiled or run on an Android device. PWA standard-JSON import is implemented for tasks, notes and mission logs only; it does not migrate kit, trips, bookmarks, readiness records or media.
- **Important:** encryption is now wired in source but has not passed a real Android build or runtime verification. Do not enter sensitive information into this alpha until encrypted-file inspection, key-loss handling and recovery tests pass.

## Acceptance gates

1. Build debug APK from a clean checkout.
2. Install and launch on emulator and Samsung Galaxy S22.
3. Verify CRUD persistence after force-stop and restart.
4. Verify Room v1-to-v2 migration against an exported v1 schema and test database.
5. Import image, PDF and text file; verify hash and private storage location. Confirm compatible external viewers can read FileProvider URIs; verify tampered files are refused, traversal paths cannot be opened or deleted, PDF previews render only the first bounded page, and text previews obey their read cap.
6. Test over-limit files, duplicate names, low storage and interrupted imports.
7. Implement the architecture in `docs/android-encrypted-backup-architecture.md`; prove authenticated encrypted backup, fresh-device recovery, crash-safe restore journaling and rollback under injected failures. The snapshot investigation must use SQLCipher's documented `sqlcipher_export()` route, not SQLite's unsupported backup API for encrypted databases.
8. Test PWA standard-JSON import with valid, malformed, duplicate-ID, oversized and interrupted cases; compare record counts and source IDs. Confirm the original PWA data remains untouched.
9. Test airplane mode and app upgrade.
10. Complete independent security and content review.
