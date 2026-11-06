#!/usr/bin/env python3
"""Turn the 5e-bits SRD 5.1 (2014 rules) JSON into the compact assets the tool reads.

The campaign plays the 2014 rules, so everything here is the SRD 5.1. `data/check_srd51.py`
then checks the output against the text of Wizards' own SRD 5.1 PDF.

    ./data/build_srd.py            # fetch from GitHub, write tool/src/main/assets/srd/
    ./data/build_srd.py <dir>      # read 5e-SRD-*.json already downloaded to <dir>

Each output file is a JSON array of entries (starting-gear.json aside; see starting_gear):

    {"n": name, "m": one-line summary, "b": body, ...kind-specific filter fields}

Bodies use a tiny line-based markup that the tool renders (see Markup.kt):

    "# Heading"   a section heading
    "@ text"      a monospaced line (stat rows, columns that must line up)
    "**Bold.**"   inline bold, as the SRD itself writes it

The output is checked in: Light's builder only copies src/main, so the tool
cannot run this at build time.
"""

import json
import pathlib
import re
import sys
import urllib.request

SOURCE = "https://raw.githubusercontent.com/5e-bits/5e-database/main/src/2014/en/5e-SRD-{}.json"
OUT = pathlib.Path(__file__).resolve().parent.parent / "tool/src/main/assets/srd"
ABILITIES = ["strength", "dexterity", "constitution", "intelligence", "wisdom", "charisma"]


def load(name, src_dir):
    name = name.removeprefix("5e-SRD-")
    if src_dir:
        data = json.loads((pathlib.Path(src_dir) / f"5e-SRD-{name}.json").read_text())
    else:
        with urllib.request.urlopen(SOURCE.format(name)) as r:
            data = json.load(r)
    return numbers(data)


def numbers(x):
    """5e-bits' 2014 files are consistent; this only guards against numbers stored as strings."""
    return x


def clean(text):
    """SRD text uses markdown line breaks ("  \n") and stray spaces after them; 5.1 text comes as paragraphs."""
    if isinstance(text, list):
        text = "\n\n".join(text)
    text = (text or "").replace("’", "'").replace("--", "-")
    text = re.sub(r" *\n *", "\n", text.strip())
    return re.sub(r"\n{3,}", "\n\n", text)


def signed(n):
    return f"+{n}" if n >= 0 else str(n)


def mod(score):
    return (score - 10) // 2


def ordinal(n):
    return {1: "1st", 2: "2nd", 3: "3rd"}.get(n, f"{n}th")


# Spells whose 5e-bits text differs from the SRD 5.1 PDF, with the PDF's wording (checked by check_srd51.py).
SPELL_TEXT = pathlib.Path(__file__).resolve().parent / "srd51_spell_text.json"


def spells(src):
    fixes = {k: v for k, v in json.loads(SPELL_TEXT.read_text()).items() if not k.startswith("_")}
    unknown = set(fixes) - {s["name"] for s in src}
    if unknown:
        sys.exit(f"srd51_spell_text.json names spells 5e-bits doesn't have: {sorted(unknown)}")
    out = []
    for s in src:
        fix = fixes.get(s["name"])
        if fix:
            s = {**s, **{k: v for k, v in fix.items() if k in ("desc", "higher_level")}}
            if "material" in fix:
                s["material"] = fix["material"][0].upper() + fix["material"][1:]
        level = s["level"]
        school = s["school"]["name"]
        kind = f"{school} cantrip" if level == 0 else f"{ordinal(level)}-level {school.lower()}"
        tags = [t for t, on in (("C", s.get("concentration")), ("R", s.get("ritual"))) if on]
        classes = [c["name"] for c in s.get("classes", [])]
        comps = ", ".join(s.get("components", []))
        if s.get("material"):
            comps += f" ({s['material'].rstrip('.')})"
        duration = s["duration"]
        if s.get("concentration") and not duration.lower().startswith("concentration"):
            duration = f"Concentration, {duration[0].lower()}{duration[1:]}"
        body = [
            f"@ Cast   {s['casting_time']}" + ("  ritual" if s.get("ritual") else ""),
            f"@ Range  {s['range']}",
            f"@ Time   {duration}",
            f"Components: {comps}",
            "",
            clean(s["desc"]),
        ]
        if s.get("higher_level"):
            body += ["", "# At higher levels", clean(s["higher_level"])]
        body += ["", f"Classes: {', '.join(classes)}"]
        out.append({
            "n": s["name"],
            "m": kind + (" · " + " ".join(tags) if tags else ""),
            "b": "\n".join(body),
            "l": level,
            "c": classes,
        })
    return out


