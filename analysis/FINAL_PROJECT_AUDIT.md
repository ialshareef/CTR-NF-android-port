# CTR-NF Android: Final Project Audit (direct-folder candidate)

Date: 2026-12-17. Scope: an audit and documentation pass, not development. Nothing in the source, the frozen candidate APK, the game files, saves, caches or settings was changed to write this report. Arabic version: [FINAL_PROJECT_AUDIT_AR.md](FINAL_PROJECT_AUDIT_AR.md). Evidence index: [FINAL_TEST_EVIDENCE_INDEX.md](FINAL_TEST_EVIDENCE_INDEX.md).

## 0. Summary

| | |
|---|---|
| Candidate | `ctr-ctr-folder.apk`, `dev.ctrnf.testapp` 0.8.3-beta (versionCode 8), SHA-256 `01813164d61798e405404ed6c99e5f7591f766b43a5191e88ebc31427cb1f55f` |
| On the phone | Installed with `install -r`. The phone's `base.apk` has the same SHA-256 (checked 2026-12-17). |
| Rollback build | `ctr-test.apk` (stable 0.8.3-beta), SHA-256 `5d7b0c93e1e4f520d1018207cdbca6868f656d893c3f048d0ec0db03463940cf`. Same package, version and signing certificate. |
| Git | Branch `main` at `8f988a5`. All direct-folder work is **uncommitted** (section 9). |
| Device tests | Tests 1–6 passed. Test 7 **partly passed**: 1 of 3 races, stopped by the 52 °C thermal guard. Tests 8–11 **not run**. |
| Verdict | **Ready for further testing. Not ready for release.** Section 8 lists what remains. |

**How each claim is labelled in this report:**
- **Verified:** observed directly on the device, or in a test run with a recorded log.
- **Indirect:** supported by evidence, but not by a test aimed at that exact question.
- **Untested:** no evidence either way.
- **Inconclusive:** evidence exists, but it does not settle the question.

## 1. Test environment

- Phone: REDMAGIC 9 Pro (NX769J), Adreno 750, Android 16 (API 36), bundled Turnip driver.
- Performance mode: Balance, unchanged.
- The phone was charging over USB from the PC during the tests.
- No root and no changes to phone settings.
- Games: EU edition CUSA14876 v01.21 and US edition CUSA13795 v01.21.
  - EU game folder: `/sdcard/Download/CTR-EU`, 708 files, 23,777,698,348 bytes. Its SHA-256 list matches the PC copy file for file (708/708).
  - EU internal copy: `files/game-CUSA14876`, same size and file count.
  - US internal copy: `files/game`, 708 files.
- Graphics and mods were left at the app's selections:
  - US: 720p Performance preset plus the unlock-everything test mod.
  - EU: 1080p, because the US-only packs are refused for EU (section 5).

## 2. Device test results

### Test 1: Add the game from its folder. **Verified (passed)**
- Steps: Game setup → "Choose another game folder…" → picker → `CTR-EU` → Allow.
- The app reported "Game added: CUSA14876 01.21 · runs from its original folder, nothing copied".
- The folder was unchanged afterwards (708 files).
- **Finding:** Android 16's picker refuses to grant the `Download` folder itself. The user must pick the game folder inside it. The checklist and docs still say to pick "Download" (issue F-3).

### Test 2: Persistence. **Verified (passed)**
- After a force-stop and after a full phone reboot, the EU game showed "Ready" without picking the folder again.
- The mod and graphics packs written for the US edition were refused for EU, as designed: "0 on, 1 refused", and 1080p.

### Tests 3–4: Storage speed, folder vs internal copy. **Verified (measured)**
Source: [storage-speed.txt](../tests/results/2026-12-17-device/storage-speed.txt).

