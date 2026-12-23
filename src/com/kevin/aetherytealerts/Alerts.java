package com.kevin.aetherytealerts;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Local notifications via AlarmManager (inexact, no exact-alarm permission). */
public class Alerts {
    static final String CHANNEL = "alerts";
    private static final String PREF = "aetheryte_alerts";

    public static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Event & maintenance alerts",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Event ending, maintenance and Fashion Report reminders");
            nm.createNotificationChannel(ch);
        }
    }

    public static void notifyNow(Context c, int id, String title, String body) {
        ensureChannel(c);
        Intent open = new Intent(c, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(c, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi).setAutoCancel(true).build();
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(id, n);
    }

    /** (Re)schedule all alerts from current data. Safe to call often. */
    public static boolean pref(Context c, String key) {
        return c.getSharedPreferences(PREF, 0).getBoolean("notify_" + key, true);
    }
    public static void setPref(Context c, String key, boolean v) {
        c.getSharedPreferences(PREF, 0).edit().putBoolean("notify_" + key, v).apply();
    }

    public static void scheduleAll(Context c, List<Data.Item> items) {
        ensureChannel(c);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        // Cancel previously armed alerts first, so unchecking actually silences them.
        try {
            JSONArray old = new JSONArray(c.getSharedPreferences(PREF, 0).getString("list", "[]"));
            for (int k = 0; k < old.length(); k++) {
                int oid = old.getJSONObject(k).optInt("id");
                Intent oi = new Intent(c, NotifyReceiver.class).setAction("SHOW");
                PendingIntent opi = PendingIntent.getBroadcast(c, oid, oi,
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (opi != null) { am.cancel(opi); opi.cancel(); }
            }
        } catch (Exception ignored) { }
        JSONArray saved = new JSONArray();
        int id = 1000;
        for (Data.Item i : items) {
            if ("event".equals(i.kind) && i.endMs > now && pref(c, "events")) {
                id = add(c, am, saved, id, i.endMs - 3 * 86400000L, "Event ending in 3 days",
                        i.title + " ends " + fmt(i.endMs) + ". Grab the rewards!");
                id = add(c, am, saved, id, i.endMs - 86400000L, "Event ending tomorrow",
                        i.title + " ends " + fmt(i.endMs) + " — last chance!");
            } else if ("maintenance".equals(i.kind) && i.startMs > now && pref(c, "maintenance")) {
                id = add(c, am, saved, id, i.startMs - 3600000L, "Maintenance in 1 hour",
                        i.title + " starts " + fmt(i.startMs) + ".");
                id = add(c, am, saved, id, i.startMs, "Maintenance starting now",
                        i.title + (i.endMs > 0 ? " until " + fmt(i.endMs) + "." : "."));
            }
        }
        // Fashion Report judging opens Friday 08:00 UTC
        long fri = nextUtcWeekday(Calendar.FRIDAY, 8);
        if (pref(c, "fashion")) id = add(c, am, saved, id, fri, "Fashion Report judging is open",
                "Present your outfit to Masked Rose for 60,000 MGP (80+ points).");
        // Daily background refresh ~09:40 local
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 9); cal.set(Calendar.MINUTE, 40);
        cal.set(Calendar.SECOND, 0);
        if (cal.getTimeInMillis() <= now) cal.add(Calendar.DAY_OF_YEAR, 1);
        Intent ri = new Intent(c, NotifyReceiver.class).setAction("REFRESH");
        PendingIntent rpi = PendingIntent.getBroadcast(c, 999, ri,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        arm(am, cal.getTimeInMillis(), rpi);
        c.getSharedPreferences(PREF, 0).edit().putString("list", saved.toString()).apply();
    }

    static void arm(AlarmManager am, long when, PendingIntent pi) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
        }
    }
    public static String armedSummary(Context c) {
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences(PREF, 0).getString("list", "[]"));
            if (a.length() == 0) return "No alerts armed yet — tap Refresh data.";
            StringBuilder sb = new StringBuilder();
            long now = System.currentTimeMillis();
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                long when = o.optLong("when");
                sb.append(when > now ? "• " : "• (passed) ")
                  .append(o.optString("title")).append(" — ").append(fmt(when)).append("\n");
            }
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            boolean exact = am != null && (android.os.Build.VERSION.SDK_INT < 31
                || am.canScheduleExactAlarms());
            sb.append(exact ? "Exact alarms: ON" :
                "Exact alarms: OFF — tap \"Allow exact alarms\" below so alerts fire on time.");
            return sb.toString().trim();
        } catch (Exception e) { return "Could not read armed alerts."; }
    }
    private static int add(Context c, AlarmManager am, JSONArray saved, int id, long when,
                           String title, String body) {
        if (when <= System.currentTimeMillis()) return id;
        Intent in = new Intent(c, NotifyReceiver.class).setAction("SHOW")
                .putExtra("id", id).putExtra("title", title).putExtra("body", body);
        PendingIntent pi = PendingIntent.getBroadcast(c, id, in,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        arm(am, when, pi);
        try {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("when", when); o.put("title", title); o.put("body", body);
            saved.put(o);
        } catch (Exception ignored) { }
        return id + 1;
    }

    /** Re-arm saved alerts after reboot. */
    public static void rescheduleSaved(Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREF, 0);
            JSONArray a = new JSONArray(p.getString("list", "[]"));
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            long now = System.currentTimeMillis();
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                long when = o.optLong("when");
                if (when <= now) continue;
                int id = o.optInt("id");
                Intent in = new Intent(c, NotifyReceiver.class).setAction("SHOW")
                        .putExtra("id", id).putExtra("title", o.optString("title"))
                        .putExtra("body", o.optString("body"));
                PendingIntent pi = PendingIntent.getBroadcast(c, id, in,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                if (am != null) arm(am, when, pi);
            }
        } catch (Exception ignored) { }
    }

    public static long nextUtcWeekday(int weekday, int hourUtc) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.set(Calendar.HOUR_OF_DAY, hourUtc); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        while (c.get(Calendar.DAY_OF_WEEK) != weekday
                || c.getTimeInMillis() <= System.currentTimeMillis())
            c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    public static long nextDailyUtc(int hourUtc, int minUtc) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.set(Calendar.HOUR_OF_DAY, hourUtc); c.set(Calendar.MINUTE, minUtc);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1);
        return c.getTimeInMillis();
    }

    public static String fmt(long ms) {
        return new SimpleDateFormat("EEE MMM d, h:mm a", Locale.US).format(new Date(ms));
    }

    public static String countdown(long targetMs) {
        long diff = targetMs - System.currentTimeMillis();
        if (diff <= 0) return "now";
        long s = diff / 1000;
        long d = s / 86400, h = (s % 86400) / 3600, m = (s % 3600) / 60;
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }
}
