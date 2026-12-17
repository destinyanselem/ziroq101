package com.lexden.prep;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.List;

/** Practice (timed, scored at the end) and Study (untimed, explanation after each answer). */
public class QuizActivity extends Activity {
    private static final String[] LETTERS = {"A", "B", "C", "D"};

    private Store store;
    private Ui ui;
    private String mode;
    private String exam;
    private String level;
    private String subjectId;
    private String subjectName;
    private JSONObject subject;
    private boolean passageOpen = true;
    private List<JSONObject> questions;
    private String[] answers;
    private int index;
    private long startedAt;
    private long limitMs;
    private boolean finished;
    private boolean timeUp;
    private long usedMs;
    private boolean saved;
    private boolean wrongOnly;
    private CountDownTimer timer;
    private final Calculator calculator = new Calculator();

    private TextView timerView;
    private ScrollView bodyScroll;
    private HorizontalScrollView paletteScroll;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        mode = getIntent().getStringExtra("mode");
        exam = getIntent().getStringExtra("exam");
        level = getIntent().getStringExtra("level");
        if (level == null) level = Questions.MIXED;
        subjectId = getIntent().getStringExtra("subject");
        if (mode == null || exam == null || subjectId == null) {
            finish();
            return;
        }
        try {
            subject = Questions.findSubject(Questions.load(this), subjectId);
            subjectName = subject.getString("name");
            String[] ids = state == null ? null : state.getStringArray("ids");
            questions = ids != null
                    ? Questions.byIds(subject, ids)
                    : pickQuestions();
        } catch (Exception e) {
            Toast.makeText(this, "This subject could not be opened.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (questions.isEmpty()) {
            Toast.makeText(this, "No " + exam + " questions for this subject yet.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (state != null && state.getStringArray("answers") != null) {
            answers = state.getStringArray("answers");
            index = state.getInt("index");
            startedAt = state.getLong("startedAt");
            limitMs = state.getLong("limitMs");
            finished = state.getBoolean("finished");
            timeUp = state.getBoolean("timeUp");
            usedMs = state.getLong("usedMs");
            saved = state.getBoolean("saved");
            wrongOnly = state.getBoolean("wrongOnly");
            passageOpen = state.getBoolean("passageOpen", true);
        } else {
            answers = new String[questions.size()];
            limitMs = store.timerMinutes() * 60000L;
            startedAt = SystemClock.elapsedRealtime();
        }

        if (finished) {
            showResult();
            return;
        }
        buildQuiz();
        if (practice()) startTimer();
    }

    /** Questions for a new session; "topics" (from a lesson) narrows them to those topics. */
    private List<JSONObject> pickQuestions() throws org.json.JSONException {
        String[] topics = getIntent().getStringArrayExtra("topics");
        if (topics == null || topics.length == 0) {
            return Questions.pick(subject, exam, store.questionCount(), store.shuffle(), level);
        }
        List<JSONObject> pool = Questions.withTopics(Questions.forExam(subject, exam), topics);
        java.util.Collections.shuffle(pool);
        return new java.util.ArrayList<>(pool.subList(0, Math.min(store.questionCount(), pool.size())));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (questions == null) return;
        String[] ids = new String[questions.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = questions.get(i).optString("id");
        out.putStringArray("ids", ids);
        out.putStringArray("answers", answers);
        out.putInt("index", index);
        out.putLong("startedAt", startedAt);
        out.putLong("limitMs", limitMs);
        out.putBoolean("finished", finished);
        out.putBoolean("timeUp", timeUp);
        out.putLong("usedMs", usedMs);
        out.putBoolean("saved", saved);
        out.putBoolean("wrongOnly", wrongOnly);
        out.putBoolean("passageOpen", passageOpen);
    }

    @Override
    protected void onDestroy() {
        if (timer != null) timer.cancel();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (questions == null) return;
        if (finished) showResult();
        else buildQuiz();
    }

    @Override
    public void onBackPressed() {
        if (finished || questions == null) {
            super.onBackPressed();
            return;
        }
        ui.dialog()
                .setTitle(practice() ? "Leave this test?" : "Leave this session?")
                .setMessage("Your answers so far will not be saved.")
                .setPositiveButton("Leave", (d, w) -> finish())
                .setNegativeButton("Stay", null)
                .show();
    }

    private boolean practice() {
        return "practice".equals(mode);
    }

    private int answeredCount() {
        int n = 0;
        for (String a : answers) if (a != null) n++;
        return n;
    }

    // ---------- Quiz screen ----------

    private void buildQuiz() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.bg);

        LinearLayout bar = ui.row();
        bar.setBackgroundColor(Ui.BRAND);
        bar.setPadding(ui.dp(4), ui.dp(6), ui.dp(12), ui.dp(6));
        TextView close = ui.bold("✕", 20, Ui.WHITE);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Leave");
        close.setBackground(ui.ripple(ui.round(Ui.BRAND, 24)));
        close.setClickable(true);
        close.setOnClickListener(v -> onBackPressed());
        bar.addView(close, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        LinearLayout titles = ui.column();
        titles.addView(ui.bold(subjectName, 17, Ui.WHITE));
        String sub = exam + " · " + (practice() ? "Practice" : "Study");
        if (!Questions.MIXED.equals(level)) sub += " · " + Questions.levelName(level);
        titles.addView(ui.text(sub, 12, 0xFFC9D6F2));
        bar.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView calc = ui.bold("Calc", 13, Ui.WHITE);
        calc.setGravity(Gravity.CENTER);
        calc.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        calc.setBackground(ui.ripple(ui.outlined(Ui.BRAND, 0x88FFFFFF, 16)));
        calc.setClickable(true);
        calc.setContentDescription("Open the calculator");
        calc.setOnClickListener(v -> calculator.show(ui));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = ui.dp(8);
        bar.addView(calc, clp);
        timerView = ui.bold(practice() ? "--:--" : "Study", 16, Ui.BRAND);
        timerView.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        timerView.setBackground(ui.round(Ui.WHITE, 16));
        bar.addView(timerView);
        root.addView(bar);

        bodyScroll = new ScrollView(this);
        bodyScroll.setFillViewport(true);
        root.addView(bodyScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = ui.column();
        bottom.setBackgroundColor(ui.card);
        bottom.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8));
        paletteScroll = new HorizontalScrollView(this);
        paletteScroll.setHorizontalScrollBarEnabled(false);
        bottom.addView(paletteScroll);
        LinearLayout nav = ui.row();
        nav.setTag("nav");
        bottom.addView(nav, ui.full(6));
        root.addView(bottom);

        setContentView(root);
        if (practice()) updateTimer(limitMs - (SystemClock.elapsedRealtime() - startedAt));
        refresh();
    }

