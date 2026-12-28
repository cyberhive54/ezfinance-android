package com.ezfinance.app.ui.feature.transactions

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ezfinance.app.data.capture.VoiceParse
import com.ezfinance.app.data.local.AttachmentStorageService
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.repository.TransactionItem
import com.ezfinance.app.data.repository.TransactionReceiptMeta
import com.ezfinance.app.data.repository.TransferSummaryItem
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
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.BankIcon
import com.ezfinance.app.ui.common.CameraIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EditIcon
import com.ezfinance.app.ui.common.GlassPill
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PlanningDropdownField
import com.ezfinance.app.ui.common.ReceiptIcon
import com.ezfinance.app.ui.common.SwapIcon
import com.ezfinance.app.ui.common.TagIcon
import com.ezfinance.app.ui.common.TrashIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.planningIconForKey
import com.ezfinance.app.ui.common.resolvePlanningColor
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.net.URL
import java.time.LocalDate

@Composable
internal fun TransactionReceiptImage(
    localPath: String?,
    receiptMeta: TransactionReceiptMeta? = null,
    modifier: Modifier = Modifier,
    zoomable: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    var bitmap by remember(localPath, receiptMeta) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(localPath, receiptMeta) { mutableStateOf(true) }
    var attempt by remember(localPath, receiptMeta) { mutableIntStateOf(0) }
    var zoom by remember(localPath, receiptMeta) { mutableFloatStateOf(1f) }
    var offsetX by remember(localPath, receiptMeta) { mutableFloatStateOf(0f) }
    var offsetY by remember(localPath, receiptMeta) { mutableFloatStateOf(0f) }

    LaunchedEffect(localPath, receiptMeta, attempt) {
        loading = true
        bitmap = withContext(Dispatchers.IO) {
            val candidatePath = localPath?.takeIf { it.isNotBlank() }
                ?: receiptMeta?.let { meta ->
                    AttachmentStorageService.resolveDisplayPathOrUrl(
                        attachment = AttachmentRow(
                            id = meta.attachmentId,
                            userId = "",
                            folder = "transactions",
                            publicId = "",
                            url = meta.url,
                            resourceType = "image",
                            mimeType = meta.mimeType,
                            bytes = meta.bytes,
                            entityType = "transaction",
                            entityId = meta.entityId,
                            storageProvider = meta.storageProvider,
                            objectPath = meta.objectPath,
                        ),
                        localState = meta.localFilePath?.let { path ->
                            com.ezfinance.app.data.model.LocalAttachmentStateRow(
                                attachmentId = meta.attachmentId,
                                localFilePath = path,
                            )
                        },
                    )
                }
            when {
                candidatePath.isNullOrBlank() -> null
                candidatePath.startsWith("file://", ignoreCase = true) -> runCatching {
                    val file = File(URI(candidatePath))
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                }.getOrNull()
                candidatePath.startsWith("/") -> runCatching {
                    val file = File(candidatePath)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                }.getOrNull()
                candidatePath.startsWith("https://", ignoreCase = true) -> runCatching {
                    URL(candidatePath).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                else -> null
            }
        }
        loading = false
    }

    var boxModifier = modifier
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
    if (zoomable) {
        boxModifier = boxModifier
            .pointerInput(localPath, receiptMeta) {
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
            .pointerInput(localPath, receiptMeta) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val nextZoom = (zoom * zoomChange).coerceIn(1f, 4f)
                    zoom = nextZoom
                    if (nextZoom > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f; offsetY = 0f
                    }
                }
            }
    } else if (onClick != null) {
        boxModifier = boxModifier.clickable(onClick = onClick)
    }

    Box(boxModifier, contentAlignment = Alignment.Center) {
        val img = bitmap
        when {
            loading -> Text(
                "Loading receipt…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            img != null -> Image(
                bitmap = img.asImageBitmap(),
                contentDescription = "Receipt photo preview",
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
                contentScale = if (zoomable) ContentScale.Fit else ContentScale.Crop,
            )
            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    ReceiptIcon,
                    contentDescription = "Receipt unavailable",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    "Stored offline · tap retry if moved",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { attempt += 1 },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Retry") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionFormModalSheet(
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    voiceParse: VoiceParse? = null,
    onSpeakAgain: () -> Unit = {},
    onCreateSplit: (VoiceParse) -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    var pickingWalletFor by remember { mutableStateOf<String?>(null) } // "primary", "to"
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.attachReceiptUri(context, uri)
    }

    val activeAccounts = remember(state.accounts) {
        state.accounts.filter { it.isActive }.ifEmpty { state.accounts }
    }
    val selectedFromWallet = state.accounts.firstOrNull { it.id == state.accountId }
    val selectedToWallet = state.accounts.firstOrNull { it.id == state.toAccountId }
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryId }

    val fromCurrency = selectedFromWallet?.currency ?: prefs.defaultCurrency
    val toCurrency = selectedToWallet?.currency ?: prefs.defaultCurrency
    val isCrossCurrency = state.formTab == TxFormTab.TRANSFER &&
        selectedFromWallet != null &&
        selectedToWallet != null &&
        fromCurrency != toCurrency

    ModalBottomSheet(
        onDismissRequest = viewModel::closeAdd,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = when {
                    state.editingId != null && state.editingIsTransfer -> "Edit transfer"
                    state.editingId != null -> "Edit transaction"
                    else -> "New transaction"
                },
                subtitle = when {
                    state.editingIsTransfer -> "Updates both linked wallet legs together"
                    state.formTab == TxFormTab.TRANSFER -> "Moves money between two wallets"
                    else -> "Saved offline right away"
                },
                onClose = viewModel::closeAdd,
            )

            if (voiceParse != null) {
                AppleGroupedCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AppleStatusPill(text = "Filled from voice")
                        Spacer(Modifier.weight(1f))
                        if (voiceParse.needsGroupPick) {
                            TextButton(
                                onClick = { onCreateSplit(voiceParse) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Split instead") }
                        }
                        TextButton(
                            onClick = onSpeakAgain,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Speak again") }
                    }
                }
            }

            if (!state.editingIsTransfer) {
                // Redesigned type selector: one liquid-glass pill with a dropdown for
                // Expense (default) / Income / Transfer instead of a segmented control.
                var typeMenuOpen by remember { mutableStateOf(false) }
                val typeOptions = if (state.editingId != null) {
                    listOf(TxFormTab.EXPENSE, TxFormTab.INCOME)
                } else {
                    listOf(TxFormTab.EXPENSE, TxFormTab.INCOME, TxFormTab.TRANSFER)
                }
                fun typeLabel(tab: TxFormTab): String = when (tab) {
                    TxFormTab.EXPENSE -> "Expense"
                    TxFormTab.INCOME -> "Income"
                    TxFormTab.TRANSFER -> "Transfer"
                }
                Box {
                    GlassPill(
                        text = "${typeLabel(state.formTab)} ▾",
                        selected = true,
                        onClick = { typeMenuOpen = true },
                        modifier = Modifier.testTag("tx_form_type_dropdown"),
                    )
                    DropdownMenu(expanded = typeMenuOpen, onDismissRequest = { typeMenuOpen = false }) {
                        typeOptions.forEach { tab ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        typeLabel(tab),
                                        fontWeight = if (tab == state.formTab) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    typeMenuOpen = false
                                    if (tab != state.formTab) viewModel.onFormTabChange(tab)
                                },
                                modifier = Modifier.testTag("tx_form_type_option_${typeLabel(tab).lowercase()}"),
                            )
                        }
                    }
                }
            }

            if (state.formTab == TxFormTab.TRANSFER) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    PlanningDropdownField(
                        label = "From wallet",
                        valueText = selectedFromWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                        placeholder = "Choose wallet",
                        onClick = { pickingWalletFor = "primary" },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_transfer_from_wallet"),
                    )
                    IconButton(
                        onClick = viewModel::swapTransferWallets,
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.accentSoft)
                            .testTag("tx_transfer_swap_btn"),
                    ) {
                        Icon(
                            SwapIcon,
                            contentDescription = "Swap wallets",
                            tint = colors.accentStrong,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    PlanningDropdownField(
                        label = "To wallet",
                        valueText = selectedToWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                        placeholder = "Choose wallet",
                        onClick = { pickingWalletFor = "to" },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_transfer_to_wallet"),
                    )
                }

                EZField(
                    label = if (isCrossCurrency) "Amount sent ($fromCurrency)" else "Amount ($fromCurrency)",
                    value = state.amount,
                    onValueChange = viewModel::onAmountChange,
                    placeholder = "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("tx_amount_input"),
                )

                if (isCrossCurrency) {
                    AppleGroupedCard {
                        val preview = state.fxPreview
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Cross-currency conversion",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.onSurface,
                                )
                                Text(
                                    if (preview != null) {
                                        val rateStr = String.format(java.util.Locale.US, "%.4f", preview.effectiveRate)
                                        "Offline FX: 1 $fromCurrency = $rateStr $toCurrency"
                                    } else {
                                        "Enter amount or set received amount manually"
                                    },
                                    style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            if (state.toAmountManuallyEdited) {
                                TextButton(
                                    onClick = viewModel::resetToAutoConversion,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Auto FX")
                                }
                            } else {
                                AppleStatusPill(text = "Auto FX")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        EZField(
                            label = "Amount received in $toCurrency (editable override)",
                            value = state.toAmount,
                            onValueChange = viewModel::onToAmountChange,
                            placeholder = preview?.convertedAmount?.let {
                                String.format(java.util.Locale.US, "%.2f", it)
                            } ?: "0.00",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.testTag("tx_transfer_to_amount_input"),
                        )
                    }
                }
            } else {
                EZField(
                    label = "Amount ($fromCurrency)",
                    value = state.amount,
                    onValueChange = viewModel::onAmountChange,
                    placeholder = "0.00",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("tx_amount_input"),
                )
                EZField(
                    label = "Description",
                    value = state.description,
                    onValueChange = viewModel::onDescriptionChange,
                    placeholder = if (state.formTab == TxFormTab.INCOME) "Salary, Freelance, Refund…" else "Coffee, Groceries, Rent…",
                    modifier = Modifier.testTag("tx_description_input"),
                )
                PlanningDropdownField(
                    label = "Wallet",
                    valueText = selectedFromWallet?.let { "${it.name} (${it.currency})" }.orEmpty(),
                    placeholder = if (activeAccounts.isEmpty()) "No wallets yet" else "Choose wallet",
                    onClick = { pickingWalletFor = "primary" },
                    modifier = Modifier.testTag("tx_wallet_picker"),
                )
                PlanningDropdownField(
                    label = "Category (optional)",
                    valueText = selectedCategory?.name.orEmpty(),
                    placeholder = "Uncategorized",
                    onClick = { showCategoryPicker = true },
                    modifier = Modifier.testTag("tx_category_picker"),
                )
            }

            if (state.formTab == TxFormTab.TRANSFER) {
                EZField(
                    label = "Description",
                    value = state.description,
                    onValueChange = viewModel::onDescriptionChange,
                    placeholder = "Wallet transfer",
                    modifier = Modifier.testTag("tx_description_input"),
                )
            }

            val todayIso = remember { LocalDate.now().toString() }
            val yesterdayIso = remember { LocalDate.now().minusDays(1).toString() }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PlanningDropdownField(
                    label = "Date",
                    valueText = state.date.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                    placeholder = "Choose date",
                    trailingIcon = Icons.Filled.DateRange,
                    onClick = { showDatePicker = true },
                    modifier = Modifier.testTag("tx_date_picker"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPill(
                        text = "Today",
                        selected = state.date == todayIso,
                        onClick = { viewModel.onDateChange(todayIso) },
                    )
                    GlassPill(
                        text = "Yesterday",
                        selected = state.date == yesterdayIso,
                        onClick = { viewModel.onDateChange(yesterdayIso) },
                    )
                }
            }

            EZField(
                label = "Notes (optional)",
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                singleLine = false,
                placeholder = "Add details, invoice #, or context…",
                modifier = Modifier.testTag("tx_notes_input"),
            )

            AppleGroupedCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppleIconBadge(
                            icon = CameraIcon,
                            tint = colors.accentStrong,
                            containerColor = colors.accentSoft,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                        Column {
                            Text(
                                "Receipt photo",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (!state.receiptLocalPath.isNullOrBlank()) {
                                    val kb = (state.receiptBytes / 1024L).coerceAtLeast(1L)
                                    "Attached ($kb KB) · saved offline"
                                } else {
                                    "Optional image via Photo Picker"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!state.receiptLocalPath.isNullOrBlank()) {
                        TextButton(
                            onClick = viewModel::clearReceipt,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Remove", color = colors.destructive) }
                    } else {
                        TextButton(
                            onClick = {
                                receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tx_attach_receipt_btn"),
                        ) { Text("Attach") }
                    }
                }
                if (!state.receiptLocalPath.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    TransactionReceiptImage(
                        localPath = state.receiptLocalPath,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                    )
                }
            }

            state.formError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.destructive,
                    modifier = Modifier.testTag("tx_form_error"),
                )
            }

            EZButton(
                text = when {
                    state.isSaving -> "Saving…"
                    state.formTab == TxFormTab.TRANSFER && state.editingId != null -> "Save transfer"
                    state.formTab == TxFormTab.TRANSFER -> "Save transfer"
                    state.editingId != null -> "Save changes"
                    else -> "Save transaction"
                },
                onClick = viewModel::create,
                enabled = !state.isSaving,
                modifier = Modifier.testTag("tx_save_button"),
            )
            AppleSecondaryButton(
                text = "Cancel",
                onClick = viewModel::closeAdd,
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (pickingWalletFor != null) {
        WalletPickerSheet(
            title = if (pickingWalletFor == "to") "Choose destination wallet" else "Choose wallet",
            accounts = activeAccounts,
            selectedId = if (pickingWalletFor == "to") state.toAccountId else state.accountId,
            onDismiss = { pickingWalletFor = null },
            onSelect = { chosenId ->
                if (pickingWalletFor == "to") viewModel.onToAccountChange(chosenId)
                else viewModel.onAccountChange(chosenId)
                pickingWalletFor = null
            },
        )
    }

    if (showCategoryPicker) {
        val targetKind = if (state.formTab == TxFormTab.INCOME) "income" else "expense"
        CategoryPickerSheet(
            categories = state.categories,
            preferredKind = targetKind,
            selectedId = state.categoryId,
            onDismiss = { showCategoryPicker = false },
            onSelect = { chosenId ->
                viewModel.onCategoryChange(chosenId)
                showCategoryPicker = false
            },
        )
    }

    if (showDatePicker) {
        AppleDatePickerDialog(
            initialDateIso = state.date,
            onDismiss = { showDatePicker = false },
            onConfirm = { picked ->
                viewModel.onDateChange(picked)
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionDetailSheet(
    item: TransactionItem,
    transferSummary: TransferSummaryItem?,
    accounts: List<AccountRow>,
    categories: List<CategoryRow>,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    val scheme = MaterialTheme.colorScheme
    var confirmDelete by remember { mutableStateOf(false) }
    var showFullReceipt by remember { mutableStateOf(false) }

    val accountNameById = remember(accounts) { accounts.associateBy { it.id } }
    val category = remember(categories, item.categoryId) {
        categories.firstOrNull { it.id == item.categoryId }
    }
    val wallet = accountNameById[item.accountId]
    val isPaired = transferSummary != null && transferSummary.peer != null
    val isCrossFxTransfer = transferSummary != null &&
        transferSummary.sentCurrency != transferSummary.receivedCurrency

    val badgeLabel = when {
        item.isBalanceAdjustment -> "Balance adjustment"
        item.isSavingsTransfer -> "Savings move"
        item.isLoanTransfer -> "Loan wallet link"
        item.isTransfer -> "Wallet transfer"
        item.direction == "in" -> "Income"
        else -> "Expense"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = item.description,
                subtitle = "$badgeLabel · ${formatDateIso(item.date, prefs)}",
                onClose = onDismiss,
            )

            AppleHeroCard(
                accentColor = when {
                    item.isTransfer || item.isBalanceAdjustment -> colors.accent
                    item.direction == "in" -> colors.success
                    else -> colors.destructive
                },
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AppleStatusPill(
                        text = badgeLabel,
                        color = when {
                            item.isTransfer -> colors.accentStrong
                            item.direction == "in" -> colors.success
                            else -> colors.destructive
                        },
                        backgroundColor = when {
                            item.isTransfer -> colors.accentSoft
                            item.direction == "in" -> colors.success.copy(alpha = 0.14f)
                            else -> colors.destructive.copy(alpha = 0.14f)
                        },
                    )
                    Text(
                        item.currency,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (transferSummary != null && isCrossFxTransfer) {
                    Text(
                        text = "${money(transferSummary.sentCurrency, transferSummary.sentAmount, prefs)} → ${money(transferSummary.receivedCurrency, transferSummary.receivedAmount, prefs)}",
                        style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface,
                    )
                } else {
                    val sign = when {
                        item.isTransfer && item.transferPairId != null -> ""
                        item.direction == "in" -> "+"
                        else -> "−"
                    }
                    Text(
                        text = "$sign${money(item.currency, item.amount, prefs)}",
                        style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = when {
                            item.isTransfer -> scheme.onSurface
                            item.direction == "in" -> colors.success
                            else -> colors.destructive
                        },
                    )
                }
            }

            AppleGroupedCard {
                if (transferSummary != null && (transferSummary.fromAccountId != null || transferSummary.toAccountId != null)) {
                    val fromName = accountNameById[transferSummary.fromAccountId]?.name ?: "Wallet"
                    val toName = accountNameById[transferSummary.toAccountId]?.name ?: "Wallet"
                    DetailKeyValue("From wallet", fromName)
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    DetailKeyValue("To wallet", toName)
                } else if (wallet != null) {
                    DetailKeyValue("Wallet", "${wallet.name} (${wallet.currency})")
                }
                if (category != null) {
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    DetailKeyValue("Category", category.name)
                }
                AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                DetailKeyValue("Date", formatDateIso(item.date, prefs))
                if (item.currency != "USD") {
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    DetailKeyValue(
                        "FX snapshot",
                        "1 ${item.currency} = ${String.format(java.util.Locale.US, "%.4f", item.fxRateToUsd)} USD",
                    )
                }
                if (!item.notes.isNullOrBlank()) {
                    AppleHairlineDivider(startInset = 0.dp, endInset = 0.dp)
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Notes",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                        Text(
                            item.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                        )
                    }
                }
            }

            if (item.hasAttachment || item.receipt != null) {
                AppleGroupedCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Receipt attachment",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Tap to zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accentStrong,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TransactionReceiptImage(
                        localPath = item.receipt?.localFilePath,
                        receiptMeta = item.receipt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .testTag("tx_detail_receipt_preview"),
                        onClick = { showFullReceipt = true },
                    )
                }
            }

            if (!confirmDelete) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EZButton(
                        text = if (isPaired) "Edit transfer" else "Edit",
                        onClick = onEdit,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_detail_edit_btn"),
                    )
                    if (!item.isTransfer && !item.isBalanceAdjustment) {
                        AppleSecondaryButton(
                            text = "Duplicate",
                            onClick = onDuplicate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tx_detail_duplicate_btn"),
                        )
                    }
                }
                AppleDestructiveButton(
                    text = if (isPaired) "Delete transfer" else "Delete transaction",
                    onClick = { confirmDelete = true },
                    outlined = true,
                    modifier = Modifier.testTag("tx_detail_delete_btn"),
                )
            } else {
                AppleGroupedCard {
                    Text(
                        if (isPaired) {
                            "Soft-delete this paired transfer? Both linked wallet entries will be removed and updated in sync history."
                        } else {
                            "Soft-delete this transaction? It stays recoverable in sync history."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppleSecondaryButton(
                            text = "Keep",
                            onClick = { confirmDelete = false },
                            modifier = Modifier.weight(1f),
                        )
                        AppleDestructiveButton(
                            text = "Confirm delete",
                            onClick = onDelete,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tx_detail_confirm_delete_btn"),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showFullReceipt) {
        Dialog(
            onDismissRequest = { showFullReceipt = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.scrim.copy(alpha = 0.92f))
                    .padding(16.dp),
            ) {
                TransactionReceiptImage(
                    localPath = item.receipt?.localFilePath,
                    receiptMeta = item.receipt,
                    modifier = Modifier.fillMaxSize(),
                    zoomable = true,
                )
                AppleSecondaryButton(
                    text = "Close",
                    onClick = { showFullReceipt = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                )
            }
        }
    }
}

@Composable
private fun DetailKeyValue(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransactionsFilterSheet(
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    onDismiss: () -> Unit,
) {
    val prefs = LocalFormatPreferences.current
    var showWalletFilterPicker by remember { mutableStateOf(false) }
    var showCategoryFilterPicker by remember { mutableStateOf(false) }
    var pickingDateFor by remember { mutableStateOf<String?>(null) }

    val selectedAccount = state.accounts.firstOrNull { it.id == state.accountFilter }
    val selectedCategory = state.categories.firstOrNull { it.id == state.categoryFilter }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = "Filter transactions",
                subtitle = "Filter by wallet, category, and date range",
                onClose = onDismiss,
            )
            PlanningDropdownField(
                label = "Wallet",
                valueText = selectedAccount?.let { "${it.name} (${it.currency})" }.orEmpty(),
                placeholder = "All wallets",
                onClick = { showWalletFilterPicker = true },
                modifier = Modifier.testTag("tx_filter_wallet_picker"),
            )
            PlanningDropdownField(
                label = "Category",
                valueText = selectedCategory?.name.orEmpty(),
                placeholder = "All categories",
                onClick = { showCategoryFilterPicker = true },
                modifier = Modifier.testTag("tx_filter_category_picker"),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PlanningDropdownField(
                    label = "From date",
                    valueText = state.fromDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                    placeholder = "Any",
                    trailingIcon = Icons.Filled.DateRange,
                    onClick = { pickingDateFor = "from" },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_filter_from_date"),
                )
                PlanningDropdownField(
                    label = "To date",
                    valueText = state.toDate.takeIf { it.isNotBlank() }?.let { formatDateIso(it, prefs) }.orEmpty(),
                    placeholder = "Any",
                    trailingIcon = Icons.Filled.DateRange,
                    onClick = { pickingDateFor = "to" },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_filter_to_date"),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppleSecondaryButton(
                    text = "Reset",
                    onClick = {
                        viewModel.clearFilters()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                EZButton(
                    text = "Done",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showWalletFilterPicker) {
        WalletPickerSheet(
            title = "Filter by wallet",
            accounts = state.accounts,
            selectedId = state.accountFilter,
            includeAllOption = true,
            onDismiss = { showWalletFilterPicker = false },
            onSelect = { chosen ->
                viewModel.onAccountFilter(chosen)
                showWalletFilterPicker = false
            },
        )
    }

    if (showCategoryFilterPicker) {
        CategoryPickerSheet(
            categories = state.categories,
            preferredKind = null,
            selectedId = state.categoryFilter,
            noneLabel = "All categories",
            onDismiss = { showCategoryFilterPicker = false },
            onSelect = { chosen ->
                viewModel.onCategoryFilter(chosen)
                showCategoryFilterPicker = false
            },
        )
    }

    if (pickingDateFor != null) {
        AppleDatePickerDialog(
            initialDateIso = if (pickingDateFor == "from") state.fromDate else state.toDate,
            onDismiss = { pickingDateFor = null },
            onConfirm = { picked ->
                if (pickingDateFor == "from") viewModel.onFromDate(picked) else viewModel.onToDate(picked)
                pickingDateFor = null
            },
            onClear = {
                if (pickingDateFor == "from") viewModel.onFromDate("") else viewModel.onToDate("")
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletPickerSheet(
    title: String,
    accounts: List<AccountRow>,
    selectedId: String,
    includeAllOption: Boolean = false,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(accounts, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) accounts
        else accounts.filter {
            it.name.lowercase().contains(needle) ||
                it.currency.lowercase().contains(needle) ||
                it.type.lowercase().contains(needle)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            AppleSheetHeader(title = title, onClose = onDismiss)
            if (accounts.size > 5) {
                EZField(
                    label = "Search wallets",
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Name or currency…",
                )
            }
            AppleGroupedList {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    if (includeAllOption) {
                        item(key = "all_wallets") {
                            val selected = selectedId.isBlank()
                            AppleListRow(
                                title = "All wallets",
                                leading = {
                                    AppleIconBadge(
                                        icon = WalletIcon,
                                        tint = colors.accentStrong,
                                        containerColor = colors.accentSoft,
                                    )
                                },
                                trailing = if (selected) {
                                    {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = colors.accentStrong,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = { onSelect("") },
                            )
                            if (filtered.isNotEmpty()) AppleHairlineDivider(startInset = 56.dp)
                        }
                    }
                    items(filtered, key = { it.id }) { wallet ->
                        val isSelected = wallet.id == selectedId
                        val icon = com.ezfinance.app.ui.feature.accounts.walletTypeIcon(wallet.type)
                        AppleListRow(
                            title = wallet.name,
                            subtitle = "${com.ezfinance.app.ui.feature.accounts.walletTypeLabel(wallet.type)} · ${wallet.currency}" +
                                if (!wallet.isActive) " · Archived" else "",
                            leading = {
                                AppleIconBadge(
                                    icon = icon,
                                    tint = colors.accentStrong,
                                    containerColor = colors.accentSoft,
                                )
                            },
                            trailing = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = { onSelect(wallet.id) },
                        )
                        if (wallet.id != filtered.lastOrNull()?.id) {
                            AppleHairlineDivider(startInset = 56.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryPickerSheet(
    categories: List<CategoryRow>,
    preferredKind: String?,
    selectedId: String,
    noneLabel: String = "None (uncategorized)",
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val sortedAndFiltered = remember(categories, preferredKind, query) {
        val needle = query.trim().lowercase()
        categories
            .filter {
                needle.isEmpty() || it.name.lowercase().contains(needle)
            }
            .sortedWith(
                compareBy<CategoryRow>(
                    { cat ->
                        when {
                            preferredKind == null -> 0
                            cat.kind.equals(preferredKind, ignoreCase = true) -> 0
                            else -> 1
                        }
                    },
                    { it.name.lowercase() },
                ),
            )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            AppleSheetHeader(title = "Choose category", onClose = onDismiss)
            if (categories.size > 5) {
                EZField(
                    label = "Search categories",
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Type category name…",
                )
            }
            AppleGroupedList {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    item(key = "none_cat") {
                        val selected = selectedId.isBlank()
                        AppleListRow(
                            title = noneLabel,
                            leading = {
                                AppleIconBadge(
                                    icon = TagIcon,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                )
                            },
                            trailing = if (selected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = { onSelect("") },
                        )
                        if (sortedAndFiltered.isNotEmpty()) AppleHairlineDivider(startInset = 56.dp)
                    }
                    items(sortedAndFiltered, key = { it.id }) { cat ->
                        val isSelected = cat.id == selectedId
                        val tint = resolvePlanningColor(cat.color, colors.accentStrong)
                        val icon = planningIconForKey(cat.icon, TagIcon)
                        AppleListRow(
                            title = cat.name,
                            subtitle = cat.kind.replaceFirstChar { it.uppercase() },
                            leading = {
                                AppleIconBadge(
                                    icon = icon,
                                    tint = tint,
                                    containerColor = tint.copy(alpha = 0.14f),
                                )
                            },
                            trailing = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = { onSelect(cat.id) },
                        )
                        if (cat.id != sortedAndFiltered.lastOrNull()?.id) {
                            AppleHairlineDivider(startInset = 56.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
