# CTR port 0.9.0-beta: name, languages, edition folders, Button Toggle, and the public beta

Date: 2026-12-20. Arabic version: [CTR_PORT_UX_LAUNCHER_IMPROVEMENTS_AR.md](CTR_PORT_UX_LAUNCHER_IMPROVEMENTS_AR.md).
Release: [v0.9.0-beta](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v0.9.0-beta) (pre-release, community testing build).

## 1. Summary

| | |
|---|---|
| Version | `dev.ctrnf.testapp` **0.9.0-beta**, versionCode 9 (was 0.8.3-beta / 8). Package and storage paths unchanged |
| Display name | **CTR port** (application and launcher activity label) |
| Icon | Original adaptive vector icon (no game art); see section 3 for the supplied artwork |
| Languages | 13, sorted by English name, native names, Arabic RTL; Arabic and English complete, eleven partial |
| Game folders | Edition folders for USA and Europe, recommended `game/CTR-Port/US` and `game/CTR-Port/EU`, migration without moving anything |
| Button Toggle | One touch button with two functions, Tap to toggle or Hold to switch, configurable pair and default |
| APK | `CTR-NF-Android-0.9.0-beta.apk`, SHA-256 `d5d65555e10074e8f858ecdf6c1793cd6c2d2480056dd002fd3312338aac7819`, 7,832,506 bytes |
| Native libraries | Byte for byte those of the device-tested GPU dump-fix APK `c9946f03…` (`libbbgpu.so` `8dca28ec…`): the GPU diagnostic fix is preserved |
| Signing | APK Signature Scheme v3, certificate `525fc201…`, rotation lineage `3ef42dd6…` → `525fc201…` (same key as every release since 0.7-beta) |
| Saves | Exported through the app (SAF) and verified on the PC before any change: 86/86 SHA-256 OK |

## 2. Files

**Added:** `port/app/ButtonToggle.java`, `port/app/i18n/strings.txt`, `port/app/res/` (adaptive icon),
`tools/icon/make_icon.py` and `preview.html`, `tools/i18n/extract.py`, `report.py`, `catalog.tsv`, `REPORT.md`,
`tests/launcher/ButtonToggleTest.java`, `EditionFolderTest.java`, `I18nTest.java`, `.github/ISSUE_TEMPLATE/*`,
`release/v0.9.0-beta/*`, `port/patches/proposed/Graphics-diagnostics-pass-break-trace-and-driver-environment.patch`,
`tests/results/2026-12-20-release/*`, this report and its Arabic version.

**Modified in this phase:** `port/app/AndroidManifest.xml` (label, icon, version), `L.java` (rewritten: 13
languages), `Launcher.java` (language picker, edition folders panel, name), `GameFolder.java` (edition slots,
migration), `Controls.java` and `ControlsEditor.java` (Button Toggle), `build.sh` (resources and translations, not
run), `tests/launcher/run.sh`, the READMEs, `docs/en|ar/` (user guide, installation, touch controls,
troubleshooting, beta testing, changelog), `port/README.md`, `port/app/README.md`, `SOURCE.md`,
`THIRD_PARTY_NOTICES.md`, `.gitignore`.

Also in this commit, from the earlier uncommitted phases already reported (direct-folder reading, Game setup, save
export, GPU diagnostic fix): `Broker.java`, `GameLocator.java`, `Importer.java`, `SaveExport.java`, patch 0020, the
proposed dump-fix patch, `tools/prepare/`, `tests/broker/`, `tests/gpu-dump/`, `tests/region/`, the analysis reports
and the device evidence in `tests/results/`.

## 3. Icon

The user supplied seven images in `icon/` (1024×1024): three concepts, one of them a complete adaptive set (a
transparent foreground cut-out with clean soft edges, a matching background, a flattened square and a circle crop).
That set was technically the strongest and was integrated and checked under circle, squircle, rounded-square and
teardrop masks: the face, trophy and badge stayed inside the 66 dp safe zone.

