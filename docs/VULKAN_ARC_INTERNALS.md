# Intel Arc B580 and Vulkan: preparing for Viewpoint alpha 0.2

**English** · [Русский](VULKAN_ARC_INTERNALS.ru.md) · [Back to README](../README.md)

> [!NOTE]
> This technical research note covers preparations for Vulkan in the upcoming Viewpoint alpha 0.2. **ArcFrame 1.1.4 supports only the OpenGL renderer in Viewpoint 0.1.7.2.** All measurements came from a standalone test, without the game or alpha 0.2 code.

[VERIFIED] Tests on December 22, 2026 confirmed that compute shaders, GPU timestamps, `VkPipelineCache` save and reload, Validation, SyncVal and RenderDoc capture worked on the B580 under Windows x64. Intel's compiler chose SIMD16 for the `pressure` shader and used 9,408 bytes of scratch memory for register spills.

Across nine variants, median pipeline creation time was 65.0782 ms on first use with an empty application cache and 0.0153 ms after loading the saved cache. A repeat with an empty cache took 0.0138 ms. When investigating stutter, time the first use of each material variant separately.

`[VERIFIED]` marks measurements and file checks, `[BYTECODE-VERIFIED]` marks bytecode findings and `[HYPOTHESIS]` marks risks to check in the game. The test had no window, full scene, PBR or XeSS. The measurements include no tester reports.

## 1. Tools and test conditions

[VERIFIED] Before setup, the system `vulkaninfo.exe` was on `PATH` and `VULKAN_SDK` was unset. The SDK installer ran with `copy_only=1`. RenderDoc came from the official x64 ZIP. The setup required no administrator privileges and left the system `PATH`, system layers and driver settings unchanged.

| Component | Check | Result |
|---|---|---|
| LunarG Vulkan SDK | LunarG release catalog and installer log | `1.4.370.0` |
| Loader and utilities | `vulkaninfo --summary`, `vulkaninfoSDK --summary` | Both System32 and SDK tools detected the B580, instance version `1.4.363` |
| Vulkan Configurator | `vkconfig --version` | `3.5.3` |
| GLSL compiler | `glslangValidator --version` | `11:16.7.0` |
| SPIRV-Tools | `spirv-dis --version`, `spirv-val` | `v2026.5-1-gbae21b0e`, all nine modules passed validation |
| Khronos Validation | Manifest and DLL load | `VK_LAYER_KHRONOS_validation` `1.4.370`, implementation `1` |
| RenderDoc | `renderdoccmd --version`, presence of `qrenderdoc.exe` | `1.47` x64, CLI read the capture |

The installers and the extracted `qrenderdoc.exe` and `renderdoccmd.exe` had valid signatures. The SDK SHA-256 matched LunarG's catalog. The test used the CLI only. Environment variables applied to the current process and its children. Installing for all users or registering the RenderDoc layer system-wide requires UAC approval.

## 2. Device, driver and layers

[VERIFIED] `vulkaninfoSDK --json=0 -o b580-vulkaninfo.json` produced the device profile. Text output supplied memory and Win32 surface details. The loader trace identified the Vulkan driver (ICD) and layers in the process.

| Field | Result |
|---|---|
| GPU | `Intel(R) Arc(TM) B580 Graphics`, discrete, 20 Xe cores per IGCL |
| `vendorID`, `deviceID` | `0x8086`, `0xe20b` |
| `apiVersion`, `conformanceVersion` | `1.4.364` (`4211052`), `1.4.2.0` |
| `driverVersion`, Windows | `101.9261` (`1664045`), `32.0.101.9261` |
| `driverID` | `DRIVER_ID_INTEL_PROPRIETARY_WINDOWS` |
| `pipelineCacheUUID` | Matched the cache headers on reload |

### Loaded modules and SHA-256

The module list comes from the process after the first compute pipelines were created. `VulkanDriverName` in the display adapter's HKLM key pointed to Intel's manifest, which named `igvk64.dll` in the same directory. The x86 entry was `VulkanDriverNameWow`.

| File | File version | Loaded | SHA-256 |
|---|---|---|---|
| `igvk64.json` | Format `1.0.0`, API `1.4.364` | ICD manifest | `4097eeed51ad754e552b72db395397d6e9f9fdc60f6bbe8ad987d74c27fddf3c` |
| `igvk64.dll` | `32.0.101.9261` | Yes | `60af83cb8a3af9b2e07e444758b16191bb7b3061cb86dc5dfde96b2d3aa87eac` |
| `igc64.dll` | `32.0.101.9261` | Yes | `07271c6a3d1ee4ef509c07425590c9885015927761b62e3f4d5707068622c31a` |
| `igc-default64.dll` | `32.0.101.9261` | Yes | `7550a60b64c6612183e0c23fb0fea3edf0b62bc3e52aebc0f78cbaf6e05ebcc5` |
| `igc-fallback64.dll` | `32.0.101.9261` | No | `f0a75c0bbf6c06007f8ec2e730f919a6b22c0a2958818cac0752316136fae702` |
| `igdgmm64.dll` | `32.0.101.9261` | Yes | `cbdaf5a74d18f226562d44240463b8a559b689a1aec5f7b89d265dc666725c04` |
| `vulkan-1.dll` | `1.4.363.0` | Yes | `5ba8334df93e2c00558da4a2e69db77df4ef0cd46c819e052faecf1898f6df96` |