    private void refresh() {
        renderQuestion();
        renderPalette();
        renderNav();
    }

    private void renderQuestion() {
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
        JSONObject q = questions.get(index);

        LinearLayout info = ui.row();
        info.addView(ui.bold("Question " + (index + 1) + " of " + questions.size(), 14, ui.fg),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView all = ui.text("Answered " + answeredCount() + "/" + questions.size() + "  ▦", 13,
                ui.link);
        all.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        all.setBackground(ui.ripple(ui.round(ui.bg, 8)));
        all.setClickable(true);
        all.setContentDescription("Show all questions");
        all.setOnClickListener(v -> showGrid());
        info.addView(all);
        body.addView(info);
        String topic = q.optString("topic");
        String source = Questions.sourceLabel(q);
        if (source.length() > 0) topic = topic.length() > 0 ? topic + " · " + source : source;
        LinearLayout meta = ui.row();
        meta.addView(ui.text(topic, 12, ui.muted), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        meta.addView(ui.levelTag(Questions.level(q)));
        body.addView(meta, ui.full(2));

        JSONObject passage = Questions.passage(subject, q.optString("passage"));
        if (passage != null) {
            body.addView(ui.passagePanel(passage.optString("title", "Passage"), passage.optString("text"), passageOpen, v -> {
                passageOpen = !passageOpen;
                renderQuestion();
            }), ui.full(10));
        }

        LinearLayout qPanel = ui.panel();
        qPanel.addView(ui.text(q.optString("q"), 18, ui.fg));
        body.addView(qPanel, ui.full(10));

        JSONObject opts = q.optJSONObject("options");
        String correct = q.optString("answer");
        String chosen = answers[index];
        boolean reveal = !practice() && chosen != null;

        for (final String key : LETTERS) {
            int fill = ui.card;
            int stroke = ui.line;
            int circle = ui.dark ? 0xFF24324D : 0xFFE6EDFA;
            int circleText = ui.dark ? 0xFFE8ECF4 : Ui.BRAND;
            String mark = "";
            if (reveal && key.equals(correct)) {
                fill = ui.goodSoft;
                stroke = Ui.GOOD;
                circle = Ui.GOOD;
                circleText = Ui.WHITE;
                mark = "  ✓";
            } else if (reveal && key.equals(chosen)) {
                fill = ui.badSoft;
                stroke = Ui.BAD;
                circle = Ui.BAD;
                circleText = Ui.WHITE;
                mark = "  ✗";
            } else if (!reveal && key.equals(chosen)) {
                fill = ui.chosen;
                stroke = Ui.BRAND;
                circle = Ui.BRAND;
                circleText = Ui.WHITE;
            }
            LinearLayout opt = ui.row();
            opt.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            opt.setMinimumHeight(ui.dp(52));
            opt.setBackground(ui.ripple(ui.outlined(fill, stroke, 14)));
            opt.setClickable(true);
            opt.setOnClickListener(v -> pick(key));
            TextView letter = ui.bold(key, 15, circleText);
            letter.setGravity(Gravity.CENTER);
            letter.setBackground(ui.round(circle, 16));
            opt.addView(letter, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
            String label = opts == null ? "" : opts.optString(key);
            TextView t = ui.text(label + mark, 16, ui.fg);
            t.setPadding(ui.dp(12), 0, 0, 0);
            opt.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            opt.setContentDescription("Option " + key + ": " + label
                    + (key.equals(chosen) ? ", selected" : "")
                    + (reveal && key.equals(correct) ? ", correct answer" : ""));
            body.addView(opt, ui.full(8));
        }

        if (reveal) {
            boolean right = correct.equals(chosen);
            LinearLayout exp = ui.panel();
            exp.setBackground(ui.outlined(right ? ui.goodSoft : ui.badSoft, right ? Ui.GOOD : Ui.BAD, 16));
            exp.addView(ui.bold(right ? "Correct!" : "Not quite. The answer is " + correct + ".", 16, right ? ui.good : ui.bad));
            exp.addView(ui.text(explanation(q), 15, ui.fg), ui.full(4));
            body.addView(exp, ui.full(12));
        } else if (!practice()) {
            body.addView(ui.text("Tap an option to see the answer and explanation.", 13, ui.muted), ui.full(12));
        }

        bodyScroll.removeAllViews();
        bodyScroll.addView(body);
        bodyScroll.scrollTo(0, 0);
    }

    private void pick(String key) {
        if (finished) return;
        if (!practice() && answers[index] != null) return; // study mode locks after one answer
        answers[index] = key;
        refresh();
        if (!practice()) bodyScroll.post(() -> bodyScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void move(int delta) {
        index = Math.max(0, Math.min(questions.size() - 1, index + delta));
        refresh();
    }

    private void jump(int target) {
        index = target;
        refresh();
    }

    private int[] cellColors(int i) {
        if (i == index) return new int[]{Ui.BRAND, Ui.WHITE, Ui.BRAND};
        String a = answers[i];
        if (a == null) return new int[]{ui.card, ui.fg, ui.line};
        if (!practice()) {
            boolean right = a.equals(questions.get(i).optString("answer"));
            return right ? new int[]{ui.goodSoft, ui.good, Ui.GOOD} : new int[]{ui.badSoft, ui.bad, Ui.BAD};
        }
        return new int[]{Ui.ACCENT, 0xFF14213D, Ui.ACCENT};
    }

    private TextView cell(int i, Runnable after) {
        int[] c = cellColors(i);
        TextView b = ui.bold(String.valueOf(i + 1), 14, c[1]);
        b.setGravity(Gravity.CENTER);
        b.setBackground(ui.ripple(ui.outlined(c[0], c[2], 10)));
        b.setClickable(true);
        final int target = i;
        b.setContentDescription("Question " + (i + 1) + (answers[i] == null ? ", not answered" : ", answered"));
        b.setOnClickListener(v -> {
            jump(target);
            if (after != null) after.run();
        });
        return b;
    }

    private void renderPalette() {
        LinearLayout strip = ui.row();
        for (int i = 0; i < questions.size(); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
            lp.rightMargin = ui.dp(6);
            strip.addView(cell(i, null), lp);
        }
        paletteScroll.removeAllViews();
        paletteScroll.addView(strip);
        paletteScroll.post(() -> paletteScroll.smoothScrollTo(Math.max(0, ui.dp(46) * index - ui.dp(120)), 0));
    }

    private void showGrid() {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        int pad = ui.dp(16);
        grid.setPadding(pad, pad, pad, pad);
        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < questions.size(); i++) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = ui.dp(48);
            lp.height = ui.dp(48);
            lp.setMargins(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
            grid.addView(cell(i, () -> {
                if (holder[0] != null) holder[0].dismiss();
            }), lp);
        }
        LinearLayout wrap = ui.column();
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        String legend = practice()
                ? "Yellow = answered, white = not answered, blue = current"
                : "Green = correct, red = wrong, white = not answered";
        TextView l = ui.text(legend, 13, ui.muted);
        l.setPadding(pad, pad, pad, 0);
        wrap.addView(l);
        wrap.addView(grid);
        ScrollView sv = new ScrollView(this);
        sv.addView(wrap);
        holder[0] = ui.dialog()
                .setTitle("Answered " + answeredCount() + " of " + questions.size())
                .setView(sv)
                .setPositiveButton("Close", null)
                .show();
    }

    private void renderNav() {
        View bottom = (View) paletteScroll.getParent();
        LinearLayout nav = bottom.findViewWithTag("nav");
        nav.removeAllViews();
        boolean last = index == questions.size() - 1;
        TextView prev = ui.outlineButton("‹ Previous", v -> move(-1));
        prev.setEnabled(index > 0);
        prev.setAlpha(index > 0 ? 1f : 0.4f);
        nav.addView(prev, ui.weight(3));
        if (last) {
            nav.addView(ui.button(practice() ? "Submit" : "Finish", Ui.BRAND, Ui.WHITE, v -> confirmSubmit()), ui.weight(3));
        } else {
            nav.addView(ui.button("Next ›", Ui.BRAND, Ui.WHITE, v -> move(1)), ui.weight(3));
            nav.addView(ui.outlineButton(practice() ? "Submit" : "Finish", v -> confirmSubmit()), ui.weight(3));
        }
    }

    private void confirmSubmit() {
        int unanswered = questions.size() - answeredCount();
        String msg = unanswered > 0
                ? unanswered + (unanswered == 1 ? " question is" : " questions are") + " not answered yet. Submit anyway?"
                : "You have answered every question. Submit now?";
        ui.dialog()
                .setTitle(practice() ? "Submit test" : "Finish session")
                .setMessage(msg)
                .setPositiveButton(practice() ? "Submit" : "Finish", (d, w) -> finishQuiz(false))
                .setNegativeButton("Keep going", null)
                .show();
    }

    // ---------- Timer ----------

    private void startTimer() {
        long remaining = limitMs - (SystemClock.elapsedRealtime() - startedAt);
        if (remaining <= 0) {
            finishQuiz(true);
            return;
        }
        timer = new CountDownTimer(remaining, 500) {
            @Override
            public void onTick(long millisLeft) {
                updateTimer(millisLeft);
            }

            @Override
            public void onFinish() {
                updateTimer(0);
                finishQuiz(true);
                Toast.makeText(QuizActivity.this, "Time is up. Your test has been submitted.", Toast.LENGTH_LONG).show();
            }
        };
        timer.start();
    }

    private void updateTimer(long millisLeft) {
        if (timerView == null || finished) return;
        timerView.setText(clock(millisLeft + 999)); // round up so 00:00 shows only at the end
        boolean low = millisLeft < 60000;
        timerView.setTextColor(low ? Ui.WHITE : Ui.BRAND);
        timerView.setBackground(ui.round(low ? Ui.BAD : Ui.WHITE, 16));
        timerView.setContentDescription("Time left " + clock(millisLeft + 999));
    }

    // ---------- Result ----------

    private void finishQuiz(boolean expired) {
        if (finished) return;
        finished = true;
        timeUp = expired;
        if (timer != null) timer.cancel();
        usedMs = expired ? limitMs : Math.min(SystemClock.elapsedRealtime() - startedAt,
                practice() ? limitMs : Long.MAX_VALUE);
        if (!saved) {
            int[] s = tally();
            try {
                JSONObject a = new JSONObject();
                a.put("subject", subjectName);
                a.put("subjectId", subjectId);
                a.put("exam", exam);
                a.put("level", level);
                a.put("mode", mode);
                a.put("score", s[0]);
                a.put("total", questions.size());
                a.put("percent", Math.round(s[0] * 100f / questions.size()));
                a.put("timeSec", (int) (usedMs / 1000));
                a.put("at", System.currentTimeMillis());
                store.addAttempt(a);
                saved = true;
            } catch (JSONException e) {
                Toast.makeText(this, "This attempt could not be saved.", Toast.LENGTH_SHORT).show();
            }
        }
        showResult();
    }

    /** {correct, wrong, skipped} */
    private int[] tally() {
        int right = 0, wrong = 0, skipped = 0;
        for (int i = 0; i < questions.size(); i++) {
            String a = answers[i];
            if (a == null) skipped++;
            else if (a.equals(questions.get(i).optString("answer"))) right++;
            else wrong++;
        }
        return new int[]{right, wrong, skipped};
    }

    private void showResult() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        int[] s = tally();
        int total = questions.size();
        int percent = Math.round(s[0] * 100f / total);

        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);

        LinearLayout head = ui.column();
        head.setBackgroundColor(Ui.BRAND);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(22));
        TextView title = ui.bold(practice() ? "Test result" : "Study session complete", 16, 0xFFC9D6F2);
        head.addView(title);
        TextView pct = ui.bold(percent + "%", 48, Ui.WHITE);
        head.addView(pct, ui.wrapCenter(4));
        TextView score = ui.bold("Score: " + s[0] + " / " + total, 18, Ui.WHITE);
        head.addView(score, ui.wrapCenter(0));
        TextView remark = ui.text(remark(percent), 14, Ui.ACCENT);
        remark.setGravity(Gravity.CENTER);
        head.addView(remark, ui.wrapCenter(6));
        TextView sub = ui.text(subjectName + " · " + exam, 13, 0xFFC9D6F2);
        head.addView(sub, ui.wrapCenter(6));
        page.addView(head);

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(24));

        LinearLayout stats = ui.row();
        stats.addView(tile(String.valueOf(s[0]), "correct", ui.good), ui.weight(3));
        stats.addView(tile(String.valueOf(s[1]), "wrong", ui.bad), ui.weight(3));
        stats.addView(tile(String.valueOf(s[2]), "skipped", ui.muted), ui.weight(3));
        body.addView(stats);

        LinearLayout timePanel = ui.panel();
        String used = clock(usedMs);
        String timeText = practice()
                ? "Time used: " + used + " of " + clock(limitMs) + (timeUp ? "  (time ran out)" : "")
                : "Time spent: " + used;
        timePanel.addView(ui.text(timeText, 15, ui.fg));
        body.addView(timePanel, ui.full(10));

        LinearLayout actions = ui.row();
        actions.addView(ui.outlineButton("Try again", v -> retry()), ui.weight(3));
        actions.addView(ui.button("Back to home", Ui.BRAND, Ui.WHITE, v -> finish()), ui.weight(3));
        body.addView(actions, ui.full(12));

        LinearLayout reviewHead = ui.row();
        reviewHead.addView(ui.heading("Review"), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView filter = ui.text(wrongOnly ? "Show all" : "Show mistakes only", 13, ui.link);
        filter.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        filter.setBackground(ui.ripple(ui.round(ui.bg, 8)));
        filter.setClickable(true);
        filter.setOnClickListener(v -> {
            wrongOnly = !wrongOnly;
            showResult();
        });
        reviewHead.addView(filter);
        body.addView(reviewHead, ui.full(20));

        int shown = 0;
        for (int i = 0; i < total; i++) {
            JSONObject q = questions.get(i);
            String correct = q.optString("answer");
            String yours = answers[i];
            boolean right = correct.equals(yours);
            if (wrongOnly && right) continue;
            shown++;
            JSONObject opts = q.optJSONObject("options");

            LinearLayout card = ui.panel();
            LinearLayout top = ui.row();
            top.addView(ui.bold("Question " + (i + 1), 13, ui.muted),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            String status = yours == null ? "Skipped" : (right ? "Correct" : "Wrong");
            int statusColor = yours == null ? ui.muted : (right ? ui.good : ui.bad);
            top.addView(ui.bold(status, 13, statusColor));
            card.addView(top);
            JSONObject passage = Questions.passage(subject, q.optString("passage"));
            if (passage != null) card.addView(ui.text("Based on: " + passage.optString("title", "the passage"), 12, ui.muted), ui.full(4));
            card.addView(ui.text(q.optString("q"), 16, ui.fg), ui.full(6));
            for (String key : LETTERS) {
                boolean isCorrect = key.equals(correct);
                boolean isYours = key.equals(yours);
                if (!isCorrect && !isYours) continue;
                String label = key + ". " + (opts == null ? "" : opts.optString(key));
                String tag = isCorrect ? (isYours ? "  ✓ your answer" : "  ✓ correct answer") : "  ✗ your answer";
                TextView line = ui.text(label + tag, 14, isCorrect ? ui.good : ui.bad);
                line.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
                line.setBackground(ui.round(isCorrect ? ui.goodSoft : ui.badSoft, 8));
                card.addView(line, ui.full(6));
            }
            if (yours == null) card.addView(ui.text("You did not answer this question.", 13, ui.muted), ui.full(4));
            card.addView(ui.text(explanation(q), 14, ui.muted), ui.full(8));
            body.addView(card, ui.full(10));
        }
        if (shown == 0) {
            LinearLayout p = ui.panel();
            p.addView(ui.text("No mistakes to review. Well done!", 15, ui.good));
            body.addView(p, ui.full(10));
        }

        page.addView(body);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        setContentView(scroll);
    }

    private View tile(String value, String label, int color) {
        LinearLayout t = ui.panel();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        TextView v = ui.bold(value, 22, color);
        v.setGravity(Gravity.CENTER);
        t.addView(v);
        TextView l = ui.text(label, 12, ui.muted);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        return t;
    }

    private static String remark(int percent) {
        if (percent >= 80) return "Excellent work!";
        if (percent >= 70) return "Very good. Keep it up.";
        if (percent >= 50) return "Good effort. Review your mistakes below.";
        return "Keep practising. Study mode can help with the explanations.";
    }

    private void retry() {
        Intent i = new Intent(this, QuizActivity.class);
        i.putExtra("subject", subjectId);
        i.putExtra("exam", exam);
        i.putExtra("level", level);
        i.putExtra("mode", mode);
        i.putExtra("topics", getIntent().getStringArrayExtra("topics"));
        startActivity(i);
        finish();
    }

    static String explanation(JSONObject q) {
        String e = q.optString("explanation").trim();
        return e.isEmpty() ? "No explanation was given for this question." : e;
    }

    private static String clock(long ms) {
        return Ui.clock(ms);
    }
}
