package com.wsturgiss.dnd.model

import kotlinx.serialization.Serializable

/** What gives back a limited use. Rules are 2014 (SRD 5.1) for these, as Will plays them. */
@Serializable
enum class Recovery(val label: String, val short: String) {
    /** All back on a short or a long rest (Second Wind, Action Surge, Ki, Channel Divinity). */
    Short("short or long rest", "short"),

    /** Only a long rest gives it back (Rage, Indomitable, Sorcery Points, Lay On Hands). */
    Long("long rest", "long"),

    /** A magic item's charges: back at dawn, which isn't a rest. Only the Dawn row on Rest refills them. */
    Dawn("dawn", "dawn"),

    /** Used up for good: potions, scrolls, a necklace's beads. Only a hand edit gives them back. */
    Never("never, used up", "never"),
}

/** How a custom limited use works out its maximum: a fixed number, or scaled by the sheet. */
@Serializable
enum class UseScale(val label: String, val short: String) {
    Fixed("Fixed number", ""),
    Proficiency("Proficiency bonus", "PB"),
    DoubleProficiency("2× Proficiency bonus", "2×PB"),
    Str("STR modifier", "STR"),
    Dex("DEX modifier", "DEX"),
    Con("CON modifier", "CON"),
    IntMod("INT modifier", "INT"),
    Wis("WIS modifier", "WIS"),
    Cha("CHA modifier", "CHA"),
    Level("Character level", "lvl"),
}

/**
 * Something with a number of uses between rests. The rules' own are worked out from class, level,
 * subclass and feats ([ruleUses]); the ones a player adds for an item or anything else live on
 * [Character.extraUses]. What's spent is kept by [name] in [Character.spent], so it survives a
 * level up, an edit or a new maximum.
 */
@Serializable
data class Use(
    val name: String,
    val max: Int,
    val recovery: Recovery,
    /** A pool of points spent a few at a time, like Lay On Hands' hit points, rather than single uses. */
    val pool: Boolean = false,
    /** No limit at this level (Rage and Wild Shape at 20): shown, never spent. */
    val unlimited: Boolean = false,
    /** Scales [max] with the character when not [UseScale.Fixed]. */
    val scale: UseScale = UseScale.Fixed,
)

/** Resolves a scaled use against [c]'s current proficiency, ability modifiers and level. */
fun Use.resolved(c: Character): Use {
    val m = when (scale) {
        UseScale.Fixed -> max
        UseScale.Proficiency -> c.proficiency
        UseScale.DoubleProficiency -> c.proficiency * 2
        UseScale.Str -> maxOf(1, c.mod(Ability.STR))
        UseScale.Dex -> maxOf(1, c.mod(Ability.DEX))
        UseScale.Con -> maxOf(1, c.mod(Ability.CON))
        UseScale.IntMod -> maxOf(1, c.mod(Ability.INT))
        UseScale.Wis -> maxOf(1, c.mod(Ability.WIS))
        UseScale.Cha -> maxOf(1, c.mod(Ability.CHA))
        UseScale.Level -> c.level.coerceIn(1, 20)
    }
    return if (m == max) this else copy(max = m)
}

const val HIT_DICE = "Hit Dice"

/** Picks the value for [level] from a table of (from level, value), lowest level first. */
private fun byLevel(level: Int, vararg steps: Pair<Int, Int>): Int = steps.lastOrNull { level >= it.first }?.second ?: 0

private fun Character.subclassIs(vararg words: String) = words.any { subclass.contains(it, ignoreCase = true) }

/**
 * The limited uses the 2014 rules give this single-class character: the class's at its level,
 * Battle Master's superiority dice, and the Lucky feat's luck points. Arcane Recovery and Natural
 * Recovery aren't here; they're a once-a-day choice of slots on Rest ([slotRecovery]).
 */
