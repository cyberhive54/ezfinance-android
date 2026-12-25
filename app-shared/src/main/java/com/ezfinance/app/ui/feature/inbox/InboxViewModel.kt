package com.ezfinance.app.ui.feature.inbox

import android.content.Context
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.capture.BackfillRunState
import com.ezfinance.app.data.capture.BackfillService
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.capture.CaptureQueue
import com.ezfinance.app.data.capture.CaptureSaveTarget
import com.ezfinance.app.data.capture.CaptureTypeScore
import com.ezfinance.app.data.capture.CaptureTypeScorer
import com.ezfinance.app.data.capture.LiveCaptureProcessor
import com.ezfinance.app.data.capture.ScanEnhanceNoKeyException
import com.ezfinance.app.data.capture.ScanImageIO
import com.ezfinance.app.data.capture.SenderKind
import com.ezfinance.app.data.capture.classifySender
import com.ezfinance.app.data.capture.confidencePctForTier
import com.ezfinance.app.data.capture.enhanceScanImage
import com.ezfinance.app.data.capture.processScanBitmap
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.CapturedFields
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.model.UnrecognizedSmsRow
import com.ezfinance.app.data.munim.MunimAuditRepository
import com.ezfinance.app.data.munim.MunimClient
import com.ezfinance.app.data.munim.MunimStore
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.data.repository.ActivityRepository
import com.ezfinance.app.data.repository.CaptureApprovalRequest
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.CapturedItem
import com.ezfinance.app.data.repository.ContactsRepository
import com.ezfinance.app.data.repository.GroupSummary
import com.ezfinance.app.data.repository.GroupsRepository
import com.ezfinance.app.data.repository.TransactionsRepository
import com.ezfinance.app.data.repository.requiresLast4ForWalletType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

private data class InboxSnapshotData(
    val accounts: List<com.ezfinance.app.data.repository.Account>,
    val categories: List<CategoryRow>,
    val contacts: List<ContactRow>,
    val groups: List<GroupSummary>,
    val detectedCount: Int,
)

val inboxTabs = listOf("review", "added", "dismissed", "unrecognized")

fun inboxTabLabel(tab: String): String = when (tab) {
    "review", "detected" -> "Review"
    "added" -> "Approved"
    "dismissed" -> "Ignored"
    "unrecognized" -> "Diagnostics"
    else -> tab.replaceFirstChar { it.uppercase() }
}

data class WalletLinkCandidate(
    val key: String,
    val bankKey: String?,
    val bankLabel: String,
    val last4: String?,
    val currency: String,
    val itemCount: Int,
    val suggestedName: String,
    val suggestedType: String,
    val suggestedOpeningBalance: Double?,
    val prematchedAccountId: String?,
)

data class SaveAsDraft(
    val item: CapturedItem,
    val target: CaptureSaveTarget,
    val rankedScores: List<CaptureTypeScore>,
    val description: String,
    val amountText: String,
    val date: String,
    val direction: String,
    val accountId: String?,
    val toAccountId: String?,
    val categoryName: String,
    val contactId: String?,
    val groupId: String?,
    val billingCycle: String = "monthly",
    val validationErrors: Set<String> = emptySet(),
    val isDiagnosticPromotion: Boolean = false,
)

data class InboxUiState(
    val tab: String = "review",
    val query: String = "",
    val notifications: List<NotificationRow> = emptyList(),
    val items: List<CapturedItem> = emptyList(),
    val unrecognized: List<UnrecognizedSmsRow> = emptyList(),
    val detectedCount: Int = 0,
    val accounts: List<Account> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
    val contacts: List<ContactRow> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val linkCandidates: List<WalletLinkCandidate> = emptyList(),
    val hasZeroNonCashWallets: Boolean = false,
    val showLinkingWizard: Boolean = false,
    val linkingStepIndex: Int = 0,
    val linkingDismissed: Boolean = false,
    val editAsLedger: Boolean = false,
    val showCreateAccount: Boolean = false,
    val createName: String = "",
    val createType: String = "savings",
    val createLast4: String = "",
    val createOpening: String = "0",
    val selectedIds: Set<String> = emptySet(),
    val editingId: String? = null,
    val editAmount: String = "",
    val editDirection: String = "debit",
    val editDate: String = "",
    val editCategory: String = "",
    val editAccountId: String? = null,
    val saveAsDraft: SaveAsDraft? = null,
    val approvedDetailItem: CapturedItem? = null,
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val backfillRangeDays: Int = 90,
    val backfill: BackfillRunState? = null,
    val showBackfillModal: Boolean = false,
    val dismissedBackfillAt: Long = 0L,
    val message: String? = null,
    val error: String? = null,
    val enhancingId: String? = null,
)

