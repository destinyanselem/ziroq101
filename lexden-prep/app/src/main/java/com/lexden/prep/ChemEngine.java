package com.lexden.prep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The chemistry behind the virtual test tube. It keeps track of the dissolved ions, precipitates,
 * solids and gas in one test tube and applies the reactions met in school chemistry and in the
 * WAEC/NECO qualitative-analysis practical. Quantities are in rough "units": a few drops is 1, an
 * excess is 6. Pure Java so it can be tested off the phone.
 */
final class ChemEngine {

    /** One reagent on the bench. */
    static final class Reagent {
        final String id, name, group;
        final boolean solid;
        final String[] adds; // species added per unit

        Reagent(String id, String name, String group, boolean solid, String... adds) {
            this.id = id;
            this.name = name;
            this.group = group;
            this.solid = solid;
            this.adds = adds;
        }
    }

    /** What one action did: what you see, what it means and the equation. */
    static final class Entry {
        final String action;
        final List<String> seen = new ArrayList<>();
        final List<String> means = new ArrayList<>();
        final List<String> equations = new ArrayList<>();

        Entry(String action) {
            this.action = action;
        }
    }

    static final Reagent[] REAGENTS = {
            new Reagent("hcl", "Dilute hydrochloric acid, HCl", "Acids", false, "H+", "Cl-"),
            new Reagent("h2so4", "Dilute tetraoxosulphate(VI) acid, H₂SO₄", "Acids", false, "H+", "SO4"),
            new Reagent("hno3", "Dilute trioxonitrate(V) acid, HNO₃", "Acids", false, "H+", "NO3"),
            new Reagent("naoh", "Sodium hydroxide solution, NaOH", "Alkalis", false, "Na+", "OH-"),
            new Reagent("nh3", "Aqueous ammonia, NH₃(aq)", "Alkalis", false, "NH3"),
            new Reagent("lime", "Limewater, Ca(OH)₂(aq)", "Alkalis", false, "LIME"),
            new Reagent("agno3", "Silver trioxonitrate(V), AgNO₃", "Test reagents", false, "Ag+", "NO3"),
            new Reagent("bacl2", "Barium chloride, BaCl₂", "Test reagents", false, "Ba2+", "Cl-"),
            new Reagent("kmno4", "Acidified potassium permanganate", "Test reagents", false, "MnO4-", "H+", "K+"),
            new Reagent("ki", "Potassium iodide, KI", "Test reagents", false, "K+", "I-"),
            new Reagent("h2o2", "Hydrogen peroxide, H₂O₂", "Test reagents", false, "H2O2"),
            new Reagent("starch", "Starch solution", "Test reagents", false, "STARCH"),
            new Reagent("cuso4", "Copper(II) sulphate, CuSO₄", "Salt solutions", false, "Cu2+", "SO4"),
            new Reagent("feso4", "Iron(II) sulphate, FeSO₄", "Salt solutions", false, "Fe2+", "SO4"),
            new Reagent("fecl3", "Iron(III) chloride, FeCl₃", "Salt solutions", false, "Fe3+", "Cl-"),
            new Reagent("znso4", "Zinc sulphate, ZnSO₄", "Salt solutions", false, "Zn2+", "SO4"),
            new Reagent("al2so4", "Aluminium sulphate, Al₂(SO₄)₃", "Salt solutions", false, "Al3+", "SO4"),
            new Reagent("pbno3", "Lead(II) trioxonitrate(V), Pb(NO₃)₂", "Salt solutions", false, "Pb2+", "NO3"),
            new Reagent("cacl2", "Calcium chloride, CaCl₂", "Salt solutions", false, "Ca2+", "Cl-"),
            new Reagent("nacl", "Sodium chloride, NaCl", "Salt solutions", false, "Na+", "Cl-"),
            new Reagent("na2co3", "Sodium carbonate solution, Na₂CO₃", "Salt solutions", false, "Na+", "CO3"),
            new Reagent("water", "Distilled water", "Salt solutions", false),
            new Reagent("litmus", "Litmus solution", "Indicators", false, "IND:litmus"),
            new Reagent("phth", "Phenolphthalein", "Indicators", false, "IND:phenolphthalein"),
            new Reagent("mo", "Methyl orange", "Indicators", false, "IND:methyl orange"),
            new Reagent("ui", "Universal indicator", "Indicators", false, "IND:universal"),
            new Reagent("mg", "Magnesium ribbon", "Solids", true, "S:Mg"),
            new Reagent("zn", "Zinc granules", "Solids", true, "S:Zn"),
            new Reagent("cu", "Copper turnings", "Solids", true, "S:Cu"),
            new Reagent("marble", "Marble chips, CaCO₃", "Solids", true, "S:CaCO3"),
            new Reagent("cuco3", "Copper(II) carbonate (green)", "Solids", true, "S:CuCO3"),
            new Reagent("nahco3", "Sodium hydrogencarbonate", "Solids", true, "S:NaHCO3"),
            new Reagent("na2co3s", "Sodium carbonate (solid)", "Solids", true, "S:Na2CO3"),
            new Reagent("nh4cl", "Ammonium chloride", "Solids", true, "S:NH4Cl"),
            new Reagent("cuso4s", "Copper(II) sulphate crystals (blue)", "Solids", true, "S:CuSO4.5H2O"),
            new Reagent("anhyd", "Anhydrous copper(II) sulphate (white)", "Solids", true, "S:CuSO4"),
            new Reagent("pbno3s", "Lead(II) trioxonitrate(V) crystals", "Solids", true, "S:Pb(NO3)2"),
            new Reagent("mno2", "Manganese(IV) oxide (black)", "Solids", true, "S:MnO2"),
    };

    static final String[] GAS_TESTS = {"Glowing splint", "Burning splint", "Limewater", "Damp red litmus paper",
            "Damp blue litmus paper", "Glass rod dipped in conc. HCl", "Anhydrous copper(II) sulphate", "Smell (waft gently)"};

    static Reagent reagent(String id) {
        for (Reagent r : REAGENTS) if (r.id.equals(id)) return r;
        return null;
    }

    // ---- contents of the tube ----
    final Map<String, Double> aq = new LinkedHashMap<>();   // dissolved species
    final Map<String, Double> ppt = new LinkedHashMap<>();  // precipitates and deposits
    final Map<String, Double> solid = new LinkedHashMap<>();// undissolved solids
    String indicator;
    String gas;          // gas currently coming off (null if none)
    boolean fizzing;     // effervescence right now
    boolean hot;
    boolean starch;
    boolean sulphateCoat; // CaCO3 coated with CaSO4
    double liquid;        // rough volume, for drawing
    String flame;         // last flame colour shown
    private String lastAdded;
    final List<Entry> log = new ArrayList<>();
    private Entry cur;

    // ---------- actions ----------

