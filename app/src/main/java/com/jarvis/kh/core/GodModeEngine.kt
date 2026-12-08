package com.jarvis.kh.core

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

data class VoiceModulePack(
    val id: String,
    val name: String,
    val sourceType: String, // SYSTEM_TTS, EXTERNAL_JSON_PACK, RECORDED_CLIP, REMOTE_TTS_URL
    val engineOrUrl: String,
    val locale: String,
    val pitch: Float,
    val rate: Float,
    val clipPath: String = ""
)

data class GodModeDna(
    // 1. Atomic Colors
    val primaryHex: String = "#00E5FF",
    val secondaryHex: String = "#00BFA5",
    val bgHex: String = "#040811",
    val cardHex: String = "#0B1324",
    val textPrimaryHex: String = "#FFFFFF",
    val textMutedHex: String = "#90A4AE",
    val accentHex: String = "#FF9100",
    val dangerHex: String = "#FF3D57",
    // 2. Geometry & Every-Inch Layout
    val cornerRadiusDp: Float = 12f,
    val borderWidthDp: Float = 1.0f,
    val cardPaddingDp: Float = 10f,
    val elementSpacingDp: Float = 6f,
    val fontScale: Float = 1.0f,
    val selectedFontFile: String = "SYSTEM_MONOSPACE",
    val wallpaperFile: String = "NONE",
    val wallpaperAlpha: Float = 0.25f,
    // 3. Arc Reactor & HUD Mechanics
    val reactorSizeDp: Float = 48f,
    val reactorSpeedMs: Int = 3600,
    val reactorRings: Int = 3,
    val showHeaderTelemetry: Boolean = true,
    val showArcReactor: Boolean = true,
    val showQuickActionBar: Boolean = true,
    val showChatMetadata: Boolean = true,
    val compactChatBubbles: Boolean = false,
    // 4. Voice & Brain Behavior
    val activeVoiceId: String = "sys_default",
    val voicePitch: Float = 0.95f,
    val voiceRate: Float = 1.02f,
    val speakRepliesAuto: Boolean = true,
    val continuousHandsFreeDefault: Boolean = false,
    val systemPersonaPrompt: String = "You are J.A.R.V.I.S. KH Prime OS, an ultra-intelligent personal AI created for Sir.",
    val autoClipboardClearSec: Int = 0,
    val thermalAlertThresholdC: Float = 42.0f
)

class GodModeEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_kh_god_dna", Context.MODE_PRIVATE)
    val rootDir = File(Environment.getExternalStorageDirectory(), "JARVIS_KH")
    val voicesDir = File(rootDir, "voices")
    val fontsDir = File(rootDir, "fonts")
    val themesDir = File(rootDir, "themes")

    private val _dna = MutableStateFlow(loadDna())
    val dna: StateFlow<GodModeDna> = _dna

    private val _voicePacks = MutableStateFlow<List<VoiceModulePack>>(emptyList())
    val voicePacks: StateFlow<List<VoiceModulePack>> = _voicePacks

    init {
        try {
            listOf(rootDir, voicesDir, fontsDir, themesDir).forEach { it.mkdirs() }
            val sampleVoice = File(voicesDir, "stark_uk_command.jvoice.json")
            if (!sampleVoice.exists()) {
                sampleVoice.writeText(
                    """{"id":"ext_stark_uk","name":"J.A.R.V.I.S. Stark UK Module","sourceType":"EXTERNAL_JSON_PACK","engineOrUrl":"","locale":"en-GB","pitch":0.88,"rate":1.04}"""
                )
            }
        } catch (_: Exception) {}
    }

    fun updateDna(newDna: GodModeDna) {
        _dna.value = newDna
        prefs.edit().putString("dna_json", toJson(newDna).toString()).apply()
    }

    fun resetToDefault() = updateDna(GodModeDna())

    fun exportDnaToFile(fileName: String): String = try {
        themesDir.mkdirs()
        val safe = fileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "god_theme" }
        val f = File(themesDir, "$safe.jgod.json")
        f.writeText(toJson(_dna.value).toString(2))
        "Full App DNA exported to /sdcard/JARVIS_KH/themes/${f.name}"
    } catch (e: Exception) { "Export failed: ${e.message}" }

    fun importDnaFromJson(rawJson: String): String = try {
        val parsed = fromJson(JSONObject(rawJson))
        updateDna(parsed)
        "God-Mode DNA imported & applied live across entire app, Sir!"
    } catch (e: Exception) { "Invalid JSON DNA: ${e.message}" }

    fun listExternalFonts(): List<String> =
        listOf("SYSTEM_MONOSPACE", "SYSTEM_SANS", "SYSTEM_SERIF") +
            fontsDir.listFiles()?.filter { it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true) }?.map { it.name }.orEmpty()

    fun listWallpapers(): List<String> =
        listOf("NONE") +
            rootDir.listFiles()?.filter { it.name.endsWith(".jpg", true) || it.name.endsWith(".png", true) || it.name.endsWith(".webp", true) }?.map { it.name }.orEmpty()

    fun reloadAllVoiceModules(systemVoices: List<VoiceModulePack>) {
        val list = mutableListOf<VoiceModulePack>()
        list.addAll(systemVoices)

        // External .jvoice.json packs dropped in /sdcard/JARVIS_KH/voices/
        voicesDir.listFiles()?.filter { it.name.endsWith(".jvoice.json") }?.forEach { f ->
            try {
                val o = JSONObject(f.readText())
                list.add(
                    VoiceModulePack(
                        id = o.optString("id", f.nameWithoutExtension),
                        name = o.optString("name", f.nameWithoutExtension),
                        sourceType = o.optString("sourceType", "EXTERNAL_JSON_PACK"),
                        engineOrUrl = o.optString("engineOrUrl", ""),
                        locale = o.optString("locale", "en-IN"),
                        pitch = o.optDouble("pitch", 0.95).toFloat(),
                        rate = o.optDouble("rate", 1.0).toFloat()
                    )
                )
            } catch (_: Exception) {}
        }

        // Recorded / External audio voice clips (.m4a, .wav, .mp3)
        voicesDir.listFiles()?.filter { it.name.endsWith(".m4a") || it.name.endsWith(".wav") || it.name.endsWith(".mp3") }?.forEach { f ->
            list.add(
                VoiceModulePack(
                    id = "clip_${f.name}",
                    name = "🎙️ Voice Clip: ${f.nameWithoutExtension}",
                    sourceType = "RECORDED_CLIP",
                    engineOrUrl = "",
                    locale = "en-IN",
                    pitch = 1.0f,
                    rate = 1.0f,
                    clipPath = f.absolutePath
                )
            )
        }
        _voicePacks.value = list
    }

    fun installExternalVoiceModule(name: String, locale: String, pitch: Float, rate: Float, remoteUrl: String): String = try {
        voicesDir.mkdirs()
        val safe = name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "custom_voice" }
        val obj = JSONObject()
            .put("id", "ext_$safe")
            .put("name", name)
            .put("sourceType", if (remoteUrl.isNotBlank()) "REMOTE_TTS_URL" else "EXTERNAL_JSON_PACK")
            .put("engineOrUrl", remoteUrl.trim())
            .put("locale", locale)
            .put("pitch", pitch.toDouble())
            .put("rate", rate.toDouble())
        File(voicesDir, "$safe.jvoice.json").writeText(obj.toString(2))
        "Voice module '$name' saved to /sdcard/JARVIS_KH/voices/$safe.jvoice.json!"
    } catch (e: Exception) { "Voice module error: ${e.message}" }

    private fun loadDna(): GodModeDna {
        val raw = prefs.getString("dna_json", null) ?: return GodModeDna()
        return try { fromJson(JSONObject(raw)) } catch (_: Exception) { GodModeDna() }
    }

    private fun toJson(d: GodModeDna): JSONObject = JSONObject()
        .put("primaryHex", d.primaryHex).put("secondaryHex", d.secondaryHex).put("bgHex", d.bgHex)
        .put("cardHex", d.cardHex).put("textPrimaryHex", d.textPrimaryHex).put("textMutedHex", d.textMutedHex)
        .put("accentHex", d.accentHex).put("dangerHex", d.dangerHex)
        .put("cornerRadiusDp", d.cornerRadiusDp.toDouble()).put("borderWidthDp", d.borderWidthDp.toDouble())
        .put("cardPaddingDp", d.cardPaddingDp.toDouble()).put("elementSpacingDp", d.elementSpacingDp.toDouble())
        .put("fontScale", d.fontScale.toDouble()).put("selectedFontFile", d.selectedFontFile)
        .put("wallpaperFile", d.wallpaperFile).put("wallpaperAlpha", d.wallpaperAlpha.toDouble())
        .put("reactorSizeDp", d.reactorSizeDp.toDouble()).put("reactorSpeedMs", d.reactorSpeedMs)
        .put("reactorRings", d.reactorRings).put("showHeaderTelemetry", d.showHeaderTelemetry)
        .put("showArcReactor", d.showArcReactor).put("showQuickActionBar", d.showQuickActionBar)
        .put("showChatMetadata", d.showChatMetadata).put("compactChatBubbles", d.compactChatBubbles)
        .put("activeVoiceId", d.activeVoiceId).put("voicePitch", d.voicePitch.toDouble())
        .put("voiceRate", d.voiceRate.toDouble()).put("speakRepliesAuto", d.speakRepliesAuto)
        .put("continuousHandsFreeDefault", d.continuousHandsFreeDefault)
        .put("systemPersonaPrompt", d.systemPersonaPrompt)
        .put("autoClipboardClearSec", d.autoClipboardClearSec)
        .put("thermalAlertThresholdC", d.thermalAlertThresholdC.toDouble())

    private fun fromJson(o: JSONObject): GodModeDna = GodModeDna(
        primaryHex = o.optString("primaryHex", "#00E5FF"),
        secondaryHex = o.optString("secondaryHex", "#00BFA5"),
        bgHex = o.optString("bgHex", "#040811"),
        cardHex = o.optString("cardHex", "#0B1324"),
        textPrimaryHex = o.optString("textPrimaryHex", "#FFFFFF"),
        textMutedHex = o.optString("textMutedHex", "#90A4AE"),
        accentHex = o.optString("accentHex", "#FF9100"),
        dangerHex = o.optString("dangerHex", "#FF3D57"),
        cornerRadiusDp = o.optDouble("cornerRadiusDp", 12.0).toFloat(),
        borderWidthDp = o.optDouble("borderWidthDp", 1.0).toFloat(),
        cardPaddingDp = o.optDouble("cardPaddingDp", 10.0).toFloat(),
        elementSpacingDp = o.optDouble("elementSpacingDp", 6.0).toFloat(),
        fontScale = o.optDouble("fontScale", 1.0).toFloat(),
        selectedFontFile = o.optString("selectedFontFile", "SYSTEM_MONOSPACE"),
        wallpaperFile = o.optString("wallpaperFile", "NONE"),
        wallpaperAlpha = o.optDouble("wallpaperAlpha", 0.25).toFloat(),
        reactorSizeDp = o.optDouble("reactorSizeDp", 48.0).toFloat(),
        reactorSpeedMs = o.optInt("reactorSpeedMs", 3600),
        reactorRings = o.optInt("reactorRings", 3),
        showHeaderTelemetry = o.optBoolean("showHeaderTelemetry", true),
        showArcReactor = o.optBoolean("showArcReactor", true),
        showQuickActionBar = o.optBoolean("showQuickActionBar", true),
        showChatMetadata = o.optBoolean("showChatMetadata", true),
        compactChatBubbles = o.optBoolean("compactChatBubbles", false),
        activeVoiceId = o.optString("activeVoiceId", "sys_default"),
        voicePitch = o.optDouble("voicePitch", 0.95).toFloat(),
        voiceRate = o.optDouble("voiceRate", 1.02).toFloat(),
        speakRepliesAuto = o.optBoolean("speakRepliesAuto", true),
        continuousHandsFreeDefault = o.optBoolean("continuousHandsFreeDefault", false),
        systemPersonaPrompt = o.optString("systemPersonaPrompt", "You are J.A.R.V.I.S. KH Prime OS."),
        autoClipboardClearSec = o.optInt("autoClipboardClearSec", 0),
        thermalAlertThresholdC = o.optDouble("thermalAlertThresholdC", 42.0).toFloat()
    )
}
