package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface SpeechRecognitionState {
    data object Idle : SpeechRecognitionState
    data class Listening(
        val rmsLevel: Float = 0f,
        val partialTranscript: String = ""
    ) : SpeechRecognitionState

    data class Error(val message: String) : SpeechRecognitionState
}

class SpeechRecognizerManager(
    private val context: Context,
    private val onFinalTranscript: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<SpeechRecognitionState>(SpeechRecognitionState.Idle)
    val state: StateFlow<SpeechRecognitionState> = _state.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageTag: String?) {
        mainHandler.post {
            if (!isAvailable()) {
                _state.value = SpeechRecognitionState.Error(
                    "Qurilmada tizim ovoz tanish xizmati (Google Speech) topilmadi. Pastdagi maydondan yozib buyruq berishingiz mumkin."
                )
                return@post
            }

            destroyRecognizerInternal()

            val recognizer = runCatching {
                SpeechRecognizer.createSpeechRecognizer(context)
            }.getOrNull()

            if (recognizer == null) {
                _state.value = SpeechRecognitionState.Error(
                    "Mikrofon ovoz tanish xizmatini ishga tushirib bo‘lmadi."
                )
                return@post
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = SpeechRecognitionState.Listening(rmsLevel = 0.1f)
                }

                override fun onBeginningOfSpeech() {
                    val current = _state.value as? SpeechRecognitionState.Listening
                    _state.value = SpeechRecognitionState.Listening(
                        rmsLevel = 0.35f,
                        partialTranscript = current?.partialTranscript.orEmpty()
                    )
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.08f, 1f)
                    val current = _state.value as? SpeechRecognitionState.Listening
                    if (current != null) {
                        _state.value = current.copy(rmsLevel = normalized)
                    }
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    val current = _state.value as? SpeechRecognitionState.Listening
                    if (current != null) {
                        _state.value = current.copy(rmsLevel = 0.15f)
                    }
                }

                override fun onError(error: Int) {
                    val msg = mapErrorMessage(error)
                    _state.value = if (msg == null) {
                        SpeechRecognitionState.Idle
                    } else {
                        SpeechRecognitionState.Error(msg)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    _state.value = SpeechRecognitionState.Idle
                    if (best.isNotBlank()) {
                        onFinalTranscript(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    val current = _state.value as? SpeechRecognitionState.Listening
                    if (current != null && partial.isNotBlank()) {
                        _state.value = current.copy(partialTranscript = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            speechRecognizer = recognizer

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                val lang = languageTag ?: Locale.getDefault().toLanguageTag()
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            }

            _state.value = SpeechRecognitionState.Listening(rmsLevel = 0.1f)
            runCatching {
                recognizer.startListening(intent)
            }.onFailure {
                _state.value = SpeechRecognitionState.Error(
                    "Tinglashni boshlashda xatolik: ${it.localizedMessage}"
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            _state.value = SpeechRecognitionState.Idle
        }
    }

    fun clearError() {
        if (_state.value is SpeechRecognitionState.Error) {
            _state.value = SpeechRecognitionState.Idle
        }
    }

    fun destroy() {
        mainHandler.post {
            destroyRecognizerInternal()
            _state.value = SpeechRecognitionState.Idle
        }
    }

    private fun destroyRecognizerInternal() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun mapErrorMessage(errorCode: Int): String? {
        return when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Ovoz eshitilmadi, qayta urinib ko‘ring."
            SpeechRecognizer.ERROR_AUDIO -> "Mikrofon audio yozishda xatolik yuz berdi."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon ruxsati berilmagan."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Ovoz tanish uchun internet aloqasi kerak."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Ovoz tanish xizmati band, biroz kuting."
            SpeechRecognizer.ERROR_CLIENT -> null
            else -> "Ovozni tanib bo‘lmadi (kod: $errorCode)."
        }
    }
}
