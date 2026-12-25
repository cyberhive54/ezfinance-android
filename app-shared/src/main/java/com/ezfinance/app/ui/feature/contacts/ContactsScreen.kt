package com.ezfinance.app.ui.feature.contacts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.TrendBars
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.feature.shared.CrossSettlementSheet
import com.ezfinance.app.ui.feature.shared.PendingUpiReturn
import com.ezfinance.app.ui.feature.shared.SmsIntentHelper
import com.ezfinance.app.ui.feature.shared.SmsPreviewPayload
import com.ezfinance.app.ui.feature.shared.SmsPreviewSheet
import com.ezfinance.app.ui.feature.shared.UpiIntentHelper
import com.ezfinance.app.ui.feature.shared.UpiReturnConfirmDialog
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing

private val CONTACT_CATEGORIES = listOf(
    "all" to "All",
    "customer" to "Customer",
    "supplier" to "Supplier",
    "friend" to "Friend",
    "family" to "Family",
    "other" to "Other",
)

private val CONTACT_FORM_TYPES = CONTACT_CATEGORIES.drop(1)

@Composable
private fun HighlightedName(name: String, query: String) {
    val spans = highlightSegments(name, query)
    val annotated = buildAnnotatedString {
        spans.forEach { (text, matched) ->
            if (matched) withStyle(SpanStyle(color = LocalAppColors.current.accent)) { append(text) }
            else append(text)
        }
    }
    Text(annotated, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Avatar(name: String, color: Color) {
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            avatarInitial(name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

@Composable
private fun KpiBand(state: ContactsUiState, viewModel: ContactsViewModel) {
    val contacts = state.snapshot?.contacts.orEmpty()
    val colors = LocalAppColors.current
    val owed = LinkedHashMap<String, Double>()
    val owe = LinkedHashMap<String, Double>()
    contacts.forEach { summary ->
        if (summary.breakdownByCurrency.isNotEmpty()) {
            summary.breakdownByCurrency.forEach { (cur, b) ->
                if (b.combined > 0) owed[cur] = (owed[cur] ?: 0.0) + b.combined
                else if (b.combined < 0) owe[cur] = (owe[cur] ?: 0.0) - b.combined
            }
        } else {
            if (summary.balance > 0) owed[summary.currency] = (owed[summary.currency] ?: 0.0) + summary.balance
            else if (summary.balance < 0) owe[summary.currency] = (owe[summary.currency] ?: 0.0) - summary.balance
        }
    }
    val linkedCount = contacts.count { it.linkDetails?.link?.status == "accepted" }

    AppleHeroCard(accentColor = colors.accent) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Contacts Directory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${contacts.size} people · $linkedCount EZfinance linked",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppleStatusPill(text = "${contacts.size} total")
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("You are owed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(owed), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, color = colors.success)
            }
            Column(Modifier.weight(1f)) {
                Text("You owe", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(owe), style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold, color = colors.destructive)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton(
                text = "+ New Contact",
                onClick = viewModel::openCreate,
                modifier = Modifier.weight(1f).testTag("contacts_add_button"),
            )
            AppleSecondaryButton(
                text = "Link by Code",
                onClick = { viewModel.openAcceptInvite("") },
                modifier = Modifier.weight(1f).testTag("contacts_accept_invite_button"),
            )
        }
    }
}

@Composable
private fun SortControl(state: ContactsUiState, viewModel: ContactsViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(sortDisplayLabel(state.sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ContactSort.entries.forEach { sort ->
                DropdownMenuItem(text = { Text(sortDisplayLabel(sort.key)) }, onClick = {
                    viewModel.selectSort(sort.key)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun ContactForm(state: ContactsUiState, viewModel: ContactsViewModel) {
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.savePhotoFromUri(context, uri)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = if ((state.drawer as? ContactDrawer.Form)?.id == null) "New Contact" else "Edit Contact",
            onClose = viewModel::closeDrawer,
        )
        EZField("Name", state.name, viewModel::onName, error = state.formError, modifier = Modifier.testTag("contact_name_input"))
        EZPillRow(
            options = CONTACT_FORM_TYPES,
            selected = CONTACT_FORM_TYPES.firstOrNull { it.first.equals(state.type, ignoreCase = true) } ?: ("other" to "Other"),
            onSelect = { viewModel.onType(it.first) },
            label = { it.second },
        )
        EZField("Phone", state.phone, viewModel::onPhone, placeholder = "+91 98765 43210", modifier = Modifier.testTag("contact_phone_input"))
        EZField("Email (for friend linking)", state.email, viewModel::onEmail, placeholder = "friend@example.com", modifier = Modifier.testTag("contact_email_input"))
        EZField("UPI / Pay ID", state.upiId, viewModel::onUpiId, placeholder = "name@upi", modifier = Modifier.testTag("contact_upi_input"))
        EZField("Address", state.address, viewModel::onAddress)
        EZField("Notes", state.notes, viewModel::onNotes)
        AppleGroupedCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Contact photo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        if (state.photoUrl.isNotBlank()) "Saved locally (syncs automatically)" else "Zero-permission Photo Picker",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("contact_pick_photo_button"),
                ) {
                    Text(if (state.photoUrl.isNotBlank()) "Change" else "Choose photo")
                }
            }
        }
        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }
        EZButton(
            text = if (state.isSaving) "Saving…" else "Save contact",
            onClick = viewModel::save,
            enabled = !state.isSaving,
            modifier = Modifier.testTag("contact_save_button"),
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ContactDetail(
    state: ContactsUiState,
    id: String,
    viewModel: ContactsViewModel,
    onCrossSettle: (String, String) -> Unit,
    onOpenSmsPreview: (SmsPreviewPayload) -> Unit,
    onLaunchUpi: (PendingUpiReturn) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var showTrendTable by remember { mutableStateOf(false) }
    val summary = state.snapshot?.contacts?.firstOrNull { it.contact.id == id }
    val contact = summary?.contact

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (contact == null) {
            Text("Contact not found.", style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        val currencies = remember(summary) {
            summary.breakdownByCurrency.keys.toList().ifEmpty { listOf(summary.currency) }
        }
        var selectedCurrency by remember(id, currencies) { mutableStateOf(currencies.first()) }
        val activeBreakdown = summary.breakdownByCurrency[selectedCurrency]

        AppleSheetHeader(
            title = contact.name,
            subtitle = "${contact.type.replaceFirstChar { it.uppercase() }}${contact.upiId?.let { " · $it" }.orEmpty()}",
            onClose = viewModel::closeDrawer,
        )

        if (currencies.size > 1) {
            EZPillRow(
                options = currencies,
                selected = selectedCurrency,
                onSelect = { selectedCurrency = it },
                label = { it },
            )
        }

        // 3-Row Per-Currency Breakdown Card
        AppleGroupedCard {
            Text("Balance Breakdown ($selectedCurrency)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val directConfirmed = activeBreakdown?.directConfirmed ?: summary.balance
            val directRecorded = activeBreakdown?.directRecorded ?: summary.balance
            val groupNet = activeBreakdown?.groupNet ?: 0.0
            val combinedNet = activeBreakdown?.combined ?: summary.balance

            BreakdownRow("Direct IOUs (Confirmed)", selectedCurrency, directConfirmed)
            if (activeBreakdown != null && activeBreakdown.disputedCount > 0) {
                BreakdownRow("Direct IOUs (Recorded incl. ${activeBreakdown.disputedCount} disputed)", selectedCurrency, directRecorded)
            }
            BreakdownRow("Split Groups net", selectedCurrency, groupNet)
            Spacer(Modifier.height(4.dp))
            BreakdownRow("Combined Net", selectedCurrency, combinedNet, bold = true)
            Spacer(Modifier.height(4.dp))
            Text(
                "${summary.activity.count} entries · last ${summary.activity.lastDate.ifBlank { "—" }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Quick settle / UPI / SMS action row
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EZButton(
                text = "Cross-Settle",
                onClick = {
                    viewModel.closeDrawer()
                    onCrossSettle(contact.id, contact.name)
                },
                modifier = Modifier.weight(1f).testTag("contact_detail_cross_settle"),
            )
            AppleSecondaryButton(
                text = "SMS Reminder",
                onClick = {
                    val lines = listOf(
                        "Direct IOUs: ${money(selectedCurrency, activeBreakdown?.directConfirmed ?: summary.balance)}",
                        "Split Groups: ${money(selectedCurrency, activeBreakdown?.groupNet ?: 0.0)}",
                    )
                    val msg = SmsIntentHelper.buildReminderMessage(
                        contactName = contact.name,
                        breakdownLines = lines,
                        netSummary = money(selectedCurrency, activeBreakdown?.combined ?: summary.balance),
                        receiverPayId = contact.upiId,
                    )
                    onOpenSmsPreview(SmsPreviewPayload("Remind ${contact.name}", contact.phone, msg, contact.upiId))
                },
                modifier = Modifier.weight(1f).testTag("contact_detail_sms"),
            )
        }

        val combinedAmt = activeBreakdown?.combined ?: summary.balance
        if (!contact.upiId.isNullOrBlank() && combinedAmt < -0.005) {
            AppleSecondaryButton(
                text = "Pay Now via UPI (${contact.upiId})",
                onClick = {
                    val payAmt = kotlin.math.abs(combinedAmt)
                    val uri = UpiIntentHelper.buildUpiUri(
                        upiId = contact.upiId,
                        payeeName = contact.name,
                        amount = payAmt,
                        currency = selectedCurrency,
                        note = "Settlement to ${contact.name}",
                    )
                    UpiIntentHelper.launchUpiPay(context, uri).onSuccess {
                        onLaunchUpi(
                            PendingUpiReturn(
                                title = "Settle with ${contact.name}",
                                amount = payAmt,
                                currency = selectedCurrency,
                                counterpartyName = contact.name,
                                contactId = contact.id,
                                onConfirmRecord = { onCrossSettle(contact.id, contact.name) },
                            ),
                        )
                    }
                },
                modifier = Modifier.testTag("contact_detail_upi_pay"),
            )
        }

        // EZfinance Friend Link & Sync Consent Card
        AppleGroupedCard {
            val linkStatus = summary.linkDetails?.link?.status ?: "local"
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("EZfinance Friend Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                AppleStatusPill(
                    text = when (linkStatus) {
                        "accepted" -> "Synced"
                        "pending" -> "Invite Sent"
                        "unlinked_settling" -> "Unlinked · Settling"
                        else -> "Offline Local"
                    },
                    color = when (linkStatus) {
                        "accepted" -> colors.success
                        "pending" -> colors.warning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    backgroundColor = when (linkStatus) {
                        "accepted" -> colors.success.copy(alpha = 0.14f)
                        "pending" -> colors.warning.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            when (linkStatus) {
                "accepted" -> {
                    Text(
                        "Direct Ledger entries sync automatically with approval controls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleDestructiveButton(
                        text = "Unlink Sync (Keep Balances)",
                        outlined = true,
                        onClick = {
                            summary.linkDetails?.link?.id?.let { lId -> viewModel.unlinkSettling(lId, contact.id) }
                        },
                        modifier = Modifier.testTag("contact_unlink_button"),
                    )
                }
                "pending" -> {
                    val code = summary.linkDetails?.invitation?.inviteCode.orEmpty()
                    Text(
                        "Pending approval. Invite code: $code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Manage / Share Invite",
                        onClick = { viewModel.openLinkInvite(contact.id) },
                    )
                }
                else -> {
                    Text(
                        "Invite ${contact.name} via email or link code so both of you see confirmed entries in sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Link to EZfinance User",
                        onClick = { viewModel.openLinkInvite(contact.id) },
                        modifier = Modifier.testTag("contact_link_invite_button"),
                    )
                }
            }
        }

        // Per-currency 6-month trend (no silent USD blending)
        AppleGroupedCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Six-month trend ($selectedCurrency)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                GlassPill(
                    text = if (showTrendTable) "Chart" else "Table",
                    selected = showTrendTable,
                    onClick = { showTrendTable = !showTrendTable },
                )
            }
            Spacer(Modifier.height(6.dp))
            val trend = contactTrendForCurrency(state.entries, id, selectedCurrency, state.today)
            if (showTrendTable) {
                trend.forEach { point ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(point.label, style = MaterialTheme.typography.labelMedium)
                        Text(
                            "Gave ${money(selectedCurrency, point.income)} · Got ${money(selectedCurrency, point.expenses)}",
                            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                        )
                    }
                }
            } else {
                TrendBars(trend)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppleSecondaryButton("Edit Contact", onClick = { viewModel.openEdit(id) }, modifier = Modifier.weight(1f))
            AppleDestructiveButton("Delete", outlined = true, onClick = { viewModel.openDelete(id) }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun BreakdownRow(label: String, currency: String, amount: Double, bold: Boolean = false) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
        Text(
            money(currency, amount),
            style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                amount > 0.0005 -> colors.success
                amount < -0.0005 -> colors.destructive
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun LinkInviteDrawer(id: String, state: ContactsUiState, viewModel: ContactsViewModel) {
    val context = LocalContext.current
    val summary = viewModel.summary(id)
    val inv = state.generatedInvite
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = "Link ${summary?.contact?.name ?: "Contact"}",
            subtitle = "Require explicit mutual consent before syncing IOUs",
            onClose = viewModel::closeDrawer,
        )
        EZField("Friend email (optional lookup)", state.inviteEmail, viewModel::onInviteEmail, placeholder = "friend@example.com")
        if (inv != null) {
            AppleGroupedCard {
                Text("Invite Code", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(inv.inviteCode, style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                Text(
                    "Deep link: ezfinance://link?code=${inv.inviteCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppleSecondaryButton(
                text = "Share Invite Link & Code",
                onClick = {
                    val shareText = "Join me on EZfinance to keep our shared ledger synced! Use code ${inv.inviteCode} or open ezfinance://link?code=${inv.inviteCode}"
                    SmsIntentHelper.launchShare(context, shareText, "EZfinance Friend Link Invite")
                },
            )
        }
        EZButton(
            text = if (state.isSaving) "Generating…" else if (inv == null) "Generate Invite Code" else "Regenerate Invite Code",
            onClick = { viewModel.sendInvite(id) },
            enabled = !state.isSaving,
            modifier = Modifier.testTag("contact_generate_invite_button"),
        )
        AppleSecondaryButton("Close", onClick = viewModel::closeDrawer)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun AcceptInviteDrawer(state: ContactsUiState, viewModel: ContactsViewModel) {
    val contacts = state.snapshot?.contacts?.map { it.contact }.orEmpty()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(
            title = "Accept Friend Link",
            subtitle = "Pair a friend's invite code with your local contact",
            onClose = viewModel::closeDrawer,
        )
        EZField("Invite code or link ID", state.inviteCodeInput, viewModel::onInviteCodeInput, placeholder = "e.g. A7K9M2", modifier = Modifier.testTag("accept_invite_code_input"))
        if (contacts.isNotEmpty()) {
            Text("Pair with local contact", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EZPillRow(
                options = contacts,
                selected = contacts.firstOrNull { it.id == state.acceptLocalContactId } ?: contacts.first(),
                onSelect = { viewModel.onAcceptLocalContact(it.id) },
                label = { it.name },
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = state.acceptShareHistory, onCheckedChange = viewModel::onAcceptShareHistory)
            Column(Modifier.weight(1f)) {
                Text("Also share existing past IOUs with this contact", style = MaterialTheme.typography.bodyMedium)
                Text("Unchecked = safe default (share future entries only)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.formError?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error) }
        EZButton(
            text = if (state.isSaving) "Linking…" else "Approve & Link",
            onClick = viewModel::acceptInvite,
            enabled = !state.isSaving,
            modifier = Modifier.testTag("accept_invite_submit_button"),
        )
        AppleSecondaryButton("Cancel", onClick = viewModel::closeDrawer)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ContactDelete(id: String, state: ContactsUiState, viewModel: ContactsViewModel) {
    val linked = state.snapshot?.contacts?.firstOrNull { it.contact.id == id }?.activity?.count ?: 0
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppleSheetHeader(title = "Delete contact?", onClose = viewModel::closeDrawer)
        Text(
            "$linked linked ledger ${if (linked == 1) "entry keeps" else "entries keep"} its amount and date but loses this contact link.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EZField("Reason (optional)", state.reason, viewModel::onReason)
        AppleDestructiveButton(
            text = if (state.isSaving) "Deleting…" else "Soft delete",
            onClick = { viewModel.delete(id, state.reason) },
            enabled = !state.isSaving,
        )
        AppleSecondaryButton("Cancel", onClick = viewModel::closeDrawer)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDrawerSheet(
    state: ContactsUiState,
    viewModel: ContactsViewModel,
    onCrossSettle: (String, String) -> Unit,
    onOpenSmsPreview: (SmsPreviewPayload) -> Unit,
    onLaunchUpi: (PendingUpiReturn) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            when (val drawer = state.drawer) {
                is ContactDrawer.Form -> ContactForm(state, viewModel)
                is ContactDrawer.Detail -> ContactDetail(state, drawer.id, viewModel, onCrossSettle, onOpenSmsPreview, onLaunchUpi)
                is ContactDrawer.Delete -> ContactDelete(drawer.id, state, viewModel)
                is ContactDrawer.LinkInvite -> LinkInviteDrawer(drawer.id, state, viewModel)
                ContactDrawer.AcceptInvite -> AcceptInviteDrawer(state, viewModel)
                ContactDrawer.None -> Unit
            }
        }
    }
}

@Composable
fun ContactsScreen(viewModel: ContactsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) { viewModel.load() }

    val results = remember(state.snapshot, state.query, state.sort, state.categoryFilter) { viewModel.visibleContacts() }
    val summaryById = remember(state.snapshot) {
        state.snapshot?.contacts?.associateBy { it.contact.id }.orEmpty()
    }

    var crossSettleTarget by remember { mutableStateOf<Pair<String?, String>?>(null) }
    var smsPayload by remember { mutableStateOf<SmsPreviewPayload?>(null) }
    var pendingUpi by remember { mutableStateOf<PendingUpiReturn?>(null) }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    Column(
        modifier.fillMaxSize().padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.statusBanner?.let { banner ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = colors.accentStrong, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearBanner) { Text("OK") }
                }
            }
        }

        EZField("Search contacts", state.query, viewModel::onQuery, placeholder = "Name, phone, or email…", modifier = Modifier.testTag("contacts_search_input"))

        EZPillRow(
            options = CONTACT_CATEGORIES,
            selected = CONTACT_CATEGORIES.firstOrNull { it.first == state.categoryFilter } ?: ("all" to "All"),
            onSelect = { viewModel.selectCategoryFilter(it.first) },
            label = { it.second },
        )

        AppleSegmentedControl(
            options = ContactView.entries,
            selected = ContactView.entries.firstOrNull { it.key == state.view } ?: ContactView.CARD,
            onSelect = { viewModel.selectView(it.key) },
            label = { viewLabel(it.key) },
        )

        SortControl(state, viewModel)

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.snapshot == null -> {
                Text("Contacts could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                EZButton("Try again", viewModel::load)
            }
            else -> {
                KpiBand(state, viewModel)
                if (results.isEmpty()) {
                    EZEmptyState(
                        icon = PersonIcon,
                        title = "No contacts match",
                        subtitle = "Add customers, suppliers, friends, or family manually with optional UPI Pay ID.",
                        primaryActionLabel = "Add a contact",
                        onPrimaryAction = viewModel::openCreate,
                        compact = true,
                    )
                } else {
                    when (state.view) {
                        ContactView.GRID.key -> LazyVerticalGrid(
                            GridCells.Fixed(2),
                            Modifier.fillMaxSize().weight(1f),
                            contentPadding = PaddingValues(bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(results, key = { it.contact.id }) { scored ->
                                val sum = summaryById[scored.contact.id]
                                Pressable(onClick = { viewModel.openDetail(scored.contact.id) }) {
                                    AppleGroupedCard {
                                        Avatar(scored.contact.name, colors.accent)
                                        Spacer(Modifier.height(6.dp))
                                        HighlightedName(scored.contact.name, state.query)
                                        Text(scored.contact.type.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        sum?.let {
                                            Text(money(it.currency, it.balance), style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        ContactView.LIST.key -> LazyColumn(
                            Modifier.fillMaxSize().weight(1f),
                            state = listState,
                            contentPadding = PaddingValues(bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(results, key = { it.contact.id }) { scored ->
                                val sum = summaryById[scored.contact.id]
                                Pressable(onClick = { viewModel.openDetail(scored.contact.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    AppleGroupedCard {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f)) {
                                                HighlightedName(scored.contact.name, state.query)
                                                Text(scored.contact.type.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            sum?.let {
                                                Text(money(it.currency, it.balance), style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> LazyColumn(
                            Modifier.fillMaxSize().weight(1f),
                            state = listState,
                            contentPadding = PaddingValues(bottom = 104.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(results, key = { it.contact.id }) { scored ->
                                val sum = summaryById[scored.contact.id]
                                val linkStatus = sum?.linkDetails?.link?.status
                                Pressable(onClick = { viewModel.openDetail(scored.contact.id) }) {
                                    AppleGroupedCard {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Avatar(scored.contact.name, colors.accent)
                                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                                HighlightedName(scored.contact.name, state.query)
                                                Text(
                                                    buildString {
                                                        append(scored.contact.type.replaceFirstChar { it.uppercase() })
                                                        scored.contact.upiId?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                sum?.let {
                                                    Text(
                                                        money(it.currency, it.balance),
                                                        style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (it.balance >= 0) colors.success else colors.destructive,
                                                    )
                                                }
                                                if (linkStatus == "accepted") {
                                                    AppleStatusPill("Synced", color = colors.success, backgroundColor = colors.success.copy(alpha = 0.14f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.drawer != ContactDrawer.None) {
        ContactDrawerSheet(
            state = state,
            viewModel = viewModel,
            onCrossSettle = { cId, cName -> crossSettleTarget = cId to cName },
            onOpenSmsPreview = { smsPayload = it },
            onLaunchUpi = { pendingUpi = it },
        )
    }

    crossSettleTarget?.let { (cId, name) ->
        CrossSettlementSheet(
            contactId = cId,
            counterpartyName = name,
            onDismiss = { crossSettleTarget = null },
            onApplied = {
                crossSettleTarget = null
                viewModel.load()
            },
        )
    }

    smsPayload?.let { SmsPreviewSheet(it, onDismiss = { smsPayload = null }) }

    UpiReturnConfirmDialog(
        pending = pendingUpi,
        onConfirm = {
            val action = pendingUpi
            pendingUpi = null
            action?.onConfirmRecord?.invoke()
        },
        onDismiss = { pendingUpi = null },
    )
}
