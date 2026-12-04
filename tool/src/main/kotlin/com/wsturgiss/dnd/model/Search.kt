package com.wsturgiss.dnd.model

/**
 * Smart offline search over SRD entries: normalizes punctuation and possessive prefixes
 * (so "<Wizard>'s Tiny Hut" finds "Tiny Hut"), resolves common 5e rules synonyms ("aoo",
 * "short rest", "death save", "concentration"), and falls back to typo-tolerant fuzzy matching.
 */

private val POSSESSIVE_PREFIX = Regex("""^[a-z]+['’]s\s+""")
private val NON_ALNUM = Regex("""[^a-z0-9\s]+""")
private val SPACES = Regex("""\s+""")

internal fun normalizeQuery(raw: String): String = raw
    .trim()
    .lowercase()
    .replace('’', '\'')
    .replace(POSSESSIVE_PREFIX, "")
    .replace(NON_ALNUM, " ")
    .replace(SPACES, " ")
    .trim()

private fun compact(s: String): String = normalizeQuery(s).replace(" ", "")

/** Common tabletop terms mapped to the SRD 5.1 entry names that explain them. */
val SEARCH_SYNONYMS: List<Pair<Set<String>, Pair<Kind, String>>> = listOf(
    setOf("aoo", "opportunity attack", "attack of opportunity", "grapple", "grappling", "shove", "shoving", "crit", "critical", "critical hit", "two weapon", "two-weapon", "dual wield") to (Kind.Rules to "Making an Attack"),
    setOf("dash", "disengage", "dodge", "help", "hide", "ready", "search", "use an object", "bonus action", "reaction") to (Kind.Rules to "Actions in Combat"),
    setOf("adv", "dis", "advantage", "disadvantage") to (Kind.Rules to "Advantage and Disadvantage"),
    setOf("concentration", "ritual", "verbal", "somatic", "material", "components", "spell save", "spell attack", "bonus action spell", "casting time") to (Kind.Rules to "Casting a Spell"),
    setOf("spell slot", "spell slots", "cantrip", "cantrips", "prepared", "spells known") to (Kind.Rules to "What Is a Spell?"),
    setOf("short rest", "long rest", "hit dice", "hit die", "sleep") to (Kind.Rules to "Resting"),
    setOf("death save", "death saves", "dying", "stabilize", "temp hp", "temporary hp", "resistance", "vulnerability", "knocking out", "instant death", "0 hp") to (Kind.Rules to "Damage and Healing"),
    setOf("initiative", "surprise", "surprised", "turn", "round", "combat order") to (Kind.Rules to "The Order of Combat"),
    setOf("falling", "fall damage", "suffocating", "suffocate", "darkvision", "dim light", "darkness", "obscured", "vision", "blindsight", "truesight") to (Kind.Rules to "The Environment"),
    setOf("difficult terrain", "prone", "jumping", "jump", "climbing", "climb", "swimming", "swim", "crawling", "crawl", "squeeze", "squeezing") to (Kind.Rules to "Movement and Position"),
    setOf("attune", "attunement", "magic item") to (Kind.Rules to "Attunement"),
    setOf("potion", "scroll", "command word", "charges") to (Kind.Rules to "Activating an Item"),
    setOf("don", "doff", "donning", "doffing", "armor", "shield", "wear armor") to (Kind.Rules to "Wearing and Wielding Items"),
    setOf("passive", "passive perception", "contest", "group check", "working together") to (Kind.Rules to "Ability Checks"),
    setOf("gold", "silver", "copper", "platinum", "electrum", "coins", "currency") to (Kind.Rules to "Standard Exchange Rates"),
    setOf("half cover", "three quarters cover", "total cover") to (Kind.Rules to "Cover"),
    setOf("exhausted", "exhaustion") to (Kind.Conditions to "Exhaustion"),
    setOf("grappled") to (Kind.Conditions to "Grappled"),
)

/** Curated table-side rules for the Quick rules & help screen (every entry exists in the SRD 5.1). */
data class QuickRule(val label: String, val detail: String, val kind: Kind, val entryName: String)

val QUICK_RULES: List<QuickRule> = listOf(
    QuickRule("Actions in combat", "Dash, Disengage, Dodge, Help, Hide, Ready", Kind.Rules, "Actions in Combat"),
    QuickRule("Making an attack", "Attack rolls, grapple, shove, opportunity attacks", Kind.Rules, "Making an Attack"),
    QuickRule("Advantage & disadvantage", "Two d20s, cancelling out", Kind.Rules, "Advantage and Disadvantage"),
    QuickRule("Damage, dying & healing", "Death saves, temp HP, resistance, 0 HP", Kind.Rules, "Damage and Healing"),
    QuickRule("Resting", "Short & long rests, spending Hit Dice", Kind.Rules, "Resting"),
    QuickRule("Casting a spell", "Concentration, rituals, components, targets", Kind.Rules, "Casting a Spell"),
    QuickRule("Movement & position", "Difficult terrain, prone, squeezing", Kind.Rules, "Movement and Position"),
    QuickRule("Cover", "Half, three-quarters, and total cover", Kind.Rules, "Cover"),
    QuickRule("Exhaustion", "Levels 1 to 6 and recovery", Kind.Conditions, "Exhaustion"),
)

