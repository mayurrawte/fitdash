package app.fitdash.settings

import kotlinx.coroutines.CompletableDeferred
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

enum class Tag(val label: String) {
    LATE_CAFFEINE("Late caffeine"), ALCOHOL("Alcohol"), LATE_MEAL("Late meal"), ILLNESS("Feeling ill"), TRAVEL("Travel"),
    SCREEN_IN_BED("Screen in bed"), STRESS("Stressful day"), LATE_WORKOUT("Late workout"), NAP("Napped"), EARLY_BED("Early night"),
}

enum class NutrientKind { PROTEIN, CAFFEINE }

// Protein grams or caffeine mg.
data class Entry(val at: Instant, val amount: Double, val recordId: String?)

enum class Meal(val label: String) { BREAKFAST("Breakfast"), LUNCH("Lunch"), SNACK("Snack"), DINNER("Dinner") }

data class FoodEntry(val at: Instant, val name: String, val kcal: Int, val meal: Meal)

data class DayJournal(
    val tags: Set<Tag> = emptySet(),
    val protein: List<Entry> = emptyList(),
    val caffeine: List<Entry> = emptyList(),
    val food: List<FoodEntry> = emptyList(),
    val waistCm: Int? = null,
    val chestCm: Int? = null,
    // Routine slot id to the option picked, or "" for a slot without options.
    val routine: Map<String, String> = emptyMap(),
) {
    fun isEmpty() = tags.isEmpty() && protein.isEmpty() && caffeine.isEmpty() && food.isEmpty() && waistCm == null && chestCm == null && routine.isEmpty()

    fun entries(kind: NutrientKind) = if (kind == NutrientKind.PROTEIN) protein else caffeine

    fun withEntries(kind: NutrientKind, list: List<Entry>) = if (kind == NutrientKind.PROTEIN) copy(protein = list) else copy(caffeine = list)
}

