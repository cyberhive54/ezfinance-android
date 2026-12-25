package com.ezfinance.oss

import android.app.Application
import com.ezfinance.app.core.ocr.OcrEngineProvider
import com.ezfinance.app.core.ocr.oss.TessOcrEngine
import com.ezfinance.app.premium.PremiumRuntime
import com.ezfinance.premium.oss.OssPremiumBackend

/**
 * EZfinance Open application entry point.
 *
 * Installs the strictly-offline OSS premium backend (Free tier + Get Pro links)
 * and the open-source Tesseract OCR engine. No Firebase/network initialisation.
 */
class EzFinanceOssApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PremiumRuntime.install(OssPremiumBackend())
        OcrEngineProvider.install(TessOcrEngine(this))
    }
}
