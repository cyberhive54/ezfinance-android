package com.ezfinance.app.ui.feature.groups

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.feature.shared.PendingUpiReturn
import com.ezfinance.app.ui.feature.shared.SendReminderSheet
import com.ezfinance.app.ui.feature.shared.SharedAvatarCircle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.UpiIntentHelper
import com.ezfinance.app.ui.feature.shared.UpiReturnConfirmDialog
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private data class SettleParticipant(val key: String, val name: String, val isMe: Boolean)

/**
 * Full-screen **Settle up** page (NO dock, NO app header):
 * - Matching Screenshots `011400`, `011403`, `011636` + UPI payment option when *you* owe someone.
 * - Interactive `Dr ▾ pays you ▾` pill opening `Who is paying?` / `Who gets paid?` bottom sheets.
 * - Editable amount (`₹ 131.67`) for partial or full settlements.
 * - Action card: optional `Pay with UPI`, `Record as received / paid`, and `Waiting on X? Remind`.
 * - Sticky bottom emerald `✓ Mark as settled (₹X)` + `Not now`.
 */
@Composable
fun GroupSettleScreen(
    groupId: String,
    initialFrom: String = "",
    initialTo: String = "",
    initialAmount: String = "",
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var localRetry by remember { mutableStateOf(0) }
    var contactsByKey by remember { mutableStateOf<Map<String, ContactRow>>(emptyMap()) }
    var fromKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialFrom) }
    var toKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialTo) }
    var amountText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialAmount) }
    var selectedCurrency by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var selectedMethod by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("upi") }
    var settleDate by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var noteText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var receiptLocalPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var receiptName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var linkedWallet by remember { mutableStateOf<AccountRow?>(null) }
    var showFromPicker by remember { mutableStateOf(false) }
    var showToPicker by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var pendingUpiJson by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                GroupsRepository().saveReceiptFromUri(context, uri).onSuccess { (path, _, _) ->
                    receiptLocalPath = path
                    receiptName = path.substringAfterLast('/')
                    Toast.makeText(context, "Receipt attached", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Could not attach receipt", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(groupId, localRetry) {
        loadError = null
        val loadRes = GroupsRepository().load()
        loadRes.onFailure { err ->
            loadError = err.message?.takeIf(String::isNotBlank) ?: "Could not load group balances."
        }
        val loaded = loadRes.getOrNull()?.firstOrNull { it.id == groupId }
        summary = loaded
        if (loadRes.isSuccess && loaded == null) {
            loadError = "This group could not be found."
        }
        if (loaded != null) {
            val allContacts = runCatching { ContactsRepository().load().getOrThrow().contacts.map { it.contact } }.getOrDefault(emptyList())
            val byId = allContacts.associateBy { it.id }
            val engine = if (OfflineRuntime.isInitialized) OfflineRuntime.engine else null
            val maps = engine?.listGroupMemberMaps(currentUserId).orEmpty().associateBy { it.groupMemberId }
            contactsByKey = buildMap {
                loaded.members.forEach { m ->
                    val cid = maps[m.id]?.localContactId
                    byId[cid]?.let { put(m.userId ?: m.id, it) }
                }
            }
            val memberKeys = loaded.members.map { it.userId ?: it.id }
            val suggestion = loaded.suggestions.firstOrNull {
                (fromKey.isBlank() || it.fromUserId == fromKey) && (toKey.isBlank() || it.toUserId == toKey)
            } ?: loaded.suggestions.firstOrNull { it.fromUserId == currentUserId || it.toUserId == currentUserId }
                ?: loaded.suggestions.firstOrNull()
            if (fromKey.isBlank() || fromKey !in memberKeys) {
                fromKey = suggestion?.fromUserId ?: memberKeys.firstOrNull { it != currentUserId } ?: currentUserId
            }
            if (toKey.isBlank() || toKey !in memberKeys || toKey == fromKey) {
                toKey = suggestion?.toUserId?.takeIf { it != fromKey }
                    ?: memberKeys.firstOrNull { it != fromKey }
                    ?: currentUserId
            }
            if (selectedCurrency.isBlank()) {
                selectedCurrency = suggestion?.currency?.takeIf { it.isNotBlank() } ?: loaded.currency
            }
            if (amountText.isBlank()) {
                val amt = suggestion?.amount ?: 0.0
                if (amt > 0.0) amountText = "%.2f".format(Locale.US, amt)
            }
            val walletSettings = runCatching { SharedHubV8Repository.getWalletSettings(currentUserId) }.getOrNull()
            val accounts = runCatching { engine?.listAccounts(currentUserId).orEmpty() }.getOrDefault(emptyList())
            val effectiveWalletId = SharedHubLogic.resolveEffectiveWalletId(
                isOutgoing = fromKey == currentUserId,
                groupWalletOutOverrideId = loaded.walletOutOverrideId,
                groupWalletInOverrideId = loaded.walletInOverrideId,
                hubSettings = walletSettings,
            )
            linkedWallet = accounts.firstOrNull { it.id == effectiveWalletId } ?: accounts.firstOrNull()
        }
    }

    val g = summary
    val availableCurrencies = remember(g) {
        if (g == null) emptyList()
        else (listOf(g.currency) + g.suggestions.map { it.currency } + g.expenses.map { it.currency })
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val participants = remember(g, currentUserId) {
        g?.members.orEmpty().map { m ->
            val key = m.userId ?: m.id
            SettleParticipant(key = key, name = if (key == currentUserId) "You" else m.displayName, isMe = key == currentUserId)
        }
    }
    val fromPerson = participants.firstOrNull { it.key == fromKey } ?: SettleParticipant(currentUserId, "You", true)
    val toPerson = participants.firstOrNull { it.key == toKey } ?: participants.firstOrNull { it.key != fromPerson.key } ?: fromPerson
    val currency = selectedCurrency.ifBlank { g?.currency ?: "INR" }
    val parsedAmount = amountText.replace(",", "").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val formattedAmount = sharedMoney(currency, parsedAmount)
    val payeeContact = contactsByKey[toPerson.key]
    val payerContact = contactsByKey[fromPerson.key]

    fun recordPayment(method: String, override: PendingUpiReturn? = null) {
        if (isBusy) return
        val effectiveFrom = override?.fromUserId ?: fromPerson.key
        val effectiveTo = override?.toUserId ?: toPerson.key
        val effectiveAmount = override?.amount ?: parsedAmount
        val effectiveCurrency = override?.currency ?: currency
        val effectiveFormatted = sharedMoney(effectiveCurrency, effectiveAmount)
        if (effectiveAmount <= 0.0 || effectiveFrom == effectiveTo) return
        isBusy = true
        scope.launch {
            val finalNotes = buildString {
                if (noteText.isNotBlank()) append(noteText.trim())
                if (receiptLocalPath.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("Receipt: $receiptName")
                }
            }.ifBlank { null }
            GroupsRepository().settle(
                groupId = groupId,
                fromUserId = effectiveFrom,
                toUserId = effectiveTo,
                amount = effectiveAmount,
                currency = effectiveCurrency,
                date = settleDate.ifBlank { LocalDate.now().toString() },
                notes = finalNotes,
                method = method,
            ).onSuccess { settlementId ->
                if (receiptLocalPath.isNotBlank() && OfflineRuntime.isInitialized) {
                    runCatching {
                        OfflineRuntime.engine.insertAttachment(
                            com.ezfinance.app.data.model.AttachmentInsert(
                                userId = currentUserId,
                                folder = "settlement_receipts",
                                publicId = receiptName.ifBlank { "rcpt_$settlementId" },
                                url = receiptLocalPath,
                                mimeType = "image/*",
                                bytes = runCatching { java.io.File(receiptLocalPath).length() }.getOrDefault(0L),
                                entityType = "settlement",
                                entityId = settlementId,
                                storageProvider = "local",
                                objectPath = receiptLocalPath,
                            ),
                        )
                    }
                }
                Toast.makeText(context, "Recorded $effectiveFormatted payment", Toast.LENGTH_SHORT).show()
                isBusy = false
                onBack()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not record payment", Toast.LENGTH_SHORT).show()
                isBusy = false
            }
        }
    }

    val pendingUpi: PendingUpiReturn? = remember(pendingUpiJson, isBusy) {
        com.ezfinance.app.ui.feature.shared.decodePendingUpiJson(pendingUpiJson) {
            val restored = com.ezfinance.app.ui.feature.shared.decodePendingUpiJson(pendingUpiJson) {}
            pendingUpiJson = ""
            recordPayment("upi", override = restored)
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settle_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text("Settle up", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface, modifier = Modifier.weight(1f))
            IconButton(onClick = { showHelp = true }, modifier = Modifier.testTag("settle_help_button")) {
                Icon(SharedIcons.HelpCircle, contentDescription = "How settling works", tint = scheme.onSurfaceVariant)
            }
        }

        if (g == null) {
            Box(Modifier.padding(spacing.pageMargin)) {
                if (loadError != null) {
                    EZErrorState(
                        message = loadError!!,
                        onRetry = { localRetry += 1 },
                    )
                } else {
                    EZSkeleton(rows = 4)
                }
            }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Hero card
                AppleGroupedCard {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SharedAvatarCircle(name = fromPerson.name, sizeDp = 56)

                        // Interactive "Dr ▾ pays you ▾" pill
                        Row(
                            Modifier
                                .clip(Capsule())
                                .background(colors.success.copy(alpha = 0.14f))
                                .border(0.75.dp, colors.success.copy(alpha = 0.3f), Capsule())
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                Modifier.clickable { showFromPicker = true }.testTag("settle_pick_from"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(fromPerson.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.success)
                                Icon(SharedIcons.ChevronDown, contentDescription = "Change payer", tint = colors.success, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                if (fromPerson.isMe) "pay" else "pays",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface,
                            )
                            Row(
                                Modifier.clickable { showToPicker = true }.testTag("settle_pick_to"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(if (toPerson.isMe) "you" else toPerson.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.success)
                                Icon(SharedIcons.ChevronDown, contentDescription = "Change payee", tint = colors.success, modifier = Modifier.size(16.dp))
                            }
                        }

                        // Large editable amount
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            val symbol = SHARED_CURRENCIES_SYMBOL(currency)
                            Text(symbol, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant)
                            Spacer(Modifier.width(4.dp))
                            Box(contentAlignment = Alignment.Center) {
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { raw ->
                                        val cleaned = raw.filter { it.isDigit() || it == '.' }
                                        if (cleaned.count { it == '.' } <= 1) amountText = cleaned
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.displaySmall.merge(AppleTnumStyle).copy(
                                        color = scheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    ),
                                    cursorBrush = SolidColor(colors.success),
                                    modifier = Modifier.width(180.dp).testTag("settle_amount_input"),
                                )
                            }
                        }

                        Text("Currency: $currency · For ${g.name}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }

                // R8 Payment details card: Method chips, Date, Note, Wallet/account, Receipt attach
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Payment method", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("upi" to "UPI", "cash" to "Cash", "other" to "Other").forEach { (key, label) ->
                                androidx.compose.material3.FilterChip(
                                    selected = selectedMethod == key,
                                    onClick = { selectedMethod = key },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("settle_method_$key"),
                                )
                            }
                        }

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val parsed = runCatching { LocalDate.parse(settleDate) }.getOrDefault(LocalDate.now())
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            settleDate = LocalDate.of(y, m + 1, d).toString()
                                        },
                                        parsed.year,
                                        parsed.monthValue - 1,
                                        parsed.dayOfMonth,
                                    ).show()
                                }
                                .padding(vertical = 4.dp)
                                .testTag("settle_date_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Date", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                            Text(settleDate, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        }

                        AppleHairlineDivider()

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Wallet / account", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                            val w = linkedWallet
                            Text(
                                if (w != null) "${w.name} (${sharedMoney(w.currency, w.openingBalance)})" else "Default hub wallet",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                        }

                        androidx.compose.material3.OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it },
                            label = { Text("Note (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settle_note_input"),
                        )

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    receiptPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                                .testTag("settle_receipt_row")
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Receipt / screenshot", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    if (receiptName.isNotBlank()) "Attached: $receiptName" else "Optional proof of payment",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                if (receiptName.isNotBlank()) "Change" else "Attach",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.success,
                            )
                        }
                    }
                }

                // Action card: Pay with UPI (when you owe someone) + Record as received/paid + Remind
                AppleGroupedCard {
                    Column {
                        if (fromPerson.isMe && !toPerson.isMe) {
                            val hasUpi = !payeeContact?.upiId.isNullOrBlank()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (hasUpi && parsedAmount > 0.0) {
                                            val uri = UpiIntentHelper.buildUpiUri(
                                                upiId = payeeContact!!.upiId.orEmpty(),
                                                payeeName = toPerson.name,
                                                amount = parsedAmount,
                                                currency = currency,
                                                note = "${g.name} settle",
                                            )
                                            UpiIntentHelper.launchUpiPay(context, uri).onSuccess {
                                                pendingUpiJson = com.ezfinance.app.ui.feature.shared.encodePendingUpiJson(
                                                    PendingUpiReturn(
                                                        title = "Paid ${toPerson.name}",
                                                        amount = parsedAmount,
                                                        currency = currency,
                                                        counterpartyName = toPerson.name,
                                                        groupId = groupId,
                                                        fromUserId = fromPerson.key,
                                                        toUserId = toPerson.key,
                                                        onConfirmRecord = {},
                                                    ),
                                                )
                                            }
                                        } else {
                                            Toast.makeText(context, "Add ${toPerson.name}'s UPI ID in People to pay directly.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .testTag("settle_pay_upi_row")
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.success.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SharedIcons.Banknote, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Pay with UPI", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (hasUpi) "Opens your UPI app to pay ${payeeContact!!.upiId}"
                                        else "Add a UPI ID to ${toPerson.name} in People",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                            AppleHairlineDivider(startInset = 54.dp)
                        }

                        // Record as received / paid
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isBusy && parsedAmount > 0.0) { recordPayment("cash") }
                                .testTag("settle_record_cash_row")
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.success.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(SharedIcons.Banknote, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (fromPerson.isMe) "Record as paid $formattedAmount"
                                    else "Record as received $formattedAmount",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "Cash or any other way, outside EZfinance",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(SharedIcons.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }

                        if (!fromPerson.isMe && toPerson.isMe) {
                            AppleHairlineDivider(startInset = 54.dp)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { showReminder = true }
                                    .testTag("settle_remind_row")
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.success.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SharedIcons.Bell, contentDescription = null, tint = colors.success, modifier = Modifier.size(20.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Waiting on ${fromPerson.name}?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("Send a friendly reminder", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                }
                                Text(
                                    "Remind",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                    modifier = Modifier.padding(horizontal = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Sticky bottom buttons
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.background)
                    .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val canSave = !isBusy && parsedAmount > 0.0 && fromPerson.key != toPerson.key
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .applePressClickable(enabled = canSave, pressedScale = 0.97f) { recordPayment(selectedMethod) }
                        .testTag("settle_mark_settled_button")
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (canSave) colors.success else colors.success.copy(alpha = 0.4f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(1.8.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(SharedIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isBusy) "Saving…" else "Mark as settled ($formattedAmount)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                TextButton(onClick = onBack, modifier = Modifier.testTag("settle_not_now_button")) {
                    Text("Not now", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showFromPicker) {
        ParticipantPickerSheet(
            title = "Who is paying?",
            participants = participants,
            onDismiss = { showFromPicker = false },
            onPick = { picked ->
                fromKey = picked.key
                if (toKey == picked.key) {
                    toKey = participants.firstOrNull { it.key != picked.key }?.key ?: picked.key
                }
                showFromPicker = false
            },
        )
    }

    if (showToPicker) {
        ParticipantPickerSheet(
            title = "Who gets paid?",
            participants = participants,
            onDismiss = { showToPicker = false },
            onPick = { picked ->
                toKey = picked.key
                if (fromKey == picked.key) {
                    fromKey = participants.firstOrNull { it.key != picked.key }?.key ?: picked.key
                }
                showToPicker = false
            },
        )
    }

    if (showReminder && g != null) {
        SendReminderSheet(
            personName = fromPerson.name,
            groupName = g.name,
            amountFormatted = formattedAmount,
            phoneNumber = payerContact?.phone,
            onDismiss = { showReminder = false },
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text("How settling works", fontWeight = FontWeight.Bold) },
            text = {
                Text("Recording a payment updates everyone's balance right away. Payments are tracked separately from group spending so your expense totals stay accurate.")
            },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) { Text("Got it", color = colors.success, fontWeight = FontWeight.Bold) }
            },
        )
    }

    UpiReturnConfirmDialog(
        pending = pendingUpi,
        onConfirm = {
            val action = pendingUpi
            pendingUpiJson = ""
            action?.onConfirmRecord?.invoke()
        },
        onDismiss = { pendingUpiJson = "" },
    )
}

private fun SHARED_CURRENCIES_SYMBOL(code: String): String =
    com.ezfinance.app.ui.feature.shared.SHARED_CURRENCIES.firstOrNull { it.code.equals(code, ignoreCase = true) }?.symbol ?: code

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParticipantPickerSheet(
    title: String,
    participants: List<SettleParticipant>,
    onDismiss: () -> Unit,
    onPick: (SettleParticipant) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
            participants.forEachIndexed { idx, p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(p) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SharedAvatarCircle(name = p.name, sizeDp = 40)
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = scheme.onSurface)
                }
                if (idx < participants.lastIndex) AppleHairlineDivider(startInset = 52.dp)
            }
        }
    }
}
