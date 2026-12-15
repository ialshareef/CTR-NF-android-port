# Installation

**English** · [العربية](../ar/INSTALLATION.md)

## Requirements

| | |
|---|---|
| Phone | **Snapdragon with Adreno 7xx** (the only tested phone is REDMAGIC 9 Pro, Adreno 750). Other GPUs are untested; Mali/PowerVR are not expected to work with the bundled Turnip driver. |
| Android | 11 or newer, 64-bit |
| Storage | About 23 GB free (game 22 GB + boot files 62 MB) |
| Computer | Used once, to prepare files: OCTR Nitro-Fueled for PC, your game dump, and `adb` (Android platform-tools) |
| Your game | PS4 *CTR Nitro-Fueled*, USA **CUSA13795**, with update **1.21** merged |
| Cooling | The game is heavy. At 1080p the phone's surface warms about 2 °C per minute; for long sessions use the **Saver 900p** preset (26 % less power than 1080p in our test). |

## 1. Install the app

1. Download `CTR-NF-Android-0.7-beta.apk` from the [release page](https://github.com/ialshareef/CTR-NF-android-port/releases).
2. Optionally, check it: `certutil -hashfile CTR-NF-Android-0.7-beta.apk SHA256` (Windows) or `sha256sum` (Linux/macOS)
   must match `SHA256SUMS.txt`.
3. Install it. Either open it on the phone and allow installs from that source, or from a computer:
   `adb install -r CTR-NF-Android-0.7-beta.apk`
4. Open the app **once**, then close it. This creates `Android/data/dev.ctrnf.testapp/files/`.

**Updating from 0.5 or 0.6:** install over it (`adb install -r`, or open the APK). Your files and saves stay where they
are. 0.7 is signed with the project's release key and carries proof that it replaces the old test key
([details](SIGNING.md)). **Never uninstall to update.** Uninstalling deletes the whole app folder, including the game and
your saves.

## 2. Prepare your game files (on a computer, once)

Everything comes from your own copy:

1. **Game folder:** your extracted CUSA13795 with update 1.21 merged, i.e. the folder containing `eboot.bin` and
   `sce_sys/`.
2. **Boot files:** run **OCTR Nitro-Fueled for PC** once on the same copy until the menu appears, then close it. From
   its folder copy:
   - `out/boot-cache/CUSA13795/<long number>/boot-linked.bin`
   - `out/import_names.txt`
   - `out/content.bin` (this also records the DLC you own; see the [user guide](USER_GUIDE.md#dlc))
3. **Optional, resolutions and mods:** from this repository:
   `python3 tools/mods/make_packages.py /path/to/game/eboot.bin OUT --octr <OCTR checkout>`
   This creates `OUT/mods` and `OUT/graphics`. Without them the game runs at 1080p only, with no mods. The tool
   refuses a game that isn't the USA edition.

## 3. Copy the files to the phone

```
adb push <game folder>/.  /sdcard/Android/data/dev.ctrnf.testapp/files/game/
adb shell mkdir -p /sdcard/Android/data/dev.ctrnf.testapp/files/boot
adb push boot-linked.bin import_names.txt content.bin /sdcard/Android/data/dev.ctrnf.testapp/files/boot/
adb push OUT/mods OUT/graphics /sdcard/Android/data/dev.ctrnf.testapp/files/        (optional)
```

The result:

```
Android/data/dev.ctrnf.testapp/files/
  game/   eboot.bin, sce_sys/, ...   (22 GB)
  boot/   boot-linked.bin, import_names.txt, content.bin
  mods/ graphics/                    (optional)
```

## 4. First start

Open the app. The **Play** page shows each file's status: game files, version, region, boot files, driver. When all are
green, press **PLAY**. The first start takes about 40 seconds before the picture appears. If something is missing, the
PLAY button says what, and **Tools → File verification** lists every file.
