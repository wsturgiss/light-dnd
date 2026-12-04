package com.wsturgiss.dnd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.wsturgiss.dnd.model.Ability
import com.wsturgiss.dnd.model.Caster
import com.wsturgiss.dnd.model.CustomSpell
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.Slots
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.classInfo
import com.wsturgiss.dnd.model.signed
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/** The ability each class casts with. Classes without spells aren't listed. */
fun castingAbility(className: String): Ability? = when (className) {
    "Bard", "Paladin", "Sorcerer", "Warlock" -> Ability.CHA
    "Cleric", "Druid", "Ranger" -> Ability.WIS
    "Wizard" -> Ability.INT
    else -> null
}

/**
 * Your spells and slots. Tap a slot row to spend one; tap its count to get one
 * back. Shows SRD spells starred in Look up, custom spells added by hand, and any
 * non-SRD spells brought in by an import.
 */
class SpellsScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val srdByName = c.spells.associateWith { Srd.find(lightContext, Kind.Spells, it) }
        val knownSrd = srdByName.values.filterNotNull()
        val customNames = c.customSpells.map { it.name.lowercase() }.toSet()
        val importedOther = c.spells.filter { srdByName[it] == null && it.lowercase() !in customNames }
        val hasAnySpell = knownSrd.isNotEmpty() || c.customSpells.isNotEmpty() || importedOther.isNotEmpty()

        ScrollPage(
            scroll,
            title = "Spells",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ADD, onClick = {
                val filter = c.className.takeIf { classInfo(it)?.caster != Caster.None }
                navigateTo(screenFactory = {
                    EntryListScreen(it, listOf(Kind.Spells), "Add spells", classFilter = filter, pickForSpells = true)
                })
            }),
        ) {
            (c.effectiveSpellAbility ?: castingAbility(c.className))?.let { a ->
                val attack = c.mod(a) + c.proficiency
                Row(Modifier.fillMaxWidth().padding(top = 0.5f.gridUnitsAsDp())) {
                    TapRow(onClick = null, Modifier.weight(1f)) {
                        T("save DC ", Style.Small, dim = true)
                        T("${8 + attack}", Style.MonoBig)
                    }
                    TapRow(onClick = { roll("d20${signed(attack)}", "Spell attack") }, Modifier.weight(1f)) {
                        T("attack ", Style.Small, dim = true)
                        T(signed(attack), Style.MonoBig)
                    }
                }
                T("${a.long} · tap attack to roll", Style.Small, dim = true)
            }

            Section("Slots")
            val levels = c.slots.withIndex().filter { it.value.max > 0 }
            if (levels.isEmpty()) T("No slots. Set them under Sheet › Edit.", Style.Body, dim = true)
            levels.forEach { (i, s) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TapRow(onClick = { setUsed(i, s.used + 1) }, Modifier.weight(1f)) {
                        T(ordinal(i + 1).padEnd(5), Style.Mono)
                        T(pips(s), Style.Mono, maxLines = 1)
                    }
                    TapRow(onClick = { setUsed(i, s.used - 1) }, Modifier.weight(0.45f)) {
                        T("${s.left}/${s.max} +", Style.MonoSmall, dim = true)
                    }
                }
            }

            Section("Known")
            if (!hasAnySpell) {
                T("None yet. + to pick from the SRD or add another spell.", Style.Body, dim = true)
            }
            val srdByLevel = knownSrd.groupBy { it.level ?: 0 }
            val customByLevel = c.customSpells.withIndex().groupBy { it.value.level.coerceIn(0, 9) }
            val allLevels = (srdByLevel.keys + customByLevel.keys).toSortedSet()
            allLevels.forEach { level ->
                T(
                    if (level == 0) "Cantrips" else "${ordinal(level)} level",
                    Style.Small,
                    dim = true,
                    modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()),
                )
                srdByLevel[level].orEmpty().forEach { e ->
                    TapRow(onClick = { openEntry(Kind.Spells, e.name) }) {
                        T(e.name, Style.Body, Modifier.weight(1f), maxLines = 1)
                        T(e.meta.substringAfter(" · ", ""), Style.MonoSmall, dim = true)
                    }
                }
                customByLevel[level].orEmpty().forEach { (idx, spell) ->
                    TapRow(onClick = {
                        navigateTo(
                            screenFactory = { CustomSpellEditorScreen(it, spell.name, spell) },
                            resultCallback = { r ->
                                when (r) {
                                    is CustomSpellEditResult.Saved -> Store.edit { ch ->
                                        ch.copy(customSpells = ch.customSpells.mapIndexed { j, old -> if (j == idx) r.spell else old })
                                    }
                                    CustomSpellEditResult.Removed -> Store.edit { ch ->
                                        ch.copy(customSpells = ch.customSpells.filterIndexed { j, _ -> j != idx })
                                    }
                                }
                            },
                        )
                    }) {
                        Column(Modifier.weight(1f)) {
                            T(spell.name, Style.Body, maxLines = 1)
                            if (spell.note.isNotBlank()) T(spell.note, Style.Small, dim = true, maxLines = 1)
                        }
                        T("custom", Style.MonoSmall, dim = true)
                    }
                }
            }
            if (importedOther.isNotEmpty()) {
                T("Other spells", Style.Small, dim = true, modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()))
                importedOther.forEach { name ->
                    TapRow(onClick = {
                        navigateTo(
                            screenFactory = { CustomSpellEditorScreen(it, name, CustomSpell(name, level = 1), allowRemove = true) },
                            resultCallback = { r ->
                                when (r) {
                                    is CustomSpellEditResult.Saved -> Store.edit { ch ->
                                        ch.copy(spells = ch.spells - name, customSpells = ch.customSpells + r.spell)
                                    }
                                    CustomSpellEditResult.Removed -> Store.edit { ch -> ch.copy(spells = ch.spells - name) }
                                }
                            },
                        )
                    }) {
                        T(name, Style.Body, Modifier.weight(1f), maxLines = 1)
                        T("set level ›", Style.Small, dim = true)
                    }
                }
            }
        }
    }

    /** `[x][x][ ][ ]`: spent on the left, so what's left reads as the empty boxes. */
    private fun pips(s: Slots) = "[x]".repeat(s.used.coerceAtMost(s.max)) + "[ ]".repeat(s.left)

    private fun setUsed(level: Int, used: Int) = Store.edit { c ->
        c.copy(slots = c.slots.mapIndexed { i, s -> if (i == level) s.copy(used = used.coerceIn(0, s.max)) else s })
    }
}
