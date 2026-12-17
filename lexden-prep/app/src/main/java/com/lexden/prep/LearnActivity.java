package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.util.List;

/** Study hub: subjects, the lessons in a subject with progress and review dates, and the labs. */
public class LearnActivity extends Activity {
    private static final String[][] COMING = {
            {"Biology", "Cells, nutrition, transport, genetics, ecology"},
            {"Mathematics", "Number, algebra, geometry, trigonometry, statistics, calculus"},
            {"English Language", "Comprehension, summary, lexis, structure, oral English, essays"},
            {"Agricultural Science", "Soil, crops, farm tools, pests, agricultural economics"},
            {"Animal Husbandry", "Livestock breeds, housing, feeding, health and products"},
            {"Geography", "Map reading, physical and human geography, Nigeria and Africa"},
            {"Civic Education", "Values, citizenship, rights, the constitution, democracy"},
            {"Computer Science", "Hardware, software, data, networks, programming basics"},
            {"Data Processing", "Files, databases, spreadsheets, word processing, ICT"}
    };
    static final String[][] LABS = {
            {"chem-bench", "Chemistry bench (free play)", "Mix real reagents, heat, test gases and do flame tests. See the colours, precipitates and equations."},
            {"chem-qa", "Salt analysis practical", "An unknown salt, like the WAEC/NECO practical. Test it, record observations and identify the ions."},
            {"titration", "Titration practical", "Burette, pipette and indicator. Find the end point, record titres and calculate the concentration."},
            {"circuit", "Electric circuits", "Cells, bulbs and resistors in series or parallel with an ammeter, voltmeter and fuse. Ohm's law practical."},
            {"pendulum", "Simple pendulum practical", "Time the oscillations yourself, record a table, plot T² against l and find g."},
            {"generator", "Generating electricity", "Spin a coil in a magnetic field. Change the speed, turns and field and watch the e.m.f. and the bulb."}
    };

    private Store store;
    private Ui ui;
    private String subjectId; // null: hub
    private boolean labs;
    private ScrollView scroll;

