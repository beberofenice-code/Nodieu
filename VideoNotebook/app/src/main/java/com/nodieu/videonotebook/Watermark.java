package com.nodieu.videonotebook;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.io.File;

/** What the watermark looks like (text or logo) and where it sits. Remembered for the next video. */
public class Watermark {
    public static final int TOP_LEFT = 0, TOP_RIGHT = 1, CENTER = 2, BOTTOM_LEFT = 3, BOTTOM_RIGHT = 4;
    public static final String[] POSITIONS = {"Top left", "Top right", "Center", "Bottom left", "Bottom right"};
    public static final String[] SIZES = {"Small", "Medium", "Large"};

    private static final float[] TEXT_SIZE = {0.045f, 0.07f, 0.11f};
    private static final float[] LOGO_SIZE = {0.15f, 0.25f, 0.4f};

    public boolean useLogo;
    public String text = "";
    public int position = BOTTOM_RIGHT;
    public int size = 1;
    /** 20 to 100 percent. */
    public int opacity = 70;

    public static File logoFile(Context c) {
        return new File(c.getFilesDir(), "watermark_logo.png");
    }

    public static Watermark load(Context c) {
        SharedPreferences p = c.getSharedPreferences("watermark", Context.MODE_PRIVATE);
        Watermark w = new Watermark();
        w.useLogo = p.getBoolean("useLogo", false) && logoFile(c).exists();
        w.text = p.getString("text", "");
        w.position = p.getInt("position", BOTTOM_RIGHT);
        w.size = p.getInt("size", 1);
        w.opacity = p.getInt("opacity", 70);
        return w;
    }

    public void save(Context c) {
        c.getSharedPreferences("watermark", Context.MODE_PRIVATE).edit()
                .putBoolean("useLogo", useLogo).putString("text", text).putInt("position", position)
                .putInt("size", size).putInt("opacity", opacity).apply();
    }

    /** Draws the mark for a picture of this size, or returns null if there is nothing to draw. */
    public Bitmap render(Context c, int frameW, int frameH) {
        int min = Math.min(frameW, frameH);
        int alpha = Math.max(20, Math.min(100, opacity)) * 255 / 100;
        if (useLogo) {
            Bitmap logo = BitmapFactory.decodeFile(logoFile(c).getPath());
            if (logo == null) return null;
            float scale = min * LOGO_SIZE[size] / Math.max(logo.getWidth(), logo.getHeight());
            int w = Math.max(1, Math.round(logo.getWidth() * scale));
            int h = Math.max(1, Math.round(logo.getHeight() * scale));
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            p.setAlpha(alpha);
            new Canvas(out).drawBitmap(logo, null, new RectF(0, 0, w, h), p);
            logo.recycle();
            return out;
        }
        String t = text.trim();
        if (t.isEmpty()) return null;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        float ts = min * TEXT_SIZE[size];
        p.setTextSize(ts);
        float limit = frameW * 0.88f;
        if (p.measureText(t) > limit) {
            ts = ts * limit / p.measureText(t);
            p.setTextSize(ts);
        }
        float pad = Math.max(1f, ts * 0.12f);
        Paint.FontMetrics fm = p.getFontMetrics();
        int w = (int) Math.ceil(p.measureText(t) + pad * 2);
        int h = (int) Math.ceil(fm.descent - fm.ascent + pad * 2);
        Bitmap solid = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        p.setColor(0xFFFFFFFF);
        // A soft dark edge keeps white text readable on bright pictures.
        p.setShadowLayer(pad * 0.8f, 0, pad * 0.3f, 0xCC000000);
        new Canvas(solid).drawText(t, pad, pad - fm.ascent, p);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint fade = new Paint();
        fade.setAlpha(alpha);
        new Canvas(out).drawBitmap(solid, 0, 0, fade);
        solid.recycle();
        return out;
    }

    /** Where a mark of this size goes, in pixels of the upright picture. */
    public RectF place(int frameW, int frameH, int markW, int markH) {
        float m = Math.min(frameW, frameH) * 0.04f;
        float x = position == TOP_LEFT || position == BOTTOM_LEFT ? m : frameW - markW - m;
        float y = position == TOP_LEFT || position == TOP_RIGHT ? m : frameH - markH - m;
        if (position == CENTER) {
            x = (frameW - markW) / 2f;
            y = (frameH - markH) / 2f;
        }
        return new RectF(x, y, x + markW, y + markH);
    }
}
