package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * A full WAEC or NECO exam in one subject: Paper 1 (objective, in CbtActivity), then the written papers
 * with their sections and "answer any three" rules, typed by the student and marked by the app.
 * Everything typed is saved as it goes, so a phone call or a flat battery costs nothing.
 */
public class ExamActivity extends Activity {
    private static final int SETUP = 0, DESK = 1, WRITE = 2, MARKING = 3, RESULT = 4, REVIEW = 5;
    private static final int REQUEST_OBJECTIVE = 1;

    /** One paper of this exam and what the student has done in it. */
    private static final class Sitting {
        Papers.Paper paper;
        boolean done;
        long leftMs;
        // objective
        String[] ids;
        String[] answers;
        int right;
        // written: one script per question, with the section each belongs to
        final List<Theory.Script> scripts = new ArrayList<>();
        final List<Integer> section = new ArrayList<>();
    }

    private Store store;
    private Ui ui;
    private int screen = SETUP;
    private String exam = "WAEC";
    private String sid;
    private String subjectName;
    private JSONObject theory;
    private final List<Sitting> sittings = new ArrayList<>();
    private int now; // the paper being written or reviewed
    private int idx; // the question on screen
    private long savedAt; // time of the saved attempt, once marked
    private boolean passageOpen = true;
    private boolean dirty;
    private int beat;
    private CountDownTimer timer;
    private final Calculator calculator = new Calculator();
    private TextView timerView;
    private LinearLayout chips;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        exam = "NECO".equals(store.exam()) ? "NECO" : "WAEC";
        if (state != null && state.getInt("screen") != SETUP && restore()) {
            screen = state.getInt("screen");
            now = Math.min(state.getInt("now"), sittings.size() - 1);
            idx = state.getInt("idx");
            if (screen == MARKING || screen >= RESULT) {
                markAll(screen == REVIEW ? REVIEW : RESULT);
                return;
            }
        }
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("screen", screen);
        out.putInt("now", now);
        out.putInt("idx", idx);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (screen == WRITE) startTimer();
    }

    @Override
    protected void onPause() {
        stopTimer();
        if (screen == WRITE) save();
        super.onPause();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        render();
    }

    @Override
    public void onBackPressed() {
        switch (screen) {
            case WRITE:
                ui.dialog().setTitle("Leave this paper?")
                        .setMessage("Your answers are saved and the clock stops. You can continue from the exam page later. In the real hall the clock never stops.")
                        .setPositiveButton("Leave", (d, w) -> {
                            stopTimer();
                            save();
                            go(DESK);
                        })
                        .setNegativeButton("Stay", null).show();
                break;
            case REVIEW:
                go(RESULT);
                break;
            case DESK:
            case RESULT:
                go(SETUP);
                break;
            case MARKING:
                break;
            default:
                super.onBackPressed();
        }
    }

    private void go(int target) {
        screen = target;
        scroll = null; // a new screen starts at the top
        render();
    }

    // ---------- Saving ----------

    private void save() {
        if (sittings.isEmpty()) return;
        try {
            JSONObject o = new JSONObject();
            o.put("exam", exam).put("subject", sid).put("savedAt", savedAt);
            JSONArray papers = new JSONArray();
            for (Sitting s : sittings) {
                JSONObject p = new JSONObject();
                p.put("n", s.paper.number).put("done", s.done).put("left", s.leftMs).put("right", s.right);
                if (s.ids != null) p.put("ids", new JSONArray(Arrays.asList(s.ids)));
                if (s.answers != null) {
                    JSONArray a = new JSONArray();
                    for (String x : s.answers) a.put(x == null ? "" : x);
                    p.put("answers", a);
                }
                JSONArray sc = new JSONArray();
                for (int i = 0; i < s.scripts.size(); i++) sc.put(s.scripts.get(i).toJson().put("sec", s.section.get(i)));
                p.put("scripts", sc);
                papers.put(p);
            }
            o.put("papers", papers);
            store.setExamDraft(o.toString());
            dirty = false;
        } catch (JSONException e) {
            Toast.makeText(this, "Your answers could not be saved.", Toast.LENGTH_SHORT).show();
        }
    }

    /** Rebuilds the exam from the saved copy. False if there is none or its questions are gone. */
    private boolean restore() {
        String text = store.examDraft();
        if (text.isEmpty()) return false;
        try {
            JSONObject o = new JSONObject(text);
            exam = o.getString("exam");
            if (!open(o.getString("subject"))) return false;
            savedAt = o.optLong("savedAt");
            sittings.clear();
            JSONArray papers = o.getJSONArray("papers");
            for (int i = 0; i < papers.length(); i++) {
                JSONObject p = papers.getJSONObject(i);
                Sitting s = new Sitting();
                for (Papers.Paper x : Papers.of(sid)) if (x.number == p.getInt("n")) s.paper = x;
                s.done = p.getBoolean("done");
                s.leftMs = p.getLong("left");
                s.right = p.optInt("right");
                s.ids = strings(p.optJSONArray("ids"));
                s.answers = strings(p.optJSONArray("answers"));
                JSONArray sc = p.optJSONArray("scripts");
                for (int k = 0; sc != null && k < sc.length(); k++) {
                    Theory.Script script = Theory.Script.fromJson(theory, sc.getJSONObject(k));
                    if (script == null || s.paper == null) throw new JSONException("question gone");
                    s.scripts.add(script);
                    s.section.add(sc.getJSONObject(k).getInt("sec"));
                }
                sittings.add(s);
            }
            return !sittings.isEmpty();
        } catch (JSONException e) {
            sittings.clear();
            store.setExamDraft("");
            return false;
        }
    }

    private static String[] strings(JSONArray a) {
        if (a == null) return null;
        String[] out = new String[a.length()];
        for (int i = 0; i < out.length; i++) out[i] = a.optString(i).isEmpty() ? null : a.optString(i);
        return out;
    }

    private boolean open(String subject) {
        try {
            JSONObject s = Questions.findSubject(Questions.load(this), subject);
            theory = Theory.subject(this, subject);
            sid = subject;
            subjectName = s.getString("name");
            return theory != null;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- Screens ----------

    private void render() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        timerView = null;
        if (screen == WRITE) {
            buildWrite();
            return;
        }
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(28));
        String title = screen == SETUP ? "WAEC / NECO exam" : exam + " " + subjectName;
        String sub = screen == SETUP ? "Objective, then theory, then practical" : screen == DESK ? "Your papers" : screen == MARKING ? "Marking"
                : screen == RESULT ? "Your result" : "Paper " + sitting().paper.number + " marked script";
        page.addView(ui.topBar(title, sub, v -> onBackPressed()));
        switch (screen) {
            case SETUP: buildSetup(body); break;
            case DESK: buildDesk(body); break;
            case MARKING: buildMarking(body); break;
            case RESULT: buildResult(body); break;
            default: buildReview(body);
        }
        int y = scroll == null ? 0 : scroll.getScrollY();
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        final ScrollView s = scroll;
        s.post(() -> s.scrollTo(0, y));
    }

    private Sitting sitting() {
        return sittings.get(now);
    }

    private void buildSetup(LinearLayout body) {
        String draft = store.examDraft();
        if (!draft.isEmpty()) {
            try {
                JSONObject o = new JSONObject(draft);
                boolean marked = o.optLong("savedAt") > 0;
                JSONObject s = Questions.findSubject(Questions.load(this), o.getString("subject"));
                LinearLayout p = ui.panel();
                p.addView(ui.bold(o.optString("exam") + " " + s.getString("name"), 17, ui.fg));
                p.addView(ui.text(marked ? "Your last exam has been marked." : "You have an exam in progress. Your answers are saved.", 14, ui.muted), ui.full(2));
                p.addView(ui.button(marked ? "See my marked scripts" : "Continue this exam", Ui.BRAND, Ui.WHITE, v -> {
                    if (!restore()) {
                        Toast.makeText(this, "That exam could not be opened.", Toast.LENGTH_LONG).show();
                        render();
                    } else if (savedAt > 0) {
                        markAll(RESULT);
                    } else {
                        go(DESK);
                    }
                }), ui.full(10));
                body.addView(p);
            } catch (Exception e) {
                store.setExamDraft("");
            }
        }
        body.addView(ui.callout("LIKE THE REAL EXAM", "You sit Paper 1 (objective), then Paper 2 (theory) with its sections, then Paper 3 where the subject has one. "
                + "Type your answers in full. The app marks every point against a WAEC/NECO-style marking scheme and shows why you gained or lost each mark.", ui.link),
                ui.full(draft.isEmpty() ? 0 : 14));
        body.addView(ui.heading("Exam"), ui.full(18));
        LinearLayout row = ui.row();
        for (String e : new String[]{"WAEC", "NECO"}) {
            row.addView(e.equals(exam) ? ui.button(e, Ui.BRAND, Ui.WHITE, v -> { }) : ui.outlineButton(e, v -> {
                exam = e;
                render();
            }), ui.weight(3));
        }
        body.addView(row, ui.full(8));
        if (exam.equals("NECO")) {
            body.addView(ui.text("NECO sets the same kind of papers. The times and marks here follow the WAEC pattern, so check your NECO timetable for the exact ones.",
                    13, ui.muted), ui.full(6));
        }
        body.addView(ui.heading("Choose a subject"), ui.full(18));
        LinearLayout list = ui.panel();
        try {
            boolean first = true;
            for (JSONObject s : Questions.subjects(Questions.load(this))) {
                String id = s.getString("id");
                if (Theory.subject(this, id) == null) continue;
                StringBuilder d = new StringBuilder();
                int minutes = 0;
                for (Papers.Paper p : Papers.of(id)) {
                    minutes += p.minutes;
                    d.append(d.length() == 0 ? "" : " · ").append("Paper ").append(p.number).append(": ").append(p.marks).append(" marks");
                }
                d.append("\n").append(hours(minutes)).append(" in all");
                if (!first) list.addView(ui.divider());
                first = false;
                list.addView(ui.navRow(s.getString("name"), d, ui.muted, v -> choose(id)));
            }
        } catch (Exception e) {
            list.addView(ui.text("Subjects could not be listed.", 14, ui.bad));
        }
        body.addView(list, ui.full(8));
        body.addView(ui.text("The questions are original, written in the style of the exams. They are not past papers. Paper formats come from published copies of the WAEC syllabuses.",
                13, ui.muted), ui.full(12));
    }

    private static String hours(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        return (h > 0 ? h + " h" : "") + (h > 0 && m > 0 ? " " : "") + (m > 0 || h == 0 ? m + " min" : "");
    }

    private void choose(String id) {
        String draft = store.examDraft();
        if (!draft.isEmpty() && !draft.contains("\"savedAt\":0")) draft = "";
        if (draft.isEmpty()) {
            begin(id);
            return;
        }
        ui.dialog().setTitle("Start a new exam?").setMessage("The exam in progress will be deleted, with the answers you typed.")
                .setPositiveButton("Start new", (d, w) -> begin(id)).setNegativeButton("Cancel", null).show();
    }

    private void begin(String id) {
        if (!open(id)) {
            Toast.makeText(this, "This exam could not be opened.", Toast.LENGTH_LONG).show();
            return;
        }
        sittings.clear();
        savedAt = 0;
        try {
            JSONObject bank = Questions.findSubject(Questions.load(this), id);
            for (Papers.Paper p : Papers.of(id)) {
                Sitting s = new Sitting();
                s.paper = p;
                s.leftMs = p.minutes * 60000L;
                if (p.objective > 0) {
                    List<JSONObject> qs = Papers.pickObjective(bank, exam, p);
                    s.ids = new String[qs.size()];
                    for (int i = 0; i < s.ids.length; i++) s.ids[i] = qs.get(i).optString("id");
                } else {
                    for (int k = 0; k < p.sections.length; k++) {
                        for (JSONObject q : Papers.pick(theory, p.sections[k])) {
                            s.scripts.add(new Theory.Script(q));
                            s.section.add(k);
                        }
                    }
                }
                sittings.add(s);
            }
        } catch (Exception e) {
            sittings.clear();
            Toast.makeText(this, "This exam could not be opened.", Toast.LENGTH_LONG).show();
            return;
        }
        save();
        go(DESK);
    }

    /** The list of papers: what is done, what comes next. */
    private void buildDesk(LinearLayout body) {
        int next = -1, done = 0;
        for (int i = 0; i < sittings.size(); i++) {
            if (sittings.get(i).done) done++;
            else if (next < 0) next = i;
        }
        for (int i = 0; i < sittings.size(); i++) {
            final int at = i;
            Sitting s = sittings.get(i);
            LinearLayout p = ui.panel();
            LinearLayout head = ui.row();
            head.addView(ui.bold("Paper " + s.paper.number + ": " + s.paper.title, 17, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (s.done) head.addView(ui.bold("Submitted ✓", 13, ui.good));
            p.addView(head);
            StringBuilder d = new StringBuilder(hours(s.paper.minutes) + " · " + s.paper.marks + " marks");
            if (s.paper.objective > 0) {
                d.append("\n").append(s.ids.length).append(" questions. Answer all of them.");
            } else if (s.paper.anyOf > 0) {
                d.append("\nAnswer ").append(s.paper.anyOf).append(" questions in all, with at least one from each section.");
                for (Papers.Section x : s.paper.sections) d.append("\n• ").append(x.name).append(": ").append(x.show).append(" questions");
            } else {
                for (Papers.Section x : s.paper.sections) d.append("\n• ").append(x.name).append(": ").append(lower(x.rule()));
            }
            p.addView(ui.text(d, 14, ui.muted), ui.full(4));
            boolean begun = !s.done && s.leftMs < s.paper.minutes * 60000L;
            if (begun) p.addView(ui.text("Time left: " + Ui.clock(s.leftMs), 14, ui.amber()), ui.full(4));
            if (!s.done) {
                String label = (begun ? "Continue Paper " : "Start Paper ") + s.paper.number;
                p.addView(i == next ? ui.button(label, Ui.BRAND, Ui.WHITE, v -> start(at)) : ui.outlineButton(label, v -> start(at)), ui.full(10));
            }
            body.addView(p, ui.full(i == 0 ? 0 : 10));
        }
        if (done > 0) {
            boolean all = done == sittings.size();
            TextView b = all ? ui.button("Mark my scripts", Ui.GOOD, Ui.WHITE, v -> markAll(RESULT)) : ui.outlineButton("Stop here and mark what I have done", v -> markAll(RESULT));
            body.addView(b, ui.full(16));
        }
        if (sid.equals("english")) body.addView(ui.text("Paper 3 asks about sounds, stress and rhyme in writing, as WAEC does when there is no recording.", 13, ui.muted), ui.full(12));
        body.addView(ui.text("Your answers are saved as you type. The clock stops while a theory paper is closed.", 13, ui.muted), ui.full(12));
    }

    private static String lower(String s) {
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    private void start(int at) {
        now = at;
        idx = 0;
        passageOpen = true;
        Sitting s = sitting();
        if (s.paper.objective > 0) {
            startActivityForResult(CbtActivity.paper(this, exam, exam + " Paper " + s.paper.number, sid, s.ids, s.paper.minutes, null), REQUEST_OBJECTIVE);
            return;
        }
        go(WRITE);
        startTimer();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST_OBJECTIVE || result != RESULT_OK || data == null || sittings.isEmpty() || sitting().paper.objective == 0) return;
        Sitting s = sitting();
        s.answers = data.getStringArrayExtra("answers");
        s.right = data.getIntExtra("score", 0);
        s.leftMs = Math.max(0, s.paper.minutes * 60000L - data.getLongExtra("used", 0));
        submitted();
    }

    private void submitted() {
        sitting().done = true;
        save();
        for (Sitting s : sittings) {
            if (!s.done) {
                Toast.makeText(this, "Paper " + sitting().paper.number + " submitted.", Toast.LENGTH_LONG).show();
                go(DESK);
                return;
            }
        }
        markAll(RESULT);
    }

    // ---------- Writing a theory paper ----------

    private void buildWrite() {
        Sitting s = sitting();
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        LinearLayout bar = ui.topBar("Paper " + s.paper.number + ": " + subjectName, exam + " · " + s.paper.marks + " marks", v -> onBackPressed());
        TextView calc = ui.bold("Calc", 13, Ui.WHITE);
        calc.setGravity(Gravity.CENTER);
        calc.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        calc.setBackground(ui.ripple(ui.outlined(Ui.BRAND, 0x88FFFFFF, 16)));
        calc.setClickable(true);
        calc.setContentDescription("Open the calculator");
        calc.setOnClickListener(v -> calculator.show(ui));
        bar.addView(calc);
        timerView = ui.bold("--:--", 15, Ui.BRAND);
        timerView.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = ui.dp(8);
        bar.addView(timerView, tlp);
        showTime(s.leftMs);
        page.addView(bar);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(Ui.BRAND_DARK);
        chips = ui.row();
        chips.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8));
        hs.addView(chips);
        page.addView(hs);
        renderChips();
        hs.post(() -> {
            View on = chips.findViewWithTag("on");
            if (on != null) hs.scrollTo(Math.max(0, on.getLeft() - hs.getWidth() / 2), 0);
        });

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(20));
        buildQuestion(body, s);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        View symbols = Theory.symbols(ui, sid, this);
        if (symbols != null) page.addView(symbols);

        LinearLayout nav = ui.row();
        nav.setBackgroundColor(ui.card);
        nav.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        TextView prev = ui.outlineButton("‹ Previous", v -> question(idx - 1));
        prev.setEnabled(idx > 0);
        prev.setAlpha(idx > 0 ? 1f : 0.4f);
        nav.addView(prev, ui.weight(3));
        boolean last = idx == s.scripts.size() - 1;
        TextView next = ui.button("Next ›", Ui.BRAND, Ui.WHITE, v -> question(idx + 1));
        next.setEnabled(!last);
        next.setAlpha(last ? 0.4f : 1f);
        nav.addView(next, ui.weight(3));
        nav.addView(ui.button("Submit", ui.badSoft, ui.bad, v -> confirm()), ui.weight(3));
        page.addView(nav);
        // With the keyboard up a small phone has little room, so only the clock, the answer and the symbols stay.
        final int screenHeight = getResources().getDisplayMetrics().heightPixels;
        page.addOnLayoutChangeListener((v, l, t, right, b, ol, ot, or, ob) -> {
            int want = b - t < screenHeight * 0.75 ? View.GONE : View.VISIBLE;
            if (nav.getVisibility() != want) page.post(() -> {
                nav.setVisibility(want);
                hs.setVisibility(want);
            });
        });
        setContentView(page);
    }

    private void question(int target) {
        idx = target;
        passageOpen = true;
        if (dirty) save();
        buildWrite();
    }

    private void renderChips() {
        if (chips == null) return;
        Sitting s = sitting();
        chips.removeAllViews();
        int sec = -1;
        for (int i = 0; i < s.scripts.size(); i++) {
            if (s.section.get(i) != sec) {
                sec = s.section.get(i);
                String name = s.paper.sections[sec].name;
                if (s.paper.sections.length > 1) {
                    TextView t = ui.text(name.contains(":") ? name.substring(0, name.indexOf(':')) : name, 12, 0xFFC9D6F2);
                    t.setPadding(ui.dp(4), 0, ui.dp(6), 0);
                    chips.addView(t);
                }
            }
            boolean on = i == idx, done = s.scripts.get(i).answered();
            TextView t = ui.bold((i + 1) + (done ? " ✓" : ""), 14, on ? Ui.BRAND : Ui.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setBackground(ui.ripple(on ? ui.round(Ui.WHITE, 18) : done ? ui.round(Ui.GOOD, 18) : ui.outlined(Ui.BRAND_DARK, 0x66FFFFFF, 18)));
            t.setClickable(true);
            t.setContentDescription("Question " + (i + 1) + (done ? ", answered" : ", not answered") + (on ? ", open" : ""));
            if (on) t.setTag("on");
            final int target = i;
            t.setOnClickListener(v -> question(target));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(46), ui.dp(38));
            lp.rightMargin = ui.dp(6);
            chips.addView(t, lp);
        }
    }

    private void buildQuestion(LinearLayout body, Sitting s) {
        final Theory.Script script = s.scripts.get(idx);
        int sec = s.section.get(idx);
        Papers.Section section = s.paper.sections[sec];
        body.addView(ui.bold(section.name, 16, ui.link));
        body.addView(ui.text(s.paper.anyOf > 0 ? "Answer " + s.paper.anyOf + " questions in the paper, with at least one from each section."
                : section.rule() + ".", 13, ui.muted), ui.full(2));
        int total = Theory.total(script.q);
        body.addView(ui.bold("Question " + (idx + 1) + "  [" + marks(section.worth()) + (section.worth() == 1 ? " mark]" : " marks]"), 17, ui.fg), ui.full(12));
        if (Math.abs(total - section.worth()) > 0.01) {
            body.addView(ui.text("The marks beside each part show its share of the question.", 12, ui.muted), ui.full(0));
        }
        if (!script.q.optString("stem").isEmpty()) {
            body.addView(Theory.stem(ui, script.q, passageOpen, v -> {
                passageOpen = !passageOpen;
                int y = scroll.getScrollY();
                buildWrite();
                scroll.post(() -> scroll.scrollTo(0, y));
            }), ui.full(8));
        }
        JSONArray parts = script.q.optJSONArray("parts");
        boolean essay = Theory.isEssay(script.q);
        for (int i = 0; i < script.answers.length; i++) {
            final int pi = i;
            LinearLayout p = ui.panel();
            p.addView(Theory.partHead(ui, script.q, parts.optJSONObject(i)));
            TextView count = ui.text(Theory.wordCount(script.answers[i]), 13, ui.muted);
            EditText box = Theory.box(ui, script.answers[i], essay ? "Write your essay here" : "Your answer", essay ? 14 : 3, t -> {
                boolean was = script.answered();
                script.answers[pi] = t;
                dirty = true;
                if (essay) count.setText(Theory.wordCount(t));
                if (was != script.answered()) renderChips();
            });
            p.addView(box, ui.full(10));
            if (essay) p.addView(count, ui.full(4));
            body.addView(p, ui.full(10));
        }
    }

    private static String marks(double v) {
        return Math.abs(v - Math.rint(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(Locale.US, "%.1f", v);
    }

    private void confirm() {
        Sitting s = sitting();
        StringBuilder m = new StringBuilder();
        int all = 0;
        for (int k = 0; k < s.paper.sections.length; k++) {
            Papers.Section x = s.paper.sections[k];
            int n = 0;
            for (int i = 0; i < s.scripts.size(); i++) if (s.section.get(i) == k && s.scripts.get(i).answered()) n++;
            all += n;
            m.append("• ").append(x.name).append(": ").append(n).append(" answered, ").append(s.paper.anyOf > 0 ? "at least " : "").append(x.answer).append(" required\n");
        }
        if (s.paper.anyOf > 0) m.append("• Whole paper: ").append(all).append(" answered, ").append(s.paper.anyOf).append(" required\n");
        ui.dialog().setTitle("Submit Paper " + s.paper.number + "?").setMessage(m + "\nYou cannot change your answers after this.")
                .setPositiveButton("Submit", (d, w) -> submitWritten()).setNegativeButton("Keep writing", null).show();
    }

    private void submitWritten() {
        stopTimer();
        View f = getCurrentFocus();
        if (f != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        submitted();
    }

    private void startTimer() {
        stopTimer();
        Sitting s = sitting();
        timer = new CountDownTimer(Math.max(1, s.leftMs), 500) {
            @Override
            public void onTick(long left) {
                s.leftMs = left;
                showTime(left);
                if (++beat % 30 == 0 && dirty) save();
            }

            @Override
            public void onFinish() {
                s.leftMs = 0;
                Toast.makeText(ExamActivity.this, "Time is up. Your paper has been collected.", Toast.LENGTH_LONG).show();
                submitWritten();
            }
        };
        timer.start();
    }

    private void stopTimer() {
        if (timer != null) timer.cancel();
        timer = null;
    }

    private void showTime(long left) {
        if (timerView == null) return;
        String t = Ui.clock(left + 999);
        boolean low = left < 5 * 60000;
        timerView.setText(t);
        timerView.setTextColor(low ? Ui.WHITE : Ui.BRAND);
        timerView.setBackground(ui.round(low ? Ui.BAD : Ui.WHITE, 16));
        timerView.setContentDescription("Time left " + t);
    }

    // ---------- Marking and results ----------

    private void buildMarking(LinearLayout body) {
        TextView t = ui.bold("Marking your scripts…", 20, ui.fg);
        t.setGravity(Gravity.CENTER);
        body.addView(t, ui.full(60));
        TextView d = ui.text("Checking every answer against the marking scheme.", 14, ui.muted);
        d.setGravity(Gravity.CENTER);
        body.addView(d, ui.full(8));
    }

    private void markAll(int then) {
        go(MARKING);
        final String subject = sid;
        final List<Theory.Script> scripts = new ArrayList<>();
        for (Sitting s : sittings) if (s.done) for (Theory.Script x : s.scripts) if (x.answered()) scripts.add(x);
        new Thread(() -> {
            for (Theory.Script x : scripts) Theory.markAll(getApplicationContext(), subject, x);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (savedAt == 0) record();
                go(then);
            });
        }).start();
    }

    /** What each question adds to the paper: the best answers count, up to the number asked for. */
    private static double[] counted(Sitting s) {
        int n = s.scripts.size();
        double[] value = new double[n], out = new double[n];
        for (int i = 0; i < n; i++) {
            Theory.Script x = s.scripts.get(i);
            Papers.Section sec = s.paper.sections[s.section.get(i)];
            value[i] = x.answered() ? sec.worth() * x.got() / Theory.total(x.q) : -1;
        }
        boolean[] used = new boolean[n];
        int taken = 0;
        for (int k = 0; k < s.paper.sections.length; k++) {
            for (int c = 0; c < s.paper.sections[k].answer; c++) if (take(s, value, used, out, k)) taken++;
        }
        // Civic Education: one from each section, then the best of the rest.
        for (int c = taken; c < s.paper.anyOf; c++) take(s, value, used, out, -1);
        return out;
    }

    private static boolean take(Sitting s, double[] value, boolean[] used, double[] out, int section) {
        int best = -1;
        for (int i = 0; i < value.length; i++) {
            if (!used[i] && value[i] >= 0 && (section < 0 || s.section.get(i) == section) && (best < 0 || value[i] > value[best])) best = i;
        }
        if (best < 0) return false;
        used[best] = true;
        out[best] = value[best];
        return true;
    }

    private static double score(Sitting s) {
        if (s.paper.objective > 0) return s.ids.length == 0 ? 0 : s.paper.marks * s.right / (double) s.ids.length;
        double n = 0;
        for (double v : counted(s)) n += v;
        return n;
    }

    /** {marks earned, marks available} in the papers that were sat. */
    private int[] totals() {
        double got = 0;
        int of = 0;
        for (Sitting s : sittings) {
            if (!s.done) continue;
            got += score(s);
            of += s.paper.marks;
        }
        return new int[]{(int) Math.round(got), Math.max(1, of)};
    }

    private void record() {
        savedAt = System.currentTimeMillis();
        int[] t = totals();
        int percent = Math.round(t[0] * 100f / t[1]);
        long used = 0;
        for (Sitting s : sittings) if (s.done) used += s.paper.minutes * 60000L - s.leftMs;
        try {
            JSONObject sec = new JSONObject().put("subject", subjectName).put("subjectId", sid).put("score", t[0]).put("total", t[1]).put("percent", percent);
            JSONObject a = new JSONObject(sec.toString());
            a.put("exam", exam).put("level", Questions.MIXED).put("mode", "exam").put("timeSec", (int) (used / 1000)).put("at", savedAt)
                    .put("sections", new JSONArray().put(sec));
            store.addAttempt(a);
        } catch (JSONException e) {
            Toast.makeText(this, "This result could not be saved.", Toast.LENGTH_SHORT).show();
        }
        save();
    }

    private void buildResult(LinearLayout body) {
        int[] t = totals();
        int percent = Math.round(t[0] * 100f / t[1]);
        LinearLayout top = ui.panel();
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.addView(ui.bold(percent + "%", 46, ui.scoreColor(percent)), ui.wrapCenter(0));
        top.addView(ui.bold(t[0] + " out of " + t[1] + " marks", 17, ui.fg), ui.wrapCenter(0));
        top.addView(ui.bold("Estimated grade: " + Papers.grade(percent), 17, ui.link), ui.wrapCenter(6));
        TextView note = ui.text("The grade uses the bands students usually quote (A1 from 75%, C6 from 50%). " + exam + " fixes its own boundaries every year.", 13, ui.muted);
        note.setGravity(Gravity.CENTER);
        top.addView(note, ui.full(6));
        body.addView(top);

        for (int i = 0; i < sittings.size(); i++) {
            final int at = i;
            Sitting s = sittings.get(i);
            LinearLayout p = ui.panel();
            LinearLayout head = ui.row();
            head.addView(ui.bold("Paper " + s.paper.number + ": " + s.paper.title, 16, ui.fg), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (s.done) {
                double got = score(s);
                int pc = (int) Math.round(got * 100 / s.paper.marks);
                head.addView(ui.bold(Math.round(got) + " / " + s.paper.marks, 16, ui.scoreColor(pc)));
                p.addView(head);
                p.addView(ui.bar(pc, ui.scoreColor(pc)), ui.full(8));
                if (s.paper.objective > 0) {
                    p.addView(ui.text(s.right + " of " + s.ids.length + " questions correct", 13, ui.muted), ui.full(4));
                    p.addView(ui.outlineButton("Review Paper " + s.paper.number, v -> {
                        String[] a = s.answers == null ? new String[s.ids.length] : s.answers;
                        startActivity(CbtActivity.paper(this, exam, exam + " Paper " + s.paper.number, sid, s.ids, s.paper.minutes, a));
                    }), ui.full(10));
                } else {
                    double[] c = counted(s);
                    for (int k = 0; k < s.paper.sections.length; k++) {
                        double n = 0;
                        for (int q = 0; q < c.length; q++) if (s.section.get(q) == k) n += c[q];
                        p.addView(ui.text(s.paper.sections[k].name + ": " + marks(Math.round(n * 10) / 10.0) + (s.paper.anyOf > 0 ? "" : " / " + s.paper.sections[k].marks), 13, ui.muted), ui.full(4));
                    }
                    p.addView(ui.button("See my marked script", Ui.BRAND, Ui.WHITE, v -> {
                        now = at;
                        idx = 0;
                        for (int q = s.scripts.size() - 1; q >= 0; q--) if (s.scripts.get(q).answered()) idx = q;
                        go(REVIEW);
                    }), ui.full(10));
                }
            } else {
                head.addView(ui.text("Not taken", 14, ui.muted));
                p.addView(head);
            }
            body.addView(p, ui.full(10));
        }
        body.addView(ui.callout("ABOUT THE MARKING", "The app looks for each point of the scheme in your words. It accepts different wording and small slips, takes off marks for "
                + "wrong spelling of technical terms and missing units, and gives method marks in calculations. It is a guide, not an examiner. "
                + "If it missed a good point, open the script and tap that point to correct it.", ui.link), ui.full(14));
        body.addView(ui.outlineButton("New exam", v -> go(SETUP)), ui.full(14));
        body.addView(ui.outlineButton("Back to home", v -> finish()), ui.full(8));
    }

    private void buildReview(LinearLayout body) {
        Sitting s = sitting();
        double[] c = counted(s);
        LinearLayout row = ui.row();
        for (int i = 0; i < s.scripts.size(); i++) {
            final int target = i;
            Theory.Script x = s.scripts.get(i);
            boolean on = i == idx;
            int pct = x.answered() ? x.got() * 100 / Math.max(1, Theory.total(x.q)) : 0;
            TextView t = ui.bold(String.valueOf(i + 1), 15, on ? Ui.WHITE : x.answered() ? ui.scoreColor(pct) : ui.muted);
            t.setGravity(Gravity.CENTER);
            t.setBackground(ui.ripple(on ? ui.round(Ui.BRAND, 12) : ui.outlined(ui.card, ui.line, 12)));
            t.setClickable(true);
            t.setContentDescription("Question " + (i + 1) + (x.answered() ? ", " + pct + " percent" : ", not answered") + (on ? ", open" : ""));
            t.setOnClickListener(v -> {
                idx = target;
                passageOpen = false;
                go(REVIEW);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(46), ui.dp(44));
            lp.rightMargin = ui.dp(6);
            row.addView(t, lp);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        body.addView(hs);

        Theory.Script x = s.scripts.get(idx);
        Papers.Section sec = s.paper.sections[s.section.get(idx)];
        body.addView(ui.text(sec.name, 13, ui.muted), ui.full(12));
        if (x.answered()) {
            int got = x.got(), of = Theory.total(x.q);
            String worth = Math.abs(of - sec.worth()) < 0.01 ? "" : " = " + marks(Math.round(sec.worth() * got / of * 10) / 10.0) + " of " + marks(Math.round(sec.worth() * 10) / 10.0) + " exam marks";
            body.addView(ui.bold("Question " + (idx + 1) + ": " + got + " / " + of + worth, 17, ui.scoreColor(got * 100 / of)), ui.full(2));
            if (c[idx] == 0 && got > 0) body.addView(ui.text("Not counted: you answered more questions than the paper asks for, so only your best ones count here. "
                    + "In the hall, extra answers only waste time.", 13, ui.amber()), ui.full(4));
        } else {
            body.addView(ui.bold("Question " + (idx + 1) + ": not answered", 17, ui.muted), ui.full(2));
            body.addView(ui.text("Read the marking scheme and learn the points.", 13, ui.muted), ui.full(2));
        }
        if (!x.q.optString("stem").isEmpty()) {
            body.addView(Theory.stem(ui, x.q, passageOpen, v -> {
                passageOpen = !passageOpen;
                render();
            }), ui.full(10));
        }
        JSONArray parts = x.q.optJSONArray("parts");
        for (int i = 0; i < x.answers.length; i++) {
            JSONObject part = parts.optJSONObject(i);
            LinearLayout p = ui.panel();
            p.addView(Theory.partHead(ui, x.q, part));
            if (x.answered()) {
                TextView a = ui.text(x.answers[i].trim().isEmpty() ? "No answer written." : x.answers[i].trim(), 15, x.answers[i].trim().isEmpty() ? ui.muted : ui.fg);
                a.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
                a.setBackground(ui.outlined(ui.bg, ui.line, 10));
                a.setTextIsSelectable(true);
                p.addView(a, ui.full(10));
                Theory.addMarked(ui, p, x, i, this::corrected);
            } else {
                JSONArray points = part.optJSONArray("points");
                for (int k = 0; k < points.length(); k++) p.addView(ui.text("•  " + points.optString(k), 15, ui.fg), ui.full(5));
                if (!part.optString("note").isEmpty()) p.addView(ui.callout("EXAMINER'S TIP", part.optString("note"), ui.link), ui.full(8));
            }
            body.addView(p, ui.full(10));
        }
        LinearLayout nav = ui.row();
        if (idx > 0) nav.addView(ui.outlineButton("‹ Previous", v -> {
            idx--;
            go(REVIEW);
        }), ui.weight(3));
        if (idx < s.scripts.size() - 1) nav.addView(ui.outlineButton("Next ›", v -> {
            idx++;
            go(REVIEW);
        }), ui.weight(3));
        body.addView(nav, ui.full(14));
        body.addView(ui.button("Back to my result", Ui.BRAND, Ui.WHITE, v -> go(RESULT)), ui.full(10));
    }

    /** The student changed a mark: keep it, and correct the saved score. */
    private void corrected() {
        int[] t = totals();
        store.updateAttempt(savedAt, t[0], Math.round(t[0] * 100f / t[1]));
        save();
        render();
    }
}
