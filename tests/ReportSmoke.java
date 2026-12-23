package viewpoint_arc017;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Exercise the real asynchronous UTF-8 export in a disposable home, with no GL, native ImGui or PDH. */
public final class ReportSmoke {
    private static Field field(Class<?> type, String key) throws Exception {
        var f = type.getDeclaredField(key);
        f.setAccessible(true);
        return f;
    }

    private static void expect(String text, String... values) {
        for (String value : values) if (!text.contains(value)) throw new AssertionError("Missing: " + value);
    }

    static void verifyFingerprint(ClassLoader loader, String line, ExecutorService io) throws Exception {
        var bridge = loader.loadClass("viewpoint_arc017.ArcBridge");
        var clipboard = loader.loadClass("zombie.core.Clipboard");
        var written = clipboard.getField("written");
        if (!line.equals(bridge.getMethod("viewpointFingerprint").invoke(null)) || written.get(null) != null)
            throw new AssertionError("uncached fingerprint or unsolicited copy");
        Path dir = Files.createDirectories(Path.of(System.getProperty("user.home"), "Zomboid"));
        bridge.getMethod("dumpNow").invoke(null);
        io.submit(() -> {}).get(5, TimeUnit.SECONDS);
        try (var files = Files.newDirectoryStream(dir, "viewpoint-arc-report-*.txt")) {
            Path file = files.iterator().next();
            String text = Files.readString(file);
            expect(text, line, "capture=skipped", "INACTIVE \u00b7 Viewpoint SHA mismatch", "unchecked ABI");
            if (text.contains("TestUser") || text.contains(dir.toString())) throw new AssertionError("private path");
            Files.delete(file);
        }
        var copy = bridge.getMethod("copyViewpointFingerprint");
        clipboard.getField("fail").setBoolean(null, true);
        copy.invoke(null);
        var value = bridge.getMethod("gpuValue", String.class);
        if (written.get(null) != null || !value.invoke(null, "copyStatus").equals("Copy unavailable; see log or TXT"))
            throw new AssertionError("failed copy");
        clipboard.getField("fail").setBoolean(null, false);
        copy.invoke(null);
        if (!line.equals(written.get(null)) || !value.invoke(null, "copyStatus").equals("Copy requested")) throw new AssertionError("clipboard content");
    }

    private static String debugLine() throws Exception {
        return logLine("printSummary", "[ArcFrame][DEBUG] ");
    }

    private static String logLine(String method, String prefix) throws Exception {
        var print = ArcDiagnostics.class.getDeclaredMethod(method);
        print.setAccessible(true);
        var output = new java.io.ByteArrayOutputStream();
        var saved = System.out;
        try (var stream = new java.io.PrintStream(output)) {
            System.setOut(stream);
            print.invoke(null);
        } finally {
            System.setOut(saved);
        }
        return output.toString().lines().filter(line -> line.startsWith(prefix)).findFirst().orElseThrow();
    }

    private static void inactive(Path dir, String mode) throws Exception {
        ArcDiagnostics.checkRuntimeHooks();
        if (!ArcDiagnostics.missingHooks().isEmpty()) throw new AssertionError(mode + ": " + ArcDiagnostics.missingHooks());
        expect(export(dir, mode), "Runtime hook check: OK", "FrameBetween.frame: inactive in current mode");
    }

