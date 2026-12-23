package viewpoint_arc017;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import viewpoint.platform.GpuParts;
import viewpoint.platform.Profile;

/** Offline verification for {@link ViewpointProfilerBridge} against pinned Viewpoint 0.1.7.2. */
public final class ViewpointProfilerBridgeSmoke {
    private static final String SAMPLE_US =
            "58 fps | pack Deadwood-Moody"
            + " | gpu ms floors 0.21 shadow 2.40 gbuffer 4.15 occlusion 0.35 sky+light 3.10 far 0.80"
            + " outlines 0.12 glass 1.25 weather 0.44 air 0.90 bloom 0.30 post+taa 0.80 (14.82)"
            + " | gpu parts ms/frame: world 1.35, models 2.15, band 0.22, near cascade 1.05,"
            + " mid cascade 0.80, far cascade 0.55, rain map 0.18 (0.36 x 50%), clouds 0.72,"
            + " light 2.60, glass water 0.48, glass models 0.33, reflections 0.95,"
            + " reflection trace 0.61, taa 0.42"
            + " | render cpu ms floors 0.10 shadow 0.65 gbuffer 1.20 occlusion 0.12 sky+light 0.40"
            + " far 0.25 outlines 0.05 glass 0.20 weather 0.10 air 0.15 bloom 0.08 post+taa 0.15 (3.45)"
            + " | draws/frame 842 (mesh draws in them 310; arena 12.4/64.0 MB)"
            + " | draws/frame by source near 120, shell 18 (2.0 passes, 4.0 atlases), far 40,"
            + " models 300, packs 50, plain 314"
            + " | owned model instances drawn 150 | main ms cache 0.20 far 0.10 snapshot 0.30";

    private static final String SAMPLE_EU =
            "44 fps | pack Vivid"
            + " | gpu ms floors 0,30 shadow 3,10 gbuffer 5,00 occlusion 0,40 sky+light 3,20 far 1,00"
            + " outlines 0,15 glass 1,40 weather 0,50 air 0,85 bloom 0,35 post+taa 0,90 (17,15)"
            + " | gpu parts ms/frame: world 1,40, models 2,15, glass water 0,48,"
            + " rain map 0,20 (0,40 x 50%), fxaa or smaa 0,38, clouds 0,66"
            + " | render cpu ms floors 0,11 shadow 0,70 gbuffer 1,30 (2,11)"
            + " | draws/frame 600 (mesh draws in them 220; arena 10,0/64,0 MB)";

    private ViewpointProfilerBridgeSmoke() {}

    public static void main(String[] args) throws Exception {
        verifyReflectionAndNoMutation();
        verifyScene();
        for (String key : new String[]{"SCENE", "LISTS", "SHADOWS"}) {
            var fields = ViewpointProfilerBridge.class.getDeclaredField(key);
            fields.setAccessible(true);
            var counters = (java.util.Map<?,?>) fields.get(null);
            if (counters.size() != (key.equals("SCENE") ? 12 : 7) || counters.containsValue(null))
                throw new AssertionError("missing real fields " + counters);
        }
        System.out.println("PASS: resolved 12 Profile + 7 LampLists + 7 LampShadows fields");
        verifyUsSample();
        verifyEuLocaleSample();
        verifySanitization();
        verifyEdgeInputs();
        System.out.println("PASS: ViewpointProfilerBridgeSmoke completed");
    }

    private static void verifyReflectionAndNoMutation() throws Exception {
        ClassLoader loader = ViewpointProfilerBridgeSmoke.class.getClassLoader();
        Class<?> profileCls = Class.forName("viewpoint.platform.Profile", false, loader);
        Method reportMethod = profileCls.getMethod("report");
        if (!Modifier.isStatic(reportMethod.getModifiers()) || reportMethod.getReturnType() != String.class) {
            throw new AssertionError("Profile.report() ABI mismatch: " + reportMethod);
        }

        Class<?> reportsCls = Class.forName("viewpoint.platform.ProfileReports", false, loader);
        Method lastMethod = reportsCls.getDeclaredMethod("last");
        if (!Modifier.isStatic(lastMethod.getModifiers()) || lastMethod.getReturnType() != String.class) {
            throw new AssertionError("ProfileReports.last() ABI mismatch: " + lastMethod);
        }

        String beforeReport = Profile.report();
        long beforeFrames = GpuParts.framesRead();
        if (!beforeReport.startsWith("none yet:")) {
            throw new AssertionError("Unexpected initial Profile.report(): " + beforeReport);
        }

        String line = ViewpointProfilerBridge.snapshotReportLine();
        if (line != null) {
            throw new AssertionError("Expected null snapshot before 3D frames, got: " + line);
        }
        String section = ViewpointProfilerBridge.formatSection();
        expect(section,
                "[Viewpoint GPU Parts]",
                "Status: unavailable (no 10s profiler sample yet");

        StringBuilder appended = new StringBuilder("prefix\n");
        ViewpointProfilerBridge.appendSection(appended);
        if (!appended.toString().equals("prefix\n" + section)) {
            throw new AssertionError("appendSection mismatch: " + appended);
        }
        ViewpointProfilerBridge.appendSection(null);

        Field cachedField = ViewpointProfilerBridge.class.getDeclaredField("cached");
        cachedField.setAccessible(true);
        Object state = cachedField.get(null);
        if (state == null) {
            throw new AssertionError("Expected cached lookup state");
        }
        Method sourceGetter = state.getClass().getDeclaredMethod("source");
        sourceGetter.setAccessible(true);
        Object source = sourceGetter.invoke(state);
        if (!"viewpoint.platform.Profile.report".equals(source)) {
            throw new AssertionError("Expected primary lookup source Profile.report, got: " + source);
        }

        if (!beforeReport.equals(Profile.report()) || GpuParts.framesRead() != beforeFrames || beforeFrames != 0L) {
            throw new AssertionError("Bridge mutated Viewpoint profiler state");
        }
        System.out.println("PASS: reflection lookup (" + source + "), no GL required, zero state mutation");
    }

