package com.ezfinance.app.ui.feature.bills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.extractBillMeta
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.common.HubPillFab
import com.ezfinance.app.ui.feature.plan.LocalPlanChrome
import com.ezfinance.app.ui.feature.plan.PlanBillsView
import com.ezfinance.app.ui.feature.plan.PlanContextLink
import com.ezfinance.app.ui.feature.plan.PlanPage
import com.ezfinance.app.ui.feature.plan.PlanSubpageError
import com.ezfinance.app.ui.feature.plan.PlanSubpageSkeleton
import com.ezfinance.app.ui.feature.pro.CapGateDialogHost
import com.ezfinance.app.ui.feature.pro.CapReadOnlyPill
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.feature.pro.rememberCapGateState
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlusIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun BillsHeroCard(
    state: BillsUiState,
    onOpenReceipts: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val unpaidBills = state.bills.filter { extractBillMeta(it.notes).status != "paid" }
    val unpaidTotal = unpaidBills.sumOf { it.billAmount ?: 0.0 }
    val overdueCount = unpaidBills.count {
        val due = extractBillMeta(it.notes).dueDate
        !due.isNullOrBlank() && due < state.today
    }

    AppleHeroCard(accentColor = if (overdueCount > 0) colors.destructive else colors.accent) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                AppleIconBadge(
                    icon = ReceiptIcon,
                    tint = colors.accentStrong,
                    containerColor = colors.accentSoft,
                    size = 42.dp,
                    iconSize = 21.dp,
                    cornerRadius = 13.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        "Unpaid bills",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        money(prefs.defaultCurrency, unpaidTotal, prefs),
                        style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            PlanContextLink(
                text = "Receipts",
                icon = ReceiptIcon,
                onClick = onOpenReceipts,
                testTag = "bills_receipts_link",
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppleStatusPill(text = "${state.bills.size} in vault")
            AppleStatusPill(
                text = "${unpaidBills.size} unpaid",
                color = if (unpaidBills.isNotEmpty()) colors.warning else colors.success,
                backgroundColor = (if (unpaidBills.isNotEmpty()) colors.warning else colors.success).copy(alpha = 0.12f),
            )
            if (overdueCount > 0) {
                AppleStatusPill(
                    text = "$overdueCount overdue",
                    color = colors.destructive,
                    backgroundColor = colors.destructive.copy(alpha = 0.12f),
                )
            }
        }
    }
}

