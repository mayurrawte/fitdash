package app.fitdash.metrics

import app.fitdash.health.HealthSnapshot
import app.fitdash.health.Workout
import app.fitdash.health.WorkoutSet
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

// Segment types from ExerciseSegment.EXERCISE_SEGMENT_TYPE_*, kept here so the metrics layer stays free of Health Connect classes.
object SegmentType {
    const val UNKNOWN = 0
    const val ARM_CURL = 1
    const val BACK_EXTENSION = 2
    const val BALL_SLAM = 3
    const val BARBELL_SHOULDER_PRESS = 4
    const val BENCH_PRESS = 5
    const val BENCH_SIT_UP = 6
    const val BURPEE = 9
    const val CRUNCH = 10
    const val DEADLIFT = 11
    const val DOUBLE_ARM_TRICEPS_EXTENSION = 12
    const val DUMBBELL_CURL_LEFT_ARM = 13
    const val DUMBBELL_CURL_RIGHT_ARM = 14
    const val DUMBBELL_FRONT_RAISE = 15
    const val DUMBBELL_LATERAL_RAISE = 16
    const val DUMBBELL_ROW = 17
    const val DUMBBELL_TRICEPS_EXTENSION_LEFT_ARM = 18
    const val DUMBBELL_TRICEPS_EXTENSION_RIGHT_ARM = 19
    const val DUMBBELL_TRICEPS_EXTENSION_TWO_ARM = 20
    const val FORWARD_TWIST = 22
    const val FRONT_RAISE = 23
    const val HIP_THRUST = 25
    const val JUMPING_JACK = 27
    const val JUMP_ROPE = 28
    const val KETTLEBELL_SWING = 29
    const val LATERAL_RAISE = 30
    const val LAT_PULL_DOWN = 31
    const val LEG_CURL = 32
    const val LEG_EXTENSION = 33
    const val LEG_PRESS = 34
    const val LEG_RAISE = 35
    const val LUNGE = 36
    const val MOUNTAIN_CLIMBER = 37
    const val OTHER_WORKOUT = 38
    const val PLANK = 41
    const val PULL_UP = 42
    const val RUNNING = 46
    const val SHOULDER_PRESS = 48
    const val SINGLE_ARM_TRICEPS_EXTENSION = 49
    const val SIT_UP = 50
    const val SQUAT = 51
    const val UPPER_TWIST = 63
    const val WEIGHTLIFTING = 65
}

// MuscleMap's slugs, so the body map can fill its paths by name.
enum class Muscle(val slug: String) {
    CHEST("chest"),
    DELTOIDS("deltoids"),
    BICEPS("biceps"),
    TRICEPS("triceps"),
    FOREARM("forearm"),
    ABS("abs"),
    OBLIQUES("obliques"),
    UPPER_BACK("upperBack"),
    LOWER_BACK("lowerBack"),
    TRAPEZIUS("trapezius"),
    GLUTEAL("gluteal"),
    QUADRICEPS("quadriceps"),
    HAMSTRING("hamstring"),
    ADDUCTORS("adductors"),
    CALVES("calves"),
}

data class MuscleWork(val primary: Set<Muscle>, val secondary: Set<Muscle> = emptySet())