    void add(String reagentId, boolean excess) {
        Reagent r = reagent(reagentId);
        if (r == null) return;
        double u = r.solid ? 2 : (excess ? 6 : 1);
        lastAdded = r.id;
        cur = new Entry((r.solid ? "Added a little " : excess ? "Added " : "Added a few drops of ")
                + lowerFirst(r.name) + (r.solid ? "" : excess ? " in excess" : ""));
        fizzing = false;
        boolean wasCold = !hot;
        if (!r.solid) {
            liquid += excess ? 3 : 1;
            hot = false;
        }
        for (String s : r.adds) {
            if (s.startsWith("IND:")) {
                indicator = s.substring(4);
            } else if (s.equals("STARCH")) {
                starch = true;
            } else if (s.startsWith("S:")) {
                put(solid, s.substring(2), u);
            } else {
                put(aq, s, u);
            }
        }
        if (!wasCold) see("The tube is no longer being heated.");
        settle(false);
        if (excess && (r.id.equals("naoh") || r.id.equals("nh3"))) insolubleInExcess(r.id.equals("naoh"));
        if (cur.seen.isEmpty()) describeMixture(r);
        finish();
    }

    /** A sample of an unknown salt for the practical: cation and anion species. */
    /** After an excess of NaOH or NH₃: say which hydroxide precipitates stay, which is the key clue. */
    private void insolubleInExcess(boolean naoh) {
        String[][] stay = naoh
                ? new String[][]{{"Cu(OH)2", "Cu²⁺ confirmed (the blue precipitate stays)."}, {"Fe(OH)2", "Fe²⁺ confirmed."},
                {"Fe(OH)3", "Fe³⁺ confirmed."}, {"Mg(OH)2", "Mg²⁺ present."}, {"Ca(OH)2", "Ca²⁺ present (confirm with a brick-red flame)."},
                {"Ag2O", "Ag⁺ present."}}
                : new String[][]{{"Fe(OH)2", "Fe²⁺ confirmed."}, {"Fe(OH)3", "Fe³⁺ confirmed."},
                {"Al(OH)3", "Al³⁺ or Pb²⁺ present (Zn(OH)₂ would have dissolved). Tell them apart with KI or dilute HCl: Pb²⁺ gives a precipitate."},
                {"Pb(OH)2", "Pb²⁺ or Al³⁺ present (Zn(OH)₂ would have dissolved). Pb²⁺ gives a yellow precipitate with KI."},
                {"Mg(OH)2", "Mg²⁺ present."}};
        for (String[] k : stay) {
            if (get(ppt, k[0]) > 0) {
                see("The precipitate is insoluble in excess " + (naoh ? "NaOH" : "NH₃(aq)") + ".");
                mean(k[1]);
            }
        }
    }

    private void describeMixture(Reagent r) {
        String c = colourName(liquidColour());
        if (r.solid) {
            see(liquid > 0 ? "The solid sits at the bottom; no reaction is seen." : "The solid is in the dry tube.");
        } else if (c != null) {
            see("The tube holds a " + c + " solution; no reaction is seen.");
        } else {
            see("The liquids mix to give a colourless solution; no reaction is seen.");
        }
        if (r.group.equals("Indicators") && indicator != null) {
            int a = acidity();
            mean("The solution is " + (a < 0 ? "acidic" : a > 0 ? "alkaline" : "neutral") + ".");
        }
    }

    static String colourName(int argb) {
        switch (argb) {
            case 0: return null;
            case 0xFF1B1B4D: return "blue-black";
            case 0xFF7B1FA2: return "purple";
            case 0xFF9C5A1E: return "brown";
            case 0xFF1E3FBF: return "deep blue";
            case 0xFFE53935: case 0xFFEF5350: return "red";
            case 0xFF3949AB: return "blue";
            case 0xFF8E5AA8: return "purple";
            case 0xFFE91E8C: return "pink";
            case 0xFFFBC02D: return "yellow";
            case 0xFFFB8C00: return "orange";
            case 0xFF5E35B1: return "violet";
            case 0xFF43A047: return "green";
            case 0xFF64B5F6: return "blue";
            case 0xFFE0B04A: return "yellow-brown";
            case 0xFFC5E1A5: return "pale green";
            default: return "coloured";
        }
    }

    void addSample(String name, String cation, String anion) {
        cur = new Entry("Took 2 cm³ of " + name);
        lastAdded = null;
        liquid += 3;
        put(aq, cation, 2);
        put(aq, anion, 2);
        settle(false);
        if (cur.seen.isEmpty()) {
            String c = colourName(liquidColour());
            see(c == null ? "A colourless solution." : "A " + c + " solution.");
        }
        finish();
    }

    void heat() {
        cur = new Entry(liquid > 0 ? "Warmed the tube gently" : "Heated the solid strongly");
        lastAdded = null;
        hot = true;
        fizzing = false;
        if (liquid > 0) heatSolution();
        else heatDry();
        settle(true);
        finish();
    }

    void shake() {
        cur = new Entry("Shook the tube");
        lastAdded = null;
        settle(false);
        if (cur.seen.isEmpty()) see("The contents mix; nothing else happens.");
        finish();
    }

    void testGas(String test) {
        cur = new Entry("Tested the gas: " + test.toLowerCase(java.util.Locale.ROOT));
        if (gas == null) {
            see("No gas is being given off, so there is nothing to test.");
        } else {
            gasTest(test);
        }
        finish();
    }

    void flameTest() {
        cur = new Entry("Flame test (clean wire loop dipped in conc. HCl, then the sample)");
        Set<String> metals = metalsPresent();
        flame = null;
        boolean na = metals.contains("Na");
        String other = null, otherIon = null;
        String[][] colours = {{"K", "lilac", "K⁺"}, {"Ca", "brick-red", "Ca²⁺"}, {"Cu", "blue-green", "Cu²⁺"},
                {"Ba", "pale (apple) green", "Ba²⁺"}, {"Pb", "bluish-white", "Pb²⁺"}};
        for (String[] c : colours) {
            if (metals.contains(c[0])) {
                other = c[1];
                otherIon = c[2];
                break;
            }
        }
        if (na) {
            flame = "golden yellow";
            see("A persistent golden-yellow flame.");
            mean("Na⁺ present.");
            if (other != null) {
                see("Through blue cobalt glass (which hides the sodium yellow) a " + other + " colour shows.");
                mean(otherIon + " also present.");
            }
        } else if (other != null) {
            flame = other;
            see("A " + other + " flame.");
            mean(otherIon + " present.");
        } else if (metals.isEmpty()) {
            see("No colour is given to the flame.");
            mean("No metal ion that colours a flame (or no sample in the tube).");
        } else {
            see("No characteristic flame colour.");
            mean("Na⁺, K⁺, Ca²⁺, Cu²⁺ and Ba²⁺ are absent. Zn²⁺, Al³⁺, Fe²⁺/Fe³⁺, Mg²⁺ and NH₄⁺ give no useful colour.");
        }
        finish();
    }

    void empty() {
        aq.clear();
        ppt.clear();
        solid.clear();
        indicator = null;
        gas = null;
        fizzing = false;
        hot = false;
        starch = false;
        sulphateCoat = false;
        liquid = 0;
        flame = null;
    }

    // ---------- rules ----------

