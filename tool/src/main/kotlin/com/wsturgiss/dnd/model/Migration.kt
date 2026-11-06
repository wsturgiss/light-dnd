package com.wsturgiss.dnd.model

/**
 * Saves made while the tool followed the 2024 rules (SRD 5.2), brought onto the 2014 names
 * (SRD 5.1) it uses now. Runs on every load, so it must leave a 2014 character as it is.
 */
fun Character.to2014(): Character {
    fun rename(n: String) = ARMOR_RENAMED_2014[n] ?: n
    return copy(
        wearing = wearing?.let(::rename),
        items = items.map { it.copy(name = rename(it.name)) },
    )
}

/** Armor the SRD 5.2 named one way and the SRD 5.1 another. */
val ARMOR_RENAMED_2014 = mapOf("Half-Plate Armor" to "Half Plate Armor")
