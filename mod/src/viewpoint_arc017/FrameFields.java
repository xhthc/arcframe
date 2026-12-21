package viewpoint_arc017;

/** Pinned Viewpoint fields and settings. Never stringify game objects. */
final class FrameFields {
    static final String NA = "unavailable (field)";
    private FrameFields() {}

    static String hex(int n) { return "0x" + Integer.toHexString(n).toUpperCase(java.util.Locale.ROOT); }

    static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName("viewpoint." + name, false, Main.class.getClassLoader());
    }

    static Object get(Object target, String name) {
        if (target == null || target == NA) return NA;
        try {
            Class<?> type = target instanceof String s ? type(s) : target.getClass();
            var field = type.getDeclaredField(name);
            if (field.trySetAccessible()) return field.get(target instanceof String ? null : target);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {}
        return NA;
    }

    static int number(Object target, String name) {
        Object value = get(target, name);
        if (value instanceof Integer i) return i;
        throw new IllegalStateException();
    }

    static Object call(Object target, String name) {
        try {
            Class<?> type = target instanceof String s ? type(s) : target.getClass();
            var method = type.getMethod(name);
            if (method.trySetAccessible()) return method.invoke(target instanceof String ? null : target);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {}
        return NA;
    }

    // FloorGather.<clinit> registers floors.baked. Reading its field before registration could initialize it.
    static Object floorToggle() {
        Object toggle = liveSetting("floors.baked");
        return toggle == null || toggle == NA ? NA : call(toggle, "get");
    }

    static Object liveSetting(String key) {
        try {
            var find = type("platform.LiveSettings").getDeclaredMethod("find", String.class);
            if (find.trySetAccessible()) return find.invoke(null, key);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {}
        return NA;
    }

    static String value(Object target, String name) {
        Object v = get(target, name);
        return v instanceof Number || v instanceof Boolean ? v.toString() : NA;
    }

    static String pack(Object active) {
        Object id = get(get(active, "pack"), "id");
        if (!(id instanceof String name)) return "unavailable (pack not initialized)";
        return packLabel(name) + " generation=" + value(active, "generation");
    }

    static String packLabel(String name) {
        return switch (name) {
            case "default", "Default", "vivid", "Vivid", "library", "Library", "normal", "Normal", "somber", "Somber",
                 "Deadwood-Moody", "Deadwood-Vibrant" -> name;
            default -> "custom-" + Integer.toUnsignedString(name.hashCode(), 16);
        };
    }
}
