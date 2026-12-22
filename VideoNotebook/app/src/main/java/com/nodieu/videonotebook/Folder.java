package com.nodieu.videonotebook;

import org.json.JSONException;
import org.json.JSONObject;

/** A named folder of videos. Its type sets its color: Tagalog dub = blue, English dub = red, Geography = green. */
public class Folder {
    public static final String TAGALOG = "tagalog";
    public static final String ENGLISH = "english";
    public static final String GEOGRAPHY = "geography";

    public String id;
    public String name;
    public String type = TAGALOG;
    public long createdAt;
    /** Caption and hashtags copied to the clipboard when you post a video from this folder. */
    public String caption = "";
    /** Templates for the publishing kit. {title}, {n} (episode) and {folder} are filled in. */
    public String titleTemplate = "", descTemplate = "", tagsTemplate = "";
    /** Archived folders are tucked away at the bottom of the home screen. */
    public boolean archived;
    /** Auto-schedule weekdays: bit 0 = Monday ... bit 6 = Sunday. */
    public int scheduleDays = 0x15;

    /** Fills {title}, {n} and {folder} in a template. */
    public String fill(String template, VideoItem v, int n) {
        if (template == null) return "";
        return template.replace("{title}", v.title == null ? "" : v.title)
                .replace("{n}", String.valueOf(n)).replace("{folder}", name == null ? "" : name);
    }

    public boolean isEnglish() { return ENGLISH.equals(type); }

    public boolean isGeography() { return GEOGRAPHY.equals(type); }

    public String typeLabel() {
        if (isGeography()) return "GEOGRAPHY";
        return isEnglish() ? "ENGLISH DUB" : "TAGALOG DUB";
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("type", type);
        o.put("createdAt", createdAt);
        o.put("caption", caption);
        o.put("titleTemplate", titleTemplate);
        o.put("descTemplate", descTemplate);
        o.put("tagsTemplate", tagsTemplate);
        o.put("archived", archived);
        o.put("scheduleDays", scheduleDays);
        return o;
    }

    public static Folder fromJson(JSONObject o) {
        Folder f = new Folder();
        f.id = o.optString("id");
        f.name = o.optString("name");
        f.type = o.optString("type", TAGALOG);
        f.createdAt = o.optLong("createdAt");
        f.caption = o.optString("caption", "");
        f.titleTemplate = o.optString("titleTemplate", "");
        f.descTemplate = o.optString("descTemplate", "");
        f.tagsTemplate = o.optString("tagsTemplate", "");
        f.archived = o.optBoolean("archived", false);
        f.scheduleDays = o.optInt("scheduleDays", 0x15);
        return f;
    }
}
