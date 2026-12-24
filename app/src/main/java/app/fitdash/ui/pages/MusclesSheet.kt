package app.fitdash.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.fitdash.metrics.Gender
import app.fitdash.metrics.Muscle
import app.fitdash.metrics.TodayData
import app.fitdash.metrics.muscleFill
import app.fitdash.ui.LocalPrefs
import app.fitdash.ui.NOT_MEDICAL
import app.fitdash.ui.components.BodyMap
import app.fitdash.ui.components.SectionCard
import app.fitdash.ui.muscleName
import app.fitdash.ui.theme.LocalTheme
import app.fitdash.ui.theme.Palette
import app.fitdash.ui.theme.Space
import app.fitdash.ui.theme.Type
import java.time.temporal.ChronoUnit

private const val REST_NOTE_DAYS = 10

// The week's lifting by muscle: the body map large, sets per muscle, and what has rested a while.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusclesSheet(data: TodayData, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalTheme.current.bgMid) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.xxl)) {
            Text("MUSCLES · 7 DAYS", Modifier.padding(horizontal = Space.xl), style = Type.label, color = Palette.Muted)
            BodyMap(
                muscleFill(data.muscleSets),
                LocalPrefs.current.gender == Gender.FEMALE,
                Modifier.fillMaxWidth().height(320.dp).padding(horizontal = Space.xl, vertical = Space.l),
            )
            if (data.muscleSets.isNotEmpty()) {
                SectionCard("SETS PER MUSCLE", trailing = "half a set for a helping muscle") {
                    data.muscleSets.entries.sortedByDescending { it.value }.forEachIndexed { i, (m, sets) ->
                        Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else Space.s), verticalAlignment = Alignment.CenterVertically) {
                            Text(muscleName(m), Modifier.weight(1f), style = Type.small, color = Palette.Text)
                            Text(if (sets % 1.0 == 0.0) sets.toInt().toString() else "%.1f".format(sets), style = Type.small, color = Palette.Muted)
                        }
                    }
                }
            }
            val rested = Muscle.entries.filter { m ->
                val last = data.lastTrained[m]
                last == null || ChronoUnit.DAYS.between(last, data.date) >= REST_NOTE_DAYS
            }
            if (rested.isNotEmpty()) {
                Text(
                    "Not worked for $REST_NOTE_DAYS+ days: " + rested.joinToString { muscleName(it).lowercase() } + ".",
                    Modifier.padding(horizontal = Space.xl, vertical = Space.l),
                    style = Type.body,
                    color = Palette.Muted,
                )
            }
            Text(
                "Counted from workouts you do in fitdash and sets other apps save to Health Connect. Lifts those apps save without a name count as sets but fill no muscle.",
                Modifier.padding(horizontal = Space.xl),
                style = Type.small,
                color = Palette.Muted,
            )
            Text(NOT_MEDICAL, Modifier.padding(horizontal = Space.xl, vertical = Space.m), style = Type.tiny, color = Palette.Faint)
        }
    }
}
