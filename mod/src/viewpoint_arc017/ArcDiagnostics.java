package viewpoint_arc017;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Map;
import java.util.StringJoiner;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.lwjgl.opengl.GL32;

public final class ArcDiagnostics {
    public static final String VERSION = "1.1.6";

    // Patch telemetry IDs
    public static final int P_SHADER_EPIPOLAR = 0;
    public static final int P_SHADER_MODEL_SKIN = 1;
    public static final int P_SHADER_VERTEX_GUARD = 2;
    public static final int P_TESS_CTRL = 3;
    public static final int P_TESS_EVAL = 4;
    public static final int P_FRAMESTREAM_GROW = 5;
    public static final int P_FRAMESTREAM_PUT = 6;
    public static final int P_FRAMESTREAM_WRITE = 7;
    public static final int P_FRAMESTREAM_RESERVE_WRAP = 8;
    public static final int P_WORLD_FINISH = 9;
    public static final int P_SHADOW_DRAW = 10;
    public static final int P_CASCADE_COPY = 11;
    public static final int P_SPOT_SHADOWS = 12;
    public static final int P_LAMP_SHADOWS = 13;
    public static final int P_SPOTS_DRAW = 14;
    public static final int P_LAMP_READBACKS = 15;
    public static final int P_LAMP_FIELDS = 16;
    public static final int P_FAR_LAMPS = 17;
    public static final int P_AIR_LUTS_DRAW = 18;
    public static final int P_AIR_LUTS_SKYLIGHT = 19;
    public static final int P_WEATHER_MAP = 20;
    public static final int P_CLOUD_TRACE = 21;
    public static final int P_SKY_CLOUDS = 22;
    public static final int P_FLOOR_BAKER = 23;
    public static final int P_WALL_BAKER = 24;
    public static final int P_WALL_ARRAY = 25;
    public static final int P_MESH_ARENA_GROW = 26;
    public static final int P_MESH_ARENA_RECORDS = 27;
    public static final int P_LOOK_MASKS = 28;
    public static final int P_FAR_RELIEF = 29;
    public static final int P_GRASS_TRAMPLE = 30;
    public static final int P_REFLECTIONS = 31;
    public static final int P_TARGET_OUTLINE = 32;
    public static final int P_PACK_STAGES = 33;
    public static final int P_UPSCALE_RUN = 34;
    public static final int P_UNSUPPORTED_GPU = 35;
    public static final int P_CORPSE_NPE = 36;
    public static final int P_FLOOR_PLAN = 37;
    public static final int P_LAMP_LISTS = 38;
    public static final int P_FRAME_GEN = 39;
    public static final int P_CONTACT_SHADOWS = 40;
    public static final int P_BAKED_POSE_FAR = 41;
    public static final int P_GRASS_PASS = 42;
    // Slot 43 retired: BakedPoseGpu.receive covers the live upload too.
    public static final int P_LIVE_POSE_BLEND = 44;
    public static final int P_BAKED_POSE_RECEIVE = 45;
    public static final int P_BAKED_POSE_EXPAND = 46;
    public static final int P_PARTICLE_CAPSULES = 47;
    public static final int P_PARTICLE_STEP = 48;
    public static final int P_GLASS_WATER = 49;
    public static final int P_SNOW_TRAILS = 50;
    public static final int P_SNOW_BOUNDS = 51;
    public static final int P_SHADER_UPSCALE_GUARD = 52;
    // Counter slot 53 retired; do not renumber the existing BakedPoses counter.
    public static final int P_BAKED_POSES_SKINNED = 54;
    public static final int P_WORLD_BEGIN = 55;
    public static final int P_FRAME_BETWEEN_FRAME = 56;
    public static final int P_FRAME_BETWEEN_TAKEN = 57;
    public static final int P_SHADER_VEHICLE_GLASS_EARLY_Z = 58;
    public static final int P_SHADER_VEHICLE_MATERIAL_OPT = 59;
    public static final int COUNT = 60;

    static final String[] NAMES = {
        "shaders:epipolar", "shaders:model_skin", "shaders:vertex_guard", "shaders:tess_ctrl", "shaders:tess_eval",
        "framestream:grow", "framestream:put", "framestream:write", "framestream:wrap_wait", "framestream:world_finish",
        "shadows:shadow_pass", "shadows:cascade_copy", "shadows:spot_shadows", "shadows:lamp_shadows",
        "lamps:spots_draw", "lamps:readbacks", "lamps:lamp_fields", "lamps:far_lamps",
        "sky:air_luts_draw", "sky:air_luts_skylight", "sky:weather_map", "sky:cloud_trace", "sky:sky_clouds",
        "world:floor_baker", "world:wall_baker", "world:wall_array", "world:mesh_arena_grow", "world:mesh_arena_records",
        "world:look_masks", "world:far_relief", "world:grass_trample",
        "post:reflections_unbind", "post:target_outline", "post:pack_stages", "post:upscale_run",
        "general:suppress_warning", "corpse:null_sprite_guard",
        "world:floor_plan", "lamps:lamp_lists", "post:frame_gen",
        "compute:contact_shadows", "compute:baked_pose_far", "compute:grass_pass",
        null, "compute:live_pose_blend",
        "compute:baked_pose_receive", "compute:baked_pose_expand",
        "compute:particle_capsules", "compute:particle_step", "compute:glass_water",
        "world:snow_trails", "world:snow_bounds", "shaders:upscale_nan_guard", null, "models:baked_poses_guard",
        "render:world_begin", "framebetween:frame", "framebetween:taken",
        "shaders:vehicle_glass_early_z", "shaders:vehicle_material_opt"
    };

