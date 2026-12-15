package viewpoint_arc017;

public final class CompatibilitySmoke {
    private static final String VIEWPOINT_0171 =
            "912c196630a3d881f75aa393a211ee0b70637f5336aaa4cb023ca1338cddf3fa";

    private CompatibilitySmoke() {}

    public static void main(String[] args) {
        expect(ArcCompatibility.Status.BASELINE_42_22, 42, 22, 0, null);
        expect(ArcCompatibility.Status.BASELINE_42_22, 42, 22, 2, null);
        expect(ArcCompatibility.Status.CANDIDATE_42_23, 42, 23, 0, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, null);
        expect(ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED, 42, 23, 0, "different");
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 23, 1, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 24, 0, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 42, 21, 0, VIEWPOINT_0171);
        expect(ArcCompatibility.Status.GAME_UNSUPPORTED, 43, 0, 0, VIEWPOINT_0171);
        System.out.println("PASS: baseline 42.22, pinned 42.23.0, fail-closed unknown builds");
    }

    private static void expect(ArcCompatibility.Status expected, int major, int minor, int patch, String sha) {
        var actual = ArcCompatibility.check(major, minor, patch, sha);
        if (actual != expected) {
            throw new AssertionError(major + "." + minor + "." + patch + ": expected " + expected + ", got " + actual);
        }
    }
}
