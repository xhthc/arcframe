package viewpoint_arc017;

public final class Main {
    public static void main(String[] args) {
        ArcDiagnostics.startWorker();
        System.out.println("[Viewpoint ArcB580] v" + ArcDiagnostics.VERSION
                + " loaded (Viewpoint 0.1.7 Addon UI + Intel Arc auto-detect + per-patch toggles & diagnostics; "
                + "enabled=" + ArcConfig.enabled + ", intelOnly=" + ArcConfig.intelOnly
                + ", ArcSafe=" + ArcConfig.arcSafe() + ")");
    }
}
