package com.ezfinance.app.data.repository

import com.ezfinance.app.data.local.InMemoryLocalFinanceEngine
import com.ezfinance.app.data.local.LocalFinanceEngine
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.model.AccountRow
import com.ezfinance.app.data.model.CategoryRow
import com.ezfinance.app.data.model.SubscriptionInsert
import com.ezfinance.app.data.model.SubscriptionRow
import com.ezfinance.app.data.model.SubscriptionUpdate
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

val SUBSCRIPTION_CYCLES = listOf("weekly", "monthly", "quarterly", "yearly")
val SUBSCRIPTION_STATUSES = listOf("active", "paused", "cancelled")

fun subscriptionCycleLabel(cycle: String): String = when (cycle.lowercase()) {
    "weekly" -> "Weekly"
    "quarterly" -> "Quarterly"
    "yearly" -> "Yearly"
    else -> "Monthly"
}

fun subscriptionStatusLabel(status: String): String = when (status.lowercase()) {
    "paused" -> "Paused"
    "cancelled" -> "Cancelled"
    else -> "Active"
}

fun monthlyEquivalent(amount: Double, billingCycle: String): Double = when (billingCycle.lowercase()) {
    "weekly" -> amount * 52.0 / 12.0
    "quarterly" -> amount / 3.0
    "yearly" -> amount / 12.0
    else -> amount
}

fun yearlyEquivalent(amount: Double, billingCycle: String): Double = when (billingCycle.lowercase()) {
    "weekly" -> amount * 52.0
    "quarterly" -> amount * 4.0
    "yearly" -> amount
    else -> amount * 12.0
}

fun advanceRenewalDate(currentDateIso: String, billingCycle: String): String {
    val parsed = runCatching { LocalDate.parse(currentDateIso.take(10)) }.getOrNull() ?: LocalDate.now()
    val next = when (billingCycle.lowercase()) {
        "weekly" -> parsed.plusWeeks(1)
        "quarterly" -> parsed.plusMonths(3)
        "yearly" -> parsed.plusYears(1)
        else -> parsed.plusMonths(1)
    }
    return next.toString()
}

fun daysUntilRenewal(nextRenewalDate: String, today: LocalDate = LocalDate.now()): Long {
    val parsed = runCatching { LocalDate.parse(nextRenewalDate.take(10)) }.getOrNull() ?: return 0L
    return ChronoUnit.DAYS.between(today, parsed)
}

fun renewalCountdownLabel(days: Long, status: String): String = when {
    status == "paused" -> "Paused"
    status == "cancelled" -> "Cancelled"
    days < 0 -> "Overdue ${-days}d"
    days == 0L -> "Due today"
    days == 1L -> "Due tomorrow"
    days <= 30L -> "In $days days"
    else -> "In ${days / 30} mo"
}

data class SubscriptionInput(
    val name: String,
    val amount: Double,
    val currency: String,
    val billingCycle: String = "monthly",
    val nextRenewalDate: String,
    val walletId: String? = null,
    val categoryId: String? = null,
    val reminderDaysBefore: Int = 3,
    val notes: String? = null,
    val color: String? = "#0A84FF",
    val icon: String? = "repeat",
)

fun validateSubscriptionInput(input: SubscriptionInput): String? = when {
    input.name.isBlank() -> "Service name is required."
    input.name.trim().length > 80 -> "Use 80 characters or fewer."
    input.amount <= 0.0 -> "Amount must be greater than zero."
    input.currency.isBlank() -> "Choose a currency."
    input.billingCycle !in SUBSCRIPTION_CYCLES -> "Choose a billing cycle."
    runCatching { LocalDate.parse(input.nextRenewalDate.take(10)) }.isFailure ->
        "Choose a valid renewal date."
    else -> null
}

data class EnrichedSubscription(
    val row: SubscriptionRow,
    val walletName: String? = null,
    val categoryName: String? = null,
    val monthlyEquivalent: Double = 0.0,
    val yearlyEquivalent: Double = 0.0,
    val daysUntilRenewal: Long = 0L,
) {
    val isActive: Boolean get() = row.status == "active"
    val isOverdue: Boolean get() = isActive && daysUntilRenewal < 0
    val isDueSoon: Boolean get() = isActive && daysUntilRenewal in 0..row.reminderDaysBefore.toLong().coerceAtLeast(3L)
}

data class SubscriptionsSnapshot(
    val items: List<EnrichedSubscription> = emptyList(),
    val activeCount: Int = 0,
    val pausedCount: Int = 0,
    val cancelledCount: Int = 0,
    val upcomingDueCount: Int = 0,
    val monthlyTotalByCurrency: Map<String, Double> = emptyMap(),
    val yearlyTotalByCurrency: Map<String, Double> = emptyMap(),
    val wallets: List<AccountRow> = emptyList(),
    val categories: List<CategoryRow> = emptyList(),
)

