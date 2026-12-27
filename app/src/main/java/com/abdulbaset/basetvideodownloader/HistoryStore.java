package com.abdulbaset.basetvideodownloader;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class HistoryStore {

    private static final String PREF = "bvd_history";
    private static final String KEY = "items";
    private static final int MAX = 50;

    private HistoryStore() {
    }

    public static final class Item {
        public final String name;
        public final String uri;
        public final String quality;
        public final long size;
        public final long time;
        /** Recorded details; 0 or empty means the app never captured it for this entry. */
        public final long durationMs;
        public final int width;
        public final int height;
        public final String route;
        /** Where it was saved, as a code the UI turns into plain words. */
        public final String routeCode;
        public final String folder;
        /** Which quality was chosen, as a code, so the label follows the app language. */
        public final String qualityCode;

        public Item(String name, String uri, String quality, long size, long time) {
            this(name, uri, quality, size, time, 0L, 0, 0, "", "", "");
        }

        public Item(String name, String uri, String quality, String qualityCode, long size, long time) {
            this(name, uri, quality, size, time, 0L, 0, 0, "", "", qualityCode);
        }

        public Item(String name, String uri, String quality, long size, long time,
                    long durationMs, int width, int height, String routeCode) {
            this(name, uri, quality, size, time, durationMs, width, height, routeCode, "", "");
        }

        public Item(String name, String uri, String quality, long size, long time,
                    long durationMs, int width, int height, String routeCode, String folder) {
            this(name, uri, quality, size, time, durationMs, width, height, routeCode, folder, "");
        }

        public Item(String name, String uri, String quality, long size, long time,
                    long durationMs, int width, int height, String routeCode, String folder,
                    String qualityCode) {
            this.name = name;
            this.uri = uri;
            this.quality = quality;
            this.size = size;
            this.time = time;
            this.durationMs = durationMs;
            this.width = width;
            this.height = height;
            this.routeCode = routeCode == null ? "" : routeCode;
            this.folder = folder == null ? "" : folder;
            this.qualityCode = qualityCode == null ? "" : qualityCode;
            this.route = this.routeCode;
        }

        public String mime() {
            String lower = name == null ? "" : name.toLowerCase(Locale.US);
            if (lower.endsWith(".mp3")) return "audio/mpeg";
            if (lower.endsWith(".m4a")) return "audio/mp4";
            if (lower.endsWith(".mp4")) return "video/mp4";
            if (lower.endsWith(".webm")) return "video/webm";
            if (lower.endsWith(".mkv")) return "video/x-matroska";
            if (lower.endsWith(".opus")) return "audio/opus";
            return "application/octet-stream";
        }
    }

    public static List<Item> load(Context context) {
        List<Item> items = new ArrayList<>();
        SharedPreferences prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                items.add(new Item(
                        obj.optString("name", ""),
                        obj.optString("uri", ""),
                        obj.optString("quality", ""),
                        obj.optLong("size", 0L),
                        obj.optLong("time", 0L),
                        obj.optLong("durationMs", 0L),
                        obj.optInt("width", 0),
                        obj.optInt("height", 0),
                        obj.optString("route", ""),
                        obj.optString("folder", ""),
                        obj.optString("qualityCode", "")));
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    public static void add(Context context, Item item) {
        List<Item> items = load(context);
        items.add(0, item);
        while (items.size() > MAX) {
            items.remove(items.size() - 1);
        }
        save(context, items);
    }

    public static void remove(Context context, Item item) {
        List<Item> items = load(context);
        for (int i = 0; i < items.size(); i++) {
            Item candidate = items.get(i);
            if (candidate.time == item.time && candidate.name.equals(item.name)
                    && candidate.uri.equals(item.uri)) {
                items.remove(i);
                break;
            }
        }
        save(context, items);
    }

    public static void clear(Context context) {
        save(context, new ArrayList<Item>());
    }

    private static void save(Context context, List<Item> items) {
        JSONArray array = new JSONArray();
        for (Item item : items) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("name", item.name);
                obj.put("uri", item.uri);
                obj.put("quality", item.quality);
                obj.put("size", item.size);
                obj.put("time", item.time);
                obj.put("durationMs", item.durationMs);
                obj.put("width", item.width);
                obj.put("height", item.height);
                obj.put("route", item.routeCode);
                obj.put("folder", item.folder);
                obj.put("qualityCode", item.qualityCode);
            } catch (Exception ignored) {
            }
            array.put(obj);
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, array.toString())
                .apply();
    }
}
