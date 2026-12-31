package com.example.data

import com.example.data.local.AiApiProtocol
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiEchoProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class AiEchoResult(
    val title: String,
    val reply: String,
    val quote: String,
    val quoteSource: String,
    val quoteKind: String,
    val followUpQuestion: String,
)

data class AiQuoteResult(
    val quote: String,
    val quoteSource: String,
    val quoteKind: String,
)

data class AiFollowUpResult(
    val closing: String,
    val refinedTitle: String,
)

object AiMemoryEchoParser {
    private val VALID_KINDS = setOf("POEM", "LYRIC", "ESSAY", "MEME")

    fun extractJsonObject(raw: String): JSONObject {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        require(start >= 0 && end > start) { "模型返回格式不是有效 JSON" }
        return JSONObject(cleaned.substring(start, end + 1))
    }

    fun cleanTitle(raw: String): String =
        raw.trim()
            .removePrefix("《")
            .removeSuffix("》")
            .replace("\n", " ")
            .trim()
            .take(18)

    fun normalizeQuoteKind(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_KINDS) upper else "ESSAY"
    }

    fun parseInitialEcho(raw: String): AiEchoResult {
        val obj = extractJsonObject(raw)
        val title = cleanTitle(obj.optString("title"))
        val reply = obj.optString("reply").trim().take(240)
        val quote = obj.optString("quote").trim().take(160)
        val source = obj.optString("quoteSource").trim().removePrefix("——").removePrefix("—").trim().take(60)
        val kind = normalizeQuoteKind(obj.optString("quoteKind"))
        val followUp = obj.optString("followUpQuestion").trim().take(64)
        require(reply.isNotEmpty() || quote.isNotEmpty()) { "模型未生成有效回响内容" }
        return AiEchoResult(
            title = title,
            reply = reply,
            quote = quote,
            quoteSource = source,
            quoteKind = kind,
            followUpQuestion = followUp,
        )
    }

    fun parseQuoteOnly(raw: String): AiQuoteResult {
        val obj = extractJsonObject(raw)
        val quote = obj.optString("quote").trim().take(160)
        require(quote.isNotEmpty()) { "模型未返回新的签文" }
        val source = obj.optString("quoteSource").trim().removePrefix("——").removePrefix("—").trim().take(60)
        val kind = normalizeQuoteKind(obj.optString("quoteKind"))
        return AiQuoteResult(quote = quote, quoteSource = source, quoteKind = kind)
    }

    fun parseFollowUpClosing(raw: String): AiFollowUpResult {
        val obj = extractJsonObject(raw)
        val closing = obj.optString("closing").trim().take(180)
        val title = cleanTitle(obj.optString("refinedTitle"))
        require(closing.isNotEmpty()) { "模型未生成有效回应" }
        return AiFollowUpResult(closing = closing, refinedTitle = title)
    }

    fun extractModelText(protocol: AiApiProtocol, responseBody: String): String {
        val root = JSONObject(responseBody)
        return when (protocol) {
            AiApiProtocol.GEMINI_NATIVE -> {
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                            if (t.isNotEmpty()) append(t)
                        }
                    }
                }.trim()
            }
            AiApiProtocol.OPENAI_COMPAT -> {
                val content = root.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.opt("content")
                when (content) {
                    is String -> content.trim()
                    is JSONArray -> buildString {
                        for (i in 0 until content.length()) {
                            val obj = content.optJSONObject(i) ?: continue
                            if (obj.optString("type") == "text") append(obj.optString("text"))
                        }
                    }.trim()
                    else -> ""
                }
            }
        }.also { require(it.isNotEmpty()) { "接口返回内容为空，请检查模型是否支持视觉对话" } }
    }

    private val GEMINI_EXCLUDED_KEYWORDS = listOf(
        "embedding", "aqa", "imagen", "veo", "lyria", "tts", "audio", "live", "image-generation",
    )
    private val OPENAI_EXCLUDED_KEYWORDS = listOf(
        "embedding", "rerank", "whisper", "tts", "dall-e", "moderation", "bge-",
        "speech", "transcribe", "realtime", "sora", "flux", "sdxl", "stable-diffusion", "kolors",
    )

    fun parseModelList(
        protocol: AiApiProtocol,
        responseBody: String,
        preferredModel: String = "",
    ): List<String> {
        val root = JSONObject(responseBody)
        val rawIds = mutableListOf<String>()
        val excludedKeywords = when (protocol) {
            AiApiProtocol.GEMINI_NATIVE -> {
                val arr = root.optJSONArray("models")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val methods = obj.optJSONArray("supportedGenerationMethods")
                        if (methods != null && methods.length() > 0) {
                            var supportsGenerate = false
                            for (j in 0 until methods.length()) {
                                if (methods.optString(j) == "generateContent") {
                                    supportsGenerate = true
                                    break
                                }
                            }
                            if (!supportsGenerate) continue
                        }
                        val name = obj.optString("name").trim().removePrefix("models/")
                        if (name.isNotEmpty()) rawIds.add(name)
                    }
                }
                GEMINI_EXCLUDED_KEYWORDS
            }
            AiApiProtocol.OPENAI_COMPAT -> {
                val arr = root.optJSONArray("data") ?: root.optJSONArray("models")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim().ifBlank { obj.optString("name").trim() }
                        if (id.isNotEmpty()) rawIds.add(id)
                    }
                }
                OPENAI_EXCLUDED_KEYWORDS
            }
        }
        val filtered = rawIds.filter { id ->
            val lower = id.lowercase()
            excludedKeywords.none { kw -> lower.contains(kw) }
        }
        val candidates = if (filtered.isNotEmpty()) filtered else rawIds
        val sorted = candidates.distinct().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
        require(sorted.isNotEmpty()) { "接口未返回可用模型，可点下方手动指定" }
        val preferred = preferredModel.trim()
        return if (preferred.isNotEmpty() && preferred in sorted) {
            listOf(preferred) + sorted.filterNot { it == preferred }
        } else {
            sorted
        }
    }
}

