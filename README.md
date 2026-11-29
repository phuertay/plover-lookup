# Plover lookup

Offline Android lookup for the dictionaries Plover already uses: a JSON map (`.json`), a Python dictionary (`.py`), or a zip of both. Type an outline or a translation. No network.

## Search

Enabled dictionaries, top of the list wins. Hold a row on Dictionaries to drag. `{plover:deleted}` on a winner hides the stroke.

- Outline: trim, strip spaces, uppercase. `kat` finds `KAT`. One translation per stroke.
- Translation: the text, a prefix, and a few endings (`s`, `es`, `ed`, `ing`). Case-fold and unwrap `{^ing}` so `theyear` finds `the year`. Prefix keeps spaces, so `they` does not match `the year`.

Dictionary name is a switch, off by default.

## Dictionaries

Built-in Lapwing from [lim.au](https://lim.au/#/software/steno-lookup/lapwing/). A bundle import turns it off (Lapwing is already in the zip).

Import a `.json`, a `.py`, or a zip of both. In the zip the top file wins. `stack.toml` is optional. The format is [BUNDLE.md](BUNDLE.md).

On the PC where Plover is installed, double-click `Make bundle.bat`. It finds `plover.cfg`, copies the enabled dictionaries in that order, and writes `lookup-bundle.zip` on the Desktop.

Personal dictionaries stay on the device.

## Build

JDK 17, Python 3.12, Android SDK 35. Maps stay JSON. Python dictionaries run as `.py`.

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, sideload key in `app/sideload.keystore`. minSdk 26. GitHub Actions version is `2.<run>`.

Current APK: [plover-lookup.apk](https://github.com/phuertay/plover-lookup/releases/latest/download/plover-lookup.apk). A `main` push replaces that release.

## License

Copyright (c) 2026 Pedro Huerta. [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) ([LICENSE](LICENSE)).
