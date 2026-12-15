# User guide

**English** · [العربية](../ar/USER_GUIDE.md)

The launcher is the app's start screen. Its side navigation is a rail on wide screens (landscape, tablets) and a
drawer (☰) on narrow ones. The interface is in **English or Arabic**:
- the button at the top right (**عربي** / **EN**) switches it;
- Arabic is laid out right to left, English left to right;
- the choice is saved.

On first start the app follows the phone's language.

## Play

A card shows what the game needs and what is set:

| Line | Meaning |
|---|---|
| Game files | ready, or what is missing |
| Version | `01.21 (CUSA13795)`, read from your game's `param.sfo` |
| Region | USA (supported) or Europe (experimental), detected from the title ID in `param.sfo` and, for USA 1.21, confirmed by the executable's SHA-256 (never from a folder name). **Change region…** sets it by hand; it is used only when the files do not say which edition they are |
| Boot files | 3 of 3: `boot-linked.bin`, `import_names.txt`, `content.bin` |
| GPU driver | bundled Turnip (Mesa 26.3.2) or the driver you imported |
| Graphics, Display, Mods, Controls, Frame pacing | the current choices |

**PLAY** starts the game. If something is missing, the button is greyed out and names the problem. The run log
(`game.log`) can be expanded below the button.

In the game, **☰** (top left), the Back button or a gamepad's **Home/Mode** button opens the pause menu: Resume, Edit
Touch Controls, **Exit Game**. Exit Game asks for confirmation, waits for any save to finish, then returns to the
launcher.

At the top centre of the game screen:
- **👆 Hide controls** hides the touch controls (a gamepad keeps working; ☰ stays);
- below it, the **device indicators**. See [Graphics settings](GRAPHICS_SETTINGS.md#reading-the-device-indicators) and
  [Touch controls](TOUCH_CONTROLS.md).

## Settings

| Tab | What it changes |
|---|---|
| Graphics | Render resolution: Performance 720p, **Saver 900p** (FSR 1 upscaled to 1080p), Balanced 1080p (default), Quality 1440p, Ultra 2160p. Motion blur on/off. Lowering quality is never required; it's for heat and battery. |
| Display | Fit (default, no distortion), Stretch, Fill with crop, Integer scale, Custom aspect (4:3 … 21:9), and picture size. A live preview shows the result. |
| GPU driver | Bundled Turnip (default). Import a newer Turnip (`.so` or an adrenotools `.zip`); if it fails at start, the app falls back to the bundled one by itself. |
| Touch | Layouts: Default, Compact, Custom 1, Custom 2. The editor moves, resizes, hides and changes the opacity of each control. |
| Performance | Device indicators while playing (on by default), frame pacing (on by default, recommended) and the detailed measurement panel. |
| Defaults | Resets graphics, display, touch layouts, gamepad buttons, driver and performance, and turns mods off. It never touches saves or game files. |

## Gamepad

Bluetooth and USB (OTG) controllers are detected automatically and listed with their name and IDs.

- **Button test:** press any button or move a stick to see what the game receives.
- **Remapping:** tap a PS4 button, then press the controller button you want for it. *Restore default buttons* undoes
  this. Sticks and analog triggers stay on their axes.
- The game reads one controller (player 1). With several connected, any of them drives player 1.
- The touch controls hide while you use a controller and come back when you touch the screen.

## Mods

Mods are listed with their state. Each mod is tied to the game's version, region and the SHA-256 of your `eboot.bin`.
The app refuses a mod that doesn't match your game and says why (for example "for the USA edition (CUSA13795) only").
Mods never change game files. A mod that changes progress (such as *Unlock everything*) uses its own separate save.

## Saves

Each save sits in a folder named after its edition (CUSA13795 for USA, CUSA14876 for Europe), so the two editions never
mix. The page lists every save (main, and each mod's separate save) with its size and date.

- **Back up now:** copies the save to `Android/data/dev.ctrnf.testapp/files/save-backups/` (you can copy it off the
  phone).
- **Restore:** only within the same edition and slot. A safety backup of the current save is made first. Restoring is
  blocked while the game runs.
- The game also keeps automatic backups each time it loads a save; these are listed too.
- There is no conversion between USA and Europe saves.

## DLC

This page shows what `boot/content.bin` holds: the game type (full or trial) and the add-ons it records. To add DLC you
own, put its packages in OCTR for PC's DLC folder, run OCTR on the PC once, and copy the new `content.bin` to `boot/`.
CTR's add-ons are licences only (the content is already in the game).

## Achievements

These are the real trophies the game has unlocked, read from `trophies/CUSA13795/unlocked.txt`, which the game writes
while you play. All 48 trophies are listed with their grade, and unlocked ones show their date.

## Online

Not available. The PC version goes online through components (Epic Online Services, RyuNet, Discord sign-in) that are
not ported to Android. All offline modes work. The app uses the internet only to check for and download app updates.

## About and updates

**About** shows:
- the **installed version**;
- the **latest version** on the project's GitHub Releases, marked Beta or Stable as published;
- the **update status**.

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
unavailable. The automatic check at start can be turned off on the About page.

## Tools

| Tool | What it does |
|---|---|
| Diagnostics | Device, driver, game, settings, mods, controls. **Export** writes a report to `files/diagnostics/` and copies it. It contains no personal data, no game files and no saves. |
| File verification | Checks each game and boot file, and can hash `eboot.bin` (SHA-256) to compare it with the mod packages. |
| Logs | Copy `game.log`, `game.log.old` and `crash.txt` (app crashes). |
| GPU driver | The driver in use and its status. |
| Shader cache | Its size, and a button to delete it (the next start is slower). |
| Licences and source | GPL-2.0 text, third-party notices, how to get the source. |
