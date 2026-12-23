# Room schema snapshots

Room schema export is configured in `app/build.gradle.kts` to write versioned JSON snapshots here during a successful KAPT build. No schema JSON is committed yet because Gradle/Room code generation has not been run in a verified Android build environment. Generate and commit the v1 and v2 schema snapshots before treating the migration test gate as passed.
