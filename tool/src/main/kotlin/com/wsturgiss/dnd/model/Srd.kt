package com.wsturgiss.dnd.model

import com.thelightphone.sdk.SealedLightContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

/** One SRD entry as `data/build_srd.py` writes it. */
@Serializable
data class Entry(
    @SerialName("n") val name: String,
    @SerialName("m") val meta: String,
    @SerialName("b") val body: String,
    /** Spell level, 0 for cantrips. */
    @SerialName("l") val level: Int? = null,
    /** Classes that can cast it. */
    @SerialName("c") val classes: List<String> = emptyList(),
    /** Monster challenge rating. */
    @SerialName("cr") val cr: Double? = null,
    /** Equipment weight in pounds. */
    @SerialName("w") val weight: Double? = null,
) {
    /** Extracts the text under `# <heading>` up to the next `# ` heading, or null if absent. */
    fun section(heading: String): String? {
        val lines = body.lines()
        val start = lines.indexOfFirst { it.startsWith("# ") && it.drop(2).trim().equals(heading, ignoreCase = true) }
        if (start < 0) return null
        val end = ((start + 1) until lines.size).firstOrNull { lines[it].startsWith("# ") } ?: lines.size
        return lines.subList(start + 1, end).joinToString("\n").trim().takeIf { it.isNotEmpty() }
    }
}

enum class Kind(val file: String, val label: String, val one: String) {
    Spells("spells", "Spells", "spell"),
    Monsters("monsters", "Monsters", "monster"),
    Conditions("conditions", "Conditions", "condition"),
    MagicItems("magic-items", "Magic items", "magic item"),
    Equipment("equipment", "Equipment", "item"),
    Races("races", "Races", "race"),
    Backgrounds("backgrounds", "Backgrounds", "background"),
    Feats("feats", "Feats", "feat"),
    Features("features", "Class features", "class feature"),
    Rules("rules", "Rules", "rule"),
    ;

    companion object {
        fun ofFile(file: String?): Kind? = if (file == "species") Races else entries.find { it.file == file }
    }
}

/** The bundled SRD 5.1 (2014 rules), loaded a list at a time on first use and kept for the life of the process. */
object Srd {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<Kind, List<Entry>>()
    @Volatile private var gear: Map<String, List<GearOption>>? = null
    @Volatile private var made: Creation? = null

    /** What the character builder and Level up choose from (see `data/build_srd.py`, `creation`). */
    fun creation(context: SealedLightContext): Creation = made ?: json
        .decodeFromString<Creation>(context.readAsset("srd/creation.json").decodeToString())
        .also { made = it }

    /** Starting-equipment options by class or background name, in book order (A, B, C). */
    fun startingGear(context: SealedLightContext): Map<String, List<GearOption>> = gear ?: json
        .decodeFromString<Map<String, List<GearOption>>>(context.readAsset("srd/starting-gear.json").decodeToString())
        .also { gear = it }

    fun load(context: SealedLightContext, kind: Kind): List<Entry> = cache.getOrPut(kind) {
        json.decodeFromString(context.readAsset("srd/${kind.file}.json").decodeToString())
    }

    fun find(context: SealedLightContext, kind: Kind, name: String): Entry? =
        load(context, kind).find { it.name.equals(name, ignoreCase = true) }

    /**
     * Ranked search across [kinds]: name prefix, name/token contains, common rules synonyms,
     * body mentions, and typo-tolerant fuzzy name fallback.
     */
    fun search(context: SealedLightContext, kinds: List<Kind>, query: String): List<Pair<Kind, Entry>> {
        if (query.isBlank()) return emptyList()
        val all = kinds.flatMap { k -> load(context, k).map { k to it } }
        return searchEntries(all, query)
    }
}
