package com.ayaz.callguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class GuardService extends Service {
    public static final String START_SPEAKER = "speaker_start";
    public static final String STOP_SPEAKER = "speaker_stop";
    public static final String PAUSE = "sensor_pause";
    public static final String RESTORE = "sensor_restore";
    public static final String CHECK = "sensor_check";
    public static final String STOP_ALL = "stop_all";
    public static final String BOOT_PAUSE = "boot_pause";
    public static volatile boolean alive;
    public static volatile boolean sensorBusy;
    private static final String CHANNEL = "callguard_controls";
    private static final int NOTIFICATION = 100;
    // A single process-wide queue serializes sensor changes, including service recreation.
    private static final ExecutorService SENSOR_QUEUE = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private AudioManager audio;
    private SensorControl sensors;
    private boolean speakerEnabled;
    private boolean priorSpeaker;
    private boolean changedSpeaker;
    private int speakerRequests;
    private int pendingJobs;
    private boolean destroyed;

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("callguard", Context.MODE_PRIVATE);
    }

    public static void action(Context context, String action) {
        context.startForegroundService(new Intent(context, GuardService.class).setAction(action));
    }

    @Override public void onCreate() {
        super.onCreate();
        alive = true;
        prefs = prefs(this);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        sensors = new SensorControl(this);
        prefs.edit().putBoolean("speakerEnabled", false).apply();
        NotificationManager manager = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Call Guard controls", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Speaker mode aur sensor restore ke controls");
        manager.createNotificationChannel(channel);
        startForeground(NOTIFICATION, notification());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? CHECK : intent.getAction();
        if (START_SPEAKER.equals(action)) startSpeaker();
        else if (STOP_SPEAKER.equals(action)) stopSpeaker();
        else if (PAUSE.equals(action) || BOOT_PAUSE.equals(action)) sensorJob(PAUSE);
        else if (RESTORE.equals(action)) sensorJob(RESTORE);
        else if (STOP_ALL.equals(action)) {
            // Prevent opt-in boot reapplication even if restoring is blocked.
            prefs.edit().putBoolean("sensorWanted", false).putBoolean("resumeAfterBoot", false).apply();
            stopSpeaker();
            sensorJob(RESTORE);
        } else if (CHECK.equals(action)) sensorJob(CHECK);
        settle();
        return START_NOT_STICKY;
    }

    private void startSpeaker() {
        if (speakerEnabled) return;
        priorSpeaker = audio.isSpeakerphoneOn();
        changedSpeaker = false;
        speakerRequests = 0;
        speakerEnabled = true;
        prefs.edit().putBoolean("speakerEnabled", true).putString("speakerNote", "Ready. Ab WhatsApp call lagao; awaaz loudspeaker par aa sakti hai.").apply();
        // Prime the route before a VoIP call, then watch for communication mode.
        if (audio.getMode() != AudioManager.MODE_IN_CALL && !priorSpeaker) requestSpeaker();
        handler.removeCallbacks(speakerTick);
        handler.post(speakerTick);
    }

    private void requestSpeaker() {
        try {
            audio.setSpeakerphoneOn(true);
            changedSpeaker = true;
            speakerRequests++;
        } catch (RuntimeException e) {
            prefs.edit().putString("speakerNote", "Speaker routing ColorOS ne allow nahi ki.").apply();
        }
    }

    private final Runnable speakerTick = new Runnable() {
        @Override public void run() {
            if (!speakerEnabled || destroyed) return;
            int mode = audio.getMode();
            if (mode == AudioManager.MODE_IN_CALL) {
                prefs.edit().putString("speakerNote", "SIM call ka speaker system control karta hai. Call screen se speaker select karo.").apply();
            } else if (mode == AudioManager.MODE_IN_COMMUNICATION) {
                if (!audio.isSpeakerphoneOn()) {
                    if (speakerRequests >= 20) {
                        stopSpeaker();
                        prefs.edit().putString("speakerNote", "Call app route baar baar badal rahi hai. Speaker mode rok diya; sensor mode test karo.").apply();
                        settle();
                        return;
                    }
                    requestSpeaker();
                    prefs.edit().putString("speakerNote", "Speaker request bheji. Call ki awaaz aur screen check karo.").apply();
                } else prefs.edit().putString("speakerNote", "Phone speaker ON report kar raha hai. Awaaz aur screen khud check karo.").apply();
            } else {
                speakerRequests = 0;
                prefs.edit().putString("speakerNote", "Ready. WhatsApp call ka intezar hai.").apply();
            }
            handler.postDelayed(this, 1000);
        }
    };

    private void stopSpeaker() {
        speakerEnabled = false;
        handler.removeCallbacks(speakerTick);
        if (changedSpeaker && audio.getMode() != AudioManager.MODE_IN_CALL) {
            try { audio.setSpeakerphoneOn(priorSpeaker); } catch (RuntimeException ignored) { }
        }
        changedSpeaker = false;
        prefs.edit().putBoolean("speakerEnabled", false).putString("speakerNote", "Speaker mode stopped.").apply();
    }

    private void sensorJob(String operation) {
        if (PAUSE.equals(operation)) {
            int mode = audio.getMode();
            if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
                prefs.edit().putString("sensorNote", "Pehle call end karo, phir sensor pause lagao.").apply();
                return;
            }
        }
        if (!sensors.permitted()) {
            if (prefs.getBoolean("sensorOwned", false) || prefs.getBoolean("sensorRestoreNeeded", false)) prefs.edit().putString("sensorNote", "Permission nahi hai. Restore ke liye PC command ya phone restart use karo.").apply();
            else prefs.edit().putString("sensorNote", "Sensor mode ke liye PC se DUMP permission chahiye.").apply();
            return;
        }
        pendingJobs++;
        sensorBusy = true;
        prefs.edit().putString("sensorNote", "Sensor service check ho rahi hai...").apply();
        if (RESTORE.equals(operation)) prefs.edit().putBoolean("sensorWanted", false).apply();
        SENSOR_QUEUE.execute(() -> {
            String note;
            try {
                SensorState state;
                if (PAUSE.equals(operation)) {
                    // Recheck immediately before mutating, after any queued operation.
                    int mode = audio.getMode();
                    if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) throw new Exception("Pehle call end karo, phir sensor pause lagao.");
                    state = sensors.pause();
                    prefs.edit().putBoolean("sensorWanted", true).apply();
                } else if (RESTORE.equals(operation)) state = sensors.restore();
                else state = sensors.inspect();
                if (state.mode == SensorState.Mode.OUR_PAUSE) {
                    prefs.edit().putBoolean("sensorOwned", true).putBoolean("sensorRestoreNeeded", true).apply();
                    note = "PAUSED: proximity, rotation aur light sensors. Ab call test karo. Yeh sirf proximity ka switch nahi hai.";
                } else if (state.mode == SensorState.Mode.NORMAL) {
                    prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorWanted", false).putBoolean("sensorRestoreNeeded", false).apply();
                    note = state.privacyEnabled ? "Sensor service NORMAL hai, lekin Sensors Off tile ON hai. Usay OFF karo." : "Sensor service NORMAL hai. Sensor pause off hai.";
                } else {
                    prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorWanted", false).apply();
                    note = SensorControl.problem(state);
                }
            } catch (Exception e) { note = e.getMessage() == null ? "Command fail hui. Restore ya restart use karo." : e.getMessage(); }
            prefs.edit().putString("sensorNote", note).apply();
            handler.post(() -> {
                pendingJobs--;
                sensorBusy = pendingJobs > 0;
                settle();
            });
        });
    }

    private Notification notification() {
        String text;
        if (prefs != null && prefs.getBoolean("sensorOwned", false)) text = "Sensors paused. Tap Restore all to bring them back.";
        else if (prefs != null && prefs.getBoolean("sensorRestoreNeeded", false)) text = "Sensor state unverified. Open app to restore or restart.";
        else if (speakerEnabled) text = "Speaker mode ready. Calls may play aloud.";
        else text = "Checking call controls...";
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, GuardService.class).setAction(STOP_ALL), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Call Guard").setContentText(text).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(new Notification.Action.Builder(null, "Restore all", stop).build()).build();
    }

    private void settle() {
        if (destroyed) return;
        if (speakerEnabled || pendingJobs > 0 || prefs.getBoolean("sensorOwned", false) || prefs.getBoolean("sensorRestoreNeeded", false)) {
            getSystemService(NotificationManager.class).notify(NOTIFICATION, notification());
        } else { stopForeground(true); stopSelf(); }
    }

    @Override public void onDestroy() {
        destroyed = true;
        alive = false;
        if (speakerEnabled) stopSpeaker();
        handler.removeCallbacks(speakerTick);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
