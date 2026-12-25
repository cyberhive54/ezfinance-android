package com.ezfinance.app.data.model

import com.ezfinance.app.domain.LedgerEntry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class TransactionRow(
    val id: String,
    @SerialName("user_id") val userId: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val direction: String,
    val source: String,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("contact_id") val contactId: String? = null,
    @SerialName("transfer_pair_id") val transferPairId: String? = null,
    val currency: String,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double = 1.0,
    val date: String,
    val description: String = "",
    val notes: String? = null,
    val frequency: String = "one_time",
    @SerialName("deleted_at") val deletedAt: String? = null,
    // Canonical transfer marker is metadata.transfer; transfer_pair_id remains a second source.
    val metadata: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("amount_minor") val amountMinor: Long? = null,
    @SerialName("creditor_user_id") val creditorUserId: String? = null,
    @SerialName("debtor_user_id") val debtorUserId: String? = null,
    @SerialName("contact_link_id") val contactLinkId: String? = null,
    @SerialName("sharing_scope") val sharingScope: String = "local",
    @SerialName("dispute_status") val disputeStatus: String = "none",
    @SerialName("dispute_reason") val disputeReason: String? = null,
    val version: Int = 1,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("interest_config_json") val interestConfigJson: String? = null,
    @SerialName("settlement_batch_id") val settlementBatchId: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

fun TransactionRow.toLedgerEntry() = LedgerEntry(
    id = id,
    userId = userId,
    amount = amount,
    direction = direction,
    source = source,
    accountId = accountId,
    contactId = contactId,
    categoryId = categoryId,
    transferPairId = transferPairId,
    currency = currency,
    fxRateToUsd = fxRateToUsd,
    date = date,
    deletedAt = deletedAt,
)

@Serializable
data class TransactionInsert(
    @SerialName("user_id") val userId: String,
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val direction: String,
    val source: String = "personal",
    @SerialName("account_id") val accountId: String,
    @SerialName("category_id") val categoryId: String? = null,
    val currency: String,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double,
    val date: String,
    val description: String,
    val notes: String? = null,
    val frequency: String = "one_time",
    @SerialName("transfer_pair_id") val transferPairId: String? = null,
    val metadata: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class TransferPairUpdate(
    @SerialName("transfer_pair_id") val transferPairId: String,
)

@Serializable
data class TransactionUpdate(
    @Serializable(with = MoneySerializer::class) val amount: Double,
    val direction: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("category_id") val categoryId: String? = null,
    val currency: String,
    @SerialName("fx_rate_to_usd") @Serializable(with = MoneySerializer::class) val fxRateToUsd: Double,
    val date: String,
    val description: String,
    val notes: String? = null,
)

@Serializable
data class DeletedAtUpdate(
    @SerialName("deleted_at") val deletedAt: String?,
)

@Serializable
data class CategoryRow(
    val id: String,
    val name: String,
    @SerialName("is_active") val isActive: Boolean = true,
    @SerialName("user_id") val userId: String = "",
    @SerialName("group_id") val groupId: String? = null,
    val kind: String = "expense",
    val color: String? = null,
    val icon: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class ExchangeRateRow(
    @SerialName("from_currency") val fromCurrency: String,
    @SerialName("to_currency") val toCurrency: String,
    @Serializable(with = MoneySerializer::class) val rate: Double,
    @SerialName("as_of") val asOf: String,
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    val source: String = "manual",
)

@Serializable
data class AttachmentRefRow(@SerialName("entity_id") val entityId: String? = null)
