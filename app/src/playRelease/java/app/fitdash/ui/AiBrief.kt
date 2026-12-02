package app.fitdash.ui

import android.util.Log
import app.fitdash.BuildConfig
import app.fitdash.billing.Premium
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

// Blocking network call; callers run it off the main thread. The server checks the subscription, then asks Claude.
fun fetchBrief(summary: String): String? {
    val token = Premium.token ?: return null
    val connection = URL(BuildConfig.BRIEF_URL).openConnection() as HttpURLConnection
    return try {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(JSONObject().put("purchaseToken", token).put("summary", summary).toString().toByteArray()) }
        if (connection.responseCode != 200) null
        else JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optString("brief").takeIf { it.isNotBlank() }
    } catch (e: IOException) {
        Log.w("fitdash", "AI brief failed", e)
        null
    } finally {
        connection.disconnect()
    }
}
