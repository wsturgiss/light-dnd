package com.wsturgiss.dnd.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/**
 * The bits of the SRD 5.1 (2014) character rules that are numbers rather than text: what each
 * class, race and background gives you, and how a level changes a sheet. Building and levelling
 * a character both read from here.
 */

@Serializable
enum class Caster(val label: String, val detail: String) {
    None("None", "No spell slots"),
    Third("Subclass caster", "1st–4th lvl slots from level 3"),
    Half("Half caster", "1st–5th lvl slots from level 2"),
    Full("Full caster", "1st–9th lvl slots from level 1"),
    Pact("Pact magic", "Short-rest slots (Warlock)"),
}

data class ClassInfo(
    val name: String,
    val hitDie: Int,
    val saves: Set<Ability>,
    val skillCount: Int,
    val skillChoices: List<Skill>,
    val caster: Caster,
    /** Where the standard array goes, best score first: the SRD's suggestion for the class. */
    val priority: List<Ability>,
    /** Unarmored Defense adds this score's modifier to 10 + DEX. */
    val unarmored: Ability? = null,
    /** Levels that bring an Ability Score Improvement. */
    val asiLevels: Set<Int> = setOf(4, 8, 12, 16, 19),
    /** Levels that bring Expertise, and in how many skills. */
    val expertise: Map<Int, Int> = emptyMap(),
    /** Prepares spells each day (ability modifier + level) rather than knowing a fixed number. */
    val prepares: Boolean = false,
    val spellAbility: Ability? = null,
) {
    val averageHit: Int get() = hitDie / 2 + 1
}

private val A = Ability.entries.associateBy { it.short }
private fun abilities(vararg s: String) = s.map { A.getValue(it) }
private fun skills(vararg s: Skill) = s.toList()

val CLASS_INFO: List<ClassInfo> = listOf(
    ClassInfo(
        "Barbarian", 12, setOf(Ability.STR, Ability.CON), 2,
        skills(Skill.AnimalHandling, Skill.Athletics, Skill.Intimidation, Skill.Nature, Skill.Perception, Skill.Survival),
        Caster.None, abilities("STR", "CON", "DEX", "WIS", "CHA", "INT"), unarmored = Ability.CON,
    ),
    ClassInfo(
        "Bard", 8, setOf(Ability.DEX, Ability.CHA), 3, Skill.entries,
        Caster.Full, abilities("CHA", "DEX", "CON", "WIS", "INT", "STR"), expertise = mapOf(3 to 2, 10 to 2),
        spellAbility = Ability.CHA,
    ),
    ClassInfo(
        "Cleric", 8, setOf(Ability.WIS, Ability.CHA), 2,
        skills(Skill.History, Skill.Insight, Skill.Medicine, Skill.Persuasion, Skill.Religion),
        Caster.Full, abilities("WIS", "CON", "STR", "CHA", "INT", "DEX"), prepares = true, spellAbility = Ability.WIS,
    ),
    ClassInfo(
        "Druid", 8, setOf(Ability.INT, Ability.WIS), 2,
        skills(
            Skill.Arcana, Skill.AnimalHandling, Skill.Insight, Skill.Medicine,
            Skill.Nature, Skill.Perception, Skill.Religion, Skill.Survival,
        ),
        Caster.Full, abilities("WIS", "CON", "DEX", "INT", "CHA", "STR"), prepares = true, spellAbility = Ability.WIS,
    ),
    ClassInfo(
        "Fighter", 10, setOf(Ability.STR, Ability.CON), 2,
        skills(
            Skill.Acrobatics, Skill.AnimalHandling, Skill.Athletics, Skill.History, Skill.Insight,
            Skill.Intimidation, Skill.Perception, Skill.Survival,
        ),
        Caster.None, abilities("STR", "CON", "DEX", "WIS", "CHA", "INT"), asiLevels = setOf(4, 6, 8, 12, 14, 16, 19),
    ),
    ClassInfo(
        "Monk", 8, setOf(Ability.STR, Ability.DEX), 2,
        skills(Skill.Acrobatics, Skill.Athletics, Skill.History, Skill.Insight, Skill.Religion, Skill.Stealth),
        Caster.None, abilities("DEX", "WIS", "CON", "STR", "CHA", "INT"), unarmored = Ability.WIS,
    ),
    ClassInfo(
        "Paladin", 10, setOf(Ability.WIS, Ability.CHA), 2,
        skills(Skill.Athletics, Skill.Insight, Skill.Intimidation, Skill.Medicine, Skill.Persuasion, Skill.Religion),
        Caster.Half, abilities("STR", "CHA", "CON", "WIS", "INT", "DEX"), prepares = true, spellAbility = Ability.CHA,
    ),
    ClassInfo(
        "Ranger", 10, setOf(Ability.STR, Ability.DEX), 3,
        skills(
            Skill.AnimalHandling, Skill.Athletics, Skill.Insight, Skill.Investigation,
            Skill.Nature, Skill.Perception, Skill.Stealth, Skill.Survival,
        ),
        Caster.Half, abilities("DEX", "WIS", "CON", "STR", "INT", "CHA"), spellAbility = Ability.WIS,
    ),
    ClassInfo(
        "Rogue", 8, setOf(Ability.DEX, Ability.INT), 4,
        skills(
            Skill.Acrobatics, Skill.Athletics, Skill.Deception, Skill.Insight, Skill.Intimidation,
            Skill.Investigation, Skill.Perception, Skill.Performance, Skill.Persuasion, Skill.SleightOfHand, Skill.Stealth,
        ),
        Caster.None, abilities("DEX", "CON", "WIS", "INT", "CHA", "STR"),
        asiLevels = setOf(4, 8, 10, 12, 16, 19), expertise = mapOf(1 to 2, 6 to 2),
    ),
    ClassInfo(
        "Sorcerer", 6, setOf(Ability.CON, Ability.CHA), 2,
        skills(Skill.Arcana, Skill.Deception, Skill.Insight, Skill.Intimidation, Skill.Persuasion, Skill.Religion),
        Caster.Full, abilities("CHA", "CON", "DEX", "WIS", "INT", "STR"), spellAbility = Ability.CHA,
    ),
    ClassInfo(
        "Warlock", 8, setOf(Ability.WIS, Ability.CHA), 2,
        skills(
            Skill.Arcana, Skill.Deception, Skill.History, Skill.Intimidation,
            Skill.Investigation, Skill.Nature, Skill.Religion,
        ),
        Caster.Pact, abilities("CHA", "CON", "DEX", "WIS", "INT", "STR"), spellAbility = Ability.CHA,
    ),
    ClassInfo(
        "Wizard", 6, setOf(Ability.INT, Ability.WIS), 2,
        skills(
            Skill.Arcana, Skill.History, Skill.Insight, Skill.Investigation,
            Skill.Medicine, Skill.Religion,
        ),
        Caster.Full, abilities("INT", "CON", "DEX", "WIS", "CHA", "STR"), prepares = true, spellAbility = Ability.INT,
    ),
)

