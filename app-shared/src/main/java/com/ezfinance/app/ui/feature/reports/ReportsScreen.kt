package com.ezfinance.app.ui.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.ui.common.AlertIcon
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.ArrowInIcon
import com.ezfinance.app.ui.common.ArrowOutIcon
import com.ezfinance.app.ui.common.DatePreset
import com.ezfinance.app.ui.common.DownloadIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FilterRange
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.GroupPeopleIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.PersonIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.common.resolveDateRange
import com.ezfinance.app.ui.common.shimmer
import com.ezfinance.app.ui.common.symbolMoneySingle
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.ProBadge
import com.ezfinance.app.ui.feature.pro.paywallFor
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.navigation.Routes
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Reports: Apple Design System overhaul with PullToRefreshBox, dynamic currencies,
 * M3 DatePickerDialog custom date range, Offline FX + unconverted transparency,
 * Apple grouped lists, and shared offline ZIP Export sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onNavigate: (String) -> Unit,
    onOpenTransaction: (String) -> Unit = {},
    onOpenGroup: (String) -> Unit = {},
    handleExportSheetLocally: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val prefs = LocalFormatPreferences.current
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val access = LocalEffectiveAccess.current
    val paywallLauncher = LocalPaywallLauncher.current
    LaunchedEffect(Unit) {
        viewModel.load()
        if (!access.isPro) viewModel.selectTab(ReportTabs.PERSONAL)
    }
    LaunchedEffect(access.isPro) {
        if (!access.isPro && state.tab != ReportTabs.PERSONAL) viewModel.selectTab(ReportTabs.PERSONAL)
    }

    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    var presetOpen by remember { mutableStateOf(false) }
    var currencyOpen by remember { mutableStateOf(false) }
    var pickingFrom by remember { mutableStateOf(false) }
    var pickingTo by remember { mutableStateOf(false) }
    val snapshot = state.snapshot
    val currencyOptions = remember(snapshot?.availableCurrencies, state.displayCurrency) {
        ((snapshot?.availableCurrencies ?: emptyList()) + state.displayCurrency + listOf("USD", "EUR", "GBP", "INR"))
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PickerBox(
                label = presetLabel(state.preset),
                expanded = presetOpen,
                onExpandedChange = { presetOpen = it },
                options = DatePreset.entries.map { presetLabel(it) },
                selected = presetLabel(state.preset),
                onSelect = { label ->
                    val picked = DatePreset.entries.first { presetLabel(it) == label }
                    if (picked == DatePreset.CUSTOM && !access.isPro) {
                        paywallLauncher(paywallFor(Feature.REPORTS))
                    } else {
                        viewModel.selectPreset(picked)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("reports_preset_picker"),
            )
            PickerBox(
                label = state.displayCurrency,
                expanded = currencyOpen,
                onExpandedChange = { currencyOpen = it },
                options = currencyOptions,
                selected = state.displayCurrency,
                onSelect = { viewModel.selectCurrency(it) },
                modifier = Modifier
                    .width(108.dp)
                    .testTag("reports_currency_picker"),
            )
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                rangeCaption(state, snapshot, prefs),
                style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Pressable(
                onClick = { onNavigate(Routes.IMPORT) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reports_import_button"),
            ) {
                Row(
                    Modifier
                        .heightIn(min = 38.dp)
                        .clip(Capsule())
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), Capsule())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(DownloadIcon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Import",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                    )
                }
            }
            Pressable(
                onClick = viewModel::openExport,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reports_export_button"),
            ) {
                Row(
                    Modifier
                        .heightIn(min = 38.dp)
                        .clip(Capsule())
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), Capsule())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(DownloadIcon, contentDescription = null, tint = colors.accentStrong, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Export",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                    )
                }
            }
        }

        if (state.preset == DatePreset.CUSTOM) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DatePickerChip(
                    label = "From",
                    isoDate = state.customFrom,
                    prefs = prefs,
                    onClick = { pickingFrom = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reports_custom_from_button"),
                )
                DatePickerChip(
                    label = "To",
                    isoDate = state.customTo,
                    prefs = prefs,
                    onClick = { pickingTo = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reports_custom_to_button"),
                )
            }
            if (state.customFrom.isNotBlank() != state.customTo.isNotBlank()) {
                Text(
                    "Select both dates to apply a custom range.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        EZPillRow(
            options = ReportTabs.ALL,
            selected = state.tab,
            onSelect = { tab ->
                if (tab != ReportTabs.PERSONAL && !access.isPro) {
                    paywallLauncher(paywallFor(Feature.REPORTS))
                } else {
                    viewModel.selectTab(tab)
                }
            },
            label = { tab ->
                if (!access.isPro && tab != ReportTabs.PERSONAL) "${tabLabel(tab)} · Pro" else tabLabel(tab)
            },
            badgeFor = { tab ->
                val snap = state.snapshot ?: return@EZPillRow null
                when (tab) {
                    ReportTabs.COMBINED -> snap.combined.sumOf { it.records }
                    else -> snap.combined.firstOrNull { it.key == tab }?.records
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                state.isLoading && snapshot == null -> ReportsSkeleton()
                state.error != null && snapshot == null ->
                    EZErrorState(message = state.error!!, onRetry = viewModel::load)
                snapshot == null -> {
                    AppleGroupedCard {
                        Text("Reports could not be loaded.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        EZButton("Try again", viewModel::load)
                    }
                }
                else -> {
                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .testTag("reports_list"),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 104.dp),
                    ) {
                        if (state.isStale || state.refreshFailed) {
                            item {
                                AppleGroupedCard(
                                    modifier = Modifier.padding(bottom = 10.dp),
                                    contentPadding = 12.dp,
                                ) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            when {
                                                state.refreshFailed -> "Couldn't refresh · showing cached data${state.updatedLabel?.let { " from $it" } ?: ""}"
                                                else -> "Showing cached data · updated ${state.updatedLabel ?: ""}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = viewModel::refresh,
                                            enabled = !state.isRefreshing,
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) { Text("Refresh") }
                                    }
                                }
                            }
                        }

                        item { SummaryStripCard(state, snapshot, prefs) }
                        if (access.isPro) { item { ReportsForecastSection(snapshot, prefs) } }

                        if (snapshot.unconverted > 0) {
                            item {
                                FxBannerStrip(
                                    title = unconvertedMessage(snapshot.unconverted) ?: "",
                                    subtitle = "Tap to manage exchange rates",
                                    pill = "Unconverted",
                                    tint = colors.warning,
                                    onClick = { onNavigate(Routes.SETTINGS_EXCHANGE) },
                                )
                            }
                        } else if (snapshot.fallbackConverted > 0) {
                            item {
                                FxBannerStrip(
                                    title = "${snapshot.fallbackConverted} row${if (snapshot.fallbackConverted == 1) "" else "s"} converted using offline FX rates",
                                    subtitle = "Tap to review or customize rates",
                                    pill = "Offline FX",
                                    tint = colors.accentStrong,
                                    onClick = { onNavigate(Routes.SETTINGS_EXCHANGE) },
                                )
                            }
                        }

                        when (state.tab) {
                            ReportTabs.COMBINED -> item {
                                CombinedRows(snapshot, prefs) { tab -> viewModel.selectTab(tab) }
                            }
                            ReportTabs.PERSONAL -> {
                                val rows = snapshot.personal.items
                                if (rows.isEmpty()) {
                                    item {
                                        EZEmptyState(
                                            icon = ArrowOutIcon,
                                            title = "No transactions in this range",
                                            subtitle = "Try another date preset or log an entry.",
                                            compact = true,
                                        )
                                    }
                                } else {
                                    itemsIndexed(rows, key = { _, item -> item.row.id }) { index, item ->
                                        GroupedItemShell(index = index, totalCount = rows.size) {
                                            PersonalRow(item, snapshot.displayCurrency, prefs) {
                                                onOpenTransaction(item.row.id)
                                            }
                                        }
                                    }
                                }
                            }
                            ReportTabs.LEDGER -> {
                                val rows = snapshot.ledger.items
                                if (rows.isEmpty()) {
                                    item {
                                        EZEmptyState(
                                            icon = PersonIcon,
                                            title = "No ledger entries in this range",
                                            subtitle = "Borrow and lend entries for the selected dates will appear here.",
                                            compact = true,
                                        )
                                    }
                                } else {
                                    itemsIndexed(rows, key = { _, item -> item.row.id }) { index, item ->
                                        GroupedItemShell(index = index, totalCount = rows.size) {
                                            LedgerRow(item, snapshot.displayCurrency, prefs) {
                                                onNavigate(Routes.SHARED)
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                val rows = snapshot.groups.items
                                if (rows.isEmpty()) {
                                    item {
                                        EZEmptyState(
                                            icon = GroupPeopleIcon,
                                            title = "No shared group expenses in this range",
                                            subtitle = "Group split expenses for the selected dates will appear here.",
                                            compact = true,
                                        )
                                    }
                                } else {
                                    itemsIndexed(rows, key = { _, item -> item.row.id }) { index, item ->
                                        GroupedItemShell(index = index, totalCount = rows.size) {
                                            GroupRow(item, snapshot.displayCurrency, prefs) {
                                                if (item.row.groupId.isNotBlank()) onOpenGroup(item.row.groupId)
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

    if (pickingFrom) {
        IsoDatePickerDialog(
            initialIso = state.customFrom,
            onPicked = { picked ->
                pickingFrom = false
                viewModel.onCustomFrom(picked)
            },
            onDismiss = { pickingFrom = false },
        )
    }

    if (pickingTo) {
        IsoDatePickerDialog(
            initialIso = state.customTo,
            onPicked = { picked ->
                pickingTo = false
                viewModel.onCustomTo(picked)
            },
            onDismiss = { pickingTo = false },
        )
    }

    if (handleExportSheetLocally && state.showExport) {
        ReportsExportSheet(
            viewModel = viewModel,
            onDismiss = viewModel::dismissExport,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsExportSheet(
    viewModel: ReportsViewModel,
    onDismiss: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val access = LocalEffectiveAccess.current
    val paywallLauncher = LocalPaywallLauncher.current

    var pendingCsv by remember { mutableStateOf("") }
    var pendingJson by remember { mutableStateOf("") }

    fun requirePro(): Boolean {
        if (access.isPro) return true
        onDismiss()
        paywallLauncher(paywallFor(Feature.ADVANCED_EXPORT))
        return false
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val content = pendingCsv
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open destination")
                }.isSuccess
            }
            viewModel.exportSaved(if (ok) "CSV saved" else "CSV could not be written. Try again.")
        }
        pendingCsv = ""
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val content = pendingJson
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open destination")
                }.isSuccess
            }
            viewModel.exportSaved(if (ok) "JSON saved" else "JSON could not be written. Try again.")
        }
        pendingJson = ""
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            viewModel.exportZip { bytes ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                                ?: error("Could not open destination")
                        }.isSuccess
                    }
                    viewModel.exportSaved(if (ok) "ZIP saved" else "ZIP could not be written. Try again.")
                }
            }
        }
    }
    var pendingPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPdfName by remember { mutableStateOf("") }
    var pdfStatus by remember { mutableStateOf<String?>(null) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val bytes = pendingPdfBytes
        val name = pendingPdfName
        if (uri != null && bytes != null) {
            scope.launch {
                val writeResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Could not open destination")
                    }
                }
                pdfStatus = writeResult.fold(
                    onSuccess = { "Saved $name" },
                    onFailure = { "The PDF could not be written. Try again." },
                )
            }
        }
        pendingPdfBytes = null
    }

    fun exportCsv() {
        scope.launch {
            viewModel.exportCsv { content ->
                pendingCsv = content
                csvLauncher.launch("ezfinance-personal.csv")
            }
        }
    }
    fun exportJson() {
        if (!requirePro()) return
        scope.launch {
            viewModel.exportJson { content ->
                pendingJson = content
                jsonLauncher.launch("ezfinance-snapshot.json")
            }
        }
    }
    fun exportZip() {
        if (!requirePro()) return
        exportLauncher.launch("ezfinance-export.zip")
    }
    fun exportPdf(type: PdfReportType) {
        if (!requirePro()) return
        pdfStatus = null
        scope.launch {
            runCatching {
                val data = buildPdfReport(
                    type = type,
                    snapshot = state.snapshot,
                    state = state,
                    generatedAt = pdfTimestampLabel(System.currentTimeMillis()),
                )
                withContext(Dispatchers.Default) { PdfReportWriter.write(data) }
            }.fold(
                onSuccess = { bytes ->
                    pendingPdfName = pdfFileName(type)
                    pendingPdfBytes = bytes
                    pdfLauncher.launch(pendingPdfName)
                },
                onFailure = { pdfStatus = "Could not build the PDF. Try again." },
            )
        }
    }
    ExportSheetContent(
        state = state,
        snapshot = state.snapshot,
        isPro = access.isPro,
        pdfStatus = pdfStatus,
        onDismiss = onDismiss,
        onExportCsv = ::exportCsv,
        onExportJson = ::exportJson,
        onExportZip = ::exportZip,
        onExportPdf = ::exportPdf,
    )
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IsoDatePickerDialog(
    initialIso: String,
    onPicked: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = remember(initialIso) {
        runCatching { LocalDate.parse(initialIso).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
            .getOrNull()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        onPicked(picked)
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text("Select")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
private fun DatePickerChip(
    label: String,
    isoDate: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Pressable(onClick = onClick, modifier = modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.DateRange,
                contentDescription = null,
                tint = LocalAppColors.current.accentStrong,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (isoDate.isBlank()) "Pick date" else formatDateIso(isoDate, prefs),
                    style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = if (isoDate.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun rangeCaption(state: ReportsUiState, snapshot: ReportsSnapshot?, prefs: FormatPreferences): String {
    val todayStr = LocalDate.now().toString()
    val range = resolveDateRange(
        state.preset,
        todayStr,
        state.customFrom.takeIf { it.isNotBlank() },
        state.customTo.takeIf { it.isNotBlank() },
    )
    val base = when (range) {
        is FilterRange.Range -> "${formatDateIso(range.range.from, prefs)} – ${formatDateIso(range.range.to, prefs)}"
        else -> if (state.preset == DatePreset.ALL) "All dates" else "Custom range"
    }
    val records = snapshot?.combined?.sumOf { it.records }
    return if (records != null) "$base · $records records" else base
}

@Composable
private fun PickerBox(
    label: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        Pressable(onClick = { onExpandedChange(true) }) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon = if (option == selected) {
                        { Text("✓", color = LocalAppColors.current.accentStrong, fontWeight = FontWeight.Bold) }
                    } else null,
                    onClick = {
                        onExpandedChange(false)
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryStripCard(state: ReportsUiState, snapshot: ReportsSnapshot, prefs: FormatPreferences) {
    val colors = LocalAppColors.current
    val entries: List<Triple<String, String, Boolean>> = if (state.tab == ReportTabs.COMBINED) {
        reportSummary(state.tab, snapshot).map { (label, value) -> Triple(label, value, false) }
    } else {
        reportStripValues(state.tab, snapshot).map { entry ->
            when {
                entry.count != null -> Triple(entry.label, entry.count.toString(), false)
                entry.amount == null -> Triple(entry.label, "Unconverted", true)
                else -> Triple(entry.label, symbolMoneySingle(snapshot.displayCurrency, entry.amount, prefs), false)
            }
        }
    }
    AppleHeroCard(
        accentColor = colors.accent,
        modifier = Modifier.padding(bottom = 10.dp).testTag("reports_summary_card"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            entries.forEach { (label, value, isUnconverted) ->
                Column(Modifier.weight(1f)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        value,
                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (isUnconverted) colors.warning else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FxBannerStrip(
    title: String,
    subtitle: String,
    pill: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .testTag("reports_fx_notice"),
    ) {
        AppleGroupedCard(contentPadding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppleIconBadge(
                    icon = AlertIcon,
                    tint = tint,
                    containerColor = tint.copy(alpha = 0.14f),
                    size = 36.dp,
                    iconSize = 18.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(6.dp))
                AppleStatusPill(
                    text = pill,
                    color = tint,
                    backgroundColor = tint.copy(alpha = 0.14f),
                )
            }
        }
    }
}

@Composable
private fun GroupedItemShell(
    index: Int,
    totalCount: Int,
    content: @Composable () -> Unit,
) {
    val shape: Shape = when {
        totalCount == 1 -> RoundedCornerShape(20.dp)
        index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        index == totalCount - 1 -> RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
        else -> RoundedCornerShape(0.dp)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape),
    ) {
        if (index > 0) {
            AppleHairlineDivider(startInset = 64.dp)
        }
        content()
    }
}

@Composable
private fun AmountStack(
    originalText: String,
    originalColor: Color,
    convertedText: String,
    unconverted: Boolean,
    usedOfflineFallback: Boolean = false,
) {
    val colors = LocalAppColors.current
    Column(horizontalAlignment = Alignment.End) {
        Text(
            originalText,
            style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = originalColor,
            maxLines = 1,
        )
        Text(
            if (usedOfflineFallback && !unconverted) "$convertedText · FX" else convertedText,
            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
            color = if (unconverted) colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (unconverted) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun PersonalRow(
    item: ConvertedRow<PersonalReportRow>,
    displayCurrency: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val income = item.row.type == "Income"
    val iconTint = if (income) colors.success else MaterialTheme.colorScheme.onSurfaceVariant
    Pressable(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_personal_row_${item.row.id}"),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppleIconBadge(
                icon = if (income) ArrowInIcon else ArrowOutIcon,
                tint = iconTint,
                containerColor = iconTint.copy(alpha = 0.12f),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.row.description,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.row.category} · ${formatDateIso(item.row.date, prefs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            AmountStack(
                originalText = (if (income) "+" else "−") + money(item.currency, item.original, prefs),
                originalColor = if (income) colors.success else MaterialTheme.colorScheme.onSurface,
                convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
                unconverted = item.amount == null,
                usedOfflineFallback = item.usedOfflineFallback,
            )
        }
    }
}

@Composable
private fun LedgerRow(
    item: ConvertedRow<LedgerReportRow>,
    displayCurrency: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    val gave = item.row.typeLabel == "You Gave"
    val iconTint = if (gave) colors.success else colors.warning
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppleIconBadge(
                icon = PersonIcon,
                tint = iconTint,
                containerColor = iconTint.copy(alpha = 0.12f),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.row.contact,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.row.typeLabel} · ${formatDateIso(item.row.date, prefs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            AmountStack(
                originalText = (if (gave) "+" else "−") + money(item.currency, item.original, prefs),
                originalColor = if (gave) colors.success else MaterialTheme.colorScheme.onSurface,
                convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
                unconverted = item.amount == null,
                usedOfflineFallback = item.usedOfflineFallback,
            )
        }
    }
}

@Composable
private fun GroupRow(
    item: ConvertedRow<GroupsReportRow>,
    displayCurrency: String,
    prefs: FormatPreferences,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppleIconBadge(
                icon = GroupPeopleIcon,
                tint = colors.success,
                containerColor = colors.success.copy(alpha = 0.12f),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.row.expense,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${item.row.groupName} · ${formatDateIso(item.row.date, prefs)} · ${item.row.splitRule}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            AmountStack(
                originalText = money(item.currency, item.original, prefs),
                originalColor = MaterialTheme.colorScheme.onSurface,
                convertedText = item.amount?.let { money(displayCurrency, it, prefs) } ?: "Unconverted",
                unconverted = item.amount == null,
                usedOfflineFallback = item.usedOfflineFallback,
            )
        }
    }
}

@Composable
private fun CombinedRows(snapshot: ReportsSnapshot, prefs: FormatPreferences, onSelectTab: (String) -> Unit) {
    val colors = LocalAppColors.current
    AppleGroupedList {
        snapshot.combined.forEachIndexed { index, row ->
            if (index > 0) {
                AppleHairlineDivider(startInset = 64.dp)
            }
            val (icon, tint) = when (row.key) {
                ReportTabs.PERSONAL -> WalletIcon to colors.accentStrong
                ReportTabs.LEDGER -> PersonIcon to colors.warning
                else -> GroupPeopleIcon to colors.success
            }
            Pressable(onClick = { onSelectTab(row.key) }, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppleIconBadge(
                        icon = icon,
                        tint = tint,
                        containerColor = tint.copy(alpha = 0.13f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.module,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            row.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        if (row.total == null) {
                            Text(
                                "Unconverted",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.warning,
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                symbolMoneySingle(snapshot.displayCurrency, row.total, prefs),
                                style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                        Text(
                            "${row.records} records",
                            style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
    Text(
        "Totals stay per module; income, money owed and shared expenses are never added together.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheetContent(
    state: ReportsUiState,
    snapshot: ReportsSnapshot?,
    isPro: Boolean,
    pdfStatus: String?,
    onDismiss: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onExportZip: () -> Unit,
    onExportPdf: (PdfReportType) -> Unit,
) {
    val colors = LocalAppColors.current
    val exportSuccess = state.exportMessage?.takeIf { it.endsWith(" saved") }
    val failureMessage = state.exportMessage?.takeIf { it.isNotBlank() && exportSuccess == null }
    val personalRows = snapshot?.personal?.items?.size ?: 0
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 16.dp),
        ) {
            AppleSheetHeader(
                title = exportSuccess ?: "Export your data",
                subtitle = when {
                    exportSuccess != null -> "Your export is ready."
                    else -> "Personal CSV is free. JSON, ZIP and PDF are Pro. Encrypted .ezbackup stays free in Backup & Sync."
                },
                onClose = onDismiss,
            )

            if (exportSuccess != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(colors.success.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(28.dp))
                    }
                }
            }

            AppleGroupedList {
                FileRow("personal.csv", "$personalRows rows � free", checked = exportSuccess == "CSV saved")
            }
            Spacer(Modifier.height(12.dp))
            EZButton(
                text = when {
                    state.isExporting -> "Preparing..."
                    exportSuccess == "CSV saved" -> "CSV saved"
                    else -> "Export personal CSV (free)"
                },
                onClick = onExportCsv,
                enabled = !state.isExporting,
                modifier = Modifier.testTag("export_csv_confirm_button"),
            )
            if (state.isExporting) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp))
            }
            if (failureMessage != null) {
                Text(
                    failureMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.destructive,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "JSON, ZIP & PDF exports",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!isPro) ProBadge()
            }
            Text(
                "Snapshot JSON, full ZIP archive and polished PDF statements. CSV and .ezbackup stay free.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
            AppleGroupedList {
                ExportFileActionRow("snapshot.json", "Settings, rates and all rows", "JSON", isPro, exportSuccess == "JSON saved", "export_json_button", onExportJson)
                AppleHairlineDivider(startInset = 56.dp)
                ExportFileActionRow("ezfinance-export.zip", "CSV files + snapshot JSON", "ZIP", isPro, exportSuccess == "ZIP saved", "export_zip_confirm_button", onExportZip)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "PDF reports",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!isPro) ProBadge()
            }
            AppleGroupedList {
                PdfReportType.entries.forEachIndexed { index, type ->
                    if (index > 0) AppleHairlineDivider(startInset = 56.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onExportPdf(type) }
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("export_pdf_${type.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft)
                                .border(0.75.dp, colors.accentStrong.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "PDF",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.accentStrong,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                type.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                pdfReportSubtitle(type),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isPro) ProBadge()
                    }
                }
            }
            if (!pdfStatus.isNullOrBlank()) {
                Text(
                    pdfStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (pdfStatus.startsWith("Saved")) colors.success else colors.destructive,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (exportSuccess != null) {
                Spacer(Modifier.height(16.dp))
                EZButton(
                    text = "Done",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("export_done_button"),
                )
            }
        }
    }
}

@Composable
private fun ExportFileActionRow(
    name: String,
    subtitle: String,
    badge: String,
    isPro: Boolean,
    checked: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accentSoft)
                .border(0.75.dp, colors.accentStrong.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = colors.accentStrong)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (checked) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "Saved", tint = colors.success, modifier = Modifier.size(18.dp))
        } else if (!isPro) {
            ProBadge()
        }
    }
}
@Composable
private fun ReportsForecastSection(snapshot: ReportsSnapshot, prefs: FormatPreferences) {
    val forecast = remember(snapshot) { buildReportsForecast(snapshot) } ?: return
    val colors = LocalAppColors.current
    AppleGroupedCard(modifier = Modifier.testTag("reports_forecast_card")) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Cash-flow outlook",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                ProBadge()
            }
            Text(
                "Simple 30/90-day projection from the last ${forecast.basedOnDays} days of activity in this report. Not a guarantee.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReportsForecastMini(
                    title = "Next 30 days",
                    income = forecast.income30,
                    expenses = forecast.expenses30,
                    net = forecast.net30,
                    currency = snapshot.displayCurrency,
                    prefs = prefs,
                    modifier = Modifier.weight(1f),
                )
                ReportsForecastMini(
                    title = "Next 90 days",
                    income = forecast.income90,
                    expenses = forecast.expenses90,
                    net = forecast.net90,
                    currency = snapshot.displayCurrency,
                    prefs = prefs,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
@Composable
private fun ReportsForecastMini(
    title: String,
    income: Double?,
    expenses: Double?,
    net: Double?,
    currency: String,
    prefs: FormatPreferences,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    fun value(amount: Double?): String = amount?.let { money(currency, it, prefs) } ?: "Unconverted"
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text("In ${value(income)}", style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), color = colors.success, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Out ${value(expenses)}", style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle), color = colors.destructive, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "Net ${value(net)}",
            style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = if ((net ?: 0.0) < 0) colors.destructive else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun pdfReportSubtitle(type: PdfReportType): String = when (type) {
    PdfReportType.MONTHLY -> "Income, spending and transactions for the selected range"
    PdfReportType.YEARLY -> "Monthly summary, category totals and transactions"
    PdfReportType.CATEGORY -> "Category totals with transaction detail"
    PdfReportType.GROUP -> "Group totals and shared expenses"
}

@Composable
private fun FileRow(name: String, sub: String, checked: Boolean) {
    val colors = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accentSoft)
                .border(0.75.dp, colors.accentStrong.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (name.endsWith(".csv")) "CSV" else "JSON",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.accentStrong,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (checked) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(18.dp))
        }
    }
}

/** Layout-shaped cold-start skeleton (controls stay real above it). */
@Composable
private fun ReportsSkeleton() {
    val colors = LocalAppColors.current
    fun sk(modifier: Modifier = Modifier) = modifier.background(colors.shimmerBase).shimmer()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(colors.shimmerBase)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .padding(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f)) {
                        Box(sk(Modifier.width(56.dp).height(12.dp).clip(RoundedCornerShape(6.dp))))
                        Spacer(Modifier.height(8.dp))
                        Box(sk(Modifier.width(76.dp).height(16.dp).clip(RoundedCornerShape(8.dp))))
                    }
                }
            }
        }
        Box(sk(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(20.dp))))
        repeat(3) {
            Box(
                Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp))
                    .background(colors.shimmerBase)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(20.dp)),
            )
        }
    }
}
