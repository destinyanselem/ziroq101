package com.lexden.prep;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads the bundled assets/questions.json. New questions or subjects need no code changes. */
final class Questions {
    private static JSONObject bank;

    private Questions() {}

    static synchronized JSONObject load(Context c) throws IOException, JSONException {
        if (bank == null) {
            try (InputStream in = c.getAssets().open("questions.json")) {
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int n;
                while ((n = in.read(chunk)) != -1) buf.write(chunk, 0, n);
                bank = new JSONObject(new String(buf.toByteArray(), StandardCharsets.UTF_8));
            }
        }
        return bank;
    }

    static int total(JSONObject root) throws JSONException {
        int n = 0;
        for (JSONObject s : subjects(root)) n += s.getJSONArray("questions").length();
        return n;
    }

    static List<JSONObject> subjects(JSONObject root) throws JSONException {
        JSONArray arr = root.getJSONArray("subjects");
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) out.add(arr.getJSONObject(i));
        return out;
    }

    static JSONObject findSubject(JSONObject root, String id) throws JSONException {
        for (JSONObject s : subjects(root)) {
            if (id.equals(s.getString("id"))) return s;
        }
        throw new JSONException("Unknown subject: " + id);
    }

    /** Questions in this subject tagged for the chosen exam (untagged questions count for every exam). */
    static List<JSONObject> forExam(JSONObject subject, String exam) throws JSONException {
        List<JSONObject> pool = new ArrayList<>();
        JSONArray qs = subject.getJSONArray("questions");
        for (int i = 0; i < qs.length(); i++) {
            JSONObject q = qs.getJSONObject(i);
            if (isUsable(q) && taggedFor(q, exam)) pool.add(q);
        }
        return pool;
    }

    static List<JSONObject> pick(JSONObject subject, String exam, int count, boolean shuffle) throws JSONException {
        List<JSONObject> pool = forExam(subject, exam);
        if (shuffle) Collections.shuffle(pool);
        return new ArrayList<>(pool.subList(0, Math.min(count, pool.size())));
    }

    /** Rebuilds a quiz from saved question ids, keeping their order. */
    static List<JSONObject> byIds(JSONObject subject, String[] ids) throws JSONException {
        Map<String, JSONObject> map = new HashMap<>();
        JSONArray qs = subject.getJSONArray("questions");
        for (int i = 0; i < qs.length(); i++) {
            JSONObject q = qs.getJSONObject(i);
            map.put(q.optString("id"), q);
        }
        List<JSONObject> out = new ArrayList<>();
        for (String id : ids) {
            JSONObject q = map.get(id);
            if (q == null) throw new JSONException("Missing question " + id);
            out.add(q);
        }
        return out;
    }

    /** Skips malformed entries so one bad edit to the JSON cannot crash the app. */
    private static boolean isUsable(JSONObject q) {
        JSONObject o = q.optJSONObject("options");
        String a = q.optString("answer");
        return o != null && q.optString("q").length() > 0 && o.has(a)
                && o.has("A") && o.has("B") && o.has("C") && o.has("D");
    }

    private static boolean taggedFor(JSONObject q, String exam) {
        JSONArray a = q.optJSONArray("exams");
        if (a == null || a.length() == 0) return true;
        for (int i = 0; i < a.length(); i++) {
            if (exam.equals(a.optString(i))) return true;
        }
        return false;
    }
}
