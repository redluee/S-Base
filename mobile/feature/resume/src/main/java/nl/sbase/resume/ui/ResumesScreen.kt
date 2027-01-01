package nl.sbase.resume.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserRound
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.hex
import nl.sbase.resume.Kind
import nl.sbase.resume.Profile
import nl.sbase.resume.Resume
import nl.sbase.resume.ResumeChanges
import nl.sbase.resume.ResumeDocs
import nl.sbase.resume.Selected
import nl.sbase.resume.pdf.CvPdf

/** The start of the module: the building blocks at the top, the CVs made of them below. */
@Composable
fun ResumesScreen() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val haptics = rememberHaptics()
    val resumes by rememberDoc(ResumeDocs.resumes)
    val profile by rememberDoc(ResumeDocs.profile)
    val experiences by rememberDoc(ResumeDocs.experiences)
    val educations by rememberDoc(ResumeDocs.educations)
    var creating by rememberSaveable { mutableStateOf(false) }

    KeepForOffline(resumes.data, profile.data)

    fun duplicate(resume: Resume) = actions.live {
        haptics.confirm()
        val items = core.store.peek(ResumeDocs.resume(resume.id))?.selected
        actions.submit(ResumeChanges.duplicate(resume, items))
    }

    fun remove(resume: Resume) = confirm(t("resume.app.deleteResume", "name" to resume.name), t("Weet je zeker dat je dit CV wilt verwijderen?")) {
        actions.submit(ResumeChanges.remove(resume))
    }

    SbScreen(t("CV Builder"), large = true, fab = { SbFab(Lucide.Plus, t("Nieuw CV"), { creating = true }) }) { room ->
        PullRefresh(resumes.refreshing, {
            actions.refresh(ResumeDocs.resumes, ResumeDocs.profile, ResumeDocs.experiences, ResumeDocs.educations)
        }) {
            LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item("blocks") {
                    Blocks(profile.data, experiences.data?.size, educations.data?.size, navigate)
                }
                item("title") { SectionTitle(t("Mijn CV's"), Modifier.padding(top = 10.dp)) }
                item("state") {
                    Loaded(resumes, { actions.refresh(ResumeDocs.resumes) }) { rows ->
                        if (rows.isEmpty()) EmptyState(t("resume.app.none"), text = t("resume.app.noneText"), icon = Lucide.FileText) {
                            SbButton(t("Nieuw CV"), { creating = true }, kind = ButtonKind.Primary, icon = Lucide.Plus)
                        }
                    }
                }
                items(resumes.data.orEmpty(), { it.id }, { "resume" }) { resume ->
                    SwipeRow(
                        Modifier.animateItem(),
                        toRight = SwipeAction(Lucide.Copy, Sb.colors.accent, t("Dupliceren"), leaves = false) { duplicate(resume) },
                        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen"), leaves = false) { remove(resume) },
                    ) {
                        ResumeCard(resume, { navigate("/resume/${resume.id}") }, { duplicate(resume) }, { remove(resume) })
                    }
                }
            }
        }
    }
    if (creating) CreateSheet({ creating = false }) { name ->
        val id = Ids.next()
        val items = experiences.data.orEmpty().map { Selected(Kind.Experience, it.id) } + educations.data.orEmpty().map { Selected(Kind.Education, it.id) }
        actions.submit(ResumeChanges.create(name, items, id))
        navigate("/resume/$id")
    }
}

/** Gets every CV, the fonts and the photo once, so a PDF can also be made without a connection. */
@Composable
private fun KeepForOffline(resumes: List<Resume>?, profile: Profile?) {
    val core = LocalCore.current
    LaunchedEffect(resumes?.map { it.id }) {
        for (resume in resumes.orEmpty().filterNot { Ids.isTemporary(it.id) }.take(30)) {
            if (core.store.peek(ResumeDocs.resume(resume.id)) == null) core.store.refresh(ResumeDocs.resume(resume.id))
            for (font in listOf(resume.titleFont, resume.textFont)) runCatching { CvPdf.of(core).fonts.get(font) }
        }
    }
    LaunchedEffect(profile?.photoPath) { CvPdf.of(core).photo(profile?.photoPath) }
}

