package com.wsturgiss.dnd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import com.wsturgiss.dnd.model.Ability
import com.wsturgiss.dnd.model.Caster
import com.wsturgiss.dnd.model.HIGHEST_RECOVERABLE_SLOT
import com.wsturgiss.dnd.model.HIT_DICE
import com.wsturgiss.dnd.model.hitDiceBackOnLongRest
import com.wsturgiss.dnd.model.slotRecovery
import com.wsturgiss.dnd.model.Recovery
import com.wsturgiss.dnd.model.classInfo
import com.wsturgiss.dnd.model.Kind
import com.wsturgiss.dnd.model.Skill
import com.wsturgiss.dnd.model.Store
import com.wsturgiss.dnd.model.Training
import com.wsturgiss.dnd.model.signed
import com.wsturgiss.dnd.ui.KeyValueRow
import com.wsturgiss.dnd.ui.ScrollPage
import com.wsturgiss.dnd.ui.Section
import com.wsturgiss.dnd.ui.Style
import com.wsturgiss.dnd.ui.T
import com.wsturgiss.dnd.ui.TapRow

/**
 * The character sheet, laid out like a typed one. Everything with a bonus is a
 * roll: tap an ability for a check, its save for a save (P: proficient), a skill for
 * that skill. HP opens the damage/heal pad.
 */
class SheetScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character

        ScrollPage(
            scroll,
            title = "Sheet",
            onBack = { goBack(null) },
            action = LightBarButton.LightIcon(LightIcons.PENCIL, onClick = { navigateTo(screenFactory = { EditScreen(it) }) }),
        ) {
            T(c.name, Style.Banner, Modifier.padding(top = 0.5f.gridUnitsAsDp()))
            T(
                listOf("Level ${c.level}", c.species, c.className).filter { it.isNotEmpty() }.joinToString(" ") +
                    "  ·  proficiency ${signed(c.proficiency)}",
                Style.Small,
                dim = true,
            )

            TapRow(onClick = ::adjustHp, Modifier.padding(top = 0.5f.gridUnitsAsDp())) {
                T("HP", Style.Heading, Modifier.weight(1f))
                T("${c.hp} / ${c.maxHp}", Style.MonoBig)
                if (c.tempHp > 0) T("  +${c.tempHp}", Style.Mono, dim = true)
            }
            Row(Modifier.fillMaxWidth()) {
                Stat("AC", c.ac.toString(), Modifier.weight(1f), null)
                Stat("INIT", signed(c.initiative), Modifier.weight(1f)) { roll("d20${signed(c.initiative)}", "Initiative") }
                Stat("SPEED", "${c.speed}", Modifier.weight(1f), null)
                Stat("PASSIVE", "${c.passivePerception}", Modifier.weight(1f), null)
            }
            KeyValueRow(
                "Conditions",
                c.conditions.sorted().joinToString(", ").ifEmpty { "none" },
                onClick = { navigateTo(screenFactory = { ConditionsScreen(it) }) },
                valueStyle = Style.Small,
            )
            KeyValueRow("Rest", "short · long  ·  ${c.left(c.hitDice)}/${c.hitDice.max} HD", onClick = { navigateTo(screenFactory = { RestScreen(it) }) }, valueStyle = Style.Small)

            Section("Abilities")
            // three equal columns: ability and score, check, save; the numbers right-aligned under their headers
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                T("check", Style.Small, dim = true, modifier = Modifier.weight(1f), align = TextAlign.End)
                T("save", Style.Small, dim = true, modifier = Modifier.weight(1f), align = TextAlign.End)
            }
            Ability.entries.forEach { a ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TapRow(onClick = { roll("d20${signed(c.mod(a))}", "${a.long} check") }, Modifier.weight(2f)) {
                        T("${a.short} ${c.score(a).toString().padStart(2)}", Style.Mono, Modifier.weight(1f))
                        T(signed(c.mod(a)), Style.Mono, Modifier.weight(1f), align = TextAlign.End)
                    }
                    TapRow(onClick = { roll("d20${signed(c.save(a))}", "${a.long} save") }, Modifier.weight(1f)) {
                        // P: proficient, so the save adds the proficiency bonus
                        T(
                            "${if (a in c.saves) "P " else ""}${signed(c.save(a))}",
                            Style.Mono,
                            Modifier.weight(1f),
                            align = TextAlign.End,
                        )
                    }
                }
            }

            Section("Skills")
            val stealthDis = c.stealthDisadvantageFrom
            Skill.entries.forEach { s ->
                val dis = if (s == Skill.Stealth) stealthDis else emptyList()
                TapRow(onClick = { roll(RollRequest("d20${signed(c.skill(s))}", s.label, disadvantageFrom = dis)) }) {
                    // the same marks as the saves; Edit keeps the checkboxes, since there they're toggles
                    val mark = when (c.training(s)) {
                        Training.None -> " "
                        Training.Proficient -> "P"
                        Training.Expertise -> "E"
                    }
                    T("$mark ", Style.Mono)
                    T(s.label, Style.Body, Modifier.weight(1f), maxLines = 1)
                    if (dis.isNotEmpty()) T("DIS ", Style.MonoSmall)
                    T(s.ability.short.lowercase() + " ", Style.MonoSmall, dim = true)
                    T(signed(c.skill(s)).padStart(3), Style.Mono)
                }
            }
            T("P proficient   E expertise", Style.Small, dim = true, modifier = Modifier.padding(top = 0.4f.gridUnitsAsDp()))
            if (stealthDis.isNotEmpty()) T("DIS on Stealth: ${stealthDis.joinToString(", ")}", Style.Small, dim = true)
        }
    }

    @Composable
    private fun Stat(label: String, value: String, modifier: Modifier, onClick: (() -> Unit)?) {
        Column(
            modifier
                .then(if (onClick != null) Modifier.lightClickable(onClick = onClick) else Modifier)
                .padding(vertical = 0.4f.gridUnitsAsDp()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            T(value, Style.MonoBig)
            T(if (onClick != null) "$label ›" else label, Style.Small, dim = true)
        }
    }

    private fun adjustHp() {
        val c = Store.character
        askNumber(
            NumberRequest(
                title = "Hit points",
                context = "HP ${c.hp}/${c.maxHp}" + if (c.tempHp > 0) "  ·  ${c.tempHp} temporary" else "",
                actions = listOf("Damage", "Heal", "Temp"),
            ),
        ) { r ->
            Store.edit {
                when (r.action) {
                    0 -> it.damage(r.value)
                    1 -> it.heal(r.value)
                    else -> it.withTemp(r.value)
                }
            }
        }
    }
}

