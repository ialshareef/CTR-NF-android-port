# User guide

**English** · [العربية](../ar/USER_GUIDE.md)

The app is called **CTR port** on the phone's home screen (from 0.9.0-beta; the package and the app's folders are
unchanged, so updating keeps everything). The launcher is its start screen, with six pages: **Play**, **Drivers**, **Graphics**,
**Controls**, **Saves & Mods** and **Settings** (from 1.3.0; before that the drivers were on the Graphics page). It opens on the main menu:
**PLAY** and a button for each page. On the other pages they are in a bar at the bottom in portrait and in a list at the side in
landscape; the Back button returns to the main menu. Rarely needed settings and long explanations are folded: tap a line with **▸** to open it.

This guide describes **1.4.0-beta.1**. In 1.0.0 the pages were rearranged, and nothing was removed; these moved:

| In 0.9.6-beta and earlier | From 1.0.0 |
|---|---|
| Settings → Graphics, Display, GPU driver, Performance | **Graphics** |
| Settings → Touch; Gamepad | **Controls** |
| Saves; Mods; DLC; Achievements | **Saves & Mods** |
| Settings → Language, Defaults; About; Tools; Online | **Settings** |
| Run log on the Play page | **Settings → Run log and diagnostics** |

## Languages

The **🌐** button at the top right (and **Settings → Language**) lists 13 languages by their own names, in the order of
their English names: Arabic, Chinese (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese,
Korean, Polish, Portuguese, Russian, Spanish.

- Arabic is laid out right to left; all the others left to right.
- On first start the app follows the phone's language (English if the phone's language is not in the list). Your choice
  is saved and kept by updates.
- From 0.9.6-beta **every text of the app is in the language you choose**, including the names and descriptions of the
  project's own mods. The eleven languages beyond Arabic and English were drafted with an AI assistant and have not been
  reviewed by native speakers yet: corrections are welcome
  ([feature request](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=feature_request.yml)).
- These stay as they were written: licences, the run log, messages from Android itself, the trophies' official names, and
  the name and description of a mod made by someone else. The game has its own language setting.
- The coverage per language is in [tools/i18n/REPORT.md](../../tools/i18n/REPORT.md).

### Game language (from 1.4.0-beta.1)

**Settings → Game language** sets the texts and voices inside the game, apart from the language of the app. It lists only what your edition has: English,
French, German, Spanish, Italian and Arabic (Europe), or English, French (Canada), Spanish (Latin America) and Portuguese (Brazil) (USA). Each edition
keeps its own choice, English at first. It is used from the next **PLAY**, and saves are not touched.

## Game setup

Shown by itself while the app finds no game, and from **Play → Game setup…** at any time. Each step is worked out from
the files every time, so a step already done shows as done and is not repeated.

