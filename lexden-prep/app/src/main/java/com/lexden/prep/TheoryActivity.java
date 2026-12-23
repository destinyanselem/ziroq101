package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * One WAEC/NECO-style theory question at a time. The student types an answer to each part and the app
 * marks it against the scheme; or answers on paper, opens the scheme and ticks the points made.
 */
public class TheoryActivity extends Activity {
    private Store store;
    private Ui ui;
    private JSONObject subject;
    private JSONObject question; // null: list
    private ScrollView scroll;
    private Theory.Script script;
    /** Per part: null (still writing), "app" (marked by the app) or "self" (scheme opened). */
    private String[] open;
    private boolean marking;
    private boolean passageOpen = true;

    static Intent intent(Activity from, String subjectId) {
        Intent i = new Intent(from, TheoryActivity.class);
        i.putExtra("subject", subjectId);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        String sid = getIntent().getStringExtra("subject");
        subject = sid == null ? null : Theory.subject(this, sid);
        if (subject == null) {
            Toast.makeText(this, "No theory questions for this subject yet.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (state != null) {
            String qid = state.getString("question");
            if (qid != null && Theory.find(subject, qid) != null) {
                openQuestion(Theory.find(subject, qid));
                try {
                    Theory.Script old = Theory.Script.fromJson(subject, new JSONObject(state.getString("script", "{}")));
                    if (old != null) script = old;
                } catch (org.json.JSONException e) {
                    // start the question again
                }
            }
        }
        render(0);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (question == null) return;
        out.putString("question", question.optString("id"));
        try {
            out.putString("script", script.toJson().toString());
        } catch (org.json.JSONException e) {
            // the answers are lost, not the screen
        }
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

    private void openQuestion(JSONObject q) {
        question = q;
        script = new Theory.Script(q);
        open = new String[script.answers.length];
        passageOpen = true;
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
                    + question.optString("topic") + " · " + Theory.total(question) + " marks", v -> {
                question = null;
                render(0);
            }));
            buildQuestion(body);
        }
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        LinearLayout.LayoutParams grow = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        page.addView(scroll, grow);
        android.view.View symbols = question == null ? null : Theory.symbols(ui, subject.optString("id"), this);
        if (symbols != null) page.addView(symbols);
        setContentView(page);
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private void buildList(LinearLayout body) {
        body.addView(ui.callout("HOW THIS WORKS", "Type your answer and tap “Mark my answer”. The app checks it against the marking scheme "
                + "and shows which points earned marks and why the others did not. If you answer on paper, open the scheme and tick your points. "
                + "The app follows rules, so it can miss a good answer written in an unusual way: tap a point to correct it.", ui.link));
        JSONObject progress = store.theoryProgress();
        LinearLayout list = ui.panel();
        List<JSONObject> qs = questions();
        for (int i = 0; i < qs.size(); i++) {
            final JSONObject q = qs.get(i);
            JSONObject p = progress.optJSONObject(q.optString("id"));
            JSONArray parts = q.optJSONArray("parts");
            String firstPart = parts == null || parts.length() == 0 ? "" : parts.optJSONObject(0).optString("q");
            String detail = first(firstPart) + "\n" + Theory.total(q) + " marks"
                    + (p == null ? "" : " · last score " + p.optInt("s") + "/" + p.optInt("n"));
            int pct = p == null ? -1 : p.optInt("s") * 100 / Math.max(1, p.optInt("n"));
            if (i > 0) list.addView(ui.divider());
            list.addView(ui.navRow((i + 1) + ". " + q.optString("topic"), detail, pct < 0 ? ui.muted : ui.scoreColor(pct), v -> {
                openQuestion(q);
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
        final String sid = subject.optString("id");
        if (!question.optString("stem").isEmpty()) {
            body.addView(Theory.stem(ui, question, passageOpen, v -> {
                passageOpen = !passageOpen;
                render(scroll.getScrollY());
            }));
        }
        JSONArray parts = question.optJSONArray("parts");
        boolean essay = Theory.isEssay(question);
        boolean allMarked = true;
        for (int i = 0; parts != null && i < parts.length(); i++) {
            final int pi = i;
            JSONObject part = parts.optJSONObject(i);
            LinearLayout p = ui.panel();
            p.addView(Theory.partHead(ui, question, part));
            TextView count = ui.text("", 13, ui.muted);
            if (essay) count.setText(Theory.wordCount(script.answers[i]));
            EditText box = Theory.box(ui, script.answers[i], essay ? "Write your essay here" : "Your answer", essay ? 12 : 3, t -> {
                script.answers[pi] = t;
                if (essay) count.setText(Theory.wordCount(t));
            });
            p.addView(box, ui.full(10));
            if (essay) p.addView(count, ui.full(4));

            if (open[i] == null) {
                allMarked = false;
                p.addView(ui.button(marking ? "Marking…" : essay ? "Mark my essay" : "Mark my answer", Ui.BRAND, Ui.WHITE, v -> mark(sid, pi)), ui.full(10));
                if (!essay) {
                    p.addView(ui.outlineButton("I answered on paper: show the scheme", v -> {
                        open[pi] = "self";
                        render(scroll.getScrollY());
                    }), ui.full(8));
                }
            } else {
                if (open[i].equals("self")) p.addView(ui.text("Tick each point you made, as strictly as an examiner would.", 13, ui.muted), ui.full(10));
                Theory.addMarked(ui, p, script, i, () -> render(scroll.getScrollY()));
                p.addView(ui.outlineButton("Improve my answer and mark again", v -> mark(sid, pi)), ui.full(10));
            }
            body.addView(p, ui.full(12));
        }

        LinearLayout end = ui.panel();
        end.setGravity(Gravity.CENTER_HORIZONTAL);
        if (allMarked) {
            final int score = script.got(), outOf = Theory.total(question);
            int pct = score * 100 / Math.max(1, outOf);
            TextView t = ui.bold("Total: " + score + " / " + outOf + " (" + pct + "%)", 18, ui.scoreColor(pct));
            t.setGravity(Gravity.CENTER);
            end.addView(t);
            end.addView(ui.button("Save my score", Ui.BRAND, Ui.WHITE, v -> {
                store.saveTheory(question.optString("id"), score, outOf);
                Toast.makeText(this, "Saved.", Toast.LENGTH_SHORT).show();
            }), ui.full(10));
        } else {
            end.addView(ui.text("Your total appears when every part has been marked.", 14, ui.muted));
        }
        List<JSONObject> qs = questions();
        int index = qs.indexOf(question);
        if (index + 1 < qs.size()) {
            end.addView(ui.outlineButton("Next question  ›", v -> {
                openQuestion(qs.get(index + 1));
                render(0);
            }), ui.full(8));
        }
        body.addView(end, ui.full(18));
    }

    private void mark(String sid, int part) {
        if (marking) return;
        if (script.answers[part].trim().isEmpty()) {
            Toast.makeText(this, "Type your answer first.", Toast.LENGTH_SHORT).show();
            return;
        }
        marking = true;
        final Theory.Script s = script;
        java.util.Arrays.fill(s.hand[part], 0);
        s.essayAdjust = 0;
        android.view.View f = getCurrentFocus();
        if (f != null) {
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        }
        render(scroll.getScrollY());
        new Thread(() -> {
            Theory.mark(getApplicationContext(), sid, s, part);
            runOnUiThread(() -> {
                marking = false;
                if (isDestroyed()) return;
                if (s == script) open[part] = "app";
                if (question != null) render(scroll.getScrollY());
            });
        }).start();
    }
}
