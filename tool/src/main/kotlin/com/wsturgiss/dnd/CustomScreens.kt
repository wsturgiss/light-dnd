package com.wsturgiss.dnd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.wsturgiss.dnd.model.Ability
import com.wsturgiss.dnd.model.CustomFeature
import com.wsturgiss.dnd.model.CustomRace
import com.wsturgiss.dnd.model.CustomSpell
import com.wsturgiss.dnd.model.Feat
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.Recovery
import com.wsturgiss.dnd.model.Skill
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.Use
import com.wsturgiss.dnd.model.UseScale
import com.wsturgiss.dnd.model.bonusLabel
import com.wsturgiss.dnd.model.signed
import com.wsturgiss.dnd.ui.KeyValueRow
import com.wsturgiss.dnd.ui.Markup
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/**
 * Picks ability score increases for a custom race, subrace, or feat. Each tap raises an ability
 * by 1 up to [maxPerAbility] and [maxTotal], then wraps back to 0.
 */
class AsiPickScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: Map<Ability, Int>,
    private val maxPerAbility: Int = 2,
    private val maxTotal: Int = 4,
    private val note: String = "Tap an ability to cycle +1, +2, or clear.",
) : DndScreen<Map<Ability, Int>>(sealedActivity) {

    private var bonus by mutableStateOf(initial.filterValues { it > 0 })

    @Composable
    override fun Content() {
        val total = bonus.values.sum()
        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ACCEPT, contentDescription = "Done", onClick = { goBack(bonus) }),
        ) {
            T(note, Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            T(
                if (total == 0) "None  (up to +$maxTotal total)" else "${bonusLabel(bonus)}  ($total/$maxTotal)",
                Style.MonoSmall,
                dim = total == 0,
                modifier = Modifier.padding(bottom = 0.4f.gridUnitsAsDp()),
            )
            Ability.entries.forEach { a ->
                val v = bonus[a] ?: 0
                TapRow(onClick = {
                    val next = v + 1
                    bonus = if (next <= maxPerAbility && total - v + next <= maxTotal) bonus + (a to next) else bonus - a
                }) {
                    T(a.short + "  ", Style.Mono)
                    T(a.long, Style.Body, Modifier.weight(1f))
                    T(if (v > 0) "+$v" else "—", Style.Mono, dim = v == 0)
                }
            }
            if (bonus.isNotEmpty()) {
                TapRow(onClick = { bonus = emptyMap() }, Modifier.padding(top = 0.6f.gridUnitsAsDp())) {
                    T("Clear all", Style.Body, Modifier.weight(1f))
                }
            }
        }
    }
}

sealed interface UseEditResult {
    data class Saved(val use: Use) : UseEditResult
    data object Removed : UseEditResult
}

/**
 * Creates or edits a limited use: fixed or scaled by proficiency, ability modifier, or level,
 * with a rest recovery and optional point-pool spending.
 */
class UseEditorScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: Use?,
    private val defaultName: String = "",
    private val allowRemove: Boolean = initial != null,
) : DndScreen<UseEditResult>(sealedActivity) {

    private var name by mutableStateOf(initial?.name ?: defaultName)
    private var scale by mutableStateOf(initial?.scale ?: UseScale.Fixed)
    private var max by mutableStateOf(initial?.max?.takeIf { it > 0 } ?: 1)
    private var recovery by mutableStateOf(initial?.recovery ?: Recovery.Long)
    private var pool by mutableStateOf(initial?.pool ?: false)

    private val scales = UseScale.entries.map { Option(it.label) }
    private val recoveries = Recovery.entries.map { Option(it.label.replaceFirstChar { c -> c.uppercase() }) }

    @Composable
    override fun Content() {
        val valid = name.isNotBlank() && (scale != UseScale.Fixed || max > 0)
        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(
                LightIcons.ACCEPT,
                contentDescription = "Save",
                onClick = if (valid) ({
                    goBack(
                        UseEditResult.Saved(
                            Use(
                                name = name.trim(),
                                max = if (scale == UseScale.Fixed) max else 1,
                                recovery = recovery,
                                pool = pool,
                                scale = scale,
                            ),
                        ),
                    )
                }) else null,
            ),
        ) {
            KeyValueRow("Name", name.ifBlank { "—" }, {
                askText("Use name", name) { n -> name = n }
            }, valueStyle = Style.Body)
            KeyValueRow("Amount", scale.label, {
                navigateTo(
                    screenFactory = { PickScreen(it, "Amount", scales, scale.ordinal, "Scaled uses follow your sheet as you level up.") },
                    resultCallback = { i -> scale = UseScale.entries[i] },
                )
            }, valueStyle = Style.Body)
            if (scale == UseScale.Fixed) {
                NumberRow("Uses", max, 1..999) { max = it }
            }
            KeyValueRow("Comes back", recovery.label.replaceFirstChar { it.uppercase() }, {
                navigateTo(
                    screenFactory = { PickScreen(it, "Comes back on", recoveries, recovery.ordinal) },
                    resultCallback = { i -> recovery = Recovery.entries[i] },
                )
            }, valueStyle = Style.Body)
            TapRow(onClick = { pool = !pool }) {
                T(if (pool) "[x] " else "[ ] ", Style.Mono, dim = !pool)
                Column(Modifier.weight(1f)) {
                    T("Spend as a pool", Style.Body)
                    T("Ask how many to spend at once, like Lay On Hands.", Style.Small, dim = true)
                }
            }
            if (allowRemove) {
                Section("Remove")
                TapRow(onClick = { goBack(UseEditResult.Removed) }) {
                    T("Remove use", Style.Body)
                }
            }
        }
    }
}

