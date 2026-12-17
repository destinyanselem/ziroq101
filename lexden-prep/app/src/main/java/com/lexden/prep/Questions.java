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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the bundled assets/questions.json and merges any questions the user imported
 * (files/imported.json). New questions or subjects need no code changes.
 */
final class Questions {
    private static JSONObject bank;

    private Questions() {}

    static synchronized JSONObject load(Context c) throws IOException, JSONException {
        if (bank == null) {
            JSONObject root = builtIn(c);
            Importer.mergeInto(c, root);
            bank = root;
        }
        return bank;
    }

    /** The bundled bank only, without imported questions. */
    static JSONObject builtIn(Context c) throws IOException, JSONException {
        try (InputStream in = c.getAssets().open("questions.json")) {
            return new JSONObject(readAll(in));
        }
    }

    /** Forget the cached bank so the next load picks up imported questions. */
    static synchronized void invalidate() {
        bank = null;
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) buf.write(chunk, 0, n);
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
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

    /** Difficulty levels. "mixed" (or anything else) means no preference, as in the real exam. */
    static final String MIXED = "mixed";
    static final String[] LEVELS = {MIXED, "easy", "medium", "hard"};

    /** easy, medium or hard; a question without a valid level counts as medium. */
    static String level(JSONObject q) {
        String d = q.optString("difficulty");
        return "easy".equals(d) || "hard".equals(d) ? d : "medium";
    }

    static String levelName(String level) {
        switch (level) {
            case "easy": return "Easy";
            case "medium": return "Medium";
            case "hard": return "Hard";
            default: return "Mixed";
        }
    }

    private static int rank(String level) {
        return "easy".equals(level) ? 0 : "hard".equals(level) ? 2 : 1;
    }

    private static boolean mixed(String level) {
        return level == null || !("easy".equals(level) || "medium".equals(level) || "hard".equals(level));
    }

    /** How many questions in the pool are at this level (the whole pool for Mixed). */
    static int countAt(List<JSONObject> pool, String level) {
        if (mixed(level)) return pool.size();
        int n = 0;
        for (JSONObject q : pool) if (level.equals(level(q))) n++;
        return n;
    }

    /** How far a set of questions is from the chosen level: 0 is an exact match. */
    private static double distance(List<JSONObject> qs, String level) {
        if (mixed(level) || qs.isEmpty()) return 0;
        double sum = 0;
        for (JSONObject q : qs) sum += Math.abs(rank(level(q)) - rank(level));
        return sum / qs.size();
    }

    /**
     * Puts the units at the chosen level first, then those at the nearest levels, so a short pool
     * is filled from Medium before Easy when Hard is chosen. Order within a level is kept.
     */
    private static void sortByLevel(List<List<JSONObject>> units, final String level) {
        if (mixed(level)) return;
        Collections.sort(units, (a, b) -> Double.compare(distance(a, level), distance(b, level)));
    }

    /**
     * Picks questions for practice or study. With shuffle off, questions keep their order in the
     * bank, and only questions at the chosen level are used if there are any.
     */
    static List<JSONObject> pick(JSONObject subject, String exam, int count, boolean shuffle, String level)
            throws JSONException {
        List<JSONObject> pool = forExam(subject, exam);
        if (!shuffle) {
            if (!mixed(level) && countAt(pool, level) > 0) {
                List<JSONObject> only = new ArrayList<>();
                for (JSONObject q : pool) if (level.equals(level(q))) only.add(q);
                pool = only;
            }
            return new ArrayList<>(pool.subList(0, Math.min(count, pool.size())));
        }
        Collections.shuffle(pool);
        List<List<JSONObject>> units = new ArrayList<>();
        for (JSONObject q : pool) units.add(Collections.singletonList(q));
        sortByLevel(units, level);
        List<JSONObject> out = new ArrayList<>();
        for (List<JSONObject> u : units) {
            if (out.size() >= count) break;
            out.addAll(u);
        }
        Collections.shuffle(out);
        return out;
    }

    /**
     * Picks questions for a CBT section. Questions that share a passage stay together and come
     * first, as in the real paper; passage questions fill at most a third of the section. With a
     * level chosen, questions at that level are used first and the nearest levels fill any gap.
     */
    static List<JSONObject> pickGrouped(JSONObject subject, String exam, int count, String level)
            throws JSONException {
        Map<String, List<JSONObject>> byPassage = new LinkedHashMap<>();
        List<List<JSONObject>> singles = new ArrayList<>();
        for (JSONObject q : forExam(subject, exam)) {
            String p = q.optString("passage");
            if (p.length() == 0 || passage(subject, p) == null) {
                singles.add(Collections.singletonList(q));
            } else {
                List<JSONObject> g = byPassage.get(p);
                if (g == null) {
                    g = new ArrayList<>();
                    byPassage.put(p, g);
                }
                g.add(q);
            }
        }
        List<List<JSONObject>> groups = new ArrayList<>(byPassage.values());
        Collections.shuffle(groups);
        Collections.shuffle(singles);
        sortByLevel(groups, level);
        sortByLevel(singles, level);
        List<JSONObject> out = new ArrayList<>();
        int passageRoom = count / 3;
        for (List<JSONObject> g : groups) {
            if (g.size() <= passageRoom && out.size() + g.size() <= count) {
                out.addAll(g);
                passageRoom -= g.size();
            }
        }
        List<JSONObject> rest = new ArrayList<>();
        for (List<JSONObject> g : singles) {
            if (out.size() + rest.size() >= count) break;
            rest.addAll(g);
        }
        Collections.shuffle(rest);
        out.addAll(rest);
        return out;
    }

    /** Questions in the pool whose topic matches one of these names (case is ignored). */
    static List<JSONObject> withTopics(List<JSONObject> pool, String[] topics) {
        List<JSONObject> out = new ArrayList<>();
        for (JSONObject q : pool) {
            String t = q.optString("topic");
            for (String want : topics) {
                if (t.equalsIgnoreCase(want)) {
                    out.add(q);
                    break;
                }
            }
        }
        return out;
    }

    /** The passage object with this id in the subject, or null. */
    static JSONObject passage(JSONObject subject, String id) {
        if (id == null || id.length() == 0) return null;
        JSONArray ps = subject.optJSONArray("passages");
        if (ps == null) return null;
        for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.optJSONObject(i);
            if (p != null && id.equals(p.optString("id"))) return p;
        }
        return null;
    }

    /** A short label such as "JAMB 2019 · imported", or an empty string. */
    static String sourceLabel(JSONObject q) {
        StringBuilder b = new StringBuilder();
        String src = q.optString("source");
        String year = q.optString("year");
        if (src.length() > 0) b.append(src);
        if (year.length() > 0) b.append(b.length() > 0 ? " " : "").append(year);
        if (q.optBoolean("imported")) b.append(b.length() > 0 ? " · " : "").append("imported");
        return b.toString();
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
    static boolean isUsable(JSONObject q) {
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
