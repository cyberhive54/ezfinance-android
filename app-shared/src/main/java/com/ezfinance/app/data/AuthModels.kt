package com.ezfinance.app.data

/**
 * Auth outcome types kept for shared settings UI tests.
 *
 * EZfinance Open has no accounts or online authentication; any call that would
 * touch an account returns a [AuthFailure.NOT_CONFIGURED] failure.
 */
enum class AuthFailure {
    NOT_CONFIGURED,
    INVALID_INPUT,
    INVALID_CREDENTIALS,
    EMAIL_IN_USE,
    WEAK_PASSWORD,
    NETWORK,
    UNKNOWN,
}

sealed interface AuthOutcome<out T> {
    data class Success<T>(val value: T) : AuthOutcome<T>
    data class Failure(val reason: AuthFailure, val detail: String? = null) : AuthOutcome<Nothing>
}