The presence of `igc64.dll` alone cannot identify the compiler the driver selected. The process also loaded `igc-default64.dll`. The module list contained no `igc-fallback64.dll`.

### Registry and implicit layers

Both registry views of `SOFTWARE\Khronos\Vulkan` lacked `Drivers`, `ImplicitLayers` and `ExplicitLayers` under HKCU. Only `ImplicitLayers` was present under HKLM. The loader printed `Registry lookup failed to get layer manifest files` even when it selected the ICD successfully. Check `vkCreateInstance layer callstack` and `Inserted device layer` in the target process's loader log.

| x64 manifest | Registry / condition | In a normal `vulkaninfoSDK` run | Check if a problem occurs |
|---|---|---|---|
| `<STEAM_DIR>\SteamOverlayVulkanLayer64.json` | `0`, `ENABLE_VK_LAYER_VALVE_steam_overlay_1=1` | `VK_LAYER_VALVE_steam_overlay` available, inactive | Check Present or capture with the overlay off |
| `<STEAM_DIR>\SteamFossilizeVulkanLayer64.json` | `0`, `ENABLE_VK_LAYER_VALVE_steam_fossilize_1=1` | `VK_LAYER_VALVE_steam_fossilize` available, inactive | Compare pipeline creation times with the same layers active |
| `obs-vulkan64.json` | `1`, disabled | `VK_LAYER_OBS_HOOK` inactive | Keep OBS capture off during diagnostic captures |
| `renderdoc.json` | No system entry | `VK_LAYER_RENDERDOC_Capture` active only in a separate test | Check the loader log and disable other capture hooks |

No implicit layer was active in the normal run. The registry keys contained no RTSS, Discord, PresentMon or Intel Arc manifests. Steam can change the launch environment. This check cannot rule out hooks outside the Vulkan loader. No conflict between LWJGL and a specific layer was confirmed.

## 3. B580 capabilities

### Memory and ReBAR

| Heap | Size, bytes | Budget at query time, bytes | Process usage, bytes | Flag |
|---|---:|---:|---:|---|
| 0 | 12,706,643,968 | 11,901,272,064 | 4,096 | `DEVICE_LOCAL` |
| 1 | 17,073,977,344 | 16,268,670,976 | 0 | None |

| Type | Heap | Memory flags |
|---|---:|---|
| 0 | 0 | `DEVICE_LOCAL` |
| 1 | 0 | `DEVICE_LOCAL` |
| 2 | 1 | `HOST_VISIBLE`, `HOST_COHERENT` |
| 3 | 1 | `HOST_VISIBLE`, `HOST_COHERENT`, `HOST_CACHED` |
| 4 | 0 | `DEVICE_LOCAL`, `HOST_VISIBLE`, `HOST_COHERENT` |

[VERIFIED] **ReBAR was enabled.** Intel Control Library returned `resizable_bar_supported=1` and `resizable_bar_enabled=1`. Level Zero confirmed both flags but reported a BAR size of zero. Type 4 exposes the 11.83 GiB device-local Vulkan heap to the CPU. There was no separate 256 MiB heap. The test mapped 524,288 bytes of type 4 memory and verified writes and reads. It did not measure the physical PCI aperture or transfer speed across all VRAM.

`maxMemoryAllocationCount = 4,362,339`, `maxMemoryAllocationSize = 4,294,901,760` bytes. The single-allocation limit applies even on a larger heap. The budget changes over time. Check `memoryTypeBits` for each resource, even when two types share the same flags.

### Queues, timestamps and compute

| Family | Queues | Flags | `timestampValidBits` | Win32 Present |
|---|---:|---|---:|---|
| 0 | 1 | `GRAPHICS`, `COMPUTE`, `TRANSFER`, `SPARSE_BINDING` | 64 | Yes |
| 1 | 4 | `COMPUTE`, `SPARSE_BINDING` | 64 | Yes |
| 2 | 2 | `TRANSFER`, `SPARSE_BINDING` | 64 | Yes |
| 3 | 2 | `VIDEO_DECODE_KHR` | 64 | No |

The API reported `timestampPeriod = 52.0833320618` ns. The test used queue 0 in family 0. Queue counts alone do not tell us how much work runs in parallel.

