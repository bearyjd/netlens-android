import android.system.Os;
import android.system.OsConstants;
import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Runs inside the emulated 16 KB machine; see run.sh. Prints one PASS or FAIL line per check. */
public class LoadCheck {
    private static final String APK_LIBS = "/work/app.apk!/lib/arm64-v8a/";
    private static final Pattern RECEIVED =
        Pattern.compile("\"sum_received\":\\s*\\{[^}]*?\"bytes\":\\s*(\\d+)");
    private static int failures = 0;

    private static void check(String name, boolean ok, String detail) {
        System.out.println((ok ? "PASS " : "FAIL ") + name + " :: " + detail);
        if (!ok) failures++;
    }

    /** The linker's error, or null when the library loaded. */
    private static String load(String path) {
        try {
            System.load(path);
            return null;
        } catch (Throwable t) {
            return t.toString();
        }
    }

    private static int openFds() {
        return new File("/proc/self/fd").list().length;
    }

    /** The app's own bridge. The release build removes NativeIperf.openFds, which nothing calls. */
    private static Method bridge(String name) throws Exception {
        for (Method m : Class.forName("com.ventouxlabs.netlens.core.iperf.NativeIperf").getDeclaredMethods()) {
            if (m.getName().equals(name)) {
                m.setAccessible(true);
                return m;
            }
        }
        throw new NoSuchMethodException(name);
    }

    public static void main(String[] args) throws Exception {
        long pageSize = Os.sysconf(OsConstants._SC_PAGESIZE);
        check("page size", pageSize == 16384, pageSize + " on " + Os.uname().release + " " + Os.uname().machine);

        String error = load("/work/libcontrol4k.so");
        check("4 KB-aligned control is refused", error != null && error.contains("dlopen failed"), String.valueOf(error));
        error = load("/work/libcontrol16k.so");
        check("16 KB-aligned control loads", error == null, String.valueOf(error));

        List<String> libs = new ArrayList<>();
        try (ZipFile apk = new ZipFile("/work/app.apk")) {
            for (ZipEntry entry : Collections.list(apk.entries())) {
                String name = entry.getName();
                if (name.startsWith("lib/arm64-v8a/") && name.endsWith(".so")) {
                    libs.add(name.substring(name.lastIndexOf('/') + 1));
                }
            }
        }
        for (String lib : libs) {
            error = load(APK_LIBS + lib);
            check(lib + " loads from the APK", error == null, String.valueOf(error));
        }

        Method run = bridge("run");
        Method cancel = bridge("cancel");
        int before = openFds();
        // Network handle 0 skips binding to a network: there is no netd here.
        for (boolean reverse : new boolean[] {false, true}) {
            String result = (String) run.invoke(null, "127.0.0.1", 5201, 3, reverse, 0L, 5000);
            String status = result.substring(0, result.indexOf('\n'));
            Matcher m = RECEIVED.matcher(result);
            long bytes = m.find() ? Long.parseLong(m.group(1)) : -1;
            check("iperf run, reverse=" + reverse, status.startsWith("0|0|") && bytes > 0,
                status + " received " + bytes + " bytes");
            Thread.sleep(500);
        }

        new Thread(() -> {
            try {
                Thread.sleep(3000);
                cancel.invoke(null);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
        long start = System.nanoTime();
        String result = (String) run.invoke(null, "127.0.0.1", 5201, 60, false, 0L, 5000);
        long ms = (System.nanoTime() - start) / 1_000_000;
        String status = result.substring(0, result.indexOf('\n'));
        check("cancel stops a 60 s run", ms < 30_000 && status.split("\\|")[1].equals("1"), status + " after " + ms + " ms");

        int after = openFds();
        check("no sockets left open", after <= before, before + " -> " + after);
        System.out.println(failures == 0 ? "RESULT ALL PASS" : "RESULT " + failures + " FAILED");
    }
}
