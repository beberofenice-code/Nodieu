package com.nodieu.videonotebook;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** The two video tools: burn in a watermark, and save a video from a link. New files go to Movies/Nodieu. */
public class VideoTools {
    public static final int REQ_LOGO = 21;
    public static final int REQ_STORAGE = 22;

    interface Done {
        void onSaved(Uri uri, String title, long size);
    }

    /** Runs in the background and fills the file. Returns a title for it (may be empty). */
    private interface Work {
        String run(File out, JobProgress p) throws Exception;
    }

    private final Activity act;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Job job;
    private Runnable afterPermission;
    private Runnable afterLogo;

    public VideoTools(Activity act) {
        this.act = act;
    }

    // ---------------------------------------------------------------- from a link

    public void askLink(final Done done) {
        final EditText input = new EditText(act);
        input.setHint("https://\u2026");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(4);
        String copied = clipboardLink();
        if (copied != null) {
            input.setText(copied);
            input.setSelection(copied.length());
        }
        TextView help = new TextView(act);
        help.setText("Works with links to a video file, Google Drive and Dropbox links shared with anyone, and pages that "
                + "openly offer their video. YouTube, Facebook and TikTok pages usually don't. "
                + "Only save videos you own or may use.");
        help.setTextSize(12.5f);
        help.setTextColor(act.getResources().getColor(R.color.muted));
        help.setPadding(dp(4), dp(8), dp(4), 0);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(input);
        box.addView(help);

        final AlertDialog d = new AlertDialog.Builder(act)
                .setTitle("Save video from link")
                .setView(box)
                .setPositiveButton("Download", null)
                .setNegativeButton("Cancel", null)
                .create();
        d.show();
        // Set here so a wrong link keeps the dialog open.
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                final String link = LinkDownloader.findLink(input.getText().toString());
                if (link == null) {
                    input.setError("Paste a web link to a video");
                    return;
                }
                d.dismiss();
                withStorage(new Runnable() {
                    @Override public void run() { download(link, done); }
                });
            }
        });
    }

    private void download(final String link, Done done) {
        start("Downloading video", "video", new Work() {
            @Override public String run(File out, JobProgress p) throws Exception {
                LinkDownloader l = new LinkDownloader(p);
                l.download(link, out);
                if (!hasVideo(out)) throw new IOException("This link didn't give a video this phone can play.");
                return l.title;
            }
        }, done);
    }

    private String clipboardLink() {
        try {
            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData c = cm.getPrimaryClip();
            if (c == null || c.getItemCount() == 0 || c.getItemAt(0).getText() == null) return null;
            return LinkDownloader.findLink(c.getItemAt(0).getText().toString());
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean hasVideo(File f) {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(f.getPath());
            for (int i = 0; i < ex.getTrackCount(); i++) {
                String m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if (m != null && m.startsWith("video/")) return true;
            }
            return false;
        } catch (IOException e) {
            return false;
        } finally {
            ex.release();
        }
    }

    // ---------------------------------------------------------------- watermark

    /**
     * @param source   the clean video the mark is drawn on
     * @param original run when the person wants the clean video back (null = there is no mark yet)
     */
    public void askWatermark(final Uri source, final String title, final Runnable original, final Done done) {
        final Watermark w = Watermark.load(act);
        View root = LayoutInflater.from(act).inflate(R.layout.dialog_watermark, null);
        final ImageView preview = (ImageView) root.findViewById(R.id.wPreview);
        final TextView kindText = (TextView) root.findViewById(R.id.wKindText);
        final TextView kindLogo = (TextView) root.findViewById(R.id.wKindLogo);
        final EditText text = (EditText) root.findViewById(R.id.wText);
        final TextView pick = (TextView) root.findViewById(R.id.wPickLogo);
        final LinearLayout positions = (LinearLayout) root.findViewById(R.id.wPositions);
        final LinearLayout sizes = (LinearLayout) root.findViewById(R.id.wSizes);
        final TextView opacityLabel = (TextView) root.findViewById(R.id.wOpacityLabel);
        final SeekBar opacity = (SeekBar) root.findViewById(R.id.wOpacity);
        final Bitmap[] frame = {null};

        final Runnable paint = new Runnable() {
            @Override public void run() {
                chip(kindText, !w.useLogo);
                chip(kindLogo, w.useLogo);
                text.setVisibility(w.useLogo ? View.GONE : View.VISIBLE);
                pick.setVisibility(w.useLogo ? View.VISIBLE : View.GONE);
                pick.setText(Watermark.logoFile(act).exists() ? "Change logo picture" : "Choose logo picture");
                for (int i = 0; i < positions.getChildCount(); i++) chip((TextView) positions.getChildAt(i), i == w.position);
                for (int i = 0; i < sizes.getChildCount(); i++) chip((TextView) sizes.getChildAt(i), i == w.size);
                opacityLabel.setText("OPACITY  " + w.opacity + "%");
                Bitmap f = frame[0];
                if (f == null) return;
                Bitmap shown = f.copy(Bitmap.Config.ARGB_8888, true);
                Bitmap m = w.render(act, f.getWidth(), f.getHeight());
                if (m != null) {
                    RectF r = w.place(f.getWidth(), f.getHeight(), m.getWidth(), m.getHeight());
                    new Canvas(shown).drawBitmap(m, null, r, new Paint(Paint.FILTER_BITMAP_FLAG));
                }
                preview.setImageBitmap(shown);
            }
        };

        for (int i = 0; i < Watermark.POSITIONS.length; i++) {
            final int k = i;
            addChoice(positions, Watermark.POSITIONS[i], new Runnable() {
                @Override public void run() { w.position = k; paint.run(); }
            });
        }
        for (int i = 0; i < Watermark.SIZES.length; i++) {
            final int k = i;
            addChoice(sizes, Watermark.SIZES[i], new Runnable() {
                @Override public void run() { w.size = k; paint.run(); }
            });
        }
        text.setText(w.text);
        text.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { w.text = s.toString(); paint.run(); }
        });
        opacity.setMax(80);
        opacity.setProgress(w.opacity - 20);
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { w.opacity = v + 20; paint.run(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        final Runnable choose = new Runnable() {
            @Override public void run() {
                pickLogo(new Runnable() {
                    @Override public void run() { w.useLogo = true; paint.run(); }
                });
            }
        };
        kindText.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) { w.useLogo = false; paint.run(); }
        });
        kindLogo.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) {
                w.useLogo = true;
                paint.run();
                if (!Watermark.logoFile(act).exists()) choose.run();
            }
        });
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View b) { choose.run(); }
        });
        paint.run();
        loadFrame(source, new FrameReady() {
            @Override public void onFrame(Bitmap b) { frame[0] = b; paint.run(); }
        });

        AlertDialog.Builder b = new AlertDialog.Builder(act)
                .setTitle(original == null ? "Add watermark" : "Change watermark")
                .setView(root)
                .setPositiveButton("Apply", null)
                .setNegativeButton("Cancel", null);
        if (original != null) {
            b.setNeutralButton("Remove it", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface di, int which) { original.run(); }
            });
        }
        final AlertDialog d = b.create();
        // Keep Apply visible above the keyboard.
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
        d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (w.useLogo && !Watermark.logoFile(act).exists()) { choose.run(); return; }
                if (!w.useLogo && w.text.trim().isEmpty()) {
                    text.setError("Type your name or page");
                    return;
                }
                w.save(act);
                d.dismiss();
                withStorage(new Runnable() {
                    @Override public void run() {
                        start("Adding watermark", title + " watermark", new Work() {
                            @Override public String run(File out, JobProgress p) throws Exception {
                                new Watermarker(act.getApplicationContext(), source, w, out, p).run();
                                return title;
                            }
                        }, done);
                    }
                });
            }
        });
    }

    private interface FrameReady {
        void onFrame(Bitmap b);
    }

    private void loadFrame(final Uri uri, final FrameReady ready) {
        final Context ctx = act.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                Bitmap b = null;
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(ctx, uri);
                    Bitmap f = r.getFrameAtTime(1000000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (f != null) {
                        float s = Math.min(1f, 720f / Math.max(f.getWidth(), f.getHeight()));
                        b = Bitmap.createScaledBitmap(f, Math.max(1, Math.round(f.getWidth() * s)),
                                Math.max(1, Math.round(f.getHeight() * s)), true);
                    }
                } catch (Exception e) {
                    // No preview; the watermark itself can still work.
                } finally {
                    try { r.release(); } catch (Exception ignored) { }
                }
                final Bitmap result = b;
                if (result == null) return;
                main.post(new Runnable() {
                    @Override public void run() { ready.onFrame(result); }
                });
            }
        }).start();
    }

    private void addChoice(LinearLayout row, String label, final Runnable tap) {
        TextView t = new TextView(act);
        t.setText(label);
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        lp.rightMargin = dp(8);
        row.addView(t, lp);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
    }

    private void chip(TextView t, boolean on) {
        t.setBackgroundResource(on ? R.drawable.btn_violet : R.drawable.chip_dark);
        t.setTextColor(on ? 0xFFFFFFFF : act.getResources().getColor(R.color.muted));
        t.setSelected(on);
    }

    private void pickLogo(Runnable then) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        afterLogo = then;
        try {
            act.startActivityForResult(i, REQ_LOGO);
        } catch (ActivityNotFoundException e) {
            message("No file picker found on this phone.");
        }
    }

    /** Keeps a copy of the chosen picture, so the logo works for every later video. */
    public void onLogoPicked(Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            decode(uri, o);
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2;
            Bitmap b = decode(uri, o);
            if (b == null) throw new IOException();
            FileOutputStream f = new FileOutputStream(Watermark.logoFile(act));
            try {
                b.compress(Bitmap.CompressFormat.PNG, 100, f);
            } finally {
                f.close();
            }
            if (afterLogo != null) afterLogo.run();
        } catch (Exception e) {
            message("That picture couldn't be opened. Try a PNG or JPG.");
        }
        afterLogo = null;
    }

    private Bitmap decode(Uri uri, BitmapFactory.Options o) throws IOException {
        InputStream in = act.getContentResolver().openInputStream(uri);
        try {
            return BitmapFactory.decodeStream(in, null, o);
        } finally {
            if (in != null) in.close();
        }
    }

    // ---------------------------------------------------------------- permission to save files

    private void withStorage(Runnable then) {
        if (Build.VERSION.SDK_INT < 23
                || act.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            then.run();
            return;
        }
        afterPermission = then;
        act.requestPermissions(new String[] {
                Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_STORAGE);
    }

    public void onPermissionResult(int[] results) {
        Runnable then = afterPermission;
        afterPermission = null;
        if (then == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            then.run();
        } else {
            message("Nodieu needs the storage permission to save the video on your phone. "
                    + "You can allow it in the phone's Settings, under Apps, Nodieu, Permissions.");
        }
    }

    // ---------------------------------------------------------------- running a job with a progress window

    private class Job implements JobProgress {
        volatile boolean cancelled;
        AlertDialog dialog;
        ProgressBar bar;
        TextView label;
        private int lastPercent = -2;
        private String lastDetail;

        @Override public boolean isCancelled() { return cancelled; }

        @Override public void onProgress(final int percent, final String detail) {
            if (percent == lastPercent && (detail == null || detail.equals(lastDetail))) return;
            lastPercent = percent;
            lastDetail = detail;
            main.post(new Runnable() {
                @Override public void run() {
                    bar.setIndeterminate(percent < 0);
                    if (percent >= 0) bar.setProgress(percent);
                    String s = percent >= 0 ? percent + "%" : "";
                    if (detail != null) s = s.isEmpty() ? detail : s + "  \u00B7  " + detail;
                    label.setText(s);
                }
            });
        }
    }

    private void start(String title, final String name, final Work work, final Done done) {
        if (job != null) return;
        final File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Nodieu");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            message("The Movies folder on this phone can't be used right now.");
            return;
        }
        final Job j = new Job();
        job = j;
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(16), dp(24), 0);
        j.bar = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
        j.bar.setIndeterminate(true);
        j.label = new TextView(act);
        j.label.setText("Starting\u2026");
        j.label.setPadding(0, dp(8), 0, 0);
        TextView stay = new TextView(act);
        stay.setText("Keep Nodieu open until it's done.");
        stay.setTextColor(act.getResources().getColor(R.color.muted));
        stay.setTextSize(12.5f);
        stay.setPadding(0, dp(8), 0, 0);
        box.addView(j.bar);
        box.addView(j.label);
        box.addView(stay);
        j.dialog = new AlertDialog.Builder(act)
                .setTitle(title)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) { stop(); }
                })
                .show();
        act.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // Turning the phone would restart the screen and lose the job.
        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LOCKED);

        final Context ctx = act.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                // The leading dot hides the unfinished file from the gallery.
                final File part = new File(dir, "." + System.currentTimeMillis() + ".part");
                String error = null;
                try {
                    String found = work.run(part, j);
                    if (j.cancelled) throw new JobProgress.Cancelled();
                    final String shown = cleanTitle(found == null || found.trim().isEmpty() ? name : found);
                    final File out = freeName(dir, cleanTitle(name.equals("video") ? shown : name), extension(part));
                    if (!part.renameTo(out)) throw new IOException("The finished video couldn't be saved.");
                    publish(ctx, j, out, shown, done);
                    return;
                } catch (JobProgress.Cancelled e) {
                    // The person asked for this; just tidy up below.
                } catch (java.net.UnknownHostException e) {
                    error = "No internet, or this site doesn't exist.";
                } catch (java.net.SocketTimeoutException e) {
                    error = "The site took too long to answer. Try again.";
                } catch (IOException e) {
                    error = e.getMessage();
                } catch (SecurityException e) {
                    error = "This video can't be opened anymore. It may have been moved or deleted.";
                } catch (Exception e) {
                    android.util.Log.w("Nodieu", "Job failed", e);
                }
                part.delete();
                if (j.cancelled) return;
                final String text = error != null ? error : "This phone couldn't process the video.";
                main.post(new Runnable() {
                    @Override public void run() {
                        if (!finish(j)) return;
                        message(text);
                    }
                });
            }
        }).start();
    }

    /** Adds the finished file to the phone's gallery; the link we get back is what other apps can open. */
    private void publish(Context ctx, final Job j, final File out, final String title, final Done done) {
        final long size = out.length();
        MediaScannerConnection.scanFile(ctx, new String[] {out.getPath()}, new String[] {out.getName().endsWith(".webm") ? "video/webm" : "video/mp4"},
                new MediaScannerConnection.OnScanCompletedListener() {
                    @Override public void onScanCompleted(String path, final Uri uri) {
                        main.post(new Runnable() {
                            @Override public void run() {
                                if (!finish(j)) return;
                                if (uri == null) {
                                    message("Saved in Movies/Nodieu as " + out.getName() + ". Add it with + to see it here.");
                                } else {
                                    done.onSaved(uri, title, size);
                                }
                            }
                        });
                    }
                });
    }

    /** Closes the progress window. False if this job was cancelled in the meantime. */
    private boolean finish(Job j) {
        if (job != j) return false;
        job = null;
        act.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        if (j.dialog != null) j.dialog.dismiss();
        return !act.isFinishing();
    }

    /** Stops the running job, if any. Its unfinished file is removed. */
    public void stop() {
        Job j = job;
        if (j == null) return;
        j.cancelled = true;
        finish(j);
    }

    // ---------------------------------------------------------------- helpers

    private static String cleanTitle(String s) {
        String t = s.replaceAll("(?i)\\.(mp4|m4v|mov|webm|mkv|3gp)$", "").replaceAll("\\s+", " ").trim();
        if (t.length() > 100) t = t.substring(0, 100).trim();
        return t.isEmpty() ? "Video" : t;
    }

    /** WebM files start with their own mark; everything else we make or save is MP4. */
    private static String extension(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            return in.read() == 0x1A && in.read() == 0x45 ? ".webm" : ".mp4";
        } finally {
            in.close();
        }
    }

    private static File freeName(File dir, String title, String ext) {
        String base = title.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", " ").replaceAll("^[. ]+|[. ]+$", "");
        // File names are limited to 255 bytes and one letter can take four.
        if (base.length() > 55) base = base.substring(0, 55).trim();
        if (base.isEmpty()) base = "Video";
        File f = new File(dir, base + ext);
        for (int i = 2; f.exists(); i++) f = new File(dir, base + " " + i + ext);
        return f;
    }

    private void message(String text) {
        new AlertDialog.Builder(act).setMessage(text).setPositiveButton("OK", null).show();
    }

    private int dp(int v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }
}