| Step | What it does |
|---|---|
| Overall | **Ready**, **Needs setup** (something can still be added or chosen) or **Unsupported** (another title, or not version 1.21) |
| 1. Game files | Where the game runs from: **its original folder** (the default: read in place, never copied or written) or **a copy inside the app**, with edition and version. **Add Game: choose its folder…** picks a folder with Android's picker and finds the game inside (any name, a few levels down); a single supported game is added at once, several are listed (**Use this game from its folder (no copy)**). **Optional: copy it into the app…** makes an internal copy (22 GB more; **Stop** and **Continue the copy** at any time). With more than one, choose the one to play. If the folder was moved or the permission lost: **Fix it: pick the folder again…**. In **Settings → Files and shader cache**, **Measure reading speed from the folder** compares the folder with an internal copy, when there is one. |
| 2. Executable fingerprint | The SHA-256 of `eboot.bin`, computed once (about a second): USA 1.21, Europe 1.21, or unknown |
| 3. Boot files | The three files the game starts from, and whether they were made from this executable. **Prepare game files** makes them on the phone in a few seconds, with the files of step 4; files already right are left alone. **Import boot files from a folder…** takes ones made on a computer instead ([installation](INSTALLATION.md#3-boot-resolution-and-mod-files)). |
| 4. Resolution and mod files | Made by **Prepare game files** too: the resolutions other than 1080p, and the *Unlock Everything* mod (off until you turn it on). Without them the game runs at 1080p |
| 5. GPU driver | The driver in use |
| 6. Shader cache | The Vulkan shader cache: its size for this edition. Made on the phone while you play, and kept. It is not the boot files (step 3) nor FEX's JIT disk cache (off by default, nothing to do). |

Your own folders are only read: the app never writes to, renames or deletes anything outside its own folder.

### Edition folders (USA and Europe)

The Game setup page also has **Edition folders**: one place for each edition, so both can stay set up and you switch
with **Play this edition**. The recommended layout, on the phone's storage (you create it yourself, for example in
the Files app; the app never creates, moves or deletes folders):

```
game/CTR-Port/
├── EU/    your European copy (CUSA14876, version 1.21)
└── US/    your USA copy (CUSA13795, version 1.21)
```

- **Choose the European folder…** / **Choose the USA folder…** opens Android's folder picker. The edition is
  recognised from the game's own files (`param.sfo` and the `eboot.bin` fingerprint), **never from the folder's
  name**: a USA copy in a folder called `EU` is refused for the European place, and nothing is changed.
- A folder is kept only after its files are checked: exactly one copy of that edition, version 1.21, and a
  fingerprint that matches the edition. Otherwise the message starts with **Not done** and the previous setup stays.
- Any folder works, not only the recommended layout: the names are a suggestion for keeping things tidy.
- **Folders you set up before 0.9.0-beta keep working.** The app files your current game folder under its edition
  the first time it starts, without moving or changing anything. A new folder for an edition replaces the old entry
  only after the new one passed the checks; the old folder itself is never touched.
- Each edition keeps its own saves, boot files, shader cache and settings; choosing one never changes the other.

## Play

The card shows what matters before a start: the game's **edition** and version, the **boot files** (3 of 3) and the
**graphics** in use. Below it are **Game setup…** and **Change region…** (the region is used only when the files do not say
which edition they are).

**Player name** is the name the game shows for you, **Player** until you choose one. Touch the card to change it: up to 16
characters, English letters, digits, spaces, `_` and `-`. The game uses it from its next start. It is kept in the app's settings
only (**Restore Defaults** keeps it too); saves and game files are not changed.

**▸ Details** lists the rest:

| Line | Meaning |
|---|---|
| Overall | Ready, Needs setup or Unsupported |
| Game files | ready, or what is missing |
| Region | USA or Europe, detected from the title ID in `param.sfo` and, for USA 1.21, confirmed by the executable's SHA-256 (never from a folder name) |
| GPU driver | bundled Turnip (Mesa 26.3.2) or the driver you imported |
| Display, Mods, Controls, Frame pacing | the current choices |

**PLAY** starts the game. For a game in its original folder, the app first checks the folder and lists it (a few
seconds). If something is missing, the button is greyed out and names the problem, and **Fix it: Game
setup** (or **Why?** for an unsupported copy) opens the setup page.

In the game, **☰** (top left), the Back button or a gamepad's **Home/Mode** button opens the pause menu: Continue, Edit
Touch Controls, **Exit Game**. Exit Game asks for confirmation, waits for any save to finish, then returns to the
launcher.

At the top centre of the game screen:
- **👆 Hide controls** hides the touch controls (a gamepad keeps working; ☰ stays);
- below it, the **device indicators**. See [Graphics settings](GRAPHICS_SETTINGS.md#reading-the-device-indicators) and
  [Touch controls](TOUCH_CONTROLS.md).

A swipe inward from the right edge opens the
[quick settings](GRAPHICS_SETTINGS.md#quick-settings-while-playing) without stopping the game.

## Drivers

| Part | What it does |
|---|---|
| Installed, Download | Your GPU, the driver in use (bundled Turnip by default), and the drivers on your phone. Find, download, add, compare or delete drivers; if one fails, the app goes back to a safe one by itself. |
| Shader cache | **Export shader cache** writes this edition's cache to one `.zip` in a place you pick, then reads it back. **Import shader cache** checks every file first, shows what it found, and only then replaces the present cache; a damaged, cut-short or foreign file changes nothing. It fits the same edition and the same GPU. It is made from your own game's shaders: keep it for yourself, do not publish it. Deleting the cache stays under **Settings**. |

More: [GPU driver](DRIVER_INSTALLATION.md).

## Graphics

| Part | What it changes |
|---|---|
| Rendering resolution | 720p Performance, **900p Saver** (FSR 1 upscaled to 1080p), 1080p Native (default), 1440p Quality, 2160p Ultra, or your own values. A choice that cannot run says why. Lowering quality is never required; it's for heat and battery. |
| Smoothness | Frame limit (30; 45 or 60 FPS experimental, at 480p; 60 on the USA edition only), motion blur, and frame pacing (on by default, recommended) |
| Readings over the game (overlay) | One switch for all (on by default) and one for each reading: FPS, connection, temperatures, memory |
| Measurements while playing | The detailed measurement panel (off by default) |
| ▸ Display | Fit (default, no distortion), Stretch, Fill with crop, Integer scale, Custom aspect (4:3 … 21:9), and picture size. A live preview shows the result. |

More: [graphics settings](GRAPHICS_SETTINGS.md) and [GPU driver](DRIVER_INSTALLATION.md).

## Controls

### Touch controls

Choose a layout (Default, Compact, Custom 1, Custom 2) and open the editor, which moves, resizes and hides each control,
and changes its opacity. During a race, **Sticky Hold** can keep the buttons you choose pressed: [touch controls guide](TOUCH_CONTROLS.md).

### Gamepad

Bluetooth and USB (OTG) controllers are detected automatically and listed with their name and IDs.

- **Button test:** press any button or move a stick to see what the game receives.
- **Remapping:** tap a PS4 button, then press the controller button you want for it. *Restore default buttons* undoes
  this. Sticks and analog triggers stay on their axes.
- The game reads one controller (player 1). With several connected, any of them drives player 1.
- **The app itself by controller** (from 1.1.0): the D-pad or left stick moves a glowing frame, ✕ or A selects, ○ or B goes back to
  the main menu, L1 and R1 turn the pages. Dialogs and the pause menu work the same way. The touch controls editor is by touch only.
- The touch controls hide while you use a controller and come back when you touch the screen.

## Saves & Mods

### Saves

Each save sits in a folder named after its edition (CUSA13795 for USA, CUSA14876 for Europe), so the two editions never
mix. The page lists every save (main, and each mod's separate save) with its size and date.

- **Back up now:** copies the save to `Android/data/dev.ctrnf.testapp/files/save-backups/`. These copies keep the
  private permissions of the save, so a computer cannot copy them from there.
- **Export saves to a folder…** (to keep a copy off the phone): copies the main save, its automatic and manual backups
  and the mods' saves into a new folder `CTRNF-saves-<date-time>` inside a folder you choose, with `SHA256SUMS.txt`.
  In the picker, create or open a folder of your own (for example `Download/CTRNF-saves`; Android does not allow
  `Download` itself). Each copy is read back and checked against its original; the saves are not changed and no
  file is replaced. On a computer, check the copy with `sha256sum -c SHA256SUMS.txt`.
- **Export Save (USA / European)…** (from 0.9.1-beta, in **Export and restore a save**): copies one edition's save, its
  automatic and manual backups into a new folder `CTR-port-Save-Backup-<date>` inside any folder you choose, with a
  manifest `CTR-port-backup.txt` (edition, date, app version, each file's size and SHA-256). The save is not changed.
- **Import / Restore Save (USA / European)…**: choose such a backup folder. The app checks every file against the
  manifest and refuses a backup of the other edition, a damaged or incomplete one, or a folder that is not a backup.
  It shows the backup's date, edition, app version and file count, and asks before anything changes. Your current
  save is backed up first (it appears as a manual backup), and if the restore fails your previous save stays in place.
- **Restore:** only within the same edition and slot. A safety backup of the current save is made first. Restoring is
  blocked while the game runs.
- The game also keeps automatic backups each time it loads a save; these are listed too.
- There is no conversion between USA and Europe saves.

### Mods

Mods are listed with their state. Each mod is tied to the game's version, region and the SHA-256 of your `eboot.bin`.
The app refuses a mod that doesn't match your game and says why (for example "for the USA edition (CUSA13795) only").
Mods never change game files. A mod that changes progress (such as *Unlock everything*) uses its own separate save. Details: [mods guide](MODS_GUIDE.md).

### DLC

This page shows what `boot/content.bin` holds: the game type (full or trial) and the add-ons it records. To add DLC you
own, put its packages in OCTR for PC's DLC folder, run OCTR on the PC once, and copy the new `content.bin` to `boot/`.
CTR's add-ons are licences only (the content is already in the game).

### Achievements

These are the real trophies the game has unlocked, read from `trophies/CUSA13795/unlocked.txt`, which the game writes
while you play. All 48 trophies are listed with their grade, and unlocked ones show their date.

## Settings

| Part | What it does |
|---|---|
| Language | The language of the app |
| Menu sounds | The short sounds when the menu is used (from 1.3.0); on by default |
| Menu picture | A picture of your own on the main menu instead of the app's (from 1.3.0). It stays on your phone |
| Saves | Opens the saves and their backups on **Saves & Mods** |
| Updates | The installed version, the latest one on the project's GitHub Releases (marked Beta or Stable as published) and the update status; the check when the app opens can be turned off here |
| ▸ Run log and diagnostics | Copies `game.log`, `game.log.old` and `crash.txt` (app crashes). **Export diagnostics report** writes a report to `files/diagnostics/` and copies it: device, driver, game, settings, mods, controls. It contains no personal data, no game files and no saves. |
| ▸ Files and shader cache | Checks each game and boot file, can hash `eboot.bin` (SHA-256) to compare it with the mod packages, and measures reading speed. Shows the shader cache's size, with a button to delete it (the next start is slower). |
| ▸ Restore Defaults | Turns all mods off, or resets everything: graphics, display, touch layouts, gamepad buttons, driver, performance and mods. It never touches saves or game files. |
| ▸ Online play | In the 1.4.0 betas: [Multiplayer on the same Wi-Fi](WIFI_MULTIPLAYER.md), and as an experiment [internet rooms and the public server](INTERNET_ROOMS.md). The PC version goes online through components (Epic Online Services, RyuNet, Discord sign-in) that are not ported to Android. All offline modes work. Apart from internet rooms, the app uses the internet only for app updates, and for the GPU drivers and mods (from 1.3.0) you choose to download. |
| ▸ Licences and source | GPL-2.0 text, third-party notices, how to get the source |

### Updates

**Check for Updates** asks again. When a newer version exists, the update dialog offers **Update Now**, **Later** and
**Release Notes**.

Updating:
1. downloads the APK, only from `github.com/ialshareef/CTR-NF-android-port/releases`, with progress and Cancel;
2. checks its size and SHA-256 against the published `SHA256SUMS.txt` / `update.json`;
3. checks that it is the same app, a newer version and signed with the same key;
4. hands it to Android's installer, which asks you to confirm.

On first use, Android asks you to allow this app to install apps.

Nothing is downloaded or installed without your yes. An older version is never offered. Settings, saves, mods and
drivers are kept. If the phone is offline or GitHub can't be reached, the launcher opens normally and says the check is
unavailable. The automatic check at start can be turned off in Settings.

From 1.2.1: a stable version is offered stable versions only. **Offer beta versions too** adds the betas; it is on by itself only where a beta is
installed.
