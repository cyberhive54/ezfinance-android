package com.ezfinance.app.ui.feature.munim

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.munim.DEFAULT_MAX_INPUT_TOKENS
import com.ezfinance.app.data.munim.LlamaCppLocalEngine
import com.ezfinance.app.data.munim.LocalModelStore
import com.ezfinance.app.data.munim.MunimChatMessage
import com.ezfinance.app.data.munim.MunimChatRoute
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimFormatMode
import com.ezfinance.app.data.munim.MunimPreset
import com.ezfinance.app.data.munim.MunimProfile
import com.ezfinance.app.data.munim.MunimSettings
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.munim.clampMunimMaxInputTokens
import com.ezfinance.app.data.munim.munimEndpointOrigin
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class MunimProfileUi(
    val profile: MunimProfile,
    val hasKey: Boolean,
    val toolsOk: Boolean? = null,
    val visionOk: Boolean? = null,
    /** First-use external-provider consent bound to this endpoint + model + preset. */
    val consentGranted: Boolean = false,
)

data class MunimSettingsUiState(
    val enabled: Boolean = false,
    val profiles: List<MunimProfileUi> = emptyList(),
    val formPreset: MunimPreset = MunimPreset.OPENAI,
    val formBaseUrl: String = MunimPreset.OPENAI.baseUrl,
    val formModel: String = MunimPreset.OPENAI.defaultModel,
    val formCustomModel: Boolean = false,
    val formModelCustomText: String = "",
    val formKey: String = "",
    val maxSteps: String = "8",
    val maxToolCalls: String = "10",
    val maxInputTokens: String = DEFAULT_MAX_INPUT_TOKENS.toString(),
    val formatMode: MunimFormatMode = MunimFormatMode.AUTO,
    val openRouterModels: List<String> = emptyList(),
    val testResults: Map<String, String> = emptyMap(),
    val savedNote: String? = null,
    val isBusy: Boolean = false,
    /** Profile being edited in place (Phase 4); null = add mode. */
    val editingId: String? = null,
    val livePromptInput: String = "Hello Munim! Reply in one short sentence.",
    val livePromptRunning: Boolean = false,
    val livePromptOutput: String? = null,
    val livePromptMeta: String? = null,
    val livePromptError: Boolean = false,
    val providerRoute: MunimChatRoute = MunimChatRoute.EXTERNAL,
    val localActiveModelName: String? = null,
    val localEngineAvailable: Boolean = false,
)

