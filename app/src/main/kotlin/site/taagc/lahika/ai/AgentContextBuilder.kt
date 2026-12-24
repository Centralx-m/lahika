package site.taagc.lahika.ai

import android.content.Context
import site.taagc.lahika.learning.ActionLearningStore
import site.taagc.lahika.learning.PersonalKnowledgeStore

/** Bounded context from approved notes and non-content action labels only. */
object AgentContextBuilder {
    fun build(context: Context, maxCharacters: Int = 6_000): String {
        val limit = maxCharacters.coerceIn(500, 6_000)
        val output = StringBuilder()
        fun appendSection(title: String, body: String) {
            if (body.isBlank() || output.length >= limit) return
            val section = "\n" + title + "\n" + body + "\n"
            output.append(section.take(limit - output.length))
        }

        appendSection(
            "USER-APPROVED PERSONAL KNOWLEDGE",
            PersonalKnowledgeStore.buildContext(context, maxItems = 20, maxChars = 3_000)
        )
        val insights = ActionLearningStore.insights(context).take(5)
            .joinToString("\n") { "- " + it.title + ": " + it.detail }
        appendSection("AGGREGATED ACTION PATTERNS", insights)

        val recentActions = ActionLearningStore.recent(context, 8)
            .joinToString("\n") { "- " + it.action + ": " + it.outcome }
        appendSection("RECENT NON-CONTENT ACTION LABELS", recentActions)
        return output.toString().trim()
    }
}
