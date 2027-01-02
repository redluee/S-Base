package nl.sbase.resume.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import java.time.format.DateTimeFormatter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.Entry
import nl.sbase.resume.Kind
import nl.sbase.resume.Profile
import nl.sbase.resume.Resume
import nl.sbase.resume.ResumeChanges
import nl.sbase.resume.ResumeDocs
import nl.sbase.resume.Selected
import nl.sbase.resume.pdf.CvPdf

/** The CVs of the user: `frontend/src/app/resume/client.tsx`. */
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

    KeepForOffline(resumes.data, profile.data)

    fun duplicate(resume: Resume) = actions.live {
        haptics.confirm()
        val items = core.store.peek(ResumeDocs.resume(resume.id))?.selected
        actions.submit(ResumeChanges.duplicate(resume, items))
    }

    fun remove(resume: Resume) = confirm(t("Weet je zeker dat je dit CV wilt verwijderen?")) { actions.submit(ResumeChanges.remove(resume)) }

    SbScreen(t("CV Builder")) { room ->
        PullRefresh(resumes.refreshing, {
            actions.refresh(ResumeDocs.resumes, ResumeDocs.profile, ResumeDocs.experiences, ResumeDocs.educations)
        }) {
            LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = room) {
                item("nav") { Subnav(Place.Resumes) }
                item("intro") {
                    Text(
                        t("Stel CV's samen uit je ervaring en opleidingen en exporteer ze als PDF."), Modifier.padding(16.dp, 16.dp, 16.dp, 0.dp),
                        style = Sb.type.text, color = Tw.zinc400,
                    )
                }
                if (experiences.data?.isEmpty() == true && educations.data?.isEmpty() == true) item("start") { Start(navigate) }
                item("new") {
                    NewResume { name ->
                        val id = Ids.next()
                        val items = experiences.data.orEmpty().map { Selected(Kind.Experience, it.id) } + educations.data.orEmpty().map { Selected(Kind.Education, it.id) }
                        actions.submit(ResumeChanges.create(name, items, id))
                        navigate("/resume/$id")
                    }
                }
                item("state") {
                    Box(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp)) {
                        Loaded(resumes, { actions.refresh(ResumeDocs.resumes) }) { rows ->
                            if (rows.isEmpty()) Text(t("Nog geen CV's. Maak er hierboven een aan."), style = Sb.type.text, color = Tw.zinc500)
                        }
                    }
                }
                items(resumes.data.orEmpty(), { it.id }, { "resume" }) { resume ->
                    SwipeRow(
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        toRight = SwipeAction(Lucide.Copy, Sb.colors.accent, t("Dupliceren"), leaves = false) { duplicate(resume) },
                        toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("Verwijderen"), leaves = false) { remove(resume) },
                        radius = 18.dp,
                    ) {
                        ResumeCard(resume, { navigate("/resume/${resume.id}") }, { duplicate(resume) }, { remove(resume) })
                    }
                }
            }
        }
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

/** What to do first when there is nothing to put on a CV. */
@Composable
private fun Start(navigate: (String) -> Unit) = FlowRow(
    Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp).fillMaxWidth().background(Tw.zinc900, Panel).border(1.dp, Edge, Panel)
        .padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically,
) {
    Text(t("Begin met je profiel, ervaring en opleidingen invullen."), Modifier.padding(vertical = 8.dp), style = Sb.type.text, color = Tw.zinc300)
    for (place in listOf(Place.Profile, Place.Experience, Place.Education)) Box(
        Modifier.heightIn(min = 44.dp).tap(role = Role.Button) { navigate(place.href) }, Alignment.Center,
    ) { Text(t(place.text), style = semiBold, color = Identity, textDecoration = TextDecoration.Underline) }
}

@Composable
private fun NewResume(onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val create = {
        if (name.isNotBlank()) {
            onCreate(name)
            name = ""
        }
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp), Arrangement.spacedBy(8.dp)) {
        Entry(
            name, { name = it.take(100) }, t("Naam van het nieuwe CV"), showLabel = false, placeholder = t("Naam van het nieuwe CV"), fill = Tw.zinc900,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions { create() },
        )
        GreenButton(t("Nieuw CV"), create, Modifier.fillMaxWidth(), Lucide.Plus, enabled = name.isNotBlank())
    }
}

private val rowDate = DateTimeFormatter.ofPattern("d-M-yyyy")

@Composable
private fun ResumeCard(resume: Resume, onOpen: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Tw.zinc900, Panel).border(1.dp, Edge, Panel).padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Icon(Lucide.FileText, null, Modifier.size(16.dp), tint = Identity)
    Column(Modifier.weight(1f).tap(scale = 1f, onTap = onOpen).padding(vertical = 8.dp)) {
        Text(resume.name, style = semiBold, color = Tw.zinc100, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Dates.day(resume.updatedAt)?.let { Text(t("Bijgewerkt") + " " + rowDate.format(it), style = Sb.type.small, color = Tw.zinc500) }
    }
    IconAction(Lucide.ArrowUpRight, t("Openen"), onOpen)
    IconAction(Lucide.Copy, t("Dupliceren"), onDuplicate)
    IconAction(Lucide.Trash2, t("Verwijderen"), onDelete)
}
