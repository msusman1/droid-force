package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.model.ModelManifest
import com.msusman.droidforce.domain.repository.ModelRepository
import kotlinx.coroutines.flow.Flow

class DownloadModelUseCase(
    private val modelRepository: ModelRepository
) {
    operator fun invoke(manifest: ModelManifest): Flow<DownloadState> {
        return modelRepository.downloadModel(manifest)
    }
}
