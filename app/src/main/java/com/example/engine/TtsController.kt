package com.example.engine

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class TtsState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val currentSentenceIndex: Int = 0,
    val isVietnameseAvailable: Boolean = true,
    val engineLabel: String = "Đang khởi tạo giọng đọc...",
    val errorMessage: String? = null
)

class TtsController(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private val sessionCounter = AtomicLong(0L)
    private var activeSentences: List<String> = emptyList()
    private var activeLocaleTag: String = "vi-VN"
    private var activeRate: Float = 1.0f
    private var activePitch: Float = 1.0f
    private var onPageCompletedCallback: (() -> Unit)? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isSpeaking) {
                    pause()
                }
            }
        }
    }

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@post
                    val viLocale = Locale("vi", "VN")
                    val viAvailability = engine.isLanguageAvailable(viLocale)
                    val isViOk = viAvailability >= TextToSpeech.LANG_AVAILABLE

                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )

                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            val parsed = parseUtteranceId(utteranceId) ?: return
                            if (parsed.first != sessionCounter.get()) return
                            mainHandler.post {
                                _state.update {
                                    it.copy(
                                        isSpeaking = true,
                                        isPaused = false,
                                        currentSentenceIndex = parsed.second,
                                        errorMessage = null
                                    )
                                }
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            val parsed = parseUtteranceId(utteranceId) ?: return
                            if (parsed.first != sessionCounter.get()) return
                            val nextIndex = parsed.second + 1
                            mainHandler.post {
                                if (parsed.first != sessionCounter.get()) return@post
                                if (nextIndex < activeSentences.size) {
                                    speakSingleIndex(parsed.first, nextIndex)
                                } else {
                                    _state.update {
                                        it.copy(isSpeaking = false, isPaused = false)
                                    }
                                    abandonAudioFocus()
                                    onPageCompletedCallback?.invoke()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            handleError(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            handleError(utteranceId)
                        }

                        private fun handleError(utteranceId: String?) {
                            val parsed = parseUtteranceId(utteranceId) ?: return
                            if (parsed.first != sessionCounter.get()) return
                            mainHandler.post {
                                _state.update {
                                    it.copy(
                                        isSpeaking = false,
                                        isPaused = true,
                                        errorMessage = "Không thể phát giọng đọc. Hãy kiểm tra gói giọng nói trên máy."
                                    )
                                }
                                abandonAudioFocus()
                            }
                        }
                    })

                    val defaultEnginePkg = engine.defaultEngine ?: ""
                    val engineName = when {
                        defaultEnginePkg.contains("google", ignoreCase = true) -> "Google Speech Services"
                        defaultEnginePkg.contains("samsung", ignoreCase = true) -> "Samsung TTS"
                        defaultEnginePkg.isNotBlank() -> defaultEnginePkg.substringAfterLast('.')
                        else -> "TTS Hệ thống"
                    }

                    _state.update {
                        it.copy(
                            isReady = true,
                            isVietnameseAvailable = isViOk,
                            engineLabel = engineName,
                            errorMessage = null
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            isReady = false,
                            isVietnameseAvailable = false,
                            engineLabel = "Chưa có bộ đọc TTS",
                            errorMessage = "Không khởi tạo được bộ đọc Văn bản thành giọng nói trên thiết bị."
                        )
                    }
                }
            }
        }
    }

    fun refreshVoiceAvailability() {
        val engine = tts ?: return
        val viAvailability = engine.isLanguageAvailable(Locale("vi", "VN"))
        _state.update {
            it.copy(isVietnameseAvailable = viAvailability >= TextToSpeech.LANG_AVAILABLE)
        }
    }

    fun speakSentences(
        sentences: List<String>,
        startIndex: Int,
        localeTag: String,
        rate: Float,
        pitch: Float,
        onPageCompleted: () -> Unit
    ) {
        if (sentences.isEmpty()) return
        val engine = tts
        if (engine == null || !_state.value.isReady) {
            _state.update {
                it.copy(errorMessage = "Bộ đọc giọng nói chưa sẵn sàng.")
            }
            return
        }

        val safeStart = startIndex.coerceIn(0, sentences.lastIndex)
        activeSentences = sentences
        activeLocaleTag = localeTag
        activeRate = rate
        activePitch = pitch
        onPageCompletedCallback = onPageCompleted

        applyLanguageAndProsody(engine, localeTag, rate, pitch)
        requestAudioFocus()

        val sessionId = sessionCounter.incrementAndGet()
        _state.update {
            it.copy(
                isSpeaking = true,
                isPaused = false,
                currentSentenceIndex = safeStart,
                errorMessage = null
            )
        }
        speakSingleIndex(sessionId, safeStart)
    }

    fun speakSample(text: String, localeTag: String, rate: Float, pitch: Float) {
        val engine = tts ?: return
        if (!_state.value.isReady) return
        activeSentences = listOf(text)
        activeLocaleTag = localeTag
        activeRate = rate
        activePitch = pitch
        onPageCompletedCallback = null

        applyLanguageAndProsody(engine, localeTag, rate, pitch)
        requestAudioFocus()
        val sessionId = sessionCounter.incrementAndGet()
        _state.update { it.copy(isSpeaking = true, isPaused = false, errorMessage = null) }
        speakSingleIndex(sessionId, 0)
    }

    fun pause() {
        sessionCounter.incrementAndGet()
        tts?.stop()
        abandonAudioFocus()
        _state.update {
            it.copy(isSpeaking = false, isPaused = true)
        }
    }

    fun stop() {
        sessionCounter.incrementAndGet()
        tts?.stop()
        abandonAudioFocus()
        _state.update {
            it.copy(isSpeaking = false, isPaused = false, currentSentenceIndex = 0)
        }
    }

    fun updateProsodyIfNeeded(rate: Float, pitch: Float, localeTag: String) {
        activeRate = rate
        activePitch = pitch
        activeLocaleTag = localeTag
        val engine = tts ?: return
        if (_state.value.isSpeaking && activeSentences.isNotEmpty()) {
            val resumeIndex = _state.value.currentSentenceIndex
            val callback = onPageCompletedCallback ?: {}
            speakSentences(activeSentences, resumeIndex, localeTag, rate, pitch, callback)
        } else {
            applyLanguageAndProsody(engine, localeTag, rate, pitch)
        }
    }

    private fun speakSingleIndex(sessionId: Long, index: Int) {
        val engine = tts ?: return
        if (index !in activeSentences.indices) return
        val utteranceId = "${sessionId}_$index"
        val text = activeSentences[index]
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private fun applyLanguageAndProsody(
        engine: TextToSpeech,
        localeTag: String,
        rate: Float,
        pitch: Float
    ) {
        val desiredLocale = when (localeTag) {
            "vi-VN" -> Locale("vi", "VN")
            "en-US" -> Locale.US
            else -> Locale.getDefault()
        }
        val availability = engine.isLanguageAvailable(desiredLocale)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = desiredLocale
        } else {
            val vi = Locale("vi", "VN")
            if (engine.isLanguageAvailable(vi) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = vi
            } else {
                engine.language = Locale.getDefault()
            }
        }
        engine.setSpeechRate(rate.coerceIn(0.6f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.7f, 1.4f))
    }

    private fun parseUtteranceId(utteranceId: String?): Pair<Long, Int>? {
        if (utteranceId.isNullOrBlank()) return null
        val parts = utteranceId.split("_")
        if (parts.size != 2) return null
        val session = parts[0].toLongOrNull() ?: return null
        val index = parts[1].toIntOrNull() ?: return null
        return session to index
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { audioFocusRequest = it }
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusChangeListener)
        }
    }

    fun release() {
        sessionCounter.incrementAndGet()
        abandonAudioFocus()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        fun openTtsSettings(context: Context) {
            val intents = listOf(
                Intent("com.android.settings.TTS_SETTINGS"),
                Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
                Intent(android.provider.Settings.ACTION_SETTINGS)
            )
            for (intent in intents) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return
                }
            }
        }
    }
}
