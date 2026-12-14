# Frame path test (gate G3 of analysis/HYBRID_FEX_TECHNICAL_AUDIT.md)

Can a separate process render with Vulkan and have an ordinary app show the result? `square.c` stands in for the
game: it renders into AHardwareBuffers and sends them, with fences, over BBA's frame protocol. The app side is BBA's
own code, compiled unmodified from its clone. `libbbgpu` and the game are not involved.

    bash build.sh                                   # after tests/bridge/build.sh and tests/bridge/app/build-apk.sh
    ADB=/path/to/adb bash run.sh APK OUTPUT_DIRECTORY

It installs `dev.ctrnf.presenttest` (no permissions), shows 2000 frames as fast as possible, then 600 with VSync, and
checks the last frame's pixels in the buffer. The screenshot shows what reached the screen.

REDMAGIC 9 Pro (Adreno 750, stock driver, Android 16), 2026-12-12: pass
([output](result-redmagic-9-pro/result.txt), [screenshot](result-redmagic-9-pro/screenshot.png)).
The frame rates are of an almost empty picture on a panel that changes between 60, 90 and 120 Hz: they say nothing
about the game's speed. Longest gap between two frames: about 42 ms, cause not examined.
