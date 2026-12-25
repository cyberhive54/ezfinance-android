package com.ezfinance.app.data.local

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
import com.ezfinance.app.data.model.BudgetRecurringUpdate
import com.ezfinance.app.data.model.BudgetRow
import com.ezfinance.app.data.model.BudgetUpdate
import com.ezfinance.app.data.model.CaptureRuleRow
import com.ezfinance.app.data.model.CapturedItemRow
import com.ezfinance.app.data.model.CapturedParsedUpdate
import com.ezfinance.app.data.model.CapturedStatusUpdate
import com.ezfinance.app.data.model.UnrecognizedSmsRow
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
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.LocalAttachmentStateRow
import com.ezfinance.app.data.model.PaymentLegPrivateMetaRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.SubscriptionInsert
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.SubscriptionUpdate
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.data.model.WalletBalanceCheckpointRow
import com.ezfinance.app.domain.CurrencySpec
import com.ezfinance.app.ui.feature.reports.ReportContactRow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

const val LOCAL_USER_ID = "local_user"

/**
 * Unified local-first storage engine contract.
 * Backed by [SqliteLocalFinanceEngine] on Android and [InMemoryLocalFinanceEngine] in JVM tests.
 */
interface LocalFinanceEngine {
    // Wallets (local SQLite table: wallets; cloud sync table_name remains money_accounts)
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun insertAccount(row: AccountInsert): AccountRow
    suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow
    suspend fun setAccountActive(userId: String, id: String, isActive: Boolean): AccountRow
    suspend fun unlinkAccountEntries(userId: String, accountId: String)
    suspend fun softDeleteAccountEntries(userId: String, accountId: String, deletedAt: String)
    suspend fun deleteAccount(userId: String, id: String)
    suspend fun upsertAccountFromCloud(row: AccountRow)

