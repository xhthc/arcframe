package viewpoint_arc017;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import org.lwjgl.opengl.*;
import static viewpoint_arc017.FrameFields.*;

/** Creation/resize only. Match both object identity and the live names before reusing a result. */
public final class CascadeProbe {
    private static volatile CascadeProbe cache;
    private static long generation;
    private final WeakReference<Object> owner;
    private final int[] ids;
    private final int texture, size;
    private final long context, at = System.nanoTime(), serial = ++generation;
    private final String result;
    private boolean incomplete, mismatch, restoreFailed, unavailable;
    private int live, preErr;

    public static void invalidate() { cache = null; }

    public static void created(Object pass, boolean resize) {
        cache = null;
        try {
            if (Capture.inactive() != null) return;
            long context = Capture.currentContext();
            if (context == 0) return;
            FrameSnapshot f = Capture.captureArmed ? Capture.active() : null;
            if (f != null && f.glStopped) return;
            var sample = new CascadeProbe(pass, context, resize ? "resize" : "creation");
            if (!sample.unavailable && !sample.restoreFailed && sample.preErr == 0) cache = sample;
            if (sample.restoreFailed && f != null) f.glStopped = true;
        } catch (Throwable ignored) { /* renderer exceptions never cross this observer */ }
    }

    public static boolean replacing(Object pass) {
        try { return Capture.inactive()==null && number(pass,"cascades") != 0; }
        catch (Throwable ignored) { return false; }
    }

    static String snapshot(FrameSnapshot frame) {
        try {
            Object pass = get("render.WorldRenderer", "shadows");
            long context = Capture.currentContext();
            CascadeProbe c = cache;
            if (context==0 || Capture.active()!=frame) throw new IllegalStateException();
            if (c == null || c.owner.get() != pass || c.context != context || c.size != number(pass,"size")
                    || c.texture != number(pass,"cascades") || !Arrays.equals(c.ids,(int[])get(pass,"fbos"))
                    || !frame.glStopped && !c.stillLive()) {
                cache = null;
                if (frame.glStopped) throw new IllegalStateException();
                c = new CascadeProbe(pass, context, "capture");
                if (!c.unavailable && !c.restoreFailed && c.preErr == 0) cache = c;
            }
            if (c.unavailable) frame.missing("cascade query unavailable");
            if (c.restoreFailed) { frame.glStopped = true; frame.missing("cascade DRAW restoration"); }
            return "ageMs=" + (System.nanoTime()-c.at)/1_000_000 + " " + c.result;
        } catch (Throwable failure) {
            frame.missing("cascade inspection");
            return "unavailable (creation not observed or current object unavailable)";
        }
    }

    private boolean stillLive() {
        for (int i=0;i<3;i++) if ((live & (1<<i))!=0 && !GL30.glIsFramebuffer(ids[i])) return false;
        return true;
    }

