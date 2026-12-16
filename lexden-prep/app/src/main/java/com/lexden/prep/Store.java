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

    /** Clears attempt history only. Settings are kept. */
    void resetProgress() {
        prefs.edit().remove(KEY_ATTEMPTS).apply();
    }

    /** subject name -> {sum of percentages, number of practice tests}, practice mode only. */
    Map<String, double[]> practiceAverages() {
        Map<String, double[]> out = new LinkedHashMap<>();
        JSONArray a = attempts();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !"practice".equals(o.optString("mode"))) continue;
            String subject = o.optString("subject");
            double[] acc = out.get(subject);
            if (acc == null) {
                acc = new double[2];
                out.put(subject, acc);
            }
            acc[0] += o.optInt("percent");
            acc[1] += 1;
        }
        return out;
    }
}
