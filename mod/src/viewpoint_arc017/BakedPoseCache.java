package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.Arrays;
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
    private record Access(Field slot, Field skins, MethodHandle getter, MethodHandle setter) {
        int[] read(Object shown) throws IllegalAccessException {
            if (getter != null) {
                try { return (int[]) getter.invokeExact(shown); }
                catch (Throwable unavailable) { /* Fall back to the accessible field. */ }
            }
            return (int[]) skins.get(shown);
        }

        void clear(Object shown) throws IllegalAccessException {
            if (setter != null) {
                try { setter.invokeExact(shown, (Object) null); return; }
                catch (Throwable unavailable) { /* Fall back to the accessible field. */ }
            }
            slot.set(shown, null);
        }
    }

    private static final ClassValue<Access> ACCESS = new ClassValue<>() {
        @Override protected Access computeValue(Class<?> type) {
            Field slot = field(type, "skinsOf"), skins = field(type, "skins");
            MethodHandle getter = null, setter = null;
            try {
                var lookup = MethodHandles.lookup();
                if (skins != null) getter = lookup.unreflectGetter(skins).asType(MethodType.methodType(int[].class, Object.class));
                if (slot != null) setter = lookup.unreflectSetter(slot).asType(MethodType.methodType(void.class, Object.class, Object.class));
            } catch (IllegalAccessException | RuntimeException | LinkageError unavailable) {
                // Restricted lookups can still use the fields directly.
            }
            return new Access(slot, skins, getter, setter);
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
        var known = KNOWN.get();
        try {
            if (!ArcConfig.isEnabled()) {
                known.remove(shown);
                return false;
            }
            Access access = ACCESS.get(shown.getClass());
            if (access.slot() == null) {
                warn("skinsOf is unavailable");
                return false;
            }
            Snapshot old = known.get(shown);
            if (access.skins() == null || slot == null || slot.modelData == null) {
                // Preserve the older conservative guard if optional validation cannot run.
                invalidate(shown, access, old, 0);
                return false;
            }
            int[] skins = access.read(shown);
            int n = slot.modelData.size();
            if (skins == null || skins.length < n || old == null || !old.matches(slot, n)) {
                invalidate(shown, access, old, n);
                return true;
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            warn(unavailable.getClass().getSimpleName());
            fallback(shown, known);
        }
        return false;
    }

    public static void after(Object shown, ModelSlotRenderData slot, boolean refresh, boolean success) {
        if (shown == null || (success && !refresh)) return;
        var known = KNOWN.get();
        try {
            if (!ArcConfig.isEnabled()) {
                known.remove(shown);
                return;
            }
            if (!success) {
                // When upstream exits part-way through a rebuild, do not reuse a partially written table.
                invalidate(shown, ACCESS.get(shown.getClass()), known.get(shown), 0);
            } else if (slot != null && slot.modelData != null) {
                known.computeIfAbsent(shown, key -> new Snapshot()).update(slot);
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            warn(unavailable.getClass().getSimpleName());
            fallback(shown, known);
        }
    }

    private static void invalidate(Object shown, Access access, Snapshot old, int keep) throws IllegalAccessException {
        if (old != null) old.invalidate(keep);
        if (access.slot() == null) return;
        access.clear(shown);
        ArcDiagnostics.hit(ArcDiagnostics.P_BAKED_POSES_SKINNED);
    }

    private static void fallback(Object shown, Map<Object, Snapshot> known) {
        try {
            invalidate(shown, ACCESS.get(shown.getClass()), known.get(shown), 0);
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
        @SuppressWarnings("unchecked")
        private static final WeakReference<Object>[] EMPTY = (WeakReference<Object>[]) new WeakReference<?>[0];
        private WeakReference<Object> slot;
        private WeakReference<Object>[] models = EMPTY, tags = EMPTY;
        private boolean valid;
        private int count;
        private long rigidBits;
        private boolean[] rigid;

        void invalidate(int keep) {
            valid = false;
            if (keep == 0) slot = null;
            if (keep < count) {
                Arrays.fill(models, keep, count, null);
                Arrays.fill(tags, keep, count, null);
                count = keep;
            }
        }

        void update(ModelSlotRenderData data) {
            int n = data.modelData.size();
            invalidate(n);
            if (models.length < n) {
                models = Arrays.copyOf(models, n);
                tags = Arrays.copyOf(tags, n);
            }
            if (n > Long.SIZE && (rigid == null || rigid.length < n)) rigid = new boolean[n];
            slot = ref(slot, data);
            count = n;
            rigidBits = 0;
            for (int i = 0; i < n; i++) {
                Model model = modelAt(data, i);
                models[i] = ref(models[i], model);
                tags[i] = ref(tags[i], model == null ? null : model.tag);
                boolean fixed = model != null && model.isStatic;
                if (n > Long.SIZE) rigid[i] = fixed;
                else if (fixed) rigidBits |= 1L << i;
            }
            valid = true;
        }

        boolean matches(ModelSlotRenderData data, int n) {
            if (!valid || count != n || !slot.refersTo(data)) return false;
            for (int i = 0; i < n; i++) {
                Model model = modelAt(data, i);
                boolean fixed = n > Long.SIZE ? rigid[i] : (rigidBits & (1L << i)) != 0;
                if (!same(models[i], model)
                        || !same(tags[i], model == null ? null : model.tag)
                        || fixed != (model != null && model.isStatic)) return false;
            }
            return true;
        }

        private static WeakReference<Object> ref(WeakReference<Object> old, Object value) {
            if (value == null) return null;
            return old != null && old.refersTo(value) ? old : new WeakReference<>(value);
        }

        private static boolean same(WeakReference<Object> ref, Object now) {
            return ref == null ? now == null : now != null && ref.refersTo(now);
        }
    }
}
