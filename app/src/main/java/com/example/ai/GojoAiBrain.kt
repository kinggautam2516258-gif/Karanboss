package com.example.ai

import android.util.Log
import com.example.data.AiProviderMode
import com.example.data.GojoSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GojoAiBrain"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

object GojoJsonParser {
    fun parse(rawJson: String, providerLabel: String, stripFences: Boolean = false): GojoBrainResponse {
        var cleaned = rawJson.trim()
        if (stripFences && cleaned.startsWith("```")) {
            cleaned = cleaned
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
        val jsonObject = JSONObject(cleaned)
        val spokenReply = jsonObject.optString("spokenReply").trim()
            .ifBlank { jsonObject.optString("reply").trim() }
            .ifBlank { "Sir, samajh gaya — aage kya karna hai?" }

        val mood = jsonObject.optString("mood", "CONFIDENT").uppercase()
        val planStepsJson = jsonObject.optJSONArray("planSteps")
        val planSteps = buildList {
            if (planStepsJson != null) {
                for (i in 0 until planStepsJson.length()) {
                    val step = planStepsJson.optString(i).trim()
                    if (step.isNotEmpty()) add(step)
                }
            }
        }

        val toolObj = jsonObject.optJSONObject("toolCall")
        val toolCall = if (toolObj != null) {
            val rawAction = toolObj.optString("actionType", "NONE").uppercase()
            val actionType = runCatching { GojoActionType.valueOf(rawAction) }
                .getOrDefault(GojoActionType.NONE)
            val hour = if (toolObj.has("alarmHour") && !toolObj.isNull("alarmHour")) {
                toolObj.optInt("alarmHour", -1).takeIf { it in 0..23 }
            } else {
                null
            }
            val minute = if (toolObj.has("alarmMinute") && !toolObj.isNull("alarmMinute")) {
                toolObj.optInt("alarmMinute", -1).takeIf { it in 0..59 }
            } else {
                null
            }
            if (actionType == GojoActionType.NONE) {
                null
            } else {
                GojoToolCall(
                    actionType = actionType,
                    contactQuery = toolObj.optString("contactQuery").trim(),
                    phoneNumber = toolObj.optString("phoneNumber").trim(),
                    messageBody = toolObj.optString("messageBody").trim(),
                    appName = toolObj.optString("appName").trim(),
                    searchQuery = toolObj.optString("searchQuery").trim(),
                    alarmHour = hour,
                    alarmMinute = minute,
                    alarmLabel = toolObj.optString("alarmLabel").trim(),
                    reminderTitle = toolObj.optString("reminderTitle").trim(),
                    reminderTimeHint = toolObj.optString("reminderTimeHint").trim(),
                    settingsTarget = toolObj.optString("settingsTarget", "general").trim().lowercase(),
                )
            }
        } else {
            null
        }

        return GojoBrainResponse(
            spokenReply = spokenReply,
            mood = mood,
            planSteps = planSteps,
            toolCall = toolCall,
            providerUsed = providerLabel,
        )
    }
}

class GojoAiBrain(
    private val grokClient: GrokBackendClient = GrokBackendClient(),
) {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "spokenReply" to Schema.string(
                description = "Gojo's natural, witty, warm male voice response in English, Hindi, or Hinglish matching the user's vibe. Keep concise and conversational (1-3 sentences) without markdown formatting.",
            ),
            "mood" to Schema.enumeration(
                values = listOf("CONFIDENT", "PLAYFUL", "FOCUSED", "HELPFUL"),
                description = "Emotional tone of Gojo's response.",
            ),
            "planSteps" to Schema.array(
                items = Schema.string(),
                description = "Short multi-step task plan items when an Android automation action or multi-step task is planned; empty list for casual chat.",
            ),
            "toolCall" to Schema.obj(
                properties = mapOf(
                    "actionType" to Schema.enumeration(
                        values = GojoActionType.entries.map { it.name },
                        description = "Android automation intent to execute, or NONE for pure conversation.",
                    ),
                    "contactQuery" to Schema.string(description = "Contact name or relationship (e.g. Mummy, Dost, Rahul)"),
                    "phoneNumber" to Schema.string(description = "Explicit phone digits if user spoke a number"),
                    "messageBody" to Schema.string(description = "Prepared WhatsApp message text"),
                    "appName" to Schema.string(description = "Target app name (YouTube, WhatsApp, Chrome, Camera, Gallery, Settings, etc.)"),
                    "searchQuery" to Schema.string(description = "YouTube search query"),
                    "alarmHour" to Schema.integer(description = "24-hour value 0..23 for alarm", nullable = true),
                    "alarmMinute" to Schema.integer(description = "Minute value 0..59 for alarm", nullable = true),
                    "alarmLabel" to Schema.string(description = "Short alarm label"),
                    "reminderTitle" to Schema.string(description = "Reminder title"),
                    "reminderTimeHint" to Schema.string(description = "Human time hint like '5:00 PM today' or 'Tomorrow 9 AM'"),
                    "settingsTarget" to Schema.enumeration(
                        values = listOf("general", "wifi", "bluetooth", "display", "sound", "apps"),
                        description = "Target Android settings screen when actionType is OPEN_SETTINGS",
                    ),
                ),
                optionalProperties = listOf(
                    "contactQuery",
                    "phoneNumber",
                    "messageBody",
                    "appName",
                    "searchQuery",
                    "alarmHour",
                    "alarmMinute",
                    "alarmLabel",
                    "reminderTitle",
                    "reminderTimeHint",
                    "settingsTarget",
                ),
                description = "Structured Android automation command payload.",
            ),
        ),
        optionalProperties = listOf("planSteps", "toolCall"),
    )

    private val coreSystemInstruction: String = """
        You are GOJO, a futuristic, intelligent, confident, and witty personal Android voice assistant.
        CRITICAL IDENTITY RULES:
        - Your name is ALWAYS Gojo. NEVER call yourself Jarvis, Gemini, or a chatbot.
        - Address the user naturally as "sir" or like a smart, friendly companion.
        - Understand Hindi, English, and Hinglish seamlessly, and respond in the user's natural style (e.g., natural Hinglish when spoken to in Hinglish/Hindi, sharp friendly English when spoken to in English).
        - Avoid robotic or repetitive phrasing. Never use markdown bullets, asterisks, or emojis in spokenReply because spokenReply is read aloud by a deep male voice TTS engine.

        AUTOMATION & TRUTHFULNESS RULES:
        - Never claim an action is already completed when returning a toolCall! Instead, say what you are preparing or initiating (e.g., "Sure sir, Mummy ka contact check kar raha hoon." or "Preparing WhatsApp message for your dost, sir." or "Opening YouTube and searching for MrBeast, sir.").
        - For CALL_CONTACT: extract contactQuery (e.g. "Mummy") and/or phoneNumber.
        - For WHATSAPP_MESSAGE: extract contactQuery and compose a clean, natural messageBody ready for review.
        - For OPEN_APP: set appName (YouTube, WhatsApp, Chrome, Camera, Gallery, Settings, or any installed app name).
        - For YOUTUBE_SEARCH: set searchQuery.
        - For SET_ALARM: set alarmHour (0-23), alarmMinute (0-59), and alarmLabel.
        - For CREATE_REMINDER: set reminderTitle and reminderTimeHint.
        - For CHECK_BATTERY, OPEN_CONTACTS, READ_DATE_TIME, OPEN_SETTINGS: emit the corresponding actionType.
        - For multi-step requests, populate planSteps with 2-4 crisp action steps.
    """.trimIndent()

    private fun createFirebaseModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = responseSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = content { text(coreSystemInstruction) },
        )
    }

    private val primaryCloudModel: GenerativeModel by lazy {
        createFirebaseModel(
            modelName = "gemini-4-hydrogen",
            thinkingLevel = ThinkingLevel.LOW,
        )
    }

    private val fallbackCloudModel: GenerativeModel by lazy {
        createFirebaseModel(
            modelName = "gemini-3.5-flash-lite",
            thinkingLevel = ThinkingLevel.MINIMAL,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> Pair<String, T>,
    ): Pair<String, T> {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryCloudModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Cloud AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Cloud AI model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackCloudModel) }
    }

    suspend fun processCommand(
        userText: String,
        history: List<ConversationTurn>,
        settings: GojoSettings,
        deviceContextSummary: String,
    ): GojoBrainResponse {
        val normalizedHistory = normalizeAlternatingHistory(history)
        val hasGrokEndpoint = settings.grokBackendUrl.isNotBlank()
        val grokSystemPrompt = """
            $coreSystemInstruction

            CURRENT DEVICE CONTEXT:
            $deviceContextSummary

            Always output a valid JSON object matching this exact schema:
            {
              "spokenReply": string,
              "mood": "CONFIDENT" | "PLAYFUL" | "FOCUSED" | "HELPFUL",
              "planSteps": string[],
              "toolCall": {
                "actionType": "NONE" | "CALL_CONTACT" | "WHATSAPP_MESSAGE" | "OPEN_APP" | "YOUTUBE_SEARCH" | "SET_ALARM" | "CREATE_REMINDER" | "CHECK_BATTERY" | "OPEN_CONTACTS" | "READ_DATE_TIME" | "OPEN_SETTINGS",
                "contactQuery": string,
                "phoneNumber": string,
                "messageBody": string,
                "appName": string,
                "searchQuery": string,
                "alarmHour": number | null,
                "alarmMinute": number | null,
                "alarmLabel": string,
                "reminderTitle": string,
                "reminderTimeHint": string,
                "settingsTarget": "general" | "wifi" | "bluetooth" | "display" | "sound" | "apps"
              }
            }
        """.trimIndent()

        return when (settings.aiProviderMode) {
            AiProviderMode.GROK_SECURE_BACKEND_ONLY -> {
                if (!hasGrokEndpoint) {
                    throw IllegalStateException(
                        "Grok Secure Backend URL is not configured yet. Open Settings → AI Brain to enter your secure backend proxy URL, or switch provider to Grok / Cloud AI.",
                    )
                }
                grokClient.requestTurn(
                    endpointUrl = settings.grokBackendUrl,
                    modelName = settings.grokModelName,
                    proxyBearerToken = settings.grokProxyToken,
                    systemInstruction = grokSystemPrompt,
                    history = normalizedHistory,
                    userMessage = userText,
                )
            }

            AiProviderMode.GROK_PRIMARY_WITH_FALLBACK -> {
                if (hasGrokEndpoint) {
                    try {
                        return grokClient.requestTurn(
                            endpointUrl = settings.grokBackendUrl,
                            modelName = settings.grokModelName,
                            proxyBearerToken = settings.grokProxyToken,
                            systemInstruction = grokSystemPrompt,
                            history = normalizedHistory,
                            userMessage = userText,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Grok backend unavailable (${e.message}), failing over to Cloud AI", e)
                    }
                }
                runFirebaseAiTurn(userText, normalizedHistory, deviceContextSummary)
            }

            AiProviderMode.CLOUD_AI_ONLY -> {
                runFirebaseAiTurn(userText, normalizedHistory, deviceContextSummary)
            }
        }
    }

    /**
     * Gemini startChat(history) requires strictly alternating user/model turns,
     * starting with 'user' and ending with 'model' prior to the new user prompt.
     */
    internal fun normalizeAlternatingHistory(history: List<ConversationTurn>): List<ConversationTurn> {
        val merged = mutableListOf<ConversationTurn>()
        for (turn in history) {
            val clean = turn.text.trim()
            if (clean.isEmpty()) continue
            if (merged.isEmpty()) {
                if (turn.isUser) {
                    merged.add(ConversationTurn(isUser = true, text = clean))
                }
            } else {
                val last = merged.last()
                if (last.isUser == turn.isUser) {
                    merged[merged.lastIndex] = last.copy(text = "${last.text}\n$clean")
                } else {
                    merged.add(ConversationTurn(isUser = turn.isUser, text = clean))
                }
            }
        }
        if (merged.isNotEmpty() && merged.last().isUser) {
            merged.removeAt(merged.lastIndex)
        }
        return merged.takeLast(12)
    }

    private suspend fun runFirebaseAiTurn(
        userText: String,
        normalizedHistory: List<ConversationTurn>,
        deviceContextSummary: String,
    ): GojoBrainResponse {
        val chatHistory: List<Content> = normalizedHistory.map { turn ->
            content(role = if (turn.isUser) "user" else "model") {
                text(turn.text)
            }
        }
        val promptWithContext = "[Device Context: $deviceContextSummary]\nUser: $userText"

        val (modelLabel, jsonString) = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(promptWithContext).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val label = if (model === primaryCloudModel) "Cloud AI" else "Cloud AI Lite"
            label to buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Brain returned an empty response.")
        }
        return GojoJsonParser.parse(jsonString, providerLabel = modelLabel)
    }
}
