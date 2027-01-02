package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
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
import nl.sbase.minor.rememberMinorActions
import nl.sbase.minor.withEvidence

internal fun Page.evaluation(sprint: SprintFull, unsaved: Unsaved) {
    block("evaluation") {
        val minor = rememberMinorActions()
        val haptics = rememberHaptics()
        val ink = LocalInk.current
        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            TabHead(t("Zelfevaluatie & Docentbeoordeling"), t("Onderbouw per leeruitkomst je niveau met bewijslast uit voltooide stories.")) {
                Push(null, {
                    haptics.confirm()
                    minor.submit(MinorChanges.fillEvaluations(sprint))
                    minor.notices.say(t("minor.filled"))
                }, icon = Lucide.Sparkles, label = t("Automatisch invullen"), iconTint = ink.brand)
                SaveAll(unsaved, t("Wijzigingen opslaan"))
            }
            Row(
                Modifier.fillMaxWidth().background(ink.zinc950.copy(alpha = 0.6f), Inner).border(1.dp, ink.faint, Inner).padding(14.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(ink.brand, CircleShape))
                Text(t("Per sprint kan de docent per leeruitkomst maximaal 1 voldoende (V) toekennen."), Modifier.weight(1f), style = type(12), color = ink.zinc400)
                val passed = sprint.teacherAssessments.filter { it.assessment == "V" }.map { it.learningOutcome }.sorted()
                if (passed.isNotEmpty()) Text(t("Voldoendes: LU {lus}", "lus" to passed.joinToString(", ")), Modifier.widthIn(max = 130.dp), style = mono(11, 600), color = ink.brand)
            }
        }
    }
    blocks(LearningOutcome.entries, { "outcome:${it.number}" }, 16.dp, 24.dp, "outcome") { _, outcome -> OutcomeCard(sprint, outcome, unsaved) }
}

/** The save button of the web. The fields save themselves too, so it only hurries them. */
@Composable
internal fun SaveAll(unsaved: Unsaved, label: String) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    Push(null, {
        unsaved.flush()
        focus.clearFocus()
        haptics.confirm()
        minor.notices.say(t("Opgeslagen!"))
    }, look = Look.Brand, icon = Lucide.Save, label = label)
}

