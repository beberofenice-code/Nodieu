package com.nodieu.videonotebook;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Transcriber side screen (swipe left from home): paste or share a YouTube link and get the
 * video's script from its captions, optionally translated by YouTube to Tagalog or English.
 */
final class Transcriber {

    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final Pattern ID = Pattern.compile("(?:v=|youtu\\.be/|shorts/|live/|embed/|/v/)([A-Za-z0-9_-]{11})");

    /** One caption track of a video. */
    static class Track {
        String name, lang, url;
        boolean auto, translatable;
    }

    /** YouTube refused to share the captions with the app; the in-app viewer still works. */
    static class Blocked extends Exception {
        Blocked(String m) { super(m); }
    }

    /** One caption line. */
    static class Line {
        double start, dur;
        String text;
    }

    private final MainActivity act;
    private final App app;
    private final FrameLayout root;
    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout panel;
    private LinearLayout body;
    private Page ui;

    // Current state
    private EditText linkField;
    private TextView status;
    private ProgressBar spinner;
    private LinearLayout resultBox;
    private String videoId, videoTitle = "", channel = "";
    private List<Track> tracks = new ArrayList<Track>();
    private int trackIndex;
    private String translateTo = "";   // "" = original, "fil", "en"
    private List<Line> lines = new ArrayList<Line>();
    private boolean timestamps;
    private int busy;                   // increases with each request so old answers are ignored

    Transcriber(MainActivity act, FrameLayout root) {
        this.act = act;
        this.app = act;
        this.root = root;
    }

    boolean isOpen() { return panel != null; }

    // ------------------------------------------------------------------
    // Side screen
    // ------------------------------------------------------------------

    void open(String link) {
        if (panel == null) build();
        if (link != null && !link.trim().isEmpty()) {
            linkField.setText(link.trim());
            fetch();
        } else if (linkField.getText().length() == 0) {
            String clip = clipboardLink();
            if (clip != null) {
                linkField.setText(clip);
                status.setText("Link pasted from your clipboard. Tap Get transcript.");
            }
        }
    }

    private void build() {
        ui = new PageLike(act).page;
        panel = new FrameLayout(act);
        panel.setElevation(15);
        panel.setClickable(true);
        panel.setBackground(SphereMenu.homeBackground(act));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = ui.row();
        bar.setBackgroundColor((SphereMenu.homeTop(act) & 0x00FFFFFF) | 0xF2000000);
        bar.setPadding(dp(4), 0, dp(10), 0);
        ImageView back = ui.icon(R.drawable.ic_back, "Back to home");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { close(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(act);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(ui.text("Transcriber", 19, Page.TEXT, true));
        titles.addView(ui.text("Get the script of any video", 12, Page.LAVENDER, false));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(4);
        bar.addView(titles, tp);
        // Page dots: home ○ ● transcriber
        bar.addView(pageDots());
        col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

        ScrollView sv = new ScrollView(act);
        sv.setFillViewport(true);
        body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(14), dp(16), dp(60));
        sv.addView(body);
        col.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        panel.addView(col);

        buildBody();
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        panel.setTranslationX(root.getWidth() > 0 ? root.getWidth() : dp(400));
        panel.animate().translationX(0).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }

    void close() {
        final FrameLayout p = panel;
        if (p == null) return;
        panel = null;
        hideKeyboard(p);
        p.animate().translationX(p.getWidth()).setDuration(220).withEndAction(new Runnable() {
            @Override public void run() { root.removeView(p); }
        }).start();
    }

    private View pageDots() {
        LinearLayout dots = ui.row();
        for (int i = 0; i < 2; i++) {
            View d = new View(act);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(4));
            g.setColor(i == 1 ? 0xFFFFFFFF : 0x55FFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(i == 1 ? 18 : 7), dp(7));
            lp.leftMargin = dp(4);
            dots.addView(d, lp);
        }
        return dots;
    }

    // ------------------------------------------------------------------
    // Content
    // ------------------------------------------------------------------

