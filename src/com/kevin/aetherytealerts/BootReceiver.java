package com.kevin.aetherytealerts;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
public class BootReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent in) {
        Alerts.rescheduleSaved(c);
        Alerts.scheduleAll(c, Data.load(c));
    }
}
