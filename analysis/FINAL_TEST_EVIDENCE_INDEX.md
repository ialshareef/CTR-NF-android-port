# Test evidence index: direct-folder candidate

Links to the original logs and reports. None of these files was edited by the audit.

| Evidence | What it shows |
|---|---|
| [build-and-apk.txt](../tests/results/2026-12-16-direct-folder/build-and-apk.txt) | Candidate APK SHA-256 `01813164…`, signature and lineage, loader hash, stable inputs unchanged |
| [broker-native.txt](../tests/results/2026-12-16-direct-folder/broker-native.txt) | Native broker tests, 64/64; patch 0020 SHA-256 `fd3b3485…` |
| [launcher.txt](../tests/results/2026-12-16-direct-folder/launcher.txt) | Launcher and edition tests, 46/46 |
| [java-compile.txt](../tests/results/2026-12-16-direct-folder/java-compile.txt) | `javac` of `port/app`, exit 0 |
| [storage-speed.txt](../tests/results/2026-12-17-device/storage-speed.txt) | Tests 3–4: folder vs internal speed, two runs |
| [eu-folder-1-game.log](../tests/results/2026-12-17-device/eu-folder-1-game.log) | Test 5: folder run 1, code-139 crash in `DumpRecentSubmits` after a 767 ms GPU wait; 85 opens |
| [eu-internal-1-game.log](../tests/results/2026-12-17-device/eu-internal-1-game.log) | Test 5: internal copy, reached the race |
| [eu-folder-2-game.log](../tests/results/2026-12-17-device/eu-folder-2-game.log) | Test 5: folder run 2, reached the race; 83 opens |
| [us-isolation-game.log](../tests/results/2026-12-17-device/us-isolation-game.log) | Test 6: US run used `files/game` and `files/boot`; 0 mentions of EU |
| [race1-crash-cove-game.log](../tests/results/2026-12-17-device/race1-crash-cove-game.log) | Test 7: user-driven race, frame stats (copied just before the guard stop; no exit summary) |
| [race-thermal.log](../tests/results/2026-12-17-device/race-thermal.log) | Test 7: surface temperature every 5 s, 39.2 → 52.0 °C, HARD STOP at 01:49:17 |
| [SAVE_EXPORT_FIX.md](SAVE_EXPORT_FIX.md) | Stage 1 fix: SAF save export, test APK `d8cc4aea…` (only `classes.dex` differs from the candidate), docs corrected |
| [save-export-verification.txt](../tests/results/2026-12-17-device/save-export-verification.txt) | Stage 1: 81/81 SHA-256 OK on the PC, 0 size mismatches, main save + 4 manual backups hashes, cross-check 28/28 |
| [SAVE_BACKUP_VERIFICATION.md](SAVE_BACKUP_VERIFICATION.md) ([AR](SAVE_BACKUP_VERIFICATION_AR.md)) | Stage 1 report: all saves and backups verified on the PC |
| [TEST_8_REPORT.md](TEST_8_REPORT.md) ([AR](TEST_8_REPORT_AR.md)) | Test 8 passed: moved folder, permission revoked by Android, Fix-it recovery, re-grant of CTR-EU, registration identical |
| [test8-evidence.txt](../tests/results/2026-12-17-device/test8-evidence.txt), [moved](../tests/results/2026-12-17-device/test8-moved-detected.png), [permission lost](../tests/results/2026-12-17-device/test8-permission-lost.png) | Test 8: EU folder before/after, registration before/after, screenshots of both messages |
| [TEST_9_REPORT.md](TEST_9_REPORT.md) ([AR](TEST_9_REPORT_AR.md)) | Test 9: **low-load stability and memory test only** (automated driving, kart stuck off course); 30 min with no crash, flat RSS (2771–2775 MB), skin peak 47.2 °C; **gameplay validation NOT passed** |
| [GPU_DIAGNOSTIC_CRASH.md](GPU_DIAGNOSTIC_CRASH.md) ([AR](GPU_DIAGNOSTIC_CRASH_AR.md)) | Stage 5: root cause confirmed at source and binary level (dump queries the binary swapchain-acquire semaphore; KGSL binary sync has no `get_value`); the shipped driver's code generation and the stable APK's behaviour are unverified; fix in an isolated tree copy, syntax-checked only, not built |
| [GPU_DIAGNOSTIC_FIX_BUILD.md](GPU_DIAGNOSTIC_FIX_BUILD.md) ([AR](GPU_DIAGNOSTIC_FIX_BUILD_AR.md)) | Fix built and verified offline: test APK `c9946f03…` (same signer, versionCode 8, only `libbbgpu.so` `8dca28ec…` differs from the export APK); configuration reproduced the candidate with 0 code differences; regression test PASS (control crashes); **not installed, device tests pending** |
| [tests/gpu-dump/](../tests/gpu-dump/) | Offline regression test of the dump (extracted code, Mesa-like driver model) |
| [GPU_DIAGNOSTIC_FIX_DEVICE_TEST.md](GPU_DIAGNOSTIC_FIX_DEVICE_TEST.md) ([AR](GPU_DIAGNOSTIC_FIX_DEVICE_TEST_AR.md)) | 2026-12-20: test APK `c9946f03…` installed in place (saves and settings identical); one user-driven USA race, 29.55 FPS mean, skin 27.0→37.8 °C; a natural 727.5 ms GPU wait ran the dump, which completed with 8 binary waits logged "value not read" and no crash. EU source and long sessions unverified. Evidence: `tests/results/2026-12-20-device/` |
| [proposed patch](../port/patches/proposed/Graphics-slow-frame-dump-reads-only-timeline-semaphores.patch) | `1db54a5f…`, diagnostic only |
| [CTR_DIRECT_FOLDER_DEVICE_CHECKLIST.md](CTR_DIRECT_FOLDER_DEVICE_CHECKLIST.md) | Device checklist, tests 0.1–11 (its "pick Download" step is wrong on Android 16) |
| [CTR_DIRECT_FOLDER_READING.md](CTR_DIRECT_FOLDER_READING.md) | Design, hardening fixes and remaining risks |
| [GRAPHICS_QUALITY_SUSTAINED_STUDY.md](GRAPHICS_QUALITY_SUSTAINED_STUDY.md) | US 720p recommendation; 1080p is GPU-bound |
| [CTR_PORT_UX_LAUNCHER_IMPROVEMENTS.md](CTR_PORT_UX_LAUNCHER_IMPROVEMENTS.md) ([AR](CTR_PORT_UX_LAUNCHER_IMPROVEMENTS_AR.md)) | 0.9.0-beta: name CTR port, 13 languages, edition folders, Button Toggle; APK `d5d65555…` (libraries identical to the GPU-fix APK), offline tests in [offline-tests.txt](../tests/results/2026-12-20-release/offline-tests.txt) and [build-and-apk.txt](../tests/results/2026-12-20-release/build-and-apk.txt); new features not yet run on a phone |

Kept outside the repo, not uploaded:
- The device screenshots of 2026-12-17 and 2026-12-20 (`tests/results/2026-12-17-device/*.png`, `tests/results/2026-12-20-device/*.png`): they show game imagery or the phone's status bar, so they stay on the PC; the reports describe what they show.
- PC save backup `C:\Users\<user>\Documents\CTRNF-save-backups\2026-12-16-before-folder-test\`, which holds `README.txt`, `phone.sha256` and `pc.sha256`, 71/71 identical.
- PC SAF export `C:\Users\<user>\Documents\CTRNF-save-backups\2026-12-17-saf-export\`, with `SHA256SUMS.txt`, `SIZES.txt` and `pc-check.txt` (81 OK).
- The EU hash lists from the copy to the phone, 708/708 identical, in the session scratch folder.

Session notes (no separate file):
- Tests 1–2 (adding the folder, persistence after a reboot) were observed on screen.
- Test 6's before/after file-state comparison was printed in the session.
