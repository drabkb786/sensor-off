package com.ayaz.callguard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;


public final class SensorControl {
    private static final int OUTPUT_LIMIT = 256 * 1024;
    private final Context context;

    public SensorControl(Context context) { this.context = context.getApplicationContext(); }

    public boolean permitted() {
        return context.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED;
    }

    public SensorState inspect() throws Exception {
        if (!permitted()) throw new Exception("PC permission required.");
        return SensorState.parse(run());
    }

    public SensorState pause() throws Exception {
        if (Build.VERSION.SDK_INT < 28 || Build.VERSION.SDK_INT > 37) throw new Exception("Sensor pause unavailable on this Android version.");
        SensorState before = inspect();
        if (before.privacyEnabled) throw new Exception("Turn off the system Sensors Off tile first.");
        if (before.mode == SensorState.Mode.OUR_PAUSE) return before;
        if (before.mode != SensorState.Mode.NORMAL) throw new Exception(problem(before));

        GuardService.prefs(context).edit().putBoolean("sensorRestoreNeeded", true).commit();
        run("restrict", SensorState.MARKER);
        SensorState after = inspect();
        if (after.mode != SensorState.Mode.OUR_PAUSE) {

            throw new Exception("Pause not verified. Restore or restart.");
        }
        return after;
    }

    public SensorState restore() throws Exception {
        SensorState before = inspect();
        if (before.mode == SensorState.Mode.NORMAL) {
            GuardService.prefs(context).edit().putBoolean("sensorRestoreNeeded", false).apply();
            return before;
        }
        if (before.mode != SensorState.Mode.OUR_PAUSE) throw new Exception(problem(before));
        run("enable");
        SensorState after = inspect();
        if (after.mode != SensorState.Mode.NORMAL) throw new Exception("Restore not verified. Restart phone.");
        GuardService.prefs(context).edit().putBoolean("sensorRestoreNeeded", false).apply();
        return after;
    }

    public static String problem(SensorState state) {
        if (state.mode == SensorState.Mode.DENIED) return "Firmware denied sensor access.";
        if (state.mode == SensorState.Mode.OTHER_MODE) return "Another tool owns the sensor restriction.";
        return "Sensor state unsupported or unverified.";
    }

    private String run(String... extra) throws Exception {
        ArrayList<String> command = new ArrayList<>(Arrays.asList("/system/bin/dumpsys", "-t", "4", "sensorservice"));
        command.addAll(Arrays.asList(extra));
        final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        final boolean[] failed = { false };
        Thread reader = new Thread(() -> {
            try (InputStream stream = process.getInputStream()) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = stream.read(buffer)) != -1) {
                    int remaining = OUTPUT_LIMIT - output.size();
                    if (remaining > 0) output.write(buffer, 0, Math.min(n, remaining));
                    if (remaining < n) failed[0] = true;
                }
            } catch (Exception e) { failed[0] = true; }
        }, "callguard-sensor-output");
        reader.setDaemon(true);
        reader.start();
        boolean finished = process.waitFor(6, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            reader.join(500);
            throw new Exception("Sensor command timed out. Restore or restart.");
        }
        reader.join(1000);
        if (reader.isAlive() || failed[0]) throw new Exception("Sensor response unavailable. Restore or restart.");
        String text = new String(output.toByteArray(), StandardCharsets.UTF_8);
        if (text.contains("Permission Denial") || text.contains("Permission denied")) {
            throw new Exception("Sensor permission denied.");
        }
        if (process.exitValue() != 0) throw new Exception("Firmware does not support this command.");
        return text;
    }
}
