package com.ezfinance.app.ui.feature.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ezfinance.app.data.LOCKOUT_COOLDOWN_MS
import com.ezfinance.app.data.PrivacyPrefs
import com.ezfinance.app.data.PrivacyStore
import com.ezfinance.app.data.SECURITY_QUESTIONS_CATALOG
import com.ezfinance.app.data.SecurityQuestionEntry
import com.ezfinance.app.data.securityQuestionPrompt
import com.ezfinance.app.data.verifySecurityAnswers
import com.ezfinance.app.ui.common.AppleDestructiveButton
import com.ezfinance.app.ui.common.AppleIconBadge
import com.ezfinance.app.ui.common.AppleSecondaryButton
import com.ezfinance.app.ui.common.EZButton
import com.ezfinance.app.ui.common.EZField
import com.ezfinance.app.ui.common.FeedbackSound
import com.ezfinance.app.ui.common.Pressable
import com.ezfinance.app.ui.common.ShieldIcon
import com.ezfinance.app.ui.common.rememberFeedbackSound
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen setup flow where the user chooses 3 security questions from the
 * 12-question catalog and enters their recovery answers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityQuestionsSetupOverlay(
    onSave: (List<Pair<String, String>>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val sound = rememberFeedbackSound()
    var q1 by remember { mutableStateOf(SECURITY_QUESTIONS_CATALOG[0].id) }
    var q2 by remember { mutableStateOf(SECURITY_QUESTIONS_CATALOG[1].id) }
    var q3 by remember { mutableStateOf(SECURITY_QUESTIONS_CATALOG[2].id) }
    var a1 by remember { mutableStateOf("") }
    var a2 by remember { mutableStateOf("") }
    var a3 by remember { mutableStateOf("") }
    var pickingSlot by remember { mutableIntStateOf(0) } // 0=none, 1/2/3
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler { onCancel() }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            AppleIconBadge(
                icon = ShieldIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 54.dp,
                iconSize = 24.dp,
                cornerRadius = 16.dp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Set security questions",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Choose 3 questions and remember your answers. If you forget your PIN, answering any 2 correctly lets you reset your PIN without wiping your data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))

            SecurityQuestionSlotCard(
                index = 1,
                questionPrompt = securityQuestionPrompt(q1),
                answer = a1,
                onPickQuestion = { pickingSlot = 1 },
                onAnswerChange = { a1 = it; error = null },
            )
            Spacer(Modifier.height(12.dp))
            SecurityQuestionSlotCard(
                index = 2,
                questionPrompt = securityQuestionPrompt(q2),
                answer = a2,
                onPickQuestion = { pickingSlot = 2 },
                onAnswerChange = { a2 = it; error = null },
            )
            Spacer(Modifier.height(12.dp))
            SecurityQuestionSlotCard(
                index = 3,
                questionPrompt = securityQuestionPrompt(q3),
                answer = a3,
                onPickQuestion = { pickingSlot = 3 },
                onAnswerChange = { a3 = it; error = null },
            )

            error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = colors.destructive, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(18.dp))
            EZButton(
                text = "Save security questions",
                onClick = {
                    val ids = listOf(q1, q2, q3)
                    val answers = listOf(a1.trim(), a2.trim(), a3.trim())
                    when {
                        ids.distinct().size < 3 -> {
                            error = "Choose 3 different questions."
                            sound(FeedbackSound.Error)
                        }
                        answers.any { it.length < 2 } -> {
                            error = "Enter an answer (at least 2 characters) for all 3 questions."
                            sound(FeedbackSound.Error)
                        }
                        else -> {
                            sound(FeedbackSound.Success)
                            onSave(listOf(q1 to a1, q2 to a2, q3 to a3))
                        }
                    }
                },
                modifier = Modifier.testTag("save_security_questions_button"),
            )
            Spacer(Modifier.height(8.dp))
            AppleSecondaryButton(text = "Cancel", onClick = onCancel)
        }
    }

    if (pickingSlot in 1..3) {
        val taken = when (pickingSlot) {
            1 -> setOf(q2, q3)
            2 -> setOf(q1, q3)
            else -> setOf(q1, q2)
        }
        val current = when (pickingSlot) {
            1 -> q1
            2 -> q2
            else -> q3
        }
        ModalBottomSheet(
            onDismissRequest = { pickingSlot = 0 },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    "Question $pickingSlot",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(SECURITY_QUESTIONS_CATALOG, key = { it.id }) { option ->
                        val isTaken = option.id in taken
                        val selected = option.id == current
                        Pressable(
                            onClick = {
                                if (!isTaken) {
                                    when (pickingSlot) {
                                        1 -> q1 = option.id
                                        2 -> q2 = option.id
                                        3 -> q3 = option.id
                                    }
                                    pickingSlot = 0
                                }
                            },
                            enabled = !isTaken,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when {
                                            selected -> colors.accentSoft
                                            isTaken -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) colors.accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                        RoundedCornerShape(14.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    option.prompt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isTaken) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SecurityQuestionSlotCard(
    index: Int,
    questionPrompt: String,
    answer: String,
    onPickQuestion: () -> Unit,
    onAnswerChange: (String) -> Unit,
) {
    val colors = LocalAppColors.current
    SettingsInsetCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Question $index",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentStrong,
            )
            Pressable(onClick = onPickQuestion) {
                Text(
                    "Change question",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentStrong,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            questionPrompt,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        EZField("Your answer", answer, onAnswerChange)
    }
}

/**
 * Full-screen Security Questions verification overlay (requires at least 2
 * correct answers). Used by both Lock Screen Forgot PIN and Change PIN Forgot.
 */
@Composable
fun SecurityQuestionsVerifyOverlay(
    entries: List<SecurityQuestionEntry>,
    title: String,
    subtitle: String,
    onVerified: () -> Unit,
    onCancel: () -> Unit,
    onWipeAllDataRequested: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val sound = rememberFeedbackSound()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { PrivacyStore(context) }
    val prefs by store.preferences.collectAsState(PrivacyPrefs())
    val answers = remember(entries) { mutableStateMapOf<String, String>() }
    var error by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var cooldownUntil by remember(prefs.securityCooldownUntilMs) {
        mutableLongStateOf(prefs.securityCooldownUntilMs)
    }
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
        store.clearSecurityFailureState()
    }

    BackHandler { onCancel() }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            AppleIconBadge(
                icon = ShieldIcon,
                tint = colors.accentStrong,
                containerColor = colors.accentSoft,
                size = 54.dp,
                iconSize = 24.dp,
                cornerRadius = 16.dp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))

            entries.forEachIndexed { idx, entry ->
                if (idx > 0) Spacer(Modifier.height(12.dp))
                SettingsInsetCard {
                    Text(
                        "Question ${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentStrong,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        securityQuestionPrompt(entry.questionId),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(10.dp))
                    EZField(
                        label = "Answer",
                        value = answers[entry.questionId].orEmpty(),
                        onValueChange = {
                            answers[entry.questionId] = it
                            error = null
                        },
                    )
                }
            }

            val shownError = if (coolingDown) {
                "Too many attempts. Try again in ${cooldownSeconds}s."
            } else {
                error
            }
            shownError?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    it,
                    color = colors.destructive,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(18.dp))
            EZButton(
                text = if (coolingDown) "Try again in ${cooldownSeconds}s" else "Verify answers",
                enabled = !coolingDown,
                onClick = {
                    if (coolingDown) return@EZButton
                    val answeredCount = answers.values.count { it.trim().isNotEmpty() }
                    if (answeredCount < 2) {
                        error = "Answer at least 2 questions to continue."
                        sound(FeedbackSound.Error)
                        return@EZButton
                    }
                    if (verifySecurityAnswers(entries, answers.toMap(), requiredCorrect = 2)) {
                        scope.launch { store.clearSecurityFailureState() }
                        sound(FeedbackSound.Success)
                        onVerified()
                    } else {
                        scope.launch {
                            val next = store.recordSecurityFailure()
                            cooldownUntil = next.cooldownUntilMs
                            error = if (next.cooldownUntilMs > 0L) {
                                "Too many attempts. Wait ${LOCKOUT_COOLDOWN_MS / 1000} seconds."
                            } else {
                                "At least 2 answers must match what you saved."
                            }
                        }
                        sound(FeedbackSound.Error)
                    }
                },
                modifier = Modifier.testTag("verify_security_questions_button"),
            )
            Spacer(Modifier.height(8.dp))
            AppleSecondaryButton(text = "Back", onClick = onCancel)

            if (onWipeAllDataRequested != null) {
                Spacer(Modifier.height(20.dp))
                SettingsDivider(startInset = 0.dp, endInset = 0.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    "Forgot your security answers too?",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Wiping all app data permanently deletes every local record and resets EZfinance back to first-run setup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                AppleDestructiveButton(
                    text = "Wipe all app data & reset",
                    outlined = true,
                    onClick = onWipeAllDataRequested,
                    modifier = Modifier.testTag("forgot_pin_wipe_data_button"),
                )
            }
        }
    }
}
