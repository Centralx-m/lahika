package site.taagc.lahika.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs

/**
 * Collects conservative device-readiness signals before loading a local model.
 * RAM and ABI are advisory only; actual compatibility is decided by the model runtime.
 */
data class DeviceCapabilityReport(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val availableStorageBytes: Long,
    val supportedAbis: List<String>,
    val warnings: List<String>
) {
    fun summary(): String = buildString {
        append("RAM: ")
        append(formatBytes(availableRamBytes))
        append(" available / ")
        append(formatBytes(totalRamBytes))
        append(" total. Storage: ")
        append(formatBytes(availableStorageBytes))
        append(" available. ABI: ")
        append(supportedAbis.joinToString().ifBlank { "unknown" })
        if (warnings.isNotEmpty()) {
            append(". ")
            append(warnings.joinToString(" "))
        }
    }

    companion object {
        private fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "unknown"
            val gib = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gib >= 1.0) "%.1f GB".format(gib)
            else "%.0f MB".format(bytes / (1024.0 * 1024.0))
        }
    }
}

object DeviceCapabilityChecker {
    fun inspect(context: Context): DeviceCapabilityReport {
        val appContext = context.applicationContext
        val memory = ActivityManager.MemoryInfo()
        val manager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager.getMemoryInfo(memory)

        val storage = StatFs(appContext.filesDir.absolutePath)
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val warnings = buildList {
            if (memory.lowMemory) {
                add("Android reports low-memory conditions; close other apps before loading a large model.")
            }
            if (memory.availMem in 1 until 768L * 1024L * 1024L) {
                add("Available RAM is below 768 MB. Model initialization may fail or Android may stop the app.")
            }
            if (abis.isEmpty()) add("Android did not report a supported CPU ABI.")
        }

        return DeviceCapabilityReport(
            totalRamBytes = memory.totalMem.coerceAtLeast(0L),
            availableRamBytes = memory.availMem.coerceAtLeast(0L),
            availableStorageBytes = storage.availableBytes.coerceAtLeast(0L),
            supportedAbis = abis,
            warnings = warnings
        )
    }

    fun requireStorage(report: DeviceCapabilityReport, modelBytes: Long) {
        require(modelBytes > 0L) { "The selected model file size could not be determined." }
        val reserve = 256L * 1024L * 1024L
        require(report.availableStorageBytes >= modelBytes + reserve) {
            "Not enough free storage. LAHIKA needs space for the model plus a 256 MB safety reserve. " + report.summary()
        }
    }
}