/**
 * Rests, by the 2014 rules. A short rest spends Hit Dice to heal, then gives back what comes back
 * on one; a long rest puts HP and slots back, half the Hit Dice, and the uses that come back on a
 * rest. Charges that come back at dawn have their own row, so a rest never refills them quietly.
 */
class RestScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val hd = c.hitDice
        val hdLeft = c.left(hd)
        val die = "d${hitDie(c.className)}${signed(c.mod(Ability.CON))}"
        ScrollPage(
            scroll,
            title = "Rest",
            onBack = { goBack(null) },
        ) {
            Section("Short rest")
            T("An hour. Spend Hit Dice to heal: each one rolls, then Heal by the total from the HP pad on the sheet.", Style.Body)
            TapRow(onClick = if (hdLeft > 0) ({
                Store.edit { it.spend(HIT_DICE) }
                roll(die, "Hit Die")
            }) else null) {
                T("Spend a Hit Die", Style.Body, Modifier.weight(1f), dim = hdLeft == 0)
                T("$die  ", Style.Mono, dim = hdLeft == 0)
                T("$hdLeft/${hd.max}", Style.MonoSmall, dim = true)
            }
            val recovery = slotRecovery(c)
            if (recovery != null) {
                val ready = c.canRecoverSlots
                TapRow(onClick = if (ready) ({ navigateTo(screenFactory = { SlotRecoveryScreen(it) }) }) else null) {
                    T(recovery.name, Style.Body, Modifier.weight(1f), dim = !ready)
                    T(if (ready) "${recovery.budget} levels  ›" else "used", Style.Small, dim = true)
                }
            }
            TapRow(onClick = {
                Store.edit { it.shortRest() }
                goBack(null)
            }) {
                T("Take a short rest", Style.Body, Modifier.weight(1f))
                T("›", Style.Heading, dim = true)
            }
            val back = c.uses.filter { it.recovery == Recovery.Short && !it.unlimited }
            val pact = classInfo(c.className)?.caster == Caster.Pact
            if (back.isNotEmpty() || pact) {
                T(
                    "Gives back: " + (back.map { it.name } + listOfNotNull("Pact Magic slots".takeIf { pact })).joinToString(", "),
                    Style.Small,
                    dim = true,
                    modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()),
                )
            }
            if (c.className == "Warlock" && c.level >= 20) {
                val ready = c.canUseEldritchMaster
                TapRow(onClick = if (ready) ({ Store.edit { it.eldritchMaster() } }) else null) {
                    T("Eldritch Master", Style.Body, Modifier.weight(1f), dim = !ready)
                    T(if (ready) "all Pact slots" else "used", Style.Small, dim = true)
                }
            }

            Section("Long rest")
            val hdBack = minOf(c.spent[HIT_DICE] ?: 0, hitDiceBackOnLongRest(c.level))
            T(
                "Eight hours. You regain all hit points and spell slots, up to ${hitDiceBackOnLongRest(c.level)} spent Hit Dice (half), " +
                    "and uses that come back on a rest. Temporary hit points end.",
                Style.Body,
            )
            TapRow(onClick = {
                Store.edit { it.longRest() }
                goBack(null)
            }) {
                T("Take a long rest", Style.Body, Modifier.weight(1f))
                T("›", Style.Heading, dim = true)
            }
            T(
                (
                    listOf("HP ${c.hp}/${c.maxHp}") +
                        c.slots.withIndex().filter { it.value.max > 0 }.map { "${ordinal(it.index + 1)} ${it.value.left}/${it.value.max}" } +
                        c.uses.filter { !it.unlimited }.map { "${it.name} ${c.left(it)}/${it.max}" } +
                        "Hit Dice $hdLeft/${hd.max}, +$hdBack"
                    ).joinToString("  ·  ", prefix = "Now: "),
                Style.Small,
                dim = true,
                modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()),
            )

            val dawn = c.uses.filter { it.recovery == Recovery.Dawn }
            if (dawn.isNotEmpty()) {
                Section("Dawn")
                TapRow(onClick = { Store.edit { it.dawn() } }) {
                    T("It's dawn", Style.Body, Modifier.weight(1f))
                    T("›", Style.Heading, dim = true)
                }
                T("Gives back: " + dawn.joinToString(", ") { it.name }, Style.Small, dim = true, modifier = Modifier.padding(top = 0.6f.gridUnitsAsDp()))
            }
        }
    }
}

