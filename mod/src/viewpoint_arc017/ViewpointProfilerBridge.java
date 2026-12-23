package viewpoint_arc017;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Read-only, on-demand bridge for Viewpoint 0.1.7.2 profiler report snapshots.
 *
 * <p>No render-loop hooks, no GL calls, no per-frame allocations, and no state mutation.
 * Never call {@code GpuParts.report()} directly because it resets Viewpoint's internal accumulators.
 *
 * <p>Reflected targets for {@code HookAbiSmoke} verification:
 * <ul>
 *   <li>Primary: {@code viewpoint.platform.Profile#report()}
 *       ({@code ()Ljava/lang/String;}, {@code expectStatic=true}, {@code publicLookup=true})</li>
 *   <li>Fallback: {@code viewpoint.platform.ProfileReports#last()}
 *       ({@code ()Ljava/lang/String;}, {@code expectStatic=true}, {@code publicLookup=false})</li>
 * </ul>
 */
public final class ViewpointProfilerBridge {
    private static final String SECTION_HEADER = "[Viewpoint GPU Parts]";
    private static final String PRIMARY_CLASS = "viewpoint.platform.Profile";
    private static final String PRIMARY_METHOD = "report";
    private static final String FALLBACK_CLASS = "viewpoint.platform.ProfileReports";
    private static final String FALLBACK_METHOD = "last";
    private static final String NO_SAMPLE_PREFIX = "none yet";
    private static final String UNAVAILABLE = "unavailable";
    private static final int MAX_GPU_PARTS_LEN = 2048;
    private static final int MAX_TOKEN_LEN = 96;
    private static final int MAX_SUMMARY_LEN = 256;

    private static final String[] PASS_ORDER = {
        "floors", "shadow", "gbuffer", "occlusion", "sky+light", "far",
        "outlines", "glass", "weather", "air", "bloom", "post+taa"
    };

    private static final String[] KEY_GPU_PARTS = {
        "models", "glass models", "glass water", "reflections", "reflection trace",
        "light", "world", "band", "rain map", "outlines", "taa", "fxaa or smaa", "clouds"
    };
    private static final String[] SCENE_PARTS = {"lamp lists", "lamp shadows", "headlights", "far cells in view", "shell ground"};
    private static final Map<String, Field> SCENE = counters("platform.Profile", true, "shellsInView", "shellVertices",
            "bandVertices", "shellVerticesDrawn", "shellUploads", "farLampCards", "farInView", "farDrawn", "farTrees",
            "farFullColours", "farHalfColours", "farQuarterColours");
    private static final Map<String, Field> LISTS = counters("render.LampLists", false,
            "frames", "handed", "kept", "clusterSum", "heldSum", "entries", "most");
    private static final Map<String, Field> SHADOWS = counters("render.LampShadows", false,
            "frames", "count", "slots", "size", "facesDrawn", "worldsDrawn", "posesDrawn");

    private static final Pattern PIPE_SPLIT = Pattern.compile("\\s*\\|\\s*");
    private static final Pattern LINE_SPLIT = Pattern.compile("\\r?\\n");
    private static final Pattern FPS_PATTERN = Pattern.compile("^(\\d+(?:[.,]\\d+)?)\\s+fps$", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRAILING_TOTAL = Pattern.compile("\\(\\s*(-?\\d+(?:[.,]\\d+)?)\\s*\\)\\s*$");
    private static final Pattern PASS_ENTRY = Pattern.compile("([a-z][a-z0-9+_-]*)\\s+(-?\\d+(?:[.,]\\d+)?)");
    private static final Pattern PARTS_SPLIT = Pattern.compile(",\\s+");
    private static final Pattern PART_ENTRY = Pattern.compile("^([a-zA-Z0-9 +_-]+?)\\s+(-?\\d+(?:[.,]\\d+)?(?:\\s*\\([^)]*\\))?)$");
    private static final Pattern DECIMAL_COMMA = Pattern.compile("(?<=\\d),(?=\\d)");

    private static volatile LookupState cached;

    private record LookupState(MethodHandle handle, String source, String error) {}

    private record Snapshot(String line, String reason) {}

    private record TimedPasses(Map<String, String> values, String total) {}

    private ViewpointProfilerBridge() {}

    /**
     * Returns the latest raw Viewpoint profiler report line, or {@code null} when unavailable
     * or before the first 10-second sample is generated in 3D gameplay.
     */
    public static String snapshotReportLine() {
        return captureSnapshot().line();
    }

    /** Formats a compact ASCII {@code [Viewpoint GPU Parts]} section from live Viewpoint state. */
    public static String formatSection() {
        Snapshot snap = captureSnapshot();
        String parts = snap.line() == null ? unavailableSection(snap.reason()) : formatSectionFromReport(snap.line());
        return parts + "Live Profile fields at export (may differ from the 10 s sample):\n" + values(SCENE, null) + '\n';
    }

    private static Map<String, Field> counters(String owner, boolean isStatic, String... names) {
        Map<String, Field> fields = new LinkedHashMap<>();
        for (String name : names) {
            Field field = null;
            try {
                Field f = FrameFields.type(owner).getDeclaredField(name);
                if (Modifier.isStatic(f.getModifiers()) == isStatic && (f.getType() == int.class || f.getType() == long.class)
                        && f.trySetAccessible()) field = f;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) { /* Keep other counters. */ }
            fields.put(name, field);
        }
        return fields;
    }

    private static String values(Map<String, Field> fields, Object target) {
        StringJoiner out = new StringJoiner(" ");
        fields.forEach((name, field) -> {
            String value = UNAVAILABLE;
            if (field != null && (Modifier.isStatic(field.getModifiers()) || field.getDeclaringClass().isInstance(target))) {
                try { value = Long.toString(field.getLong(target)); }
                catch (IllegalAccessException | LinkageError | RuntimeException ignored) {}
            }
            out.add((name.equals("shellsInView") ? "shell blocks" : name) + "=" + value);
        });
        return out.toString();
    }

    // These accumulators are not volatile. Read them on the render thread only during a manual capture.
    static String captureLamps(Object scene) {
        Object lists = FrameFields.get(FrameFields.get("render.WorldRenderer", "surfaces"), "lists");
        Object shadows = FrameFields.get(FrameFields.get("render.WorldRenderer", "shadows"), "lamps");
        return "Captured SceneData: lightCount=" + FrameFields.value(scene, "lightCount")
                + " lampShadowCount=" + FrameFields.value(scene, "lampShadowCount")
                + " (scene inputs, not shader timings)\nCounters at capture since Viewpoint's last reset (frames=0 means no samples):\nLampLists: " + values(LISTS, lists)
                + "\nLampShadows: " + values(SHADOWS, shadows);
    }

    /** Appends {@link #formatSection()} to {@code sb} when {@code sb} is non-null. */
    public static void appendSection(StringBuilder sb) {
        if (sb == null) {
            return;
        }
        sb.append(formatSection());
    }

    /** Parses and formats a raw Viewpoint report string without touching live game state. */
    public static String formatSectionFromReport(String rawReport) {
        if (rawReport == null || rawReport.isBlank()) {
            return unavailableSection("no profiler report provided");
        }
        String line = firstNonBlankLine(rawReport);
        if (line == null) {
            return unavailableSection("no profiler report provided");
        }
        if (startsWithIgnoreCase(line, NO_SAMPLE_PREFIX)) {
            return unavailableSection("no 10s profiler sample yet");
        }

        String fps = null;
        String pack = null;
        TimedPasses gpuTiming = new TimedPasses(Map.of(), null);
        TimedPasses cpuTiming = new TimedPasses(Map.of(), null);
        Map<String, String> gpuParts = new LinkedHashMap<>();
        Map<String, String> scene = new LinkedHashMap<>();
        String drawsSummary = null;
        String drawsBySource = null;

        for (String rawSeg : PIPE_SPLIT.split(line)) {
            String seg = rawSeg.trim();
            if (seg.isEmpty()) {
                continue;
            }
            if (fps == null) {
                Matcher m = FPS_PATTERN.matcher(seg);
                if (m.matches()) {
                    fps = normalizeDecimals(m.group(1));
                    continue;
                }
            }
            if (pack == null && startsWithIgnoreCase(seg, "pack ")) {
                pack = sanitizeToken(seg.substring(5).trim());
                continue;
            }
            if (startsWithIgnoreCase(seg, "gpu ms ")) {
                gpuTiming = parseTimedPasses(seg.substring(7).trim());
                continue;
            }
            if (startsWithIgnoreCase(seg, "gpu parts ms/frame:")) {
                parseGpuParts(seg.substring(19).trim(), gpuParts);
                continue;
            }
            if (startsWithIgnoreCase(seg, "render cpu ms ")) {
                cpuTiming = parseTimedPasses(seg.substring(14).trim());
                continue;
            }
            if (startsWithIgnoreCase(seg, "draws/frame by source ")) {
                drawsBySource = sanitizeSummary(normalizeDecimals(seg.substring(22).trim()), MAX_SUMMARY_LEN);
                continue;
            }
            if (startsWithIgnoreCase(seg, "draws/frame ")) {
                drawsSummary = sanitizeSummary(normalizeDecimals(seg.substring(12).trim()), MAX_SUMMARY_LEN);
            }
            // LampLists.report() and LampShadows.report() reset the interval. Use only Profile's saved text.
            for (String key : SCENE_PARTS) if (startsWithIgnoreCase(seg, key + " ")) {
                scene.put(key, sanitizeSummary(normalizeDecimals(seg.substring(key.length() + 1).trim()), MAX_SUMMARY_LEN));
                break;
            }
        }

        if (gpuTiming.values().isEmpty() && gpuTiming.total() == null && gpuParts.isEmpty() && scene.isEmpty()) {
            return unavailableSection("unrecognized or truncated profiler report");
        }

        StringBuilder sb = new StringBuilder(512);
        sb.append(SECTION_HEADER).append('\n');
        sb.append("Scope: latest profiler interval (10 s). taa includes XeSS upscale when UpscalePass runs.\n");

        sb.append("Summary: fps=").append(valueOrUnavailable(fps))
                .append(", pack=").append(valueOrUnavailable(pack))
                .append(", gpu_total=").append(msOrUnavailable(gpuTiming.total()))
                .append(", render_cpu_total=").append(msOrUnavailable(cpuTiming.total()))
                .append('\n');

        sb.append("GPU Passes (ms): ").append(formatPassList(gpuTiming.values())).append('\n');
        sb.append("Key GPU Parts (ms/frame): ").append(formatKeyParts(gpuParts, gpuTiming.values())).append('\n');
        sb.append("GPU Parts (ms/frame): ").append(formatAllGpuParts(gpuParts)).append('\n');

        if (cpuTiming.total() == null && cpuTiming.values().isEmpty()) {
            sb.append("Render CPU (ms): ").append(UNAVAILABLE).append('\n');
        } else {
            sb.append("Render CPU (ms): total=").append(valueOrUnavailable(cpuTiming.total()));
            if (!cpuTiming.values().isEmpty()) {
                sb.append(" (").append(formatPassList(cpuTiming.values())).append(')');
            }
            sb.append('\n');
        }

        sb.append("Draws/frame: ").append(valueOrUnavailable(drawsSummary));
        if (drawsBySource != null) {
            sb.append(" | by source: ").append(drawsBySource);
        }
        sb.append("\n\n[Viewpoint Scene Counters]\nLatest profiler interval (10 s):\n");
        for (String key : SCENE_PARTS) sb.append(key).append(": ").append(valueOrUnavailable(scene.get(key))).append('\n');
        return sb.toString();
    }

    private static Snapshot captureSnapshot() {
        LookupState state = resolve();
        if (state.handle() == null) {
            return new Snapshot(null, state.error());
        }
        String raw;
        try {
            raw = (String) state.handle().invokeExact();
        } catch (Throwable failure) {
            return new Snapshot(null, "profiler read failed (" + failure.getClass().getSimpleName() + ")");
        }
        String line = firstNonBlankLine(raw);
        if (line == null) {
            return new Snapshot(null, "empty profiler report");
        }
        if (startsWithIgnoreCase(line, NO_SAMPLE_PREFIX)) {
            return new Snapshot(null, "no 10s profiler sample yet (warming up or not in 3D)");
        }
        return new Snapshot(line, null);
    }

    private static LookupState resolve() {
        LookupState current = cached;
        if (current != null) {
            return current;
        }
        synchronized (ViewpointProfilerBridge.class) {
            current = cached;
            if (current != null) {
                return current;
            }
            ClassLoader loader = ViewpointProfilerBridge.class.getClassLoader();
            MethodType stringNoArgs = MethodType.methodType(String.class);
            try {
                Class<?> profile = Class.forName(PRIMARY_CLASS, false, loader);
                MethodHandle handle = MethodHandles.publicLookup().findStatic(profile, PRIMARY_METHOD, stringNoArgs);
                current = new LookupState(handle, PRIMARY_CLASS + "." + PRIMARY_METHOD, null);
            } catch (Throwable ignoredPrimary) {
                try {
                    Class<?> reports = Class.forName(FALLBACK_CLASS, false, loader);
                    Method method = reports.getDeclaredMethod(FALLBACK_METHOD);
                    if (!method.trySetAccessible()) {
                        current = new LookupState(null, null, "Viewpoint profiler class/method not found");
                    } else {
                        MethodHandle handle = MethodHandles.lookup().unreflect(method).asType(stringNoArgs);
                        current = new LookupState(handle, FALLBACK_CLASS + "." + FALLBACK_METHOD, null);
                    }
                } catch (Throwable ignoredFallback) {
                    current = new LookupState(null, null, "Viewpoint profiler class/method not found");
                }
            }
            cached = current;
            return current;
        }
    }

    private static TimedPasses parseTimedPasses(String body) {
        if (body.isEmpty()) {
            return new TimedPasses(Map.of(), null);
        }
        String total = null;
        String passBody = body;
        Matcher totalMatcher = TRAILING_TOTAL.matcher(body);
        if (totalMatcher.find()) {
            total = normalizeDecimals(totalMatcher.group(1));
            passBody = body.substring(0, totalMatcher.start()).trim();
        }
        Map<String, String> values = new LinkedHashMap<>();
        Matcher entryMatcher = PASS_ENTRY.matcher(passBody);
        while (entryMatcher.find()) {
            String key = entryMatcher.group(1).toLowerCase(java.util.Locale.ROOT);
            values.put(key, normalizeDecimals(entryMatcher.group(2)));
        }
        return new TimedPasses(values, total);
    }

    private static void parseGpuParts(String body, Map<String, String> out) {
        if (body.isEmpty()) {
            return;
        }
        for (String rawEntry : PARTS_SPLIT.split(body)) {
            String entry = rawEntry.trim();
            if (entry.isEmpty()) {
                continue;
            }
            Matcher m = PART_ENTRY.matcher(entry);
            if (!m.matches()) {
                continue;
            }
            String key = sanitizeKey(m.group(1).trim().toLowerCase(java.util.Locale.ROOT));
            String val = sanitizePartValue(normalizeDecimals(m.group(2).trim()));
            if (key != null && val != null) {
                out.put(key, val);
            }
        }
    }

    private static String formatPassList(Map<String, String> passes) {
        if (passes.isEmpty()) {
            return UNAVAILABLE;
        }
        StringJoiner joiner = new StringJoiner(", ");
        for (String key : PASS_ORDER) {
            String val = passes.get(key);
            if (val != null) {
                joiner.add(key + "=" + val);
            }
        }
        for (Map.Entry<String, String> entry : passes.entrySet()) {
            if (!isKnownPass(entry.getKey())) {
                joiner.add(entry.getKey() + "=" + entry.getValue());
            }
        }
        return joiner.length() == 0 ? UNAVAILABLE : joiner.toString();
    }

    private static boolean isKnownPass(String key) {
        for (String known : PASS_ORDER) {
            if (known.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static String formatKeyParts(Map<String, String> gpuParts, Map<String, String> gpuPasses) {
        StringJoiner joiner = new StringJoiner(", ");
        for (String key : KEY_GPU_PARTS) {
            String val = gpuParts.get(key);
            if (val != null) {
                joiner.add(key + "=" + val);
            } else if ("outlines".equals(key)) {
                String passVal = gpuPasses.get("outlines");
                if (passVal != null) {
                    joiner.add("outlines=" + passVal + " (pass)");
                }
            }
        }
        return joiner.length() == 0 ? "unavailable (not in report)" : joiner.toString();
    }

    private static String formatAllGpuParts(Map<String, String> gpuParts) {
        if (gpuParts.isEmpty()) {
            return UNAVAILABLE;
        }
        StringBuilder sb = new StringBuilder(256);
        for (Map.Entry<String, String> entry : gpuParts.entrySet()) {
            String item = entry.getKey() + " " + entry.getValue();
            if (sb.length() > 0) {
                if (sb.length() + 2 + item.length() > MAX_GPU_PARTS_LEN) {
                    sb.append(", ...");
                    break;
                }
                sb.append(", ");
            }
            sb.append(item);
        }
        return sb.toString();
    }

    private static String unavailableSection(String reason) {
        String cleanReason = sanitizeSummary(reason, 120);
        if (cleanReason == null) {
            cleanReason = "unknown";
        }
        return SECTION_HEADER + "\nStatus: unavailable (" + cleanReason + ")\n\n[Viewpoint Scene Counters]\n10 s sample: unavailable\n";
    }

    private static String firstNonBlankLine(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        for (String part : LINE_SPLIT.split(raw)) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        return null;
    }

    private static String normalizeDecimals(String value) {
        return DECIMAL_COMMA.matcher(value).replaceAll(".");
    }

    private static String sanitizeToken(String value) {
        if (value == null || value.isEmpty() || value.length() > MAX_TOKEN_LEN) {
            return UNAVAILABLE;
        }
        if (hasPathPattern(value) || !isSafeAscii(value, true)) {
            return UNAVAILABLE;
        }
        return FrameFields.packLabel(value);
    }

    private static String sanitizeKey(String value) {
        if (value == null || value.isEmpty() || value.length() > 48) {
            return null;
        }
        return value.matches("[a-z0-9 +_-]+") ? value : null;
    }

    private static String sanitizePartValue(String value) {
        if (value == null || value.isEmpty() || value.length() > 48) {
            return null;
        }
        if (hasPathPattern(value) || !isSafeAscii(value, false)) {
            return null;
        }
        return value;
    }

    private static String sanitizeSummary(String value, int maxLen) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        if (hasPathPattern(value)) {
            return null;
        }
        StringBuilder sb = new StringBuilder(Math.min(value.length(), maxLen));
        for (int i = 0; i < value.length() && sb.length() < maxLen; i++) {
            char c = value.charAt(i);
            if (c >= 0x20 && c < 0x7F) {
                sb.append(c);
            }
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? null : result;
    }

    private static boolean isSafeAscii(String value, boolean strictToken) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c >= 0x7F) {
                return false;
            }
            if (strictToken && !(Character.isLetterOrDigit(c) || c == '-' || c == '_' || c == '.' || c == '+' || c == ' ')) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasPathPattern(String value) {
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("/")
                || lower.startsWith("\\")
                || lower.contains(":\\")
                || lower.contains(":/")
                || lower.contains("../")
                || lower.contains("..\\")
                || lower.contains("\\\\")
                || lower.contains("//")
                || lower.contains("/users/")
                || lower.contains("/home/")
                || lower.contains("\\users\\");
    }

    private static boolean startsWithIgnoreCase(String value, String prefix) {
        return value.length() >= prefix.length() && value.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static String valueOrUnavailable(String value) {
        return value == null || value.isEmpty() ? UNAVAILABLE : value;
    }

    private static String msOrUnavailable(String value) {
        return value == null || value.isEmpty() ? UNAVAILABLE : value + " ms";
    }
}
