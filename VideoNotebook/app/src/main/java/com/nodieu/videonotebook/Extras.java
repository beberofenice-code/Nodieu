package com.nodieu.videonotebook;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Search everywhere, trash, the welcome tour, sounds and the confetti celebration. */
final class Extras {

    private Extras() { }

    static SharedPreferences settings(Context c) { return c.getSharedPreferences(Reminders.PREFS, Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------
    // Search everywhere
    // ------------------------------------------------------------------

    static void search(final App app) {
        final Page p = new Page(app.activity(), "Search", "Titles, scripts, captions and notes in every folder", false);
        final EditText q = p.field("Search everything\u2026", "", false, 1);
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qp.leftMargin = qp.rightMargin = p.dp(16);
        qp.topMargin = p.dp(12);
        p.frame.addView(q, qp);
        android.widget.ScrollView sv = new android.widget.ScrollView(app.activity());
        final LinearLayout results = new LinearLayout(app.activity());
        results.setOrientation(LinearLayout.VERTICAL);
        results.setPadding(p.dp(16), p.dp(8), p.dp(16), p.dp(40));
        sv.addView(results);
        p.frame.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final Runnable run = new Runnable() {
            @Override public void run() {
                results.removeAllViews();
                String s = q.getText().toString().trim().toLowerCase(Locale.getDefault());
                if (s.isEmpty()) { p.empty(results, "Type to search titles, scripts, translations, captions and notes."); return; }
                int n = 0;
                for (final Folder f : app.folders()) {
                    if (f.name.toLowerCase(Locale.getDefault()).contains(s)) {
                        results.addView(resultRow(app, p, "Folder", f.name, f.typeLabel(), Page.folderColor(f), new Runnable() {
                            @Override public void run() { p.dialog.dismiss(); app.openFolder(f.id); }
                        }));
                        n++;
                    }
                }
                for (final VideoItem v : app.videos()) {
                    String where = match(v, s);
                    if (where == null) continue;
                    results.addView(resultRow(app, p, where, v.title, app.folderName(v.folderId) + "  \u00B7  " + VideoItem.STAGES[v.effectiveStage()],
                            Page.folderColor(app.folder(v.folderId)), new Runnable() {
                                @Override public void run() { p.dialog.dismiss(); app.openVideo(v); }
                            }));
                    if (++n > 80) break;
                }
                if (n == 0) p.empty(results, "Nothing found for \u201C" + q.getText().toString().trim() + "\u201D.");
            }
        };
        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable e) { run.run(); }
        });
        run.run();
        p.show();
        q.requestFocus();
        q.postDelayed(new Runnable() {
            @Override public void run() {
                InputMethodManager im = (InputMethodManager) app.activity().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (im != null) im.showSoftInput(q, 0);
            }
        }, 250);
    }

    private static String match(VideoItem v, String s) {
        if (has(v.title, s)) return "Title";
        if (has(v.script, s)) return "Script";
        if (has(v.translation, s)) return "Translation";
        if (has(v.ytTitle, s) || has(v.ytDesc, s) || has(v.ytTags, s)) return "YouTube kit";
        if (has(v.fbCaption, s)) return "Facebook caption";
        if (has(v.note, s)) return "Note";
        return null;
    }

    private static boolean has(String field, String s) { return field != null && field.toLowerCase(Locale.getDefault()).contains(s); }

    private static View resultRow(App app, Page p, String kind, String title, String sub, int color, final Runnable onTap) {
        LinearLayout r = new LinearLayout(app.activity());
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(p.dp(14), p.dp(12), p.dp(14), p.dp(12));
        r.setBackground(HomeViews.glass(app.activity(), color, 16));
        TextView k = p.text(kind.toUpperCase(Locale.getDefault()), 10, Page.LAVENDER, true);
        k.setLetterSpacing(0.12f);
        r.addView(k);
        TextView t = p.text(title, 15, Page.TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        r.addView(t);
        r.addView(p.text(sub, 12, Page.MUTED, false));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onTap.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = p.dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    // ------------------------------------------------------------------
    // Trash (removed videos stay 30 days)
    // ------------------------------------------------------------------

    interface TrashOps {
        List<VideoItem> trash();
        void restore(VideoItem v);
        void deleteForever(VideoItem v);
    }

    static void trash(final App app, final TrashOps ops) {
        final Page p = new Page(app.activity(), "Trash", "Removed videos stay here for 30 days", true);
        final Runnable[] build = new Runnable[1];
        p.textAction("Empty", new Runnable() {
            @Override public void run() {
                if (ops.trash().isEmpty()) return;
                new AlertDialog.Builder(app.activity())
                        .setTitle("Empty the trash?")
                        .setMessage("These videos are removed from Nodieu for good. The video files on your phone are not deleted.")
                        .setPositiveButton("Empty", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                for (VideoItem v : new ArrayList<VideoItem>(ops.trash())) ops.deleteForever(v);
                                build[0].run();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
        build[0] = new Runnable() {
            @Override public void run() {
                p.body.removeAllViews();
                List<VideoItem> list = ops.trash();
                if (list.isEmpty()) { p.empty(p.body, "The trash is empty."); return; }
                for (final VideoItem v : list) {
                    LinearLayout r = p.card(p.body);
                    TextView t = p.text(v.title, 15, Page.TEXT, true);
                    t.setSingleLine(true);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    r.addView(t);
                    long days = Math.max(0, 30 - (System.currentTimeMillis() - v.trashedAt) / 86400000L);
                    r.addView(p.text(app.folderName(v.folderId) + "  \u00B7  deleted for good in " + days + (days == 1 ? " day" : " days"), 12, Page.MUTED, false));
                    LinearLayout btns = p.row();
                    btns.setPadding(0, p.dp(10), 0, 0);
                    btns.addView(p.button("Restore", true, new Runnable() {
                        @Override public void run() { ops.restore(v); app.snack("Restored \u201C" + v.title + "\u201D"); build[0].run(); }
                    }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    dl.leftMargin = p.dp(10);
                    btns.addView(p.button("Delete forever", false, new Runnable() {
                        @Override public void run() { ops.deleteForever(v); build[0].run(); }
                    }), dl);
                    r.addView(btns);
                }
            }
        };
        build[0].run();
        p.show();
    }

    // ------------------------------------------------------------------
    // Welcome tour
    // ------------------------------------------------------------------

    private static final String[][] SLIDES = {
            {"\uD83C\uDF89", "Welcome to Nodieu 2.0", "Your dubbing studio in your pocket: plan, make and post every video in one place."},
            {"\uD83C\uDFAC", "Production board", "Every video moves through Script \u2192 Translate \u2192 Record dub \u2192 Edit \u2192 Thumbnail \u2192 Ready \u2192 Posted. Open a folder and tap the board button."},
            {"\u270D\uFE0F", "Studio", "Tap Studio on a video for its script, translation, YouTube title, description, tags and Facebook caption, with Copy buttons and templates."},
            {"\uD83D\uDCC5", "Calendar", "See your plan by month, move videos to other days, and auto-schedule a folder on the days you post."},
            {"\uD83D\uDCC8", "Growth", "Add views, likes and comments after you post. Statistics shows your best videos and your monthly goal."},
            {"\uD83D\uDCF1", "Widget", "Long-press your phone's home screen \u2192 Widgets \u2192 Nodieu to see your Up next video and streak at a glance."}
    };

    static void tourIfNew(Activity a) {
        if (settings(a).getBoolean("tour2", false)) return;
        settings(a).edit().putBoolean("tour2", true).apply();
        tour(a);
    }

    static void tour(final Activity a) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        final int[] i = {0};
        final LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF3B1A86, 0xFF140B2E, 0xFF0A0810}));
        int pad = (int) (28 * a.getResources().getDisplayMetrics().density);
        page.setPadding(pad, pad * 2, pad, pad);

        RainbowSphereView sphere = new RainbowSphereView(a);
        page.addView(sphere, new LinearLayout.LayoutParams(pad * 5, pad * 5));
        final TextView emoji = Page.text(a, "", 44, 0xFFFFFFFF, false);
        emoji.setGravity(Gravity.CENTER);
        emoji.setPadding(0, pad / 2, 0, 0);
        page.addView(emoji);
        final TextView title = Page.text(a, "", 24, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, pad / 2, 0, pad / 3);
        page.addView(title);
        final TextView body = Page.text(a, "", 15.5f, 0xFFD9D2F5, false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(0, 1.2f);
        page.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        final LinearLayout dots = new LinearLayout(a);
        dots.setGravity(Gravity.CENTER);
        page.addView(dots);
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        btns.setPadding(0, pad, 0, 0);
        final TextView skip = Page.text(a, "Skip", 15, 0xFFC4B5FD, true);
        skip.setPadding(pad / 2, pad / 2, pad / 2, pad / 2);
        btns.addView(skip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView next = Page.text(a, "Next", 15, 0xFFFFFFFF, true);
        next.setGravity(Gravity.CENTER);
        next.setPadding(pad, pad / 2, pad, pad / 2);
        next.setBackgroundResource(R.drawable.btn_violet);
        btns.addView(next);
        page.addView(btns, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable show = new Runnable() {
            @Override public void run() {
                String[] s = SLIDES[i[0]];
                emoji.setText(s[0]);
                title.setText(s[1]);
                body.setText(s[2]);
                next.setText(i[0] == SLIDES.length - 1 ? "Let\u2019s go" : "Next");
                skip.setVisibility(i[0] == SLIDES.length - 1 ? View.INVISIBLE : View.VISIBLE);
                dots.removeAllViews();
                float dd = a.getResources().getDisplayMetrics().density;
                for (int k = 0; k < SLIDES.length; k++) {
                    View dot = new View(a);
                    GradientDrawable g = new GradientDrawable();
                    g.setCornerRadius(4 * dd);
                    g.setColor(k == i[0] ? 0xFFFFFFFF : 0x40FFFFFF);
                    dot.setBackground(g);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) ((k == i[0] ? 22 : 8) * dd), (int) (8 * dd));
                    lp.leftMargin = lp.rightMargin = (int) (3 * dd);
                    dots.addView(dot, lp);
                }
                for (View v : new View[]{emoji, title, body}) {
                    v.setAlpha(0f);
                    v.setTranslationX(24 * dd);
                    v.animate().alpha(1f).translationX(0).setDuration(260).start();
                }
            }
        };
        next.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (i[0] == SLIDES.length - 1) { d.dismiss(); return; }
                i[0]++;
                show.run();
            }
        });
        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        show.run();
        d.setContentView(page);
        Window w = d.getWindow();
        if (w != null) {
            w.setStatusBarColor(0xFF3B1A86);
            w.setNavigationBarColor(0xFF0A0810);
        }
        d.show();
    }

    // ------------------------------------------------------------------
    // Sounds, haptics and confetti
    // ------------------------------------------------------------------

    static boolean sounds(Context c) { return settings(c).getBoolean("sounds", true); }

    static void setSounds(Context c, boolean on) { settings(c).edit().putBoolean("sounds", on).apply(); }

    /** A short happy tick when something is published. */
    static void publishFeedback(View anyView) {
        anyView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (!sounds(anyView.getContext())) return;
        try {
            final ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45);
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 160);
            anyView.postDelayed(new Runnable() {
                @Override public void run() { tg.release(); }
            }, 400);
        } catch (Exception ignored) {
            // No sound available: the vibration is enough.
        }
    }

    /** Colorful confetti falling over the screen for a moment. */
    static void confetti(final FrameLayout root) {
        final Confetti c = new Confetti(root.getContext());
        c.setElevation(100);
        root.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        c.postDelayed(new Runnable() {
            @Override public void run() {
                c.animate().alpha(0f).setDuration(400).withEndAction(new Runnable() {
                    @Override public void run() { root.removeView(c); }
                }).start();
            }
        }, 2400);
    }

    private static class Confetti extends View {
        private static final int[] COLORS = {0xFFFF7AA8, 0xFFFFB27A, 0xFFFFE680, 0xFF8AF0A8, 0xFF70D6FF, 0xFF7F8CFF, 0xFFC487FF};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[][] parts = new float[110][];
        private final long start = System.currentTimeMillis();

        Confetti(Context c) {
            super(c);
            setClickable(false);
            Random r = new Random();
            float d = c.getResources().getDisplayMetrics().density;
            for (int i = 0; i < parts.length; i++) {
                // x (0..1), start y offset, speed, drift, size, spin, color
                parts[i] = new float[]{r.nextFloat(), -r.nextFloat() * 0.5f, 0.35f + r.nextFloat() * 0.45f,
                        (r.nextFloat() - 0.5f) * 0.25f, (5 + r.nextFloat() * 6) * d, r.nextFloat() * 720, COLORS[r.nextInt(COLORS.length)]};
            }
        }

        @Override protected void onDraw(Canvas c) {
            float t = (System.currentTimeMillis() - start) / 1000f;
            int w = getWidth(), h = getHeight();
            for (float[] p : parts) {
                float y = (p[1] + p[2] * t) * h;
                float x = (p[0] + p[3] * t + 0.03f * (float) Math.sin(t * 4 + p[5])) * w;
                if (y < -20 || y > h + 20) continue;
                paint.setColor((int) p[6]);
                c.save();
                c.rotate(p[5] + t * 360, x, y);
                c.drawRect(x - p[4] / 2, y - p[4] / 4, x + p[4] / 2, y + p[4] / 4, paint);
                c.restore();
            }
            if (t < 3f) postInvalidateOnAnimation();
        }
    }
}
