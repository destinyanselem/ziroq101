package com.lexden.prep;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Reads the bundled study notes (assets/lessons.json, built by tools/build_lessons.py). */
final class Lessons {
    private static JSONObject root;

    private Lessons() {}

    static synchronized JSONObject load(Context c) throws IOException, JSONException {
        if (root == null) {
            try (InputStream in = c.getAssets().open("lessons.json")) {
                root = new JSONObject(Questions.readAll(in));
            }
        }
        return root;
    }

    static List<JSONObject> subjects(JSONObject root) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = root.optJSONArray("subjects");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject s = a.optJSONObject(i);
            if (s != null) out.add(s);
        }
        return out;
    }

    static JSONObject subject(JSONObject root, String id) {
        for (JSONObject s : subjects(root)) if (id.equals(s.optString("id"))) return s;
        return null;
    }

    static List<JSONObject> topics(JSONObject subject) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = subject == null ? null : subject.optJSONArray("topics");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i);
            if (t != null) out.add(t);
        }
        return out;
    }

    static int indexOf(JSONObject subject, String lessonId) {
        List<JSONObject> ts = topics(subject);
        for (int i = 0; i < ts.size(); i++) if (lessonId.equals(ts.get(i).optString("id"))) return i;
        return -1;
    }

    static String[] practiceTopics(JSONObject lesson) {
        JSONArray a = lesson.optJSONArray("practice");
        String[] out = new String[a == null ? 0 : a.length()];
        for (int i = 0; i < out.length; i++) out[i] = a.optString(i);
        return out;
    }

    static int checks(JSONObject lesson) {
        int n = 0;
        JSONArray b = lesson.optJSONArray("blocks");
        for (int i = 0; b != null && i < b.length(); i++) {
            JSONObject o = b.optJSONObject(i);
            if (o != null && "check".equals(o.optString("type"))) n++;
        }
        return n;
    }

    static final long DAY = 24L * 60 * 60 * 1000;

    /**
     * Spaced review: a lesson with a missed quick check is due again after a day; a fully
     * correct lesson after a week, and after that every two weeks.
     */
    static boolean reviewDue(JSONObject progress, long now) {
        if (progress == null) return false;
        long at = progress.optLong("at");
        int s = progress.optInt("s"), n = progress.optInt("n");
        int times = progress.optInt("times", 1);
        long wait = s < n ? DAY : (times <= 1 ? 7 * DAY : 14 * DAY);
        return now - at >= wait;
    }
}