def monsters(src):
    out = []
    for m in src:
        cr = m["challenge_rating"]
        cr_text = {0.125: "1/8", 0.25: "1/4", 0.5: "1/2"}.get(cr, str(int(cr)) if cr == int(cr) else str(cr))
        ac = m["armor_class"][0]
        ac_text = f"{ac['value']}" + (f" ({ac['type']})" if ac.get("type") not in (None, "dex") else "")
        speed = ", ".join(v if k == "walk" else f"{k} {v}" for k, v in m["speed"].items() if isinstance(v, str))
        scores = [m[a] for a in ABILITIES]
        rows = [f"{a[:3].upper()} {s:>2} {signed(mod(s)):>2}" for a, s in zip(ABILITIES, scores)]
        body = [
            f"@ AC {ac_text}   HP {m['hit_points']} ({m['hit_points_roll']})",
            f"@ Speed {speed}",
            "",
            "@ " + "   ".join(rows[:3]),
            "@ " + "   ".join(rows[3:]),
            "",
        ]
        saves = [f"{p['proficiency']['name'].split(': ')[1]} {signed(p['value'])}"
                 for p in m["proficiencies"] if p["proficiency"]["index"].startswith("saving-throw")]
        skills = [f"{p['proficiency']['name'].split(': ')[1]} {signed(p['value'])}"
                  for p in m["proficiencies"] if p["proficiency"]["index"].startswith("skill")]
        if saves:
            body.append(f"Saves: {', '.join(saves)}")
        if skills:
            body.append(f"Skills: {', '.join(skills)}")
        for label, key in (("Vulnerable", "damage_vulnerabilities"), ("Resists", "damage_resistances"),
                           ("Immune", "damage_immunities")):
            if m.get(key):
                body.append(f"{label}: {', '.join(m[key])}")
        if m.get("condition_immunities"):
            body.append("Condition immune: " + ", ".join(c["name"] for c in m["condition_immunities"]))
        senses = ", ".join(f"{k.replace('_', ' ')} {v}" for k, v in m["senses"].items())
        body.append(f"Senses: {senses}")
        body.append(f"Languages: {m.get('languages') or 'none'}")
        body.append(f"CR {cr_text} ({m['xp']:,} XP)  PB +{m['proficiency_bonus']}")
        for title, key in (("Traits", "special_abilities"), ("Actions", "actions"),
                           ("Reactions", "reactions"), ("Legendary actions", "legendary_actions")):
            items = m.get(key) or []
            if not items:
                continue
            body += ["", f"# {title}"]
            for a in items:
                usage = a.get("usage") or {}
                note = ""
                if usage.get("type") == "per day" and "/Day" not in a["name"]:
                    note = f" ({usage['times']}/day)"
                elif usage.get("type") == "recharge on roll" and "Recharge" not in a["name"]:
                    note = f" (recharge {usage.get('min_value', 6)}-6)"
                elif usage.get("type") == "recharge after rest" and "Recharge" not in a["name"]:
                    note = " (recharges after a " + " or ".join(usage.get("rest_types", ["rest"])) + " rest)"
                body.append(f"**{a['name']}{note}.** {clean(a['desc'])}")
        out.append({
            "n": m["name"],
            "m": f"CR {cr_text} · {m['size']} {m['type']}",
            "b": "\n".join(body),
            "cr": cr,
        })
    return out


