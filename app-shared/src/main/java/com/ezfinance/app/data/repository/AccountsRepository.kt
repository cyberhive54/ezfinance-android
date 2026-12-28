package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.AccountInsert
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.LedgerEntryRow
import com.ezfinance.app.domain.BalanceEngine

data class Account(
    val id: String,
    val name: String,
    val type: String,
    val currency: String,
    val openingBalance: Double,
    val balance: Double,
    val institution: String?,
    val isActive: Boolean,
    /** Last-4 digits saved in notes ("Card ··4821" convention) for capture matching. */
    val last4: String? = null,
    /** Raw notes (added for Munim edit_account merges; null when unset). */
    val notes: String? = null,
    val isDefaultCash: Boolean = false,
    /** When false, the wallet balance is hidden from the hub total balance hero. */
    val includeInBalance: Boolean = true,
)

data class AccountsSnapshot(
    val accounts: List<Account>,
    val totalByCurrency: Map<String, Double>,
)

/** Seam for JVM tests; the real source is RLS-scoped through the signed-in user. */
interface AccountsDataSource {
    suspend fun listAccounts(userId: String): List<AccountRow>
    suspend fun ensureDefaultCashWallet(userId: String, defaultCurrency: String): AccountRow? = null
    suspend fun listPersonalEntries(userId: String): List<LedgerEntryRow>
    suspend fun listPersonalTransactions(userId: String): List<com.ezfinance.app.data.model.TransactionRow> = emptyList()
    suspend fun createAccount(row: AccountInsert): AccountRow
    suspend fun updateAccount(userId: String, id: String, row: com.ezfinance.app.data.model.AccountUpdate): AccountRow
    suspend fun setAccountActive(userId: String, id: String, isActive: Boolean): AccountRow {
        error("Not supported by this data source")
    }
    suspend fun unlinkAccountEntries(userId: String, accountId: String) {}
    suspend fun softDeleteAccountEntries(userId: String, accountId: String, deletedAt: String) {}
    suspend fun deleteAccount(userId: String, id: String) {}
}

enum class WalletDeleteMode {
    ARCHIVE,
    DELETE_UNLINK,
    DELETE_ALL,
}

data class AccountInput(
    val name: String,
    val type: String,
    val currency: String,
    val openingBalance: Double,
    val institution: String? = null,
    val notes: String? = null,
    val last4: String? = null,
    val requireLast4: Boolean = false,
    val includeInBalance: Boolean = true,
)

/** Canonical wallet groups shown in the UI (prototype: 4 types). */
val WALLET_GROUP_TYPES = listOf("bank", "credit", "wallet", "other")

/** Maps canonical groups and legacy stored types onto the 4 UI wallet groups. */
fun walletTypeGroup(type: String): String = when (type.trim().lowercase()) {
    "bank", "savings", "checking" -> "bank"
    "credit", "credit_card" -> "credit"
    "wallet" -> "wallet"
    else -> "other"
}

private val ACCOUNT_TYPES = setOf(
    "bank", "credit", "wallet", "other",
    "checking", "savings", "cash", "investment", "credit_card",
)
private val LAST4_REGEX = Regex("^\\d{4}$")

/** Hidden notes marker that persists the "Include in balance" toggle without a schema change. */
const val EXCLUDE_FROM_BALANCE_MARKER = "[not-in-total]"

fun isExcludedFromBalance(notes: String?): Boolean =
    notes.orEmpty().contains(EXCLUDE_FROM_BALANCE_MARKER)

fun applyIncludeInBalanceMarker(notes: String?, includeInBalance: Boolean): String? {
    val stripped = notes.orEmpty()
        .replace(EXCLUDE_FROM_BALANCE_MARKER, "")
        .replace(Regex("\\s{2,}"), " ")
        .trim(' ', '·', '-', ',')
    return when {
        includeInBalance -> stripped.takeIf { it.isNotBlank() }
        stripped.isBlank() -> EXCLUDE_FROM_BALANCE_MARKER
        else -> "$stripped · $EXCLUDE_FROM_BALANCE_MARKER"
    }
}

fun requiresLast4ForWalletType(type: String): Boolean =
    type.lowercase() in setOf("checking", "savings", "credit", "credit_card")

