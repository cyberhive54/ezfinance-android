package com.ezfinance.app.data.capture

import android.content.Context
import org.json.JSONObject
import java.io.File

data class QueuedCapture(
    val source: String,
    val sender: String,
    val body: String,
    val timestampEpochMs: Long,
)

/**
 * Append-only on-device queue between capture sources (SMS receiver,
 * notification listener) and the Inbox sync. Receivers cannot rely on the
 * Supabase session being warm, so they enqueue here; the Inbox drains the
 * queue into `captured_items` on load. One JSON object per line.
 *
 * Drain is non-destructive: callers read with [readAll], process **every** item they
 * could handle, and rewrite only the failures with [replace] so a failed staging attempt
 * never silently drops a captured payment.
 */
object CaptureQueue {
    private const val MAX_ITEMS = 500

    private fun file(context: Context): File = File(context.filesDir, "capture_queue.jsonl")

    @Synchronized
    fun enqueue(context: Context, item: QueuedCapture) {
        val f = file(context)
        val existing = if (f.exists()) runCatching { f.readLines() }.getOrDefault(emptyList()) else emptyList()
        val line = JSONObject()
            .put("source", item.source)
            .put("sender", item.sender)
            .put("body", item.body)
            .put("ts", item.timestampEpochMs)
            .toString()
        val lines = (existing + line).takeLast(MAX_ITEMS)
        runCatching { f.writeText(lines.joinToString("\n") + "\n") }
    }

    @Synchronized
    fun readAll(context: Context): List<QueuedCapture> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return runCatching { f.readLines() }.getOrDefault(emptyList()).mapNotNull { line ->
            runCatching {
                val json = JSONObject(line)
                QueuedCapture(
                    source = json.optString("source", "sms_live"),
                    sender = json.optString("sender"),
                    body = json.optString("body"),
                    timestampEpochMs = json.optLong("ts", 0L),
                ).takeIf { it.body.isNotBlank() }
            }.getOrNull()
        }
    }

    /** Replaces the on-disk queue with [items] (used to retain only items that failed draining). */
    @Synchronized
    fun replace(context: Context, items: List<QueuedCapture>) {
        val f = file(context)
        if (items.isEmpty()) {
            runCatching { f.delete() }
            return
        }
        val text = items.joinToString("\n") { item ->
            JSONObject()
                .put("source", item.source)
                .put("sender", item.sender)
                .put("body", item.body)
                .put("ts", item.timestampEpochMs)
                .toString()
        } + "\n"
        runCatching { f.writeText(text) }
    }

    /** Legacy destructive drain. Prefer [readAll] + [replace]; kept for callers that own the items. */
    @Synchronized
    fun drain(context: Context): List<QueuedCapture> {
        val items = readAll(context)
        runCatching { file(context).delete() }
        return items
    }

    /** Removes queued raw SMS/notification bodies during a full local data wipe. */
    @Synchronized
    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
