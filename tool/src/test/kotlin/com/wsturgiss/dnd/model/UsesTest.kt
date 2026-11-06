package com.wsturgiss.dnd.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Limited uses and rests, by the 2014 rules (SRD 5.1). */
class UsesTest {

    private fun Character.use(name: String) = uses.first { it.name == name }
    private fun Character.max(name: String) = use(name).max
    private fun Character.leftOf(name: String) = left((uses + hitDice).first { it.name == name })
    private fun withCha(cha: Int) = Ability.entries.associateWith { 10 } + (Ability.CHA to cha)
    private fun Character.spendAll() = uses.fold(this) { c, u -> c.spend(u.name, u.max) }

    @Test
    fun fighterSecondWindIsOneAndComesBackOnAShortRest() {
        val f1 = Character(className = "Fighter", level = 1)
        assertEquals(listOf("Second Wind"), f1.uses.map { it.name })
        for (l in listOf(1, 4, 10, 20)) assertEquals(1, f1.copy(level = l).max("Second Wind"))
        assertEquals(Recovery.Short, f1.use("Second Wind").recovery)
        assertEquals(1, f1.spend("Second Wind").shortRest().leftOf("Second Wind"))

        val f17 = f1.copy(level = 17)
        assertEquals(listOf("Second Wind", "Action Surge", "Indomitable"), f17.uses.map { it.name })
        assertEquals(1, f1.copy(level = 2).max("Action Surge"))
        assertEquals(2, f17.max("Action Surge"))
        assertEquals(Recovery.Short, f17.use("Action Surge").recovery)
        assertEquals(1, f1.copy(level = 9).max("Indomitable"))
        assertEquals(2, f1.copy(level = 13).max("Indomitable"))
        assertEquals(3, f17.max("Indomitable"))
        assertEquals(Recovery.Long, f17.use("Indomitable").recovery)
    }

    @Test
    fun battleMasterSuperiorityDice() {
        val bm = Character(className = "Fighter", level = 3, subclass = "Battle Master")
        assertEquals(4, bm.max("Superiority Dice"))
        assertEquals(4, bm.copy(level = 6).max("Superiority Dice"))
        assertEquals(5, bm.copy(level = 7).max("Superiority Dice"))
        assertEquals(6, bm.copy(level = 15).max("Superiority Dice"))
        assertEquals(Recovery.Short, bm.use("Superiority Dice").recovery)
        assertEquals(4, bm.spend("Superiority Dice", 4).shortRest().leftOf("Superiority Dice"))
        // only the Battle Master, and not before 3rd level
        assertTrue(bm.copy(subclass = "Champion").uses.none { it.name == "Superiority Dice" })
        assertTrue(bm.copy(level = 2).uses.none { it.name == "Superiority Dice" })
    }

    @Test
    fun rageComesBackOnlyOnALongRestAndIsUnlimitedAt20() {
        val b = Character(className = "Barbarian", level = 1)
        assertEquals(listOf(2, 3, 4, 5, 6), listOf(1, 3, 6, 12, 17).map { b.copy(level = it).max("Rage") })
        assertEquals(Recovery.Long, b.use("Rage").recovery)
        assertEquals(0, b.spend("Rage", 2).shortRest().leftOf("Rage"))
        assertEquals(2, b.spend("Rage", 2).longRest().leftOf("Rage"))
        val b20 = b.copy(level = 20)
        assertTrue(b20.use("Rage").unlimited)
        assertEquals(b20, b20.spend("Rage"))
    }

    @Test
    fun clericChannelDivinityIsWholeOnAShortRest() {
        val c = Character(className = "Cleric", level = 1)
        assertTrue(c.uses.isEmpty())
        assertEquals(1, c.copy(level = 2).max("Channel Divinity"))
        val c6 = c.copy(level = 6)
        assertEquals(2, c6.max("Channel Divinity"))
        assertEquals(3, c.copy(level = 18).max("Channel Divinity"))
        assertEquals(2, c6.spend("Channel Divinity", 2).shortRest().leftOf("Channel Divinity"))
    }

