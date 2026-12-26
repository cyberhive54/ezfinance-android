package com.ezfinance.app.data.local

import android.content.Context
import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.AccountUpdate
import com.ezfinance.app.data.model.ActivityInsert
import com.ezfinance.app.data.model.ActivityRow
import com.ezfinance.app.data.model.AttachmentEntityUpdate
import com.ezfinance.app.data.model.AttachmentInsert
import com.ezfinance.app.data.model.AttachmentRefRow
import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.BillInsert
import com.ezfinance.app.data.model.BillRow
import com.ezfinance.app.data.model.BillUpdate
import com.ezfinance.app.data.model.BudgetDeactivateUpdate
import com.ezfinance.app.data.model.BudgetInsert
import com.ezfinance.app.data.model.BudgetLifecycleUpdate
import com.ezfinance.app.data.model.BudgetLogInsert
import com.ezfinance.app.data.model.BudgetLogRow
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.WalletBalanceCheckpointRow
import com.ezfinance.app.data.model.CapturedParsedUpdate
import com.ezfinance.app.data.model.CapturedStatusUpdate
import com.ezfinance.app.data.model.BudgetRecurringUpdate
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.BudgetUpdate
import com.ezfinance.app.data.model.CategoryDetailsUpdate
import com.ezfinance.app.data.model.CategoryInsert
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.CategoryUpdate
import com.ezfinance.app.data.model.CategoryUsageCount
import com.ezfinance.app.data.model.ContactInsert
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.ContactUpdate
import com.ezfinance.app.data.model.EntryMetadataUpdate
import com.ezfinance.app.data.model.ExchangeRateInsert
import com.ezfinance.app.data.model.ExchangeRateRow
import com.ezfinance.app.data.model.GoalCurrentUpdate
import com.ezfinance.app.data.model.GoalDeleteUpdate
import com.ezfinance.app.data.model.GoalEntryRow
import com.ezfinance.app.data.model.GoalInsert
import com.ezfinance.app.data.model.GoalLogInsert
import com.ezfinance.app.data.model.GoalLogRow
import com.ezfinance.app.data.model.GoalRow
import com.ezfinance.app.data.model.GoalStatusUpdate
import com.ezfinance.app.data.model.GoalUpdate
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerBillRefRow
import com.ezfinance.app.data.model.LedgerContactRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerSoftDeleteUpdate
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.model.PriorityDetailsUpdate
import com.ezfinance.app.data.model.PriorityInsert
import com.ezfinance.app.data.model.PriorityRow
import com.ezfinance.app.data.model.PriorityUpdate
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SubscriptionInsert
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.SubscriptionUpdate
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.data.repository.AccountsDataSource
import com.ezfinance.app.data.repository.ActivityDataSource
import com.ezfinance.app.data.repository.AnalyticsDataSource
import com.ezfinance.app.data.repository.BillsDataSource
import com.ezfinance.app.data.repository.BudgetDataSource
import com.ezfinance.app.data.repository.CaptureDataSource
import com.ezfinance.app.data.repository.CaptureInsertResult
import com.ezfinance.app.data.repository.ContactsDataSource
import com.ezfinance.app.data.repository.ExchangeDataSource
import com.ezfinance.app.data.repository.ExportDataSource
import com.ezfinance.app.data.repository.GoalsDataSource
import com.ezfinance.app.data.repository.GroupsDataSource
import com.ezfinance.app.data.repository.LedgerDataSource
import com.ezfinance.app.data.repository.OverviewDataSource
import com.ezfinance.app.data.repository.RepoCache
import com.ezfinance.app.data.repository.ReportsDataSource
import com.ezfinance.app.data.repository.TaxonomyDataSource
import com.ezfinance.app.data.repository.TransactionsDataSource
import com.ezfinance.app.platform.PlatformRuntime
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/**
 * Central offline-first coordinator initialized once in `MainActivity.onCreate`.
 *
 * - Default mode is [StorageMode.OFFLINE_ONLY]: every module—including Ledger, Contacts,
 *   and Split Groups—reads and writes to the on-device SQLite database (`SqliteLocalFinanceEngine`)
 *   with zero forced login and zero network dependency.
 * - Optional [StorageMode.SUPABASE_CLOUD] layers P2P Contact Links, Shared Ledger sync,
 *   private attachment backups, and multi-user Split Groups on top of the same local SQLite DB.
 */
