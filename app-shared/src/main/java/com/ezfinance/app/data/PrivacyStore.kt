package com.ezfinance.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.privacyDataStore: DataStore<Preferences> by preferencesDataStore(name = "ezfinance_privacy")

/** One security question option from the built-in catalog. */
data class SecurityQuestionOption(
    val id: String,
    val prompt: String,
)

/** 12 common security questions for PIN recovery (at least 2 correct answers required). */
val SECURITY_QUESTIONS_CATALOG: List<SecurityQuestionOption> = listOf(
    SecurityQuestionOption("first_school", "What was the name of your first school?"),
    SecurityQuestionOption("first_pet", "What was the name of your first pet?"),
    SecurityQuestionOption("birth_city", "In which city or town were you born?"),
    SecurityQuestionOption("childhood_nickname", "What was your childhood nickname?"),
    SecurityQuestionOption("mothers_maiden", "What is your mother's maiden name?"),
    SecurityQuestionOption("fav_teacher", "What was the name of your favourite teacher?"),
    SecurityQuestionOption("first_vehicle", "What was the make or model of your first car or bike?"),
    SecurityQuestionOption("best_friend", "What is the first name of your best childhood friend?"),
    SecurityQuestionOption("fav_food", "What was your favourite food growing up?"),
    SecurityQuestionOption("childhood_street", "What street did you grow up on?"),
    SecurityQuestionOption("first_job", "What was your first job or workplace?"),
    SecurityQuestionOption("dream_destination", "What is your favourite travel destination?"),
)

fun securityQuestionPrompt(id: String): String =
    SECURITY_QUESTIONS_CATALOG.firstOrNull { it.id == id }?.prompt ?: id

/** Stored salted SHA-256 hash for one user-chosen security question. */
data class SecurityQuestionEntry(
    val questionId: String,
    val salt: String,
    val answerHash: String,
)

/**
 * Privacy & Lock prefs. Device-local only: PIN and security question answers
 * are stored as salted SHA-256 hashes — never plaintext — and never leave this device.
 */
data class PrivacyPrefs(
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinLength: Int = 6,
    /** Minutes in background before re-lock; 0 = immediately on return. */
    val lockTimeoutMinutes: Int = 0,
    val biometricEnabled: Boolean = false,
    /** Privacy Mode: when on, amounts are masked app-wide. */
    val privacyModeEnabled: Boolean = false,
    /** Separate feature: block screenshots/recording on lock/PIN screens only. */
    val screenshotBlockEnabled: Boolean = true,
    /** Salted hashes for user's chosen recovery security questions. */
    val securityQuestions: List<SecurityQuestionEntry> = emptyList(),
    /** Persisted failed PIN attempts and cooldown, so restarting the app cannot reset lockout. */
    val pinFailedAttempts: Int = 0,
    val pinCooldownUntilMs: Long = 0L,
    /** Persisted failed security-question verification attempts and cooldown. */
    val securityFailedAttempts: Int = 0,
    val securityCooldownUntilMs: Long = 0L,
) {
    val hasSecurityQuestions: Boolean
        get() = securityQuestions.size >= 2
}

const val MAX_LOCKOUT_ATTEMPTS = 5
const val LOCKOUT_COOLDOWN_MS = 30_000L

data class LockoutState(
    val failedAttempts: Int,
    val cooldownUntilMs: Long,
) {
    fun isCoolingDown(nowMs: Long): Boolean = cooldownUntilMs > nowMs
}

/**
 * Pure lockout transition: increment failures, start a cooldown at the limit,
 * and treat an expired cooldown as a fresh attempt window.
 */
fun nextLockoutState(
    currentFailedAttempts: Int,
    currentCooldownUntilMs: Long,
    nowMs: Long,
    maxAttempts: Int = MAX_LOCKOUT_ATTEMPTS,
    cooldownMs: Long = LOCKOUT_COOLDOWN_MS,
): LockoutState {
    if (currentCooldownUntilMs > nowMs) {
        return LockoutState(currentFailedAttempts, currentCooldownUntilMs)
    }
    val carried = if (currentCooldownUntilMs > 0L) 0 else currentFailedAttempts.coerceAtLeast(0)
    val next = (carried + 1).coerceAtMost(maxAttempts)
    return if (next >= maxAttempts) {
        LockoutState(maxAttempts, nowMs + cooldownMs)
    } else {
        LockoutState(next, 0L)
    }
}

fun validatePin(pin: String): String? = when {
    pin.length !in 4..6 -> "PIN must be 4 to 6 digits."
    !pin.all { it.isDigit() } -> "PIN must contain digits only."
    else -> null
}