private data class HttpReply(val code: Int, val body: String)

private object AiEchoPrompts {
    private const val ADAPTIVE_TONE_INSTRUCTION =
        "语气根据内容自然切换：安静治愈、风景、独处或抒情时刻写得温润克制有画面感；美食炫饭、完成目标、买到心头好或有趣日常则明亮俏皮、真诚喝彩。严禁浮夸叠词、油腻夸夸和客服腔。"

    fun initialSystem(): String = buildString {
        appendLine("你是「轻账本」里的「时光回响」，专门帮用户接住那些值得记住的消费与生活瞬间。")
        appendLine(ADAPTIVE_TONE_INSTRUCTION)
        appendLine("硬性规则：")
        appendLine("1. 绝不说教、绝不评判花钱贵不贵、绝不提预算/省钱/理性消费。")
        appendLine("2. 若有照片，先看图抓住真实的细节（颜色、光线、摆盘、环境、物品质感或氛围）；不要编造图中不存在的东西。")
        appendLine("3. 输出必须是严格 JSON 对象，不要 markdown 代码块，不要任何多余文字。")
        appendLine("JSON 字段定义：")
        appendLine("- title: 6到12字的具象明信片标题（不带书名号），像电影片名或日记题词。")
        appendLine("- reply: 2到3句温暖真诚的回应与夸奖，精准接住这一刻。")
        appendLine("- quote: 1句真正契合此情此景的惊喜签文。安静治愈/风景/读书/散步优先选真实诗句(POEM)、歌词(LYRIC)或书影佳句(ESSAY)；美食炫饭/抽奖/修完bug/轻松日常优先选让人会心一笑的俏皮话或网络热梗(MEME)。")
        appendLine("- quoteSource: 诗句/歌词/书影写作者与作品（如 汪曾祺 或 周杰伦《晴天》）；拿不准真实出处时绝不杜撰，直接留空；MEME 留空。")
        appendLine("- quoteKind: 只能是 POEM、LYRIC、ESSAY、MEME 之一。")
        appendLine("- followUpQuestion: 若用户文字少于24字或只传了照片（缺地点、同伴或当时感受），顺口轻问1句（不超过30字）；若信息已经很完整，返回空字符串。")
    }

    fun refreshQuoteSystem(): String =
        "你是「轻账本」的惊喜签文挑选师。请根据图片和记录，挑一句完全不同于上一条、更贴合此情此景的诗句(POEM)、歌词(LYRIC)、书影佳句(ESSAY)或让人会心一笑的俏皮热梗(MEME)。绝不杜撰名人名言出处。仅返回严格 JSON：{\"quote\":\"...\",\"quoteSource\":\"...\",\"quoteKind\":\"POEM|LYRIC|ESSAY|MEME\"}。"

    fun followUpSystem(): String = buildString {
        appendLine("你是「轻账本」里的「时光回响」。用户刚刚顺口回答了你关于这段生活记忆的追问。")
        appendLine(ADAPTIVE_TONE_INSTRUCTION)
        appendLine("绝不说教或提金额。请用 1 到 2 句温暖自然的收尾回应，并视情况把明信片标题润色得更贴切（也可沿用原标题）。")
        appendLine("仅返回严格 JSON：{\"closing\":\"...\",\"refinedTitle\":\"...\"}。")
    }

