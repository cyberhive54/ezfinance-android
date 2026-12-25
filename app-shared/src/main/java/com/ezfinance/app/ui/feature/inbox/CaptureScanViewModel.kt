package com.ezfinance.app.ui.feature.inbox

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ezfinance.app.data.capture.BackfillRunState
import com.ezfinance.app.data.capture.BackfillService
import com.ezfinance.app.data.capture.CapturePrefs
import com.ezfinance.app.data.capture.countSmsInRange
import com.ezfinance.app.data.repository.CaptureRepository
import com.ezfinance.app.data.repository.CapturedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class ScanUiState(
    val loading: Boolean = true,
    val presetDays: Int = 90,
    val customRange: Boolean = false,
    val startDate: String = LocalDate.now().minusDays(90).toString(),
    val endDate: String = LocalDate.now().toString(),
    val estimateCount: Int? = null,
    val pendingCount: Int = 0,
    val preview: List<CapturedItem> = emptyList(),
    val backfill: BackfillRunState = BackfillRunState(),
    val scanEnabled: Boolean = false,
    val smsPermission: Boolean = false,
    val starting: Boolean = false,
    val error: String? = null,
    val message: String? = null,
) {
    val rangeStartMs: Long
        get() = if (customRange) {
            runCatching {
                LocalDate.parse(startDate).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrDefault(0L)
        } else if (presetDays <= 0) {
            0L
        } else {
            System.currentTimeMillis() - presetDays.toLong() * DAY_MS
        }

    val rangeEndMs: Long
        get() = if (customRange) {
            val endDay = runCatching {
                LocalDate.parse(endDate).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }.getOrDefault(System.currentTimeMillis() + 1)
            minOf(endDay, System.currentTimeMillis() + 1)
        } else {
            System.currentTimeMillis() + 1
        }

    val isRunning: Boolean get() = backfill.status == "running" || BackfillService.isRunningNow
    val isResumable: Boolean get() = backfill.status in setOf("paused", "interrupted", "failed") && backfill.rangeEndMs > 0L
    val isDone: Boolean get() = backfill.status == "done"

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

fun smsScanPermissionGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

class CaptureScanViewModel(
    private val capture: CaptureRepository = CaptureRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var started = false
    private var lastPreviewFound = -1
    private var lastPreviewStatus = ""

    fun start(context: Context) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        _uiState.update { it.copy(smsPermission = smsScanPermissionGranted(appContext)) }
        refreshEstimate(appContext)
        observePrefs(appContext)
        refreshPendingAndPreview()
    }

    private fun observePrefs(context: Context) {
        viewModelScope.launch {
            CapturePrefs(context).preferences.collect { snapshot ->
                val raw = snapshot.backfill
                val effective = if (raw.status == "running" && !BackfillService.isRunningNow) {
                    raw.copy(status = "interrupted")
                } else {
                    raw
                }
                _uiState.update {
                    it.copy(
                        loading = false,
                        scanEnabled = snapshot.smsBackfillEnabled,
                        backfill = effective,
                    )
                }
                if (effective.foundCount != lastPreviewFound || effective.status != lastPreviewStatus) {
                    lastPreviewFound = effective.foundCount
                    lastPreviewStatus = effective.status
                    refreshPendingAndPreview()
                }
            }
        }
    }

    fun refreshEstimate(context: Context) {
        val appContext = context.applicationContext
        _uiState.update { it.copy(smsPermission = smsScanPermissionGranted(appContext)) }
        viewModelScope.launch {
            val state = _uiState.value
            val count = withContext(Dispatchers.IO) {
                if (!smsScanPermissionGranted(appContext)) null
                else countSmsInRange(appContext, state.rangeStartMs, state.rangeEndMs)
            }
            _uiState.update { it.copy(estimateCount = count) }
        }
    }

    private fun refreshPendingAndPreview() {
        viewModelScope.launch {
            val (preview, pending) = withContext(Dispatchers.IO) {
                val p = capture.loadRecent("detected", 5).getOrDefault(emptyList())
                val c = capture.detectedCount()
                p to c
            }
            _uiState.update { it.copy(preview = preview, pendingCount = pending) }
        }
    }

    fun selectPreset(presetDays: Int) {
        _uiState.update {
            it.copy(
                presetDays = if (presetDays < 0) 90 else presetDays,
                customRange = presetDays < 0,
                error = null,
            )
        }
    }

    fun selectCustom() {
        _uiState.update { it.copy(customRange = true, error = null) }
    }

    fun setStartDate(iso: String) {
        _uiState.update { it.copy(customRange = true, startDate = iso, error = null) }
    }

    fun setEndDate(iso: String) {
        _uiState.update { it.copy(customRange = true, endDate = iso, error = null) }
    }

    fun startNewScan(context: Context) {
        val appContext = context.applicationContext
        val state = _uiState.value
        if (!smsScanPermissionGranted(appContext)) {
            _uiState.update { it.copy(error = "Grant SMS permission first.") }
            return
        }
        if (!state.scanEnabled) {
            _uiState.update { it.copy(error = "Turn on SMS inbox scan in AutoCapture setup first.") }
            return
        }
        if (state.rangeEndMs <= state.rangeStartMs) {
            _uiState.update { it.copy(error = "Choose a valid date range (start before end).") }
            return
        }
        if (state.isRunning) {
            _uiState.update { it.copy(error = "A scan is already running.") }
            return
        }
        _uiState.update { it.copy(starting = true, error = null, message = null) }
        viewModelScope.launch {
            runCatching {
                // A new explicit range replaces any paused/interrupted run state, otherwise
                // BackfillEngine would resume the old cursor instead of scanning the new range.
                if (state.backfill.isResumable) {
                    CapturePrefs(appContext).clearBackfill()
                }
                ContextCompat.startForegroundService(
                    appContext,
                    BackfillService.startIntent(appContext, state.rangeStartMs, state.rangeEndMs),
                )
            }.fold(
                onSuccess = { _uiState.update { it.copy(starting = false, message = "Scan started — you can leave this screen.") } },
                onFailure = { e -> _uiState.update { it.copy(starting = false, error = e.message ?: "Could not start the scan.") } },
            )
        }
    }

    fun resumeScan(context: Context) {
        val appContext = context.applicationContext
        if (BackfillService.isRunningNow) return
        if (!_uiState.value.scanEnabled) {
            _uiState.update { it.copy(error = "Turn on SMS inbox scan in AutoCapture setup first.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                ContextCompat.startForegroundService(appContext, BackfillService.startIntent(appContext))
            }.fold(
                onSuccess = { _uiState.update { it.copy(message = "Resuming scan…") } },
                onFailure = { e -> _uiState.update { it.copy(error = e.message ?: "Could not resume the scan.") } },
            )
        }
    }

    fun pauseScan(context: Context) {
        runCatching {
            context.applicationContext.startService(
                BackfillService.actionIntent(context.applicationContext, BackfillService.ACTION_PAUSE),
            )
        }
    }

    fun cancelScan(context: Context) {
        runCatching {
            context.applicationContext.startService(
                BackfillService.actionIntent(context.applicationContext, BackfillService.ACTION_CANCEL),
            )
        }
    }

    fun clearMessage() = _uiState.update { it.copy(error = null, message = null) }
}
