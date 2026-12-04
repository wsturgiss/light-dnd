package com.wsturgiss.dnd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightLazyScrollView
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import com.wsturgiss.dnd.model.CLASS_INFO
import com.wsturgiss.dnd.model.Caster
import com.wsturgiss.dnd.model.Entry
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.QUICK_RULES
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.bookPointer
import com.wsturgiss.dnd.ui.GUTTER
import com.wsturgiss.dnd.ui.Markup
import com.wsturgiss.dnd.ui.Page
import com.wsturgiss.dnd.ui.Rule
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/** The SRD 5.1 lists, and a search across all of them. */
class LookupScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        ScrollPage(
            scroll,
            title = "Look up",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.SEARCH, onClick = {
                askText("Search everything") { q ->
                    navigateTo(screenFactory = { EntryListScreen(it, Kind.entries, "Search", initialQuery = q) })
                }
            }),
        ) {
            Spacer(Modifier.height(0.5f.gridUnitsAsDp()))
            Kind.entries.forEach { kind ->
                TapRow(onClick = { navigateTo(screenFactory = { EntryListScreen(it, listOf(kind), kind.label) }) }) {
                    T(kind.label, Style.Heading, Modifier.weight(1f))
                    T(Srd.load(lightContext, kind).size.toString(), Style.MonoSmall, dim = true)
                }
            }
            Rule(Modifier.padding(vertical = 0.8f.gridUnitsAsDp()))
            TapRow(onClick = { navigateTo(screenFactory = { HelpScreen(it) }) }) {
                T("Quick rules & help", Style.Body, Modifier.weight(1f))
                T("›", Style.Heading, dim = true)
            }
            TapRow(onClick = { navigateTo(screenFactory = { AboutScreen(it) }) }) {
                T("About & credits", Style.Body, dim = true)
            }
        }
    }
}

private val CR_BUCKETS = listOf<Pair<String, ClosedFloatingPointRange<Double>?>>(
    "all" to null, "0-1" to 0.0..1.0, "2-4" to 2.0..4.0, "5-10" to 5.0..10.0, "11+" to 11.0..99.0,
)

/**
 * A list of SRD entries with search, and the filters that matter on a phone:
 * class and level for spells, a CR band for monsters.
 *
 * With [pickForBag], tapping an entry puts one in the bag instead of opening it.
 */
