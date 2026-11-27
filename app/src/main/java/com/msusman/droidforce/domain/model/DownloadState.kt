package com.msusman.droidforce.domain.model

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long, val progress: Float) : DownloadState
    data object Verifying : DownloadState
    data class Completed(val localPath: String) : DownloadState
    data class Error(val message: String) : DownloadState
}