| Measure | Folder, run 1 (first after boot) | Folder, run 2 | Internal, run 1 | Internal, run 2 |
|---|---|---|---|---|
| Listing 719 entries | 369 ms | 952 ms | 27 ms | 35 ms |
| Open, mean (200 files) | 9.22 ms | 7.26 ms | 0.04 ms | 0.06 ms |
| Random 4 KB read, mean | 0.28 ms | 0.20 ms | 0.22 ms | 0.20 ms |
| Sequential 512 MB | 1675 MB/s | 5352 MB/s | 1881 MB/s | 5785 MB/s |

- Opening a file through the folder costs about 7–9 ms against well under 1 ms for the internal copy.
- Once a file is open, reads are about the same speed.
- Run 2 figures may be helped by the memory cache. Android does not let an app drop that cache.
- The first measurement after boot took about 3 minutes in total (issue F-9).

### Test 5: EU gameplay, folder vs internal copy. **Verified results; the crash cause is inconclusive**
Same menu path each time: Local Arcade → Single Race → Crash Cove. Test save only; the US main save was not used.

| Run | Source | Result | Shader compiles | Worst frame | GPU waits ≥ 500 ms | Folder opens |
|---|---|---|---|---|---|---|
| eu-folder-1 | Folder | **Crashed (code 139)** during the track intro | 571 | 709.5 ms | 1 (767 ms) | 85, mean 17.30 ms, slowest 41.51 ms |
| eu-internal-1 | Internal copy | Reached the race, lap 1, 30 FPS | 41 | 361.4 ms | 0 | none (internal copy) |
| eu-folder-2 | Folder | Reached the race, lap 1, 30 FPS | 28 | 454.2 ms | 0 | 83, mean 17.97 ms, slowest 30.45 ms |

- In runs 2 and 3, code 137 means the run was ended on purpose with the `kill` command. It is not a crash.
- **Verified:**
  - the crash was a host fault (SIGSEGV) at address 0x0, reached from `libbbgpu.so` `Vulkan::DumpRecentSubmits`;
  - the log line before it was "Slow prepare: waited 767.4 ms for the GPU";
  - none of the 85 folder opens failed, and the log has no EIO or permission errors.
- **Indirect:** the crash is a diagnostics bug: the code that dumps slow GPU frames called a null function pointer.
  - It was triggered by a GPU stall on the first EU run, when the shader cache was empty (571 compiles against 28–41 afterwards).
  - The folder loader is not in the crash's call chain.
  - Patch 0020 changes only the loader (`liboctr.so`) and the Java app; `libbbgpu.so` is not part of it.
  - **Correction (2026-12-17, Stage 5):** the candidate's `libbbgpu.so` (`65915923…`, the performance-phase build) is **not** the stable APK's (`64d3090e…`). Both contain the same dump path. The cause is now established: the dump queries a binary semaphore. See [GPU_DIAGNOSTIC_CRASH.md](GPU_DIAGNOSTIC_CRASH.md).
- **Inconclusive:** the crash happened once. A first EU run from the internal copy with an empty cache was never tried, so a contribution from folder reading on the first run cannot be ruled out.

### Test 6: US/EU isolation. **Verified (passed)**

| | EU (3 runs) | US (run to the title screen) |
|---|---|---|
| Game files | `Download/CTR-EU` or `files/game-CUSA14876` | `files/game` |
| Boot files | `files/boot-CUSA14876/` (729 import names) | `files/boot/` (729 import names) |
| Save | `user/savedata/1/CUSA14876` in the main profile, with its own automatic backups | test-mod profile `saves/mods-unlock-everything` |
| Shader cache | `user/cache/CUSA14876` | US cache |
| Mentions of the other edition in the log | only the messages refusing the US-only packs | none (0 lines) |

- File count and newest modification time were taken before and after the US run for `Download/CTR-EU`, `game-CUSA14876`, `boot-CUSA14876` and `boot`. They were identical.
- **Untested on the device:** booting one edition with the other edition's boot files. That would need files to be moved, which this phase forbids. The unit tests cover it: `legacyPair` and `editionMismatch` in `tests/launcher` (46/46).