class EntryListScreen(
    sealedActivity: SealedLightActivity,
    private val kinds: List<Kind>,
    private val title: String,
    initialQuery: String = "",
    classFilter: String? = null,
    private val pickForBag: Boolean = false,
    private val pickForSpells: Boolean = false,
) : DndScreen<Unit>(sealedActivity) {

    private var query by mutableStateOf(initialQuery)
    private var spellClass by mutableStateOf(classFilter)
    /** -1 for every level. */
    private var spellLevel by mutableStateOf(-1)
    private var crBucket by mutableStateOf(0)
    /** Kept on the screen, like [scroll], so the list is where you left it after opening an entry. */
    private val listScroll = LazyListState()

    private val isSpells get() = kinds == listOf(Kind.Spells)
    private val isMonsters get() = kinds == listOf(Kind.Monsters)

    private fun results(): List<Pair<Kind, Entry>> {
        val base = if (query.isBlank()) kinds.flatMap { k -> Srd.load(lightContext, k).map { k to it } }
        else Srd.search(lightContext, kinds, query)
        return base.filter { (_, e) ->
            (!isSpells || spellClass == null || spellClass in e.classes) &&
                (!isSpells || spellLevel < 0 || e.level == spellLevel) &&
                (!isMonsters || CR_BUCKETS[crBucket].second?.let { r -> (e.cr ?: 0.0) in r } ?: true)
        }
    }

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val list = remember(query, spellClass, spellLevel, crBucket) { results() }
        val starred = save.character.spells.toSet()

        Page(
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.SEARCH, onClick = { askText("Search ${title.lowercase()}", query) { query = it } }),
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = GUTTER.gridUnitsAsDp())) {
                    if (query.isNotBlank()) {
                        TapRow(onClick = { query = "" }) {
                            T("\"$query\"", Style.Body, Modifier.weight(1f), maxLines = 1)
                            T("clear", Style.Small, dim = true)
                        }
                    }
                    if (isSpells) FilterRow()
                    if (isMonsters) {
                        Filter("CR", CR_BUCKETS[crBucket].first) { crBucket = (crBucket + 1) % CR_BUCKETS.size }
                    }
                    if (pickForBag) {
                        TapRow(onClick = {
                            askText("Item name", query) { name ->
                                Store.addItem(name)
                                goBack(null)
                            }
                        }) {
                            T("+ Something else (type a name)", Style.Body)
                        }
                    }
                    if (pickForSpells) {
                        TapRow(onClick = {
                            navigateTo(
                                screenFactory = { CustomSpellEditorScreen(it, "Add a spell", null, defaultName = query.trim()) },
                                resultCallback = { r ->
                                    if (r is CustomSpellEditResult.Saved) {
                                        Store.edit { ch -> ch.copy(customSpells = ch.customSpells + r.spell) }
                                        goBack(null)
                                    }
                                },
                            )
                        }) {
                            T("+ Something else (not in SRD)", Style.Body)
                        }
                    }
                    T("${list.size} found", Style.Small, dim = true)
                    Rule(Modifier.padding(top = 0.3f.gridUnitsAsDp()))
                }
                if (list.isEmpty()) {
                    EmptySearchHelp(Modifier.weight(1f))
                } else {
                    LightLazyScrollView(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = GUTTER.gridUnitsAsDp()),
                        listState = listScroll,
                        uniformItemHeightGridUnits = ROW_UNITS,
                    ) {
                        items(list, key = { "${it.first}/${it.second.name}" }) { (kind, e) ->
                            EntryRow(kind, e, starred = kind == Kind.Spells && e.name in starred)
                        }
                    }
                }
            }
        }
    }

    /** Helpful, offline 0-found state: clear active filters, explain SRD scope, and offer 1-tap custom add. */
    @Composable
    private fun EmptySearchHelp(modifier: Modifier = Modifier) {
        val q = query.trim()
        val hasFilter = (isSpells && (spellClass != null || spellLevel >= 0)) || (isMonsters && crBucket > 0)
        val allKinds = kinds.size > 1
        Column(modifier.padding(horizontal = GUTTER.gridUnitsAsDp(), vertical = 0.6f.gridUnitsAsDp())) {
            if (hasFilter) {
                T("Nothing matched with the current filter.", Style.Body)
                TapRow(onClick = {
                    spellClass = null
                    spellLevel = -1
                    crBucket = 0
                }) {
                    T("Clear filters", Style.Body, Modifier.weight(1f))
                    T("›", Style.Heading, dim = true)
                }
            } else {
                T(
                    if (q.isNotEmpty()) "\"$q\" isn't in the built-in SRD 5.1." else "Nothing here matches.",
                    Style.Body,
                )
                T(
                    bookPointer(kinds),
                    Style.Small,
                    dim = true,
                    modifier = Modifier.padding(top = 0.3f.gridUnitsAsDp(), bottom = 0.6f.gridUnitsAsDp()),
                )
                if (q.isNotEmpty()) {
                    if ((allKinds || Kind.Spells in kinds) && !pickForSpells) {
                        TapRow(onClick = {
                            navigateTo(
                                screenFactory = { CustomSpellEditorScreen(it, "Add a spell", null, defaultName = q) },
                                resultCallback = { r ->
                                    if (r is CustomSpellEditResult.Saved) Store.edit { ch -> ch.copy(customSpells = ch.customSpells + r.spell) }
                                },
                            )
                        }) {
                            T("+ Add \"$q\" as a spell", Style.Body, Modifier.weight(1f), maxLines = 1)
                        }
                    }
                    if (allKinds || Kind.Feats in kinds) {
                        TapRow(onClick = {
                            navigateTo(
                                screenFactory = { FeatEditorScreen(it, "Add a feat", null, defaultName = q) },
                                resultCallback = { r ->
                                    if (r is FeatEditResult.Saved) Store.edit { ch -> ch.withFeatAdded(r.feat) }
                                },
                            )
                        }) {
                            T("+ Add \"$q\" as a feat", Style.Body, Modifier.weight(1f), maxLines = 1)
                        }
                    }
                    if (allKinds || Kind.Features in kinds) {
                        TapRow(onClick = {
                            navigateTo(
                                screenFactory = { CustomFeatureEditorScreen(it, "Add a feature", null, defaultName = q) },
                                resultCallback = { r ->
                                    if (r is CustomFeatureEditResult.Saved) Store.edit { ch -> ch.copy(customFeatures = ch.customFeatures + r.feature) }
                                },
                            )
                        }) {
                            T("+ Add \"$q\" as a feature", Style.Body, Modifier.weight(1f), maxLines = 1)
                        }
                    }
                    if ((Kind.Equipment in kinds || Kind.MagicItems in kinds) && !allKinds && !pickForBag) {
                        TapRow(onClick = { Store.addItem(q); goBack(null) }) {
                            T("+ Add \"$q\" to your bag", Style.Body, Modifier.weight(1f), maxLines = 1)
                        }
                    }
                }
            }
            TapRow(onClick = { navigateTo(screenFactory = { HelpScreen(it) }) }, Modifier.padding(top = 0.4f.gridUnitsAsDp())) {
                T("Quick rules & help", Style.Body, Modifier.weight(1f), dim = true)
                T("›", Style.Heading, dim = true)
            }
        }
    }

    @Composable
    private fun FilterRow() {
        Row(Modifier.fillMaxWidth()) {
            Filter("class", spellClass ?: "all", Modifier.weight(1f)) {
                val casters = CLASS_INFO.filter { it.caster != Caster.None }.map { it.name }
                val mine = Store.character.className.takeIf { it in casters }
                val ordered = listOfNotNull(mine) + casters.filter { it != mine }
                val options = listOf(Option("All classes")) + ordered.map { Option(it) }
                val selected = spellClass?.let { ordered.indexOf(it).takeIf { i -> i >= 0 }?.plus(1) } ?: 0
                navigateTo(
                    screenFactory = { PickScreen(it, "Spell list", options, selected) },
                    resultCallback = { i -> spellClass = if (i == 0) null else ordered[i - 1] },
                )
            }
            Filter("level", if (spellLevel < 0) "all" else if (spellLevel == 0) "cantrip" else spellLevel.toString(), Modifier.weight(1f)) {
                spellLevel = if (spellLevel >= 9) -1 else spellLevel + 1
            }
        }
    }

    @Composable
    private fun Filter(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
        TapRow(onClick = onClick, modifier) {
            T("$label ", Style.Small, dim = true)
            T(value, Style.Mono)
            T(" ›", Style.Mono, dim = true)
        }
    }

    @Composable
    private fun EntryRow(kind: Kind, e: Entry, starred: Boolean) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(ROW_UNITS.gridUnitsAsDp())
                .lightClickable {
                    if (pickForBag) {
                        Store.addItem(e.name, e.weight ?: 0.0, kind.file)
                        goBack(null)
                    } else {
                        openEntry(kind, e.name)
                    }
                },
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(e.name, Style.Body, Modifier.weight(1f), maxLines = 1)
                if (starred) T("*", Style.Mono)
            }
            T(if (kinds.size > 1) "${kind.one} · ${e.meta}" else e.meta, Style.Small, dim = true, maxLines = 1)
        }
    }

    private companion object {
        const val ROW_UNITS = 4.2f
    }
}

