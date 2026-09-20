package com.ayaz.callguard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

public final class MainActivity extends Activity implements SensorEventListener {
    private static final int INK = Color.rgb(28, 45, 37);
    private static final int MUTED = Color.rgb(85, 103, 94);
    private static final int GREEN = Color.rgb(23, 107, 82);
    private static final String GRANT = "adb shell pm grant com.ayaz.callguard android.permission.DUMP";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView status, speakerNote, sensorNote, permissionNote, diagnosticNote;
    private Button speakerButton, pauseButton, checkButton;
    private CheckBox bootCheckbox;
    private SensorManager sensorManager;
    private Sensor proximity;
    private boolean diagnosticActive, gotReading;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = GuardService.prefs(this);
        sensorManager = getSystemService(SensorManager.class);
        proximity = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(243, 246, 243));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(30));
        scroll.addView(root);
        setContentView(scroll);
        TextView eyebrow = text("CALL GUARD  /  TEST BUILD 1.0", 11, GREEN, true);
        root.addView(eyebrow);
        TextView title = text("Call ke waqt\nscreen ka control", 29, INK, true);
        title.setPadding(0, dp(12), 0, dp(8)); root.addView(title);
        root.addView(text("Ayaz ke OPPO A15 / Android 10 ke liye.\nPhone par result test karna baqi hai.", 14, MUTED, false));
        status = text("READY", 12, GREEN, true);
        status.setPadding(dp(14), dp(12), dp(14), dp(12));
        status.setBackground(background(Color.rgb(224, 237, 228), 14));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2); statusParams.setMargins(0, dp(20), 0, 0); root.addView(status, statusParams);

        LinearLayout speakerCard = card(root);
        speakerCard.addView(text("01  Speaker mode", 20, INK, true));
        speakerCard.addView(paragraph("WhatsApp call ke liye loudspeaker request karta hai. Awaaz sab ko sunai de sakti hai. App ya ColorOS isay override kar sakte hain."));
        speakerNote = paragraph("Call se pehle start karo. Is mode ke liye PC permission nahi chahiye."); speakerCard.addView(speakerNote);
        speakerButton = button(speakerCard, "Start speaker mode", true, v -> {
            stopDiagnostic();
            send(GuardService.alive && prefs.getBoolean("speakerEnabled", false) ? GuardService.STOP_SPEAKER : GuardService.START_SPEAKER);
        });

        LinearLayout sensorCard = card(root);
        sensorCard.addView(text("02  Sensor pause", 20, INK, true));
        sensorCard.addView(paragraph("Advanced option: proximity ke saath rotation, light aur doosre SensorService sensors bhi pause hote hain. Camera/mic ko mute karne ka command nahi chalata."));
        sensorCard.addView(paragraph("Yeh permanent proximity-only switch nahi hai. Call end hone ke baad pause lagao. Quick Settings ka Sensors Off OFF rakho."));
        permissionNote = text("Checking permission...", 13, GREEN, true); sensorCard.addView(permissionNote);
        button(sensorCard, "PC setup / copy command", false, v -> setupDialog());
        sensorNote = paragraph("PC se ek dafa DUMP permission deni hogi."); sensorCard.addView(sensorNote);
        pauseButton = button(sensorCard, "Pause sensors", true, v -> {
            if (!new SensorControl(this).permitted()) { setupDialog(); return; }
            new AlertDialog.Builder(this).setTitle("Sab SensorService sensors pause honge")
                    .setMessage("Proximity, auto-rotate, auto-brightness aur motion features ruk sakte hain. Pehle call end karo. Screen par phone ka response aur call audio test karo. Restore sensors se wapas normal hoga.")
                    .setPositiveButton("Pause", (dialog, which) -> { stopDiagnostic(); send(GuardService.PAUSE); })
                    .setNegativeButton("Cancel", null).show();
        });
        button(sensorCard, "Restore sensors", false, v -> { stopDiagnostic(); send(GuardService.RESTORE); });
        checkButton = button(sensorCard, "Refresh sensor status", false, v -> send(GuardService.CHECK));
        bootCheckbox = new CheckBox(this);
        bootCheckbox.setText("Restart ke baad sensor pause dobara lagao");
        bootCheckbox.setTextColor(INK); bootCheckbox.setTextSize(14);
        bootCheckbox.setChecked(prefs.getBoolean("resumeAfterBoot", false));
        bootCheckbox.setOnCheckedChangeListener((button, checked) -> prefs.edit().putBoolean("resumeAfterBoot", checked).apply());
        sensorCard.addView(bootCheckbox);
        sensorCard.addView(paragraph("Default OFF hai. ON karne par ColorOS mein auto-start allow karna par sakta hai. Yeh option sensor pause ke liye hai; speaker khud start nahi hoga."));

        LinearLayout testCard = card(root);
        testCard.addView(text("03  Proximity reading", 20, INK, true));
        diagnosticNote = paragraph("Diagnostic test only. Sensor pause OFF ho to phone ko table par rakh kar reading dekho."); testCard.addView(diagnosticNote);
        button(testCard, "Read sensor for 10 seconds", false, v -> startDiagnostic());

        button(root, "STOP + RESTORE ALL", true, v -> {
            stopDiagnostic(); bootCheckbox.setChecked(false); send(GuardService.STOP_ALL);
        });
        button(root, "Open app settings", false, v -> {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { Toast.makeText(this, "Settings > Apps > Call Guard kholo.", Toast.LENGTH_LONG).show(); }
        });
        TextView footer = paragraph("Offline app. Internet, microphone, camera, contacts ya Device Admin permission nahi mangti. DUMP permission system diagnostics tak access deti hai; app usay sirf sensor service ke liye use karti hai.\n\nUninstall se pehle Restore all dabao. Agar restore fail ho, restart-resume OFF karke phone restart karo.");
        root.addView(footer);
        refresh();
    }

    private void setupDialog() {
        new AlertDialog.Builder(this).setTitle("One-time PC permission")
                .setMessage("1. PC par Google Platform Tools kholo.\n2. Phone mein USB debugging ON karo.\n3. USB lagao aur apne PC ka prompt Allow karo.\n4. Yeh command chalao:\n\n" + GRANT + "\n\n5. App dobara kholo.\n\nYeh Device Admin ya root permission nahi hai. Agar ColorOS deny kare, error share karo.")
                .setPositiveButton("Copy command", (dialog, which) -> {
                    getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("PC permission", GRANT));
                    Toast.makeText(this, "Command copied", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Close", null).show();
    }

    private void send(String action) {
        try { GuardService.action(this, action); }
        catch (RuntimeException e) { Toast.makeText(this, "ColorOS ne service start nahi ki. App ki battery/background settings check karo.", Toast.LENGTH_LONG).show(); }
        handler.postDelayed(this::refresh, 200);
    }

    private final Runnable refreshTick = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this, 1000); }
    };

    private void refresh() {
        if (status == null) return;
        boolean speaker = GuardService.alive && prefs.getBoolean("speakerEnabled", false);
        boolean paused = prefs.getBoolean("sensorOwned", false);
        boolean permission = new SensorControl(this).permitted();
        boolean uncertain = !paused && prefs.getBoolean("sensorRestoreNeeded", false);
        status.setText(GuardService.sensorBusy ? "CHECKING SENSOR SERVICE..." : uncertain ? "SENSOR STATE UNVERIFIED - RESTORE OR RESTART" : paused ? "SENSOR PAUSE REPORTED - VERIFY CALL" : speaker ? "SPEAKER MODE READY" : "READY / CONTROLS OFF");
        speakerButton.setText(speaker ? "Stop speaker mode" : "Start speaker mode");
        speakerNote.setText(prefs.getString("speakerNote", "Call se pehle start karo. Is mode ke liye PC permission nahi chahiye."));
        sensorNote.setText(prefs.getString("sensorNote", "PC se ek dafa DUMP permission deni hogi."));
        permissionNote.setText(Build.VERSION.SDK_INT != 29 ? "Sensor pause: Android 10 required" : permission ? "PC permission: available" : "PC permission: required");
        pauseButton.setEnabled(!GuardService.sensorBusy && !paused && Build.VERSION.SDK_INT == 29);
        checkButton.setEnabled(!GuardService.sensorBusy);
        boolean resume = prefs.getBoolean("resumeAfterBoot", false);
        if (bootCheckbox.isChecked() != resume) bootCheckbox.setChecked(resume);
    }

    private void startDiagnostic() {
        if (prefs.getBoolean("sensorOwned", false) || GuardService.sensorBusy) {
            diagnosticNote.setText("Pehle Restore sensors karo; pause ke waqt reading nahi milti."); return;
        }
        stopDiagnostic();
        if (proximity == null) { diagnosticNote.setText("Android ne proximity sensor report nahi kiya."); return; }
        diagnosticActive = true; gotReading = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        diagnosticNote.setText("Reading ka intezar... Sensor: " + proximity.getName());
        boolean registered = sensorManager.registerListener(this, proximity, SensorManager.SENSOR_DELAY_NORMAL);
        if (!registered) { stopDiagnostic(); diagnosticNote.setText("Sensor listener allow nahi hua. Sensor pause / Sensors Off check karo."); return; }
        handler.postDelayed(diagnosticTimeout, 10000);
    }
    private final Runnable diagnosticTimeout = () -> {
        if (!gotReading) diagnosticNote.setText("10 seconds mein koi reading nahi mili. Is se akelay hardware fault confirm nahi hota.");
        stopDiagnostic();
    };

    private void stopDiagnostic() {
        if (sensorManager != null) sensorManager.unregisterListener(this);
        diagnosticActive = false;
        handler.removeCallbacks(diagnosticTimeout);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (!diagnosticActive || event.values.length == 0) return;
        gotReading = true;
        float distance = event.values[0], max = proximity.getMaximumRange();
        boolean near = distance < Math.min(max, 5f);
        diagnosticNote.setText(String.format(Locale.US, "%s / %.2f cm (max %.2f)\n%s", near ? "NEAR" : "FAR", distance, max,
                near ? "Phone table par aur sensor uncovered ho tab bhi NEAR rahe to obstruction ya fault ka shak hai." : "Ab upar sensor cover/uncover karke dekho reading badalti hai ya nahi."));
    }
    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
    @Override protected void onResume() {
        super.onResume(); handler.post(refreshTick);
        if (new SensorControl(this).permitted() && !GuardService.sensorBusy) send(GuardService.CHECK);
    }
    @Override protected void onPause() {
        handler.removeCallbacks(refreshTick); stopDiagnostic(); super.onPause();
    }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private GradientDrawable background(int color, int radius) {
        GradientDrawable result = new GradientDrawable(); result.setColor(color); result.setCornerRadius(dp(radius)); return result;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(3), 1f); return view;
    }
    private TextView paragraph(String value) {
        TextView view = text(value, 14, MUTED, false); view.setPadding(0, dp(10), 0, dp(8)); return view;
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout view = new LinearLayout(this); view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(18), dp(19), dp(18), dp(16)); view.setBackground(background(Color.WHITE, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(16), 0, 0); parent.addView(view, lp); return view;
    }
    private Button button(LinearLayout parent, String value, boolean solid, View.OnClickListener listener) {
        Button view = new Button(this); view.setText(value); view.setTextSize(14); view.setAllCaps(false);
        view.setMinHeight(dp(50)); view.setPadding(dp(10), dp(8), dp(10), dp(8));
        view.setTextColor(solid ? Color.WHITE : GREEN);
        view.setBackgroundTintList(ColorStateList.valueOf(solid ? GREEN : Color.rgb(232, 240, 234)));
        view.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, dp(7), 0, 0); parent.addView(view, lp); return view;
    }
}
