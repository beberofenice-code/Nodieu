package com.nodieu.videonotebook;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Statistics: posts this week, posting streak, and totals per platform and per folder. */
final class Stats {

    private Stats() { }

    static void show(Activity a, SphereMenu screens, List<VideoItem> videos, List<Folder> folders) {
        LinearLayout body = screens.openScreen(0, "Statistics");

        // Every tick on a platform counts as one post, on the day it was ticked.
        List<Long> posts = new ArrayList<Long>();
        Map<String, Integer> perPlatform = new LinkedHashMap<String, Integer>();
        int published = 0;
        for (VideoItem v : videos) {
            if (v.published) published++;
            for (Map.Entry<String, Long> e : v.postedOn.entrySet()) {
                posts.add(e.getValue());
                Integer n = perPlatform.get(e.getKey());
                perPlatform.put(e.getKey(), n == null ? 1 : n + 1);
            }
            if (v.postedOn.isEmpty() && v.published && v.publishedAt > 0) posts.add(v.publishedAt);
        }

        Calendar week = Calendar.getInstance();
        week.setFirstDayOfWeek(Calendar.MONDAY);
        week.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        week.set(Calendar.HOUR_OF_DAY, 0);
        week.set(Calendar.MINUTE, 0);
        week.set(Calendar.SECOND, 0);
        week.set(Calendar.MILLISECOND, 0);
        if (week.getTimeInMillis() > System.currentTimeMillis()) week.add(Calendar.WEEK_OF_YEAR, -1);
        int thisWeek = 0;
        Set<Long> days = new HashSet<Long>();
        for (long t : posts) {
            if (t >= week.getTimeInMillis()) thisWeek++;
            days.add(dayKey(t));
        }

        // Current streak: days in a row with at least one post, ending today (or yesterday).
        Calendar c = Calendar.getInstance();
        if (!days.contains(dayKey(c.getTimeInMillis()))) c.add(Calendar.DAY_OF_YEAR, -1);
        int streak = 0;
        while (days.contains(dayKey(c.getTimeInMillis()))) { streak++; c.add(Calendar.DAY_OF_YEAR, -1); }

        // Best streak ever.
        List<Long> sorted = new ArrayList<Long>(days);
        Collections.sort(sorted);
        int best = 0, run = 0;
        long prev = Long.MIN_VALUE;
        for (long d : sorted) {
            run = (prev != Long.MIN_VALUE && d == prev + 1) ? run + 1 : 1;
            best = Math.max(best, run);
            prev = d;
        }

        LinearLayout tiles = new LinearLayout(a);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.addView(tile(a, String.valueOf(thisWeek), "posts this week", 0xFF8B5CF6), weight(a, false));
        tiles.addView(tile(a, streak + (streak == 1 ? " day" : " days"), "posting streak", 0xFFF59E0B), weight(a, true));
        tiles.addView(tile(a, published + "/" + videos.size(), "published", 0xFF10B981), weight(a, true));
        body.addView(tiles);

        TextView bestLine = text(a, "Best streak: " + best + (best == 1 ? " day" : " days")
                + "   \u00B7   All posts: " + posts.size(), 13, 0xFFC4B5FD, false);
        bestLine.setPadding(dp(a, 2), dp(a, 12), 0, dp(a, 6));
        body.addView(bestLine);

        section(a, body, "Posts per platform");
        if (perPlatform.isEmpty()) body.addView(empty(a, "No posts ticked yet. Tick a platform after you post a video."));
        List<Map.Entry<String, Integer>> plats = new ArrayList<Map.Entry<String, Integer>>(perPlatform.entrySet());
        Collections.sort(plats, new Comparator<Map.Entry<String, Integer>>() {
            @Override public int compare(Map.Entry<String, Integer> x, Map.Entry<String, Integer> y) { return y.getValue() - x.getValue(); }
        });
        int max = plats.isEmpty() ? 1 : plats.get(0).getValue();
        for (Map.Entry<String, Integer> e : plats) {
            body.addView(barRow(a, e.getKey(), String.valueOf(e.getValue()), e.getValue() * 100 / Math.max(1, max), 0xFF8B5CF6));
        }

        section(a, body, "Folders");
        if (folders.isEmpty()) body.addView(empty(a, "No folders yet."));
        for (Folder f : folders) {
            int total = 0, pub = 0;
            for (VideoItem v : videos) if (f.id.equals(v.folderId)) { total++; if (v.published) pub++; }
            int col = f.isGeography() ? 0xFF14B8A6 : f.isEnglish() ? 0xFFEF4444 : 0xFF3B82F6;
            body.addView(barRow(a, f.name, pub + " of " + total + " published", total == 0 ? 0 : pub * 100 / total, col));
        }
    }

