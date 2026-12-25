package com.ezfinance.app.ui.feature.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.LedgerRepository
import com.ezfinance.app.ui.common.AppleGroupedCard
import com.ezfinance.app.ui.common.AppleGroupedList
import com.ezfinance.app.ui.common.AppleHairlineDivider
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.ClockIcon
import com.ezfinance.app.ui.common.EZEmptyState
import com.ezfinance.app.ui.common.EZErrorState
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.navigation.RegisterScrollChrome
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalAppSpacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ActivityFilter(val key: String, val label: String) {
    ALL("all", "All"),
    LEDGER("ledger", "Ledger"),
    GROUPS("groups", "Groups"),
    SETTLEMENTS("settlements", "Settlements"),
    LINKS("links", "Links"),
    DISPUTES("disputes", "Disputes & Edits"),
    TRASH("trash", "Trash"),
}

data class SpliteeActivityUiState(
    val rows: List<ActivityRow> = emptyList(),
    val trashedLedger: List<TransactionRow> = emptyList(),
    val filter: ActivityFilter = ActivityFilter.ALL,
    val banner: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

class SpliteeActivityViewModel(
    private val repository: ActivityRepository = ActivityRepository(),
    private val ledgerRepository: LedgerRepository = LedgerRepository(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(SpliteeActivityUiState())
    val uiState: StateFlow<SpliteeActivityUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val sharedKinds = setOf("ledger", "group", "split", "settle", "contact_link", "proposal", "dispute", "batch")
            val trashed = runCatching {
                if (OfflineRuntime.isInitialized) {
                    val uid = OfflineRuntime.activeUserId()
                    OfflineRuntime.engine.listLedgerEntries(uid, "ledger").filter { it.deletedAt != null }
                } else emptyList()
            }.getOrDefault(emptyList())

            repository.loadActivity().fold(
                onSuccess = { feed ->
                    val relevant = feed.rows.filter { row ->
                        row.groupId != null || sharedKinds.any { row.kind.contains(it, ignoreCase = true) }
                    }
                    _uiState.update {
                        it.copy(
                            rows = relevant,
                            trashedLedger = trashed,
                            isLoading = false,
                        )
                    }
                },
                onFailure = { throwable ->
                    _uiState.update {
                        it.copy(isLoading = false, error = throwable.message ?: "Could not load shared activity")
                    }
                },
            )
        }
    }

    fun selectFilter(filter: ActivityFilter) = _uiState.update { it.copy(filter = filter) }
    fun clearBanner() = _uiState.update { it.copy(banner = null) }

    fun restoreLedgerEntry(id: String) {
        viewModelScope.launch {
            ledgerRepository.restore(listOf(id), includePairedWallet = true).onSuccess {
                _uiState.update { it.copy(banner = "Entry and paired wallet link restored") }
                load()
            }
        }
    }
}

/** Shared Activity: unified timeline across Ledger, Groups, Settlements, Friend Links, Disputes & Trash restore. */
@Composable
fun SpliteeActivityScreen(
    viewModel: SpliteeActivityViewModel = androidx.lifecycle.viewmodel.compose.viewModel { SpliteeActivityViewModel() },
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val spacing = LocalAppSpacing.current
    val colors = LocalAppColors.current
    LaunchedEffect(Unit) { viewModel.load() }
    val listState = rememberLazyListState()
    RegisterScrollChrome(listState)

    val filteredRows = state.rows.filter { row ->
        val k = row.kind.lowercase()
        when (state.filter) {
            ActivityFilter.ALL -> true
            ActivityFilter.LEDGER -> k.contains("ledger")
            ActivityFilter.GROUPS -> row.groupId != null || k.contains("group") || k.contains("split")
            ActivityFilter.SETTLEMENTS -> k.contains("settl") || k.contains("batch")
            ActivityFilter.LINKS -> k.contains("link") || k.contains("claim")
            ActivityFilter.DISPUTES -> k.contains("disput") || k.contains("propos")
            ActivityFilter.TRASH -> false
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = spacing.pageMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.banner?.let { banner ->
            AppleGroupedCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, color = colors.success, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearBanner) { Text("OK") }
                }
            }
        }

        EZPillRow(
            options = ActivityFilter.entries,
            selected = state.filter,
            onSelect = viewModel::selectFilter,
            label = { f ->
                if (f == ActivityFilter.TRASH && state.trashedLedger.isNotEmpty()) "${f.label} (${state.trashedLedger.size})"
                else f.label
            },
        )

        when {
            state.isLoading -> EZSkeleton(rows = 5)
            state.error != null -> EZErrorState(message = state.error!!, onRetry = viewModel::load)
            state.filter == ActivityFilter.TRASH -> {
                if (state.trashedLedger.isEmpty()) {
                    EZEmptyState(
                        icon = ClockIcon,
                        title = "Trash is empty",
                        subtitle = "Soft-deleted Ledger entries can be restored here along with paired wallet transactions.",
                        primaryActionLabel = "Back to All",
                        onPrimaryAction = { viewModel.selectFilter(ActivityFilter.ALL) },
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 104.dp),
                    ) {
                        state.trashedLedger.forEach { entry ->
                            item(key = "trash-${entry.id}") {
                                AppleGroupedCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.description.ifBlank { "Ledger entry" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${money(entry.currency, entry.amount)} · Deleted ${entry.deletedAt?.take(10).orEmpty()}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = { viewModel.restoreLedgerEntry(entry.id) },
                                            modifier = Modifier.testTag("activity_restore_${entry.id}"),
                                        ) { Text("Restore") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            filteredRows.isEmpty() -> EZEmptyState(
                icon = ClockIcon,
                title = "No shared activity yet",
                subtitle = "Ledger IOUs, Split expenses, Friend links, Disputes, and Settlements will appear here.",
                primaryActionLabel = "Refresh",
                onPrimaryAction = viewModel::load,
            )
            else -> {
                val grouped = filteredRows.groupBy { it.createdAt.take(10).ifBlank { "Recent" } }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 104.dp),
                ) {
                    grouped.forEach { (day, dayRows) ->
                        item(key = "hdr-$day") { AppleSectionHeader(title = day) }
                        item(key = "grp-$day") {
                            AppleGroupedList {
                                dayRows.forEachIndexed { index, row ->
                                    if (index > 0) AppleHairlineDivider(startInset = 64.dp)
                                    val time = row.createdAt.drop(11).take(5).ifBlank { "" }
                                    AppleListRow(
                                        title = row.summary,
                                        subtitle = if (time.isNotEmpty()) time else null,
                                        leading = {
                                            AppleIconBadge(
                                                icon = ClockIcon,
                                                tint = colors.accentStrong,
                                                containerColor = colors.accentSoft,
                                            )
                                        },
                                        trailing = {
                                            AppleStatusPill(
                                                text = row.kind.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
