# Remaining work audit — after 0.9.0-beta (2026-12-21)

Arabic version: `REMAINING_WORK_AUDIT_AR.md`. Details: `DEVICE_VERIFICATION_REPORT.md`, `KNOWN_ISSUES.md`,
`EU_720P_INVESTIGATION.md`.

## State at the start of this session
- Repository: `main` = `origin/main` = `4775d45` (tag `v0.9.0-beta`), clean.
- Phone: 0.9.0-beta (public APK `d5d65555…`) installed over the GPU-fix build (and again at the end); settings, saves and the EU folder
  registration intact.
- During this session another session worked in the same folder and replaced the launcher icon in the working tree;
  **the user approved that icon** (keep it exactly, ship it in the next release). Nothing here touched it.

## Done in this session
| Item | Evidence |
|---|---|
| Baseline of device, build, signing, configuration and every save/settings file | [device] `data-snapshots.txt` |
| 0.9.0 launcher on the phone: name, icon (0.9.0 vector), 13 languages, order, partial marks, RTL/LTR, menu, settings intact | [device] |
| Button Toggle: Tap to toggle, Hold (single finger), resets (☰ menu, focus loss, background), hide/show, while driving | [device] |
| US race with 0.9.0-beta: 30.00 FPS, skin ≤ 34.9 °C, no GPU errors; Exit Game back to the launcher | [device] |
| Saves unchanged; test layout file restored byte for byte | [device] |
| EU executable analysis: the 720p patch sites are the same code 0x10 lower | [source] `EU_720P_INVESTIGATION.md` |
| EU 720p implementation (per-edition graphics folder, exact-executable check), test file | [auto] `GraphicsFilesTest` 21/0 |
| Fix: test save path garbled in Arabic (`L.ltr`) | [auto] build |
| Launcher text for Europe corrected (it said "not tested on Android yet") | [source] |
| All launcher tests | [auto] 2,570/0 (ButtonToggle 47, EditionFolder 41, GameLocator 46, GraphicsFiles 21, I18n 2,415) |
| Local test APK `0.9.0-beta-eu720-test` `b584ff83…` (release key, approved icon) | [auto] signature, libraries identical to the GPU-fix build |
| GPU stall analysis from the 2026-12-20 log: stall inside `vkQueueSubmit` during a draw-rate surge | [source] `KNOWN_ISSUES.md` #4 |
| EU from its own folder with 0.9.0-beta: 1080p race 30.00 FPS, no intro crash, saves separate, USA-only patch/mod refused | [device] |
| EU 720p on the phone (test APK + EU files): 29.99 FPS, GPU clock 22 % lower, no errors | [device] |
| Test APK installed over the public build and the public build reinstalled (`adb install -r`): data and folder permission kept | [device] |
| Source restored to the internal USA copy; pushed files removed; settings checked against the baseline | [device] `data-snapshot-after-eu.txt` |
| EU Region row text "untested" changed to "tested on one phone" | [auto] tests re-run 2,570/0, i18n catalog refreshed |

## Checklist for the next session (in this order)
1. Decide on the next release (0.9.1-beta): the approved icon, EU 720p (passed on the phone), the Arabic path fix,
   the EU texts, docs. Commit and publish only with the user's approval. Users make the EU files with
   `tools/mods/make_packages.py` from their own EU executable (document this in `tools/mods/README.md`).
2. Build the release candidate from the working tree (approved icon included) and check its launcher icon on the
   phone (the icon was compiled and linked, but not yet seen on the device).
3. Long session: one 30-minute race on that candidate (USA 720p, then EU 720p on another day), cooling first.
4. EU 900p (Saver) and a human-driven EU race; a human two-finger test of Button Toggle "Hold to switch".
5. Optional fixes: overlay vs "Hide controls" overlap, short-tap latch, Arabic title alignment.
6. Translations: native-speaker review of the 11 partial languages before extending them.
7. GPU stall: keep watching for a natural event (`BB_SLOW_ITEMS=1` on long sessions); do not force it.
8. The broker regression (`tests/broker/run.sh`) needs its source tree's `third_party/LibAtrac9` again (an
   environment problem on the PC; no native code changed in this session).

## Not to repeat
- PC save export 86/86 (2026-12-20) — implementation unchanged.
- Folder permission across reboot and moved folder (2026-12-16/17).
- 60-minute 720p/900p sustained runs (0.8.3, same native code path except the GPU dump fix).
- GPU dump-fix device test (2026-12-20, 727.5 ms natural event).

## Uncommitted working-tree changes (nothing committed or pushed in this session)
Mine: `port/app/Mods.java`, `Launcher.java`, `GameLocator.java`, `tools/mods/make_packages.py`,
`tests/launcher/GraphicsFilesTest.java`, `tools/mods/README.md` (EU section), `tools/i18n/{catalog.tsv,REPORT.md}` (line numbers), the four analysis
reports and their Arabic versions, `analysis/EU_720P_INVESTIGATION.md`, `tests/results/2026-12-21-device/`.
The other session's (approved icon): `port/app/res/**`, `icon/` (ignored).
