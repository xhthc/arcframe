package viewpoint_arc017;

import java.io.PrintWriter;
import java.util.LinkedHashSet;
import java.util.List;
import static viewpoint_arc017.FrameFields.*;
import static viewpoint_arc017.ArcDiagnostics.*;

final class FrameSnapshot {
    static final String[] TIMES = {"WorldRenderer.begin", "ShadowPass.draw", "SurfacePass.gbuffer", "SurfacePass.light",
            "FarPass.draw", "WorldRenderer.finish", "FrameStreamSync.frameEnded", "glFenceSync"};
    final long[] starts = new long[TIMES.length], ns = new long[TIMES.length];
    final SurfaceProbe surface = new SurfaceProbe(this);
    final VehicleProbe vehicles = new VehicleProbe();
    final long[] stream = streamCounters(count(P_FRAMESTREAM_RESERVE_WRAP));
    private static final int[] OBSERVED = {P_SHADOW_DRAW,P_CASCADE_COPY,P_CONTACT_SHADOWS,P_AIR_LUTS_SKYLIGHT,P_CLOUD_TRACE,
            P_SKY_CLOUDS,P_REFLECTIONS,P_UPSCALE_RUN,P_FRAME_GEN,P_PACK_STAGES,P_WALL_BAKER,P_FLOOR_BAKER,P_WALL_ARRAY};
    private final long[] delta = new long[COUNT];
    long[] totals;
    private final boolean[] observed = new boolean[COUNT];
    String[] shaders;
    boolean streamOn = ArcConfig.groupActive(ArcConfig.GRP_FRAMESTREAM);
    boolean iris, glStopped, fgSkipped, upscaleSeen, rotationFences;
    Object frameGeneration;
    String lamps;
    long readNs, glNs, otherNs, waitNs;
    int waitResult;
    private final LinkedHashSet<String> problems = new LinkedHashSet<>();
    String problem, runtime = NA, cascades = NA, upscale = NA, compression = NA, streamInfo = NA;

    FrameSnapshot(long start) {
        java.util.Arrays.fill(ns, -1);
        starts[0] = start;
        for (int id : OBSERVED) { delta[id] = count(id); observed[id] = enabled(id); }
    }

    private static boolean enabled(int id) {
        return ArcConfig.groupActive(switch (id) {
            case P_SHADOW_DRAW,P_CASCADE_COPY -> ArcConfig.GRP_SHADOWS;
            case P_CONTACT_SHADOWS -> ArcConfig.GRP_COMPUTE;
            case P_AIR_LUTS_SKYLIGHT,P_CLOUD_TRACE,P_SKY_CLOUDS -> ArcConfig.GRP_SKY;
            case P_WALL_BAKER,P_FLOOR_BAKER,P_WALL_ARRAY -> ArcConfig.GRP_WORLD;
            default -> ArcConfig.GRP_POST;
        });
    }

    private String hits(int id) {
        return NAMES[id] + " delta=" + (!observed[id] ? "unavailable (observer disabled)" :
                totals[id]==0 ? "unavailable (hook not observed)" : delta[id]) + " session=" + totals[id];
    }

    void start(int pass) { starts[pass] = System.nanoTime(); }
    void stop(int pass, long now) { if (starts[pass] != 0) ns[pass] = now - starts[pass]; }
    void missing(String why) {
        if (why == null || why.isBlank()) return;
        if (problems.add(why)) problem = String.join("; ", problems);
    }
    List<String> partialReasons() { return List.copyOf(problems); }

