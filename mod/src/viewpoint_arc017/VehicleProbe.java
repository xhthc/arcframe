package viewpoint_arc017;

import java.io.PrintWriter;
import java.nio.IntBuffer;
import org.lwjgl.opengl.*;
import static viewpoint_arc017.FrameFields.*;
import static java.lang.Integer.toUnsignedLong;

/** Scope is ModelPass.gbuffer -> VehiclePass.gbuffer -> first issue. No filter or upload replay. */
final class VehicleProbe {
    private static final int RUN_LIMIT = 8, COMMAND_LIMIT = 16, INSTANCES_PER_COMMAND = 256;
    boolean model, vehicle, issuing, modelSeen, vehicleSeen, issueSeen, materialSeen;
    int total = -1, candidates = -1, prepared = -1, selected = -1, vehicleResult = -1, runs = -1;
    private int first, count, slots, commands, instances, examined, maxRecord = -1, maxSlot = -1, invalid, firstBad = -1;
    private String preparation = NA, pre, post, binding, draw, glError;
    private final String[] ranges = new String[2];
    private final String[] cmd = new String[4];
    private final long[] ends = new long[4];
    private int sampled, checkedRuns, checkedCommands, meshChecked, runErrors, commandErrors, firstBadRun = -1;
    private String firstCommandError;
    private boolean runValid, cpuSeen, readinessUnknown, truncated, firstRunTruncated;
    private Range records, palettes;
    private IntBuffer instanceSource, commandSource;
    private Upload vertex, indirect;
    private boolean privateVbo;
    private long eboBytes = -1, paletteBytes = -1, vertexBytes = -1, firstRunEboEnd = -1;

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
        if (!(get(batch,"commands") instanceof IntBuffer c) || !(get(batch,"instances") instanceof IntBuffer v)) return;
        commandSource = c; instanceSource = v;
        // Before issue flips both buffers only [0,position) is populated.
        commands = c.position()/5; instances = v.position();
        cpuSeen = true;
        truncated = runs > RUN_LIMIT || commands > COMMAND_LIMIT;
        if (runs<=0 || !(get(batch,"runs") instanceof int[] layout) || 5L*runs>layout.length || c.position()%5!=0) {
            runErrors++; firstBadRun=0; return;
        }
        first = layout[0]; count = layout[1]; slots = layout[4];
        long nextCommand=0, nextInstance=0;
        for (int r=0; r<Math.min(runs,RUN_LIMIT); r++) {
            int i=r*5, start=layout[i], length=layout[i+1], drawIndex=layout[i+2], slotCount=layout[i+4];
            long end=(long)start+length;
            boolean bounds=start>=0 && length>0 && end<=commands;
            checkedRuns++;
            // VehiclePass only selects nonnegative materials: one texture slot per run.
            if (!bounds || start!=nextCommand || (r==runs-1 && end!=commands) || drawIndex<0 || drawIndex>=total
                    || layout[i+3]!=r || slotCount!=1) {
                if (runErrors++==0) firstBadRun=r;
            }
            if (r==0) runValid=runErrors==0;
            nextCommand=end;
            if (!bounds) continue;
            for (int k=start; k<end; k++) {
                if (checkedCommands==COMMAND_LIMIT) {
                    truncated=true;
                    if (r==0) firstRunTruncated=true;
                    break;
                }
                nextInstance = command(batch,layout,r,k,nextInstance);
            }
        }
    }

    private long command(Object batch, int[] layout, int run, int k, long nextInstance) {
        checkedCommands++;
        int p=k*5, i=run*5;
        IntBuffer c=commandSource;
        long indices=toUnsignedLong(c.get(p)), n=toUnsignedLong(c.get(p+1)), index=toUnsignedLong(c.get(p+2));
        int baseVertex=c.get(p+3);
        long base=toUnsignedLong(c.get(p+4)), limit=base+n;
        // Only the first VAO/EBO is observed at material.exit.
        long eboEnd=run==0 ? (index+indices)*4L : -1;
        firstRunEboEnd=Math.max(firstRunEboEnd,eboEnd);
        if (sampled<cmd.length) {
            ends[sampled]=eboEnd;
            cmd[sampled]="cmd" + sampled + "=[" + indices + "," + n + "," + index + "," + baseVertex + "," + base + "]"
                    + (n==0 || indices==0 ? " empty" : "") + " instanceBounds=" + (limit<=instances) + " run=" + run;
            sampled++;
        }
        String problem=null;
        if (indices==0) problem="count=0";
        else if (n==0) problem="instanceCount=0";
        else if (base!=nextInstance) problem="baseInstance";
        else if (limit>instances || (k==commands-1 && limit!=instances)) problem="instanceCount";
        if (limit<=instances) for (int j=(int)base; j<limit; j++) {
            // A large merged draw must not exhaust the budget for later commands.
            if (j-base==INSTANCES_PER_COMMAND) { truncated=true; break; }
            int packed=instanceSource.get(j), record=packed & 0x00ffffff, slot=packed >>> 24;
            maxRecord=Math.max(maxRecord,record); maxSlot=Math.max(maxSlot,slot); examined++;
            if (record>=total || slot>=layout[i+4]) {
                if (invalid++==0) firstBad=j;
                if (problem==null) problem="record/slot";
            } else if (j==base && problem==null) {
                problem=k==layout[i] && record!=layout[i+2] ? "representative draw" : meshError(batch,record,indices,index,baseVertex);
            }
        }
        if (problem!=null && commandErrors++==0) firstCommandError="firstBadCommand="+k+" run="+run+" reason="+problem;
        return limit;
    }

    // ModelBatches.inOrder merges instances only for the same Held, slot and LOD.
    private String meshError(Object batch, int record, long count, long firstIndex, int baseVertex) {
        if (!(get(batch,"held") instanceof Object[] held)) return null;
        if (record>=held.length || held[record]==null) return "held";
        Object mesh=held[record];
        if (!(get(mesh,"firstVertex") instanceof Integer vertex)) return null;
        if (baseVertex!=vertex) return "baseVertex";
        if (!(get(batch,"level") instanceof int[] level) || record>=level.length || !(get(batch,"bias") instanceof Integer bias)
                || !(get(mesh,"levels") instanceof Integer levels)) return null;
        long lod=level[record]<0 ? 0 : Math.min((long)level[record]+bias,levels);
        int elements, first;
        if (lod==0) {
            if (!(get(mesh,"elements") instanceof Integer n) || !(get(mesh,"firstIndex") instanceof Integer i)) return null;
            elements=n; first=i;
        } else {
            if (!(get(mesh,"levelElements") instanceof int[] n) || !(get(mesh,"levelFirst") instanceof int[] i)) return null;
            if (lod<0 || lod>n.length || lod>i.length) return "LOD";
            elements=n[(int)lod-1]; first=i[(int)lod-1];
        }
        meshChecked++;
        return count!=toUnsignedLong(elements) ? "count" : firstIndex!=toUnsignedLong(first) ? "firstIndex" : null;
    }

    private record Upload(int buffer, long offset) {
        String fits(int bound, long bytes, long capacity) {
            if (buffer==0 || buffer!=bound || offset<0 || offset%4!=0 || offset>Long.MAX_VALUE-bytes) return "false";
            return capacity<0 ? "unavailable (capacity)" : Boolean.toString(offset<=capacity-bytes);
        }
    }
    void uploaded(IntBuffer buffer, long offset) {
        if (!issuing || materialSeen || (buffer != instanceSource && buffer != commandSource)) return;
        var upload = new Upload(number("render.FrameStream","buffer"),offset);
        if (buffer == instanceSource && vertex == null) vertex = upload;
        if (buffer == commandSource && indirect == null) indirect = upload;
    }

    // A pre-draw failure hands both source buffers back to stock FrameStream.put.
    void modelBuffers(int instanceBuffer, int commandBuffer, long commandOffset) {
        privateVbo = instanceBuffer != 0;
        vertex = privateVbo ? new Upload(instanceBuffer, 0) : null;
        indirect = commandBuffer == 0 ? null : new Upload(commandBuffer, commandOffset);
        materialSeen = false;
        pre = binding = draw = glError = null;
        ranges[0] = ranges[1] = null;
        vertexBytes = eboBytes = -1;
    }

    void endIssue(boolean success, boolean gl) {
        issuing = false;
        instanceSource = commandSource = null;
        if (success && gl) post = "issue.exit (after all runs) glError=" + hex(GL11.glGetError());
    }

    private record Range(int buffer,long start,long size) {
        boolean covers(long bytes) { return buffer!=0 && start>=0 && size>=bytes && start<=Long.MAX_VALUE-size; }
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
        if (vertex!=null && vertex.buffer==actual.buffer) vertexBytes=capacity;
        boolean fits = actual.start>=0 && actual.size>0 && actual.start<=capacity-actual.size;
        return "expected=" + expected + check + " bufferMatch=" + (actual.buffer==expected.buffer)
                + " offsetMatch=" + (actual.start==expected.start) + " sizeMatch=" + (actual.size==expected.size)
                + " alignment=" + alignment + " aligned=" + (alignment>0 && actual.start%alignment==0)
                + " inBuffer=" + (capacity<0 ? "unavailable (no buffer or DSA)" : fits)
                + (index==9 && total>=0 ? " sizeMatchesDraws=" + (actual.size==total*272L) : "")
                + (index==9 && maxRecord>=0 ? " recordBounds=" + boundsStatus(expected.covers((maxRecord+1)*272L) && actual.covers((maxRecord+1)*272L), truncated) : "")
                + (index==8 && paletteBytes>=0 ? " expectedSizeMatchesBones=" + (expected.size==paletteBytes && expected.covers(paletteBytes)) : "");
    }

    private static String boundsStatus(boolean ok, boolean partial) {
        return !ok ? "false" : partial ? "partial" : "true";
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

    void material(FrameSnapshot f) {
        materialSeen = true;
        try {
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
        if (privateVbo && indirect == null) {
            draw += " direct expectedBuffer=0 bufferMatch=" + (mdi == 0) + " commandUploadFits=n/a";
        } else if (indirect != null && runValid && indirect.offset >= 0 && indirect.offset <= Long.MAX_VALUE-first*20L) {
            long offset = indirect.offset + first*20L;
            long bytes = mdi==0 ? -1 : GL32.glGetBufferParameteri64(GL40.GL_DRAW_INDIRECT_BUFFER,GL15.GL_BUFFER_SIZE);
            if (vertex!=null && vertex.buffer==mdi) vertexBytes=bytes;
            draw += " expectedBuffer=" + indirect.buffer + " bufferMatch=" + (mdi==indirect.buffer) + " expectedOffset=" + offset
                    + " bytes aligned4=" + (offset%4==0) + " expectedRangeFitsBoundBuffer=" + (bytes<0 ? NA : offset<=bytes-count*20L)
                    + " commandUploadFits=" + indirect.fits(mdi,commands*20L,bytes)
                    + " actualOffset=unavailable (call argument)";
        } else draw += " expected=unavailable (command upload)";
        if (vao != 0) {
            int buffer = GL30.glGetIntegeri(GL43.GL_VERTEX_BINDING_BUFFER,6);
            if (privateVbo && buffer == vertex.buffer && GL.getCapabilities().OpenGL45)
                vertexBytes = GL45.glGetNamedBufferParameteri64(buffer, GL15.GL_BUFFER_SIZE);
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
                    + " bufferMatch=" + (buffer==vertex.buffer) + " offsetMatch=" + (offset==vertex.offset)
                    + " instanceUploadFits=" + (offset!=vertex.offset ? "false" : vertex.fits(buffer,instances*4L,vertexBytes)));
        }
        } finally {
            try {
                int error = drainGlError();
                if (error != 0) {
                    glError = "suspect: inspection error " + hex(error);
                    f.missing("pre-MDI query error");
                }
            } catch (Throwable ignored) {
                f.missing("pre-MDI error query failed");
            }
        }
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
        if (vertex == null || (!privateVbo && indirect == null)) return "upload probe unavailable";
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
                    + " slots=" + slots + " runValid=" + runValid + " sampled=" + sampled + " omitted=" + Math.max(0,commands-sampled));
            if (!runValid && sampled==0) w.println("command samples unavailable (invalid run layout or command bounds)");
            w.println("CPU checkedRuns=" + checkedRuns + " checkedCommands=" + checkedCommands + " truncated=" + truncated
                    + " runErrors=" + runErrors + " commandErrors=" + commandErrors + " meshChecked=" + meshChecked
                    + (truncated ? " limits(runs/commands/instancesPerCommand)="+RUN_LIMIT+"/"+COMMAND_LIMIT+"/"+INSTANCES_PER_COMMAND : "")
                    + (firstBadRun<0 ? "" : " firstBadRun="+firstBadRun) + (firstCommandError==null ? "" : " "+firstCommandError));
            for (int i=0;i<sampled;i++) w.println(cmd[i] + " EBO.bounds=" + (eboBytes<0 || ends[i]<0 ? "unavailable" : ends[i]<=eboBytes));
            w.println("firstIndex in uint32 indices; command stride=20 bytes; examined=" + examined + " invalid=" + invalid
                    + " maxRecord=" + measured(maxRecord) + " maxSlot=" + measured(maxSlot) + " firstInvalid=" + (firstBad<0 ? "none" : firstBad)
                    + " firstRunEboBounds=" + (eboBytes<0 || firstRunEboEnd<0 ? "unavailable" : boundsStatus(firstRunEboEnd<=eboBytes, firstRunTruncated))
                    + " selectionMatchesInstances=" + (selected<0 || vehicleResult<0 ? "unavailable" : selected==instances && vehicleResult==instances));
        }
        if (pre == null) {
            w.println("unavailable (pre-MDI probe not observed)");
            if (glError != null) w.println(glError);
        } else {
            w.println("samplePoint=VehiclePass.material.exit " + (privateVbo ? "(pre-draw, private VBO) " : "(pre-MDI proxy) ") + pre);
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
