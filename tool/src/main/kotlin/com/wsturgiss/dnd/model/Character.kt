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

/**
 * A feat taken, by name, with an optional note (e.g. "Fighting Style" or a book page reference)
 * and optional mechanical hooks so non-SRD feats work on the sheet without needing book prose.
 */
@Serializable
data class Feat(
    val name: String,
    val note: String = "",
    /** Ability score increases granted (e.g. a half-feat's +1). Applied on add, reversed on remove. */
    val asi: Map<Ability, Int> = emptyMap(),
    /** Saving throw proficiencies granted. Applied on add, reversed on remove. */
    val saves: Set<Ability> = emptySet(),
    /** Skill proficiencies granted. Applied on add, reversed on remove. */
    val skills: Set<Skill> = emptySet(),
    /** Skill expertise granted. Applied on add, downgraded to proficient on remove. */
    val expertise: Set<Skill> = emptySet(),
    /** Armor, weapon or tool training granted. Applied on add, reversed on remove. */
    val training: List<String> = emptyList(),
    /** Extra hit points per character level (e.g. +2). Applied retroactively and on each level up. */
    val hpPerLevel: Int = 0,
    /** Flat bonus to Initiative. */
    val initBonus: Int = 0,
    /** Flat bonus to Passive Perception. */
    val passivePerceptionBonus: Int = 0,
    /** Flat bonus to AC. */
    val acBonus: Int = 0,
    /** Flat bonus to walking speed in feet. Applied on add, reversed on remove. */
    val speedBonus: Int = 0,
    /** Limited-use resource granted by this feat (fixed or scaling). */
    val use: Use? = null,
) {
    /** Compact one-line summary of the feat's note and mechanical hooks, for list rows. */
    fun summary(): String = buildList {
        if (note.isNotBlank()) add(note)
        if (asi.any { it.value > 0 }) add(bonusLabel(asi))
        if (saves.isNotEmpty()) add(saves.sortedBy { it.ordinal }.joinToString("/") { it.short } + " save")
        if (skills.isNotEmpty()) add(skills.sortedBy { it.ordinal }.joinToString(", ") { it.label })
        if (expertise.isNotEmpty()) add(expertise.sortedBy { it.ordinal }.joinToString(", ") { "${it.label} (E)" })
        if (training.isNotEmpty()) add(training.joinToString(", "))
        if (hpPerLevel != 0) add("${signed(hpPerLevel)} HP/lvl")
        if (initBonus != 0) add("${signed(initBonus)} init")
        if (passivePerceptionBonus != 0) add("${signed(passivePerceptionBonus)} passive")
        if (acBonus != 0) add("${signed(acBonus)} AC")
        if (speedBonus != 0) add("${signed(speedBonus)} ft")
        use?.let { u ->
            val count = if (u.scale == UseScale.Fixed) "${u.max}" else u.scale.short
            add("$count/${u.recovery.short}")
        }
    }.joinToString(" · ")
}

/** A non-SRD spell recorded by name, level (0 = cantrip), and an optional reminder. */
@Serializable
data class CustomSpell(val name: String, val level: Int = 0, val note: String = "")

