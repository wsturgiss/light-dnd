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
import com.wsturgiss.dnd.model.Character
import com.wsturgiss.dnd.model.Creation
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.Use
import com.wsturgiss.dnd.model.featuresTo
import com.wsturgiss.dnd.model.plainName
import com.wsturgiss.dnd.ui.KeyValueRow
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/** Class features up to the character's level, with their levels; the subclass's once it's the SRD's own. */
fun classFeatures(c: Character, made: Creation): List<Pair<Int, String>> {
    val data = made.classes[c.className] ?: return emptyList()
    return data.featuresTo(c.level, withSubclass = c.subclass.isNotEmpty() && c.subclass == data.subclass)
}

/** `[x][x][ ][ ]`, spent on the left, while it fits on a row; past that the count says it alone. */
fun usePips(spent: Int, max: Int): String = if (max > 6) "" else "[x]".repeat(spent.coerceIn(0, max)) + "[ ]".repeat((max - spent).coerceIn(0, max))

/**
 * Everything the character can do that isn't a number: limited uses first (Second Wind, Rage, …),
 * then racial traits, feats, class features, languages and training. Each opens its full rules
 * in Look up. Changed under Sheet › Edit.
 */
class FeaturesScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val made = Srd.creation(lightContext)

        ScrollPage(
            scroll,
            title = "Features",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.PENCIL, onClick = { navigateTo(screenFactory = { EditScreen(it) }) }),
        ) {
            val uses = c.uses
            if (uses.isNotEmpty()) {
                Section("Uses")
                uses.forEach { u -> UseRow(c, u) }
                T("Tap to spend one, the count to get one back. Each comes back as marked under it.", Style.Small, dim = true, modifier = Modifier.padding(top = 0.4f.gridUnitsAsDp()))
            }

            Section(c.race.ifEmpty { "Race" })
            val race = made.species[c.race]
            when {
                c.race.isEmpty() -> T("No race set. Pencil, top right.", Style.Body, dim = true)
                race == null -> T("${c.race} isn't a race in the SRD 5.1. Its traits are in the book; note them under Notes.", Style.Small, dim = true)
                else -> {
                    // the SRD's Human has no named traits; its entry is still worth a tap
                    if (race.traits.isEmpty()) Link(c.race, "race") { openEntry(Kind.Races, c.race) }
                    race.traits.forEach { trait ->
                        Link(trait, null) { navigateTo(screenFactory = { RaceTraitScreen(it, c.race, trait) }) }
                    }
                    if (c.subrace.isNotEmpty()) Link(c.subrace, race.choice) { openEntry(Kind.Races, c.subrace) }
                    else race.choice?.let { T("No ${it.lowercase()} chosen yet.", Style.Small, dim = true) }
                }
            }

            Section("Feats")
            if (c.feats.isEmpty()) T("None recorded.", Style.Body, dim = true)
            c.feats.forEach { f ->
                val detail = f.summary().ifEmpty { null }
                Link(f.name, detail) {
                    if (Srd.find(lightContext, Kind.Feats, f.name) != null) {
                        openEntry(Kind.Feats, f.name)
                    } else {
                        val bonuses = f.copy(note = "").summary()
                        navigateTo(screenFactory = { CustomDetailScreen(it, "Feat", f.name, bonuses.ifEmpty { "Custom feat" }, f.note) })
                    }
                }
            }

            Section("${c.className} ${c.level}")
            if (c.subclass.isNotEmpty()) {
                if (Srd.find(lightContext, Kind.Features, c.subclass) != null) {
                    Link(c.subclass, "subclass") { openEntry(Kind.Features, c.subclass) }
                } else {
                    KeyValueRow(c.subclass, "subclass", null, valueStyle = Style.Small)
                }
            }
            val features = classFeatures(c, made)
            if (features.isEmpty() && c.customFeatures.isEmpty()) T("Nothing for this class in the SRD.", Style.Body, dim = true)
            features.forEach { (level, name) ->
                TapRow(onClick = { openEntry(Kind.Features, name) }) {
                    T(level.toString().padStart(2) + "  ", Style.Mono, dim = true)
                    T(plainName(name), Style.Body, Modifier.weight(1f), maxLines = 1)
                    T("›", Style.Heading, dim = true)
                }
            }
            c.customFeatures.forEach { f ->
                TapRow(onClick = {
                    navigateTo(screenFactory = { CustomDetailScreen(it, "Feature", f.name, "Custom feature", f.note) })
                }) {
                    Column(Modifier.weight(1f)) {
                        T(f.name, Style.Body, maxLines = 1)
                        if (f.note.isNotBlank()) T(f.note, Style.Small, dim = true, maxLines = 2)
                    }
                    T("›", Style.Heading, dim = true)
                }
            }

            Section("Languages")
            T(c.languages.joinToString(", ").ifEmpty { "None recorded." }, Style.Body, dim = c.languages.isEmpty())

            Section("Training")
            T(c.training.joinToString(", ").ifEmpty { "None recorded." }, Style.Small, dim = c.training.isEmpty())
            T("", Style.Small, modifier = Modifier.padding(bottom = 0.5f.gridUnitsAsDp()))
        }
    }

    /**
     * Name over pips on the left, tapped to spend one; count over when it comes back on the right,
     * tapped to get one back. A pool (Lay On Hands) asks how much instead.
     */
    @Composable
    private fun UseRow(c: Character, u: Use) {
        val left = c.left(u)
        if (u.unlimited) {
            KeyValueRow(u.name, "unlimited", null, valueStyle = Style.Small)
            return
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TapRow(onClick = { if (u.pool) spendFromPool(u, left) else Store.edit { it.spend(u.name) } }, Modifier.weight(1f)) {
                Column(Modifier.weight(1f)) {
                    T(u.name, Style.Body, maxLines = 1, dim = left == 0)
                    val pips = if (u.pool) "" else usePips(u.max - left, u.max)
                    T(pips.ifEmpty { if (u.pool) "tap to spend some" else "tap to spend one" }, if (pips.isEmpty()) Style.Small else Style.Mono, dim = pips.isEmpty(), maxLines = 1)
                }
            }
            TapRow(onClick = { if (u.pool) spendFromPool(u, left) else Store.edit { it.spend(u.name, -1) } }, Modifier.weight(0.4f)) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    T(if (u.pool) "$left/${u.max}" else "$left/${u.max} +", Style.Mono)
                    T(u.recovery.short, Style.Small, dim = true, maxLines = 1)
                }
            }
        }
    }

    private fun spendFromPool(u: Use, left: Int) = askNumber(
        NumberRequest(title = u.name, context = "$left of ${u.max} left. ${u.recovery.label.replaceFirstChar { it.uppercase() }} refills it.", actions = listOf("Spend", "Get back")),
    ) { r -> Store.edit { it.spend(u.name, if (r.action == 0) r.value else -r.value) } }

    @Composable
    private fun Link(name: String, detail: String?, onClick: () -> Unit) {
        TapRow(onClick = onClick) {
            T(name, Style.Body, Modifier.weight(1f), maxLines = 1)
            if (detail != null) T("$detail  ", Style.Small, dim = true, maxLines = 1)
            T("›", Style.Heading, dim = true)
        }
    }
}
