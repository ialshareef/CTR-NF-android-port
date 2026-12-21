# Device verification report — CTR port 0.9.0-beta on the REDMAGIC 9 Pro (2026-12-21)

Arabic version: `DEVICE_VERIFICATION_REPORT_AR.md`. Evidence: `tests/results/2026-12-21-device/` (text only;
screenshots kept on the PC because they show game imagery or the phone's own screen).

## 1. Device and build (baseline, read before any change)
| | |
|---|---|
| Phone | NX769J (REDMAGIC 9 Pro), serial ends 000C, Android 16 (SDK 36), arm64-v8a, Adreno 750, 56 GB free of 460 GB |
| GPU driver used by the game | bundled Turnip, Mesa 26.3.2 (Vulkan 1.4.363) — unchanged |
| Installed app | `dev.ctrnf.testapp` 0.9.0-beta, versionCode 9, APK SHA-256 `d5d65555…7819` = the public release; updated 2026-12-20 17:14 over the GPU-fix test build, first install 2026-12-13 kept (no reinstall) |
| Signing | release certificate `525fc201…529b`, lineage `3ef42dd6…` → `525fc201…` (checked on the published APK) |
| GPU fix | the installed APK's native libraries are byte-identical to the device-tested dump-fix build (`libbbgpu.so` `8dca28ec…`) |
| Configuration | internal USA copy `game/` (eboot `a12aefe3…`), EU folder registered (`Download/CTR-EU`, eboot `39d716b7…`, 708 files), preset Performance (720p, no motion blur), mod Unlock Everything on, frame pacing on, touch layout Default, performance monitor on, language English |
| Phone settings | not changed (performance mode, refresh rate, driver, thermal) |

## 2. Data protection
- Snapshot of every save, backup, settings and mod file (hash, size) before and after: `data-snapshots.txt`.
- **Unchanged:** all mod saves, `save-backups/` (12 manual backups), progress folders, game folders (no file newer
  than the settings), the EU folder (708 files, same eboot). The PC export from 2026-12-20 still verifies 86/86.
- **Changed, by design:** the test save `trials/t1` (the game rotated its own oldest backup there); `app.properties`
  rewritten by the language test with identical values (only Java's date comment differs);
  `settings/controls/active.properties` was overwritten by choosing a test layout and was restored **byte for byte**
  (hash `0d178da3…` again); the test layout `custom1.properties` I created was removed.
- The main US/EU saves were not used: every run used the test save (`--es progress …/trials/t1`).
- No uninstall, no clear data, no restore or migration of saves, no game file modified.
- The EU runs used a new test save `trials/eu-t1`; the game's own licence agreement and privacy-policy screens were
  accepted inside that test save only, with the user's approval.

## 3. Results
| Check | Result | Evidence |
|---|---|---|
| App launches, name "CTR port" | **Pass [device]** | launcher and the system app-info page |
| Launcher icon | **Pass [device]** for the 0.9.0-beta vector icon (app-info page). The newer approved icon in the working tree is **not** on the phone yet | screenshot on the PC |
| Settings intact after the update | **Pass [device]** | settings values, preset, mod, region, EU registration |
| US/EU registrations intact | **Pass [device]** | `app.properties`, Game setup status |
| Language picker: 13 languages, sorted by English name, native names | **Pass [device]** | Arabic first … Spanish last |
| Partial languages marked | **Pass [device]** | "· partial" / "· جزئية" on the 11 partial ones, not on Arabic or English |
| Arabic RTL, English LTR | **Pass [device]** (two cosmetic defects, `KNOWN_ISSUES.md` #9) | rows, top bar, menu drawer from the right |
| Existing touch controls | **Pass [device]** | on-screen ✕ advanced the title and menus |
| Button Toggle, Tap to toggle | **Pass [device]** | ⇄ turns the button into amber ▼; the same button then moved the menu cursor down; it stayed on ▼ for the next press |
| Button Toggle, Hold to switch | **Partial [device]** | ▼ while ⇄ is held, ✕ after release; a second finger at the same time cannot be injected by adb |
| Reset: app ☰ menu | **Pass [device]** | back to ✕ after Continue |
| Reset: focus loss | **Pass [device]** | notification shade while ⇄ held: back to ✕, no button stuck |
| Reset: background | **Pass [device]** | Home and back: game paused/continued, button ✕ |
| Hide / show controls | **Pass [device]** | setting toggled and restored (`touch_hidden=0`) |
| Toggle during real driving | **Pass [device]** | holding the toggle button (✕) accelerated the kart in a race |
| Game → launcher (Exit Game) | **Pass [device]** | waited for a quiet save folder, ended, launcher in front |
| US race, 720p Performance | **Pass [device]** | see section 4 |
| GPU errors | **Pass [device]** | 0 device lost, 0 Vulkan errors, 0 timeouts, 0 allocation failures |
| Natural slow-frame diagnostic event | **Not reproduced** | no wait long enough in this session; the 2026-12-20 event (727.5 ms, dump completed) remains the device evidence |
| Binary waits never queried as timeline | **[auto]** gpu-dump regression; **[device]** 2026-12-20 dump | not re-run (no event) |
| Optional `update3.pak`, `update_hub3.pak` missing | **Not fatal [device]** | logged once, game normal |
| EU from its own folder (`Download/CTR-EU`, read in place) with 0.9.0-beta | **Pass [device]** | edition shown CUSA14876 · Europe; "game read in place from Download/CTR-EU (719 entries)"; boot files `boot-CUSA14876/`; saves in `trials/eu-t1/…/CUSA14876/`; USA-only mod and motion-blur patch refused with a log line; 720p refused (1080p) as designed in 0.9.0-beta |
| EU race 1080p, cold-cache intro crash | **Pass [device], not reproduced** | race intro and a 3-min race on Crash Cove without a crash (section 4) |
| EU 720p (test APK + `graphics-CUSA14876/`) | **Pass [device]** | launcher shows "performance · 720p" for EU; log "Patches: 3 writes, 10 bytes applied", render target 1280×720; race at 30 FPS, no errors (section 4) |
| Install over the public build and back (`adb install -r`, same key, versionCode 9) | **Pass [device]** | data kept both times, first-install date 2026-12-13 unchanged, final APK `d5d65555…` |
| Folder permission kept across two reinstalls | **Pass [device]** | the EU folder still listed and readable after both installs |
| Switching source EU folder → internal USA copy | **Pass [device]** | Game setup radio list; `game_source=internal` |
| Save export | **Not repeated** | implementation unchanged since the 86/86 PC verification |
| Game folder selection / permission after restart | **Not repeated** | verified on the phone on 2026-12-16/17 with the same code path; the 0.9.0 edition-folder migration UI is [auto] only |

## 4. US race measurements (0.9.0-beta, internal copy, test save, 720p Performance, mod on, Balance mode)
| | |
|---|---|
| Session | 11.3 min in all (menus, toggle tests, 3.5-min race on Crash Cove, 3 laps set, reached lap 2) |
| Race FPS (t = 455–630 s, 5,250 frames) | mean **30.00**, median 33.3 ms, p99 35.7 ms (1% low 28.0 FPS), worst 53.7 ms, 1 frame over 50 ms |
| Temperatures (thermal HAL) | skin max **34.9 °C** (limit 52 °C; guard set at 51 °C), GPU sensors max 53.6 °C, CPU max 83.4 °C, thermal status 0 throughout |
| Memory | game RSS max 2,676 MB; phone RAM about 8.7–10.5 GB used of 15 GB |
| GPU | 500–903 MHz, about 71–82 % busy at the 30 FPS cap |

## 4b. EU races (Crash Cove, test save `trials/eu-t1`, Balance mode, same driving method: accelerate only)
| | EU 1080p (0.9.0-beta) | EU 720p (test APK) | US 720p (0.9.0-beta, for reference) |
|---|---|---|---|
| Race window | 175.0 s, 5,250 frames | 171.1 s, 5,132 frames | 175.0 s, 5,250 frames |
| Mean FPS | **30.00** | **29.99** | 30.00 |
| 1% low / p99 | 28.2 FPS / 35.5 ms | 28.1 FPS / 35.5 ms | 28.0 FPS / 35.7 ms |
| Worst frame, frames > 50 ms | 51.5 ms, 1 | 77.0 ms, 3 | 53.7 ms, 1 |
| GPU clock mean (range) | 725 MHz (578–903) | **566 MHz** (231–834) | 570 MHz |
| GPU busy mean | 79.9 % | 75.8 % | 75.1 % |
| Game memory (RSS) | 2,817 MB | 2,646 MB | 2,634 MB |
| Skin max / thermal status | 40.1 °C / 0 | 40.0 °C / 0 | 34.9 °C / 0 |
| Device lost, Vulkan errors, timeouts, alloc failures | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 |

Findings: with a warm shader cache the EU edition holds the 30 FPS cap even at 1080p on this phone (the earlier
16–23 FPS figure came from older builds and cold caches); 720p gives the same frame rate at about 22 % lower GPU clock
(less power and heat headroom), which is the purpose of the Performance preset. Screenshots of the 720p race show a
normal picture (no corruption; softer, as with the USA 720p). The longest GPU wait in the 720p race was 66 ms; no
natural long-stall diagnostic event (it needs several hundred ms) occurred in any of the three races.
The kart was not steered (it ran into walls at times), identically in all runs; a human race may load the GPU more.

## 5. Builds made in this session (local only, nothing published)
`CTR-NF-Android-0.9.0-beta-eu720-test.apk`: versionCode 9, versionName `0.9.0-beta-eu720-test`, SHA-256
`b584ff836c195177b7f48380a8b904008ae52f8a0597716a0cd524218bbc94a9`, 9,321,235 bytes, release key (v3, same lineage),
native libraries identical to the device-tested dump-fix build, the approved working-tree icon. Installed only for the
EU 720p run, then the public 0.9.0-beta (`d5d65555…`) was reinstalled. The size difference to 0.9.0-beta (+1.5 MB)
is the approved PNG launcher icon (five densities), not code. Its launcher icon was not inspected on the phone.
The EU text "experimental, untested" in the Region row was changed afterwards to "tested on one phone" (source only).

## 6. State left on the phone
Public 0.9.0-beta installed (`d5d65555…`); game source the internal USA copy; region USA; graphics, mods, driver,
touch layout and language as at baseline; the EU folder still registered. The four EU graphics files I pushed were
removed. New on the phone: the test save `trials/eu-t1` (EU, created by these runs) and the app's own
`edition_CUSA14876_*` keys in `app.properties`, which 0.9.0-beta writes on its first settings save after the update
(same folder as `folder_*`; the rest of the file is byte-for-byte the baseline size with the same values).
Diff: `data-snapshot-after-eu.txt`.
