package com.example.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GrokBackendClient"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class ConversationTurn(
    val isUser: Boolean,
    val text: String,
)

class GrokBackendClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun requestTurn(
        endpointUrl: String,
        modelName: String,
        proxyBearerToken: String,
        systemInstruction: String,
        history: List<ConversationTurn>,
        userMessage: String,
    ): GojoBrainResponse = withContext(Dispatchers.IO) {
        val normalizedUrl = endpointUrl.trim()
        require(normalizedUrl.startsWith("https://") || normalizedUrl.startsWith("http://")) {
            "Grok Secure Backend URL must start with https:// or http://"
        }

        val messagesArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", systemInstruction)
                },
            )
            history.takeLast(12).forEach { turn ->
                put(
                    JSONObject().apply {
                        put("role", if (turn.isUser) "user" else "assistant")
                        put("content", turn.text)
                    },
                )
            }
            put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userMessage)
                },
            )
        }

        val payload = JSONObject().apply {
            put("model", modelName.ifBlank { "grok-3-mini" })
            put("messages", messagesArray)
            put("temperature", 0.6)
            put(
                "response_format",
                JSONObject().apply { put("type", "json_object") },
            )
        }

        val requestBuilder = Request.Builder()
            .url(normalizedUrl)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")

        if (proxyBearerToken.isNotBlank()) {
            requestBuilder.header("Authorization", "Bearer ${proxyBearerToken.trim()}")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                Log.e(TAG, "Grok backend HTTP ${response.code}: $rawBody")
                throw IOException("Grok Secure Backend returned HTTP ${response.code}")
            }

            val contentJsonString = extractAssistantContent(rawBody)
            GojoJsonParser.parse(
                rawJson = contentJsonString,
                providerLabel = "Grok ($modelName)",
                stripFences = true,
            )
        }
    }

    private fun extractAssistantContent(rawBody: String): String {
        val root = JSONObject(rawBody)
        // Standard OpenAI / xAI /v1/chat/completions response
        val choices = root.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            val firstChoice = choices.getJSONObject(0)
            val message = firstChoice.optJSONObject("message")
            val content = message?.optString("content").orEmpty()
            if (content.isNotBlank()) return content
        }
        // Simplified custom backend proxy response { "spokenReply": ... } or { "reply": ... }
        if (root.has("spokenReply")) {
            return rawBody
        }
        val directReply = root.optString("reply")
        if (directReply.isNotBlank()) {
            return directReply
        }
        throw IOException("Empty response payload from Grok Secure Backend.")
    }
}