| Property | Value |
|---|---|
| `subgroupSize`, minimum and maximum | 32; range 16–32, `subgroupSizeControl=true` |
| `requiredSubgroupSizeStages` | `COMPUTE`, `TASK_EXT`, `MESH_EXT` |
| `maxComputeSharedMemorySize` | 49,152 bytes of SLM per workgroup |
| `maxComputeWorkGroupInvocations` | 1,024 |
| `maxComputeWorkGroupSize` | 1,024 × 1,024 × 64; the total invocation limit also applies |
| `maxComputeWorkGroupCount` | 65,536 × 65,536 × 65,536 |
| `maxComputeWorkgroupSubgroups` | 64 |

### Device extensions and presentation

These are selected entries from the 167 device extensions. Parentheses give the revision. The list excludes features supplied only by SDK layers.

| Use | Available | Missing |
|---|---|---|
| Memory | `VK_EXT_memory_budget` (1), `VK_EXT_memory_priority` (1), `memoryPriority=true` | |
| Compute | `VK_EXT_subgroup_size_control` (2), `VK_KHR_buffer_device_address` (1) | |
| Rendering | `VK_KHR_dynamic_rendering` (1), `VK_KHR_synchronization2` (1) | `VK_EXT_shader_object` |
| Descriptors | `VK_EXT_descriptor_indexing` (2), `VK_KHR_push_descriptor` (2) | |
| Compilation | `VK_EXT_graphics_pipeline_library` (1), `VK_EXT_pipeline_creation_cache_control` (3), `VK_EXT_pipeline_creation_feedback` (1), `VK_KHR_pipeline_executable_properties` (1) | |
| Ray tracing | `VK_KHR_ray_query` (1), `VK_KHR_ray_tracing_pipeline` (1), `VK_KHR_acceleration_structure` (13) | |
| Geometry | `VK_EXT_mesh_shader` (1), `taskShader=true`, `meshShader=true` | |
| Upscaling | `VK_KHR_shader_float16_int8` (1), `VK_KHR_shader_integer_dot_product` (1), `VK_KHR_cooperative_matrix` (2) | `VK_INTEL_shader_integer_functions2` |
| API interop | `VK_KHR_external_memory_win32` (1), `VK_KHR_external_semaphore_win32` (1) | |
| Presentation | `VK_KHR_swapchain` (70), `VK_EXT_full_screen_exclusive` (4) | `VK_KHR_present_id`, `VK_KHR_present_wait` |

The driver reports `shaderFloat16`, `shaderInt8`, `shaderIntegerDotProduct` and `cooperativeMatrix`, with matrix support in the compute stage. Check support for a specific XeSS version when initializing the library. The global illumination (GI) test used no hardware ray queries. For the Win32 surface, `vulkaninfo` returned `PRESENT_MODE_IMMEDIATE_KHR` and `PRESENT_MODE_FIFO_KHR`, with 2 to 16 images. Query the surface again when the game creates its window.

**Bindless.** `maxBoundDescriptorSets = 32`, `maxPushDescriptors = 32`. The per-stage and per-set limits are 33,554,432 each for samplers, sampled images, storage images, uniform buffers and storage buffers. The same limits apply with `UpdateAfterBind`. The driver reports `maxUpdateAfterBindDescriptorsInAllPools = 33,554,432` and `maxPerStageUpdateAfterBindResources = 33,554,432`. The per-set limit for dynamic UBOs and dynamic SSBOs is 16 each. Regular input attachments have a limit of 7 per stage and per set.

The device supports `runtimeDescriptorArray`, `descriptorBindingPartiallyBound`, `descriptorBindingVariableDescriptorCount` and non-uniform indexing of sampled images and storage buffers. For input attachments, `shaderInputAttachmentArrayNonUniformIndexing=false`. These are API limits. Check available memory separately.

### Alchemist and Battlemage

Only the B580 was present. Model names and PCI IDs come from Intel's INF. The compute command formats come from Intel Compute Runtime: [Xe-HPG](https://github.com/intel/compute-runtime/blob/2dcb72b63593343159e7ea612f8f40759e28cc84/shared/source/generated/xe_hpg_core/hw_cmds_generated_xe_hpg_core.inl) and [Xe2-HPG](https://github.com/intel/compute-runtime/blob/2dcb72b63593343159e7ea612f8f40759e28cc84/shared/source/generated/xe2_hpg_core/hw_cmds_generated_xe2_hpg_core.inl). Register size agrees with the [IGA model](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/visa/iga/IGALibrary/Models/Models.cpp#L286) for the general register file (GRF).

| Family | Models and PCI IDs from INF | GRF size | Widths in the command definitions |
|---|---|---:|---|
| Alchemist, DG2, Xe-HPG | A580 `56A2`, A750 `56A1`, A770 `56A0` | 32 bytes | SIMD8, SIMD16, SIMD32 |
| Battlemage, BMG, Xe2-HPG | B580 `E20B` | 64 bytes | SIMT16, SIMT32 |

