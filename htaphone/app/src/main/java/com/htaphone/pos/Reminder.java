package com.htaphone.pos;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** هەموو ڕۆژێک نزیکەی کاتژمێر 10: قەرزی بەڵێندراو و چاککردنەوەی ئەو ڕۆژە. */
public class Reminder extends BroadcastReceiver {

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("rem", Context.MODE_PRIVATE);
    }

    static void store(Context c, String json) {
        sp(c).edit().putString("l", json).apply();
        schedule(c, !"[]".equals(json));
    }

    private static void schedule(Context c, boolean on) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, Reminder.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(pi);
        if (!on) return;
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, 10);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis()) k.add(Calendar.DATE, 1);
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, k.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        String json = sp(c).getString("l", "[]");
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
            schedule(c, !"[]".equals(json));
            return;
        }
        try {
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            JSONArray a = new JSONArray(json);
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                if (o.getString("d").compareTo(today) > 0) continue;
                if (n++ < 6) b.append(b.length() > 0 ? "\n" : "").append(o.getString("t"));
            }
            if (n == 0) return;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder nb;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel("rem", "بیرخستنەوەی ڕۆژانە", NotificationManager.IMPORTANCE_DEFAULT));
                nb = new Notification.Builder(c, "rem");
            } else {
                nb = new Notification.Builder(c);
            }
            nm.notify(1, nb.setSmallIcon(R.drawable.ic_note).setColor(0xFF171612)
                    .setContentTitle(n + " کار پێویستی بە تۆیە").setContentText(b.toString().split("\n")[0])
                    .setStyle(new Notification.BigTextStyle().bigText(b)).setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(c, 2, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                    .build());
        } catch (Exception ignored) {
        }
    }
}