fun buildSubscriptionsSnapshot(
    rows: List<SubscriptionRow>,
    wallets: List<AccountRow>,
    categories: List<CategoryRow>,
    today: LocalDate = LocalDate.now(),
): SubscriptionsSnapshot {
    val walletMap = wallets.associateBy { it.id }
    val categoryMap = categories.associateBy { it.id }
    val monthlyTotals = LinkedHashMap<String, Double>()
    val yearlyTotals = LinkedHashMap<String, Double>()

    val enriched = rows.map { row ->
        val monthly = monthlyEquivalent(row.amount, row.billingCycle)
        val yearly = yearlyEquivalent(row.amount, row.billingCycle)
        val days = daysUntilRenewal(row.nextRenewalDate, today)
        if (row.status == "active") {
            monthlyTotals[row.currency] = (monthlyTotals[row.currency] ?: 0.0) + monthly
            yearlyTotals[row.currency] = (yearlyTotals[row.currency] ?: 0.0) + yearly
        }
        EnrichedSubscription(
            row = row,
            walletName = row.walletId?.let { walletMap[it]?.name },
            categoryName = row.categoryId?.let { categoryMap[it]?.name },
            monthlyEquivalent = monthly,
            yearlyEquivalent = yearly,
            daysUntilRenewal = days,
        )
    }.sortedWith(
        compareBy<EnrichedSubscription>(
            { when (it.row.status) { "active" -> 0; "paused" -> 1; else -> 2 } },
            { it.daysUntilRenewal },
            { it.row.name.lowercase() },
        ),
    )

    return SubscriptionsSnapshot(
        items = enriched,
        activeCount = enriched.count { it.row.status == "active" },
        pausedCount = enriched.count { it.row.status == "paused" },
        cancelledCount = enriched.count { it.row.status == "cancelled" },
        upcomingDueCount = enriched.count { it.isOverdue || it.isDueSoon },
        monthlyTotalByCurrency = monthlyTotals,
        yearlyTotalByCurrency = yearlyTotals,
        wallets = wallets.filter { it.isActive },
        categories = categories.filter { it.groupId == null && it.kind == "expense" && it.isActive }
            .sortedBy { it.name.lowercase() },
    )
}

