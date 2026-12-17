package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * WAEC/NECO-style theory (essay) questions. The student writes an answer to each part, then opens
 * the marking scheme and ticks the points they made, the way an examiner marks a script.
 */
public class TheoryActivity extends Activity {
    private static JSONObject root;
    private Store store;
    private Ui ui;
    private JSONObject subject;
    private JSONObject question; // null: list
    private ScrollView scroll;
    /** Per part: the typed answer, whether the scheme is open, and which points are ticked. */
    private final Map<String, String> typed = new HashMap<>();
    private final Map<String, Boolean> open = new HashMap<>();
    private final Map<String, boolean[]> ticks = new HashMap<>();

    static Intent intent(Activity from, String subjectId) {
        Intent i = new Intent(from, TheoryActivity.class);
        i.putExtra("subject", subjectId);
        return i;
    }

    static synchronized JSONObject load(Activity a) throws Exception {
        if (root == null) {
            try (InputStream in = a.getAssets().open("theory.json")) {
                root = new JSONObject(Questions.readAll(in));
            }
        }
        return root;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        String sid = getIntent().getStringExtra("subject");
        try {
            JSONArray subs = load(this).optJSONArray("subjects");
            for (int i = 0; subs != null && i < subs.length(); i++) {
                if (subs.optJSONObject(i).optString("id").equals(sid)) subject = subs.optJSONObject(i);
            }
        } catch (Exception e) {
            subject = null;
        }
        if (subject == null) {
            Toast.makeText(this, "No theory questions for this subject yet.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (state != null) {
            String qid = state.getString("question");
            if (qid != null) question = find(qid);
        }
        render(0);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (question != null) out.putString("question", question.optString("id"));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (subject != null) render(scroll == null ? 0 : scroll.getScrollY());
    }

    @Override
    public void onBackPressed() {
        if (question != null) {
            question = null;
            render(0);
        } else {
            super.onBackPressed();
        }
    }

    private List<JSONObject> questions() {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = subject.optJSONArray("questions");
        for (int i = 0; a != null && i < a.length(); i++) out.add(a.optJSONObject(i));
        return out;
    }

    private JSONObject find(String id) {
        for (JSONObject q : questions()) if (q.optString("id").equals(id)) return q;
        return null;
    }

    private static int total(JSONObject q) {
        int n = 0;
        JSONArray parts = q.optJSONArray("parts");
        for (int i = 0; parts != null && i < parts.length(); i++) n += parts.optJSONObject(i).optInt("marks");
        return n;
    }

    private void render(int scrollY) {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(28));
        if (question == null) {
            page.addView(ui.topBar(subject.optString("name") + " theory", "WAEC/NECO-style written questions", v -> finish()));
            buildList(body);
        } else {
            int index = questions().indexOf(question);
            page.addView(ui.topBar("Question " + (index + 1), question.optString("exam", "WAEC/NECO") + " · "
                    + question.optString("topic") + " · " + total(question) + " marks", v -> {
                question = null;
                render(0);
            }));
            buildQuestion(body);
        }
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private void buildList(LinearLayout body) {
        body.addView(ui.callout("HOW THIS WORKS", "Answer on paper or in the boxes, like the real exam. Then open the marking "
                + "scheme for each part and tick every point you made. Be honest — that is how examiners mark, and it shows "
                + "you exactly which words earn marks.", ui.link));
        JSONObject progress = store.theoryProgress();
        LinearLayout list = ui.panel();
        List<JSONObject> qs = questions();
        for (int i = 0; i < qs.size(); i++) {
            final JSONObject q = qs.get(i);
            JSONObject p = progress.optJSONObject(q.optString("id"));
            JSONArray parts = q.optJSONArray("parts");
            String firstPart = parts == null || parts.length() == 0 ? "" : parts.optJSONObject(0).optString("q");
            String detail = first(firstPart) + "\n" + total(q) + " marks"
                    + (p == null ? "" : " · last score " + p.optInt("s") + "/" + p.optInt("n"));
            int pct = p == null ? -1 : p.optInt("s") * 100 / Math.max(1, p.optInt("n"));
            if (i > 0) list.addView(ui.divider());
            list.addView(ui.navRow((i + 1) + ". " + q.optString("topic"), detail, pct < 0 ? ui.muted : ui.scoreColor(pct), v -> {
                question = q;
                typed.clear();
                open.clear();
                ticks.clear();
                render(0);
            }));
        }
        body.addView(list, ui.full(14));
    }

    private static String first(String s) {
        String t = s.replace('\n', ' ');
        return t.length() > 70 ? t.substring(0, 67) + "…" : t;
    }

    private void buildQuestion(LinearLayout body) {
        if (!question.optString("stem").isEmpty()) {
            LinearLayout stem = ui.panel();
            stem.addView(ui.text(question.optString("stem"), 16, ui.fg));
            body.addView(stem);
        }
        JSONArray parts = question.optJSONArray("parts");
        int got = 0, all = 0;
        boolean allMarked = true;
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject part = parts.optJSONObject(i);
            final String key = String.valueOf(i);
            int marks = part.optInt("marks");
            int each = Math.max(1, part.optInt("each", 1));
            JSONArray points = part.optJSONArray("points");
            int n = points == null ? 0 : points.length();
            boolean[] t = ticks.get(key);
            if (t == null || t.length != n) {
                t = new boolean[n];
                ticks.put(key, t);
            }
            LinearLayout p = ui.panel();
            LinearLayout head = ui.row();
            head.setGravity(Gravity.TOP);
            head.addView(ui.bold(part.optString("label"), 16, ui.link), new LinearLayout.LayoutParams(ui.dp(36), LinearLayout.LayoutParams.WRAP_CONTENT));
            head.addView(ui.text(part.optString("q"), 16, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(ui.bold("[" + marks + "]", 14, ui.muted));
            p.addView(head);

            EditText box = new EditText(this);
            box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            box.setMinLines(2);
            box.setGravity(Gravity.TOP);
            box.setHint("Your answer (optional — paper works too)");
            box.setTextColor(ui.fg);
            box.setHintTextColor(ui.muted);
            box.setTextSize(15);
            box.setBackground(ui.outlined(ui.bg, ui.line, 10));
            box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            String old = typed.get(key);
            if (old != null) box.setText(old);
            box.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }

                public void afterTextChanged(android.text.Editable s) {
                    typed.put(key, s.toString());
                }
            });
            p.addView(box, ui.full(10));

            boolean isOpen = Boolean.TRUE.equals(open.get(key));
            if (!isOpen) {
                allMarked = false;
                p.addView(ui.outlineButton("Show marking scheme", v -> {
                    open.put(key, true);
                    render(scroll.getScrollY());
                }), ui.full(10));
            } else {
                String how;
                if (n * each > marks) how = "Marking scheme — any " + marks / each + " of these, " + each + (each == 1 ? " mark" : " marks") + " each. Tick what you wrote:";
                else if (each > 1) how = "Marking scheme — " + each + " marks for each point. Tick each point you made:";
                else how = "Marking scheme — tick each point you made:";
                p.addView(ui.bold(how, 13, ui.amber()), ui.full(12));
                int ticked = 0;
                for (int k = 0; k < n; k++) {
                    final int pk = k;
                    final boolean[] tt = t;
                    boolean on = t[k];
                    if (on) ticked++;
                    TextView row = ui.text((on ? "☑  " : "☐  ") + points.optString(k), 15, on ? ui.good : ui.fg);
                    row.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
                    row.setMinHeight(ui.dp(44));
                    row.setBackground(ui.ripple(ui.outlined(on ? ui.goodSoft : ui.card, on ? ui.good : ui.line, 10)));
                    row.setClickable(true);
                    row.setOnClickListener(v -> {
                        tt[pk] = !tt[pk];
                        render(scroll.getScrollY());
                    });
                    p.addView(row, ui.full(6));
                }
                int score = Math.min(marks, ticked * each);
                got += score;
                p.addView(ui.bold("Your mark: " + score + " / " + marks, 14, ui.scoreColor(score * 100 / Math.max(1, marks))), ui.full(8));
                if (!part.optString("note").isEmpty()) p.addView(ui.callout("EXAMINER'S TIP", part.optString("note"), ui.link), ui.full(8));
            }
            all += marks;
            body.addView(p, ui.full(12));
        }

        LinearLayout end = ui.panel();
        end.setGravity(Gravity.CENTER_HORIZONTAL);
        if (allMarked) {
            int pct = got * 100 / Math.max(1, all);
            TextView t = ui.bold("Total: " + got + " / " + all + " (" + pct + "%)", 18, ui.scoreColor(pct));
            t.setGravity(Gravity.CENTER);
            end.addView(t);
            final int score = got, outOf = all;
            end.addView(ui.button("Save my score", Ui.BRAND, Ui.WHITE, v -> {
                store.saveTheory(question.optString("id"), score, outOf);
                Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
            }), ui.full(10));
        } else {
            end.addView(ui.text("Open the marking scheme for every part to see your total.", 14, ui.muted));
        }
        List<JSONObject> qs = questions();
        int index = qs.indexOf(question);
        if (index + 1 < qs.size()) {
            end.addView(ui.outlineButton("Next question  ›", v -> {
                question = qs.get(index + 1);
                typed.clear();
                open.clear();
                ticks.clear();
                render(0);
            }), ui.full(8));
        }
        body.addView(end, ui.full(18));
    }
}
