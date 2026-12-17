package viewpoint_arc017;

import java.nio.file.Files;
import java.nio.file.Path;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.lwjgl.opengl.GL32;

public final class ArcDiagnostics {
    public static final String VERSION = "1.0.0";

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
    public static final int P_LIVE_POSE_RECEIVE = 43;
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
    public static final int COUNT = 55;

    private static final String[] NAMES = {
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
        "compute:live_pose_receive", "compute:live_pose_blend",
        "compute:baked_pose_receive", "compute:baked_pose_expand",
        "compute:particle_capsules", "compute:particle_step", "compute:glass_water",
        "world:snow_trails", "world:snow_bounds", "shaders:upscale_nan_guard", null, "models:baked_poses_guard"
    };

    private static final long SPIKE_THRESHOLD_NS = 25_000_000L;
    private static final long LONG_GAP_NS = 2_000_000_000L;

    private static final AtomicLongArray HITS = new AtomicLongArray(COUNT);
    private static volatile long lastLogMs;
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static final AtomicBoolean SUMMARY_PENDING = new AtomicBoolean();
    private static final AtomicBoolean DUMP_PENDING = new AtomicBoolean();
    private static final ScheduledThreadPoolExecutor IO = new ScheduledThreadPoolExecutor(1, task -> {
        Thread thread = new Thread(task, "Viewpoint-Arc-diagnostics");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String lastPhase = "startup";
    private static volatile long phaseStartedNs = System.nanoTime();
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

    private static final FrameIntervals INTERVALS = new FrameIntervals();
    private static volatile long frameCount;
    private static volatile long longGapCount;
    private static volatile long lastFrameNs;
    private static volatile long frameSpikeCount;
    private static volatile long maxFrameNs;

    private static volatile long wrapCount;
    private static volatile long totalWrapWaitNs;
    private static volatile long maxWrapWaitNs;
    private static volatile long peakFrameBytes;
    private static volatile long peakRingSize;
    private static volatile boolean selfCheckLogged;

    private ArcDiagnostics() {}

    static void startWorker() {
        if (!STARTED.compareAndSet(false, true)) return;
        IO.execute(() -> {
            ArcBuildInfo.collect();
            System.out.println("[Viewpoint ArcB580] build=" + VERSION + " patchSha256=" + ArcBuildInfo.patchSha
                    + " viewpointSha256=" + ArcBuildInfo.viewpointSha);
        });
        IO.scheduleWithFixedDelay(() -> {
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
        phaseStartedNs = System.nanoTime();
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

    private static boolean glActiveSnapshot() {
        return ArcConfig.isEnabled() && (!ArcConfig.intelOnly || (ArcGpu.isProbed() && ArcGpu.isIntelArc()));
    }

    private static String waitSummary() {
        long activeNs = waitStartedNs;
        return "started=" + waitsStarted + ", completed=" + wrapCount
                + ", ready=" + waitsReady + ", timeout=" + waitsTimeout + ", failed=" + waitsFailed
                + ", exceptions=" + waitsException + ", noFence=" + waitsNoFence
                + ", glFinish entered/returned=" + finishAttempts + "/" + finishReturns
                + ", last=" + lastWait + ", last completed wait=" + (wrapCount == 0 ? "none" : ms(lastWrapWaitNs) + " ms")
                + ", pending=" + (activeNs == 0L ? "no" : ms(Math.max(0, System.nanoTime() - activeNs)) + " ms");
    }

    private static String phaseSummary() {
        return lastPhase + " (" + ms(Math.max(0, System.nanoTime() - phaseStartedNs)) + " ms ago)";
    }

    public static void hit(int id) {
        if (id >= 0 && id < COUNT) {
            HITS.incrementAndGet(id);
        }
    }

    public static long count(int id) {
        return (id >= 0 && id < COUNT) ? HITS.get(id) : 0L;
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
        IO.execute(() -> System.out.println("[Viewpoint ArcB580] Self-check v" + VERSION
                + ": active=" + glActiveSnapshot()
                + " | ring=" + ArcConfig.ringSizeMiB + "MiB (3-fence)"
                + " | FrameStream=" + (frameStreamOk ? "OK" : "FAIL")
                + " | AddonSync=" + (ArcBridge.addonSyncOk() ? "OK" : "WAIT")
                + " | FrameBetween guard=" + frameBetweenBlocked + " | ArcSafe=" + ArcConfig.arcSafe()));
    }

    public static void onFrameEnd() {
        recordFrameEnd(System.nanoTime());
    }

    static void recordFrameEnd(long nowNs) {
        long prev = lastFrameNs;
        lastFrameNs = nowNs;
        frameCount++;
        if (prev == 0L) return;
        long dt = nowNs - prev;
        if (dt <= 0) return;
        INTERVALS.add(dt);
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
        FrameIntervals.Stats stats = INTERVALS.snapshot();
        if (stats == null) return "busy window; next snapshot will retry";
        if (stats.size() == 0) return "n=0 (need two completed world frames)";
        return "n=" + stats.size() + "/" + FrameIntervals.CAPACITY + ", p95=" + ms(stats.p95Ns()) + " ms"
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
        sb.append("[Viewpoint ArcB580][DEBUG] v").append(VERSION)
          .append(" active=").append(glActiveSnapshot())
          .append(" scope=").append(scope)
          .append(" phase=").append(phaseSummary())
          .append(" progress=").append(progressSummary())
          .append(" cpuInterval[").append(intervalSummary()).append(']')
          .append(" wait=[").append(waitSummary()).append(']');
        sb.append(" wraps=").append(wrapCount)
          .append("(max=").append(ms(maxWrapWaitNs)).append("ms)")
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
        System.out.println(sb.toString());
    }

    public static String dumpReportToFile() {
        if (!DUMP_PENDING.compareAndSet(false, true)) return "Report already queued";
        IO.execute(() -> {
            try { writeReport(); }
            finally { DUMP_PENDING.set(false); }
        });
        return "Report queued; see console for the result";
    }

    private static void writeReport() {
        try {
            Path dir = Path.of(System.getProperty("user.home"), "Zomboid");
            Path out = Files.createTempFile(dir, "viewpoint-arc-report-", ".txt");
            try (PrintWriter w = new PrintWriter(Files.newBufferedWriter(out, StandardCharsets.UTF_8))) {
            w.println("=== Viewpoint Intel Arc B580 Fix & Diagnostics Report ===");
            w.println("Mod Version: " + VERSION);
            w.println("Compatibility: " + ArcBridge.compatibilityStatus());
            w.println("Patch JAR SHA-256: " + ArcBuildInfo.patchSha);
            w.println("Viewpoint JAR SHA-256: " + ArcBuildInfo.viewpointSha);
            w.println("Timestamp:   " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            w.println("OS / Java:   " + System.getProperty("os.name") + " / Java " + System.getProperty("java.version"));
            w.println();
            w.println("[GPU]");
            w.println("Probed:          " + ArcGpu.isProbed());
            w.println("Vendor:          " + ArcGpu.vendor());
            w.println("Renderer:        " + ArcGpu.renderer());
            w.println("OpenGL Version:  " + ArcGpu.glVersion());
            w.println("Texture Units:   frag=" + ArcGpu.maxFragUnits() + ", combined=" + ArcGpu.maxCombinedUnits());
            w.println("Driver build:    " + ArcBuildInfo.driverBuild(ArcGpu.glVersion()));
            w.println("Intel Arc Match: " + (ArcGpu.isProbed() && ArcGpu.isIntelArc()));
            w.println("GL Sync Active:  " + glActiveSnapshot());
            w.println("GL errors:       not polled by this addon");
            w.println();
            w.println("[Telemetry]");
            w.println("Frames Observed: " + frameCount);
            w.println("CPU world-frame intervals: " + intervalSummary());
            w.println("Completed gaps >=2s: " + longGapCount);
            w.println("Completed spikes >25ms: count=" + frameSpikeCount + ", session max=" + ms(maxFrameNs) + " ms");
            w.println("Progress:        " + progressSummary());
            w.println("Intervals include scheduling, pauses and waits; they are not GPU time.");
            w.println("A hard lock may prevent any final sample, report, or log write.");
            w.println("Ring Wraps:      count=" + wrapCount + ", totalWait=" + ms(totalWrapWaitNs)
                    + " ms, maxWait=" + ms(maxWrapWaitNs) + " ms");
            w.println("Peak FrameBytes: " + mib(peakFrameBytes) + " MiB / ring " + mib(peakRingSize) + " MiB");
            w.println("Last phase:      " + phaseSummary());
            w.println("Wrap wait results: " + waitSummary());
            w.println("Reflection OK:   FrameStream=" + FrameStreamSync.layoutKnown()
                    + ", AddonSync=" + ArcBridge.addonSyncOk());
            w.println();
            w.println("[Active Settings]");
            w.println("enabled=" + ArcConfig.enabled + ", intelOnly=" + ArcConfig.intelOnly
                    + ", suppressWarning=" + ArcConfig.suppressWarning + ", corpseNpeFix=" + ArcConfig.corpseNpeFix);
            w.println("frameStreamSync=" + ArcConfig.frameStreamSync + " (ringSizeMiB=" + ArcConfig.ringSizeMiB + ", 3-fence)");
            w.println("shadowBarriers=" + ArcConfig.shadowBarriers + ", carLampBarriers=" + ArcConfig.carLampBarriers
                    + ", skyCloudBarriers=" + ArcConfig.skyCloudBarriers);
            w.println("worldBarriers=" + ArcConfig.worldBarriers + ", postBarriers=" + ArcConfig.postBarriers
                    + ", computeBarriers=" + ArcConfig.computeBarriers
                    + ", disableFrameBetween=" + ArcConfig.disableFrameBetween + ", ArcSafe=" + ArcConfig.arcSafe());
            w.println("shaders: epipolarFix=" + ArcConfig.epipolarFix + ", tessellationFix=" + ArcConfig.tessellationFix
                    + ", modelSkinFix=" + ArcConfig.modelSkinFix);
            w.println("debugLog=" + ArcConfig.debugLog + ", debugScope=" + ArcConfig.debugScope
                    + ", debugIntervalSec=" + ArcConfig.debugIntervalSec);
            w.println();
            w.println("[Per-Patch Hit Counters]");
            for (int i = 0; i < COUNT; i++) {
                if (NAMES[i] != null) w.printf("  %-28s : %d%n", NAMES[i], HITS.get(i));
            }
                if (w.checkError()) throw new java.io.IOException("failed while writing report");
            }
            System.out.println("[Viewpoint ArcB580] Diagnostic report saved to: " + out);
        } catch (Exception e) {
            System.out.println("[Viewpoint ArcB580] Failed to write diagnostic report: " + e);
        }
    }
}
