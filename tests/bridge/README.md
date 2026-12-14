# Bridge tests (gate G2 of analysis/HYBRID_FEX_TECHNICAL_AUDIT.md)

Tests of `libbbcpu.so` (BBA 1.2.0's FEXCore bridge, unmodified) with x86-64 code written here: no game files.

| Group | What it checks |
|---|---|
| T0 | the device: page size, address space, RWX memory, pointer tagging, CPU features |
| T1 | host calls guest: 0, 6 and 8 arguments, stack alignment, deep recursion |
| T2 | guest calls host: 14 integer + 8 double arguments, float results, nesting |
| T3 | code patched while another thread runs it, OCTR-style jumps, `guest_cpu_hook` |
| T4 | writes to protected pages (unprotect and resume), registers at the fault, unaligned atomics |
| T5 | GS per thread, `longjmp` out of the guest, x86 memory order, atomics |
| T6 | 138 AVX/SSE/BMI/F16C/MXCSR/integer tests against results recorded on a real x86 CPU |
| T7 | floating point calls through an x86 thunk, without `guest_cpu_call_fp` |

Build (WSL2 or Linux), which also runs everything on the PC's own CPU, where it must pass:

    bash build.sh

Run on an ARM64 phone, Android 11 or later, with USB debugging (nothing is installed, no root):

    ADB=/path/to/adb bash run-device.sh ANDROID_OUTPUT_DIRECTORY

It runs the suite with TSO emulation on, then off, and writes `device-result.txt`. `FAIL` breaks a requirement.
`DIFF` (NaN, infinity or denormal inputs only) and `INFO` are for the reader. With TSO off, memory order
violations are only reported.

The same suite inside an ordinary app (T8): [app/](app). It installs `dev.ctrnf.bridgetest` (no permissions):

    bash app/build-apk.sh        # after build.sh
    ADB=/path/to/adb bash app/run-apk.sh APK [RESULT_FILE]

Not covered: the GPU, the game's own code, long runs, the app in the background.
The PC run validates the tests, not FEXCore.

## Results

REDMAGIC 9 Pro (NX769J, Snapdragon 8 Gen 3 SM8650, Adreno 750, Android 16), 2026-12-12:
8 of 8 groups pass, with TSO on and off, and in 8 more runs ([output](result-redmagic-9-pro.txt)).

- With default options, order between SSE loads and stores is not x86's (23176 violations in 5 million rounds) and
  an atomic that crosses 16 bytes can lose updates between threads (56 of 200000).
  `FEX_VECTORTSOENABLED=1` and `FEX_STRICTINPROCESSSPLITLOCKS=1` each gave 0 in 3 runs. Their cost is not measured.
- Patched code without `guest_cpu_invalidate` keeps running the old translation, silently.
- With TSO off, plain moves break x86 order too (87755 violations): TSO must stay on.

T8, same phone and day, targetSdk 35, SELinux domain `untrusted_app`: 8 of 8 groups pass as a child process of
the app, with FEXCore's defaults and with the two options above ([output](result-t8-redmagic-9-pro.txt)).

- The program must be in `nativeLibraryDir` (named `lib*.so`, `extractNativeLibs="true"`). From the app's data
  directory Android refuses to start it (error 13), so the reference APK's layout, which relies on targetSdk 28,
  does not carry over.
- Only tested on Android 16; the audit's criterion also names 13 and 15.
