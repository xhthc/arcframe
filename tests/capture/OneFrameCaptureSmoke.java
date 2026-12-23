package viewpoint_arc017;

import java.nio.file.*;
import java.nio.IntBuffer;
import java.util.List;
import org.lwjgl.opengl.GL11;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import viewpoint.core.View;
import static viewpoint.render.WorldRenderer.frame;
import static viewpoint.render.WorldRenderer.lowArrays;
import static org.lwjgl.opengl.GL11.*;

public class OneFrameCaptureSmoke {
    static final Path dir = Path.of(System.getProperty("user.home"), "Zomboid");
    static void check(boolean ok) { if (!ok) throw new AssertionError(Capture.status); }
    static void set(Class<?> c, String name, Object value) throws Exception {
        var field = c.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }
    static long diagnostic(String name) throws Exception {
        var field = ArcDiagnostics.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getLong(null);
    }
    static String report(String file, String... values) throws Exception {
        ArcDiagnostics.IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
        check(Capture.pending == null && !Capture.captureArmed && Capture.status.contains("saved"));
        try (var files = Files.list(dir)) {
            var all = files.toList();
            check(all.size() == 1);
            Path out = Files.move(all.getFirst(), dir.resolveSibling(file + ".txt"));
            String s = Files.readString(out);
            for (String section : new String[]{"One-Frame Capture","GPU / Driver","GPU","Telemetry","Active Settings","Per-Patch Hit Counters",
                    "Viewpoint Runtime","Shadow Cascade FBOs","Vehicles / SSBO / MDI","Surface / G-buffer","CPU Timings","Capture Overhead",
                    "FrameStream \u2014 Captured Frame","Performance Snapshot \u2014 Before Capture","Memory Diagnostics","Observed Passes",
                    "Upscaling / Frame Generation","Shader Patch Verification"}) check(s.contains("["+section+"]"));
            for (String value : values) if (!s.contains(value)) throw new AssertionError(file + ": missing " + value);
            check(!s.contains("TestUser") && !s.contains(System.getProperty("user.home")) && !s.contains("secret") && !s.contains("123456789"));
            Files.writeString(out,"SYNTHETIC TEST FIXTURE - no game, hardware or driver measurements\n" + s);
            return s;
        }
    }
    static long begin() {
        ArcBridge.dumpNow();
        check(Capture.captureArmed && Capture.finishing(frame) == 0);
        long id = Capture.begin(frame);
        check(id > 0);
        return id;
    }
    static void finish(long id) {
        Capture.began(id, true, null);
        check(Capture.finishing(frame) == id);
        Capture.finished(id, System.nanoTime());
    }
    static void surface() {
        var saved = new java.util.HashMap<>(state);
        var buffers = new java.util.HashMap<>(selection);
        Capture.event(2,frame,0);
        Capture.event(11,null,111);
        Capture.event(10,null,111);
        Capture.event(10,null,0);
        Capture.event(-2,null,0);
        check(saved.equals(state) && buffers.equals(selection));
    }
    static void vehicles(boolean material) throws Exception {
        vehicles(material,4295016456L);
    }
    static void vehicles(boolean material, long commandOffset) throws Exception {
        set(Class.forName("viewpoint.render.FrameStream"),"buffer",1302);
        Capture.event(12,frame,0);
        Capture.event(13,null,0);
        Capture.event(15,frame,0);
        Capture.upload(frame.instances,4295016448L);
        set(Class.forName("viewpoint.render.FrameStream"),"buffer",1303);
        Capture.upload(frame.commands,commandOffset);
        if (material) { Capture.event(16,null,0); Capture.event(16,null,0); }
        Capture.event(-15,null,0);
        Capture.event(14,null,2); Capture.event(-13,null,2); Capture.event(-12,null,0);
    }
    static void full(Runnable wovenIssue) throws Exception {
        reset();
        long base = System.nanoTime()-3_040_000_000L;
        ArcDiagnostics.recordFrameEnd(base);
        ArcDiagnostics.recordFrameEnd(base+10_000_000L);
        ArcDiagnostics.recordFrameEnd(base+40_000_000L);
        GpuTelemetry.setEnabled(true);
        GpuTelemetry.publish(1,"PDH",6000,8000,4000,50,45);
        ArcConfig.skyCloudBarriers = false;
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAME_GEN); // previous presentation confirms coverage
        CascadeProbe.created(frame,false);
        long id = begin();
        ArcDiagnostics.hit(ArcDiagnostics.P_SHADOW_DRAW);
        ArcDiagnostics.hit(ArcDiagnostics.P_CASCADE_COPY);
        Capture.post(false);
        ArcDiagnostics.hit(ArcDiagnostics.P_UPSCALE_RUN);
        ArcDiagnostics.hit(ArcDiagnostics.P_UPSCALE_RUN);
        Capture.event(1,null,0); Capture.event(-1,null,0);
        int[] released = lowArrays.set(1,null), page = lowArrays.set(2,new int[]{111,1,33});
        surface();
        lowArrays.set(1,released);
        lowArrays.set(2,page);
        if (wovenIssue == null) vehicles(true);
        else {
            Capture.event(12,frame,0); Capture.event(13,null,0);
            wovenIssue.run();
            Capture.event(14,null,2); Capture.event(-13,null,2); Capture.event(-12,null,0);
        }
        Capture.event(3,null,0); Capture.event(-3,null,0);
        Capture.event(4,null,0); Capture.event(-4,null,0);
        Capture.began(id,true,null);
        check(Capture.finishing(frame)==id);
        long beforeSync=System.nanoTime();
        FrameStreamSync.frameEnded();
        Capture.finished(id,beforeSync);
        long ended = diagnostic("lastFrameNs");
        check(!Capture.consumeFrameTainted());
        check(ended >= beforeSync && diagnostic("frameCount") == 4);
        check(ArcConfig.indirect.intervals.snapshot().equals(new FrameIntervals.Stats(2,30_000_000L,30_000_000L,30_000_000L)));
        check(diagnostic("frameSpikeCount") == 1 && diagnostic("longGapCount") == 0 && diagnostic("maxFrameNs") == 30_000_000L);
        ArcDiagnostics.recordFrameEnd(ended + 8_000_000L);
        check(java.util.Arrays.equals(ArcConfig.indirect.intervals.copy(), new long[]{10_000_000L,30_000_000L,8_000_000L}));
        System.out.println("PASS: capture excluded from percentiles, spikes and gaps; next interval starts at capture end");
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAME_GEN);
        report("complete", "low.arrays=3 active=2 free=1 textureIDs.nonzero=2 surfaceIDs.nonzero=1",
                "detail.arrays=2 active=2 free=0 textureIDs.nonzero=1 surfaceIDs.nonzero=2",
                "capture=complete frameIndex=77", "source=creation", "valid=9/9", "stateRestored=true", "wallArrays.nonzero=2",
                "floorBind.nonzero=1 zero=1", "uFloorPages wall requested ID=111 unit=41 actual=111 match=true inWallArrays=true",
                "uFloorPages floor requested ID=111 unit=41 actual=111 match=true inFloorSlices=true",
                "candidates=2 prepared=2 selected=2", "runs=2 commands=2",
                "CPU checkedRuns=2 checkedCommands=2 truncated=false runErrors=0 commandErrors=0",
                "cmd1=[180,1,1,1,1] instanceBounds=true run=1 EBO.bounds=unavailable", "firstRunEboBounds=true",
                "selectionMatchesInstances=true", "recordBounds=true", "instanceUploadFits=true",
                wovenIssue == null ? "offset=4295016448" : "binding6 buffer=101 offset=0",
                wovenIssue == null ? "expectedOffset=4295016456" : "alchemistIndirect=" + ArcConfig.alchemistIndirectMode() + "(forced) active=true",
                wovenIssue == null ? "glFenceSync=" : "glFenceSync=skipped (ping-pong fences on rotation)",
                wovenIssue == null ? "indirectBuffer=1303" : "calls[mesh=0,slots=0,models=1,packs=0,shells=0] draws[mesh=0,slots=0,models=2,packs=0,shells=0] disabled=none",
                wovenIssue != null && ArcConfig.alchemistDirectDrawActive() ? "indirectBuffer=0 direct" : "commandUploadFits=true",
                "VehiclePass.material.exit", "cmd0=[1320,1,100,-4,0]", "draws.count*272=24480", "offsetMatch=false", "expected=0 (no skinned bones)",
                "frameBytes=1835008", "[Performance Snapshot \u2014 Before Capture]",
                "mode=" + ArcConfig.indirect.label() + " n=2/256 mean=20.00 ms median=20.00 ms", "estimatedWorldFPS=50.00", "shadows:cascade_copy delta=1", "sky:cloud_trace delta=unavailable",
                "post:upscale_run delta=2", "post:frame_gen delta=0", "not observed in capture window", "[Shader Patch Verification]",
                "utilization=75.0%", "remaining=2000 MiB", "otherEstimate=2000 MiB", "textureCompression=true",
                "SceneData: lightCount=37 lampShadowCount=9", "LampLists: frames=8 handed=177 kept=88", "entries=239 most=11",
                "LampShadows: frames=7 count=6 slots=8 size=512 facesDrawn=12 worldsDrawn=8 posesDrawn=4");
        check(reads==18 && frame.instances.position()==2 && frame.commands.position()==10);
        check(java.util.Collections.frequency(calls,"fence") == (wovenIssue == null ? 1 : 0));
        for (int i=8;i<=9;i++) for (int p=0x90D3; p<=0x90D5; p++)
            check(java.util.Collections.frequency(calls, (p==0x90D3 ? "i:" : "l:")+p+":"+i)==1);
        // The two dedicated model runs each save binding 6 (buffer, offset, stride) for restoration.
        boolean dedicated = wovenIssue != null && ArcConfig.alchemistDedicatedIndirectActive();
        check(calls.stream().filter(s -> s.startsWith("i:") || s.startsWith("l:")).count()==(dedicated ? 18 : 12));
        check(java.util.Collections.frequency(calls,"get:"+0x8F43)==(dedicated ? 2 : 1)
                && java.util.Collections.frequency(calls,"i:"+0x8F4F+":6")== (dedicated ? 3 : 1));
    }

    static void stockWrapAndPartial() throws Exception {
        reset();
        long id=begin(); FrameStreamSync.beforeReserve(32,4); finish(id);
        report("wrap","wrap=true wraps=1 clientWait=1 lastResult=0x911B", "finishFallback=1 returned=1");
        check(calls.equals(java.util.List.of("wait","finish")));
        int previous = ArcConfig.failedGroups();
        id = begin();
        set(ArcConfig.class, "failedGroups", previous | (1 << ArcConfig.GRP_SKY));
        finish(id);
        set(ArcConfig.class, "failedGroups", previous);
        String disabled = report("observer-failure", "air_luts_skylight delta=unavailable (observer disabled)");
        check(!disabled.contains("frame_gen, air_luts_skylight"));
        reset(); changed=5;
        id=begin();
        Capture.event(1,null,0); Capture.event(-1,null,0);
        surface(); vehicles(false);
        Capture.event(3,null,0); Capture.event(-3,null,0);
        Capture.event(4,null,0); Capture.event(-4,null,0);
        Capture.began(id,true,null);
        check(Capture.finishing(frame)==id);
        long beforeSync=System.nanoTime(); FrameStreamSync.frameEnded(); Capture.finished(id,beforeSync);
        report("partial","capture=partial frameIndex=77","reason=pre-MDI probe not observed","both=5","stateRestored=true",
                "low.arrays=3 active=3 free=0 textureIDs.nonzero=3 surfaceIDs.nonzero=2");
        reset();
        int[] released=lowArrays.set(1,new int[2]);
        id=begin(); surface(); finish(id);
        lowArrays.set(1,released);
        report("short-slot","capture=partial","reason=surface arrays","low=unavailable (layout)","stateRestored=true");
        System.out.println("PASS: sparse floor arrays, released slot reuse and invalid layout");
        System.out.println("PASS: existing frameEnded, ring wrap, wait arguments, fallback and captured counters");
    }
    static void frozenHits() throws Exception {
        boolean prevEnabled = ArcConfig.enabled;
        boolean prevFrameStreamSync = ArcConfig.frameStreamSync;
        int prevRingSizeMiB = ArcConfig.ringSizeMiB;
        boolean prevViewEnabled = View.enabled;
        boolean prevIrisDrawn = viewpoint.render.WorldRenderer.irisDrawn;
        try {
            for (String result : new String[]{"complete", "partial", "skipped", "timed out"}) {
                View.enabled = false;
                ArcBridge.statusLine(); // establish the live hook baseline before re-entry
                View.enabled = !result.equals("skipped");
                var release = new CountDownLatch(1);
                var blocked = ArcDiagnostics.IO.submit(() -> release.await(5, TimeUnit.SECONDS));
                long[] expected = new long[ArcDiagnostics.COUNT];
                String text;
                try {
                    try {
                        if (result.equals("skipped")) ArcBridge.dumpNow();
                        else if (result.equals("timed out")) {
                            ArcBridge.dumpNow();
                            Capture.pending.expire(System.nanoTime()+2_100_000_000L);
                        } else {
                            long id = begin();
                            ArcDiagnostics.hit(ArcDiagnostics.P_SHADOW_DRAW);
                            viewpoint.render.WorldRenderer.irisDrawn = result.equals("complete");
                            Capture.began(id,true,null);
                            check(Capture.finishing(frame)==id);
                            long start = System.nanoTime();
                            if (result.equals("complete")) FrameStreamSync.frameEnded();
                            Capture.finished(id,start);
                            viewpoint.render.WorldRenderer.irisDrawn = false;
                        }
                        // Simulate the next frame and config mutation before the queued writer can read any counters or settings.
                        for (int i=0; i<expected.length; i++) {
                            expected[i] = ArcDiagnostics.count(i);
                            ArcDiagnostics.hit(i);
                        }
                        ArcConfig.enabled = false;
                        ArcConfig.frameStreamSync = false;
                        ArcConfig.ringSizeMiB = 64;
                        if (result.equals("complete")) {
                            View.enabled = false;
                            ArcBridge.statusLine(); // leaving 3D must not invalidate the queued report
                        }
                    } finally {
                        release.countDown();
                    }
                    check(blocked.get());
                    text = report("hits-"+result, "capture="+result,
                            "ArcFrame hits (session): world_finish="+expected[ArcDiagnostics.P_WORLD_FINISH]
                                    +"; framestream:put="+expected[ArcDiagnostics.P_FRAMESTREAM_PUT],
                            "enabled=true, intelOnly=true", "frameStreamSync=true (ringSizeMiB=256, 3-fence)",
                            "GL Sync Active:  true");
                } finally {
                    ArcConfig.enabled = prevEnabled;
                    ArcConfig.frameStreamSync = prevFrameStreamSync;
                    ArcConfig.ringSizeMiB = prevRingSizeMiB;
                    viewpoint.render.WorldRenderer.irisDrawn = false;
                }
                for (int i=0; i<expected.length; i++) {
                    String name = ArcDiagnostics.NAMES[i];
                    if (name != null && !text.contains(String.format("  %-28s : %d%n",name,expected[i])))
                        throw new AssertionError(result+": stale or late counter "+name);
                }
                if (result.equals("complete") || result.equals("partial"))
                    check(text.contains("shadows:shadow_pass delta=1 session="+expected[ArcDiagnostics.P_SHADOW_DRAW]));
                if (result.equals("complete")) check(text.contains("ArcFrame: ACTIVE \u00b7 OK \u00b7 B580"));
                if (result.equals("partial") || result.equals("timed out")) check(text.contains("WAITING 3D \u00b7 no hook yet"));
            }
        } finally {
            ArcConfig.enabled = prevEnabled;
            ArcConfig.frameStreamSync = prevFrameStreamSync;
            ArcConfig.ringSizeMiB = prevRingSizeMiB;
            View.enabled = prevViewEnabled;
            viewpoint.render.WorldRenderer.irisDrawn = prevIrisDrawn;
        }
        System.out.println("PASS: frozen HITS across report status, header, passes and all patch counters with delayed IO");
    }
    static void delivery() throws Exception {
        reset();
        Class<?> runtime = Class.forName("viewpoint_arc017.ArcCompatibility$Runtime");
        for (var status : ArcCompatibility.Status.values()) if (status!=ArcCompatibility.Status.CANDIDATE_42_23_0172) {
            set(runtime,"current",status);
            ArcBridge.dumpNow();
            CascadeProbe.created(frame,false);
            report(status.name(),"capture=skipped",status.supported ? "legacy ABI" : status.detail);
        }
        set(runtime,"current",ArcCompatibility.Status.CANDIDATE_42_23_0172);
        ArcConfig.enabled = false;
        ArcBridge.dumpNow(); CascadeProbe.created(frame,false);
        report("disabled","capture=skipped","enabled=false");
        ArcConfig.enabled = true;
        set(ArcGpu.class,"adapter",ArcGpu.identify("Other","Other"));
        ArcBridge.dumpNow(); CascadeProbe.created(frame,false);
        report("nonarc","capture=skipped","intelOnly");
        set(ArcGpu.class,"adapter",ArcGpu.identify("Intel","Intel Arc A750"));
        GLFW.context=0;
        ArcBridge.dumpNow(); check(Capture.begin(frame)==0);
        report("no-context","render context unavailable");
        GLFW.context=1;
        GL.getCapabilities().OpenGL43=false;
        ArcBridge.dumpNow(); check(Capture.begin(frame)==0); report("gl-version","render context unavailable");
        GL.getCapabilities().OpenGL43=true;
        Capture.consumeFrameTainted(); // Earlier synthetic frames skipped frameEnded().
        ArcBridge.dumpNow();
        var foreign=Thread.ofPlatform().start(() -> Capture.begin(frame));
        foreign.join(); report("wrong-thread","render context unavailable");
        if (Capture.consumeFrameTainted()) throw new AssertionError("Rejected worker begin excluded the next render interval");
        long id = begin(); GLFW.context=2;
        Capture.began(id,true,null);
        report("change","context changed");
        id=begin(); Capture.began(id,false,new IllegalStateException("TestUser"));
        report("throw","begin exception");
        check(calls.isEmpty());
        id=begin(); Capture.began(id,true,null);
        Capture.finishFailed(Capture.finishing(frame)); report("finish-error","finish exception");
        id=begin(); Capture.began(id,true,null);
        check(Capture.finishing(new Object())==0);
        report("scene","scene changed");
        ArcBridge.dumpNow();
        View.enabled=false;
        Capture.pending.expire(System.nanoTime()+2_100_000_000L);
        report("left-before-begin","capture=aborted","reason=left 3D","lastStage=waiting");
        View.enabled=true;
        id=begin(); check(Capture.begin(frame)==0); report("next-begin","next begin before finish");
        id=begin(); Capture.began(id,true,null);
        frame.index++;
        check(Capture.finishing(frame)==0);
        report("index","frame index changed");
        for (int i=0; i<10; i++) {
            id = begin(); Capture.began(id,true,null);
            check(Capture.finishing(frame)==id);
            var old = Capture.pending;
            var start = new CountDownLatch(1);
            Thread timer = Thread.ofPlatform().start(() -> {
                try { start.await(); } catch (InterruptedException ex) { throw new AssertionError(ex); }
                old.expire(System.nanoTime()+6_000_000_000L);
            });
            start.countDown();
            Capture.finished(id,System.nanoTime());
            timer.join();
            String s = report("race-"+i,"requestId="+id);
            check(s.contains("capture=partial") || s.contains("finish timeout"));
        }
        reset();
        check(Capture.begin(frame)==0); Capture.event(2,frame,0); Capture.event(-2,null,0);
        Capture.event(11,null,111); Capture.event(10,null,12); vehicles(true);
        check(Capture.finishing(frame)==0 && calls.isEmpty());
        System.out.println("PASS: disabled/ABI/context gates, changed frame, 10 finish races, idle path");
    }

    static void shaderChecks() throws Exception {
        check(java.util.Arrays.stream(ShaderFix.snapshot()).allMatch("NOT SEEN"::equals));
        for (String name : new String[]{"lib/epipolar.glsl","model.vert","mesh.vert","shadow.vert","upscale_inputs.frag"}) {
            try (var in=OneFrameCaptureSmoke.class.getResourceAsStream("/viewpoint/shaders/"+name)) {
                String original=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
                check(original == ShaderFix.patchShader("not-" + name,original));
                check(original == ShaderFix.patchShader("custom/" + name,original));
                String patched = ShaderFix.patchShader(name,original);
                check(!original.equals(patched));
                if (name.equals("model.vert")) {
                    Object pack = FrameFields.get("platform.ShaderPacks", "active");
                    check(ArcBridge.shaderWarning("model").equals("NOT SEEN"));
                    ShaderFix.observeModel(original, pack);
                    check(ArcBridge.shaderWarning("model").equals("pattern matched"));
                    ShaderFix.observeModel(patched, pack);
                    check(ArcBridge.shaderWarning("model").equals("already present"));
                    ShaderFix.observeModel(original.replace("void skin(", "void custom("), pack);
                    check(ArcBridge.shaderWarning("model").equals("SKIPPED: skin, pattern mismatch"));
                    ShaderFix.observeModel(original.replace("gl_Position =", "position ="), pack);
                    check(ArcBridge.shaderWarning("model").equals("SKIPPED: position guard, pattern mismatch"));
                    ShaderFix.observeModel("custom", pack);
                    check(ArcBridge.shaderWarning("model").contains("skin and position guard"));
                    ArcConfig.modelSkinFix = false;
                    ShaderFix.observeModel("custom", pack);
                    check(ArcBridge.shaderWarning("model").equals("stock"));
                    ArcConfig.modelSkinFix = true;
                    ShaderFix.observeModel(patched, pack);
                }
            }
        }
        for (int i=0;i<6;i++) if (!ShaderFix.snapshot()[i].equals("APPLIED")) throw new AssertionError(i);
        String out=ShaderFix.patchTessellation("#version 330 core\n",ArcDiagnostics.P_TESS_CTRL);
        check(out.equals("#version 400 core\n") && ShaderFix.snapshot()[6].equals("APPLIED"));
        check(ShaderFix.patchTessellation(out,ArcDiagnostics.P_TESS_CTRL).equals(out));
        check(ShaderFix.snapshot()[6].equals("ALREADY PRESENT"));
        ArcConfig.tessellationFix=false;
        ShaderFix.patchTessellation("#version 330 core",ArcDiagnostics.P_TESS_EVAL);
        check(ShaderFix.snapshot()[7].equals("DISABLED"));
        ArcConfig.tessellationFix=true;
        System.out.println("PASS: original shader resources, guards, tessellation, already present and disabled");
    }
    static void shaderGeneration() throws Exception {
        Object active = FrameFields.get("platform.ShaderPacks", "active");
        var generation = active.getClass().getDeclaredField("generation");
        var name = active.getClass().getDeclaredField("name");
        generation.setAccessible(true);
        name.setAccessible(true);
        name.set(active, "PrivatePack");
        generation.setInt(active, 10);
        var first = ShaderFix.verification(false);
        check(first == ShaderFix.verification(false) && first.pack().contains("PrivatePack"));
        ShaderFix.publish(active, "glass_water", "applied", null);
        ShaderFix.publish(active, "body", "full", null);
        ShaderFix.publish(active, "look", "early skip", null);
        var applied = ShaderFix.verification(false);
        check(first != applied && applied.warning("glass_water").equals("APPLIED (gen 10)"));
        check(ArcBridge.clothingSource().contains("APPLIED (gen 10)") && ArcBridge.vehicleSource().contains("APPLIED (gen 10)"));
        generation.setInt(active, 11);
        var reused = ShaderFix.verification(false);
        String last = "LAST OBSERVED (gen 10; current gen 11 \u2014 pack reused expanded source)";
        check(applied != reused && reused.warning("glass_water").equals(last));
        check(ArcBridge.vehicleSource().contains(last) && ArcBridge.clothingSource().contains(last));
        var txt = ShaderFix.verification(true);
        check(!txt.pack().contains("PrivatePack") && txt != reused && txt != ShaderFix.verification(true));
        check(txt.warning("glass_water").equals(last) && ShaderFix.verification(false) == reused);
        ShaderFix.publish(active, "glass_water", "applied", null);
        check(ArcBridge.shaderWarning("glass_water").equals("APPLIED (gen 11)") && ArcBridge.clothingSource().contains(last));
        name.set(active, "Default");
        check(ArcBridge.shaderWarning("glass_water").equals("NOT SEEN") && ArcBridge.clothingSource().contains("NOT SEEN"));
        check(ShaderFix.verification(true).warning("glass_water").equals("NOT SEEN"));
        System.out.println("PASS: generation reuse, partial reload, same-generation pack switch, shared UI cache and private TXT");
    }

    static void memoryWarning() throws Exception {
        viewpoint.platform.Graphics.fg = true;
        for (int total : new int[]{-1, 0, 8098, 8704, 8705, 12118}) {
            GpuTelemetry.publish(1, "PDH", 6000, total, 4000, 50, 45);
            check(ArcBridge.gpuValue("fg").contains("1.5-2.0 GiB") == (total > 0 && total <= 8704));
        }
        GpuTelemetry.publish(1, "PDH", 6000, 8098, 4000, 50, 45);
        set(ArcConfig.class, "safeAtBoot", true);
        check(!ArcBridge.gpuValue("fg").contains("WARNING"));
        set(ArcConfig.class, "safeAtBoot", false);
        finish(begin());
        report("fg-memory", "FRAME_GENERATION=true ArcSafe=false", "WARNING", "1.5-2.0 GiB", "disable FG or enable Arc Safe");
        viewpoint.platform.Graphics.fg = false;
        check(!ArcBridge.gpuValue("fg").contains("WARNING"));
        finish(begin());
        check(!report("no-fg", "FRAME_GENERATION=false").contains("1.5-2.0 GiB"));
        System.out.println("PASS: 8.5 GiB boundary, unknown capacity, FG and Arc Safe UI + TXT");
    }

    static void privacy() throws Exception {
        var active=FrameFields.get("platform.ShaderPacks","active");
        var pack=active.getClass().getDeclaredField("id"); pack.setAccessible(true);
        var name=active.getClass().getDeclaredField("name"); name.setAccessible(true);
        var version=active.getClass().getDeclaredField("version"); version.setAccessible(true);
        String raw=dir.getRoot().resolve("TestUser/secret") + "\n[GPU]";
        pack.set(active,raw); ArcConfig.debugScope=raw;
        name.set(active, "TrueWeathers"); version.set(active, "3.21.4");
        check(FrameFields.selectedPack(active, true).startsWith("TrueWeathers 3.21.4 generation="));
        name.set(active, "TrueWeathers-TestUser");
        check(FrameFields.selectedPack(active, true).startsWith("custom-"));
        name.set(active, "TrueWeathers"); version.set(active, "3.21.4\n[GPU]");
        check(FrameFields.selectedPack(active, true).startsWith("custom-"));
        for (String invalid : List.of(raw, "<tag>", "x/y", "x\\y", "x".repeat(49))) {
            name.set(active, invalid);
            check(ArcBridge.shaderPack().startsWith("custom-"));
        }
        name.set(active, "TestUser");
        set(ArcGpu.class,"renderer",raw);
        GpuTelemetry.publish(2,raw,10,50,12,10,4);
        ShaderFix.patchShader("not-model.vert",raw);
        check(ShaderFix.snapshot()[2].equals("APPLIED"));
        for(int i=0;i<2;i++) ShaderFix.patchShader("mesh.vert",raw);
        finish(begin()); report("privacy","mesh.vert guard=PATTERN MISMATCH","packDrawn=custom-","Selected pack: custom-","GL_RENDERER: unavailable","inconsistent adapter sample");
        System.out.println("PASS: session-only mismatch, custom pack, hostile fields and line breaks");
    }

    static void floorPages() throws Exception {
        record Slices(java.util.List<int[]> arrays) {}
        record Ceilings(Slices[] groups) {}
        record Floors(Ceilings ceilings, Slices detail) {}
        record Meshes(Floors floors) {}
        var floors = new Floors(new Ceilings(new Slices[]{null, new Slices(lowArrays)}),
                new Slices(java.util.List.of(new int[]{111,1,33})));
        check(SurfaceProbe.ceiling(floors,21) && !SurfaceProbe.ceiling(floors,23));
        var meshes = new Meshes(floors);
        for (boolean withFloor : new boolean[]{false,true}) {
            reset();
            long id=begin(); Capture.event(2,frame,0);
            var probe=Capture.active().surface;
            probe.bind(false,21,meshes);
            check(!calls.contains("i:"+0x8C1D+":41"));
            if (withFloor) probe.bind(false,111,meshes);
            Capture.event(-2,null,0); finish(id);
            report("pages-ceiling-"+withFloor, withFloor ? "floorBind.nonzero=1 zero=0" : "floorBind.unavailable (no call observed)",
                    withFloor ? "uFloorPages floor requested ID=111 unit=41 actual=111 match=true inFloorSlices=true" :
                    "uFloorPages floor unavailable (no nonzero bind observed)");
            check(java.util.Collections.frequency(calls,"i:"+0x8C1D+":41") == (withFloor ? 1 : 0));
        }
        // The recording driver always returns 111. Change live ownership after pass entry.
        int[] walls = (int[])FrameFields.get("render.Meshes","wallArrays");
        var detail = FrameFields.get(FrameFields.get("render.Meshes","floors"),"detail");
        int[] page = (int[])((java.util.List<?>)FrameFields.get(detail,"arrays")).getFirst();
        for (String mismatch : new String[]{"wall","floor","wall-array","floor-array","query"}) {
            reset();
            long id=begin(); Capture.event(2,frame,0);
            boolean wall = mismatch.equals("wall"), floor = mismatch.equals("floor"), query = mismatch.equals("query");
            boolean wallLive = !mismatch.equals("wall-array"), floorLive = !mismatch.equals("floor-array");
            walls[0] = wallLive ? 111 : 113;
            page[0] = floorLive ? 111 : 12;
            page[2] = 111; // unit 136 must not count as a page on unit 41
            Capture.event(10,null,0);
            Capture.event(10,null,floor ? 21 : 111);
            if (query) error=0x502;
            Capture.event(11,null,wall ? 112 : 111);
            Capture.event(10,null,23); Capture.event(11,null,112);
            walls[0]=111; page[0]=12; page[2]=14;
            Capture.event(-2,null,0); finish(id);
            String text=report("pages-"+mismatch, "stateRestored=true", "wallBind.nonzero=2 zero=0 floorBind.nonzero=2 zero=1",
                    "uFloorPages floor requested ID="+(floor ? 21 : 111)+" unit=41 actual=111 match="+!floor+" inFloorSlices="+floorLive,
                    query ? "uFloorPages wall requested ID=111 unit=41 actual=unavailable (bind/query error 0x502)" :
                    "uFloorPages wall requested ID="+(wall ? 112 : 111)+" unit=41 actual=111 match="+!wall+" inWallArrays="+wallLive);
            if (query) check(text.contains("capture=partial") && text.contains("reason=array binding query"));
            check(java.util.Collections.frequency(calls,"i:"+0x8C1D+":41")==2);
        }
        System.out.println("PASS: ceiling skip, independent first wall/floor unit 41, live page IDs, zero/repeat binds and query failure");
    }

    static void surfaces() throws Exception {
        ArcConfig.frameStreamSync = false;
        floorPages();
        viewpoint.render.WorldRenderer.irisDrawn=true;
        finish(begin()); report("iris","capture=complete","skipped (Iris)","glFenceSync=skipped (disabled)","group disabled");
        viewpoint.render.WorldRenderer.irisDrawn=false;
        reset(); failure=4;
        long noPack=begin(); surface(); finish(noPack);
        report("query-failure","capture=partial","readback unavailable (pack state unavailable)","stateRestored=N/A");
        check(reads==0 && calls.stream().noneMatch(s -> s.startsWith("bind:") || s.startsWith("select:")));
        reset();
        long noTarget=begin(); Capture.event(2,new Object(),0); Capture.event(-2,null,0); finish(noTarget);
        report("unknown-target","expectedGbufferFbo=unavailable","readback unavailable");
        check(reads==0);
        for (int n : new int[]{0,5,9}) {
            reset(); changed=n;
            long id=begin(); surface(); finish(id);
            report("surface-"+n,"valid=9/9 depthLt1="+n,"both="+n,"stateRestored=true");
            check(reads==18 && calls.indexOf("select:"+0x8CE3)<calls.indexOf("bind:"+0x8CA8+":19"));
        }
        for (String reason : new String[]{"missing target","incomplete or unexpected","MSAA","readback exception","restoration unverified","pixel query error"}) {
            reset();
            switch(reason) {
                case "missing target" -> frame.gbufferFbo=0;
                case "incomplete or unexpected" -> incomplete=40;
                case "MSAA" -> samples=4;
                case "readback exception" -> failAt=5;
                case "restoration unverified" -> failure=1;
                case "pixel query error" -> failure=2;
            }
            long id=begin(); surface();
            if (failure==1) {
                int count=calls.size(); vehicles(true); check(count==calls.size());
            } else if (failAt==0 && failure==0) check(reads==0);
            finish(id);
            report("surface-"+reason,"capture=partial",reason,failAt!=0 ? "valid=2/3" : failure==1 ? "stateRestored=false" : "minDepth=N/A");
            frame.gbufferFbo=40;
        }
        reset();
        frame.width = 999;
        long fmtId = begin();
        Capture.event(2, frame, 0);
        int errorsBeforeFormatExit = java.util.Collections.frequency(calls, "error");
        Capture.event(-2, null, 0);
        frame.width = 800;
        check(java.util.Collections.frequency(calls, "error") - errorsBeforeFormatExit == 2);
        finish(fmtId);
        report("surface-format-drain", "capture=partial", "incompatible format or dimensions", "stateRestored=N/A");

        reset();
        failAt = 2;
        whileReading = () -> {
            state.put(0x8CA6, 99);
            error = 0x502;
        };
        long bindErrId = begin();
        Capture.event(2, frame, 0);
        Capture.event(-2, null, 0);
        check(error == 0);
        finish(bindErrId);
        report("surface-bind-error-drain", "capture=partial", "restoration unverified", "stateRestored=false");

        reset();
        long id=begin();
        whileReading = () -> Capture.pending.expire(System.nanoTime()+6_000_000_000L);
        surface(); Capture.began(id,true,null);
        report("stalled","finish timeout","lastStage=SurfacePass.gbuffer");
        check(reads==1);

        reset();
        long leaving = begin();
        whileReading = () -> View.enabled = false;
        try { surface(); Capture.began(leaving, true, null); }
        finally { View.enabled = true; }
        report("left-during-read", "capture=aborted", "reason=left 3D");
        if (reads != 1) throw new AssertionError("Extra pixel reads after leaving 3D: " + (reads - 1));

        reset();
        var savedSelection = new java.util.HashMap<>(selection);
        whileReading = () -> {
            org.lwjgl.opengl.GL30.glBindFramebuffer(0x8CA8, 19);
            throw new IllegalStateException("READ FBO changed during readback");
        };
        long rebound = begin();
        Capture.event(2, frame, 0); Capture.event(-2, null, 0); finish(rebound);
        report("surface-read-rebound", "capture=partial", "readback exception");
        if (!savedSelection.equals(selection)) throw new AssertionError("READ_BUFFER changed: " + savedSelection + " -> " + selection);
        ArcConfig.frameStreamSync=true;
        System.out.println("PASS: Iris, sparse grid, zero FBO, MSAA, PBO/pack and READ restoration, format/bind error drain, timeout during read");
    }

    static void shadows() throws Exception {
        reset(); incomplete=42; frame.fbos[2]=0;
        CascadeProbe.created(frame,true);
        finish(begin()); report("shadows-missing","source=resize","created=2","INCOMPLETE_ATTACHMENT","2 fbo=0","WARNING missing");
        finish(begin()); report("shadows-cached","source=resize");
        check(!calls.contains("status:0") && java.util.Collections.frequency(calls,"status:42")==1);
        reset(); frame.fbos[2]=43; badTexture=41; badLayer=43;
        finish(begin()); report("shadows-changed","source=capture","created=3","depth=86","layer=4","WARNING depth attachment mismatch");
        reset(); GL.getCapabilities().OpenGL45=false;
        CascadeProbe.invalidate(); CascadeProbe.created(frame,true);
        check(state.get(0x8CA6)==40 && state.get(0x8CAA)==19 && !calls.contains("bind:"+0x8CA8+":41"));
        finish(begin()); String text=report("shadows-fallback","source=resize","attachmentMatch=true");
        check(!text.contains("mismatch") && !text.contains("INCOMPLETE_ATTACHMENT"));
        reset(); failure=6;
        CascadeProbe.created(frame,true);
        check(state.get(0x8CA6)==40 && state.get(0x8CAA)==19);
        finish(begin()); report("shadows-error","capture=partial","unavailable (cascade query failed)","created=unavailable");
        GL.getCapabilities().OpenGL45=true;
        CascadeProbe.invalidate();

        // Pre-existing GL error during CascadeProbe creation must be drained and never cached.
        var cacheField = CascadeProbe.class.getDeclaredField("cache");
        cacheField.setAccessible(true);
        reset();
        error = 0x502;
        CascadeProbe.created(frame, true);
        check(error == 0 && cacheField.get(null) == null);
        finish(begin());
        String recovered = report("shadows-gl-error-recovered", "source=capture", "attachmentMatch=true", "created=3");
        check(!recovered.contains("cascade query unavailable") && !recovered.contains("created=unavailable")
                && !recovered.contains("preExistingGlError="));

        // Pre-existing GL error during capture (DSA and non-DSA) must be drained, attributed separately, not blame CascadeProbe, and not cached.
        for (boolean dsaMode : new boolean[]{true, false}) {
            reset();
            GL.getCapabilities().OpenGL45 = dsaMode;
            CascadeProbe.invalidate();
            long errCapId = begin();
            error = 0x502;
            finish(errCapId);
            check(error == 0 && cacheField.get(null) == null);
            if (!dsaMode) check(state.get(0x8CA6) == 40);
            String errText = report("shadows-pre-gl-error-" + dsaMode, "preExistingGlError=0x502", "attachmentMatch=true", "created=3");
            check(!errText.contains("DRAW bind error") && !errText.contains("status query error")
                    && !errText.contains("WARNING depth attachment mismatch"));
        }

        // Invalid saved DRAW FBO binding in non-DSA fallback must refuse framebuffer mutation and not cache.
        reset();
        GL.getCapabilities().OpenGL45 = false;
        state.put(0x8CA6, -1);
        CascadeProbe.invalidate();
        long badDrawId = begin();
        finish(badDrawId);
        check(cacheField.get(null) == null && calls.stream().noneMatch(c -> c.startsWith("bind:")));
        String badDrawText = report("shadows-invalid-draw-fbo", "capture=partial", "cascade query unavailable",
                "saved DRAW FBO invalid binding=-1", "created=unavailable");
        check(!badDrawText.contains("WARNING DRAW restoration failed"));
        GL.getCapabilities().OpenGL45 = true;
        CascadeProbe.invalidate();
        System.out.println("PASS: cascade generations, missing/incomplete, wrong name/layer, pre-existing GL error attribution, saved DRAW validation, fallback DRAW restoration");
    }

    record Batch(int runCount, int[] runs, IntBuffer commands, IntBuffer instances, Object[] held, int[] level, int bias) {}

    static void cpu(Batch batch, String... expected) {
        IntBuffer c=batch.commands, v=batch.instances;
        int cp = c.position(), vp = v.position(), before = calls.size();
        var probe = new VehicleProbe(); probe.total=90;
        probe.issue(batch);
        probe.endIssue(true,false);
        var out = new java.io.StringWriter(); probe.print(new java.io.PrintWriter(out));
        String text = out.toString();
        for (String value : expected) if (!text.contains(value)) throw new AssertionError("missing "+value+" in "+text);
        if (text.contains("cmd0=") && text.contains("unavailable (invalid run layout or command bounds)")) throw new AssertionError(text);
        check(c.position()==cp && v.position()==vp && calls.size()==before && !text.contains("cmd4="));
    }

    static void runLimits() {
        for (int runs : new int[]{8,9}) for (int commands : new int[]{16,17}) {
            var c=IntBuffer.allocate(commands*5);
            var v=IntBuffer.allocate(commands);
            int[] layout=new int[runs*5];
            for (int r=0; r<runs; r++) {
                layout[5*r]=r;
                layout[5*r+1]=r==runs-1 ? commands-r : 1;
                layout[5*r+2]=layout[5*r+3]=r;
                layout[5*r+4]=1;
            }
            for (int i=0; i<commands; i++) {
                c.put(new int[]{3,1,3*i,-4,i});
                v.put(i);
            }
            var batch=new Batch(runs,layout,c,v,null,null,0);
            cpu(batch,"checkedRuns=8 checkedCommands="+(runs>8 ? 8 : 16)+" truncated="+(runs>8 || commands>16),
                    "runErrors=0 commandErrors=0", "sampled=4", "cmd3=[3,1,9,-4,3]");
            if (runs==8) {
                c.put(15*5,0);
                cpu(batch,"commandErrors=1", "firstBadCommand=15", "count=0");
            }
        }
        var large = new Batch(1,new int[]{0,2,0,0,1},IntBuffer.allocate(10).put(new int[]{3,5000,0,0,0,3,1,0,0,5000}),
                IntBuffer.allocate(5001).position(5000).put(90),null,null,0);
        cpu(large,"checkedCommands=2 truncated=true", "examined=257 invalid=1", "firstInvalid=5000");
        System.out.println("PASS: CPU limits 8 runs / 16 commands, four TXT samples, invalid last command, zero GL");
    }

    static void runFields() {
        record Held(int elements,int firstIndex,int firstVertex,int levels,int[] levelElements,int[] levelFirst) {}
        var mesh=new Held(9,12,-4,1,new int[]{6},new int[]{21});
        var c=IntBuffer.allocate(20).put(new int[]{9,1,12,-4,0,6,2,21,-4,1});
        var v=IntBuffer.allocate(8).put(0).put(1).put(1);
        int[] layout={0,1,0,0,1,1,1,1,1,1};
        var batch=new Batch(2,layout,c,v,new Object[]{mesh,mesh},new int[]{-1,0},1);
        cpu(batch,"checkedRuns=2 checkedCommands=2 truncated=false runErrors=0 commandErrors=0 meshChecked=2", "examined=3 invalid=0");
        for (int runs : new int[]{0,-1})
            cpu(new Batch(runs,layout,c,v,null,null,0),"runValid=false sampled=0", "unavailable (invalid run layout or command bounds)",
                    "checkedRuns=0 checkedCommands=0 truncated=false runErrors=1", "firstBadRun=0");
        cpu(new Batch(1,new int[]{0,3,0,0,1},c,v,null,null,0),"runValid=false sampled=0", "checkedRuns=1 checkedCommands=0",
                "command samples unavailable (invalid run layout or command bounds)", "firstBadRun=0");
        layout[3]=1;
        cpu(batch,"runValid=false sampled=2", "checkedRuns=2 checkedCommands=2 truncated=false runErrors=1 commandErrors=0",
                "firstBadRun=0", "cmd0=[9,1,12,-4,0]");
        layout[3]=0;
        layout[2]=1;
        cpu(batch,"firstBadCommand=0 run=0 reason=representative draw");
        layout[2]=0;
        c.put(6,0);
        cpu(batch,"firstBadCommand=1 run=1 reason=instanceCount=0");
        c.put(6,2);
        batch.held[1]=null;
        cpu(batch,"firstBadCommand=1 run=1 reason=held");
        batch.held[1]=new Held(9,12,-4,1,new int[0],new int[]{21});
        cpu(batch,"firstBadCommand=1 run=1 reason=LOD");
        batch.held[1]=mesh;
        String[] fields={"count","instanceCount","firstIndex","baseVertex","baseInstance"};
        for (int i=0; i<fields.length; i++) {
            int old=c.get(5+i);
            c.put(5+i,-1);
            cpu(batch,"commandErrors=1", "firstBadCommand=1 run=1 reason="+fields[i]);
            c.put(5+i,old);
            old=layout[5+i]; layout[5+i]=Integer.MAX_VALUE;
            cpu(batch,"runErrors=1", "firstBadRun=1");
            layout[5+i]=old;
        }
        v.put(2,0x01000000);
        cpu(batch,"firstBadCommand=1 run=1 reason=record/slot", "firstInvalid=2");
        v.put(2,90);
        cpu(batch,"firstBadCommand=1 run=1 reason=record/slot", "maxRecord=90");
        cpu(new Batch(Integer.MAX_VALUE,layout,c,v,null,null,0),"checkedRuns=0 checkedCommands=0 truncated=true runErrors=1");
        c.position(9);
        cpu(batch,"checkedRuns=0 checkedCommands=0 truncated=false runErrors=1");
        System.out.println("PASS: invalid runs, bounded samples, held/LOD, representative draw, command fields, packed record/slot, malformed prefixes");
    }

    static void commands() throws Exception {
        reset();
        long id=begin(); Capture.event(12,new Object(),0); finish(id);
        report("unknown-model","capture=partial","draws.count=unavailable");
        id=begin(); frame.count=0; Capture.event(12,frame,0); finish(id);
        report("empty-model","vehicle pass skipped","candidates=0");
        frame.count=90;
        int[] order = frame.order;
        frame.order = new int[90]; java.util.Arrays.fill(frame.order,2);
        id=begin(); Capture.event(12,frame,0); Capture.event(13,null,0); Capture.event(14,null,0); Capture.event(-13,null,0); finish(id);
        report("not-prepared","candidates=2 prepared=0 selected=0");
        frame.order=order;
        for (int n : new int[]{0,2}) {
            id=begin(); frame.material[0]=frame.material[1]=n==0 ? -1 : 0;
            Capture.event(12,frame,0); Capture.event(13,null,0); Capture.event(14,null,0); Capture.event(-13,null,0); finish(id);
            report("filtered-"+n,"candidates="+n+" prepared="+n+" selected=0","issue skipped");
        }
        id=begin(); vehicles(false); finish(id);
        report("no-material","unavailable (pre-MDI probe not observed)","issue.exit");
        id=begin(); Capture.event(12,frame,0); Capture.event(13,null,0); Capture.event(14,null,2); Capture.event(-13,null,2); finish(id);
        report("no-issue","selected=2","issue probe unavailable");
        id=begin(); failure=3; vehicles(true); finish(id);
        report("wrong-range","bufferMatch=false offsetMatch=false sizeMatch=false","binding6 buffer=12 offset=0",
                "expected=1302@4295016448 bufferMatch=false offsetMatch=false instanceUploadFits=false");
        reset(); failure=5;
        frame.bones=1; frame.baked.bones=2;
        frame.palettes=new viewpoint.render.WorldRenderer.Range(1301,512,144);
        id=begin(); vehicles(true); finish(id);
        report("palettes","bones=1 bakedBones=2","ssbo8 ModelPalettes expected=1301@512+144 actual=1301@512+144",
                "(bones+bakedBones)*48=144 sizeMatchesBones=true", "expectedSizeMatchesBones=true");
        frame.palettes=new viewpoint.render.WorldRenderer.Range(1301,512,96);
        id=begin(); vehicles(true,Long.MAX_VALUE-3); finish(id);
        report("short-palette","expectedSizeMatchesBones=false", "commandUploadFits=false");
        frame.palettes=new Object();
        id=begin(); vehicles(true); finish(id);
        String missing=report("range-missing","capture=partial","ssbo8 ModelPalettes expected=unavailable (range field) actual=1301@512+144");
        check(!missing.contains("no skinned bones"));
        frame.palettes=null; frame.bones=frame.baked.bones=0;
        reset();
        var records=frame.records;
        frame.records=new viewpoint.render.WorldRenderer.Range(1302,4294967296L,272);
        frame.commands.put(2,-1);
        id=begin(); vehicles(true,5000000000L-20); finish(id);
        frame.commands.put(2,100); frame.records=records;
        report("command-range","recordBounds=false", "firstRunEboBounds=false", "expectedRangeFitsBoundBuffer=true commandUploadFits=false");
        runLimits(); runFields();
        var c=IntBuffer.allocate(30).position(5).put(new int[]{0,0,0,-1,0,1,1,0,-2,0,1,1,0,-3,1,-1,-1,-1,0,-1,1,1,0,0,0});
        var v=IntBuffer.allocate(2).put(0x01000001).put(0x020000ff);
        cpu(new Batch(1,new int[]{1,5,0,0,2},c,v,null,null,0),"sampled=4 omitted=2", "checkedCommands=5", "[0,0,0,-1,0] empty",
                "4294967295","instanceBounds=false","examined=3 invalid=1 maxRecord=255 maxSlot=2 firstInvalid=1");

        reset();
        id = begin();
        Capture.event(12, frame, 0); Capture.event(13, null, 0); Capture.event(15, frame, 0);
        Capture.active().vehicles.modelBuffers(101, 102, 120);
        state.put(0x8F4F, 101); state.put(0x8F43, 102);
        Capture.event(16, null, 0); Capture.event(-15, null, 0);
        Capture.event(14, null, 2); Capture.event(-13, null, 2); Capture.event(-12, null, 0);
        finish(id);
        report("dedicated-offset", "indirectBuffer=102 expectedBuffer=102 bufferMatch=true expectedOffset=120 bytes", "commandUploadFits=true");

        // Pre-MDI exception must still execute finally GL error drain so errors cannot leak into issue.exit.
        reset();
        long exId = begin();
        set(Class.forName("viewpoint.render.FrameStream"), "buffer", 1302);
        Capture.event(12, frame, 0);
        Capture.event(13, null, 0);
        Capture.event(15, frame, 0);
        // A pre-draw failure after material() returns both uploads to stock FrameStream.
        var probe = Capture.active().vehicles;
        probe.modelBuffers(101, 0, 0);
        state.put(0x8F4F, 101);
        state.put(0x8F43, 0);
        Capture.event(16, null, 0);
        probe.modelBuffers(0, 0, 0);
        reset();
        Capture.upload(frame.instances, 4295016448L);
        Capture.upload(frame.commands, 4295016456L);
        int errorsBeforeMaterial = java.util.Collections.frequency(calls, "error");
        state.put(0x8CAA, null);
        Capture.event(16, null, 0);
        state.put(0x8CAA, 19);
        int errorsAfterMaterial = java.util.Collections.frequency(calls, "error");
        check(errorsAfterMaterial - errorsBeforeMaterial == 2);
        Capture.event(-15, null, 0);
        Capture.event(14, null, 2); Capture.event(-13, null, 2); Capture.event(-12, null, 0);
        finish(exId);
        report("vehicle-material-finally", "capture=partial", "unavailable probe 16", "issue.exit (after all runs) glError=0x0",
                "unavailable (pre-MDI probe not observed)", "firstRunEboBounds=unavailable");

        // Truncated >16 commands in run 0 must mark firstRunEboBounds and recordBounds as partial (not true), while OOB stays false.
        reset();
        var cmd17 = IntBuffer.allocate(17 * 5);
        var inst17 = IntBuffer.allocate(17);
        for (int i = 0; i < 17; i++) {
            cmd17.put(new int[]{3, 1, 3 * i, -4, i});
            inst17.put(0);
        }
        var batch17 = new Batch(1, new int[]{0, 17, 0, 0, 1}, cmd17, inst17, null, null, 0);
        var probe17 = new VehicleProbe();
        probe17.models(frame);
        probe17.issue(batch17);
        probe17.material(new FrameSnapshot(System.nanoTime()));
        probe17.endIssue(true, true);
        var out17 = new java.io.StringWriter();
        probe17.print(new java.io.PrintWriter(out17));
        String txt17 = out17.toString();
        check(txt17.contains("firstRunEboBounds=partial") && txt17.contains("recordBounds=partial")
                && !txt17.contains("firstRunEboBounds=true") && !txt17.contains("recordBounds=true"));

        cmd17.put(2, -1);
        var probe17Oob = new VehicleProbe();
        probe17Oob.models(frame);
        probe17Oob.issue(batch17);
        probe17Oob.material(new FrameSnapshot(System.nanoTime()));
        probe17Oob.endIssue(true, true);
        var out17Oob = new java.io.StringWriter();
        probe17Oob.print(new java.io.PrintWriter(out17Oob));
        check(out17Oob.toString().contains("firstRunEboBounds=false"));

        // Sampled instances (>256) with all run-0 commands checked: firstRunEboBounds=true, recordBounds=partial.
        reset();
        var cmd2 = IntBuffer.allocate(10).put(new int[]{3, 299, 0, -4, 0, 3, 1, 3, -4, 299});
        var inst300 = IntBuffer.allocate(300);
        for (int i = 0; i < 300; i++) inst300.put(0);
        var batch300 = new Batch(1, new int[]{0, 2, 0, 0, 1}, cmd2, inst300, null, null, 0);
        var probe300 = new VehicleProbe();
        probe300.models(frame);
        probe300.issue(batch300);
        probe300.material(new FrameSnapshot(System.nanoTime()));
        probe300.endIssue(true, true);
        var out300 = new java.io.StringWriter();
        probe300.print(new java.io.PrintWriter(out300));
        String txt300 = out300.toString();
        check(txt300.contains("firstRunEboBounds=true") && txt300.contains("recordBounds=partial")
                && !txt300.contains("recordBounds=true"));
        System.out.println("PASS: vehicle scope, empty/filter/missing, upload IDs, signed/unsigned bounds, record/slot, material finally, truncated partial bounds, actual indexed query arguments");
    }
    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        Files.createDirectory(dir);
        check(!ArcConfig.frameBetweenBlocked() && !ArcGpu.isProbed());
        GL11.vendor=null; ArcGpu.ensureProbed(); check(!ArcGpu.isProbed());
        GL11.vendor="Intel"; GL11.renderer=null; ArcGpu.ensureProbed(); check(!ArcGpu.isProbed());
        for (String code : List.of("140V", "A770M", "Pro A60", "A380")) {
            GL11.renderer="Intel Arc " + code;
            ArcGpu.ensureProbed();
            check(ArcGpu.isProbed() && !ArcGpu.isBattlemage() && !ArcConfig.alchemistActive());
            set(ArcGpu.class,"probed",false);
        }
        GL11.renderer="Intel Arc B580";
        ArcGpu.ensureProbed();
        check(ArcGpu.isBattlemage() && ArcConfig.frameBetweenBlocked());
        set(ArcBridge.class,"addonLookupDone",true); set(ArcBridge.class,"addonLookupFailed",true);
        View.enabled = false;
        ArcBridge.dumpNow();
        report("2D", "capture=skipped", "2D", "[One-Frame Capture]");
        View.enabled = true;
        ArcBridge.dumpNow();
        Capture old = Capture.pending;
        check(ArcBridge.dumpNow().startsWith("busy id="));
        old.expire(System.nanoTime() + 2_100_000_000L);
        report("timeout", "timed out / no 3D frame");
        check(!Capture.consumeFrameTainted());
        long id = begin();
        old.expire(System.nanoTime() + 10_000_000_000L);
        Capture.began(id, false, null);
        report("false", "begin=false");
        id = begin();
        View.enabled = false;
        Capture.began(id, true, null);
        report("2D-exit", "left 3D");
        View.enabled = true;
        id = begin();
        Capture.began(id, true, null);
        Capture.pending.expire(System.nanoTime() + 6_000_000_000L);
        report("finish-timeout", "finish timeout", "lastStage=begin.exit");
        long next = begin();
        Capture.finished(id, System.nanoTime());
        finish(next);
        report("no-hooks", "capture=partial", "frameIndex=77", "packRequested=default", "pre-MDI", "unavailable");
        check(Capture.consumeFrameTainted() && !Capture.consumeFrameTainted());
        check(Capture.finishing(frame) == 0);
        shaderChecks(); shaderGeneration(); full(null); memoryWarning(); stockWrapAndPartial(); frozenHits();
        delivery(); surfaces(); shadows(); commands(); privacy();
        System.out.println("PASS: one-frame delivery, busy, 2D, begin=false, timeouts, stale finish, partial");
    }
}
