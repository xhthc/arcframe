package viewpoint_arc017;

import java.lang.instrument.Instrumentation;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import me.zed_0xff.zombie_buddy.*;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.jar.asm.*;
import net.bytebuddy.pool.TypePool;
import viewpoint.addons.allowlist.ListedAllowList;
import viewpoint.addons.graph.ClassSource;

/** Test JVM only. Give ZB its normal instrumentation for its own annotation conversion.
 * No agent builder installation, transformer registration, game startup or definition of target classes. */
public final class HookAbiSmoke {
    public static void premain(String args, Instrumentation api) throws Exception {
        var field = Loader.class.getDeclaredField("g_instrumentation");
        field.setAccessible(true);
        field.set(null,api);
    }

    private static void addon(Path jar) throws Exception {
        var loader = HookAbiSmoke.class.getClassLoader();
        try (var stream = loader.getResourceAsStream("viewpoint/addons/allowlist/42.23.0-jdk25-api1.0.0.properties")) {
            var list = ListedAllowList.read(new String(stream.readAllBytes(),StandardCharsets.UTF_8));
            var scan = new viewpoint.addons.scan.Scanner(list, ClassSource.of(loader)).scan(Files.readAllBytes(jar));
            if (!scan.accepted()) throw new AssertionError(scan.refusals());
            for (var item : scan.findings()) if (item.grade() == viewpoint.addons.scan.Grade.RED ||
                    !item.subject().matches("viewpoint_arc017\\.(ArcBridge\\.(statusLine|dumpNow|reportResult|setReportListener|gpuValue)|ArcConfig\\.setDisplay)\\(.*"))
                throw new AssertionError(item);
            System.out.println("PASS: Viewpoint scanner accepted addon; reviewed bridge references=" + scan.findings().size());
        }
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            for (var entry : Collections.list(zip.entries())) if (entry.getName().endsWith(".class")) {
                var reader = new ClassReader(zip.getInputStream(entry));
                for (int i=1;i<reader.getItemCount();i++) {
                    int at = reader.getItem(i);
                    if (at==0 || reader.readByte(at-1)!=7) continue;
                    String type = reader.readUTF8(at,new char[reader.getMaxStringLength()]);
                    if (!type.matches("arcfixaddon/ArcFixAddon|viewpoint/api/[A-Za-z]+|viewpoint_arc017/Arc(Bridge|Config)"
                            + "|java/lang/(Object|String|Runnable|Throwable|System|NoSuchMethodError|invoke/(LambdaMetafactory|MethodHandles(\\$Lookup)?))"
                            + "|java/io/PrintStream|java/util/function/Supplier")) throw new AssertionError(type);
                }
            }
        }
    }

    public static void main(String[] args) throws Exception {
        addon(Path.of(args[0]));
        var loader = HookAbiSmoke.class.getClassLoader();
        var pool = TypePool.Default.of(loader);
        var apply = Arrays.stream(PatchEngine.class.getDeclaredMethods()).filter(m -> m.getName().equals("lambda$applyPatches$1")).findFirst().orElseThrow();
        apply.setAccessible(true);
        var patches = new TreeMap<String,Map<String,List<Class<?>>>>();
        for (var c : PatchEngine.collectPatches("viewpoint_arc017",loader)) {
            if (c.getEnclosingClass()!=Patch_Capture.class && !Set.of(Patch_ShadowPassDraw.class, Patch_WorldRendererBegin.class,
                    Patch_WorldRendererFinish.class,Patch_FrameStreamPut.class,Patch_ArcSafeFrameGeneration.class,Patch_UpscalePassRun.class,
                    Patch_ViewpointStartup.class,Patch_ContextMenuNullSprite.class).contains(c)) continue;
            Patch p = c.getAnnotation(Patch.class);
            patches.computeIfAbsent(p.className(),key -> new TreeMap<>()).computeIfAbsent(p.methodName(),key -> new ArrayList<>()).add(c);
        }
        int checked = 0;
        for (var target : patches.entrySet()) {
            var type = pool.describe(target.getKey()).resolve();
            var builder = new ByteBuddy().redefine(type,ClassFileLocator.ForClassLoader.of(loader));
            var out = (DynamicType.Builder<?>)apply.invoke(null,target.getValue(),target.getKey(),Map.of(),builder,type,loader,null,null);
            var found = new HashSet<String>();
            var puts = new HashSet<String>();
            var observers = new HashMap<String,Integer>();
            try (var bytes = out.make(pool)) {
                new ClassReader(bytes.getBytes()).accept(new ClassVisitor(Opcodes.ASM9) {
                    public MethodVisitor visitMethod(int flags,String name,String desc,String signature,String[] exceptions) {
                        if (!target.getValue().containsKey(name)) return null;
                        return new MethodVisitor(Opcodes.ASM9) {
                            boolean guard;
                            final boolean startup = target.getKey().equals("viewpoint.Main") && name.equals("main")
                                    && desc.equals("([Ljava/lang/String;)V");
                            final boolean fetch = target.getKey().equals("zombie.iso.ISWorldObjectContextMenuLogic") && name.equals("fetch")
                                    && desc.equals("(Lse/krka/kahlua/vm/KahluaTable;Lzombie/iso/IsoObject;DZ)V");
                            int startupCalls;
                            Label handler;
                            int savedSprite = -1, lastLoad = -1;
                            boolean inExit, empty, patched, nullName, restored, rethrown;
                            public void visitTryCatchBlock(Label start,Label end,Label catchLabel,String exception) {
                                if (fetch && "java/lang/Throwable".equals(exception)) handler = catchLabel;
                            }
                            public void visitLabel(Label label) { if (label == handler) inExit = true; }
                            public void visitVarInsn(int op,int slot) {
                                // The reference saved after setName("") must be the receiver of setName(null) on exit.
                                if (patched && savedSprite < 0 && op == Opcodes.ASTORE) savedSprite = slot;
                                if (inExit && op == Opcodes.ALOAD) lastLoad = slot;
                            }
                            public void visitLdcInsn(Object value) { empty = "".equals(value); }
                            public void visitInsn(int op) {
                                nullName = op == Opcodes.ACONST_NULL;
                                if (restored && op == Opcodes.ATHROW) rethrown = true;
                            }
                            public void visitFieldInsn(int op,String owner,String field,String d) {
                                if (op==Opcodes.GETSTATIC && owner.equals("viewpoint_arc017/Capture") && field.equals("captureArmed") && d.equals("Z")) guard = true;
                            }
                            public void visitMethodInsn(int op,String owner,String method,String d,boolean itf) {
                                if (startup && op == Opcodes.INVOKESTATIC && owner.equals("viewpoint_arc017/Main")
                                        && method.equals("onViewpointStartup") && d.equals("()V")) startupCalls++;
                                if (fetch && owner.equals("java/lang/ThreadLocal")) throw new AssertionError("ThreadLocal in fetch");
                                if (fetch && owner.equals("zombie/iso/sprite/IsoSprite") && method.equals("setName") && d.equals("(Ljava/lang/String;)V")) {
                                    if (!inExit && empty) patched = true;
                                    if (inExit && nullName && savedSprite >= 0 && lastLoad == savedSprite) restored = true;
                                }
                                empty = nullName = false;
                                if (!owner.startsWith("viewpoint_arc017/")) return;
                                if (name.equals("put") && method.equals("afterPut") && !puts.add(desc)) throw new AssertionError("duplicate barrier");
                                if (method.equals("frameEnded")) observers.merge(method,1,Integer::sum);
                                if (owner.endsWith("/Capture") || owner.endsWith("/CascadeProbe")) {
                                    if (!guard && owner.endsWith("/Capture")) throw new AssertionError("unguarded " + name);
                                    guard=false;
                                    if (name.equals("begin") || name.equals("finish")) observers.merge(method,1,Integer::sum);
                                    if (name.equals("bindFloorArray") && !desc.equals("(II)V") || name.equals("put") && !desc.equals("(Ljava/nio/IntBuffer;I)J")) throw new AssertionError(desc);
                                    if (found.add(name)) System.out.println("Woven: " + type.getName() + "." + name + desc);
                                }
                                try {
                                    var c = Class.forName(owner.replace('/','.'),false,loader);
                                    if (!Modifier.isPublic(c.getModifiers()) || Arrays.stream(c.getMethods()).noneMatch(m -> m.getName().equals(method) && Type.getMethodDescriptor(m).equals(d))) throw new AssertionError(method);
                                } catch (ClassNotFoundException ex) { throw new AssertionError(ex); }
                            }
                            public void visitEnd() {
                                if (startup && startupCalls != 1) throw new AssertionError("startup calls: " + startupCalls);
                                if (fetch && !(patched && restored && rethrown)) throw new AssertionError("missing sprite patch, restoration or rethrow");
                                if ((startup || fetch) && found.add(name)) System.out.println("Woven: " + type.getName() + "." + name + desc);
                            }
                        };
                    }
                },0);
            }
            if (!found.equals(target.getValue().keySet())) throw new AssertionError(target.getKey() + " woven=" + found);
            if (target.getKey().endsWith(".WorldRenderer") && !observers.equals(Map.of("begin",1,"began",1,"finishing",1,"finished",1,"finishFailed",1,"frameEnded",1)))
                throw new AssertionError(observers);
            if (target.getKey().endsWith(".FrameStream") && puts.size()!=3) throw new AssertionError(puts);
            checked += found.size();
        }
        if (checked!=19) throw new AssertionError("Woven methods: " + checked);
        System.out.println("PASS: ZombieBuddy advice on " + checked + " pinned methods, in-memory only");
    }
}
