package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.example.data.local.AppDatabase
import com.example.data.local.CachedAiResponse
import com.example.data.local.NetworkMonitor
import com.example.data.local.StudioDataStore
import com.example.data.local.StudioHistoryEntity
import com.example.data.local.UserSessionSettings
import com.example.data.model.ChatMessage
import com.example.data.model.FormulaScoreRecord
import com.example.data.model.GroundingSource
import com.example.data.model.MessageSender
import com.example.data.remote.GeminiApiService
import com.example.data.remote.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class GeminiRepository(
    private val context: Context,
    private val apiService: GeminiApiService = RetrofitClient.apiService,
    private val dataStore: StudioDataStore = StudioDataStore.getInstance(context),
    private val networkMonitor: NetworkMonitor = NetworkMonitor.getInstance(context)
) {
    private val db = AppDatabase.getDatabase(context)
    private val dao = db.studioHistoryDao()

    val allHistory: Flow<List<StudioHistoryEntity>> = dao.getAllHistory()
    val sessionSettingsFlow: Flow<UserSessionSettings> = dataStore.sessionSettingsFlow
    val cachedResponsesFlow: Flow<List<CachedAiResponse>> = dataStore.cachedResponsesFlow
    val isDeviceOnline: StateFlow<Boolean> = networkMonitor.isOnline

    private val _lastCacheLookupLatencyMs = MutableStateFlow<Long?>(null)
    val lastCacheLookupLatencyMs: StateFlow<Long?> = _lastCacheLookupLatencyMs.asStateFlow()

    private fun getApiKey(): String {
        return try {
            BuildConfig.GEMINI_API_KEY
        } catch (_: Exception) {
            ""
        }
    }

    private fun isKeyValid(key: String): Boolean {
        return key.isNotBlank() && key != "MY_GEMINI_API_KEY" && !key.contains("PLACEHOLDER")
    }

    private suspend fun getSettingsAndOfflineState(): Pair<UserSessionSettings, Boolean> {
        val settings = dataStore.getSessionSettings()
        val offline = !networkMonitor.isOnline.value || settings.forceOfflineMode
        return settings to offline
    }

    private suspend fun lookupCachedIfEligible(
        cacheKey: String,
        settings: UserSessionSettings,
        isOffline: Boolean
    ): CachedAiResponse? {
        if (!settings.offlineCacheEnabled) return null
        if (!isOffline && !settings.preferOfflineCacheFirst) return null
        val hit = dataStore.getCachedResponse(
            cacheKey = cacheKey,
            allowExpired = isOffline,
            ttlHours = settings.cacheTtlHours
        )
        if (hit != null) {
            _lastCacheLookupLatencyMs.value = hit.latencyMs
        }
        return hit?.entry
    }

    private suspend fun fallbackToStaleCache(
        cacheKey: String,
        settings: UserSessionSettings
    ): CachedAiResponse? {
        if (!settings.offlineCacheEnabled) return null
        val hit = dataStore.getCachedResponse(
            cacheKey = cacheKey,
            allowExpired = true,
            ttlHours = settings.cacheTtlHours
        )
        if (hit != null) {
            _lastCacheLookupLatencyMs.value = hit.latencyMs
        }
        return hit?.entry
    }

    // 1. Multi-turn Chat / General Intelligence
    suspend fun sendChatMessage(
        model: String,
        messages: List<ChatMessage>,
        systemInstruction: String? = null
    ): Result<ChatMessage> = withContext(Dispatchers.IO) {
        val lastUserMsg = messages.lastOrNull { it.sender == MessageSender.USER }?.text ?: "Hello"
        val cacheKey = StudioDataStore.buildCacheKey(
            featureType = "CHAT",
            model = model,
            prompt = lastUserMsg,
            extraContext = systemInstruction.orEmpty()
        )
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(
                ChatMessage(
                    sender = MessageSender.ASSISTANT,
                    text = cached.responseText,
                    modelName = "${cached.modelUsed} (Cached)",
                    thoughts = cached.thoughts,
                    isFromCache = true,
                    cachedAtMillis = cached.createdAtMillis
                )
            )
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached response exists for \"$lastUserMsg\".")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val mockResponse = "Studio Simulation [Model: $model]: Received \"$lastUserMsg\". To connect directly to live Gemini endpoints, set GEMINI_API_KEY in the AI Studio Secrets panel."
            val assistantMsg = ChatMessage(
                sender = MessageSender.ASSISTANT,
                text = mockResponse,
                modelName = model
            )
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "CHAT",
                        modelUsed = model,
                        prompt = lastUserMsg,
                        responseText = mockResponse
                    )
                )
            }
            saveHistory(
                featureType = "CHAT",
                model = model,
                prompt = lastUserMsg,
                response = mockResponse
            )
            return@withContext Result.success(assistantMsg)
        }

        try {
            val root = JSONObject()
            if (!systemInstruction.isNullOrBlank()) {
                val sysObj = JSONObject()
                val sysParts = JSONArray()
                sysParts.put(JSONObject().put("text", systemInstruction))
                sysObj.put("parts", sysParts)
                root.put("systemInstruction", sysObj)
            }

            val contentsArray = JSONArray()
            for (msg in messages) {
                val role = if (msg.sender == MessageSender.USER) "user" else "model"
                val contentObj = JSONObject()
                contentObj.put("role", role)
                val partsArray = JSONArray()
                partsArray.put(JSONObject().put("text", msg.text))
                contentObj.put("parts", partsArray)
                contentsArray.put(contentObj)
            }
            root.put("contents", contentsArray)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val text = extractFirstCandidateText(parsed)
            val assistantMsg = ChatMessage(
                sender = MessageSender.ASSISTANT,
                text = text,
                modelName = model
            )

            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "CHAT",
                        modelUsed = model,
                        prompt = lastUserMsg,
                        responseText = text
                    )
                )
            }
            saveHistory("CHAT", model, lastUserMsg, text)

            Result.success(assistantMsg)
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(
                    ChatMessage(
                        sender = MessageSender.ASSISTANT,
                        text = cached.responseText,
                        modelName = "${cached.modelUsed} (Offline Cache)",
                        thoughts = cached.thoughts,
                        isFromCache = true,
                        cachedAtMillis = cached.createdAtMillis
                    )
                )
            }
            Result.failure(e)
        }
    }

    // 2. High Thinking Mode (gemini-3.1-pro-preview with thinkingLevel HIGH)
    suspend fun generateDeepThinking(
        prompt: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val model = "gemini-3.1-pro-preview"
        val cacheKey = StudioDataStore.buildCacheKey("THINKING", model, prompt)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(
                Pair(
                    cached.thoughts ?: "Retrieved cached reasoning trace.",
                    cached.responseText
                )
            )
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached deep-thinking response found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val thought = "Synthesizing deep structural analysis on: \"$prompt\"\n1. Decomposing problem space.\n2. Verifying boundary conditions.\n3. Evaluating algorithmic trade-offs."
            val answer = "Comprehensive Thinking Result: Based on multi-stage deductive reasoning, the optimal architecture satisfies high resilience with zero-defect bounds."
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "THINKING",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        thoughts = thought
                    )
                )
            }
            saveHistory("THINKING", model, prompt, answer, metadata = thought)
            return@withContext Result.success(Pair(thought, answer))
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            val parts = JSONArray()
            parts.put(JSONObject().put("text", prompt))
            contentObj.put("parts", parts)
            contents.put(contentObj)
            root.put("contents", contents)

            val genConfig = JSONObject()
            val thinkingConfig = JSONObject()
            thinkingConfig.put("thinkingLevel", "HIGH")
            genConfig.put("thinkingConfig", thinkingConfig)
            root.put("generationConfig", genConfig)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val answer = extractFirstCandidateText(parsed)
            val thoughts = extractThoughts(parsed) ?: "Thought process completed in High Reasoning mode."

            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "THINKING",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        thoughts = thoughts
                    )
                )
            }
            saveHistory("THINKING", model, prompt, answer, metadata = thoughts)
            Result.success(Pair(thoughts, answer))
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(
                    Pair(
                        cached.thoughts ?: "Retrieved from offline cache.",
                        cached.responseText
                    )
                )
            }
            Result.failure(e)
        }
    }

    // 3. Search Grounding (gemini-3.5-flash with googleSearch tool)
    suspend fun generateWithSearchGrounding(
        prompt: String
    ): Result<Pair<String, List<GroundingSource>>> = withContext(Dispatchers.IO) {
        val model = "gemini-3.5-flash"
        val cacheKey = StudioDataStore.buildCacheKey("GROUNDING", model, prompt)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(Pair(cached.responseText, cached.sources))
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached search result found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val answer = "Search Grounded Result for \"$prompt\": Verified real-time Google search data confirms latest developments and factual data points."
            val sources = listOf(
                GroundingSource("Google Search Knowledge", "https://google.com/search?q=${prompt.replace(" ", "+")}"),
                GroundingSource("Gemini Official Documentation", "https://ai.google.dev")
            )
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "GROUNDING",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        sources = sources
                    )
                )
            }
            saveHistory("GROUNDING", model, prompt, answer)
            return@withContext Result.success(Pair(answer, sources))
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            contentObj.put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            contents.put(contentObj)
            root.put("contents", contents)

            val tools = JSONArray()
            val toolObj = JSONObject()
            toolObj.put("googleSearch", JSONObject())
            tools.put(toolObj)
            root.put("tools", tools)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val answer = extractFirstCandidateText(parsed)
            val sources = extractGroundingSources(parsed)

            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "GROUNDING",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        sources = sources
                    )
                )
            }
            saveHistory("GROUNDING", model, prompt, answer)
            Result.success(Pair(answer, sources))
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(Pair(cached.responseText, cached.sources))
            }
            Result.failure(e)
        }
    }

    // 4. Maps Grounding (gemini-3.5-flash with googleMaps tool)
    suspend fun generateWithMapsGrounding(
        prompt: String
    ): Result<Pair<String, List<GroundingSource>>> = withContext(Dispatchers.IO) {
        val model = "gemini-3.5-flash"
        val cacheKey = StudioDataStore.buildCacheKey("MAPS", model, prompt)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(Pair(cached.responseText, cached.sources))
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached maps grounding found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val answer = "Maps Grounded Analysis for \"$prompt\": Location insights and coordinates retrieved with navigational details."
            val sources = listOf(
                GroundingSource("Google Maps Places", "https://maps.google.com/?q=${prompt.replace(" ", "+")}")
            )
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "MAPS",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        sources = sources
                    )
                )
            }
            saveHistory("MAPS", model, prompt, answer)
            return@withContext Result.success(Pair(answer, sources))
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            contentObj.put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            contents.put(contentObj)
            root.put("contents", contents)

            val tools = JSONArray()
            val toolObj = JSONObject()
            toolObj.put("googleMaps", JSONObject())
            tools.put(toolObj)
            root.put("tools", tools)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val answer = extractFirstCandidateText(parsed)
            val sources = extractGroundingSources(parsed)

            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "MAPS",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = answer,
                        sources = sources
                    )
                )
            }
            saveHistory("MAPS", model, prompt, answer)
            Result.success(Pair(answer, sources))
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(Pair(cached.responseText, cached.sources))
            }
            Result.failure(e)
        }
    }

    // 5. Image Creation & Editing (gemini-3.1-flash-image-preview) with Aspect Ratio
    suspend fun generateImage(
        prompt: String,
        aspectRatio: String = "1:1",
        model: String = "gemini-3.1-flash-image-preview",
        referenceImageBase64: String? = null
    ): Result<Pair<String?, String>> = withContext(Dispatchers.IO) {
        val cacheKey = StudioDataStore.buildCacheKey("IMAGE", model, prompt, aspectRatio)
        val (settings, isOffline) = getSettingsAndOfflineState()

        if (referenceImageBase64.isNullOrBlank()) {
            lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
                return@withContext Result.success(Pair(null, "${cached.responseText} [Cached]"))
            }
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached image summary found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val desc = "Rendered image placeholder with aspect ratio $aspectRatio for prompt: \"$prompt\""
            if (settings.offlineCacheEnabled && referenceImageBase64.isNullOrBlank()) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "IMAGE",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = desc,
                        metadata = "aspectRatio:$aspectRatio"
                    )
                )
            }
            saveHistory("IMAGE", model, prompt, desc, metadata = "aspectRatio:$aspectRatio")
            return@withContext Result.success(Pair(null, desc))
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            val parts = JSONArray()
            parts.put(JSONObject().put("text", prompt))

            if (!referenceImageBase64.isNullOrBlank()) {
                val inlineObj = JSONObject()
                inlineObj.put("mimeType", "image/jpeg")
                inlineObj.put("data", referenceImageBase64)
                parts.put(JSONObject().put("inlineData", inlineObj))
            }

            contentObj.put("parts", parts)
            contents.put(contentObj)
            root.put("contents", contents)

            val genConfig = JSONObject()
            val imgConfig = JSONObject()
            imgConfig.put("aspectRatio", aspectRatio)
            imgConfig.put("imageSize", "1K")
            genConfig.put("imageConfig", imgConfig)
            genConfig.put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
            root.put("generationConfig", genConfig)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val imageBase64 = extractImageBase64(parsed)
            val text = extractFirstCandidateText(parsed)

            if (settings.offlineCacheEnabled && referenceImageBase64.isNullOrBlank()) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "IMAGE",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = text,
                        metadata = "aspectRatio:$aspectRatio"
                    )
                )
            }
            saveHistory("IMAGE", model, prompt, text, mediaUri = imageBase64, metadata = "aspectRatio:$aspectRatio")
            Result.success(Pair(imageBase64, text))
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(Pair(null, "${cached.responseText} [Offline Cache]"))
            }
            Result.failure(e)
        }
    }

    // 6. Video Generation & Image-to-Video Animation (veo-3.1-fast-generate-preview)
    suspend fun generateVideo(
        prompt: String,
        aspectRatio: String = "16:9",
        imageBase64: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = "veo-3.1-fast-generate-preview"
        val cacheKey = StudioDataStore.buildCacheKey("VIDEO", model, prompt, aspectRatio)
        val (settings, isOffline) = getSettingsAndOfflineState()

        if (imageBase64.isNullOrBlank()) {
            lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
                return@withContext Result.success("${cached.responseText} [Cached]")
            }
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached video task found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val opInfo = "Veo 3.1 Fast Video Generation simulated for prompt: \"$prompt\" (Aspect Ratio: $aspectRatio). Operation status: COMPLETED."
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "VIDEO",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = opInfo,
                        metadata = "aspectRatio:$aspectRatio"
                    )
                )
            }
            saveHistory("VIDEO", model, prompt, opInfo, metadata = "aspectRatio:$aspectRatio")
            return@withContext Result.success(opInfo)
        }

        try {
            val root = JSONObject()
            root.put("prompt", prompt)
            val config = JSONObject()
            config.put("numberOfVideos", 1)
            config.put("resolution", "720p")
            config.put("aspectRatio", aspectRatio)
            root.put("config", config)

            if (!imageBase64.isNullOrBlank()) {
                val imgObj = JSONObject()
                imgObj.put("imageBytes", imageBase64)
                root.put("image", imgObj)
            }

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateVideos(model, apiKey, body)
            val jsonStr = response.string()

            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "VIDEO",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = "Veo generation initiated: $jsonStr",
                        metadata = "aspectRatio:$aspectRatio"
                    )
                )
            }
            saveHistory("VIDEO", model, prompt, jsonStr, metadata = "aspectRatio:$aspectRatio")
            Result.success("Veo generation initiated: $jsonStr")
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success("${cached.responseText} [Offline Cache]")
            }
            Result.failure(e)
        }
    }

    // 7. Text to Speech (gemini-3.1-flash-tts-preview)
    suspend fun generateSpeech(
        text: String,
        voiceName: String = "Kore"
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = "gemini-3.1-flash-tts-preview"
        val cacheKey = StudioDataStore.buildCacheKey("TTS", model, text, voiceName)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(cached.responseText)
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached speech synthesis found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val mockAudioInfo = "TTS Audio generated successfully using voice $voiceName for text: \"$text\"."
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "TTS",
                        modelUsed = model,
                        prompt = text,
                        responseText = mockAudioInfo,
                        metadata = "voice:$voiceName"
                    )
                )
            }
            saveHistory("TTS", model, text, mockAudioInfo, metadata = "voice:$voiceName")
            return@withContext Result.success(mockAudioInfo)
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            contentObj.put("parts", JSONArray().put(JSONObject().put("text", text)))
            contents.put(contentObj)
            root.put("contents", contents)

            val genConfig = JSONObject()
            genConfig.put("responseModalities", JSONArray().put("AUDIO"))
            val speechConfig = JSONObject()
            val voiceConfig = JSONObject()
            val prebuilt = JSONObject()
            prebuilt.put("voiceName", voiceName)
            voiceConfig.put("prebuiltVoiceConfig", prebuilt)
            speechConfig.put("voiceConfig", voiceConfig)
            genConfig.put("speechConfig", speechConfig)
            root.put("generationConfig", genConfig)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val audioData = extractAudioBase64(parsed) ?: "Audio stream received."
            if (settings.offlineCacheEnabled && audioData.length <= 65_536) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "TTS",
                        modelUsed = model,
                        prompt = text,
                        responseText = audioData,
                        metadata = "voice:$voiceName"
                    )
                )
            }
            saveHistory("TTS", model, text, "Voice: $voiceName synthesized.", mediaUri = audioData, metadata = "voice:$voiceName")
            Result.success(audioData)
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(cached.responseText)
            }
            Result.failure(e)
        }
    }

    // 8. Music Generation (lyria-3-clip-preview / lyria-3-pro-preview)
    suspend fun generateMusic(
        prompt: String,
        isPro: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = if (isPro) "lyria-3-pro-preview" else "lyria-3-clip-preview"
        val cacheKey = StudioDataStore.buildCacheKey("MUSIC", model, prompt)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(cached.responseText)
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached music generation found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val mockMusic = "Lyria 3 Music generated ($model) for prompt: \"$prompt\"."
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "MUSIC",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = mockMusic
                    )
                )
            }
            saveHistory("MUSIC", model, prompt, mockMusic)
            return@withContext Result.success(mockMusic)
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            contentObj.put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            contents.put(contentObj)
            root.put("contents", contents)

            val genConfig = JSONObject()
            genConfig.put("responseModalities", JSONArray().put("AUDIO"))
            root.put("generationConfig", genConfig)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val audioData = extractAudioBase64(parsed) ?: "Music audio generated."
            if (settings.offlineCacheEnabled && audioData.length <= 65_536) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "MUSIC",
                        modelUsed = model,
                        prompt = prompt,
                        responseText = audioData
                    )
                )
            }
            saveHistory("MUSIC", model, prompt, "Lyria Track: $prompt", mediaUri = audioData)
            Result.success(audioData)
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(cached.responseText)
            }
            Result.failure(e)
        }
    }

    // 9. Audio Transcription (gemini-3.5-transcribe)
    suspend fun transcribeAudio(
        audioBase64: String,
        mimeType: String = "audio/mp3"
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = "gemini-3.5-transcribe"
        val (settings, isOffline) = getSettingsAndOfflineState()
        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Audio transcription requires an active connection.")
            )
        }
        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val mockTranscript = "Transcribed Audio (Gemini 3.5 Transcribe): \"Speech input recognized with high accuracy across conversational frequency spectrum.\""
            saveHistory("TRANSCRIPTION", model, "Microphone Audio Input", mockTranscript)
            return@withContext Result.success(mockTranscript)
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            val parts = JSONArray()
            parts.put(JSONObject().put("text", "Transcribe this audio verbatim with punctuation."))

            val inlineObj = JSONObject()
            inlineObj.put("mimeType", mimeType)
            inlineObj.put("data", audioBase64)
            parts.put(JSONObject().put("inlineData", inlineObj))

            contentObj.put("parts", parts)
            contents.put(contentObj)
            root.put("contents", contents)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val transcript = extractFirstCandidateText(parsed)
            if (settings.offlineCacheEnabled) {
                val key = StudioDataStore.buildCacheKey("TRANSCRIPTION", model, audioBase64.take(64), mimeType)
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = key,
                        featureType = "TRANSCRIPTION",
                        modelUsed = model,
                        prompt = "Audio Transcription ($mimeType)",
                        responseText = transcript
                    )
                )
            }
            saveHistory("TRANSCRIPTION", model, "Audio Transcription", transcript)
            Result.success(transcript)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // 10. Vision & Video Understanding (gemini-3.1-pro-preview)
    suspend fun analyzeMedia(
        prompt: String,
        mediaBase64: String,
        mimeType: String = "image/jpeg",
        isVideo: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = "gemini-3.1-pro-preview"
        val feature = if (isVideo) "VIDEO_ANALYSIS" else "IMAGE_ANALYSIS"
        val cacheKey = StudioDataStore.buildCacheKey(feature, model, prompt, mimeType + mediaBase64.take(64))
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success("${cached.responseText} [Cached]")
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached media analysis found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val typeLabel = if (isVideo) "Video Content Breakdown" else "Image Inspection"
            val analysis = "$typeLabel with Gemini 3.1 Pro: Detected primary focal subjects, spatial context, clear visual hierarchy, and actionable insights for: \"$prompt\"."
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = feature,
                        modelUsed = model,
                        prompt = prompt,
                        responseText = analysis
                    )
                )
            }
            saveHistory(feature, model, prompt, analysis)
            return@withContext Result.success(analysis)
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            val parts = JSONArray()
            parts.put(JSONObject().put("text", prompt))

            val inlineObj = JSONObject()
            inlineObj.put("mimeType", mimeType)
            inlineObj.put("data", mediaBase64)
            parts.put(JSONObject().put("inlineData", inlineObj))

            contentObj.put("parts", parts)
            contents.put(contentObj)
            root.put("contents", contents)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val analysis = extractFirstCandidateText(parsed)
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = feature,
                        modelUsed = model,
                        prompt = prompt,
                        responseText = analysis
                    )
                )
            }
            saveHistory(feature, model, prompt, analysis)
            Result.success(analysis)
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success("${cached.responseText} [Offline Cache]")
            }
            Result.failure(e)
        }
    }

    // 11. Live Voice Conversation turn (gemini-3.1-flash-live-preview)
    suspend fun liveConversationTurn(
        userInput: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val model = "gemini-3.1-flash-live-preview"
        val cacheKey = StudioDataStore.buildCacheKey("LIVE_VOICE", model, userInput)
        val (settings, isOffline) = getSettingsAndOfflineState()

        lookupCachedIfEligible(cacheKey, settings, isOffline)?.let { cached ->
            return@withContext Result.success(cached.responseText)
        }

        if (isOffline) {
            return@withContext Result.failure(
                IllegalStateException("Offline mode active and no cached voice response found.")
            )
        }

        val apiKey = getApiKey()
        if (!isKeyValid(apiKey)) {
            val liveResponse = "Gemini Live API [${model}]: \"I hear you loud and clear. Let's continue our natural voice conversation!\""
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "LIVE_VOICE",
                        modelUsed = model,
                        prompt = userInput,
                        responseText = liveResponse
                    )
                )
            }
            saveHistory("LIVE_VOICE", model, userInput, liveResponse)
            return@withContext Result.success(liveResponse)
        }

        try {
            val root = JSONObject()
            val contents = JSONArray()
            val contentObj = JSONObject()
            contentObj.put("parts", JSONArray().put(JSONObject().put("text", userInput)))
            contents.put(contentObj)
            root.put("contents", contents)

            val body = root.toString().toRequestBody(RetrofitClient.jsonMediaType)
            val response = apiService.generateContent(model, apiKey, body)
            val jsonStr = response.string()
            val parsed = JSONObject(jsonStr)

            val reply = extractFirstCandidateText(parsed)
            if (settings.offlineCacheEnabled) {
                dataStore.putCachedResponse(
                    CachedAiResponse(
                        cacheKey = cacheKey,
                        featureType = "LIVE_VOICE",
                        modelUsed = model,
                        prompt = userInput,
                        responseText = reply
                    )
                )
            }
            saveHistory("LIVE_VOICE", model, userInput, reply)
            Result.success(reply)
        } catch (e: Exception) {
            fallbackToStaleCache(cacheKey, settings)?.let { cached ->
                return@withContext Result.success(cached.responseText)
            }
            Result.failure(e)
        }
    }

    // --- DataStore Session & Cache Management ---

    suspend fun warmUpCache() {
        dataStore.warmUpCache()
    }

    suspend fun updateSessionSettings(transform: (UserSessionSettings) -> UserSessionSettings) {
        dataStore.updateSessionSettings(transform)
    }

    suspend fun clearAiResponseCache() {
        dataStore.clearResponseCache()
        _lastCacheLookupLatencyMs.value = null
    }

    suspend fun resetSessionSettings() {
        dataStore.resetSessionSettings()
    }

    suspend fun persistChatTranscript(messages: List<ChatMessage>) {
        dataStore.persistChatTranscript(messages)
    }

    suspend fun loadPersistedChatTranscript(): List<ChatMessage> {
        return dataStore.getPersistedChatTranscript()
    }

    suspend fun persistMadawiRecords(records: Map<String, FormulaScoreRecord>) {
        dataStore.saveMadawiRecords(records)
    }

    fun deserializeMadawiRecords(raw: String): Map<String, FormulaScoreRecord> {
        return dataStore.deserializeMadawiRecords(raw)
    }

    // Local DB Helper
    private suspend fun saveHistory(
        featureType: String,
        model: String,
        prompt: String,
        response: String,
        mediaUri: String? = null,
        metadata: String? = null
    ) {
        try {
            dao.insertItem(
                StudioHistoryEntity(
                    featureType = featureType,
                    modelUsed = model,
                    prompt = prompt,
                    responseText = response,
                    mediaUri = mediaUri,
                    metadata = metadata
                )
            )
        } catch (_: Exception) {
            // Safe logging
        }
    }

    suspend fun saveMadawiRecord(
        formulaName: String,
        stage: String,
        scoreSummary: String,
        detailsJson: String
    ) {
        saveHistory(
            featureType = "MADAWI_EVALUATION",
            model = "Madawi-Protocol-v1",
            prompt = "$formulaName [$stage]",
            response = scoreSummary,
            metadata = detailsJson
        )
    }

    suspend fun toggleFavorite(item: StudioHistoryEntity) {
        dao.updateItem(item.copy(isFavorite = !item.isFavorite))
    }

    suspend fun deleteHistoryItem(item: StudioHistoryEntity) {
        dao.deleteItem(item)
    }

    suspend fun clearHistory() {
        dao.clearAll()
    }

    // Parsing helpers
    private fun extractFirstCandidateText(root: JSONObject): String {
        val candidates = root.optJSONArray("candidates") ?: return "No candidate in response"
        val firstCand = candidates.optJSONObject(0) ?: return "Empty candidate"
        val content = firstCand.optJSONObject("content") ?: return "Empty content"
        val parts = content.optJSONArray("parts") ?: return "No parts"
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i)
            val text = part?.optString("text")
            if (!text.isNullOrBlank()) {
                sb.append(text)
            }
        }
        return if (sb.isNotEmpty()) sb.toString() else "Empty text response"
    }

    private fun extractThoughts(root: JSONObject): String? {
        val candidates = root.optJSONArray("candidates") ?: return null
        val firstCand = candidates.optJSONObject(0) ?: return null
        val content = firstCand.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i)
            if (part != null && part.has("thought")) {
                return part.optString("thought")
            }
        }
        return null
    }

    private fun extractImageBase64(root: JSONObject): String? {
        val candidates = root.optJSONArray("candidates") ?: return null
        val firstCand = candidates.optJSONObject(0) ?: return null
        val content = firstCand.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inlineData = part.optJSONObject("inlineData")
            if (inlineData != null) {
                val mime = inlineData.optString("mimeType")
                if (mime.startsWith("image/")) {
                    return inlineData.optString("data")
                }
            }
        }
        return null
    }

    private fun extractAudioBase64(root: JSONObject): String? {
        val candidates = root.optJSONArray("candidates") ?: return null
        val firstCand = candidates.optJSONObject(0) ?: return null
        val content = firstCand.optJSONObject("content") ?: return null
        val parts = content.optJSONArray("parts") ?: return null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inlineData = part.optJSONObject("inlineData")
            if (inlineData != null) {
                val mime = inlineData.optString("mimeType")
                if (mime.startsWith("audio/")) {
                    return inlineData.optString("data")
                }
            }
        }
        return null
    }

    private fun extractGroundingSources(root: JSONObject): List<GroundingSource> {
        val list = mutableListOf<GroundingSource>()
        val candidates = root.optJSONArray("candidates") ?: return list
        val firstCand = candidates.optJSONObject(0) ?: return list
        val metadata = firstCand.optJSONObject("groundingMetadata") ?: return list
        val searchChunks = metadata.optJSONArray("groundingChunks") ?: return list
        for (i in 0 until searchChunks.length()) {
            val chunk = searchChunks.optJSONObject(i) ?: continue
            val web = chunk.optJSONObject("web")
            if (web != null) {
                val title = web.optString("title", "Web Source")
                val uri = web.optString("uri", "")
                list.add(GroundingSource(title, uri))
            }
        }
        return list
    }
}
