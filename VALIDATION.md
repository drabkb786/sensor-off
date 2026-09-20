# Validation record

Build target: Android 10 (API 29); minimum and target SDK 29.
App: Call Guard 1.0-test (`com.ayaz.callguard`).

Completed locally:

- AAPT2 compiled and linked the Android resources and manifest.
- ECJ compiled the complete Java sources; D8 produced the DEX bytecode.
- Fourteen parser checks passed: normal mode, the app's own pause marker,
  another tool's restriction, lookalike marker, data injection, permission
  denial, unfamiliar OEM output, log-line false positives, privacy mode,
  conflicting modes, CRLF output, empty and null responses.
- APK signing and alignment verification passed for Android API 29.
- Packaged permissions match the four declared permissions. No Internet,
  microphone, camera, storage, contacts, accessibility or Device Admin
  permission is present.
- Source review covered explicit Restore actions, ownership checks before
  restoring sensors, bounded subprocess output/timeouts, uncertain-state
  recovery notices, call-mode checks before pausing, private service access
  and opt-in restart handling.

Not completed in the build environment:

- Device/emulator installation and UI execution.
- OPPO ColorOS permission grant and SensorService command execution.
- WhatsApp screen/audio/microphone testing.
- Real-device sensor recovery, OEM service survival and restart auto-start.

Build success is not a claim that the call problem has been fixed. The
remaining acceptance test is on Ayaz's actual OPPO A15.

## Reported device setup issue

The target phone rejected the ADB DUMP grant with a
`GRANT_RUNTIME_PERMISSIONS` security exception. The ColorOS permission-monitoring
workaround is documented in README; its success and runtime sensor/call behavior
have not been confirmed.