fun classInfo(name: String): ClassInfo? = CLASS_INFO.find { it.name == name }

/** A subrace: its own score increases and anything else the builder needs from it. */
data class SubraceInfo(
    val name: String,
    val asi: Map<Ability, Int>,
    /** Hill Dwarf's Dwarven Toughness: +1 HP at 1st level and every level after. */
    val hpPerLevel: Int = 0,
    /** High Elf's Extra Language. */
    val extraLanguages: Int = 0,
    /** High Elf Cantrip: one cantrip from this class's list. */
    val cantripFrom: String? = null,
    /** Weapons and tools, as words: Elf Weapon Training, Tinker. */
    val training: List<String> = emptyList(),
)

/** A race of the SRD 5.1: score increases, speed, and the skills, languages and spells it brings. */
data class RaceInfo(
    val name: String,
    val asi: Map<Ability, Int>,
    val speed: Int = 30,
    /** +1 to this many scores of your choice (Half-Elf: two, not CHA). */
    val asiChoose: Int = 0,
    /** Skills the race trains outright: Elves' Keen Senses, Half-Orcs' Menacing. */
    val skills: Set<Skill> = emptySet(),
    /** Skills of your choice: Half-Elves' Skill Versatility. */
    val skillChoices: Int = 0,
    /** Beyond Common. */
    val languages: List<String> = emptyList(),
    /** Languages of your choice: Humans' and Half-Elves' one extra. */
    val extraLanguages: Int = 0,
    /** Cantrips the race knows outright: Tieflings' Thaumaturgy. */
    val cantrips: List<String> = emptyList(),
    /** Weapons and tools, as words: Dwarven Combat Training, Tool Proficiency. */
    val training: List<String> = emptyList(),
    /** The SRD's subraces; the SRD 5.1 has one for each race that has any. */
    val subraces: List<SubraceInfo> = emptyList(),
) {
    fun subrace(name: String?): SubraceInfo? = subraces.find { it.name == name }
}

private fun asi(vararg p: Pair<String, Int>) = p.associate { (a, n) -> A.getValue(a) to n }

val RACES: List<RaceInfo> = listOf(
    RaceInfo("Dragonborn", asi("STR" to 2, "CHA" to 1), languages = listOf("Draconic")),
    RaceInfo(
        "Dwarf", asi("CON" to 2), speed = 25, languages = listOf("Dwarvish"),
        training = listOf("Battleaxe", "Handaxe", "Light Hammer", "Warhammer", "Smith's Tools, Brewer's Supplies or Mason's Tools (one)"),
        subraces = listOf(SubraceInfo("Hill Dwarf", asi("WIS" to 1), hpPerLevel = 1)),
    ),
    RaceInfo(
        "Elf", asi("DEX" to 2), skills = setOf(Skill.Perception), languages = listOf("Elvish"),
        subraces = listOf(SubraceInfo(
                "High Elf", asi("INT" to 1), extraLanguages = 1, cantripFrom = "Wizard",
                training = listOf("Longsword", "Shortsword", "Shortbow", "Longbow"),
            )),
    ),
    RaceInfo(
        "Gnome", asi("INT" to 2), speed = 25, languages = listOf("Gnomish"),
        subraces = listOf(SubraceInfo("Rock Gnome", asi("CON" to 1), training = listOf("Tinker's Tools"))),
    ),
    RaceInfo("Half-Elf", asi("CHA" to 2), asiChoose = 2, skillChoices = 2, languages = listOf("Elvish"), extraLanguages = 1),
    RaceInfo("Half-Orc", asi("STR" to 2, "CON" to 1), skills = setOf(Skill.Intimidation), languages = listOf("Orc")),
    RaceInfo(
        "Halfling", asi("DEX" to 2), speed = 25, languages = listOf("Halfling"),
        subraces = listOf(SubraceInfo("Lightfoot Halfling", asi("CHA" to 1))),
    ),
    RaceInfo("Human", Ability.entries.associateWith { 1 }, extraLanguages = 1),
    RaceInfo("Tiefling", asi("INT" to 1, "CHA" to 2), languages = listOf("Infernal"), cantrips = listOf("Thaumaturgy")),
)

