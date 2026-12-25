package com.ezfinance.app.ui.feature.groups

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.sync.LocalSyncStore
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.domain.PayerContribution
import com.ezfinance.app.domain.SplitMode
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.feature.shared.applePressClickable
import com.ezfinance.app.ui.feature.shared.sharedCurrencySymbol
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Full-screen, clutter-free **Add / Edit Expense** page (NO dock, NO app header):
 * Styled just like `GroupSettleScreen`:
 * - Clean emerald amount card with auto category pill (`General · auto ▾`).
 * - Description input + compact quick chips (`Swiggy`, `Zomato`, `Uber`, `Blinkit`…).
 * - **3 clean interactive rows opening dedicated bottom sheets**:
 *   1. `Paid by` -> **`Who paid?`** sheet (`One` / `Multiple` payers + live validation)
 *   2. `Split with` -> **`Split with`** sheet (included members checklist)
 *   3. `Splitted` -> **`How to split?`** sheet (`Equally` / `Exact` / `Percent` / `Shares`)
 * - Accurate live balance preview card + `Date`, `Receipt`, and optional `Note` rows.
 * - Sticky bottom emerald `✓ Save expense (₹X)` button (zero PRO upsells).
 */
@Composable
fun GroupAddExpenseScreen(
    groupId: String,
    existingExpenseId: String = "",
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }
    val repo = remember { GroupsRepository() }

    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var existingRow by remember { mutableStateOf<SplitExpenseRow?>(null) }
    var isOnlineGroup by remember { mutableStateOf(false) }

    val doubleMapSaver = remember {
        androidx.compose.runtime.saveable.Saver<Map<String, Double>, String>(
            save = { com.ezfinance.app.ui.feature.shared.encodeDoubleMapJson(it) },
            restore = { com.ezfinance.app.ui.feature.shared.decodeDoubleMapJson(it) },
        )
    }
    var title by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var amountText by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var selectedCategoryKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var dateIso by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var date by remember { mutableStateOf(runCatching { LocalDate.parse(dateIso) }.getOrDefault(LocalDate.now())) }
    LaunchedEffect(date) { dateIso = date.toString() }
    var notes by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var showNotesField by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    var multiPayer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var singlePayerKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(currentUserId) }
    var multiPayerAmounts by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = doubleMapSaver) {
        mutableStateOf<Map<String, Double>>(emptyMap())
    }

    var includedKeys by androidx.compose.runtime.saveable.rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.Saver<Set<String>, ArrayList<String>>(
            save = { ArrayList(it) },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf<Set<String>>(emptySet()) }
    var splitMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(SplitMode.EQUAL) }
    var exactAmounts by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = doubleMapSaver) {
        mutableStateOf<Map<String, Double>>(emptyMap())
    }
    var percentAmounts by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = doubleMapSaver) {
        mutableStateOf<Map<String, Double>>(emptyMap())
    }
    var shareWeights by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = doubleMapSaver) {
        mutableStateOf<Map<String, Double>>(emptyMap())
    }

    var receiptPath by remember { mutableStateOf<String?>(null) }
    var receiptMime by remember { mutableStateOf("image/jpeg") }
    var receiptBytes by remember { mutableStateOf(0L) }

    var showCategorySheet by remember { mutableStateOf(false) }
    var showWhoPaidSheet by remember { mutableStateOf(false) }
    var showSplitWithSheet by remember { mutableStateOf(false) }
    var showSplitMethodSheet by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    var pendingPickUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val uriLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pendingPickUri = uri
    }
    LaunchedEffect(pendingPickUri) {
        val u = pendingPickUri ?: return@LaunchedEffect
        repo.saveReceiptFromUri(context, u).onSuccess { (p, m, b) ->
            receiptPath = p
            receiptMime = m
            receiptBytes = b
        }
        pendingPickUri = null
    }

    var didInitDraft by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(groupId, existingExpenseId) {
        val loaded = repo.load().getOrNull()?.firstOrNull { it.id == groupId } ?: return@LaunchedEffect
        summary = loaded
        isOnlineGroup = LocalSyncStore.profile(groupId)?.isLive == true
        val memberKeys = loaded.members.map { it.userId ?: it.id }.ifEmpty { listOf(currentUserId) }
        val existing = existingExpenseId.takeIf { it.isNotBlank() }?.let { id ->
            loaded.expenses.firstOrNull { it.id == id }
        }
        if (existing != null) {
            existingRow = existing
        }
        if (didInitDraft) return@LaunchedEffect
        didInitDraft = true
        if (existing != null) {
            title = existing.title
            amountText = stripTrailingZeros(existing.amount)
            selectedCategoryKey = existing.categoryId?.takeIf { it.isNotBlank() }
            date = runCatching { LocalDate.parse(existing.date.take(10)) }.getOrDefault(LocalDate.now())
            notes = existing.notes.orEmpty()
            showNotesField = notes.isNotBlank()
            splitMode = when {
                existing.splitRule.startsWith("exact") -> SplitMode.EXACT
                existing.splitRule.startsWith("percent") -> SplitMode.PERCENT
                existing.splitRule.startsWith("shares") -> SplitMode.SHARES
                else -> SplitMode.EQUAL
            }
            val memberById = loaded.members.associateBy { it.id }
            val expShares = loaded.shares.filter { it.splitExpenseId == existing.id }
            val payersMap = mutableMapOf<String, Double>()
            val sharesMap = mutableMapOf<String, Double>()
            val inc = mutableSetOf<String>()
            expShares.forEach { sh ->
                val key = sh.userId ?: sh.groupMemberId?.let { memberById[it]?.userId ?: it } ?: return@forEach
                if (sh.paidAmount > 0.005) payersMap[key] = (payersMap[key] ?: 0.0) + sh.paidAmount
                if (sh.shareAmount > 0.005) {
                    inc.add(key)
                    sharesMap[key] = (sharesMap[key] ?: 0.0) + sh.shareAmount
                }
            }
            includedKeys = inc.ifEmpty { memberKeys.toSet() }
            if (payersMap.size > 1) {
                multiPayer = true
                multiPayerAmounts = payersMap
            } else {
                multiPayer = false
                singlePayerKey = payersMap.keys.firstOrNull() ?: existing.payerUserId ?: memberKeys.first()
            }
            if (splitMode == SplitMode.EXACT) {
                exactAmounts = sharesMap
            } else if (splitMode == SplitMode.PERCENT && existing.amount > 0.0) {
                percentAmounts = sharesMap.mapValues { (_, amt) -> (amt / existing.amount) * 100.0 }
            }
        } else {
            includedKeys = memberKeys.toSet()
            singlePayerKey = memberKeys.firstOrNull { it == currentUserId } ?: memberKeys.first()
        }
    }

    val g = summary
    val members = remember(g, currentUserId) {
        g?.members.orEmpty().map { m ->
            val key = m.userId ?: m.id
            ExpenseMemberOption(
                key = key,
                displayName = m.displayName.ifBlank { "Member" },
                isMe = key == currentUserId,
            )
        }.ifEmpty {
            listOf(ExpenseMemberOption(currentUserId, "You", true))
        }
    }
    val currency = existingRow?.currency ?: g?.currency ?: "INR"
    val currencySymbol = remember(currency) { sharedCurrencySymbol(currency) }
    val totalAmount = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalMinor = remember(totalAmount, currency) { CurrencySpec.toMinorUnits(totalAmount, currency) }
    val resolvedCategory = remember(selectedCategoryKey, title) {
        EXPENSE_CATEGORIES.firstOrNull { it.key == selectedCategoryKey } ?: inferExpenseCategory(title, null)
    }
    val includedList = remember(members, includedKeys) { members.filter { it.key in includedKeys }.ifEmpty { members } }

    // Effective payer totals (quantized to exact integer minor units matching SplitCalculator)
    val effectivePayers: Map<String, Double> = remember(multiPayer, singlePayerKey, multiPayerAmounts, totalAmount) {
        if (multiPayer) multiPayerAmounts.filterValues { it > 0.0 }
        else mapOf(singlePayerKey to totalAmount)
    }
    val payerMinorSum = remember(effectivePayers, currency) {
        effectivePayers.values.sumOf { CurrencySpec.toMinorUnits(it, currency) }
    }
    val payerSum = remember(payerMinorSum, currency) { CurrencySpec.fromMinorUnitsDouble(payerMinorSum, currency) }
    val payersBalanced = !multiPayer || (totalMinor > 0L && payerMinorSum == totalMinor)

    // Effective share calculation for preview & exact validation
    val sharePreviewByKey: Map<String, Double> = remember(splitMode, includedList, totalAmount, exactAmounts, percentAmounts, shareWeights) {
        when (splitMode) {
            SplitMode.EQUAL -> {
                val each = if (includedList.isNotEmpty()) totalAmount / includedList.size else 0.0
                includedList.associate { it.key to each }
            }
            SplitMode.EXACT -> includedList.associate { it.key to (exactAmounts[it.key] ?: 0.0) }
            SplitMode.PERCENT -> includedList.associate { it.key to totalAmount * ((percentAmounts[it.key] ?: 0.0) / 100.0) }
            SplitMode.SHARES -> {
                val weightSum = includedList.sumOf { (shareWeights[it.key] ?: 1.0).coerceAtLeast(0.0) }
                includedList.associate {
                    val w = (shareWeights[it.key] ?: 1.0).coerceAtLeast(0.0)
                    it.key to if (weightSum > 0.0) totalAmount * (w / weightSum) else 0.0
                }
            }
        }
    }
    val exactMinorSum = remember(includedList, exactAmounts, currency) {
        includedList.sumOf { CurrencySpec.toMinorUnits(exactAmounts[it.key] ?: 0.0, currency) }
    }
    val percentSum = remember(includedList, percentAmounts) {
        includedList.fold(BigDecimal.ZERO) { acc, m ->
            acc.add(BigDecimal.valueOf(percentAmounts[m.key] ?: 0.0))
        }
    }
    val splitBalanced = when (splitMode) {
        SplitMode.EQUAL -> includedList.isNotEmpty()
        SplitMode.EXACT -> totalMinor <= 0L || exactMinorSum == totalMinor
        SplitMode.PERCENT -> percentSum.subtract(BigDecimal("100")).abs() <= BigDecimal("0.01")
        SplitMode.SHARES -> includedList.sumOf { shareWeights[it.key] ?: 1.0 } > 0.0
    }

    val canSave = !isBusy && g != null && title.isNotBlank() && totalMinor > 0L &&
        includedList.isNotEmpty() && payersBalanced && splitBalanced

    // Human summaries for the 3 clean rows
    val paidBySummary = when {
        multiPayer && effectivePayers.size > 1 -> "${effectivePayers.size} people (${sharedMoney(currency, payerSum)})"
        multiPayer && effectivePayers.size == 1 -> {
            val onlyKey = effectivePayers.keys.first()
            val name = members.firstOrNull { it.key == onlyKey }?.shortName ?: "Member"
            "$name (${sharedMoney(currency, payerSum)})"
        }
        multiPayer -> "Pick payers"
        else -> {
            val name = members.firstOrNull { it.key == singlePayerKey }?.shortName ?: "You"
            "$name (100%)"
        }
    }
    val splitWithSummary = when {
        includedList.size == members.size -> "Everyone (${members.size})"
        includedList.size <= 2 -> includedList.joinToString(", ") { it.shortName }
        else -> "${includedList.size} people"
    }
    val splitMethodSummary = when (splitMode) {
        SplitMode.EQUAL -> if (totalAmount > 0.0 && includedList.isNotEmpty()) {
            "Equally · ${sharedMoney(currency, totalAmount / includedList.size)} each"
        } else "Equally"
        SplitMode.EXACT -> "Exact amounts"
        SplitMode.PERCENT -> "By percentage"
        SplitMode.SHARES -> "By shares"
    }

    fun validationMessage(): String? {
        if (g == null) return "Group is still loading. Please wait a moment."
        if (totalMinor <= 0L) return "Enter an amount greater than 0."
        if (title.isBlank()) return "Enter what this expense was for."
        if (includedList.isEmpty()) return "Select at least one person to split with."
        if (multiPayer && !payersBalanced) {
            val diff = totalAmount - payerSum
            return if (diff > 0) "Paid by total is short by ${sharedMoney(currency, diff)}. Tap Paid by to balance."
            else "Paid by total is over by ${sharedMoney(currency, abs(diff))}. Tap Paid by to balance."
        }
        if (!splitBalanced) {
            return when (splitMode) {
                SplitMode.EXACT -> {
                    val diff = CurrencySpec.fromMinorUnitsDouble(totalMinor - exactMinorSum, currency)
                    if (diff > 0) "Exact split is short by ${sharedMoney(currency, diff)}. Tap Splitted to fix."
                    else "Exact split is over by ${sharedMoney(currency, abs(diff))}. Tap Splitted to fix."
                }
                SplitMode.PERCENT -> "Percentages must add up to exactly 100%. Tap Splitted to fix."
                SplitMode.SHARES -> "Total shares must be greater than zero. Tap Splitted to fix."
                SplitMode.EQUAL -> "Select at least one person to split with."
            }
        }
        return null
    }

    fun submitExpense() {
        if (isBusy) return
        val invalid = validationMessage()
        if (invalid != null || g == null) {
            saveError = invalid ?: "Could not save expense."
            return
        }
        val parsed = CurrencySpec.parseDecimalOrNull(amountText)
        if (parsed == null) {
            saveError = "Enter a valid number for the amount."
            return
        }
        val amountDec = CurrencySpec.quantize(parsed, currency)
        val payers = if (multiPayer) {
            effectivePayers.mapNotNull { (k, v) ->
                val q = CurrencySpec.quantize(v, currency)
                if (q > BigDecimal.ZERO) PayerContribution(k, q) else null
            }
        } else {
            listOf(PayerContribution(singlePayerKey, amountDec))
        }
        val incKeys = includedList.map { it.key }
        val exactMap = if (splitMode == SplitMode.EXACT) {
            incKeys.associateWith { CurrencySpec.quantize(exactAmounts[it] ?: 0.0, currency) }
        } else emptyMap()
        val pctMap = if (splitMode == SplitMode.PERCENT) {
            incKeys.associateWith { BigDecimal.valueOf(percentAmounts[it] ?: 0.0) }
        } else emptyMap()
        val shareMap = if (splitMode == SplitMode.SHARES) {
            incKeys.associateWith { BigDecimal.valueOf(shareWeights[it] ?: 1.0) }
        } else emptyMap()

        saveError = null
        isBusy = true
        scope.launch {
            repo.saveExpense(
                groupId = groupId,
                title = title.trim(),
                amount = amountDec,
                currency = currency,
                date = date.toString(),
                mode = splitMode,
                includedMemberKeys = incKeys,
                payers = payers,
                exactAmounts = exactMap,
                percentages = pctMap,
                shareWeights = shareMap,
                notes = notes.ifBlank { null },
                categoryId = selectedCategoryKey ?: resolvedCategory.key.takeIf { it != "general" },
                receiptLocalPath = receiptPath,
                receiptMime = receiptMime,
                receiptBytes = receiptBytes,
                existingExpenseId = existingRow?.id,
            ).onSuccess {
                Toast.makeText(context, if (existingRow == null) "Expense added" else "Expense updated", Toast.LENGTH_SHORT).show()
                isBusy = false
                onBack()
            }.onFailure { err ->
                val msg = err.message ?: "Could not save expense. Please check all fields."
                saveError = msg
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                isBusy = false
            }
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("add_expense_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text(
                if (existingRow == null) "Add expense" else "Edit expense",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }

        if (g == null) {
            Box(Modifier.padding(spacing.pageMargin)) { EZSkeleton(rows = 5) }
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.pageMargin, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Hero Emerald Amount Card (calm, Settle-up style)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.success.copy(alpha = 0.14f))
                        .border(1.dp, colors.success.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Category auto pill
                        Row(
                            Modifier
                                .applePressClickable(pressedScale = 0.95f) { showCategorySheet = true }
                                .testTag("add_expense_category_pill")
                                .clip(Capsule())
                                .background(scheme.surface.copy(alpha = 0.72f))
                                .border(0.75.dp, colors.success.copy(alpha = 0.35f), Capsule())
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(resolvedCategory.emoji, fontSize = 14.sp)
                            Text(
                                if (selectedCategoryKey == null) "${resolvedCategory.label} · auto" else resolvedCategory.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.success,
                            )
                            Icon(SharedIcons.ChevronDown, contentDescription = "Pick category", tint = colors.success, modifier = Modifier.size(15.dp))
                        }

                        // Large centered amount input
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                currencySymbol,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalAmount > 0.0) colors.success else scheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(contentAlignment = Alignment.Center) {
                                if (amountText.isEmpty()) {
                                    Text(
                                        "0",
                                        style = MaterialTheme.typography.displayMedium.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    )
                                }
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { amountText = cleanDecimalInput(it); saveError = null },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.displayMedium.merge(AppleTnumStyle).copy(
                                        color = scheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    ),
                                    cursorBrush = SolidColor(colors.success),
                                    modifier = Modifier.width(190.dp).testTag("add_expense_amount_input"),
                                )
                            }
                        }

                        Text("For ${g.name}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }

                // Title & Quick chips card
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.success.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(resolvedCategory.emoji, fontSize = 21.sp)
                            }
                            Box(Modifier.weight(1f)) {
                                if (title.isEmpty()) {
                                    Text(
                                        "What was it for?",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    )
                                }
                                BasicTextField(
                                    value = title,
                                    onValueChange = { title = it; saveError = null },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = scheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    cursorBrush = SolidColor(colors.success),
                                    modifier = Modifier.fillMaxWidth().testTag("add_expense_title_input"),
                                )
                            }
                        }

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            QUICK_EXPENSE_CHIPS.forEach { chip ->
                                val active = title.equals(chip.label, ignoreCase = true)
                                Row(
                                    Modifier
                                        .applePressClickable(pressedScale = 0.94f) {
                                            title = chip.label
                                            selectedCategoryKey = chip.categoryKey
                                            saveError = null
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) colors.success.copy(alpha = 0.18f) else scheme.surfaceVariant.copy(alpha = 0.5f))
                                        .border(
                                            0.75.dp,
                                            if (active) colors.success else scheme.outlineVariant.copy(alpha = 0.45f),
                                            RoundedCornerShape(10.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(chip.emoji, fontSize = 13.sp)
                                    Text(
                                        chip.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) colors.success else scheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }

                // Clean 3-row split card (Paid by / Split with / Splitted) opening dedicated bottom sheets
                AppleGroupedCard {
                    Column {
                        CleanOptionRow(
                            icon = SharedIcons.Wallet,
                            label = "Paid by",
                            value = paidBySummary,
                            valueTint = if (payersBalanced) colors.success else colors.warning,
                            testTag = "add_expense_paid_by_row",
                            onClick = { showWhoPaidSheet = true },
                        )
                        AppleHairlineDivider(startInset = 52.dp)
                        CleanOptionRow(
                            icon = SharedIcons.Users,
                            label = "Split with",
                            value = splitWithSummary,
                            valueTint = colors.success,
                            testTag = "add_expense_split_with_row",
                            onClick = { showSplitWithSheet = true },
                        )
                        AppleHairlineDivider(startInset = 52.dp)
                        CleanOptionRow(
                            icon = SharedIcons.Sliders,
                            label = "Splitted",
                            value = splitMethodSummary,
                            valueTint = if (splitBalanced) colors.success else colors.warning,
                            testTag = "add_expense_split_method_row",
                            onClick = { showSplitMethodSheet = true },
                        )
                    }
                }

                // Live validation warning for multi-payer mismatch
                if (multiPayer && totalAmount > 0.0 && !payersBalanced) {
                    val diff = totalAmount - payerSum
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.warning.copy(alpha = 0.14f))
                            .border(0.75.dp, colors.warning.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .clickable { showWhoPaidSheet = true }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (diff > 0) "${sharedMoney(currency, diff)} still unpaid — tap to fix"
                            else "${sharedMoney(currency, abs(diff))} too much — tap to fix",
                            style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warning,
                        )
                        Icon(SharedIcons.ChevronRight, contentDescription = null, tint = colors.warning, modifier = Modifier.size(16.dp))
                    }
                }

                // Accurate live balance impact card
                if (totalAmount > 0.0 && includedList.isNotEmpty() && payersBalanced) {
                    val myPaid = effectivePayers[currentUserId] ?: 0.0
                    val myShare = sharePreviewByKey[currentUserId] ?: 0.0
                    val myNet = myPaid - myShare
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (splitMode == SplitMode.EQUAL) {
                                    "${sharedMoney(currency, totalAmount / includedList.size)} / person · ${includedList.size} ${if (includedList.size == 1) "person" else "people"}"
                                } else {
                                    "${splitRuleTitle(splitMode.wireName)} · ${includedList.size} ${if (includedList.size == 1) "person" else "people"}"
                                },
                                style = MaterialTheme.typography.labelMedium.merge(AppleTnumStyle),
                                color = scheme.onSurfaceVariant,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column {
                                    Text("You paid", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                                    Text(
                                        sharedMoney(currency, myPaid),
                                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = scheme.onSurface,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        when {
                                            myNet > 0.01 -> "You get back"
                                            myNet < -0.01 -> "You owe"
                                            else -> "Settled"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            myNet > 0.01 -> colors.success
                                            myNet < -0.01 -> colors.warning
                                            else -> scheme.onSurfaceVariant
                                        },
                                    )
                                    Text(
                                        sharedMoney(currency, abs(myNet)),
                                        style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            myNet > 0.01 -> colors.success
                                            myNet < -0.01 -> colors.warning
                                            else -> scheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Date, Receipt & optional Note card
                AppleGroupedCard {
                    Column {
                        val today = LocalDate.now()
                        val dateLabel = when (date) {
                            today -> "Today, ${date.format(DateTimeFormatter.ofPattern("d MMM", locale))}"
                            today.minusDays(1) -> "Yesterday, ${date.format(DateTimeFormatter.ofPattern("d MMM", locale))}"
                            else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale))
                        }
                        CleanOptionRow(
                            icon = SharedIcons.Calendar,
                            label = "Date",
                            value = dateLabel,
                            valueTint = scheme.onSurface,
                            testTag = "add_expense_date_row",
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                                    date.year,
                                    date.monthValue - 1,
                                    date.dayOfMonth,
                                ).show()
                            },
                        )
                        AppleHairlineDivider(startInset = 52.dp)
                        CleanOptionRow(
                            icon = SharedIcons.Receipt,
                            label = "Receipt",
                            value = if (receiptPath != null) "Attached (${receiptBytes / 1024} KB)" else "Optional",
                            valueTint = if (receiptPath != null) colors.success else scheme.onSurfaceVariant,
                            testTag = "add_expense_receipt_row",
                            onClick = {
                                uriLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                        )
                        AppleHairlineDivider(startInset = 52.dp)
                        if (!showNotesField) {
                            CleanOptionRow(
                                icon = SharedIcons.Edit,
                                label = "Note",
                                value = "Add a note",
                                valueTint = scheme.onSurfaceVariant,
                                testTag = "add_expense_note_toggle",
                                onClick = { showNotesField = true },
                            )
                        } else {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceVariant.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(SharedIcons.Edit, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                                Box(Modifier.weight(1f)) {
                                    if (notes.isEmpty()) {
                                        Text("Add a note…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant.copy(alpha = 0.65f))
                                    }
                                    BasicTextField(
                                        value = notes,
                                        onValueChange = { notes = it },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                                        cursorBrush = SolidColor(colors.success),
                                        modifier = Modifier.fillMaxWidth().testTag("add_expense_note_input"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Bottom Save bar
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.background)
                    .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                saveError?.let { err ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.destructive.copy(alpha = 0.12f))
                            .border(0.75.dp, colors.destructive.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("add_expense_error_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            err,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.destructive,
                        )
                    }
                }
                val saveLabel = when {
                    isBusy -> "Saving…"
                    existingRow != null && totalAmount > 0.0 -> "Update expense (${sharedMoney(currency, totalAmount)})"
                    existingRow != null -> "Update expense"
                    totalAmount > 0.0 -> "Save expense (${sharedMoney(currency, totalAmount)})"
                    else -> "Save expense"
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .applePressClickable(enabled = !isBusy, pressedScale = 0.97f) { submitExpense() }
                        .testTag("add_expense_save_button")
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (canSave) colors.success else colors.success.copy(alpha = 0.45f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(SharedIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(saveLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text(
                    if (isOnlineGroup) "Everyone in ${g.name} sees this instantly"
                    else "Saved locally on this device",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showCategorySheet) {
        ExpenseCategoryPickerSheet(
            selectedKey = selectedCategoryKey,
            onSelect = { picked ->
                selectedCategoryKey = picked?.key
                showCategorySheet = false
            },
            onDismiss = { showCategorySheet = false },
        )
    }

    if (showWhoPaidSheet) {
        WhoPaidSheet(
            members = members,
            totalAmount = totalAmount,
            currency = currency,
            currencySymbol = currencySymbol,
            initialMulti = multiPayer,
            initialSinglePayerKey = singlePayerKey,
            initialMultiAmounts = if (multiPayer) multiPayerAmounts else mapOf(singlePayerKey to totalAmount),
            onConfirmOne = { key ->
                multiPayer = false
                singlePayerKey = key
                showWhoPaidSheet = false
            },
            onConfirmMultiple = { amounts ->
                multiPayer = true
                multiPayerAmounts = amounts
                showWhoPaidSheet = false
            },
            onDismiss = { showWhoPaidSheet = false },
        )
    }

    if (showSplitWithSheet) {
        SplitWithSheet(
            members = members,
            totalAmount = totalAmount,
            currency = currency,
            initialSelectedKeys = includedKeys.ifEmpty { members.map { it.key }.toSet() },
            onConfirm = { picked ->
                includedKeys = picked
                showSplitWithSheet = false
            },
            onDismiss = { showSplitWithSheet = false },
        )
    }

    if (showSplitMethodSheet) {
        SplitMethodSheet(
            includedMembers = includedList,
            totalAmount = totalAmount,
            currency = currency,
            currencySymbol = currencySymbol,
            initialMode = splitMode,
            initialExact = exactAmounts,
            initialPercent = percentAmounts,
            initialShares = shareWeights,
            onConfirm = { mode, exact, pct, shares ->
                splitMode = mode
                exactAmounts = exact
                percentAmounts = pct
                shareWeights = shares
                showSplitMethodSheet = false
            },
            onDismiss = { showSplitMethodSheet = false },
        )
    }
}

@Composable
private fun CleanOptionRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueTint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.surfaceVariant.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.labelLarge.merge(AppleTnumStyle),
                fontWeight = FontWeight.SemiBold,
                color = valueTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
            Icon(SharedIcons.ChevronDown, contentDescription = null, tint = valueTint, modifier = Modifier.size(16.dp))
        }
    }
}
