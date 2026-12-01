# Assistant (Android)

Companion app for the **[ESP32-S3 pixel-art voice assistant](https://github.com/Garyfimo/esp32-firmware)**.
It pairs with the device over Bluetooth LE, sets up its WiFi and Gemini key, and lets you choose the
avatar (chicken, monkey, bee) and trigger expressions: smile, cry, love, listen, speak.

## How it works
Set up once, then the app just opens on Home:

1. **Connect your device**: find it over Bluetooth and pair. The device shows a 6-digit code on its
   screen; type it into Android's pairing dialog.
2. **WiFi**: pick a network from the list the device scans (or enter a hidden one), enter the
   password, and add your Gemini API key.
3. **Home**: choose an avatar and tap an expression.

On later launches the app reconnects to the remembered device by itself and goes straight to Home.
The Bluetooth and WiFi screens only come back when something needs fixing (device off or out of
range, WiFi erased). Home has a **Settings** button: change WiFi, change the Gemini key, forget the
device.

The home-screen launcher icon follows the device's current avatar.

| Screen | File |
|---|---|
| Bluetooth: scan, pairing, reconnecting | `ui/BluetoothScreens.kt` |
| WiFi setup | `ui/WifiScreen.kt` |
| Home: avatars and expressions | `ui/HomeScreen.kt` |
| Settings | `ui/SettingsScreen.kt` |
| Routing between screens, permissions | `ui/AssistantApp.kt` |

## Requirements
- Android 11 (API 30) or newer with Bluetooth LE
- Android Studio, or JDK 17+ and the Android SDK with platform 37
- A device running the firmware from the repo linked above

## Build and run
Open the project in Android Studio and run it on a phone, or:

    ./gradlew :app:assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

Bluetooth does not work in the Android emulator; use a real phone.

## Talking to the device
All traffic goes over BLE (`ble/BleClient.kt`): one write characteristic for text commands and one
notify characteristic for replies, on an encrypted, passkey-authenticated link. The app sends
commands such as `scan`, `ssid=`, `pass=`, `connect`, `gkey=`, `avatar=` and `expr=smile`. The
complete protocol is documented in the firmware repository (`main/app_prov.h` and its README).

The phone stores only the remembered device's name and address and whether setup finished
(`Prefs.kt`). WiFi password and Gemini key are sent to the device and not kept on the phone.

## Project layout
| Path | Purpose |
|---|---|
| `ble/BleClient.kt` | Scan, connect, pair, MTU, notifications, serialized writes |
| `AssistantViewModel.kt` | App state, parsing device replies, commands |
| `Prefs.kt` | Remembered device and setup state |
| `LauncherIcon.kt` | Switches the launcher icon alias to match the avatar |
| `ui/AvatarArt.kt` | **Generated** pixel art for the avatar picker (do not edit) |
| `tools/gen_launcher_icons.py` | Builds the launcher icon resources from `AvatarArt.kt` |

## Adding an avatar
1. In the firmware repo, add the character to `tools/gen_avatar.py`, then regenerate the app's art:
   `python3 tools/gen_avatar.py --kotlin <this repo>/app/src/main/java/com/garyfimo/assistant/ui/AvatarArt.kt`
2. Add a background colour pair for it in `tools/gen_launcher_icons.py` and run
   `python3 tools/gen_launcher_icons.py <id>` to create its launcher icon files.
3. Add an `<activity-alias>` named `com.garyfimo.assistant.Launcher.<id>` (disabled by default) to
   `AndroidManifest.xml`, copying the existing ones.

The picker, state handling and icon switching are generic and need no further changes.

## Troubleshooting
| Symptom | Fix |
|---|---|
| Stuck on "Pairing" | Type the code shown on the device. If this phone paired before, remove the device in Android's Bluetooth settings and try again. |
| "Can't reach <device>" | Power it on and bring it close, then **Try again**. **Choose another device** starts setup over. |
| Device not listed | Make sure Bluetooth is on and the permission was granted; the device only advertises while no phone is connected. |
| Launcher icon did not change | Android applies it when the app goes to the background; close the app and look again. |
