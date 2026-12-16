package app.fitdash.ui.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.fitdash.metrics.Muscle
import app.fitdash.ui.muscleName
import app.fitdash.ui.theme.Palette

class BodyShape(val muscle: Muscle?, val path: Path)

// MuscleMap's view boxes: each body's front and back share one drawing, side by side.
private val VIEW_BOXES = mapOf(
    "male" to (Rect(0f, 95f, 727f, 1375f) to Rect(718f, 95f, 1445f, 1375f)),
    "female" to (Rect(0f, 0f, 650f, 1450f) to Rect(823f, 0f, 1473f, 1450f)),
)

private val shapes = mutableMapOf<String, Map<String, List<BodyShape>>>()

// Outlines from assets/muscles.tsv (tools/musclemap/build.py), parsed once per body.
fun bodyShapes(context: Context, body: String): Map<String, List<BodyShape>> = synchronized(shapes) {
    shapes.getOrPut(body) {
        val bySlug = Muscle.entries.associateBy { it.slug }
        context.assets.open("muscles.tsv").bufferedReader().readLines()
            .map { it.split('\t') }
            .filter { it[0] == body }
            .groupBy({ it[1] }, { BodyShape(bySlug[it[2]], PathParser().parsePathString(it[3]).toPath()) })
    }
}

// Front and back, each muscle filled with the accent by how much it was worked (0 to 1); everything else is outline.
@Composable
fun BodyMap(fill: Map<Muscle, Float>, female: Boolean, modifier: Modifier = Modifier) {
    val body = if (female) "female" else "male"
    val context = LocalContext.current
    val views = remember(body) { bodyShapes(context, body) }
    val (front, back) = VIEW_BOXES.getValue(body)
    val accent = Palette.Accent
    val outline = Palette.Muted.copy(alpha = 0.16f)
    val worked = fill.filterValues { it > 0f }.keys.joinToString { muscleName(it).lowercase() }
    Row(
        modifier.semantics { contentDescription = if (worked.isEmpty()) "Body map, no muscles worked" else "Body map, worked: $worked" },
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        listOf("front" to front, "back" to back).forEach { (view, box) ->
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                val scale = minOf(size.width / box.width, size.height / box.height)
                val left = (size.width - box.width * scale) / 2
                withTransform({ translate(left, 0f); scale(scale, scale, Offset.Zero) }) {
                    translate(-box.left, -box.top) {
                        for (shape in views[view].orEmpty()) {
                            val f = shape.muscle?.let { fill[it] }?.coerceIn(0f, 1f)
                            drawPath(shape.path, if (f != null && f > 0f) accent.copy(alpha = 0.25f + 0.75f * f) else outline)
                        }
                    }
                }
            }
        }
    }
}
