package com.lexden.prep;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * How each WAEC (WASSCE) subject is examined: papers, times, marks and the "answer any three" rules.
 * Taken from published copies of the syllabuses. NECO papers follow the same pattern closely.
 */
final class Papers {
    /** One section of a written paper: show some questions, answer some of them. */
    static final class Section {
        final String code; // "sec" in theory.json
        final String name;
        final int show;
        final int answer;
        final int marks;

        Section(String code, String name, int show, int answer, int marks) {
            this.code = code;
            this.name = name;
            this.show = show;
            this.answer = answer;
            this.marks = marks;
        }

        /** What one question is worth. */
        double worth() {
            return marks / (double) answer;
        }

        String rule() {
            String m = " (" + marks + " marks)";
            if (show == answer) return (answer == 1 ? "This question is compulsory" : "Answer all " + answer + " questions") + m;
            return "Answer any " + WORDS[answer] + " of the " + WORDS[show] + " questions" + m;
        }
    }

    private static final String[] WORDS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten"};

    static final class Paper {
        final int number;
        final String title;
        final int minutes;
        final int marks;
        /** Objective papers: how many questions. Written papers: 0. */
        final int objective;
        final Section[] sections;
        /** Questions to answer in the whole paper when the sections only set a minimum (Civic Education), or 0. */
        final int anyOf;

        Paper(int number, String title, int minutes, int marks, int objective, int anyOf, Section... sections) {
            this.number = number;
            this.title = title;
            this.minutes = minutes;
            this.marks = marks;
            this.objective = objective;
            this.anyOf = anyOf;
            this.sections = sections;
        }
    }

    private Papers() {}

    private static Paper objective(int number, int count, int minutes, int marks) {
        return new Paper(number, "Objective", minutes, marks, count, 0);
    }

    private static Section s(String code, String name, int show, int answer, int marks) {
        return new Section(code, name, show, answer, marks);
    }

    static Paper[] of(String subject) {
        switch (subject) {
            case "english":
                return new Paper[]{objective(1, 80, 60, 40),
                        new Paper(2, "Essay, comprehension and summary", 120, 100, 0, 0, s("2A", "Section A: Essay", 5, 1, 50),
                                s("2B", "Section B: Comprehension", 1, 1, 20), s("2C", "Section C: Summary", 1, 1, 30)),
                        new Paper(3, "Test of Orals (written alternative)", 45, 30, 60, 0)};
            case "mathematics":
                return new Paper[]{objective(1, 50, 90, 50), new Paper(2, "Essay", 150, 100, 0, 0, s("2A", "Section A", 5, 5, 40), s("2B", "Section B", 8, 5, 60))};
            case "biology":
                return new Paper[]{objective(1, 50, 50, 50), new Paper(2, "Essay", 100, 70, 0, 0, s("2A", "Section A", 4, 2, 40), s("2C", "Section C: Short-structured", 1, 1, 30)),
                        new Paper(3, "Practical (written form)", 120, 80, 0, 0, s("3", "Practical questions", 3, 3, 80))};
            case "chemistry":
                return new Paper[]{objective(1, 50, 60, 50), new Paper(2, "Essay", 120, 100, 0, 0, s("2A", "Section A: Short questions", 1, 1, 25), s("2B", "Section B", 4, 3, 75)),
                        new Paper(3, "Alternative to practical", 90, 50, 0, 0, s("3", "Practical questions", 3, 3, 50))};
            case "physics":
                return new Paper[]{objective(1, 50, 75, 50), new Paper(2, "Essay", 90, 60, 0, 0, s("2A", "Part I: Short questions", 7, 5, 15), s("2B", "Part II", 5, 3, 45)),
                        new Paper(3, "Alternative to practical", 165, 50, 0, 0, s("3", "Practical questions", 3, 2, 50))};
            case "economics":
                return new Paper[]{objective(1, 50, 60, 50), new Paper(2, "Essay", 120, 80, 0, 0, s("2A", "Section A: Data response", 2, 1, 20), s("2B", "Section B", 6, 3, 60))};
            case "government":
                return new Paper[]{objective(1, 50, 60, 40), new Paper(2, "Essay", 120, 60, 0, 0, s("2A", "Section A: Elements of Government", 5, 2, 30),
                        s("2B", "Section B: Nigeria and international relations", 5, 2, 30))};
            case "civic":
                return new Paper[]{objective(1, 50, 60, 40), new Paper(2, "Essay", 120, 60, 0, 4, s("2A", "Section A", 3, 1, 15), s("2B", "Section B", 3, 1, 15), s("2C", "Section C", 3, 1, 15))};
            case "computer":
                return new Paper[]{objective(1, 50, 60, 25), new Paper(2, "Essay", 60, 30, 0, 0, s("2", "Questions", 5, 3, 30)),
                        new Paper(3, "Practical (written form)", 120, 45, 0, 0, s("3", "Practical questions", 3, 3, 45))};
            case "agric":
                return new Paper[]{objective(1, 50, 50, 50), new Paper(2, "Essay", 130, 90, 0, 0, s("2", "Questions", 6, 5, 90)),
                        new Paper(3, "Practical (written form)", 90, 60, 0, 0, s("3", "Practical questions", 4, 4, 60))};
            case "geography":
                return new Paper[]{objective(1, 50, 60, 50), new Paper(2, "Essay", 120, 80, 0, 0, s("2A", "Section A: Economic and human geography", 4, 2, 40),
                        s("2B", "Section B: Regional geography", 5, 2, 40)),
                        new Paper(3, "Map reading and physical geography", 110, 70, 0, 0, s("3C", "Question 1: Map reading", 1, 1, 25), s("3", "Physical geography", 3, 3, 45))};
            case "animalhusbandry":
                return new Paper[]{objective(1, 40, 40, 40), new Paper(2, "Essay", 120, 80, 0, 0, s("2", "Questions", 6, 4, 80)),
                        new Paper(3, "Practical (written form)", 90, 60, 0, 0, s("3", "Practical questions", 4, 4, 60))};
            default:
                return new Paper[]{objective(1, 50, 60, 50)};
        }
    }

