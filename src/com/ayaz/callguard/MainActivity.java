package com.ayaz.callguard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity implements SensorEventListener {
    private static final int BG = 0xff0B1019, PANEL = 0xff141F2D, INK = 0xffF2F5F9;
    private static final int MUTED = 0xffA6B7C9, GREEN = 0xff38D9A0, EDGE = 0xff26364A;
    private static final String GRANT = "adb shell pm grant com.ayaz.callguard android.permission.DUMP";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private SensorManager manager;
    private Sensor proximity;
    private TextView status, speakerState, sensorState, reading;
    private Button speaker, sensors, restore, setup, test;
    private boolean testing, gotReading;
    private String pendingAction;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = GuardService.prefs(this);
        prefs.edit().putBoolean("resumeAfterBoot", false).apply();
        manager = getSystemService(SensorManager.class);
        proximity = manager == null ? null : manager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        LinearLayout root = column();
        root.setPadding(dp(20),dp(24),dp(20),dp(24));
        scroll.addView(root);
        setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                root.setPadding(dp(20)+bars.left,dp(24)+bars.top,dp(20)+bars.right,dp(24)+bars.bottom);
            } else {
                root.setPadding(dp(20),dp(24),dp(20),dp(24));
            }
            return insets;
        });
        scroll.requestApplyInsets();
        TextView title = text("Call Guard",32,INK,true);
        root.addView(title);
        root.addView(text("Android " + Build.VERSION.RELEASE + "  ·  Offline",13,MUTED,false));
        status = text("READY",16,GREEN,true);
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(12),dp(18),dp(12),dp(18));
        status.setBackground(shape(PANEL,18,EDGE));
        add(root,status,20);

        LinearLayout audio = card(root);
        audio.addView(text("Speaker",21,INK,true));
        speakerState = text("Off",14,MUTED,false);
        add(audio,speakerState,5);
        speaker = button(audio,"Enable speaker",true,v -> {
            boolean on = GuardService.alive && prefs.getBoolean("speakerEnabled",false);
            if(on) send(GuardService.STOP_SPEAKER); else startAction(GuardService.START_SPEAKER);
        });
        LinearLayout sensor = card(root);
        sensor.addView(text("Sensors",21,INK,true));
        sensorState = text("Checking",14,MUTED,false);
        add(sensor,sensorState,5);
        sensors = button(sensor,"Pause sensors",true,v -> {
            if (!new SensorControl(this).permitted()) { permissionDialog(); return; }
            new AlertDialog.Builder(this).setTitle("Pause all sensors?")
                .setMessage("Proximity, rotation, brightness and motion may stop. End calls first. Restore before uninstalling.")
                .setPositiveButton("Pause",(d,w) -> { stopTest(); startAction(GuardService.PAUSE); })
                .setNegativeButton("Cancel",null).show();
        });
        setup = button(sensor,"Set up permission",false,v -> permissionDialog());
        button(sensor,"Refresh status",false,v -> send(GuardService.CHECK));
        restore = button(root,"Restore all",false,v -> { stopTest(); send(GuardService.STOP_ALL); });
        LinearLayout diag = card(root);
        diag.addView(text("Proximity test",18,INK,true));
        reading = text(proximity == null ? "Not available" : "Not tested",14,MUTED,false);
        add(diag,reading,5);
        test = button(diag,"Test sensor",false,v -> { if(testing) stopTest(); else startTest(); });
        refresh();
    }
    private void permissionDialog() {
        new AlertDialog.Builder(this).setTitle("PC permission")
            .setMessage("Connect your phone to a trusted PC with USB debugging and run:\n\n"+GRANT+"\n\nSome firmware blocks this permission.")
            .setPositiveButton("Copy",(d,w) -> {
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("ADB command",GRANT));
                Toast.makeText(this,"Copied",Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Close",null).show();
    }
    private void startAction(String action) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingAction = action;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
            return;
        }
        send(action);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code == 7) {
            String action = pendingAction; pendingAction = null;
            if(action != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) send(action);
            else Toast.makeText(this,"Allow notifications for recovery controls.",Toast.LENGTH_LONG).show();
        }
    }
    private void send(String action) {
        try { GuardService.action(this,action); }
        catch(RuntimeException e) { Toast.makeText(this,"Control unavailable on this device.",Toast.LENGTH_LONG).show(); }
        handler.postDelayed(this::refresh,250);
    }
    private void refresh() {
        if(status == null) return;
        boolean on = GuardService.alive && prefs.getBoolean("speakerEnabled",false);
        boolean paused = prefs.getBoolean("sensorOwned",false);
        boolean uncertain = prefs.getBoolean("sensorRestoreNeeded",false) && !paused;
        boolean busy = GuardService.sensorBusy;
        boolean granted = new SensorControl(this).permitted();
        status.setText(busy ? "CHECKING" : uncertain ? "RESTORE REQUIRED" : paused ? "SENSORS PAUSED" : on ? "SPEAKER READY" : "READY");
        status.setTextColor(uncertain ? 0xffFBBF24 : GREEN);
        speaker.setText(on ? "Disable speaker" : "Enable speaker");
        speakerState.setText(on ? prefs.getString("speakerNote","Ready") : "Off");
        sensorState.setText(busy ? "Checking…" : paused ? "All sensors paused" : uncertain ? "Restore or restart" : granted ? prefs.getString("sensorNote","Permission granted") : "Permission required");
        setup.setVisibility(granted ? View.GONE : View.VISIBLE);
        sensors.setEnabled(!busy && !paused && !uncertain && Build.VERSION.SDK_INT <= 37);
        restore.setEnabled(!busy);
        test.setEnabled(proximity != null && !paused && !uncertain && !busy);
        test.setText(testing ? "Stop test" : "Test sensor");
    }
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this,700); }
    };
    private final Runnable timeout = () -> { if(!gotReading) reading.setText("No reading"); stopTest(); };
    private void startTest() {
        if(proximity == null || manager == null) return;
        gotReading=false; testing=true;
        reading.setText("Waiting…");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(!manager.registerListener(this,proximity,SensorManager.SENSOR_DELAY_NORMAL)) {
            reading.setText("Sensor unavailable"); stopTest(); return;
        }
        handler.postDelayed(timeout,10000);
        refresh();
    }
    private void stopTest() {
        if(manager != null) manager.unregisterListener(this);
        testing=false; handler.removeCallbacks(timeout);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(test != null) test.setText("Test sensor");
    }
    @Override public void onSensorChanged(SensorEvent event) {
        if(!testing || event.values.length == 0) return;
        gotReading=true;
        float value=event.values[0];
        reading.setText((value < Math.min(proximity.getMaximumRange(),5f) ? "NEAR" : "FAR") + "  ·  " + String.format(java.util.Locale.US,"%.1f cm",value));
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
    @Override protected void onResume() {
        super.onResume(); handler.removeCallbacks(tick); handler.post(tick);
        if(new SensorControl(this).permitted() && !GuardService.sensorBusy && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)) send(GuardService.CHECK);
    }
    @Override protected void onPause() { handler.removeCallbacks(tick); stopTest(); super.onPause(); }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private GradientDrawable shape(int color,int radius,int border) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); if(border!=0)d.setStroke(dp(1),border); return d;
    }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextColor(color); t.setTextSize(size); t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    private void add(LinearLayout parent,View child,int margin) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(margin); parent.addView(child,lp);
    }
    private LinearLayout card(LinearLayout root) {
        LinearLayout c=column(); c.setPadding(dp(18),dp(18),dp(18),dp(18)); c.setBackground(shape(PANEL,22,EDGE)); add(root,c,14); return c;
    }
    private Button button(LinearLayout parent,String label,boolean primary,View.OnClickListener listener) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(15); b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(primary?BG:INK); b.setMinHeight(dp(52)); b.setPadding(dp(12),dp(9),dp(12),dp(9));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),shape(primary?GREEN:0xff202E40,14,primary?0:EDGE),null));
        b.setOnClickListener(listener); add(parent,b,9); return b;
    }
}
