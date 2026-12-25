package com.ezfinance.app.ui.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ezfinance.app.R
import com.ezfinance.app.data.repository.AccountInput
import com.ezfinance.app.data.repository.AccountsRepository
import com.ezfinance.app.ui.common.ChartIcon
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.EyeOffIcon
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.REDUCED_MOTION_DURATION_MS
import com.ezfinance.app.ui.common.WalletIcon
import com.ezfinance.app.ui.common.symbolMoney
import com.ezfinance.app.ui.theme.DensityMode
import com.ezfinance.app.ui.theme.LocalAppColors
import com.ezfinance.app.ui.theme.LocalIsDarkTheme
import com.ezfinance.app.ui.theme.LocalReduceMotion
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.PaletteTokens
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.parseDensityMode
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch

private val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

private fun paletteLabel(palette: Palette): String = when (palette) {
    Palette.FOREST -> "Forest"
    Palette.FROST -> "Frost"
    Palette.LAVA -> "Lava"
    Palette.SPACE -> "Space"
    Palette.CYBER -> "Cyber"
    Palette.AURORA -> "Aurora"
}

/**
 * Full-bleed animated multi-step onboarding flow (DESIGN-RULES v2):
 * 5 focused steps — Welcome, Currency & Profile, Appearance & Density (live preview),
 * First Wallet (optional), and Ready — with a persistent Skip button on every step
 * and smooth spring/slide transitions respecting LocalReduceMotion.
 */
