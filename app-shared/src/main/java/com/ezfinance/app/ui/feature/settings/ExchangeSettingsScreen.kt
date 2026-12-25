package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.GlobeIcon
import com.ezfinance.app.ui.common.LocalFormatPreferences
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.LocalDate
import java.util.Locale

/** Exchange rates sub-screen: Apple Hero refresh card, manual override sheet/card, and tabular cached list. */
@Composable
fun ExchangeSettingsScreen(viewModel: ExchangeViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val formatPrefs = LocalFormatPreferences.current
    val colors = LocalAppColors.current
    var from by remember { mutableStateOf("USD") }
    var to by remember { mutableStateOf(formatPrefs.defaultCurrency) }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var rate by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    val sound = rememberFeedbackSound()
    LaunchedEffect(state.error, state.message) {
        if (state.error != null) sound(FeedbackSound.Error)
        if (state.message != null) sound(FeedbackSound.Success)
    }

    SettingsList(modifier) {
        item {
            AppleHeroCard(accentColor = colors.success) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Frankfurter daily rates",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    com.ezfinance.app.ui.common.AppleStatusPill(
                        text = "In review",
                        color = colors.warning,
                        backgroundColor = colors.warning.copy(alpha = 0.14f),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Reference rates cached locally for offline conversions. Manual overrides always take precedence for the same pair and date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
                state.message?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = colors.success, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(12.dp))
                EZButton(
                    if (state.isRefreshing) "Refreshing…" else "Refresh daily rates",
                    onClick = viewModel::refresh,
                    enabled = !state.isRefreshing,
                )
            }
        }
        item {
            AppleSectionHeader(title = "Manual rate override")
        }
        item {
            SettingsInsetCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        EZField("From", from, { from = it.uppercase() })
                    }
                    Column(Modifier.weight(1f)) {
                        EZField("To", to, { to = it.uppercase() })
                    }
                }
                Spacer(Modifier.height(10.dp))
                EZField("Date (yyyy-MM-dd)", date, { date = it })
                Spacer(Modifier.height(10.dp))
                EZField("Exchange rate", rate, { rate = it })
                localError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(12.dp))
                EZButton(
                    "Save manual rate",
                    onClick = {
                        val parsed = rate.trim().toDoubleOrNull()
                        val validDate = runCatching { LocalDate.parse(date.trim()) }.isSuccess
                        when {
                            parsed == null || parsed <= 0.0 -> {
                                localError = "Enter a positive rate."
                                sound(FeedbackSound.Error)
                            }
                            !validDate -> {
                                localError = "Choose the date this rate applies to (yyyy-MM-dd)."
                                sound(FeedbackSound.Error)
                            }
                            else -> {
                                localError = null
                                viewModel.saveManual(from, to, date.trim(), parsed)
                            }
                        }
                    },
                    enabled = !state.isSaving,
                )
            }
        }
        item {
            AppleSectionHeader(title = "Cached exchange rates (${state.rates.size})")
        }
        item {
            when {
                state.isLoading -> SettingsInsetCard {
                    Text(
                        "Loading rates…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.rates.isEmpty() -> SettingsInsetCard {
                    Text(
                        "No cached rates yet. Refresh to fetch today's rates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> SettingsCardGroup {
                    state.rates.take(15).forEachIndexed { index, row ->
                        if (index > 0) SettingsDivider(startInset = 64.dp)
                        SettingsNavRow(
                            title = "${row.fromCurrency} → ${row.toCurrency}",
                            subtitle = "${formatDateIso(row.asOf, formatPrefs)} · ${String.format(Locale.US, "%.4f", row.rate)}",
                            tile = {
                                AppleIconBadge(
                                    icon = GlobeIcon,
                                    tint = colors.success,
                                    containerColor = colors.success.copy(alpha = 0.14f),
                                )
                            },
                            chipText = if (row.source == "frankfurter") "Frankfurter" else "Manual",
                            onClick = null,
                        )
                    }
                }
            }
        }
    }
}
