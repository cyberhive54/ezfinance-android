package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.model.CaptureRuleKind
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.captureRuleKindOf
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZCard
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.EZSkeleton
import com.ezfinance.app.ui.common.SelectorTrack
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CaptureRulesUiState(
    val selectedKind: CaptureRuleKind = CaptureRuleKind.ACCOUNT_MAP,
    val rules: List<CaptureRuleRow> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
    val contacts: List<ContactRow> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

class CaptureRulesViewModel(
    private val capture: CaptureRepository = CaptureRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(CaptureRulesUiState())
    val uiState: StateFlow<CaptureRulesUiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val rules = capture.listRules().getOrDefault(emptyList())
            val accounts = accountsRepository.load().getOrNull()?.accounts?.filter { it.isActive }.orEmpty()
            val categories = transactionsRepository.load().getOrNull()?.categories?.filter { it.isActive }.orEmpty()
            val contacts = contactsRepository.load().getOrNull()?.contacts?.map { it.contact }.orEmpty()
            val groups = groupsRepository.load().getOrNull()?.filter { !it.archived }.orEmpty()
            _uiState.update {
                it.copy(
                    rules = rules,
                    accounts = accounts,
                    categories = categories,
                    contacts = contacts,
                    groups = groups,
                    isLoading = false,
                )
            }
        }
    }

    fun selectKind(kind: CaptureRuleKind) {
        _uiState.update { it.copy(selectedKind = kind, error = null, message = null) }
    }

    fun saveRule(keyword: String, category: String?, accountId: String?) {
        val clean = keyword.trim().lowercase()
        if (clean.isBlank()) {
            _uiState.update { it.copy(error = "Enter a valid rule pattern.") }
            return
        }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.upsertRule(clean, category, accountId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, message = "Rule saved.") }
                    load()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not save rule") }
                },
            )
        }
    }

    fun deleteRule(rule: CaptureRuleRow) {
        if (rule.id.isBlank()) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.deleteRule(rule.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, message = "Rule deleted.") }
                    load()
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not delete rule") }
                },
            )
        }
    }
}

private fun kindLabel(kind: CaptureRuleKind): String = when (kind) {
    CaptureRuleKind.ACCOUNT_MAP -> "Bank & Cards"
    CaptureRuleKind.CATEGORY_MAP -> "Merchants"
    CaptureRuleKind.PERSON_MAP -> "People & Groups"
}

@Composable
fun CaptureRulesScreen(
    viewModel: CaptureRulesViewModel = androidx.lifecycle.viewmodel.compose.viewModel { CaptureRulesViewModel() },
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalAppColors.current
    var editorRule by remember { mutableStateOf<CaptureRuleRow?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.load() }

    val filtered = remember(state.rules, state.selectedKind) {
        state.rules.filter { captureRuleKindOf(it) == state.selectedKind }
    }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleHeroCard(accentColor = colors.accent) {
            Text(
                "Capture mapping rules",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Edit how SMS bank headers, card endings, merchants, and people link automatically during live detection and inbox scans.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SelectorTrack(
            options = CaptureRuleKind.entries,
            selected = state.selectedKind,
            onSelect = viewModel::selectKind,
            label = ::kindLabel,
            badgeFor = { k -> state.rules.count { captureRuleKindOf(it) == k }.takeIf { it > 0 } },
            modifier = Modifier.testTag("capture_rules_tabs"),
        )

        EZButton(
            text = when (state.selectedKind) {
                CaptureRuleKind.ACCOUNT_MAP -> "Add bank or card rule"
                CaptureRuleKind.CATEGORY_MAP -> "Add merchant rule"
                CaptureRuleKind.PERSON_MAP -> "Add person or group rule"
            },
            onClick = { creatingNew = true },
            modifier = Modifier.testTag("add_capture_rule_button"),
        )

        state.message?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = colors.success)
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
        }

        when {
            state.isLoading -> EZSkeleton(rows = 3)
            filtered.isEmpty() -> Text(
                when (state.selectedKind) {
                    CaptureRuleKind.ACCOUNT_MAP -> "No bank or card rules yet. Linking a wallet in Inbox saves one here automatically."
                    CaptureRuleKind.CATEGORY_MAP -> "No merchant category rules yet. Approving an item with a category learns one automatically."
                    CaptureRuleKind.PERSON_MAP -> "No people or group rules yet. Booking Lent, Borrowed, or Group expenses creates one automatically."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(filtered, key = { it.id.ifBlank { it.merchantKeyword } }) { rule ->
                    RuleCard(
                        rule = rule,
                        kind = state.selectedKind,
                        state = state,
                        onEdit = { editorRule = rule },
                        onDelete = { viewModel.deleteRule(rule) },
                    )
                }
            }
        }
    }

    if (creatingNew || editorRule != null) {
        RuleEditorSheet(
            kind = state.selectedKind,
            existing = editorRule,
            state = state,
            onDismiss = {
                creatingNew = false
                editorRule = null
            },
            onSave = { keyword, category, accountId ->
                viewModel.saveRule(keyword, category, accountId)
                creatingNew = false
                editorRule = null
            },
        )
    }
}