object OfflineRuntime {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var _engine: LocalFinanceEngine? = null

    @Volatile
    private var _syncStore: CloudSyncStore? = null

    private val _preferences = MutableStateFlow<CloudSyncPreferences?>(null)
    val preferences: StateFlow<CloudSyncPreferences?> = _preferences.asStateFlow()

    private val _stats = MutableStateFlow(LocalDbStats())
    val stats: StateFlow<LocalDbStats> = _stats.asStateFlow()

    val isInitialized: Boolean
        get() = _engine != null

    val engine: LocalFinanceEngine
        get() = _engine ?: error("OfflineRuntime.init(context) must be called before accessing local engine")

    val syncStore: CloudSyncStore
        get() = _syncStore ?: error("OfflineRuntime.init(context) must be called before accessing sync store")

    val currentPreferences: CloudSyncPreferences
        get() = _preferences.value ?: CloudSyncPreferences()

    @Synchronized
    fun init(context: Context) {
        if (_engine != null) return
        val appContext = context.applicationContext
        _engine = SqliteLocalFinanceEngine(appContext)
        val store = CloudSyncStore(appContext)
        _syncStore = store
        scope.launch {
            store.preferences.collect { prefs ->
                _preferences.value = prefs
                PlatformRuntime.backendOrNull()?.cloud?.configure(prefs)
                refreshStats()
            }
        }
    }

    private val cloud get() = PlatformRuntime.backendOrNull()?.cloud

