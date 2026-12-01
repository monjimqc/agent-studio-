package com.example.data.model

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val modelName: String = "",
    val thoughts: String? = null,
    val groundingSources: List<GroundingSource> = emptyList(),
    val isFromCache: Boolean = false,
    val cachedAtMillis: Long? = null
)

enum class MessageSender {
    USER, ASSISTANT, SYSTEM
}

data class GroundingSource(
    val title: String,
    val uri: String
)

enum class AspectRatioOption(val label: String, val ratioValue: String, val widthWeight: Float, val heightWeight: Float) {
    SQUARE("1:1", "1:1", 1f, 1f),
    PORTRAIT_2_3("2:3", "2:3", 2f, 3f),
    LANDSCAPE_3_2("3:2", "3:2", 3f, 2f),
    PORTRAIT_3_4("3:4", "3:4", 3f, 4f),
    LANDSCAPE_4_3("4:3", "4:3", 4f, 3f),
    PORTRAIT_9_16("9:16", "9:16", 9f, 16f),
    LANDSCAPE_16_9("16:9", "16:9", 16f, 9f),
    WIDE_21_9("21:9", "21:9", 21f, 9f)
}

enum class VoiceOption(val voiceName: String, val description: String) {
    KORE("Kore", "Balanced & expressive"),
    AOEDE("Aoede", "Warm & melodic"),
    CHARON("Charon", "Deep & authoritative"),
    FENRIR("Fenrir", "Energetic & crisp"),
    PUCK("Puck", "Playful & dynamic")
}

enum class StudioTab(val label: String, val iconName: String) {
    CHAT("Chat & Think", "chat"),
    CREATIVE("Studio Media", "auto_awesome"),
    VISION("Vision & Video", "visibility"),
    AUDIO("Voice & Audio", "mic"),
    GROUNDING("Ground & Data", "travel_explore"),
    MADAWI("Madawi Lab", "science")
}

data class SystemPersona(
    val id: String,
    val name: String,
    val description: String,
    val systemPrompt: String
)

object PredefinedPersonas {
    val list = listOf(
        SystemPersona(
            id = "general",
            name = "Helpful Gemini",
            description = "Friendly, accurate, versatile general AI assistant",
            systemPrompt = "You are Gemini Studio, a helpful, precise, and polite AI assistant built with Google Gemini intelligence."
        ),
        SystemPersona(
            id = "architect",
            name = "Staff Architect",
            description = "Senior software architect focusing on clean systems, patterns, and security",
            systemPrompt = "You are a Staff Principal Software Architect. Give concise, highly structured technical analysis focusing on correctness, scale, and resilience."
        ),
        SystemPersona(
            id = "creative",
            name = "Creative Director",
            description = "Storyteller, copywriter, and artistic creative collaborator",
            systemPrompt = "You are an imaginative Creative Director and master storyteller. Answer with vivid language, creative flair, and engaging storytelling."
        ),
        SystemPersona(
            id = "analyst",
            name = "Data Analyst",
            description = "Methodical analyst breaking problems into clear evidence and logic",
            systemPrompt = "You are a senior data analyst. Reason step-by-step, highlight empirical evidence, and provide structured, actionable conclusions."
        )
    )
}
