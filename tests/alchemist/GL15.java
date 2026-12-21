package org.lwjgl.opengl;

import java.util.ArrayList;
import java.util.List;

public final class GL15 extends GL11 {
    static int next, read, write;
    public static final List<Integer> deleted = new ArrayList<>();
    public static int glGenBuffers() { return ++next; }
    public static void glBindBuffer(int target, int id) {
        if (target == 0x8F36) read = id;
        else if (target == 0x8F37) write = id;
        else throw new AssertionError(target);
        state.put(target, id);
    }
    public static void glDeleteBuffers(int id) { deleted.add(id); }
    public static void glBufferSubData(int target, long offset, java.nio.IntBuffer data) { calls.add("put " + write + " " + offset); }
    public static void glBufferSubData(int target, long offset, java.nio.FloatBuffer data) { calls.add("write " + write + " " + offset); }
}
