package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * End-to-end mechanical scenarios exercising non-SRD 2014 archetypes purely through the app's
 * generic custom-mechanics hooks (custom races/subraces, custom backgrounds, starting/level-up
 * feats, 1/3-caster progression, combat bonuses, and scaling uses).
 */
class FullRulesScenarioTest {

    private val made: Creation by lazy {
        Json.decodeFromString(java.io.File("src/main/assets/srd/creation.json").readText())
    }

    @Test
    fun startingFeatHumanThirdCasterFighterLevelsOneToFive() {
        val baseScores = mapOf(
            Ability.STR to 15, Ability.DEX to 12, Ability.CON to 13,
            Ability.INT to 14, Ability.WIS to 10, Ability.CHA to 8,
        )
        val initFeat = Feat(name = "Quick Reflexes", note = "starting feat", initBonus = 5)
        val draft = Draft(
            name = "Vance",
            className = "Fighter",
            race = "Variant Folk",
            customRace = CustomRace(
                asi = mapOf(Ability.STR to 1, Ability.CON to 1),
                speed = 30,
                skillCount = 1,
                extraLanguages = 1,
            ),
            background = "Veteran",
            customBackgroundLanguages = 0,
            customBackgroundTools = listOf("Dice Set", "Land Vehicles"),
            base = baseScores,
            picks = mapOf(
                "class" to setOf(Skill.Athletics, Skill.Perception),
                "race" to setOf(Skill.Stealth),
                "background" to setOf(Skill.Intimidation, Skill.Survival),
            ),
            fightingStyle = "Defense",
            startingFeats = listOf(initFeat),
            languages = setOf("Dwarvish"),
        )
        assertEquals(16, draft.scores[Ability.STR])
        assertEquals(14, draft.scores[Ability.CON])
        assertEquals(1 + 5, draft.initiative) // DEX +1 + feat +5
        assertEquals(1, draft.languagesToPick) // 0 background + 1 custom race
        val building = Building(draft, made)
        assertTrue(building.missing.isEmpty(), building.missing.toString())

        val lvl1 = building.build(emptyMap())
        assertEquals(12, lvl1.maxHp) // d10 + CON +2
        assertEquals(6, lvl1.initiative)
        assertEquals(listOf("Common", "Dwarvish"), lvl1.languages)
        assertTrue("Dice Set" in lvl1.training && "Land Vehicles" in lvl1.training)
        assertEquals(listOf("Defense", "Quick Reflexes"), lvl1.feats.map { it.name })

        // Level 2 -> 3: choose a 1/3-caster subclass with INT casting ability
        val lvl2 = lvl1.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
        val lvl3 = lvl2.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
            .copy(subclass = "Arcane Knight", casterOverride = Caster.Third, spellAbilityOverride = Ability.INT)
            .withClassSlots(classInfo("Fighter"), 3)
        assertEquals(Caster.Third, lvl3.effectiveCaster)
        assertEquals(Ability.INT, lvl3.effectiveSpellAbility)
        assertEquals(2, lvl3.slots[0].max)
        assertEquals(12 + 8 + 8, lvl3.maxHp) // 28

        // Level 3 -> 4: take a +2 HP/level feat instead of ASI (retroactive +8 HP for levels 1..4)
        val tough = Feat(name = "Hardy", hpPerLevel = 2)
        val lvl4 = lvl3.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet()).withFeatAdded(tough)
        assertEquals(3, lvl4.slots[0].max)
        assertEquals(28 + 8 + 8, lvl4.maxHp) // 44

