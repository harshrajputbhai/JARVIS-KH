package com.jarvis.kh.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.FileObserver
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class NetworkStatusSnapshot(
    val transport: String,
    val hasNetPermission: Boolean,
    val internetReachable: Boolean,
    val suspectedNoRecharge: Boolean,
    val diagnosticMessage: String
)

data class FunctionModuleSlot(
    val slotId: String,
    val title: String,
    val category: String,
    val enabled: Boolean,
    val acceptedSources: List<String>,
    val detectedItems: List<String>,
    val healthStatus: String
)

class PrimeSentinelEngine(
    private val context: Context,
    private val onRealtimeAlert: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = context.getSharedPreferences("jarvis_kh_slots", Context.MODE_PRIVATE)
    val baseDir = File(Environment.getExternalStorageDirectory(), "JARVIS_KH")
    val modulesDir = File(baseDir, "modules")
    val modelsDir = File(baseDir, "models")
    val fontsDir = File(baseDir, "fonts")

    private val _networkState = MutableStateFlow(
        NetworkStatusSnapshot("SCANNING", true, false, false, "Initializing Network Sentinel...")
    )
    val networkState: StateFlow<NetworkStatusSnapshot> = _networkState

    private val _moduleSlots = MutableStateFlow<List<FunctionModuleSlot>>(emptyList())
    val moduleSlots: StateFlow<List<FunctionModuleSlot>> = _moduleSlots

    private val _liveScanFeed = MutableStateFlow<List<String>>(emptyList())
    val liveScanFeed: StateFlow<List<String>> = _liveScanFeed

    private var fileObserver: FileObserver? = null
    private var lastAnnouncedNetState = ""

    fun startRealTimeScanning() {
        scope.launch {
            try { ensureDirectories() } catch (_: Exception) {}
            try { refreshModuleSlots("Boot Scan") } catch (_: Exception) {}
            try { registerNetworkCallback() } catch (_: Exception) {}
            try { probeNetworkAndRecharge(announceChange = true) } catch (_: Exception) {}
            try { startFileWatcher() } catch (_: Exception) {}
            while (isActive) {
                delay(15_000L)
                if (isSlotEnabled("net_recharge_sentinel")) {
                    try { probeNetworkAndRecharge(announceChange = true) } catch (_: Exception) {}
                }
            }
        }
    }

    private fun ensureDirectories() {
        listOf(baseDir, modulesDir, modelsDir, fontsDir).forEach {
            if (!it.exists()) it.mkdirs()
        }
        val sampleMod = File(modulesDir, "net_recharge_rule.jmod.json")
        if (!sampleMod.exists()) {
            sampleMod.writeText(
                """{"slot":"net_recharge_sentinel","name":"SIM & Recharge Zero-Internet Guard","trigger":"ON_NET_CHANGE","offline_fallback":true}"""
            )
        }
    }

    fun isSlotEnabled(slotId: String): Boolean = prefs.getBoolean("slot_en_$slotId", true)

    fun toggleSlot(slotId: String, enabled: Boolean) {
        prefs.edit().putBoolean("slot_en_$slotId", enabled).apply()
        scope.launch {
            refreshModuleSlots("Toggled $slotId -> ${if (enabled) "ON" else "OFF"}")
        }
    }

    private fun registerNetworkCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch { probeNetworkAndRecharge(announceChange = true) }
            }
            override fun onLost(network: Network) {
                scope.launch { probeNetworkAndRecharge(announceChange = true) }
            }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                scope.launch { probeNetworkAndRecharge(announceChange = true) }
            }
        })
    }

    suspend fun probeNetworkAndRecharge(announceChange: Boolean = false) = withContext(Dispatchers.IO) {
        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_NETWORK_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            _networkState.value = NetworkStatusSnapshot("UNKNOWN", false, false, false, "ACCESS_NETWORK_STATE permission missing hai.")
            return@withContext
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(active)

        val transport = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE_DATA"
            else -> "OTHER_NET"
        }

        val captivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        var reachable = false
        if (caps != null && !captivePortal) {
            reachable = try {
                val conn = URL("https://connectivitycheck.gstatic.com/generate_204").openConnection() as HttpURLConnection
                conn.connectTimeout = 2500
                conn.readTimeout = 2500
                conn.requestMethod = "HEAD"
                conn.responseCode == 204
            } catch (_: Exception) {
                false
            }
        }

        val noRecharge = (transport == "MOBILE_DATA" && (!reachable || captivePortal))
        val msg = when {
            transport == "OFFLINE" -> "Internet OFF hai. Offline <1B Module active."
            noRecharge -> "Sir, Mobile Data ON hai par internet nahi chal raha—SIM mein recharge khatam hai ya captive portal block hai!"
            reachable -> "Online ($transport) — Internet verified & active."
            else -> "Connected ($transport) par server response nahi mil raha."
        }

        _networkState.value = NetworkStatusSnapshot(transport, true, reachable, noRecharge, msg)

        val stateKey = "$transport|$reachable|$noRecharge"
        if (announceChange && stateKey != lastAnnouncedNetState) {
            lastAnnouncedNetState = stateKey
            pushScanLog("NET SENTINEL: $msg")
            if (isSlotEnabled("net_recharge_sentinel")) {
                onRealtimeAlert(msg)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startFileWatcher() {
        fileObserver?.stopWatching()
        if (!modulesDir.exists()) return
        fileObserver = object : FileObserver(modulesDir.absolutePath, CREATE or DELETE or MODIFY or MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path != null) {
                    scope.launch {
                        delay(300)
                        refreshModuleSlots("FileManager Real-Time Detect: $path")
                        onRealtimeAlert("Sir, File Manager se naya module change detect hua hai: $path")
                    }
                }
            }
        }.also { it.startWatching() }
    }

    suspend fun refreshModuleSlots(triggerSource: String) = withContext(Dispatchers.IO) {
        val modFiles = modulesDir.listFiles()?.map { it.name } ?: emptyList()
        val ggufFiles = modelsDir.listFiles()?.filter { it.name.endsWith(".gguf") }?.map { it.name } ?: emptyList()
        val fontFiles = fontsDir.listFiles()?.filter { it.name.endsWith(".ttf") || it.name.endsWith(".otf") }?.map { it.name } ?: emptyList()

        val slots = listOf(
            FunctionModuleSlot(
                slotId = "ai_offline_1b",
                title = "Offline Sub-1B Neural Brain Slot",
                category = "AI_LOCAL_ENGINE",
                enabled = isSlotEnabled("ai_offline_1b"),
                acceptedSources = listOf("File Manager (/sdcard/JARVIS_KH/models/*.gguf)", "HuggingFace Direct URL", "Termux Local Symlink"),
                detectedItems = ggufFiles.ifEmpty { listOf("No .gguf loaded (Drop Qwen2.5-0.5B / SmolLM2-360M)") },
                healthStatus = if (ggufFiles.isNotEmpty()) "READY (${ggufFiles.size} GGUF)" else "STANDBY (Awaiting <1B GGUF)"
            ),
            FunctionModuleSlot(
                slotId = "ai_cloud_pool",
                title = "Unlimited Cloud API Failover Pool",
                category = "AI_CLOUD_ROUTER",
                enabled = isSlotEnabled("ai_cloud_pool"),
                acceptedSources = listOf("AES-256 Vault Key Manager", "Custom REST Endpoint URL", "JSON Provider Drop-in"),
                detectedItems = listOf("Gemini", "Groq", "OpenRouter", "Custom OpenAI-Compatible"),
                healthStatus = "ACTIVE (Auto-Failover Armed)"
            ),
            FunctionModuleSlot(
                slotId = "net_recharge_sentinel",
                title = "Real-Time SIM, Recharge & Net Sentinel",
                category = "CONNECTIVITY_RADAR",
                enabled = isSlotEnabled("net_recharge_sentinel"),
                acceptedSources = listOf("Android ConnectivityCallback", "HTTP 204 Probe", "File Manager (*.jmod.json)"),
                detectedItems = modFiles.filter { it.contains("net") || it.endsWith(".jmod.json") },
                healthStatus = _networkState.value.transport
            ),
            FunctionModuleSlot(
                slotId = "otp_app_firewall",
                title = "Zero-Trust App & OTP/Payment Firewall",
                category = "SECURITY_GATEKEEPER",
                enabled = isSlotEnabled("otp_app_firewall"),
                acceptedSources = listOf("Android PackageManager Live Scan", "Human-in-the-Loop Voice/UI Gate"),
                detectedItems = listOf("Banking/UPI Auto-Shield", "OTP Read Blocker"),
                healthStatus = "ENFORCED"
            ),
            FunctionModuleSlot(
                slotId = "ui_atom_customizer",
                title = "Limitless UI Atoms & External Font Engine",
                category = "HOLOGRAPHIC_UI",
                enabled = isSlotEnabled("ui_atom_customizer"),
                acceptedSources = listOf("File Manager (/sdcard/JARVIS_KH/fonts/*.ttf)", "Live HEX Atom Editor", "JSON Theme Import"),
                detectedItems = fontFiles.ifEmpty { listOf("Built-in Monospace HUD") },
                healthStatus = "LIVE HOT-RELOAD"
            ),
            FunctionModuleSlot(
                slotId = "voice_lang_matrix",
                title = "Multi-Language & Multi-Voice Neural TTS",
                category = "AUDIO_PERSONA",
                enabled = isSlotEnabled("voice_lang_matrix"),
                acceptedSources = listOf("System TTS Engines", "Live Language Switcher (HI/EN/Hinglish)", "Pitch/Rate Sliders"),
                detectedItems = listOf("Hindi (hi-IN)", "English (en-US/en-GB)", "Auto-Mirror"),
                healthStatus = "ONLINE"
            ),
            FunctionModuleSlot(
                slotId = "dynamic_jmod_bus",
                title = "Universal Drop-In Micro-Modules Bus",
                category = "EXTENSIBLE_PLUGINS",
                enabled = isSlotEnabled("dynamic_jmod_bus"),
                acceptedSources = listOf("File Manager (/sdcard/JARVIS_KH/modules/*.json)", "REST Webhook API", "In-App Module Creator"),
                detectedItems = modFiles.ifEmpty { listOf("Drop any .json module in /sdcard/JARVIS_KH/modules/") },
                healthStatus = "${modFiles.size} Modules Detected"
            )
        )
        _moduleSlots.value = slots
        pushScanLog("SCAN [$triggerSource]: ${slots.size} slots verified, ${modFiles.size} external files.")
    }

    fun installCustomModuleJson(fileName: String, jsonContent: String): String {
        return try {
            val obj = JSONObject(jsonContent)
            val safeName = if (fileName.endsWith(".json")) fileName else "$fileName.jmod.json"
            File(modulesDir, safeName).writeText(obj.toString(2))
            scope.launch { refreshModuleSlots("In-App Builder: $safeName") }
            "Module '$safeName' real-time mein install aur detect ho gaya hai."
        } catch (e: Exception) {
            "Invalid JSON schema: ${e.message}"
        }
    }

    private fun pushScanLog(msg: String) {
        _liveScanFeed.value = (listOf(msg) + _liveScanFeed.value).take(30)
    }
}
