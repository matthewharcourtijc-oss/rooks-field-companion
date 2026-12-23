# Native Android build and test

## Project state

The standalone Android project is under `app/` on branch `native/android-standalone`. It is a new native Kotlin/Jetpack Compose application, not a WebView wrapper.

Implemented starter modules:
- Native launcher activity and HARCOM dark/orange navigation.
- Room database with equipment, trips, notes, tasks, mission logs, bookmarks and media metadata entities.
- Equipment add/list/delete flow.
- Trip add/list flow.
- Notes add/list flow.
- Private photo/document import using Android's system document picker; selected files are copied to app-private `filesDir/media`, hashed with SHA-256, and indexed in Room.
- Media list and delete flow.

## Build

Open the repository in Android Studio and select the `native/android-standalone` branch. Open the repository root as a Gradle project and allow Gradle sync to complete. Build the debug APK with:

```bash
./gradlew :app:assembleDebug
```

The expected APK output, after a successful build, is:

```
app/build/outputs/apk/debug/app-debug.apk
```

The repository currently does not include a Gradle wrapper JAR. Generate/verify the wrapper from an installed compatible Gradle distribution in Android Studio before relying on the command above. No APK has yet been built.

## Verification status

- **Committed:** Android Gradle project files, launcher manifest, Room entities/DAO/database, initial Compose screens and private media import.
- **Not yet verified:** Gradle sync, Kotlin compilation, Room KAPT code generation, APK assembly, emulator tests and physical Samsung Galaxy S22 installation.
- **Not yet implemented:** production encryption, encrypted backup/restore, migration importer from PWA IndexedDB exports, full offline knowledge article/illustration bundle, media thumbnails/previews, readiness UI, mission log UI, bookmark UI, and content parity.
- **Important:** the initial Room database currently uses the platform SQLite implementation without SQLCipher. Do not enter sensitive information into this alpha build. Encryption and recovery must be proven before migration of real personal data.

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