    private static String export(Path dir, String name) throws Exception {
        String scope = name.equals("error") ? dir.getRoot().resolve("TestUser/Zomboid/Saves").toString() : "all";
        ArcBridge.setDiagnostics(false, scope, 15, false);
        ArcBridge.setDiagnostics(false, scope, 15, true);
        if (Capture.captureArmed) Capture.pending.expire(System.nanoTime() + 2_100_000_000L);
        var io = (ExecutorService) field(ArcDiagnostics.class, "IO").get(null);
        io.submit(() -> {}).get(5, TimeUnit.SECONDS);
        try (var files = Files.newDirectoryStream(dir, "viewpoint-arc-report-*.txt")) {
            var iterator = files.iterator();
            if (!iterator.hasNext()) throw new AssertionError("No export: " + name);
            Path file = iterator.next();
            if (iterator.hasNext()) throw new AssertionError("Duplicate export: " + name);
            String text = Files.readString(Files.move(file, dir.resolve(name + ".txt")));
            expect(text, "[GPU / Driver]", "[GPU]", "[Telemetry]", "[Active Settings]", "[Per-Patch Hit Counters]", "Load order:",
                    "Intel OpenGL ICD: ", "Runtime hook check: ", "frameStreamPutBarrier=", "[Alchemist Path]",
                    "glass_water.comp=SKIPPED", "alchemistIndirect=", "source=",
                    "calls[mesh=0,slots=0,models=0,packs=0,shells=0] draws[mesh=0,slots=0,models=0,packs=0,shells=0] disabled=none");
            expect(text, "[One-Frame Capture]", "[Viewpoint Runtime]", "[Shadow Cascade FBOs]", "[Vehicles / SSBO / MDI]", "[Surface / G-buffer]");
            expect(text, "vehicleGlassEarlyZ=0", "vehicleMaterialOpt=0");
            expect(text, "captured frame", "session counters", "latest profiler interval", "skipInvisibleLayers requested=false",
                    "direct[submissions=0,commands=0,uploads=0,bytes=0]",
                    "fenceAttempts=0", "finishEntered=0", "finishReturned=0");
            for (String stale : new String[]{"Dedicated BO", "dedicated_bo", "offsetMax=", "orphans=", "fenceWaits="})
                if (text.contains(stale)) throw new AssertionError(name + ": obsolete indirect diagnostic " + stale);
            int start = text.indexOf("[Alchemist Path]");
            if (text.substring(start, text.indexOf("\n[", start)).contains("ringBytes="))
                throw new AssertionError(name + ": obsolete ringBytes= in [Alchemist Path]");
            String header = "[Viewpoint GPU Parts]";
            if (name.equals("scene")) {
                expect(text, header, "[Viewpoint Scene Counters]", "lamp lists: 14.0 lamps, 8.0 listed", "lamp shadows: 2 of 4",
                        "shell blocks=12", "bandVertices=456789", "Captured lamp counts: unavailable");
            } else {
                String reason = name.equals("inactive") ? "unchecked ABI" : "no 10s profiler sample yet (warming up or not in 3D)";
                expect(text, String.join(System.lineSeparator(), "", "", header, "Status: unavailable (" + reason + ")", ""));
                if (!name.equals("inactive")) expect(text, "[Viewpoint Scene Counters]", "shell blocks=0", "bandVertices=0");
            }
            if (text.indexOf(header) != text.lastIndexOf(header)) throw new AssertionError("Duplicate profiler section");
            if (text.contains(System.getProperty("user.home")) || text.contains("TestUser") || text.contains("123456789") || text.contains("987654321"))
                throw new AssertionError("Private data in report");
            return text;
        }
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        Path home = Path.of(System.getProperty("user.home"));
        if (!home.getFileName().toString().startsWith("work-")) throw new AssertionError("Run via scripts/build.ps1 in a disposable home");
        Path dir = Files.createDirectories(home.resolve("Zomboid"));
        if (args.length > 0) {
            expect(export(dir, "inactive"), "ArcFrame: INACTIVE \u00b7 " + args[0], "Telemetry: disabled");
            System.out.println("PASS: export without startup worker, " + args[0]);
            return;
        }
        Main.main(args);
        String b580 = "Intel(R) Arc(TM) B580 Graphics";
        field(ArcGpu.class, "vendor").set(null, "Intel");
        field(ArcGpu.class, "renderer").set(null, b580);
        field(ArcGpu.class, "glVersion").set(null, "4.6.0 - Build 32.0.101.9261");
        field(ArcGpu.class, "adapter").set(null, ArcGpu.identify("Intel", b580));
        field(ArcGpu.class, "probed").setBoolean(null, true);
        field(FrameStreamSync.class, "bufferField").set(null, field(ArcGpu.class, "maxFragUnits"));
        ArcDiagnostics.onFrameEnd();
        ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_RESERVE_WRAP);
        ArcDiagnostics.noWrapFence();
        GpuTelemetry.setEnabled(true);
        String source = "PDH / GL LUID 0x9c51";
        GpuTelemetry.publish(0x9c51, source, 8143, 12118, 6043, 62, 53);
        GpuTelemetry.publish(0x9c51, source, 7300, 12118, 5100, 48.9, 41.5);
        var sample = GpuTelemetry.snapshot(System.nanoTime());
        debugLine();
        if (field(ViewpointProfilerBridge.class, "cached").get(null) != null)
            throw new AssertionError("Profiler queried before an on-demand export");
        String fresh = export(dir, "fresh");
        if (fresh.contains("compute:live_pose_receive")) throw new AssertionError("retired counter in report");
        expect(fresh, "compute:live_pose_blend", "compute:baked_pose_receive");
        expect(fresh, "GL_VENDOR: Intel", "GL_RENDERER: " + b580, "GL_VERSION: 4.6.0 - Build 32.0.101.9261",
                "Model: B580", "Series: B-series (Battlemage)", "ArcFrame: ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage",
                "active=false, forced=false", "alchemistIndirect=direct active=false source=default", "pingPong=false",
                "alchemistVehicleShader requested=full source=default observed=NOT SEEN",
                "Ring Wraps:      count=1, completedWaits=0,", "noFence=1",
                "None detected", "other patches may be present", "Source / LUID: " + source, "Sample age:",
                "card 7300 / 12118 MiB; game 5100 MiB", "card 48.9%; game 41.5%", sample.peaks(), "Peak window:",
                "saved pointer nonzero", "native context unverified", "Runtime hook check: pending");
        var profile = field(viewpoint.platform.Profile.class, "report");
        String oldReport = viewpoint.platform.Profile.report();
        try {
            profile.set(null, "60 fps | gpu ms far 1.0 (1.0) | lamp lists 14.0 lamps, 8.0 listed | lamp shadows 2 of 4");
            viewpoint.platform.Profile.shellsInView = 12;
            viewpoint.platform.Profile.bandVertices = 456789;
            export(dir, "scene");
        } finally {
            profile.set(null, oldReport);
            viewpoint.platform.Profile.shellsInView = 0;
            viewpoint.platform.Profile.bandVertices = 0;
        }
        // Verify async report freezes config, activation status, wrap waits, and GPU metadata alongside hook counters.
        var io = (ExecutorService) field(ArcDiagnostics.class, "IO").get(null);
        Field fVendor = field(ArcGpu.class, "vendor");
        Field fRenderer = field(ArcGpu.class, "renderer");
        Field fGlVersion = field(ArcGpu.class, "glVersion");
        Field fAdapter = field(ArcGpu.class, "adapter");
        Field fProbed = field(ArcGpu.class, "probed");
        Field fLimits = field(ArcGpu.class, "limits");
        Field fMaxFrag = field(ArcGpu.class, "maxFragUnits");
        Field fMaxComb = field(ArcGpu.class, "maxCombinedUnits");
        Field fWrapCount = field(ArcDiagnostics.class, "wrapCount");
        Field fTotalWrap = field(ArcDiagnostics.class, "totalWrapWaitNs");
        Field fMaxWrap = field(ArcDiagnostics.class, "maxWrapWaitNs");
        Field fLastWrap = field(ArcDiagnostics.class, "lastWrapWaitNs");
        Field fWaitsStarted = field(ArcDiagnostics.class, "waitsStarted");
        Field fWaitStartedNs = field(ArcDiagnostics.class, "waitStartedNs");
        Field fLastWait = field(ArcDiagnostics.class, "lastWait");
        boolean prevEnabled = ArcConfig.enabled;
        boolean prevFrameStreamSync = ArcConfig.frameStreamSync;
        int prevFailedGroups = ArcConfig.failedGroups();
        int prevRingSizeMiB = ArcConfig.ringSizeMiB;
        boolean prevShadowBarriers = ArcConfig.shadowBarriers;
        String prevDebugScope = ArcConfig.debugScope;
        Object prevVendor = fVendor.get(null);
        Object prevRenderer = fRenderer.get(null);
        Object prevGlVersion = fGlVersion.get(null);
        Object prevAdapter = fAdapter.get(null);
        boolean prevProbed = fProbed.getBoolean(null);
        Object prevLimits = fLimits.get(null);
        int prevMaxFrag = fMaxFrag.getInt(null);
        int prevMaxComb = fMaxComb.getInt(null);
        long prevWrapCount = fWrapCount.getLong(null);
        long prevTotalWrap = fTotalWrap.getLong(null);
        long prevMaxWrap = fMaxWrap.getLong(null);
        long prevLastWrap = fLastWrap.getLong(null);
        long prevWaitsStarted = fWaitsStarted.getLong(null);
        long prevWaitStartedNs = fWaitStartedNs.getLong(null);
        Object prevLastWait = fLastWait.get(null);
        String frozen;
        String unprobedFrozen;
        try {
            fLimits.set(null, "arrayLayers=2048 ssboBindings=64 MDI=true copyImage=true");
            fMaxFrag.setInt(null, 32);
            fMaxComb.setInt(null, 192);
            var gate = new java.util.concurrent.CountDownLatch(1);
            var blocked = io.submit(() -> gate.await(5, TimeUnit.SECONDS));
            try {
                ArcConfig.enabled = true;
                ArcConfig.frameStreamSync = true;
                ArcConfig.ringSizeMiB = 256;
                ArcConfig.shadowBarriers = true;
                viewpoint.platform.ShaderPacks.useBuiltIn("vivid");
                var selected = viewpoint.platform.ShaderPacks.active();
                ShaderFix.patchLook("changed", selected.pack);
                ShaderFix.observeModel("custom", selected.pack);
                ArcBridge.setDiagnostics(false, "all", 15, false);
                ArcBridge.setDiagnostics(false, "all", 15, true);
                if (Capture.captureArmed) Capture.pending.expire(System.nanoTime() + 2_100_000_000L);
                // Mutate settings, wrap waits, and GPU metadata while IO is still blocked before writeReport executes.
                viewpoint.platform.ShaderPacks.useBuiltIn("somber");
                ArcConfig.disableGroup(ArcConfig.GRP_WORLD, new IllegalStateException("glMemoryBarrier"));
                ArcConfig.enabled = false;
                ArcConfig.frameStreamSync = false;
                ArcConfig.frameStreamPutBarrier = false;
                ArcConfig.ringSizeMiB = 64;
                ArcConfig.shadowBarriers = false;
                ArcConfig.debugScope = "shaders";
                ArcBridge.setAlchemistIndirectMode("stock");
                ArcBridge.setAlchemistVehicleShader("early_z");
                ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_RESERVE_WRAP);
                ArcDiagnostics.beginWrapWait();
                ArcDiagnostics.recordWrapWait(12_500_000L);
                fVendor.set(null, "OtherVendor");
                fRenderer.set(null, "Other Renderer");
                fGlVersion.set(null, "4.5.0 - Build 99.0.0.1");
                fAdapter.set(null, ArcGpu.identify("OtherVendor", "Other Renderer"));
                fLimits.set(null, "arrayLayers=1 ssboBindings=1 MDI=false copyImage=false");
                fMaxFrag.setInt(null, 8);
                fMaxComb.setInt(null, 16);
            } finally {
                gate.countDown();
            }
            if (!blocked.get()) throw new AssertionError("IO latch timed out");
            io.submit(() -> {}).get(5, TimeUnit.SECONDS);
            try (var files = Files.newDirectoryStream(dir, "viewpoint-arc-report-*.txt")) {
                var it = files.iterator();
                if (!it.hasNext()) throw new AssertionError("No export: frozen");
                Path file = it.next();
                if (it.hasNext()) throw new AssertionError("Duplicate export: frozen");
                frozen = Files.readString(Files.move(file, dir.resolve("frozen.txt")));
            }

