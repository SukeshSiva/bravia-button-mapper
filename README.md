# Bravia Button Mapper

A lightweight, 100% free & open-source Android TV / Sony Bravia remote button remapper built for TV D-pad navigation with **Single Press**, **Double Press**, **Press & Hold**, and **Smart Home** actions — without root.

## Why This Exists
On Sony Bravia Android/Google TV remotes (e.g. `SONY TV VRC 001`), several dedicated streaming buttons (such as **Prime Video**, **Crunchyroll**, **SonyLIV**, **Sony Pictures Core**) emit distinct Linux hardware scan codes (`0x01ea`, `0x01fb`, `0x01fd`, `0x01f0`), yet Android's Accessibility layer maps them to the same `keyCode`. Launchers and generic mappers that only index by `keyCode` collapse all of them into a single button.

**Bravia Button Mapper** solves this cleanly:
1. **ScanCode + KeyCode Priority Matching:** Differentiates buttons by `KeyEvent.getScanCode()` first so distinct hardware buttons never collide.
2. **Optional Local ADB `getevent` Engine:** Built-in `127.0.0.1:5555` `getevent` listener for TVs/buttons where Android strips `scanCode` from Accessibility events, paired with Accessibility consumption so the stock action never double-fires.
3. **Unique Virtual-Key Relay for External Apps (`Relay: ON`):** Any button left unmapped in Bravia Button Mapper automatically suppresses the colliding Sony raw key and emits a harmless, unique Android `KeyCode` (`KEYCODE_BUTTON_10`–`KEYCODE_BUTTON_16`, etc.) so apps like **QuickBars for Home Assistant**, **Tasker**, or **Monet** can bind Sony Pictures Core (`496` → `BUTTON_10`), SonyLIV (`509` → `BUTTON_11`), and other vendor keys independently without colliding!
4. **Auto-Starts on Reboot:** `AccessibilityService` persistence + `BootReceiver` (`BOOT_COMPLETED` / `LOCKED_BOOT_COMPLETED`) ensures remaps work automatically after restarting your TV.
4. **Remote-First Grid TV UI:**
   - **2-Column Button Grid** showing Single / Double / Hold mappings at a glance.
   - **Tabbed 4-Column Visual App Grid**, **3-Column System & Media Grid**, and **Smart Home Grid** so you never have to scroll a huge list.
5. **Built-In Smart Home Controls:**
   - **Home Assistant:** Connect your HA URL + Long-Lived Access Token to toggle lights, switches, fans, or run scenes/scripts on any button press/double/hold.
   - **Philips Hue Local Bridge:** Auto-discover and pair directly with your Hue Bridge to toggle rooms and individual lights over local Wi-Fi.
   - **Custom Webhooks:** Trigger any local HTTP smart home endpoint.

## Included Sony Bravia 7 Mark 2 Presets
Pre-loaded (disabled by default until you assign an action):
- **Prime Video Button** (`ScanCode 490`, HID `0x000c04ea`)
- **Crunchyroll Button** (`ScanCode 507`, HID `0x000c04fb`)
- **SonyLIV Button** (`ScanCode 509`, HID `0x000c04fd`)
- **Sony Pictures Core Button** (`ScanCode 496`, HID `0x000c04f0`)
- **JioHotstar Button** (`ScanCode 508`, HID `0x000c04fc`)
- **Netflix Button** (`ScanCode 583`, HID `0x000c0547`)
- **YouTube Button** (`ScanCode 485`, HID `0x000c04e5`)

Plus **+ Capture Button** to learn any remote button interactively.

## Quick Setup
1. Install `BraviaButtonMapper` APK from [Releases](../../releases) (`adb install -r BraviaButtonMapper-v1.1.0.apk`).
2. Open **Bravia Button Mapper** on your TV and select **Enable Service** (turns on **Bravia Button Mapper** under Android TV Accessibility settings; on Android 14 TVs sideloaded APKs can also be enabled via `adb shell appops set com.sukesh.braviakeymapper ACCESS_RESTRICTED_SETTINGS allow`).
3. Select **Smart Home** in the top bar if you want to link **Home Assistant** or **Philips Hue**, then click any button card -> assign **1x / 2x / Hold** from the Grid Picker!

## Build From Source
```bash
./gradlew assembleRelease
```

## License
MIT
