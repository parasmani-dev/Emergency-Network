# Candidate foundation requirements

Evidence: local source checkout of jeiel85/disaster-mesh at b747542190d91343a2f3d7f305aae336103db21c. Requirements below are declarations in inspected source, not successful builds or proof that the dependencies can currently be downloaded.

| Requirement | Declared value | Source path |
|---|---|---|
| Rust | 1.96.0, edition 2024 | rust-toolchain.toml; Cargo.toml |
| Rust Android targets | aarch64, armv7, i686, x86_64 | rust-toolchain.toml |
| Gradle wrapper | 9.4.1 with SHA-256 declaration | apps/android/gradle/wrapper/gradle-wrapper.properties |
| Android Gradle Plugin | 9.2.1 | apps/android/gradle/libs.versions.toml |
| Kotlin | 2.4.0 | apps/android/gradle/libs.versions.toml |
| CI JDK | Temurin 17 | .github/workflows/android.yml |
| Java source/target | 17 | apps/android/app/build.gradle.kts |
| compileSdk | 37 | apps/android/app/build.gradle.kts |
| minSdk / targetSdk | 26 / 36 | apps/android/app/build.gradle.kts |
| CI SDK package | platforms;android-37.0 plus android-36 | .github/workflows/android.yml |
| CI build tools | 36.0.0 | .github/workflows/android.yml |
| CI NDK | 28.2.13676358 | .github/workflows/android.yml |
| cargo-ndk | 4.1.2 | .github/workflows/android.yml |
| UniFFI | 0.31.2 | Cargo.toml |
| Root license | Apache-2.0 text inspected | LICENSE |

## Important integration facts

- The Android core-bridge Gradle task invokes cargo ndk and builds four ABIs. A working Java/Gradle setup alone is not sufficient to build the APK.
- The candidate root workspace has nine Rust crates, including codec, crypto, routing, store, engine, simulator and FFI.
- A debug variant called devDebug is enabled. offlineRelease and fieldTestRelease are the release flavors enabled by source.
- Declared API package naming and actual sdkmanager availability must be verified, not inferred from this table.
- Toolchain compatibility and transitive licenses are not yet established. The root Apache license alone is not a complete dependency audit.

## Current build gate

UNVERIFIED. No cargo build, cargo test or Gradle APK build has succeeded here. Missing verified Rust/JDK tooling and the API 37 platform prevent claiming a reproducible baseline. Phase 1 can continue with logical events and provisional size/clock assumptions.

## Intended commands once provisioning is verified

These commands are proposed, not recorded successes:

```powershell
# From third_party/disaster-mesh:
cargo build --locked --workspace
cargo test --locked --workspace

# From third_party/disaster-mesh/apps/android:
.\gradlew.bat --no-daemon :app:assembleDevDebug
```

Do not change pins simply to suppress a build error; record the failure and make a reviewed compatibility decision.