    private void settle(boolean heated) {
        for (int pass = 0; pass < 8; pass++) {
            boolean changed = false;
            changed |= neutralise();
            changed |= carbonates();
            changed |= metalsWithAcid();
            changed |= displacement();
            changed |= dissolveSolids();
            changed |= precipitates();
            changed |= hydroxides();
            changed |= excessBase();
            changed |= acidDissolvesPrecipitates();
            changed |= redox();
            changed |= peroxide(heated);
            if (!changed) break;
        }
    }

    private boolean neutralise() {
        boolean c = false;
        double h = get(aq, "H+");
        if (h > 0 && get(aq, "OH-") > 0) {
            double n = Math.min(h, get(aq, "OH-"));
            take(aq, "H+", n);
            take(aq, "OH-", n);
            see("The tube becomes slightly warm.");
            mean("Neutralisation (exothermic).");
            eq("H⁺(aq) + OH⁻(aq) → H₂O(l)");
            c = true;
        }
        h = get(aq, "H+");
        if (h > 0 && get(aq, "LIME") > 0) {
            double n = Math.min(h, get(aq, "LIME"));
            take(aq, "H+", n);
            take(aq, "LIME", n);
            put(aq, "Ca2+", n);
            eq("Ca(OH)₂ + 2H⁺ → Ca²⁺ + 2H₂O");
            c = true;
        }
        h = get(aq, "H+");
        if (h > 0 && get(aq, "NH3") > 0) {
            double n = Math.min(h, get(aq, "NH3"));
            take(aq, "H+", n);
            take(aq, "NH3", n);
            put(aq, "NH4+", n);
            eq("NH₃(aq) + H⁺(aq) → NH₄⁺(aq)");
            c = true;
        }
        return c;
    }

    private boolean carbonates() {
        boolean c = false;
        double h = get(aq, "H+");
        if (h > 0 && get(aq, "CO3") > 0) {
            double n = Math.min(h, get(aq, "CO3"));
            take(aq, "H+", n);
            take(aq, "CO3", n);
            fizz("CO2");
            see("Effervescence: a colourless, odourless gas is given off.");
            mean("CO₃²⁻ (or HCO₃⁻) present; the gas is probably CO₂ — test it with limewater.");
            eq("CO₃²⁻(aq) + 2H⁺(aq) → CO₂(g) + H₂O(l)");
            c = true;
        }
        h = get(aq, "H+");
        if (h > 0 && get(solid, "CaCO3") > 0 && !sulphateCoat) {
            if (get(aq, "SO4") > 0) {
                take(aq, "H+", Math.min(h, 0.5));
                fizz("CO2");
                sulphateCoat = true;
                see("Effervescence starts, then soon stops although marble chips remain.");
                mean("Insoluble calcium sulphate forms a coat on the marble and stops the reaction.");
                eq("CaCO₃(s) + H₂SO₄(aq) → CaSO₄(s) + CO₂(g) + H₂O(l)");
            } else {
                double n = Math.min(h, get(solid, "CaCO3"));
                take(aq, "H+", n);
                take(solid, "CaCO3", n);
                put(aq, "Ca2+", n / 2);
                fizz("CO2");
                see("Brisk effervescence; the marble chips get smaller" + (get(solid, "CaCO3") <= 0 ? " and dissolve." : "."));
                mean("A carbonate reacts with acid, giving CO₂.");
                eq("CaCO₃(s) + 2HCl(aq) → CaCl₂(aq) + CO₂(g) + H₂O(l)");
            }
            c = true;
        }
        h = get(aq, "H+");
        if (h > 0 && get(solid, "CuCO3") > 0) {
            double n = Math.min(h, get(solid, "CuCO3"));
            take(aq, "H+", n);
            take(solid, "CuCO3", n);
            put(aq, "Cu2+", n / 2);
            fizz("CO2");
            see("Effervescence; the green solid dissolves to give a blue solution.");
            mean("Copper(II) carbonate reacts with the acid: CO₂ is given off and Cu²⁺ forms.");
            eq("CuCO₃(s) + 2H⁺(aq) → Cu²⁺(aq) + CO₂(g) + H₂O(l)");
            c = true;
        }
        return c;
    }

    private boolean metalsWithAcid() {
        boolean c = false;
        boolean nitric = get(aq, "NO3") > 0;
        String[][] metals = {{"Mg", "Mg2+", "vigorous effervescence; the magnesium dissolves quickly and the tube gets warm",
                "Mg(s) + 2H⁺(aq) → Mg²⁺(aq) + H₂(g)"},
                {"Zn", "Zn2+", "steady effervescence; the zinc slowly dissolves", "Zn(s) + 2H⁺(aq) → Zn²⁺(aq) + H₂(g)"}};
        for (String[] m : metals) {
            double h = get(aq, "H+");
            if (h > 0 && get(solid, m[0]) > 0) {
                double n = Math.min(h, get(solid, m[0]));
                take(aq, "H+", n);
                take(solid, m[0], n);
                put(aq, m[1], n / 2);
                if (nitric) {
                    fizz("NO");
                    see("Effervescence; a colourless gas turns brown at the mouth of the tube.");
                    mean("Dilute HNO₃ is an oxidising acid: it gives oxides of nitrogen, not hydrogen, with most metals.");
                } else {
                    fizz("H2");
                    see(Character.toUpperCase(m[2].charAt(0)) + m[2].substring(1) + ".");
                    mean(cap(name(m[0])) + " is above hydrogen in the reactivity series, so it displaces hydrogen from the acid.");
                    eq(m[3]);
                }
                c = true;
            }
        }
        if (get(aq, "H+") > 0 && get(solid, "Cu") > 0 && !nitric && lastAdded != null
                && (lastAdded.equals("cu") || lastAdded.equals("hcl") || lastAdded.equals("h2so4"))) {
            see("No reaction: the copper turnings stay unchanged.");
            mean("Copper is below hydrogen in the reactivity series, so it cannot displace hydrogen from dilute HCl or H₂SO₄.");
        }
        double h = get(aq, "H+");
        if (h > 0 && get(solid, "Cu") > 0 && nitric) {
            double n = Math.min(h, get(solid, "Cu"));
            take(aq, "H+", n);
            take(solid, "Cu", n * 0.4);
            put(aq, "Cu2+", n * 0.4);
            fizz("NO");
            see("Slow effervescence; the solution turns blue and a colourless gas turns brown in the air at the mouth.");
            mean("Copper is oxidised by trioxonitrate(V) acid; the gas is NO, which forms brown NO₂ with air.");
            eq("3Cu + 8HNO₃ → 3Cu(NO₃)₂ + 2NO + 4H₂O");
            c = true;
        }
        return c;
    }

