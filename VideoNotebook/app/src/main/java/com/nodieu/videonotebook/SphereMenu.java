package com.nodieu.videonotebook;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The floating rainbow sphere on the home screen. Tap it and three numbered spheres appear:
 * 1 Facebook links, 2 Code box set up, 3 Home screen colors.
 */
public class SphereMenu {

    public interface Host { void onHomeColorChanged(); }

    private static final String PREFS = "nodieu_spheres";
    private static final int BASE = 0xFF0A0810;

    private static final String[] LABELS = {"Facebook links", "Code box set up", "Customization color"};
    private static final String[] SUBS = {"Your pages, groups & profiles", "Paste once, copy anytime", "For the home screen"};

    /** Home screen colors. 0 = the default black. */
    private static final int[] COLORS = {0, 0xFFF43F5E, 0xFFFB923C, 0xFF34D399, 0xFF3B82F6, 0xFF8B5CF6, 0xFFEC4899};
    private static final String[] COLOR_NAMES = {"Default", "Red", "Orange", "Green", "Blue", "Violet", "Pink"};

    private final Activity act;
    private final FrameLayout root;
    private final Host host;
    private final SharedPreferences prefs;
    private final RainbowSphereView main;
    private FrameLayout overlay;
    private Dialog screen;

    public SphereMenu(Activity act, FrameLayout root, Host host) {
        this.act = act;
        this.root = root;
        this.host = host;
        this.prefs = act.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        main = new RainbowSphereView(act);
        main.setContentDescription("Rainbow sphere menu");
        main.setClickable(true);
        main.setFocusable(true);
        main.setElevation(dp(8));
        main.setOutlineProvider(null);
        main.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).withEndAction(new Runnable() {
                    @Override public void run() {
                        main.animate().scaleX(1f).scaleY(1f).setInterpolator(new OvershootInterpolator(3f)).setDuration(260).start();
                    }
                }).start();
                if (overlay != null) close(); else openMenu();
            }
        });
        // Long-press: straight to the Code box.
        main.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                close();
                openCodes();
                return true;
            }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(92), dp(92), Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(6);
        lp.bottomMargin = dp(6);
        root.addView(main, lp);
    }

    // =====================================================================
    // Public hooks for MainActivity
    // =====================================================================

    /** The sphere floats only on the main (home) screen. */
    public void setVisible(boolean on) {
        if (!on) close();
        main.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    /** Returns true if the back press closed the sphere menu. */
    public boolean onBack() {
        if (overlay != null) { close(); return true; }
        return false;
    }

    public void dismiss() {
        if (screen != null) screen.dismiss();
        if (overlay != null) { root.removeView(overlay); overlay = null; }
    }

    public static int homeColor(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("homeColor", 0);
    }

    /** Background for the home screen: black, or a soft glow of the chosen color fading into black. */
    public static Drawable homeBackground(Context c) {
        int col = homeColor(c);
        if (col == 0) return new ColorDrawable(BASE);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{mix(col, BASE, 0.46f), mix(col, BASE, 0.2f), BASE});
        return g;
    }

    /** Folder card background tinted with the chosen home color, or null to keep the default violet card. */
    public static Drawable folderCard(Context c) {
        int col = homeColor(c);
        if (col == 0) return null;
        float d = c.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.BR_TL,
                new int[]{mix(col, 0xFF2E1065, 0.55f), mix(col, 0xFF1E0E40, 0.3f), mix(col, BASE, 0.12f)});
        g.setCornerRadius(20 * d);
        g.setStroke((int) Math.max(1, d), mix(col, 0xFF5B4699, 0.5f));
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), g, null);
    }

    /** Darker base color for the navigation bar etc. */
    public static int homeBase(Context c) {
        int col = homeColor(c);
        return col == 0 ? BASE : mix(col, BASE, 0.08f);
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 0xFF) * t + ((b >> 16) & 0xFF) * (1 - t));
        int g = (int) (((a >> 8) & 0xFF) * t + ((b >> 8) & 0xFF) * (1 - t));
        int bl = (int) ((a & 0xFF) * t + (b & 0xFF) * (1 - t));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // =====================================================================
    // The fan-out menu
    // =====================================================================

    private FrameLayout makeOverlay() {
        final FrameLayout o = new FrameLayout(act);
        o.setElevation(dp(20));
        o.setOutlineProvider(null);
        View scrim = new View(act);
        scrim.setBackgroundColor(0xD907050D);
        scrim.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        o.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(200).start();
        root.addView(o, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        main.setElevation(dp(22));
        main.setFast(true);
        return o;
    }

    private void openMenu() {
        if (overlay != null) return;
        overlay = makeOverlay();

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView hint = text("Tap a sphere", 13, 0xFFC4B5FD, false);
        hint.setPadding(dp(8), 0, 0, dp(10));
        col.addView(hint);
        for (int i = 0; i < 3; i++) {
            final int n = i + 1;
            View row = makeRow(n);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { pick(n); }
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = dp(6);
            col.addView(row, rp);
            // Fly out of the big sphere, bottom one first.
            row.setPivotX(dp(36));
            row.setTranslationY(dp(70 + (3 - n) * 76));
            row.setTranslationX(-dp(4));
            row.setScaleX(0.3f);
            row.setScaleY(0.3f);
            row.setAlpha(0f);
            row.animate().translationY(0).translationX(0).scaleX(1f).scaleY(1f).alpha(1f)
                    .setStartDelay((3 - n) * 55L).setDuration(380)
                    .setInterpolator(new OvershootInterpolator(1.3f)).start();
        }
        hint.setAlpha(0f);
        hint.animate().alpha(1f).setStartDelay(220).setDuration(200).start();

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(10);
        lp.bottomMargin = dp(96);
        overlay.addView(col, lp);
    }

    private View makeRow(int n) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setContentDescription(n + ". " + LABELS[n - 1]);

        RainbowSphereView s = new RainbowSphereView(act);
        s.setNumber(n);
        s.setBreathing(false);
        row.addView(s, new LinearLayout.LayoutParams(dp(72), dp(72)));

        LinearLayout pill = new LinearLayout(act);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setPadding(dp(16), dp(10), dp(18), dp(11));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xF22A1458, 0xF21B1030});
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x804C3A80);
        pill.setBackground(bg);
        pill.addView(text(LABELS[n - 1], 16, 0xFFFFFFFF, true));
        pill.addView(text(SUBS[n - 1], 12, 0xFFC4B5FD, false));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.leftMargin = dp(4);
        row.addView(pill, pp);
        return row;
    }

    private void close() {
        final FrameLayout o = overlay;
        if (o == null) return;
        overlay = null;
        main.setFast(false);
        o.setClickable(false);
        o.animate().alpha(0f).setDuration(170).setInterpolator(new AccelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override public void onAnimationEnd(Animator a) {
                        root.removeView(o);
                        if (overlay == null) main.setElevation(dp(8));
                    }
                }).start();
    }

    private void pick(final int n) {
        if (n == 3) {
            // Sphere 3 has no screen of its own: its colors float right on the main screen.
            close();
            main.postDelayed(new Runnable() {
                @Override public void run() { openColors(); }
            }, 180);
            return;
        }
        close();
        main.postDelayed(new Runnable() {
            @Override public void run() {
                if (act.isFinishing()) return;
                if (n == 1) openLinks(); else openCodes();
            }
        }, 160);
    }

    // =====================================================================
    // Sphere 3: home screen colors (floating, no screen of its own)
    // =====================================================================

    private void openColors() {
        if (overlay != null || act.isFinishing()) return;
        overlay = makeOverlay();

        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA2A1458, 0xFA180E30});
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), 0x804C3A80);
        card.setBackground(bg);
        card.setClickable(true);
        card.addView(text("Home screen colors", 17, 0xFFFFFFFF, true));
        TextView sub = text("Sphere 3 \u00B7 pick a color for your home screen", 12, 0xFFC4B5FD, false);
        sub.setPadding(0, dp(2), 0, dp(14));
        card.addView(sub);

        final LinearLayout swatches = new LinearLayout(act);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(swatches);
        final TextView name = text("", 12, 0xFFC4B5FD, false);
        name.setPadding(0, dp(12), 0, 0);
        card.addView(name);

        final Runnable[] paint = new Runnable[1];
        paint[0] = new Runnable() {
            @Override public void run() {
                swatches.removeAllViews();
                int cur = homeColor(act);
                for (int i = 0; i < COLORS.length; i++) {
                    final int c = COLORS[i];
                    boolean on = c == cur;
                    if (on) name.setText(COLOR_NAMES[i] + (c == 0 ? " (black)" : ""));
                    View sw = new View(act);
                    GradientDrawable d = new GradientDrawable();
                    d.setShape(GradientDrawable.OVAL);
                    d.setColor(c == 0 ? BASE : c);
                    d.setStroke(dp(on ? 3 : 1), on ? 0xFFFFFFFF : (c == 0 ? 0xFF8B5CF6 : 0x33FFFFFF));
                    sw.setBackground(d);
                    sw.setContentDescription(COLOR_NAMES[i]);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
                    if (i > 0) lp.leftMargin = dp(9);
                    swatches.addView(sw, lp);
                    if (on) { sw.setScaleX(1.12f); sw.setScaleY(1.12f); }
                    sw.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            prefs.edit().putInt("homeColor", c).apply();
                            host.onHomeColorChanged();
                            paint[0].run();
                        }
                    });
                }
            }
        };
        paint[0].run();

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(14);
        lp.rightMargin = dp(14);
        lp.bottomMargin = dp(100);
        overlay.addView(card, lp);
        card.setPivotX(0);
        card.setPivotY(dp(160));
        card.setAlpha(0f);
        card.setScaleX(0.6f);
        card.setScaleY(0.6f);
        card.setTranslationY(dp(40));
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0).setDuration(320)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();
    }

    // =====================================================================
    // Full screens for spheres 1 and 2
    // =====================================================================

    /** Opens a full screen with a violet header. Returns the body to fill. */
    LinearLayout openScreen(int n, String title) {
        final Dialog d = new Dialog(act, android.R.style.Theme_Material_NoActionBar);
        screen = d;
        LinearLayout page = new LinearLayout(act);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(homeBackground(act));

        LinearLayout bar = new LinearLayout(act);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundResource(R.drawable.header_violet);
        bar.setPadding(dp(6), 0, dp(16), 0);
        ImageView back = new ImageView(act);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(0xFFFFFFFF);
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setContentDescription("Back");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        RainbowSphereView s = new RainbowSphereView(act);
        s.setNumber(n);
        bar.addView(s, new LinearLayout.LayoutParams(dp(50), dp(50)));
        TextView t = text(title, 20, 0xFFFFFFFF, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(4);
        bar.addView(t, tp);
        page.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        ScrollView sv = new ScrollView(act);
        sv.setFillViewport(true);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(16), dp(16), dp(40));
        sv.addView(body);
        page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        d.setContentView(page);
        Window w = d.getWindow();
        if (w != null) {
            w.setStatusBarColor(0xFF4C1D95);
            w.setNavigationBarColor(homeBase(act));
            w.setWindowAnimations(android.R.style.Animation_Activity);
        }
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) { if (screen == d) screen = null; }
        });
        d.show();
        return body;
    }

    // ---------------- Sphere 1: Facebook links ----------------

    private static class Link { String name, url; boolean done; }

    private List<Link> loadLinks() {
        List<Link> out = new ArrayList<Link>();
        try {
            JSONArray a = new JSONArray(prefs.getString("links", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Link l = new Link();
                l.name = o.optString("name", "");
                l.url = o.optString("url", "");
                l.done = o.optBoolean("done", false);
                out.add(l);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void saveLinks(List<Link> links) {
        JSONArray a = new JSONArray();
        try {
            for (Link l : links) {
                JSONObject o = new JSONObject();
                o.put("name", l.name);
                o.put("url", l.url);
                o.put("done", l.done);
                a.put(o);
            }
        } catch (Exception ignored) { }
        prefs.edit().putString("links", a.toString()).apply();
    }

    /** Sphere 1. Asks for the PIN first when the private spheres are locked. */
    void openLinks() {
        AppLock.requirePrivate(act, new Runnable() {
            @Override public void run() { showLinks(); }
        });
    }

    private void showLinks() {
        final LinearLayout body = openScreen(1, "Facebook links");
        final List<Link> links = loadLinks();
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable() {
            @Override public void run() {
                body.removeAllViews();
                TextView intro = text("Tap a link to open it in Facebook. Tap the circle to tick it off.", 13, 0xFFC4B5FD, false);
                intro.setPadding(dp(2), 0, 0, dp(14));
                body.addView(intro);
                if (links.isEmpty()) {
                    TextView e = text("No links yet. Add your Facebook pages, groups or profiles below.", 15, 0xFFFFFFFF, false);
                    e.setGravity(Gravity.CENTER);
                    e.setPadding(dp(16), dp(36), dp(16), dp(36));
                    body.addView(e);
                }
                for (int i = 0; i < links.size(); i++) {
                    final Link l = links.get(i);
                    body.addView(linkRow(l, links, rebuild[0]));
                }
                TextView add = text("+  Add link", 15, 0xFFC4B5FD, true);
                add.setGravity(Gravity.CENTER);
                add.setBackgroundResource(R.drawable.btn_new_folder);
                add.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { editLink(null, links, rebuild[0]); }
                });
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
                ap.topMargin = dp(6);
                body.addView(add, ap);
                TextView tip = text("Long-press a link to edit or remove it.", 12, 0x99C4B5FD, false);
                tip.setGravity(Gravity.CENTER);
                tip.setPadding(0, dp(12), 0, 0);
                body.addView(tip);
            }
        };
        rebuild[0].run();
    }

    private View linkRow(final Link l, final List<Link> links, final Runnable rebuild) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(14), dp(14));
        row.setBackground(card(l.done));

        final TextView check = new TextView(act);
        check.setGravity(Gravity.CENTER);
        check.setTextColor(0xFFFFFFFF);
        check.setTextSize(15);
        check.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable cd = new GradientDrawable();
        cd.setShape(GradientDrawable.OVAL);
        if (l.done) { cd.setColor(0xFF10B981); check.setText("\u2713"); }
        else { cd.setColor(0x00000000); cd.setStroke(dp(2), 0xFFC4B5FD); }
        check.setBackground(cd);
        check.setContentDescription(l.done ? "Done" : "Not done");
        check.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                l.done = !l.done;
                saveLinks(links);
                rebuild.run();
            }
        });
        row.addView(check, new LinearLayout.LayoutParams(dp(28), dp(28)));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(l.name, 16, 0xFFFFFFFF, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(name);
        TextView url = text(prettyUrl(l.url), 12, 0xFFC4B5FD, false);
        url.setSingleLine(true);
        url.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        col.addView(url);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = dp(14);
        cp.rightMargin = dp(10);
        row.addView(col, cp);

        TextView open = text("Open", 13, 0xFFFFFFFF, true);
        open.setGravity(Gravity.CENTER);
        open.setPadding(dp(14), 0, dp(14), 0);
        open.setBackgroundResource(R.drawable.btn_violet);
        row.addView(open, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));

        View.OnClickListener go = new View.OnClickListener() {
            @Override public void onClick(View v) { openUrl(l.url); }
        };
        row.setOnClickListener(go);
        open.setOnClickListener(go);
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                new AlertDialog.Builder(act)
                        .setTitle(l.name)
                        .setItems(new String[]{"Edit", "Remove"}, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) {
                                if (which == 0) editLink(l, links, rebuild);
                                else { links.remove(l); saveLinks(links); rebuild.run(); }
                            }
                        }).show();
                return true;
            }
        });

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        return row;
    }

    private void editLink(final Link existing, final List<Link> links, final Runnable rebuild) {
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        final EditText name = new EditText(act);
        name.setHint("Name (e.g. My page)");
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        final EditText url = new EditText(act);
        url.setHint("facebook.com/yourpage");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        if (existing != null) { name.setText(existing.name); url.setText(existing.url); }
        box.addView(name);
        box.addView(url);
        new AlertDialog.Builder(act)
                .setTitle(existing == null ? "Add Facebook link" : "Edit link")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String u = normalizeUrl(url.getText().toString());
                        if (u.isEmpty()) { Toast.makeText(act, "Add a link first", Toast.LENGTH_SHORT).show(); return; }
                        String n = name.getText().toString().trim();
                        if (n.isEmpty()) n = prettyUrl(u);
                        Link l = existing != null ? existing : new Link();
                        l.name = n;
                        l.url = u;
                        if (existing == null) links.add(l);
                        saveLinks(links);
                        rebuild.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String normalizeUrl(String s) {
        s = s.trim();
        if (s.isEmpty()) return s;
        if (s.contains("://")) return s;
        if (!s.contains(".")) return "https://www.facebook.com/" + s.replace("@", "");
        return "https://" + s;
    }

    private static String prettyUrl(String u) {
        return u.replaceFirst("^https?://", "").replaceFirst("^www\\.", "").replaceFirst("/$", "");
    }

    private void openUrl(String u) {
        try {
            // The Facebook app opens facebook.com links itself when it is installed.
            act.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(act, "No app can open this link", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(act, "That link doesn\u2019t look right", Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------- Sphere 2: Code box set up ----------------

    private List<String> loadCodes() {
        List<String> out = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(prefs.getString("codes", "[\"\",\"\",\"\"]"));
            for (int i = 0; i < a.length(); i++) out.add(a.optString(i, ""));
        } catch (Exception ignored) { }
        if (out.isEmpty()) { out.add(""); out.add(""); out.add(""); }
        return out;
    }

    private void saveCodes(List<String> codes) {
        JSONArray a = new JSONArray();
        for (String s : codes) a.put(s);
        prefs.edit().putString("codes", a.toString()).apply();
    }

    /** Sphere 2. Asks for the PIN first when the private spheres are locked. */
    void openCodes() {
        AppLock.requirePrivate(act, new Runnable() {
            @Override public void run() { showCodes(); }
        });
    }

    private void showCodes() {
        final LinearLayout body = openScreen(2, "Code box");
        final List<String> codes = loadCodes();
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = new Runnable() {
            @Override public void run() {
                body.removeAllViews();
                TextView intro = text("Paste a text into each number. Tap Copy to copy it back anytime.", 13, 0xFFC4B5FD, false);
                intro.setPadding(dp(2), 0, 0, dp(14));
                body.addView(intro);
                for (int i = 0; i < codes.size(); i++) body.addView(codeRow(i, codes, rebuild[0]));
                TextView add = text("+  Add box", 15, 0xFFC4B5FD, true);
                add.setGravity(Gravity.CENTER);
                add.setBackgroundResource(R.drawable.btn_new_folder);
                add.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        codes.add("");
                        saveCodes(codes);
                        rebuild[0].run();
                    }
                });
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
                ap.topMargin = dp(6);
                body.addView(add, ap);
                TextView tip = text("Long-press a number to remove its box. Everything is saved automatically.", 12, 0x99C4B5FD, false);
                tip.setGravity(Gravity.CENTER);
                tip.setPadding(0, dp(12), 0, 0);
                body.addView(tip);
            }
        };
        rebuild[0].run();
    }

    private View codeRow(final int index, final List<String> codes, final Runnable rebuild) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView num = text(String.valueOf(index + 1), 14, 0xFFFFFFFF, true);
        num.setGravity(Gravity.CENTER);
        GradientDrawable nd = new GradientDrawable();
        nd.setShape(GradientDrawable.OVAL);
        nd.setColor(0x332A1458);
        nd.setStroke(dp(2), 0xFFC4B5FD);
        num.setBackground(nd);
        num.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                final Runnable remove = new Runnable() {
                    @Override public void run() {
                        if (index < codes.size()) codes.remove(index);
                        saveCodes(codes);
                        rebuild.run();
                    }
                };
                if (codes.get(index).trim().isEmpty()) { remove.run(); return true; }
                new AlertDialog.Builder(act)
                        .setTitle("Remove box " + (index + 1) + "?")
                        .setMessage("Its text will be deleted.")
                        .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) { remove.run(); }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
                return true;
            }
        });
        row.addView(num, new LinearLayout.LayoutParams(dp(32), dp(32)));

        final EditText field = new EditText(act);
        field.setText(codes.get(index));
        field.setHint("paste text here\u2026");
        field.setHintTextColor(0x80C4B5FD);
        field.setTextColor(0xFFFFFFFF);
        field.setTextSize(14);
        field.setTypeface(Typeface.MONOSPACE);
        field.setMinHeight(dp(48));
        field.setMaxLines(6);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable fd = new GradientDrawable();
        fd.setColor(0xFF151021);
        fd.setCornerRadius(dp(12));
        fd.setStroke(dp(1), 0xFF3A2C63);
        field.setBackground(fd);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (index < codes.size()) { codes.set(index, s.toString()); saveCodes(codes); }
            }
        });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fp.leftMargin = dp(10);
        fp.rightMargin = dp(10);
        row.addView(field, fp);

        final TextView copy = text("\u29C9 Copy", 13, 0xFFFFFFFF, true);
        copy.setGravity(Gravity.CENTER);
        copy.setPadding(dp(14), 0, dp(14), 0);
        copy.setBackgroundResource(R.drawable.btn_violet);
        copy.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String s = field.getText().toString();
                if (s.isEmpty()) { Toast.makeText(act, "Box " + (index + 1) + " is empty", Toast.LENGTH_SHORT).show(); return; }
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Code box " + (index + 1), s));
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                copy.setText("Copied \u2713");
                copy.postDelayed(new Runnable() {
                    @Override public void run() { copy.setText("\u29C9 Copy"); }
                }, 1300);
            }
        });
        row.addView(copy, new LinearLayout.LayoutParams(dp(92), dp(44)));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        row.setLayoutParams(lp);
        return row;
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Drawable card(boolean done) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2A1458, 0xFF1A1035});
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), done ? 0xBF10B981 : 0x804C3A80);
        return g;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    private int dp(float v) {
        return (int) (v * act.getResources().getDisplayMetrics().density + 0.5f);
    }
}
