package com.wsturgiss.dnd.model

import kotlinx.serialization.Serializable

/** What a rest gives back of a limited use. */
@Serializable
enum class Recovery(val label: String, val short: String) {
    /** All back on a Short or Long Rest (Action Surge, Focus Points). */
    Short("short rest", "short"),

    /** One back on a Short Rest, all on a Long Rest (Second Wind, Rage, Channel Divinity). */
    ShortOne("1 on short, all on long", "1 on short"),

    /** Only a Long Rest gives it back (Indomitable, Sorcery Points, Lay On Hands). */
    Long("long rest", "long"),
}

/**
 * Something with a number of uses between rests. The class's own are worked out from its level
 * ([classUses]); the ones a player adds for a feat, item or anything else live on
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
    /** The Look up feature that describes it; null when there isn't one. */
    val feature: String? = null,
)

const val HIT_DICE = "Hit Dice"

/** Picks the value for [level] from a table of (from level, value), lowest level first. */
private fun byLevel(level: Int, vararg steps: Pair<Int, Int>): Int = steps.lastOrNull { level >= it.first }?.second ?: 0

/** The limited uses SRD 5.2 gives a single-class character of [className] at [level]. */
fun classUses(className: String, level: Int, scores: Map<Ability, Int>): List<Use> {
    val l = level.coerceIn(1, 20)
    fun mod(a: Ability) = Math.floorDiv((scores[a] ?: 10) - 10, 2)
    return buildList {
        when (className) {
            "Barbarian" -> add(Use("Rage", byLevel(l, 1 to 2, 3 to 3, 6 to 4, 12 to 5, 17 to 6), Recovery.ShortOne, feature = "Rage"))
            "Bard" -> add(
                Use(
                    "Bardic Inspiration", maxOf(1, mod(Ability.CHA)),
                    // Font of Inspiration, at 5, brings them back on a short rest too
                    if (l >= 5) Recovery.Short else Recovery.Long, feature = "Bardic Inspiration",
                ),
            )
            "Cleric" -> if (l >= 2) add(Use("Channel Divinity", byLevel(l, 2 to 2, 6 to 3, 18 to 4), Recovery.ShortOne, feature = "Channel Divinity (Cleric)"))
            "Druid" -> if (l >= 2) add(Use("Wild Shape", byLevel(l, 2 to 2, 6 to 3, 17 to 4), Recovery.ShortOne, feature = "Wild Shape"))
            "Fighter" -> {
                add(Use("Second Wind", byLevel(l, 1 to 2, 4 to 3, 10 to 4), Recovery.ShortOne, feature = "Second Wind"))
                if (l >= 2) add(Use("Action Surge", byLevel(l, 2 to 1, 17 to 2), Recovery.Short, feature = "Action Surge"))
                if (l >= 9) add(Use("Indomitable", byLevel(l, 9 to 1, 13 to 2, 17 to 3), Recovery.Long, feature = "Indomitable"))
            }
            "Monk" -> if (l >= 2) {
                add(Use("Focus Points", l, Recovery.Short, feature = "Monk's Focus"))
                add(Use("Uncanny Metabolism", 1, Recovery.Long, feature = "Uncanny Metabolism"))
            }
            "Paladin" -> {
                add(Use("Lay On Hands", 5 * l, Recovery.Long, pool = true, feature = "Lay On Hands"))
                if (l >= 3) add(Use("Channel Divinity", byLevel(l, 3 to 2, 11 to 3), Recovery.ShortOne, feature = "Channel Divinity (Paladin)"))
            }
            "Ranger" -> add(Use("Favored Enemy", byLevel(l, 1 to 2, 5 to 3, 9 to 4, 13 to 5, 17 to 6), Recovery.Long, feature = "Favored Enemy"))
            "Rogue" -> if (l >= 20) add(Use("Stroke of Luck", 1, Recovery.Short, feature = "Stroke of Luck"))
            "Sorcerer" -> {
                add(Use("Innate Sorcery", 2, Recovery.Long, feature = "Innate Sorcery"))
                if (l >= 2) add(Use("Sorcery Points", l, Recovery.Long, feature = "Font of Magic"))
            }
            "Warlock" -> if (l >= 2) add(Use("Magical Cunning", 1, Recovery.Long, feature = "Magical Cunning"))
            "Wizard" -> add(Use("Arcane Recovery", 1, Recovery.Long, feature = "Arcane Recovery"))
        }
    }
}

/** Hit Dice: one per level, spent on a short rest to heal; a long rest gives all of them back. */
fun hitDiceUse(level: Int): Use = Use(HIT_DICE, level.coerceIn(1, 20), Recovery.Long)
