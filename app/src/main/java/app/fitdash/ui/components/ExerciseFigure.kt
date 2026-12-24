package app.fitdash.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.StrokeJoin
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

private class FigureColours(val body: Color, val arm: Color, val far: Color, val prop: Color, val furniture: Color)

// The movement from start to finish and back. With reduced motion the two positions stand side by side instead.
@Composable
fun ExerciseFigure(exercise: Exercise, modifier: Modifier = Modifier) {
    val card = Palette.Card
    val colours = FigureColours(Palette.Accent, lerp(Palette.Accent, Palette.Text, 0.45f), lerp(card, Palette.Accent, 0.4f), Palette.Text, Palette.Muted.copy(alpha = 0.45f))
    val f = exercise.figure
    if (LocalReduceMotion.current) {
        Row(modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.weight(1f).fillMaxHeight()) { figure(f, f.from, colours) }
            Canvas(Modifier.weight(1f).fillMaxHeight()) { figure(f, f.to, colours) }
        }
        return
    }
    val t = rememberInfiniteTransition(label = "exercise").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, delayMillis = 300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "movement",
    )
    Canvas(modifier.clearAndSetSemantics {}) { figure(f, between(f.from, f.to, t.value), colours) }
}

private fun DrawScope.figure(f: Figure, pose: Pose, c: FigureColours) {
    // Cropped to the highest point of the whole movement, so a plank is not a small figure under empty space.
    val top = listOf(f.from, f.to).flatMap { p -> skeleton(p).let { listOf(it.head.y - 8, it.hand.y - 11, it.foot.y - 11) } }
        .plus(listOfNotNull(f.anchor?.y)).plus(f.lines.map { minOf(it[1], it[3]).toFloat() }).min() - 2
    val tall = 97f - top
    val scale = minOf(size.width / 104f, size.height / tall)
    val s = skeleton(pose)
    translate((size.width - 100 * scale) / 2, (size.height - tall * scale) / 2 - top * scale) {
        val px = { p: Point -> Offset(p.x * scale, p.y * scale) }
        val limb = { points: List<Point>, colour: Color, width: Float ->
            val path = Path().apply {
                points.forEachIndexed { i, p -> px(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            drawPath(path, colour, style = Stroke(width * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val line = { x1: Float, y1: Float, x2: Float, y2: Float, colour: Color, width: Float ->
            drawLine(colour, Offset(x1 * scale, y1 * scale), Offset(x2 * scale, y2 * scale), width * scale, StrokeCap.Round)
        }
        line(0f, 94f, 100f, 94f, c.furniture.copy(alpha = 0.25f), 0.8f)
        f.lines.forEach { (x1, y1, x2, y2) -> line(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), c.furniture, 2.6f) }
        val hands = if (f.front) listOf(s.hand, Point(2 * s.hip.x - s.hand.x, s.hand.y)) else listOf(s.hand)
        if (f.front) {
            for (side in listOf(1f, -1f)) {
                val put = { p: Point, out: Float -> Point(s.hip.x + side * (p.x + out - s.hip.x), p.y) }
                limb(listOf(put(s.hip, 4f), put(s.knee, 2f), put(s.foot, 0f)), c.body, 6f)
                limb(listOf(put(s.shoulder, 7f), put(s.elbow, 3f), put(s.hand, 0f)), c.arm, 5f)
            }
            limb(listOf(s.shoulder, s.hip), c.body, 13f)
        } else {
            limb(listOf(s.shoulder, s.farElbow, s.farHand), c.far, 5f)
            limb(listOf(s.hip, s.farKnee, s.farFoot, s.farToe), c.far, 6f)
            limb(listOf(s.shoulder, s.hip), c.body, 9f)
            limb(listOf(s.hip, s.knee, s.foot, s.toe), c.body, 6f)
        }
        drawCircle(c.body, 6f * scale, px(s.head))
        f.anchor?.let { line(it.x, it.y, s.hand.x, s.hand.y, c.prop.copy(alpha = 0.6f), 0.9f) }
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
        if (!f.front) limb(listOf(s.shoulder, s.elbow, s.hand), c.arm, 5f)
    }
}
