package com.ezfinance.app.ui.feature.groups

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.repository.GroupMemberInput
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.feature.shared.sharedMoney
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                cur.append('"')
                i++
            }
            ch == '"' -> inQuotes = !inQuotes
            ch == ',' && !inQuotes -> {
                result += cur.toString().trim()
                cur.setLength(0)
            }
            else -> cur.append(ch)
        }
        i++
    }
    result += cur.toString().trim()
    return result
}

private fun detectColumn(headers: List<String>, vararg hints: String): Int {
    headers.forEachIndexed { idx, h ->
        val low = h.lowercase()
        if (hints.any { low.contains(it) }) return idx
    }
    return -1
}

private data class ParsedImportRow(
    val title: String,
    val amount: Double,
    val date: String,
    val payerRaw: String,
    val category: String,
    val notes: String,
)

/**
 * Full-screen **CSV Import** flow for a group (NO dock, NO app header, zero storage permissions via SAF):
 * 1. Pick `.csv` file with `OpenDocument`.
 * 2. Match columns (Title, Amount, Date, Payer, Category).
 * 3. Match unique payer names to existing group members (or auto-create as guest).
 * 4. Preview valid rows & total before committing as equal-split group expenses.
 */
@Composable
fun GroupCsvImportScreen(
    groupId: String,
    onBack: () -> Unit,
    onImported: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val currentUserId = remember { OfflineRuntime.activeUserId() }

    var summary by remember { mutableStateOf<GroupSummary?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var headers by remember { mutableStateOf<List<String>>(emptyList()) }
    var rawRows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var titleCol by remember { mutableIntStateOf(-1) }
    var amountCol by remember { mutableIntStateOf(-1) }
    var dateCol by remember { mutableIntStateOf(-1) }
    var payerCol by remember { mutableIntStateOf(-1) }
    var categoryCol by remember { mutableIntStateOf(-1) }
    val memberMap = remember { mutableStateMapOf<String, String>() } // rawPayer -> memberKey or "__new__"
    var isBusy by remember { mutableStateOf(false) }

    LaunchedEffect(groupId) {
        GroupsRepository().load().onSuccess { list -> summary = list.firstOrNull { it.id == groupId } }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        if (text.isNullOrBlank()) {
            Toast.makeText(context, "Could not read CSV file", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val lines = text.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lines.size < 2) {
            Toast.makeText(context, "CSV needs a header row and at least one data row", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val hdrs = parseCsvLine(lines.first())
        headers = hdrs
        rawRows = lines.drop(1).map(::parseCsvLine)
        fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "import.csv"
        titleCol = detectColumn(hdrs, "title", "desc", "item", "note", "name").takeIf { it >= 0 } ?: 0
        amountCol = detectColumn(hdrs, "amount", "cost", "total", "price", "value").takeIf { it >= 0 } ?: 1.coerceAtMost(hdrs.lastIndex)
        dateCol = detectColumn(hdrs, "date", "day", "time")
        payerCol = detectColumn(hdrs, "paid by", "payer", "paid", "who", "from")
        categoryCol = detectColumn(hdrs, "category", "cat", "type")
        memberMap.clear()
    }

    val parsedRows = remember(rawRows, titleCol, amountCol, dateCol, payerCol, categoryCol) {
        val today = LocalDate.now().toString()
        rawRows.mapNotNull { cols ->
            val amtRaw = cols.getOrNull(amountCol).orEmpty().replace(Regex("[^0-9.-]"), "")
            val amt = amtRaw.toDoubleOrNull()?.let(::abs) ?: return@mapNotNull null
            if (amt <= 0.0) return@mapNotNull null
            val title = cols.getOrNull(titleCol)?.takeIf { it.isNotBlank() } ?: "Imported expense"
            val dateRaw = cols.getOrNull(dateCol).orEmpty().take(10)
            val date = if (Regex("\\d{4}-\\d{2}-\\d{2}").matches(dateRaw)) dateRaw else today
            val payer = cols.getOrNull(payerCol).orEmpty().trim()
            val cat = cols.getOrNull(categoryCol).orEmpty().trim()
            ParsedImportRow(title, amt, date, payer, cat, "")
        }
    }

    val uniquePayers = remember(parsedRows) {
        parsedRows.map { it.payerRaw }.filter { it.isNotBlank() }.distinct()
    }

    // Auto-match payer names to existing group members
    LaunchedEffect(uniquePayers, summary) {
        val members = summary?.members.orEmpty()
        uniquePayers.forEach { p ->
            if (!memberMap.containsKey(p)) {
                val match = members.firstOrNull { it.displayName.equals(p, ignoreCase = true) }
                memberMap[p] = match?.let { it.userId ?: it.id } ?: currentUserId
            }
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("csv_import_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = scheme.onSurface)
            }
            Text("Import CSV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onSurface)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = spacing.pageMargin, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "pick_file") {
                AppleGroupedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (fileName == null) "Choose a CSV file" else "Loaded: $fileName",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Works with Splitwise, spreadsheet, or EZfinance CSV exports. Expenses import as equal splits inside ${summary?.name ?: "this group"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                        AppleSecondaryButton(
                            text = if (fileName == null) "Select CSV file" else "Choose another file",
                            onClick = { openCsvLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                            modifier = Modifier.fillMaxWidth().testTag("csv_pick_file_button"),
                        )
                    }
                }
            }

            if (headers.isNotEmpty()) {
                item(key = "match_columns") {
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Match columns", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            ColumnPickerRow("Title", headers, titleCol) { titleCol = it }
                            ColumnPickerRow("Amount", headers, amountCol) { amountCol = it }
                            ColumnPickerRow("Date (optional)", headers, dateCol, allowNone = true) { dateCol = it }
                            ColumnPickerRow("Paid by (optional)", headers, payerCol, allowNone = true) { payerCol = it }
                            ColumnPickerRow("Category (optional)", headers, categoryCol, allowNone = true) { categoryCol = it }
                        }
                    }
                }

                if (uniquePayers.isNotEmpty() && summary != null) {
                    val g = summary!!
                    item(key = "match_members") {
                        AppleGroupedCard {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Match payers to members", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                uniquePayers.forEach { rawPayer ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(rawPayer, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Row(
                                            Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            g.members.forEach { m ->
                                                val key = m.userId ?: m.id
                                                val sel = memberMap[rawPayer] == key
                                                PillChip(m.displayName, sel) { memberMap[rawPayer] = key }
                                            }
                                            PillChip("+ Create guest", memberMap[rawPayer] == "__new__") { memberMap[rawPayer] = "__new__" }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "preview") {
                    val currency = summary?.currency ?: "INR"
                    val skipped = (rawRows.size - parsedRows.size).coerceAtLeast(0)
                    val totalAmt = parsedRows.sumOf { it.amount }
                    AppleGroupedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Preview (${parsedRows.size} valid)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    sharedMoney(currency, totalAmt),
                                    style = MaterialTheme.typography.titleSmall.merge(AppleTnumStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.success,
                                )
                            }
                            if (skipped > 0) {
                                Text("$skipped row(s) skipped due to missing/zero amount.", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                            }
                            parsedRows.take(5).forEachIndexed { idx, row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(row.date, row.payerRaw.takeIf { it.isNotBlank() }).joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(sharedMoney(currency, row.amount), style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle), fontWeight = FontWeight.SemiBold)
                                }
                                if (idx < minOf(4, parsedRows.lastIndex)) AppleHairlineDivider()
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }

        if (parsedRows.isNotEmpty() && summary != null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.background)
                    .padding(horizontal = spacing.pageMargin, vertical = 14.dp),
            ) {
                EZButton(
                    text = if (isBusy) "Importing…" else "Import ${parsedRows.size} expenses",
                    enabled = !isBusy,
                    onClick = {
                        val g = summary!!
                        scope.launch {
                            isBusy = true
                            val repo = GroupsRepository()
                            val createdKeys = HashMap<String, String>()
                            for (rawPayer in uniquePayers) {
                                if (memberMap[rawPayer] == "__new__") {
                                    repo.addMember(g.id, GroupMemberInput(displayName = rawPayer)).onSuccess { (m, _) ->
                                        createdKeys[rawPayer] = m.userId ?: m.id
                                    }
                                }
                            }
                            val allMemberKeys = (g.members.map { it.userId ?: it.id } + createdKeys.values).distinct()
                            var okCount = 0
                            parsedRows.forEach { row ->
                                val payerKey = when (val mapped = memberMap[row.payerRaw]) {
                                    "__new__" -> createdKeys[row.payerRaw] ?: currentUserId
                                    null -> currentUserId
                                    else -> mapped
                                }
                                repo.createExpense(
                                    groupId = g.id,
                                    title = row.title,
                                    amount = row.amount,
                                    currency = g.currency,
                                    date = row.date,
                                    memberIds = allMemberKeys,
                                    payerUserId = payerKey,
                                    categoryId = row.category.takeIf { it.isNotBlank() },
                                ).onSuccess { okCount++ }
                            }
                            Toast.makeText(context, "Imported $okCount expenses", Toast.LENGTH_SHORT).show()
                            isBusy = false
                            onImported()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("csv_import_confirm_button"),
                )
            }
        }
    }
}

@Composable
private fun ColumnPickerRow(
    label: String,
    headers: List<String>,
    selectedIdx: Int,
    allowNone: Boolean = false,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (allowNone) {
                PillChip("Skip", selectedIdx < 0) { onSelect(-1) }
            }
            headers.forEachIndexed { idx, h ->
                PillChip(h.ifBlank { "Col ${idx + 1}" }, selectedIdx == idx) { onSelect(idx) }
            }
        }
    }
}

@Composable
private fun PillChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(Capsule())
            .background(if (selected) colors.success else scheme.surfaceVariant.copy(alpha = 0.6f))
            .border(0.75.dp, if (selected) colors.success else scheme.outlineVariant.copy(alpha = 0.5f), Capsule())
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else scheme.onSurface,
            maxLines = 1,
        )
    }
}
