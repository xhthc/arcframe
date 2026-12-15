package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import net.bytebuddy.asm.Advice;
import zombie.core.skinnedmodel.model.ModelSlotRenderData;

@Patch(className = "viewpoint.models.BakedPoses", methodName = "skinned", isAdvice = true, warmUp = true)
public final class Patch_BakedPosesSkinned {
    @Patch.OnEnter
    public static void enter(@Advice.Argument(0) Object shown,
                             @Advice.Argument(1) ModelSlotRenderData slot,
                             @Advice.Local("arcSkinRefresh") boolean refresh) {
        refresh = BakedPoseCache.before(shown, slot);
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Advice.Argument(0) Object shown,
                            @Advice.Argument(1) ModelSlotRenderData slot,
                            @Advice.Local("arcSkinRefresh") boolean refresh,
                            @Advice.Return boolean success,
                            @Advice.Thrown Throwable failure) {
        BakedPoseCache.after(shown, slot, refresh, success && failure == null);
    }
}
