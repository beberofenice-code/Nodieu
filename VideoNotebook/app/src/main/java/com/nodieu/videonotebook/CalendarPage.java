package com.nodieu.videonotebook;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.DatePicker;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Month calendar of planned and posted videos, with auto-schedule. */
final class CalendarPage {

    private static final String[] DAYS = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    private CalendarPage() { }

    static long startOfDay(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static boolean sameDay(long a, long b) { return a > 0 && b > 0 && startOfDay(a) == startOfDay(b); }

    /** Monday = 0 ... Sunday = 6. */
    static int weekday(Calendar c) { return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; }

    static void open(final App app, long day) {
        final Page p = new Page(app.activity(), "Calendar", null, true);
        final Calendar month = Calendar.getInstance();
        month.setTimeInMillis(day);
        month.set(Calendar.DAY_OF_MONTH, 1);
        final long[] selected = {startOfDay(day)};
        final Runnable[] build = new Runnable[1];
        p.textAction("Auto-schedule", new Runnable() {
            @Override public void run() {
                chooseFolder(app, new Runnable() {
                    @Override public void run() { build[0].run(); }
                });
            }
        });
        p.onClose(new Runnable() {
            @Override public void run() { app.saveAll(); }
        });

        build[0] = new Runnable() {
            @Override public void run() {
                LinearLayout body = p.body;
                body.removeAllViews();

                // Month header with arrows.
                LinearLayout head = p.row();
                TextView prev = p.text("\u2039", 26, Page.TEXT, false);
                prev.setPadding(p.dp(14), 0, p.dp(14), p.dp(4));
                prev.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { month.add(Calendar.MONTH, -1); build[0].run(); }
                });
                head.addView(prev);
                TextView title = p.text(DateFormat.format("MMMM yyyy", month).toString(), 18, Page.TEXT, true);
                title.setGravity(Gravity.CENTER);
                head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView next = p.text("\u203A", 26, Page.TEXT, false);
                next.setPadding(p.dp(14), 0, p.dp(14), p.dp(4));
                next.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { month.add(Calendar.MONTH, 1); build[0].run(); }
                });
                head.addView(next);
                body.addView(head);

