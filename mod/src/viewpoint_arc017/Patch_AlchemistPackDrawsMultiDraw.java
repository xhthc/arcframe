package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import viewpoint.platform.GlProgram;

@Patch(className = "viewpoint.render.PackDraws", methodName = "multiDraw", isAdvice = true, strictMatch = true)
public final class Patch_AlchemistPackDrawsMultiDraw {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(
            @Patch.Argument(0) GlProgram program,
            @Patch.Argument(1) int runBuffer,
            @Patch.Argument(2) long runOffset,
            @Patch.Argument(3) long cmdOffset) {
        return AlchemistIndirect.packDrawsMultiDraw(program, runBuffer, runOffset, cmdOffset);
    }
}
