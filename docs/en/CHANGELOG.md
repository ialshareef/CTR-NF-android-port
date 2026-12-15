# Changelog

**English** · [العربية](../ar/CHANGELOG.md)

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
