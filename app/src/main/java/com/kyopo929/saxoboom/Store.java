package com.kyopo929.saxoboom;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What's kept on the phone: settings, the last answer from Tally, and which wake-ups already happened. */
final class Store {
    static final class Wake {
        String key, id, title, sub;
        long at, until;
        boolean event, big;
        static Wake from(JSONObject o) {
            Wake w = new Wake();
            w.key = o.optString("key"); w.id = o.optString("id"); w.title = o.optString("title"); w.sub = o.optString("sub");
            w.at = o.optLong("at"); w.until = o.optLong("until"); w.event = o.optBoolean("event"); w.big = o.optBoolean("big");
            return w;
        }
        JSONObject json() throws JSONException {
            return new JSONObject().put("key", key).put("id", id).put("title", title).put("sub", sub).put("at", at).put("until", until).put("event", event).put("big", big);
        }
    }

    final SharedPreferences p;
    Store(Context c) { p = c.getSharedPreferences("saxoboom", Context.MODE_PRIVATE); }

    String key() { return p.getString("key", ""); }
    boolean on() { return p.getBoolean("on", true); }
    boolean ninja() { return p.getBoolean("ninja", false); }
    int quietFrom() { return p.getInt("quietFrom", 21 * 60); }
    int quietTo() { return p.getInt("quietTo", 4 * 60 + 30); }
    long awayUntil() { return p.getLong("away", 0); }
    void set(String k, Object v) {
        SharedPreferences.Editor e = p.edit();
        if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
        else if (v instanceof Integer) e.putInt(k, (Integer) v);
        else if (v instanceof Long) e.putLong(k, (Long) v);
        else if (v instanceof Float) e.putFloat(k, (Float) v);
        else e.putString(k, String.valueOf(v));
        e.apply();
    }
    void connect(String key) { p.edit().putString("key", key).remove("feed").remove("local").remove("seen").remove("synced").putBoolean("alert", false).apply(); }

    static boolean inQuiet(int now, int from, int to) { return from != to && (from < to ? now >= from && now < to : now >= from || now < to); }
    boolean quietNow() {
        Calendar c = Calendar.getInstance();
        return inQuiet(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), quietFrom(), quietTo());
    }

    void saveFeed(JSONObject feed) {
        boolean first = !p.contains("feed");
        p.edit().putString("feed", feed.toString()).putLong("synced", System.currentTimeMillis()).apply();
        // Just connected: what was already due today isn't news
        if (first) for (Wake w : wakes()) if (w.at <= System.currentTimeMillis()) seen(w);
    }
    JSONArray list() {
        try { JSONArray a = new JSONObject(p.getString("feed", "{}")).optJSONArray("list"); return a == null ? new JSONArray() : a; } catch (JSONException e) { return new JSONArray(); }
    }
    List<Wake> wakes() {
        List<Wake> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(p.getString("feed", "{}")).optJSONArray("wakes");
            for (int i = 0; a != null && i < a.length(); i++) out.add(Wake.from(a.getJSONObject(i)));
            JSONArray b = new JSONArray(p.getString("local", "[]"));
            for (int i = 0; i < b.length(); i++) out.add(Wake.from(b.getJSONObject(i)));
        } catch (JSONException e) { /* the next check replaces it */ }
        return out;
    }
    /** "5 more min" on an event lives on the phone only. */
    void addLocal(Wake w) {
        try {
            JSONArray old = new JSONArray(p.getString("local", "[]")), a = new JSONArray();
            for (int i = 0; i < old.length(); i++) if (old.getJSONObject(i).optLong("until") > System.currentTimeMillis()) a.put(old.getJSONObject(i));
            p.edit().putString("local", a.put(w.json()).toString()).apply();
        } catch (JSONException e) { /* nothing to add */ }
    }

    private Set<String> seenSet() { return new HashSet<>(p.getStringSet("seen", new HashSet<>())); }
    boolean isSeen(Wake w) { return p.getStringSet("seen", new HashSet<>()).contains(w.key); }
    void seen(Wake w) {
        Set<String> s = seenSet();
        s.add(w.key);
        if (s.size() > 300) { // keep only ones that could still come up
            Set<String> live = new HashSet<>();
            for (Wake x : wakes()) live.add(x.key);
            s.retainAll(live);
            s.add(w.key);
        }
        p.edit().putStringSet("seen", s).apply();
    }
}
