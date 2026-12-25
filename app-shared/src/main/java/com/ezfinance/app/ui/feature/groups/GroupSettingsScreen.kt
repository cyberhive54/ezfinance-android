package com.ezfinance.app.ui.feature.groups

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.GroupBudgetRow
import com.ezfinance.app.data.model.GroupCategoryRow
import com.ezfinance.app.data.model.NudgeType
import com.ezfinance.app.data.model.RecurringBillRow
import com.ezfinance.app.data.model.RecurringConfirmationRow
import com.ezfinance.app.data.model.SettleScheduleMode
import com.ezfinance.app.data.model.SharedNotificationPrefRow
import com.ezfinance.app.data.model.SharedNudgeRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.SharedHubV8Repository
import com.ezfinance.app.data.sync.BackupManager
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.data.sync.NostrRelayPool
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.SharedHubLogic
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

/**
 * Dedicated **Group Settings** screen (no Invite/members/roles — those live on their own pages):
 * - Budgets (group cap, shared per-person cap alerts, opt-in capped-carryover rollover, bars-vs-cap chart)
 * - Categories (locked defaults + add custom)
 * - Currency & accounts (single currency + per-group outgoing/incoming wallet overrides)
 * - Dates (start/end + auto-archive at end)
 * - Recurring payments (weekly/monthly/custom, stops at group end date, remind-then-confirm)
 * - Settle-up schedule (Manual / Monthly / At end / On due date)
 * - Notifications (mute, hourly digest, quiet hours 23:00–07:00)
 * - Export (CSV / .ezgroup / JSON — no PDF — section checkboxes + date-range filter)
 * - Archive / Restore (asks resume sync vs keep local-only on restore)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupSettingsScreen(
    summary: GroupSummary,
    onBack: () -> Unit,
    onChanged: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    val currentUserId = remember { OfflineRuntime.activeUserId() }
    val isOnline = remember(summary.id) { LocalSyncStore.profile(summary.id)?.isLive == true }

    // Budgets
    var budget by remember(summary.id) { mutableStateOf(GroupBudgetRow(groupId = summary.id, baseCurrency = summary.currency)) }
    var groupCapText by remember(summary.id) { mutableStateOf("") }
    var perPersonCapText by remember(summary.id) { mutableStateOf("") }

    // Categories
    var categories by remember(summary.id) { mutableStateOf<List<GroupCategoryRow>>(SharedHubLogic.DEFAULT_GROUP_CATEGORIES) }
    var newCategoryText by remember { mutableStateOf("") }

    // Wallets
    var wallets by remember { mutableStateOf<List<AccountRow>>(emptyList()) }
    var walletOutId by remember(summary.id) { mutableStateOf(summary.walletOutOverrideId) }
    var walletInId by remember(summary.id) { mutableStateOf(summary.walletInOverrideId) }

    // Dates & Schedule
    var startDate by remember(summary.id) { mutableStateOf(summary.startDate.orEmpty()) }
    var endDate by remember(summary.id) { mutableStateOf(summary.endDate.orEmpty()) }
    var autoArchiveAtEnd by remember(summary.id) { mutableStateOf(summary.autoArchiveAtEnd) }
    var settleSchedule by remember(summary.id) { mutableStateOf(summary.settleSchedule) }
    var settleDayOfMonth by remember(summary.id) { mutableStateOf(summary.settleDayOfMonth.coerceIn(1, 28)) }
    var settleDueDate by remember(summary.id) { mutableStateOf(summary.settleNextDueDate.orEmpty()) }
    var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "start" | "end" | "settle_due" | "bill_due"

    // Recurring
    var bills by remember(summary.id) { mutableStateOf<List<RecurringBillRow>>(emptyList()) }
    var billConfirmations by remember(summary.id) { mutableStateOf<Map<String, List<RecurringConfirmationRow>>>(emptyMap()) }
    var newBillTitle by remember { mutableStateOf("") }
    var newBillAmount by remember { mutableStateOf("") }
    var newBillInterval by remember { mutableStateOf("monthly") }
    var newBillDueDate by remember { mutableStateOf(LocalDate.now().plusDays(7).toString()) }

    // Notifications
    var notifPref by remember(summary.id) {
        mutableStateOf(SharedNotificationPrefRow("group_${summary.id}", "group", summary.id))
    }

    // Export
    var exportFormat by remember { mutableStateOf("csv") }
    var incExpenses by remember { mutableStateOf(true) }
    var incSettlements by remember { mutableStateOf(true) }
    var incMembers by remember { mutableStateOf(true) }
    var incCategories by remember { mutableStateOf(true) }
    var incSettings by remember { mutableStateOf(true) }
    var incReceipts by remember { mutableStateOf(true) }
    var exportFrom by remember { mutableStateOf("") }
    var exportTo by remember { mutableStateOf("") }

    // Archive / Restore dialogs
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showRestoreChoice by remember { mutableStateOf(false) }

    suspend fun reloadAll() {
        SharedHubV8Repository.getGroupBudget(summary.id)?.let { b ->
            budget = b
            groupCapText = b.groupCapMinor?.let { "%.2f".format(java.util.Locale.US, CurrencySpec.fromMinorUnits(it, b.baseCurrency)) }.orEmpty()
            perPersonCapText = b.perPersonCapMinor?.let { "%.2f".format(java.util.Locale.US, CurrencySpec.fromMinorUnits(it, b.baseCurrency)) }.orEmpty()
        }
        categories = SharedHubV8Repository.listGroupCategories(summary.id)
        bills = SharedHubV8Repository.listRecurringBills(summary.id)
        billConfirmations = bills.associate { it.id to SharedHubV8Repository.listConfirmations(it.id, it.nextDueDate) }
        notifPref = SharedHubV8Repository.getNotificationPref("group", summary.id)
        wallets = runCatching { OfflineRuntime.engine.listAccounts(currentUserId) }.getOrDefault(emptyList())
    }

    LaunchedEffect(summary.id) { reloadAll() }

    suspend fun notifyMajorChange(message: String, type: NudgeType = NudgeType.GROUP_ENDED) {
        SharedHubV8Repository.saveNudge(
            SharedNudgeRow(
                id = "",
                nudgeType = type.key,
                direction = "outgoing",
                groupId = summary.id,
                targetName = summary.name,
                senderName = LocalSyncStore.identity().displayName.ifBlank { "You" },
                message = message,
            ),
        )
    }

    val budgetStatus = remember(budget, summary.expenses, summary.shares, startDate, endDate) {
        SharedHubLogic.computeGroupBudgetStatus(
            budget = budget,
            expenses = summary.expenses,
            shares = summary.shares,
            startDateIso = startDate.ifBlank { null },
            endDateIso = endDate.ifBlank { null },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("group_settings_back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                "Group settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Budgets (Group cap + shared per-person cap alerts + opt-in rollover + bars-vs-cap chart)
            item(key = "budgets") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Budgets (${budget.baseCurrency})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Period: ${budgetStatus.period.label} · Alerts at 50%, 70%, 80%, 90%, 100%",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = groupCapText,
                            onValueChange = { groupCapText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Group cap (full expenses)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("settings_group_cap_input"),
                        )
                        OutlinedTextField(
                            value = perPersonCapText,
                            onValueChange = { perPersonCapText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Shared per-person cap (alerts only)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("settings_per_person_cap_input"),
                        )
                        Row(
                            Modifier.fillMaxWidth().clickable { budget = budget.copy(rolloverEnabled = !budget.rolloverEnabled) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Carry over unspent budget", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Capped at 1× base cap into the next period", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = budget.rolloverEnabled,
                                onCheckedChange = { budget = budget.copy(rolloverEnabled = it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.success),
                                modifier = Modifier.testTag("settings_rollover_switch"),
                            )
                        }
                        // Bars-vs-cap history chart (group-level only; no per-person progress rows)
                        if (budgetStatus.effectiveCapMinor > 0L) {
                            Row(
                                Modifier.fillMaxWidth().height(92.dp).padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                val maxVal = maxOf(
                                    budgetStatus.effectiveCapMinor,
                                    budgetStatus.history.maxOfOrNull { maxOf(it.spentMinor, it.capMinor) } ?: 1L,
                                ).coerceAtLeast(1L)
                                budgetStatus.history.forEach { bar ->
                                    val frac = (bar.spentMinor.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                                    val overCap = bar.capMinor > 0L && bar.spentMinor > bar.capMinor
                                    Column(
                                        Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .height((64f * frac).dp)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(if (overCap) colors.destructive else colors.success),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(bar.label, fontSize = 10.sp, color = scheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                            Text(
                                "This period: ${sharedMoney(budget.baseCurrency, CurrencySpec.fromMinorUnits(budgetStatus.spentMinor, budget.baseCurrency))} of ${sharedMoney(budget.baseCurrency, CurrencySpec.fromMinorUnits(budgetStatus.effectiveCapMinor, budget.baseCurrency))} (${budgetStatus.pct}%)",
                                style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
                                color = if (budgetStatus.pct >= 100) colors.destructive else scheme.onSurfaceVariant,
                            )
                        }
                        EZButton(
                            text = "Save budget",
                            onClick = {
                                scope.launch {
                                    val gCap = groupCapText.toDoubleOrNull()?.takeIf { it > 0 }?.let { CurrencySpec.toMinorUnits(it, summary.currency) }
                                    val ppCap = perPersonCapText.toDoubleOrNull()?.takeIf { it > 0 }?.let { CurrencySpec.toMinorUnits(it, summary.currency) }
                                    val saved = SharedHubV8Repository.saveGroupBudget(
                                        budget.copy(baseCurrency = summary.currency, groupCapMinor = gCap, perPersonCapMinor = ppCap),
                                    )
                                    budget = saved
                                    OfflineRuntime.engine.insertGroupActivity(
                                        currentUserId, summary.id, "budget_updated",
                                        "Updated group budget settings", "group", summary.id,
                                    )
                                    notifyMajorChange("Budget updated for ${summary.name}", NudgeType.BUDGET_ALERT)
                                    Toast.makeText(context, "Budget saved", Toast.LENGTH_SHORT).show()
                                    onChanged()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_save_budget"),
                        )
                    }
                }
            }

            // 2. Categories (defaults locked; custom addable)
            item(key = "categories") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Categories", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.forEach { cat ->
                                Row(
                                    Modifier
                                        .clip(Capsule())
                                        .background(if (cat.isDefault) scheme.surfaceVariant.copy(alpha = 0.5f) else colors.accentSoft)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text("${cat.emoji} ${cat.name}", style = MaterialTheme.typography.labelSmall)
                                    if (cat.isDefault) {
                                        Icon(Icons.Rounded.Lock, contentDescription = "Locked default", modifier = Modifier.size(11.dp), tint = scheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newCategoryText,
                                onValueChange = { newCategoryText = it },
                                label = { Text("Custom category") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_new_category_input"),
                            )
                            TextButton(
                                onClick = {
                                    val clean = newCategoryText.trim()
                                    if (clean.isEmpty()) return@TextButton
                                    scope.launch {
                                        SharedHubV8Repository.addCustomCategory(summary.id, clean)
                                        OfflineRuntime.engine.insertGroupActivity(
                                            currentUserId, summary.id, "category_added",
                                            "Added custom category $clean", "group", summary.id,
                                        )
                                        newCategoryText = ""
                                        categories = SharedHubV8Repository.listGroupCategories(summary.id)
                                        Toast.makeText(context, "Added $clean", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_add_category_button"),
                            ) { Text("Add", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            // 3. Currency & accounts (wallet overrides)
            item(key = "wallets") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Currency & accounts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Group currency: ${summary.currency} (single currency for new expenses)",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        if (wallets.isNotEmpty()) {
                            Text("Outgoing wallet override", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WalletChip("Hub default", walletOutId == null) { walletOutId = null }
                                wallets.forEach { w ->
                                    WalletChip(w.name, walletOutId == w.id) { walletOutId = w.id }
                                }
                            }
                            Text("Incoming wallet override", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                WalletChip("Hub default", walletInId == null) { walletInId = null }
                                wallets.forEach { w ->
                                    WalletChip(w.name, walletInId == w.id) { walletInId = w.id }
                                }
                            }
                            AppleSecondaryButton(
                                text = "Save wallet overrides",
                                onClick = {
                                    scope.launch {
                                        GroupsRepository().updateGroup(
                                            groupId = summary.id,
                                            name = summary.name,
                                            icon = summary.icon,
                                            color = summary.color,
                                            simplifyDebts = summary.simplifyDebts,
                                            archived = summary.archived,
                                            walletOutOverrideId = walletOutId,
                                            walletInOverrideId = walletInId,
                                            activityMessage = "Updated group wallet overrides",
                                        ).onSuccess {
                                            Toast.makeText(context, "Wallet overrides saved", Toast.LENGTH_SHORT).show()
                                            onChanged()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("settings_save_wallets"),
                            )
                        }
                    }
                }
            }

            // 4. Dates & Auto-archive
            item(key = "dates") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Dates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppleSecondaryButton(
                                text = if (startDate.isBlank()) "Start date" else "Start: $startDate",
                                onClick = { pickingDateTarget = "start" },
                                modifier = Modifier.weight(1f).testTag("settings_start_date"),
                            )
                            AppleSecondaryButton(
                                text = if (endDate.isBlank()) "End date" else "End: $endDate",
                                onClick = { pickingDateTarget = "end" },
                                modifier = Modifier.weight(1f).testTag("settings_end_date"),
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { autoArchiveAtEnd = !autoArchiveAtEnd },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-archive at end date", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("Moves group to archive after end date passes", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = autoArchiveAtEnd,
                                onCheckedChange = { autoArchiveAtEnd = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.success),
                                modifier = Modifier.testTag("settings_auto_archive_switch"),
                            )
                        }
                        AppleSecondaryButton(
                            text = "Save dates",
                            onClick = {
                                scope.launch {
                                    GroupsRepository().updateGroup(
                                        groupId = summary.id,
                                        name = summary.name,
                                        icon = summary.icon,
                                        color = summary.color,
                                        simplifyDebts = summary.simplifyDebts,
                                        archived = summary.archived,
                                        startDate = startDate.ifBlank { null },
                                        endDate = endDate.ifBlank { null },
                                        autoArchiveAtEnd = autoArchiveAtEnd,
                                        activityMessage = "Updated group dates",
                                    ).onSuccess {
                                        notifyMajorChange("Dates updated for ${summary.name}")
                                        Toast.makeText(context, "Dates saved", Toast.LENGTH_SHORT).show()
                                        onChanged()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_save_dates"),
                        )
                    }
                }
            }

            // 5. Settle-up schedule
            item(key = "settle_schedule") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Settle-up schedule", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Sends two reminders: day before and on the due date.",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SettleScheduleMode.entries.forEach { mode ->
                                WalletChip(mode.label, settleSchedule == mode.key) { settleSchedule = mode.key }
                            }
                        }
                        if (settleSchedule == SettleScheduleMode.MONTHLY.key) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Day of month: $settleDayOfMonth", style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { settleDayOfMonth = (settleDayOfMonth - 1).coerceAtLeast(1) }) { Text("−") }
                                TextButton(onClick = { settleDayOfMonth = (settleDayOfMonth + 1).coerceAtMost(28) }) { Text("+") }
                            }
                        }
                        if (settleSchedule == SettleScheduleMode.ON_DUE_DATE.key) {
                            AppleSecondaryButton(
                                text = if (settleDueDate.isBlank()) "Pick due date" else "Due: $settleDueDate",
                                onClick = { pickingDateTarget = "settle_due" },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AppleSecondaryButton(
                            text = "Save schedule",
                            onClick = {
                                scope.launch {
                                    GroupsRepository().updateGroup(
                                        groupId = summary.id,
                                        name = summary.name,
                                        icon = summary.icon,
                                        color = summary.color,
                                        simplifyDebts = summary.simplifyDebts,
                                        archived = summary.archived,
                                        settleSchedule = settleSchedule,
                                        settleDayOfMonth = settleDayOfMonth,
                                        settleNextDueDate = settleDueDate.ifBlank { null },
                                        activityMessage = "Updated settle-up schedule to ${SettleScheduleMode.fromKey(settleSchedule).label}",
                                    ).onSuccess {
                                        Toast.makeText(context, "Schedule saved", Toast.LENGTH_SHORT).show()
                                        onChanged()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_save_schedule"),
                        )
                    }
                }
            }

            // 6. Recurring payments (remind-then-confirm; stops at group end date)
            item(key = "recurring") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Recurring payments", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Reminders fire 3, 2, 1 days before and on the due date. Stops at group end date.",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                        bills.forEach { bill ->
                            val confs = billConfirmations[bill.id].orEmpty()
                            val unconfirmed = SharedHubLogic.unconfirmedActiveMembers(
                                isOnlineGroup = isOnline,
                                splitMembers = summary.members.filter { bill.splitMemberIds.isEmpty() || it.id in bill.splitMemberIds },
                                confirmations = confs,
                            )
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${bill.title} · ${bill.intervalKind}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${sharedMoney(bill.currency, CurrencySpec.fromMinorUnits(bill.amountMinor, bill.currency))} · Due ${bill.nextDueDate}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    if (unconfirmed.isNotEmpty()) {
                                        Text(
                                            "Waiting for: ${unconfirmed.joinToString { it.displayName }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.warning,
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            val meMember = summary.members.firstOrNull { it.userId == currentUserId }
                                            if (meMember != null) {
                                                SharedHubV8Repository.confirmRecurringShare(bill.id, summary.id, bill.nextDueDate, meMember.id)
                                            }
                                            // Auto-confirm placeholders (R4)
                                            summary.members.filter { it.status == "placeholder" }.forEach { pm ->
                                                SharedHubV8Repository.confirmRecurringShare(bill.id, summary.id, bill.nextDueDate, pm.id, autoConfirmed = true)
                                            }
                                            reloadAll()
                                            Toast.makeText(context, "Confirmed your share", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                ) { Text("Confirm") }
                            }
                            AppleHairlineDivider()
                        }
                        OutlinedTextField(
                            value = newBillTitle,
                            onValueChange = { newBillTitle = it },
                            label = { Text("Bill title (e.g. WiFi, Rent)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_new_bill_title"),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newBillAmount,
                                onValueChange = { newBillAmount = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Amount") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            AppleSecondaryButton(
                                text = newBillDueDate,
                                onClick = { pickingDateTarget = "bill_due" },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("weekly", "monthly", "custom").forEach { kind ->
                                WalletChip(kind.replaceFirstChar(Char::uppercase), newBillInterval == kind) { newBillInterval = kind }
                            }
                        }
                        AppleSecondaryButton(
                            text = "Add recurring bill",
                            onClick = {
                                val title = newBillTitle.trim()
                                val amt = newBillAmount.toDoubleOrNull()?.takeIf { it > 0 } ?: return@AppleSecondaryButton
                                if (title.isEmpty()) return@AppleSecondaryButton
                                scope.launch {
                                    SharedHubV8Repository.saveRecurringBill(
                                        RecurringBillRow(
                                            id = "rb_${UUID.randomUUID()}",
                                            groupId = summary.id,
                                            title = title,
                                            amountMinor = CurrencySpec.toMinorUnits(amt, summary.currency),
                                            currency = summary.currency,
                                            intervalKind = newBillInterval,
                                            nextDueDate = newBillDueDate,
                                            splitMemberIds = summary.members.map { it.id },
                                        ),
                                    )
                                    OfflineRuntime.engine.insertGroupActivity(
                                        currentUserId, summary.id, "recurring_added",
                                        "Added recurring bill $title", "group", summary.id,
                                    )
                                    newBillTitle = ""
                                    newBillAmount = ""
                                    reloadAll()
                                    Toast.makeText(context, "Added $title", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_add_bill_button"),
                        )
                    }
                }
            }

            // 7. Notifications
            item(key = "notifications") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notifications", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        SettingSwitchRow("Mute this group", "Silence pushes for this group", notifPref.muted) { v ->
                            val next = notifPref.copy(muted = v)
                            notifPref = next
                            scope.launch {
                                SharedHubV8Repository.saveNotificationPref(next)
                                OfflineRuntime.engine.insertGroupActivity(currentUserId, summary.id, "notif_prefs", "Updated notification settings", "group", summary.id)
                            }
                        }
                        SettingSwitchRow("Hourly digest", "Batch updates at most once per hour", notifPref.digestMode) { v ->
                            val next = notifPref.copy(digestMode = v)
                            notifPref = next
                            scope.launch { SharedHubV8Repository.saveNotificationPref(next) }
                        }
                        SettingSwitchRow("Quiet hours (23:00–07:00)", "Applies to actionable nudges only; activity stays instant", notifPref.quietHoursEnabled) { v ->
                            val next = notifPref.copy(quietHoursEnabled = v)
                            notifPref = next
                            scope.launch { SharedHubV8Repository.saveNotificationPref(next) }
                        }
                    }
                }
            }

            // 8. Export (CSV, .ezgroup, JSON — NO PDF — section checkboxes + date range)
            item(key = "export") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Export", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("csv" to "CSV", "ezgroup" to ".ezgroup", "json" to "JSON").forEach { (k, label) ->
                                WalletChip(label, exportFormat == k) { exportFormat = k }
                            }
                        }
                        ExportCheck("Expenses", incExpenses) { incExpenses = it }
                        ExportCheck("Settlements", incSettlements) { incSettlements = it }
                        ExportCheck("Members", incMembers) { incMembers = it }
                        ExportCheck("Categories", incCategories) { incCategories = it }
                        ExportCheck("Settings", incSettings) { incSettings = it }
                        ExportCheck("Receipts & notes", incReceipts) { incReceipts = it }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppleSecondaryButton(
                                text = if (exportFrom.isBlank()) "From date" else exportFrom,
                                onClick = { pickingDateTarget = "export_from" },
                                modifier = Modifier.weight(1f),
                            )
                            AppleSecondaryButton(
                                text = if (exportTo.isBlank()) "To date" else exportTo,
                                onClick = { pickingDateTarget = "export_to" },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        EZButton(
                            text = "Export ${exportFormat.uppercase()}",
                            onClick = {
                                scope.launch {
                                    val opts = SharedHubLogic.GroupExportOptions(
                                        format = exportFormat,
                                        includeExpenses = incExpenses,
                                        includeSettlements = incSettlements,
                                        includeMembers = incMembers,
                                        includeCategories = incCategories,
                                        includeSettings = incSettings,
                                        includeReceipts = incReceipts,
                                        dateFrom = exportFrom.ifBlank { null },
                                        dateTo = exportTo.ifBlank { null },
                                    )
                                    val fileResult = runCatching {
                                        when (exportFormat) {
                                            "ezgroup" -> {
                                                val bytes = BackupManager.buildEzGroupPackage(
                                                    groupId = summary.id,
                                                    groupName = summary.name,
                                                    emoji = summary.icon ?: "✨",
                                                    type = summary.groupType,
                                                    currency = summary.currency,
                                                    passphrase = null,
                                                ).getOrThrow()
                                                BackupManager.writeTempShareFile(context, BackupManager.defaultGroupFileName(summary.name), bytes)
                                            }
                                            "json" -> {
                                                val text = SharedHubLogic.exportGroupJson(summary, categories, budget, opts)
                                                File(context.cacheDir, "${summary.name.replace(" ", "_")}.json").apply { writeText(text) }
                                            }
                                            else -> {
                                                val text = SharedHubLogic.exportGroupCsv(summary, categories, opts)
                                                File(context.cacheDir, "${summary.name.replace(" ", "_")}.csv").apply { writeText(text) }
                                            }
                                        }
                                    }
                                    fileResult.onSuccess { file ->
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "*/*"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Export ${summary.name}"))
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("settings_export_button"),
                        )
                    }
                }
            }

            // 9. Archive / Restore
            item(key = "archive") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (summary.archived) "Restore group" else "Archive group", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (summary.archived) "This group is read-only, paused from syncing, and excluded from People balances."
                            else "Archiving makes the group read-only, pauses syncing, hides it from active lists, and excludes it from People balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        AppleSecondaryButton(
                            text = if (summary.archived) "Restore group" else "Archive group",
                            onClick = { if (summary.archived) showRestoreChoice = true else showArchiveConfirm = true },
                            modifier = Modifier.fillMaxWidth().testTag("settings_archive_button"),
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showArchiveConfirm) {
        AlertDialog(
            onDismissRequest = { showArchiveConfirm = false },
            title = { Text("Archive \"${summary.name}\"?", fontWeight = FontWeight.Bold) },
            text = { Text("It becomes read-only, pauses syncing, hides from active lists, and won't count in People balances.") },
            confirmButton = {
                TextButton(onClick = {
                    showArchiveConfirm = false
                    scope.launch {
                        GroupsRepository().updateGroup(
                            groupId = summary.id,
                            name = summary.name,
                            icon = summary.icon,
                            color = summary.color,
                            simplifyDebts = summary.simplifyDebts,
                            archived = true,
                            activityMessage = "Archived group ${summary.name}",
                        ).onSuccess {
                            LocalSyncStore.profile(summary.id)?.let { p ->
                                LocalSyncStore.upsertProfile(p.copy(autoSync = false))
                            }
                            notifyMajorChange("${summary.name} was archived", NudgeType.GROUP_ENDED)
                            onChanged()
                            onBack()
                        }
                    }
                }) { Text("Archive", color = colors.warning, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showArchiveConfirm = false }) { Text("Cancel") } },
        )
    }

    if (showRestoreChoice) {
        AlertDialog(
            onDismissRequest = { showRestoreChoice = false },
            title = { Text("Restore \"${summary.name}\"", fontWeight = FontWeight.Bold) },
            text = { Text("Do you want to resume online sync or keep this group local-only?") },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreChoice = false
                    scope.launch {
                        GroupsRepository().updateGroup(
                            groupId = summary.id,
                            name = summary.name,
                            icon = summary.icon,
                            color = summary.color,
                            simplifyDebts = summary.simplifyDebts,
                            archived = false,
                            activityMessage = "Restored group with sync resumed",
                        ).onSuccess {
                            LocalSyncStore.profile(summary.id)?.let { p ->
                                LocalSyncStore.upsertProfile(p.copy(autoSync = true))
                            }
                            onChanged()
                        }
                    }
                }) { Text("Resume sync", color = colors.success, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestoreChoice = false
                    scope.launch {
                        GroupsRepository().updateGroup(
                            groupId = summary.id,
                            name = summary.name,
                            icon = summary.icon,
                            color = summary.color,
                            simplifyDebts = summary.simplifyDebts,
                            archived = false,
                            activityMessage = "Restored group as local-only",
                        ).onSuccess {
                            LocalSyncStore.profile(summary.id)?.let { p ->
                                LocalSyncStore.upsertProfile(p.copy(autoSync = false))
                            }
                            onChanged()
                        }
                    }
                }) { Text("Keep local-only") }
            },
        )
    }

    if (pickingDateTarget != null) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { pickingDateTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val iso = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                        when (pickingDateTarget) {
                            "start" -> startDate = iso
                            "end" -> endDate = iso
                            "settle_due" -> settleDueDate = iso
                            "bill_due" -> newBillDueDate = iso
                            "export_from" -> exportFrom = iso
                            "export_to" -> exportTo = iso
                        }
                    }
                    pickingDateTarget = null
                }) { Text("OK", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { pickingDateTarget = null }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
}

@Composable
private fun WalletChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .applePressClickable(pressedScale = 0.94f, onClick = onClick)
            .clip(Capsule())
            .background(if (selected) colors.success.copy(alpha = 0.2f) else scheme.surfaceVariant.copy(alpha = 0.5f))
            .border(1.dp, if (selected) colors.success else scheme.outlineVariant.copy(alpha = 0.4f), Capsule())
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.success else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = colors.success),
        )
    }
}

@Composable
private fun ExportCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
