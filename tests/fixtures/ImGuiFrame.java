package viewpoint.platform;

// Test double: the binding reuses the saved Java wrapper when reading the native context.
public final class ImGuiFrame {
    private static volatile boolean failed;
    private static final ImGuiFrame wrapper = new ImGuiFrame();
    private static final ImGuiFrame context = readContext(123456789L);
    public long ptr;

    private static ImGuiFrame readContext(long current) {
        wrapper.ptr = current;
        return wrapper;
    }

    public static void afterApproval() {
        long saved = context.ptr;
        readContext(987654321L);
        if (context.ptr == saved) throw new AssertionError("Expected a shared wrapper");
        // Control: restoring a native context before the next draw preserves its pointer.
        readContext(saved);
        if (context.ptr != saved) throw new AssertionError("Restored context lost");
        // Conditional case: no current context after closing the approval dialog.
        readContext(0);
        if (context == null || context.ptr != 0) throw new AssertionError("Expected a non-null wrapper with a zero pointer");
    }
}