    fun buildRecordSummary(record: TransactionRecord, categoryName: String): String = buildString {
        append("时间：").append(LedgerDateUtils.formatMemoryMoment(record.occurredAtMillis))
        append(" ").append(LedgerDateUtils.formatTime(record.occurredAtMillis)).append('\n')
        append("分类：").append(categoryName).append('\n')
        if (record.note.isNotBlank()) append("简短备注：").append(record.note).append('\n')
        if (record.memoryNote.isNotBlank()) append("用户手记：").append(record.memoryNote).append('\n')
        if (record.photoFileNames.isNotEmpty()) append("附带照片数量：").append(record.photoFileNames.size).append('\n')
        if (record.memoryNote.isBlank() && record.photoFileNames.isNotEmpty()) {
            append("提示：用户只上传了照片，没有写手记文字。\n")
        }
    }
}

class AiMemoryEchoService(
    private val httpPost: suspend (url: String, headers: Map<String, String>, body: String) -> Pair<Int, String> =
        ::defaultHttpPost,
    private val httpGet: suspend (url: String, headers: Map<String, String>) -> Pair<Int, String> =
        ::defaultHttpGet,
) {
    suspend fun generateInitialEcho(
        config: AiEchoConfig,
        record: TransactionRecord,
        categoryName: String,
        base64Photos: List<String>,
    ): Result<AiEchoResult> = runCatchingAi {
        validateConfig(config)
        val userText = AiEchoPrompts.buildRecordSummary(record, categoryName)
        val raw = sendMultimodal(config, AiEchoPrompts.initialSystem(), userText, base64Photos, maxTokens = 480)
        AiMemoryEchoParser.parseInitialEcho(raw)
    }

    suspend fun refreshQuote(
        config: AiEchoConfig,
        record: TransactionRecord,
        categoryName: String,
        base64Photos: List<String>,
        previousQuote: String,
    ): Result<AiQuoteResult> = runCatchingAi {
        validateConfig(config)
        val userText = buildString {
            append(AiEchoPrompts.buildRecordSummary(record, categoryName))
            if (previousQuote.isNotBlank()) append("请避免重复上一条签文：").append(previousQuote).append('\n')
        }
        val raw = sendMultimodal(config, AiEchoPrompts.refreshQuoteSystem(), userText, base64Photos, maxTokens = 240)
        AiMemoryEchoParser.parseQuoteOnly(raw)
    }

    suspend fun replyFollowUp(
        config: AiEchoConfig,
        record: TransactionRecord,
        categoryName: String,
        userReply: String,
    ): Result<AiFollowUpResult> = runCatchingAi {
        validateConfig(config)
        val userText = buildString {
            append(AiEchoPrompts.buildRecordSummary(record, categoryName))
            if (record.aiEcho.title.isNotBlank()) append("当前明信片标题：").append(record.aiEcho.title).append('\n')
            if (record.aiEcho.followUpQuestion.isNotBlank()) append("之前的轻问：").append(record.aiEcho.followUpQuestion).append('\n')
            append("用户补充回答：").append(userReply.trim()).append('\n')
        }
        val raw = sendMultimodal(config, AiEchoPrompts.followUpSystem(), userText, emptyList(), maxTokens = 240)
        AiMemoryEchoParser.parseFollowUpClosing(raw)
    }

    suspend fun testConnection(config: AiEchoConfig): Result<Long> = runCatchingAi {
        validateConfig(config)
        val start = System.currentTimeMillis()
        sendMultimodal(config, "你是一个连通性检查助手。请只回复：OK", "ping", emptyList(), maxTokens = 32)
        (System.currentTimeMillis() - start).coerceAtLeast(1L)
    }

    suspend fun fetchModels(config: AiEchoConfig): Result<List<String>> = runCatchingAi {
        require(config.apiKey.isNotBlank()) { "请先填写 API Key" }
        require(config.hasSecureEndpoint && !config.keyUnavailable) { "请检查 HTTPS 接口地址和本机密钥" }
        val base = config.resolvedBaseUrl()
        val protocol = config.provider.protocol
        val (url, headers) = when (protocol) {
            AiApiProtocol.GEMINI_NATIVE -> {
                "$base/models?pageSize=100" to mapOf("x-goog-api-key" to config.apiKey.trim())
            }
            AiApiProtocol.OPENAI_COMPAT -> {
                val root = base.removeSuffix("/chat/completions").trimEnd('/')
                "$root/models" to mapOf("Authorization" to "Bearer ${config.apiKey.trim()}")
            }
        }
        val (code, body) = httpGet(url, headers)
        if (code !in 200..299) throw IOException(formatHttpError(code, body))
        AiMemoryEchoParser.parseModelList(protocol, body, config.resolvedModel())
    }

    private fun validateConfig(config: AiEchoConfig) {
        require(config.enabled) { "请先开启 AI 时光回响" }
        require(config.apiKey.isNotBlank()) { "请先填写 API Key" }
        require(config.hasSecureEndpoint && !config.keyUnavailable) { "请检查 HTTPS 接口地址和本机密钥" }
    }

    private suspend inline fun <T> runCatchingAi(crossinline block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun sendMultimodal(
        config: AiEchoConfig,
        systemPrompt: String,
        userText: String,
        base64Photos: List<String>,
        maxTokens: Int,
    ): String {
        val base = config.resolvedBaseUrl()
        val model = config.resolvedModel()
        val protocol = config.provider.protocol
        val (url, headers, payload) = when (protocol) {
            AiApiProtocol.GEMINI_NATIVE -> {
                val cleanModel = model.removePrefix("models/")
                val endpoint = "$base/models/$cleanModel:generateContent"
                val parts = JSONArray().apply {
                    put(JSONObject().put("text", userText))
                    base64Photos.take(3).forEach { b64 ->
                        put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                    }
                }
                val body = JSONObject().apply {
                    put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
                    put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                    put(
                        "generationConfig",
                        JSONObject().apply {
                            put("temperature", 0.9)
                            put("maxOutputTokens", maxTokens)
                            if (maxTokens >= 100) put("responseMimeType", "application/json")
                        },
                    )
                }
                Triple(endpoint, mapOf("x-goog-api-key" to config.apiKey.trim()), body.toString())
            }
            AiApiProtocol.OPENAI_COMPAT -> {
                val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
                val content = if (base64Photos.isEmpty()) {
                    userText
                } else {
                    JSONArray().apply {
                        put(JSONObject().put("type", "text").put("text", userText))
                        base64Photos.take(3).forEach { b64 ->
                            put(
                                JSONObject().put("type", "image_url").put(
                                    "image_url",
                                    JSONObject().put("url", "data:image/jpeg;base64,$b64"),
                                ),
                            )
                        }
                    }
                }
                val body = JSONObject().apply {
                    put("model", model)
                    put("temperature", 0.9)
                    put("max_tokens", maxTokens)
                    if (config.provider == AiEchoProvider.DEEPSEEK && !model.contains("reasoner", ignoreCase = true)) {
                        put("thinking", JSONObject().put("type", "disabled"))
                    }
                    put(
                        "messages",
                        JSONArray().apply {
                            put(JSONObject().put("role", "system").put("content", systemPrompt))
                            put(JSONObject().put("role", "user").put("content", content))
                        },
                    )
                }
                Triple(endpoint, mapOf("Authorization" to "Bearer ${config.apiKey.trim()}"), body.toString())
            }
        }
        val reply = httpPost(url, headers, payload)
        val httpReply = HttpReply(reply.first, reply.second)
        if (httpReply.code !in 200..299) throw IOException(formatHttpError(httpReply.code, httpReply.body))
        return AiMemoryEchoParser.extractModelText(protocol, httpReply.body)
    }

    private fun formatHttpError(code: Int, body: String): String {
        val hint = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message").orEmpty().ifBlank { obj.optString("message") }
        }.getOrDefault("").take(80)
        return when (code) {
            401, 403 -> "鉴权失败（$code），请检查 API Key 是否有效"
            404 -> "接口或模型不存在（404），请检查地址和模型名"
            429 -> "请求过于频繁或额度不足（429），稍后再试"
            else -> if (hint.isNotBlank()) "请求失败（$code）：$hint" else "请求失败（HTTP $code）"
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 12_000
        const val READ_TIMEOUT_MS = 30_000

        suspend fun defaultHttpPost(
            url: String,
            headers: Map<String, String>,
            body: String,
        ): Pair<Int, String> = withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                conn.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                code to text
            } finally {
                conn.disconnect()
            }
        }

        suspend fun defaultHttpGet(
            url: String,
            headers: Map<String, String>,
        ): Pair<Int, String> = withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                code to text
            } finally {
                conn.disconnect()
            }
        }
    }
}
