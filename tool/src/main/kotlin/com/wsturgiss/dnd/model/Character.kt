package com.wsturgiss.dnd.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

enum class Ability(val short: String, val long: String) {
    STR("STR", "Strength"),
    DEX("DEX", "Dexterity"),
    CON("CON", "Constitution"),
    INT("INT", "Intelligence"),
    WIS("WIS", "Wisdom"),
    CHA("CHA", "Charisma"),
}

enum class Skill(val label: String, val ability: Ability) {
    Acrobatics("Acrobatics", Ability.DEX),
    AnimalHandling("Animal Handling", Ability.WIS),
    Arcana("Arcana", Ability.INT),
    Athletics("Athletics", Ability.STR),
    Deception("Deception", Ability.CHA),
    History("History", Ability.INT),
    Insight("Insight", Ability.WIS),
    Intimidation("Intimidation", Ability.CHA),
    Investigation("Investigation", Ability.INT),
    Medicine("Medicine", Ability.WIS),
    Nature("Nature", Ability.INT),
    Perception("Perception", Ability.WIS),
    Performance("Performance", Ability.CHA),
    Persuasion("Persuasion", Ability.CHA),
    Religion("Religion", Ability.INT),
    SleightOfHand("Sleight of Hand", Ability.DEX),
    Stealth("Stealth", Ability.DEX),
    Survival("Survival", Ability.WIS),
}

/** None → proficient → expertise, in the order a tap cycles them. */
enum class Training(val mark: String, val multiplier: Int) {
    None("[ ]", 0),
    Proficient("[x]", 1),
    Expertise("[*]", 2),
    ;

    fun next(): Training = entries[(ordinal + 1) % entries.size]
}

enum class Coin(val label: String, val inCopper: Int) {
    CP("cp", 1),
    SP("sp", 10),
    EP("ep", 50),
    GP("gp", 100),
    PP("pp", 1000),
}

@Serializable
data class Item(
    val id: Long,
    val name: String,
    val qty: Int = 1,
    /** Weight of one, from the SRD when the item came from there. */
    val weight: Double = 0.0,
    /** Which SRD list it came from ("equipment", "magic-items"), so it can link back. */
    val srdKind: String? = null,
    /** Disadvantage on Stealth, set on the item; null follows the SRD for armor of this name. */
    val stealthDisadvantage: Boolean? = null,
    /** In hand or on, as D&D Beyond had it. Armor and shields go by [Character.wearing] and [Character.shield]. */
    val equipped: Boolean = false,
)

/** A feat taken, by its Look up name, and what it was taken for ("Fighting Style"). */
@Serializable
data class Feat(val name: String, val note: String = "")

