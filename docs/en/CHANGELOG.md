# Changelog

**English** · [العربية](../ar/CHANGELOG.md)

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