def conditions(src):
    return [{"n": c["name"], "m": "Condition", "b": clean(c["desc"])} for c in src]


def magic_items(src):
    out = []
    for i in src:
        if i.get("variant"):
            continue  # 5e-bits writes a text per variant; the SRD's own is the parent's, with its table
        desc = clean(i["desc"])
        # The first paragraph restates type and rarity ("Weapon (any sword), rare"): keep it as a
        # mono line so it reads as a header, not as the opening of the prose.
        first, _, rest = desc.partition("\n")
        meta = [i["equipment_category"]["name"], i["rarity"]["name"]]
        if "attunement" in first:
            meta.append("attunement")
        out.append({
            "n": i["name"],
            "m": " · ".join(meta),
            "b": f"@ {first}\n\n{rest.strip()}" if rest.strip() else first,
        })
    return out


def equipment(src):
    out = []
    for e in src:
        if e.get("weapon_category"):
            cat = f"{e['category_range']} Weapon"
        elif e.get("armor_category"):
            cat = "Shield" if e["armor_category"] == "Shield" else f"{e['armor_category']} Armor"
        else:
            cat = (e.get("gear_category") or e.get("tool_category") or e.get("vehicle_category") or e["equipment_category"])
            cat = cat["name"] if isinstance(cat, dict) else cat
        cost = f"{e['cost']['quantity']} {e['cost']['unit']}" if e.get("cost") else ""
        weight = f"{e['weight']:g} lb" if e.get("weight") else ""
        body = []
        if e.get("damage"):
            d = e["damage"]
            line = f"@ {d['damage_dice']} {d['damage_type']['name'].lower()}"
            if e.get("two_handed_damage"):
                line += f"  ({e['two_handed_damage']['damage_dice']} two-handed)"
            body.append(line)
        if e.get("range") and e["range"].get("long"):
            body.append(f"@ Range {e['range']['normal']}/{e['range']['long']} ft.")
        if e.get("properties"):
            body.append("Properties: " + ", ".join(p["name"] for p in e["properties"]))
        if e.get("armor_class"):
            a = e["armor_class"]
            ac = f"{a['base']}" + (" + Dex" if a.get("dex_bonus") else "")
            if a.get("max_bonus"):
                ac += f" (max {a['max_bonus']})"
            body.append(f"@ AC {('+' + ac) if e.get('armor_category') == 'Shield' else ac}")
            if e.get("str_minimum"):
                body.append(f"Strength {e['str_minimum']} required")
            if e.get("stealth_disadvantage"):
                body.append("Disadvantage on Stealth")
        if e.get("contents"):
            body.append("Holds: " + ", ".join(f"{c['quantity']} {c['item']['name']}" if c["quantity"] > 1 else c["item"]["name"]
                                              for c in e["contents"]))
        if e.get("desc") and e["name"] not in NOT_SRD_TEXT:
            body += ["", clean(e["desc"])]
        out.append({
            "n": e["name"],
            "m": " · ".join(x for x in (cat, cost, weight) if x),
            "b": "\n".join(body).strip() or cat,
            "w": e.get("weight") or 0,
        })
    return out


# Pack contents 5e-bits describes in its own words; the SRD only names them in the packs.
NOT_SRD_TEXT = {"Alms box", "Block of incense", "Censer", "Little bag of sand", "Small knife", "String (10 feet)", "Vestments"}


