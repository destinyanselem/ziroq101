package com.lexden.prep;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Home, CBT Mock setup, Progress, Settings and About screens. */
public class MainActivity extends Activity {
    static final String[] EXAMS = {"JAMB", "WAEC", "NECO"};
    private static final int HOME = 0, PROGRESS = 1, SETTINGS = 2, ABOUT = 3, CBT = 4;
    private static final int REQ_IMPORT = 1, REQ_TEMPLATE = 2;
    private static final int UTME_MINUTES = 120, UTME_ENGLISH = 60, UTME_OTHER = 40, UTME_PICK = 3;
    private static final int[] CBT_COUNTS = {20, 40, 50, 60};
    private static final int[] CBT_MINUTES = {0, 15, 30, 45, 60};

    private Store store;
    private JSONObject bank;
    private Ui ui;
    private int screen = HOME;
    private boolean cbtSingle;
    private ScrollView scroll;

    @Override
    protected void onCreate(Bundle state) {
        setTheme(R.style.Theme_LexdenPrep); // leave the splash theme once the app is ready
        super.onCreate(state);
        store = new Store(this);
        try {
            bank = Questions.load(this);
        } catch (Exception e) {
            Toast.makeText(this, "The question bank could not be loaded.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (state != null) {
            screen = state.getInt("screen", HOME);
            cbtSingle = state.getBoolean("cbtSingle");
        } else if ("cbt".equals(getIntent().getStringExtra("open"))) {
            screen = CBT;
        }
        // The first render happens in onResume.
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String open = intent.getStringExtra("open");
        if ("cbt".equals(open)) screen = CBT;
        else if ("home".equals(open)) screen = HOME;
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("screen", screen);
        out.putBoolean("cbtSingle", cbtSingle);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (bank != null) render(); // also refreshes averages after a test
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (bank != null) render(); // follow the system dark mode without restarting
    }

    @Override
    public void onBackPressed() {
        if (screen != HOME) {
            go(HOME);
        } else {
            super.onBackPressed();
        }
    }

    private void go(int target) {
        screen = target;
        render();
        if (scroll != null) scroll.scrollTo(0, 0);
    }

    private void render() {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);

        LinearLayout body = ui.column();
        int pad = ui.dp(16);
        body.setPadding(pad, ui.dp(12), pad, ui.dp(24));

        switch (screen) {
            case PROGRESS:
                page.addView(topBar("Progress"));
                buildProgress(body);
                break;
            case SETTINGS:
                page.addView(topBar("Settings"));
                buildSettings(body);
                break;
            case ABOUT:
                page.addView(topBar("About"));
                buildAbout(body);
                break;
            case CBT:
                page.addView(topBar("CBT Mock"));
                buildCbt(body);
                break;
            default:
                page.addView(homeHeader());
                buildHome(body);
                break;
        }
        page.addView(body);

        int y = scroll == null ? 0 : scroll.getScrollY();
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        setContentView(scroll);
        final int keep = y;
        scroll.post(() -> scroll.scrollTo(0, keep));
    }

    // ---------- Shared pieces ----------

    private View homeHeader() {
        LinearLayout h = ui.row();
        h.setBackgroundColor(Ui.BRAND);
        h.setPadding(ui.dp(16), ui.dp(18), ui.dp(16), ui.dp(18));
        h.addView(ui.badge(48));
        LinearLayout titles = ui.column();
        titles.setPadding(ui.dp(14), 0, 0, 0);
        titles.addView(ui.bold("Lexden Prep", 24, Ui.WHITE));
        titles.addView(ui.text("JAMB · WAEC · NECO practice, fully offline", 13, 0xFFC9D6F2));
        h.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return h;
    }

