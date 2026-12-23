# GPU driver installation

**English** · [العربية](../ar/DRIVER_INSTALLATION.md)

- The app carries **Turnip** (Mesa's open Vulkan driver for Adreno GPUs). It is the default and needs nothing from you.
- Importing another driver is optional, for trying a newer Turnip build.
- The phone's own Qualcomm driver cannot be chosen: on the test phone the game stopped with it (GPU resets, then *device lost*).

## Requirements

- A phone with a **Qualcomm Adreno** GPU (Turnip drives Adreno only). On other GPUs the import buttons are disabled.
- A Turnip build as:
  - a `.so` (64-bit ARM, exporting a Vulkan ICD entry point), or
  - an adrenotools-style `.zip` (with `meta.json`, or exactly one `.so`).
- No root. No system file is replaced: the driver is loaded by the game straight from the app's private folder.

## Import

**Graphics → Advanced: GPU driver**:

1. **Add a driver from a file (.zip or .so)…** opens Android's file picker. Pick the file, or:
2. copy files into the drivers folder (`Android/data/dev.ctrnf.testapp/files/drivers/`) and tap
   **Import everything in the drivers folder**.

Each file is checked before it is accepted:
- is it an ARM64 shared library;
- does it export a Vulkan driver entry;
- does it name itself (name and version from `meta.json` or the library).

A file that fails is **not added**, with the reason, and nothing changes.

## Choose, test, go back

- Pick the driver in the list. It is used from the next **PLAY**.
- The status shows *Not tried yet*, *works (GPU name)* once frames arrive, or *Failed: reason*. A Turnip older than the bundled one is marked so.
- **Automatic fallback**: if no picture appears within 60 seconds, or the game ends before its first picture, the driver
  is marked *Failed* and the next start uses the bundled Turnip by itself.
- A driver is never switched on automatically.
- **Going back**: pick **Bundled Turnip** in the list, or **Settings → Restore Defaults**.
- **Delete the driver: …** removes an imported one, after asking. The file you added it from stays.
- Updating the app keeps imported drivers and the choice.
