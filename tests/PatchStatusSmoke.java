package viewpoint_arc017;

import static viewpoint_arc017.ArcCompatibility.Status.*;

public final class PatchStatusSmoke {
    private static final ArcGpu.Adapter A = ArcGpu.identify("Intel", "Intel(R) Arc(TM) A750 Graphics");
    private static final ArcGpu.Adapter B = ArcGpu.identify("Intel", "Intel(R) Arc(TM) B580 Graphics");
    private static final ArcGpu.Adapter OTHER = ArcGpu.identify("Intel", "UHD Graphics");
    private static final ArcGpu.Adapter UNKNOWN = ArcGpu.identify(null, null);

    private static void expect(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) {
        ArcConfig.enabled = true;
        ArcConfig.intelOnly = true;
        ArcConfig.frameStreamSync = true;
        var supported = CANDIDATE_42_23_0172;
        expect("INACTIVE · PZ version unsupported", ArcBridge.status(GAME_UNSUPPORTED, false, null, false, false, null));
        expect("INACTIVE · PZ version unavailable", ArcBridge.status(VERSION_UNAVAILABLE, false, null, false, false, null));
        expect("INACTIVE · Viewpoint SHA mismatch", ArcBridge.status(VIEWPOINT_UNSUPPORTED, false, null, false, false, null));
        expect("INACTIVE · Viewpoint SHA unavailable", ArcBridge.status(ArcCompatibility.check(42, 23, 0, ArcBuildInfo.UNKNOWN), false, null, false, false, null));
        expect("WAITING 3D", ArcBridge.status(supported, false, null, false, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_WRITE);
        expect("WAITING 3D · no hook yet", ArcBridge.status(supported, true, A, true, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_PUT);
        expect("WAITING 3D · GPU probe", ArcBridge.status(supported, true, null, true, false, ""));
        expect("WAITING 3D · GPU probe", ArcBridge.status(supported, true, UNKNOWN, true, false, ""));
        expect("WAITING 3D · FrameStream layout", ArcBridge.status(supported, true, A, false, false, ""));
        expect("WAITING 3D · checking patches", ArcBridge.status(supported, true, A, true, false, null));
        for (String code : new String[]{"A310", "A380", "A580", "A750", "A770"}) {
            var gpu = ArcGpu.identify("Intel", "Intel(R) Arc(TM) " + code + " Graphics");
            expect("ACTIVE · OK · " + code + " · Alchemist", ArcBridge.status(supported, true, gpu, true, false, ""));
        }
        expect("ACTIVE · OK · B390 · Integrated Xe3", ArcBridge.status(supported, true, ArcGpu.identify("Intel", "Arc B390"), true, false, ""));
        for (String name : new String[]{"Intel(R) Arc(TM) Graphics", "Arc A780", "Arc A750 B580"}) {
            expect("ACTIVE · Arc (series unknown)", ArcBridge.status(supported, true, ArcGpu.identify("Intel", name), true, false, ""));
        }
        expect("BYPASSED · intelOnly: non-Arc", ArcBridge.status(supported, true, OTHER, true, false, ""));
        ArcConfig.intelOnly = false;
        expect("ACTIVE · Non-Arc", ArcBridge.status(supported, true, OTHER, true, false, ""));
        ArcConfig.intelOnly = true;
        expect("CONFLICT · StreamFix", ArcBridge.status(supported, false, null, false, false, "StreamFix"));
        expect("CONFLICT · ArcPatch + StreamFix", ArcBridge.status(supported, true, B, true, false, "ArcPatch + StreamFix"));
        expect("INACTIVE · FrameStream layout failed", ArcBridge.status(supported, true, B, true, true, "StreamFix"));
        ArcConfig.enabled = false;
        expect("INACTIVE · enabled=false", ArcBridge.status(supported, true, B, true, false, "ArcPatch"));
        ArcConfig.enabled = true;
        expect("WAITING 3D", ArcBridge.status(supported, false, B, true, false, ""));
        expect("WAITING 3D · no hook yet", ArcBridge.status(supported, true, B, true, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
        expect("ACTIVE · OK · B580 · Battlemage", ArcBridge.status(supported, true, B, true, false, ""));
        ArcConfig.frameStreamSync = false;
        expect("BYPASSED · FrameStream sync off", ArcBridge.status(supported, true, B, true, false, ""));
        System.out.println("PASS: patch status, both hook counters, re-entry, bypass, conflicts and failure priority");
    }
}
