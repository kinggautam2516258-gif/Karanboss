package com.example.ai

import java.util.UUID

enum class CoreAnimState {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    THINKING,
    SPEAKING,
    AWAITING_CONFIRMATION,
}

enum class PipelineStage(val label: String) {
    IDLE("STANDBY"),
    VOICE_INPUT("VOICE INPUT"),
    SPEECH_RECOGNITION("SPEECH → TEXT"),
    AI_UNDERSTANDING("AI BRAIN"),
    INTENT_DETECTION("INTENT PLAN"),
    PERMISSION_CHECK("PERMISSIONS"),
    USER_CONFIRMATION("APPROVAL"),
    ACTION_EXECUTION("EXECUTING"),
    RESULT_VERIFICATION("VERIFIED"),
    GOJO_VOICE_RESPONSE("SPEAKING"),
}

enum class GojoActionType {
    NONE,
    CALL_CONTACT,
    WHATSAPP_MESSAGE,
    OPEN_APP,
    YOUTUBE_SEARCH,
    SET_ALARM,
    CREATE_REMINDER,
    CHECK_BATTERY,
    OPEN_CONTACTS,
    READ_DATE_TIME,
    OPEN_SETTINGS,
}

data class GojoToolCall(
    val actionType: GojoActionType = GojoActionType.NONE,
    val contactQuery: String = "",
    val phoneNumber: String = "",
    val messageBody: String = "",
    val appName: String = "",
    val searchQuery: String = "",
    val alarmHour: Int? = null,
    val alarmMinute: Int? = null,
    val alarmLabel: String = "",
    val reminderTitle: String = "",
    val reminderTimeHint: String = "",
    val settingsTarget: String = "general",
)

data class GojoBrainResponse(
    val spokenReply: String,
    val mood: String = "CONFIDENT",
    val planSteps: List<String> = emptyList(),
    val toolCall: GojoToolCall? = null,
    val providerUsed: String = "Cloud AI",
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val planSteps: List<String> = emptyList(),
    val verificationBadge: String? = null,
    val isVerifiedSuccess: Boolean? = null,
    val providerTag: String? = null,
    val isError: Boolean = false,
)

data class ContactCandidate(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val label: String,
)

data class YouTubeVideoResult(
    val videoId: String,
    val title: String,
    val channelName: String,
    val durationLabel: String,
    val thumbnailUrl: String,
)

data class BatteryTelemetry(
    val percentage: Int,
    val isCharging: Boolean,
    val chargeSource: String,
    val temperatureCelsius: Float,
)

sealed interface PendingActionCard {
    data class ContactDisambiguation(
        val originalAction: GojoActionType,
        val contactQuery: String,
        val messageBody: String,
        val candidates: List<ContactCandidate>,
    ) : PendingActionCard

    data class ManualNumberEntry(
        val originalAction: GojoActionType,
        val contactQuery: String,
        val messageBody: String,
        val reason: String,
    ) : PendingActionCard

    data class CallConfirmation(
        val contactName: String,
        val phoneNumber: String,
        val willUseDialerFallback: Boolean,
    ) : PendingActionCard

    data class WhatsAppConfirmation(
        val contactName: String,
        val phoneNumber: String,
        val messageBody: String,
    ) : PendingActionCard

    data class YouTubeResults(
        val query: String,
        val videos: List<YouTubeVideoResult>,
        val openedExternalSearch: Boolean,
    ) : PendingActionCard
}
