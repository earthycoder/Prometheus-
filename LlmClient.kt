package com.sagar.prometheus.ai

import com.sagar.prometheus.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Provider-independent client for any OpenAI-compatible /chat/completions endpoint
 * (Groq, Google Gemini's compatibility endpoint, OpenRouter, a local server, ...).
 * Base URL, model and key are user settings; nothing is hardcoded in the APK.
 */
object LlmClient {
    suspend fun chat(messages: List<Pair<String, String>>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val key = Prefs.apiKey
            require(key.isNotBlank()) { "NO_KEY" }
            val url = URL(Prefs.apiBase.trimEnd('/') + "/chat/completions")
            val arr = JSONArray()
            messages.forEach { arr.put(JSONObject().put("role", it.first).put("content", it.second)) }
            val body = JSONObject().put("model", Prefs.apiModel).put("temperature", 0.8).put("messages", arr)
            val c = url.openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Authorization", "Bearer $key")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) throw IOException("HTTP $code: ${txt.take(160)}")
            JSONObject(txt).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim()
        }
    }

    fun friendly(e: Throwable): String = when {
        e is IllegalArgumentException && e.message == "NO_KEY" ->
            "No AI key is set. Open Settings, pick a provider and paste your free API key."
        e is UnknownHostException -> "I can't reach the AI service. Check your internet connection."
        e is SocketTimeoutException -> "The AI service timed out. Try again in a moment."
        e.message?.startsWith("HTTP 401") == true || e.message?.startsWith("HTTP 403") == true ->
            "The AI provider rejected the API key. Check it in Settings."
        e.message?.startsWith("HTTP 429") == true ->
            "The AI provider's free usage limit was hit. Wait a bit or switch provider in Settings."
        e.message?.startsWith("HTTP 404") == true ->
            "The AI provider says that model or URL doesn't exist. Check the model name in Settings."
        else -> "The AI request failed: ${e.message ?: e.javaClass.simpleName}"
    }
}
