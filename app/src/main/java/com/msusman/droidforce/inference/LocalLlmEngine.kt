package com.msusman.droidforce.inference

import com.msusman.droidforce.domain.model.Message
import kotlinx.coroutines.flow.Flow

interface LocalLlmEngine {
    suspend fun initialize(modelPath: String): Boolean
    fun generate(prompt: String, history: List<Message> = emptyList()): Flow<String>
    suspend fun cancelGeneration()
    suspend fun release()
    fun isInitialized(): Boolean
}