**All three concepts depict a recognisable third-party character (Activision's), so the licensing gate was not
passed for public distribution.** The user was asked and chose to **ship the original character-free icon**. The
supplied artwork stays on the user's PC in `icon/` (now in `.gitignore`), with a local generator in `icon/tools/`;
nothing from it is in the commit, the APK or the release.

The shipped icon: an adaptive icon (`mipmap-anydpi-v26/ic_launcher.xml`) with a vector background (orange radial
gradient with diagonal bands), a vector foreground (slanted block "CTR" letters, kart wheels, a checkered bumper,
speed streaks) and a monochrome layer for themed icons. Being vector, it needs no density bitmaps. Previews:
`tools/icon/preview.html` (circle and square at 192, 96, 48 and 36 px); the letters stay inside the safe zone.

## 4. Languages

- Arabic, Chinese (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese, Korean, Polish,
  Portuguese, Russian, Spanish. Sorted with `String.compareTo` on the English names (independent of the phone's
  locale; tested under a Turkish default locale). Shown as "native — English".
- First start follows the phone's language (Chinese by script or region: TW, HK, MO → Traditional); otherwise English.
  The choice is saved in `app.properties` (`lang`).
- Arabic lays out right to left (`View.LAYOUT_DIRECTION_RTL`), every other language left to right. Each view gets the
  language's `Locale` as its text locale (launcher pages), so Android picks the right CJK font variant (Simplified vs Traditional
  Chinese, Japanese, Korean).
- **Completeness** ([tools/i18n/REPORT.md](../tools/i18n/REPORT.md)): 575 distinct texts (429 short labels, 146 longer
  texts). Arabic and English: 575/575. Each of the eleven others: 178/575, all of them labels (pages, buttons, states,
  settings names, the editor, Button Toggle, edition folders, saves, updates). Instructions, explanations and error
  messages are **deliberately left in English** in those eleven, following the rule against unreviewed machine
  translation of critical text. The translations were drafted with an AI assistant and are marked partial in the
  picker; native review is requested in the feature-request form.
- Missing keys, empty cells and a missing table all fall back to English (tested). Not translatable yet: the pause
  item **Exit Game** and the update page's sentence built around the repository name.

## 5. Game folders and migration

- Recommended layout `game/CTR-Port/EU` and `game/CTR-Port/US`, shown as a tree in **Game setup → Edition folders**.
- Each edition has its own slot (`edition_<TITLE>_*` keys). A pick for an edition is accepted only if the folder holds
  exactly one copy of that edition, version 01.21, and the `eboot.bin` SHA-256 matches the edition; otherwise "Not
  done: … Nothing was changed." and the unused folder grant is released.
- The edition comes from `param.sfo` and the fingerprint, never from folder names; one edition is never used for the
  other.
- **Migration:** on first start the current registration is filed under its edition (bookkeeping only). A new folder
  replaces a slot only after it is verified; the old grant is released only when nothing uses it. No folder is moved,
  created, renamed or deleted. Manually chosen folders outside the layout work the same.
- The active game changes only if the same edition was already played from a folder, or nothing was set up;
  otherwise **Play this edition** switches.

## 6. Button Toggle

- Off by default. Settings per layout: primary button (default ✕), second function (default D-pad ▼; any of the 16 pad
  buttons, the two must differ), mode (**Tap to toggle** / **Hold to switch**), default function.
- A **⇄** switch control appears only while it is on (it can be moved and resized, not hidden). The dual button shows
  the function it will send now and turns amber for the second one.
- A press latches its function until the finger lifts (no stuck inputs, no mid-press change). Everything is released
  and the default restored on the ☰ menu, focus loss, background, hiding the controls and reloading the layout. No
  added latency (same touch path).
- Saved layouts from older versions load with Button Toggle off; invalid settings disable it.
- **Limitation:** the app cannot see the game's own pause screen and menus, so the toggle keeps its state there.

## 7. Tests (offline)

Evidence: [tests/results/2026-12-20-release/offline-tests.txt](../tests/results/2026-12-20-release/offline-tests.txt).

| Test | Result |
|---|---|
| `javac --release 11` of all of `port/app` | OK, 66 classes |
| `ButtonToggleTest` (tap, hold, default, latching, focus loss, pause, race/menu, pairs, invalid settings, round trips, old layouts) | 47 passed, 0 failed |
| `EditionFolderTest` (migration, slots, in-use, activation, edition problems, recommended paths) | 41 passed, 0 failed |
| `GameLocatorTest` (folder detection, regression) | 46 passed, 0 failed |
| `I18nTest` (13 languages, order, native names, phone default, RTL/LTR, table format and keys, fallback, punctuation) | 2415 passed, 0 failed |
| `tests/gpu-dump/run.sh` (shipped `vk_scheduler.cpp`; control: the old file) | PASS (patched 9/0; control fails and crashes as on the phone) |
| `tests/broker/run.sh` (loader with patch 0020) | 64 passed, 0 failed |
| `aapt2` compile and link of `res/` with the manifest | OK |
| Issue forms (YAML) | 4 valid |

Save export regression: the export code is unchanged since its device verification, and was re-run on the phone this
day (section 9).

## 8. Build and signing

Evidence: [build-and-apk.txt](../tests/results/2026-12-20-release/build-and-apk.txt).
- Built with the steps of `port/app/build.sh` (not run itself, since it rebuilds a work folder), into a new folder; no
  existing APK was overwritten (frozen candidate `01813164…`, export `d8cc4aea…`, GPU fix `c9946f03…` unchanged).
- Six native libraries identical to the GPU-fix APK. Compared with 0.8.3-beta, `liboctr.so` (patch 0020) and
  `libbbgpu.so` (dump fix and two diagnostics, off by default) differ; their exact sources are in the release's source
  archive and as patches in `port/patches/`.
- `apksigner verify`: v3 only (as every release since 0.7-beta; minSdk 30), certificate `525fc201…`, lineage
  `3ef42dd6…` → `525fc201…`. `zipalign -c`: OK. Badging: `dev.ctrnf.testapp`, 0.9.0-beta, versionCode 9, label
  `CTR port`, icon `mipmap-anydpi-v26/ic_launcher.xml`.
- APK contents: manifest, `classes.dex`, `resources.arsc`, the icon resources, `assets/i18n/strings.txt`,
  `assets/gfx.bin`, `gfx-names.txt`, licences, and the six libraries. No personal strings (only the public repository
  URL; build paths are scrubbed to `/home/bbbbb` as in 0.8.3).

## 9. Save protection

- Before any change: **Saves → Export saves to a folder…** on the phone, into `Download/CTRNF-saves/CTRNF-saves-20261220-145222`.
  The app reported 86 files (184.3 MB), every copy matched.
- Pulled to the PC (outside the repository) and checked with `sha256sum -c`: **86/86 OK**.
- The latest Unlock Everything mod save (`413bd0ab…`) and its newest automatic backup (`f44cefad…`) are in the PC copy,
  with the main USA save (`84bde7f1…`), the EU save (`72881dba…`) and the four manual backups.
- Nothing was installed, uninstalled or cleared. No save was changed.

## 10. Status

**Implemented and tested on a device (earlier phases, same native code and Java except this phase's additions):**
reading the game from its folder (EU), folder permission persistence and recovery, edition detection and US/EU
isolation, save export (86/86), the GPU diagnostic fix in a USA race.

**Implemented and tested offline only (not yet run on a phone):** the 13 languages, RTL/LTR and CJK fonts on screen,
the language picker, Button Toggle in a race, the edition folders panel and its migration on real folders, the new
name and icon on a launcher, the 0.9.0-beta APK itself.

**Not implemented:** full translation of instructions and error messages in the eleven partial languages (waiting
for native review); translation of **Exit Game**; the supplied character artwork as the icon (licensing).

**Blocked by technical limitations:** the app cannot detect the game's own pause screen or menus (the toggle resets on
the app's ☰ menu only); Android does not let any app pick the storage root or `Download` itself; Europe at 720p needs
the resolution package ported to the European executable (EU stays experimental, 1080p, about 16–23 FPS).

## 11. Limitations

- Tested on one phone (REDMAGIC 9 Pro, Android 16). Other phones and GPUs are untested.
- Long sessions (over 30 minutes of real racing) were not run with this build.
- The eleven partial languages are AI-drafted and unreviewed.
- Circle masks can trim the very edge of the icon's wheels; the letters are inside the safe zone.
