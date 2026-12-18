package viewpoint_arc017;

import java.io.PrintWriter;
import java.nio.IntBuffer;
import org.lwjgl.opengl.*;
import static viewpoint_arc017.FrameFields.*;
import static java.lang.Integer.toUnsignedLong;

/** Scope is ModelPass.gbuffer -> VehiclePass.gbuffer -> first issue. No filter or upload replay. */
final class VehicleProbe {
    boolean model, vehicle, issuing, modelSeen, vehicleSeen, issueSeen, materialSeen;
    int total = -1, candidates = -1, prepared = -1, selected = -1, vehicleResult = -1, runs = -1;
    private int first, count, slots, commands, instances, examined, maxRecord = -1, maxSlot = -1, invalid, firstBad = -1;
    private String preparation = NA, pre, post, binding, draw, glError;
    private final String[] ranges = new String[2];
    private final String[] cmd = new String[4];
    private final long[] ends = new long[4];
    private int sampled;
    private boolean runValid, cpuSeen, readinessUnknown;
    private Range records, palettes;
    private IntBuffer instanceSource, commandSource;
    private Upload vertex, indirect;
    private long eboBytes = -1, paletteBytes = -1;

    void models(Object pass) {
        model = modelSeen = true;
        Object draws = get(pass,"draws"), batches = get(pass,"batches");
        total = number(draws,"count");
        if (total == 0) { candidates = prepared = 0; return; }
        int[] materials = (int[])get(draws,"material");
        int n = 0;
        for (int i=0; i<total; i++) if (materials[i]>=0) n++;
        candidates = n;
        if (get(batches,"draws") != draws) throw new IllegalStateException();
        int[] order = (int[])get(batches,"order"), flags = (int[])get(draws,"flags");
        int ordered = number(batches,"count"), included = 0, rejected = 0;
        for (int i=0; i<ordered; i++) {
            int index = order[i];
            if (index < 0 || index >= total) throw new IllegalStateException();
            if (materials[index] >= 0) { included++; if ((flags[index]&1)==0) rejected++; }
        }
        prepared = included;
        Object uploads = get(pass,"uploads");
        records = range(get(uploads,"records"));
        palettes = range(get(uploads,"palettes"));
        Object[] held = (Object[])get(batches,"held"), textures = (Object[])get(batches,"textures"), meshes = (Object[])get(draws,"meshes");
        int heldN=0, meshN=0, texN=0, ready=0, unknown=0;
        for (int i=0; i<total; i++) if (materials[i]>=0) {
            if (held[i]!=null) heldN++;
            if (meshes[i]!=null) meshN++;
            if (textures[i]!=null) {
                texN++;
                Object state = call(textures[i],"isReady");
                if (Boolean.TRUE.equals(state)) ready++;
                if (!(state instanceof Boolean)) unknown++;
            }
        }
        Object bones = get(draws,"bones"), baked = get(get(draws,"baked"),"bones");
        if (bones instanceof Integer nBones && baked instanceof Integer nBaked && nBones>=0 && nBaked>=0)
            paletteBytes = ((long)nBones+nBaked)*48L;
        preparation = "held=" + heldN + " mesh=" + meshN + " texture=" + texN + " ready=" + ready + " unknownReadiness=" + unknown
                + " preparedFlagsBit0Off=" + rejected + " frustum/FarOcclusion=unknown (filter not replayed)"
                + " bones=" + (bones instanceof Integer ? bones : NA) + " bakedBones=" + (baked instanceof Integer ? baked : NA);
        readinessUnknown = unknown>0;
    }

    void issue(Object batch) {
        issuing = issueSeen = true;
        runs = number(batch,"runCount");
        int[] layout = (int[])get(batch,"runs");
        commandSource = (IntBuffer)get(batch,"commands");
        instanceSource = (IntBuffer)get(batch,"instances");
        cpu(commandSource, instanceSource, layout, runs);
    }

    // At issue entry flip has not happened yet: [0,position) is the populated prefix.
    void cpu(IntBuffer c, IntBuffer v, int[] layout, int runCount) {
        commands = c.position()/5; instances = v.position();
        cpuSeen = true;
        if (runCount<=0 || 5L*runCount>layout.length || c.position()%5!=0) return;
        first = layout[0]; count = layout[1]; slots = layout[4];
        runValid = first>=0 && count>0 && slots>0 && (long)first+count<=commands;
        if (!runValid) return;
        sampled = Math.min(4,count);
        for (int k=0; k<sampled; k++) {
            int p = (first+k)*5;
            long indices = toUnsignedLong(c.get(p)), n = toUnsignedLong(c.get(p+1)), index = toUnsignedLong(c.get(p+2));
            int baseVertex = c.get(p+3);
            long base = toUnsignedLong(c.get(p+4));
            ends[k] = (index+indices)*4L;
            boolean bounds = base+n <= instances;
            cmd[k] = "cmd" + k + "=[" + indices + "," + n + "," + index + "," + baseVertex + "," + base + "]"
                    + (n==0 || indices==0 ? " empty" : "") + " instanceBounds=" + bounds;
            if (!bounds) continue;
            for (int j=(int)base; j<base+n; j++) {
                int packed = v.get(j), record = packed & 0x00ffffff, slot = packed >>> 24;
                maxRecord = Math.max(maxRecord,record); maxSlot = Math.max(maxSlot,slot); examined++;
                if (record >= total || slot >= slots) { invalid++; if (firstBad<0) firstBad = j; }
            }
        }
    }

