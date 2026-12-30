# Supported game versions

**English** · [العربية](../ar/SUPPORTED_VERSIONS.md)

| Edition | Title ID | Version | Status |
|---|---|---|---|
| USA | **CUSA13795** | **1.21** (update merged) | **Supported and tested** on Android |
| Europe | **CUSA14876** | 1.21 | **Supported and tested** on Android |
| Any | any | other than 1.21 | Refused, with the reason shown |

## How the region is detected

The app reads `TITLE_ID` and `APP_VER` from your game's `sce_sys/param.sfo`. It doesn't rely on folder names. The
**Play** page shows the result ("Region: USA" or "Europe"). If the file is missing or the title isn't a known
*CTR Nitro-Fueled* edition, the app says so and doesn't start. **Change region…** counts
only when the files don't say which edition they are: otherwise the loader, the saves and the trophies all follow the
title ID in `param.sfo`.

## What differs between USA and Europe

| | USA CUSA13795 | Europe CUSA14876 |
|---|---|---|
| Executable (`eboot.bin`) | the one OCTR and this port were developed and tested on | the same game code, built less than a minute earlier: up to 0x40 bytes lower from one function on. Only that function (loading a kart's character) was compiled differently ([how this was measured](../../analysis/EU_PARITY.md)) |
| Game data | – | other voice and sound packs (the European ones are larger), slightly different track and character packs |
| Languages in the game | from 1.4.0: English, French (Canada), Spanish (Latin America), Portuguese (Brazil) | from 1.4.0: English, French, German, Spanish, Italian, Arabic |
| OCTR (PC) | supported | marked experimental by OCTR itself |
| Resolution patches | available (compiled for the USA executable's exact bytes) | from 0.9.1-beta: made from **your own** European executable (`graphics-CUSA14876/`, see below); without them 1080p |
| Motion blur off | available | from 0.9.6-beta (0.9.5-beta and earlier leave blur on) |
| Mods | available (`mods/`) | from 0.9.6-beta: *Unlock Everything*, made from **your own** European executable (`mods-CUSA14876/`). A mod made for one edition is always refused on the other |
| 45 FPS (from 1.1.0) | experimental, opt-in: 7 test races without a GPU error | experimental, opt-in: 3 test races without a GPU error |
| 60 FPS | experimental, opt-in | experimental, opt-in, from 1.5.0. In earlier tests at 480p 3 of 17 sessions stopped with a GPU error; it did not come back in the short sessions of 1.5.0 at 180p, 360p and 480p, but they are too few to call it gone. It may happen on the USA edition too |
| Saves | `savedata/1/CUSA13795/` | `savedata/1/CUSA14876/`, kept separate, never converted |
| Trophies | `trophies/CUSA13795/` | `trophies/CUSA14876/` |
| Boot files | made on the phone from the USA copy (from 1.1.0) | made on the phone from the **European** copy (from 1.1.0) |

## Setting up the European edition

Both editions were tested on one phone model, the REDMAGIC 9 Pro. To set up the European one, and tell us how it runs on yours:

1. Set up the game as usual (Game setup → Edition folders, recommended `game/CTR-Port/EU`) and press **Prepare game files**
   (from 1.1.0): it makes the boot files, the resolution files and the *Unlock Everything* mod from your European copy.
2. In 1.0.0 and earlier these come from a computer ([installation](INSTALLATION.md#or-on-a-computer)). They are used only for the
   exact executable they were made from, and USA files are refused.
3. Report what happens with the [feedback form](BETA_TESTING.md#feedback-form), including `game.log`.
