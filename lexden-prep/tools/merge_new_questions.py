#!/usr/bin/env python3
"""Adds tools/new_questions/<subject>.txt to app/src/main/assets/questions.json.

Line format: topic | level | ALL or WN | question || correct || wrong | wrong | wrong || explanation
ALL = JAMB, WAEC and NECO; WN = WAEC/NECO style. Options are shuffled with a fixed seed so
re-running gives the same file. Questions already in the bank (same text) are skipped, and
near-duplicates (most words shared) are reported and skipped.
"""
import json, os, random, re, sys

PATH = "app/src/main/assets/questions.json"
PREFIX = {"chemistry": "chem", "physics": "phy", "biology": "bio", "mathematics": "math", "english": "eng",
          "economics": "eco", "government": "gov"}


def words(s):
    return set(re.findall(r"[a-z0-9]+", s.lower())) - {"the", "a", "of", "is", "in", "to", "and", "which", "following"}


def main():
    bank = json.load(open(PATH, encoding="utf-8"))
    added = 0
    for fname in sorted(os.listdir("tools/new_questions")):
        sid = fname[:-4]
        subj = next(s for s in bank["subjects"] if s["id"] == sid)
        existing = subj["questions"]
        n = max(int(q["id"].split("-")[1]) for q in existing if q["id"].split("-")[1].isdigit())
        known = [words(q["q"]) for q in existing]
        for line in open(os.path.join("tools/new_questions", fname), encoding="utf-8"):
            line = line.strip()
            if not line or line.startswith("#"):
                continue
            head, correct, wrong, expl = [x.strip() for x in line.split("||")]
            topic, level, ex, q = [x.strip() for x in head.split("|", 3)]
            wrong = [w.strip() for w in wrong.split("|")]
            assert len(wrong) == 3 and level in ("easy", "medium", "hard") and ex in ("ALL", "WN"), line
            w = words(q)
            if any(q == e["q"] for e in existing):
                continue
            near = [k for k in known if w and len(w & k) / len(w | k) > 0.75]
            if near:
                print("near-duplicate skipped:", sid, q[:70])
                continue
            n += 1
            qid = f"{PREFIX[sid]}-{n:03d}"
            opts = [correct] + wrong
            random.Random(qid).shuffle(opts)
            item = {"id": qid, "exams": ["JAMB", "WAEC", "NECO"] if ex == "ALL" else ["WAEC", "NECO"], "topic": topic,
                    "q": q, "options": dict(zip("ABCD", opts)), "answer": "ABCD"[opts.index(correct)],
                    "explanation": expl}
            if ex == "WN":
                item["style"] = "waec"
            item["difficulty"] = level
            existing.append(item)
            known.append(w)
            added += 1
        print(sid, "now", len(existing))
    bank["version"] = max(bank.get("version", 1), 5)
    json.dump(bank, open(PATH, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("added", added)


if __name__ == "__main__":
    main()