    private static final long SPIKE_THRESHOLD_NS = 25_000_000L;
    private static final long LONG_GAP_NS = 2_000_000_000L;

    private static final AtomicLongArray HITS = new AtomicLongArray(COUNT);
    private static final Map<long[], ReportState> FROZEN_STATES = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile long lastLogMs;
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static final AtomicBoolean SUMMARY_PENDING = new AtomicBoolean();
    static final ScheduledThreadPoolExecutor IO = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "Viewpoint-Arc-diagnostics");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String lastPhase = "startup";
    private static volatile long phaseStartedNs;
    private static volatile long waitsStarted;
    private static volatile long waitStartedNs;
    private static volatile long lastWrapWaitNs;
    private static volatile long finishAttempts;
    private static volatile long finishReturns;
    private static volatile long waitsReady;
    private static volatile long waitsTimeout;
    private static volatile long waitsFailed;
    private static volatile long waitsException;
    private static volatile long waitsNoFence;
    private static volatile String lastWait = "none";

    private static FrameIntervals lastWindow;
    static volatile long frameCount;
    private static volatile long longGapCount;
    private static volatile long lastFrameNs;
    private static volatile long frameSpikeCount;
    private static volatile long maxFrameNs;

    private static volatile long wrapCount;
    private static volatile long totalWrapWaitNs;
    private static volatile long maxWrapWaitNs;
    private static volatile long peakFrameBytes;
    private static volatile long peakRingSize;
    record PoolStats(long first, long second, long rotations, long waits, long totalNs, long maxNs) {}
    static volatile PoolStats poolStats = new PoolStats(0, 0, 0, 0, 0, 0);
    static volatile String glassWaterStatus = "SKIPPED";
    private static volatile boolean selfCheckLogged;
    private static final int CHECK_FRAMES = 120;
    private static volatile String missingHooks;
    private static final String FRAME_INACTIVE = "FrameBetween.frame: inactive in current mode";

    private ArcDiagnostics() {}

    static void startWorker() {
        if (!STARTED.compareAndSet(false, true)) return;
        IO.execute(() -> {
            ArcBuildInfo.collect();
            System.out.println("[ArcFrame] build=" + VERSION + " patchSha256=" + ArcBuildInfo.patchSha
                    + " viewpointSha256=" + ArcBuildInfo.viewpointSha);
            GpuTelemetry.checkConflicts();
        });
        IO.scheduleWithFixedDelay(() -> {
            checkRuntimeHooks();
            boolean warmingUp = GpuTelemetry.tick(ArcConfig.debugLog);
            if (warmingUp) {
                lastLogMs = 0;
                return;
            }
            if (!ArcConfig.debugLog) return;
            long now = System.currentTimeMillis();
            if (now - lastLogMs >= (long) ArcConfig.debugIntervalSec * 1000L) {
                lastLogMs = now;
                printSummary();
            }
        }, 1, 1, TimeUnit.SECONDS);
    }

    public static void phase(String phase) {
        if (!ArcCompatibility.supported()) return;
        phaseStartedNs = ArcConfig.debugLog || Capture.captureArmed ? System.nanoTime() : 0L;
        lastPhase = phase;
    }

    public static void beginWrapWait() {
        waitsStarted++;
        waitStartedNs = System.nanoTime();
        lastWait = "client-wait";
        phase("framestream:client-wait");
    }

    public static void beforeFinishFallback() {
        finishAttempts++;
        lastWait += "+glFinish";
        phase("framestream:finish-fallback");
    }

    public static void finishFallbackReturned() {
        finishReturns++;
    }

    public static void waitStatus(int status) {
        if (Capture.captureArmed) Capture.waitResult(status);
        if (status == GL32.GL_ALREADY_SIGNALED || status == GL32.GL_CONDITION_SATISFIED) {
            waitsReady++;
            lastWait = "ready";
        } else if (status == GL32.GL_TIMEOUT_EXPIRED) {
            waitsTimeout++;
            lastWait = "timeout";
        } else {
            waitsFailed++;
            lastWait = "failed";
        }
    }

    public static void waitException() {
        waitsException++;
        lastWait = "exception";
    }

    public static void noWrapFence() {
        waitsNoFence++;
        lastWait = "no-fence";
    }

    private static String waitSummary() {
        return waitSummary(wrapCount);
    }

    private static String waitSummary(long completed) {
        long activeNs = waitStartedNs;
        return "started=" + waitsStarted + ", completed=" + completed
                + ", ready=" + waitsReady + ", timeout=" + waitsTimeout + ", failed=" + waitsFailed
                + ", exceptions=" + waitsException + ", noFence=" + waitsNoFence
                + ", glFinish entered/returned=" + finishAttempts + "/" + finishReturns
                + ", last=" + lastWait + ", last completed wait=" + (completed == 0 ? "none" : ms(lastWrapWaitNs) + " ms")
                + ", pending=" + (activeNs == 0L ? "no" : ms(Math.max(0, System.nanoTime() - activeNs)) + " ms");
    }

    private static String phaseSummary() {
        long start = phaseStartedNs;
        return start == 0 ? lastPhase : lastPhase + " (" + ms(Math.max(0, System.nanoTime() - start)) + " ms ago)";
    }

    public static void hit(int id) {
        if (id < 0 || id >= COUNT) return;
        // Only the GL passes and frame sync have a single render-thread writer.
        if ((id >= P_FRAMESTREAM_GROW && id <= P_UPSCALE_RUN) || (id >= P_FLOOR_PLAN && id <= P_SNOW_BOUNDS)
                || id == P_WORLD_BEGIN) {
            HITS.lazySet(id, HITS.getPlain(id) + 1);
        } else HITS.incrementAndGet(id);
    }

    public static long count(int id) {
        return (id >= 0 && id < COUNT) ? HITS.get(id) : 0L;
    }

    private static boolean frameBetweenExpected() {
        if (ArcCompatibility.status() != ArcCompatibility.Status.CANDIDATE_42_23_0172) return ArcCompatibility.supported();
        try {
            // frame(Z)V publishes !decoupled via this volatile flag. PZ also clears it during Lua reload.
            return !zombie.core.opengl.RenderThread.isWaitForRenderState()
                    && viewpoint.core.View.enabled && !viewpoint.core.View.thirdPerson
                    && !zombie.network.GameClient.client && !zombie.network.GameServer.server
                    && zombie.GameWindow.states.current instanceof zombie.gameStates.IngameState
                    && Boolean.TRUE.equals(FrameFields.get("FrameBetween", "decoupled"));
        } catch (LinkageError | RuntimeException unavailable) {
            return false;
        }
    }

    private record ReportState(
            ArcCompatibility.Status build, String viewpointSha, String fingerprint, ArcGpu.Adapter gpu, boolean probed,
            String vendor, String renderer, String glVersion, String limits,
            int maxFragUnits, int maxCombinedUnits,
            boolean layoutKnown, boolean layoutFailed, boolean addonSyncOk,
            boolean enabled, boolean intelOnly, boolean suppressWarning, boolean corpseNpeFix, boolean toast, boolean telemetry,
            boolean frameStreamSync, boolean frameStreamPutBarrier, int ringSizeMiB, int failedGroups, long frames,
            boolean shadowBarriers, boolean carLampBarriers, boolean skyCloudBarriers,
            boolean worldBarriers, boolean postBarriers, boolean computeBarriers,
            boolean disableFrameBetween, boolean arcSafe, boolean frameExpected,
            boolean epipolarFix, boolean tessellationFix, boolean modelSkinFix,
            boolean debugLog, String debugScope, int debugIntervalSec,
            long completedWaits, long totalWrapWaitNs, long maxWrapWaitNs, String waitSummary,
            PoolStats pool, String rotationEvents, String ownership, String glassWater, String indirect, String vehicle, String clothing,
            ShaderFix.Verification shaders) {
        static ReportState capture() {
            // Read probed first so happens-before with ArcGpu.probeOnGlThread() keeps all GPU metadata consistent.
            boolean probed = ArcGpu.isProbed();
            ArcGpu.Adapter gpu = probed ? ArcGpu.detected() : null;
            String vendor = probed ? ArcGpu.vendor() : "unknown";
            String renderer = probed ? ArcGpu.renderer() : "unknown";
            String glVersion = probed ? ArcGpu.glVersion() : "unknown";
            String limits = probed ? ArcGpu.limits() : "N/A";
            int maxFragUnits = probed ? ArcGpu.maxFragUnits() : -1;
            int maxCombinedUnits = probed ? ArcGpu.maxCombinedUnits() : -1;
            // Read completedWaits before HITS[P_FRAMESTREAM_RESERVE_WRAP] so completedWaits <= count always holds.
            long completedWaits = ArcDiagnostics.wrapCount;
            long totalWait = ArcDiagnostics.totalWrapWaitNs;
            long maxWait = ArcDiagnostics.maxWrapWaitNs;
            String waits = ArcDiagnostics.waitSummary(completedWaits);
            var build = ArcCompatibility.status();
            var shaders = ShaderFix.verification(true);
            return new ReportState(
                    build, ArcBuildInfo.viewpointSha, build == ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED ? ArcBuildInfo.fingerprint : null, gpu, probed,
                    vendor, renderer, glVersion, limits, maxFragUnits, maxCombinedUnits,
                    FrameStreamSync.layoutKnown(), FrameStreamSync.layoutFailed(), ArcBridge.addonSyncOk(),
                    ArcConfig.enabled, ArcConfig.intelOnly, ArcConfig.suppressWarning, ArcConfig.corpseNpeFix,
                    ArcConfig.showStatusToast, GpuTelemetry.enabled(),
                    ArcConfig.frameStreamSync, ArcConfig.frameStreamPutBarrier, ArcConfig.ringSizeMiB, ArcConfig.failedGroups(), frameCount,
                    ArcConfig.shadowBarriers, ArcConfig.carLampBarriers, ArcConfig.skyCloudBarriers,
                    ArcConfig.worldBarriers, ArcConfig.postBarriers, ArcConfig.computeBarriers,
                    ArcConfig.disableFrameBetween, ArcConfig.arcSafe(), frameBetweenExpected(),
                    ArcConfig.epipolarFix, ArcConfig.tessellationFix, ArcConfig.modelSkinFix,
                    ArcConfig.debugLog, ArcConfig.debugScope, ArcConfig.debugIntervalSec,
                    completedWaits, totalWait, maxWait, waits, poolStats, AlchemistFrameStream.events(), ArcBridge.bufferOwnership(),
                    glassWaterStatus, AlchemistIndirect.statusSummary(), ArcBridge.vehicleSource(shaders), ArcBridge.clothingSource(shaders), shaders);
        }

        boolean glActive() {
            return ArcConfig.GL_PLATFORM && enabled && build.supported && (!intelOnly || (gpu != null && gpu.family().isArc()));
        }

        boolean frameStreamActive() {
            return glActive() && frameStreamSync && !layoutFailed && (failedGroups & (1 << ArcConfig.GRP_FRAMESTREAM)) == 0;
        }

        boolean alchemistActive() {
            return build == ArcCompatibility.Status.CANDIDATE_42_23_0172 && glActive()
                    && (ArcConfig.FORCE_ALCHEMIST || (gpu != null && gpu.alchemistFixes()));
        }

        boolean warmingUp(long[] hits) {
            // Either endpoint can survive a partial weave of WorldRenderer.
            return frames < CHECK_FRAMES && hits[P_WORLD_BEGIN] < CHECK_FRAMES;
        }

        boolean frameInactive(long[] hits) {
            return build.supported && !frameExpected && hits[P_FRAME_BETWEEN_FRAME] == 0;
        }

        String missingHooks(long[] hits) {
            if (warmingUp(hits)) return "";
            var missing = new StringJoiner(", ");
            if (glActive()) {
                if (hits[P_WORLD_BEGIN] == 0) missing.add("WorldRenderer.begin");
                if (frames == 0) missing.add("WorldRenderer.finish");
                if (frameStreamActive()) {
                    if (frames > 0 && hits[P_WORLD_FINISH] == 0) missing.add("FrameStreamSync.frameEnded");
                    if (frameStreamPutBarrier && hits[P_FRAMESTREAM_PUT] == 0) missing.add("FrameStream.put");
                }
                if (shadowBarriers && unseen(hits, ArcConfig.GRP_SHADOWS, "shadows:")) missing.add("Shadows");
                if (worldBarriers && unseen(hits, ArcConfig.GRP_WORLD, "world:")) missing.add("World");
                if (computeBarriers && unseen(hits, ArcConfig.GRP_COMPUTE, "compute:")) missing.add("Compute");
            }
            if (arcSafe || (disableFrameBetween && glActive())) {
                // FP.ahead renders loading frames without frame(); taken() still runs on state acquisition.
                if (frameExpected && hits[P_FRAME_BETWEEN_FRAME] == 0) missing.add("FrameBetween.frame");
                if (hits[P_FRAME_BETWEEN_TAKEN] == 0) missing.add("FrameBetween.taken");
            }
            return missing.toString();
        }

        private boolean unseen(long[] hits, int group, String prefix) {
            if ((failedGroups & (1 << group)) != 0) return false;
            for (int i = 0; i < COUNT; i++) {
                if (hits[i] != 0 && NAMES[i] != null && NAMES[i].startsWith(prefix)) return false;
            }
            return true;
        }

        String compatibilityDescription() {
            return (build.supported ? "compatible: " : "inactive: ") + build.detail;
        }
    }

    private static long[] readHits() {
        long[] hits = new long[COUNT];
        for (int i = 0; i < COUNT; i++) hits[i] = HITS.get(i);
        return hits;
    }

    static long[] snapshotHits() {
        ReportState state = ReportState.capture();
        long[] hits = readHits();
        FROZEN_STATES.put(hits, state);
        return hits;
    }

    static String missingHooks() { return missingHooks == null ? "" : missingHooks; }

    private static String hookWarning(String missing) {
        return "WARNING: 0 hits: " + missing + "; check ZombieBuddy weaving and skipped passes (e.g. Iris)";
    }

    static void checkRuntimeHooks() {
        if (frameCount < CHECK_FRAMES && count(P_WORLD_BEGIN) < CHECK_FRAMES) return;
        ReportState state = ReportState.capture();
        long[] hits = readHits();
        String missing = state.missingHooks(hits);
        if (missing.equals(missingHooks)) return;
        missingHooks = missing;
        if (!missing.isEmpty()) System.out.println("[ArcFrame] Runtime hook check: " + hookWarning(missing));
        else if (state.glActive() || state.arcSafe) System.out.println("[ArcFrame] Runtime hook check: OK"
                + (state.frameInactive(hits) ? "; " + FRAME_INACTIVE : ""));
    }

    private static ReportState takeFrozenState(long[] hits) {
        ReportState state = hits == null ? null : FROZEN_STATES.remove(hits);
        return state != null ? state : ReportState.capture();
    }

    public static void recordWrapWait(long elapsedNs) {
        wrapCount++;
        lastWrapWaitNs = elapsedNs;
        waitStartedNs = 0L;
        totalWrapWaitNs += elapsedNs;
        if (elapsedNs > maxWrapWaitNs) {
            maxWrapWaitNs = elapsedNs;
        }
    }

    static long[] streamCounters(long wraps) {
        return new long[]{wraps, waitsStarted, waitsException, waitsNoFence,
                finishAttempts, finishReturns, totalWrapWaitNs};
    }

    public static void recordRingUsage(long frameBytes, long ringSize) {
        if (frameBytes > peakFrameBytes) {
            peakFrameBytes = frameBytes;
        }
        if (ringSize > peakRingSize) {
            peakRingSize = ringSize;
        }
    }

    public static void logStartupSelfCheckOnce(boolean frameStreamOk, boolean frameBetweenBlocked) {
        if (selfCheckLogged) {
            return;
        }
        selfCheckLogged = true;
        IO.execute(() -> System.out.println("[ArcFrame] Self-check v" + VERSION
                + ": active=" + ArcConfig.glActiveSnapshot()
                + " | GPU=" + ArcGpu.renderer() + " | family=" + ArcGpu.family()
                + " | other patches=" + GpuTelemetry.checkConflicts()
                + (ArcConfig.alchemistPingPongActive()
                        ? " | ring=Alchemist ping-pong" : " | ring=" + ArcConfig.ringSizeMiB + "MiB (3-fence)")
                + " | FrameStream=" + (frameStreamOk ? "OK" : "FAIL")
                + " | frameStreamPutBarrier=" + ArcConfig.frameStreamPutBarrier
                + " | AddonSync=" + (ArcBridge.addonSyncOk() ? "OK" : "WAIT")
                + " | FrameBetween guard=" + frameBetweenBlocked + " | ArcSafe=" + ArcConfig.arcSafe()));
    }

    public static void onFrameEnd() {
        onFrameEnd(false);
    }

    public static void onFrameEnd(boolean excludeInterval) {
        recordFrameEnd(System.nanoTime(), excludeInterval);
    }

    static void recordFrameEnd(long nowNs) {
        recordFrameEnd(nowNs, false);
    }

    static void recordFrameEnd(long nowNs, boolean excludeInterval) {
        long prev = lastFrameNs;
        lastFrameNs = nowNs;
        frameCount++;
        var window = ArcConfig.indirect.intervals;
        boolean switched = window != lastWindow;
        lastWindow = window;
        if (switched || excludeInterval || prev == 0L) return;
        long dt = nowNs - prev;
        if (dt <= 0) return;
        window.add(dt);
        if (dt > SPIKE_THRESHOLD_NS) frameSpikeCount++;
        if (dt >= LONG_GAP_NS) longGapCount++;
        if (dt > maxFrameNs) maxFrameNs = dt;
    }

    private static String progressSummary() {
        long ended = lastFrameNs;
        return ended == 0L ? "no completed world frame"
                : ms(Math.max(0, System.nanoTime() - ended)) + " ms since last completion";
    }

    private static String intervalSummary() {
        var selection = ArcConfig.indirect;
        FrameIntervals.Stats stats = selection.intervals.snapshot();
        String window = FrameIntervals.label(selection.label(), stats == null ? -1 : stats.size());
        if (stats == null) return window + " (busy window; next snapshot will retry)";
        if (stats.size() == 0) return window + " (need two completed world frames)";
        return window + ", p95=" + ms(stats.p95Ns()) + " ms"
                + ", p99=" + ms(stats.p99Ns()) + " ms, window max=" + ms(stats.maxNs()) + " ms";
    }

    private static boolean matchesScope(String name, String scope) {
        if (scope == null || scope.isEmpty() || "all".equalsIgnoreCase(scope)) {
            return true;
        }
        return name.startsWith(scope.toLowerCase() + ":");
    }

    private static String ms(long ns) {
        return String.format(java.util.Locale.ROOT, "%.2f", ns / 1_000_000.0);
    }

    private static String mib(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0));
    }

    public static void logScopedSummary() {
        if (SUMMARY_PENDING.compareAndSet(false, true)) IO.execute(() -> {
            try { lastLogMs = System.currentTimeMillis(); printSummary(); }
            finally { SUMMARY_PENDING.set(false); }
        });
    }

    private static void printSummary() {
        String scope = ArcConfig.debugScope;
        StringBuilder sb = new StringBuilder();
        sb.append("[ArcFrame][DEBUG] v").append(VERSION)
          .append(" active=").append(ArcConfig.glActiveSnapshot())
          .append(" GPU=[").append(ArcGpu.renderer()).append(" | ").append(ArcGpu.family()).append(" | ")
          .append(GpuTelemetry.snapshot(System.nanoTime()).summary()).append(']')
          .append(" scope=").append(scope)
          .append(" phase=").append(phaseSummary())
          .append(" progress=").append(progressSummary())
          .append(" cpuInterval[").append(intervalSummary()).append(']')
          .append(" wait=[").append(waitSummary()).append(']');
        sb.append(" wraps=").append(HITS.get(P_FRAMESTREAM_RESERVE_WRAP))
          .append("(completed=").append(wrapCount)
          .append(",max=").append(ms(maxWrapWaitNs)).append("ms)")
          .append(" peakFrame=").append(mib(peakFrameBytes)).append('/').append(mib(peakRingSize)).append("MiB")
          .append(" spikes>25ms=").append(frameSpikeCount)
          .append(" completedGaps>=2s=").append(longGapCount)
          .append("(max=").append(ms(maxFrameNs)).append("ms)")
          .append(" |");
        for (int i = 0; i < COUNT; i++) {
            if (NAMES[i] == null || !matchesScope(NAMES[i], scope)) {
                continue;
            }
            long c = HITS.get(i);
            if (c > 0 || !"all".equalsIgnoreCase(scope)) {
                sb.append(' ').append(NAMES[i]).append('=').append(c);
            }
        }
        if (ArcConfig.alchemistActive()) {
            var selection = ArcConfig.indirect;
            int disabled = selection.disabledSites;
            PoolStats pool = poolStats;
            sb.append(" | alchemistIndirect=").append(selection.mode).append(" rot=").append(pool.rotations)
              .append(" waitMax=").append(ms(pool.maxNs)).append("ms");
            if (disabled != 0) sb.append(" disabled=").append(AlchemistIndirect.disabledNames(disabled));
        }
        System.out.println(sb.toString());
    }

    public static String dumpReportToFile() {
        return Capture.request("poll");
    }

    // Inspect only the cached Java state. ImGui.getCurrentContext() overwrites the shared wrapper.
    private static String imGuiState() {
        if (ArcCompatibility.status() != ArcCompatibility.Status.CANDIDATE_42_23_0172) return "unavailable (unchecked ABI)";
        try {
            Class<?> type = Class.forName("viewpoint.platform.ImGuiFrame", false, Main.class.getClassLoader());
            var failed = type.getDeclaredField("failed");
            var context = type.getDeclaredField("context");
            failed.setAccessible(true);
            context.setAccessible(true);
            Object saved = context.get(null);
            String state = saved == null ? "no saved context" : "saved pointer "
                    + (saved.getClass().getField("ptr").getLong(saved) == 0 ? "zero" : "nonzero");
            return "failed=" + failed.getBoolean(null) + "; " + state + "; native context unverified";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return "unavailable";
        }
    }

    private static void writeGpuReport(PrintWriter w, Capture request, ReportState state, long now, GpuTelemetry.Snapshot sample) {
        var gpu = state.gpu;
        String conflicts = GpuTelemetry.scanConflicts();
        w.println("[GPU / Driver]");
        w.println("GL_VENDOR: " + safe(state.vendor));
        w.println("GL_RENDERER: " + safe(state.renderer));
        w.println("GL_VERSION: " + safe(state.glVersion));
        w.println("Driver build: " + ArcBuildInfo.driverBuild(state.glVersion));
        w.println("Intel OpenGL ICD: " + (state.probed ? ArcGpu.icd() : "n/a"));
        w.println("Model: " + (gpu == null || gpu.model().isEmpty() ? "unknown" : gpu.model()));
        w.println("Series: " + (gpu == null ? "unknown" : gpu.family().label));
        String missing = state.missingHooks(request.hits);
        w.println("ArcFrame: " + ArcBridge.reportStatus(state.build, request.in3D, state.gpu, state.layoutKnown,
                state.layoutFailed, conflicts, request.hookSeen, state.enabled, state.intelOnly, state.frameStreamSync,
                state.failedGroups, missing));
        w.println("Runtime hook check: " + (!state.glActive() && !state.arcSafe ? "inactive"
                : state.warmingUp(request.hits) ? "pending (need " + CHECK_FRAMES + " world frames)"
                : missing.isEmpty() ? "OK (active groups)" : hookWarning(missing)));
        if (state.frameInactive(request.hits)) w.println(FRAME_INACTIVE);
        w.println("ArcFrame hits (session): world_finish=" + request.hits[P_WORLD_FINISH] + "; framestream:put=" + request.hits[P_FRAMESTREAM_PUT]);
        if (conflicts == null) w.println("Other patches on classpath: check unavailable");
        else if (conflicts.isEmpty()) w.println("Other patches on classpath: None detected (ArcPatch, StreamFix, ArsOpenGLFix only; other patches may be present)");
        else {
            w.println("Other patches on classpath (class resources only; hook execution unverified):");
            if (conflicts.contains("ArcPatch")) w.println("  ArcPatch: viewpoint_arcpatch.Main");
            if (conflicts.contains("StreamFix")) w.println("  StreamFix: arc_a750_stream.Main");
            if (conflicts.contains("ArsOpenGLFix")) w.println("  ArsOpenGLFix: ars.opengl.fix.OpenGLFix");
        }
        GpuTelemetry.writeReport(w, now, sample);
        w.println();
    }

    static void writeReport(Capture request, String result, String reason, FrameSnapshot frame) {
        String stage = "prepare";
        Path temp = null;
        Path saved = null;
        String message;
        try {
            ReportState state = takeFrozenState(request.hits);
            if (!STARTED.get()) ArcBuildInfo.collect();
            Path dir = ArcConfig.cacheDir().toPath().toAbsolutePath().normalize();
            temp = Files.createTempFile(dir, "viewpoint-arc-report-", ".tmp");
            Path out = temp.resolveSibling(temp.getFileName().toString().replace(".tmp", ".txt"));
            stage = "write";
            var text = new java.io.StringWriter();
            try (PrintWriter w = new PrintWriter(text)) {
            w.println("=== ArcFrame GPU Diagnostics Report ===");
            w.println("Mod Version: " + VERSION);
            w.println("Scopes: captured frame (begin..finish), session counters (since startup), latest profiler interval (sampled separately).");
            w.println("Compatibility: " + state.compatibilityDescription());
            w.println("Load order: " + ArcCompatibility.loadOrder());
            w.println("Viewpoint ImGui (Java snapshot): " + imGuiState());
            w.println("Patch JAR SHA-256: " + ArcBuildInfo.patchSha);
            w.println("Viewpoint JAR SHA-256: " + (state.build == ArcCompatibility.Status.BASELINE_42_22 ? ArcBuildInfo.viewpointSha : state.viewpointSha));
            if (state.fingerprint != null) w.println("Viewpoint build: " + state.fingerprint);
            w.println("Timestamp:   " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            w.println("OS / Java:   " + safe(System.getProperty("os.name")) + " / Java " + Runtime.version().feature());
            w.println();
            long now = System.nanoTime();
            var sample = GpuTelemetry.snapshot(now);
            writeGpuReport(w, request, state, now, sample);
            request.print(w, result, reason, frame);
            state.shaders.print(w);
            GpuTelemetry.memoryReport(w, now, sample, frame == null ? "unavailable (no frame)" : frame.compression);
            Object generation = frame == null ? null : frame.frameGeneration;
            if (generation == null && state.build == ArcCompatibility.Status.CANDIDATE_42_23_0172)
                generation = FrameFields.call(FrameFields.liveSetting("graphics.frameGeneration"), "get");
            w.println("Arc Safe / FG: " + ArcBridge.fgStatus(sample.total(), state.arcSafe, generation));
            w.println("[GPU]");
            w.println("Probed:          " + state.probed);
            w.println("Capabilities:    " + state.limits);
            w.println("Texture Units:   " + (state.maxFragUnits < 0 ? "N/A" : "frag=" + state.maxFragUnits + ", combined=" + state.maxCombinedUnits));
            w.println("Intel Arc Match: " + (state.probed && state.gpu != null ? state.gpu.family().isArc() : "N/A"));
            w.println("GL Sync Active:  " + state.frameStreamActive() + " (FrameStream gate only)");
            w.println("Failed GL groups (session): " + ArcBridge.failedGroupNames(state.failedGroups));
            w.println("GL errors: no continuous polling; manual probes consume error flags (cannot restore)");
            w.println("Capacity: DXGI. Peaks cover sampled periods only. N/A means no valid counter.");
            w.println();
            boolean pingPong = state.alchemistActive() && ArcConfig.alchemistPingPong && !state.layoutFailed;
            PoolStats pool = state.pool;
            w.println("[Alchemist Path]");
            w.println("Scope: session counters");
            w.println("active=" + state.alchemistActive() + ", forced=" + ArcConfig.FORCE_ALCHEMIST);
            w.println(state.indirect);
            if (state.alchemistActive()) w.println("Dedicated BO: " + ArcSetting.BO_WARNING);
            w.println("Buffer ownership: " + state.ownership);
            w.println("alchemistVehicleShader " + state.vehicle);
            w.println("pingPong=" + pingPong + ", slotsMiB=" + mib(pool.first) + "/" + mib(pool.second)
                    + ", rotations=" + pool.rotations + ", waits=" + pool.waits
                    + ", totalWait=" + ms(pool.totalNs) + " ms, maxWait=" + ms(pool.maxNs) + " ms");
            w.println("glass_water.comp=" + state.glassWater + " (source only, session)");
            w.println(state.rotationEvents);
            w.println();
            // Read the cached Viewpoint sample only on the report IO worker.
            if (state.build == ArcCompatibility.Status.CANDIDATE_42_23_0172) {
                var sb = new StringBuilder();
                ViewpointProfilerBridge.appendSection(sb);
                sb.toString().lines().forEach(w::println);
                if (frame != null && frame.lamps != null) frame.lamps.lines().forEach(w::println);
                else w.println("Captured lamp counts: unavailable");
            } else {
                w.println("[Viewpoint GPU Parts]");
                w.println("Status: unavailable (unchecked ABI)");
            }
            w.println();
            w.println("[Telemetry]");
            w.println("Frames Observed: " + state.frames);
            w.println("CPU world-frame intervals: " + intervalSummary());
            w.println("Completed gaps >=2s: " + longGapCount);
            w.println("Completed spikes >25ms: count=" + frameSpikeCount + ", session max=" + ms(maxFrameNs) + " ms");
            w.println("Progress:        " + progressSummary());
            w.println("Intervals include scheduling, pauses and waits; they are not GPU time.");
            w.println("A hard lock may prevent any final sample, report, or log write.");
            long wraps = request.hits != null ? request.hits[P_FRAMESTREAM_RESERVE_WRAP] : HITS.get(P_FRAMESTREAM_RESERVE_WRAP);
            w.println("Ring Wraps:      count=" + wraps + ", completedWaits=" + state.completedWaits + ", totalWait=" + ms(state.totalWrapWaitNs)
                    + " ms, maxWait=" + ms(state.maxWrapWaitNs) + " ms");
            w.println("Peak FrameBytes: " + mib(peakFrameBytes) + " MiB / ring " + mib(peakRingSize) + " MiB");
            w.println("Last phase:      " + phaseSummary());
            w.println("Wrap wait results: " + state.waitSummary);
            w.println("Reflection OK:   FrameStream=" + state.layoutKnown
                    + ", AddonSync=" + state.addonSyncOk);
            w.println();
            w.println("[Settings profile]");
            w.println(ArcSetting.report(state.gpu, state.glActive()));
            w.println();
            w.println("[Active Settings]");
            w.println("enabled=" + state.enabled + ", intelOnly=" + state.intelOnly
                    + ", suppressWarning=" + state.suppressWarning + ", corpseNpeFix=" + state.corpseNpeFix);
            w.println("showStatusToast=" + state.toast + ", fullGpuTelemetry=" + state.telemetry);
            w.println("alchemistPingPong=" + ArcConfig.alchemistPingPong + ", alchemistGlassWaterGuard=" + ArcConfig.alchemistGlassWaterGuard);
            w.println("frameStreamSync=" + state.frameStreamSync + (pingPong ? " (two fenced slots)"
                    : " (ringSizeMiB=" + state.ringSizeMiB + ", 3-fence)"));
            w.println("frameStreamPutBarrier=" + state.frameStreamPutBarrier + " (0x2049)");
            w.println("shadowBarriers=" + state.shadowBarriers + ", carLampBarriers=" + state.carLampBarriers
                    + ", skyCloudBarriers=" + state.skyCloudBarriers);
            w.println("worldBarriers=" + state.worldBarriers + ", postBarriers=" + state.postBarriers
                    + ", computeBarriers=" + state.computeBarriers
                    + ", disableFrameBetween=" + state.disableFrameBetween + ", ArcSafe=" + state.arcSafe);
            w.println("shaders: epipolarFix=" + state.epipolarFix + ", tessellationFix=" + state.tessellationFix
                    + ", modelSkinFix=" + state.modelSkinFix);
            w.println("skipInvisibleLayers " + state.clothing);
            w.println("Observed = shader source read for the active pack generation; GPU execution unverified.");
            w.println("debugLog=" + state.debugLog + ", debugScope=" + ArcConfig.scope(state.debugScope)
                    + ", debugIntervalSec=" + state.debugIntervalSec);
            w.println();
            w.println("[Per-Patch Hit Counters]");
            for (int i = 0; i < COUNT; i++) {
                if (NAMES[i] != null) w.printf("  %-28s : %d%n", NAMES[i], request.hits[i]);
            }
            }
            byte[] data = text.toString().getBytes(StandardCharsets.UTF_8);
            Files.write(temp, data);
            stage = "verify";
            if (data.length == 0 || !java.util.Arrays.equals(data, Files.readAllBytes(temp))) throw new java.io.IOException();
            stage = "publish";
            Files.move(temp, out); // sibling, no replace (even in the event of a name collision)
            temp = null;
            saved = out;
            message = "saved capture=" + result;
        } catch (Throwable failure) {
            String code = failure instanceof java.nio.file.AccessDeniedException || failure instanceof SecurityException ? "access_denied"
                    : failure instanceof java.nio.file.NoSuchFileException ? "missing_directory"
                    : failure instanceof java.nio.file.FileAlreadyExistsException ? "name_collision"
                    : failure instanceof java.io.IOException ? "io_error" : "report_unavailable";
            message = "failed stage=" + stage + " reason=" + code;
        } finally {
            if (temp != null) try { Files.deleteIfExists(temp); } catch (Exception ignored) {}
        }
        request.published(message, saved);
    }

    static String safe(String value) {
        if (value == null || value.length() > 120 || value.isBlank()) return "unavailable";
        String text = value.replace("\u00ae", "(R)").replace("\u2122", "(TM)");
        if (text.contains("../") || text.contains("//") || text.matches(".*(?:^|[ :(,])/\\S.*")) return "unavailable";
        return text.length() <= 120 && text.matches("[a-zA-Z0-9 .()+,_/:-]+") ? text : "unavailable";
    }
}
