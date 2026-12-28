package com.ezfinance.app.ui.feature.plan

import com.ezfinance.app.ui.navigation.Routes

/** Top-level Plan destinations. The hub is the Plan landing page; everything else is a subpage. */
enum class PlanPage(val key: String, val title: String, val route: String? = null) {
    HUB("hub", "Plan", Routes.PLAN),
    BUDGETS("budgets", "Budgets", Routes.BUDGET),
    BUDGET_HISTORY("budget-history", "History"),
    GOALS("goals", "Goals", Routes.GOALS),
    SAVINGS("savings", "Savings", Routes.SAVINGS),
    BILLS("bills", "Bills", Routes.BILLS),
    SUBSCRIPTIONS("subscriptions", "Subscriptions", Routes.SUBSCRIPTIONS),
}

enum class PlanBillsView(val key: String, val label: String) {
    VAULT("vault", "Vault"),
    RECEIPTS("receipts", "Receipts"),
}

/** Dynamic header title: Bills titles depend on the selected bills view. */
fun planPageTitle(page: PlanPage, billsView: PlanBillsView = PlanBillsView.VAULT): String = when (page) {
    PlanPage.HUB -> "Plan"
    PlanPage.BILLS -> if (billsView == PlanBillsView.RECEIPTS) "Bills receipts" else "Bills vault"
    else -> page.title
}

/** Legacy planning routes open the matching Plan subpage. The Plan route itself is the hub. */
fun planPageForRoute(route: String): PlanPage? = when (route) {
    Routes.BUDGET -> PlanPage.BUDGETS
    Routes.GOALS -> PlanPage.GOALS
    Routes.SAVINGS -> PlanPage.SAVINGS
    Routes.BILLS -> PlanPage.BILLS
    Routes.SUBSCRIPTIONS -> PlanPage.SUBSCRIPTIONS
    else -> null
}

data class PlanHubSection(
    val page: PlanPage,
    val title: String,
    val iconKey: String,
    val color: String,
    val wide: Boolean = false,
)

val PLAN_HUB_SECTIONS: List<PlanHubSection> = listOf(
    PlanHubSection(PlanPage.BUDGETS, "Budgets", "chart", "var(--accent)", wide = true),
    PlanHubSection(PlanPage.GOALS, "Goals", "target", "#0A84FF"),
    PlanHubSection(PlanPage.SAVINGS, "Savings", "wallet", "#34C759"),
    PlanHubSection(PlanPage.BILLS, "Bills", "receipt", "#FF9F0A"),
    PlanHubSection(PlanPage.SUBSCRIPTIONS, "Subscriptions", "repeat", "#AF52DE"),
)

data class PlanHubCard(
    val page: PlanPage,
    val title: String,
    val sub: String,
    val foot: String,
    val iconKey: String,
    val color: String,
    val wide: Boolean = false,
    /** Optional small caption shown above the footer amount (e.g. "Monthly" for subscriptions). */
    val footLabel: String? = null,
)

data class PlanHubSummary(
    val activeBudgetCount: Int = 0,
    val budgetRemaining: Map<String, Double> = emptyMap(),
    val goalCount: Int = 0,
    val goalSaved: Map<String, Double> = emptyMap(),
    val savingsCount: Int = 0,
    val savingsSaved: Map<String, Double> = emptyMap(),
    val billCount: Int = 0,
    val overdueBillCount: Int = 0,
    val unpaidBillTotal: Map<String, Double> = emptyMap(),
    val activeSubscriptionCount: Int = 0,
    val subscriptionMonthly: Map<String, Double> = emptyMap(),
)

/**
 * Pure hub-card copy builder. [formatMoney] is supplied by the UI so privacy masking and
 * locale formatting stay in the central money formatter instead of being duplicated here.
 */
fun planHubCards(
    summary: PlanHubSummary,
    formatMoney: (String, Double) -> String,
): List<PlanHubCard> {
    fun joined(map: Map<String, Double>): String =
        map.entries.joinToString(" · ") { (currency, amount) -> formatMoney(currency, amount) }

    val budgetFoot = if (summary.budgetRemaining.isNotEmpty()) {
        "${joined(summary.budgetRemaining)} left"
    } else {
        "No budgets yet"
    }
    val goalFoot = if (summary.goalSaved.isNotEmpty()) {
        "${joined(summary.goalSaved)} saved"
    } else {
        "No goals yet"
    }
    val savingsFoot = if (summary.savingsSaved.isNotEmpty()) {
        "${joined(summary.savingsSaved)} saved"
    } else {
        "No savings yet"
    }
    val billsSub = buildString {
        append("${summary.billCount} in vault")
        if (summary.overdueBillCount > 0) append(" · ${summary.overdueBillCount} overdue")
    }
    val billsFoot = if (summary.unpaidBillTotal.isNotEmpty()) {
        "${joined(summary.unpaidBillTotal)} unpaid"
    } else {
        "No unpaid bills"
    }
    val hasMonthlySubs = summary.subscriptionMonthly.isNotEmpty()
    val subsFoot = if (hasMonthlySubs) {
        "${joined(summary.subscriptionMonthly)}/mo"
    } else {
        "No subscriptions yet"
    }
    val copy = mapOf(
        PlanPage.BUDGETS to ("${summary.activeBudgetCount} active" to budgetFoot),
        PlanPage.GOALS to ("${summary.goalCount} ${if (summary.goalCount == 1) "goal" else "goals"}" to goalFoot),
        PlanPage.SAVINGS to ("${summary.savingsCount} active" to savingsFoot),
        PlanPage.BILLS to (billsSub to billsFoot),
        PlanPage.SUBSCRIPTIONS to ("${summary.activeSubscriptionCount} active" to subsFoot),
    )
    return PLAN_HUB_SECTIONS.map { section ->
        val (sub, foot) = copy.getValue(section.page)
        PlanHubCard(
            page = section.page,
            title = section.title,
            sub = sub,
            foot = foot,
            iconKey = section.iconKey,
            color = section.color,
            wide = section.wide,
            footLabel = if (section.page == PlanPage.SUBSCRIPTIONS && hasMonthlySubs) "Monthly" else null,
        )
    }
}

