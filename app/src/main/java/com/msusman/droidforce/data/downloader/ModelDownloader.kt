package com.msusman.droidforce.data.downloader

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class ModelDownloader(
    private val okHttpClient: OkHttpClient = OkHttpClient()
) {
    fun download(
        url: String,
        destinationFile: File,
        accessToken: String?,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ) {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("Model URL must use HTTPS")
        val existingBytes = if (destinationFile.exists()) destinationFile.length() else 0L
        val request = Request.Builder()
            .url(url)
            .apply { accessToken?.takeIf(String::isNotBlank)?.let { header("Authorization", "Bearer $it") } }
            .apply { if (existingBytes > 0L) header("Range", "bytes=$existingBytes-") }
            .build()

        val response = okHttpClient.newCall(request).execute()
        response.use {
        if (!response.isSuccessful) {
            val message = when (response.code) {
                401 -> "Hugging Face returned 401 Unauthorized. Check that the token is valid and that you accepted the Gemma model terms."
                403 -> "Hugging Face denied access. Confirm the token has read access and your account has accepted the Gemma model terms."
                else -> "Failed to download model: HTTP ${response.code}"
            }
            throw IOException(message)
        }

        val body = response.body
        val append = existingBytes > 0L && response.code == 206
        val totalBytes = if (append) existingBytes + body.contentLength() else body.contentLength()

        destinationFile.parentFile?.mkdirs()

        body.byteStream().use { inputStream ->
            FileOutputStream(destinationFile, append).use { outputStream ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                var downloadedBytes = if (append) existingBytes else 0L

                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                    downloadedBytes += bytesRead
                    onProgress(downloadedBytes, totalBytes)
                }
                outputStream.flush()
            }
        }
        if (totalBytes > 0L && destinationFile.length() != totalBytes) {
            throw IOException("Incomplete model download (${destinationFile.length()} of $totalBytes bytes)")
        }
        }
    }
}
