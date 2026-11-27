package com.msusman.droidforce.data.downloader

import android.content.Context
import android.os.StatFs
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** Downloads the complete speech pack as one resumable, integrity-checked WorkManager job. */
class VoiceModelDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    companion object {
        const val KEY_PROGRESS = "voice_progress"
        const val KEY_ERROR = "voice_error"
        const val KEY_PATH = "voice_path"
        const val WORK_NAME = "offline_voice_models_v1"

        private data class Asset(val name: String, val url: String, val bytes: Long, val sha256: String)
        private const val WHISPER = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/65176e2deb88badc814a94058666cadccc29b61c"
        private const val TTS_RELEASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models"

        // int8 multilingual Whisper tiny plus Urdu and English Piper medium voices.
        private val assets = listOf(
            Asset("asr/tiny-encoder.int8.onnx", "$WHISPER/tiny-encoder.int8.onnx", 12_937_772, "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"),
            Asset("asr/tiny-decoder.int8.onnx", "$WHISPER/tiny-decoder.int8.onnx", 89_855_401, "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"),
            Asset("asr/tiny-tokens.txt", "$WHISPER/tiny-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            Asset("archives/ur-tts.tar.bz2", "$TTS_RELEASE/vits-piper-ur_PK-fasih-medium-int8.tar.bz2", 21_167_855, "5b4481d8fd03b849f9c9b7b484a51b34014ca7308c2aabd7f0f2688ed8721234"),
            Asset("archives/en-tts.tar.bz2", "$TTS_RELEASE/vits-piper-en_US-lessac-medium-int8.tar.bz2", 20_969_179, "f1c6d0295cf16087b05f80fdca5b44daca5cd78e2c425d419a42ba34929805f9")
        )
    }

    override suspend fun doWork(): Result {
        val root = File(applicationContext.filesDir, "voice-models/v1")
        val total = assets.sumOf { it.bytes }
        val completedAtStart = assets.sumOf { asset -> File(root, asset.name).takeIf { it.isFile && it.length() == asset.bytes && ChecksumVerifier.verifyChecksum(it, asset.sha256) }?.length() ?: 0L }
        if (StatFs(applicationContext.filesDir.absolutePath).availableBytes + completedAtStart < total + 80_000_000L) {
            return Result.failure(workDataOf(KEY_ERROR to "Not enough free storage for the voice pack. Allow about 230 MB for downloads and extracted models."))
        }
        return try {
            root.mkdirs()
            var completed = 0L
            fun publishProgress(completedBytes: Long) {
                val percent = (completedBytes.toFloat() / total * 100f).coerceIn(0f, 100f)
                setProgressAsync(workDataOf(KEY_PROGRESS to percent))
            }
            assets.forEach { asset ->
                if (isStopped) return Result.failure(workDataOf(KEY_ERROR to "Voice model download cancelled."))
                if (asset.name.startsWith("archives/") && isExtractedTtsPack(root, asset.name)) {
                    completed += asset.bytes
                    publishProgress(completed)
                    return@forEach
                }
                val target = File(root, asset.name)
                if (target.isFile && target.length() == asset.bytes && ChecksumVerifier.verifyChecksum(target, asset.sha256)) {
                    completed += asset.bytes
                    publishProgress(completed)
                    return@forEach
                }
                target.parentFile?.mkdirs()
                val part = File(target.path + ".part")
                if (part.length() != asset.bytes || !ChecksumVerifier.verifyChecksum(part, asset.sha256)) {
                    var lastPublishedBytes = -1L
                    var lastPublishedAt = 0L
                    ModelDownloader().download(asset.url, part, null) { downloaded, _ ->
                        if (isStopped) throw CancellationException("Voice model download cancelled.")
                        val now = SystemClock.elapsedRealtime()
                        if (lastPublishedBytes < 0L || downloaded - lastPublishedBytes >= 256 * 1024L || now - lastPublishedAt >= 500L) {
                            publishProgress(completed + downloaded)
                            lastPublishedBytes = downloaded
                            lastPublishedAt = now
                        }
                    }
                }
                if (part.length() != asset.bytes || !ChecksumVerifier.verifyChecksum(part, asset.sha256)) {
                    part.delete()
                    throw IllegalStateException("Voice model verification failed for ${asset.name}")
                }
                if (asset.name.startsWith("archives/")) {
                    val output = File(root, "tts")
                    output.mkdirs()
                    extractTarBz2(part, output, skipEspeak = asset.name.startsWith("archives/en-"))
                    part.delete()
                    completed += asset.bytes
                    publishProgress(completed)
                    return@forEach
                }
                Files.move(part.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                completed += asset.bytes
                publishProgress(completed)
            }
            File(root, "installed").writeText("sherpa-onnx-whisper-tiny+piper-ur-en\n")
            Result.success(workDataOf(KEY_PATH to root.absolutePath, KEY_PROGRESS to 100f))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(workDataOf(KEY_ERROR to (e.message ?: "Voice model download failed.")))
        }
    }

    private fun extractTarBz2(archive: File, destination: File, skipEspeak: Boolean) {
        val canonicalRoot = destination.canonicalFile.toPath()
        TarArchiveInputStream(BZip2CompressorInputStream(FileInputStream(archive))).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                val relative = entry.name.removePrefix("./")
                if (skipEspeak && relative.contains("/espeak-ng-data/")) continue
                val output = canonicalRoot.resolve(relative).normalize()
                require(output.startsWith(canonicalRoot)) { "Invalid file path in voice model archive" }
                val file = output.toFile()
                if (entry.isDirectory) {
                    file.mkdirs()
                } else if (entry.isFile) {
                    file.parentFile?.mkdirs()
                    Files.copy(tar, file.toPath(), REPLACE_EXISTING)
                }
            }
        }
    }

    private fun isExtractedTtsPack(root: File, archiveName: String): Boolean {
        val dir = if (archiveName.startsWith("archives/ur-")) "vits-piper-ur_PK-fasih-medium-int8" else "vits-piper-en_US-lessac-medium-int8"
        val model = if (dir.contains("ur_PK")) "ur_PK-fasih-medium" else "en_US-lessac-medium"
        val modelDir = File(root, "tts/$dir")
        val expectedModelHash = if (dir.contains("ur_PK")) "a7f96389ab4304bf1c07b1b94ab47e8857e626717a772bf26c381133dadb39c6" else "96a843df9c4da007e0fc224816cc6020fdc3482b47cb2684b8aab11fec8385ca"
        val expectedTokensHash = if (dir.contains("ur_PK")) "e8a50ae0c75612d18cfcf3f90800dca79f961e3ed97f9574f3535194469187fd" else "87c8ef66eae5473ed0cc0366b3964c736ca6c5f676c979522ea31234e47430b9"
        val modelFile = File(modelDir, "$model.onnx")
        val tokensFile = File(modelDir, "tokens.txt")
        return modelFile.length() > 0L && tokensFile.length() > 0L &&
            ChecksumVerifier.verifyChecksum(modelFile, expectedModelHash) && ChecksumVerifier.verifyChecksum(tokensFile, expectedTokensHash)
    }
}