/**
 * Arcane Recovery or Natural Recovery: pick spent slots up to the budget in slot levels, none of
 * 6th level or higher, then take them back. Once a day; a long rest makes it ready again.
 */
class SlotRecoveryScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    private var picked by mutableStateOf(mapOf<Int, Int>())

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val c = save.character
        val r = slotRecovery(c) ?: return
        val used = picked.entries.sumOf { (lvl, n) -> lvl * n }
        ScrollPage(scroll, title = r.name, onBack = { goBack(null) }) {
            T("As you finish a short rest, once a day: spent slots whose levels add up to ${r.budget} or less, none 6th level or higher.", Style.Body)
            Section("${r.budget - used} of ${r.budget} levels left")
            val spentSlots = (1..HIGHEST_RECOVERABLE_SLOT).filter { (c.slots.getOrNull(it - 1)?.used ?: 0) > 0 }
            if (spentSlots.isEmpty()) T("No spent slots of 5th level or lower.", Style.Body, dim = true)
            spentSlots.forEach { lvl ->
                val n = picked[lvl] ?: 0
                val canAdd = n < c.slots[lvl - 1].used && used + lvl <= r.budget
                TapRow(onClick = {
                    picked = picked + (lvl to if (canAdd) n + 1 else 0)
                }) {
                    T("${ordinal(lvl)} level", Style.Body, Modifier.weight(1f))
                    T("${c.slots[lvl - 1].used} spent  ", Style.Small, dim = true)
                    T("+$n", Style.Mono, dim = n == 0)
                }
            }
            T("Tap a level to add one; tap once more past the most to clear it.", Style.Small, dim = true, modifier = Modifier.padding(top = 0.4f.gridUnitsAsDp()))
            TapRow(onClick = if (used > 0) ({
                Store.edit { it.recoverSlots(picked) }
                goBack(null)
            }) else null) {
                T("Take them back", Style.Body, Modifier.weight(1f), dim = used == 0)
                T("›", Style.Heading, dim = true)
            }
        }
    }
}

fun ordinal(n: Int) = when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th" }

fun hitDie(className: String): Int = classInfo(className)?.hitDie ?: 8

/** Toggle conditions on yourself; the right column looks up what one does. */
class ConditionsScreen(sealedActivity: SealedLightActivity) : DndScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val save by Store.state.collectAsState()
        val active = save.character.conditions
        val all = com.wsturgiss.dnd.model.Srd.load(lightContext, Kind.Conditions)
        ScrollPage(scroll, title = "Conditions", onBack = { goBack(null) }) {
            T("Tap to set or clear. › to read the rule.", Style.Small, dim = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
            all.forEach { e ->
                val on = e.name in active
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TapRow(onClick = {
                        Store.edit { it.copy(conditions = if (on) it.conditions - e.name else it.conditions + e.name) }
                    }, Modifier.weight(1f)) {
                        T(if (on) "[x] " else "[ ] ", Style.Mono, dim = !on)
                        T(e.name, Style.Body)
                    }
                    TapRow(onClick = { openEntry(Kind.Conditions, e.name) }, Modifier.weight(0.25f)) {
                        T("›", Style.Heading, dim = true)
                    }
                }
            }
        }
    }
}