### Test 7: Three full races from the folder. **Partly passed (1 of 3)**
- Race 1, Crash Cove, 3 laps, **driven by the user**:
  - **Verified:** it finished with no crash, no missing-file error and no broker error.
  - **Verified:** there was no unexpected save activity: one mount, one automatic backup, the normal pattern of every run.
  - **Verified:** there was no region mismatch.
- Frame rate:
  - **Verified:** 30 FPS in the menus and the track intro.
  - **Verified:** about **16–23 FPS while racing**. Across 68 five-second windows: minimum 16.0, median 26.1 (menus included), maximum 30.0.
  - GPU busy time was about 70% during the race against about 0–2% in the menus. The user saw the drop too.
- Thermal:
  - **Verified:** the surface rose from **39.2 °C to 52.0 °C in about 6 minutes**. Android's thermal status stayed 0.
  - **Verified:** the guard script ended the game at **01:49:17 at 52.045 °C**, on the results screen. That is the correct behaviour under the agreed conservative limit of 52 °C.
- Races 2 and 3: **not run.**
- Log note: the race log was copied from the phone shortly before the guard ended the game. It therefore lacks the exit line and the final "game folder: N opens" summary, which are printed at exit.

### Tests 8–11. **Untested**
- 8: folder permission revoked, folder moved or renamed, and the recovery ("Fix") path.
- 9: a session of 30 minutes or more watching that "open now" does not grow.
- 10: mods and graphics packs on the US edition with this candidate.
- 11: Arabic right-to-left layout and touch areas in Game setup and Tools.

## 3. Build and offline test evidence. **Verified**
- `tests/broker/run.sh`: **64 passed, 0 failed**. Built from patch 0020 applied to a clean 0019 copy.
  - Covers: independent offsets for the same file opened twice; lseek edge cases, EOF and zero-length reads; refusal of every write, rename, truncate and mkdir operation (the file stays unchanged); 8 threads × 300 concurrent operations; 2000 opens under about 800 EINTR signals; no leaked descriptors; immediate failure when the app side stops.
  - Cost on the PC: open+close 32.3 µs through the broker against 0.7 µs plain.
- `tests/launcher/run.sh`: **46 passed, 0 failed**.
- `javac` of `port/app`: exit 0.
- Loader `liboctr.so` built with `-Werror` from the tree and from the patch: identical stripped file `41b37e65…`.
- Every `port/app` source file is older than the APK.
- The stable build inputs are unchanged.
- APK signature: v3 verified, signer `525fc201…`, rotation lineage from the debug key `3ef42dd6…`. That lineage lets the candidate install over the stable build without losing data, which the `install -r` on the phone confirmed.
- **Untested off the device:** the Java broker server (`Broker.java`) and the permission handling need Android. They were checked by compiling and review, and then by device tests 1–7.

## 4. Direct-folder compatibility assessment

| Area | Status | Evidence |
|---|---|---|
| SAF permission and persistence | **Verified** across a force-stop and a reboot | Test 2 |
| Picking `Download` itself | **Refused by Android 16** (a limitation; the docs are wrong) | Test 1 |
| Read-only guarantee | **Verified offline**: all write, rename and truncate paths refused. **Indirect on the device**: the folder's file list and modification times were unchanged after the runs. | broker tests; Test 6 |
| Handles, offsets, concurrency, EINTR, leaks | **Verified offline**. On the device, 83–85 opens per session with no failure. | broker tests; Test 5 |
| Provider errors (EIO for one file without dropping the connection) | **Verified offline** only | broker tests |
| Folder identity and stale-index protection (tree + folder stamp, param.sfo read again on every start) | **Verified offline** (unit tests). **Indirect on the device**: correct EU identity after switching between folder, internal EU and US. | launcher tests; Tests 5–6 |
| Edition detection and isolation | **Verified** | Test 6 |
| Optional update files vs required files | **Indirect**: `archives/update3.pak` and `archives/update_hub3.pak` are "not found" in **every** log, US internal included, and the game runs normally. They are optional archives absent from v01.21. No required file was missing in any run. | all device logs |
| Overhead during loading | **Verified**: about 84 opens per session at about 17–18 ms each, roughly 1.5 s spread over loading. | Test 5 |
| Overhead during gameplay | **Indirect**: no opens while driving, and read speed equal once a file is open. The EU frame drop happens with the internal copy too, because both run at 1080p. No full race from the internal copy was run for a direct comparison. | Tests 3–5, 7 |
| Permission revoked, folder moved or renamed | **Untested** on the device. The code has separate messages for each case and a "Fix" button, reviewed but not exercised. | Test 8 pending |
| Long sessions ("open now" growth) | **Untested**. The log prints only at open #1, #100, … and no session reached 100 opens. | Test 9 pending |

