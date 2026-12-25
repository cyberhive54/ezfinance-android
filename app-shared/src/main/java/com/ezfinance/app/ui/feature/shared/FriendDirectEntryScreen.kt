package com.ezfinance.app.ui.feature.shared

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ContactInput
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.directContactId
import com.ezfinance.app.data.repository.isDirectGroup
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Full-screen **Add / Edit 1-on-1 Direct Friend Entry** page (matching `GroupAddExpenseScreen`).
 * Supports direction (`I gave` / `I got`), amount, currency picker, note, date picker, time picker,
 * and zero-permission Photo Picker receipt attachment (with preview, replace, and remove).
 */
@Composable
fun FriendDirectEntryScreen(
    contactKey: String,
    existingGroupId: String = "",
    existingExpenseId: String = "",
    initialIGave: Boolean = true,
    onBack: () -> Unit,
    onSaved: (groupId: String, expenseId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val fmt = LocalFormatPreferences.current
    val currentUserId = remember { OfflineRuntime.activeUserId() }
    val groupsRepo = remember { GroupsRepository() }
    val isEditing = existingExpenseId.isNotBlank()

    var isLoading by remember { mutableStateOf(true) }
    var contactSummary by remember { mutableStateOf<ContactSummary?>(null) }
    var resolvedName by remember { mutableStateOf("Friend") }
    var resolvedGroupId by remember { mutableStateOf(existingGroupId) }

    var iGave by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialIGave) }
    var amountText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var currency by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(fmt.defaultCurrency.uppercase().ifBlank { "INR" }) }
    var note by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var dateIso by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var timeIso by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalTime.now().withSecond(0).withNano(0).toString()) }
    var date by remember { mutableStateOf(runCatching { LocalDate.parse(dateIso) }.getOrDefault(LocalDate.now())) }
    var time by remember { mutableStateOf(runCatching { LocalTime.parse(timeIso) }.getOrDefault(LocalTime.now().withSecond(0).withNano(0))) }
    LaunchedEffect(date) { dateIso = date.toString() }
    LaunchedEffect(time) { timeIso = time.toString() }

    var existingReceiptPath by remember { mutableStateOf<String?>(null) }
    var newReceiptPath by remember { mutableStateOf<String?>(null) }
    var newReceiptMime by remember { mutableStateOf("image/jpeg") }
    var newReceiptBytes by remember { mutableLongStateOf(0L) }
    var removeReceipt by remember { mutableStateOf(false) }

    var showCurrencyPicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pendingPickUri by remember { mutableStateOf<Uri?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pendingPickUri = uri
    }
    LaunchedEffect(pendingPickUri) {
        val uri = pendingPickUri ?: return@LaunchedEffect
        groupsRepo.saveReceiptFromUri(context, uri).fold(
            onSuccess = { (path, mime, bytes) ->
                newReceiptPath = path
                newReceiptMime = mime
                newReceiptBytes = bytes
                removeReceipt = false
            },
            onFailure = { err ->
                Toast.makeText(context, err.message ?: "Could not attach photo", Toast.LENGTH_SHORT).show()
            },
        )
        pendingPickUri = null
    }

    LaunchedEffect(contactKey, existingGroupId, existingExpenseId) {
        val contacts = ContactsRepository().load().getOrNull()?.contacts.orEmpty()
        val groups = groupsRepo.load().getOrDefault(emptyList()).filterNot { it.archived }
        val cleanKey = contactKey.trim()
        val mResolvedName = if (cleanKey.startsWith("m-")) {
            val mKey = cleanKey.removePrefix("m-")
            groups.flatMap { it.members }.firstOrNull { (it.userId ?: it.id) == mKey }?.displayName
        } else {
            null
        }
        val byContact = when {
            cleanKey.startsWith("c-") -> contacts.firstOrNull { it.contact.id == cleanKey.removePrefix("c-") }
            cleanKey.startsWith("m-") -> {
                val mKey = cleanKey.removePrefix("m-")
                val memberRow = groups.flatMap { it.members }
                    .firstOrNull { (it.userId ?: it.id) == mKey }
                val localContactId = if (memberRow != null && OfflineRuntime.isInitialized) {
                    OfflineRuntime.engine.listGroupMemberMaps(currentUserId)
                        .firstOrNull { it.groupMemberId == memberRow.id }?.localContactId
                } else {
                    null
                }
                contacts.firstOrNull {
                    (localContactId != null && it.contact.id == localContactId) ||
                        (!mResolvedName.isNullOrBlank() && it.contact.name.equals(mResolvedName.trim(), ignoreCase = true))
                }
            }
            else -> contacts.firstOrNull {
                it.contact.id == cleanKey || it.contact.name.equals(cleanKey.removePrefix("name:"), ignoreCase = true)
            }
        }
        contactSummary = byContact
        resolvedName = when {
            byContact != null -> byContact.contact.name
            cleanKey.startsWith("name:") -> cleanKey.removePrefix("name:")
            !mResolvedName.isNullOrBlank() -> mResolvedName
            else -> "Friend"
        }

        val cId = byContact?.contact?.id
        val directGroup = groups.firstOrNull { g ->
            (existingGroupId.isNotBlank() && g.id == existingGroupId) ||
                (g.isDirectGroup() && ((cId != null && g.directContactId() == cId) || g.name.equals(resolvedName.trim(), ignoreCase = true)))
        }
        if (directGroup != null) {
            resolvedGroupId = directGroup.id
        }

        if (isEditing && directGroup != null) {
            val exp = directGroup.expenses.firstOrNull { it.id == existingExpenseId }
            if (exp != null) {
                iGave = exp.payerUserId == currentUserId
                currency = exp.currency.trim().uppercase().ifBlank { fmt.defaultCurrency.uppercase().ifBlank { "INR" } }
                amountText = formatEditableAmount(exp.amount, currency)
                note = exp.notes?.takeIf { it.isNotBlank() } ?: exp.title
                date = parseExpenseDate(exp.date)
                time = parseExpenseTime(exp.date) ?: LocalTime.now().withSecond(0).withNano(0)
                val atts = groupsRepo.listExpenseAttachments(exp.id)
                existingReceiptPath = atts.lastOrNull()?.url?.takeIf { it.isNotBlank() }
            }
        } else {
            // Default currency: last used with this friend -> Settings default
            val lastDirectCurrency = directGroup?.expenses?.maxByOrNull { it.date }?.currency
            val contactCurrency = byContact?.currency?.takeIf { it.isNotBlank() }
            currency = (lastDirectCurrency ?: contactCurrency ?: fmt.defaultCurrency)
                .trim().uppercase().ifBlank { "INR" }
        }
        isLoading = false
    }

    val activeReceiptPath = newReceiptPath ?: if (removeReceipt) null else existingReceiptPath
    val previewBitmap = remember(activeReceiptPath) {
        activeReceiptPath?.let { path ->
            runCatching {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }.getOrNull()
        }
    }

    val parsedAmount = amountText.trim().replace(",", "").toDoubleOrNull() ?: 0.0
    val isConnected = contactSummary?.linkDetails != null

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("direct_entry_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (isEditing) "Edit 1-on-1 entry" else "New 1-on-1 entry",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    "With $resolvedName",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        if (isLoading) {
            Box(Modifier.padding(spacing.pageMargin)) { EZSkeleton(rows = 5) }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Direction switcher
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                        .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        true to "I gave",
                        false to "I got",
                    ).forEach { (gaveFlag, label) ->
                        val selected = iGave == gaveFlag
                        val tint = if (gaveFlag) colors.success else colors.warning
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) tint else Color.Transparent)
                                .clickable { iGave = gaveFlag }
                                .testTag(if (gaveFlag) "direct_entry_dir_gave" else "direct_entry_dir_got")
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else scheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Amount + currency card
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.accentSoft)
                                    .clickable { showCurrencyPicker = true }
                                    .testTag("direct_entry_currency_button")
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${sharedCurrencySymbol(currency)} $currency",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentStrong,
                                )
                            }
                            EZField(
                                label = "Amount (${sharedCurrencySymbol(currency)})",
                                value = amountText,
                                onValueChange = { amountText = it; errorMessage = null },
                                placeholder = "500",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("direct_entry_amount_input"),
                            )
                        }
                        EZField(
                            label = "Note or title (optional)",
                            value = note,
                            onValueChange = { note = it },
                            placeholder = if (iGave) "Cash lent, dinner, tickets…" else "Cash received, payback…",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("direct_entry_note_input"),
                        )
                    }
                }

                // Date & Time card
                AppleGroupedCard {
                    Column {
                        val today = LocalDate.now()
                        val dateLabel = when (date) {
                            today -> "Today, ${date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))}"
                            today.minusDays(1) -> "Yesterday, ${date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))}"
                            else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale))
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                                        date.year,
                                        date.monthValue - 1,
                                        date.dayOfMonth,
                                    ).show()
                                }
                                .testTag("direct_entry_date_row")
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Date", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                dateLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }
                        AppleHairlineDivider()
                        val timeLabel = time.format(DateTimeFormatter.ofPattern("h:mm a", locale))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    TimePickerDialog(
                                        context,
                                        { _, h, min -> time = LocalTime.of(h, min) },
                                        time.hour,
                                        time.minute,
                                        false,
                                    ).show()
                                }
                                .testTag("direct_entry_time_row")
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Time", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(
                                timeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }
                    }
                }

                // Attachment card
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                                .testTag("direct_entry_receipt_row"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Receipt or photo", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (isConnected) "Saved privately on this device" else "Saved on this device only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                when {
                                    newReceiptPath != null -> "Replace (${newReceiptBytes / 1024} KB)"
                                    activeReceiptPath != null -> "Replace"
                                    else -> "Attach"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentStrong,
                            )
                        }

                        if (activeReceiptPath != null) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(scheme.surfaceVariant.copy(alpha = 0.5f)),
                            ) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap.asImageBitmap(),
                                        contentDescription = "Receipt attachment preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(90.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "Receipt attached (preview unavailable)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        newReceiptPath = null
                                        removeReceipt = true
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(48.dp)
                                        .testTag("direct_entry_remove_receipt_button"),
                                ) {
                                    Box(
                                        Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.Black.copy(alpha = 0.65f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove attachment",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                errorMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.destructive)
                }
                Spacer(Modifier.height(6.dp))
            }

            // Sticky bottom save button
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.background)
                    .padding(horizontal = spacing.pageMargin, vertical = 14.dp),
            ) {
                val btnText = when {
                    isSaving -> "Saving…"
                    isEditing && parsedAmount > 0.0 -> "Update (${sharedMoney(currency, parsedAmount)})"
                    isEditing -> "Update entry"
                    parsedAmount > 0.0 -> "Save ${if (iGave) "I gave" else "I got"} (${sharedMoney(currency, parsedAmount)})"
                    else -> if (iGave) "Save I gave" else "Save I got"
                }
                EZButton(
                    text = btnText,
                    enabled = !isSaving,
                    onClick = {
                        if (isSaving) return@EZButton
                        val amt = amountText.trim().replace(",", "").toDoubleOrNull()
                        if (amt == null || amt <= 0.0) {
                            errorMessage = "Enter a valid amount greater than 0"
                            return@EZButton
                        }
                        isSaving = true
                        errorMessage = null
                        scope.launch {
                            val contactId = contactSummary?.contact?.id ?: runCatching {
                                val existing = ContactsRepository().load().getOrNull()?.contacts.orEmpty()
                                    .firstOrNull { it.contact.name.equals(resolvedName.trim(), ignoreCase = true) }
                                existing?.contact?.id
                                    ?: ContactsRepository().create(ContactInput(name = resolvedName)).getOrThrow().contact.id
                            }.getOrElse {
                                isSaving = false
                                errorMessage = it.message ?: "Could not save contact"
                                return@launch
                            }
                            val storedDateTime = formatExpenseDateTimeValue(date, time)
                            val result = withContext(Dispatchers.IO) {
                                groupsRepo.recordDirectEntry(
                                    contactId = contactId,
                                    friendName = resolvedName,
                                    currency = currency,
                                    amount = amt,
                                    iGave = iGave,
                                    note = note.trim(),
                                    date = storedDateTime,
                                    existingExpenseId = existingExpenseId.takeIf { it.isNotBlank() },
                                    existingGroupId = resolvedGroupId.takeIf { it.isNotBlank() },
                                    receiptLocalPath = newReceiptPath,
                                    receiptMime = newReceiptMime,
                                    receiptBytes = newReceiptBytes,
                                    removeReceipt = removeReceipt,
                                )
                            }
                            isSaving = false
                            result.fold(
                                onSuccess = { (gid, eid) ->
                                    Toast.makeText(
                                        context,
                                        if (isEditing) "Entry updated" else if (iGave) "Saved I gave" else "Saved I got",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    onSaved(gid, eid)
                                },
                                onFailure = { err ->
                                    errorMessage = err.message ?: "Could not save entry"
                                },
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("direct_entry_save_button"),
                )
            }
        }
    }

    if (showCurrencyPicker) {
        CurrencyPickerSheet(
            selectedCode = currency,
            onDismiss = { showCurrencyPicker = false },
            onSelect = { picked ->
                currency = picked
                showCurrencyPicker = false
            },
        )
    }
}

private fun formatEditableAmount(amount: Double, currency: String): String {
    val bd = CurrencySpec.quantize(BigDecimal.valueOf(amount), currency).stripTrailingZeros()
    return bd.toPlainString()
}
