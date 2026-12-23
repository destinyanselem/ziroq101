#!/usr/bin/env python3
"""Adds tools/new_questions/<subject>.txt to app/src/main/assets/questions.json.

Line format: topic | level | ALL or WN | question || correct || wrong | wrong | wrong || explanation
Harder questions are in <subject>_hard.txt.
ALL = JAMB, WAEC and NECO; WN = WAEC/NECO style. Options are shuffled with a fixed seed so
re-running gives the same file. Questions already in the bank (same text) are skipped, and
near-duplicates (most words shared) are reported and skipped.
"""
import json, math, os, random, re, sys

PATH = "app/src/main/assets/questions.json"
PREFIX = {"chemistry": "chem", "physics": "phy", "biology": "bio", "mathematics": "math", "english": "eng",
          "economics": "eco", "government": "gov", "civic": "civ", "computer": "cmp", "agric": "agr",
          "geography": "geo", "animalhusbandry": "ah"}
# Subjects that do not exist yet in questions.json are created with these names, in this order.
NAMES = {"english": "English Language", "mathematics": "Mathematics", "biology": "Biology", "chemistry": "Chemistry",
         "physics": "Physics", "economics": "Economics", "government": "Government", "civic": "Civic Education",
         "computer": "Computer Studies", "agric": "Agricultural Science", "geography": "Geography",
         "animalhusbandry": "Animal Husbandry"}


def words(s, exact=False):
    # Maths and oral English questions differ mainly in numbers and symbols, so compare every token there.
    pattern = r"\S+" if exact else r"[a-z0-9]+"
    return set(re.findall(pattern, s.lower())) - {"the", "a", "of", "is", "in", "to", "and", "which", "following"}


def main():
    bank = json.load(open(PATH, encoding="utf-8"))
    added = 0
    for fname in sorted(os.listdir("tools/new_questions")):
        sid = fname[:-4].split("_")[0]
        subj = next((s for s in bank["subjects"] if s["id"] == sid), None)
        if subj is None:
            subj = {"id": sid, "name": NAMES[sid], "questions": []}
            bank["subjects"].append(subj)
        existing = subj["questions"]
        n = max([int(q["id"].split("-")[1]) for q in existing if q["id"].split("-")[1].isdigit()] or [0])
        exact = sid in ("mathematics", "english")
        # A near-duplicate has almost the same words AND the same correct answer.
        known = [(words(q["q"], exact), q["options"][q["answer"]].strip().lower()) for q in existing]
        for line in open(os.path.join("tools/new_questions", fname), encoding="utf-8"):
            line, _, check = line.strip().partition(" ## ")
            # "## expression" after a line is worked out here, so a wrong numeric answer stops the build.
            if check and not eval(check, dict(vars(math), near=lambda a, b: abs(a - b) <= abs(b) * 0.006 + 1e-9)):
                sys.exit(f"wrong answer in {fname}: {line[:90]} ({check})")
            if not line or line.startswith("#"):
                continue
            head, correct, wrong, expl = [x.strip() for x in line.split("||")]
            topic, level, ex, q = [x.strip() for x in head.split("|", 3)]
            wrong = [w.strip() for w in wrong.split("|")]
            assert len(wrong) == 3 and level in ("easy", "medium", "hard") and ex in ("ALL", "WN"), line
            w = words(q, exact)
            if any(q == e["q"] for e in existing):
                continue
            near = [k for k, a in known if a == correct.lower() and w and len(w & k) / len(w | k) > 0.75]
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
            item["rated"] = 1
            existing.append(item)
            known.append((w, correct.lower()))
            added += 1
        print(sid, "now", len(existing))
    order = list(NAMES)
    bank["subjects"].sort(key=lambda s: order.index(s["id"]) if s["id"] in order else 99)
    bank["version"] = max(bank.get("version", 1), 6)
    json.dump(bank, open(PATH, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("added", added)


if __name__ == "__main__":
    main()
