package com.kevin.aetherytealerts;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.util.List;
public class NotifyReceiver extends BroadcastReceiver {
    public void onReceive(Context c, Intent in) {
        String a = in.getAction();
        if ("SHOW".equals(a)) {
            Alerts.notifyNow(c, in.getIntExtra("id", 1),
                    in.getStringExtra("title"), in.getStringExtra("body"));
        } else if ("REFRESH".equals(a)) {
            final PendingResult pr = goAsync();
            final Context app = c.getApplicationContext();
            new Thread(new Runnable() {
                public void run() {
                    try {
                        List<Data.Item> items = Data.fetchAndCache(app);
                        Alerts.scheduleAll(app, items);
                    } finally { pr.finish(); }
                }
            }).start();
        }
    }
}
