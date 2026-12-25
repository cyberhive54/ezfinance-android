package com.ezfinance.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** One staged AutoCapture row (supabase/migrations/0011_capture_items.sql). */
@Serializable
data class CapturedItemRow(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("dedup_hash") val dedupHash: String,
    val source: String,
    val sender: String = "",
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("raw_body") val rawBody: String? = null,
    val parsed: JsonObject = JsonObject(emptyMap()),
    val confidence: String = "low",
    val status: String = "detected",
    @SerialName("linked_transaction_id") val linkedTransactionId: String? = null,
    @SerialName("possible_duplicate") val possibleDuplicate: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    /** Cross-source duplicate row ids merged into this item at load time (not persisted). */
    @kotlinx.serialization.Transient val mergedRowIds: List<String> = emptyList(),
)

@Serializable
data class CaptureRuleRow(
    val id: String = "",
    @SerialName("user_id") val userId: String,
    @SerialName("merchant_keyword") val merchantKeyword: String,
    val category: String? = null,
    @SerialName("account_id") val accountId: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class CapturedStatusUpdate(
    val status: String,
    @SerialName("linked_transaction_id") val linkedTransactionId: String? = null,
    @SerialName("raw_body") val rawBody: String? = null,
    /** Explicit flag so offline raw_body is preserved on approve/dismiss unless explicitly purged. */
    @kotlinx.serialization.Transient val clearRawBody: Boolean = false,
)

/** Replaces parsed fields + confidence on a still-detected item (Munim scan enhancement). */
@Serializable
data class CapturedParsedUpdate(
    val parsed: JsonObject,
    val confidence: String,
)

/** An SMS the parser could not turn into a payment - kept for later improvement, never shown as a transaction. */
@Serializable
data class UnrecognizedSmsRow(
    val id: String = "",
    @SerialName("user_id") val userId: String = "",
    val sender: String = "",
    val body: String = "",
    val reason: String? = null,
    @SerialName("received_at") val receivedAt: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

/** Chronologically latest SMS balance observation per mapped wallet for drift alerts. */
@Serializable
data class WalletBalanceCheckpointRow(
    @SerialName("wallet_id") val walletId: String,
    @SerialName("user_id") val userId: String = "",
    @SerialName("latest_sms_epoch_ms") val latestSmsEpochMs: Long,
    @SerialName("sms_balance") val smsBalance: Double,
    val currency: String = "INR",
    val sender: String = "",
    @SerialName("sms_snippet") val smsSnippet: String = "",
    @SerialName("dismissed_at") val dismissedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** Typed rule classification stored inside capture_rules.merchant_keyword. */
enum class CaptureRuleKind { ACCOUNT_MAP, CATEGORY_MAP, PERSON_MAP }

fun captureRuleKindOf(row: CaptureRuleRow): CaptureRuleKind = when {
    row.merchantKeyword.startsWith("acct:") -> CaptureRuleKind.ACCOUNT_MAP
    row.merchantKeyword.startsWith("person:") -> CaptureRuleKind.PERSON_MAP
    else -> CaptureRuleKind.CATEGORY_MAP
}

/** Parsed fields carried inside the `parsed` jsonb column. Null amount = amount-missing state. */
data class CapturedFields(
    val amount: Double? = null,
    val direction: String = "",
    val merchant: String? = null,
    val accountLast4: String? = null,
    val currency: String = "INR",
    val ref: String? = null,
    val categoryHint: String? = null,
    /** Balance stated in the source message (audit refinement: stored for corroboration). */
    val balanceAfter: Double? = null,
    /** Repository-resolved account suggestion (learned link or last-4 match); null = unresolved. */
    val suggestedAccountId: String? = null,
    /** Repository-resolved strong contact match for Ledger routing suggestions. */
    val suggestedContactId: String? = null,
    /** Capture sources merged into this item (sms_live, notification, scan…). */
    val sources: List<String> = emptyList(),
    /** OCR-extracted transaction date (yyyy-MM-dd) for scan items; null = captured date. */
    val dateStr: String? = null,
    /** Local cache paths for scan thumbnails/originals (device-local, not synced). */
    val thumbPath: String? = null,
    val originalPath: String? = null,
    /** Review-modal contract: required fields still unknown + per-field confidence 0-100. */
    val missing: List<String> = emptyList(),
    val confidences: Map<String, Int> = emptyMap(),
    /** Structured metadata (sender, packageName, smsEpochMs, channel, bankKey). */
    val rawMetadata: Map<String, String> = emptyMap(),
    /** Trust badge: verified | header_mismatch | allowed_app | scan | unknown. */
    val headerStatus: String = "verified",
    /** Top suggested booking type (expense, income, transfer, lent, borrowed, subscription, split, group). */
    val suggestedKind: String? = null,
    /** Linked entity type once approved (transaction, ledger, transfer, subscription, split, group). */
    val linkedEntityType: String? = null,
    /** Linked entity record id once approved. */
    val linkedEntityId: String? = null,
    /** Matched target type for P2P/group routing ("contact" or "group"). */
    val matchedTargetType: String? = null,
    /** Matched target id for P2P/group routing. */
    val matchedTargetId: String? = null,
    /** Suggested bank/card wallet name when user has no matching non-cash wallet yet. */
    val suggestedNewWalletName: String? = null,
    // Extended parser fields (stored in the existing parsed JSON; no schema change).
    val bankName: String? = null,
    val creditLimit: Double? = null,
    val isFromCard: Boolean = false,
    val fromAccount: String? = null,
    val toAccount: String? = null,
    val isMobileWallet: Boolean = false,
    val accountCurrency: String? = null,
    val reportedAvailableCredit: Double? = null,
    val reportedAvailableCreditCurrency: String? = null,
    val transactionType: String? = null,
    val transactionHash: String? = null,
)

fun CapturedFields.toJson(): JsonObject = buildJsonObject {
    amount?.let { put("amount", it) }
    put("direction", direction)
    merchant?.let { put("merchant", it) }
    accountLast4?.let { put("accountLast4", it) }
    put("currency", currency)
    ref?.let { put("ref", it) }
    categoryHint?.let { put("categoryHint", it) }
    dateStr?.let { put("dateStr", it) }
    thumbPath?.let { put("thumbPath", it) }
    originalPath?.let { put("originalPath", it) }
    balanceAfter?.let { put("balanceAfter", it) }
    suggestedAccountId?.let { put("suggestedAccountId", it) }
    suggestedContactId?.let { put("suggestedContactId", it) }
    put("headerStatus", headerStatus)
    suggestedKind?.let { put("suggestedKind", it) }
    linkedEntityType?.let { put("linkedEntityType", it) }
    linkedEntityId?.let { put("linkedEntityId", it) }
    matchedTargetType?.let { put("matchedTargetType", it) }
    matchedTargetId?.let { put("matchedTargetId", it) }
    suggestedNewWalletName?.let { put("suggestedNewWalletName", it) }
    bankName?.let { put("bankName", it) }
    creditLimit?.let { put("creditLimit", it) }
    if (isFromCard) put("isFromCard", true)
    fromAccount?.let { put("fromAccount", it) }
    toAccount?.let { put("toAccount", it) }
    if (isMobileWallet) put("isMobileWallet", true)
    accountCurrency?.let { put("accountCurrency", it) }
    reportedAvailableCredit?.let { put("reportedAvailableCredit", it) }
    reportedAvailableCreditCurrency?.let { put("reportedAvailableCreditCurrency", it) }
    transactionType?.let { put("transactionType", it) }
    transactionHash?.let { put("transactionHash", it) }
    if (sources.isNotEmpty()) {
        put("sources", kotlinx.serialization.json.JsonArray(sources.map { JsonPrimitive(it) }))
    }
    if (missing.isNotEmpty()) put("missing", kotlinx.serialization.json.JsonArray(missing.map { JsonPrimitive(it) }))
    if (confidences.isNotEmpty()) {
        put("confidence", buildJsonObject { confidences.forEach { (key, value) -> put(key, value) } })
    }
    if (rawMetadata.isNotEmpty()) {
        put("rawMetadata", buildJsonObject { rawMetadata.forEach { (key, value) -> put(key, value) } })
    }
}

fun fieldsFromJson(json: JsonObject): CapturedFields = CapturedFields(
    amount = (json["amount"] as? JsonPrimitive)?.doubleOrNull,
    direction = (json["direction"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
    merchant = (json["merchant"] as? JsonPrimitive)?.contentOrNull,
    accountLast4 = (json["accountLast4"] as? JsonPrimitive)?.contentOrNull,
    currency = (json["currency"] as? JsonPrimitive)?.contentOrNull ?: "INR",
    ref = (json["ref"] as? JsonPrimitive)?.contentOrNull,
    categoryHint = (json["categoryHint"] as? JsonPrimitive)?.contentOrNull,
    dateStr = (json["dateStr"] as? JsonPrimitive)?.contentOrNull,
    thumbPath = (json["thumbPath"] as? JsonPrimitive)?.contentOrNull,
    originalPath = (json["originalPath"] as? JsonPrimitive)?.contentOrNull,
    balanceAfter = (json["balanceAfter"] as? JsonPrimitive)?.doubleOrNull,
    suggestedAccountId = (json["suggestedAccountId"] as? JsonPrimitive)?.contentOrNull,
    suggestedContactId = (json["suggestedContactId"] as? JsonPrimitive)?.contentOrNull,
    sources = (json["sources"] as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        ?.filter { it.isNotBlank() }
        .orEmpty(),
    missing = (json["missing"] as? kotlinx.serialization.json.JsonArray)
        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        .orEmpty(),
    confidences = (json["confidence"] as? JsonObject)
        ?.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.intOrNull?.let { key to it } }
        ?.toMap()
        .orEmpty(),
    rawMetadata = (json["rawMetadata"] as? JsonObject)
        ?.mapNotNull { (key, value) -> (value as? JsonPrimitive)?.contentOrNull?.let { key to it } }
        ?.toMap()
        .orEmpty(),
    headerStatus = (json["headerStatus"] as? JsonPrimitive)?.contentOrNull ?: "verified",
    suggestedKind = (json["suggestedKind"] as? JsonPrimitive)?.contentOrNull,
    linkedEntityType = (json["linkedEntityType"] as? JsonPrimitive)?.contentOrNull,
    linkedEntityId = (json["linkedEntityId"] as? JsonPrimitive)?.contentOrNull,
    matchedTargetType = (json["matchedTargetType"] as? JsonPrimitive)?.contentOrNull,
    matchedTargetId = (json["matchedTargetId"] as? JsonPrimitive)?.contentOrNull,
    suggestedNewWalletName = (json["suggestedNewWalletName"] as? JsonPrimitive)?.contentOrNull,
    bankName = (json["bankName"] as? JsonPrimitive)?.contentOrNull,
    creditLimit = (json["creditLimit"] as? JsonPrimitive)?.doubleOrNull,
    isFromCard = (json["isFromCard"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
    fromAccount = (json["fromAccount"] as? JsonPrimitive)?.contentOrNull,
    toAccount = (json["toAccount"] as? JsonPrimitive)?.contentOrNull,
    isMobileWallet = (json["isMobileWallet"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false,
    accountCurrency = (json["accountCurrency"] as? JsonPrimitive)?.contentOrNull,
    reportedAvailableCredit = (json["reportedAvailableCredit"] as? JsonPrimitive)?.doubleOrNull,
    reportedAvailableCreditCurrency = (json["reportedAvailableCreditCurrency"] as? JsonPrimitive)?.contentOrNull,
    transactionType = (json["transactionType"] as? JsonPrimitive)?.contentOrNull,
    transactionHash = (json["transactionHash"] as? JsonPrimitive)?.contentOrNull,
)
