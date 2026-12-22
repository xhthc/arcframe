package viewpoint_arc017;

public final class Main {
    private static boolean fingerprintLogged;

    public static void onViewpointStartup() {
        if (ArcCompatibility.retryMissing()) main(null);
    }

    public static synchronized void main(String[] args) {
        if (ArcCompatibility.status() == ArcCompatibility.Status.VIEWPOINT_MISSING) {
            System.out.println("[ArcFrame] inactive: viewpoint.Main not on classpath; deferring SHA check until Viewpoint starts");
            return;
        }
        if (!ArcCompatibility.supported()) {
            if (ArcCompatibility.status() == ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED && !fingerprintLogged) {
                fingerprintLogged = true;
                System.out.println("[ArcFrame][VIEWPOINT_UNSUPPORTED] " + ArcBuildInfo.fingerprint);
            }
            System.out.println("[Viewpoint ArcB580] " + ArcBridge.compatibilityStatus());
            return;
        }
        ArcDiagnostics.startWorker();
        System.out.println("[Viewpoint ArcB580] v" + ArcDiagnostics.VERSION
                + " loaded (Viewpoint 0.1.7 Addon UI + Intel Arc auto-detect + per-patch toggles & diagnostics; "
                + "enabled=" + ArcConfig.enabled + ", intelOnly=" + ArcConfig.intelOnly
                + ", ArcSafe=" + ArcConfig.arcSafe() + ") | " + ArcBridge.compatibilityStatus());
    }
}
