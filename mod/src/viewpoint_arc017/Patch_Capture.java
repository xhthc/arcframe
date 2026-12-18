package viewpoint_arc017;

import java.nio.IntBuffer;
import me.zed_0xff.zombie_buddy.Patch;

/** ZombieBuddy discovers annotated classes in the mod package, including static nested classes. */
public final class Patch_Capture {
    @Patch(className="viewpoint.render.ShadowPass", methodName="makeCascades", strictMatch=true)
    public static final class Cascades {
        @Patch.OnEnter
        public static void enter(@Patch.This Object pass, @Patch.Argument(0) int size, @Patch.Local("arcResize") boolean resize) {
            resize = CascadeProbe.replacing(pass);
            CascadeProbe.invalidate();
        }
        @Patch.OnExit
        public static void exit(@Patch.This Object pass, @Patch.Local("arcResize") boolean resize) { CascadeProbe.created(pass,resize); }
    }

    @Patch(className="viewpoint.render.SurfacePass", methodName="gbuffer")
    public static final class Surface {
        @Patch.OnEnter public static void enter(@Patch.This Object pass) {
            if (Capture.captureArmed) Capture.event(2,pass,0);
        }
        @Patch.OnExit public static void exit() { if (Capture.captureArmed) Capture.event(-2,null,0); }
    }

    @Patch(className="viewpoint.render.SurfacePass", methodName="light")
    public static final class Light {
        @Patch.OnEnter public static void enter() { if (Capture.captureArmed) Capture.event(3,null,0); }
        @Patch.OnExit public static void exit() { if (Capture.captureArmed) Capture.event(-3,null,0); }
    }

    @Patch(className="viewpoint.render.FarPass", methodName="draw")
    public static final class Far {
        @Patch.OnEnter public static void enter() { if (Capture.captureArmed) Capture.event(4,null,0); }
        @Patch.OnExit public static void exit() { if (Capture.captureArmed) Capture.event(-4,null,0); }
    }

    @Patch(className="viewpoint.render.Meshes", methodName="bindFloorArray", strictMatch=true)
    public static final class Floor {
        @Patch.OnExit public static void exit(@Patch.Argument(0) int id, @Patch.Argument(1) int surfaces) {
            if (Capture.captureArmed) Capture.event(10,null,id);
        }
    }

    @Patch(className="viewpoint.render.Meshes", methodName="bindWallArray", strictMatch=true)
    public static final class Wall {
        @Patch.OnExit public static void exit(@Patch.Argument(0) int id) { if (Capture.captureArmed) Capture.event(11,null,id); }
    }

    @Patch(className="viewpoint.render.ModelPass", methodName="gbuffer")
    public static final class Models {
        @Patch.OnEnter public static void enter(@Patch.This Object pass) { if (Capture.captureArmed) Capture.event(12,pass,0); }
        @Patch.OnExit(onThrowable=Throwable.class) public static void exit() { if (Capture.captureArmed) Capture.event(-12,null,0); }
    }

    @Patch(className="viewpoint.render.VehiclePass", methodName="gbuffer")
    public static final class Vehicles {
        @Patch.OnEnter public static void enter() { if (Capture.captureArmed) Capture.event(13,null,0); }
        @Patch.OnExit(onThrowable=Throwable.class) public static void exit(@Patch.Return int selected, @Patch.Thrown Throwable thrown) {
            if (Capture.captureArmed) Capture.event(-13,null,thrown == null ? selected : -1);
        }
    }

    @Patch(className="viewpoint.render.ModelBatches", methodName="inOrder")
    public static final class Selected {
        @Patch.OnExit public static void exit(@Patch.Return int selected) { if (Capture.captureArmed) Capture.event(14,null,selected); }
    }

    @Patch(className="viewpoint.render.ModelBatches", methodName="issue")
    public static final class Issue {
        @Patch.OnEnter public static void enter(@Patch.This Object batch) { if (Capture.captureArmed) Capture.event(15,batch,0); }
        @Patch.OnExit(onThrowable=Throwable.class) public static void exit(@Patch.Thrown Throwable thrown) {
            if (Capture.captureArmed) Capture.event(-15,thrown,0);
        }
    }

    @Patch(className="viewpoint.render.VehiclePass", methodName="material")
    public static final class Material {
        @Patch.OnExit public static void exit() { if (Capture.captureArmed) Capture.event(16,null,0); }
    }

    @Patch(className="viewpoint.render.FrameStream", methodName="put", strictMatch=true)
    public static final class Upload {
        @Patch.OnExit public static void exit(@Patch.Argument(0) IntBuffer src, @Patch.Argument(1) int align, @Patch.Return long offset) {
            if (Capture.captureArmed) Capture.upload(src,offset);
        }
    }
}
