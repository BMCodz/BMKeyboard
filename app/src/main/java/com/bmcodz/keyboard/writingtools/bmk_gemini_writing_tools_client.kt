/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.writingtools

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Production Google Gemini API Client for Apple Intelligence Writing Tools.
 * Uses lightweight, battery-efficient HTTP requests to Google's fast Flash-Lite model.
 */
class GeminiWritingToolsClient(private val context: Context) {

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-lite-latest"
        /** Overridable for tests. */
        @Volatile var baseUrl = "https://generativelanguage.googleapis.com"
        val FALLBACK_MODELS = listOf("gemini-flash-lite-latest", "gemini-flash-latest", "gemini-2.5-flash-lite", "gemini-2.5-flash")
    }

    private val tag = "GeminiWritingTools"
    /** Tests run without Android's connectivity service. */
    var skipNetworkCheck = false

    /** The request in flight, so closing the sheet stops it instead of waiting it out. */
    @Volatile private var live: java.net.HttpURLConnection? = null

    /**
     * Aborts the request in flight (the sheet closed, Back tapped). Safe from any thread:
     * a blocking read cannot be cancelled from the coroutine, so the socket is dropped here.
     */
    fun cancel() {
        val c = live
        live = null
        try { c?.disconnect() } catch (_: Throwable) {}
    }

    /** True when another try could work: rate limit, server trouble, a timeout. */
    private fun isTransient(e: Throwable): Boolean {
        val m = (e.message ?: "").lowercase()
        val code = Regex("\\b(4\\d\\d|5\\d\\d)\\b").find(m)?.value?.toIntOrNull()
        return code == 429 || (code != null && code >= 500) || "overloaded" in m || "unavailable" in m ||
            "timed out" in m || "timeout" in m || e is java.net.SocketTimeoutException
    }

    /** Long text takes longer to rewrite; a flat 20 s cut big selections off. */
    private fun readTimeoutFor(prompt: String): Int =
        (20_000 + (prompt.length / 200) * 1_000).coerceAtMost(60_000)

    class NoInternetException(message: String = "No internet connection. Please connect to the internet.") : Exception(message)
    class MissingApiKeyException(message: String = "Please set up your Google Gemini API Key first.") : Exception(message)

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                   caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } else {
            @Suppress("DEPRECATION")
            val netInfo = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            return netInfo != null && netInfo.isConnected
        }
    }

    suspend fun executeTask(
        apiKey: String,
        model: String,
        task: WritingToolsTask,
        text: String,
        instruction: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(MissingApiKeyException())
        }

        if (!skipNetworkCheck && !isNetworkAvailable()) {
            return@withContext Result.failure(NoInternetException())
        }

        val prompt = buildPrompt(task, text, instruction)
        try {
        // Google retires dated model names regularly; the "-latest" aliases keep working.
        val models = (listOf(model) + FALLBACK_MODELS).filter { it.isNotBlank() }.distinct()
        var last: Exception? = null
        for (m in models) {
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    return@withContext Result.success(cleanResponse(callGeminiApi(apiKey, m, prompt), text))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    last = e
                    // A busy or overloaded service is worth one more try; a rejected key is not.
                    if (!isTransient(e)) break
                    if (attempt < 2) kotlinx.coroutines.delay(600L * attempt)
                }
            }
            // Move on to the next model only when this one is gone or unavailable.
            val why = (last?.message ?: "").lowercase()
            if (!("404" in why || "not found" in why || "overloaded" in why || "unavailable" in why)) break
        }
        // The kind only: a server body can echo the user's own text.
        Log.e(tag, "Gemini API call failed: " + (last?.let { AiErrors.kind(it).name } ?: "OTHER"))
        Result.failure(last ?: RuntimeException("Gemini request failed"))
        } catch (e: Throwable) {
            // Anything unexpected (bad JSON, odd network errors) is still a clean failure.
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * Your own AI service (Settings › AI Service): any OpenAI-compatible chat endpoint,
     * e.g. https://api.openai.com/v1, OpenRouter, Groq, or a local LM Studio / Ollama
     * server (http://192.168.1.20:11434/v1). The key is optional for local servers.
     */
    suspend fun executeCustom(
        baseUrl: String,
        apiKey: String,
        model: String,
        task: WritingToolsTask,
        text: String,
        instruction: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || model.isBlank()) return@withContext Result.failure(MissingApiKeyException("Set the server address and model in Keyboard Settings › AI Service."))
        try {
            Result.success(cleanResponse(callOpenAiCompatible(baseUrl, apiKey, model, buildPrompt(task, text, instruction)), text))
        } catch (e: java.net.ConnectException) {
            Result.failure(NoInternetException("Couldn't reach $baseUrl. Check the address and that the server is running."))
        } catch (e: java.net.UnknownHostException) {
            Result.failure(NoInternetException("Couldn't reach $baseUrl. Check the address and your connection."))
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * Models this key can use right now, straight from the provider (so retired ones never show):
     * Gemini's ListModels, or GET /models on any OpenAI-compatible server (OpenAI, Groq,
     * OpenRouter, Mistral, Ollama, LM Studio …). Best first.
     */
    suspend fun listModels(provider: String, apiKey: String, baseUrl: String = ""): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val out = if (provider == "gemini") {
                if (apiKey.isBlank()) return@withContext Result.failure(MissingApiKeyException())
                val names = ArrayList<String>()
                var page: String? = null
                do {
                    val q = "$baseUrl".ifBlank { Companion.baseUrl } + "/v1beta/models?pageSize=200" +
                        (page?.let { "&pageToken=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
                    // The key travels in a header, never in the address (v7.6).
                    val o = JSONObject(httpGet(q, apiKey, gemini = true))
                    val arr = o.optJSONArray("models") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val m = arr.getJSONObject(i)
                        val methods = m.optJSONArray("supportedGenerationMethods")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
                        val name = m.optString("name").removePrefix("models/")
                        // Text models only (no embeddings, image, audio-only or TTS models).
                        if ("generateContent" in methods && name.startsWith("gemini") &&
                            listOf("embedding", "image", "tts", "audio", "live", "vision").none { name.contains(it) }) names += name
                    }
                    page = o.optString("nextPageToken").takeIf { it.isNotBlank() }
                } while (page != null)
                names.distinct().sortedWith(compareBy<String>({ !it.contains("flash") }, { it.contains("preview") || it.contains("exp") }, { !it.endsWith("latest") }).thenByDescending { it })
            } else {
                if (baseUrl.isBlank()) return@withContext Result.failure(MissingApiKeyException("Set the server address first."))
                val o = JSONObject(httpGet(baseUrl.trimEnd('/') + "/models", apiKey.takeIf { it.isNotBlank() }))
                val arr = o.optJSONArray("data") ?: o.optJSONArray("models") ?: JSONArray()
                val ids = (0 until arr.length()).mapNotNull { i ->
                    val m = arr.optJSONObject(i) ?: return@mapNotNull null
                    m.optString("id").ifBlank { m.optString("name") }.takeIf { it.isNotBlank() }
                }
                // Skip models that can't chat (embeddings, speech, images, moderation).
                ids.filter { id -> listOf("embed", "whisper", "tts", "dall-e", "moderation", "transcribe", "image", "audio", "realtime", "guard")
                    .none { id.contains(it, ignoreCase = true) } }
                    .distinct()
                    .sortedWith(compareBy<String> { !it.endsWith(":free") }.thenBy { it.lowercase() })
            }
            if (out.isEmpty()) Result.failure(Exception("The service didn't list any models."))
            else Result.success(out)
        } catch (e: java.net.UnknownHostException) {
            Result.failure(NoInternetException())
        } catch (e: java.io.IOException) {
            Result.failure(NoInternetException("Couldn't reach {0}. Check the address and your connection.".replace("{0}", baseUrl.ifBlank { "Google" })))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun httpGet(url: String, apiKey: String?, gemini: Boolean = false): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            apiKey?.let {
                // Gemini takes its key in its own header and nowhere else. Sending the same key as
                // "Authorization: Bearer" makes Google read it as an OAuth token and answer 401,
                // even when the key is perfectly valid.
                if (gemini) setRequestProperty("x-goog-api-key", it)
                else setRequestProperty("Authorization", "Bearer $it")
            }
        }
        live = conn
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                if (code == 401 || code == 403) {
                    val why = try { JSONObject(body).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
                    throw Exception("The key was rejected (HTTP $code)." + (why?.takeIf { it.isNotBlank() }?.let { " " + it.take(120) } ?: ""))
                }
                throw Exception("The AI service answered {0}: {1}".replace("{0}", code.toString()).replace("{1}", body.take(160)))
            }
            return body
        } finally {
            if (live === conn) live = null
            conn.disconnect()
        }
    }

    private fun callOpenAiCompatible(baseUrl: String, apiKey: String, model: String, prompt: String): String {
        val conn = (URL(baseUrl.trimEnd('/') + "/chat/completions").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            // A key over plain http is readable by anyone on that network. Local servers need no
            // key, so refuse instead of sending it (v7.6).
            if (apiKey.isNotBlank() && baseUrl.startsWith("http://"))
                throw Exception("This address is not encrypted (http://). Remove the key, or use https.")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 12000
            readTimeout = 60000 // local models can be slow
            doInput = true
            doOutput = true
        }
        live = conn
        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.3)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        }
        OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body.toString()); it.flush() }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val response = stream?.let { BufferedReader(InputStreamReader(it, "UTF-8")).use { r -> r.readText() } }.orEmpty()
        if (live === conn) live = null
        if (code !in 200..299) {
            val msg = try { JSONObject(response).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
            throw Exception("The AI service answered $code: ${msg?.takeIf { it.isNotBlank() } ?: response.take(160)}")
        }
        val content = JSONObject(response).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")
        if (content.isNullOrBlank()) throw Exception("The AI service sent an empty answer.")
        return content
    }

    private fun callGeminiApi(apiKey: String, model: String, prompt: String): String {
        val endpoint = "$baseUrl/v1beta/models/$model:generateContent"
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            // Key in a header, not the URL (keeps it out of proxy / server logs).
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connectTimeout = 12000
            readTimeout = readTimeoutFor(prompt)
            doInput = true
            doOutput = true
        }
        live = conn

        val requestJson = JSONObject().apply {
            val contentsArray = JSONArray()
            val contentObj = JSONObject().apply {
                val partsArray = JSONArray()
                partsArray.put(JSONObject().apply { put("text", prompt) })
                put("parts", partsArray)
            }
            contentsArray.put(contentObj)
            put("contents", contentsArray)

            val genConfig = JSONObject().apply {
                put("temperature", 0.3)
                put("maxOutputTokens", 2048)
            }
            put("generationConfig", genConfig)
        }

        OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
            writer.write(requestJson.toString())
            writer.flush()
        }

        val responseCode = conn.responseCode
        if (live === conn) live = null
        if (responseCode == HttpURLConnection.HTTP_OK) {
            val responseText = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val root = JSONObject(responseText)
            val candidates = root.optJSONArray("candidates")
            if (candidates != null && candidates.length() > 0) {
                val firstCandidate = candidates.getJSONObject(0)
                val content = firstCandidate.optJSONObject("content")
                val parts = content?.optJSONArray("parts")
                if (parts != null && parts.length() > 0) {
                    return parts.getJSONObject(0).optString("text", "")
                }
            }
            return ""
        } else {
            val errorBody = try {
                BufferedReader(InputStreamReader(conn.errorStream ?: conn.inputStream, "UTF-8")).use { it.readText() }
            } catch (_: Exception) { "" }

            val errorMsg = when {
                errorBody.contains("API_KEY_INVALID") || responseCode == 401 || responseCode == 403 -> "Invalid Gemini API Key (HTTP $responseCode). Please verify your key."
                responseCode == 429 || errorBody.contains("RESOURCE_EXHAUSTED") -> "Gemini rate limit exceeded. Please wait a moment."
                responseCode == 404 -> "Model $model not found (HTTP 404)."
                else -> "Gemini request failed (HTTP $responseCode): $errorBody"
            }
            throw RuntimeException(errorMsg)
        }
    }

    private fun buildPrompt(task: WritingToolsTask, text: String, instruction: String): String {
        return when (task) {
            WritingToolsTask.PROOFREAD ->
                "You are a careful proofreader. Fix spelling, grammar, punctuation, capitalisation and word-choice mistakes " +
                    "(its/it's, your/you're, their/there/they're, then/than, a/an, verb forms, agreement) in the text below. " +
                    "Change only what is wrong: keep the author's words, tone, slang, emoji, names, links, line breaks and formatting. " +
                    "Don't rephrase sentences that are already correct. If nothing is wrong, return the text unchanged. " +
                    "Return ONLY the corrected text, with no introduction, notes or quotes:\n\n$text"

            WritingToolsTask.REWRITE ->
                "You are Apple Intelligence Writing Tools. Rewrite the following text to improve clarity, flow, and natural phrasing while keeping the core message intact. Return ONLY the rewritten text with no preamble or quotes:\n\n$text"

            WritingToolsTask.FRIENDLY ->
                "You are Apple Intelligence Writing Tools. Rewrite the following text in a warm, friendly, polite, and approachable tone. Return ONLY the rewritten text with no preamble or quotes:\n\n$text"

            WritingToolsTask.PROFESSIONAL ->
                "You are Apple Intelligence Writing Tools. Rewrite the following text in a polished, professional, and business-appropriate tone. Return ONLY the rewritten text with no preamble or quotes:\n\n$text"

            WritingToolsTask.CONCISE ->
                "You are Apple Intelligence Writing Tools. Rewrite the following text to be concise, direct, and succinct, removing filler words while keeping all important information. Return ONLY the rewritten text with no preamble or quotes:\n\n$text"

            WritingToolsTask.SUMMARY ->
                "You are Apple Intelligence Writing Tools. Provide a concise, clear summary of the following text. Return ONLY the summary:\n\n$text"

            WritingToolsTask.KEY_POINTS ->
                "You are Apple Intelligence Writing Tools. Extract the key takeaways and main points from the following text as bullet points (using •). Return ONLY the bullet points:\n\n$text"

            WritingToolsTask.LIST ->
                "You are Apple Intelligence Writing Tools. Format the following text into a clean, well-structured bulleted or numbered list. Return ONLY the list:\n\n$text"

            WritingToolsTask.TABLE ->
                "You are Apple Intelligence Writing Tools. Format the data and information in the following text into a clean markdown table. Return ONLY the table:\n\n$text"

            WritingToolsTask.COMPOSE ->
                "You are Apple Intelligence Writing Tools. Compose a well-written draft based on the following request: $instruction\n\nContext text:\n$text\n\nReturn ONLY the composed text:"

            WritingToolsTask.CUSTOM ->
                "You are Apple Intelligence Writing Tools. Apply the following change to the text:\nChange instruction: $instruction\n\nOriginal text:\n$text\n\nReturn ONLY the modified text with no preamble or quotes:"
        }
    }

    private fun cleanResponse(response: String, source: String = ""): String {
        var cleaned = response.trim()
        // A fenced block that is the whole answer, with or without a language tag.
        Regex("^```[a-zA-Z]*\\s*\\n([\\s\\S]*?)\\n?```$").find(cleaned)?.let { cleaned = it.groupValues[1].trim() }
        // "Here is the rewritten text:" and the like. Only the colon form, and never when the
        // user's own text starts the same way ("Here is my number: ..." stays as it is).
        val own = source.trimStart()
        if (!own.startsWith("here", true) && !own.startsWith("this is", true))
            cleaned = Regex("^(here('s| is| are)|this is)[^:\\n]{0,60}:\\s*", RegexOption.IGNORE_CASE)
                .replace(cleaned, "").trim()
        return cleaned
    }
}

enum class WritingToolsTask {
    PROOFREAD,
    REWRITE,
    FRIENDLY,
    PROFESSIONAL,
    CONCISE,
    SUMMARY,
    KEY_POINTS,
    LIST,
    TABLE,
    COMPOSE,
    CUSTOM
}
