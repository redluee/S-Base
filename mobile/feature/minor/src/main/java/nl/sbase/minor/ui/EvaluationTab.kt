package nl.sbase.minor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.MinorChanges
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.SELF_LEVELS
import nl.sbase.minor.SelfEvaluation
import nl.sbase.minor.SprintFull
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.TEACHER_LEVELS
import nl.sbase.minor.TeacherAssessment
import nl.sbase.minor.filledEvaluation
import nl.sbase.minor.isProjectedPass
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.withEvidence

@Composable
internal fun EvaluationTab(sprint: SprintFull, padding: PaddingValues) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    val passed = LearningOutcome.entries.filter { outcome ->
        isProjectedPass(
            sprint.selfEvaluations.firstOrNull { it.learningOutcome == outcome.number }?.level,
            sprint.teacherAssessments.firstOrNull { it.learningOutcome == outcome.number }?.assessment,
        )
    }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item("head") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (passed.isEmpty()) t("minor.noPasses") else t("minor.passes", "lus" to passed.joinToString(", ") { it.number.toString() }),
                        style = Sb.type.title,
                    )
                    SbButton(t("Automatisch invullen"), {
                        haptics.confirm()
                        minor.submit(MinorChanges.fillEvaluations(sprint))
                        minor.notices.say(t("minor.filled"))
                    }, kind = ButtonKind.Ghost, icon = Lucide.Sparkles, compact = true)
                }
                Text(t("Per sprint kan de docent per leeruitkomst maximaal 1 voldoende (V) toekennen."), style = Sb.type.small, color = Sb.colors.muted)
            }
        }
        items(LearningOutcome.entries, { it.number }) { outcome ->
            OutcomeCard(sprint, outcome, open == outcome.number, { open = if (open == outcome.number) null else outcome.number })
        }
    }
}

@Composable
private fun OutcomeCard(sprint: SprintFull, outcome: LearningOutcome, open: Boolean, onToggle: () -> Unit) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val number = outcome.number
    val self = sprint.selfEvaluations.firstOrNull { it.learningOutcome == number } ?: SelfEvaluation(0, number, NOT_RATED, "")
    val teacher = sprint.teacherAssessments.firstOrNull { it.learningOutcome == number } ?: TeacherAssessment(0, number, NOT_RATED, "")
    val linked = sprint.stories.filter { number in it.learningOutcomes }
    val done = linked.count { it.status == StoryStatus.Done }
    fun save(next: SelfEvaluation) = minor.submit(MinorChanges.saveEvaluation(sprint.id, next))
    fun save(next: TeacherAssessment) = minor.submit(MinorChanges.saveAssessment(sprint.id, next))

    SbCard(padding = PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onTap = onToggle).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("LU $number · ${t(outcome.short)}", style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (done > 0) t("minor.realised", "count" to done) else if (linked.isNotEmpty()) t("minor.planned", "count" to linked.size) else t("minor.noStories"),
                    style = Sb.type.small, color = if (done > 0) Sb.colors.accent else Sb.colors.muted,
                )
            }
            Level(t("minor.self"), self.level)
            Level(t("minor.teacher"), teacher.assessment)
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), tint = Sb.colors.subtle)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t(outcome.text), style = Sb.type.small, color = Sb.colors.muted)
                Label(t("Zelfevaluatie"))
                Segmented(SELF_LEVELS.map { it to levelName(it) }, self.level, { haptics.tick(); save(self.copy(level = it)) }, Modifier.fillMaxWidth())
                SavedField(
                    self.argumentation.orEmpty(), { text -> save(self.copy(argumentation = text)) }, t("Argumentatie en bewijs"), Modifier.fillMaxWidth(),
                    placeholder = t("Beschrijf concrete beroepsproducten, acties en linkjes naar bewijslast voor deze leeruitkomst..."), minLines = 4,
                )
                SbButton(t("Vul aan uit stories"), {
                    haptics.confirm()
                    save(filledEvaluation(number, sprint.stories, self))
                }, icon = Lucide.Sparkles, compact = true)
                val evidence = linked.flatMap { it.evidence }
                if (evidence.isNotEmpty()) Column {
                    Label(t("minor.evidenceForOutcome", "outcome" to number))
                    for (item in evidence) EvidenceRow(item, { minor.open(item.url, item.title) }) {
                        SbIconButton(Lucide.Plus, t("Invoegen"), { haptics.tick(); save(self.copy(argumentation = withEvidence(self.argumentation.orEmpty(), item))) }, tint = Violet)
                    }
                }
                Label(t("Docentoordeel"))
                Segmented(
                    TEACHER_LEVELS.map { it to levelName(it) }, teacher.assessment, { haptics.tick(); save(teacher.copy(assessment = it)) }, Modifier.fillMaxWidth(),
                )
                SavedField(teacher.notes.orEmpty(), { save(teacher.copy(notes = it)) }, t("Notities docent (optioneel)"), Modifier.fillMaxWidth(), minLines = 2)
            }
        }
    }
}

@Composable
private fun levelName(level: String) = when (level) {
    "V" -> t("Voldoende")
    "NV" -> t("Niet Voldaan")
    "O" -> t("Onvoldoende")
    else -> t("minor.notRated")
}

@Composable
private fun Level(label: String, level: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, style = Sb.type.tiny, color = Sb.colors.subtle)
    Pill(if (level == NOT_RATED) "–" else level, color = levelColor(level))
}