@Composable
private fun OutcomeCard(sprint: SprintFull, outcome: LearningOutcome, unsaved: Unsaved) {
    val minor = rememberMinorActions()
    val haptics = rememberHaptics()
    val ink = LocalInk.current
    val number = outcome.number
    val self = sprint.selfEvaluations.firstOrNull { it.learningOutcome == number } ?: SelfEvaluation(0, number, NOT_RATED, "")
    val teacher = sprint.teacherAssessments.firstOrNull { it.learningOutcome == number } ?: TeacherAssessment(0, number, NOT_RATED, "")
    val linked = sprint.stories.filter { number in it.learningOutcomes }
    val done = linked.count { it.status == StoryStatus.Done }
    fun save(next: SelfEvaluation) = minor.submit(MinorChanges.saveEvaluation(sprint.id, next))
    fun save(next: TeacherAssessment) = minor.submit(MinorChanges.saveAssessment(sprint.id, next))

    Panel(gap = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Flow(gap = 8.dp) {
                Tag("LU $number", color = ink.brand, fill = ink.zinc800, edge = ink.brand.copy(alpha = 0.2f), size = 12, horizontal = 10.dp)
                Text(buildAnnotatedString {
                    append(t("Leeruitkomst $number"))
                    withStyle(SpanStyle(color = ink.zinc400, fontWeight = FontWeight.Normal, fontSize = 12.sp)) { append(" (${t(outcome.short)})") }
                }, style = type(14, 700), color = ink.white)
                if (done > 0) Round(t("Gerealiseerd ({count} voltooide {stories})", "count" to done, "stories" to t(if (done == 1) "story" else "stories")), ink.emerald400, Lucide.Check)
                if (teacher.assessment == "V") Round(t("Sprint Voldoende").uppercase(), ink.brand)
            }
            Flow(gap = 12.dp, row = 8.dp) {
                Level(t("Zelf (Niv.)"), self.level, SELF_LEVELS, false) { haptics.tick(); save(self.copy(level = it)) }
                Level(t("Docentoordeel"), teacher.assessment, TEACHER_LEVELS, true) { haptics.tick(); save(teacher.copy(assessment = it)) }
            }
            Line()
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Flow(Modifier.fillMaxWidth(), 8.dp) {
                Text(buildAnnotatedString {
                    append(t("Argumentatie en bewijs"))
                    withStyle(SpanStyle(color = ink.zinc500, fontWeight = FontWeight.Normal, fontSize = 11.sp)) { append("  ${t("(Excel kolom D)")}") }
                }, style = type(12, 600), color = ink.zinc300)
                Push(t("Vul aan uit stories"), {
                    haptics.confirm()
                    save(filledEvaluation(number, sprint.stories, self))
                }, icon = Lucide.Sparkles, iconTint = ink.brand, iconSize = 12.dp, padding = 8.dp, radius = 4.dp)
            }
            Saved(
                self.argumentation.orEmpty(), { save(self.copy(argumentation = it)) }, t("minor.evidenceForOutcome", "outcome" to number), showLabel = false,
                placeholder = t("Beschrijf concrete beroepsproducten, acties en linkjes naar bewijslast voor deze leeruitkomst..."), lines = 4, radius = 12.dp, unsaved = unsaved,
            )
            val evidence = linked.flatMap { it.evidence }
            if (evidence.isNotEmpty()) Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(4.dp)) {
                Text(t("Gekoppeld bewijsmateriaal uit stories:"), style = type(11, 500), color = ink.zinc400)
                Flow {
                    for (item in evidence) Row(
                        Modifier.background(ink.zinc950.copy(alpha = 0.8f), Control).border(1.dp, ink.edge, Control).padding(horizontal = 10.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                    ) {
                        Text("${item.type}:", style = type(11, 600), color = ink.brand)
                        Text(
                            item.title, Modifier.tap(shape = Small) { minor.open(item.url, item.title) }.widthIn(max = 130.dp), style = type(11), color = ink.zinc200,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Box(Modifier.heightIn(min = 44.dp).tap(shape = Small) {
                            haptics.tick()
                            save(self.copy(argumentation = withEvidence(self.argumentation.orEmpty(), item)))
                        }, Alignment.Center) { Text("+ ${t("Invoegen")}", style = type(10, 500), color = ink.brand) }
                    }
                }
            }
        }
        Saved(
            teacher.notes.orEmpty(), { save(teacher.copy(notes = it)) }, t("Notities docent (optioneel)"), maxLines = 6,
            placeholder = t("Eventuele opmerkingen of voorwaarden van de docent..."), unsaved = unsaved,
        )
    }
}

@Composable
private fun Round(text: String, color: Color, icon: ImageVector? = null) = Row(
    Modifier.background(color.copy(alpha = 0.1f), CircleShape).border(1.dp, color.copy(alpha = 0.2f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = color)
    Text(text, style = type(10, 600), color = color)
}

@Composable
private fun Level(label: String, level: String, options: List<String>, isTeacher: Boolean, onSelect: (String) -> Unit) {
    val ink = LocalInk.current
    val color = if (isTeacher && level == "V") ink.emerald400 else if (isTeacher && level == "O") ink.red400 else if (isTeacher) ink.zinc300 else ink.white
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$label:", style = type(12, 600), color = ink.zinc400)
        Select(
            level, options.map { it to levelName(it, isTeacher) }, onSelect, label, Modifier.weight(1f, fill = false), showLabel = false, color = color,
            edge = if (isTeacher && level != NOT_RATED) color.copy(alpha = 0.4f) else ink.edge, style = type(16, 700), wide = false,
        )
    }
}

@Composable
private fun levelName(level: String, isTeacher: Boolean) = t(when (level) {
    "V" -> "V (Voldoende)"
    "NV" -> "NV (Niet Voldaan)"
    "O" -> "O (Onvoldoende)"
    else -> if (isTeacher) "- (Geen beoordeling)" else "- (N.v.t.)"
})
