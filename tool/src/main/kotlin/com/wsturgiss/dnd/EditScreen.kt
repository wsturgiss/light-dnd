package com.wsturgiss.dnd

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.wsturgiss.dnd.model.Ability
import com.wsturgiss.dnd.model.BACKGROUNDS
import com.wsturgiss.dnd.model.CLASS_INFO
import com.wsturgiss.dnd.model.Caster
import com.wsturgiss.dnd.model.RACES
import com.wsturgiss.dnd.model.classInfo
import com.wsturgiss.dnd.model.slotsFor
import com.wsturgiss.dnd.model.Character
import com.wsturgiss.dnd.model.FULL_CASTER_SLOTS
import com.wsturgiss.dnd.model.HP_RANGE
import com.wsturgiss.dnd.model.SCORE_RANGE
import com.wsturgiss.dnd.model.Skill
import com.wsturgiss.dnd.model.Slots
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.Training
import com.wsturgiss.dnd.model.Use
import com.wsturgiss.dnd.model.UseScale
import com.wsturgiss.dnd.model.resolved
import com.wsturgiss.dnd.model.ruleUses
import com.wsturgiss.dnd.model.signed
import com.wsturgiss.dnd.ui.KeyValueRow
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/**
 * Corrections to the sheet. The builder and Level up keep it right as you play, so the
 * proficiencies and slots sit one tap down, each behind a row that sums them up.
 */
class EditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character

        ScrollPage(scroll, title = "Edit", onBack = { goBack(null) }) {
            Section("Who")
            KeyValueRow("Name", c.name, { askText("Name", c.name) { n -> Store.edit { it.copy(name = n) } } }, valueStyle = Style.Body)
            KeyValueRow("Class", c.className, {
                pick("Class", CLASS_INFO.map { Option(it.name, classLine(it)) }, CLASS_INFO.indexOfFirst { it.name == c.className }) { i ->
                    Store.edit { it.copy(className = CLASS_INFO[i].name) }
                }
            }, valueStyle = Style.Body)
            KeyValueRow("Race", c.race.ifEmpty { "—" }, {
                val options = RACES.map { Option(it.name) } + Option("Something else", "type its name")
                val selected = RACES.indexOfFirst { it.name == c.race }.takeIf { it >= 0 }
                    ?: if (c.race.isNotEmpty()) options.lastIndex else -1
                pick("Race", options, selected) { i ->
                    if (i < RACES.size) {
                        // the race's only SRD subrace comes with it; a race without one has none
                        Store.edit { it.copy(race = RACES[i].name, subrace = RACES[i].subraces.firstOrNull()?.name.orEmpty()) }
                    } else {
                        val typed = c.race.takeIf { r -> RACES.none { it.name == r } }.orEmpty()
                        askText("Race", typed) { n -> Store.edit { it.copy(race = n.trim(), subrace = "") } }
                    }
                }
            }, valueStyle = Style.Body)
            KeyValueRow("Background", c.background.ifEmpty { "—" }, {
                val options = BACKGROUNDS.map { Option(it.name, "in the SRD") } + Option("Something else", "type its name")
                pick("Background", options, BACKGROUNDS.indexOfFirst { it.name == c.background }.takeIf { it >= 0 } ?: if (c.background.isNotEmpty()) options.lastIndex else -1) { i ->
                    if (i < BACKGROUNDS.size) Store.edit { it.copy(background = BACKGROUNDS[i].name) }
                    else askText("Background", c.background.takeIf { b -> BACKGROUNDS.none { it.name == b } }.orEmpty()) { n -> Store.edit { it.copy(background = n.trim()) } }
                }
            }, valueStyle = Style.Body)
            NumberRow("Level", c.level, 1..20) { v -> Store.edit { it.copy(level = v) } }
            if (c.level < 20) {
                KeyValueRow("Level up", "${c.level} → ${c.level + 1}", { navigateTo(screenFactory = { LevelUpScreen(it) }) })
            }

            Section("Scores")
            Ability.entries.forEach { a ->
                NumberRow(a.long, c.score(a), SCORE_RANGE) { v -> Store.edit { it.copy(scores = it.scores + (a to v)) } }
            }

            Section("Combat")
            NumberRow("Max HP", c.maxHp, HP_RANGE) { v -> Store.edit { it.copy(maxHp = v, hp = minOf(it.hp, v)) } }
            KeyValueRow("AC bonus", signed(c.acBonus), {
                askNumber(
                    NumberRequest(
                        title = "AC bonus",
                        context = "AC is ${c.ac}: ${c.wearing ?: "no armor"}${if (c.shield) " and a shield" else ""}" +
                            ", worked out. Add magic armor, rings and the like here.",
                        initial = c.acBonus,
                        allowNegative = true,
                    ),
                ) { r -> Store.edit { it.copy(acBonus = r.value.coerceIn(-10, 20)) } }
            })
            NumberRow("Speed", c.speed, 0..200) { v -> Store.edit { it.copy(speed = v) } }
            SignedNumberRow(
                "Initiative bonus",
                c.initBonus,
                -10..20,
                context = "Initiative is ${signed(c.initiative)} (DEX ${signed(c.mod(Ability.DEX))}). Add subclass or item bonuses here.",
            ) { v -> Store.edit { it.copy(initBonus = v) } }
            SignedNumberRow(
                "HP / level bonus",
                c.bonusHpPerLevel,
                -5..10,
                context = "Extra HP gained on every level up (e.g. a custom race or subclass). Feat HP/level is on each feat.",
            ) { v -> Store.edit { it.copy(bonusHpPerLevel = v) } }

            Section("Proficiencies")
            KeyValueRow(
                "Saves",
                c.saves.sortedBy { it.ordinal }.joinToString(" ") { it.short }.ifEmpty { "none" },
                { navigateTo(screenFactory = { SavesEditScreen(it) }) },
            )
            KeyValueRow(
                "Skills",
                c.skills.count { it.value != Training.None }.let { n -> if (n == 0) "none" else "$n trained" },
                { navigateTo(screenFactory = { SkillsEditScreen(it) }) },
                valueStyle = Style.Body,
            )
            KeyValueRow(
                "Spell slots",
                c.slots.filter { it.max > 0 }.joinToString(" ") { "${it.max}" }.ifEmpty { "none" },
                { navigateTo(screenFactory = { SlotsEditScreen(it) }) },
            )

            Section("Features")
            val made = Srd.creation(lightContext)
            val sd = made.species[c.race]
            val subraceLabel = sd?.choice ?: if (c.subrace.isNotEmpty()) "Subrace" else null
            if (subraceLabel != null) {
                val srdOptions = sd?.options.orEmpty()
                KeyValueRow(subraceLabel, c.subrace.ifEmpty { "—" }, valueStyle = Style.Body, onClick = {
                    val typed = c.subrace.takeIf { it.isNotEmpty() && it !in srdOptions }.orEmpty()
                    val options = srdOptions.map { o -> Option(o, "in the SRD") } +
                        Option("Something else", typed.ifEmpty { "type its name" }) +
                        Option("None")
                    val selected = when {
                        c.subrace.isEmpty() -> options.lastIndex
                        c.subrace in srdOptions -> srdOptions.indexOf(c.subrace)
                        else -> srdOptions.size
                    }
                    navigateTo(
                        screenFactory = {
                            PickScreen(
                                it, subraceLabel, options, selected, null,
                                if (srdOptions.isNotEmpty()) Kind.Races else null,
                                readName = { i -> srdOptions.getOrNull(i).orEmpty() },
                            )
                        },
                        resultCallback = { i ->
                            when {
                                i < srdOptions.size -> Store.edit { it.copy(subrace = srdOptions[i]) }
                                i == srdOptions.size -> askText(subraceLabel, typed) { n -> Store.edit { it.copy(subrace = n.trim()) } }
                                else -> Store.edit { it.copy(subrace = "") }
                            }
                        },
                    )
                })
            }
            KeyValueRow("Subclass", c.subclass.ifEmpty { "—" }, valueStyle = Style.Body, onClick = {
                val srd = made.classes[c.className]?.subclass
                val options = listOfNotNull(srd?.let { Option(it, "in the SRD") }) + Option("Something else", "type its name") + Option("None yet")
                pick("Subclass", options, options.indexOfFirst { it.label == c.subclass }) { i ->
                    when (options[i].label) {
                        "Something else" -> askText("Subclass", c.subclass) { n -> Store.edit { it.copy(subclass = n) } }
                        "None yet" -> Store.edit { it.copy(subclass = "") }
                        else -> Store.edit { it.copy(subclass = options[i].label) }
                    }
                }
            })
            KeyValueRow("Other uses", c.extraUses.size.let { if (it == 0) "none" else "$it" }, onClick = {
                navigateTo(screenFactory = { UsesEditScreen(it) })
            })
            KeyValueRow("Feats", c.feats.joinToString(", ") { it.name }.ifEmpty { "none" }, valueStyle = Style.Body, onClick = {
                navigateTo(screenFactory = { FeatsEditScreen(it) })
            })
            KeyValueRow("Custom features", c.customFeatures.joinToString(", ") { it.name }.ifEmpty { "none" }, valueStyle = Style.Body, onClick = {
                navigateTo(screenFactory = { CustomFeaturesEditScreen(it) })
            })
            KeyValueRow("Languages", c.languages.joinToString(", ").ifEmpty { "none" }, valueStyle = Style.Body, onClick = {
                val all = made.languages["standard"].orEmpty() + made.languages["rare"].orEmpty()
                navigateTo(
                    screenFactory = { MultiPickScreen(it, "Languages", null, all.map { n -> Option(n) }, c.languages.toSet()) },
                    resultCallback = { names -> Store.edit { ch -> ch.copy(languages = all.filter { it in names }) } },
                )
            })
            KeyValueRow("Training", c.training.size.let { if (it == 0) "none" else "$it" }, onClick = {
                askText("Training, comma between", c.training.joinToString(", "), allowBlank = true) { t ->
                    Store.edit { ch -> ch.copy(training = t.split(",").map { it.trim() }.filter { it.isNotEmpty() }) }
                }
            })

            Section("Delete")
            TapRow(onClick = {
                navigateTo(
                    screenFactory = { ConfirmScreen(it, "Delete", "Delete ${c.name}, with their bag and spells? The roll log stays.", "Delete") },
                    resultCallback = { yes ->
                        if (yes == true) {
                            Store.deleteActive()
                            goBack(null)
                        }
                    },
                )
            }) {
                T("Delete ${c.name}", Style.Body)
            }
        }
    }

    private fun pick(title: String, options: List<Option>, selected: Int, onPick: (Int) -> Unit) =
        navigateTo(screenFactory = { PickScreen(it, title, options, selected.takeIf { i -> i >= 0 }) }, resultCallback = onPick)
}

