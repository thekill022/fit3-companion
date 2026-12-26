# Contributing

Thanks for helping. Issues and pull requests are welcome in English or Indonesian.

## Reporting a problem

Please include:

- watch firmware (must be R390XXU0AZA3) and the fit3-toolkit version you flashed;
- phone model and Android version, and the app version (shown in Android's app info);
- what the watch showed (a photo helps) and the status lines in the phone app.

Do **not** attach firmware dumps (`.bin`), and blank out your watch's Bluetooth address (`XX:XX:...`) in logs and screenshots.

## Changing code

- One focused change per pull request.
- Watch app: keep fit3-toolkit's rules (no globals, no libc, everything in one `app_malloc` block, image under 32 KB). Run `tools/emu_test.py` if you have a hub image; otherwise say so in the PR.
- Android app: no extra libraries; `./gradlew assembleDebug testDebugUnitTest` must pass. Put user-visible text in `Str.kt`, in both English and Indonesian.
- If you change the scene format, change `watch/cn_scene.h`, `Scene.kt` and `tools/scene.py` together.
- Firmware addresses need a note on how they were found (see `watch/cn_lvgl.h`).

By contributing you agree that your work is released under the Apache-2.0 license.
