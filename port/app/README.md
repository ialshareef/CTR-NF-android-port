# Test app (stage 5 of analysis/ANDROID_CORE_PORTING_PLAN.md)

`dev.ctrnf.testapp` ("CTR port" on the launcher, no permissions) runs the OCTR loader as a child process from `nativeLibraryDir` and is
its screen, speaker and pad: the picture through BBA's `BbPresent`, the sound pipe (`BB_AUDIO_FIFO`) on an
`AudioTrack`, and a PS4 pad drawn on the screen whose state goes to the loader in its pad file (`BB_PAD_FILE`).
The program is stopped (SIGSTOP) whenever the app is not in front with the focus, and when it ends the app shows its
last lines, with "copy log", "restart" and "close". It runs our test program (`guest_gfx.c`, mode `play`), not a game.

    bash port/prepare-picture.sh WORK_DIR      # builds $BRIDGE_BUILD/testapp/ctr-test.apk too
    adb install -r ctr-test.apk

For tests through adb (`am start -n dev.ctrnf.testapp/.MainActivity --es command ...`): `measure` (button to program
and back, 200 times), `kill`, `"'press options triangle'"` (two fingers on those buttons; OPTIONS with TRIANGLE makes
the program crash, with CIRCLE it ends). With `BB_PERF=1` in the mode, by broadcast (no pause):
`adb shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command "'pad cross lx=0'"` holds a pad state in the pad
file's words (buttons, `lx= ly= rx= ry= l2= r2=` 0..255, 128 centred) until the next `pad`; `pad ms=N ...` lets go
after N ms, `pad` alone lets go (see `tests/perf/drive.sh`, `analysis/CTR_RACE_CONTROL_TEST.md`). The log is `/sdcard/Android/data/dev.ctrnf.testapp/files/game.log`.
Results: [port/README.md](../README.md).

Interface languages: `L.t(arabic, english)` in the code; the other eleven come from `i18n/strings.txt` (packed as
`assets/i18n/strings.txt`, checked by `tests/launcher/I18nTest.java`, coverage in `tools/i18n/REPORT.md` from
`tools/i18n/report.py`). The launcher icon is `res/` (vector drawables made by `tools/icon/make_icon.py`), compiled
with `aapt2 compile --dir res` and linked with `-R`, as `build.sh` does. Launcher, edition-folder, Sticky Hold
and player name tests: `tests/launcher/run.sh`; their other half in the loader: `tests/race-state/`, `tests/player-name/`.
