package com.jarvis.kh.core

import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class DeviceTelemetry(
    val batteryPct: Int,
    val isCharging: Boolean,
    val tempCelsius: Float,
    val freeRamMb: Long,
    val totalRamMb: Long,
    val freeStorageGb: Long,
    val torchOn: Boolean,
    val activeProtocol: String
)

class HardwareTacticalEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _telemetry = MutableStateFlow(DeviceTelemetry(100, false, 32.0f, 2048, 6144, 64, false, "MARK_VII_STANDARD"))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry
    private var sosJob: Job? = null

    fun refreshTelemetry() {
        try {
            val bm = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = bm?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: 100
            val scale = bm?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (scale > 0) (level * 100) / scale else 100
            val status = bm?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val temp = (bm?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 320) ?: 320) / 10f
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024L * 1024L * 1024L)
            _telemetry.value = _telemetry.value.copy(
                batteryPct = pct, isCharging = charging, tempCelsius = temp,
                freeRamMb = mi.availMem / (1024 * 1024), totalRamMb = mi.totalMem / (1024 * 1024), freeStorageGb = freeGb
            )
        } catch (_: Exception) {}
    }

    fun setTorch(enable: Boolean): String {
        sosJob?.cancel()
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return "Camera torch hardware unavailable."
            cm.setTorchMode(camId, enable)
            _telemetry.value = _telemetry.value.copy(torchOn = enable)
            if (enable) "Torch ON kar di gayi hai, Sir." else "Torch OFF kar di gayi hai, Sir."
        } catch (e: Exception) { "Torch error: ${e.message}" }
    }

    fun startSosBeacon(): String {
        sosJob?.cancel()
        sosJob = scope.launch {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val camId = cm.cameraIdList.firstOrNull() ?: return@launch
            val pattern = listOf(180L, 180L, 180L, 450L, 450L, 450L, 180L, 180L, 180L)
            while (isActive) {
                for (dur in pattern) {
                    try { cm.setTorchMode(camId, true) } catch (_: Exception) {}
                    delay(dur)
                    try { cm.setTorchMode(camId, false) } catch (_: Exception) {}
                    delay(150L)
                }
                delay(900L)
            }
        }
        return "Emergency SOS Morse Beacon active, Sir."
    }

    fun purgeClipboard(): String = try {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("", ""))
        "Clipboard memory securely purged, Sir."
    } catch (e: Exception) { "Clipboard purge failed: ${e.message}" }

    fun launchInstalledAppByName(query: String, vault: SecurityVaultEngine): String {
        val clean = query.lowercase().replace("open", "").replace("launch", "").replace("kholo", "").replace("chalao", "").trim()
        val match = vault.installedApps.value.firstOrNull {
            it.appName.lowercase().contains(clean) || it.packageName.lowercase().contains(clean)
        } ?: return "Sir, '$clean' naam ka koi app installed list mein nahi mila."
        if (match.isSensitiveFinancialOrOtp || !match.accessGranted) {
            return vault.requestAppOrOtpAction(
                targetAppOrAction = "Launch App: ${match.appName}",
                reason = "Voice/Command request to open ${match.packageName}",
                hasSystemPermission = match.accessGranted,
                requiresOtpOrPayment = match.isSensitiveFinancialOrOtp
            )
        }
        return try {
            val i = context.packageManager.getLaunchIntentForPackage(match.packageName)
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(i); "Launching ${match.appName}, Sir." }
            else "Launch intent unavailable for ${match.appName}."
        } catch (e: Exception) { "App launch failed: ${e.message}" }
    }

    fun setProtocol(name: String) { _telemetry.value = _telemetry.value.copy(activeProtocol = name) }
}
