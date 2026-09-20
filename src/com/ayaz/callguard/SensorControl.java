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

/** Fixed SensorService commands only. No shell strings, root or reflection. */
public final class SensorControl {
    private static final int OUTPUT_LIMIT = 256 * 1024;
    private final Context context;

    public SensorControl(Context context) { this.context = context.getApplicationContext(); }

    public boolean permitted() {
        return context.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED;
    }

    public SensorState inspect() throws Exception {
        if (!permitted()) throw new Exception("PC se DUMP permission abhi nahi mili.");
        return SensorState.parse(run());
    }

    public SensorState pause() throws Exception {
        if (Build.VERSION.SDK_INT != 29) throw new Exception("Sensor mode sirf Android 10 ke liye banaya gaya hai.");
        SensorState before = inspect();
        if (before.privacyEnabled) throw new Exception("Quick Settings ka Sensors Off button pehle OFF karo.");
        if (before.mode == SensorState.Mode.OUR_PAUSE) return before;
        if (before.mode != SensorState.Mode.NORMAL) throw new Exception(problem(before));
        // Keep a recovery notice if a command changes state but its verification times out.
        GuardService.prefs(context).edit().putBoolean("sensorRestoreNeeded", true).commit();
        run("restrict", SensorState.MARKER);
        SensorState after = inspect();
        if (after.mode != SensorState.Mode.OUR_PAUSE) {
            // Never silently report success or clear an unrelated restriction.
            throw new Exception("Pause verify nahi hua. Restore dabao; zarurat par phone restart karo.");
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
        if (after.mode != SensorState.Mode.NORMAL) throw new Exception("Restore verify nahi hua. Phone restart karo.");
        GuardService.prefs(context).edit().putBoolean("sensorRestoreNeeded", false).apply();
        return after;
    }

    public static String problem(SensorState state) {
        if (state.mode == SensorState.Mode.DENIED) return "ColorOS ne command deny ki. Permission command check karo.";
        if (state.mode == SensorState.Mode.OTHER_MODE) return "Sensor service kisi aur tool ke mode mein hai. Us tool se restore karo.";
        return "Is ColorOS build par sensor status verify nahi ho saka. Koi change nahi kiya.";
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
            throw new Exception("Sensor command timeout. Restore ya restart karo.");
        }
        reader.join(1000);
        if (reader.isAlive() || failed[0]) throw new Exception("Sensor response parhna mumkin nahi hua. Restore ya restart karo.");
        String text = new String(output.toByteArray(), StandardCharsets.UTF_8);
        if (text.contains("Permission Denial") || text.contains("Permission denied")) {
            throw new Exception("Command permission deny hui. PC setup command dobara check karo.");
        }
        if (process.exitValue() != 0) throw new Exception("Sensor command supported nahi, ya ColorOS ne block ki.");
        return text;
    }
}
