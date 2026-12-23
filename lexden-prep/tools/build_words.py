#!/usr/bin/env python3
"""Builds app/src/main/assets/words.txt: correctly spelt words for the answer marker.

Sources: the wbritish and wamerican word lists (SCOWL, free licence; see app/src/main/assets/NOTICE.txt)
plus every word used in the app's own lessons and theory questions. Run after changing lessons or theory.
"""
import json, os, re
HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "app", "src", "main", "assets")
words = set()
for f in ("/usr/share/dict/british-english", "/usr/share/dict/american-english"):
    for w in open(f, encoding="utf-8"):
        w = w.strip()
        if re.fullmatch(r"[a-z]{2,}", w):
            words.add(w)
base = len(words)
for f in ("lessons.json", "theory.json"):
    text = open(os.path.join(ASSETS, f), encoding="utf-8").read()
    text = re.sub(r"\\[nt]", " ", text)
    words |= {w.lower() for w in re.findall(r"(?<![A-Za-z])[A-Za-z][a-z]{3,}(?![A-Za-z])", text)}
with open(os.path.join(ASSETS, "words.txt"), "w", encoding="utf-8") as out:
    out.write("\n".join(sorted(words)) + "\n")
print(f"{len(words)} words ({len(words) - base} from the app's own text)")
