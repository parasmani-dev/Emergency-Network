# Phase 0 build baseline

Status: investigation started. No successful core or APK build recorded yet.

## Observed on 25 October 2026

- Shared remote was reachable through Git and had no advertised HEAD/commits before scaffold creation.
- Git command is available.
- Java/Python/Node commands resolve, but that does not establish a usable JDK or versions.
- rustc/cargo/javac/adb did not resolve through the initial PATH check.
- A local Android SDK directory exists and contains platform-tools/adb.exe. Its functionality/device access is not yet tested.
- The Java directory inspected contains a Java 8 runtime; no JDK compiler was established.
- The initial PATH java -version invocation did not return during the observation window and was interrupted. No version result is claimed.
- Rust default user-bin paths inspected were absent. Other installation locations remain possible.
- Explicit SDK adb.exe invocation succeeded: Android Debug Bridge 1.0.41, package version 37.0.0-14910828. No device enumeration or radio test performed.
- Installed platform directories observed: android-30, android-34, android-36.1. No API 37 platform directory observed.
- Installed build-tools directories observed: 30.0.3, 34.0.0, 36.1.0, 37.0.0.
- Candidate DisasterMesh cloned and checked out at the manifest SHA. No upstream AGENTS.md was found by the tracked-file search at that pin. Its source checkout is ignored, not vendored or modified.

## Next checks

1. Fetch the exact candidate pin and inspect applicable upstream instructions/manifests.
2. Identify required Rust/JDK/Gradle/SDK/NDK versions from source.
3. Probe actual SDK packages and tools using explicit paths.
4. Provision missing project toolchains if authorized and possible.
5. Record exact core build/test and Android APK build commands/results.
6. Do not mark Phase 0 complete until reproducible core and APK builds succeed.

Phase 1 can draft platform-neutral logical events while these checks run. Its numeric bounds/wire encoding remain provisional.

## Update: executable platform bootstrap

- Official Rust installer and compiler archive were checked against SHA-256 files retrieved from the official distribution endpoint. An initial in-memory checksum comparison failed; no installer was executed until a file-based comparison succeeded.
- Rust 1.96.0 GNU Windows is now installed in ignored project-local cache without changing system PATH. Compiler reports 1.96.0 (ac68faa20 2026-05-25).
- The new platform core and simulator compile, pass 19 tests (10 core + 9 simulator), and pass rustfmt/Clippy checks. This does not verify the upstream candidate or Android.
- A Temurin JDK was found outside PATH under the user's .jdks directory. Explicit java/javac version commands succeeded with 24.0.2. The candidate CI declares JDK 17; exact upstream Android reproduction is not established.
- Pinned upstream cargo test --locked --workspace was attempted. Dependency retrieval succeeded, but the host build failed with exit 101: dlltool.exe was not found by dependency compilation. Adding the bundled self-contained tools to process PATH located dlltool, but it then failed creating Windows import libraries with a CreateProcess diagnostic. A complete compatible native GNU toolchain or a verified alternate build environment is still required; no source pin was changed.
- Android API 37 platform/JDK 17/NDK reproduction and an APK build remain unverified. Phase 0 is not complete.
