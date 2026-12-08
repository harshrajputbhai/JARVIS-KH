package com.jarvis.kh.ui

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.kh.core.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class UiAtomConfig(
    val bgHex: String = "#050912",
    val surfaceHex: String = "#0C1526",
    val primaryHex: String = "#00E5FF",
    val accentHex: String = "#FF9100",
    val dangerHex: String = "#FF3D57",
    val cornerRadius: Float = 12f,
    val borderWidth: Float = 1.2f,
    val fontScale: Float = 1.0f,
    val customFontName: String = "SYSTEM_MONO"
)

fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        Color(android.graphics.Color.parseColor("#$clean"))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun JarvisKhApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    var voicePitch by remember { mutableFloatStateOf(0.95f) }
    var voiceRate by remember { mutableFloatStateOf(1.02f) }
    var selectedLang by remember { mutableStateOf("Hinglish") }
    var voiceMuted by remember { mutableStateOf(false) }

    val speak: (String) -> Unit = { msg ->
        if (!voiceMuted && ttsReady) {
            tts?.setPitch(voicePitch)
            tts?.setSpeechRate(voiceRate)
            tts?.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "kh_${System.currentTimeMillis()}")
        }
    }

    val vault = remember { SecurityVaultEngine(context) }
    val sentinel = remember {
        PrimeSentinelEngine(context) { alertMsg ->
            speak(alertMsg)
        }
    }
    val brain = remember { HybridBrainRouter(vault, sentinel) }

    var activeTab by remember { mutableIntStateOf(0) }
    var atoms by remember { mutableStateOf(UiAtomConfig()) }
    var apiSlots by remember { mutableStateOf<List<CloudApiSlot>>(emptyList()) }
    var chatFeed by remember {
        mutableStateOf(
            listOf(
                "J.A.R.V.I.S. KH" to "Mark-VII Prime Kernel online, Sir. All real-time sentinels, AES-256 vault, and zero-trust firewalls are active."
            )
        )
    }
    var commandInput by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("en", "IN")
                ttsReady = true
            }
        }
        sentinel.startRealTimeScanning()
        vault.scanInstalledApps()
        val secrets = vault.loadAllSecrets()
        secrets["api_slots_json"]?.let { raw ->
            try {
                val arr = JSONArray(raw)
                val list = mutableListOf<CloudApiSlot>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        CloudApiSlot(
                            id = o.optString("id"),
                            provider = o.optString("provider"),
                            model = o.optString("model"),
                            apiKey = o.optString("apiKey"),
                            customEndpoint = o.optString("customEndpoint")
                        )
                    )
                }
                apiSlots = list
            } catch (_: Exception) {}
        }
    }

    DisposableEffect(Unit) {
        onDispose { tts?.shutdown() }
    }

    val netState by sentinel.networkState.collectAsState()
    val moduleSlots by sentinel.moduleSlots.collectAsState()
    val scanFeed by sentinel.liveScanFeed.collectAsState()
    val installedApps by vault.installedApps.collectAsState()
    val pendingGate by vault.pendingApproval.collectAsState()
    val auditLogs by vault.auditLogs.collectAsState()

    val bgColor = parseHexColor(atoms.bgHex, Color(0xFF050912))
    val surfaceColor = parseHexColor(atoms.surfaceHex, Color(0xFF0C1526))
    val primaryColor = parseHexColor(atoms.primaryHex, Color(0xFF00E5FF))
    val accentColor = parseHexColor(atoms.accentHex, Color(0xFFFF9100))
    val dangerColor = parseHexColor(atoms.dangerHex, Color(0xFFFF3D57))
    val shape = RoundedCornerShape(atoms.cornerRadius.dp)
    val border = BorderStroke(atoms.borderWidth.dp, primaryColor.copy(alpha = 0.45f))

    val activeFontFamily = remember(atoms.customFontName) {
        if (atoms.customFontName == "SYSTEM_MONO") FontFamily.Monospace
        else {
            val f = File(sentinel.fontsDir, atoms.customFontName)
            if (f.exists()) FontFamily(Typeface.createFromFile(f)) else FontFamily.Monospace
        }
    }

    val executeCommand: (String) -> Unit = { q ->
        val clean = q.trim()
        if (clean.isNotEmpty() && !isThinking) {
            chatFeed = chatFeed + ("YOU" to clean)
            commandInput = ""
            isThinking = true
            scope.launch {
                brain.preferredLanguage = selectedLang
                val reply = brain.ask(clean, apiSlots)
                val header = buildString {
                    append("J.A.R.V.I.S. [${reply.activeSource}]")
                    if (reply.failoverNotice != null) append("\n⚡ ${reply.failoverNotice}")
                }
                chatFeed = chatFeed + (header to reply.text)
                speak(reply.text)
                isThinking = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(10.dp)
    ) {
        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "J.A.R.V.I.S. KH // PRIME OS",
                        color = primaryColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = (14 * atoms.fontScale).sp,
                        fontFamily = activeFontFamily
                    )
                    Text(
                        "NET: ${netState.transport} | ${if (netState.suspectedNoRecharge) "NO RECHARGE!" else if (netState.internetReachable) "ONLINE" else "OFFLINE"}",
                        color = if (netState.suspectedNoRecharge) dangerColor else accentColor,
                        fontSize = (11 * atoms.fontScale).sp,
                        fontFamily = activeFontFamily
                    )
                }
                TextButton(onClick = { voiceMuted = !voiceMuted }) {
                    Text(
                        if (voiceMuted) "🔇 MUTED" else "🔊 VOICE",
                        color = if (voiceMuted) dangerColor else primaryColor,
                        fontSize = 11.sp,
                        fontFamily = activeFontFamily
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            Spacer(Modifier.height(6.dp))
            Surface(
                color = dangerColor.copy(alpha = 0.18f),
                shape = shape,
                border = BorderStroke(1.dp, dangerColor),
                modifier = Modifier.fillMaxWidth().clickable {
                    try {
                        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {}
                }
            ) {
                Text(
                    "⚠️ Tap here to grant All-Files Access for /sdcard/JARVIS_KH/ real-time module & <1B model detection",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontFamily = activeFontFamily,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        pendingGate?.let { req ->
            Spacer(Modifier.height(6.dp))
            Surface(
                color = dangerColor.copy(alpha = 0.22f),
                shape = shape,
                border = BorderStroke(1.5.dp, dangerColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        "🛡️ ZERO-TRUST GATEKEEPER HOLD [${req.id}]",
                        color = dangerColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        fontFamily = activeFontFamily
                    )
                    Text(
                        "Target: ${req.targetAppOrAction} | Permission: ${if (req.hasSystemPermission) "HAI" else "NHI HAI"}\n${req.reason}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = activeFontFamily
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Button(
                            onClick = {
                                val res = vault.resolveGatekeeper(true)
                                chatFeed = chatFeed + ("GATEKEEPER" to res)
                                speak(res)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                        ) { Text("APPROVE", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                        Button(
                            onClick = {
                                val res = vault.resolveGatekeeper(false)
                                chatFeed = chatFeed + ("GATEKEEPER" to res)
                                speak(res)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = dangerColor)
                        ) { Text("DENY / BLOCK", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        val tabs = listOf("HUD", "MODULES", "AI & NET", "GUARD", "ATOMS ⚙️")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { idx, title ->
                val selected = activeTab == idx
                Surface(
                    color = if (selected) primaryColor else surfaceColor,
                    shape = shape,
                    border = border,
                    modifier = Modifier.clickable { activeTab = idx }
                ) {
                    Text(
                        title,
                        color = if (selected) Color.Black else primaryColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFamily = activeFontFamily,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                0 -> HudTab(
                    chatFeed = chatFeed,
                    commandInput = commandInput,
                    onCommandChange = { commandInput = it },
                    onSend = { executeCommand(commandInput) },
                    isThinking = isThinking,
                    netState = netState,
                    primaryColor = primaryColor,
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    dangerColor = dangerColor,
                    shape = shape,
                    border = border,
                    fontFamily = activeFontFamily,
                    fontScale = atoms.fontScale,
                    onQuickProbe = {
                        scope.launch {
                            sentinel.probeNetworkAndRecharge(announceChange = true)
                            sentinel.refreshModuleSlots("Manual Radar Scan")
                        }
                    },
                    onTestOtpGuard = {
                        val msg = vault.requestAppOrOtpAction(
                            "FamPay / UPI OTP Verification",
                            "Simulated payment/OTP check test",
                            hasSystemPermission = true,
                            requiresOtpOrPayment = true
                        )
                        chatFeed = chatFeed + ("FIREWALL TEST" to msg)
                        speak(msg)
                    }
                )
                1 -> ModulesTab(
                    slots = moduleSlots,
                    scanFeed = scanFeed,
                    onToggleSlot = { id, en -> sentinel.toggleSlot(id, en) },
                    onCreateModule = { name, json ->
                        val res = sentinel.installCustomModuleJson(name, json)
                        speak(res)
                        res
                    },
                    onRescan = { scope.launch { sentinel.refreshModuleSlots("User Rescan") } },
                    primaryColor = primaryColor,
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    shape = shape,
                    border = border,
                    fontFamily = activeFontFamily
                )
                2 -> AiAndNetTab(
                    apiSlots = apiSlots,
                    onSaveApiSlots = { updated ->
                        apiSlots = updated
                        scope.launch {
                            val arr = JSONArray()
                            updated.forEach {
                                arr.put(JSONObject().apply {
                                    put("id", it.id)
                                    put("provider", it.provider)
                                    put("model", it.model)
                                    put("apiKey", it.apiKey)
                                    put("customEndpoint", it.customEndpoint)
                                })
                            }
                            vault.saveSecret("api_slots_json", arr.toString())
                        }
                    },
                    brain = brain,
                    netState = netState,
                    modelsDir = sentinel.modelsDir,
                    onProbeNet = { scope.launch { sentinel.probeNetworkAndRecharge(true) } },
                    primaryColor = primaryColor,
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    dangerColor = dangerColor,
                    shape = shape,
                    border = border,
                    fontFamily = activeFontFamily
                )
                3 -> GuardTab(
                    apps = installedApps,
                    auditLogs = auditLogs,
                    onToggleApp = { pkg, allow -> vault.setAppAccess(pkg, allow) },
                    onRescanApps = { scope.launch { vault.scanInstalledApps() } },
                    primaryColor = primaryColor,
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    dangerColor = dangerColor,
                    shape = shape,
                    border = border,
                    fontFamily = activeFontFamily
                )
                4 -> AtomsTab(
                    atoms = atoms,
                    onUpdateAtoms = { atoms = it },
                    fontsDir = sentinel.fontsDir,
                    selectedLang = selectedLang,
                    onLangChange = {
                        selectedLang = it
                        tts?.language = when (it) {
                            "Hindi" -> Locale("hi", "IN")
                            "English" -> Locale.UK
                            else -> Locale("en", "IN")
                        }
                    },
                    voicePitch = voicePitch,
                    onPitchChange = { voicePitch = it },
                    voiceRate = voiceRate,
                    onRateChange = { voiceRate = it },
                    onTestVoice = { speak("Voice and language matrix calibrated, Sir. Active language is $selectedLang.") },
                    primaryColor = primaryColor,
                    surfaceColor = surfaceColor,
                    accentColor = accentColor,
                    shape = shape,
                    border = border,
                    fontFamily = activeFontFamily
                )
            }
        }
    }
}

@Composable
private fun HudTab(
    chatFeed: List<Pair<String, String>>,
    commandInput: String,
    onCommandChange: (String) -> Unit,
    onSend: () -> Unit,
    isThinking: Boolean,
    netState: NetworkStatusSnapshot,
    primaryColor: Color,
    surfaceColor: Color,
    accentColor: Color,
    dangerColor: Color,
    shape: RoundedCornerShape,
    border: BorderStroke,
    fontFamily: FontFamily,
    fontScale: Float,
    onQuickProbe: () -> Unit,
    onTestOtpGuard: () -> Unit
) {
    val inf = rememberInfiniteTransition(label = "arc")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4500, easing = LinearEasing)),
        label = "rot"
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Canvas(modifier = Modifier.size(54.dp)) {
                    val r = size.minDimension / 2f
                    drawCircle(primaryColor.copy(alpha = 0.25f), r, style = Stroke(4f))
                    drawArc(
                        primaryColor, angle, 220f, false,
                        topLeft = Offset(6f, 6f),
                        size = androidx.compose.ui.geometry.Size(size.width - 12f, size.height - 12f),
                        style = Stroke(6f, cap = StrokeCap.Round)
                    )
                    drawCircle(accentColor, r * 0.28f)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        netState.diagnosticMessage,
                        color = if (netState.suspectedNoRecharge) dangerColor else Color.White,
                        fontSize = (11 * fontScale).sp,
                        fontFamily = fontFamily
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        OutlinedButton(onClick = onQuickProbe, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("RADAR SCAN", color = primaryColor, fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = onTestOtpGuard, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("TEST OTP GATE", color = accentColor, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(chatFeed) { (sender, msg) ->
                Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(sender, color = accentColor, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = fontFamily)
                        Spacer(Modifier.height(2.dp))
                        Text(msg, color = Color.White, fontSize = (12 * fontScale).sp, fontFamily = fontFamily)
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = onCommandChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Command J.A.R.V.I.S. KH...", color = Color.Gray, fontSize = 12.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = primaryColor,
                    unfocusedBorderColor = primaryColor.copy(alpha = 0.4f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Button(
                onClick = onSend,
                enabled = !isThinking,
                colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
            ) {
                Text(if (isThinking) "..." else "EXEC", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ModulesTab(
    slots: List<FunctionModuleSlot>,
    scanFeed: List<String>,
    onToggleSlot: (String, Boolean) -> Unit,
    onCreateModule: (String, String) -> String,
    onRescan: () -> Unit,
    primaryColor: Color,
    surfaceColor: Color,
    accentColor: Color,
    shape: RoundedCornerShape,
    border: BorderStroke,
    fontFamily: FontFamily
) {
    var modName by remember { mutableStateOf("custom_protocol.jmod.json") }
    var modJson by remember { mutableStateOf("{\"slot\":\"dynamic_jmod_bus\",\"action\":\"alert\",\"mode\":\"offline_online\"}") }
    var statusNote by remember { mutableStateOf("") }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("REAL-TIME SELF-AWARE MODULE SLOTS", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = fontFamily)
                        Text("RESCAN", color = accentColor, fontSize = 11.sp, modifier = Modifier.clickable { onRescan() })
                    }
                    Text(
                        "Har slot real-time detect karta hai ki usme kahan se data/module dala ja sakta hai (File Manager, API, GGUF, UI).",
                        color = Color.LightGray, fontSize = 11.sp, fontFamily = fontFamily
                    )
                }
            }
        }

        items(slots) { slot ->
            Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(slot.title, color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = fontFamily)
                            Text("Category: ${slot.category} | Status: ${slot.healthStatus}", color = accentColor, fontSize = 10.sp, fontFamily = fontFamily)
                        }
                        Switch(checked = slot.enabled, onCheckedChange = { onToggleSlot(slot.slotId, it) })
                    }
                    Text(
                        "Accepted Sources: ${slot.acceptedSources.joinToString(" • ")}",
                        color = Color.White, fontSize = 10.sp, fontFamily = fontFamily
                    )
                    Text(
                        "Detected: ${slot.detectedItems.joinToString(", ")}",
                        color = Color(0xFF80CBC4), fontSize = 10.sp, fontFamily = fontFamily
                    )
                }
            }
        }

        item {
            Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("IN-APP MODULE INJECTOR (/sdcard/JARVIS_KH/modules/)", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    OutlinedTextField(value = modName, onValueChange = { modName = it }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(value = modJson, onValueChange = { modJson = it }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { statusNote = onCreateModule(modName, modJson) },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                    ) { Text("INJECT & HOT-DETECT", color = Color.Black, fontWeight = FontWeight.Bold) }
                    if (statusNote.isNotEmpty()) Text(statusNote, color = accentColor, fontSize = 11.sp)
                }
            }
        }

        items(scanFeed.take(8)) { log ->
            Text("• $log", color = Color.Gray, fontSize = 10.sp, fontFamily = fontFamily)
        }
    }
}

@Composable
private fun AiAndNetTab(
    apiSlots: List<CloudApiSlot>,
    onSaveApiSlots: (List<CloudApiSlot>) -> Unit,
    brain: HybridBrainRouter,
    netState: NetworkStatusSnapshot,
    modelsDir: File,
    onProbeNet: () -> Unit,
    primaryColor: Color,
    surfaceColor: Color,
    accentColor: Color,
    dangerColor: Color,
    shape: RoundedCornerShape,
    border: BorderStroke,
    fontFamily: FontFamily
) {
    var provider by remember { mutableStateOf("GEMINI") }
    var model by remember { mutableStateOf("gemini-2.5-flash") }
    var apiKey by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(brain.routingMode) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("REAL-TIME NETWORK & RECHARGE RADAR", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(netState.diagnosticMessage, color = if (netState.suspectedNoRecharge) dangerColor else Color.White, fontSize = 11.sp)
                Button(onClick = onProbeNet, colors = ButtonDefaults.buttonColors(containerColor = accentColor), modifier = Modifier.padding(top = 4.dp)) {
                    Text("CHECK RECHARGE / NET NOW", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("DUAL-BRAIN FAILOVER MODE", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    HybridBrainRouter.RoutingMode.entries.forEach { m ->
                        OutlinedButton(onClick = {
                            mode = m
                            brain.routingMode = m
                        }) {
                            Text(m.name, color = if (mode == m) accentColor else primaryColor, fontSize = 10.sp)
                        }
                    }
                }
                val ggufs = modelsDir.listFiles()?.filter { it.name.endsWith(".gguf") } ?: emptyList()
                Text(
                    "Local <1B GGUF Folder: ${modelsDir.absolutePath}\nLoaded Models: ${if (ggufs.isEmpty()) "None (Drop Qwen2.5-0.5B / SmolLM2-360M .gguf)" else ggufs.joinToString { it.name }}",
                    color = Color.LightGray, fontSize = 10.sp, fontFamily = fontFamily, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ADD UNLIMITED CLOUD API (AES-256 ENCRYPTED)", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("GEMINI", "GROQ", "OPENROUTER", "CUSTOM").forEach { p ->
                        OutlinedButton(onClick = {
                            provider = p
                            model = when (p) {
                                "GEMINI" -> "gemini-2.5-flash"
                                "GROQ" -> "llama-3.3-70b-versatile"
                                "OPENROUTER" -> "meta-llama/llama-3.1-8b-instruct:free"
                                else -> "gpt-4o-mini"
                            }
                        }) {
                            Text(p, color = if (provider == p) accentColor else primaryColor, fontSize = 10.sp)
                        }
                    }
                }
                OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (provider == "CUSTOM") {
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Custom OpenAI-Compatible URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                Button(
                    onClick = {
                        if (apiKey.isNotBlank()) {
                            val newSlot = CloudApiSlot("API-${System.currentTimeMillis() % 10000}", provider, model, apiKey.trim(), endpoint.trim())
                            onSaveApiSlots(apiSlots + newSlot)
                            apiKey = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) { Text("ENCRYPT & ADD TO FAILOVER POOL", color = Color.Black, fontWeight = FontWeight.Bold) }

                apiSlots.forEachIndexed { idx, s ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#${idx + 1} ${s.provider} (${s.model})", color = Color.White, fontSize = 11.sp)
                        Text("REMOVE", color = dangerColor, fontSize = 10.sp, modifier = Modifier.clickable {
                            onSaveApiSlots(apiSlots.filterNot { it.id == s.id })
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun GuardTab(
    apps: List<AppGuardEntry>,
    auditLogs: List<String>,
    onToggleApp: (String, Boolean) -> Unit,
    onRescanApps: () -> Unit,
    primaryColor: Color,
    surfaceColor: Color,
    accentColor: Color,
    dangerColor: Color,
    shape: RoundedCornerShape,
    border: BorderStroke,
    fontFamily: FontFamily
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(apps, search) {
        if (search.isBlank()) apps else apps.filter {
            it.appName.contains(search, true) || it.packageName.contains(search, true)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("INSTALLED APPS & OTP ZERO-TRUST MATRIX (${apps.size})", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text("REFRESH", color = accentColor, fontSize = 11.sp, modifier = Modifier.clickable { onRescanApps() })
                    }
                    Text(
                        "Jis app ko ON karenge sirf wahi J.A.R.V.I.S. access kar sakega. Sensitive/OTP/Pay apps par ON hone ke bawajood pehle live approval maanga jayega.",
                        color = Color.LightGray, fontSize = 10.sp
                    )
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search installed apps...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }

        items(filtered) { app ->
            Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            app.appName + if (app.isSensitiveFinancialOrOtp) "  [OTP/PAY SHIELD]" else "",
                            color = if (app.isSensitiveFinancialOrOtp) dangerColor else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            fontFamily = fontFamily
                        )
                        Text(app.packageName, color = Color.Gray, fontSize = 9.sp, fontFamily = fontFamily)
                    }
                    Switch(checked = app.accessGranted, onCheckedChange = { onToggleApp(app.packageName, it) })
                }
            }
        }

        item {
            Text("SHA-256 TAMPER-EVIDENT AUDIT CHAIN", color = accentColor, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        items(auditLogs.take(10)) { log ->
            Text(log, color = Color.LightGray, fontSize = 9.sp, fontFamily = fontFamily)
        }
    }
}

@Composable
private fun AtomsTab(
    atoms: UiAtomConfig,
    onUpdateAtoms: (UiAtomConfig) -> Unit,
    fontsDir: File,
    selectedLang: String,
    onLangChange: (String) -> Unit,
    voicePitch: Float,
    onPitchChange: (Float) -> Unit,
    voiceRate: Float,
    onRateChange: (Float) -> Unit,
    onTestVoice: () -> Unit,
    primaryColor: Color,
    surfaceColor: Color,
    accentColor: Color,
    shape: RoundedCornerShape,
    border: BorderStroke,
    fontFamily: FontFamily
) {
    val fonts = remember {
        listOf("SYSTEM_MONO") + (fontsDir.listFiles()?.filter { it.name.endsWith(".ttf") || it.name.endsWith(".otf") }?.map { it.name } ?: emptyList())
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("MULTI-LANGUAGE & VOICE MORPHING", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Hinglish", "Hindi", "English").forEach { lang ->
                        OutlinedButton(onClick = { onLangChange(lang) }) {
                            Text(lang, color = if (selectedLang == lang) accentColor else primaryColor, fontSize = 11.sp)
                        }
                    }
                }
                Text("Voice Pitch: ${"%.2f".format(voicePitch)}", color = Color.White, fontSize = 11.sp)
                Slider(value = voicePitch, onValueChange = onPitchChange, valueRange = 0.5f..1.6f)
                Text("Speech Rate: ${"%.2f".format(voiceRate)}", color = Color.White, fontSize = 11.sp)
                Slider(value = voiceRate, onValueChange = onRateChange, valueRange = 0.6f..1.8f)
                Button(onClick = onTestVoice, colors = ButtonDefaults.buttonColors(containerColor = primaryColor)) {
                    Text("TEST LIVE VOICE & LANGUAGE", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        Surface(color = surfaceColor, shape = shape, border = border, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LIMITLESS UI ATOMS & THEME PRESETS", color = primaryColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    OutlinedButton(onClick = { onUpdateAtoms(UiAtomConfig("#050912", "#0C1526", "#00E5FF", "#FF9100")) }) {
                        Text("Mark-VII Cyan", color = Color(0xFF00E5FF), fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onUpdateAtoms(UiAtomConfig("#120408", "#240911", "#FF1744", "#FFD600")) }) {
                        Text("House Party Red", color = Color(0xFFFF1744), fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onUpdateAtoms(UiAtomConfig("#000000", "#0A0A0A", "#00E676", "#00B0FF")) }) {
                        Text("Stealth AMOLED", color = Color(0xFF00E676), fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { onUpdateAtoms(UiAtomConfig("#120E04", "#211907", "#FFD740", "#FF5252")) }) {
                        Text("Titanium Gold", color = Color(0xFFFFD740), fontSize = 10.sp)
                    }
                }
                OutlinedTextField(value = atoms.primaryHex, onValueChange = { onUpdateAtoms(atoms.copy(primaryHex = it)) }, label = { Text("Primary Glow HEX") }, singleLine = true)
                OutlinedTextField(value = atoms.bgHex, onValueChange = { onUpdateAtoms(atoms.copy(bgHex = it)) }, label = { Text("Background Void HEX") }, singleLine = true)
                Text("Corner Radius: ${atoms.cornerRadius.toInt()}dp", color = Color.White, fontSize = 11.sp)
                Slider(value = atoms.cornerRadius, onValueChange = { onUpdateAtoms(atoms.copy(cornerRadius = it)) }, valueRange = 0f..28f)
                Text("Font Scale: ${"%.2f".format(atoms.fontScale)}x", color = Color.White, fontSize = 11.sp)
                Slider(value = atoms.fontScale, onValueChange = { onUpdateAtoms(atoms.copy(fontScale = it)) }, valueRange = 0.8f..1.4f)
                Text("External Fonts (/sdcard/JARVIS_KH/fonts/*.ttf): ${fonts.joinToString(", ")}", color = accentColor, fontSize = 10.sp, fontFamily = fontFamily)
            }
        }
    }
}
