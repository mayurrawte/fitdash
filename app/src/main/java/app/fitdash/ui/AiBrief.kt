package app.fitdash.ui

import android.content.Context
import android.util.Log
import app.fitdash.ui.today.Brief
import java.time.LocalDate
import app.fitdash.BuildConfig
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig

private const val BRIEF_SYSTEM = """You write the daily brief inside fitdash, a calm health dashboard.
From the user's data, write at most three short sentences in plain English.
The first says what kind of day to have: train hard, train moderately, take it easy, or rest and sleep earlier.
The second gives the reason, naming only the one or two numbers that matter and how they compare with the user's baseline.
An optional third gives one practical tip for today.
Do not diagnose. If a number has been well outside the baseline for several days, suggest checking with a doctor.
No emoji, no headings, no lists, no greetings."""

private val client by lazy { AnthropicOkHttpClient.builder().apiKey(BuildConfig.ANTHROPIC_KEY).build() }

// Blocking network call; callers run it off the main thread. Null when the brief could not be written.
fun fetchBrief(summary: String): String? = try {
    val params = MessageCreateParams.builder()
        .model("claude-haiku-5-5")
        .maxTokens(2000L)
        .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
        .system(BRIEF_SYSTEM)
        .addUserMessage(summary)
        .build()
    client.messages().create(params).content()
        .flatMap { block -> block.text().map { listOf(it.text()) }.orElse(emptyList()) }
        .joinToString("").trim().takeIf { it.isNotEmpty() }
} catch (e: AnthropicException) {
    Log.w("fitdash", "AI brief failed", e)
    null
}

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
