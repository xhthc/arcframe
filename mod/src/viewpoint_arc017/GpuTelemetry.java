package viewpoint_arc017;

import java.io.PrintWriter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** All sampling and formatting runs on the diagnostics worker. The settings page reads snapshots. */
public final class GpuTelemetry {
    interface Sampler {
        boolean sample();
        void close();
    }

    @FunctionalInterface
    interface SamplerFactory {
        Sampler open() throws ReflectiveOperationException;
    }

    private static final long FRESH_NS = 3_000_000_000L;
    private static final long RETRY_MIN_NS = 5_000_000_000L;
    private static final long RETRY_MAX_NS = 30_000_000_000L;
    private static final String NA = "N/A";
    private static final Snapshot OFF = new Snapshot(0, "Off", "Off", "Off", "Off", "Off", "Off", 0, false,-1,-1,-1);
    private static final Snapshot WAITING = Snapshot.empty("Waiting for sample");
    private static volatile boolean enabled, resetPending;
    private static volatile long requestedAt;
    private static volatile Snapshot latest = Snapshot.empty("Waiting for OpenGL");
    private static volatile String conflicts;
    private static volatile long checkedAt, statusRequestedAt;
    private static boolean wasIn3D;
    private static Sampler counters;
    static SamplerFactory samplerFactory = () -> new WindowsGpu();
    private static long retryAfter;
    private static int consecutiveFailures;
    private static long peakUsed = -1, peakGame = -1;
    private static double peakLoad = -1;
    private static long peakStart, peakLuid;

    private GpuTelemetry() {}

    static boolean enabled() { return enabled; }

