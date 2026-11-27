package com.msusman.droidforce.data.downloader

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

object ChecksumVerifier {
    fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { inputStream ->
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        val hashBytes = digest.digest()
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyChecksum(file: File, expectedSha256: String): Boolean {
        if (expectedSha256.isBlank()) return true
        if (!file.exists()) return false
        val actual = calculateSha256(file)
        return actual.equals(expectedSha256.trim(), ignoreCase = true)
    }
}
