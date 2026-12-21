# Game folder move and save export / restore (2026-12-21)

Labels: **[device]** done on the phone, **[auto]** automated tests, **[source]** code only, **[not done]**.

## Part 1 — moving the games to game/CTR-Port/{US,EU}: DONE and verified [device]
| | Original | Final | Files | Bytes | Fingerprint |
|---|---|---|---|---|---|
| USA | `/sdcard/Android/data/dev.ctrnf.testapp/files/game` (the app's internal copy, in use) | `/sdcard/game/CTR-Port/US` | 708 (12 folders) | 23,151,248,259 | eboot `a12aefe3…`, param.sfo `3e951742…` |
| Europe | `/sdcard/Download/CTR-EU` (registered folder) | `/sdcard/game/CTR-Port/EU` | 708 (12 folders) | 23,777,698,348 | eboot `39d716b7…`, param.sfo `44764817…` |
| Europe, 2nd copy | `/sdcard/Android/data/dev.ctrnf.testapp/files/game-CUSA14876` | deleted after verification (user's instruction) | 708 | 23,777,698,348 | identical to the EU destination |

How:
1. Per-file SHA-256 manifests of all three copies (on the phone, ~1 GB/s). `/sdcard/game` did not exist: no conflicts.
2. A 3 GB test showed that `Download` → `game` is a true rename (same inode, instant), while the app's own folder → `game`
   is done by `mv` as copy-then-delete. So Europe was **renamed** (`mv`, inode unchanged, no copy ever existed) and the USA
   copy was **copied** (`cp -a`, 1 min 58 s) and its source kept until everything was verified.
3. Both destinations re-hashed: the manifests are byte-identical to the sources (708 paths, sizes and SHA-256 each; 12 folders,
   no links). Evidence: `tests/results/2026-12-21-device/game-migration-manifests.txt`.
4. CTR port (installed public 0.9.0-beta, unchanged): Game setup → Choose another game folder → system picker →
   `game/CTR-Port` → Use this folder → Allow. The app answered "Edition folders kept: USA (game/CTR-Port/US), European
   (game/CTR-Port/EU)" — each edition identified by its param.sfo and checked against its executable's fingerprint, not the
   folder names. "Play this edition: USA" → `game_source=folder`, `folder_where=game/CTR-Port/US`, fingerprint `a12aefe3…`.
   Game setup shows Overall: Ready. Both edition rows show their new folders at 01.21.
5. Before deleting the old copies: neither was the active source; both were re-hashed and found identical, file for file, to
   their verified destinations (no unique file). Then `files/game` and `files/game-CUSA14876` were removed (`rm -r`).
   A fingerprint of every readable file in boot, boot-CUSA14876, saves, save-backups, settings, mods, graphics, trials and
   progress folders was identical before and after (`37c4e8ba…`); the four owner-only manual backups are still present
   (4 × 7,340,032 bytes). Free space 56 → 78 GB.

Notes:
- While checking the result, one of my taps switched the played edition to Europe by mistake; it was switched straight back
  to USA (same settings as before the move: USA from its folder, region usa).
- Android still lists the read permission for the old, now absent `Download/CTR-EU` folder; harmless (the app releases it when
  it next rewrites its folder list), not removed by hand.
- Found while checking: Game setup said "The app also holds an internal copy of it: files/folder" when the game runs from a
  folder and no internal copy exists (an existing 0.9.0-beta label bug, visible now that the internal copies are gone).
  Fixed in `Launcher.java` (the played folder itself is no longer counted as an internal copy) [source + auto], not on the phone.
- The game was not started; the app was not reinstalled.
## Part 2 — Export Save and Import / Restore Save: implemented [source] + [auto], not on the phone
Existing (kept): main save in the app's private storage `files/user/savedata/1/<TITLE>/`, the runtime's automatic copies in
`files/user/savedata_backups/1/<TITLE>/`, manual backups in `files/save-backups/<profile>/<TITLE>/`, mod saves in `files/saves/`.
The save locations do not change. The earlier "Export saves to a folder…" (everything, `CTRNF-saves-<time>`) stays.

New (`port/app/SaveBackup.java`, the Android side in `SaveExport.java`, UI in `Launcher.java` Saves page → "Export and restore a save"):
- Per edition: **Export Save (USA/European)…** and **Import / Restore Save (USA/European)…**, through Android's folder picker (SAF);
  no paths to type, no new permissions. In a test start (`--es progress`) they act on the test folder only.
- Export writes a new `CTR-port-Save-Backup-YYYY-MM-DD` (-2, -3… if taken) with `save/`, `automatic-backups/`,
  `manual-backups/<profile>/`, `SHA256SUMS.txt` and the manifest `CTR-port-backup.txt` (region, title, date, app version, per file
  SHA-256, size, relative path) written last; each copy is read back and hashed. A cut-short export has no manifest and can never be restored.
- Restore: reads the whole folder into `files/restore-staging`, checks the manifest (format, region = title, counts, safe paths),
  every file's size and SHA-256, no unlisted save files, and the edition chosen. Shows date, edition, app version, file count and
  status; refused backups show why and change nothing. On "Restore": safety backup of every current slot as manual backups (listed on
  the Saves page, restorable), new save copied beside the old and checked, swapped in by renames, checked in place; on failure the
  previous save is put back. `recover()` repairs a swap cut short. Only `save/` is restored; backups in the folder never replace the
  phone's backups. Blocked while the game runs; one export/restore at a time (lock shared with the old export).
- Old `CTRNF-saves-*` exports have no manifest and are refused for restore (their own SHA256SUMS still let a computer check them).

### Tests
- `tests/launcher/SaveBackupTest.java` [auto]: 43 checks, 0 failed: folder naming, one-edition export, manifest content, source
  unchanged, no overwrite, no-save refusal; valid US and EU backups; wrong-edition, damaged, missing file, unlisted file, missing
  manifest, arbitrary folder, six kinds of broken manifest refused; restore in place, safety backup (data+meta), other edition and
  existing backups untouched, restore without previous save, staged copy changed → refused with save unchanged, wrong-edition
  manifest refused, interrupted swap recovered, complete save never replaced by recover, single-operation lock.
- All launcher tests 2,613 passed, 0 failed; GPU dump regression PASS; aapt2 compile+link OK; i18n catalog refreshed (643 texts,
  Arabic and English complete).
- Test APK `CTR-NF-Android-0.9.0-beta-saves-test.apk` (local, versionCode 9, release key) SHA-256
  `679e88932bdc94d395c260df400adb971d3dc97faac3e3cd3f4c642eca77aa42`. **Not installed:** the task forbids reinstalling CTR port, so
  the new screens, the SAF picker flow and RTL layout of the new panel are not verified on the phone.

## Files
New: `port/app/SaveBackup.java`, `tests/launcher/SaveBackupTest.java`, this report, `tests/results/2026-12-21-device/game-migration-manifests.txt`.
Changed: `port/app/SaveExport.java` (SAF glue added; old export unchanged), `port/app/Launcher.java` (new panel, request codes, internal-copy label fix,
shared lock), `tools/i18n/catalog.tsv`, `tools/i18n/REPORT.md`. Icon resources untouched.
