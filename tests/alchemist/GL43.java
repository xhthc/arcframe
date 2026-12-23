package org.lwjgl.opengl;

public final class GL43 extends GL11 {
    public static void glBindVertexBuffer(int binding, int buffer, long offset, int stride) {
        if (binding != 6 || offset != 0 || stride != 4 || state.get(0x85B5) != 42) throw new AssertionError();
        state.put(0x8F4F, buffer);
    }
}