    @Test
    fun wildShapeStaysTwo() {
        val d = Character(className = "Druid", level = 2)
        for (l in listOf(2, 6, 17, 19)) assertEquals(2, d.copy(level = l).max("Wild Shape"))
        assertEquals(2, d.copy(level = 6).spend("Wild Shape", 2).shortRest().leftOf("Wild Shape"))
        assertTrue(d.copy(level = 20).use("Wild Shape").unlimited)
    }

    @Test
    fun monkHasKiPoints() {
        val m = Character(className = "Monk", level = 7)
        assertEquals(listOf("Ki Points"), m.uses.map { it.name })
        assertEquals(7, m.max("Ki Points"))
        assertEquals(7, m.spend("Ki Points", 7).shortRest().leftOf("Ki Points"))
        assertTrue(m.copy(level = 1).uses.isEmpty())
    }

    @Test
    fun paladinPools() {
        val p = Character(className = "Paladin", level = 7, scores = withCha(16))
        assertEquals(listOf("Divine Sense", "Lay On Hands", "Channel Divinity"), p.uses.map { it.name })
        assertEquals(4, p.max("Divine Sense"))
        assertEquals(Recovery.Long, p.use("Divine Sense").recovery)
        assertEquals(35, p.max("Lay On Hands"))
        assertTrue(p.use("Lay On Hands").pool)
        assertEquals(Recovery.Long, p.use("Lay On Hands").recovery)
        assertEquals(1, p.copy(level = 11).max("Channel Divinity"))
        assertEquals(1, p.spend("Channel Divinity").shortRest().leftOf("Channel Divinity"))
        assertEquals(0, p.spend("Divine Sense", 4).shortRest().leftOf("Divine Sense"))
        assertTrue(p.copy(level = 13).uses.none { it.name == "Cleansing Touch" })
        assertEquals(3, p.copy(level = 14).max("Cleansing Touch"))
        assertEquals(1, p.copy(level = 14, scores = withCha(8)).max("Cleansing Touch"))
        // 1 + CHA: a Charisma of 8 leaves none
        assertTrue(p.copy(scores = withCha(8)).uses.none { it.name == "Divine Sense" })
    }

    @Test
    fun bardicInspirationFollowsCharismaAndFont() {
        val bard = Character(className = "Bard", level = 1, scores = withCha(16))
        assertEquals(3, bard.max("Bardic Inspiration"))
        assertEquals(Recovery.Long, bard.uses.first().recovery)
        assertEquals(Recovery.Short, bard.copy(level = 5).uses.first().recovery)
        assertEquals(1, bard.copy(scores = withCha(8)).max("Bardic Inspiration"))
    }

    @Test
    fun otherClasses() {
        assertTrue(Character(className = "Rogue", level = 19).uses.isEmpty())
        assertEquals(Recovery.Short, Character(className = "Rogue", level = 20).use("Stroke of Luck").recovery)
        assertTrue(Character(className = "Sorcerer", level = 1).uses.isEmpty())
        val s = Character(className = "Sorcerer", level = 5)
        assertEquals(listOf("Sorcery Points"), s.uses.map { it.name })
        assertEquals(5, s.max("Sorcery Points"))
        assertEquals(0, s.spend("Sorcery Points", 5).shortRest().leftOf("Sorcery Points"))
        assertTrue(Character(className = "Homebrew", level = 5).uses.isEmpty())
    }

