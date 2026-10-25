> Historical Antigravity baseline. The later integrated build, fixes and actual emulator checks are documented in [ANDROID-INTEGRATION.md](ANDROID-INTEGRATION.md) and [the phone checklist](../PHONE-CHECKLIST.md).

# Android Milestone A — Minimal Reproducible Android Application

Status: IMPLEMENTED & VERIFIED (Milestone A)  
Branch: `android/milestone-a`  
Owner: Antigravity  
Reviewer: Codex (`team/platform`)

---

## 1. Overview & Objective

Milestone A establishes a minimal, clean, reproducible Android application in `android/` adhering to the following core constraints:
1. **Offline & Self-Contained**: 0 operational server, cloud, or remote account requirements. No internet permission in `AndroidManifest.xml`.
2. **Protocol Invariant Visibility**:
   - **INV-01**: Conscious human acceptance flag (`humanConfirmedConsent: Boolean`) strictly distinguished from transport radio packet receipts (`deliveryAckReceived: Boolean`).
   - **INV-03**: Protected physical arrival status (`arrivalProtected: Boolean`) preventing silent remote cancellation.
   - **INV-04**: Unresponsiveness / silence treated as `UNKNOWN`, not safe or resolved.
   - **INV-05**: Preserved verbatim raw message text across English, Hindi, and Hinglish.
3. **Multilingual Support**: Fully localized in English (`values/strings.xml`) and Hindi (`values-hi/strings.xml`), with mixed code-mixed Hinglish incident inputs.
4. **Reproducible APK Build**: Built via Gradle wrapper targeting installed local SDK platforms (`android-34`) with complete SHA-256 hash and build command recording.

---

## 2. Directory Structure (`android/`)

```
android/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/org/emergencynetwork/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── model/Incident.kt
│       │   │   ├── data/IncidentRepository.kt
│       │   │   └── ui/IncidentAdapter.kt
│       │   └── res/
│       │       ├── drawable/
│       │       │   ├── bg_badge_status.xml
│       │       │   ├── bg_badge_urgency.xml
│       │       │   └── ic_launcher.xml
│       │       ├── layout/
│       │       │   ├── activity_main.xml
│       │       │   └── item_incident.xml
│       │       └── values/
│       │           ├── colors.xml
│       │           ├── strings.xml
│       │           └── themes.xml
│       │       └── values-hi/
│       │           └── strings.xml
│       └── test/java/org/emergencynetwork/app/
│           └── IncidentRepositoryTest.kt
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
└── gradle/
    ├── libs.versions.toml
    └── wrapper/
        ├── gradle-wrapper.jar
        └── gradle-wrapper.properties
```

---

## 3. Toolchain Environment & Build Commands

- **Host OS**: Windows 11 (amd64)
- **Java Home**: `C:\Program Files\Android\Android Studio1\jbr` (OpenJDK 25.0.3)
- **Android SDK**: `C:\Users\paras\AppData\Local\Android\Sdk`
- **Installed Platform**: `android-34` (Android 14)
- **Build Tools**: `36.1.0`
- **Gradle Version**: `Gradle 9.4.1` (wrapper distribution SHA-256 verified)
- **Android Gradle Plugin (AGP)**: `9.2.1`

### Execution Commands

```powershell
# 1. Environment configuration
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio1\jbr"
$env:ANDROID_HOME = "C:\Users\paras\AppData\Local\Android\Sdk"
cd android

# 2. Run unit tests
.\gradlew.bat test
# Result: BUILD SUCCESSFUL in 20s (5/5 unit tests passed)

# 3. Assemble Debug APK
.\gradlew.bat assembleDebug
# Result: BUILD SUCCESSFUL in 36s
```

---

## 4. Build Evidence & Verification

- **Generated Artifact**: `android/app/build/outputs/apk/debug/app-debug.apk`
- **Package Name**: `org.emergencynetwork.app.debug`
- **Size**: 5,903,279 bytes (~5.9 MB)
- **SHA-256 Hash**:
  ```
  E1B2F5A00FCF0200F7507E8B4A7A02194B09CF6004B2BB121772319B713A0ADB
  ```
- **Unit Test Results (`testDebugUnitTest`)**:
  - `testInitialSeedIncidentsLoaded`: PASSED
  - `testExplicitHumanAcceptanceInvariant_INV01`: PASSED
  - `testDeclineLeavesIncidentOpen`: PASSED
  - `testProtectedArrivalInvariant_INV03`: PASSED
  - `testMultilingualMessagePreservation`: PASSED

---

## 5. Status of Emulator / Device Launch & Transport

- **Physical / Virtual Device Launch**: `UNVERIFIED` (checked `adb devices` and `emulator -list-avds`; no active hardware device or pre-configured AVD is available on the build host).
- **Radio Transport & JNI Domain**: `MOCKED / SEPARATED`. Milestone A implements the UI, model, repository, and invariant checks with a mock radio broadcast adapter. Real JNI/UniFFI domain integration will be delivered in Milestone B, and real BLE transport framing in Milestone D.
