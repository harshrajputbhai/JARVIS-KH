package com.jarvis.kh.ui

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.kh.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class ChatEntry(val sender: String, val text: String, val meta: String = "", val isAlert: Boolean = false)

fun parseHexColor(hex: String, fallback: Color): Color = try {
    Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
} catch (_: Exception) { fallback }

@Composable
fun JarvisKhApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val godEngine = remember { GodModeEngine(context) }
    val dna by godEngine.dna.collectAsState()
    val voiceStudio = remember { CustomVoiceStudio(context) }

    val vault = remember { SecurityVaultEngine(context) }
    val hardware = remember { HardwareTacticalEngine(context) }
    val matrix = remember { UniversalFeatureMatrix(context) }
    val messages = remember { mutableStateListOf(ChatEntry("J.A.R.V.I.S. KH", "God-Mode Prime OS online, Sir. All-total atomic customization, external voice packs & auto-detect AI brain armed.")) }

    var voiceMuted by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }

    fun speak(msg: String) {
        if (voiceMuted || !dna.speakRepliesAuto || !ttsReady) return
        val packs = godEngine.voicePacks.value
        val activePack = packs.firstOrNull { it.id == dna.activeVoiceId }
        if (activePack?.clipPath?.isNotEmpty() == true) {
            voiceStudio.playClip(File(activePack.clipPath))
            return
        }
        try {
            val locParts = (activePack?.locale ?: "en-IN").split("-")
            val loc = if (locParts.size >= 2) Locale(locParts[0], locParts[1]) else Locale("en", "IN")
            ttsEngine?.language = loc
            if (activePack?.sourceType == "SYSTEM_TTS") {
                ttsEngine?.voices?.firstOrNull { it.name == activePack.engineOrUrl }?.let { ttsEngine?.voice = it }
            }
            ttsEngine?.setPitch(dna.voicePitch)
            ttsEngine?.setSpeechRate(dna.voiceRate)
            ttsEngine?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "jkh_${System.currentTimeMillis()}")
        } catch (_: Exception) {}
    }

    DisposableEffect(Unit) {
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                val sysVoices = try {
                    tts.voices?.take(25)?.map { v ->
                        VoiceModulePack("sys_${v.name}", "System: ${v.name}", "SYSTEM_TTS", v.name, v.locale.toLanguageTag(), dna.voicePitch, dna.voiceRate)
                    }.orEmpty()
                } catch (_: Exception) { emptyList() }
                godEngine.reloadAllVoiceModules(sysVoices)
            }
        }
        ttsEngine = tts
        onDispose { try { tts.stop(); tts.shutdown() } catch (_: Exception) {} }
    }

    val sentinel = remember { PrimeSentinelEngine(context) { m -> messages.add(ChatEntry("SENTINEL", m, isAlert = true)); speak(m) } }
    val brainRouter = remember { HybridBrainRouter(vault, sentinel) }
    val smartRouter = remember {
        SmartIntentRouter(context, hardware, vault, matrix) { theme ->
            when (theme) {
                "HOUSE_PARTY" -> godEngine.updateDna(dna.copy(primaryHex = "#FF3D57", accentHex = "#FFD740"))
                "STEALTH" -> godEngine.updateDna(dna.copy(primaryHex = "#00E676", bgHex = "#000000", cardHex = "#070A0E"))
                "FOCUS" -> godEngine.updateDna(dna.copy(primaryHex = "#FFD740", accentHex = "#00E5FF"))
                else -> godEngine.resetToDefault()
            }
        }
    }

    var apiSlots by remember { mutableStateOf<List<CloudApiSlot>>(emptyList()) }
    suspend fun reloadApiSlots() {
        val secrets = vault.loadAllSecrets()
        val raw = secrets["cloud_slots_json"] ?: "[]"
        apiSlots = try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CloudApiSlot(o.optString("provider", "AUTO"), o.optString("model", ""), o.getString("apiKey"), o.optString("customEndpoint", ""))
            }
        } catch (_: Exception) { emptyList() }
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var inputCmd by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    val pendingOtp by vault.pendingApproval.collectAsState()

    fun executeCommand(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return
        messages.add(ChatEntry("YOU", text))
        val lower = text.lowercase()

        if (pendingOtp != null && (lower == "approve" || lower == "allow" || lower == "yes" || lower == "ha")) {
            val r = vault.resolveGatekeeper(true); messages.add(ChatEntry("GATEKEEPER", r)); speak(r); return
        }
        if (pendingOtp != null && (lower == "block" || lower == "deny" || lower == "no" || lower == "roko")) {
            val r = vault.resolveGatekeeper(false); messages.add(ChatEntry("GATEKEEPER", r, isAlert = true)); speak(r); return
        }

        val instant = smartRouter.tryExecuteLocal(text)
        if (instant != null) { messages.add(ChatEntry("J.A.R.V.I.S. TACTICAL", instant)); speak(instant); return }

        isThinking = true
        scope.launch {
            val res = brainRouter.ask("${dna.systemPersonaPrompt}\nUser: $text", apiSlots)
            isThinking = false
            messages.add(ChatEntry("J.A.R.V.I.S. [${res.activeSource}]", res.text, meta = res.failoverNotice ?: "", isAlert = res.failoverNotice != null))
            speak(res.text)
        }
    }

    val voiceBridge = remember { VoiceNeuralBridge(context) { spoken -> executeCommand(spoken) } }
    DisposableEffect(Unit) { onDispose { voiceBridge.destroy() } }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voiceBridge.startListening("en-IN")
        else messages.add(ChatEntry("VOICE", "Mic permission deny ho gayi hai, Sir.", isAlert = true))
    }

    LaunchedEffect(Unit) {
        delay(200)
        vault.scanInstalledApps()
        reloadApiSlots()
        sentinel.startRealTimeScanning()
        hardware.refreshTelemetry()
    }

    val primaryColor = parseHexColor(dna.primaryHex, Color(0xFF00E5FF))
    val secondaryColor = parseHexColor(dna.secondaryHex, Color(0xFF00BFA5))
    val bgColor = parseHexColor(dna.bgHex, Color(0xFF040811))
    val cardColor = parseHexColor(dna.cardHex, Color(0xFF0B1324))
    val textPrimary = parseHexColor(dna.textPrimaryHex, Color.White)
    val accentColor = parseHexColor(dna.accentHex, Color(0xFFFF9100))
    val dangerColor = parseHexColor(dna.dangerHex, Color(0xFFFF3D57))

    val activeFont = remember(dna.selectedFontFile) {
        when (dna.selectedFontFile) {
            "SYSTEM_MONOSPACE" -> FontFamily.Monospace
            "SYSTEM_SANS" -> FontFamily.SansSerif
            "SYSTEM_SERIF" -> FontFamily.Serif
            else -> {
                val f = File(godEngine.fontsDir, dna.selectedFontFile)
                if (f.exists()) try { FontFamily(Typeface(android.graphics.Typeface.createFromFile(f))) } catch (_: Exception) { FontFamily.Monospace }
                else FontFamily.Monospace
            }
        }
    }

    val wallpaperBmp = remember(dna.wallpaperFile) {
        if (dna.wallpaperFile == "NONE") null
        else {
            val f = File(godEngine.rootDir, dna.wallpaperFile)
            if (f.exists()) try { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() } catch (_: Exception) { null } else null
        }
    }

    val netState by sentinel.networkState.collectAsState()
    val telemetry by hardware.telemetry.collectAsState()
    val allFeatures by matrix.features.collectAsState()
    val isListening by voiceBridge.isListening.collectAsState()
    val handsFree by voiceBridge.handsFreeLoop.collectAsState()
    val partialSpeech by voiceBridge.partialText.collectAsState()
    val voiceStatus by voiceBridge.voiceStatus.collectAsState()
    val hasStorage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else true

    Box(modifier = Modifier.fillMaxSize().background(bgColor)) {
        if (wallpaperBmp != null) {
            Image(
                bitmap = wallpaperBmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = dna.wallpaperAlpha,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)) {
            if (dna.showHeaderTelemetry) {
                Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = cardColor.copy(alpha = 0.92f), border = BorderStroke(dna.borderWidthDp.dp, primaryColor.copy(alpha = 0.65f)), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(dna.cardPaddingDp.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("J.A.R.V.I.S. KH // GOD OS", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = (14f * dna.fontScale).sp, fontFamily = activeFont)
                            Text("NET: ${netState.transport} | BAT: ${telemetry.batteryPct}% (${telemetry.tempCelsius}°C)", color = if (netState.suspectedNoRecharge) dangerColor else secondaryColor, fontSize = (10f * dna.fontScale).sp, fontFamily = activeFont)
                        }
                        OutlinedButton(onClick = { voiceMuted = !voiceMuted }, border = BorderStroke(1.dp, if (voiceMuted) dangerColor else primaryColor)) {
                            Text(if (voiceMuted) "🔇 MUTE" else "🔊 TTS", color = if (voiceMuted) dangerColor else primaryColor, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (!hasStorage && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Spacer(Modifier.height(4.dp))
                Surface(shape = RoundedCornerShape(8.dp), color = dangerColor.copy(alpha = 0.16f), border = BorderStroke(1.dp, dangerColor),
                    modifier = Modifier.fillMaxWidth().clickable {
                        try { context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))) } catch (_: Exception) {}
                    }) { Text("⚠️ Tap to grant All-Files Access (/sdcard/JARVIS_KH/)", color = dangerColor, fontSize = 10.sp, modifier = Modifier.padding(7.dp)) }
            }

            pendingOtp?.let { req ->
                Spacer(Modifier.height(4.dp))
                Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = dangerColor.copy(alpha = 0.22f), border = BorderStroke(1.5.dp, dangerColor), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("🛡️ GATEKEEPER [${req.id}]: ${req.targetAppOrAction}", color = dangerColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Button(onClick = { val r = vault.resolveGatekeeper(true); messages.add(ChatEntry("GATEKEEPER", r)); speak(r) }, colors = ButtonDefaults.buttonColors(containerColor = primaryColor)) { Text("APPROVE", color = Color.Black, fontSize = 10.sp) }
                            OutlinedButton(onClick = { val r = vault.resolveGatekeeper(false); messages.add(ChatEntry("GATEKEEPER", r, isAlert = true)); speak(r) }, border = BorderStroke(1.dp, dangerColor)) { Text("DENY", color = dangerColor, fontSize = 10.sp) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(dna.elementSpacingDp.dp))
            val tabs = listOf("HUD", "GOD SETTINGS", "265 MATRIX", "SLOTS")
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tabs.forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Surface(shape = RoundedCornerShape(18.dp), color = if (sel) primaryColor else cardColor, border = BorderStroke(dna.borderWidthDp.dp, primaryColor.copy(alpha = 0.5f)), modifier = Modifier.clickable { activeTab = idx }) {
                        Text(label, color = if (sel) Color.Black else primaryColor, fontWeight = FontWeight.Bold, fontSize = (10f * dna.fontScale).sp, fontFamily = activeFont, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }

            Spacer(Modifier.height(dna.elementSpacingDp.dp))
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (activeTab) {
                    0 -> Column(modifier = Modifier.fillMaxSize()) {
                        if (dna.showArcReactor) {
                            Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = cardColor.copy(alpha = 0.92f), border = BorderStroke(dna.borderWidthDp.dp, primaryColor.copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(dna.cardPaddingDp.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ArcReactorCore(primaryColor, if (isListening) dangerColor else accentColor, dna.reactorSpeedMs, Modifier.size(dna.reactorSizeDp.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(if (partialSpeech.isNotEmpty()) "Hearing: $partialSpeech" else "$voiceStatus • ${telemetry.activeProtocol}", color = if (isListening) accentColor else textPrimary, fontSize = (11f * dna.fontScale).sp, fontFamily = activeFont)
                                            Text("RAM: ${telemetry.freeRamMb}/${telemetry.totalRamMb}MB | Storage: ${telemetry.freeStorageGb}GB", color = secondaryColor, fontSize = (9f * dna.fontScale).sp, fontFamily = activeFont)
                                        }
                                    }
                                    if (dna.showQuickActionBar) {
                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            OutlinedButton(onClick = { executeCommand(if (telemetry.torchOn) "torch off" else "torch on") }) { Text(if (telemetry.torchOn) "🔦 OFF" else "🔦 ON", color = accentColor, fontSize = 9.sp) }
                                            OutlinedButton(onClick = { executeCommand("sos") }) { Text("🚨 SOS", color = dangerColor, fontSize = 9.sp) }
                                            OutlinedButton(onClick = { executeCommand("status") }) { Text("📊 STATUS", color = primaryColor, fontSize = 9.sp) }
                                            OutlinedButton(onClick = { executeCommand("time") }) { Text("⏰ TIME", color = secondaryColor, fontSize = 9.sp) }
                                            OutlinedButton(onClick = { executeCommand("youtube") }) { Text("▶️ YOUTUBE", color = primaryColor, fontSize = 9.sp) }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(dna.elementSpacingDp.dp))
                        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(dna.elementSpacingDp.dp)) {
                            items(messages) { msg ->
                                val col = if (msg.isAlert) dangerColor else if (msg.sender == "YOU") accentColor else primaryColor
                                Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = cardColor.copy(alpha = 0.92f), border = BorderStroke(dna.borderWidthDp.dp, col.copy(alpha = 0.6f)), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(dna.cardPaddingDp.dp)) {
                                        Text(msg.sender, color = col, fontWeight = FontWeight.Bold, fontSize = (10f * dna.fontScale).sp, fontFamily = activeFont)
                                        Text(msg.text, color = textPrimary, fontSize = (12f * dna.fontScale).sp, fontFamily = activeFont)
                                    }
                                }
                            }
                        }
                        if (isThinking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = primaryColor)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Button(onClick = {
                                if (!voiceBridge.hasMicPermission()) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                else if (isListening) voiceBridge.stopListening() else voiceBridge.startListening("en-IN")
                            }, colors = ButtonDefaults.buttonColors(containerColor = if (isListening) dangerColor else accentColor)) { Text(if (isListening) "⏹️" else "🎙️", fontSize = 14.sp) }
                            OutlinedButton(onClick = {
                                if (!voiceBridge.hasMicPermission()) micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                else voiceBridge.setHandsFree(!handsFree, "en-IN")
                            }, border = BorderStroke(1.dp, if (handsFree) dangerColor else primaryColor)) { Text(if (handsFree) "🔁ON" else "🔁", color = if (handsFree) dangerColor else primaryColor, fontSize = 11.sp) }
                            OutlinedTextField(value = inputCmd, onValueChange = { inputCmd = it }, placeholder = { Text("Speak or type...", color = Color.Gray, fontSize = 11.sp) }, modifier = Modifier.weight(1f), singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = primaryColor, unfocusedBorderColor = primaryColor.copy(alpha = 0.4f), focusedTextColor = textPrimary, unfocusedTextColor = textPrimary))
                            Button(onClick = { val c = inputCmd; inputCmd = ""; executeCommand(c) }, colors = ButtonDefaults.buttonColors(containerColor = primaryColor)) { Text("EXEC", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                        }
                    }

                    1 -> GodSettingsDeck(
                        dna = dna, godEngine = godEngine, voiceStudio = voiceStudio,
                        vault = vault, sentinel = sentinel, hardware = hardware,
                        apiSlots = apiSlots,
                        onSaveApiSlots = { updated ->
                            apiSlots = updated
                            scope.launch {
                                val arr = JSONArray()
                                updated.forEach { s -> arr.put(JSONObject().put("provider", s.provider).put("model", s.model).put("apiKey", s.apiKey).put("customEndpoint", s.customEndpoint)) }
                                vault.saveSecret("cloud_slots_json", arr.toString())
                            }
                        },
                        onSelectSystemVoice = { vp ->
                            if (vp.sourceType == "SYSTEM_TTS") {
                                ttsEngine?.voices?.firstOrNull { it.name == vp.engineOrUrl }?.let { ttsEngine?.voice = it }
                            }
                        },
                        onSpeakTest = { speak(it) },
                        onLog = { messages.add(ChatEntry("GOD ENGINE", it)) }
                    )

                    2 -> {
                        var q by remember { mutableStateOf("") }
                        val filtered = remember(allFeatures, q) { if (q.isBlank()) allFeatures else allFeatures.filter { it.title.contains(q, true) || it.domain.contains(q, true) } }
                        Column(modifier = Modifier.fillMaxSize()) {
                            OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text("Search 265 features (${allFeatures.count { it.enabled }} active)...", color = Color.Gray, fontSize = 11.sp) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Spacer(Modifier.height(5.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(filtered, key = { it.id }) { f ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = cardColor, border = BorderStroke(1.dp, if (f.enabled) primaryColor.copy(alpha = 0.4f) else Color.DarkGray)) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${f.code} • ${f.title}", color = if (f.enabled) primaryColor else Color.Gray, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                                Text("${f.domain} | ${f.commandHint}", color = Color(0xFFB0BEC5), fontSize = 9.sp)
                                            }
                                            Switch(checked = f.enabled, onCheckedChange = { matrix.toggleFeature(f.id, it) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val slots by sentinel.moduleSlots.collectAsState()
                        var modName by remember { mutableStateOf("custom_rule") }
                        var modJson by remember { mutableStateOf("""{"slot":"dynamic_jmod_bus","action":"auto_guard","enabled":true}""") }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(slots) { s ->
                                Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = cardColor, border = BorderStroke(1.dp, if (s.enabled) primaryColor.copy(alpha = 0.5f) else Color.DarkGray)) {
                                    Column(modifier = Modifier.padding(9.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(s.title, color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                Text("${s.category} • ${s.healthStatus}", color = accentColor, fontSize = 9.sp)
                                            }
                                            Switch(checked = s.enabled, onCheckedChange = { sentinel.toggleSlot(s.slotId, it) })
                                        }
                                        Text("Sources: ${s.acceptedSources.joinToString(", ")}", color = Color(0xFFB0BEC5), fontSize = 9.sp)
                                    }
                                }
                            }
                            item {
                                Surface(shape = RoundedCornerShape(dna.cornerRadiusDp.dp), color = cardColor, border = BorderStroke(1.dp, accentColor)) {
                                    Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text("IN-APP MODULE INJECTOR", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        OutlinedTextField(value = modName, onValueChange = { modName = it }, label = { Text("File Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                        OutlinedTextField(value = modJson, onValueChange = { modJson = it }, label = { Text("JSON Schema") }, modifier = Modifier.fillMaxWidth())
                                        Button(onClick = { val r = sentinel.installCustomModuleJson(modName, modJson); messages.add(ChatEntry("MODULE BUS", r)); speak(r) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                                            Text("INJECT LIVE MODULE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArcReactorCore(primaryColor: Color, accentColor: Color, speedMs: Int, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "arc")
    val angle by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(speedMs.coerceIn(500, 12000), easing = LinearEasing)), label = "rot")
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(primaryColor.copy(alpha = 0.16f), r, c)
        drawArc(primaryColor, angle, 240f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        drawArc(accentColor, -angle * 1.5f, 150f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(accentColor, r * 0.25f, c)
    }
}
