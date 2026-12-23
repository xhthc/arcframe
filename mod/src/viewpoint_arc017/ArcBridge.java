package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ConcurrentModificationException;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import me.zed_0xff.zombie_buddy.Exposer;

@Exposer.LuaClass(name = "ArcB580Bridge")
public final class ArcBridge {
    private static final String ADDON_ID = "intel-arc-fix";
    private static final long ADDON_POLL_NS = 250_000_000L;
    private static final long ADDON_RETRY_MIN_NS = 1_000_000_000L;
    private static final long ADDON_RETRY_MAX_NS = 30_000_000_000L;

    private static volatile boolean diagnosticsInitialized;
    private static volatile boolean lastDumpFlag;
    private static volatile boolean panelHandlesReports;

    private static volatile boolean addonLookupDone;
    private static volatile boolean addonLookupFailed;
    // Published together by addonLookupDone.
    private static MethodHandle mAddonCurrent, fAddonLoader, mLoaderSettings, fSettingsVisible, mHostLuaValue;
    private static volatile boolean addonLinked;
    private static volatile long nextAddonPollNs;
    private static volatile int addonPollFailures;
    private static volatile long settingsRevision;
    private static volatile long hitsBeforeView;

    private ArcBridge() {}

    /**
     * Reads Viewpoint Addon settings from SettingsHub's volatile immutable snapshot (visible)
     * rather than AddonSystem.setting(...) which reads the unsynchronized SettingsHub.open LinkedHashMap.
     * Bytecode-verified against Viewpoint 0.1.7.2: SettingsHub publishes Map.copyOf(open) to volatile
     * visible on open/close, HostSettings.entries is never mutated after declare(), and
     * HostSettings.luaValue(key) reads volatile LiveSettings value fields.
     * Works in multiplayer (where client-only Lua is unloaded by the server), singleplayer, and menu.
     */
    public static void pollAddonSettings() {
        if (!ArcCompatibility.supported()) return;
        long now = System.nanoTime();
        if (nextAddonPollNs != 0L && now - nextAddonPollNs < 0L) {
            return;
        }
        nextAddonPollNs = now + ADDON_POLL_NS;
        if (!ensureAddonMethods()) {
            return;
        }
        try {
            long revision = settingsRevision;
            Object host = resolveVisibleHost();
            if (host == null) {
                addonLinked = false;
                return;
            }
            MethodHandle value = mHostLuaValue;
            Object enabledVal = value.invokeExact(host, "enabled");
            if (enabledVal == null) {
                addonLinked = false;
                return;
            }
            boolean enabled = asBool(enabledVal, ArcConfig.enabled);
            boolean intelOnly = asBool(value.invokeExact(host, "intelOnly"), ArcConfig.intelOnly);
            boolean suppressWarning = asBool(value.invokeExact(host, "suppressWarning"), ArcConfig.suppressWarning);
            boolean corpseNpeFix = asBool(value.invokeExact(host, "corpseNpeFix"), ArcConfig.corpseNpeFix);
            boolean frameStreamSync = asBool(value.invokeExact(host, "frameStreamSync"), ArcConfig.frameStreamSync);
            boolean putBarrier = asBool(value.invokeExact(host, "frameStreamPutBarrier"), ArcConfig.frameStreamPutBarrier);
            var beforePoll = ArcConfig.indirect;
            Object indirect = value.invokeExact(host, "alchemistIndirectMode");
            double ringSizeMiB = asDouble(value.invokeExact(host, "ringSizeMiB"), ArcConfig.ringSizeMiB);
            boolean shadowBarriers = asBool(value.invokeExact(host, "shadowBarriers"), ArcConfig.shadowBarriers);
            boolean carLampBarriers = asBool(value.invokeExact(host, "carLampBarriers"), ArcConfig.carLampBarriers);
            boolean skyCloudBarriers = asBool(value.invokeExact(host, "skyCloudBarriers"), ArcConfig.skyCloudBarriers);
            boolean worldBarriers = asBool(value.invokeExact(host, "worldBarriers"), ArcConfig.worldBarriers);
            boolean postBarriers = asBool(value.invokeExact(host, "postBarriers"), ArcConfig.postBarriers);
            boolean computeBarriers = asBool(value.invokeExact(host, "computeBarriers"), ArcConfig.computeBarriers);
            boolean disableFrameBetween = asBool(value.invokeExact(host, "disableFrameBetween"), ArcConfig.disableFrameBetween);
            boolean epipolarFix = asBool(value.invokeExact(host, "epipolarFix"), ArcConfig.epipolarFix);
            boolean tessellationFix = asBool(value.invokeExact(host, "tessellationFix"), ArcConfig.tessellationFix);
            boolean modelSkinFix = asBool(value.invokeExact(host, "modelSkinFix"), ArcConfig.modelSkinFix);
            var beforeShader = ArcConfig.vehicleShader;
            Object vehicle = value.invokeExact(host, "alchemistVehicleShader");
            Object scopeObj = value.invokeExact(host, "debugScope");
            boolean debugLog = asBool(value.invokeExact(host, "debugLog"), ArcConfig.debugLog);
            String debugScope = scopeObj != null ? scopeObj.toString() : ArcConfig.debugScope;
            double debugIntervalSec = asDouble(value.invokeExact(host, "debugIntervalSec"), ArcConfig.debugIntervalSec);
            boolean dumpReport = asBool(value.invokeExact(host, "dumpReport"), lastDumpFlag);

            // Lua may have committed a newer group, or the host may have been replaced during a reset.
            if (host != resolveVisibleHost()) { addonLinked = false; return; }
            synchronized (ArcBridge.class) {
                if (revision != settingsRevision) return;
                setGeneral(enabled, intelOnly, suppressWarning, corpseNpeFix);
                setBarriers(frameStreamSync, ringSizeMiB, shadowBarriers, carLampBarriers,
                        skyCloudBarriers, worldBarriers, postBarriers);
                ArcConfig.setPutBarrier(putBarrier);
                if (indirect instanceof String mode && !beforePoll.mode.equals(mode)) ArcConfig.setIndirectMode(mode, beforePoll);
                setComputeBarriers(computeBarriers);
                setDisableFrameBetween(disableFrameBetween);
                setShaders(epipolarFix, tessellationFix, modelSkinFix);
                if (vehicle instanceof String mode && !beforeShader.mode().equals(mode)) ArcConfig.setVehicleShader(mode, beforeShader);
                setDiagnostics(debugLog, debugScope, debugIntervalSec, dumpReport);
            }
            addonPollFailures = 0;
            if (!addonLinked) {
                addonLinked = true;
                System.out.println("[Viewpoint ArcB580] Linked to Viewpoint AddonSystem via SettingsHub.visible (live MP+SP sync active)");
            }
        } catch (Throwable t) {
            addonLinked = false;
            if (isConcurrentModification(t)) {
                return;
            }
            int failures = addonPollFailures;
            addonPollFailures = Math.min(failures + 1, 6);
            long backoff = Math.min(ADDON_RETRY_MAX_NS, ADDON_RETRY_MIN_NS << Math.min(failures, 5));
            nextAddonPollNs = now + backoff;
            if (failures == 0) {
                System.out.println("[Viewpoint ArcB580] Direct AddonSystem sync error (retrying with backoff): " + t);
            }
        }
    }

