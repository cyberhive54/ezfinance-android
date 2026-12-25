package com.ezfinance.app.ui.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.capture.CaptureSaveTarget
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun fmtDateTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", Locale.ENGLISH))
}.getOrDefault(iso.take(16).replace('T', ' '))

@Composable
internal fun ValidationHighlightBox(
    hasError: Boolean,
    errorText: String,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (hasError) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.5.dp, scheme.error, RoundedCornerShape(14.dp))
                        .padding(10.dp)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        content()
        if (hasError) {
            Text(errorText, style = MaterialTheme.typography.labelSmall, color = scheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaveAsBookingSheet(
    draft: SaveAsDraft,
    state: InboxUiState,
    viewModel: InboxViewModel,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val masked = LocalFormatPreferences.current.masked
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeWallets = state.accounts.filter { it.isActive }
    val catKind = if (draft.target == CaptureSaveTarget.INCOME) "income" else "expense"
    val categoryNames = (
        listOf("Uncategorised") +
            state.categories.filter { it.kind.equals(catKind, ignoreCase = true) }.map { it.name }
        ).distinct()

    ModalBottomSheet(
        onDismissRequest = viewModel::closeSaveAsSheet,
        sheetState = sheetState,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(
                title = "Save as ${draft.target.label}",
                onClose = viewModel::closeSaveAsSheet,
            )
            Text(
                draft.target.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            EZPillRow(
                options = draft.rankedScores,
                selected = draft.rankedScores.firstOrNull { it.target == draft.target },
                onSelect = { score ->
                    viewModel.updateSaveAsDraft { d ->
                        val nextDir = when (score.target) {
                            CaptureSaveTarget.INCOME, CaptureSaveTarget.BORROWED -> "credit"
                            CaptureSaveTarget.EXPENSE, CaptureSaveTarget.LENT,
                            CaptureSaveTarget.TRANSFER, CaptureSaveTarget.SUBSCRIPTION,
                            CaptureSaveTarget.SPLIT, CaptureSaveTarget.GROUP_EXPENSE -> "debit"
                        }
                        d.copy(target = score.target, direction = nextDir)
                    }
                },
                label = { "${it.target.label} (${it.confidencePct}%)" },
            )

            ValidationHighlightBox(
                hasError = "merchant" in draft.validationErrors,
                errorText = "Enter a name or merchant.",
            ) {
                EZField(
                    label = when (draft.target) {
                        CaptureSaveTarget.LENT, CaptureSaveTarget.BORROWED -> "Note / Counterparty"
                        CaptureSaveTarget.SUBSCRIPTION -> "Subscription name"
                        CaptureSaveTarget.SPLIT, CaptureSaveTarget.GROUP_EXPENSE -> "Expense title"
                        else -> "Merchant / Description"
                    },
                    value = draft.description,
                    onValueChange = { v -> viewModel.updateSaveAsDraft { it.copy(description = v) } },
                )
            }

            ValidationHighlightBox(
                hasError = "amount" in draft.validationErrors,
                errorText = "Enter a valid amount above 0.",
            ) {
                EZField(
                    label = "Amount (${draft.item.fields.currency})",
                    value = draft.amountText,
                    onValueChange = { v -> viewModel.updateSaveAsDraft { it.copy(amountText = v) } },
                )
            }

            EZField(
                label = "Date (YYYY-MM-DD)",
                value = draft.date,
                onValueChange = { v -> viewModel.updateSaveAsDraft { it.copy(date = v) } },
            )

            when (draft.target) {
                CaptureSaveTarget.EXPENSE, CaptureSaveTarget.INCOME, CaptureSaveTarget.SUBSCRIPTION -> {
                    ValidationHighlightBox(
                        hasError = "accountId" in draft.validationErrors,
                        errorText = "Select the wallet for this payment.",
                    ) {
                        Text("Wallet", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        EZPillRow(
                            options = activeWallets,
                            selected = activeWallets.firstOrNull { it.id == draft.accountId },
                            onSelect = { acct -> viewModel.updateSaveAsDraft { it.copy(accountId = acct.id) } },
                            label = { a -> listOfNotNull(a.name, a.last4?.let { "··$it" }).joinToString(" ") },
                        )
                    }
                    if (draft.target == CaptureSaveTarget.SUBSCRIPTION) {
                        Text("Billing cycle", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        EZPillRow(
                            options = listOf("weekly", "monthly", "quarterly", "yearly"),
                            selected = draft.billingCycle,
                            onSelect = { cyc -> viewModel.updateSaveAsDraft { it.copy(billingCycle = cyc) } },
                            label = { it.replaceFirstChar { c -> c.uppercase() } },
                        )
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    EZPillRow(
                        options = categoryNames,
                        selected = draft.categoryName.ifBlank { "Uncategorised" },
                        onSelect = { cat -> viewModel.updateSaveAsDraft { it.copy(categoryName = cat) } },
                        label = { it },
                    )
                }
                CaptureSaveTarget.TRANSFER -> {
                    ValidationHighlightBox(
                        hasError = "accountId" in draft.validationErrors,
                        errorText = "Choose the source wallet.",
                    ) {
                        Text("From wallet", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        EZPillRow(
                            options = activeWallets,
                            selected = activeWallets.firstOrNull { it.id == draft.accountId },
                            onSelect = { acct -> viewModel.updateSaveAsDraft { it.copy(accountId = acct.id) } },
                            label = { a -> listOfNotNull(a.name, a.last4?.let { "··$it" }).joinToString(" ") },
                        )
                    }
                    ValidationHighlightBox(
                        hasError = "toAccountId" in draft.validationErrors,
                        errorText = "Choose a different destination wallet.",
                    ) {
                        Text("To wallet", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        EZPillRow(
                            options = activeWallets,
                            selected = activeWallets.firstOrNull { it.id == draft.toAccountId },
                            onSelect = { acct -> viewModel.updateSaveAsDraft { it.copy(toAccountId = acct.id) } },
                            label = { a -> listOfNotNull(a.name, a.last4?.let { "··$it" }).joinToString(" ") },
                        )
                    }
                }
                CaptureSaveTarget.LENT, CaptureSaveTarget.BORROWED -> {
                    Text(
                        if (draft.target == CaptureSaveTarget.LENT) {
                            "Direction: Money out (They owe you)"
                        } else {
                            "Direction: Money in (You owe them)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentStrong,
                    )
                    ValidationHighlightBox(
                        hasError = "contactId" in draft.validationErrors,
                        errorText = "Choose a saved contact to book this debt.",
                    ) {
                        Text("Person", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        if (state.contacts.isEmpty()) {
                            Text(
                                "No contacts saved yet. Add a contact in Splits > People first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.error,
                            )
                        } else {
                            EZPillRow(
                                options = state.contacts,
                                selected = state.contacts.firstOrNull { it.id == draft.contactId },
                                onSelect = { c -> viewModel.updateSaveAsDraft { it.copy(contactId = c.id) } },
                                label = { it.name },
                            )
                        }
                    }
                    if (activeWallets.isNotEmpty()) {
                        Text("Optional wallet link", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        EZPillRow(
                            options = activeWallets,
                            selected = activeWallets.firstOrNull { it.id == draft.accountId },
                            onSelect = { acct -> viewModel.updateSaveAsDraft { it.copy(accountId = acct.id) } },
                            label = { a -> listOfNotNull(a.name, a.last4?.let { "··$it" }).joinToString(" ") },
                        )
                    }
                }
                CaptureSaveTarget.SPLIT, CaptureSaveTarget.GROUP_EXPENSE -> {
                    ValidationHighlightBox(
                        hasError = "groupId" in draft.validationErrors,
                        errorText = "Pick a group to split/add this expense.",
                    ) {
                        Text("Group", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        if (state.groups.isEmpty()) {
                            Text(
                                "No groups found yet. Create a group in Splits > Groups first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.error,
                            )
                        } else {
                            EZPillRow(
                                options = state.groups,
                                selected = state.groups.firstOrNull { it.id == draft.groupId },
                                onSelect = { g -> viewModel.updateSaveAsDraft { it.copy(groupId = g.id) } },
                                label = { g -> "${g.name} (${g.members.size})" },
                            )
                        }
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    EZPillRow(
                        options = categoryNames,
                        selected = draft.categoryName.ifBlank { "Uncategorised" },
                        onSelect = { cat -> viewModel.updateSaveAsDraft { it.copy(categoryName = cat) } },
                        label = { it },
                    )
                }
            }

            draft.item.row.rawBody?.takeIf { it.isNotBlank() }?.let { raw ->
                EZCard {
                    Text("Source message (offline)", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (masked) "Message hidden while Privacy Mode is on." else raw,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurface,
                    )
                }
            }

            EZButton(
                text = if (state.isBusy) "Saving…" else "Save as ${draft.target.label}",
                onClick = { viewModel.submitSaveAsDraft(context) },
                enabled = !state.isBusy,
                modifier = Modifier.testTag("save_as_confirm_button"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ApprovedDetailSheet(
    item: CapturedItem,
    accounts: List<com.ezfinance.app.data.repository.Account>,
    onClose: () -> Unit,
    onOpenLinkedModule: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val masked = LocalFormatPreferences.current.masked
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val f = item.fields
    val isCredit = f.direction == "credit"
    val linkedType = f.linkedEntityType ?: "transaction"
    val linkedBadge = when (linkedType) {
        "ledger" -> if (isCredit) "Borrowed" else "Lent"
        "transfer" -> "Transfer"
        "subscription" -> "Subscription"
        "split" -> "Split"
        "group" -> "Group Expense"
        else -> if (isCredit) "Income" else "Expense"
    }
    val linkedWallet = f.suggestedAccountId?.let { id -> accounts.firstOrNull { it.id == id } }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Approved record & source SMS", onClose = onClose)

            AppleHeroCard(accentColor = if (isCredit) colors.success else colors.accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppleStatusPill(
                        text = linkedBadge,
                        color = colors.accentStrong,
                        backgroundColor = colors.accentSoft,
                    )
                    Text(
                        fmtDateTime(item.row.capturedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    f.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                f.amount?.let { amt ->
                    Text(
                        (if (isCredit) "+" else "-") + money(f.currency, amt),
                        style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                        color = if (isCredit) colors.success else colors.destructive,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    listOfNotNull(
                        linkedWallet?.let { w -> "Wallet: ${w.name}" + (w.last4?.let { " ··$it" } ?: "") },
                        f.categoryHint?.let { "Category: $it" },
                        f.ref?.let { "Ref: $it" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            EZCard {
                Text(
                    "Original SMS / Notification (stored offline only)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (masked) {
                        "Message hidden while Privacy Mode is on."
                    } else {
                        item.row.rawBody?.takeIf { it.isNotBlank() } ?: "No raw message retained."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Sender: ${item.row.sender} · Channel: ${sourceLabel(item.row.source)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            val destRoute = when (linkedType) {
                "ledger" -> Routes.SHARED
                "subscription" -> Routes.SUBSCRIPTIONS
                "split", "group" -> Routes.SHARED
                else -> Routes.TRANSACTIONS
            }
            AppleSecondaryButton(
                text = "Open in ${Routes.label(destRoute)}",
                onClick = {
                    onClose()
                    onOpenLinkedModule(destRoute)
                },
                modifier = Modifier.testTag("approved_detail_open_module"),
            )
        }
    }
}
