package org.lwjgl.opengl;

public final class GL43 extends GL11 {
    public static void glBindVertexBuffer(int binding, int buffer, long offset, int stride) {
        if (binding != 6 || offset != 0 || stride != 4 || state.get(0x85B5) != 42) throw new AssertionError();
        state.put(0x8F4F, buffer);
    }

    public static void glMultiDrawElementsIndirect(int mode, int type, long offset, int count, int stride) {
        if (state.get(0x8F43) != 102 || state.get(0x8F4F) != 101 || count != 1 || stride != 20) throw new AssertionError();
        calls.add("dedicated_bo " + offset / stride);
    }
}