    private static Object resolveVisibleHost() throws Throwable {
        Object sys = mAddonCurrent.invoke();
        if (sys == null) {
            return null;
        }
        Object loader = fAddonLoader.invoke(sys);
        if (loader == null) {
            return null;
        }
        Object hub = mLoaderSettings.invoke(loader);
        if (hub == null) {
            return null;
        }
        Object visible = fSettingsVisible.invoke(hub);
        if (!(visible instanceof Map<?, ?> map)) {
            return null;
        }
        return map.get(ADDON_ID);
    }

    private static boolean isConcurrentModification(Throwable t) {
        for (int depth = 0; t != null && depth < 8; depth++, t = t.getCause()) {
            if (t instanceof ConcurrentModificationException) {
                return true;
            }
        }
        return false;
    }

    static boolean ensureAddonMethods() {
        if (addonLookupDone) {
            return !addonLookupFailed;
        }
        synchronized (ArcBridge.class) {
            if (addonLookupDone) {
                return !addonLookupFailed;
            }
            try {
                Class<?> sysCls = Class.forName("viewpoint.addons.AddonSystem");
                Method current = sysCls.getMethod("current");
                Field loader = sysCls.getDeclaredField("loader");
                loader.setAccessible(true);
                Method settings = loader.getType().getDeclaredMethod("settings");
                settings.setAccessible(true);
                Field visible = settings.getReturnType().getDeclaredField("visible");
                visible.setAccessible(true);
                Class<?> hostCls = Class.forName("viewpoint.addons.settings.HostSettings");
                Method luaValue = hostCls.getMethod("luaValue", String.class);
                var lookup = MethodHandles.lookup();
                mAddonCurrent = lookup.unreflect(current);
                fAddonLoader = lookup.unreflectGetter(loader);
                mLoaderSettings = lookup.unreflect(settings);
                fSettingsVisible = lookup.unreflectGetter(visible);
                mHostLuaValue = lookup.unreflect(luaValue).asType(MethodType.methodType(Object.class, Object.class, String.class));
                addonLookupDone = true;
                return true;
            } catch (Throwable t) {
                addonLookupFailed = true;
                addonLookupDone = true;
                System.out.println("[Viewpoint ArcB580] AddonSystem visible snapshot reflection unavailable: " + t);
                return false;
            }
        }
    }

