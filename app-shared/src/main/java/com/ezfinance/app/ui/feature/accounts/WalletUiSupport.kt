package com.ezfinance.app.ui.feature.accounts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.repository.Account
import com.ezfinance.app.data.repository.WALLET_GROUP_TYPES
import com.ezfinance.app.data.repository.walletTypeGroup
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.BankIcon
import com.ezfinance.app.ui.common.CreditCardIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.LayersIcon
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.symbolMoneySingle
import com.ezfinance.app.ui.feature.shared.SharedIcons
import com.ezfinance.app.ui.theme.LocalAppColors
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

internal data class WalletTypeOption(
    val key: String,
    val label: String,
    val sublabel: String,
)

internal data class WalletFormCopy(
    val title: String,
    val subtitle: String,
    val nameLabel: String,
    val namePlaceholder: String,
    val cta: String,
)

internal val WALLET_TYPES: List<String> = WALLET_GROUP_TYPES

/** Local wallet-page eye toggle (prototype parity: masks hub + detail amounts until reset). */
internal object WalletBalanceVisibility {
    var hidden by mutableStateOf(false)
}

internal val WALLET_TYPE_OPTIONS = listOf(
    WalletTypeOption("bank", "Bank account", "Savings or current account"),
    WalletTypeOption("credit", "Credit Card", "Track your card spendings"),
    WalletTypeOption("wallet", "Wallet", "PhonePe, Amazon Pay, Mobikwik, etc..."),
    WalletTypeOption("other", "Other", "Cash, investment, or loan"),
)

internal val WALLET_PROVIDERS = listOf("PhonePe", "Amazon Pay", "Mobikwik", "Paytm", "Google Pay", "Other")

internal fun walletTypeLabel(type: String): String =
    WALLET_TYPE_OPTIONS.firstOrNull { it.key == walletTypeGroup(type) }?.label ?: "Other"

internal fun walletTypeSubLabel(type: String): String =
    WALLET_TYPE_OPTIONS.firstOrNull { it.key == walletTypeGroup(type) }?.sublabel ?: "Cash, investment, or loan"

internal fun walletTypeAccent(type: String): Color = when (walletTypeGroup(type)) {
    "bank" -> Color(0xFF12885A)
    "credit" -> Color(0xFFE54861)
    "wallet" -> Color(0xFFED9A1F)
    else -> Color(0xFF5B55E6)
}

internal fun walletTypeIcon(type: String, isDefaultCash: Boolean = false): ImageVector =
    when (walletTypeGroup(type)) {
        "bank" -> BankIcon
        "credit" -> CreditCardIcon
        "wallet" -> WalletIcon
        else -> if (isDefaultCash) SharedIcons.Banknote else LayersIcon
    }

internal fun walletProvider(wallet: Account): String? =
    if (walletTypeGroup(wallet.type) == "wallet") wallet.institution?.trim()?.takeIf { it.isNotEmpty() } else null

internal fun walletTypeSummary(type: String, provider: String? = null): String {
    val group = walletTypeGroup(type)
    val base = walletTypeLabel(group)
    return if (group == "wallet" && !provider.isNullOrBlank()) "$base · $provider" else base
}

internal fun walletCardMeta(wallet: Account): String = buildList {
    add(walletTypeLabel(wallet.type))
    if (walletTypeGroup(wallet.type) == "wallet") {
        walletProvider(wallet)?.let { add(it) }
    }
    wallet.last4?.takeIf { it.isNotBlank() }?.let { add("··$it") }
}.joinToString(" · ")

