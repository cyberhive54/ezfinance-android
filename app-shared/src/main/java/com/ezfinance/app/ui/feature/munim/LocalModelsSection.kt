package com.ezfinance.app.ui.feature.munim

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.munim.InstalledLocalModel
import com.ezfinance.app.data.munim.LocalDeviceTier
import com.ezfinance.app.data.munim.LocalModelCatalog
import com.ezfinance.app.data.munim.LocalModelSpec
import com.ezfinance.app.data.munim.LocalModelTier
import com.ezfinance.app.data.munim.MunimChatRoute
import com.ezfinance.app.data.munim.formatLocalBytes
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.LayersIcon
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.feature.settings.SettingsInsetCard

/**
 * Settings → Munim → Local AI.
 * Calm device-first setup: compatibility, optional model downloads, custom GGUF import,
 * active model selection, route switching, and clear warnings before any multi-GB download.
 */
@Composable
fun LocalModelsSection(
    modifier: Modifier = Modifier,
    onOpenExternalProviders: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: LocalModelsViewModel = viewModel { LocalModelsViewModel(context.applicationContext) }
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    var warningTarget by remember { mutableStateOf<LocalModelSpec?>(null) }
    var deleteTarget by remember { mutableStateOf<InstalledLocalModel?>(null) }
    var confirmUseExternal by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refresh() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importUri(uri)
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val device = state.device
        AppleGroupedCard(contentPadding = 16.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = SparkleIcon,
                    tint = if (device?.canRunLocal == true) colors.accentStrong else scheme.onSurfaceVariant,
                    containerColor = if (device?.canRunLocal == true) colors.accentSoft else scheme.surfaceVariant,
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Local AI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        "Private inference on this phone",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                AppleStatusPill(
                    text = device?.tier?.label ?: "Checking…",
                    color = if (device?.canRunLocal == true) colors.accentStrong else scheme.onSurfaceVariant,
                    backgroundColor = if (device?.canRunLocal == true) colors.accentSoft else scheme.surfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                device?.reason ?: "Checking this phone's memory, storage and ABI…",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            device?.let { profile ->
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricChip(
                        label = "RAM",
                        value = formatLocalBytes(profile.totalRamBytes),
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        label = "Free storage",
                        value = formatLocalBytes(profile.freeStorageBytes),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (profile.tier != LocalDeviceTier.UNSUPPORTED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Runs entirely on this phone with llama.cpp. The engine is included in the app; only model weights are downloaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (!state.engineAvailable) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Local inference runtime is unavailable on this device. Downloaded models stay stored if you move to a supported arm64 device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning,
                )
            }
        }

        if (!state.loading) {
            AppleGroupedCard(contentPadding = 16.dp) {
                val usingLocal = state.chatRoute == MunimChatRoute.LOCAL
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(
                        icon = if (usingLocal) SparkleIcon else GlobeIcon,
                        tint = if (usingLocal) colors.accentStrong else colors.warning,
                        containerColor = if (usingLocal) colors.accentSoft else colors.warning.copy(alpha = 0.14f),
                        size = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 12.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Chat provider",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Text(
                            if (usingLocal) "Running on this phone" else "Using your external provider",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    AppleStatusPill(
                        text = if (usingLocal) "Local" else "External",
                        color = if (usingLocal) colors.accentStrong else colors.warning,
                        backgroundColor = if (usingLocal) colors.accentSoft else colors.warning.copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (usingLocal) {
                    val ready = state.engineAvailable && state.activeModelName != null
                    Text(
                        if (ready) {
                            "Munim chats use ${state.activeModelName} on this phone. Nothing leaves the device for these chats."
                        } else {
                            "Local route is selected, but no ready local model or runtime is available. Download a model here, or switch back to an external provider."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ready) scheme.onSurfaceVariant else colors.warning,
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Switch to external provider…",
                        onClick = { confirmUseExternal = true },
                        modifier = Modifier.fillMaxWidth().testTag("local_models_switch_external_button"),
                    )
                } else {
                    Text(
                        "Prompts, tool results and attachments leave this phone for your selected saved provider. Local models stay ready here until you choose one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (state.activeModelName != null) {
                        Spacer(Modifier.height(8.dp))
                        AppleSecondaryButton(
                            text = "Use ${state.activeModelName} in chat",
                            onClick = { viewModel.useLocalForChat() },
                            enabled = state.engineAvailable,
                            modifier = Modifier.fillMaxWidth().testTag("local_models_use_active_button"),
                        )
                        if (!state.engineAvailable) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Local runtime is unavailable on this device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.warning,
                            )
                        }
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.warning.copy(alpha = 0.10f))
                .border(0.75.dp, colors.warning.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                ShieldIcon,
                contentDescription = null,
                tint = colors.warning,
                modifier = Modifier.size(17.dp),
            )
            Text(
                "Before you download: models are 1–2.5 GB, need extra free space, and may be slow, heat the phone or drain battery. Local models are text-only, so images and PDFs need an external provider.",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        if (!state.loading && state.catalog.isNotEmpty()) {
            AppleSectionHeader(title = "Recommended models")
            state.catalog.forEach { item ->
                LocalModelCard(
                    item = item,
                    active = state.activeId == item.spec.id,
                    inUse = state.chatRoute == MunimChatRoute.LOCAL &&
                        state.activeId == item.spec.id &&
                        state.engineAvailable,
                    runtimeReady = state.engineAvailable,
                    importing = state.importing,
                    onDownload = { warningTarget = item.spec },
                    onCancel = { viewModel.cancelDownload(item.spec.id) },
                    onUseInChat = { viewModel.useLocalForChat(item.spec.id) },
                    onDelete = { item.installed?.let { deleteTarget = it } },
                    onOpenLicense = { uriHandler.openUri(item.spec.licenseUrl) },
                )
            }
        }

        if (device?.canRunLocal == true) {
            AppleSectionHeader(title = "Custom GGUF")
            SettingsInsetCard {
                Text(
                    "Advanced",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pick a .gguf file from this phone. It is copied into app-private storage, checked for a valid GGUF header, and hashed locally. User-supplied models are unverified — use files you trust.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                AppleSecondaryButton(
                    text = if (state.importing) "Importing…" else "Import .gguf file",
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.importing,
                    modifier = Modifier.fillMaxWidth().testTag("local_models_import_button"),
                )
                if (state.imported.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    state.imported.forEachIndexed { index, model ->
                        if (index > 0) {
                            Spacer(Modifier.height(8.dp))
                            AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                        }
                        InstalledModelRow(
                            model = model,
                            active = state.activeId == model.id,
                            inUse = state.chatRoute == MunimChatRoute.LOCAL &&
                                state.activeId == model.id &&
                                state.engineAvailable,
                            onUseInChat = { viewModel.useLocalForChat(model.id) },
                            onDelete = { deleteTarget = model },
                        )
                    }
                }
            }
        }

        state.notice?.let { notice ->
            Text(
                notice,
                style = MaterialTheme.typography.labelMedium,
                color = colors.accentStrong,
            )
        }
        state.error?.let { error ->
            Text(
                error,
                style = MaterialTheme.typography.labelMedium,
                color = colors.destructive,
            )
        }
    }

    warningTarget?.let { spec ->
        AppleConfirmModal(
            title = "Download ${spec.displayName}?",
            message = buildString {
                append("${formatLocalBytes(spec.sizeBytes)} download from ${spec.sourceRepo}.\n\n")
                append("Phone tier: ${spec.tier.label} — ${spec.qualityNote}\n\n")
                append("Requires ${formatLocalBytes(LocalModelCatalog.requiredStorageBytes(spec))} free including 2 GB headroom. Wi-Fi is recommended; mobile data may incur charges.\n\n")
                append("License: ${spec.licenseLabel}. The file is checksum-verified before use. Local models are text-only, may be slower, and can be less accurate than external providers.\n\n")
                append("Download now?")
            },
            confirmLabel = "Download model",
            destructive = false,
            onConfirm = {
                warningTarget = null
                viewModel.download(spec.id)
            },
            onDismiss = { warningTarget = null },
            testTag = "local_model_download_warning_${spec.id}",
        )
    }

    deleteTarget?.let { model ->
        val deletingActiveLocal = state.chatRoute == MunimChatRoute.LOCAL && state.activeId == model.id
        AppleConfirmModal(
            title = "Remove ${model.displayName}?",
            message = buildString {
                append("This deletes the ${formatLocalBytes(model.sizeBytes)} model file from this phone. You can download it again later.")
                if (deletingActiveLocal) {
                    append("\n\nLocal chat is currently selected — after removal Munim will need another local model or a manual switch to an external provider.")
                }
            },
            confirmLabel = "Remove model",
            destructive = true,
            onConfirm = {
                viewModel.delete(model.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
            testTag = "local_model_delete_confirm_${model.id}",
        )
    }

    if (confirmUseExternal) {
        AppleConfirmModal(
            title = "Switch Munim to an external provider?",
            message = "Your prompts, conversation history, attachments and tool results will leave this phone and go to the external provider you select in Setup. First use still requires consent for that endpoint and model.",
            confirmLabel = "Switch to external",
            destructive = false,
            onConfirm = {
                confirmUseExternal = false
                viewModel.useExternalForChat()
            },
            onDismiss = { confirmUseExternal = false },
            testTag = "local_models_switch_external_confirm",
        )
    }

    if (state.showOnboarding) {
        LocalOnboardingDialog(
            models = state.catalog.filter { it.fit.allowed },
            onDownload = { spec -> viewModel.startOnboardingDownload(spec.id) },
            onUseExternal = {
                viewModel.dismissOnboarding()
                onOpenExternalProviders()
            },
            onDismiss = viewModel::dismissOnboarding,
        )
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.48f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun LocalModelCard(
    item: LocalModelItemUi,
    active: Boolean,
    inUse: Boolean,
    runtimeReady: Boolean,
    importing: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onUseInChat: () -> Unit,
    onDelete: () -> Unit,
    onOpenLicense: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val spec = item.spec
    val installed = item.installed
    val shape = RoundedCornerShape(18.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surface)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(14.dp)
            .testTag("local_model_${spec.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleIconBadge(
                icon = if (spec.tier == LocalModelTier.RECOMMENDED) SparkleIcon else LayersIcon,
                tint = if (active) scheme.onPrimary else colors.accentStrong,
                containerColor = if (active) colors.accent else colors.accentSoft,
                size = 38.dp,
                iconSize = 19.dp,
                cornerRadius = 12.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    spec.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Text(
                    "${spec.tier.label} · ${spec.parametersLabel} · ${spec.quantization} · ${formatLocalBytes(spec.sizeBytes)}",
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    color = scheme.onSurfaceVariant,
                )
            }
            when {
                inUse -> AppleStatusPill(
                    text = "In use",
                    color = colors.success,
                    backgroundColor = colors.success.copy(alpha = 0.14f),
                )
                active -> AppleStatusPill(
                    text = "Active",
                    color = colors.success,
                    backgroundColor = colors.success.copy(alpha = 0.14f),
                )
                installed != null -> AppleStatusPill(
                    text = "Installed",
                    color = colors.success,
                    backgroundColor = colors.success.copy(alpha = 0.14f),
                )
                item.downloading -> AppleStatusPill(
                    text = "Downloading",
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
            }
        }
        Text(
            spec.qualityNote,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "License: ${spec.licenseLabel} · tap for details",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentStrong,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenLicense)
                    .padding(vertical = 3.dp)
                    .testTag("local_model_license_${spec.id}"),
            )
            Text(
                "llama.cpp",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        if (item.downloading) {
            val fraction = if (item.totalBytes > 0L) {
                (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${formatLocalBytes(item.downloadedBytes)} / ${formatLocalBytes(item.totalBytes)} · ${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    color = scheme.onSurfaceVariant,
                )
                TextButton(onClick = onCancel, modifier = Modifier.testTag("local_model_cancel_${spec.id}")) {
                    Text("Pause")
                }
            }
        } else if (installed != null) {
            if (!runtimeReady) {
                Text(
                    "Local runtime is unavailable on this device; this model stays saved.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!inUse) {
                    AppleSecondaryButton(
                        text = "Use in chat",
                        onClick = onUseInChat,
                        enabled = !importing,
                        modifier = Modifier.weight(1f).testTag("local_model_activate_${spec.id}"),
                    )
                }
                AppleDestructiveButton(
                    text = "Remove",
                    onClick = onDelete,
                    enabled = !importing,
                    outlined = true,
                    modifier = Modifier.weight(1f).testTag("local_model_remove_${spec.id}"),
                )
            }
        } else {
            val fit = item.fit
            if (fit.allowed) {
                if (!runtimeReady) {
                    Text(
                        "Local runtime is unavailable on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning,
                    )
                }
                EZButton(
                    text = "Download model",
                    onClick = onDownload,
                    enabled = runtimeReady && !importing && !item.downloading,
                    modifier = Modifier.fillMaxWidth().testTag("local_model_download_${spec.id}"),
                )
            } else {
                Text(
                    fit.reason ?: "This model can't run on this phone.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning,
                )
            }
        }
        item.error?.let { error ->
            Text(
                error,
                style = MaterialTheme.typography.labelSmall,
                color = colors.destructive,
            )
        }
    }
}

@Composable
private fun InstalledModelRow(
    model: InstalledLocalModel,
    active: Boolean,
    inUse: Boolean,
    onUseInChat: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        model.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    if (active) {
                        AppleStatusPill(
                            text = if (inUse) "In use" else "Active",
                            color = colors.success,
                            backgroundColor = colors.success.copy(alpha = 0.14f),
                        )
                    }
                }
                Text(
                    "Custom GGUF · ${formatLocalBytes(model.sizeBytes)} · SHA-256 ${model.sha256.take(10)}…",
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!inUse) {
                AppleSecondaryButton(
                    text = "Use in chat",
                    onClick = onUseInChat,
                    modifier = Modifier.weight(1f).testTag("local_imported_activate_${model.id}"),
                )
            }
            AppleDestructiveButton(
                text = "Remove",
                onClick = onDelete,
                outlined = true,
                modifier = Modifier.weight(1f).testTag("local_imported_remove_${model.id}"),
            )
        }
    }
}

@Composable
private fun LocalOnboardingDialog(
    models: List<LocalModelItemUi>,
    onDownload: (LocalModelSpec) -> Unit,
    onUseExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(
                        icon = SparkleIcon,
                        tint = colors.accentStrong,
                        containerColor = colors.accentSoft,
                        size = 42.dp,
                        iconSize = 21.dp,
                        cornerRadius = 13.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Run Munim offline?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onSurface,
                        )
                        Text(
                            "The local engine is included. Download model weights once.",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.warning.copy(alpha = 0.10f))
                        .border(0.75.dp, colors.warning.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        ShieldIcon,
                        contentDescription = null,
                        tint = colors.warning,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "Model weights are 1–2.5 GB (2 GB extra free space needed). " +
                            "Local models are text-only, can be slower or less accurate than external providers, " +
                            "and long runs may heat the phone or drain battery. Licenses vary by model. " +
                            "Nothing is sent off this phone for local chats.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (models.isEmpty()) {
                    Text(
                        "No compatible local model is available for this phone right now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning,
                    )
                } else {
                    models.forEach { item ->
                        val spec = item.spec
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(scheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        spec.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.onSurface,
                                    )
                                    Text(
                                        "${spec.tier.label} · ${formatLocalBytes(spec.sizeBytes)} · ${spec.licenseLabel} license",
                                        style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                AppleStatusPill(
                                    text = spec.parametersLabel,
                                    color = colors.accentStrong,
                                    backgroundColor = colors.accentSoft,
                                )
                            }
                            Text(
                                spec.qualityNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                            EZButton(
                                text = "Download & use locally",
                                onClick = { onDownload(spec) },
                                modifier = Modifier.fillMaxWidth().testTag("local_onboarding_download_${spec.id}"),
                            )
                        }
                    }
                }
                AppleSecondaryButton(
                    text = "Set up an external provider",
                    onClick = onUseExternal,
                    modifier = Modifier.fillMaxWidth().testTag("local_onboarding_use_external"),
                )
                AppleSecondaryButton(
                    text = "Not now",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().testTag("local_onboarding_dismiss"),
                )
            }
        }
    }
}