    // Ledger entries (personal + ledger IOUs)
    suspend fun listLedgerEntries(userId: String, source: String? = null): List<TransactionRow>
    suspend fun listAccountLedgerEntries(userId: String): List<LedgerEntryRow>
    suspend fun insertPersonalEntry(row: TransactionInsert): TransactionRow
    suspend fun updatePersonalEntry(userId: String, id: String, row: TransactionUpdate)
    suspend fun updateTransferPair(userId: String, id: String, pairId: String)
    suspend fun setEntryDeletedAt(userId: String, id: String, deletedAt: String?)
    suspend fun insertLedgerEntry(row: LedgerEntryInsert): TransactionRow
    suspend fun updateLedgerEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow
    suspend fun softDeleteLedgerEntries(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int
    suspend fun listGoalEntryRows(userId: String): List<GoalEntryRow>
    suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow
    suspend fun upsertEntryFromCloud(row: TransactionRow)

    // Budgets
    suspend fun listBudgets(userId: String): List<BudgetRow>
    suspend fun listBudgetLogs(userId: String): List<BudgetLogRow>
    suspend fun insertBudget(row: BudgetInsert): BudgetRow
    suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow
    suspend fun softDeleteBudget(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow
    suspend fun deactivateBudget(userId: String, id: String, row: BudgetDeactivateUpdate): BudgetRow
    suspend fun setBudgetRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow
    suspend fun insertBudgetLog(row: BudgetLogInsert): BudgetLogRow
    suspend fun upsertBudgetFromCloud(row: BudgetRow)

    // Goals
    suspend fun listGoals(userId: String): List<GoalRow>
    suspend fun listGoalLogs(userId: String): List<GoalLogRow>
    suspend fun insertGoal(row: GoalInsert): GoalRow
    suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow
    suspend fun updateGoalCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow
    suspend fun updateGoalCurrentCas(userId: String, id: String, expectedCurrent: Double, row: GoalCurrentUpdate): GoalRow?
    suspend fun updateGoalStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow
    suspend fun softDeleteGoal(userId: String, id: String, row: GoalDeleteUpdate): GoalRow
    suspend fun insertGoalLog(row: GoalLogInsert): GoalLogRow
    suspend fun upsertGoalFromCloud(row: GoalRow)

    // Contacts
    suspend fun listContacts(userId: String): List<ContactRow>
    suspend fun listLedgerContacts(userId: String): List<LedgerContactRow>
    suspend fun listReportContacts(userId: String): List<ReportContactRow>
    suspend fun insertContact(row: ContactInsert): ContactRow
    suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow
    suspend fun upsertContactFromCloud(row: ContactRow)

    // Bills & Attachments
    suspend fun listBills(userId: String): List<BillRow>
    suspend fun listBillRefs(userId: String): List<LedgerBillRefRow>
    suspend fun insertBill(row: BillInsert): BillRow
    suspend fun updateBill(userId: String, id: String, row: BillUpdate): BillRow
    suspend fun upsertBillFromCloud(row: BillRow)
    suspend fun listAttachments(userId: String): List<AttachmentRow>
    suspend fun listTransactionAttachmentRefs(userId: String): List<AttachmentRefRow>
    suspend fun insertAttachment(row: AttachmentInsert): AttachmentRow
    suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: AttachmentEntityUpdate)
    suspend fun deleteAttachmentsForEntity(userId: String, entityType: String, entityId: String)

    // Categories & Priorities
    suspend fun listCategories(userId: String, activeOnly: Boolean = false): List<CategoryRow>
    suspend fun insertCategory(row: CategoryInsert): CategoryRow
    suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow
    suspend fun updateCategoryDetails(userId: String, id: String, row: CategoryDetailsUpdate): CategoryRow
    suspend fun listCategoryUsageCounts(userId: String): Map<String, CategoryUsageCount>
    suspend fun reassignCategory(userId: String, fromCategoryId: String, toCategoryId: String?)
    suspend fun deleteCategory(userId: String, id: String)
    suspend fun upsertCategoryFromCloud(row: CategoryRow)

    suspend fun listPriorities(userId: String): List<PriorityRow>
    suspend fun insertPriority(row: PriorityInsert): PriorityRow
    suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow
    suspend fun updatePriorityDetails(userId: String, id: String, row: PriorityDetailsUpdate): PriorityRow
    suspend fun deletePriority(userId: String, id: String)
    suspend fun upsertPriorityFromCloud(row: PriorityRow)

    // Subscriptions
    suspend fun listSubscriptions(userId: String): List<SubscriptionRow>
    suspend fun insertSubscription(row: SubscriptionInsert): SubscriptionRow
    suspend fun updateSubscription(userId: String, id: String, row: SubscriptionUpdate): SubscriptionRow
    suspend fun deleteSubscription(userId: String, id: String)

    // AutoCapture inbox (staged SMS/notification/scan items + learned merchant rules)
    suspend fun listCapturedItems(userId: String, status: String? = null, limit: Int? = null): List<CapturedItemRow>
    suspend fun insertCapturedItem(row: CapturedItemRow): CapturedItemRow
    suspend fun updateCapturedItemStatus(userId: String, id: String, update: CapturedStatusUpdate)
    suspend fun updateCapturedItemParsed(userId: String, id: String, update: CapturedParsedUpdate)
    suspend fun listCaptureRules(userId: String): List<CaptureRuleRow>
    suspend fun upsertCaptureRule(row: CaptureRuleRow): CaptureRuleRow
    suspend fun deleteCaptureRule(userId: String, id: String)

    // Default Cash wallet & Latest SMS balance checkpoints
    suspend fun ensureDefaultCashWallet(userId: String, defaultCurrency: String = "INR"): AccountRow
    suspend fun upsertWalletBalanceCheckpoint(row: WalletBalanceCheckpointRow): WalletBalanceCheckpointRow
    suspend fun listWalletBalanceCheckpoints(userId: String): List<WalletBalanceCheckpointRow>
    suspend fun dismissWalletBalanceCheckpoint(userId: String, walletId: String, dismissedAt: String)

    // Unparsed SMS retained for later parser improvements (never surfaced as transactions)
    suspend fun insertUnrecognizedSms(row: UnrecognizedSmsRow): UnrecognizedSmsRow
    suspend fun listUnrecognizedSms(userId: String): List<UnrecognizedSmsRow>

    // Exchange Rates
    suspend fun listExchangeRates(userId: String): List<ExchangeRateRow>
    suspend fun listRatesForCurrency(userId: String, currency: String, date: String): List<ExchangeRateRow>
    suspend fun insertExchangeRate(row: ExchangeRateInsert): ExchangeRateRow
    suspend fun upsertExchangeRates(userId: String, rows: List<ExchangeRateInsert>)
    suspend fun upsertExchangeRateFromCloud(row: ExchangeRateRow)

    // Activity & Notifications
    suspend fun listActivity(userId: String, groupId: String? = null): List<ActivityRow>
    suspend fun listActivityInserts(userId: String): List<ActivityInsert>
    suspend fun insertActivity(row: ActivityInsert): ActivityInsert
    suspend fun listNotifications(userId: String): List<NotificationRow>
    suspend fun markNotificationRead(userId: String, id: String, readAt: String)

    // Sync queue & migration
    suspend fun listPendingSync(): List<SyncQueueItem>
    suspend fun markSyncComplete(queueId: String)
    suspend fun markSyncFailed(queueId: String, error: String)
    suspend fun adoptLocalUser(targetUserId: String)
    suspend fun stats(userId: String): LocalDbStats

    // Attachment Upload & Local Cache State
    suspend fun markAttachmentUploaded(userId: String, attachmentId: String, objectPath: String, storageProvider: String, updatedAt: String)
    suspend fun upsertAttachmentFromCloud(row: AttachmentRow)
    suspend fun listLocalAttachmentStates(): List<LocalAttachmentStateRow>
    suspend fun upsertLocalAttachmentState(row: LocalAttachmentStateRow)

    // P2P Shared Ledger, Private Meta & Paired Wallet Transactions
    suspend fun listLedgerPrivateMeta(userId: String): List<LedgerPrivateMetaRow>
    suspend fun upsertLedgerPrivateMeta(row: LedgerPrivateMetaRow)
    suspend fun upsertLedgerPrivateMetaFromCloud(row: LedgerPrivateMetaRow)
    suspend fun listLedgerEntriesForViewer(userId: String): List<TransactionRow>
    suspend fun createPairedWalletLedgerEntry(
        ledgerRow: LedgerEntryInsert,
        walletTx: TransactionInsert?,
        privateNotes: String?,
        reminderAt: String?,
    ): Pair<TransactionRow, TransactionRow?>
    suspend fun updatePairedWalletLedgerEntry(
        userId: String,
        id: String,
        ledgerUpdate: LedgerEntryUpdate,
        walletTxUpdate: TransactionUpdate?,
        walletTxInsertIfNew: TransactionInsert?,
        unlinkWallet: Boolean,
        privateNotes: String?,
        reminderAt: String?,
    ): TransactionRow
    suspend fun softDeletePairedLedgerEntries(userId: String, ids: List<String>, deletedAt: String, updatedAt: String, includePairedWallet: Boolean): Int
    suspend fun restorePairedLedgerEntries(userId: String, ids: List<String>, includePairedWallet: Boolean)

    // Counterparty Correction Proposals & Disputes
    suspend fun listCorrectionProposals(userId: String): List<LedgerCorrectionProposalRow>
    suspend fun submitCorrectionProposal(proposal: LedgerCorrectionProposalRow): LedgerCorrectionProposalRow
    suspend fun respondCorrectionProposal(userId: String, proposalId: String, accept: Boolean, reviewedAt: String): LedgerCorrectionProposalRow
    suspend fun setLedgerDisputeStatus(userId: String, entryId: String, status: String, reason: String?, updatedAt: String): TransactionRow

    // Contact Links, Invitations & Consents
    suspend fun listContactLinks(userId: String): List<ContactLinkRow>
    suspend fun listContactLinkMaps(userId: String): List<ContactLinkLocalMapRow>
    suspend fun listContactInvitations(userId: String): List<ContactInvitationRow>
    suspend fun findPendingContactInvitationByCode(inviteCode: String): ContactInvitationRow?
    suspend fun listSharingConsents(contactLinkId: String): List<LedgerSharingConsentRow>
    suspend fun createContactLinkAndInvite(link: ContactLinkRow, localMap: ContactLinkLocalMapRow, invitation: ContactInvitationRow)
    suspend fun acceptContactLink(linkId: String, acceptorUserId: String, localContactId: String, consent: LedgerSharingConsentRow, acceptedAt: String, inviteCode: String? = null)
    suspend fun updateContactLinkStatus(linkId: String, status: String, localContactId: String?, ownerUserId: String?, updatedAt: String)
    suspend fun recordSharingConsent(consent: LedgerSharingConsentRow, entryIdsToShare: List<String>, peerUserId: String, localUserIsCreditorIds: Set<String>)

    // Offline-first Groups, Normalized Members & Claim Invitations
    suspend fun listGroups(userId: String): List<GroupRow>
    suspend fun upsertGroup(row: GroupRow, initialAdmin: GroupMemberRow?)
    suspend fun listGroupMembers(groupIds: List<String>): List<GroupMemberRow>
    suspend fun upsertGroupMember(row: GroupMemberRow)
    suspend fun listGroupMemberMaps(userId: String): List<GroupMemberLocalMapRow>
    suspend fun upsertGroupMemberMap(row: GroupMemberLocalMapRow)
    suspend fun listGroupInvitations(groupId: String): List<GroupMemberInvitationRow>
    suspend fun insertGroupInvitation(row: GroupMemberInvitationRow)
    suspend fun claimGroupPlaceholder(groupId: String, groupMemberId: String, claimUserId: String, displayName: String, tokenHash: String?, nowIso: String): GroupMemberRow
    suspend fun listSplitExpenses(groupIds: List<String>): List<SplitExpenseRow>
    suspend fun listSplitShares(groupIds: List<String>): List<SplitShareRow>
    suspend fun saveSplitExpenseWithShares(expense: SplitExpenseRow, shares: List<SplitShareRow>, isUpdate: Boolean)
    suspend fun softDeleteSplitExpense(userId: String, expenseId: String, deletedAt: String)
    suspend fun restoreSplitExpense(userId: String, expenseId: String)
    suspend fun listSettlements(groupIds: List<String>): List<SettlementRow>
    suspend fun insertSettlement(row: SettlementRow): SettlementRow
    suspend fun softDeleteSettlement(id: String, deletedAt: String)
    suspend fun restoreSettlement(userId: String, id: String)
    suspend fun upsertGroupBundleFromCloud(
        groups: List<GroupRow>,
        members: List<GroupMemberRow>,
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        settlements: List<SettlementRow>,
    )

    // 3-Tier Cross-Settlement Batches
    suspend fun listSettlementBatches(userId: String): List<SettlementBatchRow>
    suspend fun listPaymentLegs(batchIds: List<String>): List<PaymentLegRow>
    suspend fun listPaymentLegPrivateMeta(userId: String): List<PaymentLegPrivateMetaRow>
    suspend fun listSettlementAllocations(legIds: List<String>): List<SettlementAllocationRow>
    suspend fun applyCrossSettlementBatch(
        batch: SettlementBatchRow,
        legs: List<PaymentLegRow>,
        legPrivateMetas: List<PaymentLegPrivateMetaRow>,
        allocations: List<SettlementAllocationRow>,
        createdLedgerEntries: List<LedgerEntryInsert>,
        createdGroupSettlements: List<SettlementRow>,
        createdWalletEntries: List<TransactionInsert>,
    ): SettlementBatchRow
    suspend fun revertCrossSettlementBatch(userId: String, batchId: String, nowIso: String)

    // Shared Comments, Notifications & Group Activity
    suspend fun listSharedComments(entityType: String, entityId: String): List<SharedCommentRow>
    suspend fun insertSharedComment(row: SharedCommentRow): SharedCommentRow
    suspend fun upsertNotification(row: NotificationRow)
    suspend fun insertGroupActivity(userId: String, groupId: String?, kind: String, summary: String, entityType: String?, entityId: String?)

    // Non-enqueuing cloud pull upserts for P2P, Group Maps/Invites & Comments
    suspend fun upsertContactLinkFromCloud(row: ContactLinkRow)
    suspend fun upsertContactLinkMapFromCloud(row: ContactLinkLocalMapRow)
    suspend fun upsertContactInvitationFromCloud(row: ContactInvitationRow)
    suspend fun upsertSharingConsentFromCloud(row: LedgerSharingConsentRow)
    suspend fun upsertCorrectionProposalFromCloud(row: LedgerCorrectionProposalRow)
    suspend fun upsertGroupMemberMapFromCloud(row: GroupMemberLocalMapRow)
    suspend fun upsertGroupInvitationFromCloud(row: GroupMemberInvitationRow)
    suspend fun upsertSharedCommentFromCloud(row: SharedCommentRow)
}

internal val localSyncJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Pure JVM in-memory implementation of [LocalFinanceEngine] for fast, deterministic unit tests.
 */
class InMemoryLocalFinanceEngine : LocalFinanceEngine {
    private val accounts = mutableListOf<AccountRow>()
    private val entries = mutableListOf<TransactionRow>()
    private val budgets = mutableListOf<BudgetRow>()
    private val budgetLogs = mutableListOf<BudgetLogRow>()
    private val goals = mutableListOf<GoalRow>()
    private val goalLogs = mutableListOf<GoalLogRow>()
    private val contacts = mutableListOf<ContactRow>()
    private val bills = mutableListOf<BillRow>()
    private val attachments = mutableListOf<AttachmentRow>()
    private val categories = mutableListOf<CategoryRow>()
    private val priorities = mutableListOf<PriorityRow>()
    private val subscriptions = mutableListOf<SubscriptionRow>()
    private val capturedItems = mutableListOf<CapturedItemRow>()
    private val captureRules = mutableListOf<CaptureRuleRow>()
    private val unrecognizedSms = mutableListOf<UnrecognizedSmsRow>()
    private val exchangeRates = mutableListOf<ExchangeRateRow>()
    private val activities = mutableListOf<Pair<String, ActivityRow>>() // userId to row
    private val notifications = mutableListOf<NotificationRow>()
    private val queue = mutableListOf<SyncQueueItem>()
    private var nextSeq = 1L

