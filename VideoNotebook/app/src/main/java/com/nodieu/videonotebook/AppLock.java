package com.nodieu.videonotebook;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * PIN (and fingerprint) lock. It can lock the whole app, or only the private spheres
 * (Facebook links and Code box). The PIN is stored only as a salted hash and is never backed up.
 */
final class AppLock {

    static final String SCOPE_APP = "app", SCOPE_PRIVATE = "private";
    private static final long GRACE = 60 * 1000L;

    private static boolean appUnlocked;
    private static long leftAt;
    private static long privateUnlockedAt;
    private static Dialog showing;
    private static Runnable afterUnlock;

    /** Runs now, or right after the lock screen is unlocked if it is showing. */
    static void whenUnlocked(Runnable r) {
        if (showing != null && showing.isShowing()) afterUnlock = r; else r.run();
    }

    private AppLock() { }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("nodieu_lock", Context.MODE_PRIVATE); }

    static boolean hasPin(Context c) { return prefs(c).contains("hash"); }

    static String scope(Context c) { return prefs(c).getString("scope", SCOPE_APP); }

    static boolean fingerprint(Context c) { return Build.VERSION.SDK_INT >= 28 && prefs(c).getBoolean("bio", true); }

    // ------------------------------------------------------------------
    // Hooks for the activity
    // ------------------------------------------------------------------

    static void onStop() { leftAt = System.currentTimeMillis(); }

    /** Shows the lock screen when the whole app is locked and it has been away for over a minute. */
    static void onStart(Activity a) {
        if (!hasPin(a) || !SCOPE_APP.equals(scope(a))) { appUnlocked = true; return; }
        if (appUnlocked && (leftAt == 0 || System.currentTimeMillis() - leftAt < GRACE)) return;
        appUnlocked = false;
        showLock(a, false, new Runnable() {
            @Override public void run() { appUnlocked = true; privateUnlockedAt = System.currentTimeMillis(); }
        });
    }

    /** Runs the action after the PIN when Facebook links / Code box are locked. */
    static void requirePrivate(Activity a, final Runnable action) {
        if (!hasPin(a) || !SCOPE_PRIVATE.equals(scope(a)) || System.currentTimeMillis() - privateUnlockedAt < 2 * GRACE) {
            action.run();
            return;
        }
        showLock(a, true, new Runnable() {
            @Override public void run() { privateUnlockedAt = System.currentTimeMillis(); action.run(); }
        });
    }

    // ------------------------------------------------------------------
    // Lock screen
    // ------------------------------------------------------------------

    private static void showLock(final Activity a, final boolean cancelable, final Runnable onOk) {
        if (showing != null && showing.isShowing()) return;
        final Dialog d = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
        showing = d;
        final int pinLength = prefs(a).getInt("len", 4);
        final StringBuilder typed = new StringBuilder();

        LinearLayout page = new LinearLayout(a);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(a, 24), dp(a, 56), dp(a, 24), dp(a, 24));
        page.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF2E1065, 0xFF0A0810, 0xFF0A0810}));

        RainbowSphereView sphere = new RainbowSphereView(a);
        page.addView(sphere, new LinearLayout.LayoutParams(dp(a, 110), dp(a, 110)));
        TextView title = label(a, cancelable ? "Enter your PIN" : "Nodieu is locked", 22, 0xFFFFFFFF, true);
        title.setPadding(0, dp(a, 10), 0, dp(a, 4));
        page.addView(title);
        final TextView sub = label(a, "Enter your PIN to continue", 14, 0xFFC4B5FD, false);
        page.addView(sub);

        final LinearLayout dots = new LinearLayout(a);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(a, 28), 0, dp(a, 28));
        page.addView(dots);
        final Runnable paintDots = new Runnable() {
            @Override public void run() {
                dots.removeAllViews();
                for (int i = 0; i < pinLength; i++) {
                    View dot = new View(a);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    if (i < typed.length()) g.setColor(0xFFC4B5FD); else g.setStroke(dp(a, 2), 0xFFC4B5FD);
                    dot.setBackground(g);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 16), dp(a, 16));
                    lp.leftMargin = lp.rightMargin = dp(a, 9);
                    dots.addView(dot, lp);
                }
            }
        };
        paintDots.run();

        final boolean[] done = {false};
        final Runnable success = new Runnable() {
            @Override public void run() {
                if (done[0]) return;
                done[0] = true;
                d.dismiss();
                onOk.run();
                Runnable next = afterUnlock;
                afterUnlock = null;
                if (next != null) next.run();
            }
        };
        final Runnable bio = new Runnable() {
            @Override public void run() { askFingerprint(a, success); }
        };

        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", fingerprint(a) ? "\u25CE" : "", "0", "\u232B"};
        LinearLayout pad = new LinearLayout(a);
        pad.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER);
            for (int col = 0; col < 3; col++) {
                final String k = keys[r * 3 + col];
                TextView key = label(a, k, k.equals("\u25CE") ? 26 : 26, 0xFFFFFFFF, false);
                key.setGravity(Gravity.CENTER);
                if (k.length() > 0) {
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(Character.isDigit(k.charAt(0)) ? 0x332A1458 : 0x00000000);
                    g.setStroke(Character.isDigit(k.charAt(0)) ? dp(a, 1) : 0, 0x664C3A80);
                    key.setBackground(g);
                    key.setContentDescription(k.equals("\u232B") ? "Delete" : k.equals("\u25CE") ? "Use fingerprint" : k);
                    key.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            if (k.equals("\u232B")) {
                                if (typed.length() > 0) typed.setLength(typed.length() - 1);
                            } else if (k.equals("\u25CE")) {
                                bio.run();
                                return;
                            } else if (typed.length() < pinLength) {
                                typed.append(k);
                            }
                            paintDots.run();
                            if (typed.length() == pinLength) {
                                if (check(a, typed.toString())) {
                                    success.run();
                                } else {
                                    typed.setLength(0);
                                    sub.setText("Wrong PIN. Try again.");
                                    sub.setTextColor(0xFFFCA5A5);
                                    dots.animate().translationX(dp(a, 12)).setDuration(60).withEndAction(new Runnable() {
                                        @Override public void run() {
                                            dots.animate().translationX(-dp(a, 12)).setDuration(60).withEndAction(new Runnable() {
                                                @Override public void run() { dots.animate().translationX(0).setDuration(60).start(); paintDots.run(); }
                                            }).start();
                                        }
                                    }).start();
                                }
                            }
                        }
                    });
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 72), dp(a, 72));
                lp.leftMargin = lp.rightMargin = dp(a, 10);
                lp.topMargin = lp.bottomMargin = dp(a, 6);
                row.addView(key, lp);
            }
            pad.addView(row);
        }
        page.addView(pad);

        if (cancelable) {
            TextView cancel = label(a, "Cancel", 15, 0xFFC4B5FD, true);
            cancel.setPadding(dp(a, 20), dp(a, 18), dp(a, 20), dp(a, 8));
            cancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { d.dismiss(); }
            });
            page.addView(cancel);
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        sv.setFillViewport(true);
        sv.setBackground(page.getBackground());
        sv.addView(page);
        d.setContentView(sv);
        d.setCancelable(cancelable);
        if (!cancelable) {
            // Back on the lock screen leaves the app instead of skipping the lock.
            d.setOnKeyListener(new DialogInterface.OnKeyListener() {
                @Override public boolean onKey(DialogInterface di, int code, KeyEvent e) {
                    if (code == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) { a.moveTaskToBack(true); return true; }
                    return code == KeyEvent.KEYCODE_BACK;
                }
            });
        }
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) { if (showing == d) showing = null; }
        });
        Window w = d.getWindow();
        if (w != null) {
            w.setStatusBarColor(0xFF2E1065);
            w.setNavigationBarColor(0xFF0A0810);
        }
        d.show();
        if (fingerprint(a)) bio.run();
    }

    private static void askFingerprint(final Activity a, final Runnable success) {
        if (Build.VERSION.SDK_INT < 28) return;
        try {
            BiometricPrompt p = new BiometricPrompt.Builder(a)
                    .setTitle("Unlock Nodieu")
                    .setSubtitle("Use your fingerprint")
                    .setNegativeButton("Use PIN", a.getMainExecutor(), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface di, int which) { }
                    })
                    .build();
            p.authenticate(new CancellationSignal(), a.getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { success.run(); }
            });
        } catch (Exception ignored) {
            // No fingerprint on this phone: the PIN still works.
        }
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    static void showSettings(final Activity a) {
        if (!hasPin(a)) { setPin(a); return; }
        // Changing lock settings needs the PIN first.
        showLock(a, true, new Runnable() {
            @Override public void run() { settingsMenu(a); }
        });
    }

    private static void settingsMenu(final Activity a) {
        final boolean whole = SCOPE_APP.equals(scope(a));
        String[] items = Build.VERSION.SDK_INT >= 28
                ? new String[]{
                (whole ? "\u2713 " : "    ") + "Lock the whole app",
                (!whole ? "\u2713 " : "    ") + "Lock only Facebook links & Code box",
                "Fingerprint: " + (fingerprint(a) ? "On" : "Off"),
                "Change PIN",
                "Turn off app lock"}
                : new String[]{
                (whole ? "\u2713 " : "    ") + "Lock the whole app",
                (!whole ? "\u2713 " : "    ") + "Lock only Facebook links & Code box",
                "Change PIN",
                "Turn off app lock"};
        new AlertDialog.Builder(a)
                .setTitle("App lock")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int which) {
                        if (Build.VERSION.SDK_INT < 28 && which >= 2) which++;
                        SharedPreferences.Editor ed = prefs(a).edit();
                        switch (which) {
                            case 0: ed.putString("scope", SCOPE_APP).apply(); appUnlocked = true; toast(a, "The whole app is locked"); break;
                            case 1: ed.putString("scope", SCOPE_PRIVATE).apply(); toast(a, "Facebook links & Code box are locked"); break;
                            case 2: ed.putBoolean("bio", !fingerprint(a)).apply(); toast(a, "Fingerprint " + (fingerprint(a) ? "on" : "off")); break;
                            case 3: setPin(a); break;
                            case 4: ed.clear().apply(); toast(a, "App lock is off"); break;
                        }
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private static void setPin(final Activity a) {
        final EditText pin = new EditText(a);
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setHint("4 to 8 digits");
        final EditText again = new EditText(a);
        again.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        again.setHint("Type it again");
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 22), dp(a, 8), dp(a, 22), 0);
        box.addView(pin);
        box.addView(again);
        new AlertDialog.Builder(a)
                .setTitle(hasPin(a) ? "Change PIN" : "Set a PIN")
                .setMessage("The PIN locks Nodieu. It isn't saved in backups, so remember it.")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int which) {
                        String p = pin.getText().toString();
                        if (p.length() < 4 || p.length() > 8) { toast(a, "Use 4 to 8 digits"); return; }
                        if (!p.equals(again.getText().toString())) { toast(a, "The two PINs don't match"); return; }
                        byte[] salt = new byte[16];
                        new SecureRandom().nextBytes(salt);
                        String s = Base64.encodeToString(salt, Base64.NO_WRAP);
                        boolean first = !hasPin(a);
                        prefs(a).edit().putString("salt", s).putString("hash", hash(s, p)).putInt("len", p.length()).apply();
                        appUnlocked = true;
                        privateUnlockedAt = System.currentTimeMillis();
                        if (first) chooseScope(a); else toast(a, "PIN changed");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static void chooseScope(final Activity a) {
        new AlertDialog.Builder(a)
                .setTitle("What should the PIN lock?")
                .setItems(new String[]{"The whole app", "Only Facebook links & Code box"}, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface di, int which) {
                        prefs(a).edit().putString("scope", which == 0 ? SCOPE_APP : SCOPE_PRIVATE).apply();
                        toast(a, "App lock is on");
                    }
                })
                .setCancelable(false)
                .show();
    }

    private static boolean check(Context c, String pin) {
        SharedPreferences p = prefs(c);
        return hash(p.getString("salt", ""), pin).equals(p.getString("hash", "-"));
    }

    private static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] out = md.digest((salt + ":" + pin).getBytes("UTF-8"));
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) {
            return pin;
        }
    }

    // ------------------------------------------------------------------

    private static TextView label(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_SHORT).show(); }

    private static int dp(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }
}
