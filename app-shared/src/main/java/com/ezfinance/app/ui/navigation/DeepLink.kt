package com.ezfinance.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Deep-link targets for shortcuts, widgets, QS tile, share intents and FCM taps (plan §3.2). */
enum class DeepLinkTarget {
    ADD_TRANSACTION,
    VOICE,
    SCAN,
    MUNIM,
    INBOX,
    SHARED,
    REVIEW,
    SUPPORT,
    NOTIFICATIONS,
    HOME,
}

/**
 * Pure mapper from an `ezfinance://…` URI string to a target. Auth links
 * (`ezfinance://auth/reset`) return null — they stay on the supabase-kt path.
 */
fun deepLinkTarget(uri: String?): DeepLinkTarget? {
    if (uri.isNullOrBlank()) return null
    val trimmed = uri.trim().lowercase()
    if (!trimmed.startsWith("ezfinance://")) return null
    val host = trimmed.removePrefix("ezfinance://").substringBefore("/").substringBefore("?")
    return when (host) {
        "add" -> DeepLinkTarget.ADD_TRANSACTION
        "voice" -> DeepLinkTarget.VOICE
        "scan" -> DeepLinkTarget.SCAN
        "munim" -> DeepLinkTarget.MUNIM
        "inbox" -> DeepLinkTarget.INBOX
        "shared" -> DeepLinkTarget.SHARED
        "review" -> DeepLinkTarget.REVIEW
        "support" -> DeepLinkTarget.SUPPORT
        "notifications" -> DeepLinkTarget.NOTIFICATIONS
        "home" -> DeepLinkTarget.HOME
        else -> null
    }
}

/** Extracts the support thread id from an `ezfinance://support/<id>` deep link. */
fun supportThreadId(uri: String?): String? {
    val raw = uri?.trim() ?: return null
    if (!raw.lowercase().startsWith("ezfinance://support/")) return null
    val id = raw.substringAfter("ezfinance://support/", "")
        .substringBefore("/")
        .substringBefore("?")
    if (id.isBlank()) return null
    return runCatching { java.net.URLDecoder.decode(id, "UTF-8") }.getOrDefault(id)
}

/** Extracts `item=<capture row id>` from an `ezfinance://review?item=…` deep link. */
fun captureReviewItemId(uri: String?): String? {
    if (uri.isNullOrBlank() || !uri.trim().lowercase().startsWith("ezfinance://review")) return null
    val query = uri.substringAfter("?", "")
    return query.split("&")
        .firstOrNull { it.startsWith("item=") }
        ?.substringAfter("=")
        ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
        ?.takeIf { it.isNotBlank() }
}

/**
 * One-shot pending deep link stashed by MainActivity/share intents and consumed
 * by AppNavHost once authenticated (survives the auth guard because the holder
 * is process-level state, not composition).
 */
object DeepLinkHolder {
    var pending by mutableStateOf<String?>(null)
        private set

    fun offer(uri: String?) {
        if (!uri.isNullOrBlank() && deepLinkTarget(uri) != null) pending = uri
    }

    fun consume(): String? {
        val value = pending
        pending = null
        return value
    }
}
