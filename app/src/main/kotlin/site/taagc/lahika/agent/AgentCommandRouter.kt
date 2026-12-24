package site.taagc.lahika.agent

import android.content.Context
import site.taagc.lahika.social.SocialAppCatalog
import site.taagc.lahika.learning.ActionLearningStore

/**
 * First-stage deterministic command router. It intentionally supports a small
 * allowlist instead of interpreting arbitrary text as permission to act.
 */
object AgentCommandRouter {
    fun execute(context: Context, command: String, autonomousEnabled: Boolean): String {
        val normalized = command.trim().lowercase()
        if (normalized.isBlank()) return "Enter a command first."

        if (!autonomousEnabled) {
            ActionLearningStore.record(context, "Command blocked: autonomous mode off", "blocked")
            return "Autonomous mode is off. Enable it to let Lahika run approved low-risk commands."
        }

        val result = when {
            normalized in setOf("open dialer", "open phone", "show dialer") -> {
                PhoneActionExecutor.openDialer(context)
                "Opened the phone dialer. You control whether to place a call."
            }
            normalized in setOf("compose sms", "open messages", "write sms") -> {
                PhoneActionExecutor.composeSms(context)
                "Opened the SMS composer. Review and send the message yourself."
            }
            normalized in setOf("open camera", "launch camera") -> {
                PhoneActionExecutor.openCamera(context)
                "Opened the camera."
            }
            normalized in setOf("open settings", "device settings") -> {
                PhoneActionExecutor.openDeviceSettings(context)
                "Opened Android settings."
            }
            normalized in setOf("open wi-fi settings", "open wifi settings") -> {
                PhoneActionExecutor.openWifiSettings(context)
                "Opened Wi-Fi settings. Android controls protected connectivity changes."
            }
            normalized in setOf("enable notification access", "notification access") -> {
                PhoneActionExecutor.openNotificationAccessSettings(context)
                "Opened Notification Access settings. Enable Lahika there only if you want it to process notifications."
            }
            normalized.startsWith("open ") -> {
                val requested = normalized.removePrefix("open ").trim()
                val app = SocialAppCatalog.apps.firstOrNull {
                    it.name.lowercase() == requested ||
                        (requested == "x" && it.name == "X")
                }
                if (app == null) {
                    "I don't have an approved action for that app yet."
                } else if (PhoneActionExecutor.launchApp(context, app.packageName)) {
                    "Opened ${app.name}. Account actions remain inside the provider's authorized experience."
                } else {
                    "${app.name} is not installed on this device."
                }
            }
            normalized.startsWith("call ") || normalized.startsWith("send ") ||
                normalized.startsWith("post ") || normalized.startsWith("publish ") -> {
                "That action needs a review step. I can open the relevant app, but I won't place calls, send messages, or publish content without a separate confirmation and supported integration."
            }
            else -> "I don't recognize that command yet. Try: open dialer, compose SMS, open camera, open settings, open Wi-Fi settings, open WhatsApp, or enable notification access."
        }
        val actionLabel = when {
            normalized in setOf("open dialer", "open phone", "show dialer") -> "Open phone dialer"
            normalized in setOf("compose sms", "open messages", "write sms") -> "Open SMS composer"
            normalized in setOf("open camera", "launch camera") -> "Open camera"
            normalized in setOf("open settings", "device settings") -> "Open device settings"
            normalized.contains("wi-fi") || normalized.contains("wifi") -> "Open Wi-Fi settings"
            normalized.contains("notification access") -> "Open notification access settings"
            normalized.startsWith("open ") -> "Launch social app"
            normalized.startsWith("call ") || normalized.startsWith("send ") ||
                normalized.startsWith("post ") || normalized.startsWith("publish ") -> "Sensitive action blocked pending confirmation"
            else -> "Unrecognized command"
        }
        ActionLearningStore.record(context, actionLabel, if (result.startsWith("I don't recognize")) "not understood" else "processed")
        return result
    }
}
