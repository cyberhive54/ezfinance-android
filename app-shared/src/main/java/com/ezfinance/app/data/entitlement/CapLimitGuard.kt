package com.ezfinance.app.data.entitlement

import com.ezfinance.app.domain.tier.CapKind
import com.ezfinance.app.domain.tier.readOnlyIds

/** Typed repository failure so UI can open [com.ezfinance.app.ui.feature.pro.CapLimitDialog]. */
class CapLimitExceededException(
    val kind: CapKind,
    val limit: Int,
) : IllegalStateException("Free plan limit reached for ${kind.name.lowercase().replace('_', ' ')} ($limit).")

/**
 * Repository-level cap guard used by create paths in addition to the UI
 * pre-check, so a stale screen or direct call cannot exceed the Free allowance.
 * Unlimited (Pro / null limit) always passes.
 */
fun requireCapAllowed(
    kind: CapKind,
    currentCount: Int,
    gate: TierGate = EntitlementSystem,
) {
    val limit = gate.limitFor(kind) ?: return
    if (!gate.allows(kind, currentCount)) {
        throw CapLimitExceededException(kind, limit)
    }
}

/** Thrown when a lapsed/over-cap item is edited instead of archived or deleted. */
class CapReadOnlyException(
    val kind: CapKind,
    val limit: Int,
) : IllegalStateException(
    "This ${kind.name.lowercase().replace('_', ' ').trimEnd('s')} is read-only while you are over the Free plan limit. Archive or delete a newer item, or upgrade to Pro.",
)

/** Throws [CapReadOnlyException] if [id] is among the newest excess ids. */
fun requireEditableCapItem(
    kind: CapKind,
    id: String,
    idsOldestFirst: List<String>,
    gate: TierGate = EntitlementSystem,
) {
    val limit = gate.limitFor(kind) ?: return
    if (id in capReadOnlyIds(kind, idsOldestFirst, gate)) {
        throw CapReadOnlyException(kind, limit)
    }
}

/** Newest excess ids are read-only; oldest [limit] stay editable. */
fun capReadOnlyIds(
    kind: CapKind,
    idsOldestFirst: List<String>,
    gate: TierGate = EntitlementSystem,
): Set<String> = readOnlyIds(idsOldestFirst, gate.limitFor(kind))
