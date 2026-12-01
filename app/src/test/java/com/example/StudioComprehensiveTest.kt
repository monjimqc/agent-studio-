package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.StudioHistoryDao
import com.example.data.local.StudioHistoryEntity
import com.example.data.model.AspectRatioOption
import com.example.data.model.ChatMessage
import com.example.data.model.EvaluationStage
import com.example.data.model.FormulaScoreRecord
import com.example.data.model.MadawiEvaluationEngine
import com.example.data.model.MadawiFormulas
import com.example.data.model.MessageSender
import com.example.data.model.PredefinedPersonas
import com.example.data.model.StageEvaluation
import com.example.data.model.StudioTab
import com.example.data.repository.GeminiRepository
import com.example.ui.viewmodel.StudioViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioComprehensiveTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var dao: StudioHistoryDao
    private lateinit var repository: GeminiRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.studioHistoryDao()
        repository = GeminiRepository(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    // --- DAO & Room Storage Tests ---
    @Test
    fun testRoomDaoInsertAndQueryAll() = runBlocking {
        val item1 = StudioHistoryEntity(
            featureType = "CHAT",
            modelUsed = "gemini-3.5-flash",
            prompt = "What is Kotlin?",
            responseText = "Kotlin is a modern statically typed programming language."
        )
        val item2 = StudioHistoryEntity(
            featureType = "IMAGE",
            modelUsed = "gemini-3.1-flash-image-preview",
            prompt = "Sunset over mountains",
            responseText = "Generated image description",
            isFavorite = true
        )

        dao.insertItem(item1)
        dao.insertItem(item2)

        val allItems = dao.getAllHistory().first()
        assertEquals(2, allItems.size)
        assertEquals(2, dao.getCount())
    }

    @Test
    fun testRoomDaoQueryByType() = runBlocking {
        val chatItem = StudioHistoryEntity(
            featureType = "CHAT",
            modelUsed = "gemini-3.5-flash",
            prompt = "Hello",
            responseText = "World"
        )
        val imageItem = StudioHistoryEntity(
            featureType = "IMAGE",
            modelUsed = "gemini-3.1-flash-image-preview",
            prompt = "Pic",
            responseText = "Desc"
        )

        dao.insertItem(chatItem)
        dao.insertItem(imageItem)

        val chatList = dao.getHistoryByType("CHAT").first()
        assertEquals(1, chatList.size)
        assertEquals("CHAT", chatList[0].featureType)

        val imageList = dao.getHistoryByType("IMAGE").first()
        assertEquals(1, imageList.size)
        assertEquals("IMAGE", imageList[0].featureType)
    }

    @Test
    fun testRoomDaoFavoriteToggleAndDelete() = runBlocking {
        val item = StudioHistoryEntity(
            featureType = "THINKING",
            modelUsed = "gemini-3.1-pro-preview",
            prompt = "Analyze algorithm",
            responseText = "Analysis completed",
            isFavorite = false
        )
        val id = dao.insertItem(item)
        val inserted = dao.getAllHistory().first().first { it.id == id }

        assertFalse(inserted.isFavorite)

        dao.updateItem(inserted.copy(isFavorite = true))
        val favorites = dao.getFavoriteHistory().first()
        assertEquals(1, favorites.size)
        assertTrue(favorites[0].isFavorite)

        dao.deleteItem(favorites[0])
        val afterDelete = dao.getAllHistory().first()
        assertTrue(afterDelete.isEmpty())
    }

    @Test
    fun testRoomDaoClearAll() = runBlocking {
        dao.insertItem(
            StudioHistoryEntity(
                featureType = "AUDIO",
                modelUsed = "gemini-3.1-flash-tts-preview",
                prompt = "Hello voice",
                responseText = "Audio data"
            )
        )
        assertEquals(1, dao.getCount())

        dao.clearAll()
        assertEquals(0, dao.getCount())
        assertTrue(dao.getAllHistory().first().isEmpty())
    }

    // --- ViewModel Tests ---
    @Test
    fun testStudioViewModelInitialStateAndTabSwitching() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = StudioViewModel(app)

        assertEquals(StudioTab.CHAT, viewModel.uiState.value.currentTab)
        assertEquals("gemini-3.5-flash", viewModel.uiState.value.selectedChatModel)
        assertFalse(viewModel.uiState.value.isHighThinking)

        // Switch to Creative
        viewModel.setTab(StudioTab.CREATIVE)
        assertEquals(StudioTab.CREATIVE, viewModel.uiState.value.currentTab)

        // Switch to Vision
        viewModel.setTab(StudioTab.VISION)
        assertEquals(StudioTab.VISION, viewModel.uiState.value.currentTab)

        // Switch to Audio
        viewModel.setTab(StudioTab.AUDIO)
        assertEquals(StudioTab.AUDIO, viewModel.uiState.value.currentTab)

        // Switch to Grounding
        viewModel.setTab(StudioTab.GROUNDING)
        assertEquals(StudioTab.GROUNDING, viewModel.uiState.value.currentTab)
    }

    @Test
    fun testStudioViewModelChatConfigAndState() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = StudioViewModel(app)

        // Update input
        viewModel.updateChatInput("Draft a project plan")
        assertEquals("Draft a project plan", viewModel.uiState.value.chatInput)

        // Change model
        viewModel.setChatModel("gemini-3.1-pro-preview")
        assertEquals("gemini-3.1-pro-preview", viewModel.uiState.value.selectedChatModel)

        // Change persona
        val architect = PredefinedPersonas.list.first { it.id == "architect" }
        viewModel.setPersona(architect)
        assertEquals("architect", viewModel.uiState.value.selectedPersona.id)

        // Toggle thinking mode
        viewModel.toggleHighThinking(true)
        assertTrue(viewModel.uiState.value.isHighThinking)

        // Clear chat
        viewModel.clearChat()
        assertEquals(1, viewModel.uiState.value.chatMessages.size)
        assertEquals(MessageSender.ASSISTANT, viewModel.uiState.value.chatMessages[0].sender)
    }

    @Test
    fun testStudioViewModelCreativeAndAudioControls() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = StudioViewModel(app)

        // Aspect ratio selection
        viewModel.setAspectRatio("16:9")
        assertEquals("16:9", viewModel.uiState.value.selectedAspectRatio)

        // Pro image toggle
        viewModel.toggleProImage(true)
        assertTrue(viewModel.uiState.value.isProImage)

        // Voice selection
        viewModel.setVoice("Fenrir")
        assertEquals("Fenrir", viewModel.uiState.value.selectedVoice)

        // TTS input
        viewModel.updateTtsInput("Read this announcement")
        assertEquals("Read this announcement", viewModel.uiState.value.ttsInput)
    }

    // --- Repository Fallback / Simulation Tests ---
    @Test
    fun testRepositoryFallbackChat() = runBlocking {
        val messages = listOf(
            ChatMessage(sender = MessageSender.USER, text = "Hello Gemini")
        )
        val result = repository.sendChatMessage("gemini-3.5-flash", messages)
        assertTrue(result.isSuccess)
        val reply = result.getOrNull()
        assertNotNull(reply)
        assertEquals(MessageSender.ASSISTANT, reply?.sender)
        assertTrue(reply?.text?.contains("Studio Simulation") == true || reply?.text?.isNotEmpty() == true)
    }

    @Test
    fun testRepositoryFallbackDeepThinking() = runBlocking {
        val result = repository.generateDeepThinking("Analyze optimal data structures")
        assertTrue(result.isSuccess)
        val (thought, answer) = result.getOrNull()!!
        assertTrue(thought.isNotBlank())
        assertTrue(answer.isNotBlank())
    }

    @Test
    fun testRepositoryFallbackSearchGrounding() = runBlocking {
        val result = repository.generateWithSearchGrounding("Latest advancements in AI")
        assertTrue(result.isSuccess)
        val (answer, sources) = result.getOrNull()!!
        assertTrue(answer.isNotBlank())
        assertTrue(sources.isNotEmpty())
    }

    @Test
    fun testRepositoryFallbackTts() = runBlocking {
        val result = repository.generateSpeech("Synthesize this prompt", "Kore")
        assertTrue(result.isSuccess)
        val audioData = result.getOrNull()
        assertNotNull(audioData)
        assertTrue(audioData!!.isNotBlank())
    }

    @Test
    fun testAspectRatioEnumCompleteness() {
        val values = AspectRatioOption.values()
        assertEquals(8, values.size)
        assertTrue(values.any { it.ratioValue == "1:1" })
        assertTrue(values.any { it.ratioValue == "16:9" })
        assertTrue(values.any { it.ratioValue == "9:16" })
        assertTrue(values.any { it.ratioValue == "21:9" })
    }

    // --- Madawi Layering Protocol & Evaluation Tests ---
    @Test
    fun testMadawiFormulasSpecification() {
        val formulas = MadawiFormulas.allFormulas
        assertEquals(5, formulas.size)

        // 1. MASTER Control
        val master = formulas.first { it.id == MadawiFormulas.MASTER.id }
        assertTrue(master.isControl)
        assertEquals("🥇", master.rankEmoji)
        assertTrue(master.sprayInstruction.contains("۲ اسپری پوست"))
        assertTrue(master.sprayInstruction.contains("۱ اسپری لباس"))

        // 2. Intimate
        val intimate = formulas.first { it.id == MadawiFormulas.INTIMATE.id }
        assertFalse(intimate.isControl)
        assertEquals("🥈", intimate.rankEmoji)
        assertEquals("۵–۱۰ دقیقه", intimate.waitTimeMinutes)

        // 3. Elegant
        val elegant = formulas.first { it.id == MadawiFormulas.ELEGANT.id }
        assertFalse(elegant.isControl)
        assertEquals("🥉", elegant.rankEmoji)

        // 4. Fresh
        val fresh = formulas.first { it.id == MadawiFormulas.FRESH.id }
        assertFalse(fresh.isControl)
        assertEquals("☀️", fresh.rankEmoji)

        // 5. Experimental
        val experimental = formulas.first { it.id == MadawiFormulas.EXPERIMENTAL.id }
        assertFalse(experimental.isControl)
        assertEquals("🥥", experimental.rankEmoji)
        assertTrue(experimental.testSurface.contains("لباس"))
    }

    @Test
    fun testEvaluationStagesAndScoreMath() {
        val stages = EvaluationStage.values()
        assertEquals(3, stages.size)
        assertEquals(30, EvaluationStage.STAGE_30M.minutes)
        assertEquals(180, EvaluationStage.STAGE_3H.minutes)
        assertEquals(360, EvaluationStage.STAGE_6H.minutes)

        val stageEval = StageEvaluation(
            attractiveness = 9f,
            projection = 8f,
            longevity = 8f,
            balance = 8f,
            luxuryFeel = 9.5f
        )
        // Average: (9 + 8 + 8 + 8 + 9.5) / 5 = 42.5 / 5 = 8.5
        assertEquals(8.5f, stageEval.average, 0.01f)
    }

    @Test
    fun testMadawiEvaluationEngineControlWins() {
        val records = mapOf(
            MadawiFormulas.MASTER.id to FormulaScoreRecord(
                formulaId = MadawiFormulas.MASTER.id,
                stage30m = StageEvaluation(9f, 9f, 9f, 9f, 9f),
                stage3h = StageEvaluation(9f, 9f, 9f, 9f, 9f),
                stage6h = StageEvaluation(9f, 9f, 9f, 9f, 9f)
            ),
            MadawiFormulas.INTIMATE.id to FormulaScoreRecord(
                formulaId = MadawiFormulas.INTIMATE.id,
                stage30m = StageEvaluation(8f, 7f, 8f, 8f, 7f),
                stage3h = StageEvaluation(8f, 7f, 8f, 8f, 7f),
                stage6h = StageEvaluation(8f, 7f, 8f, 8f, 7f)
            )
        )

        val winner = MadawiEvaluationEngine.evaluateWinner(records)
        assertNotNull(winner)
        assertTrue(winner!!.isPureControlWinner)
        assertEquals(MadawiFormulas.MASTER.id, winner.winningFormula.id)
        assertEquals(9.0f, winner.winningScore, 0.01f)
        assertTrue(winner.summaryReport.contains("Madawi تنها"))
        assertTrue(winner.summaryReport.contains("هیچ نیازی به Layering ندارد"))
    }

    @Test
    fun testMadawiEvaluationEngineLayeringFormulaWins() {
        val records = mapOf(
            MadawiFormulas.MASTER.id to FormulaScoreRecord(
                formulaId = MadawiFormulas.MASTER.id,
                stage30m = StageEvaluation(7f, 7f, 7f, 7f, 7f),
                stage3h = StageEvaluation(7f, 7f, 7f, 7f, 7f),
                stage6h = StageEvaluation(7f, 7f, 7f, 7f, 7f)
            ),
            MadawiFormulas.FRESH.id to FormulaScoreRecord(
                formulaId = MadawiFormulas.FRESH.id,
                stage30m = StageEvaluation(9f, 8f, 8f, 9f, 8.5f),
                stage3h = StageEvaluation(9f, 8f, 8f, 9f, 8.5f),
                stage6h = StageEvaluation(9f, 8f, 8f, 9f, 8.5f)
            )
        )

        val winner = MadawiEvaluationEngine.evaluateWinner(records)
        assertNotNull(winner)
        assertFalse(winner!!.isPureControlWinner)
        assertEquals(MadawiFormulas.FRESH.id, winner.winningFormula.id)
        assertTrue(winner.deltaFromControl > 0)
    }

    @Test
    fun testMadawiViewModelInteractionAndRoomSave() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = StudioViewModel(app)

        // Select Intimate formula and 3-Hour stage
        viewModel.selectMadawiFormula(MadawiFormulas.INTIMATE.id)
        assertEquals(MadawiFormulas.INTIMATE.id, viewModel.uiState.value.selectedMadawiFormulaId)

        viewModel.selectEvaluationStage(EvaluationStage.STAGE_3H)
        assertEquals(EvaluationStage.STAGE_3H, viewModel.uiState.value.selectedEvaluationStage)

        // Set criteria scores
        viewModel.updateCriteriaScores(
            attractiveness = 8.5f,
            projection = 7.0f,
            longevity = 9.0f,
            balance = 8.0f,
            luxury = 8.5f
        )
        assertEquals(8.5f, viewModel.uiState.value.currentAttractiveness, 0.01f)

        // Save stage evaluation
        viewModel.saveStageEvaluation()
        val records = viewModel.uiState.value.madawiFormulaRecords
        assertTrue(records.containsKey(MadawiFormulas.INTIMATE.id))

        // Timer actions
        viewModel.startLayeringTimer(5)
        assertTrue(viewModel.uiState.value.isLayeringTimerRunning)
        viewModel.cancelLayeringTimer()
        assertFalse(viewModel.uiState.value.isLayeringTimerRunning)
    }
}
