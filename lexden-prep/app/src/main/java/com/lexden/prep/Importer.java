package com.lexden.prep;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lets the user add their own questions (for example past questions they own) from a file.
 * Accepts the app's JSON format or a simple text format. Imported questions are kept in
 * files/imported.json on the phone and merged into the bank when it loads.
 */
final class Importer {
    static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String FILE = "imported.json";
    private static final String[] LETTERS = {"A", "B", "C", "D"};
    private static final Pattern TAG = Pattern.compile(
            "^(SUBJECT|EXAM|YEAR|SOURCE|TOPIC|DIFFICULTY|Q|QUESTION|ANS|ANSWER|EXP|EXPLANATION)\\s*:\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OPTION = Pattern.compile("^\\(?([A-Da-d])\\s*[:.)]\\s*(.*)$");

    static final String TEMPLATE =
            "# Lexden Prep question file\n"
            + "# Type your own questions below, save the file, then open Lexden Prep and choose\n"
            + "# Settings > Import questions.\n"
            + "#\n"
            + "# SUBJECT, EXAM, YEAR, SOURCE, TOPIC and DIFFICULTY apply to every question below them\n"
            + "# until you change them. EXAM can be JAMB, WAEC or NECO. DIFFICULTY can be Easy, Medium or\n"
            + "# Hard (Medium if left out). YEAR, SOURCE, TOPIC, DIFFICULTY and EXP (explanation) are optional.\n"
            + "# Leave a blank line between questions. Lines that start with # are ignored.\n"
            + "# Only import questions you are allowed to use, such as ones you wrote or your school gave you.\n"
            + "\n"
            + "SUBJECT: Physics\n"
            + "EXAM: JAMB\n"
            + "YEAR: 2020\n"
            + "SOURCE: School mock\n"
            + "DIFFICULTY: Easy\n"
            + "\n"
            + "Q: What is the SI unit of power?\n"
            + "A: joule\n"
            + "B: watt\n"
            + "C: newton\n"
            + "D: pascal\n"
            + "ANS: B\n"
            + "EXP: Power is the rate of doing work. It is measured in watts (joules per second).\n"
            + "\n"
            + "SUBJECT: English Language\n"
            + "TOPIC: Lexis\n"
            + "DIFFICULTY: Medium\n"
            + "\n"
            + "Q: Choose the option nearest in meaning to the word in capitals: The speech was very LUCID.\n"
            + "A: long\n"
            + "B: boring\n"
            + "C: clear\n"
            + "D: loud\n"
            + "ANS: C\n";

    private Importer() {}

    /** Result of reading a file: the questions found, grouped by subject, and what was skipped. */
    static final class Parsed {
        final JSONObject root = new JSONObject();
        final List<String> problems = new ArrayList<>();
        int count;

        Parsed() {
            try {
                root.put("subjects", new JSONArray());
            } catch (JSONException e) {
                throw new IllegalStateException(e);
            }
        }

        /** "Mathematics 12, Physics 3" */
        String summary() {
            StringBuilder b = new StringBuilder();
            JSONArray subs = root.optJSONArray("subjects");
            for (int i = 0; subs != null && i < subs.length(); i++) {
                JSONObject s = subs.optJSONObject(i);
                if (b.length() > 0) b.append(", ");
                b.append(s.optString("name")).append(' ').append(s.optJSONArray("questions").length());
            }
            return b.toString();
        }
    }

    // ---------- Reading a file ----------

    static Parsed parse(String text, JSONObject builtIn) {
        Parsed out = new Parsed();
        Map<String, String[]> known = knownSubjects(builtIn);
        String t = text.startsWith("\uFEFF") ? text.substring(1) : text;
        String head = t.trim();
        try {
            if (head.startsWith("{") || head.startsWith("[")) {
                parseJson(head, known, out);
            } else {
                parseText(t, known, out);
            }
        } catch (JSONException e) {
            out.problems.add("The file looks like JSON but could not be read: " + e.getMessage());
        }
        return out;
    }

    private static void parseJson(String text, Map<String, String[]> known, Parsed out) throws JSONException {
        if (text.startsWith("[")) {
            JSONArray qs = new JSONArray(text);
            for (int i = 0; i < qs.length(); i++) {
                JSONObject q = qs.optJSONObject(i);
                if (q == null) continue;
                String subject = q.optString("subject");
                if (subject.length() == 0) {
                    out.problems.add("Question " + (i + 1) + ": no \"subject\" given");
                    continue;
                }
                addQuestion(out, resolve(subject, known), null, cleanJson(q), "Question " + (i + 1));
            }
            return;
        }
        JSONObject root = new JSONObject(text);
        JSONArray subs = root.optJSONArray("subjects");
        if (subs == null) {
            out.problems.add("The JSON file has no \"subjects\" list.");
            return;
        }
        for (int i = 0; i < subs.length(); i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            String label = s.optString("name", s.optString("id"));
            if (label.length() == 0) {
                out.problems.add("Subject " + (i + 1) + ": no name");
                continue;
            }
            String[] subject = known.containsKey(norm(s.optString("id")))
                    ? known.get(norm(s.optString("id"))) : resolve(label, known);
            JSONArray passages = s.optJSONArray("passages");
            JSONArray qs = s.optJSONArray("questions");
            for (int j = 0; qs != null && j < qs.length(); j++) {
                JSONObject q = qs.optJSONObject(j);
                if (q == null) continue;
                addQuestion(out, subject, passages, cleanJson(q), label + " question " + (j + 1));
            }
        }
    }

    private static JSONObject cleanJson(JSONObject q) {
        JSONObject c = new JSONObject();
        try {
            for (String k : new String[]{"q", "answer", "explanation", "topic", "passage", "year", "source"}) {
                Object v = q.opt(k);
                if (v != null && v != JSONObject.NULL) c.put(k, String.valueOf(v).trim());
            }
            JSONObject opts = q.optJSONObject("options");
            if (opts != null) c.put("options", opts);
            JSONArray exams = q.optJSONArray("exams");
            if (exams != null) c.put("exams", exams);
            String a = normalizeAnswer(c.optString("answer"));
            if (a != null) c.put("answer", a);
            String d = normalizeLevel(q.optString("difficulty"));
            if (d != null) c.put("difficulty", d);
        } catch (JSONException e) {
            // leave the question incomplete; it is reported as skipped
        }
        return c;
    }

    private static void parseText(String text, Map<String, String[]> known, Parsed out) {
        String[] lines = text.split("\r?\n", -1);
        String[] subject = null;
        String exam = null, year = null, source = null, topic = null, level = null;
        Map<String, String> cur = null;
        int curLine = 0;
        String lastKey = null;
        for (int n = 0; n <= lines.length; n++) {
            String line = n < lines.length ? lines[n].trim() : "";
            boolean end = n == lines.length;
            if (line.startsWith("#")) continue;
            if (line.isEmpty()) {
                if (cur != null && (end || cur.containsKey("D") || cur.containsKey("ANS"))) {
                    finishText(out, subject, exam, year, source, topic, level, cur, curLine);
                    cur = null;
                }
                lastKey = null;
                if (end) break;
                continue;
            }
            Matcher m = TAG.matcher(line);
            if (m.matches()) {
                String key = m.group(1).toUpperCase(Locale.US);
                String value = m.group(2).trim();
                switch (key) {
                    case "SUBJECT":
                    case "EXAM":
                    case "YEAR":
                    case "SOURCE":
                    case "TOPIC":
                    case "DIFFICULTY":
                        if (cur != null) {
                            finishText(out, subject, exam, year, source, topic, level, cur, curLine);
                            cur = null;
                        }
                        if (key.equals("SUBJECT")) subject = value.isEmpty() ? null : resolve(value, known);
                        else if (key.equals("EXAM")) exam = value;
                        else if (key.equals("YEAR")) year = value;
                        else if (key.equals("SOURCE")) source = value;
                        else if (key.equals("DIFFICULTY")) {
                            level = normalizeLevel(value);
                            if (level == null && !value.isEmpty()) {
                                out.problems.add("Line " + (n + 1) + ": difficulty should be Easy, Medium or Hard; Medium is used");
                            }
                        } else topic = value;
                        lastKey = null;
                        break;
                    case "Q":
                    case "QUESTION":
                        if (cur != null) finishText(out, subject, exam, year, source, topic, level, cur, curLine);
                        cur = new HashMap<>();
                        curLine = n + 1;
                        cur.put("Q", value);
                        lastKey = "Q";
                        break;
                    default:
                        if (cur == null) {
                            out.problems.add("Line " + (n + 1) + ": " + key + " comes before any Q: line");
                            break;
                        }
                        String k = key.startsWith("ANS") ? "ANS" : "EXP";
                        cur.put(k, value);
                        lastKey = k;
                }
                continue;
            }
            Matcher o = OPTION.matcher(line);
            if (cur != null && o.matches()) {
                String k = o.group(1).toUpperCase(Locale.US);
                cur.put(k, o.group(2).trim());
                lastKey = k;
                continue;
            }
            if (cur != null && lastKey != null) {
                // A continuation of the previous field, e.g. a question that runs over two lines.
                String sep = lastKey.equals("Q") ? "\n" : " ";
                cur.put(lastKey, cur.get(lastKey) + sep + line);
            } else {
                out.problems.add("Line " + (n + 1) + ": not understood (\"" + shorten(line) + "\")");
            }
        }
    }

    private static void finishText(Parsed out, String[] subject, String exam, String year, String source,
                                   String topic, String level, Map<String, String> cur, int line) {
        String where = "Question at line " + line;
        if (subject == null) {
            out.problems.add(where + ": add a SUBJECT: line above it");
            return;
        }
        JSONObject q = new JSONObject();
        try {
            q.put("q", cur.containsKey("Q") ? cur.get("Q") : "");
            JSONObject opts = new JSONObject();
            for (String k : LETTERS) if (cur.containsKey(k)) opts.put(k, cur.get(k));
            q.put("options", opts);
            String a = normalizeAnswer(cur.get("ANS"));
            q.put("answer", a == null ? "" : a);
            if (cur.containsKey("EXP")) q.put("explanation", cur.get("EXP"));
            if (topic != null && !topic.isEmpty()) q.put("topic", topic);
            if (year != null && !year.isEmpty()) q.put("year", year);
            if (source != null && !source.isEmpty()) q.put("source", source);
            if (level != null) q.put("difficulty", level);
            String e = examTag(exam);
            if (e != null) q.put("exams", new JSONArray().put(e));
        } catch (JSONException e) {
            out.problems.add(where + ": could not be read");
            return;
        }
        addQuestion(out, subject, null, q, where);
    }

    /** "easy", "medium" or "hard" from text such as "Hard" or "EASY"; null if it is none of them. */
    static String normalizeLevel(String v) {
        if (v == null) return null;
        String t = v.trim().toLowerCase(Locale.US);
        return t.equals("easy") || t.equals("medium") || t.equals("hard") ? t : null;
    }

    private static void addQuestion(Parsed out, String[] subject, JSONArray passages, JSONObject q, String where) {
        String why = problem(q);
        if (why != null) {
            out.problems.add(where + ": " + why);
            return;
        }
        try {
            if (!q.has("explanation")) q.put("explanation", "");
            JSONObject s = subjectIn(out.root, subject);
            String p = q.optString("passage");
            if (p.length() > 0) {
                JSONObject passage = find(passages, p);
                if (passage == null) {
                    q.remove("passage");
                } else if (find(s.optJSONArray("passages"), p) == null) {
                    s.getJSONArray("passages").put(passage);
                }
            }
            s.getJSONArray("questions").put(q);
            out.count++;
        } catch (JSONException e) {
            out.problems.add(where + ": could not be added");
        }
    }

    private static String problem(JSONObject q) {
        if (q.optString("q").trim().isEmpty()) return "the question text is missing";
        JSONObject o = q.optJSONObject("options");
        for (String k : LETTERS) {
            if (o == null || o.optString(k).trim().isEmpty()) return "option " + k + " is missing";
        }
        if (normalizeAnswer(q.optString("answer")) == null) return "the answer must be A, B, C or D";
        return null;
    }

    private static JSONObject subjectIn(JSONObject root, String[] subject) throws JSONException {
        JSONArray subs = root.getJSONArray("subjects");
        for (int i = 0; i < subs.length(); i++) {
            JSONObject s = subs.getJSONObject(i);
            if (subject[0].equals(s.getString("id"))) return s;
        }
        JSONObject s = new JSONObject();
        s.put("id", subject[0]);
        s.put("name", subject[1]);
        s.put("questions", new JSONArray());
        s.put("passages", new JSONArray());
        subs.put(s);
        return s;
    }

    private static JSONObject find(JSONArray arr, String id) {
        for (int i = 0; arr != null && i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && id.equals(o.optString("id"))) return o;
        }
        return null;
    }

