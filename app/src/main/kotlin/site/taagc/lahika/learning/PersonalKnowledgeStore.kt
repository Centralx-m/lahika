package site.taagc.lahika.learning

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Explicitly user-authored local knowledge; never scrapes private phone content. */
object PersonalKnowledgeStore {
    private const val PREFS = "lahika_personal_knowledge"
    private const val KEY_ITEMS = "items"
    private const val MAX_ITEMS = 200
    private const val MAX_LENGTH = 500

    data class Note(val id: String, val text: String, val createdAt: Long)

    fun add(context: Context, rawText: String): Boolean {
        val value = rawText.trim().replace(Regex("\\s+"), " ")
        if (value.length !in 2..MAX_LENGTH || looksLikeSecret(value)) return false
        val items = readArray(context)
        if (items.length() >= MAX_ITEMS) return false
        items.put(JSONObject()
            .put("id", UUID.randomUUID().toString())
            .put("text", value)
            .put("createdAt", System.currentTimeMillis()))
        save(context, items)
        return true
    }

    fun list(context: Context): List<Note> {
        val array = readArray(context)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val text = item.optString("text").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Note(id, text, item.optLong("createdAt"))
        }.sortedByDescending { it.createdAt }
    }

    fun delete(context: Context, id: String): Boolean {
        val old = readArray(context)
        val next = JSONArray()
        var removed = false
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") == id) removed = true else next.put(item)
        }
        if (removed) save(context, next)
        return removed
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply()
    }

    /** Bounded memory context for future model inference. */
    fun buildContext(context: Context, maxItems: Int = 20, maxChars: Int = 4_000): String {
        val output = StringBuilder()
        for (note in list(context).take(maxItems.coerceIn(0, MAX_ITEMS))) {
            val line = "- " + note.text + "\n"
            if (output.length + line.length > maxChars) break
            output.append(line)
        }
        return output.toString().trim()
    }

    private fun readArray(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ITEMS, null)
            ?: return JSONArray()
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    private fun save(context: Context, array: JSONArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    private fun looksLikeSecret(value: String): Boolean {
        val lower = value.lowercase()
        val hints = listOf("password:", "passcode:", "pin:", "otp:", "one-time code:", "api key:", "secret key:", "private key:")
        return hints.any { lower.contains(it) } ||
            Regex("(?i)\\b(password|passcode|otp|api[_ -]?key)\\s*=").containsMatchIn(value)
    }
}
