package com.ezfinance.app.ui.feature.munim

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.munim.InstalledLocalModel
import com.ezfinance.app.data.munim.LlamaCppLocalEngine
import com.ezfinance.app.data.munim.LocalDeviceProfile
import com.ezfinance.app.data.munim.LocalModelCatalog
import com.ezfinance.app.data.munim.LocalModelDownloader
import com.ezfinance.app.data.munim.LocalModelFit
import com.ezfinance.app.data.munim.LocalModelSpec
import com.ezfinance.app.data.munim.LocalModelStore
import com.ezfinance.app.data.munim.MunimChatRoute
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.munim.detectLocalDeviceProfile
import com.ezfinance.app.data.munim.localModelFit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LocalModelItemUi(
    val spec: LocalModelSpec,
    val installed: InstalledLocalModel?,
    val fit: LocalModelFit,
    val downloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = spec.sizeBytes,
    val error: String? = null,
)

data class LocalModelsUiState(
    val loading: Boolean = true,
    val device: LocalDeviceProfile? = null,
    val catalog: List<LocalModelItemUi> = emptyList(),
    val imported: List<InstalledLocalModel> = emptyList(),
    val activeId: String? = null,
    val activeModelName: String? = null,
    val chatRoute: MunimChatRoute = MunimChatRoute.EXTERNAL,
    val importing: Boolean = false,
    val engineAvailable: Boolean = false,
    val showOnboarding: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
)

/** Phase A local-model management: device tier, catalog downloads, SAF import, active model. */
class LocalModelsViewModel(context: Context) : ViewModel() {

    private val appContext = context.applicationContext
    private val store = LocalModelStore(appContext)
    private val munimStore = MunimStore(appContext)
    private val downloader = LocalModelDownloader(store)
    private val downloads = mutableMapOf<String, Job>()
    private var useAfterDownloadId: String? = null

