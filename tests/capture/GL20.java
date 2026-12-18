package org.lwjgl.opengl;
public class GL20 extends GL11 {
    public static int glGetVertexAttribi(int i,int p) { return p == 0x82D4 ? 6 : p == 0x8625 ? 5124 : 1; }
}
