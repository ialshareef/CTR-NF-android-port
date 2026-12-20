# GPU diagnostic fix: device install and verification (2026-12-20)

**Result:**
- **Installed:** the GPU dump-fix test APK was installed as an in-place update and runs.
- **Dump completed:** a natural GPU wait of **727.5 ms** triggered the slow-frame dump during one user-driven race. The dump **completed without a crash**: each binary acquire wait was logged as `binary or unknown, value not read`, and the timeline waits were read normally. The game then kept running until I stopped it.
- **Saves:** the main save and its backups are unchanged.
- **Not done:** no rollback, and nothing committed.

Arabic: [GPU_DIAGNOSTIC_FIX_DEVICE_TEST_AR.md](GPU_DIAGNOSTIC_FIX_DEVICE_TEST_AR.md). Build: [GPU_DIAGNOSTIC_FIX_BUILD.md](GPU_DIAGNOSTIC_FIX_BUILD.md).

## 1. Checks before installing
| Check | Result |
|---|---|
| Test APK SHA-256 | `c9946f037efc7d720468b084645996149bf77f6bab81b20fd9a0233bcb8789d7`, matches |
| Package / versionCode | `dev.ctrnf.testapp` / 8 |
| Signer and lineage | v3, `525fc201…`; lineage debug `3ef42dd6…` → release `525fc201…`, same as installed |
| Installed base | pulled from the phone: `d8cc4aea…` (the export test APK), last updated 2026-12-17 02:05:43, as expected |
| Frozen candidate / export APK files | `01813164…` / `d8cc4aea…`, unchanged |
| Four main-save backups exported and verified on the PC | yes. The 2026-12-17 export re-checked today: 81 of 81 OK; all four backups' `SYS-DATA.sav` = `84bde7f1…` |
| Skin temperature | 29.3 °C before installing, 27.1 °C at race start |

**Finding before install (recorded, not changed):**
- The launcher settings were last written on **2026-12-17 at 03:15**, after Test 9 (02:52) and while the phone was off adb.
- They now say `game_source=internal` (the USA copy in `game`), `region=usa`, and the mod `unlock-everything=1`.
- The EU folder registration (`folder_*`, `Download/CTR-EU`) and its grant are intact.
- **So the EU direct-folder source was not selected.** By your choice ("Race on current USA"), the race used this current setup unchanged.

## 2. Install
- **Command:** `adb install -r` at 14:35:25–14:35:28. Result: `Success`.
- **Installed APK pulled back:** **`c9946f037efc7d720468b084645996149bf77f6bab81b20fd9a0233bcb8789d7`**.
- **No reinstall:** versionCode 8, signatures unchanged, first-install time still 2026-12-13 05:22:35. That rules out an uninstall or clear-data.
- **Preservation:** a snapshot was taken before and after the install, covering:
  - all settings files' hashes;
  - all 43 external save and backup files;
  - the game and boot folders, and `Download/CTR-EU` (708 files, eboot `39d716b7…`).

  The two snapshots are **identical**.
- **Launcher:** cold start in 175 ms, status Ready, "USA 01.21 (CUSA13795)", performance 720p, 1 mod on, bundled Turnip.
- **Old crash file:** the `crash.txt` there dates from 2026-12-15 and comes from the phone's game-assist service, not this build.