    private void buildBody() {
        body.removeAllViews();

        LinearLayout card = ui.card(body);
        card.addView(ui.text("Video link", 14, Page.TEXT, true));
        TextView hint = ui.text("Paste a link from YouTube, Facebook, TikTok, Instagram\u2026 or tap Share \u2192 Nodieu in those apps.", 12.5f, Page.MUTED, false);
        hint.setPadding(0, dp(2), 0, dp(10));
        card.addView(hint);
        linkField = ui.field("https://youtu.be/\u2026", "", false, 1);
        linkField.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        linkField.setImeOptions(EditorInfo.IME_ACTION_GO);
        linkField.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, android.view.KeyEvent e) { fetch(); return true; }
        });
        card.addView(linkField);
        LinearLayout btns = ui.row();
        btns.setPadding(0, dp(10), 0, 0);
        btns.addView(ui.button("Paste", false, new Runnable() {
            @Override public void run() {
                String c = clipboardText();
                if (c == null || c.isEmpty()) { ui.toast("Your clipboard is empty"); return; }
                linkField.setText(c.trim());
                fetch();
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        gp.leftMargin = dp(10);
        btns.addView(ui.button("Get transcript", true, new Runnable() {
            @Override public void run() { fetch(); }
        }), gp);
        card.addView(btns);
        View pick = ui.button("Pick a video from my phone", false, new Runnable() {
            @Override public void run() { pickFile(); }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.topMargin = dp(8);
        card.addView(pick, pp);
        speechSettings(card);

        LinearLayout st = ui.row();
        st.setPadding(dp(2), dp(4), 0, dp(4));
        spinner = new ProgressBar(act);
        spinner.setVisibility(View.GONE);
        st.addView(spinner, new LinearLayout.LayoutParams(dp(20), dp(20)));
        status = ui.text("", 13, Page.LAVENDER, false);
        status.setPadding(dp(8), 0, 0, 0);
        st.addView(status);
        body.addView(st);

        resultBox = new LinearLayout(act);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(resultBox);

        buildHistory();
    }

    // ------------------------------------------------------------------
    // Fetching
    // ------------------------------------------------------------------

    static String videoIdOf(String link) {
        if (link == null) return null;
        String s = link.trim();
        if (s.matches("[A-Za-z0-9_-]{11}")) return s;
        Matcher m = ID.matcher(s);
        return m.find() ? m.group(1) : null;
    }

    private void fetch() {
        hideKeyboard(linkField);
        String link = linkField.getText().toString();
        final String id = videoIdOf(link);
        if (id == null) {
            String l = link.trim();
            if (l.isEmpty()) { setStatus(false, "Paste a video link first."); return; }
            Matcher m = Pattern.compile("https?://\\S+").matcher(l);   // shared text often has words around the link
            if (m.find()) l = m.group();
            else if (l.contains(" ") || !l.contains(".")) { setStatus(false, "That doesn\u2019t look like a link."); return; }
            transcribeLink(l);
            return;
        }
        videoId = id;
        translateTo = "";
        trackIndex = 0;
        resultBox.removeAllViews();
        setStatus(true, "Finding captions\u2026");
        final int req = ++busy;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final String[] info = new String[2];
                    final List<Track> found = loadTracks(id, info);
                    if (found.isEmpty()) throw new Exception("This video has no captions (not even automatic ones), so there is no script to get.");
                    // Prefer captions written by people over automatic ones.
                    int pick = 0;
                    for (int i = 0; i < found.size(); i++) if (!found.get(i).auto) { pick = i; break; }
                    final List<Line> got = loadLines(found.get(pick), "");
                    final int chosen = pick;
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (req != busy) return;
                            tracks = found;
                            trackIndex = chosen;
                            videoTitle = info[0] == null ? "YouTube video" : info[0];
                            channel = info[1] == null ? "" : info[1];
                            lines = got;
                            setStatus(false, "");
                            showResult();
                            saveHistory();
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (req != busy) return;
                            setStatus(false, friendly(e));
                            if (!(e instanceof java.net.UnknownHostException)) { offerPick(); offerViewer(id); }
                        }
                    });
                }
            }
        }).start();
    }

    // ------------------------------------------------------------------
    // Speech to text (any site, or a video on the phone)
    // ------------------------------------------------------------------

    private String sourceLabel = "";   // where an audio transcript came from, for history

    private void speechSettings(final LinearLayout card) {
        final LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(14), 0, 0);
        card.addView(box);
        fillSpeechSettings(box);
    }

    private void fillSpeechSettings(final LinearLayout box) {
        box.removeAllViews();
        boolean has = !AudioTranscribe.key(act).isEmpty();
        LinearLayout r = ui.row();
        r.addView(ui.text("Other sites & phone videos: ElevenLabs", 12.5f, Page.MUTED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView k = ui.text(has ? "Key \u2713 \u00B7 Change" : "Add key", 12.5f, has ? 0xFF86EFAC : Page.LAVENDER, true);
        k.setPadding(dp(8), dp(6), 0, dp(6));
        k.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { askKey(new Runnable() { @Override public void run() { fillSpeechSettings(box); } }); }
        });
        r.addView(k);
        box.addView(r);
        LinearLayout langs = ui.row();
        langs.addView(ui.text("Spoken in  ", 12.5f, Page.MUTED, false));
        String cur = AudioTranscribe.language(act);
        String[][] opts = {{"", "Auto"}, {"tgl", "Tagalog"}, {"eng", "English"}};
        for (final String[] o : opts) {
            langs.addView(chip(o[1], cur.equals(o[0]), new Runnable() {
                @Override public void run() { AudioTranscribe.setLanguage(act, o[0]); fillSpeechSettings(box); }
            }));
        }
        langs.setPadding(0, dp(4), 0, 0);
        box.addView(langs);
    }

    /** Asks for the ElevenLabs API key, then runs next. */
    private void askKey(final Runnable next) {
        final EditText f = ui.field("Paste your ElevenLabs API key", AudioTranscribe.key(act), false, 1);
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(6), dp(20), 0);
        TextView how = new TextView(act);
        how.setText("Get it at elevenlabs.io \u2192 your profile \u2192 API keys \u2192 Create (allow Speech to Text). "
                + "The free plan includes some minutes each month. The key stays on this phone and isn\u2019t put in backups.");
        how.setTextSize(13);
        how.setPadding(0, 0, 0, dp(10));
        box.addView(how);
        box.addView(f);
        new AlertDialog.Builder(act)
                .setTitle("ElevenLabs key")
                .setView(box)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        AudioTranscribe.setKey(act, f.getText().toString());
                        if (next != null) next.run();
                    }
                })
                .setNeutralButton("Open ElevenLabs", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        try {
                            act.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://elevenlabs.io/app/settings/api-keys")));
                        } catch (Exception e) { ui.toast("No browser found"); }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private interface Job { AudioTranscribe.Result run(AudioTranscribe.Progress p) throws Exception; }

    private void transcribeLink(final String link) {
        if (AudioTranscribe.key(act).isEmpty()) {
            askKey(new Runnable() {
                @Override public void run() { if (!AudioTranscribe.key(act).isEmpty()) { rebuildSettings(); transcribeLink(link); } }
            });
            return;
        }
        String host = android.net.Uri.parse(link.startsWith("http") ? link : "https://" + link).getHost();
        final String site = host == null ? "" : host.replaceFirst("^(www|m|web|mobile|vm|vt)\\.", "");
        runJob(site, link, new Job() {
            @Override public AudioTranscribe.Result run(AudioTranscribe.Progress p) throws Exception {
                return AudioTranscribe.fromLink(act, link, p);
            }
        });
    }

    /** A video picked in the app or shared to Nodieu from the gallery or another app. */
    void transcribeFile(final android.net.Uri uri) {
        if (panel == null) build();
        if (AudioTranscribe.key(act).isEmpty()) {
            askKey(new Runnable() {
                @Override public void run() { if (!AudioTranscribe.key(act).isEmpty()) { rebuildSettings(); transcribeFile(uri); } }
            });
            return;
        }
        final String name = fileName(uri);
        runJob("From your phone", name, new Job() {
            @Override public AudioTranscribe.Result run(AudioTranscribe.Progress p) throws Exception {
                AudioTranscribe.Result r = AudioTranscribe.fromVideo(act, uri, null, p);
                if (r.title.isEmpty()) r.title = name;
                return r;
            }
        });
    }

    private void rebuildSettings() {
        String keep = linkField.getText().toString();
        buildBody();
        linkField.setText(keep);
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("video/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/*", "audio/*"});
        app.startForResult(i, new App.Result() {
            @Override public void onResult(Intent data) {
                if (data != null && data.getData() != null) transcribeFile(data.getData());
            }
        });
    }

    private String fileName(android.net.Uri uri) {
        String n = null;
        try {
            android.database.Cursor c = act.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null) {
                if (c.moveToFirst()) n = c.getString(0);
                c.close();
            }
        } catch (Exception ignored) { }
        if (n == null) n = uri.getLastPathSegment();
        if (n == null) n = "Video";
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    private void runJob(final String site, final String source, final Job job) {
        videoId = null;
        tracks = new ArrayList<Track>();
        translateTo = "";
        resultBox.removeAllViews();
        setStatus(true, "Starting\u2026");
        final int req = ++busy;
        final AudioTranscribe.Progress progress = new AudioTranscribe.Progress() {
            @Override public void update(final String message) {
                main.post(new Runnable() {
                    @Override public void run() { if (req == busy) setStatus(true, message); }
                });
            }
        };
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final AudioTranscribe.Result r = job.run(progress);
                    if (r.lines.isEmpty()) throw new Exception("No speech was found in this video.");
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (req != busy) return;
                            videoTitle = r.title.isEmpty() ? site + " video" : r.title;
                            channel = site + (r.language.isEmpty() ? "" : "  \u00B7  " + langName(r.language));
                            lines = r.lines;
                            sourceLabel = source;
                            setStatus(false, "");
                            showResult();
                            saveHistory();
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (req != busy) return;
                            setStatus(false, friendly(e));
                            if (e instanceof AudioTranscribe.NoVideo) offerPick();
                        }
                    });
                }
            }
        }).start();
    }

    private static String langName(String code) {
        String c = code.toLowerCase(Locale.US);
        if (c.startsWith("tgl") || c.startsWith("fil") || c.equals("tl")) return "Tagalog";
        if (c.startsWith("en")) return "English";
        try { return new Locale(c).getDisplayLanguage(Locale.US); } catch (Exception e) { return code; }
    }

    /** When a site keeps its video private: download it in that app, then pick it here. */
    private void offerPick() {
        LinearLayout c = ui.card(resultBox);
        c.addView(ui.text("Use the downloaded video", 14, Page.TEXT, true));
        TextView t = ui.text("Save the video to your phone (in Facebook: \u22EF \u2192 Save video / Download; in TikTok: Share \u2192 Save video), "
                + "then pick it here. Nodieu takes out the audio and turns the speech into text.", 12.5f, Page.MUTED, false);
        t.setPadding(0, dp(2), 0, dp(10));
        c.addView(t);
        c.addView(ui.button("Pick the video", true, new Runnable() {
            @Override public void run() { pickFile(); }
        }));
    }

    /** When the app can't read the captions itself: open the video's YouTube page inside Nodieu. */
    private void offerViewer(final String id) {
        LinearLayout c = ui.card(resultBox);
        c.addView(ui.text("Open it here instead", 14, Page.TEXT, true));
        TextView t = ui.text("Opens the video inside Nodieu. Tap \u22EF or \u201C\u2026more\u201D under the video \u2192 Show transcript, "
                + "then long-press the text to select and copy it.", 12.5f, Page.MUTED, false);
        t.setPadding(0, dp(2), 0, dp(10));
        c.addView(t);
        c.addView(ui.button("Open video in Nodieu", true, new Runnable() {
            @Override public void run() { viewer(id); }
        }));
    }

    private void viewer(String id) {
        final android.app.Dialog d = new android.app.Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFF0F0F0F);
        LinearLayout bar = ui.row();
        bar.setPadding(dp(4), 0, dp(12), 0);
        ImageView back = ui.icon(R.drawable.ic_back, "Close");
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { d.dismiss(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        bar.addView(ui.text("Tap \u2026more \u2192 Show transcript", 13.5f, Page.LAVENDER, false));
        col.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        final android.webkit.WebView w = new android.webkit.WebView(act);
        w.getSettings().setJavaScriptEnabled(true);
        w.getSettings().setDomStorageEnabled(true);
        w.setWebViewClient(new android.webkit.WebViewClient());
        w.loadUrl("https://m.youtube.com/watch?v=" + id);
        col.addView(w, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.setContentView(col);
        d.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override public boolean onKey(DialogInterface di, int code, android.view.KeyEvent e) {
                if (code == android.view.KeyEvent.KEYCODE_BACK && e.getAction() == android.view.KeyEvent.ACTION_UP && w.canGoBack()) {
                    w.goBack();
                    return true;
                }
                return false;
            }
        });
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) { w.destroy(); }
        });
        d.show();
    }

    /** Reloads the text for another caption language or translation. */
    private void reload() {
        if (tracks.isEmpty()) return;
        final Track t = tracks.get(trackIndex);
        final String tl = translateTo;
        setStatus(true, tl.isEmpty() ? "Loading " + t.name + "\u2026" : "Translating\u2026");
        final int req = ++busy;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final List<Line> got = loadLines(t, tl);
                    main.post(new Runnable() {
                        @Override public void run() {
                            if (req != busy) return;
                            lines = got;
                            setStatus(false, "");
                            showResult();
                            saveHistory();
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override public void run() { if (req == busy) setStatus(false, friendly(e)); }
                    });
                }
            }
        }).start();
    }

    private static String friendly(Exception e) {
        String m = e.getMessage();
        if (e instanceof java.net.UnknownHostException) return "No internet connection. Check your Wi-Fi or data and try again.";
        if (e instanceof java.net.SocketTimeoutException) return "YouTube took too long to answer. Try again.";
        return m == null || m.isEmpty() ? "Couldn\u2019t get the transcript. Try again." : m;
    }

    /** Finds the caption tracks of a video. info gets {title, channel}. */
    static List<Track> loadTracks(String id, String[] info) throws Exception {
        String page = get("https://www.youtube.com/watch?v=" + id + "&hl=en");
        List<Track> out = new ArrayList<Track>();
        JSONObject player = null;

        // Read the player data inside the watch page (what a browser sees).
        String json = jsonAfter(page, "ytInitialPlayerResponse = ");
        if (json != null) {
            try { player = new JSONObject(json); } catch (Exception ignored) { }
        }
        if (player == null) {
            if (page.contains("unusual traffic")) {
                throw new Blocked("YouTube is asking for a robot check from this network. Try again later or on another network.");
            }
            throw new Exception("Couldn\u2019t read this YouTube video. Check the link.");
        }
        JSONObject details = player.optJSONObject("videoDetails");
        if (details != null) {
            info[0] = details.optString("title", null);
            info[1] = details.optString("author", null);
        }
        JSONObject status = player.optJSONObject("playabilityStatus");
        if (status != null && "ERROR".equals(status.optString("status"))) {
            throw new Exception("This video is unavailable (it may be private or deleted).");
        }
        if (status != null && "LOGIN_REQUIRED".equals(status.optString("status"))) {
            throw new Blocked("YouTube wants a sign-in check before sharing this video\u2019s captions"
                    + (status.optString("reason").toLowerCase(Locale.US).contains("age") ? " (it\u2019s age-restricted)." : "."));
        }
        JSONObject caps = player.optJSONObject("captions");
        JSONObject list = caps == null ? null : caps.optJSONObject("playerCaptionsTracklistRenderer");
        JSONArray arr = list == null ? null : list.optJSONArray("captionTracks");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Track t = new Track();
            t.url = o.optString("baseUrl").replace("\\u0026", "&");
            t.lang = o.optString("languageCode");
            JSONObject n = o.optJSONObject("name");
            String name = n == null ? t.lang : n.has("simpleText") ? n.optString("simpleText")
                    : n.optJSONArray("runs") != null ? n.optJSONArray("runs").optJSONObject(0).optString("text") : t.lang;
            t.auto = "asr".equals(o.optString("kind"));
            t.name = name.replace(" (auto-generated)", "") + (t.auto ? " (auto)" : "");
            t.translatable = o.optBoolean("isTranslatable", true);
            if (!t.url.isEmpty()) out.add(t);
        }
        return out;
    }

    /** Downloads and reads one caption track. tlang = "" for the original language. */
    static List<Line> loadLines(Track t, String tlang) throws Exception {
        String url = t.url.replaceAll("&fmt=[^&]*", "");
        if (!tlang.isEmpty()) url += "&tlang=" + tlang;
        String xml = get(url);
        if (xml.trim().isEmpty()) throw new Exception("YouTube sent an empty transcript. Try again in a moment.");
        List<Line> out = new ArrayList<Line>();
        XmlPullParser x = Xml.newPullParser();
        x.setInput(new StringReader(xml));
        Line cur = null;
        StringBuilder sb = null;
        for (int ev = x.getEventType(); ev != XmlPullParser.END_DOCUMENT; ev = x.next()) {
            if (ev == XmlPullParser.START_TAG) {
                String tag = x.getName();
                if ("text".equals(tag)) {           // classic format: <text start="1.2" dur="3.4">
                    cur = new Line();
                    cur.start = num(x.getAttributeValue(null, "start"), 0);
                    cur.dur = num(x.getAttributeValue(null, "dur"), 0);
                    sb = new StringBuilder();
                } else if ("p".equals(tag)) {        // srv3 format: <p t="1200" d="3400">
                    cur = new Line();
                    cur.start = num(x.getAttributeValue(null, "t"), 0) / 1000.0;
                    cur.dur = num(x.getAttributeValue(null, "d"), 0) / 1000.0;
                    sb = new StringBuilder();
                }
            } else if (ev == XmlPullParser.TEXT && sb != null) {
                sb.append(x.getText());
            } else if (ev == XmlPullParser.END_TAG && cur != null && ("text".equals(x.getName()) || "p".equals(x.getName()))) {
                String s = Html.fromHtml(sb.toString()).toString().replace('\n', ' ').replaceAll("\\s+", " ").trim();
                if (!s.isEmpty()) { cur.text = s; out.add(cur); }
                cur = null;
                sb = null;
            }
        }
        if (out.isEmpty()) throw new Exception("No text in this transcript.");
        return out;
    }

    private static double num(String s, double d) {
        try { return s == null ? d : Double.parseDouble(s); } catch (NumberFormatException e) { return d; }
    }

    /** The JSON object that starts right after marker in the page, found by matching braces. */
    private static String jsonAfter(String page, String marker) {
        int i = page.indexOf(marker);
        if (i < 0) return null;
        i = page.indexOf('{', i);
        if (i < 0) return null;
        int depth = 0;
        boolean str = false, esc = false;
        for (int j = i; j < page.length(); j++) {
            char c = page.charAt(j);
            if (str) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') str = false;
            } else if (c == '"') str = true;
            else if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return page.substring(i, j + 1);
        }
        return null;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Cookie", "CONSENT=YES+cb; SOCS=CAI");
        return read(c);
    }

    private static String read(HttpURLConnection c) throws Exception {
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        if (in != null) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
        }
        c.disconnect();
        if (code == 429) throw new Exception("YouTube says too many requests. Wait a few minutes and try again.");
        if (code >= 400) throw new Exception("YouTube answered with an error (" + code + "). Try again.");
        return buf.toString("UTF-8");
    }

    // ------------------------------------------------------------------
    // Result
    // ------------------------------------------------------------------

    private void showResult() {
        resultBox.removeAllViews();
        LinearLayout head = ui.card(resultBox);
        TextView t = ui.text(videoTitle, 16, Page.TEXT, true);
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(t);
        double end = lines.isEmpty() ? 0 : lines.get(lines.size() - 1).start + lines.get(lines.size() - 1).dur;
        String text = plainText();
        int words = text.trim().isEmpty() ? 0 : text.trim().split("\\s+").length;
        head.addView(ui.text((channel.isEmpty() ? "" : channel + "  \u00B7  ") + stamp(end) + "  \u00B7  " + words + " words", 12, Page.MUTED, false));

        // Caption language chips
        if (tracks.size() > 1) {
            ui.section(resultBox, "Caption language");
            HorizontalScrollView hs = new HorizontalScrollView(act);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = ui.row();
            for (int i = 0; i < tracks.size(); i++) {
                final int idx = i;
                chips.addView(chip(tracks.get(i).name, i == trackIndex, new Runnable() {
                    @Override public void run() { trackIndex = idx; reload(); }
                }));
            }
            hs.addView(chips);
            resultBox.addView(hs);
        }
        // Translation chips (YouTube's own machine translation)
        if (!tracks.isEmpty() && tracks.get(trackIndex).translatable) {
            ui.section(resultBox, "Translate (by YouTube)");
            LinearLayout chips = ui.row();
            String[][] opts = {{"", "Original"}, {"fil", "Tagalog"}, {"en", "English"}};
            for (final String[] o : opts) {
                chips.addView(chip(o[1], translateTo.equals(o[0]), new Runnable() {
                    @Override public void run() { translateTo = o[0]; reload(); }
                }));
            }
            resultBox.addView(chips);
        }

        // Actions
        ui.section(resultBox, "Script");
        LinearLayout act1 = ui.row();
        act1.addView(ui.button("Copy", true, new Runnable() {
            @Override public void run() { ui.copy(currentText(), "Script"); }
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        act1.addView(ui.button("Save to Studio", false, new Runnable() {
            @Override public void run() { saveToStudio(); }
        }), margin(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f)));
        resultBox.addView(act1);
        LinearLayout act2 = ui.row();
        act2.setPadding(0, dp(8), 0, 0);
        act2.addView(ui.button("Share", false, new Runnable() {
            @Override public void run() {
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, videoTitle).putExtra(Intent.EXTRA_TEXT, currentText());
                act.startActivity(Intent.createChooser(i, "Share script"));
            }
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        act2.addView(ui.button(".txt", false, new Runnable() {
            @Override public void run() { saveFile(safeName() + ".txt", "text/plain", currentText()); }
        }), margin(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)));
        act2.addView(ui.button(".srt", false, new Runnable() {
            @Override public void run() { saveFile(safeName() + ".srt", "application/x-subrip", srt()); }
        }), margin(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)));
        resultBox.addView(act2);

        // Text
        LinearLayout tc = ui.card(resultBox);
        ((LinearLayout.LayoutParams) tc.getLayoutParams()).topMargin = dp(12);
        LinearLayout tr = ui.row();
        tr.addView(ui.text(timestamps ? "With timestamps" : "Plain text", 12.5f, Page.MUTED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sw = ui.text(timestamps ? "Hide times" : "Show times", 12.5f, Page.LAVENDER, true);
        sw.setPadding(dp(8), dp(4), 0, dp(8));
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { timestamps = !timestamps; showResult(); }
        });
        tr.addView(sw);
        tc.addView(tr);
        TextView body = ui.text(currentText(), 15, 0xFFEDEAF7, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(0, 1.25f);
        tc.addView(body);
    }

    private LinearLayout.LayoutParams margin(LinearLayout.LayoutParams lp) { lp.leftMargin = dp(8); return lp; }

    private TextView chip(String label, boolean on, final Runnable r) {
        TextView c = ui.text(label, 13, on ? 0xFFFFFFFF : Page.MUTED, on);
        c.setPadding(dp(12), dp(7), dp(12), dp(7));
        c.setBackground(ui.chipBg(Page.VIOLET, on));
        c.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { r.run(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        c.setLayoutParams(lp);
        return c;
    }

    private String currentText() { return timestamps ? timedText() : plainText(); }

    /** Caption lines joined into readable paragraphs (a new paragraph after a long pause). */
    String plainText() {
        StringBuilder sb = new StringBuilder();
        double lastEnd = 0;
        for (Line l : lines) {
            if (sb.length() > 0) sb.append(l.start - lastEnd > 2.0 ? "\n\n" : " ");
            sb.append(l.text);
            lastEnd = l.start + l.dur;
        }
        return sb.toString().replaceAll(" +", " ").trim();
    }

    private String timedText() {
        StringBuilder sb = new StringBuilder();
        for (Line l : lines) sb.append('[').append(stamp(l.start)).append("] ").append(l.text).append('\n');
        return sb.toString().trim();
    }

    private String srt() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            double end = l.start + l.dur;
            if (i + 1 < lines.size()) end = Math.min(end, lines.get(i + 1).start);
            if (end <= l.start) end = l.start + 1;
            sb.append(i + 1).append('\n').append(srtTime(l.start)).append(" --> ").append(srtTime(end)).append('\n')
                    .append(l.text).append("\n\n");
        }
        return sb.toString();
    }

    private static String srtTime(double s) {
        long ms = Math.round(s * 1000);
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", ms / 3600000, (ms / 60000) % 60, (ms / 1000) % 60, ms % 1000);
    }

    static String stamp(double s) {
        long t = (long) s;
        return t >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", t / 3600, (t / 60) % 60, t % 60)
                : String.format(Locale.US, "%d:%02d", t / 60, t % 60);
    }

    private String safeName() {
        String n = videoTitle.replaceAll("[\\\\/:*?\"<>|]", "").trim();
        if (n.length() > 60) n = n.substring(0, 60);
        return n.isEmpty() ? "transcript" : n;
    }

    private void saveFile(String name, String mime, final String content) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        app.startForResult(i, new App.Result() {
            @Override public void onResult(Intent data) {
                if (data == null || data.getData() == null) return;
                OutputStream out = null;
                try {
                    out = act.getContentResolver().openOutputStream(data.getData(), "w");
                    if (out == null) throw new java.io.IOException();
                    out.write(content.getBytes("UTF-8"));
                    ui.toast("Saved \u2713");
                } catch (Exception e) {
                    ui.toast("Couldn\u2019t save the file");
                } finally {
                    try { if (out != null) out.close(); } catch (Exception ignored) { }
                }
            }
        });
    }

    /** Puts the script into a video's Studio (original script, or the dub lines when translated). */
    private void saveToStudio() {
        final List<VideoItem> list = new ArrayList<VideoItem>();
        List<String> labels = new ArrayList<String>();
        for (Folder f : app.folders()) {
            if (f.archived) continue;
            for (VideoItem v : app.inFolder(f.id)) { list.add(v); labels.add(v.title + "  \u2014  " + f.name); }
        }
        for (VideoItem v : app.inFolder("")) { list.add(v); labels.add(v.title + "  \u2014  Unsorted"); }
        if (list.isEmpty()) { ui.toast("Add a video to a folder first"); return; }
        final boolean asDub = !translateTo.isEmpty();
        new AlertDialog.Builder(act)
                .setTitle(asDub ? "Save as dub lines of\u2026" : "Save as script of\u2026")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        final VideoItem v = list.get(which);
                        final String text = plainText();
                        String old = asDub ? v.translation : v.script;
                        Runnable put = new Runnable() {
                            @Override public void run() {
                                if (asDub) v.translation = text; else v.script = text;
                                if (v.stage == 0 && !v.published) v.stage = asDub ? 2 : 1;
                                app.saveAll();
                                ui.toast("Saved to \u201C" + v.title + "\u201D");
                            }
                        };
                        if (old == null || old.trim().isEmpty()) { put.run(); return; }
                        final Runnable fput = put;
                        new AlertDialog.Builder(act)
                                .setTitle("Replace the existing text?")
                                .setMessage("\u201C" + v.title + "\u201D already has " + (asDub ? "dub lines" : "a script") + ".")
                                .setPositiveButton("Replace", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d2, int w) { fput.run(); }
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------
    // History (last 20 transcripts, kept on the phone)
    // ------------------------------------------------------------------

    private SharedPreferences prefs() { return act.getSharedPreferences("nodieu_transcripts", Context.MODE_PRIVATE); }

    private JSONArray history() {
        try { return new JSONArray(prefs().getString("list", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private void saveHistory() {
        try {
            JSONArray old = history();
            JSONArray out = new JSONArray();
            JSONObject o = new JSONObject();
            String hid = videoId != null ? videoId : "a" + (sourceLabel + videoTitle).hashCode();
            o.put("id", hid);
            if (videoId == null) {
                o.put("audio", true);
                JSONArray ls = new JSONArray();
                for (Line l : lines) ls.put(new JSONArray().put(l.start).put(l.dur).put(l.text));
                o.put("lines", ls);
            }
            o.put("title", videoTitle);
            o.put("channel", channel);
            o.put("at", System.currentTimeMillis());
            out.put(o);
            for (int i = 0; i < old.length() && out.length() < 20; i++) {
                if (!hid.equals(old.getJSONObject(i).optString("id"))) out.put(old.getJSONObject(i));
            }
            prefs().edit().putString("list", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Shows a saved speech-to-text transcript again (no new ElevenLabs minutes used). */
    private void showSaved(JSONObject o) {
        busy++;
        videoId = null;
        tracks = new ArrayList<Track>();
        translateTo = "";
        videoTitle = o.optString("title");
        channel = o.optString("channel");
        sourceLabel = "";
        lines = new ArrayList<Line>();
        JSONArray ls = o.optJSONArray("lines");
        for (int i = 0; ls != null && i < ls.length(); i++) {
            JSONArray a = ls.optJSONArray(i);
            if (a == null) continue;
            Line l = new Line();
            l.start = a.optDouble(0, 0);
            l.dur = a.optDouble(1, 0);
            l.text = a.optString(2);
            lines.add(l);
        }
        setStatus(false, "");
        showResult();
        if (panel != null) ((ScrollView) body.getParent()).smoothScrollTo(0, resultBox.getTop());
    }

    private void buildHistory() {
        JSONArray h = history();
        if (h.length() == 0) return;
        ui.section(body, "Recent");
        for (int i = 0; i < h.length(); i++) {
            final JSONObject o = h.optJSONObject(i);
            if (o == null) continue;
            LinearLayout r = ui.card(body);
            TextView t = ui.text(o.optString("title"), 14, Page.TEXT, true);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(t);
            String ch = o.optString("channel");
            r.addView(ui.text((ch.isEmpty() ? "" : ch + "  \u00B7  ") + DateFormat.format("MMM d", o.optLong("at")), 12, Page.MUTED, false));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (o.optBoolean("audio")) { showSaved(o); return; }
                    linkField.setText("https://youtu.be/" + o.optString("id"));
                    fetch();
                }
            });
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private void setStatus(boolean working, String s) {
        spinner.setVisibility(working ? View.VISIBLE : View.GONE);
        status.setText(s);
        status.setTextColor(working ? Page.LAVENDER : 0xFFFCA5A5);
        if (!working && s.startsWith("Link pasted")) status.setTextColor(Page.LAVENDER);
    }

    private String clipboardText() {
        ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null || !cm.hasPrimaryClip()) return null;
        ClipData c = cm.getPrimaryClip();
        if (c == null || c.getItemCount() == 0) return null;
        CharSequence t = c.getItemAt(0).coerceToText(act);
        return t == null ? null : t.toString();
    }

    private String clipboardLink() {
        String c = clipboardText();
        return c != null && videoIdOf(c) != null && c.contains("you") ? c.trim() : null;
    }

    private void hideKeyboard(View v) {
        InputMethodManager im = (InputMethodManager) act.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null && v != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
    }

    private int dp(float v) { return (int) (v * act.getResources().getDisplayMetrics().density + 0.5f); }

    /** Borrows Page's building blocks without opening a page. */
    private static final class PageLike {
        final Page page;
        PageLike(android.app.Activity a) { page = new Page(a, "", null, false); }
    }
}
