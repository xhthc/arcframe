package org.lwjgl.opengl;

import java.util.ArrayList;
import java.util.List;

public final class GL44 extends GL11 {
    public static long limit = Long.MAX_VALUE;
    public static final List<Long> storage = new ArrayList<>();
    public static void glBufferStorage(int target, long size, int flags) {
        if (target != 0x8F37 || GL15.write == 0 || flags != 0x100) throw new AssertionError();
        storage.add(size);
        if (size > limit) error = 0x505;
    }
}
