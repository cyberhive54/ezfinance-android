package com.ezfinance.app.ui.feature.bills

import com.ezfinance.app.ui.common.ezSheetContainerColor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.BILL_NO_IMAGE_URI
import com.ezfinance.app.data.repository.ContactSummary
import com.ezfinance.app.data.repository.extractBillMeta
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDatePickerDialog
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.CameraIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.ui.feature.pro.CapReadOnlyNotice
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.readOnlyCapIds
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.net.URL

@Composable
internal fun BillRemoteImage(
    url: String,
    modifier: Modifier,
    scale: ContentScale = ContentScale.Crop,
    zoomable: Boolean = false,
) {
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var zoom by remember(url) { mutableFloatStateOf(1f) }
    var offsetX by remember(url) { mutableFloatStateOf(0f) }
    var offsetY by remember(url) { mutableFloatStateOf(0f) }

    LaunchedEffect(url, attempt) {
        if (url == BILL_NO_IMAGE_URI || url.isBlank()) {
            bitmap = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        bitmap = withContext(Dispatchers.IO) {
            when {
                url.startsWith("file://", ignoreCase = true) -> runCatching {
                    val file = File(URI(url))
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                }.getOrNull()
                safeViewerUrl(url) -> runCatching {
                    URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                else -> null
            }
        }
        loading = false
    }

    val boxMod = if (zoomable) {
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
            .pointerInput(url) {
                detectTapGestures(
                    onDoubleTap = {
                        if (zoom > 1.1f) {
                            zoom = 1f; offsetX = 0f; offsetY = 0f
                        } else {
                            zoom = 2.2f
                        }
                    },
                )
            }
            .pointerInput(url) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val nextZoom = (zoom * zoomChange).coerceIn(1f, 4f)
                    zoom = nextZoom
                    if (nextZoom > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
    } else {
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
    }

    Box(boxMod, contentAlignment = Alignment.Center) {
        val image = bitmap
        when {
            url == BILL_NO_IMAGE_URI || url.isBlank() -> Icon(
                ReceiptIcon,
                contentDescription = "Bill placeholder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp),
            )
            loading -> Text(
                "Loading…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            image != null -> Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Bill image",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (zoomable) {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offsetX
                            translationY = offsetY
                        }
                    },
                contentScale = scale,
            )
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Image unavailable",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { attempt += 1 }) { Text("Retry") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BillDrawerSheet(state: BillsUiState, viewModel: BillsViewModel) {
    val access = LocalEffectiveAccess.current
    val readOnlyIds = remember(state.bills, access) {
        readOnlyCapIds(
            access,
            CapKind.BILLS,
            state.bills.sortedBy { it.createdAt }.map { it.id },
        )
    }
    when (val drawer = state.drawer) {
        is BillDrawer.Delete -> {
            val bill = state.bills.firstOrNull { it.id == drawer.id }
            AppleConfirmModal(
                title = "Delete bill?",
                message = "The bill \"${bill?.billNumber ?: "this record"}\" is removed from your vault. Attachment audit history stays safe.",
                confirmLabel = "Delete bill",
                destructive = true,
                busy = state.isSaving,
                onConfirm = { viewModel.delete(drawer.id, "Deleted from bills vault") },
                onDismiss = viewModel::closeDrawer,
            )
            return
        }
        is BillDrawer.MarkPaidPrompt -> {
            val bill = state.bills.firstOrNull { it.id == drawer.id }
            if (bill != null) {
                MarkBillPaidModal(bill = bill, state = state, viewModel = viewModel)
                return
            }
        }
        BillDrawer.None -> return
        else -> Unit
    }

    ModalBottomSheet(
        onDismissRequest = viewModel::closeDrawer,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            when (val drawer = state.drawer) {
                BillDrawer.Create, is BillDrawer.Edit -> BillFormSheet(state, viewModel)
                is BillDrawer.View -> {
                    val bill = state.bills.firstOrNull { it.id == drawer.id }
                    if (bill != null) {
                        BillDetailSheet(
                            bill = bill,
                            state = state,
                            viewModel = viewModel,
                            isReadOnly = bill.id in readOnlyIds,
                        )
                    }
                }
                is BillDrawer.ViewAttachment -> {
                    val att = state.transactionAttachments.firstOrNull { it.id == drawer.id }
                    if (att != null) AttachmentDetailSheet(att, state.transactions, viewModel::closeDrawer)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun BillFormSheet(state: BillsUiState, viewModel: BillsViewModel) {
    val context = LocalContext.current
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val isEdit = state.drawer is BillDrawer.Edit

    var showContactPicker by remember { mutableStateOf(false) }
    var showTxPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }
    var customFolder by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        if (bytes != null) viewModel.pickAndSaveImage(context, bytes, mime)
    }

    val selectedContact = state.contacts.firstOrNull { it.contact.id == state.contactId }?.contact
    val selectedTx = state.transactions.firstOrNull { it.id == state.transactionId }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = if (isEdit) "Edit bill" else "Add bill or invoice",
            subtitle = "Saved offline automatically; syncs online when connected.",
            onClose = viewModel::closeDrawer,
        )

        if (state.imageUrl.isNotBlank() && state.imageUrl != BILL_NO_IMAGE_URI) {
            BillRemoteImage(
                url = state.imageUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                scale = ContentScale.Crop,
            )
        }
        AppleSecondaryButton(
            text = when {
                state.isUploadingImage -> "Processing image…"
                state.imageUrl.isNotBlank() -> "Replace bill image"
                else -> "Choose bill image (optional)"
            },
            enabled = !state.isUploadingImage,
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            modifier = Modifier.testTag("bill_pick_image_btn"),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Payment status",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AppleSegmentedControl(
                options = listOf("unpaid" to "Unpaid", "paid" to "Paid"),
                selected = if (state.status == "paid") ("paid" to "Paid") else ("unpaid" to "Unpaid"),
                onSelect = { viewModel.onStatus(it.first) },
                label = { it.second },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Folder",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            EZPillRow(
                options = state.allFolders,
                selected = state.folder,
                onSelect = viewModel::onFolder,
                label = { it },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                EZField(
                    label = "Or custom folder",
                    value = customFolder,
                    onValueChange = { customFolder = it },
                    placeholder = "e.g. Taxes",
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        val trimmed = customFolder.trim()
                        if (trimmed.isNotBlank()) {
                            viewModel.onFolder(trimmed)
                            customFolder = ""
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Use") }
            }
        }

        EZField(
            label = "Bill / Invoice number",
            value = state.billNumber,
            onValueChange = viewModel::onBillNumber,
            placeholder = "e.g. INV-2026-04",
        )
        EZField(
            label = "Amount",
            value = state.amount,
            onValueChange = viewModel::onAmount,
            placeholder = "0.00",
            error = state.formError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanningDropdownField(
                label = "Bill date",
                valueText = state.billDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = "Pick date",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { pickingDateFor = "bill" },
                modifier = Modifier.weight(1f),
            )
            PlanningDropdownField(
                label = "Due date (optional)",
                valueText = state.dueDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                placeholder = "None",
                trailingIcon = Icons.Filled.DateRange,
                onClick = { pickingDateFor = "due" },
                modifier = Modifier.weight(1f),
            )
        }

        PlanningDropdownField(
            label = "Contact (optional)",
            valueText = selectedContact?.name.orEmpty(),
            placeholder = "None",
            onClick = { showContactPicker = true },
        )

        PlanningDropdownField(
            label = "Linked transaction (optional)",
            valueText = selectedTx?.let { "${it.description.ifBlank { "Transaction" }} · ${money(it.currency, it.amount, prefs)}" }.orEmpty(),
            placeholder = "None",
            onClick = { showTxPicker = true },
        )

        EZField(
            label = "Notes (optional)",
            value = state.notes,
            onValueChange = viewModel::onNotes,
            placeholder = "Merchant or billing notes…",
        )

        state.formError?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.destructive)
        }

        EZButton(
            text = if (state.isSaving) "Saving…" else if (isEdit) "Save changes" else "Save bill",
            onClick = viewModel::save,
            enabled = !state.isSaving && !state.isUploadingImage,
            modifier = Modifier.testTag("bill_save_btn"),
        )
        AppleSecondaryButton(text = "Cancel", onClick = viewModel::closeDrawer, enabled = !state.isSaving)
        Spacer(Modifier.height(10.dp))
    }

    if (showContactPicker) {
        BillContactPickerSheet(
            contacts = state.contacts,
            selectedId = state.contactId,
            onDismiss = { showContactPicker = false },
            onSelect = { id ->
                viewModel.onContactId(id.orEmpty())
                showContactPicker = false
            },
        )
    }

    if (showTxPicker) {
        BillTransactionPickerSheet(
            transactions = state.transactions.take(60),
            selectedId = state.transactionId,
            onDismiss = { showTxPicker = false },
            onSelect = { id ->
                viewModel.onTransactionId(id.orEmpty())
                showTxPicker = false
            },
        )
    }

    pickingDateFor?.let { target ->
        AppleDatePickerDialog(
            initialDateIso = if (target == "bill") state.billDate else state.dueDate,
            onDismiss = { pickingDateFor = null },
            onConfirm = { picked ->
                if (target == "bill") viewModel.onBillDate(picked) else viewModel.onDueDate(picked)
                pickingDateFor = null
            },
            onClear = if (target == "due") {
                { viewModel.onDueDate("") }
            } else null,
        )
    }
}

@Composable
private fun BillDetailSheet(
    bill: BillRow,
    state: BillsUiState,
    viewModel: BillsViewModel,
    isReadOnly: Boolean = false,
) {
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val meta = extractBillMeta(bill.notes)
    val isPaid = meta.status == "paid"
    val isOverdue = !isPaid && !meta.dueDate.isNullOrBlank() && meta.dueDate < state.today
    val contactName = bill.contactId?.let { state.contactNames[it] }
    val linkedTx = meta.transactionId?.let { id -> state.transactions.firstOrNull { it.id == id } }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppleSheetHeader(
            title = bill.billNumber?.takeIf { it.isNotBlank() } ?: "${meta.folder} bill",
            subtitle = listOfNotNull(
                meta.folder,
                bill.billDate?.let { formatDateIso(it, prefs) },
            ).joinToString(" · "),
            onClose = viewModel::closeDrawer,
        )

        if (isReadOnly) {
            CapReadOnlyNotice(modifier = Modifier.testTag("bill_read_only_notice"))
        }

        if (bill.imageUrl != BILL_NO_IMAGE_URI && bill.imageUrl.isNotBlank()) {
            BillRemoteImage(
                url = bill.imageUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp),
                scale = ContentScale.Fit,
                zoomable = true,
            )
            Text(
                "Pinch or double-tap image to zoom",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AppleHeroCard(
            accentColor = when {
                isPaid -> colors.success
                isOverdue -> colors.destructive
                else -> colors.warning
            },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Amount", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        bill.billAmount?.let { formatAmount(it, prefs) } ?: "—",
                        style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                    )
                }
                AppleStatusPill(
                    text = when {
                        isPaid -> "Paid"
                        isOverdue -> "Overdue"
                        else -> "Unpaid"
                    },
                    color = when {
                        isPaid -> colors.success
                        isOverdue -> colors.destructive
                        else -> colors.warning
                    },
                    backgroundColor = when {
                        isPaid -> colors.success.copy(alpha = 0.14f)
                        isOverdue -> colors.destructive.copy(alpha = 0.14f)
                        else -> colors.warning.copy(alpha = 0.14f)
                    },
                )
            }
            if (!meta.dueDate.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Due ${formatDateIso(meta.dueDate, prefs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isOverdue) colors.destructive else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!contactName.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Contact: $contactName", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (linkedTx != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "Linked transaction: ${linkedTx.description.ifBlank { "Payment" }} (${money(linkedTx.currency, linkedTx.amount, prefs)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (meta.cleanNotes.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(meta.cleanNotes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (!isPaid && !isReadOnly) {
            EZButton(
                text = "Mark as Paid",
                onClick = { viewModel.requestMarkPaid(bill) },
            )
        }

        AppleGroupedList {
            if (!isReadOnly) {
                AppleListRow(
                    title = "Edit bill",
                    leading = { AppleIconBadge(icon = EditIcon) },
                    showChevron = true,
                    onClick = { viewModel.openEdit(bill) },
                )
                AppleHairlineDivider()
            }
            AppleListRow(
                title = "Delete bill",
                titleColor = colors.destructive,
                leading = {
                    AppleIconBadge(
                        icon = TrashIcon,
                        tint = colors.destructive,
                        containerColor = colors.destructive.copy(alpha = 0.12f),
                    )
                },
                onClick = { viewModel.openDelete(bill.id) },
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AttachmentDetailSheet(
    attachment: AttachmentRow,
    transactions: List<TransactionRow>,
    onClose: () -> Unit,
) {
    val prefs = LocalFormatPreferences.current
    val tx = transactions.firstOrNull { it.id == attachment.entityId }
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSheetHeader(
            title = tx?.description?.ifBlank { "Transaction receipt" } ?: "Transaction receipt",
            subtitle = tx?.let { "${formatDateIso(it.date, prefs)} · ${money(it.currency, it.amount, prefs)}" },
            onClose = onClose,
        )
        BillRemoteImage(
            url = attachment.url,
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
            scale = ContentScale.Fit,
            zoomable = true,
        )
        AppleSecondaryButton(text = "Close", onClick = onClose)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MarkBillPaidModal(
    bill: BillRow,
    state: BillsUiState,
    viewModel: BillsViewModel,
) {
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    val selectedWallet = state.wallets.firstOrNull { it.id == state.payWalletId }
    var showWalletPicker by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!state.isSaving) viewModel.closeDrawer() }) {
        GlassDialog(Modifier.widthIn(max = 400.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Mark bill as Paid?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onSurface,
                )
                Text(
                    text = "Amount: ${bill.billAmount?.let { formatAmount(it, prefs) } ?: "—"}. Optionally log this expense on one of your wallets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Log wallet expense",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Switch(
                        checked = state.logExpenseOnPaid,
                        onCheckedChange = viewModel::onLogExpenseOnPaid,
                    )
                }
                if (state.logExpenseOnPaid) {
                    PlanningDropdownField(
                        label = "Wallet",
                        valueText = selectedWallet?.let { "${it.name} (${money(it.currency, it.balance, prefs)})" }.orEmpty(),
                        placeholder = "Choose wallet",
                        onClick = { showWalletPicker = true },
                    )
                }
                state.formError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.destructive)
                }
                EZButton(
                    text = if (state.isSaving) "Saving…" else if (state.logExpenseOnPaid && selectedWallet != null) "Mark Paid & Log" else "Mark Paid",
                    enabled = !state.isSaving && (!state.logExpenseOnPaid || selectedWallet != null),
                    onClick = { viewModel.confirmMarkPaid(bill) },
                )
                AppleSecondaryButton(
                    text = "Cancel",
                    enabled = !state.isSaving,
                    onClick = viewModel::closeDrawer,
                )
            }
        }
    }

    if (showWalletPicker) {
        BillWalletPickerSheet(
            wallets = state.wallets.filter { it.isActive },
            selectedId = state.payWalletId,
            onDismiss = { showWalletPicker = false },
            onSelect = {
                viewModel.onPayWalletId(it.id)
                showWalletPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillWalletPickerSheet(
    wallets: List<Account>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (Account) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Pay from wallet", onClose = onDismiss)
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    items(wallets, key = { it.id }) { wallet ->
                        AppleListRow(
                            title = wallet.name,
                            subtitle = money(wallet.currency, wallet.balance, prefs),
                            leading = { AppleIconBadge(icon = WalletIcon, tint = colors.accentStrong, containerColor = colors.accentSoft) },
                            trailing = if (wallet.id == selectedId) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(wallet) },
                        )
                        if (wallet.id != wallets.lastOrNull()?.id) AppleHairlineDivider(startInset = 64.dp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillContactPickerSheet(
    contacts: List<ContactSummary>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, contacts) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) contacts else contacts.filter { it.contact.name.lowercase().contains(needle) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Link contact", onClose = onDismiss)
            EZField("Search", query, { query = it }, placeholder = "Search contacts…")
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    item(key = "none") {
                        AppleListRow(
                            title = "None",
                            trailing = if (selectedId.isBlank()) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(null) },
                        )
                    }
                    items(filtered, key = { it.contact.id }) { item ->
                        AppleHairlineDivider(startInset = 64.dp)
                        AppleListRow(
                            title = item.contact.name,
                            leading = { AppleIconBadge(icon = PersonIcon) },
                            trailing = if (item.contact.id == selectedId) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(item.contact.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillTransactionPickerSheet(
    transactions: List<TransactionRow>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, transactions) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) transactions
        else transactions.filter { it.description.lowercase().contains(needle) || it.date.contains(needle) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Link transaction", onClose = onDismiss)
            EZField("Search", query, { query = it }, placeholder = "Search recent transactions…")
            AppleGroupedList {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    item(key = "none") {
                        AppleListRow(
                            title = "None",
                            trailing = if (selectedId.isBlank()) {
                                { Icon(Icons.Filled.Check, contentDescription = "Selected", tint = colors.accentStrong, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = { onSelect(null) },
                        )
                    }
                    items(filtered, key = { it.id }) { tx ->
                        AppleHairlineDivider(startInset = 16.dp)
                        AppleListRow(
                            title = tx.description.ifBlank { "Transaction" },
                            subtitle = formatDateIso(tx.date, prefs),
                            trailing = {
                                Text(
                                    money(tx.currency, tx.amount, prefs),
                                    style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            onClick = { onSelect(tx.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
