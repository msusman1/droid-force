package com.msusman.droidforce.data.downloader

import com.msusman.droidforce.BuildConfig

/** Token is supplied from ignored local.properties by Gradle at build time. */
object HuggingFaceConfig {
    val ACCESS_TOKEN: String
        get() = BuildConfig.HF_ACCESS_TOKEN

    val isConfigured: Boolean
        get() = ACCESS_TOKEN.startsWith("hf_") && ACCESS_TOKEN.length > 8
}
