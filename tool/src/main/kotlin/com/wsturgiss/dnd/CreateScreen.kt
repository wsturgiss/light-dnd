package com.wsturgiss.dnd

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.wsturgiss.dnd.model.ARMOR
import com.wsturgiss.dnd.model.Ability
import com.wsturgiss.dnd.model.BACKGROUNDS
import com.wsturgiss.dnd.model.CLASS_INFO
import com.wsturgiss.dnd.model.Caster
import com.wsturgiss.dnd.model.ClassInfo
import com.wsturgiss.dnd.model.CustomRace
import com.wsturgiss.dnd.model.Building
import com.wsturgiss.dnd.model.Draft
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.GearItem
import com.wsturgiss.dnd.model.GearOption
import com.wsturgiss.dnd.model.Srd
import com.wsturgiss.dnd.model.gearNames
import com.wsturgiss.dnd.model.POINT_BUY_BUDGET
import com.wsturgiss.dnd.model.RACES
import com.wsturgiss.dnd.model.STANDARD_ARRAY
import com.wsturgiss.dnd.model.HP_RANGE
import com.wsturgiss.dnd.model.SCORE_RANGE
import com.wsturgiss.dnd.model.validHp
import com.wsturgiss.dnd.model.validScore
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.bonusLabel
import com.wsturgiss.dnd.model.raceBonusLine
import com.wsturgiss.dnd.model.keptTotal
import com.wsturgiss.dnd.model.pointCost
import com.wsturgiss.dnd.model.rollScores
import com.wsturgiss.dnd.model.signed
import com.wsturgiss.dnd.model.slotsFor
import com.wsturgiss.dnd.ui.KeyValueRow
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/** One line about a class, for pickers and the builder. */
fun classLine(c: ClassInfo): String =
    "d${c.hitDie}  ·  ${c.saves.sortedBy { it.ordinal }.joinToString(" ") { it.short }} saves" +
        when (c.caster) {
            Caster.None -> ""
            Caster.Full -> "  ·  spells"
            Caster.Half -> "  ·  half caster"
            Caster.Third -> "  ·  1/3 caster"
            Caster.Pact -> "  ·  pact magic"
        }

/**
 * A new character as a checklist: each row opens a picker, and the sheet it will make is
 * underneath, worked out as you go. Scores and armor start on the SRD's suggestion for the
 * class, so a name, skills, languages and spells are all you must choose. Returns true once created.
 */
class CreateScreen(sealedActivity: SealedLightActivity) : DndScreen<Boolean>(sealedActivity) {

    // the draft lives on the screen, not in Compose, so it survives the pickers on top of it
    private val gear = Srd.startingGear(lightContext)
    private val made = Srd.creation(lightContext)
    private var draft by mutableStateOf(Draft().dressed(gear))

    /** Changes the draft, dropping expertise, picks, languages and spells that no longer fit. */
    private fun change(f: (Draft) -> Draft) {
        val d = f(draft)
        val b = Building(d, made)
        val poolCounts = d.pools.associate { it.key to it.count }
        val trimmedPicks = d.picks.mapNotNull { (k, set) ->
            val max = poolCounts[k] ?: return@mapNotNull null
            k to set.take(max).toSet()
        }.toMap()
        val trimmed = d.copy(picks = trimmedPicks)
        draft = trimmed.copy(
            expertise = trimmed.expertise intersect trimmed.trained,
            cantrips = trimmed.cantrips.take(b.cantripCount).toSet(),
            prepared = trimmed.prepared.take(b.preparedCount).toSet(),
            languages = trimmed.languages.take(trimmed.languagesToPick).toSet(),
        )
    }

