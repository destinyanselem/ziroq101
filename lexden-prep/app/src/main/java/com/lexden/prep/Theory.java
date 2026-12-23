package com.lexden.prep;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Written (theory) questions: loading them, a student's script, marking it, and showing the marked script. */
final class Theory {
    static final int ESSAY_MARKS = 50;
    private static JSONObject root;
    private static Marker marker;

    private Theory() {}

    static synchronized JSONObject load(Context c) throws Exception {
        if (root == null) {
            try (InputStream in = c.getAssets().open("theory.json")) {
                root = new JSONObject(Questions.readAll(in));
            }
        }
        return root;
    }

    /** The subject with this id, or null. */
    static JSONObject subject(Context c, String id) {
        try {
            JSONArray subs = load(c).getJSONArray("subjects");
            for (int i = 0; i < subs.length(); i++) if (subs.getJSONObject(i).optString("id").equals(id)) return subs.getJSONObject(i);
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    static JSONObject find(JSONObject subject, String id) {
        JSONArray a = subject.optJSONArray("questions");
        for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i);
        return null;
    }

    static boolean isEssay(JSONObject q) {
        return !q.optString("essay").isEmpty();
    }

    /** Marks for the whole question. Essays carry WAEC's 50. */
    static int total(JSONObject q) {
        if (isEssay(q)) return ESSAY_MARKS;
        int n = 0;
        JSONArray parts = q.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) n += parts.optJSONObject(i).optInt("marks");
        return n;
    }

    // ---------- A script ----------

    /** One question answered by a student, with the marks and any corrections made by hand. */
    static final class Script {
        final JSONObject q;
        final String[] answers;
        /** Per part and point: 1 ticked by the student, -1 crossed, 0 as marked. */
        final int[][] hand;
        int essayAdjust;
        /** Filled in by mark(). */
        Marker.Part[] parts;
        Marker.Essay essay;

        Script(JSONObject q) {
            this.q = q;
            JSONArray p = q.optJSONArray("parts");
            int n = p == null ? 0 : p.length();
            answers = new String[n];
            Arrays.fill(answers, "");
            hand = new int[n][];
            for (int i = 0; i < n; i++) hand[i] = new int[p.optJSONObject(i).optJSONArray("points").length()];
        }

        boolean answered() {
            for (String a : answers) if (!a.trim().isEmpty()) return true;
            return false;
        }

        boolean marked(int part) {
            return isEssay(q) ? essay != null : parts != null && parts[part] != null;
        }

        int partMarks(int i) {
            if (isEssay(q)) return essay == null ? 0 : Math.max(0, Math.min(ESSAY_MARKS, essay.total() + essayAdjust));
            JSONObject p = q.optJSONArray("parts").optJSONObject(i);
            int marks = p.optInt("marks"), each = Math.max(1, p.optInt("each", 1));
            int[] best = new int[hand[i].length];
            for (int k = 0; k < best.length; k++) best[k] = pointMarks(i, k, each);
            Arrays.sort(best);
            int got = 0, most = (marks + each - 1) / each;
            for (int k = 0; k < Math.min(most, best.length); k++) got += best[best.length - 1 - k];
            return Math.min(marks, got);
        }

        int pointMarks(int i, int k, int each) {
            if (hand[i][k] != 0) return hand[i][k] > 0 ? each : 0;
            return parts == null || parts[i] == null ? 0 : parts[i].points[k].marks;
        }

        int got() {
            if (isEssay(q)) return partMarks(0);
            int n = 0;
            for (int i = 0; i < answers.length; i++) n += partMarks(i);
            return n;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("q", q.optString("id"));
            JSONArray a = new JSONArray(), h = new JSONArray();
            for (String s : answers) a.put(s);
            for (int[] r : hand) {
                JSONArray x = new JSONArray();
                for (int v : r) x.put(v);
                h.put(x);
            }
            return o.put("a", a).put("h", h).put("e", essayAdjust);
        }

