package viewpoint_arc017;

import java.util.Objects;

public final class StatusToastSmoke {
    private static final String OK = "ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage";
    private static final String WAIT = "WAITING 3D \u00b7 no hook yet";

    private static void at(long ms, boolean in3D, boolean show, String line, String expected) {
        String actual = Patch_ArcFrameToast.update(ms, in3D, show, () -> {
            if (line == null) throw new AssertionError("Unnecessary status poll at " + ms);
            return line;
        });
        if (!Objects.equals(actual, expected == null ? null : "ArcFrame  |  " + expected)) {
            throw new AssertionError("Unexpected toast at " + ms + ": " + actual);
        }
    }

    public static void main(String[] args) {
        at(0, false, true, null, null);
        at(100, true, true, WAIT, null);
        at(600, true, true, OK, OK);
        at(700, true, true, null, OK);
        at(4599, true, true, OK, OK);
        at(4600, true, true, null, null);
        at(9000, true, true, null, null);
        at(9100, false, true, "WAITING 3D", null);
        at(9200, true, true, WAIT, null);
        at(10700, true, true, WAIT, WAIT);
        at(11200, true, true, OK, OK);
        at(14700, true, true, null, null);
        at(15000, false, true, "WAITING 3D", null);
        at(15100, true, true, "CONFLICT \u00b7 ArcPatch", "CONFLICT \u00b7 ArcPatch");
        at(15200, true, false, null, null);
        at(15300, true, true, null, null);
        at(15400, false, true, "WAITING 3D", null);
        at(15500, true, false, null, null);
        at(15600, true, true, null, null);
        at(15700, false, true, "WAITING 3D", null);
        at(15800, true, true, "INACTIVE \u00b7 enabled=false", "INACTIVE \u00b7 enabled=false");
        System.out.println("PASS: Java toast, first hook, timeout, four seconds, no repeat, toggle and re-entry");
    }
}