    private static void verifyScene() throws Exception {
        Field report = Profile.class.getDeclaredField("report");
        report.setAccessible(true);
        String old = Profile.report();
        var lists = Profile.lampListsReport;
        var shadows = Profile.lampShadowsReport;
        var headlights = Profile.headlightsReport;
        try {
            Profile.lampListsReport = Profile.lampShadowsReport = Profile.headlightsReport = () -> {
                throw new AssertionError("must not consume profiler accumulators");
            };
            Profile.shellsInView = 23;
            Profile.shellVertices = 123456;
            Profile.bandVertices = 4294967317L;
            Profile.shellVerticesDrawn = 789L;
            Profile.farLampCards = 32;
            report.set(null, SAMPLE_US + " | lamp shadows 2 of 4 (512 texels), faces drawn/frame 0.50 (world 0.25, poses 0.25)"
                    + " | headlights 2 | lamp lists 17,5 lamps, 9,0 listed; a cluster holding any holds 2,1 (most 6), 30% of clusters hold any"
                    + " | far cells in view 4 of 8 (1k tree cards, 33 lamp cards; colours 1 full, 2 half, 1 quarter), shell blocks in view 22 (0.1M vertices held; drawn 0.1M in the band, 0.0M past it)");
            String section = ViewpointProfilerBridge.formatSection();
            expect(section, "[Viewpoint Scene Counters]", "lamp lists: 17.5 lamps, 9.0 listed", "most 6", "lamp shadows: 2 of 4",
                    "headlights: 2", "shell blocks in view 22", "shell blocks=23", "shellVertices=123456", "bandVertices=4294967317",
                    "shellVerticesDrawn=789", "farLampCards=32");
            if (!section.equals(ViewpointProfilerBridge.formatSection())) throw new AssertionError("destructive read");
            report.set(null, SAMPLE_US + " | lamp lists off | lamp shadows C:\\Users\\TestUser");
            String masked = ViewpointProfilerBridge.formatSection();
            expect(masked, "lamp lists: off", "lamp shadows: unavailable");
            reject(masked, "TestUser");
        } finally {
            report.set(null, old);
            Profile.lampListsReport = lists;
            Profile.lampShadowsReport = shadows;
            Profile.headlightsReport = headlights;
            Profile.shellsInView = Profile.shellVertices = Profile.farLampCards = 0;
            Profile.bandVertices = Profile.shellVerticesDrawn = 0;
        }
        System.out.println("PASS: cached lamp lists/shadows, headlights, shell blocks, farLampCards, 64-bit bandVertices; no supplier calls");
    }

    private static void verifyUsSample() {
        String out = ViewpointProfilerBridge.formatSectionFromReport(SAMPLE_US);
        expect(out,
                "[Viewpoint GPU Parts]",
                "latest profiler interval", "taa includes XeSS upscale",
                "Summary: fps=58, pack=Deadwood-Moody, gpu_total=14.82 ms, render_cpu_total=3.45 ms",
                "GPU Passes (ms): floors=0.21, shadow=2.40, gbuffer=4.15, occlusion=0.35, sky+light=3.10,"
                        + " far=0.80, outlines=0.12, glass=1.25, weather=0.44, air=0.90, bloom=0.30, post+taa=0.80",
                "Key GPU Parts (ms/frame): models=2.15, glass models=0.33, glass water=0.48,"
                        + " reflections=0.95, reflection trace=0.61, light=2.60, world=1.35,"
                        + " band=0.22, rain map=0.18 (0.36 x 50%), outlines=0.12 (pass), taa=0.42, clouds=0.72",
                "GPU Parts (ms/frame): world 1.35, models 2.15",
                "rain map 0.18 (0.36 x 50%)",
                "Render CPU (ms): total=3.45 (floors=0.10",
                "Draws/frame: 842 (mesh draws in them 310; arena 12.4/64.0 MB)"
                        + " | by source: near 120, shell 18 (2.0 passes, 4.0 atlases), far 40, models 300, packs 50, plain 314");
        reject(out, "owned model instances", "main ms cache", "fxaa or smaa=");
        System.out.println("PASS: US Viewpoint 0.1.7.2 report parsing");
    }