    private boolean displacement() {
        boolean c = false;
        // metal, ion it can displace, deposit, ion formed, description
        String[][] rules = {
                {"Mg", "Cu2+", "Cu", "Mg2+", "reddish-brown copper"}, {"Zn", "Cu2+", "Cu", "Zn2+", "reddish-brown copper"},
                {"Mg", "Pb2+", "Pb", "Mg2+", "grey lead crystals"}, {"Zn", "Pb2+", "Pb", "Zn2+", "grey lead crystals"},
                {"Mg", "Ag+", "Ag", "Mg2+", "shiny grey silver crystals"}, {"Zn", "Ag+", "Ag", "Zn2+", "shiny grey silver crystals"},
                {"Cu", "Ag+", "Ag", "Cu2+", "shiny grey silver crystals"}, {"Mg", "Zn2+", "Zn", "Mg2+", "a grey zinc coating"},
                {"Mg", "Fe2+", "Fe", "Mg2+", "a dark iron coating"}, {"Zn", "Fe2+", "Fe", "Zn2+", "a dark iron coating"}};
        for (String[] r : rules) {
            if (get(solid, r[0]) > 0 && get(aq, r[1]) > 0) {
                double n = Math.min(get(solid, r[0]), get(aq, r[1]));
                take(solid, r[0], n * 0.5);
                take(aq, r[1], n);
                put(ppt, r[2], n);
                put(aq, r[3], n);
                String fade = r[1].equals("Cu2+") ? " The blue colour of the solution fades." : r[3].equals("Cu2+") ? " The solution slowly turns blue." : "";
                see("The " + name(r[0]) + " becomes coated with " + r[4] + "." + fade);
                mean(cap(name(r[0])) + " is more reactive than " + name(r[2]) + ", so it displaces it from solution (redox).");
                eq(r[0] + "(s) + " + ion(r[1]) + "(aq) → " + ion(r[3]) + "(aq) + " + r[2] + "(s)");
                c = true;
            }
        }
        return c;
    }

    private boolean dissolveSolids() {
        if (liquid <= 0) return false;
        boolean c = false;
        String[][] soluble = {{"NH4Cl", "NH4+", "Cl-", "The white solid dissolves; the tube feels cold.", "Dissolving NH₄Cl is endothermic."},
                {"Na2CO3", "Na+", "CO3", "The white solid dissolves.", ""},
                {"NaHCO3", "Na+", "CO3", "The white solid dissolves.", ""},
                {"CuSO4.5H2O", "Cu2+", "SO4", "The blue crystals dissolve to form a blue solution.", ""},
                {"Pb(NO3)2", "Pb2+", "NO3", "The white crystals dissolve to give a colourless solution.", ""}};
        for (String[] s : soluble) {
            double n = get(solid, s[0]);
            if (n > 0) {
                take(solid, s[0], n);
                put(aq, s[1], n);
                put(aq, s[2], n);
                see(s[3]);
                if (!s[4].isEmpty()) mean(s[4]);
                c = true;
            }
        }
        double w = get(solid, "CuSO4");
        if (w > 0) {
            take(solid, "CuSO4", w);
            put(aq, "Cu2+", w);
            put(aq, "SO4", w);
            see("The white powder turns blue and the tube gets warm; it dissolves to a blue solution.");
            mean("Water is present: anhydrous CuSO₄ is hydrated (this is the test for water).");
            eq("CuSO₄(s) + 5H₂O(l) → CuSO₄·5H₂O(s)");
            c = true;
        }
        return c;
    }

    private boolean precipitates() {
        boolean c = false;
        // cation, anion, precipitate, colour/description, equation
        String[][] rules = {
                {"Ag+", "Cl-", "AgCl", "a white precipitate", "Ag⁺(aq) + Cl⁻(aq) → AgCl(s)", "Cl⁻ present (if the solution was acidified with dilute HNO₃)."},
                {"Ag+", "I-", "AgI", "a yellow precipitate", "Ag⁺(aq) + I⁻(aq) → AgI(s)", "I⁻ present."},
                {"Ag+", "CO3", "Ag2CO3", "a pale yellow precipitate", "2Ag⁺ + CO₃²⁻ → Ag₂CO₃(s)", "Carbonate interferes: acidify with dilute HNO₃ first."},
                {"Ba2+", "SO4", "BaSO4", "a dense white precipitate", "Ba²⁺(aq) + SO₄²⁻(aq) → BaSO₄(s)", "SO₄²⁻ present (if the precipitate does not dissolve in dilute HCl)."},
                {"Ba2+", "CO3", "BaCO3", "a white precipitate", "Ba²⁺ + CO₃²⁻ → BaCO₃(s)", "Could be CO₃²⁻ or SO₄²⁻: add dilute HCl to tell them apart."},
                {"Pb2+", "I-", "PbI2", "a bright yellow precipitate", "Pb²⁺(aq) + 2I⁻(aq) → PbI₂(s)", "Pb²⁺ (or I⁻) present."},
                {"Pb2+", "Cl-", "PbCl2", "a white precipitate", "Pb²⁺(aq) + 2Cl⁻(aq) → PbCl₂(s)", "Pb²⁺ present: PbCl₂ dissolves on warming and reappears on cooling."},
                {"Pb2+", "SO4", "PbSO4", "a white precipitate", "Pb²⁺ + SO₄²⁻ → PbSO₄(s)", "Pb²⁺ with sulphate gives insoluble PbSO₄."},
                {"Pb2+", "CO3", "PbCO3", "a white precipitate", "Pb²⁺ + CO₃²⁻ → PbCO₃(s)", ""},
                {"Ca2+", "CO3", "CaCO3", "a white precipitate", "Ca²⁺ + CO₃²⁻ → CaCO₃(s)", ""},
                {"LIME", "CO3", "CaCO3", "a white precipitate (the limewater turns milky)", "Ca(OH)₂ + CO₃²⁻ → CaCO₃(s) + 2OH⁻", ""},
                {"Cu2+", "CO3", "CuCO3", "a blue-green precipitate", "Cu²⁺ + CO₃²⁻ → CuCO₃(s)", ""},
                {"Zn2+", "CO3", "ZnCO3", "a white precipitate", "Zn²⁺ + CO₃²⁻ → ZnCO₃(s)", ""},
        };
        for (String[] r : rules) {
            if (r[2].equals("PbCl2") && hot) continue; // PbCl2 is soluble in hot water
            double a = get(aq, r[0]), b = get(aq, r[1]);
            if (a > 0 && b > 0) {
                double n = Math.min(a, b);
                take(aq, r[0], n);
                take(aq, r[1], n);
                put(ppt, r[2], n);
                see("Formation of " + r[3] + ".");
                if (!r[5].isEmpty()) mean(r[5]);
                eq(r[4]);
                c = true;
            }
        }
        return c;
    }

