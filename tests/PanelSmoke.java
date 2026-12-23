package viewpoint_arc017;

import arcfixaddon.ArcFixAddon;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import viewpoint.api.AddonContext;
import viewpoint.api.AddonSettings;
import viewpoint.api.SettingsPage;

/** API doubles and a real HostPage. No game, Lua VM, render context or native counters. */
public final class PanelSmoke {
    private static final String A = "Alchemist (A-Series)", B = "Battlemage (B-Series)";
    private static final java.util.Map<String, List<String>> KEYS = java.util.Map.of(
            "General", List.of("enabled", "showStatusToast", "intelOnly", "corpseNpeFix", "arcSafe", "disableFrameBetween",
                    "frameStreamSync", "frameStreamPutBarrier", "ringSizeMiB", "shadowBarriers", "carLampBarriers", "skyCloudBarriers",
                    "worldBarriers", "postBarriers", "computeBarriers", "skipInvisibleLayers"),
            A, List.of("alchemistPingPong", "alchemistIndirectMode", "alchemistGlassWaterGuard", "alchemistVehicleShader"),
            B, List.of("suppressWarning"),
            "Shaders", List.of("epipolarFix", "tessellationFix", "modelSkinFix"),
            "Diagnostics", List.of("debugLog", "debugScope", "debugIntervalSec", "fullGpuTelemetry"));

    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        Path exports = Files.createDirectory(Path.of(System.getProperty("user.home"), "Zomboid"));
        List<Supplier<?>> patchStatusRows = new ArrayList<>();
        List<Supplier<?>> otherPatchesRows = new ArrayList<>();
        List<Supplier<?>> buildShaRows = new ArrayList<>();
        List<Supplier<?>> gpuRows = new ArrayList<>();
        var status = new HashMap<String, Supplier<?>>();
        String[] tab = {""};
        var extra = new HashMap<String, Supplier<?>>();
        List<Runnable> buttons = new ArrayList<>();
        List<Supplier<?>> reports = new ArrayList<>();
        SettingsPage page = stub(SettingsPage.class, (self, method, params) -> {
            if (method.getName().equals("tab")) tab[0] = (String) params[0];
            if (method.getName().equals("button")) {
                if (!params[0].equals("Capture & export report")) throw new AssertionError(params[0]);
                buttons.add((Runnable) params[1]);
            }
            if (method.getName().equals("value")) {
                String label = (String) params[0];
                Supplier<?> supplier = (Supplier<?>) params[1];
                switch (label) {
                    case "Report" -> reports.add(supplier);
                    case "Patch status" -> patchStatusRows.add(supplier);
                    case "Other patches" -> otherPatchesRows.add(supplier);
                    case "Build SHA" -> buildShaRows.add(supplier);
                    case "Buffer ownership", "Vehicle source", "Clothing source" -> status.put(label, supplier);
                    default -> {
                        if (tab[0].equals("Diagnostics")) gpuRows.add(supplier);
                        else extra.put(tab[0] + "/" + label, supplier);
                    }
                }
            }
            return self;
        });
        var options = new HashMap<String, Boolean>();
        var schema = viewpoint.addons.settings.SettingsSchema.parse(Files.readString(Path.of(args[0])));
        String[] mode = {"stock"};
        options.put("showStatusToast", true);
        var listeners = new HashMap<String, Runnable>();
        AddonSettings settings = stub(AddonSettings.class, (self, method, params) -> switch (method.getName()) {
            case "page" -> page;
            case "choice" -> mode[0];
            case "toggle" -> options.getOrDefault(params[0], false);
            case "onChange" -> {
                String key = (String) params[0];
                if (schema.find(key).apply().name().equals("LIVE")) listeners.put(key, (Runnable) params[1]);
                yield null;
            }
            default -> throw new AssertionError(method);
        });
        var addon = new ArcFixAddon();
        var context = stub(AddonContext.class, (self, method, params) -> settings);
        var executor = ArcDiagnostics.class.getDeclaredField("IO");
        executor.setAccessible(true);
        var io = (ExecutorService) executor.get(null);
        int saved = 0;
        for (boolean old : new boolean[]{true, false}) {
            patchStatusRows.clear(); otherPatchesRows.clear(); buildShaRows.clear(); gpuRows.clear();
            buttons.clear(); reports.clear();
            options.put("dumpReport", old);
            addon.enable(context);
            if (buttons.size() != 1 || reports.size() != 1 || listeners.containsKey("dumpReport"))
                throw new AssertionError("Expected one button and one live status, no toggle listener");
            ArcBridge.setDiagnostics(false, "all", 15, old);
            check(io, exports, saved);
            for (int click = 0; click < 2; click++) {
                buttons.getFirst().run();
                ArcBridge.setDiagnostics(false, "all", 15, false);
                ArcBridge.setDiagnostics(false, "all", 15, true);
                check(io, exports, ++saved);
                String result = reports.getFirst().get().toString();
                if (!result.contains("id=" + saved + " saved") || !result.contains(exports.resolve("viewpoint-arc-report-").toString())) throw new AssertionError(result);
            }
            if (old) addon.disable();
        }
        if (patchStatusRows.size() != 5 || otherPatchesRows.size() != 5 || buildShaRows.size() != 1 || gpuRows.size() != 9)
            throw new AssertionError("Unexpected rows: status=" + patchStatusRows.size()
                    + " other=" + otherPatchesRows.size() + " sha=" + buildShaRows.size() + " gpu=" + gpuRows.size());
        if (!ArcConfig.showStatusToast) throw new AssertionError("Toast not initialized");
        for (String key : List.of("General/Detected GPU", "General/Arc Safe / FG", A + "/Profile", B + "/Profile", "Shaders/Selected pack", "Shaders/Model", "Shaders/glass_water.comp"))
            if (!extra.containsKey(key)) throw new AssertionError("Missing " + key);
        if (extra.containsKey(A + "/Dedicated BO")) throw new AssertionError("Obsolete indirect mode row");
        if (status.size() != 3 || !status.get("Clothing source").get().toString().contains("requested=false")
                || !status.get("Vehicle source").get().toString().contains("observed=")) throw new AssertionError(status);
        var runtimeCurrent = Class.forName("viewpoint_arc017.ArcCompatibility$Runtime").getDeclaredField("current");
        runtimeCurrent.setAccessible(true);
        Object prevRuntime = runtimeCurrent.get(null);
        runtimeCurrent.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
        var layers = viewpoint.platform.LiveSettings.toggle("addon.intel_arc_fix.skipInvisibleLayers", "Clothing", "Addons", false);
        layers.set(true);
        // Export before the next panel refresh: the TXT must read the selection independently.
        buttons.getFirst().run();
        check(io, exports, ++saved);
        String text = Files.readString(Path.of(ArcBridge.reportResult().split(" file=", 2)[1]));
        String pending = status.get("Clothing source").get().toString();
        if (ArcConfig.skipLayersAtBoot || !pending.contains("requested=true") || !pending.contains("restart required")
                || !text.contains("skipInvisibleLayers " + pending)) throw new AssertionError(pending);
        layers.set(false);
        String restored = status.get("Clothing source").get().toString();
        if (!restored.contains("requested=false") || restored.contains("restart required")) throw new AssertionError(restored);
        System.out.println("PASS: restart-only clothing toggle in UI and exported TXT, boot value unchanged");
        vehicleRow(status.get("Vehicle source"));
        runtimeCurrent.set(null, prevRuntime);
        expect("stock", ArcConfig::alchemistIndirectMode);
        for (String value : List.of("dedicated_bo", "stock", "direct")) {
            mode[0] = value;
            if (!listeners.containsKey("alchemistIndirectMode")) throw new AssertionError("No live mode listener");
            listeners.get("alchemistIndirectMode").run();
            expect(value.equals("dedicated_bo") ? "direct" : value, ArcConfig::alchemistIndirectMode);
        }

