package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "TtsManager"
private const val GEMINI_TTS_MODEL = "gemini-3.1-flash-tts-preview"

@OptIn(PublicPreviewAPI::class)
class TtsManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var isUzbekLocalSupported = false
    private var pendingLanguageTag: String? = "uz-UZ"
    private var onCompleteCallback: (() -> Unit)? = null

    private var activeSpeechJob: Job? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMediaPlayer: MediaPlayer? = null

    private val geminiTtsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = GEMINI_TTS_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(voice = Voice("Kore"))
            }
        )
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            applyUzbekTtsLanguage(pendingLanguageTag)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    onCompleteCallback?.invoke()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onCompleteCallback?.invoke()
                }
            })
        } else {
            Log.w(TAG, "TextToSpeech init failed with status=$status")
        }
    }

    fun setLanguageTag(languageTag: String?) {
        pendingLanguageTag = languageTag ?: "uz-UZ"
        if (!isReady) return
        applyUzbekTtsLanguage(pendingLanguageTag)
    }

    private fun applyUzbekTtsLanguage(preferredTag: String?) {
        val engine = tts ?: return
        val uzbekLocales = listOf(
            Locale.forLanguageTag(preferredTag ?: "uz-UZ"),
            Locale.forLanguageTag("uz-UZ"),
            Locale("uz")
        )

        for (locale in uzbekLocales) {
            val availability = engine.isLanguageAvailable(locale)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                val res = engine.setLanguage(locale)
                if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    isUzbekLocalSupported = true
                    return
                }
            }
        }
        isUzbekLocalSupported = false
        Log.w(TAG, "Local Uzbek TTS voice is not installed on this device; will use Gemini Uzbek TTS.")
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            onDone?.invoke()
            return
        }

        stopPlaybackOnly()
        onCompleteCallback = onDone

        // Always prefer Gemini TTS when local Uzbek TTS is absent (such as on Android Emulator Preview),
        // or for long natural AI responses; never fall back to English en-US TTS.
        if (isReady && isUzbekLocalSupported && cleanText.length <= 120) {
            speakWithAndroidTts(cleanText)
            return
        }

        activeSpeechJob = scope.launch {
            val playedByGemini = speakWithGeminiTts(cleanText.take(600))
            if (!playedByGemini) {
                if (isReady && isUzbekLocalSupported) {
                    speakWithAndroidTts(cleanText)
                } else {
                    onCompleteCallback?.invoke()
                }
            } else {
                onCompleteCallback?.invoke()
            }
        }
    }

    private fun speakWithAndroidTts(text: String) {
        val engine = tts
        if (!isReady || engine == null) {
            onCompleteCallback?.invoke()
            return
        }
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(text.take(600), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    private suspend fun speakWithGeminiTts(text: String): Boolean {
        return try {
            val response = withTimeout(30_000L) {
                withContext(Dispatchers.IO) {
                    geminiTtsModel.generateContent(text)
                }
            }
            val audioPart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<InlineDataPart>()
                ?.firstOrNull()
                ?: return false

            val audioBytes = audioPart.inlineData
            val mimeType = audioPart.mimeType.lowercase()
            if (audioBytes.isEmpty()) return false

            withContext(Dispatchers.IO) {
                if (mimeType.contains("pcm") || mimeType.contains("l16")) {
                    val sampleRate = parseSampleRate(mimeType) ?: 24000
                    playPcmBytes(audioBytes, sampleRate)
                } else {
                    playEncodedAudio(audioBytes, mimeType)
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS failed", e)
            false
        }
    }

    private fun parseSampleRate(mimeType: String): Int? {
        val match = Regex("rate=(\\d+)").find(mimeType)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun playPcmBytes(pcmBytes: ByteArray, sampleRate: Int) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcmBytes.size)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        activeAudioTrack = track
        track.write(pcmBytes, 0, pcmBytes.size)
        track.play()

        val durationMs = ((pcmBytes.size / 2.0) / sampleRate * 1000.0).toLong().coerceAtLeast(250L)
        try {
            Thread.sleep(durationMs + 150L)
        } catch (_: InterruptedException) {
            // Interrupted when stopped
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (activeAudioTrack === track) activeAudioTrack = null
        }
    }

    private fun playEncodedAudio(bytes: ByteArray, mimeType: String) {
        val ext = when {
            mimeType.contains("wav") -> "wav"
            mimeType.contains("ogg") -> "ogg"
            else -> "mp3"
        }
        val tempFile = File.createTempFile("voicepilot_tts_", ".$ext", context.cacheDir)
        try {
            tempFile.writeBytes(bytes)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(tempFile.absolutePath)
                prepare()
                start()
            }
            activeMediaPlayer = player
            while (player.isPlaying) {
                Thread.sleep(80L)
            }
            runCatching { player.release() }
            if (activeMediaPlayer === player) activeMediaPlayer = null
        } finally {
            tempFile.delete()
        }
    }

    fun stop() {
        stopPlaybackOnly()
        onCompleteCallback = null
    }

    private fun stopPlaybackOnly() {
        activeSpeechJob?.cancel()
        activeSpeechJob = null
        runCatching { tts?.stop() }
        runCatching {
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
        runCatching {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        }
        activeMediaPlayer = null
    }

    fun shutdown() {
        stop()
        scope.cancel()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
