package com.wsturgiss.dnd.model

/**
 * Saves made while the tool followed the 2024 rules (SRD 5.2), brought onto the 2014 names
 * (SRD 5.1) it uses now. Runs on every load, so it must leave a 2014 character as it is.
 *
 * Species became race when the save was read (see [Character.race]). A 2024 species with no
 * SRD 5.1 race (Goliath, Orc) keeps its name as typed; the sheet says it isn't in the SRD.
 * A lineage becomes the subrace when it names one ("Elven Lineage: High Elf" → High Elf);
 * any other lineage moves to the notes, so nothing is lost.
 */
fun Character.to2014(): Character {
    fun rename(n: String) = ARMOR_RENAMED_2014[n] ?: n
    val renamed = copy(
        wearing = wearing?.let(::rename),
        items = items.map { it.copy(name = rename(it.name)) },
    )
    if (!subrace.contains(": ")) return renamed
    val named = choiceName(subrace)
    return if (raceInfo(race)?.subrace(named) != null) renamed.copy(subrace = named)
    else renamed.copy(subrace = "", notes = listOf(notes, "2024 lineage: $subrace").filter { it.isNotBlank() }.joinToString("\n\n"))
}

/** Armor the SRD 5.2 named one way and the SRD 5.1 another. */
val ARMOR_RENAMED_2014 = mapOf("Half-Plate Armor" to "Half Plate Armor")
