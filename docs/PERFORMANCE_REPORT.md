# Performance Report

**No Android measurements exist yet.** Nothing here is a measured Android result.

## Upstream reference figures (reported by OCTR README, not measured by this project)
| Platform | Result |
|---|---|
| Windows 11, RTX 3070, i5-9500 | 110–130 FPS uncapped (60 FPS patch) |
| Steam Deck, RADV | 37–45 FPS (60 FPS patch); limited by GPU command thread at ~1400 draws/frame |

## Targets
- 30 FPS stable (minimum), 60 FPS on Snapdragon 8 Gen 3 class (goal)
- Game-logic FPS, render FPS and display refresh are reported separately
- Profiler fields: CPU, GPU (when available), RAM, FPS, frame time, shader compile time, load time, thermal state, crashes

Results go to `/benchmarks` with device, build hash, settings and date.
