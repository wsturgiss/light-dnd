#!/usr/bin/env python3
"""Check the built SRD assets against the text of Wizards' own SRD 5.1 PDF.

    curl -o /tmp/SRD_CC_v5.1.pdf https://media.wizards.com/2023/downloads/dnd/SRD_CC_v5.1.pdf
    pdftotext /tmp/SRD_CC_v5.1.pdf /tmp/srd.txt
    ./data/check_srd51.py /tmp/srd.txt

First, every sentence of data/srd51_spell_text.json (the PDF wording used for spells whose
5e-bits text is wrong) must be in the PDF. Then, for every entry in tool/src/main/assets/srd/*.json it looks for the opening words of the
entry's own prose (or, for an entry with none, its name) in the PDF's text, with spacing, case
and punctuation evened out. It prints how many of each kind were found and every miss, and exits 1 if any
kind falls below its floor, so 2024 text (or anything not in the SRD 5.1) can't slip in.
"""
import json
import pathlib
import re
import sys

ASSETS = pathlib.Path(__file__).resolve().parent.parent / "tool/src/main/assets/srd"

# Fraction of entries whose name and opening words must be found. Below 1.0 only where 5e-bits'
# wording is known to differ from the PDF's (monster stat lines, rules rewritten as markdown).
FLOORS = {"spells": 1.0, "monsters": 0.9, "conditions": 1.0, "magic-items": 0.97, "equipment": 0.8,
          "races": 1.0, "backgrounds": 1.0, "feats": 1.0, "features": 0.9, "rules": 0.8}

# Names the tool gives that the PDF writes another way.
NAME_ALIASES = {"Crossbow, light": "light crossbow", "Crossbow, hand": "hand crossbow", "Crossbow, heavy": "heavy crossbow"}


def norm(text):
    text = text.replace("’", "'").replace("‘", "'").replace("“", '"').replace("”", '"').replace("—", "-").replace("–", "-")
    text = re.sub(r"-\s*\n\s*", "", text)  # words split over a line
    text = re.sub(r"[^a-z0-9]+", " ", text.lower())
    text = re.sub(r" ft(?= )", " feet", f" {text.strip()} ")  # 5e-bits writes "20 ft." where the PDF has "20 feet"
    return text


# Lines the tool builds from structured fields, not prose the PDF prints that way.
STAT_LINES = ("Components:", "Classes:", "Properties:", "Holds:", "Prerequisite:", "Saves:", "Skills:", "Senses:",
              "Languages:", "CR ", "Vulnerable:", "Resists:", "Immune:", "Condition immune:", "Strength ", "Disadvantage on",
              "**Skill Proficiencies:**", "**Languages:**")


def opening(body, words=8):
    """The first words of prose in an entry: not a stat line, heading or bold lead-in."""
    for line in body.split("\n"):
        line = line.strip()
        if not line or line.startswith(("@", "#")) or line.startswith(STAT_LINES):
            continue
        line = re.sub(r"^\*\*[^*]+\*\*\s*", "", line).replace("**", "").replace("*", "")
        w = norm(line).split()
        if len(w) >= 4:
            return " ".join(w[:words])
    return None


SPELL_TEXT = pathlib.Path(__file__).resolve().parent / "srd51_spell_text.json"


def in_order(sentences, pdf, gap=800):
    """The sentences appear in the PDF one after another, each within [gap] characters of the last
    (a column or page break can come between them). Short sentences recur across spells, so
    finding each one somewhere isn't enough."""
    first = norm(sentences[0])
    start = pdf.find(first)
    while start != -1:
        at, ok = start + len(first), True
        for sentence in sentences[1:]:
            i = pdf.find(norm(sentence), at - 1)
            if i == -1 or i - at > gap:
                ok = False
                break
            at = i + len(norm(sentence))
        if ok:
            return True
        start = pdf.find(first, start + 1)
    return False


def check_spell_text(pdf):
    """The PDF wording build_srd.py puts in place of 5e-bits' must be the PDF's, paragraph by paragraph."""
    fixes = {k: v for k, v in json.loads(SPELL_TEXT.read_text()).items() if not k.startswith("_")}
    misses = []
    for name, fix in fixes.items():
        for part in fix.get("desc", []) + fix.get("higher_level", []) + [fix.get("material", "")]:
            sentences = [x for x in re.split(r"(?<=[.!?])\s+", part) if x.strip()]
            if sentences and not in_order(sentences, pdf):
                misses.append((name, part))
    total = len(fixes)
    print(f"{'spell text':12} {total - len({n for n, _ in misses}):4}/{total:<4} PDF wordings found whole in the SRD 5.1 text")
    for n, part in misses:
        print(f"    missing paragraph: {n}  [{part[:60]}]")
    return bool(misses)


def main():
    pdf = norm(pathlib.Path(sys.argv[1]).read_text(errors="replace"))
    failed = check_spell_text(pdf)
    for path in sorted(ASSETS.glob("*.json")):
        kind = path.stem
        if kind not in FLOORS:
            continue
        entries = json.loads(path.read_text())
        misses = []
        for e in entries:
            name = norm(NAME_ALIASES.get(e["n"], e["n"]))
            name_ok = name in pdf or norm(e["n"].split(" (")[0]) in pdf or norm(re.sub(r",.*", "", e["n"])) in pdf
            o = opening(e["b"])
            text_ok = o is None or f" {o} " in pdf
            # the prose is the proof; an entry with none (a plain item) needs its name. 5e-bits names
            # table rows itself ("Belt of Hill Giant Strength"), so a name alone isn't required.
            if not (text_ok if o else name_ok):
                misses.append((e["n"], "name" if not o else "text", o))
        found = len(entries) - len(misses)
        share = found / len(entries) if entries else 1.0
        low = share < FLOORS[kind]
        failed |= low
        print(f"{kind:12} {found:4}/{len(entries):<4} found in the SRD 5.1 text ({share:.0%}){'  BELOW FLOOR' if low else ''}")
        for n, what, o in misses:
            print(f"    missing {what}: {n}" + (f"  [{o}]" if what == "text" else ""))
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
