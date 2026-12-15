# CTR Nitro-Fueled on Android

**English** · [العربية](README_AR.md)

An open-source project that runs **your own PS4 copy** of *Crash Team Racing Nitro-Fueled* on Android phones. It brings
the [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) PC loader to ARM64, with the FEX JIT, the shadPS4 renderer
and Mesa Turnip on Vulkan.

> **Public beta.** The game itself is not included. You need your own legal dump of the game (PS4, USA, **CUSA13795**,
> update **1.21**). Nothing in this project downloads game files. This project is not affiliated with Activision,
> Beenox or Sony.

## Status (0.7-beta, 2026-12-15)

| | |
|---|---|
| Runs | Adventure, races and menus, at a steady **30 FPS** in races (the game's own target) |
| Tested on | REDMAGIC 9 Pro (Snapdragon 8 Gen 3, Adreno 750, Android 16) only. Other phones are not tested yet: [tell us](docs/en/BETA_TESTING.md) |
| Game version | USA CUSA13795 v1.21: **supported**. Europe CUSA14876: detected, but **experimental and untested** ([details](docs/en/SUPPORTED_VERSIONS.md)) |
| Controls | Touch (editable layouts) and Bluetooth/USB gamepads |
| Online | Not available on Android |

## Documentation

| | |
|---|---|
| [Installation](docs/en/INSTALLATION.md) | Requirements, preparing your game files, first start |
| [User guide](docs/en/USER_GUIDE.md) | The launcher, settings, gamepad, mods, saves, tools |
| [Supported versions](docs/en/SUPPORTED_VERSIONS.md) | USA and Europe editions, what works where |
| [Troubleshooting](docs/en/TROUBLESHOOTING.md) | Black screen, heat, crashes, logs |
| [Beta testing](docs/en/BETA_TESTING.md) | How to test and send feedback |
| [Changelog](docs/en/CHANGELOG.md) | What changed in each version |
| [Project overview](docs/en/PROJECT_OVERVIEW.md) | How it works, architecture, reports |
| [Signing](docs/en/SIGNING.md) | How releases are signed and updated |

## Download

Get the APK from [Releases](https://github.com/ialshareef/CTR-NF-android-port/releases) and check it against
`SHA256SUMS.txt`. To update, install over your current version. **Don't uninstall first:** uninstalling deletes the
game files and saves inside the app's folder.

## Licence and source

The project is licensed under [GPL-2.0-or-later](LICENSE). The libraries in the APK and their licences are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Each release includes the complete corresponding source as a
`-source.tar.xz` archive; [SOURCE.md](SOURCE.md) explains how to build it.
