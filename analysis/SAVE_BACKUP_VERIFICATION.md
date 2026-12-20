# Save backup verification (Stage 1)

Date: 2026-12-17. Result: **PASSED.**
- The US main save, all four of its manual backups, the EU save, every automatic backup and the mod saves are on the PC.
- Every file is verified by SHA-256 and size on the PC side.
- No save was changed, restored, migrated or deleted. The phone-side backups are still there.

Arabic: [SAVE_BACKUP_VERIFICATION_AR.md](SAVE_BACKUP_VERIFICATION_AR.md). The fix: [SAVE_EXPORT_FIX.md](SAVE_EXPORT_FIX.md). Raw evidence: [save-export-verification.txt](../tests/results/2026-12-17-device/save-export-verification.txt).

## What was done
1. **Before:** the installed APK was the frozen candidate (`01813164…`). The phone held 43 files in `save-backups` and `saves`, plus the 4 main manual backups `savedata0-20261217-{004909,004958,004959,005001}`.
2. **Installed the export test APK with `adb install -r`** (user-approved), with no uninstall and no clear-data.
   - On the phone: `d8cc4aeaa25cd700ade190aeca3bf6314d3700f3c6a9ef02c820ceab0a58a945`, versionCode 8, updated at 02:05:43.
   - After the install: the same 43 files, the same 4 backup folders, and `game_source=folder` unchanged.
3. **Saves → Export saves to a folder…** In the picker:
   - The picker opened inside the game folder `CTR-EU`. Nothing was created there.
   - I went up to `Download`. The picker shows "Can't use this folder" for Download itself, which confirms the documentation fix.
   - I created a new empty folder `Download/CTRNF-saves`, then pressed Use this folder → Allow.
4. **App result:** "Exported: 81 files (170.2 MB) to the new folder CTRNF-saves-20261217-020733. Every copy matched its original (SHA-256)…"
5. **Pulled to the PC** with `adb pull -a`: 83 files (81 + `SHA256SUMS.txt` + `SIZES.txt`), 178,469,796 bytes. Destination: `C:\Users\<user>\Documents\CTRNF-save-backups\2026-12-17-saf-export\`, outside the repo.

## PC-side results

| Check | Result |
|---|---|
| `sha256sum -c SHA256SUMS.txt` on the PC | **81 OK, 0 failed** |
| Sizes against `SIZES.txt` | **0 mismatches** |
| Files present | 81 of 81 |
| Cross-check against the 2026-12-16 backup, which adb pulled directly (not through the app) | **28 overlapping files, 28 identical.** The app's hashing agrees with an independent read. |

Files by area: `main/savedata` 9, `main/savedata_backups` 29, `save-backups/main` 12, `save-backups/mods-unlock-everything` 3, `save-backups/test` 9, `mod-saves/mods-unlock-everything` 19.

## The main save and its four backups

| Item | SYS-DATA.sav SHA-256 | Status |
|---|---|---|
| US main save `main/savedata/1/CUSA13795/savedata0` | `84bde7f1…6c7967` | **Verified on the PC** |
| Manual backup `savedata0-20261217-004909` | `84bde7f1…6c7967` | **Verified on the PC** (data + meta, 3 files) |
| Manual backup `savedata0-20261217-004958` | `84bde7f1…6c7967` | **Verified on the PC** |
| Manual backup `savedata0-20261217-004959` | `84bde7f1…6c7967` | **Verified on the PC** |
| Manual backup `savedata0-20261217-005001` | `84bde7f1…6c7967` | **Verified on the PC** |
| US second slot `savedata1` | `be2133eb…` | Verified on the PC |
| EU save `CUSA14876/savedata0` (made during the tests) | `ab97111d…` | Verified on the PC |

- The four manual backups are byte-identical to the current main save, as expected. They were made from it on 2026-12-17 00:49–00:50, and the main save's date is 2026-12-14 17:35, so it has not changed since.
- `param.bin` and `icon0.png` also match across all five.

## What "verified" means here, and its limit
- **Copy integrity is independently verified:** the files on the PC hash to the values the app recorded, with no tool of the app involved on the PC.
- **The originals' hashes were computed by the app.** Nothing else can read private storage on a non-debuggable app without root.
- The 28-file cross-check against adb-direct copies shows the app's reading and hashing are correct wherever an independent read is possible.

## Remaining risks
- The phone still holds an extra copy in `Download/CTRNF-saves/`, which is harmless. The user may keep or delete it.
- The phone now runs the **export test APK** (`d8cc4aea…`), not the frozen candidate. They differ only in `classes.dex`: the export feature and two text corrections. The rollback options are the candidate `01813164…` and the stable build `5d7b0c93…`, both `install -r` with the same signer.
- The Export button looked enabled in the UI dump after the export. During the export, a disabled state could not be confirmed visually. A minor cosmetic point: a second press is ignored in code (the `exporting` flag).

## Next stage
Stage 3 (Test 8) is safe to begin: every save and backup is verified on the PC.
