# BatteryStats

A small, dependency-light Android app that shows detailed battery information — health, cycle count, temperature, voltage, current, power, and charge capacity — without ads or tracking.

## Features

- Live battery gauge with percentage, charging status, and time-to-full / time-to-empty estimates.
- Health metrics: cycle count, battery health, temperature, voltage, current, and power.
- Capacity retention: compares `charge_full` against `charge_full_design`.
- Detailed device info: model, technology, design voltage, and charge counter.
- Multiple data sources with automatic fallback:
  1. Android `BatteryManager` / `BatteryManager.BATTERY_PROPERTY_*`
  2. `sysfs` (`/sys/class/power_supply/battery/`)
  3. Root shell
  4. Shizuku (optional, no root)
- Bottom navigation with a **Stats** screen and a **Settings** screen.
- Selectable data-source mode: **Auto**, **Non-root**, **Shizuku**, or **Root**.
- Light/dark theme that follows the system.

## Requirements

- Android 8.0 or newer (`minSdk 26`, `targetSdk 34`).
- No root required. Root or [Shizuku](https://shizuku.rikka.app/) is optional and only used to read fields that the system API hides (e.g. cycle count, design capacity on some devices).

## Build

This project is built directly with the Android SDK command-line tools (no Gradle).

```sh
# Point to your platform android.jar (defaults to a Termux path)
export ANDROID_JAR="$HOME/.build-tools/android-35/android.jar"
./build.sh
```

The script runs `aapt2 compile`, `aapt2 link`, `javac`, `d8`, `zipalign`, and `apksigner`, producing `BatteryStats.apk`.

Signing can be overridden with environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `KEYSTORE` | `release.keystore` | Keystore path |
| `KEY_ALIAS` | `battery` | Key alias |
| `STORE_PASS` | `batterystats` | Keystore password |
| `KEY_PASS` | `$STORE_PASS` | Key password |

These can also be placed in a local `env_BatteryStats` file (gitignored), which `build.sh` sources automatically.

If the keystore does not exist, a debug keystore is generated automatically.

## Installation

1. Download or build `BatteryStats.apk`.
2. Install it on your device.
3. (Optional) Install Shizuku and grant permission to read additional battery fields.

## Credits

Created by [Arif Nur Rohim](https://arifnurrohim.my.id/).
