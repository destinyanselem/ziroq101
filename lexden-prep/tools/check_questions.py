"""Checks app/src/main/assets/questions.json before a build.

Run from the project folder:  python3 tools/check_questions.py
It reports duplicate ids, missing fields, bad answers, unknown passages and per-exam counts.
No packages needed. Optional question fields: passage, year, source,
difficulty (easy, medium or hard; a question without one counts as medium).
"""
import json
import sys

PATH = "app/src/main/assets/questions.json"
EXAMS = ("JAMB", "WAEC", "NECO")
LEVELS = ("easy", "medium", "hard")


def main():
    with open(PATH, encoding="utf-8") as f:
        bank = json.load(f)
    problems, ids = [], set()
    for s in bank.get("subjects", []):
        for key in ("id", "name", "questions"):
            if key not in s:
                problems.append(f"subject {s.get('id', '?')}: missing '{key}'")
        counts = dict.fromkeys(EXAMS, 0)
        levels = dict.fromkeys(LEVELS, 0)
        passages = set()
        for p in s.get("passages", []):
            if not p.get("id") or not str(p.get("text", "")).strip():
                problems.append(f"subject {s.get('id', '?')}: a passage needs an id and text")
            elif p["id"] in passages:
                problems.append(f"passage {p['id']}: duplicate id")
            passages.add(p.get("id"))
        for q in s.get("questions", []):
            qid = q.get("id", "?")
            if qid in ids:
                problems.append(f"{qid}: duplicate id")
            ids.add(qid)
            opts = q.get("options", {})
            if sorted(opts) != ["A", "B", "C", "D"]:
                problems.append(f"{qid}: options must be exactly A, B, C and D")
            elif len(set(opts.values())) != 4:
                problems.append(f"{qid}: two options have the same text")
            if q.get("answer") not in ("A", "B", "C", "D"):
                problems.append(f"{qid}: answer must be one of A, B, C or D")
            for key in ("q", "explanation", "topic"):
                if not str(q.get(key, "")).strip():
                    problems.append(f"{qid}: missing '{key}'")
            if q.get("passage") and q["passage"] not in passages:
                problems.append(f"{qid}: passage '{q['passage']}' is not in this subject's passages")
            level = q.get("difficulty", "medium")
            if level not in LEVELS:
                problems.append(f"{qid}: difficulty must be easy, medium or hard")
            else:
                levels[level] += 1
            for e in q.get("exams") or EXAMS:
                if e not in EXAMS:
                    problems.append(f"{qid}: unknown exam '{e}'")
                else:
                    counts[e] += 1
        low = [e for e, n in counts.items() if n < 40]
        note = f"  (fewer than 40 for {', '.join(low)}: a 40-question test will be shorter)" if low else ""
        print(f"{s.get('name', '?'):18s} {len(s.get('questions', [])):4d} questions  {counts}  {levels}{note}")
    if problems:
        print("\nProblems found:")
        print("\n".join("  " + p for p in problems))
        sys.exit(1)
    print("\nOK: the question bank is valid.")


if __name__ == "__main__":
    main()
