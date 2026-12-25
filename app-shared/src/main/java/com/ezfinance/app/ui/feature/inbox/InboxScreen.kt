package com.ezfinance.app.ui.feature.inbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ezfinance.app.data.capture.BackfillRunState
import com.ezfinance.app.data.capture.classifySender
import com.ezfinance.app.data.capture.confidencePctForTier
import com.ezfinance.app.data.model.UnrecognizedSmsRow
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.requiresLast4ForWalletType
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSegmentedSelector
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.feature.shared.CrossSettlementSheet
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

fun hasSmsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

fun sourceLabel(source: String): String = when (source) {
    "sms_backfill" -> "SMS scan"
    "sms_live" -> "SMS live"
    "notification" -> "Notification"
    "sms_diagnostic" -> "Diagnostics"
    else -> source
}

/** Inbox (AutoCapture): confirm-each staging with ranked Save-as routing, Approved archive, Ignored restore & Diagnostics. */
@Composable
fun InboxScreen(
    viewModel: InboxViewModel = androidx.lifecycle.viewmodel.compose.viewModel { InboxViewModel() },
    modifier: Modifier = Modifier,
    onSaveAsBill: (CapturedItem) -> Unit = {},
    onOpenCaptureScan: () -> Unit = {},
    onOpenSmsScan: () -> Unit = {},
    onOpenReview: () -> Unit = {},
    onOpenAutoCaptureSetup: () -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val formatPrefs = LocalFormatPreferences.current
    val defaultCurrency = formatPrefs.defaultCurrency
    val masked = formatPrefs.masked
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)
    LaunchedEffect(Unit) { viewModel.load(context, defaultCurrency) }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SelectorTrack(
            options = inboxTabs,
            selected = state.tab,
            onSelect = viewModel::selectTab,
            label = { inboxTabLabel(it) },
            badgeFor = { tab ->
                when (tab) {
                    "review", "detected" -> state.detectedCount.takeIf { it > 0 }
                    "unrecognized" -> state.unrecognized.size.takeIf { it > 0 }
                    else -> null
                }
            },
            modifier = Modifier.testTag("inbox_tabs_track"),
        )
        state.message?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }

        when {
            state.isLoading -> EZSkeleton(rows = 4)
            state.tab == "unrecognized" -> DiagnosticsList(
                rows = state.unrecognized,
                listState = listState,
                onAddManually = { row -> viewModel.openSaveAsFromDiagnostic(row, context) },
            )
            state.tab == "review" || state.tab == "detected" -> LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                item {
                    AppleHeroCard(accentColor = LocalAppColors.current.accent) {
                        Text(
                            if (state.detectedCount > 0) "${fmtCount(state.detectedCount)} payment(s) waiting" else "Nothing waiting",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (state.detectedCount > 0) {
                                "Review one by one — details are pre-filled and every save is confirmed."
                            } else {
                                "New live captures and scanned SMS payments will appear here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        EZButton(
                            "Review ${fmtCount(state.detectedCount)} payment(s)",
                            onClick = onOpenReview,
                            enabled = state.detectedCount > 0 && !state.isBusy,
                            modifier = Modifier.testTag("inbox_review_cta"),
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppleSecondaryButton(
                            "Scan SMS inbox",
                            onClick = onOpenSmsScan,
                            modifier = Modifier.weight(1f).testTag("inbox_scan_sms_button"),
                        )
                        AppleSecondaryButton(
                            "Scan receipt",
                            onClick = onOpenCaptureScan,
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).testTag("inbox_scan_receipt_button"),
                        )
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "AutoCapture setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onOpenAutoCaptureSetup) { Text("Open settings") }
                    }
                }
                if (state.backfill != null && state.backfill!!.status != "idle" && state.backfill!!.updatedAtMs != state.dismissedBackfillAt) {
                    item {
                        BackfillBanner(
                            state = state,
                            onView = onOpenSmsScan,
                            onResume = { viewModel.resumeBackfill(context) },
                            onDismiss = viewModel::dismissBackfillBanner,
                        )
                    }
                }
                if (state.notifications.isNotEmpty()) {
                    item {
                        Text(
                            "Alerts",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.notifications.any { it.readAt == null }) {
                        item {
                            TextButton(onClick = viewModel::markAllNotificationsRead) { Text("Mark all read") }
                        }
                    }
                    items(state.notifications, key = { "notif-${it.id}" }) { notif ->
                        Pressable(
                            onClick = { if (notif.readAt == null) viewModel.markNotificationRead(notif.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            EZCard {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            notif.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (notif.readAt == null) FontWeight.SemiBold else FontWeight.Normal,
                                        )
                                        notif.body?.takeIf { it.isNotBlank() }?.let { body ->
                                            Text(
                                                if (masked) "Message hidden while Privacy Mode is on." else body,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            "${notif.kind.replace('_', ' ')} · ${notif.createdAt.take(10)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (notif.readAt == null) {
                                        Box(
                                            Modifier
                                                .size(9.dp)
                                                .clip(Capsule())
                                                .background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
            state.items.isEmpty() -> Text(
                when (state.tab) {
                    "added" -> "No approved captures yet. Saved transactions retain their offline SMS here."
                    "dismissed" -> "No ignored items yet. Ignored captures stay here if you want to review them again."
                    else -> "No diagnostic misses."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 96.dp),
            ) {
                items(state.items, key = { it.row.id }) { item ->
                    when (state.tab) {
                        "added" -> ApprovedCard(
                            item = item,
                            accounts = state.accounts,
                            onClick = { viewModel.openApprovedDetail(item) },
                        )
                        "dismissed" -> IgnoredCard(
                            item = item,
                            isBusy = state.isBusy,
                            onReviewAgain = { viewModel.restoreIgnored(item, context) },
                        )
                        else -> Unit
                    }
                }
            }
        }
    }

    state.saveAsDraft?.let { draft ->
        SaveAsBookingSheet(draft = draft, state = state, viewModel = viewModel)
    }

    state.approvedDetailItem?.let { approved ->
        ApprovedDetailSheet(
            item = approved,
            accounts = state.accounts,
            onClose = viewModel::closeApprovedDetail,
            onOpenLinkedModule = onOpenRoute,
        )
    }
}

@Composable
private fun ApprovedCard(
    item: CapturedItem,
    accounts: List<com.ezfinance.app.data.repository.Account>,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val f = item.fields
    val isCredit = f.direction == "credit"
    val linkedLabel = when (f.linkedEntityType) {
        "ledger" -> if (isCredit) "Borrowed" else "Lent"
        "transfer" -> "Transfer"
        "subscription" -> "Subscription"
        "split" -> "Split"
        "group" -> "Group Expense"
        else -> if (isCredit) "Income" else "Expense"
    }
    val wallet = f.suggestedAccountId?.let { id -> accounts.firstOrNull { it.id == id } }

    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("approved_item_${item.row.id}")) {
        EZCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        f.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "${fmtDateTime(item.row.capturedAt)} · ${item.row.sender}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    f.amount?.let { amt -> (if (isCredit) "+" else "-") + money(f.currency, amt) } ?: "Amount unset",
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    color = if (isCredit) colors.success else colors.destructive,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppleStatusPill(
                    text = linkedLabel,
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
                wallet?.let { w -> Chip(listOfNotNull(w.name, w.last4?.let { "··$it" }).joinToString(" ")) }
                f.categoryHint?.let { Chip(it) }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Tap to inspect linked record & offline SMS",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accentStrong,
            )
        }
    }
}

@Composable
private fun IgnoredCard(
    item: CapturedItem,
    isBusy: Boolean,
    onReviewAgain: () -> Unit,
) {
    val f = item.fields
    val isCredit = f.direction == "credit"
    val masked = LocalFormatPreferences.current.masked
    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    f.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${fmtDateTime(item.row.capturedAt)} · ${sourceLabel(item.row.source)} · ${item.row.sender}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            f.amount?.let { amt ->
                Text(
                    (if (isCredit) "+" else "-") + money(f.currency, amt),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item.row.rawBody?.takeIf { it.isNotBlank() }?.let { raw ->
            Spacer(Modifier.height(6.dp))
            Text(
                if (masked) "Message hidden while Privacy Mode is on." else raw,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
            )
        }
        Spacer(Modifier.height(8.dp))
        AppleSecondaryButton(
            text = "Review again",
            onClick = onReviewAgain,
            enabled = !isBusy,
            modifier = Modifier.testTag("ignored_review_again_${item.row.id}"),
        )
    }
}

@Composable
private fun DiagnosticsList(
    rows: List<UnrecognizedSmsRow>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onAddManually: (UnrecognizedSmsRow) -> Unit,
) {
    val colors = LocalAppColors.current
    val masked = LocalFormatPreferences.current.masked
    if (rows.isEmpty()) {
        Text(
            "No unrecognized payment messages recorded yet. OTPs and random promos are automatically excluded.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(rows, key = { it.id.ifBlank { "${it.sender}_${it.receivedAt}" } }) { row ->
            EZCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        row.sender.ifBlank { "Unknown sender" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val reasonLabel = when (row.reason) {
                        "header_mismatch_unparsed" -> "Header mismatch"
                        "not_a_payment" -> "Unparsed payment"
                        else -> row.reason?.replace('_', ' ') ?: "Diagnostic"
                    }
                    AppleStatusPill(
                        text = reasonLabel,
                        color = colors.warning,
                        backgroundColor = colors.warning.copy(alpha = 0.14f),
                    )
                }
                Text(
                    fmtDateTime(row.receivedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (masked) "Message hidden while Privacy Mode is on." else row.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(
                    text = "Add manually",
                    onClick = { onAddManually(row) },
                    modifier = Modifier.testTag("diagnostic_add_manually_${row.id}"),
                )
            }
        }
    }
}

@Composable
private fun DetectedCard(
    item: CapturedItem,
    state: InboxUiState,
    viewModel: InboxViewModel,
    onSaveAsBill: () -> Unit = {},
    onMatchDebt: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val masked = LocalFormatPreferences.current.masked
    val fields = item.fields
    val isCredit = fields.direction == "credit"
    val editing = state.editingId == item.row.id
    val ranked = remember(item, state.accounts, state.groups) { viewModel.rankedTargetsFor(item) }
    val topScore = ranked.first()
    val resolvedAccount = viewModel.inferAccountId(item)?.let { aid -> state.accounts.firstOrNull { it.id == aid } }
    var showRaw by remember(item.row.id, masked) {
        mutableStateOf(!masked && confidencePctForTier(item.row.confidence) < 75)
    }
    var menuOpen by remember(item.row.id) { mutableStateOf(false) }

    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val thumb = item.fields.thumbPath?.let { path ->
                remember(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
            }
            if (thumb != null) {
                Image(
                    thumb.asImageBitmap(),
                    contentDescription = "Scanned image",
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(8.dp))
            }
            Checkbox(
                checked = item.row.id in state.selectedIds,
                onCheckedChange = { viewModel.toggleSelected(item.row.id) },
            )
            Column(Modifier.weight(1f)) {
                Text(
                    fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "${fmtDateTime(item.row.capturedAt)} · ${sourceLabel(item.row.source)} · ${item.row.sender}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                fields.amount?.let { amount -> (if (isCredit) "+" else "-") + money(fields.currency, amount) }
                    ?: "Amount missing",
                style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                color = if (fields.amount == null) {
                    MaterialTheme.colorScheme.error
                } else if (isCredit) {
                    colors.success
                } else {
                    colors.destructive
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            ConfidenceDots(confidencePctForTier(item.row.confidence))
            resolvedAccount?.let { acct ->
                AppleStatusPill(
                    text = listOfNotNull(acct.name, acct.last4?.let { "··$it" }).joinToString(" "),
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
            } ?: fields.accountLast4?.let { l4 ->
                Chip("Unlinked ··$l4")
            }
            fields.categoryHint?.let { Chip(it) }
            if (fields.headerStatus == "header_mismatch") {
                AppleStatusPill(
                    text = "Header mismatch",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
            if (item.row.possibleDuplicate) Chip("Possible duplicate")
            if (item.possibleTransfer) Chip("Own transfer")
        }
        if (fields.missing.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                fields.missing.take(4).forEach { key -> MissingChip(missingLabel(key)) }
            }
        }
        if (item.row.rawBody != null) {
            if (masked) {
                Text(
                    "Source message hidden while Privacy Mode is on.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showRaw = !showRaw }) {
                        Text(if (showRaw) "Hide SMS" else "View SMS")
                    }
                }
                if (showRaw) {
                    Text(
                        item.row.rawBody,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        if (editing) {
            var showDirectionPicker by remember(item.row.id) { mutableStateOf(state.editDirection.isBlank()) }
            if (showDirectionPicker) {
                EZSegmentedSelector(
                    options = listOf("debit" to "Expense", "credit" to "Income"),
                    selected = listOf("debit" to "Expense", "credit" to "Income")
                        .firstOrNull { it.first == state.editDirection } ?: ("debit" to "Expense"),
                    onSelect = {
                        viewModel.onEditDirection(it.first)
                        showDirectionPicker = false
                    },
                    label = { it.second },
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.editDirection == "credit") "Income" else "Expense",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { showDirectionPicker = true }) { Text("Change") }
                }
            }
            EZField("Amount", state.editAmount, viewModel::onEditAmount)
            EZField("Date (YYYY-MM-DD)", state.editDate, viewModel::onEditDate)
            EZField("Category", state.editCategory, viewModel::onEditCategory)
            if (item.fields.suggestedContactId != null) {
                Text("Looks like a contact payment — save as Ledger entry?", style = MaterialTheme.typography.labelMedium)
                EZSegmentedSelector(
                    options = listOf("transaction" to "Transaction", "ledger" to "Ledger entry"),
                    selected = listOf("transaction" to "Transaction", "ledger" to "Ledger entry")
                        .firstOrNull { (it.first == "ledger") == state.editAsLedger } ?: ("transaction" to "Transaction"),
                    onSelect = { viewModel.onEditAsLedger(it.first == "ledger") },
                    label = { it.second },
                )
            }
            if (state.accounts.isNotEmpty()) {
                EZPillRow(
                    options = state.accounts.filter { it.isActive },
                    selected = state.accounts.firstOrNull { it.id == state.editAccountId },
                    onSelect = { viewModel.onEditAccount(it.id) },
                    label = { a -> listOfNotNull(a.name, a.last4?.let { "··$it" }).joinToString(" ") },
                )
            }
            if (state.editAccountId == null && item.fields.suggestedAccountId == null) {
                TextButton(onClick = viewModel::onToggleCreateAccount, enabled = !state.isBusy) {
                    Text("Create wallet for this message")
                }
                if (state.showCreateAccount) {
                    EZField("Wallet name", state.createName, viewModel::onCreateName)
                    EZPillRow(
                        options = listOf("savings", "checking", "cash", "credit", "investment"),
                        selected = state.createType,
                        onSelect = viewModel::onCreateType,
                        label = { it.replaceFirstChar { c -> c.uppercaseChar() } },
                    )
                    if (requiresLast4ForWalletType(state.createType)) {
                        EZField("Last 4 digits (required)", state.createLast4, viewModel::onCreateLast4)
                    }
                    EZField("Opening balance", state.createOpening, viewModel::onCreateOpening)
                    EZButton(
                        "Create & link",
                        onClick = { viewModel.createAccountForItem(item) },
                        enabled = !state.isBusy,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EZButton(
                    if (state.editAsLedger && item.fields.suggestedContactId != null) "Save ledger entry" else "Save transaction",
                    onClick = { viewModel.addOne(item, context) },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = viewModel::cancelEdit, enabled = !state.isBusy) { Text("Cancel") }
            }
        } else {
            val missingCritical = fields.amount == null || fields.direction.isBlank()
            val primaryLabel = if (missingCritical) {
                "Add manually"
            } else {
                "Save as ${topScore.target.label}"
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EZButton(
                            text = primaryLabel,
                            onClick = { viewModel.approveWithTarget(item, topScore.target, context) },
                            enabled = !state.isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_as_primary_${item.row.id}"),
                        )
                        IconButton(
                            onClick = { menuOpen = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.testTag("save_as_dropdown_${item.row.id}"),
                        ) {
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose save target")
                        }
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        ranked.forEach { score ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("${score.target.label} (${score.confidencePct}%)")
                                        if (!score.isReadyForOneTap) {
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "Details",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    menuOpen = false
                                    viewModel.openSaveAsSheet(item, score.target)
                                },
                                modifier = Modifier.testTag("save_as_option_${score.target.wireKey}"),
                            )
                        }
                    }
                }
                TextButton(onClick = { viewModel.startEdit(item) }, enabled = !state.isBusy) { Text("Edit") }
                TextButton(
                    onClick = { viewModel.dismiss(item, context) },
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("ignore_button_${item.row.id}"),
                ) { Text("Ignore") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onMatchDebt,
                    enabled = !state.isBusy,
                    modifier = Modifier.testTag("inbox_match_debt_button"),
                ) {
                    Text(if (item.fields.suggestedContactId != null) "Match Debt (Suggested)" else "Match Debt")
                }
                if (item.row.source == "scan") {
                    TextButton(onClick = onSaveAsBill, enabled = !state.isBusy) { Text("Save as bill") }
                    TextButton(
                        onClick = { viewModel.enhanceWithMunim(context, item) },
                        enabled = !state.isBusy && state.enhancingId == null,
                    ) {
                        Text(if (state.enhancingId == item.row.id) "Enhancing…" else "Enhance with Munim")
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(2.dp))
}

@Composable
private fun Chip(text: String) {
    Box(
        Modifier
            .clip(Capsule())
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, Capsule())
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun ConfidenceDots(pct: Int) {
    val filled = when {
        pct >= 90 -> 3
        pct >= 75 -> 2
        else -> 1
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { i ->
            Box(
                Modifier
                    .size(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (i < filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text("$pct%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MissingChip(label: String) {
    Box(
        Modifier
            .clip(Capsule())
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f), Capsule())
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text("$label?", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 1)
    }
}

private fun missingLabel(key: String): String = when (key) {
    "accountId" -> "Wallet"
    "direction" -> "Direction"
    "amount" -> "Amount"
    "contactId" -> "Contact"
    "groupId" -> "Group"
    "goalId" -> "Goal"
    "fromAccountId" -> "From wallet"
    "toAccountId" -> "To wallet"
    "splitPeople" -> "Split with"
    else -> key.replaceFirstChar { it.uppercase() }
}

private fun deckReady(item: CapturedItem, state: InboxUiState): Boolean {
    val f = item.fields
    if (f.amount == null || f.direction.isBlank()) return false
    if (f.suggestedContactId != null) return false
    val accountKnown = f.suggestedAccountId != null ||
        (f.accountLast4 != null && state.accounts.any {
            it.last4 == f.accountLast4 && it.currency.equals(f.currency, ignoreCase = true)
        })
    if (!accountKnown) return false
    return f.missing.none { it != "accountId" }
}

private fun deckMissingHint(item: CapturedItem, state: InboxUiState): String {
    val f = item.fields
    val reasons = buildList {
        if (f.amount == null) add("Amount")
        if (f.direction.isBlank()) add("Direction")
        val accountKnown = f.suggestedAccountId != null ||
            (f.accountLast4 != null && state.accounts.any {
                it.last4 == f.accountLast4 && it.currency.equals(f.currency, ignoreCase = true)
            })
        if (!accountKnown) add("Wallet")
        if (f.suggestedContactId != null) add("Confirm Transaction or Ledger")
        f.missing.filter { it !in setOf("amount", "direction", "accountId") }.forEach { add(missingLabel(it)) }
    }.distinct()
    return if (reasons.isEmpty()) "Fill the missing fields before saving." else "Needs: ${reasons.joinToString(", ")}"
}

@Composable
private fun InboxReviewDeck(
    items: List<CapturedItem>,
    state: InboxUiState,
    viewModel: InboxViewModel,
    onClose: () -> Unit,
    onSaveAsBill: (CapturedItem) -> Unit,
    onMatchDebt: (CapturedItem) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dragX = remember { Animatable(0f) }
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    var queueIds by remember { mutableStateOf(items.map { it.row.id }) }
    var deferredIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val totalCount = remember { items.size.coerceAtLeast(1) }
    var isSaving by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<String?>(null) }

    val currentId = queueIds.firstOrNull()
    val current = currentId?.let { id ->
        state.items.firstOrNull { it.row.id == id } ?: items.firstOrNull { it.row.id == id }
    }
    val reviewed = (totalCount - queueIds.size).coerceAtLeast(0)

    LaunchedEffect(currentId, state.items) {
        if (currentId != null && !isSaving && state.items.none { it.row.id == currentId }) {
            queueIds = queueIds.drop(1)
            hint = null
        }
    }

    fun advance(saved: Boolean) {
        val item = current ?: return
        if (isSaving) return
        if (!saved) {
            deferredIds = deferredIds + item.row.id
            queueIds = queueIds.drop(1)
            hint = null
            scope.launch { dragX.snapTo(0f) }
            return
        }
        isSaving = true
        hint = null
        viewModel.quickAdd(item, context) { ok ->
            isSaving = false
            if (ok) {
                queueIds = queueIds.drop(1)
                hint = null
            } else {
                hint = viewModel.uiState.value.error ?: deckMissingHint(item, viewModel.uiState.value)
            }
            scope.launch { dragX.snapTo(0f) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        EZCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (current == null) "Review complete" else "Review ${reviewed + 1} of $totalCount",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClose) { Text("Close") }
                }
                if (current == null) {
                    Text(
                        if (deferredIds.isEmpty()) "All selected captures reviewed."
                        else "${deferredIds.size} left for later - they stay in your inbox.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        if (deckReady(current, state)) "Swipe right to save · left for later"
                        else "Fill the fields below first · swipe left for later",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .pointerInput(current.row.id, isSaving) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (isSaving) return@detectHorizontalDragGestures
                                        val x = dragX.value
                                        when {
                                            x > threshold && deckReady(current, state) -> advance(saved = true)
                                            x < -threshold -> advance(saved = false)
                                            x > threshold -> {
                                                hint = deckMissingHint(current, state)
                                                scope.launch { dragX.animateTo(0f, spring()) }
                                            }
                                            else -> scope.launch { dragX.animateTo(0f, spring()) }
                                        }
                                    },
                                    onHorizontalDrag = { change, amount ->
                                        if (isSaving) return@detectHorizontalDragGestures
                                        change.consume()
                                        scope.launch { dragX.snapTo(dragX.value + amount) }
                                    },
                                )
                            },
                    ) {
                        Box(Modifier.offset { IntOffset(dragX.value.roundToInt(), 0) }) {
                            DetectedCard(
                                item = current,
                                state = state,
                                viewModel = viewModel,
                                onSaveAsBill = { onSaveAsBill(current) },
                                onMatchDebt = { onMatchDebt(current) },
                            )
                        }
                    }
                    hint?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
