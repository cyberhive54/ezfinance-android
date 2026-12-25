package com.ezfinance.app.data.capture

import android.content.Context
import com.ezfinance.app.data.local.OfflineRuntime
import com.ezfinance.app.data.local.ReminderScheduler
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.StageKind
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Shared off-main-thread pipeline for live SMS, live notifications, and queued captures.
 * Initializes local SQLite directly, applies Layer-1 + secondary Layer-1 trust, parses,
 * stages transactions, updates latest-SMS balance checkpoints, and triggers push alerts.
 */
object LiveCaptureProcessor {

    suspend fun processOrQueue(
        context: Context,
        sourceName: String,
        sender: String,
        body: String,
        timestampEpochMs: Long,
        packageName: String? = null,
    ) {
        val appContext = context.applicationContext
        val ok = processLive(
            context = appContext,
            sourceName = sourceName,
            sender = sender,
            body = body,
            timestampEpochMs = timestampEpochMs,
            packageName = packageName,
        )
        if (!ok) {
            CaptureQueue.enqueue(
                appContext,
                QueuedCapture(
                    source = sourceName,
                    sender = sender,
                    body = body,
                    timestampEpochMs = timestampEpochMs,
                ),
            )
        }
    }

    /** Returns true if handled completely (either staged, updated balance, or ignored); false to fall back to queue. */
    suspend fun processLive(
        context: Context,
        sourceName: String,
        sender: String,
        body: String,
        timestampEpochMs: Long,
        packageName: String? = null,
    ): Boolean {
        val cleanBody = body.trim()
        if (cleanBody.isBlank()) return true
        val appContext = context.applicationContext
        OfflineRuntime.init(appContext)
        // Cold start (e.g. an SMS broadcast waking the process): wait for the async
        // DataStore preference load so cloud-mode users don't get captured into the
        // local user id before storageMode has been read.
        runCatching { OfflineRuntime.awaitPreferencesLoaded() }

        val senderClass = classifySender(sender, sourceName, cleanBody)
        if (senderClass.untrusted) return true

        val parsed = ParserRegistry.parse(
            sender = sender,
            body = cleanBody,
            timestampEpochMs = timestampEpochMs,
            packageName = packageName,
            sourceName = sourceName,
        )
        val prefs = runCatching { CapturePrefs(appContext).preferences.first() }.getOrNull()
        val repo = CaptureRepository()

        if (parsed != null) {
            val stageOutcome = repo.stage(
                sourceName = sourceName,
                sender = sender,
                body = cleanBody,
                timestampEpochMs = timestampEpochMs,
                parsed = parsed,
            ).getOrNull() ?: return false

            if (stageOutcome.kind == StageKind.INSERTED && prefs?.newTransactionPushEnabled != false) {
                val amountLabel = "${parsed.currency} ${String.format(Locale.US, "%.2f", parsed.amount)}"
                val who = parsed.merchant?.takeIf { it.isNotBlank() } ?: senderClass.label ?: packageName ?: "Payment"
                val title = when (parsed.direction) {
                    "credit" -> "New credit detected"
                    "debit" -> "New payment detected"
                    else -> "Review detected payment"
                }
                val suffix = if (senderClass.kind == SenderKind.HEADER_MISMATCH) " · Check sender header" else ""
                ReminderScheduler.emitLocalNotification(
                    context = appContext,
                    title = title,
                    body = "$amountLabel · $who$suffix",
                    kind = "capture_new_tx",
                    entityId = stageOutcome.itemId
                        ?: parsed.ref
                        ?: dedupHash(sender, cleanBody, timestampEpochMs),
                )
            }

            if (parsed.balanceAfter != null && stageOutcome.kind != StageKind.DUPLICATE_IGNORED) {
                val alert = repo.recordLatestBalanceObservation(
                    sender = sender,
                    body = cleanBody,
                    timestampEpochMs = timestampEpochMs,
                    balance = parsed.balanceAfter,
                    currency = parsed.currency,
                    accountLast4 = parsed.accountLast4,
                )
                if (alert != null && prefs?.balanceMismatchPushEnabled != false) {
                    emitBalanceAlert(appContext, alert)
                }
            }
            return true
        }

        val balanceOnly = parseBalanceOnly(sender, cleanBody)
        if (balanceOnly != null) {
            val alert = repo.recordLatestBalanceObservation(
                sender = sender,
                body = cleanBody,
                timestampEpochMs = timestampEpochMs,
                balance = balanceOnly.balance,
                currency = balanceOnly.currency,
                accountLast4 = balanceOnly.accountLast4,
            )
            if (alert != null && prefs?.balanceMismatchPushEnabled != false) {
                emitBalanceAlert(appContext, alert)
            }
            return true
        }

        val reason = if (senderClass.kind == SenderKind.HEADER_MISMATCH) {
            "header_mismatch_unparsed"
        } else {
            "unparsed_$sourceName"
        }
        repo.saveUnrecognized(sender, cleanBody, timestampEpochMs, reason, sourceName = sourceName)
        return true
    }

    private suspend fun emitBalanceAlert(
        context: Context,
        alert: com.ezfinance.app.data.repository.BalanceAlertItem,
    ) {
        val smsFormatted = String.format(Locale.US, "%.2f", alert.smsBalance)
        val expectedFormatted = String.format(Locale.US, "%.2f", alert.expectedBalance)
        ReminderScheduler.emitLocalNotification(
            context = context,
            title = "Balance mismatch: ${alert.walletName}",
            body = "Latest SMS shows ${alert.currency} $smsFormatted vs wallet $expectedFormatted.",
            kind = "balance_mismatch",
            entityId = alert.walletId,
        )
    }
}
