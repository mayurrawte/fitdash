package app.fitdash.metrics

import androidx.health.connect.client.records.ExerciseSegment
import app.fitdash.BuildConfig
import app.fitdash.health.HealthSnapshot
import app.fitdash.health.Workout
import app.fitdash.health.workoutRecord
import app.fitdash.settings.ActiveWorkout
import app.fitdash.settings.LoggedSet
import app.fitdash.settings.LoggedWorkout
import app.fitdash.settings.WorkoutStore
import app.fitdash.settings.parseRoutine
import app.fitdash.ui.findExercises
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.hypot

class TrainingTest {
    @get:Rule val tmp = TemporaryFolder()

    private val t0 = Instant.parse("2026-12-24T02:00:00Z")
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun active(vararg ids: String) = ActiveWorkout(t0, "gym_a", "Full body A", Place.GYM, ids.toList())

    private fun workout(id: String, amounts: List<Int>, kg: Double?, day: Long = 0) = LoggedWorkout(
        t0.plusSeconds(day * 86_400), t0.plusSeconds(day * 86_400 + 3000), "gym_a", "Full body A",
        amounts.mapIndexed { i, n -> LoggedSet(id, n, kg, t0.plusSeconds(day * 86_400 + i * 120L), t0.plusSeconds(day * 86_400 + i * 120L + 40)) },
    )

    @Test fun plansAndSwapsOnlyUseExercisesForTheirPlace() {
        assertEquals(EXERCISES.size, EXERCISES.map { it.id }.toSet().size)
        for (p in PLANS) {
            assertEquals(Move.entries, p.exercises.map { exercise(it)!!.move })
            for (id in p.exercises) {
                assertTrue("$id at ${p.place}", p.place in exercise(id)!!.places)
                assertTrue("$id has a swap", swapsFor(exercise(id)!!, p.place).isNotEmpty())
            }
        }
        // Every part of a home workout can be done with no equipment.
        for (m in Move.entries) assertTrue(m.name, EXERCISES.any { it.move == m && Place.HOME in it.places && it.load == Load.NONE })
        for (e in EXERCISES) assertTrue(e.id, e.steps.size in 3..4 && e.low < e.high && e.work.primary.isNotEmpty())
    }

    @Test fun figuresKeepTheirLimbLengthsAndStayInFrame() {
        for (e in EXERCISES) for (i in 0..10) {
            val s = skeleton(between(e.figure.from, e.figure.to, i / 10f))
            val length = { a: Point, b: Point -> hypot(a.x - b.x, a.y - b.y) }
            assertEquals(e.id, 14f, length(s.shoulder, s.elbow), 0.1f)
            assertEquals(e.id, 14f, length(s.elbow, s.hand), 0.1f)
            assertEquals(e.id, 21f, length(s.hip, s.knee), 0.1f)
            assertEquals(e.id, 21f, length(s.knee, s.foot), 0.1f)
            for (p in listOf(s.head, s.hand, s.foot, s.farFoot, s.farHand)) assertTrue("${e.id} $p", p.x in -3f..103f && p.y in -8f..97f)
        }
    }

    @Test fun figuresMoveAtLiftingPaceWithTheWorkOnTheHardPart() {
        for (e in EXERCISES) {
            val t = e.figure.tempo
            val loop = t.outMs + t.pauseMs + t.backMs + 400L
            val beats = (0L until loop step 50).map { beat(t, it) }
            assertTrue(e.id, beats.all { it.cue.isNotEmpty() && it.at in 0f..1f && it.effort in 0f..1f })
            assertTrue(e.id, beats.maxOf { it.at } > 0.98f && beats.maxOf { it.effort } > 0.98f)
        }
        val squat = exercise("goblet_squat")!!.figure.tempo
        assertEquals(Beat(0f, "Lower slowly", 0f, false), beat(squat, 0))
        assertEquals("Pause", beat(squat, 2300).cue)
        assertEquals(1f, beat(squat, 2300).at, 0f)
        assertEquals("Push up", beat(squat, 3300).cue)
        assertTrue(beat(squat, 3300).effort > 0.9f)
        assertEquals("loops", beat(squat, 100), beat(squat, 100 + 4200))
        assertEquals(1f, beat(exercise("chest_press")!!.figure.tempo, 1200).effort, 0f)
    }

