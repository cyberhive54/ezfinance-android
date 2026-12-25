package com.ezfinance.app.ui.feature.settings

import android.hardware.biometrics.BiometricManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.AppleSectionHeader
import com.ezfinance.app.ui.common.AppleSegmentedControl
import com.ezfinance.app.ui.common.AppleStatusPill
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

private val LOCK_TIMEOUTS = listOf(0, 1, 5, 15)

private fun timeoutLabel(minutes: Int): String = when (minutes) {
    0 -> "Now"
    1 -> "1 min"
    5 -> "5 min"
    else -> "15 min"
}

/** True when the device has an enrolled fingerprint or face biometric ready to authenticate. */
fun biometricAvailable(context: android.content.Context): Boolean = runCatching {
    val manager = context.getSystemService(BiometricManager::class.java) ?: return false
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
}.getOrDefault(false)

private enum class PinOverlayFlow {
    NONE,
    CREATE_ENTER,
    CREATE_CONFIRM,
    CREATE_QUESTIONS,
    CHANGE_VERIFY_CURRENT,
    CHANGE_VERIFY_QUESTIONS,
    CHANGE_ENTER_NEW,
    CHANGE_CONFIRM_NEW,
    DISABLE_VERIFY_CURRENT,
    DISABLE_VERIFY_QUESTIONS,
    UPDATE_QUESTIONS_VERIFY_PIN,
    UPDATE_QUESTIONS_SETUP,
}

/**
 * Privacy & Lock sub-screen:
 * - Full-screen LockScreen keypad flow for Create PIN (4/6 digits, default 6),
 *   Change PIN (no biometric allowed; current PIN or 2 security questions), and Turn Off PIN.
 * - Face + Fingerprint unlock toggle showing strictly "Biometric not enabled" when unavailable.
 */