    private val sharedDelegate = InMemorySharedDelegate(
        entries = entries,
        contacts = contacts,
        attachments = attachments,
        notifications = notifications,
        enqueueFn = { table, recordId, op, payloadJson, opKind, idemp ->
            enqueue(table, recordId, op, payloadJson, opKind, idemp)
        },
        insertActivityFn = { userId, groupId, kind, summary, entityType, entityId ->
            activities += userId to ActivityRow(newId(), kind, summary, nowIso(), groupId, entityType, entityId)
        },
    )

    private fun newId(): String = UUID.randomUUID().toString()
    private fun nowIso(): String = Instant.now().toString()

    private fun enqueue(
        table: String,
        recordId: String,
        operation: String,
        payloadJson: String,
        opKind: String = "state_snapshot",
        idempotencyKey: String? = null,
    ) {
        if (opKind == "rpc_command" && idempotencyKey != null) {
            queue.removeAll { it.opKind == "rpc_command" && it.idempotencyKey == idempotencyKey }
        } else {
            queue.removeAll { it.opKind != "rpc_command" && it.tableName == table && it.recordId == recordId }
        }
        queue += SyncQueueItem(
            id = newId(),
            tableName = table,
            recordId = recordId,
            operation = operation,
            payloadJson = payloadJson,
            createdAt = nowIso(),
            seq = nextSeq++,
            opKind = opKind,
            idempotencyKey = idempotencyKey,
        )
    }

    override suspend fun listAccounts(userId: String): List<AccountRow> =
        accounts.filter { it.userId == userId }

