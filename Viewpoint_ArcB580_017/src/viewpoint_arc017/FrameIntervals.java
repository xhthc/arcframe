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
        for (int attempt = 0; attempt < 3; attempt++) {
            long initial = version;
            if ((initial & 1) != 0) continue;
            int n = (int) Math.min(initial >>> 1, CAPACITY);
            if (n == 0) return new Stats(0, 0, 0, 0);
            long[] copy = new long[n];
            for (int i = 0; i < n; i++) copy[i] = samples.get(i);
            if (version != initial) continue;
            Arrays.sort(copy);
            return new Stats(n, copy[(95 * n + 99) / 100 - 1],
                    copy[(99 * n + 99) / 100 - 1], copy[n - 1]);
        }
        return null; // busy render writer; worker never waits and does not report a mixed snapshot
    }
}