    static String normalizeAnswer(String raw) {
        if (raw == null) return null;
        String a = raw.trim().replaceAll("^[(\\[]|[)\\].:]$", "").trim().toUpperCase(Locale.US);
        if (a.startsWith("OPTION ")) a = a.substring(7).trim();
        return a.length() == 1 && "ABCD".contains(a) ? a : null;
    }

    private static String examTag(String exam) {
        if (exam == null) return null;
        String e = exam.trim().toUpperCase(Locale.US);
        if (e.equals("UTME") || e.startsWith("JAMB")) return "JAMB";
        if (e.startsWith("WAEC") || e.startsWith("WASSCE")) return "WAEC";
        if (e.startsWith("NECO")) return "NECO";
        return null;
    }

    // ---------- Subject names ----------

    /** normalised name or id -> {id, display name} for the built-in subjects. */
    private static Map<String, String[]> knownSubjects(JSONObject builtIn) {
        Map<String, String[]> m = new HashMap<>();
        JSONArray subs = builtIn == null ? null : builtIn.optJSONArray("subjects");
        for (int i = 0; subs != null && i < subs.length(); i++) {
            JSONObject s = subs.optJSONObject(i);
            if (s == null) continue;
            String[] v = {s.optString("id"), s.optString("name")};
            m.put(norm(v[0]), v);
            m.put(norm(v[1]), v);
        }
        alias(m, "english", "useofenglish", "eng", "englishlang");
        alias(m, "mathematics", "maths", "math", "generalmathematics", "mth");
        alias(m, "government", "govt", "gov");
        alias(m, "economics", "econs", "eco");
        alias(m, "biology", "bio");
        alias(m, "chemistry", "chem");
        alias(m, "physics", "phy");
        alias(m, "civic", "civiceducation", "civics", "civ");
        alias(m, "computer", "computerstudies", "computerscience", "ict", "cmp");
        alias(m, "agric", "agriculturalscience", "agriculture", "agricscience", "agr");
        alias(m, "geography", "geo");
        alias(m, "animalhusbandry", "livestock", "livestockfarming", "ah");
        return m;
    }

