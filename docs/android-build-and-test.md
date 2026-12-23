# Native Android build and test

## Project state

The standalone Android project is under `app/` on branch `native/android-standalone`. It is a native Kotlin/Jetpack Compose application, not a WebView wrapper.

Implemented starter modules:
- Native launcher activity, HARCOM graphite/orange palette and adaptive launcher icon.
- Room database with equipment, trips, notes, tasks, mission logs, bookmarks and media metadata entities.
- Equipment add/list/delete flow.
- Trip add/list flow.
- Notes add/list flow.
- Searchable offline library using the existing 48 UK-first articles, 18 categories and 48 source records bundled into Android assets.
- Seven original SVG field illustrations copied into APK assets; inline rendering inside article screens remains pending.
- Private photo/document import using Android's system document picker; selected files are copied to app-private `filesDir/media`, hashed with SHA-256 and indexed in Room.
- Media list, image previews for imported raster images and delete flow.

## Build

Open the repository in Android Studio and select the `native/android-standalone` branch. Open the repository root as a Gradle project and allow Gradle sync to complete.

The project currently has no Gradle wrapper JAR or checked-in wrapper scripts. Use Android Studio's Gradle integration with a compatible installed Gradle distribution, or generate and verify a wrapper before using:

```bash
./gradlew :app:assembleDebug
```

Expected APK output after a successful build:

```
app/build/outputs/apk/debug/app-debug.apk
```

**No APK has yet been built.**

## Verification status

- **Committed:** Android Gradle project files, launcher manifest, Room entities/DAO/database, initial Compose screens, searchable offline article library, bundled reference JSON and seven SVG illustration assets, private media import and raster image previews.
- **Static checks:** bundled JSON parses successfully; it contains 48 articles, 18 categories and 48 source records. MainActivity and database source delimiters are balanced. This is not a Kotlin compilation.
- **Not yet verified:** Gradle sync, Kotlin compilation, Room KAPT code generation, APK assembly, emulator tests and physical Samsung Galaxy S22 installation.
- **Not yet implemented:** production database encryption, encrypted backup/restore, migration importer from PWA IndexedDB exports, inline rendering of bundled SVG illustrations, generated thumbnails, readiness UI, mission log UI, bookmark UI and full content parity.
- **Important:** the initial Room database currently uses platform SQLite without SQLCipher. Do not enter sensitive information into this alpha build. Encryption and recovery must be proven before migration of real personal data.

## Acceptance gates

1. Build debug APK from a clean checkout.
2. Install and launch on Android emulator and Samsung Galaxy S22.
3. Verify CRUD persistence after force-stop and restart.
4. Import image, PDF and text file; verify file hash and private storage location.
5. Test large file limits, duplicate names, low storage and interrupted imports.
6. Add schema migrations and migration tests before shipping any schema update.
7. Implement and test authenticated encrypted backup and restore.
8. Implement explicit PWA export/import migration and compare record counts/hashes.
9. Test airplane mode and app upgrade.
10. Complete independent security and content review.