        static Script fromJson(JSONObject subject, JSONObject o) {
            JSONObject q = find(subject, o.optString("q"));
            if (q == null) return null;
            Script s = new Script(q);
            JSONArray a = o.optJSONArray("a"), h = o.optJSONArray("h");
            for (int i = 0; i < s.answers.length; i++) {
                if (a != null) s.answers[i] = a.optString(i);
                JSONArray r = h == null ? null : h.optJSONArray(i);
                for (int k = 0; r != null && k < s.hand[i].length; k++) s.hand[i][k] = r.optInt(k);
            }
            s.essayAdjust = o.optInt("e");
            return s;
        }
    }

    // ---------- Marking ----------

    /** Marks one part (or the whole essay). Slow the first time: call it away from the main thread. */
    static synchronized void mark(Context c, String subjectId, Script s, int part) {
        if (marker == null) {
            Set<String> words = new HashSet<>(100000);
            try (BufferedReader in = new BufferedReader(new InputStreamReader(c.getAssets().open("words.txt"), StandardCharsets.UTF_8))) {
                for (String w; (w = in.readLine()) != null; ) words.add(w);
            } catch (java.io.IOException e) {
                words.clear(); // the marker then skips its spelling checks
            }
            marker = new Marker(words);
        }
        JSONObject p = s.q.optJSONArray("parts").optJSONObject(part);
        String[] points = strings(p.optJSONArray("points")), keys = strings(p.optJSONArray("keys"));
        if (isEssay(s.q)) {
            s.essay = marker.essay(s.q.optString("essay"), points, keys, s.answers[part]);
            return;
        }
        String sec = s.q.optString("sec");
        String passage = subjectId.equals("english") && (sec.equals("2B") || sec.equals("2C")) ? s.q.optString("stem") : "";
        Marker.Part m = marker.mark(subjectId, p.optString("q"), points, keys, p.optInt("marks"), Math.max(1, p.optInt("each", 1)), s.answers[part], passage);
        if (s.parts == null) s.parts = new Marker.Part[s.answers.length];
        s.parts[part] = m;
    }

    static void markAll(Context c, String subjectId, Script s) {
        for (int i = 0; i < s.answers.length; i++) mark(c, subjectId, s, i);
    }

