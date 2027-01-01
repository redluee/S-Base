package nl.sbase.resume.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberDocById
import nl.sbase.resume.CvContent
import nl.sbase.resume.Kind
import nl.sbase.resume.LibraryItem
import nl.sbase.resume.Profile
import nl.sbase.resume.Resume
import nl.sbase.resume.ResumeChanges
import nl.sbase.resume.ResumeDocs
import nl.sbase.resume.ResumeFull
import nl.sbase.resume.Selected
import nl.sbase.resume.cvContent

/** Everything the editor does to a CV. Every change is saved at once. */
internal class CvEdits(private val resume: Resume, private val submit: (nl.sbase.core.store.Change) -> Unit) {
    fun settings(vararg fields: Pair<String, Any?>) = submit(ResumeChanges.settings(resume, *fields))
    fun items(items: List<Selected>) = submit(ResumeChanges.items(resume, items))
}

@Composable
fun EditorScreen(id: Long) {
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val core = LocalCore.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val current by rememberDocById(id, ResumeDocs::resume)
    val profile by rememberDoc(ResumeDocs.profile)
    val experiences by rememberDoc(ResumeDocs.experiences)
    val educations by rememberDoc(ResumeDocs.educations)
    var exporting by remember { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    // A new CV gets its real address while it is open; keep showing it while that answer is on its way.
    val last = remember(id) { arrayOfNulls<ResumeFull>(1) }
    val state = if (current.data != null) current else last[0]?.let { current.copy(data = it) } ?: current
    last[0] = state.data ?: last[0]

    val full = state.data
    val cv = remember(full, profile.data, experiences.data, educations.data) {
        full?.let { cvContent(it, profile.data ?: Profile(), experiences.data.orEmpty(), educations.data.orEmpty()) }
    }
    val menu = full?.resume?.let { resume ->
        listOf(
            MenuItem(t("Dupliceren"), Lucide.Copy) {
                val copy = Ids.next()
                actions.submit(ResumeChanges.duplicate(resume, full.selected, copy))
                navigate("/resume/$copy")
            },
            MenuItem(t("Verwijderen"), Lucide.Trash2, danger = true) {
                confirm(t("resume.app.deleteResume", "name" to resume.name), t("Weet je zeker dat je dit CV wilt verwijderen?")) {
                    actions.submit(ResumeChanges.remove(resume))
                    back()
                }
            },
        )
    }
    SbScreen(
        full?.resume?.name.orEmpty(),
        maxWidth = 1200.dp,
        actions = {
            if (cv != null) SbIconButton(Lucide.Share2, t("Exporteer PDF"), { exporting = true })
            if (menu != null) OverflowMenu(menu)
        },
    ) { room ->
        Loaded(state, { actions.refresh(ResumeDocs.resume(core.store.currentId(id))) }) {
            EditorBody(it, cv!!, experiences, educations, room, preview, { preview = it })
        }
    }
    if (exporting && cv != null) ExportSheet(cv) { exporting = false }
}

@Composable
private fun EditorBody(
    full: ResumeFull,
    cv: CvContent,
    experiences: DocState<List<LibraryItem>>,
    educations: DocState<List<LibraryItem>>,
    room: PaddingValues,
    preview: Boolean,
    onPreview: (Boolean) -> Unit,
) {
    val actions = rememberActions()
    val edits = remember(full.resume) { CvEdits(full.resume) { actions.submit(it) } }
    val editor: @Composable () -> Unit = {
        if (experiences.data == null && experiences.isLoading || educations.data == null && educations.isLoading) ListSkeleton()
        else CvEditor(full, mapOf(Kind.Experience to experiences.data.orEmpty(), Kind.Education to educations.data.orEmpty()), edits, room)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 840.dp) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(420.dp)) { editor() }
                Box(Modifier.weight(1f)) { CvPreview(cv, room) }
            }
        } else {
            Column {
                Segmented(
                    listOf(false to t("Bewerken"), true to t("Voorbeeld")), preview, onPreview,
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                )
                if (preview) CvPreview(cv, room) else editor()
            }
        }
    }
}