@Composable
private fun BillRowCard(
    row: BillRow,
    today: String,
    contactName: String?,
    isReadOnly: Boolean = false,
    onView: () -> Unit,
    onMarkPaid: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val meta = extractBillMeta(row.notes)
    val isPaid = meta.status == "paid"
    val isOverdue = !isPaid && !meta.dueDate.isNullOrBlank() && meta.dueDate < today
    val statusColor = when {
        isPaid -> colors.success
        isOverdue -> colors.destructive
        else -> colors.warning
    }
    val statusText = when {
        isPaid -> "Paid"
        isOverdue -> "Overdue"
        else -> "Unpaid"
    }

    Pressable(onClick = onView, modifier = Modifier.fillMaxWidth()) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BillRemoteImage(row.imageUrl, Modifier.size(56.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = row.billNumber?.takeIf { it.isNotBlank() }
                            ?: meta.cleanNotes.takeIf { it.isNotBlank() }
                            ?: "${meta.folder} bill",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            meta.folder,
                            row.billDate?.let { formatDateIso(it, prefs) },
                            contactName,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!meta.dueDate.isNullOrBlank() && !isPaid) {
                        Text(
                            text = "Due ${formatDateIso(meta.dueDate, prefs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOverdue) colors.destructive else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = row.billAmount?.let { formatAmount(it, prefs) } ?: "—",
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isReadOnly) {
                            CapReadOnlyPill(modifier = Modifier.testTag("bill_read_only_${row.id}"))
                        }
                        AppleStatusPill(
                            text = statusText,
                            color = statusColor,
                            backgroundColor = statusColor.copy(alpha = 0.12f),
                        )
                        if (!isPaid && !isReadOnly) {
                            Pressable(onClick = onMarkPaid) {
                                AppleStatusPill(
                                    text = "Pay",
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    backgroundColor = colors.accent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionAttachmentCard(
    attachment: AttachmentRow,
    tx: TransactionRow?,
    onClick: () -> Unit,
) {
    val prefs = LocalFormatPreferences.current
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        AppleGroupedCard {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BillRemoteImage(attachment.url, Modifier.size(56.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = tx?.description?.ifBlank { "Transaction receipt" } ?: "Transaction receipt",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = tx?.let { formatDateIso(it.date, prefs) } ?: "Attached receipt",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (tx != null) {
                    Text(
                        text = money(tx.currency, tx.amount, prefs),
                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
fun BillsScreen(
    viewModel: BillsViewModel,
    modifier: Modifier = Modifier,
    pendingBill: CapturedItem? = null,
    onPendingBillConsumed: () -> Unit = {},
    billsView: PlanBillsView = PlanBillsView.VAULT,
) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val access = LocalEffectiveAccess.current
    val capGate = rememberCapGateState()
    val chrome = LocalPlanChrome.current
    val isVault = billsView == PlanBillsView.VAULT
    val pageTitle = if (isVault) "Bills vault" else "Bills receipts"
    val readOnlyBillIds = remember(state.bills, access) {
        readOnlyCapIds(
            access,
            CapKind.BILLS,
            state.bills.sortedBy { it.createdAt }.map { it.id },
        )
    }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    LaunchedEffect(Unit) { viewModel.load() }
    LaunchedEffect(pendingBill) {
        if (pendingBill != null) {
            val bytes = pendingBill.fields.originalPath?.let { path ->
                withContext(Dispatchers.IO) {
                    runCatching { File(path).takeIf { it.exists() }?.readBytes() }.getOrNull()
                }
            }
            viewModel.openPrefilled(
                amount = pendingBill.fields.amount?.let { v -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString() } ?: "",
                date = pendingBill.fields.dateStr ?: pendingBill.row.capturedAt.take(10),
                notes = pendingBill.fields.merchant.orEmpty(),
                imageBytes = bytes,
                mime = "image/jpeg",
            )
            onPendingBillConsumed()
        }
    }

    fun openReceipts() {
        chrome?.openBillsView(PlanBillsView.RECEIPTS) ?: viewModel.selectTab(BillsTab.RECEIPTS.key)
    }

    fun openVault() {
        chrome?.openBillsView(PlanBillsView.VAULT) ?: viewModel.selectTab(BillsTab.VAULT.key)
    }

    val filteredBills = remember(state.bills, state.searchQuery, state.statusFilter, state.folderFilter, state.contactNames, state.today) {
        val needle = state.searchQuery.trim().lowercase()
        state.bills.filter { bill ->
            val meta = extractBillMeta(bill.notes)
            val isPaid = meta.status == "paid"
            val isOverdue = !isPaid && !meta.dueDate.isNullOrBlank() && meta.dueDate < state.today
            val statusMatch = when (state.statusFilter) {
                "paid" -> isPaid
                "unpaid" -> !isPaid
                "overdue" -> isOverdue
                else -> true
            }
            val folderMatch = state.folderFilter == "All" || meta.folder.equals(state.folderFilter, ignoreCase = true)
            val contact = bill.contactId?.let { state.contactNames[it] }.orEmpty()
            val queryMatch = needle.isEmpty() ||
                bill.billNumber.orEmpty().lowercase().contains(needle) ||
                meta.folder.lowercase().contains(needle) ||
                meta.cleanNotes.lowercase().contains(needle) ||
                contact.lowercase().contains(needle)
            statusMatch && folderMatch && queryMatch
        }
    }

    Box(modifier.fillMaxSize()) {
        when {
            state.isLoading -> PlanSubpageSkeleton(PlanPage.BILLS)
            state.error != null -> PlanSubpageError(pageTitle, viewModel::load)
            !isVault -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.transactionAttachments.isEmpty()) {
                        EZEmptyState(
                            icon = ReceiptIcon,
                            title = "No transaction receipts yet",
                            subtitle = "Receipts attached directly to transactions will show up here automatically.",
                            secondaryActionLabel = "Back to bills vault",
                            onSecondaryAction = { openVault() },
                            testTag = "bills_receipts_empty_state",
                        )
                    } else {
                        val txById = remember(state.transactions) { state.transactions.associateBy { it.id } }
                        LazyColumn(
                            Modifier.fillMaxSize().weight(1f),
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 104.dp),
                        ) {
                            items(state.transactionAttachments, key = { it.id }) { att ->
                                TransactionAttachmentCard(
                                    attachment = att,
                                    tx = txById[att.entityId],
                                    onClick = { viewModel.openViewAttachment(att.id) },
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BillsHeroCard(state = state, onOpenReceipts = { openReceipts() })
                    EZField(
                        label = "Search bills",
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQuery,
                        placeholder = "Bill number, folder, contact, or note…",
                    )
                    EZPillRow(
                        options = listOf("all", "unpaid", "paid", "overdue"),
                        selected = state.statusFilter,
                        onSelect = viewModel::selectStatusFilter,
                        label = { key ->
                            when (key) {
                                "unpaid" -> "Unpaid"
                                "paid" -> "Paid"
                                "overdue" -> "Overdue"
                                else -> "All status"
                            }
                        },
                    )
                    EZPillRow(
                        options = listOf("All") + state.allFolders,
                        selected = state.folderFilter,
                        onSelect = viewModel::selectFolderFilter,
                        label = { it },
                    )
                    if (filteredBills.isEmpty()) {
                        EZEmptyState(
                            icon = ReceiptIcon,
                            title = if (state.bills.isEmpty()) "No bills stored yet" else "No bills match your filters",
                            subtitle = "Attach bills, invoices, warranties, or due-date reminders in folders and mark them paid cleanly.",
                            primaryActionLabel = "Add a bill",
                            onPrimaryAction = {
                                capGate.requestCreate(CapKind.BILLS, state.bills.size, access, viewModel::openCreate)
                            },
                            testTag = "bills_empty_state",
                        )
                    } else {
                        LazyColumn(
                            Modifier.fillMaxSize().weight(1f),
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 104.dp),
                        ) {
                            items(filteredBills, key = { it.id }) { bill ->
                                BillRowCard(
                                    row = bill,
                                    today = state.today,
                                    contactName = bill.contactId?.let { state.contactNames[it] },
                                    isReadOnly = bill.id in readOnlyBillIds,
                                    onView = { viewModel.openView(bill.id) },
                                    onMarkPaid = { viewModel.requestMarkPaid(bill) },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (isVault && !state.isLoading && state.error == null) {
            HubPillFab(
                label = "Add bill",
                onClick = {
                    capGate.requestCreate(CapKind.BILLS, state.bills.size, access, viewModel::openCreate)
                },
                testTag = "bills_pill_fab",
                bottomOffset = 44.dp,
                applyNavigationBarInset = true,
            )
        }
    }

    CapGateDialogHost(state = capGate, access = access)

    if (state.drawer != BillDrawer.None) BillDrawerSheet(state, viewModel)
}
