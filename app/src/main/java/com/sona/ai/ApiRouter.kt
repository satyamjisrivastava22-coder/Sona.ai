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
    const val KEY_CLAUDE = "claude_key"
    const val KEY_GROQ = "groq_key"
    const val KEY_OPENROUTER = "openrouter_key"
    const val KEY_ELEVENLABS = "elevenlabs_key"

    fun saveKeys(
        context: Context,
        gemini: String,
        claude: String,
        groq: String,
        openRouter: String,
        elevenLabs: String
    ) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_GEMINI, gemini.trim())
            .putString(KEY_CLAUDE, claude.trim())
            .putString(KEY_GROQ, groq.trim())
            .putString(KEY_OPENROUTER, openRouter.trim())
            .putString(KEY_ELEVENLABS, elevenLabs.trim())
            .apply()
    }

    fun getKey(context: Context, keyName: String): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(keyName, "") ?: ""
    }

    fun askBrain(
        context: Context,
        userMessage: String,
        agentSystemPrompt: String,
        recentMemories: List<String>
    ): Pair<String, String>? {
        val geminiKey = getKey(context, KEY_GEMINI)
        val claudeKey = getKey(context, KEY_CLAUDE)
        val groqKey = getKey(context, KEY_GROQ)
        val openRouterKey = getKey(context, KEY_OPENROUTER)

        val memoryContext = if (recentMemories.isNotEmpty()) {
            "Past memories:\n" + recentMemories.joinToString("\n") { "- $it" }
        } else {
            "No past memories yet."
        }

        val fullPrompt = "$agentSystemPrompt\n\n$memoryContext\n\nUser: $userMessage\nSona:"
        val errors = mutableListOf<String>()

        if (geminiKey.isNotEmpty()) {
            val res = callGeminiAuto(geminiKey, fullPrompt)
            if (res.first != null) return Pair(res.first!!, "Gemini (${res.second})")
            errors.add("Gemini: ${res.second}")
        }

        if (groqKey.isNotEmpty()) {
            val res = callGroqAuto(groqKey, "$agentSystemPrompt\n$memoryContext", userMessage)
            if (res.first != null) return Pair(res.first!!, "Groq (${res.second})")
            errors.add("Groq: ${res.second}")
        }

        if (openRouterKey.isNotEmpty()) {
            val res = callOpenRouterAuto(openRouterKey, "$agentSystemPrompt\n$memoryContext", userMessage)
            if (res.first != null) return Pair(res.first!!, "OpenRouter (${res.second})")
            errors.add("OpenRouter: ${res.second}")
        }

        if (claudeKey.isNotEmpty()) {
            val res = callClaudeAuto(claudeKey, "$agentSystemPrompt\n$memoryContext", userMessage)
            if (res.first != null) return Pair(res.first!!, "Claude (${res.second})")
            errors.add("Claude: ${res.second}")
        }

        if (errors.isNotEmpty()) {
            return Pair("API Error → ${errors.joinToString(" | ")}", "API Error")
        }

        return null
    }

    private fun callGeminiAuto(apiKey: String, prompt: String): Pair<String?, String?> {
        return try {
            val listUrl = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
            val listConn = (listUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("x-goog-api-key", apiKey)
            }

            if (listConn.responseCode !in 200..299) {
                val err = listConn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                return Pair(null, "List HTTP ${listConn.responseCode}: ${err.take(100)}")
            }

            val listResp = listConn.inputStream.bufferedReader().use { it.readText() }
            val modelsArr = JSONObject(listResp).optJSONArray("models")
                ?: return Pair(null, "No models list returned")

            val activeModels = mutableListOf<String>()
            for (i in 0 until modelsArr.length()) {
                val m = modelsArr.getJSONObject(i)
                val name = m.optString("name", "").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods")?.toString() ?: ""
                if (name.startsWith("gemini") &&
                    methods.contains("generateContent") &&
                    !name.contains("embedding") &&
                    !name.contains("imagen") &&
                    !name.contains("veo")
                ) {
                    activeModels.add(name)
                }
            }

            if (activeModels.isEmpty()) return Pair(null, "No active Gemini text model")

            val sorted = activeModels.sortedByDescending { it }
            var lastErr = "All Gemini models failed"

            for (model in sorted.take(6)) {
                try {
                    val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 9000
                        readTimeout = 15000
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
                        return Pair(text, model)
                    } else {
                        val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                        lastErr = "$model HTTP ${conn.responseCode}: ${err.take(90)}"
                    }
                } catch (e: Exception) {
                    lastErr = "$model: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun callGroqAuto(apiKey: String, systemPrompt: String, userMessage: String): Pair<String?, String?> {
        return try {
            val models = fetchOpenAiModelIds(
                "https://api.groq.com/openai/v1/models",
                apiKey
            ).filter {
                !it.contains("whisper") && !it.contains("tts") && !it.contains("guard") && !it.contains("embed")
            }

            if (models.isEmpty()) return Pair(null, "No active Groq chat models")

            var lastErr = "Groq failed"
            for (model in models.take(5)) {
                val res = callOpenAiCompatible(
                    endpoint = "https://api.groq.com/openai/v1/chat/completions",
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userMessage = userMessage
                )
                if (res.first != null) return res
                lastErr = res.second ?: "Error"
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun callOpenRouterAuto(apiKey: String, systemPrompt: String, userMessage: String): Pair<String?, String?> {
        return try {
            val freeModels = fetchOpenAiModelIds(
                "https://openrouter.ai/api/v1/models",
                apiKey
            ).filter { it.endsWith(":free") }

            if (freeModels.isEmpty()) return Pair(null, "No active OpenRouter free models")

            var lastErr = "OpenRouter failed"
            for (model in freeModels.take(5)) {
                val res = callOpenAiCompatible(
                    endpoint = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userMessage = userMessage
                )
                if (res.first != null) return res
                lastErr = res.second ?: "Error"
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun callClaudeAuto(apiKey: String, systemPrompt: String, userMessage: String): Pair<String?, String?> {
        return try {
            val listConn = (URL("https://api.anthropic.com/v1/models").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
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
            for (model in models.take(4)) {
                try {
                    val conn = (URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 9000
                        readTimeout = 15000
                        setRequestProperty("Content-Type", "application/json")
                        setRequestProperty("x-api-key", apiKey)
                        setRequestProperty("anthropic-version", "2023-06-01")
                        doOutput = true
                    }

                    val body = JSONObject().apply {
                        put("model", model)
                        put("max_tokens", 350)
                        put("system", systemPrompt)
                        put("messages", JSONArray().apply {
                            put(JSONObject().apply {
                                put("role", "user")
                                put("content", userMessage)
                            })
                        })
                    }

                    OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
                    if (conn.responseCode in 200..299) {
                        val resp = conn.inputStream.bufferedReader().use { it.readText() }
                        val text = JSONObject(resp)
                            .getJSONArray("content")
                            .getJSONObject(0)
                            .getString("text").trim()
                        return Pair(text, model)
                    } else {
                        val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                        lastErr = "$model HTTP ${conn.responseCode}: ${err.take(90)}"
                    }
                } catch (e: Exception) {
                    lastErr = e.message ?: e.javaClass.simpleName
                }
            }
            Pair(null, lastErr)
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun fetchOpenAiModelIds(endpoint: String, apiKey: String): List<String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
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
                connectTimeout = 9000
                readTimeout = 15000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $apiKey")
                doOutput = true
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userMessage)
                    })
                })
            }

            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode in 200..299) {
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val text = JSONObject(resp)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content").trim()
                Pair(text, model)
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                Pair(null, "$model HTTP ${conn.responseCode}: ${err.take(90)}")
            }
        } catch (e: Exception) {
            Pair(null, e.message ?: e.javaClass.simpleName)
        }
    }
}
