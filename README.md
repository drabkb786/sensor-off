# Call Guard — OPPO A15

An experimental call-screen workaround for OPPO A15 CPH2185, ColorOS 7.2,
Android 10. Version **1.0-test** · Package `com.ayaz.callguard`.

## Download APK

### [Download CallGuard-A15-v1.0-test.apk](https://github.com/drabkb786/sensor-off/raw/refs/heads/main/apk/CallGuard-A15-v1.0-test.apk)

Phone par upar wala link kholo, APK download karke install karo. Sensor mode
ke liye neeche diya gaya one-time PC setup bhi zaroori hai.

- [View APK in the repository](apk/CallGuard-A15-v1.0-test.apk)
- [Download Windows setup helper](https://github.com/drabkb786/sensor-off/raw/refs/heads/main/Enable-Sensor-Mode.cmd)
- [Validation record](VALIDATION.md) · [Build information](BUILD-INFO.json) · [APK checksum](apk/SHA256SUMS)

**Test build:** compilation, APK signature, manifest and sensor-state parser
checks passed. Screen, audio and sensor recovery on the target phone remain
unverified. A reported ColorOS ADB permission-grant error is documented below.
This app does **not** fake a wired headset or permanently disable only the
proximity sensor. Sensor pause affects **all SensorService sensors**.

APK size: **45,608 bytes**. SHA-256:

```text
7d1086bbcf8088a8c3320341f7a433009020a96bacde88b312694272633202e5
```

## What is in the app

| Control | What it does | Limit |
| --- | --- | --- |
| Speaker mode | Requests loudspeaker routing before/during a VoIP call. | WhatsApp or ColorOS may override it. It does not emulate a plugged-in headset. SIM-call routing is not forced. |
| Sensor pause | Tries Android 10 SensorService's restricted mode after a one-time ADB grant. | Pauses **all SensorService sensors**, including proximity, light, rotation and motion. It is not a proximity-only switch. ColorOS may block it. |
| Restore sensors / Restore all | Verifies and clears this app's own restriction. Restore all also stops speaker mode and disables boot resume. | It refuses to overwrite an unknown restriction from another tool. |
| Restart resume | Optionally tries to apply sensor pause after a reboot. | OFF by default; needs OEM auto-start support. This is software reapplication, not a permanent hardware change. |
| Proximity reading | Reads the proximity sensor for ten seconds. | Diagnostic only; no recalibration or repair. |

No Device Admin, root, Shizuku, overlay, accessibility service, microphone,
camera, contacts, storage or Internet permission is requested. The optional
`DUMP` development permission can access system diagnostic data; this app
only invokes fixed SensorService commands and does not upload or save raw
system dumps.

## Pehla test — phone par

1. `CallGuard-A15-v1.0-test.apk` install karo. Agar installer kahe to apne
   file manager/browser ke liye install permission allow karo.
2. Quick Settings ka **Sensors Off OFF** rakho. Is Android developer tile
   se microphone mute ho sakta hai; app ka sensor mode alag command hai.
3. App mein **Start speaker mode** dabao, phir WhatsApp voice call lagao.
   Speaker par call sab ko sunai de sakti hai.
4. Screen, incoming awaaz aur apni microphone awaaz teenon check karo.
   Sirf app ka “speaker ON” status success ka proof nahi hai.
5. **Stop speaker mode** dabao. Agar screen ab bhi black ho, tumhari tested
   wired handsfree laga kar call end karo; phir sensor mode try karo.

## Sensor mode — PC se sirf ek dafa setup

1. Pehle APK install karna zaroori hai.
2. PC par Google's [SDK Platform Tools](https://developer.android.com/tools/releases/platform-tools)
   ka Windows download extract karo. Android Studio ki zarurat nahi.
3. Phone ke Developer options mein **USB debugging ON** karo. Sirf USB
   debugging chahiye; OEM unlocking/bootloader/root ki zarurat nahi.
4. Apne PC se USB connect karo. Phone par apne PC ka USB-debugging prompt
   allow karo. Ek hi physical Android phone connected rakho.
5. `Enable-Sensor-Mode.cmd` ko `adb.exe` ke paas rakh kar double-click karo.
   Ya PowerShell ko platform-tools folder mein khol kar commands chalao:

   ```powershell
   .\adb.exe devices
   .\adb.exe -d shell pm grant com.ayaz.callguard android.permission.DUMP
   ```

6. `unauthorized` ho to phone unlock karke USB prompt accept karo. Agar
   ColorOS permission deny kare to neeche troubleshooting dekho. Setup script
   phone par run nahi hoti; yeh Windows PC ki file hai.
7. Call Guard dobara kholo. **PC permission: available** dikhna chahiye.
   USB debugging band karke cable hata sakte ho; app ko roz PC nahi chahiye.
   AOSP par permission reboot ke baad rehti hai; reinstall ya OEM policy
   isay reset kar sakti hai.

## ColorOS: DUMP permission grant fails

Reported on the target phone while granting the permission:

```text
Neither user 2000 nor current process has android.permission.GRANT_RUNTIME_PERMISSIONS
```

This means the ADB shell was blocked from granting the permission. It does
not show that sensor pause has succeeded. OPPO/OnePlus permission-monitoring
settings can limit ADB privileges; see the [official Shizuku troubleshooting
guide](https://shizuku.rikka.app/guide/setup/).

1. Phone par **Settings → Additional Settings → Developer options** kholo.
2. Agar option available ho to **Disable permission monitoring ON** karo;
   agar naam **Permission monitoring** ho to usay OFF karo. Naam/build ke
   hisaab se option mukhtalif ya unavailable ho sakta hai. Yeh developer
   setting ADB restrictions ko relax karti hai; apna trusted PC use karo.
3. Tamam calls end karke platform-tools folder mein commands chalao:

   ```powershell
   .\adb.exe -d shell am force-stop com.ayaz.callguard
   .\adb.exe -d shell pm grant com.ayaz.callguard android.permission.DUMP
   ```

4. App dobara khol kar **PC permission: available** verify karo. Grant ke
   baad permission monitoring ko pehli setting par wapas karo aur status
   dobara check karo. Setup ke baad USB debugging OFF kar sakte ho.
5. Agar option na mile ya error baqi ho to sensor mode is firmware par abhi
   available nahi hai. Device Admin is restriction ko door nahi karta.

This workaround has **not yet been confirmed successful on this phone**.

## Sensor pause ka test

1. Pehle tamam calls end karo aur speaker mode stop karo.
2. **Restart ke baad sensor pause dobara lagao** ko pehle test mein OFF rakho.
3. **Pause sensors** dabao. Auto-rotation, auto-brightness aur sensor-based
   features ruk sakte hain. Confirmation par Pause select karo.
4. Sirf jab app mein **PAUSED** ka verified service status aaye, nayi
   WhatsApp call test karo. Screen aur dono taraf ki awaaz check karo.
   Pause ke baad bhi app/ColorOS ka call behavior verify karna zaroori hai.
5. Kaam ho jaye to **STOP + RESTORE ALL** dabao. Sensor status NORMAL hona
   chahiye. Phir rotation, light aur normal calling check karo.

The command targets Android's SensorService, not the camera or microphone
privacy services. That is a code-level distinction, not a claim that the
entire calling stack has been tested on this OPPO firmware.

## Reboot, recovery and removal

- If the test works and the broad sensor pause is acceptable, the boot-resume
  checkbox can reapply it after restart. ColorOS may require auto-start and
  background-running settings; exact menus differ by build.
- If the app stops responding, switch boot resume OFF and restart the phone.
  SensorService's restricted mode is held in memory and normally resets on
  restart. If the app is still paused after restarting, reopen it and Restore.
- If needed, the PC recovery sequence below stops this app and then restores
  SensorService. Run the `enable` command only if the mode output contains
  **`RESTRICTED : __ayaz_callguard_pause_v1__`**, identifying this app's pause:

  ```powershell
  .\adb.exe -d shell am force-stop com.ayaz.callguard
  .\adb.exe -d shell dumpsys sensorservice
  .\adb.exe -d shell dumpsys sensorservice enable
  ```

- Restore sensors **before** uninstalling. An already-issued system
  restriction can outlive the app process or its removal until restored or
  restarted. Uninstall alone is not a reliable undo action.
- To revoke the optional permission after restoring:

  ```powershell
  .\adb.exe -d shell pm revoke com.ayaz.callguard android.permission.DUMP
  ```

## Developer build

`src/` contains the Java source; `res/` and `AndroidManifest.xml` define the
app. The project uses no third-party runtime libraries. The build script is
for Linux and needs Python 3, Java 17 and `keytool`:

```bash
python3 build.py --fetch-tools
```

It downloads Google's API 29 platform and build tools 34, plus Eclipse ECJ
3.26.0, then compiles resources/Java/DEX, runs parser tests, aligns, signs and
verifies the APK. The `--tools-dir` option can use already-downloaded tools.

The repository excludes the signing key and password. Keep `.signing/`
private and backed up if you create your own builds. A clean source build
generates a different local key; it cannot update an existing installation
signed with the original key. Restore sensors before removing an old install.

## Evidence for the implementation

- Android 10 [SensorService.cpp](https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-10.0.0_r1/services/sensorservice/SensorService.cpp):
  `dump` checks `android.permission.DUMP`; `restrict` disables SensorService
  sensors and sets a package filter; `enable` restores normal mode.
- Android 10 [framework manifest](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-10.0.0_r1/core/res/AndroidManifest.xml):
  DUMP is a signature/privileged/development permission, permitting an ADB
  development grant on stock Android. Device Admin is not the same privilege.
- [AudioManager](https://developer.android.com/reference/android/media/AudioManager#setSpeakerphoneOn(boolean)):
  speakerphone routing API. It does not provide a guarantee about WhatsApp's
  proximity handling or this OEM's firmware.
- [Sensors Off](https://source.android.com/docs/core/interaction/sensors/sensors-off):
  the developer quick-settings tile also affects microphone/camera access.

The OPPO-specific behavior, including whether it permits `dumpsys` from the
app after the ADB grant, is **unverified until tested on the actual phone**.