fun raceInfo(name: String): RaceInfo? = RACES.find { it.name == name }

/** Extra HP each level from the race and subrace (Dwarven Toughness). */
fun hpPerLevel(race: String, subrace: String): Int = raceInfo(race)?.subrace(subrace)?.hpPerLevel ?: 0

/** A background: two skills and two languages. Anything not in the SRD is typed in, and picks its own. */
data class BackgroundInfo(val name: String, val skills: Set<Skill>, val languages: Int = 2) {
    val custom: Boolean get() = skills.isEmpty()
}

/** The SRD 5.1 has one background. */
val BACKGROUNDS: List<BackgroundInfo> = listOf(
    BackgroundInfo("Acolyte", setOf(Skill.Insight, Skill.Religion)),
)

/** The SRD's background of that name, or one typed in: any two skills. Null for none. */
fun backgroundInfo(name: String): BackgroundInfo? =
    BACKGROUNDS.find { it.name == name } ?: name.takeIf { it.isNotBlank() }?.let { BackgroundInfo(it, emptySet()) }

/** A race's increases as a picker shows them: "+2 DEX +1 INT", "+2 CHA, +1 to two others", "+1 to every score". */
fun raceBonusLine(race: RaceInfo): String {
    val fixed = race.asi + race.subraces.firstOrNull()?.asi.orEmpty()
    val others = when (race.asiChoose) { 0 -> ""; 1 -> ", +1 to one other"; else -> ", +1 to ${race.asiChoose} others" }
    return bonusLabel(fixed) + others
}

/** "+2 CON +1 WIS"; the same to all six is "+1 to every score". */
fun bonusLabel(bonus: Map<Ability, Int>): String =
    if (bonus.size == Ability.entries.size && bonus.values.toSet().size == 1) "+${bonus.values.first()} to every score"
    else bonus.entries.filter { it.value > 0 }.sortedWith(compareByDescending<Map.Entry<Ability, Int>> { it.value }.thenBy { it.key.ordinal })
        .joinToString(" ") { "+${it.value} ${it.key.short}" }

enum class ArmorWeight { None, Light, Medium, Heavy }

data class Armor(
    val name: String,
    val base: Int,
    val weight: ArmorWeight,
    val pounds: Double,
    /** Disadvantage on Stealth checks while worn, as the SRD marks it. */
    val stealthDisadvantage: Boolean = false,
)

val ARMOR: List<Armor> = listOf(
    Armor("No armor", 10, ArmorWeight.None, 0.0),
    Armor("Padded Armor", 11, ArmorWeight.Light, 8.0, stealthDisadvantage = true),
    Armor("Leather Armor", 11, ArmorWeight.Light, 10.0),
    Armor("Studded Leather Armor", 12, ArmorWeight.Light, 13.0),
    Armor("Hide Armor", 12, ArmorWeight.Medium, 12.0),
    Armor("Chain Shirt", 13, ArmorWeight.Medium, 14.0),
    Armor("Scale Mail", 14, ArmorWeight.Medium, 45.0, stealthDisadvantage = true),
    Armor("Breastplate", 14, ArmorWeight.Medium, 20.0),
    Armor("Half Plate Armor", 15, ArmorWeight.Medium, 40.0, stealthDisadvantage = true),
    Armor("Ring Mail", 14, ArmorWeight.Heavy, 40.0, stealthDisadvantage = true),
    Armor("Chain Mail", 16, ArmorWeight.Heavy, 55.0, stealthDisadvantage = true),
    Armor("Splint Armor", 17, ArmorWeight.Heavy, 60.0, stealthDisadvantage = true),
    Armor("Plate Armor", 18, ArmorWeight.Heavy, 65.0, stealthDisadvantage = true),
)

/** AC from armor and scores. Unarmored Defense only counts with no armor (a Monk's also needs no shield). */
fun armorClass(armor: Armor, shield: Boolean, scores: Map<Ability, Int>, cls: ClassInfo?): Int {
    fun mod(a: Ability) = Math.floorDiv((scores[a] ?: 10) - 10, 2)
    val dex = mod(Ability.DEX)
    val body = when (armor.weight) {
        ArmorWeight.None -> {
            val extra = cls?.unarmored?.takeIf { !(shield && it == Ability.WIS) }?.let(::mod) ?: 0
            10 + dex + extra
        }
        ArmorWeight.Light -> armor.base + dex
        ArmorWeight.Medium -> armor.base + minOf(dex, 2)
        ArmorWeight.Heavy -> armor.base
    }
    return body + if (shield) 2 else 0
}

