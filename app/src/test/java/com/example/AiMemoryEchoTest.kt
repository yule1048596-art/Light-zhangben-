package com.example

import com.example.data.AiMemoryEchoParser
import com.example.data.AiMemoryEchoService
import com.example.data.TransactionRecord
import com.example.data.local.AiApiProtocol
import com.example.data.local.AiEchoConfig
import com.example.data.local.AiEchoProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiMemoryEchoTest {

    @Test
    fun `parser cleans fenced json, strips book marks, and normalizes unknown quote kinds`() {
        val raw = """
            ```json
            {
              "title": "《晚风里的烤红薯》",
              "reply": "冷风里捧着热乎乎的烤红薯，幸福感太具体啦。",
              "quote": "人间烟火气，最抚凡人心。",
              "quoteSource": "—— 汪曾祺",
              "quoteKind": "UNKNOWN_KIND",
              "followUpQuestion": "是在回家路上买的吗？"
            }
            ```
        """.trimIndent()
        val parsed = AiMemoryEchoParser.parseInitialEcho(raw)
        assertEquals("晚风里的烤红薯", parsed.title)
        assertEquals("汪曾祺", parsed.quoteSource)
        assertEquals("ESSAY", parsed.quoteKind)
        assertEquals("是在回家路上买的吗？", parsed.followUpQuestion)

        val meme = AiMemoryEchoParser.parseQuoteOnly(
            """{"quote":"花钱不是为了变穷，是为了确认自己还活着。","quoteSource":"","quoteKind":"meme"}""",
        )
        assertEquals("MEME", meme.quoteKind)
        assertEquals("", meme.quoteSource)

        val closing = AiMemoryEchoParser.parseFollowUpClosing(
            """{"closing":"下班路上这份甜太治愈了。","refinedTitle":"《下班路上的热红薯》"}""",
        )
        assertEquals("下班路上的热红薯", closing.refinedTitle)
    }

    @Test
    fun `config resolves defaults cleanly and service supports both Gemini and OpenAI protocols`() = runTest {
        val blank = AiEchoConfig(provider = AiEchoProvider.GEMINI, apiKey = "", baseUrl = "  ", model = " ")
        assertFalse(blank.isConfigured)
        assertEquals(AiEchoProvider.GEMINI.defaultBaseUrl, blank.resolvedBaseUrl())
        assertEquals(AiEchoProvider.GEMINI.defaultModel, blank.resolvedModel())

        var capturedUrl = ""
        var capturedHeader = ""
        val geminiService = AiMemoryEchoService(httpPost = { url, headers, _ ->
            capturedUrl = url
            capturedHeader = headers["x-goog-api-key"].orEmpty()
            200 to """{"candidates":[{"content":{"parts":[{"text":"{\"title\":\"晴天冰美式\",\"reply\":\"清爽醒脑的一杯。\",\"quote\":\"今天又是充满干劲的一天\",\"quoteSource\":\"\",\"quoteKind\":\"MEME\",\"followUpQuestion\":\"\"}"}]}}]}"""
        })
        val geminiRes = geminiService.generateInitialEcho(
            config = blank.copy(apiKey = "gem-key"),
            record = TransactionRecord(id = "t1", memoryNote = "早起咖啡"),
            categoryName = "餐饮美食",
            base64Photos = listOf("AAAA"),
        ).getOrThrow()
        assertTrue(capturedUrl.endsWith("/models/gemini-2.5-flash:generateContent"))
        assertEquals("gem-key", capturedHeader)
        assertEquals("晴天冰美式", geminiRes.title)
        assertEquals("MEME", geminiRes.quoteKind)

        var openAiUrl = ""
        var auth = ""
        val openAiService = AiMemoryEchoService(httpPost = { url, headers, _ ->
            openAiUrl = url
            auth = headers["Authorization"].orEmpty()
            200 to """{"choices":[{"message":{"content":"{\"quote\":\"生活明朗，万物可爱。\",\"quoteSource\":\"\",\"quoteKind\":\"ESSAY\"}"}}]}"""
        })
        val doubao = AiEchoConfig(
            provider = AiEchoProvider.DOUBAO,
            apiKey = "rk-test",
            baseUrl = "https://ark.cn-beijing.volces.com/api/v3/",
        )
        assertEquals(AiApiProtocol.OPENAI_COMPAT, doubao.provider.protocol)
        val qRes = openAiService.refreshQuote(doubao, TransactionRecord(id = "t1"), "餐饮美食", emptyList(), "旧").getOrThrow()
        assertEquals("https://ark.cn-beijing.volces.com/api/v3/chat/completions", openAiUrl)
        assertEquals("Bearer rk-test", auth)
        assertEquals("生活明朗，万物可爱。", qRes.quote)
    }

    @Test
    fun `deepseek preset defaults to vision flash model and disables thinking unless reasoner`() = runTest {
        assertEquals(AiEchoProvider.DEEPSEEK, AiEchoProvider.fromRaw("DEEPSEEK"))
        val deepseek = AiEchoConfig(provider = AiEchoProvider.DEEPSEEK, apiKey = "sk-ds-test")
        assertEquals("https://api.deepseek.com", deepseek.resolvedBaseUrl())
        assertEquals("deepseek-flash", deepseek.resolvedModel())
        assertTrue(deepseek.hasSecureEndpoint)

        val payloads = mutableListOf<Pair<String, org.json.JSONObject>>()
        val service = AiMemoryEchoService(httpPost = { url, _, body ->
            payloads.add(url to org.json.JSONObject(body))
            200 to """{"choices":[{"message":{"content":"{\"title\":\"雨夜热面\",\"reply\":\"暖胃又治愈。\",\"quote\":\"万物静观皆自得\",\"quoteSource\":\"\",\"quoteKind\":\"ESSAY\",\"followUpQuestion\":\"\"}"}}]}"""
        })

        val res = service.generateInitialEcho(
            config = deepseek,
            record = TransactionRecord(id = "d1", memoryNote = "加班后一碗热面"),
            categoryName = "餐饮美食",
            base64Photos = listOf("AAAA"),
        ).getOrThrow()
        assertEquals("雨夜热面", res.title)
        assertEquals("https://api.deepseek.com/chat/completions", payloads[0].first)
        assertEquals("disabled", payloads[0].second.getJSONObject("thinking").getString("type"))
        val userContent = payloads[0].second.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals("image_url", userContent.getJSONObject(1).getString("type"))

        service.generateInitialEcho(
            config = deepseek.copy(model = "deepseek-reasoner"),
            record = TransactionRecord(id = "d2", memoryNote = "测试"),
            categoryName = "餐饮美食",
            base64Photos = emptyList(),
        ).getOrThrow()
        assertFalse(payloads[1].second.has("thinking"))
    }

    @Test
    fun `fetchModels normalizes OpenAI and Gemini responses filters non-chat models and formats errors`() = runTest {
        var capturedOpenAiUrl = ""
        var capturedOpenAiAuth = ""
        val openAiService = AiMemoryEchoService(
            httpGet = { url, headers ->
                capturedOpenAiUrl = url
                capturedOpenAiAuth = headers["Authorization"].orEmpty()
                200 to """{"data":[
                    {"id":"text-embedding-3-small"},
                    {"id":"whisper-1"},
                    {"id":"tts-1"},
                    {"id":"deepseek-v4-pro"},
                    {"id":"deepseek-flash"}
                ]}"""
            },
        )
        val deepseek = AiEchoConfig(
            provider = AiEchoProvider.DEEPSEEK,
            apiKey = "sk-ds",
            baseUrl = "https://api.deepseek.com/chat/completions",
        )
        val openAiModels = openAiService.fetchModels(deepseek).getOrThrow()
        assertEquals("https://api.deepseek.com/models", capturedOpenAiUrl)
        assertEquals("Bearer sk-ds", capturedOpenAiAuth)
        assertEquals(listOf("deepseek-flash", "deepseek-v4-pro"), openAiModels)

        var capturedGeminiUrl = ""
        var capturedGeminiKey = ""
        val geminiService = AiMemoryEchoService(
            httpGet = { url, headers ->
                capturedGeminiUrl = url
                capturedGeminiKey = headers["x-goog-api-key"].orEmpty()
                200 to """{"models":[
                    {"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]},
                    {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},
                    {"name":"models/gemini-2.5-pro","supportedGenerationMethods":["generateContent"]},
                    {"name":"models/gemini-2.5-flash-preview-tts","supportedGenerationMethods":["generateContent"]}
                ]}"""
            },
        )
        val gemini = AiEchoConfig(provider = AiEchoProvider.GEMINI, apiKey = "gem-key")
        val geminiModels = geminiService.fetchModels(gemini).getOrThrow()
        assertEquals("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100", capturedGeminiUrl)
        assertEquals("gem-key", capturedGeminiKey)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), geminiModels)

        val err401 = AiMemoryEchoService(httpGet = { _, _ -> 401 to "{}" }).fetchModels(deepseek)
        assertTrue(err401.exceptionOrNull()?.message?.contains("401") == true)
        val err404 = AiMemoryEchoService(httpGet = { _, _ -> 404 to "{}" }).fetchModels(deepseek)
        assertTrue(err404.exceptionOrNull()?.message?.contains("404") == true)
    }
}
