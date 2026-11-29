package com.local.projectorboost;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SharedPreferences sp = context.getSharedPreferences(BoostService.PREFS, Context.MODE_PRIVATE);
            boolean boostOn = sp.getBoolean(BoostService.KEY_ENABLED, false)
                    && sp.getInt(BoostService.KEY_GAIN_MB, 0) > 0;
            boolean eqOn = sp.getBoolean(BoostService.KEY_EQ_ENABLED, false);
            if (boostOn || eqOn) {
                Intent svc = new Intent(context, BoostService.class);
                context.startForegroundService(svc);
            }
        }
    }
}