                // Grid.
                LinearLayout grid = p.card(body);
                grid.setPadding(p.dp(8), p.dp(10), p.dp(8), p.dp(10));
                LinearLayout names = p.row();
                for (String d : DAYS) {
                    TextView t = p.text(d, 11, Page.MUTED, true);
                    t.setGravity(Gravity.CENTER);
                    names.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                grid.addView(names);
                Calendar c = (Calendar) month.clone();
                c.add(Calendar.DAY_OF_MONTH, -weekday(c));
                long today = startOfDay(System.currentTimeMillis());
                for (int w = 0; w < 6; w++) {
                    LinearLayout row = p.row();
                    for (int d = 0; d < 7; d++) {
                        final long t = c.getTimeInMillis();
                        boolean inMonth = c.get(Calendar.MONTH) == month.get(Calendar.MONTH);
                        int planned = 0, posted = 0;
                        for (VideoItem v : app.videos()) {
                            if (sameDay(v.publishedAt, t) && v.published) posted++;
                            else if (!v.published && sameDay(v.plannedAt, t)) planned++;
                        }
                        row.addView(cell(p, c.get(Calendar.DAY_OF_MONTH), inMonth, t == today, t == selected[0],
                                planned, posted, new Runnable() {
                                    @Override public void run() { selected[0] = t; build[0].run(); }
                                }), new LinearLayout.LayoutParams(0, p.dp(50), 1f));
                        c.add(Calendar.DAY_OF_MONTH, 1);
                    }
                    grid.addView(row);
                    if (c.get(Calendar.MONTH) != month.get(Calendar.MONTH) && w >= 3) break;
                }
                LinearLayout legend = p.row();
                legend.setPadding(p.dp(6), p.dp(6), 0, 0);
                legend.addView(dotView(p, Page.VIOLET));
                legend.addView(p.text("  Planned     ", 11.5f, Page.MUTED, false));
                legend.addView(dotView(p, 0xFF10B981));
                legend.addView(p.text("  Posted", 11.5f, Page.MUTED, false));
                grid.addView(legend);

                // Selected day.
                p.section(body, DateFormat.format("EEEE, MMM d", selected[0]).toString());
                List<VideoItem> day = new ArrayList<VideoItem>();
                for (VideoItem v : app.videos()) {
                    if ((!v.published && sameDay(v.plannedAt, selected[0])) || (v.published && sameDay(v.publishedAt, selected[0]))) day.add(v);
                }
                if (day.isEmpty()) {
                    TextView e = p.text("Nothing planned for this day.", 13.5f, Page.MUTED, false);
                    e.setPadding(p.dp(2), 0, 0, p.dp(10));
                    body.addView(e);
                }
                for (final VideoItem v : day) body.addView(dayRow(app, p, v, build[0]));
                TextView add = p.button("+  Plan a video for this day", false, new Runnable() {
                    @Override public void run() { planOn(app, selected[0], build[0]); }
                });
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ap.topMargin = p.dp(4);
                body.addView(add, ap);
                TextView tip = p.text("Long-press a video to move it to another day.", 12, 0x99C4B5FD, false);
                tip.setGravity(Gravity.CENTER);
                tip.setPadding(0, p.dp(12), 0, 0);
                body.addView(tip);
            }
        };
        build[0].run();
        p.show();
    }

    private static View cell(Page p, int dayNum, boolean inMonth, boolean today, boolean selected, int planned, int posted, final Runnable onTap) {
        LinearLayout cell = new LinearLayout(p.a);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        TextView n = p.text(String.valueOf(dayNum), 14, selected ? 0xFFFFFFFF : inMonth ? Page.TEXT : 0x55FFFFFF, today || selected);
        n.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        if (selected) g.setColor(Page.VIOLET);
        else if (today) g.setStroke(p.dp(1.5f), Page.LAVENDER);
        else g.setColor(0);
        n.setBackground(g);
        cell.addView(n, new LinearLayout.LayoutParams(p.dp(32), p.dp(32)));
        LinearLayout dots = p.row();
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, p.dp(3), 0, 0);
        if (planned > 0) dots.addView(dotView(p, Page.VIOLET));
        if (posted > 0) {
            View dv = dotView(p, 0xFF10B981);
            if (planned > 0) ((LinearLayout.LayoutParams) dv.getLayoutParams()).leftMargin = p.dp(3);
            dots.addView(dv);
        }
        cell.addView(dots, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, p.dp(9)));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onTap.run(); }
        });
        return cell;
    }

    private static View dotView(Page p, int color) {
        View d = new View(p.a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        d.setBackground(g);
        d.setLayoutParams(new LinearLayout.LayoutParams(p.dp(6), p.dp(6)));
        return d;
    }

    private static View dayRow(final App app, final Page p, final VideoItem v, final Runnable rebuild) {
        LinearLayout r = p.row();
        r.setPadding(p.dp(14), p.dp(12), p.dp(12), p.dp(12));
        Folder f = app.folder(v.folderId);
        r.setBackground(HomeViews.glass(app.activity(), Page.folderColor(f), 16));
        LinearLayout col = new LinearLayout(app.activity());
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = p.text(v.title, 15, Page.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(t);
        col.addView(p.text(app.folderName(v.folderId) + "  \u00B7  " + VideoItem.STAGES[v.effectiveStage()], 12, Page.MUTED, false));
        r.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(p.text(v.published ? "\u2713 Posted" : "Planned", 12, v.published ? 0xFF34D399 : Page.LAVENDER, true));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) { p.dialog.dismiss(); app.openVideo(v); }
        });
        r.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View b) {
                b.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                if (v.published) { p.toast("Already posted"); return true; }
                new AlertDialog.Builder(app.activity())
                        .setTitle(v.title)
                        .setItems(new String[]{"Move to another day", "Remove the date", "Open in Studio"}, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                if (which == 0) pickDate(app, v.plannedAt, new DateDone() {
                                    @Override public void onDate(long t) { v.plannedAt = t; app.persist(); rebuild.run(); }
                                });
                                else if (which == 1) { v.plannedAt = 0; app.persist(); rebuild.run(); }
                                else Studio.open(app, v, rebuild);
                            }
                        }).show();
                return true;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = p.dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    interface DateDone { void onDate(long t); }

    static void pickDate(App app, long start, final DateDone done) {
        Calendar c = Calendar.getInstance();
        if (start > 0) c.setTimeInMillis(start);
        new DatePickerDialog(app.activity(), new DatePickerDialog.OnDateSetListener() {
            @Override public void onDateSet(DatePicker dp, int y, int m, int d) {
                Calendar r = Calendar.getInstance();
                r.set(y, m, d, 0, 0, 0);
                r.set(Calendar.MILLISECOND, 0);
                done.onDate(r.getTimeInMillis());
            }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** Pick one of the unposted videos and plan it on this day. */
    private static void planOn(final App app, final long day, final Runnable rebuild) {
        final List<VideoItem> open = new ArrayList<VideoItem>();
        List<String> labels = new ArrayList<String>();
        for (Folder f : app.folders()) {
            if (f.archived) continue;
            for (VideoItem v : app.inFolder(f.id)) if (!v.published) { open.add(v); labels.add(label(v, f.name)); }
        }
        for (VideoItem v : app.inFolder("")) if (!v.published) { open.add(v); labels.add(label(v, "Unsorted")); }
        if (open.isEmpty()) { app.snack("Every video is already posted"); return; }
        new AlertDialog.Builder(app.activity())
                .setTitle("Plan a video for " + DateFormat.format("EEE, MMM d", day))
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        open.get(which).plannedAt = day;
                        app.persist();
                        rebuild.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String label(VideoItem v, String folder) {
        String when = v.plannedAt > 0 ? "  (" + DateFormat.format("MMM d", v.plannedAt) + ")" : "";
        return v.title + "  \u2014  " + folder + when;
    }

    // ------------------------------------------------------------------
    // Auto-schedule
    // ------------------------------------------------------------------

    private static void chooseFolder(final App app, final Runnable after) {
        final List<Folder> list = new ArrayList<Folder>();
        for (Folder f : app.folders()) if (!f.archived) list.add(f);
        if (list.isEmpty()) { app.snack("Create a folder first"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name;
        new AlertDialog.Builder(app.activity())
                .setTitle("Auto-schedule which folder?")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { autoSchedule(app, list.get(which), after); }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Pick weekdays and a start date; the folder's unposted videos get dates in their order. */
    static void autoSchedule(final App app, final Folder f, final Runnable after) {
        final Page p = new Page(app.activity(), "Auto-schedule", f.name, true);
        final int[] mask = {f.scheduleDays == 0 ? 0x15 : f.scheduleDays};
        final long[] start = {startOfDay(System.currentTimeMillis())};
        LinearLayout body = p.body;
        body.addView(p.text("Choose the days you post. Nodieu gives each unposted video in \u201C" + f.name
                + "\u201D a date, in your folder order.", 14, Page.MUTED, false));
        p.section(body, "Post on");
        final LinearLayout days = p.row();
        body.addView(days);
        final Runnable[] paint = new Runnable[1];
        paint[0] = new Runnable() {
            @Override public void run() {
                days.removeAllViews();
                for (int i = 0; i < 7; i++) {
                    final int bit = 1 << i;
                    boolean on = (mask[0] & bit) != 0;
                    TextView t = p.text(DAYS[i].substring(0, 2), 13, on ? 0xFFFFFFFF : Page.MUTED, on);
                    t.setGravity(Gravity.CENTER);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    if (on) g.setColor(Page.VIOLET); else g.setStroke(p.dp(1), 0x40FFFFFF);
                    t.setBackground(g);
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { mask[0] ^= bit; v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); paint[0].run(); }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, p.dp(40), 1f);
                    lp.leftMargin = lp.rightMargin = p.dp(2);
                    days.addView(t, lp);
                }
            }
        };
        paint[0].run();

        p.section(body, "Starting");
        final TextView startBtn = p.button("", false, new Runnable() { @Override public void run() { } });
        startBtn.setText(DateFormat.format("EEEE, MMM d", start[0]));
        startBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                pickDate(app, start[0], new DateDone() {
                    @Override public void onDate(long t) { start[0] = t; startBtn.setText(DateFormat.format("EEEE, MMM d", t)); }
                });
            }
        });
        body.addView(startBtn);
        final CheckBox keep = new CheckBox(app.activity());
        keep.setText("Keep dates I already set");
        keep.setTextColor(Page.TEXT);
        keep.setChecked(true);
        keep.setPadding(p.dp(4), p.dp(14), 0, p.dp(14));
        body.addView(keep);

        TextView go = p.button("Schedule videos", true, new Runnable() {
            @Override public void run() {
                if (mask[0] == 0) { p.toast("Pick at least one day"); return; }
                f.scheduleDays = mask[0];
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(start[0]);
                int n = 0;
                for (VideoItem v : app.inFolder(f.id)) {
                    if (v.published) continue;
                    if (keep.isChecked() && v.plannedAt > 0) continue;
                    while ((mask[0] & (1 << weekday(c))) == 0) c.add(Calendar.DAY_OF_MONTH, 1);
                    v.plannedAt = startOfDay(c.getTimeInMillis());
                    c.add(Calendar.DAY_OF_MONTH, 1);
                    n++;
                }
                app.saveAll();
                app.snack(n == 0 ? "Nothing to schedule" : "Scheduled " + n + (n == 1 ? " video" : " videos"));
                p.dialog.dismiss();
                if (after != null) after.run();
            }
        });
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gp.topMargin = p.dp(8);
        body.addView(go, gp);
        p.show();
    }
}
