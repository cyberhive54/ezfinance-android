package com.ezfinance.app.ui.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ezfinance.app.MainActivity
import com.ezfinance.app.data.entitlement.EntitlementSystem
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.repository.BudgetRepository
import com.ezfinance.app.data.repository.BillsRepository
import com.ezfinance.app.data.repository.GoalsRepository
import com.ezfinance.app.data.repository.SubscriptionsRepository
import com.ezfinance.app.data.repository.extractBillMeta
import com.ezfinance.app.ui.common.money
import com.ezfinance.app.ui.theme.EZColors
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.first

private data class ProWidgetRow(val title: String, val value: String, val fraction: Float? = null)

@Composable
private fun ProWidgetContent(
    tokens: EZColors,
    title: String,
    locked: Boolean,
    rows: List<ProWidgetRow>,
) {
    val glanceContext = LocalContext.current
    WidgetGlanceTheme(tokens) {
        Box(
            GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .clickable {
                    glanceContext.startActivity(Intent(glanceContext, MainActivity::class.java))
                }
                .padding(14.dp),
        ) {
            Column(GlanceModifier.fillMaxSize()) {
                Text(
                    if (locked) "$title · Pro" else title,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(GlanceModifier.height(6.dp))
                if (locked) {
                    Text(
                        "Unlock this widget with Local Pro or Cloud. Tap to open EZfinance.",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    )
                } else if (rows.isEmpty()) {
                    Text(
                        "No data yet. Add records in EZfinance.",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    )
                } else {
                    rows.take(3).forEach { row ->
                        Row(
                            GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                row.title,
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 11.sp),
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                            )
                            Text(
                                row.value,
                                style = TextStyle(
                                    color = GlanceTheme.colors.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                        row.fraction?.let { fraction ->
                            Box(
                                GlanceModifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(GlanceTheme.colors.surfaceVariant),
                            ) {
                                Box(
                                    GlanceModifier
                                        .width((140 * fraction.coerceIn(0.03f, 1f)).dp)
                                        .height(4.dp)
                                        .background(GlanceTheme.colors.primary),
                                ) {}
                            }
                            Spacer(GlanceModifier.height(3.dp))
                        }
                    }
                }
            }
        }
    }
}

private suspend fun loadWidgetRows(context: Context, pro: Boolean, loader: suspend () -> List<ProWidgetRow>): List<ProWidgetRow> {
    if (!pro) return emptyList()
    return runCatching {
        OfflineRuntime.init(context.applicationContext)
        loader()
    }.getOrDefault(emptyList())
}

class BudgetRingsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = ThemeStore(context).preferences.first()
        val tokens = widgetTokens(prefs, widgetResolveDark(prefs, widgetIsDark(context)))
        EntitlementSystem.init(context.applicationContext)
        val pro = EntitlementSystem.effectiveCached().isPro
        val rows = loadWidgetRows(context, pro) {
            BudgetRepository().load().getOrThrow().active.take(3).map { item ->
                val pct = item.percent.coerceIn(0.0, 100.0)
                ProWidgetRow(
                    title = item.budget.name,
                    value = "${pct.toInt()}% · ${money(item.budget.currency, item.spent)}",
                    fraction = (pct / 100.0).toFloat(),
                )
            }
        }
        provideContent { ProWidgetContent(tokens, "Budget rings", !pro, rows) }
    }
}

class BudgetRingsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BudgetRingsWidget()
}

class GoalRingsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = ThemeStore(context).preferences.first()
        val tokens = widgetTokens(prefs, widgetResolveDark(prefs, widgetIsDark(context)))
        EntitlementSystem.init(context.applicationContext)
        val pro = EntitlementSystem.effectiveCached().isPro
        val rows = loadWidgetRows(context, pro) {
            GoalsRepository().load().getOrThrow().goals
                .filter { it.goal.deletedAt == null && it.goal.status != "archived" }
                .take(3)
                .map { item ->
                    val pct = item.percent.coerceIn(0.0, 100.0)
                    ProWidgetRow(
                        title = item.goal.name,
                        value = "${pct.toInt()}% · ${money(item.goal.currency, item.goal.currentAmount)}",
                        fraction = (pct / 100.0).toFloat(),
                    )
                }
        }
        provideContent { ProWidgetContent(tokens, "Goal rings", !pro, rows) }
    }
}

class GoalRingsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoalRingsWidget()
}

class UpcomingBillsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = ThemeStore(context).preferences.first()
        val tokens = widgetTokens(prefs, widgetResolveDark(prefs, widgetIsDark(context)))
        EntitlementSystem.init(context.applicationContext)
        val pro = EntitlementSystem.effectiveCached().isPro
        val rows = loadWidgetRows(context, pro) {
            val bills = runCatching { BillsRepository().load().getOrThrow() }.getOrDefault(emptyList())
            val subs = runCatching { SubscriptionsRepository().load().getOrThrow().items }.getOrDefault(emptyList())
            val entries = mutableListOf<Triple<String, String, String>>()
            bills.forEach { bill ->
                val meta = extractBillMeta(bill.notes)
                val due = meta.dueDate
                if (meta.status != "paid" && !due.isNullOrBlank()) {
                    val amount = bill.billAmount?.let { money("INR", it) } ?: ""
                    entries += Triple(due, "Bill · ${bill.billNumber ?: "Bill"}", amount)
                }
            }
            subs.filter { it.isActive }.forEach { sub ->
                entries += Triple(sub.row.nextRenewalDate, sub.row.name, money(sub.row.currency, sub.row.amount))
            }
            entries.sortedBy { it.first }.take(3).map { (due, title, amount) ->
                ProWidgetRow(title = title, value = if (amount.isBlank()) due else "$due · $amount")
            }
        }
        provideContent { ProWidgetContent(tokens, "Upcoming bills", !pro, rows) }
    }
}

class UpcomingBillsReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingBillsWidget()
}
