# Battery Percent Only

An LSPosed module for Android's System UI that hides the battery icon in the
status bar and keeps the battery percentage. The percentage text shows the
battery state that the icon used to show:

- **Green** while charging.
- **Yellow** while Battery Saver is on.
- **Normal color** otherwise.

It applies everywhere System UI draws its battery meter: the status bar, the
Quick Settings header, the lock screen and the always-on display. On a light
status bar, or a light background such as Moto's charging pop-up, darker green
and yellow are used so the text stays readable.

Turn on the battery percentage first (Settings → Battery → *Battery
percentage*). The module only hides the icon, so with the percentage off the
battery meter is empty.

## Install

1. Install `BatteryPercentOnly-<version>.apk`.
2. In LSPosed, enable **Battery Percent Only**. Its scope is System UI
   (`com.android.systemui`) and is set automatically.
3. Restart System UI or reboot.

Needs LSPosed with the modern Xposed API (libxposed API 102 or later).
Tested on a Motorola Razr Fold 2026 running Android 16. It hooks AOSP's
`BatteryMeterView`, so other Android 14+ devices that use it should work too,
but haven't been tested.

## How it works

The hook runs after every `BatteryMeterView` method that creates, resizes,
recolors or updates the meter. Each time, it hides `mBatteryIconView`, removes
the gap the icon left before the percentage, and sets the percentage text color
from the view's charging and Battery Saver state. Battery Saver changes reach
the view through the controller's `onPowerSaveChanged` callback, so that is
hooked too.

## Uninstall

Disable the module in LSPosed (or uninstall the app) and restart System UI.

## Build

No Gradle. You need JDK 17+, `aapt2`, `d8`, `zipalign` and `apksigner`, plus a
platform `android.jar` (API 34+):

```sh
./build.sh
```

`ANDROID_JAR`, `AAPT_JAR`, `D8_JAR` and `KEYSTORE` override the defaults (see
the top of `build.sh`). The output is `build/BatteryPercentOnly.apk`.

The libxposed API sources under `app/libxposed-api` are compile-only. LSPosed
provides them at runtime.

## License

MIT. `app/libxposed-api` is from [libxposed](https://github.com/libxposed/api)
(Apache 2.0).