    /**
     * Placeholder data source used only when a repository is constructed before
     * [init] (for example JVM tests that inspect tool schemas). Any actual data call
     * fails with the same clear message instead of crashing during construction.
     */
    @Suppress("UNCHECKED_CAST")
    inline fun <reified T> uninitializedDataSource(): T = java.lang.reflect.Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java),
    ) { _, method, _ ->
        when (method.name) {
            "toString" -> "UninitializedDataSource(" + T::class.java.simpleName + ")"
            "hashCode" -> System.identityHashCode(T::class.java)
            "equals" -> false
            else -> throw IllegalStateException("OfflineRuntime not initialized")
        }
    } as T

    /** Test hook for JVM unit tests without Android Context. */
    @Synchronized
    fun initForTest(engine: LocalFinanceEngine, prefs: CloudSyncPreferences = CloudSyncPreferences()) {
        _engine = engine
        _preferences.value = prefs
    }

    @Synchronized
    fun resetForTest() {
        _engine = null
        _syncStore = null
        _preferences.value = null
        _stats.value = LocalDbStats()
    }

    /** Closes and deletes the on-device SQLite database, then re-initializes a clean empty DB. */
    @Synchronized
    fun wipeAndReinit(context: Context) {
        val appContext = context.applicationContext
        runCatching { (_engine as? SqliteLocalFinanceEngine)?.close() }
        runCatching { appContext.deleteDatabase(SqliteLocalFinanceEngine.DB_NAME) }
        RepoCache.invalidateAll()
        _engine = SqliteLocalFinanceEngine(appContext)
        _stats.value = LocalDbStats()
    }

    /**
     * Waits for the async DataStore preference load (see [init]) so background capture
     * entry points make mode/user decisions with the real storageMode. Falls back to the
     * default preferences after [timeoutMs] instead of blocking a BroadcastReceiver forever.
     */
    suspend fun awaitPreferencesLoaded(timeoutMs: Long = 2_500L): CloudSyncPreferences =
        withTimeoutOrNull(timeoutMs) { _preferences.filterNotNull().first() } ?: currentPreferences

    /** True when the installed paid platform enables optional Supabase cloud storage. */
    fun isCloudModeEnabled(): Boolean =
        cloud?.isCloudModeEnabled(currentPreferences) == true

    fun isCloudSyncActive(): Boolean =
        isInitialized && cloud?.isCloudSyncActive(currentPreferences) == true

    fun activeUserId(): String {
        if (isCloudModeEnabled()) {
            cloud?.currentUserId()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return LOCAL_USER_ID
    }

    fun resolveUserId(signInErrorMessage: String): String {
        if (isInitialized) return activeUserId()
        return cloud?.currentUserId() ?: error(signInErrorMessage)
    }

    suspend fun setStorageMode(mode: StorageMode) {
        _syncStore?.setStorageMode(mode)
        _preferences.value = currentPreferences.copy(storageMode = mode)
        RepoCache.invalidateAll()
        refreshStats()
    }

    /**
     * Local-only identity adoption after sign-in: moves rows created under
     * LOCAL_USER_ID onto the signed-in account id so local data stays visible
     * even when cloud sync is paused (Free/lapsed). Does not touch Supabase.
     */
    suspend fun adoptLocalUserForSignedInAccount(targetUserId: String) {
        if (targetUserId.isBlank() || targetUserId == LOCAL_USER_ID) return
        val local = _engine ?: return
        runCatching {
            local.adoptLocalUser(targetUserId)
            RepoCache.invalidateAll()
            refreshStats()
        }
    }

    suspend fun setCustomSupabaseConfig(url: String, anonKey: String) {
        _syncStore?.setCustomSupabaseConfig(url, anonKey)
        cloud?.setCustomSupabaseConfig(url.trim().trimEnd('/'), anonKey.trim())
        _preferences.value = currentPreferences.copy(
            customSupabaseUrl = url.trim().trimEnd('/'),
            customSupabaseAnonKey = anonKey.trim(),
        )
        RepoCache.invalidateAll()
    }

    suspend fun clearCustomSupabaseConfig() {
        _syncStore?.clearCustomSupabaseConfig()
        cloud?.clearCustomSupabaseConfig()
        _preferences.value = currentPreferences.copy(
            customSupabaseUrl = "",
            customSupabaseAnonKey = "",
        )
        RepoCache.invalidateAll()
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        _syncStore?.setAutoSyncEnabled(enabled)
        _preferences.value = currentPreferences.copy(autoSyncEnabled = enabled)
    }

    suspend fun recordSyncResult(epochMs: Long, summary: String) {
        _syncStore?.recordSyncResult(epochMs, summary)
        _preferences.value = currentPreferences.copy(
            lastSyncedEpochMs = epochMs,
            lastSyncSummary = summary,
        )
        refreshStats()
    }

    fun refreshStatsAsync() {
        if (!isInitialized) return
        scope.launch { refreshStats() }
    }

    suspend fun refreshStats() {
        val local = _engine ?: return
        runCatching {
            _stats.value = local.stats(activeUserId())
        }
    }

    // ── Local-first DataSource factories ──────────────────────────────────────────────────────

    fun accountsDataSource(): AccountsDataSource = LocalAccountsDataSource(engine)
    fun transactionsDataSource(): TransactionsDataSource = LocalTransactionsDataSource(engine)
    fun overviewDataSource(): OverviewDataSource = LocalOverviewDataSource(engine)
    fun budgetDataSource(): BudgetDataSource = LocalBudgetDataSource(engine)
    fun goalsDataSource(): GoalsDataSource = LocalGoalsDataSource(engine)
    fun ledgerDataSource(): LedgerDataSource = LocalLedgerDataSource(engine)
    fun billsDataSource(): BillsDataSource = LocalBillsDataSource(engine)
    fun contactsDataSource(): ContactsDataSource = LocalContactsDataSource(engine)
    fun groupsDataSource(): GroupsDataSource = LocalGroupsDataSource(engine)
    fun taxonomyDataSource(): TaxonomyDataSource = LocalTaxonomyDataSource(engine)
    fun analyticsDataSource(): AnalyticsDataSource = LocalAnalyticsDataSource(engine)
    fun reportsDataSource(): ReportsDataSource = LocalReportsDataSource(engine)
    fun exchangeDataSource(): ExchangeDataSource = LocalExchangeDataSource(engine)
    fun captureDataSource(): CaptureDataSource = LocalCaptureDataSource(engine)
    fun activityDataSource(): ActivityDataSource = LocalActivityDataSource(engine)
    fun exportDataSource(): ExportDataSource = LocalExportDataSource(engine)
    fun subscriptionsEngine(): LocalFinanceEngine = engine
}

/** Offline capture sink: same contract as SupabaseCaptureDataSource, backed by on-device SQLite. */
class LocalCaptureDataSource(private val engine: LocalFinanceEngine) : CaptureDataSource {
    override suspend fun listItems(userId: String, status: String): List<CapturedItemRow> =
        engine.listCapturedItems(userId, status)

    override suspend fun listDetected(userId: String): List<CapturedItemRow> =
        engine.listCapturedItems(userId, "detected").sortedBy { it.id }

