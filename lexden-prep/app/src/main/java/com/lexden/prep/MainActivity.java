package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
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
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Home, Progress, Settings and About screens. */
public class MainActivity extends Activity {
    static final String[] EXAMS = {"JAMB", "WAEC", "NECO"};
    private static final int HOME = 0, PROGRESS = 1, SETTINGS = 2, ABOUT = 3;

    private Store store;
    private JSONObject bank;
    private Ui ui;
    private int screen = HOME;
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
        if (state != null) screen = state.getInt("screen", HOME);
        // The first render happens in onResume.
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("screen", screen);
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
        String exam = store.exam();
        body.addView(ui.heading("Exam"), ui.full(4));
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
                "Study — untimed, see the answer and explanation after each question"
        };
        ui.dialog()
                .setTitle(name + " · " + store.exam())
                .setItems(items, (d, which) -> startQuiz(subjectId, which == 0 ? "practice" : "study"))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startQuiz(String subjectId, String mode) {
        Intent i = new Intent(this, QuizActivity.class);
        i.putExtra("subject", subjectId);
        i.putExtra("exam", store.exam());
        i.putExtra("mode", mode);
        startActivity(i);
    }

    // ---------- Progress ----------

    private void buildProgress(LinearLayout body) {
        JSONArray a = store.attempts();
        Map<String, double[]> avgs = store.practiceAverages();

        int practiceCount = 0;
        double sum = 0;
        for (double[] v : avgs.values()) {
            practiceCount += (int) v[1];
            sum += v[0];
        }

        LinearLayout stats = ui.row();
        stats.addView(statTile(String.valueOf(a.length()), a.length() == 1 ? "attempt" : "attempts"), ui.weight(3));
        stats.addView(statTile(String.valueOf(practiceCount), practiceCount == 1 ? "practice test" : "practice tests"), ui.weight(3));
        stats.addView(statTile(practiceCount == 0 ? "–"
                : String.format(Locale.US, "%.0f%%", sum / practiceCount), "average"), ui.weight(3));
        body.addView(stats, ui.full(4));

        if (a.length() == 0) {
            LinearLayout p = ui.panel();
            p.addView(ui.bold("No attempts yet", 16, ui.fg));
            p.addView(ui.text("Finish a practice test or a study session and your results will appear here.", 14, ui.muted), ui.full(4));
            body.addView(p, ui.full(16));
            return;
        }

        body.addView(ui.heading("Average per subject (practice)"), ui.full(20));
        LinearLayout avgPanel = ui.panel();
        if (avgs.isEmpty()) {
            avgPanel.addView(ui.text("Averages come from Practice mode. Take a timed test to see them.", 14, ui.muted));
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
            weakPanel.addView(ui.text("Take practice tests to find your weak subjects.", 14, ui.muted));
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
            String mode = "practice".equals(o.optString("mode")) ? "Practice" : "Study";
            int secs = o.optInt("timeSec");
            left.addView(ui.text(String.format(Locale.US, "%s · %s · %s · %d:%02d",
                    o.optString("exam"), mode, df.format(new Date(o.optLong("at"))), secs / 60, secs % 60), 12, ui.muted));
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
                .setMessage("This deletes all saved attempts, averages and weak-subject data. Your settings are kept.")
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

        body.addView(ui.heading("Data"), ui.full(20));
        LinearLayout p3 = ui.panel();
        p3.addView(settingRow("Reset progress", "Delete all saved attempts", v -> confirmReset()));
        body.addView(p3, ui.full(8));

        body.addView(ui.text("Settings are saved on this phone only.", 12, ui.muted), ui.full(16));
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
        try {
            total = Questions.total(bank);
            subjects = Questions.subjects(bank).size();
        } catch (JSONException e) {
            // counts stay at zero
        }

        LinearLayout note = ui.panel();
        note.addView(ui.bold("About the questions", 16, ui.fg));
        note.addView(ui.text("All " + total + " questions in " + subjects + " subjects are original practice material "
                + "written for this app, based on the Nigerian secondary school syllabus. They are NOT official past "
                + "questions, and this app is not affiliated with or endorsed by JAMB, WAEC or NECO.", 14, ui.muted), ui.full(6));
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