    /** Hydroxide precipitates from NaOH(aq) and NH₃(aq). */
    private boolean hydroxides() {
        boolean c = false;
        String[][] cations = {
                {"Cu2+", "Cu(OH)2", "a blue precipitate", "Cu²⁺"}, {"Fe2+", "Fe(OH)2", "a dirty-green precipitate", "Fe²⁺"},
                {"Fe3+", "Fe(OH)3", "a reddish-brown precipitate", "Fe³⁺"}, {"Zn2+", "Zn(OH)2", "a white precipitate", "Zn²⁺, Al³⁺ or Pb²⁺"},
                {"Al3+", "Al(OH)3", "a white gelatinous precipitate", "Zn²⁺, Al³⁺ or Pb²⁺"}, {"Pb2+", "Pb(OH)2", "a white precipitate", "Zn²⁺, Al³⁺ or Pb²⁺"},
                {"Mg2+", "Mg(OH)2", "a white precipitate", "Mg²⁺ (or Ca²⁺)"}, {"Ag+", "Ag2O", "a brown precipitate", "Ag⁺"},
                {"Ca2+", "Ca(OH)2", "a white precipitate", "Ca²⁺ (or Mg²⁺)"}};
        for (String base : new String[]{"OH-", "NH3"}) {
            for (String[] k : cations) {
                if (base.equals("NH3") && k[0].equals("Ca2+")) continue; // NH3(aq) is too weak to precipitate Ca(OH)2
                double m = get(aq, k[0]), b = get(aq, base);
                if (m > 0 && b > 0) {
                    double n = Math.min(m, b);
                    take(aq, k[0], n);
                    take(aq, base, n);
                    if (base.equals("NH3")) put(aq, "NH4+", n);
                    put(ppt, k[1], n);
                    see("Formation of " + k[2] + (k[0].equals("Cu2+") && base.equals("NH3") ? " (pale blue)" : "") + ".");
                    mean(k[3] + " present — add " + (base.equals("OH-") ? "NaOH" : "NH₃") + " in excess to confirm.");
                    eq(ion(k[0]) + "(aq) + " + (base.equals("OH-") ? "OH⁻" : "NH₃/OH⁻") + " → " + k[1] + "(s)");
                    c = true;
                }
            }
        }
        return c;
    }

    /** Amphoteric hydroxides dissolve in excess NaOH; Cu, Zn and Ag hydroxides in excess NH₃. */
    private boolean excessBase() {
        boolean c = false;
        String[][] naoh = {{"Zn(OH)2", "ZINCATE", "Zn²⁺ present (Al³⁺ or Pb²⁺ behave the same with NaOH: test with NH₃(aq))", "Zn(OH)₂ + 2OH⁻ → [Zn(OH)₄]²⁻"},
                {"Al(OH)3", "ALUMINATE", "Al³⁺, Zn²⁺ or Pb²⁺ present (amphoteric hydroxide)", "Al(OH)₃ + OH⁻ → [Al(OH)₄]⁻"},
                {"Pb(OH)2", "PLUMBITE", "Pb²⁺, Zn²⁺ or Al³⁺ present (amphoteric hydroxide)", "Pb(OH)₂ + 2OH⁻ → [Pb(OH)₄]²⁻"}};
        for (String[] k : naoh) {
            double p = get(ppt, k[0]), oh = get(aq, "OH-");
            if (p > 0 && oh >= 2 * p) {
                take(ppt, k[0], p);
                take(aq, "OH-", 2 * p);
                put(aq, k[1], p);
                see("The white precipitate dissolves in excess to give a colourless solution.");
                mean(k[2] + ".");
                eq(k[3]);
                c = true;
            }
        }
        String[][] nh3 = {{"Cu(OH)2", "CUAMMINE", "The pale blue precipitate dissolves in excess to give a deep blue solution.", "Cu²⁺ confirmed.", "Cu(OH)₂ + 4NH₃ → [Cu(NH₃)₄]²⁺ + 2OH⁻"},
                {"Zn(OH)2", "ZNAMMINE", "The white precipitate dissolves in excess to give a colourless solution.", "Zn²⁺ confirmed.", "Zn(OH)₂ + 4NH₃ → [Zn(NH₃)₄]²⁺ + 2OH⁻"},
                {"Ag2O", "AGAMMINE", "The brown precipitate dissolves in excess.", "Ag⁺ present.", "Ag₂O + 4NH₃ + H₂O → 2[Ag(NH₃)₂]⁺ + 2OH⁻"},
                {"AgCl", "AGAMMINE", "The white precipitate dissolves in excess aqueous ammonia.", "Cl⁻ confirmed (AgCl dissolves in NH₃; AgI does not).", "AgCl + 2NH₃ → [Ag(NH₃)₂]⁺ + Cl⁻"}};
        for (String[] k : nh3) {
            double p = get(ppt, k[0]), am = get(aq, "NH3");
            if (p > 0 && am >= 2 * p) {
                take(ppt, k[0], p);
                take(aq, "NH3", 2 * p);
                put(aq, k[1], p);
                see(k[2]);
                mean(k[3]);
                eq(k[4]);
                c = true;
            }
        }
        return c;
    }

    private boolean acidDissolvesPrecipitates() {
        boolean c = false;
        String[][] carb = {{"BaCO3", "Ba2+"}, {"CaCO3", "Ca2+"}, {"Ag2CO3", "Ag+"}, {"PbCO3", "Pb2+"}, {"CuCO3", "Cu2+"}, {"ZnCO3", "Zn2+"}};
        for (String[] k : carb) {
            double p = get(ppt, k[0]), h = get(aq, "H+");
            if (p > 0 && h > 0) {
                double n = Math.min(p, h);
                take(ppt, k[0], n);
                take(aq, "H+", n);
                put(aq, k[1], n);
                fizz("CO2");
                see("The precipitate dissolves with effervescence.");
                mean("The precipitate was a carbonate (CO₃²⁻ present).");
                eq("carbonate + 2H⁺ → salt + CO₂(g) + H₂O(l)");
                c = true;
            }
        }
        String[][] hyd = {{"Cu(OH)2", "Cu2+"}, {"Fe(OH)2", "Fe2+"}, {"Fe(OH)3", "Fe3+"}, {"Zn(OH)2", "Zn2+"}, {"Al(OH)3", "Al3+"},
                {"Pb(OH)2", "Pb2+"}, {"Mg(OH)2", "Mg2+"}, {"Ca(OH)2", "Ca2+"}, {"Ag2O", "Ag+"}};
        for (String[] k : hyd) {
            double p = get(ppt, k[0]), h = get(aq, "H+");
            if (p > 0 && h > 0) {
                double n = Math.min(p, h);
                take(ppt, k[0], n);
                take(aq, "H+", n);
                put(aq, k[1], n);
                see("The precipitate dissolves in the acid.");
                mean("Metal hydroxides are bases: they are neutralised by acids.");
                c = true;
            }
        }
        if (get(ppt, "BaSO4") > 0 && get(aq, "H+") > 0 && !seenContains("does not dissolve")) {
            see("The white precipitate does not dissolve in the acid.");
            mean("BaSO₄ is insoluble in acid: SO₄²⁻ confirmed.");
        }
        return c;
    }

