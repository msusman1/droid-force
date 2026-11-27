package com.msusman.droidforce.data.repository

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.msusman.droidforce.data.downloader.ModelDownloadWorker
import com.msusman.droidforce.data.downloader.HuggingFaceConfig
import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.model.ModelManifest
import com.msusman.droidforce.domain.repository.ModelRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File

class ModelRepositoryImpl(
    private val context: Context
) : ModelRepository {

    private val defaultModel = ModelManifest(
        id = "gemma-3-1b-it-q4",
        name = "Gemma 3 1B IT Q4 (LiteRT-LM)",
        description = "Optimized Google Gemma local model for on-device inference",
        downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/6d54daa71cfbffba6b2843c08eeb1a27e7430bf0/gemma3-1b-it-int4.litertlm",
        fileName = "gemma3-1b-it-int4.litertlm",
        expectedSha256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be",
        sizeBytes = 584417280L,
        parameterCount = "1B",
        isDefault = true
    )

    private val modelsDir = File(context.filesDir, "models")

    override suspend fun getAvailableModels(): List<ModelManifest> {
        return listOf(
            defaultModel,
            ModelManifest(
                id = "qwen3-0.6b",
                name = "Qwen3 0.6B (LiteRT-LM)",
                description = "Ultra lightweight local LLM",
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
                fileName = "Qwen3-0.6B.litertlm",
                expectedSha256 = "",
                sizeBytes = 600000000L,
                parameterCount = "0.6B",
                isDefault = false
            )
        )
    }

    override suspend fun getInstalledModelPath(): String? {
        if (!modelsDir.exists()) modelsDir.mkdirs()

        val targetDefault = File(modelsDir, defaultModel.fileName)
        if (targetDefault.exists() && targetDefault.length() > 0) {
            return targetDefault.absolutePath
        }

        val inModelsDir = modelsDir.listFiles()?.firstOrNull {
            (it.extension == "bin" || it.extension == "litertlm") && it.length() > 0
        }
        if (inModelsDir != null) return inModelsDir.absolutePath

        val inFilesDir = context.filesDir.listFiles()?.firstOrNull {
            (it.extension == "bin" || it.extension == "litertlm") && it.length() > 0
        }
        return inFilesDir?.absolutePath
    }

    override suspend fun isModelInstalled(): Boolean {
        return getInstalledModelPath() != null
    }

    override fun isDownloadAuthConfigured(): Boolean = HuggingFaceConfig.isConfigured

    override fun downloadModel(manifest: ModelManifest): Flow<DownloadState> = flow {
        if (!modelsDir.exists()) modelsDir.mkdirs()
        require(manifest.downloadUrl.startsWith("https://", ignoreCase = true)) { "Model downloads require HTTPS." }
        require(manifest.expectedSha256.matches(Regex("(?i)[0-9a-f]{64}"))) { "A valid SHA-256 checksum is required." }
        require(manifest.fileName.endsWith(".litertlm")) { "The selected LiteRT-LM artifact must use the .litertlm format." }
        val targetFile = File(modelsDir, manifest.fileName)

        if (targetFile.exists() && targetFile.length() > 0) {
            emit(DownloadState.Completed(targetFile.absolutePath))
            return@flow
        }

        val workManager = WorkManager.getInstance(context)
        val workName = "model_download_${manifest.id}"

        val inputData = Data.Builder()
            .putString(ModelDownloadWorker.KEY_URL, manifest.downloadUrl)
            .putString(ModelDownloadWorker.KEY_TARGET_PATH, targetFile.absolutePath)
            .putString(ModelDownloadWorker.KEY_SHA256, manifest.expectedSha256)
            .putLong(ModelDownloadWorker.KEY_EXPECTED_SIZE, manifest.sizeBytes)
            .build()

        val downloadRequest = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(inputData)
            .build()

        workManager.enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            downloadRequest
        )

        workManager.getWorkInfoByIdFlow(downloadRequest.id).collect { workInfo ->
            if (workInfo == null) return@collect
            when (workInfo.state) {
                WorkInfo.State.ENQUEUED -> emit(DownloadState.Idle)
                WorkInfo.State.RUNNING -> {
                    val progress = workInfo.progress.getFloat(ModelDownloadWorker.KEY_PROGRESS, 0f)
                    val bytesDownloaded = workInfo.progress.getLong(ModelDownloadWorker.KEY_BYTES_DOWNLOADED, 0L)
                    val totalBytes = workInfo.progress.getLong(ModelDownloadWorker.KEY_TOTAL_BYTES, manifest.sizeBytes)
                    emit(DownloadState.Downloading(bytesDownloaded, totalBytes, progress))
                }
                WorkInfo.State.SUCCEEDED -> {
                    emit(DownloadState.Verifying)
                    emit(DownloadState.Completed(targetFile.absolutePath))
                }
                WorkInfo.State.FAILED -> {
                    val error = workInfo.outputData.getString(ModelDownloadWorker.KEY_ERROR) ?: "Download failed"
                    emit(DownloadState.Error(error))
                }
                WorkInfo.State.CANCELLED -> {
                    emit(DownloadState.Error("Download cancelled"))
                }
                WorkInfo.State.BLOCKED -> emit(DownloadState.Idle)
            }
        }
    }
}
