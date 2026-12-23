package app.fitdash.settings

import java.time.LocalTime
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
import java.time.DayOfWeek

// No days means every day.
data class RoutineOption(val name: String, val days: Set<DayOfWeek> = emptySet(), val note: String? = null)

// auto is steps, active, sleep, water, protein or workout; such a slot ticks itself once the day reaches target.
data class RoutineSlot(
    val id: String,
    val title: String,
    val time: String? = null,
    val days: Set<DayOfWeek> = emptySet(),
    val auto: String? = null,
    val target: Double? = null,
    val note: String? = null,
    val options: List<RoutineOption> = emptyList(),
    // The question asked when the slot's time comes.
    val prompt: String? = null,
)

private val AUTO = setOf("steps", "active", "sleep", "water", "protein", "workout")

// "7:30" becomes "07:30", since slots sort and compare by this text; anything else that is not a time is dropped.
private fun clockTime(text: String): String? = runCatching { LocalTime.parse(text.padStart(5, '0')).toString() }.getOrNull()

fun parseRoutine(text: String): List<RoutineSlot> {
    val days = { arr: JSONArray? ->
        (0 until (arr?.length() ?: 0)).mapNotNull { i -> DayOfWeek.entries.firstOrNull { it.name.startsWith(arr!!.getString(i).uppercase()) } }.toSet()
    }
    // An AI may write an explicit null, which optString reads as the word "null".
    val str = { o: JSONObject, key: String -> if (o.isNull(key)) null else o.optString(key).trim().takeIf { it.isNotEmpty() } }
    return try {
        val slots = JSONObject(text).getJSONArray("slots")
        (0 until slots.length()).map { i ->
            val s = slots.getJSONObject(i)
            val options = s.optJSONArray("options") ?: JSONArray()
            RoutineSlot(
                s.getString("id"), s.getString("title"), str(s, "time")?.let(::clockTime), days(s.optJSONArray("days")),
                str(s, "auto")?.takeIf { it in AUTO }, s.optDouble("target").takeIf { !it.isNaN() }, str(s, "note"),
                (0 until options.length()).map { j ->
                    val o = options.optJSONObject(j) ?: JSONObject().put("name", options.getString(j))
                    RoutineOption(o.getString("name"), days(o.optJSONArray("days")), str(o, "note"))
                },
                str(s, "prompt"),
            )
        }.distinctBy { it.id }
    } catch (e: JSONException) {
        emptyList()
    }
}

fun routineJson(slots: List<RoutineSlot>): String {
    val days = { d: Set<DayOfWeek> -> JSONArray(d.map { it.name.take(3) }) }
    return JSONObject().put("slots", JSONArray(slots.map { s ->
        JSONObject().put("id", s.id).put("title", s.title).put("time", s.time).put("days", days(s.days)).put("auto", s.auto)
            .put("target", s.target).put("note", s.note).put("prompt", s.prompt)
            .put("options", JSONArray(s.options.map { o -> JSONObject().put("name", o.name).put("days", days(o.days)).put("note", o.note) }))
    })).toString()
}

class RoutineStore(
    private val file: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
) {
    private val _flow = MutableStateFlow(emptyList<RoutineSlot>())
    val flow: StateFlow<List<RoutineSlot>> = _flow

    init {
        scope.launch { if (file.exists()) _flow.value = parseRoutine(file.readText()) }
    }

    fun import(text: String): Boolean {
        // An AI's reply wraps the JSON in a code fence or a sentence.
        val json = if ('{' in text && '}' in text) text.substring(text.indexOf('{'), text.lastIndexOf('}') + 1) else text
        val slots = parseRoutine(json)
        if (slots.isEmpty()) return false
        _flow.value = slots
        write(json)
        return true
    }

    fun save(slots: List<RoutineSlot>) {
        _flow.value = slots
        write(routineJson(slots))
    }

    // Written aside and renamed, since the reminder worker may be reading the file.
    private fun write(json: String) {
        scope.launch {
            val tmp = File.createTempFile("routine", ".tmp", file.parentFile)
            tmp.writeText(json)
            tmp.renameTo(file)
        }
    }

    companion object {
        @Volatile private var instance: RoutineStore? = null

        fun file(context: Context) = File(context.filesDir, "routine.json")

        fun get(context: Context): RoutineStore =
            instance ?: synchronized(this) {
                instance ?: RoutineStore(file(context)).also { instance = it }
            }
    }
}
