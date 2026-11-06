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

## Next: the builder and model (one commit, then light-verify)
The builder still asks the 2024 questions. `RulesTest.aHumanSoldierFighterIsBuiltWhole` and `casterCountsAndMagicInitiate` are `@Ignore`d; rewrite them for 2014.

1. **`model/Rules.kt`**
   - `SPECIES` becomes the 2014 races. Use `creation.json` species for asi, speed, subAsi and asiChoose.
     - Dwarf: speed 25, plus Hill Dwarf's Dwarven Toughness (+1 HP per level).
     - Elf: Keen Senses gives Perception.
     - Half-Orc: Menacing gives Intimidation.
     - Half-Elf: 2 skills of your choice, and +1 to two scores.
     - Human: +1 to every score, no feat.
   - Drop the 2024 background ASIs: `BACKGROUNDS`, `backgroundBonuses` and `suggestedBonus` go. The background gives its skills, 2 languages and 15 gp.
   - Drop Human Versatile, origin feats and Magic Initiate (`INITIATE_*`, `versatileFeat`, `initiateCantrips`).
   - Expertise: Bard at 3 and 10, Rogue at 1 and 6, none for Ranger.
   - ASI levels gain 19 for every class (Fighter 4,6,8,12,14,16,19; Rogue 4,8,10,12,16,19). Remove `EPIC_BOON_LEVEL` and the epic boon in `levelPlan`.
   - Half casters (Paladin, Ranger) have no slots at level 1. From level 2, use the full-caster row for level ceil(level/2).
   - Prepared casters (Cleric, Druid, Paladin, Wizard) prepare ability mod + level (half the level for Paladin), minimum 1. Known casters use `levels[].p`.
   - The subclass comes at `ClassData.subclassLevel`; `Building.subclass` currently uses `>= 3`.
   - Fighting styles come from `ClassData.styles`: Fighter at 1, Paladin and Ranger at 2.
2. **`Character`**: rename `species` to `race` and `lineage` to `subrace`.
   - Use `@SerialName` / `JsonNames` so old saves load. The brief prefers a migration from old species to race.
   - Mapping: 2024 Orc → Half-Orc? No exact equivalent; keep the text and flag it. Goliath has no SRD 5.1 equivalent, so keep it as typed text. Map lineages: "Elven Lineage: High Elf" → High Elf; anything else → blank.
   - Keep the change non-destructive, and test it in `Srd51Test` or a migration test.
3. **Screens**
   - `CreateScreen.kt`: race and subrace pick, racial ASIs shown, no origin feat or Magic Initiate, Acolyte only (or a typed background).
   - Also `EditScreen.kt`, `FeaturesScreen.kt` (`Kind.Species` is now races) and `LevelUpScreen.kt` (no epic boon).
   - `HomeScreen` shows `c.species`.
   - The `SAMPLE` character in `Store.kt` uses 2024 names (Halfling Rogue, Criminal).
4. **`model/DdbImport.kt`**: map D&D Beyond race and subrace into the new fields. Its tests are in `DdbImportTest`.
5. **README.md**: replace the SRD 5.2 / 2024 wording (lines 4, 16, 25, 32, 58), and change the `Rules.kt` header comment (line 19, "SRD 5.2").

## Known data limits
- **Spells:** 6 have 5e-bits wording that differs from the PDF: Fire Shield, Hold Monster, Magic Mouth, See Invisibility, Shillelagh and Water Breathing. The fix is to take their text from the PDF; `check_srd51.py` lists them.
- **Starting gear:** option A takes every (a), option B every (b). That's legal, but not every mix is offered.
- **Lucky:** the SRD 5.1 has no Lucky feat. Luck Points in `Uses.kt` only show if an import adds a feat named Lucky.
