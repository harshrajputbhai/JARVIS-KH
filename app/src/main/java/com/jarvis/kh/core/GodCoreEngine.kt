package com.jarvis.kh.core

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.StatFs
import java.io.File

enum class ModuleKind {
    CONVERSATION,
    MEDIA,
    STORAGE,
    DRIVE,
    AUTOMATION,
    SECURITY,
    PERSONA
}

data class GodModule(
    val id: String,
    val title: String,
    val kind: ModuleKind,
    val enabled: Boolean = true,
    val weightTier: String = "HEAVY_20GB"
)

data class HeavyScaleMetrics(
    val rootDir: String,
    val indexFilePath: String,
    val indexedEntries: Int,
    val totalStorageGb: Double,
    val freeStorageGb: Double,
    val cacheMb: Double,
    val targetScaleGb: Int = 20
)

class GodCoreEngine(private val context: Context) {

    private val registry = LinkedHashMap<String, GodModule>()
    private val memoryNotes = ArrayList<String>()
    private val eventTrace = ArrayList<String>()
    var pendingSongClarification: Boolean = false
        private set
    var lastDriveStatus: String = "Drive Tree idle (Crash-guarded)"
        private set

    val heavyRoot: File by lazy {
        val base = File(Environment.getExternalStorageDirectory(), "JARVIS_KH/heavy_scale")
        listOf("data", "cache", "index", "modules", "logs", "memory").forEach { sub ->
            File(base, sub).apply { if (!exists()) mkdirs() }
        }
        base
    }

    init {
        registerDefaultModules()
    }

    private fun registerDefaultModules() {
        listOf(
            GodModule("mod.persona", "JARVIS Mark-VII Persona & Tone", ModuleKind.PERSONA, true, "CORE"),
            GodModule("mod.conv", "Conversational Context & Clarification", ModuleKind.CONVERSATION, true, "CORE"),
            GodModule("mod.media", "Adaptive Media & Mood Router", ModuleKind.MEDIA, true, "STREAM"),
            GodModule("mod.storage", "10-20GB Indexed Storage & Cache Engine", ModuleKind.STORAGE, true, "HEAVY_20GB"),
            GodModule("mod.drive", "Safe Drive & DocumentTree Guard", ModuleKind.DRIVE, true, "SAFE_INTENT"),
            GodModule("mod.auto", "Protocol & Rule Orchestrator", ModuleKind.AUTOMATION, true, "MODULAR"),
            GodModule("mod.sec", "Exception & Intent Guardrail", ModuleKind.SECURITY, true, "GUARD")
        ).forEach { registerModule(it) }
    }

    fun registerModule(module: GodModule) {
        registry[module.id] = module
    }

    fun setModuleEnabled(id: String, enabled: Boolean): Boolean {
        val mod = registry[id] ?: return false
        registry[id] = mod.copy(enabled = enabled)
        return true
    }

    fun modulesSnapshot(): List<GodModule> = registry.values.toList()

    fun setPendingSongPrompt(active: Boolean) {
        pendingSongClarification = active
    }

    fun setDriveStatus(msg: String) {
        lastDriveStatus = msg
        rememberEvent("DRIVE:$msg")
    }

    fun rememberEvent(entry: String) {
        if (entry.isBlank()) return
        val clean = entry.trim()
        memoryNotes.add(clean)
        eventTrace.add("${System.currentTimeMillis()}|$clean")
        if (memoryNotes.size > 500) memoryNotes.removeAt(0)
        if (eventTrace.size > 1200) eventTrace.removeAt(0)
        runCatching {
            val memFile = File(heavyRoot, "memory/session_trace.log")
            memFile.appendText("${System.currentTimeMillis()}|$clean\n")
        }
    }

    fun recentMemory(limit: Int = 5): List<String> = memoryNotes.takeLast(limit)

    fun safeStartActivity(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun buildSafeDriveTreeIntent(): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
    }

    fun pruneCacheIfNeeded(maxCacheMb: Long = 2048): Double {
        val cacheDir = File(heavyRoot, "cache")
        val files = cacheDir.walkTopDown().filter { it.isFile }.toList()
        var totalBytes = files.sumOf { it.length() }
        val limitBytes = maxCacheMb * 1024L * 1024L
        if (totalBytes > limitBytes) {
            val sorted = files.sortedBy { it.lastModified() }
            for (f in sorted) {
                if (totalBytes <= limitBytes) break
                val len = f.length()
                if (f.delete()) {
                    totalBytes -= len
                }
            }
        }
        return totalBytes / (1024.0 * 1024.0)
    }

    fun scanHeavyCatalog(maxFiles: Int = 10000): HeavyScaleMetrics {
        val dataDir = File(heavyRoot, "data")
        val idxFile = File(heavyRoot, "index/catalog_v1.idx")
        val rows = ArrayList<String>()
        var count = 0

        fun walk(dir: File) {
            if (count >= maxFiles) return
            val items = dir.listFiles() ?: return
            for (item in items) {
                if (count >= maxFiles) break
                if (item.isDirectory) {
                    walk(item)
                } else {
                    rows.add("${item.absolutePath}|${item.length()}|${item.lastModified()}")
                    count++
                }
            }
        }

        walk(dataDir)
        idxFile.writeText(rows.joinToString("\n"))

        val cacheMb = pruneCacheIfNeeded(2048)
        val stat = StatFs(heavyRoot.absolutePath)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)

        return HeavyScaleMetrics(
            rootDir = heavyRoot.absolutePath,
            indexFilePath = idxFile.absolutePath,
            indexedEntries = count,
            totalStorageGb = totalGb,
            freeStorageGb = freeGb,
            cacheMb = cacheMb,
            targetScaleGb = 20
        )
    }
}
