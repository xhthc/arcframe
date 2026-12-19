package org.lwjgl.opengl;

public final class GL32 extends GL11 {
    private static long next;
    public static int result = 0x911A;
    public static long glFenceSync(int condition, int flags) {
        if (condition != 0x9117 || flags != 0) throw new AssertionError();
        calls.add("fence " + ++next);
        return next;
    }
    public static int glClientWaitSync(long sync, int flags, long ns) {
        if (flags != 1 || (ns != 50_000_000L && ns != 0)) throw new AssertionError(ns);
        calls.add("wait " + sync + " " + ns);
        return result;
    }
    public static void glDeleteSync(long sync) { calls.add("delete " + sync); }
}
