package viewpoint_arc017;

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
    private static volatile Method mAddonCurrent;
    private static volatile Field fAddonLoader;
    private static volatile Method mLoaderSettings;
    private static volatile Field fSettingsVisible;
    private static volatile Method mHostLuaValue;
    private static volatile boolean addonLinked;
    private static volatile long nextAddonPollNs;
    private static volatile int addonPollFailures;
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
            Object host = resolveVisibleHost();
            if (host == null) {
                addonLinked = false;
                return;
            }
            Object enabledVal = mHostLuaValue.invoke(host, "enabled");
            if (enabledVal == null) {
                addonLinked = false;
                return;
            }
            boolean enabled = asBool(enabledVal, ArcConfig.enabled);
            boolean intelOnly = asBool(mHostLuaValue.invoke(host, "intelOnly"), ArcConfig.intelOnly);
            boolean suppressWarning = asBool(mHostLuaValue.invoke(host, "suppressWarning"), ArcConfig.suppressWarning);
            boolean corpseNpeFix = asBool(mHostLuaValue.invoke(host, "corpseNpeFix"), ArcConfig.corpseNpeFix);
            boolean frameStreamSync = asBool(mHostLuaValue.invoke(host, "frameStreamSync"), ArcConfig.frameStreamSync);
            double ringSizeMiB = asDouble(mHostLuaValue.invoke(host, "ringSizeMiB"), ArcConfig.ringSizeMiB);
            boolean shadowBarriers = asBool(mHostLuaValue.invoke(host, "shadowBarriers"), ArcConfig.shadowBarriers);
            boolean carLampBarriers = asBool(mHostLuaValue.invoke(host, "carLampBarriers"), ArcConfig.carLampBarriers);
            boolean skyCloudBarriers = asBool(mHostLuaValue.invoke(host, "skyCloudBarriers"), ArcConfig.skyCloudBarriers);
            boolean worldBarriers = asBool(mHostLuaValue.invoke(host, "worldBarriers"), ArcConfig.worldBarriers);
            boolean postBarriers = asBool(mHostLuaValue.invoke(host, "postBarriers"), ArcConfig.postBarriers);
            boolean computeBarriers = asBool(mHostLuaValue.invoke(host, "computeBarriers"), ArcConfig.computeBarriers);
            boolean disableFrameBetween = asBool(mHostLuaValue.invoke(host, "disableFrameBetween"), ArcConfig.disableFrameBetween);
            boolean epipolarFix = asBool(mHostLuaValue.invoke(host, "epipolarFix"), ArcConfig.epipolarFix);
            boolean tessellationFix = asBool(mHostLuaValue.invoke(host, "tessellationFix"), ArcConfig.tessellationFix);
            boolean modelSkinFix = asBool(mHostLuaValue.invoke(host, "modelSkinFix"), ArcConfig.modelSkinFix);
            Object scopeObj = mHostLuaValue.invoke(host, "debugScope");
            boolean debugLog = asBool(mHostLuaValue.invoke(host, "debugLog"), ArcConfig.debugLog);
            String debugScope = scopeObj != null ? scopeObj.toString() : ArcConfig.debugScope;
            double debugIntervalSec = asDouble(mHostLuaValue.invoke(host, "debugIntervalSec"), ArcConfig.debugIntervalSec);
            boolean dumpReport = asBool(mHostLuaValue.invoke(host, "dumpReport"), lastDumpFlag);

            addonPollFailures = 0;
            if (!addonLinked) {
                addonLinked = true;
                System.out.println("[Viewpoint ArcB580] Linked to Viewpoint AddonSystem via SettingsHub.visible (live MP+SP sync active)");
            }
            setGeneral(enabled, intelOnly, suppressWarning, corpseNpeFix);
            setBarriers(frameStreamSync, ringSizeMiB, shadowBarriers, carLampBarriers,
                    skyCloudBarriers, worldBarriers, postBarriers);
            setComputeBarriers(computeBarriers);
            setDisableFrameBetween(disableFrameBetween);
            setShaders(epipolarFix, tessellationFix, modelSkinFix);
            setDiagnostics(debugLog, debugScope, debugIntervalSec, dumpReport);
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
        Object sys = mAddonCurrent.invoke(null);
        if (sys == null) {
            return null;
        }
        Object loader = fAddonLoader.get(sys);
        if (loader == null) {
            return null;
        }
        Object hub = mLoaderSettings.invoke(loader);
        if (hub == null) {
            return null;
        }
        Object visible = fSettingsVisible.get(hub);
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
                mAddonCurrent = current;
                fAddonLoader = loader;
                mLoaderSettings = settings;
                fSettingsVisible = visible;
                mHostLuaValue = luaValue;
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
        if (v instanceof String s) return Boolean.parseBoolean(s.trim());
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

    public static void setGeneral(boolean enabled, boolean intelOnly, boolean suppressWarning, boolean corpseNpeFix) {
        ArcConfig.enabled = enabled;
        ArcConfig.intelOnly = intelOnly;
        ArcConfig.suppressWarning = suppressWarning;
        ArcConfig.corpseNpeFix = corpseNpeFix;
    }

    public static void setBarriers(boolean frameStreamSync, double ringSizeMiB,
            boolean shadowBarriers, boolean carLampBarriers, boolean skyCloudBarriers,
            boolean worldBarriers, boolean postBarriers) {
        ArcConfig.frameStreamSync = frameStreamSync;
        ArcConfig.ringSizeMiB = Math.max(64, Math.min(512, (int) Math.round(ringSizeMiB)));
        ArcConfig.shadowBarriers = shadowBarriers;
        ArcConfig.carLampBarriers = carLampBarriers;
        ArcConfig.skyCloudBarriers = skyCloudBarriers;
        ArcConfig.worldBarriers = worldBarriers;
        ArcConfig.postBarriers = postBarriers;
    }

    public static void setComputeBarriers(boolean computeBarriers) {
        ArcConfig.computeBarriers = computeBarriers;
    }

    public static void setDisableFrameBetween(boolean disable) {
        ArcConfig.disableFrameBetween = disable;
    }

    public static void setShaders(boolean epipolarFix, boolean tessellationFix, boolean modelSkinFix) {
        ArcConfig.epipolarFix = epipolarFix;
        ArcConfig.tessellationFix = tessellationFix;
        ArcConfig.modelSkinFix = modelSkinFix;
    }

    public static synchronized void setDiagnostics(boolean debugLog, String debugScope, double debugIntervalSec, boolean dumpReport) {
        boolean firstSync = !diagnosticsInitialized;
        diagnosticsInitialized = true;
        boolean prevDebug = ArcConfig.debugLog;
        String prevScope = ArcConfig.debugScope;
        ArcConfig.debugLog = debugLog;
        ArcConfig.debugScope = (debugScope != null && !debugScope.isBlank()) ? debugScope.trim() : "all";
        ArcConfig.debugIntervalSec = Math.max(5, Math.min(60, (int) Math.round(debugIntervalSec)));
        if (firstSync) {
            lastDumpFlag = dumpReport;
            return;
        }
        if (debugLog && (!prevDebug || !ArcConfig.debugScope.equals(prevScope))) {
            ArcDiagnostics.logScopedSummary();
        }
        if (!panelHandlesReports && dumpReport && !lastDumpFlag) {
            ArcDiagnostics.dumpReportToFile();
        }
        lastDumpFlag = dumpReport;
    }

    // Keep polling as a fallback only when there is no Viewpoint change listener.
    public static void setReportListener(boolean registered) {
        panelHandlesReports = registered;
    }

    public static String dumpNow() {
        return Capture.request("panel");
    }

    public static String reportResult() { return Capture.status; }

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
                ArcConfig.enabled, ArcConfig.intelOnly, ArcConfig.frameStreamSync, ArcConfig.failedGroups());
    }

    static boolean hookSeen(long[] hits) {
        return hits[ArcDiagnostics.P_WORLD_FINISH] + hits[ArcDiagnostics.P_FRAMESTREAM_PUT] > hitsBeforeView;
    }

    static String reportStatus(boolean in3D, String conflicts, boolean hookSeen) {
        return reportStatus(ArcCompatibility.status(), in3D, ArcGpu.detected(), FrameStreamSync.layoutKnown(),
                FrameStreamSync.layoutFailed(), conflicts, hookSeen,
                ArcConfig.enabled, ArcConfig.intelOnly, ArcConfig.frameStreamSync, ArcConfig.failedGroups());
    }

    static String reportStatus(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                               boolean layoutKnown, boolean layoutFailed, String conflicts, boolean hookSeen,
                               boolean enabled, boolean intelOnly, boolean frameStreamSync, int failedGroups) {
        return status(build, in3D, gpu, layoutKnown, layoutFailed, conflicts, hookSeen, true,
                enabled, intelOnly, frameStreamSync, failedGroups);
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
        return ver + " · " + shortSha;
    }

    private static String status(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                                 boolean layoutKnown, boolean layoutFailed, String conflicts, boolean hookSeen,
                                 boolean includeConflicts, boolean enabled, boolean intelOnly, boolean frameStreamSync,
                                 int failedGroups) {
        if (!build.supported) return switch (build) {
            case VIEWPOINT_MISSING -> "INACTIVE · Viewpoint not on classpath";
            case VIEWPOINT_UNAVAILABLE -> "INACTIVE · Viewpoint SHA unavailable";
            case VIEWPOINT_UNSUPPORTED -> "INACTIVE · Viewpoint SHA mismatch";
            case VERSION_UNAVAILABLE -> "INACTIVE · PZ version unavailable";
            default -> "INACTIVE · PZ version unsupported";
        };
        if (!enabled) return "INACTIVE · enabled=false";
        if (layoutFailed) return "INACTIVE · FrameStream layout failed";
        if ((failedGroups & (1 << ArcConfig.GRP_FRAMESTREAM)) != 0) return "INACTIVE · FrameStream failed";
        if (failedGroups != 0) return "DEGRADED · " + failedGroupNames(failedGroups) + " barriers failed";
        if (includeConflicts && conflicts != null && !conflicts.isEmpty()) return "CONFLICT · " + conflicts;
        if (intelOnly && gpu != null && gpu.family() == ArcGpu.Family.OTHER) return "BYPASSED (GL) · intelOnly: non-Arc";
        if (!frameStreamSync) return "BYPASSED · FrameStream sync off";
        if (!in3D) return "WAITING 3D";
        if (gpu == null || gpu.family() == ArcGpu.Family.UNKNOWN) return "WAITING 3D · GPU probe";
        if (!layoutKnown) return "WAITING 3D · FrameStream layout";
        if (!hookSeen) return "WAITING 3D · no hook yet";
        if (includeConflicts && conflicts == null) return "WAITING 3D · checking patches";
        if (gpu.family() == ArcGpu.Family.ARC || gpu.family() == ArcGpu.Family.OTHER) return "ACTIVE · " + gpu.statusLabel();
        return "ACTIVE · OK · " + gpu.statusLabel();
    }

    public static String gpuValue(String key) {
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
