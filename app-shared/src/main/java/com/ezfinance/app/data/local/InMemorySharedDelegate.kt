package com.ezfinance.app.data.local

import com.ezfinance.app.data.model.AttachmentRow
import com.ezfinance.app.data.model.ContactInvitationRow
import com.ezfinance.app.data.model.ContactLinkLocalMapRow
import com.ezfinance.app.data.model.ContactLinkRow
import com.ezfinance.app.data.model.ContactRow
import com.ezfinance.app.data.model.GroupMemberInvitationRow
import com.ezfinance.app.data.model.GroupMemberLocalMapRow
import com.ezfinance.app.data.model.GroupMemberRow
import com.ezfinance.app.data.model.GroupRow
import com.ezfinance.app.data.model.LedgerCorrectionProposalRow
import com.ezfinance.app.data.model.LedgerEntryInsert
import com.ezfinance.app.data.model.LedgerEntryUpdate
import com.ezfinance.app.data.model.LedgerPrivateMetaRow
import com.ezfinance.app.data.model.LedgerSharingConsentRow
import com.ezfinance.app.data.model.LocalAttachmentStateRow
import com.ezfinance.app.data.model.NotificationRow
import com.ezfinance.app.data.model.PaymentLegPrivateMetaRow
import com.ezfinance.app.data.model.PaymentLegRow
import com.ezfinance.app.data.model.SettlementAllocationRow
import com.ezfinance.app.data.model.SettlementBatchRow
import com.ezfinance.app.data.model.SettlementRow
import com.ezfinance.app.data.model.SharedCommentRow
import com.ezfinance.app.data.model.SplitExpenseRow
import com.ezfinance.app.data.model.SplitShareRow
import com.ezfinance.app.data.model.TransactionInsert
import com.ezfinance.app.data.model.TransactionRow
import com.ezfinance.app.data.model.TransactionUpdate
import com.ezfinance.app.domain.CurrencySpec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID

/**
 * Pure JVM in-memory delegate backing v4 Shared Hub, P2P Ledger, Contact Links,
 * Offline-first Groups, 3-Tier Cross-Settlements, and Local Attachment State.
 */
