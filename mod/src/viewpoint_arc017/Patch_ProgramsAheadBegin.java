package viewpoint_arc017;

import java.util.List;
import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.platform.ProgramsAhead", methodName = "begin", strictMatch = true, warmUp = true)
public final class Patch_ProgramsAheadBegin {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(0) List<?> programs) {
        // Both warmup paths have a current context here, before Thread.start publishes the shader job.
        if (ArcConfig.alchemistSupported()) ArcGpu.ensureProbed();
    }
}