    private CascadeProbe(Object pass, long context, String source) {
        this.context = context;
        owner = new WeakReference<>(pass);
        ids = ((int[])get(pass,"fbos")).clone();
        texture = number(pass,"cascades");
        size = number(pass,"size");
        boolean dsa = GL.getCapabilities().OpenGL45;
        StringBuilder text = new StringBuilder("source=" + source + " generation=" + serial + " size=" + size
                + " expectedDepthTexture=" + texture);
        int previous = 0;
        boolean mutated = false;
        try {
            preErr = drainGlError();
            if (preErr != 0) text.append(" preExistingGlError=").append(hex(preErr));
            if (!dsa) {
                previous = GL11.glGetInteger(0x8CA6);
                int prevErr = drainGlError();
                if (prevErr != 0 || previous < 0 || (previous > 0 && !GL30.glIsFramebuffer(previous))) {
                    drainGlError();
                    unavailable = true;
                    text.append(" unavailable (saved DRAW FBO invalid")
                            .append(prevErr != 0 ? " error " + hex(prevErr) : " binding=" + previous).append(")");
                }
            }
            if (!unavailable) for (int i=0; i<3; i++) {
                int id = i < ids.length ? ids[i] : 0;
                text.append("\n").append(i).append(" fbo=").append(id).append(" size=").append(size);
                if (id == 0 || !GL30.glIsFramebuffer(id)) { text.append(" missing"); incomplete = true; continue; }
                live |= 1<<i;
                if (!dsa) {
                    mutated = true;
                    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, id);
                    int bindErr = drainGlError();
                    if (bindErr != 0 || GL11.glGetInteger(0x8CA6) != id) {
                        drainGlError();
                        unavailable = true;
                        text.append(" unavailable (DRAW bind").append(bindErr != 0 ? " error " + hex(bindErr) : "").append(")");
                        continue;
                    }
                }
                int status = dsa ? GL45.glCheckNamedFramebufferStatus(id, GL30.GL_DRAW_FRAMEBUFFER)
                        : GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
                int err = drainGlError();
                if (status == 0 || err != 0) {
                    unavailable = true;
                    text.append(" unavailable (status query").append(err != 0 ? " error " + hex(err) : "").append(")");
                    continue;
                }
                incomplete |= status != 0x8CD5;
                int type = attachment(id, dsa, 0x8CD0);
                err = drainGlError();
                if (err != 0) {
                    unavailable = true;
                    text.append(" unavailable (attachment query error ").append(hex(err)).append(")");
                    continue;
                }
                int name = type == 0 ? 0 : attachment(id, dsa, 0x8CD1);
                if (type != 0 && (err = drainGlError()) != 0) {
                    unavailable = true;
                    text.append(" unavailable (attachment query error ").append(hex(err)).append(")");
                    continue;
                }
                text.append(" status=").append(label(status)).append(" (").append(hex(status)).append(") type=").append(hex(type))
                        .append(" depth=").append(name).append(" expectedLayer=").append(i);
                if (type != GL11.GL_TEXTURE) { mismatch = true; text.append(" missing depth texture"); continue; }
                int layer = attachment(id, dsa, 0x8CD4), mip = attachment(id, dsa, 0x8CD2);
                err = drainGlError();
                if (err != 0) {
                    unavailable = true;
                    text.append(" unavailable (attachment query error ").append(hex(err)).append(")");
                    continue;
                }
                boolean match = name != 0 && name == texture && layer == i && mip == 0;
                mismatch |= !match;
                text.append(" layer=").append(layer).append(" mip=").append(mip).append(" attachmentMatch=").append(match);
            }
        } catch (Throwable failed) {
            unavailable = true;
            text.append(" unavailable (cascade query failed)");
        } finally {
            if (!dsa && mutated) try {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, previous);
                restoreFailed = GL11.glGetInteger(0x8CA6) != previous;
            } catch (Throwable error) { restoreFailed = true; }
            try {
                if (drainGlError() != 0) unavailable = true;
            } catch (Throwable error) { unavailable = true; }
        }
        text.append("\ncreated=").append(unavailable ? "unavailable" : Integer.bitCount(live));
        if (incomplete) {
            text.append("\nWARNING missing or incomplete cascade FBO");
            long g = serial;
            ArcDiagnostics.IO.execute(() -> System.out.println("[ArcFrame] missing or incomplete cascade FBO generation=" + g));
        }
        if (mismatch) text.append("\nWARNING depth attachment mismatch");
        if (restoreFailed) text.append("\nWARNING DRAW restoration failed");
        result = text.toString();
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

    private static int attachment(int id, boolean dsa, int key) {
        return dsa ? GL45.glGetNamedFramebufferAttachmentParameteri(id,GL30.GL_DEPTH_ATTACHMENT,key)
                : GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER,GL30.GL_DEPTH_ATTACHMENT,key);
    }

    private static String label(int status) {
        return switch (status) {
            case 0x8CD5 -> "COMPLETE"; case 0x8CD6 -> "INCOMPLETE_ATTACHMENT"; case 0x8CD7 -> "MISSING_ATTACHMENT";
            case 0x8CDB -> "INCOMPLETE_DRAW_BUFFER"; case 0x8CDC -> "INCOMPLETE_READ_BUFFER"; case 0x8CDD -> "UNSUPPORTED";
            case 0x8D56 -> "INCOMPLETE_MULTISAMPLE"; case 0x8DA8 -> "INCOMPLETE_LAYER_TARGETS"; default -> "UNKNOWN";
        };
    }
}