A vector of 16 FP32 values occupies 64 bytes. Packed tightly, it takes two GRFs on Xe-HPG and one on Xe2. The compiler chooses register allocation, SIMD width and scratch accesses per kernel. On A580, A750 and A770, query Vulkan capabilities again and measure the same three workgroup sizes. Extensions, ReBAR, latency and the spill threshold can differ on those cards.

## 4. Intel ICD and IGC findings

[VERIFIED] The inspection covered PE tables from `llvm-readobj`, ASCII and UTF-16LE strings and their file offsets. `igvk64.dll` has 138 exports, including `vk_icdGetInstanceProcAddr`, `vk_icdNegotiateLoaderICDInterfaceVersion` and `DumpRegistryKeyDefinitions`. `igc64.dll` has 8 exports. `igc-default64.dll` and `igc-fallback64.dll` have 14 each. All three IGC libraries export `OpenVulkanCompiler`. The test called no internal driver diagnostics.

| Category | Observation | What the evidence supports |
|---|---|---|
| Process variables | `igvk64.dll` contains the prefix `INTEL_VULKAN_HDC_INDICATOR_`, format `%s%p` and value `1`. The code sets the variable with `SetEnvironmentVariableA`, checks it with `GetEnvironmentVariableA` and removes it | Internal marker with a dynamic suffix |
| IGC | Diagnostics call `IGC_ForcePerThreadPrivateMemorySize` an environment variable, `IGC_PrintfBufferSize` a key and `IGC_StackOverflowDetection` a function. They also mention `IGC_DebugInfoValidation` and `IGC_EnableRelocations` | Strings in both large IGC DLLs. Effects in Vulkan untested |
| Dumps and statistics | `CommandBufferDump`, `igvkDumpDiskCacheKernelsStatsFileName.txt`, `igvkDumpPipelinesStatsFileName.txt`, `igvkMemoryRequirementsDump.dump`, `ShaderCacheStats` | File and directory names give no instructions for enabling the dumps |
| Compiler options | `-dumpVISAJsonStats`, `-dumpVISASendInfoStats`, `-dumpToCurrentDir`, `-shaderDumpRegexFilter`, deprecated `-dumpvisa` | vISA option strings. No evidence that LWJGL can pass them through the environment |
| Registry | `SOFTWARE\INTEL\IGFX\VULKAN`, `Software\Intel\Display\igfxcui\3D`, `ShaderCacheForceDisabled`, `OfflineShaderCacheFile` | The `3D` key exists under HKLM without either named value. The checked HKLM/HKCU branches lack `IGFX\Vulkan` and `IGFX\IGC` |
| Application profiles | `VK::DriverConfiguration::InitAIL`, `PresentOverD3D12ByBlit`, `VkDeviceMemoryResidencyTrimming`, `ScratchSpaceDeferredResidency`, `MaxStoreToDiskCacheOn32BitCount`, `ForceGraphicsPipelineLibraryCompilerOptimizationOption` | No evidence links these rules to Project Zomboid |

The search found no `IGVK_` literal in the ICD or `ShaderDumpEnable` in either large IGC DLL. In Intel's public source, [ReadIGCEnv](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/IGC/common/igc_regkeys.cpp#L467) builds names with `IGC_`. The [flag list](https://github.com/intel/intel-graphics-compiler/blob/c196c98ca2256a2222a3d8db9781e986229af93b/IGC/common/igc_flags.h) includes `ShaderDumpEnable`, `DumpToCurrentDir` and `DumpToCustomDir`. Strings near API calls did not reveal dynamically constructed names. Which flags shipped in this build remains unknown. The inspection confirmed no working environment switch for SPIR-V or ISA dumps. Driver settings stayed unchanged.

**Disk cache.** The system had a `<USERPROFILE>\AppData\LocalLow\Intel\ShaderCache` directory and no equivalent under `AppData\Local\Intel`. The ICD contains the string `\Intel\ShaderCache`. A 40,822-byte file appeared on the first run. It grew to 170,702 bytes during statistics collection and 171,688 bytes during validation. Repeat `warm` runs left the monitored directories unchanged. These observations come from timed filesystem snapshots. There was no ETW trace to attribute individual operations to the process. System caches stayed intact. The application kept its own cache separately.

## 5. [BYTECODE-VERIFIED] OpenGL and Vulkan interop in Viewpoint 0.1.7.2

The audit covered JAR contents, native symbols and bytecode calls in the December 15 Viewpoint build. It excluded the December 20 build. The bytecode checks used `jdx` and `javap`. BCI is the instruction offset within a method's bytecode.

| Component | File | SHA-256 |
|---|---|---|
| Project Viewpoint `0.1.7.2` | `Viewpoint.jar` | `5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485` |
| Project Zomboid `42.23.0` | `<GAME_DIR>\projectzomboid.jar` | `88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f` |

