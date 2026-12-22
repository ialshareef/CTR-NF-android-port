# European edition (CUSA14876) against the USA edition (CUSA13795): parity, 2026-12-22

Phone: REDMAGIC 9 Pro (Adreno 750), Balance mode, no root, 52 °C skin stop (never reached: highest 50.4 °C, at 1440p). Test saves
only (`trials/eu-t1`, `trials/t1`, a copy for the unlock test). Nothing committed or released for this work.

**Two stages.** The races, the 60 FPS and the unlock tests ran on the 0.9.5 code with start words. Then, with the user's
approval, a test build `0.9.5-eu-test` was installed as an update: the published 0.9.5-beta with only the launcher code and
the version name changed (libraries, assets and icon resources byte-identical). All 140 fingerprinted app files were the same
right after the update. The screens below were checked on that build, through its own buttons.

Levels: **Code** = written and read against the EU executable. **Auto** = an automated test covers it. **Device** = seen
in the game or app on the phone.

## Matrix

| Feature | USA | Europe | EU code | EU auto | EU device |
|---|---|---|---|---|---|
| Edition detection, version and fingerprint | supported | supported | yes | yes | yes |
| 1080p, 30 FPS | supported | works | yes | – | yes (2026-12-21) |
| 720p Performance, 30 FPS | supported | works | yes | yes | yes: 29.90 and 29.99 FPS |
| 900p Saver | supported | works, dips when warm | yes | yes | yes: 28.89 FPS, 16 % of seconds under 29 |
| 480p | supported | works | yes | yes | yes (60 FPS and driving tests) |
| 1440p | offered, never measured | runs, **too slow**: 19 FPS | yes | yes | yes: 19.07 FPS, 50.4 °C, no GPU loss |
| 2160p | refused (crash) | refused | yes | yes | – |
| Motion blur on / off | supported | works | yes | yes | yes, both, by the app's switch and PLAY |
| Unlock Everything: the patch | supported | works | yes | yes | yes |
| Mods page: switch on / off | works in the real app | works in the real app (new build) | yes | logic only | yes |
| Wrong-edition mod refused | yes | yes | yes | yes | yes: greyed out with the reason, a tap does nothing |
| 60 FPS | experimental, opt-in; see the warning below | **not approved, refused** | refusal | yes | tested, failed |
| Saves, boot files, mods, settings kept apart | yes | yes | yes | yes | yes (fingerprints) |
| Shader cache kept apart | yes | yes | yes | – | indirect: 400–416 pipelines loaded on EU, 543 on USA |

## Evidence

**Races (Crash Cove, 130 s measured, kart left at the start):**

| Race | Mean FPS | Lowest second | Skin | GPU loss |
|---|---|---|---|---|
| EU 720p, blur off | 29.90 | 26.0 | 41.9 → 42.7 °C | no |
| EU 900p, blur on | 28.89 | 21.6 | 41.8 → 44.5 °C | no |
| EU 1440p, blur on | 19.07 | 17.0 | 45.7 → 50.1 °C (50.4 at the end) | no |
| EU 480p, 60 FPS a / b / c | 59.25 / 58.42 / 58.79 | 44.9 / 30.2 / 24.0 | up to 48.7 °C | **b: yes** |
| USA 720p regression | 29.98 | 28.5 | 42.6 → 43.5 °C | no |

**Motion blur.** Same EU scene at 720p, twice. Log: `requested On, drawing On` and `requested Off, drawing Off` (shader
`d027e2eb`). Pictures of the moving pre-race camera: smeared with it on, sharp with it off, no other difference seen. The
new launcher code writes `patch_no_motion_blur=1` for EU when blur is off and nothing when it is on. 0.9.5-beta
still leaves the setting out on EU. On the new build, Custom 720p with the app's own switch, then PLAY: switch on gave
`drawing On`, switch off gave `drawing Off`.

**Unlock Everything.** 24 writes, each signature found in the EU executable. Without it, the same save shows 53 drivers,
locked ones from the 11th on. With it: 56 drivers, no lock seen, unlock notice once; Iron Checkpoint Crate selected and
driven for a few seconds. After a restart the state and list were kept and the notice did not return. 96 files (USA and
EU test saves, the USA mod save, boot files, mods, graphics) had the same SHA-256 before and after. The combined patch
the new launcher makes is byte-identical to the one tested (`d35069cb…`). Not checked: kart part lists, hidden tracks.

