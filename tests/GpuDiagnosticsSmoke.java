package viewpoint_arc017;

import java.util.Locale;

public final class GpuDiagnosticsSmoke {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void models(ArcGpu.Family family, String... names) {
        for (String name : names) {
            var gpu = ArcGpu.identify("INTEL", "Intel(R) Arc(TM) " + name + " Graphics");
            check(gpu.family() == family && gpu.model().equals(name), name + ": " + gpu);
            check(gpu.label().equals(name + " \u00b7 " + family.label) && gpu.statusLabel().startsWith(name + " \u00b7 "), "label: " + name);
            check(gpu.family().isArc(), name + " bypassed intelOnly");
        }
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        models(ArcGpu.Family.A, "A310", "A310 LP", "A380", "A580", "A750", "A770",
                "A350M", "A370M", "A530M", "A550M", "A570M", "A730M", "A770M",
                "A310E", "A350E", "A370E", "A380E", "A580E", "A750E", "A760A",
                "Pro A30M", "Pro A40", "Pro A50", "Pro A60", "Pro A60M");
        models(ArcGpu.Family.B, "B570", "B580", "Pro B50", "Pro B60", "Pro B65", "Pro B65 Super", "Pro B70");
        models(ArcGpu.Family.XE_LPG_PLUS, "130T", "140T");
        models(ArcGpu.Family.XE2, "130V", "140V");
        models(ArcGpu.Family.XE3, "B370", "B390", "Pro B370", "Pro B390");
        check(ArcGpu.identify("Intel", "Intel\u00ae Arc\u2122 a770 8GB").model().equals("A770"), "8 GB");
        check(ArcGpu.identify("Intel", "Intel(R) Arc(TM) A770 16GB").model().equals("A770"), "16 GB");
        check(ArcGpu.identify("Intel", "Arc Graphics 140V").family() == ArcGpu.Family.XE2, "model after Graphics");
        check(ArcGpu.identify("Intel", "Core Ultra 7 Intel(R) Arc(TM) 140V GPU").family() == ArcGpu.Family.XE2, "Core Ultra");
        check(ArcGpu.identify("Intel", "Mesa Intel(R) Graphics (BMG G21)").family() == ArcGpu.Family.B, "Mesa Battlemage");
        check(ArcGpu.identify("Mesa", "BMG G21").family() == ArcGpu.Family.B, "Mesa BMG code only");
        check(ArcGpu.identify("Mesa/X.org", "DG2").family() == ArcGpu.Family.A, "Mesa DG2 code only");
        check(ArcGpu.identify("Mesa/X.org", "AMD Radeon RX 7900").family() == ArcGpu.Family.OTHER, "Mesa Radeon");
        check(ArcGpu.identify("Mesa/X.org", "Mesa Intel(R) Graphics (DG2)").family() == ArcGpu.Family.A, "Mesa Alchemist");
        check(ArcGpu.identify("Intel", "Mesa Intel(R) Graphics (DG2 G10)").family() == ArcGpu.Family.A, "DG2 G10");
        check(ArcGpu.identify("AMD/ATI", "Mesa Intel(R) Graphics (BMG G21)").family() == ArcGpu.Family.OTHER, "non-Intel Mesa");
        check(ArcGpu.identify("Intel", "Mesa Intel Graphics (DG20)").family() == ArcGpu.Family.OTHER, "DG2 boundary");
        for (String text : new String[]{"Mesa/X.org", "AMD/ATI", "Intel(R) Arc(TM) B580", "Mesa 25.1: LLVM 20.1.0"})
            check(ArcDiagnostics.safe(text).equals(text), "driver field: " + text);
        check(ArcDiagnostics.safe("Intel\u00ae Arc\u2122").equals("Intel(R) Arc(TM)"), "ASCII trademarks");
        check(ArcDiagnostics.safe(System.getProperty("user.home").replace('\\', '/')).equals("unavailable"), "user home in report");
        for (String text : new String[]{"GPU\nspoof", "/private", "driver: /private", "GPU\\secret", "x".repeat(121)})
            check(ArcDiagnostics.safe(text).equals("unavailable"), "unsafe field: " + text);
        check(ArcGpu.identify("Intel", "Arc Alchemist").family() == ArcGpu.Family.A, "Alchemist");
        check(ArcGpu.identify("Intel", "Arc Battlemage").family() == ArcGpu.Family.B, "Battlemage");
        check(ArcGpu.identify("Intel", "Arc Pro A40M").family() == ArcGpu.Family.A, "legacy Pro A40M string");
        for (String name : new String[]{"Arc Graphics", "Arc A780", "Arc B999", "Arc A7700", "Arc XB580", "Arc B580 A750", "Arc A380 A750", "Arc A750 Battlemage"}) {
            var gpu = ArcGpu.identify("Intel", name);
            check(gpu.family() == ArcGpu.Family.ARC && gpu.model().isEmpty(), name);
        }
        check(ArcGpu.identify("NVIDIA", "Intel Arc A750").family() == ArcGpu.Family.OTHER, "vendor gate");
        check(ArcGpu.identify("Intel", "UHD Graphics").family() == ArcGpu.Family.OTHER, "UHD");
        check(ArcGpu.identify("Intel", "Graphics Architecture A750").family() == ArcGpu.Family.OTHER, "require the Arc brand");
        check(ArcGpu.identify(null, null).family() == ArcGpu.Family.UNKNOWN, "no context");
        check(ArcGpu.Family.ARC.isArc() && !ArcGpu.Family.UNKNOWN.isArc() && !ArcGpu.Family.OTHER.isArc(), "intelOnly");
        check(!ArcGpu.isAlchemist() && !ArcGpu.isBattlemage(), "no probe on worker");
        testIcd();

