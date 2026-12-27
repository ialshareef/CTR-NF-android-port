# Mods guide

**English** · [العربية](../ar/MODS_GUIDE.md)

Mods are optional. With every mod off, the game starts exactly as the PS4 game does: no patch and no settings file.

## What a mod is

A mod is a folder `mods/<ID>/` in the app's files folder (`Android/data/dev.ctrnf.testapp/files/`) with:

| File | Contents |
|---|---|
| `mod.json` | name, version, author, description, the game it is for (title ID, version, the SHA-256 of the executable), its settings, conflicts and how it treats saves |
| `patches.bin` | optional: byte changes, each checked against your own executable before it is applied |

This is this project's own format. Such a mod can hold only byte writes checked against your own `eboot.bin`, plus a few settings from a
short allowed list (`patch_60fps`, `patch_no_motion_blur`, `fps_limit`, `BB_VBLANK_HZ`).

*Unlock Everything* is made on the phone from your own game: **Game setup → Prepare game files** (from 1.1.0), or on a PC with
`tools/mods/make_packages.py`. The project ships no game
code or data.

## Adding a mod from a file (from 1.3.0)

Mods made for OCTR's PC port can be added: those in its *OCTR Mod Package 2* format (the ZIP has a `mod.json` with
`"schemaVersion": 2`), and files that hold only game archives (`.pak`). The file may be a ZIP or a RAR (versions 4 and 5).
A RAR file with a password, or split into parts, cannot be added.

1. Get the mod, in one of two ways. Either way the app checks it, and nothing is turned on:
   - **Saves & Mods → Mods → Browse mods on GameBanana**: the site's list for this game, newest first. **Add** downloads the
     file (it can be cancelled), compares it with the checksum the site states, and adds it. Only files that passed the
     site's own scans are offered. A mod's name opens its page. The list is asked for only when you open this page.
   - **Add a mod from a ZIP or RAR file**: a file you downloaded yourself.
2. The app checks every file in the package against the mod's own list.
3. Open **Mod options** if the mod has any, then turn the mod on. The app reads your own game and makes the mod's changes from
   it: every place the mod changes must hold exactly what the mod was made for. If one does not, the mod stays off and the
   app names the place.

Good to know:

- **Such a mod may put program code into the game.** The checks show that it fits your game, not that it is
  harmless. Turn on only what you trust.
- It always plays on its own save (`saves/mods-<IDs>/`), and your game files are never changed.
- Changed options are used from the next **PLAY**, which makes the mod's files again.
- **Several mods together:** any number of characters (the app makes one list with all of them, and leaves out a character
  whose files are in no mod that is on), a track with characters, and mods that change different parts of one archive. Not together: two
  tracks, or any two mods that change the same part. The app says which mod is in the way.
- Supported: characters, tracks, sounds, pictures and texts, changes to the executable, options. Not supported: shaders,
  settings, mods that need another mod, patches on their own (`.xml`). The app says what is missing.
- A mod without a `mod.json` is shown by its file's name. The app cannot tell what it does.
- Large mods need room: the app asks for three times the file's size (six times for a RAR), and 200 MB more.
- A mod is for one edition: a USA mod is refused on the European game. A mod that holds only game archives names no edition; the app says so.
- **Tracks on the European game (from 1.4.0-beta.1):** files a track expects from the USA game are taken from your own game. This needs about 210 MB, removed
  again when no mod needs it. On a phone this was tried with one track only, Neo Bowser City 1.3.1, and not in a whole race.
- **Tracks locked for OCTR's PC version** are refused: only that program can open them. Ask the author for an unlocked copy.
- The project ships none of these mods. Their authors' licences apply.

## Turning mods on and off

**Saves & Mods → Mods**:

1. Each mod shows its status: on, off, or refused with the reason.
2. Tap the switch to turn it on or off. Turning a mod **on** asks you to confirm (**Turn on** / **Cancel**); turning
   it off does not. The change applies at the next **PLAY**.
3. A mod is refused, never half-applied, when:
   - it was made for another executable, another version or another region;
   - its file is damaged;
   - it conflicts with a mod that is already on.

   Refused mods are left out of that start with a line in `game.log`, and the game still starts.

## Regions

Each mod is made for one edition and is refused on the other: the two executables have different addresses.

| Edition | Folder | Mods |
|---|---|---|
| USA 1.21 (CUSA13795) | `mods/` | Unlock Everything, 60 FPS (experimental) |
| Europe 1.21 (CUSA14876), from 0.9.6-beta | `mods-CUSA14876/` | Unlock Everything |

Each edition keeps its own on/off choices. In 0.9.5-beta and earlier no mod is applied to the European edition.

## Saves

A mod that changes progress, for example *unlock everything*, plays on its own save folder
(`saves/mods-<IDs>/`). Your normal save is never mixed with it. Turn the mod off to go back to your own progress.

## Troubleshooting

- *This will not finish loading* (from 1.4.0-beta.1): the game could not load a file, usually one the mod lacks; the message names both. **Exit Game**, then
  turn the mod off or try another version of it. Your game files and save are unchanged.
- *Refused: made for another executable*: your `eboot.bin` is not the one the mod was made for. Rebuild the package
  from your own files.
- The game starts but a mod has no effect: copy the run log (**Settings → Run log and diagnostics**) and look for `mods:` lines.
- **Settings → Restore Defaults** turns every mod off and never touches saves or game files.
