# Save export through SAF: the fix

Date: 2026-12-17. Status: **implemented, installed as an update (`install -r`, user-approved) and verified on the phone.** All 81 exported files match on the PC: see [SAVE_BACKUP_VERIFICATION.md](SAVE_BACKUP_VERIFICATION.md).

## Why export was impossible
- The **main save** lives in the app's private storage: `/data/user/0/dev.ctrnf.testapp/files/user/savedata/…`.
  - adb cannot read it, because the release build is not debuggable.
  - MTP cannot see it at all.
- **Manual backups** (`Saves.backup` → `copyTree`) go to the external folder `Android/data/…/files/save-backups/`.
  - But `copyTree` uses `Files.copy`, which keeps the private files' owner-only mode (0600).
  - adb (`Permission denied`) and MTP can therefore not copy them, although the Saves page and the `Saves.java` comment said they "can be copied off the phone".
- The app had **no** save-export feature. There is no `ACTION_CREATE_DOCUMENT` and no write-enabled `ACTION_OPEN_DOCUMENT_TREE` anywhere in `port/app`; the only folder picker is read-only and used for game and boot folders.

## The change (smallest isolated fix)
- **New file `port/app/SaveExport.java`.** It exports:
  - `files/user/savedata` → `main/savedata`;
  - `files/user/savedata_backups` → `main/savedata_backups`;
  - `Android/data/…/files/save-backups` → `save-backups` (the 4 main-save manual backups included);
  - `Android/data/…/files/saves` → `mod-saves`.
  - No game files and no caches.
- **Read-only on the originals:** they are only opened with `FileInputStream`. Symbolic links are skipped.
- **Never replaces anything:**
  - everything goes into a **new** folder `CTRNF-saves-<yyyyMMdd-HHmmss>`, with `-2`, `-3`, … if that name already exists in the picked folder;
  - every file and folder inside is created new;
  - if the provider gives a created document any other name, the export stops.
- **Verified copy:**
  - each file is hashed (SHA-256) while it is read and written;
  - its size is compared with the original's;
  - the copy is read back through SAF and hashed again;
  - any difference stops the export with an error.
- **Manifest:** `SHA256SUMS.txt` holds the originals' hashes in `sha256sum` format, and `SIZES.txt` the sizes. Both are written last, so a computer can run `sha256sum -c SHA256SUMS.txt`.
- **Refused while the game runs**, because it may be writing the save.
- **`Launcher.java`, Saves page:**
  - a "A copy off the phone" panel with an **Export saves to a folder…** button, disabled while the game runs or an export is in progress;
  - the folder picker opens with read and write grants; no persistable permission is kept;
  - progress shows as "Exporting n / N: <file>";
  - the completion message gives the file count, the size and the folder name;
  - an error message says that no save was changed.
- **Corrected text:**
  - the Saves page no longer says backups can be copied off the phone;
  - the `Saves.java` comment now explains the permissions and points to `SaveExport`.
- **Not changed:**
  - `Saves.copyTree` permissions, backup, restore and every other path;
  - the native code and the frozen candidate.

## Documentation corrected
- `docs/{en,ar}/INSTALLATION.md`:
  - pick the game's own folder (open `Download`, then `CTR`), then Use this folder, then Allow;
  - Android refuses the storage root, `Download` itself, `Android/data` and `Android/obb`;
  - the boot-file import goes to a folder of its own, such as `Download/CTR-boot`.
- `docs/{en,ar}/TROUBLESHOOTING.md`: the permission row, same correction.
- `docs/{en,ar}/USER_GUIDE.md`: Saves section. It now says backups cannot be copied in place, and describes **Export saves to a folder…** with the `sha256sum -c` check.
- `analysis/CTR_DIRECT_FOLDER_DEVICE_CHECKLIST.md`: step 1 corrected.

## Build (separate test APK; the frozen candidate is untouched)

| | |
|---|---|
| Test APK | `~/perf-phase/apk-save-export/ctr-save-export.apk` (copy in the session scratch folder) |
| SHA-256 | `d8cc4aeaa25cd700ade190aeca3bf6314d3700f3c6a9ef02c820ceab0a58a945` |
| Package | `dev.ctrnf.testapp`, versionCode 8, 0.8.3-beta (same as installed) |
| Signature | v3 verified, signer `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as the installed app, so it installs as an update with no uninstall |
| Contents | Same entry list as the candidate. **Only `classes.dex` differs.** Libraries, assets and manifest are byte-identical. |
| Pipeline check | The frozen sources (snapshot `~/perf-phase/candidate-src-frozen`) rebuild to a `classes.dex` byte-identical to the candidate's, so the only difference is the code change. |
| Tests | `javac` and `d8` succeeded. `tests/launcher/run.sh`: 46 passed, 0 failed. |
| Frozen candidate | `~/perf-phase/apk-ctr-folder/ctr-ctr-folder.apk`, `01813164…`: unchanged. The stable build folder was not used. |

## Remaining risks
- SAF provider behaviour (the names of created documents) is checked at run time; an unexpected provider stops the export rather than misnaming files.
- The app-side hashes in `SHA256SUMS.txt` are computed by the app from the private originals. The PC check is independent for the copy, but the originals themselves can only be read by the app.