    private View topBar(String title) {
        LinearLayout h = ui.row();
        h.setBackgroundColor(Ui.BRAND);
        h.setPadding(ui.dp(4), ui.dp(6), ui.dp(16), ui.dp(6));
        TextView back = ui.bold("←", 24, Ui.WHITE);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        back.setBackground(ui.ripple(ui.round(Ui.BRAND, 24)));
        back.setClickable(true);
        back.setOnClickListener(v -> go(HOME));
        h.addView(back, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        TextView t = ui.bold(title, 20, Ui.WHITE);
        t.setPadding(ui.dp(4), 0, 0, 0);
        h.addView(t);
        return h;
    }

    // ---------- Home ----------

    private void buildHome(LinearLayout body) {
        body.addView(cbtCard(), ui.full(4));
        body.addView(featureCard("📝", "WAEC / NECO full exam", "Paper 1 objective, Paper 2 theory with sections, Paper 3 practical. "
                + "Type your answers and the app marks them", v -> startActivity(new Intent(this, ExamActivity.class))), ui.full(10));
        LinearLayout learnRow = ui.row();
        learnRow.setGravity(android.view.Gravity.TOP);
        learnRow.addView(featureCard("📖", "Study", "Lessons made simple, quick checks and reviews",
                v -> startActivity(LearnActivity.intent(this, false))), ui.weight(0));
        View gap = new View(this);
        learnRow.addView(gap, new LinearLayout.LayoutParams(ui.dp(10), 1));
        learnRow.addView(featureCard("🧪", "Virtual lab", "Real reactions, titration, circuits and more",
                v -> startActivity(LearnActivity.intent(this, true))), ui.weight(0));
        body.addView(learnRow, ui.full(10));

        String exam = store.exam();
        body.addView(ui.heading("Practice by exam"), ui.full(20));
        LinearLayout examRow = ui.row();
        for (final String e : EXAMS) {
            boolean on = e.equals(exam);
            TextView b = on
                    ? ui.button(e, Ui.BRAND, Ui.WHITE, v -> { })
                    : ui.outlineButton(e, v -> {
                        store.setExam(e);
                        render();
                    });
            b.setContentDescription(e + (on ? ", selected" : ""));
            examRow.addView(b, ui.weight(3));
        }
        body.addView(examRow, ui.full(8));

        body.addView(ui.text("Difficulty", 13, ui.muted), ui.full(12));
        LinearLayout levelRow = ui.row();
        String level = store.level();
        for (final String l : Questions.LEVELS) {
            boolean on = l.equals(level);
            String label = Questions.levelName(l);
            TextView b = on
                    ? ui.button(label, Ui.BRAND, Ui.WHITE, v -> { })
                    : ui.outlineButton(label, v -> {
                        store.setLevel(l);
                        render();
                    });
            b.setSingleLine(true);
            b.setTextSize(14);
            b.setPadding(ui.dp(4), b.getPaddingTop(), ui.dp(4), b.getPaddingBottom());
            b.setContentDescription("Difficulty " + label + (on ? ", selected" : ""));
            levelRow.addView(b, ui.weight(3));
        }
        body.addView(levelRow, ui.full(6));

        body.addView(ui.heading("Subjects"), ui.full(20));
        Map<String, double[]> avgs = store.practiceAverages();
        try {
            for (JSONObject s : Questions.subjects(bank)) {
                final String id = s.getString("id");
                final String name = s.getString("name");
                int count = Questions.forExam(s, exam).size();
                double[] acc = avgs.get(name);
                body.addView(subjectCard(name, count, acc, v -> chooseMode(id, name)), ui.full(8));
            }
        } catch (JSONException e) {
            body.addView(ui.text("Subjects could not be listed.", 14, Ui.BAD));
        }

        body.addView(ui.heading("More"), ui.full(20));
        LinearLayout more = ui.row();
        more.addView(ui.outlineButton("Progress", v -> go(PROGRESS)), ui.weight(3));
        more.addView(ui.outlineButton("Settings", v -> go(SETTINGS)), ui.weight(3));
        more.addView(ui.outlineButton("About", v -> go(ABOUT)), ui.weight(3));
        body.addView(more, ui.full(8));
    }

    private View cbtCard() {
        LinearLayout card = ui.column();
        card.setBackground(ui.ripple(ui.round(Ui.BRAND, 16)));
        card.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        card.setClickable(true);
        card.setOnClickListener(v -> go(CBT));
        LinearLayout top = ui.row();
        top.addView(ui.bold("CBT Mock", 19, Ui.WHITE),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);
        card.addView(ui.text("Sit a timed computer-based test like the real UTME: Use of English plus three "
                + "subjects, 180 questions in 2 hours, with subject tabs, a question grid and a calculator. "
                + "Or take one subject in JAMB, WAEC or NECO style, at Easy, Medium, Hard or Mixed difficulty.",
                14, 0xFFDCE6FA), ui.full(6));
        TextView go = ui.bold("Start a mock  ›", 15, Ui.ACCENT);
        card.addView(go, ui.full(10));
        card.setContentDescription("CBT Mock. Sit a timed computer-based test like the real UTME, or one subject in JAMB, WAEC or NECO style.");
        return card;
    }

    private View featureCard(String icon, String title, String detail, View.OnClickListener onClick) {
        LinearLayout card = ui.column();
        card.setBackground(ui.ripple(ui.outlined(ui.card, ui.line, 16)));
        card.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(14));
        card.setClickable(true);
        card.setOnClickListener(onClick);
        LinearLayout top = ui.row();
        top.addView(ui.text(icon, 20, ui.fg));
        TextView t = ui.bold(title, 16, ui.fg);
        t.setPadding(ui.dp(8), 0, 0, 0);
        top.addView(t);
        card.addView(top);
        card.addView(ui.text(detail, 13, ui.muted), ui.full(4));
        card.setContentDescription(title + ". " + detail);
        return card;
    }

    private View subjectCard(String name, int count, double[] acc, View.OnClickListener onClick) {
        LinearLayout card = ui.row();
        card.setBackground(ui.ripple(ui.outlined(ui.card, ui.line, 16)));
        card.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        card.setClickable(true);
        card.setOnClickListener(onClick);

        TextView initial = ui.bold(name.substring(0, 1), 18, ui.link);
        initial.setGravity(Gravity.CENTER);
        initial.setBackground(ui.round(ui.dark ? 0xFF24324D : 0xFFE6EDFA, 12));
        card.addView(initial, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));