Complete compatibility is **not** claimed. Revocation and recovery, long sessions, removable SD cards and other phones are untested.

## 5. Performance and thermal findings
- **US edition:** 720p is the recommended, tested configuration, from the earlier 60-minute study ([GRAPHICS_QUALITY_SUSTAINED_STUDY.md](GRAPHICS_QUALITY_SUSTAINED_STUDY.md)).
- **EU edition:**
  - The 720p and motion-blur patches are written for US addresses, and the app correctly refuses them for EU. The log says "720p not available … using 1080p".
  - EU therefore ran at **1080p** in Test 7: about **16–23 FPS while racing**, with the GPU busy about 70%.
  - This matches the earlier finding that 1080p is GPU-bound on this phone.
- The first race finished without a crash.
- The surface went from **39.2 °C to 52.0 °C in about 6 minutes**, while charging, in Balance mode. The thermal guard ended the game correctly.
- **Future priority, not part of this candidate:** 720p patches for the EU edition (CUSA14876).
- This report does not recommend higher performance modes, disabling thermal protection, or kernel changes.

## 6. Save safety audit (read-only inspection)

| Data | Where | Backup status |
|---|---|---|
| External test and mod saves (US): `saves`, `save-backups/test`, `trials`, `trial-backups`, `progress-test`, `progress-unlock` | Phone, `Android/data/…/files` | **Verified on the PC**: `C:\Users\<user>\Documents\CTRNF-save-backups\2026-12-16-before-folder-test\`, 71 files, 148,559,416 bytes. Phone-side and PC-side SHA-256 lists are identical (71/71). Outside the repo. |
| **US main save** (main profile, private storage `files/user/savedata/1/CUSA13795`) | Phone only | **Not on the PC.** adb cannot read private storage. |
| 4 manual backups of the US main save (`save-backups/main/CUSA13795/savedata0-20261217-{004909,004958,004959,005001}`) | Phone only | Present: each folder lists 3 files (checked again today). **Not exported**: owner-only permissions, so adb and MTP cannot copy them. The app has **no** SAF save-export feature (no `ACTION_CREATE_DOCUMENT` in `port/app`), so they were not "exported through SAF". **Their contents are unverified** (no hashes could be taken). |
| EU save (`files/user/savedata/1/CUSA14876`) and its automatic backups | Phone only, private | Created during these tests. Not on the PC. |

**Risk:** if the app is uninstalled or its data is cleared, the US main save and all four of its backups are lost together. `install -r` keeps them.

**Bug (F-4):**
- The Saves page and the `Saves.java` comment say manual backups "can also be copied off the phone".
- But `copyTree` uses `Files.copy`, which keeps the private 0600 mode of the internal files, so they cannot be copied off the phone.

Nothing was exported, restored, overwritten, migrated or deleted during this audit.

## 7. Known issues and future work (prioritised)

### Release blockers (before any release that includes direct-folder reading)
- **B-1, Test 8 not run:** permission revocation, a moved or renamed folder, and the recovery path. These are user-facing failure paths of the new default.
- **B-2, Test 9 not run:** a long session. Descriptor growth over 30+ minutes is unmeasured.
- **B-3, F-4, main-save export:** users cannot get a manual backup off the phone, although the UI says they can. Fix the permissions (or add a SAF export) and correct the text. Until then, a release must not claim that backups can be copied off the phone.
- **B-4, F-3, docs and checklist:** they tell users to pick "Download", which Android 16 refuses. This is a documentation fix only.
- **B-5, F-2, first-run crash, risk to assess:** the `DumpRecentSubmits` null-pointer crash turned a slow first-run GPU frame into a lost session. At minimum, find out whether the stable build is affected the same way. Fixing the dumper (or not running it on slow frames) is low-risk.

### High priority (not blocking the folder feature itself)
- **H-1, EU 720p patch:** EU players get 1080p at about 16–23 FPS in races. Port the 720p (and motion-blur) patches to CUSA14876 addresses, then verify them on the device.
- **H-2, Test 7 completion and Tests 10–11:** two more races on other tracks with cooling in between; US mods and packs; Arabic right-to-left layout and touch areas.

### Optional improvements
- **O-1, external Turnip driver management:** `Drivers.java` exists (import of user Mesa Turnip builds with checks). Not exercised in this candidate's tests. The bundled Turnip stays the default.
- **O-2, display scaling options:** `Display.java` exists (aspect and placement). Further options and device verification remain.
- **O-3, touch-control layout editor:** `ControlsEditor.java` exists. Usability polish and a device pass remain.
- **O-4, launcher improvements:** first-run speed test duration (F-9, about 3 minutes); clearer folder-picking guidance.
- **O-5, update checker and safe APK update:** `Updater.java` exists (GitHub Releases only, SHA-256 and signature checks, the user confirms the install). It needs an end-to-end test with a real release, and the signing-key custody rules apply.
- **O-6, 480p and 60 FPS:** research only. **30 FPS stays the default**, and no 60 FPS or FEX disk cache is enabled by default.

## 8. Release-readiness assessment
**Status: ready for further testing, not ready for release.**

Works and verified:
- adding the game from its folder;
- the permission persisting across a reboot;
- edition detection and US/EU isolation;
- folder-read gameplay reaching races;
- one full user-driven EU race from the folder with no crash;
- the read-only and concurrency guarantees of the broker (offline);
- build integrity, and an upgrade over the stable build without data loss.

Remaining before a release: B-1 to B-5. Strongly advised: H-1 before calling EU "playable at 30 FPS".

**Recommended next phase:** a short, targeted device phase. Run Test 8 and Test 9 under the same 52 °C protocol, then fix F-4 (save export), F-3 (docs) and F-2 (diagnostics crash). Only after that, consider a release candidate. EU 720p (H-1) is the next feature priority.

## 9. State at the end of this audit
- `git status --short`:
  - modified: `README.md`, `README_AR.md`, `docs/{ar,en}/{INSTALLATION,TROUBLESHOOTING,USER_GUIDE}.md`, `port/README.md`, `port/app/{Game,GameInfo,Launcher,Mods}.java`, `tools/mods/make_packages.py`;
  - untracked: `analysis/CTR_60FPS_FEASIBILITY_INVESTIGATION.md`, `CTR_DIRECT_FOLDER_DEVICE_CHECKLIST.md`, `CTR_DIRECT_FOLDER_READING.md`, `CTR_EU_480P_DEVICE_PREPARATION.md`, `CTR_FULL_PERFORMANCE_OPTIMIZATION.md`, `CTR_LAUNCHER_ONBOARDING_AND_BUILD_SYSTEM.md`, `port/app/{Broker,GameFolder,GameLocator,Importer}.java`, `port/patches/0020-…patch`, `tests/broker/`, `tests/launcher/`, `tests/region/`, `tests/results/`, `tools/prepare/`;
  - plus this audit's three new files in `analysis/`.
- Phone:
  - candidate installed (`01813164…`);
  - source `game_source=folder` → `Download/CTR-EU` (CUSA14876);
  - game not running;
  - `Download/CTR-EU` kept (the user decides whether to keep it).
- Nothing committed, pushed or released.
