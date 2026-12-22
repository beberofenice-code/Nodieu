package com.nodieu.videonotebook;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Date;

/** The pieces of the premium home screen: greeting, overview, up-next card, section title and folder cards. */
final class HomeViews {

    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFFB3AACF;
    private static final int LAVENDER = 0xFFC4B5FD;

    private HomeViews() { }

    // ------------------------------------------------------------------
    // Greeting + overview
    // ------------------------------------------------------------------

    static View hero(Activity a, int published, int total, int week, int streak, int due, final Runnable onStats) {
        LinearLayout col = vertical(a);

        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hello = h < 12 ? "Good morning" : h < 18 ? "Good afternoon" : "Good evening";
        TextView greet = text(a, hello, 13, LAVENDER, false);
        greet.setPadding(dp(a, 2), dp(a, 4), 0, 0);
        col.addView(greet);
        TextView date = text(a, DateFormat.format("EEEE, MMM d", new Date()).toString(), 23, TEXT, true);
        date.setPadding(dp(a, 2), 0, 0, dp(a, 14));
        col.addView(date);

        LinearLayout card = vertical(a);
        card.setPadding(dp(a, 16), dp(a, 16), dp(a, 16), dp(a, 14));
        card.setBackground(glass(a, 0, 22));
        card.setClickable(true);
        card.setContentDescription("Overview. Tap for statistics");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onStats.run(); }
        });

        LinearLayout top = horizontal(a);
        ProgressRing ring = new ProgressRing(a, 7, 16);
        ring.setColors(0xFFC084FC, 0xFF22D3EE, 0xFFC084FC);
        ring.setProgress(total == 0 ? 0 : published * 100 / total, true);
        top.addView(ring, new LinearLayout.LayoutParams(dp(a, 74), dp(a, 74)));
        LinearLayout words = vertical(a);
        words.addView(text(a, published + " of " + total + " published", 17, TEXT, true));
        int waiting = total - published;
        String sub = total == 0 ? "Add videos to a folder to get started"
                : waiting == 0 ? "Everything is posted \u2014 great job!"
                : waiting + (waiting == 1 ? " video" : " videos") + " waiting to post";
        TextView s = text(a, sub, 12.5f, LAVENDER, false);
        s.setPadding(0, dp(a, 2), 0, 0);
        words.addView(s);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wp.leftMargin = dp(a, 16);
        top.addView(words, wp);
        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(MUTED);
        top.addView(chev, new LinearLayout.LayoutParams(dp(a, 20), dp(a, 20)));
        card.addView(top);

        LinearLayout pills = horizontal(a);
        pills.setPadding(0, dp(a, 14), 0, 0);
        pills.addView(pill(a, String.valueOf(week), " this week", 0));
        pills.addView(pill(a, "\uD83D\uDD25 " + streak, streak == 1 ? " day streak" : " day streak", dp(a, 6)));
        if (due > 0) pills.addView(pill(a, String.valueOf(due), " due today", dp(a, 6)));
        card.addView(pills);

        col.addView(card);
        return col;
    }

    private static View pill(Activity a, String bold, String rest, int left) {
        TextView t = new TextView(a);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(bold + rest);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, bold.length(), 0);
        sb.setSpan(new android.text.style.ForegroundColorSpan(TEXT), 0, bold.length(), 0);
        t.setText(sb);
        t.setTextSize(11.5f);
        t.setTextColor(0xFFE4DEFF);
        t.setSingleLine(true);
        t.setPadding(dp(a, 10), dp(a, 5), dp(a, 10), dp(a, 5));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x14FFFFFF);
        g.setCornerRadius(dp(a, 10));
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = left;
        t.setLayoutParams(lp);
        return t;
    }

    // ------------------------------------------------------------------
    // Up next (one tap to the next video to post)
    // ------------------------------------------------------------------

    static View upNext(Activity a, String title, String sub, final Runnable onGo) {
        LinearLayout card = horizontal(a);
        card.setPadding(dp(a, 18), dp(a, 16), dp(a, 14), dp(a, 16));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF6D28D9, 0xFFA855F7, 0xFFC084FC});
        bg.setCornerRadius(dp(a, 22));
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), bg, null));
        card.setElevation(dp(a, 6));
        card.setContentDescription("Up next: " + title);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onGo.run(); }
        });

        LinearLayout words = vertical(a);
        TextView cap = text(a, "UP NEXT", 10.5f, 0xDDFFFFFF, true);
        cap.setLetterSpacing(0.14f);
        words.addView(cap);
        TextView t = text(a, title, 17, TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(0, dp(a, 3), 0, dp(a, 3));
        words.addView(t);
        TextView s = text(a, sub, 12.5f, 0xE6FFFFFF, false);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(s);
        card.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout play = new FrameLayout(a);
        GradientDrawable pb = new GradientDrawable();
        pb.setShape(GradientDrawable.OVAL);
        pb.setColor(0xFFFFFFFF);
        play.setBackground(pb);
        ImageView icon = new ImageView(a);
        icon.setImageResource(R.drawable.ic_play);
        icon.setColorFilter(0xFF7C3AED);
        play.addView(icon, new FrameLayout.LayoutParams(dp(a, 24), dp(a, 24), Gravity.CENTER));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48));
        pp.leftMargin = dp(a, 12);
        card.addView(play, pp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 12);
        card.setLayoutParams(lp);
        return card;
    }

    // ------------------------------------------------------------------
    // Week strip (Mon..Sun with planned / posted dots)
    // ------------------------------------------------------------------

    interface DayTap { void onDay(long dayStart); }

    static View weekStrip(Activity a, long[] days, int[] planned, int[] posted, int todayIndex, final DayTap onTap) {
        LinearLayout card = horizontal(a);
        card.setPadding(dp(a, 8), dp(a, 12), dp(a, 8), dp(a, 10));
        card.setBackground(glass(a, 0, 22));
        String[] names = {"M", "T", "W", "T", "F", "S", "S"};
        for (int i = 0; i < 7; i++) {
            final long day = days[i];
            LinearLayout col = vertical(a);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(text(a, names[i], 11, MUTED, false));
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(day);
            TextView n = text(a, String.valueOf(c.get(Calendar.DAY_OF_MONTH)), 14, TEXT, i == todayIndex);
            n.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == todayIndex ? 0xFF8B5CF6 : 0);
            n.setBackground(g);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(dp(a, 32), dp(a, 32));
            np.topMargin = dp(a, 4);
            col.addView(n, np);
            LinearLayout dots = horizontal(a);
            dots.setGravity(Gravity.CENTER);
            if (planned[i] > 0) dots.addView(dot(a, 0xFFC4B5FD, 0));
            if (posted[i] > 0) dots.addView(dot(a, 0xFF34D399, planned[i] > 0 ? dp(a, 3) : 0));
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(a, 10));
            dp2.topMargin = dp(a, 4);
            col.addView(dots, dp2);
            col.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { onTap.onDay(day); }
            });
            col.setContentDescription(planned[i] + " planned, " + posted[i] + " posted");
            card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 12);
        card.setLayoutParams(lp);
        return card;
    }

    private static View dot(Activity a, int color, int left) {
        View d = new View(a);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        d.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 6), dp(a, 6));
        lp.leftMargin = left;
        d.setLayoutParams(lp);
        return d;
    }

    // ------------------------------------------------------------------
    // Production pipeline (how many videos are in each stage)
    // ------------------------------------------------------------------

    static View pipeline(Activity a, int[] counts, final Runnable onTap) {
        LinearLayout card = vertical(a);
        card.setPadding(dp(a, 16), dp(a, 14), dp(a, 12), dp(a, 14));
        card.setBackground(glass(a, 0xFF22D3EE, 22));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onTap.run(); }
        });
        LinearLayout top = horizontal(a);
        TextView t = text(a, "Production", 15, TEXT, true);
        top.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(text(a, "Open board", 12.5f, LAVENDER, true));
        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.ic_chevron);
        chev.setColorFilter(LAVENDER);
        top.addView(chev, new LinearLayout.LayoutParams(dp(a, 18), dp(a, 18)));
        card.addView(top);

        // A segmented bar: one colored piece per stage, sized by its count.
        int total = 0;
        for (int i = 0; i < 6; i++) total += counts[i];
        int[] colors = {0xFF60A5FA, 0xFF22D3EE, 0xFFF472B6, 0xFFF59E0B, 0xFFA78BFA, 0xFF8B5CF6};
        LinearLayout bar = horizontal(a);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 8));
        bp.topMargin = dp(a, 12);
        bp.rightMargin = dp(a, 4);
        GradientDrawable track = new GradientDrawable();
        track.setColor(0x1FFFFFFF);
        track.setCornerRadius(dp(a, 4));
        bar.setBackground(track);
        bar.setClipToOutline(true);
        for (int i = 0; i < 6 && total > 0; i++) {
            if (counts[i] == 0) continue;
            View seg = new View(a);
            seg.setBackgroundColor(colors[i]);
            bar.addView(seg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, counts[i]));
        }
        card.addView(bar, bp);

        LinearLayout legend = horizontal(a);
        legend.setPadding(0, dp(a, 10), 0, 0);
        int shown = 0;
        for (int i = 0; i < 6; i++) {
            if (counts[i] == 0) continue;
            if (shown++ >= 3) {
                int rest = 0;
                for (int k = i; k < 6; k++) rest += counts[k];
                legend.addView(text(a, "  +" + rest + " more", 11.5f, MUTED, false));
                break;
            }
            legend.addView(dot(a, colors[i], shown == 1 ? 0 : dp(a, 10)));
            TextView l = text(a, " " + VideoItem.STAGES[i] + " " + counts[i], 11.5f, 0xFFE4DEFF, false);
            legend.addView(l);
        }
        if (total == 0) legend.addView(text(a, "Nothing in production \u2014 everything is posted", 12, MUTED, false));
        card.addView(legend);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 12);
        card.setLayoutParams(lp);
        return card;
    }

    // ------------------------------------------------------------------
    // Transcriber entry (the side screen also opens with a swipe left)
    // ------------------------------------------------------------------

    static View transcriberCard(Activity a, final Runnable onOpen) {
        LinearLayout card = horizontal(a);
        card.setPadding(dp(a, 14), dp(a, 14), dp(a, 12), dp(a, 14));
        card.setBackground(glass(a, 0xFFF472B6, 22));
        card.setContentDescription("Transcriber: get the script of a YouTube video");
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onOpen.run(); }
        });
        TextView icon = text(a, "\uD83C\uDF99\uFE0F", 22, TEXT, false);
        icon.setGravity(Gravity.CENTER);
        GradientDrawable ib = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFDB2777, 0xFFF472B6});
        ib.setCornerRadius(dp(a, 14));
        icon.setBackground(ib);
        card.addView(icon, new LinearLayout.LayoutParams(dp(a, 46), dp(a, 46)));
        LinearLayout words = vertical(a);
        words.addView(text(a, "Transcriber", 15, TEXT, true));
        words.addView(text(a, "Paste a YouTube link, get its script", 12.5f, MUTED, false));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wp.leftMargin = dp(a, 14);
        card.addView(words, wp);
        card.addView(text(a, "Swipe \u2039", 12, LAVENDER, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(a, 12);
        card.setLayoutParams(lp);
        return card;
    }

    // ------------------------------------------------------------------
    // Section title
    // ------------------------------------------------------------------

    static View section(Activity a, String title, int count, final Runnable onNew) {
        LinearLayout row = horizontal(a);
        row.setPadding(dp(a, 2), dp(a, 24), 0, dp(a, 10));
        TextView t = text(a, title, 17, TEXT, true);
        row.addView(t);
        TextView c = text(a, String.valueOf(count), 13, LAVENDER, false);
        c.setPadding(dp(a, 8), 0, 0, 0);
        row.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView add = text(a, "+  New", 13, 0xFFE9E3FF, true);
        add.setPadding(dp(a, 14), dp(a, 7), dp(a, 14), dp(a, 7));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x24C4B5FD);
        g.setCornerRadius(dp(a, 12));
        add.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, null));
        add.setContentDescription("New folder");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onNew.run(); }
        });
        row.addView(add);
        return row;
    }

    // ------------------------------------------------------------------
    // Folder card
    // ------------------------------------------------------------------

    /** The ⋮ button inside has id R.id.fMore. */
    static View folderCard(Activity a, int tileRes, int iconRes, int typeColor, String type, String name,
                           int total, int pub, VideoItem next) {
        LinearLayout card = vertical(a);
        card.setPadding(dp(a, 14), dp(a, 14), dp(a, 6), dp(a, 14));
        card.setBackground(glass(a, typeColor, 22));
        card.setClickable(true);
        card.setFocusable(true);

        LinearLayout top = horizontal(a);
        FrameLayout tile = new FrameLayout(a);
        tile.setBackgroundResource(tileRes);
        tile.setElevation(dp(a, 3));
        ImageView icon = new ImageView(a);
        icon.setImageResource(iconRes);
        icon.setColorFilter(0xFFFFFFFF);
        tile.addView(icon, new FrameLayout.LayoutParams(dp(a, 26), dp(a, 26), Gravity.CENTER));
        top.addView(tile, new LinearLayout.LayoutParams(dp(a, 52), dp(a, 52)));

        LinearLayout words = vertical(a);
        TextView ty = text(a, type, 10, typeColor, true);
        ty.setLetterSpacing(0.14f);
        words.addView(ty);
        TextView n = text(a, name, 17, TEXT, true);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(n);
        words.addView(text(a, total == 0 ? "No videos yet"
                : total + (total == 1 ? " video" : " videos") + "  \u00B7  " + pub + " published", 12.5f, MUTED, false));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wp.leftMargin = dp(a, 14);
        wp.rightMargin = dp(a, 8);
        top.addView(words, wp);

        if (total > 0) {
            ProgressRing ring = new ProgressRing(a, 4, 10.5f);
            ring.setColors(pub == total ? 0xFF10B981 : typeColor);
            ring.setProgress(pub * 100 / total, true);
            top.addView(ring, new LinearLayout.LayoutParams(dp(a, 42), dp(a, 42)));
        }
        ImageView more = new ImageView(a);
        more.setId(R.id.fMore);
        more.setImageResource(R.drawable.ic_more);
        more.setColorFilter(MUTED);
        more.setPadding(dp(a, 9), dp(a, 9), dp(a, 9), dp(a, 9));
        more.setBackgroundResource(R.drawable.ripple_round_dark);
        more.setContentDescription("Folder options");
        top.addView(more, new LinearLayout.LayoutParams(dp(a, 38), dp(a, 40)));
        card.addView(top);

        if (total > 0) {
            View line = new View(a);
            line.setBackgroundColor(0x12FFFFFF);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 1));
            lp.topMargin = dp(a, 12);
            lp.rightMargin = dp(a, 8);
            card.addView(line, lp);

            LinearLayout foot = horizontal(a);
            foot.setPadding(0, dp(a, 11), dp(a, 8), 0);
            boolean done = next == null;
            int chipColor = done ? 0xFF34D399 : typeColor;
            TextView chip = text(a, done ? "\u2713 DONE" : "UP NEXT", 9.5f, chipColor, true);
            chip.setLetterSpacing(0.08f);
            chip.setPadding(dp(a, 7), dp(a, 3), dp(a, 7), dp(a, 3));
            GradientDrawable cg = new GradientDrawable();
            cg.setColor((chipColor & 0x00FFFFFF) | 0x26000000);
            cg.setCornerRadius(dp(a, 7));
            chip.setBackground(cg);
            foot.addView(chip);
            TextView title = text(a, done ? "All videos published" : next.title, 12.5f, 0xFFEDEAF7, false);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tp.leftMargin = dp(a, 8);
            foot.addView(title, tp);
            if (!done) foot.addView(text(a, (total - pub) + " left", 12, MUTED, false));
            card.addView(foot);
        }
        return card;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /**
     * Dark glass card: a translucent fill, a hairline border, and (with an accent) a soft
     * glow of that color in the top-left corner.
     */
    static Drawable glass(Activity a, int accent, float radiusDp) {
        float r = dp(a, radiusDp);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(0xB80E0A1E);
        fill.setCornerRadius(r);
        fill.setStroke(dp(a, 1), accent == 0 ? 0x17FFFFFF : (accent & 0x00FFFFFF) | 0x3D000000);
        Drawable layers;
        if (accent != 0) {
            GradientDrawable glow = new GradientDrawable();
            glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            glow.setGradientCenter(0f, 0f);
            glow.setGradientRadius(dp(a, 220));
            glow.setColors(new int[]{(accent & 0x00FFFFFF) | 0x38000000, (accent & 0x00FFFFFF)});
            glow.setCornerRadius(r);
            layers = new LayerDrawable(new Drawable[]{fill, glow});
        } else {
            layers = fill;
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), layers, mask);
    }

    private static LinearLayout vertical(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static LinearLayout horizontal(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private static TextView text(Activity a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(true);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    static int dp(Activity a, float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }
}