    @Test fun theGuideFindsExercisesHoweverTheyAreTyped() {
        for (q in listOf("pushup", "push up", "Push-up", "PUSH")) assertTrue(q, findExercises(q, null).any { it.id == "push_up" })
        assertEquals(setOf("dumbbell_bench", "barbell_bench"), findExercises("bench press", null).map { it.id }.toSet())
        assertTrue(findExercises("chest machine", Place.GYM).any { it.id == "chest_press" })
        assertTrue(findExercises("machine", Place.HOME).isEmpty())
        assertEquals(EXERCISES, findExercises(" ", null))
        assertTrue(findExercises("swimming", null).isEmpty())
    }

    // The record's constructor throws on overlapping sets, sets outside the session and types it does not allow.
    @Test fun healthConnectAcceptsEveryExercise() {
        for (e in EXERCISES) {
            var a = active(e.id)
            // Ticked faster than the sets could really be done.
            for (now in listOf(5L, 6L, 6L, 300L)) a = a.copy(sets = a.sets + loggedSet(a, e.id, e.high, null, t0.plusSeconds(now)))
            val record = workoutRecord(LoggedWorkout(t0, maxOf(t0.plusSeconds(300), a.sets.last().end), "gym_a", "Full body A", a.sets), zone)
            assertEquals(e.id, 4, record.segments.size)
            assertEquals(e.id, if (e.timed) 0 else e.high, record.segments.first().repetitions)
        }
        assertEquals(ExerciseSegment.EXERCISE_SEGMENT_TYPE_WEIGHTLIFTING, exercise("push_up")!!.segment)
    }

    @Test fun targetsMoveUpOnlyWhenEverySetWasDone() {
        val press = exercise("chest_press")!!
        assertEquals(Target(8, null), nextTarget(press, emptyList()))
        assertEquals(Target(8, 42.5, true), nextTarget(press, listOf(workout("chest_press", listOf(12, 12, 12), 40.0))))
        assertEquals(Target(10, 40.0, true), nextTarget(press, listOf(workout("chest_press", listOf(12, 10, 9), 40.0))))
        assertEquals("two of three sets", Target(12, 40.0), nextTarget(press, listOf(workout("chest_press", listOf(12, 12), 40.0))))
        assertEquals(Target(8, 105.0, true), nextTarget(exercise("leg_press")!!, listOf(workout("leg_press", listOf(12, 12, 12), 100.0))))
        assertEquals("newest wins", 45.0, nextTarget(press, listOf(workout("chest_press", listOf(8, 8, 8), 45.0, 3), workout("chest_press", listOf(12, 12, 12), 40.0))).kg!!, 0.0)
        assertEquals(Target(16, null, true), nextTarget(exercise("push_up")!!, listOf(workout("push_up", listOf(15, 15, 15), null))))
        assertEquals(Target(35, null, true), nextTarget(exercise("plank")!!, listOf(workout("plank", listOf(30, 30, 30), null))))
        assertEquals(Target(90, null), nextTarget(exercise("plank")!!, listOf(workout("plank", listOf(90, 90, 90), null))))
        assertEquals("beyond the cap is kept", Target(120, null), nextTarget(exercise("plank")!!, listOf(workout("plank", listOf(120, 120, 120), null))))
    }

