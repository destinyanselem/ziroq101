"""Builds app/src/main/assets/lessons.json from the text files in tools/lessons/.

Run from the project folder:  python3 tools/build_lessons.py
Each file is one subject (file name = subject id, e.g. chemistry.txt). Format, one item per line:

  @ id | Title | practice topics (separated by ";", as in questions.json) | class level
  = one-line summary
  KEY: the big idea                 PIC: an everyday picture/analogy
  TEXT: a paragraph                 LIST: item ; item ; item
  EX: title || body                 TIP: memory hook
  TRAP: common exam mistake         LAB: lab-id | button label
  CHECK: question || correct answer || wrong | wrong | wrong || explanation

Write \\n for a line break inside EX bodies. Lines starting with # are ignored.
"""
import json
import os
import random
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "lessons")
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "lessons.json")
NAMES = {"english": "English Language", "mathematics": "Mathematics", "biology": "Biology", "chemistry": "Chemistry",
         "physics": "Physics", "economics": "Economics", "government": "Government", "civic": "Civic Education",
         "computer": "Computer Studies", "agric": "Agricultural Science", "geography": "Geography",
         "animalhusbandry": "Animal Husbandry"}
LABS = {"chem-bench", "chem-qa", "titration", "circuit", "pendulum", "generator"}
BLOCKS = {"KEY": "key", "PIC": "picture", "TEXT": "text", "TIP": "tip", "TRAP": "trap"}


def parse(path, sid, problems):
    topics, cur = [], None
    for n, raw in enumerate(open(path, encoding="utf-8"), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        where = f"{os.path.basename(path)}:{n}"
        if line.startswith("@"):
            parts = [p.strip() for p in line[1:].split("|")]
            if len(parts) != 4:
                problems.append(f"{where}: '@' needs id | title | topics | level")
                continue
            cur = {"id": parts[0], "title": parts[1], "practice": [t.strip() for t in parts[2].split(";") if t.strip()],
                   "level": parts[3], "summary": "", "blocks": []}
            topics.append(cur)
            continue
        if cur is None:
            problems.append(f"{where}: text before the first '@' line")
            continue
        if line.startswith("="):
            cur["summary"] = line[1:].strip()
            continue
        tag, _, body = line.partition(":")
        tag, body = tag.strip(), body.strip()
        if tag in BLOCKS:
            cur["blocks"].append({"type": BLOCKS[tag], "text": body})
        elif tag == "LIST":
            cur["blocks"].append({"type": "list", "items": [i.strip() for i in body.split(" ; ") if i.strip()]})
        elif tag == "EX":
            title, _, text = body.partition("||")
            cur["blocks"].append({"type": "example", "title": title.strip(), "text": text.strip().replace("\\n", "\n")})
        elif tag == "LAB":
            lab, _, label = body.partition("|")
            if lab.strip() not in LABS:
                problems.append(f"{where}: unknown lab '{lab.strip()}'")
            cur["blocks"].append({"type": "lab", "lab": lab.strip(), "label": label.strip() or "Open the lab"})
        elif tag == "CHECK":
            f = [x.strip() for x in body.split("||")]
            if len(f) != 4:
                problems.append(f"{where}: CHECK needs question || correct || w | w | w || explanation")
                continue
            wrong = [w.strip() for w in f[2].split(" | ")]
            opts = [f[1]] + wrong
            if len(wrong) != 3 or len(set(opts)) != 4:
                problems.append(f"{where}: CHECK needs 3 different wrong options")
                continue
            k = sum(1 for b in cur["blocks"] if b["type"] == "check")
            random.Random(f"{cur['id']}-{k}").shuffle(opts)
            letters = "ABCD"
            cur["blocks"].append({"type": "check", "q": f[0], "options": dict(zip(letters, opts)),
                                  "answer": letters[opts.index(f[1])], "explanation": f[3]})
        else:
            problems.append(f"{where}: unknown tag '{tag}'")
    ids = set()
    for t in topics:
        if t["id"] in ids:
            problems.append(f"{sid}: duplicate lesson id {t['id']}")
        ids.add(t["id"])
        if not t["summary"]:
            problems.append(f"{t['id']}: missing '=' summary")
        if sum(1 for b in t["blocks"] if b["type"] == "check") < 2:
            problems.append(f"{t['id']}: add at least 2 CHECK questions")
    return topics


def main():
    problems, subjects = [], []
    for fn in sorted(os.listdir(SRC)):
        if not fn.endswith(".txt"):
            continue
        sid = fn[:-4]
        topics = parse(os.path.join(SRC, fn), sid, problems)
        subjects.append({"id": sid, "name": NAMES.get(sid, sid.title()), "topics": topics})
        checks = sum(1 for t in topics for b in t["blocks"] if b["type"] == "check")
        print(f"{NAMES.get(sid, sid):22s} {len(topics):3d} lessons  {checks:4d} quick checks")
    if problems:
        print("\nProblems found:\n" + "\n".join("  " + p for p in problems))
        sys.exit(1)
    order = list(NAMES)
    subjects.sort(key=lambda s: order.index(s["id"]) if s["id"] in order else 99)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump({"version": 1, "subjects": subjects}, f, ensure_ascii=False, separators=(",", ":"))
    print(f"\nOK: wrote {os.path.relpath(OUT)}")


if __name__ == "__main__":
    main()
