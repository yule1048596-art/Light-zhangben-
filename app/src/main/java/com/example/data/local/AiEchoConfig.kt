package com.example.data.local

import kotlinx.coroutines.flow.Flow

enum class AiApiProtocol {
    OPENAI_COMPAT,
    GEMINI_NATIVE,
}

enum class AiEchoProvider(
    val label: String,
    val protocol: AiApiProtocol,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val modelHint: String,
) {
    DOUBAO(
        label = "豆包（火山方舟）",
        protocol = AiApiProtocol.OPENAI_COMPAT,
        defaultBaseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        defaultModel = "doubao-seed-1-6-flash-250828",
        modelHint = "模型名或推理接入点 ID（如 ep-...）",
    ),
    DEEPSEEK(
        label = "DeepSeek",
        protocol = AiApiProtocol.OPENAI_COMPAT,
        defaultBaseUrl = "https://api.deepseek.com",
        defaultModel = "deepseek-flash",
        modelHint = "如 deepseek-flash（支持看图）",
    ),
    GEMINI(
        label = "Google Gemini",
        protocol = AiApiProtocol.GEMINI_NATIVE,
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        modelHint = "如 gemini-2.5-flash",
    ),
    QWEN(
        label = "通义千问",
        protocol = AiApiProtocol.OPENAI_COMPAT,
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen2.5-vl-7b-instruct",
        modelHint = "如 qwen2.5-vl-7b-instruct",
    ),
    SILICONFLOW(
        label = "硅基流动",
        protocol = AiApiProtocol.OPENAI_COMPAT,
        defaultBaseUrl = "https://api.siliconflow.cn/v1",
        defaultModel = "Qwen/Qwen2.5-VL-7B-Instruct",
        modelHint = "如 Qwen/Qwen2.5-VL-7B-Instruct",
    ),
    OPENAI_COMPAT(
        label = "OpenAI 兼容 / 中转",
        protocol = AiApiProtocol.OPENAI_COMPAT,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        modelHint = "支持多模态的视觉模型名",
    );

    companion object {
        fun fromRaw(raw: String?): AiEchoProvider =
            entries.firstOrNull { it.name == raw } ?: DOUBAO
    }
}

internal fun isSecureHttpsUrl(raw: String): Boolean = runCatching {
    val uri = java.net.URI(raw)
    uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
        uri.fragment == null && uri.query == null
}.getOrDefault(false)

data class AiProviderProfile(
    val provider: AiEchoProvider,
    val apiKey: String = "",
    val baseUrl: String = provider.defaultBaseUrl,
    val model: String = provider.defaultModel,
    val keyUnavailable: Boolean = false,
) {
    override fun toString(): String = "AiProviderProfile(provider=$provider, hasKey=${apiKey.isNotBlank()})"

    fun resolvedBaseUrl(): String =
        baseUrl.trim().trimEnd('/').ifEmpty { provider.defaultBaseUrl }

    fun resolvedModel(): String =
        model.trim().ifEmpty { provider.defaultModel }

    val hasSecureEndpoint: Boolean
        get() = isSecureHttpsUrl(resolvedBaseUrl())

    val isReady: Boolean
        get() = apiKey.isNotBlank() && hasSecureEndpoint && !keyUnavailable

    fun toAiEchoConfig(enabled: Boolean = true, confirmBeforeSend: Boolean = false): AiEchoConfig =
        AiEchoConfig(
            enabled = enabled,
            provider = provider,
            apiKey = apiKey,
            baseUrl = resolvedBaseUrl(),
            model = resolvedModel(),
            confirmBeforeSend = confirmBeforeSend,
            keyUnavailable = keyUnavailable,
        )
}

data class AiEchoConfig(
    val enabled: Boolean = true,
    val provider: AiEchoProvider = AiEchoProvider.DOUBAO,
    val apiKey: String = "",
    val baseUrl: String = provider.defaultBaseUrl,
    val model: String = provider.defaultModel,
    val confirmBeforeSend: Boolean = false,
    val keyUnavailable: Boolean = false,
    val providerProfiles: Map<AiEchoProvider, AiProviderProfile> = emptyMap(),
) {
    override fun toString(): String = "AiEchoConfig(enabled=$enabled, provider=$provider, confirmBeforeSend=$confirmBeforeSend)"

    fun resolvedBaseUrl(): String =
        baseUrl.trim().trimEnd('/').ifEmpty { provider.defaultBaseUrl }

    fun resolvedModel(): String =
        model.trim().ifEmpty { provider.defaultModel }

    fun profileFor(target: AiEchoProvider): AiProviderProfile =
        providerProfiles[target] ?: if (target == provider) {
            AiProviderProfile(
                provider = provider,
                apiKey = apiKey,
                baseUrl = resolvedBaseUrl(),
                model = resolvedModel(),
                keyUnavailable = keyUnavailable,
            )
        } else {
            AiProviderProfile(provider = target)
        }

    val hasSecureEndpoint: Boolean
        get() = isSecureHttpsUrl(resolvedBaseUrl())

    val isConfigured: Boolean
        get() = enabled && apiKey.isNotBlank() && hasSecureEndpoint && !keyUnavailable

    fun modelFetchKey(): String {
        val keyDigest = if (apiKey.isBlank()) {
            "empty"
        } else {
            val bytes = java.security.MessageDigest.getInstance("SHA-256")
                .digest(apiKey.trim().toByteArray(Charsets.UTF_8))
            bytes.take(8).joinToString("") { "%02x".format(it) }
        }
        return "${provider.name}|${resolvedBaseUrl()}|$keyDigest"
    }
}

interface AiEchoConfigStore {
    val aiConfigFlow: Flow<AiEchoConfig>
    suspend fun updateAiConfig(config: AiEchoConfig)
    suspend fun saveProviderProfile(profile: AiProviderProfile, activate: Boolean = false) {
        if (activate) updateAiConfig(profile.toAiEchoConfig())
    }
    suspend fun setActiveProvider(provider: AiEchoProvider) {}
    suspend fun updateEchoBehavior(enabled: Boolean, confirmBeforeSend: Boolean) {}
}
