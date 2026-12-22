package com.nodieu.videonotebook;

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

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A daily phone notification about the videos planned for today (and any overdue ones). */
public class Reminders extends BroadcastReceiver {

    static final String PREFS = "nodieu_settings";
    private static final String ACTION_FIRE = "com.nodieu.videonotebook.REMINDER";
    private static final String CHANNEL = "planned_posts";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("remindOn", true); }

    /** Minutes after midnight. Default 9:00 AM. */
    static int time(Context c) { return prefs(c).getInt("remindAt", 9 * 60); }

    static void set(Context c, boolean on, int minutes) {
        prefs(c).edit().putBoolean("remindOn", on).putInt("remindAt", minutes).apply();
        schedule(c);
    }

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Posting reminders", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("A daily reminder about videos planned for today");
        nm.createNotificationChannel(ch);
    }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, Reminders.class).setAction(ACTION_FIRE);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (!enabled(c)) return;
        int t = time(c);
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, t / 60);
        next.set(Calendar.MINUTE, t % 60);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis()) next.add(Calendar.DAY_OF_YEAR, 1);
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (ACTION_FIRE.equals(a)) {
            if (enabled(c)) notifyToday(c);
        } else {
            // Phone restarted or the app was updated: alarms are cleared, so set it again.
            schedule(c);
        }
    }

    /** Text for today's plan, or null when nothing is planned. Shared with the app. */
    static String[] summary(Context c) {
        VideoStore store = new VideoStore(c);
        List<VideoItem> videos = store.load();
        List<Folder> folders = store.loadFolders();
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        end.set(Calendar.SECOND, 59);
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        int today = 0, overdue = 0;
        Map<String, Integer> perFolder = new LinkedHashMap<String, Integer>();
        for (VideoItem v : videos) {
            if (v.published || v.plannedAt <= 0 || v.plannedAt > end.getTimeInMillis()) continue;
            if (v.plannedAt < start.getTimeInMillis()) overdue++; else today++;
            String name = "Unsorted";
            for (Folder f : folders) if (f.id.equals(v.folderId)) name = f.name;
            Integer n = perFolder.get(name);
            perFolder.put(name, n == null ? 1 : n + 1);
        }
        // Growth check-ins: 1 day and 7 days after a video was posted somewhere.
        int growth = 0;
        long now = System.currentTimeMillis(), day = 86400000L;
        for (VideoItem v : videos) {
            for (Map.Entry<String, Long> e : v.postedOn.entrySet()) {
                long age = now - e.getValue();
                boolean window = (age >= day && age < 2 * day) || (age >= 7 * day && age < 8 * day);
                long[] m = v.metrics.get(e.getKey());
                if (window && (m == null || m[3] < now - day / 2)) { growth++; break; }
            }
        }
        if (today + overdue == 0 && growth == 0) return null;
        String growthLine = growth == 0 ? "" : "Update stats for " + growth + (growth == 1 ? " video" : " videos") + " you posted (open Studio \u2192 Growth)";
        if (today + overdue == 0) return new String[]{"Time to check your numbers \uD83D\uDCC8", growthLine};
        String title;
        if (today > 0) title = today + (today == 1 ? " video" : " videos") + " to post today";
        else title = overdue + (overdue == 1 ? " video is" : " videos are") + " overdue";
        if (today > 0 && overdue > 0) title += " \u00B7 " + overdue + " overdue";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : perFolder.entrySet()) {
            if (sb.length() > 0) sb.append("  \u00B7  ");
            sb.append(e.getKey()).append(": ").append(e.getValue());
        }
        if (!growthLine.isEmpty()) sb.append("\n").append(growthLine);
        return new String[]{title, sb.toString()};
    }

    private static void notifyToday(Context c) {
        String[] s = summary(c);
        if (s == null) return;
        ensureChannel(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_play)
                .setColor(0xFF7C3AED)
                .setContentTitle(s[0])
                .setContentText(s[1])
                .setStyle(new Notification.BigTextStyle().bigText(s[1]))
                .setContentIntent(pi)
                .setAutoCancel(true);
        nm.notify(7, b.build());
    }
}
