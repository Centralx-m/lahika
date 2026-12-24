package site.taagc.lahika.learning

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings

/**
 * Optional, read-only app-usage learning.
 * Reads foreground duration aggregates only; never reads screens, keystrokes,
 * notification contents, messages, contacts, or passwords.
 */
object UsageLearningStore {
    data class AppUsage(val appName: String, val foregroundMinutes: Long)

    fun hasAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openAccessSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun today(context: Context, limit: Int = 8): List<AppUsage> {
        if (!hasAccess(context)) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - 24L * 60L * 60L * 1000L
        return try {
            manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                .orEmpty()
                .asSequence()
                .filter { it.totalTimeInForeground > 0L && it.packageName != context.packageName }
                .groupBy { it.packageName }
                .map { (packageName, entries) ->
                    val duration = entries.sumOf { it.totalTimeInForeground }
                    val label = try {
                        val app = context.packageManager.getApplicationInfo(packageName, 0)
                        context.packageManager.getApplicationLabel(app).toString()
                    } catch (_: Exception) {
                        packageName.substringAfterLast('.')
                    }
                    AppUsage(label, duration / 60_000L)
                }
                .sortedByDescending { it.foregroundMinutes }
                .take(limit)
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}