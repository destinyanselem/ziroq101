package com.lexden.prep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Marks a typed theory answer against a WAEC/NECO-style marking scheme, point by point, on the phone.
 * It is a rule-based estimate, not an examiner: it looks for the idea in each point (synonyms, word
 * forms, numbers, equations), and applies the habits examiners report: a named term must be spelt
 * correctly, a physical quantity needs its unit, "explain" needs more than a word, and a summary
 * must not be copied from the passage. Plain Java, so it can be tested without a phone.
 *
 * A point may carry a key: groups joined by "&" must all be present; "|" separates alternatives.
 * An alternative is a phrase, "#12.5 cm" (a number, 1% tolerance, with its unit) or "=NaCl" (exact text).
 */
final class Marker {
    static final class Point {
        boolean ok;
        int marks;
        String why = "";
    }

    static final class Part {
        int marks;
        int max;
        Point[] points;
        final List<String> notes = new ArrayList<>();
    }

    private static final Set<String> STOP = new HashSet<>(Arrays.asList(("a an the of to in on at by for from with and or as is are "
            + "was were be been being it its this that these those they them their there he she his her him i we you your our my "
            + "which who whom whose what when where why how if then than so such also can could may might will would shall should "
            + "must do does did have has had into onto over under per each any some all both more most very just only own same other "
            + "about between through during before after above below up down out off again further once here e.g i.e etc eg ie "
            + "called known because due thus hence therefore while since until one shown stated correct answer").split(" ")));
    /** Words that carry little of a point's meaning on their own. */
    private static final Set<String> WEAK = new HashSet<>(Arrays.asList(("provision provide source use used using help helps make makes "
            + "give gives given means type kind form forms process way method good example state name serve serves allow allows "
            + "enable enables become becomes need needs needed needing include including lead leads result results take takes place "
            + "occur occurs cause causes caused people thing amount level large small number ability get gets").split(" ")));
    private static final Set<String> NEG = new HashSet<>(Arrays.asList("not", "no", "never", "cannot", "without", "dont", "doesnt",
            "isnt", "arent", "cant", "wont", "didnt", "neither", "nor", "non"));
    private static final String[] SYNONYMS = {
            "money capital finance funds fund cash credit loan financial", "job employment work occupation employ jobs unemployment",
            "increase rise grow high higher raise more greater greatest faster fast speed quick quickly rapid rapidly improve enhance boost",
            "decrease reduce reduction low lower less fall drop minimise lessen decline slow slower slowly shrink", "disease illness sickness infection infected ailment",
            "lack shortage inadequate insufficient absence scarcity poor deficiency limited", "transport transportation road roads movement carry conveyance",
            "money revenue income earning earnings tax taxes", "clean hygiene sanitation sanitary cleanliness wash washing", "prevent avoid stop control protect protection prevention reduce reduction",
            "kill destroy eliminate eradicate", "enter leave pass flow move movement moving motion", "enclose surround cover contain hold", "burst rupture break", "continue keep remain maintain stay", "purpose reason aim", "function role duty work", "plant crop crops vegetation", "farmer farmers grower", "store storage preserve preservation keep keeping hold save",
            "buy purchase buying", "sell sale market marketing selling", "country nation state national", "leader leadership leaders", "law legislation laws rule rules",
            "vote voting election elections electoral", "right rights entitlement freedom liberty", "fight war conflict violence crisis clash", "peace harmony peaceful",
            "teach educate education enlighten enlightenment awareness orientation sensitise campaign", "force push pull", "hot heat heated warm temperature thermal",
            "big large bulky huge", "strong strength firm rigid", "remove removal extract separate separation eliminate removed", "join combine bond bonded unite united union",
            "break breakdown decompose decomposition split", "energy power fuel", "begin start commence origin", "end finish complete completion stop",
            "child children young offspring baby", "male man men boy", "female woman women girl", "human man people person persons individual individuals citizen citizens",
            "body organism animal", "eat feed feeding consume ingest", "food nutrition nourishment feed nutrient nutrients", "cost expense price expensive costly", "cheap inexpensive low",
            "equal same identical constant uniform", "different differ distinct unequal vary varies", "thin narrow", "thick wide broad", "show indicate reveal display",
            "produce production manufacture generate make output yield", "water moisture liquid aqueous", "air oxygen atmosphere", "burn burning combustion ignite", "machine machinery equipment tool tools implement mechanisation",
            "corrupt corruption bribery embezzlement", "honest honesty integrity transparent transparency", "obey obedience comply abide respect", "death die mortality dead", "accident accidents injury injuries",
            "pollute pollution contaminate contamination dirty", "rain rainfall precipitation", "wind air breeze", "soil land ground earth", "erosion erode washed", "steep sloping slope",
            "town city urban cities", "village rural countryside", "protect defend security safety safe guard", "loss lose losing lost waste", "expand expansion swell widen", "contract contraction shrink",
            "absorb absorption take uptake enter", "release released give liberate evolve evolved emit discharge", "attract attraction pull", "repel repulsion", "collide collision collisions hit", "measure measurement",
            "student students pupil pupils", "school college", "often frequent frequently regular regularly", "easy easily simple", "difficult difficulty hard problem problems", "quality standard grade"};
    private static final String[][] OPPOSITES = {
            {"increas", "ris", "high", "more", "rais", "great"}, {"decreas", "fall", "low", "less", "reduc", "drop"},
            {"strong"}, {"weak"}, {"acid"}, {"alkalin", "basic"}, {"exothermic"}, {"endothermic"}, {"cathod"}, {"anod"},
            {"oxidis", "oxidat"}, {"reduct"}, {"gain"}, {"los", "loss", "lost"}, {"positiv"}, {"negativ"}, {"import"}, {"export"},
            {"above"}, {"below"}, {"clockwis"}, {"anticlockwis"}, {"north"}, {"south"}, {"east"}, {"west"}, {"elast"}, {"inelast"},
            {"aerob"}, {"anaerob"}, {"oxygenat"}, {"deoxygenat"}, {"arter"}, {"vein"}, {"solubl"}, {"insolubl"}, {"thick"}, {"thin"}, {"steep"}, {"gentl"}, {"fast"}, {"slow"}, {"hot"}, {"cold"}};
    private static final Map<String, Set<Integer>> SYN = new HashMap<>();
    private static final Map<String, Integer> OPP = new HashMap<>();

    static {
        for (int i = 0; i < SYNONYMS.length; i++) {
            for (String w : SYNONYMS[i].split(" ")) {
                String s = stem(w);
                Set<Integer> g = SYN.get(s);
                if (g == null) {
                    g = new HashSet<>();
                    SYN.put(s, g);
                }
                g.add(i);
            }
        }
        for (int i = 0; i < OPPOSITES.length; i++) for (String w : OPPOSITES[i]) OPP.put(w, i);
    }

    private final Set<String> dictionary;
    /** How many points of the part being marked use each word: shared words say little about one point. */
    private final Map<String, Integer> shared = new HashMap<>();

    /** dictionary: correctly spelt lower-case words; may be empty, and then spelling is not judged. */
    Marker(Set<String> dictionary) {
        this.dictionary = dictionary;
    }

    // ---------- Marking one part ----------