def starting_gear(classes, backgrounds, equipment_src):
    """Each class's and background's starting equipment as lettered options.

        {"Fighter": [{"i": [[name, count, weight, in_srd], ...], "gp": 0}, ...], "Acolyte": [...]}

    SRD 5.1 gives each class several "(a) ... or (b) ..." choices plus fixed items. Option A takes
    every (a), option B every (b) (or the last there is), and so on: each is a legal kit, though
    not every mix. An item "of your choice" (a martial weapon, an instrument) goes in under its
    generic name, with a fifth element listing what it can be: [[name, weight], ...].
    """
    by_index = {e["index"]: e for e in equipment_src}
    in_category = {}
    for e in equipment_src:
        in_category.setdefault(e["equipment_category"]["index"], []).append(e)
    cats = {}

    def each(e):
        # the SRD weighs some things by the bundle (20 arrows: 1 lb); the bag weighs each one
        return ((e or {}).get("weight") or 0) / ((e or {}).get("quantity") or 1)

    def category(index):
        if index not in cats:
            cats[index] = [[e["name"], each(e)] for e in in_category.get(index, [])]
            if not cats[index]:
                # categories like "martial-melee-weapons" are filters over weapons
                parts = index.split("-")
                rng = "Melee" if "melee" in parts else "Ranged" if "ranged" in parts else None
                kind = "Simple" if "simple" in parts else "Martial" if "martial" in parts else None
                cats[index] = [[e["name"], each(e)] for e in equipment_src if e.get("weapon_category")
                               and (kind is None or e["weapon_category"] == kind) and (rng is None or e["weapon_range"] == rng)]
                if "weapon" not in index:
                    cats[index] = [[e["name"], each(e)] for e in equipment_src
                                   if index in (e.get("gear_category") or {}).get("index", "") or
                                   index.removesuffix("s") in (e.get("tool_category") or "").lower().replace(" ", "-")]
        return cats[index]

    def items(opt):
        t = opt["option_type"]
        if t == "multiple":
            return [x for o in opt["items"] for x in items(o)]
        if t == "counted_reference":
            e = by_index.get(opt["of"]["index"])
            return [[e["name"] if e else opt["of"]["name"], opt["count"], each(e), e is not None]]
        if t == "choice":
            ch = opt["choice"]
            src = ch["from"]
            if src["option_set_type"] == "equipment_category":
                choices = category(src["equipment_category"]["index"])
                name = src["equipment_category"]["name"].removesuffix("s")
            else:
                choices = [c for o in src["options"] for it in items(o) for c in ([[it[0], it[2]]] if len(it) == 4 else it[4])]
                name = ch.get("desc") or "Item"
            name = re.sub(r"^(a|an|any|two|one)\s+", "", name, flags=re.I).strip()
            name = PLURALS.get(name, name)
            name = name[0].upper() + name[1:]
            return [[name.replace("’", "'"), ch.get("choose", 1), 0, False, choices]]
        return []

    def options(fixed, groups):
        def alts(g):
            return g["from"]["options"] if g["from"]["option_set_type"] == "options_array" else [{"option_type": "choice", "choice": g}]
        width = max((len(alts(g)) for g in groups), default=1)
        out = []
        for k in range(width):
            parts = list(fixed)
            for g in groups:
                opts = alts(g)
                parts += items(opts[min(k, len(opts) - 1)])
            out.append(parts)
        return out

    out = {}
    for c in classes:
        fixed = [x for se in c["starting_equipment"] for x in items({"option_type": "counted_reference", "count": se["quantity"], "of": se["equipment"]})]
        out[c["name"]] = [{"i": merge(p), "gp": 0} for p in options(fixed, c["starting_equipment_options"])]
    for b in backgrounds:
        fixed = [x for se in b["starting_equipment"] for x in items({"option_type": "counted_reference", "count": se["quantity"], "of": se["equipment"]})]
        gp = (b.get("starting_gold") or {}).get("quantity", 0)
        fixed += BACKGROUND_EXTRAS.get(b["name"], [])
        out[b["name"]] = [{"i": merge(p), "gp": gp} for p in options(fixed, b["starting_equipment_options"])]
    for choices_ in out.values():
        for c in choices_:
            for it in c["i"]:
                if it[0] == "Holy Symbol" or it[0].startswith("Holy Symbols"):
                    it[0] = "Holy Symbol"
    return out


