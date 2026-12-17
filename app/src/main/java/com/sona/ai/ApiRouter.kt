package com.sona.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object ApiRouter {

    private const val PREF_NAME = "sona_api_keys"
    private const val KEY_GEMINI = "gemini_key"
    private const val KEY_GROQ = "groq_key"
    private const val KEY_OPENROUTER = "openrouter_key"

    fun saveKeys(context: Context, gemini: String, groq: String, openRouter: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_GEMINI, gemini.trim())
            .putString(KEY_GROQ, groq.trim())
            .putString(KEY_OPENROUTER, openRouter.trim())
            .apply()
    }

    fun getKey(context: Context, keyName: String): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(keyName, "") ?: ""
    }

    /**
     * Online hone par Gemini -> Groq (Meta Llama) -> OpenRouter try karega.
     * Sab fail ya offline hone par null return karega, taaki app MemoryDb use kare.
     */
    fun askBrain(
        context: Context,
        userMessage: String,
        agentSystemPrompt: String,
        recentMemories: List<String>
    ): Pair<String, String>? {
        val geminiKey = getKey(context, KEY_GEMINI)
        val groqKey = getKey(context, KEY_GROQ)
        val openRouterKey = getKey(context, KEY_OPENROUTER)

        val memoryContext = if (recentMemories.isNotEmpty()) {
            "Past learned memories:\n" + recentMemories.joinToString("\n") { "- $it" }
        } else {
            "No past memories yet."
        }

        val fullPrompt = "$agentSystemPrompt\n\n$memoryContext\n\nUser: $userMessage\nSona:"

        // 1. Primary Brain: Gemini
        callGemini(geminiKey, fullPrompt)?.let { return Pair(it, "Gemini") }

        // 2. Fallback 1: Meta Llama via Groq
        callOpenAiCompatible(
            endpoint = "https://api.groq.com/openai/v1/chat/completions",
            apiKey = groqKey,
            model = "llama-3.3-70b-versatile",
            systemPrompt = "$agentSystemPrompt\n$memoryContext",
            userMessage = userMessage
        )?.let { return Pair(it, "Meta-Llama (Groq)") }

        // 3. Fallback 2: OpenRouter (Free open models)
        callOpenAiCompatible(
            endpoint = "https://openrouter.ai/api/v1/chat/completions",
            apiKey = openRouterKey,
            model = "meta-llama/llama-3.1-8b-instruct:free",
            systemPrompt = "$agentSystemPrompt\n$memoryContext",
            userMessage = userMessage
        )?.let { return Pair(it, "OpenRouter") }

        // Sab fail ya offline
        return null
    }

    private fun callGemini(apiKey: String, prompt: String): String? {
        if (apiKey.isEmpty()) return null
        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true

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
                val json = JSONObject(resp)
                json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text").trim()
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userMessage: String
    ): String? {
        if (apiKey.isEmpty()) return null
        return try {
            val url = URL(endpoint)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.doOutput = true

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
                val json = JSONObject(resp)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content").trim()
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
