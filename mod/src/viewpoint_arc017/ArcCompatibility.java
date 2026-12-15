package viewpoint_arc017;

import zombie.core.Core;
import zombie.core.GameVersion;

final class ArcCompatibility {
    private static final String VIEWPOINT_0171 =
            "912c196630a3d881f75aa393a211ee0b70637f5336aaa4cb023ca1338cddf3fa";

    enum Status {
        BASELINE_42_22(true, "PZ 42.22 baseline"),
        CANDIDATE_42_23(true, "PZ 42.23.0 + Viewpoint 0.1.7.1 (offline ABI checked)"),
        GAME_UNSUPPORTED(false, "unsupported Project Zomboid version"),
        VIEWPOINT_UNSUPPORTED(false, "PZ 42.23 requires the tested Viewpoint 0.1.7.1 binary"),
        VERSION_UNAVAILABLE(false, "game version unavailable");

        final boolean supported;
        final String detail;

        Status(boolean supported, String detail) {
            this.supported = supported;
            this.detail = detail;
        }
    }

    private static final class Runtime {
        static final Status STATUS = detect();
    }

    private ArcCompatibility() {}

    static boolean supported() {
        return Runtime.STATUS.supported;
    }

    static String description() {
        Status status = Runtime.STATUS;
        return (status.supported ? "compatible: " : "inactive: ") + status.detail;
    }

    static Status check(int major, int minor, int patch, String viewpointSha) {
        if (major == 42 && minor == 22) {
            return Status.BASELINE_42_22;
        }
        if (major == 42 && minor == 23 && patch == 0) {
            return VIEWPOINT_0171.equals(viewpointSha) ? Status.CANDIDATE_42_23 : Status.VIEWPOINT_UNSUPPORTED;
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
            return check(major, minor, patch, ArcBuildInfo.viewpointHash());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return Status.VERSION_UNAVAILABLE;
        }
    }
}