fun ruleUses(c: Character): List<Use> {
    val l = c.level.coerceIn(1, 20)
    val cha = c.mod(Ability.CHA)
    return buildList {
        when (c.className) {
            "Barbarian" -> add(
                if (l >= 20) Use("Rage", 0, Recovery.Long, unlimited = true)
                else Use("Rage", byLevel(l, 1 to 2, 3 to 3, 6 to 4, 12 to 5, 17 to 6), Recovery.Long),
            )
            // Font of Inspiration, at 5, brings them back on a short rest too
            "Bard" -> add(Use("Bardic Inspiration", maxOf(1, cha), if (l >= 5) Recovery.Short else Recovery.Long))
            "Cleric" -> if (l >= 2) add(Use("Channel Divinity", byLevel(l, 2 to 1, 6 to 2, 18 to 3), Recovery.Short))
            "Druid" -> if (l >= 2) {
                // Archdruid, at 20: as often as you like
                add(if (l >= 20) Use("Wild Shape", 0, Recovery.Short, unlimited = true) else Use("Wild Shape", 2, Recovery.Short))
            }
            "Fighter" -> {
                add(Use("Second Wind", 1, Recovery.Short))
                if (l >= 2) add(Use("Action Surge", byLevel(l, 2 to 1, 17 to 2), Recovery.Short))
                if (l >= 3 && c.subclassIs("Battle Master")) add(Use("Superiority Dice", byLevel(l, 3 to 4, 7 to 5, 15 to 6), Recovery.Short))
                if (l >= 9) add(Use("Indomitable", byLevel(l, 9 to 1, 13 to 2, 17 to 3), Recovery.Long))
            }
            "Monk" -> if (l >= 2) add(Use("Ki Points", l, Recovery.Short))
            "Paladin" -> {
                if (1 + cha >= 1) add(Use("Divine Sense", 1 + cha, Recovery.Long))
                add(Use("Lay On Hands", 5 * l, Recovery.Long, pool = true))
                if (l >= 3) add(Use("Channel Divinity", 1, Recovery.Short))
                if (l >= 14) add(Use("Cleansing Touch", maxOf(1, cha), Recovery.Long))
            }
            "Rogue" -> if (l >= 20) add(Use("Stroke of Luck", 1, Recovery.Short))
            "Sorcerer" -> if (l >= 2) add(Use("Sorcery Points", l, Recovery.Long))
        }
        if (c.feats.any { it.name.trim().equals("Lucky", ignoreCase = true) }) add(Use("Luck Points", 3, Recovery.Long))
    }
}

/** Hit Dice: one per level, spent one at a time on a short rest; a long rest gives back half. */
fun hitDiceUse(level: Int): Use = Use(HIT_DICE, level.coerceIn(1, 20), Recovery.Long)

/** How many spent Hit Dice a long rest gives back: half the character's total, at least one. */
fun hitDiceBackOnLongRest(level: Int): Int = maxOf(1, level.coerceIn(1, 20) / 2)

/**
 * Arcane Recovery (Wizard) or Natural Recovery (Circle of the Land Druid, from 2nd level): once a
 * day, finishing a short rest, take back spent slots whose levels add up to [budget] or less, none
 * of 6th level or higher. Used is kept in [Character.spent] under [name] until a long rest.
 */
data class SlotRecovery(val name: String, val budget: Int)

const val HIGHEST_RECOVERABLE_SLOT = 5

fun slotRecovery(c: Character): SlotRecovery? {
    val l = c.level.coerceIn(1, 20)
    val half = (l + 1) / 2
    return when {
        c.className == "Wizard" -> SlotRecovery("Arcane Recovery", half)
        c.className == "Druid" && l >= 2 && c.subclassIs("Land") -> SlotRecovery("Natural Recovery", half)
        else -> null
    }
}

/** Eldritch Master, a 20th-level Warlock's: once per long rest, a minute's plea gets every Pact Magic slot back. */
const val ELDRITCH_MASTER = "Eldritch Master"
