package com.ezfinance.app.data.entitlement

import com.ezfinance.app.domain.tier.EntitlementStatus
import com.ezfinance.app.domain.tier.Tier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where the server-side entitlement came from. Play Billing arrives later through the same seam. */
@Serializable
enum class BillingProvider {
    @SerialName("none") NONE,
    @SerialName("manual") MANUAL,
    @SerialName("google_play") GOOGLE_PLAY,
    @SerialName("razorpay") RAZORPAY,
    @SerialName("license_key") LICENSE_KEY,
}

/**
 * Compact signed receipt payload (before signing). Times are epoch milliseconds.
 * The Worker signs the base64url of this JSON's UTF-8 bytes with ECDSA P-256.
 */
@Serializable
data class ReceiptClaims(
    val userId: String,
    val tier: Tier = Tier.FREE,
    val status: EntitlementStatus = EntitlementStatus.NONE,
    val currentPeriodEnd: Long? = null,
    val trialEnd: Long? = null,
    val trialUsed: Boolean = false,
    val attachmentLimitMb: Int = 500,
    val attachmentBytesUsed: Long = 0L,
    /** Legacy alias for localProLifetime (older receipts); never credits Cloud features. */
    val localLifetime: Boolean = false,
    /** Legacy lifetime discount field; always 0 in new receipts. */
    val cloudDiscountPct: Int = 0,
    /** Legacy timestamp alias for localProLifetimeAt. */
    val localPurchasedAt: Long? = null,
    /** Open-core split receipt fields (Phase 2). */
    val activePro: Boolean = false,
    val localProLifetime: Boolean = false,
    val localProLifetimeAt: Long? = null,
    val localProLifetimeSource: String? = null,
    val proSource: String = "none",
    val expiresAt: Long? = null,
    val issuedAt: Long = 0L,
    val keyId: String = "",
    val limitsVersion: Int = 2,
)

/**
 * Envelope returned by the Worker entitlement endpoint. [payload] is unpadded
 * base64url(UTF-8 JSON of [ReceiptClaims]); [signature] is unpadded base64url of
 * the IEEE-P1363 (raw r||s, 64-byte) ECDSA P-256 SHA-256 signature. The
 * verifier also accepts a DER-encoded signature for older tooling.
 */
@Serializable
data class SignedEntitlement(
    val keyId: String,
    val payload: String,
    val signature: String,
)

/** What the DataStore cache persists. Never a writable "isPro" boolean. */
@Serializable
data class CachedEntitlement(
    val signedReceipt: SignedEntitlement,
    val provider: BillingProvider = BillingProvider.MANUAL,
    val lastVerifiedAt: Long = 0L,
)

/** Response shape of `GET /me/entitlement` and `POST /trial/start`. */
@Serializable
data class EntitlementResponse(
    val signedReceipt: SignedEntitlement,
    val provider: BillingProvider = BillingProvider.MANUAL,
)

/**
 * Effective entitlement snapshot. `loaded=false` is the safe cold-start default
 * (effective Free) so gates never flash Pro before DataStore resolves.
 */
data class TierSnapshot(
    val tier: Tier = Tier.FREE,
    val status: EntitlementStatus = EntitlementStatus.NONE,
    val currentPeriodEnd: Long? = null,
    val trialEnd: Long? = null,
    val trialUsed: Boolean = false,
    val localLifetime: Boolean = false,
    val cloudDiscountPct: Int = 0,
    val localPurchasedAt: Long? = null,
    val provider: BillingProvider = BillingProvider.NONE,
    val attachmentLimitMb: Int = 500,
    val attachmentBytesUsed: Long = 0L,
    val lastVerifiedAt: Long? = null,
    val signedReceipt: SignedEntitlement? = null,
    val claims: ReceiptClaims? = null,
    val receiptVerified: Boolean = false,
    val loaded: Boolean = false,
) {
    companion object {
        val Loading = TierSnapshot()
        val Free = TierSnapshot(loaded = true)
    }
}
