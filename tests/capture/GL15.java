package org.lwjgl.opengl;
public class GL15 extends GL11 {
    public static void glBindBuffer(int target,int b) {
        if (target != 0x88EB) throw new AssertionError();
        state.put(0x88ED,b);
    }
}