| Where | Finding |
|---|---|
| PZ | LWJGL core `3.4.1 STABLE`, 0 `org.lwjgl.vulkan` classes. `Display.create()V` creates a GLFW window, makes the GL context current, calls `GL.createCapabilities` and calls `glfwSwapBuffers` at BCI 198, 296, 299 and 325 respectively |
| Viewpoint | `viewpoint/notices/LWJGL.txt` lists `lwjgl-vulkan 3.4.1`. The JAR contains 3,840 `org.lwjgl.vulkan` classes. The 2,464 Viewpoint classes contain 42 direct `vk*` calls, all in `viewpoint.upscale` |
| Native libraries | The inspected JARs and game files include no bundled `vulkan-1.dll`, shaderc or VMA bindings or native libraries. GLFW references `vulkan-1.dll` and `Configuration` has shaderc settings. The audit excluded vendor files outside the inspected directories |

`Upscaling` at BCI 58 and `FrameGeneration` at BCI 29 call `VulkanDevice.open`. The code checks `GL_EXT_memory_object_win32` and `GL_EXT_semaphore_win32`, requests Vulkan 1.3, matches device UUIDs and requests Win32 external memory and semaphores.

| `VulkanDevice` method | Call | BCI |
|---|---|---:|
| `instance` | `vkCreateInstance` | 69 |
| `device` | `vkCreateDevice` | 162 |
| `submit(Lorg/lwjgl/vulkan/VkCommandBuffer;JJ)V` | `vkQueueSubmit` | 89 |

The inspected Viewpoint code contains no direct Vulkan draw, `vkCmdDispatch`, graphics pipeline creation or Present calls. In this version, Vulkan can appear in the log while OpenGL renders the scene.

## 6. B580 measurements

### A. Shaders, Xe2 ISA and memory

[VERIFIED] The C++ test used Clang 23.1.4 x64 and the SDK's `vulkan-1.lib`. Each workgroup size went through `glslangValidator -V --target-env vulkan1.1`, `spirv-val` and `spirv-dis`. The application requested Vulkan 1.3. One SSBO held the input grid and a separate output region. Each dispatch ran 65,536 shader invocations.

- `base`: read, apply a linear transform and write. The CPU checks every result.
- `trace`: follow a ray for up to 40 steps through a density grid with buffer samples, branches, attenuation and early exit. Two values in shared local memory (SLM) determine the direction.
- `pressure`: keep 64 separate `vec4` values across eight iterations. The result depends on every vector. The shader uses no dynamically indexed private array.

In the first two series, the last lane's neighbor in `trace` depended on workgroup size. The third series paired lanes with `lane ^ 1u`. Checksums for each shader then matched across all three sizes and with validation enabled. **Only the third series is used to compare workgroup sizes.**

Two `vkCmdWriteTimestamp` calls bracketed the interval from `TOP_OF_PIPE` to `BOTTOM_OF_PIPE`. The table gives the median of 11 samples after three warm-ups. The CPU waited for queue completion between runs, outside the GPU interval. Capture layers and Validation were off. Pipeline creation used `CAPTURE_STATISTICS` and `CAPTURE_INTERNAL_REPRESENTATIONS`.

| Kernel | `local_size_x` | SIMD | GEN instructions | GRFs touched | Scratch, bytes | SLM, bytes | GPU, ms |
|---|---:|---:|---:|---:|---:|---:|---:|
| base | 64 | 32 | 14 | 15 | 0 | 0 | 0.002031 |
| base | 128 | 32 | 14 | 15 | 0 | 0 | 0.002031 |
| base | 256 | 32 | 14 | 15 | 0 | 0 | 0.002031 |
| trace | 64 | 32 | 1,030 | 127 | 0 | 256 | 0.014740 |
| trace | 128 | 32 | 1,030 | 127 | 0 | 512 | 0.014427 |
| trace | 256 | 32 | 1,027 | 127 | 0 | 1,024 | 0.015260 |
| pressure | 64 | 16 | 2,396 | 126 | 9,408 | 0 | 0.392708 |
| pressure | 128 | 16 | 2,396 | 126 | 9,408 | 0 | 0.388385 |
| pressure | 256 | 16 | 2,396 | 126 | 9,408 | 0 | 0.396875 |

**ISA source.** `vkGetPipelineExecutablePropertiesKHR` returned each kernel's subgroup width. `vkGetPipelineExecutableStatisticsKHR` supplied instruction, block and loop counts, scratch and SLM sizes. `vkGetPipelineExecutableInternalRepresentationsKHR` returned 0 representations in all nine cases. Intel Graphics Assembler from the driver package (`iga64.dll`, `IGA 1.1.0-int-065c6a51f3dd`, `IGA_XE2`) decoded machine code from the test's own serialized caches. The analysis neither executed nor modified the cache contents.

