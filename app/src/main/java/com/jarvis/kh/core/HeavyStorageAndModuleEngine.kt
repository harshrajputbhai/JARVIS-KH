package com.jarvis.kh.core

import android.os.Environment
import android.os.StatFs
import java.io.File

data class ModuleDescriptor(
    val id: String,
    val name: String,
    val category: String,
    val enabled: Boolean = true,
    val priority: Int = 100
)

data class StorageScaleReport(
    val rootPath: String,
    val targetCapacityGb: Int,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val indexedFilesCount: Int,
    val indexBytes: Long
)

class HeavyStorageAndModuleEngine(
    private val targetCapacityGb: Int = 20
) {
    private val modules = LinkedHashMap<String, ModuleDescriptor>()

    val rootDir: File by lazy {
        val base = File(Environment.getExternalStorageDirectory(), "JARVIS_KH/heavy_scale")
        if (!base.exists()) base.mkdirs()
        File(base, "data").apply { if (!exists()) mkdirs() }
        File(base, "cache").apply { if (!exists()) mkdirs() }
        File(base, "index").apply { if (!exists()) mkdirs() }
        File(base, "modules").apply { if (!exists()) mkdirs() }
        File(base, "logs").apply { if (!exists()) mkdirs() }
        base
    }

    fun registerModule(descriptor: ModuleDescriptor) {
        modules[descriptor.id] = descriptor
    }

    fun setModuleEnabled(id: String, enabled: Boolean): Boolean {
        val current = modules[id] ?: return false
        modules[id] = current.copy(enabled = enabled)
        return true
    }

    fun listModules(): List<ModuleDescriptor> =
        modules.values.sortedBy { it.priority }

    fun rebuildLightIndex(maxScanFiles: Int = 5000): StorageScaleReport {
        val dataDir = File(rootDir, "data")
        val indexFile = File(rootDir, "index/catalog.idx")
        val entries = ArrayList<String>()
        var count = 0

        fun walk(dir: File) {
            if (count >= maxScanFiles) return
            val children = dir.listFiles() ?: return
            for (f in children) {
                if (count >= maxScanFiles) break
                if (f.isDirectory) {
                    walk(f)
                } else {
                    entries.add("${f.absolutePath}|${f.length()}|${f.lastModified()}")
                    count++
                }
            }
        }

        walk(dataDir)
        indexFile.writeText(entries.joinToString("\n"))

        val stat = StatFs(rootDir.absolutePath)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        return StorageScaleReport(
            rootPath = rootDir.absolutePath,
            targetCapacityGb = targetCapacityGb,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            indexedFilesCount = count,
            indexBytes = indexFile.length()
        )
    }
}
