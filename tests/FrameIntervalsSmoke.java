package viewpoint_arc017;

public final class FrameIntervalsSmoke {
    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    private static String summary() throws Exception {
        var method = ArcDiagnostics.class.getDeclaredMethod("intervalSummary");
        method.setAccessible(true);
        return (String) method.invoke(null);
    }

    public static void main(String[] args) throws Exception {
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
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        var current = Class.forName("viewpoint_arc017.ArcCompatibility$Runtime").getDeclaredField("current");
        current.setAccessible(true);
        current.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
        for (String name : new String[]{"adapter", "probed"}) {
            var f = ArcGpu.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, name.equals("adapter") ? ArcGpu.identify("Intel", "Intel Arc A580") : true);
        }
        ArcBridge.setAlchemistIndirectMode("direct");
        long now = 1;
        ArcDiagnostics.recordFrameEnd(now);
        for (int i=0;i<256;i++) ArcDiagnostics.recordFrameEnd(now += 500_000_000L);
        check(summary().contains("mode=Direct n=256/256") && summary().contains("p95=500.00"), summary());
        ArcBridge.setAlchemistIndirectMode("dedicated_bo");
        check(summary().contains("mode=Direct n=256/256"), "legacy poll reset Direct samples: " + summary());
        for (String mode : new String[]{"stock", "direct"}) {
            String label = mode.equals("stock") ? "Stock" : "Direct";
            ArcBridge.setAlchemistIndirectMode(mode);
            check(summary().contains("mode=" + label + " n=0/256"), summary());
            ArcDiagnostics.recordFrameEnd(now += 999_000_000L);
            check(summary().contains("n=0/256"), "sample crossed switch: " + summary());
            ArcDiagnostics.recordFrameEnd(now += 10_000_000L);
            ArcBridge.setAlchemistIndirectMode(mode);
            check(summary().contains("n=1/256, p95=10.00 ms, p99=10.00 ms"), summary());
        }
        ArcBridge.setAlchemistIndirectMode("stock");
        ArcBridge.setAlchemistIndirectMode("direct");
        check(summary().contains("mode=Direct n=0/256"), summary());
        System.out.println("PASS: live Direct / Stock windows; legacy polls retain Direct samples");
        System.out.println("PASS: bounded interval window, p95/p99 and resumed pauses");
    }
}
