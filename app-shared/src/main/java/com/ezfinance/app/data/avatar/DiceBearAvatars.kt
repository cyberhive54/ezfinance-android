package com.ezfinance.app.data.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.caverock.androidsvg.SVG
import xyz.felixb.dicebear.Avatar
import xyz.felixb.dicebear.Style
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** One bundled DiceBear style (all four styles are CC0 1.0; no attribution required). */
data class DiceBearStyle(val id: String, val label: String)

/**
 * Offline DiceBear avatar presets for the profile picker.
 *
 * Engine: dicebear-kt (MIT). Style definitions bundled in `assets/dicebear/`:
 * Thumbs, Lorelei, Notionists, Shape Face — all CC0 1.0 (verified on dicebear.com).
 */
object DiceBearAvatars {

    val STYLES: List<DiceBearStyle> = listOf(
        DiceBearStyle("thumbs", "Thumbs"),
        DiceBearStyle("lorelei", "Lorelei"),
        DiceBearStyle("notionists", "Notionists"),
        DiceBearStyle("shape-face", "Shape Face"),
    )

    /** Five preset names users can pick between. */
    val NAMES: List<String> = listOf("Aarav", "Ananya", "Kabir", "Meera", "Rohan")

    private val styleCache = ConcurrentHashMap<String, Style>()
    private val bitmapCache = ConcurrentHashMap<String, Bitmap>()

    fun fileName(styleId: String, seed: String): String {
        val cleanSeed = seed.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "avatar" }
        return "avatar_${styleId}_$cleanSeed.png"
    }

    fun selectedStyleFromPath(localPath: String): String? {
        if (localPath.isBlank()) return null
        val name = File(localPath).name
        return STYLES.firstOrNull { name.startsWith("avatar_${it.id}_") }?.id
    }

    fun isSelected(localPath: String, styleId: String, seed: String): Boolean =
        localPath.isNotBlank() && File(localPath).name == fileName(styleId, seed)

    fun renderSvg(context: Context, styleId: String, seed: String): String {
        val appContext = context.applicationContext
        val style = styleCache.getOrPut(styleId) {
            val json = appContext.assets.open("dicebear/$styleId.json")
                .bufferedReader()
                .use { it.readText() }
            Style.parse(json)
        }
        return Avatar(style, mapOf("seed" to seed)).svg
    }

    fun renderBitmap(
        context: Context,
        styleId: String,
        seed: String,
        sizePx: Int = 256,
    ): Bitmap? = runCatching {
        val appContext = context.applicationContext
        val key = "$styleId|$seed|$sizePx"
        bitmapCache[key]?.takeIf { !it.isRecycled } ?: run {
            val svgMarkup = renderSvg(appContext, styleId, seed)
            val svg = SVG.getFromString(svgMarkup)
            val size = sizePx.toFloat()
            svg.setDocumentWidth(size)
            svg.setDocumentHeight(size)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            svg.renderToCanvas(canvas, RectF(0f, 0f, size, size))
            bitmapCache[key] = bitmap
            bitmap
        }
    }.getOrNull()

    /** Generates the avatar PNG in private app storage and returns its absolute path. */
    fun saveAvatar(
        context: Context,
        styleId: String,
        seed: String,
        sizePx: Int = 384,
    ): String {
        val appContext = context.applicationContext
        val bitmap = renderBitmap(appContext, styleId, seed, sizePx)
            ?: error("Could not generate avatar.")
        val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val dest = File(dir, fileName(styleId, seed))
        dest.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return dest.absolutePath
    }
}