        long luid = 0x8000000112345678L;
        String adapter = "luid_0x80000001_0x12345678_phys_0";
        String first = "pid_42_" + adapter + "_eng_0_engtype_3D";
        var engines = new GpuTelemetry.Engines(luid, 42);
        engines.add("pid_42_luid_0x00000000_0x12345678_phys_0_eng_0_engtype_3D", 99);
        engines.add(first, Double.NaN);
        engines.add(first, -1);
        check(engines.card() < 0 && engines.game() < 0, "missing counters are not idle");
        engines.add("pid_420_" + adapter + "_eng_0_engtype_3D", 35);
        check(engines.game() < 0, "PID must match exactly");
        engines.add(first, 20);
        engines.add("pid_42_" + adapter + "_eng_1_engtype_Copy", 45);
        check(engines.card() == 55 && engines.game() == 45, "sum by engine, then choose busiest");
        engines.add(first + "#1", 30);
        check(engines.card() == 85 && engines.game() == 50, "multiple instances of the same game engine");
        engines.add("pid_72_" + adapter + "_eng_1_engtype_Copy", 70);
        check(engines.card() == 100, "bounded percentage");
        var idle = new GpuTelemetry.Engines(0x9c51, 42);
        idle.add("pid_42_luid_0x00000000_0x00009c51_phys_0_eng_0_engtype_3D", 0);
        check(idle.card() == 0 && idle.game() == 0, "idle GPU, lower-case LUID");
        check(GpuTelemetry.percent(-1).equals("N/A") && GpuTelemetry.percent(2.5).equals("2.5%"), "percent formatting");
        check(GpuTelemetry.memory(0, 8192).equals("0 / 8192 MiB"), "idle dedicated VRAM");
        check(GpuTelemetry.memory(-1, 8192).equals("N/A / 8192 MiB"), "unknown usage");
        check(GpuTelemetry.memory(-1, -1).equals("N/A"), "unknown capacity");
        GpuTelemetry.setEnabled(true);
        GpuTelemetry.publish(luid, "PDH", 5100, 8192, 3900, 42, 17);
        check(GpuTelemetry.value("gameVram").equals("3900 MiB"), "game memory in UI");
        check(GpuTelemetry.value("vram").equals("5100 / 8192 MiB"), "card memory in UI");
        check(GpuTelemetry.value("load").equals("42.0%") && GpuTelemetry.value("gameLoad").equals("17.0%"), "separate load");
        GpuTelemetry.publish(luid, "PDH", 4700, 8192, -1, 21, -1);
        var current = GpuTelemetry.snapshot(System.nanoTime());
        check(current.gameVram().equals("N/A") && current.gameLoad().equals("N/A"), "no reuse of missing readings");
        check(current.peaks().contains("5100 MiB") && current.peaks().contains("42.0%"), "peaks survive subsequent samples");
        check(GpuTelemetry.snapshot(current.at() + 4_000_000_000L).load().equals("N/A"), "stale reading");
        var stale = new java.io.StringWriter();
        GpuTelemetry.writeReport(new java.io.PrintWriter(stale), current.at() + 3_000_000_001L);
        check(stale.toString().strip().equals("Telemetry: unavailable (Stale sample)"), "stale export: " + stale);
        check(GpuTelemetry.checkConflicts().equals("None detected"), "clean test classpath");
        check(GpuTelemetry.conflictNames(false).isEmpty(), "menu check");
        check(GpuTelemetry.conflictNames(true) == null, "entry requires a fresh check");
        GpuTelemetry.tick(false);
        check(GpuTelemetry.conflictNames(true).isEmpty(), "check runs even before the GPU probe");
        GpuTelemetry.conflictNames(false);
        check(GpuTelemetry.conflictNames(true) == null, "do not reuse a previous visit");
        testPdhRecovery();
        System.out.println("PASS: Arc families, adapter/PID isolation, busiest engine, unavailable and stale readings, peaks, PDH handle recovery");
    }

