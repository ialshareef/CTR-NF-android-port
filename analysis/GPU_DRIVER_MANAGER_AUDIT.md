# GPU Driver Manager: architecture and compatibility audit (2026-12-23)

Written before the feature. Everything marked *seen* was read from this project's source, from its earlier phone tests, or from
the driver files themselves (downloaded, opened as data, never run).

## 1. How the driver is loaded today

| Question | Finding |
|---|---|
| Who loads Vulkan | One place: `gpu/shim/vk_driver_loader.cpp` in `libbbgpu.so`. Nothing links against `libvulkan`; the renderer, VMA, FFX and ImGui all use the entry point it returns |
| How it chooses | `BB_VULKAN_DRIVER` = absolute path: `dlopen` of that driver, no Android loader between. Empty or unset: the phone's `libvulkan.so` and its own driver |
| Accepted drivers | A Vulkan ICD (`vk_icdGetInstanceProcAddr`, `vkGetInstanceProcAddr`) or an Android HAL module (`HMI`), which is what adrenotools packages carry |
| Bundled driver | Turnip, Mesa 26.3.2, unmodified, `libvulkan_freedreno.so` in the APK. `Game.java` passes its path at every start |
| External drivers | **Already work.** `Drivers.java` copies one into the app's private folder and passes its path. Seen on the phone in an earlier version: an imported Turnip drew the game, and a broken one was marked failed and left |

So the selected driver really reaches the renderer. What is missing is around it: knowing the GPU, knowing what fits, finding and
checking packages, the phone's own driver as a choice, and a way to compare.

### Is libadrenotools needed?
No. It exists to put a driver **behind Android's own `libvulkan.so`** in a process that uses that loader (linker namespace, hooks on
`hw_get_module`, GSL and file redirection). This renderer opens the driver itself, in a separate program (`liboctr.so`) whose linker
can see `/system/lib64`. Adding it would mean changing the native loader, which works, for one gain: Qualcomm's own packages.

Those are left out on purpose:
- they need vendor libraries of the phone they were taken from (*seen* in `Qualcomm_840_adpkg.zip`: `vendor.qti.hardware.display.mapper@2.0.so`
  and others, plus renamed `notgsl.so`, `notllvm-qgl.so`);
- they are Qualcomm's proprietary files, extracted from other devices' firmware;
- Qualcomm's own driver is the one the game stops with on the test phone (section 3).

## 2. What tells whether a driver fits a GPU

**The driver file itself.** Turnip holds the table of every GPU it knows (`freedreno_devices.py` in Mesa) and refuses any other: names such as
`FD750` or `Adreno (TM) 830` are readable in the library. Read from real packages:

| Package | Mesa in the file | Lists 750 | 8xx listed | Needs |
|---|---|---|---|---|
| Bundled | 26.3.2 | yes | 810 829 830 840 | public libraries |
| K11MCH1 v26.0.0 R8 | 26.0.0-devel | yes | 830 840 | public libraries |
| K11MCH1 Qualcomm 840 | none | not stated | not stated | **vendor libraries** |
| MrPurple T31v2 | no Mesa string (package: 27.0.0-T31v2) | yes | 810 812 825 829 830 840 850 | public libraries |
| StevenMXZ v27.0.0-R4 | 27.0.0-devel | yes | 810 812 825 829 830 831 840 | public libraries |
| StevenMXZ Gen8 V41 | 27.0.0-devel | yes | the same and 845 850 | public libraries |
| whitebelyash stable V2 | 26.2.3 | yes | 810 812 825 829 830 840 | public libraries |
| v3kt0r-87 26.3.1 | 26.3.1 | yes | 810 829 830 840 | public libraries; Android 14 |

`meta.json` gives only a name, a minimum Android API and the library's name; `driverVersion` is free text ("Vulkan 1.3/4"). It never says which
GPUs fit, so it cannot carry a recommendation alone. The table in the file can say *no* with certainty, and *yes* only as "the driver knows this
GPU". Whether the **game** runs is known only by running it.

**What the renderer demands** (*seen*, `vk_instance.cpp`): Vulkan 1.3; the extensions `VK_ANDROID_external_memory_android_hardware_buffer`,
`VK_EXT_queue_family_foreign`, `VK_KHR_external_semaphore_fd`, `VK_KHR_push_descriptor`, `VK_EXT_vertex_attribute_divisor`, `VK_EXT_robustness2`;
the features `robustBufferAccess2`, `robustImageAccess2`, `nullDescriptor`. A driver can be asked for these without starting the game.

## 3. GPU families