        LinearLayout texts = ui.column();
        texts.setPadding(ui.dp(14), 0, ui.dp(8), 0);
        texts.addView(ui.bold(name, 16, ui.fg));
        String sub = count + " questions";
        if (acc != null) {
            sub += String.format(Locale.US, "  ·  average %.0f%%", acc[0] / acc[1]);
        }
        texts.addView(ui.text(sub, 13, ui.muted));
        card.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(ui.bold("›", 22, ui.muted));
        card.setContentDescription(name + ", " + sub);
        return card;
    }

    private void chooseMode(final String subjectId, String name) {
        String[] items = {
                "Practice — timed test (" + store.timerMinutes() + " min, up to " + store.questionCount() + " questions), scored at the end",
                "Study — untimed, see the answer and explanation after each question",
                "Theory (WAEC/NECO) — type an answer and the app marks it"
        };
        ui.dialog()
                .setTitle(name + " · " + store.exam() + " · " + Questions.levelName(store.level()))
                .setItems(items, (d, which) -> {
                    if (which == 2) startActivity(TheoryActivity.intent(this, subjectId));
                    else startQuiz(subjectId, which == 0 ? "practice" : "study");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startQuiz(String subjectId, String mode) {
        Intent i = new Intent(this, QuizActivity.class);
        i.putExtra("subject", subjectId);
        i.putExtra("exam", store.exam());
        i.putExtra("level", store.level());
        i.putExtra("mode", mode);
        startActivity(i);
    }

    // ---------- CBT Mock setup ----------

    private void buildCbt(LinearLayout body) {
        LinearLayout tabsRow = ui.row();
        String[] labels = {"Full UTME mock", "Single subject"};
        for (int i = 0; i < 2; i++) {
            final boolean single = i == 1;
            boolean on = single == cbtSingle;
            TextView b = on ? ui.button(labels[i], Ui.BRAND, Ui.WHITE, v -> { })
                    : ui.outlineButton(labels[i], v -> {
                        cbtSingle = single;
                        render();
                    });
            b.setContentDescription(labels[i] + (on ? ", selected" : ""));
            tabsRow.addView(b, ui.weight(3));
        }
        body.addView(tabsRow, ui.full(4));

        try {
            if (cbtSingle) buildSingleCbt(body);
            else buildUtme(body);
        } catch (JSONException e) {
            body.addView(ui.text("Subjects could not be listed.", 14, ui.bad), ui.full(12));
        }

        body.addView(ui.heading("How it works"), ui.full(24));
        LinearLayout how = ui.panel();
        String[] tips = {
                "One timer runs for the whole test. When it reaches zero, your answers are submitted automatically.",
                "Switch subjects with the tabs at the top. Tap a number in the grid to jump to any question.",
                "You can change an answer any time before you submit. Unanswered questions score zero.",
                "Tap Calc for a basic calculator, like the one in the exam software. With a keyboard: A–D choose, N next, P previous, S submit.",
                "Difficulty: Mixed is like the real exam. Easy, Medium or Hard use questions at that level first; if there are not enough, the nearest level fills the rest.",
                "Each UTME subject is scored out of 100 and a full mock out of 400. WAEC and NECO objective tests show your percentage."
        };
        for (int i = 0; i < tips.length; i++) how.addView(ui.text("• " + tips[i], 14, ui.fg), ui.full(i == 0 ? 0 : 8));
        body.addView(how, ui.full(8));
        body.addView(ui.text("The questions are original practice questions in the style of JAMB, WAEC and NECO, "
                + "not official past questions. To practise with past questions you own, use Settings › Import "
                + "questions. Test lengths and times follow the usual formats; the exam bodies may change them, "
                + "and WAEC and NECO papers vary by subject.", 12, ui.muted), ui.full(12));
    }

    private void buildUtme(LinearLayout body) throws JSONException {
        JSONObject english = Questions.findSubject(bank, "english");
        int engCount = Math.min(UTME_ENGLISH, Questions.forExam(english, CbtActivity.JAMB).size());

        body.addView(ui.heading("Compulsory"), ui.full(20));
        LinearLayout p = ui.panel();
        p.addView(checkRow(english.getString("name"), "Use of English · " + engCount + " questions", true, null));
        body.addView(p, ui.full(8));

        final Set<String> chosen = new LinkedHashSet<>(Arrays.asList(store.utmeSubjects().split(",")));
        List<JSONObject> electives = new ArrayList<>();
        for (JSONObject s : Questions.subjects(bank)) {
            if (!"english".equals(s.getString("id")) && Questions.forExam(s, CbtActivity.JAMB).size() > 0) electives.add(s);
        }
        Set<String> available = new LinkedHashSet<>();
        for (JSONObject s : electives) available.add(s.getString("id"));
        chosen.retainAll(available);

        body.addView(ui.heading("Choose " + UTME_PICK + " more subjects (" + chosen.size() + "/" + UTME_PICK + ")"), ui.full(20));
        LinearLayout list = ui.panel();
        int total = engCount;
        boolean first = true;
        for (JSONObject s : electives) {
            final String id = s.getString("id");
            int n = Math.min(UTME_OTHER, Questions.forExam(s, CbtActivity.JAMB).size());
            boolean on = chosen.contains(id);
            if (on) total += n;
            if (!first) list.addView(divider());
            first = false;
            list.addView(checkRow(s.getString("name"), n + " questions", on, v -> {
                if (chosen.contains(id)) {
                    chosen.remove(id);
                } else if (chosen.size() >= UTME_PICK) {
                    Toast.makeText(this, "You can choose only " + UTME_PICK + ". Untick one first.", Toast.LENGTH_SHORT).show();
                    return;
                } else {
                    chosen.add(id);
                }
                store.setUtmeSubjects(join(chosen));
                render();
            }));
        }
        body.addView(list, ui.full(8));

        body.addView(ui.heading("Difficulty"), ui.full(20));
        LinearLayout lp = ui.panel();
        lp.addView(settingRow("Questions", levelLabel(store.cbtLevel()), v -> pickLevel(store.cbtLevel(), true)));
        body.addView(lp, ui.full(8));

        boolean ready = chosen.size() == UTME_PICK;
        String summary = ready
                ? "4 subjects · " + total + " questions · " + UTME_MINUTES / 60 + " hours · scored out of 400"
                : "Choose " + (UTME_PICK - chosen.size()) + " more to start.";
        TextView sum = ui.text(summary, 14, ready ? ui.fg : ui.muted);
        sum.setGravity(Gravity.CENTER);
        body.addView(sum, ui.full(16));
        final int engN = engCount;
        TextView start = ui.button("Start UTME mock", Ui.BRAND, Ui.WHITE, v -> {
            if (chosen.size() != UTME_PICK) {
                Toast.makeText(this, "Choose " + UTME_PICK + " subjects besides English.", Toast.LENGTH_SHORT).show();
                return;
            }
            String[] ids = new String[UTME_PICK + 1];
            int[] counts = new int[UTME_PICK + 1];
            ids[0] = "english";
            counts[0] = engN;
            int i = 1;
            for (String id : chosen) {
                ids[i] = id;
                counts[i] = UTME_OTHER;
                i++;
            }
            startActivity(CbtActivity.intent(this, CbtActivity.KIND_UTME, CbtActivity.JAMB, store.cbtLevel(),
                    ids, counts, UTME_MINUTES));
        });
        start.setAlpha(ready ? 1f : 0.5f);
        body.addView(start, ui.full(10));
    }

    private void buildSingleCbt(LinearLayout body) throws JSONException {
        JSONObject subject;
        try {
            subject = Questions.findSubject(bank, store.cbtSubject());
        } catch (JSONException e) {
            subject = Questions.findSubject(bank, "english");
        }
        final String id = subject.getString("id");
        final String exam = store.cbtExam();
        List<JSONObject> poolQs = Questions.forExam(subject, exam);
        int pool = poolQs.size();
        int count = Math.min(store.cbtCount(), pool);
        int minutes = cbtMinutes(store.cbtMinutes(), count, exam);
        String level = store.cbtLevel();

        body.addView(ui.heading("Test settings"), ui.full(20));
        LinearLayout p = ui.panel();
        p.addView(settingRow("Exam style", examStyle(exam), v -> pickCbtExam()));
        p.addView(divider());
        p.addView(settingRow("Subject", subject.getString("name") + " (" + pool + " " + exam + " questions)", v -> pickCbtSubject()));
        p.addView(divider());
        p.addView(settingRow("Questions", count + (count < store.cbtCount() ? " (all available)" : ""), v -> pickCbtCount()));
        p.addView(divider());
        p.addView(settingRow("Time", minutesLabel(store.cbtMinutes(), count, exam), v -> pickCbtMinutes(count, exam)));
        p.addView(divider());
        String lv = levelLabel(level);
        if (!Questions.MIXED.equals(level)) {
            int at = Questions.countAt(poolQs, level);
            lv += " · " + at + " at this level" + (at < count ? ", the rest from the nearest level" : "");
        }
        p.addView(settingRow("Difficulty", lv, v -> pickLevel(store.cbtLevel(), true)));
        body.addView(p, ui.full(8));
        body.addView(ui.text(formatNote(exam), 12, ui.muted), ui.full(6));

        final int n = count;
        body.addView(ui.button("Start " + examStyle(exam), Ui.BRAND, Ui.WHITE, v -> {
            if (n == 0) {
                Toast.makeText(this, "No " + exam + " questions for this subject yet.", Toast.LENGTH_SHORT).show();
                return;
            }
            startActivity(CbtActivity.intent(this, CbtActivity.KIND_CBT, exam, store.cbtLevel(),
                    new String[]{id}, new int[]{n}, minutes));
        }), ui.full(16));
    }

    private static String formatNote(String exam) {
        return "JAMB".equals(exam)
                ? "Usual JAMB format: 40 questions a subject (60 for English), about 40 seconds a question."
                : "A usual " + exam + " objective paper has about 50 questions in an hour. Real papers vary by subject and year.";
    }

    private static String examStyle(String exam) {
        return "JAMB".equals(exam) ? "JAMB CBT" : exam + " objective";
    }

    /** Seconds a question at exam pace: JAMB 180 in 120 minutes; WAEC/NECO about 50 in an hour. */
    private static int paceSeconds(String exam) {
        return "JAMB".equals(exam) ? 40 : 72;
    }

    private static int cbtMinutes(int chosen, int count, String exam) {
        return chosen > 0 ? chosen : Math.max(1, (count * paceSeconds(exam) + 59) / 60);
    }

    private static String minutesLabel(int chosen, int count, String exam) {
        return chosen > 0 ? chosen + " minutes" : exam + " pace (" + cbtMinutes(0, count, exam) + " minutes)";
    }

    private static String levelLabel(String level) {
        return Questions.MIXED.equals(level) || level == null ? "Mixed (like the real exam)" : Questions.levelName(level);
    }

    /** Difficulty picker; cbt chooses between the CBT setting and the Practice/Study setting. */
    private void pickLevel(String current, final boolean cbt) {
        String[] labels = new String[Questions.LEVELS.length];
        int sel = 0;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = levelLabel(Questions.LEVELS[i]);
            if (Questions.LEVELS[i].equals(current)) sel = i;
        }
        ui.dialog().setTitle("Difficulty")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    if (cbt) store.setCbtLevel(Questions.LEVELS[w]);
                    else store.setLevel(Questions.LEVELS[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickCbtExam() {
        String[] labels = new String[EXAMS.length];
        int sel = 0;
        for (int i = 0; i < EXAMS.length; i++) {
            labels[i] = examStyle(EXAMS[i]);
            if (EXAMS[i].equals(store.cbtExam())) sel = i;
        }
        ui.dialog().setTitle("Exam style")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    if (!EXAMS[w].equals(store.cbtExam())) {
                        store.setCbtExam(EXAMS[w]);
                        // Start from the usual paper length for this exam; the user can change it.
                        store.setCbtCount("JAMB".equals(EXAMS[w]) ? 40 : 50);
                        store.setCbtMinutes(0);
                    }
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View checkRow(String title, String detail, boolean on, View.OnClickListener onClick) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(8), 0, ui.dp(8));
        r.setMinimumHeight(ui.dp(48));
        TextView box = ui.bold(on ? "✓" : "", 14, Ui.WHITE);
        box.setGravity(Gravity.CENTER);
        box.setBackground(on ? ui.round(onClick == null ? ui.muted : Ui.BRAND, 6) : ui.outlined(ui.card, ui.muted, 6));
        r.addView(box, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
        LinearLayout texts = ui.column();
        texts.setPadding(ui.dp(14), 0, 0, 0);
        texts.addView(ui.text(title, 16, ui.fg));
        texts.addView(ui.text(detail, 13, ui.muted));
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (onClick != null) {
            r.setBackground(ui.ripple(ui.round(ui.card, 8)));
            r.setClickable(true);
            r.setOnClickListener(onClick);
            r.setContentDescription(title + ", " + detail + (on ? ", chosen" : ", not chosen"));
        } else {
            r.setContentDescription(title + ", compulsory");
        }
        return r;
    }

    private static String join(Set<String> items) {
        StringBuilder b = new StringBuilder();
        for (String s : items) {
            if (b.length() > 0) b.append(',');
            b.append(s);
        }
        return b.toString();
    }

    private void pickCbtSubject() {
        try {
            List<JSONObject> subs = Questions.subjects(bank);
            String[] labels = new String[subs.size()];
            String[] ids = new String[subs.size()];
            int sel = 0;
            for (int i = 0; i < subs.size(); i++) {
                ids[i] = subs.get(i).getString("id");
                labels[i] = subs.get(i).getString("name");
                if (ids[i].equals(store.cbtSubject())) sel = i;
            }
            ui.dialog().setTitle("Subject")
                    .setSingleChoiceItems(labels, sel, (d, w) -> {
                        store.setCbtSubject(ids[w]);
                        d.dismiss();
                        render();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (JSONException e) {
            Toast.makeText(this, "Subjects could not be listed.", Toast.LENGTH_SHORT).show();
        }
    }

    private void pickCbtCount() {
        String[] labels = new String[CBT_COUNTS.length];
        int sel = 0;
        for (int i = 0; i < CBT_COUNTS.length; i++) {
            labels[i] = CBT_COUNTS[i] + " questions";
            if (CBT_COUNTS[i] == store.cbtCount()) sel = i;
        }
        ui.dialog().setTitle("Questions")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    store.setCbtCount(CBT_COUNTS[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickCbtMinutes(int count, String exam) {
        String[] labels = new String[CBT_MINUTES.length];
        int sel = 0;
        for (int i = 0; i < CBT_MINUTES.length; i++) {
            labels[i] = minutesLabel(CBT_MINUTES[i], count, exam);
            if (CBT_MINUTES[i] == store.cbtMinutes()) sel = i;
        }
        ui.dialog().setTitle("Time")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    store.setCbtMinutes(CBT_MINUTES[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Progress ----------

    private void buildProgress(LinearLayout body) {
        JSONArray a = store.attempts();
        Map<String, double[]> avgs = store.practiceAverages();

        int subjectTests = 0, timed = 0, mocks = 0, best = -1, latest = -1;
        double sum = 0;
        for (double[] v : avgs.values()) {
            subjectTests += (int) v[1];
            sum += v[0];
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || "study".equals(o.optString("mode"))) continue;
            timed++;
            if ("utme".equals(o.optString("mode"))) {
                mocks++;
                if (latest < 0) latest = o.optInt("score");
                best = Math.max(best, o.optInt("score"));
            }
        }

        LinearLayout stats = ui.row();
        stats.addView(statTile(String.valueOf(a.length()), a.length() == 1 ? "attempt" : "attempts"), ui.weight(3));
        stats.addView(statTile(String.valueOf(timed), timed == 1 ? "timed test" : "timed tests"), ui.weight(3));
        stats.addView(statTile(subjectTests == 0 ? "–"
                : String.format(Locale.US, "%.0f%%", sum / subjectTests), "average"), ui.weight(3));
        body.addView(stats, ui.full(4));

        if (mocks > 0) {
            LinearLayout utme = ui.row();
            utme.addView(statTile(String.valueOf(mocks), mocks == 1 ? "UTME mock" : "UTME mocks"), ui.weight(3));
            utme.addView(statTile(String.valueOf(best), "best /400"), ui.weight(3));
            utme.addView(statTile(String.valueOf(latest), "latest /400"), ui.weight(3));
            body.addView(utme, ui.full(8));
        }

        if (a.length() == 0) {
            LinearLayout p = ui.panel();
            p.addView(ui.bold("No attempts yet", 16, ui.fg));
            p.addView(ui.text("Finish a practice test or a study session and your results will appear here.", 14, ui.muted), ui.full(4));
            body.addView(p, ui.full(16));
            return;
        }

        body.addView(ui.heading("Average per subject (timed tests)"), ui.full(20));
        LinearLayout avgPanel = ui.panel();
        if (avgs.isEmpty()) {
            avgPanel.addView(ui.text("Averages come from timed tests: Practice mode, the CBT Mock and full exams. Take one to see them.", 14, ui.muted));
        }
        List<String> weak = new ArrayList<>();
        boolean first = true;
        for (Map.Entry<String, double[]> en : avgs.entrySet()) {
            int avg = (int) Math.round(en.getValue()[0] / en.getValue()[1]);
            if (avg < Store.WEAK_BELOW) weak.add(en.getKey());
            LinearLayout line = ui.row();
            line.addView(ui.text(en.getKey(), 15, ui.fg),
                    new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(ui.bold(avg + "%", 15, ui.scoreColor(avg)));
            avgPanel.addView(line, ui.full(first ? 0 : 12));
            avgPanel.addView(ui.bar(avg, ui.scoreColor(avg)), ui.full(6));
            int tests = (int) en.getValue()[1];
            avgPanel.addView(ui.text(tests + (tests == 1 ? " test" : " tests"), 12, ui.muted), ui.full(2));
            first = false;
        }
        body.addView(avgPanel, ui.full(8));

        body.addView(ui.heading("Weak subjects (below " + Store.WEAK_BELOW + "%)"), ui.full(20));
        LinearLayout weakPanel = ui.panel();
        if (avgs.isEmpty()) {
            weakPanel.addView(ui.text("Take timed tests to find your weak subjects.", 14, ui.muted));
        } else if (weak.isEmpty()) {
            weakPanel.addView(ui.text("None. Every subject you have practised averages " + Store.WEAK_BELOW + "% or more.", 14, ui.good));
        } else {
            for (String w : weak) weakPanel.addView(ui.bold("• " + w, 15, ui.bad), ui.full(2));
            weakPanel.addView(ui.text("Tip: use Study mode on these subjects to read the explanations, then retake a practice test.", 13, ui.muted), ui.full(8));
        }
        body.addView(weakPanel, ui.full(8));

        body.addView(ui.heading("Recent attempts"), ui.full(20));
        LinearLayout hist = ui.panel();
        java.text.DateFormat df = DateFormat.getMediumDateFormat(this);
        int shown = Math.min(a.length(), 30);
        for (int i = 0; i < shown; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            int pct = o.optInt("percent");
            LinearLayout line = ui.row();
            LinearLayout left = ui.column();
            left.addView(ui.bold(o.optString("subject"), 15, ui.fg));
            String mode = modeLabel(o.optString("mode"));
            String lvl = o.optString("level");
            if (lvl.length() > 0 && !Questions.MIXED.equals(lvl)) mode += " · " + Questions.levelName(lvl);
            int secs = o.optInt("timeSec");
            left.addView(ui.text(String.format(Locale.US, "%s · %s · %s · %s",
                    o.optString("exam"), mode, df.format(new Date(o.optLong("at"))), Ui.clock(secs * 1000L)), 12, ui.muted));
            JSONArray secList = o.optJSONArray("sections");
            if ("utme".equals(o.optString("mode")) && secList != null) {
                StringBuilder parts = new StringBuilder();
                for (int j = 0; j < secList.length(); j++) {
                    JSONObject sct = secList.optJSONObject(j);
                    if (sct == null) continue;
                    if (parts.length() > 0) parts.append(" · ");
                    String nm = sct.optString("subject");
                    parts.append(nm.equals("English Language") ? "English" : nm).append(' ').append(sct.optInt("percent"));
                }
                left.addView(ui.text(parts.toString(), 12, ui.muted));
            }
            line.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(ui.bold(o.optInt("score") + "/" + o.optInt("total") + "  " + pct + "%", 15, ui.scoreColor(pct)));
            hist.addView(line, ui.full(i == 0 ? 0 : 12));
        }
        if (a.length() > shown) {
            hist.addView(ui.text("Showing the latest " + shown + " of " + a.length() + " attempts.", 12, ui.muted), ui.full(12));
        }
        body.addView(hist, ui.full(8));

        body.addView(ui.button("Reset progress", ui.badSoft, ui.bad, v -> confirmReset()), ui.full(24));
    }

    private static String modeLabel(String mode) {
        switch (mode) {
            case "practice": return "Practice";
            case "cbt": return "CBT";
            case "utme": return "UTME mock";
            case "exam": return "Full exam";
            default: return "Study";
        }
    }

    private View statTile(String value, String label) {
        LinearLayout t = ui.panel();
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), ui.dp(12));
        TextView v = ui.bold(value, 22, ui.fg);
        v.setGravity(Gravity.CENTER);
        t.addView(v);
        TextView l = ui.text(label, 12, ui.muted);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        return t;
    }

    private void confirmReset() {
        ui.dialog()
                .setTitle("Reset progress?")
                .setMessage("This deletes all saved attempts, averages, weak-subject data and study progress. Your settings are kept.")
                .setPositiveButton("Reset", (d, w) -> {
                    store.resetProgress();
                    Toast.makeText(this, "Progress reset", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Settings ----------

    private void buildSettings(LinearLayout body) {
        body.addView(ui.heading("Practice tests"), ui.full(4));
        LinearLayout p = ui.panel();
        p.addView(settingRow("Timer length", store.timerMinutes() + " minutes", v -> pickTimer()));
        p.addView(divider());
        p.addView(settingRow("Questions per test", String.valueOf(store.questionCount()), v -> pickCount()));
        p.addView(divider());
        p.addView(settingRow("Difficulty", levelLabel(store.level()), v -> pickLevel(store.level(), false)));
        p.addView(divider());
        LinearLayout sw = ui.row();
        sw.setPadding(0, ui.dp(8), 0, ui.dp(8));
        LinearLayout texts = ui.column();
        texts.addView(ui.text("Shuffle questions", 16, ui.fg));
        texts.addView(ui.text("Pick questions in a new random order each time", 13, ui.muted));
        sw.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch toggle = new Switch(this);
        toggle.setChecked(store.shuffle());
        toggle.setContentDescription("Shuffle questions");
        toggle.setOnCheckedChangeListener((b, on) -> store.setShuffle(on));
        sw.addView(toggle);
        sw.setOnClickListener(v -> toggle.toggle());
        p.addView(sw);
        body.addView(p, ui.full(8));

        body.addView(ui.heading("Appearance"), ui.full(20));
        LinearLayout p2 = ui.panel();
        p2.addView(settingRow("Dark mode", themeLabel(store.themeMode()), v -> pickTheme()));
        body.addView(p2, ui.full(8));

        body.addView(ui.heading("Your questions"), ui.full(20));
        LinearLayout pq = ui.panel();
        pq.addView(settingRow("Import questions", "Add questions from a JSON or text file on this phone", v -> chooseImportFile()));
        pq.addView(divider());
        pq.addView(settingRow("Save a template file", "An example file to fill in with your own questions", v -> saveTemplate()));
        int imported = Importer.count(this);
        if (imported > 0) {
            pq.addView(divider());
            pq.addView(settingRow("Remove imported questions",
                    imported + (imported == 1 ? " imported question" : " imported questions"), v -> confirmRemoveImported()));
        }
        body.addView(pq, ui.full(8));
        body.addView(ui.text("Use this to practise with past questions you own or questions from your teacher. "
                + "Imported questions stay on this phone and appear in Practice, Study and the CBT Mock.", 12, ui.muted), ui.full(6));

        body.addView(ui.heading("Data"), ui.full(20));
        LinearLayout p3 = ui.panel();
        p3.addView(settingRow("Reset progress", "Delete all saved attempts", v -> confirmReset()));
        body.addView(p3, ui.full(8));

        body.addView(ui.text("Settings are saved on this phone only.", 12, ui.muted), ui.full(16));
    }

    // ---------- Import ----------

    private void chooseImportFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker is available on this phone.", Toast.LENGTH_LONG).show();
        }
    }

    private void saveTemplate() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, "lexden-questions-template.txt");
        try {
            startActivityForResult(i, REQ_TEMPLATE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker is available on this phone.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_TEMPLATE) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("no stream");
                out.write(Importer.TEMPLATE.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Template saved. Fill it in, then choose Import questions.", Toast.LENGTH_LONG).show();
            } catch (IOException | SecurityException e) {
                Toast.makeText(this, "The template could not be saved.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_IMPORT) {
            readImport(uri);
        }
    }

    private void readImport(Uri uri) {
        String text;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("no stream");
            byte[] buf = new byte[Importer.MAX_BYTES + 1];
            int len = 0, n;
            while (len < buf.length && (n = in.read(buf, len, buf.length - len)) != -1) len += n;
            if (len > Importer.MAX_BYTES) {
                Toast.makeText(this, "That file is too large (over 2 MB).", Toast.LENGTH_LONG).show();
                return;
            }
            text = new String(buf, 0, len, StandardCharsets.UTF_8);
        } catch (IOException | SecurityException e) {
            Toast.makeText(this, "That file could not be opened.", Toast.LENGTH_LONG).show();
            return;
        }
        final Importer.Parsed parsed;
        try {
            parsed = Importer.parse(text, Questions.builtIn(this));
        } catch (IOException | JSONException e) {
            Toast.makeText(this, "The question bank could not be loaded.", Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder problems = new StringBuilder();
        int shown = Math.min(parsed.problems.size(), 6);
        for (int i = 0; i < shown; i++) problems.append("\n• ").append(parsed.problems.get(i));
        if (parsed.problems.size() > shown) problems.append("\n• …and ").append(parsed.problems.size() - shown).append(" more");

        if (parsed.count == 0) {
            ui.dialog().setTitle("No questions found")
                    .setMessage("Lexden Prep could not find any complete questions in that file. "
                            + "Save the template file from Settings to see the format."
                            + (problems.length() > 0 ? "\n" + problems : ""))
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        String msg = "Found " + parsed.count + (parsed.count == 1 ? " question" : " questions") + ": " + parsed.summary() + "."
                + (problems.length() > 0 ? "\n\nSkipped " + parsed.problems.size() + ":" + problems : "")
                + "\n\nOnly import questions you are allowed to use. Lexden Digital has not checked their answers.";
        ui.dialog().setTitle("Import questions?")
                .setMessage(msg)
                .setPositiveButton("Import", (d, w) -> {
                    try {
                        int added = Importer.save(this, parsed);
                        Questions.invalidate();
                        bank = Questions.load(this);
                        Toast.makeText(this, added + (added == 1 ? " question imported" : " questions imported"), Toast.LENGTH_LONG).show();
                    } catch (IOException | JSONException e) {
                        Toast.makeText(this, "The questions could not be saved.", Toast.LENGTH_LONG).show();
                    }
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRemoveImported() {
        ui.dialog().setTitle("Remove imported questions?")
                .setMessage("This deletes every question you imported from this phone. The built-in questions and your progress are kept.")
                .setPositiveButton("Remove", (d, w) -> {
                    boolean ok = Importer.clear(this);
                    Questions.invalidate();
                    try {
                        bank = Questions.load(this);
                    } catch (IOException | JSONException e) {
                        finish();
                        return;
                    }
                    Toast.makeText(this, ok ? "Imported questions removed" : "They could not be removed.", Toast.LENGTH_SHORT).show();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View settingRow(String title, String value, View.OnClickListener onClick) {
        LinearLayout r = ui.row();
        r.setPadding(0, ui.dp(8), 0, ui.dp(8));
        r.setMinimumHeight(ui.dp(48));
        r.setBackground(ui.ripple(ui.round(ui.card, 8)));
        r.setClickable(true);
        r.setOnClickListener(onClick);
        LinearLayout texts = ui.column();
        texts.addView(ui.text(title, 16, ui.fg));
        texts.addView(ui.text(value, 13, ui.link));
        r.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(ui.bold("›", 22, ui.muted));
        return r;
    }

    private View divider() {
        View d = new View(this);
        d.setBackgroundColor(ui.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, ui.dp(1)));
        lp.topMargin = ui.dp(4);
        lp.bottomMargin = ui.dp(4);
        d.setLayoutParams(lp);
        return d;
    }

    private void pickTimer() {
        int[] opts = Store.TIMER_OPTIONS;
        String[] labels = new String[opts.length];
        int sel = 0;
        for (int i = 0; i < opts.length; i++) {
            labels[i] = opts[i] + " minutes";
            if (opts[i] == store.timerMinutes()) sel = i;
        }
        ui.dialog().setTitle("Timer length")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    store.setTimerMinutes(opts[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickCount() {
        int[] opts = Store.COUNT_OPTIONS;
        String[] labels = new String[opts.length];
        int sel = 0;
        for (int i = 0; i < opts.length; i++) {
            labels[i] = opts[i] + " questions";
            if (opts[i] == store.questionCount()) sel = i;
        }
        ui.dialog().setTitle("Questions per test")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    store.setQuestionCount(opts[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static String themeLabel(int mode) {
        if (mode == Store.THEME_DARK) return "On";
        if (mode == Store.THEME_LIGHT) return "Off";
        return "Follow system";
    }

    private void pickTheme() {
        String[] labels = {"Follow system", "Off (light)", "On (dark)"};
        int[] modes = {Store.THEME_SYSTEM, Store.THEME_LIGHT, Store.THEME_DARK};
        int sel = 0;
        for (int i = 0; i < modes.length; i++) if (modes[i] == store.themeMode()) sel = i;
        ui.dialog().setTitle("Dark mode")
                .setSingleChoiceItems(labels, sel, (d, w) -> {
                    store.setThemeMode(modes[w]);
                    d.dismiss();
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- About ----------

    private void buildAbout(LinearLayout body) {
        String version = "1.0.0";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            // keep the default version string
        }
        LinearLayout p = ui.panel();
        p.setGravity(Gravity.CENTER_HORIZONTAL);
        p.addView(ui.badge(72));
        TextView name = ui.bold("Lexden Prep", 22, ui.fg);
        name.setGravity(Gravity.CENTER);
        p.addView(name, ui.full(12));
        TextView ver = ui.text("Version " + version, 14, ui.muted);
        ver.setGravity(Gravity.CENTER);
        p.addView(ver, ui.full(2));
        TextView by = ui.bold("by Lexden Digital", 15, ui.link);
        by.setGravity(Gravity.CENTER);
        p.addView(by, ui.full(8));
        body.addView(p, ui.full(4));

        int total = 0;
        int subjects = 0;
        int imported = Importer.count(this);
        try {
            JSONObject builtIn = Questions.builtIn(this);
            total = Questions.total(builtIn);
            subjects = Questions.subjects(builtIn).size();
        } catch (IOException | JSONException e) {
            // counts stay at zero
        }

        LinearLayout note = ui.panel();
        note.addView(ui.bold("About the questions", 16, ui.fg));
        note.addView(ui.text("All " + total + " built-in questions in " + subjects + " subjects are original practice "
                + "material written for this app in the style of JAMB, WAEC and NECO questions, based on the Nigerian "
                + "secondary school syllabus. They are NOT official past questions, and this app is not affiliated "
                + "with or endorsed by JAMB, WAEC or NECO.", 14, ui.muted), ui.full(6));
        note.addView(ui.text("Full WAEC/NECO exams follow the papers, sections, times and marks in published copies of the WAEC syllabuses. "
                + "Typed answers are marked on this phone by rules, against marking schemes written for this app. The result is a guide, "
                + "not an official mark, and essay marks are estimates.", 14, ui.muted), ui.full(8));
        note.addView(ui.text("Spelling uses the SCOWL word lists, copyright 2000–2011 Kevin Atkinson.", 13, ui.muted), ui.full(8));
        note.addView(ui.text("The UTME mock follows the usual layout: Use of English (60 questions) and three other "
                + "subjects (40 each) in 2 hours, each subject scored out of 100. WAEC and NECO objective tests use "
                + "about 50 questions in an hour; real papers vary by subject. Every question is rated Easy, Medium "
                + "or Hard, so you can choose a difficulty.", 14, ui.muted), ui.full(8));
        if (imported > 0) {
            note.addView(ui.text("You have also imported " + imported + (imported == 1 ? " question" : " questions")
                    + " of your own. Lexden Digital has not checked them.", 14, ui.muted), ui.full(8));
        }
        body.addView(note, ui.full(12));

        LinearLayout privacy = ui.panel();
        privacy.addView(ui.bold("Offline and private", 16, ui.fg));
        privacy.addView(ui.text("Lexden Prep works with no internet connection. It has no ads, no accounts and no "
                + "tracking, and it does not request internet access. Your scores and settings stay on this phone.", 14, ui.muted), ui.full(6));
        body.addView(privacy, ui.full(12));

        TextView copy = ui.text("© 2026 Lexden Digital", 12, ui.muted);
        copy.setGravity(Gravity.CENTER);
        body.addView(copy, ui.full(20));
    }
}