In these files, code began at offset 1,252 and the padded length was at offset 964. Checks covered the header, UUID, bounds, `EOT` and matching code bytes in the `cold` and `warm` copies. Decoded instruction counts matched Vulkan statistics in all nine cases. The format beyond the header depends on the driver. Recheck the offsets after any driver update.

**GRF counts.** The table counts distinct physical `rN` numbers in IGA operands and read/write ranges, including multi-register operations. `pressure` touches 126 numbers and `trace` touches 127. This count cannot tell us how many values were live at once. The driver did not report the exact register block IGC allocated. All three shaders use `r127` at thread termination, so the highest register number alone would be misleading.

**Register spills.** The `pressure-128` statistics report `Scratch Memory Size = 9408`. The machine code contains 239 static stores and 162 loads through `ss[a0.1]`. The store ranges and the load ranges each cover bytes 0 through 9,407. Regular SSBO accesses use `bss[a0.0]`. Multiplying scratch size by the invocation count cannot establish actual memory traffic. `pressure` also performs more arithmetic and memory accesses, so the test cannot isolate the time spent on spills.

`trace` had its lowest median at 128 threads in this series. Individual `pressure-128` samples reached 0.711667 ms. Choosing a workgroup size for the game requires repeating the comparison with its shaders across several scenes.

### B. Pipeline creation time and cache stability

[VERIFIED] `steady_clock` timed one `vkCreateComputePipelines` call, excluding shader module creation, file reads and serialization. Each variant had its own cache. `cold` started empty. In `warm`, a new process loaded the matching file after checking the header, PCI IDs and `pipelineCacheUUID`. Both runs excluded Validation, RenderDoc and statistics capture flags. Pipeline Creation Feedback supplied `driver_ns` and `feedback`. Timings include driver work around compilation. Separate IGC timings were unavailable.

| Variant | First creation with empty cache, ms | From file, ms | Size, bytes |
|---|---:|---:|---:|
| base-64 | 3.9449 | 0.0507 | 1,476 |
| base-128 | 2.3746 | 0.0076 | 1,476 |
| base-256 | 2.3275 | 0.0059 | 1,476 |
| trace-64 | 65.0782 | 0.0153 | 14,532 |
| trace-128 | 65.0601 | 0.0070 | 14,532 |
| trace-256 | 66.1975 | 0.0061 | 14,532 |
| pressure-64 | 100.1653 | 0.0767 | 31,684 |
| pressure-128 | 98.4601 | 0.0489 | 31,684 |
| pressure-256 | 99.5714 | 0.0467 | 31,684 |

The table covers first use with the early `trace` shader. In the third series, the corrected `trace-128` took 65.0546 ms with an empty cache and 0.0067 ms from file. The `base` and `pressure` modules were byte-identical across those series.

| First series, separate processes | Median across 9 variants, ms | Confirmed application cache hits |
|---|---:|---:|
| `cold` | 65.0782 | 0/9 |
| `warm` | 0.0153 | 9/9 |
| `warm2` | 0.0131 | 9/9 |
| `empty2` | 0.0138 | 0/9 |
| `empty3` | 0.0166 | 0/9 |
| `warm3` | 0.0160 | 9/9 |

For empty caches, `feedback=1` marks valid feedback. For reloaded caches, `feedback=3` also sets `APPLICATION_PIPELINE_CACHE_HIT`. Repeating the test with an empty cache was already fast. The application cache has no control over other system caches. To investigate stutter, record first use, a repeat with a fresh empty object and a file reload separately. The first two rows alone cannot predict a speedup.

The nine files totaled 143,076 bytes in each run. Two consecutive `vkGetPipelineCacheData` calls on an unchanged object returned identical bytes. Across processes, each variant kept the same size but had different SHA-256 hashes in all six runs. ISA bytes matched between `cold` and `warm`. When updating a cache, write to a temporary file before replacing the old one, check header compatibility and discard corrupt data.

### C. Validation, synchronization and RenderDoc

[VERIFIED] A separate process enabled `VK_LAYER_KHRONOS_validation`, `VK_EXT_layer_settings`, `validate_sync` and `syncval_record_time_validation`. The `VK_EXT_debug_utils` callback received the message at command recording time. The test reset both control recordings without submitting either to the GPU.

| SyncVal check | Result |
|---|---|
| Nine valid dispatches and a control pair with a barrier | 0 errors |
| `vkCmdFillBuffer` followed by `vkCmdCopyBuffer` on the same 256 bytes without a `TRANSFER_WRITE` / `TRANSFER_READ` dependency | 1 expected `SYNC-HAZARD-READ-AFTER-WRITE` at `vkCmdCopyBuffer`, 0 submissions of the invalid recording |