    private boolean redox() {
        boolean c = false;
        if (get(aq, "MnO4-") > 0 && get(aq, "Fe2+") > 0) {
            double n = Math.min(get(aq, "MnO4-"), get(aq, "Fe2+") / 5);
            if (n <= 0) n = get(aq, "MnO4-");
            take(aq, "MnO4-", n);
            double fe = Math.min(get(aq, "Fe2+"), 5 * n);
            take(aq, "Fe2+", fe);
            put(aq, "Fe3+", fe);
            see("The purple colour of the permanganate disappears; the solution becomes pale yellow.");
            mean("Fe²⁺ is a reducing agent: it is oxidised to Fe³⁺.");
            eq("MnO₄⁻ + 5Fe²⁺ + 8H⁺ → Mn²⁺ + 5Fe³⁺ + 4H₂O");
            c = true;
        }
        if (get(aq, "MnO4-") > 0 && get(aq, "I-") > 0) {
            double n = Math.min(get(aq, "MnO4-"), get(aq, "I-"));
            take(aq, "MnO4-", n);
            take(aq, "I-", n);
            put(aq, "I2", n);
            see("The purple colour goes and the solution turns brown.");
            mean("Iodine is formed: I⁻ is oxidised by the permanganate.");
            eq("2MnO₄⁻ + 10I⁻ + 16H⁺ → 2Mn²⁺ + 5I₂ + 8H₂O");
            c = true;
        }
        if (get(aq, "Fe3+") > 0 && get(aq, "I-") > 0) {
            double n = Math.min(get(aq, "Fe3+"), get(aq, "I-"));
            take(aq, "Fe3+", n);
            take(aq, "I-", n);
            put(aq, "Fe2+", n);
            put(aq, "I2", n / 2);
            see("The solution turns brown.");
            mean("Fe³⁺ oxidises I⁻ to iodine (Fe³⁺ is an oxidising agent).");
            eq("2Fe³⁺ + 2I⁻ → 2Fe²⁺ + I₂");
            c = true;
        }
        if (get(aq, "H2O2") > 0 && get(aq, "I-") > 0 && get(aq, "H+") > 0) {
            double n = Math.min(get(aq, "H2O2"), get(aq, "I-"));
            take(aq, "H2O2", n);
            take(aq, "I-", n);
            put(aq, "I2", n / 2);
            see("The solution turns brown.");
            mean("H₂O₂ oxidises iodide ions to iodine.");
            eq("H₂O₂ + 2I⁻ + 2H⁺ → I₂ + 2H₂O");
            c = true;
        }
        if (get(aq, "MnO4-") > 0 && get(aq, "H2O2") > 0) {
            double n = Math.min(get(aq, "MnO4-"), get(aq, "H2O2"));
            take(aq, "MnO4-", n);
            take(aq, "H2O2", n);
            fizz("O2");
            see("The purple colour disappears with effervescence.");
            mean("H₂O₂ is oxidised to oxygen by the permanganate.");
            eq("2MnO₄⁻ + 5H₂O₂ + 6H⁺ → 2Mn²⁺ + 5O₂ + 8H₂O");
            c = true;
        }
        if (starch && get(aq, "I2") > 0 && !seenContains("blue-black")) {
            see("A blue-black colour appears.");
            mean("Iodine is present (starch test for iodine).");
            c = false; // colour only; no change in amounts
        }
        return c;
    }

    private boolean peroxide(boolean heated) {
        if (get(aq, "H2O2") > 0 && get(solid, "MnO2") > 0) {
            take(aq, "H2O2", get(aq, "H2O2"));
            fizz("O2");
            see("Rapid effervescence; the black solid remains unchanged.");
            mean("MnO₂ catalyses the decomposition of H₂O₂; the gas is oxygen.");
            eq("2H₂O₂(aq) → 2H₂O(l) + O₂(g)   (MnO₂ catalyst)");
            return true;
        }
        if (heated && get(aq, "H2O2") > 0) {
            take(aq, "H2O2", get(aq, "H2O2") / 2);
            fizz("O2");
            see("Slow effervescence as the hydrogen peroxide warms.");
            mean("H₂O₂ decomposes on heating, giving oxygen.");
            eq("2H₂O₂ → 2H₂O + O₂");
        }
        return false;
    }

    private void heatSolution() {
        boolean any = false;
        if (get(aq, "NH4+") > 0 && get(aq, "OH-") > 0) {
            double n = Math.min(get(aq, "NH4+"), get(aq, "OH-"));
            take(aq, "NH4+", n);
            take(aq, "OH-", n);
            fizz("NH3");
            see("A colourless gas with a choking (pungent) smell is given off.");
            mean("NH₄⁺ present: ammonia gas is released by warm alkali — test it with damp red litmus.");
            eq("NH₄⁺(aq) + OH⁻(aq) → NH₃(g) + H₂O(l)");
            any = true;
        }
        if (get(ppt, "PbCl2") > 0) {
            double p = get(ppt, "PbCl2");
            take(ppt, "PbCl2", p);
            put(aq, "Pb2+", p);
            put(aq, "Cl-", 2 * p);
            see("The white precipitate dissolves on warming (it will reappear as crystals on cooling).");
            mean("Lead(II) chloride is soluble in hot water: Pb²⁺ confirmed.");
            any = true;
        }
        if (get(ppt, "Fe(OH)2") > 0) {
            see("The green precipitate starts to turn brown at the surface.");
            mean("Fe(OH)₂ is slowly oxidised by air to Fe(OH)₃.");
            any = true;
        }
        if (!any && get(aq, "H2O2") <= 0) see("The solution warms up and boils; no other change.");
    }

    private void heatDry() {
        boolean any = false;
        if (solid.isEmpty() && ppt.isEmpty()) {
            see("The tube is empty, so nothing happens.");
            return;
        }
        if (take(solid, "NH4Cl", get(solid, "NH4Cl")) > 0) {
            fizz("NH4CL_FUMES");
            see("Dense white fumes; a white solid (sublimate) collects on the cooler part of the tube.");
            mean("Ammonium chloride sublimes (it dissociates to NH₃ and HCl, which recombine on cooling).");
            eq("NH₄Cl(s) ⇌ NH₃(g) + HCl(g)");
            any = true;
        }
        if (take(solid, "CuSO4.5H2O", get(solid, "CuSO4.5H2O")) > 0) {
            put(solid, "CuSO4", 2);
            fizz("H2O");
            see("The blue crystals turn to a white powder; droplets of a colourless liquid condense near the mouth.");
            mean("Water of crystallisation is driven off.");
            eq("CuSO₄·5H₂O(s) → CuSO₄(s) + 5H₂O(g)");
            any = true;
        }
        if (take(solid, "CuCO3", get(solid, "CuCO3")) > 0) {
            put(solid, "CuO", 2);
            fizz("CO2");
            see("The green solid turns black; a colourless gas is given off.");
            mean("Copper(II) carbonate decomposes to black copper(II) oxide and CO₂.");
            eq("CuCO₃(s) → CuO(s) + CO₂(g)");
            any = true;
        }
        if (take(solid, "NaHCO3", get(solid, "NaHCO3")) > 0) {
            put(solid, "Na2CO3", 1);
            fizz("CO2");
            see("A colourless gas is given off and droplets of liquid condense at the mouth; a white solid remains.");
            mean("Hydrogencarbonates decompose on heating, giving CO₂ and water.");
            eq("2NaHCO₃(s) → Na₂CO₃(s) + CO₂(g) + H₂O(g)");
            any = true;
        }
        if (take(solid, "Pb(NO3)2", get(solid, "Pb(NO3)2")) > 0) {
            put(solid, "PbO", 2);
            fizz("NO2");
            see("The crystals crackle (decrepitate); a brown gas is given off and a yellow residue forms.");
            mean("A heavy-metal trioxonitrate(V) decomposes, giving NO₂ and O₂.");
            eq("2Pb(NO₃)₂(s) → 2PbO(s) + 4NO₂(g) + O₂(g)");
            any = true;
        }
        if (take(solid, "Mg", get(solid, "Mg")) > 0) {
            put(solid, "MgO", 2);
            see("The magnesium burns with a dazzling white flame, leaving a white ash.");
            mean("Magnesium burns in air to form magnesium oxide.");
            eq("2Mg(s) + O₂(g) → 2MgO(s)");
            any = true;
        }
        if (get(solid, "Cu") > 0) {
            see("The copper becomes coated with a black layer.");
            mean("Copper is oxidised in air to black copper(II) oxide.");
            eq("2Cu + O₂ → 2CuO");
            any = true;
        }
        if (get(solid, "CaCO3") > 0) {
            see("No visible change: a Bunsen flame is not hot enough to decompose much calcium carbonate in a test tube.");
            mean("CaCO₃ needs very strong heat (in a lime kiln) to give CaO and CO₂.");
            any = true;
        }
        if (get(solid, "Na2CO3") > 0 && !any) {
            see("No change: sodium carbonate is not decomposed by heat.");
            mean("Group I carbonates (except Li₂CO₃) are stable to heat.");
            any = true;
        }
        if (!any) see("No visible change.");
    }

