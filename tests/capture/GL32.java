package org.lwjgl.opengl;
public class GL32 extends GL11 {
    public static long glFenceSync(int condition,int flags) {
        if (condition!=0x9117 || flags!=0) throw new AssertionError();
        calls.add("fence");
        return 12;
    }
    public static int glClientWaitSync(long sync,int flags,long timeout) {
        if (sync!=12 || flags!=1 || timeout!=50_000_000L) throw new AssertionError();
        calls.add("wait");
        return 0x911B;
    }
    public static void glDeleteSync(long sync) { calls.add("delete"); }
    public static long glGetInteger64i(int p,int i) {
        calls.add("l:" + p + ":" + i);
        if (i==8) return failure!=5 ? 0 : p==0x90D4 ? 512 : 144;
        return switch(p) {
            case 0x90D4 -> 4294967296L;
            case 0x90D5 -> failure==3 ? 24479 : 24480;
            case 0x82D7 -> failure==3 || state.containsKey(0x8F4F) ? 0 : 4295016448L;
            default -> throw new AssertionError();
        };
    }
    public static long glGetBufferParameteri64(int t,int p) { return t==0x8F3F ? 5000000000L : 1000000; }
}
