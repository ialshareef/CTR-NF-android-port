# Picture test (stage 4 of analysis/ANDROID_CORE_PORTING_PLAN.md)

An x86-64 program of our own runs in the OCTR loader on the phone and an ordinary app shows what it draws: the whole
path from PS4 code to the screen, without any file of the game. The program is `tests/core/guest_gfx.c` in
`port/patches`: `square` draws with the processor, `triangle` with PS4 command buffers and two PS4 shaders.

    bash port/prepare-picture.sh WORK_DIR          # WSL, after prepare-core.sh and prepare-gpu.sh; builds the APK
    adb install -r picture-test.apk
    ADB=/path/to/adb bash tests/picture/run.sh triangle 620 OUTPUT_DIRECTORY 60
    python3 tests/picture/check-picture.py triangle OUTPUT_DIRECTORY --png

`run.sh` takes screenshots while it draws; `check-picture.py` compares their colours and places with what the program
must have drawn, and fails for swapped channels, a mirrored picture and a picture that stands still.
The app is `dev.ctrnf.picturetest` (no permissions); remove it with `adb uninstall dev.ctrnf.picturetest`.
Results: [port/README.md](../../port/README.md).
