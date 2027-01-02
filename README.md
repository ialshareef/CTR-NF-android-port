# CTR Nitro-Fueled on Android (CTR port)

**English** · [العربية](README_AR.md)

[![Stable release](https://img.shields.io/github/v/release/ialshareef/CTR-NF-android-port?label=stable&color=2ea44f)](https://github.com/ialshareef/CTR-NF-android-port/releases/latest)
[![Newest release, betas included](https://img.shields.io/github/v/release/ialshareef/CTR-NF-android-port?include_prereleases&label=newest)](https://github.com/ialshareef/CTR-NF-android-port/releases)
[![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)](docs/en/INSTALLATION.md#requirements)
[![Architecture: ARM64](https://img.shields.io/badge/arch-ARM64-0091BD)](docs/en/INSTALLATION.md#requirements)
[![GPU: Adreno 7xx](https://img.shields.io/badge/GPU-Adreno%207xx-BC0024)](docs/en/INSTALLATION.md#requirements)
[![Licence: GPL-2.0-or-later](https://img.shields.io/badge/licence-GPL--2.0--or--later-blue)](LICENSE)

| | Version | What it brings |
|---|---|---|
| **Stable** | [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1) | Multiplayer on the same Wi-Fi, internet rooms as an experiment, tilt steering, the driving view |
| **Beta** | [1.5.0-beta.5](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.5.0-beta.5) | Races start with the driving view and a pause button, resolution buttons, experimental 60 FPS on both editions, a new card for the readings, the base game and update 1.21 read from two folders |

[All versions](https://github.com/ialshareef/CTR-NF-android-port/releases) · [Changelog](docs/en/CHANGELOG.md)

**CTR port** is an open-source Android app that runs **your own PS4 copy** of *Crash Team Racing Nitro-Fueled* (USA or
Europe, version 1.21) on Snapdragon phones. It is made for this one game; it is not a general PS4 emulator.

It is not a native rewrite of the game either. The app translates the game's x86-64 code to ARM64 with **FEX**, and draws
its PS4 graphics through **Vulkan** with the **shadPS4** renderer and the **Mesa Turnip** driver. The loader comes from
the PC project [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC).

> **Community release, tested on one phone model. The game is not included.** You need your own legal dump of the PS4 game with
> update **1.21**. Nothing in this project downloads game files. This project is not
> affiliated with Activision, Beenox or Sony.

[![Discord Community](https://img.shields.io/badge/Discord-Community-5865F2?logo=discord&logoColor=white)](https://discord.gg/XZSWypEPZ7)

**[Download](https://github.com/ialshareef/CTR-NF-android-port/releases)** ·
[What's new](#whats-new-since-100) · [Installation](#installation) · [Supported versions](#supported-versions) · [Features](#features) ·
[Performance](#performance-and-limitations) · [Troubleshooting](#troubleshooting) · [Documentation](#documentation) ·
[Credits](#credits-and-licence)

## Screenshots

![A race on the test phone at 30 FPS, with the driving view and the card for the readings](analysis/screenshots/launcher-1.5.0/race.jpg)

| Main menu | Quick settings during a race |
|---|---|
| ![Main menu: PLAY and a button for each page, over a jungle track](analysis/screenshots/launcher-1.5.0/menu.jpg) | ![Quick settings beside a race: driving view, all buttons or no buttons, auto-accelerate and the readings](analysis/screenshots/launcher-1.5.0/quick-settings.jpg) |
| **Graphics** | **Multiplayer** |
| ![Graphics page: resolution buttons from 180p to 1080p](analysis/screenshots/launcher-1.5.0/graphics.jpg) | ![Multiplayer page: the public server, and rooms below it](analysis/screenshots/launcher-1.5.0/multiplayer.jpg) |
| **Touch controls editor** | **Saves & Mods** |
| ![Touch controls editor: the driving view, with a live preview beside the settings](analysis/screenshots/launcher-1.5.0/controls.jpg) | ![Saves & Mods page](analysis/screenshots/launcher-1.5.0/saves.jpg) |

REDMAGIC 9 Pro, European edition, 720p at 30 FPS, in test builds made shortly before 1.5.0-beta.4. In beta.4 the ☰ button stands under the race clock instead of over it. The menu backgrounds were made with an AI image tool; they are not official art of the game.

## What's new since 1.0.0

| Version | Main additions |
|---|---|
| 1.5.0 (beta) | Resolution buttons from 180p to 1080p; experimental 45 and 60 FPS at 180p, 360p and 480p on both editions; the card for the readings; quick settings that change the button view during a race; an editor that saves every change, with Undo; a computer can join a room during the game |
| 1.4 | Multiplayer on the same Wi-Fi; internet rooms and a public server (experiment); tilt steering; the driving view; the game's own language, Arabic included on the European edition |
| 1.3 | The new main menu; mods from ZIP and RAR files and from GameBanana's list inside the app |
| 1.2 | The GPU driver manager; Sticky Hold; a fix for flashes in the picture, measured at 720p and 30 FPS |
| 1.1 | Boot, resolution and mod files made on the phone, without a computer; experimental 45 FPS |

Everything, version by version: [changelog](docs/en/CHANGELOG.md).

## Supported versions

| Edition | Title ID | Version | Status |
|---|---|---|---|
| **USA** | CUSA13795 | 1.21 | **Supported** and tested |
| **Europe** | CUSA14876 | 1.21 | **Supported** and tested; 60 FPS only from the 1.5.0 betas |
| Any other edition or version | | | Refused, with the reason shown |

| Phone | Status |
|---|---|
| REDMAGIC 9 Pro (Snapdragon 8 Gen 3, Adreno 750, Android 16) | **Tested.** The only phone tested so far |
| Other Snapdragon phones with Adreno 7xx, Android 11 or newer | Not tested: [tell us how it runs](docs/COMPATIBILITY.md#how-to-report) |
| Mali, PowerVR and other GPUs | Not expected to work with the bundled Turnip driver |

Details: [device compatibility](docs/COMPATIBILITY.md) · [supported versions](docs/en/SUPPORTED_VERSIONS.md).

## Installation

1. **Install the APK** from [Releases](https://github.com/ialshareef/CTR-NF-android-port/releases) and open the app.
2. **Game setup → Add Game: choose its folder…**: pick your own copy (the folder with `eboot.bin` and `sce_sys`, or any
   folder above it). The app checks the edition and version. **The game runs from that folder: nothing is copied and the
   folder is only read** (a copy into the app is optional).
3. **Prepare game files**, then press **PLAY**. The app makes the files it needs from your game **on the phone**, in a few seconds;
   no computer is needed ([details](docs/en/INSTALLATION.md#3-boot-resolution-and-mod-files)).

The game takes about 22 GB. Full steps, requirements and the folder layout for two editions are in the
[installation guide](docs/en/INSTALLATION.md). If your copy is a `.pkg` file, see [from a PKG file to a folder](docs/en/INSTALLATION.md#from-a-pkg-file-to-a-folder).

**Updating:** use **Settings → Check for Updates**, or install the new APK over the old one. The in-app update downloads only
from this repository's releases, checks the SHA-256 and the signature, and asks before installing. If you download by hand,
compare the APK with `SHA256SUMS.txt`. **Don't uninstall first:** uninstalling deletes the saves and game files inside
the app's folder.

## Features

**Verified on the test phone**

- Adventure, races and menus, offline, at **30 FPS** (the game's own limit), with both editions.
- Play from your own game folder, without copying it.
- [Touch controls](docs/en/TOUCH_CONTROLS.md): editable layouts, a driving view with few buttons and menus without the buttons they do not need (from 1.4.0), and Sticky Hold: chosen buttons stay pressed after a tap, during races.
- Steering by tilting the phone, at the middle sensitivity (from 1.4.0).
- The game's texts and voices in another language than the app (from 1.4.0). Arabic is in the European edition only.
- [Mods](docs/en/MODS_GUIDE.md) from a ZIP or RAR file, or from GameBanana's list inside the app (from 1.3.0). Not every mod works.
- Resolutions from 480p to 1080p, with 720p the steady choice for long sessions; the 1.5.0 betas add 180p and 360p. Motion blur can be turned off.
- **Frame pacing** (Graphics page): fewer uneven frames, without more heat.
- Display modes for long screens: fit, stretch, crop, integer and custom aspect ratio.
- Separate saves for each edition, with backups inside the app.
- The bundled Mesa Turnip driver.

**Experimental**

| Feature | What to know |
|---|---|
| Multiplayer | [On the same Wi-Fi](docs/en/WIFI_MULTIPLAYER.md), or [over the internet](docs/en/INTERNET_ROOMS.md) with a room code or on a public server (from 1.4.0). Tried with one phone and computers in the same home only, **not yet between two phones or two homes**. The players of an internet room can learn each other's IP address |
| 45 FPS | Both editions, opt-in, at 480p; also at 180p and 360p from the 1.5.0 betas. Cooler than 60, but still hot in long play; motion is even only with the phone's screen at 90 Hz |
| 60 FPS | Opt-in, for short sessions: it heats the phone quickly, and is not proven stable. USA edition at 480p; the 1.5.0 betas add the European edition, 180p and 360p. In earlier tests at 480p the European edition stopped with a GPU error in 3 of 17 sessions |
| 1440p | Very slow: 19 FPS in a race (European edition). 2160p is not available on the test phone: the game crashes at start |
| Bluetooth and USB gamepads | Detection, button test and remapping are built in, but tested only with simulated input, not with a real controller |
| Other Turnip drivers | The [GPU Driver Manager](docs/en/DRIVER_INSTALLATION.md) downloads them from six independent developers, or takes your own file. **The bundled driver is the one we recommend:** on the test phone (Adreno 750), T30 gave 20 FPS in a heavy scene where the bundled one held 30. If a driver fails, the app goes back to the bundled one |

**Also in the app:** the *Unlock Everything* mod with its own separate save, and 13 interface languages ([all complete](tools/i18n/REPORT.md) from 0.9.6-beta: instructions, error messages, achievement descriptions and the project's own mods). Eleven of them, all but Arabic and English, are AI-drafted and not yet reviewed by native speakers. Up to 0.9.5-beta those eleven are partial.

**Internet use:** updates of the app, internet rooms, and, when you ask, driver downloads from GitHub and mods from GameBanana. The app does not connect to Activision's servers.

## Performance and limitations

All figures are from one REDMAGIC 9 Pro; other phones will differ.

| Setting | Measured in races |
|---|---|
| 720p, USA edition | 30.0 FPS |
| 720p, European edition | 29.9 FPS |
| 900p, European edition | 28.9 FPS |
| 480p with the experimental 45 FPS option, both editions | 44.5–44.9 FPS on average, in races of up to 9 minutes (kart standing still) |
| 480p with the experimental 60 FPS option, USA edition | 58.3–59.7 FPS on average, in races of 3–4 minutes |
| 360p with the experimental 60 FPS option (1.5.0-beta.1) | 58–60 FPS while driving, with a short fall around the start |

- **Heat is the main limit.** For long sessions choose **720p** (**Performance** up to 1.4.1) on the Graphics page; a new install starts
  at 1080p. At 1080p the phone's surface warmed by about 2 °C per minute.
- **60 FPS:** the surface reached 52 °C after about 4–5 minutes. An earlier version of the option stopped with a GPU error
  in 3 of 9 races; the current one had 10 races without it, which is good evidence but not proof.
- **45 FPS:** the surface reached about 50 °C after 9 minutes; no GPU error in 10 races. Above 30 FPS the kart may not drive exactly the
  same after touching a wall: compared at 60, not at 45.
- **Frame pacing** (USA edition, 720p, 30 FPS): uneven frames went from about 9% to 3–6% in a race, with the same surface temperature
  after four minutes (45.7 °C). It adds about 10–20 ms before a picture is shown.
- **Not tested yet:** a whole race to the finish with the newest versions, long sessions at 60 FPS, and other phones.
- **Known:** a short flash of the picture was seen in a race after changing to 480p or 360p. We could not make it happen again. If you see it, tell us the resolution and the FPS.
- Short pauses are normal in the first races, while the shader cache is being built.
- Resolutions other than 1080p, and mods, need files that **Prepare game files** makes once from your own game.

More: [graphics settings](docs/en/GRAPHICS_SETTINGS.md).

## Troubleshooting

| Problem | First thing to try |
|---|---|
| PLAY is grey | Press **Fix it: Game setup**; the button also says why |
| The game is not found | Choose the folder that holds **both** `eboot.bin` and `sce_sys` |
| Black screen after PLAY | Wait about 40 seconds the first time. If it stays black, go back to the bundled GPU driver |
| Hot phone or falling FPS | Choose 720p on the Graphics page, use the bundled GPU driver and take off the case |

More problems and fixes are in the [troubleshooting guide](docs/en/TROUBLESHOOTING.md). Still stuck?
[Report a bug](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=bug_report.yml) ·
[Crash or performance](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=crash_performance.yml) ·
[Request a feature](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=feature_request.yml)

## Documentation

| | |
|---|---|
| [Installation](docs/en/INSTALLATION.md) | Requirements, preparing your game files, first start |
| [User guide](docs/en/USER_GUIDE.md) | The pages of the app, game setup, languages, updates |
| [Supported versions](docs/en/SUPPORTED_VERSIONS.md) | USA and Europe editions, what works where |
| [Device compatibility](docs/COMPATIBILITY.md) | Tested phones, recommended settings, how to report yours |
| [Graphics settings](docs/en/GRAPHICS_SETTINGS.md) | Resolutions, frame limits, display modes, the card for the readings |
| [Touch controls](docs/en/TOUCH_CONTROLS.md) | The driving view, tilt steering, layouts, the editor, Sticky Hold |
| [Multiplayer on the same Wi-Fi](docs/en/WIFI_MULTIPLAYER.md) | Opening a room, joining by code, what was tried |
| [Race over the internet](docs/en/INTERNET_ROOMS.md) | Room codes, the public server, privacy, limits |
| [GPU driver manager](docs/en/DRIVER_INSTALLATION.md) | Downloading or adding a Turnip driver, fallback, going back |
| [Mods guide](docs/en/MODS_GUIDE.md) | What mods are, turning them on, regions and saves |
| [Troubleshooting](docs/en/TROUBLESHOOTING.md) | Black screen, heat, crashes, logs |
| [Beta testing](docs/en/BETA_TESTING.md) | How to test and send feedback |
| [Changelog](docs/en/CHANGELOG.md) | What changed in each version |
| [Project overview](docs/en/PROJECT_OVERVIEW.md) | How it works, architecture, reports |
| [Signing](docs/en/SIGNING.md) | How releases are signed and updated |

## Credits and licence

This project stands on the work of others:

- [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC), the PC loader this app is based on. It comes from
  [CTR-NitroFueled-PC](https://github.com/GetLostIn/CTR-NitroFueled-PC) and
  SacredFire by T3CHNOLOG1C.
- [Bloodborne-Android](https://github.com/ducvd89/Bloodborne-Android) 1.2.0: the CPU bridge and the Android presentation
  path.
- [FEX](https://github.com/FEX-Emu/FEX): x86-64 to ARM64 translation.
- [shadPS4](https://github.com/shadps4-emu/shadPS4): the PS4 graphics renderer, as used in OCTR.
- [Mesa](https://gitlab.freedesktop.org/mesa/mesa) Turnip: the Vulkan driver for Adreno.
- Camiloop: the *Unlock Everything* mod.

The project is licensed under [GPL-2.0-or-later](LICENSE). Every library in the APK and its licence is listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Each release includes the complete corresponding source as a
`-source.tar.xz` archive; [SOURCE.md](SOURCE.md) explains how to build it.

*Crash Team Racing*, *Nitro-Fueled* and *PlayStation* are trademarks of their owners, named here only to identify the game
this software runs.
