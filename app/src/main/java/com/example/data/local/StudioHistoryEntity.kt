package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "studio_history")
data class StudioHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val featureType: String, // "CHAT", "IMAGE", "VIDEO", "AUDIO", "GROUNDING", "THINKING"
    val modelUsed: String,
    val prompt: String,
    val responseText: String,
    val mediaUri: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val metadata: String? = null
)