    @Composable
    override fun Content() {
        val d = draft
        val cls = d.cls
        val race = d.raceInfo
        val b = Building(d, made)
        val missing = b.missing

        ScrollPage(
            scroll,
            title = "New character",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ACCEPT, contentDescription = "Create", onClick = if (missing.isEmpty()) ({
                Store.addCharacter(b.build(gear))
                goBack(true)
            }) else null),
        ) {
            Section("Who")
            KeyValueRow("Name", d.name.ifBlank { "—" }, { askText("Name", d.name) { n -> change { it.copy(name = n) } } }, valueStyle = Style.Body)
            KeyValueRow("Class", d.className, ::pickClass, valueStyle = Style.Body)
            KeyValueRow("Race", d.race, ::pickRace, valueStyle = Style.Body)
            KeyValueRow("Background", d.background.ifBlank { "—" }, ::pickBackground, valueStyle = Style.Body)
            KeyValueRow("Starting level", d.level.toString(), {
                askNumber(NumberRequest("Starting level", "1 to 20. Past 1st, HP takes the average each level.", d.level)) { r ->
                    change { it.copy(level = r.value.coerceIn(1, 20)) }
                }
            })

            Section("Scores")
            val typed = d.manualScores != null
            KeyValueRow("Base", d.baseMethod, {
                navigateTo(
                    screenFactory = { ScoresScreen(it, cls) },
                    resultCallback = { r -> change { it.withBase(r.scores, r.method) } },
                )
            }, valueStyle = Style.Body)
            val typedLabel = listOfNotNull("scores".takeIf { typed }, "HP".takeIf { d.manualHp != null })
            KeyValueRow("Type my own", if (typedLabel.isEmpty()) "scores, HP" else typedLabel.joinToString(", ") + " typed", {
                navigateTo(
                    screenFactory = { ManualStatsScreen(it, d) },
                    resultCallback = { r -> change { it.copy(manualScores = r.scores, manualHp = r.hp) } },
                )
            }, valueStyle = Style.Body)
            if (!typed) {
                if (race != null && race.asiChoose > 0) {
                    KeyValueRow("${race.name}: +1 to ${race.asiChoose}", d.raceChoiceOrSuggested.sortedBy { it.ordinal }.joinToString(" ") { it.short }, ::pickRaceChoice, valueStyle = Style.MonoSmall)
                }
                if (d.racialBonus.isNotEmpty()) {
                    val label = listOf(d.race, d.subraceName).filter { it.isNotEmpty() }.distinct().joinToString(", ")
                    T("$label: ${bonusLabel(d.racialBonus)}", Style.Small, dim = true)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 0.4f.gridUnitsAsDp())) {
                T("", Style.Small, Modifier.weight(1f))
                (if (typed) listOf("", "", "score", "mod") else listOf("base", "race", "score", "mod")).forEach {
                    T(it, Style.Small, Modifier.weight(1f), dim = true, align = TextAlign.End)
                }
            }
            Ability.entries.forEach { a ->
                val bonus = d.racialBonus[a] ?: 0
                Row(Modifier.fillMaxWidth()) {
                    T(a.short, Style.Mono, Modifier.weight(1f))
                    T(if (typed) "" else "${d.baseScores[a] ?: 10}", Style.Mono, Modifier.weight(1f), align = TextAlign.End)
                    T(if (bonus > 0 && !typed) "+$bonus" else "", Style.Mono, Modifier.weight(1f), dim = true, align = TextAlign.End)
                    T("${d.scores[a]}", Style.Mono, Modifier.weight(1f), align = TextAlign.End)
                    T(signed(d.mod(a)), Style.Mono, Modifier.weight(1f), align = TextAlign.End)
                }
            }

            Section("Race")
            b.raceData?.let { rd ->
                rd.choice?.let { label ->
                    KeyValueRow(label, d.subraceName.ifEmpty { "none" }, valueStyle = Style.Body, onClick = { pickSubrace(label, rd.options) })
                }
                TapRow(onClick = { openEntry(Kind.Races, d.race) }) {
                    T("${(rd.traits.ifEmpty { listOf("+1 to every score") }).joinToString(", ")}  ·  ${rd.size}", Style.Small, Modifier.weight(1f))
                    T("›", Style.Heading, dim = true)
                }
            }
            if (d.usesCustomRace) {
                T(
                    if (race == null) "Not in the SRD: set its score bonuses and speed here."
                    else "${d.subraceName}: set its score bonuses or speed here.",
                    Style.Small,
                    dim = true,
                )
                KeyValueRow(
                    "Score increases",
                    if (d.customRace.asi.isEmpty()) "e.g. +2 / +1" else bonusLabel(d.customRace.asi),
                    onClick = {
                        navigateTo(
                            screenFactory = { AsiPickScreen(it, "Race scores", d.customRace.asi, maxPerAbility = 2, maxTotal = 4) },
                            resultCallback = { asi -> change { it.copy(customRace = it.customRace.copy(asi = asi)) } },
                        )
                    },
                    valueStyle = Style.MonoSmall,
                )
                NumberRow("Speed", d.speed, 5..120) { v -> change { it.copy(customRace = it.customRace.copy(speed = v)) } }
                val extraSummary = buildList {
                    if (d.customRace.skillCount > 0) add("+${d.customRace.skillCount} skill")
                    if (d.customRace.extraLanguages > 0) add("+${d.customRace.extraLanguages} lang")
                    if (d.customRace.hpPerLevel > 0) add("+${d.customRace.hpPerLevel} HP/lvl")
                    if (d.customRace.training.isNotEmpty()) add("${d.customRace.training.size} training")
                    if (d.startingFeats.isNotEmpty()) add(d.startingFeats.joinToString(", ") { it.name })
                }.joinToString(" · ")
                KeyValueRow(
                    "More race traits",
                    extraSummary.ifEmpty { "optional" },
                    valueStyle = Style.Small,
                    onClick = {
                        navigateTo(
                            screenFactory = { CustomRaceExtrasScreen(it, d.subraceName.ifEmpty { d.race }, d.customRace, d.startingFeats) },
                            resultCallback = { r -> change { it.copy(customRace = r.customRace, startingFeats = r.startingFeats) } },
                        )
                    },
                )
            }
            race?.cantrips?.takeIf { it.isNotEmpty() }?.let { T("Knows ${it.joinToString(", ")}.", Style.Small, dim = true) }
            b.raceCantripFrom?.let { list ->
                KeyValueRow("${d.subraceName} cantrip", d.raceCantrip ?: "choose", valueStyle = Style.Body, onClick = {
                    pickSpells("$list cantrip", 1, list, 0..0, setOfNotNull(d.raceCantrip)) { set ->
                        change { it.copy(raceCantrip = set.firstOrNull()) }
                    }
                })
            }

            Section("Background")
            val bd = b.backgroundData
            if (bd != null) {
                KeyValueRow("Feature", bd.feature ?: "", valueStyle = Style.Body, onClick = { openEntry(Kind.Backgrounds, d.background) })
            } else if (d.background.isNotBlank()) {
                T("Not in the SRD: pick two skills below, and set its languages and tools here.", Style.Small, dim = true)
                NumberRow("Languages", d.backgroundLanguageCount, 0..4) { v ->
                    change { it.copy(customBackgroundLanguages = v) }
                }
                KeyValueRow("Tools", d.customBackgroundTools.joinToString(", ").ifEmpty { "none" }, valueStyle = Style.Small, onClick = {
                    askText("Tools, comma between", d.customBackgroundTools.joinToString(", "), allowBlank = true) { t ->
                        val list = t.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        change { it.copy(customBackgroundTools = list) }
                    }
                })
            }

            if (b.needsFightingStyle) {
                Section("Fighting style")
                KeyValueRow("Fighting style", d.fightingStyle ?: "choose", valueStyle = Style.Body, onClick = {
                    pickRead("Fighting style", b.fightingStyles, d.fightingStyle, Kind.Feats, null) { name ->
                        change { it.copy(fightingStyle = name) }
                    }
                })
            }

            Section("Skills")
            listOfNotNull(
                race?.skills?.takeIf { it.isNotEmpty() }?.let { race.name to it },
                d.backgroundInfo?.skills?.takeIf { it.isNotEmpty() }?.let { d.background to it },
            ).forEach { (from, fixed) ->
                T("$from: ${fixed.sortedBy { it.ordinal }.joinToString(", ") { it.label }}", Style.Small, dim = true)
            }
            d.pools.forEach { pool ->
                val mine = d.picks[pool.key] ?: emptySet()
                KeyValueRow("${pool.label}: choose ${pool.count}", "${mine.size}/${pool.count}", {
                    navigateTo(
                        screenFactory = { SkillPickScreen(it, "${pool.label} skills", pool.count, pool.from, mine, d.trained - mine) },
                        resultCallback = { set -> change { it.copy(picks = it.picks + (pool.key to set)) } },
                    )
                })
            }
            if (d.expertiseCount > 0) {
                KeyValueRow("Expertise: choose ${d.expertiseCount}", "${d.expertise.size}/${d.expertiseCount}", {
                    navigateTo(
                        screenFactory = { SkillPickScreen(it, "Expertise", d.expertiseCount, d.trained.sortedBy { s -> s.ordinal }, d.expertise) },
                        resultCallback = { set -> change { it.copy(expertise = set) } },
                    )
                })
            }
            if (d.trained.isNotEmpty()) {
                T(
                    d.trained.sortedBy { it.ordinal }.joinToString(", ") { if (it in d.expertise) "${it.label} (E)" else it.label },
                    Style.Small,
                    modifier = Modifier.padding(top = 0.3f.gridUnitsAsDp()),
                )
            }

            if (b.cantripCount > 0 || b.preparedCount > 0) {
                Section("Spells")
                if (b.cantripCount > 0) {
                    KeyValueRow("Cantrips: choose ${b.cantripCount}", "${d.cantrips.size}/${b.cantripCount}", {
                        pickSpells("Cantrips", b.cantripCount, d.className, 0..0, d.cantrips) { set -> change { it.copy(cantrips = set) } }
                    })
                }
                if (b.preparedCount > 0) {
                    val top = b.maxSpellLevel
                    val what = when {
                        b.spellbook -> "Spellbook"
                        d.cls?.prepares == true -> "Prepared"
                        else -> "Spells known"
                    }
                    KeyValueRow("$what: choose ${b.preparedCount}", "${d.prepared.size}/${b.preparedCount}", {
                        pickSpells(what, b.preparedCount, d.className, 1..top, d.prepared) { set -> change { it.copy(prepared = set) } }
                    })
                    T(
                        when {
                            b.spellbook -> "Up to level $top. You prepare INT + level of them each day."
                            d.cls?.prepares == true -> "Up to level $top: ${d.cls?.spellAbility?.short} + ${if (d.cls?.caster == Caster.Half) "half your level" else "level"}. You can change them after a long rest."
                            else -> "Up to level $top."
                        } + " They go in Spells.",
                        Style.Small,
                        dim = true,
                    )
                }
            }

            Section("Languages")
            val known = d.knownLanguages
            val toPick = d.languagesToPick
            if (toPick > 0) {
                KeyValueRow("${known.joinToString(", ")}, and choose $toPick", d.languages.sorted().joinToString(", ").ifEmpty { "—" }, valueStyle = Style.Small, onClick = {
                    val options = made.languages["standard"].orEmpty().filter { it !in known }.map { Option(it) } +
                        made.languages["rare"].orEmpty().filter { it !in known }.map { Option(it, "exotic: ask your DM") }
                    navigateTo(
                        screenFactory = { MultiPickScreen(it, "Languages", toPick, options, d.languages, have = known.toSet()) },
                        resultCallback = { set -> change { it.copy(languages = set) } },
                    )
                })
            } else {
                T(known.joinToString(", "), Style.Small, dim = true)
            }

            if (b.subclassDue && b.classData?.subclass != null) {
                Section("Subclass")
                val srd = b.classData!!.subclass!!
                KeyValueRow("${d.className} subclass", b.subclass.orEmpty(), valueStyle = Style.Body, onClick = {
                    val current = b.subclass
                    navigateTo(
                        screenFactory = {
                            PickScreen(
                                it, "Subclass", listOf(Option(srd, "in the SRD"), Option("Something else", if (current != srd) current.orEmpty() else "type its name")),
                                if (current == srd) 0 else 1, "The SRD has one subclass per class; others are in the book.", Kind.Features,
                                readName = { i -> if (i == 0) srd else "" },
                            )
                        },
                        resultCallback = { i ->
                            if (i == 0) change { it.copy(subclass = null, casterOverride = null, spellAbilityOverride = null) }
                            else askText("Subclass", if (current != srd) current.orEmpty() else "") { n -> change { it.copy(subclass = n) } }
                        },
                    )
                })
                if (b.subclass != srd && d.cls?.caster == Caster.None) {
                    KeyValueRow("Spellcasting", d.effectiveCaster.label, valueStyle = Style.Body, onClick = {
                        pick(
                            "Spellcasting",
                            Caster.entries.map { Option(it.label, it.detail) },
                            d.effectiveCaster.ordinal,
                            "If this subclass grants spell slots, pick its progression.",
                        ) { i ->
                            val picked = Caster.entries[i]
                            change {
                                it.copy(
                                    casterOverride = picked.takeIf { p -> p != Caster.None },
                                    spellAbilityOverride = if (picked == Caster.None) null else (it.spellAbilityOverride ?: Ability.INT),
                                )
                            }
                        }
                    })
                    if (d.effectiveCaster != Caster.None) {
                        val ability = d.spellAbilityOverride ?: Ability.INT
                        KeyValueRow("Casting ability", ability.long, valueStyle = Style.Body, onClick = {
                            pick("Casting ability", Ability.entries.map { Option(it.long, it.short) }, ability.ordinal) { i ->
                                change { it.copy(spellAbilityOverride = Ability.entries[i]) }
                            }
                        })
                    }
                }
            }

            Section("Gear")
            gear[d.className]?.let { options ->
                KeyValueRow(d.className, gearNames(options)[d.classGear], valueStyle = Style.Body, onClick = {
                    pickGear(d.className, options, d.classGear) { i -> change { it.copy(classGear = i).dressed(gear) } }
                })
            }
            gear[d.background]?.let { options ->
                KeyValueRow(d.background, gearNames(options)[d.backgroundGear], valueStyle = Style.Body, onClick = {
                    pickGear(d.background, options, d.backgroundGear) { i -> change { it.copy(backgroundGear = i) } }
                })
            }
            d.gearChoices(gear).forEach { choice ->
                KeyValueRow(choice.name, d.gearPicks[choice.name]?.name ?: "choose", valueStyle = Style.Body, onClick = { pickChoice(choice) })
            }
            T(
                "Wearing: " + listOfNotNull(d.armorInfo.takeIf { d.armor != ARMOR.first().name }?.name, "Shield".takeIf { d.shield })
                    .joinToString(" and ").ifEmpty { d.cls?.unarmored?.let { "no armor (Unarmored Defense)" } ?: "no armor" },
                Style.Small,
                modifier = Modifier.padding(top = 0.3f.gridUnitsAsDp()),
            )
            val bag = d.bag(gear)
            T(
                (bag.map { if (it.count > 1) "${it.count} ${it.name}" else it.name } + "${d.gold(gear)} GP").joinToString(", "),
                Style.Small,
                modifier = Modifier.padding(top = 0.3f.gridUnitsAsDp()),
            )
            T("All of it goes in the bag. Taking gold? Buy armor there and wear it; AC follows.", Style.Small, dim = true)

            Section("Sheet")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Stat(if (d.manualHp != null) "HP (TYPED)" else "HP", "${d.maxHp}")
                Stat("AC", "${d.ac}")
                Stat("SPEED", "${d.speed}")
                Stat("INIT", signed(d.initiative))
            }
            cls?.let { c ->
                T("Saves: ${c.saves.sortedBy { it.ordinal }.joinToString(", ") { it.long }}", Style.Small)
                val slots = slotsFor(d.effectiveCaster, d.level).withIndex().filter { it.value > 0 }
                if (slots.isNotEmpty()) {
                    T("Slots: " + slots.joinToString("  ") { "${ordinal(it.index + 1)} ${it.value}" }, Style.Small)
                }
            }

