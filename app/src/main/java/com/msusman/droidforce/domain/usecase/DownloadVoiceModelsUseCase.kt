package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.repository.VoiceModelRepository
import kotlinx.coroutines.flow.Flow

class DownloadVoiceModelsUseCase(private val repository: VoiceModelRepository) {
    operator fun invoke(): Flow<DownloadState> = repository.download()
}
