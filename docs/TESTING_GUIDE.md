# Testing Guide

Status values: **PASS** (actually run and passed) · **FAIL** · **BLOCKED** · **NOT TESTED**. A successful compile is never a PASS for runtime behaviour.

## Planned test layers (`/tests`)
1. Host unit tests: thunk marshalling per signature class, file-system mapping, SHA-256 verification.
2. On-device instrumented tests (adb): VA-range probe, Vulkan feature probe, translator smoke (x86-64 test binaries: TLS, AVX, signals, atomics).
3. Boot-sequence tests (Phase F, steps 1–8), with logs captured to `user/last_run.log` and logcat.
4. Scripted gameplay using OCTR's pad record/replay (`BB_PAD_RECORD` / `BB_PAD_REPLAY`).
5. Benchmarks into `/benchmarks`.

Tests run so far: none (Phase A is analysis only).
