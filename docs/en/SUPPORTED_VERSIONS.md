# Supported game versions

**English** · [العربية](../ar/SUPPORTED_VERSIONS.md)

| Edition | Title ID | Version | Status |
|---|---|---|---|
| USA | **CUSA13795** | **1.21** (update merged) | **Supported and tested** on Android |
| Europe | CUSA14876 | 1.21 | **Experimental.** Tested on one phone (REDMAGIC 9 Pro): menus and races at 30 FPS, at 1080p and, from 0.9.1-beta, at 720p |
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
| Resolution patches | available (compiled for the USA executable's exact bytes) | from 0.9.1-beta: made from **your own** European executable (`graphics-CUSA14876/`, see below); without them 1080p |
| Motion blur off | available | from 0.9.6-beta (0.9.5-beta and earlier leave blur on) |
| Mods | available (`mods/`) | from 0.9.6-beta: *Unlock Everything*, made from **your own** European executable (`mods-CUSA14876/`). A mod made for one edition is always refused on the other |
| 60 FPS | experimental, opt-in | **not available**: 2 of 8 test sessions stopped with a GPU error, and the kart does not drive quite the same as at 30 FPS |
| Saves | `savedata/1/CUSA13795/` | `savedata/1/CUSA14876/`, kept separate, never converted |
| Trophies | `trophies/CUSA13795/` | `trophies/CUSA14876/` |
| Boot files | from OCTR PC run on the USA copy | must come from OCTR PC run on the **European** copy |

## Testing the European edition

Tested so far on one phone only. Boot files must come from OCTR (PC) run on the **European** copy. To help:

1. Set up the game as usual (Game setup → Edition folders, recommended `game/CTR-Port/EU`) and import its boot files.
2. For 720p (Performance preset, 0.9.1-beta or newer): on a computer, run `tools/mods/make_packages.py` on your European
   `eboot.bin` with its `sce_sys/param.sfo` beside it, and copy the folder `graphics-CUSA14876/` it makes into
   `Android/data/dev.ctrnf.testapp/files/` ([details](../../tools/mods/README.md)). The app uses these files only for the exact
   executable they were made from.
3. For mods (0.9.6-beta or newer): the same command also makes `mods-CUSA14876/`; copy it to the same place. Never copy USA
   mods for the European edition: the app refuses them.
4. Report what happens with the [feedback form](BETA_TESTING.md#feedback-form), including `game.log`.