    @Test
    fun noLeftoversFrom2024() {
        val gone = setOf("Focus Points", "Uncanny Metabolism", "Favored Enemy", "Innate Sorcery", "Magical Cunning", "Arcane Recovery", "Natural Recovery")
        for (cls in listOf("Barbarian", "Bard", "Cleric", "Druid", "Fighter", "Monk", "Paladin", "Ranger", "Rogue", "Sorcerer", "Warlock", "Wizard")) {
            for (l in 1..20) {
                val names = Character(className = cls, level = l, subclass = "Battle Master").uses.map { it.name }
                assertTrue(names.none { it in gone }, "$cls $l: $names")
            }
        }
        assertEquals(listOf("Short", "Long", "Dawn", "Never"), Recovery.entries.map { it.name })
        assertTrue(Character(className = "Ranger", level = 20).uses.isEmpty())
        assertTrue(Character(className = "Warlock", level = 20).uses.isEmpty())
        assertTrue(Character(className = "Wizard", level = 20).uses.isEmpty())
    }

    @Test
    fun luckyFeatGivesThreeLuckPoints() {
        val c = Character(className = "Rogue", level = 4, feats = listOf(Feat("lucky")))
        assertEquals(3, c.max("Luck Points"))
        assertEquals(0, c.spend("Luck Points", 3).shortRest().leftOf("Luck Points"))
        assertEquals(3, c.spend("Luck Points", 3).longRest().leftOf("Luck Points"))
        assertTrue(Character(className = "Rogue", level = 4, feats = listOf(Feat("Alert"))).uses.isEmpty())
    }

    @Test
    fun spendingStaysInBounds() {
        val f = Character(className = "Fighter", level = 2)
        assertEquals(0, f.spend("Second Wind", 5).leftOf("Second Wind"))
        assertEquals(1, f.spend("Second Wind").spend("Second Wind", -3).leftOf("Second Wind"))
        assertEquals(f, f.spend("Rage"))
        assertEquals(1, f.spend(HIT_DICE).leftOf(HIT_DICE))
    }

    @Test
    fun hitDiceComeBackHalfOnALongRestAndNotOnAShortOne() {
        val f = Character(className = "Fighter", level = 9).spend(HIT_DICE, 9)
        assertEquals(0, f.shortRest().leftOf(HIT_DICE))
        assertEquals(4, f.longRest().leftOf(HIT_DICE)) // 9 / 2, rounded down
        assertEquals(8, f.longRest().longRest().leftOf(HIT_DICE))
        assertEquals(9, f.longRest().longRest().longRest().leftOf(HIT_DICE))
        // never more than were spent, and at least one at 1st level
        assertEquals(9, Character(className = "Fighter", level = 9).spend(HIT_DICE, 2).longRest().leftOf(HIT_DICE))
        assertEquals(1, Character(className = "Fighter", level = 1).spend(HIT_DICE).longRest().leftOf(HIT_DICE))
        assertEquals(1, hitDiceBackOnLongRest(3))
        assertEquals(10, hitDiceBackOnLongRest(20))
    }

    @Test
    fun aLongRestGivesBackRestUsesOnly() {
        val f = Character(
            className = "Fighter", level = 9,
            extraUses = listOf(Use("Wand of Magic Missiles", 7, Recovery.Dawn), Use("Healing potions", 3, Recovery.Never), Use("Boon", 2, Recovery.Long)),
        ).spendAll()
        val long = f.longRest()
        assertEquals(1, long.leftOf("Second Wind"))
        assertEquals(1, long.leftOf("Indomitable"))
        assertEquals(2, long.leftOf("Boon"))
        assertEquals(0, long.leftOf("Wand of Magic Missiles"))
        assertEquals(0, long.leftOf("Healing potions"))
        val dawn = long.dawn()
        assertEquals(7, dawn.leftOf("Wand of Magic Missiles"))
        assertEquals(0, dawn.leftOf("Healing potions"))
        assertEquals(0, f.dawn().leftOf("Boon"))
        assertEquals(0, f.shortRest().leftOf("Wand of Magic Missiles"))
    }

