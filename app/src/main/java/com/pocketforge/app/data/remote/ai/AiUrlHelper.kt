package com.pocketforge.app.data.remote.ai

import com.pocketforge.app.domain.model.AiProvider
import com.pocketforge.app.domain.model.ProviderWireFormat

object AiUrlHelper {

    fun resolveChatEndpoint(provider: AiProvider, customBaseUrl: String?): String {
        val raw = customBaseUrl?.trim().orEmpty().ifEmpty { provider.defaultBaseUrl }
        val trimmed = raw.trimEnd('/')

        return when (provider.wireFormat) {
            ProviderWireFormat.ANTHROPIC_MESSAGES -> {
                when {
                    trimmed.endsWith("/v1/messages") -> trimmed
                    trimmed.endsWith("/v1") -> "$trimmed/messages"
                    else -> "$trimmed/v1/messages"
                }
            }
            ProviderWireFormat.OPENAI_CHAT_COMPLETIONS -> {
                when {
                    trimmed.endsWith("/chat/completions") -> trimmed
                    trimmed.endsWith("/v1") -> "$trimmed/chat/completions"
                    else -> "$trimmed/v1/chat/completions"
                }
            }
        }
    }

    fun resolveModelsEndpoint(provider: AiProvider, customBaseUrl: String?): String {
        val raw = customBaseUrl?.trim().orEmpty().ifEmpty { provider.defaultBaseUrl }
        val trimmed = raw.trimEnd('/')
        return when {
            trimmed.endsWith("/v1/messages") -> trimmed.removeSuffix("/messages") + "/models"
            trimmed.endsWith("/chat/completions") -> trimmed.removeSuffix("/chat/completions") + "/models"
            trimmed.endsWith("/v1") -> "$trimmed/models"
            else -> "$trimmed/v1/models"
        }
    }
}