    private static boolean asBool(Object v, boolean fallback) {
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return ArcConfig.toggle(s, fallback);
        return fallback;
    }

    private static double asDouble(Object v, double fallback) {
        if (v instanceof Number n) return n.doubleValue();
        if (v instanceof String s) {
            try {
                return Double.parseDouble(s.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    public static boolean addonSyncOk() {
        return addonLinked;
    }

    public static synchronized void setGeneral(boolean enabled, boolean intelOnly, boolean suppressWarning, boolean corpseNpeFix) {
        settingsRevision++;
        ArcConfig.enabled = enabled;
        ArcConfig.intelOnly = intelOnly;
        ArcConfig.suppressWarning = suppressWarning;
        ArcConfig.corpseNpeFix = corpseNpeFix;
        ArcConfig.refreshFrameBetweenBlocked();
    }

    public static synchronized void setBarriers(boolean frameStreamSync, double ringSizeMiB,
            boolean shadowBarriers, boolean carLampBarriers, boolean skyCloudBarriers,
            boolean worldBarriers, boolean postBarriers) {
        settingsRevision++;
        ArcConfig.frameStreamSync = frameStreamSync;
        ArcConfig.ringSizeMiB = ArcConfig.bounded(ringSizeMiB, ArcConfig.ringSizeMiB, 64, 512);
        ArcConfig.shadowBarriers = shadowBarriers;
        ArcConfig.carLampBarriers = carLampBarriers;
        ArcConfig.skyCloudBarriers = skyCloudBarriers;
        ArcConfig.worldBarriers = worldBarriers;
        ArcConfig.postBarriers = postBarriers;
    }

    // The add-on constant pool admits String but not String[]. Called only during page registration.
    public static String settingKey(String section, int index) {
        for (var key : ArcSetting.values()) {
            if (!key.section.equals(section) || index-- != 0) continue;
            if (!Capture.abi()) return key.name();
            try {
                if (FrameFields.liveSetting("addon.intel_arc_fix." + key.name()) instanceof viewpoint.platform.LiveSettings.Setting setting) {
                    setting.describe(key.tooltip());
                    if (setting instanceof viewpoint.platform.LiveSettings.Choice choice) {
                        if (key == ArcSetting.alchemistIndirectMode) choice.shownAs(new String[]{"Direct", "Stock"});
                        if (key == ArcSetting.alchemistVehicleShader) choice.shownAs(new String[]{"Full", "Early-Z", "Off"});
                    }
                }
            } catch (RuntimeException | LinkageError unavailable) { /* Keep the schema label. */ }
            return key.name();
        }
        return null;
    }

    public static void setAlchemistVehicleShader(String mode) {
        ArcConfig.setVehicleShader(mode, null);
    }

    public static void requestLayerSkip(boolean enabled) { ArcConfig.skipLayersRequested = enabled; }

    public static String shaderPack() { return ShaderFix.verification(false).pack(); }

    public static String shaderWarning(String target) { return ShaderFix.verification(false).warning(target); }

    public static String vehicleSource() { return vehicleSource(ShaderFix.verification(false), true); }

    static String vehicleSource(ShaderFix.Verification checks) { return vehicleSource(checks, false); }

    private static String vehicleSource(ShaderFix.Verification checks, boolean panel) {
        var shader = ArcConfig.vehicleShader;
        return checks.vehicle("requested=" + shader.mode() + " source=" + shader.source(), panel)
                + (shader.mode().equals(ArcConfig.vehicleAtBoot) ? "" : " (restart required)");
    }

    public static String clothingSource() { return clothingSource(ShaderFix.verification(false)); }

    static String clothingSource(ShaderFix.Verification checks) {
        // HostSettings.toggle() keeps the boot value for restart-only settings.
        boolean requested = Capture.abi() && FrameFields.liveSetting("addon.intel_arc_fix.skipInvisibleLayers")
                instanceof viewpoint.platform.LiveSettings.Toggle toggle ? toggle.get() : ArcConfig.skipLayersRequested;
        return checks.clothing(requested)
                + (requested == ArcConfig.skipLayersAtBoot ? "" : " (restart required)");
    }

    public static String bufferOwnership() {
        return FrameStreamSync.ownership() + "; barriers=" + (ArcConfig.glActiveSnapshot() && ArcConfig.frameStreamSync
                && !ArcConfig.groupFailed(ArcConfig.GRP_FRAMESTREAM) ? "on" : "off");
    }

    public static void setAlchemistIndirectMode(String mode) {
        ArcConfig.setIndirectMode(mode, null);
    }

    public static synchronized void setComputeBarriers(boolean computeBarriers) {
        settingsRevision++;
        ArcConfig.computeBarriers = computeBarriers;
    }

    public static synchronized void setDisableFrameBetween(boolean disable) {
        settingsRevision++;
        ArcConfig.disableFrameBetween = disable;
        ArcConfig.refreshFrameBetweenBlocked();
    }

    public static synchronized void setShaders(boolean epipolarFix, boolean tessellationFix, boolean modelSkinFix) {
        settingsRevision++;
        ArcConfig.epipolarFix = epipolarFix;
        ArcConfig.tessellationFix = tessellationFix;
        ArcConfig.modelSkinFix = modelSkinFix;
    }

    public static void setDiagnostics(boolean debugLog, String debugScope, double debugIntervalSec, boolean dumpReport) {
        String scope = ArcConfig.scope(debugScope);
        boolean log, dump;
        synchronized (ArcBridge.class) {
            settingsRevision++;
            log = diagnosticsInitialized && debugLog && (!ArcConfig.debugLog || !scope.equals(ArcConfig.debugScope));
            dump = diagnosticsInitialized && !panelHandlesReports && dumpReport && !lastDumpFlag;
            ArcConfig.debugLog = debugLog;
            ArcConfig.debugScope = scope;
            ArcConfig.debugIntervalSec = ArcConfig.bounded(debugIntervalSec, ArcConfig.debugIntervalSec, 5, 60);
            diagnosticsInitialized = true;
            lastDumpFlag = dumpReport;
        }
        if (log) ArcDiagnostics.logScopedSummary();
        if (dump) ArcDiagnostics.dumpReportToFile();
    }

    // Keep polling as a fallback only when there is no Viewpoint change listener.
    public static void setReportListener(boolean registered) {
        panelHandlesReports = registered;
    }

    public static String dumpNow() {
        return Capture.request("panel");
    }

    public static String reportResult() { return Capture.status; }

    private static volatile String copyStatus = "";

    public static String viewpointFingerprint() {
        return switch (ArcCompatibility.status()) {
            case VIEWPOINT_MISSING -> "Waiting for Viewpoint";
            case VIEWPOINT_UNSUPPORTED -> ArcBuildInfo.fingerprint;
            default -> null;
        };
    }

    public static void copyViewpointFingerprint() {
        if (ArcCompatibility.status() != ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED) return;
        String line = ArcBuildInfo.fingerprint;
        if (line == null) return;
        try {
            zombie.core.Clipboard.setClipboard(line);
            copyStatus = "Copy requested";
        } catch (RuntimeException | LinkageError unavailable) {
            copyStatus = "Copy unavailable; see log or TXT";
        }
    }

    // Called on the main thread. Never initiate a GL probe or a layout lookup here.
    public static String statusLine() {
        boolean in3D = ArcCompatibility.supported() && viewpoint.core.View.enabled;
        GpuTelemetry.conflictNames(in3D);
        return status(ArcCompatibility.status(), in3D, ArcGpu.detected(),
                FrameStreamSync.layoutKnown(), FrameStreamSync.layoutFailed(), "");
    }

    static void resetHookBaseline() {
        hitsBeforeView = ArcDiagnostics.count(ArcDiagnostics.P_WORLD_FINISH)
                + ArcDiagnostics.count(ArcDiagnostics.P_FRAMESTREAM_PUT);
    }

    static String status(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                         boolean layoutKnown, boolean layoutFailed, String conflicts) {
        long hits = ArcDiagnostics.count(ArcDiagnostics.P_WORLD_FINISH) + ArcDiagnostics.count(ArcDiagnostics.P_FRAMESTREAM_PUT);
        if (build.supported && (!in3D || !ArcConfig.enabled || !ArcConfig.frameStreamSync
                || ArcConfig.groupFailed(ArcConfig.GRP_FRAMESTREAM))) hitsBeforeView = hits;
        return status(build, in3D, gpu, layoutKnown, layoutFailed, conflicts, hits > hitsBeforeView, false,
                ArcConfig.enabled, ArcConfig.intelOnly, ArcConfig.frameStreamSync, ArcConfig.failedGroups(), ArcDiagnostics.missingHooks());
    }

    static boolean hookSeen(long[] hits) {
        return hits[ArcDiagnostics.P_WORLD_FINISH] + hits[ArcDiagnostics.P_FRAMESTREAM_PUT] > hitsBeforeView;
    }

    static String reportStatus(boolean in3D, String conflicts, boolean hookSeen) {
        return reportStatus(ArcCompatibility.status(), in3D, ArcGpu.detected(), FrameStreamSync.layoutKnown(),
                FrameStreamSync.layoutFailed(), conflicts, hookSeen,
                ArcConfig.enabled, ArcConfig.intelOnly, ArcConfig.frameStreamSync, ArcConfig.failedGroups(), ArcDiagnostics.missingHooks());
    }

    static String reportStatus(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                               boolean layoutKnown, boolean layoutFailed, String conflicts, boolean hookSeen,
                               boolean enabled, boolean intelOnly, boolean frameStreamSync, int failedGroups, String missingHooks) {
        return status(build, in3D, gpu, layoutKnown, layoutFailed, conflicts, hookSeen, true,
                enabled, intelOnly, frameStreamSync, failedGroups, missingHooks);
    }

    static String failedGroupNames(int mask) {
        if (mask == 0) return "none";
        var names = new StringJoiner(", ");
        if ((mask & (1 << ArcConfig.GRP_FRAMESTREAM)) != 0) names.add("FrameStream");
        if ((mask & (1 << ArcConfig.GRP_SHADOWS)) != 0) names.add("shadows");
        if ((mask & (1 << ArcConfig.GRP_LAMPS)) != 0) names.add("lamps");
        if ((mask & (1 << ArcConfig.GRP_SKY)) != 0) names.add("sky");
        if ((mask & (1 << ArcConfig.GRP_WORLD)) != 0) names.add("world");
        if ((mask & (1 << ArcConfig.GRP_POST)) != 0) names.add("post");
        if ((mask & (1 << ArcConfig.GRP_COMPUTE)) != 0) names.add("compute");
        return names.toString();
    }

    static String otherPatches(String conflicts) {
        return conflicts == null ? "Not checked" : conflicts.isEmpty() ? "None detected" : "WARNING: " + conflicts;
    }

    static String buildSha(String version, String sha) {
        String ver = (version != null && !version.isBlank()) ? version : ArcBuildInfo.UNKNOWN;
        String shortSha = (sha != null && sha.matches("[0-9a-fA-F]{12,}"))
                ? sha.substring(0, 12).toLowerCase(Locale.ROOT)
                : ArcBuildInfo.UNKNOWN;
        return ver + " \u00b7 " + shortSha;
    }

    private static String status(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                                 boolean layoutKnown, boolean layoutFailed, String conflicts, boolean hookSeen,
                                 boolean includeConflicts, boolean enabled, boolean intelOnly, boolean frameStreamSync,
                                 int failedGroups, String missingHooks) {
        if (!build.supported) return switch (build) {
            case VIEWPOINT_MISSING -> "INACTIVE \u00b7 Viewpoint not on classpath";
            case VIEWPOINT_UNAVAILABLE -> "INACTIVE \u00b7 Viewpoint SHA unavailable";
            case VIEWPOINT_UNSUPPORTED -> "INACTIVE \u00b7 Viewpoint SHA mismatch";
            case VERSION_UNAVAILABLE -> "INACTIVE \u00b7 PZ version unavailable";
            default -> "INACTIVE \u00b7 PZ version unsupported";
        };
        if (!enabled) return "INACTIVE \u00b7 enabled=false";
        if (!ArcConfig.GL_PLATFORM) return "BYPASSED (GL) - "
                + (System.getProperty("os.name", "").startsWith("Linux") ? "Linux/Mesa" : "non-Windows");
        if (layoutFailed) return "INACTIVE \u00b7 FrameStream layout failed";
        if ((failedGroups & (1 << ArcConfig.GRP_FRAMESTREAM)) != 0) return "INACTIVE \u00b7 FrameStream failed";
        if (failedGroups != 0) return "DEGRADED \u00b7 " + failedGroupNames(failedGroups) + " barriers failed";
        if (includeConflicts && conflicts != null && !conflicts.isEmpty()) return "CONFLICT \u00b7 " + conflicts;
        if (intelOnly && gpu != null && gpu.family() == ArcGpu.Family.OTHER) return "BYPASSED (GL) \u00b7 intelOnly: non-Arc";
        if (!frameStreamSync) return "BYPASSED \u00b7 FrameStream sync off";
        if (!in3D) return "WAITING 3D";
        if (gpu == null || gpu.family() == ArcGpu.Family.UNKNOWN) return "WAITING 3D \u00b7 GPU probe";
        if (!missingHooks.isEmpty()) return "DEGRADED - 0 hits: " + missingHooks;
        if (!layoutKnown) return "WAITING 3D \u00b7 FrameStream layout";
        if (!hookSeen) return "WAITING 3D \u00b7 no hook yet";
        if (includeConflicts && conflicts == null) return "WAITING 3D \u00b7 checking patches";
        if (gpu.family() == ArcGpu.Family.A) return (gpu.alchemistFixes() ? "EXPERIMENTAL" : "ACTIVE") + " \u00b7 " + gpu.statusLabel();
        if (gpu.family() == ArcGpu.Family.ARC || gpu.family() == ArcGpu.Family.OTHER) return "ACTIVE \u00b7 " + gpu.statusLabel();
        return "ACTIVE \u00b7 OK \u00b7 " + gpu.statusLabel();
    }

    static String fgStatus(long totalMiB, boolean safe, Object generation) {
        if (safe) return "Arc Safe on: Frame Generation blocked";
        if (!Boolean.TRUE.equals(generation)) return Boolean.FALSE.equals(generation) ? "Frame Generation off" : "Frame Generation unavailable";
        if (totalMiB <= 0) return "FG on. Enable GPU telemetry to check dedicated VRAM.";
        return totalMiB <= 8704 ? ArcSetting.FG_WARNING : "Frame Generation on";
    }

    public static String gpuValue(String key) {
        if ("fg".equals(key)) return fgStatus(GpuTelemetry.snapshot(System.nanoTime()).total(), ArcConfig.arcSafe(),
                Capture.abi() ? FrameFields.call(FrameFields.liveSetting("graphics.frameGeneration"), "get") : null);
        if ("detected".equals(key)) return ArcSetting.profile(ArcGpu.detected(), ArcConfig.glActiveSnapshot());
        if ("alchemist".equals(key)) {
            if (ArcGpu.isBattlemage()) return "[Alchemist A-Series \u2014 manual override on B-Series] "
                    + (ArcConfig.FORCE_ALCHEMIST ? "Forced by JVM override" : "Inactive unless forced at startup");
            if (ArcConfig.FORCE_ALCHEMIST) return "Alchemist forced by JVM override";
            return ArcGpu.isAlchemist() ? "Alchemist | Experimental" : "Requires A580, A750 or A770";
        }
        if ("battlemage".equals(key)) {
            var gpu = ArcGpu.detected();
            if (gpu != null && gpu.family() == ArcGpu.Family.A)
                return "[Battlemage B-Series \u2014 manual override on A-Series] Saved for B-Series only";
            return ArcGpu.isBattlemage() ? "Battlemage" : "Requires Battlemage";
        }
        if ("copyStatus".equals(key)) return copyStatus;
        if ("buildSha".equals(key)) return buildSha(ArcDiagnostics.VERSION, ArcBuildInfo.patchSha);
        if ("conflicts".equals(key)) {
            boolean in3D = ArcCompatibility.supported() && viewpoint.core.View.enabled;
            return otherPatches(GpuTelemetry.conflictNames(in3D));
        }
        return GpuTelemetry.value(key);
    }

    public static String compatibilityStatus() {
        return ArcCompatibility.description();
    }

    // Explicit setting, not live Arc enabled state: Light Fix needs a session-stable answer.
    // Compatibility signal for Viewpoint Light Fix 0.1.0: the legacy rewrite no longer exists.
    public static boolean indoorHaloSuppressionEnabled() {
        return false;
    }

    private static volatile String lastRollingHillsPack;

    /**
     * Unlocks ViewpointRollingHills when Deadwood-Moody / Deadwood-Vibrant native
     * Viewpoint shader packs are selected (they inherit base=default vertex shaders
     * and support Viewpoint 0.1.7 native Relief).
     */
    public static void enableRollingHillsForDeadwood(Object renderer) {
        if (!ArcConfig.isEnabled() || renderer == null) {
            return;
        }
        try {
            Field fPack = renderer.getClass().getDeclaredField("pack");
            fPack.setAccessible(true);
            Object pack = fPack.get(renderer);
            if (pack == null) {
                return;
            }
            Field fId = pack.getClass().getDeclaredField("id");
            fId.setAccessible(true);
            String id = String.valueOf(fId.get(pack));
            if (id.startsWith("Deadwood-")) {
                Class<?> rhMain = Class.forName("wt.rollinghills.Main");
                Field fSup = rhMain.getDeclaredField("rendererSupported");
                fSup.setAccessible(true);
                fSup.setBoolean(null, true);
                if (!id.equals(lastRollingHillsPack)) {
                    lastRollingHillsPack = id;
                    System.out.println("[Viewpoint ArcB580] RollingHills unlocked for Deadwood shader pack: " + id);
                }
            }
        } catch (Throwable ignored) {
            // ViewpointRollingHills not installed or signature changed
        }
    }
}