    /** When each post happened: every ticked platform, or the publish date when nothing is ticked. */
    private static List<Long> postTimes(List<VideoItem> videos) {
        List<Long> out = new ArrayList<Long>();
        for (VideoItem v : videos) {
            out.addAll(v.postedOn.values());
            if (v.postedOn.isEmpty() && v.published && v.publishedAt > 0) out.add(v.publishedAt);
        }
        return out;
    }

    static int thisWeek(List<VideoItem> videos) {
        Calendar week = Calendar.getInstance();
        week.setFirstDayOfWeek(Calendar.MONDAY);
        week.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        week.set(Calendar.HOUR_OF_DAY, 0);
        week.set(Calendar.MINUTE, 0);
        week.set(Calendar.SECOND, 0);
        week.set(Calendar.MILLISECOND, 0);
        if (week.getTimeInMillis() > System.currentTimeMillis()) week.add(Calendar.WEEK_OF_YEAR, -1);
        int n = 0;
        for (long t : postTimes(videos)) if (t >= week.getTimeInMillis()) n++;
        return n;
    }

    static int streak(List<VideoItem> videos) {
        Set<Long> days = new HashSet<Long>();
        for (long t : postTimes(videos)) days.add(dayKey(t));
        Calendar c = Calendar.getInstance();
        if (!days.contains(dayKey(c.getTimeInMillis()))) c.add(Calendar.DAY_OF_YEAR, -1);
        int n = 0;
        while (days.contains(dayKey(c.getTimeInMillis()))) { n++; c.add(Calendar.DAY_OF_YEAR, -1); }
        return n;
    }

    private static long dayKey(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        // Days since a fixed point, in local time, so consecutive days differ by 1.
        c.set(Calendar.HOUR_OF_DAY, 12);
        return (c.getTimeInMillis() + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / 86400000L;
    }

    private static LinearLayout tile(Activity a, String big, String small, int accent) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 14));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2A1458, 0xFF1A1035});
        g.setCornerRadius(dp(a, 18));
        g.setStroke(dp(a, 1), (accent & 0x00FFFFFF) | 0x80000000);
        t.setBackground(g);
        TextView b = text(a, big, 22, 0xFFFFFFFF, true);
        t.addView(b);
        TextView s = text(a, small, 12, accent, false);
        t.addView(s);
        return t;
    }

    private static LinearLayout.LayoutParams weight(Activity a, boolean gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (gap) lp.leftMargin = dp(a, 8);
        return lp;
    }

    private static void section(Activity a, LinearLayout body, String title) {
        TextView t = text(a, title.toUpperCase(), 11, 0xFFC4B5FD, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(a, 2), dp(a, 20), 0, dp(a, 10));
        body.addView(t);
    }

    private static LinearLayout barRow(Activity a, String name, String value, int percent, int color) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(a, 14), dp(a, 12), dp(a, 14), dp(a, 14));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1A1035);
        g.setCornerRadius(dp(a, 14));
        g.setStroke(dp(a, 1), 0x664C3A80);
        row.setBackground(g);
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView n = text(a, name, 15, 0xFFFFFFFF, true);
        top.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(text(a, value, 13, 0xFFC4B5FD, false));
        row.addView(top);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(percent);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF3A2C63));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 6));
        bp.topMargin = dp(a, 8);
        row.addView(bar, bp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(a, 8);
        row.setLayoutParams(lp);
        return row;
    }

    private static TextView empty(Activity a, String s) {
        TextView t = text(a, s, 13, 0x99C4B5FD, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(a, 12), dp(a, 8), dp(a, 12), dp(a, 8));
        return t;
    }

    private static TextView text(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private static int dp(Activity a, float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }
}
