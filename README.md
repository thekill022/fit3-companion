<p align="center">
  <img src="docs/images/banner.png" alt="Fit3 Companion: turn-by-turn route map on the Galaxy Fit3" width="100%">
</p>

<p align="center">
  <a href="https://github.com/thekill022/fit3-companion/actions/workflows/build.yml"><img alt="build" src="https://github.com/thekill022/fit3-companion/actions/workflows/build.yml/badge.svg"></a>
  <img alt="license" src="https://img.shields.io/badge/license-Apache--2.0-blue">
  <img alt="watch" src="https://img.shields.io/badge/watch-Galaxy%20Fit3%20SM--R390-1fa092">
  <img alt="firmware" src="https://img.shields.io/badge/firmware-R390XXU0AZA3-orange">
  <img alt="android" src="https://img.shields.io/badge/Android-8%2B-3ddc84?logo=android&logoColor=white">
  <img alt="status" src="https://img.shields.io/badge/status-experimental-red">
</p>

<p align="center">
  <b>The phone plans, the watch draws.</b><br>
  A heading-up route map, turn arrows and a buzz on your wrist, with no screen mirroring,<br>
  so it <b>keeps working with the phone locked in your pocket</b>.
</p>

<p align="center">
  <a href="https://github.com/thekill022/fit3-companion/releases/latest"><b>Download</b></a> ·
  <a href="#install">Install</a> ·
  <a href="#use">Use</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="README.id.md">Bahasa Indonesia</a>
</p>

---

<p align="center">
  <img src="docs/images/screens.png" alt="Watch screens: turn in 600 m, close to the turn, after the turn, almost there, finding the route" width="100%">
  <br><sub>Drawn from real scenes sent by the Android app (<code>tools/make_banner.py</code>); the watch uses Roboto.</sub>
</p>

## Features