    static Intent intent(Activity from, boolean labs) {
        Intent i = new Intent(from, LearnActivity.class);
        i.putExtra("labs", labs);
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        labs = getIntent().getBooleanExtra("labs", false);
        if (state != null) {
            subjectId = state.getString("subject");
            labs = state.getBoolean("labs", labs);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        render(); // progress may have changed in a lesson
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("subject", subjectId);
        out.putBoolean("labs", labs);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        render();
    }

    @Override
    public void onBackPressed() {
        if (subjectId != null) {
            subjectId = null;
            render(0);
        } else {
            super.onBackPressed();
        }
    }

    private void render() {
        render(scroll == null ? 0 : scroll.getScrollY());
    }

    private void render(int y) {
        ui = new Ui(this, store);
        ui.styleWindow(this);
        JSONObject root;
        try {
            root = Lessons.load(this);
        } catch (Exception e) {
            Toast.makeText(this, "The study notes could not be loaded.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(28));
        JSONObject subject = subjectId == null ? null : Lessons.subject(root, subjectId);
        if (labs) {
            page.addView(ui.topBar("Virtual lab", "Free play and exam practicals", v -> finish()));
            buildLabs(body);
        } else if (subject != null) {
            page.addView(ui.topBar(subject.optString("name"), "Study notes", v -> onBackPressed()));
            buildSubject(body, subject);
        } else {
            page.addView(ui.topBar("Study", "Learn each topic, then test yourself", v -> finish()));
            buildHub(body, root);
        }
        page.addView(body);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.bg);
        scroll.addView(page);
        setContentView(scroll);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void buildHub(LinearLayout body, JSONObject root) {
        JSONObject progress = store.lessonProgress();
        long now = System.currentTimeMillis();

        // Lessons due for review first: short, spaced reviews beat one long re-read.
        LinearLayout due = ui.panel();
        int dueCount = 0;
        for (JSONObject s : Lessons.subjects(root)) {
            for (JSONObject t : Lessons.topics(s)) {
                if (Lessons.reviewDue(progress.optJSONObject(t.optString("id")), now)) {
                    final String sid = s.optString("id"), lid = t.optString("id");
                    if (dueCount > 0) due.addView(ui.divider());
                    due.addView(ui.navRow(t.optString("title"), s.optString("name") + " · review due", ui.amber(),
                            v -> startActivity(LessonActivity.intent(this, sid, lid))));
                    dueCount++;
                }
            }
        }
        if (dueCount > 0) {
            body.addView(ui.heading("Review today (" + dueCount + ")"), ui.full(4));
            body.addView(due, ui.full(8));
        }

        body.addView(ui.heading("Subjects"), ui.full(dueCount > 0 ? 20 : 4));
        for (JSONObject s : Lessons.subjects(root)) {
            List<JSONObject> topics = Lessons.topics(s);
            int learned = 0;
            for (JSONObject t : topics) if (progress.has(t.optString("id"))) learned++;
            final String sid = s.optString("id");
            LinearLayout card = ui.panel();
            card.setBackground(ui.ripple(ui.outlined(ui.card, ui.line, 16)));
            card.setClickable(true);
            card.setOnClickListener(v -> {
                subjectId = sid;
                render(0);
            });
            card.addView(ui.bold(s.optString("name"), 18, ui.fg));
            card.addView(ui.text(topics.size() + " lessons · " + learned + " learned", 13, ui.muted), ui.full(2));
            card.addView(ui.bar(topics.isEmpty() ? 0 : learned * 100 / topics.size(), ui.good), ui.full(8));
            card.setContentDescription(s.optString("name") + ", " + topics.size() + " lessons, " + learned + " learned");
            body.addView(card, ui.full(8));
        }

        body.addView(ui.heading("Practicals"), ui.full(20));
        LinearLayout lab = ui.panel();
        lab.addView(ui.navRow("Virtual lab", "Chemistry bench, salt analysis, titration, circuits, pendulum, generator",
                ui.link, v -> startActivity(intent(this, true))));
        body.addView(lab, ui.full(8));

        body.addView(ui.heading("Coming next"), ui.full(20));
        LinearLayout soon = ui.panel();
        for (int i = 0; i < COMING.length; i++) {
            if (i > 0) soon.addView(ui.divider());
            soon.addView(ui.text(COMING[i][0], 15, ui.fg));
            soon.addView(ui.text(COMING[i][1], 12, ui.muted));
        }
        body.addView(soon, ui.full(8));

        body.addView(ui.text("How the lessons work: each one starts with the big idea and an everyday picture, then "
                + "explains step by step with worked examples. Quick checks test you straight away, and the app "
                + "brings a lesson back for review the next day if you missed a check, or a week later if you got "
                + "them all right. Short, spaced reviews like this help you remember far longer than re-reading.",
                13, ui.muted), ui.full(16));
    }

    private void buildSubject(LinearLayout body, JSONObject subject) {
        JSONObject progress = store.lessonProgress();
        long now = System.currentTimeMillis();
        List<JSONObject> topics = Lessons.topics(subject);
        int learned = 0;
        for (JSONObject t : topics) if (progress.has(t.optString("id"))) learned++;
        body.addView(ui.text(learned + " of " + topics.size() + " lessons learned", 14, ui.muted), ui.full(4));
        body.addView(ui.bar(topics.isEmpty() ? 0 : learned * 100 / topics.size(), ui.good), ui.full(6));

        LinearLayout list = ui.panel();
        for (int i = 0; i < topics.size(); i++) {
            JSONObject t = topics.get(i);
            final String lid = t.optString("id");
            JSONObject p = progress.optJSONObject(lid);
            String status;
            int color;
            if (p == null) {
                status = t.optString("level") + " · not started";
                color = ui.muted;
            } else if (Lessons.reviewDue(p, now)) {
                status = "Review due · last score " + p.optInt("s") + "/" + p.optInt("n");
                color = ui.amber();
            } else {
                status = "Learned ✓ · " + p.optInt("s") + "/" + p.optInt("n");
                color = ui.good;
            }
            if (i > 0) list.addView(ui.divider());
            list.addView(ui.navRow((i + 1) + ". " + t.optString("title"), status, color,
                    v -> startActivity(LessonActivity.intent(this, subject.optString("id"), lid))));
        }
        body.addView(list, ui.full(12));

        final String sid = subject.optString("id");
        body.addView(ui.heading("Exam practice"), ui.full(20));
        LinearLayout more = ui.panel();
        more.addView(ui.navRow("Theory questions (WAEC/NECO)", "Written answers with marking schemes", ui.link,
                v -> startActivity(TheoryActivity.intent(this, sid))));
        more.addView(ui.divider());
        more.addView(ui.navRow("Virtual lab", "Practicals for this subject", ui.link, v -> startActivity(intent(this, true))));
        body.addView(more, ui.full(8));
    }

    private void buildLabs(LinearLayout body) {
        body.addView(ui.text("Everything here is a simulation built from real chemistry and physics: the colours, "
                + "precipitates, gases, readings and graphs follow the same rules as a school laboratory.", 13, ui.muted), ui.full(4));
        String[] groups = {"Chemistry", "Physics"};
        int[][] items = {{0, 1, 2}, {3, 4, 5}};
        for (int g = 0; g < groups.length; g++) {
            body.addView(ui.heading(groups[g]), ui.full(20));
            LinearLayout p = ui.panel();
            for (int k = 0; k < items[g].length; k++) {
                final String[] lab = LABS[items[g][k]];
                if (k > 0) p.addView(ui.divider());
                p.addView(ui.navRow(lab[1], lab[2], ui.muted, v -> startActivity(LabActivity.intent(this, lab[0]))));
            }
            body.addView(p, ui.full(8));
        }
        TextView note = ui.text("Biology (microscope and specimens) and Geography (maps) labs are coming next.", 13, ui.muted);
        body.addView(note, ui.full(16));
    }
}