internal fun walletFormCopy(type: String): WalletFormCopy = when (walletTypeGroup(type)) {
    "bank" -> WalletFormCopy(
        title = "Add bank account",
        subtitle = "Savings or current account details.",
        nameLabel = "Account name",
        namePlaceholder = "e.g. HDFC Savings",
        cta = "Add bank account",
    )
    "credit" -> WalletFormCopy(
        title = "Add credit card",
        subtitle = "Track your card spendings.",
        nameLabel = "Card name",
        namePlaceholder = "e.g. ICICI Credit Card",
        cta = "Add credit card",
    )
    "wallet" -> WalletFormCopy(
        title = "Add wallet",
        subtitle = "PhonePe, Amazon Pay, Mobikwik, etc...",
        nameLabel = "Wallet name",
        namePlaceholder = "e.g. PhonePe Wallet",
        cta = "Add wallet",
    )
    else -> WalletFormCopy(
        title = "Add other wallet",
        subtitle = "Cash, investment, or loan.",
        nameLabel = "Wallet name",
        namePlaceholder = "e.g. Cash, Gold investment",
        cta = "Add wallet",
    )
}

internal fun walletMoney(
    currency: String,
    amount: Double,
    prefs: FormatPreferences,
    hidden: Boolean = false,
): String = if (hidden) "••••••" else symbolMoneySingle(currency, amount, prefs)

internal fun walletSignedMoney(
    currency: String,
    amount: Double,
    prefs: FormatPreferences,
    sign: String,
    hidden: Boolean = false,
): String = if (hidden) "••••••" else "$sign${symbolMoneySingle(currency, abs(amount), prefs)}"

internal fun currencyDisplayName(code: String, numberLocale: String): String {
    val clean = code.trim().uppercase()
    return runCatching {
        Currency.getInstance(clean).getDisplayName(Locale.forLanguageTag(numberLocale))
    }.getOrDefault(clean)
}

internal fun currencySymbolLabel(code: String, numberLocale: String): String {
    val clean = code.trim().uppercase()
    val symbol = runCatching {
        Currency.getInstance(clean).getSymbol(Locale.forLanguageTag(numberLocale))
    }.getOrNull()
    return symbol?.takeIf { it != clean && it.isNotBlank() } ?: clean
}

/** Symbol + name display used by wallet currency picker (no currency code shown). */
internal fun currencyDisplayLabel(code: String, numberLocale: String): String {
    val clean = code.trim().uppercase()
    val name = currencyDisplayName(clean, numberLocale)
    val symbol = currencySymbolLabel(clean, numberLocale)
    return when {
        symbol == clean -> name
        name.equals(clean, ignoreCase = true) -> symbol
        else -> "$symbol $name"
    }
}

@Composable
internal fun WalletTypeBadge(
    type: String,
    modifier: Modifier = Modifier,
    isDefaultCash: Boolean = false,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    cornerRadius: Dp = 16.dp,
) {
    val accent = walletTypeAccent(type)
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(listOf(lerp(accent, Color.White, 0.2f), accent))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = walletTypeIcon(type, isDefaultCash),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun BudgetRing(
    percent: Int,
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    stroke: Dp = 4.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val trackColor = scheme.outlineVariant.copy(alpha = 0.45f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val strokePx = stroke.toPx()
            val radius = (this.size.minDimension - strokePx) / 2f
            drawCircle(color = scheme.surface, radius = radius)
            drawCircle(color = trackColor, radius = radius, style = Stroke(strokePx))
            val fraction = (percent / 100f).coerceIn(0f, 1f)
            if (fraction > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.merge(AppleTnumStyle),
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            maxLines = 1,
        )
    }
}

/** Green income / red expense split flow bar shown only when both values are non-zero. */
@Composable
internal fun WalletFlowBar(
    income: Double,
    expense: Double,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val total = income + expense
    if (total <= 0.0 || income <= 0.0 || expense <= 0.0) return
    val incomeFraction = (income / total).toFloat().coerceIn(0f, 1f)
    val expenseFraction = (expense / total).toFloat().coerceIn(0f, 1f)
    Row(
        modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        horizontalArrangement = Arrangement.Start,
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .weight(incomeFraction)
                .background(colors.success),
        )
        Box(
            Modifier
                .fillMaxHeight()
                .weight(expenseFraction)
                .background(colors.destructive),
        )
    }
}