| | |
|---|---|
| 🧭 **Google Maps mode** | Share a place from Google Maps, tap **Start in Google Maps**: Google navigates, the watch shows its arrows, distance, road and trip summary on the route map. Google's directions and arrival, exactly as on the phone. |
| 🗺️ **Heading-up map** | Route ahead (blue), route behind (grey), next turn (white), destination (red), you (yellow chevron). Zooms in as a turn gets close. |
| ↪️ **Arrow and distance** | The banner shows the next manoeuvre, the distance to it and the road name. |
| 📳 **Buzz** | 150 m before a turn, and on arrival. |
| 🔋 **Light** | About 1 KB every 2 s over Bluetooth; the phone screen can stay off. |
| 🔎 **Search that forgives typos** | Two OpenStreetMap search engines at once ([Photon](https://photon.komoot.io) + [Nominatim](https://nominatim.org)), nearby places first, anywhere in the world. Paste coordinates or a link too. |
| 📍 **Share from Google Maps** | Open a place → **Share → Fit3 Companion**. Recent places are one tap away. |
| 🌐 **English and Indonesian** | Follows the phone's language, on the phone and on the watch. |
| 🧪 **Test at your desk** | A test screen button and a simulated drive without GPS. |

> **Unofficial and experimental.** Not affiliated with Samsung or Google. It needs watch firmware modified with [fit3-toolkit](https://github.com/yksen/fit3-toolkit). Flashing firmware can leave a watch unusable: read fit3-toolkit's documentation and keep a copy of your stock firmware. Watch the road, not your wrist.

## Requirements

- Galaxy Fit3 (SM-R390) on firmware **R390XXU0AZA3**, with fit3-toolkit's **Application Hub** and its Bluetooth patches (both in fit3-toolkit's default package)
- An Android 8+ phone, paired with the watch
- Mobile data on the phone (for routes and search)

## Install

<p>
  <a href="https://github.com/thekill022/fit3-companion/releases/latest/download/fit3-companion.apk"><img alt="Download APK" src="https://img.shields.io/badge/Download-APK-3ddc84?style=for-the-badge&logo=android&logoColor=white"></a>
  <a href="https://github.com/thekill022/fit3-companion/releases/latest/download/companion.f3x"><img alt="Download watch app" src="https://img.shields.io/badge/Download-watch%20app%20(.f3x)-1fa092?style=for-the-badge"></a>
</p>

From the latest [Release](https://github.com/thekill022/fit3-companion/releases/latest):

- `fit3-companion.apk`: the Android app. Open it on the phone to install (allow installing from your browser or file manager). It is signed with a public debug key (`android/debug.keystore`), so a new version installs over an old one.
- `companion.f3x`: the watch app. Install it from the *Apps* tab of the fit3-toolkit Android app, or from a PC:
  `python -I src/device/f3x_install.py --addr <watch-address> install companion.f3x`

Builds of every commit are also in the **Actions** tab (Artifacts, GitHub login needed).

On the phone, set **Settings → Apps → Fit3 Companion → Battery → Unrestricted**, so Android does not pause it in your pocket.

## Use

Two modes, switched at the top of the app:

- **Google Maps:** allow *Notification access* once (if Android says it is restricted: App info → ⋮ → *Allow restricted settings*), then in Google Maps open the place → **Share → Fit3 Companion** and tap **Start in Google Maps**. Google Maps notifications must be on.
- **Own route** (OpenStreetMap, draws the route on the watch):

1. On the watch, open **Application Hub → Companion**.
2. On the phone, open **Fit3 Companion** and search for a place, or in Google Maps open a place → **Share** → Fit3 Companion.
3. Tap **Start navigation** and put the phone away.

**Send a test screen** checks the link with one example screen. **Simulate the drive** runs the route at 12 m/s without GPS.

## How it works

```
Phone (Android)                                             Watch (Application Hub)
GPS ──┐                                                     companion.f3x
      ├─ match to route ─ lay out screen ─ Bluetooth ─────▶ read /user/cnsc0.dat | cnsc1.dat
OSRM ─┘  (OpenStreetMap)   (SceneBuilder)  (RFCOMM ch. 29)  draw boxes, lines, text (LVGL)
```

The watch app only draws a **scene**: a list of boxes, polylines and labels in screen pixels (256 × 402), format in [`watch/cn_scene.h`](watch/cn_scene.h). Two files alternate, each with a sequence number and a CRC-32, so a half-written file is never shown. They are written through the watch's Bluetooth file service ([protocol in fit3-toolkit](https://github.com/yksen/fit3-toolkit/blob/master/docs/protocol.md)). While fresh scenes arrive the watch keeps its screen on; the phone resends the last scene every 4 s so a quiet moment (a red light, no GPS indoors) does not look like a lost phone.

## Privacy

There is no account, no analytics and no server of this project. The phone talks to:

- the watch, over Bluetooth;
- the public [OSRM](https://project-osrm.org/) demo server, with your position and destination, to get the route (car profile);
- [Photon](https://photon.komoot.io) and [Nominatim](https://nominatim.org), with what you type and your rough position, to search.

In Google Maps mode the app reads only Google Maps' navigation notification, on the phone; nothing is sent anywhere but the watch.

Recent places stay on the phone. Map data © OpenStreetMap contributors. The public servers have fair-use limits; please do not script them.

## Build from source

```sh
# Android app (JDK 17+, Android SDK)
cd android && ./gradlew assembleDebug testDebugUnitTest

# watch app (arm-none-eabi-gcc, Python 3 + numpy + Pillow, a clone of fit3-toolkit)
python -I <fit3-toolkit>/src/f3x/build_f3x.py watch/companion.c build/companion.f3x --name Companion --icon watch/icon.png
```

Testing without a watch:

- `tools/emu_test.py` runs the watch app in fit3-toolkit's firmware emulator (the real R390XXU0AZA3 code): opens it from the Hub, feeds scenes and checks the LVGL objects and the screen-on flag. It needs `main-hubtest.bin` built from your own stock firmware (see the top of the file).
- `tools/render_scene.py` draws a scene file to PNG. The Android `SceneTest` writes example scenes to `android/app/build/scenes/`.
- `tools/probe_line.py` checks the firmware's `lv_line` functions (see `watch/cn_lvgl.h`).

## Contributing

Issues and pull requests are welcome, in English or Indonesian. See [CONTRIBUTING.md](CONTRIBUTING.md). Never attach firmware dumps, and blank out your watch's Bluetooth address in logs.

## License and credits

Apache-2.0. Built on [fit3-toolkit](https://github.com/yksen/fit3-toolkit) (Apache-2.0): the `.f3x` format, Application Hub, `ui.h`, the emulator and the Bluetooth file protocol. The `lv_line` addresses were first seen in [FitNav](https://github.com/StevenSteel7/FitNav) and checked again in the emulator; no FitNav code is used. This repository contains no Samsung firmware, fonts or images.