/** Spell slots by spell level (index 0 is 1st) for a single-class character with [caster] progression. */
fun slotsFor(caster: Caster, level: Int): List<Int> {
    val l = level.coerceIn(1, 20)
    return when (caster) {
        Caster.Full -> FULL_CASTER_SLOTS[l - 1]
        // no slots at 1st; from 2nd, the full caster's row at half the level, rounded up
        Caster.Half -> if (l == 1) emptyList() else FULL_CASTER_SLOTS[(l + 1) / 2 - 1]
        // 1/3 casters (from 3rd): the full caster's row at a third of the level, rounded up
        Caster.Third -> if (l < 3) emptyList() else FULL_CASTER_SLOTS[(l + 2) / 3 - 1]
        Caster.Pact -> {
            val count = when { l == 1 -> 1; l <= 10 -> 2; l <= 16 -> 3; else -> 4 }
            val slotLevel = minOf((l + 1) / 2, 5)
            List(slotLevel) { if (it == slotLevel - 1) count else 0 }
        }
        Caster.None -> emptyList()
    }
}

/** Spell slots by spell level (index 0 is 1st) for a single-class character. */
fun slotsFor(cls: ClassInfo?, level: Int): List<Int> = slotsFor(cls?.caster ?: Caster.None, level)

/** [slotsFor] as the sheet stores it: nine levels, keeping what's been spent where it still fits. */
fun Character.withClassSlots(cls: ClassInfo?, level: Int): Character {
    val caster = casterOverride ?: cls?.caster ?: Caster.None
    if (caster == Caster.None) return this
    val table = slotsFor(caster, level)
    return copy(slots = List(9) { i ->
        val max = table.getOrElse(i) { 0 }
        Slots(max, minOf(slots.getOrNull(i)?.used ?: 0, max))
    })
}

val STANDARD_ARRAY = listOf(15, 14, 13, 12, 10, 8)

const val POINT_BUY_BUDGET = 27

/** Point-buy cost of a score from 8 to 15; null outside that range. */
fun pointCost(score: Int): Int? = when (score) {
    in 8..13 -> score - 8
    14 -> 7
    15 -> 9
    else -> null
}

fun suggestedScores(cls: ClassInfo?): Map<Ability, Int> =
    (cls?.priority ?: Ability.entries).zip(STANDARD_ARRAY).toMap()

/** Where a race's +1s of your choice go by default: the class's best scores the race doesn't raise already. */
fun suggestedRaceChoice(cls: ClassInfo?, race: RaceInfo?): Set<Ability> {
    val n = race?.asiChoose ?: return emptySet()
    return (cls?.priority ?: Ability.entries).filter { it !in race.asi }.take(n).toSet()
}

/**
 * Spells a class has ready at a level: known casters by the class table ([fromTable]); those who
 * prepare, ability modifier + level (half the level for a Paladin), at least one, once they cast.
 */
fun spellsReady(cls: ClassInfo?, level: Int, mod: Int, fromTable: Int): Int = when {
    cls == null || !cls.prepares -> fromTable
    slotsFor(cls, level).isEmpty() -> 0
    else -> maxOf(1, mod + if (cls.caster == Caster.Half) level / 2 else level)
}

/**
 * One line of a starting-equipment option: how many, and the weight of each. An item "of your
 * choice" (a gaming set, an instrument) is named for the kind, and [choices] lists what it can be.
 */
@Serializable(with = GearItemSerializer::class)
data class GearItem(
    val name: String,
    val count: Int,
    val weight: Double,
    val inSrd: Boolean,
    val choices: List<GearItem> = emptyList(),
)

/** `["Arrows", 20, 0.05, true]`, or `["Gaming Set", 1, 0, false, [["Dice", 0], ...]]`, as `data/build_srd.py` writes it. */
object GearItemSerializer : KSerializer<GearItem> {
    private val list = ListSerializer(JsonElement.serializer())
    override val descriptor = list.descriptor
    override fun deserialize(decoder: Decoder): GearItem {
        val parts = list.deserialize(decoder)
        val (n, c, w, s) = parts.take(4).map { it.jsonPrimitive }
        val choices = parts.getOrNull(4)?.jsonArray?.map { pair ->
            val (cn, cw) = pair.jsonArray.map { it.jsonPrimitive }
            GearItem(cn.content, 1, cw.double, true)
        }
        return GearItem(n.content, c.int, w.double, s.boolean, choices ?: emptyList())
    }
    override fun serialize(encoder: Encoder, value: GearItem) = list.serialize(
        encoder,
        listOf(JsonPrimitive(value.name), JsonPrimitive(value.count), JsonPrimitive(value.weight), JsonPrimitive(value.inSrd)) +
            listOfNotNull(
                value.choices.takeIf { it.isNotEmpty() }
                    ?.let { cs -> JsonArray(cs.map { JsonArray(listOf(JsonPrimitive(it.name), JsonPrimitive(it.weight))) }) },
            ),
    )
}

/** One lettered choice of starting equipment: some items and some gold, or just gold. */
@Serializable
data class GearOption(@SerialName("i") val items: List<GearItem>, val gp: Int) {
    val label: String
        get() = (items.map { it.counted } + listOfNotNull(gp.takeIf { it > 0 }?.let { "$it GP" })).joinToString(", ")
}

