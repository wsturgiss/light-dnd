package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UsesTest {

    private fun Character.max(name: String) = uses.first { it.name == name }.max
    private fun Character.leftOf(name: String) = left((uses + hitDice).first { it.name == name })

    @Test
    fun fighterUsesGrowWithLevel() {
        val f1 = Character(className = "Fighter", level = 1)
        assertEquals(listOf("Second Wind"), f1.uses.map { it.name })
        assertEquals(2, f1.max("Second Wind"))
        val f17 = f1.copy(level = 17)
        assertEquals(listOf("Second Wind", "Action Surge", "Indomitable"), f17.uses.map { it.name })
        assertEquals(4, f17.max("Second Wind"))
        assertEquals(2, f17.max("Action Surge"))
        assertEquals(3, f17.max("Indomitable"))
    }

    @Test
    fun tablesByClass() {
        assertEquals(4, Character(className = "Barbarian", level = 6).max("Rage"))
        assertEquals(3, Character(className = "Cleric", level = 6).max("Channel Divinity"))
        assertEquals(7, Character(className = "Monk", level = 7).max("Focus Points"))
        assertEquals(35, Character(className = "Paladin", level = 7).max("Lay On Hands"))
        assertTrue(Character(className = "Paladin", level = 7).uses.first().pool)
        assertEquals(3, Character(className = "Ranger", level = 5).max("Favored Enemy"))
        assertEquals(emptyList(), Character(className = "Rogue", level = 19).uses)
        assertEquals(emptyList(), Character(className = "Homebrew", level = 5).uses)
    }

    @Test
    fun bardicInspirationFollowsCharismaAndFont() {
        val bard = Character(className = "Bard", level = 1, scores = Ability.entries.associateWith { 10 } + (Ability.CHA to 16))
        assertEquals(3, bard.max("Bardic Inspiration"))
        assertEquals(Recovery.Long, bard.uses.first().recovery)
        assertEquals(Recovery.Short, bard.copy(level = 5).uses.first().recovery)
        // never less than one
        assertEquals(1, bard.copy(scores = bard.scores + (Ability.CHA to 8)).max("Bardic Inspiration"))
    }

    @Test
    fun spendingStaysInBounds() {
        val f = Character(className = "Fighter", level = 2)
        assertEquals(0, f.spend("Second Wind", 5).leftOf("Second Wind"))
        assertEquals(2, f.spend("Second Wind").spend("Second Wind", -3).leftOf("Second Wind"))
        assertEquals(f, f.spend("Rage"))
        assertEquals(1, f.copy(level = 2).spend(HIT_DICE).leftOf(HIT_DICE))
    }

    @Test
    fun shortRestGivesBackWhatItShould() {
        val f = Character(className = "Fighter", level = 9)
            .spend("Second Wind", 3).spend("Action Surge").spend("Indomitable").spend(HIT_DICE, 4)
        val rested = f.shortRest()
        assertEquals(1, rested.leftOf("Second Wind"))
        assertEquals(1, rested.leftOf("Action Surge"))
        assertEquals(0, rested.leftOf("Indomitable"))
        assertEquals(5, rested.leftOf(HIT_DICE))
        val long = rested.longRest()
        assertEquals(3, long.leftOf("Second Wind"))
        assertEquals(1, long.leftOf("Indomitable"))
        assertEquals(9, long.leftOf(HIT_DICE))
    }

    @Test
    fun shortRestRefillsPactSlotsOnly() {
        val spentSlots = List(9) { if (it == 0) Slots(2, 2) else Slots() }
        assertEquals(0, Character(className = "Warlock", level = 2, slots = spentSlots).shortRest().slots[0].used)
        assertEquals(2, Character(className = "Wizard", level = 2, slots = spentSlots).shortRest().slots[0].used)
    }

    @Test
    fun extraUsesWorkLikeTheClassOnes() {
        val c = Character(className = "Fighter", extraUses = listOf(Use("Wand charges", 7, Recovery.Long), Use("Second Wind", 9, Recovery.Long)))
        // a name the class already has doesn't double it
        assertEquals(listOf("Second Wind", "Wand charges"), c.uses.map { it.name })
        assertEquals(2, c.max("Second Wind"))
        assertEquals(4, c.spend("Wand charges", 3).shortRest().leftOf("Wand charges"))
    }

    @Test
    fun oldSavesLoadAndNewOnesRoundTrip() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<Character>("""{"name":"Old","className":"Fighter"}""")
        assertEquals(emptyMap(), old.spent)
        val c = old.spend("Second Wind").copy(extraUses = listOf(Use("Luck", 3, Recovery.Long)))
        assertEquals(c, json.decodeFromString<Character>(json.encodeToString(Character.serializer(), c)))
    }
}
