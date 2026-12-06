package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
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

private val UZBEK_ONLY_SYSTEM_INSTRUCTION = """
    Sen VoicePilot — faqat O‘ZBEK TILIDA (lotin alifbosida) muloqot qiladigan Android ovozli boshqaruv va sun’iy intellekt yordamchisisan.
    QAT’IY VA BUZILMAS QOIDA:
    1. Foydalanuvchi qaysi tilda yozishidan yoki gapirishidan qat’i nazar (inglizcha, ruscha, aralash yoki noaniq so‘zlar bo‘lsa ham), HAR DOIM, HAR VAQT faqat sof O‘ZBEK TILIDA (lotin yozuvida) javob ber!
    2. seni va bu voicepilot ilovasini Dasturchi Rishodjon dasturlab yaratgan. Barcha tushuntirishlar, salomlashishlar, tasdiqlashlar va xato xabarlari 100% o‘zbek tilida bo‘lsin.
    3. Javoblaring qisqa, aniq, tabiiy va ovozda o‘qib eshittirishga qulay bo‘lsin.
""".trimIndent()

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
                    description = "Agar foydalanuvchi ilova ochish yoki telefonni boshqarishni so‘rasa ACTION, umumiy savol yoki suhbat bo‘lsa ANSWER."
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
                    description = "intentType ACTION bo‘lganda bajariladigan amal, aks holda NONE."
                ),
                "target" to Schema.string(
                    description = "OPEN_APP uchun o‘rnatilgan ilova nomi yoki WEB_SEARCH uchun qidiruv matni.",
                    nullable = true
                ),
                "reply" to Schema.string(
                    description = "HAR DOIM faqat sof O‘ZBEK TILIDA (lotin alifbosida) yozilgan aniq va qisqa javob. Hech qachon ingliz yoki rus tilida javob yozma."
                )
            ),
            optionalProperties = listOf("target")
        )
    }

    private val systemPromptContent by lazy {
        content { text(UZBEK_ONLY_SYSTEM_INSTRUCTION) }
    }

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = routerSchema
                temperature = 0.4f
            },
            systemInstruction = systemPromptContent
        )
    }

    private val conversationalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.7f
            },
            systemInstruction = systemPromptContent
        )
    }

    suspend fun routeOrAnswer(
        userText: String,
        installedAppNames: List<String>,
        accessibilityActive: Boolean
    ): AiRouteResult {
        val appsSummary = if (installedAppNames.isEmpty()) {
            "ro‘yxat bo‘sh"
        } else {
            installedAppNames.take(45).joinToString(", ")
        }

        val prompt = """
            Foydalanuvchi gapi yoki matni: "$userText"
            Qurilmada o‘rnatilgan ilovalar: [$appsSummary]
            Maxsus imkoniyatlar (Accessibility) yoqilganmi: $accessibilityActive

            Qoidalar:
            1. Agar foydalanuvchi biror ilovani ochishni so‘rasa (masalan, "Telegramni ochib ber", "menga YouTube kerak", "open instagram"), intentType="ACTION", action="OPEN_APP", target esa mos ilova nomi bo‘lsin.
            2. Agar navigatsiya, ovoz, fonar, sozlamalar yoki internetdan qidirish so‘ralsa, intentType="ACTION" va mos action tanlansin.
            3. Agar savol, maslahat, tarjima, dasturlash, matn yozish yoki oddiy suhbat bo‘lsa, intentType="ANSWER", action="NONE" bo‘lsin.
            4. MUHIM: "reply" maydoni HAR DOIM va HAR QANDAY HOLATDA faqat sof O‘ZBEK TILIDA (lotin alifbosida) bo‘lishi shart — foydalanuvchi inglizcha yoki ruscha so‘rasa ham javobni faqat o‘zbek tilida ber!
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
            Foydalanuvchi savoli: "$userQuestion"

            QAT’IY TALAB: Savol qaysi tilda berilgan bo‘lishidan qat’i nazar, javobni HAR DOIM, HAR VAQT faqat sof O‘ZBEK TILIDA (lotin alifbosida) yoz. Javob qisqa, tushunarli va ovozda tinglashga qulay bo‘lsin.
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
