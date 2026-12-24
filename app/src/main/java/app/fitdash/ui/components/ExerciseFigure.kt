package app.fitdash.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import app.fitdash.metrics.Muscle
import app.fitdash.metrics.beat
import app.fitdash.ui.theme.Type
import kotlin.math.hypot
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.fitdash.metrics.Exercise
import app.fitdash.metrics.Figure
import app.fitdash.metrics.Point
import app.fitdash.metrics.Pose
import app.fitdash.metrics.Prop
import app.fitdash.metrics.PropAt
import app.fitdash.metrics.between
import app.fitdash.metrics.skeleton
import app.fitdash.ui.theme.LocalReduceMotion
import app.fitdash.ui.theme.Palette

private class FigureColours(val body: Color, val far: Color, val main: Color, val help: Color, val prop: Color, val furniture: Color)

// The movement at lifting pace, with the working muscles darkening on the hard part. With reduced motion the two positions stand side by side.
@Composable
fun ExerciseFigure(exercise: Exercise, modifier: Modifier = Modifier, large: Boolean = false) {
    val card = Palette.Card
    val colours = FigureColours(
        lerp(card, Palette.Accent, 0.32f), lerp(card, Palette.Accent, 0.17f), Palette.Accent, lerp(card, Palette.Accent, 0.62f),
        Palette.Text, Palette.Muted.copy(alpha = 0.45f),
    )
    val f = exercise.figure
    if (LocalReduceMotion.current) {
        Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.weight(1f).fillMaxHeight()) { figure(exercise, f.from, 1f, colours) }
            Canvas(Modifier.weight(1f).fillMaxHeight()) { figure(exercise, f.to, 1f, colours) }
        }
        return
    }
    val ms = remember(exercise.id) { mutableLongStateOf(0L) }
    var paused by remember(exercise.id) { mutableStateOf(false) }
    LaunchedEffect(exercise.id, paused) {
        if (paused) return@LaunchedEffect
        val from = withFrameMillis { it } - ms.longValue
        while (true) withFrameMillis { ms.longValue = it - from }
    }
    val cue by remember(exercise.id) { derivedStateOf { beat(f.tempo, ms.longValue).cue } }
    Column(if (large) modifier.tappable({ paused = !paused }, if (paused) "Play the movement" else "Pause the movement") else modifier) {
        Canvas(Modifier.weight(1f).fillMaxWidth().clearAndSetSemantics {}) {
            val b = beat(f.tempo, ms.longValue)
            var pose = between(f.from, f.to, b.at)
            // The foot swinging forward leaves the floor.
            if (f.tempo.walk) {
                val lift = 6 * sin(Math.PI * b.at).toFloat()
                pose = if (b.back) pose.copy(foot = Point(pose.foot.x, pose.foot.y - lift)) else pose.copy(farFoot = Point(pose.farFoot.x, pose.farFoot.y - lift))
            }
            figure(exercise, pose, b.effort, colours)
        }
        if (large) Text(
            if (paused) "Paused. Tap to play" else cue,
            Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {},
            style = Type.body.copy(fontWeight = FontWeight.SemiBold), color = if (paused) Palette.Muted else Palette.Accent, textAlign = TextAlign.Center,
        )
    }
}

