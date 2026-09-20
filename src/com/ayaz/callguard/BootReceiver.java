package com.ayaz.callguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SharedPreferences prefs = GuardService.prefs(context);
        // SensorService's restriction is in-memory and resets with a system restart.
        prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorRestoreNeeded", false).apply();
        if (prefs.getBoolean("resumeAfterBoot", false) && prefs.getBoolean("sensorWanted", false)
                && new SensorControl(context).permitted()) {
            GuardService.action(context, GuardService.BOOT_PAUSE);
        } else prefs.edit().putBoolean("sensorOwned", false).putBoolean("sensorWanted", false).apply();
    }
}