        // Level 4 -> 5: feat's +2 HP/level applies automatically on level up
        val lvl5 = lvl4.levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
        assertEquals(44 + 6 + 2 + 2, lvl5.maxHp) // 54
        assertEquals(3, lvl5.proficiency)
    }

    @Test
    fun customSubraceWoodlandScoutWithPassiveAndInitBonuses() {
        val baseScores = mapOf(
            Ability.STR to 10, Ability.DEX to 14, Ability.CON to 12,
            Ability.INT to 10, Ability.WIS to 14, Ability.CHA to 8,
        )
        val draft = Draft(
            name = "Lyra",
            className = "Ranger",
            race = "Elf",
            subrace = "Forest Elf",
            customRace = CustomRace(
                asi = mapOf(Ability.WIS to 1),
                speed = 35,
                training = listOf("Longbow", "Shortsword"),
            ),
            background = "Outrider",
            customBackgroundLanguages = 1,
            customBackgroundTools = listOf("Flute"),
            base = baseScores,
            picks = mapOf(
                "class" to setOf(Skill.Nature, Skill.Stealth, Skill.Survival),
                "background" to setOf(Skill.Athletics, Skill.Insight),
            ),
            languages = setOf("Sylvan"),
        )
        val building = Building(draft, made)
        assertTrue(building.missing.isEmpty(), building.missing.toString())
        val lvl1 = building.build(emptyMap())
        assertEquals(16, lvl1.score(Ability.DEX)) // 14 + 2 Elf
        assertEquals(15, lvl1.score(Ability.WIS)) // 14 + 1 custom subrace
        assertEquals(35, lvl1.speed)
        assertEquals(10 + 2 + 2, lvl1.passivePerception) // 10 + WIS +2 + PB +2 (Elf Perception)

        // Level 3 subclass adds WIS mod (+2) to initiative; level 4 feat adds +1 WIS and +5 passive perception
        val lvl4 = lvl1.copy(level = 3, initBonus = 2)
            .levelUp(hitRoll = 6, raise = emptyMap(), expertise = emptySet())
            .withFeatAdded(Feat(name = "Keen Eye", asi = mapOf(Ability.WIS to 1), passivePerceptionBonus = 5))
        assertEquals(16, lvl4.score(Ability.WIS))
        assertEquals(3 + 2, lvl4.initiative) // DEX +3 + initBonus +2
        assertEquals(10 + 3 + 2 + 5, lvl4.passivePerception) // 20
    }

    @Test
    fun armoredDwarfWizardWithConSaveHalfFeat() {
        val baseScores = mapOf(
            Ability.STR to 10, Ability.DEX to 12, Ability.CON to 13,
            Ability.INT to 15, Ability.WIS to 10, Ability.CHA to 8,
        )
        val draft = Draft(
            name = "Dain",
            className = "Wizard",
            race = "Dwarf",
            subrace = "Peak Dwarf",
            customRace = CustomRace(
                asi = mapOf(Ability.STR to 2),
                training = listOf("Light Armor", "Medium Armor"),
            ),
            background = "Acolyte",
            base = baseScores,
            picks = mapOf("class" to setOf(Skill.Arcana, Skill.History)),
            cantrips = setOf("Fire Bolt", "Light", "Mage Hand"),
            prepared = setOf("Alarm", "Detect Magic", "Identify", "Mage Armor", "Magic Missile", "Shield"),
            languages = setOf("Draconic", "Giant"),
        )
        val building = Building(draft, made)
        assertTrue(building.missing.isEmpty(), building.missing.toString())
        val lvl1 = building.build(emptyMap())
        assertEquals(12, lvl1.score(Ability.STR))
        assertEquals(15, lvl1.score(Ability.CON))
        assertTrue("Medium Armor" in lvl1.training)

        // Level 4: CON +1 half-feat with CON save proficiency (CON 15 -> 16 gives +4 retroactive HP)
        val lvl3 = lvl1.copy(level = 3, maxHp = 22, hp = 22)
        val conFeat = Feat(name = "Steadfast", asi = mapOf(Ability.CON to 1), saves = setOf(Ability.CON))
        val lvl4 = lvl3.levelUp(hitRoll = 4, raise = emptyMap(), expertise = emptySet()).withFeatAdded(conFeat)
        assertEquals(16, lvl4.score(Ability.CON))
        assertTrue(Ability.CON in lvl4.saves)
        assertEquals(22 + (4 + 2) + 4, lvl4.maxHp) // lvl4 gain (4 + old CON +2) + 4 retro from CON mod +2 -> +3
        assertEquals(3 + 2, lvl4.save(Ability.CON))
    }

    @Test
    fun skillExpertRogueWithDoublePbResourcePoolAndThirdCasterSlots() {
        val rogue = Character(
            name = "Nyx",
            className = "Rogue",
            level = 3,
            subclass = "Mindblade",
            casterOverride = Caster.Third,
            spellAbilityOverride = Ability.INT,
            scores = Ability.entries.associateWith { 10 } + (Ability.DEX to 15) + (Ability.INT to 14),
            skills = mapOf(
                Skill.Stealth to Training.Expertise,
                Skill.Perception to Training.Expertise,
                Skill.Acrobatics to Training.Proficient,
            ),
            extraUses = listOf(Use("Mind Dice", 1, Recovery.Short, pool = true, scale = UseScale.DoubleProficiency)),
        ).withClassSlots(classInfo("Rogue"), 3)

        assertEquals(4, rogue.uses.first { it.name == "Mind Dice" }.max) // 2 * PB(2)
        assertEquals(2, rogue.slots[0].max)

        // Level 4: skill-expert feat (+1 DEX, Arcana proficient, Acrobatics expertise)
        val expertFeat = Feat(
            name = "Specialist",
            asi = mapOf(Ability.DEX to 1),
            skills = setOf(Skill.Arcana),
            expertise = setOf(Skill.Acrobatics),
        )
        val lvl4 = rogue.levelUp(hitRoll = 5, raise = emptyMap(), expertise = emptySet()).withFeatAdded(expertFeat)
        assertEquals(16, lvl4.score(Ability.DEX))
        assertEquals(Training.Proficient, lvl4.training(Skill.Arcana))
        assertEquals(Training.Expertise, lvl4.training(Skill.Acrobatics))

        // Level 9: PB is +4 -> Mind Dice = 8; 1/3-caster slots = [4, 2]
        val lvl9 = lvl4.copy(level = 8).levelUp(hitRoll = 5, raise = emptyMap(), expertise = emptySet())
        assertEquals(8, lvl9.uses.first { it.name == "Mind Dice" }.max)
        assertEquals(4, lvl9.slots[0].max)
        assertEquals(2, lvl9.slots[1].max)

        // Removing the feat downgrades Acrobatics back to Proficient and keeps Rogue's Stealth Expertise
        val removed = lvl9.withFeatRemoved(0)
        assertEquals(Training.Proficient, removed.training(Skill.Acrobatics))
        assertEquals(Training.None, removed.training(Skill.Arcana))
        assertEquals(Training.Expertise, removed.training(Skill.Stealth))
    }

    @Test
    fun wisScalingSubclassUseAutomaticallyBumpsWhenFeatRaisesWis() {
        val cleric = Character(
            name = "Sera",
            className = "Cleric",
            level = 3,
            subclass = "Radiant",
            scores = Ability.entries.associateWith { 10 } + (Ability.WIS to 17),
            extraUses = listOf(Use("Flash", 1, Recovery.Long, scale = UseScale.Wis)),
        )
        assertEquals(3, cleric.uses.first { it.name == "Flash" }.max)

        // Level 4: +1 WIS half-feat with its own 1/long use bumps WIS 17 -> 18 (+4), scaling Flash to 4
        val touched = Feat(
            name = "Star-Touched",
            asi = mapOf(Ability.WIS to 1),
            use = Use("Star Step", 1, Recovery.Long),
        )
        val lvl4 = cleric.levelUp(hitRoll = 5, raise = emptyMap(), expertise = emptySet()).withFeatAdded(touched)
        assertEquals(18, lvl4.score(Ability.WIS))
        assertEquals(4, lvl4.uses.first { it.name == "Flash" }.max)
        assertEquals(1, lvl4.uses.first { it.name == "Star Step" }.max)

        // Spending and resting works across both uses
        val spent = lvl4.spend("Flash", 2).spend("Star Step", 1)
        assertEquals(2, spent.left(spent.uses.first { it.name == "Flash" }))
        assertEquals(0, spent.left(spent.uses.first { it.name == "Star Step" }))
        val rested = spent.longRest()
        assertEquals(4, rested.left(rested.uses.first { it.name == "Flash" }))
        assertEquals(1, rested.left(rested.uses.first { it.name == "Star Step" }))
    }

    @Test
    fun highMobilityMonkStacksAndReversesCombatFeats() {
        val monk = Character(
            name = "Kai",
            className = "Monk",
            level = 4,
            scores = Ability.entries.associateWith { 10 } + (Ability.DEX to 16) + (Ability.WIS to 16),
            maxHp = 27,
            hp = 27,
            speed = 40,
        )
        assertEquals(16, monk.ac) // Unarmored Defense 10 + 3 + 3

        val mobile = Feat(name = "Fleet", speedBonus = 10)
        val parry = Feat(name = "Twin Guard", acBonus = 1)
        val hardy = Feat(name = "Iron Body", hpPerLevel = 2)

        val stacked = monk.withFeatAdded(mobile).withFeatAdded(parry).withFeatAdded(hardy)
        assertEquals(50, stacked.speed)
        assertEquals(17, stacked.ac)
        assertEquals(35, stacked.maxHp)

        // JSON round-trip preserves all custom feat hooks
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val roundTripped = json.decodeFromString<Character>(json.encodeToString(Character.serializer(), stacked))
        assertEquals(stacked, roundTripped)

        // Removing all three returns to exact baseline
        val stripped = roundTripped.withFeatRemoved(2).withFeatRemoved(1).withFeatRemoved(0)
        assertEquals(40, stripped.speed)
        assertEquals(16, stripped.ac)
        assertEquals(27, stripped.maxHp)
    }
}