/** A non-SRD passive feature, invocation, maneuver, or trait recorded with an optional reminder. */
@Serializable
data class CustomFeature(val name: String, val note: String = "")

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
    /** Initiative bonus beyond DEX and feats: a subclass feature, a magic item, a boon. */
    val initBonus: Int = 0,
    /** Extra HP per level beyond an SRD race and feats: a custom race or subclass feature. */
    val bonusHpPerLevel: Int = 0,
    /** Overrides the class's spellcasting progression (e.g. 1/3 caster for a spellcasting subclass). */
    val casterOverride: Caster? = null,
    /** Overrides the class's spellcasting ability (e.g. INT for a 1/3 caster). */
    val spellAbilityOverride: Ability? = null,
    /** AC as a typed number, from saves before AC was worked out. Read once by [Store], then dropped. */
    @SerialName("ac") val legacyAc: Int? = null,
    val speed: Int = 30,
    val conditions: Set<String> = emptySet(),
    val slots: List<Slots> = List(9) { Slots() },
    val spells: List<String> = emptyList(),
    /** Non-SRD spells added by hand, with their level and an optional reminder. */
    val customSpells: List<CustomSpell> = emptyList(),
    /** Non-SRD passive features, subclass traits, invocations, or maneuvers added by hand. */
    val customFeatures: List<CustomFeature> = emptyList(),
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

    /** Worn armor, DEX, shield and Unarmored Defense, worked out; the Defense style's +1 in armor; feat AC; plus [acBonus]. */
    val ac: Int
        get() = armorClass(ARMOR.find { it.name == wearing } ?: ARMOR.first(), shield, scores, classInfo(className)) +
            (if (wearing != null && feats.any { it.name == "Defense" }) 1 else 0) +
            feats.sumOf { it.acBonus } + acBonus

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

    val initiative: Int get() = mod(Ability.DEX) + initBonus + feats.sumOf { it.initBonus }
    val passivePerception: Int get() = 10 + skill(Skill.Perception) + feats.sumOf { it.passivePerceptionBonus }
    val effectiveCaster: Caster get() = casterOverride ?: classInfo(className)?.caster ?: Caster.None
    val effectiveSpellAbility: Ability? get() = spellAbilityOverride ?: classInfo(className)?.spellAbility
    val extraHpPerLevel: Int get() = hpPerLevel(race, subrace) + bonusHpPerLevel + feats.sumOf { it.hpPerLevel }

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

    /** The rules' limited uses, feat-granted uses, and the ones the player added. Hit Dice are apart, in [hitDice]. */
    val uses: List<Use>
        get() {
            val hasCustomLuckyUse = feats.any { it.name.trim().equals("Lucky", ignoreCase = true) && it.use != null }
            val own = ruleUses(this).filterNot { hasCustomLuckyUse && it.name == "Luck Points" }
            val fromFeats = feats.mapNotNull { it.use?.resolved(this) }
            val extra = extraUses.map { it.resolved(this) }
            val seen = mutableSetOf<String>()
            return buildList {
                (own + fromFeats + extra).forEach { u ->
                    if (seen.add(u.name)) add(u)
                }
            }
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
        slots = if (effectiveCaster == Caster.Pact) slots.map { it.copy(used = 0) } else slots,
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

    /** Adds [feat] and applies its score, save, skill, speed and per-level HP hooks to the sheet. */
    fun withFeatAdded(feat: Feat): Character =
        applyFeatDelta(copy(feats = feats + feat), added = feat, removed = null)

    /** Replaces the feat at [index] with [feat], reversing the old feat's applied hooks and applying the new ones. */
    fun withFeatReplaced(index: Int, feat: Feat): Character {
        val old = feats.getOrNull(index) ?: return this
        val replaced = applyFeatDelta(
            copy(feats = feats.mapIndexed { i, f -> if (i == index) feat else f }),
            added = feat,
            removed = old,
        )
        val dropUse = old.use?.name?.takeIf { n -> replaced.uses.none { it.name == n } }
        return if (dropUse != null) replaced.copy(spent = replaced.spent - dropUse) else replaced
    }

    /** Removes the feat at [index], reversing its applied hooks and clearing spent state for its use if gone. */
    fun withFeatRemoved(index: Int): Character {
        val old = feats.getOrNull(index) ?: return this
        val remaining = feats.filterIndexed { i, _ -> i != index }
        val cleaned = applyFeatDelta(copy(feats = remaining), added = null, removed = old)
        val dropUse = old.use?.name?.takeIf { n -> cleaned.uses.none { it.name == n } }
        return if (dropUse != null) cleaned.copy(spent = cleaned.spent - dropUse) else cleaned
    }

    private fun applyFeatDelta(base: Character, added: Feat?, removed: Feat?): Character {
        val oldConMod = mod(Ability.CON)
        val newScores = Ability.entries.associateWith { a ->
            val cur = score(a)
            val delta = (added?.asi?.get(a) ?: 0) - (removed?.asi?.get(a) ?: 0)
            when {
                delta > 0 -> (cur + delta).coerceAtMost(maxOf(20, cur)).coerceIn(SCORE_RANGE)
                delta < 0 -> (cur + delta).coerceIn(SCORE_RANGE)
                else -> cur
            }
        }
        val newConMod = Math.floorDiv((newScores[Ability.CON] ?: 10) - 10, 2)
        val hpPerLevelDelta = (added?.hpPerLevel ?: 0) - (removed?.hpPerLevel ?: 0)
        val hpDelta = (newConMod - oldConMod) * level + hpPerLevelDelta * level
        val newMaxHp = (maxHp + hpDelta).coerceIn(HP_RANGE)
        val newHp = if (hpDelta >= 0) (hp + hpDelta).coerceAtMost(newMaxHp) else hp.coerceAtMost(newMaxHp)

        val keptSaves = (classInfo(className)?.saves ?: emptySet()) + base.feats.flatMap { it.saves }
        val dropSaves = (removed?.saves ?: emptySet()) - keptSaves
        val newSaves = (saves - dropSaves) + (added?.saves ?: emptySet())

        val keptSkills = base.feats.flatMap { it.skills }.toSet()
        val keptExpertise = base.feats.flatMap { it.expertise }.toSet()
        val dropSkills = (removed?.skills ?: emptySet()) - keptSkills
        val dropExpertise = (removed?.expertise ?: emptySet()) - keptExpertise
        val newSkills = skills.toMutableMap()
        dropExpertise.forEach { s -> if (newSkills[s] == Training.Expertise) newSkills[s] = Training.Proficient }
        dropSkills.forEach { s -> if (newSkills[s] == Training.Proficient) newSkills.remove(s) }
        (added?.skills ?: emptySet()).forEach { s -> if (newSkills.getOrDefault(s, Training.None) == Training.None) newSkills[s] = Training.Proficient }
        (added?.expertise ?: emptySet()).forEach { s -> newSkills[s] = Training.Expertise }

        val keptTraining = base.feats.flatMap { it.training }.toSet()
        val dropTraining = (removed?.training ?: emptyList()).filter { it !in keptTraining }.toSet()
        val newTraining = (training.filter { it !in dropTraining } + (added?.training ?: emptyList())).distinct()

        val speedDelta = (added?.speedBonus ?: 0) - (removed?.speedBonus ?: 0)
        val newSpeed = (speed + speedDelta).coerceIn(0, 200)

        return base.copy(
            scores = newScores,
            maxHp = newMaxHp,
            hp = newHp,
            saves = newSaves,
            skills = newSkills,
            training = newTraining,
            speed = newSpeed,
        )
    }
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
