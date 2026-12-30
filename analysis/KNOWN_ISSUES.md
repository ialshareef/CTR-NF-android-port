# Known issues — CTR port (after 0.9.0-beta)

Updated 2026-12-21. Evidence labels: **[device]** verified on the REDMAGIC 9 Pro, **[auto]** automated tests,
**[source]** source inspection only, **[untested]**, **[failed]**, **[inconclusive]**.
Arabic version: `KNOWN_ISSUES_AR.md`.

| # | Issue | Severity | Status / evidence | Next step |
|---|---|---|---|---|
| 1 | Eleven of the 13 languages are partial: 178 of 575 texts (short labels, AI-drafted, not reviewed by native speakers); longer texts fall back to English. "Exit Game" in the pause menu is English in every language. | Low | [auto] coverage report `tools/i18n/REPORT.md`; [device] the picker marks them "· partial" | Native-speaker review before adding more. Not completed by machine translation on purpose (quality could not be checked). |
| 2 | European edition: supported and tested like the USA one since 2026-12-30, except 60 FPS (GPU error in 3 of 17 sessions). The rest of this row is history. | Low | [device] 2026-12-21: 0.9.0-beta from its own folder, 1080p race at 30.00 FPS, no crash in the race intro (the one earlier cold-cache crash was before the GPU fix); [device] EU 720p test build: 29.99 FPS at 22 % lower GPU clock (`EU_720P_INVESTIGATION.md`) | Ship EU 720p in the next release; one longer EU session. |
| 3 | Long-session stability with the 0.9.0-beta build: only short sessions on this build (3.5 min race). 60-minute runs passed with 0.8.3 at 720p and 900p. | Medium | [device] 0.8.3: 60 min OK; [device] 0.9.0: 11-min session incl. 3.5-min race OK | One 30-minute race session with cooling, on the next release candidate. |
| 4 | Natural long GPU submission stall (736 ms `vkQueueSubmit`, seen once, 2026-12-20). The diagnostic fix stops the crash it caused; the stall itself is not fixed. It coincided with the draw rate jumping from about 19k/s to 47k–65.5k/s (65,534 may be a capped counter). | Medium | [device] crash fixed (dump completed); [device] 2026-12-21: not reproduced in three races (US 720p, EU 1080p, EU 720p; longest GPU wait 66 ms) | Reproduce on the same track with `BB_SLOW_ITEMS=1`; check whether the draw counter saturates; do not force GPU conditions. |
| 5 | `update3.pak` and `update_hub3.pak` reported "not found" at boot. | None | [device] logged once each, the game runs normally (menus, race, saves): optional files the game probes for | None (do not treat as fatal). |
| 6 | Button Toggle "Hold to switch" with a second finger pressing the button at the same time is not verified: adb can only inject one finger. | Low | [device] hold state shown while held, reset on release and focus loss; [auto] 47 checks | A human two-finger test. |
| 7 | A tap shorter than one game frame (adb `input tap`, ~0 ms) is not seen by the game; 100–150 ms presses work. Human taps are normally longer. | Low | [device] observed with adb | Optional: latch a press until the game has read it once. |
| 8 | With the performance monitor on (Tools, `perf=1`), its overlay covers the "Hide controls" handle at the top centre. | Low | [device] a tap opened the overlay's detail view instead | Move the overlay or the handle when the monitor is on. |
| 9 | Arabic layout: the game title (Latin text) stays left-aligned; the test save path was garbled. | Cosmetic | [device] seen; path fixed in the working tree ([auto] build) | Title alignment optional. |
| 10 | The language list opens scrolled to the current language, so Arabic (first) is above the visible top when English is chosen. | Cosmetic | [device] | None needed (standard Android list behaviour). |
| 11 | Ultra (2160p) crashes at start on this phone. | — | [device] earlier; refused by the app | Unchanged. |
| 12 | Only one phone has been tested. | — | — | Community reports (issue forms). |

## Not issues (checked)
- Saves and backups: unchanged through install, launcher tests and a race [device] (hash snapshots).
- GPU diagnostic fix present in the installed build: native libraries byte-identical to the device-tested dump-fix
  build [auto]; no device loss, Vulkan errors, timeouts or allocation failures in the 2026-12-21 session [device].