    private static void testIcd() {
        String version = "32.0.101.9261";
        String first = "igxe2hpgicd64.dll " + version;
        check(WindowsGpu.loadedIcd(name -> null).equals("n/a"), "no ICD");
        check(WindowsGpu.loadedIcd(name -> name.equals("igxe2hpgicd64.dll") ? version : null).equals(first), "single ICD");
        var modules = java.util.Map.of("igxe2hpgicd64.dll", version, "igxehpgicd64.dll", "32.0.101.9175",
                "ig12icd64.dll", "(version n/a)", "ig11icd64.dll", "31.0.101.1", "ig9icd64.dll", "30.0.101.2");
        check(WindowsGpu.loadedIcd(modules::get).equals(first + ", igxehpgicd64.dll 32.0.101.9175, ig12icd64.dll (version n/a), "
                + "ig11icd64.dll 31.0.101.1, ig9icd64.dll 30.0.101.2"), "multiple ICDs");
        var other = ArcGpu.identify("NVIDIA Corporation", "GeForce");
        check(ArcGpu.intelIcd("NVIDIA Corporation", other, () -> { throw new AssertionError("queried inactive iGPU"); })
                .equals("n/a"), "non-Intel ICD");
        for (String name : new String[]{"Arc B580", "UHD Graphics"})
            check(ArcGpu.intelIcd("Intel", ArcGpu.identify("Intel", name), () -> first).equals(first), name);
        System.out.println("PASS: Intel ICD selection and single/multi-module formatting");
    }