            // Also verify concurrent GPU probe completion while IO is blocked cannot produce contradictory GPU fields.
            ArcConfig.enabled = true;
            ArcConfig.frameStreamSync = true;
            ArcConfig.ringSizeMiB = 256;
            ArcConfig.shadowBarriers = true;
            ArcConfig.debugScope = "all";
            fProbed.setBoolean(null, false);
            var probeGate = new java.util.concurrent.CountDownLatch(1);
            var probeBlocked = io.submit(() -> probeGate.await(5, TimeUnit.SECONDS));
            try {
                ArcBridge.setDiagnostics(false, "all", 15, false);
                ArcBridge.setDiagnostics(false, "all", 15, true);
                if (Capture.captureArmed) Capture.pending.expire(System.nanoTime() + 2_100_000_000L);
                fVendor.set(null, "Intel");
                fRenderer.set(null, b580);
                fGlVersion.set(null, "4.6.0 - Build 32.0.101.9261");
                fAdapter.set(null, ArcGpu.identify("Intel", b580));
                fLimits.set(null, "arrayLayers=2048 ssboBindings=64 MDI=true copyImage=true");
                fMaxFrag.setInt(null, 32);
                fMaxComb.setInt(null, 192);
                fProbed.setBoolean(null, true);
            } finally {
                probeGate.countDown();
            }
            if (!probeBlocked.get()) throw new AssertionError("Probe IO latch timed out");
            io.submit(() -> {}).get(5, TimeUnit.SECONDS);
            try (var files = Files.newDirectoryStream(dir, "viewpoint-arc-report-*.txt")) {
                var it = files.iterator();
                if (!it.hasNext()) throw new AssertionError("No export: unprobed-frozen");
                Path file = it.next();
                if (it.hasNext()) throw new AssertionError("Duplicate export: unprobed-frozen");
                unprobedFrozen = Files.readString(Files.move(file, dir.resolve("unprobed-frozen.txt")));
            }
            expect(export(dir, "failed-world"), "ArcFrame: DEGRADED \u00b7 world barriers failed",
                    "Failed GL groups (session): world");
            ArcConfig.disableGroup(ArcConfig.GRP_FRAMESTREAM, new IllegalStateException("glFenceSync"));
            expect(export(dir, "failed-stream"), "ArcFrame: INACTIVE \u00b7 FrameStream failed",
                    "Failed GL groups (session): FrameStream, world", "GL Sync Active:  false", "frameStreamSync=true");
        } finally {
            field(ArcConfig.class, "failedGroups").setInt(null, prevFailedGroups);
            ArcConfig.enabled = prevEnabled;
            ArcConfig.frameStreamSync = prevFrameStreamSync;
            ArcConfig.frameStreamPutBarrier = true;
            ArcConfig.ringSizeMiB = prevRingSizeMiB;
            ArcConfig.shadowBarriers = prevShadowBarriers;
            ArcConfig.debugScope = prevDebugScope;
            fVendor.set(null, prevVendor);
            fRenderer.set(null, prevRenderer);
            fGlVersion.set(null, prevGlVersion);
            fAdapter.set(null, prevAdapter);
            fProbed.setBoolean(null, prevProbed);
            fLimits.set(null, prevLimits);
            fMaxFrag.setInt(null, prevMaxFrag);
            fMaxComb.setInt(null, prevMaxComb);
            fWrapCount.setLong(null, prevWrapCount);
            fTotalWrap.setLong(null, prevTotalWrap);
            fMaxWrap.setLong(null, prevMaxWrap);
            fLastWrap.setLong(null, prevLastWrap);
            fWaitsStarted.setLong(null, prevWaitsStarted);
            fWaitStartedNs.setLong(null, prevWaitStartedNs);
            fLastWait.set(null, prevLastWait);
        }
        expect(frozen.toLowerCase(java.util.Locale.ROOT), "selected pack: vivid", "lib/look.glsl: stock",
                "model.vert: skipped: skin and position guard, pattern mismatch", "model skinning=not seen");
        expect(frozen, "[Settings profile]", "Profile: Battlemage", "alchemistIndirectMode=inactive", "Restart required: arcSafe",
                "Experimental: skipInvisibleLayers", "showStatusToast=false, fullGpuTelemetry=true");
        expect(frozen, "ArcFrame: ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", "GL Sync Active:  true",
                "Failed GL groups (session): none", "alchemistVehicleShader requested=full source=default observed=NOT SEEN",
                "GL_VENDOR: Intel", "GL_RENDERER: " + b580, "GL_VERSION: 4.6.0 - Build 32.0.101.9261",
                "Driver build: 32.0.101.9261", "Capabilities:    arrayLayers=2048 ssboBindings=64 MDI=true copyImage=true",
                "Texture Units:   frag=32, combined=192",
                "Ring Wraps:      count=1, completedWaits=0, totalWait=0.00 ms, maxWait=0.00 ms",
                "Wrap wait results: started=0, completed=0,",
                "enabled=true, intelOnly=true", "frameStreamSync=true (ringSizeMiB=256, 3-fence)",
                "shadowBarriers=true", "debugScope=all", "frameStreamPutBarrier=true", "alchemistIndirect=direct active=false source=default");
        if (frozen.contains("enabled=false") || frozen.contains("ringSizeMiB=64") || frozen.contains("debugScope=shaders")
                || frozen.contains("completedWaits=1") || frozen.contains("12.50 ms")
                || frozen.contains("OtherVendor") || frozen.contains("Other Renderer") || frozen.contains("99.0.0.1")
                || frozen.contains("frag=8")) {
            throw new AssertionError("Later config, wrap-wait, or GPU changes leaked into frozen async report");
        }
        expect(unprobedFrozen, "Probed:          false", "GL_VENDOR: unknown", "GL_RENDERER: unknown",
                "GL_VERSION: unknown", "Model: unknown", "Series: unknown",
                "Capabilities:    N/A", "Texture Units:   N/A", "Intel Arc Match: N/A");
        if (unprobedFrozen.contains(b580) || unprobedFrozen.contains("32.0.101.9261") || unprobedFrozen.contains("frag=32")) {
            throw new AssertionError("Concurrent GPU probe completion leaked into unprobed async report");
        }
        if (field(GpuTelemetry.class, "latest").get(null) != sample || field(GpuTelemetry.class, "requestedAt").getLong(null) != 0)
            throw new AssertionError("Export triggered sampling");
        field(GpuTelemetry.class,"latest").set(null,new GpuTelemetry.Snapshot(System.nanoTime()-4_000_000_000L,source,
                sample.vram(),sample.gameVram(),sample.load(),sample.gameLoad(),sample.peaks(),sample.peakStart(),true,7300,12118,5100));
        String stale=export(dir,"stale");
        expect(stale,"[Memory Diagnostics]","N/A (Stale sample)");
        if (stale.contains("7300 /")) throw new AssertionError("stale memory");
        Class.forName("viewpoint.platform.ImGuiFrame").getMethod("afterApproval").invoke(null);
        field(GpuTelemetry.class, "latest").set(null, GpuTelemetry.Snapshot.empty("Counters unavailable: IllegalStateException"));
        String unavailable = export(dir, "unavailable");
        expect(unavailable, "Telemetry: unavailable (Counters unavailable: IllegalStateException)", "saved pointer zero");
        GpuTelemetry.publish(0x9c51, "PDH error 0x42", -1, 12118, -1, -1, -1);
        expect(export(dir, "error"), "Telemetry: unavailable (PDH error 0x42)");
        GpuTelemetry.publish(0xabcd, "PDH / DXGI name, LUID 0xabcd", 512, -1, -1, 0, -1);
        expect(export(dir, "partial"), "LUID 0xabcd", "card 512 / N/A MiB; game N/A", "card 0.0%; game N/A",
                "Sampled peaks: 512 MiB card, N/A game, 0.0% card load");
        GpuTelemetry.setEnabled(false);
        ArcConfig.enabled = false;
        String off = export(dir, "off");
        expect(off, "Telemetry: disabled", "ArcFrame: INACTIVE \u00b7 enabled=false");
        ArcConfig.enabled = true;
        for (String model : new String[]{"B580", "B570"}) {
            fAdapter.set(null, ArcGpu.identify("Intel", "Intel Arc " + model + " Graphics"));
            String line = debugLine();
            expect(line, "cpuInterval[mode=" + ArcConfig.indirect.label() + " n=0/256");
            if (line.contains("alchemistIndirect=") || line.contains(" rot=") || line.contains(" waitMax=") || line.contains(" disabled="))
                throw new AssertionError(line);
        }
        ArcBridge.setAlchemistIndirectMode("direct");
        for (String code : new String[]{"A750", "A770"}) {
            String name = "Intel(R) Arc(TM) " + code + " Graphics";
            field(ArcGpu.class, "renderer").set(null, name);
            field(ArcGpu.class, "adapter").set(null, ArcGpu.identify("Intel", name));
            expect(export(dir, code), "Model: " + code, "Series: A-series (Alchemist)", "ArcFrame: EXPERIMENTAL", "Telemetry: disabled",
                    "active=true, forced=false", "alchemistIndirect=direct active=true source=ui", "pingPong=true",
                    "alchemistVehicleShader requested=early_z source=ui observed=NOT SEEN",
                    "slotsMiB=0.0/0.0, rotations=0, waits=0");
        }
        ArcDiagnostics.poolStats = new ArcDiagnostics.PoolStats(1, 2, 17, 15, 20_000_000L, 3_456_000L);
        for (String mode : new String[]{"stock", "direct"}) {
            ArcBridge.setAlchemistIndirectMode(mode);
            String line = debugLine();
            expect(line, "cpuInterval[mode=" + ArcConfig.indirect.label() + " n=0/256");
            if (!line.endsWith("alchemistIndirect=" + mode + " rot=17 waitMax=3.46ms")) throw new AssertionError(line);
        }
        ArcConfig.indirect.disabledSites = 5;
        expect(debugLine(), "waitMax=3.46ms disabled=meshMultiDraw,modelBatchesIssue");
        ArcBridge.setAlchemistIndirectMode("stock");
        ArcBridge.setAlchemistVehicleShader("off");
        expect(export(dir, "stock"), "alchemistIndirect=stock active=false source=ui", "alchemistVehicleShader requested=off source=ui observed=NOT SEEN");
        ArcBridge.setAlchemistIndirectMode("direct");
        GpuTelemetry.setEnabled(true);
        field(ArcGpu.class, "renderer").set(null, "Intel Arc Graphics");
        field(ArcGpu.class, "adapter").set(null, ArcGpu.identify("Intel", "Intel Arc Graphics"));
        String waiting = export(dir, "waiting");
        expect(waiting, "Model: unknown", "Series: Arc (series unknown)", "Telemetry: waiting");
        for (String text : new String[]{unavailable, off, waiting}) {
            if (text.contains("7300 /") || text.contains("48.9%") || text.contains("Sampled peaks:")) throw new AssertionError("Old data");
        }
        Patch_WorldRendererBegin.exit(0L, false, null);
        Patch_WorldRendererBegin.exit(0L, true, new IllegalStateException());
        for (int i = 1; i < 119; i++) ArcDiagnostics.onFrameEnd();
        expect(export(dir, "warming-up"), "Runtime hook check: pending");
        ArcDiagnostics.onFrameEnd();
        expect(export(dir, "missing-begin"), "Runtime hook check: WARNING: 0 hits: WorldRenderer.begin, FrameStream.put");
        Patch_WorldRendererBegin.exit(0L, true, null);
        io.submit(ArcDiagnostics::checkRuntimeHooks).get(5, TimeUnit.SECONDS);
        String missing = "FrameStream.put, Shadows, World, Compute, FrameBetween.taken";
        expect(ArcBridge.statusLine(), "DEGRADED - 0 hits: " + missing);
        expect(export(dir, "missing-hooks"), "Runtime hook check: WARNING: 0 hits: " + missing, "ArcFrame: DEGRADED");
        ArcConfig.disableGroup(ArcConfig.GRP_SHADOWS, new IllegalStateException("test"));
        expect(export(dir, "failed-hooks"), "Runtime hook check: WARNING: 0 hits: FrameStream.put, World, Compute",
                "Failed GL groups (session): shadows");
        field(ArcConfig.class, "failedGroups").setInt(null, prevFailedGroups);
        ArcConfig.frameStreamPutBarrier = false;
        ArcConfig.shadowBarriers = ArcConfig.worldBarriers = ArcConfig.computeBarriers = false;
        ArcBridge.setDisableFrameBetween(false);
        expect(export(dir, "disabled-hooks"), "Runtime hook check: OK", "frameStreamPutBarrier=false");
        ArcConfig.frameStreamPutBarrier = true;
        ArcConfig.shadowBarriers = ArcConfig.worldBarriers = ArcConfig.computeBarriers = true;
        ArcBridge.setDisableFrameBetween(true);
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_PUT);
        ArcDiagnostics.hit(ArcDiagnostics.P_SHADOW_DRAW);
        ArcDiagnostics.hit(ArcDiagnostics.P_FLOOR_PLAN);
        ArcDiagnostics.hit(ArcDiagnostics.P_BAKED_POSE_RECEIVE);
        expect(export(dir, "missing-taken"), "Runtime hook check: WARNING: 0 hits: FrameBetween.taken");
        if (!Patch_FrameBetweenTaken.enter(null)) throw new AssertionError("FrameBetween null guard");
        var decoupled = field(Class.forName("viewpoint.FrameBetween"), "decoupled");
        decoupled.setBoolean(null, true); // Even stale state from a previous world must not trigger during loading.
        inactive(dir, "loading");
        zombie.GameWindow.states.current = zombie.gameStates.IngameState.instance;
        viewpoint.core.View.enabled = false;
        inactive(dir, "isometric");
        viewpoint.core.View.enabled = true;
        viewpoint.core.View.thirdPerson = true;
        inactive(dir, "third-person");
        viewpoint.core.View.thirdPerson = false;
        zombie.network.GameClient.client = true;
        inactive(dir, "multiplayer");
        zombie.network.GameClient.client = false;
        zombie.network.GameServer.server = true;
        inactive(dir, "multiplayer-server");
        zombie.network.GameServer.server = false;
        decoupled.setBoolean(null, false);
        inactive(dir, "debug-frameBetween-off");
        decoupled.setBoolean(null, true);
        zombie.core.opengl.RenderThread.setWaitForRenderState(true);
        inactive(dir, "waiting-for-state");
        zombie.core.opengl.RenderThread.setWaitForRenderState(false);
        io.submit(ArcDiagnostics::checkRuntimeHooks).get(5, TimeUnit.SECONDS);
        expect(ArcBridge.statusLine(), "DEGRADED - 0 hits: FrameBetween.frame");
        expect(export(dir, "missing-frame"), "Runtime hook check: WARNING: 0 hits: FrameBetween.frame");
        String cleared = io.submit(() -> {
            Patch_FrameBetweenFrame.enter(false);
            Patch_FrameBetweenFrame.enter(true);
            zombie.core.opengl.RenderThread.setWaitForRenderState(true);
            return logLine("checkRuntimeHooks", "[ArcFrame] Runtime hook check:");
        }).get(5, TimeUnit.SECONDS);
        if (!cleared.equals("[ArcFrame] Runtime hook check: OK")) throw new AssertionError(cleared);
        if (ArcDiagnostics.count(ArcDiagnostics.P_FRAME_BETWEEN_FRAME) != 2) throw new AssertionError("frame entries");
        ArcBridge.setDisableFrameBetween(false);
        if (Patch_FrameBetweenTaken.enter(null) || ArcDiagnostics.count(ArcDiagnostics.P_FRAME_BETWEEN_TAKEN) != 2)
            throw new AssertionError("FrameBetween.taken must count blocked and unblocked entries");
        ArcBridge.setDisableFrameBetween(true);
        if (!ArcDiagnostics.missingHooks().isEmpty()) throw new AssertionError("hook warning did not clear");
        String woven = export(dir, "woven");
        expect(woven, "Runtime hook check: OK");
        if (woven.contains("FrameBetween.frame: inactive")) throw new AssertionError("FrameBetween.frame already recorded two hits");
        System.out.println("PASS: FrameBetween mode gating, core warnings, frozen indirect mode and Alchemist-only debug suffix");
        String[] classes = {"viewpoint_arcpatch.Main", "arc_a750_stream.Main", "ars.opengl.fix.OpenGLFix"};
        for (int mask=1; mask<8; mask++) {
            for (int i=0;i<3;i++) {
                Path resource = home.resolve(classes[i].replace('.','/') + ".class");
                Files.createDirectories(resource.getParent());
                Files.deleteIfExists(resource);
                if ((mask & (1<<i)) != 0) Files.createFile(resource);
            }
            String conflict = export(dir, "markers-" + mask);
            expect(conflict, "ArcFrame: CONFLICT", "hook execution unverified");
            for (int i=0;i<3;i++) if (conflict.contains(classes[i]) != ((mask & (1<<i))!=0)) throw new AssertionError(mask);
            if (conflict.contains("active hook")) throw new AssertionError("Unverified hook");
        }
        System.out.println("PASS: cached B580 report, unknown model, disabled, unavailable, partial, missing context and classpath evidence");
    }
}