/** SHA-256 of "salt:pin", hex-encoded. Pure JVM so it is unit-testable. */
fun hashPin(pin: String, saltHex: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$saltHex:$pin".toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun newPinSalt(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

fun pinMatches(pin: String, saltHex: String, expectedHashHex: String): Boolean {
    if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
    val actual = hashPin(pin, saltHex).toByteArray(Charsets.US_ASCII)
    val expected = expectedHashHex.toByteArray(Charsets.US_ASCII)
    return MessageDigest.isEqual(actual, expected)
}

/** Normalizes security question answers (trimmed, collapsed spaces, case-insensitive). */
fun normalizeSecurityAnswer(raw: String): String =
    raw.trim().lowercase().replace(Regex("\\s+"), " ")

fun hashSecurityAnswer(answer: String, saltHex: String): String {
    val normalized = normalizeSecurityAnswer(answer)
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$saltHex:$normalized".toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun securityAnswerMatches(answer: String, entry: SecurityQuestionEntry): Boolean {
    val normalized = normalizeSecurityAnswer(answer)
    if (normalized.isBlank() || entry.salt.isBlank() || entry.answerHash.isBlank()) return false
    val actual = hashSecurityAnswer(normalized, entry.salt).toByteArray(Charsets.US_ASCII)
    val expected = entry.answerHash.toByteArray(Charsets.US_ASCII)
    return MessageDigest.isEqual(actual, expected)
}

/** Returns true when at least [requiredCorrect] distinct stored questions are answered accurately. */
fun verifySecurityAnswers(
    entries: List<SecurityQuestionEntry>,
    answersByQuestionId: Map<String, String>,
    requiredCorrect: Int = 2,
): Boolean {
    if (entries.size < requiredCorrect) return false
    val matched = entries.count { entry ->
        val supplied = answersByQuestionId[entry.questionId].orEmpty()
        securityAnswerMatches(supplied, entry)
    }
    return matched >= requiredCorrect
}

internal fun serializeSecurityQuestions(entries: List<SecurityQuestionEntry>): String =
    entries.joinToString(";") { "${it.questionId}|${it.salt}|${it.answerHash}" }

internal fun parseSecurityQuestions(raw: String?): List<SecurityQuestionEntry> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(';').mapNotNull { chunk ->
        val parts = chunk.split('|')
        if (parts.size == 3 && parts.all { it.isNotBlank() }) {
            SecurityQuestionEntry(parts[0], parts[1], parts[2])
        } else null
    }
}

private object PrivacyKeys {
    val ENABLED = booleanPreferencesKey("pin_enabled")
    val HASH = stringPreferencesKey("pin_hash")
    val SALT = stringPreferencesKey("pin_salt")
    val LENGTH = intPreferencesKey("pin_length")
    val TIMEOUT = intPreferencesKey("lock_timeout_minutes")
    val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
    val PRIVACY_MODE = booleanPreferencesKey("privacy_mode_enabled")
    val SCREENSHOT_BLOCK = booleanPreferencesKey("screenshot_block_enabled")
    val SECURITY_QUESTIONS = stringPreferencesKey("security_questions_v1")
    val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
    val PIN_COOLDOWN_UNTIL = longPreferencesKey("pin_cooldown_until_ms")
    val SECURITY_FAILED_ATTEMPTS = intPreferencesKey("security_failed_attempts")
    val SECURITY_COOLDOWN_UNTIL = longPreferencesKey("security_cooldown_until_ms")
}

class PrivacyStore(private val context: Context) {

    val preferences: Flow<PrivacyPrefs> = context.privacyDataStore.data.map { prefs ->
        PrivacyPrefs(
            pinEnabled = prefs[PrivacyKeys.ENABLED] ?: false,
            pinHash = prefs[PrivacyKeys.HASH] ?: "",
            pinSalt = prefs[PrivacyKeys.SALT] ?: "",
            pinLength = (prefs[PrivacyKeys.LENGTH] ?: 6).coerceIn(4, 6),
            lockTimeoutMinutes = (prefs[PrivacyKeys.TIMEOUT] ?: 0).coerceIn(0, 15),
            biometricEnabled = prefs[PrivacyKeys.BIOMETRIC] ?: false,
            privacyModeEnabled = prefs[PrivacyKeys.PRIVACY_MODE] ?: false,
            screenshotBlockEnabled = prefs[PrivacyKeys.SCREENSHOT_BLOCK] ?: true,
            securityQuestions = parseSecurityQuestions(prefs[PrivacyKeys.SECURITY_QUESTIONS]),
            pinFailedAttempts = prefs[PrivacyKeys.PIN_FAILED_ATTEMPTS] ?: 0,
            pinCooldownUntilMs = prefs[PrivacyKeys.PIN_COOLDOWN_UNTIL] ?: 0L,
            securityFailedAttempts = prefs[PrivacyKeys.SECURITY_FAILED_ATTEMPTS] ?: 0,
            securityCooldownUntilMs = prefs[PrivacyKeys.SECURITY_COOLDOWN_UNTIL] ?: 0L,
        )
    }

