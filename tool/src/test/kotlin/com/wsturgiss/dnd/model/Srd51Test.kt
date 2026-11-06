package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shipped rules data is the SRD 5.1 (2014), with nothing of the SRD 5.2 (2024) left in it. */
class Srd51Test {

    private val json = Json { ignoreUnknownKeys = true }
    private fun names(file: String): Set<String> =
        json.decodeFromString<List<JsonObject>>(java.io.File("src/main/assets/srd/$file.json").readText())
            .map { it.getValue("n").jsonPrimitive.content }.toSet()
    private val made: Creation = json.decodeFromString(java.io.File("src/main/assets/srd/creation.json").readText())

    @Test
    fun racesAreThe2014Ones() {
        assertEquals(
            setOf("Dwarf", "Elf", "Halfling", "Human", "Dragonborn", "Gnome", "Half-Elf", "Half-Orc", "Tiefling"),
            made.species.keys,
        )
        assertEquals(listOf("Hill Dwarf"), made.species.getValue("Dwarf").options)
        assertEquals(mapOf("CON" to 2), made.species.getValue("Dwarf").asi)
        assertEquals(25, made.species.getValue("Dwarf").speed)
        assertEquals(Ability.entries.associate { it.short to 1 }, made.species.getValue("Human").asi)
        assertEquals(2, made.species.getValue("Half-Elf").asiChoose)
        assertTrue(names("races").containsAll(setOf("High Elf", "Lightfoot Halfling", "Rock Gnome")))
        // 2024 species and lineages are gone
        assertTrue(names("races").none { it in setOf("Goliath", "Orc") || it.contains("Lineage") || it.contains("Legacy") })
    }

    @Test
    fun backgroundsAndFeatsAreTheSrd51s() {
        assertEquals(setOf("Acolyte"), made.backgrounds.keys)
        val acolyte = made.backgrounds.getValue("Acolyte")
        assertEquals(null, acolyte.feat)
        assertEquals(listOf("Insight", "Religion"), acolyte.skills)
        assertEquals(2, acolyte.languages)
        assertEquals("Shelter of the Faithful", acolyte.feature)
        assertEquals(listOf("Grappler"), made.feats["general"])
        assertTrue(made.feats["origin"].isNullOrEmpty())
        assertTrue(names("feats").none { it in setOf("Alert", "Magic Initiate", "Savage Attacker", "Skilled", "Lucky") })
    }

    @Test
    fun classesHaveTheirSrd51SubclassAndLevels() {
        val sub = made.classes.mapValues { it.value.subclass }
        assertEquals("Path of the Berserker", sub["Barbarian"])
        assertEquals("Draconic Bloodline", sub["Sorcerer"])
        assertEquals("Way of the Open Hand", sub["Monk"])
        assertEquals("Oath of Devotion", sub["Paladin"])
        assertEquals("The Fiend", sub["Warlock"])
        assertEquals("Circle of the Land", sub["Druid"])
        val at = made.classes.mapValues { it.value.subclassLevel }
        assertEquals(1, at["Cleric"]); assertEquals(1, at["Sorcerer"]); assertEquals(1, at["Warlock"])
        assertEquals(2, at["Druid"]); assertEquals(2, at["Wizard"]); assertEquals(3, at["Fighter"])
        // spells known for the known casters, 0 for those who prepare
        assertEquals(4, made.classes.getValue("Bard").levels[0].prepared)
        assertEquals(0, made.classes.getValue("Wizard").levels[0].prepared)
        assertEquals(3, made.classes.getValue("Wizard").levels[0].cantrips)
        // Ki, not Focus; no Weapon Mastery
        val features = names("features")
        assertTrue("Ki" in features)
        assertTrue(features.none { it.startsWith("Monk's Focus") || it.startsWith("Weapon Mastery") || it == "Dragon Sorcery" })
        assertEquals(setOf("Archery", "Defense", "Dueling", "Great Weapon Fighting", "Protection", "Two-Weapon Fighting"),
            made.classes.getValue("Fighter").styles.toSet())
        assertEquals(setOf("Defense", "Dueling", "Great Weapon Fighting", "Protection"), made.classes.getValue("Paladin").styles.toSet())
    }

