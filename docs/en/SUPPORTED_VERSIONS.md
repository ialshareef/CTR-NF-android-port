# Supported game versions

**English** · [العربية](../ar/SUPPORTED_VERSIONS.md)

| Edition | Title ID | Version | Status |
|---|---|---|---|
| USA | **CUSA13795** | **1.21** (update merged) | **Supported and tested** on Android |
| Europe | CUSA14876 | 1.21 | **Experimental, untested.** The app detects it and lets it start, but no one has run it on Android yet |
| Any | any | other than 1.21 | Refused, with the reason shown |

## How the region is detected

The app reads `TITLE_ID` and `APP_VER` from your game's `sce_sys/param.sfo`. It doesn't rely on folder names. The
**Play** page shows the result ("Region: USA" or "Europe"). If the file is missing or the title isn't a known
*CTR Nitro-Fueled* edition, the app says so and doesn't start. A manual region choice isn't offered: the loader, the
saves and the trophies all follow the title ID in `param.sfo`, so a choice in the app couldn't change what actually
runs.

## What differs between USA and Europe

| | USA CUSA13795 | Europe CUSA14876 |
|---|---|---|
| Executable (`eboot.bin`) | the one OCTR and this port were developed and tested on | a different build, with different code addresses |
| OCTR (PC) | supported | marked experimental by OCTR itself |
| Resolution patches, no-motion-blur, mods | available (compiled for the USA executable's exact bytes) | **not applied**: the app refuses them and names the reason |
| Saves | `savedata/1/CUSA13795/` | `savedata/1/CUSA14876/`, kept separate, never converted |
| Trophies | `trophies/CUSA13795/` | `trophies/CUSA14876/` |
| Boot files | from OCTR PC run on the USA copy | must come from OCTR PC run on the **European** copy |

## Testing the European edition

We don't have the European files, so it hasn't been tested. If you own it and want to help:

1. On the PC, run OCTR Nitro-Fueled once on your CUSA14876 v1.21 copy, and copy its boot files (see
   [Installation](INSTALLATION.md)).
2. Put the game in `files/game/` and the boot files in `files/boot/`. The Play page should show "Region: Europe
   (experimental)".
3. Leave mods and the Performance/Saver/Quality/Ultra presets off; only Balanced 1080p applies.
4. Report what happens with the [feedback form](BETA_TESTING.md#feedback-form), including `game.log`.