            if (missing.isNotEmpty()) {
                T(
                    "Still to choose: ${missing.joinToString(", ")}. Then the tick, top right.",
                    Style.Body,
                    modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
                )
            }
        }
    }

    @Composable
    private fun Stat(label: String, value: String) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            T(value, Style.MonoBig)
            T(label, Style.Small, dim = true)
        }
    }

    private fun pick(title: String, options: List<Option>, selected: Int?, note: String? = null, onPick: (Int) -> Unit) =
        navigateTo(screenFactory = { PickScreen(it, title, options, selected, note) }, resultCallback = onPick)

    /** One name from [names], each readable in [kind] first. */
    private fun pickRead(title: String, names: List<String>, current: String?, kind: Kind?, note: String?, onPick: (String) -> Unit) =
        navigateTo(
            screenFactory = { PickScreen(it, title, names.map { n -> Option(n) }, names.indexOf(current).takeIf { i -> i >= 0 }, note, kind) },
            resultCallback = { i -> onPick(names[i]) },
        )

    /** [count] spells from [list]'s spells of [levels], each readable first. */
    private fun pickSpells(title: String, count: Int, list: String, levels: IntRange, current: Set<String>, onPick: (Set<String>) -> Unit) {
        val options = Srd.load(lightContext, Kind.Spells)
            .filter { list in it.classes && (it.level ?: 0) in levels }
            .sortedWith(compareBy({ it.level }, { it.name }))
            .map { Option(it.name, it.meta) }
        navigateTo(
            screenFactory = { MultiPickScreen(it, title, count, options, current, Kind.Spells, note = "› to read a spell.") },
            resultCallback = onPick,
        )
    }

    private fun pickClass() = pick(
        "Class",
        CLASS_INFO.map { Option(it.name, classLine(it)) },
        CLASS_INFO.indexOfFirst { it.name == draft.className },
    ) { i ->
        change {
            it.copy(
                className = CLASS_INFO[i].name, picks = it.picks - "class", classGear = 0,
                cantrips = emptySet(), prepared = emptySet(), fightingStyle = null, subclass = null,
                casterOverride = null, spellAbilityOverride = null,
            ).dressed(gear)
        }
    }

    private fun pickRace() {
        val typed = draft.race.takeIf { r -> RACES.none { it.name == r } }.orEmpty()
        val options = RACES.map { r -> Option(r.name, "${raceBonusLine(r)}  ·  speed ${r.speed}") } +
            Option("Something else", typed.ifEmpty { "type its name, set scores & speed" })
        val selected = RACES.indexOfFirst { r -> r.name == draft.race }.takeIf { it >= 0 }
            ?: RACES.size.takeIf { typed.isNotEmpty() }
        navigateTo(
            screenFactory = {
                PickScreen(
                    it,
                    "Race",
                    options,
                    selected,
                    "› to read an SRD race in full.",
                    Kind.Races,
                    readName = { i -> RACES.getOrNull(i)?.name.orEmpty() },
                )
            },
            resultCallback = { i ->
                if (i < RACES.size) {
                    change {
                        it.copy(
                            race = RACES[i].name, subrace = null, customRace = CustomRace(), startingFeats = emptyList(),
                            raceChoice = null, raceCantrip = null, picks = it.picks - "race", languages = emptySet(),
                        )
                    }
                } else {
                    askText("Race", typed) { n ->
                        change {
                            it.copy(
                                race = n.trim(), subrace = null, customRace = CustomRace(), startingFeats = emptyList(),
                                raceChoice = null, raceCantrip = null, picks = it.picks - "race", languages = emptySet(),
                            )
                        }
                    }
                }
            },
        )
    }

    /** Pick an SRD subrace, type a custom one (e.g. Wood Elf, Mountain Dwarf), or choose none. */
    private fun pickSubrace(label: String, srdOptions: List<String>) {
        val current = draft.subraceName
        val typed = current.takeIf { it.isNotEmpty() && it !in srdOptions }.orEmpty()
        val options = srdOptions.map { Option(it, "in the SRD") } +
            Option("Something else", typed.ifEmpty { "type its name, set bonuses" }) +
            Option("None")
        val selected = when {
            current.isEmpty() -> options.lastIndex
            current in srdOptions -> srdOptions.indexOf(current)
            else -> srdOptions.size
        }
        navigateTo(
            screenFactory = {
                PickScreen(
                    it, label, options, selected, null, Kind.Races,
                    readName = { i -> srdOptions.getOrNull(i).orEmpty() },
                )
            },
            resultCallback = { i ->
                when {
                    i < srdOptions.size -> change { it.copy(subrace = srdOptions[i], customRace = CustomRace(), raceCantrip = null) }
                    i == srdOptions.size -> askText(label, typed) { n ->
                        change { it.copy(subrace = n.trim(), customRace = CustomRace(), raceCantrip = null) }
                    }
                    else -> change { it.copy(subrace = "", customRace = CustomRace(), raceCantrip = null) }
                }
            },
        )
    }

    /** The SRD's background, or another typed in. */
    private fun pickBackground() {
        val typed = draft.background.takeIf { b -> BACKGROUNDS.none { it.name == b } }.orEmpty()
        pick(
            "Background",
            BACKGROUNDS.map { b -> Option(b.name, b.skills.joinToString(", ") { it.label } + "  ·  2 languages") } +
                Option("Something else", typed.ifEmpty { "type its name: any two skills, languages & tools" }),
            BACKGROUNDS.indexOfFirst { it.name == draft.background }.takeIf { it >= 0 } ?: BACKGROUNDS.size.takeIf { typed.isNotEmpty() },
            "The SRD has one background; others are in the book.",
        ) { i ->
            if (i < BACKGROUNDS.size) {
                change {
                    it.copy(
                        background = BACKGROUNDS[i].name,
                        customBackgroundLanguages = null,
                        customBackgroundTools = emptyList(),
                        picks = it.picks - "background",
                        backgroundGear = 0,
                    )
                }
            } else {
                askText("Background", typed) { n -> change { it.copy(background = n.trim(), backgroundGear = 0) } }
            }
        }
    }

    /** Half-Elf: +1 to two scores other than CHA. */
    private fun pickRaceChoice() {
        val race = draft.raceInfo ?: return
        val from = Ability.entries.filter { it !in race.asi }
        navigateTo(
            screenFactory = {
                MultiPickScreen(
                    it, "${race.name}: +1 to ${race.asiChoose}", race.asiChoose, from.map { a -> Option(a.long, a.short) },
                    draft.raceChoiceOrSuggested.map { a -> a.long }.toSet(),
                )
            },
            resultCallback = { set -> change { it.copy(raceChoice = from.filter { a -> a.long in set }.toSet()) } },
        )
    }

    private fun pickGear(who: String, options: List<GearOption>, selected: Int, onPick: (Int) -> Unit) = pick(
        "$who gear",
        gearNames(options).zip(options) { name, o -> Option(name, o.label) },
        selected,
        "Starting equipment. Ask your DM before changing it.",
        onPick,
    )

    /** One "of your choice" item: the SRD's list, then anything else, typed. */
    private fun pickChoice(choice: GearItem) {
        val picked = draft.gearPicks[choice.name]
        pick(
            choice.name,
            choice.choices.map { Option(it.name, if (it.weight > 0) "${"%.2f".format(it.weight).trimEnd('0').trimEnd('.')} lb" else "") } +
                Option("Something else", picked?.takeIf { p -> choice.choices.none { it.name == p.name } }?.name ?: "type its name"),
            choice.choices.indexOfFirst { it.name == picked?.name }.takeIf { it >= 0 }
                ?: choice.choices.size.takeIf { picked != null },
            "From your starting equipment.",
        ) { i ->
            val set = { item: GearItem -> change { it.copy(gearPicks = it.gearPicks + (choice.name to item)) } }
            if (i < choice.choices.size) set(choice.choices[i])
            else askText(choice.name, picked?.name ?: "") { name -> set(GearItem(name, 1, 0.0, false)) }
        }
    }
}