    /**
     * @param each marks for each point; the part's total is capped at marks
     * @param passage the passage the question is based on (for copied answers), or ""
     */
    Part mark(String subject, String question, String[] points, String[] keys, int marks, int each, String answer, String passage) {
        Part out = new Part();
        out.max = marks;
        out.points = new Point[points.length];
        for (int i = 0; i < points.length; i++) out.points[i] = new Point();
        String clean = answer == null ? "" : normal(answer);
        if (clean.trim().isEmpty()) {
            out.notes.add("No answer written.");
            return out;
        }
        if (Pattern.compile("(^|\\s)(u|ur|bcos|bcoz|cos|dis|dat|dey|pls|coz|thru|wit|den)(\\s|$)").matcher(clean.toLowerCase(Locale.ROOT)).find()) {
            out.notes.add("Text-message spelling (u, ur, bcos…) loses marks in WAEC and NECO. Write the full word.");
        }
        List<String> segments = segments(clean);
        List<List<String>> seg = new ArrayList<>();
        for (String s : segments) seg.add(tokens(s));
        List<List<String>> windows = new ArrayList<>(seg);
        List<String> windowText = new ArrayList<>(segments);
        for (int i = 0; i + 1 < seg.size(); i++) {
            List<String> w = new ArrayList<>(seg.get(i));
            w.addAll(seg.get(i + 1));
            windows.add(w);
            windowText.add(segments.get(i) + " " + segments.get(i + 1));
        }
        Set<String> inQuestion = new HashSet<>();
        for (String t : tokens(normal(question))) inQuestion.add(stem(t));
        String ql = question.toLowerCase(Locale.ROOT);
        // "Explain four ..." and not a question that also asks for names or lists.
        boolean explain = Pattern.compile("^\\W*(explain|describe|discuss|outline)\\b").matcher(ql).find()
                && !Pattern.compile("\\b(name|state|list|mention|give)\\b|\\(ii\\)").matcher(ql).find();
        boolean naming = !explain && Pattern.compile("\\b(name|state|list|identify|mention|give|what is the name)\\b").matcher(ql).find();
        // Labels such as "Crop: ..." matter only when the question names several things and the answer uses the labels.
        Set<String> labels = new HashSet<>();
        for (String p : points) {
            String l = label(p);
            if (l != null && contentWords(tokens(l)) > 0 && mostlyIn(l, inQuestion)) labels.add(l);
        }
        boolean usesLabels = false;
        for (String l : labels) if (labels.size() > 1 && coversAll(l, tokens(clean))) usesLabels = true;

        shared.clear();
        for (String p : points) {
            Set<String> seen = new HashSet<>();
            for (String t : tokens(normal(p))) if (seen.add(stem(t))) shared.put(stem(t), shared.containsKey(stem(t)) ? shared.get(stem(t)) + 1 : 1);
        }
        boolean parts = Pattern.compile("\\(ii\\)").matcher(ql).find();
        Hit[] hits = new Hit[points.length];
        int[] used = new int[points.length];
        int[] load = new int[windows.size()];
        for (int i = 0; i < points.length; i++) {
            Point r = out.points[i];
            String key = keys != null && i < keys.length && keys[i] != null ? keys[i].trim() : "";
            String need = null;
            String lab = label(points[i]);
            if (usesLabels && lab != null && labels.contains(lab)) need = lab;
            Hit best = new Hit();
            if (need != null) {
                String body = points[i].replaceFirst("^[^:→]*[:→]\\s*", "");
                for (String stretch : stretches(need, labels, clean)) {
                    Hit h = key.isEmpty() ? auto(body, inQuestion, tokens(stretch), stretch, stretch) : keyed(key, tokens(stretch), stretch, points[i]);
                    if (h.score > best.score) best = h;
                }
                hits[i] = best;
                continue;
            }
            for (int w = 0; w < windows.size(); w++) {
                Hit h = key.isEmpty() ? auto(points[i], inQuestion, windows.get(w), windowText.get(w), clean)
                        : keyed(key, windows.get(w), windowText.get(w), points[i]);
                if (h.score > best.score || h.why != null && best.why == null && h.score >= best.score) {
                    best = h;
                    used[i] = w;
                }
                if (best.score >= 1 && best.misspelt == null) break;
            }
            hits[i] = best;
            if (best.score >= 1) load[used[i]]++;
        }
        // A right result with working shown earns the method marks before it.
        boolean working = Pattern.compile("\\d[^=\\n]*[-+×÷/^(][^=\\n]*=").matcher(clean).find();
        boolean after = false;
        for (int i = points.length - 1; i >= 0; i--) {
            if (!hits[i].numeric) {
                if (!parts) continue;
                after = false;
                continue;
            }
            if (hits[i].score < 1 && after && working) {
                hits[i].score = 1;
                hits[i].unitMissing = null;
            }
            if (hits[i].score >= 1) after = !parts || normal(points[i]).trim().startsWith("=");
            else after = false;
        }

        int got;
        for (int i = 0; i < points.length; i++) {
            Point r = out.points[i];
            Hit best = hits[i];
            if (best.score < 1) {
                r.why = best.why != null ? best.why : best.score >= 0.5 ? "Close, but key words are missing." : "Not found in your answer.";
                continue;
            }
            if (best.unitMissing != null && (subject.equals("physics") || subject.equals("chemistry"))) {
                r.why = "The value is right but the unit (" + best.unitMissing + ") is missing, so the mark is lost.";
                continue;
            }
            if (best.misspelt != null && naming && best.strong <= 3) {
                r.why = "Spelling: you wrote “" + best.misspelt + "”. A wrongly spelt technical term earns no mark.";
                continue;
            }
            boolean bare = load[used[i]] > 1 ? best.words / (double) load[used[i]] < 1.6 || !SAYS.matcher(windowText.get(used[i]).toLowerCase(Locale.ROOT)).find() : best.words < 3;
            if (explain && best.strong > 0 && !best.numeric && bare) {
                r.marks = each / 2;
                r.why = "You only named it" + (r.marks > 0 ? " (" + r.marks + " of " + each + " marks)" : "") + ". “Explain” and “describe” need a full statement.";
                continue;
            }
            if (!passage.isEmpty() && lifted(clean, passage) >= 14) {
                r.why = "This was copied word for word from the passage. Use your own words.";
                continue;
            }
            r.ok = true;
            r.marks = each;
            r.why = best.misspelt != null ? "Correct idea. Check the spelling of “" + best.misspelt + "”." : "Point made.";
        }
        // "Explain four ..." is marked on four answers, however many are written.
        int[] best = new int[points.length];
        for (int i = 0; i < points.length; i++) best[i] = out.points[i].marks;
        Arrays.sort(best);
        got = 0;
        int most = Math.max(1, (marks + each - 1) / each);
        for (int i = 0; i < Math.min(most, best.length); i++) got += best[best.length - 1 - i];
        out.marks = Math.min(marks, got);
        return out;
    }

    /** Words that turn a list of names into a statement. */
    private static final Pattern SAYS = Pattern.compile("\\b(is|are|was|were|be|has|have|had|can|could|will|would|may|does|do|did|because|since|so|when|which|that|who|it|they|by|to|not|if|"
            + "\\w{3,}(?:es|ed))\\b");

    /** How one stretch of the answer compares with one point. */
    private static final class Hit {
        double score;
        String misspelt;
        String unitMissing;
        String why;
        int words;
        int strong;
        boolean numeric;
    }

    private Hit keyed(String key, List<String> window, String text, String point) {
        Hit h = new Hit();
        h.words = contentWords(window);
        if (key.startsWith("~")) {
            h.strong = 1;
            h.score = Pattern.compile(key.substring(1)).matcher(text.toLowerCase(Locale.ROOT).replace('\n', ' ')).find() ? 1 : 0;
            return h;
        }
        String[] groups = key.split("&");
        int ok = 0;
        for (String g : groups) {
            boolean found = false;
            String bad = null;
            String unit = null;
            for (String alt : g.split("\\|")) {
                alt = alt.trim();
                if (alt.isEmpty()) continue;
                if (alt.startsWith("#")) {
                    Matcher m = NUMBER.matcher(normal(alt.substring(1)));
                    if (!m.find()) continue;
                    double want = value(m);
                    String u = normal(alt.substring(1)).substring(m.end()).trim();
                    int n = findNumber(text, want, u);
                    if (n > 0) {
                        found = true;
                        h.numeric = true;
                        unit = n == 2 && !u.isEmpty() ? u : null;
                        if (unit == null) break;
                    }
                } else if (alt.startsWith("=")) {
                    if (squash(text).contains(squash(normal(alt.substring(1))))) {
                        found = true;
                        break;
                    }
                } else {
                    String miss = null;
                    boolean all = true;
                    for (String t : tokens(normal(alt))) {
                        String m = find(t, window, false);
                        if (m == null) {
                            all = false;
                            break;
                        }
                        if (!m.isEmpty()) miss = m;
                    }
                    if (all) {
                        found = true;
                        bad = miss;
                        if (miss == null) break;
                    }
                }
            }
            if (found) {
                ok++;
                h.strong++;
                if (bad != null) h.misspelt = bad;
                if (unit != null) h.unitMissing = unit;
            }
        }
        h.score = ok == groups.length ? 1 : 0.9 * ok / groups.length;
        if (h.score >= 1 && !key.contains("#") && opposite(tokens(normal(point)), window)) {
            h.score = 0.5;
            h.why = "This says the opposite of the point.";
        }
        if (h.score >= 1 && groups.length == 2 && swapped(point, groups, window)) {
            h.score = 0.5;
            h.why = "The two sides are the wrong way round.";
        }
        return h;
    }

