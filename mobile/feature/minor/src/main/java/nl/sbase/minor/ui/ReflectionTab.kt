package nl.sbase.minor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayField
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.SprintFull
import nl.sbase.minor.TeacherAssessment
import nl.sbase.minor.iso
import nl.sbase.minor.rememberMinorActions

@Composable
internal fun ReflectionTab(sprint: SprintFull, padding: PaddingValues) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val reflection = sprint.reflection
    fun save(field: String, value: String) = minor.submit(MinorChanges.saveReflection(sprint.id, field to value))
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(t("Sprintreflectie"), style = Sb.type.title)
        DayField(Dates.day(reflection?.date), { if (it != null) save("date", iso(it)) }, t("Datum"), Modifier.fillMaxWidth())
        SavedField(
            reflection?.whatLearned.orEmpty(), { save("whatLearned", it) }, t("Wat heb je geleerd?"), Modifier.fillMaxWidth(),
            placeholder = t("Nieuwe technieken, methodieken, inzichten of feedback..."), minLines = 4,
        )
        SavedField(
            reflection?.whatRetained.orEmpty(), { save("whatRetained", it) }, t("Wat behoud je?"), Modifier.fillMaxWidth(),
            placeholder = t("Werkwijzen, structuur of routines die goed werkten..."), minLines = 4,
        )
        SavedField(
            reflection?.whatChange.orEmpty(), { save("whatChange", it) }, t("Wat ga je anders doen?"), Modifier.fillMaxWidth(),
            placeholder = t("Aanpassingen in planning, communicatie of voorbereiding voor de volgende sprint..."), minLines = 4,
        )
        Text(t("minor.savesItself"), style = Sb.type.tiny, color = Sb.colors.subtle)
        Gap(4.dp)
        Text(t("Docentbeoordeling leeruitkomsten (Voldoende behaald)"), style = Sb.type.title)
        Column {
            for (outcome in LearningOutcome.entries) {
                val item = sprint.teacherAssessments.firstOrNull { it.learningOutcome == outcome.number } ?: TeacherAssessment(0, outcome.number, NOT_RATED, "")
                val passed = item.assessment == "V"
                SbSwitch(
                    "LU ${outcome.number} · ${t(outcome.short)}", passed,
                    { on ->
                        if (on) haptics.confirm() else haptics.tick()
                        minor.submit(MinorChanges.saveAssessment(sprint.id, item.copy(assessment = if (on) "V" else NOT_RATED)))
                    },
                    detail = t(if (passed) "Voldoende toegekend door docent" else "Nog niet als voldoende gemarkeerd"),
                )
            }
        }
    }
}