class MunimSettingsViewModel(
    private val store: MunimStore,
    private val themeStore: ThemeStore,
    private val client: MunimClient = MunimClient(),
    private val localStore: LocalModelStore? = null,
    private val localRuntimeAvailable: () -> Boolean = { LlamaCppLocalEngine.isRuntimeBundled() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(MunimSettingsUiState())
    val uiState: StateFlow<MunimSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            themeStore.preferences.collect { prefs ->
                _uiState.update { it.copy(enabled = prefs.munimEnabled) }
            }
        }
        viewModelScope.launch {
            store.settings.collect { config ->
                val enriched = config.profiles.map { profile ->
                    val probe = runCatching { store.probeFor(profile.id) }.getOrNull()
                    MunimProfileUi(
                        profile = profile,
                        hasKey = store.hasKeyFor(profile.id),
                        toolsOk = probe?.toolsOk,
                        visionOk = probe?.visionOk,
                        consentGranted = store.hasExternalConsent(profile),
                    )
                }
                _uiState.update {
                    it.copy(
                        profiles = enriched,
                        maxSteps = config.maxSteps.toString(),
                        maxToolCalls = config.maxToolCallsPerMessage.toString(),
                        maxInputTokens = config.maxInputTokens.toString(),
                        formatMode = config.formatMode,
                        providerRoute = config.providerRoute,
                    )
                }
            }
        }
        refreshLocalState()
        viewModelScope.launch {
            val cached = store.cachedOpenRouterModels()
            if (cached.isNotEmpty()) _uiState.update { it.copy(openRouterModels = cached) }
        }
    }

    fun setEnabled(enabled: Boolean) = viewModelScope.launch { themeStore.setMunimEnabled(enabled) }

    fun refreshLocalState() {
        viewModelScope.launch {
            val active = withContext(Dispatchers.IO) { localStore?.activeModel() }
            val runtime = withContext(Dispatchers.IO) {
                runCatching { localRuntimeAvailable() }.getOrDefault(false)
            }
            _uiState.update {
                it.copy(
                    localActiveModelName = active?.displayName,
                    localEngineAvailable = runtime,
                )
            }
        }
    }

    fun useExternalForChat() = viewModelScope.launch {
        store.setProviderRoute(MunimChatRoute.EXTERNAL)
        _uiState.update {
            it.copy(
                providerRoute = MunimChatRoute.EXTERNAL,
                savedNote = "Chat route set to external provider. First use still asks for consent.",
            )
        }
    }

    fun useLocalForChat() {
        val model = _uiState.value.localActiveModelName
        if (model == null) {
            _uiState.update { it.copy(savedNote = "Choose or download a local model in the Local AI tab first.") }
            return
        }
        if (!_uiState.value.localEngineAvailable) {
            _uiState.update { it.copy(savedNote = "Local inference runtime is unavailable on this device.") }
            return
        }
        viewModelScope.launch {
            store.setProviderRoute(MunimChatRoute.LOCAL)
            _uiState.update {
                it.copy(
                    providerRoute = MunimChatRoute.LOCAL,
                    savedNote = "Chat route set to local: $model on this phone.",
                )
            }
        }
    }

    fun selectFormat(mode: MunimFormatMode) {
        _uiState.update { it.copy(formatMode = mode) }
        viewModelScope.launch { store.setFormatMode(mode) }
    }

    fun selectFormPreset(preset: MunimPreset) {
        _uiState.update {
            it.copy(
                formPreset = preset,
                formBaseUrl = preset.baseUrl,
                formModel = preset.defaultModel,
                formCustomModel = false,
                formModelCustomText = "",
                savedNote = null,
            )
        }
        if (preset == MunimPreset.OPENROUTER && _uiState.value.openRouterModels.isEmpty()) fetchOpenRouterModels()
    }

    fun onFormBaseUrl(value: String) = _uiState.update { it.copy(formBaseUrl = value, savedNote = null) }
    fun onFormKey(value: String) = _uiState.update { it.copy(formKey = value, savedNote = null) }
    fun onFormModelText(value: String) = _uiState.update { it.copy(formModel = value, savedNote = null) }
    fun onFormCustomText(value: String) = _uiState.update { it.copy(formModelCustomText = value, savedNote = null) }
    fun onMaxSteps(value: String) = _uiState.update { it.copy(maxSteps = value.filter { c -> c.isDigit() }) }
    fun onMaxToolCalls(value: String) = _uiState.update { it.copy(maxToolCalls = value.filter { c -> c.isDigit() }) }
    fun onMaxInputTokens(value: String) = _uiState.update { it.copy(maxInputTokens = value.filter { c -> c.isDigit() }) }

    fun selectFormModel(value: String) {
        if (value == CUSTOM_MODEL) {
            _uiState.update { it.copy(formCustomModel = true) }
        } else {
            _uiState.update { it.copy(formCustomModel = false, formModel = value) }
        }
    }

    private fun fetchOpenRouterModels() = viewModelScope.launch {
        val models = runCatching { client.fetchOpenRouterModels() }.getOrDefault(emptyList())
        if (models.isNotEmpty()) {
            store.cacheOpenRouterModels(models)
            _uiState.update { it.copy(openRouterModels = models) }
        } else {
            _uiState.update { it.copy(savedNote = "Couldn't load the OpenRouter model list — type the exact slug below.") }
        }
    }

    /** Phase 4: load a profile into the form for in-place editing. */
    fun startEdit(id: String) {
        val item = _uiState.value.profiles.firstOrNull { it.profile.id == id } ?: return
        val profile = item.profile
        val preset = profile.preset
        val knownModel = profile.model in preset.models
        _uiState.update {
            it.copy(
                editingId = id,
                formPreset = preset,
                formBaseUrl = profile.baseUrl,
                formModel = if (preset.dynamicModels || knownModel) profile.model else preset.defaultModel,
                formCustomModel = !preset.dynamicModels && !preset.custom && !knownModel,
                formModelCustomText = if (!preset.dynamicModels && !preset.custom && !knownModel) profile.model else "",
                formKey = "",
                savedNote = null,
            )
        }
        if (preset == MunimPreset.OPENROUTER && _uiState.value.openRouterModels.isEmpty()) fetchOpenRouterModels()
    }

    fun cancelEdit() {
        _uiState.update { it.copy(editingId = null, formKey = "", formModelCustomText = "", savedNote = null) }
    }

    fun addProfile() {
        val state = _uiState.value
        val editingId = state.editingId
        val key = state.formKey.trim()
        if (editingId == null && key.isBlank()) {
            _uiState.update { it.copy(savedNote = "Paste an API key for this profile first.") }
            return
        }
        val baseUrl = state.formBaseUrl.trim()
        val endpointError = runCatching { client.endpoint(baseUrl, "models") }.exceptionOrNull()
        if (endpointError != null) {
            _uiState.update { it.copy(savedNote = endpointError.message ?: "Base URL must use HTTPS.") }
            return
        }
        val model = if (state.formPreset.dynamicModels || state.formPreset.custom || state.formCustomModel) {
            if (state.formPreset.dynamicModels) state.formModel.trim() else state.formModelCustomText.trim()
        } else {
            state.formModel.trim()
        }
        if (model.isBlank()) {
            _uiState.update { it.copy(savedNote = "Choose or type a model.") }
            return
        }
        val profile = MunimProfile(
            id = editingId ?: UUID.randomUUID().toString(),
            presetId = state.formPreset.name,
            baseUrl = baseUrl,
            model = model,
        )
        viewModelScope.launch {
            if (key.isNotBlank()) store.saveKeyFor(profile.id, key)
            if (editingId != null) store.clearProbe(profile.id)
            val updated = if (editingId == null) {
                state.profiles.map { it.profile } + profile
            } else {
                state.profiles.map { if (it.profile.id == editingId) profile else it.profile }
            }
            store.saveProfiles(updated)
            _uiState.update {
                it.copy(
                    editingId = null,
                    formKey = "",
                    formModelCustomText = "",
                    savedNote = if (editingId == null) {
                        "Profile added. The first saved profile with a key is the active provider."
                    } else {
                        "Profile updated. Re-run Test to refresh Tools/Vision."
                    },
                )
            }
        }
    }

    fun moveProfile(id: String, direction: Int) {
        val current = _uiState.value.profiles.map { it.profile }
        val index = current.indexOfFirst { it.id == id }
        val target = index + direction
        if (index < 0 || target !in current.indices) return
        val reordered = current.toMutableList().apply {
            val item = removeAt(index)
            add(target, item)
        }
        viewModelScope.launch { store.saveProfiles(reordered) }
    }

    fun deleteProfile(id: String) = viewModelScope.launch {
        _uiState.value.profiles.firstOrNull { it.profile.id == id }?.profile?.let { profile ->
            store.revokeExternalConsent(profile)
        }
        store.deleteKeyFor(id)
        store.saveProfiles(_uiState.value.profiles.map { it.profile }.filterNot { it.id == id })
        _uiState.update { state ->
            state.copy(
                testResults = state.testResults - id,
                editingId = if (state.editingId == id) null else state.editingId,
                savedNote = "Profile removed.",
            )
        }
    }

    fun testProfile(id: String) {
        val profile = _uiState.value.profiles.firstOrNull { it.profile.id == id }?.profile ?: return
        if (!_uiState.value.profiles.first { it.profile.id == id }.consentGranted) {
            _uiState.update {
                it.copy(
                    testResults = it.testResults + (id to "Consent required: allow external provider in Munim first"),
                )
            }
            return
        }
        _uiState.update { it.copy(testResults = it.testResults + (id to "Testing…")) }
        viewModelScope.launch {
            val key = store.loadKeyFor(id)
            val result = if (key.isNullOrBlank()) {
                "Failed: no key saved for this profile"
            } else {
                val conn = client.testConnection(profile, key)
                if (conn.isFailure) {
                    "Failed: ${conn.exceptionOrNull()?.message}"
                } else {
                    // Phase 2 capability probe: cached per profile; the agent uses
                    // probed vision over the preset heuristic.
                    val tools = runCatching { client.probeTools(profile, key) }.getOrDefault(false)
                    val vision = runCatching { client.probeVision(profile, key) }.getOrDefault(false)
                    store.saveProbe(id, tools, vision)
                    "${conn.getOrThrow()} Tools: ${if (tools) "supported" else "unsupported"} · Vision: ${if (vision) "supported" else "unsupported"}"
                }
            }
            _uiState.update { it.copy(testResults = it.testResults + (id to result)) }
        }
    }

    fun revokeConsent(profileId: String) = viewModelScope.launch {
        val profile = _uiState.value.profiles.firstOrNull { it.profile.id == profileId }?.profile ?: return@launch
        store.revokeExternalConsent(profile)
        _uiState.update { state ->
            state.copy(
                profiles = state.profiles.map { item ->
                    if (item.profile.id == profileId) item.copy(consentGranted = false) else item
                },
                savedNote = "External consent revoked for ${profile.label}. It will ask again before the next external request.",
            )
        }
    }

    fun clearAllKeys() = viewModelScope.launch {
        store.clearKey()
        _uiState.update { state ->
            state.copy(
                profiles = state.profiles.map { it.copy(hasKey = false, consentGranted = false) },
                savedNote = "All keys removed from this device. Profiles were kept.",
            )
        }
    }

    fun saveCaps() = viewModelScope.launch {
        val state = _uiState.value
        store.saveConfig(
            MunimSettings(
                profiles = state.profiles.map { it.profile },
                maxSteps = state.maxSteps.toIntOrNull() ?: 8,
                maxToolCallsPerMessage = state.maxToolCalls.toIntOrNull() ?: 10,
                formatMode = state.formatMode,
                providerRoute = state.providerRoute,
                maxInputTokens = clampMunimMaxInputTokens(
                    state.maxInputTokens.toIntOrNull() ?: DEFAULT_MAX_INPUT_TOKENS,
                ),
            ),
        )
        _uiState.update { it.copy(savedNote = "Step, tool & token limits saved.") }
    }

    fun onLivePromptChange(value: String) = _uiState.update {
        it.copy(livePromptInput = value, livePromptError = false)
    }

    fun testActiveDefaultProfile() {
        val defaultProfile = _uiState.value.profiles.firstOrNull()?.profile
        if (defaultProfile == null) {
            _uiState.update {
                it.copy(
                    livePromptOutput = "Add at least one AI profile below to test.",
                    livePromptMeta = null,
                    livePromptError = true,
                )
            }
            return
        }
        testProfile(defaultProfile.id)
    }

    fun runLivePromptTest() {
        val state = _uiState.value
        val prompt = state.livePromptInput.trim()
        if (prompt.isBlank()) {
            _uiState.update {
                it.copy(
                    livePromptOutput = "Enter a short test message first.",
                    livePromptMeta = null,
                    livePromptError = true,
                )
            }
            return
        }
        val candidates = state.profiles.map { it.profile }
        if (candidates.isEmpty()) {
            _uiState.update {
                it.copy(
                    livePromptOutput = "No provider profile configured yet — add one below first.",
                    livePromptMeta = null,
                    livePromptError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            val profile = candidates.firstOrNull { runCatching { store.hasKeyFor(it.id) }.getOrDefault(false) }
            if (profile == null) {
                _uiState.update {
                    it.copy(
                        livePromptOutput = "Save an API key for one profile first.",
                        livePromptMeta = null,
                        livePromptError = true,
                    )
                }
                return@launch
            }
            if (!runCatching { store.hasExternalConsent(profile) }.getOrDefault(false)) {
                _uiState.update {
                    it.copy(
                        livePromptOutput = "Allow external provider consent before sending prompts. Open the Munim chat and send once, or manage consent in Saved providers.",
                        livePromptMeta = "Consent required",
                        livePromptError = true,
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    livePromptRunning = true,
                    livePromptOutput = null,
                    livePromptMeta = "Calling provider…",
                    livePromptError = false,
                )
            }
            val startedMs = System.currentTimeMillis()
            val key = store.loadKeyFor(profile.id)
            val replyResult = runCatching {
                client.chat(
                    profile = profile,
                    apiKey = key.orEmpty(),
                    messages = listOf(
                        MunimChatMessage(
                            role = "system",
                            content = "You are Munim, EZfinance's concise financial assistant. ${state.formatMode.instruction}",
                        ),
                        MunimChatMessage(role = "user", content = prompt),
                    ),
                    tools = emptyList(),
                    stream = false,
                )
            }
            val reply = replyResult.getOrNull()
            if (reply != null) {
                val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
                val tokens = reply.usage?.resolvedTotal()?.let { " · $it tokens" }.orEmpty()
                val cache = reply.usage?.cachedInputTokens?.takeIf { it > 0 }?.let { " · $it cached" }.orEmpty()
                _uiState.update {
                    it.copy(
                        livePromptRunning = false,
                        livePromptOutput = reply.message.content.ifBlank { "(Empty reply from model)" },
                        livePromptMeta = "${profile.preset.label} · ${profile.model} · ${elapsedMs}ms$tokens$cache",
                        livePromptError = false,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        livePromptRunning = false,
                        livePromptOutput = "${profile.preset.label}: ${replyResult.exceptionOrNull()?.message ?: "request failed"}",
                        livePromptMeta = "Manual provider failed — switch providers in Saved providers",
                        livePromptError = true,
                    )
                }
            }
        }
    }

    private companion object {
        const val CUSTOM_MODEL = "__custom"
    }
}

/** Settings → Munim (Functionality tab): BYOK setup, format, saved providers, live test lab, safety limits. */
@Composable
fun MunimSettingsSection(
    modifier: Modifier = Modifier,
    onOpenMunimSheet: () -> Unit = {},
    onOpenMunimWithPrompt: (String) -> Unit = {},
    onTestVoiceToMunim: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: MunimSettingsViewModel = viewModel {
        MunimSettingsViewModel(
            MunimStore(context),
            ThemeStore(context),
            localStore = LocalModelStore(context),
        )
    }
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    var confirmClearAllKeys by remember { mutableStateOf(false) }
    var confirmUseExternal by remember { mutableStateOf(false) }
    val firstKeyedProfileId = state.profiles.firstOrNull { it.hasKey }?.profile?.id
    val firstKeyedProfile = state.profiles.firstOrNull { it.hasKey }?.profile

    LaunchedEffect(Unit) { viewModel.refreshLocalState() }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Overview & Master Switch
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = SparkleIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Munim",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "On-device or your own AI key",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.enabled, onCheckedChange = viewModel::setEnabled)
            }
            Spacer(Modifier.height(10.dp))
            AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                "Munim reads and changes your money only through reviewed tools. Keys stay in this phone's Keystore; local models stay in app-private storage. Audit events are encrypted on this device and sync to the optional cloud ai_audit table only when cloud sync is active. Every write pauses for your approval with a before/after diff.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val localRoute = state.providerRoute == MunimChatRoute.LOCAL
                AppleStatusPill(
                    text = if (localRoute) "Local chat" else "External chat",
                    color = if (localRoute) colors.accentStrong else colors.warning,
                    backgroundColor = if (localRoute) colors.accentSoft else colors.warning.copy(alpha = 0.14f),
                )
                Text(
                    when {
                        localRoute && state.localActiveModelName != null && state.localEngineAvailable ->
                            "${state.localActiveModelName} on this phone"
                        localRoute && state.localActiveModelName == null ->
                            "No local model ready — open Local AI"
                        localRoute -> "${state.localActiveModelName ?: "Model"} saved; runtime pending in this build"
                        firstKeyedProfile != null -> "${firstKeyedProfile.preset.label} · ${firstKeyedProfile.model}"
                        else -> "Add a provider key below or use Local AI"
                    },
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (state.providerRoute == MunimChatRoute.EXTERNAL) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.warning.copy(alpha = 0.10f))
                    .border(0.75.dp, colors.warning.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppleIconBadge(
                    icon = GlobeIcon,
                    tint = colors.warning,
                    containerColor = colors.warning.copy(alpha = 0.14f),
                    size = 34.dp,
                    iconSize = 17.dp,
                    cornerRadius = 11.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "External providers send data off this phone",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    firstKeyedProfile?.let { active ->
                        Text(
                            "Destination: ${munimEndpointOrigin(active.baseUrl)} · ${active.model}",
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            color = colors.warning,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "Your prompts, conversation history, attachments and tool results go to the selected provider. Consent is required once per endpoint + model, and is asked again if the URL or model changes. Provider-side prompt caching and retention follow that provider's policy; Munim never reuses a cached model answer on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Answer Format
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSectionHeader(title = "Answer format")
            AppleGroupedCard {
                AppleSegmentedControl(
                    options = MunimFormatMode.entries,
                    selected = state.formatMode,
                    onSelect = viewModel::selectFormat,
                    label = { it.label },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sent to the model on every turn. Chat also formats tables, JSON, and CSV regardless of provider output.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Saved Providers (manual, no automatic external fallback)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSectionHeader(title = "Saved providers")
            AppleGroupedCard {
                if (state.providerRoute == MunimChatRoute.LOCAL) {
                    Text(
                        if (state.localActiveModelName != null && state.localEngineAvailable) {
                            "Chat route: local using ${state.localActiveModelName}. External providers are used only after you switch manually."
                        } else {
                            "Chat route: local, but no ready local model is available. Open Local AI to download one, or switch to an external provider below."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.localActiveModelName != null && state.localEngineAvailable) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            colors.warning
                        },
                    )
                    if (firstKeyedProfileId != null) {
                        Spacer(Modifier.height(8.dp))
                        AppleSecondaryButton(
                            text = "Use external provider for chat",
                            onClick = { confirmUseExternal = true },
                            modifier = Modifier.fillMaxWidth().testTag("munim_use_external_button"),
                        )
                    }
                } else if (firstKeyedProfileId != null) {
                    Text(
                        "Chat route: external using the active profile below. First use asks for consent for that endpoint + model, and changing the URL or model asks again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "Chat route: external, but no provider key is saved yet. Add a key below; the first send asks for consent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (
                    state.providerRoute == MunimChatRoute.EXTERNAL &&
                    state.localActiveModelName != null &&
                    state.localEngineAvailable
                ) {
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Switch to local: ${state.localActiveModelName}",
                        onClick = viewModel::useLocalForChat,
                        modifier = Modifier.fillMaxWidth().testTag("munim_use_local_button"),
                    )
                }
                if (state.profiles.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    Spacer(Modifier.height(10.dp))
                }
                if (state.profiles.isEmpty()) {
                    Text(
                        "No providers yet — add one below. Quick capture still works until then.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "Manual only: the first saved profile with a key is the active external profile. Munim never switches providers automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    state.profiles.forEachIndexed { index, item ->
                        if (index > 0) {
                            Spacer(Modifier.height(10.dp))
                            AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                            Spacer(Modifier.height(10.dp))
                        }
                        val profile = item.profile
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.accentSoft)
                                        .border(0.75.dp, colors.accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        profile.preset.label.take(2).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.accentStrong,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            profile.preset.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (state.providerRoute == MunimChatRoute.EXTERNAL && profile.id == firstKeyedProfileId) {
                                            AppleStatusPill(text = "Active")
                                        }
                                    }
                                    Text(
                                        "${profile.model} · ${if (item.hasKey) "key saved" else "no key"}",
                                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        if (item.toolsOk == null && item.visionOk == null) {
                                            "Not tested — tap Test to probe capabilities"
                                        } else {
                                            "Tools: ${if (item.toolsOk == true) "✓" else if (item.toolsOk == false) "✗" else "?"} · Vision: ${if (item.visionOk == true) "✓" else if (item.visionOk == false) "✗" else "?"}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.toolsOk == true && item.visionOk == true) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (item.hasKey) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AppleStatusPill(
                                        text = if (item.consentGranted) "External consent" else "Consent required",
                                        color = if (item.consentGranted) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                        backgroundColor = if (item.consentGranted) colors.warning.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    if (item.consentGranted) {
                                        ProfileTextAction(
                                            label = "Revoke",
                                            onClick = { viewModel.revokeConsent(profile.id) },
                                            modifier = Modifier.testTag("munim_revoke_consent_${profile.id}"),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ProfileTextAction(
                                    label = "↑",
                                    enabled = index > 0,
                                    onClick = { viewModel.moveProfile(profile.id, -1) },
                                )
                                ProfileTextAction(
                                    label = "↓",
                                    enabled = index < state.profiles.lastIndex,
                                    onClick = { viewModel.moveProfile(profile.id, 1) },
                                )
                                ProfileTextAction(
                                    label = "Test",
                                    onClick = { viewModel.testProfile(profile.id) },
                                    modifier = Modifier.weight(1f),
                                )
                                ProfileIconAction(
                                    icon = EditIcon,
                                    contentDescription = "Edit profile",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    onClick = { viewModel.startEdit(profile.id) },
                                )
                                ProfileIconAction(
                                    icon = TrashIcon,
                                    contentDescription = "Delete profile",
                                    tint = colors.destructive,
                                    onClick = { viewModel.deleteProfile(profile.id) },
                                )
                            }
                            state.testResults[profile.id]?.let { result ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    result,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (state.profiles.any { it.hasKey }) {
                        Spacer(Modifier.height(12.dp))
                        AppleDestructiveButton(
                            text = "Clear all keys from device",
                            onClick = { confirmClearAllKeys = true },
                            enabled = !state.isBusy,
                            outlined = true,
                            modifier = Modifier.fillMaxWidth().testTag("munim_clear_keys_button"),
                        )
                    }
                }
            }
        }

        // Add or Edit Profile
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSectionHeader(title = if (state.editingId == null) "Add profile" else "Edit profile")
            AppleGroupedCard {
                EZPillRow(
                    options = MunimPreset.entries,
                    selected = state.formPreset,
                    onSelect = viewModel::selectFormPreset,
                    label = { it.label },
                )
                Spacer(Modifier.height(10.dp))
                EZField("Base URL", state.formBaseUrl, viewModel::onFormBaseUrl)
                when (state.formPreset) {
                    MunimPreset.QWEN -> {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Workspace domain preferred (…maas.aliyuncs.com/compatible-mode/v1) — key region must match endpoint region.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MunimPreset.OPENROUTER -> {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (state.openRouterModels.isEmpty()) {
                                "Loading the live model list…"
                            } else {
                                "${state.openRouterModels.size} models available — type the exact slug (e.g. openai/gpt-6.2-sol)."
                            },
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Unit
                }
                Spacer(Modifier.height(10.dp))
                when {
                    state.formPreset.dynamicModels -> {
                        EZField("Model (OpenRouter slug)", state.formModel, viewModel::onFormModelText)
                    }
                    state.formPreset.custom -> {
                        EZField("Model", state.formModelCustomText, viewModel::onFormCustomText)
                    }
                    else -> {
                        EZPillRow(
                            options = state.formPreset.models + CUSTOM_MODEL_SENTINEL,
                            selected = if (state.formCustomModel) CUSTOM_MODEL_SENTINEL else state.formModel,
                            onSelect = viewModel::selectFormModel,
                            label = { if (it == CUSTOM_MODEL_SENTINEL) "Custom…" else it },
                        )
                        if (state.formCustomModel) {
                            Spacer(Modifier.height(8.dp))
                            EZField("Custom model", state.formModelCustomText, viewModel::onFormCustomText)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                EZField("API key", state.formKey, viewModel::onFormKey, password = true)
                Spacer(Modifier.height(12.dp))
                EZButton(
                    text = if (state.editingId == null) "Add profile" else "Save profile",
                    onClick = viewModel::addProfile,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.editingId != null) {
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Cancel edit",
                        onClick = viewModel::cancelEdit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Live Munim Test Lab (sheet, voice, key probe, and real prompt check right here)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSectionHeader(title = "Try it live")
            AppleGroupedCard(modifier = Modifier.testTag("munim_live_test_card")) {
                Text(
                    "Test your saved keys and tools, try voice input, or open the full Munim sheet without leaving this page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EZButton(
                        text = "Open Munim sheet",
                        onClick = onOpenMunimSheet,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("munim_open_sheet_button"),
                    )
                    AppleSecondaryButton(
                        text = "Test Voice",
                        onClick = onTestVoiceToMunim,
                        modifier = Modifier
                            .weight(0.75f)
                            .testTag("munim_test_voice_button"),
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = if (state.profiles.firstOrNull()?.let { state.testResults[it.profile.id] } == "Testing…") {
                        "Testing active API…"
                    } else {
                        "Test default API, tools & vision"
                    },
                    onClick = viewModel::testActiveDefaultProfile,
                    enabled = !state.livePromptRunning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("munim_test_active_api_button"),
                )
                state.profiles.firstOrNull()?.let { primary ->
                    state.testResults[primary.profile.id]?.let { probeStatus ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            probeStatus,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (probeStatus.startsWith("Failed")) colors.destructive else colors.accentStrong,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                Spacer(Modifier.height(10.dp))
                EZField(
                    label = "Live test prompt",
                    value = state.livePromptInput,
                    onValueChange = viewModel::onLivePromptChange,
                    singleLine = false,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppleSecondaryButton(
                        text = if (state.livePromptRunning) "Sending…" else "Send live test",
                        onClick = viewModel::runLivePromptTest,
                        enabled = !state.livePromptRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("munim_send_live_prompt_button"),
                    )
                    AppleSecondaryButton(
                        text = "Run in sheet",
                        onClick = {
                            val prompt = state.livePromptInput.trim()
                            if (prompt.isNotBlank()) onOpenMunimWithPrompt(prompt)
                            else onOpenMunimSheet()
                        },
                        enabled = !state.livePromptRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("munim_run_in_sheet_button"),
                    )
                }
                if (state.livePromptOutput != null || state.livePromptMeta != null) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (state.livePromptError) colors.destructive.copy(alpha = 0.10f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            )
                            .border(
                                0.75.dp,
                                if (state.livePromptError) colors.destructive.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.livePromptMeta?.let { meta ->
                            Text(
                                meta,
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.livePromptError) colors.destructive else colors.accentStrong,
                            )
                        }
                        state.livePromptOutput?.let { out ->
                            Text(
                                out,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // Safety Limits
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSectionHeader(title = "Limits, tokens & caching")
            AppleGroupedCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { EZField("Max steps / turn", state.maxSteps, viewModel::onMaxSteps) }
                    Box(Modifier.weight(1f)) { EZField("Max tool calls / msg", state.maxToolCalls, viewModel::onMaxToolCalls) }
                }
                Spacer(Modifier.height(8.dp))
                EZField(
                    label = "Max input tokens / request",
                    value = state.maxInputTokens,
                    onValueChange = viewModel::onMaxInputTokens,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Estimated cap for system prompt + tool definitions + conversation history sent per model call (4,000–128,000). Lower saves cost; older turns are dropped whole when exceeded.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Prompt caching, tokens & privacy",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                    )
                    Text(
                        "The system prompt, tool schemas and oldest turns stay in a stable prefix so providers with automatic prompt caching can reuse it. Cached input tokens reported by your provider are shown per reply and in the session footer. Munim never caches or reuses model answers on this device; older turns and past images are omitted only to fit the token budget.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                AppleSecondaryButton(
                    text = "Save limits",
                    onClick = viewModel::saveCaps,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.savedNote?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentStrong,
                    )
                }
            }
        }
    }

    if (confirmUseExternal) {
        val target = firstKeyedProfile
        AppleConfirmModal(
            title = "Switch Munim to an external provider?",
            message = "Prompts, conversation history, attachments and tool results will leave this phone and go to " +
                (target?.let { "${it.preset.label} · ${it.model} (${munimEndpointOrigin(it.baseUrl)})" } ?: "your selected provider") +
                ". First external use still requires consent for that endpoint and model.",
            confirmLabel = "Switch to external",
            destructive = false,
            onConfirm = {
                confirmUseExternal = false
                viewModel.useExternalForChat()
            },
            onDismiss = { confirmUseExternal = false },
            testTag = "munim_switch_external_confirm_modal",
        )
    }

    if (confirmClearAllKeys) {
        AppleConfirmModal(
            title = "Remove all API keys?",
            message = "This removes every stored provider key from this device's Keystore. Your profile list stays intact.",
            confirmLabel = "Remove all keys",
            destructive = true,
            onConfirm = {
                viewModel.clearAllKeys()
                confirmClearAllKeys = false
            },
            onDismiss = { confirmClearAllKeys = false },
            testTag = "munim_clear_keys_confirm_modal",
        )
    }
}

@Composable
private fun ProfileTextAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(12.dp)
    Pressable(onClick = onClick, modifier = modifier, enabled = enabled) {
        Box(
            Modifier
                .heightIn(min = 38.dp)
                .clip(shape)
                .background(
                    if (enabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                )
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun ProfileIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Pressable(onClick = onClick) {
        Box(
            Modifier
                .size(38.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}

private const val CUSTOM_MODEL_SENTINEL = "__custom"
