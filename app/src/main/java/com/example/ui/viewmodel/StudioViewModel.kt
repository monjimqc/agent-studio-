package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CachedAiResponse
import com.example.data.local.StudioHistoryEntity
import com.example.data.model.ChatMessage
import com.example.data.model.EvaluationStage
import com.example.data.model.FormulaScoreRecord
import com.example.data.model.GroundingSource
import com.example.data.model.MadawiEvaluationEngine
import com.example.data.model.MadawiFormulas
import com.example.data.model.MessageSender
import com.example.data.model.PredefinedPersonas
import com.example.data.model.StageEvaluation
import com.example.data.model.StudioTab
import com.example.data.model.SystemPersona
import com.example.data.model.WinnerEvaluationResult
import com.example.data.repository.GeminiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StudioUiState(
    val currentTab: StudioTab = StudioTab.CHAT,

    // Chat
    val chatMessages: List<ChatMessage> = listOf(
        ChatMessage(
            sender = MessageSender.ASSISTANT,
            text = "Welcome to Gemini Studio! Choose a model or persona to get started.",
            modelName = "gemini-3.5-flash"
        )
    ),
    val selectedChatModel: String = "gemini-3.5-flash",
    val selectedPersona: SystemPersona = PredefinedPersonas.list.first(),
    val isHighThinking: Boolean = false,
    val chatInput: String = "",
    val isChatLoading: Boolean = false,
    val lastThinkingThoughts: String? = null,

    // Creative - Image & Video & Music
    val imagePrompt: String = "",
    val selectedAspectRatio: String = "1:1",
    val isProImage: Boolean = false,
    val generatedImageBase64: String? = null,
    val imageDescription: String? = null,
    val isImageLoading: Boolean = false,

    val videoPrompt: String = "",
    val videoAspectRatio: String = "16:9",
    val videoResult: String? = null,
    val isVideoLoading: Boolean = false,

    val musicPrompt: String = "",
    val isProMusic: Boolean = false,
    val musicResult: String? = null,
    val isMusicLoading: Boolean = false,

    // Vision & Video
    val visionPrompt: String = "",
    val visionAnalysisResult: String? = null,
    val isVisionVideo: Boolean = false,
    val isVisionLoading: Boolean = false,

    // Audio & Voice
    val ttsInput: String = "",
    val selectedVoice: String = "Kore",
    val ttsResult: String? = null,
    val isTtsLoading: Boolean = false,

    val transcribeResult: String? = null,
    val isTranscribing: Boolean = false,

    val liveTranscript: List<String> = emptyList(),
    val isLiveActive: Boolean = false,
    val isLiveLoading: Boolean = false,

    // Grounding
    val searchQuery: String = "",
    val searchResult: String? = null,
    val searchSources: List<GroundingSource> = emptyList(),
    val isSearchLoading: Boolean = false,

    val mapsQuery: String = "",
    val mapsResult: String? = null,
    val mapsSources: List<GroundingSource> = emptyList(),
    val isMapsLoading: Boolean = false,

    // Madawi Protocol & Lab
    val selectedMadawiFormulaId: String = MadawiFormulas.MASTER.id,
    val selectedEvaluationStage: EvaluationStage = EvaluationStage.STAGE_30M,
    val madawiFormulaRecords: Map<String, FormulaScoreRecord> = emptyMap(),
    val currentAttractiveness: Float = 8f,
    val currentProjection: Float = 7.5f,
    val currentLongevity: Float = 8.5f,
    val currentBalance: Float = 8f,
    val currentLuxuryFeel: Float = 8f,
    val madawiWinnerResult: WinnerEvaluationResult? = null,
    val isLayeringTimerRunning: Boolean = false,
    val layeringTimerSecondsLeft: Int = 0,

    // DataStore Session & Offline Cache State
    val isDeviceOnline: Boolean = true,
    val forceOfflineMode: Boolean = false,
    val offlineCacheEnabled: Boolean = true,
    val preferOfflineCacheFirst: Boolean = false,
    val cacheTtlHours: Int = 24,
    val cachedResponseCount: Int = 0,
    val cacheHitCount: Long = 0L,
    val lastCacheLatencyMs: Long? = null,
    val isSettingsSheetOpen: Boolean = false,

    // Global Message / SnackBar
    val snackbarMessage: String? = null
) {
    val isOfflineMode: Boolean
        get() = !isDeviceOnline || forceOfflineMode
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GeminiRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val historyList: StateFlow<List<StudioHistoryEntity>> = repository.allHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val cachedResponses: StateFlow<List<CachedAiResponse>> = repository.cachedResponsesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Guards against asynchronous initial hydration clobbering immediate user/test mutations
    private var initialHydrated = false
    private var userModifiedTab = false
    private var userModifiedModel = false
    private var userModifiedPersona = false
    private var userModifiedThinking = false
    private var userModifiedAspectRatio = false
    private var userModifiedProImage = false
    private var userModifiedVoice = false
    private var userModifiedChat = false
    private var userModifiedMadawi = false

    init {
        viewModelScope.launch {
            repository.warmUpCache()
        }

        viewModelScope.launch {
            val persistedMessages = repository.loadPersistedChatTranscript()
            if (persistedMessages.isNotEmpty() && !userModifiedChat) {
                _uiState.update { it.copy(chatMessages = persistedMessages) }
            }
        }

        viewModelScope.launch {
            repository.sessionSettingsFlow.collect { settings ->
                _uiState.update { state ->
                    val hydratedTab = if (!initialHydrated && !userModifiedTab) {
                        runCatching { StudioTab.valueOf(settings.lastActiveTabName) }.getOrDefault(state.currentTab)
                    } else state.currentTab

                    val hydratedModel = if (!initialHydrated && !userModifiedModel) {
                        settings.selectedChatModel
                    } else state.selectedChatModel

                    val hydratedPersona = if (!initialHydrated && !userModifiedPersona) {
                        PredefinedPersonas.list.firstOrNull { it.id == settings.selectedPersonaId } ?: state.selectedPersona
                    } else state.selectedPersona

                    val hydratedThinking = if (!initialHydrated && !userModifiedThinking) {
                        settings.isHighThinking
                    } else state.isHighThinking

                    val hydratedAspectRatio = if (!initialHydrated && !userModifiedAspectRatio) {
                        settings.selectedAspectRatio
                    } else state.selectedAspectRatio

                    val hydratedProImage = if (!initialHydrated && !userModifiedProImage) {
                        settings.isProImage
                    } else state.isProImage

                    val hydratedVoice = if (!initialHydrated && !userModifiedVoice) {
                        settings.selectedVoice
                    } else state.selectedVoice

                    val hydratedMadawiRecords = if (!initialHydrated && !userModifiedMadawi && settings.madawiRecordsJson.isNotBlank()) {
                        repository.deserializeMadawiRecords(settings.madawiRecordsJson)
                    } else state.madawiFormulaRecords

                    val hydratedWinner = if (hydratedMadawiRecords != state.madawiFormulaRecords) {
                        MadawiEvaluationEngine.evaluateWinner(hydratedMadawiRecords)
                    } else state.madawiWinnerResult

                    initialHydrated = true

                    state.copy(
                        currentTab = hydratedTab,
                        selectedChatModel = hydratedModel,
                        selectedPersona = hydratedPersona,
                        isHighThinking = hydratedThinking,
                        selectedAspectRatio = hydratedAspectRatio,
                        isProImage = hydratedProImage,
                        videoAspectRatio = if (!initialHydrated) settings.videoAspectRatio else state.videoAspectRatio,
                        isProMusic = if (!initialHydrated) settings.isProMusic else state.isProMusic,
                        selectedVoice = hydratedVoice,
                        madawiFormulaRecords = hydratedMadawiRecords,
                        madawiWinnerResult = hydratedWinner,
                        offlineCacheEnabled = settings.offlineCacheEnabled,
                        preferOfflineCacheFirst = settings.preferOfflineCacheFirst,
                        forceOfflineMode = settings.forceOfflineMode,
                        cacheTtlHours = settings.cacheTtlHours,
                        cacheHitCount = settings.cacheHitCount
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.cachedResponsesFlow.collect { entries ->
                _uiState.update { it.copy(cachedResponseCount = entries.size) }
            }
        }

        viewModelScope.launch {
            repository.isDeviceOnline.collect { online ->
                _uiState.update { it.copy(isDeviceOnline = online) }
            }
        }

        viewModelScope.launch {
            repository.lastCacheLookupLatencyMs.collect { latency ->
                _uiState.update { it.copy(lastCacheLatencyMs = latency) }
            }
        }
    }

    fun setTab(tab: StudioTab) {
        userModifiedTab = true
        _uiState.update { it.copy(currentTab = tab) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(lastActiveTabName = tab.name) }
        }
    }

    fun dismissSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // --- DataStore Session & Cache Controls ---
    fun openSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = true) }
    }

    fun closeSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = false) }
    }

    fun toggleOfflineCache(enabled: Boolean) {
        _uiState.update { it.copy(offlineCacheEnabled = enabled) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(offlineCacheEnabled = enabled) }
        }
    }

    fun togglePreferCacheFirst(enabled: Boolean) {
        _uiState.update { it.copy(preferOfflineCacheFirst = enabled) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(preferOfflineCacheFirst = enabled) }
        }
    }

    fun toggleForceOfflineMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                forceOfflineMode = enabled,
                snackbarMessage = if (enabled) "Offline Simulation Mode enabled — serving from local DataStore cache."
                else "Online mode restored."
            )
        }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(forceOfflineMode = enabled) }
        }
    }

    fun setCacheTtlHours(hours: Int) {
        _uiState.update { it.copy(cacheTtlHours = hours) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(cacheTtlHours = hours) }
        }
    }

    fun clearAiResponseCache() {
        viewModelScope.launch {
            repository.clearAiResponseCache()
            _uiState.update {
                it.copy(
                    cachedResponseCount = 0,
                    cacheHitCount = 0L,
                    lastCacheLatencyMs = null,
                    snackbarMessage = "Local DataStore AI cache cleared."
                )
            }
        }
    }

    fun resetSessionSettings() {
        viewModelScope.launch {
            repository.resetSessionSettings()
            _uiState.update {
                it.copy(
                    selectedChatModel = "gemini-3.5-flash",
                    selectedPersona = PredefinedPersonas.list.first(),
                    isHighThinking = false,
                    selectedAspectRatio = "1:1",
                    isProImage = false,
                    videoAspectRatio = "16:9",
                    isProMusic = false,
                    selectedVoice = "Kore",
                    offlineCacheEnabled = true,
                    preferOfflineCacheFirst = false,
                    forceOfflineMode = false,
                    cacheTtlHours = 24,
                    snackbarMessage = "Session settings restored to defaults."
                )
            }
        }
    }

    // --- Chat Actions ---
    fun updateChatInput(text: String) {
        _uiState.update { it.copy(chatInput = text) }
    }

    fun setChatModel(model: String) {
        userModifiedModel = true
        _uiState.update { it.copy(selectedChatModel = model) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(selectedChatModel = model) }
        }
    }

    fun setPersona(persona: SystemPersona) {
        userModifiedPersona = true
        _uiState.update { it.copy(selectedPersona = persona) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(selectedPersonaId = persona.id) }
        }
    }

    fun toggleHighThinking(enabled: Boolean) {
        userModifiedThinking = true
        _uiState.update { it.copy(isHighThinking = enabled) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(isHighThinking = enabled) }
        }
    }

    fun sendChatMessage() {
        val input = _uiState.value.chatInput.trim()
        if (input.isBlank()) return

        userModifiedChat = true
        val userMessage = ChatMessage(sender = MessageSender.USER, text = input)
        val updatedList = _uiState.value.chatMessages + userMessage
        val isThinking = _uiState.value.isHighThinking
        val modelToUse = if (isThinking) "gemini-3.1-pro-preview" else _uiState.value.selectedChatModel
        val systemPrompt = _uiState.value.selectedPersona.systemPrompt

        _uiState.update {
            it.copy(
                chatMessages = updatedList,
                chatInput = "",
                isChatLoading = true
            )
        }

        viewModelScope.launch {
            if (isThinking) {
                val result = repository.generateDeepThinking(input)
                result.onSuccess { (thoughts, answer) ->
                    val assistantMsg = ChatMessage(
                        sender = MessageSender.ASSISTANT,
                        text = answer,
                        modelName = "gemini-3.1-pro-preview (HIGH Thinking)",
                        thoughts = thoughts
                    )
                    val newTranscript = _uiState.value.chatMessages + assistantMsg
                    _uiState.update {
                        it.copy(
                            chatMessages = newTranscript,
                            lastThinkingThoughts = thoughts,
                            isChatLoading = false
                        )
                    }
                    repository.persistChatTranscript(newTranscript)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            snackbarMessage = "Thinking error: ${err.message}"
                        )
                    }
                }
            } else {
                val result = repository.sendChatMessage(
                    model = modelToUse,
                    messages = updatedList,
                    systemInstruction = systemPrompt
                )
                result.onSuccess { assistantMsg ->
                    val newTranscript = _uiState.value.chatMessages + assistantMsg
                    _uiState.update {
                        it.copy(
                            chatMessages = newTranscript,
                            isChatLoading = false
                        )
                    }
                    repository.persistChatTranscript(newTranscript)
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isChatLoading = false,
                            snackbarMessage = "Chat error: ${err.message}"
                        )
                    }
                }
            }
        }
    }

    fun clearChat() {
        userModifiedChat = true
        val resetMessages = listOf(
            ChatMessage(
                sender = MessageSender.ASSISTANT,
                text = "Chat reset. How can Gemini Studio assist you today?",
                modelName = _uiState.value.selectedChatModel
            )
        )
        _uiState.update {
            it.copy(
                chatMessages = resetMessages,
                lastThinkingThoughts = null
            )
        }
        viewModelScope.launch {
            repository.persistChatTranscript(resetMessages)
        }
    }

    // --- Creative / Media Actions ---
    fun updateImagePrompt(prompt: String) {
        _uiState.update { it.copy(imagePrompt = prompt) }
    }

    fun setAspectRatio(ratio: String) {
        userModifiedAspectRatio = true
        _uiState.update { it.copy(selectedAspectRatio = ratio) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(selectedAspectRatio = ratio) }
        }
    }

    fun toggleProImage(isPro: Boolean) {
        userModifiedProImage = true
        _uiState.update { it.copy(isProImage = isPro) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(isProImage = isPro) }
        }
    }

    fun generateImage() {
        val prompt = _uiState.value.imagePrompt.trim()
        if (prompt.isBlank()) return

        val ratio = _uiState.value.selectedAspectRatio
        val model = if (_uiState.value.isProImage) "gemini-3-pro-image-preview" else "gemini-3.1-flash-image-preview"

        _uiState.update { it.copy(isImageLoading = true) }
        viewModelScope.launch {
            val res = repository.generateImage(prompt = prompt, aspectRatio = ratio, model = model)
            res.onSuccess { (base64, desc) ->
                _uiState.update {
                    it.copy(
                        generatedImageBase64 = base64,
                        imageDescription = desc,
                        isImageLoading = false,
                        snackbarMessage = "Image generation completed."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImageLoading = false,
                        snackbarMessage = "Image error: ${err.message}"
                    )
                }
            }
        }
    }

    fun updateVideoPrompt(prompt: String) {
        _uiState.update { it.copy(videoPrompt = prompt) }
    }

    fun setVideoAspectRatio(ratio: String) {
        _uiState.update { it.copy(videoAspectRatio = ratio) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(videoAspectRatio = ratio) }
        }
    }

    fun generateVideo(animateFromImage: Boolean = false) {
        val prompt = _uiState.value.videoPrompt.trim()
        if (prompt.isBlank()) return

        val ratio = _uiState.value.videoAspectRatio
        val img = if (animateFromImage) _uiState.value.generatedImageBase64 else null

        _uiState.update { it.copy(isVideoLoading = true) }
        viewModelScope.launch {
            val res = repository.generateVideo(prompt, ratio, img)
            res.onSuccess { status ->
                _uiState.update {
                    it.copy(
                        videoResult = status,
                        isVideoLoading = false,
                        snackbarMessage = "Veo 3.1 video task created."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVideoLoading = false,
                        snackbarMessage = "Video error: ${err.message}"
                    )
                }
            }
        }
    }

    fun updateMusicPrompt(prompt: String) {
        _uiState.update { it.copy(musicPrompt = prompt) }
    }

    fun toggleProMusic(isPro: Boolean) {
        _uiState.update { it.copy(isProMusic = isPro) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(isProMusic = isPro) }
        }
    }

    fun generateMusic() {
        val prompt = _uiState.value.musicPrompt.trim()
        if (prompt.isBlank()) return

        val isPro = _uiState.value.isProMusic
        _uiState.update { it.copy(isMusicLoading = true) }
        viewModelScope.launch {
            val res = repository.generateMusic(prompt, isPro)
            res.onSuccess { trackData ->
                _uiState.update {
                    it.copy(
                        musicResult = trackData,
                        isMusicLoading = false,
                        snackbarMessage = "Lyria 3 music generation finished."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isMusicLoading = false,
                        snackbarMessage = "Music error: ${err.message}"
                    )
                }
            }
        }
    }

    // --- Vision & Video Understanding Actions ---
    fun updateVisionPrompt(prompt: String) {
        _uiState.update { it.copy(visionPrompt = prompt) }
    }

    fun toggleVisionMediaType(isVideo: Boolean) {
        _uiState.update { it.copy(isVisionVideo = isVideo) }
    }

    fun analyzeSampleMedia() {
        val prompt = _uiState.value.visionPrompt.ifBlank { "Analyze key entities, lighting, context, and structural composition." }
        val isVideo = _uiState.value.isVisionVideo

        _uiState.update { it.copy(isVisionLoading = true) }
        viewModelScope.launch {
            val dummyBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
            val res = repository.analyzeMedia(
                prompt = prompt,
                mediaBase64 = dummyBase64,
                mimeType = if (isVideo) "video/mp4" else "image/png",
                isVideo = isVideo
            )
            res.onSuccess { analysis ->
                _uiState.update {
                    it.copy(
                        visionAnalysisResult = analysis,
                        isVisionLoading = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isVisionLoading = false,
                        snackbarMessage = "Analysis error: ${err.message}"
                    )
                }
            }
        }
    }

    // --- Audio & Voice Actions ---
    fun updateTtsInput(text: String) {
        _uiState.update { it.copy(ttsInput = text) }
    }

    fun setVoice(voice: String) {
        userModifiedVoice = true
        _uiState.update { it.copy(selectedVoice = voice) }
        viewModelScope.launch {
            repository.updateSessionSettings { it.copy(selectedVoice = voice) }
        }
    }

    fun generateTts() {
        val text = _uiState.value.ttsInput.trim()
        if (text.isBlank()) return

        val voice = _uiState.value.selectedVoice
        _uiState.update { it.copy(isTtsLoading = true) }
        viewModelScope.launch {
            val res = repository.generateSpeech(text, voice)
            res.onSuccess { audio ->
                _uiState.update {
                    it.copy(
                        ttsResult = audio,
                        isTtsLoading = false,
                        snackbarMessage = "Speech generated with voice $voice."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTtsLoading = false,
                        snackbarMessage = "TTS error: ${err.message}"
                    )
                }
            }
        }
    }

    fun simulateTranscribe() {
        _uiState.update { it.copy(isTranscribing = true) }
        viewModelScope.launch {
            val dummyAudioBase64 = "UklGRiQAAABXQVZFZm10IBAAAAABAAEAQB8AAEAfAAABAAgAZGF0YQAAAAA="
            val res = repository.transcribeAudio(dummyAudioBase64)
            res.onSuccess { text ->
                _uiState.update {
                    it.copy(
                        transcribeResult = text,
                        isTranscribing = false,
                        snackbarMessage = "Audio transcription complete."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTranscribing = false,
                        snackbarMessage = "Transcription error: ${err.message}"
                    )
                }
            }
        }
    }

    fun toggleLiveVoice(active: Boolean) {
        _uiState.update { it.copy(isLiveActive = active) }
        if (active) {
            triggerLiveTurn("Hello Gemini Live! Let's start our live conversation.")
        }
    }

    fun triggerLiveTurn(userInput: String) {
        _uiState.update {
            it.copy(
                isLiveLoading = true,
                liveTranscript = it.liveTranscript + "You: $userInput"
            )
        }
        viewModelScope.launch {
            val res = repository.liveConversationTurn(userInput)
            res.onSuccess { reply ->
                _uiState.update {
                    it.copy(
                        liveTranscript = it.liveTranscript + "Gemini Live: $reply",
                        isLiveLoading = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLiveLoading = false,
                        snackbarMessage = "Live API error: ${err.message}"
                    )
                }
            }
        }
    }

    // --- Grounding Actions ---
    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun runSearchGrounding() {
        val query = _uiState.value.searchQuery.trim()
        if (query.isBlank()) return

        _uiState.update { it.copy(isSearchLoading = true) }
        viewModelScope.launch {
            val res = repository.generateWithSearchGrounding(query)
            res.onSuccess { (answer, sources) ->
                _uiState.update {
                    it.copy(
                        searchResult = answer,
                        searchSources = sources,
                        isSearchLoading = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearchLoading = false,
                        snackbarMessage = "Search grounding error: ${err.message}"
                    )
                }
            }
        }
    }

    fun updateMapsQuery(query: String) {
        _uiState.update { it.copy(mapsQuery = query) }
    }

    fun runMapsGrounding() {
        val query = _uiState.value.mapsQuery.trim()
        if (query.isBlank()) return

        _uiState.update { it.copy(isMapsLoading = true) }
        viewModelScope.launch {
            val res = repository.generateWithMapsGrounding(query)
            res.onSuccess { (answer, sources) ->
                _uiState.update {
                    it.copy(
                        mapsResult = answer,
                        mapsSources = sources,
                        isMapsLoading = false
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isMapsLoading = false,
                        snackbarMessage = "Maps grounding error: ${err.message}"
                    )
                }
            }
        }
    }

    // --- History Actions ---
    fun toggleFavoriteHistory(item: StudioHistoryEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(item)
        }
    }

    fun deleteHistoryItem(item: StudioHistoryEntity) {
        viewModelScope.launch {
            repository.deleteHistoryItem(item)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _uiState.update { it.copy(snackbarMessage = "History cleared.") }
        }
    }

    // --- Madawi Layering Protocol Actions ---
    fun selectMadawiFormula(formulaId: String) {
        _uiState.update { state ->
            val existing = state.madawiFormulaRecords[formulaId]
            val stageEval = when (state.selectedEvaluationStage) {
                EvaluationStage.STAGE_30M -> existing?.stage30m
                EvaluationStage.STAGE_3H -> existing?.stage3h
                EvaluationStage.STAGE_6H -> existing?.stage6h
            } ?: StageEvaluation()

            state.copy(
                selectedMadawiFormulaId = formulaId,
                currentAttractiveness = stageEval.attractiveness,
                currentProjection = stageEval.projection,
                currentLongevity = stageEval.longevity,
                currentBalance = stageEval.balance,
                currentLuxuryFeel = stageEval.luxuryFeel
            )
        }
    }

    fun selectEvaluationStage(stage: EvaluationStage) {
        _uiState.update { state ->
            val existing = state.madawiFormulaRecords[state.selectedMadawiFormulaId]
            val stageEval = when (stage) {
                EvaluationStage.STAGE_30M -> existing?.stage30m
                EvaluationStage.STAGE_3H -> existing?.stage3h
                EvaluationStage.STAGE_6H -> existing?.stage6h
            } ?: StageEvaluation()

            state.copy(
                selectedEvaluationStage = stage,
                currentAttractiveness = stageEval.attractiveness,
                currentProjection = stageEval.projection,
                currentLongevity = stageEval.longevity,
                currentBalance = stageEval.balance,
                currentLuxuryFeel = stageEval.luxuryFeel
            )
        }
    }

    fun updateCriteriaScores(
        attractiveness: Float,
        projection: Float,
        longevity: Float,
        balance: Float,
        luxury: Float
    ) {
        _uiState.update {
            it.copy(
                currentAttractiveness = attractiveness,
                currentProjection = projection,
                currentLongevity = longevity,
                currentBalance = balance,
                currentLuxuryFeel = luxury
            )
        }
    }

    fun saveStageEvaluation() {
        userModifiedMadawi = true
        val state = _uiState.value
        val formula = MadawiFormulas.allFormulas.firstOrNull { it.id == state.selectedMadawiFormulaId } ?: MadawiFormulas.MASTER
        val stage = state.selectedEvaluationStage

        val newStageEval = StageEvaluation(
            attractiveness = state.currentAttractiveness,
            projection = state.currentProjection,
            longevity = state.currentLongevity,
            balance = state.currentBalance,
            luxuryFeel = state.currentLuxuryFeel
        )

        val oldRecord = state.madawiFormulaRecords[formula.id] ?: FormulaScoreRecord(formulaId = formula.id)
        val updatedRecord = when (stage) {
            EvaluationStage.STAGE_30M -> oldRecord.copy(stage30m = newStageEval)
            EvaluationStage.STAGE_3H -> oldRecord.copy(stage3h = newStageEval)
            EvaluationStage.STAGE_6H -> oldRecord.copy(stage6h = newStageEval)
        }

        val updatedMap = state.madawiFormulaRecords.toMutableMap().apply {
            put(formula.id, updatedRecord)
        }

        val winner = MadawiEvaluationEngine.evaluateWinner(updatedMap)

        _uiState.update {
            it.copy(
                madawiFormulaRecords = updatedMap,
                madawiWinnerResult = winner,
                snackbarMessage = "ارزیابی ${formula.titleFa} در مرحله ${stage.labelFa} با میانگین ${String.format("%.1f", newStageEval.average)}/۱۰ ثبت شد."
            )
        }

        viewModelScope.launch {
            repository.persistMadawiRecords(updatedMap)

            val jsonDetails = org.json.JSONObject().apply {
                put("formulaId", formula.id)
                put("stage", stage.name)
                put("attractiveness", newStageEval.attractiveness.toDouble())
                put("projection", newStageEval.projection.toDouble())
                put("longevity", newStageEval.longevity.toDouble())
                put("balance", newStageEval.balance.toDouble())
                put("luxuryFeel", newStageEval.luxuryFeel.toDouble())
                put("stageAverage", newStageEval.average.toDouble())
                put("overallFormulaScore", updatedRecord.overallScore.toDouble())
            }.toString()

            repository.saveMadawiRecord(
                formulaName = formula.titleEn + " - " + formula.titleFa,
                stage = stage.labelFa,
                scoreSummary = "میانگین مرحله: ${String.format("%.2f", newStageEval.average)} | امتیاز کل: ${String.format("%.2f", updatedRecord.overallScore)}",
                detailsJson = jsonDetails
            )
        }
    }

    fun startLayeringTimer(minutes: Int = 7) {
        val totalSeconds = minutes * 60
        _uiState.update {
            it.copy(
                isLayeringTimerRunning = true,
                layeringTimerSecondsLeft = totalSeconds,
                snackbarMessage = "تایمر لایه‌بندی $minutes دقیقه‌ای آغاز شد. لطفاً پیش از اسپری دوم صبر کنید."
            )
        }
    }

    fun cancelLayeringTimer() {
        _uiState.update {
            it.copy(
                isLayeringTimerRunning = false,
                layeringTimerSecondsLeft = 0
            )
        }
    }
}
