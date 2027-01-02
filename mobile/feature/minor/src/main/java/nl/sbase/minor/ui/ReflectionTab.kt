package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareCheckBig
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.SprintFull
import nl.sbase.minor.TeacherAssessment
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions

internal fun Page.reflection(sprint: SprintFull, unsaved: Unsaved) = block("reflection") {
    val minor = rememberMinorActions()
    val ink = LocalInk.current
    val reflection = sprint.reflection
    fun save(field: String, value: String) = minor.submit(MinorChanges.saveReflection(sprint.id, field to value))
    Panel(padding = PaddingValues(24.dp), gap = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TabHead(t("Sprintreflectie"), t("Beantwoord de drie vaste reflectievragen na afloop van de Show & Grow sessie."), Modifier.weight(1f))
            SaveAll(unsaved, t("Reflectie opslaan"))
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Day(Dates.day(reflection?.date), { save("date", iso(it)) }, t("Datum van reflectie"))
            Question(1, "Wat heb je geleerd?", "Nieuwe technieken, methodieken, inzichten of feedback...", reflection?.whatLearned, unsaved) { save("whatLearned", it) }
            Question(2, "Wat behoud je?", "Werkwijzen, structuur of routines die goed werkten...", reflection?.whatRetained, unsaved) { save("whatRetained", it) }
            Question(
                3, "Wat ga je anders doen?", "Aanpassingen in planning, communicatie of voorbereiding voor de volgende sprint...", reflection?.whatChange, unsaved,
            ) { save("whatChange", it) }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Line(Modifier.padding(bottom = 2.dp), ink.edge)
                Text(t("Docentbeoordeling leeruitkomsten (Voldoende behaald)"), style = type(12, 700), color = ink.zinc200)
                Text(
                    t("Vink per leeruitkomst aan of je hiervoor een voldoende hebt gekregen van de docent. Pas als dit is aangevinkt telt het mee als officieel behaald op het dashboard."),
                    style = type(11), color = ink.zinc400,
                )
                for (outcome in LearningOutcome.entries) {
                    val item = sprint.teacherAssessments.firstOrNull { it.learningOutcome == outcome.number } ?: TeacherAssessment(0, outcome.number, NOT_RATED, "")
                    Passed(outcome, item.assessment == "V") { minor.submit(MinorChanges.saveAssessment(sprint.id, item.copy(assessment = if (it) "V" else NOT_RATED))) }
                }
            }
        }
    }
}

@Composable
private fun Question(number: Int, text: String, hint: String, value: String?, unsaved: Unsaved, onSave: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("$number. ${t(text)}", Modifier.clearAndSetSemantics { }, style = type(12, 700), color = LocalInk.current.zinc300)
    Saved(value.orEmpty(), onSave, t(text), showLabel = false, placeholder = t(hint), lines = 3, radius = 12.dp, unsaved = unsaved)
}

@Composable
private fun Passed(outcome: LearningOutcome, isOn: Boolean, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    val haptics = rememberHaptics()
    val color = (if (isOn) ink.emerald300 else ink.zinc400).eased()
    Row(
        Modifier.fillMaxWidth().tap(shape = Inner, role = Role.Checkbox) {
            if (isOn) haptics.tick() else haptics.confirm()
            onChange(!isOn)
        }.semantics { toggleableState = if (isOn) ToggleableState.On else ToggleableState.Off }
            .background((if (isOn) Tw.emerald500.copy(alpha = 0.1f) else ink.zinc950.copy(alpha = 0.6f)).eased(), Inner)
            .border(1.dp, (if (isOn) Tw.emerald500.copy(alpha = 0.3f) else ink.faint).eased(), Inner).padding(12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Icon(if (isOn) Lucide.SquareCheckBig else Lucide.Square, null, Modifier.padding(top = 2.dp).size(16.dp), tint = (if (isOn) ink.emerald400 else ink.zinc500).eased())
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("LU ${outcome.number}: ${t(outcome.short)}", style = type(12, 600), color = color)
                if (isOn) Text("V", Modifier.background(Tw.emerald500.copy(alpha = 0.2f), Small).padding(horizontal = 6.dp), style = type(10, 700), color = ink.emerald300)
            }
            Text(
                t(if (isOn) "Voldoende toegekend door docent" else "Nog niet als voldoende gemarkeerd"), Modifier.padding(top = 2.dp), style = type(10), color = ink.zinc500,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
