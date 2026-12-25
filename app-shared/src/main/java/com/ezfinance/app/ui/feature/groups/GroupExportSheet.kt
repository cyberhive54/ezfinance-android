package com.ezfinance.app.ui.feature.groups

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.sync.BackupManager
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.EZButton
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun csvCell(raw: String): String {
    val safe = if (raw.isNotEmpty() && raw.first() in charArrayOf('=', '+', '-', '@')) "'$raw" else raw
    return if (safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')) {
        "\"${safe.replace("\"", "\"\"")}\""
    } else {
        safe
    }
}

fun buildGroupCsv(summary: GroupSummary, memberNames: Map<String, String>): String {
    val sb = StringBuilder()
    sb.appendLine("Type,Date,Title,Category,Amount,Currency,Paid By,Split Rule,Notes")
    summary.expenses.sortedBy { it.date }.forEach { e ->
        val payer = e.payerUserId?.let { memberNames[it] ?: it } ?: ""
        sb.appendLine(
            listOf(
                "expense",
                e.date,
                e.title,
                e.categoryId.orEmpty(),
                e.amount.toString(),
                e.currency,
                payer,
                e.splitRule,
                e.notes.orEmpty(),
            ).joinToString(",") { csvCell(it) },
        )
    }
    summary.settlements.sortedBy { it.date }.forEach { s ->
        val from = memberNames[s.fromUserId] ?: s.fromUserId
        val to = memberNames[s.toUserId] ?: s.toUserId
        sb.appendLine(
            listOf(
                "settlement",
                s.date,
                "$from paid $to",
                "Settlement",
                s.amount.toString(),
                s.currency,
                from,
                s.method,
                s.notes.orEmpty(),
            ).joinToString(",") { csvCell(it) },
        )
    }
    return sb.toString()
}

fun buildGroupJson(summary: GroupSummary, memberNames: Map<String, String>): String {
    val root = JSONObject()
    root.put("groupId", summary.id)
    root.put("name", summary.name)
    root.put("currency", summary.currency)
    val membersArr = JSONArray()
    summary.members.forEach { m ->
        membersArr.put(
            JSONObject()
                .put("id", m.id)
                .put("displayName", m.displayName)
                .put("status", m.status),
        )
    }
    root.put("members", membersArr)
    val expArr = JSONArray()
    summary.expenses.sortedBy { it.date }.forEach { e ->
        expArr.put(
            JSONObject()
                .put("id", e.id)
                .put("title", e.title)
                .put("amount", e.amount)
                .put("currency", e.currency)
                .put("date", e.date)
                .put("payer", e.payerUserId?.let { memberNames[it] ?: it }.orEmpty())
                .put("category", e.categoryId.orEmpty())
                .put("splitRule", e.splitRule)
                .put("notes", e.notes.orEmpty()),
        )
    }
    root.put("expenses", expArr)
    val stArr = JSONArray()
    summary.settlements.sortedBy { it.date }.forEach { s ->
        stArr.put(
            JSONObject()
                .put("id", s.id)
                .put("from", memberNames[s.fromUserId] ?: s.fromUserId)
                .put("to", memberNames[s.toUserId] ?: s.toUserId)
                .put("amount", s.amount)
                .put("currency", s.currency)
                .put("date", s.date)
                .put("method", s.method)
                .put("notes", s.notes.orEmpty()),
        )
    }
    root.put("settlements", stArr)
    return root.toString(2)
}