internal class InMemorySharedDelegate(
    private val entries: MutableList<TransactionRow>,
    private val contacts: MutableList<ContactRow>,
    private val attachments: MutableList<AttachmentRow>,
    private val notifications: MutableList<NotificationRow>,
    private val enqueueFn: (table: String, recordId: String, op: String, payloadJson: String, opKind: String, idempotencyKey: String?) -> Unit,
    private val insertActivityFn: (userId: String, groupId: String?, kind: String, summary: String, entityType: String?, entityId: String?) -> Unit,
) {
    val privateMetas = mutableListOf<LedgerPrivateMetaRow>()
    val contactLinks = mutableListOf<ContactLinkRow>()
    val contactLinkMaps = mutableListOf<ContactLinkLocalMapRow>()
    val contactInvitations = mutableListOf<ContactInvitationRow>()
    val sharingConsents = mutableListOf<LedgerSharingConsentRow>()
    val correctionProposals = mutableListOf<LedgerCorrectionProposalRow>()

    val groups = mutableListOf<GroupRow>()
    val groupMembers = mutableListOf<GroupMemberRow>()
    val groupMemberMaps = mutableListOf<GroupMemberLocalMapRow>()
    val groupInvitations = mutableListOf<GroupMemberInvitationRow>()
    val splitExpenses = mutableListOf<SplitExpenseRow>()
    val splitShares = mutableListOf<SplitShareRow>()
    val settlements = mutableListOf<SettlementRow>()

    val settlementBatches = mutableListOf<SettlementBatchRow>()
    val paymentLegs = mutableListOf<PaymentLegRow>()
    val paymentLegPrivateMetas = mutableListOf<PaymentLegPrivateMetaRow>()
    val settlementAllocations = mutableListOf<SettlementAllocationRow>()

    val sharedComments = mutableListOf<SharedCommentRow>()
    val attachmentStates = mutableListOf<LocalAttachmentStateRow>()

    private fun newId(): String = UUID.randomUUID().toString()
    private fun nowIso(): String = Instant.now().toString()

    fun markAttachmentUploaded(userId: String, attachmentId: String, objectPath: String, storageProvider: String, updatedAt: String) {
        val idx = attachments.indexOfFirst { it.id == attachmentId && it.userId == userId }
        if (idx >= 0) {
            attachments[idx] = attachments[idx].copy(objectPath = objectPath, storageProvider = storageProvider)
            enqueueFn("attachments", attachmentId, "upsert", localSyncJson.encodeToString(attachments[idx]), "state_snapshot", null)
        }
        val sIdx = attachmentStates.indexOfFirst { it.attachmentId == attachmentId }
        if (sIdx >= 0) {
            attachmentStates[sIdx] = attachmentStates[sIdx].copy(
                uploadStatus = "uploaded",
                lastUploadError = null,
                updatedAt = updatedAt,
            )
        }
    }

    fun upsertAttachmentFromCloud(row: AttachmentRow) {
        attachments.removeAll { it.id == row.id }
        attachments += row
    }

    fun listLocalAttachmentStates(): List<LocalAttachmentStateRow> = attachmentStates.toList()

    fun upsertLocalAttachmentState(row: LocalAttachmentStateRow) {
        attachmentStates.removeAll { it.attachmentId == row.attachmentId }
        attachmentStates += row
    }

    fun listLedgerPrivateMeta(userId: String): List<LedgerPrivateMetaRow> =
        privateMetas.filter { it.userId == userId }

    fun upsertLedgerPrivateMeta(row: LedgerPrivateMetaRow) {
        privateMetas.removeAll { it.ledgerEntryId == row.ledgerEntryId && it.userId == row.userId }
        privateMetas += row
        enqueueFn("ledger_private_meta", row.ledgerEntryId, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
    }

    fun upsertLedgerPrivateMetaFromCloud(row: LedgerPrivateMetaRow) {
        privateMetas.removeAll { it.ledgerEntryId == row.ledgerEntryId && it.userId == row.userId }
        privateMetas += row
    }

    fun listLedgerEntriesForViewer(userId: String): List<TransactionRow> {
        val metaByEntry = privateMetas.filter { it.userId == userId }.associateBy { it.ledgerEntryId }
        return entries.filter {
            it.source == "ledger" && (
                it.userId == userId ||
                    (it.sharingScope == "shared" && (it.creditorUserId == userId || it.debtorUserId == userId))
                )
        }.map { row ->
            val meta = metaByEntry[row.id]
            if (meta != null) {
                row.copy(
                    contactId = meta.localContactId ?: row.contactId,
                    accountId = meta.accountId ?: row.accountId,
                    transferPairId = meta.transferPairId ?: row.transferPairId,
                    categoryId = meta.categoryId ?: row.categoryId,
                )
            } else {
                row
            }
        }.sortedByDescending { it.date }
    }

    fun createPairedWalletLedgerEntry(
        ledgerRow: LedgerEntryInsert,
        walletTx: TransactionInsert?,
        privateNotes: String?,
        reminderAt: String?,
    ): Pair<TransactionRow, TransactionRow?> {
        val now = nowIso()
        val ledgerId = newId()
        var createdWallet: TransactionRow? = null
        if (walletTx != null) {
            val walletId = newId()
            val walletMinor = CurrencySpec.toMinorUnits(walletTx.amount, walletTx.currency)
            createdWallet = TransactionRow(
                id = walletId,
                userId = walletTx.userId,
                amount = walletTx.amount,
                amountMinor = walletMinor,
                direction = walletTx.direction,
                source = walletTx.source,
                accountId = walletTx.accountId,
                categoryId = walletTx.categoryId,
                transferPairId = ledgerId,
                currency = walletTx.currency,
                fxRateToUsd = walletTx.fxRateToUsd,
                date = walletTx.date,
                description = walletTx.description,
                notes = walletTx.notes,
                frequency = walletTx.frequency,
                metadata = walletTx.metadata,
                createdAt = now,
                updatedAt = now,
            )
            entries += createdWallet
            enqueueFn("ledger_entries", createdWallet.id, "upsert", localSyncJson.encodeToString(createdWallet), "state_snapshot", null)
        }
        val ledgerMinor = ledgerRow.amountMinor ?: CurrencySpec.toMinorUnits(ledgerRow.amount, ledgerRow.currency)
        val createdLedger = TransactionRow(
            id = ledgerId,
            userId = ledgerRow.userId,
            amount = ledgerRow.amount,
            amountMinor = ledgerMinor,
            direction = ledgerRow.direction,
            source = ledgerRow.source,
            accountId = ledgerRow.accountId,
            categoryId = ledgerRow.categoryId,
            contactId = ledgerRow.contactId,
            transferPairId = createdWallet?.id,
            currency = ledgerRow.currency,
            fxRateToUsd = ledgerRow.fxRateToUsd,
            date = ledgerRow.date,
            description = ledgerRow.description,
            notes = ledgerRow.notes,
            frequency = ledgerRow.frequency,
            metadata = ledgerRow.metadata,
            createdAt = now,
            creditorUserId = ledgerRow.creditorUserId,
            debtorUserId = ledgerRow.debtorUserId,
            contactLinkId = ledgerRow.contactLinkId,
            sharingScope = ledgerRow.sharingScope,
            dueDate = ledgerRow.dueDate,
            interestConfigJson = ledgerRow.interestConfigJson,
            settlementBatchId = ledgerRow.settlementBatchId,
            updatedAt = now,
        )
        entries += createdLedger
        enqueueFn("ledger_entries", createdLedger.id, "upsert", localSyncJson.encodeToString(createdLedger), "state_snapshot", null)
        upsertLedgerPrivateMeta(
            LedgerPrivateMetaRow(
                ledgerEntryId = createdLedger.id,
                userId = ledgerRow.userId,
                localContactId = ledgerRow.contactId,
                accountId = ledgerRow.accountId,
                transferPairId = createdWallet?.id,
                categoryId = ledgerRow.categoryId,
                privateNotes = privateNotes,
                reminderAt = reminderAt,
                updatedAt = now,
            ),
        )
        return createdLedger to createdWallet
    }

    fun updatePairedWalletLedgerEntry(
        userId: String,
        id: String,
        ledgerUpdate: LedgerEntryUpdate,
        walletTxUpdate: TransactionUpdate?,
        walletTxInsertIfNew: TransactionInsert?,
        unlinkWallet: Boolean,
        privateNotes: String?,
        reminderAt: String?,
    ): TransactionRow {
        val now = nowIso()
        val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
        require(idx >= 0) { "Ledger entry not found" }
        val existing = entries[idx]
        var pairedWalletId = existing.transferPairId
        if (unlinkWallet && pairedWalletId != null) {
            val wIdx = entries.indexOfFirst { it.id == pairedWalletId && it.userId == userId }
            if (wIdx >= 0) {
                val delWallet = entries[wIdx].copy(deletedAt = now, updatedAt = now)
                entries[wIdx] = delWallet
                enqueueFn("ledger_entries", delWallet.id, "upsert", localSyncJson.encodeToString(delWallet), "state_snapshot", null)
            }
            pairedWalletId = null
        } else if (walletTxUpdate != null && pairedWalletId != null) {
            val wIdx = entries.indexOfFirst { it.id == pairedWalletId && it.userId == userId }
            if (wIdx >= 0) {
                val upW = entries[wIdx].copy(
                    amount = walletTxUpdate.amount,
                    amountMinor = CurrencySpec.toMinorUnits(walletTxUpdate.amount, walletTxUpdate.currency),
                    direction = walletTxUpdate.direction,
                    accountId = walletTxUpdate.accountId,
                    categoryId = walletTxUpdate.categoryId,
                    currency = walletTxUpdate.currency,
                    fxRateToUsd = walletTxUpdate.fxRateToUsd,
                    date = walletTxUpdate.date,
                    description = walletTxUpdate.description,
                    notes = walletTxUpdate.notes,
                    deletedAt = null,
                    updatedAt = now,
                )
                entries[wIdx] = upW
                enqueueFn("ledger_entries", upW.id, "upsert", localSyncJson.encodeToString(upW), "state_snapshot", null)
            }
        } else if (walletTxInsertIfNew != null && pairedWalletId == null) {
            val wId = newId()
            val newW = TransactionRow(
                id = wId,
                userId = walletTxInsertIfNew.userId,
                amount = walletTxInsertIfNew.amount,
                amountMinor = CurrencySpec.toMinorUnits(walletTxInsertIfNew.amount, walletTxInsertIfNew.currency),
                direction = walletTxInsertIfNew.direction,
                source = walletTxInsertIfNew.source,
                accountId = walletTxInsertIfNew.accountId,
                categoryId = walletTxInsertIfNew.categoryId,
                transferPairId = id,
                currency = walletTxInsertIfNew.currency,
                fxRateToUsd = walletTxInsertIfNew.fxRateToUsd,
                date = walletTxInsertIfNew.date,
                description = walletTxInsertIfNew.description,
                notes = walletTxInsertIfNew.notes,
                frequency = walletTxInsertIfNew.frequency,
                metadata = walletTxInsertIfNew.metadata,
                createdAt = now,
                updatedAt = now,
            )
            entries += newW
            enqueueFn("ledger_entries", newW.id, "upsert", localSyncJson.encodeToString(newW), "state_snapshot", null)
            pairedWalletId = wId
        }

        val updated = existing.copy(
            contactId = ledgerUpdate.contactId,
            direction = ledgerUpdate.direction,
            amount = ledgerUpdate.amount,
            amountMinor = ledgerUpdate.amountMinor ?: CurrencySpec.toMinorUnits(ledgerUpdate.amount, ledgerUpdate.currency),
            currency = ledgerUpdate.currency,
            fxRateToUsd = ledgerUpdate.fxRateToUsd,
            date = ledgerUpdate.date,
            description = ledgerUpdate.description,
            notes = ledgerUpdate.notes,
            accountId = if (unlinkWallet) null else ledgerUpdate.accountId,
            categoryId = ledgerUpdate.categoryId,
            transferPairId = pairedWalletId,
            dueDate = ledgerUpdate.dueDate,
            interestConfigJson = ledgerUpdate.interestConfigJson,
            version = existing.version + 1,
            updatedAt = ledgerUpdate.updatedAt,
        )
        entries[idx] = updated
        enqueueFn("ledger_entries", updated.id, "upsert", localSyncJson.encodeToString(updated), "state_snapshot", null)
        upsertLedgerPrivateMeta(
            LedgerPrivateMetaRow(
                ledgerEntryId = id,
                userId = userId,
                localContactId = ledgerUpdate.contactId,
                accountId = updated.accountId,
                transferPairId = pairedWalletId,
                categoryId = ledgerUpdate.categoryId,
                privateNotes = privateNotes,
                reminderAt = reminderAt,
                updatedAt = now,
            ),
        )
        return updated
    }

    fun softDeletePairedLedgerEntries(
        userId: String,
        ids: List<String>,
        deletedAt: String,
        updatedAt: String,
        includePairedWallet: Boolean,
    ): Int {
        var count = 0
        for (id in ids) {
            val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
            if (idx >= 0) {
                val cur = entries[idx]
                entries[idx] = cur.copy(deletedAt = deletedAt, updatedAt = updatedAt)
                enqueueFn("ledger_entries", cur.id, "upsert", localSyncJson.encodeToString(entries[idx]), "state_snapshot", null)
                count++
                if (includePairedWallet && cur.transferPairId != null) {
                    val wIdx = entries.indexOfFirst { it.id == cur.transferPairId && it.userId == userId }
                    if (wIdx >= 0) {
                        entries[wIdx] = entries[wIdx].copy(deletedAt = deletedAt, updatedAt = updatedAt)
                        enqueueFn("ledger_entries", entries[wIdx].id, "upsert", localSyncJson.encodeToString(entries[wIdx]), "state_snapshot", null)
                    }
                }
            }
        }
        return count
    }

    fun restorePairedLedgerEntries(userId: String, ids: List<String>, includePairedWallet: Boolean) {
        val now = nowIso()
        for (id in ids) {
            val idx = entries.indexOfFirst { it.id == id && it.userId == userId }
            if (idx >= 0) {
                val cur = entries[idx]
                entries[idx] = cur.copy(deletedAt = null, updatedAt = now)
                enqueueFn("ledger_entries", cur.id, "upsert", localSyncJson.encodeToString(entries[idx]), "state_snapshot", null)
                if (includePairedWallet && cur.transferPairId != null) {
                    val wIdx = entries.indexOfFirst { it.id == cur.transferPairId && it.userId == userId }
                    if (wIdx >= 0) {
                        entries[wIdx] = entries[wIdx].copy(deletedAt = null, updatedAt = now)
                        enqueueFn("ledger_entries", entries[wIdx].id, "upsert", localSyncJson.encodeToString(entries[wIdx]), "state_snapshot", null)
                    }
                }
            }
        }
    }

    fun listCorrectionProposals(userId: String): List<LedgerCorrectionProposalRow> {
        val visibleIds = listLedgerEntriesForViewer(userId).map { it.id }.toSet()
        return correctionProposals.filter { it.ledgerEntryId in visibleIds }.sortedByDescending { it.createdAt }
    }

    fun submitCorrectionProposal(proposal: LedgerCorrectionProposalRow): LedgerCorrectionProposalRow {
        correctionProposals.removeAll { it.id == proposal.id }
        correctionProposals += proposal
        val idx = entries.indexOfFirst { it.id == proposal.ledgerEntryId }
        if (idx >= 0) {
            entries[idx] = entries[idx].copy(
                disputeStatus = "disputed",
                disputeReason = proposal.reason,
                updatedAt = nowIso(),
            )
        }
        enqueueFn("ledger_correction_proposals", proposal.id, "upsert", localSyncJson.encodeToString(proposal), "state_snapshot", null)
        val rpcPayload = buildJsonObject {
            put("p_entry_id", proposal.ledgerEntryId)
            put("p_status", "disputed")
            put("p_reason", proposal.reason)
        }.toString()
        enqueueFn(
            "rpc_set_ledger_dispute_status",
            proposal.ledgerEntryId,
            "rpc",
            rpcPayload,
            "rpc_command",
            "dispute_${proposal.ledgerEntryId}_${proposal.id}",
        )
        return proposal
    }

    fun respondCorrectionProposal(
        userId: String,
        proposalId: String,
        accept: Boolean,
        reviewedAt: String,
    ): LedgerCorrectionProposalRow {
        val pIdx = correctionProposals.indexOfFirst { it.id == proposalId }
        require(pIdx >= 0) { "Proposal not found" }
        val proposal = correctionProposals[pIdx]
        val eIdx = entries.indexOfFirst { it.id == proposal.ledgerEntryId && it.userId == userId }
        require(eIdx >= 0) { "Only the creator can accept or reject proposals" }
        val entry = entries[eIdx]
        if (accept) {
            require(entry.version == proposal.baseVersion) {
                "Entry was edited since this proposal (version mismatch: expected ${proposal.baseVersion}, got ${entry.version})"
            }
            val newCurrency = proposal.proposedCurrency ?: entry.currency
            val newMinor = proposal.proposedAmountMinor ?: entry.amountMinor ?: CurrencySpec.toMinorUnits(entry.amount, entry.currency)
            val newAmount = CurrencySpec.fromMinorUnitsDouble(newMinor, newCurrency)
            entries[eIdx] = entry.copy(
                amount = newAmount,
                amountMinor = newMinor,
                currency = newCurrency,
                date = proposal.proposedDate ?: entry.date,
                description = proposal.proposedDescription ?: entry.description,
                disputeStatus = "resolved",
                disputeReason = null,
                version = entry.version + 1,
                updatedAt = reviewedAt,
            )
        } else {
            entries[eIdx] = entry.copy(disputeStatus = "none", updatedAt = reviewedAt)
        }
        val updatedProp = proposal.copy(
            status = if (accept) "accepted" else "rejected",
            reviewedAt = reviewedAt,
        )
        correctionProposals[pIdx] = updatedProp
        val rpcPayload = buildJsonObject {
            put("p_proposal_id", proposalId)
            put("p_accept", accept)
        }.toString()
        enqueueFn(
            "rpc_respond_correction_proposal",
            proposalId,
            "rpc",
            rpcPayload,
            "rpc_command",
            "respond_prop_${proposalId}_$accept",
        )
        return updatedProp
    }

    fun setLedgerDisputeStatus(userId: String, entryId: String, status: String, reason: String?, updatedAt: String): TransactionRow {
        val idx = entries.indexOfFirst {
            it.id == entryId && (it.userId == userId || it.creditorUserId == userId || it.debtorUserId == userId)
        }
        require(idx >= 0) { "Ledger entry not found" }
        val updated = entries[idx].copy(disputeStatus = status, disputeReason = reason, updatedAt = updatedAt)
        entries[idx] = updated
        val rpcPayload = buildJsonObject {
            put("p_entry_id", entryId)
            put("p_status", status)
            if (reason != null) put("p_reason", reason) else put("p_reason", JsonPrimitive(null as String?))
        }.toString()
        enqueueFn(
            "rpc_set_ledger_dispute_status",
            entryId,
            "rpc",
            rpcPayload,
            "rpc_command",
            "dispute_${entryId}_${status}_$updatedAt",
        )
        return updated
    }

    fun listContactLinks(userId: String): List<ContactLinkRow> =
        contactLinks.filter { it.requesterUserId == userId || it.targetUserId == userId }

    fun listContactLinkMaps(userId: String): List<ContactLinkLocalMapRow> =
        contactLinkMaps.filter { it.ownerUserId == userId }

    fun listContactInvitations(userId: String): List<ContactInvitationRow> =
        contactInvitations.filter {
            it.requesterUserId == userId ||
                contactLinks.any { link -> link.id == it.contactLinkId && link.targetUserId == userId }
        }

    fun findPendingContactInvitationByCode(inviteCode: String): ContactInvitationRow? =
        contactInvitations.firstOrNull {
            it.status == "pending" && it.inviteCode.equals(inviteCode.trim(), ignoreCase = true)
        }

    fun listSharingConsents(contactLinkId: String): List<LedgerSharingConsentRow> =
        sharingConsents.filter { it.contactLinkId == contactLinkId }

    fun createContactLinkAndInvite(link: ContactLinkRow, localMap: ContactLinkLocalMapRow, invitation: ContactInvitationRow) {
        contactLinks.removeAll { it.id == link.id }
        contactLinks += link
        contactLinkMaps.removeAll { it.contactLinkId == localMap.contactLinkId && it.ownerUserId == localMap.ownerUserId }
        contactLinkMaps += localMap
        contactInvitations.removeAll { it.id == invitation.id }
        contactInvitations += invitation
        val cIdx = contacts.indexOfFirst { it.id == localMap.localContactId && it.userId == localMap.ownerUserId }
        if (cIdx >= 0) {
            contacts[cIdx] = contacts[cIdx].copy(linkStatus = "pending", updatedAt = link.updatedAt)
            enqueueFn("contacts", contacts[cIdx].id, "upsert", localSyncJson.encodeToString(contacts[cIdx]), "state_snapshot", null)
        }
        enqueueFn("contact_links", link.id, "upsert", localSyncJson.encodeToString(link), "state_snapshot", null)
        enqueueFn("contact_link_local_map", "${localMap.contactLinkId}_${localMap.ownerUserId}", "upsert", localSyncJson.encodeToString(localMap), "state_snapshot", null)
        enqueueFn("contact_invitations", invitation.id, "upsert", localSyncJson.encodeToString(invitation), "state_snapshot", null)
    }

    fun acceptContactLink(
        linkId: String,
        acceptorUserId: String,
        localContactId: String,
        consent: LedgerSharingConsentRow,
        acceptedAt: String,
        inviteCode: String? = null,
    ) {
        val lIdx = contactLinks.indexOfFirst { it.id == linkId }
        if (lIdx < 0) {
            require(!inviteCode.isNullOrBlank()) { "Invite link not found" }
            val cIdx = contacts.indexOfFirst { it.id == localContactId && it.userId == acceptorUserId }
            if (cIdx >= 0) {
                contacts[cIdx] = contacts[cIdx].copy(linkStatus = "pending", updatedAt = acceptedAt)
                enqueueFn("contacts", contacts[cIdx].id, "upsert", localSyncJson.encodeToString(contacts[cIdx]), "state_snapshot", null)
            }
            val rpcPayload = buildJsonObject {
                put("p_link_id", JsonPrimitive(null as String?))
                put("p_invite_code", inviteCode.trim())
                put("p_local_contact_id", localContactId)
                put("p_consent_id", consent.id)
                put("p_scope", consent.scope)
                put("p_selected_entry_ids", buildJsonArray { consent.selectedEntryIds.forEach { add(JsonPrimitive(it)) } })
            }.toString()
            enqueueFn("rpc_accept_contact_link", inviteCode.trim(), "rpc", rpcPayload, "rpc_command", "accept_code_${inviteCode.trim()}_$acceptorUserId")
            return
        }
        val updatedLink = contactLinks[lIdx].copy(
            targetUserId = contactLinks[lIdx].targetUserId ?: acceptorUserId,
            status = "accepted",
            acceptedAt = acceptedAt,
            updatedAt = acceptedAt,
        )
        contactLinks[lIdx] = updatedLink
        val map = ContactLinkLocalMapRow(linkId, acceptorUserId, localContactId, acceptedAt)
        contactLinkMaps.removeAll { it.contactLinkId == linkId && it.ownerUserId == acceptorUserId }
        contactLinkMaps += map
        sharingConsents += consent
        contactInvitations.forEachIndexed { idx, inv ->
            if (inv.contactLinkId == linkId && inv.status == "pending") {
                contactInvitations[idx] = inv.copy(status = "accepted")
            }
        }
        val cIdx = contacts.indexOfFirst { it.id == localContactId && it.userId == acceptorUserId }
        val peerId = if (updatedLink.requesterUserId == acceptorUserId) updatedLink.targetUserId else updatedLink.requesterUserId
        if (cIdx >= 0) {
            contacts[cIdx] = contacts[cIdx].copy(linkStatus = "accepted", linkedUserId = peerId, updatedAt = acceptedAt)
            enqueueFn("contacts", contacts[cIdx].id, "upsert", localSyncJson.encodeToString(contacts[cIdx]), "state_snapshot", null)
        }
        val rpcPayload = buildJsonObject {
            put("p_link_id", linkId)
            put("p_invite_code", JsonPrimitive(null as String?))
            put("p_local_contact_id", JsonPrimitive(null as String?))
            put("p_consent_id", consent.id)
            put("p_scope", consent.scope)
            put("p_selected_entry_ids", buildJsonArray { consent.selectedEntryIds.forEach { add(JsonPrimitive(it)) } })
        }.toString()
        enqueueFn("rpc_accept_contact_link", linkId, "rpc", rpcPayload, "rpc_command", "accept_${linkId}_$acceptorUserId")
        enqueueFn("contact_link_local_map", "${linkId}_$acceptorUserId", "upsert", localSyncJson.encodeToString(map), "state_snapshot", null)
    }

    fun updateContactLinkStatus(
        linkId: String,
        status: String,
        localContactId: String?,
        ownerUserId: String?,
        updatedAt: String,
    ) {
        val idx = contactLinks.indexOfFirst { it.id == linkId }
        if (idx >= 0) {
            contactLinks[idx] = contactLinks[idx].copy(
                status = status,
                archivedAt = if (status == "archived") updatedAt else contactLinks[idx].archivedAt,
                updatedAt = updatedAt,
            )
            enqueueFn("contact_links", linkId, "upsert", localSyncJson.encodeToString(contactLinks[idx]), "state_snapshot", null)
        }
        if (localContactId != null && ownerUserId != null) {
            val cIdx = contacts.indexOfFirst { it.id == localContactId && it.userId == ownerUserId }
            if (cIdx >= 0) {
                contacts[cIdx] = contacts[cIdx].copy(linkStatus = status, updatedAt = updatedAt)
                enqueueFn("contacts", contacts[cIdx].id, "upsert", localSyncJson.encodeToString(contacts[cIdx]), "state_snapshot", null)
            }
        }
    }

    fun recordSharingConsent(
        consent: LedgerSharingConsentRow,
        entryIdsToShare: List<String>,
        peerUserId: String,
        localUserIsCreditorIds: Set<String>,
    ) {
        sharingConsents += consent
        enqueueFn("ledger_sharing_consents", consent.id, "upsert", localSyncJson.encodeToString(consent), "state_snapshot", null)
        if (entryIdsToShare.isNotEmpty() && consent.bothConsented) {
            val now = consent.consentedAt.ifBlank { nowIso() }
            for (eid in entryIdsToShare) {
                val idx = entries.indexOfFirst { it.id == eid }
                if (idx >= 0) {
                    val cur = entries[idx]
                    val ownerIsCreditor = eid in localUserIsCreditorIds || cur.direction == "in"
                    entries[idx] = cur.copy(
                        contactLinkId = consent.contactLinkId,
                        sharingScope = "shared",
                        creditorUserId = if (ownerIsCreditor) cur.userId else peerUserId,
                        debtorUserId = if (ownerIsCreditor) peerUserId else cur.userId,
                        updatedAt = now,
                    )
                    enqueueFn("ledger_entries", cur.id, "upsert", localSyncJson.encodeToString(entries[idx]), "state_snapshot", null)
                }
            }
        }
    }

    fun listGroups(userId: String): List<GroupRow> {
        val memberGroupIds = groupMembers.filter { it.userId == userId && it.status != "removed" }.map { it.groupId }.toSet()
        return groups.filter {
            it.userId == userId || userId in it.memberUserIds || it.id in memberGroupIds
        }
    }

    fun upsertGroup(row: GroupRow, initialAdmin: GroupMemberRow?) {
        groups.removeAll { it.id == row.id }
        groups += row
        enqueueFn("groups", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
        if (initialAdmin != null) upsertGroupMember(initialAdmin)
    }

    fun listGroupMembers(groupIds: List<String>): List<GroupMemberRow> =
        if (groupIds.isEmpty()) emptyList() else groupMembers.filter { it.groupId in groupIds }

    fun upsertGroupMember(row: GroupMemberRow) {
        if (row.userId != null) {
            groupMembers.removeAll { it.groupId == row.groupId && it.userId == row.userId && it.id != row.id }
        }
        groupMembers.removeAll { it.id == row.id }
        groupMembers += row
        enqueueFn("group_members", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
    }

    fun listGroupMemberMaps(userId: String): List<GroupMemberLocalMapRow> =
        groupMemberMaps.filter { it.ownerUserId == userId }

    fun upsertGroupMemberMap(row: GroupMemberLocalMapRow) {
        groupMemberMaps.removeAll { it.groupMemberId == row.groupMemberId && it.ownerUserId == row.ownerUserId }
        groupMemberMaps += row
        enqueueFn("group_member_local_map", "${row.groupMemberId}_${row.ownerUserId}", "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
    }

    fun listGroupInvitations(groupId: String): List<GroupMemberInvitationRow> =
        groupInvitations.filter { it.groupId == groupId }

    fun insertGroupInvitation(row: GroupMemberInvitationRow) {
        groupInvitations.removeAll { it.id == row.id }
        groupInvitations += row
        enqueueFn("group_member_invitations", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
    }

    fun claimGroupPlaceholder(
        groupId: String,
        groupMemberId: String,
        claimUserId: String,
        displayName: String,
        tokenHash: String?,
        nowIso: String,
    ): GroupMemberRow {
        val mIdx = groupMembers.indexOfFirst { it.id == groupMemberId && it.groupId == groupId }
        require(mIdx >= 0) { "Group placeholder member not found" }
        val target = groupMembers[mIdx]
        require(target.status == "placeholder" && target.userId == null) { "This member slot has already been claimed" }
        require(groupMembers.none { it.groupId == groupId && it.userId == claimUserId && it.status == "active" }) {
            "You are already a member of this group"
        }
        val openInvIndices = groupInvitations.indices.filter { idx ->
            val inv = groupInvitations[idx]
            inv.groupId == groupId && inv.groupMemberId == groupMemberId && inv.consumedAt == null
        }
        if (tokenHash != null) {
            val invIdx = openInvIndices.firstOrNull { groupInvitations[it].claimTokenHash == tokenHash }
                ?: throw IllegalArgumentException("Invalid or already used claim token")
            require(groupInvitations[invIdx].expiresAt >= nowIso) { "Claim invitation has expired" }
            groupInvitations[invIdx] = groupInvitations[invIdx].copy(consumedAt = nowIso)
        } else if (openInvIndices.isNotEmpty()) {
            throw IllegalArgumentException("A claim token is required to claim this member slot")
        }
        val claimed = target.copy(userId = claimUserId, displayName = displayName.ifBlank { target.displayName }, status = "active", updatedAt = nowIso)
        groupMembers[mIdx] = claimed
        val gIdx = groups.indexOfFirst { it.id == groupId }
        if (gIdx >= 0 && claimUserId !in groups[gIdx].memberUserIds) {
            groups[gIdx] = groups[gIdx].copy(memberUserIds = groups[gIdx].memberUserIds + claimUserId, updatedAt = nowIso)
        }
        // Historical attribution remains preserved via stable group_member_id; also populate user_id where blank
        for (i in splitShares.indices) {
            val s = splitShares[i]
            if (s.groupId == groupId && s.groupMemberId == groupMemberId && s.userId == null) {
                splitShares[i] = s.copy(userId = claimUserId)
            }
        }
        val rpcPayload = buildJsonObject {
            put("p_group_id", groupId)
            put("p_group_member_id", groupMemberId)
            put("p_display_name", claimed.displayName)
            if (tokenHash != null) put("p_claim_token_hash", tokenHash) else put("p_claim_token_hash", JsonPrimitive(null as String?))
        }.toString()
        enqueueFn(
            "rpc_claim_group_member",
            groupMemberId,
            "rpc",
            rpcPayload,
            "rpc_command",
            "claim_${groupMemberId}_${claimUserId}_$nowIso",
        )
        return claimed
    }

    fun listSplitExpenses(groupIds: List<String>): List<SplitExpenseRow> =
        if (groupIds.isEmpty()) emptyList() else splitExpenses.filter { it.groupId in groupIds }

    fun listSplitShares(groupIds: List<String>): List<SplitShareRow> =
        if (groupIds.isEmpty()) emptyList() else splitShares.filter { it.groupId in groupIds }

    fun saveSplitExpenseWithShares(expense: SplitExpenseRow, shares: List<SplitShareRow>, isUpdate: Boolean) {
        splitExpenses.removeAll { it.id == expense.id }
        splitExpenses += expense
        splitShares.removeAll { it.splitExpenseId == expense.id }
        splitShares += shares
        val payload = """{"expense":${localSyncJson.encodeToString(expense)},"shares":${localSyncJson.encodeToString(shares)}}"""
        enqueueFn("rpc_save_split_expense", expense.id, "rpc", payload, "rpc_command", "${expense.id}_${expense.updatedAt}_${if (isUpdate) "upd" else "ins"}")
    }

    fun softDeleteSplitExpense(userId: String, expenseId: String, deletedAt: String) {
        val idx = splitExpenses.indexOfFirst { it.id == expenseId }
        if (idx >= 0) {
            splitExpenses[idx] = splitExpenses[idx].copy(deletedAt = deletedAt, updatedAt = deletedAt)
            enqueueFn("split_expenses", expenseId, "upsert", localSyncJson.encodeToString(splitExpenses[idx]), "state_snapshot", null)
            insertActivityFn(userId, splitExpenses[idx].groupId, "split_expense_deleted", "Deleted group expense ${splitExpenses[idx].title}", "split_expense", expenseId)
        }
    }

    fun restoreSplitExpense(userId: String, expenseId: String) {
        val idx = splitExpenses.indexOfFirst { it.id == expenseId }
        if (idx >= 0) {
            val restored = splitExpenses[idx].copy(deletedAt = null, updatedAt = java.time.Instant.now().toString())
            splitExpenses[idx] = restored
            enqueueFn("split_expenses", expenseId, "upsert", localSyncJson.encodeToString(restored), "state_snapshot", null)
            insertActivityFn(userId, restored.groupId, "split_expense_restored", "Restored group expense ${restored.title}", "split_expense", expenseId)
        }
    }

    fun listSettlements(groupIds: List<String>): List<SettlementRow> =
        if (groupIds.isEmpty()) emptyList() else settlements.filter { it.groupId in groupIds && it.deletedAt == null }

    fun insertSettlement(row: SettlementRow): SettlementRow {
        settlements.removeAll { it.id == row.id }
        settlements += row
        enqueueFn("settlements", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
        return row
    }

    fun softDeleteSettlement(id: String, deletedAt: String) {
        val idx = settlements.indexOfFirst { it.id == id }
        if (idx >= 0) {
            settlements[idx] = settlements[idx].copy(deletedAt = deletedAt)
            enqueueFn("settlements", id, "upsert", localSyncJson.encodeToString(settlements[idx]), "state_snapshot", null)
        }
    }

    fun restoreSettlement(userId: String, id: String) {
        val idx = settlements.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val restored = settlements[idx].copy(deletedAt = null)
            settlements[idx] = restored
            enqueueFn("settlements", id, "upsert", localSyncJson.encodeToString(restored), "state_snapshot", null)
            insertActivityFn(userId, restored.groupId, "settlement_restored", "Restored payment", "settlement", id)
        }
    }

    fun upsertGroupBundleFromCloud(
        gList: List<GroupRow>,
        mList: List<GroupMemberRow>,
        eList: List<SplitExpenseRow>,
        sList: List<SplitShareRow>,
        stList: List<SettlementRow>,
    ) {
        gList.forEach { g -> groups.removeAll { it.id == g.id }; groups += g }
        mList.forEach { m -> groupMembers.removeAll { it.id == m.id }; groupMembers += m }
        eList.forEach { e -> splitExpenses.removeAll { it.id == e.id }; splitExpenses += e }
        sList.forEach { s -> splitShares.removeAll { it.id == s.id }; splitShares += s }
        stList.forEach { st -> settlements.removeAll { it.id == st.id }; settlements += st }
    }

    fun listSettlementBatches(userId: String): List<SettlementBatchRow> =
        settlementBatches.filter { it.userId == userId }.sortedByDescending { it.createdAt }

    fun listPaymentLegs(batchIds: List<String>): List<PaymentLegRow> =
        if (batchIds.isEmpty()) emptyList() else paymentLegs.filter { it.batchId in batchIds }

    fun listPaymentLegPrivateMeta(userId: String): List<PaymentLegPrivateMetaRow> =
        paymentLegPrivateMetas.filter { it.ownerUserId == userId }

    fun listSettlementAllocations(legIds: List<String>): List<SettlementAllocationRow> =
        if (legIds.isEmpty()) emptyList() else settlementAllocations.filter { it.legId in legIds }

    fun applyCrossSettlementBatch(
        batch: SettlementBatchRow,
        legs: List<PaymentLegRow>,
        legPrivateMetas: List<PaymentLegPrivateMetaRow>,
        allocations: List<SettlementAllocationRow>,
        createdLedgerEntries: List<LedgerEntryInsert>,
        createdGroupSettlements: List<SettlementRow>,
        createdWalletEntries: List<TransactionInsert>,
    ): SettlementBatchRow {
        settlementBatches.firstOrNull { it.idempotencyKey == batch.idempotencyKey }?.let { return it }
        val now = nowIso()
        // Validate SUM(allocations) <= leg.targetAmountMinor per leg
        for (leg in legs) {
            val legAllocSum = allocations.filter { it.legId == leg.id }.sumOf { it.allocatedAmountMinor }
            require(legAllocSum <= leg.targetAmountMinor) {
                "Allocated amount ($legAllocSum) exceeds target settlement leg (${leg.targetAmountMinor})"
            }
        }
        settlementBatches += batch
        paymentLegs += legs
        paymentLegPrivateMetas += legPrivateMetas
        val resolvedAllocations = allocations.toMutableList()
        for (ins in createdLedgerEntries) {
            val row = TransactionRow(
                id = newId(),
                userId = ins.userId,
                amount = ins.amount,
                amountMinor = ins.amountMinor ?: CurrencySpec.toMinorUnits(ins.amount, ins.currency),
                direction = ins.direction,
                source = "ledger",
                accountId = ins.accountId,
                contactId = ins.contactId,
                currency = ins.currency,
                fxRateToUsd = ins.fxRateToUsd,
                date = ins.date,
                description = ins.description,
                notes = ins.notes,
                creditorUserId = ins.creditorUserId,
                debtorUserId = ins.debtorUserId,
                contactLinkId = ins.contactLinkId,
                sharingScope = ins.sharingScope,
                settlementBatchId = batch.id,
                createdAt = now,
                updatedAt = now,
            )
            entries += row
            val aIdx = resolvedAllocations.indexOfFirst { it.targetLedgerEntryId != null && it.createdLedgerEntryId == null }
            if (aIdx >= 0) resolvedAllocations[aIdx] = resolvedAllocations[aIdx].copy(createdLedgerEntryId = row.id)
        }
        for (gs in createdGroupSettlements) {
            settlements += gs.copy(settlementBatchId = batch.id)
        }
        for (wt in createdWalletEntries) {
            entries += TransactionRow(
                id = newId(),
                userId = wt.userId,
                amount = wt.amount,
                amountMinor = CurrencySpec.toMinorUnits(wt.amount, wt.currency),
                direction = wt.direction,
                source = wt.source,
                accountId = wt.accountId,
                categoryId = wt.categoryId,
                transferPairId = wt.transferPairId,
                currency = wt.currency,
                fxRateToUsd = wt.fxRateToUsd,
                date = wt.date,
                description = wt.description,
                notes = wt.notes,
                metadata = wt.metadata,
                settlementBatchId = batch.id,
                createdAt = now,
                updatedAt = now,
            )
        }
        settlementAllocations += resolvedAllocations
        enqueueFn(
            "rpc_apply_cross_settlement_batch",
            batch.id,
            "rpc",
            localSyncJson.encodeToString(batch),
            "rpc_command",
            batch.idempotencyKey,
        )
        return batch
    }

    fun revertCrossSettlementBatch(userId: String, batchId: String, nowIso: String) {
        val bIdx = settlementBatches.indexOfFirst { it.id == batchId && it.userId == userId }
        require(bIdx >= 0) { "Settlement batch not found" }
        settlementBatches[bIdx] = settlementBatches[bIdx].copy(status = "reverted", deletedAt = nowIso, updatedAt = nowIso)
        entries.forEachIndexed { idx, row ->
            if (row.settlementBatchId == batchId && row.userId == userId) {
                entries[idx] = row.copy(deletedAt = nowIso, updatedAt = nowIso)
                enqueueFn("ledger_entries", row.id, "upsert", localSyncJson.encodeToString(entries[idx]), "state_snapshot", null)
            }
        }
        settlements.forEachIndexed { idx, s ->
            if (s.settlementBatchId == batchId) {
                settlements[idx] = s.copy(deletedAt = nowIso)
                enqueueFn("settlements", s.id, "upsert", localSyncJson.encodeToString(settlements[idx]), "state_snapshot", null)
            }
        }
        enqueueFn("settlement_batches", batchId, "upsert", localSyncJson.encodeToString(settlementBatches[bIdx]), "rpc_command", "${batchId}_revert_$nowIso")
    }

    fun listSharedComments(entityType: String, entityId: String): List<SharedCommentRow> =
        sharedComments.filter { it.entityType == entityType && it.entityId == entityId }.sortedBy { it.createdAt }

    fun insertSharedComment(row: SharedCommentRow): SharedCommentRow {
        sharedComments += row
        enqueueFn("shared_comments", row.id, "upsert", localSyncJson.encodeToString(row), "state_snapshot", null)
        return row
    }

    fun upsertNotification(row: NotificationRow) {
        notifications.removeAll { it.id == row.id }
        notifications += row
    }

    fun upsertContactLinkFromCloud(row: ContactLinkRow) {
        contactLinks.removeAll { it.id == row.id }
        contactLinks += row
    }

    fun upsertContactLinkMapFromCloud(row: ContactLinkLocalMapRow) {
        contactLinkMaps.removeAll { it.contactLinkId == row.contactLinkId && it.ownerUserId == row.ownerUserId }
        contactLinkMaps += row
    }

    fun upsertContactInvitationFromCloud(row: ContactInvitationRow) {
        contactInvitations.removeAll { it.id == row.id }
        contactInvitations += row
    }

    fun upsertSharingConsentFromCloud(row: LedgerSharingConsentRow) {
        sharingConsents.removeAll { it.id == row.id }
        sharingConsents += row
    }

    fun upsertCorrectionProposalFromCloud(row: LedgerCorrectionProposalRow) {
        correctionProposals.removeAll { it.id == row.id }
        correctionProposals += row
    }

    fun upsertGroupMemberMapFromCloud(row: GroupMemberLocalMapRow) {
        groupMemberMaps.removeAll { it.groupMemberId == row.groupMemberId && it.ownerUserId == row.ownerUserId }
        groupMemberMaps += row
    }

    fun upsertGroupInvitationFromCloud(row: GroupMemberInvitationRow) {
        groupInvitations.removeAll { it.id == row.id }
        groupInvitations += row
    }

    fun upsertSharedCommentFromCloud(row: SharedCommentRow) {
        sharedComments.removeAll { it.id == row.id }
        sharedComments += row
    }

    fun adoptLocalUser(targetUserId: String) {
        for (i in privateMetas.indices) {
            if (privateMetas[i].userId == LOCAL_USER_ID) {
                privateMetas[i] = privateMetas[i].copy(userId = targetUserId)
                enqueueFn("ledger_private_meta", privateMetas[i].ledgerEntryId, "upsert", localSyncJson.encodeToString(privateMetas[i]), "state_snapshot", null)
            }
        }
        for (i in contactLinks.indices) {
            val l = contactLinks[i]
            val newReq = if (l.requesterUserId == LOCAL_USER_ID) targetUserId else l.requesterUserId
            val newTgt = if (l.targetUserId == LOCAL_USER_ID) targetUserId else l.targetUserId
            if (newReq != l.requesterUserId || newTgt != l.targetUserId) {
                contactLinks[i] = l.copy(requesterUserId = newReq, targetUserId = newTgt)
                enqueueFn("contact_links", contactLinks[i].id, "upsert", localSyncJson.encodeToString(contactLinks[i]), "state_snapshot", null)
            }
        }
        for (i in contactLinkMaps.indices) {
            if (contactLinkMaps[i].ownerUserId == LOCAL_USER_ID) {
                contactLinkMaps[i] = contactLinkMaps[i].copy(ownerUserId = targetUserId)
                enqueueFn("contact_link_local_map", "${contactLinkMaps[i].contactLinkId}_$targetUserId", "upsert", localSyncJson.encodeToString(contactLinkMaps[i]), "state_snapshot", null)
            }
        }
        for (i in contactInvitations.indices) {
            if (contactInvitations[i].requesterUserId == LOCAL_USER_ID) {
                contactInvitations[i] = contactInvitations[i].copy(requesterUserId = targetUserId)
                enqueueFn("contact_invitations", contactInvitations[i].id, "upsert", localSyncJson.encodeToString(contactInvitations[i]), "state_snapshot", null)
            }
        }
        for (i in sharingConsents.indices) {
            if (sharingConsents[i].consentedByUserId == LOCAL_USER_ID) {
                sharingConsents[i] = sharingConsents[i].copy(consentedByUserId = targetUserId)
                enqueueFn("ledger_sharing_consents", sharingConsents[i].id, "upsert", localSyncJson.encodeToString(sharingConsents[i]), "state_snapshot", null)
            }
        }
        for (i in correctionProposals.indices) {
            if (correctionProposals[i].proposerUserId == LOCAL_USER_ID) {
                correctionProposals[i] = correctionProposals[i].copy(proposerUserId = targetUserId)
                enqueueFn("ledger_correction_proposals", correctionProposals[i].id, "upsert", localSyncJson.encodeToString(correctionProposals[i]), "state_snapshot", null)
            }
        }
        for (i in groups.indices) {
            val g = groups[i]
            val newOwner = if (g.userId == LOCAL_USER_ID) targetUserId else g.userId
            val newMembers = g.memberUserIds.map { if (it == LOCAL_USER_ID) targetUserId else it }.distinct()
            if (newOwner != g.userId || newMembers != g.memberUserIds) {
                groups[i] = g.copy(userId = newOwner, memberUserIds = newMembers)
                enqueueFn("groups", g.id, "upsert", localSyncJson.encodeToString(groups[i]), "state_snapshot", null)
            }
        }
        for (i in groupMembers.indices) {
            val m = groupMembers[i]
            if (m.userId == LOCAL_USER_ID) {
                groupMembers[i] = m.copy(userId = targetUserId)
                enqueueFn("group_members", m.id, "upsert", localSyncJson.encodeToString(groupMembers[i]), "state_snapshot", null)
            }
        }
        for (i in groupMemberMaps.indices) {
            if (groupMemberMaps[i].ownerUserId == LOCAL_USER_ID) {
                groupMemberMaps[i] = groupMemberMaps[i].copy(ownerUserId = targetUserId)
                enqueueFn("group_member_local_map", "${groupMemberMaps[i].groupMemberId}_$targetUserId", "upsert", localSyncJson.encodeToString(groupMemberMaps[i]), "state_snapshot", null)
            }
        }
        for (i in groupInvitations.indices) {
            val inv = groupInvitations[i]
            if (inv.createdByUserId == LOCAL_USER_ID || inv.invitedUserId == LOCAL_USER_ID) {
                groupInvitations[i] = inv.copy(
                    createdByUserId = if (inv.createdByUserId == LOCAL_USER_ID) targetUserId else inv.createdByUserId,
                    invitedUserId = if (inv.invitedUserId == LOCAL_USER_ID) targetUserId else inv.invitedUserId,
                )
                enqueueFn("group_member_invitations", inv.id, "upsert", localSyncJson.encodeToString(groupInvitations[i]), "state_snapshot", null)
            }
        }
        val adoptedExpenseIds = mutableSetOf<String>()
        for (i in splitExpenses.indices) {
            if (splitExpenses[i].payerUserId == LOCAL_USER_ID) {
                splitExpenses[i] = splitExpenses[i].copy(payerUserId = targetUserId)
                adoptedExpenseIds += splitExpenses[i].id
            }
        }
        for (i in splitShares.indices) {
            if (splitShares[i].userId == LOCAL_USER_ID) {
                splitShares[i] = splitShares[i].copy(userId = targetUserId)
                adoptedExpenseIds += splitShares[i].splitExpenseId
            }
        }
        adoptedExpenseIds.forEach { eid ->
            val exp = splitExpenses.firstOrNull { it.id == eid } ?: return@forEach
            val expShares = splitShares.filter { it.splitExpenseId == eid }
            val payload = """{"expense":${localSyncJson.encodeToString(exp)},"shares":${localSyncJson.encodeToString(expShares)}}"""
            enqueueFn("rpc_save_split_expense", exp.id, "rpc", payload, "rpc_command", "${exp.id}_${exp.updatedAt}_adopt")
        }
        for (i in settlements.indices) {
            val s = settlements[i]
            val newUser = if (s.userId == LOCAL_USER_ID) targetUserId else s.userId
            val newFrom = if (s.fromUserId == LOCAL_USER_ID) targetUserId else s.fromUserId
            val newTo = if (s.toUserId == LOCAL_USER_ID) targetUserId else s.toUserId
            if (newUser != s.userId || newFrom != s.fromUserId || newTo != s.toUserId) {
                settlements[i] = s.copy(userId = newUser, fromUserId = newFrom, toUserId = newTo)
                enqueueFn("settlements", s.id, "upsert", localSyncJson.encodeToString(settlements[i]), "state_snapshot", null)
            }
        }
        for (i in settlementBatches.indices) {
            if (settlementBatches[i].userId == LOCAL_USER_ID) {
                settlementBatches[i] = settlementBatches[i].copy(userId = targetUserId)
            }
        }
        for (i in paymentLegPrivateMetas.indices) {
            if (paymentLegPrivateMetas[i].ownerUserId == LOCAL_USER_ID) {
                paymentLegPrivateMetas[i] = paymentLegPrivateMetas[i].copy(ownerUserId = targetUserId)
            }
        }
        for (i in sharedComments.indices) {
            if (sharedComments[i].authorUserId == LOCAL_USER_ID) {
                sharedComments[i] = sharedComments[i].copy(authorUserId = targetUserId)
                enqueueFn("shared_comments", sharedComments[i].id, "upsert", localSyncJson.encodeToString(sharedComments[i]), "state_snapshot", null)
            }
        }
    }
}