    private void gasTest(String test) {
        String g = gas;
        switch (test) {
            case "Glowing splint":
                if (g.equals("O2") || g.equals("NO2")) {
                    see("The glowing splint relights.");
                    mean(g.equals("O2") ? "Oxygen." : "Oxygen is present in the gas mixture.");
                } else if (g.equals("H2")) {
                    see("The glowing splint does not relight (there may be a faint pop).");
                } else {
                    see("The glowing splint goes out.");
                }
                break;
            case "Burning splint":
                if (g.equals("H2")) {
                    see("The gas burns with a squeaky 'pop'.");
                    mean("Hydrogen.");
                } else if (g.equals("O2")) {
                    see("The splint burns more brightly.");
                    mean("The gas supports combustion: oxygen.");
                } else {
                    see("The burning splint is put out.");
                    mean(g.equals("CO2") ? "Consistent with CO₂ (does not support burning)." : "The gas does not support burning.");
                }
                break;
            case "Limewater":
                if (g.equals("CO2")) {
                    see("The limewater turns milky (white precipitate).");
                    mean("Carbon(IV) oxide, CO₂.");
                    eq("Ca(OH)₂(aq) + CO₂(g) → CaCO₃(s) + H₂O(l)");
                } else {
                    see("The limewater stays clear.");
                    mean("Not CO₂.");
                }
                break;
            case "Damp red litmus paper":
                if (g.equals("NH3") || g.equals("NH4CL_FUMES")) {
                    see("The damp red litmus paper turns blue.");
                    mean("An alkaline gas: ammonia, NH₃.");
                } else {
                    see("No change in the red litmus paper.");
                }
                break;
            case "Damp blue litmus paper":
                if (g.equals("CO2")) {
                    see("The blue litmus turns faintly red.");
                    mean("A weakly acidic gas (CO₂ forms carbonic acid).");
                } else if (g.equals("NO2") || g.equals("NO")) {
                    see("The blue litmus turns red.");
                    mean("An acidic gas: nitrogen(IV) oxide.");
                } else if (g.equals("NH4CL_FUMES")) {
                    see("The paper turns red at the top and blue lower down.");
                    mean("HCl and NH₃ diffuse at different rates (NH₃ is lighter and faster).");
                } else {
                    see("No change in the blue litmus paper.");
                }
                break;
            case "Glass rod dipped in conc. HCl":
                if (g.equals("NH3")) {
                    see("Dense white fumes form around the rod.");
                    mean("Ammonia (it forms ammonium chloride).");
                    eq("NH₃(g) + HCl(g) → NH₄Cl(s)");
                } else {
                    see("No white fumes.");
                }
                break;
            case "Anhydrous copper(II) sulphate":
                if (g.equals("H2O")) {
                    see("The white powder turns blue.");
                    mean("Water (steam) is present.");
                } else {
                    see("No change.");
                }
                break;
            default: // smell
                if (g.equals("NH3")) see("A choking, pungent smell.");
                else if (g.equals("NO2") || g.equals("NO")) see("An irritating, sharp smell. (Brown nitrogen(IV) oxide is poisonous.)");
                else if (g.equals("NH4CL_FUMES")) see("A slight pungent smell.");
                else see("No smell (odourless gas).");
                break;
        }
    }

    // ---------- what the tube looks like ----------

    /** Is the solution acidic (−1), neutral (0) or alkaline (+1)? */
    int acidity() {
        double acid = get(aq, "H+");
        double base = get(aq, "OH-") + get(aq, "NH3") + get(aq, "LIME") + get(aq, "CO3") * 0.5;
        if (acid > 0.01) return -1;
        if (base > 0.01) return 1;
        return 0;
    }

    /** Colour of the solution as ARGB, or 0 if colourless. */
    int liquidColour() {
        if (liquid <= 0) return 0;
        if (starch && get(aq, "I2") > 0) return 0xFF1B1B4D;
        if (get(aq, "MnO4-") > 0) return 0xFF7B1FA2;
        if (get(aq, "I2") > 0) return 0xFF9C5A1E;
        if (get(aq, "CUAMMINE") > 0) return 0xFF1E3FBF;
        if (indicator != null) {
            int a = acidity();
            switch (indicator) {
                case "litmus": return a < 0 ? 0xFFE53935 : a > 0 ? 0xFF3949AB : 0xFF8E5AA8;
                case "phenolphthalein": if (a > 0) return 0xFFE91E8C; break;
                case "methyl orange": return a < 0 ? 0xFFE53935 : a > 0 ? 0xFFFBC02D : 0xFFFB8C00;
                default: return a < 0 ? 0xFFEF5350 : a > 0 ? 0xFF5E35B1 : 0xFF43A047; // universal
            }
        }
        if (get(aq, "Cu2+") > 0) return 0xFF64B5F6;
        if (get(aq, "Fe3+") > 0) return 0xFFE0B04A;
        if (get(aq, "Fe2+") > 0) return 0xFFC5E1A5;
        return 0;
    }

    /** Colour of the main precipitate, or 0. */
    int precipitateColour() {
        String[][] colours = {{"Cu(OH)2", "FF2F7FD8"}, {"Fe(OH)2", "FF6B8E3A"}, {"Fe(OH)3", "FFA0522D"}, {"Ag2O", "FF6D4C41"},
                {"AgI", "FFF2E07A"}, {"PbI2", "FFFFD600"}, {"Ag2CO3", "FFF5EBB0"}, {"CuCO3", "FF4DB6AC"}, {"Cu", "FFB5562B"},
                {"Ag", "FF9E9E9E"}, {"Pb", "FF78787E"}, {"Zn", "FF8A8F96"}, {"Fe", "FF424242"}};
        for (String[] c : colours) if (get(ppt, c[0]) > 0) return (int) Long.parseLong(c[1], 16);
        for (Map.Entry<String, Double> e : ppt.entrySet()) if (e.getValue() > 0) return 0xFFF5F5F5; // white precipitates
        return 0;
    }

