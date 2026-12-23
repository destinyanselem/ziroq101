package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Computer-based test. Either a full UTME mock (Use of English plus three subjects, one timer for
 * all) or a single subject in JAMB, WAEC or NECO style, at a chosen difficulty. Subject tabs, a
 * numbered question grid, a calculator and keyboard shortcuts (A-D, N, P, S) work like the exam software.
 */
public class CbtActivity extends Activity {
    static final String KIND_UTME = "utme";
    static final String KIND_CBT = "cbt";
    /** An objective paper inside a full WAEC/NECO exam: the script goes back to ExamActivity. */
    static final String KIND_PAPER = "paper";
    /** The UTME mock is always a JAMB paper. */
    static final String JAMB = "JAMB";
    private static final String[] LETTERS = {"A", "B", "C", "D"};

    private static final class Section {
        String id;
        String name;
        JSONObject subject;
        List<JSONObject> qs;
        String[] ans;
    }

    private Store store;
    private Ui ui;
    private String kind;
    private String exam;
    private String level;
    private final List<Section> sections = new ArrayList<>();
    private int sec;
    private int idx;
    private long startedAt;
    private long limitMs;
    private long usedMs;
    private boolean finished;
    private boolean timeUp;
    private boolean saved;
    private boolean wrongOnly;
    private boolean passageOpen = true;
    private int reviewSec;
    private CountDownTimer timer;
    private final Calculator calculator = new Calculator();

    private TextView timerView;
    private ScrollView bodyScroll;
    private LinearLayout tabs;
    private LinearLayout nav;

    /** Starts a test. counts[i] questions are drawn from subjects[i]. */
    static Intent intent(Activity from, String kind, String exam, String level, String[] subjects, int[] counts,
                         int minutes) {
        Intent i = new Intent(from, CbtActivity.class);
        i.putExtra("kind", kind);
        i.putExtra("exam", exam);
        i.putExtra("level", level);
        i.putExtra("subjects", subjects);
        i.putExtra("counts", counts);
        i.putExtra("minutes", minutes);
        return i;
    }

