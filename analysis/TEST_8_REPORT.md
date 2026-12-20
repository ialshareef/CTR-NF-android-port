# Test 8: SAF permission and folder recovery

Date: 2026-12-17, 02:10–02:18. Device: REDMAGIC 9 Pro, Android 16. App: the export test APK `d8cc4aea…`. It differs from the candidate only in `classes.dex` (save export); the folder code is unchanged.

**Result: PASSED** for every scenario this phone can produce without data loss. Arabic: [TEST_8_REPORT_AR.md](TEST_8_REPORT_AR.md). Evidence: [test8-evidence.txt](../tests/results/2026-12-17-device/test8-evidence.txt) and two screenshots.

## Method (nothing of the original game moved or changed)
- **Disposable folder:** `Download/CTR-T8`, holding copies of only `eboot.bin` and `sce_sys/param.sfo` taken from `CTR-EU`. Those are the two files a folder needs to register.
  - The originals were only read.
  - The game was **never started** from the test folder.
  - The folder was deleted at the end. It held only those two copies.
- **Moves:** "moved" was done with `mv`, outside the app.
- **Revocation:** done by renaming the folder in Android's own Files app. A rename through SAF makes Android revoke the grants on the old document, the way a user loses access in practice.
  - The phone has no shell command that revokes a single grant.
  - Clear Data is forbidden.
- **Baseline before the test:** the EU folder's file count, bytes, newest modification time and the hashes of `eboot.bin` and `param.sfo`; the app's folder registration.

## Results

| # | Scenario | What the app did | Result |
|---|---|---|---|
| 1 | Register the disposable folder (Game setup → Choose another game folder… → `Download/CTR-T8` → Use this folder → Allow) | "Game added: CUSA14876 01.21 · runs from its original folder, nothing copied". Persisted read grant for `CTR-T8`. The previous `CTR-EU` grant was **released**: the app gives back a folder's grant when switching away from it. | Verified |
| 2 | Folder moved outside the app (`mv CTR-T8 CTR-T8-moved`) | Play page: Overall **Needs setup**; Game files: "The game folder is no longer there (moved or deleted): pick the folder again in Game setup". **PLAY disabled** with that reason. Button "Fix it: Game setup". | Verified (screenshot) |
| 3 | Recover from the move: Game setup → "Fix it: pick the folder again…" → `CTR-T8-moved` | "Game added…", Overall **Ready**, "Runs from: Download/CTR-T8-moved". The old grant was released, so there is exactly one persisted grant. | Verified |
| 4 | Permission revoked (renamed in Android's Files app to `CTR-T8-moved-renamed`) | Android removed the app's grant; the grant list shows none for the folder. The app: Overall **Needs setup**; "**Permission to read the game folder was lost**: pick the folder again in Game setup". This is the separate message for lost permission, distinct from "moved". Game setup offers "Fix it: pick the folder again…". | Verified (screenshot) |
| 5 | Re-grant through SAF and recover: Fix it → `Download/CTR-EU` → Use this folder → Allow | Overall **Ready**, "Runs from: Download/CTR-EU". Registration (`game_source`, `folder_tree`, `folder_doc`, `folder_title`, `folder_version`, `folder_where`) **identical to before the test**. `folder_sha` is the same as the EU eboot's (`39d716b7…`). One persisted grant, for `CTR-EU`. | Verified |
| 6 | Integrity afterwards | `CTR-EU`: 708 files, 23,777,698,348 bytes, the same newest modification time, the same `eboot.bin` and `param.sfo` hashes. The US/EU game and boot folders are unchanged since the Test 6 baseline. External save files: 43, unchanged. | Verified |

## Not covered
- **PLAY's state in the lost-permission case:** the reason and "Needs setup" were seen on the Play page, but the button's enabled flag was only captured in the moved case.
- **Removable SD card unmounted while selected:** no SD card in this phone. The code maps provider errors to "no longer there … or cannot be reached"; this was reviewed but not exercised.
- **Revocation by Clear Data or reinstall:** forbidden. It would also remove the app's settings, so it is a first-run case rather than a recovery case.
- **The folder disappearing during gameplay:** not tested, because forcing it on the real game folder is forbidden. The broker's per-file EIO handling is covered by the offline tests only.

## Findings
- **By design, worth documenting:** switching to another folder releases the previous folder's grant. Going back to it means picking it again, as was done in step 5.
- **Follow-up, not fixed:** the export picker (Stage 1) and the game picker open where the picker was last used. Once, that was inside `CTR-EU`. Export only ever creates a **new** `CTRNF-saves-…` folder, but a user could still pick the game folder as the export target and add a folder inside it. A small guard (refusing an export target that is the registered game folder) is suggested.

## Stage 4 safety
Test 8 passed. The EU folder source is selected again and intact, and the saves are untouched. **Test 9 is safe to begin** under the 52 °C protocol.