    override suspend fun insertAccount(row: AccountInsert): AccountRow {
        val created = AccountRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            isActive = row.isActive,
            notes = row.notes,
            isDefaultCash = row.isDefaultCash,
        )
        accounts += created
        enqueue("money_accounts", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateAccount(userId: String, id: String, row: AccountUpdate): AccountRow {
        val idx = accounts.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Account not found" }
        val updated = accounts[idx].copy(
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            institution = row.institution,
            notes = row.notes,
        )
        accounts[idx] = updated
        enqueue("money_accounts", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun setAccountActive(userId: String, id: String, isActive: Boolean): AccountRow {
        val idx = accounts.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Wallet not found" }
        val updated = accounts[idx].copy(isActive = isActive)
        accounts[idx] = updated
        enqueue("money_accounts", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun unlinkAccountEntries(userId: String, accountId: String) {
        for (i in entries.indices) {
            if (entries[i].userId == userId && entries[i].accountId == accountId) {
                val updated = entries[i].copy(accountId = null)
                entries[i] = updated
                enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
        }
    }

    override suspend fun softDeleteAccountEntries(userId: String, accountId: String, deletedAt: String) {
        for (i in entries.indices) {
            if (entries[i].userId == userId && entries[i].accountId == accountId && entries[i].deletedAt == null) {
                val updated = entries[i].copy(deletedAt = deletedAt)
                entries[i] = updated
                enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
        }
    }

    override suspend fun deleteAccount(userId: String, id: String) {
        val existing = accounts.firstOrNull { it.id == id && it.userId == userId }
        if (existing?.isDefaultCash == true) {
            throw IllegalStateException("Default Cash wallet cannot be deleted")
        }
        accounts.removeAll { it.id == id && it.userId == userId }
        enqueue("money_accounts", id, "delete", "{}")
    }

    override suspend fun upsertAccountFromCloud(row: AccountRow) {
        accounts.removeAll { it.id == row.id }
        accounts += row
    }

    override suspend fun listLedgerEntries(userId: String, source: String?): List<TransactionRow> =
        entries.filter { it.userId == userId && (source == null || it.source == source) }
            .sortedByDescending { it.date }

    override suspend fun listAccountLedgerEntries(userId: String): List<LedgerEntryRow> =
        entries.filter { it.userId == userId && it.source == "personal" }.map {
            LedgerEntryRow(
                id = it.id,
                userId = it.userId,
                amount = it.amount,
                direction = it.direction,
                source = it.source,
                accountId = it.accountId,
                currency = it.currency,
                fxRateToUsd = it.fxRateToUsd,
                date = it.date,
                deletedAt = it.deletedAt,
            )
        }

    override suspend fun insertPersonalEntry(row: TransactionInsert): TransactionRow {
        val now = nowIso()
        val created = TransactionRow(
            id = newId(),
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            transferPairId = row.transferPairId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            frequency = row.frequency,
            metadata = row.metadata,
            createdAt = now,
            amountMinor = CurrencySpec.toMinorUnits(row.amount, row.currency),
            updatedAt = now,
        )
        entries += created
        enqueue("ledger_entries", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updatePersonalEntry(userId: String, id: String, row: TransactionUpdate) {
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) {
            val updated = entries[idx].copy(
                amount = row.amount,
                amountMinor = CurrencySpec.toMinorUnits(row.amount, row.currency),
                direction = row.direction,
                accountId = row.accountId,
                categoryId = row.categoryId,
                currency = row.currency,
                fxRateToUsd = row.fxRateToUsd,
                date = row.date,
                description = row.description,
                notes = row.notes,
                version = entries[idx].version + 1,
                updatedAt = nowIso(),
            )
            entries[idx] = updated
            enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
        }
    }

    override suspend fun updateTransferPair(userId: String, id: String, pairId: String) {
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) {
            val updated = entries[idx].copy(
                transferPairId = pairId,
                version = entries[idx].version + 1,
                updatedAt = nowIso(),
            )
            entries[idx] = updated
            enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
        }
    }

    override suspend fun setEntryDeletedAt(userId: String, id: String, deletedAt: String?) {
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) {
            val updated = entries[idx].copy(
                deletedAt = deletedAt,
                version = entries[idx].version + 1,
                updatedAt = nowIso(),
            )
            entries[idx] = updated
            enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
        }
    }

    override suspend fun insertLedgerEntry(row: LedgerEntryInsert): TransactionRow {
        val now = nowIso()
        val minor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency)
        val created = TransactionRow(
            id = newId(),
            userId = row.userId,
            amount = row.amount,
            direction = row.direction,
            source = row.source,
            accountId = row.accountId,
            categoryId = row.categoryId,
            contactId = row.contactId,
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            frequency = row.frequency,
            metadata = row.metadata,
            createdAt = now,
            amountMinor = minor,
            creditorUserId = row.creditorUserId,
            debtorUserId = row.debtorUserId,
            contactLinkId = row.contactLinkId,
            sharingScope = row.sharingScope,
            dueDate = row.dueDate,
            interestConfigJson = row.interestConfigJson,
            settlementBatchId = row.settlementBatchId,
            updatedAt = now,
        )
        entries += created
        enqueue("ledger_entries", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateLedgerEntry(userId: String, id: String, row: LedgerEntryUpdate): TransactionRow {
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Ledger entry not found" }
        val updated = entries[idx].copy(
            contactId = row.contactId,
            direction = row.direction,
            amount = row.amount,
            amountMinor = row.amountMinor ?: CurrencySpec.toMinorUnits(row.amount, row.currency),
            currency = row.currency,
            fxRateToUsd = row.fxRateToUsd,
            date = row.date,
            description = row.description,
            notes = row.notes,
            accountId = row.accountId,
            categoryId = row.categoryId,
            dueDate = row.dueDate,
            interestConfigJson = row.interestConfigJson,
            version = entries[idx].version + 1,
            updatedAt = row.updatedAt,
        )
        entries[idx] = updated
        enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun softDeleteLedgerEntries(userId: String, ids: List<String>, row: LedgerSoftDeleteUpdate): Int {
        var count = 0
        for (i in entries.indices) {
            if (entries[i].userId == userId && entries[i].id in ids) {
                val updated = entries[i].copy(deletedAt = row.deletedAt)
                entries[i] = updated
                enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
                count++
            }
        }
        return count
    }

    override suspend fun listGoalEntryRows(userId: String): List<GoalEntryRow> =
        entries.filter { it.userId == userId }.map {
            GoalEntryRow(it.id, it.direction, it.deletedAt, it.metadata)
        }

    override suspend fun updateEntryMetadata(userId: String, id: String, row: EntryMetadataUpdate): GoalEntryRow {
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Entry not found" }
        val updated = entries[idx].copy(metadata = row.metadata)
        entries[idx] = updated
        enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return GoalEntryRow(updated.id, updated.direction, updated.deletedAt, updated.metadata)
    }

    override suspend fun upsertEntryFromCloud(row: TransactionRow) {
        entries.removeAll { it.id == row.id }
        entries += row
    }

    override suspend fun listBudgets(userId: String): List<BudgetRow> =
        budgets.filter { it.userId == userId }

    override suspend fun listBudgetLogs(userId: String): List<BudgetLogRow> =
        budgetLogs.filter { it.userId == userId }

    override suspend fun insertBudget(row: BudgetInsert): BudgetRow {
        val now = nowIso()
        val created = BudgetRow(
            id = newId(),
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            period = row.period,
            startDate = row.startDate,
            endDate = row.endDate,
            categoryId = row.categoryId,
            isActive = row.isActive,
            userId = row.userId,
            parentId = row.parentId,
            rollover = row.rollover,
            recurring = row.recurring,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
        )
        budgets += created
        enqueue("budgets", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateBudget(userId: String, id: String, row: BudgetUpdate): BudgetRow {
        val idx = budgets.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Budget not found" }
        val updated = budgets[idx].copy(
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            period = row.period,
            startDate = row.startDate,
            endDate = row.endDate,
            categoryId = row.categoryId,
            parentId = row.parentId,
            rollover = row.rollover,
            recurring = row.recurring,
            notes = row.notes,
            updatedAt = row.updatedAt,
        )
        budgets[idx] = updated
        enqueue("budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun softDeleteBudget(userId: String, id: String, row: BudgetLifecycleUpdate): BudgetRow {
        val idx = budgets.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Budget not found" }
        val updated = budgets[idx].copy(deletedAt = row.deletedAt, isActive = row.isActive, updatedAt = row.updatedAt)
        budgets[idx] = updated
        enqueue("budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun deactivateBudget(userId: String, id: String, row: BudgetDeactivateUpdate): BudgetRow {
        val idx = budgets.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Budget not found" }
        val updated = budgets[idx].copy(isActive = row.isActive, updatedAt = row.updatedAt)
        budgets[idx] = updated
        enqueue("budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun setBudgetRecurring(userId: String, id: String, row: BudgetRecurringUpdate): BudgetRow {
        val idx = budgets.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Budget not found" }
        val updated = budgets[idx].copy(recurring = row.recurring, updatedAt = row.updatedAt)
        budgets[idx] = updated
        enqueue("budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun insertBudgetLog(row: BudgetLogInsert): BudgetLogRow {
        val created = BudgetLogRow(newId(), row.budgetId, row.userId, row.action, row.amount, row.metadata, nowIso())
        budgetLogs += created
        return created
    }

    override suspend fun upsertBudgetFromCloud(row: BudgetRow) {
        budgets.removeAll { it.id == row.id }
        budgets += row
    }

    override suspend fun listGoals(userId: String): List<GoalRow> =
        goals.filter { it.userId == userId }

    override suspend fun listGoalLogs(userId: String): List<GoalLogRow> =
        goalLogs.filter { it.userId == userId }.sortedByDescending { it.createdAt }

    override suspend fun insertGoal(row: GoalInsert): GoalRow {
        val now = nowIso()
        val created = GoalRow(
            id = newId(),
            name = row.name,
            targetAmount = row.targetAmount,
            currentAmount = 0.0,
            currency = row.currency,
            status = row.status,
            userId = row.userId,
            priorityId = row.priorityId,
            startDate = row.startDate,
            endDate = row.endDate,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
        )
        goals += created
        enqueue("goals", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateGoal(userId: String, id: String, row: GoalUpdate): GoalRow {
        val idx = goals.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Goal not found" }
        val updated = goals[idx].copy(
            name = row.name,
            targetAmount = row.targetAmount,
            currency = row.currency,
            status = row.status,
            startDate = row.startDate,
            endDate = row.endDate,
            priorityId = row.priorityId,
            notes = row.notes,
            updatedAt = row.updatedAt,
        )
        goals[idx] = updated
        enqueue("goals", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun updateGoalCurrent(userId: String, id: String, row: GoalCurrentUpdate): GoalRow {
        val idx = goals.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Goal not found" }
        val updated = goals[idx].copy(currentAmount = row.currentAmount, updatedAt = row.updatedAt)
        goals[idx] = updated
        enqueue("goals", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun updateGoalCurrentCas(
        userId: String,
        id: String,
        expectedCurrent: Double,
        row: GoalCurrentUpdate,
    ): GoalRow? {
        val idx = goals.indexOfFirst { it.id == id && it.userId == userId }
        if (idx < 0) return null
        if (goals[idx].currentAmount != expectedCurrent) return null
        return updateGoalCurrent(userId, id, row)
    }

    override suspend fun updateGoalStatus(userId: String, id: String, row: GoalStatusUpdate): GoalRow {
        val idx = goals.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Goal not found" }
        val updated = goals[idx].copy(status = row.status, updatedAt = row.updatedAt)
        goals[idx] = updated
        enqueue("goals", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun softDeleteGoal(userId: String, id: String, row: GoalDeleteUpdate): GoalRow {
        val idx = goals.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Goal not found" }
        val updated = goals[idx].copy(deletedAt = row.deletedAt, updatedAt = row.updatedAt)
        goals[idx] = updated
        enqueue("goals", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun insertGoalLog(row: GoalLogInsert): GoalLogRow {
        val created = GoalLogRow(newId(), row.goalId, row.userId, row.action, row.amount, row.metadata, nowIso())
        goalLogs += created
        return created
    }

    override suspend fun upsertGoalFromCloud(row: GoalRow) {
        goals.removeAll { it.id == row.id }
        goals += row
    }

    override suspend fun listContacts(userId: String): List<ContactRow> =
        contacts.filter { it.userId == userId }.sortedBy { it.name }

    override suspend fun listLedgerContacts(userId: String): List<LedgerContactRow> =
        listContacts(userId).map { LedgerContactRow(it.id, it.name) }

    override suspend fun listReportContacts(userId: String): List<ReportContactRow> =
        listContacts(userId).map { ReportContactRow(it.id, it.name) }

    override suspend fun insertContact(row: ContactInsert): ContactRow {
        val now = nowIso()
        val created = ContactRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            type = row.type,
            phone = row.phone,
            email = row.email,
            address = row.address,
            photoUrl = row.photoUrl,
            notes = row.notes,
            createdAt = now,
            updatedAt = now,
            upiId = row.upiId,
            linkStatus = row.linkStatus,
            avatarKey = row.avatarKey,
        )
        contacts += created
        enqueue("contacts", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateContact(userId: String, id: String, row: ContactUpdate): ContactRow {
        val idx = contacts.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Contact not found" }
        val updated = contacts[idx].copy(
            name = row.name,
            type = row.type,
            phone = row.phone,
            email = row.email,
            address = row.address,
            notes = row.notes,
            photoUrl = row.photoUrl,
            updatedAt = row.updatedAt,
            upiId = row.upiId ?: contacts[idx].upiId,
            linkStatus = row.linkStatus ?: contacts[idx].linkStatus,
            avatarKey = row.avatarKey,
        )
        contacts[idx] = updated
        enqueue("contacts", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun upsertContactFromCloud(row: ContactRow) {
        contacts.removeAll { it.id == row.id }
        contacts += row
    }

    override suspend fun listBills(userId: String): List<BillRow> =
        bills.filter { it.userId == userId }.sortedByDescending { it.createdAt }

    override suspend fun listBillRefs(userId: String): List<LedgerBillRefRow> =
        bills.filter { it.userId == userId }.map { LedgerBillRefRow(it.ledgerEntryId) }

    override suspend fun insertBill(row: BillInsert): BillRow {
        val now = nowIso()
        val created = BillRow(
            id = newId(),
            userId = row.userId,
            ledgerEntryId = row.ledgerEntryId,
            contactId = row.contactId,
            attachmentId = row.attachmentId,
            billNumber = row.billNumber,
            billDate = row.billDate,
            billAmount = row.billAmount,
            notes = row.notes,
            imageUrl = row.imageUrl,
            createdAt = now,
            updatedAt = now,
        )
        bills += created
        enqueue("ledger_bills", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateBill(userId: String, id: String, row: BillUpdate): BillRow {
        val idx = bills.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Bill not found" }
        val updated = bills[idx].copy(
            ledgerEntryId = row.ledgerEntryId,
            contactId = row.contactId,
            billNumber = row.billNumber,
            billDate = row.billDate,
            billAmount = row.billAmount,
            notes = row.notes,
            imageUrl = row.imageUrl,
            updatedAt = row.updatedAt,
        )
        bills[idx] = updated
        enqueue("ledger_bills", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun upsertBillFromCloud(row: BillRow) {
        bills.removeAll { it.id == row.id }
        bills += row
    }

    override suspend fun listAttachments(userId: String): List<AttachmentRow> =
        attachments.filter { it.userId == userId }

    override suspend fun listTransactionAttachmentRefs(userId: String): List<AttachmentRefRow> =
        attachments.filter { it.userId == userId && it.entityType == "transaction" }.map { AttachmentRefRow(it.entityId) }

    override suspend fun insertAttachment(row: AttachmentInsert): AttachmentRow {
        val created = AttachmentRow(
            id = newId(),
            userId = row.userId,
            folder = row.folder,
            publicId = row.publicId,
            url = row.url,
            resourceType = row.resourceType,
            mimeType = row.mimeType,
            bytes = row.bytes,
            entityType = row.entityType,
            entityId = row.entityId,
            storageProvider = row.storageProvider,
            objectPath = row.objectPath,
            visibility = row.visibility,
        )
        attachments += created
        val isLocal = row.url.startsWith("file://") || row.url.startsWith("/")
        sharedDelegate.upsertLocalAttachmentState(
            LocalAttachmentStateRow(
                attachmentId = created.id,
                localFilePath = if (isLocal) row.url else "",
                uploadStatus = if (isLocal && row.objectPath.isNullOrBlank()) "pending_upload" else "uploaded",
                localCacheStatus = if (isLocal) "cached" else "missing",
                updatedAt = nowIso(),
            ),
        )
        return created
    }

    override suspend fun updateAttachmentEntity(userId: String, attachmentId: String, row: AttachmentEntityUpdate) {
        val idx = attachments.indexOfFirst { it.id == attachmentId && it.userId == userId }
        if (idx >= 0) attachments[idx] = attachments[idx].copy(entityId = row.entityId)
    }

    override suspend fun deleteAttachmentsForEntity(userId: String, entityType: String, entityId: String) {
        val removedIds = attachments
            .filter { it.userId == userId && it.entityType == entityType && it.entityId == entityId }
            .map { it.id }
        if (removedIds.isEmpty()) return
        attachments.removeAll { it.id in removedIds }
        removedIds.forEach { enqueue("attachments", it, "delete", "{}") }
    }

    override suspend fun listCategories(userId: String, activeOnly: Boolean): List<CategoryRow> =
        categories.filter { it.userId == userId && (!activeOnly || it.isActive) }.sortedBy { it.name }

    override suspend fun insertCategory(row: CategoryInsert): CategoryRow {
        val now = nowIso()
        val created = CategoryRow(
            id = newId(),
            name = row.name,
            isActive = row.isActive,
            userId = row.userId,
            groupId = row.groupId,
            kind = row.kind,
            color = row.color,
            icon = row.icon,
            createdAt = now,
            updatedAt = now,
        )
        categories += created
        enqueue("categories", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updateCategory(userId: String, id: String, row: CategoryUpdate): CategoryRow {
        val idx = categories.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Category not found" }
        val updated = categories[idx].copy(name = row.name, updatedAt = row.updatedAt)
        categories[idx] = updated
        enqueue("categories", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun updateCategoryDetails(userId: String, id: String, row: CategoryDetailsUpdate): CategoryRow {
        val idx = categories.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Category not found" }
        val updated = categories[idx].copy(
            name = row.name,
            color = row.color,
            icon = row.icon,
            updatedAt = row.updatedAt,
        )
        categories[idx] = updated
        enqueue("categories", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun listCategoryUsageCounts(userId: String): Map<String, CategoryUsageCount> {
        val result = mutableMapOf<String, CategoryUsageCount>()
        entries.filter { it.userId == userId && it.deletedAt == null }.forEach { tx ->
            val cid = tx.categoryId ?: return@forEach
            val cur = result[cid] ?: CategoryUsageCount()
            result[cid] = cur.copy(transactionCount = cur.transactionCount + 1)
        }
        budgets.filter { it.userId == userId && it.deletedAt == null }.forEach { b ->
            val cid = b.categoryId ?: return@forEach
            val cur = result[cid] ?: CategoryUsageCount()
            result[cid] = cur.copy(budgetCount = cur.budgetCount + 1)
        }
        subscriptions.filter { it.userId == userId }.forEach { s ->
            val cid = s.categoryId ?: return@forEach
            val cur = result[cid] ?: CategoryUsageCount()
            result[cid] = cur.copy(subscriptionCount = cur.subscriptionCount + 1)
        }
        return result
    }

    override suspend fun reassignCategory(userId: String, fromCategoryId: String, toCategoryId: String?) {
        for (i in entries.indices) {
            if (entries[i].userId == userId && entries[i].categoryId == fromCategoryId) {
                val updated = entries[i].copy(categoryId = toCategoryId)
                entries[i] = updated
                enqueue("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
        }
        for (i in budgets.indices) {
            if (budgets[i].userId == userId && budgets[i].categoryId == fromCategoryId) {
                val updated = budgets[i].copy(categoryId = toCategoryId, updatedAt = nowIso())
                budgets[i] = updated
                enqueue("budgets", updated.id, "upsert", localSyncJson.encodeToString(updated))
            }
        }
        for (i in subscriptions.indices) {
            if (subscriptions[i].userId == userId && subscriptions[i].categoryId == fromCategoryId) {
                subscriptions[i] = subscriptions[i].copy(categoryId = toCategoryId, updatedAt = nowIso())
            }
        }
    }

    override suspend fun deleteCategory(userId: String, id: String) {
        categories.removeAll { it.id == id && it.userId == userId }
        enqueue("categories", id, "delete", "{}")
    }

    override suspend fun upsertCategoryFromCloud(row: CategoryRow) {
        categories.removeAll { it.id == row.id }
        categories += row
    }

    override suspend fun listPriorities(userId: String): List<PriorityRow> =
        priorities.filter { it.userId == userId }.sortedBy { it.rank }

    override suspend fun insertPriority(row: PriorityInsert): PriorityRow {
        val created = PriorityRow(newId(), row.userId, row.name, row.rank, row.color, nowIso())
        priorities += created
        enqueue("priorities", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun updatePriority(userId: String, id: String, row: PriorityUpdate): PriorityRow {
        val idx = priorities.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Priority not found" }
        val updated = priorities[idx].copy(name = row.name)
        priorities[idx] = updated
        enqueue("priorities", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun updatePriorityDetails(userId: String, id: String, row: PriorityDetailsUpdate): PriorityRow {
        val idx = priorities.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Priority not found" }
        val updated = priorities[idx].copy(name = row.name, rank = row.rank, color = row.color)
        priorities[idx] = updated
        enqueue("priorities", updated.id, "upsert", localSyncJson.encodeToString(updated))
        return updated
    }

    override suspend fun deletePriority(userId: String, id: String) {
        priorities.removeAll { it.id == id && it.userId == userId }
        enqueue("priorities", id, "delete", "{}")
    }

    override suspend fun upsertPriorityFromCloud(row: PriorityRow) {
        priorities.removeAll { it.id == row.id }
        priorities += row
    }

    override suspend fun listSubscriptions(userId: String): List<SubscriptionRow> =
        subscriptions.filter { it.userId == userId }.sortedBy { it.nextRenewalDate }

    override suspend fun insertSubscription(row: SubscriptionInsert): SubscriptionRow {
        val now = nowIso()
        val created = SubscriptionRow(
            id = newId(),
            userId = row.userId,
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            billingCycle = row.billingCycle,
            nextRenewalDate = row.nextRenewalDate,
            status = row.status,
            walletId = row.walletId,
            categoryId = row.categoryId,
            reminderDaysBefore = row.reminderDaysBefore,
            notes = row.notes,
            lastPaidDate = null,
            color = row.color,
            icon = row.icon,
            createdAt = now,
            updatedAt = now,
        )
        subscriptions += created
        return created
    }

    override suspend fun updateSubscription(userId: String, id: String, row: SubscriptionUpdate): SubscriptionRow {
        val idx = subscriptions.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Subscription not found" }
        val updated = subscriptions[idx].copy(
            name = row.name,
            amount = row.amount,
            currency = row.currency,
            billingCycle = row.billingCycle,
            nextRenewalDate = row.nextRenewalDate,
            status = row.status,
            walletId = row.walletId,
            categoryId = row.categoryId,
            reminderDaysBefore = row.reminderDaysBefore,
            notes = row.notes,
            lastPaidDate = row.lastPaidDate,
            color = row.color,
            icon = row.icon,
            updatedAt = row.updatedAt,
        )
        subscriptions[idx] = updated
        return updated
    }

    override suspend fun deleteSubscription(userId: String, id: String) {
        subscriptions.removeAll { it.id == id && it.userId == userId }
    }

    override suspend fun listCapturedItems(userId: String, status: String?, limit: Int?): List<CapturedItemRow> =
        capturedItems.filter { it.userId == userId && (status == null || it.status == status) }
            .sortedByDescending { it.capturedAt }
            .let { list -> if (limit != null && limit > 0) list.take(limit) else list }

    override suspend fun insertCapturedItem(row: CapturedItemRow): CapturedItemRow {
        // Unique (user_id, dedup_hash): replays from queue/backfill are ignored.
        val existing = capturedItems.firstOrNull { it.userId == row.userId && it.dedupHash == row.dedupHash }
        if (existing != null) return existing
        val created = row.copy(id = row.id.ifBlank { newId() })
        capturedItems += created
        return created
    }

    private val balanceCheckpoints = mutableListOf<WalletBalanceCheckpointRow>()

    override suspend fun updateCapturedItemStatus(userId: String, id: String, update: CapturedStatusUpdate) {
        val idx = capturedItems.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) {
            val current = capturedItems[idx]
            val nextRawBody = when {
                update.clearRawBody -> null
                update.rawBody != null -> update.rawBody
                else -> current.rawBody
            }
            capturedItems[idx] = current.copy(
                status = update.status,
                linkedTransactionId = update.linkedTransactionId ?: current.linkedTransactionId,
                rawBody = nextRawBody,
            )
        }
    }

    override suspend fun updateCapturedItemParsed(userId: String, id: String, update: CapturedParsedUpdate) {
        val idx = capturedItems.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) capturedItems[idx] = capturedItems[idx].copy(parsed = update.parsed, confidence = update.confidence)
    }

    override suspend fun listCaptureRules(userId: String): List<CaptureRuleRow> =
        captureRules.filter { it.userId == userId }

    override suspend fun upsertCaptureRule(row: CaptureRuleRow): CaptureRuleRow {
        val idx = captureRules.indexOfFirst { it.userId == row.userId && it.merchantKeyword == row.merchantKeyword }
        val existingId = if (idx >= 0) captureRules[idx].id else ""
        val stored = row.copy(id = row.id.ifBlank { existingId.ifBlank { newId() } })
        if (idx >= 0) captureRules[idx] = stored else captureRules += stored
        return stored
    }

    override suspend fun deleteCaptureRule(userId: String, id: String) {
        captureRules.removeAll { it.userId == userId && it.id == id }
    }

    override suspend fun ensureDefaultCashWallet(userId: String, defaultCurrency: String): AccountRow {
        accounts.firstOrNull { it.userId == userId && it.isDefaultCash }?.let { return it }
        val existingCashIdx = accounts.indexOfFirst { it.userId == userId && it.type.equals("cash", ignoreCase = true) }
        if (existingCashIdx >= 0) {
            val promoted = accounts[existingCashIdx].copy(isDefaultCash = true, isActive = true)
            accounts[existingCashIdx] = promoted
            enqueue("money_accounts", promoted.id, "upsert", localSyncJson.encodeToString(promoted))
            return promoted
        }
        return insertAccount(
            AccountInsert(
                userId = userId,
                name = "Cash",
                type = "cash",
                currency = defaultCurrency.trim().uppercase().ifBlank { "INR" },
                openingBalance = 0.0,
                isActive = true,
                isDefaultCash = true,
            ),
        )
    }

    override suspend fun upsertWalletBalanceCheckpoint(row: WalletBalanceCheckpointRow): WalletBalanceCheckpointRow {
        val idx = balanceCheckpoints.indexOfFirst { it.walletId == row.walletId && it.userId == row.userId }
        if (idx >= 0) {
            val existing = balanceCheckpoints[idx]
            if (existing.latestSmsEpochMs > row.latestSmsEpochMs) return existing
            val nextDismissed = if (existing.latestSmsEpochMs == row.latestSmsEpochMs && existing.smsBalance == row.smsBalance) {
                existing.dismissedAt
            } else {
                null
            }
            val updated = row.copy(dismissedAt = nextDismissed, updatedAt = row.updatedAt.ifBlank { nowIso() })
            balanceCheckpoints[idx] = updated
            return updated
        }
        val created = row.copy(updatedAt = row.updatedAt.ifBlank { nowIso() })
        balanceCheckpoints += created
        return created
    }

    override suspend fun listWalletBalanceCheckpoints(userId: String): List<WalletBalanceCheckpointRow> =
        balanceCheckpoints.filter { it.userId == userId }.sortedByDescending { it.latestSmsEpochMs }

    override suspend fun dismissWalletBalanceCheckpoint(userId: String, walletId: String, dismissedAt: String) {
        val idx = balanceCheckpoints.indexOfFirst { it.walletId == walletId && it.userId == userId }
        if (idx >= 0) {
            balanceCheckpoints[idx] = balanceCheckpoints[idx].copy(dismissedAt = dismissedAt)
        }
    }

    override suspend fun insertUnrecognizedSms(row: UnrecognizedSmsRow): UnrecognizedSmsRow {
        val created = row.copy(id = row.id.ifBlank { newId() })
        unrecognizedSms += created
        return created
    }

    override suspend fun listUnrecognizedSms(userId: String): List<UnrecognizedSmsRow> =
        unrecognizedSms.filter { it.userId == userId }.sortedByDescending { it.receivedAt }

    override suspend fun listExchangeRates(userId: String): List<ExchangeRateRow> =
        exchangeRates.filter { it.userId == userId }.sortedByDescending { it.asOf }

    override suspend fun listRatesForCurrency(userId: String, currency: String, date: String): List<ExchangeRateRow> {
        val code = currency.trim().uppercase()
        if (code == "USD") return emptyList()
        val stored = exchangeRates.filter {
            it.userId == userId &&
                it.asOf <= date &&
                ((it.fromCurrency == code && it.toCurrency == "USD") ||
                    (it.fromCurrency == "USD" && it.toCurrency == code))
        }
        if (stored.isNotEmpty()) return stored
        return listOf(
            ExchangeRateRow(
                fromCurrency = code,
                toCurrency = "USD",
                rate = OfflineReferenceRates.rateToUsd(code),
                asOf = "2020-01-01",
                id = "offline_$code",
                userId = userId,
                source = "offline_default",
            ),
        )
    }

    override suspend fun insertExchangeRate(row: ExchangeRateInsert): ExchangeRateRow {
        val created = ExchangeRateRow(
            fromCurrency = row.fromCurrency,
            toCurrency = row.toCurrency,
            rate = row.rate,
            asOf = row.asOf,
            id = newId(),
            userId = row.userId,
            source = row.source,
        )
        exchangeRates += created
        enqueue("exchange_rates", created.id, "upsert", localSyncJson.encodeToString(created))
        return created
    }

    override suspend fun upsertExchangeRates(userId: String, rows: List<ExchangeRateInsert>) {
        for (row in rows) {
            exchangeRates.removeAll {
                it.userId == userId &&
                    it.fromCurrency == row.fromCurrency &&
                    it.toCurrency == row.toCurrency &&
                    it.asOf == row.asOf
            }
            insertExchangeRate(row)
        }
    }

    override suspend fun upsertExchangeRateFromCloud(row: ExchangeRateRow) {
        exchangeRates.removeAll { it.id == row.id }
        exchangeRates += row
    }

    override suspend fun listActivity(userId: String, groupId: String?): List<ActivityRow> =
        activities.filter { (uid, row) ->
            if (groupId != null) row.groupId == groupId else uid == userId
        }.map { it.second }.sortedByDescending { it.createdAt }

    override suspend fun listActivityInserts(userId: String): List<ActivityInsert> =
        activities.filter { it.first == userId }.map { (_, row) ->
            ActivityInsert(userId, row.kind, row.summary, row.entityType ?: "ledger", row.entityId)
        }

    override suspend fun insertActivity(row: ActivityInsert): ActivityInsert {
        activities += row.userId to ActivityRow(
            id = newId(),
            kind = row.kind,
            summary = row.summary,
            createdAt = nowIso(),
            entityType = row.entityType,
            entityId = row.entityId,
        )
        return row
    }

    override suspend fun listNotifications(userId: String): List<NotificationRow> =
        notifications.filter { it.userId == userId }

    override suspend fun markNotificationRead(userId: String, id: String, readAt: String) {
        val idx = notifications.indexOfFirst { it.id == id && it.userId == userId }
        if (idx >= 0) notifications[idx] = notifications[idx].copy(readAt = readAt)
    }

    override suspend fun listPendingSync(): List<SyncQueueItem> = queue.sortedBy { it.seq }

    override suspend fun markSyncComplete(queueId: String) {
        queue.removeAll { it.id == queueId }
    }

    override suspend fun markSyncFailed(queueId: String, error: String) {
        val idx = queue.indexOfFirst { it.id == queueId }
        if (idx >= 0) queue[idx] = queue[idx].copy(lastError = error)
    }

    override suspend fun adoptLocalUser(targetUserId: String) {
        if (targetUserId == LOCAL_USER_ID || targetUserId.isBlank()) return
        for (i in accounts.indices) {
            if (accounts[i].userId == LOCAL_USER_ID) {
                accounts[i] = accounts[i].copy(userId = targetUserId)
                enqueue("money_accounts", accounts[i].id, "upsert", localSyncJson.encodeToString(accounts[i]))
            }
        }
        for (i in entries.indices) {
            val e = entries[i]
            val newUser = if (e.userId == LOCAL_USER_ID) targetUserId else e.userId
            val newCred = if (e.creditorUserId == LOCAL_USER_ID) targetUserId else e.creditorUserId
            val newDebt = if (e.debtorUserId == LOCAL_USER_ID) targetUserId else e.debtorUserId
            if (newUser != e.userId || newCred != e.creditorUserId || newDebt != e.debtorUserId) {
                entries[i] = e.copy(userId = newUser, creditorUserId = newCred, debtorUserId = newDebt)
                enqueue("ledger_entries", entries[i].id, "upsert", localSyncJson.encodeToString(entries[i]))
            }
        }
        for (i in budgets.indices) {
            if (budgets[i].userId == LOCAL_USER_ID) {
                budgets[i] = budgets[i].copy(userId = targetUserId)
                enqueue("budgets", budgets[i].id, "upsert", localSyncJson.encodeToString(budgets[i]))
            }
        }
        for (i in goals.indices) {
            if (goals[i].userId == LOCAL_USER_ID) {
                goals[i] = goals[i].copy(userId = targetUserId)
                enqueue("goals", goals[i].id, "upsert", localSyncJson.encodeToString(goals[i]))
            }
        }
        for (i in contacts.indices) {
            if (contacts[i].userId == LOCAL_USER_ID) {
                contacts[i] = contacts[i].copy(userId = targetUserId)
                enqueue("contacts", contacts[i].id, "upsert", localSyncJson.encodeToString(contacts[i]))
            }
        }
        for (i in bills.indices) {
            if (bills[i].userId == LOCAL_USER_ID) {
                bills[i] = bills[i].copy(userId = targetUserId)
                enqueue("ledger_bills", bills[i].id, "upsert", localSyncJson.encodeToString(bills[i]))
            }
        }
        for (i in categories.indices) {
            if (categories[i].userId == LOCAL_USER_ID) {
                categories[i] = categories[i].copy(userId = targetUserId)
                enqueue("categories", categories[i].id, "upsert", localSyncJson.encodeToString(categories[i]))
            }
        }
        for (i in priorities.indices) {
            if (priorities[i].userId == LOCAL_USER_ID) {
                priorities[i] = priorities[i].copy(userId = targetUserId)
                enqueue("priorities", priorities[i].id, "upsert", localSyncJson.encodeToString(priorities[i]))
            }
        }
        for (i in subscriptions.indices) {
            if (subscriptions[i].userId == LOCAL_USER_ID) {
                subscriptions[i] = subscriptions[i].copy(userId = targetUserId)
            }
        }
        for (i in capturedItems.indices) {
            if (capturedItems[i].userId == LOCAL_USER_ID &&
                capturedItems.none { it.userId == targetUserId && it.dedupHash == capturedItems[i].dedupHash }
            ) {
                capturedItems[i] = capturedItems[i].copy(userId = targetUserId)
            }
        }
        capturedItems.removeAll { it.userId == LOCAL_USER_ID }
        for (i in captureRules.indices) {
            if (captureRules[i].userId == LOCAL_USER_ID &&
                captureRules.none { it.userId == targetUserId && it.merchantKeyword == captureRules[i].merchantKeyword }
            ) {
                captureRules[i] = captureRules[i].copy(userId = targetUserId)
            }
        }
        captureRules.removeAll { it.userId == LOCAL_USER_ID }
        val localToken = "\"$LOCAL_USER_ID\""
        val targetToken = "\"$targetUserId\""
        for (i in queue.indices) {
            if (queue[i].payloadJson.contains(localToken)) {
                queue[i] = queue[i].copy(payloadJson = queue[i].payloadJson.replace(localToken, targetToken))
            }
        }
        sharedDelegate.adoptLocalUser(targetUserId)
    }

    override suspend fun stats(userId: String): LocalDbStats = LocalDbStats(
        accountsCount = accounts.count { it.userId == userId },
        transactionsCount = entries.count { it.userId == userId && it.source == "personal" && it.deletedAt == null },
        budgetsCount = budgets.count { it.userId == userId && it.deletedAt == null },
        goalsCount = goals.count { it.userId == userId && it.deletedAt == null },
        ledgerCount = entries.count { it.userId == userId && it.source == "ledger" && it.deletedAt == null },
        contactsCount = contacts.count { it.userId == userId },
        billsCount = bills.count { it.userId == userId },
        pendingSyncCount = queue.size,
        groupsCount = sharedDelegate.listGroups(userId).count { it.deletedAt == null },
    )

    override suspend fun markAttachmentUploaded(userId: String, attachmentId: String, objectPath: String, storageProvider: String, updatedAt: String) =
        sharedDelegate.markAttachmentUploaded(userId, attachmentId, objectPath, storageProvider, updatedAt)

    override suspend fun upsertAttachmentFromCloud(row: AttachmentRow) = sharedDelegate.upsertAttachmentFromCloud(row)
    override suspend fun listLocalAttachmentStates(): List<LocalAttachmentStateRow> = sharedDelegate.listLocalAttachmentStates()
    override suspend fun upsertLocalAttachmentState(row: LocalAttachmentStateRow) = sharedDelegate.upsertLocalAttachmentState(row)

    override suspend fun listLedgerPrivateMeta(userId: String): List<LedgerPrivateMetaRow> = sharedDelegate.listLedgerPrivateMeta(userId)
    override suspend fun upsertLedgerPrivateMeta(row: LedgerPrivateMetaRow) = sharedDelegate.upsertLedgerPrivateMeta(row)
    override suspend fun upsertLedgerPrivateMetaFromCloud(row: LedgerPrivateMetaRow) = sharedDelegate.upsertLedgerPrivateMetaFromCloud(row)
    override suspend fun listLedgerEntriesForViewer(userId: String): List<TransactionRow> = sharedDelegate.listLedgerEntriesForViewer(userId)
    override suspend fun createPairedWalletLedgerEntry(
        ledgerRow: LedgerEntryInsert,
        walletTx: TransactionInsert?,
        privateNotes: String?,
        reminderAt: String?,
    ): Pair<TransactionRow, TransactionRow?> = sharedDelegate.createPairedWalletLedgerEntry(ledgerRow, walletTx, privateNotes, reminderAt)

    override suspend fun updatePairedWalletLedgerEntry(
        userId: String,
        id: String,
        ledgerUpdate: LedgerEntryUpdate,
        walletTxUpdate: TransactionUpdate?,
        walletTxInsertIfNew: TransactionInsert?,
        unlinkWallet: Boolean,
        privateNotes: String?,
        reminderAt: String?,
    ): TransactionRow = sharedDelegate.updatePairedWalletLedgerEntry(
        userId, id, ledgerUpdate, walletTxUpdate, walletTxInsertIfNew, unlinkWallet, privateNotes, reminderAt,
    )

    override suspend fun softDeletePairedLedgerEntries(
        userId: String,
        ids: List<String>,
        deletedAt: String,
        updatedAt: String,
        includePairedWallet: Boolean,
    ): Int = sharedDelegate.softDeletePairedLedgerEntries(userId, ids, deletedAt, updatedAt, includePairedWallet)

    override suspend fun restorePairedLedgerEntries(userId: String, ids: List<String>, includePairedWallet: Boolean) =
        sharedDelegate.restorePairedLedgerEntries(userId, ids, includePairedWallet)

    override suspend fun listCorrectionProposals(userId: String): List<LedgerCorrectionProposalRow> =
        sharedDelegate.listCorrectionProposals(userId)

    override suspend fun submitCorrectionProposal(proposal: LedgerCorrectionProposalRow): LedgerCorrectionProposalRow =
        sharedDelegate.submitCorrectionProposal(proposal)

    override suspend fun respondCorrectionProposal(userId: String, proposalId: String, accept: Boolean, reviewedAt: String): LedgerCorrectionProposalRow =
        sharedDelegate.respondCorrectionProposal(userId, proposalId, accept, reviewedAt)

    override suspend fun setLedgerDisputeStatus(userId: String, entryId: String, status: String, reason: String?, updatedAt: String): TransactionRow =
        sharedDelegate.setLedgerDisputeStatus(userId, entryId, status, reason, updatedAt)

    override suspend fun listContactLinks(userId: String): List<ContactLinkRow> = sharedDelegate.listContactLinks(userId)
    override suspend fun listContactLinkMaps(userId: String): List<ContactLinkLocalMapRow> = sharedDelegate.listContactLinkMaps(userId)
    override suspend fun listContactInvitations(userId: String): List<ContactInvitationRow> = sharedDelegate.listContactInvitations(userId)
    override suspend fun findPendingContactInvitationByCode(inviteCode: String): ContactInvitationRow? =
        sharedDelegate.findPendingContactInvitationByCode(inviteCode)
    override suspend fun listSharingConsents(contactLinkId: String): List<LedgerSharingConsentRow> = sharedDelegate.listSharingConsents(contactLinkId)

    override suspend fun createContactLinkAndInvite(link: ContactLinkRow, localMap: ContactLinkLocalMapRow, invitation: ContactInvitationRow) =
        sharedDelegate.createContactLinkAndInvite(link, localMap, invitation)

    override suspend fun acceptContactLink(linkId: String, acceptorUserId: String, localContactId: String, consent: LedgerSharingConsentRow, acceptedAt: String, inviteCode: String?) =
        sharedDelegate.acceptContactLink(linkId, acceptorUserId, localContactId, consent, acceptedAt, inviteCode)

    override suspend fun updateContactLinkStatus(linkId: String, status: String, localContactId: String?, ownerUserId: String?, updatedAt: String) =
        sharedDelegate.updateContactLinkStatus(linkId, status, localContactId, ownerUserId, updatedAt)

    override suspend fun recordSharingConsent(consent: LedgerSharingConsentRow, entryIdsToShare: List<String>, peerUserId: String, localUserIsCreditorIds: Set<String>) =
        sharedDelegate.recordSharingConsent(consent, entryIdsToShare, peerUserId, localUserIsCreditorIds)

    override suspend fun listGroups(userId: String): List<GroupRow> = sharedDelegate.listGroups(userId)
    override suspend fun upsertGroup(row: GroupRow, initialAdmin: GroupMemberRow?) = sharedDelegate.upsertGroup(row, initialAdmin)
    override suspend fun listGroupMembers(groupIds: List<String>): List<GroupMemberRow> = sharedDelegate.listGroupMembers(groupIds)
    override suspend fun upsertGroupMember(row: GroupMemberRow) = sharedDelegate.upsertGroupMember(row)
    override suspend fun listGroupMemberMaps(userId: String): List<GroupMemberLocalMapRow> = sharedDelegate.listGroupMemberMaps(userId)
    override suspend fun upsertGroupMemberMap(row: GroupMemberLocalMapRow) = sharedDelegate.upsertGroupMemberMap(row)
    override suspend fun listGroupInvitations(groupId: String): List<GroupMemberInvitationRow> = sharedDelegate.listGroupInvitations(groupId)
    override suspend fun insertGroupInvitation(row: GroupMemberInvitationRow) = sharedDelegate.insertGroupInvitation(row)
    override suspend fun claimGroupPlaceholder(groupId: String, groupMemberId: String, claimUserId: String, displayName: String, tokenHash: String?, nowIso: String): GroupMemberRow =
        sharedDelegate.claimGroupPlaceholder(groupId, groupMemberId, claimUserId, displayName, tokenHash, nowIso)

    override suspend fun listSplitExpenses(groupIds: List<String>): List<SplitExpenseRow> = sharedDelegate.listSplitExpenses(groupIds)
    override suspend fun listSplitShares(groupIds: List<String>): List<SplitShareRow> = sharedDelegate.listSplitShares(groupIds)
    override suspend fun saveSplitExpenseWithShares(expense: SplitExpenseRow, shares: List<SplitShareRow>, isUpdate: Boolean) =
        sharedDelegate.saveSplitExpenseWithShares(expense, shares, isUpdate)

    override suspend fun softDeleteSplitExpense(userId: String, expenseId: String, deletedAt: String) =
        sharedDelegate.softDeleteSplitExpense(userId, expenseId, deletedAt)

    override suspend fun restoreSplitExpense(userId: String, expenseId: String) =
        sharedDelegate.restoreSplitExpense(userId, expenseId)

    override suspend fun listSettlements(groupIds: List<String>): List<SettlementRow> = sharedDelegate.listSettlements(groupIds)
    override suspend fun insertSettlement(row: SettlementRow): SettlementRow = sharedDelegate.insertSettlement(row)
    override suspend fun softDeleteSettlement(id: String, deletedAt: String) = sharedDelegate.softDeleteSettlement(id, deletedAt)
    override suspend fun restoreSettlement(userId: String, id: String) = sharedDelegate.restoreSettlement(userId, id)
    override suspend fun upsertGroupBundleFromCloud(
        groups: List<GroupRow>,
        members: List<GroupMemberRow>,
        expenses: List<SplitExpenseRow>,
        shares: List<SplitShareRow>,
        settlements: List<SettlementRow>,
    ) = sharedDelegate.upsertGroupBundleFromCloud(groups, members, expenses, shares, settlements)

    override suspend fun listSettlementBatches(userId: String): List<SettlementBatchRow> = sharedDelegate.listSettlementBatches(userId)
    override suspend fun listPaymentLegs(batchIds: List<String>): List<PaymentLegRow> = sharedDelegate.listPaymentLegs(batchIds)
    override suspend fun listPaymentLegPrivateMeta(userId: String): List<PaymentLegPrivateMetaRow> = sharedDelegate.listPaymentLegPrivateMeta(userId)
    override suspend fun listSettlementAllocations(legIds: List<String>): List<SettlementAllocationRow> = sharedDelegate.listSettlementAllocations(legIds)
    override suspend fun applyCrossSettlementBatch(
        batch: SettlementBatchRow,
        legs: List<PaymentLegRow>,
        legPrivateMetas: List<PaymentLegPrivateMetaRow>,
        allocations: List<SettlementAllocationRow>,
        createdLedgerEntries: List<LedgerEntryInsert>,
        createdGroupSettlements: List<SettlementRow>,
        createdWalletEntries: List<TransactionInsert>,
    ): SettlementBatchRow = sharedDelegate.applyCrossSettlementBatch(
        batch, legs, legPrivateMetas, allocations, createdLedgerEntries, createdGroupSettlements, createdWalletEntries,
    )

    override suspend fun revertCrossSettlementBatch(userId: String, batchId: String, nowIso: String) =
        sharedDelegate.revertCrossSettlementBatch(userId, batchId, nowIso)

    override suspend fun listSharedComments(entityType: String, entityId: String): List<SharedCommentRow> =
        sharedDelegate.listSharedComments(entityType, entityId)

    override suspend fun insertSharedComment(row: SharedCommentRow): SharedCommentRow =
        sharedDelegate.insertSharedComment(row)

    override suspend fun upsertNotification(row: NotificationRow) = sharedDelegate.upsertNotification(row)

    override suspend fun insertGroupActivity(userId: String, groupId: String?, kind: String, summary: String, entityType: String?, entityId: String?) {
        activities += userId to ActivityRow(newId(), kind, summary, nowIso(), groupId, entityType, entityId)
    }

    override suspend fun upsertContactLinkFromCloud(row: ContactLinkRow) = sharedDelegate.upsertContactLinkFromCloud(row)
    override suspend fun upsertContactLinkMapFromCloud(row: ContactLinkLocalMapRow) = sharedDelegate.upsertContactLinkMapFromCloud(row)
    override suspend fun upsertContactInvitationFromCloud(row: ContactInvitationRow) = sharedDelegate.upsertContactInvitationFromCloud(row)
    override suspend fun upsertSharingConsentFromCloud(row: LedgerSharingConsentRow) = sharedDelegate.upsertSharingConsentFromCloud(row)
    override suspend fun upsertCorrectionProposalFromCloud(row: LedgerCorrectionProposalRow) = sharedDelegate.upsertCorrectionProposalFromCloud(row)
    override suspend fun upsertGroupMemberMapFromCloud(row: GroupMemberLocalMapRow) = sharedDelegate.upsertGroupMemberMapFromCloud(row)
    override suspend fun upsertGroupInvitationFromCloud(row: GroupMemberInvitationRow) = sharedDelegate.upsertGroupInvitationFromCloud(row)
    override suspend fun upsertSharedCommentFromCloud(row: SharedCommentRow) = sharedDelegate.upsertSharedCommentFromCloud(row)
}
