package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val allEntries: List<Pair<Kind, Entry>> by lazy {
        Kind.entries.flatMap { kind ->
            val text = java.io.File("src/main/assets/srd/${kind.file}.json").readText()
            json.decodeFromString<List<Entry>>(text).map { kind to it }
        }
    }

    private fun namesFor(query: String, kinds: List<Kind> = Kind.entries): List<String> =
        searchEntries(allEntries.filter { it.first in kinds }, query).map { it.second.name }

    @Test
    fun everyQuickRuleAndSynonymTargetExistsInShippedSrd() {
        val byKind = allEntries.groupBy({ it.first }, { it.second.name }).mapValues { it.value.toSet() }
        QUICK_RULES.forEach { r ->
            assertTrue(r.entryName in byKind.getValue(r.kind), "Missing quick rule target: ${r.kind}/${r.entryName}")
        }
        SEARCH_SYNONYMS.forEach { (_, target) ->
            assertTrue(target.second in byKind.getValue(target.first), "Missing synonym target: ${target.first}/${target.second}")
        }
    }

    @Test
    fun possessivePrefixesFindSrdSpells() {
        val spells = listOf(Kind.Spells)
        assertEquals("Tiny Hut", namesFor("Leomund's Tiny Hut", spells).first())
        assertEquals("Hideous Laughter", namesFor("Tasha's Hideous Laughter", spells).first())
        assertEquals("Acid Arrow", namesFor("Melf's Acid Arrow", spells).first())
        assertEquals("Floating Disk", namesFor("Tenser's Floating Disk", spells).first())
        assertEquals("Black Tentacles", namesFor("Evard's Black Tentacles", spells).first())
        assertEquals("Resilient Sphere", namesFor("Otiluke's Resilient Sphere", spells).first())
        assertTrue("Arcanist's Magic Aura" in namesFor("magic aura", spells))
        assertEquals("Fire Bolt", namesFor("firebolt", spells).first())
    }

    @Test
    fun commonTabletopSynonymsFindRelevantRules() {
        assertTrue("Making an Attack" in namesFor("aoo"))
        assertTrue("Resting" in namesFor("short rest"))
        assertTrue("Damage and Healing" in namesFor("death save"))
        assertTrue("Casting a Spell" in namesFor("concentration"))
        assertTrue("Advantage and Disadvantage" in namesFor("adv"))
        assertTrue("Exhaustion" in namesFor("exhaustion"))
        assertTrue("Movement and Position" in namesFor("difficult terrain"))
    }

    @Test
    fun typoTolerantFuzzyMatchingCatchesMisspellings() {
        val spells = listOf(Kind.Spells)
        assertTrue("Fireball" in namesFor("firebal", spells))
        assertTrue("Shield" in namesFor("sheild", spells))
        assertTrue("Magic Missile" in namesFor("magic missle", spells))
        // genuinely missing non-SRD spell still returns empty so the 0-found helper triggers
        assertTrue(namesFor("Dissonant Whispers", spells).isEmpty())
    }

    @Test
    fun bookPointersCoverEveryKindAndAllKinds() {
        Kind.entries.forEach { k ->
            assertTrue(bookPointer(listOf(k)).isNotBlank(), k.name)
        }
        assertTrue("Ch. 11" in bookPointer(Kind.entries))
    }

    @Test
    fun everySrdRaceTraitExtractsCleanlyFromItsRaceEntry() {
        val made: Creation = json.decodeFromString(java.io.File("src/main/assets/srd/creation.json").readText())
        val races = allEntries.filter { it.first == Kind.Races }.associate { it.second.name to it.second }
        made.species.forEach { (raceName, data) ->
            val entry = races.getValue(raceName)
            data.traits.forEach { trait ->
                val text = entry.section(trait)
                assertTrue(!text.isNullOrBlank(), "Missing section $trait in $raceName")
                assertTrue(text.lines().none { it.startsWith("# ") }, "Section $trait in $raceName leaked next heading")
            }
        }
        assertTrue("frightened" in races.getValue("Halfling").section("Brave")!!)
        assertTrue("2d6" in races.getValue("Dragonborn").section("Breath Weapon")!!)
    }
}
