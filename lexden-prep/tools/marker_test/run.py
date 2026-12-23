#!/usr/bin/env python3
"""Compiles Marker.java with the JDK and checks it on every marking scheme and on hand-marked answers."""
import json, os, subprocess, sys, tempfile
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "..")
A = os.path.join(ROOT, "app", "src", "main", "assets")
tmp = tempfile.mkdtemp()
t = json.load(open(os.path.join(A, "theory.json"), encoding="utf-8"))
with open(os.path.join(tmp, "parts.tsv"), "w", encoding="utf-8") as f:
    for s in t["subjects"]:
        for q in s["questions"]:
            if q.get("essay") or q["topic"].startswith("Essay"):
                continue
            for p in q["parts"]:
                keys = p.get("keys") or [""] * len(p["points"])
                f.write("\t".join([s["id"], q["id"] + p["label"], p["q"].replace("\t", " ").replace("\n", " "), str(p["marks"]),
                                   str(p.get("each", 1)), "\1".join(p["points"]), "\1".join(keys)]) + "\n")
subprocess.check_call(["javac", "-nowarn", "-d", tmp, os.path.join(ROOT, "app/src/main/java/com/lexden/prep/Marker.java"),
                       os.path.join(HERE, "MarkerTest.java")], stderr=subprocess.DEVNULL)
subprocess.check_call(["java", "-cp", tmp, "com.lexden.prep.MarkerTest", os.path.join(A, "words.txt"), os.path.join(tmp, "parts.tsv"),
                       os.path.join(HERE, sys.argv[2] if len(sys.argv) > 2 else "answers.tsv"), sys.argv[1] if len(sys.argv) > 1 else "0"], stderr=subprocess.DEVNULL)