    void runtime() {
        long start = System.nanoTime();
        Object frame = get("render.WorldRenderer","frame"), pipeline = get(frame,"pipeline");
        Object branch = get("render.WorldRenderer","irisDrawn");
        iris = Boolean.TRUE.equals(branch);
        Object vanilla = call("platform.Graphics","vanilla");
        Object scene = get(frame,"scene"), strength = get(scene,"sunStrength");
        lamps = ViewpointProfilerBridge.captureLamps(scene);
        String sizes = "internal=" + value(frame,"width") + "x" + value(frame,"height") + " output=" + value(frame,"outputWidth")
                + "x" + value(frame,"outputHeight") + " renderScale=" + value(pipeline,"renderScale") + "%";
        String mode = NA;
        if (get(pipeline,"upscaler") instanceof Integer i && get(pipeline,"UPSCALING_MODES") instanceof List<?> modes
                && i>=0 && i<modes.size() && modes.get(i) instanceof String name && name.matches("off|fsr3|xess|dlss")) mode = name;
        frameGeneration = call(get("platform.Graphics","FRAME_GENERATION"),"get");
        upscale = sizes + " upscaler=" + mode + " frame.upscaled=" + value(frame,"upscaled")
                + " FRAME_GENERATION=" + frameGeneration
                + " ArcSafe=" + ArcConfig.arcSafe() + " frameBetweenBlocked=" + ArcConfig.frameBetweenBlocked();
        runtime = "viewEnabled=true graphicsMode=" + (vanilla instanceof Boolean b ? b ? "Vanilla" : "Modern" : NA)
                + " irisDrawn=" + value("render.WorldRenderer","irisDrawn") + " frameIndex=" + value(frame,"index")
                + "\npackRequested=" + pack(get("platform.ShaderPacks","active")) + " packDrawn=" + pack(get("platform.ShaderPacks","drawn"))
                + " packProgram=" + pack(get("platform.GlProgram","pack")) + "\n" + upscale
                + "\nsunShadows=" + value(pipeline,"shadows") + " sunStrength=" + value(get(frame,"scene"),"sunStrength")
                + " sunAboveThreshold=" + (strength instanceof Float sun ? sun>.02f : NA) + " frameSun=" + value(frame,"sun")
                + " shadowCascades=" + value(pipeline,"shadowCascades") + " shadowResolution=" + value(pipeline,"shadowResolution")
                + " farShadows=" + value(pipeline,"farShadows") + " lampShadows=" + value(pipeline,"lampShadows")
                + " contactShadows=" + value(pipeline,"contactShadows") + "\nfloors.baked=" + floorToggle()
                + " floorSurfaces=" + value(pipeline,"floorSurfaces");
        if (runtime.contains("unavailable")) missing("runtime field unavailable");
        try { compression = Boolean.toString(zombie.core.Core.getInstance().getOptionTextureCompression()); }
        catch (RuntimeException | LinkageError ignored) {}
        otherNs += System.nanoTime()-start;
        start = System.nanoTime();
        cascades = CascadeProbe.snapshot(this);
        glNs += System.nanoTime()-start;
    }

    void freeze() {
        long start = System.nanoTime();
        totals = snapshotHits();
        for (int id : OBSERVED) {
            delta[id] = totals[id]-delta[id];
            observed[id] &= enabled(id);
        }
        shaders = ShaderFix.snapshot();
        if (vehicles.issuing) vehicles.endIssue(false,false);
        if (!iris) {
            for (int i=1;i<=4;i++) if (ns[i]<0) missing(TIMES[i] + " incomplete or hook unavailable");
            missing(vehicles.missing());
        }
        if (glStopped) missing("GL restoration unverified");
        long[] end = streamCounters(totals[P_FRAMESTREAM_RESERVE_WRAP]);
        for (int i=0; i<stream.length; i++) stream[i] = end[i]-stream[i];
        streamInfo = "frameBytes=" + value("render.FrameStream","frameBytes") + " ringBytes=" + value("render.FrameStream","size");
        if (streamInfo.contains(NA)) missing("FrameStream fields");
        streamOn &= ArcConfig.groupActive(ArcConfig.GRP_FRAMESTREAM);
        if (streamOn && !rotationFences && ns[7]<0) missing("fence hook not observed");
        otherNs += System.nanoTime()-start;
    }

