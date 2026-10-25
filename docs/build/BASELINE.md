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
