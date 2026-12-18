package viewpoint_arc017;

import java.nio.file.*;
import java.nio.IntBuffer;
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
                    "FrameStream — Captured Frame","Performance Snapshot — Before Capture","Memory Diagnostics","Observed Passes",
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
        Capture.event(10,null,12);
        Capture.event(10,null,0);
        Capture.event(-2,null,0);
        check(saved.equals(state) && buffers.equals(selection));
    }
    static void vehicles(boolean material) throws Exception {
        set(Class.forName("viewpoint.render.FrameStream"),"buffer",1302);
        Capture.event(12,frame,0);
        Capture.event(13,null,0);
        Capture.event(15,frame,0);
        Capture.upload(frame.instances,4295016448L);
        set(Class.forName("viewpoint.render.FrameStream"),"buffer",1303);
        Capture.upload(frame.commands,4295016456L);
        if (material) { Capture.event(16,null,0); Capture.event(16,null,0); }
        Capture.event(-15,null,0);
        Capture.event(14,null,2); Capture.event(-13,null,2); Capture.event(-12,null,0);
    }
    static void full() throws Exception {
        reset();
        long base = System.nanoTime()-41_000_000L;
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
        int[] released = lowArrays.set(1,null);
        surface();
        lowArrays.set(1,released);
        vehicles(true);
        Capture.event(3,null,0); Capture.event(-3,null,0);
        Capture.event(4,null,0); Capture.event(-4,null,0);
        Capture.began(id,true,null);
        check(Capture.finishing(frame)==id);
        long beforeSync=System.nanoTime();
        FrameStreamSync.frameEnded();
        Capture.finished(id,beforeSync);
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAME_GEN);
        report("complete", "low.arrays=3 active=2 free=1 textureIDs.nonzero=2 surfaceIDs.nonzero=1",
                "detail.arrays=2 active=2 free=0 textureIDs.nonzero=1 surfaceIDs.nonzero=2",
                "capture=complete frameIndex=77", "source=creation", "valid=9/9", "stateRestored=true", "wallArrays.nonzero=2",
                "floorBind.nonzero=1 zero=1", "requested ID=111 unit=41 actual=111", "candidates=2 prepared=2 selected=2", "runs=2 commands=2",
                "VehiclePass.material.exit", "cmd0=[1320,1,100,-4,0]", "draws.count*272=24480", "offsetMatch=false", "expected=0 (no skinned bones)",
                "offset=4295016448", "expectedOffset=4295016456", "frameBytes=1835008", "[Performance Snapshot — Before Capture]",
                "n=2 mean=20.00 ms median=20.00 ms", "estimatedWorldFPS=50.00", "shadows:cascade_copy delta=1", "sky:cloud_trace delta=unavailable",
                "post:upscale_run delta=2", "post:frame_gen delta=0", "not observed in capture window", "[Shader Patch Verification]",
                "utilization=75.0%", "remaining=2000 MiB", "otherEstimate=2000 MiB", "textureCompression=true");
        check(reads==18 && frame.instances.position()==2 && frame.commands.position()==10 && java.util.Collections.frequency(calls,"fence")==1);
        for (int i=8;i<=9;i++) for (int p=0x90D3; p<=0x90D5; p++)
            check(java.util.Collections.frequency(calls, (p==0x90D3 ? "i:" : "l:")+p+":"+i)==1);
        check(calls.stream().noneMatch(s -> s.contains(":"+0x90D6+":")));
        reset();
        id=begin(); FrameStreamSync.beforeReserve(32,4); finish(id);
        report("wrap","wrap=true wraps=1 clientWait=1 lastResult=0x911B", "finishFallback=1 returned=1");
        check(calls.equals(java.util.List.of("wait","finish")));
        reset(); changed=5;
        id=begin();
        Capture.event(1,null,0); Capture.event(-1,null,0);
        surface(); vehicles(false);
        Capture.event(3,null,0); Capture.event(-3,null,0);
        Capture.event(4,null,0); Capture.event(-4,null,0);
        Capture.began(id,true,null);
        check(Capture.finishing(frame)==id);
        beforeSync=System.nanoTime(); FrameStreamSync.frameEnded(); Capture.finished(id,beforeSync);
        report("partial","capture=partial frameIndex=77","reason=pre-MDI probe not observed","both=5","stateRestored=true",
                "low.arrays=3 active=3 free=0 textureIDs.nonzero=3 surfaceIDs.nonzero=2");
        reset();
        lowArrays.set(1,new int[2]);
        id=begin(); surface(); finish(id);
        lowArrays.set(1,released);
        report("short-slot","capture=partial","reason=surface arrays","low=unavailable (layout)","stateRestored=true");
        System.out.println("PASS: sparse floor arrays, released slot reuse and invalid layout");
        System.out.println("PASS: existing frameEnded, ring wrap, wait arguments, fallback and captured counters");
    }
    static void frozenHits() throws Exception {
        for (String result : new String[]{"complete", "partial", "skipped", "timed out"}) {
            View.enabled = false;
            ArcBridge.statusLine(); // establish the live hook baseline before re-entry
            View.enabled = !result.equals("skipped");
            var release = new CountDownLatch(1);
            var blocked = ArcDiagnostics.IO.submit(() -> release.await(5, TimeUnit.SECONDS));
            long[] expected = new long[ArcDiagnostics.COUNT];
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
                // Simulate the next frame before the queued writer can read any counters.
                for (int i=0; i<expected.length; i++) {
                    expected[i] = ArcDiagnostics.count(i);
                    ArcDiagnostics.hit(i);
                }
                if (result.equals("complete")) {
                    View.enabled = false;
                    ArcBridge.statusLine(); // leaving 3D must not invalidate the queued report
                }
            } finally { release.countDown(); }
            check(blocked.get());
            String text = report("hits-"+result, "capture="+result,
                    "ArcFrame hits (session): world_finish="+expected[ArcDiagnostics.P_WORLD_FINISH]
                            +"; framestream:put="+expected[ArcDiagnostics.P_FRAMESTREAM_PUT]);
            for (int i=0; i<expected.length; i++) {
                String name = ArcDiagnostics.NAMES[i];
                if (name != null && !text.contains(String.format("  %-28s : %d%n",name,expected[i])))
                    throw new AssertionError(result+": stale or late counter "+name);
            }
            if (result.equals("complete") || result.equals("partial"))
                check(text.contains("shadows:shadow_pass delta=1 session="+expected[ArcDiagnostics.P_SHADOW_DRAW]));
            if (result.equals("complete")) check(text.contains("ArcFrame: ACTIVE · OK · B580"));
            if (result.equals("partial") || result.equals("timed out")) check(text.contains("WAITING 3D · no hook yet"));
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
        ArcBridge.dumpNow();
        var foreign=Thread.ofPlatform().start(() -> Capture.begin(frame));
        foreign.join(); report("wrong-thread","render context unavailable");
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
        check(Capture.finishing(frame)==0 && calls.isEmpty());
        System.out.println("PASS: disabled/ABI/context gates, changed frame, 10 finish races, idle path");
    }

    static void shaderChecks() throws Exception {
        check(java.util.Arrays.stream(ShaderFix.snapshot()).allMatch("NOT SEEN"::equals));
        for (String name : new String[]{"lib/epipolar.glsl","model.vert","mesh.vert","shadow.vert","upscale_inputs.frag"}) {
            try (var in=OneFrameCaptureSmoke.class.getResourceAsStream("/viewpoint/shaders/"+name)) {
                String original=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
                check(!original.equals(ShaderFix.patchShader(name,original)));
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
    static void privacy() throws Exception {
        var active=FrameFields.get("platform.ShaderPacks","active");
        var pack=active.getClass().getDeclaredField("id"); pack.setAccessible(true);
        String raw="C:\\Users\\TestUser\\secret\n[GPU]";
        pack.set(active,raw); ArcConfig.debugScope=raw;
        set(ArcGpu.class,"renderer",raw);
        GpuTelemetry.publish(2,raw,10,50,12,10,4);
        ShaderFix.patchShader("not-model.vert",raw);
        check(ShaderFix.snapshot()[2].equals("APPLIED"));
        for(int i=0;i<2;i++) ShaderFix.patchShader("mesh.vert",raw);
        finish(begin()); report("privacy","mesh.vert guard=PATTERN MISMATCH","packDrawn=custom-","GL_RENDERER: unavailable","inconsistent adapter sample");
        System.out.println("PASS: session-only mismatch, custom pack, hostile fields and line breaks");
    }

    static void surfaces() throws Exception {
        ArcConfig.frameStreamSync = false;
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
        long id=begin();
        whileReading = () -> Capture.pending.expire(System.nanoTime()+6_000_000_000L);
        surface(); Capture.began(id,true,null);
        report("stalled","finish timeout","lastStage=SurfacePass.gbuffer");
        check(reads==1);
        ArcConfig.frameStreamSync=true;
        System.out.println("PASS: Iris, sparse grid, zero FBO, MSAA, PBO/pack and READ restoration, timeout during read");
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
        System.out.println("PASS: cascade generations, missing/incomplete, wrong name/layer, fallback DRAW restoration");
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
        report("wrong-range","bufferMatch=false offsetMatch=false sizeMatch=false","binding6 buffer=12 offset=0","expected=1302@4295016448 bufferMatch=false offsetMatch=false");
        reset(); failure=5;
        frame.bones=1; frame.baked.bones=2;
        frame.palettes=new viewpoint.render.WorldRenderer.Range(1301,512,144);
        id=begin(); vehicles(true); finish(id);
        report("palettes","bones=1 bakedBones=2","ssbo8 ModelPalettes expected=1301@512+144 actual=1301@512+144",
                "(bones+bakedBones)*48=144 sizeMatchesBones=true");
        frame.palettes=new Object();
        id=begin(); vehicles(true); finish(id);
        String missing=report("range-missing","capture=partial","ssbo8 ModelPalettes expected=unavailable (range field) actual=1301@512+144");
        check(!missing.contains("no skinned bones"));
        frame.palettes=null; frame.bones=frame.baked.bones=0;
        reset();
        var c=IntBuffer.allocate(30).position(5).put(new int[]{0,0,0,-1,0,1,1,0,-2,0,1,1,0,-3,1,-1,-1,-1,0,-1,1,1,0,0,0});
        var v=IntBuffer.allocate(2).put(0x01000001).put(0x020000ff);
        var probe=new VehicleProbe(); probe.total=90;
        probe.cpu(c,v,new int[]{1,5,0,0,2},1);
        var text=new java.io.StringWriter(); probe.print(new java.io.PrintWriter(text));
        for (String value : new String[]{"sampled=4 omitted=1","[0,0,0,-1,0] empty","4294967295","instanceBounds=false","examined=2 invalid=1 maxRecord=255 maxSlot=2 firstInvalid=1"})
            check(text.toString().contains(value));
        check(c.position()==30 && v.position()==2);
        System.out.println("PASS: vehicle scope, empty/filter/missing, upload IDs, signed/unsigned bounds, record/slot, actual indexed query arguments");
    }
    public static void main(String[] args) throws Exception {
        Files.createDirectory(dir);
        set(ArcGpu.class,"adapter",ArcGpu.identify("Intel", "Intel Arc B580"));
        set(ArcGpu.class,"renderer","Intel Arc B580"); set(ArcGpu.class,"vendor","Intel");
        set(ArcBridge.class,"addonLookupDone",true); set(ArcBridge.class,"addonLookupFailed",true);
        set(ArcGpu.class,"probed",true);
        View.enabled = false;
        ArcBridge.dumpNow();
        report("2D", "capture=skipped", "2D", "[One-Frame Capture]");
        View.enabled = true;
        ArcBridge.dumpNow();
        Capture old = Capture.pending;
        check(ArcBridge.dumpNow().startsWith("busy id="));
        old.expire(System.nanoTime() + 2_100_000_000L);
        report("timeout", "timed out / no 3D frame");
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
        check(Capture.finishing(frame) == 0);
        shaderChecks(); full(); frozenHits();
        delivery(); surfaces(); shadows(); commands(); privacy();
        System.out.println("PASS: one-frame delivery, busy, 2D, begin=false, timeouts, stale finish, partial");
    }
}