    private static void alias(Map<String, String[]> m, String id, String... names) {
        String[] v = m.get(id);
        if (v == null) return;
        for (String n : names) m.put(n, v);
    }

    private static String[] resolve(String name, Map<String, String[]> known) {
        String key = norm(name);
        String[] v = known.get(key);
        if (v != null) return v;
        v = new String[]{"u-" + key, name.trim()};
        known.put(key, v);
        return v;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    private static String shorten(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    // ---------- Stored imports ----------

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    private static JSONObject stored(Context c) {
        File f = file(c);
        if (!f.exists()) return null;
        try (InputStream in = new FileInputStream(f)) {
            return new JSONObject(Questions.readAll(in));
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    /** Number of imported questions saved on this phone. */
    static int count(Context c) {
        JSONObject s = stored(c);
        int n = 0;
        JSONArray subs = s == null ? null : s.optJSONArray("subjects");
        for (int i = 0; subs != null && i < subs.length(); i++) {
            JSONArray qs = subs.optJSONObject(i).optJSONArray("questions");
            if (qs != null) n += qs.length();
        }
        return n;
    }

    static boolean clear(Context c) {
        File f = file(c);
        return !f.exists() || f.delete();
    }

    /** Adds the parsed questions to the saved imports, giving them new ids. Returns how many were added. */
    static int save(Context c, Parsed parsed) throws IOException, JSONException {
        JSONObject root = stored(c);
        if (root == null) {
            root = new JSONObject();
            root.put("subjects", new JSONArray());
        }
        int next = root.optInt("next", 1);
        int added = 0;
        JSONArray subs = parsed.root.getJSONArray("subjects");
        for (int i = 0; i < subs.length(); i++) {
            JSONObject in = subs.getJSONObject(i);
            JSONObject target = subjectIn(root, new String[]{in.getString("id"), in.getString("name")});
            if (!target.has("passages")) target.put("passages", new JSONArray());
            Map<String, String> passageIds = new LinkedHashMap<>();
            JSONArray ps = in.optJSONArray("passages");
            for (int j = 0; ps != null && j < ps.length(); j++) {
                JSONObject p = new JSONObject(ps.getJSONObject(j).toString());
                String id = "imp-p" + (next++);
                passageIds.put(p.optString("id"), id);
                p.put("id", id);
                target.getJSONArray("passages").put(p);
            }
            JSONArray qs = in.getJSONArray("questions");
            for (int j = 0; j < qs.length(); j++) {
                JSONObject q = qs.getJSONObject(j);
                q.put("id", "imp-" + (next++));
                q.put("imported", true);
                String p = q.optString("passage");
                if (p.length() > 0) {
                    if (passageIds.containsKey(p)) q.put("passage", passageIds.get(p));
                    else q.remove("passage");
                }
                target.getJSONArray("questions").put(q);
                added++;
            }
        }
        root.put("next", next);
        File f = file(c);
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
        }
        if (!tmp.renameTo(f)) throw new IOException("Could not save the imported questions.");
        return added;
    }

    /** Adds saved imports to a freshly loaded bank. */
    static void mergeInto(Context c, JSONObject bank) throws JSONException {
        JSONObject root = stored(c);
        JSONArray subs = root == null ? null : root.optJSONArray("subjects");
        if (subs == null) return;
        JSONArray target = bank.getJSONArray("subjects");
        for (int i = 0; i < subs.length(); i++) {
            JSONObject in = subs.optJSONObject(i);
            if (in == null) continue;
            JSONObject existing = null;
            for (int j = 0; j < target.length(); j++) {
                if (in.optString("id").equals(target.getJSONObject(j).optString("id"))) existing = target.getJSONObject(j);
            }
            if (existing == null) {
                target.put(in);
                continue;
            }
            JSONArray qs = in.optJSONArray("questions");
            for (int j = 0; qs != null && j < qs.length(); j++) existing.getJSONArray("questions").put(qs.get(j));
            JSONArray ps = in.optJSONArray("passages");
            if (ps != null && ps.length() > 0) {
                if (!existing.has("passages")) existing.put("passages", new JSONArray());
                for (int j = 0; j < ps.length(); j++) existing.getJSONArray("passages").put(ps.get(j));
            }
        }
    }
}
