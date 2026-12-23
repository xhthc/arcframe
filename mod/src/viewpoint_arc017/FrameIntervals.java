package viewpoint_arc017;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLongArray;

/** One render-thread writer; readers take a bounded snapshot and sort on the diagnostic worker. */
final class FrameIntervals {
    static final int CAPACITY = 256;
    private final AtomicLongArray samples = new AtomicLongArray(CAPACITY);
    private volatile long version;

    record Stats(int size, long p95Ns, long p99Ns, long maxNs) {}

    void add(long intervalNs) {
        if (intervalNs <= 0) return;
        long old = version;
        version = old + 1;
        samples.set((int) (old >>> 1) & (CAPACITY - 1), intervalNs);
        version = old + 2;
    }

    Stats snapshot() {
        long[] copy = copy();
        if (copy == null) return null;
        if (copy.length == 0) return new Stats(0,0,0,0);
        return sorted(copy);
    }

    private static Stats sorted(long[] copy) {
        Arrays.sort(copy);
        int n = copy.length;
        return new Stats(n, copy[(95*n+99)/100-1],copy[(99*n+99)/100-1],copy[n-1]);
    }

    static String label(String mode, int size) {
        return "mode=" + mode + " n=" + (size < 0 ? "?" : size) + "/" + CAPACITY;
    }

    static void report(java.io.PrintWriter w, String mode, long[] copy) {
        w.println("\n[Performance Snapshot \u2014 Before Capture]");
        w.print(label(mode, copy == null ? -1 : copy.length) + " ");
        if (copy == null || copy.length == 0) {
            w.println(copy == null ? "N/A (busy window)" : "N/A (need two completed world frames)");
            return;
        }
        Stats stats = sorted(copy);
        int n = copy.length, over16 = 0, over33 = 0;
        double sum = 0;
        for (long v : copy) {
            sum += v;
            if (v>16_670_000) over16++;
            if (v>33_330_000) over33++;
        }
        double median = (copy[(n-1)/2] + (double)copy[n/2]) / 2;
        w.printf(java.util.Locale.ROOT,"mean=%.2f ms median=%.2f ms P95=%.2f ms P99=%.2f ms max=%.2f ms >16.67ms=%d >33.33ms=%d estimatedWorldFPS=%.2f%n",
                sum/n/1e6,median/1e6,stats.p95Ns/1e6,stats.p99Ns/1e6,stats.maxNs/1e6,over16,over33,1e9*n/sum);
        w.println("Completed world frames including pauses and waits; presented FPS may differ.");
    }

    long[] copy() {
        for (int attempt = 0; attempt < 3; attempt++) {
            long initial = version;
            if ((initial & 1) != 0) continue;
            int n = (int) Math.min(initial >>> 1, CAPACITY);
            long[] copy = new long[n];
            for (int i = 0; i < n; i++) copy[i] = samples.get(i);
            if (version != initial) continue;
            return copy;
        }
        return null; // busy render writer; worker never waits and does not report a mixed snapshot
    }
}
