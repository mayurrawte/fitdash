package app.fitdash.ui.pages

import app.fitdash.ui.formatTime
import app.fitdash.ui.LocalPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.fitdash.metrics.ROUTINE_SKIPPED
import app.fitdash.metrics.routineDue
import app.fitdash.metrics.routineFor
import app.fitdash.metrics.routineOpen
import app.fitdash.metrics.suggestedOption
import app.fitdash.settings.JournalStore
import app.fitdash.settings.RoutineSlot
import app.fitdash.ui.components.Pill
import app.fitdash.ui.components.SectionCard
import app.fitdash.ui.components.tappable
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Type
import java.time.LocalDate
import java.time.LocalTime

// Asks about the earliest routine item whose time has come and that has no answer yet; shows nothing when all are answered.
@Composable
fun RoutinePrompt(routine: List<RoutineSlot>, date: LocalDate, journal: JournalStore) {
    val days by journal.flow.collectAsState()
    var choosing by remember { mutableStateOf<RoutineSlot?>(null) }
    val today = routineFor(routine, date)
    val slot = routineDue(today, days[date], LocalTime.now())
    val next = routineOpen(today, days[date]).filter { it != slot }.take(3)
    if (slot == null && next.isNotEmpty()) SectionCard("Up next") { UpNext(next, date) }
    if (slot != null) {
        val suggested = suggestedOption(slot, date)
        val border = Palette.Accent.copy(alpha = 0.45f)
        SectionCard("Routine", trailing = formatTime(LocalTime.parse(slot.time), LocalPrefs.current.clock24)) {
            Text(slot.prompt ?: "Did you do this: ${slot.title}?", style = Type.body, color = Palette.Text)
            (suggested?.name ?: slot.note)?.let { Text(it, Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Muted) }
            Row(Modifier.padding(top = Space.m).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Yes", Palette.Accent, border, { journal.setRoutine(date, slot.id, suggested?.name ?: "") }, Modifier.weight(1f))
                if (slot.options.isNotEmpty()) Pill("Other", Palette.Text, Palette.Divider, { choosing = slot }, Modifier.weight(1f))
                Pill("Not today", Palette.Text, Palette.Divider, { journal.setRoutine(date, slot.id, ROUTINE_SKIPPED) }, Modifier.weight(1f))
            }
            if (next.isNotEmpty()) {
                Text("UP NEXT", Modifier.padding(top = Space.l, bottom = Space.xs), style = Type.label, color = Palette.Muted)
                UpNext(next, date)
            }
        }
    }
    choosing?.let { RoutineChoices(it, date, journal) { choosing = null } }
}

@Composable
private fun UpNext(slots: List<RoutineSlot>, date: LocalDate) {
    slots.forEach { s ->
        Text(
            listOfNotNull(s.time?.let { formatTime(LocalTime.parse(it), LocalPrefs.current.clock24) }, s.title, suggestedOption(s, date)?.name).joinToString(" · "),
            Modifier.padding(top = Space.xs), style = Type.secondary, color = Palette.Muted,
        )
    }
}

@Composable
fun RoutineChoices(slot: RoutineSlot, date: LocalDate, journal: JournalStore, onDismiss: () -> Unit) {
    val days by journal.flow.collectAsState()
    val picked = days[date]?.routine?.get(slot.id)
    val suggested = suggestedOption(slot, date)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text(slot.title.uppercase(), style = Type.label, color = Palette.Muted) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                slot.note?.let { Text(it, Modifier.padding(bottom = Space.s), style = Type.small, color = Palette.Muted) }
                slot.options.forEach { option ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .tappable({ journal.setRoutine(date, slot.id, option.name); onDismiss() }, option.name).padding(Space.s),
                    ) {
                        Text(
                            if (option == suggested) "${option.name} · today" else option.name,
                            style = Type.body, color = if (option.name == picked) Palette.Accent else Palette.Text,
                        )
                        option.note?.let { Text(it, style = Type.small, color = Palette.Muted) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CLOSE", style = Type.label, color = Palette.Muted) } },
        dismissButton = {
            if (picked != null) TextButton(onClick = { journal.setRoutine(date, slot.id, null); onDismiss() }) { Text("CLEAR", style = Type.label, color = Palette.Accent) }
        },
    )
}
