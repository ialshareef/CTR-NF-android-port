# Overnight launcher mission: report

2026-12-24. Arabic: [OVERNIGHT_LAUNCHER_REPORT_AR.md](OVERNIGHT_LAUNCHER_REPORT_AR.md). Everything below is local: nothing was committed or published.

## 1. State at the start

- Branch `feature/gpu-driver-manager` at `fc123db` (tag `v1.2.0`), pushed, working tree clean. `main` at `35e2a26` (v1.1.0), not touched.
- Published before the mission: 1.2.0 (stable, latest) and 1.2.0-beta.5. The phone ran 1.2.0-beta.5 (code 24).
- Tests at the start: 30 launcher suites with no failure, native race-state 282 and player-name 20 passed, 930 texts in 13 languages.

## 2. What was inspected

Read in full: the start screen, game process and lifecycle, game setup and folders, import and boot files, saves (backup, restore, export), updates, driver
manager with its store, downloads and shader caches, languages, indicators, settings log, manifest. Known from earlier work, not read again: touch controls
and their editor, display. **Not read:** the game-patch and boot-file makers, performance monitor and overlay, driver probe.

Looked at and found sound: settings written at the same time by two screens, driver downloads (size, SHA-256, archive checks, cancel, fallback), a shader
cache for each driver, Exit Game, indicators. Sticky Hold was not changed.

## 3 and 4. Problems found, and what was done

| # | Problem in 1.2.0 | Now |
|---|---|---|
| 1 | **Saves.** A restore cut short by the phone turning off could leave the save only in a folder set aside. It was put back only when the Saves page was opened, for the main save only. PLAY before that would have begun a new save. | Put right when the app opens and before every game start, for all save folders |
| 2 | **Saves.** Restoring a backup changed the save and its details one after the other: a failure between them left a mixture | Both change together, or nothing does |
| 3 | **Saves.** Two backups in one second were mixed; one cut short looked valid | Made under a hidden name, compared byte by byte, then named |
| 4 | **Saves.** Backup and restore did not lock out other save operations, and the game could be started meanwhile | One at a time; PLAY waits; both run in the background |
| 5 | **Updates, Android 11 and 12.** Installing an update from inside the app calls a function that exists only from Android 13: the app would close. Found by comparing every Android call with Google's API list; not reproduced on such a phone | Corrected; no other unguarded call was found |
| 6 | **Updates.** Stable versions were offered betas | Stable only, unless **Offer beta versions too** is turned on. On by itself only where a beta is installed |
| 7 | **Updates.** beta.4 and beta.5 counted as equal | Stage numbers are compared (beta.10 is newer than beta.9) |
| 8 | **Updates.** A downloaded file was forgotten after a restart; turning the phone lost the download's progress; the install copy blocked the screen | Found and checked again; kept; in the background |
| 9 | A backup check that ended after the phone was turned opened a window on a screen that was gone (would close the app) | Shown on the present screen |
| 10 | **Boot files.** If imported files could not be put in place, the earlier ones stayed set aside | The earlier ones come back |
| 11 | **Game folder.** With full storage the list of game files could be cut short and still be used | An error instead |
| 12 | The start screen asked the game folder's storage on the screen's own thread | In the background; PLAY still checks before the game starts |
| 13 | **Privacy.** Diagnostics to copy, and the run log, named the game's folders | Left out |
| 14 | "Online play" said the internet is used only for app updates | Names GPU driver downloads too |
| 15 | A picked folder without a game stayed stored as an import source | Not stored |
| 16 | Small touch areas: menu, back, language, driver information and delete | At least 48 dp |

## 5. Files changed

- App (`port/app/`): `Saves`, `SaveBackup`, `Updater`, `Launcher`, `Game`, `GameFolder`, `GamePrep`, `Importer`, `SettingsLog` (.java), `AndroidManifest.xml` (a comment only), `i18n/strings.txt`.
- New tests (`tests/launcher/`): `SavesTest`, `UpdaterTest`, `FolderIndexTest` (.java).
- Documents: changelog and user guide in English and Arabic, `tools/i18n/REPORT.md`, these two reports.

## 6. Tests

**Automated, on the computer, on the final code:**

- 33 launcher suites, none failed. New: SavesTest 25, UpdaterTest 276, FolderIndexTest 8 checks.
- Layout editor 17 passed. Native race-state and player-name programs ended without error (native code unchanged).
- 931 texts, 13 languages, none missing or left over. The new texts in 11 languages are AI-drafted, not reviewed by native speakers.
- 14 deliberate faults were put into the new code to see whether the tests notice. 12 were noticed. Two were not, both in the
  choice of a release's app file: that condition was simplified, and a fault in the simpler code is noticed.

Numbers 5, 8, 9, 12, 15 and 16 have no automated test of their own: they depend on Android's screens and services.

## 7. Before and after (REDMAGIC 9 Pro)

| | Before (1.2.0-beta.5) | After (test build) |
|---|---|---|
| Cold start until the first picture, middle value | 254 ms (7 starts, 243 to 266) | 267 ms (14 starts, 229 to 294) |
| Memory with the start screen open | 109 MB | 113 MB |

Not faster: the middle value is 13 ms higher and the ranges overlap. The change to number 12 is for slow or missing storage, which was not measured.

## 8. Test build

- `apk app/test-1.2.1-test1/CTR-NF-Android-1.2.1-test1.apk`, version 1.2.1-test1 (code 26), 10,067,328 bytes
- SHA-256 `8490e584986dcb3f416c9d0f1b8c151da9a26cf3a40f64429fcdeffa6e23cca1`
- Signed with the release key (certificate `525fc201…8529b`). Against 1.2.0: the 26 resource files including the icon, the 7 native libraries and the
  permissions are identical.
- The version number was set for this build only; the manifest in the project still says 1.2.0 (25).

## 9. On the phone

- Installed with `adb install -r` over beta.5. The 43 files readable by adb had the same SHA-256 before and after. The private save folder cannot be read by adb,
  so it was not compared; the Saves page lists the main save with its size and date.
- Opened: Play, Settings and Saves upright; Play, Saves, Settings and Graphics on the side. English only. Game ready, boot files 3 of 3, update check answered.
- No crash of the app. `crash.txt` got one entry from the phone maker's game assistant when the screen turned; the app ignores it, as before.
- Surface about 27 °C at the start of the phone checks, thermal status 0 throughout. **The game was not started.**

**The phone now has 1.2.1-test1.** Android does not install 1.2.0 (code 25) over it. The next version must have code 27 or higher.

## 10. Remaining

- Not tried on a phone: a real update with download and install, turning the phone during a download, Arabic with the new switch,
  Android 11 and 12, a game start with this build.
- The layout editor cannot be used with a controller.
- No downloaded GPU driver has been tried with the game.
- `main` still shows the documents of 1.1.0.

## 11. Left out, and why

- **Restore with a made-up save on the phone:** refused by the session's permission check that night, then done with the owner's approval. All tests passed: [BACKUP_RESTORE_DEVICE_TEST.md](BACKUP_RESTORE_DEVICE_TEST.md).
- Playing, Sticky Hold with real fingers and heat: need you present.
- Activating a downloaded driver: excluded by the mission.
- Controller use in the layout editor: a new feature, not a repair.

## 12. Confirmation

No commit, push, tag, release, post or change to repository settings. No uninstall, no cleared data, no restore, no deleted backup, driver or shader cache. Icon files
unchanged. No clock, thermal or phone setting changed.
