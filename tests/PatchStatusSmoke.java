package viewpoint_arc017;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.Map;
import static viewpoint_arc017.ArcCompatibility.Status.*;

public final class PatchStatusSmoke {
    private static final ArcGpu.Adapter A = ArcGpu.identify("Intel", "Intel(R) Arc(TM) A750 Graphics");
    private static final ArcGpu.Adapter B = ArcGpu.identify("Intel", "Intel(R) Arc(TM) B580 Graphics");
    private static final ArcGpu.Adapter OTHER = ArcGpu.identify("Intel", "UHD Graphics");
    private static final ArcGpu.Adapter UNKNOWN = ArcGpu.identify(null, null);

    private static int fakePollMode;
    private static int fakeLuaReads;
    private static double fakeRingSize = 320.0;

    static final class FakeHost {
        public Object luaValue(String key) {
            fakeLuaReads++;
            if (fakePollMode == 1 && "ringSizeMiB".equals(key)) {
                throw new ConcurrentModificationException("simulated mid-poll SettingsHub race");
            }
            if (fakePollMode == 2) throw new IllegalStateException("simulated transient polling error");
            if (fakePollMode == 3 && "ringSizeMiB".equals(key)) ArcBridge.setAlchemistIndirectMode("stock");
            if (fakePollMode == 4 && "ringSizeMiB".equals(key)) ArcBridge.setGeneral(false, true, true, true);
            if (fakePollMode == 5 && "debugScope".equals(key)) FAKE_SYS.loader.hub.visible = Map.of("intel-arc-fix", new FakeHost());
            return switch (key) {
                case "enabled", "intelOnly", "corpseNpeFix", "frameStreamSync", "shadowBarriers",
                     "carLampBarriers", "skyCloudBarriers", "worldBarriers", "postBarriers",
                     "computeBarriers", "disableFrameBetween", "epipolarFix", "tessellationFix",
                     "modelSkinFix" -> Boolean.TRUE;
                case "suppressWarning", "debugLog", "dumpReport", "frameStreamPutBarrier" -> Boolean.FALSE;
                case "ringSizeMiB" -> fakeRingSize;
                case "alchemistIndirectMode" -> fakePollMode == 3 ? "direct" : "dedicated_bo";
                case "alchemistVehicleShader" -> "early_z";
                case "debugIntervalSec" -> 15.0;
                case "debugScope" -> "all";
                default -> null;
            };
        }
    }

    static final class FakeHub {
        volatile Map<String, Object> visible = Map.of("intel-arc-fix", new FakeHost());
    }

    static final class FakeLoader {
        final FakeHub hub = new FakeHub();
        FakeHub settings() { return hub; }
    }

    static final class FakeSys {
        final FakeLoader loader = new FakeLoader();
    }

    private static final FakeSys FAKE_SYS = new FakeSys();

