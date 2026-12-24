package site.taagc.lahika.ai

import android.content.Context
import android.net.Uri
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ConversationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Real on-device text generation backed by Google's LiteRT-LM Kotlin runtime.
 * Model files are copied from the user's granted document URI into app-private storage.
 * This provider exposes text generation only; it never executes model tool calls or phone actions.
 */
class LiteRtLmModelProvider private constructor(
    private val engine: Engine,
    private val modelName: String
) : AiModelProvider, AutoCloseable {

    override val id: String = "google-litert-lm"
    override val displayName: String = "LiteRT-LM · $modelName"
    override val availability: ProviderAvailability = ProviderAvailability.READY

    override suspend fun generate(request: AiModelRequest): AiModelResponse = withContext(Dispatchers.IO) {
        require(request.prompt.isNotBlank()) { "Enter a prompt before asking LAHIKA." }
        require(request.prompt.length <= 10_000) { "Prompt exceeds the local model input limit." }
        val boundedPrompt = buildString {
            request.systemInstruction?.takeIf { it.isNotBlank() }?.let {
                append("SYSTEM INSTRUCTION\n")
                append(it.take(2_000))
                append("\n\n")
            }
            append(request.prompt)
        }.take(12_000)

        val output = StringBuilder()
        val outputLimit = request.maxOutputTokens.coerceIn(1, 2_048)
        engine.createConversation(ConversationConfig(maxOutputToken = outputLimit)).use { conversation ->
            // LiteRT-LM 0.20.1 exposes sendMessageAsync(...): Flow<Message>.
            // Message.toString() yields each streamed text chunk.
            conversation.sendMessageAsync(boundedPrompt).collect { message ->
                val chunk = message.toString()
                if (chunk.isNotEmpty() && output.length < 12_000) {
                    output.append(chunk.take(12_000 - output.length))
                }
            }
        }
        val answer = output.toString().trim()
        check(answer.isNotEmpty()) { "LiteRT-LM returned an empty response." }
        AiModelResponse(
            text = answer,
            providerId = id,
            isComplete = true
        )
    }

    override fun close() {
        runCatching { engine.close() }
    }

    companion object {
        /**
         * Copies and initializes the selected .litertlm model off the UI thread.
         * A successful return means the native runtime initialized the actual model.
         */
        suspend fun load(context: Context, modelUri: Uri, modelName: String): LiteRtLmModelProvider =
            withContext(Dispatchers.IO) {
                require(modelName.lowercase().endsWith(".litertlm")) {
                    "Only .litertlm model files can be loaded by this runtime."
                }
                val appContext = context.applicationContext
                val modelDirectory = File(appContext.filesDir, "lahika-models")
                if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
                    throw IOException("Unable to create LAHIKA model storage.")
                }

                val target = File(modelDirectory, "selected-model.litertlm")
                val capabilityReport = DeviceCapabilityChecker.inspect(appContext)
                val descriptorSize = runCatching {
                    appContext.contentResolver.openAssetFileDescriptor(modelUri, "r")?.use { it.length }
                }.getOrNull()?.takeIf { it > 0L }
                if (descriptorSize != null) {
                    DeviceCapabilityChecker.requireStorage(capabilityReport, descriptorSize)
                }

                val temporary = File(modelDirectory, "selected-model.tmp")
                try {
                    val input = appContext.contentResolver.openInputStream(modelUri)
                        ?: throw IOException("Android could not open the selected model file.")
                    input.use { source ->
                        temporary.outputStream().buffered().use { destination ->
                            source.copyTo(destination, DEFAULT_BUFFER_SIZE)
                        }
                    }
                    if (!temporary.exists() || temporary.length() == 0L) {
                        throw IOException("The selected model file is empty or unreadable.")
                    }
                    if (!temporary.renameTo(target)) {
                        temporary.copyTo(target, overwrite = true)
                        temporary.delete()
                    }
                } catch (error: Exception) {
                    temporary.delete()
                    throw error
                }

                val engine = Engine(
                    EngineConfig(
                        modelPath = target.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = File(appContext.cacheDir, "litertlm-cache").absolutePath
                    )
                )
                try {
                    engine.initialize()
                    LiteRtLmModelProvider(engine, modelName)
                } catch (error: Exception) {
                    runCatching { engine.close() }
                    throw IllegalStateException(
                        "LiteRT-LM could not initialize this model on this device: ${error.message ?: "unknown runtime error"}",
                        error
                    )
                }
            }
    }
}
