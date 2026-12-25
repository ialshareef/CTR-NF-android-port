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

## Adding a mod from a file (not in a release yet)

Mods made for OCTR's PC port can be added when they are in its *OCTR Mod Package 2* format (the ZIP has a `mod.json` with
`"schemaVersion": 2`).

1. Download the mod's ZIP file in the phone's browser, from its author's page.
2. **Saves & Mods → Mods → Add a mod from a ZIP file**, and pick it. The app checks every file in it against the mod's own
   list. Nothing is turned on.
3. Open **Mod options** if the mod has any, then turn the mod on. The app reads your own game and makes the mod's changes from
   it: every place the mod changes must hold exactly what the mod was made for. If one does not, the mod stays off and the
   app names the place.

Good to know:

- **Such a mod may put program code into the game.** The checks show that it fits your game, not that it is
  harmless. Turn on only what you trust.
- It always plays on its own save (`saves/mods-<IDs>/`), and your game files are never changed.
- Changed options are used from the next **PLAY**, which makes the mod's files again.
- Two mods that change the same archive of the game cannot be on together yet.
- Supported: pictures and other entries of the game's archives, changes to the executable, options. Not supported yet: whole new
  archives (most characters and tracks), shaders, settings, mods that need another mod. The app says which one is missing.
- A mod is for one edition: a USA mod is refused on the European game.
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

- *Refused: made for another executable*: your `eboot.bin` is not the one the mod was made for. Rebuild the package
  from your own files.
- The game starts but a mod has no effect: copy the run log (**Settings → Run log and diagnostics**) and look for `mods:` lines.
- **Settings → Restore Defaults** turns every mod off and never touches saves or game files.
