package com.nodieu.videonotebook;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Saves a video from a link. Works with links straight to a video file, Google Drive and Dropbox share
 * links, and web pages that openly name their video file (og:video or a video tag).
 */
public class LinkDownloader {
    private static final int MAX_PAGE = 3 * 1024 * 1024;
    private static final Pattern LINK = Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern DRIVE =
            Pattern.compile("drive\\.google\\.com/(?:file/d/|(?:open|uc)\\?(?:[^#]*&)?id=)([A-Za-z0-9_-]+)");
    private static final Pattern TAG = Pattern.compile("<(meta|video|source|title)\\b([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTR =
            Pattern.compile("([a-zA-Z:-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))");

    private final JobProgress progress;
    /** A readable name for the video, known after download() starts receiving it. */
    public String title = "";

    public LinkDownloader(JobProgress progress) {
        this.progress = progress;
    }

    /** Finds the link in pasted text ("Look at this! https://..."), or null. */
    public static String findLink(String text) {
        if (text == null) return null;
        Matcher m = LINK.matcher(text);
        if (m.find()) return m.group().replaceAll("[.,;!)\\]]+$", "");
        String t = text.trim();
        return t.matches("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+/\\S+") ? "https://" + t : null;
    }

    /** Share links from Drive and Dropbox open a preview page; turn them into the file itself. */
    static String directLink(String link) {
        Matcher d = DRIVE.matcher(link);
        if (d.find()) return "https://drive.usercontent.google.com/download?id=" + d.group(1) + "&export=download&confirm=t";
        if (link.matches("(?i)https?://(www\\.)?dropbox\\.com/.*")) {
            String s = link.replaceAll("([?&])dl=0", "$1dl=1");
            return s.contains("dl=1") ? s : s + (s.contains("?") ? "&" : "?") + "dl=1";
        }
        return link;
    }

    /** Downloads the video behind the link into this file. */
    public void download(String link, File out) throws IOException {
        HttpURLConnection c = open(directLink(link));
        try {
            if (isPage(c)) {
                String base = c.getURL().toString();
                String found = videoInPage(readPage(c), base);
                c.disconnect();
                if (found == null) throw new IOException(noVideo(base));
                c = open(found);
                if (isPage(c)) throw new IOException(noVideo(base));
            }
            String type = type(c);
            String path = c.getURL().getPath().toLowerCase(Locale.US);
            if (type.contains("mpegurl") || type.contains("dash+xml") || path.endsWith(".m3u8") || path.endsWith(".mpd")) {
                throw new IOException("This link is a live stream playlist, not a video file, so it can't be saved.");
            }
            if (type.startsWith("image/") || type.startsWith("audio/") || type.startsWith("text/") || type.contains("json")) {
                throw new IOException("This link is not a video.");
            }
            if (title.isEmpty()) title = fileName(c);
            save(c, out);
        } finally {
            c.disconnect();
        }
    }

    private void save(HttpURLConnection c, File out) throws IOException {
        long total = -1;
        try {
            total = Long.parseLong(c.getHeaderField("Content-Length"));
        } catch (NumberFormatException ignored) { }
        if (total > 0 && total + 20L * 1024 * 1024 > out.getParentFile().getUsableSpace()) {
            throw new IOException("Not enough free space on this phone for this video.");
        }
        InputStream in = c.getInputStream();
        FileOutputStream f = new FileOutputStream(out);
        long done = 0;
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            long lastShown = 0;
            while ((n = in.read(buf)) > 0) {
                if (progress.isCancelled()) throw new JobProgress.Cancelled();
                f.write(buf, 0, n);
                done += n;
                long now = System.currentTimeMillis();
                if (now - lastShown > 200) {
                    lastShown = now;
                    String mb = String.format(Locale.US, "%.1f MB", done / 1048576f);
                    if (total > 0) {
                        progress.onProgress((int) (done * 100 / total), mb + String.format(Locale.US, " of %.1f MB", total / 1048576f));
                    } else {
                        progress.onProgress(-1, mb);
                    }
                }
            }
        } finally {
            f.close();
            in.close();
        }
        if (done == 0 || (total > 0 && done < total)) {
            throw new IOException("The download was cut off. Check your internet and try again.");
        }
    }

