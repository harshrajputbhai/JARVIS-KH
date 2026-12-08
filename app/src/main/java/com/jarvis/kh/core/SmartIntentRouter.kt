package com.jarvis.kh.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmartIntentRouter(
    private val context: Context,
    private val hardware: HardwareTacticalEngine,
    private val vault: SecurityVaultEngine,
    private val matrix: UniversalFeatureMatrix,
    private val onThemeChange: (String) -> Unit
) {
    fun tryExecuteLocal(raw: String): String? {
        val text = raw.trim()
        val lower = text.lowercase()

        if (lower.contains("torch on") || lower.contains("light on") || lower.contains("torch jalao")) return hardware.setTorch(true)
        if (lower.contains("torch off") || lower.contains("light off") || lower.contains("torch band")) return hardware.setTorch(false)
        if (lower.contains("sos")) return hardware.startSosBeacon()
        if (lower.contains("clipboard")) return hardware.purgeClipboard()

        if (lower.contains("time") || lower.contains("samay") || lower.contains("baje")) {
            return "Sir, abhi samay ${SimpleDateFormat("hh:mm a", Locale.US).format(Date())} hua hai."
        }
        if (lower.contains("date") || lower.contains("tarikh")) {
            return "Aaj ${SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())} hai, Sir."
        }
        if (lower.contains("battery") || lower.contains("temp") || lower.contains("ram") || lower.contains("status")) {
            hardware.refreshTelemetry(); val t = hardware.telemetry.value
            return "Battery ${t.batteryPct}%, Temp ${t.tempCelsius}°C, Free RAM ${t.freeRamMb} MB, Storage ${t.freeStorageGb} GB."
        }
        if (lower.contains("house party")) { hardware.setProtocol("HOUSE_PARTY"); onThemeChange("HOUSE_PARTY"); return "House Party Red-Alert Protocol active, Sir." }
        if (lower.contains("stealth")) { hardware.setProtocol("STEALTH"); onThemeChange("STEALTH"); return "Stealth AMOLED Protocol active, Sir." }
        if (lower.contains("focus")) { hardware.setProtocol("FOCUS"); onThemeChange("FOCUS"); return "Deep Focus Shield Protocol active, Sir." }
        if (lower.contains("standard") || lower.contains("mark 7")) { hardware.setProtocol("STANDARD"); onThemeChange("STANDARD"); return "Mark-VII Standard Protocol restored, Sir." }

        if (lower.contains("wifi") || lower.contains("wi-fi")) return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
        if (lower.contains("bluetooth")) return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
        if (lower.contains("settings")) return openSettings(Settings.ACTION_SETTINGS, "Device Settings")

        if (lower.startsWith("note:")) return matrix.saveQuickNote(text.substringAfter(":").trim())
        if (lower.startsWith("search notes") || lower.startsWith("rag ")) return matrix.searchOfflineKnowledge(text.replace("search notes", "", true).replace("rag ", "", true).trim())

        val cleanApp = lower.replace("open", "").replace("launch", "").replace("start", "").replace("kholo", "").replace("chalao", "").replace("chala do", "").trim()
        if (cleanApp.length >= 3 && cleanApp != "app") {
            val match = vault.installedApps.value.firstOrNull {
                it.appName.equals(cleanApp, ignoreCase = true) || (cleanApp.length >= 4 && it.appName.lowercase().contains(cleanApp))
            }
            if (match != null) return hardware.launchInstalledAppByName(match.appName, vault)
        }
        return null
    }

    private fun openSettings(action: String, label: String): String = try {
        context.startActivity(Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        "$label open kar diya hai, Sir."
    } catch (e: Exception) { "$label error: ${e.message}" }
}