The loader also warned about manifest lookup. A separate check with environment variables enabled both `Core Checks` and `Synchronization` in the layer's message file. On first use the layer reported that `shader_validation_cache.bin` did not exist yet.

**RenderDoc.** In another process with Validation off, the `trace-128` capture was 534,804 bytes. `renderdoccmd convert` read the capture. The XML showed `vkCmdDispatch(512, 1, 1)` between two `vkCmdWriteTimestamp` calls, followed by `vkQueueSubmit`. The result checksum `3046932118` matched the normal run. The capture covered compute work without a swapchain. Game frame replay in the GUI remains untested.

## 7. [HYPOTHESIS] Risks for Viewpoint alpha 0.2

Each row describes a hypothesis to test in the game. The experiment found no evidence of a memory leak, a race in `igvk64.dll` or device loss.

| Risk | What to record on day one | How to narrow down the cause |
|---|---|---|
| Concurrent `VkPipelineCache` access | Creation flags, threads, timings for `create`, `merge`, `get data`, `destroy`, first error stack | The driver synchronizes ordinary pipeline creation with a shared cache. With `EXTERNALLY_SYNCHRONIZED`, the application must synchronize changes. Check lifetimes and protection during merge and save. Compare with one thread before suspecting the ICD |
| Java/LWJGL chunk loading | Submits and allocations per frame, sizes, CPU time, queue, fences, heap budget | Match peaks to world loading. Check external synchronization of access to the same queue, buffer lifetimes and release after the fence signals. Then compare command batching and memory suballocation |
| Barriers, layouts, `VK_ERROR_DEVICE_LOST` | First SyncVal message or VUID, resource, range, stages, access, owner, previous and next use | Check GI compute writes, lighting reads and the transition to Present. A synchronization error need not cause `DEVICE_LOST`. The return code alone cannot identify the cause. Stop on device loss and save the logs |
| Alt+Tab and swapchain | Window extent, format, Present mode, `acquire` / `present`, `OUT_OF_DATE`, `SUBOPTIMAL` | Pause presentation at zero extent. Check dependent image recreation, completion of old work and a fresh surface query |
| Software RT GI and PBR | Individual dispatch times, SIMD, scratch, SLM, step count and resolution | Compare the same scene with GI on and off. If scratch grows, shorten the lifetimes of temporary vectors and retest 64/128/256. Verify the output |
| Pipeline state object (PSO) stutter | Material variant key, first use, `vkCreate*Pipelines`, `feedback`, cache UUID | Separate cold compilation from I/O. Try compiling common variants ahead of time, outside frame rendering |
| Third-party layers | Actual layer list in the JVM process, `vkCreateInstance`, `vkCreateDevice` and failure time | Start normally, then test Validation and RenderDoc separately. Restore overlays one at a time. Registration alone does not prove a layer loaded |

