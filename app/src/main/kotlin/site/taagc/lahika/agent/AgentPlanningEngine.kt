package site.taagc.lahika.agent

import site.taagc.lahika.social.SocialAppCatalog

enum class PlanStatus { READY, NEEDS_CONFIRMATION, UNSUPPORTED }
data class PlannedStep(val title: String, val detail: String, val risk: ActionRisk)
data class AgentPlan(
    val originalRequest: String,
    val summary: String,
    val status: PlanStatus,
    val steps: List<PlannedStep>,
    val explanation: String
)

/** Deterministic planner: proposes steps only and never executes them. */
object AgentPlanningEngine {
    fun plan(request: String): AgentPlan {
        val normalized = request.trim().lowercase()
        if (normalized.isBlank()) return unsupported(request, "Enter a task to plan.")

        val steps = when {
            normalized in setOf("open dialer", "open phone", "show dialer") ->
                listOf(PlannedStep("Open phone dialer", "Show Android's dialer; the user decides whether to call.", ActionRisk.LOW))
            normalized in setOf("compose sms", "open messages", "write sms") ->
                listOf(PlannedStep("Open SMS composer", "Open the system composer; the user reviews and sends.", ActionRisk.SENSITIVE))
            normalized in setOf("open camera", "launch camera") ->
                listOf(PlannedStep("Open camera", "Launch the installed camera app.", ActionRisk.LOW))
            normalized in setOf("open settings", "device settings") ->
                listOf(PlannedStep("Open Android settings", "Show device settings without changing protected options.", ActionRisk.LOW))
            normalized in setOf("open wi-fi settings", "open wifi settings") ->
                listOf(PlannedStep("Open Wi-Fi settings", "Show Android connectivity controls; the user changes settings.", ActionRisk.SENSITIVE))
            normalized.startsWith("open ") -> {
                val name = normalized.removePrefix("open ").trim()
                val app = SocialAppCatalog.apps.firstOrNull {
                    it.name.equals(name, ignoreCase = true) || (name == "x" && it.name == "X")
                }
                if (app == null) emptyList()
                else listOf(PlannedStep("Launch " + app.name, "Open the installed app. Account activity remains under the provider's authorization.", ActionRisk.LOW))
            }
            normalized.startsWith("call ") ->
                listOf(PlannedStep("Prepare a call", "Resolve the intended recipient and show the dialer. No call will be placed automatically.", ActionRisk.HIGH))
            normalized.startsWith("send ") ->
                listOf(PlannedStep("Prepare a message", "Drafting and sending require a separate review and explicit user action.", ActionRisk.HIGH))
            normalized.startsWith("post ") || normalized.startsWith("publish ") ->
                listOf(PlannedStep("Prepare social content", "Publishing requires official account authorization and explicit final approval.", ActionRisk.HIGH))
            else -> emptyList()
        }

        if (steps.isEmpty()) return unsupported(request, "No safe, deterministic plan matches this request yet.")
        val needsApproval = steps.any { it.risk != ActionRisk.LOW }
        return AgentPlan(
            originalRequest = request,
            summary = "Plan contains " + steps.size + " step(s).",
            status = if (needsApproval) PlanStatus.NEEDS_CONFIRMATION else PlanStatus.READY,
            steps = steps,
            explanation = if (needsApproval)
                "This plan includes a sensitive action. It is a preview only and cannot execute without a separate confirmation."
            else
                "This plan contains only low-impact app navigation. Review it before choosing to run the matching approved command."
        )
    }

    private fun unsupported(request: String, reason: String) = AgentPlan(
        originalRequest = request,
        summary = "No executable plan created.",
        status = PlanStatus.UNSUPPORTED,
        steps = emptyList(),
        explanation = reason
    )
}