    /** An objective paper with chosen questions. With answers given, opens the marked paper for review. */
    static Intent paper(Activity from, String exam, String title, String subject, String[] ids, int minutes, String[] answers) {
        Intent i = intent(from, KIND_PAPER, exam, Questions.MIXED, new String[]{subject}, new int[]{ids.length}, minutes);
        i.putExtra("title", title);
        i.putExtra("ids", ids);
        i.putExtra("answers", answers);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        Intent in = getIntent();
        kind = in.getStringExtra("kind");
        String[] ids = in.getStringArrayExtra("subjects");
        int[] counts = in.getIntArrayExtra("counts");
        int minutes = in.getIntExtra("minutes", 0);
        exam = in.getStringExtra("exam");
        if (exam == null) exam = JAMB;
        level = in.getStringExtra("level");
        if (level == null) level = Questions.MIXED;
        if (kind == null || ids == null || counts == null || ids.length != counts.length || minutes <= 0) {
            finish();
            return;
        }
        try {
            JSONObject bank = Questions.load(this);
            for (int i = 0; i < ids.length; i++) {
                Section s = new Section();
                s.subject = Questions.findSubject(bank, ids[i]);
                s.id = ids[i];
                s.name = s.subject.getString("name");
                String[] savedIds = state == null ? in.getStringArrayExtra("ids") : state.getStringArray("ids" + i);
                s.qs = savedIds != null ? Questions.byIds(s.subject, savedIds)
                        : Questions.pickGrouped(s.subject, exam, counts[i], level);
                if (s.qs.isEmpty()) {
                    Toast.makeText(this, "No " + exam + " questions for " + s.name + " yet.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                String[] ans = state == null ? in.getStringArrayExtra("answers") : state.getStringArray("ans" + i);
                s.ans = ans != null && ans.length == s.qs.size() ? ans : new String[s.qs.size()];
                sections.add(s);
            }
        } catch (Exception e) {
            Toast.makeText(this, "This test could not be opened.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (state != null && state.containsKey("startedAt")) {
            sec = state.getInt("sec");
            idx = state.getInt("idx");
            startedAt = state.getLong("startedAt");
            limitMs = state.getLong("limitMs");
            usedMs = state.getLong("usedMs");
            finished = state.getBoolean("finished");
            timeUp = state.getBoolean("timeUp");
            saved = state.getBoolean("saved");
            wrongOnly = state.getBoolean("wrongOnly");
            passageOpen = state.getBoolean("passageOpen", true);
            reviewSec = state.getInt("reviewSec");
        } else {
            limitMs = minutes * 60000L;
            startedAt = SystemClock.elapsedRealtime();
        }

        if (in.getStringArrayExtra("answers") != null) finished = saved = true;
        if (finished) {
            showResult();
            return;
        }
        buildTest();
        startTimer();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (sections.isEmpty()) return;
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            String[] ids = new String[s.qs.size()];
            for (int j = 0; j < ids.length; j++) ids[j] = s.qs.get(j).optString("id");
            out.putStringArray("ids" + i, ids);
            out.putStringArray("ans" + i, s.ans);
        }
        out.putInt("sec", sec);
        out.putInt("idx", idx);
        out.putLong("startedAt", startedAt);
        out.putLong("limitMs", limitMs);
        out.putLong("usedMs", usedMs);
        out.putBoolean("finished", finished);
        out.putBoolean("timeUp", timeUp);
        out.putBoolean("saved", saved);
        out.putBoolean("wrongOnly", wrongOnly);
        out.putBoolean("passageOpen", passageOpen);
        out.putInt("reviewSec", reviewSec);
    }

    @Override
    protected void onDestroy() {
        if (timer != null) timer.cancel();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (sections.isEmpty()) return;
        if (finished) showResult();
        else buildTest();
    }

    @Override
    public void onBackPressed() {
        if (finished || sections.isEmpty()) {
            super.onBackPressed();
            return;
        }
        ui.dialog()
                .setTitle("Leave this test?")
                .setMessage(paper() ? "Your answers in this paper will not be saved. You can start it again from the exam page."
                        : "Your answers will not be saved and the test will end.")
                .setPositiveButton("Leave", (d, w) -> finish())
                .setNegativeButton("Stay", null)
                .show();
    }

    /** Keyboard shortcuts, as in the exam software: A-D choose, N next, P previous, S submit. */
    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (finished || sections.isEmpty()) return super.onKeyUp(keyCode, event);
        switch (keyCode) {
            case KeyEvent.KEYCODE_A: pick("A"); return true;
            case KeyEvent.KEYCODE_B: pick("B"); return true;
            case KeyEvent.KEYCODE_C: pick("C"); return true;
            case KeyEvent.KEYCODE_D: pick("D"); return true;
            case KeyEvent.KEYCODE_N: move(1); return true;
            case KeyEvent.KEYCODE_P: move(-1); return true;
            case KeyEvent.KEYCODE_S: confirmSubmit(); return true;
            default: return super.onKeyUp(keyCode, event);
        }
    }

    /** "UTME mock", "JAMB CBT", "WAEC objective" or "NECO objective". */
    private String title() {
        if (utme()) return "UTME mock";
        if (paper()) return getIntent().getStringExtra("title");
        return JAMB.equals(exam) ? "JAMB CBT" : exam + " objective";
    }

    private boolean paper() {
        return KIND_PAPER.equals(kind);
    }

    private boolean utme() {
        return KIND_UTME.equals(kind);
    }

    private Section cur() {
        return sections.get(sec);
    }

    private static int answered(Section s) {
        int n = 0;
        for (String a : s.ans) if (a != null) n++;
        return n;
    }

    private int totalQuestions() {
        int n = 0;
        for (Section s : sections) n += s.qs.size();
        return n;
    }

    private int totalAnswered() {
        int n = 0;
        for (Section s : sections) n += answered(s);
        return n;
    }

    // ---------- Test screen ----------

    private void buildTest() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        LinearLayout root = ui.column();
        root.setBackgroundColor(ui.bg);

        LinearLayout bar = ui.row();
        bar.setBackgroundColor(Ui.BRAND);
        bar.setPadding(ui.dp(4), ui.dp(6), ui.dp(10), ui.dp(6));
        TextView close = ui.bold("✕", 20, Ui.WHITE);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Leave the test");
        close.setBackground(ui.ripple(ui.round(Ui.BRAND, 24)));
        close.setClickable(true);
        close.setOnClickListener(v -> onBackPressed());
        bar.addView(close, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(48)));
        LinearLayout titles = ui.column();
        titles.addView(ui.bold(title(), 17, Ui.WHITE));
        String sub = totalQuestions() + " questions · " + (limitMs / 60000) + " min";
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
        bar.addView(calc);
        timerView = ui.bold("--:--", 16, Ui.BRAND);
        timerView.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        timerView.setBackground(ui.round(Ui.WHITE, 16));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = ui.dp(8);
        bar.addView(timerView, tlp);
        root.addView(bar);