    private record Upload(int buffer, long offset) {}
    void uploaded(IntBuffer buffer, long offset) {
        if (!issuing || materialSeen || (buffer != instanceSource && buffer != commandSource)) return;
        var upload = new Upload(number("render.FrameStream","buffer"),offset);
        if (buffer == instanceSource && vertex == null) vertex = upload;
        if (buffer == commandSource && indirect == null) indirect = upload;
    }

    void endIssue(boolean success, boolean gl) {
        issuing = false;
        instanceSource = commandSource = null;
        if (success && gl) post = "issue.exit (after all runs) glError=" + hex(GL11.glGetError());
    }

    private record Range(int buffer,long start,long size) {
        public String toString() { return buffer + "@" + start + "+" + size; }
    }
    private static Range range(Object object) {
        if (object == null) return new Range(0,0,0);
        if (get(object,"buffer") instanceof Integer b && get(object,"at") instanceof Long at && get(object,"bytes") instanceof Long bytes)
            return new Range(b,at,bytes);
        return null;
    }

    private String ssbo(int index, Range expected, int alignment) {
        var actual = new Range(GL30.glGetIntegeri(0x90D3,index),GL32.glGetInteger64i(0x90D4,index),GL32.glGetInteger64i(0x90D5,index));
        String check = " actual=" + actual;
        if (expected == null) return "expected=unavailable (range field)" + check;
        if (index == 8) {
            String sizes = paletteBytes < 0 ? " bone bytes unavailable (field)" : " (bones+bakedBones)*48=" + paletteBytes
                    + " sizeMatchesBones=" + (actual.size==paletteBytes);
            if (expected.size<=0) return "expected=0 (" + (paletteBytes>0 ? "empty range despite bones" : "no skinned bones")
                    + ")" + check + " detached=" + (actual.buffer==0) + sizes;
            check += sizes;
        }
        long capacity = actual.buffer!=0 && GL.getCapabilities().OpenGL45 ? GL45.glGetNamedBufferParameteri64(actual.buffer, GL15.GL_BUFFER_SIZE) : -1;
        boolean fits = actual.start>=0 && actual.size>0 && actual.start<=capacity-actual.size;
        return "expected=" + expected + check + " bufferMatch=" + (actual.buffer==expected.buffer)
                + " offsetMatch=" + (actual.start==expected.start) + " sizeMatch=" + (actual.size==expected.size)
                + " alignment=" + alignment + " aligned=" + (alignment>0 && actual.start%alignment==0)
                + " inBuffer=" + (capacity<0 ? "unavailable (no buffer or DSA)" : fits)
                + (index==9 && total>=0 ? " sizeMatchesDraws=" + (actual.size==total*272L) : "");
    }