    private static String[] strings(JSONArray a) {
        if (a == null) return null;
        String[] out = new String[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = a.optString(i);
        return out;
    }

    // ---------- Views ----------

    /** A question's text: a long passage folds away, a short stem is a plain panel. */
    static View stem(Ui ui, JSONObject q, boolean open, View.OnClickListener toggle) {
        String stem = q.optString("stem");
        if (stem.length() > 700) return ui.passagePanel("Read the passage", stem, open, toggle);
        LinearLayout p = ui.panel();
        p.addView(ui.text(stem, 16, ui.fg));
        return p;
    }

    static LinearLayout partHead(Ui ui, JSONObject q, JSONObject part) {
        LinearLayout head = ui.row();
        head.setGravity(Gravity.TOP);
        String label = part.optString("label");
        if (!isEssay(q)) {
            TextView l = ui.bold(label, 16, ui.link);
            l.setPadding(0, 0, ui.dp(8), 0);
            l.setMinWidth(ui.dp(36));
            head.addView(l);
        }
        head.addView(ui.text(isEssay(q) ? "Write your essay. WAEC asks for at least " + Marker.ESSAY_WORDS + " words." : part.optString("q"), 16, ui.fg),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView m = ui.bold("[" + (isEssay(q) ? ESSAY_MARKS : part.optInt("marks")) + "]", 14, ui.muted);
        m.setPadding(ui.dp(6), 0, 0, 0);
        head.addView(m);
        return head;
    }

    interface Typed {
        void changed(String text);
    }

    static EditText box(Ui ui, String text, String hint, int lines, Typed typed) {
        EditText box = new EditText(ui.c);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setMinLines(lines);
        box.setGravity(Gravity.TOP);
        box.setHint(hint);
        box.setTextColor(ui.fg);
        box.setHintTextColor(ui.muted);
        box.setTextSize(16);
        box.setSaveEnabled(false);
        box.setBackground(ui.outlined(ui.bg, ui.line, 10));
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        box.setText(text);
        box.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                typed.changed(s.toString());
            }
        });
        return box;
    }

    static int words(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /** "312 of 450 words", for essays. */
    static String wordCount(String s) {
        return words(s) + " of at least " + Marker.ESSAY_WORDS + " words";
    }

    private static final String MATHS = "√ ² ³ ⁻¹ × ÷ ± π θ ° ⅓ ½ ≤ ≥ ≠ ∠ ∩ ∪ ( ) / =";
    private static final String CHEM = "→ ⇌ ⁺ ⁻ ²⁺ ²⁻ ³⁺ ₂ ₃ ₄ × ÷ ° ΔH λ ( ) / =";
    private static final String PHYS = "² ³ ⁻¹ ⁻² × ÷ ± √ π θ λ ρ μ Ω Δ ° ½ ( ) / =";
    private static final String CODE = "= \" ( ) : ; , + - * / < > <= >= <>";

    /** Symbols a phone keyboard hides. Null for subjects that do not need them. */
    static View symbols(Ui ui, String subjectId, Activity a) {
        String set;
        switch (subjectId) {
            case "mathematics": case "economics": case "geography": set = MATHS; break;
            case "chemistry": set = CHEM; break;
            case "physics": set = PHYS; break;
            case "computer": set = CODE; break;
            default: return null;
        }
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4));
        for (String s : set.split(" ")) {
            TextView t = ui.bold(s, 17, ui.fg);
            t.setGravity(Gravity.CENTER);
            t.setBackground(ui.ripple(ui.outlined(ui.card, ui.line, 8)));
            t.setClickable(true);
            t.setContentDescription("Insert " + s);
            t.setOnClickListener(v -> {
                View f = a.getCurrentFocus();
                if (!(f instanceof EditText)) return;
                Editable e = ((EditText) f).getText();
                int from = Math.max(0, ((EditText) f).getSelectionStart()), to = Math.max(from, ((EditText) f).getSelectionEnd());
                e.replace(from, to, s);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(s.length() > 1 ? 50 : 42), ui.dp(42));
            lp.rightMargin = ui.dp(5);
            row.addView(t, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(ui.c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(ui.bg);
        hs.addView(row);
        return hs;
    }

    /** The marked part: each point of the scheme with its verdict. Tapping a point corrects the app. */
    static void addMarked(Ui ui, LinearLayout p, Script s, int i, Runnable changed) {
        JSONObject part = s.q.optJSONArray("parts").optJSONObject(i);
        if (isEssay(s.q)) {
            addEssay(ui, p, s, changed);
            return;
        }
        int marks = part.optInt("marks"), each = Math.max(1, part.optInt("each", 1));
        JSONArray points = part.optJSONArray("points");
        int score = s.partMarks(i);
        p.addView(ui.bold("Mark: " + score + " / " + marks, 16, ui.scoreColor(score * 100 / Math.max(1, marks))), ui.full(10));
        String how = points.length() * each > marks
                ? "Marking scheme: any " + (marks + each - 1) / each + " of these, " + each + (each == 1 ? " mark each" : " marks each")
                : "Marking scheme" + (each > 1 ? ": " + each + " marks each" : "");
        p.addView(ui.bold(how, 13, ui.amber()), ui.full(4));
        for (int k = 0; k < points.length(); k++) {
            final int pk = k;
            int m = s.pointMarks(i, k, each);
            boolean on = m >= each;
            boolean auto = s.parts != null && s.parts[i] != null;
            String why = s.hand[i][k] != 0 ? "Corrected by you." : auto ? s.parts[i].points[k].why : "";
            LinearLayout row = ui.column();
            row.addView(ui.text((on ? "✓  " : m > 0 ? "½  " : auto || s.hand[i][k] != 0 ? "✗  " : "☐  ") + points.optString(k), 15, on ? ui.good : ui.fg));
            if (!why.isEmpty() && !(on && why.equals("Point made."))) row.addView(ui.text(why, 13, on || m > 0 ? ui.amber() : ui.muted), ui.full(2));
            row.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
            row.setMinimumHeight(ui.dp(44));
            row.setBackground(ui.ripple(ui.outlined(on ? ui.goodSoft : ui.card, on ? ui.good : ui.line, 10)));
            row.setClickable(true);
            row.setContentDescription(points.optString(k) + (on ? ", mark earned" : ", no mark") + ". Tap to change.");
            row.setOnClickListener(v -> {
                s.hand[i][pk] = on ? -1 : 1;
                changed.run();
            });
            p.addView(row, ui.full(6));
        }
        if (s.parts != null && s.parts[i] != null) for (String n : s.parts[i].notes) p.addView(ui.text("• " + n, 14, ui.amber()), ui.full(6));
        if (!part.optString("note").isEmpty()) p.addView(ui.callout("EXAMINER'S TIP", part.optString("note"), ui.link), ui.full(8));
    }

    private static void addEssay(Ui ui, LinearLayout p, Script s, Runnable changed) {
        Marker.Essay e = s.essay;
        if (e == null) return;
        int score = s.partMarks(0);
        p.addView(ui.bold("Estimated mark: " + score + " / " + ESSAY_MARKS, 17, ui.scoreColor(score * 2)), ui.full(10));
        p.addView(ui.text(e.words + " words. This is an estimate. The app checks ideas, layout, sentences and common errors, but it cannot judge style "
                + "or whether your story moves the reader. Let a teacher read it too.", 13, ui.muted), ui.full(4));
        JSONArray points = s.q.optJSONArray("parts").optJSONObject(0).optJSONArray("points");
        heading(ui, p, "Content", e.content, 10);
        for (int k = 0; k < points.length(); k++) {
            boolean ok = e.contentPoints[k].ok;
            p.addView(ui.text((ok ? "✓  " : "–  ") + points.optString(k), 14, ok ? ui.good : ui.muted), ui.full(3));
        }
        p.addView(ui.text("Five or six ideas like these, each developed in its own paragraph, make full content. Good ideas of your own count too, "
                + "but the app may not recognise them.", 13, ui.muted), ui.full(4));
        heading(ui, p, "Organisation", e.organisation, 10);
        notes(ui, p, e.organisationNotes);
        heading(ui, p, "Expression", e.expression, 20);
        notes(ui, p, e.expressionNotes);
        heading(ui, p, "Mechanical accuracy", e.accuracy, 10);
        if (e.errors.isEmpty()) p.addView(ui.text("No common errors found.", 14, ui.good), ui.full(3));
        for (String n : e.errors) p.addView(ui.text("✗  " + n, 14, ui.bad), ui.full(3));
        LinearLayout row = ui.row();
        row.addView(ui.outlineButton("− 1 mark", v -> {
            s.essayAdjust--;
            changed.run();
        }), ui.weight(3));
        row.addView(ui.outlineButton("+ 1 mark", v -> {
            s.essayAdjust++;
            changed.run();
        }), ui.weight(3));
        p.addView(ui.text("Did a teacher mark it differently? Change the mark:", 13, ui.muted), ui.full(12));
        p.addView(row, ui.full(6));
        String tip = s.q.optJSONArray("parts").optJSONObject(0).optString("note");
        if (!tip.isEmpty()) p.addView(ui.callout("EXAMINER'S TIP", tip, ui.link), ui.full(8));
    }

    private static void heading(Ui ui, LinearLayout p, String name, int got, int of) {
        p.addView(ui.bold(name + ": " + got + " / " + of, 15, ui.scoreColor(got * 100 / of)), ui.full(12));
    }

    private static void notes(Ui ui, LinearLayout p, List<String> notes) {
        for (String n : notes) p.addView(ui.text(n, 14, n.startsWith("✓") ? ui.good : ui.bad), ui.full(3));
    }
}
