#!/usr/bin/env python3
"""Builds app/src/main/assets/theory.json from tools/theory/*.txt (see the format in chemistry.txt)."""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets", "theory.json")
NAMES = {"english": "English Language", "mathematics": "Mathematics", "biology": "Biology", "chemistry": "Chemistry",
         "physics": "Physics", "economics": "Economics", "government": "Government", "civic": "Civic Education",
         "computer": "Computer Studies", "agric": "Agricultural Science", "geography": "Geography",
         "animalhusbandry": "Animal Husbandry"}
ORDER = list(NAMES)


def parse(path):
    qs, q, part, errors = [], None, None, []
    for n, raw in enumerate(open(path, encoding="utf-8"), 1):
        line = raw.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        where = f"{os.path.basename(path)}:{n}"
        if line.startswith("@ "):
            f = [x.strip() for x in line[2:].split("|")]
            if len(f) != 3:
                errors.append(f"{where}: header needs id | exam | topic")
                continue
            q = {"id": f[0], "exam": f[1], "topic": f[2], "stem": "", "parts": []}
            qs.append(q)
            part = None
        elif line.startswith("> "):
            q["stem"] = (q["stem"] + "\n" if q["stem"] else "") + line[2:].strip()
        elif re.match(r"^\(\w", line):
            f = [x.strip() for x in line.split("|", 2)]
            # Marks may be written "20/2": 20 marks, 2 marks for each point ticked.
            m = re.fullmatch(r"(\d+)(?:/(\d+))?", f[1]) if len(f) == 3 else None
            if not m:
                errors.append(f"{where}: part needs (label) | marks | question")
                continue
            part = {"label": f[0], "marks": int(m.group(1)), "q": f[2], "points": []}
            if m.group(2):
                part["each"] = int(m.group(2))
            q["parts"].append(part)
        elif line.startswith("- "):
            part["points"].append(line[2:].strip())
        elif line.startswith("! "):
            part["note"] = line[2:].strip()
        else:
            errors.append(f"{where}: cannot read line: {line[:40]}")
    ids = set()
    for q in qs:
        if q["id"] in ids:
            errors.append(f"duplicate id {q['id']}")
        ids.add(q["id"])
        if not q["parts"]:
            errors.append(f"{q['id']}: no parts")
        for p in q["parts"]:
            if len(p["points"]) * p.get("each", 1) < p["marks"]:
                errors.append(f"{q['id']} {p['label']}: {p['marks']} marks but only {len(p['points'])} points")
    return qs, errors


def main():
    folder = os.path.join(HERE, "theory")
    subjects, errors = [], []
    files = sorted(f[:-4] for f in os.listdir(folder) if f.endswith(".txt"))
    for sid in sorted(files, key=lambda s: ORDER.index(s) if s in ORDER else 99):
        qs, e = parse(os.path.join(folder, sid + ".txt"))
        errors += e
        subjects.append({"id": sid, "name": NAMES.get(sid, sid.title()), "questions": qs})
        print(f"{NAMES.get(sid, sid)}: {len(qs)} questions, {sum(len(q['parts']) for q in qs)} parts, "
              f"{sum(p['marks'] for q in qs for p in q['parts'])} marks")
    if errors:
        print("\n".join(errors))
        sys.exit(1)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump({"version": 1, "subjects": subjects}, f, ensure_ascii=False, separators=(",", ":"))
    print("wrote", os.path.relpath(OUT), os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    main()
