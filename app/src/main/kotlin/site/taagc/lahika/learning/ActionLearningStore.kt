package site.taagc.lahika.learning

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local action history for Lahika's learning loop.
 * Stores action labels and outcomes only; never stores message bodies,
 * passwords, notification text, typed free-form commands, or contact details.
 */
object ActionLearningStore {
    private const val PREFS = "lahika_action_learning"
    private const val EVENTS = "events"
    private const val ENABLED = "learning_enabled"
    private const val MAX_EVENTS = 500

    data class Event(val action: String, val outcome: String, val time: String)

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(ENABLED, enabled).apply()
    }

    @Synchronized
    fun record(context: Context, action: String, outcome: String = "completed") {
        if (!isEnabled(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = try { JSONArray(prefs.getString(EVENTS, "[]")) } catch (_: Exception) { JSONArray() }
        val next = JSONArray()
        val start = (old.length() - MAX_EVENTS + 1).coerceAtLeast(0)
        for (i in start until old.length()) next.put(old.optJSONObject(i) ?: continue)
        val safeAction = action.take(80).replace(Regex("[\\r\\n]"), " ")
        val safeOutcome = outcome.take(100).replace(Regex("[\\r\\n]"), " ")
        next.put(JSONObject()
            .put("action", safeAction)
            .put("outcome", safeOutcome)
            .put("time", System.currentTimeMillis()))
        prefs.edit().putString(EVENTS, next.toString()).apply()
    }

    fun recent(context: Context, limit: Int = 8): List<Event> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = try { JSONArray(prefs.getString(EVENTS, "[]")) } catch (_: Exception) { JSONArray() }
        val formatter = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        return (data.length() - 1 downTo 0).take(limit).mapNotNull { i ->
            data.optJSONObject(i)?.let {
                Event(
                    action = it.optString("action", "Action"),
                    outcome = it.optString("outcome", "recorded"),
                    time = formatter.format(Date(it.optLong("time")))
                )
            }
        }
    }

    fun count(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return try { JSONArray(prefs.getString(EVENTS, "[]")).length() } catch (_: Exception) { 0 }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(EVENTS).apply()
    }
}
