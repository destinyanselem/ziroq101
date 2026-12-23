package com.lexden.prep;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The virtual laboratory. Chemistry: a free bench with a real reaction engine, the salt-analysis
 * practical and titration. Physics: circuits, the simple pendulum and an a.c./d.c. generator.
 */
public class LabActivity extends Activity {
    private Store store;
    private Ui ui;
    private String lab;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private ScrollView scroll;

    static Intent intent(Activity from, String lab) {
        Intent i = new Intent(from, LabActivity.class);
        i.putExtra("lab", lab);
        return i;
    }

    static String title(String lab) {
        for (String[] l : LearnActivity.LABS) if (l[0].equals(lab)) return l[1];
        return "Virtual lab";
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(this);
        lab = getIntent().getStringExtra("lab");
        if (lab == null) lab = "chem-bench";
        if (state != null) unknown = state.getInt("unknown", -1);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("unknown", unknown);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        render();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void render() {
        handler.removeCallbacksAndMessages(null);
        flowing = false;
        watchRunning = false;
        ui = new Ui(this, store);
        ui.styleWindow(this);
        switch (lab) {
            case "chem-bench":
            case "chem-qa":
                renderChem();
                break;
            case "titration":
                renderTitration();
                break;
            case "circuit":
                renderCircuit();
                break;
            case "pendulum":
                renderPendulum();
                break;
            case "generator":
                renderGenerator();
                break;
            default:
                Toast.makeText(this, "This lab is not ready yet.", Toast.LENGTH_SHORT).show();
                finish();
        }
    }

    /** Page with a top bar, an optional fixed header and a scrolling body. */
    private LinearLayout frame(String subtitle, View fixed) {
        LinearLayout page = ui.column();
        page.setBackgroundColor(ui.bg);
        page.addView(ui.topBar(title(lab), subtitle, v -> finish()));
        if (fixed != null) page.addView(fixed);
        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(28));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);
        return body;
    }

    private TextView chip(String label, boolean on, View.OnClickListener click) {
        TextView t = ui.bold(label, 13, on ? (ui.dark ? Ui.WHITE : Ui.BRAND) : ui.fg);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setMinHeight(ui.dp(40));
        t.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        t.setBackground(ui.ripple(ui.outlined(on ? ui.chosen : ui.card, on ? ui.link : ui.line, 20)));
        t.setClickable(true);
        t.setOnClickListener(click);
        return t;
    }

    private View chips(String[] labels, int selected, Pick pick) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = ui.row();
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = ui.dp(8);
            r.addView(chip(labels[i], i == selected, v -> pick.on(k)), lp);
        }
        hs.addView(r);
        return hs;
    }

    interface Pick {
        void on(int index);
    }

    private LinearLayout buttonRow(TextView... buttons) {
        LinearLayout r = ui.row();
        for (int i = 0; i < buttons.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lp.leftMargin = ui.dp(8);
            r.addView(buttons[i], lp);
        }
        return r;
    }

    private TextView small(String label, View.OnClickListener click) {
        TextView b = ui.outlineButton(label, click);
        b.setTextSize(14);
        b.setPadding(ui.dp(6), ui.dp(8), ui.dp(6), ui.dp(8));
        return b;
    }

    private TextView primary(String label, View.OnClickListener click) {
        return ui.button(label, Ui.BRAND, Ui.WHITE, click);
    }

    private LinearLayout aim(String aim, String learn) {
        LinearLayout p = ui.panel();
        p.addView(ui.bold("Aim", 13, ui.link));
        p.addView(ui.text(aim, 15, ui.fg), ui.full(2));
        if (learn != null) {
            p.addView(ui.bold("What it teaches", 13, ui.link), ui.full(10));
            p.addView(ui.text(learn, 15, ui.fg), ui.full(2));
        }
        return p;
    }

    private static String f3(double v) {
        return String.format(Locale.US, "%.3f", v);
    }

    private static String f2(double v) {
        return String.format(Locale.US, "%.2f", v);
    }

    // =================================================================== chemistry

    private ChemEngine chem;
    private LabViews.TubeView tube;
    private LinearLayout latestBox, logBox;
    private boolean excess;
    private int unknown = -1;
    private String verdict;

    private void renderChem() {
        boolean qa = "chem-qa".equals(lab);
        if (chem == null) chem = new ChemEngine();
        if (qa && unknown < 0) unknown = random.nextInt(ChemEngine.SALTS.length);

        LinearLayout head = ui.row();
        head.setGravity(Gravity.TOP);
        head.setPadding(ui.dp(8), ui.dp(8), ui.dp(12), ui.dp(8));
        head.setBackgroundColor(ui.card);
        tube = new LabViews.TubeView(this);
        tube.theme(ui);
        tube.chem = chem;
        tube.setContentDescription("Test tube");
        head.addView(tube, new LinearLayout.LayoutParams(ui.dp(120), ui.dp(230)));
        latestBox = ui.column();
        ScrollView ls = new ScrollView(this);
        ls.addView(latestBox);
        head.addView(ls, new LinearLayout.LayoutParams(0, ui.dp(230), 1f));
        LinearLayout body = frame(qa ? "Unknown salt X · WAEC/NECO practical" : "Free play · real reactions", head);

        if (qa) {
            body.addView(aim("Identify the cation and the anion in salt X.",
                    "Take a fresh portion of X for each test. Add NaOH(aq) then NH₃(aq) — a few drops, then in excess. "
                            + "Warm with NaOH to test for NH₄⁺. Do a flame test. For anions: dilute HNO₃ + AgNO₃ (Cl⁻, I⁻), "
                            + "dilute HCl + BaCl₂ (SO₄²⁻), dilute acid alone (CO₃²⁻ fizzes) and copper + H₂SO₄ (NO₃⁻ gives brown fumes)."));
            body.addView(buttonRow(primary("New tube of X", v -> {
                chem.empty();
                String[] s = ChemEngine.SALTS[unknown];
                chem.addSample("salt X solution", s[1], s[2]);
                chemChanged(true);
            }), small("Identify X", v -> identify())), ui.full(12));
            if (verdict != null) {
                LinearLayout p = ui.panel();
                p.addView(ui.text(verdict, 15, ui.fg));
                p.addView(small("Try another unknown salt", v -> {
                    unknown = random.nextInt(ChemEngine.SALTS.length);
                    verdict = null;
                    chem = new ChemEngine();
                    render();
                }), ui.full(10));
                body.addView(p, ui.full(12));
            }
        } else {
            body.addView(ui.text("Pick reagents from the shelf below. Liquids go in a few drops at a time unless you switch to excess. "
                    + "Solids go in as a small amount. Then heat, shake or test any gas.", 14, ui.muted));
        }

        body.addView(ui.heading("Apparatus"), ui.full(14));
        body.addView(buttonRow(small("🔥 Heat", v -> {
            chem.heat();
            chemChanged(true);
        }), small("Shake", v -> {
            chem.shake();
            chemChanged(false);
        }), small("Test gas", v -> gasTest())), ui.full(8));
        body.addView(buttonRow(small("Flame test", v -> {
            chem.flameTest();
            chemChanged(false);
        }), small("Empty tube", v -> {
            chem.empty();
            latestBox.removeAllViews();
            latestBox.addView(ui.text("Clean tube. Add something from the shelf.", 14, ui.muted));
            tube.invalidate();
        })), ui.full(8));

        body.addView(ui.heading("Amount of each liquid"), ui.full(16));
        body.addView(chips(new String[]{"A few drops", "In excess"}, excess ? 1 : 0, k -> {
            excess = k == 1;
            int y = scroll.getScrollY();
            render();
            scroll.post(() -> scroll.scrollTo(0, y));
        }), ui.full(8));

        String group = null;
        LinearLayout shelfRow = null;
        for (ChemEngine.Reagent r : ChemEngine.REAGENTS) {
            if (qa && (r.group.equals("Salt solutions") || (r.group.equals("Solids") && !r.id.equals("cu")))) continue;
            if (!r.group.equals(group)) {
                group = r.group;
                body.addView(ui.heading(group), ui.full(14));
                shelfRow = ui.column();
                body.addView(shelfRow, ui.full(6));
            }
            final String id = r.id;
            LinearLayout row = ui.navRow(r.name, r.solid ? "solid" : (excess ? "in excess" : "a few drops"), ui.muted, v -> {
                chem.add(id, excess);
                chemChanged(true);
            });
            row.setPadding(ui.dp(12), ui.dp(4), ui.dp(8), ui.dp(4));
            row.setBackground(ui.ripple(ui.outlined(ui.card, ui.line, 10)));
            shelfRow.addView(row, ui.full(6));
        }

        body.addView(ui.heading("Notebook (latest first)"), ui.full(20));
        logBox = ui.column();
        body.addView(logBox, ui.full(6));
        refreshChem();
    }

    private void chemChanged(boolean bubbles) {
        if (bubbles && chem.fizzing) tube.bubble();
        tube.invalidate();
        refreshChem();
    }

    private void refreshChem() {
        latestBox.removeAllViews();
        if (chem.log.isEmpty()) {
            latestBox.addView(ui.bold("Ready", 15, ui.fg));
            latestBox.addView(ui.text("chem-qa".equals(lab)
                    ? "Tap “New tube of X”, then add test reagents from the shelf."
                    : "Add something from the shelf below to start.", 14, ui.muted), ui.full(4));
        } else {
            ChemEngine.Entry e = chem.log.get(chem.log.size() - 1);
            latestBox.addView(ui.bold(e.action, 13, ui.muted));
            for (String s : e.seen) latestBox.addView(ui.text("👁 " + s, 14, ui.fg), ui.full(4));
            for (String s : e.means) latestBox.addView(ui.text("💡 " + s, 13, ui.link), ui.full(4));
        }
        logBox.removeAllViews();
        if (chem.log.isEmpty()) {
            logBox.addView(ui.text("Your observations, inferences and equations will be written here.", 14, ui.muted));
            return;
        }
        int shown = 0;
        for (int i = chem.log.size() - 1; i >= 0 && shown < 40; i--, shown++) {
            ChemEngine.Entry e = chem.log.get(i);
            LinearLayout p = ui.panel();
            p.addView(ui.bold((i + 1) + ". " + e.action, 14, ui.fg));
            p.addView(ui.bold("Observation", 12, ui.amber()), ui.full(6));
            for (String s : e.seen) p.addView(ui.text(s, 14, ui.fg), ui.full(2));
            if (!e.means.isEmpty()) {
                p.addView(ui.bold("Inference", 12, ui.good), ui.full(6));
                for (String s : e.means) p.addView(ui.text(s, 14, ui.fg), ui.full(2));
            }
            if (!e.equations.isEmpty()) {
                p.addView(ui.bold("Equation", 12, ui.link), ui.full(6));
                for (String s : e.equations) {
                    TextView t = ui.text(s, 14, ui.fg);
                    t.setTypeface(Typeface.MONOSPACE);
                    p.addView(t, ui.full(2));
                }
            }
            logBox.addView(p, ui.full(8));
        }
    }

    private void gasTest() {
        ui.dialog().setTitle("Test the gas with…").setItems(ChemEngine.GAS_TESTS, (d, which) -> {
            chem.testGas(ChemEngine.GAS_TESTS[which]);
            chemChanged(false);
        }).setNegativeButton("Cancel", null).show();
    }

    private void identify() {
        final int[] pick = {-1, -1};
        ui.dialog().setTitle("The cation in X is…").setSingleChoiceItems(ChemEngine.CATIONS, -1, (d, which) -> {
            pick[0] = which;
            d.dismiss();
            ui.dialog().setTitle("The anion in X is…").setSingleChoiceItems(ChemEngine.ANIONS, -1, (d2, w2) -> {
                pick[1] = w2;
                d2.dismiss();
                String[] s = ChemEngine.SALTS[unknown];
                boolean c = ChemEngine.CATIONS[pick[0]].equals(s[3]);
                boolean a = ChemEngine.ANIONS[pick[1]].equals(s[4]);
                verdict = (c && a ? "✓ Both correct! " : c || a ? "Half right. " : "Not this time. ")
                        + "X is " + s[0] + ": cation " + s[3] + (c ? " ✓" : " (you said " + ChemEngine.CATIONS[pick[0]] + ")")
                        + ", anion " + s[4] + (a ? " ✓" : " (you said " + ChemEngine.ANIONS[pick[1]] + ")") + ".\n\n"
                        + hint(s[3]) + "\n" + hint(s[4]);
                int y = scroll.getScrollY();
                render();
                scroll.post(() -> scroll.scrollTo(0, y));
            }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    private static String hint(String ion) {
        switch (ion) {
            case "Cu²⁺": return "Cu²⁺: blue solution; blue precipitate with NaOH, insoluble in excess; deep blue solution with excess NH₃.";
            case "Fe²⁺": return "Fe²⁺: dirty-green precipitate with NaOH and NH₃, insoluble in excess; decolourises acidified KMnO₄.";
            case "Fe³⁺": return "Fe³⁺: reddish-brown precipitate with NaOH and NH₃, insoluble in excess.";
            case "Zn²⁺": return "Zn²⁺: white precipitate soluble in excess NaOH AND in excess NH₃ — the only common one that does both.";
            case "Al³⁺": return "Al³⁺: white precipitate soluble in excess NaOH but insoluble in excess NH₃; no precipitate with KI or HCl.";
            case "Pb²⁺": return "Pb²⁺: like Al³⁺ with NaOH/NH₃, but gives a yellow precipitate with KI and a white one with dilute HCl that dissolves on warming.";
            case "Ca²⁺": return "Ca²⁺: white precipitate with NaOH (insoluble in excess), none with NH₃; brick-red flame.";
            case "NH₄⁺": return "NH₄⁺: no precipitate; warming with NaOH gives NH₃, which turns damp red litmus blue and fumes with HCl.";
            case "Na⁺": return "Na⁺: no precipitate with NaOH or NH₃; golden-yellow flame.";
            case "K⁺": return "K⁺: no precipitate; lilac flame.";
            case "Cl⁻": return "Cl⁻: white precipitate with HNO₃ + AgNO₃, soluble in excess NH₃.";
            case "I⁻": return "I⁻: yellow precipitate with AgNO₃ (insoluble in NH₃); yellow PbI₂ with Pb²⁺; brown iodine with KMnO₄.";
            case "SO₄²⁻": return "SO₄²⁻: white precipitate with BaCl₂ that does not dissolve in dilute HCl.";
            case "CO₃²⁻": return "CO₃²⁻: effervescence with dilute acid; the gas turns limewater milky.";
            case "NO₃⁻": return "NO₃⁻: with copper and H₂SO₄ a brown gas (NO₂) appears; no precipitate with AgNO₃ or BaCl₂.";
            default: return "";
        }
    }

    // =================================================================== titration

    private LabViews.TitrationView burette;
    private TextView titStatus;
    private boolean flowing, sulphuric, phenol;
    private double acidConc, baseConc, reading, initial, endVolume;
    private final List<double[]> titres = new ArrayList<>();
    private String titResult;
    private EditText answerBox;

    private void newTitration() {
        sulphuric = random.nextBoolean();
        phenol = random.nextBoolean();
        acidConc = (sulphuric ? 0.050 : 0.100) + random.nextInt(21) / 1000.0;
        endVolume = 20.0 + random.nextInt(900) / 100.0;
        baseConc = endVolume * acidConc * (sulphuric ? 2 : 1) / 25.0;
        titres.clear();
        titResult = null;
        reading = 0;
        initial = 0;
    }

    /** Colour of the flask for the current burette reading. */
    private int flaskColour() {
        double added = reading - initial;
        double diff = added - endVolume;
        if (phenol) return diff < -0.025 ? 0xFFE91E8C : 0;
        if (diff < -0.025) return 0xFFFBC02D;
        if (diff <= 0.05) return 0xFFFB8C00;
        return 0xFFE53935;
    }

    private void renderTitration() {
        if (acidConc == 0) newTitration();
        LinearLayout head = ui.column();
        head.setBackgroundColor(ui.card);
        burette = new LabViews.TitrationView(this);
        burette.theme(ui);
        burette.setContentDescription("Burette and conical flask");
        head.addView(burette, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(220)));
        titStatus = ui.text("", 13, ui.fg);
        titStatus.setLines(3);
        titStatus.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(4));
        head.addView(titStatus);
        final TextView tap = small(flowing ? "Close tap" : "Open tap", null);
        tap.setOnClickListener(v -> {
            flowing = !flowing;
            tap.setText(flowing ? "Close tap" : "Open tap");
            if (flowing) flow();
            updateTitration();
        });
        LinearLayout taps = buttonRow(tap, small("+1.00 cm³", v -> addAcid(1.0)), small("+0.10", v -> addAcid(0.1)),
                small("1 drop", v -> addAcid(0.05)));
        taps.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(10));
        head.addView(taps);
        LinearLayout body = frame((sulphuric ? "H₂SO₄" : "HCl") + " vs NaOH · " + (phenol ? "phenolphthalein" : "methyl orange"), head);

        String acid = sulphuric ? "tetraoxosulphate(VI) acid, H₂SO₄" : "hydrochloric acid, HCl";
        body.addView(buttonRow(primary("Record titre", v -> recordTitre()), small("Refill to 0.00", v -> {
            flowing = false;
            if (reading - initial > 0.001) {
                Toast.makeText(this, "Record or discard this titre first.", Toast.LENGTH_SHORT).show();
                return;
            }
            reading = 0;
            initial = 0;
            updateTitration();
        })), ui.full(8));
        body.addView(small("Discard this flask and start again", v -> {
            initial = reading;
            render();
        }), ui.full(8));

        body.addView(aim("The burette holds " + f3(acidConc) + " mol dm⁻³ " + acid
                        + ". The flask holds 25.0 cm³ of sodium hydroxide solution (pipetted) and 2 drops of "
                        + (phenol ? "phenolphthalein" : "methyl orange") + ". Find the concentration of the NaOH.",
                "Run in acid quickly for a rough titre, then repeat carefully, adding drop by drop near the end point. "
                        + "End point: " + (phenol ? "the pink colour just disappears." : "yellow just turns orange (not red).")),
                ui.full(18));
        body.addView(ui.heading("Table of burette readings"), ui.full(18));
        body.addView(titreTable(), ui.full(6));

        if (titres.size() >= 3) {
            body.addView(ui.heading("Calculation"), ui.full(18));
            LinearLayout p = ui.panel();
            double avg = averageTitre();
            if (avg <= 0) {
                p.addView(ui.text("You need two accurate titres within 0.20 cm³ of each other. Do another titration.", 15, ui.fg));
            } else {
                p.addView(ui.text("Average of your concordant titres, V_A = " + f2(avg) + " cm³.\n"
                        + "Calculate the concentration of the NaOH, C_B, in mol dm⁻³ (3 decimal places).", 15, ui.fg));
                answerBox = new EditText(this);
                answerBox.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                answerBox.setHint("e.g. 0.098");
                answerBox.setTextColor(ui.fg);
                answerBox.setHintTextColor(ui.muted);
                answerBox.setBackground(ui.outlined(ui.bg, ui.line, 10));
                answerBox.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
                p.addView(answerBox, ui.full(10));
                p.addView(primary("Check my answer", v -> checkTitration(avg)), ui.full(10));
                if (titResult != null) p.addView(ui.text(titResult, 15, ui.fg), ui.full(10));
            }
            body.addView(p, ui.full(6));
        }
        body.addView(small("New titration (new solutions)", v -> {
            newTitration();
            render();
        }), ui.full(18));
        updateTitration();
    }

    private void flow() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!flowing) return;
                if (reading >= 50) {
                    flowing = false;
                    Toast.makeText(LabActivity.this, "The burette is empty.", Toast.LENGTH_SHORT).show();
                    render();
                    return;
                }
                reading = Math.min(50, reading + 0.10);
                updateTitration();
                handler.postDelayed(this, 50);
            }
        }, 50);
    }

    private void addAcid(double v) {
        if (reading + v > 50.0001) {
            Toast.makeText(this, "Not enough acid left. Refill the burette.", Toast.LENGTH_SHORT).show();
            return;
        }
        reading = Math.round((reading + v) * 100) / 100.0;
        updateTitration();
    }

    private void updateTitration() {
        burette.reading = reading;
        burette.flowing = flowing;
        burette.flaskColour = flaskColour();
        burette.invalidate();
        double added = reading - initial;
        double diff = added - endVolume;
        String colour = phenol ? (diff < -0.025 ? "pink" : "colourless") : (diff < -0.025 ? "yellow" : diff <= 0.05 ? "orange" : "red");
        String hint = "";
        if (diff < -0.025 && diff > -0.6) hint = " The colour changes for a moment where the acid lands, then returns on swirling — the end point is close.";
        else if (diff > 0.3) hint = " You have gone past the end point (overshot).";
        titStatus.setText(String.format(Locale.US, "Initial %.2f cm³ · now %.2f cm³ · added %.2f cm³ · flask is %s.%s",
                initial, reading, added, colour, hint));
    }

    private void recordTitre() {
        flowing = false;
        double added = reading - initial;
        if (added < 1) {
            Toast.makeText(this, "Run in some acid first.", Toast.LENGTH_SHORT).show();
            return;
        }
        titres.add(new double[]{initial, reading});
        double diff = added - endVolume;
        Toast.makeText(this, diff < -0.03 ? "Recorded — but the flask had not reached its end point." : diff > 0.3 ? "Recorded — this one overshot."
                : "Recorded. New flask of NaOH ready.", Toast.LENGTH_LONG).show();
        // the next titration starts where this one stopped, unless the acid would run out
        initial = reading + endVolume + 2 > 50 ? 0 : reading;
        reading = initial;
        render();
    }

    private double averageTitre() {
        // accurate titres are all but the rough first one; take the closest pair or three within 0.20 cm³
        List<Double> acc = new ArrayList<>();
        for (int i = 1; i < titres.size(); i++) acc.add(titres.get(i)[1] - titres.get(i)[0]);
        double best = -1, bestSpread = 1e9;
        for (int i = 0; i < acc.size(); i++) {
            for (int j = i + 1; j < acc.size(); j++) {
                double spread = Math.abs(acc.get(i) - acc.get(j));
                if (spread <= 0.20 + 1e-9 && spread < bestSpread) {
                    bestSpread = spread;
                    best = (acc.get(i) + acc.get(j)) / 2;
                    for (int k = j + 1; k < acc.size(); k++) {
                        if (Math.abs(acc.get(k) - acc.get(i)) <= 0.2 && Math.abs(acc.get(k) - acc.get(j)) <= 0.2) {
                            best = (acc.get(i) + acc.get(j) + acc.get(k)) / 3;
                        }
                    }
                }
            }
        }
        return best;
    }

    private View titreTable() {
        LinearLayout p = ui.panel();
        String[] head = {"", "Final", "Initial", "Titre"};
        p.addView(tableRow(head, true));
        if (titres.isEmpty()) {
            p.addView(ui.text("No titres yet. The first one is your rough titre.", 14, ui.muted), ui.full(6));
        }
        for (int i = 0; i < titres.size(); i++) {
            double[] t = titres.get(i);
            p.addView(tableRow(new String[]{i == 0 ? "Rough" : String.valueOf(i), f2(t[1]), f2(t[0]), f2(t[1] - t[0])}, false), ui.full(4));
        }
        p.addView(ui.text("Burette readings are written to 2 decimal places (to the nearest 0.05 cm³).", 12, ui.muted), ui.full(8));
        return p;
    }

    private LinearLayout tableRow(String[] cells, boolean bold) {
        LinearLayout r = ui.row();
        for (String c : cells) {
            TextView t = bold ? ui.bold(c, 13, ui.muted) : ui.text(c, 15, ui.fg);
            r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return r;
    }

    private void checkTitration(double avg) {
        double expected = acidConc * avg * (sulphuric ? 2 : 1) / 25.0;
        double given;
        try {
            given = Double.parseDouble(answerBox.getText().toString().trim());
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Type a number such as 0.098", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean ok = Math.abs(given - expected) <= expected * 0.015 + 0.0005;
        String eq = sulphuric ? "H₂SO₄ + 2NaOH → Na₂SO₄ + 2H₂O, so n_A : n_B = 1 : 2" : "HCl + NaOH → NaCl + H₂O, so n_A : n_B = 1 : 1";
        titResult = (ok ? "✓ Correct. " : "✗ Not quite. ") + "Working:\n" + eq + ".\n"
                + "C_A V_A / C_B V_B = n_A / n_B\n"
                + "C_B = C_A × V_A × " + (sulphuric ? "2" : "1") + " ÷ V_B = " + f3(acidConc) + " × " + f2(avg) + (sulphuric ? " × 2" : "")
                + " ÷ 25.0 = " + String.format(Locale.US, "%.3f", expected) + " mol dm⁻³.\n"
                + "The true value in this experiment was " + String.format(Locale.US, "%.3f", baseConc) + " mol dm⁻³"
                + (Math.abs(avg - endVolume) > 0.1 ? " — your titres were a little off the end point." : " — your end point was spot on.");
        int y = scroll.getScrollY();
        render();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // =================================================================== circuit

    private LabViews.CircuitView circuit;
    private TextView circuitReadings;
    private int cells = 2, fuseIndex = 2;
    private double r1 = 4, r2 = 6;
    private boolean parallel, closed;
    private boolean fuseBlown;
    private final List<double[]> ohm = new ArrayList<>();
    private static final double[] RES = {1, 2, 4, 6, 8, 10, 12};
    private static final double[] FUSES = {0.5, 1, 2, 3, 5};
    private static final double CELL_R = 0.25;

    private void renderCircuit() {
        LinearLayout head = ui.column();
        head.setBackgroundColor(ui.card);
        circuit = new LabViews.CircuitView(this);
        circuit.theme(ui);
        circuit.setContentDescription("Circuit diagram");
        head.addView(circuit, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(240)));
        circuitReadings = ui.text("", 14, ui.fg);
        circuitReadings.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(8));
        head.addView(circuitReadings);
        LinearLayout body = frame("Cells · bulbs · meters · fuse", head);

        body.addView(buttonRow(primary(closed ? "Switch OFF" : "Switch ON", v -> {
            closed = !closed;
            render();
        }), small(fuseBlown ? "Replace fuse" : "Fuse " + LabViews.fmt(FUSES[fuseIndex]) + " A", v -> {
            if (fuseBlown) {
                fuseBlown = false;
                closed = false;
                Toast.makeText(this, "New fuse fitted. Find out why it blew before you switch on!", Toast.LENGTH_LONG).show();
                render();
            } else {
                fuseIndex = (fuseIndex + 1) % FUSES.length;
                render();
            }
        })), ui.full(0));

        body.addView(ui.heading("Cells (1.5 V each, joined in series)"), ui.full(16));
        body.addView(chips(new String[]{"1 cell", "2 cells", "3 cells", "4 cells"}, cells - 1, k -> {
            cells = k + 1;
            render();
        }), ui.full(6));
        body.addView(ui.heading("How the two bulbs are joined"), ui.full(14));
        body.addView(chips(new String[]{"Series", "Parallel"}, parallel ? 1 : 0, k -> {
            parallel = k == 1;
            render();
        }), ui.full(6));
        String[] resLabels = new String[RES.length];
        for (int i = 0; i < RES.length; i++) resLabels[i] = LabViews.fmt(RES[i]) + " Ω";
        body.addView(ui.heading("Resistance of bulb R₁"), ui.full(14));
        body.addView(chips(resLabels, indexOf(RES, r1), k -> {
            r1 = RES[k];
            render();
        }), ui.full(6));
        body.addView(ui.heading("Resistance of bulb R₂"), ui.full(14));
        body.addView(chips(resLabels, indexOf(RES, r2), k -> {
            r2 = RES[k];
            render();
        }), ui.full(6));

        body.addView(ui.heading("Ohm's law practical"), ui.full(18));
        LinearLayout p = ui.panel();
        p.addView(ui.text("Keep R₁ fixed. Switch on, record V and I for R₁, then change the number of cells and record again. "
                + "The graph of V against I is a straight line through the origin; its slope is R₁.", 14, ui.fg));
        p.addView(buttonRow(primary("Record V and I", v -> {
            if (!closed || fuseBlown) {
                Toast.makeText(this, "Switch the circuit on first.", Toast.LENGTH_SHORT).show();
                return;
            }
            ohm.add(new double[]{circuit.v1 / r1, circuit.v1});
            render();
        }), small("Clear", v -> {
            ohm.clear();
            render();
        })), ui.full(10));
        LabViews.GraphView g = new LabViews.GraphView(this);
        g.theme(ui);
        g.points = ohm;
        g.throughOrigin = true;
        g.xLabel = "I through R₁ / A";
        g.yLabel = "V across R₁ / V";
        p.addView(g, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(200)));
        if (ohm.size() >= 2) {
            double m = LabViews.GraphView.fit(ohm, true)[0];
            p.addView(ui.text("Slope = " + f2(m) + " Ω, so R₁ = " + f2(m) + " Ω (set value " + LabViews.fmt(r1) + " Ω).", 14, ui.good), ui.full(6));
        }
        body.addView(p, ui.full(6));
        body.addView(ui.callout("KEY FACTS", "Series: one path, the same current everywhere, R = R₁ + R₂; one bulb out puts the other out.\n"
                + "Parallel: each bulb gets the full voltage, 1/R = 1/R₁ + 1/R₂, total current is bigger, bulbs are brighter and work independently.\n"
                + "E = I(R + r): the 'lost volts' Ir are used inside the cells.\n"
                + "A fuse melts when the current is larger than its rating, protecting the wiring.", ui.link), ui.full(16));
        updateCircuit();
    }

    private static int indexOf(double[] a, double v) {
        for (int i = 0; i < a.length; i++) if (Math.abs(a[i] - v) < 1e-9) return i;
        return 0;
    }

    private void updateCircuit() {
        double emf = cells * 1.5, rin = cells * CELL_R;
        double rext = parallel ? r1 * r2 / (r1 + r2) : r1 + r2;
        double i = emf / (rext + rin);
        if (closed && !fuseBlown && i > FUSES[fuseIndex]) {
            fuseBlown = true;
            handler.post(this::render); // show "Replace fuse"
            Toast.makeText(this, "The fuse blew: the current (" + f2(i) + " A) was above its " + LabViews.fmt(FUSES[fuseIndex]) + " A rating.",
                    Toast.LENGTH_LONG).show();
        }
        boolean on = closed && !fuseBlown;
        double terminal = i * rext;
        double v1 = parallel ? terminal : i * r1, v2 = parallel ? terminal : i * r2;
        circuit.cells = cells;
        circuit.parallel = parallel;
        circuit.closed = closed;
        circuit.fuseBlown = fuseBlown;
        circuit.r1 = r1;
        circuit.r2 = r2;
        circuit.current = i;
        circuit.v1 = on ? v1 : 0;
        circuit.p1 = on ? v1 * v1 / r1 : 0;
        circuit.p2 = on ? v2 * v2 / r2 : 0;
        circuit.invalidate();
        if (!on) {
            circuitReadings.setText(fuseBlown ? "Fuse blown: no current flows. Replace the fuse." : "Switch off: the circuit is open, so no current flows.");
            return;
        }
        circuitReadings.setText(String.format(Locale.US,
                "E = %.1f V · R = %s Ω · I = %.2f A · V(R₁) = %.2f V\nTerminal p.d. = %.2f V · lost volts = %.2f V · power: R₁ %.2f W, R₂ %.2f W",
                emf, LabViews.fmt(Math.round(rext * 100) / 100.0), i, v1, terminal, emf - terminal, v1 * v1 / r1, v2 * v2 / r2));
    }

    // =================================================================== pendulum

    private LabViews.PendulumView pendulum;
    private double lengthCm = 60;
    private final List<double[]> swings = new ArrayList<>(); // l (m), t for 20, T, T²
    private boolean watchRunning;
    private long watchStart;
    private double lastTime = -1;
    private TextView watchText;

    private void renderPendulum() {
        LinearLayout head = ui.column();
        head.setBackgroundColor(ui.card);
        pendulum = new LabViews.PendulumView(this);
        pendulum.theme(ui);
        pendulum.lengthCm = lengthCm;
        pendulum.setContentDescription("Swinging pendulum");
        head.addView(pendulum, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(230)));
        watchText = ui.bold("Stopwatch 0.00 s", 16, ui.fg);
        watchText.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(8));
        head.addView(watchText);
        LinearLayout body = frame("Find g from T² against l", head);

        body.addView(aim("Time 20 complete oscillations for different lengths l, then plot T² against l.",
                "T = 2π√(l/g), so T² = (4π²/g) l: a straight line through the origin. g = 4π² ÷ slope. "
                        + "Count from the red mark: one oscillation is a full swing there and back."), ui.full(0));
        body.addView(ui.heading("Length of the string"), ui.full(14));
        String[] ls = {"20 cm", "30 cm", "40 cm", "50 cm", "60 cm", "70 cm", "80 cm", "90 cm", "100 cm"};
        body.addView(chips(ls, (int) Math.round(lengthCm / 10) - 2, k -> {
            lengthCm = 20 + k * 10;
            lastTime = -1;
            render();
        }), ui.full(6));

        body.addView(ui.heading("Stopwatch"), ui.full(14));
        final TextView sw = primary("Start", null);
        sw.setOnClickListener(v -> {
            if (!watchRunning) {
                watchRunning = true;
                watchStart = SystemClock.uptimeMillis();
                pendulum.watchStart = watchStart;
                sw.setText(watchRunning ? "Stop" : "Start");
                tick();
            } else {
                watchRunning = false;
                lastTime = (SystemClock.uptimeMillis() - watchStart) / 1000.0;
                pendulum.watchStart = -1;
                sw.setText(watchRunning ? "Stop" : "Start");
                watchText.setText(String.format(Locale.US, "Stopwatch %.2f s for 20 oscillations? Tap Record.", lastTime));
            }
        });
        body.addView(buttonRow(sw, small("Record", v -> recordSwing(lastTime)), small("Auto-time", v -> {
            // what a careful student gets: the true time plus a small reaction-time error
            double t = 20 * pendulum.period() + (random.nextDouble() - 0.5) * 0.3;
            recordSwing(t);
        })), ui.full(6));

        body.addView(ui.heading("Table of readings"), ui.full(16));
        LinearLayout p = ui.panel();
        p.addView(tableRow(new String[]{"l / m", "t₂₀ / s", "T / s", "T² / s²"}, true));
        for (double[] r : swings) {
            p.addView(tableRow(new String[]{f2(r[0]), f2(r[1]), String.format(Locale.US, "%.3f", r[2]), String.format(Locale.US, "%.3f", r[3])}, false), ui.full(4));
        }
        if (swings.isEmpty()) p.addView(ui.text("Record at least 5 lengths.", 14, ui.muted), ui.full(6));
        body.addView(p, ui.full(6));

        LabViews.GraphView g = new LabViews.GraphView(this);
        g.theme(ui);
        List<double[]> pts = new ArrayList<>();
        for (double[] r : swings) pts.add(new double[]{r[0], r[3]});
        g.points = pts;
        g.xLabel = "l / m";
        g.yLabel = "T² / s²";
        LinearLayout gp = ui.panel();
        gp.addView(g, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(200)));
        if (pts.size() >= 2) {
            double m = LabViews.GraphView.fit(pts, false)[0];
            double gv = m > 0 ? 4 * Math.PI * Math.PI / m : 0;
            gp.addView(ui.text(String.format(Locale.US, "Slope = %.3f s² m⁻¹, so g = 4π² ÷ slope = %.2f m s⁻² (accepted: 9.81).", m, gv),
                    14, Math.abs(gv - 9.81) < 0.3 ? ui.good : ui.fg), ui.full(6));
        }
        gp.addView(small("Clear table", v -> {
            swings.clear();
            render();
        }), ui.full(8));
        body.addView(gp, ui.full(10));
        body.addView(ui.callout("PRECAUTIONS (write these in your report)", "Small angle of swing (under 10°). Count from the centre "
                + "(fiducial mark). Avoid parallax when reading the metre rule. Repeat the timing and average. Make sure the "
                + "string does not slip at the clamp.", ui.amber()), ui.full(14));
    }

    private void tick() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!watchRunning) return;
                watchText.setText(String.format(Locale.US, "Stopwatch %.2f s", (SystemClock.uptimeMillis() - watchStart) / 1000.0));
                handler.postDelayed(this, 50);
            }
        }, 50);
    }

    private void recordSwing(double t) {
        if (t <= 0) {
            Toast.makeText(this, "Time 20 oscillations with the stopwatch first.", Toast.LENGTH_SHORT).show();
            return;
        }
        double l = lengthCm / 100.0, T = t / 20.0;
        swings.add(new double[]{l, t, T, T * T});
        lastTime = -1;
        render();
        scroll.post(() -> scroll.scrollTo(0, ui.dp(420)));
    }

    // =================================================================== generator

    private double speed = 2, turns = 200, field = 0.2;
    private boolean dcMode;

    private void renderGenerator() {
        LinearLayout head = ui.column();
        head.setBackgroundColor(ui.card);
        LabViews.GeneratorView gen = new LabViews.GeneratorView(this);
        gen.theme(ui);
        gen.revPerSec = speed;
        gen.turns = turns;
        gen.field = field;
        gen.dc = dcMode;
        gen.setContentDescription("Coil turning between magnets, with an oscilloscope trace");
        head.addView(gen, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ui.dp(260)));
        double peak = gen.peak();
        TextView r = ui.text(String.format(Locale.US, "Peak e.m.f. E₀ = NBAω = %.2f V · r.m.s. = %.2f V · frequency = %s Hz",
                peak, peak / Math.sqrt(2), LabViews.fmt(speed)), 14, ui.fg);
        r.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(8));
        head.addView(r);
        LinearLayout body = frame("Electromagnetic induction", head);

        body.addView(ui.heading("Speed of turning"), ui.full(0));
        double[] speeds = {0, 0.5, 1, 2, 3, 5, 8};
        String[] sl = new String[speeds.length];
        for (int i = 0; i < speeds.length; i++) sl[i] = speeds[i] == 0 ? "Stopped" : LabViews.fmt(speeds[i]) + " rev/s";
        body.addView(chips(sl, indexOf(speeds, speed), k -> {
            speed = speeds[k];
            render();
        }), ui.full(6));
        body.addView(ui.heading("Number of turns on the coil"), ui.full(14));
        double[] ns = {50, 100, 200, 300, 500};
        String[] nl = new String[ns.length];
        for (int i = 0; i < ns.length; i++) nl[i] = LabViews.fmt(ns[i]) + " turns";
        body.addView(chips(nl, indexOf(ns, turns), k -> {
            turns = ns[k];
            render();
        }), ui.full(6));
        body.addView(ui.heading("Strength of the magnetic field"), ui.full(14));
        double[] bs = {0.05, 0.1, 0.2, 0.3, 0.5};
        String[] bl = new String[bs.length];
        for (int i = 0; i < bs.length; i++) bl[i] = LabViews.fmt(bs[i]) + " T";
        body.addView(chips(bl, indexOf(bs, field), k -> {
            field = bs[k];
            render();
        }), ui.full(6));
        body.addView(ui.heading("Connections to the coil"), ui.full(14));
        body.addView(chips(new String[]{"Slip rings (a.c.)", "Split ring (d.c.)"}, dcMode ? 1 : 0, k -> {
            dcMode = k == 1;
            render();
        }), ui.full(6));
        body.addView(ui.callout("WHAT TO NOTICE", "Faster turning, more turns or a stronger magnet each give a bigger e.m.f. "
                + "(Faraday: e.m.f. ∝ rate of change of flux linkage). A faster coil also gives a higher frequency.\n"
                + "The e.m.f. is largest when the plane of the coil is parallel to the field (cutting the lines fastest) and "
                + "zero when it is perpendicular.\n"
                + "Slip rings give alternating current; a split-ring commutator turns it into direct current that varies but "
                + "never reverses.\n"
                + "Coil area here: 0.01 m². E₀ = NBAω where ω = 2πf.", ui.link), ui.full(16));
        body.addView(ui.callout("ENERGY", "The generator changes mechanical (kinetic) energy into electrical energy. Lenz's law: the "
                + "induced current opposes the motion, so you must do work to keep the coil turning — that work becomes the "
                + "energy lighting the bulb.", ui.amber()), ui.full(12));
    }
}