val SEGMENT_MUSCLES: Map<Int, MuscleWork> = run {
    val curl = MuscleWork(setOf(Muscle.BICEPS), setOf(Muscle.FOREARM))
    val tricepsExtension = MuscleWork(setOf(Muscle.TRICEPS))
    val frontRaise = MuscleWork(setOf(Muscle.DELTOIDS), setOf(Muscle.CHEST))
    val lateralRaise = MuscleWork(setOf(Muscle.DELTOIDS), setOf(Muscle.TRAPEZIUS))
    val press = MuscleWork(setOf(Muscle.DELTOIDS), setOf(Muscle.TRICEPS, Muscle.TRAPEZIUS))
    val sitUp = MuscleWork(setOf(Muscle.ABS), setOf(Muscle.OBLIQUES))
    val twist = MuscleWork(setOf(Muscle.OBLIQUES), setOf(Muscle.ABS))
    val skipping = MuscleWork(setOf(Muscle.CALVES), setOf(Muscle.QUADRICEPS))
    mapOf(
        SegmentType.ARM_CURL to curl,
        SegmentType.DUMBBELL_CURL_LEFT_ARM to curl,
        SegmentType.DUMBBELL_CURL_RIGHT_ARM to curl,
        SegmentType.BACK_EXTENSION to MuscleWork(setOf(Muscle.LOWER_BACK), setOf(Muscle.GLUTEAL, Muscle.HAMSTRING)),
        SegmentType.BALL_SLAM to MuscleWork(setOf(Muscle.ABS, Muscle.DELTOIDS), setOf(Muscle.UPPER_BACK, Muscle.TRICEPS)),
        SegmentType.BARBELL_SHOULDER_PRESS to press,
        SegmentType.SHOULDER_PRESS to press,
        SegmentType.BENCH_PRESS to MuscleWork(setOf(Muscle.CHEST), setOf(Muscle.DELTOIDS, Muscle.TRICEPS)),
        SegmentType.BENCH_SIT_UP to sitUp,
        SegmentType.SIT_UP to sitUp,
        SegmentType.CRUNCH to MuscleWork(setOf(Muscle.ABS)),
        SegmentType.BURPEE to MuscleWork(setOf(Muscle.QUADRICEPS, Muscle.CHEST), setOf(Muscle.DELTOIDS, Muscle.TRICEPS, Muscle.ABS)),
        SegmentType.DEADLIFT to MuscleWork(setOf(Muscle.HAMSTRING, Muscle.GLUTEAL, Muscle.LOWER_BACK), setOf(Muscle.UPPER_BACK, Muscle.TRAPEZIUS, Muscle.FOREARM, Muscle.QUADRICEPS)),
        SegmentType.DOUBLE_ARM_TRICEPS_EXTENSION to tricepsExtension,
        SegmentType.DUMBBELL_TRICEPS_EXTENSION_LEFT_ARM to tricepsExtension,
        SegmentType.DUMBBELL_TRICEPS_EXTENSION_RIGHT_ARM to tricepsExtension,
        SegmentType.DUMBBELL_TRICEPS_EXTENSION_TWO_ARM to tricepsExtension,
        SegmentType.SINGLE_ARM_TRICEPS_EXTENSION to tricepsExtension,
        SegmentType.DUMBBELL_FRONT_RAISE to frontRaise,
        SegmentType.FRONT_RAISE to frontRaise,
        SegmentType.DUMBBELL_LATERAL_RAISE to lateralRaise,
        SegmentType.LATERAL_RAISE to lateralRaise,
        SegmentType.DUMBBELL_ROW to MuscleWork(setOf(Muscle.UPPER_BACK), setOf(Muscle.BICEPS, Muscle.DELTOIDS, Muscle.TRAPEZIUS)),
        SegmentType.FORWARD_TWIST to twist,
        SegmentType.UPPER_TWIST to twist,
        SegmentType.HIP_THRUST to MuscleWork(setOf(Muscle.GLUTEAL), setOf(Muscle.HAMSTRING, Muscle.QUADRICEPS)),
        SegmentType.JUMPING_JACK to skipping,
        SegmentType.JUMP_ROPE to skipping,
        SegmentType.KETTLEBELL_SWING to MuscleWork(setOf(Muscle.GLUTEAL, Muscle.HAMSTRING), setOf(Muscle.LOWER_BACK, Muscle.DELTOIDS, Muscle.FOREARM)),
        SegmentType.LAT_PULL_DOWN to MuscleWork(setOf(Muscle.UPPER_BACK), setOf(Muscle.BICEPS, Muscle.DELTOIDS)),
        SegmentType.PULL_UP to MuscleWork(setOf(Muscle.UPPER_BACK), setOf(Muscle.BICEPS, Muscle.FOREARM, Muscle.DELTOIDS)),
        SegmentType.LEG_CURL to MuscleWork(setOf(Muscle.HAMSTRING), setOf(Muscle.CALVES)),
        SegmentType.LEG_EXTENSION to MuscleWork(setOf(Muscle.QUADRICEPS)),
        SegmentType.LEG_PRESS to MuscleWork(setOf(Muscle.QUADRICEPS), setOf(Muscle.GLUTEAL, Muscle.HAMSTRING, Muscle.ADDUCTORS)),
        SegmentType.SQUAT to MuscleWork(setOf(Muscle.QUADRICEPS, Muscle.GLUTEAL), setOf(Muscle.HAMSTRING, Muscle.ADDUCTORS, Muscle.LOWER_BACK)),
        SegmentType.LUNGE to MuscleWork(setOf(Muscle.QUADRICEPS, Muscle.GLUTEAL), setOf(Muscle.HAMSTRING, Muscle.ADDUCTORS, Muscle.CALVES)),
        SegmentType.LEG_RAISE to MuscleWork(setOf(Muscle.ABS), setOf(Muscle.OBLIQUES)),
        SegmentType.MOUNTAIN_CLIMBER to MuscleWork(setOf(Muscle.ABS), setOf(Muscle.DELTOIDS, Muscle.QUADRICEPS)),
        SegmentType.PLANK to MuscleWork(setOf(Muscle.ABS), setOf(Muscle.OBLIQUES, Muscle.DELTOIDS, Muscle.LOWER_BACK)),
    )
}

