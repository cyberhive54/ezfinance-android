package com.ezfinance.app.ui.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ezfinance.app.data.capture.CaptureSaveTarget
import com.ezfinance.app.data.capture.confidencePctForTier
import com.ezfinance.app.data.repository.requiresLast4ForWalletType
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.kyant.shapes.Capsule

@Composable
fun CaptureReviewScreen(
    startItemId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CaptureReviewViewModel = viewModel { CaptureReviewViewModel() },
) {
    val state by viewModel.uiState.collectAsState()
    val defaultCurrency = LocalFormatPreferences.current.defaultCurrency
    LaunchedEffect(Unit) { viewModel.start(defaultCurrency, startItemId) }

    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("capture_review_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Review payment",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                if (!state.loading && !state.finished && state.items.isNotEmpty()) {
                    Text(
                        "${state.index + 1} of ${state.items.size} · grouped by date",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (!state.loading && !state.finished && state.items.isNotEmpty()) {
                TextButton(onClick = viewModel::toggleSort) {
                    Text(if (state.sortNewestFirst) "Newest first" else "Oldest first")
                }
            }
        }

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accent)
            }
            state.finished || state.items.isEmpty() -> ReviewSummary(
                state = state,
                onDone = onBack,
                onReviewSkipped = viewModel::reviewSkipped,
                modifier = Modifier.weight(1f),
            )
            else -> {
                val item = state.currentItem
                val missing = reviewMissingFields(state)
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (item != null) {
                        Text(
                            prettyReviewDate(item.row.capturedAt.take(10)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                        )
                        ReviewItemCard(state = state)
                        ReviewSaveTargetSection(state = state, onSelect = viewModel::selectTarget)
                        ReviewFieldsSection(state = state, missing = missing, viewModel = viewModel)
                        state.error?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.labelMedium) }
                        state.message?.let { Text(it, color = colors.accentStrong, style = MaterialTheme.typography.labelMedium) }
                        Spacer(Modifier.height(4.dp))
                    }
                }
                ReviewBottomBar(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ReviewItemCard(state: ReviewUiState) {
    val item = state.currentItem ?: return
    val f = item.fields
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val isCredit = f.direction == "credit"
    val masked = LocalFormatPreferences.current.masked
    var showRaw by remember(item.row.id, masked) { mutableStateOf(false) }
    AppleHeroCard(accentColor = if (isCredit) colors.success else colors.accent) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            AppleStatusPill(
                text = when {
                    f.headerStatus == "header_mismatch" -> "Check sender"
                    f.headerStatus == "allowed_app" -> "App"
                    f.headerStatus == "scan" -> "Receipt"
                    else -> "Bank SMS"
                },
                color = if (f.headerStatus == "header_mismatch") colors.warning else colors.accentStrong,
                backgroundColor = if (f.headerStatus == "header_mismatch") colors.warning.copy(alpha = 0.14f) else colors.accentSoft,
            )
            Text(fmtDateTime(item.row.capturedAt), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Text(f.merchant?.takeIf { it.isNotBlank() } ?: "Payment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        f.amount?.let { amt ->
            Text(
                (if (isCredit) "+" else "-") + money(f.currency, amt),
                style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                color = if (isCredit) colors.success else scheme.onSurface,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            listOfNotNull(
                f.dateStr ?: item.row.capturedAt.take(10),
                f.accountLast4?.let { "··$it" },
                f.categoryHint,
                f.ref?.let { "Ref $it" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Confidence ${confidencePctForTier(item.row.confidence)}%", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            if (f.suggestedKind == "split" || f.suggestedKind == "group") {
                AppleStatusPill(
                    text = "Rule matched",
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
            }
            item.row.possibleDuplicate.takeIf { it }?.let {
                AppleStatusPill(
                    text = "Possible duplicate",
                    color = colors.warning,
                    backgroundColor = colors.warning.copy(alpha = 0.14f),
                )
            }
        }
        val sources = (f.sources.ifEmpty { listOf(item.row.source) }).joinToString(" + ") { reviewSourceLabel(it) }
        Text("Seen in: $sources", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        item.row.rawBody?.takeIf { it.isNotBlank() }?.let { raw ->
            if (masked) {
                Text(
                    "Source message hidden while Privacy Mode is on.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            } else {
                TextButton(onClick = { showRaw = !showRaw }) {
                    Text(if (showRaw) "Hide source message" else "View source message")
                }
                if (showRaw) {
                    Text(raw, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewSaveTargetSection(
    state: ReviewUiState,
    onSelect: (CaptureSaveTarget) -> Unit,
) {
    val colors = LocalAppColors.current
    AppleSectionHeader(title = "Save as")
    EZCard {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CaptureReviewViewModel.REVIEW_TARGETS.forEach { target ->
                val selected = state.target == target
                Pressable(
                    onClick = { onSelect(target) },
                    enabled = !state.isCurrentCompleted && !state.busy,
                    modifier = Modifier.testTag("review_target_${target.wireKey}"),
                ) {
                    Box(
                        Modifier
                            .clip(Capsule())
                            .background(if (selected) colors.accentSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            target.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.accentStrong else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewFieldsSection(
    state: ReviewUiState,
    missing: Set<String>,
    viewModel: CaptureReviewViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val activeAccounts = state.accounts.filter { it.isActive }
    val categoryOptions = (listOf("Uncategorised") + state.categories.map { it.name }).distinct()

    if (state.isCurrentCompleted) {
        EZCard {
            Text(
                state.currentCompletedLabel ?: "Done",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.success,
            )
            Text(
                "Use Next to continue through the queue.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        return
    }

    // Inline fixes for fields needed by the selected target. Wallet stays visible so a
    // pre-filled account can always be changed without hunting through Edit.
    if (activeAccounts.isNotEmpty() || "accountId" in missing) {
        ReviewWalletPicker(state, activeAccounts, missing, viewModel)
    }

    when (state.target) {
        CaptureSaveTarget.TRANSFER -> {
            AppleSectionHeader(title = "To wallet")
            if (activeAccounts.size <= 1) {
                Text("Add another wallet first.", style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else {
                EZPillRow(
                    options = activeAccounts.filter { it.id != state.accountId },
                    selected = activeAccounts.firstOrNull { it.id == state.toAccountId },
                    onSelect = { viewModel.selectToAccount(it.id) },
                    label = { a -> listOfNotNull(a.name, a.last4?.let { l -> "··$l" }).joinToString(" ") },
                )
            }
        }
        CaptureSaveTarget.LENT, CaptureSaveTarget.BORROWED -> {
            AppleSectionHeader(title = "Person")
            if (state.contacts.isEmpty()) {
                Text("Add a contact in Splits > People first.", style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else {
                EZPillRow(
                    options = state.contacts,
                    selected = state.contacts.firstOrNull { it.id == state.contactId },
                    onSelect = { viewModel.selectContact(it.id) },
                    label = { it.name },
                )
            }
        }
        CaptureSaveTarget.GROUP_EXPENSE -> {
            AppleSectionHeader(title = "Group")
            if (state.groups.isEmpty()) {
                Text("Create a group in Splits > Groups first.", style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else {
                EZPillRow(
                    options = state.groups,
                    selected = state.groups.firstOrNull { it.id == state.groupId },
                    onSelect = { viewModel.selectGroup(it.id) },
                    label = { g -> "${g.name} (${g.members.size})" },
                )
            }
        }
        CaptureSaveTarget.SPLIT -> {
            AppleSectionHeader(title = "Split with friends")
            if (state.contacts.isEmpty()) {
                Text("Add contacts in Splits > People first.", style = MaterialTheme.typography.bodySmall, color = scheme.error)
            } else {
                EZCard {
                    state.contacts.forEach { contact ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = contact.id in state.splitFriendIds,
                                onCheckedChange = { viewModel.toggleSplitFriend(contact.id) },
                            )
                            Text(contact.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (state.splitFriendIds.isNotEmpty()) {
                        Text(
                            "${state.splitFriendIds.size} friend(s) selected · equal split",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        else -> Unit
    }

    EZCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Payment details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "${state.description} · ${state.amountText.ifBlank { "?" }} ${state.target.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = viewModel::toggleEdit, enabled = !state.busy) {
                Text(if (state.editExpanded) "Done" else "Edit")
            }
        }
        if (state.editExpanded) {
            Spacer(Modifier.height(8.dp))
            EZField("Description", state.description, viewModel::updateDescription)
            Spacer(Modifier.height(8.dp))
            EZField("Amount", state.amountText, viewModel::updateAmount)
            Spacer(Modifier.height(8.dp))
            EZField("Date (YYYY-MM-DD)", state.date, viewModel::updateDate)
            Spacer(Modifier.height(8.dp))
            Text("Category", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            EZPillRow(
                options = categoryOptions,
                selected = state.categoryName.ifBlank { "Uncategorised" },
                onSelect = viewModel::updateCategory,
                label = { it },
            )
        }
    }

    if (missing.isNotEmpty()) {
        Text(
            "Needed: ${missing.joinToString(", ") { missingReviewLabel(it) }}",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.error,
        )
    }
}

@Composable
private fun ReviewWalletPicker(
    state: ReviewUiState,
    activeAccounts: List<com.ezfinance.app.data.repository.Account>,
    missing: Set<String>,
    viewModel: CaptureReviewViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    val needsWallet = "accountId" in missing
    AppleSectionHeader(title = if (needsWallet) "Wallet needed" else "Wallet")
    EZCard {
        if (activeAccounts.isNotEmpty()) {
            EZPillRow(
                options = activeAccounts,
                selected = activeAccounts.firstOrNull { it.id == state.accountId },
                onSelect = { viewModel.selectAccount(it.id) },
                label = { a -> listOfNotNull(a.name, a.last4?.let { l -> "··$l" }).joinToString(" ") },
            )
            Spacer(Modifier.height(8.dp))
        }
        val item = state.currentItem
        if (state.accountId == null || state.showWalletCreate) {
            if (state.showWalletCreate) {
                EZField("Wallet name", state.walletName, viewModel::updateWalletName)
                Spacer(Modifier.height(6.dp))
                Text("Type", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                EZPillRow(
                    options = listOf("savings", "checking", "credit", "investment"),
                    selected = state.walletType,
                    onSelect = viewModel::updateWalletType,
                    label = { it.replaceFirstChar { c -> c.uppercase() } },
                )
                if (requiresLast4ForWalletType(state.walletType)) {
                    Spacer(Modifier.height(6.dp))
                    EZField("Last 4 digits", state.walletLast4, viewModel::updateWalletLast4)
                }
                Spacer(Modifier.height(6.dp))
                EZField("Opening balance (${item?.fields?.currency ?: "INR"})", state.walletOpening, viewModel::updateWalletOpening)
                Spacer(Modifier.height(8.dp))
                EZButton(
                    "Create & select wallet",
                    onClick = viewModel::createWalletAndSelect,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("review_create_wallet"),
                )
            } else {
                Text(
                    "No wallet matches this SMS yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                AppleSecondaryButton(
                    "Create wallet" + (state.walletLast4.takeIf { it.length == 4 }?.let { " ··$it" } ?: ""),
                    onClick = viewModel::openWalletCreate,
                    enabled = !state.busy,
                    modifier = Modifier.testTag("review_open_wallet_create"),
                )
            }
        } else {
            AppleSecondaryButton(
                "New wallet",
                onClick = viewModel::openWalletCreate,
                enabled = !state.busy,
            )
        }
    }
}

@Composable
private fun ReviewBottomBar(
    state: ReviewUiState,
    viewModel: CaptureReviewViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .background(scheme.background)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isCurrentCompleted) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = viewModel::goBack, enabled = state.index > 0) { Text("Back") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = viewModel::goForward, enabled = !state.busy) { Text("Next") }
            }
            EZButton("Done", onClick = viewModel::goForward, enabled = !state.busy)
            return
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TextButton(onClick = viewModel::goBack, enabled = state.index > 0 && !state.busy) { Text("Back") }
            TextButton(onClick = viewModel::skipCurrent, enabled = !state.busy) { Text("Skip") }
            TextButton(
                onClick = viewModel::ignoreCurrent,
                enabled = !state.busy,
                modifier = Modifier.testTag("review_ignore"),
            ) { Text("Ignore", color = LocalAppColors.current.destructive) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = viewModel::toggleEdit, enabled = !state.busy) {
                Text(if (state.editExpanded) "Done" else "Edit")
            }
        }
        EZButton(
            text = if (state.busy) "Saving…" else "Save as ${state.target.label}",
            onClick = viewModel::saveCurrent,
            enabled = !state.busy,
            modifier = Modifier.testTag("review_save_button"),
        )
    }
}

@Composable
private fun ReviewSummary(
    state: ReviewUiState,
    onDone: () -> Unit,
    onReviewSkipped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalAppColors.current
    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.items.isEmpty() && state.savedIds.isEmpty() && state.ignoredIds.isEmpty() && state.skippedIds.isEmpty()) {
            Text(
                "Nothing to review",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Text(
                "New live captures and scanned payments will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            EZButton("Back to Inbox", onClick = onDone)
            return@Column
        }
        Text("Review complete", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
        AppleHeroCard(accentColor = colors.accent) {
            Text("This session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            SummaryRow("Saved", state.savedIds.size, colors.success)
            SummaryRow("Ignored", state.ignoredIds.size, colors.destructive)
            SummaryRow("Skipped for later", state.skippedIds.size, colors.warning)
        }
        if (state.skippedIds.isNotEmpty()) {
            EZButton("Review skipped (${state.skippedIds.size})", onClick = onReviewSkipped)
        }
        EZButton("Done", onClick = onDone, modifier = Modifier.testTag("review_summary_done"))
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SummaryRow(label: String, count: Int, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(count.toString(), style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold, color = color)
    }
}

private fun prettyReviewDate(isoDate: String): String = runCatching {
    java.time.LocalDate.parse(isoDate).format(
        java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM yyyy", java.util.Locale.ENGLISH),
    )
}.getOrDefault(isoDate)

private fun reviewSourceLabel(source: String): String = when (source) {
    "sms_live" -> "SMS"
    "sms_backfill" -> "SMS scan"
    "notification" -> "App notification"
    "scan" -> "Receipt"
    else -> source
}
