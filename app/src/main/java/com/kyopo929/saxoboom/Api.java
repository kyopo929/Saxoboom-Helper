package com.kyopo929.saxoboom;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONException;
import org.json.JSONObject;

/** Talks to Tally (tasks and calendar only, see api/_mcp.js there) and looks for a newer version on GitHub. */
final class Api {
    static final String TALLY = "https://tally-ntqo.vercel.app/mcp";
    static final String REPO = "kyopo929/saxoboom-helper";
    static final String APK = "https://github.com/" + REPO + "/releases/download/android/saxoboom.apk";

    static final class Failed extends Exception { Failed(String m) { super(m); } }

    static JSONObject call(String key, String method, JSONObject params) throws Failed {
        try {
            JSONObject body = new JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params);
            HttpURLConnection h = open(TALLY);
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", "application/json");
            h.setRequestProperty("Authorization", "Bearer " + key);
            try {
                h.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));
                int code = h.getResponseCode();
                if (code == 401) throw new Failed("Tally didn’t accept the key");
                if (code != 200) throw new Failed("Couldn’t reach Tally (" + code + ")");
                JSONObject r = new JSONObject(read(h.getInputStream()));
                if (r.has("error")) throw new Failed(r.getJSONObject("error").optString("message", "That didn’t work"));
                JSONObject res = r.getJSONObject("result");
                if (res.optBoolean("isError")) throw new Failed(res.getJSONArray("content").getJSONObject(0).optString("text"));
                return res;
            } finally { h.disconnect(); }
        } catch (IOException | JSONException e) { throw new Failed("Couldn’t reach Tally"); }
    }
    static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (JSONException e) { throw new IllegalArgumentException(e); }
        return o;
    }
    static JSONObject feed(String key) throws Failed { return call(key, "saxoboom/feed", new JSONObject()); }
    static void done(String key, String id) throws Failed { call(key, "tools/call", obj("name", "complete_task", "arguments", obj("id", id))); }

    /** The newest published version ("1.12"), or "" when it can't tell. */
    static String latest() {
        try {
            HttpURLConnection h = open("https://api.github.com/repos/" + REPO + "/releases/tags/android");
            h.setRequestProperty("Accept", "application/vnd.github+json");
            try {
                if (h.getResponseCode() != 200) return "";
                Matcher m = Pattern.compile("version (\\d+(?:\\.\\d+)+)").matcher(new JSONObject(read(h.getInputStream())).optString("body"));
                return m.find() ? m.group(1) : "";
            } finally { h.disconnect(); }
        } catch (IOException | JSONException e) { return ""; }
    }
    static boolean older(String mine, String other) {
        if (other.isEmpty()) return false;
        String[] a = mine.split("\\."), b = other.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? num(a[i]) : 0, y = i < b.length ? num(b[i]) : 0;
            if (x != y) return x < y;
        }
        return false;
    }
    private static int num(String s) { try { return Integer.parseInt(s.replaceAll("\\D.*", "")); } catch (NumberFormatException e) { return 0; } }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(20000);
        return h;
    }
    private static String read(InputStream in) throws IOException {
        try (InputStream i = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n = i.read(buf)) > 0; ) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private Api() { }
}
