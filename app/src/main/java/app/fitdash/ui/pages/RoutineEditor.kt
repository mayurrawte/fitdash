package app.fitdash.ui.pages

import java.util.Locale
import java.time.format.TextStyle
import java.time.LocalTime
import java.time.DayOfWeek
import app.fitdash.ui.formatTime
import app.fitdash.ui.LocalPrefs
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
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
import app.fitdash.settings.RoutineOption
import app.fitdash.settings.RoutineSlot
import app.fitdash.settings.RoutineStore
import app.fitdash.ui.components.tappable
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Type

@Composable
fun RoutineEditor(store: RoutineStore, onDismiss: () -> Unit) {
    val slots by store.flow.collectAsState()
    var editing by remember { mutableStateOf<RoutineSlot?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalTheme.current.bgMid,
        title = { Text("EDIT ROUTINE", style = Type.label, color = Palette.Muted) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                slots.sortedBy { it.time ?: "" }.forEach { slot ->
                    Text(
                        listOfNotNull(slot.time?.let { formatTime(LocalTime.parse(it), LocalPrefs.current.clock24) }, slot.title).joinToString(" · "),
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).tappable({ editing = slot }, "Edit ${slot.title}").padding(Space.s),
                        style = Type.body, color = Palette.Text,
                    )
                }
                Text(
                    "Add an item",
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).tappable({ editing = RoutineSlot("item${System.currentTimeMillis()}", "") }, "Add an item").padding(Space.s),
                    style = Type.body, color = Palette.Accent,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CLOSE", style = Type.label, color = Palette.Muted) } },
    )
    editing?.let { slot ->
        val existing = slots.any { it.id == slot.id }
        var title by remember(slot.id) { mutableStateOf(slot.title) }
        var time by remember(slot.id) { mutableStateOf(slot.time) }
        var on by remember(slot.id) { mutableStateOf(slot.days) }
        var picking by remember(slot.id) { mutableStateOf(false) }
        var prompt by remember(slot.id) { mutableStateOf(slot.prompt ?: "") }
        var target by remember(slot.id) { mutableStateOf(slot.target?.toInt()?.toString() ?: "") }
        var options by remember(slot.id) { mutableStateOf(slot.options.joinToString("\n") { it.name }) }
        val valid = title.isNotBlank()
        val clock24 = LocalPrefs.current.clock24
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = LocalTheme.current.bgMid,
            title = { Text(if (existing) "EDIT ITEM" else "NEW ITEM", style = Type.label, color = Palette.Muted) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    val field = @Composable { value: String, label: String, lines: Int, onChange: (String) -> Unit ->
                        OutlinedTextField(
                            value, onChange, Modifier.fillMaxWidth(), label = { Text(label, style = Type.tiny, color = Palette.Muted) },
                            textStyle = Type.body, singleLine = lines == 1, minLines = lines, colors = fieldColours(),
                        )
                    }
                    field(title, "Name", 1) { title = it }
                    if (slot.auto != null) NumberField(target, "target", Modifier.fillMaxWidth(), digits = 5) { target = it }
                    else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { picking = true }) { Text(time?.let { "At ${formatTime(LocalTime.parse(it), clock24)}" } ?: "Set a time", style = Type.body, color = Palette.Accent) }
                            if (time != null) TextButton(onClick = { time = null }) { Text("CLEAR", style = Type.label, color = Palette.Muted) }
                        }
                        field(prompt, "Question to ask", 1) { prompt = it }
                        field(options, "Choices, one per line (optional)", 3) { options = it }
                    }
                    Text(if (on.isEmpty()) "Every day" else "Only on", style = Type.tiny, color = Palette.Muted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DayOfWeek.entries.forEach { d ->
                            val picked = d in on
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(if (picked) Palette.Accent else Palette.Chip)
                                    .tappable({ on = if (picked) on - d else on + d }, null)
                                    .semantics { selected = picked; contentDescription = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH) },
                                contentAlignment = Alignment.Center,
                            ) { Text(d.name.take(1), style = Type.label, color = if (picked) Palette.OnAccent else Palette.Text) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // A choice keeps its days and note when its name is unchanged.
                        val saved = slot.copy(
                            title = title.trim(), time = time, days = if (on.size == 7) emptySet() else on, prompt = prompt.trim().takeIf { it.isNotEmpty() },
                            target = if (target == slot.target?.toInt()?.toString()) slot.target else target.toDoubleOrNull() ?: slot.target,
                            options = options.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { name -> slot.options.firstOrNull { it.name == name } ?: RoutineOption(name) },
                        )
                        store.save(if (existing) slots.map { if (it.id == slot.id) saved else it } else slots + saved)
                        editing = null
                    },
                    enabled = valid,
                ) { Text("SAVE", style = Type.label, color = if (valid) Palette.Accent else Palette.Faint) }
            },
            dismissButton = {
                if (existing) TextButton(onClick = { store.save(slots.filter { it.id != slot.id }); editing = null }) { Text("REMOVE", style = Type.label, color = Palette.Bad) }
                else TextButton(onClick = { editing = null }) { Text("CANCEL", style = Type.label, color = Palette.Muted) }
            },
        )
        if (picking) TimeDialog("TIME", time?.let(LocalTime::parse) ?: LocalTime.of(9, 0), clock24, onDismiss = { picking = false }) { time = it.toString(); picking = false }
    }
}
