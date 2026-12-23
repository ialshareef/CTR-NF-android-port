# Installation

**English** · [العربية](../ar/INSTALLATION.md)

## Quick Start — Three Steps

1. **Install the app** (the APK from the [release page](https://github.com/ialshareef/CTR-NF-android-port/releases)) and open it.
2. **Add your game:** the app opens on **Game setup**. Press **Add Game: choose its folder…** and pick the folder of
   your own copy (the one with `eboot.bin` and `sce_sys`), or any folder above it. The app finds the game and reads its
   edition and version. **The game runs from that folder: nothing is copied, and the folder is only read.**
3. **Add the boot files, then press PLAY.** These three small files (about 62 MB) are made from your game by OCTR
   Nitro-Fueled **on a computer, once**: the phone cannot make them yet. Press **Import boot files from a folder…**
   and pick the folder you copied from the computer ([section 3](#3-boot-files-on-a-computer-once)). When every line
   is green, **PLAY** is enabled.

The Game setup page is new in the version after 0.8.3-beta. In 0.8.3-beta and earlier, copy the files by computer as
described in [section 6](#6-advanced-reference-folder-layout).

## Requirements

| | |
|---|---|
| Phone | **Snapdragon with Adreno 7xx** (the only tested phone is REDMAGIC 9 Pro, Adreno 750). Other GPUs are untested; Mali/PowerVR are not expected to work with the bundled Turnip driver. |
| Android | 11 or newer, 64-bit |
| Storage | The game (22 GB) stays where you keep it; the app adds the boot files (62 MB) and the shader cache (grows while you play). An optional copy into the app takes another 22 GB; the app checks the space first. |
| Computer | Once, for the boot files (OCTR Nitro-Fueled for PC, or this repository's `tools/prepare/prepare_boot.py` with an OCTR checkout). Optional for copying the game (USB cable and `adb`). |
| Your game | PS4 *CTR Nitro-Fueled*, update **1.21** merged. USA **CUSA13795**: supported. Europe **CUSA14876**: experimental, tested on one phone ([details](SUPPORTED_VERSIONS.md)). |
| Cooling | The game is heavy. At 1080p the phone's surface warms about 2 °C per minute; for long sessions use **Performance 720p** or **Saver 900p**. |

## 1. Install the app

1. Download the APK from the [release page](https://github.com/ialshareef/CTR-NF-android-port/releases).
2. Optionally, check it: `certutil -hashfile <file>.apk SHA256` (Windows) or `sha256sum` (Linux/macOS) must match
   `SHA256SUMS.txt`.
3. Install it: open it on the phone and allow installs from that source, or from a computer `adb install -r <file>.apk`.

**Updating:** install over the old version. Your game, boot files and saves stay. **Never uninstall to update:**
uninstalling deletes the whole app folder, including the game and your saves ([signing](SIGNING.md)).

## 2. Add your game

### In the app (Game setup)

The app shows **Game setup** by itself while it has no game. Later, open it from **Play → Game setup…**.

1. Keep the game in its own folder in the phone's storage, for example `Download/CTR` or `Games/CTR`.
2. Press **Add Game: choose its folder…**. Android's folder picker opens. Go into the folder that holds the game
   (for example open `Download`, then `CTR`) and press **Use this folder**, then **Allow**. The app may also find
   the game a few levels inside the folder you choose. The folder's name does not matter.

   Android does not let any app choose these folders themselves: the storage root, **`Download`**, `Android/data`
   and `Android/obb` (the picker greys out **Use this folder** there). So do not leave the game files loose in
   `Download`: give them a folder of their own (the picker's menu can also create a new folder).
3. The app reads the title ID and version from `sce_sys/param.sfo`. It never decides the edition from a folder's
   name. If it finds exactly one supported game (USA or Europe, version 01.21), it adds it at once; if it finds
   several, it lists them and you press **Use this game from its folder (no copy)** on the one to play.
4. The game now **runs from its original folder**; Game setup says so ("Runs from: its original folder: …").

The app keeps a **read-only** permission for that folder. It never writes to it, never renames, moves or deletes
anything in it, and never copies it unless you ask. Before every start (PLAY) the app checks the folder is still
there and readable, checks the executable's fingerprint again if the file changed, and lists the folder for the
emulator (a few seconds at most); then the game starts.

**If the folder is moved, renamed or deleted, or the permission is lost** (for example after clearing the app's
permissions), Game setup says so and offers **Fix it: pick the folder again…**. Pick the folder where it is now: the
saves, boot files and settings are unchanged.

**How it works:** the emulator cannot open a picked folder by path, so the app opens each file the game asks for
(through Android's document interface, read only) and hands the open file to the emulator, which then reads it as
usual. Directory listings and file sizes come from a list the app makes before the start.

**Optional: a copy inside the app.** Under the game found, **Optional: copy it into the app…** copies the game to
`files/game-<TITLE ID>/` (22 GB more, 10 to 30 minutes). It is not normally needed; use it only if reading from the
folder turns out slow on your phone (**Measure reading speed from the folder** under Settings → Files and shader cache compares the two) or if
you want to remove the original. The app checks free space first; **Stop** can be pressed at any time and **Continue
the copy** goes on later, also after the app was closed. The original folder is only read. When the copy is complete
it becomes the one in use, and Game setup says "Runs from: a copy inside the app"; you can switch back to the
original folder there at any time.

### By computer instead

Copy the game folder into the app's folder with a USB cable. Any folder name works, up to three levels deep:

```
adb push "<your game folder>" /sdcard/Android/data/dev.ctrnf.testapp/files/game
```

`files/game/`, `files/game/ctrnf/`, `files/game-CUSA13795/` or `files/My CTR/` are all found. Open the app once before
copying, so that `Android/data/dev.ctrnf.testapp/files/` exists. Many file managers cannot write into `Android/data` on
Android 11 and later; `adb` can.

### Recommended folder layout

Keep your copies in one place on the phone's storage, one folder per edition (create the folders yourself):

```
game/CTR-Port/
├── EU/    European copy (CUSA14876 v1.21)
└── US/    USA copy (CUSA13795 v1.21)
```

Then, in **Game setup → Edition folders**, use **Choose the USA folder…** (or the European one). The app checks the
game's own files to recognise the edition; the folder names are only for you, and folders elsewhere work too.
Coming from 0.8.x? Nothing to do: your current folder keeps working and is listed under its edition. To move to the
new layout, copy (don't move) your game into the new folder, choose it, check that it plays, and only then delete the
old copy yourself if you want the space back.

### A second edition

To have USA and Europe both, add the other one with **Edition folders** or **Choose another game folder…**. Game setup lists the original
folder and any copies inside the app, and you choose the one to play. Each edition keeps its own saves
(`savedata/1/<TITLE ID>/`), its own boot files (`boot-<TITLE ID>/`) and its own shader cache. They are never mixed.

## 3. Boot files (on a computer, once)

The game starts from three files that OCTR Nitro-Fueled makes from **your** executable:

| File | Made by | Size |
|---|---|---|
| `boot-linked.bin` | OCTR's boot cache (`scripts/boot_cache.py`): the executable with its libraries linked | about 62 MB |
| `import_names.txt` | OCTR `tools/gen_import_names.py` | about 37 KB |
| `content.bin` | OCTR `scripts/content_profile.py`: the game type and the DLC you own | under 1 KB |

**The app cannot make them on the phone yet:** OCTR's tools are Python programs and the app does not include Python.
One of these ways, once per edition:

**A. With this repository's tool** (Linux, macOS or WSL, with an OCTR Nitro-Fueled checkout):

```
python3 tools/prepare/prepare_boot.py "<your game folder>" --octr <OCTR checkout> --out OUT
```

It checks the edition and version, makes the three files with OCTR's own scripts (a few seconds), and writes
`OUT/boot-<TITLE ID>/` with a `boot.json` that records the executable's SHA-256. With `--push` it also copies the
folder to the phone by `adb`. `--dlc-dir` records your DLC packages in `content.bin`.

**B. With OCTR Nitro-Fueled for PC:** run it once on the same copy of the game until its menu appears, then close it.
Its `out` folder then holds `boot-cache/<TITLE ID>/<number>/boot-linked.bin` (with OCTR's `manifest.json`),
`import_names.txt` and `content.bin`.

Then copy the folder to the phone, into a folder of its own (for example `Download/CTR-boot`; Android does not let
the app choose `Download` itself), and in the app press **Game setup → Import boot files
from a folder…**. The app finds the files, checks that `boot-linked.bin` is OCTR output, and, when `boot.json` or
OCTR's `manifest.json` is beside it, checks that it was made from the executable of the game in use. Files made from
another executable (another copy or edition) are refused. Earlier boot files are kept beside the new ones, never
deleted.

If OCTR's `out` folder was used for both editions, use way A or run OCTR again for the edition you import:
`import_names.txt` and `content.bin` there are from the last run.

## 4. Optional: resolutions and mods

From this repository, on a computer:

```
python3 tools/mods/make_packages.py "<your game folder>/eboot.bin" OUT --octr <OCTR checkout>
adb push OUT/mods OUT/graphics /sdcard/Android/data/dev.ctrnf.testapp/files/
```

Without them the game runs at 1080p with no mods. The tool and the packages are for the USA edition only.

## 5. First start

On **Play** the card shows **Overall: Ready / Needs setup / Unsupported** and each part: game files, version, region,
boot files, GPU driver, graphics. When something is missing, PLAY says what and **Fix it: Game setup** opens the step
that fixes it. Before the start the app checks the game folder (a few seconds). The first start takes about 40 seconds
before the picture appears. In the first races the picture may
pause briefly when an effect appears for the first time: the shader cache is being built and is kept for later runs.

## 6. Advanced reference: folder layout

```
<the folder you picked>        eboot.bin, sce_sys/, ...  (22 GB, read where it is, never written)
Android/data/dev.ctrnf.testapp/files/
  game/ or game-<TITLE ID>/ or any folder up to 3 levels   only a copy made by the app or by computer (optional)
  boot/ or boot-<TITLE ID>/   boot-linked.bin, import_names.txt, content.bin, boot.json (optional)
  graphics/  mods/            optional packages (USA)
  settings/                   app settings (app.properties: game_source=folder with folder_tree/folder_doc for the
                              picked folder, or game_source=internal with game_dir for a copy)
```

- The game in use is the picked folder when `game_source=folder`; otherwise `game_dir` if set, else `files/game/` if
  it is a game, else the only game found in the app's folder.
- Boot files: `boot-<TITLE ID>/` first, then `boot/`. A bare `boot/` without `boot.json` is used only with `files/game/`
  (or a folder inside it) or when there is a single game, so a second edition never takes the first one's files.
- A folder being copied by the app holds `.ctrnf-importing` and is not used until the copy is complete.
