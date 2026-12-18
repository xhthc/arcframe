package viewpoint_arc017;

import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Pdh;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinNT.HANDLEByReference;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.W32APIOptions;
import java.lang.reflect.Method;

/** PZ already ships JNA. No external tools, overlay or GL calls on the worker. */
final class WindowsGpu implements GpuTelemetry.Sampler {
    interface Counters extends Pdh {
        int PdhGetFormattedCounterArrayW(HANDLE counter, int format, IntByReference bytes, IntByReference count, Pointer data);
    }

    private final Counters pdh = Native.load("pdh", Counters.class, W32APIOptions.UNICODE_OPTIONS);
    private final long pid = ProcessHandle.current().pid();
    private final long luid;
    private final long total;
    private final String source;
    private final HANDLE query, cardMemory, gameMemory, engines;
    private boolean primed;
    private boolean closed;

    WindowsGpu() throws ReflectiveOperationException {
        if (Native.POINTER_SIZE != 8) throw new UnsupportedOperationException("64-bit Windows required");
        long gl = ArcGpu.luid();
        long id = gl, capacity = -1;
        boolean unified = false;
        // Reuse Viewpoint's DXGI adapter selection. It caches the adapter, so verify its identity.
        try {
            Method video = Class.forName("viewpoint.platform.WindowsMemory").getDeclaredMethod("video", long.class, String.class);
            video.setAccessible(true);
            Object info = video.invoke(null, gl, ArcGpu.renderer());
            if (info != null) {
                long dxgi = (long) field(info, "luid");
                if (gl != 0 ? gl == dxgi : ArcGpu.renderer().equalsIgnoreCase((String) field(info, "name"))) {
                    id = dxgi;
                    capacity = (long) field(info, "dedicatedMiB");
                    // Viewpoint's model list also flags unlisted discrete Arc Pro/mobile cards as integrated.
                    unified = capacity < 512 && (boolean) field(info, "unified");
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (gl == 0) throw e;
            System.out.println("[ArcFrame] DXGI capacity unavailable; using GL adapter ID: " + e);
        }
        if (id == 0) throw new IllegalStateException("No matching DXGI adapter or GL LUID");
        luid = id;
        total = unified ? -1 : capacity;
        source = "PDH / " + (gl == 0 ? "DXGI name, LUID" : "GL LUID") + " 0x" + Long.toHexString(luid)
                + (unified ? " (shared memory)" : "");
        HANDLEByReference handle = new HANDLEByReference();
        int status = pdh.PdhOpenQuery(null, null, handle);
        if (status != 0) throw new IllegalStateException("PdhOpenQuery: 0x" + Integer.toHexString(status));
        query = handle.getValue();
        try {
            String adapter = GpuTelemetry.adapter(luid);
            cardMemory = unified ? null : add("\\GPU Adapter Memory(" + adapter + ")\\Dedicated Usage");
            gameMemory = unified ? null : add("\\GPU Process Memory(pid_" + pid + "_" + adapter + ")\\Dedicated Usage");
            engines = add("\\GPU Engine(*)\\Utilization Percentage");
        } catch (RuntimeException | LinkageError e) {
            close();
            throw e;
        }
    }

    private static Object field(Object video, String key) throws ReflectiveOperationException {
        Method getter = video.getClass().getDeclaredMethod(key);
        getter.setAccessible(true);
        return getter.invoke(video);
    }

    private HANDLE add(String path) {
        HANDLEByReference value = new HANDLEByReference();
        int status = pdh.PdhAddEnglishCounter(query, path, null, value);
        if (status == 0) return value.getValue();
        System.out.println("[ArcFrame] PDH counter unavailable: " + path + " (0x" + Integer.toHexString(status) + ")");
        return null;
    }

    @Override
    public boolean sample() {
        int status = pdh.PdhCollectQueryData(query);
        if (status != 0) {
            primed = false;
            GpuTelemetry.publish(luid, "PDH error 0x" + Integer.toHexString(status), -1, total, -1, -1, -1);
            return false;
        }
        var usage = new GpuTelemetry.Engines(luid, pid);
        if (primed && engines != null) readEngines(usage);
        GpuTelemetry.publish(luid, source + (primed ? "" : " (sampling)"), memory(cardMemory), total, memory(gameMemory),
                usage.card(), usage.game());
        primed = true;
        return true;
    }

    private long memory(HANDLE counter) {
        if (counter == null) return -1;
        var raw = new Pdh.PDH_RAW_COUNTER();
        if (pdh.PdhGetRawCounterValue(counter, null, raw) != 0 || !valid(raw.CStatus) || raw.FirstValue < 0) return -1;
        return raw.FirstValue / 1048576L;
    }

    private static boolean valid(int status) {
        return status == 0 || status == 1; // PDH_CSTATUS_VALID_DATA / PDH_CSTATUS_NEW_DATA
    }

    private void readEngines(GpuTelemetry.Engines usage) {
        IntByReference bytes = new IntByReference(), count = new IntByReference();
        if (pdh.PdhGetFormattedCounterArrayW(engines, Pdh.PDH_FMT_DOUBLE, bytes, count, null) != Pdh.PDH_MORE_DATA) return;
        int size = bytes.getValue();
        if (size <= 0 || size > 16 * 1024 * 1024) return;
        try (Memory items = new Memory(size)) {
            if (pdh.PdhGetFormattedCounterArrayW(engines, Pdh.PDH_FMT_DOUBLE, bytes, count, items) != 0) return;
            // Win64 PDH_FMT_COUNTERVALUE_ITEM_W: LPWSTR, DWORD status + padding, double.
            if (count.getValue() > size / 24) return;
            for (int i = 0; i < count.getValue(); i++) {
                long offset = 24L * i;
                if (!valid(items.getInt(offset + 8))) continue;
                Pointer name = items.getPointer(offset);
                if (name != null) usage.add(name.getWideString(0), items.getDouble(offset + 16));
            }
        }
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (query != null) {
            try { pdh.PdhCloseQuery(query); } catch (RuntimeException | LinkageError ignored) {}
        }
    }
}
