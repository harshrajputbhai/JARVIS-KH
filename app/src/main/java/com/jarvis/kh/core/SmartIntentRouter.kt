package com.jarvis.kh.core

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import java.net.URLEncoder

class SmartIntentRouter(
    private val context: Context,
    private val hardware: HardwareTacticalEngine,
    private val vault: SecurityVaultEngine,
    private val matrix: UniversalFeatureMatrix,
    private val onThemeChange: (String) -> Unit
) {
    val godCore = GodCoreEngine(context)

    fun tryExecuteLocal(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()
        godCore.rememberEvent("CMD:$text")

        if (godCore.pendingSongClarification && !isExplicitNonSongCommand(lower)) {
            godCore.setPendingSongPrompt(false)
            val resolvedQuery = buildSongQueryFromPreference(text, lower)
            return playMediaQuery(resolvedQuery)
        }

        if (lower.contains("torch on") || lower.contains("light on") || lower.contains("torch jalao")) {
            return hardware.setTorch(true)
        }
        if (lower.contains("torch off") || lower.contains("light off") || lower.contains("torch band")) {
            return hardware.setTorch(false)
        }
        if (lower.contains("sos")) {
            return hardware.startSosBeacon()
        }
        if (lower.contains("clipboard")) {
            return hardware.purgeClipboard()
        }

        if (lower.contains("house party")) {
            hardware.setProtocol("HOUSE_PARTY")
            onThemeChange("HOUSE_PARTY")
            return "House Party Red-Alert Protocol active, Sir. Systems standing by."
        }
        if (lower.contains("stealth")) {
            hardware.setProtocol("STEALTH")
            onThemeChange("STEALTH")
            return "Stealth AMOLED Protocol active, Sir. Low-profile mode engaged."
        }
        if (lower.contains("focus")) {
            hardware.setProtocol("FOCUS")
            onThemeChange("FOCUS")
            return "Deep Focus Shield Protocol active, Sir. Distractions minimized."
        }
        if (lower.contains("standard") || lower.contains("mark 7") || lower.contains("mark vii")) {
            hardware.setProtocol("STANDARD")
            onThemeChange("STANDARD")
            return "Mark-VII Standard Protocol restored, Sir. All core modules online."
        }

        if (lower.contains("storage scale") || lower.contains("heavy status") || lower.contains("module status") || lower.contains("jarvis status")) {
            val metrics = godCore.scanHeavyCatalog()
            val modCount = godCore.modulesSnapshot().count { it.enabled }
            return "J.A.R.V.I.S. Heavy Engine online ($modCount/${godCore.modulesSnapshot().size} modules). Indexed ${metrics.indexedEntries} files, Cache ${"%.1f".format(metrics.cacheMb)} MB, Free ${"%.1f".format(metrics.freeStorageGb)} GB / ${"%.1f".format(metrics.totalStorageGb)} GB (${metrics.targetScaleGb} GB scale)."
        }

        if (lower.contains("memory") || lower.contains("kya yaad") || lower.contains("last command")) {
            val recent = godCore.recentMemory(4)
            return if (recent.isEmpty()) "Abhi koi recent memory trace nahi hai, Sir."
            else "Recent memory log: " + recent.joinToString(" -> ")
        }

        val looksLikeSongIntent =
            lower.startsWith("play ") ||
                lower.endsWith(" chala do") ||
                lower.endsWith(" bajao") ||
                lower.endsWith(" chalao") ||
                lower.endsWith(" chalo") ||
                lower.contains("song") ||
                lower.contains("music") ||
                lower.contains("gaana")

        if (looksLikeSongIntent) {
            val cleaned = text
                .replace(Regex("(?i)^(play|jarvis play|chalo|chalao|bajao)\\s+"), "")
                .replace(Regex("(?i)\\b(song|music|gaana|chalo|chalao|bajao|chala do|on youtube)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

            val genericWords = listOf("", "koi", "kuch", "ek", "bhi", "acha", "accha", "mast", "badiya").toSet()
            if (cleaned.lowercase() in genericWords) {
                godCore.setPendingSongPrompt(true)
                return "Kaunsa song chalana hai Sir? Kya mood, artist ya vibe pasand hai—jaise energetic, chill, Punjabi, Hindi ya lo-fi?"
            }

            return playMediaQuery(cleaned)
        }

        if (lower.contains("wi-fi") || lower.contains("wifi")) {
            return openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi Settings")
        }
        if (lower.contains("bluetooth")) {
            return openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth Settings")
        }

        if (lower.startsWith("search ") || lower.startsWith("google ")) {
            val q = text.replace(Regex("(?i)^(search|google)\\s+"), "").trim()
            if (q.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(SearchManager.QUERY, q)
                }
                if (godCore.safeStartActivity(intent)) {
                    return "Google par '$q' search kar diya hai, Sir."
                }
            }
        }

        return null
    }

    private fun isExplicitNonSongCommand(lower: String): Boolean {
        return lower.contains("torch") ||
            lower.contains("light") ||
            lower.contains("sos") ||
            lower.contains("wifi") ||
            lower.contains("wi-fi") ||
            lower.contains("bluetooth") ||
            lower.contains("stealth") ||
            lower.contains("focus") ||
            lower.contains("house party") ||
            lower.contains("heavy status") ||
            lower.contains("memory")
    }

    private fun buildSongQueryFromPreference(raw: String, lower: String): String {
        return when {
            lower.contains("energetic") || lower.contains("gym") || lower.contains("hype") || lower.contains("fast") ->
                "high energy workout hits playlist"
            lower.contains("chill") || lower.contains("calm") || lower.contains("lo-fi") || lower.contains("lofi") || lower.contains("relax") ->
                "chill lofi vibes playlist"
            lower.contains("punjabi") -> "top punjabi hits songs"
            lower.contains("hindi") || lower.contains("bollywood") -> "top hindi hits songs"
            else -> raw.trim()
        }
    }

    private fun openSettings(action: String, label: String): String {
        val launched = godCore.safeStartActivity(Intent(action))
        return if (launched) "$label open kar diya hai, Sir." else "$label open nahi ho saki is device par, Sir."
    }

    private fun playMediaQuery(query: String): String {
        val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE)
            putExtra(SearchManager.QUERY, query)
            setPackage("com.google.android.youtube")
        }
        if (godCore.safeStartActivity(mediaIntent)) {
            return "YouTube par '$query' play kar raha hoon, Sir."
        }

        val encoded = URLEncoder.encode(query, "UTF-8")
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
        if (godCore.safeStartActivity(webIntent)) {
            return "YouTube par '$query' open kar diya hai, Sir."
        }

        return "Media player launch nahi ho paya, Sir."
    }
}
