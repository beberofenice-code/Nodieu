package com.nodieu.videonotebook;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The production board: one column per stage (Script → Posted) with the videos in it. */
final class Board {

    private static final int[] STAGE_COLORS = {0xFF60A5FA, 0xFF22D3EE, 0xFFF472B6, 0xFFF59E0B, 0xFFA78BFA, 0xFF8B5CF6, 0xFF10B981};

    private Board() { }

    /** folderId null = every folder. */
    static void open(final App app, final String folderId) {
        final Page p = new Page(app.activity(), "Production board",
                folderId == null ? "All folders" : app.folderName(folderId), false);
        final HorizontalScrollView hs = new HorizontalScrollView(app.activity());
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout cols = p.row();
        cols.setGravity(android.view.Gravity.TOP);
        cols.setPadding(p.dp(12), p.dp(10), p.dp(12), p.dp(12));
        hs.addView(cols, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        p.frame.addView(hs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        p.onClose(new Runnable() {
            @Override public void run() { app.saveAll(); }
        });

        final Runnable[] build = new Runnable[1];
        build[0] = new Runnable() {
            @Override public void run() {
                cols.removeAllViews();
                List<VideoItem> list = new ArrayList<VideoItem>();
                if (folderId == null) {
                    for (Folder f : app.folders()) if (!f.archived) list.addAll(app.inFolder(f.id));
                    list.addAll(app.inFolder(""));
                } else {
                    list.addAll(app.inFolder(folderId));
                }
                for (int st = 0; st < VideoItem.STAGES.length; st++) {
                    List<VideoItem> in = new ArrayList<VideoItem>();
                    for (VideoItem v : list) if (v.effectiveStage() == st) in.add(v);
                    cols.addView(column(app, p, st, in, folderId == null, build[0]),
                            new LinearLayout.LayoutParams(p.dp(250), ViewGroup.LayoutParams.MATCH_PARENT));
                }
                int total = list.size(), posted = 0;
                for (VideoItem v : list) if (v.published) posted++;
                p.setSubtitle((folderId == null ? "All folders" : app.folderName(folderId)) + "  \u00B7  " + posted + " of " + total + " posted");
            }
        };
        build[0].run();
        p.show();
    }

    private static View column(final App app, final Page p, final int st, List<VideoItem> in, boolean showFolder, final Runnable rebuild) {
        LinearLayout col = new LinearLayout(app.activity());
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(p.dp(10), p.dp(12), p.dp(10), p.dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x660B0818);
        bg.setCornerRadius(p.dp(20));
        bg.setStroke(p.dp(1), 0x14FFFFFF);
        col.setBackground(bg);

        LinearLayout head = p.row();
        View dot = new View(app.activity());
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(STAGE_COLORS[st]);
        dot.setBackground(d);
        head.addView(dot, new LinearLayout.LayoutParams(p.dp(10), p.dp(10)));
        TextView name = p.text(VideoItem.STAGES[st], 15, Page.TEXT, true);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.leftMargin = p.dp(8);
        head.addView(name, nl);
        head.addView(p.text(String.valueOf(in.size()), 13, Page.MUTED, false));
        head.setPadding(p.dp(4), 0, p.dp(4), p.dp(10));
        col.addView(head);

        ScrollView sv = new ScrollView(app.activity());
        LinearLayout items = new LinearLayout(app.activity());
        items.setOrientation(LinearLayout.VERTICAL);
        sv.addView(items);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (in.isEmpty()) {
            TextView e = p.text("Nothing here", 12.5f, 0x80B3AACF, false);
            e.setPadding(p.dp(4), p.dp(8), 0, 0);
            items.addView(e);
        }
        for (final VideoItem v : in) items.addView(card(app, p, v, st, showFolder, rebuild));

        LinearLayout wrap = new LinearLayout(app.activity());
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, 0, p.dp(10), 0);
        wrap.addView(col, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private static View card(final App app, final Page p, final VideoItem v, final int st, boolean showFolder, final Runnable rebuild) {
        LinearLayout c = new LinearLayout(app.activity());
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(p.dp(12), p.dp(10), p.dp(8), p.dp(10));
        c.setBackground(HomeViews.glass(app.activity(), STAGE_COLORS[st], 14));
        TextView t = p.text(v.title, 14, Page.TEXT, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(t);
        LinearLayout foot = p.row();
        foot.setPadding(0, p.dp(6), 0, 0);
        String meta = showFolder ? app.folderName(v.folderId) : "Ep " + Studio.episodeOf(app, v);
        if (!v.script.isEmpty() || !v.translation.isEmpty()) meta += "  \u00B7  \u270E script";
        TextView m = p.text(meta, 11.5f, Page.MUTED, false);
        m.setSingleLine(true);
        m.setEllipsize(TextUtils.TruncateAt.END);
        foot.addView(m, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (st < VideoItem.STAGE_POSTED) {
            TextView next = p.text("\u2192", 16, 0xFFFFFFFF, true);
            next.setGravity(android.view.Gravity.CENTER);
            GradientDrawable nb = new GradientDrawable();
            nb.setShape(GradientDrawable.OVAL);
            nb.setColor(STAGE_COLORS[st + 1]);
            next.setBackground(nb);
            next.setContentDescription("Move to " + VideoItem.STAGES[st + 1]);
            next.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View b) {
                    b.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    Studio.setStage(app, v, st + 1);
                    app.snack("\u201C" + v.title + "\u201D \u2192 " + VideoItem.STAGES[st + 1]);
                    rebuild.run();
                }
            });
            foot.addView(next, new LinearLayout.LayoutParams(p.dp(30), p.dp(30)));
        }
        c.addView(foot);
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                // Redraw when the Studio closes: the stage may have changed there.
                Studio.open(app, v, rebuild);
            }
        });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View b) {
                b.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                new AlertDialog.Builder(app.activity())
                        .setTitle("Move \u201C" + v.title + "\u201D to\u2026")
                        .setSingleChoiceItems(VideoItem.STAGES, st, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                d.dismiss();
                                Studio.setStage(app, v, which);
                                rebuild.run();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                return true;
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = p.dp(8);
        c.setLayoutParams(lp);
        return c;
    }
}