PLURALS = {"Arcane Foci": "Arcane Focus", "Druidic Foci": "Druidic Focus", "Holy Symbols": "Holy Symbol"}

# What the SRD 5.1's Acolyte text lists that 5e-bits' item list leaves out (they aren't SRD items).
BACKGROUND_EXTRAS = {"Acolyte": [["Prayer book", 1, 0, False], ["Stick of incense", 5, 0, False], ["Vestments", 1, 0, False]]}


def merge(parts):
    """The same item twice in a kit is one line with the counts added."""
    out = []
    for p in parts:
        same = next((q for q in out if q[0] == p[0] and len(q) == len(p) == 4), None)
        if same:
            same[1] += p[1]
        else:
            out.append(list(p))
    return out


# SRD 5.1 headings for the subclasses 5e-bits names by a short form.
SUBCLASS_NAMES = {
    "Berserker": "Path of the Berserker", "Lore": "College of Lore", "Life": "Life Domain",
    "Land": "Circle of the Land", "Champion": "Champion", "Open Hand": "Way of the Open Hand",
    "Devotion": "Oath of Devotion", "Hunter": "Hunter", "Thief": "Thief", "Draconic": "Draconic Bloodline",
    "Fiend": "The Fiend", "Evocation": "School of Evocation",
}

# The level each class picks its subclass at, by the 2014 class tables.
SUBCLASS_LEVEL = {"Cleric": 1, "Sorcerer": 1, "Warlock": 1, "Druid": 2, "Wizard": 2}


def races(src, subraces, traits):
    """Each race with its traits in full, then each subrace as its own entry."""
    by_index = {t["index"]: t for t in traits}

    def asi(bonuses):
        return ", ".join(f"{b['ability_score']['name']} +{b['bonus']}" for b in bonuses)

    def body(refs):
        out = []
        for r in refs:
            t = by_index.get(r["index"])
            if t:
                out += [f"# {t['name']}", clean(t["desc"]), ""]
        return "\n".join(out).strip()

    out = []
    for r in src:
        head = [f"@ Ability scores  {asi(r['ability_bonuses'])}" + (" and 2 others +1" if r.get("ability_bonus_options") else ""),
                f"@ Size {r['size']}   Speed {r['speed']} ft.", "",
                f"**Age.** {clean(r['age'])}", f"**Alignment.** {clean(r['alignment'])}",
                f"**Size.** {clean(r['size_description'])}", f"**Languages.** {clean(r['language_desc'])}", ""]
        b = "\n".join(head) + body(r["traits"])
        if r["subraces"]:
            b += "\n\n# Choose one\n" + "\n".join(f"@ {k['name']}" for k in r["subraces"])
        out.append({"n": r["name"], "m": f"Race · {r['size']} · speed {r['speed']} ft.", "b": b})
    for k in subraces:
        b = f"@ Ability scores  {asi(k['ability_bonuses'])}\n\n{clean(k['desc'])}\n\n" + body(k["racial_traits"])
        out.append({"n": k["name"], "m": f"Subrace · {k['race']['name']}", "b": b.strip()})
    return out


def fighting_styles(features):
    """Fighting Style options, by their short names, once each (the Fighter's text is the full one)."""
    seen = {}
    for f in features:
        if f["name"].startswith("Fighting Style: "):
            short = f["name"].removeprefix("Fighting Style: ")
            seen.setdefault(short, {"n": short, "m": "Fighting style", "b": clean(f["desc"]), "by": []})
            seen[short]["by"].append(f["class"]["name"])
    return list(seen.values())