/** "Dagger", "2 Daggers", "20 Arrows", "10 Parchment". */
val GearItem.counted: String
    get() = when {
        count == 1 -> name
        name.endsWith("s") || name == "Parchment" -> "$count $name"
        name.endsWith("ch") || name.endsWith("sh") || name.endsWith("x") -> "$count ${name}es"
        else -> "$count ${name}s"
    }

/**
 * What to call each option, short enough for a row: a kit by its armor if it has any, else its
 * first item, "etc." for the rest ("Chain Mail, etc.", "Greataxe, etc."); gold by the amount.
 */
fun gearNames(options: List<GearOption>): List<String> = options.map { o ->
    val lead = o.items.firstOrNull { a -> ARMOR.any { it.name == a.name } } ?: o.items.firstOrNull()
    when {
        lead == null -> "${o.gp} GP"
        else -> lead.counted + if (o.items.size > 1) ", etc." else ""
    }
}

/** A source of skill picks while building: the class's list, a race trait, a typed-in background. */
data class SkillPool(val key: String, val label: String, val count: Int, val from: List<Skill>)

/** What an ability score may be, typed in or edited (the rules' 1 to 30). */
val SCORE_RANGE = 1..30

/** What max HP may be, typed in or edited. */
val HP_RANGE = 1..999

fun validScore(v: Int): Boolean = v in SCORE_RANGE

fun validHp(v: Int): Boolean = v in HP_RANGE

/** Mechanical hooks for a race or subrace not in the SRD. */
data class CustomRace(
    val asi: Map<Ability, Int> = emptyMap(),
    val speed: Int? = null,
    val hpPerLevel: Int = 0,
    val skillCount: Int = 0,
    val extraLanguages: Int = 0,
    val training: List<String> = emptyList(),
)

/**
 * A character being built. Fields left null follow the suggestion for the class and race,
 * so changing class re-deals the scores until you set them yourself.
 */
