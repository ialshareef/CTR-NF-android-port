# Changelog

**English** · [العربية](../ar/CHANGELOG.md)

## 0.9.0-beta (2026-12-20), public beta (community testing build)

The first release since 0.8.3-beta. It brings the launcher work done since then. **This is a community testing build,
not a stable release.**

**Name and languages**
- The app is now called **CTR port** on the home screen, with a new original icon (no game art). The package
  (`dev.ctrnf.testapp`), the app's folders, saves and settings are unchanged, so it installs over 0.8.x.
- **13 interface languages**, listed by their own names in the order of their English names: Arabic, Chinese
  (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese, Korean, Polish, Portuguese,
  Russian, Spanish. Choose with **🌐** (top right) or **Settings → Language**; the first start follows the phone.
  Arabic is right to left, the rest left to right.
- Arabic and English are complete. The other eleven are **partial** (marked so in the picker): interface names are
  translated (AI-drafted, not yet reviewed by native speakers), while instructions and error messages stay in English
  until reviewed. Coverage: [tools/i18n/REPORT.md](../../tools/i18n/REPORT.md).

**Game setup and game folders**
- A **Game setup** page: the game's state step by step (files, executable fingerprint, boot files, optional packages,
  GPU driver, shader cache), each with the button that fixes it.
- **The game runs from its own folder**, read in place through Android's folder access: nothing is copied and the
  folder is never written to. Copying into the app is still possible.
- **Edition folders:** one place each for USA and Europe, with a recommended layout `game/CTR-Port/US` and
  `game/CTR-Port/EU`. Editions are recognised from the game's files (`param.sfo` and the `eboot.bin` fingerprint),
  never from folder names, and one edition is never used in place of the other. A folder is kept only after its files
  are checked. Existing setups keep working and are filed under their edition automatically; no folder is moved,
  created or deleted.
- **Import boot files from a folder…**, and the boot files are checked against the executable they were made for.

**Touch controls**
- **Button Toggle:** one touch button with two functions (default ✕ and D-pad ▼, any pair can be chosen), switched
  with a small **⇄** control: **Tap to toggle** or **Hold to switch**, with a chosen default. The button shows its
  current function and turns amber for the second one. A press keeps its function until the finger lifts, and
  everything is released on the ☰ menu, focus loss or background, so no input stays stuck. Off by default; older
  layouts open unchanged.

**Saves**
- **Export saves to a folder…** copies the main save, its backups and the mods' saves to a folder you choose, with
  `SHA256SUMS.txt`; every copy is read back and compared. Nothing is replaced.

**Fixes**
- The slow-frame GPU diagnostic no longer crashes the game: it used to read a kind of GPU sync object that the
  Adreno driver cannot report, and a single long GPU wait (for example on the first run) could end the session.

**Tested**
- On a REDMAGIC 9 Pro (Android 16) only. Tested there: reading the game from its folder (the European copy), the folder
  permission across a reboot and its recovery after a moved folder, save export (86 files, all hashes matched on a
  PC), and the GPU diagnostic fix in a USA race (29.6 FPS mean, no crash).
- Tested **offline only** (automated tests, not yet on a phone): the 13 languages and right-to-left layout, Button
  Toggle, the edition folders and their migration, and the new name and icon.

**Known limitations**
- Europe (CUSA14876) is still **experimental**: it runs at 1080p only (about 16–23 FPS in races), because the 720p
  package exists for the USA executable only.
- The eleven partial languages show English for instructions and error messages. The in-game pause item **Exit Game**
  is always in English.
- The app cannot see the game's own pause screen, so Button Toggle keeps its current function there (it resets on the
  app's ☰ menu).
- Long play sessions (over 30 minutes of real racing) have not been tested with this build.

## 0.8.3-beta (2026-12-15), public beta

Launcher touch fixes:
- The side menu keeps its scroll position when you pick a page. It used to jump back to the top, so the items moved
  under your finger and the next tap could land on another item.
- Taps that come while a page is being rebuilt or scrolled are ignored (less than half a second). This covers
  **PLAY**, the side menu and the mod switches, so a tap meant for something else no longer starts the game or
  changes a mod.
- Turning a mod **on** asks you to confirm (**Turn on** / **Cancel**). Turning it off is still one tap.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8.2-beta.

## 0.8.2-beta (2026-12-15), public beta

Fixes to the app updates:
- A downloaded update is now removed only after it is installed (when the installed app is that version or newer).
  If you cancel at Android's confirmation, the file is kept and **About → Install the downloaded file** still works
  after the app restarts. (0.8.1-beta removed it at every start.) Unfinished downloads are removed.