    static synchronized void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        if (!on) resetPending = true;
    }

    record Snapshot(long at, String source, String vram, String gameVram, String load, String gameLoad, String peaks,
                    long peakStart, boolean available, long used, long total, long game) {
        String reportSource() {
            if (source==null || source.length()>100) return "unavailable";
            return source.matches("PDH( / (GL LUID|DXGI name, LUID) 0x[0-9a-f]{1,16}( \\(shared memory\\))?( \\(sampling\\))?| error 0x[0-9a-f]{1,8})?"
                    + "|Counters unavailable: [A-Za-z0-9]+(Error|Exception)|Waiting for (sample|OpenGL)|Windows counters required|Stale sample")
                    ? source : "unavailable";
        }
        static Snapshot empty(String reason) {
            return new Snapshot(0, reason, NA, NA, NA, NA, NA, 0, false,-1,-1,-1);
        }

        String summary() {
            if (this == OFF) return "GPU telemetry off";
            return source + " | VRAM used/total=" + vram + " | game VRAM=" + gameVram
                    + " | busiest engine=" + load + " | game busiest engine=" + gameLoad + " | sampled peaks=" + peaks;
        }
    }

    static String memory(long used, long total) {
        return (used < 0 ? NA : Long.toString(used)) + (total > 0 ? " / " + total : "")
                + (used >= 0 || total > 0 ? " MiB" : "");
    }

    static String percent(double value) {
        return value >= 0 && Double.isFinite(value) ? String.format(Locale.ROOT, "%.1f%%", value) : NA;
    }

    static String adapter(long luid) {
        return String.format(Locale.ROOT, "luid_0x%08x_0x%08x_phys_0", luid >>> 32, luid & 0xffffffffL);
    }

    // Windows reports each engine once per process. Only sum processes on the same engine.
    static final class Engines {
        private final String marker, pid;
        private final Map<String, Double> totals = new HashMap<>(), gameTotals = new HashMap<>();
        private double card = -1, game = -1;

        Engines(long luid, long process) {
            marker = "_" + adapter(luid) + "_eng_";
            pid = "pid_" + process;
        }

        void add(String instance, double busy) {
            if (!Double.isFinite(busy) || busy < 0) return;
            String name = instance.toLowerCase(Locale.ROOT);
            int start = name.indexOf(marker);
            if (start < 5 || !name.startsWith("pid_")) return;
            int end = name.indexOf("_engtype_", start + marker.length());
            if (end <= start + marker.length()) return;
            String engine = name.substring(start + marker.length(), end);
            card = Math.max(card, totals.merge(engine, busy, Double::sum));
            if (start == pid.length() && name.startsWith(pid)) {
                game = Math.max(game, gameTotals.merge(engine, busy, Double::sum));
            }
        }

        double card() { return Math.min(100, card); }
        double game() { return Math.min(100, game); }
    }

    static void publish(long luid, String source, long used, long total, long game, double load, double gameLoad) {
        long now = System.nanoTime();
        boolean available = used >= 0 || game >= 0 || load >= 0 || gameLoad >= 0;
        if (peakLuid != luid) {
            resetPeaks();
            peakLuid = luid;
        }
        if (peakStart == 0 && available) peakStart = now;
        peakUsed = Math.max(peakUsed, used);
        peakGame = Math.max(peakGame, game);
        peakLoad = Math.max(peakLoad, load);
        String card = used >= 0 && total <= 0 ? used + " / N/A MiB" : memory(used, total);
        latest = new Snapshot(now, source, card, memory(game, 0), percent(load), percent(gameLoad),
                memory(peakUsed, 0) + " card, " + memory(peakGame, 0) + " game, " + percent(peakLoad), peakStart, available,used,total,game);
    }

    private static void resetPeaks() {
        peakStart = 0;
        peakUsed = peakGame = -1;
        peakLoad = -1;
    }

    static Snapshot snapshot(long now) {
        if (!enabled) return OFF;
        if (resetPending) return WAITING;
        Snapshot s = latest;
        return s.at != 0 && now - s.at > FRESH_NS ? Snapshot.empty("Stale sample") : s;
    }

    static void writeReport(PrintWriter w, long now) {
        writeReport(w,now,snapshot(now));
    }

    static void memoryReport(PrintWriter w, long now, Snapshot s, String compression) {
        w.println("\n[Memory Diagnostics]");
        w.println("PZ textureCompression=" + compression + " (option only; per-texture compression unverified)");
        if (!s.available) { w.println("N/A (" + (s==OFF ? "disabled" : s.reportSource()) + ")"); return; }
        w.println("age=" + (now-s.at)/1_000_000 + " ms used/total=" + s.vram + " game=" + s.gameVram + " peaks=" + s.peaks);
        if (s.used<0 || s.total<=0 || s.used>s.total || s.game>s.used) {
            w.println("N/A (incomplete or inconsistent adapter sample)"); return;
        }
        w.println("utilization=" + percent(100.0*s.used/s.total) + " remaining=" + (s.total-s.used) + " MiB otherEstimate="
                + (s.game<0 ? "N/A (game usage missing)" : (s.used-s.game) + " MiB") + "; physical capacity, not DXGI budget");
    }

    static void writeReport(PrintWriter w, long now, Snapshot s) {
        if (s == OFF) {
            w.println("Telemetry: disabled");
        } else if (!s.available) {
            String source = s.reportSource();
            boolean waiting = source.startsWith("Waiting") || source.endsWith("(sampling)");
            w.println("Telemetry: " + (waiting ? "waiting" : "unavailable") + " (" + source + ")");
        } else {
            w.println("Telemetry: enabled (N/A = unavailable)");
            w.println("Source / LUID: " + s.reportSource());
            w.println("Sample age: " + (now - s.at) / 1_000_000L + " ms");
            w.println("Dedicated VRAM (used / total): card " + s.vram + "; game " + s.gameVram);
            w.println("GPU load (busiest engine): card " + s.load + "; game " + s.gameLoad);
            w.println("Sampled peaks: " + s.peaks + " card load");
            w.println("Peak window: " + (s.at - s.peakStart) / 1_000_000L + " ms from first to last sample; gaps possible");
        }
    }

    // Viewpoint polls cached GPU readings while the settings page is open.
    public static String value(String key) {
        long now = System.nanoTime();
        if (enabled) requestedAt = now;
        Snapshot s = snapshot(now);
        return switch (key) {
            case "renderer" -> ArcGpu.renderer();
            case "family" -> ArcGpu.family();
            case "driver" -> ArcGpu.glVersion();
            case "conflicts" -> conflictLabel(currentConflicts(now));
            case "source" -> s.source;
            case "vram" -> s.vram;
            case "gameVram" -> s.gameVram;
            case "load" -> s.load;
            case "gameLoad" -> s.gameLoad;
            case "peaks" -> s.peaks;
            default -> NA;
        };
    }

    static String conflictNames(boolean in3D) {
        // A second mod can load after startup. Recheck on every entry, even after a short exit.
        if (in3D && !wasIn3D) checkedAt = 0;
        wasIn3D = in3D;
        long now = System.nanoTime();
        statusRequestedAt = now;
        return currentConflicts(now);
    }

    private static String currentConflicts(long now) {
        long checked = checkedAt;
        String names = conflicts;
        return names != null && names.isEmpty() && (checked == 0 || now - checked > FRESH_NS) ? null : names;
    }

    private static String conflictLabel(String names) {
        return names == null ? "Not checked" : names.isEmpty() ? "None detected" : "Warning: " + names;
    }

    static String checkConflicts() {
        return conflictLabel(scanConflicts());
    }

    static String scanConflicts() {
        try {
            ClassLoader loader = GpuTelemetry.class.getClassLoader();
            boolean arc = loader.getResource("viewpoint_arcpatch/Main.class") != null;
            boolean stream = loader.getResource("arc_a750_stream/Main.class") != null;
            var markers = new java.util.StringJoiner(" + ");
            if (arc) markers.add("ArcPatch");
            if (stream) markers.add("StreamFix");
            if (loader.getResource("ars/opengl/fix/OpenGLFix.class") != null) markers.add("ArsOpenGLFix");
            String found = markers.toString();
            if (!found.isEmpty() && !found.equals(conflicts)) {
                System.out.println("[ArcFrame] " + conflictLabel(found) + " on classpath; test ArcFrame separately.");
            }
            conflicts = found;
            checkedAt = System.nanoTime();
        } catch (RuntimeException | LinkageError e) {
            if (conflicts != null) System.out.println("[ArcFrame] Other patch check unavailable");
            conflicts = null;
            checkedAt = System.nanoTime();
        }
        return conflicts;
    }

    private static void closeCounters() {
        if (counters != null) {
            try { counters.close(); } catch (RuntimeException | LinkageError ignored) {}
            counters = null;
        }
    }

    private static long nextBackoffNs() {
        int shift = Math.min(consecutiveFailures, 3);
        consecutiveFailures = Math.min(consecutiveFailures + 1, 4);
        return Math.min(RETRY_MAX_NS, RETRY_MIN_NS << shift);
    }

    // A cold query needs a second tick before Windows can report utilization.
    static boolean tick(boolean requested) {
        long status = statusRequestedAt;
        if (status != 0 && (checkedAt == 0 || status - checkedAt > 0)) checkConflicts();
        try {
            long request = requestedAt;
            boolean sample = enabled && (requested || (request != 0 && System.nanoTime() - request <= FRESH_NS));
            if (resetPending || !sample) {
                if (counters != null) {
                    closeCounters();
                    latest = WAITING;
                }
                if (resetPending) {
                    retryAfter = 0;
                    consecutiveFailures = 0;
                    resetPeaks();
                    latest = WAITING;
                    resetPending = false;
                }
                if (!sample || !enabled) return false;
            }
            if (!ArcGpu.isProbed()) return false;
            if (!System.getProperty("os.name", "").startsWith("Windows")) {
                latest = Snapshot.empty("Windows counters required");
                return false;
            }
            if (retryAfter != 0 && System.nanoTime() - retryAfter < 0) return false;
            boolean first = counters == null;
            if (first) {
                checkConflicts();
                counters = samplerFactory.open();
            }
            if (!counters.sample()) {
                closeCounters();
                retryAfter = System.nanoTime() + nextBackoffNs();
                return false;
            }
            retryAfter = 0;
            consecutiveFailures = 0;
            return first;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            closeCounters();
            retryAfter = System.nanoTime() + nextBackoffNs();
            String reason = "Counters unavailable: " + e.getClass().getSimpleName();
            if (!reason.equals(latest.source)) System.out.println("[ArcFrame] " + reason + " (" + e + ")");
            latest = Snapshot.empty(reason);
            return false;
        }
    }
}