/** Short book-chapter pointer shown on a 0-found search so a player knows where to flip. */
fun bookPointer(kinds: List<Kind>): String = when (kinds.singleOrNull()) {
    Kind.Spells -> "Spells are in Ch. 11 of the Player's Handbook."
    Kind.Feats -> "Feats are in Ch. 6 of the Player's Handbook."
    Kind.Backgrounds -> "Backgrounds are in Ch. 4 of the Player's Handbook."
    Kind.Races -> "Races and subraces are in Ch. 2 of the Player's Handbook."
    Kind.Features -> "Classes and subclasses are in Ch. 3 of the Player's Handbook."
    Kind.Equipment -> "Weapons, armor and gear are in Ch. 5 of the Player's Handbook."
    Kind.Monsters -> "Monsters are in the Monster Manual (and PHB Appendix D)."
    Kind.MagicItems -> "Magic items are in the Dungeon Master's Guide."
    Kind.Conditions -> "Conditions are in Appendix A of the Player's Handbook."
    Kind.Rules -> "Core play rules are in Ch. 7–10 of the Player's Handbook."
    null -> "PHB: Races Ch. 2 · Classes Ch. 3 · Backgrounds Ch. 4 · Gear Ch. 5 · Feats Ch. 6 · Spells Ch. 11."
}

/**
 * Searches [all] with ranked tiers:
 * 1. Name starts with query (raw or possessive-stripped normalized)
 * 2. Name contains query, or contains every query word
 * 3. Synonym hits for common tabletop terms
 * 4. Body text mentions query (3+ chars)
 * 5. Typo-tolerant fuzzy name matches (when exact/name hits are sparse)
 */
fun searchEntries(all: List<Pair<Kind, Entry>>, query: String): List<Pair<Kind, Entry>> {
    val raw = query.trim()
    if (raw.isEmpty()) return emptyList()
    val norm = normalizeQuery(raw)
    val normCompact = norm.replace(" ", "")
    val tokens = norm.split(" ").filter { it.isNotEmpty() }

    val seen = LinkedHashSet<Pair<Kind, Entry>>()
    fun addAll(items: Iterable<Pair<Kind, Entry>>) {
        for (item in items) seen.add(item)
    }

    // 1. Name starts with raw or normalized query
    addAll(all.filter { (_, e) ->
        e.name.startsWith(raw, ignoreCase = true) ||
            (norm.isNotEmpty() && normalizeQuery(e.name).startsWith(norm)) ||
            (normCompact.length >= 4 && compact(e.name).startsWith(normCompact))
    })

    // 2. Name contains query, or contains all query tokens
    addAll(all.filter { (_, e) ->
        val ename = normalizeQuery(e.name)
        e.name.contains(raw, ignoreCase = true) ||
            (norm.isNotEmpty() && ename.contains(norm)) ||
            (normCompact.length >= 4 && compact(e.name).contains(normCompact)) ||
            (tokens.size >= 2 && tokens.all { t -> ename.contains(t) })
    })

    // 3. Common rules synonyms
    val rawLower = raw.lowercase()
    val synTargets = SEARCH_SYNONYMS
        .filter { (terms, _) -> terms.any { term -> term == rawLower || term == norm || (rawLower.length >= 3 && (term.startsWith(rawLower) || rawLower.contains(term))) } }
        .map { it.second }
        .toSet()
    if (synTargets.isNotEmpty()) {
        addAll(all.filter { (k, e) -> (k to e.name) in synTargets })
    }

    // 4. Body text mention (for queries of 3+ chars)
    if (raw.length >= 3) {
        addAll(all.filter { (_, e) ->
            e.body.contains(raw, ignoreCase = true) || (norm.length >= 3 && norm != rawLower && e.body.contains(norm, ignoreCase = true))
        })
    }

    // 5. Fuzzy typo tolerance against entry names when no name/synonym hit was found
    if (seen.isEmpty() && normCompact.length >= 4) {
        val maxDist = if (normCompact.length >= 6) 2 else 1
        val fuzzy = all.mapNotNull { pair ->
            val nameCompact = compact(pair.second.name)
            val wholeDist = levenshtein(normCompact, nameCompact, maxDist)
            val wordDist = normalizeQuery(pair.second.name).split(" ")
                .filter { it.length >= 4 }
                .minOfOrNull { w -> levenshtein(normCompact, w, maxDist) } ?: Int.MAX_VALUE
            val best = minOf(wholeDist, wordDist)
            if (best <= maxDist) best to pair else null
        }.sortedWith(compareBy({ it.first }, { it.second.second.name })).take(8).map { it.second }
        addAll(fuzzy)
    }

    return seen.toList()
}

/** Bounded Levenshtein edit distance; returns [limit] + 1 if distance exceeds [limit]. */
internal fun levenshtein(a: String, b: String, limit: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
    if (a == b) return 0
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        var rowMin = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            val v = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            curr[j] = v
            if (v < rowMin) rowMin = v
        }
        if (rowMin > limit) return limit + 1
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[b.length]
}
