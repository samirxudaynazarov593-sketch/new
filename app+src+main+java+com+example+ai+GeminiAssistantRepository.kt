package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAssistantRepo"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val REQUEST_TIMEOUT_MS = 60_000L

sealed interface AiRouteResult {
    data class Action(
        val action: String,
        val target: String?,
        val reply: String
    ) : AiRouteResult

    data class Answer(val reply: String) : AiRouteResult
    data class Error(val message: String) : AiRouteResult
}

sealed interface AiStreamChunk {
    data class Partial(val fullText: String) : AiStreamChunk
    data class Completed(val fullText: String) : AiStreamChunk
    data class Error(val message: String) : AiStreamChunk
}

class GeminiAssistantRepository {

    private val routerSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "intentType" to Schema.enumeration(
                    values = listOf("ACTION", "ANSWER"),
                    description = "ACTION if the user wants to open an app or control the phone, ANSWER if asking a general question or chatting."
                ),
                "action" to Schema.enumeration(
                    values = listOf(
                        "OPEN_APP",
                        "GO_BACK",
                        "GO_HOME",
                        "SCROLL_DOWN",
                        "SCROLL_UP",
                        "OPEN_NOTIFICATIONS",
                        "TAKE_SCREENSHOT",
                        "OPEN_WIFI",
                        "OPEN_BLUETOOTH",
                        "OPEN_SETTINGS",
                        "VOLUME_UP",
                        "VOLUME_DOWN",
                        "MUTE_VOLUME",
                        "FLASHLIGHT_ON",
                        "FLASHLIGHT_OFF",
                        "WEB_SEARCH",
                        "NONE"
                    ),
                    description = "Specific device action when intentType is ACTION, otherwise NONE."
                ),
                "target" to Schema.string(
                    description = "Installed app name for OPEN_APP or search query for WEB_SEARCH.",
                    nullable = true
                ),
                "reply" to Schema.string(
                    description = "Clear, concise response in the same language as the user's request (Uzbek by default if ambiguous)."
                )
            ),
            optionalProperties = listOf("target")
        )
    }

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routerSchema
                temperature = 0.4f
            }
        )
    }

    private val conversationalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.7f
            }
        )
    }

    suspend fun routeOrAnswer(
        userText: String,
        installedAppNames: List<String>,
        accessibilityActive: Boolean
    ): AiRouteResult {
        val appsSummary = if (installedAppNames.isEmpty()) {
            "none listed"
        } else {
            installedAppNames.take(45).joinToString(", ")
        }

        val prompt = """
            You are VoicePilot, a helpful Android voice control and Gemini AI assistant.
            The user spoke or typed: "$userText"
            Installed apps on device: [$appsSummary]
            Accessibility Service enabled: $accessibilityActive

            Rules:
            1. If the user asks to open an app (even indirectly, e.g., "Telegramni ochib ber", "menga Telegram kerak"), set intentType="ACTION", action="OPEN_APP", and target to the matching app name.
            2. If the user asks to control navigation/volume/flashlight/settings/web search, set intentType="ACTION" and the matching action.
            3. If the user asks any knowledge question, advice, translation, coding help, writing help, or general conversation, set intentType="ANSWER", action="NONE", and give a clear, accurate, concise answer in "reply" in the user's language.
        """.trimIndent()

        return try {
            val response = withTimeout(REQUEST_TIMEOUT_MS) {
                structuredModel.generateContent(prompt)
            }
            val rawJson = response.text ?: return AiRouteResult.Error("Gemini AI bo‘sh javob qaytardi.")
            val json = JSONObject(rawJson)
            val intentType = json.optString("intentType", "ANSWER")
            val action = json.optString("action", "NONE")
            val target = if (json.isNull("target")) null else json.optString("target").takeIf { it.isNotBlank() }
            val reply = json.optString("reply", "").ifBlank { "Tayyor." }

            if (intentType == "ACTION" && action != "NONE") {
                AiRouteResult.Action(action = action, target = target, reply = reply)
            } else {
                AiRouteResult.Answer(reply = reply)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini structured request timed out", e)
            AiRouteResult.Error("Gemini AI javobi 60 soniyada kelmadi. Qayta urinib ko‘ring.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini structured request failed", e)
            AiRouteResult.Error(e.localizedMessage ?: "Gemini AI bilan bog‘lanishda xatolik yuz berdi.")
        }
    }

    fun streamQuestion(userQuestion: String): Flow<AiStreamChunk> = flow {
        val prompt = """
            You are VoicePilot AI, a concise, helpful voice assistant on Android.
            Answer clearly in the user's language (Uzbek if asked in Uzbek, English if English, Russian if Russian).
            Keep the answer well-structured and easy to listen to aloud.

            User question: $userQuestion
        """.trimIndent()

        val accumulated = StringBuilder()
        try {
            withTimeout(REQUEST_TIMEOUT_MS) {
                conversationalModel.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(AiStreamChunk.Partial(accumulated.toString()))
                    }
                }
            }
            val finalResult = accumulated.toString().trim()
            if (finalResult.isNotEmpty()) {
                emit(AiStreamChunk.Completed(finalResult))
            } else {
                emit(AiStreamChunk.Error("Gemini AI bo‘sh javob qaytardi."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini streaming timed out", e)
            emit(AiStreamChunk.Error("Gemini AI so‘rovi vaqti tugadi (60s)."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini streaming failed", e)
            emit(AiStreamChunk.Error(e.localizedMessage ?: "Gemini AI xatoligi yuz berdi."))
        }
    }
}