    override suspend fun insertItem(row: CapturedItemRow): CaptureInsertResult {
        val candidate = row.copy(id = row.id.ifBlank { java.util.UUID.randomUUID().toString() })
        val stored = engine.insertCapturedItem(candidate)
        // No per-item stats refresh: a backward scan can stage hundreds of captures, and
        // refreshStats() runs 9 COUNT queries each time (the scan page refreshes counts itself).
        // On UNIQUE(user_id, dedup_hash) conflict SQLite returns the pre-existing row with its own id.
        return CaptureInsertResult(inserted = stored.id == candidate.id, itemId = stored.id)
    }

    override suspend fun listRecentItems(userId: String, status: String, limit: Int): List<CapturedItemRow> =
        engine.listCapturedItems(userId, status, limit)

    override suspend fun updateStatus(userId: String, id: String, update: CapturedStatusUpdate) =
        engine.updateCapturedItemStatus(userId, id, update)

    override suspend fun updateParsed(userId: String, id: String, update: CapturedParsedUpdate) =
        engine.updateCapturedItemParsed(userId, id, update)

    override suspend fun listRules(userId: String): List<CaptureRuleRow> = engine.listCaptureRules(userId)

    override suspend fun upsertRule(row: CaptureRuleRow) {
        engine.upsertCaptureRule(row)
    }

    override suspend fun deleteRule(userId: String, id: String) {
        engine.deleteCaptureRule(userId, id)
    }
}

class LocalGroupsDataSource(private val engine: LocalFinanceEngine) : GroupsDataSource {
    override suspend fun groups(): List<GroupRow> = engine.listGroups(OfflineRuntime.activeUserId())
    override suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow> = engine.listSplitExpenses(groupIds)
    override suspend fun shares(groupIds: List<String>): List<SplitShareRow> = engine.listSplitShares(groupIds)
    override suspend fun settlements(groupIds: List<String>): List<SettlementRow> = engine.listSettlements(groupIds)
}

class LocalAccountsDataSource(private val engine: LocalFinanceEngine) : AccountsDataSource {
    override suspend fun listAccounts(userId: String): List<AccountRow> = engine.listAccounts(userId)
    override suspend fun ensureDefaultCashWallet(userId: String, defaultCurrency: String): AccountRow =
        engine.ensureDefaultCashWallet(userId, defaultCurrency)

    override suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow> =
        engine.listAccountLedgerEntries(userId)

