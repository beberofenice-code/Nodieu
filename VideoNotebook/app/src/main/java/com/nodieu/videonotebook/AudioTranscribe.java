package com.nodieu.videonotebook;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.text.Html;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Speech-to-text for any video: gets the video (from a link or a file on the phone), takes out
 * just the audio, and sends it to ElevenLabs Speech to Text (Scribe). Runs on a background thread.
 */
final class AudioTranscribe {

    interface Progress { void update(String message); }

    static final String PREFS = "nodieu_transcripts";
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final long MAX_BYTES = 1000L * 1024 * 1024;   // ElevenLabs accepts files up to about 1 GB

    /** What came back: a title (may be empty) and the timed lines. */
    static final class Result {
        String title = "";
        String language = "";
        List<Transcriber.Line> lines = new ArrayList<Transcriber.Line>();
    }

    /** The video could not be taken from the link; the person can pick a downloaded file instead. */
    static final class NoVideo extends Exception {
        NoVideo(String m) { super(m); }
    }

    // ------------------------------------------------------------------
    // Key (kept on this phone only; not part of backups)
    // ------------------------------------------------------------------

    static String key(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("elKey", "");
    }

    static void setKey(Context c, String k) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("elKey", k == null ? "" : k.trim()).apply();
    }

    /** "" = detect automatically, "tgl" = Tagalog, "eng" = English. */
    static String language(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("lang", "");
    }

    static void setLanguage(Context c, String l) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("lang", l).apply();
    }

    // ------------------------------------------------------------------
    // From a link
    // ------------------------------------------------------------------

    static Result fromLink(Context c, String link, Progress p) throws Exception {
        String url = link.trim();
        if (!url.startsWith("http")) url = "https://" + url;
        String title = "";
        String media;
        if (isMediaFile(url)) {
            media = url;
        } else {
            p.update("Opening the link\u2026");
            String page;
            try {
                page = get(url);
            } catch (java.net.UnknownHostException e) {
                throw e;
            } catch (Exception e) {
                throw new NoVideo("This site didn\u2019t open the link for the app.");
            }
            title = metaContent(page, "og:title");
            media = findVideoUrl(page);
            if (media == null) {
                throw new NoVideo("This site keeps the video private from other apps (it may need you to be logged in).");
            }
        }
        File dl = new File(c.getCacheDir(), "transcribe_dl");
        download(media, url, dl, p);
        try {
            Result r = fromVideo(c, Uri.fromFile(dl), dl, p);
            if (r.title.isEmpty()) r.title = title;
            return r;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            dl.delete();
        }
    }

    private static boolean isMediaFile(String url) {
        String path = Uri.parse(url).getPath();
        path = path == null ? "" : path.toLowerCase(Locale.US);
        return path.endsWith(".mp4") || path.endsWith(".m4a") || path.endsWith(".mp3") || path.endsWith(".mov")
                || path.endsWith(".webm") || path.endsWith(".wav") || path.endsWith(".aac") || path.endsWith(".ogg");
    }

    /** Looks for the video file a page shares publicly (Open Graph tags and common page data). */
    static String findVideoUrl(String page) {
        String[] metas = {"og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream"};
        for (String m : metas) {
            String v = metaContent(page, m);
            if (!v.isEmpty() && v.startsWith("http") && !v.contains("youtube.com/embed") && !v.endsWith(".swf")) return v;
        }
        String[] keys = {"browser_native_hd_url", "browser_native_sd_url", "playable_url_quality_hd", "playable_url",
                "hd_src", "sd_src", "video_url", "playAddr", "downloadAddr", "contentUrl"};
        for (String k : keys) {
            Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"(https?:[^\"]+)\"").matcher(page);
            if (m.find()) return unescape(m.group(1));
        }
        return null;
    }

    private static String metaContent(String page, String prop) {
        Matcher m = Pattern.compile("<meta[^>]+(?:property|name)=\"" + Pattern.quote(prop) + "\"[^>]*>", Pattern.CASE_INSENSITIVE).matcher(page);
        if (!m.find()) return "";
        Matcher c = Pattern.compile("content=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE).matcher(m.group());
        return c.find() ? Html.fromHtml(c.group(1)).toString().trim() : "";
    }

    private static String unescape(String s) {
        s = s.replace("\\/", "/");
        Matcher m = Pattern.compile("\\\\u([0-9a-fA-F]{4})").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1), 16))));
        m.appendTail(sb);
        return sb.toString().replace("&amp;", "&");
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        int code = c.getResponseCode();
        if (code >= 400) { c.disconnect(); throw new Exception("HTTP " + code); }
        return readAll(c.getInputStream());
    }

    private static void download(String media, String referer, File out, Progress p) throws Exception {
        p.update("Getting the video\u2026");
        HttpURLConnection c = (HttpURLConnection) new URL(media).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Referer", referer);
        int code = c.getResponseCode();
        if (code >= 400) {
            c.disconnect();
            throw new NoVideo("The site didn\u2019t let the app download the video (" + code + ").");
        }
        String type = c.getContentType() == null ? "" : c.getContentType().toLowerCase(Locale.US);
        if (type.startsWith("text/")) {
            c.disconnect();
            throw new NoVideo("The link opened a web page, not a video.");
        }
        long total = c.getContentLength();
        if (total > MAX_BYTES) { c.disconnect(); throw new Exception("This video is too big (over 1 GB)."); }
        InputStream in = c.getInputStream();
        OutputStream o = new FileOutputStream(out);
        byte[] b = new byte[65536];
        long done = 0, lastShown = 0;
        int n;
        try {
            while ((n = in.read(b)) > 0) {
                o.write(b, 0, n);
                done += n;
                if (done > MAX_BYTES) throw new Exception("This video is too big (over 1 GB).");
                if (done - lastShown > 512 * 1024) {
                    lastShown = done;
                    p.update("Getting the video\u2026 " + mb(done) + (total > 0 ? " of " + mb(total) : ""));
                }
            }
        } finally {
            o.close();
            in.close();
            c.disconnect();
        }
    }

    // ------------------------------------------------------------------
    // From a video on the phone
    // ------------------------------------------------------------------

    /** file is a copy already on disk (or null for a picked/shared video). */
    static Result fromVideo(Context c, Uri uri, File file, Progress p) throws Exception {
        String key = key(c);
        if (key.isEmpty()) throw new Exception("Add your ElevenLabs key first.");
        p.update("Taking out the audio\u2026");
        File audio = new File(c.getCacheDir(), "transcribe_audio.m4a");
        File upload;
        String mime;
        File copy = null;
        if (extractAudio(c, uri, audio)) {
            upload = audio;
            mime = "audio/mp4";
        } else if (file != null) {
            upload = file;
            mime = "video/mp4";
        } else {
            // Couldn't separate the audio: send the whole video instead.
            copy = new File(c.getCacheDir(), "transcribe_copy");
            InputStream in = c.getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("Couldn\u2019t open this video.");
            OutputStream o = new FileOutputStream(copy);
            byte[] b = new byte[65536];
            int n;
            long done = 0;
            try {
                while ((n = in.read(b)) > 0) {
                    o.write(b, 0, n);
                    if ((done += n) > MAX_BYTES) throw new Exception("This video is too big (over 1 GB).");
                }
            } finally {
                o.close();
                in.close();
            }
            upload = copy;
            mime = c.getContentResolver().getType(uri) == null ? "video/mp4" : c.getContentResolver().getType(uri);
        }
        try {
            return scribe(key, upload, mime, language(c), p);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            audio.delete();
            if (copy != null) //noinspection ResultOfMethodCallIgnored
                copy.delete();
        }
    }

    /** Copies the AAC audio track into an .m4a without re-encoding. False if not possible. */
    static boolean extractAudio(Context c, Uri uri, File out) {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mux = null;
        boolean started = false;
        try {
            ex.setDataSource(c, uri, null);
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    if (!"audio/mp4a-latm".equals(mime)) return false;
                    track = i;
                    fmt = f;
                    break;
                }
            }
            if (track < 0) return false;
            ex.selectTrack(track);
            mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int t = mux.addTrack(fmt);
            mux.start();
            started = true;
            int size = fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) ? fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 0;
            ByteBuffer buf = ByteBuffer.allocate(Math.max(size, 256 * 1024));
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int samples = 0;
            while (true) {
                int n = ex.readSampleData(buf, 0);
                if (n < 0) break;
                info.offset = 0;
                info.size = n;
                info.presentationTimeUs = ex.getSampleTime();
                info.flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                mux.writeSampleData(t, buf, info);
                samples++;
                ex.advance();
            }
            mux.stop();
            started = false;
            return samples > 0 && out.length() > 0;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (mux != null) { if (started) mux.stop(); mux.release(); } } catch (Exception ignored) { }
            ex.release();
        }
    }

    // ------------------------------------------------------------------
    // ElevenLabs Speech to Text
    // ------------------------------------------------------------------

    private static Result scribe(String key, File f, String mime, String lang, Progress p) throws Exception {
        String[] models = {"scribe_v1", "scribe_v2"};
        Exception last = null;
        for (String model : models) {
            try {
                return parse(new JSONObject(upload(key, f, mime, lang, model, p)));
            } catch (WrongModel e) {
                last = e;   // try the next model name
            }
        }
        throw new Exception("ElevenLabs didn\u2019t accept the request: " + (last == null ? "" : last.getMessage()));
    }

    private static final class WrongModel extends Exception {
        WrongModel(String m) { super(m); }
    }

    private static String upload(String key, File f, String mime, String lang, String model, Progress p) throws Exception {
        String boundary = "----nodieu" + System.currentTimeMillis();
        StringBuilder head = new StringBuilder();
        field(head, boundary, "model_id", model);
        field(head, boundary, "timestamps_granularity", "word");
        field(head, boundary, "tag_audio_events", "false");
        if (!lang.isEmpty()) field(head, boundary, "language_code", lang);
        head.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"file\"; filename=\"").append(f.getName()).append("\"\r\n")
                .append("Content-Type: ").append(mime).append("\r\n\r\n");
        byte[] pre = head.toString().getBytes("UTF-8");
        byte[] post = ("\r\n--" + boundary + "--\r\n").getBytes("UTF-8");
        long len = pre.length + f.length() + post.length;

        HttpURLConnection c = (HttpURLConnection) new URL("https://api.elevenlabs.io/v1/speech-to-text").openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(15 * 60 * 1000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("xi-api-key", key);
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        if (len < Integer.MAX_VALUE) c.setFixedLengthStreamingMode((int) len); else c.setChunkedStreamingMode(65536);
        OutputStream o = c.getOutputStream();
        o.write(pre);
        InputStream in = new FileInputStream(f);
        byte[] b = new byte[65536];
        long sent = 0, shown = 0;
        int n;
        try {
            while ((n = in.read(b)) > 0) {
                o.write(b, 0, n);
                sent += n;
                if (sent - shown > 256 * 1024) {
                    shown = sent;
                    p.update("Uploading the audio\u2026 " + (int) (100 * sent / Math.max(1, f.length())) + "%");
                }
            }
        } finally {
            in.close();
        }
        o.write(post);
        o.close();
        p.update("Transcribing\u2026 (a 10-minute video takes about a minute)");

        int code = c.getResponseCode();
        String body = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();
        if (code < 400) return body;
        String msg = detail(body);
        if (code == 401) throw new Exception("ElevenLabs didn\u2019t accept your key. Check it under \u201CElevenLabs key\u201D.");
        if (code == 402 || msg.toLowerCase(Locale.US).contains("quota") || msg.toLowerCase(Locale.US).contains("credit")) {
            throw new Exception("Your ElevenLabs plan is out of transcription minutes. " + msg);
        }
        if (code == 429) throw new Exception("ElevenLabs is busy. Wait a minute and try again.");
        if ((code == 400 || code == 422) && msg.toLowerCase(Locale.US).contains("model")) throw new WrongModel(msg);
        throw new Exception("ElevenLabs error (" + code + "). " + msg);
    }

    private static void field(StringBuilder sb, String boundary, String name, String value) {
        sb.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n")
                .append(value).append("\r\n");
    }

    private static String detail(String body) {
        try {
            JSONObject o = new JSONObject(body);
            Object d = o.opt("detail");
            if (d instanceof JSONObject) return ((JSONObject) d).optString("message", d.toString());
            if (d instanceof JSONArray && ((JSONArray) d).length() > 0) {
                JSONObject first = ((JSONArray) d).optJSONObject(0);
                return first == null ? d.toString() : first.optString("msg", first.toString());
            }
            if (d != null) return d.toString();
        } catch (Exception ignored) { }
        return body == null ? "" : body.length() > 200 ? body.substring(0, 200) : body;
    }

    /** Groups ElevenLabs' timed words into readable caption lines. */
    static Result parse(JSONObject o) {
        Result r = new Result();
        r.language = o.optString("language_code", "");
        JSONArray words = o.optJSONArray("words");
        if (words == null || words.length() == 0) {
            String text = o.optString("text", "").trim();
            if (!text.isEmpty()) {
                Transcriber.Line l = new Transcriber.Line();
                l.text = text;
                r.lines.add(l);
            }
            return r;
        }
        StringBuilder cur = new StringBuilder();
        double start = -1, end = 0;
        for (int i = 0; i < words.length(); i++) {
            JSONObject w = words.optJSONObject(i);
            if (w == null) continue;
            String type = w.optString("type", "word");
            String t = w.optString("text", "");
            if ("spacing".equals(type)) {
                if (cur.length() > 0) cur.append(' ');
                continue;
            }
            if (!"word".equals(type)) continue;
            double ws = w.optDouble("start", end), we = w.optDouble("end", ws);
            boolean pause = start >= 0 && ws - end > 1.2;
            if (start >= 0 && (pause || ws - start > 6.5 || cur.length() > 72)) {
                add(r.lines, cur, start, end);
                cur.setLength(0);
                start = -1;
            }
            if (start < 0) start = ws;
            cur.append(t);
            end = we;
            String trimmed = t.trim();
            if (cur.length() > 28 && (trimmed.endsWith(".") || trimmed.endsWith("?") || trimmed.endsWith("!"))) {
                add(r.lines, cur, start, end);
                cur.setLength(0);
                start = -1;
            }
        }
        if (start >= 0) add(r.lines, cur, start, end);
        return r;
    }

    private static void add(List<Transcriber.Line> out, StringBuilder text, double start, double end) {
        String s = text.toString().replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) return;
        Transcriber.Line l = new Transcriber.Line();
        l.start = start;
        l.dur = Math.max(0.3, end - start);
        l.text = s;
        out.add(l);
    }

    // ------------------------------------------------------------------

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        in.close();
        return buf.toString("UTF-8");
    }

    private static String mb(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
    }
}