class JournalStore(
    private val file: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
) {
    private val _flow = MutableStateFlow(emptyMap<LocalDate, DayJournal>())
    val flow: StateFlow<Map<LocalDate, DayJournal>> = _flow
    private val lock = Any()
    private var loaded = false
    private val pending = mutableListOf<(Map<LocalDate, DayJournal>) -> Map<LocalDate, DayJournal>>()
    private val ready = CompletableDeferred<Unit>()

    // For the reminder worker, which may ask before the file has been read.
    suspend fun loaded(): Map<LocalDate, DayJournal> {
        ready.await()
        return flow.value
    }

    init {
        scope.launch {
            val text = if (file.exists()) file.readText() else ""
            val days = mutableMapOf<LocalDate, DayJournal>()
            if (text.isNotBlank()) {
                try {
                    val root = JSONObject(text)
                    val entries = { arr: JSONArray ->
                        (0 until arr.length()).map { i ->
                            val e = arr.getJSONObject(i)
                            Entry(Instant.parse(e.getString("at")), e.getDouble("amount"), e.optString("recordId").takeIf { it.isNotEmpty() })
                        }
                    }
                    for (key in root.keys()) {
                        val day = root.getJSONObject(key)
                        val tags = day.optJSONArray("tags") ?: JSONArray()
                        var j = DayJournal(tags = (0 until tags.length()).mapNotNull { i -> runCatching { Tag.valueOf(tags.getString(i)) }.getOrNull() }.toSet())
                        for (kind in NutrientKind.entries) j = j.withEntries(kind, entries(day.optJSONArray(kind.name.lowercase()) ?: JSONArray()))
                        val food = day.optJSONArray("food") ?: JSONArray()
                        val routine = day.optJSONObject("routine") ?: JSONObject()
                        j = j.copy(
                            routine = routine.keys().asSequence().associateWith { routine.getString(it) },
                            food = (0 until food.length()).map { i ->
                                val f = food.getJSONObject(i)
                                FoodEntry(Instant.parse(f.getString("at")), f.getString("name"), f.getInt("kcal"), Meal.valueOf(f.getString("meal")))
                            },
                            waistCm = day.optInt("waist").takeIf { it > 0 },
                            chestCm = day.optInt("chest").takeIf { it > 0 },
                        )
                        days[LocalDate.parse(key)] = j
                    }
                } catch (e: Exception) {
                    if (e !is JSONException && e !is DateTimeParseException && e !is IllegalArgumentException) throw e
                    days.clear()
                    file.renameTo(File(file.parentFile, file.name + ".bad"))
                }
            }
            synchronized(lock) {
                _flow.value = pending.fold(days.toMap()) { m, apply -> apply(m) }
                pending.clear()
                loaded = true
            }
            ready.complete(Unit)
        }
    }

    fun toggle(date: LocalDate, tag: Tag) = update(date) { d ->
        d.copy(tags = if (tag in d.tags) d.tags - tag else d.tags + tag)
    }

    fun add(date: LocalDate, kind: NutrientKind, entry: Entry) = update(date) { d -> d.withEntries(kind, d.entries(kind) + entry) }

    fun remove(date: LocalDate, kind: NutrientKind, at: Instant) = update(date) { d -> d.withEntries(kind, d.entries(kind).filter { it.at != at }) }

    fun setRecordId(date: LocalDate, kind: NutrientKind, at: Instant, recordId: String) = update(date) { d ->
        d.withEntries(kind, d.entries(kind).map { if (it.at == at) it.copy(recordId = recordId) else it })
    }

    fun addFood(date: LocalDate, entry: FoodEntry) = update(date) { d -> d.copy(food = d.food + entry) }

    // By entry, not time: foods added to a past day all share their meal's hour.
    fun removeFood(date: LocalDate, entry: FoodEntry) = update(date) { d -> d.copy(food = d.food - entry) }

    fun setRoutine(date: LocalDate, id: String, pick: String?) = update(date) { d ->
        d.copy(routine = if (pick == null) d.routine - id else d.routine + (id to pick))
    }

    fun setBody(date: LocalDate, waistCm: Int?, chestCm: Int?) = update(date) { d -> d.copy(waistCm = waistCm, chestCm = chestCm) }

    private fun update(date: LocalDate, change: (DayJournal) -> DayJournal) {
        val apply = { days: Map<LocalDate, DayJournal> ->
            val day = change(days[date] ?: DayJournal())
            val next = days.toMutableMap()
            if (day.isEmpty()) next.remove(date) else next[date] = day
            next
        }
        synchronized(lock) {
            _flow.value = apply(_flow.value)
            if (!loaded) pending += apply
        }
        // The load is the first job on this serial scope, so the write always sees the loaded journal.
        scope.launch {
            val root = JSONObject()
            for ((d, j) in _flow.value) {
                val entries = { list: List<Entry> ->
                    JSONArray(list.map { JSONObject().put("at", it.at.toString()).put("amount", it.amount).put("recordId", it.recordId ?: "") })
                }
                val json = JSONObject().put("tags", JSONArray(j.tags.map { it.name }))
                for (kind in NutrientKind.entries) json.put(kind.name.lowercase(), entries(j.entries(kind)))
                json.put("food", JSONArray(j.food.map { JSONObject().put("at", it.at.toString()).put("name", it.name).put("kcal", it.kcal).put("meal", it.meal.name) }))
                json.put("routine", JSONObject(j.routine))
                j.waistCm?.let { json.put("waist", it) }
                j.chestCm?.let { json.put("chest", it) }
                root.put(d.toString(), json)
            }
            val tmp = File.createTempFile("journal", ".tmp", file.parentFile)
            tmp.writeText(root.toString())
            tmp.renameTo(file)
        }
    }

    companion object {
        @Volatile private var instance: JournalStore? = null

        fun get(context: Context): JournalStore =
            instance ?: synchronized(this) {
                instance ?: JournalStore(File(context.filesDir, "journal.json")).also { instance = it }
            }
    }
}
