package site.taagc.lahika.learning

import android.content.Context

/**
 * Converts repeated, privacy-safe activity summaries into routine suggestions.
 * Suggestions are advisory only: this class never launches apps or performs actions.
 */
object RoutineSuggestionEngine {
    data class Suggestion(val title: String, val reason: String, val proposedRoutine: String)

    fun generate(context: Context, limit: Int = 5): List<Suggestion> {
        val suggestions = mutableListOf<Suggestion>()
        val events = ActionLearningStore.recent(context, 500)
        val counts = events.groupingBy { it.action }.eachCount()

        counts.entries.filter { it.value >= 3 }.sortedByDescending { it.value }.take(limit).forEach { entry ->
            suggestions += Suggestion(
                title = "Review a shortcut for: " + entry.key,
                reason = "You recorded this action " + entry.value + " times in your recent learning history.",
                proposedRoutine = "Offer this action as a one-tap shortcut. Do not run it automatically."
            )
        }

        val frequentApp = UsageLearningStore.today(context, 5).firstOrNull()
        if (frequentApp != null && suggestions.size < limit) {
            suggestions += Suggestion(
                title = "Consider a " + frequentApp.appName + " quick launch",
                reason = frequentApp.appName + " has " + frequentApp.foregroundMinutes + " foreground minutes in the last 24 hours.",
                proposedRoutine = "Add an optional launcher shortcut after you approve it."
            )
        }
        return suggestions.distinctBy { it.title }.take(limit)
    }
}