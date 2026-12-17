package viewpoint_arc017;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import zombie.core.skinnedmodel.model.Model;
import zombie.core.skinnedmodel.model.ModelInstanceRenderData;
import zombie.core.skinnedmodel.model.ModelSlotRenderData;

/**
 * Upstream keys on slot identity, skeleton and epoch. A pooled slot can keep the same identity
 * while growing, reordering or replacing a model. Validate the shape, not the animated palette.
 */
public final class BakedPoseCache {
    private static final ThreadLocal<Map<Object, Snapshot>> KNOWN = ThreadLocal.withInitial(WeakHashMap::new);
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    private record Access(Field slot, Field skins) {}

    private static final ClassValue<Access> ACCESS = new ClassValue<>() {
        @Override protected Access computeValue(Class<?> type) {
            return new Access(field(type, "skinsOf"), field(type, "skins"));
        }
    };

    private BakedPoseCache() {}

    private static Field field(Class<?> type, String name) {
        try {
            Field f = type.getDeclaredField(name);
            return f.trySetAccessible() ? f : null;
        } catch (ReflectiveOperationException | SecurityException unavailable) {
            return null;
        }
    }

    public static boolean before(Object shown, ModelSlotRenderData slot) {
        if (shown == null) return false;
        try {
            if (!ArcConfig.isEnabled()) {
                KNOWN.get().remove(shown);
                return false;
            }
            Access access = ACCESS.get(shown.getClass());
            if (access.slot() == null) {
                warn("skinsOf is unavailable");
                return false;
            }
            if (access.skins() == null || slot == null || slot.modelData == null) {
                // Preserve the older conservative guard if optional validation cannot run.
                invalidate(shown, access);
                return false;
            }
            int[] skins = (int[]) access.skins().get(shown);
            Snapshot old = KNOWN.get().get(shown);
            if (skins == null || skins.length < slot.modelData.size() || old == null || !old.matches(slot)) {
                invalidate(shown, access);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            warn(unavailable.getClass().getSimpleName());
            fallback(shown);
        }
        return false;
    }

    public static void after(Object shown, ModelSlotRenderData slot, boolean refresh, boolean success) {
        if (shown == null || !ArcConfig.isEnabled()) return;
        try {
            if (!success) {
                // When upstream exits part-way through a rebuild, do not reuse a partially written table.
                invalidate(shown, ACCESS.get(shown.getClass()));
            } else if (refresh && slot != null && slot.modelData != null) {
                KNOWN.get().put(shown, new Snapshot(slot));
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            warn(unavailable.getClass().getSimpleName());
            fallback(shown);
        }
    }

    private static void invalidate(Object shown, Access access) throws IllegalAccessException {
        KNOWN.get().remove(shown);
        if (access.slot() == null) return;
        access.slot().set(shown, null);
        ArcDiagnostics.hit(ArcDiagnostics.P_BAKED_POSES_SKINNED);
    }

    private static void fallback(Object shown) {
        try {
            invalidate(shown, ACCESS.get(shown.getClass()));
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            warn(unavailable.getClass().getSimpleName());
        }
    }

    private static void warn(String message) {
        if (WARNED.compareAndSet(false, true))
            System.out.println("[Viewpoint ArcB580] BakedPoses cache guard: " + message);
    }

    private static Model modelAt(ModelSlotRenderData slot, int i) {
        ModelInstanceRenderData data = slot.modelData.get(i);
        return data == null ? null : data.model;
    }

    private static final class Snapshot {
        private final WeakReference<ModelSlotRenderData> slot;
        private final WeakReference<?>[] models;
        private final WeakReference<?>[] tags;
        private final boolean[] rigid;

        Snapshot(ModelSlotRenderData data) {
            slot = new WeakReference<>(data);
            int n = data.modelData.size();
            models = new WeakReference<?>[n];
            tags = new WeakReference<?>[n];
            rigid = new boolean[n];
            for (int i = 0; i < n; i++) {
                Model model = modelAt(data, i);
                models[i] = ref(model);
                tags[i] = ref(model == null ? null : model.tag);
                rigid[i] = model != null && model.isStatic;
            }
        }

        boolean matches(ModelSlotRenderData data) {
            if (slot.get() != data || models.length != data.modelData.size()) return false;
            for (int i = 0; i < models.length; i++) {
                Model model = modelAt(data, i);
                if (!same(models[i], model)
                        || !same(tags[i], model == null ? null : model.tag)
                        || rigid[i] != (model != null && model.isStatic)) return false;
            }
            return true;
        }

        private static WeakReference<?> ref(Object value) {
            return value == null ? null : new WeakReference<>(value);
        }

        private static boolean same(WeakReference<?> before, Object now) {
            return before == null ? now == null : now != null && before.get() == now;
        }
    }
}
