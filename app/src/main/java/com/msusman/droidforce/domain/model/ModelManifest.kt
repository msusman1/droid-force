package com.msusman.droidforce.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class ModelManifest(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val fileName: String,
    val expectedSha256: String,
    val sizeBytes: Long,
    val parameterCount: String = "",
    val isDefault: Boolean = false
)
