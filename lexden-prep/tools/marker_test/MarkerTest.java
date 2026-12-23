package com.lexden.prep;

import java.nio.file.*;
import java.util.*;

/** Runs the marker on the JVM: python3 tools/marker_test/run.py */
public class MarkerTest {
    static Marker marker;

    public static void main(String[] a) throws Exception {
        marker = new Marker(new HashSet<>(Files.readAllLines(Paths.get(a[0]))));
        List<String[]> parts = new ArrayList<>();
        for (String l : Files.readAllLines(Paths.get(a[1]))) parts.add(l.split("\t", -1));
        int self = 0, selfOk = 0, cross = 0, crossOk = 0;
        List<String> fails = new ArrayList<>(), leaks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            String[] p = parts.get(i);
            String[] pts = p[5].split("\u0001"), keys = p[6].split("\u0001", -1);
            int marks = Integer.parseInt(p[3]), each = Integer.parseInt(p[4]);
            for (int k = 0; k < pts.length; k++) {
                Marker.Part r = marker.mark(p[0], p[2], pts, keys, marks, each, pts[k], "");
                self++;
                if (r.points[k].ok) selfOk++;
                else fails.add(p[1] + " | " + pts[k] + " -> " + r.points[k].why);
            }
            // The answer to another question of the same subject should earn next to nothing.
            for (int j = i + 1; j < Math.min(parts.size(), i + 9); j++) {
                String[] o = parts.get(j);
                if (!o[0].equals(p[0]) || o[1].split("\\(")[0].equals(p[1].split("\\(")[0])) continue;
                Marker.Part r = marker.mark(p[0], p[2], pts, keys, marks, each, o[5].replace("\u0001", "\n"), "");
                for (int k = 0; k < pts.length; k++) {
                    cross++;
                    if (r.points[k].ok) {
                        crossOk++;
                        leaks.add(p[1] + " <- " + o[1] + " | " + pts[k]);
                    }
                }
            }
        }
        System.out.printf("self: %d/%d points recognised in their own words%n", selfOk, self);
        System.out.printf("cross: %d/%d points wrongly given to answers of other questions (%.2f%%)%n", crossOk, cross, 100.0 * crossOk / Math.max(1, cross));
        int show = a.length > 3 ? Integer.parseInt(a[3]) : 0;
        for (int i = 0; i < Math.min(show, fails.size()); i++) System.out.println("  MISS " + fails.get(i));
        for (int i = 0; i < Math.min(show, leaks.size()); i++) System.out.println("  LEAK " + leaks.get(i));
        // Student answers marked by hand: id TAB expected TAB answer
        int n = 0, exact = 0, near = 0;
        Map<String, String[]> byId = new HashMap<>();
        for (String[] p : parts) byId.put(p[1], p);
        for (String l : Files.readAllLines(Paths.get(a[2]))) {
            if (l.trim().isEmpty() || l.startsWith("#")) continue;
            String[] c = l.split("\t");
            String[] p = byId.get(c[0]);
            if (p == null) {
                System.out.println("  no part " + c[0]);
                continue;
            }
            Marker.Part r = marker.mark(p[0], p[2], p[5].split("\u0001"), p[6].split("\u0001", -1), Integer.parseInt(p[3]), Integer.parseInt(p[4]), c[2].replace("\\n", "\n"), "");
            int want = Integer.parseInt(c[1]);
            n++;
            if (r.marks == want) exact++;
            if (Math.abs(r.marks - want) <= 1) near++;
            if (r.marks != want) {
                System.out.println("  " + c[0] + " want " + want + " got " + r.marks + "/" + r.max + ": " + c[2]);
                String[] pts = p[5].split("\u0001");
                for (int k = 0; k < pts.length; k++) System.out.println("      " + (r.points[k].ok ? "+ " : "- ") + pts[k] + "  [" + r.points[k].why + "]");
            }
        }
        System.out.printf("student answers: %d/%d exact, %d/%d within one mark%n", exact, n, near, n);
    }
}
