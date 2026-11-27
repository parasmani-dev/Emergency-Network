# ![Emergency Network](docs/design/readme-hero.svg)

**Stay coordinated when internet access drops.** Emergency Network lets nearby Android phones exchange signed emergency reports over Bluetooth or local Wi-Fi. Consenting Bluetooth peers can share live positions directly from the app.

**[⬇ Download Android APK](https://github.com/parasmani-dev/Emergency-Network/releases/download/v0.27.0/Emergency-Network-v0.27.0-android-test.apk)** · [Release notes](https://github.com/parasmani-dev/Emergency-Network/releases/tag/v0.27.0) · [Quick start](#try-it-on-your-phones) · [Build from source](#build-from-source)

Android 8.0+ · 64-bit ARM phones · Debug-signed research build

## Map and Radar screenshots

<p align="center">
  <a href="docs/qa/images/android-v027-three-emulators-map.png"><img src="docs/qa/images/android-v027-three-emulators-map.png" width="42%" alt="Live Map shows Phone A and two numbered GPS pins near India Gate"></a>
  <a href="docs/qa/images/android-v027-three-emulators-radar.png"><img src="docs/qa/images/android-v027-three-emulators-radar.png" width="42%" alt="Radar shows Demo Phone B and Demo Phone C directly connected over Bluetooth"></a>
</p>

In the three-emulator test, Phone A showed both peers at once. Their pins moved when their simulated GPS positions changed near India Gate. The Android build passed **126 JVM tests**. Physical-phone GPS and radio performance still need device testing. [Map and Radar test guide](docs/HUB-AND-RADAR-V015.md)

## Try it on your phones

1. **Install** the APK on each 64-bit Android phone and open Emergency Network. [Download v0.27.0](https://github.com/parasmani-dev/Emergency-Network/releases/download/v0.27.0/Emergency-Network-v0.27.0-android-test.apk)
2. **Pair** from **Requests → Pair a nearby phone**. On one phone choose **Make this phone visible**. On the other choose **Find nearby phones**, then approve the prompts.
3. **Confirm the link** in **Radar**. It lists directly connected devices over Bluetooth or local Wi-Fi.
4. **Open Map** and choose **Invite to live sharing**. On the receiving phone choose **Review invitation → Agree and share**. Repeat for each peer you want to see. **Show streets** loads OpenStreetMap tiles when internet is available.

Use fictional reports and test locations. Either person can end a live session, and the app shows the age and reported accuracy of received positions. [Connection guide](docs/EASY-CONNECT.md) · [Live sharing guide](docs/HUB-AND-RADAR-V015.md)

## What you can do

| In the app | What it gives you |
| --- | --- |
| **Requests** | Send a signed request, see receipt status, and record explicit acceptance, confirmed arrival, and the outcome. |
| **Map** | See your position and live fixes from consenting Bluetooth peers. The offline view can plot positions when street tiles are unavailable. |
| **Radar** | See direct connections and nearby scan results. The diagram represents connections, while Map plots the GPS positions. |
| **Census and Hazards** | Record anonymous triage tags and share hazard observations with their reported time, location, and accuracy. |
| **Command** | Review advisories from locally approved keys and export a CAP-compatible ledger. |

The report parser preserves the original wording and uses phrase rules for **English, Hindi, and Hinglish**. Delivery receipts confirm storage. People confirm acceptance, arrival, and outcomes. [Report protocol](docs/protocol.md) · [Casualty census](docs/MCI-TRIAGE.md) · [Hazards and routes](docs/HAZARDS-AND-ROUTES.md)

## How it’s built

The native Android interface uses **Kotlin**. A **Rust** core handles local event validation, storage, and policy checks through JNI. Nearby peers exchange signed events over Bluetooth Classic or encrypted local Wi-Fi. Each phone keeps its own journal, and the app can exchange reports without a central server or account. [Android integration](docs/build/ANDROID-INTEGRATION.md) · [Transport framing](docs/TRANSPORT-FRAMING.md)

```mermaid
flowchart LR
    A["Android app"] --> B["Rust core"]
    B --> C["Local journal"]
    A <-->|"Bluetooth or local Wi-Fi"| D["Nearby phone"]
```

## Build from source

Use **Rust 1.96.0**, **Python 3.12+**, **JDK 24**, **Android SDK 34**, **Build Tools 36.1.0**, and **NDK 28.2.13676358**. Open `android/` in Android Studio and set `JAVA_HOME` and `ANDROID_HOME` for command-line builds.

From the repository root, build the ARM64 and x86_64 JNI libraries.

```shell
rustup target add --toolchain 1.96.0 aarch64-linux-android x86_64-linux-android
python scripts/build_native.py --ndk "path/to/ndk/28.2.13676358"
```

From `android/`, build and run the JVM checks.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest
```

On Linux, use `./gradlew` with the same tasks. The installable APK is `android/app/build/outputs/apk/debug/app-debug.apk`. [Build and device-check instructions](docs/PHONE-CHECKLIST.md)

<details>
<summary>Host checks and transport demo</summary>

From the repository root.

```shell
python -m pip install -r integration/contract-audit/requirements.txt
python scripts/check_all.py
cargo +1.96.0 run --locked --manifest-path transport/Cargo.toml
```

The transport demo reconstructs 1,600 bytes from eight reversed frames. The framing profile caps messages at 2,048 bytes and frames at 250 bytes. [Framing contract](docs/TRANSPORT-FRAMING.md)

</details>

## Research notes

- **Documentation** · [Project docs](docs/), [QA evidence](docs/qa/), and [implementation plan](docs/IMPLEMENTATION-PLAN.md)
- **Team workflow** · [Ownership](docs/CURRENT-OWNERSHIP.md) and [project handoffs](https://github.com/parasmani-dev/Emergency-Network/issues/3)
- **Upstream research** · [Pinned candidate sources](upstream-manifest.json)

Emergency Network is a **research prototype**. Priorities include physical-device testing, disconnected-group reconciliation, and disclosure controls for relayed data. Repository-wide licensing is pending. Individual crate and upstream licenses apply to their respective components.