    /** Opens the link, following redirects ourselves so every hop stays on https. */
    private HttpURLConnection open(String link) throws IOException {
        URL url = secure(link);
        for (int hop = 0; hop < 10; hop++) {
            if (progress.isCancelled()) throw new JobProgress.Cancelled();
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Nodieu");
            // Compressed answers would hide the real size.
            c.setRequestProperty("Accept-Encoding", "identity");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                url = secure(new URL(url, c.getHeaderField("Location")).toString());
                c.disconnect();
                continue;
            }
            if (code == 200) return c;
            c.disconnect();
            if (code == 401 || code == 403) throw new IOException("This video is private or the site doesn't allow downloading it.");
            if (code == 404 || code == 410) throw new IOException("There is nothing at this link anymore.");
            throw new IOException("The site answered with an error (" + code + ").");
        }
        throw new IOException("This link keeps redirecting and never reaches a video.");
    }

    private static URL secure(String link) throws IOException {
        try {
            URL u = new URL(link.replaceFirst("(?i)^http://", "https://"));
            if (!"https".equalsIgnoreCase(u.getProtocol())) throw new IOException("This is not a web link.");
            return u;
        } catch (MalformedURLException e) {
            throw new IOException("This is not a web link.");
        }
    }

    private static String type(HttpURLConnection c) {
        String t = c.getContentType();
        return t == null ? "" : t.toLowerCase(Locale.US);
    }

    private static boolean isPage(HttpURLConnection c) {
        return type(c).startsWith("text/html") || type(c).startsWith("application/xhtml");
    }

    private static String readPage(HttpURLConnection c) throws IOException {
        InputStream in = c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[16 * 1024];
            int n;
            while (b.size() < MAX_PAGE && (n = in.read(buf)) > 0) b.write(buf, 0, n);
        } finally {
            in.close();
        }
        return b.toString("UTF-8");
    }

    /** The video file a page names in its own tags, or null. Also picks up the page title. */
    String videoInPage(String html, String base) {
        String meta = null, tag = null;
        boolean inVideo = false;
        Matcher m = TAG.matcher(html);
        while (m.find()) {
            String kind = m.group(1).toLowerCase(Locale.US);
            String attrs = m.group(2);
            if (kind.equals("meta")) {
                String name = attr(attrs, "property");
                if (name == null) name = attr(attrs, "name");
                String content = attr(attrs, "content");
                if (name == null || content == null || content.isEmpty()) continue;
                name = name.toLowerCase(Locale.US);
                if (name.equals("og:title")) title = content;
                boolean video = name.equals("og:video") || name.equals("og:video:url")
                        || name.equals("og:video:secure_url") || name.equals("twitter:player:stream");
                // Players (embed pages) are listed here too; prefer something that looks like a file.
                if (video && (meta == null || (!looksLikeFile(meta) && looksLikeFile(content)))) meta = content;
            } else if (kind.equals("title")) {
                int end = html.indexOf('<', m.end());
                if (title.isEmpty() && end > 0) title = unescape(html.substring(m.end(), end)).trim();
            } else {
                if (kind.equals("video")) inVideo = true;
                String src = attr(attrs, "src");
                String t = attr(attrs, "type");
                if (tag == null && inVideo && src != null && !src.isEmpty() && !src.startsWith("blob:")
                        && (t == null || t.startsWith("video/"))) tag = src;
            }
        }
        String best = meta != null && (looksLikeFile(meta) || tag == null) ? meta : tag;
        if (best == null) return null;
        try {
            return new URL(new URL(base), best).toString();
        } catch (MalformedURLException e) {
            return null;
        }
    }

    private static boolean looksLikeFile(String s) {
        return s.toLowerCase(Locale.US).matches(".*\\.(mp4|m4v|mov|webm|mkv|3gp)([?#].*)?");
    }

    private static String attr(String attrs, String name) {
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) {
            if (!m.group(1).equalsIgnoreCase(name)) continue;
            String v = m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4);
            return unescape(v);
        }
        return null;
    }

    private static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }

    private static String fileName(HttpURLConnection c) {
        String d = c.getHeaderField("Content-Disposition");
        if (d != null) {
            Matcher m = Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)", Pattern.CASE_INSENSITIVE).matcher(d);
            if (m.find()) return decode(m.group(1));
        }
        String path = c.getURL().getPath();
        return decode(path.substring(path.lastIndexOf('/') + 1));
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String noVideo(String link) {
        String host = "";
        try {
            host = new URL(link).getHost().toLowerCase(Locale.US);
        } catch (MalformedURLException ignored) { }
        if (host.endsWith("youtube.com") || host.endsWith("youtu.be")) {
            return "YouTube doesn't give out its video files. If it's your own video, download it in YouTube Studio, "
                    + "then add it from your phone.";
        }
        return "This page doesn't give out its video file. Use the site's own Download or Save button, "
                + "then add the video from your phone.";
    }
}
