package org.lwjgl.opengl;

public final class GL31 extends GL11 {
    public static boolean failCopy;
    public static void glCopyBufferSubData(int from, int to, long src, long dst, long bytes) {
        if (from != 0x8F36 || to != 0x8F37 || src != 0 || dst != 0) throw new AssertionError();
        calls.add("copy " + GL15.read + " " + GL15.write + " " + bytes);
        if (failCopy) error = 0x502;
    }
}
