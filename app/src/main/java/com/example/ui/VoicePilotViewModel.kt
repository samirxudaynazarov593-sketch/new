package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AccessibilityBridge
import com.example.ai.AiRouteResult
import com.example.ai.AiStreamChunk
import com.example.ai.GeminiAssistantRepository
import com.example.commands.ExecutionOrigin
import com.example.commands.InstalledAppInfo
import com.example.commands.InstalledAppResolver
import com.example.commands.VoiceCommandExecutor
import com.example.data.AssistantMode
import com.example.data.SpeechLanguage
import com.example.data.VoicePilotPreferences
import com.example.data.VoicePilotSettings
import com.example.service.VoiceListeningService
import com.example.service.VoiceServiceStatus
import com.example.voice.SpeechRecognitionState
import com.example.voice.SpeechRecognizerManager
import com.example.voice.TtsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface AiGenerationUiState {
    data object Idle : AiGenerationUiState
    data object Loading : AiGenerationUiState
    data class Streaming(val partialText: String) : AiGenerationUiState
    data class Error(val message: String) : AiGenerationUiState
}

data class ConversationEntry(
    val id: String = UUID.randomUUID().toString(),
    val userQuery: String,
    val title: String,
    val responseText: String,
    val origin: ExecutionOrigin,
    val success: Boolean,
    val isStreaming: Boolean = false,
    val needsAccessibilitySetup: Boolean = false
)

data class PermissionSnapshot(
    val hasMicPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isAccessibilityEnabled: Boolean = false,
    val isSpeechRecognizerAvailable: Boolean = true
)

class VoicePilotViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = VoicePilotPreferences(appContext)
    private val appResolver = InstalledAppResolver(appContext)
    private val commandExecutor = VoiceCommandExecutor(appContext, appResolver)
    private val geminiRepo = GeminiAssistantRepository()
    private val ttsManager = TtsManager(appContext)

    private val speechManager = SpeechRecognizerManager(appContext) { finalTranscript ->
        submitVoiceOrTextQuery(finalTranscript)
    }

    val settings: StateFlow<VoicePilotSettings> = preferences.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = VoicePilotSettings()
    )

    val speechState: StateFlow<SpeechRecognitionState> = speechManager.state
    val isAccessibilityConnected: StateFlow<Boolean> = AccessibilityBridge.isServiceConnected
    val showNumberedOverlay: StateFlow<Boolean> = AccessibilityBridge.showNumberedOverlay
    val interactiveNodeCount: StateFlow<Int> = AccessibilityBridge.interactiveNodeCount
    val isBackgroundServiceRunning: StateFlow<Boolean> = VoiceServiceStatus.isRunning

    private val _aiState = MutableStateFlow<AiGenerationUiState>(AiGenerationUiState.Idle)
    val aiState: StateFlow<AiGenerationUiState> = _aiState.asStateFlow()

    private val _feed = MutableStateFlow<List<ConversationEntry>>(emptyList())
    val feed: StateFlow<List<ConversationEntry>> = _feed.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionSnapshot())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private var activeQueryJob: Job? = null

    init {
        refreshSystemState()
        loadInstalledApps()
        viewModelScope.launch {
            settings.collect { current ->
                ttsManager.setLanguageTag(current.speechLanguage.tag)
                AccessibilityBridge.setNumberedOverlay(current.showNumbersOverlay)
            }
        }
    }

    fun refreshSystemState() {
        val micGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val a11yEnabled = AccessibilityBridge.isAccessibilityEnabledInSystem(appContext)
        _permissions.value = PermissionSnapshot(
            hasMicPermission = micGranted,
            hasNotificationPermission = notifGranted,
            isAccessibilityEnabled = a11yEnabled,
            isSpeechRecognizerAvailable = speechManager.isAvailable()
        )
    }

    fun loadInstalledApps(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                appResolver.getInstalledLaunchableApps(forceRefresh)
            }
            _installedApps.value = apps
        }
    }

    fun onMicOrbTapped(onRequestMicPermission: () -> Unit) {
        refreshSystemState()
        if (!_permissions.value.hasMicPermission) {
            onRequestMicPermission()
            return
        }
        when (speechState.value) {
            is SpeechRecognitionState.Listening -> {
                speechManager.stopListening()
            }
            else -> {
                ttsManager.stop()
                speechManager.clearError()
                speechManager.startListening(settings.value.speechLanguage.tag)
            }
        }
    }

    fun dismissSpeechError() {
        speechManager.clearError()
    }

    fun launchInstalledApp(app: InstalledAppInfo) {
        val ok = appResolver.launchApp(app)
        val entry = ConversationEntry(
            userQuery = "${app.label}ni och",
            title = if (ok) "${app.label} ochildi" else "Ochib bo‘lmadi",
            responseText = if (ok) {
                "${app.label} ilovasi ishga tushirildi."
            } else {
                "${app.label} ilovasini ochishda xatolik yuz berdi."
            },
            origin = ExecutionOrigin.LOCAL_COMMAND,
            success = ok
        )
        prependFeedEntry(entry)
        speakIfEnabled(entry.responseText)
    }

    fun submitVoiceOrTextQuery(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) return

        activeQueryJob?.cancel()
        activeQueryJob = viewModelScope.launch {
            val currentSettings = settings.value

            // 1. Direct AI-only mode -> stream directly from Gemini
            if (currentSettings.assistantMode == AssistantMode.AI_ONLY) {
                runStreamingAiQuestion(query)
                return@launch
            }

            // 2. Auto Smart mode -> fast local Voice Access command engine first
            val localResult = commandExecutor.tryExecuteLocalCommand(query)
            if (localResult.handled) {
                val entry = ConversationEntry(
                    userQuery = query,
                    title = localResult.title,
                    responseText = localResult.replyText,
                    origin = ExecutionOrigin.LOCAL_COMMAND,
                    success = localResult.success,
                    needsAccessibilitySetup = localResult.needsAccessibilitySetup
                )
                prependFeedEntry(entry)
                _aiState.value = AiGenerationUiState.Idle
                speakAndResumeIfContinuous(entry.responseText)
                return@launch
            }

            // 3. Fallback to Gemini AI smart router + Q&A if enabled
            if (!currentSettings.autoAiRouting) {
                val entry = ConversationEntry(
                    userQuery = query,
                    title = "Buyruq aniqlanmadi",
                    responseText = "Buyruq topilmadi. Gemini AI savol-javobini yoqing yoki «Telegramni och» kabi buyruq bering.",
                    origin = ExecutionOrigin.LOCAL_COMMAND,
                    success = false
                )
                prependFeedEntry(entry)
                speakAndResumeIfContinuous(entry.responseText)
                return@launch
            }

            _aiState.value = AiGenerationUiState.Loading
            val appNames = _installedApps.value.map { it.label }
            val a11yActive = AccessibilityBridge.isAccessibilityEnabledInSystem(appContext)

            when (val aiResult = geminiRepo.routeOrAnswer(query, appNames, a11yActive)) {
                is AiRouteResult.Action -> {
                    val execResult = commandExecutor.executeStructuredAiAction(
                        action = aiResult.action,
                        target = aiResult.target,
                        spokenReply = aiResult.reply
                    )
                    val entry = ConversationEntry(
                        userQuery = query,
                        title = execResult.title.ifBlank { aiResult.action },
                        responseText = execResult.replyText.ifBlank { aiResult.reply },
                        origin = ExecutionOrigin.GEMINI_AI_ACTION,
                        success = execResult.success,
                        needsAccessibilitySetup = execResult.needsAccessibilitySetup
                    )
                    prependFeedEntry(entry)
                    _aiState.value = AiGenerationUiState.Idle
                    speakAndResumeIfContinuous(entry.responseText)
                }

                is AiRouteResult.Answer -> {
                    val entry = ConversationEntry(
                        userQuery = query,
                        title = "Gemini AI javobi",
                        responseText = aiResult.reply,
                        origin = ExecutionOrigin.GEMINI_AI_ANSWER,
                        success = true
                    )
                    prependFeedEntry(entry)
                    _aiState.value = AiGenerationUiState.Idle
                    speakAndResumeIfContinuous(entry.responseText)
                }

                is AiRouteResult.Error -> {
                    _aiState.value = AiGenerationUiState.Error(aiResult.message)
                    prependFeedEntry(
                        ConversationEntry(
                            userQuery = query,
                            title = "Gemini AI xatoligi",
                            responseText = aiResult.message,
                            origin = ExecutionOrigin.GEMINI_AI_ANSWER,
                            success = false
                        )
                    )
                }
            }
        }
    }

    private suspend fun runStreamingAiQuestion(query: String) {
        val entryId = UUID.randomUUID().toString()
        prependFeedEntry(
            ConversationEntry(
                id = entryId,
                userQuery = query,
                title = "Gemini AI javobi",
                responseText = "",
                origin = ExecutionOrigin.GEMINI_AI_ANSWER,
                success = true,
                isStreaming = true
            )
        )
        _aiState.value = AiGenerationUiState.Loading

        geminiRepo.streamQuestion(query).collect { chunk ->
            when (chunk) {
                is AiStreamChunk.Partial -> {
                    _aiState.value = AiGenerationUiState.Streaming(chunk.fullText)
                    updateFeedEntry(entryId) {
                        it.copy(responseText = chunk.fullText, isStreaming = true)
                    }
                }
                is AiStreamChunk.Completed -> {
                    _aiState.value = AiGenerationUiState.Idle
                    updateFeedEntry(entryId) {
                        it.copy(responseText = chunk.fullText, isStreaming = false, success = true)
                    }
                    speakAndResumeIfContinuous(chunk.fullText)
                }
                is AiStreamChunk.Error -> {
                    _aiState.value = AiGenerationUiState.Error(chunk.message)
                    updateFeedEntry(entryId) {
                        it.copy(
                            title = "Gemini AI xatoligi",
                            responseText = chunk.message,
                            isStreaming = false,
                            success = false
                        )
                    }
                }
            }
        }
    }

    private fun speakIfEnabled(text: String) {
        if (settings.value.ttsEnabled && text.isNotBlank()) {
            ttsManager.speak(text)
        }
    }

    private fun speakAndResumeIfContinuous(text: String) {
        val shouldContinue = settings.value.continuousListening && _permissions.value.hasMicPermission
        if (settings.value.ttsEnabled && text.isNotBlank()) {
            ttsManager.speak(text) {
                if (shouldContinue) {
                    viewModelScope.launch {
                        delay(350L)
                        speechManager.startListening(settings.value.speechLanguage.tag)
                    }
                }
            }
        } else if (shouldContinue) {
            viewModelScope.launch {
                delay(450L)
                speechManager.startListening(settings.value.speechLanguage.tag)
            }
        }
    }

    private fun prependFeedEntry(entry: ConversationEntry) {
        _feed.update { listOf(entry) + it }
    }

    private fun updateFeedEntry(id: String, transform: (ConversationEntry) -> ConversationEntry) {
        _feed.update { items ->
            items.map { if (it.id == id) transform(it) else it }
        }
    }

    fun setAssistantMode(mode: AssistantMode) {
        viewModelScope.launch { preferences.setAssistantMode(mode) }
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        viewModelScope.launch { preferences.setSpeechLanguage(language) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        if (!enabled) ttsManager.stop()
        viewModelScope.launch { preferences.setTtsEnabled(enabled) }
    }

    fun setAutoAiRouting(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoAiRouting(enabled) }
    }

    fun setContinuousListening(enabled: Boolean) {
        viewModelScope.launch { preferences.setContinuousListening(enabled) }
    }

    fun setShowNumbersOverlay(enabled: Boolean) {
        viewModelScope.launch { preferences.setShowNumbersOverlay(enabled) }
    }

    fun toggleBackgroundService(enable: Boolean, onNeedMicOrNotifPermission: () -> Unit) {
        refreshSystemState()
        if (enable && (!_permissions.value.hasMicPermission || !_permissions.value.hasNotificationPermission)) {
            onNeedMicOrNotifPermission()
            return
        }
        viewModelScope.launch { preferences.setBackgroundServiceEnabled(enable) }
        if (enable) {
            VoiceListeningService.start(appContext)
        } else {
            VoiceListeningService.stop(appContext)
        }
    }

    fun clearHistory() {
        _feed.value = emptyList()
        _aiState.value = AiGenerationUiState.Idle
    }

    override fun onCleared() {
        speechManager.destroy()
        ttsManager.shutdown()
        super.onCleared()
    }
}
