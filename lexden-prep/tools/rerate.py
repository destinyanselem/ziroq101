#!/usr/bin/env python3
"""Re-rates questions written before 1.4.0 against WASSCE standard. Run once (marks each question "rated").

  hard    several linked steps: a calculation of two or more steps in a worded problem, or judging several statements
  medium  one step of working, or applying / telling apart ideas
  easy    recalling one fact or word
"""
import json, re, collections
P = "app/src/main/assets/questions.json"
bank = json.load(open(P, encoding="utf-8"))
for s in bank["subjects"]:
    before, after = collections.Counter(), collections.Counter()
    for q in s["questions"]:
        if q.get("rated"):
            continue
        q["rated"] = 1
        old, text, ex = q["difficulty"], q["q"], q["explanation"]
        before[old] += 1
        opts = list(q["options"].values())
        numeric = sum(bool(re.match(r"^[-−₦]?[\d.]", o)) for o in opts) >= 3
        steps = len(re.findall(r"=|→|∴", ex))
        given = len(re.findall(r"\d+(?:\.\d+)?", text))
        combo = bool(re.search(r"\b(I+|IV)\b.*\b(I+|IV)\b", text)) or sum("only" in o or " and " in o for o in opts) >= 3 and "I" in opts[0]
        judge = bool(re.search(r"NOT|EXCEPT|best explain|most likely|because|why|if |would|effect of|difference", text)) or len(text) > 110
        if old == "hard":
            new = "hard" if (numeric and steps >= 4 and given >= 3 and len(text) > 90) or combo else "medium"
        elif old == "medium":
            long_opts = sum(map(len, opts)) / 4 > 26
            new = "medium" if (numeric and steps >= 2) or judge or long_opts or s["id"] in ("mathematics",) and steps >= 2 else "easy"
        else:
            new = "easy"
        q["difficulty"] = new
        after[new] += 1
    print(f"{s['id']:16} before {dict(before)}  after {dict(after)}")
json.dump(bank, open(P, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