        if (sections.size() > 1) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setBackgroundColor(Ui.BRAND_DARK);
            tabs = ui.row();
            tabs.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8));
            hs.addView(tabs);
            root.addView(hs);
        } else {
            tabs = null;
        }

        bodyScroll = new ScrollView(this);
        bodyScroll.setFillViewport(true);
        root.addView(bodyScroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        nav = ui.row();
        nav.setBackgroundColor(ui.card);
        nav.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        root.addView(nav);

        setContentView(root);
        updateTimer(limitMs - (SystemClock.elapsedRealtime() - startedAt));
        refresh(true);
    }

    private void refresh(boolean toTop) {
        renderTabs();
        renderBody(toTop);
        renderNav();
    }

    private void renderTabs() {
        if (tabs == null) return;
        tabs.removeAllViews();
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            boolean on = i == sec;
            String label = shortName(s.name) + "  " + answered(s) + "/" + s.qs.size();
            TextView t = ui.bold(label, 13, on ? Ui.BRAND : Ui.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            t.setBackground(ui.ripple(on ? ui.round(Ui.WHITE, 18) : ui.outlined(Ui.BRAND_DARK, 0x66FFFFFF, 18)));
            t.setClickable(true);
            t.setContentDescription(s.name + ", " + answered(s) + " of " + s.qs.size() + " answered" + (on ? ", open" : ""));
            final int target = i;
            t.setOnClickListener(v -> {
                sec = target;
                idx = 0;
                refresh(true);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, ui.dp(38));
            lp.rightMargin = ui.dp(6);
            tabs.addView(t, lp);
        }
    }

    private static String shortName(String name) {
        if (name.equals("English Language")) return "English";
        return name;
    }

    private void renderBody(boolean toTop) {
        Section s = cur();
        JSONObject q = s.qs.get(idx);
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(16));

        LinearLayout info = ui.row();
        info.addView(ui.bold(shortName(s.name) + " · Question " + (idx + 1) + " of " + s.qs.size(), 14, ui.fg),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (!paper()) info.addView(ui.levelTag(Questions.level(q)));
        body.addView(info);
        String label = Questions.sourceLabel(q);
        if (label.length() > 0) body.addView(ui.text(label, 12, ui.muted), ui.full(0));

        JSONObject passage = Questions.passage(s.subject, q.optString("passage"));
        if (passage != null) {
            body.addView(ui.passagePanel(passage.optString("title", "Passage"), passage.optString("text"), passageOpen, v -> {
                passageOpen = !passageOpen;
                renderBody(false);
            }), ui.full(10));
        }

        LinearLayout qPanel = ui.panel();
        qPanel.addView(ui.text(q.optString("q"), 18, ui.fg));
        body.addView(qPanel, ui.full(10));

        JSONObject opts = q.optJSONObject("options");
        String chosen = s.ans[idx];
        for (final String key : LETTERS) {
            boolean on = key.equals(chosen);
            LinearLayout opt = ui.row();
            opt.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            opt.setMinimumHeight(ui.dp(52));
            opt.setBackground(ui.ripple(ui.outlined(on ? ui.chosen : ui.card, on ? Ui.BRAND : ui.line, 14)));
            opt.setClickable(true);
            opt.setOnClickListener(v -> pick(key));
            // Radio-style marker with the letter beside it, as in the exam software.
            TextView radio = ui.bold(on ? "●" : "", 12, Ui.WHITE);
            radio.setGravity(Gravity.CENTER);
            radio.setBackground(on ? ui.round(Ui.BRAND, 11) : ui.outlined(ui.card, ui.muted, 11));
            opt.addView(radio, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
            TextView letter = ui.bold(key + ".", 16, on && !ui.dark ? Ui.BRAND : ui.fg);
            letter.setPadding(ui.dp(10), 0, ui.dp(6), 0);
            opt.addView(letter);
            String text = opts == null ? "" : opts.optString(key);
            opt.addView(ui.text(text, 16, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            opt.setContentDescription("Option " + key + ": " + text + (on ? ", selected" : ""));
            body.addView(opt, ui.full(8));
        }

        LinearLayout gridHead = ui.row();
        gridHead.addView(ui.heading(shortName(s.name) + " questions"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        gridHead.addView(ui.text(answered(s) + " of " + s.qs.size() + " answered", 12, ui.muted));
        body.addView(gridHead, ui.full(20));
        body.addView(numberGrid(), ui.full(6));
        body.addView(ui.text("Blue = current · Green = answered · White = not answered", 12, ui.muted), ui.full(6));
        body.addView(ui.text("Keyboard: A–D choose · N next · P previous · S submit", 12, ui.muted), ui.full(2));

        bodyScroll.removeAllViews();
        bodyScroll.addView(body);
        if (toTop) bodyScroll.scrollTo(0, 0);
    }

    private View numberGrid() {
        Section s = cur();
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        int cols = Math.max(5, Math.min(10, (widthDp - 32) / 42));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(cols);
        int answeredFill = ui.dark ? 0xFF1E5631 : 0xFF2E7D32;
        for (int i = 0; i < s.qs.size(); i++) {
            boolean current = i == idx;
            boolean done = s.ans[i] != null;
            int fill = current ? Ui.BRAND : (done ? answeredFill : ui.card);
            int fg = current || done ? Ui.WHITE : ui.fg;
            TextView b = ui.bold(String.valueOf(i + 1), 13, fg);
            b.setGravity(Gravity.CENTER);
            b.setBackground(ui.ripple(ui.outlined(fill, current ? Ui.ACCENT : (done ? answeredFill : ui.line), 8)));
            b.setClickable(true);
            b.setContentDescription("Question " + (i + 1) + (done ? ", answered" : ", not answered"));
            final int target = i;
            b.setOnClickListener(v -> {
                idx = target;
                refresh(true);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = ui.dp(36);
            lp.setMargins(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
            grid.addView(b, lp);
        }
        return grid;
    }

    private void renderNav() {
        nav.removeAllViews();
        boolean first = sec == 0 && idx == 0;
        boolean last = sec == sections.size() - 1 && idx == cur().qs.size() - 1;
        TextView prev = ui.outlineButton("‹ Previous", v -> move(-1));
        prev.setEnabled(!first);
        prev.setAlpha(first ? 0.4f : 1f);
        nav.addView(prev, ui.weight(3));
        TextView next = ui.button("Next ›", Ui.BRAND, Ui.WHITE, v -> move(1));
        next.setEnabled(!last);
        next.setAlpha(last ? 0.4f : 1f);
        nav.addView(next, ui.weight(3));
        nav.addView(ui.button("Submit", ui.badSoft, ui.bad, v -> confirmSubmit()), ui.weight(3));
    }

    private void pick(String key) {
        if (finished) return;
        cur().ans[idx] = key;
        refresh(false);
    }

    /** Next/previous run on into the next or previous subject. */
    private void move(int delta) {
        int i = idx + delta;
        if (i >= cur().qs.size()) {
            if (sec == sections.size() - 1) return;
            sec++;
            i = 0;
        } else if (i < 0) {
            if (sec == 0) return;
            sec--;
            i = cur().qs.size() - 1;
        }
        idx = i;
        refresh(true);
    }

    private void confirmSubmit() {
        if (finished) return;
        int left = totalQuestions() - totalAnswered();
        StringBuilder msg = new StringBuilder();
        if (left > 0) {
            msg.append(left).append(left == 1 ? " question is" : " questions are").append(" not answered");
            if (sections.size() > 1) {
                msg.append(":\n");
                for (Section s : sections) {
                    int n = s.qs.size() - answered(s);
                    if (n > 0) msg.append("\n• ").append(s.name).append(": ").append(n);
                }
                msg.append("\n\n");
            } else {
                msg.append(". ");
            }
            msg.append("Submit anyway?");
        } else {
            msg.append("You have answered every question. Submit now?");
        }
        ui.dialog()
                .setTitle("Submit test")
                .setMessage(msg.toString())
                .setPositiveButton("Submit", (d, w) -> finishTest(false))
                .setNegativeButton("Keep going", null)
                .show();
    }

    // ---------- Timer ----------

    private void startTimer() {
        long remaining = limitMs - (SystemClock.elapsedRealtime() - startedAt);
        if (remaining <= 0) {
            finishTest(true);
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
                finishTest(true);
                Toast.makeText(CbtActivity.this, "Time is up. Your test has been submitted.", Toast.LENGTH_LONG).show();
            }
        };
        timer.start();
    }

    private void updateTimer(long millisLeft) {
        if (timerView == null || finished) return;
        String t = Ui.clock(millisLeft + 999);
        timerView.setText(t);
        boolean low = millisLeft < 5 * 60000;
        timerView.setTextColor(low ? Ui.WHITE : Ui.BRAND);
        timerView.setBackground(ui.round(low ? Ui.BAD : Ui.WHITE, 16));
        timerView.setContentDescription("Time left " + t);
    }

    // ---------- Result ----------

    /** {correct, wrong, skipped} for one section. */
    private static int[] tally(Section s) {
        int right = 0, wrong = 0, skipped = 0;
        for (int i = 0; i < s.qs.size(); i++) {
            String a = s.ans[i];
            if (a == null) skipped++;
            else if (a.equals(s.qs.get(i).optString("answer"))) right++;
            else wrong++;
        }
        return new int[]{right, wrong, skipped};
    }

    /** JAMB-style score out of 100 for one subject. */
    private static int score100(Section s) {
        return Math.round(tally(s)[0] * 100f / s.qs.size());
    }

    private void finishTest(boolean expired) {
        if (finished) return;
        finished = true;
        timeUp = expired;
        if (timer != null) timer.cancel();
        usedMs = expired ? limitMs : Math.min(SystemClock.elapsedRealtime() - startedAt, limitMs);
        if (paper()) {
            Intent back = new Intent();
            back.putExtra("answers", sections.get(0).ans);
            back.putExtra("score", tally(sections.get(0))[0]);
            back.putExtra("used", usedMs);
            setResult(RESULT_OK, back);
            finish();
            return;
        }
        if (!saved) {
            try {
                JSONObject a = new JSONObject();
                JSONArray secs = new JSONArray();
                int aggregate = 0, correct = 0;
                for (Section s : sections) {
                    int[] t = tally(s);
                    JSONObject o = new JSONObject();
                    o.put("subject", s.name);
                    o.put("subjectId", s.id);
                    o.put("score", t[0]);
                    o.put("total", s.qs.size());
                    o.put("percent", score100(s));
                    secs.put(o);
                    aggregate += score100(s);
                    correct += t[0];
                }
                if (utme()) {
                    a.put("subject", "UTME mock");
                    a.put("subjectId", "utme");
                    a.put("score", aggregate);
                    a.put("total", sections.size() * 100);
                    a.put("percent", Math.round(aggregate * 100f / (sections.size() * 100)));
                } else {
                    Section s = sections.get(0);
                    a.put("subject", s.name);
                    a.put("subjectId", s.id);
                    a.put("score", correct);
                    a.put("total", s.qs.size());
                    a.put("percent", score100(s));
                }
                a.put("exam", exam);
                a.put("level", level);
                a.put("mode", kind);
                a.put("timeSec", (int) (usedMs / 1000));
                a.put("at", System.currentTimeMillis());
                a.put("sections", secs);
                store.addAttempt(a);
                saved = true;
            } catch (JSONException e) {
                Toast.makeText(this, "This attempt could not be saved.", Toast.LENGTH_SHORT).show();
            }
        }
        showResult();
    }

    private void showResult() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        int aggregate = 0;
        for (Section s : sections) aggregate += score100(s);
        int maxScore = sections.size() * 100;

        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);

        LinearLayout head = ui.column();
        head.setBackgroundColor(Ui.BRAND);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(22));
        head.addView(ui.bold(title() + " result", 16, 0xFFC9D6F2));
        int percent;
        if (utme()) {
            percent = Math.round(aggregate * 100f / maxScore);
            head.addView(ui.bold(String.valueOf(aggregate), 52, Ui.WHITE), ui.wrapCenter(4));
            head.addView(ui.bold("out of " + maxScore, 18, Ui.WHITE), ui.wrapCenter(0));
        } else {
            Section s = sections.get(0);
            percent = score100(s);
            head.addView(ui.bold(percent + "%", 48, Ui.WHITE), ui.wrapCenter(4));
            head.addView(ui.bold("Score: " + tally(s)[0] + " / " + s.qs.size(), 18, Ui.WHITE), ui.wrapCenter(0));
        }
        TextView remark = ui.text(remark(percent), 14, Ui.ACCENT);
        remark.setGravity(Gravity.CENTER);
        head.addView(remark, ui.wrapCenter(6));
        String used = Ui.clock(usedMs) + " of " + Ui.clock(limitMs) + (timeUp ? " (time ran out)" : "");
        TextView time = ui.text("Time used: " + used, 13, 0xFFC9D6F2);
        time.setGravity(Gravity.CENTER);
        if (!paper()) head.addView(time, ui.wrapCenter(6));
        page.addView(head);

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(24));

        body.addView(ui.heading(utme() ? "Score per subject (out of 100)" : "Summary"), ui.full(4));
        LinearLayout scores = ui.panel();
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            int[] t = tally(s);
            int sc = score100(s);
            LinearLayout line = ui.row();
            line.addView(ui.text(s.name, 15, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(ui.bold(String.valueOf(sc), 16, ui.scoreColor(sc)));
            scores.addView(line, ui.full(i == 0 ? 0 : 14));
            scores.addView(ui.bar(sc, ui.scoreColor(sc)), ui.full(6));
            scores.addView(ui.text(String.format(Locale.US, "%d correct · %d wrong · %d skipped of %d",
                    t[0], t[1], t[2], s.qs.size()), 12, ui.muted), ui.full(2));
        }
        if (utme()) {
            scores.addView(ui.text("Each subject is scored out of 100 (correct answers ÷ questions × 100), "
                    + "and the four scores are added, as in the UTME.", 12, ui.muted), ui.full(14));
        }
        body.addView(scores, ui.full(8));

        LinearLayout actions = ui.row();
        if (paper()) {
            actions.addView(ui.button("Back to my exam result", Ui.BRAND, Ui.WHITE, v -> finish()), ui.weight(3));
        } else {
            actions.addView(ui.outlineButton("New test", v -> retry()), ui.weight(3));
            actions.addView(ui.button("Back to home", Ui.BRAND, Ui.WHITE, v -> open("home")), ui.weight(3));
        }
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

        if (sections.size() > 1) {
            LinearLayout chips = ui.row();
            for (int i = 0; i < sections.size(); i++) {
                final int target = i;
                boolean on = i == reviewSec;
                TextView c = on ? ui.button(shortName(sections.get(i).name), Ui.BRAND, Ui.WHITE, v -> { })
                        : ui.outlineButton(shortName(sections.get(i).name), v -> {
                            reviewSec = target;
                            showResult();
                        });
                c.setTextSize(13);
                c.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
                c.setContentDescription("Review " + sections.get(i).name + (on ? ", selected" : ""));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, ui.dp(44));
                lp.rightMargin = ui.dp(6);
                chips.addView(c, lp);
            }
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.addView(chips);
            body.addView(hs, ui.full(6));
        }

        Section s = sections.get(Math.min(reviewSec, sections.size() - 1));
        int shown = 0;
        for (int i = 0; i < s.qs.size(); i++) {
            JSONObject q = s.qs.get(i);
            String correct = q.optString("answer");
            String yours = s.ans[i];
            boolean right = correct.equals(yours);
            if (wrongOnly && right) continue;
            shown++;
            JSONObject opts = q.optJSONObject("options");
            LinearLayout card = ui.panel();
            LinearLayout top = ui.row();
            top.addView(ui.bold("Question " + (i + 1), 13, ui.muted),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            String status = yours == null ? "Skipped" : (right ? "Correct" : "Wrong");
            top.addView(ui.bold(status, 13, yours == null ? ui.muted : (right ? ui.good : ui.bad)));
            card.addView(top);
            JSONObject passage = Questions.passage(s.subject, q.optString("passage"));
            if (passage != null) card.addView(ui.text("Based on: " + passage.optString("title", "the passage"), 12, ui.muted), ui.full(4));
            card.addView(ui.text(q.optString("q"), 16, ui.fg), ui.full(6));
            for (String key : LETTERS) {
                boolean isCorrect = key.equals(correct);
                boolean isYours = key.equals(yours);
                if (!isCorrect && !isYours) continue;
                String text = key + ". " + (opts == null ? "" : opts.optString(key));
                String tag = isCorrect ? (isYours ? "  ✓ your answer" : "  ✓ correct answer") : "  ✗ your answer";
                TextView line = ui.text(text + tag, 14, isCorrect ? ui.good : ui.bad);
                line.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
                line.setBackground(ui.round(isCorrect ? ui.goodSoft : ui.badSoft, 8));
                card.addView(line, ui.full(6));
            }
            if (yours == null) card.addView(ui.text("You did not answer this question.", 13, ui.muted), ui.full(4));
            card.addView(ui.text(QuizActivity.explanation(q), 14, ui.muted), ui.full(8));
            body.addView(card, ui.full(10));
        }
        if (shown == 0) {
            LinearLayout p = ui.panel();
            p.addView(ui.text("No mistakes to review in " + s.name + ". Well done!", 15, ui.good));
            body.addView(p, ui.full(10));
        }

        page.addView(body);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        setContentView(scroll);
    }

    private static String remark(int percent) {
        if (percent >= 75) return "Excellent! You are well prepared.";
        if (percent >= 60) return "Very good. Keep practising to push higher.";
        if (percent >= 45) return "Fair. Review your mistakes below.";
        return "Keep practising. Study mode explains every answer.";
    }

    /** Back to the setup screen, so the student can change subjects or time. */
    private void retry() {
        open("cbt");
    }

    /** Returns to the main screen showing "cbt" (the setup) or "home". */
    private void open(String screen) {
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra("open", screen);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }
}