    /** "Rigid: hard to amend; flexible: easy to amend" answered with the two sides exchanged. */
    private static boolean swapped(String point, String[] groups, List<String> window) {
        String[] halves = normal(point).split(";");
        if (halves.length != 2) return false;
        List<String> a = tokens(halves[0]), b = tokens(halves[1]);
        if (a.isEmpty() || b.isEmpty() || stem(a.get(0)).equals(stem(b.get(0)))) return false;
        int la = place(a.get(0), window), lb = place(b.get(0), window), ga = first(groups[0], window), gb = first(groups[1], window);
        if (la < 0 || lb < 0 || ga < 0 || gb < 0 || Math.min(ga, gb) < Math.min(la, lb)) return false;
        return la < lb ? gb < lb && ga > lb : ga < la && gb > la;
    }

    private static int place(String word, List<String> window) {
        for (int i = 0; i < window.size(); i++) if (stem(window.get(i)).equals(stem(word))) return i;
        return -1;
    }

    private static int first(String group, List<String> window) {
        int best = -1;
        for (String alt : group.split("\\|")) {
            List<String> t = tokens(normal(alt.trim()));
            int at = t.isEmpty() ? -1 : place(t.get(0), window);
            if (at >= 0 && (best < 0 || at < best)) best = at;
        }
        return best;
    }

    // ---------- Points without a key ----------

    private Hit auto(String point, Set<String> inQuestion, List<String> window, String text, String whole) {
        String p = normal(point);
        if ((p.contains("→") || p.contains("⇌")) && equation(p.split(";")[0]) != null) {
            Hit h = new Hit();
            h.numeric = true;
            int found = 0;
            String[] all = p.split(";\\s*");
            for (String one : all) if (sameEquation(one, whole)) found++;
            h.score = found == all.length ? 1 : 0.9 * found / all.length;
            if (h.score < 1 && whole.matches("(?s).*(→|⇌).*")) h.why = "The equation is not the same: check formulae and balancing.";
            return h;
        }
        p = p.replace("→", ", ");
        String bare = p.replaceAll("\\([^)]*\\)", " ");
        if (!isCalculation(bare) && isCalculation(p) && bare.matches("(?s).*\\d.*")) p = bare;
        if (isCalculation(p) || p.matches("(?s)^\\s*[A-Za-zθλρμ]{1,3}[₀-₉0-9]?\\s*=\\s*\\S.*") && !p.matches("(?s).*[a-z]{4}.*[a-z]{4}.*")) return calculation(p, text, whole);
        Hit contrast = contrast(p, inQuestion, whole);
        if (contrast != null) return contrast;
        Hit best = new Hit();
        if (!p.contains(":") && !p.contains(";") && p.indexOf('/') > 0 && tokens(p).size() <= 5) {
            for (String alt : p.replaceAll("\\([^)]*\\)", " ").split("/")) {
                Hit h = wording(alt, alt, inQuestion, window);
                if (h.score > best.score && h.strong > 0) best = h;
            }
        }
        for (String alt : p.split("\\s+/\\s+|;\\s*OR\\s+|\\s+OR\\s+")) {
            Hit h = wording(alt, p, inQuestion, window);
            if (h.score > best.score || best.words == 0) best = h;
        }
        return best;
    }

    private Hit wording(String alt, String point, Set<String> inQuestion, List<String> window) {
        String lab = label(alt);
        String body = lab == null ? alt : alt.substring(Math.max(alt.indexOf(':'), alt.indexOf('→')) + 1);
        List<String> inside = new ArrayList<>();
        Matcher m = Pattern.compile("\\(([^)]*)\\)").matcher(body);
        while (m.find()) inside.add(m.group(1).replaceAll("^(e\\.g\\.?|i\\.e\\.?|or)\\s*", ""));
        String outer = body.replaceAll("\\([^)]*\\)", " ").trim();
        Hit h = cover(outer, inQuestion, window);
        if (lab != null && !mostlyIn(lab, inQuestion)) {
            Hit g = cover(lab + " " + outer, inQuestion, window);
            if (g.score > h.score) h = g;
        }
        for (String in : inside) {
            if (body.contains("(or ") && squash(in).length() > 5 && squash(String.join(" ", window)).contains(squash(String.join(" ", tokens(in))))) {
                h.score = 1;
                h.strong = 1;
                h.numeric = true;
                return h;
            }
            for (String item : in.split(",|;| or |/")) {
                List<String> t = tokens(item);
                if (t.isEmpty() || in.matches(".*\\d.*") && !item.matches(".*[a-zA-Z]{4}.*")) continue;
                Hit g = cover(item, inQuestion, window);
                if (g.score > h.score && g.strong > 0) h = g;
            }
        }
        if (h.score >= 1) {
            boolean n1 = negated(tokens(outer)), n2 = negated(window);
            if (n1 != n2 && n2 != negated(tokens(point)) && window.size() < 14) {
                h.score = 0.5;
                h.why = "This says the opposite of the point.";
            } else if (opposite(tokens(outer), window) || window.contains("away") && !tokens(point).contains("away") && window.size() < 14) {
                h.score = 0.5;
                h.why = "This says the opposite of the point.";
            }
        }
        return h;
    }

    /** "Arteries have ...; veins have ...": what is said must be said of the right one. Null if not a contrast. */
    private Hit contrast(String p, Set<String> inQuestion, String whole) {
        String[] half = p.replaceAll("\\([^)]*\\)", " ").split(";|\\bwhile\\b|\\bwhereas\\b|\\bbut\\b");
        if (half.length != 2) return null;
        String[] subject = new String[2];
        for (int i = 0; i < 2; i++) {
            for (String t : tokens(half[i])) {
                if (inQuestion.contains(stem(t)) && !STOP.contains(t) && !WEAK.contains(t)) {
                    boolean other = false;
                    for (String o : tokens(half[1 - i])) if (stem(o).equals(stem(t))) other = true;
                    if (!other) {
                        subject[i] = t;
                        break;
                    }
                }
            }
            if (subject[i] == null) return null;
        }
        Hit best = new Hit();
        int good = 0, wrong = 0;
        String[] clauses = whole.split("[.;,\\n]\\s*|\\b(?:while|whereas|but|although|unlike|and|as)\\b");
        for (int i = 0; i < 2; i++) {
            Hit h = new Hit();
            boolean swapped = false;
            for (int c = 0; c < clauses.length; c++) {
                // "... and bursts" belongs to the clause before it.
                String joined = clauses[c] + (c + 1 < clauses.length && find(subject[0], tokens(clauses[c + 1]), false) == null
                        && find(subject[1], tokens(clauses[c + 1]), false) == null ? " " + clauses[c + 1] : "");
                List<String> w = tokens(joined);
                if (find(subject[i], w, false) != null) {
                    Hit g = wording(half[i], half[i], inQuestion, w);
                    if (g.score > h.score) h = g;
                } else if (find(subject[1 - i], w, false) != null && wording(half[i], half[i], inQuestion, w).score >= 1
                        && wording(half[1 - i], half[1 - i], inQuestion, w).score < 1) {
                    swapped = true;
                }
            }
            if (h.score >= 1) good++;
            else if (swapped) wrong++;
            if (h.score > best.score) best = h;
        }
        best.words = Math.max(best.words, 4);
        if (good == 0) best.score = Math.min(best.score, 0.9);
        else if (good == 1 && (wrong > 0 || find(subject[0], tokens(whole), false) == null || find(subject[1], tokens(whole), false) == null)) {
            best.score = 0.6;
            best.why = wrong > 0 ? "The two are mixed up." : "Say how both of them differ, not only one.";
        }
        return best;
    }

    private Hit cover(String phrase, Set<String> inQuestion, List<String> window) {
        Hit h = new Hit();
        h.words = contentWords(window);
        double total = 0, hit = 0;
        int own = 0, ownHit = 0;
        for (String raw : phrase.split("[\\s,;:]+")) {
            if (raw.isEmpty()) continue;
            // "nose/snout": either word will do.
            String[] options = raw.split("/");
            List<String> alts = new ArrayList<>();
            for (String o : options) alts.addAll(tokens(o).size() == 1 ? tokens(o) : Collections.<String>emptyList());
            if (alts.isEmpty()) alts = tokens(raw);
            if (alts.isEmpty()) continue;
            String first = alts.get(0);
            if (STOP.contains(first) || NEG.contains(first)) continue;
            double weight = WEAK.contains(first) || inQuestion.contains(stem(first)) ? 0.35 : 1 / Math.pow(shared.containsKey(stem(first)) ? shared.get(stem(first)) : 1, 0.6);
            total += weight;
            if (weight == 1) own++;
            for (String a : alts) {
                String r = find(a, window, true);
                if (r != null) {
                    hit += weight;
                    if (weight == 1) ownHit++;
                    if (weight > 0.35) h.strong++;
                    if (!r.isEmpty() && weight > 0.35) h.misspelt = r;
                    break;
                }
            }
        }
        if (total == 0) return h;
        double c = hit / total;
        double needed = total <= 1.4 ? 0.7 : total <= 2.4 ? 0.72 : total <= 3.4 ? 0.58 : 0.5;
        h.score = c >= needed ? 1 : c / needed * 0.95;
        // The words that make this point different from the others must not all be missing.
        if (own > 0 && ownHit == 0) h.score = Math.min(h.score, 0.8);
        return h;
    }

