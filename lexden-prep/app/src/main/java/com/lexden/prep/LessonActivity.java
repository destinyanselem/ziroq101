package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/**
 * One study lesson: the big idea, an everyday picture, explanations, worked examples, a memory
 * hook, the usual exam trap and quick self-checks that give feedback straight away.
 */
public class LessonActivity extends Activity {
    private Store store;
    private Ui ui;
    private JSONObject subject;
    private JSONObject lesson;
    private String[] answers;
    private boolean finished;
    private ScrollView scroll;

    static Intent intent(Activity from, String subjectId, String lessonId) {
        Intent i = new Intent(from, LessonActivity.class);
        i.putExtra("subject", subjectId);
        i.putExtra("lesson", lessonId);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        try {
            subject = Lessons.subject(Lessons.load(this), getIntent().getStringExtra("subject"));
            int i = subject == null ? -1 : Lessons.indexOf(subject, getIntent().getStringExtra("lesson"));
            lesson = i < 0 ? null : Lessons.topics(subject).get(i);
        } catch (Exception e) {
            lesson = null;
        }
        if (lesson == null) {
            Toast.makeText(this, "This lesson could not be opened.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        answers = state == null ? null : state.getStringArray("answers");
        if (answers == null || answers.length != Lessons.checks(lesson)) answers = new String[Lessons.checks(lesson)];
        finished = state != null && state.getBoolean("finished");
        render(state == null ? 0 : state.getInt("scrollY"));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArray("answers", answers);
        out.putBoolean("finished", finished);
        if (scroll != null) out.putInt("scrollY", scroll.getScrollY());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (lesson != null) render(scroll == null ? 0 : scroll.getScrollY());
    }

    private void render(int scrollY) {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        List<JSONObject> all = Lessons.topics(subject);
        int index = Lessons.indexOf(subject, lesson.optString("id"));

        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        page.addView(ui.topBar(lesson.optString("title"),
                subject.optString("name") + " · Lesson " + (index + 1) + " of " + all.size(), v -> finish()));

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(28));
        String level = lesson.optString("level");
        if (!level.isEmpty()) body.addView(ui.text(level + " · about " + minutes() + " min", 12, ui.muted));
        body.addView(ui.bold(lesson.optString("summary"), 19, ui.fg), ui.full(6));

        JSONArray blocks = lesson.optJSONArray("blocks");
        int check = 0;
        for (int i = 0; blocks != null && i < blocks.length(); i++) {
            JSONObject b = blocks.optJSONObject(i);
            if (b == null) continue;
            String type = b.optString("type");
            switch (type) {
                case "key":
                    body.addView(ui.callout("THE BIG IDEA", b.optString("text"), ui.link), ui.full(16));
                    break;
                case "picture":
                    body.addView(ui.callout("PICTURE IT", b.optString("text"), ui.amber()), ui.full(14));
                    break;
                case "tip":
                    body.addView(ui.callout("REMEMBER IT", b.optString("text"), ui.good), ui.full(14));
                    break;
                case "trap":
                    body.addView(ui.callout("EXAM TRAP", b.optString("text"), ui.bad), ui.full(14));
                    break;
                case "text":
                    body.addView(ui.text(b.optString("text"), 16, ui.fg), ui.full(14));
                    break;
                case "list":
                    body.addView(list(b.optJSONArray("items")), ui.full(14));
                    break;
                case "example": {
                    LinearLayout p = ui.panel();
                    p.addView(ui.bold(b.optString("title", "Worked example"), 14, ui.link));
                    p.addView(ui.text(b.optString("text"), 16, ui.fg), ui.full(6));
                    body.addView(p, ui.full(14));
                    break;
                }
                case "lab": {
                    final String lab = b.optString("lab");
                    body.addView(ui.button("🧪  " + b.optString("label", "Open the lab"), ui.chosen, ui.dark ? Ui.WHITE : Ui.BRAND,
                            v -> startActivity(LabActivity.intent(this, lab))), ui.full(16));
                    break;
                }
                case "check":
                    if (check == 0) body.addView(ui.heading("Quick check — test yourself"), ui.full(24));
                    body.addView(checkCard(b, check), ui.full(10));
                    check++;
                    break;
                default:
                    break;
            }
        }

        // Finish: save progress, then practise or move on.
        int right = 0, done = 0;
        for (int i = 0; i < answers.length; i++) {
            if (answers[i] == null) continue;
            done++;
            if (answers[i].equals(checkAnswer(i))) right++;
        }
        LinearLayout end = ui.panel();
        end.setGravity(Gravity.CENTER_HORIZONTAL);
        if (answers.length > 0) {
            String line = done < answers.length ? "Answer all " + answers.length + " quick checks, then finish the lesson."
                    : "You got " + right + " of " + answers.length + " quick checks right."
                    + (right == answers.length ? " Well done!" : " Read the explanations, then try again tomorrow.");
            TextView t = ui.text(line, 15, ui.fg);
            t.setGravity(Gravity.CENTER);
            end.addView(t);
        }
        final int score = right;
        final boolean ready = done == answers.length;
        TextView finish = ui.button(finished ? "Lesson saved ✓" : "Finish lesson", finished ? ui.goodSoft : Ui.BRAND,
                finished ? ui.good : Ui.WHITE, v -> {
                    if (!ready) {
                        Toast.makeText(this, "Answer the quick checks first.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!finished) {
                        store.saveLesson(lesson.optString("id"), score, answers.length);
                        finished = true;
                        Toast.makeText(this, score == answers.length ? "Saved. Review in a week." : "Saved. Review tomorrow.",
                                Toast.LENGTH_SHORT).show();
                        render(scroll == null ? 0 : scroll.getScrollY());
                    }
                });
        end.addView(finish, ui.full(10));
        final String[] topics = Lessons.practiceTopics(lesson);
        if (topics.length > 0) {
            end.addView(ui.outlineButton("Practise questions on this topic", v -> practise(topics)), ui.full(8));
        }
        if (index + 1 < all.size()) {
            final String next = all.get(index + 1).optString("id");
            end.addView(ui.outlineButton("Next lesson: " + all.get(index + 1).optString("title") + "  ›", v -> {
                startActivity(intent(this, subject.optString("id"), next));
                finish();
            }), ui.full(8));
        }
        body.addView(end, ui.full(24));

        page.addView(body);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        setContentView(scroll);
        final int y = scrollY;
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    /** Rough reading time: about 180 words a minute. */
    private int minutes() {
        int words = 0;
        JSONArray blocks = lesson.optJSONArray("blocks");
        for (int i = 0; blocks != null && i < blocks.length(); i++) {
            words += blocks.optJSONObject(i).toString().split("\\s+").length;
        }
        return Math.max(3, words / 180);
    }

    private LinearLayout list(JSONArray items) {
        LinearLayout p = ui.panel();
        for (int i = 0; items != null && i < items.length(); i++) {
            String item = items.optString(i);
            LinearLayout r = ui.row();
            r.setGravity(Gravity.TOP);
            r.addView(ui.bold("•", 16, ui.link), new LinearLayout.LayoutParams(ui.dp(18), LinearLayout.LayoutParams.WRAP_CONTENT));
            int colon = item.indexOf(':');
            CharSequence text = item;
            if (colon > 0 && colon < 40) {
                android.text.SpannableString sp = new android.text.SpannableString(item);
                sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, colon + 1, 0);
                text = sp;
            }
            r.addView(ui.text(text, 15, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            p.addView(r, ui.full(i == 0 ? 0 : 8));
        }
        return p;
    }

    private String checkAnswer(int n) {
        JSONArray blocks = lesson.optJSONArray("blocks");
        int k = 0;
        for (int i = 0; blocks != null && i < blocks.length(); i++) {
            JSONObject b = blocks.optJSONObject(i);
            if (b != null && "check".equals(b.optString("type"))) {
                if (k == n) return b.optString("answer");
                k++;
            }
        }
        return "";
    }

    private LinearLayout checkCard(JSONObject b, final int n) {
        LinearLayout p = ui.panel();
        p.addView(ui.bold((n + 1) + ". " + b.optString("q"), 16, ui.fg));
        String chosen = answers[n];
        String right = b.optString("answer");
        JSONObject opts = b.optJSONObject("options");
        for (final String k : new String[]{"A", "B", "C", "D"}) {
            if (opts == null || !opts.has(k)) continue;
            int bg = ui.card, fg = ui.fg, stroke = ui.line;
            if (chosen != null) {
                if (k.equals(right)) {
                    bg = ui.goodSoft;
                    fg = ui.good;
                    stroke = ui.good;
                } else if (k.equals(chosen)) {
                    bg = ui.badSoft;
                    fg = ui.bad;
                    stroke = ui.bad;
                }
            }
            TextView o = ui.text(k + ".  " + opts.optString(k), 15, fg);
            o.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            o.setMinHeight(ui.dp(44));
            o.setGravity(Gravity.CENTER_VERTICAL);
            o.setBackground(chosen == null ? ui.ripple(ui.outlined(bg, stroke, 10)) : ui.outlined(bg, stroke, 10));
            if (chosen == null) {
                o.setClickable(true);
                o.setOnClickListener(v -> {
                    answers[n] = k;
                    finished = false;
                    render(scroll == null ? 0 : scroll.getScrollY());
                });
            }
            p.addView(o, ui.full(8));
        }
        if (chosen != null) {
            boolean ok = chosen.equals(right);
            p.addView(ui.bold(ok ? "✓ Correct" : "✗ Not quite — the answer is " + right, 14, ok ? ui.good : ui.bad), ui.full(10));
            p.addView(ui.text(b.optString("explanation"), 14, ui.muted), ui.full(4));
        }
        return p;
    }

    private void practise(String[] topics) {
        String subjectId = subject.optString("id");
        try {
            JSONObject qs = Questions.findSubject(Questions.load(this), subjectId);
            int n = Questions.withTopics(Questions.forExam(qs, store.exam()), topics).size();
            if (n == 0) {
                Toast.makeText(this, "No " + store.exam() + " questions on this topic yet.", Toast.LENGTH_LONG).show();
                return;
            }
        } catch (Exception e) {
            Toast.makeText(this, "No practice questions for this subject yet.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent i = new Intent(this, QuizActivity.class);
        i.putExtra("subject", subjectId);
        i.putExtra("exam", store.exam());
        i.putExtra("level", Questions.MIXED);
        i.putExtra("mode", "study");
        i.putExtra("topics", topics);
        startActivity(i);
    }
}