- Android always asks you to confirm an update, also when this app installed the current version.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8.1-beta.

## 0.8.1-beta (2026-12-15), public beta

Fixes to the app updates of 0.8-beta:
- A downloaded update is no longer left behind in the app's cache (7.4 MB) after it is installed: it is removed the
  next time the app starts. A new install always downloads and checks the file again.
- The update window no longer closes when you touch beside it. Close it with **Later** or Back.

Nothing else changed: the game, settings, saves, mods and drivers are as in 0.8-beta.

## 0.8-beta (2026-12-15), public beta

**Language**
- The launcher, the touch controls editor and the in-game menu are in **English or Arabic**:
  - one button switches the language;
  - Arabic is laid out right to left, English left to right;
  - the choice is saved and kept by Restore Defaults.

**App updates**
- New **About** page: installed version, latest version (Beta or Stable as published), update status, **Check for
  Updates**.
- A light check at start (it can be turned off). When a newer version exists: **Update Now / Later / Release Notes**.
- Downloads come only from this repository's GitHub Releases, with progress and Cancel. Each download is checked for:
  - size;
  - SHA-256 (`update.json` / `SHA256SUMS.txt`);
  - package name;
  - a newer version code;
  - Android version;
  - the signing key.
- Installed through Android's own installer, with your confirmation. Never automatic; never a downgrade; settings,
  saves, mods and drivers are kept. Offline, the launcher opens normally.
- New permissions: internet and network state (updates only), and "install packages" (to hand the update to Android's
  installer).

**In the game**
- **👆 Hide controls** at the top centre hides the touch controls; the gamepad keeps working, ☰ stays. Remembered.
- **Device indicators**:
  - FPS, device (surface), battery, CPU and GPU temperatures, RAM, the game's memory;
  - real readings only, N/A when a sensor can't be read;
  - coloured green / white / orange / red, with limits taken from the phone's own thermal trip points, and hysteresis;
  - tap them for the legend; turn them off in Settings → Performance.

**Region**
- The Play page says how the region was detected: `param.sfo`, plus the executable's SHA-256 for USA 1.21.
- **Change region…** sets it by hand when the files don't say. A manual choice never overrides files that name a known
  edition.

**Docs**
- New guides in English and Arabic: Mods, Graphics settings, Touch controls, GPU driver installation.

## 0.7-beta (2026-12-15), public beta

**Launcher**
- New launcher with side navigation (a rail on wide screens, a drawer on narrow ones) and nine pages: Play, Settings,
  Online, Gamepad, Mods, Saves, DLC, Achievements, Tools. Portrait and landscape, phone and tablet.
- Play page: game status, version, region, boot files, GPU driver, graphics, display, mods, controls, frame pacing,
  a big PLAY button, and a collapsible run log.

**Game versions**
- The game's region and version are read from its `param.sfo` (USA CUSA13795 / Europe CUSA14876).
- Europe is accepted as experimental. Resolution patches, the no-motion-blur patch and mods are refused for it, with the
  reason shown. `make_packages.py` also refuses non-USA games.

**New features**
- Gamepad (Bluetooth/USB): detection, live button test, remapping (`settings/gamepad.properties`), Home/Mode opens the
  pause menu, and touch controls hide while the gamepad is in use.
- Saves: list per edition and slot, manual backup, restore with an automatic safety backup. No mixing between editions,
  no conversion.
- DLC: what `content.bin` records (read-only).
- Achievements: the real unlocked trophies (all 48 listed).
- Tools: diagnostics and report export (no personal data), file verification with the `eboot.bin` SHA-256, logs, driver
  info, shader cache size and delete, licences.
- App crashes are saved to `files/crash.txt`.

**Fixes**
- nubia/REDMAGIC: a crash ("has stopped") caused by the phone's own game assistant when the screen rotates is caught and
  ignored.

**Release**
- Signed with the project's release key, using key rotation from the 0.6 key, so it updates in place over 0.5/0.6.
- Licence notices in the app (Tools → Licences) and the repository. The full corresponding source is attached to the
  release.

**Unchanged and checked:** frame pacing v2 (default), the Saver 900p preset, Turnip driver import with automatic
fallback, display modes (Fit/Stretch/Crop/Integer/Custom aspect), the touch layout editor, Exit Game, Restore Defaults,
mods.

## 0.6-test (2026-12-15)

Display modes, GPU driver import and fallback, touch layout editor, Exit Game, Restore Defaults, Saver 900p preset,
performance panel. See [release/v0.6-test/CHANGELOG.md](../../release/v0.6-test/CHANGELOG.md) (Arabic).