    /** null: not there; "": there; otherwise the student's misspelt form of the word. */
    private String find(String want, List<String> window, boolean synonyms) {
        String ws = stem(want);
        for (String t : window) if (t.equals(want) || stem(t).equals(ws) || related(ws, stem(t))) return "";
        if (synonyms) {
            Set<Integer> g = SYN.get(ws);
            if (g != null) {
                for (String t : window) {
                    Set<Integer> o = SYN.get(stem(t));
                    if (o != null && !Collections.disjoint(g, o)) return "";
                }
            }
        }
        if (want.length() >= 5 && !dictionary.isEmpty()) {
            int allow = want.length() >= 9 ? 2 : 1;
            for (String t : window) {
                if (t.length() < 4 || known(t) || t.charAt(0) != want.charAt(0) && want.length() < 7) continue;
                if (distance(t, want, allow) <= allow || distance(stem(t), ws, 1) <= 1 && ws.length() >= 5) return t;
            }
        }
        return null;
    }

    private boolean known(String word) {
        return dictionary.contains(word) || word.endsWith("s") && dictionary.contains(word.substring(0, word.length() - 1));
    }

    /** Longer words of one family: photosynthesis/photosynthetic. Not sulphate/sulphide. */
    private static boolean related(String a, String b) {
        int n = Math.min(a.length(), b.length());
        if (n < 5) return false;
        int c = 0;
        while (c < n && a.charAt(c) == b.charAt(c)) c++;
        if (c == n && Math.max(a.length(), b.length()) - n <= 5 && !CHEM_END.contains(a.length() > n ? a.substring(n) : b.substring(n))) return true;
        if (n < 6) return false;
        if (c < Math.max(6, (int) Math.ceil(n * 0.8))) return false;
        String x = a.substring(c), y = b.substring(c);
        return !(CHEM_END.contains(x) && CHEM_END.contains(y) && !x.equals(y));
    }

    private static final Set<String> CHEM_END = new HashSet<>(Arrays.asList("at", "it", "id", "ate", "ite", "ide", "ic", "ous", "an", "en", "yn", "on", "in"));

    // ---------- Numbers ----------

    private static final Pattern NUMBER = Pattern.compile(
            "(?<![A-Za-z0-9.])(-?\\d+(?:\\.\\d+)?|-?\\.\\d+)(?:\\s*/\\s*(\\d+(?:\\.\\d+)?))?(?:\\s*[×x*]\\s*10\\s*\\^?\\s*\\(?(-?\\d+)\\)?)?");