        String prevSha = ArcBuildInfo.patchSha;
        try {
            ArcBuildInfo.patchSha = ArcBuildInfo.UNKNOWN;
            expect(ArcDiagnostics.VERSION + " \u00b7 unavailable", buildShaRows.getFirst());
            ArcBuildInfo.patchSha = "5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485";
            expect(ArcDiagnostics.VERSION + " \u00b7 5094c574ec90", buildShaRows.getFirst());
        } finally {
            ArcBuildInfo.patchSha = prevSha;
        }

        String home = System.getProperty("user.home");
        System.setProperty("user.home", exports.resolve("missing").toString());
        buttons.getFirst().run();
        check(io, exports, saved);
        if (!reports.getFirst().get().toString().contains("failed stage=")) throw new AssertionError("Missing I/O status");
        System.setProperty("user.home", home);
        buttons.getFirst().run();
        check(io, exports, saved + 1);

        GpuTelemetry.checkConflicts();
        ArcConfig.debugLog = true;
        GpuTelemetry.tick(true);
        for (Supplier<?> row : otherPatchesRows) expect("None detected", row);
        var conflictsField = GpuTelemetry.class.getDeclaredField("conflicts");
        conflictsField.setAccessible(true);
        var adapterField = ArcGpu.class.getDeclaredField("adapter");
        adapterField.setAccessible(true);
        var probedField = ArcGpu.class.getDeclaredField("probed");
        probedField.setAccessible(true);
        var bufferField = FrameStreamSync.class.getDeclaredField("bufferField");
        bufferField.setAccessible(true);
        var hitsBeforeView = ArcBridge.class.getDeclaredField("hitsBeforeView");
        hitsBeforeView.setAccessible(true);
        Object prevAdapter = adapterField.get(null);
        boolean prevProbed = probedField.getBoolean(null);
        Object prevBuffer = bufferField.get(null);
        boolean prevView = viewpoint.core.View.enabled;
        long prevHitsBaseline = hitsBeforeView.getLong(null);
        try {
            runtimeCurrent.set(null, ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED);
            fingerprintPanel(runtimeCurrent, exports, io, saved + 1);
            var failingView = stub(viewpoint.platform.AddonsView.class, (self, method, params) -> {
                throw new AssertionError("Patch_ArcFrameStatusRow touched AddonsView on unsupported Viewpoint: " + method.getName());
            });
            var statusItem = new viewpoint.platform.AddonsView.PageItem(
                    viewpoint.platform.AddonsView.PageKind.VALUE, "Patch status", "");
            if (Patch_ArcFrameStatusRow.tint(failingView, "intel-arc-fix", 0, statusItem)) {
                throw new AssertionError("Patch_ArcFrameStatusRow tinted on unsupported Viewpoint SHA");
            }
            if (!ArcBridge.ensureAddonMethods()) {
                throw new AssertionError("ArcBridge failed to resolve Viewpoint SettingsHub.visible snapshot reflection");
            }
            runtimeCurrent.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
            adapterField.set(null, ArcGpu.identify("Intel", "Intel(R) Arc(TM) B580 Graphics"));
            probedField.setBoolean(null, true);
            for (String code : List.of("A580", "A750", "A770", "B570", "B580")) {
                boolean a = code.startsWith("A");
                adapterField.set(null, ArcGpu.identify("Intel", "Intel Arc " + code));
                String detected = extra.get("General/Detected GPU").get().toString();
                if (!detected.contains("Intel Arc " + code) || !detected.contains(a ? "Alchemist / A-Series" : "Battlemage / B-Series")
                        || !extra.get((a ? B : A) + "/Profile").get().toString().contains("manual override on " + (a ? "A-Series" : "B-Series"))
                        || extra.get((a ? A : B) + "/Profile").get().toString().contains("manual override")) throw new AssertionError(detected);
            }
            bufferField.set(null, ArcGpu.class.getDeclaredField("maxFragUnits"));
            viewpoint.core.View.enabled = true;
            ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
            hitsBeforeView.setLong(null, ArcDiagnostics.count(ArcDiagnostics.P_WORLD_FINISH)
                    + ArcDiagnostics.count(ArcDiagnostics.P_FRAMESTREAM_PUT) - 1L);
            conflictsField.set(null, "StreamFix");
            for (Supplier<?> row : otherPatchesRows) expect("WARNING: StreamFix", row);
            for (Supplier<?> row : patchStatusRows) expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", row);
        } finally {
            conflictsField.set(null, "");
            runtimeCurrent.set(null, prevRuntime);
            adapterField.set(null, prevAdapter);
            probedField.setBoolean(null, prevProbed);
            bufferField.set(null, prevBuffer);
            viewpoint.core.View.enabled = prevView;
            hitsBeforeView.setLong(null, prevHitsBaseline);
            GpuTelemetry.checkConflicts();
        }
        expect("Off", gpuRows.get(3));
        options.put("fullGpuTelemetry", true);
        listeners.get("fullGpuTelemetry").run();
        GpuTelemetry.publish(1, "PDH", 8143, 12118, 6043, 48.9, 48.2);
        for (int i = 0; i < 5; i++) expect(ArcBridge.statusLine(), patchStatusRows.get(i));
        for (int i = 0; i < 5; i++) expect("None detected", otherPatchesRows.get(i));
        String[] keys = {"renderer", "family", "driver", "vram", "gameVram", "load", "gameLoad", "source", "peaks"};
        for (int i = 0; i < keys.length; i++) expect(ArcBridge.gpuValue(keys[i]), gpuRows.get(i));
        expect("6043 MiB", gpuRows.get(4));
        GpuTelemetry.publish(1, "PDH", 8500, 12118, 6200, 62, 53);
        expect("6200 MiB", gpuRows.get(4));
        expect("53.0%", gpuRows.get(6));
        options.put("showStatusToast", false);
        listeners.get("showStatusToast").run();
        if (ArcConfig.showStatusToast) throw new AssertionError("Toast did not turn off");
        expect("53.0%", gpuRows.get(6));
        options.put("fullGpuTelemetry", false);
        listeners.get("fullGpuTelemetry").run();
        expect("Off", gpuRows.get(4));
        options.put("fullGpuTelemetry", true);
        listeners.get("fullGpuTelemetry").run();
        // Even a quick off/on between two worker ticks must discard the previous sample and peaks.
        expect("N/A", gpuRows.get(4));
        GpuTelemetry.tick(true);
        GpuTelemetry.publish(1, "PDH", 3000, 12118, 2000, 21, 12);
        expect("3000 MiB card, 2000 MiB game, 21.0%", gpuRows.get(8));
        addon.disable();
        GpuTelemetry.tick(true);
        expect("Off", gpuRows.get(6));
        // Validate the real schema -> HostPage publication, queued dispatch and value refresh.
        var names = schema.defs().stream().map(def -> def.name()).toList();
        if (!schema.find("suppressWarning").label().contains("[Battlemage only]")) throw new AssertionError("warning label");
        for (String key : List.of("alchemistPingPong", "alchemistGlassWaterGuard")) {
            var def = schema.find(key);
            if (def == null || !def.label().contains("[Alchemist only]") || !def.fallback().equals("true")
                    || !def.apply().name().equals("RESTART")) throw new AssertionError(key);
        }
        if (schema.defs().stream().noneMatch(d -> d.name().equals("frameStreamPutBarrier") && d.lua()
                && d.fallback().equals("true") && d.apply().name().equals("LIVE")))
            throw new AssertionError("Expected a live, default-on FrameStream.put toggle visible to HostSettings.luaValue");
        if (names.contains("dumpReport")) throw new AssertionError("legacy command in current schema");
        var vehicle = schema.find("alchemistVehicleShader");
        var skip = schema.find("skipInvisibleLayers");
        if (skip == null || !skip.fallback().equals("false") || !skip.apply().name().equals("RESTART")) throw new AssertionError(skip);
        if (names.size() != 28 || vehicle == null || !vehicle.label().contains("Vehicle shader") || !vehicle.label().contains("Restart required") || !vehicle.lua()
                || !vehicle.apply().name().equals("RESTART") || !vehicle.fallback().equals("full")
                || !vehicle.choices().equals(List.of("full", "early_z", "off"))) throw new AssertionError(vehicle);
        var indirect = schema.find("alchemistIndirectMode");
        if (indirect == null || !indirect.label().contains("[Alchemist only]") || !indirect.lua()
                || !indirect.apply().name().equals("LIVE") || !indirect.fallback().equals("direct")
                || !indirect.choices().equals(List.of("direct", "stock")))
            throw new AssertionError(indirect);
        var type = Class.forName("viewpoint.addons.settings.HostPage");
        var ctor = type.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        var host = (viewpoint.addons.settings.HostPage)ctor.newInstance("addon.intel_arc_fix.", names, (Runnable)() -> {},
                (java.util.function.Consumer<Runnable>)Runnable::run);
        AddonSettings live = stub(AddonSettings.class, (self, method, params) -> switch (method.getName()) {
            case "page" -> host;
            case "choice" -> "direct";
            case "toggle" -> false;
            case "onChange" -> null;
            default -> throw new AssertionError(method);
        });
        var choice = viewpoint.platform.LiveSettings.choice("addon.intel_arc_fix.alchemistIndirectMode",
                indirect.label(), "Addons", indirect.choices().toArray(String[]::new), 0);
        var shader = viewpoint.platform.LiveSettings.choice("addon.intel_arc_fix.alchemistVehicleShader",
                vehicle.label(), "Addons", vehicle.choices().toArray(String[]::new), 0);
        runtimeCurrent.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
        var fg = viewpoint.platform.LiveSettings.toggle("graphics.frameGeneration", "Frame generation", "Graphics/General", true);
        if (!fg.get() || !ArcBridge.gpuValue("fg").startsWith("FG on")) throw new AssertionError("FG status from LiveSettings");
        addon.enable(stub(AddonContext.class, (self, method, params) -> live));
        runtimeCurrent.set(null, prevRuntime);
        var labels = choice.getClass().getDeclaredMethod("labels");
        labels.setAccessible(true);
        if (!java.util.Arrays.equals((String[]) labels.invoke(choice), new String[]{"Direct", "Stock"}))
            throw new AssertionError("Indirect mode labels");
        var tooltip = viewpoint.platform.LiveSettings.Setting.class.getDeclaredMethod("tooltip");
        tooltip.setAccessible(true);
        String hint = tooltip.invoke(choice).toString();
        if (hint.contains("Dedicated BO") || !hint.contains("Stock") || !ArcSetting.arcSafe.tooltip().contains("1.5-2.0 GiB"))
            throw new AssertionError("Indirect tooltip or FG warning: " + hint);
        if (!java.util.Arrays.equals((String[]) labels.invoke(shader), new String[]{"Full", "Early-Z", "Off"})
                || !tooltip.invoke(shader).toString().toLowerCase().contains("restart")) throw new AssertionError("Vehicle shader UI");
        var statusPerTab = new java.util.LinkedHashMap<String, Integer>();
        var otherPerTab = new java.util.LinkedHashMap<String, Integer>();
        int button = -1, result = -1, buildSha = -1;
        String currentTab = null;
        var visible = new ArrayList<String>();
        for (int i=0; i<host.layout().size(); i++) {
            var item = host.layout().get(i);
            switch (item.kind().name()) {
                case "TAB" -> {
                    currentTab = item.text();
                    statusPerTab.put(currentTab, 0);
                    otherPerTab.put(currentTab, 0);
                }
                case "BUTTON" -> { if (button>=0 || !item.text().equals("Capture & export report")) throw new AssertionError(item); button = i; }
                case "SETTING" -> {
                    String key = item.key().substring("addon.intel_arc_fix.".length());
                    if (!KEYS.get(currentTab).contains(key)) throw new AssertionError(currentTab + ": " + item);
                    visible.add(key);
                }
                case "VALUE" -> {
                    if (currentTab == null) throw new AssertionError("Value row before first tab: " + item);
                    if (item.text().equals("Report")) result = i;
                    if (item.text().equals("Patch status")) statusPerTab.merge(currentTab, 1, Integer::sum);
                    if (item.text().equals("Other patches")) otherPerTab.merge(currentTab, 1, Integer::sum);
                    if (item.text().equals("Build SHA")) {
                        if (!"Diagnostics".equals(currentTab)) throw new AssertionError("Build SHA outside Diagnostics: " + currentTab);
                        buildSha = i;
                    }
                }
            }
        }
        if (!List.copyOf(statusPerTab.keySet()).equals(List.of("General", A, B, "Shaders", "Diagnostics"))
                || visible.size() != names.size() || !visible.containsAll(names) || buildSha < 0 || button < 0 || result < 0)
            throw new AssertionError(host.layout());
        for (String tabName : statusPerTab.keySet()) {
            if (statusPerTab.get(tabName) != 1 || otherPerTab.get(tabName) != 1) {
                throw new AssertionError("Expected 1 Patch status and 1 Other patches on tab " + tabName
                        + ": status=" + statusPerTab.get(tabName) + " other=" + otherPerTab.get(tabName));
            }
        }
        if (!visible.equals(statusPerTab.keySet().stream().flatMap(k -> KEYS.get(k).stream()).toList())) throw new AssertionError(visible);
        if (!skip.label().contains("[Experimental | Restart required]")) throw new AssertionError(skip.label());
        if (ArcSetting.values().length != names.size()) throw new AssertionError("metadata key count");
        for (var def : schema.defs()) {
            var meta = ArcSetting.valueOf(def.name());
            if (meta.requiresRestart != def.apply().name().equals("RESTART") || meta.requiresRestart != def.label().contains("Restart required")
                    || meta.experimental != def.label().contains("Experimental") || !meta.fallback.equals(def.fallback())) throw new AssertionError(def);
            for (String code : List.of("A580", "A750", "A770", "B570", "B580", "A380", "140V")) {
                boolean applies = KEYS.get(A).contains(def.name()) ? List.of("A580", "A750", "A770").contains(code)
                        : !KEYS.get(B).contains(def.name()) || code.startsWith("B");
                String actual = meta.defaultFor(ArcGpu.identify("Intel", "Intel Arc " + code));
                if (!actual.equals(applies ? def.fallback() : "inactive")) throw new AssertionError(code + " " + def + " " + actual);
            }
        }
        var frame = type.getDeclaredMethod("frame",long.class);
        frame.setAccessible(true);
        long now = System.nanoTime();
        host.open();
        frame.invoke(host,now);
        check(io,exports,saved+1);
        host.press(button);
        host.press(button); // Viewpoint coalesces same-frame clicks.
        frame.invoke(host,now+200_000_000L);
        check(io,exports,saved+2);
        // HostPage refreshes at most every 100 ms and only within one second of open().
        for (int i=3;i<=8 && !host.value(result).contains("saved");i++) {
            host.open();
            frame.invoke(host,now+i*100_000_000L);
        }
        if (!host.value(result).contains("saved")) throw new AssertionError(host.value(result));
        addon.disable();
        System.out.println("PASS: HostPage 5 tabs, 28 settings, shader restart and status rows, press, dispatch and result");
        var legacy = viewpoint.addons.settings.SettingsSchema.parse(Files.readString(Path.of(args[1])));
        List<String> commands = new ArrayList<>();
        SettingsPage oldPage = stub(SettingsPage.class,(self,method,params) -> {
            if (method.getName().equals("button")) throw new NoSuchMethodError();
            if (method.getName().equals("setting")) {
                if (legacy.find((String)params[0])==null) throw new AssertionError(params[0]);
                if (params[0].equals("dumpReport")) commands.add((String)params[0]);
            }
            return self;
        });
        options.put("dumpReport",true);
        AddonSettings oldSettings = stub(AddonSettings.class,(self,method,params) -> switch(method.getName()) {
            case "page" -> oldPage;
            case "choice" -> "direct";
            case "onChange" -> {
                String key = (String) params[0];
                if (legacy.find(key).apply().name().equals("LIVE")) listeners.put(key, (Runnable) params[1]);
                yield null;
            }
            case "toggle" -> options.getOrDefault(params[0],false);
            default -> throw new AssertionError(method);
        });
        addon.enable(stub(AddonContext.class,(self,method,params) -> oldSettings));
        if (commands.size()!=1) throw new AssertionError(commands);
        check(io,exports,saved+2);
        for (boolean flag : new boolean[]{false,true}) {
            options.put("dumpReport",flag);
            listeners.get("dumpReport").run();
            ArcBridge.setDiagnostics(false,"all",15,flag);
        }
        check(io,exports,saved+3);
        addon.disable();
        System.out.println("PASS: legacy schema, saved ON and rising edge without duplicate polling");
        System.out.println("PASS: five Patch status + Other patches rows, Diagnostics Build SHA and nine live GPU readings without client Lua");
    }

    private static void vehicleRow(Supplier<?> row) throws Exception {
        var active = viewpoint.platform.ShaderPacks.active();
        var generation = active.getClass().getDeclaredField("generation");
        generation.setAccessible(true);
        int original = active.generation;
        var shader = ArcConfig.vehicleShader;
        try {
            ArcBridge.setAlchemistVehicleShader("early_z");
            for (boolean skipped : new boolean[]{false, true}) {
                generation.setInt(active, Integer.MAX_VALUE - 1);
                for (String part : List.of("body", "glass"))
                    ShaderFix.publish(active, part, skipped ? "skipped" : "full", skipped ? "fragment SHA mismatch" : null);
                generation.setInt(active, Integer.MAX_VALUE);
                String ui = row.get().toString();
                String txt = ArcBridge.vehicleSource(ShaderFix.verification(true));
                String last = "LAST OBSERVED (gen 2147483646; current gen 2147483647 \u2014 pack reused expanded source)"
                        + (skipped ? ": SKIPPED: fragment SHA mismatch" : "");
                if (!txt.contains("body:" + last + ",glass:" + last)) throw new AssertionError(txt);
                if (ui.length() > 200 || !ui.contains("LAST OBSERVED") || !ui.contains("body") || !ui.contains("glass")
                        || ui.contains("SKIPPED") != skipped || !ui.endsWith("(restart required)"))
                    throw new AssertionError(ui.length() + ": " + ui);
                System.out.println("PASS: Vehicle source " + ui.length() + "/200, both sources reused, verbose TXT");
            }
        } finally {
            generation.setInt(active, original);
            ArcConfig.vehicleShader = shader;
        }
    }

    private static void fingerprintPanel(java.lang.reflect.Field runtime, Path exports,
                                         ExecutorService io, int saved) throws Exception {
        String line = "Viewpoint 0.1.7.2 | SHA-256 " + "a".repeat(64) + " | PZ 42.23.0 | ArcFrame 1.1.7";
        ArcBuildInfo.fingerprint = line;
        for (boolean legacy : new boolean[]{false, true}) {
            var actions = new HashMap<String, Runnable>();
            var values = new HashMap<String, Supplier<?>>();
            var toggles = new ArrayList<String>();
            String[] tab = {""};
            SettingsPage page = stub(SettingsPage.class, (self, method, params) -> {
                switch (method.getName()) {
                    case "tab" -> tab[0] = (String) params[0];
                    case "button" -> {
                        if (legacy) throw new NoSuchMethodError();
                        if (!tab[0].equals("Diagnostics") || actions.put((String) params[0], (Runnable) params[1]) != null) throw new AssertionError();
                    }
                    case "setting" -> { if (params[0].equals("dumpReport")) toggles.add("dumpReport"); }
                    case "value" -> { if (tab[0].equals("Diagnostics")) values.put((String) params[0], (Supplier<?>) params[1]); }
                }
                return self;
            });
            AddonSettings settings = stub(AddonSettings.class, (self, method, params) -> switch (method.getName()) {
                case "page" -> page;
                case "choice" -> "direct";
                case "toggle" -> params[0].equals("showStatusToast");
                case "onChange" -> null;
                default -> throw new AssertionError(method);
            });
            runtime.set(null, legacy ? ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED : ArcCompatibility.Status.VIEWPOINT_MISSING);
            new ArcFixAddon().enable(stub(AddonContext.class, (self, method, params) -> settings));
            if (legacy) {
                if (!toggles.equals(List.of("dumpReport"))) throw new AssertionError(toggles);
            } else {
                if (!actions.keySet().equals(java.util.Set.of("Copy fingerprint", "Capture & export report")) || !toggles.isEmpty()) throw new AssertionError(actions);
                expect("Waiting for Viewpoint", values.get("Viewpoint build"));
                actions.get("Copy fingerprint").run();
                expect("", values.get("Copy status"));
                runtime.set(null, ArcCompatibility.Status.CANDIDATE_42_23_0172);
                actions.get("Copy fingerprint").run();
                expect("", values.get("Copy status"));
                expect("Check complete; see Patch status", values.get("Viewpoint build"));
                runtime.set(null, ArcCompatibility.Status.VIEWPOINT_UNSUPPORTED);
                actions.get("Copy fingerprint").run(); // No PZ class on this classpath.
                expect("Copy unavailable; see log or TXT", values.get("Copy status"));
                check(io, exports, saved);
            }
            expect(line, values.get("Viewpoint build"));
            if (line.length() > 200 || line.equals(values.get("Build SHA").get())) throw new AssertionError(line);
        }
        ArcBuildInfo.fingerprint = null;
    }

    private static void check(ExecutorService io, Path exports, int count) throws Exception {
        io.submit(() -> {}).get(5, TimeUnit.SECONDS);
        try (var files = Files.list(exports)) {
            var list = files.toList();
            if (list.size() != count) throw new AssertionError(list);
            for (Path file : list) if (!file.toString().endsWith(".txt") || !Files.readString(file).contains("capture=skipped"))
                throw new AssertionError("Missing or truncated report");
        }
    }

    private static void expect(String expected, Supplier<?> row) {
        Object value = row.get();
        if (!expected.equals(value)) throw new AssertionError(expected + " != " + value);
    }
}