def feats(src, styles):
    out = []
    for f in src:
        body = clean(f["desc"])
        pre = [f"{p['ability_score']['name']} {p['minimum_score']}" for p in f.get("prerequisites") or [] if p.get("ability_score")]
        if pre:
            body = f"Prerequisite: {', '.join(pre)} or higher\n\n" + body
        out.append({"n": f["name"], "m": "Feat", "b": body})
    out += [{k: v for k, v in s.items() if k != "by"} for s in styles]
    return out


def feature_names(features, subclasses):
    """Look up names for class and subclass features: a name two classes share gets its class or subclass."""
    from collections import defaultdict
    owners = defaultdict(set)
    for f in features:
        if f.get("parent") or f["name"].startswith("Fighting Style: "):
            continue
        owners[f["name"]].add(SUBCLASS_NAMES[f["subclass"]["name"]] if f.get("subclass") else f["class"]["name"])
    for sc in subclasses:
        owners[SUBCLASS_NAMES[sc["name"]]].add("subclass")
    names = {}
    for f in features:
        owner = SUBCLASS_NAMES[f["subclass"]["name"]] if f.get("subclass") else f["class"]["name"]
        names[f["index"]] = f["name"] if len(owners[f["name"]]) <= 1 else f"{f['name']} ({owner})"
    return names


def class_features(features, subclasses, names):
    """One entry per feature name: the text, the levels it comes at, and its options (a land, a fighting style)."""
    from collections import OrderedDict
    by_name = OrderedDict()
    children = {}
    for f in features:
        if f.get("parent"):
            children.setdefault(f["parent"]["index"], []).append(f)
    for f in features:
        if f.get("parent") or f["name"].startswith("Fighting Style: "):
            continue
        n = names[f["index"]]
        owner = SUBCLASS_NAMES[f["subclass"]["name"]] if f.get("subclass") else f["class"]["name"]
        e = by_name.setdefault(n, {"n": n, "owner": owner, "levels": [], "b": clean(f["desc"])})
        e["levels"].append(f["level"])
        for c in children.get(f["index"], []):
            if not c["name"].startswith("Fighting Style: "):
                e["b"] += f"\n\n# {c['name'].split(': ', 1)[-1]}\n{clean(c['desc'])}"
    out = []
    for e in by_name.values():
        lv = sorted(set(e["levels"]))
        out.append({"n": e["n"], "m": f"{e['owner']} {', '.join(map(str, lv))}", "b": e["b"]})
    for sc in subclasses:
        full = SUBCLASS_NAMES[sc["name"]]
        mine = [f for f in features if f.get("subclass", {}).get("name") == sc["name"] and not f.get("parent")]
        seen, lines = set(), []
        for f in sorted(mine, key=lambda f: f["level"]):
            if names[f["index"]] not in seen:
                seen.add(names[f["index"]])
                lines.append(f"@ {f['level']:>2}  {names[f['index']]}")
        out.append({"n": full, "m": f"{sc['class']['name']} subclass · {sc['subclass_flavor']}",
                    "b": "\n".join([clean(sc["desc"]), "", "# Features"] + lines).strip()})
    return out


SKILL_NAMES = {"Animal Handling", "Sleight of Hand"}