    void material(FrameSnapshot f) {
        materialSeen = true;
        pre = SurfaceProbe.Boundary.sample().toString();
        int alignment = GL11.glGetInteger(GL43.GL_SHADER_STORAGE_BUFFER_OFFSET_ALIGNMENT);
        int maxBindings = GL11.glGetInteger(GL43.GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS);
        for (int i=0; i<2; i++) try {
            if (9-i < maxBindings) ranges[i] = ssbo(9-i,i==0 ? records : palettes,alignment);
        }
        catch (RuntimeException | LinkageError error) { f.missing("SSBO probe"); }
        int vao = GL11.glGetInteger(0x85B5), ebo = GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        int mdi = GL11.glGetInteger(0x8F43);
        if (ebo != 0) eboBytes = GL32.glGetBufferParameteri64(GL15.GL_ELEMENT_ARRAY_BUFFER,GL15.GL_BUFFER_SIZE);
        draw = "VAO=" + vao + " EBO=" + ebo + " EBO.bytes=" + (eboBytes<0 ? "unavailable" : eboBytes) + " indirectBuffer=" + mdi;
        if (indirect != null && runValid && indirect.offset >= 0 && indirect.offset <= Long.MAX_VALUE-first*20L) {
            long offset = indirect.offset + first*20L;
            long bytes = mdi==0 ? -1 : GL32.glGetBufferParameteri64(GL40.GL_DRAW_INDIRECT_BUFFER,GL15.GL_BUFFER_SIZE);
            draw += " expectedBuffer=" + indirect.buffer + " bufferMatch=" + (mdi==indirect.buffer) + " expectedOffset=" + offset
                    + " bytes aligned4=" + (offset%4==0) + " expectedRangeFitsBoundBuffer=" + (bytes<0 ? NA : offset<=bytes-count*20L)
                    + " actualOffset=unavailable (call argument)";
        } else draw += " expected=unavailable (command upload)";
        if (vao != 0) {
            int buffer = GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_BUFFER,6);
            long offset = GL32.glGetInteger64i(GL43.GL_VERTEX_BINDING_OFFSET,6);
            int stride = GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_STRIDE,6), divisor = GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_DIVISOR,6);
            int link = GL20.glGetVertexAttribi(6,GL43.GL_VERTEX_ATTRIB_BINDING);
            int integer = GL20.glGetVertexAttribi(6,GL30.GL_VERTEX_ATTRIB_ARRAY_INTEGER);
            int enabled = GL20.glGetVertexAttribi(6,GL20.GL_VERTEX_ATTRIB_ARRAY_ENABLED);
            int type = GL20.glGetVertexAttribi(6,GL20.GL_VERTEX_ATTRIB_ARRAY_TYPE);
            binding = "binding6 buffer=" + buffer + " offset=" + offset + " stride=" + stride + " divisor=" + divisor
                    + " aDraw[6].binding=" + link + " integer=" + integer + " enabled=" + enabled + " type=" + hex(type)
                    + " layoutMatch=" + (link==6 && integer==1 && enabled==1 && type==GL11.GL_INT && stride==4 && divisor==1)
                    + (vertex == null ? " expected=unavailable (instance upload)" : " expected=" + vertex.buffer + "@" + vertex.offset
                    + " bufferMatch=" + (buffer==vertex.buffer) + " offsetMatch=" + (offset==vertex.offset));
        }
        int error = GL11.glGetError();
        if (error != 0) { glError = "suspect: inspection error " + hex(error); f.missing("pre-MDI query error"); }
    }

    String missing() {
        if (!modelSeen || total < 0) return "model hook or list unavailable";
        if (total == 0) return null;
        if (!vehicleSeen || vehicleResult < 0 || selected < 0) return "vehicle or selection hook unavailable";
        if (prepared < 0 || preparation == NA || readinessUnknown) return "preparation fields unavailable";
        if (selected == 0) return null;
        if (!issueSeen || !cpuSeen || post == null) return "issue probe unavailable";
        if (pre == null || draw == null || binding == null) return "pre-MDI probe not observed";
        if (records == null || palettes == null || ranges[0] == null || ranges[1] == null) return "SSBO range unavailable";
        if (paletteBytes < 0) return "bone counts unavailable";
        if (vertex == null || indirect == null) return "upload probe unavailable";
        return null;
    }

    private static String measured(int n) { return n<0 ? "unavailable" : Integer.toString(n); }
    void print(PrintWriter w) {
        w.println("ModelPass.gbuffer=" + (modelSeen ? "observed" : "hook unavailable") + " draws.count=" + measured(total));
        if (total == 0) { w.println("vehicle pass skipped (empty model list); vehicles: 0 draws in captured frame; candidates=0"); return; }
        w.println("VehiclePass.gbuffer=" + (vehicleSeen ? "observed" : "hook unavailable") + " candidates=" + measured(candidates)
                + " prepared=" + measured(prepared) + " selected=" + measured(selected) + " returned=" + measured(vehicleResult));
        w.println(preparation);
        if (candidates == 0) w.println("vehicles: 0 draws in captured frame; candidates=0");
        if (selected == 0 && !issueSeen) { w.println("issue skipped (selection empty)"); return; }
        if (!issueSeen) w.println("issue probe unavailable");
        if (cpuSeen) {
            w.println("runs=" + runs + " commands=" + commands + " instances=" + instances + " firstRun.first=" + first + " count=" + count
                    + " slots=" + slots + " runValid=" + runValid + " sampled=" + sampled + " omitted=" + Math.max(0,count-sampled));
            if (!runValid) w.println("unavailable (invalid run layout or command bounds)");
            for (int i=0;i<sampled;i++) w.println(cmd[i] + " EBO.bounds=" + (eboBytes<0 ? "unavailable" : ends[i]<=eboBytes));
            w.println("firstIndex in uint32 indices; command stride=20 bytes; examined=" + examined + " invalid=" + invalid
                    + " maxRecord=" + measured(maxRecord) + " maxSlot=" + measured(maxSlot) + " firstInvalid=" + (firstBad<0 ? "none" : firstBad));
        }
        if (pre == null) w.println("unavailable (pre-MDI probe not observed)");
        else {
            w.println("samplePoint=VehiclePass.material.exit (pre-MDI proxy) " + pre);
            if (glError != null) w.println(glError);
            w.println("ssbo9 ModelDraws " + (ranges[0]==null ? NA : ranges[0]) + " draws.count*272=" + (total<0 ? NA : total*272L));
            w.println("ssbo8 ModelPalettes " + (ranges[1]==null ? NA : ranges[1]));
            w.println(binding==null ? "binding6 unavailable" : binding);
            w.println(draw==null ? "draw bindings unavailable" : draw);
        }
        w.println(post==null ? "issue.exit unavailable" : post);
        w.println("CPU inputs and GL bindings only; GPU reads, vertex execution and fragment results unverified.");
    }
}