    suspend fun current(): PrivacyPrefs = preferences.first()

    /** Sets (or replaces) the PIN and enables the lock in one write. */
    suspend fun setPin(pin: String) {
        validatePin(pin)?.let { error(it) }
        val salt = newPinSalt()
        context.privacyDataStore.edit {
            it[PrivacyKeys.SALT] = salt
            it[PrivacyKeys.HASH] = hashPin(pin, salt)
            it[PrivacyKeys.LENGTH] = pin.length
            it[PrivacyKeys.ENABLED] = true
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = current()
        return pinMatches(pin, prefs.pinSalt, prefs.pinHash)
    }

    /** Persists 2+ salted SHA-256 security question entries for PIN recovery. */
    suspend fun setSecurityQuestions(pairs: List<Pair<String, String>>) {
        val valid = pairs
            .map { (id, answer) -> id.trim() to normalizeSecurityAnswer(answer) }
            .filter { (id, answer) -> id.isNotBlank() && answer.length >= 2 }
            .distinctBy { it.first }
        require(valid.size >= 2) { "Choose and answer at least 2 distinct security questions." }
        val entries = valid.map { (id, answer) ->
            val salt = newPinSalt()
            SecurityQuestionEntry(id, salt, hashSecurityAnswer(answer, salt))
        }
        context.privacyDataStore.edit {
            it[PrivacyKeys.SECURITY_QUESTIONS] = serializeSecurityQuestions(entries)
        }
    }

    suspend fun verifySecurityQuestions(
        answersByQuestionId: Map<String, String>,
        requiredCorrect: Int = 2,
    ): Boolean {
        val prefs = current()
        return verifySecurityAnswers(prefs.securityQuestions, answersByQuestionId, requiredCorrect)
    }

    suspend fun setPinEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.ENABLED] = enabled }
    }

    /** Records one wrong PIN attempt and returns the persisted lockout state. */
    suspend fun recordPinFailure(nowMs: Long = System.currentTimeMillis()): LockoutState {
        val current = current()
        val next = nextLockoutState(current.pinFailedAttempts, current.pinCooldownUntilMs, nowMs)
        context.privacyDataStore.edit {
            it[PrivacyKeys.PIN_FAILED_ATTEMPTS] = next.failedAttempts
            it[PrivacyKeys.PIN_COOLDOWN_UNTIL] = next.cooldownUntilMs
        }
        return next
    }

    suspend fun clearPinFailureState() {
        context.privacyDataStore.edit {
            it.remove(PrivacyKeys.PIN_FAILED_ATTEMPTS)
            it.remove(PrivacyKeys.PIN_COOLDOWN_UNTIL)
        }
    }

    /** Records one wrong security-question attempt and returns the persisted lockout state. */
    suspend fun recordSecurityFailure(nowMs: Long = System.currentTimeMillis()): LockoutState {
        val current = current()
        val next = nextLockoutState(current.securityFailedAttempts, current.securityCooldownUntilMs, nowMs)
        context.privacyDataStore.edit {
            it[PrivacyKeys.SECURITY_FAILED_ATTEMPTS] = next.failedAttempts
            it[PrivacyKeys.SECURITY_COOLDOWN_UNTIL] = next.cooldownUntilMs
        }
        return next
    }

    suspend fun clearSecurityFailureState() {
        context.privacyDataStore.edit {
            it.remove(PrivacyKeys.SECURITY_FAILED_ATTEMPTS)
            it.remove(PrivacyKeys.SECURITY_COOLDOWN_UNTIL)
        }
    }

    suspend fun setLockTimeoutMinutes(minutes: Int) {
        context.privacyDataStore.edit { it[PrivacyKeys.TIMEOUT] = minutes.coerceIn(0, 15) }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.BIOMETRIC] = enabled }
    }

    suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.PRIVACY_MODE] = enabled }
    }

    suspend fun setScreenshotBlockEnabled(enabled: Boolean) {
        context.privacyDataStore.edit { it[PrivacyKeys.SCREENSHOT_BLOCK] = enabled }
    }

    /** Full reset: clears PIN, biometric pref, and security questions. */
    suspend fun clearAll() {
        context.privacyDataStore.edit { it.clear() }
    }
}