/**
 * One SRD entry. Dice in the text roll when tapped. The top-right action does the one
 * thing that fits the kind: star a spell, bag an item. A condition gets a checkbox instead.
 */
class EntryScreen(
    sealedActivity: SealedLightActivity,
    private val kind: Kind,
    private val name: String,
) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val e = remember { Srd.find(lightContext, kind, name) }
        if (e == null) {
            ScrollPage(scroll, title = kind.label, onBack = { goBack(null) }) { T("Not found: $name", Style.Body) }
            return
        }
        val action: LightBarButton? = when (kind) {
            Kind.Spells -> {
                val mine = e.name in c.spells
                LightBarButton.LightIcon(if (mine) LightIcons.STAR else LightIcons.STAR_OUTLINE, onClick = {
                    Store.edit { it.copy(spells = if (mine) it.spells - e.name else it.spells + e.name) }
                })
            }
            Kind.Equipment, Kind.MagicItems -> LightBarButton.LightIcon(LightIcons.ADD, contentDescription = "Add to bag", onClick = {
                Store.addItem(e.name, e.weight ?: 0.0, kind.file)
            })
            else -> null
        }
        val inBag = c.items.find { it.name.equals(e.name, ignoreCase = true) }?.qty

        ScrollPage(scroll, title = kind.label, onBack = { goBack(null) }, action = action) {
            T(e.name, Style.Banner, Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            T(e.meta, Style.Small, dim = true)
            if (kind == Kind.Conditions) {
                val on = e.name in c.conditions
                TapRow(onClick = {
                    Store.edit { it.copy(conditions = if (on) it.conditions - e.name else it.conditions + e.name) }
                }) {
                    T(if (on) "[x] " else "[ ] ", Style.Mono, dim = !on)
                    T("On you", Style.Body)
                }
            }
            when {
                kind == Kind.Spells && e.name in c.spells -> T("* in your spells", Style.MonoSmall)
                inBag != null && (kind == Kind.Equipment || kind == Kind.MagicItems) -> T("x$inBag in your bag", Style.MonoSmall)
            }
            Spacer(Modifier.height(0.8f.gridUnitsAsDp()))
            Markup(e.body, onRoll = { roll(it, e.name) })
        }
    }
}

