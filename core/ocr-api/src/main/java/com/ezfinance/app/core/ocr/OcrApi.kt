package com.ezfinance.app.core.ocr

import android.graphics.Bitmap

/** Platform-neutral offline OCR contract used by screenshot/receipt scanning. */
interface OcrEngine {
    suspend fun recognizeText(bitmap: Bitmap): String
}

object OcrEngineProvider {
    @Volatile
    private var engine: OcrEngine? = null

    fun install(engine: OcrEngine) {
        this.engine = engine
    }

    fun require(): OcrEngine =
        engine ?: error("OCR engine was not installed by the Application class")
}