class InboxViewModel(
    private val capture: CaptureRepository = CaptureRepository(),
    private val accountsRepository: AccountsRepository = AccountsRepository(),
    private val activityRepository: ActivityRepository = ActivityRepository(),
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val contactsRepository: ContactsRepository = ContactsRepository(),
    private val groupsRepository: GroupsRepository = GroupsRepository(),
) : ViewModel() {

    val notifUnread: Int get() = _uiState.value.notifications.count { it.readAt == null }

    fun onQuery(value: String) = _uiState.update { it.copy(query = value) }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            activityRepository.markRead(id)
            loadNotifications()
        }
    }

    fun markAllNotificationsRead() {
        val ids = _uiState.value.notifications.filter { it.readAt == null }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            activityRepository.markAllRead(ids)
            loadNotifications()
        }
    }

    private suspend fun loadNotifications() {
        val items = activityRepository.loadNotifications().getOrDefault(emptyList())
        _uiState.update { it.copy(notifications = items) }
    }

    private val _uiState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = _uiState.asStateFlow()

    private var observingBackfill = false

    private fun observeBackfill(context: Context) {
        if (observingBackfill) return
        observingBackfill = true
        val appContext = context.applicationContext
        viewModelScope.launch {
            CapturePrefs(appContext).preferences.collect { snapshot ->
                val raw = snapshot.backfill
                val effective = if (raw.status == "running" && !BackfillService.isRunningNow) {
                    raw.copy(status = "interrupted")
                } else {
                    raw
                }
                val previousStatus = _uiState.value.backfill?.status
                _uiState.update {
                    it.copy(
                        backfill = effective,
                        backfillRangeDays = snapshot.backfillRangeDays,
                    )
                }
                if (effective.status == "done" && previousStatus != "done" && effective.updatedAtMs > 0) {
                    load(appContext)
                }
            }
        }
    }

    fun setBackfillRangeDays(context: Context, days: Int) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            CapturePrefs(appContext).setBackfillRangeDays(days)
        }
    }

    fun load(context: Context, defaultCurrency: String = "INR") {
        observeBackfill(context)
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            accountsRepository.ensureDefaultCash(defaultCurrency)
            drainQueue(context)
            processSharedScans(context)
            loadNotifications()
            val activeTab = _uiState.value.tab
            val (accounts, categories, contacts, groups, count) = withContext(Dispatchers.IO) {
                val accounts = runCatching { accountsRepository.load().getOrThrow().accounts }.getOrDefault(emptyList())
                val categories = runCatching { transactionsRepository.load().getOrThrow().categories }.getOrDefault(emptyList())
                    .filter { it.isActive }
                val contacts = runCatching { contactsRepository.load().getOrThrow().contacts.map { it.contact } }
                    .getOrDefault(emptyList())
                val groups = runCatching { groupsRepository.load().getOrThrow() }.getOrDefault(emptyList())
                    .filter { !it.archived }
                val count = capture.detectedCount()
                InboxSnapshotData(accounts, categories, contacts, groups, count)
            }
            var loadError: String? = null
            val items = if (activeTab == "added" || activeTab == "dismissed") {
                capture.load(activeTab).fold(
                    onSuccess = { it },
                    onFailure = { throwable ->
                        loadError = if (OfflineRuntime.isCloudSyncActive()) {
                            "Inbox storage unavailable (${throwable.message}). " +
                                "Apply supabase/migrations/0011_capture_items.sql, then retry."
                        } else {
                            "Inbox storage unavailable (${throwable.message ?: "unknown error"})."
                        }
                        emptyList()
                    },
                )
            } else {
                emptyList()
            }
            val unrecognized = if (activeTab == "unrecognized") {
                capture.listUnrecognized().getOrDefault(emptyList())
            } else {
                _uiState.value.unrecognized
            }
            _uiState.update {
                it.copy(
                    items = items,
                    unrecognized = unrecognized,
                    accounts = accounts,
                    categories = categories,
                    contacts = contacts,
                    groups = groups,
                    detectedCount = count,
                    isLoading = false,
                    error = loadError ?: it.error,
                )
            }
        }
    }

    fun selectTab(tab: String) {
        _uiState.update { it.copy(tab = tab, selectedIds = emptySet(), editingId = null, isLoading = true, error = null) }
        viewModelScope.launch {
            when (tab) {
                "unrecognized" -> {
                    val rows = withContext(Dispatchers.IO) { capture.listUnrecognized().getOrDefault(emptyList()) }
                    _uiState.update { it.copy(unrecognized = rows, items = emptyList(), isLoading = false) }
                }
                "review", "detected" -> {
                    val count = withContext(Dispatchers.IO) { capture.detectedCount() }
                    _uiState.update { it.copy(detectedCount = count, items = emptyList(), isLoading = false) }
                }
                else -> {
                    capture.load(tab).fold(
                        onSuccess = { items -> _uiState.update { it.copy(items = items, isLoading = false) } },
                        onFailure = { e -> _uiState.update { it.copy(error = e.message, isLoading = false) } },
                    )
                }
            }
        }
    }

    private suspend fun drainQueue(context: Context) {
        val queued = withContext(Dispatchers.IO) { CaptureQueue.readAll(context) }
        if (queued.isEmpty()) return
        val remaining = withContext(Dispatchers.IO) {
            val failed = mutableListOf<com.ezfinance.app.data.capture.QueuedCapture>()
            queued.forEach { item ->
                val ok = runCatching {
                    LiveCaptureProcessor.processLive(
                        context = context,
                        sourceName = item.source,
                        sender = item.sender,
                        body = item.body,
                        timestampEpochMs = item.timestampEpochMs,
                    )
                }.getOrDefault(false)
                if (!ok) failed += item
            }
            CaptureQueue.replace(context, failed)
            failed
        }
        if (remaining.isNotEmpty()) {
            _uiState.update { it.copy(error = "${remaining.size} queued capture(s) could not be saved yet.") }
        }
    }

    private fun computeLinkCandidates(
        detectedItems: List<CapturedItem>,
        accounts: List<Account>,
    ): List<WalletLinkCandidate> {
        val nonCashActive = accounts.filter { it.isActive && !it.type.equals("cash", ignoreCase = true) }
        val unlinked = detectedItems.filter { it.fields.suggestedAccountId == null && (it.fields.accountLast4 != null || classifySender(it.row.sender, it.row.source, it.row.rawBody.orEmpty()).bankKey != null) }
        if (unlinked.isEmpty()) return emptyList()
        return unlinked.groupBy { item ->
            val sc = classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty())
            val bKey = sc.bankKey ?: item.row.sender.uppercase().take(12)
            "$bKey|${item.fields.accountLast4.orEmpty()}"
        }.mapNotNull { (groupKey, groupItems) ->
            val first = groupItems.maxByOrNull { it.row.capturedAt } ?: return@mapNotNull null
            val sc = classifySender(first.row.sender, first.row.source, first.row.rawBody.orEmpty())
            val last4 = first.fields.accountLast4
            val label = sc.label?.takeIf { it.isNotBlank() && it != "Unknown sender" }
                ?: sc.bankKey
                ?: first.row.sender
            val suggestedName = first.fields.suggestedNewWalletName
                ?: listOfNotNull(label, last4?.let { "··$it" }).joinToString(" ")
            val isCard = first.row.rawBody?.lowercase()?.contains("credit card") == true ||
                first.row.rawBody?.lowercase()?.contains("card") == true
            val suggestedType = if (isCard) "credit" else "savings"
            val prematch = if (last4 != null) {
                nonCashActive.firstOrNull {
                    it.last4 == last4 && it.currency.equals(first.fields.currency, ignoreCase = true)
                }?.id ?: nonCashActive.firstOrNull {
                    it.institution?.contains(label, ignoreCase = true) == true ||
                        it.name.contains(label, ignoreCase = true)
                }?.id
            } else {
                nonCashActive.firstOrNull {
                    it.institution?.contains(label, ignoreCase = true) == true ||
                        it.name.contains(label, ignoreCase = true)
                }?.id
            }
            WalletLinkCandidate(
                key = groupKey,
                bankKey = sc.bankKey,
                bankLabel = label,
                last4 = last4,
                currency = first.fields.currency,
                itemCount = groupItems.size,
                suggestedName = suggestedName,
                suggestedType = suggestedType,
                suggestedOpeningBalance = derivedOpeningBalance(first),
                prematchedAccountId = prematch,
            )
        }
    }

    fun openLinkingWizard() = _uiState.update {
        it.copy(showLinkingWizard = true, linkingStepIndex = 0, error = null)
    }

    fun closeLinkingWizard() = _uiState.update { it.copy(showLinkingWizard = false) }

    fun dismissLinkingBanner() = _uiState.update { it.copy(linkingDismissed = true, showLinkingWizard = false) }

    fun skipLinkingCandidate() {
        val current = _uiState.value
        val next = current.linkingStepIndex + 1
        if (next >= current.linkCandidates.size) {
            _uiState.update { it.copy(showLinkingWizard = false, linkingStepIndex = 0) }
        } else {
            _uiState.update { it.copy(linkingStepIndex = next) }
        }
    }

    fun confirmLinkWallet(
        candidate: WalletLinkCandidate,
        accountId: String,
        context: Context,
    ) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.upsertAccountLink(candidate.bankKey, candidate.last4, accountId).fold(
                onSuccess = {
                    capture.reconcileLatestWalletBalances()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            message = "Linked ${candidate.suggestedName} — future SMS match automatically.",
                        )
                    }
                    load(context)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not link wallet") }
                },
            )
        }
    }

    fun createAndLinkSuggestedWallet(
        candidate: WalletLinkCandidate,
        name: String,
        type: String,
        last4: String,
        openingBalance: Double,
        context: Context,
    ) {
        val cleanName = name.trim()
        val cleanLast4 = last4.filter { it.isDigit() }.take(4)
        if (cleanName.isBlank()) {
            _uiState.update { it.copy(error = "Enter a wallet name.") }
            return
        }
        if (requiresLast4ForWalletType(type) && cleanLast4.length != 4) {
            _uiState.update { it.copy(error = "Enter the 4-digit card or account ending for this wallet.") }
            return
        }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            accountsRepository.create(
                AccountInput(
                    name = cleanName,
                    type = type,
                    currency = candidate.currency,
                    openingBalance = openingBalance,
                    institution = candidate.bankLabel,
                    last4 = cleanLast4.takeIf { it.length == 4 },
                    requireLast4 = true,
                ),
            ).fold(
                onSuccess = { created ->
                    capture.upsertAccountLink(candidate.bankKey, candidate.last4 ?: created.last4, created.id)
                    capture.reconcileLatestWalletBalances()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            message = "Created and linked ${created.name}.",
                        )
                    }
                    load(context)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not create wallet") }
                },
            )
        }
    }

    fun startBackfill(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val enabled = runCatching { CapturePrefs(appContext).preferences.first().smsBackfillEnabled }.getOrDefault(false)
            if (!enabled) {
                _uiState.update { it.copy(error = "Turn on SMS inbox scan in AutoCapture setup first.") }
                return@launch
            }
            if (!BackfillService.isRunningNow) {
                androidx.core.content.ContextCompat.startForegroundService(
                    appContext,
                    BackfillService.startIntent(appContext),
                )
            }
            _uiState.update { it.copy(showBackfillModal = true, error = null) }
        }
    }

    fun resumeBackfill(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val enabled = runCatching { CapturePrefs(appContext).preferences.first().smsBackfillEnabled }.getOrDefault(false)
            if (!enabled) {
                _uiState.update { it.copy(error = "Turn on SMS inbox scan in AutoCapture setup first.") }
                return@launch
            }
            if (!BackfillService.isRunningNow) {
                androidx.core.content.ContextCompat.startForegroundService(
                    appContext,
                    BackfillService.startIntent(appContext),
                )
            }
            _uiState.update { it.copy(showBackfillModal = true, error = null) }
        }
    }

    fun pauseBackfill(context: Context) {
        val appContext = context.applicationContext
        if (BackfillService.isRunningNow) {
            appContext.startService(
                BackfillService.actionIntent(appContext, BackfillService.ACTION_PAUSE),
            )
        }
    }

    fun cancelBackfill(context: Context) {
        val appContext = context.applicationContext
        appContext.startService(
            BackfillService.actionIntent(appContext, BackfillService.ACTION_CANCEL),
        )
        _uiState.update { it.copy(showBackfillModal = false) }
    }

    fun openBackfillModal() = _uiState.update { it.copy(showBackfillModal = true) }

    fun closeBackfillModal() = _uiState.update {
        val showLinker = it.backfill?.status == "done" && it.linkCandidates.isNotEmpty() && !it.linkingDismissed
        it.copy(showBackfillModal = false, showLinkingWizard = showLinker)
    }

    fun dismissBackfillBanner() = _uiState.update {
        it.copy(dismissedBackfillAt = it.backfill?.updatedAtMs ?: 0L)
    }

    fun enhanceWithMunim(context: Context, item: CapturedItem) {
        if (_uiState.value.isBusy || _uiState.value.enhancingId != null) return
        val path = item.fields.originalPath ?: item.fields.thumbPath
        if (path.isNullOrBlank()) {
            _uiState.update { it.copy(error = "No image kept for this item to enhance.") }
            return
        }
        _uiState.update { it.copy(enhancingId = item.row.id, error = null, message = null) }
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { ScanImageIO.decodeNormalizedFile(File(path)) }.getOrNull()
                    ?: runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            }
            if (bitmap == null) {
                _uiState.update { it.copy(enhancingId = null, error = "Couldn't read the scanned image.") }
                return@launch
            }
            val result = enhanceScanImage(
                bitmap = bitmap,
                store = MunimStore(context.applicationContext),
                client = MunimClient(),
                audit = MunimAuditRepository(context.applicationContext),
                auditItemId = item.row.id,
            )
            result.fold(
                onSuccess = { enh ->
                    val merged = item.fields.copy(
                        merchant = enh.merchant?.takeIf { it.isNotBlank() } ?: item.fields.merchant,
                        amount = enh.amount ?: item.fields.amount,
                        direction = when (enh.direction?.lowercase()) {
                            "credit", "in" -> "credit"
                            "debit", "out" -> "debit"
                            else -> item.fields.direction
                        },
                        categoryHint = enh.categoryHint ?: item.fields.categoryHint,
                        dateStr = enh.dateIso ?: item.fields.dateStr,
                    )
                    val newPct = minOf(99, maxOf(confidencePctForTier(item.row.confidence) + 15, 85))
                    capture.updateDetectedFields(item.row.id, merged, newPct.toString()).fold(
                        onSuccess = {
                            _uiState.update {
                                it.copy(
                                    enhancingId = null,
                                    message = "Enhanced with Munim — check the fields before saving.",
                                )
                            }
                            load(context)
                        },
                        onFailure = { e ->
                            _uiState.update { it.copy(enhancingId = null, error = e.message) }
                        },
                    )
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(
                            enhancingId = null,
                            error = if (e is ScanEnhanceNoKeyException) {
                                "Add a provider key in Settings -> Munim to enhance scans."
                            } else {
                                "Munim enhance failed: ${e.message}"
                            },
                        )
                    }
                },
            )
        }
    }

    private suspend fun processSharedScans(context: Context) {
        val dir = File(context.cacheDir, "shared_scan")
        val files = dir.listFiles()?.sortedBy { it.name }.orEmpty()
        var failures = 0
        files.forEach { file ->
            val bitmap = withContext(Dispatchers.IO) { ScanImageIO.decodeNormalizedFile(file) }
            if (bitmap == null) {
                failures++
                file.delete()
                return@forEach
            }
            processScanBitmap(
                context,
                capture,
                bitmap,
                file.name.removePrefix("shared_").removeSuffix(".jpg").toLongOrNull() ?: System.currentTimeMillis(),
            ).onFailure { failures++ }
            file.delete()
        }
        if (failures > 0) {
            _uiState.update { it.copy(error = "$failures shared image(s) could not be read") }
        }
    }

    private fun deleteScanFiles(item: CapturedItem) {
        listOfNotNull(item.fields.thumbPath, item.fields.originalPath).forEach { path ->
            runCatching { File(path).delete() }
        }
    }

    fun toggleSelected(id: String) = _uiState.update {
        it.copy(selectedIds = if (id in it.selectedIds) it.selectedIds - id else it.selectedIds + id)
    }

    fun startEdit(item: CapturedItem) {
        val inferred = inferAccountId(item)
        val senderClass = classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty())
        val derivedOpening = derivedOpeningBalance(item)
        _uiState.update {
            it.copy(
                editingId = item.row.id,
                editAmount = item.fields.amount?.toString().orEmpty(),
                editDirection = item.fields.direction.ifBlank { "debit" },
                editDate = item.row.capturedAt.take(10),
                editCategory = item.fields.categoryHint.orEmpty(),
                editAccountId = inferred,
                editAsLedger = item.fields.suggestedContactId != null,
                showCreateAccount = false,
                createName = listOfNotNull(
                    senderClass.label.takeIf { l -> l != "Unknown sender" },
                    item.fields.accountLast4?.let { l4 -> "··$l4" },
                ).joinToString(" "),
                createType = "savings",
                createLast4 = item.fields.accountLast4.orEmpty(),
                createOpening = derivedOpening?.toString() ?: "0",
            )
        }
    }

    private fun derivedOpeningBalance(item: CapturedItem): Double? {
        val balanceAfter = item.fields.balanceAfter ?: return null
        val amount = item.fields.amount ?: return null
        val signed = if (item.fields.direction == "credit") amount else -amount
        return balanceAfter - signed
    }

    fun cancelEdit() = _uiState.update { it.copy(editingId = null, showCreateAccount = false) }
    fun onEditAsLedger(value: Boolean) = _uiState.update { it.copy(editAsLedger = value) }
    fun onToggleCreateAccount() = _uiState.update { it.copy(showCreateAccount = !it.showCreateAccount) }
    fun onCreateName(value: String) = _uiState.update { it.copy(createName = value) }
    fun onCreateType(value: String) = _uiState.update { it.copy(createType = value) }
    fun onCreateLast4(value: String) = _uiState.update {
        it.copy(createLast4 = value.filter { ch -> ch.isDigit() }.take(4))
    }
    fun onCreateOpening(value: String) = _uiState.update { it.copy(createOpening = value) }
    fun onEditAmount(value: String) = _uiState.update { it.copy(editAmount = value) }
    fun onEditDirection(value: String) = _uiState.update { it.copy(editDirection = value) }
    fun onEditDate(value: String) = _uiState.update { it.copy(editDate = value) }
    fun onEditCategory(value: String) = _uiState.update { it.copy(editCategory = value) }
    fun onEditAccount(id: String) = _uiState.update { it.copy(editAccountId = id) }

    fun createAccountForItem(item: CapturedItem) {
        val state = _uiState.value
        val name = state.createName.trim()
        if (name.isBlank()) {
            _uiState.update { it.copy(error = "Name the new wallet first.") }
            return
        }
        val cleanLast4 = state.createLast4.ifBlank { item.fields.accountLast4.orEmpty() }
            .filter { it.isDigit() }.take(4)
        if (requiresLast4ForWalletType(state.createType) && cleanLast4.length != 4) {
            _uiState.update { it.copy(error = "Enter the 4-digit card or account ending for this wallet.") }
            return
        }
        val opening = state.createOpening.toDoubleOrNull() ?: 0.0
        val senderClass = classifySender(item.row.sender, item.row.source, item.row.rawBody.orEmpty())
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            accountsRepository.create(
                AccountInput(
                    name = name,
                    type = state.createType,
                    currency = item.fields.currency,
                    openingBalance = opening,
                    institution = senderClass.label.takeIf { it != "Unknown sender" },
                    last4 = cleanLast4.takeIf { it.length == 4 },
                    requireLast4 = true,
                ),
            ).fold(
                onSuccess = { created ->
                    capture.upsertAccountLink(senderClass.bankKey, cleanLast4.ifBlank { null }, created.id)
                    val accounts = accountsRepository.load().getOrNull()?.accounts.orEmpty()
                    _uiState.update {
                        it.copy(
                            accounts = accounts,
                            editAccountId = created.id,
                            showCreateAccount = false,
                            isBusy = false,
                            message = "Wallet created and linked.",
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not create the wallet") }
                },
            )
        }
    }

    fun inferAccountId(item: CapturedItem): String? {
        item.fields.suggestedAccountId?.let { return it }
        val last4 = item.fields.accountLast4 ?: return null
        return _uiState.value.accounts.firstOrNull {
            it.isActive && it.last4 == last4 && it.currency.equals(item.fields.currency, ignoreCase = true)
        }?.id
    }

    fun rankedTargetsFor(item: CapturedItem): List<CaptureTypeScore> {
        val state = _uiState.value
        val accountId = inferAccountId(item)
        val groupId = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" }
            ?: state.groups.firstOrNull()?.takeIf { item.fields.matchedTargetType == "group" }?.id
        return CaptureTypeScorer.rank(
            item = item,
            selectedAccountId = accountId,
            selectedToAccountId = null,
            selectedContactId = item.fields.suggestedContactId,
            selectedGroupId = groupId,
        )
    }

    fun openSaveAsSheet(item: CapturedItem, target: CaptureSaveTarget? = null) {
        val ranked = rankedTargetsFor(item)
        val picked = target ?: ranked.first().target
        val accountId = inferAccountId(item)
        val toAccountId = _uiState.value.accounts.firstOrNull {
            it.isActive && it.id != accountId && !it.type.equals("cash", ignoreCase = true)
        }?.id
        val groupId = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" }
            ?: _uiState.value.groups.firstOrNull()?.id
        val contactId = item.fields.suggestedContactId ?: _uiState.value.contacts.firstOrNull()?.id?.takeIf {
            picked == CaptureSaveTarget.LENT || picked == CaptureSaveTarget.BORROWED
        }
        val dir = when (picked) {
            CaptureSaveTarget.INCOME, CaptureSaveTarget.BORROWED -> "credit"
            else -> item.fields.direction.ifBlank { "debit" }
        }
        val initialMissing = validateSaveAs(
            target = picked,
            amountText = item.fields.amount?.toString().orEmpty(),
            direction = item.fields.direction,
            accountId = accountId,
            toAccountId = toAccountId,
            contactId = contactId,
            groupId = groupId,
            merchant = item.fields.merchant.orEmpty(),
        )
        _uiState.update {
            it.copy(
                error = null,
                saveAsDraft = SaveAsDraft(
                    item = item,
                    target = picked,
                    rankedScores = ranked,
                    description = item.fields.merchant?.takeIf { m -> m.isNotBlank() } ?: "",
                    amountText = item.fields.amount?.toString().orEmpty(),
                    date = item.fields.dateStr ?: item.row.capturedAt.take(10),
                    direction = dir,
                    accountId = accountId,
                    toAccountId = toAccountId,
                    categoryName = item.fields.categoryHint?.takeIf { c -> c.isNotBlank() } ?: "Uncategorised",
                    contactId = contactId,
                    groupId = groupId,
                    validationErrors = initialMissing,
                ),
            )
        }
    }

    fun openSaveAsFromDiagnostic(row: UnrecognizedSmsRow, context: Context) {
        val fakeParsed = com.ezfinance.app.data.capture.parseAnyAmount(row.sender, row.body)
        val epochMs = runCatching { Instant.parse(row.receivedAt).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
        val fields = CapturedFields(
            amount = fakeParsed?.amount,
            direction = fakeParsed?.direction.orEmpty(),
            merchant = fakeParsed?.merchant,
            accountLast4 = fakeParsed?.accountLast4,
            currency = fakeParsed?.currency ?: "INR",
            ref = fakeParsed?.ref,
            dateStr = row.receivedAt.take(10),
            missing = fakeParsed?.missing ?: listOf("amount", "direction", "accountId"),
        )
        val fakeItem = CapturedItem(
            row = CapturedItemRow(
                id = "diag_${row.id}",
                dedupHash = "diag_${row.id}",
                source = "sms_diagnostic",
                sender = row.sender,
                capturedAt = row.receivedAt,
                rawBody = row.body,
            ),
            fields = fields,
        )
        val ranked = rankedTargetsFor(fakeItem)
        _uiState.update {
            it.copy(
                error = null,
                saveAsDraft = SaveAsDraft(
                    item = fakeItem,
                    target = CaptureSaveTarget.EXPENSE,
                    rankedScores = ranked,
                    description = fields.merchant.orEmpty(),
                    amountText = fields.amount?.toString().orEmpty(),
                    date = row.receivedAt.take(10).ifBlank { capture.todayFor(epochMs) },
                    direction = fields.direction.ifBlank { "debit" },
                    accountId = inferAccountId(fakeItem),
                    toAccountId = null,
                    categoryName = "Uncategorised",
                    contactId = null,
                    groupId = _uiState.value.groups.firstOrNull()?.id,
                    validationErrors = validateSaveAs(
                        target = CaptureSaveTarget.EXPENSE,
                        amountText = fields.amount?.toString().orEmpty(),
                        direction = fields.direction,
                        accountId = inferAccountId(fakeItem),
                        toAccountId = null,
                        contactId = null,
                        groupId = null,
                        merchant = fields.merchant.orEmpty(),
                    ),
                    isDiagnosticPromotion = true,
                ),
            )
        }
    }

    fun closeSaveAsSheet() = _uiState.update { it.copy(saveAsDraft = null) }

    fun updateSaveAsDraft(transform: (SaveAsDraft) -> SaveAsDraft) {
        _uiState.update { state ->
            val current = state.saveAsDraft ?: return@update state
            val next = transform(current)
            val errors = validateSaveAs(
                target = next.target,
                amountText = next.amountText,
                direction = next.direction,
                accountId = next.accountId,
                toAccountId = next.toAccountId,
                contactId = next.contactId,
                groupId = next.groupId,
                merchant = next.description,
            )
            state.copy(saveAsDraft = next.copy(validationErrors = errors))
        }
    }

    private fun validateSaveAs(
        target: CaptureSaveTarget,
        amountText: String,
        direction: String,
        accountId: String?,
        toAccountId: String?,
        contactId: String?,
        groupId: String?,
        merchant: String,
    ): Set<String> = buildSet {
        val amt = amountText.toDoubleOrNull()
        if (amt == null || amt <= 0.0) add("amount")
        if ((target == CaptureSaveTarget.EXPENSE || target == CaptureSaveTarget.INCOME) && direction.isBlank()) {
            add("direction")
        }
        when (target) {
            CaptureSaveTarget.EXPENSE, CaptureSaveTarget.INCOME -> {
                if (accountId.isNullOrBlank()) add("accountId")
            }
            CaptureSaveTarget.TRANSFER -> {
                if (accountId.isNullOrBlank()) add("accountId")
                if (toAccountId.isNullOrBlank() || toAccountId == accountId) add("toAccountId")
            }
            CaptureSaveTarget.LENT, CaptureSaveTarget.BORROWED -> {
                if (contactId.isNullOrBlank()) add("contactId")
            }
            CaptureSaveTarget.SUBSCRIPTION -> {
                if (merchant.isBlank()) add("merchant")
                if (accountId.isNullOrBlank()) add("accountId")
            }
            CaptureSaveTarget.SPLIT, CaptureSaveTarget.GROUP_EXPENSE -> {
                if (groupId.isNullOrBlank()) add("groupId")
            }
        }
    }

    fun submitSaveAsDraft(context: Context) {
        val draft = _uiState.value.saveAsDraft ?: return
        val amount = draft.amountText.toDoubleOrNull()
        val errors = validateSaveAs(
            target = draft.target,
            amountText = draft.amountText,
            direction = draft.direction,
            accountId = draft.accountId,
            toAccountId = draft.toAccountId,
            contactId = draft.contactId,
            groupId = draft.groupId,
            merchant = draft.description,
        )
        if (errors.isNotEmpty() || amount == null || amount <= 0.0) {
            _uiState.update {
                it.copy(
                    saveAsDraft = draft.copy(validationErrors = errors),
                    error = "Fill all highlighted fields before saving.",
                )
            }
            return
        }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            if (draft.isDiagnosticPromotion) {
                // Stage synthetic capture row first so approveLinked links cleanly & creates audit history.
                val parsed = com.ezfinance.app.data.capture.ParsedCapture(
                    amount = amount,
                    direction = if (draft.target == CaptureSaveTarget.INCOME || draft.target == CaptureSaveTarget.BORROWED) "credit" else "debit",
                    merchant = draft.description.ifBlank { "Manual entry" },
                    accountLast4 = draft.item.fields.accountLast4,
                    currency = draft.item.fields.currency,
                    categoryHint = draft.categoryName,
                )
                capture.stage(
                    sourceName = "sms_diagnostic",
                    sender = draft.item.row.sender,
                    body = draft.item.row.rawBody.orEmpty(),
                    timestampEpochMs = runCatching { Instant.parse(draft.item.row.capturedAt).toEpochMilli() }.getOrDefault(System.currentTimeMillis()),
                    parsed = parsed,
                    dateIso = draft.date,
                )
                val staged = capture.load("detected").getOrDefault(emptyList())
                    .firstOrNull { it.row.sender == draft.item.row.sender && it.fields.amount == amount }
                if (staged == null) {
                    _uiState.update { it.copy(isBusy = false, error = "Could not promote diagnostic SMS.") }
                    return@launch
                }
                executeApproval(
                    context = context,
                    request = CaptureApprovalRequest(
                        item = staged,
                        target = draft.target,
                        accountId = draft.accountId,
                        toAccountId = draft.toAccountId,
                        category = draft.categoryName,
                        direction = draft.direction,
                        amount = amount,
                        date = draft.date,
                        description = draft.description.ifBlank { "Payment" },
                        contactId = draft.contactId,
                        groupId = draft.groupId,
                        billingCycle = draft.billingCycle,
                    ),
                )
            } else {
                executeApproval(
                    context = context,
                    request = CaptureApprovalRequest(
                        item = draft.item,
                        target = draft.target,
                        accountId = draft.accountId,
                        toAccountId = draft.toAccountId,
                        category = draft.categoryName,
                        direction = draft.direction,
                        amount = amount,
                        date = draft.date,
                        description = draft.description.ifBlank { "Payment" },
                        contactId = draft.contactId,
                        groupId = draft.groupId,
                        billingCycle = draft.billingCycle,
                    ),
                )
            }
        }
    }

    fun approveWithTarget(item: CapturedItem, target: CaptureSaveTarget, context: Context) {
        val ranked = rankedTargetsFor(item)
        val score = ranked.firstOrNull { it.target == target }
        if (score == null || !score.isReadyForOneTap) {
            openSaveAsSheet(item, target)
            return
        }
        val accountId = inferAccountId(item)
        val groupId = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            executeApproval(
                context = context,
                request = CaptureApprovalRequest(
                    item = item,
                    target = target,
                    accountId = accountId,
                    category = item.fields.categoryHint ?: "Uncategorised",
                    direction = if (target == CaptureSaveTarget.INCOME || target == CaptureSaveTarget.BORROWED) "credit" else "debit",
                    amount = item.fields.amount ?: 0.0,
                    date = item.fields.dateStr ?: item.row.capturedAt.take(10),
                    description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                    contactId = item.fields.suggestedContactId,
                    groupId = groupId,
                ),
            )
        }
    }

    private suspend fun executeApproval(context: Context, request: CaptureApprovalRequest) {
        capture.approveLinked(request).fold(
            onSuccess = {
                deleteScanFiles(request.item)
                capture.reconcileLatestWalletBalances()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        editingId = null,
                        saveAsDraft = null,
                        message = "Saved as ${request.target.label}.",
                    )
                }
                load(context)
            },
            onFailure = { e ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = e.message ?: "Could not save as ${request.target.label}",
                    )
                }
            },
        )
    }

    fun addOne(item: CapturedItem, context: Context, onResult: (Boolean) -> Unit = {}) {
        val state = _uiState.value
        val amount = state.editAmount.toDoubleOrNull() ?: item.fields.amount
        if (amount == null) {
            _uiState.update { it.copy(error = "Enter an amount first, then save this payment.") }
            onResult(false)
            return
        }
        val date = state.editDate.ifBlank { item.row.capturedAt.take(10) }
        val contactId = item.fields.suggestedContactId
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val result = if (state.editAsLedger && contactId != null) {
                capture.addLedger(
                    item = item,
                    contactId = contactId,
                    direction = state.editDirection,
                    amount = amount,
                    date = date,
                    accountId = state.editAccountId ?: inferAccountId(item),
                )
            } else {
                val accountId = state.editAccountId ?: inferAccountId(item)
                if (accountId == null) {
                    Result.failure(IllegalStateException("Link or pick a wallet first — create one if this card is new."))
                } else {
                    capture.add(
                        item = item,
                        accountId = accountId,
                        category = state.editCategory.ifBlank { null },
                        direction = state.editDirection,
                        amount = amount,
                        date = date,
                    )
                }
            }
            result.fold(
                onSuccess = {
                    deleteScanFiles(item)
                    capture.reconcileLatestWalletBalances()
                    _uiState.update { it.copy(isBusy = false, editingId = null, message = "Approved.") }
                    onResult(true)
                    load(context)
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, error = e.message ?: "Could not approve this payment") }
                    onResult(false)
                },
            )
        }
    }

    fun quickAdd(item: CapturedItem, context: Context, onResult: (Boolean) -> Unit = {}) {
        val top = rankedTargetsFor(item).first()
        if (!top.isReadyForOneTap) {
            openSaveAsSheet(item, top.target)
            onResult(false)
            return
        }
        approveWithTarget(item, top.target, context)
        onResult(true)
    }

    fun addSelected(context: Context) {
        val state = _uiState.value
        val targets = state.items.filter { it.row.id in state.selectedIds }
        if (targets.isEmpty()) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            var added = 0
            var failure: String? = null
            for (item in targets) {
                val top = rankedTargetsFor(item).first()
                if (!top.isReadyForOneTap) {
                    failure = "One selected item needs manual details — open it to complete."
                    break
                }
                capture.approveLinked(
                    CaptureApprovalRequest(
                        item = item,
                        target = top.target,
                        accountId = inferAccountId(item),
                        category = item.fields.categoryHint ?: "Uncategorised",
                        direction = if (top.target == CaptureSaveTarget.INCOME || top.target == CaptureSaveTarget.BORROWED) "credit" else "debit",
                        amount = item.fields.amount ?: 0.0,
                        date = item.fields.dateStr ?: item.row.capturedAt.take(10),
                        description = item.fields.merchant?.takeIf { it.isNotBlank() } ?: "Payment",
                        contactId = item.fields.suggestedContactId,
                        groupId = item.fields.matchedTargetId?.takeIf { item.fields.matchedTargetType == "group" },
                    ),
                ).fold(
                    onSuccess = { added++; deleteScanFiles(item) },
                    onFailure = { failure = it.message },
                )
                if (failure != null) break
            }
            if (added > 0) capture.reconcileLatestWalletBalances()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    selectedIds = emptySet(),
                    message = if (added > 0) "Approved $added payment(s)." else null,
                    error = failure,
                )
            }
            load(context)
        }
    }

    fun dismiss(item: CapturedItem, context: Context) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.dismiss(item.row.id).fold(
                onSuccess = {
                    deleteScanFiles(item)
                    _uiState.update { it.copy(isBusy = false, message = "Moved to Ignored.") }
                    load(context)
                },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } },
            )
        }
    }

    fun restoreIgnored(item: CapturedItem, context: Context) {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            capture.restoreIgnored(item.row.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, message = "Moved back to Detected.") }
                    load(context)
                },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false, error = e.message) } },
            )
        }
    }

    fun openApprovedDetail(item: CapturedItem) = _uiState.update { it.copy(approvedDetailItem = item) }
    fun closeApprovedDetail() = _uiState.update { it.copy(approvedDetailItem = null) }
}
