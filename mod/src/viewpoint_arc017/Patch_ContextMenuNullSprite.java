package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.iso.IsoObject;
import zombie.iso.sprite.IsoSprite;

@Patch(className = "zombie.iso.ISWorldObjectContextMenuLogic", methodName = "fetch")
public final class Patch_ContextMenuNullSprite {
    @Patch.OnEnter
    public static void enter(@Patch.Argument(1) IsoObject obj, @Patch.Local("arcSprite") IsoSprite patched) {
        if (!ArcConfig.isEnabled() || !ArcConfig.corpseNpeFix || obj == null) {
            return;
        }
        IsoSprite sprite = obj.getSprite();
        if (sprite != null && sprite.getName() == null && obj.getSpriteName() == null) {
            sprite.setName("");
            patched = sprite;
            ArcDiagnostics.hit(ArcDiagnostics.P_CORPSE_NPE);
        }
    }

    @Patch.OnExit(onThrowable = Throwable.class)
    public static void exit(@Patch.Local("arcSprite") IsoSprite patched) {
        if (patched != null && "".equals(patched.getName())) {
            patched.setName(null);
        }
    }
}
