package app.fitdash.settings

import android.content.Context
import app.fitdash.metrics.Place
import app.fitdash.metrics.exercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant

// amount is reps, or seconds for a hold; for a one-sided lift it is per side.
data class LoggedSet(val exercise: String, val amount: Int, val kg: Double?, val start: Instant, val end: Instant)

data class LoggedWorkout(val start: Instant, val end: Instant, val plan: String, val name: String, val sets: List<LoggedSet>, val recordId: String? = null)

// The workout under way, saved after every change so closing fitdash between sets loses nothing.
data class ActiveWorkout(
    val start: Instant, val plan: String, val name: String, val place: Place, val exercises: List<String>,
    val index: Int = 0, val sets: List<LoggedSet> = emptyList(), val restUntil: Instant? = null,
)

class WorkoutStore(
    private val file: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
) {
    private val _log = MutableStateFlow(emptyList<LoggedWorkout>())
    val log: StateFlow<List<LoggedWorkout>> = _log
    private val _active = MutableStateFlow<ActiveWorkout?>(null)
    val active: StateFlow<ActiveWorkout?> = _active
    // Plan id and position to the exercise chosen in its place.
    private val _swaps = MutableStateFlow(emptyMap<String, String>())
    val swaps: StateFlow<Map<String, String>> = _swaps

    // Read at once: the file is a few kilobytes, and a workout under way must be there on the first frame.
    init {
        if (file.exists()) try {
            val root = JSONObject(file.readText())
            val sets = { arr: JSONArray ->
                (0 until arr.length()).map { i ->
                    val s = arr.getJSONObject(i)
                    LoggedSet(s.getString("exercise"), s.getInt("amount"), s.optDouble("kg").takeIf { !it.isNaN() }, Instant.parse(s.getString("start")), Instant.parse(s.getString("end")))
                }.filter { exercise(it.exercise) != null }
            }
            val log = root.getJSONArray("log")
            _log.value = (0 until log.length()).map { i ->
                val w = log.getJSONObject(i)
                LoggedWorkout(Instant.parse(w.getString("start")), Instant.parse(w.getString("end")), w.getString("plan"), w.getString("name"), sets(w.getJSONArray("sets")), w.optString("recordId").takeIf { it.isNotEmpty() })
            }
            root.optJSONObject("swaps")?.let { s -> _swaps.value = s.keys().asSequence().associateWith { s.getString(it) }.filterValues { exercise(it) != null } }
            root.optJSONObject("active")?.let { a ->
                val ids = a.getJSONArray("exercises")
                val exercises = (0 until ids.length()).map { ids.getString(it) }
                if (exercises.all { exercise(it) != null }) _active.value = ActiveWorkout(
                    Instant.parse(a.getString("start")), a.getString("plan"), a.getString("name"), Place.valueOf(a.getString("place")),
                    exercises, a.getInt("index"), sets(a.getJSONArray("sets")), a.optString("restUntil").takeIf { it.isNotEmpty() }?.let(Instant::parse),
                )
            }
        } catch (e: Exception) {
            file.renameTo(File(file.parentFile, file.name + ".bad"))
        }
    }

    fun setActive(workout: ActiveWorkout?) {
        _active.value = workout
        write()
    }

    // Null when nothing was logged, and then nothing is kept.
    fun finish(now: Instant): LoggedWorkout? {
        val a = _active.value ?: return null
        val done = if (a.sets.isEmpty()) null else LoggedWorkout(a.start, maxOf(now, a.sets.last().end), a.plan, a.name, a.sets)
        if (done != null) _log.value += done
        _active.value = null
        write()
        return done
    }

    fun remove(start: Instant) {
        _log.value = _log.value.filter { it.start != start }
        write()
    }

    fun setRecordId(start: Instant, id: String) {
        _log.value = _log.value.map { if (it.start == start) it.copy(recordId = id) else it }
        write()
    }

    fun swap(plan: String, position: Int, id: String) {
        _swaps.value += "$plan/$position" to id
        write()
    }

    private fun write() {
        scope.launch {
            val sets = { list: List<LoggedSet> ->
                JSONArray(list.map { JSONObject().put("exercise", it.exercise).put("amount", it.amount).put("kg", it.kg).put("start", it.start.toString()).put("end", it.end.toString()) })
            }
            val root = JSONObject().put("swaps", JSONObject(_swaps.value)).put("log", JSONArray(_log.value.map { w ->
                JSONObject().put("start", w.start.toString()).put("end", w.end.toString()).put("plan", w.plan).put("name", w.name).put("sets", sets(w.sets)).put("recordId", w.recordId)
            }))
            _active.value?.let { a ->
                root.put("active", JSONObject().put("start", a.start.toString()).put("plan", a.plan).put("name", a.name).put("place", a.place.name)
                    .put("exercises", JSONArray(a.exercises)).put("index", a.index).put("sets", sets(a.sets)).put("restUntil", a.restUntil?.toString()))
            }
            val tmp = File.createTempFile("workouts", ".tmp", file.parentFile)
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    companion object {
        @Volatile private var instance: WorkoutStore? = null

        fun get(context: Context): WorkoutStore =
            instance ?: synchronized(this) {
                instance ?: WorkoutStore(File(context.filesDir, "workouts.json")).also { instance = it }
            }
    }
}
