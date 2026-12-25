package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.localization.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

private const val TAG = "MultiLangTts"

class MultiLanguageTtsManager(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastStatusMessage = MutableStateFlow<String?>(null)
    val lastStatusMessage: StateFlow<String?> = _lastStatusMessage.asStateFlow()

    private var pendingSpeak: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.setSpeechRate(0.9f) // Slightly slower, clearer pace for seniors
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                    }
                })
                pendingSpeak?.invoke()
                pendingSpeak = null
            } else {
                Log.w(TAG, "TextToSpeech init failed with status=$status")
                _lastStatusMessage.value = "Voice engine unavailable on this device."
            }
        }
    }

    fun speak(text: String, language: AppLanguage, onDone: (() -> Unit)? = null) {
        val block: () -> Unit = {
            val engine = tts
            if (engine != null && isReady) {
                val langResult = engine.setLanguage(language.ttsLocale)
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    _lastStatusMessage.value =
                        "${language.englishLabel} voice pack not installed on device; using default voice."
                    engine.setLanguage(AppLanguage.ENGLISH.ttsLocale)
                } else {
                    _lastStatusMessage.value = null
                }

                val utteranceId = UUID.randomUUID().toString()
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(id: String?) {
                        if (id == utteranceId) {
                            _isSpeaking.value = false
                            onDone?.invoke()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) {
                            _isSpeaking.value = false
                            onDone?.invoke()
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId) {
                            _isSpeaking.value = false
                            onDone?.invoke()
                        }
                    }
                })
                val params = Bundle()
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (res == TextToSpeech.ERROR) {
                    _isSpeaking.value = false
                    onDone?.invoke()
                }
            } else {
                onDone?.invoke()
            }
        }

        if (isReady) {
            block()
        } else {
            pendingSpeak = block
        }
    }

    fun stop() {
        pendingSpeak = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