    public static Object fakeCurrent() {
        return FAKE_SYS;
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void expect(String expected, String actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    private static void testBuildSha() {
        expect("1.1.7 \u00b7 5094c574ec90",
                ArcBridge.buildSha(ArcDiagnostics.VERSION, "5094c574ec906308dfdad8fbba67c63ba7dbbb2364f1647093fa43772082c485"));
        expect("1.1.7 \u00b7 unavailable", ArcBridge.buildSha(ArcDiagnostics.VERSION, ArcBuildInfo.UNKNOWN));
        expect("1.1.7 \u00b7 unavailable", ArcBridge.buildSha(ArcDiagnostics.VERSION, null));
        expect("1.1.7 \u00b7 unavailable", ArcBridge.buildSha(ArcDiagnostics.VERSION, "short"));
    }

    private static void testPollAddonSettingsCme() throws Exception {
        Class<?> compatRuntime = Class.forName("viewpoint_arc017.ArcCompatibility$Runtime");
        Field runtimeCurrent = field(compatRuntime, "current");
        Field lookupDone = field(ArcBridge.class, "addonLookupDone");
        Field lookupFailed = field(ArcBridge.class, "addonLookupFailed");
        Field linked = field(ArcBridge.class, "addonLinked");
        Field nextPoll = field(ArcBridge.class, "nextAddonPollNs");
        Field pollFailures = field(ArcBridge.class, "addonPollFailures");
        Field mCurrent = field(ArcBridge.class, "mAddonCurrent");
        Field fLoader = field(ArcBridge.class, "fAddonLoader");
        Field mSettings = field(ArcBridge.class, "mLoaderSettings");
        Field fVisible = field(ArcBridge.class, "fSettingsVisible");
        Field mLuaValue = field(ArcBridge.class, "mHostLuaValue");
        Field diagInit = field(ArcBridge.class, "diagnosticsInitialized");
        Field lastDump = field(ArcBridge.class, "lastDumpFlag");

        Object prevStatus = runtimeCurrent.get(null);
        boolean prevDone = lookupDone.getBoolean(null);
        boolean prevFailed = lookupFailed.getBoolean(null);
        boolean prevLinked = linked.getBoolean(null);
        long prevNextPoll = nextPoll.getLong(null);
        int prevPollFailures = pollFailures.getInt(null);
        Object prevCurrent = mCurrent.get(null);
        Object prevLoader = fLoader.get(null);
        Object prevSettings = mSettings.get(null);
        Object prevVisible = fVisible.get(null);
        Object prevLuaValue = mLuaValue.get(null);
        boolean prevDiagInit = diagInit.getBoolean(null);
        boolean prevLastDump = lastDump.getBoolean(null);
        int prevFakePollMode = fakePollMode;
        int prevFakeLuaReads = fakeLuaReads;
        double prevFakeRingSize = fakeRingSize;
        boolean prevEnabled = ArcConfig.enabled;
        boolean prevIntelOnly = ArcConfig.intelOnly;
        boolean prevSuppressWarning = ArcConfig.suppressWarning;
        boolean prevCorpseNpeFix = ArcConfig.corpseNpeFix;
        boolean prevFrameStreamSync = ArcConfig.frameStreamSync;
        boolean prevPut = ArcConfig.frameStreamPutBarrier;
        var prevIndirect = ArcConfig.indirect;
        var prevShader = ArcConfig.vehicleShader;
        int prevRing = ArcConfig.ringSizeMiB;
        boolean prevShadowBarriers = ArcConfig.shadowBarriers;
        boolean prevCarLampBarriers = ArcConfig.carLampBarriers;
        boolean prevSkyCloudBarriers = ArcConfig.skyCloudBarriers;
        boolean prevWorldBarriers = ArcConfig.worldBarriers;
        boolean prevPostBarriers = ArcConfig.postBarriers;
        boolean prevComputeBarriers = ArcConfig.computeBarriers;
        boolean prevDisableFrameBetween = ArcConfig.disableFrameBetween;
        boolean prevEpipolarFix = ArcConfig.epipolarFix;
        boolean prevTessellationFix = ArcConfig.tessellationFix;
        boolean prevModelSkinFix = ArcConfig.modelSkinFix;
        boolean prevDebugLog = ArcConfig.debugLog;
        String prevDebugScope = ArcConfig.debugScope;
        int prevDebugIntervalSec = ArcConfig.debugIntervalSec;
        try {
            runtimeCurrent.set(null, CANDIDATE_42_23_0172);
            lookupDone.setBoolean(null, true);
            lookupFailed.setBoolean(null, false);
            linked.setBoolean(null, false);
            pollFailures.setInt(null, 0);
            var lookup = MethodHandles.lookup();
            mCurrent.set(null, lookup.unreflect(PatchStatusSmoke.class.getMethod("fakeCurrent")));
            fLoader.set(null, lookup.unreflectGetter(field(FakeSys.class, "loader")));
            mSettings.set(null, lookup.unreflect(FakeLoader.class.getDeclaredMethod("settings")));
            fVisible.set(null, lookup.unreflectGetter(field(FakeHub.class, "visible")));
            mLuaValue.set(null, lookup.unreflect(FakeHost.class.getMethod("luaValue", String.class))
                    .asType(MethodType.methodType(Object.class, Object.class, String.class)));

            // 1. Mid-poll ConcurrentModificationException on ringSizeMiB must leave earlier settings and addonLinked untouched.
            ArcConfig.enabled = false;
            ArcConfig.suppressWarning = true;
            ArcConfig.frameStreamSync = false;
            ArcConfig.ringSizeMiB = 256;
            fakePollMode = 1;
            fakeRingSize = 320.0;
            nextPoll.setLong(null, 0L);
            ArcBridge.pollAddonSettings();
            if (lookupFailed.getBoolean(null)) throw new AssertionError("CME permanently disabled Direct AddonSystem sync");
            if (ArcBridge.addonSyncOk()) throw new AssertionError("CME must not mark addonLinked=true");
            if (ArcConfig.enabled || !ArcConfig.suppressWarning || ArcConfig.frameStreamSync || ArcConfig.ringSizeMiB != 256
                    || ArcConfig.frameStreamPutBarrier != prevPut || !ArcConfig.alchemistIndirectMode().equals("direct")) {
                throw new AssertionError("Mid-poll CME partially mutated ArcConfig");
            }

            // 2. Subsequent poll succeeds via SettingsHub.visible -> HostSettings.luaValue and applies all settings atomically.
            ArcBridge.setAlchemistIndirectMode("stock");
            fakePollMode = 0;
            nextPoll.setLong(null, 0L);
            ArcBridge.pollAddonSettings();
            if (lookupFailed.getBoolean(null) || !ArcBridge.addonSyncOk()
                    || !ArcConfig.enabled || ArcConfig.suppressWarning
                    || !ArcConfig.frameStreamSync || ArcConfig.ringSizeMiB != 320 || ArcConfig.frameStreamPutBarrier
                    || !ArcConfig.alchemistIndirectMode().equals("direct") || !ArcConfig.vehicleShader.mode().equals("early_z")) {
                throw new AssertionError("Direct AddonSystem sync failed to recover after CME");
            }

            // 3. Transient non-CME failures clear addonLinked, escalate exact backoff up to 30s cap, and do NOT disable lookup.
            fakePollMode = 2;
            long[] expectedBackoffs = {
                1_000_000_000L, 2_000_000_000L, 4_000_000_000L,
                8_000_000_000L, 16_000_000_000L, 30_000_000_000L, 30_000_000_000L
            };
            int[] expectedFailures = {1, 2, 3, 4, 5, 6, 6};
            for (int step = 0; step < expectedBackoffs.length; step++) {
                nextPoll.setLong(null, 0L);
                long before = System.nanoTime();
                ArcBridge.pollAddonSettings();
                long after = System.nanoTime();
                long scheduled = nextPoll.getLong(null);
                if (ArcBridge.addonSyncOk()) throw new AssertionError("Transient poll error left addonLinked=true at step " + step);
                if (lookupFailed.getBoolean(null)) throw new AssertionError("Transient poll error permanently disabled lookup at step " + step);
                if (pollFailures.getInt(null) != expectedFailures[step]) {
                    throw new AssertionError("Unexpected failure count at step " + step + ": " + pollFailures.getInt(null));
                }
                if (scheduled < before + expectedBackoffs[step] || scheduled > after + expectedBackoffs[step]) {
                    throw new AssertionError("Unexpected backoff at step " + step + ": " + (scheduled - before));
                }
            }

            // 4. Polling during backoff window is skipped cleanly.
            int readsDuringBackoff = fakeLuaReads;
            fakePollMode = 0;
            fakeRingSize = 384.0;
            ArcBridge.pollAddonSettings();
            if (fakeLuaReads != readsDuringBackoff) throw new AssertionError("Poll ran before backoff elapsed");
            if (ArcBridge.addonSyncOk()) throw new AssertionError("addonLinked flipped during backoff");
            if (pollFailures.getInt(null) != 6) throw new AssertionError("Failure count changed during backoff skip");

            // 5. Once backoff elapses, poll recovers cleanly, resets failure count and restores 250ms poll cadence.
            nextPoll.setLong(null, System.nanoTime() - 1L);
            long beforeRecover = System.nanoTime();
            ArcBridge.pollAddonSettings();
            long afterRecover = System.nanoTime();
            long recoveredNext = nextPoll.getLong(null);
            if (!ArcBridge.addonSyncOk() || lookupFailed.getBoolean(null) || ArcConfig.ringSizeMiB != 384
                    || pollFailures.getInt(null) != 0) {
                throw new AssertionError("Direct AddonSystem sync failed to recover after transient error");
            }
            if (recoveredNext < beforeRecover + 250_000_000L || recoveredNext > afterRecover + 250_000_000L) {
                throw new AssertionError("Recovery did not restore normal poll interval: " + (recoveredNext - beforeRecover));
            }
            // A main-thread change between reading the choice and committing the poll must win.
            fakePollMode = 3;
            nextPoll.setLong(null, 0L);
            ArcBridge.pollAddonSettings();
            expect("stock", ArcConfig.alchemistIndirectMode());
            for (int race : List.of(4, 5)) {
                fakePollMode = race;
                ArcBridge.setGeneral(race == 4, true, false, true);
                ArcConfig.ringSizeMiB = 128;
                nextPoll.setLong(null, 0L);
                ArcBridge.pollAddonSettings();
                if (ArcConfig.enabled || ArcConfig.ringSizeMiB != 128) throw new AssertionError("obsolete settings poll: " + race);
            }
        } finally {
            runtimeCurrent.set(null, prevStatus);
            lookupDone.setBoolean(null, prevDone);
            lookupFailed.setBoolean(null, prevFailed);
            linked.setBoolean(null, prevLinked);
            nextPoll.setLong(null, prevNextPoll);
            pollFailures.setInt(null, prevPollFailures);
            mCurrent.set(null, prevCurrent);
            fLoader.set(null, prevLoader);
            mSettings.set(null, prevSettings);
            fVisible.set(null, prevVisible);
            mLuaValue.set(null, prevLuaValue);
            diagInit.setBoolean(null, prevDiagInit);
            lastDump.setBoolean(null, prevLastDump);
            fakePollMode = prevFakePollMode;
            fakeLuaReads = prevFakeLuaReads;
            fakeRingSize = prevFakeRingSize;
            ArcConfig.enabled = prevEnabled;
            ArcConfig.intelOnly = prevIntelOnly;
            ArcConfig.suppressWarning = prevSuppressWarning;
            ArcConfig.corpseNpeFix = prevCorpseNpeFix;
            ArcConfig.frameStreamSync = prevFrameStreamSync;
            ArcConfig.frameStreamPutBarrier = prevPut;
            ArcConfig.indirect = prevIndirect;
            ArcConfig.vehicleShader = prevShader;
            ArcConfig.ringSizeMiB = prevRing;
            ArcConfig.shadowBarriers = prevShadowBarriers;
            ArcConfig.carLampBarriers = prevCarLampBarriers;
            ArcConfig.skyCloudBarriers = prevSkyCloudBarriers;
            ArcConfig.worldBarriers = prevWorldBarriers;
            ArcConfig.postBarriers = prevPostBarriers;
            ArcConfig.computeBarriers = prevComputeBarriers;
            ArcConfig.disableFrameBetween = prevDisableFrameBetween;
            ArcConfig.epipolarFix = prevEpipolarFix;
            ArcConfig.tessellationFix = prevTessellationFix;
            ArcConfig.modelSkinFix = prevModelSkinFix;
            ArcConfig.debugLog = prevDebugLog;
            ArcConfig.debugScope = prevDebugScope;
            ArcConfig.debugIntervalSec = prevDebugIntervalSec;
        }
    }

    private static void testToastExitResetsBaselineWhileViewEnabled() throws Exception {
        Field hitsBeforeView = field(ArcBridge.class, "hitsBeforeView");
        Field toastWasIn3D = field(Patch_ArcFrameToast.class, "wasIn3D");
        Field toastPending = field(Patch_ArcFrameToast.class, "pending");
        Field toastEnteredAt = field(Patch_ArcFrameToast.class, "enteredAt");
        Field toastNextRead = field(Patch_ArcFrameToast.class, "nextRead");
        Field toastUntil = field(Patch_ArcFrameToast.class, "until");
        Field toastText = field(Patch_ArcFrameToast.class, "text");
        Field toastRed = field(Patch_ArcFrameToast.class, "red");
        Field toastGreen = field(Patch_ArcFrameToast.class, "green");
        Field toastBlue = field(Patch_ArcFrameToast.class, "blue");
        Field telemetryWasIn3D = field(GpuTelemetry.class, "wasIn3D");
        Field telemetryCheckedAt = field(GpuTelemetry.class, "checkedAt");
        Field telemetryStatusRequestedAt = field(GpuTelemetry.class, "statusRequestedAt");
        Field telemetryConflicts = field(GpuTelemetry.class, "conflicts");

        boolean prevEnabled = ArcConfig.enabled;
        boolean prevIntelOnly = ArcConfig.intelOnly;
        boolean prevFrameStreamSync = ArcConfig.frameStreamSync;
        long prevHitsBeforeView = hitsBeforeView.getLong(null);
        boolean prevToastWasIn3D = toastWasIn3D.getBoolean(null);
        boolean prevToastPending = toastPending.getBoolean(null);
        long prevToastEnteredAt = toastEnteredAt.getLong(null);
        long prevToastNextRead = toastNextRead.getLong(null);
        long prevToastUntil = toastUntil.getLong(null);
        Object prevToastText = toastText.get(null);
        double prevToastRed = toastRed.getDouble(null);
        double prevToastGreen = toastGreen.getDouble(null);
        double prevToastBlue = toastBlue.getDouble(null);
        boolean prevTelemetryWasIn3D = telemetryWasIn3D.getBoolean(null);
        long prevTelemetryCheckedAt = telemetryCheckedAt.getLong(null);
        long prevTelemetryStatusRequestedAt = telemetryStatusRequestedAt.getLong(null);
        Object prevTelemetryConflicts = telemetryConflicts.get(null);
        try {
            ArcConfig.enabled = true;
            ArcConfig.intelOnly = true;
            ArcConfig.frameStreamSync = true;
            var supported = CANDIDATE_42_23_0172;
            ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
            telemetryConflicts.set(null, "");
            telemetryCheckedAt.setLong(null, System.nanoTime());
            telemetryWasIn3D.setBoolean(null, true);
            Patch_ArcFrameToast.update(1000L, true, true, () -> ArcBridge.status(supported, true, B, true, false, ""));
            expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", ArcBridge.status(supported, true, B, true, false, ""));
            // Leaving 3D while View.enabled is still true (player == null) must reset both hook baseline and conflict tracking.
            Patch_ArcFrameToast.update(1500L, false, true, () -> ArcBridge.status(supported, true, B, true, false, ""));
            expect("WAITING 3D \u00b7 no hook yet", ArcBridge.status(supported, true, B, true, false, ""));
            if (GpuTelemetry.conflictNames(true) != null) {
                throw new AssertionError("Leaving 3D via toast did not reset conflict tracking");
            }
            ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
            expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", ArcBridge.status(supported, true, B, true, false, ""));
        } finally {
            ArcConfig.enabled = prevEnabled;
            ArcConfig.intelOnly = prevIntelOnly;
            ArcConfig.frameStreamSync = prevFrameStreamSync;
            hitsBeforeView.setLong(null, prevHitsBeforeView);
            toastWasIn3D.setBoolean(null, prevToastWasIn3D);
            toastPending.setBoolean(null, prevToastPending);
            toastEnteredAt.setLong(null, prevToastEnteredAt);
            toastNextRead.setLong(null, prevToastNextRead);
            toastUntil.setLong(null, prevToastUntil);
            toastText.set(null, prevToastText);
            toastRed.setDouble(null, prevToastRed);
            toastGreen.setDouble(null, prevToastGreen);
            toastBlue.setDouble(null, prevToastBlue);
            telemetryWasIn3D.setBoolean(null, prevTelemetryWasIn3D);
            telemetryCheckedAt.setLong(null, prevTelemetryCheckedAt);
            telemetryStatusRequestedAt.setLong(null, prevTelemetryStatusRequestedAt);
            telemetryConflicts.set(null, prevTelemetryConflicts);
        }
    }

    private static void testCaptureCompleteness() {
        FrameSnapshot complete = new FrameSnapshot(System.nanoTime());
        complete.totals = ArcDiagnostics.snapshotHits();
        complete.missing(null);
        complete.missing("");
        complete.missing("   ");
        if (complete.problem != null || !complete.partialReasons().isEmpty()) {
            throw new AssertionError("Blank reasons must not mark snapshot partial");
        }
        var okOut = new StringWriter();
        FrameSnapshot.print(new PrintWriter(okOut), complete, "paired frame");
        String okText = okOut.toString();
        if (!okText.contains("[Capture Completeness]") || !okText.contains("status=complete partialReasons=none")) {
            throw new AssertionError("Missing complete section: " + okText);
        }

        FrameSnapshot partial = new FrameSnapshot(System.nanoTime());
        partial.totals = ArcDiagnostics.snapshotHits();
        partial.missing("surface arrays");
        partial.missing("fence hook not observed");
        partial.missing("surface arrays");
        partial.missing("GL restoration unverified");
        partial.missing("fence hook not observed");
        List<String> expected = List.of("surface arrays", "fence hook not observed", "GL restoration unverified");
        if (!expected.equals(partial.partialReasons())) {
            throw new AssertionError("Unexpected partial reasons: " + partial.partialReasons());
        }
        expect("surface arrays; fence hook not observed; GL restoration unverified", partial.problem);
        var out = new StringWriter();
        FrameSnapshot.print(new PrintWriter(out), partial, partial.problem);
        String text = out.toString();
        int idx = text.indexOf("[Capture Completeness]");
        if (idx < 0) throw new AssertionError("Missing [Capture Completeness]");
        String section = text.substring(idx);
        if (!section.contains("status=partial count=3")) throw new AssertionError(section);
        for (String reason : expected) {
            String line = "  - " + reason;
            int first = section.indexOf(line);
            if (first < 0 || section.indexOf(line, first + 1) >= 0) {
                throw new AssertionError("Expected exactly one entry for " + reason + ":\n" + section);
            }
        }
    }

    private static void warningAndTiming() throws Exception {
        var current = field(Class.forName("viewpoint_arc017.ArcCompatibility$Runtime"), "current");
        current.set(null, CANDIDATE_42_23_0172);
        Field adapter = field(ArcGpu.class, "adapter"), probed = field(ArcGpu.class, "probed");
        ArcConfig.suppressWarning = true;
        adapter.set(null, B);
        probed.setBoolean(null, false);
        Patch_UnsupportedGraphics.exit("Viewpoint does not support Intel Arc graphics cards.");
        if (ArcDiagnostics.count(ArcDiagnostics.P_UNSUPPORTED_GPU) != 0) throw new AssertionError("unprobed warning");
        for (String name : List.of("Arc A750", "Arc A770", "Arc B999", "Arc Graphics", "Arc B390", "Arc B570", "Arc B580", "Arc 140V")) {
            adapter.set(null, ArcGpu.identify("Intel", name));
            probed.setBoolean(null, true);
            long before = ArcDiagnostics.count(ArcDiagnostics.P_UNSUPPORTED_GPU);
            Patch_UnsupportedGraphics.exit("Viewpoint does not support Intel Arc graphics cards.");
            Patch_UnsupportedGraphics.exit("Viewpoint does not support the graphics of macOS.");
            boolean hide = List.of("Arc B570", "Arc B580").contains(name);
            if (ArcDiagnostics.count(ArcDiagnostics.P_UNSUPPORTED_GPU) != before + (hide ? 1 : 0))
                throw new AssertionError("warning gate: " + name);
        }
        ArcConfig.suppressWarning = false;
        long before = ArcDiagnostics.count(ArcDiagnostics.P_UNSUPPORTED_GPU);
        Patch_UnsupportedGraphics.exit("Viewpoint does not support Intel Arc graphics cards.");
        if (ArcDiagnostics.count(ArcDiagnostics.P_UNSUPPORTED_GPU) != before) throw new AssertionError("opt-in warning");
        var stamp = field(ArcDiagnostics.class, "phaseStartedNs");
        ArcConfig.debugLog = true;
        ArcDiagnostics.phase("debug");
        if (stamp.getLong(null) == 0) throw new AssertionError("debug timing");
        ArcConfig.debugLog = false;
        ArcDiagnostics.phase("idle");
        if (stamp.getLong(null) != 0) throw new AssertionError("stale phase timing");
        Capture.captureArmed = true;
        ArcDiagnostics.phase("capture");
        Capture.captureArmed = false;
        if (stamp.getLong(null) == 0) throw new AssertionError("capture timing");
    }

    private static void frameBetween() throws Exception {
        field(ArcGpu.class, "adapter").set(null, B);
        field(ArcGpu.class, "probed").setBoolean(null, true);
        var safe = field(ArcConfig.class, "safeAtBoot");
        safe.setBoolean(null, true);
        ArcBridge.setDisableFrameBetween(false);
        ArcBridge.setGeneral(false, true, false, true);
        if (ArcConfig.arcSafe() || ArcConfig.frameBetweenBlocked()) throw new AssertionError("disabled ArcSafe");
        ArcBridge.setGeneral(true, true, false, true);
        if (!ArcConfig.arcSafe() || !ArcConfig.frameBetweenBlocked()) throw new AssertionError("lost boot ArcSafe");
        safe.setBoolean(null, false);
        ArcBridge.setDisableFrameBetween(false);
        if (ArcConfig.frameBetweenBlocked()) throw new AssertionError("disabled FrameBetween guard");
        ArcBridge.setDisableFrameBetween(true);
        if (!ArcConfig.frameBetweenBlocked()) throw new AssertionError("Arc guard");
        field(ArcGpu.class, "adapter").set(null, OTHER);
        ArcBridge.setGeneral(true, true, false, true);
        if (ArcConfig.frameBetweenBlocked()) throw new AssertionError("non-Arc guard");
        ArcBridge.setGeneral(true, false, false, true);
        if (!ArcConfig.frameBetweenBlocked()) throw new AssertionError("intelOnly override");
        ArcBridge.setGeneral(false, false, false, true);
        if (ArcConfig.frameBetweenBlocked()) throw new AssertionError("disabled guard");
        System.out.println("PASS: ArcSafe boot gate, enabled, intelOnly and FrameBetween settings");
    }

    private static void sharedCounters() throws InterruptedException {
        int[] ids = {ArcDiagnostics.P_SHADER_EPIPOLAR, ArcDiagnostics.P_BAKED_POSES_SKINNED,
                ArcDiagnostics.P_CORPSE_NPE, ArcDiagnostics.P_FRAME_BETWEEN_FRAME, ArcDiagnostics.P_FRAME_BETWEEN_TAKEN};
        Runnable record = () -> {
            for (int i = 0; i < 10_000; i++) for (int id : ids) ArcDiagnostics.hit(id);
        };
        Thread other = Thread.ofPlatform().start(record);
        record.run();
        other.join();
        for (int id : ids) if (ArcDiagnostics.count(id) != 20_000) throw new AssertionError(ArcDiagnostics.NAMES[id]);
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("arcframe.allowNonWindowsGl", "true");
        ArcConfig.enabled = true;
        ArcConfig.intelOnly = true;
        ArcConfig.frameStreamSync = true;
        var supported = CANDIDATE_42_23_0172;
        expect("INACTIVE \u00b7 PZ version unsupported", ArcBridge.status(GAME_UNSUPPORTED, false, null, false, false, null));
        expect("INACTIVE \u00b7 PZ version unavailable", ArcBridge.status(VERSION_UNAVAILABLE, false, null, false, false, null));
        expect("INACTIVE \u00b7 Viewpoint SHA mismatch", ArcBridge.status(VIEWPOINT_UNSUPPORTED, false, null, false, false, null));
        expect("INACTIVE \u00b7 Viewpoint SHA unavailable", ArcBridge.status(ArcCompatibility.check(42, 23, 0, ArcBuildInfo.UNKNOWN), false, null, false, false, null));
        expect("WAITING 3D", ArcBridge.status(supported, false, null, false, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_WRITE);
        expect("WAITING 3D \u00b7 no hook yet", ArcBridge.status(supported, true, A, true, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_FRAMESTREAM_PUT);
        expect("WAITING 3D \u00b7 GPU probe", ArcBridge.status(supported, true, null, true, false, ""));
        expect("WAITING 3D \u00b7 GPU probe", ArcBridge.status(supported, true, UNKNOWN, true, false, ""));
        expect("WAITING 3D \u00b7 FrameStream layout", ArcBridge.status(supported, true, A, false, false, ""));
        expect("EXPERIMENTAL \u00b7 A750 \u00b7 Alchemist", ArcBridge.status(supported, true, A, true, false, null));
        expect("Not checked", ArcBridge.otherPatches(null));
        expect("None detected", ArcBridge.otherPatches(""));
        expect("WARNING: StreamFix", ArcBridge.otherPatches("StreamFix"));
        expect("WARNING: ArcPatch + StreamFix", ArcBridge.otherPatches("ArcPatch + StreamFix"));
        for (String code : new String[]{"A580", "A750", "A770"}) {
            var gpu = ArcGpu.identify("Intel", "Intel(R) Arc(TM) " + code + " Graphics");
            expect("EXPERIMENTAL \u00b7 " + code + " \u00b7 Alchemist", ArcBridge.status(supported, true, gpu, true, false, ""));
        }
        for (String code : new String[]{"A310", "A380", "A770M", "Pro A60"}) {
            var gpu = ArcGpu.identify("Intel", "Intel Arc " + code + " Graphics");
            expect("ACTIVE \u00b7 " + code + " \u00b7 Alchemist", ArcBridge.status(supported, true, gpu, true, false, ""));
        }
        expect("ACTIVE \u00b7 OK \u00b7 B390 \u00b7 Integrated Xe3", ArcBridge.status(supported, true, ArcGpu.identify("Intel", "Arc B390"), true, false, ""));
        for (String name : new String[]{"Intel(R) Arc(TM) Graphics", "Arc A780", "Arc A750 B580"}) {
            expect("ACTIVE \u00b7 Arc (series unknown)", ArcBridge.status(supported, true, ArcGpu.identify("Intel", name), true, false, ""));
        }
        expect("BYPASSED (GL) \u00b7 intelOnly: non-Arc", ArcBridge.status(supported, true, OTHER, true, false, "StreamFix"));
        ArcConfig.intelOnly = false;
        expect("ACTIVE \u00b7 Non-Arc", ArcBridge.status(supported, true, OTHER, true, false, ""));
        ArcConfig.intelOnly = true;
        expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", ArcBridge.status(supported, true, B, true, false, "ArcPatch + StreamFix"));
        expect("WAITING 3D", ArcBridge.status(supported, false, null, false, false, "StreamFix"));
        expect("WAITING 3D \u00b7 no hook yet", ArcBridge.status(supported, true, B, true, false, "ArcPatch + StreamFix"));
        ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
        expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", ArcBridge.status(supported, true, B, true, false, "ArcPatch + StreamFix"));
        expect("INACTIVE \u00b7 FrameStream layout failed", ArcBridge.status(supported, true, B, true, true, "StreamFix"));
        ArcConfig.enabled = false;
        expect("INACTIVE \u00b7 enabled=false", ArcBridge.status(supported, true, B, true, false, "ArcPatch"));
        ArcConfig.enabled = true;
        expect("WAITING 3D", ArcBridge.status(supported, false, B, true, false, ""));
        expect("WAITING 3D \u00b7 no hook yet", ArcBridge.status(supported, true, B, true, false, ""));
        ArcDiagnostics.hit(ArcDiagnostics.P_WORLD_FINISH);
        expect("ACTIVE \u00b7 OK \u00b7 B580 \u00b7 Battlemage", ArcBridge.status(supported, true, B, true, false, ""));
        int savedFailures = ArcConfig.failedGroups();
        Field baseline = field(ArcBridge.class, "hitsBeforeView");
        long savedBaseline = baseline.getLong(null);
        try {
            ArcConfig.disableGroup(ArcConfig.GRP_WORLD, new IllegalStateException("glMemoryBarrier"));
            expect("DEGRADED \u00b7 world barriers failed", ArcBridge.status(supported, true, B, true, false, ""));
            ArcConfig.disableGroup(ArcConfig.GRP_FRAMESTREAM, new IllegalStateException("glFenceSync"));
            expect("INACTIVE \u00b7 FrameStream failed", ArcBridge.status(supported, true, B, true, false, ""));
        } finally {
            field(ArcConfig.class, "failedGroups").setInt(null, savedFailures);
            baseline.setLong(null, savedBaseline);
        }
        ArcConfig.frameStreamSync = false;
        expect("BYPASSED \u00b7 FrameStream sync off", ArcBridge.status(supported, true, B, true, false, "StreamFix"));
        testBuildSha();
        testPollAddonSettingsCme();
        testToastExitResetsBaselineWhileViewEnabled();
        testCaptureCompleteness();
        warningAndTiming();
        sharedCounters();
        frameBetween();
        System.out.println("PASS: Patch status / Other patches separation, Build SHA, SettingsHub.visible sync + backoff recovery, Toast baseline reset, and Capture Completeness");
    }
}
