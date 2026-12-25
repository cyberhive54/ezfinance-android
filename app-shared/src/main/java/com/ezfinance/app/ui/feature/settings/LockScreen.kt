package com.ezfinance.app.ui.feature.settings

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.ezfinance.app.data.LOCKOUT_COOLDOWN_MS
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.ui.common.AppleConfirmModal
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleTnumStyle
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.GlassDialog
import com.ezfinance.app.ui.common.LockIcon
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Reusable full-screen Apple-styled PIN keypad used by Unlock, Create, Change, and Turn Off flows. */
@Composable
fun PinKeypadSurface(
    title: String,
    subtitle: String,
    pinLength: Int,
    entered: String,
    error: String?,
    shakeOffsetX: Float = 0f,
    coolingDown: Boolean = false,
    allowLengthToggle: Boolean = false,
    onSelectLength: ((Int) -> Unit)? = null,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    topLeadingActionLabel: String? = null,
    onTopLeadingAction: (() -> Unit)? = null,
    biometricButtonLabel: String? = null,
    onBiometricClick: (() -> Unit)? = null,
    footerActionLabel: String? = null,
    onFooterAction: (() -> Unit)? = null,
    footerHint: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        if (topLeadingActionLabel != null && onTopLeadingAction != null) {
            Pressable(
                onClick = onTopLeadingAction,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    topLeadingActionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(22.dp))
            AppleIconBadge(
                icon = LockIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 60.dp,
                iconSize = 26.dp,
                cornerRadius = 18.dp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (allowLengthToggle && onSelectLength != null) {
                Spacer(Modifier.height(14.dp))
                AppleSegmentedControl(
                    options = listOf(6, 4),
                    selected = pinLength,
                    onSelect = onSelectLength,
                    label = { "$it-digit PIN" },
                    modifier = Modifier.fillMaxWidth(0.76f),
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                Modifier
                    .offset { IntOffset(shakeOffsetX.roundToInt(), 0) }
                    .clearAndSetSemantics {
                        contentDescription = "${entered.length} of $pinLength digits entered"
                    },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                repeat(pinLength) { index ->
                    val filled = index < entered.length
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (filled) colors.accentStrong else ColorTransparentSurface())
                            .border(
                                width = 1.5.dp,
                                color = if (filled) colors.accentStrong else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape,
                            ),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = error ?: " ",
                style = MaterialTheme.typography.bodyMedium.merge(AppleTnumStyle),
                color = colors.destructive,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .heightIn(min = 22.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(10.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "back"),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.alpha(if (coolingDown) 0.4f else 1f),
            ) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { key ->
                            Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
                                if (key.isNotEmpty()) {
                                    Pressable(
                                        onClick = {
                                            if (key == "back") onBackspace() else onDigit(key)
                                        },
                                        enabled = !coolingDown,
                                        modifier = if (key == "back") {
                                            Modifier.semantics { contentDescription = "Backspace" }
                                        } else {
                                            Modifier
                                        },
                                    ) {
                                        Box(
                                            Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface)
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                                    CircleShape,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                if (key == "back") "⌫" else key,
                                                fontSize = if (key == "back") 22.sp else 26.sp,
                                                lineHeight = 30.sp,
                                                fontWeight = FontWeight.Medium,
                                                style = AppleTnumStyle,
                                                modifier = if (key == "back") Modifier.clearAndSetSemantics {} else Modifier,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (biometricButtonLabel != null && onBiometricClick != null) {
                Spacer(Modifier.height(16.dp))
                AppleSecondaryButton(
                    text = biometricButtonLabel,
                    onClick = onBiometricClick,
                    modifier = Modifier.fillMaxWidth(0.72f),
                )
            }

            Spacer(Modifier.weight(1f))
            if (footerActionLabel != null && onFooterAction != null) {
                Pressable(onClick = onFooterAction) {
                    Text(
                        footerActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            if (!footerHint.isNullOrBlank()) {
                Text(
                    footerHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Unlock gate shown over the whole app when PIN lock is on.
 * - Supports Face Unlock & Fingerprint when enabled.
 * - Forgot PIN opens Security Questions recovery (2 correct answers → reset PIN, keeps data)
 *   or Full App Data Wipe confirmation (erases all local data).
 */
@Composable
fun LockScreen(
    prefs: PrivacyPrefs,
    onUnlocked: () -> Unit,
    onWipeAllData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PrivacyStore(context) }
    val sound = rememberFeedbackSound()
    val targetLength = prefs.pinLength.coerceIn(4, 6)

    var entered by remember { mutableStateOf("") }
    var cooldownUntil by remember(prefs.pinCooldownUntilMs) {
        mutableStateOf(prefs.pinCooldownUntilMs)
    }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var error by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }

    // Forgot PIN recovery sub-states:
    // "pin" -> normal unlock keypad
    // "questions" -> answer 2 security questions
    // "reset_new" -> choose new PIN (4 or 6 digits, default 6)
    // "reset_confirm" -> confirm new PIN
    // "reset_success" -> confirmation modal -> unlock
    var mode by remember { mutableStateOf("pin") }
    var resetPinLength by remember { mutableIntStateOf(6) }
    var resetNewPin by remember { mutableStateOf("") }
    var resetConfirmPin by remember { mutableStateOf("") }
    var resetError by remember { mutableStateOf<String?>(null) }
    var wipeConfirmStep by remember { mutableIntStateOf(0) } // 0=none, 1=first warn, 2=final wipe

    val biometricOk = remember(context) { biometricAvailable(context) }
    val showBiometric = prefs.biometricEnabled && biometricOk
    val coolingDown = cooldownUntil > nowMs
    val cooldownSeconds = ((cooldownUntil - nowMs + 999) / 1000).coerceAtLeast(0)

    LaunchedEffect(coolingDown, cooldownUntil) {
        if (!coolingDown) return@LaunchedEffect
        while (cooldownUntil > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(250)
        }
        nowMs = System.currentTimeMillis()
        cooldownUntil = 0L
        store.clearPinFailureState()
    }

    suspend fun triggerShake() {
        shake.animateTo(
            0f,
            animationSpec = keyframes {
                durationMillis = 400
                -14f at 0
                12f at 120
                -8f at 240
                5f at 330
                0f at 400
            },
        )
    }

    fun submitUnlockPin(pin: String) {
        scope.launch {
            if (store.verifyPin(pin)) {
                store.clearPinFailureState()
                sound(FeedbackSound.Success)
                onUnlocked()
            } else {
                entered = ""
                val next = store.recordPinFailure()
                cooldownUntil = next.cooldownUntilMs
                error = if (next.cooldownUntilMs > 0L) {
                    "Too many wrong tries. Wait ${LOCKOUT_COOLDOWN_MS / 1000} seconds."
                } else {
                    "Incorrect PIN."
                }
                sound(FeedbackSound.Error)
                triggerShake()
            }
        }
    }

    fun promptBiometric() {
        val activity = context as? Activity ?: return
        promptBiometricUnlock(
            activity = activity,
            onSuccess = {
                scope.launch { store.clearPinFailureState() }
                sound(FeedbackSound.Success)
                onUnlocked()
            },
            onError = { message -> error = message },
        )
    }

    when (mode) {
        "questions" -> {
            SecurityQuestionsVerifyOverlay(
                entries = prefs.securityQuestions,
                title = "Forgot PIN",
                subtitle = "Answer at least 2 of your security questions correctly to set a new PIN without losing your data.",
                onVerified = {
                    resetPinLength = 6
                    resetNewPin = ""
                    resetConfirmPin = ""
                    resetError = null
                    mode = "reset_new"
                },
                onCancel = { mode = "pin" },
                onWipeAllDataRequested = { wipeConfirmStep = 1 },
                modifier = modifier,
            )
        }

        "reset_new" -> {
            BackHandler { mode = "pin" }
            PinKeypadSurface(
                title = "Set new PIN",
                subtitle = "Choose a new $resetPinLength-digit PIN to regain access.",
                pinLength = resetPinLength,
                entered = resetNewPin,
                error = resetError,
                shakeOffsetX = shake.value,
                allowLengthToggle = true,
                onSelectLength = { len ->
                    resetPinLength = len
                    resetNewPin = ""
                    resetError = null
                },
                onDigit = { digit ->
                    resetError = null
                    if (resetNewPin.length < resetPinLength) {
                        resetNewPin += digit
                        if (resetNewPin.length == resetPinLength) {
                            resetConfirmPin = ""
                            mode = "reset_confirm"
                        }
                    }
                },
                onBackspace = { resetNewPin = resetNewPin.dropLast(1) },
                topLeadingActionLabel = "Cancel",
                onTopLeadingAction = { mode = "pin" },
                modifier = modifier,
            )
        }

        "reset_confirm" -> {
            BackHandler {
                resetNewPin = ""
                resetConfirmPin = ""
                mode = "reset_new"
            }
            PinKeypadSurface(
                title = "Confirm new PIN",
                subtitle = "Re-enter your new $resetPinLength-digit PIN.",
                pinLength = resetPinLength,
                entered = resetConfirmPin,
                error = resetError,
                shakeOffsetX = shake.value,
                onDigit = { digit ->
                    resetError = null
                    if (resetConfirmPin.length < resetPinLength) {
                        resetConfirmPin += digit
                        if (resetConfirmPin.length == resetPinLength) {
                            if (resetConfirmPin == resetNewPin) {
                                scope.launch {
                                    store.setPin(resetNewPin)
                                    store.clearPinFailureState()
                                    sound(FeedbackSound.Success)
                                    mode = "reset_success"
                                }
                            } else {
                                resetConfirmPin = ""
                                resetError = "PINs do not match. Try again."
                                sound(FeedbackSound.Error)
                                scope.launch { triggerShake() }
                            }
                        }
                    }
                },
                onBackspace = { resetConfirmPin = resetConfirmPin.dropLast(1) },
                topLeadingActionLabel = "Back",
                onTopLeadingAction = {
                    resetNewPin = ""
                    resetConfirmPin = ""
                    mode = "reset_new"
                },
                modifier = modifier,
            )
        }

        "reset_success" -> {
            PinFlowSuccessModal(
                title = "PIN reset complete",
                message = "Your new $resetPinLength-digit PIN is active and your local data is safe.",
                buttonLabel = "Unlock EZfinance",
                onDone = {
                    mode = "pin"
                    onUnlocked()
                },
            )
        }

        else -> {
            PinKeypadSurface(
                title = "Unlock EZfinance",
                subtitle = "Enter your $targetLength-digit PIN to continue.",
                pinLength = targetLength,
                entered = entered,
                error = if (coolingDown) "Locked for ${cooldownSeconds}s after too many tries." else error,
                shakeOffsetX = shake.value,
                coolingDown = coolingDown,
                onDigit = { digit ->
                    if (!coolingDown && entered.length < targetLength) {
                        error = null
                        entered += digit
                        if (entered.length == targetLength) submitUnlockPin(entered)
                    }
                },
                onBackspace = {
                    if (!coolingDown) {
                        error = null
                        entered = entered.dropLast(1)
                    }
                },
                biometricButtonLabel = if (showBiometric) "Use Face / Fingerprint" else null,
                onBiometricClick = if (showBiometric) { { promptBiometric() } } else null,
                footerActionLabel = "Forgot PIN?",
                onFooterAction = {
                    if (prefs.hasSecurityQuestions) {
                        mode = "questions"
                    } else {
                        wipeConfirmStep = 1
                    }
                },
                footerHint = if (prefs.hasSecurityQuestions) {
                    "Recover with security questions, or wipe local data to start fresh."
                } else {
                    "Resetting without security questions wipes all local app data."
                },
                modifier = modifier,
            )
        }
    }

    if (wipeConfirmStep == 1) {
        AppleConfirmModal(
            title = "Forgot PIN — Wipe all data?",
            message = "Forgetting your PIN without security recovery permanently erases all local wallets, transactions, budgets, goals, and settings on this device.",
            confirmLabel = "Continue to wipe",
            destructive = true,
            onConfirm = { wipeConfirmStep = 2 },
            onDismiss = { wipeConfirmStep = 0 },
        )
    }

    if (wipeConfirmStep == 2) {
        AppleConfirmModal(
            title = "Erase everything and start fresh?",
            message = "This cannot be undone. Every local record and PIN will be deleted immediately.",
            confirmLabel = "Wipe all app data",
            destructive = true,
            onConfirm = {
                wipeConfirmStep = 0
                onWipeAllData()
            },
            onDismiss = { wipeConfirmStep = 0 },
        )
    }
}

@Composable
internal fun PinFlowSuccessModal(
    title: String,
    message: String,
    buttonLabel: String = "Done",
    onDone: () -> Unit,
) {
    val colors = LocalAppColors.current
    Dialog(onDismissRequest = onDone) {
        GlassDialog(shape = RoundedCornerShape(24.dp)) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppleIconBadge(
                    icon = Icons.Filled.Check,
                    tint = colors.success,
                    containerColor = colors.success.copy(alpha = 0.16f),
                    size = 56.dp,
                    iconSize = 26.dp,
                    cornerRadius = 18.dp,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                EZButton(
                    text = buttonLabel,
                    onClick = onDone,
                    modifier = Modifier.testTag("pin_flow_success_done"),
                )
            }
        }
    }
}

@Composable
private fun ColorTransparentSurface() = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)

/**
 * Sensitive-action re-authentication modal (GlassDialog + stacked Apple buttons).
 */
@Composable
fun ReAuthDialog(
    store: PrivacyStore,
    prefs: PrivacyPrefs,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val sound = rememberFeedbackSound()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val activity = context as? Activity
    val showBiometric = prefs.biometricEnabled && activity != null && biometricAvailable(context)

    Dialog(onDismissRequest = onDismiss) {
        GlassDialog(shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "Confirm it's you",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Enter your PIN to continue.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                EZField("PIN", pin, { pin = it.filter { c -> c.isDigit() }; error = null }, password = true)
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(16.dp))
                EZButton(
                    text = if (checking) "Checking…" else "Unlock",
                    enabled = !checking,
                    onClick = {
                        checking = true
                        scope.launch {
                            val ok = store.verifyPin(pin)
                            checking = false
                            if (ok) {
                                sound(FeedbackSound.Success)
                                onSuccess()
                            } else {
                                error = "Incorrect PIN."
                                sound(FeedbackSound.Error)
                            }
                        }
                    },
                )
                if (showBiometric && activity != null) {
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = "Use Face / Fingerprint",
                        onClick = {
                            promptBiometricUnlock(
                                activity = activity,
                                onSuccess = {
                                    sound(FeedbackSound.Success)
                                    onSuccess()
                                },
                                onError = { message -> error = message },
                            )
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                AppleSecondaryButton(text = "Cancel", onClick = onDismiss)
            }
        }
    }
}

/** Triggers Android framework BiometricPrompt supporting both Face Unlock and Fingerprint. */
internal fun promptBiometricUnlock(
    activity: Activity,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
) {
    val executor = activity.mainExecutor
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    runCatching {
        val manager = activity.getSystemService(BiometricManager::class.java)
            ?: error("Biometric not enabled")
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onError("Biometric not enabled")
            return
        }
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle("Unlock EZfinance")
            .setSubtitle("Use face or fingerprint")
            .setAllowedAuthenticators(authenticators)
            .setNegativeButton("Use PIN", executor) { _, _ -> }
            .build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && errorCode != 13) {
                        onError(errString?.toString() ?: "Biometric unlock failed. Use your PIN.")
                    }
                }

                override fun onAuthenticationFailed() {}
            },
        )
    }.onFailure {
        onError("Biometric not enabled")
    }
}