data class Draft(
    val name: String = "",
    val className: String = "Fighter",
    val race: String = "Human",
    /** Null takes the race's SRD subrace, the only one there is. */
    val subrace: String? = null,
    /** Mechanical hooks when [race] or [subrace] isn't in the SRD. */
    val customRace: CustomRace = CustomRace(),
    /** The SRD's Acolyte, or any other background typed in. */
    val background: String = "Acolyte",
    /** Languages for a typed-in background (0 to 4); null keeps the default 2. */
    val customBackgroundLanguages: Int? = null,
    /** Tool proficiencies for a typed-in background. */
    val customBackgroundTools: List<String> = emptyList(),
    val level: Int = 1,
    val base: Map<Ability, Int>? = null,
    /** How [base] was made, to show: "standard array", "point buy", "rolled". */
    val baseMethod: String = "suggested",
    /** Where the race's +1s of your choice go (Half-Elf); null follows the class. */
    val raceChoice: Set<Ability>? = null,
    val picks: Map<String, Set<Skill>> = emptyMap(),
    val expertise: Set<Skill> = emptySet(),
    /** Worn from the class's starting equipment (see [dressed]), never picked freely. */
    val armor: String = "No armor",
    val shield: Boolean = false,
    /** Which starting-equipment option, A = 0, for the class and the background. */
    val classGear: Int = 0,
    val backgroundGear: Int = 0,
    /** What each "of your choice" item became, by its generic name ("Holy Symbol" → Amulet). */
    val gearPicks: Map<String, GearItem> = emptyMap(),
    val fightingStyle: String? = null,
    /** Starting feats (e.g. from a custom race or DM bonus), with their mechanical hooks. */
    val startingFeats: List<Feat> = emptyList(),
    /** High Elf Cantrip: one wizard cantrip. */
    val raceCantrip: String? = null,
    val cantrips: Set<String> = emptySet(),
    /** Spells prepared, or known; a Wizard's are the spellbook. */
    val prepared: Set<String> = emptySet(),
    /** Beyond Common and the race's own. */
    val languages: Set<String> = emptySet(),
    /** Null takes the SRD's subclass for the class, once the class has one. */
    val subclass: String? = null,
    /** Optional spellcasting progression for a non-SRD subclass (e.g. 1/3 caster). */
    val casterOverride: Caster? = null,
    /** Optional casting ability for a non-SRD spellcasting subclass. */
    val spellAbilityOverride: Ability? = null,
    /**
     * Final scores typed in, for a character made elsewhere: they replace base and racial
     * increases (already in, no cap at 20). Null works them out.
     */
    val manualScores: Map<Ability, Int>? = null,
    /** Max HP typed in, for a character made elsewhere. Null works it out. */
    val manualHp: Int? = null,
) {
    val cls: ClassInfo? get() = classInfo(className)
    val raceInfo: RaceInfo? get() = raceInfo(race)
    val subraceInfo: SubraceInfo? get() = raceInfo?.let { r -> r.subrace(subrace) ?: r.subraces.firstOrNull().takeIf { subrace == null } }
    val subraceName: String get() = subraceInfo?.name ?: subrace.orEmpty()
    /** True when the base race is SRD, and the user typed a non-SRD subrace. */
    val hasCustomSubrace: Boolean get() = raceInfo != null && !subrace.isNullOrBlank() && subraceInfo == null
    /** True when either the race or its subrace isn't in the SRD. */
    val usesCustomRace: Boolean get() = raceInfo == null || hasCustomSubrace
    val backgroundInfo: BackgroundInfo? get() = backgroundInfo(background)
    val armorInfo: Armor get() = ARMOR.find { it.name == armor } ?: ARMOR.first()
    val speed: Int get() = ((if (usesCustomRace) customRace.speed else null) ?: raceInfo?.speed ?: 30) + startingFeats.sumOf { it.speedBonus }
    val initiative: Int get() = mod(Ability.DEX) + startingFeats.sumOf { it.initBonus }
    val effectiveCaster: Caster get() = casterOverride ?: cls?.caster ?: Caster.None

    val baseScores: Map<Ability, Int> get() = base ?: suggestedScores(cls)
    val raceChoiceOrSuggested: Set<Ability> get() = raceChoice ?: suggestedRaceChoice(cls, raceInfo)

    /** The race's and subrace's increases, the +1s of your choice, and any starting feat increases. */
    val racialBonus: Map<Ability, Int>
        get() = Ability.entries.associateWith { a ->
            (raceInfo?.asi?.get(a) ?: 0) +
                (subraceInfo?.asi?.get(a) ?: 0) +
                (if (a in raceChoiceOrSuggested) 1 else 0) +
                (if (usesCustomRace) customRace.asi[a] ?: 0 else 0) +
                startingFeats.sumOf { it.asi[a] ?: 0 }
        }.filterValues { it > 0 }

    /** Typed in, or base plus racial increases no higher than 20. */
    val scores: Map<Ability, Int>
        get() = manualScores?.let { m -> Ability.entries.associateWith { a -> m[a] ?: 10 } }
            ?: Ability.entries.associateWith { a -> ((baseScores[a] ?: 10) + (racialBonus[a] ?: 0)).coerceAtMost(20) }

    fun mod(a: Ability): Int = Math.floorDiv((scores[a] ?: 10) - 10, 2)

    val pools: List<SkillPool>
        get() = buildList {
            cls?.let { add(SkillPool("class", it.name, it.skillCount, it.skillChoices)) }
            val raceSkillCount = (raceInfo?.skillChoices ?: 0) + (if (usesCustomRace) customRace.skillCount else 0)
            if (raceSkillCount > 0) add(SkillPool("race", race.ifBlank { "Race" }, raceSkillCount, Skill.entries))
            backgroundInfo?.takeIf { it.custom }?.let { add(SkillPool("background", "Background", 2, Skill.entries)) }
        }

    /** Skills the race, background and starting feats train outright. */
    val fixedSkills: Set<Skill>
        get() = (raceInfo?.skills ?: emptySet()) +
            (backgroundInfo?.skills ?: emptySet()) +
            startingFeats.flatMap { it.skills + it.expertise }

    /** Every skill trained, fixed or picked. */
    val trained: Set<Skill>
        get() = fixedSkills + pools.flatMap { picks[it.key] ?: emptySet() }

    /** Expertise slots open at this level, by the class's table. */
    val expertiseCount: Int get() = cls?.expertise?.filterKeys { it <= level }?.values?.sum() ?: 0

    val hpPerLevelBonus: Int get() = (subraceInfo?.hpPerLevel ?: 0) + (if (usesCustomRace) customRace.hpPerLevel else 0) + startingFeats.sumOf { it.hpPerLevel }

    /** Common and the race's language, known outright. */
    val knownLanguages: List<String> get() = listOf("Common") + raceInfo?.languages.orEmpty()

    /** Languages granted by the chosen background (custom backgrounds default to 2 and can be set 0..4). */
    val backgroundLanguageCount: Int
        get() = when {
            backgroundInfo == null -> 0
            backgroundInfo!!.custom -> (customBackgroundLanguages ?: backgroundInfo!!.languages).coerceIn(0, 4)
            else -> backgroundInfo!!.languages
        }

    /** Languages of your choice: the background's, the race's and the subrace's extra. */
    val languagesToPick: Int
        get() = backgroundLanguageCount +
            (raceInfo?.extraLanguages ?: 0) +
            (subraceInfo?.extraLanguages ?: 0) +
            (if (usesCustomRace) customRace.extraLanguages else 0)

    /** Full hit die at 1st level; the fixed average for each level after. Never less than 1 a level. */
    val maxHp: Int
        get() {
            manualHp?.let { return it }
            val die = cls?.hitDie ?: 8
            val con = mod(Ability.CON)
            val first = maxOf(1, die + con) + hpPerLevelBonus
            val rest = (level - 1) * (maxOf(1, (cls?.averageHit ?: 5) + con) + hpPerLevelBonus)
            return first + rest
        }

    val ac: Int get() = armorClass(armorInfo, shield, scores, cls) + startingFeats.sumOf { it.acBonus }

    /** What still needs choosing, in words; empty when the character can be made. */
    val missing: List<String>
        get() = buildList {
            if (name.isBlank()) add("a name")
            if (race.isBlank()) add("a race")
            if (background.isBlank()) add("a background")
            pools.forEach { p ->
                val n = (picks[p.key] ?: emptySet()).size
                if (n < p.count) add("${p.count - n} ${p.label.lowercase()} skill${if (p.count - n == 1) "" else "s"}")
            }
            if (expertise.size < expertiseCount) add("${expertiseCount - expertise.size} expertise")
            if (manualScores != null && (manualScores.size < Ability.entries.size || !manualScores.values.all(::validScore))) {
                add("scores of ${SCORE_RANGE.first} to ${SCORE_RANGE.last}")
            }
            if (manualHp != null && !validHp(manualHp)) add("HP of ${HP_RANGE.first} to ${HP_RANGE.last}")
        }

    /** Scores from a base method, back on the rules: anything typed in goes, HP too. */
    fun withBase(scores: Map<Ability, Int>, method: String): Draft =
        copy(base = scores, baseMethod = method, manualScores = null, manualHp = null)

    fun classGearOption(gear: Map<String, List<GearOption>>): GearOption? = gear[className]?.getOrNull(classGear)
    fun backgroundGearOption(gear: Map<String, List<GearOption>>): GearOption? = gear[background]?.getOrNull(backgroundGear)

    /** Wears what the class's starting equipment brings: its armor, its shield. */
    fun dressed(gear: Map<String, List<GearOption>>): Draft {
        val names = classGearOption(gear)?.items?.map { it.name }?.toSet() ?: emptySet()
        return copy(armor = ARMOR.find { it.name in names }?.name ?: ARMOR.first().name, shield = "Shield" in names)
    }

    /** The "of your choice" items in the chosen options, still to be (or already) picked; one pick serves both options' of a name. */
    fun gearChoices(gear: Map<String, List<GearOption>>): List<GearItem> =
        listOfNotNull(classGearOption(gear), backgroundGearOption(gear)).flatMap { it.items }.filter { it.choices.isNotEmpty() }.distinctBy { it.name }

    /**
     * The starting equipment from both options, each choice as picked (unpicked, it keeps its
     * generic name); the same thing from each option is one line.
     */
    fun bag(gear: Map<String, List<GearOption>>): List<GearItem> =
        listOfNotNull(classGearOption(gear), backgroundGearOption(gear)).flatMap { it.items }
            .map { item -> gearPicks[item.name]?.takeIf { item.choices.isNotEmpty() }?.copy(count = item.count) ?: item.copy(choices = emptyList()) }
            .groupBy { it.name }.map { (_, same) -> same.first().copy(count = same.sumOf { it.count }) }

    fun gold(gear: Map<String, List<GearOption>>): Int =
        (classGearOption(gear)?.gp ?: 0) + (backgroundGearOption(gear)?.gp ?: 0)

    fun build(gear: Map<String, List<GearOption>> = emptyMap()): Character {
        val t = trained
        val featExp = startingFeats.flatMap { it.expertise }.toSet()
        val items = bag(gear).mapIndexed { i, g -> Item(-1L - i, g.name, g.count, g.weight, "equipment".takeIf { g.inSrd }) }
        val gp = gold(gear)
        return Character(
            name = name.trim(),
            className = className,
            level = level,
            race = race,
            subrace = subraceName,
            background = background.trim(),
            feats = startingFeats,
            training = startingFeats.flatMap { it.training }.distinct(),
            scores = scores,
            saves = (cls?.saves ?: emptySet()) + startingFeats.flatMap { it.saves },
            skills = t.associateWith { if (it in expertise || it in featExp) Training.Expertise else Training.Proficient },
            maxHp = maxHp,
            hp = maxHp,
            wearing = armorInfo.name.takeIf { armorInfo.weight != ArmorWeight.None },
            shield = shield,
            speed = speed,
            bonusHpPerLevel = if (usesCustomRace) customRace.hpPerLevel else 0,
            casterOverride = casterOverride,
            spellAbilityOverride = spellAbilityOverride,
            languages = (knownLanguages + languages.sorted()).distinct(),
            items = items,
            coins = if (gp > 0) mapOf(Coin.GP to gp) else emptyMap(),
        ).withClassSlots(cls, level)
    }
}

