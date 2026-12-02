package com.example.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OkHttp client for PDF Master's custom Render AI endpoint:
 * https://pdf-master7-1.onrender.com/api/ai-pdf
 */
class RemoteAiPdfClient {

    companion object {
        private const val TAG = "RemoteAiPdfClient"
        const val AI_PDF_ENDPOINT = "https://pdf-master7-1.onrender.com/api/ai-pdf"

        const val DEFAULT_SUMMARY_PROMPT =
            "You are an assistant inside a PDF Master Android app. Read the provided PDF text or document and return a clear, mobile-friendly summary.\n" +
                "Include:\n" +
                "1. A 2-3 sentence overview of the document.\n" +
                "2. Key points as short bullet points (maximum 6 bullets).\n" +
                "3. Important dates, numbers, or action items if present."

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    // Generous timeouts to allow Render free-tier instances to wake up from cold start
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Async callback API matching askAiAboutPdf(text) { aiReply -> ... }.
     */
    fun askAiAboutPdf(
        pdfText: String,
        prompt: String = DEFAULT_SUMMARY_PROMPT,
        documentName: String? = null,
        onResult: (String) -> Unit
    ) {
        val request = buildRequest(
            pdfText = pdfText,
            prompt = prompt,
            documentName = documentName
        )
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "AI request failed", e)
                onResult(formatNetworkError(e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val rawBody = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        val serverErr = extractErrorMessage(rawBody)
                        onResult(
                            serverErr.ifBlank {
                                "AI server returned error ${res.code}. Please try again in a moment."
                            }
                        )
                    } else {
                        onResult(extractReplyText(rawBody))
                    }
                }
            }
        })
    }

    /**
     * Suspending coroutine API used by [AiPdfService] and [com.example.viewmodel.AiPdfViewModel].
     */
    suspend fun askAiAboutPdfSuspend(
        pdfText: String,
        prompt: String = DEFAULT_SUMMARY_PROMPT,
        documentName: String? = null
    ): String = withContext(Dispatchers.IO) {
        val request = buildRequest(
            pdfText = pdfText,
            prompt = prompt,
            documentName = documentName
        )
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val serverError = extractErrorMessage(rawBody)
                throw IOException(
                    serverError.ifBlank {
                        "AI server returned HTTP ${response.code}. If the server was sleeping, please try again."
                    }
                )
            }
            val reply = extractReplyText(rawBody).trim()
            if (reply.isEmpty()) {
                throw IOException("AI server returned an empty response. Please try again.")
            }
            reply
        }
    }

    private fun buildRequest(
        pdfText: String,
        prompt: String,
        documentName: String?
    ): Request {
        val trimmedText = pdfText.trim()
        val trimmedPrompt = prompt.trim().ifBlank { DEFAULT_SUMMARY_PROMPT }
        val payload = JSONObject().apply {
            // Provide standard field aliases so the Render endpoint works regardless of expected key name
            put("text", trimmedText)
            put("pdfText", trimmedText)
            put("prompt", trimmedPrompt)
            put("question", trimmedPrompt)
            put("instruction", trimmedPrompt)
            put("systemPrompt", DEFAULT_SUMMARY_PROMPT)
            if (!documentName.isNullOrBlank()) {
                put("documentName", documentName)
            }
        }
        val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
        return Request.Builder()
            .url(AI_PDF_ENDPOINT)
            .post(body)
            .header("Accept", "application/json, text/plain")
            .header("Content-Type", "application/json; charset=utf-8")
            .build()
    }

    private fun extractReplyText(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val json = JSONObject(trimmed)
            val candidateKeys = listOf(
                "reply",
                "result",
                "summary",
                "answer",
                "response",
                "text",
                "output",
                "content",
                "aiReply",
                "message"
            )
            for (key in candidateKeys) {
                val value = json.optString(key, "").trim()
                if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                    return value
                }
            }
            // Handle nested data object or Gemini-style candidates array
            json.optJSONObject("data")?.let { dataObj ->
                for (key in candidateKeys) {
                    val value = dataObj.optString(key, "").trim()
                    if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                        return value
                    }
                }
            }
            extractFromCandidates(json.optJSONArray("candidates"))?.let { return it }
            trimmed
        } catch (_: Exception) {
            // Server returned plain text / markdown directly
            trimmed
        }
    }

    private fun extractFromCandidates(candidates: JSONArray?): String? {
        if (candidates == null || candidates.length() == 0) return null
        val first = candidates.optJSONObject(0) ?: return null
        val content = first.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (text.isNotBlank()) {
                if (sb.isNotEmpty()) sb.append("\n")
                sb.append(text)
            }
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun extractErrorMessage(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val json = JSONObject(trimmed)
            json.optString("error").takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: json.optString("detail").takeIf { it.isNotBlank() }
                ?: ""
        } catch (_: Exception) {
            if (trimmed.startsWith("<")) "" else trimmed.take(240)
        }
    }

    private fun formatNetworkError(e: IOException): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("timeout", ignoreCase = true) ->
                "The AI server took too long to wake up. Please tap Ask AI again."
            msg.contains("Unable to resolve host", ignoreCase = true) ->
                "No internet connection detected. Please check your network and try again."
            else -> "AI request failed: ${msg.ifBlank { "Network error" }}"
        }
    }
}
