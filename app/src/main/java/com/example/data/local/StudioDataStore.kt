package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ChatMessage
import com.example.data.model.FormulaScoreRecord
import com.example.data.model.GroundingSource
import com.example.data.model.MessageSender
import com.example.data.model.PredefinedPersonas
import com.example.data.model.StageEvaluation
import com.example.data.model.StudioTab
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private val Context.studioPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gemini_studio_datastore"
)

data class UserSessionSettings(
    val lastActiveTabName: String = StudioTab.CHAT.name,
    val selectedChatModel: String = "gemini-3.5-flash",
    val selectedPersonaId: String = PredefinedPersonas.list.first().id,
    val isHighThinking: Boolean = false,
    val selectedAspectRatio: String = "1:1",
    val isProImage: Boolean = false,
    val videoAspectRatio: String = "16:9",
    val isProMusic: Boolean = false,
    val selectedVoice: String = "Kore",
    val offlineCacheEnabled: Boolean = true,
    val preferOfflineCacheFirst: Boolean = false,
    val forceOfflineMode: Boolean = false,
    val cacheTtlHours: Int = 24,
    val cacheHitCount: Long = 0L,
    val lastSyncTimestamp: Long = 0L,
    val madawiRecordsJson: String = ""
)

data class CachedAiResponse(
    val cacheKey: String,
    val featureType: String,
    val modelUsed: String,
    val prompt: String,
    val responseText: String,
    val thoughts: String? = null,
    val sources: List<GroundingSource> = emptyList(),
    val metadata: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastAccessedAtMillis: Long = System.currentTimeMillis(),
    val hitCount: Int = 0
)

data class CacheLookupResult(
    val entry: CachedAiResponse,
    val isStale: Boolean,
    val latencyMs: Long
)

/**
 * High-speed two-tier persistence layer backed by Jetpack Preferences DataStore (L2)
 * and a synchronized in-memory index (L1) for sub-millisecond local retrieval and
 * resilient offline-first AI responses.
 */
class StudioDataStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val cacheMutex = Mutex()
    private val memoryCache = ConcurrentHashMap<String, CachedAiResponse>()
    @Volatile
    private var isMemoryCacheHydrated = false

    val sessionSettingsFlow: Flow<UserSessionSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> mapPreferencesToSettings(prefs) }

    val cachedResponsesFlow: Flow<List<CachedAiResponse>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val json = prefs[KEY_AI_RESPONSE_CACHE].orEmpty()
            deserializeCachedResponses(json).sortedByDescending { it.lastAccessedAtMillis }
        }

    suspend fun getSessionSettings(): UserSessionSettings {
        return sessionSettingsFlow.first()
    }

    suspend fun updateSessionSettings(transform: (UserSessionSettings) -> UserSessionSettings) {
        dataStore.edit { prefs ->
            val current = mapPreferencesToSettings(prefs)
            val updated = transform(current)
            prefs[KEY_LAST_ACTIVE_TAB] = updated.lastActiveTabName
            prefs[KEY_SELECTED_CHAT_MODEL] = updated.selectedChatModel
            prefs[KEY_SELECTED_PERSONA_ID] = updated.selectedPersonaId
            prefs[KEY_IS_HIGH_THINKING] = updated.isHighThinking
            prefs[KEY_SELECTED_ASPECT_RATIO] = updated.selectedAspectRatio
            prefs[KEY_IS_PRO_IMAGE] = updated.isProImage
            prefs[KEY_VIDEO_ASPECT_RATIO] = updated.videoAspectRatio
            prefs[KEY_IS_PRO_MUSIC] = updated.isProMusic
            prefs[KEY_SELECTED_VOICE] = updated.selectedVoice
            prefs[KEY_OFFLINE_CACHE_ENABLED] = updated.offlineCacheEnabled
            prefs[KEY_PREFER_CACHE_FIRST] = updated.preferOfflineCacheFirst
            prefs[KEY_FORCE_OFFLINE_MODE] = updated.forceOfflineMode
            prefs[KEY_CACHE_TTL_HOURS] = updated.cacheTtlHours.coerceIn(1, 720)
            prefs[KEY_CACHE_HIT_COUNT] = updated.cacheHitCount
            prefs[KEY_LAST_SYNC_TIMESTAMP] = updated.lastSyncTimestamp
            prefs[KEY_MADAWI_RECORDS_JSON] = updated.madawiRecordsJson
        }
    }

    suspend fun resetSessionSettings() {
        val defaults = UserSessionSettings()
        updateSessionSettings { current ->
            defaults.copy(
                cacheHitCount = current.cacheHitCount,
                madawiRecordsJson = current.madawiRecordsJson
            )
        }
    }

    // --- High-Speed L1 + L2 AI Response Cache ---

    suspend fun warmUpCache() {
        if (isMemoryCacheHydrated) return
        cacheMutex.withLock {
            if (isMemoryCacheHydrated) return
            val prefs = dataStore.data.catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }.first()
            val items = deserializeCachedResponses(prefs[KEY_AI_RESPONSE_CACHE].orEmpty())
            memoryCache.clear()
            items.forEach { memoryCache[it.cacheKey] = it }
            isMemoryCacheHydrated = true
        }
    }

    suspend fun getCachedResponse(
        cacheKey: String,
        allowExpired: Boolean,
        ttlHours: Int
    ): CacheLookupResult? {
        val startNs = System.nanoTime()
        warmUpCache()

        val entry = memoryCache[cacheKey] ?: return null
        val now = System.currentTimeMillis()
        val ttlMillis = ttlHours.coerceAtLeast(1) * 3_600_000L
        val isExpired = (now - entry.createdAtMillis) > ttlMillis

        if (isExpired && !allowExpired) {
            return null
        }

        val updatedEntry = entry.copy(
            lastAccessedAtMillis = now,
            hitCount = entry.hitCount + 1
        )
        memoryCache[cacheKey] = updatedEntry

        cacheMutex.withLock {
            dataStore.edit { prefs ->
                val currentHits = prefs[KEY_CACHE_HIT_COUNT] ?: 0L
                prefs[KEY_CACHE_HIT_COUNT] = currentHits + 1L
                prefs[KEY_AI_RESPONSE_CACHE] = serializeCachedResponses(memoryCache.values.toList())
            }
        }

        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        return CacheLookupResult(
            entry = updatedEntry,
            isStale = isExpired,
            latencyMs = elapsedMs
        )
    }

    suspend fun putCachedResponse(entry: CachedAiResponse, maxEntries: Int = DEFAULT_MAX_CACHE_ENTRIES) {
        warmUpCache()
        cacheMutex.withLock {
            val now = System.currentTimeMillis()
            val normalized = entry.copy(
                createdAtMillis = if (entry.createdAtMillis > 0L) entry.createdAtMillis else now,
                lastAccessedAtMillis = now
            )
            memoryCache[normalized.cacheKey] = normalized

            // LRU eviction if cache exceeds bounded capacity
            if (memoryCache.size > maxEntries) {
                val sortedByRecency = memoryCache.values.sortedByDescending { it.lastAccessedAtMillis }
                val keepKeys = sortedByRecency.take(maxEntries).map { it.cacheKey }.toSet()
                memoryCache.keys.retainAll(keepKeys)
            }

            dataStore.edit { prefs ->
                prefs[KEY_AI_RESPONSE_CACHE] = serializeCachedResponses(memoryCache.values.toList())
                prefs[KEY_LAST_SYNC_TIMESTAMP] = now
            }
        }
    }

    suspend fun clearResponseCache() {
        cacheMutex.withLock {
            memoryCache.clear()
            isMemoryCacheHydrated = true
            dataStore.edit { prefs ->
                prefs.remove(KEY_AI_RESPONSE_CACHE)
                prefs[KEY_CACHE_HIT_COUNT] = 0L
            }
        }
    }

    // --- Persisted Chat Transcript Snapshot ---

    suspend fun persistChatTranscript(messages: List<ChatMessage>, maxMessages: Int = 30) {
        val trimmed = messages.takeLast(maxMessages)
        val array = JSONArray()
        for (msg in trimmed) {
            val obj = JSONObject().apply {
                put("id", msg.id)
                put("sender", msg.sender.name)
                put("text", msg.text)
                put("timestamp", msg.timestamp)
                put("modelName", msg.modelName)
                if (msg.thoughts != null) put("thoughts", msg.thoughts)
                put("isFromCache", msg.isFromCache)
                if (msg.cachedAtMillis != null) put("cachedAtMillis", msg.cachedAtMillis)
            }
            array.put(obj)
        }
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_TRANSCRIPT_JSON] = array.toString()
        }
    }

    suspend fun getPersistedChatTranscript(): List<ChatMessage> {
        val prefs = dataStore.data.catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }.first()
        val raw = prefs[KEY_CHAT_TRANSCRIPT_JSON].orEmpty()
        if (raw.isBlank()) return emptyList()

        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val senderName = obj.optString("sender", MessageSender.ASSISTANT.name)
                    val sender = runCatching { MessageSender.valueOf(senderName) }
                        .getOrDefault(MessageSender.ASSISTANT)
                    add(
                        ChatMessage(
                            id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                            sender = sender,
                            text = obj.optString("text", ""),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            modelName = obj.optString("modelName", ""),
                            thoughts = if (obj.has("thoughts")) obj.optString("thoughts") else null,
                            isFromCache = obj.optBoolean("isFromCache", false),
                            cachedAtMillis = if (obj.has("cachedAtMillis")) obj.optLong("cachedAtMillis") else null
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // --- Madawi Lab Evaluation Persistence ---

    suspend fun saveMadawiRecords(records: Map<String, FormulaScoreRecord>) {
        val json = serializeMadawiRecords(records)
        updateSessionSettings { it.copy(madawiRecordsJson = json) }
    }

    fun deserializeMadawiRecords(raw: String): Map<String, FormulaScoreRecord> {
        if (raw.isBlank()) return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, FormulaScoreRecord>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val formulaId = keys.next()
                val obj = root.optJSONObject(formulaId) ?: continue
                result[formulaId] = FormulaScoreRecord(
                    formulaId = formulaId,
                    stage30m = parseStageEvaluation(obj.optJSONObject("stage30m")),
                    stage3h = parseStageEvaluation(obj.optJSONObject("stage3h")),
                    stage6h = parseStageEvaluation(obj.optJSONObject("stage6h")),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeMadawiRecords(records: Map<String, FormulaScoreRecord>): String {
        val root = JSONObject()
        records.forEach { (id, rec) ->
            val obj = JSONObject().apply {
                put("stage30m", stageToJson(rec.stage30m))
                put("stage3h", stageToJson(rec.stage3h))
                put("stage6h", stageToJson(rec.stage6h))
                put("timestamp", rec.timestamp)
            }
            root.put(id, obj)
        }
        return root.toString()
    }

    private fun stageToJson(stage: StageEvaluation): JSONObject {
        return JSONObject().apply {
            put("attractiveness", stage.attractiveness.toDouble())
            put("projection", stage.projection.toDouble())
            put("longevity", stage.longevity.toDouble())
            put("balance", stage.balance.toDouble())
            put("luxuryFeel", stage.luxuryFeel.toDouble())
        }
    }

    private fun parseStageEvaluation(obj: JSONObject?): StageEvaluation {
        if (obj == null) return StageEvaluation()
        return StageEvaluation(
            attractiveness = obj.optDouble("attractiveness", 7.0).toFloat(),
            projection = obj.optDouble("projection", 7.0).toFloat(),
            longevity = obj.optDouble("longevity", 7.0).toFloat(),
            balance = obj.optDouble("balance", 7.0).toFloat(),
            luxuryFeel = obj.optDouble("luxuryFeel", 7.0).toFloat()
        )
    }

    // --- Serialization & Mapping Helpers ---

    private fun mapPreferencesToSettings(prefs: Preferences): UserSessionSettings {
        return UserSessionSettings(
            lastActiveTabName = prefs[KEY_LAST_ACTIVE_TAB] ?: StudioTab.CHAT.name,
            selectedChatModel = prefs[KEY_SELECTED_CHAT_MODEL] ?: "gemini-3.5-flash",
            selectedPersonaId = prefs[KEY_SELECTED_PERSONA_ID] ?: PredefinedPersonas.list.first().id,
            isHighThinking = prefs[KEY_IS_HIGH_THINKING] ?: false,
            selectedAspectRatio = prefs[KEY_SELECTED_ASPECT_RATIO] ?: "1:1",
            isProImage = prefs[KEY_IS_PRO_IMAGE] ?: false,
            videoAspectRatio = prefs[KEY_VIDEO_ASPECT_RATIO] ?: "16:9",
            isProMusic = prefs[KEY_IS_PRO_MUSIC] ?: false,
            selectedVoice = prefs[KEY_SELECTED_VOICE] ?: "Kore",
            offlineCacheEnabled = prefs[KEY_OFFLINE_CACHE_ENABLED] ?: true,
            preferOfflineCacheFirst = prefs[KEY_PREFER_CACHE_FIRST] ?: false,
            forceOfflineMode = prefs[KEY_FORCE_OFFLINE_MODE] ?: false,
            cacheTtlHours = prefs[KEY_CACHE_TTL_HOURS] ?: 24,
            cacheHitCount = prefs[KEY_CACHE_HIT_COUNT] ?: 0L,
            lastSyncTimestamp = prefs[KEY_LAST_SYNC_TIMESTAMP] ?: 0L,
            madawiRecordsJson = prefs[KEY_MADAWI_RECORDS_JSON].orEmpty()
        )
    }

    private fun serializeCachedResponses(items: List<CachedAiResponse>): String {
        val array = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("cacheKey", item.cacheKey)
                put("featureType", item.featureType)
                put("modelUsed", item.modelUsed)
                put("prompt", item.prompt)
                put("responseText", item.responseText)
                if (item.thoughts != null) put("thoughts", item.thoughts)
                if (item.metadata != null) put("metadata", item.metadata)
                put("createdAtMillis", item.createdAtMillis)
                put("lastAccessedAtMillis", item.lastAccessedAtMillis)
                put("hitCount", item.hitCount)
                if (item.sources.isNotEmpty()) {
                    val srcArr = JSONArray()
                    item.sources.forEach { src ->
                        srcArr.put(
                            JSONObject().apply {
                                put("title", src.title)
                                put("uri", src.uri)
                            }
                        )
                    }
                    put("sources", srcArr)
                }
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun deserializeCachedResponses(raw: String): List<CachedAiResponse> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val sourcesArr = obj.optJSONArray("sources")
                    val sources = if (sourcesArr != null) {
                        buildList {
                            for (j in 0 until sourcesArr.length()) {
                                val srcObj = sourcesArr.optJSONObject(j) ?: continue
                                add(
                                    GroundingSource(
                                        title = srcObj.optString("title", "Source"),
                                        uri = srcObj.optString("uri", "")
                                    )
                                )
                            }
                        }
                    } else {
                        emptyList()
                    }

                    add(
                        CachedAiResponse(
                            cacheKey = obj.optString("cacheKey"),
                            featureType = obj.optString("featureType"),
                            modelUsed = obj.optString("modelUsed"),
                            prompt = obj.optString("prompt"),
                            responseText = obj.optString("responseText"),
                            thoughts = if (obj.has("thoughts")) obj.optString("thoughts") else null,
                            sources = sources,
                            metadata = if (obj.has("metadata")) obj.optString("metadata") else null,
                            createdAtMillis = obj.optLong("createdAtMillis", 0L),
                            lastAccessedAtMillis = obj.optLong("lastAccessedAtMillis", 0L),
                            hitCount = obj.optInt("hitCount", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        const val DEFAULT_MAX_CACHE_ENTRIES = 60

        private val KEY_LAST_ACTIVE_TAB = stringPreferencesKey("last_active_tab")
        private val KEY_SELECTED_CHAT_MODEL = stringPreferencesKey("selected_chat_model")
        private val KEY_SELECTED_PERSONA_ID = stringPreferencesKey("selected_persona_id")
        private val KEY_IS_HIGH_THINKING = booleanPreferencesKey("is_high_thinking")
        private val KEY_SELECTED_ASPECT_RATIO = stringPreferencesKey("selected_aspect_ratio")
        private val KEY_IS_PRO_IMAGE = booleanPreferencesKey("is_pro_image")
        private val KEY_VIDEO_ASPECT_RATIO = stringPreferencesKey("video_aspect_ratio")
        private val KEY_IS_PRO_MUSIC = booleanPreferencesKey("is_pro_music")
        private val KEY_SELECTED_VOICE = stringPreferencesKey("selected_voice")
        private val KEY_OFFLINE_CACHE_ENABLED = booleanPreferencesKey("offline_cache_enabled")
        private val KEY_PREFER_CACHE_FIRST = booleanPreferencesKey("prefer_offline_cache_first")
        private val KEY_FORCE_OFFLINE_MODE = booleanPreferencesKey("force_offline_mode")
        private val KEY_CACHE_TTL_HOURS = intPreferencesKey("cache_ttl_hours")
        private val KEY_CACHE_HIT_COUNT = longPreferencesKey("cache_hit_count")
        private val KEY_LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        private val KEY_MADAWI_RECORDS_JSON = stringPreferencesKey("madawi_records_json")
        private val KEY_AI_RESPONSE_CACHE = stringPreferencesKey("ai_response_cache_json")
        private val KEY_CHAT_TRANSCRIPT_JSON = stringPreferencesKey("chat_transcript_json")

        @Volatile
        private var INSTANCE: StudioDataStore? = null

        fun getInstance(context: Context): StudioDataStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: StudioDataStore(context.applicationContext.studioPreferencesDataStore).also {
                    INSTANCE = it
                }
            }
        }

        fun buildCacheKey(
            featureType: String,
            model: String,
            prompt: String,
            extraContext: String = ""
        ): String {
            val canonical = "${featureType.trim().uppercase()}|${model.trim()}|${extraContext.trim()}|${prompt.trim().lowercase()}"
            val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
