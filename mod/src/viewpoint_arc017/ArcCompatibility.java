package viewpoint_arc017;

import zombie.core.Core;
import zombie.core.GameVersion;

final class ArcCompatibility {
    private static final String VIEWPOINT_0171 =
            "912c196630a3d881f75aa393a211ee0b70637f5336aaa4cb023ca1338cddf3fa";
    private static final String VIEWPOINT_0172 =
            "5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485";
    private static final String VIEWPOINT_0172_DEC20 =
            "2acbefd11a7676c28efa661d440967c75ae992156b6ea52b2b35b38597f7f4bc";

    enum Status {
        BASELINE_42_22(true, "PZ 42.22 baseline"),
        CANDIDATE_42_23(true, "PZ 42.23.0 + Viewpoint 0.1.7.1 (offline ABI checked)"),
        CANDIDATE_42_23_0172(true, "PZ 42.23.0 + Viewpoint 0.1.7.2 (offline ABI checked)"),
        GAME_UNSUPPORTED(false, "unsupported Project Zomboid version"),
        VIEWPOINT_MISSING(false, ArcBuildInfo.MISSING),
        VIEWPOINT_UNAVAILABLE(false, "Viewpoint SHA-256 unavailable"),
        VIEWPOINT_UNSUPPORTED(false, "PZ 42.23.0 requires a tested Viewpoint 0.1.7.1 or 0.1.7.2 binary"),
        VERSION_UNAVAILABLE(false, "game version unavailable");

        final boolean supported;
        final String detail;

        Status(boolean supported, String detail) {
            this.supported = supported;
            this.detail = detail;
        }
    }

    private static final class Runtime {
        static final Status INITIAL = detect();
        static volatile Status current = INITIAL;
    }

    private ArcCompatibility() {}

    static boolean supported() {
        return Runtime.current.supported;
    }

    static Status status() {
        return Runtime.current;
    }

    // Only the loader may retry. Render hooks always read the published verdict.
    static synchronized boolean retryMissing() {
        if (status() != Status.VIEWPOINT_MISSING) return false;
        Runtime.current = detect();
        ArcConfig.refreshFrameBetweenBlocked();
        return true;
    }

    static String loadOrder() {
        return switch (Runtime.INITIAL) {
            case VIEWPOINT_MISSING -> status() == Status.VIEWPOINT_MISSING
                    ? "viewpoint.Main missing at ArcFrame startup" : "ArcFrame first; rechecked at viewpoint.Main.main";
            case CANDIDATE_42_23, CANDIDATE_42_23_0172, VIEWPOINT_UNSUPPORTED -> "viewpoint.Main visible at ArcFrame startup";
            default -> "unknown";
        };
    }

    static String description() {
        Status status = status();
        return (status.supported ? "compatible: " : "inactive: ") + status.detail;
    }

    static Status check(int major, int minor, int patch, String viewpointSha) {
        if (major == 42 && minor == 22) {
            return Status.BASELINE_42_22;
        }
        if (major == 42 && minor == 23 && patch == 0) {
            if (VIEWPOINT_0171.equals(viewpointSha)) return Status.CANDIDATE_42_23;
            if (VIEWPOINT_0172.equals(viewpointSha) || VIEWPOINT_0172_DEC20.equals(viewpointSha))
                return Status.CANDIDATE_42_23_0172;
            if (ArcBuildInfo.MISSING.equals(viewpointSha)) return Status.VIEWPOINT_MISSING;
            if (ArcBuildInfo.UNKNOWN.equals(viewpointSha)) return Status.VIEWPOINT_UNAVAILABLE;
            return Status.VIEWPOINT_UNSUPPORTED;
        }
        return Status.GAME_UNSUPPORTED;
    }

    private static Status detect() {
        try {
            GameVersion game = Core.getInstance().getGameVersion();
            int major = game.getMajor();
            int minor = game.getMinor();
            if (major != 42 || minor != 23) {
                // In 42.22 GameVersion has no patch component; preserve the released baseline.
                return check(major, minor, 0, null);
            }
            int patch = (int) GameVersion.class.getMethod("getPatch").invoke(game);
            if (patch != 0) {
                return Status.GAME_UNSUPPORTED;
            }
            String sha = ArcBuildInfo.viewpointHash();
            Status status = check(major, minor, patch, sha);
            if (status == Status.VIEWPOINT_UNSUPPORTED) ArcBuildInfo.prepareFingerprint(major, minor, patch, sha);
            return status;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return Status.VERSION_UNAVAILABLE;
        }
    }
}