sealed interface FeatEditResult {
    data class Saved(val feat: Feat) : FeatEditResult
    data object Removed : FeatEditResult
}

/**
 * Creates or edits a feat. Starts simple — just Name and a short reminder — and only reveals
 * the sheet bonuses you choose to attach via "Add a sheet bonus".
 */
class FeatEditorScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: Feat?,
    defaultName: String = "",
    private val allowRemove: Boolean = initial != null,
) : DndScreen<FeatEditResult>(sealedActivity) {

    private var name by mutableStateOf(initial?.name ?: defaultName)
    private var note by mutableStateOf(initial?.note.orEmpty())
    private var asi by mutableStateOf(initial?.asi.orEmpty())
    private var saves by mutableStateOf(initial?.saves.orEmpty())
    private var skills by mutableStateOf(initial?.skills.orEmpty())
    private var expertise by mutableStateOf(initial?.expertise.orEmpty())
    private var training by mutableStateOf(initial?.training.orEmpty())
    private var hpPerLevel by mutableStateOf(initial?.hpPerLevel ?: 0)
    private var initBonus by mutableStateOf(initial?.initBonus ?: 0)
    private var passivePerceptionBonus by mutableStateOf(initial?.passivePerceptionBonus ?: 0)
    private var acBonus by mutableStateOf(initial?.acBonus ?: 0)
    private var speedBonus by mutableStateOf(initial?.speedBonus ?: 0)
    private var use by mutableStateOf(initial?.use)

    private fun editAsi() = navigateTo(
        screenFactory = { AsiPickScreen(it, "Ability score", asi, maxPerAbility = 2, maxTotal = 2) },
        resultCallback = { asi = it },
    )

    private fun editSaves() = navigateTo(
        screenFactory = {
            MultiPickScreen(
                it,
                "Save proficiencies",
                null,
                Ability.entries.map { a -> Option(a.long, a.short) },
                saves.map { a -> a.long }.toSet(),
            )
        },
        resultCallback = { picked -> saves = Ability.entries.filter { it.long in picked }.toSet() },
    )

    private fun editSkills() = navigateTo(
        screenFactory = {
            MultiPickScreen(
                it,
                "Skill proficiencies",
                null,
                Skill.entries.map { s -> Option(s.label, s.ability.short) },
                skills.map { s -> s.label }.toSet(),
            )
        },
        resultCallback = { picked -> skills = Skill.entries.filter { it.label in picked }.toSet() },
    )

    private fun editExpertise() = navigateTo(
        screenFactory = {
            MultiPickScreen(
                it,
                "Skill expertise",
                null,
                Skill.entries.map { s -> Option(s.label, s.ability.short) },
                expertise.map { s -> s.label }.toSet(),
            )
        },
        resultCallback = { picked -> expertise = Skill.entries.filter { it.label in picked }.toSet() },
    )

    private fun editTraining() = askText("Training, comma between", training.joinToString(", "), allowBlank = true) { t ->
        training = t.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun editNumber(label: String, current: Int, range: IntRange, onSet: (Int) -> Unit) = askNumber(
        NumberRequest(title = label, context = "${range.first} to ${range.last}. Set 0 to remove.", initial = current, allowNegative = range.first < 0),
    ) { r -> onSet(r.value.coerceIn(range)) }

    private fun editUse() = navigateTo(
        screenFactory = { UseEditorScreen(it, "Feat use", use, defaultName = name) },
        resultCallback = { r ->
            when (r) {
                is UseEditResult.Saved -> use = r.use
                UseEditResult.Removed -> use = null
            }
        },
    )

    private fun addBonus() {
        val options = listOf(
            Option("Ability score", "e.g. +1 STR or +1 CON"),
            Option("Limited use", "e.g. 1/long rest or PB uses"),
            Option("Initiative", "e.g. +5"),
            Option("HP per level", "e.g. +2 each level"),
            Option("Save proficiency", "e.g. CON or WIS save"),
            Option("Skill proficiency", "one or more skills"),
            Option("Skill expertise", "double proficiency"),
            Option("Passive Perception", "e.g. +5"),
            Option("AC bonus", "e.g. +1"),
            Option("Speed", "e.g. +10 ft"),
            Option("Training", "armor, weapons or tools"),
        )
        navigateTo(
            screenFactory = { PickScreen(it, "Add a sheet bonus", options, null, "Optional. Pick only what changes your numbers.") },
            resultCallback = { i ->
                when (i) {
                    0 -> editAsi()
                    1 -> editUse()
                    2 -> editNumber("Initiative bonus", initBonus, -10..20) { initBonus = it }
                    3 -> editNumber("HP per level", hpPerLevel, -5..10) { hpPerLevel = it }
                    4 -> editSaves()
                    5 -> editSkills()
                    6 -> editExpertise()
                    7 -> editNumber("Passive Perception", passivePerceptionBonus, -10..20) { passivePerceptionBonus = it }
                    8 -> editNumber("AC bonus", acBonus, -10..20) { acBonus = it }
                    9 -> editNumber("Speed bonus (ft)", speedBonus, -30..60) { speedBonus = it }
                    10 -> editTraining()
                }
            },
        )
    }

    @Composable
    override fun Content() {
        val valid = name.isNotBlank()
        val hasAnyBonus = asi.isNotEmpty() || saves.isNotEmpty() || skills.isNotEmpty() || expertise.isNotEmpty() ||
            training.isNotEmpty() || hpPerLevel != 0 || initBonus != 0 || passivePerceptionBonus != 0 ||
            acBonus != 0 || speedBonus != 0 || use != null

        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(
                LightIcons.ACCEPT,
                contentDescription = "Save",
                onClick = if (valid) ({
                    goBack(
                        FeatEditResult.Saved(
                            Feat(
                                name = name.trim(),
                                note = note.trim(),
                                asi = asi.filterValues { it > 0 },
                                saves = saves,
                                skills = skills,
                                expertise = expertise,
                                training = training,
                                hpPerLevel = hpPerLevel,
                                initBonus = initBonus,
                                passivePerceptionBonus = passivePerceptionBonus,
                                acBonus = acBonus,
                                speedBonus = speedBonus,
                                use = use,
                            ),
                        ),
                    )
                }) else null,
            ),
        ) {
            KeyValueRow("Name", name.ifBlank { "—" }, { askText("Feat name", name) { name = it } }, valueStyle = Style.Body)
            TapRow(onClick = { askText("Reminder or book page", note, allowBlank = true, singleLine = false) { note = it } }) {
                Column(Modifier.weight(1f)) {
                    T("Reminder", Style.Body)
                    T(note.ifBlank { "Optional: short rule or book page" }, Style.Small, dim = note.isBlank())
                }
                T("›", Style.Heading, dim = true)
            }

            Section("Sheet bonuses")
            if (!hasAnyBonus) {
                T("Optional: attach bonuses that change your sheet numbers.", Style.Small, dim = true)
            }
            if (asi.isNotEmpty()) KeyValueRow("Ability scores", bonusLabel(asi), ::editAsi, valueStyle = Style.MonoSmall)
            if (saves.isNotEmpty()) {
                KeyValueRow("Saves", saves.sortedBy { it.ordinal }.joinToString(" ") { it.short }, ::editSaves, valueStyle = Style.MonoSmall)
            }
            if (skills.isNotEmpty()) {
                KeyValueRow("Skills", skills.sortedBy { it.ordinal }.joinToString(", ") { it.label }, ::editSkills, valueStyle = Style.Small)
            }
            if (expertise.isNotEmpty()) {
                KeyValueRow("Expertise", expertise.sortedBy { it.ordinal }.joinToString(", ") { it.label }, ::editExpertise, valueStyle = Style.Small)
            }
            if (training.isNotEmpty()) KeyValueRow("Training", training.joinToString(", "), ::editTraining, valueStyle = Style.Small)
            if (hpPerLevel != 0) SignedNumberRow("HP per level", hpPerLevel, -5..10) { hpPerLevel = it }
            if (initBonus != 0) SignedNumberRow("Initiative", initBonus, -10..20) { initBonus = it }
            if (passivePerceptionBonus != 0) SignedNumberRow("Passive Perception", passivePerceptionBonus, -10..20) { passivePerceptionBonus = it }
            if (acBonus != 0) SignedNumberRow("AC bonus", acBonus, -10..20) { acBonus = it }
            if (speedBonus != 0) SignedNumberRow("Speed (ft)", speedBonus, -30..60) { speedBonus = it }
            use?.let { u ->
                val amt = if (u.scale == UseScale.Fixed) "${u.max}" else u.scale.short
                KeyValueRow("Limited use", "${u.name} ($amt/${u.recovery.short})", ::editUse, valueStyle = Style.Small)
            }
            TapRow(onClick = ::addBonus) {
                T("Add a sheet bonus", Style.Body, Modifier.weight(1f))
                T("+", Style.Heading, dim = true)
            }

            if (allowRemove) {
                Section("Remove")
                TapRow(onClick = { goBack(FeatEditResult.Removed) }) {
                    T("Remove feat", Style.Body)
                }
            }
        }
    }
}

