package site.taagc.lahika.agent

/**
 * Central policy boundary for all autonomous actions.
 *
 * The app may autonomously perform only low-impact, reversible actions.
 * Sensitive actions must be presented to the user for confirmation.
 */
enum class AutonomyMode { MANUAL, ASSISTED, AUTONOMOUS }

enum class ActionRisk { LOW, SENSITIVE, HIGH }

data class AgentAction(
    val id: String,
    val title: String,
    val risk: ActionRisk
)

object AutomationPolicy {
    fun mayRunWithoutConfirmation(
        mode: AutonomyMode,
        action: AgentAction
    ): Boolean {
        if (mode != AutonomyMode.AUTONOMOUS) return false
        return action.risk == ActionRisk.LOW
    }

    fun requiresExplicitConfirmation(action: AgentAction): Boolean =
        action.risk != ActionRisk.LOW
}
