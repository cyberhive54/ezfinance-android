package com.ezfinance.app.data.munim

import com.ezfinance.app.platform.PlatformRuntime

/**
 * Offline OSS build: catalog model downloads over the internet are not available.
 *
 * Users can still import a GGUF model file from local storage through
 * [LocalModelStore.importFromUri], which works completely offline.
 */
class LocalModelDownloader(private val store: LocalModelStore) {

    suspend fun download(
        spec: LocalModelSpec,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<InstalledLocalModel> {
        val downloader = PlatformRuntime.backendOrNull()?.modelDownloader
            ?: return Result.failure(
                IllegalStateException(
                    "Downloading AI models needs the internet, which EZfinance Open does not use. Import a GGUF file from storage instead.",
                ),
            )
        return downloader.download(store, spec, onProgress)
    }
}
