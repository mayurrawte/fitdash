package app.fitdash.ui

import android.content.Context
import app.fitdash.ui.today.Brief
import java.time.LocalDate

object BriefStore {
    fun load(context: Context): Brief? {
        val prefs = context.getSharedPreferences("brief", Context.MODE_PRIVATE)
        val text = prefs.getString("text", null) ?: return null
        return Brief(LocalDate.ofEpochDay(prefs.getLong("date", 0L)), text)
    }

    fun save(context: Context, brief: Brief) {
        context.getSharedPreferences("brief", Context.MODE_PRIVATE).edit()
            .putLong("date", brief.date.toEpochDay()).putString("text", brief.text).apply()
    }
}
