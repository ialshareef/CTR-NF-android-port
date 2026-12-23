# GPU driver installation

**English** · [العربية](../ar/DRIVER_INSTALLATION.md)

- The app carries **Turnip** (Mesa's open Vulkan driver for Adreno GPUs). It is the default and needs nothing from you.
- Importing another driver is optional, for trying a newer Turnip build.
- The phone's stock Qualcomm driver is not offered: it loses the GPU device in this game.

## Requirements

- A phone with a **Qualcomm Adreno** GPU (Turnip drives Adreno only). On other GPUs the import buttons are disabled.
- A Turnip build as:
  - a `.so` (64-bit ARM, exporting a Vulkan ICD entry point), or
  - an adrenotools-style `.zip` (with `meta.json`, or exactly one `.so`).
- No root. No system file is replaced: the driver is loaded by the game straight from the app's private folder.

## Import

**Graphics → Advanced: GPU driver**:

1. **Add a driver from a file (.zip or .so)…** opens Android's file picker. Pick the file, or:
2. copy files into the drivers folder shown on the page (`Android/data/dev.ctrnf.testapp/files/drivers/`) and tap
   **Import everything in the drivers folder**.

Each file is checked before it is accepted:
- is it an ARM64 shared library;
- does it export a Vulkan driver entry;
- does it name itself (name and version from `meta.json` or the library).

A file that fails is **not added**, with the reason, and nothing changes.

## Choose, test, go back

- Pick the driver in the list. It is used from the next **PLAY**.
- The status shows *Not tried yet*, *On (GPU name)* once frames arrive, or *Failed: reason*.
- **Automatic fallback**: if no picture appears within 60 seconds, or the game ends before its first picture, the driver
  is marked *Failed* and the next start uses the bundled Turnip by itself.
- A driver is never switched on automatically.
- **Going back**: pick **Bundled Turnip** in the list, or **Settings → Restore Defaults**.
- **Delete the chosen driver** removes an imported one.
- Updating the app keeps imported drivers and the choice.
