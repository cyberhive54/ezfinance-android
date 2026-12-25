package com.ezfinance.app.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.common.AppleHeroCard
import com.ezfinance.app.ui.common.AppleListRow
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleSheetHeader
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EZPillRow
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.NUMBER_LOCALE_CHOICES
import com.ezfinance.app.ui.common.formatAmount
import com.ezfinance.app.ui.common.formatDateIso
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.ZoneId
import java.util.Currency
import java.util.Locale

/** Formatting sub-screen: live Apple Hero preview, currency/timezone bottom-sheet pickers, segmented week start. */
@Composable
fun FormattingSettingsScreen(viewModel: SettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val prefs = formatPreferencesOf(state.theme)
    val colors = LocalAppColors.current
    var showCurrencyPicker by remember { mutableStateOf(false) }
    var showTimezonePicker by remember { mutableStateOf(false) }

    fun update(p: FormatPreferences) = viewModel.setFormatPreferences(p)

    SettingsList(modifier) {
        item {
            val symbol = runCatching {
                Currency.getInstance(prefs.defaultCurrency)
                    .getSymbol(Locale.forLanguageTag(prefs.numberLocale))
            }.getOrDefault(prefs.defaultCurrency)
            AppleHeroCard(accentColor = colors.accent) {
                Text(
                    text = "Live preview",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "$symbol${formatAmount(123456.78, prefs)}",
                    style = MaterialTheme.typography.headlineMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${formatDateIso("2026-01-31", prefs)} · ${prefs.defaultCurrency} · ${prefs.timezone}",
                    style = MaterialTheme.typography.bodySmall.merge(AppleTnumStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SettingsFootnote("How amounts and dates are displayed. Nothing stored is rewritten when you change these.")
        }
        item {
            AppleSectionHeader(title = "Currency & region")
        }
        item {
            SettingsInsetCard {
                SettingsPickerRow(
                    label = "Display currency",
                    value = prefs.defaultCurrency,
                ) { showCurrencyPicker = true }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                SettingsPickerRow(
                    label = "Timezone",
                    value = prefs.timezone,
                ) { showTimezonePicker = true }
            }
        }
        item {
            SettingsFootnote("Totals and reports convert to your display currency. Each record keeps its own currency and saved rate.")
        }
        item {
            AppleSectionHeader(title = "Number format")
        }
        item {
            SettingsInsetCard {
                EZPillRow(
                    options = NUMBER_LOCALE_CHOICES,
                    selected = prefs.numberLocale,
                    onSelect = { update(prefs.copy(numberLocale = it)) },
                    label = { choice -> formatAmount(123456.78, FormatPreferences(numberLocale = choice)) },
                )
            }
        }
        item {
            AppleSectionHeader(title = "Date format")
        }
        item {
            SettingsInsetCard {
                EZPillRow(
                    options = listOf("locale", "dmy", "mdy", "ymd"),
                    selected = prefs.dateFormat,
                    onSelect = { update(prefs.copy(dateFormat = it)) },
                    label = { choice ->
                        when (choice) {
                            "locale" -> "Auto"
                            "dmy" -> "31/01/2026"
                            "mdy" -> "01/31/2026"
                            else -> "2026-01-31"
                        }
                    },
                )
            }
        }
        item {
            AppleSectionHeader(title = "Calendar week")
        }
        item {
            SettingsInsetCard {
                AppleSegmentedControl(
                    options = listOf(1, 0),
                    selected = prefs.weekStart,
                    onSelect = { update(prefs.copy(weekStart = it)) },
                    label = { if (it == 1) "Monday" else "Sunday" },
                )
            }
        }
    }

    if (showCurrencyPicker) {
        val all = remember(prefs.numberLocale) {
            Currency.getAvailableCurrencies().sortedBy { it.currencyCode }
        }
        SearchPickerSheet(
            title = "Display currency",
            queryLabel = "Search currencies",
            initialQuery = "",
            selected = prefs.defaultCurrency,
            items = all.map { it.currencyCode },
            itemLabel = { code -> currencyLabel(code, prefs.numberLocale) },
            onDismiss = { showCurrencyPicker = false },
            onSelect = { code ->
                update(prefs.copy(defaultCurrency = code))
                showCurrencyPicker = false
            },
        )
    }
    if (showTimezonePicker) {
        val systemZone = remember { ZoneId.systemDefault().id }
        val all = remember(systemZone) {
            (listOf(systemZone) + ZoneId.getAvailableZoneIds().filter { it != systemZone }).sortedWith(
                compareBy({ if (it == systemZone) 0 else 1 }, { it }),
            )
        }
        SearchPickerSheet(
            title = "Timezone",
            queryLabel = "Search timezones",
            initialQuery = "",
            selected = prefs.timezone,
            items = all,
            itemLabel = { it },
            onDismiss = { showTimezonePicker = false },
            onSelect = { zone ->
                update(prefs.copy(timezone = zone))
                showTimezonePicker = false
            },
        )
    }
}

private fun currencyLabel(code: String, numberLocale: String): String {
    val name = runCatching {
        Currency.getInstance(code).getDisplayName(Locale.forLanguageTag(numberLocale))
    }.getOrDefault(code)
    return if (name.equals(code, ignoreCase = true)) code else "$code — $name"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchPickerSheet(
    title: String,
    queryLabel: String,
    initialQuery: String,
    selected: String,
    items: List<String>,
    itemLabel: (String) -> String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    var query by remember { mutableStateOf(initialQuery) }
    val filtered = remember(query, items) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) items else items.filter {
            it.lowercase().contains(needle) || itemLabel(it).lowercase().contains(needle)
        }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            AppleSheetHeader(title = title, onClose = onDismiss)
            EZField(queryLabel, query, { query = it })
            Spacer(Modifier.height(10.dp))
            SettingsCardGroup {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(filtered, key = { it }) { item ->
                        val isSelected = item == selected
                        AppleListRow(
                            title = itemLabel(item),
                            trailing = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                    )
                                }
                            } else null,
                            onClick = { onSelect(item) },
                        )
                        SettingsDivider(startInset = 16.dp)
                    }
                }
            }
        }
    }
}
