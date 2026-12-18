package viewpoint_arc017;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ConcurrentModificationException;
import java.util.Locale;
import me.zed_0xff.zombie_buddy.Exposer;

@Exposer.LuaClass(name = "ArcB580Bridge")
public final class ArcBridge {
    private static final String ADDON_ID = "intel-arc-fix";
    private static final long ADDON_POLL_MS = 250L;

    private static volatile boolean diagnosticsInitialized;
    private static volatile boolean lastDumpFlag;
    private static volatile boolean panelHandlesReports;

    private static volatile boolean addonLookupDone;
    private static volatile boolean addonLookupFailed;
    private static volatile Method mAddonCurrent;
    private static volatile Method mAddonSetting;
    private static volatile boolean addonLinked;
    private static volatile long lastAddonPollMs;
    private static volatile long hitsBeforeView;

    private ArcBridge() {}

    /**
     * Reads Viewpoint Addon settings directly from Viewpoint's SettingsHub in Java.
     * Works in multiplayer (where client-only Lua is unloaded by the server), singleplayer, and menu.
     */
    public static void pollAddonSettings() {
        if (!ArcCompatibility.supported()) return;
        long now = System.currentTimeMillis();
        if (lastAddonPollMs != 0L && (now - lastAddonPollMs) < ADDON_POLL_MS) {
            return;
        }
        lastAddonPollMs = now;
        if (!ensureAddonMethods()) {
            return;
        }
        try {
            Object sys = mAddonCurrent.invoke(null);
            if (sys == null) {
                return;
            }
            Object enabledVal = mAddonSetting.invoke(sys, ADDON_ID, "enabled");
            if (enabledVal == null) {
                return;
            }
            boolean enabled = asBool(enabledVal, ArcConfig.enabled);
            boolean intelOnly = asBool(mAddonSetting.invoke(sys, ADDON_ID, "intelOnly"), ArcConfig.intelOnly);
            boolean suppressWarning = asBool(mAddonSetting.invoke(sys, ADDON_ID, "suppressWarning"), ArcConfig.suppressWarning);
            boolean corpseNpeFix = asBool(mAddonSetting.invoke(sys, ADDON_ID, "corpseNpeFix"), ArcConfig.corpseNpeFix);
            boolean frameStreamSync = asBool(mAddonSetting.invoke(sys, ADDON_ID, "frameStreamSync"), ArcConfig.frameStreamSync);
            double ringSizeMiB = asDouble(mAddonSetting.invoke(sys, ADDON_ID, "ringSizeMiB"), ArcConfig.ringSizeMiB);
            boolean shadowBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "shadowBarriers"), ArcConfig.shadowBarriers);
            boolean carLampBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "carLampBarriers"), ArcConfig.carLampBarriers);
            boolean skyCloudBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "skyCloudBarriers"), ArcConfig.skyCloudBarriers);
            boolean worldBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "worldBarriers"), ArcConfig.worldBarriers);
            boolean postBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "postBarriers"), ArcConfig.postBarriers);
            boolean computeBarriers = asBool(mAddonSetting.invoke(sys, ADDON_ID, "computeBarriers"), ArcConfig.computeBarriers);
            boolean disableFrameBetween = asBool(mAddonSetting.invoke(sys, ADDON_ID, "disableFrameBetween"), ArcConfig.disableFrameBetween);
            boolean epipolarFix = asBool(mAddonSetting.invoke(sys, ADDON_ID, "epipolarFix"), ArcConfig.epipolarFix);
            boolean tessellationFix = asBool(mAddonSetting.invoke(sys, ADDON_ID, "tessellationFix"), ArcConfig.tessellationFix);
            boolean modelSkinFix = asBool(mAddonSetting.invoke(sys, ADDON_ID, "modelSkinFix"), ArcConfig.modelSkinFix);
            Object scopeObj = mAddonSetting.invoke(sys, ADDON_ID, "debugScope");
            boolean debugLog = asBool(mAddonSetting.invoke(sys, ADDON_ID, "debugLog"), ArcConfig.debugLog);
            String debugScope = scopeObj != null ? scopeObj.toString() : ArcConfig.debugScope;
            double debugIntervalSec = asDouble(mAddonSetting.invoke(sys, ADDON_ID, "debugIntervalSec"), ArcConfig.debugIntervalSec);
            boolean dumpReport = asBool(mAddonSetting.invoke(sys, ADDON_ID, "dumpReport"), lastDumpFlag);

            if (!addonLinked) {
                addonLinked = true;
                System.out.println("[Viewpoint ArcB580] Linked to Viewpoint AddonSystem directly (live MP+SP sync active)");
            }
            setGeneral(enabled, intelOnly, suppressWarning, corpseNpeFix);
            setBarriers(frameStreamSync, ringSizeMiB, shadowBarriers, carLampBarriers,
                    skyCloudBarriers, worldBarriers, postBarriers);
            setComputeBarriers(computeBarriers);
            setDisableFrameBetween(disableFrameBetween);
            setShaders(epipolarFix, tessellationFix, modelSkinFix);
            setDiagnostics(debugLog, debugScope, debugIntervalSec, dumpReport);
        } catch (Throwable t) {
            if (isConcurrentModification(t)) {
                return;
            }
            addonLookupFailed = true;
            System.out.println("[Viewpoint ArcB580] Direct AddonSystem sync disabled: " + t);
        }
    }

    private static boolean isConcurrentModification(Throwable t) {
        for (int depth = 0; t != null && depth < 8; depth++, t = t.getCause()) {
            if (t instanceof ConcurrentModificationException) {
                return true;
            }
        }
        return false;
    }

    private static boolean ensureAddonMethods() {
        if (addonLookupDone) {
            return !addonLookupFailed;
        }
        addonLookupDone = true;
        try {
            Class<?> sysCls = Class.forName("viewpoint.addons.AddonSystem");
            mAddonCurrent = sysCls.getMethod("current");
            mAddonSetting = sysCls.getMethod("setting", String.class, String.class);
            return true;
        } catch (Throwable t) {
            addonLookupFailed = true;
            System.out.println("[Viewpoint ArcB580] AddonSystem reflection unavailable: " + t);
            return false;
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

    static String status(ArcCompatibility.Status build, boolean in3D, ArcGpu.Adapter gpu,
                         boolean layoutKnown, boolean layoutFailed, String conflicts) {
        long hits = ArcDiagnostics.count(ArcDiagnostics.P_WORLD_FINISH) + ArcDiagnostics.count(ArcDiagnostics.P_FRAMESTREAM_PUT);
        if (build.supported && (!in3D || !ArcConfig.enabled || !ArcConfig.frameStreamSync)) hitsBeforeView = hits;
        return status(build, in3D, gpu, layoutKnown, layoutFailed, conflicts, hits > hitsBeforeView, false);
    }

    static boolean hookSeen(long[] hits) {
        return hits[ArcDiagnostics.P_WORLD_FINISH] + hits[ArcDiagnostics.P_FRAMESTREAM_PUT] > hitsBeforeView;
    }

    static String reportStatus(boolean in3D, String conflicts, boolean hookSeen) {
        return status(ArcCompatibility.status(), in3D, ArcGpu.detected(), FrameStreamSync.layoutKnown(),
                FrameStreamSync.layoutFailed(), conflicts, hookSeen, true);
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
                                 boolean includeConflicts) {
        if (!build.supported) return switch (build) {
            case VIEWPOINT_MISSING -> "INACTIVE · Viewpoint not on classpath";
            case VIEWPOINT_UNAVAILABLE -> "INACTIVE · Viewpoint SHA unavailable";
            case VIEWPOINT_UNSUPPORTED -> "INACTIVE · Viewpoint SHA mismatch";
            case VERSION_UNAVAILABLE -> "INACTIVE · PZ version unavailable";
            default -> "INACTIVE · PZ version unsupported";
        };
        if (!ArcConfig.enabled) return "INACTIVE · enabled=false";
        if (layoutFailed) return "INACTIVE · FrameStream layout failed";
        if (includeConflicts && conflicts != null && !conflicts.isEmpty()) return "CONFLICT · " + conflicts;
        if (ArcConfig.intelOnly && gpu != null && gpu.family() == ArcGpu.Family.OTHER) return "BYPASSED · intelOnly: non-Arc";
        if (!ArcConfig.frameStreamSync) return "BYPASSED · FrameStream sync off";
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
