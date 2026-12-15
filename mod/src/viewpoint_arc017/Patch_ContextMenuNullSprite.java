package viewpoint_arc017;

import me.zed_0xff.zombie_buddy.Patch;
import zombie.iso.IsoObject;
import zombie.iso.sprite.IsoSprite;

@Patch(className = "zombie.iso.ISWorldObjectContextMenuLogic", methodName = "fetch")
public final class Patch_ContextMenuNullSprite {
    public static final ThreadLocal<IsoSprite> PATCHED_SPRITE = new ThreadLocal<>();

    @Patch.OnEnter
    public static void enter(@Patch.Argument(1) IsoObject obj) {
        PATCHED_SPRITE.remove();
        if (!ArcConfig.isEnabled() || !ArcConfig.corpseNpeFix || obj == null) {
            return;
        }
        IsoSprite sprite = obj.getSprite();
        if (sprite != null && sprite.getName() == null && obj.getSpriteName() == null) {
            sprite.setName("");
            PATCHED_SPRITE.set(sprite);
            ArcDiagnostics.hit(ArcDiagnostics.P_CORPSE_NPE);
        }
    }

    @Patch.OnExit
    public static void exit() {
        IsoSprite sprite = PATCHED_SPRITE.get();
        if (sprite != null) {
            PATCHED_SPRITE.remove();
            if ("".equals(sprite.getName())) {
                sprite.setName(null);
            }
        }
    }
}