    private static void testPdhRecovery() throws Exception {
        var probedField = ArcGpu.class.getDeclaredField("probed");
        probedField.setAccessible(true);
        var enabledField = GpuTelemetry.class.getDeclaredField("enabled");
        enabledField.setAccessible(true);
        var resetPendingField = GpuTelemetry.class.getDeclaredField("resetPending");
        resetPendingField.setAccessible(true);
        var requestedAtField = GpuTelemetry.class.getDeclaredField("requestedAt");
        requestedAtField.setAccessible(true);
        var latestField = GpuTelemetry.class.getDeclaredField("latest");
        latestField.setAccessible(true);
        var countersField = GpuTelemetry.class.getDeclaredField("counters");
        countersField.setAccessible(true);
        var retryField = GpuTelemetry.class.getDeclaredField("retryAfter");
        retryField.setAccessible(true);
        var failField = GpuTelemetry.class.getDeclaredField("consecutiveFailures");
        failField.setAccessible(true);

        boolean prevProbed = probedField.getBoolean(null);
        boolean prevEnabled = enabledField.getBoolean(null);
        boolean prevResetPending = resetPendingField.getBoolean(null);
        long prevRequestedAt = requestedAtField.getLong(null);
        Object prevLatest = latestField.get(null);
        long prevRetryAfter = retryField.getLong(null);
        int prevFailCount = failField.getInt(null);
        String prevOs = System.getProperty("os.name");
        var prevFactory = GpuTelemetry.samplerFactory;
        int[] opens = {0}, closes = {0}, mode = {0};
        try {
            // Disable sampling and clear requestedAt before swapping samplerFactory so tick(false) cannot open WindowsGpu.
            GpuTelemetry.setEnabled(false);
            requestedAtField.setLong(null, 0L);
            GpuTelemetry.tick(false);
            GpuTelemetry.samplerFactory = () -> {
                opens[0]++;
                return new GpuTelemetry.Sampler() {
                    boolean closed;
                    @Override
                    public boolean sample() {
                        if (closed) throw new AssertionError("Called sample() on closed PDH handle");
                        if (mode[0] == 0) {
                            GpuTelemetry.publish(0x9c51, "PDH error 0x800007d5", -1, 12118, -1, -1, -1);
                            return false;
                        }
                        if (mode[0] == 1) {
                            throw new IllegalStateException("broken PDH handle");
                        }
                        GpuTelemetry.publish(0x9c51, "PDH / GL LUID 0x9c51", 4096, 12118, 2048, 35.0, 20.0);
                        return true;
                    }
                    @Override
                    public void close() {
                        if (!closed) { closed = true; closes[0]++; }
                        if (mode[0] == 3) GpuTelemetry.setEnabled(false);
                    }
                };
            };
            System.setProperty("os.name", "Windows 11");
            probedField.setBoolean(null, true);
            GpuTelemetry.setEnabled(true);

            // 1. Failed PDH collection closes handle, nulls counters, and schedules backoff.
            mode[0] = 0;
            retryField.setLong(null, 0L);
            failField.setInt(null, 0);
            check(!GpuTelemetry.tick(true), "failed collect must not report warmup");
            check(opens[0] == 1 && closes[0] == 1 && countersField.get(null) == null, "failed collect must close handle");
            check(retryField.getLong(null) - System.nanoTime() > 0L, "failed collect must set backoff");
            check("PDH error 0x800007d5".equals(GpuTelemetry.snapshot(System.nanoTime()).source()), "PDH error published");

            // 2. Immediate retry during backoff must not open a new handle.
            mode[0] = 2;
            check(!GpuTelemetry.tick(true), "backoff must suppress immediate retry");
            check(opens[0] == 1, "reopened during backoff");

            // 3. After backoff expires, handle is recreated cleanly and succeeds.
            retryField.setLong(null, System.nanoTime() - 1L);
            check(GpuTelemetry.tick(true), "recreated handle should report first-tick warmup");
            check(opens[0] == 2 && closes[0] == 1 && countersField.get(null) != null, "handle not recreated");
            check(failField.getInt(null) == 0, "consecutiveFailures not reset after recovery");

            // 4. Sampling exception closes broken handle, applies backoff, and recreates after backoff.
            mode[0] = 1;
            check(!GpuTelemetry.tick(true), "exception must not report warmup");
            check(closes[0] == 2 && countersField.get(null) == null, "sampling exception leaked broken handle");
            check(GpuTelemetry.snapshot(System.nanoTime()).source().equals("Counters unavailable: IllegalStateException"),
                    "exception reason missing");
            mode[0] = 2;
            check(!GpuTelemetry.tick(true) && opens[0] == 2, "exception backoff not respected");
            retryField.setLong(null, System.nanoTime() - 1L);
            check(GpuTelemetry.tick(true) && opens[0] == 3 && countersField.get(null) != null,
                    "handle not recreated after sampling exception");

            // The UI switches off again while the worker closes the previous query on reset.
            GpuTelemetry.setEnabled(false);
            GpuTelemetry.setEnabled(true);
            mode[0] = 3;
            GpuTelemetry.tick(true);
            GpuTelemetry.setEnabled(true);
            check(!GpuTelemetry.snapshot(System.nanoTime()).available(), "sample collected while disabled survived re-enable");
            check(opens[0] == 3 && closes[0] == 3, "PDH reopened after disable during reset");
        } finally {
            GpuTelemetry.setEnabled(false);
            requestedAtField.setLong(null, 0L);
            GpuTelemetry.tick(false);
            GpuTelemetry.samplerFactory = prevFactory;
            probedField.setBoolean(null, prevProbed);
            if (prevOs != null) System.setProperty("os.name", prevOs);
            else System.clearProperty("os.name");
            enabledField.setBoolean(null, prevEnabled);
            resetPendingField.setBoolean(null, prevResetPending);
            requestedAtField.setLong(null, prevRequestedAt);
            latestField.set(null, prevLatest);
            retryField.setLong(null, prevRetryAfter);
            failField.setInt(null, prevFailCount);
        }
    }
}
