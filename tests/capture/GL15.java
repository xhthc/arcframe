package org.lwjgl.opengl;
public class GL15 extends GL11 {
    private static int next = 100;
    public static int glGenBuffers() { return ++next; }
    public static void glBufferData(int target, long size, int usage) {
        if (target != 36671 || size < 40 || usage != 35040) throw new AssertionError();
    }
    public static void glBufferSubData(int target, long offset, java.nio.IntBuffer data) {
        if (target != 36671 || offset != 0 || !data.isDirect() || data.remaining() != 10) throw new AssertionError();
        calls.add("upload " + target);
    }
    public static void glBufferData(int target, java.nio.IntBuffer data, int usage) {
        int expected = target == 36663 ? 2 : 10;
        if (usage != 35040 || !data.isDirect() || data.remaining() != expected) throw new AssertionError();
        calls.add("upload " + target);
    }
    public static void glBindBuffer(int target,int b) {
        switch (target) {
            case 0x88EB -> state.put(0x88ED,b);
            case 0x8F3F -> state.put(0x8F43,b);
            case 0x8F37 -> state.put(target,b);
            default -> throw new AssertionError(target);
        }
    }
}