/** A label and a number that opens the pad, kept within [range]. */
@Composable
fun DndScreen<*>.NumberRow(label: String, value: Int, range: IntRange, onSet: (Int) -> Unit) {
    KeyValueRow(label, value.toString(), {
        askNumber(NumberRequest(title = label, context = "${range.first} to ${range.last}", initial = value)) { r ->
            onSet(r.value.coerceIn(range))
        }
    })
}

/** Which saving throws add proficiency. */
class SavesEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        ScrollPage(scroll, title = "Saves", onBack = { goBack(null) }) {
            classInfo(c.className)?.let { cls ->
                T("${cls.name}: ${cls.saves.sortedBy { it.ordinal }.joinToString(" and ") { it.long }}.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            }
            Ability.entries.forEach { a ->
                val on = a in c.saves
                TapRow(onClick = { Store.edit { it.copy(saves = if (on) it.saves - a else it.saves + a) } }) {
                    T(if (on) "[x] " else "[ ] ", Style.Mono, dim = !on)
                    T(a.long, Style.Body, Modifier.weight(1f))
                    T(signed(c.save(a)), Style.Mono)
                }
            }
        }
    }
}

/** Each skill's training; a tap cycles none, proficient, expertise. */
class SkillsEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        ScrollPage(scroll, title = "Skills", onBack = { goBack(null) }) {
            T("Tap to cycle: none, proficient, expertise.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            Skill.entries.forEach { s ->
                val t = c.training(s)
                TapRow(onClick = { Store.edit { it.copy(skills = it.skills + (s to t.next())) } }) {
                    T("${t.mark} ", Style.Mono, dim = t.multiplier == 0)
                    T(s.label, Style.Body, Modifier.weight(1f), maxLines = 1)
                    T(signed(c.skill(s)), Style.Mono)
                }
            }
        }
    }
}

