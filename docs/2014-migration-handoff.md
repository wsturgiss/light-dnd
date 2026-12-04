# 2014 (SRD 5.1) migration: handoff

Branch `feature/limited-use-resources`, local only. Don't push, don't open a PR, don't touch the phone or emulator-5554. light-verify on emulator-5556 is allowed.
Will's brief: `/tmp/light-dnd-full-2014-brief.md`; read it with `~/Documents/syncthing/omarchy-dotfiles/local-bin/herdr-core file read <path>`. It may be gone after a reboot. Its gist: the whole app becomes 2014, with no edition toggle and no invented content.

## Done
- `f332c0e`: Uses and rests by 2014 rules (`model/Uses.kt`, `Character.kt`, Rest screen). Partly verified on 5556.
- `d779493`: SRD 5.1 data.
  - `data/build_srd.py` reads 5e-bits `src/2014/en`.
  - `data/check_srd51.py` checks the output against the text of Wizards' PDF; all kinds are at 96–100%.
  - Assets regenerated: `races.json` and `backgrounds.json` are new, `species.json` is gone.
  - The About screen has the SRD 5.1 attribution.
  - `model/Migration.kt` (`Character.to2014()`, run in `Store.migrate`) renames Half-Plate Armor.
  - `Srd51Test` checks the data for 2024 leftovers.

To regenerate and check the data:

    mkdir -p /tmp/srd51/src   # 5e-SRD-*.json from 5e-bits src/2014/en (see build_srd.py SOURCE)
    curl -o /tmp/srd51/SRD_CC_v5.1.pdf https://media.wizards.com/2023/downloads/dnd/SRD_CC_v5.1.pdf
    pdftotext /tmp/srd51/SRD_CC_v5.1.pdf /tmp/srd51/srd-raw.txt
    python3 -I data/build_srd.py /tmp/srd51/src && python3 -I data/check_srd51.py /tmp/srd51/srd-raw.txt

- The builder and model (this commit): 2014 races and subraces (`RACES` in `Rules.kt`, tested against `creation.json`), Acolyte or a typed background, no origin feat, Versatile, Magic Initiate or Epic Boon. ASIs at 19, 2014 Expertise, no half-caster slots at 1st, prepared counts and the Wizard spellbook, subclass at `subclassLevel`, fighting styles from `ClassData.styles`. `Character.race`/`subrace` read old `species`/`lineage` keys; `to2014()` maps lineages (unmatched ones go to notes). The D&D Beyond import maps race and subrace. Checked with light-verify on emulator-5556 (partly verified: old saves and imports were unit-tested only).

- The six spells whose 5e-bits text was wrong (Fire Shield, Hold Monster, Magic Mouth, See Invisibility, Shillelagh, Water Breathing) now use the PDF's wording from `data/srd51_spell_text.json`. `check_srd51.py` checks each paragraph in order against the PDF, and the spells floor is now 100% (319/319). Checked on emulator-5556.

## Next
Nothing left from the brief. Optional: more backgrounds can only be typed in, since the SRD 5.1 has only Acolyte and the brief says not to invent them.

## Known data limits
- **Spells:** 5e-bits' text for 6 spells was wrong. `data/srd51_spell_text.json` supplies the PDF's text for those; `build_srd.py` stops if one of its names isn't in 5e-bits.
- **Other kinds:** `check_srd51.py` still lists a few entries per kind whose wording or name differs from the PDF. Examples are the arcane focus items, the monk and damage-type rules, and four monster traits. All are above their floors.
- **Starting gear:** option A takes every (a), option B every (b). That's legal, but not every mix is offered.
- **Lucky:** the SRD 5.1 has no Lucky feat. Luck Points in `Uses.kt` only show if an import adds a feat named Lucky.