sealed interface CustomSpellEditResult {
    data class Saved(val spell: CustomSpell) : CustomSpellEditResult
    data object Removed : CustomSpellEditResult
}

/** Creates or edits a non-SRD spell: name, level (Cantrip to 9th), and a short reminder. */
class CustomSpellEditorScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: CustomSpell?,
    defaultName: String = "",
    private val allowRemove: Boolean = initial != null,
) : DndScreen<CustomSpellEditResult>(sealedActivity) {

    private var name by mutableStateOf(initial?.name ?: defaultName)
    private var level by mutableStateOf(initial?.level ?: 1)
    private var note by mutableStateOf(initial?.note.orEmpty())

    private val levels = listOf(Option("Cantrip")) + (1..9).map { Option("${ordinal(it)} level") }

    @Composable
    override fun Content() {
        val valid = name.isNotBlank()
        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(
                LightIcons.ACCEPT,
                contentDescription = "Save",
                onClick = if (valid) ({
                    goBack(CustomSpellEditResult.Saved(CustomSpell(name.trim(), level.coerceIn(0, 9), note.trim())))
                }) else null,
            ),
        ) {
            KeyValueRow("Name", name.ifBlank { "—" }, { askText("Spell name", name) { name = it } }, valueStyle = Style.Body)
            KeyValueRow("Level", if (level == 0) "Cantrip" else "${ordinal(level)} level", {
                navigateTo(
                    screenFactory = { PickScreen(it, "Spell level", levels, level) },
                    resultCallback = { level = it },
                )
            }, valueStyle = Style.Body)
            TapRow(onClick = { askText("Reminder or book page", note, allowBlank = true, singleLine = false) { note = it } }) {
                Column(Modifier.weight(1f)) {
                    T("Reminder", Style.Body)
                    T(note.ifBlank { "Optional: range, dice, or book page" }, Style.Small, dim = note.isBlank())
                }
                T("›", Style.Heading, dim = true)
            }
            if (allowRemove) {
                Section("Remove")
                TapRow(onClick = { goBack(CustomSpellEditResult.Removed) }) {
                    T("Remove spell", Style.Body)
                }
            }
        }
    }
}

