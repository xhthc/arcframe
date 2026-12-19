package org.lwjgl.opengl;
public class GL30 extends GL11 {
    public static void glBindVertexArray(int vao) { state.put(0x85B5, vao); }
    public static void glGetBooleani_v(int p,int i,java.nio.ByteBuffer out) { out.putInt(0,0x01010101); }
    public static boolean glIsFramebuffer(int f) { return f > 0; }
    public static void glBindFramebuffer(int t,int f) {
        calls.add("bind:" + t + ":" + f);
        state.put(t == 0x8CA8 ? 0x8CAA : 0x8CA6,f);
    }
    public static int glCheckFramebufferStatus(int t) { return GL45.glCheckNamedFramebufferStatus(state.get(t==0x8CA8 ? 0x8CAA : 0x8CA6),t); }
    public static int glGetFramebufferAttachmentParameteri(int t,int a,int p) {
        return GL45.glGetNamedFramebufferAttachmentParameteri(state.get(t==0x8CA8 ? 0x8CAA : 0x8CA6),a,p);
    }
    public static int glGetIntegeri(int p,int i) {
        calls.add("i:" + p + ":" + i);
        return switch(p) {
            case 0x90D3 -> i==9 ? failure==3 ? 11 : 1302 : failure==5 ? 1301 : 0;
            case 0x8F4F -> state.getOrDefault(p, failure==3 ? 12 : 1302);
            case 0x82D8 -> 4;
            case 0x82D6 -> 1;
            case 0x8C1D -> 111;
            default -> throw new AssertionError();
        };
    }
}
