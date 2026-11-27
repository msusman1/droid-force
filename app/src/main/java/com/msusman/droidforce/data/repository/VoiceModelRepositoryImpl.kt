package com.msusman.droidforce.data.repository

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.msusman.droidforce.data.downloader.VoiceModelDownloadWorker
import com.msusman.droidforce.data.downloader.ChecksumVerifier
import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.repository.VoiceModelRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class VoiceModelRepositoryImpl(context: Context) : VoiceModelRepository {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)
    private val installedMarker = File(appContext.filesDir, "voice-models/v1/installed")

    override suspend fun isInstalled(): Boolean = withContext(Dispatchers.IO) {
        if (!installedMarker.isFile) return@withContext false
        val root = installedMarker.parentFile ?: return@withContext false
        installed(root, "asr/tiny-encoder.int8.onnx", "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434") &&
            installed(root, "asr/tiny-decoder.int8.onnx", "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925") &&
            installed(root, "asr/tiny-tokens.txt", "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126") &&
            installed(root, "tts/vits-piper-ur_PK-fasih-medium-int8/ur_PK-fasih-medium.onnx", "a7f96389ab4304bf1c07b1b94ab47e8857e626717a772bf26c381133dadb39c6") &&
            installed(root, "tts/vits-piper-ur_PK-fasih-medium-int8/tokens.txt", "e8a50ae0c75612d18cfcf3f90800dca79f961e3ed97f9574f3535194469187fd") &&
            installed(root, "tts/vits-piper-en_US-lessac-medium-int8/en_US-lessac-medium.onnx", "96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca") &&
            installed(root, "tts/vits-piper-en_US-lessac-medium-int8/tokens.txt", "87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9")
    }

    private fun installed(root: File, relativePath: String, sha256: String): Boolean =
        ChecksumVerifier.verifyChecksum(File(root, relativePath), sha256)

    override fun download(): Flow<DownloadState> = flow {
        if (isInstalled()) {
            emit(DownloadState.Completed(installedMarker.parentFile!!.absolutePath))
            return@flow
        }
        val request = OneTimeWorkRequestBuilder<VoiceModelDownloadWorker>().build()
        workManager.enqueueUniqueWork(VoiceModelDownloadWorker.WORK_NAME, ExistingWorkPolicy.KEEP, request)
        workManager.getWorkInfosForUniqueWorkFlow(VoiceModelDownloadWorker.WORK_NAME).collect { workInfos ->
            val info = workInfos.firstOrNull { it.state == WorkInfo.State.RUNNING }
                ?: workInfos.firstOrNull { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
                ?: workInfos.lastOrNull()
                ?: return@collect
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> emit(DownloadState.Downloading(0L, TOTAL_BYTES, 0f))
                WorkInfo.State.RUNNING -> {
                    val progress = info.progress.getFloat(VoiceModelDownloadWorker.KEY_PROGRESS, 0f)
                    emit(DownloadState.Downloading((progress * TOTAL_BYTES / 100f).toLong(), TOTAL_BYTES, progress))
                }
                WorkInfo.State.SUCCEEDED -> emit(DownloadState.Completed(info.outputData.getString(VoiceModelDownloadWorker.KEY_PATH) ?: installedMarker.parentFile!!.absolutePath))
                WorkInfo.State.FAILED -> emit(DownloadState.Error(info.outputData.getString(VoiceModelDownloadWorker.KEY_ERROR) ?: "Voice model download failed."))
                WorkInfo.State.CANCELLED -> emit(DownloadState.Error("Voice model download cancelled."))
            }
        }
    }

    override fun cancelDownload() { workManager.cancelUniqueWork(VoiceModelDownloadWorker.WORK_NAME) }

    private companion object { const val TOTAL_BYTES = 145_746_937L }
}
