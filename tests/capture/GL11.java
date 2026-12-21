package org.lwjgl.opengl;

import java.nio.ByteBuffer;
import java.util.*;

/** Recording driver; a read with the wrong binding or pack parameters fails the entire test. */
public class GL11 {
    public static final Map<Integer,Integer> state = new HashMap<>(), selection = new HashMap<>();
    public static final List<String> calls = new ArrayList<>();
    public static String vendor = "Intel", renderer = "Intel Arc B580";
    public static boolean failFinish;
    public static int reads, changed, failAt, samples, incomplete, badLayer, badTexture, failure, error;
    public static Runnable whileReading;
    public static void reset() {
        state.clear(); calls.clear(); selection.clear();
        state.put(0x8CAA, 19); state.put(0x8CA6,40); state.put(0x88ED, 97);
        selection.put(19,0x8CE1); selection.put(40,0x8CE3);
        state.put(0xD05,8); state.put(0xD02,512); state.put(0xD03,7); state.put(0xD04,5); state.put(0xD00,1);
        reads = samples = failAt = incomplete = badLayer = badTexture = failure = error = 0;
        changed = 9;
        whileReading = null;
    }
    public static String glGetString(int p) {
        return switch (p) {
            case 0x1F00 -> vendor;
            case 0x1F01 -> renderer;
            case 0x1F02 -> "4.6";
            default -> throw new AssertionError(p);
        };
    }
    public static int glGetInteger(int p) {
        calls.add("get:" + p);
        if (failure==4 && p==0xD03) throw new IllegalStateException("pack query");
        return switch (p) {
            case 0xC02 -> selection.get(state.get(0x8CAA));
            case 0x80A9 -> samples;
            case 0x90DF -> 256;
            case 0x8F43 -> state.getOrDefault(p,1303);
            case 0x85B5,0x8895,0x8B8D -> state.getOrDefault(p,10);
            case 0x8B4D -> 192;
            case 0x90DD -> 32;
            case 0xB74 -> 0x201;
            case 0xB45 -> 0x405;
            case 0xB46 -> 0x901;
            default -> state.getOrDefault(p,1);
        };
    }
    public static boolean glGetBoolean(int p) { return true; }
    public static void glFinish() {
        calls.add("finish");
        if (failFinish) throw new IllegalStateException("finish");
    }
    public static float glGetFloat(int p) { return 1f; }
    public static void glGetFloatv(int p,float[] out) {}
    public static void glGetIntegerv(int p,int[] a) { a[2]=800; a[3]=600; }
    public static boolean glIsEnabled(int p) { return p == 0xB71; }
    public static int glGetError() { calls.add("error"); int code = error; error = 0; return code; }
    public static void glPixelStorei(int p,int value) { state.put(p,value); }
    public static void glReadBuffer(int b) {
        calls.add("select:" + b);
        selection.put(state.get(0x8CAA),b);
        if (failure == 1 && b == 0x8CE3) throw new IllegalStateException();
    }
    public static void glReadPixels(int x,int y,int w,int h,int format,int type,ByteBuffer out) {
        if (!out.isDirect() || x<0 || x>=800 || y<0 || y>=600 || w!=1 || h!=1 || state.get(0x8CAA)!=40
                || selection.get(40)!=0x8CE0 || state.get(0x88ED)!=0 || state.get(0xD05)!=1 || state.get(0xD02)!=0
                || state.get(0xD03)!=0 || state.get(0xD04)!=0 || state.get(0xD00)!=0) throw new AssertionError();
        if (++reads == failAt) throw new IllegalStateException("TestUser\nsecret");
        if (whileReading!=null) whileReading.run();
        if (failure==2) { error=0x502; return; }
        if (format == 0x1902 && type == 0x1406) out.putFloat(0, reads <= 2*changed ? .7f : 1f);
        else if (format == 0x1908 && type == 0x1401) out.putInt(0, reads <= 2*changed ? -1 : 0);
        else throw new AssertionError();
    }
}