fun formatNotesWithLast4(notes: String?, last4: String?, type: String): String? {
    val cleanDigits = last4?.filter { it.isDigit() }?.takeLast(4).orEmpty()
    val stripped = notes.orEmpty()
        .replace(Regex("(?:Card|A/c)\\s*··\\d{4}", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim(' ', '·', '-', ',')
    if (cleanDigits.length != 4) {
        return stripped.takeIf { it.isNotBlank() }
    }
    val prefix = if (type.lowercase() in setOf("credit", "credit_card")) "Card" else "A/c"
    val tag = "$prefix ··$cleanDigits"
    return if (stripped.isBlank()) tag else "$tag · $stripped"
}

fun validateAccountInput(
    name: String,
    type: String,
    currency: String,
    last4: String? = null,
    requireLast4IfBankOrCard: Boolean = false,
): String? = when {
    name.isBlank() -> "Name is required"
    name.length > 80 -> "Name must be 80 characters or fewer"
    type !in ACCOUNT_TYPES -> "Choose a valid wallet type"
    currency.isBlank() || currency.length !in 3..3 -> "Currency must be a 3-letter code"
    !last4.isNullOrBlank() && !LAST4_REGEX.matches(last4.trim()) -> "Last 4 digits must be 4 numbers"
    requireLast4IfBankOrCard && requiresLast4ForWalletType(type) &&
        (last4.isNullOrBlank() || !LAST4_REGEX.matches(last4.trim())) ->
        "Enter the last 4 digits of your account or card"
    else -> null
}

/** Pure projection used by both the app and the repository unit tests. */
fun buildAccountsSnapshot(rows: List<AccountRow>, entries: List<LedgerEntryRow>): AccountsSnapshot {
    val domainEntries = entries.map { it.toDomain() }
    val accounts = rows.map { row ->
        Account(
            id = row.id,
            name = row.name,
            type = row.type,
            currency = row.currency,
            openingBalance = row.openingBalance,
            balance = BalanceEngine.computeAccountBalance(
                domainEntries.filter { it.currency == row.currency },
                row.id,
                row.openingBalance,
            ),
            institution = row.institution,
            isActive = row.isActive,
            last4 = Regex("\\d{4,}").find(row.notes.orEmpty())?.value?.takeLast(4),
            notes = row.notes,
            isDefaultCash = row.isDefaultCash,
            includeInBalance = !isExcludedFromBalance(row.notes),
        )
    }
    return AccountsSnapshot(
        accounts = accounts,
        totalByCurrency = accounts.filter { it.isActive && it.includeInBalance }.groupBy { it.currency }
            .mapValues { (_, list) -> list.fold(0.0) { sum, account -> sum + account.balance } },
    )
}

class AccountsRepository(
    private val source: AccountsDataSource = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
        com.ezfinance.app.data.local.OfflineRuntime.accountsDataSource()
    } else { com.ezfinance.app.data.local.OfflineRuntime.uninitializedDataSource() },
    private val tierGate: com.ezfinance.app.data.entitlement.TierGate =
        com.ezfinance.app.data.entitlement.EntitlementSystem,
    private val userIdProvider: () -> String = {
        com.ezfinance.app.data.local.OfflineRuntime.resolveUserId("Sign in to manage wallets")
    },
) {

    private fun userId(): String = userIdProvider()

    suspend fun load(): Result<AccountsSnapshot> {
        val cacheable = source::class.java.name.contains("Supabase")
        val uid = runCatching { userIdProvider() }.getOrNull() ?: "anon"
        return RepoCache.cached(cacheable, "accounts:$uid") { loadUncached() }
    }

    private suspend fun loadUncached(): Result<AccountsSnapshot> = runCatching {
        val id = userId()
        val accounts = source.listAccounts(id)
        val personalEntries = source.listPersonalEntries(id)
        val combinedCash = if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            CombinedFinance.sharedCashLedgerEntries(id, accounts, CombinedFinance.loadGroupData(id))
        } else {
            emptyList()
        }
        buildAccountsSnapshot(accounts, personalEntries + combinedCash)
    }

    suspend fun ensureDefaultCash(defaultCurrency: String): Result<Account?> = runCatching {
        val row = source.ensureDefaultCashWallet(userId(), defaultCurrency) ?: return@runCatching null
        RepoCache.invalidateAll()
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }

    suspend fun loadPersonalTransactions(): Result<List<com.ezfinance.app.data.model.TransactionRow>> = runCatching {
        val id = userId()
        val personal = source.listPersonalTransactions(id).filter { it.deletedAt == null }
        if (com.ezfinance.app.data.local.OfflineRuntime.isInitialized) {
            val accounts = source.listAccounts(id)
            val data = CombinedFinance.loadGroupData(id)
            personal + CombinedFinance.sharedCashRows(id, accounts, data)
        } else {
            personal
        }
    }

    suspend fun create(input: AccountInput): Result<Account> = runCatching {
        RepoCache.invalidateAll()
        validateAccountInput(
            name = input.name,
            type = input.type,
            currency = input.currency,
            last4 = input.last4,
            requireLast4IfBankOrCard = input.requireLast4,
        )?.let { error(it) }
        // Free cap counts active wallets; oldest active stay editable, creation blocks at cap.
        val activeCount = source.listAccounts(userId()).count { it.isActive }
        com.ezfinance.app.data.entitlement.requireCapAllowed(
            com.ezfinance.app.domain.tier.CapKind.WALLETS,
            activeCount,
            tierGate,
        )
        val withLast4 = if (input.last4 != null) {
            formatNotesWithLast4(input.notes, input.last4, input.type)
        } else {
            input.notes?.takeIf { it.isNotBlank() }
        }
        val effectiveNotes = applyIncludeInBalanceMarker(withLast4, input.includeInBalance)
        val row = source.createAccount(
            AccountInsert(
                userId = userId(),
                name = input.name.trim(),
                type = input.type,
                currency = input.currency.trim().uppercase(),
                openingBalance = input.openingBalance,
                institution = input.institution?.takeIf { it.isNotBlank() },
                notes = effectiveNotes,
            ),
        )
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }

    /** Full-row edit through the same validators as [create] (Munim edit_account parity). */
    suspend fun update(id: String, input: AccountInput): Result<Account> = runCatching {
        RepoCache.invalidateAll()
        validateAccountInput(
            name = input.name,
            type = input.type,
            currency = input.currency,
            last4 = input.last4,
            requireLast4IfBankOrCard = input.requireLast4,
        )?.let { error(it) }
        val userId = userId()
        val allAccounts = source.listAccounts(userId)
        val existing = allAccounts.firstOrNull { it.id == id }
            ?: error("Wallet not found")
        if (existing.isActive) {
            com.ezfinance.app.data.entitlement.requireEditableCapItem(
                com.ezfinance.app.domain.tier.CapKind.WALLETS,
                id,
                allAccounts.filter { it.isActive }.map { it.id },
                tierGate,
            )
        }
        val finalType = if (existing.isDefaultCash) "cash" else input.type
        val withLast4 = if (input.last4 != null) {
            formatNotesWithLast4(input.notes ?: existing.notes, input.last4, finalType)
        } else {
            (input.notes ?: existing.notes)?.takeIf { it.isNotBlank() }
        }
        val effectiveNotes = applyIncludeInBalanceMarker(withLast4, input.includeInBalance)
        val row = source.updateAccount(
            userId,
            id,
            com.ezfinance.app.data.model.AccountUpdate(
                name = input.name.trim(),
                type = finalType,
                currency = input.currency.trim().uppercase(),
                openingBalance = input.openingBalance,
                institution = input.institution?.takeIf { it.isNotBlank() },
                notes = effectiveNotes,
                updatedAt = java.time.Instant.now().toString(),
            ),
        )
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }

    suspend fun setActive(id: String, isActive: Boolean): Result<Account> = runCatching {
        RepoCache.invalidateAll()
        val userId = userId()
        if (!isActive) {
            val existing = source.listAccounts(userId).firstOrNull { it.id == id }
            if (existing?.isDefaultCash == true) {
                error("The default Cash wallet cannot be archived or deleted.")
            }
        }
        val row = source.setAccountActive(userId, id, isActive)
        buildAccountsSnapshot(listOf(row), emptyList()).accounts.first()
    }

    suspend fun deleteWallet(id: String, mode: WalletDeleteMode): Result<Unit> = runCatching {
        RepoCache.invalidateAll()
        val userId = userId()
        val existing = source.listAccounts(userId).firstOrNull { it.id == id }
        if (existing?.isDefaultCash == true) {
            error("The default Cash wallet cannot be deleted or archived.")
        }
        when (mode) {
            WalletDeleteMode.ARCHIVE -> {
                source.setAccountActive(userId, id, false)
            }
            WalletDeleteMode.DELETE_UNLINK -> {
                source.unlinkAccountEntries(userId, id)
                source.deleteAccount(userId, id)
            }
            WalletDeleteMode.DELETE_ALL -> {
                source.softDeleteAccountEntries(userId, id, java.time.Instant.now().toString())
                source.deleteAccount(userId, id)
            }
        }
        Unit
    }
}