@Composable
fun PrivacySettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PrivacyStore(context) }
    val prefs by store.preferences.collectAsState(PrivacyPrefs())
    val sound = rememberFeedbackSound()
    val biometricOk = remember(context) { biometricAvailable(context) }

    var flow by remember { mutableStateOf(PinOverlayFlow.NONE) }
    var chosenLength by remember { mutableIntStateOf(6) }
    var entered by remember { mutableStateOf("") }
    var draftNewPin by remember { mutableStateOf("") }
    var overlayError by remember { mutableStateOf<String?>(null) }
    var successBanner by remember { mutableStateOf<Pair<String, String>?>(null) }
    var inlineNotice by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }

    fun resetOverlay() {
        flow = PinOverlayFlow.NONE
        entered = ""
        draftNewPin = ""
        overlayError = null
    }

    suspend fun shakeKeypad() {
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

    SettingsList(modifier) {
        item { AppleSectionHeader(title = "Privacy mode") }
        item {
            SettingsInsetCard {
                Text(
                    "Mask all amounts across Home, wallets, transactions, ledger and reports.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    "Hide balances",
                    prefs.privacyModeEnabled,
                    subtitle = "Toggle off anytime to reveal amounts",
                ) { scope.launch { store.setPrivacyModeEnabled(it) } }
            }
        }

        item { AppleSectionHeader(title = "PIN lock & security questions") }
        item {
            SettingsInsetCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (prefs.pinEnabled) "PIN lock is active" else "PIN lock is off",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    AppleStatusPill(
                        text = if (prefs.pinEnabled) "${prefs.pinLength}-digit" else "Off",
                        color = if (prefs.pinEnabled) colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        backgroundColor = if (prefs.pinEnabled) {
                            colors.success.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Protected lock stored only on this phone. Forgetting your PIN without security recovery wipes all app data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                if (!prefs.pinEnabled) {
                    EZButton(
                        text = "Set up PIN lock",
                        onClick = {
                            chosenLength = 6
                            entered = ""
                            draftNewPin = ""
                            overlayError = null
                            inlineNotice = null
                            flow = PinOverlayFlow.CREATE_ENTER
                        },
                        modifier = Modifier.testTag("setup_pin_button"),
                    )
                } else {
                    EZButton(
                        text = "Change PIN",
                        onClick = {
                            entered = ""
                            draftNewPin = ""
                            chosenLength = 6
                            overlayError = null
                            inlineNotice = null
                            flow = PinOverlayFlow.CHANGE_VERIFY_CURRENT
                        },
                        modifier = Modifier.testTag("change_pin_button"),
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleSecondaryButton(
                        text = if (prefs.hasSecurityQuestions) {
                            "Update security questions (${prefs.securityQuestions.size} set)"
                        } else {
                            "Set up security questions"
                        },
                        onClick = {
                            entered = ""
                            overlayError = null
                            inlineNotice = null
                            flow = PinOverlayFlow.UPDATE_QUESTIONS_VERIFY_PIN
                        },
                        modifier = Modifier.testTag("manage_security_questions_button"),
                    )
                    Spacer(Modifier.height(8.dp))
                    AppleDestructiveButton(
                        text = "Turn off PIN lock",
                        outlined = true,
                        onClick = {
                            entered = ""
                            overlayError = null
                            inlineNotice = null
                            flow = PinOverlayFlow.DISABLE_VERIFY_CURRENT
                        },
                        modifier = Modifier.testTag("disable_pin_button"),
                    )
                }

                inlineNotice?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        item { AppleSectionHeader(title = "Lock timing & biometrics") }
        item {
            SettingsInsetCard {
                SettingsControlRow(
                    label = "Require PIN",
                    subtitle = "Immediately locks when switching apps, or allow a short grace window.",
                ) {
                    AppleSegmentedControl(
                        options = LOCK_TIMEOUTS,
                        selected = prefs.lockTimeoutMinutes,
                        onSelect = { scope.launch { store.setLockTimeoutMinutes(it) } },
                        label = { timeoutLabel(it) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Biometric unlock",
                    checked = prefs.biometricEnabled && prefs.pinEnabled && biometricOk,
                    subtitle = when {
                        !biometricOk -> "Biometric not enabled"
                        prefs.pinEnabled -> "Unlock with face or fingerprint. Not allowed for changing PIN."
                        else -> "Set a PIN above first"
                    },
                ) { desired ->
                    inlineNotice = null
                    when {
                        !biometricOk -> {
                            inlineNotice = "Biometric not enabled"
                            sound(FeedbackSound.Error)
                        }
                        !prefs.pinEnabled -> {
                            inlineNotice = "Set up a PIN lock first."
                            sound(FeedbackSound.Error)
                        }
                        else -> scope.launch { store.setBiometricEnabled(desired) }
                    }
                }
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                ToggleRow(
                    label = "Block screenshots on lock screens",
                    checked = prefs.screenshotBlockEnabled,
                    subtitle = "Prevents captures on PIN entry screens only",
                ) { scope.launch { store.setScreenshotBlockEnabled(it) } }
            }
        }
    }

    // Full-screen PIN & Security Questions flows rendered cleanly over Settings
    if (flow != PinOverlayFlow.NONE) {
        Dialog(
            onDismissRequest = { resetOverlay() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler { resetOverlay() }
            Box(Modifier.fillMaxSize()) {
                when (flow) {
                    PinOverlayFlow.CREATE_ENTER -> PinKeypadSurface(
                        title = "Create PIN",
                        subtitle = "Enter a new $chosenLength-digit PIN to lock EZfinance.",
                        pinLength = chosenLength,
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        allowLengthToggle = true,
                        onSelectLength = { len ->
                            chosenLength = len
                            entered = ""
                            overlayError = null
                        },
                        onDigit = { digit ->
                            overlayError = null
                            if (entered.length < chosenLength) {
                                entered += digit
                                if (entered.length == chosenLength) {
                                    draftNewPin = entered
                                    entered = ""
                                    flow = PinOverlayFlow.CREATE_CONFIRM
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Cancel",
                        onTopLeadingAction = { resetOverlay() },
                    )

                    PinOverlayFlow.CREATE_CONFIRM -> PinKeypadSurface(
                        title = "Confirm PIN",
                        subtitle = "Re-enter your $chosenLength-digit PIN to confirm.",
                        pinLength = chosenLength,
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        onDigit = { digit ->
                            overlayError = null
                            if (entered.length < chosenLength) {
                                entered += digit
                                if (entered.length == chosenLength) {
                                    if (entered == draftNewPin) {
                                        if (prefs.hasSecurityQuestions) {
                                            scope.launch {
                                                store.setPin(draftNewPin)
                                                sound(FeedbackSound.Success)
                                                resetOverlay()
                                                successBanner = "PIN lock enabled" to
                                                    "Your $chosenLength-digit PIN is active."
                                            }
                                        } else {
                                            entered = ""
                                            flow = PinOverlayFlow.CREATE_QUESTIONS
                                        }
                                    } else {
                                        entered = ""
                                        overlayError = "PINs do not match. Try again."
                                        sound(FeedbackSound.Error)
                                        scope.launch { shakeKeypad() }
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Back",
                        onTopLeadingAction = {
                            entered = ""
                            draftNewPin = ""
                            overlayError = null
                            flow = PinOverlayFlow.CREATE_ENTER
                        },
                    )

                    PinOverlayFlow.CREATE_QUESTIONS -> SecurityQuestionsSetupOverlay(
                        onSave = { pairs ->
                            scope.launch {
                                store.setPin(draftNewPin)
                                store.setSecurityQuestions(pairs)
                                sound(FeedbackSound.Success)
                                val len = draftNewPin.length
                                resetOverlay()
                                successBanner = "PIN lock enabled" to
                                    "Your $len-digit PIN and 3 recovery security questions are saved."
                            }
                        },
                        onCancel = { resetOverlay() },
                    )

                    PinOverlayFlow.CHANGE_VERIFY_CURRENT -> PinKeypadSurface(
                        title = "Enter current PIN",
                        subtitle = "Verify your current ${prefs.pinLength}-digit PIN to change it.",
                        pinLength = prefs.pinLength.coerceIn(4, 6),
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        onDigit = { digit ->
                            overlayError = null
                            val curLen = prefs.pinLength.coerceIn(4, 6)
                            if (entered.length < curLen) {
                                entered += digit
                                if (entered.length == curLen) {
                                    val candidate = entered
                                    scope.launch {
                                        if (store.verifyPin(candidate)) {
                                            entered = ""
                                            draftNewPin = ""
                                            chosenLength = 6
                                            sound(FeedbackSound.Tick)
                                            flow = PinOverlayFlow.CHANGE_ENTER_NEW
                                        } else {
                                            entered = ""
                                            overlayError = "Incorrect current PIN."
                                            sound(FeedbackSound.Error)
                                            shakeKeypad()
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Cancel",
                        onTopLeadingAction = { resetOverlay() },
                        footerActionLabel = if (prefs.hasSecurityQuestions) {
                            "Forgot current PIN? Use security questions"
                        } else null,
                        onFooterAction = if (prefs.hasSecurityQuestions) {
                            {
                                entered = ""
                                overlayError = null
                                flow = PinOverlayFlow.CHANGE_VERIFY_QUESTIONS
                            }
                        } else null,
                        footerHint = "Biometric unlock is not allowed when changing your PIN.",
                    )

                    PinOverlayFlow.CHANGE_VERIFY_QUESTIONS -> SecurityQuestionsVerifyOverlay(
                        entries = prefs.securityQuestions,
                        title = "Verify security questions",
                        subtitle = "Answer at least 2 of your security questions correctly to choose a new PIN.",
                        onVerified = {
                            entered = ""
                            draftNewPin = ""
                            chosenLength = 6
                            overlayError = null
                            flow = PinOverlayFlow.CHANGE_ENTER_NEW
                        },
                        onCancel = {
                            entered = ""
                            overlayError = null
                            flow = PinOverlayFlow.CHANGE_VERIFY_CURRENT
                        },
                    )

                    PinOverlayFlow.CHANGE_ENTER_NEW -> PinKeypadSurface(
                        title = "New PIN",
                        subtitle = "Enter your new $chosenLength-digit PIN.",
                        pinLength = chosenLength,
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        allowLengthToggle = true,
                        onSelectLength = { len ->
                            chosenLength = len
                            entered = ""
                            overlayError = null
                        },
                        onDigit = { digit ->
                            overlayError = null
                            if (entered.length < chosenLength) {
                                entered += digit
                                if (entered.length == chosenLength) {
                                    draftNewPin = entered
                                    entered = ""
                                    flow = PinOverlayFlow.CHANGE_CONFIRM_NEW
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Cancel",
                        onTopLeadingAction = { resetOverlay() },
                    )

                    PinOverlayFlow.CHANGE_CONFIRM_NEW -> PinKeypadSurface(
                        title = "Confirm new PIN",
                        subtitle = "Re-enter your new $chosenLength-digit PIN.",
                        pinLength = chosenLength,
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        onDigit = { digit ->
                            overlayError = null
                            if (entered.length < chosenLength) {
                                entered += digit
                                if (entered.length == chosenLength) {
                                    if (entered == draftNewPin) {
                                        scope.launch {
                                            store.setPin(draftNewPin)
                                            sound(FeedbackSound.Success)
                                            val len = draftNewPin.length
                                            resetOverlay()
                                            successBanner = "PIN updated" to
                                                "Your new $len-digit PIN is now active."
                                        }
                                    } else {
                                        entered = ""
                                        overlayError = "New PINs do not match. Try again."
                                        sound(FeedbackSound.Error)
                                        scope.launch { shakeKeypad() }
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Back",
                        onTopLeadingAction = {
                            entered = ""
                            draftNewPin = ""
                            overlayError = null
                            flow = PinOverlayFlow.CHANGE_ENTER_NEW
                        },
                    )

                    PinOverlayFlow.DISABLE_VERIFY_CURRENT -> PinKeypadSurface(
                        title = "Turn off PIN lock",
                        subtitle = "Enter your current ${prefs.pinLength}-digit PIN to turn off lock.",
                        pinLength = prefs.pinLength.coerceIn(4, 6),
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        onDigit = { digit ->
                            overlayError = null
                            val curLen = prefs.pinLength.coerceIn(4, 6)
                            if (entered.length < curLen) {
                                entered += digit
                                if (entered.length == curLen) {
                                    val candidate = entered
                                    scope.launch {
                                        if (store.verifyPin(candidate)) {
                                            store.setPinEnabled(false)
                                            store.setBiometricEnabled(false)
                                            sound(FeedbackSound.Success)
                                            resetOverlay()
                                            successBanner = "PIN lock turned off" to
                                                "App lock and biometric unlock are now disabled."
                                        } else {
                                            entered = ""
                                            overlayError = "Incorrect PIN."
                                            sound(FeedbackSound.Error)
                                            shakeKeypad()
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Cancel",
                        onTopLeadingAction = { resetOverlay() },
                        footerActionLabel = if (prefs.hasSecurityQuestions) {
                            "Forgot PIN? Use security questions"
                        } else null,
                        onFooterAction = if (prefs.hasSecurityQuestions) {
                            {
                                entered = ""
                                overlayError = null
                                flow = PinOverlayFlow.DISABLE_VERIFY_QUESTIONS
                            }
                        } else null,
                    )

                    PinOverlayFlow.DISABLE_VERIFY_QUESTIONS -> SecurityQuestionsVerifyOverlay(
                        entries = prefs.securityQuestions,
                        title = "Turn off PIN lock",
                        subtitle = "Answer at least 2 of your security questions correctly to disable PIN lock.",
                        onVerified = {
                            scope.launch {
                                store.setPinEnabled(false)
                                store.setBiometricEnabled(false)
                                sound(FeedbackSound.Success)
                                resetOverlay()
                                successBanner = "PIN lock turned off" to
                                    "App lock and biometric unlock are now disabled."
                            }
                        },
                        onCancel = {
                            entered = ""
                            overlayError = null
                            flow = PinOverlayFlow.DISABLE_VERIFY_CURRENT
                        },
                    )

                    PinOverlayFlow.UPDATE_QUESTIONS_VERIFY_PIN -> PinKeypadSurface(
                        title = "Verify PIN",
                        subtitle = "Enter your current ${prefs.pinLength}-digit PIN to manage security questions.",
                        pinLength = prefs.pinLength.coerceIn(4, 6),
                        entered = entered,
                        error = overlayError,
                        shakeOffsetX = shake.value,
                        onDigit = { digit ->
                            overlayError = null
                            val curLen = prefs.pinLength.coerceIn(4, 6)
                            if (entered.length < curLen) {
                                entered += digit
                                if (entered.length == curLen) {
                                    val candidate = entered
                                    scope.launch {
                                        if (store.verifyPin(candidate)) {
                                            entered = ""
                                            sound(FeedbackSound.Tick)
                                            flow = PinOverlayFlow.UPDATE_QUESTIONS_SETUP
                                        } else {
                                            entered = ""
                                            overlayError = "Incorrect PIN."
                                            sound(FeedbackSound.Error)
                                            shakeKeypad()
                                        }
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) },
                        topLeadingActionLabel = "Cancel",
                        onTopLeadingAction = { resetOverlay() },
                    )

                    PinOverlayFlow.UPDATE_QUESTIONS_SETUP -> SecurityQuestionsSetupOverlay(
                        onSave = { pairs ->
                            scope.launch {
                                store.setSecurityQuestions(pairs)
                                sound(FeedbackSound.Success)
                                resetOverlay()
                                successBanner = "Security questions saved" to
                                    "Your 3 recovery security questions are updated."
                            }
                        },
                        onCancel = { resetOverlay() },
                    )

                    PinOverlayFlow.NONE -> Unit
                }
            }
        }
    }

    successBanner?.let { (title, message) ->
        PinFlowSuccessModal(
            title = title,
            message = message,
            onDone = { successBanner = null },
        )
    }
}