@Composable
private fun RuleCard(
    rule: CaptureRuleRow,
    kind: CaptureRuleKind,
    state: CaptureRulesUiState,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalAppColors.current
    val headline = when (kind) {
        CaptureRuleKind.ACCOUNT_MAP -> {
            val parts = rule.merchantKeyword.removePrefix("acct:").split(":")
            val bank = parts.getOrNull(0)?.uppercase().orEmpty()
            val last4 = parts.getOrNull(1)?.takeIf { it.isNotBlank() && it != "*" }
            listOfNotNull(bank, last4?.let { "··$it" }).joinToString(" ")
        }
        CaptureRuleKind.PERSON_MAP -> rule.merchantKeyword.removePrefix("person:")
        CaptureRuleKind.CATEGORY_MAP -> rule.merchantKeyword
    }
    val targetText = when (kind) {
        CaptureRuleKind.ACCOUNT_MAP -> {
            val wallet = state.accounts.firstOrNull { it.id == rule.accountId }
            wallet?.let { "${it.name}${it.last4?.let { l -> " ··$l" } ?: ""}" } ?: "Unknown wallet"
        }
        CaptureRuleKind.CATEGORY_MAP -> {
            val cat = rule.category ?: "Uncategorised"
            val wallet = state.accounts.firstOrNull { it.id == rule.accountId }?.name
            listOfNotNull(cat, wallet?.let { "Wallet: $it" }).joinToString(" · ")
        }
        CaptureRuleKind.PERSON_MAP -> {
            if (rule.category == "group") {
                val grp = state.groups.firstOrNull { it.id == rule.accountId }
                "Group: ${grp?.name ?: "Unknown group"}"
            } else {
                val contact = state.contacts.firstOrNull { it.id == rule.accountId }
                "Contact: ${contact?.name ?: "Unknown contact"}"
            }
        }
    }

    EZCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(headline, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                AppleStatusPill(
                    text = targetText,
                    color = colors.accentStrong,
                    backgroundColor = colors.accentSoft,
                )
            }
            IconButton(
                onClick = onEdit,
                enabled = !state.isBusy,
                modifier = Modifier.testTag("edit_rule_${rule.id}"),
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit rule")
            }
            IconButton(
                onClick = onDelete,
                enabled = !state.isBusy,
                modifier = Modifier.testTag("delete_rule_${rule.id}"),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete rule", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleEditorSheet(
    kind: CaptureRuleKind,
    existing: CaptureRuleRow?,
    state: CaptureRulesUiState,
    onDismiss: () -> Unit,
    onSave: (keyword: String, category: String?, accountId: String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nonCash = remember(state.accounts) {
        state.accounts.filter { !it.type.equals("cash", ignoreCase = true) }.ifEmpty { state.accounts }
    }
    var bankKeyText by remember(existing) {
        mutableStateOf(
            existing?.merchantKeyword?.removePrefix("acct:")?.substringBefore(":")?.uppercase() ?: "",
        )
    }
    var last4Text by remember(existing) {
        val raw = existing?.merchantKeyword?.removePrefix("acct:")?.substringAfter(":", "").orEmpty()
        mutableStateOf(if (raw == "*") "" else raw)
    }
    var keywordText by remember(existing) {
        mutableStateOf(
            when (kind) {
                CaptureRuleKind.PERSON_MAP -> existing?.merchantKeyword?.removePrefix("person:") ?: ""
                else -> existing?.merchantKeyword ?: ""
            },
        )
    }
    var selectedAccountId by remember(existing, nonCash) {
        mutableStateOf(existing?.accountId ?: nonCash.firstOrNull()?.id)
    }
    var selectedCategory by remember(existing) {
        mutableStateOf(existing?.category ?: state.categories.firstOrNull()?.name ?: "Uncategorised")
    }
    var personMode by remember(existing) {
        mutableStateOf(existing?.category ?: "contact")
    }
    var selectedPersonTargetId by remember(existing) {
        mutableStateOf(
            existing?.accountId ?: if (personMode == "group") state.groups.firstOrNull()?.id else state.contacts.firstOrNull()?.id,
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSheetHeader(
                title = if (existing == null) "New rule" else "Edit rule",
                onClose = onDismiss,
            )

            when (kind) {
                CaptureRuleKind.ACCOUNT_MAP -> {
                    EZField("Bank sender key (e.g. HDFCBK, SBI)", bankKeyText, { bankKeyText = it.uppercase() })
                    EZField("Card / account last 4 digits (optional)", last4Text, {
                        last4Text = it.filter { ch -> ch.isDigit() }.take(4)
                    })
                    Text("Target wallet", style = MaterialTheme.typography.labelMedium)
                    EZPillRow(
                        options = nonCash,
                        selected = nonCash.firstOrNull { it.id == selectedAccountId },
                        onSelect = { selectedAccountId = it.id },
                        label = { w -> listOfNotNull(w.name, w.last4?.let { "··$it" }).joinToString(" ") },
                    )
                    EZButton(
                        "Save bank rule",
                        onClick = {
                            val bk = bankKeyText.trim().lowercase()
                            val l4 = last4Text.trim().ifBlank { "*" }
                            if (bk.isNotBlank() && selectedAccountId != null) {
                                onSave("acct:$bk:$l4", null, selectedAccountId)
                            }
                        },
                        enabled = bankKeyText.isNotBlank() && selectedAccountId != null,
                        modifier = Modifier.testTag("save_rule_confirm_button"),
                    )
                }
                CaptureRuleKind.CATEGORY_MAP -> {
                    EZField("Merchant keyword (e.g. swiggy)", keywordText, { keywordText = it })
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    val cats = (listOf("Uncategorised") + state.categories.map { it.name }).distinct()
                    EZPillRow(
                        options = cats,
                        selected = selectedCategory,
                        onSelect = { selectedCategory = it },
                        label = { it },
                    )
                    if (state.accounts.isNotEmpty()) {
                        Text("Optional wallet override", style = MaterialTheme.typography.labelMedium)
                        EZPillRow(
                            options = listOf<Account?>(null) + state.accounts,
                            selected = state.accounts.firstOrNull { it.id == selectedAccountId },
                            onSelect = { selectedAccountId = it?.id },
                            label = { a -> a?.name ?: "None" },
                        )
                    }
                    EZButton(
                        "Save merchant rule",
                        onClick = { onSave(keywordText.trim().lowercase(), selectedCategory, selectedAccountId) },
                        enabled = keywordText.isNotBlank(),
                        modifier = Modifier.testTag("save_rule_confirm_button"),
                    )
                }
                CaptureRuleKind.PERSON_MAP -> {
                    EZField("Sender / merchant name keyword", keywordText, { keywordText = it })
                    EZPillRow(
                        options = listOf("contact" to "Contact", "group" to "Group"),
                        selected = listOf("contact" to "Contact", "group" to "Group").first { it.first == personMode },
                        onSelect = {
                            personMode = it.first
                            selectedPersonTargetId = if (it.first == "group") {
                                state.groups.firstOrNull()?.id
                            } else {
                                state.contacts.firstOrNull()?.id
                            }
                        },
                        label = { it.second },
                    )
                    if (personMode == "group") {
                        EZPillRow(
                            options = state.groups,
                            selected = state.groups.firstOrNull { it.id == selectedPersonTargetId },
                            onSelect = { selectedPersonTargetId = it.id },
                            label = { it.name },
                        )
                    } else {
                        EZPillRow(
                            options = state.contacts,
                            selected = state.contacts.firstOrNull { it.id == selectedPersonTargetId },
                            onSelect = { selectedPersonTargetId = it.id },
                            label = { it.name },
                        )
                    }
                    EZButton(
                        "Save person/group rule",
                        onClick = {
                            val clean = keywordText.trim().lowercase()
                            if (clean.isNotBlank() && selectedPersonTargetId != null) {
                                onSave("person:$clean", personMode, selectedPersonTargetId)
                            }
                        },
                        enabled = keywordText.isNotBlank() && selectedPersonTargetId != null,
                        modifier = Modifier.testTag("save_rule_confirm_button"),
                    )
                }
            }
        }
    }
}
