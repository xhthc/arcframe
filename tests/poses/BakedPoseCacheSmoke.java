package viewpoint_arc017;

import java.lang.ref.WeakReference;
import java.util.Map;
import zombie.core.skinnedmodel.model.*;

public final class BakedPoseCacheSmoke {
    private static final class Shown {
        private ModelSlotRenderData skinsOf;
        private int[] skins = new int[1];
    }

    // Static fields cannot adapt to the instance handle signatures, forcing the Field fallback.
    private static final class Fallback {
        private static ModelSlotRenderData skinsOf;
        private static int[] skins = new int[1];
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Object field(Object target, String name) throws Exception {
        var f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void rebuild(Shown shown, ModelSlotRenderData slot) {
        long hits = ArcDiagnostics.count(ArcDiagnostics.P_BAKED_POSES_SKINNED);
        check(BakedPoseCache.before(shown, slot) && shown.skinsOf == null, "expected invalidation");
        shown.skinsOf = slot;
        if (shown.skins.length < slot.modelData.size()) shown.skins = new int[slot.modelData.size()];
        BakedPoseCache.after(shown, slot, true, true);
        check(!BakedPoseCache.before(shown, slot) && shown.skinsOf == slot, "expected hit");
        BakedPoseCache.after(shown, slot, false, true);
        check(ArcDiagnostics.count(ArcDiagnostics.P_BAKED_POSES_SKINNED) == hits + 1, "hit invalidated");
    }

    public static void main(String[] args) throws Exception {
        var shown = new Shown();
        var slot = new ModelSlotRenderData();
        var list = slot.modelData;
        list.add(new ModelInstanceRenderData());
        rebuild(shown, slot);
        var cache = BakedPoseCache.class.getDeclaredField("KNOWN");
        cache.setAccessible(true);
        var known = (Map<?, ?>) ((ThreadLocal<?>) cache.get(null)).get();
        var snapshot = known.get(shown);
        var first = ((WeakReference<?>[]) field(snapshot, "models"))[0];
        var tag = ((WeakReference<?>[]) field(snapshot, "tags"))[0];
        while (list.size() < 64) list.add(new ModelInstanceRenderData());
        list.get(63).model.isStatic = true;
        rebuild(shown, slot);
        check(known.get(shown) == snapshot, "snapshot replaced on growth");
        check((long) field(snapshot, "rigidBits") == Long.MIN_VALUE && field(snapshot, "rigid") == null, "bit 63");
        list.get(63).model.isStatic = false;
        rebuild(shown, slot);
        list.add(new ModelInstanceRenderData());
        rebuild(shown, slot);
        list.get(64).model.isStatic = true;
        rebuild(shown, slot);
        var models = (WeakReference<?>[]) field(snapshot, "models");
        var tags = (WeakReference<?>[]) field(snapshot, "tags");
        check(models[0] == first && tags[0] == tag, "unchanged references replaced");
        list.subList(1, list.size()).clear();
        rebuild(shown, slot);
        check(field(snapshot, "models") == models && field(snapshot, "tags") == tags, "shrink reallocated");
        for (int i = 1; i < models.length; i++) check(models[i] == null && tags[i] == null, "stale tail " + i);
        list.getFirst().model = new Model();
        rebuild(shown, slot);
        check(models[0] != first && tags[0] != tag, "stale replacement");
        list.getFirst().model.tag = new Object();
        rebuild(shown, slot);
        tags[0].clear();
        list.getFirst().model.tag = null;
        rebuild(shown, slot);
        models[0].clear();
        list.set(0, null);
        rebuild(shown, slot);
        list.set(0, new ModelInstanceRenderData());
        rebuild(shown, slot);
        ((WeakReference<?>) field(snapshot, "slot")).clear();
        rebuild(shown, slot);
        shown.skins = new int[0];
        rebuild(shown, slot);
        BakedPoseCache.after(shown, slot, false, false);
        check(shown.skinsOf == null && !(boolean) field(snapshot, "valid"), "failed hit still valid");
        check(models[0] == null && tags[0] == null && field(snapshot, "slot") == null, "failure retained references");
        rebuild(shown, slot);
        list.add(new ModelInstanceRenderData());
        check(BakedPoseCache.before(shown, slot), "missing refresh");
        shown.skinsOf = slot;
        BakedPoseCache.after(shown, slot, true, false);
        check(shown.skinsOf == null && !(boolean) field(snapshot, "valid"), "partial rebuild reused");
        rebuild(shown, slot);
        check(known.get(shown) == snapshot && field(snapshot, "models") == models, "capacity lost");
        var other = new ModelSlotRenderData();
        other.modelData.addAll(list);
        rebuild(shown, other);
        java.util.Collections.swap(other.modelData, 0, 1);
        rebuild(shown, other);
        other.modelData.clear();
        rebuild(shown, other);
        check(models[0] == null && tags[0] == null && models[1] == null && tags[1] == null, "empty slot tail");
        var fallback = new Fallback();
        Fallback.skinsOf = other;
        check(BakedPoseCache.before(fallback, other) && Fallback.skinsOf == null, "Field setter");
        Fallback.skinsOf = other;
        BakedPoseCache.after(fallback, other, true, true);
        check(!BakedPoseCache.before(fallback, other) && Fallback.skinsOf == other, "Field getter");

        rebuild(shown, slot);
        check(!BakedPoseCache.before(shown, slot), "expected hit before disable");
        shown.skins[0] = 7; // A skeleton change can rewrite an index before a later model fails.
        ArcConfig.enabled = false;
        try { BakedPoseCache.after(shown, slot, false, false); }
        finally { ArcConfig.enabled = true; }
        check(BakedPoseCache.before(shown, slot) && shown.skinsOf == null, "failed hit reused after mid-call disable");
        System.out.println("PASS: baked pose hits, growth, 64/65 rigid flags, shrink, replacement, cleared refs and failure");
    }
}