@Composable
private fun Blocks(profile: Profile?, jobs: Int?, studies: Int?, navigate: (String) -> Unit) {
    SbCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        SbRow(
            profile?.fullName?.ifBlank { null } ?: t("Profiel"),
            detail = profile?.headline?.ifBlank { null } ?: t("resume.app.profileHint"),
            onClick = { navigate("/resume/profile") },
            leading = { Portrait(profile, 44.dp) },
            trailing = { Arrow() },
        )
        HairLine()
        Block(t("Ervaring"), jobs, Lucide.Briefcase) { navigate("/resume/experience") }
        HairLine()
        Block(t("Opleidingen"), studies, Lucide.GraduationCap) { navigate("/resume/education") }
    }
}

@Composable
private fun Block(title: String, count: Int?, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) = SbRow(
    title, onClick = onClick,
    leading = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = Sb.colors.muted) } },
    trailing = {
        if (count != null) Text(count.toString(), style = Sb.type.number, color = Sb.colors.muted)
        Arrow()
    },
)

@Composable
internal fun Arrow() = Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.subtle)

@Composable
private fun ResumeCard(resume: Resume, onOpen: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) {
    SbCard(onClick = onOpen, padding = PaddingValues(start = 14.dp, top = 8.dp, bottom = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PaperIcon(resume)
            Column(Modifier.weight(1f)) {
                Text(resume.name, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Dates.day(resume.updatedAt)?.let { Text(t("Bijgewerkt") + " " + Dates.medium(it), style = Sb.type.small, color = Sb.colors.muted) }
            }
            OverflowMenu(
                listOf(
                    MenuItem(t("Dupliceren"), Lucide.Copy, onClick = onDuplicate),
                    MenuItem(t("Verwijderen"), Lucide.Trash2, danger = true, onClick = onDelete),
                ),
            )
        }
    }
}

/** A tiny page with the columns and the colour of the CV. */
@Composable
private fun PaperIcon(resume: Resume) {
    val accent = hex(resume.accentColor)
    Row(
        Modifier.size(32.dp, 44.dp).clip(RoundedCornerShape(3.dp)).background(androidx.compose.ui.graphics.Color.White).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val main: @Composable () -> Unit = {
            Column(Modifier.weight(resume.leftWidthPct.toFloat()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PaperLine(accent, 4.dp)
                repeat(4) { PaperLine(androidx.compose.ui.graphics.Color(0xFFBDBDBD)) }
            }
        }
        val aside: @Composable () -> Unit = {
            Column(Modifier.weight(100f - resume.leftWidthPct), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PaperLine(accent.copy(alpha = 0.5f), 8.dp)
                repeat(3) { PaperLine(androidx.compose.ui.graphics.Color(0xFFBDBDBD)) }
            }
        }
        if (resume.swapColumns) aside() else main()
        if (resume.swapColumns) main() else aside()
    }
}

@Composable
private fun PaperLine(color: androidx.compose.ui.graphics.Color, height: androidx.compose.ui.unit.Dp = 2.dp) =
    Box(Modifier.fillMaxWidth().height(height).background(color))

@Composable
internal fun Portrait(profile: Profile?, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val shape = if (profile?.photoShape == "square") RoundedCornerShape(size * 0.08f) else androidx.compose.foundation.shape.CircleShape
    Box(modifier.size(size).clip(shape).background(Sb.colors.raised), contentAlignment = Alignment.Center) {
        if (profile?.photoPath == null) Icon(Lucide.UserRound, null, Modifier.size(size * 0.45f), tint = Sb.colors.muted)
        else nl.sbase.core.ui.SbImage(profile.photoPath, t("Profielfoto"), Modifier.size(size))
    }
}

@Composable
private fun CreateSheet(onClose: () -> Unit, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val create = {
        if (name.isNotBlank()) {
            onClose()
            onCreate(name)
        }
    }
    SbSheet(onClose, title = t("Nieuw CV")) {
        SbField(
            name, { name = it.take(100) }, t("Naam van het nieuwe CV"), Modifier.focusRequester(focus), hint = t("resume.app.createHint"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { create() },
        )
        SbButton(t("resume.app.create"), create, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = name.isNotBlank())
    }
}
