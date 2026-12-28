package com.ezfinance.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ezfinance.app.domain.tier.Feature
import com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess
import com.ezfinance.app.ui.feature.pro.LocalPaywallLauncher
import com.ezfinance.app.ui.feature.pro.ProBadge
import com.ezfinance.app.ui.feature.pro.paywallFor
import com.ezfinance.app.ui.theme.LocalAppColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency
import java.util.Locale

data class PlanningColorSwatch(val hex: String, val label: String)

val PLANNING_COLOR_SWATCHES = listOf(
    PlanningColorSwatch("#0A84FF", "Blue"),
    PlanningColorSwatch("#34C759", "Green"),
    PlanningColorSwatch("#FF9F0A", "Amber"),
    PlanningColorSwatch("#FF3B30", "Red"),
    PlanningColorSwatch("#AF52DE", "Purple"),
    PlanningColorSwatch("#5856D6", "Indigo"),
    PlanningColorSwatch("#FF2D55", "Pink"),
    PlanningColorSwatch("#00C7BE", "Teal"),
    PlanningColorSwatch("#64748B", "Slate"),
)

data class PlanningIconOption(val key: String, val label: String, val icon: ImageVector)

val PLANNING_ICON_OPTIONS: List<PlanningIconOption> by lazy {
    listOf(
        PlanningIconOption("tag", "Tag", TagIcon),
        PlanningIconOption("cart", "Shopping", Icons.Filled.ShoppingCart),
        PlanningIconOption("home", "Home", Icons.Filled.Home),
        PlanningIconOption("wallet", "Wallet", WalletIcon),
        PlanningIconOption("bank", "Bank", BankIcon),
        PlanningIconOption("target", "Target", TargetIcon),
        PlanningIconOption("chart", "Chart", ChartIcon),
        PlanningIconOption("receipt", "Bills", ReceiptIcon),
        PlanningIconOption("repeat", "Recurring", RepeatIcon),
        PlanningIconOption("clock", "Time", ClockIcon),
        PlanningIconOption("globe", "Travel", GlobeIcon),
        PlanningIconOption("flag", "Priority", FlagIcon),
        PlanningIconOption("star", "Star", Icons.Filled.Star),
        PlanningIconOption("favorite", "Health", Icons.Filled.Favorite),
        PlanningIconOption("sparkle", "Other", SparkleIcon),
        PlanningIconOption("shield", "Safety", ShieldIcon),
        PlanningIconOption("bell", "Alert", BellIcon),
        PlanningIconOption("layers", "Group", LayersIcon),
    )
}

fun planningIconForKey(key: String?, fallback: ImageVector = TagIcon): ImageVector {
    val clean = key?.trim()?.lowercase().orEmpty()
    if (clean.isBlank()) return fallback
    return PLANNING_ICON_OPTIONS.firstOrNull { it.key == clean }?.icon ?: fallback
}

@Composable
fun resolvePlanningColor(raw: String?, fallback: Color): Color {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return fallback
    val colors = LocalAppColors.current
    return when (clean.lowercase()) {
        "var(--success)" -> colors.success
        "var(--warning)" -> colors.warning
        "var(--accent)" -> colors.accent
        "var(--destructive)" -> colors.destructive
        else -> parseHexColorOrNull(clean) ?: fallback
    }
}

fun parseHexColorOrNull(raw: String?): Color? {
    val clean = raw?.trim()?.removePrefix("#").orEmpty()
    if (clean.length != 6 && clean.length != 8) return null
    val parsed = clean.toLongOrNull(16) ?: return null
    val argb = if (clean.length == 6) (0xFF000000L or parsed) else parsed
    return Color(argb.toInt())
}

fun planningCurrencyLabel(code: String, numberLocale: String): String {
    val clean = code.trim().uppercase()
    val name = runCatching {
        Currency.getInstance(clean).getDisplayName(Locale.forLanguageTag(numberLocale))
    }.getOrDefault(clean)
    return if (name.equals(clean, ignoreCase = true)) clean else "$clean — $name"
}