// Sets an app logged without naming the lift: they count as sets but fill no muscle.
val GENERIC_LIFTS = setOf(SegmentType.UNKNOWN, SegmentType.WEIGHTLIFTING, SegmentType.OTHER_WORKOUT)

fun musclesOf(type: Int): MuscleWork? = SEGMENT_MUSCLES[type] ?: ownExercise(type)?.work

fun isLift(type: Int): Boolean = musclesOf(type) != null || type in GENERIC_LIFTS

// The lifting sets of one session: inside the session, in order, a set written twice counted once.
fun liftSets(workout: Workout): List<WorkoutSet> =
    workout.sets
        .filter { isLift(it.type) && it.end > workout.start && it.start < workout.end }
        .distinctBy { it.start to it.type }
        .sortedBy { it.start }

data class ExerciseBlock(val type: Int, val reps: List<Int>, val restSeconds: Long?)

// Consecutive sets of one lift, with the median rest between them.
fun exercises(workout: Workout): List<ExerciseBlock> {
    val blocks = mutableListOf<MutableList<WorkoutSet>>()
    for (s in liftSets(workout)) {
        val last = blocks.lastOrNull()
        if (last != null && last.last().type == s.type) last.add(s) else blocks.add(mutableListOf(s))
    }
    return blocks.map { sets ->
        val gaps = sets.zipWithNext { a, b -> Duration.between(a.end, b.start).seconds.coerceAtLeast(0) }.sorted()
        ExerciseBlock(sets.first().type, sets.map { it.reps }, gaps.takeIf { it.isNotEmpty() }?.get(gaps.size / 2))
    }
}

// Sets per muscle over the days up to date: a primary muscle counts a set, a secondary one half.
fun muscleSets(snapshot: HealthSnapshot, date: LocalDate, zone: ZoneId, days: Long = Tuning.WEEK_DAYS): Map<Muscle, Double> {
    val from = date.minusDays(days - 1)
    val out = mutableMapOf<Muscle, Double>()
    for (w in snapshot.workouts) {
        for (s in liftSets(w)) {
            if (s.start.atZone(zone).toLocalDate() !in from..date) continue
            val work = musclesOf(s.type) ?: continue
            for (m in work.primary) out[m] = (out[m] ?: 0.0) + 1.0
            for (m in work.secondary) out[m] = (out[m] ?: 0.0) + 0.5
        }
    }
    return out
}

// The last day each muscle was worked, as a main or a helping muscle, over the last four weeks.
fun lastTrained(snapshot: HealthSnapshot, date: LocalDate, zone: ZoneId): Map<Muscle, LocalDate> {
    val from = date.minusDays(Tuning.STRENGTH_LOOKBACK_DAYS - 1)
    val out = mutableMapOf<Muscle, LocalDate>()
    for (w in snapshot.workouts) {
        for (s in liftSets(w)) {
            val day = s.start.atZone(zone).toLocalDate()
            if (day !in from..date) continue
            val work = musclesOf(s.type) ?: continue
            for (m in work.primary + work.secondary) if (out[m]?.isBefore(day) != false) out[m] = day
        }
    }
    return out
}

// How full each muscle shows on the body map: ten sets in a week is full.
fun muscleFill(sets: Map<Muscle, Double>): Map<Muscle, Float> = sets.mapValues { (it.value / 10).coerceAtMost(1.0).toFloat() }
