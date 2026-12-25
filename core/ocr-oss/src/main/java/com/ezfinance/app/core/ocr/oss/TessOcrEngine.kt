package com.ezfinance.app.core.ocr.oss

import android.content.Context
import android.graphics.Bitmap
import com.ezfinance.app.core.ocr.OcrEngine
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Open-source offline OCR for EZfinance Open.
 *
 * Uses tess-two (Tesseract, Apache-2.0) with the bundled `tessdata/eng.traineddata`
 * from `tessdata_fast`. No Google Play Services / ML Kit dependency.
 */
class TessOcrEngine(context: Context) : OcrEngine {
    private val appContext = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var baseApi: TessBaseAPI? = null

    private fun ensureTrainedData() {
        val tessDir = File(appContext.filesDir, "tessdata")
        val model = File(tessDir, "eng.traineddata")
        if (model.exists() && model.length() > 0L) return
        tessDir.mkdirs()
        appContext.assets.open("tessdata/eng.traineddata").use { input ->
            model.outputStream().use { output -> input.copyTo(output) }
        }
    }

    private fun getApi(): TessBaseAPI {
        baseApi?.let { return it }
        synchronized(this) {
            baseApi?.let { return it }
            ensureTrainedData()
            val api = TessBaseAPI()
            val initialized = api.init(appContext.filesDir.absolutePath, "eng")
            if (!initialized) {
                api.end()
                error("Tesseract OCR failed to initialise the bundled English model")
            }
            baseApi = api
            return api
        }
    }

    override suspend fun recognizeText(bitmap: Bitmap): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val api = getApi()
            api.setImage(bitmap)
            api.utF8Text?.trim().orEmpty()
        }
    }
}