    /** Colour of the undissolved solid, or 0. */
    int solidColour() {
        String[][] colours = {{"CuSO4.5H2O", "FF1E88E5"}, {"CuCO3", "FF26A69A"}, {"CuO", "FF212121"}, {"MnO2", "FF263238"},
                {"PbO", "FFF9A825"}, {"Cu", "FFC0612F"}, {"Mg", "FFB0BEC5"}, {"Zn", "FF90A4AE"}};
        for (String[] c : colours) if (get(solid, c[0]) > 0) return (int) Long.parseLong(c[1], 16);
        for (Map.Entry<String, Double> e : solid.entrySet()) if (e.getValue() > 0) return 0xFFF5F5F5;
        return 0;
    }

    /** Colour of a coloured gas above the liquid, or 0. */
    int gasColour() {
        if ("NO2".equals(gas) || "NO".equals(gas)) return 0xAA8D3B12;
        if ("NH4CL_FUMES".equals(gas)) return 0x99FFFFFF;
        return 0;
    }

    // ---------- helpers ----------

    private Set<String> metalsPresent() {
        Set<String> m = new LinkedHashSet<>();
        String[][] map = {{"Na+", "Na"}, {"K+", "K"}, {"Ca2+", "Ca"}, {"LIME", "Ca"}, {"Cu2+", "Cu"}, {"CUAMMINE", "Cu"},
                {"Ba2+", "Ba"}, {"Pb2+", "Pb"}, {"Zn2+", "Zn"}, {"Al3+", "Al"}, {"Fe2+", "Fe"}, {"Fe3+", "Fe"}, {"Mg2+", "Mg"},
                {"NH4+", "NH4"}};
        for (String[] k : map) if (get(aq, k[0]) > 0) m.add(k[1]);
        String[][] solids = {{"Cu(OH)2", "Cu"}, {"CuCO3", "Cu"}, {"BaSO4", "Ba"}, {"BaCO3", "Ba"}, {"CaCO3", "Ca"},
                {"Ca(OH)2", "Ca"}, {"PbCl2", "Pb"}, {"PbI2", "Pb"}, {"PbSO4", "Pb"}, {"Na2CO3", "Na"}, {"NaHCO3", "Na"},
                {"CuSO4", "Cu"}, {"CuSO4.5H2O", "Cu"}, {"Pb(NO3)2", "Pb"}, {"NH4Cl", "NH4"}};
        for (String[] k : solids) if (get(ppt, k[0]) > 0 || get(solid, k[0]) > 0) m.add(k[1]);
        return m;
    }

    private void fizz(String g) {
        gas = g;
        fizzing = true;
    }

    private void see(String s) {
        if (cur != null && !cur.seen.contains(s)) cur.seen.add(s);
    }

    private void mean(String s) {
        if (cur != null && !cur.means.contains(s)) cur.means.add(s);
    }

    private void eq(String s) {
        if (cur != null && !cur.equations.contains(s)) cur.equations.add(s);
    }

    private boolean seenContains(String s) {
        if (cur == null) return false;
        for (String x : cur.seen) if (x.contains(s)) return true;
        return false;
    }

    private void finish() {
        if (cur.seen.isEmpty()) cur.seen.add("No visible change.");
        log.add(cur);
        cur = null;
    }

    static double get(Map<String, Double> m, String k) {
        Double v = m.get(k);
        return v == null ? 0 : v;
    }

    static void put(Map<String, Double> m, String k, double v) {
        m.put(k, get(m, k) + v);
    }

    /** Removes up to v of k and returns how much was removed. */
    static double take(Map<String, Double> m, String k, double v) {
        double have = get(m, k);
        double n = Math.min(have, v);
        if (have - n <= 1e-9) m.remove(k);
        else m.put(k, have - n);
        return n;
    }

    private static String name(String symbol) {
        switch (symbol) {
            case "Mg": return "magnesium";
            case "Zn": return "zinc";
            case "Cu": return "copper";
            case "Pb": return "lead";
            case "Ag": return "silver";
            case "Fe": return "iron";
            default: return symbol;
        }
    }

    /** "Sodium hydroxide" → "sodium hydroxide", but "KI" stays. */
    static String lowerFirst(String s) {
        if (s.length() < 2 || !Character.isLowerCase(s.charAt(1))) return s;
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String ion(String s) {
        switch (s) {
            case "Cu2+": return "Cu²⁺";
            case "Zn2+": return "Zn²⁺";
            case "Mg2+": return "Mg²⁺";
            case "Pb2+": return "Pb²⁺";
            case "Ag+": return "Ag⁺";
            case "Fe2+": return "Fe²⁺";
            case "Fe3+": return "Fe³⁺";
            case "Al3+": return "Al³⁺";
            case "Ca2+": return "Ca²⁺";
            default: return s;
        }
    }

    // ---------- unknown salts for the practical ----------

    /** name, cation species, anion species, cation label, anion label */
    static final String[][] SALTS = {
            {"CuSO₄", "Cu2+", "SO4", "Cu²⁺", "SO₄²⁻"}, {"CuCl₂", "Cu2+", "Cl-", "Cu²⁺", "Cl⁻"},
            {"FeSO₄", "Fe2+", "SO4", "Fe²⁺", "SO₄²⁻"}, {"FeCl₃", "Fe3+", "Cl-", "Fe³⁺", "Cl⁻"},
            {"ZnSO₄", "Zn2+", "SO4", "Zn²⁺", "SO₄²⁻"}, {"ZnCl₂", "Zn2+", "Cl-", "Zn²⁺", "Cl⁻"},
            {"Al₂(SO₄)₃", "Al3+", "SO4", "Al³⁺", "SO₄²⁻"}, {"Pb(NO₃)₂", "Pb2+", "NO3", "Pb²⁺", "NO₃⁻"},
            {"CaCl₂", "Ca2+", "Cl-", "Ca²⁺", "Cl⁻"}, {"NH₄Cl", "NH4+", "Cl-", "NH₄⁺", "Cl⁻"},
            {"(NH₄)₂SO₄", "NH4+", "SO4", "NH₄⁺", "SO₄²⁻"}, {"Na₂CO₃", "Na+", "CO3", "Na⁺", "CO₃²⁻"},
            {"KI", "K+", "I-", "K⁺", "I⁻"}, {"(NH₄)₂CO₃", "NH4+", "CO3", "NH₄⁺", "CO₃²⁻"}};
    static final String[] CATIONS = {"Cu²⁺", "Fe²⁺", "Fe³⁺", "Zn²⁺", "Al³⁺", "Pb²⁺", "Ca²⁺", "NH₄⁺", "Na⁺", "K⁺"};
    static final String[] ANIONS = {"Cl⁻", "SO₄²⁻", "CO₃²⁻", "I⁻", "NO₃⁻"};
}