    /** Chooses the questions for one section. Very small questions are left out while bigger ones will do. */
    static List<JSONObject> pick(JSONObject theorySubject, Section s) {
        List<JSONObject> big = new ArrayList<>(), small = new ArrayList<>();
        JSONArray a = theorySubject.optJSONArray("questions");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject q = a.optJSONObject(i);
            if (!s.code.equals(q.optString("sec"))) continue;
            (Theory.total(q) * 2 >= s.worth() ? big : small).add(q);
        }
        Collections.shuffle(big);
        Collections.shuffle(small);
        big.addAll(small);
        return new ArrayList<>(big.subList(0, Math.min(s.show, big.size())));
    }

    static boolean oral(JSONObject q) {
        return q.optString("topic").startsWith("Oral English");
    }

    /**
     * Objective questions mixed like a school-leaving paper: about 35 in 100 hard, 40 medium and 25 easy.
     * English Paper 1 leaves out orals; Paper 3 is orals only.
     */
    static List<JSONObject> pickObjective(JSONObject subject, String exam, Paper paper) throws JSONException {
        boolean english = "english".equals(subject.optString("id"));
        List<List<JSONObject>> byLevel = new ArrayList<>();
        for (int i = 0; i < 3; i++) byLevel.add(new ArrayList<>());
        for (JSONObject q : Questions.forExam(subject, exam)) {
            if (!q.optString("passage").isEmpty() || english && oral(q) != (paper.number == 3)) continue;
            String l = Questions.level(q);
            byLevel.get("hard".equals(l) ? 0 : "medium".equals(l) ? 1 : 2).add(q);
        }
        double[] share = {0.35, 0.40, 0.25};
        List<JSONObject> out = new ArrayList<>(), rest = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            List<JSONObject> l = byLevel.get(i);
            Collections.shuffle(l);
            int n = Math.min(l.size(), (int) Math.round(paper.objective * share[i]));
            out.addAll(l.subList(0, n));
            rest.addAll(l.subList(n, l.size()));
        }
        for (JSONObject q : rest) if (out.size() < paper.objective) out.add(q);
        while (out.size() > paper.objective) out.remove(out.size() - 1);
        Collections.shuffle(out);
        return out;
    }

    /** The bands students usually quote. WAEC and NECO set their own boundaries each year. */
    static String grade(int percent) {
        int[] from = {75, 70, 65, 60, 55, 50, 45, 40};
        String[] g = {"A1", "B2", "B3", "C4", "C5", "C6", "D7", "E8"};
        for (int i = 0; i < from.length; i++) if (percent >= from[i]) return g[i];
        return "F9";
    }
}