sealed interface CustomFeatureEditResult {
    data class Saved(val feature: CustomFeature) : CustomFeatureEditResult
    data object Removed : CustomFeatureEditResult
}

/** Creates or edits a passive feature, subclass trait, invocation, or maneuver. */
class CustomFeatureEditorScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: CustomFeature?,
    defaultName: String = "",
    private val allowRemove: Boolean = initial != null,
) : DndScreen<CustomFeatureEditResult>(sealedActivity) {

    private var name by mutableStateOf(initial?.name ?: defaultName)
    private var note by mutableStateOf(initial?.note.orEmpty())

    @Composable
    override fun Content() {
        val valid = name.isNotBlank()
        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(
                LightIcons.ACCEPT,
                contentDescription = "Save",
                onClick = if (valid) ({
                    goBack(CustomFeatureEditResult.Saved(CustomFeature(name.trim(), note.trim())))
                }) else null,
            ),
        ) {
            KeyValueRow("Name", name.ifBlank { "—" }, { askText("Feature name", name) { name = it } }, valueStyle = Style.Body)
            TapRow(onClick = { askText("Reminder or book page", note, allowBlank = true, singleLine = false) { note = it } }) {
                Column(Modifier.weight(1f)) {
                    T("Reminder", Style.Body)
                    T(note.ifBlank { "Optional: short rule or book page" }, Style.Small, dim = note.isBlank())
                }
                T("›", Style.Heading, dim = true)
            }
            if (allowRemove) {
                Section("Remove")
                TapRow(onClick = { goBack(CustomFeatureEditResult.Removed) }) {
                    T("Remove feature", Style.Body)
                }
            }
        }
    }
}

