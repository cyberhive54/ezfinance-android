package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Owner-only private metadata for a shared or local Ledger entry (strict auth.uid() = user_id RLS). */
@Serializable
data class LedgerPrivateMetaRow(
    @SerialName("ledger_entry_id") val ledgerEntryId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("local_contact_id") val localContactId: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("transfer_pair_id") val transferPairId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("private_notes") val privateNotes: String? = null,
    @SerialName("reminder_at") val reminderAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Shared link record; zero local_contact_id or email addresses exposed here. */
@Serializable
data class ContactLinkRow(
    val id: String,
    @SerialName("requester_user_id") val requesterUserId: String,
    @SerialName("target_user_id") val targetUserId: String? = null,
    val status: String = "pending", // pending | accepted | declined | unlinked_settling | archived
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("accepted_at") val acceptedAt: String? = null,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Owner-private mapping linking a shared ContactLink to each participant's own Contact record. */
@Serializable
data class ContactLinkLocalMapRow(
    @SerialName("contact_link_id") val contactLinkId: String,
    @SerialName("owner_user_id") val ownerUserId: String,
    @SerialName("local_contact_id") val localContactId: String,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Owner/target-restricted invitation holding email and invite code outside public shared link rows. */
@Serializable
data class ContactInvitationRow(
    val id: String,
    @SerialName("contact_link_id") val contactLinkId: String,
    @SerialName("requester_user_id") val requesterUserId: String,
    @SerialName("invited_email") val invitedEmail: String? = null,
    @SerialName("invite_code") val inviteCode: String,
    val status: String = "pending", // pending | accepted | declined | cancelled | expired
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

/** Immutable audit log of historical sharing consent decisions. */
@Serializable
data class LedgerSharingConsentRow(
    val id: String,
    @SerialName("contact_link_id") val contactLinkId: String,
    @SerialName("consented_by_user_id") val consentedByUserId: String,
    val scope: String = "future_only", // future_only | selected_historical | all_historical
    @SerialName("selected_entry_ids") val selectedEntryIds: List<String> = emptyList(),
    @SerialName("policy_version") val policyVersion: Int = 1,
    @SerialName("both_consented") val bothConsented: Boolean = false,
    @SerialName("consented_at") val consentedAt: String = "",
)

/** Counterparty correction proposal (creator retains exclusive canonical edit rights). */
@Serializable
data class LedgerCorrectionProposalRow(
    val id: String,
    @SerialName("ledger_entry_id") val ledgerEntryId: String,
    @SerialName("proposer_user_id") val proposerUserId: String,
    @SerialName("base_version") val baseVersion: Int = 1,
    @SerialName("proposed_amount_minor") val proposedAmountMinor: Long? = null,
    @SerialName("proposed_currency") val proposedCurrency: String? = null,
    @SerialName("proposed_date") val proposedDate: String? = null,
    @SerialName("proposed_description") val proposedDescription: String? = null,
    val reason: String = "",
    val status: String = "pending", // pending | accepted | rejected
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

/** Normalized group participant row (stable group_member_id across placeholders and cloud claims). */
@Serializable
data class GroupMemberRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("display_name") val displayName: String,
    val status: String = "active", // active | placeholder | removed
    val role: String = "member", // admin | member
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Restricted invitation / single-use hashed claim token for placeholder claiming. */
@Serializable
data class GroupMemberInvitationRow(
    val id: String,
    @SerialName("group_id") val groupId: String,
    @SerialName("group_member_id") val groupMemberId: String,
    @SerialName("claim_token_hash") val claimTokenHash: String,
    @SerialName("invited_email") val invitedEmail: String? = null,
    @SerialName("invited_user_id") val invitedUserId: String? = null,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("consumed_at") val consumedAt: String? = null,
    @SerialName("created_by_user_id") val createdByUserId: String = "",
)

/** Owner-only mapping from a normalized group_member_id to this device's private Contact directory. */
@Serializable
data class GroupMemberLocalMapRow(
    @SerialName("group_member_id") val groupMemberId: String,
    @SerialName("owner_user_id") val ownerUserId: String,
    @SerialName("local_contact_id") val localContactId: String,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Append-only comment & dispute/audit thread for shared ledger entries and split expenses. */
@Serializable
data class SharedCommentRow(
    val id: String,
    @SerialName("entity_type") val entityType: String, // ledger_entry | split_expense
    @SerialName("entity_id") val entityId: String,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("author_user_id") val authorUserId: String,
    @SerialName("author_name") val authorName: String = "",
    val kind: String = "comment", // comment | dispute | resolution | proposal
    val body: String,
    @SerialName("created_at") val createdAt: String = "",
)

/** Device-only attachment state (never synced to cloud metadata). */
data class LocalAttachmentStateRow(
    val attachmentId: String,
    val localFilePath: String,
    val uploadStatus: String = "pending_upload", // pending_upload | uploading | uploaded | failed
    val retryCount: Int = 0,
    val lastUploadError: String? = null,
    val localCacheStatus: String = "cached", // missing | cached
    val updatedAt: String = "",
)

/** Tier 1 of Cross-Settlement: overall settlement user action with idempotency key. */
@Serializable
data class SettlementBatchRow(
    val id: String,
    @SerialName("idempotency_key") val idempotencyKey: String,
    @SerialName("user_id") val userId: String,
    val status: String = "applied", // applied | reverted
    val date: String,
    val notes: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Tier 2 of Cross-Settlement: single payer -> payee payment leg with complete FX fields. */
@Serializable
data class PaymentLegRow(
    val id: String,
    @SerialName("batch_id") val batchId: String,
    @SerialName("payer_ref") val payerRef: String,
    @SerialName("payee_ref") val payeeRef: String,
    @SerialName("source_amount_minor") val sourceAmountMinor: Long,
    @SerialName("source_currency") val sourceCurrency: String,
    @SerialName("target_amount_minor") val targetAmountMinor: Long,
    @SerialName("target_currency") val targetCurrency: String,
    @SerialName("fx_rate") val fxRate: String = "1",
    @SerialName("fx_direction") val fxDirection: String = "source_to_target", // source_to_target | target_to_source
    @SerialName("conversion_date") val conversionDate: String = "",
    @SerialName("fx_fee_minor") val fxFeeMinor: Long = 0L,
    @SerialName("fee_currency") val feeCurrency: String? = null,
    val method: String = "other", // cash | upi | bank_transfer | other
    @SerialName("remainder_minor") val remainderMinor: Long = 0L,
    @SerialName("remainder_policy") val remainderPolicy: String = "unallocated", // unallocated | advance_credit
)

/** Owner-only private wallet reference for a PaymentLeg (zero counterparty exposure). */
@Serializable
data class PaymentLegPrivateMetaRow(
    @SerialName("leg_id") val legId: String,
    @SerialName("owner_user_id") val ownerUserId: String,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("wallet_tx_id") val walletTxId: String? = null,
    @SerialName("private_notes") val privateNotes: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Tier 3 of Cross-Settlement: explicit FK allocation generating auditable ledger/group settlement events. */
@Serializable
data class SettlementAllocationRow(
    val id: String,
    @SerialName("leg_id") val legId: String,
    @SerialName("target_ledger_entry_id") val targetLedgerEntryId: String? = null,
    @SerialName("target_group_id") val targetGroupId: String? = null,
    @SerialName("allocated_amount_minor") val allocatedAmountMinor: Long,
    @SerialName("created_ledger_entry_id") val createdLedgerEntryId: String? = null,
    @SerialName("created_settlement_id") val createdSettlementId: String? = null,
)

// ── Shared Hub v8 Domain Models ───────────────────────────────────────────────────────────────────

enum class SharedGroupType(val key: String, val label: String, val emoji: String, val defaultDateRange: Boolean) {
    HOME("Home", "Home", "🏠", false),
    TRIP("Trip", "Trip", "🏖️", true),
    FLAT("Flat", "Flat", "🏢", false),
    EVENT("Event", "Event", "🎉", true),
    FOOD("Food", "Food", "🍕", false),
    COUPLES("Couples", "Couples", "❤️", false),
    OFFICE("Office", "Office", "💼", false),
    OTHERS("Others", "Others", "✨", false);

    companion object {
        fun fromKey(raw: String?): SharedGroupType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true) } ?: OTHERS
    }
}

enum class GroupFeatureChip(val key: String, val label: String) {
    DATE_RANGE("DATE_RANGE", "Date range"),
    BUDGET("BUDGET", "Budget"),
    RECURRING_BILLS("RECURRING_BILLS", "Recurring bills");

    companion object {
        fun fromKey(raw: String?): GroupFeatureChip? =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) }
    }
}

enum class SettleScheduleMode(val key: String, val label: String) {
    MANUAL("manual", "Manual only"),
    MONTHLY("monthly", "Monthly"),
    AT_END("at_end", "At group end date"),
    ON_DUE_DATE("on_due_date", "Remind on due date");

    companion object {
        fun fromKey(raw: String?): SettleScheduleMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class NudgeType(
    val key: String,
    val label: String,
    val isActionable: Boolean,
    val cooldownMs: Long,
    val oncePerLifetime: Boolean = false,
) {
    SETTLE_UP("settle_up", "Settle up reminder", true, 24L * 3_600_000L),
    MISSING_EXPENSE("missing_expense", "Missing expense", true, 24L * 3_600_000L),
    PAYMENT_CONFIRMATION("payment_confirmation", "Payment confirmation", true, 24L * 3_600_000L),
    APPROVAL_REQUEST("approval_request", "Approval request", true, 24L * 3_600_000L),
    EXPENSE_ADDED("expense_added", "Expense added", false, 3_600_000L),
    SETTLEMENT_RECORDED("settlement_recorded", "Settlement recorded", false, 3_600_000L),
    MEMBER_JOINED("member_joined", "Member joined", false, Long.MAX_VALUE, true),
    MEMBER_LEFT("member_left", "Member left", false, Long.MAX_VALUE, true),
    COMMENT_REPLY("comment_reply", "Comment / reply", false, 3_600_000L),
    GROUP_ENDED("group_ended", "Group ended", false, Long.MAX_VALUE, true),
    BUDGET_ALERT("budget_alert", "Budget alert", false, Long.MAX_VALUE, false),
    RECURRING_BILL_ALERT("recurring_bill_alert", "Recurring bill alert", true, 24L * 3_600_000L);

    companion object {
        fun fromKey(raw: String?): NudgeType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SETTLE_UP
    }
}

enum class SettleNudgeTone(val key: String, val label: String) {
    FRIENDLY("friendly", "Friendly"),
    NEUTRAL("neutral", "Neutral"),
    FIRM("firm", "Firm");

    companion object {
        fun fromKey(raw: String?): SettleNudgeTone =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: FRIENDLY
    }
}

/** Isolated group budget config (R7: separate from personal `budgets` table). */
@Serializable
data class GroupBudgetRow(
    val groupId: String,
    val baseCurrency: String = "INR",
    val groupCapMinor: Long? = null,
    val perPersonCapMinor: Long? = null,
    val rolloverEnabled: Boolean = false,
    val lastRolloverCarryoverMinor: Long = 0L,
    val lastRolloverPeriodKey: String? = null,
    val enabled: Boolean = true,
    val updatedAt: String = "",
)

@Serializable
data class GroupBudgetAlertRow(
    val id: String,
    val groupId: String,
    val periodKey: String,
    val scope: String, // "group" | "member"
    val targetId: String,
    val thresholdPct: Int, // 50, 70, 80, 90, 100
    val firedAtMs: Long,
)

@Serializable
data class GroupCategoryRow(
    val id: String,
    val groupId: String,
    val name: String,
    val emoji: String = "🏷️",
    val isDefault: Boolean = false,
    val createdBy: String = "",
    val createdAt: String = "",
)

@Serializable
data class RecurringBillRow(
    val id: String,
    val groupId: String,
    val title: String,
    val amountMinor: Long,
    val currency: String = "INR",
    val category: String = "Bills",
    val intervalKind: String = "monthly", // weekly | monthly | custom
    val customIntervalDays: Int = 30,
    val nextDueDate: String,
    val payerMemberId: String? = null,
    val splitMemberIds: List<String> = emptyList(),
    val active: Boolean = true,
    val lastReminderKey: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

@Serializable
data class RecurringConfirmationRow(
    val id: String,
    val billId: String,
    val groupId: String,
    val dueDate: String,
    val memberId: String,
    val confirmed: Boolean = false,
    val autoConfirmed: Boolean = false,
    val confirmedAtMs: Long? = null,
)

@Serializable
data class SharedNudgeRow(
    val id: String,
    val nudgeType: String,
    val direction: String, // "incoming" | "outgoing"
    val groupId: String? = null,
    val contactId: String? = null,
    val targetMemberId: String? = null,
    val targetName: String = "",
    val senderName: String = "",
    val entityId: String? = null,
    val entityType: String? = null,
    val tone: String = "friendly",
    val message: String,
    val status: String = "active", // active | snoozed | replied | paid | dismissed
    val cannedReply: String? = null,
    val snoozedUntilMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class SharedNotificationPrefRow(
    val scopeKey: String,
    val scopeType: String, // "group" | "friend" | "global"
    val targetId: String,
    val muted: Boolean = false,
    val digestMode: Boolean = false,
    val quietHoursEnabled: Boolean = true,
    val lastDigestSentAtMs: Long = 0L,
    val updatedAt: String = "",
)

@Serializable
data class SharedQueuedNotificationRow(
    val id: String,
    val scopeKey: String,
    val title: String,
    val body: String,
    val entityType: String? = null,
    val entityId: String? = null,
    val groupId: String? = null,
    val isActionable: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class SharedWalletSettingsRow(
    val userId: String,
    val defaultOutgoingWalletId: String? = null,
    val defaultIncomingWalletId: String? = null,
    val mirrorEnabled: Boolean = true,
    val updatedAt: String = "",
)

