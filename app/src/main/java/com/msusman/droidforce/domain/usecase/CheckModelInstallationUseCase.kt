package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.repository.ModelRepository

class CheckModelInstallationUseCase(
    private val modelRepository: ModelRepository
) {
    suspend operator fun invoke(): Boolean {
        return modelRepository.isModelInstalled()
    }

    suspend fun getInstalledPath(): String? {
        return modelRepository.getInstalledModelPath()
    }
}