/**
 * Clean **Export group** bottom sheet supporting CSV, JSON, and portable `.ezgroup` snapshots.
 * Every format supports both SAF **Save file** and Android **Share**.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupExportSheet(
    summary: GroupSummary,
    memberNames: Map<String, String>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeName = remember(summary.name) {
        summary.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "group" }
    }
    var pendingSaveStagedName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSaveDisplayName by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        val staged = pendingSaveStagedName
        val display = pendingSaveDisplayName ?: "export"
        pendingSaveStagedName = null
        pendingSaveDisplayName = null
        val bytes = com.ezfinance.app.ui.feature.shared.consumePendingExportBytes(context, staged)
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                Toast.makeText(context, "Saved $display", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not save file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchStagedSave(displayName: String, bytes: ByteArray) {
        com.ezfinance.app.ui.feature.shared.stagePendingExportBytes(context, displayName, bytes)
            .onSuccess { staged ->
                pendingSaveStagedName = staged
                pendingSaveDisplayName = displayName
                saveLauncher.launch(displayName)
            }
            .onFailure { err ->
                Toast.makeText(context, err.message ?: "Could not prepare export", Toast.LENGTH_SHORT).show()
            }
    }

    fun shareBytes(fileName: String, mime: String, bytes: ByteArray) {
        runCatching {
            val file = BackupManager.writeTempShareFile(context, fileName, bytes)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Export ${summary.name}"))
        }.onFailure { err ->
            Toast.makeText(context, err.message ?: "Could not share file", Toast.LENGTH_SHORT).show()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(title = "Export ${summary.name}", onClose = onDismiss)
            Text(
                "${summary.expenses.size} expenses and ${summary.settlements.size} payments ready to export.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ExportFormatCard(
                title = "Spreadsheet (CSV)",
                subtitle = "Opens in Excel, Google Sheets, or Numbers",
                saveTag = "export_csv_save",
                shareTag = "export_csv_share",
                onSave = {
                    val bytes = buildGroupCsv(summary, memberNames).toByteArray(Charsets.UTF_8)
                    launchStagedSave("$safeName.csv", bytes)
                },
                onShare = {
                    val bytes = buildGroupCsv(summary, memberNames).toByteArray(Charsets.UTF_8)
                    shareBytes("$safeName.csv", "text/csv", bytes)
                },
            )

            ExportFormatCard(
                title = "Structured Data (JSON)",
                subtitle = "Complete machine-readable backup of expenses & members",
                saveTag = "export_json_save",
                shareTag = "export_json_share",
                onSave = {
                    val bytes = buildGroupJson(summary, memberNames).toByteArray(Charsets.UTF_8)
                    launchStagedSave("$safeName.json", bytes)
                },
                onShare = {
                    val bytes = buildGroupJson(summary, memberNames).toByteArray(Charsets.UTF_8)
                    shareBytes("$safeName.json", "application/json", bytes)
                },
            )

            ExportFormatCard(
                title = "EZfinance Snapshot (.ezgroup)",
                subtitle = "Best for moving this group to another phone or friend",
                saveTag = "export_ezgroup_save",
                shareTag = "export_ezgroup_share",
                onSave = {
                    scope.launch {
                        BackupManager.buildEzGroupPackage(
                            groupId = summary.id,
                            groupName = summary.name,
                            emoji = summary.icon ?: "🍕",
                            type = "Group",
                            currency = summary.currency,
                            passphrase = null,
                        ).onSuccess { bytes ->
                            val fname = BackupManager.defaultGroupFileName(summary.name)
                            launchStagedSave(fname, bytes)
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onShare = {
                    scope.launch {
                        BackupManager.buildEzGroupPackage(
                            groupId = summary.id,
                            groupName = summary.name,
                            emoji = summary.icon ?: "🍕",
                            type = "Group",
                            currency = summary.currency,
                            passphrase = null,
                        ).onSuccess { bytes ->
                            shareBytes(BackupManager.defaultGroupFileName(summary.name), "application/octet-stream", bytes)
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ExportFormatCard(
    title: String,
    subtitle: String,
    saveTag: String,
    shareTag: String,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    AppleGroupedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppleSecondaryButton(text = "Save file", onClick = onSave, modifier = Modifier.weight(1f).testTag(saveTag))
                EZButton(text = "Share", onClick = onShare, modifier = Modifier.weight(1f).testTag(shareTag))
            }
        }
    }
}
