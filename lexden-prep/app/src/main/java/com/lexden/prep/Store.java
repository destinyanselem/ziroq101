package com.lexden.prep;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.LinkedHashMap;
import java.util.Map;

/** All local storage. SharedPreferences only; no network, no database. */
final class Store {
    static final int[] TIMER_OPTIONS = {5, 10, 15, 20, 30, 45, 60};
    static final int[] COUNT_OPTIONS = {10, 20, 40};
    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;
    static final int WEAK_BELOW = 50;

    private static final String PREFS = "lexden_prep";
    private static final String KEY_ATTEMPTS = "attempts";
    private static final int MAX_ATTEMPTS = 200;

    private final SharedPreferences prefs;

    Store(Context c) {
        prefs = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    int timerMinutes() { return prefs.getInt("timer_min", 20); }
    void setTimerMinutes(int v) { prefs.edit().putInt("timer_min", v).apply(); }

    int questionCount() { return prefs.getInt("q_count", 20); }
    void setQuestionCount(int v) { prefs.edit().putInt("q_count", v).apply(); }

    boolean shuffle() { return prefs.getBoolean("shuffle", true); }
    void setShuffle(boolean v) { prefs.edit().putBoolean("shuffle", v).apply(); }

    int themeMode() { return prefs.getInt("theme", THEME_SYSTEM); }
    void setThemeMode(int v) { prefs.edit().putInt("theme", v).apply(); }

    String exam() { return prefs.getString("exam", "JAMB"); }
    void setExam(String v) { prefs.edit().putString("exam", v).apply(); }

    /** The three UTME subjects picked last time, besides Use of English (comma-separated ids). */
    String utmeSubjects() { return prefs.getString("utme_subjects", "mathematics,physics,chemistry"); }
    void setUtmeSubjects(String v) { prefs.edit().putString("utme_subjects", v).apply(); }

    String cbtSubject() { return prefs.getString("cbt_subject", "english"); }
    void setCbtSubject(String v) { prefs.edit().putString("cbt_subject", v).apply(); }

    int cbtCount() { return prefs.getInt("cbt_count", 40); }
    void setCbtCount(int v) { prefs.edit().putInt("cbt_count", v).apply(); }

    /** Minutes for a single-subject CBT; 0 means JAMB pace (40 seconds a question). */
    int cbtMinutes() { return prefs.getInt("cbt_min", 0); }
    void setCbtMinutes(int v) { prefs.edit().putInt("cbt_min", v).apply(); }

    /** Difficulty for Practice and Study: mixed, easy, medium or hard. */
    String level() { return prefs.getString("level", Questions.MIXED); }
    void setLevel(String v) { prefs.edit().putString("level", v).apply(); }

    /** Difficulty for CBT and UTME mocks; Mixed is like the real exam. */
    String cbtLevel() { return prefs.getString("cbt_level", Questions.MIXED); }
    void setCbtLevel(String v) { prefs.edit().putString("cbt_level", v).apply(); }

    /** Exam style for a single-subject CBT: JAMB, WAEC or NECO. */
    String cbtExam() { return prefs.getString("cbt_exam", "JAMB"); }
    void setCbtExam(String v) { prefs.edit().putString("cbt_exam", v).apply(); }

    /** Study progress: lesson id -> {s: checks right, n: checks, at: time, times: times studied}. */
    JSONObject lessonProgress() {
        try {
            return new JSONObject(prefs.getString("lessons", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    void saveLesson(String id, int score, int total) {
        JSONObject all = lessonProgress();
        try {
            JSONObject old = all.optJSONObject(id);
            JSONObject p = new JSONObject();
            p.put("s", score);
            p.put("n", total);
            p.put("at", System.currentTimeMillis());
            p.put("times", old == null ? 1 : old.optInt("times", 1) + 1);
            all.put(id, p);
            prefs.edit().putString("lessons", all.toString()).apply();
        } catch (JSONException e) {
            // progress is a nice-to-have; never crash over it
        }
    }

    /** Theory practice: question id -> {s: marks, n: out of, at: time}. */
    JSONObject theoryProgress() {
        try {
            return new JSONObject(prefs.getString("theory", "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    void saveTheory(String id, int score, int total) {
        JSONObject all = theoryProgress();
        try {
            JSONObject p = new JSONObject();
            p.put("s", score);
            p.put("n", total);
            p.put("at", System.currentTimeMillis());
            all.put(id, p);
            prefs.edit().putString("theory", all.toString()).apply();
        } catch (JSONException e) {
            // never crash over progress
        }
    }

    JSONArray attempts() {
        try {
            return new JSONArray(prefs.getString(KEY_ATTEMPTS, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** Newest attempt first. Keeps at most MAX_ATTEMPTS records. */
    void addAttempt(JSONObject attempt) {
        JSONArray old = attempts();
        JSONArray next = new JSONArray();
        next.put(attempt);
        for (int i = 0; i < old.length() && i < MAX_ATTEMPTS - 1; i++) {
            next.put(old.opt(i));
        }
        prefs.edit().putString(KEY_ATTEMPTS, next.toString()).apply();
    }

    /** The full WAEC/NECO exam in progress, or the last one marked (see ExamActivity). Empty if none. */
    String examDraft() { return prefs.getString("exam_draft", ""); }
    void setExamDraft(String v) { prefs.edit().putString("exam_draft", v).apply(); }

    /** Changes the score of a saved attempt after the student corrects the marking. */
    void updateAttempt(long at, int score, int percent) {
        JSONArray a = attempts();
        try {
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null || o.optLong("at") != at) continue;
                o.put("score", score).put("percent", percent);
                JSONArray secs = o.optJSONArray("sections");
                if (secs != null && secs.length() == 1) secs.getJSONObject(0).put("score", score).put("percent", percent);
                prefs.edit().putString(KEY_ATTEMPTS, a.toString()).apply();
                return;
            }
        } catch (JSONException e) {
            // the old score stays
        }
    }

    /** Clears attempt history only. Settings are kept. */
    void resetProgress() {
        prefs.edit().remove(KEY_ATTEMPTS).remove("lessons").remove("theory").remove("exam_draft").apply();
    }

    /**
     * subject name -> {sum of percentages, number of timed tests}. Counts Practice tests, full
     * WAEC/NECO exams and each subject of a CBT or UTME mock; Study sessions are left out.
     */
    Map<String, double[]> practiceAverages() {
        Map<String, double[]> out = new LinkedHashMap<>();
        JSONArray a = attempts();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String mode = o.optString("mode");
            if ("practice".equals(mode)) {
                add(out, o.optString("subject"), o.optInt("percent"));
            } else if ("cbt".equals(mode) || "utme".equals(mode) || "exam".equals(mode)) {
                JSONArray secs = o.optJSONArray("sections");
                for (int j = 0; secs != null && j < secs.length(); j++) {
                    JSONObject s = secs.optJSONObject(j);
                    if (s != null && s.optInt("total") > 0) add(out, s.optString("subject"), s.optInt("percent"));
                }
            }
        }
        return out;
    }

    private static void add(Map<String, double[]> out, String subject, int percent) {
        double[] acc = out.get(subject);
        if (acc == null) {
            acc = new double[2];
            out.put(subject, acc);
        }
        acc[0] += percent;
        acc[1] += 1;
    }
}
