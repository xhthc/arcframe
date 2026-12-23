package viewpoint_arc017;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import viewpoint.platform.ShaderPack;
import viewpoint.platform.ShaderPacks;

/** Use the woven pack resolver; run once per boot setting. */
public final class LookShaderFixSmoke {
    static final String PATH = "lib/look.glsl";
    static final List<String> FRAGMENTS = List.of("model_gbuffer.frag", "model_outline.frag", "model_shadow.frag");
    static final String SHA = "08b4fadd981e86c4eb7c4dcd6f6c917212924f1f30d4754de785c457ab515757";
    static final String ANCHOR = "    lookApply(c, layer, texel, lookFull(layer, uv, own, texel));";

    static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    static void stock(String text) throws Exception {
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        check(SHA.equals(hash) && text.indexOf(ANCHOR) >= 0 && text.indexOf(ANCHOR) == text.lastIndexOf(ANCHOR), hash);
    }

    public static void main(String[] args) throws Exception {
        boolean on = args.length != 0;
        Path home = Path.of(System.getProperty("user.home"));
        check(home.getParent().getFileName().toString().startsWith("work-"), "disposable home");
        Path cache = Files.createDirectories(home.resolve("Zomboid"));
        if (on) Files.writeString(cache.resolve("viewpoint-live.properties"), "addon.intel_arc_fix.skipInvisibleLayers=true\n");
        var type = HookAbiSmoke.weave("viewpoint.platform.Shaders", Patch_ShaderRead.class, Patch_ShadersReadPack.class);
        var read = type.getDeclaredMethod("read", String.class, ShaderPack.class, boolean[].class);
        read.setAccessible(true);
        var load = type.getDeclaredMethod("load", String.class);
        load.setAccessible(true);
        String raw;
        try (var in = type.getResourceAsStream("/viewpoint/shaders/" + PATH)) { raw = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        stock(raw);
        for (String id : List.of("default", "library", "normal", "somber", "vivid")) {
            ShaderPacks.useBuiltIn(id);
            var active = ShaderPacks.active();
            check(active.pack.id.equals(id), "pack: " + id);
            check(ArcBridge.clothingSource().contains("observed=NOT SEEN"), "previous pack generation");
            String text = (String) read.invoke(null, PATH, active.pack, new boolean[1]);
            check(text.equals(raw) != on, "unexpected look source: " + id + " enabled=" + on);
            check(ArcBridge.clothingSource().contains("observed=" + (on ? "early skip" : "stock") + " generation=" + active.generation), id);
            if (on) {
                int early = text.indexOf("if (times == 0) continue;");
                check(early > 0 && early < text.indexOf("lookFull(layer,") && !text.contains(ANCHOR), "late skip");
                check(text.indexOf("texelFetch(uLookBits,") == text.lastIndexOf("texelFetch(uLookBits,") && text.contains("0).xy;"), "bits");
                if (id.equals("default")) Files.writeString(home.resolve("rewritten.glsl"), text);
                else check(Files.readString(home.resolve("rewritten.glsl")).equals(text), "pack drift: " + id);
            } else {
                stock(text);
            }
            if (id.equals("default")) for (String file : FRAGMENTS) {
                String expanded = (String) FrameFields.get(load.invoke(null, file), "text");
                check(!expanded.contains("#include") && expanded.contains("int lookTimes(") == on && expanded.contains("vec4 lookFull("), file);
                Files.writeString(home.resolve(file), expanded);
            }
        }
        for (String drift : List.of(raw + "\n", raw.replace(ANCHOR, ""), raw + ANCHOR)) {
            check(ShaderFix.patchLook(drift, ShaderPacks.active().pack) == drift, "unpinned look.glsl");
            check(ArcBridge.clothingSource().contains("lib/look.glsl SHA mismatch") == on, ArcBridge.clothingSource());
            boolean badAnchor = drift.indexOf(ANCHOR) < 0 || drift.indexOf(ANCHOR) != drift.lastIndexOf(ANCHOR);
            check(ArcBridge.clothingSource().contains("anchor missing/ambiguous") == (on && badAnchor), ArcBridge.clothingSource());
        }
        var previous = ShaderPacks.active();
        var ctor = ShaderPacks.Active.class.getDeclaredConstructor(ShaderPack.class, viewpoint.platform.Pipeline.class, String.class, int.class);
        ctor.setAccessible(true);
        var selected = ShaderPacks.class.getDeclaredField("active");
        selected.setAccessible(true);
        ShaderFix.patchLook(raw, previous.pack);
        var before = ShaderFix.verification(false);
        var relink = ctor.newInstance(previous.pack, previous.pipeline, "", previous.generation + 1);
        selected.set(null, relink);
        try {
            var current = ShaderFix.verification(false);
            check(before != current && current == ShaderFix.verification(false), "reload did not invalidate UI");
            check(ArcBridge.clothingSource().contains("LAST OBSERVED (gen " + previous.generation + "; current gen " + relink.generation), "reused body");
            var out = new java.io.StringWriter();
            ShaderFix.verification(true).print(new java.io.PrintWriter(out));
            check(out.toString().contains("lib/look.glsl: LAST OBSERVED"), "TXT dropped the last generation");
            ShaderFix.patchLook(raw, relink.pack);
            check(ShaderFix.verification(false) != current && !ArcBridge.clothingSource().contains("LAST OBSERVED"), "fresh publication");
        } finally { selected.set(null, previous); }
        System.out.println("PASS: real ShaderPacks.Active relink, UI and TXT observations, re-expansion");
        ShaderPacks.useBuiltIn("default");
        ShaderFix.patchLook("invalid", previous.pack);
        ShaderFix.patchLook("invalid", null);
        check(ArcBridge.clothingSource().contains("observed=NOT SEEN"), ArcBridge.clothingSource());
        String patched = ShaderFix.patchLook(raw, ShaderPacks.active().pack);
        Thread stale = Thread.ofPlatform().start(() -> ShaderFix.publish(previous, "look", "skipped", "late result"));
        stale.join();
        check(ArcBridge.clothingSource().contains("observed=" + (on ? "early skip" : "stock")), "late worker replaced current source");
        check(!ArcBridge.clothingSource().contains("SKIPPED"), "success did not clear warning");
        check(ShaderFix.patchLook(patched, ShaderPacks.active().pack) == patched && !ArcBridge.clothingSource().contains("SKIPPED"), "already present");
        ArcBridge.requestLayerSkip(!on);
        check(ArcBridge.clothingSource().contains("restart required") && (ShaderFix.patchLook(raw, ShaderPacks.active().pack) != raw) == on,
                "live change bypassed restart");
        ArcConfig.enabled = false;
        check(ShaderFix.patchLook(raw, ShaderPacks.active().pack) == raw, "master disabled");
        ArcConfig.enabled = true;
        for (int i = 1; i < args.length; i++) {
            Path folder = Path.of(args[i]);
            var discover = ShaderPacks.class.getDeclaredMethod("discover", java.io.File.class);
            var find = ShaderPacks.class.getDeclaredMethod("find", String.class);
            discover.setAccessible(true);
            find.setAccessible(true);
            discover.invoke(null, folder.getParent().toFile());
            String id = folder.getFileName().toString();
            ShaderPack pack = (ShaderPack) find.invoke(null, id);
            if (pack == null) {
                // A rejected pack can only be checked for stock resource inheritance, never activation.
                var properties = new java.util.Properties();
                try (var reader = Files.newBufferedReader(folder.resolve("pack.properties"))) { properties.load(reader); }
                check(properties.getProperty("base", "").isBlank() && Files.notExists(folder.resolve("shaders").resolve(PATH)),
                        "unresolved external override: " + id);
                System.out.println("Resource only: " + id + " rejected by Viewpoint, no base or look.glsl override");
            } else check(id.equals(pack.id), "external pack " + id);
            ArcConfig.enabled = false;
            stock((String) read.invoke(null, PATH, pack, new boolean[1]));
            ArcConfig.enabled = true;
            check(read.invoke(null, PATH, pack, new boolean[1]).equals(Files.readString(home.resolve("rewritten.glsl"))), id);
            System.out.println("PASS: " + (pack == null ? "stock fallback for " : "resolved ") + id + " anchor and SHA-256=" + SHA + ", identical rewrite");
        }
        System.out.println("PASS: woven look.glsl 5 built-ins, skipInvisibleLayers=" + on + " SHA-256=" + SHA);
    }
}