data class ScoreResult(val scores: Map<com.wsturgiss.dnd.model.Ability, Int>, val method: String)

/**
 * Three ways to get six scores. Array and Roll deal values you place: the biggest one left is
 * always next, so tapping abilities best-first is the whole job. Point buy spends 27 points.
 */
class ScoresScreen(
    sealedActivity: SealedLightActivity,
    private val cls: ClassInfo?,
) : DndScreen<ScoreResult>(sealedActivity) {

    private enum class Mode(val label: String) { Array("Array"), Points("Point buy"), Roll("Roll") }

    private var mode by mutableStateOf(Mode.Array)
    private var assigned by mutableStateOf(mapOf<Ability, Int>())
    private var rolled by mutableStateOf<List<List<Int>>?>(null)
    private var points by mutableStateOf(Ability.entries.associateWith { 8 })

    private val pool: List<Int>
        get() = when (mode) {
            Mode.Array -> STANDARD_ARRAY
            Mode.Roll -> rolled?.map(::keptTotal)?.sortedDescending() ?: emptyList()
            Mode.Points -> emptyList()
        }

    /** The pool less what's been placed (by value, so duplicates count right). */
    private fun left(): List<Int> {
        val rest = pool.toMutableList()
        assigned.values.forEach { rest.remove(it) }
        return rest
    }

    private fun spent() = points.values.sumOf { pointCost(it) ?: 0 }

    @Composable
    override fun Content() {
        val placing = mode != Mode.Points
        val done = if (placing) assigned.size == 6 else spent() <= POINT_BUY_BUDGET
        ScrollPage(
            scroll,
            title = "Scores",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ACCEPT, contentDescription = "Use", onClick = if (done) ({ finish() }) else null),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 0.5f.gridUnitsAsDp()), horizontalArrangement = Arrangement.spacedBy(0.4f.gridUnitsAsDp())) {
                Mode.entries.forEach { m ->
                    PadKey(m.label, Modifier.weight(1f), selected = m == mode) {
                        mode = m
                        assigned = emptyMap()
                    }
                }
            }
            when (mode) {
                Mode.Array -> T("Place $STANDARD_ARRAY_LINE: tap abilities, best first.", Style.Small, dim = true)
                Mode.Roll -> RollPanel()
                Mode.Points -> T("Each score 8 to 15. $POINT_BUY_BUDGET points; 14 costs 7 and 15 costs 9.", Style.Small, dim = true)
            }
            if (placing && pool.isNotEmpty()) {
                TapRow(onClick = ::suggest) {
                    T("Suggest", Style.Body, Modifier.weight(1f))
                    T(cls?.let { c -> "${c.name}: ${c.priority.take(3).joinToString(" ") { it.short }} first" } ?: "in order", Style.Small, dim = true)
                }
            }
            if (placing) Placing() else PointBuy()
        }
    }

    @Composable
    private fun RollPanel() {
        val r = rolled
        TapRow(onClick = { rolled = rollScores(); assigned = emptyMap() }) {
            T(if (r == null) "Roll 4d6 six times" else "Roll again", Style.Body, Modifier.weight(1f))
            T("drop lowest", Style.MonoSmall, dim = true)
        }
        r?.forEach { dice ->
            T("[${dice.take(3).joinToString(" ")}] ${dice.last()}  = ${keptTotal(dice)}", Style.MonoSmall, dim = true)
        }
    }

    @Composable
    private fun Placing() {
        val left = left()
        val next = left.maxOrNull()
        if (pool.isNotEmpty()) {
            T(
                if (next != null) "Next: $next   left: ${left.joinToString(" ")}" else "All placed. Tap one to take it back.",
                Style.Mono,
                modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()),
            )
        }
        Ability.entries.forEach { a ->
            val v = assigned[a]
            TapRow(onClick = {
                assigned = when {
                    v != null -> assigned - a
                    next != null -> assigned + (a to next)
                    else -> assigned
                }
            }) {
                T(a.short + "  ", Style.Mono)
                T(a.long, Style.Body, Modifier.weight(1f))
                T(v?.toString() ?: "__", Style.MonoBig, dim = v == null)
            }
        }
    }

    @Composable
    private fun PointBuy() {
        T("Points left: ${POINT_BUY_BUDGET - spent()}", Style.Mono, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
        Ability.entries.forEach { a ->
            val v = points[a] ?: 8
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                T(a.short, Style.Mono, Modifier.weight(1f))
                PadKey("-", Modifier.weight(1f), enabled = v > 8) { points = points + (a to v - 1) }
                T("$v", Style.MonoBig, Modifier.weight(1f), align = TextAlign.Center)
                val cost = (pointCost(v + 1) ?: 0) - (pointCost(v) ?: 0)
                PadKey("+", Modifier.weight(1f), enabled = v < 15 && spent() + cost <= POINT_BUY_BUDGET) {
                    points = points + (a to v + 1)
                }
                T("${pointCost(v)}", Style.MonoSmall, Modifier.weight(0.6f), dim = true, align = TextAlign.End)
            }
        }
    }

    private fun suggest() {
        val values = pool.sortedDescending()
        assigned = (cls?.priority ?: Ability.entries).zip(values).toMap()
    }

    private fun finish() = goBack(
        when (mode) {
            Mode.Array -> ScoreResult(assigned, "standard array")
            Mode.Roll -> ScoreResult(assigned, "rolled")
            Mode.Points -> ScoreResult(points, "point buy")
        },
    )

    private companion object {
        val STANDARD_ARRAY_LINE = STANDARD_ARRAY.joinToString(" ")
    }
}