## 3. GPU dump behaviour (the key result)
From [gpufix-race-game.log](../tests/results/2026-12-20-device/gpufix-race-game.log), lines 1405–1438:
```
Slow prepare: waited 727.5 ms for the GPU to finish frame tick 9561 (this frame: tick 9563)
  draw scheduler 0x7bc50f7d78, presenter scheduler 0x7bc5108650
Recent submissions (oldest first):
  992.4 ms ago: scheduler 0x7bc50f7d78 signals 9547, 29 command buffers, waits:
  969.2 ms ago: scheduler 0x7bc5108650 signals 1, 1 command buffers, waits: [sema 7927fc7630 binary or unknown, value not read] [sema 7a67fcea30 value 9547, now 9562]
  ... (24 submissions, 8 presenter submissions, each the same pattern)
  736.1 ms ago: scheduler 0x7bc5108650 signals 1, 1 command buffers, waits: [sema 7927fc7550 binary or unknown, value not read] [sema 7a67fcea30 value 9561, now 9562]
Slow flip: ...
Stall: 736.5 ms frame; ...
```
- **The trigger was natural:** I forced nothing and applied no heat. It is the same situation that crashed on 2026-12-17: the presenter scheduler's submissions, whose first wait is the swapchain's binary acquire semaphore.
- **The fix took the new path:** all 8 binary acquire waits (handles `7927fc7630`, `…7550`, `…8f90`, rotating) were printed **without** a counter query. The draw timeline wait (`7a67fcea30`) was read (`now 9562`).
- **The dump finished:** the game printed the lines that follow it (Slow flip, Stall) and ran for about another 60 s, until my planned stop.
- **Clean errors:** host faults 0; `device_lost_total=0`, `vk_errors_total=0`, `timeouts_total=0`.
- **Observation, not part of this fix:** the stall came from a 736 ms `vkQueueSubmit` ("Slow submit (direct)"). The same kind of driver-side stall preceded the original crash.

## 4. The race
| Item | Value |
|---|---|
| Setup | USA 01.21, performance 720p, motion blur off, Unlock Everything (its separate save), Balance mode; nothing changed |
| Driver | you drove one race, which reached the post-race menu (Retry / Change level / Quit); see [gpufix-race-end.png](../tests/results/2026-12-20-device/gpufix-race-end.png) |
| Session | game process from 14:38:03; stopped by me at 14:41:46 after you finished (exit 137, "killed by the app"); 223 s including menus |
| Frame rate (game's Frame stats, 43 intervals) | mean 29.55 FPS; lowest 24.7; 7 intervals under 29; worst single frame 333.5 ms (while loading, about t = 65 s) |
| Slow GPU waits above 20 ms | 107; one above 200 ms (727.5 ms → the dump) |
| Memory (game RSS) | 1.77 → 2.70 GB while loading, then steady at 2.66–2.70 GB |
| Skin temperature | 27.0 °C at start → 37.8 °C at the end; 52 °C stop not reached |
| Stability | no crash, no device loss, no Vulkan errors |

## 5. Save activity
**Expected activity (all inside `saves/mods-unlock-everything`):**
- The mod save `SYS-DATA.sav` was rewritten at the end of the race (`f44cefad…` → `413bd0ab…`).
- The game's own runtime made its single rotating automatic backup: a new `savedata0-20261220-143843` holding the pre-race state `f44cefad…`. It removed the previous automatic backup, `savedata0-20261214-233528` (`86341454…`). **That one is preserved in the PC export** (same hash).
- The mod's trophy list `unlocked.txt` was updated.

**Unchanged:**
- The main save: USA `savedata0`, 7.0 MB, 2026-12-14 17:35, as shown on the Saves page.
- The EU save: 2026-12-17 03:06.
- The four main manual backups (sizes and times), the other backups, the settings files and the game folders.

Full lists: [gpufix-race-saves.txt](../tests/results/2026-12-20-device/gpufix-race-saves.txt).

**Note:** the mod save had already changed after the 2026-12-17 export (`273d0e7d…` then, `f44cefad…` before this race), most likely from your own play. Its pre-race state exists only on the phone, as the new automatic backup. A fresh export would put it on the PC.

## 6. Still unverified
1. **The EU direct-folder source with this build:** not tested, because the source was the internal USA copy.
2. **One natural event only.** The dump ran once (it runs at most 3 times a session). A wait with a timeline semaphore of a scheduler not in the note ring was not seen.
3. **Long sessions** with this build were not run (only one short race).
4. **The 736 ms submit stall** itself is a separate, known driver-side behaviour, and is not addressed.
5. **Rollback** to the export APK `d8cc4aea…` (same signer) was not needed and not done.

## Evidence (tests/results/2026-12-20-device/)
- `gpufix-install-evidence.txt`: identities and the before/after snapshot.
- `gpufix-launcher.png`
- `gpufix-race-samples.log`: 30 s samples and the stop reason.
- `gpufix-race-game.log`: the full game log, sha256 `6a31cf14…`.
- `gpufix-race-end.png`
- `gpufix-race-saves.txt`
