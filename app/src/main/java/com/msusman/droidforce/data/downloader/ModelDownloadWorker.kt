package com.msusman.droidforce.data.downloader

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

class ModelDownloadWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_URL = "download_url"
        const val KEY_TARGET_PATH = "target_path"
        const val KEY_SHA256 = "expected_sha256"
        const val KEY_EXPECTED_SIZE = "expected_size"
        const val KEY_PROGRESS = "progress"
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_ERROR = "error"
    }

    override suspend fun doWork(): Result {
        val url = inputData.getString(KEY_URL) ?: return Result.failure(workDataOf(KEY_ERROR to "Missing download URL"))
        val targetPath = inputData.getString(KEY_TARGET_PATH) ?: return Result.failure(workDataOf(KEY_ERROR to "Missing target path"))
        val expectedSha256 = inputData.getString(KEY_SHA256) ?: ""
        val expectedSize = inputData.getLong(KEY_EXPECTED_SIZE, -1L)
        val accessToken = HuggingFaceConfig.ACCESS_TOKEN

        val targetFile = File(targetPath)
        val partFile = File("$targetPath.part")

        targetFile.parentFile?.mkdirs()

        try {
            if (!url.startsWith("https://", ignoreCase = true) || !expectedSha256.matches(Regex("(?i)[0-9a-f]{64}")) || expectedSize <= 0L) {
                return Result.failure(workDataOf(KEY_ERROR to "Model manifest is incomplete or invalid"))
            }
            if (!HuggingFaceConfig.isConfigured) {
                return Result.failure(workDataOf(KEY_ERROR to "Set HF_ACCESS_TOKEN in your local.properties file, then rebuild the app."))
            }
            val storage = StatFs(targetFile.parentFile!!.absolutePath)
            if (storage.availableBytes < expectedSize - partFile.length()) {
                return Result.failure(workDataOf(KEY_ERROR to "Not enough free storage to download the model"))
            }
            val downloader = ModelDownloader()
            downloader.download(url, partFile, accessToken) { downloaded, total ->
                val progress = if (total > 0) (downloaded.toFloat() / total) * 100f else 0f
                setProgressAsync(
                    workDataOf(
                        KEY_PROGRESS to progress,
                        KEY_BYTES_DOWNLOADED to downloaded,
                        KEY_TOTAL_BYTES to total
                    )
                )
            }

            if (partFile.length() != expectedSize) {
                return Result.failure(workDataOf(KEY_ERROR to "Downloaded model size does not match the manifest"))
            }
            if (!ChecksumVerifier.verifyChecksum(partFile, expectedSha256)) {
                partFile.delete()
                return Result.failure(workDataOf(KEY_ERROR to "Model integrity check failed. The downloaded file was rejected."))
            }
            Files.move(partFile.toPath(), targetFile.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            Log.i("ModelDownloadWorker", "Verified model installed")
            return Result.success(workDataOf(KEY_TARGET_PATH to targetFile.absolutePath))
        } catch (e: CancellationException) {
            // Keep the partial file so an explicit retry can use HTTP Range where supported.
            throw e
        } catch (e: IOException) {
            Log.e("ModelDownloadWorker", "Download network/storage error", e)
            val errorMsg = if (e.message?.contains("No space left", ignoreCase = true) == true) {
                "Storage full: Not enough space to save model"
            } else {
                "Network error during model download: ${e.message}"
            }
            return Result.failure(workDataOf(KEY_ERROR to errorMsg))
        } catch (e: Exception) {
            Log.e("ModelDownloadWorker", "Unexpected error downloading model", e)
            return Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Download failed")))
        }
    }
}
