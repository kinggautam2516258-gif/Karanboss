package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.BatteryTelemetry
import com.example.ai.ChatMessage
import com.example.ai.ContactCandidate
import com.example.ai.ConversationTurn
import com.example.ai.CoreAnimState
import com.example.ai.GojoActionType
import com.example.ai.GojoAiBrain
import com.example.ai.GojoToolCall
import com.example.ai.PendingActionCard
import com.example.ai.PipelineStage
import com.example.ai.YouTubeVideoResult
import com.example.automation.AutomationOutcome
import com.example.automation.PhoneAutomationEngine
import com.example.data.CommandLogEntity
import com.example.data.GojoDatabase
import com.example.data.GojoSettings
import com.example.data.ReminderEntity
import com.example.data.SettingsStore
import com.example.data.AiProviderMode
import com.example.data.SpeechLanguageMode
import com.example.voice.GojoVoiceEngine
import com.example.voice.ListeningMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "GojoViewModel"

sealed interface PermissionPromptEvent {
    data object RequestMicrophone : PermissionPromptEvent
    data object RequestContacts : PermissionPromptEvent
    data object RequestCallPhone : PermissionPromptEvent
}

data class PermissionSnapshot(
    val hasMic: Boolean = false,
    val hasContacts: Boolean = false,
    val hasCallPhone: Boolean = false,
)

class GojoViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsStore(application)
    private val dao = GojoDatabase.getInstance(application).gojoDao()
    private val aiBrain = GojoAiBrain()
    private val automation = PhoneAutomationEngine(application)
    private val voiceEngine = GojoVoiceEngine(application)

    val settings: StateFlow<GojoSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = GojoSettings(),
    )

    val reminders: StateFlow<List<ReminderEntity>> = dao.observeReminders().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val commandLogs: StateFlow<List<CommandLogEntity>> = dao.observeCommandLogs().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val _messages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = application.getString(R.string.default_greeting),
                providerTag = "GOJO CORE",
            ),
        ),
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _pipelineStage = MutableStateFlow(PipelineStage.IDLE)
    val pipelineStage: StateFlow<PipelineStage> = _pipelineStage.asStateFlow()

    private val _pendingAction = MutableStateFlow<PendingActionCard?>(null)
    val pendingAction: StateFlow<PendingActionCard?> = _pendingAction.asStateFlow()

    private val _batteryTelemetry = MutableStateFlow(automation.readBatteryTelemetry())
    val batteryTelemetry: StateFlow<BatteryTelemetry> = _batteryTelemetry.asStateFlow()

    private val _permissionSnapshot = MutableStateFlow(readPermissions())
    val permissionSnapshot: StateFlow<PermissionSnapshot> = _permissionSnapshot.asStateFlow()

    private val _permissionEvents = MutableSharedFlow<PermissionPromptEvent>(extraBufferCapacity = 4)
    val permissionEvents: SharedFlow<PermissionPromptEvent> = _permissionEvents.asSharedFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val audioLevel: StateFlow<Float> = voiceEngine.audioLevel
    val activeVoiceLabel: StateFlow<String> = voiceEngine.activeVoiceLabel
    val listeningMode: StateFlow<ListeningMode> = voiceEngine.listeningMode

    val coreAnimState: StateFlow<CoreAnimState> = combine(
        voiceEngine.listeningMode,
        _isThinking,
        voiceEngine.isSpeaking,
        _pendingAction,
    ) { listen, thinking, speaking, pending ->
        when {
            thinking -> CoreAnimState.THINKING
            speaking -> CoreAnimState.SPEAKING
            listen == ListeningMode.ACTIVE_COMMAND -> CoreAnimState.LISTENING
            pending != null -> CoreAnimState.AWAITING_CONFIRMATION
            listen == ListeningMode.WAKE_STANDBY -> CoreAnimState.WAKE_STANDBY
            else -> CoreAnimState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CoreAnimState.IDLE)

    private var listenAfterTts = false
    private var continuousSessionActive = false
    private var pendingDeferredToolCall: GojoToolCall? = null
    private var pendingDeferredPlanSteps: List<String> = emptyList()
    private var hasSpokenInitialGreeting = false

    init {
        voiceEngine.initialize(
            onCommand = { transcript ->
                submitCommand(transcript, fromVoice = true)
            },
            onWakeWordOnly = {
                handleWakeWordOnly()
            },
            onTtsDone = {
                handleTtsDone()
            },
            onError = { errMsg ->
                _statusBanner.value = errMsg
                _pipelineStage.value = PipelineStage.IDLE
            },
            onTtsReady = {
                if (!hasSpokenInitialGreeting && _messages.value.size == 1 && settings.value.autoSpeakEnabled) {
                    hasSpokenInitialGreeting = true
                    speakReply(_messages.value.first().text)
                }
            },
        )

        viewModelScope.launch {
            settings.collect { current ->
                voiceEngine.updateVoiceConfig(
                    languageMode = current.speechLanguage,
                    pitch = current.voicePitch,
                    rate = current.voiceRate,
                )
            }
        }
    }

    private fun readPermissions() = PermissionSnapshot(
        hasMic = automation.hasRecordAudioPermission(),
        hasContacts = automation.hasReadContactsPermission(),
        hasCallPhone = automation.hasCallPhonePermission(),
    )

    fun refreshPermissions(grantedFromPrompt: Boolean = false) {
        _permissionSnapshot.value = readPermissions()
        val deferred = pendingDeferredToolCall
        val deferredSteps = pendingDeferredPlanSteps
        if (deferred != null) {
            pendingDeferredToolCall = null
            pendingDeferredPlanSteps = emptyList()
            viewModelScope.launch {
                executeToolPlan(
                    tool = deferred,
                    providerLabel = "GOJO AUTOMATION",
                    planSteps = deferredSteps,
                    retryAfterPermission = true,
                )
            }
        } else if (grantedFromPrompt && automation.hasRecordAudioPermission()) {
            startVoiceCommand()
        }
    }

    fun refreshBattery() {
        _batteryTelemetry.value = automation.readBatteryTelemetry()
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun onCoreTapped() {
        _statusBanner.value = null
        when (coreAnimState.value) {
            CoreAnimState.SPEAKING -> {
                // Voice interruption / barge-in
                voiceEngine.stopSpeaking()
                startVoiceCommand()
            }
            CoreAnimState.LISTENING -> {
                continuousSessionActive = false
                voiceEngine.stopListening()
                _pipelineStage.value = PipelineStage.IDLE
            }
            else -> {
                startVoiceCommand()
            }
        }
    }

    fun startVoiceCommand() {
        if (!automation.hasRecordAudioPermission()) {
            _permissionEvents.tryEmit(PermissionPromptEvent.RequestMicrophone)
            return
        }
        continuousSessionActive = settings.value.continuousModeEnabled
        _pipelineStage.value = PipelineStage.VOICE_INPUT
        voiceEngine.startActiveListening()
    }

    fun toggleWakeStandby() {
        if (!automation.hasRecordAudioPermission()) {
            _permissionEvents.tryEmit(PermissionPromptEvent.RequestMicrophone)
            return
        }
        if (voiceEngine.listeningMode.value == ListeningMode.WAKE_STANDBY) {
            voiceEngine.stopListening()
            _statusBanner.value = "Hey Gojo wake-word standby paused."
        } else {
            voiceEngine.startWakeWordStandby()
            _statusBanner.value = "Hey Gojo wake-word standby active."
        }
    }

    private fun handleWakeWordOnly() {
        val ack = getApplication<Application>().getString(R.string.wake_word_ack)
        _messages.update { it + ChatMessage(isUser = false, text = ack, providerTag = "WAKE WORD") }
        _pipelineStage.value = PipelineStage.VOICE_INPUT
        continuousSessionActive = settings.value.continuousModeEnabled
        if (settings.value.autoSpeakEnabled) {
            listenAfterTts = true
            voiceEngine.speak(ack)
        } else {
            voiceEngine.startActiveListening()
        }
    }

    private fun handleTtsDone() {
        if (_pipelineStage.value == PipelineStage.GOJO_VOICE_RESPONSE) {
            _pipelineStage.value = if (_pendingAction.value != null) {
                PipelineStage.USER_CONFIRMATION
            } else {
                PipelineStage.IDLE
            }
        }
        if (listenAfterTts) {
            listenAfterTts = false
            if (automation.hasRecordAudioPermission()) {
                voiceEngine.startActiveListening()
            }
            return
        }
        val currentSettings = settings.value
        if (continuousSessionActive &&
            currentSettings.continuousModeEnabled &&
            _pendingAction.value == null &&
            !_isThinking.value &&
            automation.hasRecordAudioPermission()
        ) {
            voiceEngine.startActiveListening()
        } else if (currentSettings.wakeWordEnabled &&
            _pendingAction.value == null &&
            !_isThinking.value &&
            automation.hasRecordAudioPermission()
        ) {
            voiceEngine.startWakeWordStandby()
        }
    }

    fun submitCommand(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty() || _isThinking.value) return
        _statusBanner.value = null

        if (tryHandlePendingVoiceShortcut(text)) {
            return
        }

        _messages.update { it + ChatMessage(isUser = true, text = text) }

        viewModelScope.launch {
            _isThinking.value = true
            _pipelineStage.value = if (fromVoice) PipelineStage.SPEECH_RECOGNITION else PipelineStage.AI_UNDERSTANDING
            try {
                _pipelineStage.value = PipelineStage.AI_UNDERSTANDING
                val history = _messages.value
                    .dropLast(1)
                    .filter { !it.isError }
                    .map { ConversationTurn(isUser = it.isUser, text = it.text) }

                val deviceSummary = buildDeviceContextSummary()
                val brainResponse = aiBrain.processCommand(
                    userText = text,
                    history = history,
                    settings = settings.value,
                    deviceContextSummary = deviceSummary,
                )

                _pipelineStage.value = PipelineStage.INTENT_DETECTION
                val toolCall = brainResponse.toolCall
                if (toolCall == null || toolCall.actionType == GojoActionType.NONE) {
                    val replyMsg = ChatMessage(
                        isUser = false,
                        text = brainResponse.spokenReply,
                        planSteps = brainResponse.planSteps,
                        providerTag = brainResponse.providerUsed,
                    )
                    _messages.update { it + replyMsg }
                    speakReply(brainResponse.spokenReply)
                } else {
                    executeToolPlan(
                        tool = toolCall,
                        providerLabel = brainResponse.providerUsed,
                        planSteps = brainResponse.planSteps,
                        retryAfterPermission = false,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Brain timeout", e)
                val msg = "Sir, AI server response timeout ho gaya. Ek baar phir try karein?"
                _messages.update { it + ChatMessage(isUser = false, text = msg, isError = true) }
                _pipelineStage.value = PipelineStage.IDLE
                speakReply(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Brain error", e)
                val detail = e.localizedMessage ?: "AI request failed."
                _messages.update {
                    it + ChatMessage(
                        isUser = false,
                        text = "Sir, AI connection error aaya: $detail",
                        isError = true,
                    )
                }
                _pipelineStage.value = PipelineStage.IDLE
            } finally {
                _isThinking.value = false
            }
        }
    }

    private fun tryHandlePendingVoiceShortcut(text: String): Boolean {
        val currentPending = _pendingAction.value ?: return false
        val lower = text.lowercase()
        val isApprove = lower in listOf("yes", "haan", "ha", "ok", "okay", "confirm", "karo", "call karo", "send karo", "bhejo")
        val isCancel = lower in listOf("no", "nahi", "cancel", "ruko", "stop", "mat karo")

        return when (currentPending) {
            is PendingActionCard.CallConfirmation -> {
                when {
                    isApprove -> {
                        _messages.update { it + ChatMessage(isUser = true, text = text) }
                        confirmCall(currentPending)
                        true
                    }
                    isCancel -> {
                        _messages.update { it + ChatMessage(isUser = true, text = text) }
                        cancelPendingAction()
                        true
                    }
                    else -> false
                }
            }
            is PendingActionCard.WhatsAppConfirmation -> {
                when {
                    isApprove -> {
                        _messages.update { it + ChatMessage(isUser = true, text = text) }
                        confirmWhatsApp(currentPending, currentPending.messageBody)
                        true
                    }
                    isCancel -> {
                        _messages.update { it + ChatMessage(isUser = true, text = text) }
                        cancelPendingAction()
                        true
                    }
                    else -> false
                }
            }
            is PendingActionCard.YouTubeResults -> {
                if (("first" in lower || "pehla" in lower || "1st" in lower || "play" in lower) &&
                    currentPending.videos.isNotEmpty()
                ) {
                    _messages.update { it + ChatMessage(isUser = true, text = text) }
                    playYouTubeVideo(currentPending.videos.first())
                    true
                } else if (isCancel) {
                    _messages.update { it + ChatMessage(isUser = true, text = text) }
                    cancelPendingAction()
                    true
                } else {
                    false
                }
            }
            else -> {
                if (isCancel) {
                    _messages.update { it + ChatMessage(isUser = true, text = text) }
                    cancelPendingAction()
                    true
                } else {
                    false
                }
            }
        }
    }

    private suspend fun executeToolPlan(
        tool: GojoToolCall,
        providerLabel: String,
        planSteps: List<String>,
        retryAfterPermission: Boolean,
    ) {
        _pipelineStage.value = PipelineStage.PERMISSION_CHECK
        when (tool.actionType) {
            GojoActionType.CALL_CONTACT -> handleCallPlan(tool, planSteps, retryAfterPermission)
            GojoActionType.WHATSAPP_MESSAGE -> handleWhatsAppPlan(tool, planSteps, retryAfterPermission)
            GojoActionType.OPEN_APP -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val outcome = automation.openApp(tool.appName)
                recordAndAnnounceOutcome("OPEN_APP", tool.appName, outcome, providerLabel, planSteps)
            }
            GojoActionType.YOUTUBE_SEARCH -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val query = tool.searchQuery.ifBlank { tool.appName }
                val videos = automation.searchYouTubeVideos(query)
                if (videos.isNotEmpty()) {
                    _pendingAction.value = PendingActionCard.YouTubeResults(
                        query = query,
                        videos = videos,
                        openedExternalSearch = false,
                    )
                    _pipelineStage.value = PipelineStage.RESULT_VERIFICATION
                    val msg = "Sir, YouTube par '$query' ke ${videos.size} results nikaale hain. Kaunsa video play karoon?"
                    logCommand(query, "YOUTUBE_SEARCH", "Loaded ${videos.size} YouTube results", true, providerLabel)
                    _messages.update {
                        it + ChatMessage(
                            isUser = false,
                            text = msg,
                            planSteps = planSteps,
                            providerTag = providerLabel,
                            verificationBadge = "Verified • ${videos.size} YouTube results ready",
                            isVerifiedSuccess = true,
                        )
                    }
                    speakReply(msg)
                } else {
                    val outcome = automation.openYouTubeSearchExternal(query)
                    recordAndAnnounceOutcome("YOUTUBE_SEARCH", query, outcome, providerLabel, planSteps)
                }
            }
            GojoActionType.SET_ALARM -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val outcome = automation.setAlarm(tool.alarmHour, tool.alarmMinute, tool.alarmLabel)
                recordAndAnnounceOutcome("SET_ALARM", tool.alarmLabel, outcome, providerLabel, planSteps)
            }
            GojoActionType.CREATE_REMINDER -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val title = tool.reminderTitle.ifBlank { "Gojo Reminder" }
                val timeHint = tool.reminderTimeHint.ifBlank { "Today" }
                dao.insertReminder(ReminderEntity(title = title, timeLabel = timeHint))
                val outcome = AutomationOutcome.Success(
                    message = "Reminder saved: $title ($timeHint)",
                    spokenSummary = "Sir, reminder save kar diya hai: $title, $timeHint ke liye.",
                )
                recordAndAnnounceOutcome("CREATE_REMINDER", title, outcome, providerLabel, planSteps)
            }
            GojoActionType.CHECK_BATTERY -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val telemetry = automation.readBatteryTelemetry()
                _batteryTelemetry.value = telemetry
                val chargingText = if (telemetry.isCharging) "charging via ${telemetry.chargeSource}" else "not charging"
                val outcome = AutomationOutcome.Success(
                    message = "Battery ${telemetry.percentage}% • $chargingText • ${telemetry.temperatureCelsius}°C",
                    spokenSummary = "Sir, battery abhi ${telemetry.percentage} percent hai, aur phone $chargingText hai.",
                )
                recordAndAnnounceOutcome("CHECK_BATTERY", "Battery status", outcome, providerLabel, planSteps)
            }
            GojoActionType.OPEN_CONTACTS -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val outcome = automation.openContacts()
                recordAndAnnounceOutcome("OPEN_CONTACTS", "Contacts", outcome, providerLabel, planSteps)
            }
            GojoActionType.READ_DATE_TIME -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val dateTime = automation.readCurrentDateTime()
                val outcome = AutomationOutcome.Success(
                    message = dateTime,
                    spokenSummary = "Sir, abhi time aur date hai: $dateTime.",
                )
                recordAndAnnounceOutcome("READ_DATE_TIME", "Date & Time", outcome, providerLabel, planSteps)
            }
            GojoActionType.OPEN_SETTINGS -> {
                _pipelineStage.value = PipelineStage.ACTION_EXECUTION
                val outcome = automation.openSettingsScreen(tool.settingsTarget)
                recordAndAnnounceOutcome("OPEN_SETTINGS", tool.settingsTarget, outcome, providerLabel, planSteps)
            }
            GojoActionType.NONE -> Unit
        }
    }

    private suspend fun handleCallPlan(
        tool: GojoToolCall,
        planSteps: List<String>,
        retryAfterPermission: Boolean,
    ) {
        if (tool.phoneNumber.isNotBlank()) {
            prepareCallConfirmation(
                name = tool.contactQuery.ifBlank { tool.phoneNumber },
                number = tool.phoneNumber,
                planSteps = planSteps,
            )
            return
        }

        if (!automation.hasReadContactsPermission()) {
            if (!retryAfterPermission) {
                pendingDeferredToolCall = tool
                pendingDeferredPlanSteps = planSteps
                _permissionEvents.tryEmit(PermissionPromptEvent.RequestContacts)
                val askMsg = "Sir, '${tool.contactQuery}' ka number dhoondhne ke liye Contacts permission allow kijiye."
                _messages.update { it + ChatMessage(isUser = false, text = askMsg, planSteps = planSteps) }
                speakReply(askMsg)
                return
            } else {
                _pendingAction.value = PendingActionCard.ManualNumberEntry(
                    originalAction = GojoActionType.CALL_CONTACT,
                    contactQuery = tool.contactQuery,
                    messageBody = "",
                    reason = "Contacts permission was not granted. Enter number manually to continue.",
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                return
            }
        }

        val candidates = automation.findContacts(tool.contactQuery)
        when {
            candidates.isEmpty() -> {
                _pendingAction.value = PendingActionCard.ManualNumberEntry(
                    originalAction = GojoActionType.CALL_CONTACT,
                    contactQuery = tool.contactQuery,
                    messageBody = "",
                    reason = "No contact matched '${tool.contactQuery}'. Enter phone number directly.",
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                val msg = "Sir, contacts mein '${tool.contactQuery}' nahi mila. Aap number enter kar sakte hain."
                _messages.update { it + ChatMessage(isUser = false, text = msg) }
                speakReply(msg)
            }
            candidates.size == 1 -> {
                val chosen = candidates.first()
                prepareCallConfirmation(chosen.displayName, chosen.phoneNumber)
            }
            else -> {
                _pendingAction.value = PendingActionCard.ContactDisambiguation(
                    originalAction = GojoActionType.CALL_CONTACT,
                    contactQuery = tool.contactQuery,
                    messageBody = "",
                    candidates = candidates,
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                val msg = "Sir, '${tool.contactQuery}' ke ${candidates.size} contacts mile hain. Kaunsa select karna hai?"
                _messages.update { it + ChatMessage(isUser = false, text = msg) }
                speakReply(msg)
            }
        }
    }

    private fun prepareCallConfirmation(
        name: String,
        number: String,
        planSteps: List<String> = emptyList(),
    ) {
        if (!automation.hasCallPhonePermission()) {
            _permissionEvents.tryEmit(PermissionPromptEvent.RequestCallPhone)
        }
        _pendingAction.value = PendingActionCard.CallConfirmation(
            contactName = name,
            phoneNumber = number,
            willUseDialerFallback = !automation.hasCallPhonePermission(),
        )
        _pipelineStage.value = PipelineStage.USER_CONFIRMATION
        val msg = "Sir, $name ($number) ko call karne ke liye approve kijiye."
        _messages.update { it + ChatMessage(isUser = false, text = msg, planSteps = planSteps) }
        speakReply(msg)
    }

    private suspend fun handleWhatsAppPlan(
        tool: GojoToolCall,
        planSteps: List<String>,
        retryAfterPermission: Boolean,
    ) {
        val draftBody = tool.messageBody.ifBlank { "Hi!" }
        if (tool.phoneNumber.isNotBlank()) {
            prepareWhatsAppConfirmation(
                name = tool.contactQuery.ifBlank { tool.phoneNumber },
                number = tool.phoneNumber,
                messageBody = draftBody,
                planSteps = planSteps,
            )
            return
        }

        if (!automation.hasReadContactsPermission()) {
            if (!retryAfterPermission) {
                pendingDeferredToolCall = tool
                pendingDeferredPlanSteps = planSteps
                _permissionEvents.tryEmit(PermissionPromptEvent.RequestContacts)
                val askMsg = "Sir, '${tool.contactQuery}' ko WhatsApp karne ke liye Contacts permission allow kijiye."
                _messages.update { it + ChatMessage(isUser = false, text = askMsg, planSteps = planSteps) }
                speakReply(askMsg)
                return
            } else {
                _pendingAction.value = PendingActionCard.ManualNumberEntry(
                    originalAction = GojoActionType.WHATSAPP_MESSAGE,
                    contactQuery = tool.contactQuery,
                    messageBody = draftBody,
                    reason = "Contacts permission was not granted. Enter recipient number or open WhatsApp chooser.",
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                return
            }
        }

        val candidates = automation.findContacts(tool.contactQuery)
        when {
            candidates.isEmpty() -> {
                _pendingAction.value = PendingActionCard.ManualNumberEntry(
                    originalAction = GojoActionType.WHATSAPP_MESSAGE,
                    contactQuery = tool.contactQuery,
                    messageBody = draftBody,
                    reason = "No contact matched '${tool.contactQuery}'. Enter recipient number or leave blank to pick in WhatsApp.",
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                val msg = "Sir, '${tool.contactQuery}' contact nahi mila. Number enter karein ya WhatsApp mein contact choose karein."
                _messages.update { it + ChatMessage(isUser = false, text = msg) }
                speakReply(msg)
            }
            candidates.size == 1 -> {
                val chosen = candidates.first()
                prepareWhatsAppConfirmation(chosen.displayName, chosen.phoneNumber, draftBody)
            }
            else -> {
                _pendingAction.value = PendingActionCard.ContactDisambiguation(
                    originalAction = GojoActionType.WHATSAPP_MESSAGE,
                    contactQuery = tool.contactQuery,
                    messageBody = draftBody,
                    candidates = candidates,
                )
                _pipelineStage.value = PipelineStage.USER_CONFIRMATION
                val msg = "Sir, '${tool.contactQuery}' ke ${candidates.size} contacts mile. Sahi contact choose kijiye."
                _messages.update { it + ChatMessage(isUser = false, text = msg) }
                speakReply(msg)
            }
        }
    }

    private fun prepareWhatsAppConfirmation(
        name: String,
        number: String,
        messageBody: String,
        planSteps: List<String> = emptyList(),
    ) {
        _pendingAction.value = PendingActionCard.WhatsAppConfirmation(
            contactName = name,
            phoneNumber = number,
            messageBody = messageBody,
        )
        _pipelineStage.value = PipelineStage.USER_CONFIRMATION
        val msg = "Sir, $name ke liye WhatsApp message ready hai. Preview check karke confirm kijiye."
        _messages.update { it + ChatMessage(isUser = false, text = msg, planSteps = planSteps) }
        speakReply(msg)
    }

    fun selectDisambiguatedContact(candidate: ContactCandidate) {
        val pending = _pendingAction.value as? PendingActionCard.ContactDisambiguation ?: return
        when (pending.originalAction) {
            GojoActionType.CALL_CONTACT -> prepareCallConfirmation(candidate.displayName, candidate.phoneNumber)
            GojoActionType.WHATSAPP_MESSAGE -> prepareWhatsAppConfirmation(
                candidate.displayName,
                candidate.phoneNumber,
                pending.messageBody,
            )
            else -> _pendingAction.value = null
        }
    }

    fun submitManualNumber(number: String, editedMessage: String) {
        val pending = _pendingAction.value as? PendingActionCard.ManualNumberEntry ?: return
        when (pending.originalAction) {
            GojoActionType.CALL_CONTACT -> {
                if (number.isBlank()) return
                prepareCallConfirmation(pending.contactQuery.ifBlank { number }, number)
            }
            GojoActionType.WHATSAPP_MESSAGE -> {
                prepareWhatsAppConfirmation(
                    pending.contactQuery.ifBlank { "WhatsApp Contact" },
                    number,
                    editedMessage.ifBlank { pending.messageBody },
                )
            }
            else -> _pendingAction.value = null
        }
    }

    fun confirmCall(card: PendingActionCard.CallConfirmation) {
        _pendingAction.value = null
        _pipelineStage.value = PipelineStage.ACTION_EXECUTION
        val outcome = automation.executeApprovedCall(card.contactName, card.phoneNumber)
        viewModelScope.launch {
            recordAndAnnounceOutcome("CALL_CONTACT", card.contactName, outcome, "GOJO AUTOMATION")
        }
    }

    fun confirmWhatsApp(card: PendingActionCard.WhatsAppConfirmation, editedBody: String) {
        _pendingAction.value = null
        _pipelineStage.value = PipelineStage.ACTION_EXECUTION
        val outcome = automation.openWhatsAppDraft(card.contactName, card.phoneNumber, editedBody)
        viewModelScope.launch {
            recordAndAnnounceOutcome("WHATSAPP_MESSAGE", card.contactName, outcome, "GOJO AUTOMATION")
        }
    }

    fun playYouTubeVideo(video: YouTubeVideoResult) {
        _pendingAction.value = null
        _pipelineStage.value = PipelineStage.ACTION_EXECUTION
        val outcome = automation.playYouTubeVideo(video)
        viewModelScope.launch {
            recordAndAnnounceOutcome("YOUTUBE_PLAY", video.title, outcome, "GOJO AUTOMATION")
        }
    }

    fun openYouTubeSearchExternal(query: String) {
        _pendingAction.value = null
        _pipelineStage.value = PipelineStage.ACTION_EXECUTION
        val outcome = automation.openYouTubeSearchExternal(query)
        viewModelScope.launch {
            recordAndAnnounceOutcome("YOUTUBE_SEARCH", query, outcome, "GOJO AUTOMATION")
        }
    }

    fun openCalendarForReminder(title: String) {
        val outcome = automation.openCalendarReminder(title)
        viewModelScope.launch {
            recordAndAnnounceOutcome("CALENDAR_REMINDER", title, outcome, "GOJO AUTOMATION")
        }
    }

    fun cancelPendingAction() {
        _pendingAction.value = null
        _pipelineStage.value = PipelineStage.IDLE
        val msg = "Cancelled, sir."
        _messages.update { it + ChatMessage(isUser = false, text = msg) }
        speakReply(msg)
    }

    private suspend fun recordAndAnnounceOutcome(
        actionType: String,
        commandSummary: String,
        outcome: AutomationOutcome,
        providerLabel: String,
        planSteps: List<String> = emptyList(),
    ) {
        _pipelineStage.value = PipelineStage.RESULT_VERIFICATION
        when (outcome) {
            is AutomationOutcome.Success -> {
                logCommand(commandSummary, actionType, outcome.message, true, providerLabel)
                _messages.update {
                    it + ChatMessage(
                        isUser = false,
                        text = outcome.spokenSummary,
                        planSteps = planSteps,
                        providerTag = providerLabel,
                        verificationBadge = "Verified • ${outcome.message}",
                        isVerifiedSuccess = true,
                    )
                }
                speakReply(outcome.spokenSummary)
            }
            is AutomationOutcome.Failed -> {
                logCommand(commandSummary, actionType, outcome.message, false, providerLabel)
                _messages.update {
                    it + ChatMessage(
                        isUser = false,
                        text = outcome.spokenSummary,
                        planSteps = planSteps,
                        providerTag = providerLabel,
                        verificationBadge = "Not Completed • ${outcome.message}",
                        isVerifiedSuccess = false,
                    )
                }
                speakReply(outcome.spokenSummary)
            }
        }
    }

    private suspend fun logCommand(
        userCommand: String,
        actionType: String,
        outcomeSummary: String,
        verifiedSuccess: Boolean,
        providerUsed: String,
    ) {
        dao.insertCommandLog(
            CommandLogEntity(
                userCommand = userCommand,
                actionType = actionType,
                outcomeSummary = outcomeSummary,
                verifiedSuccess = verifiedSuccess,
                providerUsed = providerUsed,
            ),
        )
    }

    private fun speakReply(text: String) {
        if (settings.value.autoSpeakEnabled) {
            _pipelineStage.value = PipelineStage.GOJO_VOICE_RESPONSE
            voiceEngine.speak(text)
        } else {
            _pipelineStage.value = if (_pendingAction.value != null) {
                PipelineStage.USER_CONFIRMATION
            } else {
                PipelineStage.IDLE
            }
        }
    }

    private fun buildDeviceContextSummary(): String {
        val battery = automation.readBatteryTelemetry()
        _batteryTelemetry.value = battery
        val dateTime = automation.readCurrentDateTime()
        return "LocalTime=$dateTime | Battery=${battery.percentage}% (charging=${battery.isCharging}) | ContactsPerm=${automation.hasReadContactsPermission()} | CallPerm=${automation.hasCallPhonePermission()}"
    }

    // Settings updates
    fun updateProviderMode(mode: AiProviderMode) = viewModelScope.launch {
        settingsStore.updateProviderMode(mode)
    }

    fun saveGrokBackendConfig(url: String, model: String, token: String) = viewModelScope.launch {
        settingsStore.updateGrokBackendConfig(url, model, token)
    }

    fun setWakeWordEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setWakeWordEnabled(enabled)
        if (!enabled && voiceEngine.listeningMode.value == ListeningMode.WAKE_STANDBY) {
            voiceEngine.stopListening()
        }
    }

    fun setContinuousModeEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setContinuousModeEnabled(enabled)
    }

    fun setAutoSpeakEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setAutoSpeakEnabled(enabled)
    }

    fun setSpeechLanguage(mode: SpeechLanguageMode) = viewModelScope.launch {
        settingsStore.setSpeechLanguage(mode)
    }

    fun setVoicePitch(pitch: Float) = viewModelScope.launch {
        settingsStore.setVoicePitch(pitch)
    }

    fun setVoiceRate(rate: Float) = viewModelScope.launch {
        settingsStore.setVoiceRate(rate)
    }

    fun testGojoVoice() {
        voiceEngine.speak("Yes sir! Gojo is online and ready for today's mission.")
    }

    fun toggleReminderDone(reminder: ReminderEntity) = viewModelScope.launch {
        dao.setReminderCompleted(reminder.id, !reminder.isCompleted)
    }

    fun deleteReminder(reminder: ReminderEntity) = viewModelScope.launch {
        dao.deleteReminder(reminder.id)
    }

    fun clearLogs() = viewModelScope.launch {
        dao.clearCommandLogs()
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