/** Typed-in scores and HP; null leaves that part to the rules, both null puts the draft back on them. */
data class ManualStats(val scores: Map<Ability, Int>?, val hp: Int?)

/**
 * Six scores and max HP typed in, for a character already made on paper. Each opens the number
 * pad; scores must be 1 to 30 (with every bonus in), HP 1 to 999. Modifiers follow the scores.
 * Only what you tap is typed in: until then scores and HP stay worked out, and HP follows a
 * typed CON.
 */
class ManualStatsScreen(
    sealedActivity: SealedLightActivity,
    private val draft: Draft,
) : DndScreen<ManualStats>(sealedActivity) {

    /** Something is typed in already, so offer to go back to the rules. */
    private val hasTyped = draft.manualScores != null || draft.manualHp != null

    private var scores by mutableStateOf(Ability.entries.associateWith { draft.scores[it] ?: 10 })
    private var scoresTyped by mutableStateOf(draft.manualScores != null)
    private var typedHp by mutableStateOf(draft.manualHp)
    /** A value the pad refused: which row (an [Ability] name or [HP_ROW]) and why. */
    private var error by mutableStateOf<Pair<String, String>?>(null)

    /**
     * The refusal, under the row it's about, scrolled into view: back from the pad the page is
     * where it was, and a row near the bottom would leave it under the edge.
     */
    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun ErrorFor(row: String) {
        val (at, text) = error ?: return
        if (at != row) return
        val bring = remember { BringIntoViewRequester() }
        T(text, Style.Body, modifier = Modifier.bringIntoViewRequester(bring).padding(vertical = 0.3f.gridUnitsAsDp()))
        LaunchedEffect(error) {
            withFrameNanos { }
            bring.bringIntoView()
        }
    }

    /** Typed, or worked out by the rules from the scores as they stand here. */
    private val hp: Int get() = typedHp ?: draft.copy(manualScores = scores.takeIf { scoresTyped }, manualHp = null).maxHp

    @Composable
    override fun Content() {
        ScrollPage(
            scroll,
            title = "Your own",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.ACCEPT, contentDescription = "Use", onClick = {
                goBack(ManualStats(scores.takeIf { scoresTyped }, typedHp))
            }),
        ) {
            T("For a character made elsewhere: final scores, bonuses in. Tap one to change it.", Style.Small, dim = true)
            Ability.entries.forEach { a ->
                val v = scores[a] ?: 10
                TapRow(onClick = {
                    askNumber(NumberRequest(a.long, "${SCORE_RANGE.first} to ${SCORE_RANGE.last}.", v)) { r ->
                        if (validScore(r.value)) {
                            scores = scores + (a to r.value)
                            scoresTyped = true
                            error = null
                        } else {
                            error = a.name to "${a.short} must be ${SCORE_RANGE.first} to ${SCORE_RANGE.last}; ${r.value} wasn't kept."
                        }
                    }
                }) {
                    T(a.short + "  ", Style.Mono)
                    T(a.long, Style.Body, Modifier.weight(1f))
                    T(signed(Math.floorDiv(v - 10, 2)) + "  ", Style.MonoSmall, dim = true)
                    T("$v", Style.MonoBig)
                }
                ErrorFor(a.name)
            }
            Section("Hit points")
            TapRow(onClick = {
                askNumber(NumberRequest("Max HP", "${HP_RANGE.first} to ${HP_RANGE.last}.", hp)) { r ->
                    if (validHp(r.value)) {
                        typedHp = r.value
                        error = null
                    } else {
                        error = HP_ROW to "HP must be ${HP_RANGE.first} to ${HP_RANGE.last}; ${r.value} wasn't kept."
                    }
                }
            }) {
                T("Max HP", Style.Body, Modifier.weight(1f))
                if (typedHp == null) T("worked out  ", Style.Small, dim = true)
                T("$hp", Style.MonoBig)
            }
            ErrorFor(HP_ROW)
            if (hasTyped) {
                TapRow(onClick = { goBack(ManualStats(null, null)) }, Modifier.padding(top = 1f.gridUnitsAsDp())) {
                    T("Use the rules instead", Style.Body, Modifier.weight(1f))
                    T("›", Style.Heading, dim = true)
                }
            }
        }
    }
}

private const val HP_ROW = "hp"
