# Beta testing

**English** · [العربية](../ar/BETA_TESTING.md)

Thank you for testing! Only one phone has been tested so far, so every report from another phone helps.

## Before you start

- **Prerequisites:** a phone with Snapdragon/Adreno and Android 11+, a computer with `adb`, OCTR Nitro-Fueled for PC,
  and your own copy of the game (USA CUSA13795, update 1.21). See [Installation](INSTALLATION.md).
- **Required files:** `files/game/` (your game) and `files/boot/` (`boot-linked.bin`, `import_names.txt`,
  `content.bin`). Mods and resolutions are optional.
- **Back up your save** first: **Saves & Mods → Saves → Back up now**, then copy `files/save-backups/` to your computer.

## What to test

1. **First setup:** install, open once, copy the files, open again. Is everything green on the Play page?
2. **Running:** press PLAY. Time until the picture appears. Menus, a race, Adventure.
3. **Graphics and controls:** try Saver 900p and Native 1080p, Display modes (Fit/Stretch/Crop), a touch layout, a gamepad.
4. **Mods (optional):** turn one on, play, turn it off.
5. **Heat:** play 10–15 minutes. Use the performance panel (Graphics → Measurements while playing) to see FPS and temperatures.
   Stop if the phone gets uncomfortably hot.
6. **Exit Game** from the pause menu, and come back.

## Getting the logs

- After a problem: **Settings → Run log and diagnostics**, then **Copy last run (game.log)** or **Export diagnostics report**.
- Or with a computer:
  `adb pull /sdcard/Android/data/dev.ctrnf.testapp/files/game.log`
  `adb pull /sdcard/Android/data/dev.ctrnf.testapp/files/diagnostics/`
- If the app itself closed ("has stopped"), also send `files/crash.txt` (**Settings → Run log and diagnostics**).

The diagnostic report contains your phone model, driver, settings and the end of the log. It has no name, account,
game files or saves.

## Sending feedback

Use the forms on GitHub (an account is needed; the forms ask only about the phone, the app and the game, never for
personal details):
- [**Bug report**](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=bug_report.yml): something
  doesn't work, a black screen, a wrong button, a setting that isn't kept.
- [**Crash or performance problem**](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=crash_performance.yml):
  the app or the game closes, freezes, stutters, gets hot or runs below 30 FPS.
- [**Feature request or translation fix**](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=feature_request.yml).

Attach the log or report as a file. Without an account, or for something else, the form below can be pasted into a
[new issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new).

**Don't send** game files, your saves, or anything personal.

## Feedback form

```
Phone model:
Android version:
GPU (e.g. Adreno 750):
App version (Settings page, e.g. 0.9.6-beta):
App language:
Game version (Play page, e.g. 01.21 CUSA13795):
Region (Play page: USA / Europe):
Graphics preset (720p / 900p / 1080p / 1440p / 2160p):
GPU driver (bundled / imported, which):
Controls (touch / gamepad, which):
FPS in a race (performance panel, approx.):
Temperature after 10 min (performance panel: battery / CPU / GPU):
What works:
What doesn't (steps to reproduce):
Black screen? (yes/no, when):
Screenshots or video (optional, no personal info):
Log / diagnostic report attached? (yes/no):
```