class SubscriptionsRepository(
    private val engine: LocalFinanceEngine = if (OfflineRuntime.isInitialized) {
        OfflineRuntime.subscriptionsEngine()
    } else {
        InMemoryLocalFinanceEngine()
    },
    private val userIdProvider: () -> String = {
        OfflineRuntime.resolveUserId("Sign in to manage subscriptions")
    },
    private val transactionsRepository: TransactionsRepository = TransactionsRepository(),
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val nowProvider: () -> String = { Instant.now().toString() },
    private val tierGate: com.ezfinance.app.data.entitlement.TierGate =
        com.ezfinance.app.data.entitlement.EntitlementSystem,
) {
    suspend fun load(): Result<SubscriptionsSnapshot> = runCatching {
        val userId = userIdProvider()
        val subs = engine.listSubscriptions(userId)
        val wallets = engine.listAccounts(userId)
        val categories = engine.listCategories(userId)
        buildSubscriptionsSnapshot(subs, wallets, categories, todayProvider())
    }

    suspend fun create(input: SubscriptionInput): Result<SubscriptionRow> = runCatching {
        validateSubscriptionInput(input)?.let { error(it) }
        val userId = userIdProvider()
        val activeCount = engine.listSubscriptions(userId).count { it.status == "active" }
        com.ezfinance.app.data.entitlement.requireCapAllowed(
            com.ezfinance.app.domain.tier.CapKind.SUBSCRIPTIONS,
            activeCount,
            tierGate,
        )
        engine.insertSubscription(
            SubscriptionInsert(
                userId = userId,
                name = input.name.trim(),
                amount = input.amount,
                currency = input.currency.trim().uppercase(),
                billingCycle = input.billingCycle.lowercase(),
                nextRenewalDate = input.nextRenewalDate.take(10),
                status = "active",
                walletId = input.walletId?.takeIf { it.isNotBlank() },
                categoryId = input.categoryId?.takeIf { it.isNotBlank() },
                reminderDaysBefore = input.reminderDaysBefore.coerceIn(0, 30),
                notes = input.notes?.trim()?.takeIf { it.isNotBlank() },
                color = input.color?.takeIf { it.isNotBlank() },
                icon = input.icon?.takeIf { it.isNotBlank() },
            ),
        ).also { RepoCache.invalidateAll() }
    }

    suspend fun update(id: String, input: SubscriptionInput, statusOverride: String? = null): Result<SubscriptionRow> =
        runCatching {
            validateSubscriptionInput(input)?.let { error(it) }
            val userId = userIdProvider()
            val allSubs = engine.listSubscriptions(userId)
            val existing = allSubs.firstOrNull { it.id == id }
                ?: error("Subscription not found.")
            com.ezfinance.app.data.entitlement.requireEditableCapItem(
                com.ezfinance.app.domain.tier.CapKind.SUBSCRIPTIONS,
                id,
                allSubs.filter { it.status == "active" }.sortedBy { it.createdAt }.map { it.id },
                tierGate,
            )
            engine.updateSubscription(
                userId,
                id,
                SubscriptionUpdate(
                    name = input.name.trim(),
                    amount = input.amount,
                    currency = input.currency.trim().uppercase(),
                    billingCycle = input.billingCycle.lowercase(),
                    nextRenewalDate = input.nextRenewalDate.take(10),
                    status = statusOverride ?: existing.status,
                    walletId = input.walletId?.takeIf { it.isNotBlank() },
                    categoryId = input.categoryId?.takeIf { it.isNotBlank() },
                    reminderDaysBefore = input.reminderDaysBefore.coerceIn(0, 30),
                    notes = input.notes?.trim()?.takeIf { it.isNotBlank() },
                    lastPaidDate = existing.lastPaidDate,
                    color = input.color?.takeIf { it.isNotBlank() },
                    icon = input.icon?.takeIf { it.isNotBlank() },
                    updatedAt = nowProvider(),
                ),
            ).also { RepoCache.invalidateAll() }
        }

    suspend fun setStatus(id: String, status: String): Result<SubscriptionRow> = runCatching {
        require(status in SUBSCRIPTION_STATUSES) { "Invalid subscription status." }
        val userId = userIdProvider()
        val existing = engine.listSubscriptions(userId).firstOrNull { it.id == id }
            ?: error("Subscription not found.")
        engine.updateSubscription(
            userId,
            id,
            SubscriptionUpdate(
                name = existing.name,
                amount = existing.amount,
                currency = existing.currency,
                billingCycle = existing.billingCycle,
                nextRenewalDate = existing.nextRenewalDate,
                status = status,
                walletId = existing.walletId,
                categoryId = existing.categoryId,
                reminderDaysBefore = existing.reminderDaysBefore,
                notes = existing.notes,
                lastPaidDate = existing.lastPaidDate,
                color = existing.color,
                icon = existing.icon,
                updatedAt = nowProvider(),
            ),
        ).also { RepoCache.invalidateAll() }
    }

    suspend fun delete(id: String): Result<Unit> = runCatching {
        engine.deleteSubscription(userIdProvider(), id).also { RepoCache.invalidateAll() }
    }

    suspend fun logPayment(
        id: String,
        walletId: String,
        amountOverride: Double? = null,
        paidDateIso: String = todayProvider().toString(),
    ): Result<SubscriptionRow> = runCatching {
        val userId = userIdProvider()
        val existing = engine.listSubscriptions(userId).firstOrNull { it.id == id }
            ?: error("Subscription not found.")
        val finalAmount = amountOverride ?: existing.amount
        require(finalAmount > 0.0) { "Amount must be greater than zero." }
        require(walletId.isNotBlank()) { "Choose a wallet to log this payment." }

        transactionsRepository.createWalletPayment(
            accountId = walletId,
            amount = finalAmount,
            description = existing.name,
            date = paidDateIso.take(10),
            categoryId = existing.categoryId,
            notes = "${subscriptionCycleLabel(existing.billingCycle)} subscription payment",
            metadata = buildJsonObject {
                put("subscription_id", JsonPrimitive(existing.id))
            },
        ).getOrThrow()

        val advancedNext = advanceRenewalDate(existing.nextRenewalDate, existing.billingCycle)
        engine.updateSubscription(
            userId,
            id,
            SubscriptionUpdate(
                name = existing.name,
                amount = existing.amount,
                currency = existing.currency,
                billingCycle = existing.billingCycle,
                nextRenewalDate = advancedNext,
                status = "active",
                walletId = existing.walletId ?: walletId,
                categoryId = existing.categoryId,
                reminderDaysBefore = existing.reminderDaysBefore,
                notes = existing.notes,
                lastPaidDate = paidDateIso.take(10),
                color = existing.color,
                icon = existing.icon,
                updatedAt = nowProvider(),
            ),
        ).also { RepoCache.invalidateAll() }
    }
}
