package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomMechanicsTest {

    private val made: Creation by lazy {
        Json.decodeFromString(java.io.File("src/main/assets/srd/creation.json").readText())
    }

    @Test
    fun thirdCasterSlotTableMatches2014Rules() {
        assertEquals(emptyList(), slotsFor(Caster.Third, 1))
        assertEquals(emptyList(), slotsFor(Caster.Third, 2))
        assertEquals(listOf(2), slotsFor(Caster.Third, 3))
        assertEquals(listOf(3), slotsFor(Caster.Third, 4))
        assertEquals(listOf(3), slotsFor(Caster.Third, 6))
        assertEquals(listOf(4, 2), slotsFor(Caster.Third, 7))
        assertEquals(listOf(4, 2), slotsFor(Caster.Third, 9))
        assertEquals(listOf(4, 3), slotsFor(Caster.Third, 10))
        assertEquals(listOf(4, 3, 2), slotsFor(Caster.Third, 13))
        assertEquals(listOf(4, 3, 3), slotsFor(Caster.Third, 16))
        assertEquals(listOf(4, 3, 3, 1), slotsFor(Caster.Third, 19))
        assertEquals(listOf(4, 3, 3, 1), slotsFor(Caster.Third, 20))
    }

    @Test
    fun casterAndSpellAbilityOverridesDriveSlotsLevelUpAndRest() {
        val fighter = Draft(
            name = "Kael",
            className = "Fighter",
            level = 3,
            subclass = "Spellblade",
            casterOverride = Caster.Third,
            spellAbilityOverride = Ability.INT,
            picks = mapOf("class" to setOf(Skill.Athletics, Skill.Perception)),
        ).build()

        assertEquals(Caster.Third, fighter.effectiveCaster)
        assertEquals(Ability.INT, fighter.effectiveSpellAbility)
        assertEquals(2, fighter.slots[0].max)
        assertEquals(0, fighter.slots[1].max)

        // level 3 -> 4 bumps 1st-level slots from 2 to 3
        val plan4 = fighter.levelPlan()!!
        assertEquals(3, plan4.newSlots[0])
        val lvl4 = fighter.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
        assertEquals(3, lvl4.slots[0].max)

        // level 6 -> 7 unlocks 2nd-level slots
        val lvl7 = lvl4.copy(level = 6).levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
        assertEquals(4, lvl7.slots[0].max)
        assertEquals(2, lvl7.slots[1].max)

        // Pact override refills slots on a short rest
        val pact = Character(
            className = "Fighter",
            level = 3,
            casterOverride = Caster.Pact,
            slots = listOf(Slots(0, 0), Slots(2, 2)) + List(7) { Slots() },
        )
        assertEquals(0, pact.shortRest().slots[1].used)
    }

    @Test
    fun customBackgroundSetsLanguagesAndTools() {
        val d = Draft(
            name = "Bram",
            className = "Fighter",
            race = "Dwarf",
            background = "Custom Guard",
            customBackgroundLanguages = 0,
            customBackgroundTools = listOf("Dice Set", "Land Vehicles"),
            picks = mapOf(
                "class" to setOf(Skill.Athletics, Skill.Intimidation),
                "background" to setOf(Skill.Insight, Skill.Perception),
            ),
            fightingStyle = "Defense",
        )
        assertEquals(0, d.languagesToPick)
        val b = Building(d, made)
        assertTrue(b.missing.isEmpty(), b.missing.toString())
        val c = b.build(emptyMap())
        assertEquals(listOf("Common", "Dwarvish"), c.languages)
        assertTrue("Dice Set" in c.training)
        assertTrue("Land Vehicles" in c.training)
    }

    @Test
    fun customRaceAppliesScoresSpeedHpSkillsLanguagesAndTraining() {
        val baseScores = Ability.entries.associateWith { 10 } + (Ability.STR to 14) + (Ability.CON to 13)
        val d = Draft(
            name = "Oren",
            className = "Barbarian",
            race = "Stonefolk",
            customRace = CustomRace(
                asi = mapOf(Ability.STR to 2, Ability.CON to 1),
                speed = 35,
                hpPerLevel = 1,
                skillCount = 1,
                extraLanguages = 1,
                training = listOf("Mason's Tools"),
            ),
            background = "Acolyte",
            base = baseScores,
            picks = mapOf(
                "class" to setOf(Skill.Athletics, Skill.Survival),
                "race" to setOf(Skill.Perception),
            ),
            languages = setOf("Giant", "Dwarvish", "Elvish"),
        )
        assertEquals(16, d.scores[Ability.STR])
        assertEquals(14, d.scores[Ability.CON])
        assertEquals(35, d.speed)
        // d12 + CON (+2) + 1 custom race HP/level
        assertEquals(15, d.maxHp)
        assertEquals(3, d.languagesToPick) // 2 Acolyte + 1 custom race
        val b = Building(d, made)
        assertTrue(b.missing.isEmpty(), b.missing.toString())
        val c = b.build(emptyMap())
        assertEquals(35, c.speed)
        assertEquals(1, c.bonusHpPerLevel)
        assertEquals(1, c.extraHpPerLevel)
        assertTrue("Mason's Tools" in c.training)
        assertTrue(Skill.Perception in c.skills)

        // level up automatically includes bonusHpPerLevel
        val up = c.levelUp(hitRoll = 7, raise = emptyMap(), expertise = emptySet())
        assertEquals(15 + 7 + 2 + 1, up.maxHp)

        // blank race blocks creation
        assertTrue("a race" in Draft(race = " ").missing)
    }

    @Test
    fun customSubraceOnSrdRaceMergesWithBaseRace() {
        val d = Draft(
            name = "Syl",
            className = "Ranger",
            race = "Elf",
            subrace = "Forest Elf",
            customRace = CustomRace(
                asi = mapOf(Ability.WIS to 1),
                speed = 35,
                training = listOf("Longbow"),
            ),
            base = Ability.entries.associateWith { 10 },
        )
        assertTrue(d.hasCustomSubrace)
        assertEquals(mapOf(Ability.DEX to 2, Ability.WIS to 1), d.racialBonus)
        assertEquals(35, d.speed)
        assertEquals(setOf(Skill.Perception, Skill.Insight, Skill.Religion), d.fixedSkills)
        assertEquals(listOf("Common", "Elvish"), d.knownLanguages)
        assertTrue("Longbow" in Building(d, made).training)
    }

    @Test
    fun featHooksApplyAndReverseCleanly() {
        val fighter = Character(
            name = "Talia",
            className = "Fighter",
            level = 4,
            scores = Ability.entries.associateWith { 10 } + (Ability.DEX to 14) + (Ability.CON to 13),
            saves = setOf(Ability.STR, Ability.CON),
            skills = mapOf(Skill.Stealth to Training.Expertise, Skill.Athletics to Training.Proficient),
            maxHp = 32,
            hp = 32,
            speed = 30,
        )

        // Half-feat (+1 CON -> mod +1 to +2 gives +4 retro HP) + WIS save + Perception + +2 HP/lvl (+8 retro HP) + init/AC/speed/use
        val feat = Feat(
            name = "Battle-Hardened",
            note = "p. 165",
            asi = mapOf(Ability.CON to 1),
            saves = setOf(Ability.WIS, Ability.CON),
            skills = setOf(Skill.Perception, Skill.Stealth),
            hpPerLevel = 2,
            initBonus = 5,
            acBonus = 1,
            speedBonus = 10,
            use = Use("Grit", 1, Recovery.Short, scale = UseScale.Proficiency),
        )
        val withFeat = fighter.withFeatAdded(feat)
        assertEquals(14, withFeat.score(Ability.CON))
        assertEquals(32 + 4 + 8, withFeat.maxHp)
        assertEquals(44, withFeat.hp)
        assertEquals(setOf(Ability.STR, Ability.CON, Ability.WIS), withFeat.saves)
        assertEquals(Training.Proficient, withFeat.training(Skill.Perception))
        // never downgrades existing Expertise
        assertEquals(Training.Expertise, withFeat.training(Skill.Stealth))
        assertEquals(2 + 5, withFeat.initiative)
        assertEquals(fighter.ac + 1, withFeat.ac)
        assertEquals(40, withFeat.speed)
        // scaled use resolves to proficiency bonus (+2 at level 4)
        val grit = withFeat.uses.first { it.name == "Grit" }
        assertEquals(2, grit.max)
        assertEquals(Recovery.Short, grit.recovery)

        // level up 4 -> 5 adds feat hpPerLevel (+2) and bumps PB-scaled use to 3
        val lvl5 = withFeat.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
        assertEquals(44 + 6 + 2 + 2, lvl5.maxHp)
        assertEquals(3, lvl5.uses.first { it.name == "Grit" }.max)

        // replacing the feat adjusts deltas without double-counting
        val edited = withFeat.withFeatReplaced(0, feat.copy(hpPerLevel = 1, initBonus = 2, speedBonus = 5))
        assertEquals(14, edited.score(Ability.CON))
        assertEquals(44 - 4, edited.maxHp)
        assertEquals(2 + 2, edited.initiative)
        assertEquals(35, edited.speed)

        // removing the feat reverses everything cleanly, keeps class CON save & Stealth Expertise, and clears spent use
        val spent = withFeat.spend("Grit")
        val removed = spent.withFeatRemoved(0)
        assertEquals(13, removed.score(Ability.CON))
        assertEquals(32, removed.maxHp)
        assertEquals(setOf(Ability.STR, Ability.CON), removed.saves)
        assertEquals(Training.None, removed.training(Skill.Perception))
        assertEquals(Training.Expertise, removed.training(Skill.Stealth))
        assertEquals(2, removed.initiative)
        assertEquals(fighter.ac, removed.ac)
        assertEquals(30, removed.speed)
        assertTrue(removed.uses.none { it.name == "Grit" })
        assertNull(removed.spent["Grit"])
    }

    @Test
    fun scaledExtraUsesFollowLevelAndModifiers() {
        val c = Character(
            className = "Cleric",
            level = 5,
            scores = Ability.entries.associateWith { 10 } + (Ability.WIS to 16) + (Ability.STR to 8),
            extraUses = listOf(
                Use("Flare", 1, Recovery.Long, scale = UseScale.Wis),
                Use("Ward", 1, Recovery.Short, scale = UseScale.Proficiency),
                Use("Might", 1, Recovery.Long, scale = UseScale.Str),
                Use("Reserve", 1, Recovery.Long, pool = true, scale = UseScale.Level),
            ),
        )
        assertEquals(3, c.uses.first { it.name == "Flare" }.max)
        assertEquals(3, c.uses.first { it.name == "Ward" }.max)
        // modifier scales never drop below 1
        assertEquals(1, c.uses.first { it.name == "Might" }.max)
        assertEquals(5, c.uses.first { it.name == "Reserve" }.max)
        assertTrue(c.uses.first { it.name == "Reserve" }.pool)

        // raising WIS and level updates resolved maximums automatically
        val boosted = c.copy(level = 9, scores = c.scores + (Ability.WIS to 18))
        assertEquals(4, boosted.uses.first { it.name == "Flare" }.max)
        assertEquals(4, boosted.uses.first { it.name == "Ward" }.max)
        assertEquals(9, boosted.uses.first { it.name == "Reserve" }.max)
    }

    @Test
    fun initBonusAndOldSaveCompatibility() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"name":"Legacy","className":"Rogue","feats":[{"name":"Alert","note":"book"}],"extraUses":[{"name":"Wand","max":5,"recovery":"Dawn"}]}"""
        val loaded = json.decodeFromString<Character>(old)
        assertEquals(0, loaded.initBonus)
        assertEquals(0, loaded.bonusHpPerLevel)
        assertNull(loaded.casterOverride)
        assertNull(loaded.spellAbilityOverride)
        assertEquals(UseScale.Fixed, loaded.extraUses.single().scale)
        assertEquals(emptyMap(), loaded.feats.single().asi)
        assertFalse(loaded.feats.single().summary().isEmpty())

        val rich = loaded.copy(
            initBonus = 3,
            bonusHpPerLevel = 1,
            casterOverride = Caster.Third,
            spellAbilityOverride = Ability.INT,
            customSpells = listOf(CustomSpell("Hex", 1, "bonus action, +1d6 necrotic"), CustomSpell("Frostbite", 0)),
            customFeatures = listOf(CustomFeature("Agonizing Blast", "+CHA to cantrip damage")),
        ).withFeatAdded(
            Feat("Custom", initBonus = 2, acBonus = 1, use = Use("Burst", 1, Recovery.Short, scale = UseScale.Proficiency)),
        )
        assertEquals(5, rich.initiative)
        assertEquals(2, rich.customSpells.size)
        assertEquals(1, rich.customFeatures.size)
        assertEquals(rich, json.decodeFromString<Character>(json.encodeToString(Character.serializer(), rich)))
    }

    @Test
    fun customLuckyFeatUseDoesNotDuplicateRuleUsesLuckPoints() {
        val c = Character(
            className = "Rogue",
            level = 4,
            feats = listOf(Feat("Lucky", use = Use("Lucky", 3, Recovery.Long))),
        )
        assertEquals(listOf("Lucky"), c.uses.map { it.name })
        assertEquals(3, c.uses.single().max)
    }
}
