# Mods and render resolutions for the Android test app

The app (`port/app/Mods.java`, `Launcher.java`) reads packages from its external files folder on the phone:

```
/sdcard/Android/data/dev.ctrnf.testapp/files/
  mods/<id>/mod.json   (+ patches.bin)    one folder per mod
  graphics/graphics.json, render-<res>.bin
  settings/                               the user's choices (written by the app)
  saves/mods-<ids>/                       progress of sessions with save-changing mods
```

Build them from **your own** decrypted `eboot.bin` (USA 1.21, CUSA13795) with OCTR's checkout:

```
python3 tools/mods/make_packages.py /path/to/eboot.bin OUT_DIR --octr ~/Projects/octr-android
adb push OUT_DIR/mods /sdcard/Android/data/dev.ctrnf.testapp/files/
adb push OUT_DIR/graphics /sdcard/Android/data/dev.ctrnf.testapp/files/
```

Nothing built here goes into the repository or the APK.

**European edition (CUSA14876 1.21).** Run the same command on the EU `eboot.bin`, with its `sce_sys/param.sfo`
beside it (the tool reads the edition from it). It builds the resolution files and the Unlock Everything mod, each into
the European edition's own folder. It makes no 60 FPS mod for this edition (not approved, `analysis/EU_PARITY.md`):

```
python3 tools/mods/make_packages.py /path/to/EU/eboot.bin OUT_DIR --octr ~/Projects/octr-android
adb push OUT_DIR/graphics-CUSA14876 /sdcard/Android/data/dev.ctrnf.testapp/files/
adb push OUT_DIR/mods-CUSA14876 /sdcard/Android/data/dev.ctrnf.testapp/files/
```

The patch sites are found by OCTR's code signatures (each must match exactly once), never by USA addresses; the app
uses the files only for the executable whose SHA-256 is in their `graphics.json`. Analysis and the device test:
`analysis/EU_720P_INVESTIGATION.md`. Resolution files need CTR port 0.9.1-beta or newer; European mods need
0.9.6-beta or newer.

Mods made for OCTR's PC port (*OCTR Mod Package 2*) are another format, added on the phone from a ZIP or RAR file: `ModPackage.java`
reads and checks them, `ModBuild.java` and `ModArchive.java` make what the loader gets (`patches.bin`, and for each archive a
`.bbpatch` file named in `BB_ARCHIVE_PATCHES`). New and replaced files (racers, tracks, sounds) reach the game through the loader's
`BB_MOD_FILE_MAP`. `ModJoin.java` puts the mods that are on together: update archives get the next free numbers, `ModRacers.java` merges
the lists of racers. `ModSource.java` is the list and the downloads from GameBanana. `ModRar.java` turns a RAR file into a ZIP file with the reader in
`port/app/rar` (libarchive; tried by `tests/launcher/rar.sh`). `tests/launcher/mod-compare.sh` (one package) and
`tests/launcher/join-compare.sh` (merged racers) compare the results with OCTR's own scripts, byte for byte, with a game folder of yours.

## mod.json (format 1)

```json
{
  "format": 1,
  "id": "unlock-everything",            // = folder name, [a-z0-9_-]
  "name": "Unlock Everything", "version": "1.0", "author": "...",
  "description": "...",                 // English: shown for every interface language but Arabic
  "description_ar": "...",              // optional, Arabic: shown for the Arabic interface (from 0.9.2)
  "game": {"title": "CUSA13795", "version": "01.21", "eboot_sha256": "<sha256 of game/eboot.bin>"},
  "patch": "patches.bin",               // optional: the loader's BBPATCH2 byte writes
  "settings": {"patch_60fps": "1"},     // optional: allowed bbport.ini keys only
  "env": {"BB_VBLANK_HZ": "480"},       // optional: allowed environment values only
  "save": "separate",                   // "none", or "separate": the mod gets its own save folder
  "conflicts": ["other-id"]             // optional
}
```

Rules the app enforces at every start (a mod that breaks one is left out, with a line in `game.log`; the game still
starts):

- `format` 1 only; `title` must be the edition of the game in use (CUSA13795 or CUSA14876), `version` 01.21.
- A mod with `patch` must name the SHA-256 of the user's `game/eboot.bin`; the file must parse as BBPATCH2.
- `settings` keys: `patch_60fps`, `patch_no_motion_blur`, `fps_limit`. `env` keys: `BB_VBLANK_HZ`. Nothing else.
- Two mods that write the same bytes, set one setting differently, or list each other in `conflicts`: the later one
  (by id) is left out.
- No package runs code, and none replaces a game file.
