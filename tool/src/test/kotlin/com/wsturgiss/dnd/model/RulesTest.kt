package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesTest {

    @Test
    fun suggestedFighterIsReadyButForNameAndSkills() {
        val d = Draft()
        assertEquals("Human", d.race)
        assertEquals("Acolyte", d.background)
        assertEquals(listOf("a name", "2 fighter skills"), d.missing)
        // standard array by the fighter's priority, then the Human's +1 to every score
        assertEquals(16, d.scores[Ability.STR])
        assertEquals(15, d.scores[Ability.CON])
        assertEquals(9, d.scores[Ability.INT])
        assertEquals(10 + 2, d.maxHp)
        // Acolyte: Insight and Religion
        assertEquals(setOf(Skill.Insight, Skill.Religion), d.trained)
    }

    @Test
    fun buildsTheSheet() {
        val d = Draft(
            name = "Tor",
            className = "Barbarian",
            race = "Dwarf",
            picks = mapOf("class" to setOf(Skill.Perception, Skill.Survival)),
        )
        assertTrue(d.missing.isEmpty(), d.missing.toString())
        val c = d.build()
        assertEquals("Dwarf", c.race)
        // the SRD's one dwarf subrace comes with it: +2 CON, +1 WIS
        assertEquals("Hill Dwarf", c.subrace)
        assertEquals(16, c.score(Ability.CON))
        assertEquals(12 + 1, c.score(Ability.WIS))
        assertEquals(setOf(Ability.STR, Ability.CON), c.saves)
        assertEquals(setOf(Skill.Insight, Skill.Religion, Skill.Perception, Skill.Survival), c.skills.keys)
        // d12 + CON +3 + Dwarven Toughness
        assertEquals(16, c.maxHp)
        // Unarmored Defense: 10 + DEX +1 + CON +3
        assertEquals(14, c.ac)
        assertEquals(25, c.speed)
        assertEquals(listOf("Common", "Dwarvish"), c.languages)
        assertTrue(c.slots.all { it.max == 0 })
    }

    @Test
    fun higherStartingLevelTakesTheAverage() {
        // Human: every score 11, so CON +0
        val d = Draft(className = "Wizard", level = 3, base = Ability.entries.associateWith { 10 })
        assertEquals(6 + 2 * 4, d.maxHp)
        // Dwarven Toughness at every level
        assertEquals(6 + 2 * 4 + 3, d.copy(race = "Dwarf", base = d.baseScores - Ability.CON + (Ability.CON to 8)).maxHp)
        assertEquals(listOf(4, 2), slotsFor(d.cls, 3))
    }

    @Test
    fun armor() {
        val scores = mapOf(Ability.DEX to 18, Ability.WIS to 16)
        val monk = classInfo("Monk")
        assertEquals(10 + 4 + 3, armorClass(ARMOR.first(), false, scores, monk))
        assertEquals(10 + 4 + 2, armorClass(ARMOR.first(), true, scores, monk))
        assertEquals(15 + 2, armorClass(ARMOR.first { it.name == "Half Plate Armor" }, false, scores, null))
        assertEquals(18 + 2, armorClass(ARMOR.first { it.name == "Plate Armor" }, true, scores, null))
    }

    @Test
    fun slotTables() {
        val paladin = classInfo("Paladin")
        // 2014 half casters have no slots at 1st
        assertEquals(emptyList(), slotsFor(paladin, 1))
        assertEquals(listOf(2), slotsFor(paladin, 2))
        assertEquals(listOf(3), slotsFor(paladin, 3))
        assertEquals(listOf(4, 2), slotsFor(paladin, 5))
        assertEquals(emptyList(), slotsFor(classInfo("Ranger"), 1))
        assertEquals(listOf(4, 3, 3, 3, 2), slotsFor(paladin, 20))
        val warlock = classInfo("Warlock")
        assertEquals(listOf(1), slotsFor(warlock, 1))
        assertEquals(listOf(0, 0, 2), slotsFor(warlock, 5))
        assertEquals(listOf(0, 0, 0, 0, 4), slotsFor(warlock, 17))
        assertEquals(emptyList(), slotsFor(classInfo("Rogue"), 5))
    }

    @Test
    fun pointBuy() {
        assertEquals(27, listOf(15, 15, 15, 8, 8, 8).sumOf { pointCost(it)!! })
        assertNull(pointCost(16))
    }

    @Test
    fun rolledScoresDropTheLowest() {
        repeat(50) {
            rollScores(Random(it)).forEach { dice ->
                assertEquals(dice.sortedDescending(), dice)
                assertEquals(dice.take(3).sum(), keptTotal(dice))
            }
        }
    }

    @Test
    fun racialIncreases() {
        fun bonus(race: String, cls: String = "Fighter") = Draft(race = race, className = cls).racialBonus
        assertEquals(Ability.entries.associateWith { 1 }, bonus("Human"))
        assertEquals(mapOf(Ability.CON to 2, Ability.WIS to 1), bonus("Dwarf"))
        assertEquals(mapOf(Ability.DEX to 2, Ability.INT to 1), bonus("Elf"))
        assertEquals(mapOf(Ability.DEX to 2, Ability.CHA to 1), bonus("Halfling"))
        assertEquals(mapOf(Ability.INT to 2, Ability.CON to 1), bonus("Gnome"))
        assertEquals(mapOf(Ability.STR to 2, Ability.CHA to 1), bonus("Dragonborn"))
        assertEquals(mapOf(Ability.STR to 2, Ability.CON to 1), bonus("Half-Orc"))
        assertEquals(mapOf(Ability.INT to 1, Ability.CHA to 2), bonus("Tiefling"))
        // Half-Elf: +2 CHA, and +1 to two others, the class's best by default
        assertEquals(mapOf(Ability.INT to 1, Ability.CON to 1, Ability.CHA to 2), bonus("Half-Elf", "Wizard"))
        val chosen = Draft(race = "Half-Elf", raceChoice = setOf(Ability.DEX, Ability.WIS))
        assertEquals(mapOf(Ability.DEX to 1, Ability.WIS to 1, Ability.CHA to 2), chosen.racialBonus)
        assertEquals("+2 CHA +1 DEX +1 WIS", bonusLabel(chosen.racialBonus))
        assertEquals("+1 to every score", bonusLabel(bonus("Human")))
        assertEquals("+2 CHA, +1 to 2 others", raceBonusLine(raceInfo("Half-Elf")!!))
        assertEquals("+2 CON +1 WIS", raceBonusLine(raceInfo("Dwarf")!!))
        // never above 20 from the race
        assertEquals(20, Draft(race = "Half-Orc", base = Ability.entries.associateWith { 19 }).scores[Ability.STR])
    }

    @Test
    fun racesTrainTheirSkillsAndLanguages() {
        assertEquals(setOf(Skill.Perception, Skill.Insight, Skill.Religion), Draft(race = "Elf").trained)
        assertEquals(setOf(Skill.Intimidation, Skill.Insight, Skill.Religion), Draft(race = "Half-Orc").trained)
        val halfElf = Draft(race = "Half-Elf")
        assertTrue("2 half-elf skills" in halfElf.missing, halfElf.missing.toString())
        // Acolyte's two, and the Half-Elf's one extra
        assertEquals(listOf("Common", "Elvish"), halfElf.knownLanguages)
        assertEquals(3, halfElf.languagesToPick)
        assertEquals(2, Draft(race = "Dwarf").languagesToPick)
        // Human's extra, High Elf's extra
        assertEquals(3, Draft(race = "Human").languagesToPick)
        assertEquals(3, Draft(race = "Elf").languagesToPick)
        assertEquals(listOf("Common", "Infernal"), Draft(race = "Tiefling").knownLanguages)
    }

    @Test
    fun aTypedBackgroundPicksItsOwn() {
        val d = Draft(background = "Soldier")
        assertTrue(d.backgroundInfo!!.custom)
        assertTrue("2 background skills" in d.missing, d.missing.toString())
        assertEquals(emptySet(), d.trained)
        assertEquals(2 + 1, d.languagesToPick)
        assertTrue("a background" in Draft(background = " ").missing)
    }

    @Test
    fun expertiseByThe2014Tables() {
        fun count(cls: String, level: Int) = Draft(className = cls, level = level).expertiseCount
        assertEquals(0, count("Bard", 2))
        assertEquals(2, count("Bard", 3))
        assertEquals(4, count("Bard", 10))
        assertEquals(2, count("Rogue", 1))
        assertEquals(4, count("Rogue", 6))
        assertEquals(0, count("Ranger", 20))
    }

    @Test
    fun theRaceTableMatchesTheSrd() {
        assertEquals(made.species.keys, RACES.map { it.name }.toSet())
        RACES.forEach { r ->
            val srd = made.species.getValue(r.name)
            assertEquals(srd.asi, r.asi.mapKeys { it.key.short }, r.name)
            assertEquals(srd.speed, r.speed, r.name)
            assertEquals(srd.asiChoose, r.asiChoose, r.name)
            assertEquals(srd.options, r.subraces.map { it.name }, r.name)
            r.subraces.forEach { sub -> assertEquals(srd.subAsi.getValue(sub.name), sub.asi.mapKeys { it.key.short }, sub.name) }
        }
    }

    private val rogue = Character(
        className = "Rogue",
        level = 3,
        scores = Ability.entries.associateWith { 10 } + (Ability.CON to 13),
        skills = mapOf(Skill.Stealth to Training.Proficient, Skill.Perception to Training.Proficient),
        maxHp = 20,
        hp = 12,
    )

    @Test
    fun levelPlanKnowsWhatComes() {
        val four = rogue.levelPlan()!!
        assertTrue(four.asi)
        assertEquals(0, four.expertise)
        val six = rogue.copy(level = 5).levelPlan()!!
        assertEquals(2, six.expertise)
        assertEquals(3, six.newProficiency)
        assertTrue(rogue.copy(level = 9).levelPlan()!!.asi)
        assertFalse(classInfo("Wizard")!!.let { rogue.copy(className = it.name, level = 9).levelPlan()!!.asi })
        // 19 is an ASI for every class in 2014
        CLASS_INFO.forEach { c -> assertTrue(rogue.copy(className = c.name, level = 18).levelPlan()!!.asi, c.name) }
        assertTrue(rogue.copy(className = "Fighter", level = 13).levelPlan()!!.asi)
        assertNull(rogue.copy(level = 20).levelPlan())
    }

    @Test
    fun levelUpAddsHpScoresAndExpertise() {
        val up = rogue.levelUp(hitRoll = 5, raise = mapOf(Ability.CON to 1), expertise = setOf(Skill.Stealth))
        assertEquals(4, up.level)
        assertEquals(14, up.score(Ability.CON))
        // 5 + CON +2, and +1 for each of the three earlier levels now CON's modifier is up
        assertEquals(20 + 7 + 3, up.maxHp)
        assertEquals(12 + 10, up.hp)
        assertEquals(Training.Expertise, up.training(Skill.Stealth))
    }

    @Test
    fun levelUpCapsAndKeepsSpentSlots() {
        val cleric = Character(
            className = "Cleric",
            level = 2,
            scores = Ability.entries.associateWith { 20 },
            slots = listOf(Slots(3, 2)) + List(8) { Slots() },
        )
        val up = cleric.levelUp(1, mapOf(Ability.WIS to 2), emptySet())
        assertEquals(20, up.score(Ability.WIS))
        assertEquals(Slots(4, 2), up.slots[0])
        assertEquals(Slots(2, 0), up.slots[1])
        // never less than one a level
        assertEquals(cleric.maxHp + 6, up.maxHp)
        // no Epic Boon in 2014: level 19's increase still stops at 20
        assertEquals(20, cleric.copy(level = 18).levelUp(1, mapOf(Ability.STR to 1), emptySet()).score(Ability.STR))
    }

    private val gear: Map<String, List<GearOption>> = Json.decodeFromString(
        """{
        "Fighter": [
          {"i": [["Chain Mail", 1, 55.0, true], ["Greatsword", 1, 6.0, true]], "gp": 4},
          {"i": [["Studded Leather Armor", 1, 13.0, true], ["Arrows", 20, 0.05, true], ["Quiver", 1, 1.0, true]], "gp": 11},
          {"i": [], "gp": 155}],
        "Acolyte": [
          {"i": [["Arrows", 20, 0.05, true], ["Gaming Set", 1, 0.0, false, [["Dice", 0], ["Playing Cards", 0]]], ["Quiver", 1, 1.0, true]], "gp": 14},
          {"i": [], "gp": 50}]
        }""",
    )

    @Test
    fun startingGearDressesAndFillsTheBag() {
        val a = Draft(name = "Hagar").dressed(gear)
        assertEquals("Chain Mail", a.armor)
        assertEquals(16, a.ac)
        val c = a.build(gear)
        assertEquals(listOf("Chain Mail", "Greatsword", "Arrows", "Gaming Set", "Quiver"), c.items.map { it.name })
        assertEquals(null, c.items.first { it.name == "Gaming Set" }.srdKind)
        assertEquals(mapOf(Coin.GP to 18), c.coins)
        assertEquals("Chain Mail, Greatsword, 4 GP", gear.getValue("Fighter")[0].label)
        assertEquals(listOf("Chain Mail, etc.", "Studded Leather Armor, etc.", "155 GP"), gearNames(gear.getValue("Fighter")))
        assertEquals(listOf("20 Arrows, etc.", "50 GP"), gearNames(gear.getValue("Acolyte")))
        assertEquals("2 Daggers, 10 Parchment, 2 Pouches", GearOption(
            listOf(GearItem("Dagger", 2, 1.0, true), GearItem("Parchment", 10, 0.0, true), GearItem("Pouch", 2, 1.0, true)), 0,
        ).label)
    }

    @Test
    fun startingGearChoicesBecomeWhatYouPick() {
        val d = Draft()
        val set = d.gearChoices(gear).single()
        assertEquals("Gaming Set", set.name)
        assertEquals(listOf("Dice", "Playing Cards"), set.choices.map { it.name })
        assertTrue("Gaming Set" in d.bag(gear).map { it.name })
        val picked = d.copy(gearPicks = mapOf("Gaming Set" to set.choices[0])).build(gear)
        assertEquals("equipment", picked.items.single { it.name == "Dice" }.srdKind)
        assertFalse(picked.items.any { it.name == "Gaming Set" })
        val typed = d.copy(gearPicks = mapOf("Gaming Set" to GearItem("Birdpipes", 1, 0.0, false))).build(gear)
        assertEquals(null, typed.items.single { it.name == "Birdpipes" }.srdKind)
    }

    @Test
    fun theShippedGearFileReads() {
        val shipped: Map<String, List<GearOption>> =
            Json.decodeFromString(java.io.File("src/main/assets/srd/starting-gear.json").readText())
        // SRD 5.1: every class, and its one background
        assertEquals((CLASS_INFO.map { it.name } + "Acolyte").toSet(), shipped.keys)
        assertEquals(listOf("Holy Symbol"), Draft(className = "Bard", background = "Acolyte").gearChoices(shipped).map { it.name })
        assertEquals(listOf("Musical Instrument", "Holy Symbol"), Draft(className = "Bard", background = "Acolyte", classGear = 1).gearChoices(shipped).map { it.name })
        // a Paladin Acolyte has two holy symbols to choose, one choice
        assertEquals(listOf("Martial Weapon", "Holy Symbol"), Draft(className = "Paladin").gearChoices(shipped).map { it.name })
        // every class's kit is armor it can wear: the Sorcerer's spear fix
        assertEquals("No armor", Draft(className = "Sorcerer").dressed(shipped).armor)
    }

    @Test
    fun startingGearMergesAndGoldBringsNothing() {
        val b = Draft(classGear = 1).dressed(gear)
        assertEquals("Studded Leather Armor", b.armor)
        val bag = b.bag(gear).associate { it.name to it.count }
        assertEquals(40, bag["Arrows"])
        assertEquals(2, bag["Quiver"])
        // gold only: nothing to wear, nothing in the bag
        val gold = Draft(classGear = 2, backgroundGear = 1).dressed(gear)
        assertEquals("No armor", gold.armor)
        assertFalse(gold.shield)
        assertTrue(gold.bag(gear).isEmpty())
        assertEquals(205, gold.gold(gear))
    }

    @Test
    fun acFollowsWhatYouWear() {
        val leather = Item(1, "Leather Armor", 1, 10.0, "equipment")
        val shield = Item(2, "Shield", 1, 6.0, "equipment")
        val c = Character(scores = Ability.entries.associateWith { 10 } + (Ability.DEX to 16), items = listOf(leather, shield))
        assertEquals(13, c.ac)
        val dressed = c.toggleWorn(leather).toggleWorn(shield)
        assertEquals(11 + 3 + 2, dressed.ac)
        assertTrue(dressed.isWorn(leather))
        assertEquals(13, dressed.toggleWorn(leather).toggleWorn(shield).ac)
        // a DEX increase at level up shows straight away
        assertEquals(17, dressed.copy(level = 3).levelUp(5, mapOf(Ability.DEX to 2), emptySet()).ac)
        assertFalse(c.wearable(Item(3, "Rope", 1, 5.0)))
    }

    @Test
    fun aTypedAcIsKept() {
        // AC 14 typed, DEX 17, no armor recorded: 13 from DEX, the other 1 becomes the bonus
        val old = Character(scores = Ability.entries.associateWith { 10 } + (Ability.DEX to 17), legacyAc = 14)
        val now = old.fromTypedAc()
        assertEquals(14, now.ac)
        assertEquals(1, now.acBonus)
        assertNull(now.legacyAc)
        assertEquals(now, now.fromTypedAc())
        // made by the builder before: chain mail and a shield in the bag, 18 typed
        val built = Character(
            scores = Ability.entries.associateWith { 10 },
            items = listOf(Item(-1, "Chain Mail", 1, 55.0), Item(-2, "Shield", 1, 6.0)),
            legacyAc = 18,
        ).fromTypedAc()
        assertEquals("Chain Mail", built.wearing)
        assertTrue(built.shield)
        assertEquals(0, built.acBonus)
    }

    private val made: Creation by lazy { Json.decodeFromString(java.io.File("src/main/assets/srd/creation.json").readText()) }

    @Test
    fun theClassTableMatchesTheSrd() {
        CLASS_INFO.forEach { c ->
            val srd = made.classes.getValue(c.name)
            assertEquals(srd.hitDie, c.hitDie, c.name)
            assertEquals(srd.saves.toSet(), c.saves.map { it.short }.toSet(), c.name)
            assertEquals(srd.skills.toSet(), c.skillChoices.map { it.label }.toSet(), c.name)
            assertEquals(srd.skillCount, c.skillCount, c.name)
        }
    }

    @Test
    fun aHumanAcolyteFighterIsBuiltWhole() {
        val base = Draft(
            name = "Hagar", className = "Fighter", race = "Human",
            picks = mapOf("class" to setOf(Skill.Acrobatics, Skill.Perception)),
        )
        val missing = Building(base, made).missing
        assertEquals(listOf("a fighting style", "3 languages"), missing)

        val done = Building(base.copy(fightingStyle = "Defense", languages = setOf("Dwarvish", "Elvish", "Orc")), made)
        assertEquals(emptyList(), done.missing)
        val c = done.build(emptyMap())
        // no origin feat, no Versatile: just the fighting style
        assertEquals(listOf("Defense"), c.feats.map { it.name })
        assertEquals(listOf("Common", "Dwarvish", "Elvish", "Orc"), c.languages)
        assertTrue("Martial Weapons" in c.training)
        assertEquals(setOf(Skill.Acrobatics, Skill.Perception, Skill.Insight, Skill.Religion), c.skills.keys)
        assertEquals("Human", c.race)
        assertEquals("", c.subrace)
        assertEquals("", c.subclass)
        // Defense: +1 only in armor
        assertEquals(c.ac, c.copy(feats = emptyList()).ac)
        assertEquals(c.copy(wearing = "Chain Mail").ac, c.copy(wearing = "Chain Mail", feats = emptyList()).ac + 1)
        // the Paladin's styles are its own, and come at 2nd
        assertFalse(Building(Draft(className = "Paladin"), made).needsFightingStyle)
        val paladin = Building(Draft(className = "Paladin", level = 2), made)
        assertTrue(paladin.needsFightingStyle)
        assertFalse("Archery" in paladin.fightingStyles)
    }

    @Test
    fun casterCounts() {
        // Human Wizard: INT 16; three cantrips and a spellbook of six
        val wizard = Building(Draft(className = "Wizard"), made)
        assertEquals(3, wizard.cantripCount)
        assertTrue(wizard.spellbook)
        assertEquals(6, wizard.preparedCount)
        assertEquals(6 + 2 * 4, Building(Draft(className = "Wizard", level = 5), made).preparedCount)
        // Cleric: WIS +3 and level 1
        assertEquals(4, Building(Draft(className = "Cleric"), made).preparedCount)
        assertEquals(3 + 5, Building(Draft(className = "Cleric", level = 5), made).preparedCount)
        // Paladin: nothing at 1st; then CHA +2 and half the level, at least one
        assertEquals(0, Building(Draft(className = "Paladin"), made).preparedCount)
        assertEquals(2 + 1, Building(Draft(className = "Paladin", level = 2), made).preparedCount)
        assertEquals(1, spellsReady(classInfo("Paladin"), 2, -3, 0))
        // known casters go by the table
        assertEquals(4, Building(Draft(className = "Bard"), made).preparedCount)
        assertEquals(0, Building(Draft(className = "Ranger"), made).preparedCount)
        assertEquals(2, Building(Draft(className = "Ranger", level = 2), made).preparedCount)
        assertTrue("4 spells" in Building(Draft(className = "Bard"), made).missing)
    }

    @Test
    fun subclassesComeAtTheirOwnLevel() {
        assertEquals("Life Domain", Building(Draft(className = "Cleric"), made).subclass)
        assertEquals("Draconic Bloodline", Building(Draft(className = "Sorcerer"), made).subclass)
        assertEquals("The Fiend", Building(Draft(className = "Warlock"), made).subclass)
        assertNull(Building(Draft(className = "Wizard"), made).subclass)
        assertEquals("School of Evocation", Building(Draft(className = "Wizard", level = 2), made).subclass)
        assertEquals("Circle of the Land", Building(Draft(className = "Druid", level = 2), made).subclass)
        assertNull(Building(Draft(className = "Fighter", level = 2), made).subclass)
        assertEquals("Champion", Building(Draft(className = "Fighter", level = 3), made).subclass)
        assertEquals("Mine", Building(Draft(className = "Cleric", subclass = "Mine"), made).subclass)
    }

    @Test
    fun raceSpells() {
        val elf = Building(Draft(name = "Ael", className = "Fighter", race = "Elf"), made)
        assertTrue("a High Elf cantrip" in elf.missing, elf.missing.toString())
        assertEquals("Wizard", elf.raceCantripFrom)
        val built = Building(elf.draft.copy(raceCantrip = "Light"), made).build(emptyMap())
        assertEquals(listOf("Light"), built.spells)
        assertEquals("High Elf", built.subrace)
        assertTrue("Longsword" in built.training)
        // Tiefling: Thaumaturgy, no choice
        val tiefling = Building(Draft(race = "Tiefling"), made)
        assertTrue(tiefling.missing.none { "cantrip" in it })
        assertEquals(listOf("Thaumaturgy"), tiefling.build(emptyMap()).spells)
    }

    @Test
    fun armorStealthDisadvantageMatchesTheSrd() {
        val srd: List<kotlinx.serialization.json.JsonObject> = Json.decodeFromString(java.io.File("src/main/assets/srd/equipment.json").readText())
        val marked = srd.filter { "Disadvantage on Stealth" in it["b"].toString() }
            .map { it["n"].toString().trim('"') }.toSet()
        assertEquals(marked, ARMOR.filter { it.stealthDisadvantage }.map { it.name }.toSet())
        assertTrue("Chain Mail" in marked)
    }

    @Test
    fun wornArmorImposesStealthDisadvantage() {
        val mail = Item(1, "Chain Mail")
        val c = Character(items = listOf(mail, Item(2, "Leather Armor")))
        assertTrue(c.stealthDisadvantageFrom.isEmpty())
        assertEquals(listOf("Chain Mail"), c.copy(wearing = "Chain Mail").stealthDisadvantageFrom)
        assertTrue(c.copy(wearing = "Leather Armor").stealthDisadvantageFrom.isEmpty())
        // worn by name with nothing in the bag still goes by the SRD
        assertEquals(listOf("Plate Armor"), Character(wearing = "Plate Armor").stealthDisadvantageFrom)
    }

    @Test
    fun anItemCanSetOrClearStealthDisadvantage() {
        val quiet = Item(1, "Chain Mail", stealthDisadvantage = false)
        assertTrue(Character(items = listOf(quiet), wearing = "Chain Mail").stealthDisadvantageFrom.isEmpty())
        val leather = Item(2, "Leather Armor", stealthDisadvantage = true)
        assertTrue(Character(items = listOf(leather)).stealthDisadvantageFrom.isEmpty())
        assertEquals(listOf("Leather Armor"), Character(items = listOf(leather), wearing = "Leather Armor").stealthDisadvantageFrom)
        // something that can't be worn counts while it's carried
        val bells = Item(3, "Cloak of Bells", stealthDisadvantage = true)
        assertEquals(listOf("Cloak of Bells"), Character(items = listOf(bells)).stealthDisadvantageFrom)
        assertTrue(Character(items = listOf(bells.copy(qty = 0))).stealthDisadvantageFrom.isEmpty())
        assertTrue(Character(items = listOf(Item(4, "Rope"))).stealthDisadvantageFrom.isEmpty())
    }

    @Test
    fun advantageAndDisadvantageCancel() {
        assertEquals(Edge.None, combinedEdge(listOf(Edge.Advantage, Edge.Disadvantage)))
        assertEquals(Edge.None, combinedEdge(listOf(Edge.Advantage, Edge.Advantage, Edge.Disadvantage)))
        assertEquals(Edge.Disadvantage, combinedEdge(listOf(Edge.None, Edge.Disadvantage, Edge.Disadvantage)))
        assertEquals(Edge.Advantage, combinedEdge(listOf(Edge.Advantage)))
        assertEquals(Edge.None, combinedEdge(emptyList()))
    }

    @Test
    fun savesFromBeforeStealthDisadvantageStillLoad() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"characters":[{"name":"Will","wearing":"Chain Mail","items":[""" +
            """{"id":1,"name":"Chain Mail","qty":1,"weight":55.0,"srdKind":"equipment"},{"id":2,"name":"Rope","qty":1}]}],"active":0}"""
        val s = json.decodeFromString<SaveFile>(old)
        val c = s.characters.single()
        assertTrue(c.items.all { it.stealthDisadvantage == null })
        assertEquals(listOf("Chain Mail"), c.stealthDisadvantageFrom)
        // and round-trips with the new field
        assertEquals(s, json.decodeFromString<SaveFile>(json.encodeToString(SaveFile.serializer(), s)))
    }

    @Test
    fun lastRollIsThePlayingCharacters() {
        fun r(by: String?, total: Int) = LoggedRoll("Stealth", "d20", "8", total, by = by)
        val s = SaveFile(
            characters = listOf(Character(name = "Wren"), Character(name = "Hagar")),
            active = 1,
            log = listOf(r("Wren", 8), r(null, 3)),
        )
        // Wren's Stealth 8 doesn't show as Hagar's, and an old roll with no roller isn't anyone's
        assertNull(s.lastRoll)
        assertEquals(8, s.copy(active = 0).lastRoll?.total)
        assertEquals(15, s.copy(log = listOf(r("Hagar", 15)) + s.log).lastRoll?.total)
        // rolls from before this was kept still load
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"characters":[{"name":"Wren"}],"log":[{"label":"Stealth","expr":"d20","detail":"8","total":8}]}"""
        val loaded = json.decodeFromString<SaveFile>(old)
        assertNull(loaded.log.single().by)
        assertNull(loaded.lastRoll)
    }

    @Test
    fun oldSavesBecomeACharacterList() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"character":{"name":"Wren","level":3},"log":[],"nextItemId":4}"""
        val s = json.decodeFromString<SaveFile>(old)
        assertEquals("Wren", s.single?.name)
        assertTrue(s.characters.isEmpty())
        val two = SaveFile(characters = listOf(Character(name = "A"), Character(name = "B")), active = 1)
        assertEquals("B", two.character.name)
        val edited = two.withCharacter { it.copy(hp = 1) }
        assertEquals(listOf(10, 1), edited.characters.map { it.hp })
    }

    @Test
    fun typedInScoresAndHpReplaceTheRules() {
        val typed = mapOf(Ability.STR to 8, Ability.DEX to 18, Ability.CON to 14, Ability.INT to 22, Ability.WIS to 1, Ability.CHA to 30)
        val d = Draft(className = "Wizard", race = "Half-Orc", manualScores = typed, manualHp = 27)
        // no racial increase, no cap at 20
        assertEquals(typed, d.scores)
        assertEquals(-1, d.mod(Ability.STR))
        assertEquals(4, d.mod(Ability.DEX))
        assertEquals(6, d.mod(Ability.INT))
        assertEquals(-5, d.mod(Ability.WIS))
        assertEquals(10, d.mod(Ability.CHA))
        assertEquals(27, d.maxHp)
        val c = d.copy(name = "Vex", picks = mapOf("class" to setOf(Skill.History, Skill.Medicine))).build()
        assertEquals(typed, c.scores)
        assertEquals(27, c.maxHp)
        assertEquals(27, c.hp)
        assertEquals(4, c.mod(Ability.DEX))
    }

    @Test
    fun typedInHpAloneKeepsWorkedOutScores() {
        val d = Draft(manualHp = 40)
        assertEquals(Draft().scores, d.scores)
        assertEquals(40, d.maxHp)
    }

    @Test
    fun badTypedInValuesBlockCreation() {
        assertTrue(validScore(1) && validScore(30))
        assertFalse(validScore(0) || validScore(31))
        assertTrue(validHp(1))
        assertFalse(validHp(0))
        val bad = Draft(manualScores = Ability.entries.associateWith { 10 } + (Ability.STR to 31), manualHp = 0)
        assertTrue("scores of 1 to 30" in bad.missing, bad.missing.toString())
        assertTrue("HP of 1 to 999" in bad.missing, bad.missing.toString())
        assertTrue("scores of 1 to 30" in Draft(manualScores = mapOf(Ability.STR to 10)).missing)
        assertFalse(Draft(manualScores = Ability.entries.associateWith { 12 }, manualHp = 1).missing.any { "scores" in it || "HP" in it })
    }

    @Test
    fun hpBoundsMatchTheSheetEditor() {
        assertTrue(validHp(999))
        assertFalse(validHp(1000))
        assertTrue("HP of 1 to 999" in Draft(manualHp = 1000).missing)
        assertFalse(Draft(manualHp = 999).missing.any { "HP" in it })
    }

    @Test
    fun typedInHpAloneLetsScoresFollowTheClass() {
        val d = Draft(manualHp = 40).copy(className = "Wizard")
        assertEquals(Draft(className = "Wizard").scores, d.scores)
        assertEquals(40, d.maxHp)
    }

    @Test
    fun typedInScoresAloneLetHpFollowTypedCon() {
        val typed = Ability.entries.associateWith { 10 } + (Ability.CON to 16)
        val d = Draft(level = 3, manualScores = typed)
        val fighter = d.cls!!
        assertEquals(fighter.hitDie + 3 + 2 * (fighter.averageHit + 3), d.maxHp)
        // and a later level change still moves it
        assertEquals(fighter.hitDie + 3 + 4 * (fighter.averageHit + 3), d.copy(level = 5).maxHp)
    }

    @Test
    fun pickingABaseClearsTypedScoresAndHp() {
        val d = Draft(manualScores = Ability.entries.associateWith { 18 }, manualHp = 50)
        val base = mapOf(Ability.STR to 15, Ability.DEX to 14, Ability.CON to 13, Ability.INT to 12, Ability.WIS to 10, Ability.CHA to 8)
        val back = d.withBase(base, "standard array")
        assertNull(back.manualScores)
        assertNull(back.manualHp)
        assertEquals("standard array", back.baseMethod)
        assertEquals(Draft(base = base).scores, back.scores)
        assertEquals(Draft(base = base).maxHp, back.maxHp)
    }

    @Test
    fun levelUpOfATypedCharacterUsesTypedCon() {
        val typed = Ability.entries.associateWith { 10 } + (Ability.CON to 21)
        val c = Draft(name = "Vex", level = 3, manualScores = typed, manualHp = 30).build()
        assertEquals(30, c.maxHp)
        val up = c.levelUp(hitRoll = 6, raise = mapOf(Ability.CON to 1), expertise = emptySet())
        // CON over the cap isn't raised, and isn't lowered to 20 either
        assertEquals(21, up.score(Ability.CON))
        assertEquals(30 + 6 + 5, up.maxHp)
        assertEquals(4, up.level)
    }
}
