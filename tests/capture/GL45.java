package org.lwjgl.opengl;
public class GL45 extends GL11 {
    public static int glCheckNamedFramebufferStatus(int f,int t) {
        calls.add("status:"+f);
        if (failure==6 && f==42) throw new IllegalStateException("TestUser");
        return f == incomplete ? 0x8CD6 : 0x8CD5;
    }
    public static long glGetNamedBufferParameteri64(int b,int p) { return 5000000000L; }
    public static int glGetNamedFramebufferAttachmentParameteri(int f,int a,int p) {
        return switch(p) {
            case 0x8CD0 -> 0x1702;
            case 0x8CD1 -> f==40 ? (a==0x8CE0 ? 21 : 22) : f==badTexture ? 86 : 87;
            case 0x8CD4 -> f==badLayer ? 4 : f-41;
            case 0x8CD2 -> 0;
            default -> throw new AssertionError();
        };
    }
    public static int glGetTextureLevelParameteri(int t,int l,int p) {
        return switch(p) {
            case 0x1000 -> 800;
            case 0x1001 -> 600;
            case 0x1003 -> t==21 ? 0x8058 : 0x88F0;
            case 0x9106 -> samples;
            default -> throw new AssertionError();
        };
    }
}
