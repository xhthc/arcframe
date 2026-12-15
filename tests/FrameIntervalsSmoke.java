package viewpoint_arc017;

public final class FrameIntervalsSmoke {
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) {
        FrameIntervals window = new FrameIntervals();
        check(window.snapshot().size() == 0, "empty");
        window.add(0);
        window.add(-1);
        check(window.snapshot().size() == 0, "invalid samples ignored");
        for (int i = 1; i <= 300; i++) window.add(i);
        FrameIntervals.Stats s = window.snapshot();
        check(s.size() == 256 && s.p95Ns() == 288 && s.p99Ns() == 298 && s.maxNs() == 300, "bounded wrap + nearest rank");
        window.add(3_200_000_000L);
        check(window.snapshot().maxNs() == 3_200_000_000L, "completed >2s gap is represented");
        FrameIntervals other = new FrameIntervals();
        other.add(100);
        check(other.snapshot().p95Ns() == 100 && other.snapshot().p99Ns() == 100, "single sample");
        System.out.println("PASS: bounded interval window, p95/p99 and resumed pauses");
    }
}
