# Plover lookup

Offline Android lookup for a Plover stack. Type an outline or a translation. Kotlin / SQLite for maps, CPython (Chaquopy) for `.py` dicts. No network.

## Search

Enabled dictionaries, top of the list wins. Hold a row on Dictionaries to drag. `{plover:deleted}` on a winner hides the stroke.

- Outline: trim, strip spaces, uppercase. `kat` finds `KAT`. One translation per stroke.
- Translation: the text, a prefix, and a few endings (`s`, `es`, `ed`, `ing`). Case-fold and unwrap `{^ing}` so `theyear` finds `the year`. Prefix keeps spaces, so `they` does not match `the year`.

Dictionary name is a switch, off by default.

## Dictionaries

Built-in Lapwing from [lim.au](https://lim.au/#/software/steno-lookup/lapwing/). A bundle import turns it off (Lapwing is already in the zip).

Import JSON, a `.py`, or a zip. Zip format: [BUNDLE.md](BUNDLE.md). `python scripts/pack_bundle.py -o lookup-bundle.zip …` (file order = stack order). `stack.toml` is optional.

Personal dictionaries stay on the device.

## Build

JDK 17, Python 3.12, Android SDK 35.

```bash
./gradlew testDebugUnitTest assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, sideload key in `app/sideload.keystore`. minSdk 26. GitHub Actions version is `2.<run>`.

Current APK: [plover-lookup.apk](https://github.com/phuertay/plover-lookup/releases/latest/download/plover-lookup.apk). A `main` push replaces that release.

## License

Copyright (c) 2026 Pedro Huerta. [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) ([LICENSE](LICENSE)).
