package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.ModelBatches", methodName = "issue", isAdvice = true)
public final class Patch_AlchemistModelBatchesIssue {
    // A separate inner advice would be skipped along with the original issue body.
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(@Patch.This Object batch, @Patch.Argument(0) Object state) {
        if (Capture.captureArmed) Capture.event(15, batch, 0);
        return AlchemistIndirect.modelBatchesIssue(batch, state);
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Thrown Throwable thrown) {
        if (Capture.captureArmed) Capture.event(-15, thrown, 0);
    }
}
