package com.nodieu.videonotebook;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** One video in the notebook. The video file stays on the phone; we keep a link (uri) to it. */
public class VideoItem {
    public String id;
    public String uri;
    public String title;
    public String note;
    public boolean published;
    public long publishedAt;
    public long createdAt;
    public long sizeBytes;
    /** Where it is (or will be) posted, comma separated, e.g. "TikTok, YouTube". */
    public String platforms;
    /** Planned posting date (start of day, in millis). 0 = no date set. */
    public long plannedAt;
    /** Folder this video is in. Empty = Unsorted. */
    public String folderId = "";
    /** Platforms this video is already uploaded to, with the date it was ticked (millis). */
    public Map<String, Long> postedOn = new LinkedHashMap<String, Long>();

    // ---- Nodieu 2.0 ----
    /** Production stages. Posted is the same as published. */
    public static final String[] STAGES = {"Script", "Translate", "Record dub", "Edit", "Thumbnail", "Ready", "Posted"};
    public static final int STAGE_READY = 5, STAGE_POSTED = 6;
    /** 0..5 while working on it. Videos from before 2.0 start as Ready. */
    public int stage = STAGE_READY;
    public String script = "", translation = "";
    public String ytTitle = "", ytDesc = "", ytTags = "", fbCaption = "";
    /** Episode number; 0 = use the position in the folder. */
    public int episode;
    /** Poster frame time in ms; 0 = the default frame. */
    public long posterMs;
    /** Growth numbers per platform: {views, likes, comments, updatedAt}. */
    public Map<String, long[]> metrics = new LinkedHashMap<String, long[]>();
    /** When it was moved to the trash (only for videos in the trash). */
    public long trashedAt;

    /** The stage shown on the board: published videos are always Posted. */
    public int effectiveStage() { return published ? STAGE_POSTED : Math.max(0, Math.min(stage, STAGE_READY)); }

    public long totalViews() {
        long n = 0;
        for (long[] m : metrics.values()) n += m[0];
        return n;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("uri", uri);
        o.put("title", title);
        o.put("note", note);
        o.put("published", published);
        o.put("publishedAt", publishedAt);
        o.put("createdAt", createdAt);
        o.put("sizeBytes", sizeBytes);
        o.put("platforms", platforms);
        o.put("plannedAt", plannedAt);
        o.put("folderId", folderId);
        JSONObject posted = new JSONObject();
        for (Map.Entry<String, Long> e : postedOn.entrySet()) posted.put(e.getKey(), e.getValue());
        o.put("postedOn", posted);
        o.put("stage", stage);
        o.put("script", script);
        o.put("translation", translation);
        o.put("ytTitle", ytTitle);
        o.put("ytDesc", ytDesc);
        o.put("ytTags", ytTags);
        o.put("fbCaption", fbCaption);
        o.put("episode", episode);
        o.put("posterMs", posterMs);
        o.put("trashedAt", trashedAt);
        JSONObject m = new JSONObject();
        for (Map.Entry<String, long[]> e : metrics.entrySet()) {
            org.json.JSONArray a = new org.json.JSONArray();
            for (long x : e.getValue()) a.put(x);
            m.put(e.getKey(), a);
        }
        o.put("metrics", m);
        return o;
    }

    public static VideoItem fromJson(JSONObject o) {
        VideoItem v = new VideoItem();
        v.id = o.optString("id");
        v.uri = o.optString("uri");
        v.title = o.optString("title");
        v.note = o.optString("note");
        v.published = o.optBoolean("published");
        v.publishedAt = o.optLong("publishedAt");
        v.createdAt = o.optLong("createdAt");
        v.sizeBytes = o.optLong("sizeBytes");
        v.platforms = o.optString("platforms", "");
        v.plannedAt = o.optLong("plannedAt");
        v.folderId = o.optString("folderId", "");
        JSONObject posted = o.optJSONObject("postedOn");
        if (posted != null) {
            Iterator<String> keys = posted.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                v.postedOn.put(k, posted.optLong(k));
            }
        }
        v.stage = o.optInt("stage", STAGE_READY);
        v.script = o.optString("script", "");
        v.translation = o.optString("translation", "");
        v.ytTitle = o.optString("ytTitle", "");
        v.ytDesc = o.optString("ytDesc", "");
        v.ytTags = o.optString("ytTags", "");
        v.fbCaption = o.optString("fbCaption", "");
        v.episode = o.optInt("episode", 0);
        v.posterMs = o.optLong("posterMs", 0);
        v.trashedAt = o.optLong("trashedAt", 0);
        JSONObject m = o.optJSONObject("metrics");
        if (m != null) {
            Iterator<String> keys = m.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                org.json.JSONArray a = m.optJSONArray(k);
                if (a == null) continue;
                long[] vals = new long[4];
                for (int i = 0; i < 4 && i < a.length(); i++) vals[i] = a.optLong(i);
                v.metrics.put(k, vals);
            }
        }
        return v;
    }
}