Khronos references: [pipeline cache rules](https://github.com/KhronosGroup/Vulkan-Docs/blob/52a587d618bb7be59f3ed023843ac813c65c2247/chapters/pipelines.adoc) (lines 8158–8166 and 8368–8374), [SyncVal usage](https://github.com/KhronosGroup/Vulkan-ValidationLayers/blob/c1e93ec850aea2a143536a36ec894a5cf60026cb/docs/syncval_usage.md).

## 8. Day-one validation and capture protocol

> [!WARNING]
> **Stop if video output disappears, the driver resets or the game freezes.** Do not repeat that scenario. Keep the evidence you already have. Check logs and `.rdc` files for personal data and third-party assets before sharing them.

1. Record the PZ version, SHA-256 and source of the new JAR, driver, `vulkaninfo --summary`, GI, PBR, upscaling settings and window mode. Confirm that the game selected Vulkan. Run first without ArcFrame 1.1.4, diagnostic layers or overlays. Record the scene and load time. Leave the system cache intact.
2. For Validation, open a separate PowerShell session in a writable directory. Replace `<WORK_DIR>` with the directory containing the tools and adjust version numbers in the paths if needed.

   ```powershell
   $env:VULKAN_SDK = '<WORK_DIR>\tools\VulkanSDK\1.4.370.0'
   $env:VK_ADD_LAYER_PATH = "$env:VULKAN_SDK\Bin"
   $env:Path = "$env:VULKAN_SDK\Bin;$env:Path"
   $log = New-Item -ItemType Directory -Path (Join-Path $PWD ('day1-' + (Get-Date -Format yyyyMMdd-HHmmss)))
   $env:VK_INSTANCE_LAYERS = 'VK_LAYER_KHRONOS_validation'
   $env:VK_VALIDATION_VALIDATE_SYNC = '1'
   $env:VK_VALIDATION_DEBUG_ACTION = 'VK_DBG_LAYER_ACTION_LOG_MSG'
   $env:VK_VALIDATION_REPORT_FLAGS = 'error;warn;info'
   $env:VK_VALIDATION_LOG_FILENAME = Join-Path $log.FullName 'validation.txt'
   $env:VK_LOADER_DEBUG = 'warn,error,layer'
   ```

3. From that console, start the game with its usual launcher and working directory. Save stdout and stderr under `$log.FullName` and copy the game log separately. An already running Steam client may not pass the variables to the child JVM. Look for `Inserted device layer` in the loader log and `Synchronization` under `CURRENT-VALIDATION-ENABLED` in the layer messages. If missing, check environment inheritance and the SDK path. Record the first message, even a warning, along with the save, settings and event time. Close the console after exit.
4. For RenderDoc, open a fresh console without Validation. For the portable build, set these variables in the target process's environment. The layer worked without system registration in the standalone test.

   ```powershell
   $env:VK_ADD_IMPLICIT_LAYER_PATH = '<WORK_DIR>\tools\RenderDoc_1.47_64'
   $env:Path = "$env:VK_ADD_IMPLICIT_LAYER_PATH;$env:Path"
   $env:ENABLE_VULKAN_RENDERDOC_CAPTURE = '1'
   ```

5. From that console, open `qrenderdoc.exe` from the RenderDoc directory. If the GUI requires system registration, choose one method: the MSI installer or `renderdoccmd vulkanlayer --register --system` with administrator privileges. In **Launch Application**, enter the normal executable, arguments and working directory. Enable child process capture if the launcher starts a separate JVM. Confirm that the layer loaded in the rendering process.
6. On a stable frame, press the capture key shown in the overlay once. Save the `.rdc` to the session directory. In Event Browser, locate the GI dispatch, dependent reads, PBR and Present. Record event numbers, workgroup sizes and resource names. Measure timings separately in a normal run without capture.

## 9. What could carry over to ArcFrame 2.0

The source review covered ArcFrame 1.1.4 at commit `0843a2217239bc03cde20edd34661038cd018037`. `SettingsSync` and `HashGate` describe project functions. What can carry over depends on the next Viewpoint ABI.

| Component | What to keep | What to check or replace |
|---|---|---|
| UI / SettingsSync | Settings schema, change handling in [ViewpointArcB580_Options.lua](../mod/42.23/media/lua/client/ViewpointArcB580_Options.lua#L32), [settings sync test](../tests/SettingsSyncSmoke.lua) | Check the AddonSystem contract, [ArcBridge](../mod/src/viewpoint_arc017/ArcBridge.java#L37-L96), access to `SettingsHub.visible` and option names. Remove GL options from the Vulkan profile |
| HashGate | `ArcBuildInfo.viewpointHash()` and rejection of unknown JARs in [ArcCompatibility](../mod/src/viewpoint_arc017/ArcCompatibility.java#L70-L98) | Build a new SHA-256 allowlist after checking the ABI, call sites and hook weaving. Old hashes do not authorize 0.2 |
| GPU | A/B classification and unknown adapter handling from `ArcGpu`, OS information from `WindowsGpu` | [ArcGpu](../mod/src/viewpoint_arc017/ArcGpu.java#L129-L139) calls GL. Use the selected `VkPhysicalDevice`, PCI IDs, UUID and driver properties |
| TXT | [State snapshots](../mod/src/viewpoint_arc017/ArcDiagnostics.java#L285), [file output](../mod/src/viewpoint_arc017/ArcDiagnostics.java#L604-L614), intervals and telemetry | Replace GL state with Vulkan queues, budgets, PSOs, `VkResult`, VUID and the first SyncVal error. Keep Vulkan access in the main module, outside the restricted AddonSystem |
| Java scene culling | Only API-independent checks, if the new version has any | The review found no standalone scene culling module in 1.1.4. [Patch_SceneDrawerFrame](../mod/src/viewpoint_arc017/Patch_SceneDrawerFrame.java#L5-L15) protects FrameStream. [VehicleProbe](../mod/src/viewpoint_arc017/VehicleProbe.java#L65) does not replay the frustum/FarOcclusion filter. The shader skips invisible clothing layers |

`ArcBarriers`, `AlchemistIndirect`, GL state capture and GLSL rewrites each need a separate design. Until alpha 0.2 has been tested, the evidence gives no reason to enable driver workarounds or change stable B580 behavior.

## 10. Repeating the checks

To compare results, use nine shader variants, six cache runs in separate processes and 11 GPU samples per variant after warm-up. Check that each variant writes all 65,536 results. For each shader, compare checksums across workgroup sizes and with validation enabled. The SyncVal control should report one error when recording the commands without a barrier.

On a repeat run, the driver cache may already contain the code. ISA decoding depended on the driver version and IGA hash. The repository excludes the test sources, caches, binaries, captures and logs. The research left ArcFrame, Viewpoint, driver files and driver registry keys unchanged. The driver updated its own cache during normal operation.