/** Spell slots for one level: how many there are and how many are spent. */
@Serializable
data class Slots(val max: Int = 0, val used: Int = 0) {
    val left: Int get() = (max - used).coerceAtLeast(0)
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Character(
    val name: String = "Nameless",
    val className: String = "Fighter",
    val level: Int = 1,
    /** From the builder; blank on characters made before it, or by hand. Saves from the 2024 rules called it species. */
    @JsonNames("species") val race: String = "",
    /** The subrace, as its Look up name ("High Elf"); blank for none. Was the 2024 lineage. */
    @JsonNames("lineage") val subrace: String = "",
    val background: String = "",
    /** Chosen at 3rd level; blank before. */
    val subclass: String = "",
    val feats: List<Feat> = emptyList(),
    val languages: List<String> = emptyList(),
    /** Armor, weapons and tools the character is trained with, as words ("Martial Weapons"). */
    val training: List<String> = emptyList(),
    val scores: Map<Ability, Int> = Ability.entries.associateWith { 10 },
    val saves: Set<Ability> = emptySet(),
    val skills: Map<Skill, Training> = emptyMap(),
    val maxHp: Int = 10,
    val hp: Int = 10,
    val tempHp: Int = 0,
    /** The worn armor, by name (one of [ARMOR]); null for none. */
    val wearing: String? = null,
    val shield: Boolean = false,
    /** AC from anything the sheet can't see: a magic ring, +1 armor, a spell. */
    val acBonus: Int = 0,
    /** AC as a typed number, from saves before AC was worked out. Read once by [Store], then dropped. */
    @SerialName("ac") val legacyAc: Int? = null,
    val speed: Int = 30,
    val conditions: Set<String> = emptySet(),
    val slots: List<Slots> = List(9) { Slots() },
    val spells: List<String> = emptyList(),
    val items: List<Item> = emptyList(),
    val coins: Map<Coin, Int> = emptyMap(),
    val inspiration: Boolean = false,
    /** Uses spent since they came back, by [Use.name]: the class's own, Hit Dice and [extraUses]. */
    val spent: Map<String, Int> = emptyMap(),
    /** Limited uses the player added: a feat, a magic item's charges, anything the class rules don't cover. */
    val extraUses: List<Use> = emptyList(),
    /** Free text: what an import couldn't fit on the sheet, backstory, anything. */
    val notes: String = "",
) {
    val proficiency: Int get() = 2 + (level.coerceIn(1, 20) - 1) / 4

    fun score(a: Ability): Int = scores[a] ?: 10
    fun mod(a: Ability): Int = Math.floorDiv(score(a) - 10, 2)
    fun save(a: Ability): Int = mod(a) + if (a in saves) proficiency else 0
    fun training(s: Skill): Training = skills[s] ?: Training.None
    fun skill(s: Skill): Int = mod(s.ability) + proficiency * training(s).multiplier

    /** Worn armor, DEX, shield and Unarmored Defense, worked out; the Defense style's +1 in armor; plus [acBonus]. */
    val ac: Int
        get() = armorClass(ARMOR.find { it.name == wearing } ?: ARMOR.first(), shield, scores, classInfo(className)) +
            (if (wearing != null && feats.any { it.name == "Defense" }) 1 else 0) + acBonus

    /** The bag item is armor or a shield, so it can be worn. */
    fun wearable(item: Item): Boolean = item.name == "Shield" || ARMOR.any { it.name == item.name && it.weight != ArmorWeight.None }

    fun isWorn(item: Item): Boolean = item.name == wearing || (item.name == "Shield" && shield)

    /** Puts [item] on, or takes it off: one suit of armor at a time, and one shield. */
    fun toggleWorn(item: Item): Character = when {
        item.name == "Shield" -> copy(shield = !shield)
        item.name == wearing -> copy(wearing = null)
        else -> copy(wearing = item.name)
    }

    /** The item gives disadvantage on Stealth: as set on it, or as the SRD has armor of its name. */
    fun givesStealthDisadvantage(item: Item): Boolean =
        item.stealthDisadvantage ?: (ARMOR.find { it.name == item.name }?.stealthDisadvantage == true)

    /**
     * What gives disadvantage on Stealth now, by name: armor and shield only while worn (worn
     * armor that isn't in the bag goes by the SRD), anything else marked so while it's carried.
     */
    val stealthDisadvantageFrom: List<String>
        get() = buildList {
            if (wearing != null && items.none { it.name == wearing } && ARMOR.find { it.name == wearing }?.stealthDisadvantage == true) add(wearing)
            items.filter { givesStealthDisadvantage(it) && (if (wearable(it)) isWorn(it) else it.qty > 0) }.forEach { add(it.name) }
        }.distinct()

    val initiative: Int get() = mod(Ability.DEX)
    val passivePerception: Int get() = 10 + skill(Skill.Perception)

    val carried: Double get() = items.sumOf { it.weight * it.qty }
    val wealthInGp: Double get() = coins.entries.sumOf { (c, n) -> c.inCopper * n.toDouble() } / 100.0

    /** Damage eats temporary hit points first, and never takes HP below zero. */
    fun damage(amount: Int): Character {
        val fromTemp = minOf(tempHp, amount)
        return copy(tempHp = tempHp - fromTemp, hp = (hp - (amount - fromTemp)).coerceAtLeast(0))
    }

    fun heal(amount: Int): Character = copy(hp = (hp + amount).coerceAtMost(maxHp))

    /** Temporary hit points don't stack: you keep whichever is higher. */
    fun withTemp(amount: Int): Character = copy(tempHp = maxOf(tempHp, amount))

    /** The rules' limited uses for this class, level, subclass and feats, then the ones the player added. Hit Dice are apart, in [hitDice]. */
    val uses: List<Use>
        get() {
            val own = ruleUses(this)
            return own + extraUses.filter { e -> own.none { it.name == e.name } }
        }

    val hitDice: Use get() = hitDiceUse(level)

    fun left(u: Use): Int = (u.max - (spent[u.name] ?: 0)).coerceIn(0, u.max)

    /** Spends [n] of the use called [name] (a negative [n] gives them back), within 0 and its maximum. */
    fun spend(name: String, n: Int = 1): Character {
        val u = (uses + hitDice).find { it.name == name } ?: return this
        if (u.unlimited) return this
        val now = ((spent[name] ?: 0) + n).coerceIn(0, u.max)
        return copy(spent = if (now == 0) spent - name else spent + (name to now))
    }

    private fun refill(which: (Use) -> Boolean): Map<String, Int> {
        val back = uses.filter(which).map { it.name }.toSet()
        return spent.filterKeys { it !in back }
    }

    /**
     * A short rest: uses that come back on one do, and a Warlock's Pact Magic slots refill.
     * Hit Dice are spent during it, not given back by it.
     */
    fun shortRest(): Character = copy(
        spent = refill { it.recovery == Recovery.Short },
        slots = if (classInfo(className)?.caster == Caster.Pact) slots.map { it.copy(used = 0) } else slots,
    )

    /**
     * A long rest: all hit points and slots, uses that come back on a rest, Arcane Recovery and
     * the like, and half the character's Hit Dice (at least one). Temporary hit points end.
     * Charges that come back at dawn or never stay spent.
     */
    fun longRest(): Character {
        val keep = uses.filter { it.recovery == Recovery.Dawn || it.recovery == Recovery.Never }.map { it.name }.toSet()
        val hd = ((spent[HIT_DICE] ?: 0) - hitDiceBackOnLongRest(level)).coerceAtLeast(0)
        return copy(
            hp = maxHp,
            tempHp = 0,
            slots = slots.map { it.copy(used = 0) },
            spent = spent.filterKeys { it in keep } + (if (hd > 0) mapOf(HIT_DICE to hd) else emptyMap()),
        )
    }

    /** Dawn: charges that come back at dawn do. Nothing else. */
    fun dawn(): Character = copy(spent = refill { it.recovery == Recovery.Dawn })

    /** Arcane or Natural Recovery is there and not yet used since the last long rest. */
    val canRecoverSlots: Boolean get() = slotRecovery(this) != null && (spent[slotRecovery(this)!!.name] ?: 0) == 0

    /**
     * Takes back [counts] spent slots (slot level → how many) with Arcane or Natural Recovery,
     * and marks it used until a long rest. Unchanged if it's used, over budget, 6th level or up,
     * or more than are spent.
     */
    fun recoverSlots(counts: Map<Int, Int>): Character {
        val r = slotRecovery(this) ?: return this
        val picked = counts.filterValues { it > 0 }
        if (!canRecoverSlots || picked.isEmpty()) return this
        if (picked.keys.any { it !in 1..HIGHEST_RECOVERABLE_SLOT || picked[it]!! > (slots.getOrNull(it - 1)?.used ?: 0) }) return this
        if (picked.entries.sumOf { (lvl, n) -> lvl * n } > r.budget) return this
        return copy(
            slots = slots.mapIndexed { i, s -> s.copy(used = s.used - (picked[i + 1] ?: 0)) },
            spent = spent + (r.name to 1),
        )
    }

    /** Eldritch Master is there (20th-level Warlock) and not used since the last long rest. */
    val canUseEldritchMaster: Boolean get() = className == "Warlock" && level >= 20 && (spent[ELDRITCH_MASTER] ?: 0) == 0

    fun eldritchMaster(): Character =
        if (!canUseEldritchMaster) this else copy(slots = slots.map { it.copy(used = 0) }, spent = spent + (ELDRITCH_MASTER to 1))
}

/**
 * A character from before AC was worked out keeps the number it had. Whichever armor and shield
 * in the bag come closest to explaining it are put on; the rest becomes [Character.acBonus].
 */
fun Character.fromTypedAc(): Character {
    val typed = legacyAc ?: return this
    val bare = copy(legacyAc = null, acBonus = 0, wearing = null, shield = false)
    val armors = listOf<String?>(null) + items.map { it.name }.filter { n -> ARMOR.any { it.name == n && it.weight != ArmorWeight.None } }
    val shields = listOf(false) + listOfNotNull(true.takeIf { items.any { it.name == "Shield" } })
    val best = armors.flatMap { a -> shields.map { s -> bare.copy(wearing = a, shield = s) } }
        .minBy { kotlin.math.abs(typed - it.ac) }
    return best.copy(acBonus = typed - best.ac)
}

fun signed(n: Int): String = if (n >= 0) "+$n" else "$n"

/** Pact magic and multiclassing aside, this is the full caster table — a sensible default to edit from. */
val FULL_CASTER_SLOTS: List<List<Int>> = listOf(
    listOf(2), listOf(3), listOf(4, 2), listOf(4, 3), listOf(4, 3, 2),
    listOf(4, 3, 3), listOf(4, 3, 3, 1), listOf(4, 3, 3, 2), listOf(4, 3, 3, 3, 1), listOf(4, 3, 3, 3, 2),
    listOf(4, 3, 3, 3, 2, 1), listOf(4, 3, 3, 3, 2, 1), listOf(4, 3, 3, 3, 2, 1, 1), listOf(4, 3, 3, 3, 2, 1, 1),
    listOf(4, 3, 3, 3, 2, 1, 1, 1), listOf(4, 3, 3, 3, 2, 1, 1, 1), listOf(4, 3, 3, 3, 2, 1, 1, 1, 1),
    listOf(4, 3, 3, 3, 3, 1, 1, 1, 1), listOf(4, 3, 3, 3, 3, 2, 1, 1, 1), listOf(4, 3, 3, 3, 3, 2, 2, 1, 1),
)