/** One racial trait extracted from its SRD race entry, with a link to the full race below. */
class RaceTraitScreen(
    sealedActivity: SealedLightActivity,
    private val raceName: String,
    private val traitName: String,
) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val race = remember { Srd.find(lightContext, Kind.Races, raceName) }
        val body = remember { race?.section(traitName) }
        ScrollPage(scroll, title = raceName, onBack = { goBack(null) }) {
            if (race == null || body == null) {
                T("Not found: $traitName", Style.Body)
                return@ScrollPage
            }
            T(traitName, Style.Banner, Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            T("$raceName trait", Style.Small, dim = true)
            Spacer(Modifier.height(0.8f.gridUnitsAsDp()))
            Markup(body, onRoll = { roll(it, traitName) })
            Rule(Modifier.padding(top = 1.2f.gridUnitsAsDp(), bottom = 0.4f.gridUnitsAsDp()))
            TapRow(onClick = { openEntry(Kind.Races, raceName) }) {
                T("Full $raceName entry", Style.Body, Modifier.weight(1f), dim = true)
                T("›", Style.Heading, dim = true)
            }
        }
    }
}

/** Table-side cheat sheet of core SRD 5.1 rules, plus how to add non-SRD content. */
class HelpScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        ScrollPage(scroll, title = "Quick rules & help", onBack = { goBack(null) }) {
            Section("At the table")
            QUICK_RULES.forEach { r ->
                TapRow(onClick = { openEntry(r.kind, r.entryName) }) {
                    Column(Modifier.weight(1f)) {
                        T(r.label, Style.Body, maxLines = 1)
                        T(r.detail, Style.Small, dim = true, maxLines = 1)
                    }
                    T("›", Style.Heading, dim = true)
                }
            }

            Section("Not in the SRD?")
            T(
                "Only the free SRD 5.1 is built in (1 background, 1 general feat, 1 subclass per class, 319 spells).",
                Style.Small,
            )
            T(
                "To add anything from your books: use Spells › + for spells, Bag › + for items, Edit (pencil) for feats, custom features and limited uses, or \"Something else\" when picking a race, subrace, background or subclass.",
                Style.Small,
                modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
            )
            T(
                "PHB chapters: Races Ch. 2 · Classes Ch. 3 · Backgrounds Ch. 4 · Gear Ch. 5 · Feats Ch. 6 · Spells Ch. 11.",
                Style.Small,
                dim = true,
                modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
            )
        }
    }
}

class AboutScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        ScrollPage(scroll, title = "About", onBack = { goBack(null) }) {
            Landscape(Modifier.padding(top = 1f.gridUnitsAsDp()))
            Section("Rules text")
            T(
                "This work includes material taken from the System Reference Document 5.1 (\"SRD 5.1\") by Wizards of " +
                    "the Coast LLC and available at https://dnd.wizards.com/resources/systems-reference-document. " +
                    "The SRD 5.1 is licensed under the Creative Commons Attribution 4.0 International License " +
                    "available at https://creativecommons.org/licenses/by/4.0/legalcode.",
                Style.Small,
            )
            T("Converted from the 5e-bits/5e-database JSON (MIT).", Style.Small, dim = true, modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            Section("Type")
            T("MEK Sans and MEK Dings by MEK.txt (Michael Alexander), mek.gallery. Released CC0.", Style.Small)
            T("Jacquard 24 by Sarah Cadigan-Fried (The Soft Type Project), SIL Open Font License 1.1.", Style.Small, modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            T("PxPlus IBM VGA 8x16 from VileR's Oldschool PC Font Pack, int10h.org, CC BY-SA 4.0.", Style.Small, modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            Section("Look")
            T("After Script Wizards' typewriter character sheets and table-side CLIs.", Style.Small)
        }
    }
}