    private static void verifyEuLocaleSample() {
        String out = ViewpointProfilerBridge.formatSectionFromReport(SAMPLE_EU);
        expect(out,
                "[Viewpoint GPU Parts]",
                "Summary: fps=44, pack=Vivid, gpu_total=17.15 ms, render_cpu_total=2.11 ms",
                "Key GPU Parts (ms/frame): models=2.15, glass water=0.48, world=1.40,"
                        + " rain map=0.20 (0.40 x 50%), outlines=0.15 (pass), fxaa or smaa=0.38, clouds=0.66",
                "GPU Parts (ms/frame): world 1.40, models 2.15, glass water 0.48,"
                        + " rain map 0.20 (0.40 x 50%), fxaa or smaa 0.38, clouds 0.66",
                "Draws/frame: 600 (mesh draws in them 220; arena 10.0/64.0 MB)");
        reject(out, ", taa=");
        System.out.println("PASS: EU decimal-comma and fxaa/smaa parsing");
    }

    private static void verifySanitization() {
        String name = "PrivateModpack-007";
        String masked = ViewpointProfilerBridge.formatSectionFromReport(SAMPLE_US.replace("Deadwood-Moody", name));
        expect(masked, "pack=custom-" + Integer.toUnsignedString(name.hashCode(), 16));
        reject(masked, name);
        String drivePath = "D:" + "\\private\\secret\\pack";
        String pathSample = "58 fps | pack " + drivePath + " | gpu ms floors 0.21 (0.21)";
        String out1 = ViewpointProfilerBridge.formatSectionFromReport(pathSample);
        expect(out1, "pack=unavailable", "gpu_total=0.21 ms");
        reject(out1, "private", "secret", "D:\\");

        String ctrlSample = "58 fps | pack bad\u0007secret | gpu ms floors 0.21 (0.21)";
        String out2 = ViewpointProfilerBridge.formatSectionFromReport(ctrlSample);
        expect(out2, "pack=unavailable");
        reject(out2, "bad", "secret");

        String newlineSample = "58 fps | pack bad\r\nsecret | gpu ms floors 0.21 (0.21)";
        String out3 = ViewpointProfilerBridge.formatSectionFromReport(newlineSample);
        expect(out3, "Status: unavailable");
        reject(out3, "secret");

        String multilineWithCensus = SAMPLE_US + "\ncensus line ignored";
        String out4 = ViewpointProfilerBridge.formatSectionFromReport(multilineWithCensus);
        expect(out4, "gpu_total=14.82 ms");
        reject(out4, "census line ignored");
        System.out.println("PASS: path, control-char, and multi-line sanitization");
    }

    private static void verifyEdgeInputs() {
        String[] unavailableInputs = {
            null,
            "",
            "   \t\n",
            "none yet: one is made every 10 seconds while frames are drawn",
            "58 fps | pack default",
            "not a profiler line at all"
        };
        for (String input : unavailableInputs) {
            String out = ViewpointProfilerBridge.formatSectionFromReport(input);
            expect(out, "[Viewpoint GPU Parts]", "Status: unavailable (");
        }

        String partial = ViewpointProfilerBridge.formatSectionFromReport(
                "58 fps | pack default | gpu ms floors 0.21 shadow 2.40");
        expect(partial,
                "[Viewpoint GPU Parts]",
                "Summary: fps=58, pack=default, gpu_total=unavailable, render_cpu_total=unavailable",
                "GPU Passes (ms): floors=0.21, shadow=2.40",
                "Key GPU Parts (ms/frame): unavailable (not in report)",
                "GPU Parts (ms/frame): unavailable",
                "Render CPU (ms): unavailable",
                "Draws/frame: unavailable");
        System.out.println("PASS: null, empty, warm-up, truncated, and partial inputs");
    }

    private static void expect(String text, String... values) {
        for (String value : values) {
            if (!text.contains(value)) {
                throw new AssertionError("Missing [" + value + "] in:\n" + text);
            }
        }
    }

    private static void reject(String text, String... values) {
        for (String value : values) {
            if (text.contains(value)) {
                throw new AssertionError("Unexpected [" + value + "] in:\n" + text);
            }
        }
    }
}