/** Rolls 4d6 and drops the lowest, six times. Each entry is the four dice, highest first. */
fun rollScores(random: kotlin.random.Random = kotlin.random.Random.Default): List<List<Int>> =
    List(6) { List(4) { random.nextInt(1, 7) }.sortedDescending() }

fun keptTotal(dice: List<Int>): Int = dice.sortedDescending().take(3).sum()

/** What a level brings, before you choose anything. */
data class LevelPlan(
    val from: Int,
    val to: Int,
    val cls: ClassInfo?,
    val asi: Boolean,
    val expertise: Int,
    val oldSlots: List<Int>,
    val newSlots: List<Int>,
    val oldProficiency: Int,
    val newProficiency: Int,
)

fun Character.levelPlan(): LevelPlan? {
    if (level >= 20) return null
    val cls = classInfo(className)
    val to = level + 1
    return LevelPlan(
        from = level,
        to = to,
        cls = cls,
        asi = cls == null && to in setOf(4, 8, 12, 16, 19) || cls != null && to in cls.asiLevels,
        expertise = cls?.expertise?.get(to) ?: 0,
        oldSlots = slots.map { it.max },
        newSlots = if (effectiveCaster == Caster.None) slots.map { it.max }
        else List(9) { slotsFor(effectiveCaster, to).getOrElse(it) { 0 } },
        oldProficiency = proficiency,
        newProficiency = copy(level = to).proficiency,
    )
}

