package site.taagc.lahika.ai

/**
 * Provider-neutral contract for future local or explicitly configured remote models.
 * Implementations must not receive secrets or private phone content without explicit consent.
 */
interface AiModelProvider {
    val id: String
    val displayName: String
    val availability: ProviderAvailability

    suspend fun generate(request: AiModelRequest): AiModelResponse
}

enum class ProviderAvailability { READY, NOT_CONFIGURED, UNAVAILABLE }

data class AiModelRequest(
    val prompt: String,
    val systemInstruction: String? = null,
    val maxOutputTokens: Int = 512
)

data class AiModelResponse(
    val text: String,
    val providerId: String,
    val isComplete: Boolean = true
)

/** Explicit placeholder: the app reports that inference is not connected instead of faking AI output. */
object UnconfiguredAiProvider : AiModelProvider {
    override val id: String = "unconfigured"
    override val displayName: String = "AI model not connected"
    override val availability: ProviderAvailability = ProviderAvailability.NOT_CONFIGURED

    override suspend fun generate(request: AiModelRequest): AiModelResponse {
        throw IllegalStateException("No AI model is configured. Connect an approved on-device model before using AI generation.")
    }
}