def creation(classes, levels, features, subclasses, race_src, subraces, backgrounds, feats_src, styles, languages, names):
    """What the character builder chooses from, as names that match Look up entries."""
    def skill_names(pc):
        return [o["item"]["name"].removeprefix("Skill: ") for o in pc["from"]["options"] if "skill" in o["item"]["index"]]

    out = {"classes": {}, "species": {}, "backgrounds": {}, "feats": {}, "languages": {}}
    for c in classes:
        skill_choice = next(pc for pc in c["proficiency_choices"] if "skill" in json.dumps(pc["from"]))
        other = [pc["desc"].replace("’", "'") for pc in c["proficiency_choices"] if pc is not skill_choice]
        sc = next((x for x in subclasses if x["class"]["index"] == c["index"]), None)
        rows = []
        for lv in range(1, 21):
            row = next(x for x in levels if x.get("class", {}).get("index") == c["index"]
                       and x["level"] == lv and not x.get("subclass"))
            sub = next((x for x in levels if sc and x.get("subclass", {}).get("index") == sc["index"] and x["level"] == lv), None)
            casting = row.get("spellcasting") or {}
            rows.append({
                "f": list(dict.fromkeys(names[f["index"]] for f in row["features"] if f["index"] in names
                                        and not f["name"].startswith("Fighting Style: "))),
                "sf": list(dict.fromkeys(names[f["index"]] for f in (sub or {}).get("features", []) if f["index"] in names)),
                "c": casting.get("cantrips_known", 0),
                # spells known; 0 for the classes that prepare from their whole list (worked out from level and score)
                "p": casting.get("spells_known", 0),
            })
        out["classes"][c["name"]] = {
            "hitDie": c["hit_die"],
            "saves": [s["name"] for s in c["saving_throws"]],
            "skills": skill_names(skill_choice),
            "skillCount": skill_choice["choose"],
            "training": [p["name"].removeprefix("Tool: ") for p in c["proficiencies"]
                         if not p["name"].startswith("Saving Throw") and not p["name"].startswith("Skill: ")],
            "toolChoice": other[0] if other else None,
            "subclass": SUBCLASS_NAMES[sc["name"]] if sc else None,
            "subclassLevel": SUBCLASS_LEVEL.get(c["name"], 3),
            "styles": [s["n"] for s in styles if c["name"] in s["by"]],
            "levels": rows,
        }
    for r in race_src:
        kinds = [k for k in subraces if k["race"]["index"] == r["index"]]
        out["species"][r["name"]] = {
            "size": r["size"],
            "traits": [t["name"] for t in r["traits"]],
            "choice": "Subrace" if kinds else None,
            "options": [k["name"] for k in kinds],
            "speed": r["speed"],
            "asi": {b["ability_score"]["name"]: b["bonus"] for b in r["ability_bonuses"]},
            "asiChoose": (r.get("ability_bonus_options") or {}).get("choose", 0),
            "subAsi": {k["name"]: {b["ability_score"]["name"]: b["bonus"] for b in k["ability_bonuses"]} for k in kinds},
        }
    for b in backgrounds:
        out["backgrounds"][b["name"]] = {
            "feat": None,
            "feature": b["feature"]["name"],
            "skills": [p["name"].removeprefix("Skill: ") for p in b["starting_proficiencies"] if p["name"].startswith("Skill: ")],
            "tools": [p["name"].removeprefix("Tool: ") for p in b["starting_proficiencies"] if not p["name"].startswith("Skill: ")],
            "languages": (b.get("language_options") or {}).get("choose", 0),
        }
    out["feats"]["general"] = [f["name"] for f in feats_src]
    out["feats"]["fighting-style"] = [s["n"] for s in styles]
    for l in languages:
        if l["name"] in CLASS_LANGUAGES:
            continue
        out["languages"].setdefault("rare" if l["type"] == "Exotic" else "standard", []).append(l["name"])
    return out


# Languages a class feature teaches (Druid, Rogue), not ones a new character picks.
CLASS_LANGUAGES = {"Druidic", "Thieves' Cant"}


def backgrounds_lookup(src):
    out = []
    for b in src:
        skills = [p["name"].removeprefix("Skill: ") for p in b["starting_proficiencies"]]
        lines = [f"**Skill Proficiencies:** {', '.join(skills)}",
                 f"**Languages:** {(b.get('language_options') or {}).get('choose', 0)} of your choice",
                 "", f"# Feature: {b['feature']['name']}", clean(b["feature"]["desc"])]
        out.append({"n": b["name"], "m": "Background", "b": "\n".join(lines)})
    return out


