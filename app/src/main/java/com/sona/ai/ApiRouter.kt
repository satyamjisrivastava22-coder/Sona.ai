package com.sona.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ApiRouter {

    private const val PREF_NAME = "sona_api_keys"
    const val KEY_GEMINI = "gemini_key"
    const val KEY_OPENAI = "openai_key"
    const val KEY_CLAUDE = "claude_key"
    const val KEY_GROQ = "groq_key"
    const val KEY_GROK = "grok_key"
    const val KEY_OPENROUTER = "openrouter_key"
    const val KEY_ELEVENLABS = "elevenlabs_key"

    private const val CACHE_GEMINI = "cached_gemini_v4"
    private const val CACHE_GROQ = "cached_groq_v4"
    private const val CACHE_GROK = "cached_grok_v4"
    private const val CACHE_OR = "cached_or_v4"

    fun saveKeys(
        context: Context,
        gemini: String,
        claude: String,
        groq: String,
        openRouter: String,
        elevenLabs: String,
        openAi: String = "",
        grok: String = ""
    ) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_GEMINI, gemini.trim())
            .putString(KEY_OPENAI, openAi.trim())
            .putString(KEY_CLAUDE, claude.trim())
            .putString(KEY_GROQ, groq.trim())
            .putString(KEY_GROK, grok.trim())
            .putString(KEY_OPENROUTER, openRouter.trim())
            .putString(KEY_ELEVENLABS, elevenLabs.trim())
            .remove(CACHE_GEMINI)
            .remove(CACHE_GROQ)
            .remove(CACHE_GROK)
            .remove(CACHE_OR)
            .apply()
    }

    fun getKey(context: Context, keyName: String): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(keyName, "") ?: ""
    }

    private fun getCached(context: Context, key: String): String {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(key, "") ?: ""
    }

    private fun setCached(context: Context, key: String, value: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(key, value).apply()
    }

    fun askBrain(
        context: Context,
        userMessage: String,
        agentSystemPrompt: String,
        recentMemories: List<String>
    ): Pair<String, String>? {
        val allKeys = listOf(
            getKey(context, KEY_GEMINI),
            getKey(context, KEY_OPENAI),
            getKey(context, KEY_GROQ),
            getKey(context, KEY_GROK),
            getKey(context, KEY_OPENROUTER),
            getKey(context, KEY_CLAUDE)
        ).filter { it.isNotBlank() }.distinct()

        if (allKeys.isEmpty()) return null

        val memoryContext = if (recentMemories.isNotEmpty()) {
            "Past memories:\n" + recentMemories.take(6).joinToString("\n") { "- $it" }
        } else {
            ""
        }

        val sysPrompt = "$agentSystemPrompt\n$memoryContext".trim()
        val fullPrompt = "$sysPrompt\n\nUser: $userMessage\nSona:"
        val errors = mutableListOf<String>()

        for (key in allKeys) {
            val res: Pair<String?, String?> = when {
                // Gemini (AQ. ya AIza)
                key.startsWith("AQ.") || key.startsWith("AIza") -> {
                    val r = callGeminiAuto(context, key, fullPrompt)
                    if (r.first != null) return Pair(r.first!!, "Gemini (${r.second})")
                    Pair(null, "Gemini: ${r.second}")
                }
                // Groq (gsk_)
                key.startsWith("gsk_") -> {
                    val r = callOpenAiAuto(context, "https://api.groq.com/openai/v1", key, CACHE_GROQ, sysPrompt, userMessage)
                    if (r.first != null) return Pair(r.first!!, "Groq (${r.second})")
                    Pair(null, "Groq: ${r.second}")
                }
                // Grok / xAI (xai-)
                key.startsWith("xai-") -> {
                    val r = callOpenAiAuto(context, "https://api.x.ai/v1", key, CACHE_GROK, sysPrompt, userMessage)
                    if (r.first != null) return Pair(r.first!!, "Grok (${r.second})")
                    Pair(null, "Grok: ${r.second}")
                }
                // OpenRouter (sk-or-)
                key.startsWith("sk-or-") -> {
                    val r = callOpenRouterAuto(context, key, sysPrompt, userMessage)
                    if (r.first != null) return Pair(r.first!!, "OpenRouter (${r.second})")
                    Pair(null, "OpenRouter: ${r.second}")
                }
                // Claude (sk-ant-)
                key.startsWith("sk-ant-") -> {
                    val r = callClaudeAuto(key, sysPrompt, userMessage)
                    if (r.first != null) return Pair(r.first!!, "Claude (${r.second})")
                    Pair(null, "Claude: ${r.second}")
                }
                // OpenAI / ChatGPT (sk- ya sk-proj-)
                key.startsWith("sk-") -> {
                    val r = callOpenAiAuto(context, "https://api.openai.com/v1", key, "cached_openai_v4", sysPrompt, userMessage)
                    if (r.first != null) return Pair(r.first!!, "ChatGPT (${r.second})")
                    Pair(null, "OpenAI: ${r.second}")
                }
                else -> Pair(null, "Unknown key format")
            }
            if (res.second != null) errors.add(res.second!!)
        }

        return Pair("API Error → ${errors.joinToString(" | ")}", "API Error")
    }

    private fun isChatGeminiModel(name: String): Boolean {
        val lower = name.lowercase()
        val blocked = listOf(
            "transcribe", "audio", "tts", "live", "embedding",
            "imagen", "veo", "aqa", "thinking", "vision-only", "whisper"
        )
        return lower.startsWith("gemini") && blocked.none { lower.contains(it) }
    }

    private fun callGeminiAuto(context: Context, apiKey: String, prompt: String): Pair<String?, String?> {
        return try {
            val cached = getCached(context, CACHE_GEMINI)
            if (cached.isNotEmpty() && isChatGeminiModel(cached)) {
                val quick = postGemini(apiKey, cached, prompt)
                if (quick.first != null) return quick
            }

            val listConn = (URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("x-goog-api-key", apiKey)
            }
            if (listConn.responseCode !in 200..299) {
                return Pair(null, "List HTTP ${listConn.responseCode}")
            }

            val listResp = listConn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(listResp).optJSONArray("models") ?: return Pair(null, "No models list")

            val active = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val name = m.optString("name", "").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods")?.toString() ?: ""
                if (methods.contains("generateContent") && isChatGeminiModel(name)) {
                    active.add(name)
                }
            }
            if (active.isEmpty()) return Pair(null, "No chat Gemini model found")

            // Auto aur latest models ko sabse pehle rakho (zero flash hardcoding)
            val sorted = active.sortedWith(
                compareByDescending<String> { it.lowercase().contains("auto") }
                    .thenByDescending { it.lowercase().contains("latest") }
                    .thenByDescending { it }
            )

            var lastErr = "All Gemini models failed"
            for (model in sorted.take(4)) {
                val r = postGemini(apiKey, model, prompt)
                if (r.first != null) {
                    setCached(context, CACHE_GEMINI, model)
                    return r
                }
                lastErr = r.second ?: "Error"
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: "Timeout")
        }
    }

    private fun postGemini(apiKey: String, model: String, prompt: String): Pair<String?, String?> {
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 10000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
                doOutput = true
            }
            val body = JSONObject().apply {
                put("contents", JSONArray().apply {
                    put(JSONObject().apply {
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", prompt) })
                        })
                    })
                })
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode in 200..299) {
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val text = JSONObject(resp)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text").trim()
                Pair(text, model)
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                Pair(null, "$model HTTP ${conn.responseCode}: ${err.take(80)}")
            }
        } catch (e: Exception) {
            Pair(null, "$model: ${e.message ?: "Timeout"}")
        }
    }

    private fun callOpenAiAuto(
        context: Context,
        baseUrl: String,
        apiKey: String,
        cacheKey: String,
        systemPrompt: String,
        userMessage: String
    ): Pair<String?, String?> {
        return try {
            val chatUrl = "$baseUrl/chat/completions"
            val cached = getCached(context, cacheKey)
            if (cached.isNotEmpty()) {
                val quick = callOpenAiCompatible(chatUrl, apiKey, cached, systemPrompt, userMessage)
                if (quick.first != null) return quick
            }

            val models = fetchModelIds("$baseUrl/models", apiKey).filter {
                val l = it.lowercase()
                !l.contains("whisper") && !l.contains("tts") && !l.contains("embed") &&
                    !l.contains("guard") && !l.contains("transcribe") && !l.contains("dall-e")
            }
            if (models.isEmpty()) return Pair(null, "No active chat models")

            var lastErr = "Failed"
            for (m in models.take(3)) {
                val r = callOpenAiCompatible(chatUrl, apiKey, m, systemPrompt, userMessage)
                if (r.first != null) {
                    setCached(context, cacheKey, m)
                    return r
                }
                lastErr = r.second ?: "Error"
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: "Timeout")
        }
    }

    private fun callOpenRouterAuto(context: Context, apiKey: String, systemPrompt: String, userMessage: String): Pair<String?, String?> {
        return try {
            val chatUrl = "https://openrouter.ai/api/v1/chat/completions"
            val cached = getCached(context, CACHE_OR)
            if (cached.isNotEmpty()) {
                val quick = callOpenAiCompatible(chatUrl, apiKey, cached, systemPrompt, userMessage)
                if (quick.first != null) return quick
            }

            val free = fetchModelIds("https://openrouter.ai/api/v1/models", apiKey).filter { it.endsWith(":free") }
            if (free.isEmpty()) return Pair(null, "No free models")

            var lastErr = "Failed"
            for (m in free.take(3)) {
                val r = callOpenAiCompatible(chatUrl, apiKey, m, systemPrompt, userMessage)
                if (r.first != null) {
                    setCached(context, CACHE_OR, m)
                    return r
                }
                lastErr = r.second ?: "Error"
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: "Timeout")
        }
    }

    private fun callClaudeAuto(apiKey: String, systemPrompt: String, userMessage: String): Pair<String?, String?> {
        return try {
            val listConn = (URL("https://api.anthropic.com/v1/models").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("x-api-key", apiKey)
                setRequestProperty("anthropic-version", "2023-06-01")
            }

            val models = mutableListOf<String>()
            if (listConn.responseCode in 200..299) {
                val resp = listConn.inputStream.bufferedReader().use { it.readText() }
                val data = JSONObject(resp).optJSONArray("data")
                if (data != null) {
                    for (i in 0 until data.length()) {
                        val id = data.getJSONObject(i).optString("id", "")
                        if (id.isNotEmpty()) models.add(id)
                    }
                }
            }
            if (models.isEmpty()) return Pair(null, "No active Claude models")

            var lastErr = "Claude failed"
            for (model in models.take(3)) {
                try {
                    val conn = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 6000
                        readTimeout = 10000
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-api-key", apiKey)
                        setRequestProperty("anthropic-version", "2023-06-01")
                        doOutput = true
                    }
                    val body = JSONObject().apply {
                        put("model", model)
                        put("max_tokens", 300)
                        put("system", systemPrompt)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply { put("role", "user"); put("content", userMessage) })
                        })
                    }
                    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
                    if (conn.responseCode in 200..299) {
                        val resp = conn.inputStream.bufferedReader().use { it.readText() }
                        val text = JSONObject(resp).getJSONArray("content").getJSONObject(0).getString("text").trim()
                        return Pair(text, model)
                    } else {
                        lastErr = "$model HTTP ${conn.responseCode}"
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: "Timeout"
                }
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: "Timeout")
        }
    }

    private fun fetchModelIds(endpoint: String, apiKey: String): List<String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 6000
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        if (conn.responseCode !in 200..299) return emptyList()
        val resp = conn.inputStream.bufferedReader().use { it.readText() }
        val data = JSONObject(resp).optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until data.length()) {
            val id = data.getJSONObject(i).optString("id", "")
            if (id.isNotEmpty()) list.add(id)
        }
        return list
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String
    ): Pair<String?, String?> {
        return try {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 10000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
                doOutput = true
            }
            val body = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply { put("role", "system"); put("content", systemPrompt) })
                    put(JSONObject().apply { put("role", "user"); put("content", userMessage) })
                })
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode in 200..299) {
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val text = JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
                Pair(text, model)
            } else {
                Pair(null, "$model HTTP ${conn.responseCode}")
            }
        } catch (e: Exception) {
            Pair(null, e.message ?: "Timeout")
        }
    }
}
