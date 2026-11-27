package com.msusman.droidforce.domain.repository

import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.model.ModelManifest
import kotlinx.coroutines.flow.Flow

interface ModelRepository {
    suspend fun getAvailableModels(): List<ModelManifest>
    suspend fun getInstalledModelPath(): String?
    suspend fun isModelInstalled(): Boolean
    fun downloadModel(manifest: ModelManifest): Flow<DownloadState>
    fun isDownloadAuthConfigured(): Boolean
}
