package app.fitdash.metrics

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class Place(val label: String) { GYM("Gym"), HOME("Home") }

enum class Move(val label: String) { SQUAT("Legs"), PUSH("Push"), PULL("Pull"), HINGE("Hips and back"), CORE("Core") }

enum class Load { NONE, DUMBBELLS, DUMBBELL, BARBELL, MACHINE, BAND }

data class Point(val x: Float, val y: Float)

// One position on a 100-wide grid, side on and facing right, floor at y = 92. Torso is degrees from upright, positive leaning forward.
// The far arm and leg follow the near ones unless given. Knees and elbows are worked out from the hip, shoulder, hand and foot.
data class Pose(
    val hip: Point, val torso: Float, val hand: Point, val foot: Point,
    val farHand: Point = hand, val farFoot: Point = foot, val toe: Float = 0f,
)

enum class Prop { NONE, DUMBBELL, BARBELL, KETTLEBELL, GRIP, SLED }

enum class PropAt { HAND, HIP, SHOULDER, FOOT }

data class Figure(
    val from: Pose, val to: Pose,
    val prop: Prop = Prop.NONE, val propAt: PropAt = PropAt.HAND,
    // Bench, seat, wall or step, as x1, y1, x2, y2.
    val lines: List<List<Int>> = emptyList(),
    // Where a cable or band is fixed.
    val anchor: Point? = null,
    val front: Boolean = false,
    val tempo: Tempo,
)

// Which way the work is: towards the second pose, on the way back from it, or throughout.
enum class Hard { OUT, BACK, ALL }

data class Tempo(
    val out: String, val back: String, val hard: Hard = Hard.OUT, val pause: String = "Pause",
    val outMs: Int = 1000, val pauseMs: Int = 600, val backMs: Int = 2200, val walk: Boolean = false,
)

private fun lowerFirst(down: String, up: String) = Tempo(down, up, Hard.BACK, outMs = 2200, backMs = 1000)

// Where the movement is: how far towards the second pose, what to do now, and how hard the muscles work, 0 to 1.
data class Beat(val at: Float, val cue: String, val effort: Float, val back: Boolean)

private const val SETTLE_MS = 400

fun beat(t: Tempo, ms: Long): Beat {
    val now = (ms % (t.outMs + t.pauseMs + t.backMs + SETTLE_MS)).toInt()
    val back = now >= t.outMs + t.pauseMs
    val x = if (back) ((now - t.outMs - t.pauseMs) / t.backMs.toFloat()).coerceAtMost(1f) else (now / t.outMs.toFloat()).coerceAtMost(1f)
    val eased = x * x * (3 - 2 * x)
    val at = if (back) 1 - eased else eased
    val work = when (t.hard) {
        Hard.OUT -> at
        Hard.BACK -> if (back) sin(Math.PI * x).toFloat() else 0f
        Hard.ALL -> 1f
    }
    return Beat(at, if (back) t.back else if (now < t.outMs) t.out else t.pause, work, back)
}

data class Exercise(
    val id: String, val name: String, val move: Move, val places: Set<Place>, val load: Load,
    // Health Connect's segment type, or WEIGHTLIFTING when it has no name for the lift.
    val segment: Int,
    val work: MuscleWork,
    // Repetitions, or seconds when timed.
    val low: Int, val high: Int,
    val steps: List<String>, val tip: String,
    val figure: Figure,
    val timed: Boolean = false, val eachSide: Boolean = false, val sets: Int = 3,
)

data class Skeleton(
    val head: Point, val shoulder: Point, val hip: Point,
    val elbow: Point, val hand: Point, val knee: Point, val foot: Point, val toe: Point,
    val farElbow: Point, val farHand: Point, val farKnee: Point, val farFoot: Point, val farToe: Point,
)

private const val TORSO = 27f
private const val ARM = 14f
private const val LEG = 21f

fun between(a: Pose, b: Pose, t: Float): Pose {
    val f = { x: Float, y: Float -> x + (y - x) * t }
    val p = { x: Point, y: Point -> Point(f(x.x, y.x), f(x.y, y.y)) }
    return Pose(p(a.hip, b.hip), f(a.torso, b.torso), p(a.hand, b.hand), p(a.foot, b.foot), p(a.farHand, b.farHand), p(a.farFoot, b.farFoot), f(a.toe, b.toe))
}

fun skeleton(p: Pose): Skeleton {
    val lean = Math.toRadians(p.torso.toDouble())
    val dir = Point(sin(lean).toFloat(), -cos(lean).toFloat())
    val shoulder = Point(p.hip.x + TORSO * dir.x, p.hip.y + TORSO * dir.y)
    // The middle joint and the end of a two-part limb; an end out of reach is pulled in to full stretch.
    val limb = { from: Point, end: Point, part: Float, side: Float ->
        val dx = end.x - from.x
        val dy = end.y - from.y
        val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val reach = d.coerceAtMost(2 * part)
        val out = side * sqrt(part * part - reach * reach / 4)
        val ux = dx / d
        val uy = dy / d
        Point(from.x + ux * reach / 2 + uy * out, from.y + uy * reach / 2 - ux * out) to Point(from.x + ux * reach, from.y + uy * reach)
    }
    val turn = Math.toRadians(p.toe.toDouble())
    val toe = { foot: Point -> Point(foot.x + 6 * cos(turn).toFloat(), foot.y + 6 * sin(turn).toFloat()) }
    val (elbow, hand) = limb(shoulder, p.hand, ARM, -1f)
    val (farElbow, farHand) = limb(shoulder, p.farHand, ARM, -1f)
    val (knee, foot) = limb(p.hip, p.foot, LEG, 1f)
    val (farKnee, farFoot) = limb(p.hip, p.farFoot, LEG, 1f)
    return Skeleton(
        Point(shoulder.x + 10 * dir.x, shoulder.y + 10 * dir.y), shoulder, p.hip, elbow, hand, knee, foot, toe(foot),
        farElbow, farHand, farKnee, farFoot, toe(farFoot),
    )
}

private fun at(x: Int, y: Int) = Point(x.toFloat(), y.toFloat())

private val GYM = setOf(Place.GYM)
private val HOME = setOf(Place.HOME)
private val BOTH = setOf(Place.GYM, Place.HOME)

