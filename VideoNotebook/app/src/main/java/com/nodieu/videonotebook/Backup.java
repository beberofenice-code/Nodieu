package com.nodieu.videonotebook;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Saves everything (videos, folders, captions, Facebook links, code boxes, colors, settings)
 * into one JSON file, and loads it back. The app lock PIN is never included.
 */
final class Backup {

    /** The saved-data files that go into a backup. */
    private static final String[] FILES = {"video_notebook", "MainActivity", "nodieu_spheres", "nodieu_settings"};

    private Backup() { }

    static String export(Context c) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("app", "Nodieu");
        root.put("version", 1);
        root.put("createdAt", System.currentTimeMillis());
        JSONObject files = new JSONObject();
        for (String name : FILES) {
            JSONObject entries = new JSONObject();
            for (Map.Entry<String, ?> e : c.getSharedPreferences(name, Context.MODE_PRIVATE).getAll().entrySet()) {
                Object v = e.getValue();
                JSONObject o = new JSONObject();
                if (v instanceof String) { o.put("t", "s"); o.put("v", v); }
                else if (v instanceof Integer) { o.put("t", "i"); o.put("v", v); }
                else if (v instanceof Long) { o.put("t", "l"); o.put("v", v); }
                else if (v instanceof Boolean) { o.put("t", "b"); o.put("v", v); }
                else if (v instanceof Float) { o.put("t", "f"); o.put("v", (double) (Float) v); }
                else if (v instanceof Set) {
                    JSONArray a = new JSONArray();
                    for (Object x : (Set<?>) v) a.put(String.valueOf(x));
                    o.put("t", "set");
                    o.put("v", a);
                } else continue;
                entries.put(e.getKey(), o);
            }
            files.put(name, entries);
        }
        root.put("files", files);
        return root.toString(1);
    }

    /** How many videos and folders a backup holds, e.g. "12 videos · 3 folders". Throws if it isn't a Nodieu backup. */
    static String describe(String json) throws JSONException {
        JSONObject files = check(json);
        int videos = 0, folders = 0;
        JSONObject nb = files.optJSONObject("video_notebook");
        if (nb != null) {
            JSONObject v = nb.optJSONObject("videos");
            JSONObject f = nb.optJSONObject("folders");
            if (v != null) videos = new JSONArray(v.optString("v", "[]")).length();
            if (f != null) folders = new JSONArray(f.optString("v", "[]")).length();
        }
        return videos + (videos == 1 ? " video" : " videos") + " \u00B7 " + folders + (folders == 1 ? " folder" : " folders");
    }

    static void restore(Context c, String json) throws JSONException {
        JSONObject files = check(json);
        for (String name : FILES) {
            JSONObject entries = files.optJSONObject(name);
            if (entries == null) continue;
            SharedPreferences.Editor ed = c.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear();
            Iterator<String> keys = entries.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject o = entries.getJSONObject(k);
                String t = o.optString("t");
                if ("s".equals(t)) ed.putString(k, o.getString("v"));
                else if ("i".equals(t)) ed.putInt(k, o.getInt("v"));
                else if ("l".equals(t)) ed.putLong(k, o.getLong("v"));
                else if ("b".equals(t)) ed.putBoolean(k, o.getBoolean("v"));
                else if ("f".equals(t)) ed.putFloat(k, (float) o.getDouble("v"));
                else if ("set".equals(t)) {
                    JSONArray a = o.getJSONArray("v");
                    Set<String> set = new HashSet<String>();
                    for (int i = 0; i < a.length(); i++) set.add(a.getString(i));
                    ed.putStringSet(k, set);
                }
            }
            ed.commit();
        }
    }

    private static JSONObject check(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (!"Nodieu".equals(root.optString("app"))) throw new JSONException("Not a Nodieu backup");
        return root.getJSONObject("files");
    }
}