data class PlanMenuItem(
    val page: PlanPage,
    val title: String,
    val iconKey: String,
    val color: String,
    val billsView: PlanBillsView? = null,
    val child: Boolean = false,
    val selected: Boolean = false,
)

data class PlanMenuGroup(
    val title: String,
    val iconKey: String,
    val color: String,
    val children: List<PlanMenuItem>,
)

sealed interface PlanMenuRow {
    data class Item(val item: PlanMenuItem) : PlanMenuRow
    data class Group(val group: PlanMenuGroup) : PlanMenuRow
}

private const val BUDGETS_COLOR = "var(--accent)"
private const val GOALS_COLOR = "#0A84FF"
private const val SAVINGS_COLOR = "#34C759"
private const val BILLS_COLOR = "#FF9F0A"
private const val SUBSCRIPTIONS_COLOR = "#AF52DE"
private const val HISTORY_COLOR = "#64748B"

/** Contextual tree menu shown under the Plan subpage title pill. */
fun planMenuModel(currentPage: PlanPage, billsView: PlanBillsView = PlanBillsView.VAULT): List<PlanMenuRow> {
    val inBudgetsContext = currentPage == PlanPage.BUDGETS || currentPage == PlanPage.BUDGET_HISTORY
    val inBillsContext = currentPage == PlanPage.BILLS
    val rows = mutableListOf<PlanMenuRow>()

    if (inBudgetsContext) {
        rows += PlanMenuRow.Group(
            PlanMenuGroup(
                title = "Budgets",
                iconKey = "chart",
                color = BUDGETS_COLOR,
                children = listOf(
                    PlanMenuItem(
                        page = PlanPage.BUDGETS,
                        title = "Budgets",
                        iconKey = "chart",
                        color = BUDGETS_COLOR,
                        child = true,
                        selected = currentPage == PlanPage.BUDGETS,
                    ),
                    PlanMenuItem(
                        page = PlanPage.BUDGET_HISTORY,
                        title = "History",
                        iconKey = "clock",
                        color = HISTORY_COLOR,
                        child = true,
                        selected = currentPage == PlanPage.BUDGET_HISTORY,
                    ),
                ),
            ),
        )
    } else {
        rows += PlanMenuRow.Item(
            PlanMenuItem(
                page = PlanPage.BUDGETS,
                title = "Budgets",
                iconKey = "chart",
                color = BUDGETS_COLOR,
                selected = currentPage == PlanPage.BUDGETS,
            ),
        )
    }

    rows += PlanMenuRow.Item(
        PlanMenuItem(
            page = PlanPage.GOALS,
            title = "Goals",
            iconKey = "target",
            color = GOALS_COLOR,
            selected = currentPage == PlanPage.GOALS,
        ),
    )
    rows += PlanMenuRow.Item(
        PlanMenuItem(
            page = PlanPage.SAVINGS,
            title = "Savings",
            iconKey = "wallet",
            color = SAVINGS_COLOR,
            selected = currentPage == PlanPage.SAVINGS,
        ),
    )

    if (inBillsContext) {
        rows += PlanMenuRow.Group(
            PlanMenuGroup(
                title = "Bills",
                iconKey = "receipt",
                color = BILLS_COLOR,
                children = listOf(
                    PlanMenuItem(
                        page = PlanPage.BILLS,
                        title = "Vault",
                        iconKey = "layers",
                        color = BILLS_COLOR,
                        billsView = PlanBillsView.VAULT,
                        child = true,
                        selected = billsView == PlanBillsView.VAULT,
                    ),
                    PlanMenuItem(
                        page = PlanPage.BILLS,
                        title = "Receipts",
                        iconKey = "receipt",
                        color = BILLS_COLOR,
                        billsView = PlanBillsView.RECEIPTS,
                        child = true,
                        selected = billsView == PlanBillsView.RECEIPTS,
                    ),
                ),
            ),
        )
    } else {
        rows += PlanMenuRow.Item(
            PlanMenuItem(
                page = PlanPage.BILLS,
                title = "Bills",
                iconKey = "receipt",
                color = BILLS_COLOR,
                selected = currentPage == PlanPage.BILLS && billsView == PlanBillsView.VAULT,
            ),
        )
    }

    rows += PlanMenuRow.Item(
        PlanMenuItem(
            page = PlanPage.SUBSCRIPTIONS,
            title = "Subscriptions",
            iconKey = "repeat",
            color = SUBSCRIPTIONS_COLOR,
            selected = currentPage == PlanPage.SUBSCRIPTIONS,
        ),
    )
    return rows
}
