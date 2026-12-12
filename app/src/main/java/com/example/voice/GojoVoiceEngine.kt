package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.SpeechLanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "GojoVoiceEngine"

enum class ListeningMode {
    OFF,
    WAKE_STANDBY,
    ACTIVE_COMMAND,
}

class GojoVoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private var currentLanguageMode = SpeechLanguageMode.AUTO
    private var currentPitch = 0.86f
    private var currentRate = 1.02f

    private var onCommandRecognized: ((String) -> Unit)? = null
    private var onWakeWordOnlyDetected: (() -> Unit)? = null
    private var onSpeechFinished: ((String) -> Unit)? = null
    private var onVoiceError: ((String) -> Unit)? = null
    private var onTtsReadyCallback: (() -> Unit)? = null

    private val _listeningMode = MutableStateFlow(ListeningMode.OFF)
    val listeningMode: StateFlow<ListeningMode> = _listeningMode.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _recognizerAvailable = MutableStateFlow(SpeechRecognizer.isRecognitionAvailable(context))
    val recognizerAvailable: StateFlow<Boolean> = _recognizerAvailable.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Default Male Profile")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    private var shouldRestartWakeStandby = false
    private var consecutiveStandbyErrors = 0

    fun initialize(
        onCommand: (String) -> Unit,
        onWakeWordOnly: () -> Unit,
        onTtsDone: (String) -> Unit,
        onError: (String) -> Unit,
        onTtsReady: (() -> Unit)? = null,
    ) {
        onCommandRecognized = onCommand
        onWakeWordOnlyDetected = onWakeWordOnly
        onSpeechFinished = onTtsDone
        onVoiceError = onError
        onTtsReadyCallback = onTtsReady

        initTts()
    }

    private fun initTts() {
        if (textToSpeech != null) return
        textToSpeech = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyVoiceProfile()
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        mainHandler.post {
                            onSpeechFinished?.invoke(utteranceId.orEmpty())
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        mainHandler.post {
                            onSpeechFinished?.invoke(utteranceId.orEmpty())
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        mainHandler.post {
                            onSpeechFinished?.invoke(utteranceId.orEmpty())
                        }
                    }
                })
                mainHandler.post {
                    onTtsReadyCallback?.invoke()
                }
            } else {
                Log.e(TAG, "TextToSpeech initialization failed with status=$status")
            }
        }
    }

    fun updateVoiceConfig(
        languageMode: SpeechLanguageMode,
        pitch: Float,
        rate: Float,
    ) {
        currentLanguageMode = languageMode
        currentPitch = pitch
        currentRate = rate
        if (ttsReady) {
            applyVoiceProfile()
        }
    }

    private fun applyVoiceProfile() {
        val tts = textToSpeech ?: return
        val targetLocale = when (currentLanguageMode) {
            SpeechLanguageMode.HINDI -> Locale.forLanguageTag("hi-IN")
            SpeechLanguageMode.ENGLISH, SpeechLanguageMode.AUTO -> Locale.forLanguageTag("en-IN")
        }
        val langResult = tts.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.US)
        }
        selectDeepMaleVoice(tts, targetLocale)
        tts.setPitch(currentPitch)
        tts.setSpeechRate(currentRate)
    }

    private fun selectDeepMaleVoice(tts: TextToSpeech, preferredLocale: Locale) {
        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        if (voices.isEmpty()) return

        val maleHints = listOf("male", "-iom", "-iob", "-eng", "-rjs", "-sfg", "-tpf", "#male", "wavenet-b", "wavenet-d", "neural2-b", "neural2-d", "network")
        val femaleHints = listOf("female", "#female", "-iof", "-sfb", "wavenet-a", "wavenet-c", "neural2-a", "neural2-c")

        val scored = voices
            .filter { !it.isNetworkConnectionRequired || it.quality >= Voice.QUALITY_NORMAL }
            .sortedByDescending { voice ->
                var score = 0
                val name = voice.name.lowercase(Locale.ROOT)
                if (voice.locale.language == preferredLocale.language) score += 40
                if (voice.locale.country == preferredLocale.country) score += 20
                if (voice.locale.language == "en") score += 10
                if (maleHints.any { it in name }) score += 30
                if (femaleHints.any { it in name }) score -= 25
                if (voice.quality >= Voice.QUALITY_HIGH) score += 10
                score
            }

        val chosen = scored.firstOrNull()
        if (chosen != null) {
            runCatching { tts.voice = chosen }
            _activeVoiceLabel.value = "${chosen.locale.displayLanguage} (${chosen.name.takeLast(12)})"
        }
    }

    fun speak(text: String, utteranceId: String = UUID.randomUUID().toString()) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        // Stop active recognizer while speaking to prevent microphone echo loops on single-mic devices.
        stopListeningInternal(clearPendingRestart = false)

        val tts = textToSpeech
        if (tts == null || !ttsReady) {
            _isSpeaking.value = false
            onSpeechFinished?.invoke(utteranceId)
            return
        }

        val hasDevanagari = cleanText.any { it in '\u0900'..'\u097F' }
        val targetLocale = if (hasDevanagari || currentLanguageMode == SpeechLanguageMode.HINDI) {
            Locale.forLanguageTag("hi-IN")
        } else {
            Locale.forLanguageTag("en-IN")
        }

        runCatching {
            val res = tts.setLanguage(targetLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.US)
            }
            selectDeepMaleVoice(tts, targetLocale)
            tts.setPitch(currentPitch)
            tts.setSpeechRate(currentRate)
            _isSpeaking.value = true
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.onFailure { err ->
            Log.e(TAG, "TTS speak error", err)
            _isSpeaking.value = false
            onSpeechFinished?.invoke(utteranceId)
        }
    }

    fun stopSpeaking() {
        runCatching { textToSpeech?.stop() }
        _isSpeaking.value = false
    }

    fun startActiveListening() {
        mainHandler.post {
            stopSpeaking()
            shouldRestartWakeStandby = false
            startRecognizer(ListeningMode.ACTIVE_COMMAND)
        }
    }

    fun startWakeWordStandby() {
        mainHandler.post {
            if (_isSpeaking.value) return@post
            shouldRestartWakeStandby = true
            startRecognizer(ListeningMode.WAKE_STANDBY)
        }
    }

    fun stopListening() {
        mainHandler.post {
            shouldRestartWakeStandby = false
            stopListeningInternal(clearPendingRestart = true)
        }
    }

    private fun stopListeningInternal(clearPendingRestart: Boolean) {
        if (clearPendingRestart) {
            shouldRestartWakeStandby = false
        }
        _listeningMode.value = ListeningMode.OFF
        _audioLevel.value = 0f
        _partialTranscript.value = ""
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun startRecognizer(mode: ListeningMode) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _recognizerAvailable.value = false
            _listeningMode.value = ListeningMode.OFF
            if (mode == ListeningMode.ACTIVE_COMMAND) {
                onVoiceError?.invoke("Speech recognition service unavailable on this device. You can type commands below.")
            }
            return
        }
        _recognizerAvailable.value = true

        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        _listeningMode.value = mode
        _partialTranscript.value = ""

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _audioLevel.value = 0.12f
            }

            override fun onBeginningOfSpeech() {
                _audioLevel.value = 0.35f
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                _audioLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _audioLevel.value = 0.1f
            }

            override fun onError(error: Int) {
                val currentMode = _listeningMode.value
                _audioLevel.value = 0f
                _partialTranscript.value = ""
                if (currentMode == ListeningMode.WAKE_STANDBY && shouldRestartWakeStandby) {
                    val isLangUnsupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                        error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                    val fatalError = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || isLangUnsupported
                    if (fatalError) {
                        shouldRestartWakeStandby = false
                        _listeningMode.value = ListeningMode.OFF
                        onVoiceError?.invoke("Wake word paused: check microphone or speech language support.")
                        return
                    }
                    consecutiveStandbyErrors++
                    val retryDelay = when {
                        error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 350L
                        consecutiveStandbyErrors >= 4 -> 3_000L
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1_200L
                        else -> 800L
                    }
                    if (consecutiveStandbyErrors >= 8 &&
                        error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        shouldRestartWakeStandby = false
                        _listeningMode.value = ListeningMode.OFF
                        onVoiceError?.invoke("Wake word standby paused after repeated speech service errors.")
                        return
                    }
                    mainHandler.postDelayed({
                        if (shouldRestartWakeStandby && !_isSpeaking.value) {
                            startRecognizer(ListeningMode.WAKE_STANDBY)
                        }
                    }, retryDelay)
                    return
                }

                _listeningMode.value = ListeningMode.OFF
                if (currentMode == ListeningMode.ACTIVE_COMMAND) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null // quiet timeout
                        SpeechRecognizer.ERROR_AUDIO -> "Audio capture failed. Check microphone."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required for voice input."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition network timeout. Try typing or retry."
                        else -> "Voice recognition interrupted (code $error)."
                    }
                    if (message != null) {
                        onVoiceError?.invoke(message)
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                consecutiveStandbyErrors = 0
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val transcript = matches.firstOrNull()?.trim().orEmpty()
                val activeMode = _listeningMode.value
                _listeningMode.value = ListeningMode.OFF
                _audioLevel.value = 0f
                _partialTranscript.value = ""

                if (transcript.isBlank()) {
                    if (activeMode == ListeningMode.WAKE_STANDBY && shouldRestartWakeStandby) {
                        mainHandler.postDelayed({ startWakeWordStandby() }, 350L)
                    }
                    return
                }

                if (activeMode == ListeningMode.WAKE_STANDBY) {
                    handleWakeStandbyTranscript(transcript)
                } else {
                    val cleaned = stripOptionalWakePrefix(transcript)
                    if (cleaned.isWakeOnly) {
                        onWakeWordOnlyDetected?.invoke()
                    } else {
                        onCommandRecognized?.invoke(cleaned.command)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguageMode.localeTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            if (mode == ListeningMode.WAKE_STANDBY) {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            } else {
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            }
        }

        runCatching {
            recognizer.startListening(intent)
        }.onFailure { err ->
            Log.e(TAG, "startListening failed", err)
            _listeningMode.value = ListeningMode.OFF
            if (mode == ListeningMode.ACTIVE_COMMAND) {
                onVoiceError?.invoke("Could not start microphone listener.")
            }
        }
    }

    private fun handleWakeStandbyTranscript(transcript: String) {
        val parsed = stripOptionalWakePrefix(transcript)
        if (parsed.matchedWakeWord) {
            shouldRestartWakeStandby = false
            if (parsed.isWakeOnly) {
                onWakeWordOnlyDetected?.invoke()
            } else {
                onCommandRecognized?.invoke(parsed.command)
            }
        } else if (shouldRestartWakeStandby) {
            mainHandler.postDelayed({ startWakeWordStandby() }, 300L)
        }
    }

    private data class WakeParseResult(
        val matchedWakeWord: Boolean,
        val isWakeOnly: Boolean,
        val command: String,
    )

    private fun stripOptionalWakePrefix(input: String): WakeParseResult {
        val normalized = input.trim()
        val wakeRegex = Regex(
            pattern = "^(?:hey|he|hi|ok|okay|yo|hello|सुनो|हे)?\\s*(?:gojo|go\\s*jo|gogo|jojo|गोजो)[,!?:.\\s-]*",
            option = RegexOption.IGNORE_CASE,
        )
        val match = wakeRegex.find(normalized)
        return if (match != null) {
            val remainder = normalized.substring(match.range.last + 1).trim()
            WakeParseResult(
                matchedWakeWord = true,
                isWakeOnly = remainder.isBlank(),
                command = remainder,
            )
        } else {
            WakeParseResult(
                matchedWakeWord = false,
                isWakeOnly = false,
                command = normalized,
            )
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        stopListeningInternal(clearPendingRestart = true)
        runCatching {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        textToSpeech = null
        ttsReady = false
    }
}