    @Test fun plansTakeTurnsPerPlace() {
        val a = workout("plank", listOf(20), null)
        assertEquals("gym_a", nextPlan(Place.GYM, emptyList()).id)
        assertEquals("gym_b", nextPlan(Place.GYM, listOf(a)).id)
        assertEquals("gym_a", nextPlan(Place.GYM, listOf(a, a.copy(start = t0.plusSeconds(90_000), plan = "gym_b"))).id)
        assertEquals("home_a", nextPlan(Place.HOME, listOf(a)).id)
    }

    @Test fun ownWorkoutsFillTheMapWithOrWithoutHealthConnect() {
        val w = workout("push_up", listOf(10, 10, 10), null)
        val date = LocalDate.of(2026, 12, 24)
        val local = withLogged(HealthSnapshot(), listOf(w))
        assertEquals(3.0, muscleSets(local, date, zone)[Muscle.CHEST]!!, 0.0)
        val synced = Workout(w.start, w.end, ExerciseType.STRENGTH_TRAINING, kcal = 200.0, app = BuildConfig.APPLICATION_ID)
        val watch = Workout(w.start, w.end, ExerciseType.STRENGTH_TRAINING, app = "com.fitbit.FitbitMobile")
        val both = withLogged(HealthSnapshot(workouts = listOf(synced, watch)), listOf(w))
        assertEquals("shown once", 2, both.workouts.size)
        assertEquals(200.0, both.workouts.first { it.app == BuildConfig.APPLICATION_ID }.kcal!!, 0.0)
        assertEquals(3.0, muscleSets(both, date, zone)[Muscle.CHEST]!!, 0.0)
    }

    @Test fun finishingTicksTheTrainingItemAndNotTheShake() {
        val slots = parseRoutine("""{"slots":[
            {"id":"shake","title":"Protein shake","time":"07:00","options":["1 scoop in water","After the workout instead"]},
            {"id":"movement","title":"Movement","time":"08:00","options":[{"name":"Strength, full body","days":["MON","THU"]},{"name":"Walk 30 min","days":["TUE","FRI"]},"Home bodyweight circuit","Rest day"]}]}""")
        val thursday = LocalDate.of(2026, 12, 24)
        assertEquals("movement" to "Strength, full body", routinePick(slots, thursday, Place.GYM))
        assertEquals("movement" to "Home bodyweight circuit", routinePick(slots, thursday, Place.HOME))
        assertNull(routinePick(slots.take(1), thursday, Place.GYM))
        assertTrue(offerWorkout(slots, thursday, null))
        assertFalse("walking day", offerWorkout(slots, thursday.plusDays(1), null))
        assertFalse("already trained", offerWorkout(slots, thursday, thursday))
        assertFalse(offerWorkout(emptyList(), thursday, thursday.minusDays(1)))
        assertTrue(offerWorkout(emptyList(), thursday, thursday.minusDays(2)))
    }

    @Test fun aWorkoutUnderWaySurvivesARestart() {
        val file = File(tmp.root, "workouts.json")
        val store = { WorkoutStore(file, CoroutineScope(Dispatchers.Unconfined)) }
        val first = store()
        assertNull(first.finish(t0))
        val a = active("chest_press", "plank")
        val under = a.copy(index = 1, sets = listOf(loggedSet(a, "chest_press", 10, 42.5, t0.plusSeconds(60)), loggedSet(a, "plank", 30, null, t0.plusSeconds(200))), restUntil = t0.plusSeconds(290))
        first.setActive(under)
        first.swap("gym_a", 0, "goblet_squat")
        val second = store()
        assertEquals(under, second.active.value)
        assertEquals(mapOf("gym_a/0" to "goblet_squat"), second.swaps.value)
        val done = second.finish(t0.plusSeconds(400))!!
        second.setRecordId(done.start, "id")
        assertEquals(listOf(done.copy(recordId = "id")), store().log.value)
        assertNull(store().active.value)
        second.remove(done.start)
        assertTrue(store().log.value.isEmpty())
        file.writeText("not json")
        assertTrue(store().log.value.isEmpty())
        assertTrue(File(tmp.root, "workouts.json.bad").exists())
    }
}
