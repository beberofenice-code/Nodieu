package com.nodieu.videonotebook;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** A full-screen page in the Nodieu look, plus small building blocks (cards, buttons, fields). */
final class Page {

    static final int TEXT = 0xFFFFFFFF, MUTED = 0xFFB3AACF, LAVENDER = 0xFFC4B5FD, VIOLET = 0xFF8B5CF6;

    final Activity a;
    final Dialog dialog;
    /** Scrolling content. */
    final LinearLayout body;
    /** The whole page below the header (use when the page should not scroll as one). */
    final LinearLayout frame;
    private final LinearLayout actions;
    private final TextView subtitle;

    Page(Activity a, String title, String sub, boolean scroll) {
        this.a = a;
        dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(SphereMenu.homeBackground(a));

        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor((SphereMenu.homeTop(a) & 0x00FFFFFF) | 0xF2000000);
        bar.setPadding(dp(4), 0, dp(6), 0);
        ImageView back = icon(R.drawable.ic_back, "Back");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 19, TEXT, true);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(t);
        subtitle = text(sub == null ? "" : sub, 12, LAVENDER, false);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        subtitle.setVisibility(sub == null ? View.GONE : View.VISIBLE);
        titles.addView(subtitle);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(4);
        bar.addView(titles, tp);
        actions = new LinearLayout(a);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(actions);
        page.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

        frame = new LinearLayout(a);
        frame.setOrientation(LinearLayout.VERTICAL);
        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(48));
        if (scroll) {
            ScrollView sv = new ScrollView(a);
            sv.setFillViewport(true);
            sv.addView(body);
            frame.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        page.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dialog.setContentView(page);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setStatusBarColor(SphereMenu.homeTop(a));
            w.setNavigationBarColor(SphereMenu.homeBase(a));
            w.setWindowAnimations(android.R.style.Animation_Activity);
        }
    }

    Page show() { dialog.show(); return this; }

    void onClose(final Runnable r) {
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { r.run(); }
        });
    }

    void setSubtitle(String s) { subtitle.setText(s); subtitle.setVisibility(View.VISIBLE); }

    /** A header button on the right. */
    View action(int iconRes, String label, final Runnable r) {
        ImageView b = icon(iconRes, label);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        actions.addView(b, new LinearLayout.LayoutParams(dp(44), dp(44)));
        return b;
    }

    /** A text header button on the right (e.g. "Empty"). */
    View textAction(String label, final Runnable r) {
        TextView b = text(label, 14, LAVENDER, true);
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setBackground(ripple(0, 12));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        actions.addView(b);
        return b;
    }

    // ------------------------------------------------------------------
    // Building blocks
    // ------------------------------------------------------------------

    ImageView icon(int res, String label) {
        ImageView i = new ImageView(a);
        i.setImageResource(res);
        i.setColorFilter(TEXT);
        i.setPadding(dp(11), dp(11), dp(11), dp(11));
        i.setContentDescription(label);
        i.setBackgroundResource(R.drawable.ripple_round_dark);
        return i;
    }

    TextView text(String s, float sp, int color, boolean bold) { return text(a, s, sp, color, bold); }

    static TextView text(Context a, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    /** Small uppercase section title. */
    TextView section(LinearLayout parent, String title) {
        TextView t = text(title.toUpperCase(), 11, LAVENDER, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(dp(2), dp(20), 0, dp(10));
        parent.addView(t);
        return t;
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(HomeViews.glass(a, 0, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        if (parent != null) parent.addView(c, lp); else c.setLayoutParams(lp);
        return c;
    }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    /** A filled violet button, or an outlined one. */
    TextView button(String label, boolean filled, final Runnable r) {
        TextView b = text(label, 14, TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setMinHeight(dp(42));
        if (filled) b.setBackgroundResource(R.drawable.btn_violet);
        else b.setBackground(ripple(0x24C4B5FD, 12));
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        return b;
    }

    Drawable ripple(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), g, mask);
    }

    GradientDrawable chipBg(int color, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        if (on) g.setColor(color);
        else { g.setColor(0x14FFFFFF); g.setStroke(dp(1), 0x26FFFFFF); }
        return g;
    }

    /** A dark text field. */
    EditText field(String hint, String value, boolean multi, int minLines) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value);
        e.setHintTextColor(0x80C4B5FD);
        e.setTextColor(TEXT);
        e.setTextSize(14.5f);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        e.setGravity(Gravity.TOP | Gravity.START);
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(minLines);
            e.setMaxLines(14);
        } else {
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xCC0B0818);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), 0xFF3A2C63);
        e.setBackground(g);
        return e;
    }

    /**
     * A labelled field with a live counter and a Copy button. onChange gets the new text.
     * limit 0 = no character limit; words = show words and reading time instead of characters.
     */
    EditText labelled(LinearLayout parent, String label, String hint, String value, boolean multi, final int limit,
                      final boolean words, final Callback onChange) {
        LinearLayout head = row();
        TextView l = text(label, 13.5f, TEXT, true);
        head.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView count = text("", 11.5f, MUTED, false);
        head.addView(count);
        final EditText f = field(hint, value, multi, multi ? 4 : 1);
        TextView copy = text("Copy", 12.5f, LAVENDER, true);
        copy.setPadding(dp(10), dp(6), dp(4), dp(6));
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copy(f.getText().toString(), label(f)); }
        });
        head.addView(copy);
        head.setPadding(dp(2), dp(6), 0, dp(6));
        parent.addView(head);
        parent.addView(f, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        f.setTag(label);
        final Runnable paint = new Runnable() {
            @Override public void run() {
                String s = f.getText().toString();
                if (words) {
                    int w = s.trim().isEmpty() ? 0 : s.trim().split("\\s+").length;
                    int sec = Math.round(w / 150f * 60);
                    count.setText(w + (w == 1 ? " word" : " words") + (w > 0 ? "  \u00B7  ~" + (sec < 60 ? sec + " sec" : (sec / 60) + " min " + (sec % 60) + " s") : ""));
                    count.setTextColor(MUTED);
                } else if (limit > 0) {
                    count.setText(s.length() + " / " + limit);
                    count.setTextColor(s.length() > limit ? 0xFFFCA5A5 : MUTED);
                } else {
                    count.setText(s.length() + "");
                }
            }
        };
        paint.run();
        f.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable s) {
                paint.run();
                if (onChange != null) onChange.run(s.toString());
            }
        });
        return f;
    }

    interface Callback { void run(String s); }

    private static String label(EditText f) { return f.getTag() == null ? "Text" : f.getTag().toString(); }

    void copy(String s, String what) {
        if (s == null || s.isEmpty()) { toast(what + " is empty"); return; }
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(what, s));
        toast(what + " copied");
    }

    void toast(String s) { Toast.makeText(a, s, Toast.LENGTH_SHORT).show(); }

    void empty(LinearLayout parent, String s) {
        TextView t = text(s, 14, MUTED, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(36), dp(20), dp(36));
        parent.addView(t);
    }

    static int folderColor(Folder f) {
        if (f == null) return 0xFFA1A1AA;
        return f.isGeography() ? 0xFF14B8A6 : f.isEnglish() ? 0xFFEF4444 : 0xFF3B82F6;
    }

    int dp(float v) { return (int) (v * a.getResources().getDisplayMetrics().density + 0.5f); }
}