    private val _uiState = MutableStateFlow(LocalModelsUiState())
    val uiState: StateFlow<LocalModelsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            munimStore.settings.collect { settings ->
                _uiState.update { it.copy(chatRoute = settings.providerRoute) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { loadNow() }
    }

    private suspend fun loadNow() {
        val device = withContext(Dispatchers.IO) { detectLocalDeviceProfile(appContext) }
        val installed = withContext(Dispatchers.IO) { store.installed() }
        val active = withContext(Dispatchers.IO) { store.activeId() }
        val engine = withContext(Dispatchers.IO) { LlamaCppLocalEngine.isRuntimeBundled(appContext) }
        _uiState.update { current ->
            val previous = current.catalog.associateBy { it.spec.id }
            val catalog = LocalModelCatalog.selectableFor(device.tier).map { spec ->
                val installedModel = installed.firstOrNull { it.id == spec.id }
                val prev = previous[spec.id]
                LocalModelItemUi(
                    spec = spec,
                    installed = installedModel,
                    fit = localModelFit(device, spec),
                    downloading = installedModel == null && prev?.downloading == true,
                    downloadedBytes = if (installedModel != null) spec.sizeBytes else prev?.downloadedBytes ?: 0L,
                    totalBytes = spec.sizeBytes,
                    error = prev?.error,
                )
            }
            val activeModel = installed.firstOrNull { it.id == active }
            val shouldOfferOnboarding = current.showOnboarding ||
                (
                    !store.onboardingDismissed() &&
                        engine &&
                        device.canRunLocal &&
                        installed.isEmpty()
                    )
            current.copy(
                loading = false,
                device = device,
                catalog = catalog,
                imported = installed.filter { it.source == LocalModelStore.SOURCE_IMPORTED },
                activeId = active,
                activeModelName = activeModel?.displayName,
                engineAvailable = engine,
                showOnboarding = shouldOfferOnboarding,
            )
        }
    }

    fun download(specId: String, useAfterDownload: Boolean = false) {
        if (downloads[specId]?.isActive == true) return
        val spec = LocalModelCatalog.byId(specId) ?: return
        val device = _uiState.value.device ?: return
        val fit = localModelFit(device, spec)
        if (!fit.allowed) {
            _uiState.update { it.copy(error = fit.reason ?: "This model can't run on this phone.") }
            return
        }
        useAfterDownloadId = if (useAfterDownload) specId else useAfterDownloadId.takeIf { it != specId }
        _uiState.update { state ->
            state.copy(
                error = null,
                notice = null,
                showOnboarding = if (useAfterDownload) false else state.showOnboarding,
                catalog = state.catalog.map { item ->
                    if (item.spec.id == specId) item.copy(downloading = true, downloadedBytes = 0L, error = null)
                    else item
                },
            )
        }
        val job = viewModelScope.launch {
            try {
                val model = downloader.download(spec) { done, total ->
                    _uiState.update { state ->
                        state.copy(
                            catalog = state.catalog.map { item ->
                                if (item.spec.id == specId) {
                                    item.copy(
                                        downloading = true,
                                        downloadedBytes = done,
                                        totalBytes = if (total > 0L) total else spec.sizeBytes,
                                    )
                                } else item
                            },
                        )
                    }
                }.getOrThrow()
                val shouldUse = useAfterDownloadId == specId
                if (shouldUse) {
                    if (LlamaCppLocalEngine.isRuntimeBundled(appContext)) {
                        runCatching { munimStore.setProviderRoute(MunimChatRoute.LOCAL) }
                        _uiState.update { it.copy(chatRoute = MunimChatRoute.LOCAL) }
                    }
                    useAfterDownloadId = null
                }
                _uiState.update { state ->
                    state.copy(
                        notice = if (shouldUse && LlamaCppLocalEngine.isRuntimeBundled(appContext)) {
                            "${model.displayName} downloaded, verified, and selected for local chat."
                        } else {
                            "${model.displayName} downloaded and verified."
                        },
                        catalog = state.catalog.map { item ->
                            if (item.spec.id == specId) {
                                item.copy(downloading = false, downloadedBytes = spec.sizeBytes, error = null)
                            } else item
                        },
                    )
                }
                loadNow()
            } catch (cancel: CancellationException) {
                if (useAfterDownloadId == specId) useAfterDownloadId = null
                _uiState.update { state ->
                    state.copy(
                        notice = "Download paused — tap Download to resume.",
                        catalog = state.catalog.map { item ->
                            if (item.spec.id == specId) item.copy(downloading = false) else item
                        },
                    )
                }
                throw cancel
            } catch (e: Exception) {
                if (useAfterDownloadId == specId) useAfterDownloadId = null
                _uiState.update { state ->
                    state.copy(
                        error = e.message ?: "Download failed.",
                        catalog = state.catalog.map { item ->
                            if (item.spec.id == specId) {
                                item.copy(downloading = false, error = e.message ?: "Download failed.")
                            } else item
                        },
                    )
                }
            } finally {
                downloads.remove(specId)
            }
        }
        downloads[specId] = job
    }

    fun cancelDownload(specId: String) {
        if (useAfterDownloadId == specId) useAfterDownloadId = null
        downloads.remove(specId)?.cancel()
        _uiState.update { state ->
            state.copy(
                notice = "Download paused — tap Download to resume.",
                catalog = state.catalog.map { item ->
                    if (item.spec.id == specId) item.copy(downloading = false) else item
                },
            )
        }
    }

    fun setActive(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.setActive(id) }
            _uiState.update { it.copy(error = null) }
            loadNow()
        }
    }

    fun useLocalForChat(modelId: String? = null) {
        val state = _uiState.value
        val targetId = modelId ?: state.activeId
        if (targetId == null) {
            _uiState.update { it.copy(error = "Choose or download a local model first.") }
            return
        }
        if (!state.engineAvailable) {
            _uiState.update {
                it.copy(error = "Local inference runtime is unavailable on this device. Your model stays saved.")
            }
            return
        }
        viewModelScope.launch {
            val target = withContext(Dispatchers.IO) {
                val installed = store.installed().firstOrNull { it.id == targetId }
                if (installed != null) {
                    store.setActive(targetId)
                    munimStore.setProviderRoute(MunimChatRoute.LOCAL)
                }
                installed
            }
            if (target == null) {
                _uiState.update { it.copy(error = "That local model is no longer installed.") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    chatRoute = MunimChatRoute.LOCAL,
                    error = null,
                    notice = "Munim chat now runs on this phone with ${target.displayName}.",
                )
            }
            loadNow()
        }
    }

    fun useExternalForChat() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { munimStore.setProviderRoute(MunimChatRoute.EXTERNAL) }
            _uiState.update {
                it.copy(
                    chatRoute = MunimChatRoute.EXTERNAL,
                    error = null,
                    notice = "Munim chat now uses your external provider. First use still asks for consent on this phone.",
                )
            }
            loadNow()
        }
    }

    fun dismissOnboarding() {
        store.markOnboardingDismissed()
        _uiState.update { it.copy(showOnboarding = false) }
    }

    fun startOnboardingDownload(specId: String) {
        store.markOnboardingDismissed()
        download(specId, useAfterDownload = true)
    }

    fun delete(id: String) {
        viewModelScope.launch {
            val removed = withContext(Dispatchers.IO) { store.delete(id) }
            if (!removed) {
                _uiState.update { it.copy(error = "That model is no longer installed.") }
            } else {
                _uiState.update { it.copy(error = null, notice = "Model removed from this device.") }
            }
            loadNow()
        }
    }

    fun importUri(uri: Uri) {
        if (_uiState.value.importing) return
        _uiState.update { it.copy(importing = true, error = null, notice = null) }
        viewModelScope.launch {
            try {
                val model = store.importFromUri(uri).getOrThrow()
                _uiState.update {
                    it.copy(
                        importing = false,
                        notice = "${model.displayName} imported and added to your models.",
                    )
                }
                loadNow()
            } catch (cancel: CancellationException) {
                _uiState.update { it.copy(importing = false, notice = "Import cancelled.") }
                throw cancel
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(importing = false, error = e.message ?: "Could not import that model file.")
                }
            }
        }
    }

    fun clearMessage() = _uiState.update { it.copy(error = null, notice = null) }
}
