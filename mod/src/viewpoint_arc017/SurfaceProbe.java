package viewpoint_arc017;

import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import org.lwjgl.opengl.*;
import static viewpoint_arc017.FrameFields.*;
import static org.lwjgl.opengl.GL11.glGetInteger;

final class SurfaceProbe {
    private static final int READ = GL30.GL_READ_FRAMEBUFFER, COLOR = GL30.GL_COLOR_ATTACHMENT0;
    private static final int[] PACK = {GL11.GL_PACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_ROWS,
            GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_SWAP_BYTES};
    private final FrameSnapshot frame;
    boolean inside;
    private int fbo, width, height, depth, albedo;
    private Boundary before, after;
    private static final String NO_BIND = "unavailable (no nonzero bind observed)";
    private String arrays = NA, wallBinding = NO_BIND, floorBinding = NO_BIND, reason;
    private int floor, wall, floorZero, wallZero, attempted, valid, written, rgb, alpha, both, belowOne;
    private float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
    private boolean restored, mutated, targetKnown;

    SurfaceProbe(FrameSnapshot frame) { this.frame = frame; }

    record Boundary(int error, int draw, int read, int[] viewport, int[] scissor, boolean clipped,
                    float clear, boolean depthWrite, int mask, String state) {
        static Boundary sample() {
            int error = GL11.glGetError();
            int[] view = new int[4], box = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, view);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, box);
            ByteBuffer rgba = ByteBuffer.allocateDirect(4);
            GL30.glGetBooleani_v(GL11.GL_COLOR_WRITEMASK, 0, rgba);
            int mask = 0;
            for (int i = 0; i < 4; i++) if (rgba.get(i) != 0) mask |= 1 << i;
            return new Boundary(error, glGetInteger(0x8CA6), glGetInteger(0x8CAA), view, box,
                    GL11.glIsEnabled(GL11.GL_SCISSOR_TEST), GL11.glGetFloat(GL11.GL_DEPTH_CLEAR_VALUE),
                    GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), mask,
                    " depthTest=" + GL11.glIsEnabled(GL11.GL_DEPTH_TEST) + " depthFunc=" + hex(glGetInteger(GL11.GL_DEPTH_FUNC))
                    + " cull=" + GL11.glIsEnabled(GL11.GL_CULL_FACE) + " cullFace=" + hex(glGetInteger(GL11.GL_CULL_FACE_MODE))
                    + " frontFace=" + hex(glGetInteger(GL11.GL_FRONT_FACE)) + " currentProgram=" + glGetInteger(0x8B8D)
                    + " stencil=" + GL11.glIsEnabled(GL11.GL_STENCIL_TEST) + " rasterizerDiscard=" + GL11.glIsEnabled(GL30.GL_RASTERIZER_DISCARD));
        }

        public String toString() {
            return "glError=" + hex(error) + " DRAW=" + draw + " READ=" + read + " viewport=" + Arrays.toString(viewport)
                    + " scissor=" + clipped + Arrays.toString(scissor) + " depthMask=" + depthWrite + " depthClear=" + clear
                    + " rgbaMask0=" + hex(mask) + state;
        }
    }

    private static String slices(Object floors, String tier) {
        if (floors == null) return tier + "=absent (no FloorBakes instance)";
        Object slices = get(floors, tier);
        if (slices == null) return tier + "=absent";
        if (!(get(slices, "arrays") instanceof List<?> list)) return tier + "=" + NA;
        int textures = 0, surfaces = 0, free = 0;
        for (Object entry : list) {
            // FloorSlices.free leaves a slot for take to reuse.
            if (entry == null) { free++; continue; }
            if (!(entry instanceof int[] a) || a.length < 3) return tier + "=unavailable (layout)";
            if (a[0] != 0) textures++;
            if (a[2] != 0) surfaces++;
        }
        return tier + ".arrays=" + list.size() + " active=" + (list.size()-free) + " free=" + free
                + " textureIDs.nonzero=" + textures + " surfaceIDs.nonzero=" + surfaces;
    }

    void enter(Object pass) {
        inside = true;
        if (!frame.glStopped) before = Boundary.sample();
        Object target = get(pass, "targets");
        fbo = number(target,"gbufferFbo");
        width = number(target,"width"); height = number(target,"height");
        depth = number(target,"depth"); albedo = number(target,"albedo");
        targetKnown = true;
        Object walls = get("render.Meshes", "wallArrays"), floors = get("render.Meshes", "floors");
        arrays = (walls instanceof int[] ids ? "wallArrays.length=" + ids.length + " wallArrays.nonzero="
                + Arrays.stream(ids).filter(i -> i != 0).count() : "wallArrays=" + (walls == null ? "absent" : NA))
                + " Meshes.floors=" + (floors == NA ? NA : floors != null) + " FloorBakes.baked(session)="
                + (floors==null || floors==NA ? "N/A (no instance)" : value("render.FloorBakes", "baked"))
                + "\n" + slices(floors, "detail") + "\n" + slices(floors, "low");
        if (arrays.contains("unavailable")) frame.missing("surface arrays");
    }

    // Ceiling buckets also call bindFloorArray. Their texture is groups[group].texture(0).
    static boolean ceiling(Object floors, int id) {
        if (get(get(floors,"ceilings"),"groups") instanceof Object[] groups) {
            for (Object group : groups) if (group != null && get(group,"arrays") instanceof List<?> list
                    && !list.isEmpty() && list.getFirst() instanceof int[] a && a.length >= 3 && a[0] == id) return true;
        }
        return false;
    }

    private static String inFloorSlices(Object floors, int actual) {
        if (floors == null || floors == NA) return NA;
        for (String tier : new String[]{"detail", "low"}) {
            Object slices = get(floors,tier);
            if (slices == null) continue;
            if (!(get(slices,"arrays") instanceof List<?> list)) return NA;
            for (Object entry : list) {
                if (entry == null) continue;
                if (!(entry instanceof int[] a) || a.length < 3) return NA;
                if (actual != 0 && a[0] == actual) return "true";
            }
        }
        return "false";
    }

    void bind(boolean isWall, int id) { bind(isWall,id,"render.Meshes"); }

    void bind(boolean isWall, int id, Object meshes) {
        if (id == 0) { if (isWall) wallZero++; else floorZero++; return; }
        Object live = isWall ? null : get(meshes,"floors");
        if (!isWall && ceiling(live,id)) return;
        if (isWall) wall++; else floor++;
        if (frame.glStopped || (isWall ? wallBinding : floorBinding) != NO_BIND) return;
        if (isWall) live = get(meshes,"wallArrays");
        String request = "requested ID=" + id + " unit=41 actual=";
        String binding = request + "unavailable (indexed texture query)";
        try {
            if (!GL.getCapabilities().OpenGL45 || glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) <= 41) return;
            int actual = GL30.glGetIntegeri(GL30.GL_TEXTURE_BINDING_2D_ARRAY, 41);
            int error = GL11.glGetError();
            if (error != 0) {
                binding = request + "unavailable (bind/query error " + hex(error) + ")";
                frame.missing("array binding query");
                return;
            }
            binding = request + actual + " match=" + (id == actual) + (isWall
                    ? " inWallArrays=" + (live instanceof int[] ids ? actual != 0 && Arrays.stream(ids).anyMatch(i -> i == actual) : NA)
                    : " inFloorSlices=" + inFloorSlices(live,actual));
        } finally {
            if (isWall) wallBinding = binding; else floorBinding = binding;
        }
    }

    void exit() {
        inside = false;
        if (frame.glStopped) { skip("GL probes stopped"); return; }
        after = Boundary.sample();
        if (!targetKnown || before == null || fbo == 0 || depth == 0 || albedo == 0 || width <= 0 || height <= 0 || !GL30.glIsFramebuffer(fbo)) {
            skip("missing target or boundary"); return;
        }
        if (after.draw != fbo) { skip("unexpected DRAW FBO"); return; }
        if (glGetInteger(GL13.GL_SAMPLES) != 0) { skip("MSAA"); return; }
        if (!GL.getCapabilities().OpenGL45) { skip("texture format inspection requires GL 4.5"); return; }
        boolean formatsOk = compatible(albedo, GL11.GL_RGBA8) && compatible(depth, GL30.GL_DEPTH24_STENCIL8);
        int formatErr = drainGlError();
        if (formatErr != 0) { skip("texture format query error " + hex(formatErr)); return; }
        if (!formatsOk) { skip("incompatible format or dimensions"); return; }
        int pbo;
        int[] old = new int[PACK.length];
        try {
            pbo = glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
            for (int i=0; i<old.length; i++) old[i] = glGetInteger(PACK[i]);
            if (drainGlError() != 0) { skip("state query error"); return; }
        } catch (RuntimeException | LinkageError failure) { skip("pack state unavailable"); return; }
        if (!Capture.canRead(frame)) return;
        int selection = -1;
        boolean packChanged = false;
        try {
            mutated = true;
            GL30.glBindFramebuffer(READ, fbo);
            if (glGetInteger(0x8CAA) != fbo || GL30.glCheckFramebufferStatus(READ) != 0x8CD5
                    || !attached(COLOR, albedo) || !attached(GL30.GL_DEPTH_ATTACHMENT, depth)) {
                skip("incomplete or unexpected attachments"); return;
            }
            int current = glGetInteger(GL11.GL_READ_BUFFER);
            if (GL11.glGetError() != 0) { skip("target query error"); return; }
            selection = current;
            GL11.glReadBuffer(COLOR);
            packChanged = true;
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            for (int i=0; i<PACK.length; i++) GL11.glPixelStorei(PACK[i],i == 0 ? 1 : 0);
            boolean safe = glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING)==0 && glGetInteger(GL11.GL_READ_BUFFER)==COLOR;
            for (int i=0; i<PACK.length; i++) safe &= glGetInteger(PACK[i]) == (i==0 ? 1 : 0);
            if (GL11.glGetError() != 0 || !safe) { skip("pack setup error"); return; }
            long start = System.nanoTime();
            try { grid(); } finally { frame.readNs += System.nanoTime() - start; }
        } catch (RuntimeException | LinkageError failure) {
            skip("readback exception");
        } finally {
            boolean ok = true;
            if (selection >= 0) try {
                // READ_BUFFER belongs to the target FBO, even after a failed readback.
                if (glGetInteger(0x8CAA) != fbo) GL30.glBindFramebuffer(READ, fbo);
                if (glGetInteger(0x8CAA) != fbo) ok = false;
                else {
                    GL11.glReadBuffer(selection);
                    ok = glGetInteger(GL11.GL_READ_BUFFER) == selection;
                }
            } catch (Throwable failed) { ok = false; }
            try { GL30.glBindFramebuffer(READ, after.read); } catch (Throwable failed) { ok = false; }
            if (packChanged) {
                for (int i=0; i<old.length; i++) try { GL11.glPixelStorei(PACK[i],old[i]); } catch (Throwable failed) { ok = false; }
                try { GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER,pbo); } catch (Throwable failed) { ok = false; }
            }
            try {
                for (int i=0; i<old.length; i++) ok &= glGetInteger(PACK[i]) == old[i];
                boolean readOk = glGetInteger(0x8CAA) == after.read;
                boolean drawOk = glGetInteger(0x8CA6) == after.draw;
                boolean pboOk = glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) == pbo;
                ok &= readOk && drawOk && pboOk;
            } catch (Throwable failed) { ok = false; }
            try {
                if (drainGlError() != 0) ok = false;
            } catch (Throwable failed) { ok = false; }
            restored = ok;
            if (!ok) { frame.glStopped = true; skip("WARNING restoration unverified; GL probes stopped"); }
        }
    }

    private static int drainGlError() {
        int first = 0;
        for (int n = 0; n < 16; n++) {
            int err = GL11.glGetError();
            if (err == 0) break;
            if (first == 0) first = err;
        }
        return first;
    }

    private boolean compatible(int id, int format) {
        return GL45.glGetTextureLevelParameteri(id,0,GL11.GL_TEXTURE_WIDTH) == width
                && GL45.glGetTextureLevelParameteri(id,0,GL11.GL_TEXTURE_HEIGHT) == height
                && GL45.glGetTextureLevelParameteri(id,0,GL11.GL_TEXTURE_INTERNAL_FORMAT) == format;
    }

    private static boolean attached(int point, int id) {
        return GL30.glGetFramebufferAttachmentParameteri(READ, point, 0x8CD0) == GL11.GL_TEXTURE
                && GL30.glGetFramebufferAttachmentParameteri(READ, point, 0x8CD1) == id
                && GL30.glGetFramebufferAttachmentParameteri(READ, point, 0x8CD2) == 0;
    }

    private void skip(String why) { reason = why; frame.missing("surface: " + why); }

    private void grid() {
        int[] v = after.viewport;
        int left = Math.max(0,v[0]), bottom = Math.max(0,v[1]);
        long w = Math.min(width, (long)v[0]+v[2])-left, h = Math.min(height,(long)v[1]+v[3])-bottom;
        if (w<=0 || h<=0) { skip("empty viewport"); return; }
        ByteBuffer pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder());
        int lastY = -1;
        for (int j=20; j<=50; j+=15) {
            int y = bottom + (int)(h*j/100), lastX = -1;
            if (y == lastY) continue;
            lastY = y;
            for (int i=30; i<=70; i+=20) {
                int x = left + (int)(w*i/100);
                if (x == lastX) continue;
                lastX = x;
                if (!Capture.canRead(frame)) return;
                attempted++;
                pixel.putFloat(0,Float.NaN);
                GL11.glReadPixels(x,y,1,1,GL11.GL_DEPTH_COMPONENT,GL11.GL_FLOAT,pixel);
                if (!Capture.canRead(frame)) return;
                float d = pixel.getFloat(0);
                GL11.glReadPixels(x,y,1,1,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,pixel);
                if (GL11.glGetError() != 0) { skip("pixel query error"); return; }
                if (!Float.isFinite(d) || d < 0 || d > 1) continue;
                valid++;
                min = Math.min(min,d); max = Math.max(max,d);
                boolean color = (pixel.get(0) | pixel.get(1) | pixel.get(2)) != 0;
                if (d < 1) belowOne++;
                if (d != before.clear) written++;
                if (color) rgb++;
                if (pixel.get(3) != 0) alpha++;
                if (d != before.clear && color) both++;
            }
        }
        if (valid < attempted) skip("invalid depth samples");
    }

    void print(PrintWriter w) {
        w.println("expectedGbufferFbo=" + (targetKnown ? fbo + " size=" + width + "x" + height + " albedo=" + albedo + " depth=" + depth : NA));
        w.println("before (previous commands) " + (before == null ? NA : before));
        w.println("after (may include grass/blood) " + (after == null ? NA : after));
        w.println(arrays);
        w.println("requested IDs: " + binds("wall",wall,wallZero) + " " + binds("floor",floor,floorZero));
        w.println("uFloorPages wall " + wallBinding);
        w.println("uFloorPages floor " + floorBinding);
        if (reason != null) w.println("readback unavailable (" + reason + ")");
        else if (attempted==0) w.println("readback unavailable (incomplete probe)");
        w.println("grid=3x3 valid=" + valid + "/" + attempted + (valid == 0 ? " minDepth=N/A maxDepth=N/A" :
                " depthLt1=" + belowOne + " depthChanged=" + written + " rgbChanged=" + rgb + " alphaChanged=" + alpha
                + " both=" + both + " minDepth=" + min + " maxDepth=" + max));
        w.println("stateRestored=" + (mutated ? restored : "N/A (no mutation)") + "; reference RGB/A=0 per pass clear, depth=entry clear");
        if (before != null && (before.clipped || !before.depthWrite || before.mask != 15)) w.println("Clear may be restricted by masks/scissor; prior data possible.");
        w.println("Boundary state only. Sparse samples cannot identify objects, texture contents or later lighting.");
    }

    private static String binds(String kind, int count, int zero) {
        return kind + "Bind." + (count+zero>0 ? "nonzero="+count+" zero="+zero : "unavailable (no call observed)");
    }
}
