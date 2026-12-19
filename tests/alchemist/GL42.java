package org.lwjgl.opengl;

public final class GL42 extends GL11 {
    public static void glDrawElementsInstancedBaseVertexBaseInstance(int mode, int count, int type, long index,
                                                                    int instances, int base, int first) {
        if (state.get(0x8F43) != 0 || state.get(0x8F4F) != 101) throw new AssertionError();
        calls.add("direct " + first);
    }
    public static void glMemoryBarrier(int mask) { calls.add("barrier " + Integer.toHexString(mask)); }
}
