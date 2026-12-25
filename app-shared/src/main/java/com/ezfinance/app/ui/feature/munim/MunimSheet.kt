package com.ezfinance.app.ui.feature.munim

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.BuildConfig
import com.ezfinance.app.data.capture.VoiceRecognizer
import com.ezfinance.app.data.munim.LlamaCppLocalEngine
import com.ezfinance.app.data.munim.LocalModelStore
import com.ezfinance.app.data.munim.MunimChatRoute
import com.ezfinance.app.data.munim.MunimAuditRepository
import com.ezfinance.app.data.munim.MunimHistoryStore
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.munim.MunimToolRegistry
import com.ezfinance.app.data.munim.RichBlock
import com.ezfinance.app.data.munim.parseRichText
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.HttpSignerBridge
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.CameraIcon
import com.ezfinance.app.ui.common.ClipIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.MicIcon
import com.ezfinance.app.ui.common.PlusIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ScanIcon
import com.ezfinance.app.ui.common.SendArrowIcon
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.SparkleIcon
import com.ezfinance.app.ui.common.StopIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.feature.capture.QuickAddIntent
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.ThemeStore
import com.kyant.shapes.Capsule
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Munim chat sheet: Apple Intelligence header, iMessage-style bubbles, tool cards & confirmation cards. */
@Composable
fun MunimSheet(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onVoiceRequest: () -> Unit = {},
    pendingText: String? = null,
    onPendingTextConsumed: () -> Unit = {},
    onOpenCapture: (QuickAddIntent) -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: MunimViewModel = viewModel {
        MunimViewModel(
            MunimStore(context),
            ThemeStore(context),
            registry = MunimToolRegistry(
                bills = BillsRepository(
                    signer = HttpSignerBridge(
                        BuildConfig.ATTACHMENTS_SIGNER_URL,
                        BuildConfig.ATTACHMENTS_SIGNER_HOSTS
                            .split(',')
                            .map { it.trim().lowercase() }
                            .filter { it.isNotEmpty() },
                    ),
                ),
            ),
            recognizer = VoiceRecognizer(context.applicationContext),
            audit = MunimAuditRepository(context),
            historyStore = MunimHistoryStore(context),
            localStore = LocalModelStore(context),
            localEngine = LlamaCppLocalEngine(context),
        )
    }
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(pendingText) {
        if (pendingText != null) {
            viewModel.sendWithText(pendingText)
            onPendingTextConsumed()
        }
    }
    val colors = LocalAppColors.current
    val reduceMotion = LocalReduceMotion.current

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var showSessions by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<MunimSessionSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<MunimSessionSummary?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraUri?.let { viewModel.attachFromUri(context, it) }
    }
    val clipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { viewModel.attachFromUri(context, it) }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startListening() else viewModel.onVoicePermissionDenied()
    }

    fun startVoice() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.startListening() else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val sendMode = state.listening.not() && (state.input.isNotBlank() || state.attachments.isNotEmpty())
    val barMode = when {
        state.running -> BarMode.Stop
        state.listening -> BarMode.Stop
        sendMode -> BarMode.Send
        else -> BarMode.Mic
    }
    fun onMainButton() {
        when (barMode) {
            BarMode.Stop -> if (state.running) viewModel.cancel() else viewModel.stopListening()
            BarMode.Send -> {
                val ready = when (state.providerRoute) {
                    MunimChatRoute.LOCAL -> state.localReady
                    MunimChatRoute.EXTERNAL -> state.keyConfigured
                }
                if (state.enabled && ready) viewModel.send() else onOpenSettings()
            }
            BarMode.Mic -> startVoice()
        }
    }

    val connected = state.enabled && when (state.providerRoute) {
        MunimChatRoute.LOCAL -> state.localReady
        MunimChatRoute.EXTERNAL -> state.keyConfigured
    }
    val providerLabel = state.connectedLabel ?: "provider"
    val usingLocal = state.providerRoute == MunimChatRoute.LOCAL

    Column(modifier.fillMaxWidth().fillMaxHeight(0.92f).padding(horizontal = 20.dp, vertical = 18.dp)) {
        // Calm Apple-style sheet header: identity, privacy/route pill, session and close actions.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleIconBadge(
                icon = SparkleIcon,
                tint = if (connected) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = if (connected) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant,
                size = 42.dp,
                iconSize = 21.dp,
                cornerRadius = 13.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "Munim",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AppleStatusPill(
                        text = when {
                            !state.enabled -> "Off"
                            usingLocal && !state.localReady -> "Local · setup needed"
                            usingLocal -> "Local · ${state.localModelName?.take(22) ?: "model"}"
                            !state.keyConfigured -> "Setup needed"
                            else -> "External · ${providerLabel.substringBefore(" · ")}"
                        },
                        color = if (connected) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = if (connected) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    if (state.tokenEstimate > 0) {
                        Text(
                            "${state.tokenEstimate} tok",
                            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            MunimHeaderAction(
                icon = ClockIcon,
                contentDescription = "Conversations",
                onClick = { showSessions = true },
                testTag = "munim_sessions_button",
                badgeCount = state.sessions.size.takeIf { it > 1 },
            )
            MunimHeaderAction(
                icon = PlusIcon,
                contentDescription = "New chat",
                onClick = viewModel::newSession,
                enabled = !state.running && state.awaitingActionId == null,
                testTag = "munim_new_chat_button",
            )
            MunimHeaderAction(
                icon = Icons.Filled.Close,
                contentDescription = "Close Munim",
                onClick = onDismiss,
                testTag = "munim_close_button",
            )
        }
        Spacer(Modifier.height(10.dp))

        if (connected && usingLocal) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accentSoft.copy(alpha = 0.72f))
                    .border(0.75.dp, colors.accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    ShieldIcon,
                    contentDescription = null,
                    tint = colors.accentStrong,
                    modifier = Modifier.size(17.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        "On-device local AI",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Prompts, tool results and attachments stay on this phone with ${state.localModelName ?: "your local model"}. Text-only.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Pressable(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("munim_local_manage_button"),
                ) {
                    Text(
                        "Manage",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        } else if (connected) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.warning.copy(alpha = 0.10f))
                    .border(0.75.dp, colors.warning.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    GlobeIcon,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(17.dp),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        "External provider",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Prompts, tool results and attachments leave this phone to $providerLabel.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Pressable(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("munim_external_manage_button"),
                ) {
                    Text(
                        "Manage",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        } else {
            AppleGroupedCard(contentPadding = 16.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppleIconBadge(
                        icon = ShieldIcon,
                        tint = colors.accentStrong,
                        containerColor = colors.accentSoft,
                        size = 38.dp,
                        iconSize = 19.dp,
                        cornerRadius = 12.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                !state.enabled -> "Munim is off"
                                usingLocal -> "Local model setup needed"
                                else -> "Add a provider key to chat"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            when {
                                !state.enabled -> "Voice, scan and quick capture work without AI."
                                usingLocal -> "Download or choose a GGUF model in Local AI, or switch to an external provider. Quick capture still works offline."
                                else -> "Keys stay in this phone's Keystore. Quick capture still works offline. You can also use Local AI."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                EZButton(
                    when {
                        !state.enabled -> "Set up Munim"
                        usingLocal -> "Open Munim settings"
                        else -> "Add provider key"
                    },
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickCaptureTile(
                        label = "Voice add",
                        icon = MicIcon,
                        onClick = { onOpenCapture(QuickAddIntent.VOICE) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickCaptureTile(
                        label = "Scan",
                        icon = ScanIcon,
                        onClick = { onOpenCapture(QuickAddIntent.SCAN) },
                        modifier = Modifier.weight(1f),
                    )
                    QuickCaptureTile(
                        label = "Add entry",
                        icon = PlusIcon,
                        onClick = { onOpenCapture(QuickAddIntent.NONE) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        val listState = rememberLazyListState()
        val lastTextLength = (state.lines.lastOrNull() as? ChatLine.Assistant)?.text?.length ?: 0
        LaunchedEffect(state.lines.size, lastTextLength) {
            val target = state.lines.lastIndex
            if (target >= 0) {
                val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                if (lastVisibleIndex >= target - 1) {
                    if (reduceMotion) listState.scrollToItem(target) else listState.animateScrollToItem(target)
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.lines.none { it is ChatLine.User || it is ChatLine.Assistant }) {
                item(key = "suggestions") {
                    SuggestionChips(onPick = { viewModel.sendWithText(it) })
                }
            }
            itemsIndexed(state.lines, key = { index, line ->
                when (line) {
                    is ChatLine.ToolCard -> "t-${line.callId}"
                    is ChatLine.ConfirmCard -> "c-${line.action.id}"
                    else -> "line-$index"
                }
            }) { _, line ->
                when (line) {
                    is ChatLine.User -> UserBubble(line)
                    is ChatLine.Assistant -> AssistantBubble(line)
                    is ChatLine.ToolCard -> ToolCardRow(line)
                    is ChatLine.ConfirmCard -> ConfirmActionCard(
                        line = line,
                        onApprove = { viewModel.approve(line.action.id) },
                        onReject = { viewModel.reject(line.action.id) },
                    )
                    is ChatLine.Note -> Text(
                        line.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (state.needsSetup) {
            AppleGroupedCard(contentPadding = 14.dp) {
                Text(
                    if (usingLocal) {
                        "No ready local model or runtime. Open the Local AI tab in Settings to download or choose a model, or switch to an external provider manually."
                    } else {
                        "Munim chat needs a provider key — or use a local model in Settings → Munim → Local AI. Local capture (voice, scan, typing) works without one."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                EZButton(
                    if (usingLocal) "Open Settings → Munim" else "Add key in Settings → Munim",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
            Spacer(Modifier.height(6.dp))
        }
        state.voiceError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
            Spacer(Modifier.height(6.dp))
        }
        state.lastUndo?.let {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    state.undoLabel ?: "Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Pressable(onClick = viewModel::undoLast, enabled = !state.running) {
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(colors.accentSoft)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            "Undo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (state.tokenEstimate > 0) {
            Text(
                if (state.cachedTokens > 0) {
                    "≈ ${state.tokenEstimate} tokens this conversation · ${state.cachedTokens} cached by provider"
                } else {
                    "≈ ${state.tokenEstimate} tokens this conversation"
                },
                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
        }

        state.progressLabel?.takeIf { state.running }?.let { label ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.attachments.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.attachments.forEach { att ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .widthIn(max = 210.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (att.isImage && att.bitmap != null) {
                            Image(
                                bitmap = att.bitmap.asImageBitmap(),
                                contentDescription = att.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Icon(
                                ClipIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                att.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                if (att.estimateTokens > 0) "${att.sizeLabel} · ~${att.estimateTokens} tok" else att.sizeLabel,
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { viewModel.removeAttachment(att.id) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Apple-style capsule message composer + animated mic/send/stop button
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(Capsule())
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), Capsule())
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = state.input,
                    onValueChange = viewModel::onInputChange,
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    singleLine = false,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    cursorBrush = SolidColor(colors.accent),
                    decorationBox = { inner ->
                        Box {
                            if (state.input.isEmpty()) {
                                Text(
                                    "Ask Munim…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
                IconButton(
                    onClick = {
                        clipLauncher.launch(
                            arrayOf(
                                "image/*", "text/plain", "text/csv", "text/markdown", "application/json", "application/pdf",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "application/vnd.ms-excel",
                            ),
                        )
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(ClipIcon, contentDescription = "Attach file or photo", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                }
                IconButton(
                    onClick = {
                        val dir = File(context.cacheDir, "munim_capture").apply { mkdirs() }
                        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
                        cameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(CameraIcon, contentDescription = "Capture photo", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                }
            }
            Pressable(onClick = { onMainButton() }) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (barMode == BarMode.Mic) MaterialTheme.colorScheme.surfaceVariant else colors.accent,
                        )
                        .border(
                            1.dp,
                            if (barMode == BarMode.Mic) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f) else colors.accent,
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = barMode,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                (fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.5f)) togetherWith
                                    (fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.5f))
                            }
                        },
                        label = "munim-bar-button",
                    ) { mode ->
                        val tint = if (mode == BarMode.Mic) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            Color.White
                        }
                        when (mode) {
                            BarMode.Mic -> Icon(MicIcon, contentDescription = "Speak", tint = tint, modifier = Modifier.size(21.dp))
                            BarMode.Stop -> Icon(StopIcon, contentDescription = if (state.running) "Stop" else "Stop listening", tint = tint, modifier = Modifier.size(19.dp))
                            BarMode.Send -> Icon(SendArrowIcon, contentDescription = "Send", tint = tint, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }
    }

    if (state.consentPrompt != null) {
        ExternalConsentDialog(
            prompt = state.consentPrompt!!,
            onAllow = viewModel::acceptExternalConsent,
            onDismiss = viewModel::dismissExternalConsent,
        )
    }

    if (showSessions) {
        Dialog(onDismissRequest = { showSessions = false }) {
            GlassDialog(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Conversations",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Encrypted on this device only",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MunimHeaderAction(
                        icon = Icons.Filled.Close,
                        contentDescription = "Close conversations",
                        onClick = { showSessions = false },
                        testTag = "munim_sessions_close",
                    )
                }
                Spacer(Modifier.height(10.dp))
                EZButton(
                    "New chat",
                    onClick = {
                        showSessions = false
                        viewModel.newSession()
                    },
                    enabled = !state.running && state.awaitingActionId == null,
                    modifier = Modifier.fillMaxWidth().testTag("munim_sessions_new_chat"),
                )
                Spacer(Modifier.height(8.dp))
                if (state.sessions.isEmpty()) {
                    Text(
                        "No saved conversations yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(state.sessions, key = { it.id }) { session ->
                            SessionListRow(
                                session = session,
                                active = session.id == state.activeSessionId,
                                enabled = !state.running && state.awaitingActionId == null,
                                onSelect = {
                                    showSessions = false
                                    viewModel.selectSession(session.id)
                                },
                                onRename = {
                                    showSessions = false
                                    renameTarget = session
                                },
                                onDelete = {
                                    showSessions = false
                                    deleteTarget = session
                                },
                            )
                        }
                    }
                }
                if (state.lines.any { it is ChatLine.User || it is ChatLine.Assistant }) {
                    Spacer(Modifier.height(8.dp))
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    Spacer(Modifier.height(8.dp))
                    AppleDestructiveButton(
                        text = "Clear this chat",
                        onClick = {
                            showSessions = false
                            confirmClear = true
                        },
                        outlined = true,
                        modifier = Modifier.fillMaxWidth().testTag("munim_clear_chat_button"),
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        RenameSessionDialog(
            target = target,
            onDismiss = { renameTarget = null },
            onRename = { title ->
                viewModel.renameSession(target.id, title)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        AppleConfirmModal(
            title = "Delete “${target.title}”?",
            message = "This removes the saved conversation from this device.",
            confirmLabel = "Delete chat",
            destructive = true,
            onConfirm = {
                viewModel.deleteSession(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
            testTag = "munim_delete_session_confirm_modal",
        )
    }

    if (confirmClear) {
        AppleConfirmModal(
            title = "Clear this chat?",
            message = "This conversation will be cleared. Other saved chats stay intact; the audit log is not affected.",
            confirmLabel = "Clear chat",
            destructive = true,
            onConfirm = {
                viewModel.clearConversation()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
            testTag = "munim_clear_confirm_modal",
        )
    }
}

@Composable
private fun MunimHeaderAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
    badgeCount: Int? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    Pressable(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceVariant.copy(alpha = if (enabled) 0.72f else 0.35f))
                    .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp),
                )
            }
            if (badgeCount != null && badgeCount > 1) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionListRow(
    session: MunimSessionSummary,
    active: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (active) colors.accentSoft.copy(alpha = 0.62f) else scheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                0.75.dp,
                if (active) colors.accent.copy(alpha = 0.32f) else scheme.outlineVariant.copy(alpha = 0.45f),
                shape,
            )
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Pressable(onClick = onSelect, enabled = enabled, modifier = Modifier.weight(1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        session.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (session.hasPending) {
                        AppleStatusPill(
                            text = "Needs review",
                            color = colors.warning,
                            backgroundColor = colors.warning.copy(alpha = 0.14f),
                        )
                    }
                    if (active) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(colors.accent))
                    }
                }
                if (session.preview.isNotBlank()) {
                    Text(
                        session.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val sessionMeta = buildString {
                    append("${session.messageCount} ${if (session.messageCount == 1) "message" else "messages"} · ${fmtSessionDate(session.updatedAt)}")
                    if (session.tokenCount > 0) {
                        append(" · ${session.tokenCount} tok")
                        if (session.cachedTokenCount > 0) append(" (${session.cachedTokenCount} cached)")
                    }
                }
                Text(
                    sessionMeta,
                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Pressable(
            onClick = onRename,
            enabled = enabled,
            modifier = Modifier.testTag("munim_session_rename_${session.id}"),
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    EditIcon,
                    contentDescription = "Rename ${session.title}",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Pressable(
            onClick = onDelete,
            enabled = enabled,
            modifier = Modifier.testTag("munim_session_delete_${session.id}"),
        ) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    TrashIcon,
                    contentDescription = "Delete ${session.title}",
                    tint = colors.destructive,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun RenameSessionDialog(
    target: MunimSessionSummary,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var draft by remember(target.id) { mutableStateOf(target.title) }
    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                "Rename conversation",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            EZField(
                label = "Chat name",
                value = draft,
                onValueChange = { draft = it.take(48) },
                singleLine = true,
            )
            Spacer(Modifier.height(10.dp))
            EZButton(
                "Save name",
                onClick = { onRename(draft) },
                enabled = draft.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("munim_session_rename_save"),
            )
            Spacer(Modifier.height(6.dp))
            AppleSecondaryButton("Cancel", onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ExternalConsentDialog(
    prompt: ExternalConsentPrompt,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleIconBadge(
                    icon = GlobeIcon,
                    tint = colors.warning,
                    containerColor = colors.warning.copy(alpha = 0.14f),
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Send to external provider?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                    Text(
                        prompt.providerLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.warning,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "${prompt.origin} · ${prompt.model}",
                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Munim keeps chat history on this phone. If you continue, this request leaves your device and may include:",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            ConsentFact("Your message and attachments")
            ConsentFact("Existing conversation history and tool results")
            ConsentFact("Financial details used to answer (names, balances, transactions)")
            ConsentFact("Provider-side caching/retention follows that provider's policy")
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    ShieldIcon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    "Never share passwords or API keys. Revoke this consent anytime in Settings → Munim.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            EZButton(
                "Allow external provider",
                onClick = onAllow,
                modifier = Modifier.fillMaxWidth().testTag("munim_consent_allow"),
            )
            Spacer(Modifier.height(6.dp))
            AppleSecondaryButton(
                "Not now",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().testTag("munim_consent_deny"),
            )
        }
    }
}

@Composable
private fun ConsentFact(text: String) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(colors.warning))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun fmtSessionDate(ts: Long): String =
    if (ts <= 0L) "—" else SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ts))

private enum class BarMode { Mic, Stop, Send }

@Composable
private fun QuickCaptureTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Pressable(onClick = onClick, modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(18.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Empty-chat starter prompts in an Apple grouped list; tapping sends immediately. */
@Composable
private fun SuggestionChips(onPick: (String) -> Unit) {
    val colors = LocalAppColors.current
    val items = listOf(
        "This month's summary" to "Give me this month's summary",
        "Who owes me money?" to "Who owes me money?",
        "Show my account balances" to "Show my account balances",
        "How are my budgets doing?" to "How are my budgets doing?",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppleSectionHeader(title = "Try asking")
        AppleGroupedList {
            items.forEachIndexed { index, (label, prompt) ->
                if (index > 0) AppleHairlineDivider(startInset = 58.dp)
                AppleListRow(
                    title = label,
                    leading = {
                        AppleIconBadge(
                            icon = SparkleIcon,
                            tint = colors.accentStrong,
                            containerColor = colors.accentSoft,
                            size = 32.dp,
                            iconSize = 16.dp,
                            cornerRadius = 9.dp,
                        )
                    },
                    showChevron = true,
                    onClick = { onPick(prompt) },
                )
            }
        }
    }
}

@Composable
private fun ConfirmActionCard(
    line: ChatLine.ConfirmCard,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = LocalAppColors.current
    val destructive = line.action.destructive
    val accent = if (destructive) colors.destructive else colors.accentStrong
    AppleGroupedCard(
        contentPadding = 16.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleIconBadge(
                icon = if (destructive) TrashIcon else SparkleIcon,
                tint = accent,
                containerColor = accent.copy(alpha = 0.12f),
                size = 36.dp,
                iconSize = 18.dp,
                cornerRadius = 10.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    line.action.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                AppleStatusPill(
                    text = line.state.replaceFirstChar { it.uppercase() },
                    color = accent,
                    backgroundColor = accent.copy(alpha = 0.12f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(Modifier.height(10.dp))
        if (line.action.fields.isNotEmpty()) {
            line.action.fields.forEach { field ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        field.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(96.dp),
                    )
                    Text(
                        buildString {
                            field.before?.let { append(it); append(" → ") }
                            append(field.value)
                        },
                        style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            line.action.diffLines.forEach { diff ->
                Text(
                    diff,
                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (line.state == "pending") {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton(
                    text = "Approve",
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                )
                if (destructive) {
                    AppleDestructiveButton(
                        text = "Reject",
                        onClick = onReject,
                        outlined = true,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    AppleSecondaryButton(
                        text = "Reject",
                        onClick = onReject,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Expandable tool chip: collapsed status line, tap for args + result. */
@Composable
private fun ToolCardRow(line: ChatLine.ToolCard) {
    var expanded by remember(line.callId) { mutableStateOf(false) }
    val hasDetails = line.summary.isNotBlank() || line.resultPreview.isNotBlank()
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = hasDetails) { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${line.name} · ${line.status}",
                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (hasDetails) {
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = if (expanded) "Hide details" else "Show details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (expanded && hasDetails) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
                if (line.summary.isNotBlank()) {
                    Text(
                        "Args: ${line.summary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (line.resultPreview.isNotBlank()) {
                    if (line.summary.isNotBlank()) Spacer(Modifier.height(4.dp))
                    Text(
                        "Result: ${line.resultPreview}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun fmtTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))

@Composable
private fun MetaLine(text: String, isUser: Boolean) {
    Box(Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun UserBubble(line: ChatLine.User) {
    val colors = LocalAppColors.current
    val bubbleShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .widthIn(max = 296.dp)
                .fillMaxWidth(0.84f)
                .clip(bubbleShape)
                .background(colors.accentSoft)
                .border(0.75.dp, colors.accent.copy(alpha = 0.28f), bubbleShape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column {
                if (line.attachments.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        line.attachments.forEach { att ->
                            if (att.isImage && att.bitmap != null) {
                                Image(
                                    bitmap = att.bitmap.asImageBitmap(),
                                    contentDescription = att.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(width = 96.dp, height = 72.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                Row(
                                    Modifier
                                        .clip(Capsule())
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(ClipIcon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        att.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (line.text.isNotBlank()) {
                    Text(
                        line.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        MetaLine(fmtTime(line.ts), isUser = true)
    }
}

@Composable
private fun AssistantBubble(line: ChatLine.Assistant) {
    val bubbleShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
        Box(
            Modifier
                .widthIn(max = 336.dp)
                .fillMaxWidth(0.94f)
                .clip(bubbleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), bubbleShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            RichBody(line.text)
        }
        val meta = buildString {
            append(fmtTime(line.ts))
            val usage = line.usage
            if (usage != null) {
                append(" · ${usage.resolvedTotal() ?: "–"} tok · in ${usage.inputTokens ?: "–"} · out ${usage.outputTokens ?: "–"}")
                val cached = usage.effectiveCachedInputTokens()
                if (cached > 0) append(" · cached $cached")
            } else {
                append(" · ~${maxOf(1, line.text.length / 4)} tok")
            }
            (line.provenance ?: line.model?.let { "External · $it" })?.let { append(" · $it") }
        }
        MetaLine(meta, isUser = false)
    }
}

@Composable
private fun RichBody(text: String) {
    val codeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        parseRichText(text).forEach { block ->
            when (block) {
                is RichBlock.Paragraph -> Text(
                    inlineAnnotated(block.text, codeBg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is RichBlock.Heading -> Text(
                    inlineAnnotated(block.text, codeBg),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                is RichBlock.Bullets -> Column {
                    block.items.forEach { item ->
                        Row {
                            Text("•  ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(inlineAnnotated(item, codeBg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is RichBlock.Ordered -> Column {
                    block.items.forEachIndexed { index, item ->
                        Row {
                            Text("${index + 1}.  ", style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), color = MaterialTheme.colorScheme.onSurface)
                            Text(inlineAnnotated(item, codeBg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        }
                    }
                }
                is RichBlock.Quote -> Text(
                    inlineAnnotated(block.text, codeBg),
                    style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
                is RichBlock.Code -> Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .horizontalScroll(rememberScrollState())
                        .padding(10.dp),
                ) {
                    Text(
                        block.text,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                is RichBlock.Table -> Column(Modifier.fillMaxWidth()) {
                    val cols = block.headers.size.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth()) {
                        block.headers.forEach { header ->
                            Text(
                                inlineAnnotated(header, codeBg),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f).padding(horizontal = 5.dp, vertical = 3.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    block.rows.forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            (0 until cols).forEach { index ->
                                Text(
                                    inlineAnnotated(row.getOrElse(index) { "" }, codeBg),
                                    style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(horizontal = 5.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Inline `**bold**` and `` `code` `` over an AnnotatedString (native text — no markup injection). */
private fun inlineAnnotated(text: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    val regex = Regex("""\*\*(.+?)\*\*|`([^`]+)`""")
    var last = 0
    regex.findAll(text).forEach { match ->
        if (match.range.first > last) append(text.substring(last, match.range.first))
        val bold = match.groupValues[1]
        val code = match.groupValues[2]
        if (code.isNotEmpty()) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(code) }
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
        }
        last = match.range.last + 1
    }
    if (last < text.length) append(text.substring(last))
}