@Composable
fun PlanningDropdownField(
    label: String,
    valueText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select…",
    enabled: Boolean = true,
    trailingIcon: ImageVector = if (enabled) Icons.Filled.KeyboardArrowDown else Icons.Filled.Lock,
    helperText: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val isPlaceholder = valueText.isBlank()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        Pressable(
            onClick = { if (enabled) onClick() },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (enabled) scheme.surfaceVariant.copy(alpha = 0.22f)
                        else scheme.surfaceVariant.copy(alpha = 0.14f),
                    )
                    .border(
                        1.dp,
                        if (enabled) scheme.outlineVariant.copy(alpha = 0.65f)
                        else scheme.outlineVariant.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isPlaceholder) placeholder else valueText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        !enabled -> scheme.onSurfaceVariant
                        isPlaceholder -> scheme.onSurfaceVariant.copy(alpha = 0.72f)
                        else -> scheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencySearchBottomSheet(
    selected: String,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val prefs = LocalFormatPreferences.current
    var query by remember { mutableStateOf("") }

    val allCurrencies = remember(prefs.numberLocale, defaultCurrency) {
        val popularOrder = listOf(defaultCurrency, "INR", "USD", "EUR", "GBP", "AED", "SGD", "CAD", "AUD", "JPY")
            .distinct()
        Currency.getAvailableCurrencies()
            .map { it.currencyCode }
            .distinct()
            .sortedWith(
                compareBy<String>(
                    { code ->
                        val idx = popularOrder.indexOf(code)
                        if (idx >= 0) idx else Int.MAX_VALUE
                    },
                    { it },
                ),
            )
    }

    val filtered = remember(query, allCurrencies, prefs.numberLocale) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            allCurrencies
        } else {
            allCurrencies.filter { code ->
                code.lowercase().contains(needle) ||
                    planningCurrencyLabel(code, prefs.numberLocale).lowercase().contains(needle)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ezSheetContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppleSheetHeader(title = "Choose currency", onClose = onDismiss)
            EZField(
                label = "Search",
                value = query,
                onValueChange = { query = it },
                placeholder = "Type code or currency name (e.g. INR, Dollar)…",
                modifier = Modifier.testTag("planning_currency_search_input"),
            )
            AppleGroupedList {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    items(filtered, key = { it }) { code ->
                        val isSelected = code.equals(selected, ignoreCase = true)
                        AppleListRow(
                            title = planningCurrencyLabel(code, prefs.numberLocale),
                            trailing = if (isSelected) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = colors.accentStrong,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else null,
                            onClick = { onSelect(code) },
                        )
                        if (code != filtered.lastOrNull()) {
                            AppleHairlineDivider(startInset = 16.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppleDatePickerDialog(
    initialDateIso: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    val initialMillis = remember(initialDateIso) {
        val parsed = initialDateIso?.trim()?.takeIf { it.isNotBlank() }?.let {
            runCatching { LocalDate.parse(it.take(10)) }.getOrNull()
        } ?: LocalDate.now()
        parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onConfirm(date.toString())
                    } else {
                        onDismiss()
                    }
                },
            ) { Text("Select") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onClear != null) {
                    TextButton(onClick = { onClear(); onDismiss() }) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorSwatchPickerRow(
    selectedHex: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val access = LocalEffectiveAccess.current
    val paywallLauncher = LocalPaywallLauncher.current
    val isPreset = PLANNING_COLOR_SWATCHES.any { it.hex.equals(selectedHex, ignoreCase = true) }
    var customHex by remember(selectedHex) {
        mutableStateOf(if (isPreset) "" else selectedHex.uppercase())
    }
    val validCustom = Regex("^#[0-9A-Fa-f]{6}$").matches(customHex.trim())
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Color",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PLANNING_COLOR_SWATCHES.forEach { swatch ->
                val color = parseHexColorOrNull(swatch.hex) ?: scheme.primary
                val selected = selectedHex.equals(swatch.hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) scheme.onSurface else color.copy(alpha = 0.4f),
                            shape = CircleShape,
                        )
                        .clickable { onSelect(swatch.hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = swatch.label,
                            tint = if (color.luminance() > 0.6f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (!access.isPro) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        paywallLauncher(paywallFor(Feature.CUSTOM_CATEGORY_COLOR))
                    }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(parseHexColorOrNull(selectedHex) ?: scheme.surfaceVariant)
                        .border(1.dp, scheme.outlineVariant, CircleShape),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Custom color",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = if (!isPreset && selectedHex.isNotBlank()) {
                            "Saved custom color $selectedHex is kept. Pro unlocks the picker."
                        } else {
                            "Pick any hex color with Pro. Preset swatches stay free."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                ProBadge()
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(parseHexColorOrNull(customHex.ifBlank { selectedHex }) ?: scheme.surfaceVariant)
                        .border(1.dp, scheme.outlineVariant, CircleShape),
                )
                EZField(
                    label = "Custom color",
                    value = customHex,
                    onValueChange = { raw ->
                        customHex = raw.filter { it == '#' || it.isDigit() || it.lowercaseChar() in 'a'..'f' }
                            .take(7)
                            .let { if (it.startsWith("#")) it else "#$it" }
                    },
                    placeholder = "#RRGGBB",
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { if (validCustom) onSelect(customHex.trim().uppercase()) },
                    enabled = validCustom,
                ) {
                    Text("Apply")
                }
            }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanningIconPickerGrid(
    selectedKey: String,
    accentColor: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Icon",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PLANNING_ICON_OPTIONS.forEach { option ->
                val selected = selectedKey.equals(option.key, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) accentColor.copy(alpha = 0.16f)
                            else scheme.surfaceVariant.copy(alpha = 0.35f),
                        )
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accentColor else scheme.outlineVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelect(option.key) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = option.label,
                        tint = if (selected) accentColor else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiCurrencySummaryRow(
    amountsByCurrency: Map<String, Double>,
    modifier: Modifier = Modifier,
    positiveColor: Color = MaterialTheme.colorScheme.onSurface,
    negativeColor: Color = LocalAppColors.current.destructive,
) {
    val prefs = LocalFormatPreferences.current
    if (amountsByCurrency.isEmpty()) {
        Text(
            text = money(emptyMap()),
            style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = positiveColor,
            modifier = modifier,
        )
        return
    }
    if (amountsByCurrency.size == 1) {
        val (currency, amount) = amountsByCurrency.entries.first()
        Text(
            text = money(currency, amount, prefs),
            style = MaterialTheme.typography.headlineSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = if (amount < 0) negativeColor else positiveColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        amountsByCurrency.entries.forEach { (currency, amount) ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = currency,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = money(currency, amount, prefs),
                    style = MaterialTheme.typography.titleMedium.merge(AppleTnumStyle),
                    fontWeight = FontWeight.Bold,
                    color = if (amount < 0) negativeColor else positiveColor,
                )
            }
        }
    }
}
