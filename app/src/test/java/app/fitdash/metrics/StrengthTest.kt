package app.fitdash.metrics

import app.fitdash.IST
import app.fitdash.TODAY
import app.fitdash.at
import app.fitdash.health.HealthSnapshot
import app.fitdash.health.Workout
import app.fitdash.health.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StrengthTest {
    // A set starting at minute m past 07:00, lasting 30 seconds.
    private fun set(m: Int, type: Int, reps: Int = 8, day: LocalDate = TODAY) =
        WorkoutSet(at(day, 7, m), at(day, 7, m).plusSeconds(30), type, reps)

    private fun gym(vararg sets: WorkoutSet, day: LocalDate = TODAY) =
        Workout(at(day, 7), at(day, 8), ExerciseType.STRENGTH_TRAINING, sets = sets.toList())

    @Test fun `no sets or generic sets give no muscles`() {
        assertTrue(exercises(gym()).isEmpty())
        val generic = gym(set(1, SegmentType.WEIGHTLIFTING), set(3, SegmentType.WEIGHTLIFTING))
        assertEquals(listOf(ExerciseBlock(SegmentType.WEIGHTLIFTING, listOf(8, 8), 90)), exercises(generic))
        assertTrue(muscleSets(HealthSnapshot(workouts = listOf(generic)), TODAY, IST).isEmpty())
    }

    @Test fun `consecutive sets of a lift group with the median rest`() {
        val w = gym(
            set(1, SegmentType.BENCH_PRESS, 8), set(3, SegmentType.BENCH_PRESS, 8), set(7, SegmentType.BENCH_PRESS, 6),
            set(10, SegmentType.SQUAT, 5),
            set(15, SegmentType.BENCH_PRESS, 10),
        )
        assertEquals(
            listOf(
                ExerciseBlock(SegmentType.BENCH_PRESS, listOf(8, 8, 6), 210),
                ExerciseBlock(SegmentType.SQUAT, listOf(5), null),
                ExerciseBlock(SegmentType.BENCH_PRESS, listOf(10), null),
            ),
            exercises(w),
        )
    }

    @Test fun `unsorted, repeated and out-of-session sets`() {
        val outside = WorkoutSet(at(TODAY, 9), at(TODAY, 9, 1), SegmentType.SQUAT, 5)
        val w = gym(set(5, SegmentType.SQUAT, 6), set(1, SegmentType.SQUAT, 5), set(1, SegmentType.SQUAT, 5), outside)
        assertEquals(listOf(ExerciseBlock(SegmentType.SQUAT, listOf(5, 6), 210)), exercises(w))
    }

    @Test fun `running and swimming segments are not lifts`() {
        val run = Workout(at(TODAY, 18), at(TODAY, 18, 40), ExerciseType.RUNNING, sets = listOf(WorkoutSet(at(TODAY, 18), at(TODAY, 18, 20), SegmentType.RUNNING, 0)))
        assertTrue(exercises(run).isEmpty())
        assertTrue(muscleSets(HealthSnapshot(workouts = listOf(run)), TODAY, IST).isEmpty())
    }

    @Test fun `primary muscles count one set and secondary half`() {
        val snap = HealthSnapshot(workouts = listOf(gym(set(1, SegmentType.BENCH_PRESS), set(3, SegmentType.BENCH_PRESS), set(6, SegmentType.LAT_PULL_DOWN))))
        val sets = muscleSets(snap, TODAY, IST)
        assertEquals(2.0, sets[Muscle.CHEST]!!, 1e-9)
        assertEquals(1.5, sets[Muscle.DELTOIDS]!!, 1e-9)
        assertEquals(1.0, sets[Muscle.TRICEPS]!!, 1e-9)
        assertEquals(1.0, sets[Muscle.UPPER_BACK]!!, 1e-9)
        assertEquals(0.5, sets[Muscle.BICEPS]!!, 1e-9)
    }

    @Test fun `the week window ends on the date and spans seven days`() {
        val edge = TODAY.minusDays(6)
        val snap = HealthSnapshot(
            workouts = listOf(
                gym(set(1, SegmentType.SQUAT, day = edge), day = edge),
                gym(set(1, SegmentType.SQUAT, day = TODAY.minusDays(7)), day = TODAY.minusDays(7)),
                gym(set(1, SegmentType.SQUAT, day = TODAY.plusDays(1)), day = TODAY.plusDays(1)),
            ),
        )
        assertEquals(1.0, muscleSets(snap, TODAY, IST)[Muscle.QUADRICEPS]!!, 1e-9)
    }

    @Test fun `last trained keeps the latest day a muscle was worked`() {
        val snap = HealthSnapshot(
            workouts = listOf(
                gym(set(1, SegmentType.DEADLIFT, day = TODAY.minusDays(12)), day = TODAY.minusDays(12)),
                gym(set(1, SegmentType.DEADLIFT, day = TODAY.minusDays(3)), day = TODAY.minusDays(3)),
                gym(set(1, SegmentType.BENCH_PRESS, day = TODAY.minusDays(30)), day = TODAY.minusDays(30)),
            ),
        )
        val last = lastTrained(snap, TODAY, IST)
        assertEquals(TODAY.minusDays(3), last[Muscle.HAMSTRING])
        assertEquals(TODAY.minusDays(3), last[Muscle.UPPER_BACK])
        assertEquals(null, last[Muscle.ABS])
        assertEquals(null, last[Muscle.CHEST])
    }

    @Test fun `every mapped lift names at least one primary muscle`() {
        assertTrue(SEGMENT_MUSCLES.values.all { it.primary.isNotEmpty() && (it.primary intersect it.secondary).isEmpty() })
        assertTrue(GENERIC_LIFTS.none { it in SEGMENT_MUSCLES })
    }
}
