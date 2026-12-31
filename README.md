# CTR Nitro-Fueled on Android (CTR port)

**English** · [العربية](README_AR.md)

[![Latest release](https://img.shields.io/github/v/release/ialshareef/CTR-NF-android-port?include_prereleases&label=latest%20release)](https://github.com/ialshareef/CTR-NF-android-port/releases)
[![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)](docs/en/INSTALLATION.md#requirements)
[![Architecture: ARM64](https://img.shields.io/badge/arch-ARM64-0091BD)](docs/en/INSTALLATION.md#requirements)
[![GPU: Adreno 7xx](https://img.shields.io/badge/GPU-Adreno%207xx-BC0024)](docs/en/INSTALLATION.md#requirements)
[![Licence: GPL-2.0-or-later](https://img.shields.io/badge/licence-GPL--2.0--or--later-blue)](LICENSE)

**Stable:** [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1), with multiplayer on the same Wi-Fi, and over the internet as an experiment.
**Beta:** [1.5.0-beta.3](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.5.0-beta.3), with a fix for computers joining a room during the game, a new card for the readings, resolution buttons and experimental 60 FPS at 180p to 480p on both editions.
[All versions](https://github.com/ialshareef/CTR-NF-android-port/releases)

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
[Installation](#installation) · [Supported versions](#supported-versions) · [Features](#features) ·
[Performance](#performance-and-limitations) · [Troubleshooting](#troubleshooting) · [Documentation](#documentation) ·
[Credits](#credits-and-licence)

## Screenshots

![A race on the test phone: touch controls and the measurement panel over the game](analysis/screenshots/launcher-1.0.0/race.jpg)

| Play | Graphics | Controls | Saves & Mods |
|---|---|---|---|
| ![Play page: the game is ready, with its edition, boot files and graphics](analysis/screenshots/launcher-1.0.0/play-en.png) | ![Graphics page: rendering resolutions, with 720p Performance selected](analysis/screenshots/launcher-1.0.0/graphics-en.png) | ![Controls page: touch layouts and the button that opens the editor](analysis/screenshots/launcher-1.0.0/controls-en.png) | ![Saves & Mods page: the main save and its backups](analysis/screenshots/launcher-1.0.0/saves-en.png) |

![Touch controls editor: a live preview beside the settings](analysis/screenshots/launcher-1.0.0/editor-en.png)

Version 1.0.0 on a REDMAGIC 9 Pro. The race runs at 720p and 30 FPS, with the optional measurement panel on (top left)
and one touch button set up with two functions (✕ and □, switched with ⇄); from 1.2.0 Sticky Hold takes the place of that button.

## Supported versions

| Edition | Title ID | Version | Status |
|---|---|---|---|
| **USA** | CUSA13795 | 1.21 | **Supported** |
| **Europe** | CUSA14876 | 1.21 | **Supported** and tested, except 60 FPS |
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
[installation guide](docs/en/INSTALLATION.md).

**Updating:** use **Settings → Check for Updates**, or install the new APK over the old one. The in-app update downloads only
from this repository's releases, checks the SHA-256 and the signature, and asks before installing. If you download by hand,
compare the APK with `SHA256SUMS.txt`. **Don't uninstall first:** uninstalling deletes the saves and game files inside
the app's folder.

## Features

**Verified on the test phone**

- Adventure, races and menus, offline, at **30 FPS** (the game's own limit) with the USA edition.
- Play from your own game folder, without copying it.
- Touch controls with editable layouts, and [Sticky Hold](docs/en/TOUCH_CONTROLS.md) (from 1.2.0): chosen buttons stay pressed after a tap, during races.
- Performance preset (720p) and Saver (900p, upscaled to 1080p); motion blur can be turned off (USA edition).
- Display modes for long screens: fit, stretch, crop, integer and custom aspect ratio.
- Separate saves for each edition, with backups inside the app.
- The bundled Mesa Turnip driver.

**Experimental**

| Feature | What to know |
|---|---|
| 45 FPS | Both editions, opt-in (from 1.1.0), rendered at 480p. Cooler than 60, but still hot in long play; motion is even only with the phone's screen at 90 Hz |
| 60 FPS | USA edition only, opt-in, rendered at 480p, for short sessions: it heats the phone quickly, and is not proven stable |
| European edition | Supported and tested on the same phone as the USA edition, without 60 FPS. *Unlock Everything* and motion blur off need 0.9.6-beta or newer |
| 1440p | Very slow: 19 FPS in a race (European edition). 2160p is not available on the test phone: the game crashes at start |
| Bluetooth and USB gamepads | Detection, button test and remapping are built in, but tested only with simulated input, not with a real controller |
| Other Turnip drivers | The [GPU Driver Manager](docs/en/DRIVER_INSTALLATION.md) (from 1.2.0) downloads them from six independent developers, or takes your own file. None was tried with the game here; the app goes back to the bundled driver if one fails |

**Also in the app:** the *Unlock Everything* mod with its own separate save, and 13 interface languages ([all complete](tools/i18n/REPORT.md) from 0.9.6-beta: instructions, error messages, achievement descriptions and the project's own mods). Eleven of them, all but Arabic and English, are AI-drafted and not yet reviewed by native speakers. Up to 0.9.5-beta those eleven are partial.

**Not available:** online play. The app uses the internet only for its own updates and, when you ask, for the driver lists and downloads on GitHub.

## Performance and limitations

All figures are from one REDMAGIC 9 Pro; other phones will differ.

| Setting | Measured in races |
|---|---|
| 720p, USA edition | 30.0 FPS |
| 720p, European edition | 29.9 FPS |
| 900p, European edition | 28.9 FPS |
| 480p with the experimental 45 FPS option, both editions | 44.5–44.9 FPS on average, in races of up to 9 minutes (kart standing still) |
| 480p with the experimental 60 FPS option, USA edition | 58.3–59.7 FPS on average, in races of 3–4 minutes |

- **Heat is the main limit.** For long sessions choose **Performance (720p)** on the Graphics page; a new install starts
  at 1080p. At 1080p the phone's surface warmed by about 2 °C per minute.
- **60 FPS:** the surface reached 52 °C after about 4–5 minutes. An earlier version of the option stopped with a GPU error
  in 3 of 9 races; the current one had 10 races without it, which is good evidence but not proof.
- **45 FPS:** the surface reached about 50 °C after 9 minutes; no GPU error in 10 races. Above 30 FPS the kart may not drive exactly the
  same after touching a wall: compared at 60, not at 45.
- Short pauses are normal in the first races, while the shader cache is being built.
- Resolutions other than 1080p, and mods, need files that **Prepare game files** makes once from your own game.

More: [graphics settings](docs/en/GRAPHICS_SETTINGS.md).

## Troubleshooting

| Problem | First thing to try |
|---|---|
| PLAY is grey | Press **Fix it: Game setup**; the button also says why |
| The game is not found | Choose the folder that holds **both** `eboot.bin` and `sce_sys` |
| Black screen after PLAY | Wait about 40 seconds the first time. If it stays black, go back to the bundled GPU driver |
| Hot phone or falling FPS | Choose Performance (720p) or Saver (900p) and take off the case |

More problems and fixes are in the [troubleshooting guide](docs/en/TROUBLESHOOTING.md). Still stuck?
[Report a bug](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=bug_report.yml) ·
[Crash or performance](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=crash_performance.yml) ·
[Request a feature](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=feature_request.yml)

## Documentation

| | |
|---|---|
| [Installation](docs/en/INSTALLATION.md) | Requirements, preparing your game files, first start |
| [User guide](docs/en/USER_GUIDE.md) | The five pages of the app, game setup, languages, updates |
| [Supported versions](docs/en/SUPPORTED_VERSIONS.md) | USA and Europe editions, what works where |
| [Device compatibility](docs/COMPATIBILITY.md) | Tested phones, recommended settings, how to report yours |
| [Graphics settings](docs/en/GRAPHICS_SETTINGS.md) | Resolution presets, display modes, the device indicators |
| [Touch controls](docs/en/TOUCH_CONTROLS.md) | Hiding the controls, layouts, the editor, Sticky Hold |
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
