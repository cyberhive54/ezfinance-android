package com.ezfinance.app.ui.feature.shared

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.ezfinance.app.domain.CurrencySpec
import java.util.Locale

object UpiIntentHelper {
    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amount: Double,
        currency: String = "INR",
        note: String = "EZfinance settlement",
    ): Uri {
        val cleanPa = upiId.trim()
        val cleanCur = currency.trim().uppercase(Locale.US).ifBlank { "INR" }
        val cleanAmt = CurrencySpec.quantize(kotlin.math.abs(amount), cleanCur).toPlainString()
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", cleanPa)
            .appendQueryParameter("pn", payeeName.trim().ifBlank { "Contact" })
            .appendQueryParameter("am", cleanAmt)
            .appendQueryParameter("cu", cleanCur)
            .appendQueryParameter("tn", note.trim().take(80).ifBlank { "Settlement" })
            .build()
    }

    fun canLaunchUpi(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri)
        return intent.resolveActivity(context.packageManager) != null
    }

    fun launchUpiPay(context: Context, uri: Uri): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = intent.resolveActivity(context.packageManager)
            ?: error("No UPI payment app found on this device")
        context.startActivity(intent)
        Unit
    }
}

object SmsIntentHelper {
    fun buildReminderMessage(
        contactName: String,
        breakdownLines: List<String>,
        netSummary: String,
        receiverPayId: String? = null,
        senderName: String? = null,
    ): String = buildString {
        appendLine("Hi ${contactName.trim().ifBlank { "there" }},")
        appendLine()
        appendLine("Here is a quick balance summary from EZfinance:")
        if (breakdownLines.isNotEmpty()) {
            breakdownLines.forEach { line -> appendLine("• $line") }
            appendLine()
        }
        appendLine("Net total: $netSummary")
        if (!receiverPayId.isNullOrBlank()) {
            appendLine("Pay ID / UPI: ${receiverPayId.trim()}")
        }
        if (!senderName.isNullOrBlank()) {
            appendLine()
            append("— $senderName")
        }
    }.trim()

    fun buildSmsUri(phone: String?): Uri {
        val cleanPhone = phone?.trim().orEmpty().replace(" ", "")
        return Uri.fromParts("smsto", cleanPhone, null)
    }

    fun launchSms(context: Context, phone: String?, message: String): Result<Unit> = runCatching {
        val smsIntent = Intent(Intent.ACTION_SENDTO, buildSmsUri(phone)).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (smsIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(smsIntent)
        } else {
            launchShare(context, message).getOrThrow()
        }
    }

    fun launchShare(context: Context, message: String, subject: String = "EZfinance Balance Reminder"): Result<Unit> =
        runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(shareIntent, "Share reminder").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
