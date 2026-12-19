package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;

@Patch(className = "viewpoint.render.ShellArena", methodName = "issue", isAdvice = true, strictMatch = true)
public final class Patch_AlchemistShellArenaIssue {
    @Patch.OnEnter(skipOn = true)
    public static boolean enter() {
        return AlchemistIndirect.shellArenaIssue();
    }
}