def rules(skills, props, damage, sections):
    out = []
    for s in skills:
        out.append({"n": s["name"], "m": f"Skill · {s['ability_score']['name']}", "b": clean(s["desc"])})
    for p in props:
        out.append({"n": p["name"], "m": "Weapon property", "b": clean(p["desc"])})
    for d in damage:
        out.append({"n": d["name"], "m": "Damage type", "b": clean(d["desc"])})
    for r in sections:
        text = clean(r["desc"])
        # 5e-bits keeps the section as markdown; headings and tables become the tool's markup
        text = re.sub(r"^#+\s*", "# ", text, flags=re.M)
        text = re.sub(r"^\|(.*)\|\s*$", lambda m: "@ " + "  ".join(c.strip() for c in m.group(1).split("|")), text, flags=re.M)
        text = "\n".join(l for l in text.split("\n") if not re.fullmatch(r"@ [-: ]*", l))
        text = text.split("\n", 1)[1].strip() if text.startswith("# ") else text
        out.append({"n": r["name"], "m": "Rule", "b": text})
    return out


def main():
    src_dir = sys.argv[1] if len(sys.argv) > 1 else None
    OUT.mkdir(parents=True, exist_ok=True)
    equipment_src = load("5e-SRD-Equipment", src_dir)
    classes, subclasses, features = load("5e-SRD-Classes", src_dir), load("5e-SRD-Subclasses", src_dir), load("5e-SRD-Features", src_dir)
    race_src, subrace_src, traits_src = load("5e-SRD-Races", src_dir), load("5e-SRD-Subraces", src_dir), load("5e-SRD-Traits", src_dir)
    backgrounds_src, feats_src = load("5e-SRD-Backgrounds", src_dir), load("5e-SRD-Feats", src_dir)
    names = feature_names(features, subclasses)
    styles = fighting_styles(features)
    kinds = {
        "spells": spells(load("5e-SRD-Spells", src_dir)),
        "monsters": monsters(load("5e-SRD-Monsters", src_dir)),
        "conditions": conditions(load("5e-SRD-Conditions", src_dir)),
        "magic-items": magic_items(load("5e-SRD-Magic-Items", src_dir)),
        "equipment": equipment(equipment_src),
        "races": races(race_src, subrace_src, traits_src),
        "backgrounds": backgrounds_lookup(backgrounds_src),
        "feats": feats(feats_src, styles),
        "features": class_features(features, subclasses, names),
        "rules": rules(load("5e-SRD-Skills", src_dir), load("5e-SRD-Weapon-Properties", src_dir),
                       load("5e-SRD-Damage-Types", src_dir), load("5e-SRD-Rule-Sections", src_dir)),
    }
    for old in ("species",):
        (OUT / f"{old}.json").unlink(missing_ok=True)
    for kind, entries in kinds.items():
        entries.sort(key=lambda e: e["n"].lower())
        path = OUT / f"{kind}.json"
        path.write_text(json.dumps(entries, ensure_ascii=False, separators=(",", ":")))
        print(f"{kind:12} {len(entries):4} entries  {path.stat().st_size // 1024:5} KB")
    made = creation(classes, load("5e-SRD-Levels", src_dir), features, subclasses, race_src, subrace_src,
                    backgrounds_src, feats_src, styles, load("5e-SRD-Languages", src_dir), names)
    path = OUT / "creation.json"
    path.write_text(json.dumps(made, ensure_ascii=False, separators=(",", ":")))
    print(f"{'creation':12} {len(made['classes']):4} classes  {path.stat().st_size // 1024:5} KB")
    gear = starting_gear(classes, backgrounds_src, equipment_src)
    path = OUT / "starting-gear.json"
    path.write_text(json.dumps(gear, ensure_ascii=False, separators=(",", ":")))
    print(f"{'starting-gear':12} {len(gear):4} sources  {path.stat().st_size // 1024:5} KB")


if __name__ == "__main__":
    main()
