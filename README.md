# Bravia Button Mapper

A lightweight, 100% free & open-source Android TV / Sony Bravia remote button remapper built for TV D-pad navigation with **Single Press**, **Double Press**, and **Press & Hold** actions — without root.

## Why This Exists
On Sony Bravia Android/Google TV remotes (e.g. `SONY TV VRC 001`), several dedicated streaming buttons (such as **Prime Video**, **Crunchyroll**, **SonyLIV**, **Sony Pictures Core**) emit distinct Linux hardware scan codes (`0x01ea`, `0x01fb`, `0x01fd`, `0x01f0`), yet Android's Accessibility layer maps them to the same `keyCode`. Launchers and generic mappers that only index by `keyCode` collapse all of them into a single button.

**Bravia Button Mapper** solves this cleanly:
1. **ScanCode + KeyCode Priority Matching:** Differentiates buttons by `KeyEvent.getScanCode()` first so distinct hardware buttons never collide.
2. **Optional Local ADB `getevent` Engine:** Built-in `127.0.0.1:5555` `getevent` listener for TVs/buttons where Android strips `scanCode` from Accessibility events, paired with Accessibility consumption so the stock action never double-fires.
3. **Zero Volume-Hold Bug:** Unmapped keys (`DPAD`, `Volume Up/Down`, `Home`, `Back`) pass straight through without delay.
4. **Full Remote-Friendly Dark TV UI:** Configure **Single Press**, **Double Press**, and **Press & Hold** with installed TV apps, system controls (`Home`, `Back`, `Recent Apps`, `TV Inputs`, `Quick Settings`, `Play/Pause`, `Mute`), or **Disable / Block Button**.

## Included Sony Bravia 7 Mark 2 Presets
Pre-loaded (disabled by default until you assign an action):
- **Prime Video Button** (`ScanCode 490`, HID `0x000c04ea`)
- **Crunchyroll Button** (`ScanCode 507`, HID `0x000c04fb`)
- **SonyLIV Button** (`ScanCode 509`, HID `0x000c04fd`)
- **Sony Pictures Core Button** (`ScanCode 496`, HID `0x000c04f0`)
- **JioHotstar Button** (`ScanCode 508`, HID `0x000c04fc`)
- **Netflix Button** (`ScanCode 583`, HID `0x000c0547`)
- **YouTube Button** (`ScanCode 485`, HID `0x000c04e5`)

Plus **+ Capture Any Button** to learn any remote button interactively.

## Quick Setup
1. Install `BraviaButtonMapper` APK from [Releases](../../releases) (`adb install -r BraviaButtonMapper.apk`).
2. Open **Bravia Button Mapper** on your TV and select **Enable Service** (turns on **Bravia Button Mapper** under Android TV Accessibility settings; on Android 14 TVs sideloaded APKs can also be enabled via `adb shell appops set com.sukesh.braviakeymapper ACCESS_RESTRICTED_SETTINGS allow`).
3. *(Optional for colliding vendor keys if your TV firmware hides scanCodes from Accessibility)*:
   Enable **ADB debugging / `adb tcpip 5555`** and toggle **ADB Raw** inside the top bar of the app.
4. Select any button card -> assign **Single Press**, **Double Press**, or **Press & Hold**!

## Build From Source
```bash
./gradlew assembleRelease
```

## License
MIT