/** Secondary traits for a custom race or subrace, tucked one tap down to keep New character short. */
data class CustomRaceExtras(val customRace: CustomRace, val startingFeats: List<Feat>)

class CustomRaceExtrasScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    initial: CustomRace,
    initialFeats: List<Feat>,
) : DndScreen<CustomRaceExtras>(sealedActivity) {

    private var race by mutableStateOf(initial)
    private var feats by mutableStateOf(initialFeats)

    @Composable
    override fun Content() {
        ScrollPage(
            scroll,
            title = title,
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ACCEPT, contentDescription = "Done", onClick = {
                goBack(CustomRaceExtras(race, feats))
            }),
        ) {
            T("Only change what this race or subrace grants.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            NumberRow("Extra skills", race.skillCount, 0..4) { v -> race = race.copy(skillCount = v) }
            NumberRow("Extra languages", race.extraLanguages, 0..4) { v -> race = race.copy(extraLanguages = v) }
            NumberRow("Extra HP / level", race.hpPerLevel, 0..5) { v -> race = race.copy(hpPerLevel = v) }
            KeyValueRow("Training", race.training.joinToString(", ").ifEmpty { "none" }, valueStyle = Style.Small, onClick = {
                askText("Training, comma between", race.training.joinToString(", "), allowBlank = true) { t ->
                    val list = t.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    race = race.copy(training = list)
                }
            })

            Section("Starting feat")
            T("For races that grant a 1st-level feat.", Style.Small, dim = true)
            feats.forEachIndexed { i, f ->
                KeyValueRow(f.name, f.summary().ifEmpty { "edit" }, valueStyle = Style.Small, onClick = {
                    navigateTo(
                        screenFactory = { FeatEditorScreen(it, f.name, f) },
                        resultCallback = { r ->
                            when (r) {
                                is FeatEditResult.Saved -> feats = feats.mapIndexed { j, old -> if (j == i) r.feat else old }
                                FeatEditResult.Removed -> feats = feats.filterIndexed { j, _ -> j != i }
                            }
                        },
                    )
                })
            }
            TapRow(onClick = {
                navigateTo(
                    screenFactory = { FeatEditorScreen(it, "Starting feat", null) },
                    resultCallback = { r -> if (r is FeatEditResult.Saved) feats = feats + r.feat },
                )
            }) {
                T("Add a starting feat", Style.Body, Modifier.weight(1f))
                T("+", Style.Heading, dim = true)
            }
        }
    }
}

/** A label and a signed number that opens the pad with negative allowed, kept within [range]. */
@Composable
fun DndScreen<*>.SignedNumberRow(label: String, value: Int, range: IntRange, context: String = "${range.first} to ${range.last}", onSet: (Int) -> Unit) {
    KeyValueRow(label, if (value == 0) "0" else signed(value), {
        askNumber(NumberRequest(title = label, context = context, initial = value, allowNegative = range.first < 0)) { r ->
            onSet(r.value.coerceIn(range))
        }
    })
}

/**
 * Manages a character's feats: tap any feat to edit its reminder/bonuses or remove it, add a
 * custom feat, or pick one from the SRD.
 */
class FeatsEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val made = Srd.creation(lightContext)

        ScrollPage(scroll, title = "Feats", onBack = { goBack(null) }) {
            if (c.feats.isEmpty()) {
                T("None yet. Add a custom feat, or pick one from the SRD.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            }
            c.feats.forEachIndexed { i, f ->
                val detail = f.summary()
                TapRow(onClick = {
                    navigateTo(
                        screenFactory = { FeatEditorScreen(it, f.name, f) },
                        resultCallback = { r ->
                            when (r) {
                                is FeatEditResult.Saved -> Store.edit { it.withFeatReplaced(i, r.feat) }
                                FeatEditResult.Removed -> Store.edit { it.withFeatRemoved(i) }
                            }
                        },
                    )
                }) {
                    Column(Modifier.weight(1f)) {
                        T(f.name, Style.Body, maxLines = 1)
                        if (detail.isNotEmpty()) T(detail, Style.Small, dim = true, maxLines = 1)
                    }
                    T("›", Style.Heading, dim = true)
                }
            }

            Section("Add")
            TapRow(onClick = {
                navigateTo(
                    screenFactory = { FeatEditorScreen(it, "New feat", null) },
                    resultCallback = { r ->
                        if (r is FeatEditResult.Saved) Store.edit { it.withFeatAdded(r.feat) }
                    },
                )
            }) {
                T("Add a custom feat", Style.Body, Modifier.weight(1f))
                T("+", Style.Heading, dim = true)
            }
            val srdNames = made.feats.values.flatten()
            TapRow(onClick = {
                val styles = made.fightingStyles.toSet()
                navigateTo(
                    screenFactory = {
                        PickScreen(
                            it,
                            "SRD feats",
                            srdNames.map { n -> Option(n, if (n in styles) "Fighting Style" else "Feat") },
                            null,
                            "› to read in full.",
                            Kind.Feats,
                        )
                    },
                    resultCallback = { i ->
                        val picked = srdNames[i]
                        if (Store.character.feats.none { it.name.equals(picked, ignoreCase = true) }) {
                            val note = if (picked in styles) "Fighting Style" else ""
                            Store.edit { it.withFeatAdded(Feat(picked, note)) }
                        }
                    },
                )
            }) {
                T("Add from SRD", Style.Body, Modifier.weight(1f))
                T("›", Style.Heading, dim = true)
            }
        }
    }
}

/** Manages passive custom features (subclass traits, invocations, maneuvers) under Edit. */
class CustomFeaturesEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character

        ScrollPage(scroll, title = "Custom features", onBack = { goBack(null) }) {
            if (c.customFeatures.isEmpty()) {
                T("None yet. Add passive subclass traits, invocations, or maneuvers here.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            }
            c.customFeatures.forEachIndexed { i, f ->
                TapRow(onClick = {
                    navigateTo(
                        screenFactory = { CustomFeatureEditorScreen(it, f.name, f) },
                        resultCallback = { r ->
                            when (r) {
                                is CustomFeatureEditResult.Saved -> Store.edit { ch ->
                                    ch.copy(customFeatures = ch.customFeatures.mapIndexed { j, old -> if (j == i) r.feature else old })
                                }
                                CustomFeatureEditResult.Removed -> Store.edit { ch ->
                                    ch.copy(customFeatures = ch.customFeatures.filterIndexed { j, _ -> j != i })
                                }
                            }
                        },
                    )
                }) {
                    Column(Modifier.weight(1f)) {
                        T(f.name, Style.Body, maxLines = 1)
                        if (f.note.isNotBlank()) T(f.note, Style.Small, dim = true, maxLines = 2)
                    }
                    T("›", Style.Heading, dim = true)
                }
            }
            TapRow(onClick = {
                navigateTo(
                    screenFactory = { CustomFeatureEditorScreen(it, "New feature", null) },
                    resultCallback = { r ->
                        if (r is CustomFeatureEditResult.Saved) Store.edit { ch -> ch.copy(customFeatures = ch.customFeatures + r.feature) }
                    },
                )
            }) {
                T("Add a feature", Style.Body, Modifier.weight(1f))
                T("+", Style.Heading, dim = true)
            }
        }
    }
}

/**
 * Read-only view for a custom feat or custom feature opened from the play Features page,
 * matching SRD [EntryScreen]: dice in the reminder are tappable to roll; editing lives under Edit.
 */
class CustomDetailScreen(
    sealedActivity: SealedLightActivity,
    private val screenTitle: String,
    private val name: String,
    private val meta: String,
    private val body: String,
) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        ScrollPage(scroll, title = screenTitle, onBack = { goBack(null) }) {
            T(name, Style.Banner, Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            if (meta.isNotBlank()) T(meta, Style.Small, dim = true)
            if (body.isNotBlank()) {
                Markup(body, onRoll = { roll(it, name) }, modifier = Modifier.padding(top = 0.8f.gridUnitsAsDp()))
            } else {
                T("No reminder recorded. Edit under Sheet › Edit.", Style.Small, dim = true, modifier = Modifier.padding(top = 0.8f.gridUnitsAsDp()))
            }
        }
    }
}