private fun DrawScope.figure(e: Exercise, pose: Pose, effort: Float, c: FigureColours) {
    val f = e.figure
    // Cropped to the highest point of the whole movement, so a plank is not a small figure under empty space.
    val top = listOf(f.from, f.to).flatMap { p -> skeleton(p).let { listOf(it.head.y - 8, it.hand.y - 11, it.foot.y - 11) } }
        .plus(listOfNotNull(f.anchor?.y)).plus(f.lines.map { minOf(it[1], it[3]).toFloat() }).min() - 2
    val tall = 97f - top
    val scale = minOf(size.width / 104f, size.height / tall)
    val s = skeleton(pose)
    translate((size.width - 100 * scale) / 2, (size.height - tall * scale) / 2 - top * scale) {
        val px = { p: Point -> Offset(p.x * scale, p.y * scale) }
        val line = { x1: Float, y1: Float, x2: Float, y2: Float, colour: Color, width: Float ->
            drawLine(colour, Offset(x1 * scale, y1 * scale), Offset(x2 * scale, y2 * scale), width * scale, StrokeCap.Round)
        }
        val dot = { p: Point, r: Float, colour: Color -> drawCircle(colour, r * scale, px(p)) }
        // A limb that narrows from one joint to the next.
        val part = { a: Point, ra: Float, b: Point, rb: Float, colour: Color ->
            val d = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.01f)
            val nx = -(b.y - a.y) / d
            val ny = (b.x - a.x) / d
            drawPath(Path().apply {
                val corners = listOf(Point(a.x + nx * ra, a.y + ny * ra), Point(b.x + nx * rb, b.y + ny * rb), Point(b.x - nx * rb, b.y - ny * rb), Point(a.x - nx * ra, a.y - ny * ra))
                corners.forEachIndexed { i, p -> px(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                close()
            }, colour)
            dot(a, ra, colour)
            dot(b, rb, colour)
        }
        val shade = { m: Muscle ->
            when (m) {
                in e.work.primary -> lerp(c.body, c.main, 0.45f + 0.55f * effort)
                in e.work.secondary -> lerp(c.body, c.help, 0.35f + 0.65f * effort)
                else -> null
            }
        }
        // A muscle lying along the bone from a to b, between two fractions of its length; out is the side it is on, 1 being the front.
        val muscle = { m: Muscle, a: Point, b: Point, start: Float, end: Float, out: Float, thick: Float ->
            shade(m)?.let { colour ->
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = hypot(dx, dy).coerceAtLeast(0.01f)
                val on = { t: Float, side: Float -> px(Point(a.x + dx * t + dy / d * side, a.y + dy * t - dx / d * side)) }
                val p0 = on(start, out * thick * 0.35f)
                val p1 = on(end, out * thick * 0.35f)
                val bulge = on((start + end) / 2, out * thick * 1.9f)
                val inner = on((start + end) / 2, -out * thick * 0.5f)
                drawPath(Path().apply {
                    moveTo(p0.x, p0.y)
                    quadraticTo(bulge.x, bulge.y, p1.x, p1.y)
                    quadraticTo(inner.x, inner.y, p0.x, p0.y)
                    close()
                }, colour)
            }
        }
        val leg = { hip: Point, knee: Point, foot: Point, toe: Point, colour: Color, near: Boolean ->
            part(hip, 5.2f, knee, 3.3f, colour)
            part(knee, 3.3f, foot, 2.1f, colour)
            part(foot, 2.2f, toe, 1.5f, colour)
            if (near) {
                muscle(Muscle.QUADRICEPS, hip, knee, 0.05f, 0.95f, 1f, 4.3f)
                muscle(Muscle.HAMSTRING, hip, knee, 0.12f, 0.98f, -1f, 4f)
                muscle(Muscle.CALVES, knee, foot, 0.05f, 0.7f, -1f, 3f)
            }
        }
        val arm = { shoulder: Point, elbow: Point, hand: Point, colour: Color, grow: Float ->
            part(shoulder, 3.5f + grow, elbow, 2.5f + grow, colour)
            part(elbow, 2.5f + grow, hand, 1.9f + grow, colour)
            dot(hand, 2.3f + grow, colour)
        }
        val armMuscles = { shoulder: Point, elbow: Point, hand: Point, side: Float ->
            muscle(Muscle.BICEPS, shoulder, elbow, 0.2f, 0.98f, side, 2.9f)
            muscle(Muscle.TRICEPS, shoulder, elbow, 0.15f, 0.95f, -side, 2.9f)
            muscle(Muscle.FOREARM, elbow, hand, 0f, 0.8f, side, 2.2f)
            shade(Muscle.DELTOIDS)?.let { part(shoulder, 3.7f, Point(shoulder.x + (elbow.x - shoulder.x) * 0.3f, shoulder.y + (elbow.y - shoulder.y) * 0.3f), 2.4f, it) }
        }
        line(0f, 94f, 100f, 94f, c.furniture.copy(alpha = 0.25f), 0.8f)
        f.lines.forEach { (x1, y1, x2, y2) -> line(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), c.furniture, 2.6f) }
        val hands = if (f.front) listOf(s.hand, Point(2 * s.hip.x - s.hand.x, s.hand.y)) else listOf(s.hand)
        if (f.front) {
            part(s.shoulder, 2.4f, s.head, 2.4f, c.body)
            part(Point(s.shoulder.x - 4, s.shoulder.y + 2), 4f, Point(s.shoulder.x + 4, s.shoulder.y + 2), 4f, c.body)
            part(Point(s.shoulder.x, s.shoulder.y + 3), 7f, s.hip, 6f, c.body)
            shade(Muscle.CHEST)?.let { for (side in listOf(1f, -1f)) part(Point(s.shoulder.x + side * 2.4f, s.shoulder.y + 5), 2.6f, Point(s.shoulder.x + side * 4.6f, s.shoulder.y + 4), 2.6f, it) }
            for (side in listOf(1f, -1f)) {
                val put = { p: Point, out: Float -> Point(s.hip.x + side * (p.x + out - s.hip.x), p.y) }
                part(put(s.hip, 3f), 4.4f, put(s.knee, 2f), 3.2f, c.body)
                part(put(s.knee, 2f), 3.2f, put(s.foot, 0f), 2.2f, c.body)
                arm(put(s.shoulder, 7f), put(s.elbow, 3f), put(s.hand, 0f), c.body, 0f)
                armMuscles(put(s.shoulder, 7f), put(s.elbow, 3f), put(s.hand, 0f), side)
            }
        } else {
            arm(s.shoulder, s.farElbow, s.farHand, c.far, 0f)
            leg(s.hip, s.farKnee, s.farFoot, s.farToe, c.far, false)
            part(s.shoulder, 2.6f, s.head, 2.4f, c.body)
            part(s.shoulder, 5.6f, s.hip, 5.2f, c.body)
            leg(s.hip, s.knee, s.foot, s.toe, c.body, true)
            // Measured from hip to shoulder, the front of the body is on the negative side.
            muscle(Muscle.CHEST, s.hip, s.shoulder, 0.55f, 1.05f, -1f, 5f)
            muscle(Muscle.ABS, s.hip, s.shoulder, 0.05f, 0.62f, -1f, 4.4f)
            muscle(Muscle.OBLIQUES, s.hip, s.shoulder, 0.12f, 0.55f, 1f, 1.6f)
            muscle(Muscle.UPPER_BACK, s.hip, s.shoulder, 0.42f, 1f, 1f, 4.8f)
            muscle(Muscle.LOWER_BACK, s.hip, s.shoulder, 0.02f, 0.45f, 1f, 4.2f)
            muscle(Muscle.TRAPEZIUS, s.hip, s.head, 0.6f, 0.92f, 1f, 3.6f)
            shade(Muscle.GLUTEAL)?.let { colour ->
                val dx = (s.shoulder.x - s.hip.x) / 27f
                val dy = (s.shoulder.y - s.hip.y) / 27f
                dot(Point(s.hip.x + dy * 2.4f - dx * 0.5f, s.hip.y - dx * 2.4f - dy * 0.5f), 4.6f, colour)
            }
        }
        dot(s.head, 5.8f, c.body)
        f.anchor?.let {
            line(it.x, it.y, s.hand.x, s.hand.y, c.prop.copy(alpha = 0.6f), 0.9f)
            if (f.front) line(2 * s.hip.x - it.x, it.y, hands[1].x, hands[1].y, c.prop.copy(alpha = 0.6f), 0.9f)
        }
        val spots = when (f.propAt) {
            PropAt.HAND -> hands
            PropAt.HIP -> listOf(Point(s.hip.x, s.hip.y - 6))
            PropAt.SHOULDER -> listOf(Point(s.shoulder.x - 3, s.shoulder.y))
            PropAt.FOOT -> listOf(s.foot)
        }
        for (p in spots) when (f.prop) {
            Prop.NONE -> Unit
            Prop.BARBELL -> {
                drawCircle(c.prop.copy(alpha = 0.35f), 9f * scale, px(p))
                drawCircle(c.prop, 9f * scale, px(p), style = Stroke(1.4f * scale))
                drawCircle(c.prop, 1.6f * scale, px(p))
            }
            Prop.DUMBBELL -> {
                line(p.x - 4f, p.y, p.x + 4f, p.y, c.prop, 1.6f)
                line(p.x - 4.5f, p.y - 2.4f, p.x - 4.5f, p.y + 2.4f, c.prop, 2.6f)
                line(p.x + 4.5f, p.y - 2.4f, p.x + 4.5f, p.y + 2.4f, c.prop, 2.6f)
            }
            Prop.KETTLEBELL -> drawCircle(c.prop, 4.4f * scale, px(Point(p.x + 2, p.y + 4)))
            Prop.GRIP -> line(p.x, p.y - 3f, p.x, p.y + 3f, c.prop, 2.4f)
            Prop.SLED -> line(p.x + 6f, p.y + 9f, p.x - 9f, p.y - 9f, c.furniture, 3.4f)
        }
        if (!f.front) {
            // A thin pale edge keeps the arm readable over the body.
            arm(s.shoulder, s.elbow, s.hand, c.far, 0.6f)
            arm(s.shoulder, s.elbow, s.hand, c.body, 0f)
            armMuscles(s.shoulder, s.elbow, s.hand, 1f)
        }
    }
}