@Composable
fun OnboardingScreen(
    themePrefs: ThemePreferences,
    privacyEnabled: Boolean,
    onSelectPalette: (Palette) -> Unit,
    onSelectMode: (ThemeMode) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onSelectDensity: (DensityMode) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onSaveProfileAndFormat: (displayName: String, format: FormatPreferences) -> Unit,
    onComplete: (startTour: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()

    var step by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }
    var displayName by rememberSaveable { mutableStateOf(themePrefs.displayName) }
    var selectedCurrency by rememberSaveable {
        mutableStateOf(themePrefs.defaultCurrency.ifBlank { "INR" })
    }
    var selectedLocale by rememberSaveable {
        mutableStateOf(
            OnboardingPresets.currencies.firstOrNull { it.code == selectedCurrency }?.defaultLocale
                ?: themePrefs.numberLocale,
        )
    }

    // Starter wallet form state
    var walletType by rememberSaveable { mutableStateOf(OnboardingPresets.walletTypes.first().type) }
    var walletName by rememberSaveable { mutableStateOf(OnboardingPresets.walletTypes.first().suggestedName) }
    var walletOpening by rememberSaveable { mutableStateOf("") }
    var walletError by remember { mutableStateOf<String?>(null) }
    var isSavingWallet by remember { mutableStateOf(false) }
    var walletCreatedName by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = !step.isFirst) { step = step.previous() }

    Box(
        modifier
            .fillMaxSize()
            .background(scheme.background)
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colors.accent.copy(alpha = 0.12f),
                        Color.Transparent,
                    ),
                    radius = 900f,
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            // Top bar: Back (if step > 0) · Animated step progress pills · Skip
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!step.isFirst) {
                    IconButton(
                        onClick = { step = step.previous() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("onboarding_back_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Previous step",
                            tint = scheme.onSurface,
                        )
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }

                // Animated step progress indicator
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OnboardingStep.entries.forEach { item ->
                        val active = item.index == step.index
                        val done = item.index < step.index
                        val pillWidth by animateDpAsState(
                            targetValue = if (active) 26.dp else 8.dp,
                            animationSpec = if (reduceMotion) tween(REDUCED_MOTION_DURATION_MS)
                            else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                            label = "onboarding-pill-${item.index}",
                        )
                        Box(
                            Modifier
                                .height(6.dp)
                                .width(pillWidth)
                                .clip(Capsule())
                                .background(
                                    when {
                                        active -> colors.accent
                                        done -> colors.accent.copy(alpha = 0.45f)
                                        else -> scheme.outlineVariant
                                    },
                                ),
                        )
                    }
                }

                TextButton(
                    onClick = {
                        onSaveProfileAndFormat(
                            displayName,
                            FormatPreferences(
                                defaultCurrency = selectedCurrency,
                                numberLocale = selectedLocale,
                                dateFormat = themePrefs.dateFormat,
                                weekStart = themePrefs.weekStart,
                                timezone = themePrefs.timezone,
                            ),
                        )
                        onComplete(false)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_skip_button"),
                ) {
                    Text("Skip", fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                }
            }

            // Animated horizontal step transitions
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val forward = targetState.index >= initialState.index
                    if (reduceMotion) {
                        fadeIn(tween(REDUCED_MOTION_DURATION_MS)) togetherWith
                            fadeOut(tween(REDUCED_MOTION_DURATION_MS))
                    } else {
                        val enter = slideInHorizontally(
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
                            initialOffsetX = { if (forward) it / 3 else -it / 3 },
                        ) + fadeIn(tween(220))
                        val exit = slideOutHorizontally(
                            animationSpec = tween(180),
                            targetOffsetX = { if (forward) -it / 4 else it / 4 },
                        ) + fadeOut(tween(150))
                        enter togetherWith exit
                    }
                },
                label = "onboarding-step-content",
            ) { currentStep ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp, bottom = 20.dp),
                ) {
                    when (currentStep) {
                        OnboardingStep.WELCOME -> WelcomeStepContent()
                        OnboardingStep.PROFILE_CURRENCY -> CurrencyStepContent(
                            displayName = displayName,
                            onNameChange = { displayName = it },
                            selectedCurrency = selectedCurrency,
                            selectedLocale = selectedLocale,
                            onSelectCurrency = { preset ->
                                selectedCurrency = preset.code
                                selectedLocale = preset.defaultLocale
                            },
                        )
                        OnboardingStep.APPEARANCE -> AppearanceStepContent(
                            themePrefs = themePrefs,
                            onSelectPalette = onSelectPalette,
                            onSelectMode = onSelectMode,
                            onToggleAmoled = onToggleAmoled,
                            onSelectDensity = onSelectDensity,
                        )
                        OnboardingStep.FIRST_WALLET -> WalletStepContent(
                            currency = selectedCurrency,
                            walletType = walletType,
                            walletName = walletName,
                            walletOpening = walletOpening,
                            walletError = walletError,
                            createdName = walletCreatedName,
                            onSelectType = { preset ->
                                walletType = preset.type
                                if (walletName.isBlank() || OnboardingPresets.walletTypes.any { it.suggestedName == walletName }) {
                                    walletName = preset.suggestedName
                                }
                                walletError = null
                            },
                            onNameChange = { walletName = it; walletError = null },
                            onOpeningChange = { walletOpening = it; walletError = null },
                        )
                        OnboardingStep.READY -> ReadyStepContent(
                            displayName = displayName,
                            currency = selectedCurrency,
                            walletCreatedName = walletCreatedName,
                            privacyEnabled = privacyEnabled,
                            onTogglePrivacy = onTogglePrivacy,
                        )
                    }
                }
            }

            // Bottom action bar
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (step) {
                    OnboardingStep.WELCOME -> {
                        EZButton(
                            text = "Get started",
                            onClick = { step = step.next() },
                            modifier = Modifier.testTag("onboarding_next_button"),
                        )
                    }

                    OnboardingStep.PROFILE_CURRENCY -> {
                        EZButton(
                            text = "Continue",
                            onClick = {
                                onSaveProfileAndFormat(
                                    displayName,
                                    FormatPreferences(
                                        defaultCurrency = selectedCurrency,
                                        numberLocale = selectedLocale,
                                        dateFormat = themePrefs.dateFormat,
                                        weekStart = themePrefs.weekStart,
                                        timezone = themePrefs.timezone,
                                    ),
                                )
                                step = step.next()
                            },
                            modifier = Modifier.testTag("onboarding_next_button"),
                        )
                    }

                    OnboardingStep.APPEARANCE -> {
                        EZButton(
                            text = "Looks great",
                            onClick = { step = step.next() },
                            modifier = Modifier.testTag("onboarding_next_button"),
                        )
                    }

                    OnboardingStep.FIRST_WALLET -> {
                        if (walletCreatedName != null) {
                            EZButton(
                                text = "Continue",
                                onClick = { step = step.next() },
                                modifier = Modifier.testTag("onboarding_next_button"),
                            )
                        } else {
                            EZButton(
                                text = if (isSavingWallet) "Saving wallet…" else "Save wallet & continue",
                                enabled = !isSavingWallet,
                                onClick = {
                                    val opening = parseOpeningBalance(walletOpening)
                                    if (walletName.isBlank()) {
                                        walletError = "Enter a wallet name or tap Skip for now"
                                        return@EZButton
                                    }
                                    if (opening == null) {
                                        walletError = "Enter a valid opening amount"
                                        return@EZButton
                                    }
                                    scope.launch {
                                        isSavingWallet = true
                                        walletError = null
                                        val result = AccountsRepository().create(
                                            AccountInput(
                                                name = walletName.trim(),
                                                type = walletType,
                                                currency = selectedCurrency,
                                                openingBalance = opening,
                                            ),
                                        )
                                        isSavingWallet = false
                                        result.onSuccess {
                                            walletCreatedName = it.name
                                            step = step.next()
                                        }.onFailure {
                                            // Keep onboarding frictionless even if offline / session not ready
                                            walletError = "Couldn't save right now — you can add wallets anytime in Accounts."
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("onboarding_save_wallet_button"),
                            )
                            TextButton(
                                onClick = { step = step.next() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_skip_wallet_button"),
                            ) {
                                Text("Skip for now", color = scheme.onSurfaceVariant)
                            }
                        }
                    }

                    OnboardingStep.READY -> {
                        EZButton(
                            text = "Take a quick tour",
                            onClick = { onComplete(true) },
                            modifier = Modifier.testTag("onboarding_start_tour_button"),
                        )
                        TextButton(
                            onClick = { onComplete(false) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_go_home_button"),
                        ) {
                            Text("Go straight to Home", color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent() {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = LocalReduceMotion.current

    val pulseScale = if (reduceMotion) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "onboarding-hero-pulse")
        infinite.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.04f,
            animationSpec = infiniteRepeatable(
                animation = tween(2000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "halo-scale",
        ).value
    }

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        // Breathing concentric hero emblem
        Box(
            Modifier
                .size(124.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.28f),
                            colors.accentSoft.copy(alpha = 0.50f),
                            Color.Transparent,
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(scheme.surface)
                    .border(1.5.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(26.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "EZfinance logo",
                    modifier = Modifier.size(66.dp),
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            "Your money, calm and clear",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Track wallets, budgets, goals, bills, and shared balances in one clean workspace — set up in under a minute.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(26.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FeaturePillarCard(
                icon = WalletIcon,
                title = "Everything in one Home feed",
                subtitle = "Expenses, income, transfers, IOUs, and splits with customizable widgets.",
            )
            FeaturePillarCard(
                icon = EyeOffIcon,
                title = "Private by default",
                subtitle = "1-tap Privacy masking, PIN lock, and full control over optional Supabase cloud sync.",
            )
            FeaturePillarCard(
                icon = ChartIcon,
                title = "Built for clarity",
                subtitle = "Tabular numerals, green inflows, neutral outflows, and zero clutter.",
            )
        }
    }
}

@Composable
private fun FeaturePillarCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrencyStepContent(
    displayName: String,
    onNameChange: (String) -> Unit,
    selectedCurrency: String,
    selectedLocale: String,
    onSelectCurrency: (CurrencyPreset) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val previewPrefs = remember(selectedCurrency, selectedLocale) {
        FormatPreferences(defaultCurrency = selectedCurrency, numberLocale = selectedLocale)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(
                "Choose your base currency",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Used across your wallets, budgets, and goals. Shared groups can still use their own currency.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        EZField(
            label = "Your name (optional)",
            value = displayName,
            onValueChange = onNameChange,
            modifier = Modifier.testTag("onboarding_name_field"),
        )

        // Live tabular preview card
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Amount preview", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    symbolMoney(mapOf(selectedCurrency to 125480.50), previewPrefs),
                    style = TabularStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                    color = scheme.onSurface,
                )
            }
            Box(
                Modifier
                    .clip(Capsule())
                    .background(colors.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(selectedCurrency, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.accent)
            }
        }

        Text("Pick a currency", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OnboardingPresets.currencies.forEach { preset ->
                val active = preset.code == selectedCurrency
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) colors.accent else scheme.surface)
                        .border(1.dp, if (active) colors.accent else scheme.outlineVariant, RoundedCornerShape(14.dp))
                        .clickable { onSelectCurrency(preset) }
                        .testTag("onboarding_currency_${preset.code}")
                        .semantics { selected = active }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        preset.symbol,
                        fontWeight = FontWeight.Bold,
                        color = if (active) scheme.onPrimary else colors.accent,
                    )
                    Text(
                        preset.code,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceStepContent(
    themePrefs: ThemePreferences,
    onSelectPalette: (Palette) -> Unit,
    onSelectMode: (ThemeMode) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onSelectDensity: (DensityMode) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val dark = LocalIsDarkTheme.current
    val currentDensity = parseDensityMode(themePrefs.densityMode)

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(
                "Make it feel like yours",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Changes apply live right now. You can adjust any of these anytime from the sidebar or Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        // Live Mini-Card Preview
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(20.dp))
                .padding(if (currentDensity == DensityMode.COMPACT) 12.dp else 16.dp),
        ) {
            Text("Live preview", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                "₹42,850.00",
                style = TabularStyle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.success.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text("+₹18,000", style = TabularStyle.copy(fontWeight = FontWeight.Bold), color = colors.success)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.surfaceVariant.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text("−₹4,220", style = TabularStyle.copy(fontWeight = FontWeight.Bold), color = scheme.onSurface)
                }
            }
        }

        // 6 Palettes grid (2 rows of 3)
        val onboardingAccess = com.ezfinance.app.ui.feature.pro.LocalEffectiveAccess.current
        Text("Color palette", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Palette.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { palette ->
                        val swatch = PaletteTokens.get(palette, dark, false)
                        val active = themePrefs.palette == palette
                        val locked = palette != Palette.FOREST && !onboardingAccess.isPro
                        Row(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) colors.accentSoft else scheme.surface)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) colors.accent else scheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onSelectPalette(palette) }
                                .testTag("onboarding_palette_${palette.name.lowercase()}")
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(swatch.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = swatch.onAccent, modifier = Modifier.size(12.dp))
                                }
                            }
                            Text(
                                paletteLabel(palette),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (locked) {
                                Text(
                                    "Pro",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.accentStrong,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Theme Mode segmented control
        Text("Theme mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(
                ThemeMode.SYSTEM to "System",
                ThemeMode.LIGHT to "Light",
                ThemeMode.DARK to "Dark",
            ).forEach { (mode, label) ->
                val active = themePrefs.mode == mode
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelectMode(mode) }
                        .testTag("onboarding_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (dark) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surface)
                    .border(1.dp, scheme.outlineVariant, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Pure black AMOLED", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    Text("True black background & sidebar drawer", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
                Switch(
                    checked = themePrefs.amoled,
                    onCheckedChange = onToggleAmoled,
                    modifier = Modifier.testTag("onboarding_amoled_toggle"),
                )
            }
        }

        // Density toggle
        Text("Layout density", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DensityMode.entries.forEach { mode ->
                val active = currentDensity == mode
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) colors.accent else Color.Transparent)
                        .clickable { onSelectDensity(mode) }
                        .testTag("onboarding_density_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        mode.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletStepContent(
    currency: String,
    walletType: String,
    walletName: String,
    walletOpening: String,
    walletError: String?,
    createdName: String?,
    onSelectType: (WalletTypePreset) -> Unit,
    onNameChange: (String) -> Unit,
    onOpeningChange: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(
                "Add your first wallet",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Optional — start tracking your real balance right away, or skip and add wallets later in Accounts.",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        if (createdName != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.success.copy(alpha = 0.12f))
                    .border(1.dp, colors.success.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = colors.success)
                Spacer(Modifier.width(10.dp))
                Text(
                    "\"$createdName\" added in $currency",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
            }
            return
        }

        Text("Wallet type", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OnboardingPresets.walletTypes.forEach { preset ->
                val active = preset.type == walletType
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(Capsule())
                        .background(if (active) colors.accent else scheme.surface)
                        .border(1.dp, if (active) colors.accent else scheme.outlineVariant, Capsule())
                        .clickable { onSelectType(preset) }
                        .testTag("onboarding_wallet_type_${preset.type}")
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                    )
                }
            }
        }

        EZField(
            label = "Wallet name",
            value = walletName,
            onValueChange = onNameChange,
            error = walletError,
            modifier = Modifier.testTag("onboarding_wallet_name_field"),
        )

        EZField(
            label = "Opening balance ($currency, optional)",
            value = walletOpening,
            onValueChange = onOpeningChange,
            modifier = Modifier.testTag("onboarding_wallet_opening_field"),
        )
    }
}

@Composable
private fun ReadyStepContent(
    displayName: String,
    currency: String,
    walletCreatedName: String?,
    privacyEnabled: Boolean,
    onTogglePrivacy: (Boolean) -> Unit,
) {
    val colors = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val greeting = if (displayName.isNotBlank()) "You're all set, ${displayName.trim()}" else "You're all set"

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.success.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(30.dp))
        }

        Column {
            Text(
                greeting,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Base currency set to $currency" +
                    (if (walletCreatedName != null) " · \"$walletCreatedName\" ready." else "."),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }

        // Privacy quick preference
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Start in Privacy mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Text("Mask balances until you tap the eye icon", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
            Switch(
                checked = privacyEnabled,
                onCheckedChange = onTogglePrivacy,
                modifier = Modifier.testTag("onboarding_privacy_toggle"),
            )
        }

        // Transparent note on optional online modules
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.accentSoft.copy(alpha = 0.55f))
                .border(1.dp, colors.accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Optional online features",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Supabase sync, multi-user Split Groups, and Munim AI are always under your control in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}
