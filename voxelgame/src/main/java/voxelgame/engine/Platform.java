package voxelgame.engine;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/** Platform quirks. On macOS GLFW must run on the main thread, which needs -XstartOnFirstThread. */
public final class Platform {
    private Platform() {}

    public static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    /**
     * If running on macOS without -XstartOnFirstThread, relaunches the JVM with it and exits.
     * Returns normally when no relaunch is needed.
     */
    public static void ensureMainThreadOnMac(Class<?> mainClass, String[] args) {
        if (!isMac()) return;
        long pid = ProcessHandle.current().pid();
        if ("1".equals(System.getenv("JAVA_STARTED_ON_FIRST_THREAD_" + pid))) return;
        if (Boolean.getBoolean("voxelgame.relaunched")) return; // don't loop forever

        String java = ProcessHandle.current().info().command().orElse(null);
        if (java == null) {
            System.err.println("[Platform] Could not find java executable; run with -XstartOnFirstThread.");
            return;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(java);
        cmd.add("-XstartOnFirstThread");
        cmd.add("-Dvoxelgame.relaunched=true");
        cmd.addAll(ManagementFactory.getRuntimeMXBean().getInputArguments());
        cmd.add("-cp");
        cmd.add(System.getProperty("java.class.path"));
        cmd.add(mainClass.getName());
        cmd.addAll(List.of(args));
        try {
            System.err.println("[Platform] Relaunching with -XstartOnFirstThread");
            Process p = new ProcessBuilder(cmd).inheritIO().start();
            System.exit(p.waitFor());
        } catch (Exception e) {
            System.err.println("[Platform] Relaunch failed: " + e + ". Run with -XstartOnFirstThread.");
        }
    }
}