    static void print(PrintWriter w, FrameSnapshot f, String reason) {
        for (String section : new String[]{"Viewpoint Runtime", "Shadow Cascade FBOs", "Surface / G-buffer", "Vehicles / SSBO / MDI",
                "CPU Timings", "Capture Overhead", "FrameStream \u2014 Captured Frame", "Upscaling / Frame Generation", "Observed Passes",
                "Capture Completeness"}) {
            w.println("\n[" + section + "]");
            if (f == null) { w.println("unavailable (" + reason + ")"); continue; }
            switch (section) {
                case "Viewpoint Runtime" -> w.println(f.runtime);
                case "Shadow Cascade FBOs" -> {
                    w.println(f.cascades);
                    w.println("Completeness does not establish depth contents. Far/cached layers may not require a copy.");
                    w.println(f.hits(P_SHADOW_DRAW) + "; " + f.hits(P_CASCADE_COPY));
                }
                case "Surface / G-buffer" -> {
                    if (f.starts[2] == 0) w.println(f.iris ? "skipped (Iris)" : "unavailable (surface hook not observed)");
                    else f.surface.print(w);
                }
                case "Vehicles / SSBO / MDI" -> {
                    if (f.iris && !f.vehicles.modelSeen) w.println("skipped (Iris)"); else f.vehicles.print(w);
                }
                case "CPU Timings" -> {
                    for (int i=0;i<TIMES.length;i++) w.println(TIMES[i] + "=" + (f.ns[i]>=0 ? f.ns[i] + " ns" :
                            i==7 && !f.streamOn ? "skipped (disabled)" : i==7 && f.rotationFences ? "skipped (ping-pong fences on rotation)" :
                            f.iris && i>=1 && i<=4 ? "skipped (Iris)" : "incomplete / unavailable"));
                    w.println("begin includes nested passes. Fence submission is CPU time, not GPU waiting.");
                }
                case "Capture Overhead" -> w.println("readback=" + f.readNs + " ns GL inspection=" + f.glNs + " ns other measured=" + f.otherNs
                        + " ns; glReadPixels can stall subsequent work. Do not benchmark this frame.");
                case "FrameStream \u2014 Captured Frame" -> {
                    w.println(f.streamInfo);
                    if (!f.streamOn) w.println("wrap/clientWait/finishFallback unavailable (group disabled)");
                    else w.println("wrap=" + (f.stream[0]>0) + " wraps=" + f.stream[0] + " clientWait=" + f.stream[1]
                            + " lastResult=" + (f.waitResult==0 ? "N/A" : hex(f.waitResult)) + " clientWaitTime=" + f.waitNs + " ns exceptions=" + f.stream[2]
                            + " noFence=" + f.stream[3] + " finishFallback=" + f.stream[4] + " returned=" + f.stream[5] + " totalWrapWait=" + f.stream[6] + " ns");
                }
                case "Upscaling / Frame Generation" -> {
                    w.println(f.upscale);
                    w.println("UpscalePass.run=" + (f.upscaleSeen ? "observed" : "not observed") + " guard=" + (f.shaders==null ? NA : f.shaders[5])
                            + " FrameGenPass.runs skip=" + (f.fgSkipped ? "observed" : "not observed"));
                    w.println(f.hits(P_FRAME_GEN) + (f.delta[P_FRAME_GEN]==0 ? "; not observed in capture window" : ""));
                    w.println("Generation may occur later at presentation. Run entry does not prove vendor success.");
                }
                case "Observed Passes" -> {
                    w.println("Session counter differences at begin..finish. upscale_run and frame_gen count entry and exit.");
                    for (int id : OBSERVED) w.println(f.hits(id));
                }
                case "Capture Completeness" -> {
                    if (f.problems.isEmpty()) w.println("status=complete partialReasons=none");
                    else {
                        w.println("status=partial count=" + f.problems.size());
                        for (String item : f.problems) w.println("  - " + item);
                    }
                }
            }
        }
    }
}