    override suspend fun listPersonalTransactions(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun createAccount(row: AccountInsert): AccountRow =
        engine.insertAccount(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow =
        engine.updateAccount(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun setAccountActive(userId: String, id: String, isActive: Boolean): AccountRow =
        engine.setAccountActive(userId, id, isActive).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun unlinkAccountEntries(userId: String, accountId: String) {
        engine.unlinkAccountEntries(userId, accountId)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun softDeleteAccountEntries(userId: String, accountId: String, deletedAt: String) {
        engine.softDeleteAccountEntries(userId, accountId, deletedAt)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun deleteAccount(userId: String, id: String) {
        engine.deleteAccount(userId, id)
        OfflineRuntime.refreshStatsAsync()
    }
}

class LocalTransactionsDataSource(private val engine: LocalFinanceEngine) : TransactionsDataSource {
    override suspend fun listEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun listAccounts(userId: String): List<AccountRow> = engine.listAccounts(userId)
    override suspend fun listCategories(userId: String): List<CategoryRow> =
        engine.listCategories(userId, activeOnly = true)

    override suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        engine.listRatesForCurrency(userId, currency, date)

    override suspend fun listAttachmentRefs(userId: String): List<AttachmentRefRow> =
        engine.listTransactionAttachmentRefs(userId)

    override suspend fun listTransactionAttachments(userId: String): List<com.ezfinance.app.data.repository.TransactionReceiptMeta> {
        val localStates = engine.listLocalAttachmentStates().associateBy { it.attachmentId }
        return engine.listAttachments(userId)
            .filter { it.entityType == "transaction" && !it.entityId.isNullOrBlank() }
            .map { row ->
                val localPath = localStates[row.id]?.localFilePath?.takeIf { it.isNotBlank() }
                com.ezfinance.app.data.repository.TransactionReceiptMeta(
                    attachmentId = row.id,
                    entityId = row.entityId,
                    url = row.url,
                    localFilePath = localPath,
                    objectPath = row.objectPath,
                    mimeType = row.mimeType,
                    bytes = row.bytes,
                    storageProvider = row.storageProvider,
                )
            }
    }

    override suspend fun insertTransactionAttachment(row: AttachmentInsert): AttachmentRow =
        engine.insertAttachment(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun deleteTransactionAttachments(userId: String, transactionId: String) {
        engine.deleteAttachmentsForEntity(userId, "transaction", transactionId)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun insertEntry(row: TransactionInsert): TransactionRow =
        engine.insertPersonalEntry(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateTransferPair(userId: String, id: String, pairId: String) {
        engine.updateTransferPair(userId, id, pairId)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun setDeletedAt(userId: String, id: String, deletedAt: String?) {
        engine.setEntryDeletedAt(userId, id, deletedAt)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun updateEntry(userId: String, id: String, row: TransactionUpdate) {
        engine.updatePersonalEntry(userId, id, row)
        OfflineRuntime.refreshStatsAsync()
    }
}

class LocalOverviewDataSource(private val engine: LocalFinanceEngine) : OverviewDataSource {
    override suspend fun accounts(userId: String): List<AccountRow> = engine.listAccounts(userId)
    override suspend fun ledger(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal") + engine.listLedgerEntriesForViewer(userId)

    override suspend fun budgets(userId: String): List<BudgetRow> = engine.listBudgets(userId)
    override suspend fun goals(userId: String): List<GoalRow> = engine.listGoals(userId)
    override suspend fun activity(userId: String): List<ActivityRow> = engine.listActivity(userId, null)
    override suspend fun categories(userId: String): List<CategoryRow> = engine.listCategories(userId)
    override suspend fun contacts(userId: String): List<ContactRow> = engine.listContacts(userId)
    override suspend fun goalLogs(userId: String): List<GoalLogRow> = engine.listGoalLogs(userId)
    override suspend fun bills(userId: String): List<BillRow> = engine.listBills(userId)
    override suspend fun subscriptions(userId: String): List<SubscriptionRow> = engine.listSubscriptions(userId)
    override suspend fun balanceCheckpoints(userId: String): List<WalletBalanceCheckpointRow> =
        engine.listWalletBalanceCheckpoints(userId)

    override suspend fun groups(): List<GroupRow> = engine.listGroups(OfflineRuntime.activeUserId())
    override suspend fun expenses(groupIds: List<String>): List<SplitExpenseRow> = engine.listSplitExpenses(groupIds)
    override suspend fun shares(groupIds: List<String>): List<SplitShareRow> = engine.listSplitShares(groupIds)
    override suspend fun settlements(groupIds: List<String>): List<SettlementRow> = engine.listSettlements(groupIds)
}

class LocalBudgetDataSource(private val engine: LocalFinanceEngine) : BudgetDataSource {
    override suspend fun listBudgets(userId: String): List<BudgetRow> = engine.listBudgets(userId)
    override suspend fun listLogs(userId: String): List<BudgetLogRow> = engine.listBudgetLogs(userId)
    override suspend fun listPersonalEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        engine.listRatesForCurrency(userId, currency, date)

    override suspend fun insertBudget(row: BudgetInsert): BudgetRow =
        engine.insertBudget(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow =
        engine.updateBudget(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun softDelete(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow =
        engine.softDeleteBudget(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun deactivate(userId: String, id: String, row: BudgetDeactivateUpdate): BudgetRow =
        engine.deactivateBudget(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun setRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow =
        engine.setBudgetRecurring(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun insertLog(row: BudgetLogInsert): BudgetLogRow = engine.insertBudgetLog(row)
}

class LocalGoalsDataSource(private val engine: LocalFinanceEngine) : GoalsDataSource {
    override suspend fun listGoals(userId: String): List<GoalRow> = engine.listGoals(userId)
    override suspend fun listLogs(userId: String): List<GoalLogRow> = engine.listGoalLogs(userId)
    override suspend fun listPriorities(userId: String): List<PriorityRow> = engine.listPriorities(userId)
    override suspend fun listEntries(userId: String): List<GoalEntryRow> = engine.listGoalEntryRows(userId)
    override suspend fun insertGoal(row: GoalInsert): GoalRow =
        engine.insertGoal(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow =
        engine.updateGoal(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow =
        engine.updateGoalCurrent(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateCurrentCas(
        userId: String,
        id: String,
        expectedCurrent: Double,
        row: GoalCurrentUpdate,
    ): GoalRow? = engine.updateGoalCurrentCas(userId, id, expectedCurrent, row)
        ?.also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow =
        engine.updateGoalStatus(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun softDelete(userId: String, id: String, row: GoalDeleteUpdate): GoalRow =
        engine.softDeleteGoal(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun insertLog(row: GoalLogInsert): GoalLogRow = engine.insertGoalLog(row)
    override suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow =
        engine.updateEntryMetadata(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }
}

class LocalLedgerDataSource(private val engine: LocalFinanceEngine) : LedgerDataSource {
    override suspend fun listEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntriesForViewer(userId)

    override suspend fun listContacts(userId: String): List<LedgerContactRow> = engine.listLedgerContacts(userId)
    override suspend fun listBillRefs(userId: String): List<LedgerBillRefRow> = engine.listBillRefs(userId)
    override suspend fun listRates(userId: String, currency: String, date: String): List<ExchangeRateRow> =
        engine.listRatesForCurrency(userId, currency, date)

    override suspend fun insertEntry(row: LedgerEntryInsert): TransactionRow =
        engine.insertLedgerEntry(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow =
        engine.updateLedgerEntry(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun softDelete(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int =
        engine.softDeleteLedgerEntries(userId, ids, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun restore(userId: String, ids: List<String>) {
        engine.restorePairedLedgerEntries(userId, ids, includePairedWallet = true)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert = engine.insertActivity(row)
}

class LocalBillsDataSource(private val engine: LocalFinanceEngine) : BillsDataSource {
    override suspend fun listBills(userId: String): List<BillRow> = engine.listBills(userId)
    override suspend fun listActivity(userId: String): List<ActivityInsert> = engine.listActivityInserts(userId)
    override suspend fun insertBill(row: BillInsert): BillRow =
        engine.insertBill(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateBill(userId: String, id: String, row: BillUpdate): BillRow =
        engine.updateBill(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun listAttachments(userId: String): List<AttachmentRow> = engine.listAttachments(userId)

    override suspend fun insertAttachment(row: AttachmentInsert): AttachmentRow = engine.insertAttachment(row)
    override suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: AttachmentEntityUpdate) =
        engine.updateAttachmentEntity(userId, attachmentId, row)

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert = engine.insertActivity(row)
}

class LocalContactsDataSource(private val engine: LocalFinanceEngine) : ContactsDataSource {
    override suspend fun listContacts(userId: String): List<ContactRow> = engine.listContacts(userId)
    override suspend fun listEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntriesForViewer(userId)

    override suspend fun listActivities(userId: String): List<ActivityInsert> = engine.listActivityInserts(userId)
    override suspend fun insertContact(row: ContactInsert): ContactRow =
        engine.insertContact(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow =
        engine.updateContact(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert = engine.insertActivity(row)
}

class LocalTaxonomyDataSource(private val engine: LocalFinanceEngine) : TaxonomyDataSource {
    override suspend fun listCategories(userId: String): List<CategoryRow> = engine.listCategories(userId)
    override suspend fun insertCategory(row: CategoryInsert): CategoryRow =
        engine.insertCategory(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow =
        engine.updateCategory(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updateCategoryDetails(
        userId: String,
        id: String,
        row: CategoryDetailsUpdate,
    ): CategoryRow = engine.updateCategoryDetails(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun listCategoryUsageCounts(userId: String): Map<String, CategoryUsageCount> =
        engine.listCategoryUsageCounts(userId)

    override suspend fun reassignCategory(userId: String, fromCategoryId: String, toCategoryId: String?) {
        engine.reassignCategory(userId, fromCategoryId, toCategoryId)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun deleteCategory(userId: String, id: String) {
        engine.deleteCategory(userId, id)
        OfflineRuntime.refreshStatsAsync()
    }

    override suspend fun listPriorities(userId: String): List<PriorityRow> = engine.listPriorities(userId)
    override suspend fun insertPriority(row: PriorityInsert): PriorityRow =
        engine.insertPriority(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow =
        engine.updatePriority(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun updatePriorityDetails(
        userId: String,
        id: String,
        row: PriorityDetailsUpdate,
    ): PriorityRow = engine.updatePriorityDetails(userId, id, row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun deletePriority(userId: String, id: String) {
        engine.deletePriority(userId, id)
        OfflineRuntime.refreshStatsAsync()
    }
}

class LocalAnalyticsDataSource(private val engine: LocalFinanceEngine) : AnalyticsDataSource {
    override suspend fun listEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun listCategories(userId: String): List<CategoryRow> = engine.listCategories(userId)
    override suspend fun listAccounts(userId: String): List<AccountRow> = engine.listAccounts(userId)
    override suspend fun listLedgerEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntriesForViewer(userId)

    override suspend fun listRates(userId: String): List<ExchangeRateRow> = engine.listExchangeRates(userId)
    override suspend fun listBudgets(userId: String): List<BudgetRow> = engine.listBudgets(userId)
    override suspend fun listSubscriptions(userId: String): List<SubscriptionRow> = engine.listSubscriptions(userId)

    override suspend fun listGroups(): List<GroupRow> = engine.listGroups(OfflineRuntime.activeUserId())
    override suspend fun listExpenses(groupIds: List<String>): List<SplitExpenseRow> = engine.listSplitExpenses(groupIds)
    override suspend fun listShares(groupIds: List<String>): List<SplitShareRow> = engine.listSplitShares(groupIds)
    override suspend fun listSettlements(groupIds: List<String>): List<SettlementRow> = engine.listSettlements(groupIds)
}

class LocalReportsDataSource(private val engine: LocalFinanceEngine) : ReportsDataSource {
    override suspend fun personalEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun ledgerEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntriesForViewer(userId)

    override suspend fun categories(userId: String): List<CategoryRow> = engine.listCategories(userId)
    override suspend fun contacts(userId: String): List<ReportContactRow> = engine.listReportContacts(userId)
    override suspend fun rates(userId: String): List<ExchangeRateRow> = engine.listExchangeRates(userId)

    override suspend fun groups(userId: String): List<GroupRow> = engine.listGroups(userId)
    override suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow> =
        engine.listSplitExpenses(groupIds)

    override suspend fun shares(userId: String, groupIds: List<String>): List<SplitShareRow> =
        engine.listSplitShares(groupIds)

    override suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow> =
        engine.listSettlements(groupIds)
}

class LocalExchangeDataSource(private val engine: LocalFinanceEngine) : ExchangeDataSource {
    override suspend fun listRates(userId: String): List<ExchangeRateRow> = engine.listExchangeRates(userId)
    override suspend fun insertRate(row: ExchangeRateInsert): ExchangeRateRow =
        engine.insertExchangeRate(row).also { OfflineRuntime.refreshStatsAsync() }

    override suspend fun upsertRates(userId: String, rows: List<ExchangeRateInsert>) {
        engine.upsertExchangeRates(userId, rows)
        OfflineRuntime.refreshStatsAsync()
    }
}

class LocalActivityDataSource(private val engine: LocalFinanceEngine) : ActivityDataSource {
    override suspend fun notifications(userId: String): List<NotificationRow> = engine.listNotifications(userId)
    override suspend fun markNotificationRead(userId: String, id: String, readAt: String) =
        engine.markNotificationRead(userId, id, readAt)

    override suspend fun activity(userId: String, groupId: String?): List<ActivityRow> =
        engine.listActivity(userId, groupId)
}

class LocalExportDataSource(private val engine: LocalFinanceEngine) : ExportDataSource {
    override suspend fun personalEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntries(userId, "personal")

    override suspend fun categories(userId: String): List<CategoryRow> = engine.listCategories(userId)

    override suspend fun ledgerEntries(userId: String): List<TransactionRow> =
        engine.listLedgerEntriesForViewer(userId)

    override suspend fun contacts(userId: String): List<LedgerContactRow> = engine.listLedgerContacts(userId)
    override suspend fun groups(userId: String): List<GroupRow> = engine.listGroups(userId)
    override suspend fun expenses(userId: String, groupIds: List<String>): List<SplitExpenseRow> =
        engine.listSplitExpenses(groupIds)

    override suspend fun shares(userId: String, groupIds: List<String>): List<SplitShareRow> =
        engine.listSplitShares(groupIds)

    override suspend fun settlements(userId: String, groupIds: List<String>): List<SettlementRow> =
        engine.listSettlements(groupIds)
}
