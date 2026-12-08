package com.jarvis.kh.core

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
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

        // 1. Hardware & Torch
        if (lower.contains("torch on") || lower.contains("light on") || lower.contains("torch jalao")) return hardware.setTorch(true)
        if (lower.contains("torch off") || lower.contains("light off") || lower.contains("torch band")) return hardware.setTorch(false)
        if (lower.contains("sos")) return hardware.startSosBeacon()
        if (lower.contains("clipboard")) return hardware.purgeClipboard()

        // 2. Time, Date & System Status
        if (lower == "time" || lower.contains("time kya") || lower.contains("samay") || lower.contains("kitne baje")) {
            return "Sir, abhi ${SimpleDateFormat("hh:mm a", Locale.US).format(Date())} baje hain."
        }
        if (lower.contains("date") || lower.contains("tarikh")) {
            return "Aaj ${SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.US).format(Date())} hai, Sir."
        }
        if (lower == "status" || lower.contains("battery") || lower.contains("temp") || lower.contains("ram")) {
            hardware.refreshTelemetry(); val t = hardware.telemetry.value
            return "Battery ${t.batteryPct}%, Temp ${t.tempCelsius}°C, Free RAM ${t.freeRamMb} MB, Storage ${t.freeStorageGb} GB."
        }

        // 3. Tactical Protocols
        if (lower.contains("house party")) { hardware.setProtocol("HOUSE_PARTY"); onThemeChange("HOUSE_PARTY"); return "House Party Red-Alert Protocol active, Sir." }
        if (lower.contains("stealth")) { hardware.setProtocol("STEALTH"); onThemeChange("STEALTH"); return "Stealth AMOLED Protocol active, Sir." }
        if (lower.contains("focus")) { hardware.setProtocol("FOCUS"); onThemeChange("FOCUS"); return "Deep Focus Shield Protocol active, Sir." }
        if (lower.contains("standard") || lower.contains("mark 7")) { hardware.setProtocol("STANDARD"); onThemeChange("STANDARD"); return "Mark-VII Standard Protocol restored, Sir." }

        // 4. Play Song / Video on YouTube or Music App ("High-rated gabru chala do", "play ...")
        if (lower.startsWith("play ") || lower.endsWith(" chala do") || lower.endsWith(" bajao") || lower.endsWith(" chalao") || lower.contains("song")) {
            val query = text
                .replace(Regex("(?i)^(play|jarvis play)\\s+"), "")
                .replace(Regex("(?i)\\s+(chala do|bajao|chalao|on youtube|song)$"), "")
                .trim()
            if (query.isNotEmpty() && !vault.installedApps.value.any { it.appName.equals(query, true) }) {
                return playMediaQuery(query)
            }
        }

        // 5. Settings Shortcuts
        if (lower.contains("wifi") || lower.contains("wi-fi")) return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
        if (lower.contains("bluetooth")) return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
        if (lower.contains("settings")) return openSettings(Settings.ACTION_SETTINGS, "Device Settings")

        // 6. Notes & Offline RAG
        if (lower.startsWith("note:")) return matrix.saveQuickNote(text.substringAfter(":").trim())
        if (lower.startsWith("search notes") || lower.startsWith("rag ")) return matrix.searchOfflineKnowledge(text.replace("search notes", "", true).replace("rag ", "", true).trim())

        // 7. Direct App Launcher
        val cleanApp = lower.replace("open", "").replace("launch", "").replace("start", "").replace("kholo", "").replace("chalao", "").replace("chala do", "").trim()
        if (cleanApp.length >= 3 && cleanApp != "app") {
            val match = vault.installedApps.value.firstOrNull {
                it.appName.equals(cleanApp, ignoreCase = true) || (cleanApp.length >= 4 && it.appName.lowercase().contains(cleanApp))
            }
            if (match != null) return hardware.launchInstalledAppByName(match.appName, vault)
        }
        return null
    }

    private fun playMediaQuery(query: String): String {
        try {
            val ytIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, query)
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(ytIntent)
            return "YouTube par '$query' play kar raha hoon, Sir."
        } catch (_: Exception) {
            return try {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(web)
                "YouTube par '$query' search kar diya hai, Sir."
            } catch (e: Exception) { "Media play error: ${e.message}" }
        }
    }

    private fun openSettings(action: String, label: String): String = try {
        context.startActivity(Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
        "$label open kar diya hai, Sir."
    } catch (e: Exception) { "$label error: ${e.message}" }
}