private fun work(vararg main: Muscle, help: Set<Muscle> = emptySet()) = MuscleWork(main.toSet(), help)

private val STAND = Pose(at(48, 48), 2f, at(51, 49), at(48, 90))

val EXERCISES: List<Exercise> = listOf(
    // Legs
    Exercise(
        "bodyweight_squat", "Bodyweight squat", Move.SQUAT, HOME, Load.NONE, SegmentType.SQUAT, SEGMENT_MUSCLES.getValue(SegmentType.SQUAT), 10, 15,
        listOf("Stand with feet shoulder-width apart, toes turned out a little.", "Push your hips back and bend your knees, as if sitting on a low chair.", "Go as low as you can with your heels down and chest up.", "Push the floor away to stand."),
        "Keep your knees pointing the same way as your toes.",
        Figure(STAND, Pose(at(36, 68), 35f, at(78, 46), at(48, 90)), tempo = lowerFirst("Sit down slowly", "Stand up")),
    ),
    Exercise(
        "goblet_squat", "Goblet squat", Move.SQUAT, BOTH, Load.DUMBBELL, SegmentType.SQUAT, SEGMENT_MUSCLES.getValue(SegmentType.SQUAT), 8, 12,
        listOf("Hold one dumbbell upright against your chest with both hands.", "Stand with feet shoulder-width apart.", "Sit down between your knees, keeping the weight close.", "Push through your whole foot to stand."),
        "If your heels lift, go a little less deep.",
        Figure(Pose(at(48, 48), 2f, at(58, 31), at(48, 90)), Pose(at(37, 68), 28f, at(60, 55), at(48, 90)), Prop.DUMBBELL, tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "barbell_squat", "Barbell squat", Move.SQUAT, GYM, Load.BARBELL, SegmentType.SQUAT, SEGMENT_MUSCLES.getValue(SegmentType.SQUAT), 6, 10,
        listOf("Set the bar in the rack at chest height, with the safety bars on.", "Rest it across your upper back, not your neck, and step back.", "Take a breath, brace your stomach and sit down.", "Drive up, keeping your back straight."),
        "Start with the empty bar, which usually weighs 20 kg.",
        Figure(Pose(at(48, 48), 6f, at(56, 27), at(48, 90)), Pose(at(36, 68), 38f, at(60, 53), at(48, 90)), Prop.BARBELL, PropAt.SHOULDER, tempo = lowerFirst("Lower slowly", "Drive up")),
    ),
    Exercise(
        "leg_press", "Leg press", Move.SQUAT, GYM, Load.MACHINE, SegmentType.LEG_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.LEG_PRESS), 8, 12,
        listOf("Sit with your back and hips flat against the pad.", "Put your feet shoulder-width apart in the middle of the plate.", "Release the safety and lower until your knees are at about a right angle.", "Push back up without locking your knees."),
        "Stop lowering if your hips lift off the seat.",
        Figure(Pose(at(34, 74), -45f, at(36, 72), at(52, 58), toe = -131f), Pose(at(34, 74), -45f, at(36, 72), at(64, 48), toe = -131f), Prop.SLED, PropAt.FOOT, listOf(listOf(9, 58, 29, 79), listOf(29, 79, 42, 79), listOf(34, 79, 34, 92)), tempo = Tempo("Push", "Lower slowly")),
    ),
    Exercise(
        "reverse_lunge", "Reverse lunge", Move.SQUAT, BOTH, Load.NONE, SegmentType.LUNGE, SEGMENT_MUSCLES.getValue(SegmentType.LUNGE), 8, 12,
        listOf("Stand tall with feet hip-width apart.", "Take a long step back and lower your back knee towards the floor.", "Keep most of your weight on the front foot.", "Push through the front heel to come back up, then change legs."),
        "Hold a wall or chair if you wobble.",
        Figure(STAND, Pose(at(42, 66), 3f, at(46, 66), at(58, 90), farFoot = at(20, 86)), tempo = lowerFirst("Step back and lower", "Step forward")), eachSide = true,
    ),
    Exercise(
        "split_squat", "Dumbbell split squat", Move.SQUAT, BOTH, Load.DUMBBELLS, SegmentType.LUNGE, SEGMENT_MUSCLES.getValue(SegmentType.LUNGE), 8, 12,
        listOf("Hold a dumbbell in each hand and take one long step forward.", "Stay in that split stance for the whole set.", "Lower straight down until your back knee is near the floor.", "Push up through the front foot, then change legs."),
        "Move up and down, not forward and back.",
        Figure(Pose(at(42, 54), 2f, at(44, 55), at(58, 90), farFoot = at(24, 87)), Pose(at(42, 66), 3f, at(44, 67), at(58, 90), farFoot = at(20, 86)), Prop.DUMBBELL, tempo = lowerFirst("Lower slowly", "Push up")), eachSide = true,
    ),
    Exercise(
        "step_up", "Step-up", Move.SQUAT, BOTH, Load.NONE, SegmentType.LUNGE, SEGMENT_MUSCLES.getValue(SegmentType.LUNGE), 8, 12,
        listOf("Stand facing a firm step or low bench.", "Put one whole foot on it.", "Lean forward a little and stand up on that leg.", "Lower slowly, then change legs."),
        "Try not to push off the back foot.",
        Figure(Pose(at(46, 50), 12f, at(50, 50), at(62, 78), farFoot = at(44, 90)), Pose(at(62, 37), 2f, at(65, 38), at(62, 78), farFoot = at(60, 78)), lines = listOf(listOf(56, 82, 82, 82), listOf(56, 82, 56, 92), listOf(82, 82, 82, 92)), tempo = Tempo("Step up", "Step down slowly")), eachSide = true,
    ),
    Exercise(
        "leg_extension", "Leg extension", Move.SQUAT, GYM, Load.MACHINE, SegmentType.LEG_EXTENSION, SEGMENT_MUSCLES.getValue(SegmentType.LEG_EXTENSION), 10, 15,
        listOf("Sit with your knees in line with the machine's pivot.", "Rest the pad just above your feet.", "Straighten your legs smoothly.", "Lower slowly, without dropping the weight."),
        "Hold for a moment at the top.",
        Figure(Pose(at(36, 62), -8f, at(40, 62), at(57, 83)), Pose(at(36, 62), -8f, at(40, 62), at(77, 60), toe = -70f), lines = listOf(listOf(26, 67, 52, 67), listOf(26, 67, 21, 34), listOf(38, 67, 38, 92)), tempo = Tempo("Straighten", "Lower slowly")),
    ),
    Exercise(
        "wall_sit", "Wall sit", Move.SQUAT, HOME, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.QUADRICEPS, help = setOf(Muscle.GLUTEAL)), 20, 45,
        listOf("Lean your back against a wall.", "Walk your feet forward and slide down.", "Stop when your knees are at about a right angle.", "Hold and keep breathing."),
        "Sit higher if your knees feel uncomfortable.",
        Figure(Pose(at(30, 50), 0f, at(32, 52), at(48, 88)), Pose(at(30, 69), 0f, at(46, 64), at(51, 90)), lines = listOf(listOf(23, 0, 23, 92)), tempo = Tempo("Slide down", "Rest", Hard.OUT, "Hold and breathe", 900, 4000, 900)), timed = true,
    ),
    Exercise(
        "calf_raise", "Calf raise", Move.SQUAT, BOTH, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.CALVES), 12, 20,
        listOf("Stand tall and hold a wall for balance.", "Rise onto the balls of your feet.", "Pause at the top.", "Lower slowly until your heels touch the floor."),
        "Use one leg at a time when this gets easy.",
        Figure(Pose(at(48, 48), 0f, at(70, 36), at(48, 90)), Pose(at(48, 42), 0f, at(70, 32), at(48, 85), toe = 60f), lines = listOf(listOf(74, 0, 74, 92)), tempo = Tempo("Rise up", "Lower slowly")),
    ),
    Exercise(
        "seated_calf_raise", "Seated calf raise", Move.SQUAT, GYM, Load.MACHINE, SegmentType.WEIGHTLIFTING, work(Muscle.CALVES), 12, 20,
        listOf("Sit with the pad resting just above your knees.", "Put the balls of your feet on the step.", "Push up onto your toes and pause.", "Lower slowly until your calves stretch."),
        "Do not bounce at the bottom.",
        Figure(Pose(at(38, 62), 0f, at(56, 54), at(60, 87), toe = -10f), Pose(at(38, 62), 0f, at(56, 52), at(59, 82), toe = 45f), lines = listOf(listOf(28, 67, 48, 67), listOf(36, 67, 36, 92), listOf(63, 91, 72, 91)), tempo = Tempo("Rise up", "Lower slowly")),
    ),
    // Push
    Exercise(
        "push_up", "Push-up", Move.PUSH, BOTH, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.CHEST, help = setOf(Muscle.TRICEPS, Muscle.DELTOIDS, Muscle.ABS)), 6, 15,
        listOf("Put your hands a little wider than your shoulders.", "Make a straight line from head to heels.", "Lower until your chest is just above the floor.", "Push the floor away."),
        "If your hips sag, switch to knee push-ups.",
        Figure(Pose(at(45, 73), 68f, at(70, 90), at(3, 89), toe = 60f), Pose(at(48, 84), 85f, at(70, 90), at(3, 89), toe = 60f), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "incline_push_up", "Incline push-up", Move.PUSH, BOTH, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.CHEST, help = setOf(Muscle.TRICEPS, Muscle.DELTOIDS, Muscle.ABS)), 8, 15,
        listOf("Put your hands on a firm table, bench or counter.", "Walk your feet back until your body is straight.", "Bend your elbows and bring your chest to the edge.", "Push back to straight arms."),
        "A higher surface makes it easier.",
        Figure(Pose(at(42, 61), 50f, at(77, 66), at(7, 90), toe = 45f), Pose(at(47, 69), 62f, at(77, 66), at(7, 90), toe = 45f), lines = listOf(listOf(71, 69, 95, 69), listOf(90, 69, 90, 92)), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "knee_push_up", "Knee push-up", Move.PUSH, HOME, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.CHEST, help = setOf(Muscle.TRICEPS, Muscle.DELTOIDS)), 8, 15,
        listOf("Kneel and put your hands wider than your shoulders.", "Move forward until you are straight from head to knees.", "Lower your chest towards the floor.", "Push back up."),
        "Put a towel or mat under your knees.",
        Figure(Pose(at(42, 78), 57f, at(65, 90), at(7, 76), toe = -140f), Pose(at(45, 85), 80f, at(65, 90), at(7, 76), toe = -140f), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "dumbbell_bench", "Dumbbell bench press", Move.PUSH, GYM, Load.DUMBBELLS, SegmentType.BENCH_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.BENCH_PRESS), 8, 12,
        listOf("Lie on a flat bench with your feet on the floor.", "Hold the dumbbells over your chest with straight arms.", "Lower them to the sides of your chest.", "Press up and slightly together."),
        "Keep your elbows a little below shoulder height.",
        Figure(Pose(at(54, 63), -90f, at(28, 35), at(72, 90)), Pose(at(54, 63), -90f, at(35, 56), at(72, 90)), Prop.DUMBBELL, lines = listOf(listOf(12, 68, 60, 68), listOf(20, 68, 20, 92), listOf(52, 68, 52, 92)), tempo = lowerFirst("Lower slowly", "Press up")),
    ),
    Exercise(
        "barbell_bench", "Barbell bench press", Move.PUSH, GYM, Load.BARBELL, SegmentType.BENCH_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.BENCH_PRESS), 6, 10,
        listOf("Lie with your eyes under the bar and feet on the floor.", "Grip a little wider than your shoulders and lift the bar out.", "Lower it to the middle of your chest.", "Press up until your arms are straight."),
        "Use safety arms or ask someone to spot you.",
        Figure(Pose(at(54, 63), -90f, at(28, 35), at(72, 90)), Pose(at(54, 63), -90f, at(33, 55), at(72, 90)), Prop.BARBELL, lines = listOf(listOf(12, 68, 60, 68), listOf(20, 68, 20, 92), listOf(52, 68, 52, 92)), tempo = lowerFirst("Lower slowly", "Press up")),
    ),
    Exercise(
        "incline_dumbbell_press", "Incline dumbbell press", Move.PUSH, GYM, Load.DUMBBELLS, SegmentType.BENCH_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.BENCH_PRESS), 8, 12,
        listOf("Set the bench to a low slope, about a third of the way up.", "Hold the dumbbells above your shoulders with straight arms.", "Lower them to the sides of your upper chest.", "Press up and slightly together."),
        "If your shoulders do most of the work, lower the slope.",
        Figure(Pose(at(48, 66), -50f, at(29, 21), at(68, 90)), Pose(at(48, 66), -50f, at(38, 40), at(68, 90)), Prop.DUMBBELL, lines = listOf(listOf(21, 50, 45, 71), listOf(45, 71, 58, 71), listOf(32, 60, 32, 92), listOf(54, 71, 54, 92)), tempo = lowerFirst("Lower slowly", "Press up")),
    ),
    Exercise(
        "cable_fly", "Cable fly", Move.PUSH, GYM, Load.MACHINE, SegmentType.WEIGHTLIFTING, work(Muscle.CHEST, help = setOf(Muscle.DELTOIDS)), 10, 15,
        listOf("Stand between the cables with a handle in each hand.", "Open your arms wide with a small bend in your elbows.", "Bring your hands together in front of your chest, as if hugging a tree.", "Open slowly until your chest stretches."),
        "The seated chest fly machine works the same way.",
        Figure(Pose(at(50, 48), 0f, at(78, 26), at(56, 90)), Pose(at(50, 48), 0f, at(54, 36), at(56, 90)), Prop.GRIP, anchor = at(100, 12), front = true, tempo = Tempo("Bring together", "Open slowly", pause = "Squeeze")),
    ),
    Exercise(
        "chest_press", "Machine chest press", Move.PUSH, GYM, Load.MACHINE, SegmentType.BENCH_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.BENCH_PRESS), 8, 12,
        listOf("Set the seat so the handles are level with your chest.", "Sit with your back flat against the pad.", "Push the handles forward until your arms are nearly straight.", "Come back slowly."),
        "Keep your shoulders down, away from your ears.",
        Figure(Pose(at(34, 63), -5f, at(43, 46), at(55, 84)), Pose(at(34, 63), -5f, at(59, 43), at(55, 84)), Prop.GRIP, lines = listOf(listOf(25, 68, 48, 68), listOf(25, 68, 22, 28), listOf(36, 68, 36, 92)), tempo = Tempo("Push", "Back slowly")),
    ),
    Exercise(
        "floor_press", "Dumbbell floor press", Move.PUSH, HOME, Load.DUMBBELLS, SegmentType.BENCH_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.BENCH_PRESS), 8, 12,
        listOf("Lie on your back with your knees bent.", "Hold the dumbbells over your chest.", "Lower until your upper arms touch the floor.", "Pause, then press up."),
        "Good for home, since you need no bench.",
        Figure(Pose(at(54, 87), -90f, at(28, 60), at(76, 90)), Pose(at(54, 87), -90f, at(38, 75), at(76, 90)), Prop.DUMBBELL, tempo = lowerFirst("Lower slowly", "Press up")),
    ),
    Exercise(
        "shoulder_press", "Dumbbell shoulder press", Move.PUSH, BOTH, Load.DUMBBELLS, SegmentType.SHOULDER_PRESS, SEGMENT_MUSCLES.getValue(SegmentType.SHOULDER_PRESS), 8, 12,
        listOf("Sit tall with a dumbbell at each shoulder.", "Brace your stomach.", "Press up until your arms are straight.", "Lower slowly back to your shoulders."),
        "If your lower back arches, use a lighter weight.",
        Figure(Pose(at(40, 62), 0f, at(49, 31), at(61, 84)), Pose(at(40, 62), 0f, at(42, 8), at(61, 84)), Prop.DUMBBELL, lines = listOf(listOf(30, 67, 54, 67), listOf(30, 67, 30, 36), listOf(42, 67, 42, 92)), tempo = Tempo("Press up", "Lower slowly")),
    ),
    Exercise(
        "pike_push_up", "Pike push-up", Move.PUSH, HOME, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.DELTOIDS, help = setOf(Muscle.TRICEPS, Muscle.TRAPEZIUS)), 5, 12,
        listOf("Start in a push-up position and walk your feet in.", "Lift your hips high to make an upside-down V.", "Bend your elbows and lower your head towards the floor.", "Push back up."),
        "Go only as low as you can control.",
        Figure(Pose(at(47, 52), 125f, at(82, 90), at(22, 86), toe = 40f), Pose(at(49, 55), 140f, at(82, 90), at(22, 86), toe = 40f), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "lateral_raise", "Lateral raise", Move.PUSH, BOTH, Load.DUMBBELLS, SegmentType.LATERAL_RAISE, SEGMENT_MUSCLES.getValue(SegmentType.LATERAL_RAISE), 10, 15,
        listOf("Stand with a light dumbbell in each hand.", "Bend your elbows a little.", "Lift your arms out to the sides, up to shoulder height.", "Lower slowly."),
        "Go light: no swinging.",
        Figure(Pose(at(50, 48), 0f, at(62, 49), at(56, 90)), Pose(at(50, 48), 0f, at(85, 24), at(56, 90)), Prop.DUMBBELL, front = true, tempo = Tempo("Raise", "Lower slowly")),
    ),
    Exercise(
        "triceps_pushdown", "Triceps pushdown", Move.PUSH, GYM, Load.MACHINE, SegmentType.DOUBLE_ARM_TRICEPS_EXTENSION, SEGMENT_MUSCLES.getValue(SegmentType.DOUBLE_ARM_TRICEPS_EXTENSION), 10, 15,
        listOf("Stand facing the cable and hold the bar or rope.", "Tuck your elbows against your sides.", "Push down until your arms are straight.", "Come back up slowly to a right angle."),
        "Only your forearms should move.",
        Figure(Pose(at(44, 48), 6f, at(59, 31), at(44, 90)), Pose(at(44, 48), 6f, at(52, 48), at(44, 90)), Prop.GRIP, lines = listOf(listOf(78, -6, 78, 92), listOf(62, -6, 78, -6)), anchor = at(62, -6), tempo = Tempo("Push down", "Back up slowly")),
    ),
    Exercise(
        "overhead_triceps", "Overhead triceps extension", Move.PUSH, BOTH, Load.DUMBBELL, SegmentType.DUMBBELL_TRICEPS_EXTENSION_TWO_ARM, SEGMENT_MUSCLES.getValue(SegmentType.DUMBBELL_TRICEPS_EXTENSION_TWO_ARM), 10, 15,
        listOf("Hold one dumbbell overhead with both hands.", "Keep your elbows close to your head.", "Bend your elbows to lower it behind your head.", "Straighten your arms again."),
        "Tighten your stomach so your lower back does not arch.",
        Figure(Pose(at(48, 48), 0f, at(50, -6), at(48, 90)), Pose(at(48, 48), 0f, at(35, 10), at(48, 90)), Prop.DUMBBELL, tempo = lowerFirst("Lower slowly", "Straighten")),
    ),
    Exercise(
        "parallel_dip", "Dip", Move.PUSH, GYM, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.CHEST, Muscle.TRICEPS, help = setOf(Muscle.DELTOIDS)), 5, 12,
        listOf("Hold yourself up on the bars with straight arms.", "Lean forward a little.", "Lower until your upper arms are level with the bars.", "Push up until your arms are straight."),
        "An assisted dip machine takes some of your weight while you learn.",
        Figure(Pose(at(48, 47), 6f, at(52, 48), at(33, 78), toe = 60f), Pose(at(42, 62), 18f, at(52, 48), at(27, 90), toe = 60f), lines = listOf(listOf(42, 50, 66, 50), listOf(62, 50, 62, 92)), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    Exercise(
        "bench_dip", "Bench dip", Move.PUSH, HOME, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.TRICEPS, help = setOf(Muscle.CHEST, Muscle.DELTOIDS)), 6, 12,
        listOf("Sit on the edge of a firm chair or bench, hands beside your hips.", "Slide forward so your hips are just off the edge.", "Bend your elbows and lower your hips.", "Push up until your arms are straight."),
        "Stop if the front of your shoulder hurts, and swap this out.",
        Figure(Pose(at(42, 60), -12f, at(34, 62), at(74, 88)), Pose(at(43, 76), -8f, at(34, 62), at(74, 88)), lines = listOf(listOf(10, 66, 36, 66), listOf(14, 66, 14, 92), listOf(32, 66, 32, 92)), tempo = lowerFirst("Lower slowly", "Push up")),
    ),
    // Pull
    Exercise(
        "lat_pulldown", "Lat pull-down", Move.PULL, GYM, Load.MACHINE, SegmentType.LAT_PULL_DOWN, SEGMENT_MUSCLES.getValue(SegmentType.LAT_PULL_DOWN), 8, 12,
        listOf("Sit with your thighs under the pad.", "Hold the bar a little wider than your shoulders.", "Lean back slightly and pull the bar to your upper chest.", "Let it rise slowly until your arms are straight."),
        "Think of pulling your elbows down to your pockets.",
        Figure(Pose(at(42, 63), -8f, at(48, 10), at(63, 84)), Pose(at(42, 63), -14f, at(46, 36), at(63, 84)), Prop.GRIP, lines = listOf(listOf(31, 68, 54, 68), listOf(42, 68, 42, 92), listOf(54, 55, 64, 55)), anchor = at(48, -12), tempo = Tempo("Pull down", "Let it rise slowly")),
    ),
    Exercise(
        "cable_row", "Seated cable row", Move.PULL, GYM, Load.MACHINE, SegmentType.DUMBBELL_ROW, SEGMENT_MUSCLES.getValue(SegmentType.DUMBBELL_ROW), 8, 12,
        listOf("Sit with your feet on the plate and knees slightly bent.", "Hold the handle with straight arms.", "Pull it to your stomach and squeeze your shoulder blades.", "Reach forward again slowly."),
        "Keep your back still; let your arms do the moving.",
        Figure(Pose(at(30, 71), 8f, at(60, 52), at(68, 68), toe = -75f), Pose(at(30, 71), -4f, at(39, 58), at(68, 68), toe = -75f), Prop.GRIP, lines = listOf(listOf(18, 76, 46, 76), listOf(30, 76, 30, 92), listOf(73, 56, 71, 78)), anchor = at(94, 58), tempo = Tempo("Pull", "Reach forward slowly")),
    ),
    Exercise(
        "dumbbell_row", "One-arm dumbbell row", Move.PULL, BOTH, Load.DUMBBELL, SegmentType.DUMBBELL_ROW, SEGMENT_MUSCLES.getValue(SegmentType.DUMBBELL_ROW), 8, 12,
        listOf("Lean forward with one hand on a bench or chair.", "Keep your back flat, with the dumbbell hanging down.", "Pull it up to your hip.", "Lower until your arm is straight, then change sides."),
        "Do not twist your body to lift it.",
        Figure(Pose(at(36, 50), 75f, at(60, 71), at(38, 90), farHand = at(72, 66), farFoot = at(30, 90)), Pose(at(36, 50), 75f, at(49, 51), at(38, 90), farHand = at(72, 66), farFoot = at(30, 90)), Prop.DUMBBELL, lines = listOf(listOf(64, 69, 94, 69), listOf(68, 69, 68, 92), listOf(90, 69, 90, 92)), tempo = Tempo("Pull", "Lower slowly")), eachSide = true,
    ),
    Exercise(
        "barbell_row", "Barbell row", Move.PULL, GYM, Load.BARBELL, SegmentType.DUMBBELL_ROW, SEGMENT_MUSCLES.getValue(SegmentType.DUMBBELL_ROW), 8, 12,
        listOf("Hold the bar a little wider than your knees.", "Bend at your hips until your chest faces the floor, back flat.", "Pull the bar to your stomach.", "Lower it with control."),
        "If your back rounds or you jerk the bar, use less weight.",
        Figure(Pose(at(35, 53), 62f, at(59, 68), at(44, 90)), Pose(at(35, 53), 62f, at(48, 54), at(44, 90)), Prop.BARBELL, tempo = Tempo("Pull", "Lower slowly")),
    ),
    Exercise(
        "band_row", "Band row", Move.PULL, HOME, Load.BAND, SegmentType.WEIGHTLIFTING, work(Muscle.UPPER_BACK, help = setOf(Muscle.BICEPS, Muscle.TRAPEZIUS)), 10, 15,
        listOf("Fix a band to something solid at chest height.", "Step back until the band is tight.", "Pull your hands to your ribs and squeeze your shoulder blades.", "Straighten your arms slowly."),
        "Pull on the band first to check it is fixed firmly.",
        Figure(Pose(at(38, 49), 3f, at(66, 32), at(40, 90)), Pose(at(38, 49), -2f, at(46, 38), at(40, 90)), lines = listOf(listOf(95, 0, 95, 92)), anchor = at(95, 36), tempo = Tempo("Pull", "Back slowly")),
    ),
    Exercise(
        "band_pulldown", "Band pull-down", Move.PULL, HOME, Load.BAND, SegmentType.LAT_PULL_DOWN, SEGMENT_MUSCLES.getValue(SegmentType.LAT_PULL_DOWN), 10, 15,
        listOf("Fix a band above head height, such as over a closed door.", "Step back and lean forward a little with your arms reaching up.", "Pull your hands down to your thighs with nearly straight arms.", "Let them rise slowly."),
        "Pull on the band first to check it is fixed firmly.",
        Figure(Pose(at(38, 50), 22f, at(72, 12), at(42, 90)), Pose(at(38, 50), 18f, at(50, 52), at(42, 90)), lines = listOf(listOf(94, -8, 94, 92)), anchor = at(94, -6), tempo = Tempo("Pull down", "Let it rise slowly")),
    ),
    Exercise(
        "pull_up", "Pull-up", Move.PULL, BOTH, Load.NONE, SegmentType.PULL_UP, SEGMENT_MUSCLES.getValue(SegmentType.PULL_UP), 3, 8,
        listOf("Hang from a firm bar, hands a little wider than your shoulders.", "Pull your shoulders down first.", "Pull until your chin is over the bar.", "Lower all the way with control."),
        "Loop a band under your feet to make it easier.",
        Figure(Pose(at(50, 59), 0f, at(52, 4), at(36, 88), toe = 60f), Pose(at(45, 38), -6f, at(52, 4), at(31, 67), toe = 60f), lines = listOf(listOf(46, 4, 58, 4)), tempo = Tempo("Pull up", "Lower slowly")),
    ),
    Exercise(
        "face_pull", "Face pull", Move.PULL, GYM, Load.MACHINE, SegmentType.WEIGHTLIFTING, work(Muscle.DELTOIDS, Muscle.TRAPEZIUS, help = setOf(Muscle.UPPER_BACK)), 12, 15,
        listOf("Set a rope at face height.", "Step back with your arms straight.", "Pull the rope towards your face, elbows high and wide.", "Return slowly."),
        "Use a light weight.",
        Figure(Pose(at(40, 48), 0f, at(68, 16), at(40, 90)), Pose(at(40, 48), -4f, at(51, 13), at(40, 90)), Prop.GRIP, lines = listOf(listOf(94, -6, 94, 92)), anchor = at(94, 13), tempo = Tempo("Pull", "Back slowly")),
    ),
    Exercise(
        "dumbbell_curl", "Dumbbell curl", Move.PULL, BOTH, Load.DUMBBELLS, SegmentType.ARM_CURL, SEGMENT_MUSCLES.getValue(SegmentType.ARM_CURL), 10, 15,
        listOf("Stand with a dumbbell in each hand, palms forward.", "Keep your elbows by your sides.", "Curl the weights up to your shoulders.", "Lower slowly."),
        "If you have to swing, use less weight.",
        Figure(STAND, Pose(at(48, 48), 0f, at(59, 26), at(48, 90)), Prop.DUMBBELL, tempo = Tempo("Curl up", "Lower slowly")),
    ),
    Exercise(
        "hammer_curl", "Hammer curl", Move.PULL, BOTH, Load.DUMBBELLS, SegmentType.ARM_CURL, SEGMENT_MUSCLES.getValue(SegmentType.ARM_CURL), 10, 15,
        listOf("Stand with a dumbbell in each hand, palms facing each other.", "Keep your elbows by your sides.", "Curl up without turning your hands.", "Lower slowly."),
        "Keep your wrists straight, as if holding a hammer.",
        Figure(STAND, Pose(at(48, 48), 0f, at(59, 26), at(48, 90)), Prop.DUMBBELL, tempo = Tempo("Curl up", "Lower slowly")),
    ),
    // Hips and back
    Exercise(
        "dumbbell_rdl", "Dumbbell Romanian deadlift", Move.HINGE, BOTH, Load.DUMBBELLS, SegmentType.DEADLIFT, SEGMENT_MUSCLES.getValue(SegmentType.DEADLIFT), 8, 12,
        listOf("Stand holding the dumbbells in front of your thighs.", "Bend your knees slightly and keep them there.", "Push your hips back, sliding the weights down your legs.", "When the backs of your legs feel tight, push your hips forward to stand."),
        "Keep your back flat. Stop lowering when it wants to round.",
        Figure(STAND, Pose(at(33, 52), 72f, at(56, 71), at(44, 90)), Prop.DUMBBELL, tempo = lowerFirst("Hips back slowly", "Stand up")),
    ),
    Exercise(
        "deadlift", "Barbell deadlift", Move.HINGE, GYM, Load.BARBELL, SegmentType.DEADLIFT, SEGMENT_MUSCLES.getValue(SegmentType.DEADLIFT), 5, 8,
        listOf("Stand with the bar over the middle of your feet.", "Bend down and grip it just outside your legs.", "Flatten your back and pull your shoulders down.", "Stand up by pushing the floor away, with the bar close to you."),
        "Learn this one with light weight first.",
        Figure(Pose(at(32, 64), 55f, at(54, 78), at(47, 90)), Pose(at(47, 48), 0f, at(51, 50), at(47, 90)), Prop.BARBELL, tempo = Tempo("Stand up", "Lower slowly")),
    ),
    Exercise(
        "hip_thrust", "Barbell hip thrust", Move.HINGE, GYM, Load.BARBELL, SegmentType.HIP_THRUST, SEGMENT_MUSCLES.getValue(SegmentType.HIP_THRUST), 8, 12,
        listOf("Sit on the floor with your upper back against a bench.", "Roll a padded bar over your hips and bend your knees.", "Push through your heels until your hips are level with your chest.", "Squeeze, then lower slowly."),
        "Keep your chin tucked; do not arch your lower back.",
        Figure(Pose(at(46, 77), -53f, at(46, 75), at(70, 90)), Pose(at(51, 61), -90f, at(49, 58), at(70, 90)), Prop.BARBELL, PropAt.HIP, listOf(listOf(4, 66, 30, 66), listOf(8, 66, 8, 92), listOf(27, 66, 27, 92)), tempo = Tempo("Lift", "Lower slowly", pause = "Squeeze")),
    ),
    Exercise(
        "glute_bridge", "Glute bridge", Move.HINGE, HOME, Load.NONE, SegmentType.HIP_THRUST, SEGMENT_MUSCLES.getValue(SegmentType.HIP_THRUST), 12, 20,
        listOf("Lie on your back with knees bent and feet flat.", "Tighten your stomach.", "Lift your hips until you are straight from shoulders to knees.", "Hold for a second, then lower."),
        "Push through your heels.",
        Figure(Pose(at(50, 87), -90f, at(51, 89), at(68, 90)), Pose(at(45, 72), -125f, at(51, 89), at(68, 90)), tempo = Tempo("Lift", "Lower slowly", pause = "Squeeze")),
    ),
    Exercise(
        "single_leg_bridge", "Single-leg glute bridge", Move.HINGE, HOME, Load.NONE, SegmentType.HIP_THRUST, SEGMENT_MUSCLES.getValue(SegmentType.HIP_THRUST), 8, 12,
        listOf("Lie on your back with one knee bent.", "Hold the other leg straight out.", "Push through the bent leg to lift your hips.", "Lower slowly, then change legs."),
        "Keep both sides of your hips level.",
        Figure(Pose(at(50, 87), -90f, at(51, 89), at(68, 90), farFoot = at(88, 74), toe = 0f), Pose(at(45, 72), -125f, at(51, 89), at(68, 90), farFoot = at(82, 54)), tempo = Tempo("Lift", "Lower slowly", pause = "Squeeze")), eachSide = true,
    ),
    Exercise(
        "kettlebell_swing", "Kettlebell swing", Move.HINGE, GYM, Load.DUMBBELL, SegmentType.KETTLEBELL_SWING, SEGMENT_MUSCLES.getValue(SegmentType.KETTLEBELL_SWING), 10, 20,
        listOf("Stand with feet wider than your shoulders.", "Push your hips back and swing the kettlebell between your legs.", "Snap your hips forward to stand tall.", "Let it float to chest height, then let it fall back."),
        "The power comes from your hips, not your arms.",
        Figure(Pose(at(35, 56), 65f, at(40, 66), at(46, 90)), Pose(at(48, 48), 0f, at(76, 28), at(48, 90)), Prop.KETTLEBELL, tempo = Tempo("Snap your hips", "Let it swing back", outMs = 700, pauseMs = 0, backMs = 900)),
    ),
    Exercise(
        "leg_curl", "Leg curl", Move.HINGE, GYM, Load.MACHINE, SegmentType.LEG_CURL, SEGMENT_MUSCLES.getValue(SegmentType.LEG_CURL), 10, 15,
        listOf("Lie face down with the pad just above your heels.", "Hold the handles and keep your hips on the bench.", "Curl your heels towards you.", "Lower slowly."),
        "On a seated machine the steps are the same, sitting up.",
        Figure(Pose(at(48, 61), 90f, at(80, 76), at(4, 62), toe = 90f), Pose(at(48, 61), 90f, at(80, 76), at(30, 41), toe = 180f), lines = listOf(listOf(26, 66, 88, 66), listOf(34, 66, 34, 92), listOf(74, 66, 74, 92)), tempo = Tempo("Curl", "Lower slowly")),
    ),
    Exercise(
        "back_extension", "Back extension", Move.HINGE, GYM, Load.NONE, SegmentType.BACK_EXTENSION, SEGMENT_MUSCLES.getValue(SegmentType.BACK_EXTENSION), 10, 15,
        listOf("Set the pad just below your hip bones.", "Cross your arms over your chest.", "Bend forward at the hips with a flat back.", "Rise until your body is straight, and no further."),
        "Move slowly. Do not lean back at the top.",
        Figure(Pose(at(44, 58), 130f, at(53, 74), at(14, 90), toe = -45f), Pose(at(44, 58), 43f, at(62, 53), at(14, 90), toe = -45f), lines = listOf(listOf(40, 70, 54, 57), listOf(47, 64, 47, 92)), tempo = Tempo("Rise", "Lower slowly")),
    ),
    Exercise(
        "superman", "Superman", Move.PULL, HOME, Load.NONE, SegmentType.BACK_EXTENSION, SEGMENT_MUSCLES.getValue(SegmentType.BACK_EXTENSION), 8, 15,
        listOf("Lie face down with your arms stretched forward.", "Lift your arms, chest and legs a little off the floor.", "Hold for two seconds.", "Lower slowly."),
        "Look at the floor to keep your neck relaxed.",
        Figure(Pose(at(45, 87), 90f, at(98, 87), at(2, 87), toe = 180f), Pose(at(45, 87), 74f, at(96, 68), at(4, 74), toe = 200f), tempo = Tempo("Lift", "Lower slowly", pause = "Hold", pauseMs = 1500)),
    ),
    // Core
    Exercise(
        "plank", "Plank", Move.CORE, BOTH, Load.NONE, SegmentType.PLANK, SEGMENT_MUSCLES.getValue(SegmentType.PLANK), 20, 60,
        listOf("Rest on your forearms with elbows under your shoulders.", "Step your feet back.", "Make a straight line from head to heels.", "Tighten your stomach and keep breathing."),
        "Stop when your hips start to drop.",
        Figure(Pose(at(47, 86), 70f, at(88, 90), at(3, 88), toe = 60f), Pose(at(47, 81), 80f, at(88, 90), at(3, 88), toe = 60f), tempo = Tempo("Lift", "Rest", Hard.OUT, "Hold and breathe", 900, 4000, 900)), timed = true,
    ),
    Exercise(
        "side_plank", "Side plank", Move.CORE, BOTH, Load.NONE, SegmentType.PLANK, SEGMENT_MUSCLES.getValue(SegmentType.PLANK), 15, 45,
        listOf("Lie on your side with your elbow under your shoulder.", "Stack your feet.", "Lift your hips until your body is straight.", "Hold, then change sides."),
        "Bend your knees and rest on them to make it easier.",
        Figure(Pose(at(47, 87), 66f, at(86, 90), at(3, 88), farHand = at(72, 50)), Pose(at(47, 80), 80f, at(88, 90), at(3, 88), farHand = at(74, 47)), tempo = Tempo("Lift", "Rest", Hard.OUT, "Hold and breathe", 900, 4000, 900)), timed = true, eachSide = true,
    ),
    Exercise(
        "dead_bug", "Dead bug", Move.CORE, BOTH, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.ABS, help = setOf(Muscle.OBLIQUES)), 6, 12,
        listOf("Lie on your back with your arms up and knees over your hips.", "Press your lower back into the floor.", "Lower one arm and the opposite leg.", "Come back and change sides."),
        "Only go as low as you can with your back flat.",
        Figure(Pose(at(54, 87), -90f, at(28, 60), at(75, 66), toe = -90f), Pose(at(54, 87), -90f, at(2, 76), at(75, 66), farHand = at(28, 60), farFoot = at(94, 78), toe = -90f), tempo = Tempo("Reach out slowly", "Back to the middle", outMs = 2000, backMs = 1400)), eachSide = true,
    ),
    Exercise(
        "bird_dog", "Bird dog", Move.CORE, BOTH, Load.NONE, SegmentType.WEIGHTLIFTING, work(Muscle.ABS, Muscle.LOWER_BACK, help = setOf(Muscle.GLUTEAL)), 6, 12,
        listOf("Kneel on your hands and knees.", "Stretch one arm forward and the opposite leg back.", "Hold for two seconds without tipping.", "Come back and change sides."),
        "Keep your hips level.",
        Figure(Pose(at(42, 69), 82f, at(69, 90), at(21, 90), toe = 180f), Pose(at(42, 69), 82f, at(96, 60), at(21, 90), farHand = at(69, 90), farFoot = at(3, 64), toe = 180f), tempo = Tempo("Reach out slowly", "Back to the middle", pause = "Hold", outMs = 1600, pauseMs = 1200, backMs = 1400)), eachSide = true,
    ),
    Exercise(
        "crunch", "Crunch", Move.CORE, BOTH, Load.NONE, SegmentType.CRUNCH, SEGMENT_MUSCLES.getValue(SegmentType.CRUNCH), 10, 20,
        listOf("Lie on your back with knees bent.", "Rest your fingertips beside your head.", "Lift your shoulders off the floor by curling your ribs down.", "Lower slowly."),
        "Do not pull on your neck.",
        Figure(Pose(at(54, 87), -90f, at(20, 78), at(74, 90)), Pose(at(54, 87), -64f, at(25, 63), at(74, 90)), tempo = Tempo("Curl up", "Lower slowly")),
    ),
    Exercise(
        "leg_raise", "Lying leg raise", Move.CORE, BOTH, Load.NONE, SegmentType.LEG_RAISE, SEGMENT_MUSCLES.getValue(SegmentType.LEG_RAISE), 8, 15,
        listOf("Lie on your back with your hands beside your hips.", "Press your lower back into the floor.", "Lift your legs until they point up.", "Lower slowly and stop just above the floor."),
        "Bend your knees to make it easier.",
        Figure(Pose(at(50, 87), -90f, at(51, 89), at(92, 84), toe = -60f), Pose(at(50, 87), -90f, at(51, 89), at(56, 46), toe = -110f), tempo = Tempo("Raise", "Lower slowly")),
    ),
    Exercise(
        "mountain_climber", "Mountain climber", Move.CORE, BOTH, Load.NONE, SegmentType.MOUNTAIN_CLIMBER, SEGMENT_MUSCLES.getValue(SegmentType.MOUNTAIN_CLIMBER), 20, 40,
        listOf("Start at the top of a push-up.", "Bring one knee towards your chest.", "Switch legs, as if running on the spot.", "Keep your hips low."),
        "Go slower rather than letting your hips bounce.",
        Figure(Pose(at(45, 73), 68f, at(70, 90), at(3, 89), farFoot = at(46, 86), toe = 60f), Pose(at(45, 73), 68f, at(70, 90), at(46, 86), farFoot = at(3, 89), toe = 60f), tempo = Tempo("Switch legs", "Switch legs", Hard.ALL, "Switch legs", 500, 0, 500)), timed = true,
    ),
    Exercise(
        "farmers_carry", "Farmer's carry", Move.CORE, BOTH, Load.DUMBBELLS, SegmentType.WEIGHTLIFTING, work(Muscle.FOREARM, Muscle.TRAPEZIUS, help = setOf(Muscle.ABS, Muscle.OBLIQUES)), 20, 45,
        listOf("Pick up a heavy dumbbell in each hand.", "Stand tall with your shoulders down.", "Walk with short, steady steps.", "Put the weights down with a flat back."),
        "Turn around if you run out of room.",
        Figure(Pose(at(50, 50), 2f, at(54, 51), at(62, 89), farFoot = at(38, 88)), Pose(at(50, 50), 2f, at(50, 51), at(38, 88), farFoot = at(62, 89)), Prop.DUMBBELL, tempo = Tempo("Walk tall", "Walk tall", Hard.ALL, "Walk tall", 800, 0, 800, walk = true)), timed = true,
    ),
)

private val BY_ID = EXERCISES.associateBy { it.id }

fun exercise(id: String): Exercise? = BY_ID[id]

// Lifts logged in fitdash carry their own type from here up, so a push-up is not just "Other lift". Never written to Health Connect.
const val OWN_LIFT = 1000

fun ownType(id: String): Int = OWN_LIFT + EXERCISES.indexOfFirst { it.id == id }

fun ownExercise(type: Int): Exercise? = EXERCISES.getOrNull(type - OWN_LIFT)

fun swapsFor(e: Exercise, place: Place): List<Exercise> = EXERCISES.filter { it.move == e.move && place in it.places && it.id != e.id }