/**
 * One level up. [hitRoll] is the hit die as rolled (or the average); [raise] is the score
 * increase. A higher CON modifier is worth a hit point for every level, back to the first.
 */
fun Character.levelUp(hitRoll: Int, raise: Map<Ability, Int>, expertise: Set<Skill>): Character {
    val cap = 20
    val cls = classInfo(className)
    val to = (level + 1).coerceAtMost(20)
    val newScores = scores + raise.mapValues { (a, n) -> (score(a) + n).coerceAtMost(maxOf(cap, score(a))) }
    val raised = copy(level = to, scores = newScores)
    val conGain = raised.mod(Ability.CON) - mod(Ability.CON)
    val hpGain = maxOf(1, hitRoll + raised.mod(Ability.CON)) + extraHpPerLevel + conGain * level
    return raised.copy(
        maxHp = maxHp + hpGain,
        hp = (hp + hpGain).coerceAtLeast(0),
        skills = skills + expertise.associateWith { Training.Expertise },
    ).withClassSlots(cls, to)
}

/** The parts of a [Draft] that need the SRD's creation data. */
class Building(val draft: Draft, val made: Creation) {
    val classData: ClassData? get() = made.classes[draft.className]
    val raceData: SpeciesData? get() = made.species[draft.race]
    val backgroundData: BackgroundData? get() = made.backgrounds[draft.background]
    private val levelData: LevelData? get() = classData?.levels?.getOrNull(draft.level - 1)

    val cantripCount: Int get() = levelData?.cantrips ?: 0

    /** A Wizard's spellbook: six 1st-level spells, and two more each level. */
    val spellbook: Boolean get() = draft.className == "Wizard"

    /** Spells to choose: a Wizard's spellbook, a preparer's ability modifier + level, or the class table's spells known. */
    val preparedCount: Int
        get() = when {
            spellbook -> 6 + 2 * (draft.level - 1)
            else -> spellsReady(draft.cls, draft.level, draft.cls?.spellAbility?.let(draft::mod) ?: 0, levelData?.prepared ?: 0)
        }

    /** The highest spell level the class can prepare at this level: its highest slot. */
    val maxSpellLevel: Int get() = slotsFor(draft.cls, draft.level).size

    /** Fighter at 1st, Paladin and Ranger at 2nd, from the class's own styles. */
    val needsFightingStyle: Boolean
        get() = classData?.styles?.isNotEmpty() == true && classData?.levels?.take(draft.level)?.any { it.fightingStyle() } == true

    val fightingStyles: List<String> get() = classData?.styles.orEmpty()

    /** The class's subclass comes at 1st (Cleric, Sorcerer, Warlock), 2nd (Druid, Wizard) or 3rd. */
    val subclassDue: Boolean get() = classData?.let { draft.level >= it.subclassLevel } == true

    val subclass: String? get() = if (subclassDue) draft.subclass ?: classData?.subclass else null

    val feats: List<Feat>
        get() = listOfNotNull(draft.fightingStyle?.takeIf { needsFightingStyle }?.let { Feat(it, "Fighting Style") }) + draft.startingFeats

    /** The class the subrace's cantrip comes from (High Elf: Wizard). */
    val raceCantripFrom: String? get() = draft.subraceInfo?.cantripFrom

    val missing: List<String>
        get() = buildList {
            addAll(draft.missing)
            if (needsFightingStyle && draft.fightingStyle == null) add("a fighting style")
            raceCantripFrom?.takeIf { draft.raceCantrip == null }?.let { add("a ${draft.subraceName} cantrip") }
            if (draft.cantrips.size < cantripCount) add("${cantripCount - draft.cantrips.size} cantrips")
            if (draft.prepared.size < preparedCount) add("${preparedCount - draft.prepared.size} spells")
            val langs = draft.languagesToPick
            if (draft.languages.size < langs) add("${langs - draft.languages.size} language${if (langs - draft.languages.size == 1) "" else "s"}")
        }

    /** The class's training, the race's and the background's, and what's still "of your choice", in words. */
    val training: List<String>
        get() = (classData?.training.orEmpty() + draft.raceInfo?.training.orEmpty() + draft.subraceInfo?.training.orEmpty() +
            (if (draft.usesCustomRace) draft.customRace.training else emptyList()) +
            backgroundData?.tools.orEmpty() +
            (if (draft.backgroundInfo?.custom == true) draft.customBackgroundTools else emptyList()) +
            draft.startingFeats.flatMap { it.training } +
            listOfNotNull(classData?.toolChoice, backgroundData?.toolChoice)).distinct()

    fun build(gear: Map<String, List<GearOption>>): Character {
        val d = draft
        val spells = d.raceInfo?.cantrips.orEmpty() + listOfNotNull(d.raceCantrip?.takeIf { raceCantripFrom != null }) +
            d.cantrips + d.prepared
        return d.build(gear).copy(
            subclass = subclass.orEmpty(),
            feats = feats,
            training = training,
            spells = spells.distinct(),
        )
    }
}
