package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Local-only, low-friction thoughts parked during focus and reviewed afterwards. */
public final class ThoughtInbox {
    private static final String PREFS = "shoujie_thought_inbox";
    private static final String KEY = "items";
    private static final int MAX_ITEMS = 100;

    private ThoughtInbox() {}

    public static final class Item {
        public long id;
        public String text;
        public long createdAt;
    }

    public static synchronized List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        if (c == null) return out;
        try {
            JSONArray rows = new JSONArray(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY, "[]"));
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String text = row.optString("text", "").trim();
                if (text.isEmpty()) continue;
                Item item = new Item();
                item.id = row.optLong("id", 0L);
                item.text = text;
                item.createdAt = row.optLong("createdAt", 0L);
                out.add(item);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static synchronized boolean add(Context c, String text) {
        if (c == null) return false;
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) return false;
        if (clean.length() > 240) clean = clean.substring(0, 240);
        List<Item> items = list(c);
        Item item = new Item();
        item.id = System.currentTimeMillis();
        for (Item old : items) if (item.id <= old.id) item.id = old.id + 1;
        item.text = clean;
        item.createdAt = System.currentTimeMillis();
        items.add(0, item);
        while (items.size() > MAX_ITEMS) items.remove(items.size() - 1);
        save(c, items);
        return true;
    }

    public static synchronized boolean remove(Context c, long id) {
        if (c == null) return false;
        List<Item> items = list(c);
        boolean removed = false;
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id == id) {
                items.remove(i);
                removed = true;
            }
        }
        if (removed) save(c, items);
        return removed;
    }

    public static int pendingCount(Context c) {
        return list(c).size();
    }

    private static void save(Context c, List<Item> items) {
        JSONArray rows = new JSONArray();
        for (Item item : items) {
            try {
                JSONObject row = new JSONObject();
                row.put("id", item.id);
                row.put("text", item.text);
                row.put("createdAt", item.createdAt);
                rows.put(row);
            } catch (Exception ignored) {
            }
        }
        SharedPreferences.Editor edit = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        edit.putString(KEY, rows.toString()).apply();
    }
}
