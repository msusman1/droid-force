package com.msusman.droidforce.domain.repository

import com.msusman.droidforce.domain.model.DownloadState
import kotlinx.coroutines.flow.Flow

interface VoiceModelRepository {
    suspend fun isInstalled(): Boolean
    fun download(): Flow<DownloadState>
    fun cancelDownload()
}