**New EU screens (build `0.9.5-eu-test`).** Game setup's "Play this edition" changed USA → Europe → USA. EU Mods page: names
its folder; the USA 60 FPS mod is greyed out with the reason and a tap changes nothing; Cancel writes nothing; Turn on writes
only `mods-CUSA14876.properties`, survives an app restart, and off clears it; the USA file never changed. Turning the USA mod on
wrote only the USA file. Settings: 60 FPS and 2160p are greyed out with reasons. PLAY on EU: `Sku:EU`, 27 writes, reached the
title at 30 FPS. PLAY on USA: `Sku:NA`, 3 writes. PLAY was always started with a test save, so the mod's own save folder was
planned (seen in the log) but not played in. Restore Defaults was not pressed, as it would also reset the user's controls.

**Mods page, 0.9.5 code, USA edition.** Cancel leaves the file empty; Turn on writes `unlock-everything=1` and shows On;
it stays on after an app restart; off clears it. PLAY was not pressed (it would use the player's own mod save).

**USA regression.** The race above, plus old (HEAD) and new launcher code run on the phone with nine graphics/mod
choices: same output, same patch files.

**Automated:** `tests/launcher/run.sh`, 8 suites, 0 failures.

## 60 FPS: why it is refused on the European edition

**Stability.** The GPU was lost in **2 of 8** EU sessions at 480p / 60 FPS / vblank 60 Hz (once at the end of a race, once
before the start lights). One other session froze for 1.35 s. This is the setting the published USA option uses. USA had
10 clean races, so the losses there may simply not have shown yet.

**Driving, 30 against 60 FPS.** Same track, kart and held inputs, read from screenshots about 0.18 s apart, race clock on
each. The computer racers differ between runs.

| Accelerate + full left | 30 (c) | 30 (d) | 60 (c) | 60 (d) |
|---|---|---|---|---|
| Hits the first wall | 1.19 s | 1.13 s | 1.21 s | 1.12 s |
| CTR sign in full view again | 6.13 s | 6.20 s | 6.47 s | about 7.0 s |
| Hits the first wall again, after a full circle | 7.96 s | 7.93–8.10 s | later than 7.96 s | 8.78 s |

| Accelerate only (one run each) | 30 | 60 |
|---|---|---|
| Item crate explosion | 4.39 s | 4.35 s |
| Hits the far wall | 7.51 s | 7.63 s |

- The free turn (first second) and the straight line agree within the sampling step.
- After the kart scrapes a wall the 60 FPS runs fall behind, by 0.3 to 0.8 s over one circle; the two 30 FPS runs stay
  within 0.1 to 0.2 s of each other. In run 60 (d) the kart also bounced off a log that it slid along at 30 FPS.
- **Race clock:** right. It advanced 41.72 s and 41.69 s in 41.71 s and 41.70 s of real time (a, b); in c it fell 1.25 s
  behind, which is the 1.35 s freeze.
- **Pacing:** 95 % of frames under 19 ms in the races, but dips to 42–54 FPS around the start.
- Not tested: drifting, jumps, items, a human driver.

This agrees with the code: OCTR's corrections for more than 30 FPS (`runtime_race_options.c`) are **not in the Android build,
for either edition**. **So the published USA option also runs without them.**

**Needed before approval:** those corrections in the Android build and shown working; the comparison repeated with
drifts and jumps; the cause of the GPU loss found, or many more clean sessions; a longer heat run.

## Left on the phone
- `graphics-CUSA14876/` (used by 0.9.5 for EU 720p) and `mods-CUSA14876/` (ignored by 0.9.5): added, nothing replaced.
- `trials/eu-unlock/`: two save backups and a trophies folder that the app made during the unlock test. adb cannot read
  them, so their contents are not confirmed; left untouched. The readable part, a copy of the EU test save, was removed.

## Next
1. A longer session driven by a person on EU, at 720p.
2. A speed warning on the 1440p choice, for both editions (USA 1440p not measured).
3. 60 FPS: the list above, for both editions.