    @Test
    fun shortRestRefillsPactSlotsOnly() {
        val spentSlots = List(9) { if (it == 0) Slots(2, 2) else Slots() }
        assertEquals(0, Character(className = "Warlock", level = 2, slots = spentSlots).shortRest().slots[0].used)
        assertEquals(2, Character(className = "Wizard", level = 2, slots = spentSlots).shortRest().slots[0].used)
    }

    private fun spentSlots(vararg used: Int) = List(9) { i -> Slots(4, used.getOrElse(i) { 0 }) }

    @Test
    fun arcaneRecoveryOnceADayWithinBudget() {
        val w = Character(className = "Wizard", level = 5, slots = spentSlots(2, 2, 1))
        val r = slotRecovery(w)!!
        assertEquals("Arcane Recovery", r.name)
        assertEquals(3, r.budget) // half of 5, rounded up
        assertEquals(1, slotRecovery(w.copy(level = 1))!!.budget)
        assertTrue(w.canRecoverSlots)

        val after = w.recoverSlots(mapOf(1 to 1, 2 to 1))
        assertEquals(listOf(1, 1, 1), after.slots.take(3).map { it.used })
        assertFalse(after.canRecoverSlots)
        // once a day: a second short rest doesn't make it ready again, a long rest does
        assertEquals(after, after.recoverSlots(mapOf(1 to 1)))
        assertFalse(after.shortRest().canRecoverSlots)
        assertTrue(after.longRest().canRecoverSlots)

        // over budget, more than spent, or 6th level: nothing happens
        assertEquals(w, w.recoverSlots(mapOf(2 to 2)))
        assertEquals(w, w.recoverSlots(mapOf(3 to 2)))
        val high = Character(className = "Wizard", level = 20, slots = spentSlots(0, 0, 0, 0, 0, 1))
        assertEquals(high, high.recoverSlots(mapOf(6 to 1)))
        assertEquals(0, high.copy(slots = spentSlots(0, 0, 0, 0, 1)).recoverSlots(mapOf(5 to 1)).slots[4].used)
    }

    @Test
    fun naturalRecoveryIsTheLandDruids() {
        val d = Character(className = "Druid", level = 6, subclass = "Circle of the Land", slots = spentSlots(1, 1, 1))
        assertEquals(SlotRecovery("Natural Recovery", 3), slotRecovery(d))
        assertNull(slotRecovery(d.copy(subclass = "Circle of the Moon")))
        assertNull(slotRecovery(Character(className = "Cleric", level = 6)))
        assertEquals(listOf(1, 1, 0), d.recoverSlots(mapOf(3 to 1)).slots.take(3).map { it.used })
    }

    @Test
    fun eldritchMasterOncePerLongRest() {
        val w = Character(className = "Warlock", level = 20, slots = List(9) { if (it == 4) Slots(4, 4) else Slots() })
        assertFalse(w.copy(level = 19).canUseEldritchMaster)
        val used = w.eldritchMaster()
        assertEquals(0, used.slots[4].used)
        assertFalse(used.canUseEldritchMaster)
        assertTrue(used.longRest().canUseEldritchMaster)
    }

    @Test
    fun extraUsesWorkLikeTheClassOnes() {
        val c = Character(className = "Fighter", extraUses = listOf(Use("Wand charges", 7, Recovery.Long), Use("Second Wind", 9, Recovery.Long)))
        // a name the rules already have doesn't double it
        assertEquals(listOf("Second Wind", "Wand charges"), c.uses.map { it.name })
        assertEquals(1, c.max("Second Wind"))
        assertEquals(4, c.spend("Wand charges", 3).shortRest().leftOf("Wand charges"))
    }

    @Test
    fun oldSavesLoadAndNewOnesRoundTrip() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<Character>("""{"name":"Old","className":"Fighter"}""")
        assertEquals(emptyMap(), old.spent)
        val c = old.spend("Second Wind").copy(extraUses = listOf(Use("Luck", 3, Recovery.Dawn)))
        assertEquals(c, json.decodeFromString<Character>(json.encodeToString(Character.serializer(), c)))
    }
}
