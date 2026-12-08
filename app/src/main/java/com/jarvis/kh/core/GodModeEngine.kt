package com.jarvis.kh.core

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

data class VoiceModulePack(
    val id: String,
    val name: String,
    val sourceType: String,
    val engineOrUrl: String,
    val locale: String,
    val pitch: Float,
    val rate: Float,
    val clipPath: String = ""
)

data class GodModeDna(
    // Identity & Naming (Every Inch)
    val appTitleText: String = "J.A.R.V.I.S. KH // GOD OS",
    val assistantName: String = "J.A.R.V.I.S.",
    val avatarImageFile: String = "NONE",
    val tab0Name: String = "HUD",
    val tab1Name: String = "GOD SETTINGS",
    val tab2Name: String = "265 MATRIX",
    val tab3Name: String = "SLOTS",
    // Atomic Colors
    val primaryHex: String = "#00E5FF",
    val secondaryHex: String = "#00BFA5",
    val bgHex: String = "#040811",
    val cardHex: String = "#0B1324",
    val textPrimaryHex: String = "#FFFFFF",
    val textMutedHex: String = "#90A4AE",
    val accentHex: String = "#FF9100",
    val dangerHex: String = "#FF3D57",
    // Geometry & Layout
    val cornerRadiusDp: Float = 12f,
    val borderWidthDp: Float = 1.0f,
    val cardPaddingDp: Float = 10f,
    val elementSpacingDp: Float = 6f,
    val fontScale: Float = 1.0f,
    val selectedFontFile: String = "SYSTEM_MONOSPACE",
    val wallpaperFile: String = "NONE",
    val wallpaperAlpha: Float = 0.25f,
    // Arc Reactor & HUD Mechanics
    val reactorSizeDp: Float = 48f,
    val reactorSpeedMs: Int = 3600,
    val showHeaderTelemetry: Boolean = true,
    val showArcReactor: Boolean = true,
    val showQuickActionBar: Boolean = true,
    // Voice & Human Persona
    val activeVoiceId: String = "sys_default",
    val voicePitch: Float = 0.95f,
    val voiceRate: Float = 1.04f,
    val speakRepliesAuto: Boolean = true,
    val systemPersonaPrompt: String = "You are J.A.R.V.I.S., a real human-like intelligent AI companion for Sir. Speak naturally in crisp 1-2 sentences in Hinglish like a smart human partner. Never give long robotic lectures unless Sir asks for detailed explanation."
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
                    """{"id":"ext_stark_uk","name":"J.A.R.V.I.S. Stark UK Module","sourceType":"EXTERNAL_JSON_PACK","engineOrUrl":"","locale":"en-GB","pitch":0.88,"rate":1.05}"""
                )
            }
        } catch (_: Exception) {}
    }

    fun updateDna(newDna: GodModeDna) {
        _dna.value = newDna
        prefs.edit().putString("dna_json", toJson(newDna).toString()).apply()
    }

    fun resetToDefault() = updateDna(GodModeDna())

    fun switchLauncherAlias(aliasName: String): String = try {
        val pm = context.packageManager
        val aliases = listOf("MainActivity", "AliasFriday", "AliasEdith", "AliasCore")
        aliases.forEach { a ->
            val state = if (a == aliasName) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            pm.setComponentEnabledSetting(ComponentName(context.packageName, "${context.packageName}.$a"), state, PackageManager.DONT_KILL_APP)
        }
        "Home screen launcher identity switched to $aliasName! (Updates on home screen in a few seconds)"
    } catch (e: Exception) { "Launcher switch note: ${e.message}" }

    fun exportDnaToFile(fileName: String): String = try {
        themesDir.mkdirs()
        val safe = fileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "god_theme" }
        val f = File(themesDir, "$safe.jgod.json")
        f.writeText(toJson(_dna.value).toString(2))
        "Full App DNA exported to /sdcard/JARVIS_KH/themes/${f.name}"
    } catch (e: Exception) { "Export failed: ${e.message}" }

    fun importDnaFromJson(rawJson: String): String = try {
        updateDna(fromJson(JSONObject(rawJson)))
        "God-Mode DNA imported & applied live across entire app, Sir!"
    } catch (e: Exception) { "Invalid JSON DNA: ${e.message}" }

    fun listExternalFonts(): List<String> =
        listOf("SYSTEM_MONOSPACE", "SYSTEM_SANS", "SYSTEM_SERIF") +
            fontsDir.listFiles()?.filter { it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true) }?.map { it.name }.orEmpty()

    fun listImagesInRoot(): List<String> =
        listOf("NONE") +
            rootDir.listFiles()?.filter { it.name.endsWith(".jpg", true) || it.name.endsWith(".png", true) || it.name.endsWith(".webp", true) }?.map { it.name }.orEmpty()

    fun reloadAllVoiceModules(systemVoices: List<VoiceModulePack>) {
        val list = mutableListOf<VoiceModulePack>()
        list.addAll(systemVoices)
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
                        rate = o.optDouble("rate", 1.04).toFloat()
                    )
                )
            } catch (_: Exception) {}
        }
        voicesDir.listFiles()?.filter { it.name.endsWith(".m4a") || it.name.endsWith(".wav") || it.name.endsWith(".mp3") }?.forEach { f ->
            list.add(VoiceModulePack("clip_${f.name}", "🎙️ Voice Clip: ${f.nameWithoutExtension}", "RECORDED_CLIP", "", "en-IN", 1.0f, 1.0f, f.absolutePath))
        }
        _voicePacks.value = list
    }

    fun installExternalVoiceModule(name: String, locale: String, pitch: Float, rate: Float, remoteUrl: String): String = try {
        voicesDir.mkdirs()
        val safe = name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "custom_voice" }
        val obj = JSONObject()
            .put("id", "ext_$safe").put("name", name)
            .put("sourceType", if (remoteUrl.isNotBlank()) "REMOTE_TTS_URL" else "EXTERNAL_JSON_PACK")
            .put("engineOrUrl", remoteUrl.trim()).put("locale", locale)
            .put("pitch", pitch.toDouble()).put("rate", rate.toDouble())
        File(voicesDir, "$safe.jvoice.json").writeText(obj.toString(2))
        "Voice module '$name' saved to /sdcard/JARVIS_KH/voices/$safe.jvoice.json!"
    } catch (e: Exception) { "Voice module error: ${e.message}" }

    private fun loadDna(): GodModeDna {
        val raw = prefs.getString("dna_json", null) ?: return GodModeDna()
        return try { fromJson(JSONObject(raw)) } catch (_: Exception) { GodModeDna() }
    }

    private fun toJson(d: GodModeDna): JSONObject = JSONObject()
        .put("appTitleText", d.appTitleText).put("assistantName", d.assistantName)
        .put("avatarImageFile", d.avatarImageFile)
        .put("tab0Name", d.tab0Name).put("tab1Name", d.tab1Name).put("tab2Name", d.tab2Name).put("tab3Name", d.tab3Name)
        .put("primaryHex", d.primaryHex).put("secondaryHex", d.secondaryHex).put("bgHex", d.bgHex)
        .put("cardHex", d.cardHex).put("textPrimaryHex", d.textPrimaryHex).put("textMutedHex", d.textMutedHex)
        .put("accentHex", d.accentHex).put("dangerHex", d.dangerHex)
        .put("cornerRadiusDp", d.cornerRadiusDp.toDouble()).put("borderWidthDp", d.borderWidthDp.toDouble())
        .put("cardPaddingDp", d.cardPaddingDp.toDouble()).put("elementSpacingDp", d.elementSpacingDp.toDouble())
        .put("fontScale", d.fontScale.toDouble()).put("selectedFontFile", d.selectedFontFile)
        .put("wallpaperFile", d.wallpaperFile).put("wallpaperAlpha", d.wallpaperAlpha.toDouble())
        .put("reactorSizeDp", d.reactorSizeDp.toDouble()).put("reactorSpeedMs", d.reactorSpeedMs)
        .put("showHeaderTelemetry", d.showHeaderTelemetry).put("showArcReactor", d.showArcReactor)
        .put("showQuickActionBar", d.showQuickActionBar).put("activeVoiceId", d.activeVoiceId)
        .put("voicePitch", d.voicePitch.toDouble()).put("voiceRate", d.voiceRate.toDouble())
        .put("speakRepliesAuto", d.speakRepliesAuto).put("systemPersonaPrompt", d.systemPersonaPrompt)

    private fun fromJson(o: JSONObject): GodModeDna = GodModeDna(
        appTitleText = o.optString("appTitleText", "J.A.R.V.I.S. KH // GOD OS"),
        assistantName = o.optString("assistantName", "J.A.R.V.I.S."),
        avatarImageFile = o.optString("avatarImageFile", "NONE"),
        tab0Name = o.optString("tab0Name", "HUD"),
        tab1Name = o.optString("tab1Name", "GOD SETTINGS"),
        tab2Name = o.optString("tab2Name", "265 MATRIX"),
        tab3Name = o.optString("tab3Name", "SLOTS"),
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
        showHeaderTelemetry = o.optBoolean("showHeaderTelemetry", true),
        showArcReactor = o.optBoolean("showArcReactor", true),
        showQuickActionBar = o.optBoolean("showQuickActionBar", true),
        activeVoiceId = o.optString("activeVoiceId", "sys_default"),
        voicePitch = o.optDouble("voicePitch", 0.95).toFloat(),
        voiceRate = o.optDouble("voiceRate", 1.04).toFloat(),
        speakRepliesAuto = o.optBoolean("speakRepliesAuto", true),
        systemPersonaPrompt = o.optString("systemPersonaPrompt", "You are J.A.R.V.I.S., a real human-like intelligent AI companion for Sir. Speak naturally in crisp 1-2 sentences in Hinglish.")
    )
}
