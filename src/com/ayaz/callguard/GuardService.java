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
import android.media.AudioDeviceInfo;
import android.os.Build;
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
    public static volatile boolean alive;
    public static volatile boolean sensorBusy;
    private static final String CHANNEL = "callguard_controls";
    private static final int NOTIFICATION = 100;

    private static final ExecutorService SENSOR_QUEUE = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private AudioManager audio;
    private SensorControl sensors;
    private boolean speakerEnabled;
    private boolean priorSpeaker;
    private boolean changedSpeaker;
    private boolean routeRequested;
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
        channel.setDescription("Active call controls and recovery");
        manager.createNotificationChannel(channel);
        startForeground(NOTIFICATION, notification());
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? CHECK : intent.getAction();
        if (START_SPEAKER.equals(action)) startSpeaker();
        else if (STOP_SPEAKER.equals(action)) stopSpeaker();
        else if (PAUSE.equals(action)) sensorJob(PAUSE);
        else if (RESTORE.equals(action)) sensorJob(RESTORE);
        else if (STOP_ALL.equals(action)) {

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
        routeRequested = false;
        changedSpeaker = false;
        speakerEnabled = true;
        prefs.edit().putBoolean("speakerEnabled", true).putString("speakerNote", "Ready for VoIP call").apply();

        if (Build.VERSION.SDK_INT < 31 && audio.getMode() != AudioManager.MODE_IN_CALL && !priorSpeaker) requestSpeaker();
        handler.removeCallbacks(speakerTick);
        handler.post(speakerTick);
    }

    private void requestSpeaker() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                for (AudioDeviceInfo device : audio.getAvailableCommunicationDevices()) {
                    if (device.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                        changedSpeaker = audio.setCommunicationDevice(device);
                        return;
                    }
                }
            } else {
                audio.setSpeakerphoneOn(true);
                changedSpeaker = true;
            }
        } catch (RuntimeException e) {
            prefs.edit().putString("speakerNote", "Speaker route unavailable").apply();
        }
    }

    private final Runnable speakerTick = new Runnable() {
        @Override public void run() {
            if (!speakerEnabled || destroyed) return;
            int mode = audio.getMode();
            if (mode == AudioManager.MODE_IN_CALL) {
                prefs.edit().putString("speakerNote", "SIM call: use the call screen").apply();
            } else if (mode == AudioManager.MODE_IN_COMMUNICATION) {
                if (!routeRequested) {
                    routeRequested = true;
                    if (!audio.isSpeakerphoneOn()) requestSpeaker();
                }
                prefs.edit().putString("speakerNote", audio.isSpeakerphoneOn() ? "Speaker active" : "Call app controls audio").apply();
            } else {
                if (Build.VERSION.SDK_INT >= 31 && changedSpeaker) {
                    try { audio.clearCommunicationDevice(); } catch (RuntimeException ignored) { }
                    changedSpeaker = false;
                }
                routeRequested = false;
                prefs.edit().putString("speakerNote", "Ready for VoIP call").apply();
            }
            handler.postDelayed(this, 1000);
        }
    };

    private void stopSpeaker() {
        speakerEnabled = false;
        handler.removeCallbacks(speakerTick);
        if (changedSpeaker && (Build.VERSION.SDK_INT >= 31 || audio.getMode() != AudioManager.MODE_IN_CALL)) {
            try {
                if (Build.VERSION.SDK_INT >= 31) audio.clearCommunicationDevice();
                else audio.setSpeakerphoneOn(priorSpeaker);
            } catch (RuntimeException ignored) { }
        }
        changedSpeaker = false;
        prefs.edit().putBoolean("speakerEnabled", false).putString("speakerNote", "Speaker off.").apply();
    }

    private void sensorJob(String operation) {
        if (PAUSE.equals(operation)) {
            int mode = audio.getMode();
            if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
                prefs.edit().putString("sensorNote", "End the call first.").apply();
                return;
            }
        }
        if (!sensors.permitted()) {
            if (prefs.getBoolean("sensorOwned", false) || prefs.getBoolean("sensorRestoreNeeded", false)) prefs.edit().putString("sensorNote", "Permission missing. Restore or restart.").apply();
            else prefs.edit().putString("sensorNote", "PC permission required.").apply();
            return;
        }
        pendingJobs++;
        sensorBusy = true;
        prefs.edit().putString("sensorNote", "Checking sensors…").apply();
        if (RESTORE.equals(operation)) prefs.edit().putBoolean("sensorWanted", false).apply();
        SENSOR_QUEUE.execute(() -> {
            String note;
            try {
                SensorState state;
                if (PAUSE.equals(operation)) {

                    int mode = audio.getMode();
                    if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) throw new Exception("End the call first.");
                    state = sensors.pause();
                    prefs.edit().putBoolean("sensorWanted", true).apply();
                } else if (RESTORE.equals(operation)) state = sensors.restore();
                else state = sensors.inspect();
                if (state.mode == SensorState.Mode.OUR_PAUSE) {
                    prefs.edit().putBoolean("sensorOwned", true).putBoolean("sensorRestoreNeeded", true).apply();
                    note = "All SensorService sensors paused.";
                } else if (state.mode == SensorState.Mode.NORMAL) {
                    prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorWanted", false).putBoolean("sensorRestoreNeeded", false).apply();
                    note = state.privacyEnabled ? "Sensors Off tile is on." : "Sensors normal.";
                } else {
                    prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorWanted", false).apply();
                    note = SensorControl.problem(state);
                }
            } catch (Exception e) { note = e.getMessage() == null ? "Command failed. Restore or restart." : e.getMessage(); }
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
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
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
