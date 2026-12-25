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

        public Item(String name, String uri, String quality, long size, long time) {
            this.name = name;
            this.uri = uri;
            this.quality = quality;
            this.size = size;
            this.time = time;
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
                        obj.optLong("time", 0L)));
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
