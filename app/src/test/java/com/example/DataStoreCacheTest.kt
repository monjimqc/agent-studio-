package com.example

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedAiResponse
import com.example.data.local.NetworkMonitor
import com.example.data.local.StudioDataStore
import com.example.data.model.ChatMessage
import com.example.data.model.EvaluationStage
import com.example.data.model.FormulaScoreRecord
import com.example.data.model.GroundingSource
import com.example.data.model.MadawiFormulas
import com.example.data.model.MessageSender
import com.example.data.model.StageEvaluation
import com.example.data.model.StudioTab
import com.example.data.repository.GeminiRepository
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DataStoreCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var testScope: CoroutineScope
    private lateinit var testDataStore: StudioDataStore

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dsFile = File(tempFolder.newFolder("ds"), "test_studio.preferences_pb")
        val rawDataStore = PreferenceDataStoreFactory.create(
            scope = testScope,
            produceFile = { dsFile }
        )
        testDataStore = StudioDataStore(rawDataStore)
    }

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `session settings persist and reload cleanly`() = runBlocking {
        testDataStore.updateSessionSettings {
            it.copy(
                lastActiveTabName = StudioTab.MADAWI.name,
                selectedChatModel = "gemini-3.1-pro-preview",
                selectedPersonaId = "architect",
                isHighThinking = true,
                selectedAspectRatio = "16:9",
                isProImage = true,
                selectedVoice = "Charon",
                offlineCacheEnabled = true,
                preferOfflineCacheFirst = true,
                forceOfflineMode = false,
                cacheTtlHours = 72
            )
        }

        val reloaded = testDataStore.getSessionSettings()
        assertEquals(StudioTab.MADAWI.name, reloaded.lastActiveTabName)
        assertEquals("gemini-3.1-pro-preview", reloaded.selectedChatModel)
        assertEquals("architect", reloaded.selectedPersonaId)
        assertTrue(reloaded.isHighThinking)
        assertEquals("16:9", reloaded.selectedAspectRatio)
        assertTrue(reloaded.isProImage)
        assertEquals("Charon", reloaded.selectedVoice)
        assertTrue(reloaded.offlineCacheEnabled)
        assertTrue(reloaded.preferOfflineCacheFirst)
        assertEquals(72, reloaded.cacheTtlHours)
    }

    @Test
    fun `ai response cache stores retrieves and increments hit count`() = runBlocking {
        val key = StudioDataStore.buildCacheKey("GROUNDING", "gemini-3.5-flash", "Kotlin coroutines")
        val entry = CachedAiResponse(
            cacheKey = key,
            featureType = "GROUNDING",
            modelUsed = "gemini-3.5-flash",
            prompt = "Kotlin coroutines",
            responseText = "Coroutines provide structured concurrency.",
            thoughts = "Verified structured concurrency scope.",
            sources = listOf(GroundingSource("Kotlin Docs", "https://kotlinlang.org"))
        )

        testDataStore.putCachedResponse(entry)

        val lookup = testDataStore.getCachedResponse(
            cacheKey = key,
            allowExpired = false,
            ttlHours = 24
        )
        assertNotNull(lookup)
        assertFalse(lookup!!.isStale)
        assertEquals("Coroutines provide structured concurrency.", lookup.entry.responseText)
        assertEquals(1, lookup.entry.sources.size)
        assertEquals("Kotlin Docs", lookup.entry.sources.first().title)
        assertEquals(1L, testDataStore.getSessionSettings().cacheHitCount)
    }

    @Test
    fun `ai response cache enforces LRU eviction when max entries exceeded`() = runBlocking {
        for (i in 1..4) {
            val key = StudioDataStore.buildCacheKey("CHAT", "gemini-3.5-flash", "prompt_$i")
            testDataStore.putCachedResponse(
                entry = CachedAiResponse(
                    cacheKey = key,
                    featureType = "CHAT",
                    modelUsed = "gemini-3.5-flash",
                    prompt = "prompt_$i",
                    responseText = "answer_$i",
                    createdAtMillis = System.currentTimeMillis(),
                    lastAccessedAtMillis = i * 1000L
                ),
                maxEntries = 3
            )
        }

        val oldestKey = StudioDataStore.buildCacheKey("CHAT", "gemini-3.5-flash", "prompt_1")
        val newestKey = StudioDataStore.buildCacheKey("CHAT", "gemini-3.5-flash", "prompt_4")

        assertNull(testDataStore.getCachedResponse(oldestKey, allowExpired = true, ttlHours = 24))
        assertNotNull(testDataStore.getCachedResponse(newestKey, allowExpired = true, ttlHours = 24))
    }

    @Test
    fun `expired cache returns null online but serves stale offline`() = runBlocking {
        val key = StudioDataStore.buildCacheKey("CHAT", "gemini-3.5-flash", "old prompt")
        val expiredTimestamp = System.currentTimeMillis() - (48L * 3_600_000L) // 48h ago
        testDataStore.putCachedResponse(
            CachedAiResponse(
                cacheKey = key,
                featureType = "CHAT",
                modelUsed = "gemini-3.5-flash",
                prompt = "old prompt",
                responseText = "cached offline answer",
                createdAtMillis = expiredTimestamp
            )
        )

        val onlineHit = testDataStore.getCachedResponse(key, allowExpired = false, ttlHours = 24)
        assertNull(onlineHit)

        val offlineHit = testDataStore.getCachedResponse(key, allowExpired = true, ttlHours = 24)
        assertNotNull(offlineHit)
        assertTrue(offlineHit!!.isStale)
        assertEquals("cached offline answer", offlineHit.entry.responseText)
    }

    @Test
    fun `chat transcript and madawi records roundtrip via DataStore`() = runBlocking {
        val transcript = listOf(
            ChatMessage(sender = MessageSender.USER, text = "Explain DataStore"),
            ChatMessage(
                sender = MessageSender.ASSISTANT,
                text = "DataStore replaces SharedPreferences with Coroutines & Flow.",
                modelName = "gemini-3.5-flash",
                isFromCache = true
            )
        )
        testDataStore.persistChatTranscript(transcript)
        val restoredTranscript = testDataStore.getPersistedChatTranscript()
        assertEquals(2, restoredTranscript.size)
        assertTrue(restoredTranscript[1].isFromCache)
        assertEquals("DataStore replaces SharedPreferences with Coroutines & Flow.", restoredTranscript[1].text)

        val madawiMap = mapOf(
            MadawiFormulas.MASTER.id to FormulaScoreRecord(
                formulaId = MadawiFormulas.MASTER.id,
                stage30m = StageEvaluation(9f, 8.5f, 9f, 9f, 9.5f)
            )
        )
        testDataStore.saveMadawiRecords(madawiMap)
        val settings = testDataStore.getSessionSettings()
        val restoredMadawi = testDataStore.deserializeMadawiRecords(settings.madawiRecordsJson)
        assertTrue(restoredMadawi.containsKey(MadawiFormulas.MASTER.id))
        assertEquals(9.0f, restoredMadawi[MadawiFormulas.MASTER.id]!!.stage30m.average, 0.01f)
    }

    @Test
    fun `repository serves cached responses offline and fails gracefully on cache miss`() = runBlocking {
        val repo = GeminiRepository(
            context = context,
            dataStore = testDataStore,
            networkMonitor = NetworkMonitor.getInstance(context)
        )

        // 1. Online call populates DataStore cache
        val userMsg = listOf(ChatMessage(sender = MessageSender.USER, text = "Offline resilience test"))
        val onlineRes = repo.sendChatMessage("gemini-3.5-flash", userMsg)
        assertTrue(onlineRes.isSuccess)
        assertFalse(onlineRes.getOrThrow().isFromCache)

        val groundingRes = repo.generateWithSearchGrounding("Android DataStore performance")
        assertTrue(groundingRes.isSuccess)

        // 2. Switch to Force Offline Mode
        testDataStore.updateSessionSettings { it.copy(forceOfflineMode = true) }

        // 3. Repeated prompt should hit DataStore cache cleanly offline
        val cachedChatRes = repo.sendChatMessage("gemini-3.5-flash", userMsg)
        assertTrue(cachedChatRes.isSuccess)
        val cachedMsg = cachedChatRes.getOrThrow()
        assertTrue(cachedMsg.isFromCache)
        assertTrue(cachedMsg.modelName.contains("Cached"))

        val cachedGroundingRes = repo.generateWithSearchGrounding("Android DataStore performance")
        assertTrue(cachedGroundingRes.isSuccess)
        assertTrue(cachedGroundingRes.getOrThrow().second.isNotEmpty())

        // 4. Uncached prompt offline should fail gracefully without hanging
        val missRes = repo.sendChatMessage(
            "gemini-3.5-flash",
            listOf(ChatMessage(sender = MessageSender.USER, text = "Never queried before"))
        )
        assertTrue(missRes.isFailure)
    }

    @Test
    fun `repository cache-first turbo mode hits cache even when online`() = runBlocking {
        val repo = GeminiRepository(
            context = context,
            dataStore = testDataStore,
            networkMonitor = NetworkMonitor.getInstance(context)
        )

        val prompt = listOf(ChatMessage(sender = MessageSender.USER, text = "Fast local retrieval"))
        val firstRes = repo.sendChatMessage("gemini-3.5-flash", prompt)
        assertTrue(firstRes.isSuccess)
        assertFalse(firstRes.getOrThrow().isFromCache)

        testDataStore.updateSessionSettings { it.copy(preferOfflineCacheFirst = true) }

        val secondRes = repo.sendChatMessage("gemini-3.5-flash", prompt)
        assertTrue(secondRes.isSuccess)
        assertTrue(secondRes.getOrThrow().isFromCache)
        assertNotNull(repo.lastCacheLookupLatencyMs.value)
    }

    @Test
    fun `viewModel controls update DataStore flags and clear cache`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = StudioViewModel(app)

        vm.openSettingsSheet()
        assertTrue(vm.uiState.value.isSettingsSheetOpen)

        vm.togglePreferCacheFirst(true)
        assertTrue(vm.uiState.value.preferOfflineCacheFirst)

        vm.toggleForceOfflineMode(true)
        assertTrue(vm.uiState.value.forceOfflineMode)
        assertTrue(vm.uiState.value.isOfflineMode)

        vm.setCacheTtlHours(72)
        assertEquals(72, vm.uiState.value.cacheTtlHours)

        vm.clearAiResponseCache()
        vm.resetSessionSettings()
        vm.closeSettingsSheet()
        assertFalse(vm.uiState.value.isSettingsSheetOpen)
    }
}