/** Slots per spell level. Level up sets them from the class or override progression; this is for everything else. */
class SlotsEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val clsCaster = classInfo(c.className)?.caster ?: Caster.None
        val clsAbility = classInfo(c.className)?.spellAbility
        ScrollPage(scroll, title = "Spell slots", onBack = { goBack(null) }) {
            KeyValueRow(
                "Progression",
                c.casterOverride?.label ?: "${clsCaster.label} (class)",
                onClick = {
                    val options = listOf(Option("Class default", clsCaster.label)) + Caster.entries.map { Option(it.label, it.detail) }
                    val selected = c.casterOverride?.let { it.ordinal + 1 } ?: 0
                    navigateTo(
                        screenFactory = { PickScreen(it, "Spellcasting", options, selected, "Pick Subclass caster for spellcasting Fighter or Rogue subclasses.") },
                        resultCallback = { i ->
                            val picked = if (i == 0) null else Caster.entries[i - 1]
                            Store.edit { ch ->
                                val ability = when {
                                    picked == null -> ch.spellAbilityOverride
                                    picked == Caster.None -> null
                                    ch.spellAbilityOverride == null && clsAbility == null -> Ability.INT
                                    else -> ch.spellAbilityOverride
                                }
                                ch.copy(casterOverride = picked, spellAbilityOverride = ability)
                            }
                        },
                    )
                },
                valueStyle = Style.Body,
            )
            KeyValueRow(
                "Casting ability",
                c.spellAbilityOverride?.short ?: clsAbility?.let { "${it.short} (class)" } ?: "none",
                onClick = {
                    val options = listOf(Option("Class default", clsAbility?.long ?: "none")) + Ability.entries.map { Option(it.long, it.short) }
                    val selected = c.spellAbilityOverride?.let { it.ordinal + 1 } ?: 0
                    navigateTo(
                        screenFactory = { PickScreen(it, "Casting ability", options, selected) },
                        resultCallback = { i ->
                            Store.edit { ch -> ch.copy(spellAbilityOverride = if (i == 0) null else Ability.entries[i - 1]) }
                        },
                    )
                },
                valueStyle = Style.Body,
            )
            val tableName = if (c.effectiveCaster != Caster.None) c.effectiveCaster.label.lowercase() else "full-caster"
            TapRow(onClick = { Store.edit(::fillSlots) }) {
                T("Fill from the $tableName table for level ${c.level}", Style.Body, Modifier.weight(1f))
            }
            c.slots.forEachIndexed { i, s ->
                NumberRow("${ordinal(i + 1)} level", s.max, 0..9) { v ->
                    Store.edit { ch -> ch.copy(slots = ch.slots.mapIndexed { j, old -> if (j == i) Slots(v, minOf(old.used, v)) else old }) }
                }
            }
        }
    }

    /** The effective progression's table; a non-caster without an override gets the full-caster table as a start. */
    private fun fillSlots(c: Character): Character {
        val caster = c.effectiveCaster
        val table = if (caster != Caster.None) slotsFor(caster, c.level) else FULL_CASTER_SLOTS[c.level.coerceIn(1, 20) - 1]
        return c.copy(slots = List(9) { i -> Slots(table.getOrElse(i) { 0 }, 0) })
    }
}

/**
 * Limited uses the class rules don't give: a subclass resource, a magic item's charges, a boon.
 * Supports fixed counts, PB/ability/level scaling, and point pools. They sit with the class's
 * own under Features › Uses and come back on the rest picked here.
 */
class UsesEditScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        ScrollPage(scroll, title = "Other uses", onBack = { goBack(null) }) {
            val own = ruleUses(c)
            if (own.isNotEmpty()) {
                T("${c.className} ${c.level} has ${own.joinToString(", ") { it.name }} already, worked out from the rules.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            }
            c.extraUses.forEachIndexed { i, u ->
                val resolved = u.resolved(c)
                val countLabel = if (u.scale == UseScale.Fixed) "${resolved.max}" else "${u.scale.short} (${resolved.max})"
                KeyValueRow(u.name, "$countLabel  ${u.recovery.short}", { change(i, u) }, valueStyle = Style.MonoSmall)
            }
            TapRow(onClick = ::add) {
                T("Add a use", Style.Body, Modifier.weight(1f))
                T("+", Style.Heading, dim = true)
            }
        }
    }

    private fun add() = navigateTo(
        screenFactory = { UseEditorScreen(it, "New use", null) },
        resultCallback = { r ->
            if (r is UseEditResult.Saved) {
                if (Store.character.uses.none { it.name.equals(r.use.name, ignoreCase = true) }) {
                    Store.edit { ch -> ch.copy(extraUses = ch.extraUses + r.use) }
                }
            }
        },
    )

    private fun change(i: Int, u: Use) = navigateTo(
        screenFactory = { UseEditorScreen(it, u.name, u) },
        resultCallback = { r ->
            when (r) {
                is UseEditResult.Saved -> Store.edit { ch ->
                    val renamed = if (r.use.name != u.name) ch.spent - u.name else ch.spent
                    ch.copy(
                        extraUses = ch.extraUses.mapIndexed { j, old -> if (j == i) r.use else old },
                        spent = renamed,
                    )
                }
                UseEditResult.Removed -> Store.edit { ch ->
                    ch.copy(extraUses = ch.extraUses.filterIndexed { j, _ -> j != i }, spent = ch.spent - u.name)
                }
            }
        },
    )
}

/** A yes/no question. Returns true for yes, null for back. */
class ConfirmScreen(
    sealedActivity: SealedLightActivity,
    private val title: String,
    private val question: String,
    private val yes: String,
) : DndScreen<Boolean>(sealedActivity) {

    @Composable
    override fun Content() {
        ScrollPage(scroll, title = title, onBack = { goBack(null) }) {
            T(question, Style.Heading, Modifier.padding(top = 2f.gridUnitsAsDp(), bottom = 1.5f.gridUnitsAsDp()))
            PadKey(yes.uppercase(), Modifier.fillMaxWidth()) { goBack(true) }
        }
    }
}
