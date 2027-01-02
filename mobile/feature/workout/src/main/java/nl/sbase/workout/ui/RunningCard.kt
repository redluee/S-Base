package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import java.time.Instant
import kotlin.Int
import kotlin.String
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.tap
import nl.sbase.workout.SessionItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.clock
import nl.sbase.workout.get

private val SessionItem.path get() = "/workouts/session/$sessionId"

/** A workout that is still open, in short, for the dashboard: `running-workout-card.tsx` with `compact`. */
@Composable
fun RunningCard(session: SessionItem, modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    val paused = session.pausedAt != null
    RoundCard(modifier, { navigate(session.path) }, Sb.colors.accent.copy(alpha = 0.4f), PaddingValues(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkoutBadge(session.shownIcon, fill = Sb.colors.accent.copy(alpha = 0.15f))
            Column(Modifier.weight(1f)) {
                RunningLabel(t(if (paused) "Workout gepauzeerd" else "Lopende workout"), 11)
                Text(session.name ?: t("Workout Session"), style = css(14, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.clip(CircleShape).background(Sb.colors.accent).heightIn(min = 44.dp).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t(if (paused) "Hervatten" else "Doorgaan"), style = css(14, 600), color = Tw.zinc950)
                Icon(PlayFilled, null, Modifier.size(12.dp), tint = Tw.zinc950)
            }
        }
    }
}

@Composable
private fun RunningLabel(text: String, size: Int) =
    Text(text.uppercase(), style = css(size, 600).copy(letterSpacing = (size * 0.05f).sp), color = Sb.colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** The same on the start page of the module, with everything that can be done with it. */
@Composable
internal fun RunningWorkoutCard(session: SessionItem, modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val accent = Sb.colors.accent
    val paused = session.pausedAt != null
    val now = rememberNow(!paused, remember(session) { System.currentTimeMillis() - session.activeSeconds() * 1000 })
    var asking by rememberSaveable { mutableStateOf(false) }
    RoundCard(modifier, ring = accent.copy(alpha = 0.4f), padding = PaddingValues(20.dp), gap = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RunningLabel(t(if (paused) "Workout gepauzeerd" else "Workout in uitvoering"), 12)
                Text(session.name ?: t("Workout Session"), style = css(20, 600).copy(letterSpacing = (-0.5).sp))
            }
            Row(
                Modifier.background(accent.copy(alpha = 0.1f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Timer, null, Modifier.size(16.dp), tint = accent)
                Text(clock(session.activeSeconds(Instant.ofEpochMilli(now))), style = css(14, 700, tabular = true), color = accent)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("${session.exerciseCount} ${t(if (session.exerciseCount == 1) "oefening" else "oefeningen")}")
            Tag("${session.completedSetsCount} / ${session.totalSetsCount} ${t("sets voltooid")}")
            Tag("${t("Gestart om")} ${Dates.moment(session.startedAt)?.let(Dates::time).orEmpty()}", color = Sb.colors.muted)
        }
        Column {
            Box(Modifier.fillMaxWidth().height(1.dp).background(SoftLine))
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(t(if (paused) "Hervatten" else "Doorgaan"), { navigate(session.path) }, Modifier.fillMaxWidth(), icon = PlayFilled, ink = Tw.zinc950)
                PillButton(t("Workout afronden"), { navigate("${session.path}?afronden=1") }, Modifier.fillMaxWidth(), PillKind.Outline, Lucide.CircleCheck, accent)
            }
            if (asking) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(t("Zeker weten?"), style = css(12, 500), color = Sb.colors.muted)
                PillButton(
                    t("Ja, wis workout"), { actions.submit(WorkoutChanges.deleteSession(session.sessionId, session.name)) },
                    kind = PillKind.Danger, padding = 12.dp, style = css(12, 500),
                )
                PillButton(t("Annuleren"), { asking = false }, kind = PillKind.Ghost, padding = 12.dp, style = css(12, 500), ink = Sb.colors.muted)
            } else Row(
                Modifier.padding(top = 12.dp).tap(shape = CircleShape) { asking = true }.heightIn(min = 44.dp).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Trash2, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                Text(t("Workout annuleren"), style = css(14, 500), color = Sb.colors.muted)
            }
        }
    }
}
