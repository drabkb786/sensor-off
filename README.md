<div align="center">

<img src="docs/hero.svg" width="100%" alt="Call Guard — Minimal Android call controls">

[![Android](https://img.shields.io/badge/Android-9%E2%80%9317%20target-38D9A0?logo=android&labelColor=0B1019)](#compatibility)
[![Java](https://img.shields.io/badge/Java-17-38D9A0?labelColor=0B1019)](#build)
[![Android CI](https://github.com/drabkb786/sensor-off/actions/workflows/android.yml/badge.svg)](https://github.com/drabkb786/sensor-off/actions/workflows/android.yml)
[![Testing](https://img.shields.io/badge/Version-2.0%20test-FBBF24?labelColor=0B1019)](#compatibility)

[![Get APK](https://img.shields.io/badge/GET%20APK-GitHub%20Actions-38D9A0?style=for-the-badge&logo=android&labelColor=0B1019)](https://github.com/drabkb786/sensor-off/actions/workflows/android.yml)
[![Report a bug](https://img.shields.io/badge/REPORT-Bug-26364A?style=for-the-badge&logo=github)](https://github.com/drabkb786/sensor-off/issues)

**Minimal controls. No accounts. No internet.**

</div>

<img src="docs/interface.svg" width="100%" alt="Call Guard interface concept: speaker, sensors, restore and proximity test">

## Features

| Control | Function |
| --- | --- |
| Speaker | Requests a VoIP speaker route using the appropriate Android audio API. The calling app/system can override it. |
| Sensors | Optional, privileged SensorService pause and verified restore on supported firmware. Pauses all SensorService sensors, not proximity alone. |
| Proximity test | Live near/far reading, if available. |
| Restore all | Stops speaker requests and restores this app's own sensor restriction. |

## Download

Open the [latest successful Android CI run](https://github.com/drabkb786/sensor-off/actions/workflows/android.yml) and download the **CallGuard-v2.0-test** artifact while available (GitHub login required). Extract the APK and install. The old v1.0 APK remains in [apk/](apk/) as a legacy build.

CI uses a test signing key. It may differ from your installed APK. Restore all before uninstalling an older build or changing signing keys.

## Compatibility

Android 9–17 (API 28–37) is the intended runtime range; v2 compiles against API 36 and targets API 36. Installation and call behavior still require device verification. No claim of full Android 9–17 hardware testing is made.

- Android 9–11: legacy speaker API.
- Android 12+: communication device API.
- Android 13+: notification permission for recovery controls.
- Android 14+: typed foreground service.
- Android 17: compatibility target only; test on real devices.

Sensor pause requires explicit ADB DUMP permission and compatible system diagnostics. OEM builds may refuse it, and third-party apps cannot guarantee proximity or SIM/VoIP routing control.

## Setup

The normal speaker and proximity controls require no PC. For optional sensor pause, use a trusted computer with USB debugging enabled and run:

```sh
adb shell pm grant com.ayaz.callguard android.permission.DUMP
```

If permission or state verification fails, the app cannot safely pause sensors. Restore before uninstalling. If recovery is unavailable, restart the phone; boot reapplication is disabled in v2. See [recovery details](docs/RECOVERY.md).

## Build

Java 17, Android SDK 36, Gradle 8.13.

```sh
gradle assembleDebug
```

The build produces a debug APK. No signing keys are stored in this repository.

## Privacy

No network, microphone, camera, contacts, overlay or accessibility permission. SensorService diagnostics are only used locally for fixed commands and state verification. No raw dumps are persisted or uploaded.

## Status

Public testing version. Build checks and device behavior are separate. Report the Android version, phone model and exact issue when testing.