    @Test
    fun lookupsAreTheSrd51s() {
        assertEquals(319, names("spells").size)
        assertEquals(334, names("monsters").size)
        assertTrue("Acid Arrow" in names("spells"))
        assertTrue("Arcane Hand" in names("spells")) // the SRD 5.1 name; the SRD 5.2 has none by that name
        assertTrue(names("rules").none { it == "Weapon mastery" || it in setOf("Cleave", "Graze", "Nick", "Push", "Sap", "Slow", "Topple", "Vex") })
        assertTrue("Half Plate Armor" in names("equipment"))
    }

    @Test
    fun spellsWith5eBitsTextWrongReadAsThePdf() {
        val spells = json.decodeFromString<List<JsonObject>>(java.io.File("src/main/assets/srd/spells.json").readText())
            .associate { it.getValue("n").jsonPrimitive.content to it.getValue("b").jsonPrimitive.content }
        assertTrue("This spell has no effect on undead." in spells.getValue("Hold Monster"))
        assertTrue("spell slot of 6th level or higher" in spells.getValue("Hold Monster"))
        assertTrue("worth at least 10 gp" in spells.getValue("Magic Mouth"))
        assertTrue("Thin and wispy flames wreathe your body" in spells.getValue("Fire Shield"))
        assertTrue("you can see into the Ethereal Plane" in spells.getValue("See Invisibility"))
        assertTrue("normal mode of respiration" in spells.getValue("Water Breathing"))
        assertTrue("club or quarterstaff you are holding" in spells.getValue("Shillelagh"))
        // the machine-translated 5e-bits wording is gone
        assertTrue(spells.values.none { "level 6 or higher location" in it || "10 inches" in it || "heat shield" in it })
    }

    @Test
    fun a2024SaveGetsThe2014ArmorName() {
        val old = Character(wearing = "Half-Plate Armor", items = listOf(Item(1, "Half-Plate Armor", weight = 40.0)))
        val now = old.to2014()
        assertEquals("Half Plate Armor", now.wearing)
        assertEquals("Half Plate Armor", now.items.single().name)
        assertEquals(15 + 2, now.copy(scores = Ability.entries.associateWith { 14 }).ac)
        assertEquals(now, now.to2014())
    }

    @Test
    fun a2024SpeciesBecomesA2014Race() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun load(species: String, lineage: String, notes: String = "") = json.decodeFromString<SaveFile>(
            """{"characters":[{"name":"Old","species":"$species","lineage":"$lineage","notes":"$notes"}]}""",
        ).characters.single().to2014()

        // a lineage that names a 2014 subrace becomes it
        val elf = load("Elf", "Elven Lineage: High Elf")
        assertEquals("Elf", elf.race)
        assertEquals("High Elf", elf.subrace)
        assertEquals("", elf.notes)
        assertEquals(elf, elf.to2014())

        // one that doesn't goes to the notes, not away
        val drow = load("Elf", "Elven Lineage: Drow", "Backstory.")
        assertEquals("", drow.subrace)
        assertEquals("Backstory.\n\n2024 lineage: Elven Lineage: Drow", drow.notes)
        assertEquals(drow, drow.to2014())

        // no SRD 5.1 race: the name stays as typed
        val goliath = load("Goliath", "Giant Ancestry: Stone's Endurance")
        assertEquals("Goliath", goliath.race)
        assertEquals("", goliath.subrace)
        assertTrue("Stone's Endurance" in goliath.notes)
        assertEquals("Orc", load("Orc", "").race)

        // saved again, it's race and subrace
        val out = json.encodeToString(Character.serializer(), elf)
        assertTrue("\"race\":\"Elf\"" in out && "\"subrace\":\"High Elf\"" in out, out)
        assertTrue("species" !in out && "lineage" !in out)
    }
}
