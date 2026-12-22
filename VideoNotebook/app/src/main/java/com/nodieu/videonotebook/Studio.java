package com.nodieu.videonotebook;

import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** The Studio for one video: stage, script & translation, publishing kit, thumbnail and growth numbers. */
final class Studio {

    private Studio() { }

    static int episodeOf(App app, VideoItem v) {
        if (v.episode > 0) return v.episode;
        List<VideoItem> list = app.inFolder(v.folderId);
        return list.indexOf(v) + 1;
    }

    static void open(App app, VideoItem v) { open(app, v, null); }

    static void open(final App app, final VideoItem v, final Runnable afterClose) {
        final Page p = new Page(app.activity(), "Studio", v.title, true);
        final LinearLayout body = p.body;
        p.onClose(new Runnable() {
            @Override public void run() {
                app.saveAll();
                if (afterClose != null) afterClose.run();
            }
        });

        // ---------------- Stage ----------------
        p.section(body, "Stage");
        final HorizontalScrollView hs = new HorizontalScrollView(app.activity());
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = p.row();
        hs.addView(chips);
        body.addView(hs);
        final TextView nextBtn = p.button("", true, new Runnable() { @Override public void run() { } });
        final Runnable[] paint = new Runnable[1];
        paint[0] = new Runnable() {
            @Override public void run() {
                chips.removeAllViews();
                int cur = v.effectiveStage();
                for (int i = 0; i < VideoItem.STAGES.length; i++) {
                    final int st = i;
                    boolean on = i == cur, done = i < cur;
                    TextView c = p.text((done ? "\u2713 " : "") + VideoItem.STAGES[i], 13, on ? 0xFFFFFFFF : done ? 0xFF6EE7B7 : Page.MUTED, on);
                    c.setPadding(p.dp(12), p.dp(7), p.dp(12), p.dp(7));
                    c.setBackground(p.chipBg(i == VideoItem.STAGE_POSTED ? 0xFF10B981 : Page.VIOLET, on));
                    c.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View b) {
                            b.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            setStage(app, v, st);
                            paint[0].run();
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.rightMargin = p.dp(6);
                    chips.addView(c, lp);
                    if (on) {
                        final View target = c;
                        hs.post(new Runnable() {
                            @Override public void run() { hs.smoothScrollTo(Math.max(0, target.getLeft() - p.dp(40)), 0); }
                        });
                    }
                }
                if (cur >= VideoItem.STAGE_POSTED) {
                    nextBtn.setText("\u2713  Posted");
                    nextBtn.setEnabled(false);
                    nextBtn.setAlpha(0.6f);
                } else {
                    nextBtn.setText("Next: " + VideoItem.STAGES[cur + 1] + "  \u2192");
                    nextBtn.setEnabled(true);
                    nextBtn.setAlpha(1f);
                }
            }
        };
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                b.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                setStage(app, v, v.effectiveStage() + 1);
                paint[0].run();
            }
        });
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        np.topMargin = p.dp(10);
        body.addView(nextBtn, np);
        paint[0].run();

        // ---------------- Script ----------------
        p.section(body, "Script");
        LinearLayout sc = p.card(body);
        p.labelled(sc, "Original", "Paste or type the original script\u2026", v.script, true, 0, true, new Page.Callback() {
            @Override public void run(String s) { v.script = s; app.persist(); }
        });
        Folder f = app.folder(v.folderId);
        String lang = f != null && f.isEnglish() ? "English dub" : f != null && f.isGeography() ? "Narration" : "Tagalog dub";
        View gap = new View(app.activity());
        sc.addView(gap, new LinearLayout.LayoutParams(1, p.dp(10)));
        p.labelled(sc, lang, "Your translation / dub lines\u2026", v.translation, true, 0, true, new Page.Callback() {
            @Override public void run(String s) { v.translation = s; app.persist(); }
        });

        // ---------------- Publishing kit ----------------
        p.section(body, "Publishing kit");
        final LinearLayout kit = p.card(body);
        LinearLayout epRow = p.row();
        epRow.addView(p.text("Episode", 13.5f, Page.TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final EditText ep = p.field(String.valueOf(episodeOf(app, v)), v.episode > 0 ? String.valueOf(v.episode) : "", false, 1);
        ep.setInputType(InputType.TYPE_CLASS_NUMBER);
        ep.setGravity(android.view.Gravity.CENTER);
        epRow.addView(ep, new LinearLayout.LayoutParams(p.dp(84), ViewGroup.LayoutParams.WRAP_CONTENT));
        kit.addView(epRow);
        ep.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                try { v.episode = s.length() == 0 ? 0 : Integer.parseInt(s.toString()); } catch (NumberFormatException e) { v.episode = 0; }
                app.persist();
            }
        });
        final EditText yt = p.labelled(kit, "YouTube title", "Title", v.ytTitle, false, 100, false, new Page.Callback() {
            @Override public void run(String s) { v.ytTitle = s; app.persist(); }
        });
        final EditText yd = p.labelled(kit, "YouTube description", "Description", v.ytDesc, true, 5000, false, new Page.Callback() {
            @Override public void run(String s) { v.ytDesc = s; app.persist(); }
        });
        final EditText tg = p.labelled(kit, "Tags", "tag one, tag two", v.ytTags, false, 500, false, new Page.Callback() {
            @Override public void run(String s) { v.ytTags = s; app.persist(); }
        });
        final EditText fb = p.labelled(kit, "Facebook caption", "Caption and hashtags", v.fbCaption, true, 0, false, new Page.Callback() {
            @Override public void run(String s) { v.fbCaption = s; app.persist(); }
        });
        LinearLayout kitBtns = p.row();
        kitBtns.setPadding(0, p.dp(12), 0, 0);
        TextView apply = p.button("Fill from folder template", false, new Runnable() {
            @Override public void run() {
                Folder fo = app.folder(v.folderId);
                if (fo == null || (fo.titleTemplate.isEmpty() && fo.descTemplate.isEmpty() && fo.tagsTemplate.isEmpty() && fo.caption.isEmpty())) {
                    p.toast("Set templates first: long-press the folder \u2192 Captions & templates");
                    return;
                }
                int n = episodeOf(app, v);
                if (!fo.titleTemplate.isEmpty()) yt.setText(fo.fill(fo.titleTemplate, v, n));
                if (!fo.descTemplate.isEmpty()) yd.setText(fo.fill(fo.descTemplate, v, n));
                if (!fo.tagsTemplate.isEmpty()) tg.setText(fo.fill(fo.tagsTemplate, v, n));
                if (!fo.caption.isEmpty()) fb.setText(fo.fill(fo.caption, v, n));
                p.toast("Filled from \u201C" + fo.name + "\u201D templates");
            }
        });
        kitBtns.addView(apply, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        kit.addView(kitBtns);

        // ---------------- Thumbnail ----------------
        p.section(body, "Thumbnail");
        LinearLayout th = p.card(body);
        th.addView(p.text(v.posterMs > 0 ? "Poster frame set at " + time(v.posterMs) + "." : "Pick the best frame for the poster, or save it as a YouTube thumbnail.", 13, Page.MUTED, false));
        TextView pick = p.button("Pick a frame", true, new Runnable() {
            @Override public void run() { framePicker(app, v); }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = p.dp(10);
        th.addView(pick, pp);

        // ---------------- Growth ----------------
        p.section(body, "Growth");
        LinearLayout gr = p.card(body);
        List<String> plats = new ArrayList<String>();
        for (String s : (v.platforms == null ? "" : v.platforms).split(",")) if (!s.trim().isEmpty()) plats.add(s.trim());
        for (String s : v.metrics.keySet()) if (!plats.contains(s)) plats.add(s);
        if (plats.isEmpty()) gr.addView(p.text("Add a platform to this video to track its numbers.", 13, Page.MUTED, false));
        gr.addView(p.text("After posting, enter the numbers from each app. Nodieu reminds you 1 and 7 days after posting.", 12, Page.MUTED, false));
        String[] names = {"Views", "Likes", "Comments"};
        for (final String plat : plats) {
            TextView pt = p.text(plat + (v.postedOn.containsKey(plat) ? "" : "  \u00B7  not posted yet"), 14, Page.TEXT, true);
            pt.setPadding(p.dp(2), p.dp(14), 0, p.dp(6));
            gr.addView(pt);
            LinearLayout r = p.row();
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                long[] m = v.metrics.get(plat);
                LinearLayout col = new LinearLayout(app.activity());
                col.setOrientation(LinearLayout.VERTICAL);
                col.addView(p.text(names[i], 11, Page.MUTED, false));
                EditText e = p.field("0", m != null && m[i] > 0 ? String.valueOf(m[i]) : "", false, 1);
                e.setInputType(InputType.TYPE_CLASS_NUMBER);
                e.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                    @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
                    @Override public void afterTextChanged(android.text.Editable s) {
                        long[] mm = v.metrics.get(plat);
                        if (mm == null) { mm = new long[4]; v.metrics.put(plat, mm); }
                        try { mm[idx] = s.length() == 0 ? 0 : Long.parseLong(s.toString()); } catch (NumberFormatException ex) { mm[idx] = 0; }
                        mm[3] = System.currentTimeMillis();
                        app.persist();
                    }
                });
                col.addView(e);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > 0) lp.leftMargin = p.dp(8);
                r.addView(col, lp);
            }
            gr.addView(r);
        }
        p.show();
    }

    /** Changes the stage; Posted publishes the video and leaving Posted unpublishes it. */
    static void setStage(App app, VideoItem v, int st) {
        st = Math.max(0, Math.min(st, VideoItem.STAGE_POSTED));
        if (st == VideoItem.STAGE_POSTED) {
            v.stage = VideoItem.STAGE_READY;
            app.setPublished(v, true);
        } else {
            v.stage = st;
            if (v.published) app.setPublished(v, false);
        }
        app.persist();
    }

    static String time(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    // ------------------------------------------------------------------
    // Thumbnail frame picker
    // ------------------------------------------------------------------

    private static void framePicker(final App app, final VideoItem v) {
        final Page p = new Page(app.activity(), "Pick a frame", v.title, true);
        final ImageView img = new ImageView(app.activity());
        img.setAdjustViewBounds(true);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setBackgroundColor(0xFF000000);
        img.setMinimumHeight(p.dp(200));
        p.body.addView(img, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView at = p.text("Loading\u2026", 13, Page.LAVENDER, false);
        at.setPadding(p.dp(2), p.dp(12), 0, p.dp(4));
        p.body.addView(at);
        final SeekBar bar = new SeekBar(app.activity());
        p.body.addView(bar);
        p.body.addView(p.text("Slide to find the best frame.", 12, Page.MUTED, false));

        final Handler main = new Handler(Looper.getMainLooper());
        final MediaMetadataRetriever r = new MediaMetadataRetriever();
        final long[] duration = {0};
        final long[] chosen = {v.posterMs > 0 ? v.posterMs : 1000};
        final Bitmap[] current = {null};
        final boolean[] busy = {false}, pending = {false}, closed = {false};

        final Runnable[] grab = new Runnable[1];
        grab[0] = new Runnable() {
            @Override public void run() {
                if (busy[0]) { pending[0] = true; return; }
                busy[0] = true;
                final long t = chosen[0];
                new Thread(new Runnable() {
                    @Override public void run() {
                        Bitmap b = null;
                        try {
                            synchronized (r) { if (!closed[0]) b = r.getFrameAtTime(t * 1000, MediaMetadataRetriever.OPTION_CLOSEST); }
                        } catch (Exception ignored) { }
                        final Bitmap res = b;
                        main.post(new Runnable() {
                            @Override public void run() {
                                busy[0] = false;
                                if (res != null) { current[0] = res; img.setImageBitmap(res); }
                                at.setText("Frame at " + time(t) + (duration[0] > 0 ? "  /  " + time(duration[0]) : ""));
                                if (pending[0]) { pending[0] = false; grab[0].run(); }
                            }
                        });
                    }
                }).start();
            }
        };

        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    synchronized (r) {
                        r.setDataSource(app.activity(), Uri.parse(v.uri));
                        String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                        duration[0] = d == null ? 0 : Long.parseLong(d);
                    }
                } catch (Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() { at.setText("This video can't be opened. It may have been moved or deleted."); }
                    });
                    return;
                }
                main.post(new Runnable() {
                    @Override public void run() {
                        bar.setMax((int) Math.max(1, duration[0] / 100));
                        bar.setProgress((int) (Math.min(chosen[0], duration[0]) / 100));
                        grab[0].run();
                    }
                });
            }
        }).start();

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int prog, boolean user) {
                if (!user) return;
                chosen[0] = prog * 100L;
                at.setText("Frame at " + time(chosen[0]));
                grab[0].run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { grab[0].run(); }
        });

        LinearLayout btns = p.row();
        btns.setPadding(0, p.dp(18), 0, 0);
        TextView use = p.button("Use as poster", true, new Runnable() {
            @Override public void run() {
                v.posterMs = Math.max(1, chosen[0]);
                app.clearPoster(v);
                app.saveAll();
                p.toast("Poster updated");
                p.dialog.dismiss();
            }
        });
        btns.addView(use, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView save = p.button("Save image\u2026", false, new Runnable() {
            @Override public void run() {
                final Bitmap b = current[0];
                if (b == null) { p.toast("Wait for the frame to load"); return; }
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/jpeg");
                i.putExtra(Intent.EXTRA_TITLE, (v.title == null ? "thumbnail" : v.title.replaceAll("[\\\\/:*?\"<>|]", "")) + " thumbnail.jpg");
                app.startForResult(i, new App.Result() {
                    @Override public void onResult(Intent data) {
                        if (data == null || data.getData() == null) return;
                        OutputStream out = null;
                        try {
                            out = app.activity().getContentResolver().openOutputStream(data.getData(), "w");
                            if (out == null) throw new java.io.IOException();
                            b.compress(Bitmap.CompressFormat.JPEG, 92, out);
                            app.snack("Thumbnail saved \u2713");
                        } catch (Exception e) {
                            p.toast("Couldn't save the image");
                        } finally {
                            try { if (out != null) out.close(); } catch (Exception ignored) { }
                        }
                    }
                });
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sp.leftMargin = p.dp(10);
        btns.addView(save, sp);
        p.body.addView(btns);
        p.onClose(new Runnable() {
            @Override public void run() {
                new Thread(new Runnable() {
                    @Override public void run() {
                        synchronized (r) {
                            closed[0] = true;
                            try { r.release(); } catch (Exception ignored) { }
                        }
                    }
                }).start();
            }
        });
        p.show();
    }
}