| GPU | Bundled Turnip | Phone's own driver | Position |
|---|---|---|---|
| **Adreno 750** (Snapdragon 8 Gen 3) | **Verified:** many races in both editions | **Known to fail:** device lost after the level loads in 8 of 8 runs (`TURNIP_DRIVER_TEST.md`) | Bundled is recommended. Others that list 750 can be tried; none is measured here |
| Other Adreno 6xx, 7xx and 8xx in the table | Listed, never tried | Never tried | "Compatible, not tested" |
| Adreno not in the table (for example 825, 831, 845, 850) | Refuses the GPU | Never tried | A newer Turnip that lists it, as experimental, else the phone's own driver |
| Arm Mali, Immortalis, PowerVR, Xclipse | Cannot drive them | The only one possible; never tried | No Turnip is offered. There is no replaceable user-space driver for these GPUs |

## 4. Sources (checked on 2026-12-23 through GitHub's releases API)

| Repository | Content | SHA-256 from GitHub | Used |
|---|---|---|---|
| `K11MCH1/AdrenoToolsDrivers` | Turnip and Qualcomm | yes | Turnip only |
| `MrPurple666/purple-turnip` | Turnip | yes | yes |
| `StevenMXZ/Adreno-Tools-Drivers` | Turnip and Qualcomm | yes | Turnip only |
| `whitebelyash/AdrenoToolsDrivers` | Turnip, Adreno 8xx first | yes | yes |
| `v3kt0r-87/Mesa-Turnip-Builder` | Turnip | yes | "EMULATOR" packages only; the others are Magisk modules for a rooted phone |
| `Weab-chan/freedreno_turnip-CI` | Turnip | only since mid-2025 | no: nothing new since October 2025 |
| `The412Banner/Banners-Turnip` | a build at every Mesa commit | yes | no: several a day, none tested by its maker |

None of them is official: Mesa publishes source only. All are private builds, several with changes of their own. GitHub's `digest` proves
the file is the one uploaded there, not that its maker is trustworthy; the app must say so.

## 5. Design

1. **Detection** by a small separate program (`libgpuprobe.so`): it opens a driver, asks it about the GPU and ends. No picture, no device, no
   work sent to the GPU. If a driver crashes, only this program ends. `libbbgpu.so`, `libbbcpu.so` and `liboctr.so` are **not changed**.
2. **Matching** in plain Java from: the driver's own GPU list, Android API, needed libraries, and a list of what was really tested here.
   Four labels: recommended (tested here), compatible (listed, a Mesa release, not tested), experimental, unsupported. Newer is never a reason.
3. **Before the download** the list comes from a catalogue in the app, made by `tools/drivers/scan.py` from the real files and keyed by their
   SHA-256. A package not in it is shown as not examined, and is examined after the download, before it is installed.
4. **Install:** HTTPS from the registered repository only; size and SHA-256; archive checks (paths, counts, sizes); ELF and libraries; GPU list;
   the probe; then one rename. Until that rename nothing is visible to the app.
5. **Fallback:** an added driver that fails goes to the bundled one. The phone's own driver can be chosen and is always there; it becomes
   the fallback only where the bundled one cannot drive the GPU.
6. **One choice for both editions.** The same engine draws both, and no driver difference between them was found.

### Found on the way: changing the driver would erase the shader cache
`PipelineCache::WarmUp` compares `profile.bin` (what the driver can do) and **clears the whole cache** when it differs. Trying a driver once
would cost the player the cache built over many races. So the cache is kept per driver: its folder is set aside and put back by renames.

## 6. Deviation from the request
The request names the *system driver* as the permanent fallback. On the only tested phone that driver stops the game, so falling back to it
would turn a working app into a broken one. It is kept, and can be chosen with a warning, but the automatic fallback is the bundled driver wherever
that driver knows the GPU.

## 7. Risks

- A downloaded driver is native code inside the app: it can read the app's own files, saves included. Checks reduce accidents, not malice.
- "Lists this GPU" is not "runs this game". Only one phone has been tested.
- A driver can hang the GPU after the first picture; the phone may then restart the app or itself.
- GitHub allows 60 anonymous requests an hour per address; lists are kept on the phone and shown with their date.

## 8. Results (2026-12-23)

- **Computer tests:** 27 launcher suites, 0 failed. New: `DriverMatchTest`, `DriverStoreTest`, `DriverChoiceTest`, `DriverSourcesTest`, `DriverCacheTest`,
  `DriverRunsTest`; and `tests/probe/run.sh` (the probe against stand-in drivers: ICD, HAL, no GPU, Vulkan 1.1, lacking features, crashing).
- **Real packages:** all 56 catalogued ones pass the app's own archive and ELF checks and give the same facts as `tools/drivers/scan.py`.
- **Real GitHub:** the app's own code listed all five repositories, and downloaded, checked and unpacked one package from each (on a computer, not executed).
- **Found by the tests and corrected:** a file that unpacks without end was limited only by the total, not by its own limit, when it was not a library
  or `meta.json`; a start that failed before the game's process existed would have counted against the driver.
- **Not done:** nothing of this has run on a phone: neither the probe, nor the page, nor a downloaded driver, nor a comparison of two drivers.