    private static double value(Matcher m) {
        double v = Double.parseDouble(m.group(1));
        if (m.group(2) != null && Double.parseDouble(m.group(2)) != 0) v /= Double.parseDouble(m.group(2));
        if (m.group(3) != null) v *= Math.pow(10, Integer.parseInt(m.group(3)));
        return v;
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) <= Math.max(1e-9, Math.abs(b) * 0.0101);
    }

    /** 0: not there; 1: there with its unit (or none is needed); 2: there without the unit. */
    private static int findNumber(String text, double want, String unit) {
        int best = 0;
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            if (!close(value(m), want) && !(m.group(2) != null && close(Double.parseDouble(m.group(1)), want))) continue;
            // A small whole number is everywhere, so it must stand as a result.
            if (unit.isEmpty() && Math.abs(want) <= 20 && want == Math.rint(want)
                    && !text.substring(0, m.start()).matches("(?is).*(=|:|≈|∴|→|\\bis|\\bare|\\bor|\\band|\\bby|\\bbe|,|\\n|^)\\s*\\(?$")) continue;
            if (unit.isEmpty() || hasUnit(text.substring(m.end()), unit)
                    || unit.equals("₦") && text.substring(0, m.start()).trim().matches("(?s).*(₦|N|naira)$")) return 1;
            best = 2;
        }
        return best;
    }

    private static final String[][] UNIT_WORDS = {{"ms-1", "m/s"}, {"ms-2", "m/s2", "m/s/s"}, {"kgm-3", "kg/m3"}, {"gcm-3", "g/cm3"},
            {"moldm-3", "mol/dm3", "m", "molar"}, {"gmol-1", "g/mol", "g"}, {"gdm-3", "g/dm3"}, {"n", "newton"}, {"j", "joule"}, {"w", "watt"},
            {"v", "volt"}, {"a", "amp"}, {"ω", "ohm"}, {"pa", "pascal", "nm-2", "n/m2"}, {"hz", "hertz"}, {"m", "metre", "meter"}, {"s", "sec"}, {"kg", "kilogram"},
            {"g", "gram"}, {"mol", "mole"}, {"°c", "c", "degree"}, {"k", "kelvin"}, {"cm3", "ml", "cc"}, {"dm3", "litre", "l"}, {"%", "percent", "per cent"},
            {"°", "degree", "deg"}, {"days", "day"}, {"years", "yr", "year"}, {"nm-1", "n/m"}, {"kj", "kilojoule"}, {"jkg-1k-1", "j/kgk", "j/kg/k"}, {"nm", "n.m", "newtonmetre"},
            {"km", "kilomet"}, {"cm", "centimet"}, {"c", "coulomb"}, {"f", "farad"}, {"h", "hour", "hr"}, {"min", "minute"}, {"kjmol-1", "kj/mol"}, {"km2", "sqkm"}, {"cm2", "sqcm"}, {"m2", "sqm"}};

    private static boolean hasUnit(String after, String unit) {
        String a = squash(after).replace("^", "").replace("²", "2").replace("³", "3");
        String u = squash(unit).replace("^", "");
        if (a.startsWith(u)) return true;
        for (String[] g : UNIT_WORDS) {
            if (!g[0].equals(u)) continue;
            for (String s : g) if (a.startsWith(s)) return true;
        }
        return false;
    }

    /** A step in a calculation: it has an equals sign, or an arithmetic sign between numbers. */
    static boolean isCalculation(String point) {
        String p = normal(point);
        return p.matches("(?s).*=\\s*[-₦#(]?\\s*\\.?\\d.*") || p.matches("(?s).*\\d\\s*\\)?\\s*[×÷+/−-]\\s*\\(?\\d.*") && !p.matches("(?s).*[a-zA-Z]{4,}.*[a-zA-Z]{4,}.*[a-zA-Z]{4,}.*[a-zA-Z]{4,}.*");
    }

    private Hit calculation(String p, String text, String whole) {
        Hit h = new Hit();
        h.numeric = true;
        h.strong = 1;
        String t = p.replaceAll("\\([^)=]*[a-zA-Z]{3,}[^)]*\\)", " ");
        if (t.indexOf('=') != t.lastIndexOf('=')) t = t.replaceAll("=\\s*[a-zA-Z][^=\\d]*\\d?$", "");
        // "x = 5 or x = -2", "a = 3, d = 4": every value is needed.
        List<String> values = new ArrayList<>();
        Matcher v = Pattern.compile("=\\s*([-₦]?\\s*" + NUM + "[^=,;]*)").matcher(t);
        while (v.find()) if (endsAsValue(v.group(1)) && !v.group(1).trim().equals("0")) values.add(v.group(1));
        boolean several = t.matches("(?s).*=\\s*-?[\\d./]+[^=]{0,8}(\\bor\\b|\\band\\b|,)[^=]*=?.*\\d.*") && values.size() >= 1;
        List<String> want = new ArrayList<>();
        if (several) {
            want.addAll(values);
            Matcher o = Pattern.compile("=\\s*-?[\\d./]+\\s*(?:or|and|,)\\s*(-?[\\d./]+)(?!\\s*[a-zA-Z=])").matcher(t);
            while (o.find()) want.add(o.group(1));
        } else if (!values.isEmpty() && t.trim().endsWith(values.get(values.size() - 1).trim())) {
            want.add(values.get(values.size() - 1));
        }
        if (!want.isEmpty()) {
            boolean all = true;
            for (String w : want) {
                Matcher m = NUMBER.matcher(w.replace("₦", " ").replace("- ", "-"));
                if (!m.find()) continue;
                String unit = w.contains("₦") ? "₦" : unitAfter(w.replace("₦", " ").replace("- ", "-").substring(m.end()));
                int n = findNumber(whole, value(m), unit);
                if (n == 0) all = false;
                if (n == 2) h.unitMissing = unit;
            }
            if (all) {
                h.score = 1;
                return h;
            }
            h.unitMissing = null;
        }
        // An algebra line: the same line, whatever the spacing and whichever side is written first.
        String line = algebra(t.replaceAll("\\b(written|shown|stated|used|formed|correctly)\\b", "").replaceAll("^.*:", ""));
        String have = algebra(whole);
        String[] sides = line.split("=");
        if (have.contains(line) || sides.length == 2 && sides[0].length() + sides[1].length() > 4 && have.contains(sides[1] + "=" + sides[0])) {
            h.score = 1;
            return h;
        }
        // The method: the numbers of the step stand together in the working.
        int eq = t.lastIndexOf('=');
        String lhs = eq < 0 || want.isEmpty() ? t : t.substring(0, eq);
        Set<Double> need = new LinkedHashSet<>();
        boolean telling = false;
        Matcher m = Pattern.compile(NUM).matcher(lhs);
        while (m.find()) {
            double d = Double.parseDouble(m.group());
            need.add(d);
            if (d >= 13 || d != Math.rint(d)) telling = true;
        }
        if (need.size() >= 2 && (telling || need.size() >= 3)) {
            int n = 0;
            for (double w : need) {
                Matcher a = Pattern.compile(NUM).matcher(text);
                while (a.find()) {
                    if (close(Double.parseDouble(a.group()), w)) {
                        n++;
                        break;
                    }
                }
            }
            h.score = n == need.size() ? !want.isEmpty() ? 0.8 : 1 : 0.4 * n / need.size();
            if (h.score == 0.8) h.why = "The working is there but the value is not right.";
        }
        if (h.score < 0.5) h.why = "This step or value was not found.";
        return h;
    }

    private static String algebra(String s) {
        return squash(s).replaceAll("[×^·]", "").replace("π", "pi").replaceAll("[.,]+$", "");
    }

    private static final String NUM = "(?:\\d+(?:\\.\\d+)?|\\.\\d+)";

    /** "12.5 cm" ends a line of working; "3x - 6" is still algebra. */
    private static boolean endsAsValue(String s) {
        Matcher m = NUMBER.matcher(s.replace("₦", " ").replace("- ", "-"));
        if (!m.find()) return false;
        String rest = s.replace("₦", " ").replace("- ", "-").substring(m.end()).trim();
        return !rest.matches("(?s)^(?:[a-zπ√^(]?\\s*[-+×÷*/^(√].*|[xyzkπ√].*)");
    }

    private static String unitAfter(String s) {
        Matcher m = Pattern.compile("^\\s*((?:°\\s*C|°|%|[A-Za-zΩμ]{1,4}\\d?(?:\\s?-\\d|/[a-z]+\\d?)?)(?:\\s[A-Za-z]{1,3}\\s?-\\d)*)(?![A-Za-z])").matcher(s);
        if (!m.find()) return "";
        String u = m.group(1).trim();
        return u.matches("(?i)(or|and|so|is|to|as|per|by|for|of|in|the|parts?|west|east)") ? "" : u;
    }

    // ---------- Chemical equations ----------

    private static boolean sameEquation(String point, String text) {
        String want = equation(point);
        if (want == null) return false;
        for (String line : text.split("\\n|;|,(?=\\s)")) {
            String got = equation(line);
            if (got != null && got.equals(want)) return true;
        }
        String got = equation(text);
        return got != null && got.equals(want);
    }

    /** "2h2+o2>2h2o" with each side's species sorted, or null. */
    private static String equation(String s) {
        String t = s.replaceAll("\\((s|l|g|aq)\\)", "").replaceAll("(?<=[A-Za-z0-9)\\]])\\s*\\((?:balanced|heat|light|any)[^)]*\\)", "");
        t = t.replaceAll("^\\s*\\(?[a-z0-9ivx]{1,3}\\)\\s*", "").replaceAll("^[A-Z]?[a-z ]{4,}:\\s*", "");
        t = t.replaceFirst("⇌|=(?!>)|=>", "→");
        String[] side = t.split("→");
        if (side.length != 2) return null;
        StringBuilder out = new StringBuilder();
        for (String x : side) {
            List<String> species = new ArrayList<>();
            for (String sp : x.split("\\s\\+\\s|\\+(?=\\s*\\d*[A-Z])")) {
                Matcher m = Pattern.compile("\\d*(?:\\s?(?:[A-Z][a-z]?|[()\\[\\]])\\d*)+(?:\\s?\\^?\\d?[+-])?|\\d*e-?").matcher(sp.trim());
                if (m.lookingAt() && (m.end() == sp.trim().length() || !Character.isLetterOrDigit(sp.trim().charAt(m.end())))) species.add(m.group().replaceAll("\\s", "").replace("^", ""));
            }
            if (species.isEmpty() || species.contains("e")) return null;
            Collections.sort(species);
            out.append(species).append('>');
        }
        return out.toString();
    }

    // ---------- Text helpers ----------

    /** One form for the many ways to type the same thing. */
    static String normal(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int sub = "₀₁₂₃₄₅₆₇₈₉".indexOf(c), sup = "⁰¹²³⁴⁵⁶⁷⁸⁹".indexOf(c);
            if (sub >= 0) b.append(sub);
            else if (sup >= 0) {
                if (i > 0 && s.charAt(i - 1) == '0' && i > 1 && s.charAt(i - 2) == '1' || i > 0 && s.charAt(i - 1) == '⁻') b.append(b.length() > 0 && b.charAt(b.length() - 1) == '^' || i > 0 && s.charAt(i - 1) == '⁻' ? "" : "^");
                b.append(sup);
            } else if (c == '⁻' || c == '−' || c == '–') {
                if (c == '⁻' && i > 1 && s.charAt(i - 1) == '0' && s.charAt(i - 2) == '1') b.append('^');
                b.append('-');
            } else if (c == '⁺') b.append('+');
            else if (c == '½') b.append("1/2");
            else if (c == '¼') b.append("1/4");
            else if (c == '¾') b.append("3/4");
            else if (c == '’' || c == '‘') b.append('\'');
            else if (c == '“' || c == '”') b.append('"');
            else b.append(c);
        }
        String t = b.toString().replaceAll("-+>|=>|⟶", "→").replaceAll("(?<=\\d),(?=\\d{3}(\\D|$))", "")
                .replaceAll("(?<![\\d.])(\\d{1,3})[ \\u00a0](\\d{3})(?![\\d.])(?:[ \\u00a0](\\d{3})(?!\\d))?", "$1$2$3");
        t = t.replaceAll("(?<=\\d)\\s+[xX]\\s+(?=\\d|\\()", " × ").replace("*", "×");
        t = t.replaceAll("(?i)\\bright[- ]angles?( to)?\\b(?! triangle)", "perpendicular").replaceAll("(?i)\\bback(ed|ing)? up\\b", "backup").replaceAll("(?i)\\bcan not\\b", "cannot");
        return t.replaceAll("\\bN(?=\\d{3,})", "₦");
    }

    private static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("\\s", "");
    }

    /** Lines, sentences and numbered items. A full stop inside a number does not end a sentence. */
    private static List<String> segments(String s) {
        List<String> out = new ArrayList<>();
        for (String line : s.split("\\n|;")) {
            for (String p : line.split("(?<=[a-zA-Z)][.!?])\\s+|(?<=\\d\\.)\\s+(?=[A-Z])|\\s(?=\\((?:i|ii|iii|iv|v|vi|[a-e1-9])\\)\\s)")) {
                String t = p.replaceFirst("^\\s*(?:\\(?(?:[ivx]{1,4}|[a-e]|\\d)[.)]|[-•*])\\s+", "").trim();
                if (!t.isEmpty()) out.add(t);
            }
        }
        if (out.isEmpty()) out.add(s);
        return out;
    }

    private static final Map<String, String> SPELLINGS = new HashMap<>();
    private static final String[] NUMBER_WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    static {
        String[] pairs = ("color colour center centre meter metre liter litre fiber fibre sulfur sulphur sulfate sulphate sulfide sulphide sulfuric sulphuric "
                + "aluminum aluminium anemia anaemia hemoglobin haemoglobin feces faeces esophagus oesophagus estrogen oestrogen labor labour "
                + "behavior behaviour plow plough defense defence program programme diarrhea diarrhoea fetus foetus leukemia leukaemia "
                + "favor favour neighbor neighbour tetraoxosulfate tetraoxosulphate").split(" ");
        for (int i = 0; i + 1 < pairs.length; i += 2) SPELLINGS.put(pairs[i], pairs[i + 1]);
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        Matcher roman = Pattern.compile("(?<![A-Za-z(])(VIII|VII|VI|IV|III|II)(?![A-Za-z)])").matcher(s);
        StringBuffer b = new StringBuffer();
        while (roman.find()) roman.appendReplacement(b, String.valueOf(1 + Arrays.asList("I", "II", "III", "IV", "V", "VI", "VII", "VIII").indexOf(roman.group(1))));
        s = roman.appendTail(b).toString();
        Matcher m = Pattern.compile("[a-z]+(?:'[a-z]+)?[0-9]*|\\d+(?:\\.\\d+)?").matcher(s.toLowerCase(Locale.ROOT));
        while (m.find()) {
            String t = m.group().replaceAll("'s?$", "").replace("'s", "").replace("'", "");
            if (SPELLINGS.containsKey(t)) t = SPELLINGS.get(t);
            for (int i = 2; i < NUMBER_WORDS.length; i++) if (t.equals(NUMBER_WORDS[i]) || t.equals(NUMBER_WORDS[i] + "s")) t = String.valueOf(i);
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** A light stemmer: enough to join run/runs/running, erode/erosion stay apart (synonyms join those). */
    static String stem(String w) {
        if (w.length() <= 3) return w;
        if (w.length() == 4 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us")) return w.substring(0, 3);
        String t = w.replace("iz", "is");
        // The plural goes first, so that "animals" and "animal" end up the same.
        if (t.length() >= 6 && t.endsWith("s") && !t.endsWith("ss") && !t.endsWith("us") && !t.endsWith("is") && !t.endsWith("ies")) t = t.substring(0, t.length() - 1);
        String[] ends = {"isations", "isation", "ations", "ation", "ingly", "ments", "ment", "nesses", "ness", "ities", "ity", "ings", "ing", "ies", "ied", "ers",
                "ions", "ion", "edly", "ed", "es", "ly", "er", "al", "ic", "s", "e", "y"};
        for (String e : ends) {
            if (t.endsWith(e) && t.length() - e.length() >= (e.equals("ed") || e.equals("ing") ? 3 : 4)) {
                t = t.substring(0, t.length() - e.length());
                if (e.equals("ing") || e.equals("ed") || e.equals("er") || e.equals("ers")) {
                    int n = t.length();
                    if (n >= 4 && t.charAt(n - 1) == t.charAt(n - 2) && "lsz".indexOf(t.charAt(n - 1)) < 0) t = t.substring(0, n - 1);
                }
                break;
            }
        }
        return t.endsWith("e") || t.endsWith("i") || t.endsWith("y") ? t.length() > 4 ? t.substring(0, t.length() - 1) : t : t;
    }

    private static int contentWords(List<String> window) {
        int n = 0;
        for (String t : window) if (!STOP.contains(t)) n++;
        return n;
    }

    /** The label in "Crop: stores food", or null. */
    private static String label(String p) {
        int arrow = p.indexOf(" → ");
        if (arrow > 0 && !p.matches("(?s).*(\\d|[₀-₉]).*") && p.matches("(?s).*[a-z]{3}.*")) return normal(p.substring(0, arrow));
        int c = p.indexOf(':');
        if (c < 1 || c > 40 || c + 2 >= p.length() || p.charAt(c + 1) != ' ' || p.substring(0, c).contains("=")) return null;
        return normal(p.substring(0, c));
    }

    private static boolean mostlyIn(String l, Set<String> stems) {
        List<String> t = tokens(l);
        for (String w : t) if (!STOP.contains(w) && !stems.contains(stem(w))) return false;
        return !t.isEmpty();
    }

    private boolean coversAll(String l, List<String> window) {
        for (String w : tokens(l)) if (!STOP.contains(w) && find(w, window, false) == null) return false;
        return true;
    }

    /** The parts of the answer that speak of this label: from it up to the next label, and clauses naming it alone. */
    private List<String> stretches(String need, Set<String> labels, String whole) {
        List<String> out = new ArrayList<>();
        String[] clause = whole.split("(?<=[,;\\n])|(?<=[a-zA-Z)]\\.)\\s|\\b(?=while |whereas |but )");
        StringBuilder run = null;
        for (String c : clause) {
            List<String> t = tokens(c);
            // The most exact label wins: "Red blood cell" rather than "cell".
            String owner = null;
            for (String l : labels) if (coversAll(l, t) && (owner == null || l.length() > owner.length())) owner = l;
            if (owner != null) {
                if (run != null) out.add(run.toString());
                run = owner.equals(need) ? new StringBuilder(c) : null;
            } else if (run != null) {
                run.append(' ').append(c);
            }
        }
        if (run != null) out.add(run.toString());
        return out;
    }

    private static boolean negated(List<String> t) {
        int n = 0;
        for (String w : t) if (NEG.contains(w)) n++;
        return n % 2 == 1;
    }

    private static boolean opposite(List<String> point, List<String> window) {
        Set<Integer> p = new HashSet<>(), w = new HashSet<>();
        for (String t : point) if (OPP.containsKey(stem(t))) p.add(OPP.get(stem(t)));
        for (String t : window) if (OPP.containsKey(stem(t))) w.add(OPP.get(stem(t)));
        for (int g : p) {
            int other = g % 2 == 0 ? g + 1 : g - 1;
            if (w.contains(other) && !w.contains(g) && !p.contains(other)) return true;
        }
        return false;
    }

    /** The longest run of the student's words that also runs on in the passage. */
    private static int lifted(String answer, String passage) {
        List<String> a = tokens(answer), p = tokens(normal(passage));
        int best = 0;
        int[] prev = new int[p.size() + 1];
        for (int i = 1; i <= a.size(); i++) {
            int[] cur = new int[p.size() + 1];
            for (int j = 1; j <= p.size(); j++) {
                if (a.get(i - 1).equals(p.get(j - 1))) best = Math.max(best, cur[j] = prev[j - 1] + 1);
            }
            prev = cur;
        }
        return best;
    }

    /** Edit distance (with swapped neighbours as one edit), or limit + 1 when it is larger than limit. */
    static int distance(String a, String b, int limit) {
        if (Math.abs(a.length() - b.length()) > limit) return limit + 1;
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int c = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + c);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[a.length()][b.length()];
    }

    // ---------- Essays ----------

    static final class Essay {
        int words;
        int content, organisation, expression, accuracy;
        Point[] contentPoints;
        final List<String> organisationNotes = new ArrayList<>();
        final List<String> expressionNotes = new ArrayList<>();
        final List<String> errors = new ArrayList<>();

        int total() {
            return content + organisation + expression + accuracy;
        }
    }

    static final int ESSAY_WORDS = 450;
    private static final String LINKS = "however|therefore|moreover|furthermore|in addition|firstly|first of all|secondly|thirdly|finally|besides|consequently|"
            + "as a result|on the other hand|in conclusion|for instance|for example|nevertheless|similarly|in the first place|to begin with|"
            + "although|meanwhile|eventually|afterwards|in contrast|more importantly|to conclude|in view of|apart from|suddenly|at last";

    /**
     * Estimates a WAEC essay mark out of 50: Content 10, Organisation 10, Expression 20, Mechanical Accuracy 10.
     * type: formal, informal, article, speech, debate, report or story.
     */
    Essay essay(String type, String[] points, String[] keys, String answer) {
        Essay e = new Essay();
        String text = answer == null ? "" : answer.replace('’', '\'').trim();
        String low = text.toLowerCase(Locale.ROOT);
        List<String> words = new ArrayList<>();
        Matcher wm = Pattern.compile("[A-Za-z]+(?:'[A-Za-z]+)?").matcher(text);
        while (wm.find()) words.add(wm.group());
        e.words = words.size();
        e.contentPoints = new Point[points.length];
        for (int i = 0; i < points.length; i++) e.contentPoints[i] = new Point();
        if (e.words < 30) {
            e.errors.add("There is not enough writing to mark.");
            return e;
        }
        // Content: an idea counts when it is made in a developed paragraph.
        List<String> paragraphs = new ArrayList<>();
        for (String p : text.split("\\n+")) if (p.trim().split("\\s+").length >= 20) paragraphs.add(p);
        int ideas = 0;
        for (int i = 0; i < points.length; i++) {
            for (String p : paragraphs) {
                Part r = mark("english", "", new String[]{points[i]}, new String[]{keys == null ? "" : keys[i]}, 1, 1, p, "");
                if (r.points[0].ok) {
                    e.contentPoints[i].ok = true;
                    break;
                }
            }
            e.contentPoints[i].why = e.contentPoints[i].ok ? "Developed." : "Not found in a developed paragraph.";
            if (e.contentPoints[i].ok) ideas++;
        }
        // Five or six well-developed ideas are a full essay; nobody is expected to raise all of them.
        int full = Math.max(1, Math.min(6, points.length));
        e.content = Math.min(10, Math.round(ideas * 10f / full));
        // Ordinary English is about half small words (the, of, is…). A list of key words is not an essay.
        int small = 0;
        for (String w : words) if (STOP.contains(w.toLowerCase(Locale.ROOT))) small++;
        if (small < 0.22 * e.words) {
            for (Point p : e.contentPoints) {
                p.ok = false;
                p.why = "Key words alone earn nothing.";
            }
            e.content = 0;
            e.errors.add("This is a list of words, not an essay in sentences, so it cannot be marked.");
            return e;
        }

        organisation(e, type, text, low, paragraphs.size());
        expression(e, low, words, text);
        accuracy(e, text, words);

        if (e.words < ESSAY_WORDS) {
            // A short script cannot earn full marks for what is not there.
            double f = Math.min(1, 0.35 + 0.65 * e.words / ESSAY_WORDS);
            e.content = (int) Math.round(e.content * f);
            e.organisation = (int) Math.round(e.organisation * f);
            e.expression = (int) Math.round(e.expression * f);
            e.accuracy = (int) Math.round(e.accuracy * f);
            e.expressionNotes.add(0, "✗ Your essay has " + e.words + " words. WAEC asks for at least " + ESSAY_WORDS + ", so every heading is reduced.");
        }
        if (ideas <= 1 && points.length > 3) {
            e.organisation /= 2;
            e.expression /= 2;
            e.accuracy /= 2;
            e.expressionNotes.add(0, "✗ The essay hardly touches the question set. An examiner gives very little for an answer that is off the topic.");
        }
        // Rules cannot judge style, so the estimate stops short of full marks, as examiners nearly always do.
        e.organisation = Math.min(9, e.organisation);
        e.expression = Math.min(16, e.expression);
        e.accuracy = Math.min(9, e.accuracy);
        return e;
    }

    private static void check(List<String> notes, boolean ok, String good, String bad) {
        notes.add((ok ? "✓ " + good : "✗ " + bad));
    }

    private static void organisation(Essay e, String type, String text, String low, int paragraphs) {
        String[] lines = text.split("\\n+");
        StringBuilder top = new StringBuilder(), end = new StringBuilder();
        for (int i = 0; i < Math.min(12, lines.length); i++) top.append(lines[i].trim()).append('\n');
        for (int i = Math.max(0, lines.length - 5); i < lines.length; i++) end.append(lines[i].trim()).append('\n');
        String head = top.toString(), tail = end.toString().toLowerCase(Locale.ROOT);
        boolean date = Pattern.compile("(?i)\\b(january|february|march|april|may|june|july|august|september|october|november|december)\\b[^\\n]*\\d|\\d{1,2}(st|nd|rd|th)").matcher(head).find();
        boolean address = Pattern.compile("(?i)\\b(road|street|avenue|close|school|college|estate|p\\.? ?o\\.? ?box|state|lagos|abuja)\\b").matcher(head).find();
        String first = lines[0].trim();
        boolean title = first.length() > 3 && first.split("\\s+").length <= 14 && !first.endsWith(".");
        int score = 0;
        List<String> n = e.organisationNotes;
        boolean[] ok;
        switch (type) {
            case "formal": {
                boolean sal = Pattern.compile("(?im)^dear (sir|madam)").matcher(head).find(), sub = tail.contains("yours faithfully");
                boolean heading = Pattern.compile("(?im)^dear (sir|madam)[^\\n]*\\n+[^a-z\\n]{8,}|^dear (sir|madam)[^\\n]*\\n+([A-Z][\\w']* ?){1,3}[^.\\n]{4,80}\\n").matcher(text).find();
                check(n, address, "Address given", "No writer's or receiver's address found");
                check(n, date, "Date given", "No date found");
                check(n, sal, "Formal salutation (Dear Sir/Madam,)", "Formal letters open with “Dear Sir,” or “Dear Madam,”");
                check(n, heading, "Heading after the salutation", "No heading under the salutation");
                check(n, sub, "Correct ending (Yours faithfully,)", "Formal letters end with “Yours faithfully,”");
                ok = new boolean[]{address, date, sal, heading, sub};
                break;
            }
            case "informal": {
                boolean sal = Pattern.compile("(?im)^(my )?dear(est)? (?!sir|madam)\\w+").matcher(head).find();
                boolean sub = Pattern.compile("yours (sincerely|truly|ever)|your (loving )?(friend|brother|sister|son|daughter|cousin|uncle|aunt)").matcher(tail).find();
                check(n, address, "Address given", "No writer's address found");
                check(n, date, "Date given", "No date found");
                check(n, sal, "Friendly salutation", "Open with “Dear” and the person's first name");
                check(n, sub, "Suitable ending", "End with “Yours sincerely,” or “Your friend,”");
                ok = new boolean[]{address, date, sal, sub, true};
                break;
            }
            case "speech":
            case "debate": {
                boolean voc = Pattern.compile("(?i)(chairman|chairperson|principal|panel of judges|ladies and gentlemen|fellow students|guests|teachers)").matcher(head).find();
                boolean stand = Pattern.compile("(?i)(stand|here|today|motion|topic|speak|address)").matcher(head).find();
                boolean close = Pattern.compile("thank you|i rest my case|thanks for").matcher(tail).find();
                check(n, voc, "Audience greeted (vocatives)", "Greet the audience first: Mr Chairman, the Principal…");
                check(n, stand, "Purpose or motion stated at the start", "State the motion or purpose in the opening");
                check(n, close, "Suitable close to the audience", "Close with “Thank you for listening.”");
                ok = new boolean[]{voc, voc, stand, close, close};
                break;
            }
            case "report":
            case "article": {
                boolean name = Pattern.compile("(?im)^\\s*(by\\s+)?[A-Z][a-z]+ [A-Z][a-z]+").matcher(tail.isEmpty() ? "" : text.substring(Math.max(0, text.length() - 160))).find()
                        || Pattern.compile("(?m)^By\\s").matcher(head).find();
                check(n, title, "Title given", "No title at the top");
                check(n, name, "Writer's name given", "The writer's full name is missing");
                ok = new boolean[]{title, title, name, name, true};
                break;
            }
            default:
                check(n, title, "Title given", "A short title helps");
                ok = new boolean[]{true, true, true, title, true};
        }
        for (boolean b : ok) if (b) score++;
        boolean enough = paragraphs >= 5, some = paragraphs >= 3;
        check(n, enough, paragraphs + " developed paragraphs", "Only " + paragraphs + " developed paragraph" + (paragraphs == 1 ? "" : "s") + "; aim for five or more");
        score += enough ? 3 : some ? 2 : paragraphs > 0 ? 1 : 0;
        int links = distinct(low, LINKS);
        check(n, links >= 4, "Ideas are linked", "Few linking words between ideas (however, moreover, as a result…)");
        score += links >= 4 ? 2 : links >= 2 ? 1 : 0;
        e.organisation = Math.min(10, score);
    }

    private static int distinct(String low, String regex) {
        Set<String> s = new HashSet<>();
        Matcher m = Pattern.compile("\\b(" + regex + ")\\b").matcher(low);
        while (m.find()) s.add(m.group(1));
        return s.size();
    }

    private void expression(Essay e, String low, List<String> words, String text) {
        List<String> n = e.expressionNotes;
        // Vocabulary: longer known words, and variety measured on equal stretches of 100 words.
        Set<String> rich = new HashSet<>();
        for (String w : words) if (w.length() >= 8 && (dictionary.isEmpty() || known(w.toLowerCase(Locale.ROOT)))) rich.add(stem(w.toLowerCase(Locale.ROOT)));
        double variety = 0;
        int blocks = 0;
        for (int i = 0; i + 100 <= words.size() || i == 0; i += 100) {
            Set<String> s = new HashSet<>();
            int stop = Math.min(words.size(), i + 100);
            for (int j = i; j < stop; j++) s.add(words.get(j).toLowerCase(Locale.ROOT));
            variety += s.size() / (double) (stop - i);
            blocks++;
        }
        variety /= Math.max(1, blocks);
        double per100 = rich.size() * 100.0 / Math.max(100, words.size());
        int vocab = per100 >= 14 ? 6 : per100 >= 10 ? 5 : per100 >= 7 ? 4 : per100 >= 4 ? 3 : 1;
        int vary = variety >= 0.68 ? 4 : variety >= 0.62 ? 3 : variety >= 0.55 ? 2 : 1;
        // Sentences: a good mix of lengths, some of them complex.
        List<Integer> len = new ArrayList<>();
        for (String s : text.split("(?<=[.!?])\\s+|\\n+")) {
            int c = s.trim().split("\\s+").length;
            if (c >= 4) len.add(c);
        }
        double mean = 0, dev = 0;
        for (int l : len) mean += l;
        mean /= Math.max(1, len.size());
        for (int l : len) dev += (l - mean) * (l - mean);
        dev = Math.sqrt(dev / Math.max(1, len.size()));
        int shape = mean >= 11 && mean <= 26 && dev >= 5 ? 5 : mean >= 8 && mean <= 32 ? 3 : 1;
        int complex = distinct(low, "although|though|because|which|who|whose|whenever|while|unless|despite|since|if|so that|whereas|having|where|until");
        int joined = complex >= 7 ? 5 : complex >= 5 ? 4 : complex >= 3 ? 3 : 1;
        e.expression = Math.min(20, vocab + vary + shape + joined);
        check(n, vocab >= 4, "Good range of vocabulary", "Use more exact, grown-up words for your subject");
        check(n, vary >= 3, "Little repetition", "The same words come up too often");
        check(n, shape >= 5, "Sentence lengths are well varied", mean > 26 ? "Many sentences are too long; break them up" : "Vary your sentences: mix short and long ones");
        check(n, joined >= 4, "Good use of complex sentences", "Join ideas with although, because, which, unless, despite…");
    }

    private static final String[][] SLIPS = {
            {"\\bi\\b(?!\\.e|\\))", "“i” should be capital “I”"}, {"\\b(u|ur|r|bcos|bcoz|coz|pls|plz|dis|dat|thru|tnx|msg)\\b", "text-message spelling"},
            {"\\b(dont|cant|wont|didnt|doesnt|isnt|wasnt|couldnt|shouldnt|wouldnt|havent|hasnt|im|ive)\\b", "missing apostrophe"},
            {"\\b(\\w+) \\1\\b(?<!that that)(?<!had had)", "word written twice"},
            {"\\ba (?=[aeio]\\w)(?!one|eu|uni|use)\\w+", "“a” should be “an”"}, {"\\ban (?=[bcdfgjklmnpqrstvwyz]\\w)\\w+", "“an” should be “a”"},
            {"(?<!\\b(?:did|does|do|can|could|should|would|will|may|might|must|shall|let|make|makes|made|if|help|helps|and|see|saw|watch|had|wish) )\\b(he|she|it) (have|do|are|were|go|want|need|come|make|take|say|know)\\b", "subject and verb do not agree"},
            {"\\b(they|we|you) (has|does|is|was|goes|wants|needs|comes|makes)\\b", "subject and verb do not agree"},
            {"\\b(did|didn't|does|doesn't|do|don't) (not )?(went|came|saw|took|gave|made|did|said|ate|knew|saw|bought|brought)\\b", "wrong verb form after did/do"},
            {"\\b(more|most) (better|worse|easier|bigger|faster|stronger|higher)\\b", "double comparison"},
            {"\\b(equipments|informations|advices|furnitures|luggages|homeworks|childrens|peoples are|staffs|evidences|sceneries)\\b", "this noun has no such plural"},
            {"\\b(could|should|would|must) of\\b", "“of” should be “have”"}, {"\\bdiscuss(ed|ing)? about\\b", "“discuss” takes no “about”"},
            {"\\breturn(ed)? back\\b", "“return back”: drop “back”"}, {"\\bin other to\\b", "“in other to” should be “in order to”"},
            {"\\b(despite|inspite) of\\b", "use “despite” or “in spite of”"}, {"\\bcope up with\\b", "“cope with”"},
            {"\\btheir (is|are|was|were)\\b", "“their” should be “there”"}, {"\\bthere (house|school|parents|children|friends|teacher|mother|father)\\b", "“there” should be “their”"},
            {"\\bto (much|many|late|early|long|expensive)\\b(?! of)", "“to” should be “too”"}, {"\\bmy self\\b|\\bour self\\b|\\balot\\b|\\binfact\\b", "wrongly joined or split word"},
            {"\\s[,.;!?]", "space before a punctuation mark"}, {"[a-z][,;][a-zA-Z]|[a-z]\\.[A-Z]", "no space after a punctuation mark"}};

    /** Half a mark off for each slip, down to zero, as in WAEC's Mechanical Accuracy. */
    private void accuracy(Essay e, String text, List<String> words) {
        List<String> err = e.errors;
        int count = 0;
        for (String[] s : SLIPS) {
            boolean lower = s[0].startsWith("\\bi\\b") || s[0].startsWith("[a-z]");
            Matcher m = Pattern.compile(s[0], lower ? 0 : Pattern.CASE_INSENSITIVE).matcher(text);
            while (m.find()) {
                count++;
                if (err.size() < 20) err.add("“" + around(text, m.start(), m.end()) + "”: " + s[1]);
            }
        }
        for (String s : text.split("(?<=[.!?])\\s+|\\n+")) {
            String t = s.trim();
            if (t.length() > 20 && Character.isLowerCase(t.charAt(0))) {
                count++;
                if (err.size() < 20) err.add("“" + t.substring(0, 18) + "…”: start a sentence with a capital letter");
            }
        }
        for (String p : text.split("\\n+")) {
            String t = p.trim();
            if (t.split("\\s+").length >= 15 && !t.matches("(?s).*[.!?:;\"')…]$")) {
                count++;
                if (err.size() < 20) err.add("“…" + t.substring(t.length() - 18) + "”: no full stop at the end");
            }
        }
        if (!dictionary.isEmpty()) {
            Set<String> seen = new HashSet<>();
            for (String w : words) {
                String l = w.toLowerCase(Locale.ROOT).replaceAll("'.*$", "");
                // Capitalised words may be names, which no word list can judge.
                if (l.length() < 4 || Character.isUpperCase(w.charAt(0)) || known(l) || !seen.add(l) || inflected(l)) continue;
                count++;
                if (err.size() < 20) err.add("“" + w + "”: check the spelling");
            }
        }
        e.accuracy = Math.max(0, (int) Math.round(10 - count * 0.5 * Math.min(1.5, ESSAY_WORDS / (double) Math.max(300, words.size()))));
    }

    private boolean inflected(String w) {
        for (String end : new String[]{"ing", "ed", "es", "er", "ly", "ness", "less"}) {
            if (w.endsWith(end) && w.length() - end.length() >= 4) {
                String r = w.substring(0, w.length() - end.length());
                if (dictionary.contains(r) || dictionary.contains(r + "e")) return true;
            }
        }
        for (String pre : new String[]{"un", "re", "non", "pre", "over", "anti", "inter"}) if (w.startsWith(pre) && dictionary.contains(w.substring(pre.length()))) return true;
        return false;
    }

    private static String around(String t, int from, int to) {
        int a = from, b = to;
        while (a > 0 && from - a < 12 && t.charAt(a - 1) != '\n') a--;
        while (b < t.length() && b - to < 10 && t.charAt(b) != '\n') b++;
        while (a > 0 && a < from && Character.isLetter(t.charAt(a - 1))) a++;
        while (b > to && b < t.length() && Character.isLetter(t.charAt(b))) b--;
        return t.substring(a, b).trim();
    }
}
