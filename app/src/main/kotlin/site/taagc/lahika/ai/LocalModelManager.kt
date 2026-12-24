package site.taagc.lahika.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

data class LocalModelArtifact(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long?,
    val mimeType: String?,
    val format: String
)

/**
 * Remembers a model file selected by the user through Android's Storage Access Framework.
 * This is artifact registration only; it does not claim the file can be loaded or inferred.
 */
object LocalModelManager {
    private const val PREFS = "lahika_local_model"
    private const val KEY_URI = "selected_model_uri"
    private const val KEY_NAME = "selected_model_name"
    private const val KEY_SIZE = "selected_model_size"
    private const val KEY_MIME = "selected_model_mime"
    private const val KEY_FORMAT = "selected_model_format"

    private val supportedExtensions = listOf(".task", ".tflite", ".litertlm", ".gguf")

    fun register(context: Context, uri: Uri): LocalModelArtifact {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)
        var displayName = "Selected model file"
        var sizeBytes: Long? = null

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) displayName = cursor.getString(nameIndex) ?: displayName
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) sizeBytes = cursor.getLong(sizeIndex)
                }
            }

        val extension = supportedExtensions.firstOrNull {
            displayName.lowercase(Locale.ROOT).endsWith(it)
        } ?: throw IllegalArgumentException(
            "Unsupported model file extension. Choose a .task, .tflite, .litertlm or .gguf file."
        )

        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Some document providers grant only temporary access; retain metadata but report on later access.
        }

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_URI, uri.toString())
            .putString(KEY_NAME, displayName.take(180))
            .putLong(KEY_SIZE, sizeBytes ?: -1L)
            .putString(KEY_MIME, mimeType)
            .putString(KEY_FORMAT, extension.removePrefix(".").uppercase(Locale.ROOT))
            .apply()

        return LocalModelArtifact(uri, displayName, sizeBytes, mimeType, extension)
    }

    fun selected(context: Context): LocalModelArtifact? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rawUri = prefs.getString(KEY_URI, null) ?: return null
        val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
        val size = prefs.getLong(KEY_SIZE, -1L).takeIf { it >= 0L }
        val format = prefs.getString(KEY_FORMAT, "UNKNOWN") ?: "UNKNOWN"
        return LocalModelArtifact(
            uri = uri,
            displayName = prefs.getString(KEY_NAME, "Selected model file") ?: "Selected model file",
            sizeBytes = size,
            mimeType = prefs.getString(KEY_MIME, null),
            format = format
        )
    }

    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rawUri = prefs.getString(KEY_URI, null)
        if (rawUri != null) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(rawUri),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        prefs.edit().clear().apply()
    }

    fun formatSize(bytes: Long?): String {
        if (bytes == null) return "Size not reported by document provider"
        if (bytes < 1_024L) return "$bytes B"
        val kb = bytes / 1_024.0
        if (kb < 1_024.0) return String.format(Locale.ROOT, "%.1f KB", kb)
        val mb = kb / 1_024.0
        if (mb < 1_024.0) return String.format(Locale.ROOT, "%.1f MB", mb)
        return String.format(Locale.ROOT, "%.2f GB", mb / 1_024.0)
    }
}
